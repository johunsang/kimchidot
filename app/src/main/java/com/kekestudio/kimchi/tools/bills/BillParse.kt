package com.kekestudio.kimchi.tools.bills

import java.time.LocalDate

/** 결제·자동이체·고지 문자 → 매달 나가는 돈 */
object BillParse {
    data class Bill(val merchant: String, val amount: Int, val category: String, val date: LocalDate)
    data class Recurring(val merchant: String, val amount: Int, val category: String, val day: Int, val months: Int, val last: LocalDate)

    /** 이름이 문자마다 조금씩 달라도 하나로(정식 이름, 분류) */
    private val KNOWN = listOf(
        "넷플릭스|NETFLIX|Netflix" to ("넷플릭스" to "구독"), "유튜브|YouTube|YOUTUBE|Google YouTube" to ("유튜브 프리미엄" to "구독"),
        "티빙|TVING" to ("티빙" to "구독"), "웨이브|wavve" to ("웨이브" to "구독"), "디즈니|Disney" to ("디즈니+" to "구독"),
        "쿠팡\\s*와우|쿠팡와우|로켓와우" to ("쿠팡 와우" to "구독"), "왓챠|WATCHA" to ("왓챠" to "구독"), "멜론|Melon" to ("멜론" to "구독"),
        "지니뮤직|지니" to ("지니" to "구독"), "스포티파이|Spotify" to ("스포티파이" to "구독"), "네이버\\s*플러스|네이버플러스" to ("네이버플러스 멤버십" to "구독"),
        "배민클럽|배달의민족" to ("배민클럽" to "구독"), "요기패스" to ("요기패스" to "구독"), "애플|Apple|APPLE\\.COM" to ("애플" to "구독"),
        "Google Play|구글플레이|GOOGLE" to ("구글" to "구독"), "ChatGPT|OPENAI|OpenAI" to ("ChatGPT" to "구독"), "Claude|ANTHROPIC|Anthropic" to ("Claude" to "구독"),
        "SKT|SK텔레콤|SK 텔레콤" to ("SKT" to "통신"), "(?<![A-Z])KT(?![A-Z])|케이티" to ("KT" to "통신"), "LG\\s*U\\+|LGU\\+|엘지유플러스|LG유플러스" to ("LG U+" to "통신"),
        "알뜰폰|헬로모바일|티플러스|프리티" to ("알뜰폰" to "통신"),
        "관리비" to ("관리비" to "관리비"), "한국전력|한전|전기요금" to ("전기요금" to "공과금"), "도시가스|가스요금" to ("도시가스" to "공과금"),
        "수도요금|상수도" to ("수도요금" to "공과금"), "보험료|생명보험|화재보험|손해보험" to ("보험" to "보험"), "학원" to ("학원비" to "교육"),
    )
    private val PAY = Regex("승인|결제|자동이체|출금|청구|납부|고지|이용요금|정기")
    private val NO = Regex("취소|거절|실패|한도초과|잔액부족|인증번호|광고")
    private val AMOUNT = Regex("(\\d{1,3}(?:,\\d{3})+|\\d{3,8})\\s*원")

    fun amount(body: String): Int? = AMOUNT.findAll(body)
        .filterNot { m -> body.substring(maxOf(0, m.range.first - 6), m.range.first).contains(Regex("누적|잔액|한도")) }
        .firstOrNull()?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()

    fun parse(body: String, date: LocalDate): Bill? {
        if (!PAY.containsMatchIn(body) || NO.containsMatchIn(body)) return null
        val amt = amount(body) ?: return null
        if (amt < 500) return null
        KNOWN.firstOrNull { Regex(it.first).containsMatchIn(body) }?.let { return Bill(it.second.first, amt, it.second.second, date) }
        // 카드 승인 문자: 시각(11/05 09:12) 뒤에 가게 이름이 온다
        val shop = Regex("\\d{1,2}/\\d{1,2}\\s+\\d{1,2}:\\d{2}\\s*\\n?\\s*([^\\n\\d]{2,20}?)\\s*(?:\\n|누적|잔액|$)").find(body)?.groupValues?.get(1)?.trim()
        return Bill(shop?.takeIf { it.isNotEmpty() } ?: return null, amt, "카드", date)
    }

    /** 2달 넘게 나오거나 구독·통신·관리비·공과금·보험이면 매달 나가는 돈으로 본다 */
    fun recurring(bills: List<Bill>): List<Recurring> = bills.groupBy { it.merchant }.mapNotNull { (m, l) ->
        val months = l.map { it.date.year * 12 + it.date.monthValue }.distinct().size
        val cat = l.first().category
        if (months < 2 && cat !in setOf("구독", "통신", "관리비", "공과금", "보험", "교육")) return@mapNotNull null
        val last = l.maxByOrNull { it.date }!!
        val day = l.map { it.date.dayOfMonth }.sorted().let { it[it.size / 2] }
        Recurring(m, last.amount, cat, day, months, last.date)
    }.sortedBy { it.day }

    /** 다음 결제 예정일(이번 달 그날이 지났으면 다음 달, 짧은 달은 말일) */
    fun nextDue(day: Int, today: LocalDate): LocalDate {
        fun at(m: LocalDate) = m.withDayOfMonth(minOf(day, m.lengthOfMonth()))
        val thisMonth = at(today.withDayOfMonth(1))
        return if (thisMonth.isAfter(today)) thisMonth else at(today.withDayOfMonth(1).plusMonths(1))
    }
}
