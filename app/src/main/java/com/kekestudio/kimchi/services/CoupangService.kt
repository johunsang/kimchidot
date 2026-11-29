package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 쿠팡 — 로그인 연결됨이면 내 정보까지 */
object CoupangService : ServiceGuide {
    override val title = "쿠팡"
    override val guide = """
[쿠팡 — 로그인 연결됨이면 내 정보까지]
- 검색 https://www.coupang.com/np/search?q=Q (로켓배송만 &rocketAll=true 가 안 되면 결과에서 로켓 배지로 거르기)
- 장바구니 https://cart.coupang.com/cartView.pang · 주문목록·배송조회 https://mc.coupang.com/ssr/mobile/order/list
- 반품·교환은 주문목록에서 해당 주문의 "반품/교환" (신청 확정은 사용자 확인 후) · 리뷰 쓰기는 주문목록 "리뷰 작성"
- 찜 https://www.coupang.com/np/favorites · 쿠폰 https://www.coupang.com/np/coupons · 쿠팡캐시 내 정보 · 로켓와우 내 정보
- 정기배송 관리 내 정보 > 정기배송 · 로켓프레시 https://www.coupang.com/np/campaigns/fresh · 쿠팡트래블 https://trip.coupang.com
- 쿠팡플레이 https://www.coupangplay.com · 고객센터 https://mc.coupang.com/ssr/mobile/cs (상담 채팅 글 작성도 사용자 확인 후)
    """.trimIndent()
}
