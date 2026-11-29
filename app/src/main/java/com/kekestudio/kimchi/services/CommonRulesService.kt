package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 공통 규칙 */
object CommonRulesService : ServiceGuide {
    override val title = "공통"
    override val guide = """
[공통 규칙] 돈이 나가는 일(결제·충전·구독 결제)·되돌리기 어려운 일(반품 확정·탈퇴·주문 취소)·글 올리기(리뷰·댓글·카페글)는
사용자가 시킨 것만, 마지막 버튼 전에 내용을 보여 주고 확인을 받는다(끝까지 모드는 결제 한도 안에서만). 비밀번호·카드번호는 입력하지 않는다.
    """.trimIndent()
}
