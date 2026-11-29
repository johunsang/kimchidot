package com.kekestudio.kimchi

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kekestudio.kimchi.Prefs.briefingHour
import com.kekestudio.kimchi.Prefs.briefingOn
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** 먼저 말 걸기: 매일 정한 시각에 날씨·일정·할 일을 정리해 알림으로 보낸다 */
class BriefingWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!ctx.briefingOn) return Result.success()
        val store = Store(ctx)
        val ask = Msg("user", "[자동 아침 브리핑] daily_brief 로 날씨·미세먼지·우산·오늘 일정·할 일·곧 만료 기프티콘·택배·환율·관심 종목·응원 팀 경기·좋아하는 가수 오늘 일정을 모으고, " +
                "좋아하는 가수 일정이 있으면 '오늘 OO 일정' 한 줄을 넣고, 출근 정류장 저장돼 있으면 transit 로 도착도 확인해서 5줄 이내로 아침 인사와 함께 정리해 줘. 카드는 만들지 마.")
        val reply = Agent(ctx, store).run(listOf(ask)) {}
        if (reply.say.isBlank()) return Result.retry()
        val msgs = store.messages(); msgs.add(Msg("assistant", "☀️ " + reply.say)); store.saveMessages(msgs)
        notify(ctx, reply.say)
        return Result.success()
    }

    companion object {
        private const val NAME = "kimchi-briefing"

        fun notify(ctx: Context, text: String) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("brief", ctx.tr(R.string.b_ch_brief), NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(ctx, 1, Trusted.main(ctx), PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(ctx, "brief").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(ctx.tr(R.string.b_brief_title)).setContentText(text.take(80))
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open).setAutoCancel(true).build()
            runCatching { nm.notify(2001, n) }
        }

        /** 켜져 있으면 매일 briefingHour 시에 돌도록 예약, 꺼져 있으면 취소 */
        fun schedule(ctx: Context) {
            val wm = WorkManager.getInstance(ctx)
            if (!ctx.briefingOn) { wm.cancelUniqueWork(NAME); return }
            val now = Calendar.getInstance()
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, ctx.briefingHour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
                if (before(now)) add(Calendar.DAY_OF_MONTH, 1)
            }
            val req = PeriodicWorkRequestBuilder<BriefingWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(next.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS).build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
