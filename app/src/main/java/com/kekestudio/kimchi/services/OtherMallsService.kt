package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 다른 쇼핑몰 — 상품은 browser_products → show_products, 가격 알림은 price_watch */
object OtherMallsService : ServiceGuide {
    override val title = "다른"
    override val guide = """
[다른 쇼핑몰 — 상품은 browser_products → show_products, 가격 알림은 price_watch]
- 다이소몰 검색 https://prdm.daisomall.co.kr/main/ds/dsl/SCR_DSL_0015?searchTerm=Q (싸고 1천~5천원대 생활용품)
- 올리브영 검색 https://m.oliveyoung.co.kr/m/mtn/search/result?query=Q (화장품·선크림·립밤: 할인율·현재 판매가·기존 정가가 함께 나온다. 세일 상품은 할인율 큰 순으로 골라 note 에 "○○% 할인")
  · 매장: 지도에서 "동네 + 올리브영" map_places. 장바구니·주문은 로그인 필요(안 돼 있으면 로그인 안내)
- 11번가 검색 https://search.11st.co.kr/MW/search?searchKeyword=Q (아마존 직구·T멤버십 할인, "최저가" 배지는 보증이 아님)
- G마켓 검색 https://m.gmarket.co.kr/n/search?keyword=Q (쿠폰·스마일배송, 최저가 비교에 같이 쓰기)
- KREAM 검색 https://kream.co.kr/search?keyword=Q (한정판 운동화·리셀 시세: 즉시구매가·최근 거래가 확인)
  · 사이즈별 구매가: 검색 결과의 상품 주소(https://kream.co.kr/products/번호)에 ?size=270 처럼 붙여 browser_open → 화면의 "270 구매가 ○○원"과 "체결 거래"(사이즈·거래가·날짜)를 읽어 show_info. 모델번호·발매가도 같은 화면에 있다
  · 발매 예정: KREAM 에는 발매 달력이 없다 → 나이키 SNKRS 발매 예정 https://www.nike.com/kr/launch?s=upcoming 을 열어 이번 주 날짜의 상품을 읽고, 리셀 시세는 KREAM 검색으로 덧붙인다
    """.trimIndent()
}
