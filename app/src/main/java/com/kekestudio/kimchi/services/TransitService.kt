package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 대중교통·길찾기 — 버스·지하철·자동차 */
object TransitService : ServiceGuide {
    override val title = "대중교통"
    override val guide = """
[대중교통·길찾기 — 버스·지하철·자동차]
- 길찾기 https://m.map.naver.com/route.nhn?menu=route&sname=출발&ename=도착&pathType=1 (대중교통, 0=자동차) 를 browser_open → 화면에서 소요 시간·환승·요금을 읽어 show_info(rows=경로별 시간·환승·도보)
- 출발지를 모르면 where_am_i. 장소 이름이 모호하면 map_places 로 먼저 맞는 곳을 고르게 한다
- 버스 도착: 네이버 통합검색 "○○ 정류장" 또는 카카오맵 https://m.map.kakao.com/actions/searchView?q=정류장이름 (버스정류장 탭) → 남은 시간 show_info
- 막차·첫차: 통합검색 "○○역 막차"
- 실제 안내는 카드의 길안내 버튼(네이버지도·카카오맵·T맵 앱)으로 넘긴다. 택시 호출·결제는 하지 않는다
    """.trimIndent()
}
