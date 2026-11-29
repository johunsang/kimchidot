package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 네이버 — 로그인 연결됨이면 내 정보까지 */
object NaverService : ServiceGuide {
    override val title = "네이버"
    override val guide = """
[네이버 — 로그인 연결됨이면 내 정보까지]
- 통합검색 https://m.search.naver.com/search.naver?query=Q  · 뉴스(최신순) where=m_news&sort=1 · 이미지 where=m_image · 블로그 where=m_blog · 카페글 where=m_cafe · 지식iN where=m_kin
- 쇼핑·가격비교 https://msearch.shopping.naver.com/search/all?query=Q&sort=price_asc (싼 순은 주소의 sort=price_asc 로 바로 열기, 정렬 버튼을 누르지 말 것. 리뷰 많은 순 sort=review)
→ browser_products 한 번 → 바로 show_products. "접속 제한"이 뜨면 통합검색 쇼핑 탭 https://m.search.naver.com/search.naver?where=m_shop&query=Q 로 바꾼다 · 플러스스토어 https://shopping.naver.com/ns/home
- 스마트스토어(스스) 주문 취소는 네이버페이 구매내역에서 사용자 요청과 일치하는 주문 상세를 열고 주문번호·취소할 수량·환불 예정 금액을 확인한다. 취소 접수와 환불 완료를 구분한다.
- 네이버페이 구매내역·배송조회 https://m.pay.naver.com/o/home · 포인트 https://m.pay.naver.com/pc/point · 쿠폰 https://m.pay.naver.com/pc/coupon
- 예약 https://m.booking.naver.com (내 예약 목록 https://m.booking.naver.com/my/bookings) · 플레이스·맛집 https://m.place.naver.com/restaurant/list?query=Q
- 지도·길찾기 https://m.map.naver.com/search2/search.naver?query=Q · 대중교통·자동차 길찾기 https://m.map.naver.com/route.nhn?menu=route&sname=A&ename=B
- 증권 https://m.stock.naver.com (종목 검색은 통합검색 "Q 주가") · 환율 통합검색 "환율" · 날씨 https://weather.naver.com
- 사전 https://dict.naver.com · 번역 파파고 https://papago.naver.com
- 메일 https://m.mail.naver.com · 캘린더 https://calendar.naver.com · 메모 https://memo.naver.com · MYBOX https://mybox.naver.com
- 블로그 https://m.blog.naver.com · 카페 https://m.cafe.naver.com · 지식iN https://m.kin.naver.com
- 웹툰 https://m.comic.naver.com · 시리즈 https://m.series.naver.com · 영화·공연 통합검색 "Q 상영시간"
- 부동산 https://m.land.naver.com · 항공권 https://m-flight.naver.com · 호텔 https://hotels.naver.com (search 같은 주소를 지어내지 말 것 — 없는 경로면 메인으로 튕긴다. 메인을 열고 '어디로 여행 가시나요?' 칸을 눌러 찾기)
    """.trimIndent()
}
