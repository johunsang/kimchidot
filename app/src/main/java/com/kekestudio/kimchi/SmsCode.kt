package com.kekestudio.kimchi

/**
 * 문자 인증번호 찾기(2026-11-14 사용자 결정: "인증번호도 다루게 해").
 * 지키는 선: 비서가 방금 요청한 번호만, 결제·송금 번호는 넣지 않고 사람에게, 번호 값은 AI·기록에 남기지 않는다.
 */
object SmsCode {
    private val KEY = Regex("인증|본인 ?확인|확인 ?번호|보안 ?코드|verification|verify|passcode|OTP|code", RegexOption.IGNORE_CASE)
    /** 4~8자리 숫자. 전화번호·날짜·금액 조각은 뺀다 */
    private val NUM = Regex("(?<![\\d\\-.,])\\d{4,8}(?![\\d\\-.,]*\\d|\\s*(?:원|년|번지|호))")
    private val MONEY = Regex("결제|송금|이체|출금|승인|구매|주문|\\d[\\d,]*\\s*원|payment|transfer|purchase", RegexOption.IGNORE_CASE)
    private val PAY_URL = Regex("pay|checkout|order|settle|transfer|remit|결제|주문", RegexOption.IGNORE_CASE)

    /** 인증번호 문자면 그 번호, 아니면 null. 낱말(인증 등) 뒤에 나온 숫자를 먼저 본다 */
    fun find(body: String): String? {
        val k = KEY.find(body) ?: return null
        val all = NUM.findAll(body).toList()
        return (all.firstOrNull { it.range.first > k.range.first } ?: all.firstOrNull())?.value
    }

    /** 문자에 서비스 이름이 적혀 있으면 그 서비스의 사이트에서만 넣는다(2026-11-27 보안 점검 B2).
     *  가짜 페이지가 "문자 인증 필요"를 띄워 네이버·카카오·은행 로그인 인증번호를 받아 가는 것을 막는다. 이름 → 그 서비스 주소의 끝 */
    private val SERVICES: List<Pair<Regex, List<String>>> = listOf(
        Regex("네이버|NAVER", RegexOption.IGNORE_CASE) to listOf("naver.com", "naver.net", "navercorp.com"),
        Regex("카카오|kakao", RegexOption.IGNORE_CASE) to listOf("kakao.com", "kakaocorp.com", "daum.net", "kakaopay.com", "kakaobank.com", "kakaot.com"),
        Regex("쿠팡|coupang", RegexOption.IGNORE_CASE) to listOf("coupang.com"),
        Regex("구글|Google|G-\\d{4,}", RegexOption.IGNORE_CASE) to listOf("google.com", "google.co.kr", "youtube.com"),
        Regex("토스|toss", RegexOption.IGNORE_CASE) to listOf("toss.im", "tossbank.com", "tosspayments.com"),
        Regex("애플|Apple", RegexOption.IGNORE_CASE) to listOf("apple.com", "icloud.com"),
        Regex("삼성 ?계정|Samsung account", RegexOption.IGNORE_CASE) to listOf("samsung.com"),
        Regex("당근") to listOf("daangn.com", "karrotmarket.com"),
        Regex("배달의 ?민족|배민") to listOf("baemin.com", "woowahan.com"),
        Regex("인스타그램|Instagram|페이스북|Facebook|Meta", RegexOption.IGNORE_CASE) to listOf("instagram.com", "facebook.com", "meta.com", "threads.net"),
        Regex("국민은행|KB ?국민|KB스타") to listOf("kbstar.com"),
        Regex("신한은행|신한 ?SOL") to listOf("shinhan.com"),
        Regex("우리은행") to listOf("wooribank.com"),
        Regex("하나은행") to listOf("kebhana.com", "hanabank.com"),
        Regex("농협|NH") to listOf("nonghyup.com"),
        Regex("기업은행|IBK") to listOf("ibk.co.kr"),
    )

    /** 문자가 어느 서비스 것인지 알 수 있고 지금 사이트가 그 서비스가 아니면 그 서비스 이름(넣지 말 것). 그 밖에는 null */
    fun wrongSite(body: String, url: String): String? {
        val host = url.substringAfter("://", "").substringBefore('/').substringBefore('?').substringAfter('@').substringBefore(':').lowercase()
        if (host.isEmpty()) return null
        for ((name, hosts) in SERVICES) {
            val m = name.find(body) ?: continue
            if (hosts.none { host == it || host.endsWith(".$it") }) return m.value
        }
        return null
    }

    /** 돈이 움직이는 인증인가: 문자 글이나 지금 화면 주소로 본다 */
    fun money(body: String, url: String): Boolean = MONEY.containsMatchIn(body) || PAY_URL.containsMatchIn(url.substringBefore('?'))

    /** 받은 문자(새것부터)에서 since 뒤에 온 인증번호 문자를 until 까지 기다린다. (번호, 문자 글) 또는 null */
    fun waitFor(since: Long, until: Long, stop: () -> Boolean, inbox: (Long) -> List<String>): Pair<String, String>? {
        while (true) {
            for (b in inbox(since)) find(b)?.let { return it to b }
            if (stop() || System.currentTimeMillis() >= until) return null
            Thread.sleep(2000)
        }
    }
}
