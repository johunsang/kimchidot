package com.kekestudio.kimchi.tools.foreign

import com.kekestudio.kimchi.Schedules
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.life.LifeStore
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 한국에 사는 외국인 생활 도움(공식 기관 안내 + 체류 기간 만료 알림).
 * 사실은 공식 기관 누리집 기준으로만 적고, 바뀔 수 있는 세부(수수료·서류)는 web_read 로 그 누리집을 읽어 확인하게 한다.
 */
object ForeignInfo {
    /** 주제별 공식 안내(AI 가 사용자 언어로 옮겨 show_info 카드로 보여 준다) */
    val TOPICS: Map<String, String> = linkedMapOf(
        "stay" to """체류·비자(하이코리아 HiKorea https://www.hikorea.go.kr):
            - 체류기간 연장: 만료 4개월 전부터 만료일까지 하이코리아 전자민원 또는 관할 출입국·외국인관서 방문(방문은 하이코리아 '방문 예약' 필수). 만료일을 넘기면 범칙금.
            - 체류지(주소) 변경 신고: 이사한 날부터 15일 이내, 하이코리아·정부24·새 주소 주민센터.
            - 체류자격 변경·재입국·근무처 변경도 하이코리아. 수수료·서류는 체류자격마다 달라 하이코리아 '민원 안내'로 확인.
            - 상담: 외국인종합안내센터 1345(국번 없이, 해외에서는 +82-1345, 다국어).""",
        "arc" to """외국인등록(외국인등록증, Residence Card/ARC):
            - 90일 넘게 살면 입국일부터 90일 이내에 관할 출입국·외국인관서에 등록(하이코리아에서 방문 예약).
            - 보통 여권·사진·신청서·수수료·체류지 증명(임대차 계약서 등)·체류자격별 서류. 정확한 목록은 하이코리아 '민원 안내'.
            - 등록증 재발급·정보 변경도 같은 곳.""",
        "health" to """건강보험(국민건강보험공단 NHIS https://www.nhis.or.kr, 외국어 상담 1577-1000):
            - 직장 다니면 직장가입자. 아니면 6개월 이상 체류하면 지역가입자로 자동 가입(유학·결혼이민은 입국·등록 때부터 가능), 매달 보험료 고지.
            - 보험료 안내·납부·자격 확인서는 NHIS 누리집·'The건강보험' 앱. 체납하면 병원비 혜택·체류 연장에 불이익이 있을 수 있음.
            - 병원 진료는 외국인등록증·여권 제시.""",
        "help" to """도움 전화(모두 국번 없이):
            - 1345 외국인종합안내센터: 체류·비자·생활 상담, 다국어.
            - 1577-1366 다누리콜센터: 다문화가족·결혼이민자, 여러 언어, 24시간.
            - 1330 관광통역안내: 관광·통역.
            - 112 경찰, 119 소방·구급: 외국어 통역 연결 가능(전화해서 언어를 말하면 됨).
            - 1577-0071 외국인력상담센터(고용허가제 EPS 노동자 상담).
            - 1577-1000 국민건강보험공단(외국어 상담 연결).""",
        "life" to """생활 정보:
            - 다국어 생활 안내: 하이코리아 '생활 정보', 다누리 포털 https://www.liveinkorea.kr (여러 언어).
            - 은행 계좌·휴대폰 개통은 보통 외국인등록증 필요.
            - 한국 사이트·앱(쿠팡·정부24·병원 예약 등)이 어려우면 김치가 화면을 대신 읽고 그 언어로 설명한다(browser_open → browser_read).
            - 한국어 문자·공지·고지서는 김치가 번역 요약, 가게·병원에 보낼 한국어 문자는 김치가 써서 카드로(보내기는 사람이)."""
    )

    /** 체류 만료일 기준 알림 날짜: 4개월 전(연장 신청 시작)·30일 전·7일 전 중 오늘 이후만 */
    fun reminders(expiry: LocalDate, today: LocalDate): List<Pair<LocalDate, String>> = listOf(
        expiry.minusMonths(4) to "open", expiry.minusDays(30) to "d30", expiry.minusDays(7) to "d7"
    ).filter { it.first.isAfter(today) || it.first == today }

    fun daysLeft(expiry: LocalDate, today: LocalDate) = ChronoUnit.DAYS.between(today, expiry)

    /** 연장 신청 가능 기간(만료 4개월 전 ~ 만료일)인가 */
    fun canExtend(expiry: LocalDate, today: LocalDate) = !today.isBefore(expiry.minusMonths(4)) && !today.isAfter(expiry)
}

/** 도구 `foreign_life`: 외국인 체류·등록·건강보험·도움 전화 안내 + 체류 만료 알림 */
class ForeignLifeTool : AgentTool {
    override val name = "foreign_life"
    override fun schema(): JSONObject = fn(name,
        "한국에 사는 외국인 생활 도움. action: guide(topic=stay|arc|health|help|life: 공식 기관 안내 → 사용자 언어로 옮겨 show_info 카드, 링크는 url) | " +
            "centers(area=동네, 비우면 지금 위치; type=immigration 출입국·외국인관서|worker 외국인력지원센터|family 가족센터·다문화가족지원센터, 비우면 전부: 가까운 순 → show_places 카드) | visa_set(expiry=yyyy-MM-dd 체류 만료일, kind=체류자격(예: E-9, D-2, F-6) 있으면: 저장하고 4개월 전·30일 전·7일 전 알림) | visa_get(남은 날·연장 가능 여부) | visa_off. " +
            "체류·비자·외국인등록·건강보험·1345·외국인 상담을 물으면 쓴다. 사용자가 체류 만료일을 말하면 묻지 말고 visa_set.",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("guide", "centers", "visa_set", "visa_get", "visa_off"))))
            .put("topic", JSONObject().put("type", "string").put("enum", JSONArray(ForeignInfo.TOPICS.keys.toList())))
            .put("area", s("동네(centers)")).put("type", JSONObject().put("type", "string").put("enum", JSONArray(listOf("immigration", "worker", "family"))))
            .put("expiry", s("체류 만료일 yyyy-MM-dd")).put("kind", s("체류자격(선택)")),
        listOf("action"))
    override fun label(a: JSONObject) = "🛂 " + when (a.optString("action")) {
        "guide" -> "HiKorea · ${a.optString("topic")}"
        "centers" -> "📍 ${a.optString("type").ifBlank { "center" }} ${a.optString("area")}".trim()
        else -> "D-day · ${a.optString("expiry")}".trimEnd(' ', '·')
    }

    /** 가까운 외국인 지원 기관(김치 데이터 서버 /q/foreign_center, 시도·시군구 이름만 보내고 거리는 폰에서) */
    private fun centers(env: ToolEnv, area: String, type: String): String {
        val ctx = env.ctx
        val (lat, lon, _) = com.kekestudio.kimchi.tools.data.PublicKr.where(ctx, area) ?: return "위치를 못 찾음. area(동네)를 물어볼 것"
        val (sido, gu) = com.kekestudio.kimchi.tools.data.PublicKr.region(ctx, lat, lon) ?: return "위치를 못 찾음"
        com.kekestudio.kimchi.tools.data.KimchiData.bind(ctx)
        val d = runCatching { com.kekestudio.kimchi.tools.data.KimchiData.get("foreign_center", mapOf("sido" to sido, "gu" to gu, "type" to type)) }
            .getOrElse { return "기관 목록을 못 읽음(${it.message}). guide(topic=help)의 1345 안내와 하이코리아 '기관 안내' https://www.hikorea.go.kr 링크를 줄 것" }
        val rows = d.optJSONArray("rows") ?: JSONArray()
        val list = (0 until rows.length()).map { rows.getJSONObject(it) }
            .onEach { it.put("km", "%.1f".format(com.kekestudio.kimchi.tools.data.PublicKr.km(lat, lon, it.optDouble("lat"), it.optDouble("lon"))).toDouble()) }
            .sortedBy { it.optDouble("km") }.take(8)
        if (list.isEmpty()) return "$sido $gu 근처 기관 없음${d.optString("note").let { if (it.isBlank()) "" else "($it)" }}. 1345 상담과 하이코리아 기관 안내 링크를 줄 것"
        return "$sido $gu 가까운 순(이름·주소는 한국어 원문 그대로, 종류는 사용자 언어로 옮겨 show_places 카드):\n" + list.joinToString("\n") {
            "- ${it.optString("name")} [${it.optString("type")}] ${it.optDouble("km")}km · ${it.optString("addr")} · ☎ ${it.optString("tel")}" +
                listOf("hours", "langs", "url").mapNotNull { k -> it.optString(k).takeIf { v -> v.isNotBlank() }?.let { v -> " · $v" } }.joinToString("") +
                " (lat ${it.optDouble("lat")}, lng ${it.optDouble("lon")}, 출처 ${it.optString("src")})"
        }
    }

    private fun cancelAll(ctx: android.content.Context) =
        Schedules.all(ctx).filter { it.optString("prompt").startsWith("[체류만료]") }.forEach { Schedules.cancel(ctx, it.optString("id")) }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx; val today = LocalDate.now()
        return when (a.optString("action")) {
            "guide" -> {
                val t = a.optString("topic").ifBlank { "help" }
                (ForeignInfo.TOPICS[t] ?: ForeignInfo.TOPICS["help"]!!) +
                    "\n(사용자 언어로 자연스럽게 옮겨 show_info 카드로. 기관·민원 이름은 한국어 원문 옆에 번역. 수수료·서류처럼 바뀌는 건 web_read 로 공식 누리집 확인)"
            }
            "centers" -> centers(env, a.optString("area"), a.optString("type"))
            "visa_set" -> {
                val exp = runCatching { LocalDate.parse(a.optString("expiry").trim()) }.getOrNull() ?: return "expiry(yyyy-MM-dd)가 필요해요"
                LifeStore.putObj(ctx, "foreign", JSONObject().put("expiry", exp.toString()).put("kind", a.optString("kind")))
                cancelAll(ctx)
                val made = ForeignInfo.reminders(exp, today).map { (d, k) ->
                    val what = when (k) { "open" -> "오늘부터 체류기간 연장 신청 가능(만료 $exp)"; "d30" -> "체류 만료 30일 전($exp)"; else -> "체류 만료 7일 전($exp)" }
                    Thread.sleep(3)   // 예약 id 가 밀리초라 겹치지 않게
                    Schedules.add(ctx, "[체류만료] $what. 사용자 언어로 show_info 카드: 남은 날, 하이코리아 https://www.hikorea.go.kr 전자민원·방문 예약, 상담 1345 (도구는 더 쓰지 않음)", "$d 10:00", "none")
                    "$d $k"
                }
                "저장했어요. 만료 $exp (D-${ForeignInfo.daysLeft(exp, today)}), 연장 신청 ${if (ForeignInfo.canExtend(exp, today)) "지금 가능" else "${exp.minusMonths(4)}부터"}. 알림: ${made.joinToString(", ").ifEmpty { "없음(이미 지남)" }}"
            }
            "visa_get" -> {
                val o = LifeStore.obj(ctx, "foreign")
                val exp = runCatching { LocalDate.parse(o.optString("expiry")) }.getOrNull() ?: return "아직 체류 만료일이 없어요. 물어보고 visa_set"
                "만료 $exp ${o.optString("kind")} · D-${ForeignInfo.daysLeft(exp, today)} · 연장 신청 ${if (ForeignInfo.canExtend(exp, today)) "지금 가능" else if (today.isAfter(exp)) "만료 지남: 바로 1345 상담" else "${exp.minusMonths(4)}부터"}"
            }
            "visa_off" -> { cancelAll(ctx); LifeStore.putObj(ctx, "foreign", JSONObject()); "체류 만료 알림을 껐어요" }
            else -> "action 은 guide|centers|visa_set|visa_get|visa_off"
        }
    }
}
