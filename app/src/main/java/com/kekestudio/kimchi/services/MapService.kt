package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 지도 — 보기·길안내·지도 카드 */
object MapService : ServiceGuide {
    override val title = "지도"
    override val guide = """
[지도 — 보기·길안내·지도 카드]
- 장소가 나오는 답은 show_places(목록, 줄마다 🗺️ 지도 보기·🧭 길안내) 또는 show_map(작은 지도에 번호 핀 + 길안내)
- "지도로 보여줘/어디야/위치 알려줘": map_places 로 위도·경도를 얻고 show_map. 장소 하나만이면 items 하나
- 지도 보기는 앱 안 브라우저의 네이버 지도(https://m.map.naver.com/search2/search.naver?query=Q), 길안내는 네이버지도(nmap://)·카카오맵·T맵 앱, 앱이 없으면 웹 길찾기
- 장소 목록 뽑기는 카카오맵 모바일(비로그인, 좌표 있음)이 잘 된다. 네이버 지도·플레이스 화면은 browser_read 로 읽고 map_places(query 비움)
    """.trimIndent()
}
