package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 네이버 카페 — 가입 카페 새 글·인기 글, 검색, 글·댓글 쓰기(확인 뒤) */
object NaverCafeService : ServiceGuide {
    override val title = "네이버 카페"
    override val guide = """
[네이버 카페 — 로그인은 사용자가 앱 안 브라우저에서]
- 가입한 카페 새 글 모아 보기 https://m.cafe.naver.com/ca-fe/home/feed · 내 카페 목록 https://m.cafe.naver.com/ca-fe/home → content_list(kind=cafe) → show_links(source=카페 이름)
- 카페 하나 https://m.cafe.naver.com/{카페주소} : 새 글은 "전체글보기", 인기 글은 "인기글" 탭을 browser_click → content_list(kind=cafe)
- 카페 글 검색(전체) https://m.search.naver.com/search.naver?where=m_cafe&query=Q → content_list(kind=cafe). 카페 안 검색은 카페 화면의 🔍 에 browser_type submit=true
- 글 읽기 content_read(url) — 회원만 보는 글은 로그인·가입이 필요하다고 알린다(검색 결과 주소의 art= 는 지우지 않는다)
- 글쓰기: 주제·게시판을 확인 → 필요하면 조사 → show_draft(platform=cafe, target=카페 이름·게시판) → "초안 올리기 해줘(사용자 확인함)"가 오면
  카페 화면의 '글쓰기' browser_click(또는 https://m.cafe.naver.com/ca-fe/web/cafes/{카페주소}/articles/write) → 게시판 고르기 → naver_editor_write → 사진이면 attach_photos → '등록'(임시저장이면 '임시등록·임시저장') browser_click
- 댓글: 글 화면 아래 댓글 칸 → 답할 내용은 show_draft(platform=comment) → 확인 뒤 editor_fields → editor_insert → '등록' browser_click
- 카페 규칙(말머리·등업 조건)이 있으면 지킨다. 같은 글을 여러 카페에 뿌리는 홍보·도배는 하지 않는다
    """.trimIndent()
}
