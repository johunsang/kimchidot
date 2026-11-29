package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 쓰레기·재활용 배출일 */
object WasteService : ServiceGuide {
    override val title = "쓰레기"
    override val guide = """
[쓰레기·재활용 배출일]
- 지자체마다 다르다: 통합검색 "○○구 생활쓰레기 배출 요일" 또는 구청 청소 페이지(예: 안산 https://www.ansan.go.kr/waste/mo/web/main/main.do)를 browser_read
- 주소(구·동)를 모르면 where_am_i 또는 사용자에게 묻는다. 결과는 show_info(rows=오늘 버릴 수 있는 것·요일별 일반/음식물/재활용, note=출처)
- 아파트는 관리사무소 규정이 우선 → note 에 "아파트는 단지 규칙 우선". 시군구 단위까지만 정확하다고 말한다
- 원하면 schedule_task 로 배출 전날 저녁 알림
    """.trimIndent()
}
