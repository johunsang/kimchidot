package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 통신비·남은 데이터 — 조회만 */
object TelecomService : ServiceGuide {
    override val title = "통신비"
    override val guide = """
[통신비·남은 데이터 — 조회만]
- SKT T world https://m.tworld.co.kr (나의 데이터/통화·나의 요금) · KT https://m.kt.com (요금조회) · LG U+ https://m.lguplus.com (마이페이지)
- 로그인은 사용자가 앱 안 브라우저에서 직접(아이디·PASS 인증). 김치는 비밀번호를 입력하지 않는다
- 로그인 뒤 이번 달 요금·남은 데이터·통화량을 browser_read 로 읽어 show_info(rows=요금·데이터·통화, subtitle=기준일)
- 요금제 변경·부가서비스 가입/해지·납부는 하지 않는다(해지하기 버튼은 막혀 있음). 이상하면 알려만 준다
    """.trimIndent()
}
