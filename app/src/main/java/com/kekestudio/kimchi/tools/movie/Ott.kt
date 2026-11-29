package com.kekestudio.kimchi.tools.movie

import java.net.URLEncoder

/**
 * 한국에서 많이 쓰는 OTT 목록 하나로: 이름·부르는 말·색·안드로이드 앱·검색 주소·Streaming Availability id.
 * 카드 딱지·앱 열기·'내 OTT'·검색이 모두 이걸 쓴다.
 * U+모바일tv(2026-05-31 종료)·네이버 시리즈온(2024-12-18 판매 종료)은 뺐다
 */
object Ott {
    data class Svc(
        val name: String, val words: Regex, val color: Int, val pkg: String, val home: String,
        val searchUrl: String, val saId: String? = null, val provider: Regex = words,
    ) {
        fun search(q: String) = searchUrl.replace("{q}", URLEncoder.encode(q, "UTF-8"))
    }

    private fun r(s: String) = Regex(s, RegexOption.IGNORE_CASE)

    val ALL = listOf(
        Svc("넷플릭스", r("넷플|netflix"), 0xFFE50914.toInt(), "com.netflix.mediaclient", "https://www.netflix.com/", "https://www.netflix.com/search?q={q}", "netflix", r("^netflix")),
        Svc("티빙", r("티빙|tving"), 0xFFFF153C.toInt(), "net.cj.cjhv.gs.tving", "https://www.tving.com/", "https://www.tving.com/search?keyword={q}"),
        Svc("쿠팡플레이", r("쿠팡\\s*플레이|쿠플|coupang"), 0xFF3D5AFE.toInt(), "com.coupang.mobile.play", "https://www.coupangplay.com/", "https://www.coupangplay.com/search?q={q}"),
        Svc("디즈니+", r("디즈니|disney"), 0xFF0063E5.toInt(), "com.disney.disneyplus", "https://www.disneyplus.com/", "https://www.disneyplus.com/search?q={q}", "disney"),
        Svc("웨이브", r("웨이브|wavve"), 0xFF1351F9.toInt(), "kr.co.captv.pooqV2", "https://www.wavve.com/", "https://www.wavve.com/search?searchWord={q}"),
        Svc("왓챠", r("왓챠|watcha"), 0xFFFF0558.toInt(), "com.frograms.wplay", "https://watcha.com/", "https://watcha.com/search?query={q}"),
        Svc("애플TV", r("애플\\s*tv|apple\\s*tv"), 0xFF000000.toInt(), "com.apple.atve.androidtv.appletv", "https://tv.apple.com/kr", "https://tv.apple.com/kr/search?term={q}", "apple", r("apple tv")),
        Svc("프라임 비디오", r("프라임|prime\\s*video|아마존"), 0xFF00A8E1.toInt(), "com.amazon.avod.thirdpartyclient", "https://www.primevideo.com/", "https://www.primevideo.com/search/ref=atv_nb_sug?phrase={q}", "prime", r("amazon|prime video")),
        Svc("라프텔", r("라프텔|laftel"), 0xFF816BFF.toInt(), "laftel.net.laftel", "https://laftel.net/", "https://laftel.net/search?keyword={q}"),
        Svc("MUBI", r("mubi"), 0xFF001489.toInt(), "com.mubi", "https://mubi.com/", "https://mubi.com/search?query={q}", "mubi"),
    )
    private val byName = ALL.associateBy { it.name }

    fun get(name: String): Svc? = byName[name]
    /** 사용자 말 → 첫 OTT(없으면 null) */
    fun word(text: String): Svc? = ALL.firstOrNull { it.words.containsMatchIn(text) }
    /** 사용자 말 → 언급한 OTT 모두("티빙이랑 쿠팡플레이만 있어") */
    fun words(text: String): List<Svc> = ALL.filter { it.words.containsMatchIn(text) }
    /** TMDB·JustWatch 의 영어 서비스 이름 → 우리 이름 */
    fun fromProvider(raw: String): Svc? = ALL.firstOrNull { it.provider.containsMatchIn(raw) }
    fun fromSa(id: String): Svc? = ALL.firstOrNull { it.saId == id }
    /** Streaming Availability 가 한국에서 다루는 곳(나머지는 그 OTT 검색 화면으로 확인) */
    val SA_IDS: Set<String> = ALL.mapNotNull { it.saId }.toSet()

    /** 요금(원/월). verified=공식 페이지에서 확인, 아니면 기사·블로그 기준. 확인 날짜를 같이 보여 준다 */
    data class Price(val name: String, val plans: String, val source: String, val verified: Boolean)
    const val PRICE_CHECKED = "2026-11-13"
    val PRICES = listOf(
        Price("넷플릭스", "광고형 스탠다드 7,000 · 스탠다드 13,500 · 프리미엄 17,000", "https://help.netflix.com/ko/node/24926", true),
        Price("디즈니+", "광고형 스탠다드 7,000 · 스탠다드 11,500 · 프리미엄 16,500 · 티빙 묶음 18,000 · 티빙·웨이브 묶음 21,500", "https://www.disneyplus.com/ko-kr", true),
        Price("애플TV", "6,500", "https://www.apple.com/kr/apple-tv/", true),
        Price("티빙", "광고형 스탠다드 5,500 · 베이직 9,500 · 스탠다드 13,500 · 프리미엄 17,000(웹 결제)", "https://www.tving.com/membership/tving", false),
        Price("쿠팡플레이", "와우 멤버십 7,890 에 포함 · 일반 회원 무료(광고·일부 작품)", "https://www.coupangplay.com/", false),
        Price("웨이브", "광고형 5,500 · 베이직 7,900 · 스탠다드 10,900 · 프리미엄 13,900", "https://www.wavve.com/", false),
        Price("왓챠", "베이직 7,900 · 프리미엄 12,900", "https://watcha.com/", false),
        Price("라프텔", "베이직 9,900 · 프리미엄 14,900(웹 결제, 앱 결제는 더 비쌈)", "https://laftel.net/membership", false),
        Price("프라임 비디오", "미화 5.99달러(한국 원화 가격 미확인)", "https://www.primevideo.com/", false),
    )
}
