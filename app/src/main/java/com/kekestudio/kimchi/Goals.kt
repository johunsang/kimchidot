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
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 장기 목표: 한 번 답하고 끝나는 게 아니라, 김치가 목표를 붙잡고 정해진 간격마다
 * 지난 기록을 읽고 → 다음 한 걸음을 진행하고 → 기록을 쌓고 → 의미 있는 변화만 알린다.
 */
object Goals {
    private const val KEY = "goals"
    private val fmt = SimpleDateFormat("MM/dd HH:mm", Locale.KOREA)
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun all(ctx: Context): MutableList<JSONObject> {
        val a = JSONArray(sp(ctx).getString(KEY, "[]")); return MutableList(a.length()) { a.getJSONObject(it) }
    }
    private fun save(ctx: Context, l: List<JSONObject>) = sp(ctx).edit().putString(KEY, JSONArray(l).toString()).apply()
    fun active(ctx: Context) = all(ctx).filter { it.optString("status") == "active" }

    fun add(ctx: Context, title: String, detail: String, everyHours: Int): String {
        val id = System.currentTimeMillis().toString()
        val o = JSONObject().put("id", id).put("title", title).put("detail", detail)
            .put("every", everyHours.coerceIn(1, 168)).put("status", "active").put("created", System.currentTimeMillis())
            .put("log", JSONArray().put(JSONObject().put("t", fmt.format(Date())).put("note", "목표 시작")))
        save(ctx, all(ctx) + o); schedule(ctx, o)
        return "장기 목표로 등록했어요(${everyHours}시간마다 챙김): $title"
    }

    fun note(ctx: Context, id: String, note: String, status: String?): String {
        val l = all(ctx); val o = l.firstOrNull { it.optString("id") == id } ?: return "그런 목표가 없어요"
        val log = o.optJSONArray("log") ?: JSONArray()
        log.put(JSONObject().put("t", fmt.format(Date())).put("note", note.take(400)))
        // 기록은 최근 30개만
        o.put("log", JSONArray((0 until log.length()).map { log.get(it) }.takeLast(30)))
        if (!status.isNullOrBlank()) o.put("status", status)
        save(ctx, l)
        if (o.optString("status") != "active") WorkManager.getInstance(ctx).cancelUniqueWork("goal-$id")
        return "기록했어요"
    }

    fun remove(ctx: Context, id: String) {
        WorkManager.getInstance(ctx).cancelUniqueWork("goal-$id")
        save(ctx, all(ctx).filter { it.optString("id") != id })
    }

    fun brief(o: JSONObject): String {
        val log = o.optJSONArray("log"); val last = log?.optJSONObject((log.length()) - 1)
        return "[${o.optString("id")}] ${o.optString("title")} · ${o.optInt("every")}시간마다 · ${o.optString("status")}" +
                (last?.let { " · 최근(${it.optString("t")}): ${it.optString("note").take(60)}" } ?: "")
    }

    fun full(o: JSONObject): String {
        val log = o.optJSONArray("log") ?: JSONArray()
        val lines = (0 until log.length()).joinToString("\n") { log.getJSONObject(it).let { e -> "- ${e.optString("t")} ${e.optString("note")}" } }
        return "목표: ${o.optString("title")}\n자세히: ${o.optString("detail")}\n지금까지 기록:\n$lines"
    }

    fun listText(ctx: Context) = all(ctx).joinToString("\n") { brief(it) }.ifEmpty { "(장기 목표 없음)" }

    /** 대화 지시문에 넣을 짧은 요약 */
    fun promptBlock(ctx: Context): String {
        val a = active(ctx); if (a.isEmpty()) return ""
        return "진행 중인 장기 목표(관련 얘기가 나오면 이어서 챙기고 goal_note 로 기록):\n" + a.joinToString("\n") { "- " + brief(it) }
    }

    private fun schedule(ctx: Context, o: JSONObject) {
        val h = o.optInt("every", 24).toLong()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("goal-${o.optString("id")}", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<GoalWorker>(h, TimeUnit.HOURS).setInitialDelay(h, TimeUnit.HOURS)
                .setInputData(androidx.work.workDataOf("id" to o.optString("id"))).build())
    }

    /** 지금 바로 한 번 점검(메뉴의 "지금 챙기기") */
    fun runNow(ctx: Context, id: String) {
        WorkManager.getInstance(ctx).enqueue(androidx.work.OneTimeWorkRequestBuilder<GoalWorker>()
            .setInputData(androidx.work.workDataOf("id" to id)).build())
    }
}

class GoalWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val id = inputData.getString("id") ?: return Result.failure()
        val o = Goals.all(ctx).firstOrNull { it.optString("id") == id && it.optString("status") == "active" } ?: return Result.success()
        Schedules.ensureBrowser(ctx)
        val store = Store(ctx)
        val ask = Msg("user", """[🎯 장기 목표 점검] (목표 번호 $id)
${Goals.full(o)}

지난 기록을 읽고, 목표에 다가가는 다음 한 걸음을 직접 진행해라(검색·가격 확인·정보 찾기·할 일 정리 등).
한 일과 알게 된 것을 goal_note(id=$id)로 꼭 기록하고, 목표를 이뤘으면 status=done 으로 기록한다.
사용자에게 알릴 만한 변화(가격 하락, 예약 가능, 마감 임박, 목표 달성)가 있으면 짧게 말하고, 없으면 정확히 "알릴 것 없음"이라고만 답한다.""")
        val reply = Agent(ctx, store).run(listOf(ask)) {}
        val quiet = reply.say.contains("알릴 것 없음")
        if (!quiet) {
            val msgs = store.messages()
            msgs.add(Msg("assistant", "🎯 ${o.optString("title")}\n${reply.say}", reply.actions,
                steps = reply.steps.joinToString("\n").let { if (it.isEmpty()) "" else "$it\n\n" }))
            store.saveMessages(msgs)
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("goal", ctx.tr(R.string.b_ch_goal), NotificationManager.IMPORTANCE_DEFAULT))
            val pi = PendingIntent.getActivity(ctx, 6, Trusted.main(ctx), PendingIntent.FLAG_IMMUTABLE)
            runCatching {
                nm.notify(id.takeLast(6).toInt() + 7, NotificationCompat.Builder(ctx, "goal").setSmallIcon(android.R.drawable.star_on)
                    .setContentTitle("🎯 " + o.optString("title").take(30)).setContentText(reply.say.take(80))
                    .setStyle(NotificationCompat.BigTextStyle().bigText(reply.say)).setContentIntent(pi).setAutoCancel(true).build())
            }
        }
        return Result.success()
    }
}
