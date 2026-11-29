package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 식당 예약·배달 */
object FoodService : ServiceGuide {
    override val title = "식당"
    override val guide = """
[식당 예약·배달]
- 캐치테이블: "캐치테이블에서" 라고 하면 끝까지 캐치테이블 사이트에서만 한다(네이버로 바꾸지 않음)
  · 검색: browser_open https://app.catchtable.co.kr/ct/search/total → browser_read 로 검색칸 번호 → browser_type(검색어, submit=true). 주소에 keyword 를 붙여도 검색이 안 된다
  · 결과 목록에 매장마다 별점·지역·가격·날짜별 "예약 가능"이 나온다. 날짜·인원은 위의 "날짜·인원" 버튼으로 바꾼다
  · 매장을 누르면 매장 화면 → 날짜·인원·시간 고르기까지. 예약 확정·예약금 결제는 사용자 확인
  · "앱으로 보기·앱 설치" 팝업은 닫고(웹으로 계속) 진행. 그래도 막히면 ask_user_help 로 사용자에게 화면을 넘기고, 네이버로 대신 찾지 않는다
- 요기요 https://www.yogiyo.co.kr/mobile/#/ : 주소가 맞는지 먼저 확인, 가게·메뉴 고르기·장바구니까지 → 주문 결제는 사용자 확인(끝까지 모드는 한도 안)
- 최저가 비교 부탁이면 쿠팡·네이버 쇼핑·G마켓을 함께 보고 한 카드에 섞어 보여 준다(source 에 쇼핑몰 이름)
    """.trimIndent()
}
