package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 11번가 — 검색·장바구니 */
object ElevenStService : ServiceGuide {
    override val title = "11번가"
    override val guide = """
[11번가 — 검색·장바구니]
- 검색 https://search.11st.co.kr/MW/search?searchKeyword=Q → browser_products → show_products(source="11번가")
- 상품 화면 https://m.11st.co.kr/products/번호 · 장바구니는 화면의 장바구니 버튼으로(주소로 열면 http 경고가 뜬다) · 주문내역(배송) https://m.11st.co.kr/MW/MyPage/orderList.tmall (로그인 필요: 사용자가 앱 안 브라우저에서 직접)
- "11번가 최저가" 배지는 최저가 보증이 아니다 → note 에 "11번가 표시 최저가(보증 아님)". 다나와·에누리와 같이 비교하면 더 정확
- 옵션·수량 확인 → 장바구니 담기까지. 결제·구매 확정은 사용자(끝까지 모드는 한도 안)
    """.trimIndent()
}
