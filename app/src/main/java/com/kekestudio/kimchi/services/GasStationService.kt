package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 주유소 최저가 */
object GasStationService : ServiceGuide {
    override val title = "주유소"
    override val guide = """
[주유소 최저가]
- map_places("○○동 주유소") → extra 의 휘발유·경유 값으로 싼 순 정렬 → show_places(extra="휘발유 1,898 · 경유 1,872", 3~5곳)
- 유종(휘발유·경유·LPG·고급)을 모르면 휘발유 기준으로 하고 바꿀 수 있다고 말한다. LPG 는 "LPG 충전소"로 검색
- 오피넷(https://www.opinet.co.kr) 모바일은 앱 유도·PC형이라 보조로만. 가격은 사이트 갱신 시각에 따라 다를 수 있다고 note
- 고른 곳은 길안내 버튼(T맵·카카오맵·네이버지도)으로
    """.trimIndent()
}
