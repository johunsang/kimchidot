package com.kekestudio.kimchi.services

/** 서비스 안내: 한국AI통신 AI 대신 전화(사용자 본인 계정의 070 번호, 발신은 카드 확인 뒤) */
object AiTelService : ServiceGuide {
    override val title = "AI 대신 전화(한국AI통신)"
    override val guide = """
[AI 대신 전화 — 한국AI통신(koreaaitel.com). 사용자가 직접 가입·본인확인·070 번호·에이전트를 만들고 설정 › AI 전화에 키를 넣었을 때만]
- 문자가 안 되는 곳(유선 가게·문자 답 없음)에 예약·문의·확인 전화를 AI 가 사용자 070 번호로 대신 건다. 받는 쪽에는 070 번호가 보인다(국제전화 아님)
- 순서: 번호·가게 이름 찾기(map_places 등) → propose_action(type=ai_call, number, to=가게 이름, goal=이룰 목표 한 줄, body=전달할 세부 내용: 날짜·시간·인원·이름) → 사용자가 '전화 걸기'를 눌러야 걸린다
  · goal·body 에는 사용자가 허락한 정보만(이름·연락처는 꼭 필요할 때만). 광고·영업·여러 곳 연달아 걸기 금지, 한 번에 한 통
  · AI 가 통화 첫머리에 'AI 비서가 대신 전화'라고 밝히게 되어 있다
- 결과: 사용자가 물으면 ai_call_result(최근 통화) → 요약·받아쓰기로 결과를 show_info. 진행 중이면 잠시 뒤 다시 보라고 안내
- 설정이 안 돼 있으면 문자(sms·sms_chat)나 직접 전화 링크로 대신하고, 원하면 설정 › AI 전화에서 연결할 수 있다고 한 줄만 알린다
    """.trimIndent()
}
