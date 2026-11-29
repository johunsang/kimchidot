package com.kekestudio.kimchi.tools.ledger

/** 카드·은행 승인 문자 한 건 */
data class Pay(
    val card: String,       // 신한카드, KB국민카드, 카카오뱅크 …
    val amount: Long,       // 원(취소·입금은 음수)
    val merchant: String,
    val kind: String,       // 승인 | 취소 | 출금 | 입금
    val time: String,       // MM/dd HH:mm (문자에 적힌 그대로, 없으면 빈칸)
    val category: String,
)

/** 카드 승인 문자 파싱·월별 요약. 안드로이드 없이 단위 테스트한다 */
object PayParser {
    private val ISSUER = Regex("(KB국민|국민|신한|삼성|현대|롯데|우리|하나|BC|비씨|NH농협|농협|NH|씨티|IBK기업|기업|카카오뱅크|카카오페이|토스뱅크|토스|케이뱅크|새마을|우체국|SC제일|광주|부산|대구|경남|전북|제주)\\s?(카드|체크|은행|뱅크)?")
    private val AMOUNT = Regex("""(\d{1,3}(?:,\d{3})+|\d+)\s*원""")
    private val TIME = Regex("""(\d{1,2}/\d{1,2})\s*(\d{1,2}:\d{2})""")
    private val KIND = Regex("승인\\s*취소|취소|승인|결제|사용|출금|입금|이체")

    /** 카테고리 순서가 중요(쿠팡이츠가 쿠팡보다 먼저) */
    val CATEGORIES = linkedMapOf(
        "배달" to listOf("배달의민족", "배민", "쿠팡이츠", "요기요", "땡겨요", "위메프오"),
        "카페" to listOf("스타벅스", "투썸", "이디야", "메가", "빽다방", "컴포즈", "커피", "카페", "폴바셋", "할리스", "파스쿠찌", "공차", "블루보틀"),
        "편의점" to listOf("GS25", "지에스25", "CU", "씨유", "세븐일레븐", "이마트24", "미니스톱"),
        "교통" to listOf("택시", "카카오T", "카카오모빌리티", "티머니", "코레일", "SRT", "에스알", "버스", "지하철", "T머니", "주유", "오일", "에너지", "GS칼텍스", "SK에너지"),
        "마트" to listOf("이마트", "홈플러스", "롯데마트", "코스트코", "하나로", "트레이더스", "노브랜드"),
        "쇼핑" to listOf("쿠팡", "네이버페이", "11번가", "G마켓", "지마켓", "옥션", "무신사", "올리브영", "다이소", "컬리", "SSG", "알리", "테무"),
        "식비" to listOf("식당", "김밥", "치킨", "피자", "맥도날드", "버거킹", "롯데리아", "BBQ", "BHC", "교촌", "분식", "국밥", "고기", "푸드"),
        "구독·통신" to listOf("넷플릭스", "유튜브", "멜론", "스포티파이", "SKT", "KT", "LGU", "티빙", "쿠팡와우", "애플", "구글"),
        "의료" to listOf("병원", "의원", "약국", "치과", "한의원"),
    )

    fun category(merchant: String): String {
        val m = merchant.uppercase()
        for ((c, keys) in CATEGORIES) if (keys.any { m.contains(it.uppercase()) }) return c
        return "기타"
    }

    /** 승인 문자면 Pay, 아니면 null (광고·인증번호·누적 안내 등은 거른다) */
    fun parse(body: String): Pay? {
        val t = body.replace("[Web발신]", "").replace("[국외발신]", "").trim()
        if (Regex("인증번호|광고|수신거부|이벤트|혜택 안내|명세서|결제 예정|결제예정|청구").containsMatchIn(t)) return null
        val kindM = KIND.find(t) ?: return null
        val amtM = AMOUNT.findAll(t).firstOrNull { !t.substring(maxOf(0, it.range.first - 4), it.range.first).contains(Regex("누적|잔액|한도")) } ?: return null
        val issuer = ISSUER.find(t)?.let { m ->
            val base = m.groupValues[1].let { if (it == "국민") "KB국민" else if (it == "비씨") "BC" else it }
            val suf = m.groupValues[2].ifEmpty { if (Regex("뱅크|토스|카카오페이|은행|우체국|새마을").containsMatchIn(base)) "" else "카드" }
            base + (if (base.endsWith("뱅크")) "" else suf)
        } ?: return null
        val raw = kindM.value.replace(" ", "")
        val kind = when { raw.contains("취소") -> "취소"; raw == "출금" || raw == "이체" -> "출금"; raw == "입금" -> "입금"; else -> "승인" }
        val amount = amtM.groupValues[1].replace(",", "").toLong()
        if (amount <= 0) return null
        val time = TIME.find(t)
        val merchant = merchantOf(t, time, amtM)
        val signed = if (kind == "취소" || kind == "입금") -amount else amount
        return Pay(issuer, signed, merchant, kind, time?.let { "${it.groupValues[1]} ${it.groupValues[2]}" } ?: "", category(merchant))
    }

    private fun merchantOf(t: String, time: MatchResult?, amt: MatchResult): String {
        fun clean(s: String) = s.replace(AMOUNT, " ").replace(KIND, " ").replace(Regex("일시불|\\d+\\s*개월|할부|\\(\\s*\\)|님"), " ")
            .replace(Regex("^[\\s\\-·:|,]+|[\\s\\-·:|,]+$"), "").trim()
        val tail = if (time != null) t.substring(time.range.last + 1) else t.substring(amt.range.last + 1)
        val piece = tail.split(Regex("\\n|누적|잔액|한도|사용가능")).map { clean(it) }.firstOrNull { it.length >= 2 }
        if (piece != null) return piece.take(30)
        // 시간 뒤가 비었으면 마지막 줄(누적 안내 제외)
        return t.lines().map { clean(it) }.lastOrNull { it.length >= 2 && !Regex("누적|잔액|카드|\\d{1,2}/\\d{1,2}").containsMatchIn(it) }?.take(30) ?: ""
    }

    /** 요약: 합계·건수·카테고리별·카드별·가게 상위 */
    fun summarize(list: List<Pay>): String {
        val spend = list.filter { it.kind == "승인" || it.kind == "취소" }
        if (spend.isEmpty()) return "(카드 승인 문자 없음)"
        val total = spend.sumOf { it.amount }
        val sb = StringBuilder("합계 ${won(total)} · ${spend.count { it.kind == "승인" }}건" + (spend.count { it.kind == "취소" }.takeIf { it > 0 }?.let { " (취소 ${it}건 뺌)" } ?: "") + "\n")
        sb.append("카테고리: ").append(spend.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }
            .joinToString(", ") { "${it.key} ${won(it.value)}" }).append("\n")
        sb.append("카드: ").append(spend.groupBy { it.card }.mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }
            .joinToString(", ") { "${it.key} ${won(it.value)}" }).append("\n")
        sb.append("많이 쓴 곳: ").append(spend.groupBy { it.merchant }.mapValues { e -> e.value.sumOf { it.amount } to e.value.size }.entries
            .sortedByDescending { it.value.first }.take(5).joinToString(", ") { "${it.key.ifEmpty { "(가게 모름)" }} ${won(it.value.first)}(${it.value.second}건)" })
        return sb.toString()
    }

    fun won(n: Long): String = String.format(java.util.Locale.KOREA, "%,d원", n)
}
