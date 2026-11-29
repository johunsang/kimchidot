package com.kekestudio.kimchi

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kekestudio.kimchi.Prefs.gptKey
import com.kekestudio.kimchi.Prefs.oauthLoggedIn
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** 먼저 하는 추천 하나: 종류·같은 걸 다시 안 하게 하는 열쇠·김치에게 줄 부탁·이유·기본 점수 */
data class Nudge(val kind: String, val key: String, val ask: String, val why: String, val base: Double)

/** 하루 횟수·무시 학습 상태 */
data class NudgeState(
    val day: String = "", val count: Int = 0,
    val ignores: Map<String, Int> = emptyMap(), val pending: Map<String, Long> = emptyMap(), val last: Map<String, Long> = emptyMap(),
) {
    fun json(): JSONObject = JSONObject().put("day", day).put("count", count)
        .put("ignores", JSONObject(ignores)).put("pending", JSONObject(pending)).put("last", JSONObject(last))
    companion object {
        private fun <T> m(o: JSONObject?, get: (JSONObject, String) -> T): Map<String, T> = o?.keys()?.asSequence()?.associateWith { get(o, it) } ?: emptyMap()
        fun of(o: JSONObject) = NudgeState(o.optString("day"), o.optInt("count"),
            m(o.optJSONObject("ignores")) { j, k -> j.optInt(k) }, m(o.optJSONObject("pending")) { j, k -> j.optLong(k) }, m(o.optJSONObject("last")) { j, k -> j.optLong(k) })
    }
}

/**
 * 상황이 맞을 때 먼저 하는 추천(안드로이드 없이 시험 가능).
 * 하루 상한(cap)을 넘지 않고, 알림을 열지 않고 넘긴(무시한) 종류는 점수를 깎고 3번 넘기면 2주 쉰다
 */
object NudgeCore {
    const val CAP = 2
    private const val DAY = 86_400_000L
    /** 같은 열쇠를 다시 하기까지 쉬는 시간 */
    private val GAP = mapOf("lunch" to 20 * 3_600_000L, "dinner" to 20 * 3_600_000L, "restock" to 7 * DAY, "season" to 60 * DAY, "weekend" to 5 * DAY, "trip" to 30 * DAY)

    fun season(month: Int) = when (month) { 3, 4, 5 -> "봄"; 6, 7, 8 -> "여름"; 9, 10, 11 -> "가을"; else -> "겨울" }

    /**
     * 지금 맞는 추천 후보. dow 는 Calendar.DAY_OF_WEEK(1=일 … 7=토).
     * weekendFree: 주말 일정이 비었는지(모르면 null), trip: 7일 안 여행 일정 제목(없으면 null)
     */
    fun candidates(year: Int, month: Int, dom: Int, dow: Int, hour: Int, minute: Int,
                   food: List<String>, style: List<String>, dueBuys: List<String>, weekendFree: Boolean?, trip: String?): List<Nudge> {
        val out = mutableListOf<Nudge>()
        val weekday = dow in Calendar.MONDAY..Calendar.FRIDAY
        val hm = hour * 60 + minute
        val foods = food.take(2).joinToString("·")
        if (hm in (11 * 60 + 10)..(12 * 60 + 10)) out += Nudge("lunch", "lunch:$year-$month-$dom",
            "점심 시간이야. 지금 내 위치 근처에서 ${if (foods.isNotEmpty()) "내가 좋아하는 $foods 위주로 " else ""}점심 먹을 곳 3곳 추천해줘(걸어서 갈 거리, 별점 높은 곳)",
            if (foods.isNotEmpty()) "좋아하는 $foods" else "점심 시간", if (foods.isNotEmpty()) 1.0 else 0.5)
        if (hm in (17 * 60 + 30)..(18 * 60 + 40)) out += Nudge("dinner", "dinner:$year-$month-$dom",
            "저녁 시간이야. 내 위치 근처 ${if (foods.isNotEmpty()) "$foods 위주 " else ""}저녁 맛집 3곳 추천해줘",
            if (foods.isNotEmpty()) "좋아하는 $foods" else "저녁 시간", if (foods.isNotEmpty()) 0.9 else 0.4)
        dueBuys.firstOrNull()?.let { b -> if (hour in 9..20) out += Nudge("restock", "restock:$b",
            "$b 살 때가 된 것 같아. 내가 자주 사는 쇼핑몰에서 $b 최저가 찾아서 보여줘(지난번과 같은 상품 먼저)", "자주 사는 $b · 떨어질 때", 1.2) }
        if (month in listOf(3, 6, 9, 12) && dom <= 10 && hour in 10..21) out += Nudge("season", "season:$year-$month",
            "${season(month)} 옷 바꿀 때야. 내 옷 스타일·사이즈·가격대에 맞는 ${season(month)} 옷 5개 추천해줘",
            if (style.isNotEmpty()) "${style.first()} · ${season(month)}" else "${season(month)} 시작", if (style.isNotEmpty()) 0.9 else 0.5)
        if (weekendFree == true && ((dow == Calendar.FRIDAY && hour in 18..21) || (dow == Calendar.SATURDAY && hour in 9..11))) out += Nudge("weekend", "weekend:$year-$month-${dom - (if (dow == Calendar.SATURDAY) 1 else 0)}",
            "이번 주말 일정이 비어 있어. 내 취향대로 갈 만한 곳 2곳이랑 볼 만한 것(영화·OTT) 2개 추천해줘", "주말 일정 없음", 0.8)
        trip?.let { t -> if (hour in 9..21) out += Nudge("trip", "trip:$t",
            "곧 '$t' 일정이 있어. 그곳에서 내 취향에 맞는 맛집 3곳이랑 갈 만한 곳 2곳 추천해줘", "다가오는 $t", 1.1) }
        return out
    }

    /** 무시한 만큼 줄이기: 1/(1+무시 횟수) */
    fun weight(st: NudgeState, kind: String) = 1.0 / (1 + (st.ignores[kind] ?: 0))

    /** 오늘 할 추천 하나(없으면 null) */
    fun pick(c: List<Nudge>, st0: NudgeState, today: String, now: Long, cap: Int = CAP): Nudge? {
        val st = if (st0.day == today) st0 else st0.copy(day = today, count = 0)
        if (st.count >= cap) return null
        return c.filter { n ->
            val last = st.last[n.key] ?: 0L
            val ign = st.ignores[n.kind] ?: 0
            now - last >= (GAP[n.kind] ?: DAY) &&
                !(ign >= 3 && now - (st.last.filterKeys { it.startsWith(n.kind + ":") }.values.maxOrNull() ?: 0L) < 14 * DAY)
        }.map { it to it.base * weight(st, it.kind) }.filter { it.second >= 0.3 }.maxByOrNull { it.second }?.first
    }

    /** 추천을 보냄: 같은 종류의 지난 추천을 열지 않았으면 무시 1회 */
    fun fired(st0: NudgeState, n: Nudge, today: String, now: Long): NudgeState {
        val st = if (st0.day == today) st0 else st0.copy(day = today, count = 0)
        val ign = st.ignores.toMutableMap(); if (st.pending.containsKey(n.kind)) ign[n.kind] = (ign[n.kind] ?: 0) + 1
        return st.copy(count = st.count + 1, ignores = ign, pending = st.pending + (n.kind to now), last = st.last + (n.key to now))
    }

    /** 사용자가 추천 알림을 열었음 → 그 종류 무시 횟수 0 */
    fun accepted(st: NudgeState, kind: String) = st.copy(ignores = st.ignores - kind, pending = st.pending - kind)
}

/** 1시간마다 상황을 보고, 맞으면 김치가 미리 추천을 준비해 대화에 넣고 알린다 */
object TasteNudge {
    private const val KEY = "taste_nudge"
    private const val ON = "taste_nudge_on"
    private const val NAME = "kimchi-taste-nudge"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)

    fun on(ctx: Context) = sp(ctx).getBoolean(ON, true)
    fun setOn(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean(ON, v).apply(); if (v) schedule(ctx) else WorkManager.getInstance(ctx).cancelUniqueWork(NAME) }
    fun state(ctx: Context) = runCatching { NudgeState.of(JSONObject(sp(ctx).getString(KEY, "{}"))) }.getOrDefault(NudgeState())
    private fun save(ctx: Context, s: NudgeState) = sp(ctx).edit().putString(KEY, s.json().toString()).apply()
    fun todayCount(ctx: Context) = state(ctx).let { if (it.day == today()) it.count else 0 }
    private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.KOREA).format(Date())

    fun schedule(ctx: Context) {
        if (!on(ctx)) return
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<TasteNudgeWorker>(1, TimeUnit.HOURS).build())
    }

    fun accepted(ctx: Context, kind: String) = save(ctx, NudgeCore.accepted(state(ctx), kind))

    /** 주말 일정이 비었는지(권한 없으면 null), 7일 안 여행 일정 제목 */
    private fun calendar(ctx: Context): Pair<Boolean?, String?> {
        if (ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return null to null
        val now = System.currentTimeMillis()
        val titles = mutableListOf<Pair<Long, String>>()
        runCatching {
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath(now.toString()).appendPath((now + 8 * 86_400_000L).toString()).build()
            ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.TITLE), null, null, null)?.use { c ->
                while (c.moveToNext()) titles += c.getLong(0) to (c.getString(1) ?: "")
            }
        }
        val cal = Calendar.getInstance()
        while (cal.get(Calendar.DAY_OF_WEEK) != Calendar.SATURDAY) cal.add(Calendar.DATE, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        val satStart = cal.timeInMillis; val sunEnd = satStart + 2 * 86_400_000L
        val free = titles.none { it.first in satStart until sunEnd }
        val trip = titles.firstOrNull { Regex("여행|출장|✈|항공|호텔|캠핑|휴가").containsMatchIn(it.second) && it.first > now }?.second?.take(20)
        val flight = runCatching { com.kekestudio.kimchi.tools.data.DataWatch.all(ctx).firstOrNull { it.optString("what") == "flight" } }.getOrNull()
            ?.takeIf { f -> runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.KOREA).parse(f.optString("date"))!!.time in now - 86_400_000L..now + 7 * 86_400_000L }.getOrDefault(false) }
        return free to (trip ?: flight?.let { "비행기 ${it.optString("name")}" })
    }

    /** 지금 할 추천을 고른다(시험 통로에서도 씀) */
    fun choose(ctx: Context, now: Long = System.currentTimeMillis(), force: String = ""): Nudge? {
        val c = Calendar.getInstance().apply { timeInMillis = now }
        val all = Taste.all(ctx)
        val food = TasteCore.top(all, "food", now, 2).map { it.value }
        val style = TasteCore.top(all, "style", now, 1).map { it.value }
        val (free, trip) = calendar(ctx)
        val cands = NudgeCore.candidates(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.DAY_OF_WEEK),
            c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), food, style, Taste.dueBuys(ctx, now), free, trip)
        if (force.isNotEmpty()) {
            // 시험: 시각과 상관없이 그 종류 하나(점심 시간으로 가정)
            return cands.firstOrNull { it.kind == force } ?: NudgeCore.candidates(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), Calendar.SATURDAY,
                if (force == "dinner") 18 else if (force == "weekend") 10 else 11, if (force == "lunch") 30 else 0, food, style, Taste.dueBuys(ctx, now).ifEmpty { listOf("생수") }, true, trip ?: "제주 여행")
                .firstOrNull { it.kind == force }
        }
        return NudgeCore.pick(cands, state(ctx), today(), now)
    }

    /** 추천을 미리 준비해 대화에 넣고 알림 */
    fun run(ctx: Context, n: Nudge): String {
        save(ctx, NudgeCore.fired(state(ctx), n, today(), System.currentTimeMillis()))
        Schedules.ensureBrowser(ctx)
        val store = Store(ctx)
        // 대화에 남는 글은 짧게(무엇을 왜 추천하는지만). AI 에게 주는 지시 꼬리는 화면에 남기지 않는다(2026-11-26 테스터 화면에 지시문이 그대로 보임)
        val shown = Msg("user", "[💡 먼저 추천 · ${n.why}] ${n.ask}")
        val ask = Msg("user", shown.text + ". 카드마다 왜 추천했는지 짧게(예: 자주 간 일식 · 4.5★ · 600m) 붙여 줘")
        val reply = runCatching { Agent(ctx, store).run(listOf(ask)) {} }.getOrNull() ?: return ""
        // AI 연결 문제로 추천을 못 만들었으면 대화에 넣지도 알리지도 않는다
        if (reply.say.isBlank() || (reply.actions.length() == 0 && Regex("API 키|로그인").containsMatchIn(reply.say) && reply.say.length < 60)) return ""
        val msgs = store.messages(); msgs.add(shown); msgs.add(Msg("assistant", reply.say, reply.actions, steps = reply.steps.joinToString("\n").let { if (it.isEmpty()) "" else "$it\n\n" }))
        store.saveMessages(msgs)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("taste", ctx.tr(R.string.b_ch_taste), NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, 31, Trusted.main(ctx).putExtra("nudge_kind", n.kind).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val title = ctx.tr(when (n.kind) { "lunch" -> R.string.b_tn_lunch; "dinner" -> R.string.b_tn_dinner; "restock" -> R.string.b_tn_restock; "season" -> R.string.b_tn_season; "weekend" -> R.string.b_tn_weekend; else -> R.string.b_tn_trip })
        runCatching {
            nm.notify(2301, NotificationCompat.Builder(ctx, "taste").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(if (Lang.isKo(ctx)) "$title · ${n.why}" else title)   // why 는 한국어 로직 글이라 다른 언어에선 제목만.setContentText(reply.say.take(80))
                .setStyle(NotificationCompat.BigTextStyle().bigText(reply.say)).setContentIntent(pi).setAutoCancel(true).build())
        }
        return reply.say
    }

    /** 켜져 있고, 지금 고른 AI 가 실제로 연결돼 있고(키·로그인), 사용자가 브라우저에서 가입·로그인하는 중이 아닐 때만.
     *  2026-11-26: 엑사원을 골랐지만 키가 없는 폰에서 추천이 돌아 가입 화면을 다른 곳으로 넘기고 "키를 넣어 주세요"만 남겼다 */
    fun ready(ctx: Context): Boolean {
        if (!on(ctx) || ExaoneSetup.running) return false
        val cur = AiProviders.current(ctx)
        return if (cur == "openai") ctx.oauthLoggedIn || ctx.gptKey.isNotEmpty() else AiProviders.key(ctx, cur).isNotEmpty()
    }
}

class TasteNudgeWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        val ctx = applicationContext
        if (!TasteNudge.ready(ctx)) return androidx.work.ListenableWorker.Result.success()
        runCatching { TasteNudge.choose(ctx)?.let { TasteNudge.run(ctx, it) } }
        return androidx.work.ListenableWorker.Result.success()
    }
}
