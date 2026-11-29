package com.kekestudio.kimchi.tools.briefing

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Device
import com.kekestudio.kimchi.Sms
import com.kekestudio.kimchi.WebText
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.gifticon.Gifticons
import com.kekestudio.kimchi.tools.transit.Transit
import org.json.JSONObject

/**
 * 도구 `daily_brief`: 아침 한 장 — 날씨·미세먼지·우산·오늘 일정·할 일·곧 만료 기프티콘·택배 문자·출근 정류장.
 * 모은 글자를 돌려주고, 모델이 show_info 카드 한 장으로 만든다.
 */
class BriefingTool : AgentTool {
    override val name = "daily_brief"
    override fun schema(): JSONObject = fn(name,
        "☀️ 생활 브리핑 한 장: 날씨·미세먼지(등급)·우산 필요·오늘 일정·남은 할 일·7일 안에 만료되는 기프티콘·택배 문자·출근 정류장(저장돼 있으면 transit 로 도착 확인)·환율·관심 종목·응원 팀 경기·좋아하는 가수 오늘 일정. " +
            "'오늘 브리핑', '아침 정리해줘'면 이걸 먼저 부르고 결과를 show_info 카드 한 장(줄마다 아이콘·항목·값)으로",
        JSONObject().put("place", s("지역(비우면 현재 위치)")), emptyList())
    override fun label(a: JSONObject) = "☀️ ${ToolText.t(R.string.t_lb_094)}"

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx; val place = a.optString("place")
        val sb = StringBuilder()
        val w = com.kekestudio.kimchi.tools.data.PublicKr.weather(ctx, place) ?: runCatching { Device.weather(ctx, place) }.getOrElse { "날씨를 못 가져옴" }
        sb.append("[날씨]\n").append(w.lines().take(2).joinToString("\n")).append("\n")
        val rain = BriefParts.rainProbToday(w)
        sb.append("[우산] ").append(if (BriefParts.umbrella(rain, BriefParts.nowWeather(w))) "챙기기 (오늘 비 확률 $rain%)" else "필요 없음 (오늘 비 확률 ${if (rain < 0) "모름" else "$rain%"})").append("\n")
        sb.append("[미세먼지] ").append(runCatching { air(ctx, place) }.getOrElse { "못 가져옴" }).append("\n")
        sb.append("[오늘 일정]\n").append(runCatching { Device.events(ctx, 1) }.getOrDefault("(못 읽음)").trim()).append("\n")
        val tasks = env.store.tasks().filter { !it.done }
        sb.append("[할 일] ").append(if (tasks.isEmpty()) "없음" else tasks.take(5).joinToString(", ") { it.text } + if (tasks.size > 5) " 외 ${tasks.size - 5}개" else "").append("\n")
        val gifts = Gifticons.expiringSoon(ctx, 7)
        sb.append("[곧 만료 기프티콘] ").append(if (gifts.isEmpty()) "없음" else gifts.joinToString(", ") {
            "${it.optString("brand")} ${it.optString("item")} D-${Gifticons.daysLeft(it.optString("expires"))}" }).append("\n")
        val parcel = if (Sms.canRead(ctx)) (Sms.recent(ctx, 4, "배송") + Sms.recent(ctx, 4, "택배")).lines()
            .filter { it.isNotBlank() && !it.startsWith("(") }.distinct().take(5) else emptyList()
        sb.append("[택배 문자] ").append(if (parcel.isEmpty()) "없음" else "\n" + parcel.joinToString("\n") { it.take(160) }).append("\n")
        val favs = Transit.favs(ctx)
        val commute = Transit.resolve(favs, "출근") ?: Transit.resolve(favs, "회사")
        sb.append("[출근 정류장] ").append(commute?.let { "${it.optString("label")}: ${it.optString("stop")} ${it.optString("route")} → transit action=arrival stop=${it.optString("label")} 로 도착 확인" } ?: "저장 안 됨").append("\n")
        // 집 앞 버스(집이 저장돼 있으면, 경기·전국)
        if (com.kekestudio.kimchi.tools.transit.MyPlaces.get(ctx, "home") != null)
            com.kekestudio.kimchi.tools.data.PublicKr.bus(ctx, "집")?.let { com.kekestudio.kimchi.tools.data.PublicKr.busLine(it) }?.let { sb.append("[집 앞 버스] ").append(it).append("\n") }
        // 환율·관심 종목·응원 팀(김치 데이터 서버)
        sb.append(runCatching { com.kekestudio.kimchi.tools.data.DataWatch.briefLines(ctx) }.getOrDefault(""))
        // 좋아하는 가수 오늘 일정(음방·발매·티켓 오픈·생일)
        sb.append(runCatching { com.kekestudio.kimchi.tools.idol.IdolWatch.briefLine(ctx) }.getOrDefault(""))
        return sb.toString()
    }

    /** open-meteo 대기질(무료·키 없음): PM10·PM2.5 지금 값 */
    private fun air(ctx: android.content.Context, place: String): String {
        var lat = 37.5665; var lon = 126.9780
        if (place.isBlank()) Device.location(ctx)?.let { lat = it.first; lon = it.second }
        else runCatching {
            val g = JSONObject(WebText.raw("https://geocoding-api.open-meteo.com/v1/search?count=1&language=ko&name=" + java.net.URLEncoder.encode(place, "UTF-8")))
            g.optJSONArray("results")?.optJSONObject(0)?.let { lat = it.getDouble("latitude"); lon = it.getDouble("longitude") }
        }
        val c = JSONObject(WebText.raw("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon&current=pm10,pm2_5&timezone=Asia%2FSeoul")).getJSONObject("current")
        val p10 = c.optDouble("pm10", -1.0); val p25 = c.optDouble("pm2_5", -1.0)
        val g = BriefParts.worse(BriefParts.pm10Grade(p10), BriefParts.pm25Grade(p25))
        return "$g (미세 ${p10.toInt()}·초미세 ${p25.toInt()}㎍/㎥)" + BriefParts.maskTip(g).let { if (it.isEmpty()) "" else " · $it" }
    }
}
