package com.kekestudio.kimchi

import java.util.Calendar

/**
 * 사진 한 장으로 처리: AI 가 사진에서 읽은 글자(그대로)를 영수증·명함·서류로 정리한다.
 * 안드로이드 기능을 쓰지 않는 순수 로직(단위 테스트 대상).
 */
object PhotoParse {
    data class Receipt(val store: String, val date: String, val total: Int, val items: List<Pair<String, Int>>)
    data class BizCard(val name: String, val company: String, val title: String, val mobile: String,
                       val tel: String, val fax: String, val email: String, val address: String)
    /** kind: calendar(시각 있음) | task(마감·시각 없음) */
    data class DocItem(val kind: String, val text: String, val date: String, val time: String)

    private val DATE4 = Regex("(20\\d{2})\\s*[.\\-/년]\\s*(\\d{1,2})\\s*[.\\-/월]\\s*(\\d{1,2})\\s*일?")
    private val DATE2 = Regex("(?<!\\d)(\\d{2})[.\\-/](\\d{1,2})[.\\-/](\\d{1,2})(?!\\d)")
    private val DATE_MD = Regex("(?<!\\d)(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일")
    private val DATE_SLASH = Regex("(?<![\\d.\\-/])(\\d{1,2})/(\\d{1,2})(?![\\d/])")
    private val TIME = Regex("(?<!\\d)([01]?\\d|2[0-3]):([0-5]\\d)(?::[0-5]\\d)?(?!\\d)")
    private val TIME_KO = Regex("(오전|오후|낮|밤|저녁|아침)?\\s*(\\d{1,2})\\s*시\\s*(?:(\\d{1,2})\\s*분|(반))?")
    private val PHONE = Regex("(\\+82[\\s.-]?|\\(?0)\\d{1,2}\\)?[\\s.)-]?\\d{3,4}[\\s.-]?\\d{4}(?!\\d)")
    private val BIZNO = Regex("\\d{3}-\\d{2}-\\d{5}")
    private val CARDNO = Regex("\\d{4}[-*\\s]+[\\d*]{4}[-*\\s]+[\\d*]{4}[-*\\s]+[\\d*]{2,4}")
    private val AMOUNT = Regex("(?<![\\d,.])(\\d{1,3}(?:,\\d{3})+|\\d{3,8})(?![\\d,])\\s*원?")
    private val EMAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")

    // ---------- 영수증 ----------
    private val TOTAL = Regex("합\\s*계|총\\s*(액|금액|합계|결제)|결제\\s*(금액|액)|받을\\s*금액|청구\\s*금액|판매\\s*금액|승인\\s*금액|TOTAL", RegexOption.IGNORE_CASE)
    private val NOT_TOTAL = Regex("부가세|부가가치|과세|면세|공급가|할인|거스름|받은\\s*금액|잔액|포인트|적립")
    private val HEADER = Regex("영수증|매출\\s*전표|신용\\s*카드|카드\\s*전표|RECEIPT|고객용|가맹점용|재발행|간이", RegexOption.IGNORE_CASE)
    private val META = Regex("사업자|대표|주소|전화|TEL|단말|승인|카드|일시|날짜|번호|POS|계산원|캐셔|할부|부가세|과세|면세|공급가|합\\s*계|총|결제|받을|받은|거스름|품목|단가|수량|금액|감사|교환|환불|포인트|적립|잔액", RegexOption.IGNORE_CASE)

    /** 날짜·시각·전화·사업자·카드 번호를 지운 줄(금액만 남기기) */
    private fun scrub(l: String) = l.replace(DATE4, " ").replace(DATE2, " ").replace(TIME, " ").replace(BIZNO, " ")
        .replace(CARDNO, " ").replace(PHONE, " ")

    private fun amounts(l: String) = AMOUNT.findAll(scrub(l)).mapNotNull { it.groupValues[1].replace(",", "").toIntOrNull() }.filter { it in 100..50_000_000 }.toList()

    fun date(text: String): String {
        DATE4.find(text)?.let { m -> ymd(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { return it } }
        DATE2.findAll(text).forEach { m -> ymd(2000 + m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { return it } }
        return ""
    }

    private fun ymd(y: Int, mo: Int, d: Int) = if (mo in 1..12 && d in 1..31) "%04d-%02d-%02d".format(y, mo, d) else null

    fun receipt(text: String): Receipt {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        // 가게: '상호·가맹점' 칸이 있으면 그 값, 없으면 위에서 첫 이름 줄
        val labeled = lines.firstNotNullOfOrNull { l ->
            Regex("(?:상\\s*호|가맹점\\s*명?|매장\\s*명?|점포\\s*명?)\\s*[:：]?\\s*(.+)").find(l)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
        }
        val store = (labeled ?: lines.take(6).firstOrNull { l ->
            !HEADER.containsMatchIn(l) && !META.containsMatchIn(l) && l.count { it.isLetter() } >= 2 && l.count { it.isDigit() } <= l.length / 3
        }).orEmpty().replace(Regex("\\s{2,}"), " ").take(40)
        // 합계: 합계·결제금액 줄의 마지막 금액(같은 줄에 없으면 다음 줄), 여럿이면 큰 값
        val cands = ArrayList<Int>()
        lines.forEachIndexed { i, l ->
            if (TOTAL.containsMatchIn(l) && !NOT_TOTAL.containsMatchIn(l)) {
                val a = amounts(l).ifEmpty { lines.getOrNull(i + 1)?.let { amounts(it) }.orEmpty() }
                a.lastOrNull()?.let { cands.add(it) }
            }
        }
        val items = lines.mapNotNull { l ->
            if (l == store || META.containsMatchIn(l) || HEADER.containsMatchIn(l) || TOTAL.containsMatchIn(l)) return@mapNotNull null
            val a = amounts(l); val name = l.substringBefore(Regex("\\d").find(l)?.value ?: "\u0000").trim().trimEnd('*', 'x', 'X', '-')
            if (a.isEmpty() || name.count { it.isLetter() } < 2) null else name.take(30) to a.last()
        }.take(20)
        val total = cands.maxOrNull() ?: items.sumOf { it.second }.takeIf { it > 0 } ?: lines.flatMap { amounts(it) }.maxOrNull() ?: 0
        return Receipt(store, date(text), total, items)
    }

    // ---------- 명함 ----------
    private val TITLES = Regex("대표이사|대표|부사장|사장|전무|상무|이사|본부장|센터장|실장|팀장|부장|차장|과장|대리|주임|사원|선임|책임|수석|매니저|원장|교수|연구원|디자이너|개발자|변호사|세무사|회계사|의사|CEO|CTO|CFO|COO|Manager|Director|Engineer|Designer|Developer|President", RegexOption.IGNORE_CASE)
    private val COMPANY = Regex("\\(주\\)|㈜|주식회사|유한회사|\\bCo\\.|\\bInc\\.?|Corp|Ltd|LLC|컴퍼니|그룹|은행|병원|의원|대학교|연구소|스튜디오|협회|재단|법인|센터|코리아|Korea", RegexOption.IGNORE_CASE)
    private val ADDRESS = Regex("특별시|광역시|자치시|[가-힣]+도\\s|[가-힣]+시\\s|[가-힣]+구\\s|[가-힣]+(로|길)\\s?\\d|주소|번지|빌딩|타워|층\\b|\\d+층|\\d+호")

    fun phone(raw: String): String {
        var d = raw.filter { it.isDigit() || it == '+' }
        if (d.startsWith("+82")) d = "0" + d.removePrefix("+82").trimStart('0')
        d = d.filter { it.isDigit() }
        return when {
            d.startsWith("02") && d.length == 9 -> "${d.take(2)}-${d.substring(2, 5)}-${d.takeLast(4)}"
            d.startsWith("02") && d.length == 10 -> "${d.take(2)}-${d.substring(2, 6)}-${d.takeLast(4)}"
            d.length == 10 -> "${d.take(3)}-${d.substring(3, 6)}-${d.takeLast(4)}"
            d.length == 11 -> "${d.take(3)}-${d.substring(3, 7)}-${d.takeLast(4)}"
            else -> d
        }
    }

    fun card(text: String): BizCard {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var mobile = ""; var tel = ""; var fax = ""
        val email = EMAIL.find(text)?.value.orEmpty()
        val used = HashSet<String>()
        lines.forEach { l ->
            PHONE.findAll(l).forEach { m ->
                val before = l.substring(0, m.range.first).takeLast(8).lowercase()
                val num = phone(m.value)
                when {
                    Regex("f(ax)?\\b|f\\.|팩스|f\\s*[:)]").containsMatchIn(before) -> if (fax.isEmpty()) fax = num
                    num.startsWith("01") -> if (mobile.isEmpty()) mobile = num
                    else -> if (tel.isEmpty()) tel = num
                }
                used.add(l)
            }
            if (EMAIL.containsMatchIn(l)) used.add(l)
        }
        val rest = lines.filter { it !in used && !Regex("^(www\\.|https?://)").containsMatchIn(it.lowercase()) }
        val title = rest.firstNotNullOfOrNull { TITLES.find(it)?.value }.orEmpty()
        // 이름: 직함을 빼면 한글 2~4자만 남는 줄(띄어 쓴 '홍 길 동'도)
        val name = rest.firstNotNullOfOrNull { l ->
            val n = l.replace(TITLES, " ").replace(Regex("[/|·,()]"), " ").replace(" ", "")
            n.takeIf { Regex("^[가-힣]{2,4}$").matches(it) && !COMPANY.containsMatchIn(l) && !ADDRESS.containsMatchIn(l) }
        } ?: rest.firstOrNull { l -> Regex("^[A-Z][a-z]+( [A-Z][a-z]+){1,2}$").matches(l.replace(TITLES, "").trim()) && !COMPANY.containsMatchIn(l) }
            ?.replace(TITLES, "")?.trim().orEmpty()
        val address = rest.firstOrNull { ADDRESS.containsMatchIn(it) && !COMPANY.containsMatchIn(it.substringBefore(" ")) && it.count { c -> c.isDigit() } >= 1 }
            ?.replace(Regex("^주소\\s*[:：]?\\s*"), "").orEmpty()
        val company = (rest.firstOrNull { COMPANY.containsMatchIn(it) && it != address }
            ?: rest.firstOrNull { l -> l != address && !l.replace(" ", "").contains(name.ifEmpty { "\u0000" }) && TITLES.find(l) == null && l.count { it.isLetter() } >= 2 })
            .orEmpty().trim()
        return BizCard(name, company, title, mobile, tel, fax, email, address)
    }

    // ---------- 서류(할 일·일정) ----------
    private val DUE = Regex("까지|마감|기한|제출|납부|신청|접수|완료")

    private fun mdDate(l: String, now: Calendar): String? {
        DATE4.find(l)?.let { m -> return ymd(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }
        val m = DATE_MD.find(l) ?: DATE_SLASH.find(l) ?: DATE2.find(l)?.let { x -> return ymd(2000 + x.groupValues[1].toInt(), x.groupValues[2].toInt(), x.groupValues[3].toInt()) } ?: return null
        val mo = m.groupValues[1].toInt(); val d = m.groupValues[2].toInt()
        if (mo !in 1..12 || d !in 1..31) return null
        // 연도가 없으면: 올해. 이미 두 달 넘게 지난 날이면 내년
        var y = now.get(Calendar.YEAR)
        val thisYear = Calendar.getInstance().apply { timeInMillis = now.timeInMillis; set(y, mo - 1, d, 23, 59) }
        if (now.timeInMillis - thisYear.timeInMillis > 60L * 86_400_000) y++
        return ymd(y, mo, d)
    }

    fun time(l: String): String {
        TIME.find(l)?.let { return "%02d:%02d".format(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }
        val m = TIME_KO.find(l) ?: return ""
        var h = m.groupValues[2].toInt(); if (h !in 0..24) return ""
        val min = m.groupValues[3].toIntOrNull() ?: if (m.groupValues[4].isNotEmpty()) 30 else 0
        val ap = m.groupValues[1]
        if ((ap == "오후" || ap == "저녁" || ap == "밤") && h < 12) h += 12
        if (ap.isEmpty() && h in 1..6) h += 12 // "3시 회의" 는 오후로 본다
        return "%02d:%02d".format(h % 24, min)
    }

    fun doc(text: String, now: Long = System.currentTimeMillis()): List<DocItem> {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val head = lines.firstOrNull { mdDate(it, cal) == null }.orEmpty().take(40)
        val out = ArrayList<DocItem>()
        lines.forEach { l ->
            val d = mdDate(l, cal) ?: return@forEach
            val t = time(l.replace(DATE4, " ").replace(DATE2, " ").replace(DATE_MD, " ").replace(DATE_SLASH, " "))
            var what = l.replace(DATE4, " ").replace(DATE2, " ").replace(DATE_MD, " ").replace(DATE_SLASH, " ").replace(TIME, " ")
                .replace(TIME_KO, " ").replace(Regex("\\([월화수목금토일]\\)|[월화수목금토일]요일"), " ")
                .replace(Regex("^[\\s\\-•·*:~▶▷■□○●\\d.)]+"), "").replace(Regex("\\s{2,}"), " ").trim().trim(':', '-', ',', '·')
            if (what.count { it.isLetter() } < 2) what = head
            val kind = if (t.isNotEmpty() && !Regex("까지").containsMatchIn(l)) "calendar" else if (DUE.containsMatchIn(l) || t.isEmpty()) "task" else "calendar"
            out.add(DocItem(kind, what.take(50), d, t))
        }
        return out.distinct().take(6)
    }
}
