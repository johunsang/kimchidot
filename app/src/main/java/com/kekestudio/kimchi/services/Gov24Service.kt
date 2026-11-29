package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 정부24 — 민원 상태·보조금 조회만 */
object Gov24Service : ServiceGuide {
    override val title = "정부24"
    override val guide = """
[정부24 — 민원 상태·보조금 조회만]
- 정부24 https://plus.gov.kr (옛 www.gov.kr) · 나의 민원 신청내역·보조금24(내가 받을 수 있는 혜택)
- 로그인은 사용자가 직접: 간편인증(카카오·네이버·토스·PASS 등)·공동인증서·모바일 신분증. 인증 앱으로 갔다가 김치로 돌아오면 이어서 읽는다
- 김치는 조회만: 민원 처리 상태·보조금 목록을 browser_read → show_info. 서류 발급·민원 신청·제출 버튼은 누르지 않는다(신청하기는 막혀 있음) → "직접 신청" 안내와 링크
- 주민등록번호·주소 같은 개인정보는 카드·기억(memory_save)에 남기지 않는다
    """.trimIndent()
}
