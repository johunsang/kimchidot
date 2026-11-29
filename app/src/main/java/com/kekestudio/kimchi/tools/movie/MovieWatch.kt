package com.kekestudio.kimchi.tools.movie

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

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
import com.kekestudio.kimchi.MainActivity
import com.kekestudio.kimchi.Msg
import com.kekestudio.kimchi.Store
import com.kekestudio.kimchi.tools.life.LifeStore
import com.kekestudio.kimchi.tr
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.IsoFields
import java.util.concurrent.TimeUnit

/**
 * 김치가 먼저 챙기는 영화·OTT 소식(묻지 않고 알아서):
 * ① 내 OTT 에 좋아할 만한 신작 ② 보던 시리즈 새 시즌 ③ 기다리던 영화 개봉일 ④ 금요일 저녁 '이번 주말 볼 만한 거'.
 * 6시간마다 돌고, 같은 소식은 한 번만 알린다. 결제·구독은 사람이 한다
 */
object MovieWatch {
    private const val NAME = "kimchi-movie-watch"
    private const val SENT = "movie_watch_sent"
    private const val WAIT = "movie_wait"

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<MovieWatchWorker>(6, TimeUnit.HOURS).setInitialDelay(20, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    // ---- 기다리는 영화(개봉 예정) ----
    fun waits(ctx: Context) = LifeStore.list(ctx, WAIT)
    fun addWait(ctx: Context, title: String, date: String): String {
        val l = waits(ctx).filterNot { MovieParse.norm(it.optString("title")) == MovieParse.norm(title) }
        LifeStore.save(ctx, WAIT, l + JSONObject().put("title", title.trim()).put("date", date.take(10)))
        return "개봉 기다림 기억: $title" + if (date.isNotBlank()) " ($date)" else ""
    }

    // ---- 순수 판단(단위 테스트 대상) ----
    /** 오늘 알릴 개봉작: 날짜가 오늘이거나 지났는데 아직 안 알린 것, 또는 박스오피스에 올라온 것 */
    fun dueWaits(waits: List<JSONObject>, today: LocalDate, boxTitles: List<String>, sent: Set<String>): List<JSONObject> = waits.filter { w ->
        val key = "wait:" + MovieParse.norm(w.optString("title"))
        if (key in sent) return@filter false
        val d = runCatching { LocalDate.parse(w.optString("date").take(10)) }.getOrNull()
        (d != null && !d.isAfter(today) && d.isAfter(today.minusDays(14))) || boxTitles.any { MovieParse.norm(it) == MovieParse.norm(w.optString("title")) }
    }

    /** 신작 중 좋아할 만한 것: 본 것·알린 것 빼고, 좋아한 장르와 겹치거나 평점 7.5 이상 */
    fun pickNew(shows: List<JSONObject>, likedGenres: Set<Int>, seen: List<String>, sent: Set<String>, n: Int = 3): List<JSONObject> {
        val seenN = seen.map { MovieParse.norm(it) }.toSet()
        return shows.filter { o ->
            val t = MovieParse.saTitle(o)
            "new:" + o.optString("id").ifBlank { t.title } !in sent && MovieParse.norm(t.title) !in seenN && MovieParse.norm(t.original) !in seenN && t.poster.isNotBlank() &&
                (MovieParse.saGenreIds(o).any { it in likedGenres } || t.rating >= 7.5)
        }.sortedByDescending { MovieParse.saGenreIds(it).count { g -> g in likedGenres } * 3 + MovieParse.saTitle(it).rating }.take(n)
    }

    /** 보던 시리즈의 새 시즌: 기억의 '🎬 보는 중: 제목' 과 신작(시즌) 목록 제목이 같으면 */
    fun newSeasons(seasons: List<JSONObject>, watching: List<String>, sent: Set<String>): List<JSONObject> {
        val w = watching.map { MovieParse.norm(it) }.toSet()
        return seasons.filter { o ->
            val t = MovieParse.saTitle(o)
            (MovieParse.norm(t.title) in w || MovieParse.norm(t.original) in w) && "season:" + o.optString("id") + ":" + o.optInt("seasonCount") !in sent
        }
    }

    /** 금요일 17시 뒤, 이번 주에 아직 안 보냈으면 '주말 볼 만한 거' */
    fun weekendTime(now: LocalDateTime, sent: Set<String>) =
        now.dayOfWeek == DayOfWeek.FRIDAY && now.hour >= 17 && "weekend:" + now.toLocalDate().get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) !in sent

    /** 기억의 '🎬 보는 중: 제목' */
    fun watching(memories: List<String>) = memories.mapNotNull { Regex("🎬\\s*보는\\s*중\\s*[:：]\\s*(.+)").find(it)?.groupValues?.get(1)?.trim() }

    // ---- 실행 ----
    private fun sent(ctx: Context): MutableSet<String> {
        val a = LifeStore.obj(ctx, SENT).optJSONArray("k") ?: JSONArray()
        return MutableList(a.length()) { a.optString(it) }.toMutableSet()
    }
    private fun keep(ctx: Context, s: Set<String>) = LifeStore.putObj(ctx, SENT, JSONObject().put("k", JSONArray(s.toList().takeLast(400))))

    /** 한 번 돌기: 알릴 것을 모아 대화창(포스터 카드)과 알림으로. 보낸 개수 */
    fun runOnce(ctx: Context, now: LocalDateTime = LocalDateTime.now()): Int {
        val store = Store(ctx)
        val mem = store.memories()
        val taste = RecoAsk.taste(mem)
        val sent = sent(ctx)
        val mine = taste.myOtt.mapNotNull { Ott.get(it)?.saId }.ifEmpty { listOf("netflix") }
        val likedGenres = taste.liked.take(5).flatMap { t -> runCatching { MovieParse.saBest(MovieApi.saSearch(ctx, t), t)?.let { MovieParse.saGenreIds(it) } }.getOrNull().orEmpty() }.toSet()
        var count = 0
        fun post(title: String, text: String, cards: List<JSONObject>, keys: List<String>) {
            val card = JSONObject().put("type", "movies").put("title", title).put("source", "Streaming Availability(Movie of the Night)").put("items", JSONArray(cards))
            val msgs = store.messages(); msgs.add(Msg("assistant", text, if (cards.isEmpty()) JSONArray() else JSONArray().put(card))); store.saveMessages(msgs)
            notify(ctx, title, text, 2100 + count)
            sent.addAll(keys); count++
        }

        // ① 내 OTT 신작
        val fresh = mine.flatMap { cat -> runCatching { MovieApi.saNew(ctx, cat) }.getOrDefault(emptyList()).map { it.second } }
        pickNew(fresh, likedGenres, taste.seen, sent).takeIf { it.isNotEmpty() }?.let { l ->
            post("🆕 " + ctx.tr(R.string.t_mw_new), ctx.tr(R.string.t_mw_new_text, l.joinToString(", ") { MovieParse.saTitle(it).title }), l.map { MovieParse.saCard(it, note = ctx.tr(R.string.t_mw_note_new)) },
                l.map { "new:" + it.optString("id").ifBlank { MovieParse.saTitle(it).title } })
        }
        // ② 보던 시리즈 새 시즌
        val watch = watching(mem)
        if (watch.isNotEmpty()) {
            val seasons = mine.flatMap { cat -> runCatching { MovieApi.saNew(ctx, cat, "tv", "season") }.getOrDefault(emptyList()).map { it.second } }
            newSeasons(seasons, watch, sent).forEach { o ->
                val t = MovieParse.saTitle(o)
                post("📺 " + ctx.tr(R.string.t_mw_season, t.title), ctx.tr(R.string.t_mw_season_text, t.title), listOf(MovieParse.saCard(o, note = ctx.tr(R.string.t_mw_note_season))), listOf("season:" + o.optString("id") + ":" + o.optInt("seasonCount")))
            }
        }
        // ③ 기다리던 영화 개봉
        val box = runCatching { MovieApi.boxoffice(ctx).map { it.title } }.getOrDefault(emptyList())
        dueWaits(waits(ctx), now.toLocalDate(), box, sent).forEach { w ->
            val t = w.optString("title")
            post("🎟 " + ctx.tr(R.string.t_mw_open, t), ctx.tr(R.string.t_mw_open_text, t), emptyList(), listOf("wait:" + MovieParse.norm(t)))
        }
        // ④ 금요일 저녁 주말 추천(내 OTT 평점순, 본 것 빼기)
        if (weekendTime(now, sent)) {
            val genres = likedGenres.mapNotNull { MovieParse.saGenre(it) }.distinct().take(2)
            val l = runCatching { MovieApi.saFilters(ctx, genres, "movie", mine.joinToString(",")) }.getOrDefault(emptyList())
                .filter { o -> taste.seen.none { MovieParse.norm(it) == MovieParse.norm(MovieParse.saTitle(o).title) } && MovieParse.saTitle(o).poster.isNotBlank() }.take(4)
            val key = "weekend:" + now.toLocalDate().get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
            if (l.isNotEmpty()) post("🍿 " + ctx.tr(R.string.t_mw_weekend), ctx.tr(R.string.t_mw_weekend_text, l.joinToString(", ") { MovieParse.saTitle(it).title }), l.map { MovieParse.saCard(it) }, listOf(key))
            else sent.add(key)
        }
        keep(ctx, sent)
        return count
    }

    private fun notify(ctx: Context, title: String, text: String, id: Int) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("movie", ctx.tr(R.string.t_ch_movie), NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, 21, com.kekestudio.kimchi.Trusted.main(ctx), PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            nm.notify(id, NotificationCompat.Builder(ctx, "movie").setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi).setAutoCancel(true).build())
        }
    }
}

class MovieWatchWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        runCatching { MovieWatch.runOnce(applicationContext) }.onFailure { android.util.Log.w("KB", "movie watch: ${it.message}") }
        return Result.success()
    }
}
