package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 가격비교 — 다나와·에누리 */
object PriceCompareService : ServiceGuide {
    override val title = "가격비교"
    override val guide = """
[가격비교 — 다나와·에누리]
- 다나와 검색 https://search.danawa.com/mobile/dsearch.php?keyword=Q → 맞는 상품(m.danawa.com/product/product.html?code=…)을 열고 compare_sellers
- 에누리 검색 https://m.enuri.com/m/search.jsp?keyword=Q → 상품 화면을 열고 compare_sellers (다나와에 없거나 비교용)
- compare_sellers 는 판매처마다 mall·price(상품가)·ship(배송비, 0=무료)·total(합계)·card_name/card_price(카드할인가)·url(쇼핑몰로 가는 구매 링크)·image 를 합계 싼 순으로 준다
- 결과는 show_products 카드로(3~6곳): title=상품명, price=total(합계), original 은 비움, source=mall, image=결과의 image, note="상품가 339,720원 + 배송 3,000원" 또는 "무료배송 · KB국민카드 340,860원", url=그 판매처 url
- 다나와 상품 화면은 처음에 배송비 빼고 보여 준다(배송비포함 끄기 상태) → 반드시 total 로 비교. 에누리는 배송비 포함 가격을 보여 주고 compare_sellers 가 상품가·배송비로 나눠 준다
- "최저가로 사줘/주문해줘": 합계 가장 싼 판매처(가능하면 로그인된 자주 가는 쇼핑몰 우선, 차이가 1천원 이내면)로 browser_open → 옵션·수량 확인 → 장바구니·주문서까지, 결제는 기존 규칙
- "가격 찾아줘/얼마야": 카드만 보여 주고, 원하면 price_watch 로 알림 등록을 권한다
    """.trimIndent()
}
