package com.kekestudio.kimchi

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * 루틴: 자주 하는 부탁에 이름을 붙여 버튼(위젯·대화)으로 누르거나 정한 시각·요일에 저절로 돈다.
 * 예: "퇴근" = 집 근처 마트 할인 + 내일 날씨, 평일 18:30.
 */
object Routines {
    private const val KEY = "routines"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)

    fun all(ctx: Context): MutableList<JSONObject> {
        val a = runCatching { JSONArray(sp(ctx).getString(KEY, "[]")) }.getOrDefault(JSONArray())
        return MutableList(a.length()) { a.getJSONObject(it) }
    }
    private fun save(ctx: Context, l: List<JSONObject>) { sp(ctx).edit().putString(KEY, JSONArray(l).toString()).apply(); KimchiWidget.refresh(ctx) }

    fun find(ctx: Context, key: String): JSONObject? {
        val k = key.trim().removeSuffix("루틴").trim()
        return all(ctx).firstOrNull { it.optString("id") == key } ?: all(ctx).firstOrNull { it.optString("name") == k }
            ?: all(ctx).firstOrNull { k.isNotEmpty() && (it.optString("name").contains(k) || k.contains(it.optString("name"))) }
    }

    /** 이름이 같으면 고친다. time 빈칸이면 버튼으로만 돈다 */
    @Synchronized fun save(ctx: Context, name: String, prompt: String, time: String, days: String): String {
        val n = name.trim().removeSuffix("루틴").trim().ifEmpty { prompt.take(8) }
        val t = normTime(time)
        if (time.isNotBlank() && t == null) return "시각을 못 읽었어요(예: 18:30)"
        val d = parseDays(days)
        val l = all(ctx); val old = l.firstOrNull { it.optString("name") == n }
        val o = old ?: JSONObject().put("id", System.currentTimeMillis().toString()).also { l.add(it) }
        o.put("name", n).put("prompt", prompt.trim()).put("time", t ?: "").put("days", d.sorted().joinToString(""))
        save(ctx, l); schedule(ctx, o)
        return "루틴 '$n' 저장: ${label(o)}"
    }

    @Synchronized fun delete(ctx: Context, key: String): String {
        val o = find(ctx, key) ?: return "그런 루틴이 없어요"
        WorkManager.getInstance(ctx).cancelUniqueWork("rt-${o.optString("id")}")
        val l = all(ctx); l.removeAll { it.optString("id") == o.optString("id") }; save(ctx, l)
        return "루틴 '${o.optString("name")}' 지웠어요"
    }

    @Synchronized fun setPaused(ctx: Context, id: String, paused: Boolean) {
        val list = all(ctx)
        val routine = list.firstOrNull { it.optString("id") == id } ?: return
        routine.put("paused", paused)
        save(ctx, list)
        schedule(ctx, routine)
    }

    @Synchronized fun completed(ctx: Context, id: String) {
        val list = all(ctx)
        val routine = list.firstOrNull { it.optString("id") == id } ?: return
        routine.put("lastRun", System.currentTimeMillis())
        save(ctx, list)
        if (!routine.optBoolean("paused")) schedule(ctx, routine)
    }

    fun label(o: JSONObject): String {
        val t = o.optString("time")
        val when_ = if (t.isEmpty()) "버튼으로" else "${daysLabel(o.optString("days"))} $t"
        val status = if (o.optBoolean("paused")) "일시정지 · " else ""
        val last = o.optLong("lastRun").takeIf { it > 0 }?.let {
            " · 최근 실행 " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(it))
        }.orEmpty()
        return "$status$when_$last · ${o.optString("prompt").take(50)}"
    }

    fun listText(ctx: Context) = all(ctx).joinToString("\n") { "• ${it.optString("name")}: ${label(it)}" }.ifEmpty { "(루틴 없음)" }

    // ---------- 시간 계산(순수) ----------

    fun normTime(s: String): String? {
        val m = Regex("(\\d{1,2})\\s*[:시]\\s*(\\d{1,2})?").find(s) ?: return null
        var h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toIntOrNull() ?: 0
        if (Regex("오후|저녁|밤").containsMatchIn(s) && h < 12) h += 12
        if (h !in 0..23 || mi !in 0..59) return null
        return "%02d:%02d".format(h, mi)
    }

    /** 요일: 1=월 … 7=일. 빈칸·매일 = 전부 */
    fun parseDays(s: String): Set<Int> {
        val t = s.replace(" ", "")
        if (t.isEmpty() || t.contains("매일")) return (1..7).toSet()
        if (t.contains("평일")) return (1..5).toSet()
        if (t.contains("주말")) return setOf(6, 7)
        val out = HashSet<Int>()
        "월화수목금토일".forEachIndexed { i, c -> if (t.contains(c)) out.add(i + 1) }
        t.filter { it in '1'..'7' }.forEach { out.add(it - '0') }
        return out.ifEmpty { (1..7).toSet() }
    }

    fun daysLabel(days: String): String {
        val d = days.filter { it in '1'..'7' }.map { it - '0' }.toSet()
        return when {
            d.isEmpty() || d.size == 7 -> "매일"
            d == (1..5).toSet() -> "평일"
            d == setOf(6, 7) -> "주말"
            else -> d.sorted().joinToString("") { "월화수목금토일"[it - 1].toString() }
        }
    }

    /** now 다음(지금 이후) 첫 실행 시각. time "HH:mm", days 1=월..7=일 */
    fun nextAt(time: String, days: Set<Int>, now: Long): Long? {
        val m = Regex("^(\\d{2}):(\\d{2})$").find(time) ?: return null
        val cal = Calendar.getInstance().apply {
            timeInMillis = now; set(Calendar.HOUR_OF_DAY, m.groupValues[1].toInt()); set(Calendar.MINUTE, m.groupValues[2].toInt())
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val ds = days.ifEmpty { (1..7).toSet() }
        repeat(8) {
            val dow = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1 // 일=1..토=7 → 월=1..일=7
            if (cal.timeInMillis > now && dow in ds) return cal.timeInMillis
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return null
    }

    // ---------- 실행 ----------

    fun schedule(ctx: Context, o: JSONObject) {
        val wm = WorkManager.getInstance(ctx); val id = o.optString("id")
        val at = nextAt(o.optString("time"), parseDays(o.optString("days")), System.currentTimeMillis())
        if (at == null || o.optBoolean("paused")) { wm.cancelUniqueWork("rt-$id"); return }
        wm.enqueueUniqueWork("rt-$id", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<RoutineWorker>()
            .setInitialDelay(at - System.currentTimeMillis(), TimeUnit.MILLISECONDS).setInputData(workDataOf("id" to id)).build())
    }

    /**
     * 부탁 하나를 화면 없이 실행: 대화 기록에 남기고 알림으로 결과를 보낸다(루틴·'김치야' 호출이 같이 쓴다).
     * 오래 걸리므로 메인 스레드가 아닌 곳에서 부른다.
     */
    fun runPrompt(ctx: Context, tag: String, prompt: String, notifyId: Int): Reply {
        // AI 가 연결돼 있지 않으면 돌리지 않는다: 예전에는 "설정에서 … API 키를 넣어 주세요"가 브리핑·예약마다 대화에 쌓였다(2026-11-30 사용자 "왜 계속 키 값을 넣으라고 나오지")
        if (!AiProviders.connected(ctx)) {
            val sp = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE); val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.KOREA).format(java.util.Date())
            if (sp.getString("ai_need_noted", "") != day) { sp.edit().putString("ai_need_noted", day).apply(); notify(ctx, 7301, ctx.tr(R.string.ai_need_title), ctx.tr(R.string.ai_need_text)) }
            return Reply(ctx.tr(R.string.ai_need_title), JSONArray(), emptyList())
        }
        Schedules.ensureBrowser(ctx)
        val store = Store(ctx)
        val ask = Msg("user", "[$tag] $prompt")
        val reply = runCatching { Agent(ctx, store).run(listOf(ask)) {} }
            .getOrElse { Reply(ctx.tr(R.string.b_failed, it.message.orEmpty()), JSONArray(), emptyList()) }
        val msgs = store.messages(); msgs.add(ask)
        msgs.add(Msg("assistant", reply.say, reply.actions, steps = reply.steps.joinToString("\n").let { if (it.isEmpty()) "" else "$it\n\n" }))
        store.saveMessages(msgs)
        notify(ctx, notifyId, "$tag · ${prompt.take(24)}", reply.say)
        return reply
    }

    fun notify(ctx: Context, id: Int, title: String, body: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("routine", ctx.tr(R.string.b_ch_routine), NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, 7, Trusted.main(ctx), PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            nm.notify(id, NotificationCompat.Builder(ctx, "routine").setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(title).setContentText(body.take(80)).setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pi).setAutoCancel(true).build())
        }
    }
}

class RoutineWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val id = inputData.getString("id") ?: return Result.failure()
        val o = Routines.all(ctx).firstOrNull { it.optString("id") == id } ?: return Result.success()
        if (o.optBoolean("paused")) return Result.success()
        Routines.runPrompt(ctx, ctx.tr(R.string.b_routine_tag, o.optString("name")), o.optString("prompt"), 4000 + (id.takeLast(3).toIntOrNull() ?: 0))
        Routines.completed(ctx, id)
        return Result.success()
    }
}
