package com.kekestudio.kimchi.tools.train

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Schedules
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.life.LifeDates
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** 예매 오픈 시각 계산(단위 테스트용) */
object TrainOpen {
    val FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    const val KORAIL = "https://www.korail.com/ticket/search/general"
    const val SRT = "https://etk.srail.kr/main.do"
    fun url(line: String) = if (line.lowercase() == "srt") SRT else KORAIL
    fun lineName(line: String) = if (line.lowercase() == "srt") "SRT" else "코레일(KTX)"

    /** 평소 승차권: 승차일 한 달 전 07:00 에 열린다(명절은 따로 공지 → open_at 으로 받음) */
    fun regularOpen(travel: LocalDate): LocalDateTime = travel.minusMonths(1).atTime(7, 0)

    /** 열리기 before 분 전에 알림. 이미 지났으면 null */
    fun alertAt(open: LocalDateTime, now: LocalDateTime, before: Long = 10): LocalDateTime? {
        val at = open.minusMinutes(before)
        return when { at.isAfter(now) -> at; open.isAfter(now) -> now.plusMinutes(1); else -> null }
    }

    fun parseTime(s: String): LocalDateTime? = runCatching { LocalDateTime.parse(s.trim(), FMT) }.getOrNull()
}

/** 도구 `train_open`: 명절·기차표 예매 오픈 알림, 그 시각에 예매 화면 열기 카드(예매·결제는 사람이) */
class TrainOpenTool : AgentTool {
    override val name = "train_open"
    override fun schema(): JSONObject = fn(name,
        "기차표 예매 오픈 알림. action: when(travel_date: 평소 표가 열리는 시각=승차 한 달 전 07시) | alert(travel_date 또는 open_at, line=korail|srt, title: 열리기 10분 전 알림 + 예매 화면 열기 카드) | open(line: 지금 예매 화면 열기 카드). 명절(설·추석) 예매는 날짜가 따로 공지되니 web_search 로 코레일·SRT 공지를 찾아 open_at 으로 넣는다. 예매·결제는 사용자가 직접(매크로 금지)",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("when", "alert", "open"))))
            .put("travel_date", s("승차일 yyyy-MM-dd")).put("open_at", s("예매 오픈 yyyy-MM-dd HH:mm(명절 공지)"))
            .put("line", JSONObject().put("type", "string").put("enum", JSONArray(listOf("korail", "srt"))))
            .put("title", s("알림 이름(예: 추석 귀성 부산행)")),
        listOf("action"))
    override fun label(a: JSONObject) = "🚄 ${ToolText.t(R.string.t_lb_099)} · ${a.optString("action")} ${a.optString("title")}".trim()

    private fun card(env: ToolEnv, line: String) {
        if (env.cards.length() < 3) env.cards.put(JSONObject().put("type", "link").put("url", TrainOpen.url(line)).put("title", ToolText.t(R.string.t_tr_open, TrainOpen.lineName(line))))
    }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val line = a.optString("line", "korail")
        val travel = LifeDates.parse(a.optString("travel_date"))
        return when (a.optString("action")) {
            "when" -> {
                travel ?: return "travel_date(승차일)가 필요해요"
                val o = TrainOpen.regularOpen(travel)
                "${travel} 승차 ${TrainOpen.lineName(line)} 표는 ${o.format(TrainOpen.FMT)}부터 예매(평소 기준: 한 달 전 07시). 명절은 따로 공지되니 공지 확인 필요"
            }
            "alert" -> {
                val open = TrainOpen.parseTime(a.optString("open_at")) ?: travel?.let { TrainOpen.regularOpen(it) }
                    ?: return "travel_date 또는 open_at(yyyy-MM-dd HH:mm)이 필요해요"
                val at = TrainOpen.alertAt(open, LocalDateTime.now()) ?: return "예매가 이미 열렸어요(${open.format(TrainOpen.FMT)}). open 으로 예매 화면 카드를 만들 수 있어요"
                val title = a.optString("title").ifBlank { "${travel ?: ""} 기차표".trim() }
                card(env, line)
                Schedules.add(env.ctx, "[예매 오픈] $title: ${TrainOpen.lineName(line)} 예매가 ${open.format(TrainOpen.FMT)}에 열려요. propose_action type=link url=${TrainOpen.url(line)} title='${TrainOpen.lineName(line)} 예매 화면 열기' 카드만 만들고 한 줄로 알려 줘. 예매·결제는 하지 않는다",
                    at.format(TrainOpen.FMT), "none") + " (열리기 10분 전 알림)"
            }
            "open" -> { card(env, line); "${TrainOpen.lineName(line)} 예매 화면 열기 카드를 만들었음(예매·결제는 사용자가 직접)" }
            else -> "action 은 when|alert|open"
        }
    }
}
