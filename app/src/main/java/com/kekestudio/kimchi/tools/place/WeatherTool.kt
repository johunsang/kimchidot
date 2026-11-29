package com.kekestudio.kimchi.tools.place

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `weather` 하나만 한다 */
class WeatherTool : AgentTool {
    override val name = "weather"
    override fun schema(): JSONObject = fn("weather", "날씨(지금+3일). place 가 비면 현재 위치", JSONObject().put("place", s("지역 이름, 없으면 빈칸")), emptyList())
    override fun label(a: JSONObject): String = "🌤️ ${ToolText.t(R.string.t_lb_140)} ${a.optString("place")}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        // 기상청 동네예보(데이터 서버, 격자만 보냄) 먼저, 안 되면 Open-Meteo
        val t = com.kekestudio.kimchi.tools.data.PublicKr.weather(env.ctx, a.optString("place")) ?: Device.weather(env.ctx, a.optString("place"))
        // 카드를 여기서 바로 만든다(2026-11-14: AI 가 카드를 만들러 한 번 더 도는 3~4초를 없앤다)
        val card = WeatherCard.from(t) ?: return t
        env.cards.put(card)
        return "$t\n(날씨 카드는 이미 보여 줬음. show_info 를 다시 부르지 말고 결론 한 줄로 답할 것. 위 글에 없는 도시 이름을 지어내지 말 것)"
    }
}

/** 날씨 글(첫 줄 "곳 지금 12.3°C, 흐림, …", 다음 줄들 "2026-11-14: 8~14°C, 비, 비 확률 60%")에서 정보 카드를 만든다 */
object WeatherCard {
    /** 앱 언어에 맞는 이름표(ko·en·zh-CN·zh-TW·ja) */
    private fun lab(ko: String, en: String, zh: String, tw: String, ja: String) =
        when (ToolText.app?.let { com.kekestudio.kimchi.Lang.code(it) } ?: "ko") { "en" -> en; "zh-CN" -> zh; "zh-TW" -> tw; "ja" -> ja; else -> ko }
    private val NOW = Regex("^(.+?) 지금 (-?[0-9.]+)°C(?:\\(체감 (-?[0-9.]+)°C\\))?, ([^,\\n(]+)")
    private val DAY = Regex("^(\\d{4}-\\d{2}-\\d{2}): (-?[0-9.]+)~(-?[0-9.]+)°C, ([^,]+), 비 확률 (\\d+)%")
    private fun deg(v: String) = v.toDoubleOrNull()?.let { Math.round(it).toString() } ?: v
    private fun icon(sky: String) = when {
        "뇌우" in sky -> "⛈️"; "눈" in sky -> "🌨️"; "비" in sky || "소나기" in sky -> "🌧️"
        "흐림" in sky || "안개" in sky -> "☁️"; "구름" in sky -> "⛅"; else -> "☀️"
    }
    fun from(text: String): JSONObject? {
        val lines = text.lines()
        val m = NOW.find(lines.firstOrNull().orEmpty()) ?: return null
        val place = m.groupValues[1].substringBefore("(").trim(); val sky = m.groupValues[4].trim()
        val rows = JSONArray().put(JSONObject().put("icon", icon(sky)).put("label", lab("지금", "now", "现在", "現在", "現在"))
            .put("value", "${deg(m.groupValues[2])}° ${ToolText.wx(sky)}" + (m.groupValues[3].takeIf { it.isNotEmpty() }?.let { " (" + lab("체감", "feels", "体感", "體感", "体感") + " ${deg(it)}°)" } ?: "")))
        val names = listOf(lab("오늘", "today", "今天", "今天", "今日"), lab("내일", "tomorrow", "明天", "明天", "明日"), lab("모레", "day after", "后天", "後天", "明後日"))
        lines.drop(1).mapNotNull { DAY.find(it) }.take(3).forEachIndexed { i, d ->
            val s = d.groupValues[4].trim()
            rows.put(JSONObject().put("icon", icon(s)).put("label", names[i]).put("value", (if (deg(d.groupValues[2]) == deg(d.groupValues[3])) "${deg(d.groupValues[2])}°" else "${deg(d.groupValues[2])}~${deg(d.groupValues[3])}°") + " · " + lab("비", "rain", "降雨", "降雨", "降水") + " ${d.groupValues[5]}%"))
        }
        return JSONObject().put("type", "info").put("icon", "🌤️").put("title", "$place " + lab("날씨", "weather", "天气", "天氣", "天気"))
            .put("subtitle", if ("기상청" in text) lab("기상청 동네예보", "KMA forecast", "韩国气象厅预报", "韓國氣象廳預報", "気象庁予報") else "Open-Meteo").put("rows", rows)
    }
}
