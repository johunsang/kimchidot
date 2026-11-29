package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 알리익스프레스 — 해외 직구 검색·주문·배송 */
object AliExpressService : ServiceGuide {
    override val title = "알리익스프레스"
    override val guide = """
[알리익스프레스(알리) — 해외 직구·초이스·K-베뉴]
- 검색 https://ko.aliexpress.com/w/wholesale-Q.html (Q 는 띄어쓰기를 - 로) → browser_products → show_products(source="알리")
- 가격은 ₩ 로 보인다. 배송비·"초이스(무료배송·빠른배송)"·"K-베뉴(국내 발송)" 배지를 note 에 적는다. 쿠폰가와 정가가 섞이면 낮은 값이 쿠폰가
- 상품 화면 https://ko.aliexpress.com/item/번호.html · 옵션(색상·사이즈)을 꼭 확인하고 고른 옵션을 사용자에게 말해 준다
- 주문내역·배송 https://ko.aliexpress.com/p/order/index.html (로그인 필요: 사용자가 앱 안 브라우저에서 직접) → delivery_orders → show_deliveries(source="알리")
- 해외 배송은 보통 5~15일, 통관에 개인통관고유부호가 필요하다(김치가 입력하지 않고 사용자가 직접)
- 같은 물건을 쿠팡·네이버와 비교해 달라면 둘 다 검색해서 배송일까지 같이 비교(싸도 오래 걸리면 그렇게 말한다)
- 장바구니 담기까지. 결제는 사용자(끝까지 모드는 한도 안)
    """.trimIndent()
}
