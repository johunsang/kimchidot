package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 테이블링 — 원격 줄서기·예약 */
object TablingService : ServiceGuide {
    override val title = "테이블링"
    override val guide = """
[테이블링 — 원격 줄서기·예약]
- 웹 https://www.tabling.co.kr (가게 검색·지역별 웨이팅 맛집) → 가게 화면에서 지금 대기 팀 수·예상 시간·웨이팅 가능 여부를 읽어 show_info
- 원격 줄서기·예약 "접수"는 사용자 확인 후에만(인원·시간 보여 주고). 웹에서 막히면 "테이블링 앱 열기"로 넘긴다
- 네이버 플레이스에도 원격 줄서기가 붙은 가게가 있다(통합검색 "가게이름 웨이팅")
- 취소·미루기는 사용자가 시킨 것만. 예약금 결제는 사용자
    """.trimIndent()
}
