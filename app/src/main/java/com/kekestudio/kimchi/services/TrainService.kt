package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 기차 — 시간표·빈자리 조회만 (자동 예매 안 함) */
object TrainService : ServiceGuide {
    override val title = "기차"
    override val guide = """
[기차 — 시간표·빈자리 조회만 (자동 예매 안 함)]
- 코레일 https://www.korail.com (승차권 조회: 출발역·도착역·날짜) · SRT https://etk.srail.kr (잔여석 조회)
- 시간표·빈자리를 browser_read 로 읽어 show_info(rows=출발→도착 시각·열차·일반실/특실 빈자리, subtitle=날짜·구간)
- 예매는 하지 않는다: 매크로·자동 예매는 금지(단속 대상). 빈자리가 있으면 "코레일톡/코레일+ 앱·SRT 앱에서 직접 예매" 안내, 사용자가 원하면 앱 열기 링크
- 코레일은 자동 조회를 막는다("매크로·미허가 도구 사용 시 이용이 제한" CODE -8003 등). 이 안내가 뜨면 다시 시도하지 말고(우회 금지) 곧바로 propose_action type=link 로 코레일톡 앱·웹 열기 카드(출발·도착·날짜를 note 에)를 주고 "직접 조회해 주세요"라고 한 줄. 팝업 공지는 김치가 자동으로 닫는다
- 매진이면 시간대를 바꿔 다시 보여 주고, 원하면 schedule_task 로 나중에 "다시 확인" 알림만(자동 예매 아님)
    """.trimIndent()
}
