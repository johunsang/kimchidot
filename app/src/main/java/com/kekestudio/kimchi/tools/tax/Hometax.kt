package com.kekestudio.kimchi.tools.tax

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * 홈택스(모바일 손택스 mob.hometax.go.kr) 메뉴·세금 기한 계산·화면 글 정리.
 * 화면과 떨어뜨려 단위 테스트한다. 메뉴 주소(actionId)는 손택스 전체메뉴에서 확인한 값(2026-11).
 */
object Hometax {
    const val HOME = "https://mob.hometax.go.kr/jsonAction.do?actionId=UTBPPZAA01F001"
    /** 손택스 통합 로그인(간편인증·공동인증서·아이디) */
    const val LOGIN = "https://mob.hometax.go.kr/jsonAction.do?actionId=UTBMPBAA01F001"
    val COOKIE_HOSTS = listOf("https://hometax.go.kr", "https://mob.hometax.go.kr", "https://mob.tbht.hometax.go.kr", "https://mob.tbys.hometax.go.kr", "https://mob.tbcr.hometax.go.kr")

    private const val HT = "mob.tbht.hometax.go.kr"
    private const val YS = "mob.tbys.hometax.go.kr"
    private const val CR = "mob.tbcr.hometax.go.kr"

    data class Menu(val id: String, val name: String, val icon: String, val host: String, val action: String, val group: String) {
        val url get() = "https://$host/jsonAction.do?actionId=$action"
    }

    val MENUS = listOf(
        // 연말정산
        Menu("yearend_data", "연말정산 간소화 자료 조회", "📑", YS, "UTBYSDAA01F001", "yearend"),
        Menu("yearend_calc", "연말정산 예상세액 계산", "🧮", YS, "UTBYSEAA01F001", "yearend"),
        Menu("yearend_form", "연말정산 공제신고서 작성", "✍️", YS, "UTBYSEBA01F001", "yearend"),
        Menu("yearend_consent", "부양가족 자료 제공동의", "👨‍👩‍👧", YS, "UTBYSDAB01F001", "yearend"),
        Menu("yearend_medical", "조회되지 않는 의료비 신고", "🏥", YS, "UTBYSDAC01F001", "yearend"),
        // 현금영수증·카드
        Menu("cash_receipt", "현금영수증 사용내역(소득공제)", "🧾", CR, "UTBCRJA001F001", "receipts"),
        Menu("cash_receipt_sum", "현금영수증 사용내역 누계", "🧾", CR, "UTBCRJA003F001", "receipts"),
        // 종합소득세
        Menu("income_guide", "종합소득세 확정신고 안내", "📘", HT, "UTBRNAAC01F001", "income"),
        Menu("income_help", "종합소득세 신고도움서비스", "💡", HT, "UTBRNAAT32F001", "income"),
        Menu("income_easy", "종합소득세 모두채움·단순경비율 신고", "📝", HT, "UTBRNAAC03F001&rtnClDetailCd=01&cvaKndCd=FA006", "income"),
        Menu("income_general", "종합소득세 일반신고", "📝", HT, "UTBRNAAC24F001&rtnClDetailCd=01", "income"),
        Menu("income_wage", "종합소득세 근로소득 신고", "📝", HT, "UTBRNAAT34F001", "income"),
        // 부가가치세
        Menu("vat_help", "부가가치세 신고도움서비스", "💡", HT, "UTBRNAA130F001", "vat"),
        Menu("vat_prefill", "부가가치세 정기신고(미리채움)", "📝", HT, "UTBRNAA811F001", "vat"),
        Menu("vat_zero", "부가가치세 무실적 신고", "📝", HT, "UTBRNAA900F001", "vat"),
        Menu("vat_preset", "부가가치세 예정고지 세액", "📮", HT, "UTBRNAA801F001", "vat"),
        Menu("filed", "신고내역 조회", "📂", HT, "UTBRNAAZ31F001", "filed"),
        // 납부·환급
        Menu("pay_due", "납부할 세액 조회", "💳", HT, "UTBRMAAC01F001", "pay"),
        Menu("pay_history", "납부내역 조회", "📜", HT, "UTBRMAAC09F001", "pay"),
        Menu("refund", "환급금 조회", "💰", HT, "UTBRDAAA02F001", "pay"),
        Menu("notice", "전자고지 열람", "📮", HT, "UTBNFAAA51F001", "pay"),
        // 증명 발급
        Menu("cert_income", "소득금액증명 발급", "📄", HT, "UTBSFAAM03F001", "cert"),
        Menu("cert_biz", "사업자등록증명 발급", "🏢", HT, "UTBABAAA36F001", "cert"),
        Menu("cert_taxpaid", "납세증명서(국세완납증명) 발급", "📄", HT, "UTBRDAAA05F001", "cert"),
        Menu("cert_payhist", "납부내역증명 발급", "📄", HT, "UTBRDAAA08F001", "cert"),
        Menu("cert_vat", "부가가치세 과세표준증명 발급", "📄", HT, "UTBRNAA950F001", "cert"),
        Menu("cert_list", "발급한 증명 조회·저장", "🗂️", HT, "UTBCAABA09F001", "cert"),
    )

    fun menu(id: String) = MENUS.firstOrNull { it.id == id }

    /** 바로가기 카드 순서 */
    val SHORTCUTS = listOf("yearend_data", "cash_receipt", "income_help", "vat_help", "pay_due", "pay_history", "cert_income", "cert_biz")

    /** 증명 종류 말 → 메뉴 */
    fun certMenu(kind: String): Menu? {
        val k = kind.replace(" ", "")
        val id = when {
            Regex("사업자|biz").containsMatchIn(k) -> "cert_biz"
            Regex("완납|납세증명|taxpaid").containsMatchIn(k) -> "cert_taxpaid"
            Regex("납부내역|납세사실|payhist").containsMatchIn(k) -> "cert_payhist"
            Regex("과세표준|부가|vat").containsMatchIn(k) -> "cert_vat"
            Regex("발급한|목록|list|내역조회").containsMatchIn(k) -> "cert_list"
            Regex("소득|income").containsMatchIn(k) || k.isBlank() -> "cert_income"
            else -> null
        }
        return id?.let(::menu)
    }

    // ---------------- 세금 기한 ----------------

    data class Deadline(val id: String, val name: String, val icon: String, val start: LocalDate?, val due: LocalDate, val who: String, val note: String = "") {
        fun inProgress(today: LocalDate) = start != null && !today.isBefore(start) && !today.isAfter(due)
        fun daysLeft(today: LocalDate) = java.time.temporal.ChronoUnit.DAYS.between(today, due)
    }

    /** 해마다 같은 날(평일로 미루기 전): id, 이름, 아이콘, 시작(월,일), 마감(월,일), 대상, 덧붙임 */
    private data class Rule(val id: String, val name: String, val icon: String, val sm: Int?, val sd: Int?, val dm: Int, val dd: Int, val who: String, val note: String = "")

    private val RULES = listOf(
        Rule("income", "종합소득세 확정신고·납부", "📘", 5, 1, 5, 31, "사업·프리랜서·임대·연금·기타 소득이 있는 사람, 연말정산 못 한 근로자",
            "성실신고확인 대상은 6월 30일까지 · 근로·자녀장려금 정기 신청도 같은 기간"),
        Rule("vat2", "부가가치세 확정신고(2기, 7~12월분)", "🧾", 1, 1, 1, 25, "개인 일반과세자", "간이과세자는 같은 날 1년치(전년 1~12월) 신고"),
        Rule("vat1", "부가가치세 확정신고(1기, 1~6월분)", "🧾", 7, 1, 7, 25, "개인 일반과세자"),
        Rule("vat_pre1", "부가가치세 예정고지 납부(1기)", "📮", null, null, 4, 25, "개인 일반과세자(고지서 받은 경우)", "고지서 금액 납부, 신고는 안 해도 됨"),
        Rule("vat_pre2", "부가가치세 예정고지 납부(2기)", "📮", null, null, 10, 25, "개인 일반과세자(고지서 받은 경우)", "고지서 금액 납부, 신고는 안 해도 됨"),
        Rule("income_mid", "종합소득세 중간예납", "📮", 11, 1, 11, 30, "작년 종합소득세를 낸 사업자(고지서 받은 경우)"),
        Rule("yearend_open", "연말정산 간소화 자료 열림", "📑", null, null, 1, 15, "근로자", "회사 제출 기한은 회사마다 다름(보통 1월 말~2월)"),
        Rule("faithful", "종합소득세 성실신고확인 신고", "📘", 6, 1, 6, 30, "성실신고확인 대상 사업자"),
    )

    /** 공휴일(고정 + 설·추석·대체공휴일 2026~2032). 신고 기한이 쉬는 날이면 다음 평일로 미뤄진다(국세기본법 제5조) */
    private val FIXED = listOf(1 to 1, 3 to 1, 5 to 5, 6 to 6, 8 to 15, 10 to 3, 10 to 9, 12 to 25)
    private val LUNAR = listOf(
        "2026-02-16", "2026-02-17", "2026-02-18", "2026-09-24", "2026-09-25", "2026-09-26", "2026-09-28", "2026-10-05",
        "2027-02-06", "2027-02-07", "2027-02-08", "2027-02-09", "2027-09-14", "2027-09-15", "2027-09-16",
        "2028-01-25", "2028-01-26", "2028-01-27", "2028-10-02", "2028-10-03", "2028-10-04", "2028-10-05",
        "2029-02-12", "2029-02-13", "2029-02-14", "2029-09-21", "2029-09-22", "2029-09-23", "2029-09-24",
        "2030-02-02", "2030-02-03", "2030-02-04", "2030-02-05", "2030-09-11", "2030-09-12", "2030-09-13",
        "2031-01-22", "2031-01-23", "2031-01-24", "2031-09-30", "2031-10-01", "2031-10-02",
        "2032-02-10", "2032-02-11", "2032-02-12", "2032-09-18", "2032-09-19", "2032-09-20", "2032-09-21",
    ).map(LocalDate::parse).toSet()

    fun isHoliday(d: LocalDate): Boolean =
        d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY || (d.monthValue to d.dayOfMonth) in FIXED || d in LUNAR

    /** 쉬는 날이면 다음 평일 */
    fun nextBusinessDay(d: LocalDate): LocalDate { var x = d; while (isHoliday(x)) x = x.plusDays(1); return x }

    private fun inYear(r: Rule, y: Int): Deadline {
        val raw = LocalDate.of(y, r.dm, r.dd)
        // 연말정산 열림은 '여는 날'이라 미루지 않는다
        val due = if (r.id == "yearend_open") raw else nextBusinessDay(raw)
        val start = if (r.sm != null && r.sd != null) LocalDate.of(y, r.sm, r.sd) else null
        return Deadline(r.id, r.name, r.icon, start, due, r.who, r.note)
    }

    /** 오늘 이후(오늘 포함) 다가오는 기한, 가까운 순 */
    fun upcoming(today: LocalDate, ids: Collection<String>? = null): List<Deadline> =
        RULES.filter { ids == null || it.id in ids }.map { r ->
            inYear(r, today.year).let { if (it.due.isBefore(today)) inYear(r, today.year + 1) else it }
        }.sortedBy { it.due }

    /** 사용자 말·taxes 값 → 기한 id 묶음 */
    fun taxIds(taxes: String): Set<String> {
        val t = taxes.replace(" ", "").lowercase()
        if (t.isBlank() || t.contains("all") || t.contains("전부") || t.contains("모두")) return RULES.map { it.id }.toSet()
        val out = mutableSetOf<String>()
        if (Regex("종합소득|종소세|소득세|income").containsMatchIn(t)) out += listOf("income", "income_mid")
        if (Regex("성실").containsMatchIn(t)) out += "faithful"
        if (Regex("부가|vat").containsMatchIn(t)) out += listOf("vat1", "vat2", "vat_pre1", "vat_pre2")
        if (Regex("연말정산|yearend").containsMatchIn(t)) out += "yearend_open"
        return out.ifEmpty { RULES.map { it.id }.toSet() }
    }

    /** 알림을 거는 기한(납부 고지·열림 안내는 빼고 신고 마감만 기본) */
    val REMIND_DEFAULT = setOf("income", "vat1", "vat2")

    /** 마감 전날 알림 시각("yyyy-MM-dd 09:00"), 이미 지났으면 null */
    fun remindAt(d: Deadline, now: java.time.LocalDateTime): String? {
        val at = d.due.minusDays(1).atTime(9, 0)
        if (!at.isAfter(now)) return null
        return "%04d-%02d-%02d 09:00".format(at.year, at.monthValue, at.dayOfMonth)
    }

    /** 카드에 보이는 날짜(고른 앱 언어). AI 글은 fmt */
    fun shownDate(d: LocalDate): String = if (ToolText.isKo()) fmt(d) else
        "${d.monthValue}/${d.dayOfMonth} (${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, ToolText.locale())})"

    fun fmt(d: LocalDate): String {
        val w = "월화수목금토일"[d.dayOfWeek.value - 1]
        return "${d.monthValue}월 ${d.dayOfMonth}일($w)"
    }

    fun deadlineCard(today: LocalDate, list: List<Deadline>): JSONObject {
        val rows = JSONArray()
        list.take(6).forEach { d ->
            val left = d.daysLeft(today)
            val whenTxt = when {
                d.inProgress(today) -> ToolText.t(R.string.t_ht_filing, shownDate(d.due), "$left")
                left == 0L -> ToolText.t(R.string.t_ht_today)
                d.start != null -> "${shownDate(d.start)}~${shownDate(d.due)}"
                else -> shownDate(d.due) + if (left in 1..60) " (D-$left)" else ""
            }
            rows.put(JSONObject().put("icon", d.icon).put("label", d.name).put("value", whenTxt))
        }
        return JSONObject().put("type", "info").put("icon", "🗓️").put("title", ToolText.t(R.string.t_ht_deadlines))
            .put("subtitle", ToolText.t(R.string.t_ht_dl_sub))
            .put("rows", rows)
            .put("note", ToolText.t(R.string.t_ht_dl_note))
            .put("url", Menu("", "", "", HT, "UTBRNAAC01F001", "").url).put("url_label", ToolText.t(R.string.t_ht_guide))
    }

    // ---------------- 화면 글 ----------------

    /** 로그인 안 된 화면인지: 로그인 화면 주소이거나 '로그인이 필요한 화면' 알림 */
    fun isLoginPage(url: String, body: String = ""): Boolean =
        Regex("UTBMPBAA0[12]F001|UTBMPBAA06F001", RegexOption.IGNORE_CASE).containsMatchIn(url) ||
            Regex("로그인이\\s*필요한\\s*(화면|서비스|메뉴)|로그인\\s*후\\s*이용|로그인\\s*페이지로\\s*이동").containsMatchIn(body)

    /** 주민번호·전화번호·계좌처럼 보이는 숫자를 가린다(카드·로그에 남기지 않음) */
    fun mask(s: String): String = s
        .replace(Regex("\\b\\d{6}\\s*-\\s*[1-8][\\d*]{6}\\b"), "******-*******")
        .replace(Regex("\\b\\d{6}\\s*-\\s*[1-8]\\*+"), "******-*******")
        .replace(Regex("\\b01[016789]-?\\d{3,4}-?\\d{4}\\b"), "010-****-****")
        .replace(Regex("\\b\\d{3,6}-\\d{2,6}-\\d{4,8}(-\\d{1,3})?\\b")) { m -> if (m.value.count { it.isDigit() } >= 11) m.value.take(4) + "****" else m.value }

    private val MONEY = Regex("(-?[\\d,]{1,15})\\s*원")

    /**
     * 화면 글에서 '이름 … 금액원' 줄을 뽑는다. 이름이 금액 앞 줄에 있는 표 모양도 읽는다.
     * 반환: (이름, "1,234원") 최대 n개, 0원·이름 없는 줄은 뺀다
     */
    fun amounts(body: String, n: Int = 6, want: Regex? = null): List<Pair<String, String>> {
        val lines = body.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        val out = mutableListOf<Pair<String, String>>()
        val seen = mutableSetOf<String>()
        for ((i, l) in lines.withIndex()) {
            val m = MONEY.find(l) ?: continue
            if (m.groupValues[1].replace(",", "").trimStart('-').all { it == '0' }) continue
            var label = l.substring(0, m.range.first).replace(Regex("[:：|]"), " ").trim()
            if (label.length < 2 && i > 0 && !MONEY.containsMatchIn(lines[i - 1])) label = lines[i - 1]
            label = label.replace(Regex("\\s+"), " ").take(24)
            if (label.length < 2 || Regex("수수료율|예시|예\\)|최대|한도").containsMatchIn(label)) continue
            if (want != null && !want.containsMatchIn(label)) continue
            if (!seen.add(label)) continue
            out += label to (m.groupValues[1] + "원")
            if (out.size >= n) break
        }
        return out
    }

    /** 읽은 화면 → 정보 카드(금액 줄이 없으면 null) */
    fun amountCard(m: Menu, body: String, note: String, want: Regex? = null): JSONObject? {
        val a = amounts(mask(body), 6, want)
        if (a.isEmpty()) return null
        val rows = JSONArray()
        a.forEach { (k, v) -> rows.put(JSONObject().put("icon", "•").put("label", k).put("value", v)) }
        return JSONObject().put("type", "info").put("icon", m.icon).put("title", m.name).put("subtitle", ToolText.t(R.string.t_ht_read))
            .put("rows", rows).put("note", note).put("url", m.url).put("url_label", ToolText.t(R.string.t_ht_view))
    }

    /** 바로가기 카드 */
    fun shortcutsCard(ids: List<String> = SHORTCUTS, title: String = ToolText.t(R.string.t_ht_shortcuts)): JSONObject {
        val items = JSONArray()
        ids.mapNotNull(::menu).forEach { m -> items.put(JSONObject().put("title", "${m.icon} ${m.name}").put("url", m.url).put("source", ToolText.t(R.string.t_ht_src_login))) }
        return JSONObject().put("type", "links").put("title", title).put("items", items)
    }

    /** 화면 본문(가린 뒤) */
    const val BODY_JS = "(document.querySelector('#container,#wrap,main')||document.body).innerText.replace(/\\n\\s*\\n+/g,'\\n').slice(0,6000)"

    /** 보이는 '조회' 단추 하나만 누른다(읽기 전용 화면용, 신고·납부·발급 단추는 안 누름) */
    const val QUERY_JS = """(function(){
      var b=[].slice.call(document.querySelectorAll('a,button,input[type=button],span[onclick]')).filter(function(x){
        var t=(x.innerText||x.value||'').replace(/\s+/g,'');var r=x.getBoundingClientRect();
        return r.width>10&&r.height>10&&/^(조회|조회하기)$/.test(t);})[0];
      if(!b) return 'none'; b.click(); return 'clicked';})()"""

    /** 화면 위 알림창 글(손택스는 HTML 알림창) */
    const val ALERT_JS = "(function(){var a=[].slice.call(document.querySelectorAll('.w2window,.ui-dialog,.layer_pop,.pop_wrap,[role=dialog],[class*=alert],[class*=popup]')).filter(function(x){var r=x.getBoundingClientRect();return r.width>50&&r.height>30}).map(function(x){return x.innerText.trim()}).join('\\n');return a.slice(0,600)})()"
}
