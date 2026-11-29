package com.kekestudio.kimchi.meeting

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.kekestudio.kimchi.BuildConfig
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr

/**
 * 회의 녹음(화면이 꺼져도 계속). 마이크 포그라운드 서비스 + 알림의 [멈춤].
 * 24kbps 모노라 1시간 ≈ 11MB. 최대 2시간에서 스스로 멈춘다.
 */
class MeetingRecService : Service() {
    companion object {
        @Volatile var id: String? = null; private set
        @Volatile var startAt = 0L; private set
        /** 멈춘 뒤 화면에 알린다(id, 길이 초) */
        @Volatile var onStopped: ((String, Int) -> Unit)? = null
        val running get() = id != null
        const val MAX_MS = 2 * 60 * 60 * 1000

        /** 스토어판은 Play 정책상 마이크 앞 서비스가 없다 → 보통 서비스로 돌고, 회의록 화면이 화면을 켜 둔다(앱이 보일 때만 마이크) */
        fun start(ctx: Context) { val i = Intent(ctx, MeetingRecService::class.java); if (BuildConfig.STORE) ctx.startService(i) else ctx.startForegroundService(i) }
        fun stop(ctx: Context) = ctx.startService(Intent(ctx, MeetingRecService::class.java).putExtra("stop", true))
        fun elapsed() = if (startAt == 0L) 0L else System.currentTimeMillis() - startAt
    }

    private var rec: MediaRecorder? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        if (i?.getBooleanExtra("stop", false) == true) { finishRec(); return START_NOT_STICKY }
        if (rec != null) return START_STICKY
        if (!BuildConfig.STORE) try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(41, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(41, note())
        } catch (e: Exception) { stopSelf(); return START_NOT_STICKY }
        val newId = System.currentTimeMillis().toString()
        val f = MeetingNotes.audio(this, newId)
        rec = runCatching {
            (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC); setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC); setAudioChannels(1); setAudioEncodingBitRate(24_000); setAudioSamplingRate(16_000)
                setMaxDuration(MAX_MS); setOutputFile(f.absolutePath)
                setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) finishRec() }
                prepare(); start()
            }
        }.getOrElse { stopSelf(); return START_NOT_STICKY }
        id = newId; startAt = System.currentTimeMillis()
        return START_STICKY
    }

    private fun finishRec() {
        val r = rec; val done = id; val sec = (elapsed() / 1000).toInt()
        rec = null; id = null; startAt = 0L
        if (r != null) { runCatching { r.stop() }; r.release() }
        if (!BuildConfig.STORE) stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
        if (done != null) {
            val cb = onStopped
            if (cb != null) cb(done, sec) else MeetingWork.afterStop(applicationContext, done, sec)
        }
    }

    override fun onDestroy() { if (rec != null) finishRec(); super.onDestroy() }

    private fun note(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("meeting", tr(R.string.mt_title), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 41, Intent(this, MeetingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 42, Intent(this, MeetingRecService::class.java).putExtra("stop", true), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, "meeting").setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(tr(R.string.mt_recording)).setUsesChronometer(true).setWhen(System.currentTimeMillis())
            .setOngoing(true).setSilent(true).setContentIntent(open).addAction(0, tr(R.string.mt_stop), stop).build()
    }
}

/** 녹음이 끝나면: 받아쓰기(화자 구분) → 회의록 자동 정리 → 보관함. 화면이 없어도 돈다 */
object MeetingWork {
    @Volatile var busy: String? = null; private set
    @Volatile var status = ""; private set
    @Volatile var listener: (() -> Unit)? = null
    /** 회의록이 다 됐고 '바로 노션 저장'이 켜져 있으면, 회의록 화면이 열릴 때 노션 저장을 시작한다 */
    @Volatile var pendingNotion: String? = null

    fun afterStop(ctx: Context, id: String, sec: Int, title: String = "") {
        val app = ctx.applicationContext
        MeetingNotes.save(app, MeetingNotes.get(app, id) ?: MeetingNotes.Meeting(id, id.toLong(), sec, title.ifBlank { defaultTitle(app, id.toLong()) }, emptyMap(), emptyList()))
        run(app, id)
    }

    fun defaultTitle(ctx: Context, at: Long) = ctx.tr(R.string.mt_default_title, java.text.SimpleDateFormat("M/d HH:mm", java.util.Locale.US).format(java.util.Date(at)))

    /** 받아쓰기가 없으면 받아쓰고, 회의록이 없으면 정리한다 */
    fun run(ctx: Context, id: String, resummarize: Boolean = false) {
        if (busy != null) return
        busy = id; tell(ctx.tr(R.string.mt_st_transcribing))
        Thread {
            val err = runCatching {
                var m = MeetingNotes.get(ctx, id) ?: error(ctx.tr(R.string.mt_err_none))
                if (m.lines.isEmpty()) m = MeetingNotes.transcribe(ctx, id, m.at, m.dur, m.title)
                if (m.minutes.isBlank() || resummarize) { tell(ctx.tr(R.string.mt_st_summarizing)); MeetingNotes.summarize(ctx, id) }
            }.exceptionOrNull()
            busy = null
            tell(err?.let { ctx.tr(R.string.mt_st_fail, it.message ?: "") } ?: "")
            if (err == null) {
                if (MeetingNotes.notionCfg(ctx).auto && MeetingNotes.get(ctx, id)?.let { MeetingNotes.notionUrl(ctx, it).isBlank() } == true) pendingNotion = id
                notifyDone(ctx, id); listener?.invoke()
            }
        }.start()
    }

    private fun tell(s: String) { status = s; listener?.invoke() }

    private fun notifyDone(ctx: Context, id: String) {
        if (listener != null) return   // 화면이 열려 있으면 알림 없이
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("meeting_done", ctx.tr(R.string.mt_title), NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, 43, Intent(ctx, MeetingActivity::class.java).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching { nm.notify(43, NotificationCompat.Builder(ctx, "meeting_done").setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(ctx.tr(R.string.mt_done)).setContentText(MeetingNotes.get(ctx, id)?.let { MeetingNotes.titleOf(it.minutes, it.title) }.orEmpty())
            .setContentIntent(pi).setAutoCancel(true).build()) }
    }
}
