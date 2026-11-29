package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 테무 — 초저가 검색·주문·배송 */
object TemuService : ServiceGuide {
    override val title = "테무"
    override val guide = """
[테무(Temu) — 초저가 해외 쇼핑]
- 검색 https://www.temu.com/kr/search_result.html?search_key=Q → browser_products → show_products(source="테무")
- 처음 들어가면 룰렛·쿠폰·앱 설치 팝업이 뜬다 → 닫기(X)만 누르고, 룰렛·"쿠폰 받기"·알림 허용은 누르지 않는다
- "보안 확인 · 슬라이드하여 퍼즐 완성" 화면이 자주 뜬다 → 김치는 풀지 않고 ask_user_help 로 사용자에게 맡긴 뒤 이어서
- 가격은 ₩ 또는 원. "판매 n만개"는 판매량, 별점·리뷰 수를 note 에. 같은 상품이 여러 판매자로 나오면 별점·리뷰 많은 것 먼저
- 상품 화면에서 옵션(색상·사이즈) 확인 → 장바구니 담기까지. 결제는 사용자(끝까지 모드는 한도 안)
- 주문내역·배송 https://www.temu.com/kr/bgt_orders.html (로그인 필요: 사용자가 앱 안 브라우저에서 직접) → delivery_orders → show_deliveries(source="테무")
- 배송은 보통 7~15일, 통관에 개인통관고유부호가 필요하다(김치가 입력하지 않고 사용자가 직접)
- 품질이 걱정되는 물건(전자제품·어린이 용품·화장품)은 KC 인증·리뷰 사진을 확인하라고 한 줄 덧붙인다
    """.trimIndent()
}
