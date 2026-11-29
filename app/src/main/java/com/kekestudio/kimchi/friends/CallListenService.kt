package com.kekestudio.kimchi.friends

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.kekestudio.kimchi.MainActivity

/**
 * 김치가 뒤에 있어도 친구 전화를 받는 서비스(알림이 조용히 떠 있음).
 * 전화 신호 연결(RtcSignal)만 살려 두고, 전화가 오면 전화 알림(전체 화면)을 띄운다.
 * 설정에서 끌 수 있고, 친구가 없으면 돌지 않는다.
 */
class CallListenService : Service() {
    companion object {
        const val PREF = "call_listen"
        private const val CH = "call_listen"
        private const val CH_RING = "call_ring"
        private const val ID = 7301
        const val RING_ID = 7302

        fun on(ctx: Context) = !com.kekestudio.kimchi.BuildConfig.STORE && ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).getBoolean(PREF, true)
        fun set(ctx: Context, on: Boolean) {
            ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).edit().putBoolean(PREF, on).apply()
            if (on) start(ctx) else ctx.stopService(Intent(ctx, CallListenService::class.java))
        }
        /** 앱이 보일 때 부른다(앞 서비스는 앱이 보일 때만 시작할 수 있다) */
        fun start(ctx: Context) {
            if (com.kekestudio.kimchi.BuildConfig.STORE) return  // 스토어판은 specialUse 앞 서비스 없음(앱이 켜져 있을 때만 받음)
            if (!on(ctx) || Friends.myId(ctx).isEmpty() || Friends.list(ctx).isEmpty()) return
            runCatching { ctx.startForegroundService(Intent(ctx, CallListenService::class.java)) }
        }

        /** 전화 왔음 알림: 잠겨 있으면 전화 화면을 바로 띄우고, 쓰는 중이면 위에 받기·거절 알림 */
        fun ring(ctx: Context, friendId: String, label: String, video: Boolean) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CH_RING) == null)
                nm.createNotificationChannel(NotificationChannel(CH_RING, ctx.tr(R.string.f_ch_ring), NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(android.provider.Settings.System.DEFAULT_RINGTONE_URI,
                        android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build())
                    enableVibration(true); vibrationPattern = longArrayOf(0, 800, 600, 800, 600, 800)
                })
            fun open(code: Int, accept: Boolean) = PendingIntent.getActivity(ctx, code,
                Intent(ctx, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra("friend", friendId).putExtra("incoming", true).putExtra("accept", accept),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val decline = PendingIntent.getService(ctx, 7303,
                Intent(ctx, CallListenService::class.java).putExtra("decline", friendId),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, CH_RING)
                .setSmallIcon(android.R.drawable.sym_call_incoming)
                .setContentTitle(ctx.tr(if (video) R.string.f_ring_title_video else R.string.f_ring_title_voice, label))
                .setContentText(ctx.tr(R.string.f_ring_text))
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setOngoing(true).setAutoCancel(true)
                .setTimeoutAfter(45_000)
                .setContentIntent(open(7304, false))
                .setFullScreenIntent(open(7305, false), true)
                .addAction(0, ctx.tr(R.string.f_decline), decline)
                .addAction(0, ctx.tr(R.string.f_accept), open(7306, true))
                .build()
            n.flags = n.flags or Notification.FLAG_INSISTENT
            nm.notify(RING_ID, n)
        }
        fun stopRing(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).cancel(RING_ID)
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        i?.getStringExtra("decline")?.let { f ->
            stopRing(this); RtcSignal.pendingOffer.remove(f)
            Thread { runCatching { RtcSignal.send(this, f, org.json.JSONObject().put("t", "bye")) } }.start()
        }
        if (!on(this) || Friends.myId(this).isEmpty()) { stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, tr(R.string.f_ch_listen), NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        val tap = PendingIntent.getActivity(this, 7307, com.kekestudio.kimchi.Trusted.main(this), PendingIntent.FLAG_IMMUTABLE)
        val off = PendingIntent.getService(this, 7308, Intent(this, CallListenService::class.java).putExtra("off", true), PendingIntent.FLAG_IMMUTABLE)
        if (i?.getBooleanExtra("off", false) == true) { set(this, false); return START_NOT_STICKY }
        val n = NotificationCompat.Builder(this, CH)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(tr(R.string.f_listen_title))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true).setSilent(true)
            .setContentIntent(tap)
            .addAction(0, tr(R.string.f_turn_off), off)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(ID, n)
        RtcSignal.keepOpen(this, true)
        return START_STICKY
    }

    override fun onDestroy() {
        // 앱이 앞에 있으면 화면들이 다시 연결을 켠다
        RtcSignal.keepOpen(this, false)
        super.onDestroy()
    }
}
