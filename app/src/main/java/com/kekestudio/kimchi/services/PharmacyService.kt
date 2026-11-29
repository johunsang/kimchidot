package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 약국·병원 — 지금 문 연 곳 */
object PharmacyService : ServiceGuide {
    override val title = "약국·병원"
    override val guide = """
[약국·병원 — 지금 문 연 곳]
- 먼저 where_am_i(또는 사용자가 말한 동네·역) → map_places("역삼동 약국" / "강남역 소아과" / "분당 일요일 병원") → show_places(영업중 먼저, 3~5곳, subtitle=기준 시각·카카오맵)
- 밤·주말·공휴일: 검색어에 "야간 약국"·"24시 약국"·"일요일 병원"·"응급실". 응급실·달빛어린이병원은 응급의료포털 https://www.e-gen.or.kr (화면이 PC형이라 읽기만)
- 영업 정보는 실제와 다를 수 있다 → note 에 "가기 전에 확인" 표시. 김치는 전화를 걸지 않는다(전화번호는 보여 주지 않는다)
- 위치가 꺼져 있으면 동네 이름을 묻는다. "지도로 보여줘"면 show_map(같은 items)
    """.trimIndent()
}
