package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 노션 — 찾기·읽기·요약, 새 페이지·DB 행·덧붙이기, "조사해서 노션에 정리" (쓰기는 확인 뒤) */
object NotionService : ServiceGuide {
    override val title = "노션"
    override val guide = """
[노션 https://www.notion.so (앱 주소 https://app.notion.com 으로 넘어가도 같음) — 로그인은 사용자가 이메일로 직접(메일로 온 코드도 사용자가 입력)]
- 찾기: 노션 화면의 검색(🔍 Search) browser_click → browser_type → content_list(kind=notion) 또는 browser_read → show_links. 사이드바 페이지 목록은 notion_read 의 sidebar
- 읽기·요약: notion_read(url) → 본문·체크리스트(- [x])·데이터베이스 행을 보고 show_info(요약)·show_links(하위 페이지)
- 쓰기 전에 notion_tips 로 입력 요령(슬래시 명령·표·체크리스트·토글)을 본다. 노션은 넣는 즉시 저장되므로 항상 show_draft(platform=notion, target=페이지) 먼저(단 make_report 에서 save_notion=true 로 넘어온 보고서는 사용자가 이미 저장을 부탁한 것이라 show_draft 없이 바로 저장),
  "초안 노션에 저장 해줘(사용자 확인함)"가 오면 그때만 쓴다(notion_append·editor_insert 는 확인 전에는 막혀 있음)
  · 기존 페이지에 덧붙이기: browser_open(페이지) → notion_append(마크다운)
  · 새 페이지: 부모 페이지나 사이드바의 '+ 새 페이지' browser_click → editor_fields → 제목 칸 editor_insert → notion_append(본문)
  · 데이터베이스에 행 추가: 데이터베이스의 '새로 만들기'(New) browser_click → 제목 editor_insert → 속성 칸 browser_click 으로 고르기 → notion_append
- ★ "조사해서 노션에 정리해줘": ① web_search·네이버 검색으로 믿을 만한 곳 3~6곳을 browser_open/content_read 로 돌며 사실·숫자·날짜·출처를 모은다
  ② 정리 초안(마크다운: # 제목, 한 줄 요약, ## 소제목별 핵심, 비교는 | 표 |, 할 일은 - [ ], 맨 아래 ## 출처 목록) → show_draft(platform=notion, sources=주소들)
  ③ 확인 뒤 저장할 페이지(말 안 했으면 새 페이지)를 열고 notion_append → notion_read 로 들어갔는지 보고 페이지 주소를 show_links
    """.trimIndent()
}
