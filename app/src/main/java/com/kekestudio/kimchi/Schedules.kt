package com.kekestudio.kimchi

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 예약·반복 작업: 정한 시각(한 번·매시간·매일·매주)에 김치가 부탁을 스스로 실행하고 결과를 알린다.
 * 앱 화면이 없어도 돌도록 숨은 브라우저를 만들어 쓴다(로그인 쿠키는 같은 걸 쓴다).
 */
object Schedules {
    private const val KEY = "schedules"
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA)
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun all(ctx: Context): MutableList<JSONObject> {
        val a = JSONArray(sp(ctx).getString(KEY, "[]")); return MutableList(a.length()) { a.getJSONObject(it) }
    }
    private fun save(ctx: Context, l: List<JSONObject>) = sp(ctx).edit().putString(KEY, JSONArray(l).toString()).apply()

    /** at: "yyyy-MM-dd HH:mm" 또는 "HH:mm", repeat: none|hourly|daily|weekly */
    fun add(ctx: Context, prompt: String, at: String, repeat: String): String {
        val next = nextTime(at, repeat, System.currentTimeMillis()) ?: return "시간을 못 읽었어요(yyyy-MM-dd HH:mm 또는 HH:mm)"
        val id = System.currentTimeMillis().toString()
        val o = JSONObject().put("id", id).put("prompt", prompt).put("at", at).put("repeat", repeat).put("next", next)
        save(ctx, all(ctx) + o); enqueue(ctx, o)
        return "예약했어요: ${label(o)}"
    }

    fun cancel(ctx: Context, id: String): String {
        WorkManager.getInstance(ctx).cancelUniqueWork("sch-$id")
        val l = all(ctx); val ok = l.removeAll { it.optString("id") == id }; save(ctx, l)
        return if (ok) "예약을 지웠어요" else "그런 예약이 없어요"
    }

    fun label(o: JSONObject): String {
        val r = when (o.optString("repeat")) { "hourly" -> "매시간"; "daily" -> "매일"; "weekly" -> "매주"; else -> "한 번" }
        return "$r · 다음 ${fmt.format(o.optLong("next"))} · ${o.optString("prompt").take(40)}"
    }

    fun listText(ctx: Context) = all(ctx).joinToString("\n") { "[${it.optString("id")}] ${label(it)}" }.ifEmpty { "(예약 없음)" }

    private fun nextTime(at: String, repeat: String, after: Long): Long? {
        val cal = Calendar.getInstance()
        val full = runCatching { fmt.parse(at)?.time }.getOrNull()
        if (full != null) cal.timeInMillis = full
        else {
            val m = Regex("(\\d{1,2}):(\\d{2})").find(at) ?: return null
            cal.set(Calendar.HOUR_OF_DAY, m.groupValues[1].toInt()); cal.set(Calendar.MINUTE, m.groupValues[2].toInt())
            cal.set(Calendar.SECOND, 0)
        }
        while (cal.timeInMillis <= after) when (repeat) {
            "hourly" -> cal.add(Calendar.HOUR_OF_DAY, 1)
            "weekly" -> cal.add(Calendar.DAY_OF_MONTH, 7)
            "daily" -> cal.add(Calendar.DAY_OF_MONTH, 1)
            else -> if (full == null) cal.add(Calendar.DAY_OF_MONTH, 1) else return null
        }
        return cal.timeInMillis
    }

    private fun enqueue(ctx: Context, o: JSONObject) {
        val delay = (o.optLong("next") - System.currentTimeMillis()).coerceAtLeast(0)
        WorkManager.getInstance(ctx).enqueueUniqueWork("sch-${o.optString("id")}", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ScheduleWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("id" to o.optString("id"))).build())
    }

    /** 실행 뒤 다음 차례 예약(반복이면) */
    fun done(ctx: Context, id: String) {
        val l = all(ctx); val o = l.firstOrNull { it.optString("id") == id } ?: return
        val next = if (o.optString("repeat") == "none") null else nextTime(o.optString("at"), o.optString("repeat"), System.currentTimeMillis() + 60_000)
        if (next == null) { l.remove(o); save(ctx, l); return }
        o.put("next", next); save(ctx, l); enqueue(ctx, o)
    }

    /** 화면이 없을 때 쓸 숨은 브라우저 */
    fun ensureBrowser(ctx: Context) {
        if (Browser.web != null) return
        val latch = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            runCatching { Browser.attach(WebView(ctx.applicationContext)) }; latch.countDown()
            Browser.uiActive = false
        }
        latch.await(5, TimeUnit.SECONDS)
    }
}

class ScheduleWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val id = inputData.getString("id") ?: return Result.failure()
        val o = Schedules.all(ctx).firstOrNull { it.optString("id") == id } ?: return Result.success()
        Schedules.ensureBrowser(ctx)
        val store = Store(ctx)
        val ask = Msg("user", "[⏰ 예약 작업] " + o.optString("prompt"))
        val reply = Agent(ctx, store).run(listOf(ask)) {}
        val msgs = store.messages(); msgs.add(ask); msgs.add(Msg("assistant", reply.say, reply.actions, steps = reply.steps.joinToString("\n").let { if (it.isEmpty()) "" else "$it\n\n" }))
        store.saveMessages(msgs)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("sched", ctx.tr(R.string.b_ch_sched), NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, 5, Trusted.main(ctx), PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            nm.notify(id.takeLast(6).toInt(), NotificationCompat.Builder(ctx, "sched").setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("⏰ " + o.optString("prompt").take(30)).setContentText(reply.say.take(80))
                .setStyle(NotificationCompat.BigTextStyle().bigText(reply.say)).setContentIntent(pi).setAutoCancel(true).build())
        }
        Schedules.done(ctx, id)
        return Result.success()
    }
}
