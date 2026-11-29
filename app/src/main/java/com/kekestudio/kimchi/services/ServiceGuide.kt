package com.kekestudio.kimchi.services

/** 서비스 하나의 안내(어디로 가서 무엇을 할 수 있는지). 김치 지시문에 들어간다 */
interface ServiceGuide {
    val title: String
    val guide: String
}

/** 모든 서비스 안내. 새 서비스는 파일을 만들고 여기에 한 줄 더한다 */
object ServiceRegistry {
    val all: List<ServiceGuide> = listOf(
        NaverService,
        CoupangService,
        OtherMallsService,
        AliExpressService,
        TemuService,
        ReportService,
        HomeworkService,
        PriceCompareService,
        ParcelService,
        PharmacyService,
        GasStationService,
        TransitService,
        MapService,
        ElevenStService,
        KurlyService,
        TablingService,
        DaangnService,
        TelecomService,
        Gov24Service,
        HometaxService,
        EfineService,
        TrainService,
        ExpressBusService,
        WasteService,
        FoodService,
        YouTubeService,
        YouTubeStudioService,
        GoogleService,
        PhoneService,
        NaverBlogService,
        NaverCafeService,
        InstagramService,
        ThreadsService,
        NotionService,
        AiTelService,
        CommonRulesService,
    )
    fun text() = all.joinToString("\n") { it.guide }

    /**
     * 언제 넣을지(2026-11-14): 안내 36개 5만 자를 매번 통째로 넣지 않고, 부탁 글의 낱말이나 지금 브라우저 주소에 맞는 것만 넣는다.
     * 여기에 없는 안내(공통 규칙)는 늘 넣는다. 네이버·폰 안내도 낱말이 맞을 때만(2026-11-14 지시문 단순화). 새 서비스는 낱말 한 줄을 더한다(없으면 늘 들어간다).
     */
    private val WHEN: Map<ServiceGuide, Regex> = mapOf(
        NaverService to "네이버|스마트스토어|스스(?:에서|\\s|$)|뉴스|검색|찾아|예약|쇼핑|플레이스|블로그|카페|지식인|웹툰|페이",
        PhoneService to "사진|캡처|스크린샷|파일|알람|타이머|손전등|플래시|배터리|설정|앱 ?열|카메라|찍어|클립보드|복사|갤러리|다운|녹음|연락처|폰|저장 ?공간",
        CoupangService to "쿠팡|로켓|coupang|사 ?줘|사고|구매|주문|장바구니|최저가|쇼핑|배송|반품",
        OtherMallsService to "쇼핑|사 ?줘|사고|구매|최저가|옷|신발|무신사|지그재그|에이블리|29cm|올리브영|다이소|오늘의집|이마트|SSG|쓱|G마켓|지마켓|옥션|롯데|상품|물건|할인|쿠폰",
        AliExpressService to "알리|aliexpress|직구|해외",
        TemuService to "테무|temu|직구|해외",
        ElevenStService to "11번가|십일번가|쇼핑|최저가",
        KurlyService to "컬리|장보기|장 ?봐|새벽배송",
        DaangnService to "당근|중고|시세",
        PriceCompareService to "가격 ?비교|다나와|에누리|최저가|얼마|가격",
        ParcelService to "택배|배송|운송장|송장|도착",
        ReportService to "보고서|조사|정리해|비교|리서치|분석",
        HomeworkService to "레포트|리포트|과제|숙제|에세이|독후감|발표|논문",
        PharmacyService to "약국|병원|의원|응급|아파|약|진료",
        GasStationService to "주유|기름|휘발유|경유|오피넷",
        TransitService to "버스|지하철|대중교통|길찾기|막차|첫차|환승|가는 ?법|어떻게 ?가|택시|자동차",
        MapService to "지도|길|가는 ?법|어디|근처|위치|주소|거리",
        FoodService to "식당|맛집|예약|배달|캐치테이블|배민|요기요|밥|점심|저녁|카페|술집",
        TablingService to "테이블링|줄서기|웨이팅|대기",
        TelecomService to "통신비|요금|데이터|SKT|KT(?![A-Za-z])|유플러스|알뜰폰",
        Gov24Service to "정부24|민원|등본|초본|보조금|지원금|혜택|증명서",
        HometaxService to "홈택스|세금|환급|연말정산|부가세|종소세",
        EfineService to "과태료|범칙금|자동차 ?검사|딱지|이파인",
        TrainService to "기차|KTX|SRT|코레일|열차|ITX|무궁화",
        ExpressBusService to "고속버스|시외버스|버스 ?표|터미널",
        WasteService to "쓰레기|재활용|분리수거|배출|폐기물",
        YouTubeService to "유튜브|youtube|영상|쇼츠|채널",
        YouTubeStudioService to "유튜브|스튜디오|내 ?영상|내 ?채널|업로드|조회수",
        GoogleService to "구글|google|지메일|gmail",
        NaverBlogService to "블로그|포스팅|글 ?써|글쓰기",
        NaverCafeService to "카페|게시글",
        InstagramService to "인스타|instagram|릴스|DM|피드",
        ThreadsService to "스레드|쓰레드|threads",
        NotionService to "노션|notion",
        AiTelService to "전화|통화|070|대신 ?걸",
    ).mapValues { Regex(it.value, RegexOption.IGNORE_CASE) }

    private val URL = Regex("https?://([A-Za-z0-9.-]+)")
    private fun host(u: String) = (URL.find(u)?.groupValues?.get(1) ?: "").lowercase().removePrefix("www.").removePrefix("m.")
    /** 안내 글에 적힌 주소의 사이트들(안내마다) */
    private val hosts: Map<ServiceGuide, Set<String>> by lazy {
        WHEN.keys.associateWith { g -> URL.findAll(g.guide).map { host(it.value) }.filter { it.contains('.') }.toSet() }
    }

    /** 지금 브라우저 주소가 이 안내의 사이트인 것 */
    fun forUrl(url: String): List<ServiceGuide> {
        val h = host(url); if (h.isEmpty()) return emptyList()
        return WHEN.keys.filter { g -> hosts[g].orEmpty().any { h == it || h.endsWith(".$it") } }
    }

    /** 부탁 글(최근 사용자 말·스킬 절차)과 지금 주소에 맞는 안내 + 늘 넣는 안내 */
    fun pick(ask: String, url: String): Set<ServiceGuide> {
        val byUrl = forUrl(url)
        return all.filter { g -> val re = WHEN[g]; re == null || re.containsMatchIn(ask) || g in byUrl }.toSet()
    }

    /** 고른 안내만(null 이면 전부). 뺀 안내는 이름만 한 줄로 알려 준다 */
    fun text(pick: Set<ServiceGuide>?): String {
        if (pick == null) return text()
        val rest = all.filter { it !in pick }.map { it.title }.distinct()
        return all.filter { it in pick }.joinToString("\n") { it.guide } + if (rest.isEmpty()) "" else
            "\n[안내를 줄여 둔 서비스: ${rest.joinToString(", ")}] 이 서비스의 주소·방법이 필요하면 추측하지 말고 more_tools 를 부른다(다음부터 전체 안내가 들어온다). 그 사이트를 열면 안내가 결과에 붙어 온다."
    }
}
