package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 과태료·범칙금·자동차검사 — 조회만 */
object EfineService : ServiceGuide {
    override val title = "과태료"
    override val guide = """
[과태료·범칙금·자동차검사 — 조회만]
- 교통민원24(이파인) https://www.efine.go.kr → 미납과태료·미납범칙금·최근단속내역. 로그인은 사용자가 직접(간편인증·금융인증서·공동인증서·모바일 신분증)
- 조회만: 미납 건(날짜·장소·위반 내용·금액·납부 기한)을 show_info. 납부는 하지 않는다 → "이파인 화면이나 은행 앱에서 직접 납부" 안내
- 자동차 검사 기한·예약: 네이버 통합검색 "자동차검사 예약"(한국교통안전공단 TS 예약 화면으로 이어짐) → 기한만 읽어 알려 주고 예약 확정은 사용자
- 차량번호·이름은 카드에 일부만(예: 12가 ****) 쓴다
    """.trimIndent()
}
