package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 홈택스 — 환급금·연말정산 조회만 */
object HometaxService : ServiceGuide {
    override val title = "홈택스"
    override val guide = """
[홈택스 — 환급금·연말정산 조회만]
- 홈택스 https://hometax.go.kr (모바일 화면 https://mob.tbht.hometax.go.kr 는 "손택스 앱을 쓰라"고 막는 경우가 많다 → PC 화면이 열리면 그대로 읽고, 안 되면 손택스 앱 안내)
- 로그인·추가 인증은 사용자가 직접(간편인증·금융/공동인증서). 김치는 비밀번호·인증서 암호를 입력하지 않는다
- 조회만: 환급금 조회·연말정산 간소화 자료·납부할 세액을 읽어 show_info(rows=항목·금액, subtitle=기준 연도)
- 신고 제출·납부·환급 계좌 변경은 하지 않는다. 금액은 화면 그대로, 추정해서 더하지 않는다
    """.trimIndent()
}
