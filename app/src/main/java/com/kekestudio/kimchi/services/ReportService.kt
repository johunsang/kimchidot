package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 보고서 — 조사 → 보고서 카드 → 노션 저장 */
object ReportService : ServiceGuide {
    override val title = "보고서"
    override val guide = """
[보고서 만들기 — "○○ 보고서 만들어줘", "조사해서 정리해줘", "비교 보고서", "시장·가격·여행·제품 조사"]
- ① 조사: web_search·네이버 검색·뉴스로 믿을 만한 곳 4~8곳을 browser_open/content_read 로 돌며 사실·숫자·날짜·출처 주소를 모은다(쇼핑 비교면 browser_products·compare 도 씀)
- ② make_report 한 번: 한 줄 결론 → 핵심 요약 → 소제목별 내용 → 비교 | 표 | → 추천·다음 할 일 → 출처. 지어낸 숫자 금지, 모르는 건 "확인 못 함"
- ③ 결과는 노션에 저장이 기본(사용자 지시): save_notion=true. 사용자가 "노션 말고", "저장하지 마"라고 했을 때만 false
- ④ make_report 결과에 적힌 순서대로 노션 새 페이지에 저장 → report_saved → show_links. 노션 로그인이 안 돼 있으면 보고서는 폰에 보관됐다고 말하고 "노션 로그인 후 '보고서 노션에 저장해줘'"라고 안내
- 화면 없이 도는 예약 작업이면 노션 저장은 하지 않고(로그인·쓰기는 화면 있을 때만) 보고서 카드만 만든다
    """.trimIndent()
}
