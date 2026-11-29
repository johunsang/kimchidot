package com.kekestudio.kimchi

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/** 예약한 알림 시각에 알림을 띄운다 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("remind", ctx.tr(R.string.b_ch_remind), NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(ctx, 0, Trusted.main(ctx), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, "remind")
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(ctx.tr(R.string.b_name))
            .setContentText(intent.getStringExtra("text") ?: ctx.tr(R.string.b_reminder))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { nm.notify(System.currentTimeMillis().toInt(), n) }
    }
}
