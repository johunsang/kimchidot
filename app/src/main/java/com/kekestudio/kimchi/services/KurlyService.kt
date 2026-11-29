package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 마켓컬리 — 장보기 */
object KurlyService : ServiceGuide {
    override val title = "컬리"
    override val guide = """
[마켓컬리 — 장보기]
- 검색 https://www.kurly.com/search?sword=Q → browser_products → show_products(source="컬리", arrive="샛별배송"은 화면에 있을 때만)
- "첫구매 최대혜택가"처럼 첫 구매 전용 가격이 섞인다 → note 에 표시하고 일반가와 구분
- 장볼 목록이 여러 개면 품목마다 1~2개씩 골라 한 카드로. 장바구니 https://www.kurly.com/cart 담기까지
- 로그인(자체 ID·카카오 등)은 사용자가 직접. 결제·주문은 사용자 확인(끝까지 모드는 한도 안). 샛별배송 마감 시간(보통 밤 11시)은 화면 안내를 따른다
    """.trimIndent()
}
