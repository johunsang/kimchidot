package com.kekestudio.kimchi

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/**
 * 진행 중 알림: 비서가 일하는 동안 앱 밖(다른 앱·잠금 화면)에서도 지금 무엇을 하는지 보인다. [그만]으로 멈출 수 있다.
 * 앱 화면을 보고 있을 때는 띄우지 않는다(화면에 이미 보인다).
 */
object WorkNotice {
    private const val ID = 4401
    /** 지금 하는 일 한 줄(없으면 빈칸). 김치총무 화면이 본다 */
    @Volatile var step = ""; private set
    fun show(ctx: Context, step: String, sec: Long) {
        this.step = title(step)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("work", "일하는 중", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(ctx, 21, Trusted.main(ctx).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getBroadcast(ctx, 22, Intent(ctx, WorkStopReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            nm.notify(ID, NotificationCompat.Builder(ctx, "work").setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(title(step)).setContentText(sub(sec)).setOngoing(true).setOnlyAlertOnce(true).setProgress(0, 0, true)
                .setContentIntent(open).addAction(0, ctx.getString(R.string.m_stop), stop).build())
        }
    }
    fun result(ctx: Context, id: String, request: String, result: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("results", "부탁 결과", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, 21, Trusted.main(ctx)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            nm.notify(id, 1, NotificationCompat.Builder(ctx, "results").setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(request.lineSequence().first().take(60)).setContentText(result)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(open).build())
        }
    }
    fun done(ctx: Context) { step = ""; runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(ID) } }
    fun title(step: String) = step.replace("\n", " ").trim().ifEmpty { "일하는 중" }.take(40)
    fun sub(sec: Long) = if (sec < 60) "${sec}초째" else "${sec / 60}분 ${sec % 60}초째"
}

/** 진행 중 알림의 [그만]: 지금 단계가 끝나는 대로 멈춘다 */
class WorkStopReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) { Agent.stopRunning(); WorkNotice.done(ctx) }
}
