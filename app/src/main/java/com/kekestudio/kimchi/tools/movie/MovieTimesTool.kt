package com.kekestudio.kimchi.tools.movie

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.content.Context
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.life.LifeDates
import com.kekestudio.kimchi.tools.life.LifeHttp
import com.kekestudio.kimchi.tools.life.LifeStore
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate

/** 도구 `movie_times`: 극장별 상영 시간·남은 좌석 비교(메가박스·롯데시네마 공개 시간표, CGV 는 앱 안 브라우저) */
class MovieTimesTool : AgentTool {
    override val name = "movie_times"
    override fun schema(): JSONObject = fn(name,
        "영화 상영 시간표: theaters(극장 이름들, 예: ['메가박스 코엑스','롯데시네마 월드타워','CGV 강남'] — 근처 극장은 where_am_i → map_places('동네 영화관')로 찾음)의 date 상영 회차를 영화·시작·끝·관·남은 좌석으로. movie·after·before·people 로 거름. 메가박스·롯데시네마는 공개 시간표, CGV 는 cgv_hint 대로 앱 안 브라우저에서 읽는다. 결과는 show_info 카드로 비교",
        JSONObject().put("theaters", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")))
            .put("date", s("yyyy-MM-dd 또는 오늘/내일(기본 오늘)")).put("movie", s("영화 이름 일부(비우면 전부)"))
            .put("after", s("HH:mm 이후 시작")).put("before", s("HH:mm 이전 시작")).put("people", JSONObject().put("type", "integer").put("description", "인원(남은 좌석이 이만큼 있는 회차만)")),
        listOf("theaters"))
    override fun label(a: JSONObject) = "🎬 ${ToolText.t(R.string.t_lb_005)} · ${a.optString("movie")} ${a.optString("date")}".trim()

    private fun branches(ctx: Context, chain: String): List<Branch> {
        val key = "movie_branches_$chain"; val c = LifeStore.obj(ctx, key)
        val today = LocalDate.now().toString()
        val raw = if (c.optString("day") == today && parse(chain, c.optString("data")).isNotEmpty()) c.optString("data") else {
            val d = when (chain) {
                MovieData.MEGABOX -> LifeHttp.get("https://www.megabox.co.kr/theater/list", LifeHttp.PC_UA)
                else -> LifeHttp.post("https://www.lottecinema.co.kr/LCWS/Cinema/CinemaData.aspx",
                    "paramList=" + URLEncoder.encode("""{"MethodName":"GetCinemaItems","channelType":"HO","osType":"W","osVersion":"Mozilla"}""", "UTF-8"), "application/x-www-form-urlencoded")
            }
            if (parse(chain, d).isNotEmpty()) LifeStore.putObj(ctx, key, JSONObject().put("day", today).put("data", d)); d
        }
        return parse(chain, raw)
    }
    private fun parse(chain: String, raw: String) = if (chain == MovieData.MEGABOX) MovieData.megaboxBranches(raw) else MovieData.lotteCinemas(raw)

    fun shows(ctx: Context, b: Branch, date: LocalDate): List<Show> = when (b.chain) {
        MovieData.MEGABOX -> MovieData.megaboxShows(LifeHttp.post("https://www.megabox.co.kr/on/oh/ohc/Brch/schedulePage.do",
            JSONObject().put("masterType", "brch").put("detailType", "area").put("brchNo", b.id).put("firstAt", "N").put("brchNo1", b.id)
                .put("crtDe", LocalDate.now().toString().replace("-", "")).put("playDe", date.toString().replace("-", "")).toString(), "application/json", LifeHttp.PC_UA))
        else -> MovieData.lotteShows(LifeHttp.post("https://www.lottecinema.co.kr/LCWS/Ticketing/TicketingData.aspx",
            "paramList=" + URLEncoder.encode(JSONObject().put("MethodName", "GetPlaySequence").put("channelType", "HO").put("osType", "W").put("osVersion", "Mozilla")
                .put("playDate", date.toString()).put("cinemaID", b.id).put("representationMovieCode", "").toString(), "UTF-8"), "application/x-www-form-urlencoded"))
    }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        val names = a.optJSONArray("theaters")?.let { arr -> List(arr.length()) { arr.optString(it) } }.orEmpty().filter { it.isNotBlank() }.take(5)
        if (names.isEmpty()) return "theaters(극장 이름)가 필요해요. where_am_i → map_places('동네 영화관')로 먼저 찾기"
        val date = LifeDates.parse(a.optString("date")) ?: LocalDate.now()
        val people = a.optInt("people", 1)
        val out = StringBuilder(); val notes = mutableListOf<String>()
        names.forEach { n ->
            val chain = MovieData.chainOf(n)
            if (chain == null) { notes.add("$n: 메가박스·롯데시네마·CGV 가 아니라 시간표를 못 읽음(그 극장 누리집을 browser_open)"); return@forEach }
            if (chain == MovieData.CGV) { notes.add("$n: CGV 는 공개 시간표가 막혀 있음 → cgv_hint"); return@forEach }
            val b = runCatching { MovieData.match(branches(ctx, chain), n) }.getOrNull()
            if (b == null) { notes.add("$n: ${chain} 지점 이름을 못 찾음"); return@forEach }
            val l = runCatching { MovieData.filter(shows(ctx, b, date), a.optString("movie"), a.optString("after"), a.optString("before"), people) }.getOrElse { notes.add("$n: 시간표 받기 실패(${it.message?.take(40)})"); return@forEach }
            out.append("■ ${chain} ${b.name} (${date})\n")
            if (l.isEmpty()) out.append("  조건에 맞는 회차 없음\n")
            l.groupBy { it.movie }.entries.take(8).forEach { (m, ss) ->
                out.append("  ${m}${ss[0].rating.takeIf { it.isNotBlank() }?.let { " [$it]" } ?: ""}: ")
                out.append(ss.take(8).joinToString(", ") { "${it.start}~${it.end} ${it.screen} ${it.format} 남은 ${it.rest}/${it.total}".replace(Regex("\\s+"), " ") }).append("\n")
            }
        }
        if (names.any { MovieData.chainOf(it) == MovieData.CGV })
            notes.add("cgv_hint: browser_open https://m.cgv.co.kr/ (또는 https://cgv.co.kr/) → 예매 → 극장·날짜 고르고 browser_read 로 시간·남은 좌석을 읽는다")
        return (out.toString() + notes.joinToString("\n")).ifBlank { "시간표를 못 읽었어요" }.take(5500)
    }
}
