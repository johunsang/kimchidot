package com.kekestudio.kimchi.tools.movie

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** 작품 하나(영화·시리즈) — 카드 한 장 */
data class Title(
    val id: Int, val kind: String, val title: String, val original: String = "", val year: String = "",
    val poster: String = "", val rating: Double = 0.0, val votes: Int = 0, val genres: List<Int> = emptyList(),
    val overview: String = "", val popularity: Double = 0.0, val date: String = "",
)

/** 볼 수 있는 곳 하나: kind = 구독|대여|구매|무료 */
data class Provider(val name: String, val kind: String)

/** TMDB·KOBIS·넷플릭스 Top 10 자료 정리(네트워크 없음 — 단위 테스트 대상) */
object MovieParse {
    const val IMG = "https://image.tmdb.org/t/p/w342"

    /** TMDB 장르 번호 → 한국어 */
    val GENRE = mapOf(28 to "액션", 12 to "모험", 16 to "애니", 35 to "코미디", 80 to "범죄", 99 to "다큐", 18 to "드라마",
        10751 to "가족", 14 to "판타지", 36 to "역사", 27 to "공포", 10402 to "음악", 9648 to "미스터리", 10749 to "로맨스",
        878 to "SF", 53 to "스릴러", 10752 to "전쟁", 37 to "서부", 10759 to "액션", 10765 to "SF", 10762 to "키즈", 10764 to "예능", 10767 to "토크", 10768 to "전쟁")

    /** 비교용: 띄어쓰기·기호·대소문자 무시 */
    fun norm(s: String) = s.lowercase().replace(Regex("[\\s:·,.!?'\"()\\[\\]<>＜＞~\\-–—]"), "")

    fun title(o: JSONObject, kindHint: String = ""): Title? {
        val kind = o.optString("media_type").ifEmpty { kindHint.ifEmpty { if (o.has("first_air_date") || o.has("name")) "tv" else "movie" } }
        if (kind != "movie" && kind != "tv") return null
        val date = o.optString(if (kind == "tv") "first_air_date" else "release_date")
        val g = o.optJSONArray("genre_ids")?.let { a -> List(a.length()) { a.optInt(it) } }
            ?: o.optJSONArray("genres")?.let { a -> List(a.length()) { a.getJSONObject(it).optInt("id") } } ?: emptyList()
        return Title(o.optInt("id"), kind, o.optString(if (kind == "tv") "name" else "title"),
            o.optString(if (kind == "tv") "original_name" else "original_title"), date.take(4),
            o.optString("poster_path").takeIf { it.startsWith("/") }?.let { IMG + it }.orEmpty(),
            o.optDouble("vote_average", 0.0).let { if (it.isNaN()) 0.0 else it }, o.optInt("vote_count"), g, o.optString("overview"),
            o.optDouble("popularity", 0.0).let { if (it.isNaN()) 0.0 else it }, date)
    }

    fun results(json: String, kindHint: String = ""): List<Title> {
        val a = runCatching { JSONObject(json).optJSONArray("results") }.getOrNull() ?: JSONArray()
        return List(a.length()) { a.getJSONObject(it) }.mapNotNull { title(it, kindHint) }.filter { it.id > 0 && it.title.isNotBlank() }
    }

    /** 검색 결과에서 가장 맞는 것: 제목 똑같음(+연도) > 제목 포함 > 인기순 첫째. kind 를 주면 그 종류만 */
    fun best(list: List<Title>, query: String, year: String = "", kind: String = ""): Title? {
        val l = list.filter { kind.isEmpty() || it.kind == kind }.ifEmpty { return null }
        val q = norm(query)
        fun exact(t: Title) = norm(t.title) == q || norm(t.original) == q
        val y = year.take(4)
        return l.firstOrNull { exact(it) && (y.isEmpty() || it.year == y) }
            ?: l.filter { exact(it) }.maxByOrNull { it.votes }
            ?: l.firstOrNull { y.isNotEmpty() && it.year == y && norm(it.title).contains(q) }
            ?: l.filter { norm(it.title).contains(q) || norm(it.original).contains(q) }.maxByOrNull { it.popularity }
            ?: l.first()
    }

    /** OTT 이름을 한국에서 부르는 이름으로(목록은 Ott). 구글 플레이는 대여·구매용으로만. 모르는 곳은 null(카드에 안 넣음) */
    fun service(raw: String): String? = Ott.fromProvider(raw)?.name ?: if (raw.lowercase().contains("google play")) "구글 플레이" else null

    /** 사용자 말의 OTT 이름 → 우리 이름 */
    fun serviceWord(s: String): String? = Ott.word(s)?.name

    /** 볼 수 있는 곳 앱 패키지(카드 버튼이 앱을 연다) */
    val APP: Map<String, String> = Ott.ALL.associate { it.name to it.pkg }

    /** watch/providers 의 한국(KR) 칸 → 구독 먼저, 같은 서비스는 한 번만 */
    fun providers(watch: JSONObject?): List<Provider> {
        val kr = watch?.optJSONObject("results")?.optJSONObject("KR") ?: watch?.optJSONObject("KR") ?: return emptyList()
        val out = mutableListOf<Provider>()
        listOf("flatrate" to "구독", "free" to "무료", "ads" to "무료", "rent" to "대여", "buy" to "구매").forEach { (k, label) ->
            val a = kr.optJSONArray(k) ?: return@forEach
            for (i in 0 until a.length()) {
                val name = service(a.getJSONObject(i).optString("provider_name")) ?: continue
                if (out.none { it.name == name }) out.add(Provider(name, label))
            }
        }
        return out
    }

    /** 예고편: 유튜브 Trailer(한국어 먼저) > Teaser */
    fun trailer(videos: JSONObject?): String {
        val a = videos?.optJSONArray("results") ?: return ""
        val l = List(a.length()) { a.getJSONObject(it) }.filter { it.optString("site") == "YouTube" && it.optString("key").isNotBlank() }
        val v = l.firstOrNull { it.optString("type") == "Trailer" && it.optString("iso_639_1") == "ko" }
            ?: l.firstOrNull { it.optString("type") == "Trailer" } ?: l.firstOrNull { it.optString("type") == "Teaser" } ?: l.firstOrNull()
        return v?.let { "https://www.youtube.com/watch?v=" + it.optString("key") }.orEmpty()
    }

    /** 한국 관람 등급(영화 release_dates / 시리즈 content_ratings) */
    fun certKr(o: JSONObject): String {
        o.optJSONObject("release_dates")?.optJSONArray("results")?.let { a ->
            for (i in 0 until a.length()) { val r = a.getJSONObject(i); if (r.optString("iso_3166_1") == "KR") {
                val d = r.optJSONArray("release_dates") ?: continue
                for (j in 0 until d.length()) d.getJSONObject(j).optString("certification").takeIf { it.isNotBlank() }?.let { return grade(it) }
            } }
        }
        o.optJSONObject("content_ratings")?.optJSONArray("results")?.let { a ->
            for (i in 0 until a.length()) { val r = a.getJSONObject(i); if (r.optString("iso_3166_1") == "KR") r.optString("rating").takeIf { it.isNotBlank() }?.let { return grade(it) } }
        }
        return ""
    }
    private fun grade(c: String) = when (c.uppercase()) { "ALL", "0" -> "전체"; "12" -> "12세"; "15" -> "15세"; "18", "19", "R", "청소년관람불가" -> "청불"; else -> c }

    /** 상세(append_to_response=credits,videos,watch/providers,release_dates|content_ratings) → 카드 한 장 */
    fun detail(json: String, kind: String, inTheaters: Boolean = false): JSONObject? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (o.optInt("id") == 0) return null
        val t = title(o, kind) ?: return null
        val runtime = if (kind == "tv") o.optJSONArray("episode_run_time")?.optInt(0) ?: 0 else o.optInt("runtime")
        val credits = o.optJSONObject("credits") ?: o.optJSONObject("aggregate_credits")
        val cast = credits?.optJSONArray("cast")?.let { a -> List(minOf(a.length(), 4)) { a.getJSONObject(it).optString("name") } }.orEmpty().filter { it.isNotBlank() }
        val crew = credits?.optJSONArray("crew")?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty()
        val director = if (kind == "tv") o.optJSONArray("created_by")?.let { a -> List(a.length()) { a.getJSONObject(it).optString("name") } }.orEmpty().take(2)
            else crew.filter { it.optString("job") == "Director" }.map { it.optString("name") }.distinct().take(2)
        val seasons = if (kind == "tv") o.optInt("number_of_seasons") else 0
        val imdb = o.optString("imdb_id").ifEmpty { o.optJSONObject("external_ids")?.optString("imdb_id").orEmpty() }
        return card(t, runtime, certKr(o), director, cast, providers(o.optJSONObject("watch/providers")), trailer(o.optJSONObject("videos")), inTheaters, seasons)
            .put("imdb", imdb.takeIf { it.startsWith("tt") }.orEmpty())
    }

    /** OMDb 응답 → IMDb 평점(10점), 로튼토마토(%), 메타크리틱(100점). 없는 값은 "" */
    data class Scores(val imdb: String, val rt: String, val mc: String)
    fun omdb(json: String): Scores? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (o.optString("Response") != "True") return null
        fun ok(v: String) = v.takeIf { it.isNotBlank() && it != "N/A" }.orEmpty()
        val r = o.optJSONArray("Ratings")
        val rs = if (r == null) emptyMap() else List(r.length()) { r.getJSONObject(it) }.associate { it.optString("Source") to it.optString("Value") }
        return Scores(ok(o.optString("imdbRating")), ok(rs["Rotten Tomatoes"].orEmpty()), ok(o.optString("Metascore")).ifEmpty { ok(rs["Metacritic"].orEmpty()).substringBefore("/") })
    }
    /** 카드에 점수 붙이기(카드 JSON 을 그대로 고친다) */
    fun withScores(card: JSONObject, s: Scores?): JSONObject {
        if (s == null) return card
        return card.put("imdb_rating", s.imdb).put("rt", s.rt).put("mc", s.mc)
    }
    /** 평점 한 줄: IMDb ⭐ 8.5 · 🍅 99% · Ⓜ 96 · TMDB 8.5 */
    fun scoreLine(c: JSONObject) = listOfNotNull(
        c.optString("imdb_rating").takeIf { it.isNotBlank() }?.let { "IMDb ⭐ $it" },
        c.optString("rt").takeIf { it.isNotBlank() }?.let { "🍅 $it" },
        c.optString("mc").takeIf { it.isNotBlank() }?.let { "Ⓜ $it" },
        c.optString("rating").takeIf { it.isNotBlank() }?.let { "${c.optString("rating_src").ifBlank { "TMDB" }} $it" }).joinToString(" · ")

    fun runtimeText(min: Int) = when { min <= 0 -> ""; min < 60 -> "${min}분"; min % 60 == 0 -> "${min / 60}시간"; else -> "${min / 60}시간 ${min % 60}분" }

    /** 카드 한 장 JSON(MoviesCard 가 그린다) */
    fun card(t: Title, runtime: Int = 0, cert: String = "", director: List<String> = emptyList(), cast: List<String> = emptyList(),
             providers: List<Provider> = emptyList(), trailer: String = "", inTheaters: Boolean = false, seasons: Int = 0, note: String = "", rank: Int = 0): JSONObject {
        val g = t.genres.mapNotNull { GENRE[it] }.distinct().take(2).joinToString("·")
        val meta = listOf(t.year, g, if (t.kind == "tv") (if (seasons > 0) "시즌 $seasons" else "시리즈") else "", runtimeText(runtime), cert).filter { it.isNotBlank() }.joinToString(" · ")
        val people = listOf(director.takeIf { it.isNotEmpty() }?.joinToString(", ")?.let { (if (t.kind == "tv") "연출 " else "감독 ") + it },
            cast.takeIf { it.isNotEmpty() }?.joinToString(", ")?.let { "출연 $it" }).filterNotNull().joinToString(" · ")
        return JSONObject().put("id", t.id).put("kind", t.kind).put("title", t.title).put("original", t.original.takeIf { it != t.title }.orEmpty())
            .put("year", t.year).put("image", t.poster).put("rating", if (t.votes >= 5 && t.rating > 0) String.format("%.1f", t.rating) else "")
            .put("meta", meta).put("people", people).put("overview", t.overview.take(160)).put("date", t.date)
            .put("providers", JSONArray(providers.map { JSONObject().put("name", it.name).put("kind", it.kind) }))
            .put("trailer", trailer).put("theater", inTheaters).put("note", note).put("rank", rank)
            .put("url", "https://www.themoviedb.org/${t.kind}/${t.id}")
    }

    /** 극장 상영 중인지: KOBIS 박스오피스 이름에 있거나, 한국 개봉일이 최근 50일 안 */
    fun inTheaters(t: Title, boxoffice: List<String>, today: LocalDate = LocalDate.now()): Boolean {
        if (t.kind != "movie") return false
        val n = norm(t.title)
        if (n.isNotEmpty() && boxoffice.any { norm(it) == n || (n.length >= 3 && norm(it).contains(n)) }) return true
        val d = runCatching { LocalDate.parse(t.date.take(10)) }.getOrNull() ?: return false
        return !d.isAfter(today) && d.isAfter(today.minusDays(50))
    }

    /** KOBIS 일별 박스오피스(직접 받은 것 또는 데이터 서버 {items:[...]}) → (순위, 제목, 개봉일, 누적관객) */
    data class Box(val rank: Int, val title: String, val openDt: String, val audiAcc: Long)
    fun boxoffice(json: String): List<Box> {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        o.optJSONArray("items")?.let { a -> return List(a.length()) { a.getJSONObject(it) }.map {
            Box(it.optInt("rank"), it.optString("title").ifEmpty { it.optString("movieNm") }, it.optString("openDt"), it.optLong("audiAcc")) }.filter { it.title.isNotBlank() } }
        val a = o.optJSONObject("boxOfficeResult")?.optJSONArray("dailyBoxOfficeList") ?: return emptyList()
        return List(a.length()) { a.getJSONObject(it) }.map { Box(it.optString("rank").toIntOrNull() ?: 0, it.optString("movieNm"), it.optString("openDt"), it.optString("audiAcc").toLongOrNull() ?: 0) }
    }

    // ---- Streaming Availability(RapidAPI, 데이터 서버 중계) ----
    /** SA 서비스 id → 우리 이름. 한국 목록은 넷플릭스·디즈니+·프라임·애플TV·MUBI 정도(티빙·쿠팡·웨이브·왓챠 없음) */
    fun saService(id: String): String? = Ott.fromSa(id)?.name
    private fun saKind(t: String) = when (t) { "subscription" -> "구독"; "free" -> "무료"; "rent" -> "대여"; "buy" -> "구매"; "addon" -> "부가 채널"; else -> t }
    private val HANGUL = Regex("[가-힣]")

    /** SA 작품 하나 → 우리 Title(한국 작품이면 한국어 원제를 제목으로) */
    fun saTitle(o: JSONObject): Title {
        val kind = if (o.optString("showType") == "series") "tv" else "movie"
        val en = o.optString("title"); val orig = o.optString("originalTitle")
        val (name, other) = if (HANGUL.containsMatchIn(orig) && com.kekestudio.kimchi.tools.ToolText.isKo()) orig to en else en to orig
        val year = (if (kind == "tv") o.optInt("firstAirYear") else o.optInt("releaseYear")).takeIf { it > 0 }?.toString().orEmpty()
        val poster = o.optJSONObject("imageSet")?.optJSONObject("verticalPoster")?.let { it.optString("w360").ifEmpty { it.optString("w240") } }.orEmpty()
        val tmdb = o.optString("tmdbId").substringAfter("/").toIntOrNull() ?: 0
        return Title(tmdb, kind, name, other.takeIf { it != name }.orEmpty(), year, poster, o.optInt("rating") / 10.0, if (o.optInt("rating") > 0) 100 else 0,
            emptyList(), o.optString("overview"), 0.0, year)
    }
    /** 한국(kr) 볼 수 있는 곳 + 서비스별 바로가기(넷플릭스 링크는 넷플릭스 앱이 바로 연다) */
    fun saProviders(o: JSONObject): Pair<List<Provider>, Map<String, String>> {
        val a = o.optJSONObject("streamingOptions")?.optJSONArray("kr") ?: return emptyList<Provider>() to emptyMap()
        val order = listOf("subscription", "free", "addon", "rent", "buy")
        val opts = List(a.length()) { a.getJSONObject(it) }.sortedBy { order.indexOf(it.optString("type")).let { i -> if (i < 0) 9 else i } }
        val pv = mutableListOf<Provider>(); val links = linkedMapOf<String, String>()
        opts.forEach { op ->
            val name = saService(op.optJSONObject("service")?.optString("id").orEmpty()) ?: return@forEach
            if (pv.none { it.name == name }) pv.add(Provider(name, saKind(op.optString("type"))))
            op.optString("link").takeIf { it.startsWith("https://") }?.let { links.putIfAbsent(name, it) }
        }
        return pv to links
    }
    /** SA 작품 → 카드 */
    fun saCard(o: JSONObject, note: String = "", rank: Int = 0): JSONObject {
        val t = saTitle(o); val (pv, links) = saProviders(o)
        val genres = o.optJSONArray("genres")?.let { g -> List(g.length()) { g.getJSONObject(it).optString("id") } }.orEmpty()
            .mapNotNull { SA_GENRE[it] }.distinct().take(2)
        val people = if (t.kind == "tv") o.optJSONArray("creators") else o.optJSONArray("directors")
        val dir = people?.let { a -> List(minOf(a.length(), 2)) { a.optString(it) } }.orEmpty()
        val cast = o.optJSONArray("cast")?.let { a -> List(minOf(a.length(), 4)) { a.optString(it) } }.orEmpty()
        val c = card(t.copy(genres = emptyList()), o.optInt("runtime"), "", dir, cast, pv, "", false, o.optInt("seasonCount"), note, rank)
        if (genres.isNotEmpty()) c.put("meta", listOf(t.year, genres.joinToString("·"), if (t.kind == "tv") (if (o.optInt("seasonCount") > 0) "시즌 ${o.optInt("seasonCount")}" else "시리즈") else "",
            runtimeText(o.optInt("runtime"))).filter { it.isNotBlank() }.joinToString(" · "))
        if (t.id == 0) c.put("url", "")
        // SA 점수는 TMDB 가 아니라 SA 자체 점수(100점 → 10점)
        return c.put("links", JSONObject(links as Map<*, *>)).put("imdb", o.optString("imdbId")).put("rating_src", "평점")
    }
    val SA_GENRE = mapOf("action" to "액션", "adventure" to "모험", "animation" to "애니", "comedy" to "코미디", "crime" to "범죄", "documentary" to "다큐",
        "drama" to "드라마", "family" to "가족", "fantasy" to "판타지", "history" to "역사", "horror" to "공포", "music" to "음악", "mystery" to "미스터리",
        "romance" to "로맨스", "scifi" to "SF", "thriller" to "스릴러", "war" to "전쟁", "western" to "서부", "reality" to "리얼리티", "news" to "뉴스", "talk" to "토크")

    /** TMDB 장르 번호 → SA 장르 id(추천 필터용) */
    fun saGenre(tmdb: Int): String? = mapOf(28 to "action", 12 to "adventure", 16 to "animation", 35 to "comedy", 80 to "crime", 99 to "documentary",
        18 to "drama", 10751 to "family", 14 to "fantasy", 36 to "history", 27 to "horror", 10402 to "music", 9648 to "mystery", 10749 to "romance",
        878 to "scifi", 53 to "thriller", 10752 to "war", 37 to "western")[tmdb]
    /** SA 작품의 TMDB 식 장르 번호(뺄 장르 거르기용) */
    fun saGenreIds(o: JSONObject): List<Int> {
        val back = mapOf("action" to 28, "adventure" to 12, "animation" to 16, "comedy" to 35, "crime" to 80, "documentary" to 99, "drama" to 18, "family" to 10751,
            "fantasy" to 14, "history" to 36, "horror" to 27, "music" to 10402, "mystery" to 9648, "romance" to 10749, "scifi" to 878, "thriller" to 53, "war" to 10752, "western" to 37)
        return o.optJSONArray("genres")?.let { g -> List(g.length()) { back[g.getJSONObject(it).optString("id")] } }.orEmpty().filterNotNull()
    }

    fun saList(json: String): List<JSONObject> {
        val a = runCatching { org.json.JSONArray(json) }.getOrNull() ?: runCatching { JSONObject(json).optJSONArray("shows") }.getOrNull() ?: return emptyList()
        return List(a.length()) { a.getJSONObject(it) }
    }
    /** 검색 결과 중 맞는 작품: IMDb ID 같음 > 제목 똑같음(한국에서 볼 곳 있는 것 먼저) > 첫째 */
    fun saBest(list: List<JSONObject>, query: String, imdb: String = ""): JSONObject? {
        if (list.isEmpty()) return null
        if (imdb.startsWith("tt")) list.firstOrNull { it.optString("imdbId") == imdb }?.let { return it }
        val q = norm(query)
        val exact = list.filter { norm(it.optString("title")) == q || norm(it.optString("originalTitle")) == q }
        fun hasKr(o: JSONObject) = (o.optJSONObject("streamingOptions")?.optJSONArray("kr")?.length() ?: 0) > 0
        return exact.firstOrNull { hasKr(it) } ?: exact.firstOrNull() ?: list.first()
    }
    /** SA 신작(changes) → (날짜, 작품). 같은 작품은 한 번 */
    fun saNew(json: String): List<Pair<String, JSONObject>> {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val shows = o.optJSONObject("shows") ?: return emptyList()
        val ch = o.optJSONArray("changes") ?: return emptyList()
        return List(ch.length()) { ch.getJSONObject(it) }.filter { it.optString("changeType") == "new" }.distinctBy { it.optString("showId") }.mapNotNull { c ->
            val s = shows.optJSONObject(c.optString("showId")) ?: return@mapNotNull null
            java.time.Instant.ofEpochSecond(c.optLong("timestamp")).atZone(java.time.ZoneId.of("Asia/Seoul")).toLocalDate().toString() to s
        }
    }
    /** 넷플릭스 링크 → 작품 번호 */
    fun netflixId(link: String) = Regex("netflix\\.com/(?:[a-z-]+/)?title/(\\d+)").find(link)?.groupValues?.get(1).orEmpty()
    /** Netflix(RapidAPI) 작품 상세 → 오리지널 여부·등급 한 줄 */
    fun netflixNote(json: String): String {
        val d = runCatching { org.json.JSONArray(json).getJSONObject(0).getJSONObject("details") }.getOrNull() ?: return ""
        val orig = if (d.optBoolean("isOriginal")) "넷플릭스 오리지널" else ""
        val r = d.optJSONObject("maturity")?.optJSONObject("rating")?.optString("value").orEmpty()
        return listOf(orig, r.takeIf { it.isNotBlank() }?.let { "등급 $it" }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
    }

    // ---- KMDb(한국영상자료원, 공공누리 — 상업 이용 가능, 출처 표시) ----
    /** KMDb 제목의 검색 강조 표시(!HS·!HE)와 겹친 공백 지우기 */
    fun kmdbClean(t: String) = t.replace(Regex("\\s*!H[SE]\\s*"), " ").replace(Regex("\\s+"), " ").trim()
    fun kmdbList(json: String): List<JSONObject> {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val r = o.optJSONArray("Data")?.optJSONObject(0)?.optJSONArray("Result") ?: return emptyList()
        return List(r.length()) { r.getJSONObject(it) }
    }
    private fun kmdbNames(o: JSONObject?, arr: String, key: String, n: Int): List<String> {
        val a = o?.optJSONArray(arr) ?: return emptyList()
        return List(a.length()) { a.getJSONObject(it).optString(key).trim() }.filter { it.isNotBlank() }.distinct().take(n)
    }
    private fun kmdbDate(o: JSONObject) = o.optString("repRlsDate").filter { it.isDigit() }.takeIf { it.length == 8 }?.let { "${it.take(4)}-${it.substring(4, 6)}-${it.substring(6)}" }.orEmpty()
    /** 같은 제목이면 개봉일이 있는(극장 개봉한) 최근 작품, 연도를 주면 그 해 */
    fun kmdbBest(list: List<JSONObject>, query: String, year: String = ""): JSONObject? {
        if (list.isEmpty()) return null
        val q = norm(query)
        fun names(o: JSONObject) = listOf(kmdbClean(o.optString("title")), o.optString("titleEng"), o.optString("titleOrg")).map { norm(it) }
        val exact = list.filter { q in names(it) }
        val pool = exact.ifEmpty { list.filter { names(it).any { n -> n.contains(q) } } }.ifEmpty { list }
        if (year.length == 4) pool.firstOrNull { it.optString("prodYear") == year || kmdbDate(it).startsWith(year) }?.let { return it }
        return pool.sortedWith(compareByDescending<JSONObject> { it.optString("posters").isNotBlank() }.thenByDescending { kmdbDate(it).ifEmpty { it.optString("prodYear") } }).first()
    }
    /** KMDb 작품 → 카드(한국어 줄거리·감독·출연·관람등급·개봉일·예고편) */
    fun kmdbCard(o: JSONObject, inTheaters: Boolean = false): JSONObject {
        val title = kmdbClean(o.optString("title"))
        val date = kmdbDate(o)
        val year = o.optString("prodYear").ifBlank { date.take(4) }
        val poster = o.optString("posters").split("|").map { it.trim() }.firstOrNull { it.startsWith("http") }?.replaceFirst("http://", "https://").orEmpty()
        val plot = o.optJSONObject("plots")?.optJSONArray("plot")?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty()
            .let { l -> (l.firstOrNull { it.optString("plotLang") == "한국어" } ?: l.firstOrNull())?.optString("plotText").orEmpty() }
        val dir = kmdbNames(o.optJSONObject("directors"), "director", "directorNm", 2)
        val cast = kmdbNames(o.optJSONObject("actors"), "actor", "actorNm", 4)
        val trailer = o.optJSONObject("vods")?.optJSONArray("vod")?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty()
            .firstOrNull { it.optString("vodUrl").startsWith("http") && it.optString("vodClass").contains("예고") }?.optString("vodUrl")?.replaceFirst("http://", "https://").orEmpty()
        val genres = o.optString("genre").split(",").map { it.trim() }.filter { it.isNotBlank() }.take(2).joinToString("·")
        val runtime = o.optString("runtime").filter { it.isDigit() }.toIntOrNull() ?: 0
        val t = Title(0, "movie", title, o.optString("titleEng").trim().takeIf { norm(it) != norm(title) }.orEmpty(), year, poster, overview = plot.trim(), date = date)
        val r = o.optString("rating")
        val cert = when { r.contains("전체") -> "전체"; r.contains("청소년") || r.contains("18") || r.contains("19") -> "청불"; r.contains("15") -> "15세"; r.contains("12") -> "12세"; else -> "" }
        val c = card(t, runtime, cert, dir, cast, emptyList(), trailer, inTheaters)
        c.put("meta", listOf(year, genres, runtimeText(runtime), cert).filter { it.isNotBlank() }.joinToString(" · "))
        return c.put("url", o.optString("kmdbUrl"))
    }

    fun unescape(s: String) = s.replace("&amp;", "&").replace("&#x27;", "'").replace("&#39;", "'").replace("&quot;", "\"").replace(Regex("<[^>]+>"), "")
}

/** 추천 조건: "오늘 저녁 둘이 볼 가벼운 코미디" → 장르·뺄 장르·최대 길이·종류·OTT */
data class Want(val genres: Set<Int>, val without: Set<Int>, val maxRuntime: Int, val kind: String, val service: String?, val korean: Boolean)

object RecoAsk {
    private val WORDS = listOf(
        "코미디|웃긴|웃기|코믹|개그" to setOf(35), "로맨스|로맨틱|설레|연애|사랑" to setOf(10749), "공포|무서|호러|귀신" to setOf(27),
        "스릴러|긴장|쫄깃" to setOf(53), "액션|때려|싸우" to setOf(28), "SF|에스에프|우주|미래" to setOf(878), "판타지|마법" to setOf(14),
        "애니|만화|애니메이션" to setOf(16), "가족|아이랑|애들|아이와|키즈" to setOf(10751), "범죄|형사|수사|마피아" to setOf(80),
        "미스터리|추리|반전" to setOf(9648), "다큐" to setOf(99), "감동|눈물|울고|힐링|잔잔" to setOf(18), "전쟁" to setOf(10752),
        "역사|사극|실화" to setOf(36), "음악|뮤지컬" to setOf(10402), "모험" to setOf(12))

    fun parse(text: String): Want {
        val g = mutableSetOf<Int>(); val no = mutableSetOf<Int>(); var max = 0
        WORDS.forEach { (re, ids) -> if (Regex(re, RegexOption.IGNORE_CASE).containsMatchIn(text)) g.addAll(ids) }
        if (Regex("가벼운|가볍게|부담 없|편하게|머리 식").containsMatchIn(text)) { no.addAll(listOf(27, 10752, 53)); if (max == 0) max = 120; if (g.isEmpty()) g.addAll(listOf(35, 10751)) }
        if (Regex("둘이|데이트|연인|커플").containsMatchIn(text)) {
            no.add(27); if (g.isEmpty()) g.addAll(listOf(10749, 35))
            no.addAll(listOf(10751, 16).filter { it !in g })   // 둘이 볼 땐 아이용 애니·가족 영화 빼기(직접 말하면 둠)
        }
        if (Regex("아이랑|애들|아이와|키즈|가족").containsMatchIn(text)) no.addAll(listOf(27, 53, 80))
        Regex("(\\d)\\s*시간\\s*(이내|안|미만|넘지)").find(text)?.let { max = it.groupValues[1].toInt() * 60 }
        Regex("(\\d{2,3})\\s*분\\s*(이내|안|미만)").find(text)?.let { max = it.groupValues[1].toInt() }
        if (Regex("짧은|짧게|짧고|짧아|shorter|short|更短|短一点|短い", RegexOption.IGNORE_CASE).containsMatchIn(text) && max == 0) max = 100
        val kind = when { Regex("드라마 시리즈|시리즈|드라마(?!\\s*영화)|정주행|시즌").containsMatchIn(text) && !Regex("영화").containsMatchIn(text) -> "tv"; else -> "movie" }
        if (kind == "tv") g.remove(18)   // '드라마'는 장르가 아니라 시리즈라는 뜻
        return Want(g - no, no, max, kind, MovieParse.serviceWord(text), korean(text))
    }

    /** 한국 작품을 찾는 말인가. "한국 OTT"·"국내 OTT에서"·"한국에서 볼 수 있는"의 한국은 작품 국적이 아니다(2026-11-21 실기: "한국ott추천해줘" → 한국 작품만 걸러 0편) */
    private val KOREAN = Regex("(한국|국내)\\s*(영화|드라마|시리즈|작품|예능|애니|콘텐츠|거|것|걸)|K-?\\s*(드라마|무비|영화|콘텐츠|drama|movie)|korean\\s+(movie|film|drama|series|show)|韩国(电影|电视剧|剧)|韓國(電影|劇)|韓国(映画|ドラマ)|韩剧|韓劇|韓ドラ", RegexOption.IGNORE_CASE)
    fun korean(text: String) = KOREAN.containsMatchIn(text)

    /** 기억에서 본 것·좋아한 것: "🎬 좋아함: 제목", "🎬 봤음: 제목", "🎬 별로: 제목" */
    data class Taste(val liked: List<String>, val seen: List<String>, val disliked: List<String>, val myOtt: List<String> = emptyList())
    private val MEM = Regex("🎬\\s*(좋아함|봤음|별로)\\s*[:：]\\s*(.+)")
    fun taste(memories: List<String>): Taste {
        val l = mutableListOf<String>(); val s = mutableListOf<String>(); val d = mutableListOf<String>()
        memories.forEach { m -> MEM.find(m)?.let { val t = it.groupValues[2].trim(); when (it.groupValues[1]) { "좋아함" -> l.add(t); "봤음" -> s.add(t); else -> d.add(t) } } }
        val ott = memories.lastOrNull { MY_OTT.containsMatchIn(it) }?.let { m -> Ott.words(m.substringAfter(":")).map { it.name } }.orEmpty()
        return Taste(l.distinct(), (s + l + d).distinct(), d.distinct(), ott)
    }
    /** 내가 구독하는 OTT: 기억에 "📺 내 OTT: 티빙, 쿠팡플레이" 한 줄(새로 말하면 바꾼다) */
    private val MY_OTT = Regex("📺\\s*내\\s*OTT\\s*[:：]")
    fun myOttMemo(services: List<String>) = "📺 내 OTT: " + services.joinToString(", ")
    fun isMyOttMemo(m: String) = MY_OTT.containsMatchIn(m)
    fun memo(verdict: String, title: String) = "🎬 ${when (verdict) { "liked", "좋아함" -> "좋아함"; "disliked", "별로" -> "별로"; else -> "봤음" }}: ${title.trim()}"

    /**
     * 후보 점수: 좋아한 작품들의 추천 목록에 여러 번 나올수록, 원하는 장르일수록, 평점이 높을수록.
     * 본 것·뺄 장르·평가 적은 것은 뺀다
     */
    fun rank(fromSeeds: List<List<Title>>, discover: List<Title>, want: Want, seen: List<String>, n: Int = 6): List<Title> {
        val seenN = seen.map { MovieParse.norm(it) }.toSet()
        val count = mutableMapOf<String, Int>(); val byKey = linkedMapOf<String, Title>()
        fun key(t: Title) = "${t.kind}:${t.id}"
        fromSeeds.forEach { l -> l.distinctBy { key(it) }.forEach { t -> count[key(t)] = (count[key(t)] ?: 0) + 1; byKey.putIfAbsent(key(t), t) } }
        discover.forEach { byKey.putIfAbsent(key(it), it) }
        return byKey.values.filter { t ->
            MovieParse.norm(t.title) !in seenN && MovieParse.norm(t.original) !in seenN &&
                t.genres.none { it in want.without } && t.votes >= 30 && t.poster.isNotBlank() && t.kind == want.kind
        }.sortedByDescending { t ->
            (count[key(t)] ?: 0) * 2.0 + t.genres.count { it in want.genres } * 2.5 + t.rating / 4 + minOf(t.votes, 5000) / 5000.0
        }.take(n)
    }
}
