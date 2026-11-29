package com.kekestudio.kimchi.tools.idol

import com.kekestudio.kimchi.tools.data.KimchiData
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** 앨범 한 장 */
data class Album(val title: String, val date: LocalDate?, val image: String, val link: String, val kind: String = "", val src: String = "")

/**
 * 가수 자료 받기. 서버(data.gimchi.app /q/idol, 키는 서버 secret)에는 가수 이름(공개 검색어)만 보낸다.
 * 서버가 없거나 실패하면 앨범만 iTunes(키 없음)로 바로 찾는다. 뉴스·공연은 서버로만(네이버·KOPIS 키는 서버에만)
 */
object IdolApi {
    private val http = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()
    private val KST = ZoneId.of("Asia/Seoul")
    @Volatile private var downUntil = 0L

    /** 서버 조회. 실패하면 null(10분 쉬기) */
    fun server(what: String, name: String, extra: Map<String, String> = emptyMap()): JSONObject? {
        if (System.currentTimeMillis() < downUntil) return null
        return runCatching { KimchiData.get("idol", mapOf("what" to what, "name" to name) + extra) }
            .onFailure { if (it.message?.contains("404") == true || it.message?.contains("키 없음") == true) downUntil = System.currentTimeMillis() + 600_000 }
            .getOrNull()
    }

    // ---- 순수 파싱(단위 테스트) ----
    fun strip(s: String) = s.replace(Regex("<[^>]+>"), "").replace("&quot;", "\"").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&#39;", "'").replace("&apos;", "'").trim()

    /** 제목에 그 가수 이름이 "아이유도 살았던", "아이유처럼"처럼 곁들이로만 나오나(다른 사람 기사) */
    private val SIDE = "\\s*(?:처럼|만큼|급|보다|등|같은|닮은|닮은꼴|뺨치는|못지않은|에\\s*(?:안|못)\\s*꿀린|에\\s*(?:안|못)\\s*밀리는|(?:와|과|랑|이랑)\\s*비교|(?:·\\s*[가-힣A-Za-z]+)*(?:을|를)?\\s*(?:제쳤|제치|꺾었|꺾고|눌렀|누르고|넘어섰|넘어서)|(?:이|가|도)?\\s*(?:살던|살았던|거주한|거주했던|다녀간|반한|극찬한|응원한|찜한))"
    fun sideOnly(title: String, hit: IdolHit): Boolean {
        val names = (listOfNotNull(hit.idol?.ko, hit.idol?.en, hit.member?.ko, hit.raw.takeIf { hit.idol == null }) + hit.idol?.alias.orEmpty())
            .filter { it.length >= 2 }.distinct()
        var all = 0; var side = 0
        for (n in names) {
            val e = Regex.escape(n)
            all += Regex(e, RegexOption.IGNORE_CASE).findAll(title).count()
            side += Regex(e + SIDE, RegexOption.IGNORE_CASE).findAll(title).count()
        }
        return all > 0 && side == all
    }

    fun aboutNews(title: String, desc: String, hit: IdolHit): Boolean {
        if (IdolNames.about(title, hit) && !sideOnly(title, hit)) return true
        if (!IdolNames.about(desc, hit)) return false
        val others = IdolNames.mentioned(title).any { it != hit.idol }
        val keys = listOfNotNull(hit.idol?.ko, hit.member?.ko, hit.raw.takeIf { hit.idol == null }).map(IdolNames::norm).filter { it.length >= 2 }
        val times = keys.maxOfOrNull { k -> IdolNames.norm(desc).windowed(k.length).count { it == k } } ?: 0
        // 본문이 그 가수를 주어로 말해야 한다("아이유가 …", "아이유는 …"). 이름 나열("설인아, 아이유, 하지원")·피처링 "(Feat. 아이유)"는 남의 기사
        val names = listOfNotNull(hit.idol?.ko, hit.member?.ko, hit.raw.takeIf { hit.idol == null }).filter { it.length >= 2 }
        val subject = names.any { n -> Regex(Regex.escape(n) + "(?:가|는|이|은|도)\\s").containsMatchIn(desc) }
        return !others && times >= 2 && subject
    }

    /** 서버 news 행: {title, link, date(YYYY-MM-DD), desc} */
    fun parseNews(o: JSONObject?, hit: IdolHit): List<IdolEvent> {
        val rows = o?.optJSONArray("rows") ?: return emptyList()
        return List(rows.length()) { rows.getJSONObject(it) }.mapNotNull { r ->
            val t = strip(r.optString("title")); val d = strip(r.optString("desc"))
            // 제목에 그 가수가 있어야 한다. 본문에만 스치듯 나온 기사(다른 가수 기사에 이웃·선배로 한 번 언급)는 뺀다
            // (2026-11-20: 아이유 카드에 데이식스·빅뱅 기사가 섞였다)
            if (!aboutNews(t, d, hit)) return@mapNotNull null
            val pub = runCatching { LocalDate.parse(r.optString("date").take(10)) }.getOrNull() ?: return@mapNotNull null
            IdolSchedule.fromNews(t, d, r.optString("link"), pub, hit.label, r.optString("src").ifBlank { "네이버 뉴스" })
        }
    }

    /** 서버 albums 행 또는 iTunes 결과 → 앨범(새 것 먼저). 같은 제목(deluxe·remix 등 변형)은 하나만 */
    fun parseAlbums(o: JSONObject?): List<Album> {
        val rows = o?.optJSONArray("rows") ?: o?.optJSONArray("results") ?: return emptyList()
        val out = List(rows.length()) { rows.getJSONObject(it) }.mapNotNull { r ->
            val title = r.optString("title").ifBlank { r.optString("collectionName") }.ifBlank { return@mapNotNull null }
            val date = runCatching { LocalDate.parse((r.optString("date").ifBlank { r.optString("releaseDate") }).take(10)) }.getOrNull()
            val img = r.optString("image").ifBlank { r.optString("artworkUrl100").replace("100x100bb", "600x600bb") }
            val kind = r.optString("kind").ifBlank { r.optString("collectionType") }.let { k ->
                when { title.contains("Single", true) || k.equals("single", true) -> "싱글"; Regex("EP|mini", RegexOption.IGNORE_CASE).containsMatchIn(title) -> "미니"; Regex("\\d(?:st|nd|rd|th) Album|Full", RegexOption.IGNORE_CASE).containsMatchIn(title) -> "정규"; else -> "" } }
            // "Unknown Planet - Single" → 종류(싱글·미니)는 따로 보이니 제목 끝의 영어 꼬리는 뺀다(카드 윗줄이 "Singl"로 잘렸다)
            Album(title.replace(Regex("\\s+-\\s+(Single|EP)$", RegexOption.IGNORE_CASE), ""), date, img, r.optString("link").ifBlank { r.optString("collectionViewUrl").substringBefore("?") }, kind,
                r.optString("src").ifBlank { if (r.has("collectionName")) "iTunes" else "Spotify" })
        }
        // 같은 앨범 변형(Remixes·Deluxe 등)은 하나로: 표지 있는 것·짧은 제목 먼저
        return out.groupBy { IdolNames.norm(it.title.replace(Regex("\\s*[-(\\[].*$"), "")) }.values
            .map { g -> g.sortedWith(compareBy({ it.image.isBlank() }, { it.title.length })).first() }
            .sortedByDescending { it.date?.toEpochDay() ?: 0 }
    }

    /** iTunes 에서 이 가수 것만(이름이 같아야 함: 다른 가수 피처링 앨범 빼기) */
    fun onlyArtist(o: JSONObject, en: String, ko: String): JSONObject {
        val a = o.optJSONArray("results") ?: return o
        val keep = JSONArray()
        for (i in 0 until a.length()) a.getJSONObject(i).let { r ->
            val n = IdolNames.norm(r.optString("artistName"))
            if (n == IdolNames.norm(en) || n == IdolNames.norm(ko) || n.startsWith(IdolNames.norm(en) + "&")) keep.put(r)
        }
        return JSONObject().put("results", keep)
    }

    /** 서버 concerts 행(KOPIS): {title, from, to, place, image, link, state} */
    fun parseConcerts(o: JSONObject?, artist: String): List<IdolEvent> {
        val rows = o?.optJSONArray("rows") ?: return emptyList()
        return List(rows.length()) { rows.getJSONObject(it) }.mapNotNull { r ->
            val d = runCatching { LocalDate.parse(r.optString("from").replace(".", "-").take(10)) }.getOrNull() ?: return@mapNotNull null
            IdolEvent("concert", artist, strip(r.optString("title")), d, null, r.optString("link"), r.optString("image"), r.optString("src").ifBlank { "KOPIS" }, r.optString("place"))
        }
    }

    // ---- 실제 받기 ----
    fun news(hit: IdolHit, topic: String = ""): List<IdolEvent> =
        parseNews(server("news", hit.newsQuery + if (topic.isNotBlank()) " $topic" else ""), hit)

    fun albums(hit: IdolHit): List<Album> {
        parseAlbums(server("albums", hit.musicQuery, mapOf("ko" to (hit.idol?.ko ?: "")))).takeIf { it.isNotEmpty() }?.let { return it }
        val q = URLEncoder.encode(hit.musicQuery, "UTF-8")
        val raw = runCatching { http.newCall(Request.Builder().url("https://itunes.apple.com/search?term=$q&entity=album&limit=60").build()).execute().use { it.body?.string() } }.getOrNull() ?: return emptyList()
        return parseAlbums(runCatching { onlyArtist(JSONObject(raw), hit.musicQuery, hit.idol?.ko ?: hit.raw) }.getOrNull())
    }

    /** 공연 목록(KOPIS) 조회는 뺐다(2026-11-14 사용자 지시 "가수 공연도": 서버에 키가 없어 빈 답). 공연·티켓 공지는 뉴스에서 읽은 일정으로만 잡는다 */
    @Suppress("UNUSED_PARAMETER")
    fun concerts(hit: IdolHit): List<IdolEvent> = emptyList()

    /** 이번 주 음방 라인업(서버가 네이버 뉴스에서 라인업 기사만 모음) → 방송별 이름표 가수 */
    fun lineup(today: LocalDate = LocalDate.now(KST)): List<Pair<MusicShow, List<String>>> {
        val o = server("shows", "lineup") ?: return emptyList()
        val rows = o.optJSONArray("rows") ?: return emptyList()
        return lineupFrom(List(rows.length()) { rows.getJSONObject(it) }.map { strip(it.optString("title")) + " " + strip(it.optString("desc")) }, today)
    }

    /** 라인업 기사 글들 → 방송마다 나온 가수(순수) */
    fun lineupFrom(texts: List<String>, today: LocalDate): List<Pair<MusicShow, List<String>>> =
        IdolSchedule.SHOWS.mapNotNull { s ->
            val names = texts.filter { t -> s.keys.any { t.contains(it, true) } && Regex("라인업|출연|무대|컴백").containsMatchIn(t) }
                .flatMap { IdolNames.mentioned(it) }.map { it.ko }.distinct()
            if (names.isEmpty()) null else s to names
        }.sortedBy { IdolSchedule.nextDay(today, it.first.day) }

    /** 이 가수의 앞으로 일정 전부: 뉴스(발표·공연·티켓·음방) + KOPIS 공연 + 새 앨범(발매 예정 포함) + 생일·기념일 */
    fun schedule(hit: IdolHit, today: LocalDate = LocalDate.now(KST), withAlbums: Boolean = true): Pair<List<IdolEvent>, List<Album>> {
        val ev = mutableListOf<IdolEvent>()
        ev += news(hit)
        ev += news(hit, "콘서트 티켓").filter { it.kind != "news" }
        ev += concerts(hit)
        val al = if (withAlbums) albums(hit) else emptyList()
        al.filter { it.date != null && !it.date.isBefore(today.minusDays(1)) }.forEach { a ->
            ev += IdolEvent(if (a.date!!.isAfter(today)) "comeback" else "release", hit.label, a.title, a.date, null, a.link, a.image, a.src)
        }
        hit.idol?.let { i -> ev += IdolSchedule.anniversaries(i, today, 30).filter { e -> hit.member == null || i.solo || e.kind == "anniversary" || e.title.startsWith(hit.member.ko) } }
        return IdolSchedule.tidy(ev, today) to al
    }
}
