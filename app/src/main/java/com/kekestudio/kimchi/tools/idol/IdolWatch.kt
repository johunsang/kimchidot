package com.kekestudio.kimchi.tools.idol

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kekestudio.kimchi.MainActivity
import com.kekestudio.kimchi.Msg
import com.kekestudio.kimchi.Store
import com.kekestudio.kimchi.Taste
import com.kekestudio.kimchi.tr
import com.kekestudio.kimchi.tools.life.LifeStore
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** 좋아하는 가수(폰 안 취향 프로필에만 저장) */
object IdolFans {
    /** 취향 프로필의 음악 중 '최애'로 저장했거나 이름표에 있는 가수 */
    fun list(ctx: Context): List<IdolHit> = runCatching {
        Taste.all(ctx).filter { it.field == "music" && !it.neg && (it.src == SRC || IdolNames.find(it.value.substringBefore("(")) != null) }
            .sortedByDescending { if (it.src == SRC) 1 else 0 }
            .map { t -> IdolNames.find(t.value.replace(Regex("^(.+)\\((.+)\\)$"), "$2 $1")) ?: IdolNames.findOrRaw(t.value) }
            .distinctBy { it.label }.take(6)
    }.getOrDefault(emptyList())

    const val SRC = "최애"
    fun add(ctx: Context, hit: IdolHit) = Taste.note(ctx, "music", hit.saveName, sure = true, src = SRC, w = 3.0)

    /** 사용자 말에서 알아채면 바로 저장(묻지 않음). 저장했으면 그 가수 */
    fun notice(ctx: Context, userText: String?): IdolHit? {
        val t = userText?.takeIf { it.length in 4..200 } ?: return null
        val hit = IdolNames.favoriteFrom(t) ?: return null
        if (list(ctx).any { it.label == hit.label }) return null
        add(ctx, hit); IdolWatch.forgetCache(ctx, hit.label)
        android.util.Log.i("KB", "idol favorite noticed: ${hit.label}")
        return hit
    }
}

/**
 * 김치가 먼저 챙기는 가수 소식(묻지 않고 알아서): 컴백 발표·발매 당일·공연 공지·티켓 오픈 하루 전·10분 전·음방 출연 날·생일·기념일.
 * 3시간마다 돌고, 같은 소식은 한 번만, 하루 알림은 IdolSchedule.CAP 개까지. 예매·결제는 사람이 한다(예매 화면 열기까지만)
 */
object IdolWatch {
    private const val NAME = "kimchi-idol-watch"
    private const val CACHE = "idol_cache"
    private const val SENT = "idol_sent"
    private const val KNOWN = "idol_known"
    private const val DAY = "idol_day"
    private val KST = ZoneId.of("Asia/Seoul")
    @Volatile var testToday: LocalDate? = null
    fun today(): LocalDate = testToday ?: LocalDate.now(KST)

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<IdolWatchWorker>(3, TimeUnit.HOURS).setInitialDelay(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    // ---- 폰 안 캐시(가수별 일정, 3시간) ----
    fun cached(ctx: Context, label: String, maxAgeMs: Long = 3 * 3_600_000L): List<IdolEvent>? {
        val o = LifeStore.obj(ctx, CACHE).optJSONObject(label) ?: return null
        if (System.currentTimeMillis() - o.optLong("at") > maxAgeMs) return null
        val a = o.optJSONArray("ev") ?: return null
        return List(a.length()) { IdolEvent.of(a.getJSONObject(it)) }
    }
    fun keepCache(ctx: Context, label: String, ev: List<IdolEvent>) {
        val all = LifeStore.obj(ctx, CACHE)
        all.put(label, JSONObject().put("at", System.currentTimeMillis()).put("ev", JSONArray(ev.take(40).map { it.json() })))
        LifeStore.putObj(ctx, CACHE, all)
    }
    fun forgetCache(ctx: Context, label: String) = LifeStore.putObj(ctx, CACHE, LifeStore.obj(ctx, CACHE).apply { remove(label) })

    /** 가수 일정(캐시 우선) */
    fun events(ctx: Context, hit: IdolHit, fresh: Boolean = false): List<IdolEvent> {
        if (!fresh) cached(ctx, hit.label)?.let { return IdolSchedule.tidy(it, today()) }
        val ev = IdolApi.schedule(hit, today()).first
        keepCache(ctx, hit.label, ev)
        return ev
    }

    private fun set(ctx: Context, key: String): MutableSet<String> {
        val a = LifeStore.obj(ctx, key).optJSONArray("k") ?: JSONArray()
        return MutableList(a.length()) { a.optString(it) }.toMutableSet()
    }
    private fun keepSet(ctx: Context, key: String, s: Set<String>) = LifeStore.putObj(ctx, key, JSONObject().put("k", JSONArray(s.toList().takeLast(600))))

    /** 오늘 보낸 알림 수(날이 바뀌면 0) */
    fun sentToday(ctx: Context): Int = LifeStore.obj(ctx, DAY).let { if (it.optString("d") == today().toString()) it.optInt("n") else 0 }
    private fun countSent(ctx: Context) = LifeStore.putObj(ctx, DAY, JSONObject().put("d", today().toString()).put("n", sentToday(ctx) + 1))

    /** 브리핑 한 줄(하루 안 캐시 → 없으면 새로 받기 → 그래도 없으면 생일·기념일만) */
    fun briefLine(ctx: Context): String {
        val fans = IdolFans.list(ctx); if (fans.isEmpty()) return ""
        val ev = fans.take(4).flatMap { h -> cached(ctx, h.label, 24 * 3_600_000L) ?: runCatching { events(ctx, h, fresh = true) }.getOrNull() ?: h.idol?.let { IdolSchedule.anniversaries(it, today(), 0) }.orEmpty() }
        val line = IdolSchedule.briefLine(ev, today())
        return "[좋아하는 가수 오늘] " + line.ifEmpty { "일정 없음 (" + fans.joinToString(", ") { it.label } + ")" } + "\n"
    }

    /** 한 번 돌기: 가수마다 일정을 새로 받고, 알릴 것을 골라 대화창(카드)과 알림으로. 티켓 오픈 알람 예약. 보낸 수 */
    fun runOnce(ctx: Context): Int {
        ToolText.bind(ctx)
        val fans = IdolFans.list(ctx); if (fans.isEmpty()) return 0
        val today = today()
        val sent = set(ctx, SENT); val known = set(ctx, KNOWN)
        val store = Store(ctx)
        val cands = mutableListOf<Pair<IdolAlert, IdolHit>>()
        for (h in fans) {
            val first = cached(ctx, h.label, Long.MAX_VALUE) == null
            val ev = runCatching { events(ctx, h, fresh = true) }.onFailure { android.util.Log.w("KB", "idol ${h.label}: ${it.message}") }.getOrNull() ?: continue
            // 처음 본 가수는 이미 나와 있던 일정을 '새 소식'으로 쏟아내지 않는다(저장할 때 카드로 이미 보여 줌)
            if (first) known.addAll(ev.map { it.key })
            IdolSchedule.alerts(ev, today, sent, known).forEach { cands += it to h }
            known.addAll(ev.map { it.key })
            ev.filter { it.kind == "ticket" }.forEach { e -> armTicket(ctx, e) }
        }
        val picked = IdolSchedule.pick(cands.map { it.first }, sentToday(ctx))
        picked.forEachIndexed { i, a ->
            val h = cands.first { it.first === a }.second
            val card = IdolCards.alertCard(h, a, events(ctx, h).take(5))
            val msgs = store.messages(); msgs.add(Msg("assistant", a.title + " · " + a.text, JSONArray().put(card))); store.saveMessages(msgs)
            notify(ctx, a.title, a.text, 2300 + i, a.link)
            countSent(ctx)
        }
        sent.addAll(cands.map { it.first.key })   // 상한에 걸린 것도 같은 날 다시 고르지 않는다
        keepSet(ctx, SENT, sent); keepSet(ctx, KNOWN, known)
        return picked.size
    }

    // ---- 티켓 오픈 알람(하루 전·10분 전) ----
    private fun armTicket(ctx: Context, e: IdolEvent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        IdolSchedule.ticketTimes(e).forEach { (at, tag) ->
            val ms = at.atZone(KST).toInstant().toEpochMilli()
            if (ms <= System.currentTimeMillis()) return@forEach
            val title = if (tag == "m10") ctx.tr(R.string.t_iw_m10, e.artist) else ctx.tr(R.string.t_iw_d1, e.artist, e.time?.let { " %02d:%02d".format(it.hour, it.minute) } ?: "")
            val i = Intent(ctx, IdolAlarmReceiver::class.java).putExtra("key", "$tag:${e.key}").putExtra("title", "🎟 $title")
                .putExtra("text", e.title).putExtra("link", e.link)
            val pi = PendingIntent.getBroadcast(ctx, ("$tag:${e.key}").hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val exact = android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            runCatching { if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi) }
        }
    }

    /** 알람이 울림: 급한 알림이라 상한 마지막 자리까지 쓴다. 같은 key 는 한 번만 */
    fun fireTicket(ctx: Context, key: String, title: String, text: String, link: String) {
        val sent = set(ctx, SENT); if (key in sent) return
        if (!IdolSchedule.allow(sentToday(ctx), urgent = true)) return
        sent.add(key); keepSet(ctx, SENT, sent); countSent(ctx)
        val store = Store(ctx)
        val card = JSONObject().put("type", "idol").put("title", title).put("source", ctx.tr(R.string.t_iw_src)).put("items", JSONArray())
            .put("buttons", JSONArray().apply { if (link.isNotBlank()) put(JSONObject().put("label", "🎟 " + ctx.tr(R.string.t_iw_open)).put("url", link)) })
        val msgs = store.messages(); msgs.add(Msg("assistant", "$title · $text (${ctx.tr(R.string.t_iw_self)})", JSONArray().put(card))); store.saveMessages(msgs)
        notify(ctx, title, "$text · ${ctx.tr(R.string.t_iw_tap)}", 2390, link, high = true)
    }

    fun notify(ctx: Context, title: String, text: String, id: Int, link: String = "", high: Boolean = false) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val ch = if (high) "idol_ticket" else "idol"
        nm.createNotificationChannel(NotificationChannel(ch, ctx.tr(if (high) R.string.t_ch_idol_ticket else R.string.t_ch_idol), if (high) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT))
        val open = com.kekestudio.kimchi.Trusted.main(ctx).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).apply { if (link.isNotBlank()) putExtra("idol_open", link) }
        val pi = PendingIntent.getActivity(ctx, 2300 + id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching {
            nm.notify(id, NotificationCompat.Builder(ctx, ch).setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi).setAutoCancel(true).build())
        }
    }
}

class IdolWatchWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        runCatching { IdolWatch.runOnce(applicationContext) }.onFailure { android.util.Log.w("KB", "idol watch: ${it.message}") }
        return Result.success()
    }
}

class IdolAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val app = ctx.applicationContext; val pr = goAsync()
        Thread { runCatching { IdolWatch.fireTicket(app, i.getStringExtra("key").orEmpty(), i.getStringExtra("title").orEmpty(), i.getStringExtra("text").orEmpty(), i.getStringExtra("link").orEmpty()) }; pr.finish() }.start()
    }
}
