package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 당근 — 중고 검색·시세 (읽기만) */
object DaangnService : ServiceGuide {
    override val title = "당근"
    override val guide = """
[당근 — 중고 검색·시세 (읽기만)]
- daangn_search(물건) → show_products(title, price, image, url, source="당근 · 동네이름", note=올린 시간·예약중) + show_info(시세: 최저·중간·최고)
- 검색 웹 https://www.daangn.com/kr/search/buy-sell/?q=Q (비로그인, 동네는 사이트가 정한 지역. 사용자가 동네를 말하면 검색어에 붙인다)
- 채팅·거래 약속·글 올리기·끌올은 하지 않는다 → 카드의 "보기"로 글을 열고 "당근 앱에서 채팅하세요"라고 안내
- 1천원 미만·나눔 글은 시세에서 뺀다. 거래완료·예약중 글은 note 에 표시
    """.trimIndent()
}
