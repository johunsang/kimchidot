package com.kekestudio.kimchi.tools.movie

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** 영화 도구들이 같이 쓰는 것: 카드 넣기, 카드 줄 → 짧은 글 */
internal object MovieCards {
    fun put(env: ToolEnv, title: String, items: List<JSONObject>, source: String) {
        if (items.isEmpty()) return
        env.cards.put(JSONObject().put("type", "movies").put("title", title).put("source", source).put("items", JSONArray(items)))
    }
    fun line(o: JSONObject): String {
        val pv = o.optJSONArray("providers")?.let { a -> List(a.length()) { a.getJSONObject(it).let { p -> "${p.optString("name")}(${p.optString("kind")})" } } }.orEmpty()
        return listOfNotNull(
            (if (o.optInt("rank") > 0) "${o.optInt("rank")}위 " else "") + o.optString("title") + o.optString("original").takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty(),
            o.optString("meta").takeIf { it.isNotBlank() }, MovieParse.scoreLine(o).takeIf { it.isNotBlank() },
            o.optString("people").takeIf { it.isNotBlank() },
            if (pv.isEmpty()) "볼 수 있는 곳: 한국 OTT 없음" else "볼 수 있는 곳: ${pv.joinToString(", ")}",
            if (o.optBoolean("theater")) "극장 상영 중" else null,
            // 예고편 주소가 없는데 "예고편 보여줘"라고 물었으면 카드만 주고 "예고편이에요"라고 하지 않게(2026-11-20 실기: 중국어·영어로 예고편을 물었더니 영화 카드만 옴)
            o.optString("trailer").takeIf { it.isNotBlank() }?.let { "예고편 $it" } ?: "예고편 주소 없음(사용자가 예고편·trailer·预告片을 보여 달라고 했으면 youtube_videos 로 '${o.optString("original").ifBlank { o.optString("title") }} 예고편'을 찾아 영상 카드로 보여 주기)",
            o.optString("overview").takeIf { it.isNotBlank() }?.let { "줄거리: ${it.take(120)}" },
        ).joinToString(" | ")
    }
    const val CARD_SAID = "카드에 포스터·볼 수 있는 곳·버튼이 이미 있으니 답은 1~2줄로 짧게(목록을 다시 늘어놓지 않는다)"
}

/** 도구 `movie_info`: 제목으로 줄거리·감독·출연·개봉일·러닝타임·평점·예고편·볼 수 있는 곳, 박스오피스·상영작 */
class MovieInfoTool : AgentTool {
    override val name = "movie_info"
    override fun schema(): JSONObject = fn(name,
        "영화·드라마 정보(TMDB 한국어, KOBIS 박스오피스) → 포스터 카드(movies)를 바로 보여 준다. action: info(title: 줄거리·감독·출연·개봉·러닝타임·평점·예고편·한국 OTT·극장 상영 여부) | boxoffice(어제 박스오피스 순위) | now(지금 극장 상영작). " +
            "극장 상영 중이면 '이거 지금 극장에서 해?'에 movie_times 로 시간표까지 이어 간다",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("info", "boxoffice", "now"))))
            .put("title", s("작품 제목(info)")).put("year", s("개봉 연도(같은 제목 여럿일 때)"))
            .put("kind", JSONObject().put("type", "string").put("enum", JSONArray(listOf("movie", "tv", "any"))).put("description", "영화|시리즈(모르면 any)")),
        listOf("action"))
    override fun label(a: JSONObject) = "🎬 ${ToolText.t(R.string.t_lb_007)} · ${a.optString("title").ifEmpty { a.optString("action") }}"

    override fun run(env: ToolEnv, a: JSONObject): String = try { when (a.optString("action", "info")) {
        "boxoffice" -> boxoffice(env)
        "now" -> nowPlaying(env)
        else -> info(env, a)
    } } catch (e: MovieApi.NoKey) { MovieApi.NO_KEY } catch (e: Exception) { "영화 정보 받기 실패(${e.message?.take(60)}). web_search 로 대신 찾기" }

    private fun info(env: ToolEnv, a: JSONObject): String {
        val q = a.optString("title").trim().ifEmpty { return "title 이 필요해요" }
        val kind = a.optString("kind").takeIf { it == "movie" || it == "tv" }.orEmpty()
        val found = try { MovieApi.search(env.ctx, q, kind) } catch (e: MovieApi.NoKey) { return infoFree(env, q, kind, a.optString("year")) }
        val t = MovieParse.best(found, q, a.optString("year")) ?: return "'$q' 을 못 찾았어요. 제목을 다시 묻거나 web_search"
        val box = runCatching { MovieApi.boxoffice(env.ctx).map { it.title } }.getOrDefault(emptyList())
        val card = MovieApi.detail(env.ctx, t, MovieParse.inTheaters(t, box))?.let { MovieApi.scored(env.ctx, it) } ?: return "상세 정보를 못 받았어요"
        MovieCards.put(env, "🎬 ${t.title}", listOf(card), "TMDB")
        val others = found.filter { it.id != t.id && MovieParse.norm(it.title) == MovieParse.norm(t.title) }.take(2)
        return MovieCards.line(card) +
            (if (others.isNotEmpty()) "\n같은 제목 다른 작품: " + others.joinToString(", ") { "${it.title}(${it.year}, ${if (it.kind == "tv") "시리즈" else "영화"})" } else "") +
            (if (card.optBoolean("theater")) "\n극장 상영 중 → 사용자가 극장·시간을 물으면 where_am_i→map_places('동네 영화관')→movie_times(movie='${t.title}')" else "") +
            "\n" + MovieCards.CARD_SAID
    }

    /**
     * TMDB 키 없이(상업 요금 월 \$149 라 보류): 영화는 KMDb(한국어 줄거리·감독·출연·등급), 볼 곳·넷플릭스 링크·포스터 보강은 Streaming Availability,
     * IMDb·로튼 점수는 OMDb. 시리즈나 KMDb 에 없는 작품은 SA 만으로
     */
    private fun infoFree(env: ToolEnv, q: String, kind: String, year: String): String {
        val km = if (kind == "tv") null else MovieParse.kmdbBest(runCatching { MovieApi.kmdb(env.ctx, q, year) }.getOrDefault(emptyList()), q, year)
        val box = runCatching { MovieApi.boxoffice(env.ctx).map { it.title } }.getOrDefault(emptyList())
        var card = km?.let { k -> MovieParse.kmdbCard(k).let { c -> c.put("theater", MovieParse.inTheaters(Title(0, "movie", c.optString("title"), date = c.optString("date")), box)) } }
        val saQ = card?.optString("original")?.ifBlank { null } ?: card?.optString("title") ?: q
        val sa = MovieParse.saBest(runCatching { MovieApi.saSearch(env.ctx, saQ, kind) }.getOrDefault(emptyList()), card?.optString("title") ?: q)
            ?.takeIf { s -> card == null || s.optInt("releaseYear").toString() == card!!.optString("year") || MovieParse.norm(MovieParse.saTitle(s).title) == MovieParse.norm(card!!.optString("title")) }
        val saCard = sa?.let { MovieParse.saCard(it) }
        if (card == null) {
            card = saCard ?: return "'$q' 을 못 찾았어요. 제목을 다시 묻거나 web_search"
            // 스트리밍 자료는 영어 제목뿐이다 → 한국어로 물었으면 물은 제목을 크게, 영어 제목은 아래 작은 줄에(2026-11-20 실기: 카드에 "Dune: Part Two"만 보임)
            val hangul = Regex("[가-힣]")
            if (hangul.containsMatchIn(q) && !hangul.containsMatchIn(card.optString("title")))
                card.put("original", card.optString("title")).put("title", q.trim())
        }
        else if (saCard != null) {
            card.put("providers", saCard.optJSONArray("providers")).put("links", saCard.optJSONObject("links")).put("imdb", saCard.optString("imdb"))
            if (card.optString("image").isBlank()) card.put("image", saCard.optString("image"))
            if (card.optString("rating").isBlank()) card.put("rating", saCard.optString("rating")).put("rating_src", "평점")
        }
        MovieApi.scored(env.ctx, card)
        val src = listOfNotNull("KMDb(한국영상자료원)".takeIf { km != null }, "Streaming Availability(Movie of the Night)".takeIf { sa != null }).joinToString(" · ")
        MovieCards.put(env, "🎬 ${card.optString("title")}", listOf(card), src)
        return MovieCards.line(card) +
            (if (sa == null) "\n볼 수 있는 곳: 넷플릭스·디즈니+·프라임·애플TV 에서는 못 찾음(티빙·쿠팡·웨이브·왓챠는 확인 못 함)" else "") +
            (if (card.optBoolean("theater")) "\n극장 상영 중 → 사용자가 극장·시간을 물으면 where_am_i→map_places('동네 영화관')→movie_times(movie='${card.optString("title")}')" else "") +
            "\n" + MovieCards.CARD_SAID
    }

    private fun boxoffice(env: ToolEnv): String {
        val box = MovieApi.boxoffice(env.ctx)
        if (box.isEmpty()) return nowPlaying(env, "박스오피스 키·서버가 없어 TMDB 한국 상영작으로 대신")
        val cards = box.take(10).mapNotNull { b ->
            val t = runCatching { MovieParse.best(MovieApi.search(env.ctx, b.title, "movie"), b.title, b.openDt.take(4)) }.getOrNull()
            if (t == null) null else MovieParse.card(t, inTheaters = true, rank = b.rank, note = if (b.audiAcc > 0) "누적 ${String.format("%,d", b.audiAcc)}명" else "")
        }
        MovieCards.put(env, "🎟 어제 박스오피스", cards, "영화진흥위원회 통합전산망 오픈API · 포스터 TMDB")
        return "어제(${LocalDate.now().minusDays(1)}) 박스오피스: " + box.take(10).joinToString(", ") { "${it.rank}위 ${it.title}" } + "\n" + MovieCards.CARD_SAID
    }

    private fun nowPlaying(env: ToolEnv, why: String = ""): String {
        val l = MovieParse.results(MovieApi.tmdb(env.ctx, "/movie/now_playing", mapOf("region" to "KR")), "movie").sortedByDescending { it.popularity }.take(8)
        MovieCards.put(env, "🎟 지금 극장에서", l.mapIndexed { i, t -> MovieParse.card(t, inTheaters = true, rank = i + 1) }, "TMDB")
        return (if (why.isNotEmpty()) "$why\n" else "") + "한국 극장 상영작: " + l.joinToString(", ") { it.title } + "\n" + MovieCards.CARD_SAID
    }
}

/** 도구 `ott_where`: 어디서 볼 수 있나 · OTT 신작 · 넷플릭스 한국 Top 10 */
class OttWhereTool : AgentTool {
    override val name = "ott_where"
    override fun schema(): JSONObject = fn(name,
        "한국 OTT(넷플릭스·티빙·쿠팡플레이·디즈니+·웨이브·왓챠·애플TV·프라임 비디오·라프텔) → 포스터 카드(movies), 카드의 OTT 딱지를 누르면 그 앱이 열린다. action: where(title: 어디서 볼 수 있나) | " +
            "new(service: 그 OTT 에 한국에서 새로 들어온 작품) | popular(service: 그 OTT 인기작 — 넷플릭스·디즈니+·애플TV·프라임은 카드, 티빙·쿠팡·웨이브·왓챠·라프텔은 약관상 읽지 않고 그 화면만 열어 줌) | " +
            "top10(넷플릭스 공식 한국 Top 10 페이지를 열어 보여 줌, kind=movie|tv) | price(service 없으면 전부: 요금제·확인 날짜)",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("where", "new", "popular", "top10", "price"))))
            .put("title", s("작품 제목(where)")).put("service", s("넷플릭스|티빙|쿠팡플레이|디즈니+|웨이브|왓챠|애플TV|프라임 비디오|라프텔"))
            .put("kind", JSONObject().put("type", "string").put("enum", JSONArray(listOf("movie", "tv", "any"))).put("description", "영화|시리즈|둘 다")),
        listOf("action"))
    override fun label(a: JSONObject) = "📺 OTT · ${a.optString("title").ifEmpty { a.optString("action") }} ${a.optString("service")}".trim()

    override fun run(env: ToolEnv, a: JSONObject): String = try { when (a.optString("action")) {
        "new" -> fresh(env, a)
        "top10" -> top10(env, a)
        "popular" -> popular(env, a)
        "price" -> price(a)
        else -> where(env, a)
    } } catch (e: MovieApi.NoKey) { MovieApi.NO_KEY } catch (e: Exception) { "OTT 정보 받기 실패(${e.message?.take(60)})" }

    private fun where(env: ToolEnv, a: JSONObject): String {
        val q = a.optString("title").trim().ifEmpty { return "title 이 필요해요" }
        val kind = a.optString("kind").takeIf { it == "movie" || it == "tv" }.orEmpty()
        // ① TMDB(한국어 정보·티빙·쿠팡·웨이브·왓챠까지) ② Streaming Availability(넷플릭스 바로가기 링크, TMDB 키 없을 때 대신)
        val tmdb = runCatching { MovieParse.best(MovieApi.search(env.ctx, q, kind), q)?.let { MovieApi.detail(env.ctx, it) } }.getOrNull()
        val sa = MovieParse.saBest(runCatching { MovieApi.saSearch(env.ctx, tmdb?.optString("original")?.ifBlank { null } ?: tmdb?.optString("title") ?: q, kind) }.getOrDefault(emptyList()),
            tmdb?.optString("title") ?: q, tmdb?.optString("imdb").orEmpty())
        val card = merge(tmdb, sa) ?: return if (tmdb == null && sa == null) MovieApi.NO_KEY else "'$q' 을 못 찾았어요"
        val links = card.optJSONObject("links")
        netflixNote(env, links?.optString("넷플릭스").orEmpty())?.let { n -> card.put("note", listOf(card.optString("note"), n).filter { it.isNotBlank() }.joinToString(" · ")) }
        MovieApi.scored(env.ctx, card)
        val want = MovieParse.serviceWord(a.optString("service")) ?: MovieParse.serviceWord(q)
        val pv = card.optJSONArray("providers")?.let { p -> List(p.length()) { p.getJSONObject(it).optString("name") } }.orEmpty()
        val src = listOfNotNull("TMDB".takeIf { tmdb != null }, "Streaming Availability(Movie of the Night)".takeIf { sa != null }).joinToString(" · ")
        MovieCards.put(env, "📺 ${card.optString("title")} 어디서 봐?", listOf(card), src)
        // 물어본 OTT 가 자료로 확인 안 되는 곳(티빙·쿠팡·웨이브·왓챠·라프텔, TMDB 없을 때)이면 그 OTT 검색 화면을 열어 사용자가 보게 한다(약관상 읽지 않음)
        val svc = want?.let { Ott.get(it) }
        if (svc != null && svc.name !in pv && tmdb == null && svc.saId == null) {
            com.kekestudio.kimchi.Browser.open(svc.search(card.optString("title")))
            return "${svc.name}: 자료로는 확인 못 함 → ${svc.name} 검색 화면을 앱 안 브라우저로 열었음. 화면을 읽지 말고 '${svc.name}에 있는지 화면에서 확인해 보세요' 한 줄 + 다른 볼 곳은 카드에\n" +
                MovieCards.line(card) + "\n" + MovieCards.CARD_SAID
        }
        val verdict = want?.let { if (it in pv) "$it: 있음" else "$it: 없음" }
        return listOfNotNull(verdict, MovieCards.line(card)).joinToString("\n") + "\n" + MovieCards.CARD_SAID
    }

    /** TMDB 카드 + SA 카드 합치기: TMDB 정보를 바탕으로 SA 의 볼 곳·바로가기를 더한다 */
    private fun merge(tmdb: JSONObject?, sa: JSONObject?): JSONObject? {
        val s = sa?.let { MovieParse.saCard(it) }
        if (tmdb == null) return s
        if (s == null) return tmdb
        val pv = tmdb.optJSONArray("providers") ?: JSONArray()
        val have = (0 until pv.length()).map { pv.getJSONObject(it).optString("name") }.toMutableSet()
        s.optJSONArray("providers")?.let { a -> for (k in 0 until a.length()) a.getJSONObject(k).let { p -> if (have.add(p.optString("name"))) pv.put(p) } }
        tmdb.put("providers", pv).put("links", s.optJSONObject("links") ?: JSONObject())
        if (tmdb.optString("imdb").isBlank()) tmdb.put("imdb", s.optString("imdb"))
        return tmdb
    }

    private fun netflixNote(env: ToolEnv, link: String): String? =
        runCatching { MovieApi.netflixNote(env.ctx, MovieParse.netflixId(link)) }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun fresh(env: ToolEnv, a: JSONObject): String {
        val service = MovieParse.serviceWord(a.optString("service")) ?: "넷플릭스"
        val kindArg = a.optString("kind").takeIf { it == "movie" || it == "tv" }.orEmpty()
        // 넷플릭스·디즈니+ 는 SA '한국에 새로 들어온 날짜'가 정확하다
        MovieApi.saCatalog(service)?.let { cat ->
            val l = runCatching { MovieApi.saNew(env.ctx, cat, kindArg) }.getOrDefault(emptyList()).filter { it.second.optJSONObject("imageSet") != null }.take(8)
            if (l.isNotEmpty()) {
                MovieCards.put(env, "🆕 $service 한국 신작", l.map { (d, o) -> MovieParse.saCard(o, note = "${d.substring(5).replace("-", "/")} 추가") }, "Streaming Availability(Movie of the Night)")
                return "$service 한국에 새로 들어온 작품: " + l.joinToString(", ") { (d, o) -> "${MovieParse.saTitle(o).title}(${d.substring(5)})" } + "\n" + MovieCards.CARD_SAID
            }
        }
        val today = LocalDate.now()
        val kinds = when (kindArg) { "movie" -> listOf("movie"); "tv" -> listOf("tv"); else -> listOf("tv", "movie") }
        val all = kinds.flatMap { k ->
            val id = MovieApi.providerId(env.ctx, service, k) ?: return@flatMap emptyList()
            val dk = if (k == "tv") "first_air_date" else "primary_release_date"
            MovieParse.results(MovieApi.tmdb(env.ctx, "/discover/$k", mapOf("watch_region" to "KR", "with_watch_providers" to "$id",
                "sort_by" to "popularity.desc", "$dk.gte" to today.minusDays(30).toString(), "$dk.lte" to today.toString())), k)
        }.filter { it.poster.isNotBlank() }.sortedByDescending { it.popularity }.take(8)
        if (all.isEmpty()) return "$service 최근 30일 신작을 못 찾았어요"
        MovieCards.put(env, "🆕 $service 최근 신작", all.map { MovieParse.card(it, providers = listOf(Provider(service, "구독"))) }, "TMDB")
        return "$service 최근 30일 신작: " + all.joinToString(", ") { "${it.title}(${if (it.kind == "tv") "시리즈" else "영화"} ${it.date})" } + "\n" + MovieCards.CARD_SAID
    }

    /** 그 OTT 인기작: 자료가 있는 곳(SA)은 이번 주 인기순 카드, 넷플릭스는 공식 Top 10, 나머지는 그 OTT 화면만 열기 */
    private fun popular(env: ToolEnv, a: JSONObject): String {
        val svc = Ott.word(a.optString("service")) ?: Ott.get("넷플릭스")!!
        if (svc.name == "넷플릭스") return top10(env, a)
        val kind = if (a.optString("kind") == "tv") "tv" else "movie"
        if (svc.saId != null) {
            val l = runCatching { MovieApi.saFilters(env.ctx, emptyList(), kind, svc.saId, "popularity_1week") }.getOrDefault(emptyList())
                .filter { MovieParse.saTitle(it).poster.isNotBlank() }.take(8)
            if (l.isNotEmpty()) {
                MovieCards.put(env, "🔥 ${svc.name} 이번 주 인기 ${if (kind == "tv") "시리즈" else "영화"}", l.mapIndexed { i, o -> MovieParse.saCard(o, rank = i + 1) }, "Streaming Availability(Movie of the Night)")
                return "${svc.name} 이번 주 인기: " + l.joinToString(", ") { MovieParse.saTitle(it).title } + "\n" + MovieCards.CARD_SAID
            }
        }
        com.kekestudio.kimchi.Browser.open(svc.home)
        return "${svc.name} 인기작은 약관상 김치가 읽어 옮기지 않음 → ${svc.name} 첫 화면을 앱 안 브라우저로 열었음. browser_read 하지 말고 '화면에서 인기작을 보세요' 한 줄만"
    }

    /** OTT 요금: 공식 페이지 기준(확인 못 한 곳은 기사 기준이라고 표시) + 확인 날짜 */
    private fun price(a: JSONObject): String {
        val want = Ott.words(a.optString("service")).map { it.name }
        val l = Ott.PRICES.filter { want.isEmpty() || it.name in want }
        if (l.isEmpty()) return "그 OTT 요금 자료가 없어요"
        return "OTT 월 요금(원, ${Ott.PRICE_CHECKED} 확인) → show_info 카드로. 각 줄 끝에 '공식'/'기사 기준'과 확인 날짜를 붙인다. 결제·해지는 사용자가 직접\n" +
            l.joinToString("\n") { "${it.name}: ${it.plans} (${if (it.verified) "공식" else "기사 기준"}, ${it.source})" }
    }

    /** 넷플릭스 공식 Top 10: 약관이 자동 수집·추출을 막아서 공식 페이지를 앱 안 브라우저로 열어 보여 주기만 한다 */
    private fun top10(env: ToolEnv, a: JSONObject): String {
        val tv = a.optString("kind") == "tv"
        val url = "https://www.netflix.com/tudum/top10/south-korea" + if (tv) "/tv" else ""
        Browser.open(url)
        return "넷플릭스 공식 한국 Top 10(${if (tv) "시리즈" else "영화"}) 페이지를 앱 안 브라우저에 열었음. 넷플릭스 약관상 내용을 읽어 옮기지 않는다 → " +
            "browser_read 하지 말고 '화면에서 보세요' 한 줄만 답한다. 사용자가 그중 한 작품을 물으면 ott_where·movie_info 로"
    }
}

/** 도구 `movie_reco`: 본 것·좋아한 것(기억) + 조건 → 비슷한 작품 추천 */
class MovieRecoTool : AgentTool {
    override val name = "movie_reco"
    override fun schema(): JSONObject = fn(name,
        "영화·드라마 추천 → 포스터 카드(movies). action: reco(ask: 사용자 말 그대로 — 예 '오늘 저녁 둘이 볼 가벼운 코미디', like: 비슷하게 볼 작품 제목, service: 넷플릭스 등 그 OTT 에 있는 것만) | " +
            "save(title, verdict=liked|seen|disliked: 본 것·좋아한 것을 기억에 남김 — '재밌었어'·'봤어'·'별로였어' 를 들으면 꼭 저장) | " +
            "my_ott(services: 내가 구독하는 OTT — 대화에 나오면 묻지 말고 저장, '만'이면 바꾸고 아니면 더함) | watching(title: 보는 중인 시리즈 — 새 시즌 알림) | wait(title, date: 개봉 기다리는 영화 — 개봉일 알림). 기억의 '🎬 좋아함/봤음/별로' 를 읽어 본 것은 빼고 좋아한 것과 비슷한 것을 고른다",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("reco", "save", "my_ott", "watching", "wait"))))
            .put("ask", s("추천 조건(사용자 말 그대로)")).put("like", s("이 작품과 비슷하게"))
            .put("service", s("넷플릭스|티빙|쿠팡플레이|디즈니+|웨이브|왓챠")).put("title", s("save: 작품 제목")).put("services", s("my_ott: 구독 중인 OTT 이름들(사용자 말 그대로)")).put("date", s("wait: 개봉일 yyyy-MM-dd(모르면 비움)"))
            .put("verdict", JSONObject().put("type", "string").put("enum", JSONArray(listOf("liked", "seen", "disliked")))),
        listOf("action"))
    override fun label(a: JSONObject) = if (a.optString("action") == "save") "🧠 ${ToolText.t(R.string.t_lb_008)} · ${a.optString("title")}" else "🍿 ${ToolText.t(R.string.t_lb_009)} · ${a.optString("ask").ifEmpty { a.optString("like") }}".trim()

    override fun run(env: ToolEnv, a: JSONObject): String = try {
        when (a.optString("action")) {
            "save" -> save(env, a); "my_ott" -> myOtt(env, a)
            "watching" -> a.optString("title").trim().ifEmpty { null }?.let { t -> env.store.remember("🎬 보는 중: $t"); "기억함: 보는 중 $t → 새 시즌 나오면 알림" } ?: "title 이 필요해요"
            "wait" -> a.optString("title").trim().ifEmpty { null }?.let { t -> MovieWatch.addWait(env.ctx, t, a.optString("date")) + " → 개봉하면 알림" } ?: "title 이 필요해요"
            else -> reco(env, a)
        }
    } catch (e: MovieApi.NoKey) { MovieApi.NO_KEY } catch (e: Exception) { "추천 받기 실패(${e.message?.take(60)})" }

    private fun myOtt(env: ToolEnv, a: JSONObject): String {
        val said = Ott.words(a.optString("services")).map { it.name }
        // "~만 있어"면 바꾸고, 아니면 이미 아는 것에 더한다
        val l = if (Regex("만\\s*(있|써|봐|구독)|만요|만\\s*$").containsMatchIn(a.optString("services"))) said else (RecoAsk.taste(env.store.memories()).myOtt + said).distinct()
        if (said.isEmpty()) return "어떤 OTT 인지 못 알아들었어요(넷플릭스·티빙·쿠팡플레이·디즈니+·웨이브·왓챠·애플TV·프라임·라프텔)"
        env.store.saveMemories(env.store.memories().filterNot { RecoAsk.isMyOttMemo(it) } + RecoAsk.myOttMemo(l))
        return "기억함: 내 OTT = ${l.joinToString(", ")}. 앞으로 추천은 이 OTT 에 있는 것 위주"
    }

    private fun save(env: ToolEnv, a: JSONObject): String {
        val t = a.optString("title").trim().ifEmpty { return "title 이 필요해요" }
        val v = a.optString("verdict", "seen")
        val memo = RecoAsk.memo(v, t)
        // 같은 작품의 옛 평가는 지우고 새로 남긴다
        val keep = env.store.memories().filterNot { RecoAsk.taste(listOf(it)).seen.any { s -> MovieParse.norm(s) == MovieParse.norm(t) } }
        env.store.saveMemories(keep + memo)
        return "기억함: $memo"
    }

    private fun reco(env: ToolEnv, a: JSONObject): String {
        val ask = a.optString("ask") + " " + a.optString("service")
        val want0 = RecoAsk.parse(ask)
        val taste = RecoAsk.taste(env.store.memories())
        // OTT 를 말하지 않았으면 내 OTT 위주
        val mine = if (want0.service == null) taste.myOtt else listOfNotNull(want0.service)
        if (MovieApi.tmdbKey(env.ctx).isEmpty() && runCatching { MovieApi.tmdb(env.ctx, "/configuration") }.isFailure) return recoFree(env, a, want0, taste, mine)
        val seeds = (listOf(a.optString("like")).filter { it.isNotBlank() } + taste.liked.reversed()).distinct().take(4)
        val seedTitles = seeds.mapNotNull { s -> runCatching { MovieParse.best(MovieApi.search(env.ctx, s), s) }.getOrNull() }
        // 좋아한 게 시리즈뿐이고 조건에 영화·시리즈 말이 없으면 시리즈로
        val want = if (!Regex("영화|시리즈|드라마").containsMatchIn(ask) && seedTitles.isNotEmpty() && seedTitles.all { it.kind == "tv" }) want0.copy(kind = "tv") else want0
        val fromSeeds = seedTitles.filter { it.kind == want.kind }.map { t ->
            runCatching { MovieParse.results(MovieApi.tmdb(env.ctx, "/${t.kind}/${t.id}/recommendations"), t.kind) }.getOrDefault(emptyList())
        }
        val serviceId = want.service?.let { MovieApi.providerId(env.ctx, it, want.kind) }
        val genres = want.genres.map { if (want.kind == "tv") tvGenre(it) else it }.distinct()
        val q = linkedMapOf("sort_by" to "popularity.desc", "vote_count.gte" to "150", "watch_region" to "KR")
        if (genres.isNotEmpty()) q["with_genres"] = genres.joinToString("|")
        if (want.without.isNotEmpty()) q["without_genres"] = want.without.joinToString(",")
        if (want.maxRuntime > 0 && want.kind == "movie") q["with_runtime.lte"] = "${want.maxRuntime}"
        if (want.korean) q["with_original_language"] = "ko"
        if (serviceId != null) q["with_watch_providers"] = "$serviceId"
        val discover = MovieParse.results(MovieApi.tmdb(env.ctx, "/discover/${want.kind}", q), want.kind) +
            (if (fromSeeds.isEmpty()) emptyList() else MovieParse.results(MovieApi.tmdb(env.ctx, "/discover/${want.kind}", q + ("page" to "2")), want.kind))
        val seen = taste.seen + seeds
        val picks = RecoAsk.rank(fromSeeds, discover, want, seen, 12)
        if (picks.isEmpty()) return "조건에 맞는 작품이 없어요. 조건을 조금 넓혀 보기"
        // 볼 수 있는 곳 붙이고, OTT 를 정했으면 거기 있는 것만
        val withPv = picks.map { it to runCatching { MovieApi.providers(env.ctx, it) }.getOrDefault(emptyList()) }
            .filter { (_, pv) -> mine.isEmpty() || pv.any { it.name in mine } }.take(6)
        if (withPv.isEmpty()) return "${mine.joinToString("·")} 에서 볼 수 있는 맞는 작품이 없어요"
        val why = seedTitles.firstOrNull()?.let { "'${it.title}' 좋아하셨으니" }
        val cards = withPv.map { (t, pv) ->
            val g = t.genres.mapNotNull { MovieParse.GENRE[it] }.distinct().take(2).joinToString("·")
            MovieApi.scored(env.ctx, MovieParse.card(t, providers = pv, note = listOfNotNull(why?.takeIf { fromSeeds.any { l -> l.any { it.id == t.id } } }, g.takeIf { it.isNotBlank() }).joinToString(" · "))
                .put("imdb", MovieApi.imdbId(env.ctx, t)))
        }
        MovieCards.put(env, "🍿 추천" + (a.optString("ask").takeIf { it.isNotBlank() }?.let { " · ${it.take(20)}" } ?: ""), cards, "TMDB")
        return "추천(조건: 장르 ${want.genres.mapNotNull { MovieParse.GENRE[it] }.joinToString("·").ifEmpty { "아무거나" }}" +
            (if (want.maxRuntime > 0) ", ${want.maxRuntime}분 이내" else "") + (want.service?.let { ", $it" } ?: "") +
            (if (seeds.isNotEmpty()) ", 좋아한 것: ${seeds.joinToString(", ")}" else ", 기억에 좋아한 작품 없음 → 끝에 '좋아하는 영화를 알려 주면 더 맞춰 볼게요' 한 줄") + ")\n" +
            cards.joinToString("\n") { MovieCards.line(it) } + "\n" + MovieCards.CARD_SAID + "\n대표로 한 편을 꼽을 땐 카드 1번 작품을 말한다(카드 순서와 답이 어긋나지 않게)"
    }
    private val KIDS = Regex("아이|애들|키즈|어린이|유아|초등|(?<![0-9])(?:[1-9]|1[0-2])\\s*살|kids?|child|孩子|儿童|小孩|子供", RegexOption.IGNORE_CASE)

    /** TMDB 없이: SA filters(한국에서 볼 수 있는 것 평점순)로 조건 맞추기, 본 것·뺄 장르 빼기 */
    private fun recoFree(env: ToolEnv, a: JSONObject, want: Want, taste: RecoAsk.Taste, mine: List<String>): String {
        // Streaming Availability 가 한국에서 다루는 OTT 만 목록으로 고를 수 있다. 나머지(티빙·쿠팡·웨이브·왓챠 등)는 그 OTT 인기작 화면으로
        val saOk = mine.mapNotNull { Ott.get(it)?.saId }
        val others = mine.filter { Ott.get(it)?.saId == null }
        if (mine.isNotEmpty() && saOk.isEmpty())
            return "${others.joinToString("·")} 작품 목록은 직접 받을 수 없음 → ott_where(popular, service=${others.first()}) 로 그 OTT 인기작 화면을 열어 보여 주고, 카드 대신 '화면에서 골라 보세요' 한 줄"
        val catalogs = saOk.ifEmpty { listOf("netflix", "disney", "prime", "apple") }.joinToString(",")
        // 장르를 말하지 않았으면 "~와 비슷한"(like)·최근 좋아한 작품의 장르로(2026-11-20 실기: 듄 2 👍 → 쇼생크·다크 나이트처럼 장르 무관 평점순만 나옴)
        val seed = (listOf(a.optString("like")) + taste.liked.reversed()).firstOrNull { it.isNotBlank() }
        val seedGenres = if (want.genres.isNotEmpty() || seed == null) emptyList() else
            runCatching { MovieParse.saBest(MovieApi.saSearch(env.ctx, seed, want.kind), seed)?.let { MovieParse.saGenreIds(it) } }.getOrNull().orEmpty()
        val genres = (want.genres.ifEmpty { seedGenres }).mapNotNull { MovieParse.saGenre(it) }.distinct().take(2)
        // 한국 작품을 찾으면 평점순 한 장에는 거의 없다 → 좋아한 작품 장르로 좁히지 않고 인기순·평점순을 모아 그 안에서 고른다
        val askGenres = want.genres.mapNotNull { MovieParse.saGenre(it) }.distinct().take(2)
        var l = if (want.korean) listOf("popularity_1month", "popularity_1week", "").flatMap { MovieApi.saFilters(env.ctx, askGenres, want.kind, catalogs, it) }.distinctBy { it.optString("id") }
            else MovieApi.saFilters(env.ctx, genres, want.kind, catalogs)
        if (l.isEmpty() && genres.size > 1) l = MovieApi.saFilters(env.ctx, genres.take(1), want.kind, catalogs)
        if (l.isEmpty()) return "추천 자료를 못 받았어요(서버 준비 중일 수 있음). web_search 로 찾아 show_links"
        val seen = (taste.seen + listOf(a.optString("like"))).filter { it.isNotBlank() }.map { MovieParse.norm(it) }.toSet()
        val picks = l.filter { o ->
            val t = MovieParse.saTitle(o)
            MovieParse.norm(t.title) !in seen && MovieParse.norm(t.original) !in seen &&
                MovieParse.saGenreIds(o).none { it in want.without } && t.poster.isNotBlank() &&
                (want.maxRuntime == 0 || o.optInt("runtime") == 0 || o.optInt("runtime") <= want.maxRuntime) &&
                (!want.korean || Regex("[가-힣]").containsMatchIn(t.title + o.optString("originalTitle")))
        }.let { ok ->
            // 아이와 볼 영화: 애니가 3편 넘게 있으면 애니만, 1980년 전 작품은 뺀다(2026-11-20 검수: 7살용에 해리 포터 3편·1946년 흑백 영화)
            if (!KIDS.containsMatchIn(a.optString("ask"))) ok else ok.filter { (MovieParse.saTitle(it).year.toIntOrNull() ?: 9999) >= 1980 }.let { y -> y.filter { 16 in MovieParse.saGenreIds(it) }.takeIf { it.size >= 3 } ?: y }
        }.take(6)
        if (picks.isEmpty()) return if (want.korean) "한국 작품을 목록에서 못 찾았어요 → web_search 로 '${a.optString("ask").take(30)}' 를 찾아 제목 3~5편을 알려 주고 show_links" else "조건에 맞는 작품이 없어요. 조건을 조금 넓혀 보기"
        val cards = picks.map { MovieApi.scored(env.ctx, MovieParse.saCard(it, note = MovieParse.saGenreIds(it).mapNotNull { g -> MovieParse.GENRE[g] }.distinct().take(2).joinToString("·"))) }
        MovieCards.put(env, "🍿 추천" + (a.optString("ask").takeIf { it.isNotBlank() }?.let { " · ${it.take(20)}" } ?: ""), cards, "Streaming Availability(Movie of the Night)")
        return (if (others.isNotEmpty()) "(${others.joinToString("·")} 은 목록을 못 받아 빠짐 → 원하면 ott_where(popular, service=${others.first()}))\n" else "") +
            "추천(${saOk.mapNotNull { id -> Ott.fromSa(id)?.name }.joinToString("·").ifEmpty { "한국에서 볼 수 있는 것" }} 평점순, 장르 ${genres.joinToString(",").ifEmpty { "아무거나" }}" + (if (want.maxRuntime > 0) ", ${want.maxRuntime}분 이내" else "") +
            (if (taste.liked.isEmpty()) ", 기억에 좋아한 작품 없음 → 끝에 '좋아하는 영화를 알려 주면 더 맞춰 볼게요' 한 줄" else ", 좋아한 것: ${taste.liked.takeLast(3).joinToString(", ")}") + ")\n" +
            cards.joinToString("\n") { MovieCards.line(it) } + "\n" + MovieCards.CARD_SAID + "\n대표로 한 편을 꼽을 땐 카드 1번 작품을 말한다(카드 순서와 답이 어긋나지 않게)"
    }

    /** 시리즈는 장르 번호가 다르다(액션·모험=10759, SF·판타지=10765) */
    private fun tvGenre(g: Int) = when (g) { 28, 12 -> 10759; 878, 14 -> 10765; 10752 -> 10768; else -> g }
}
