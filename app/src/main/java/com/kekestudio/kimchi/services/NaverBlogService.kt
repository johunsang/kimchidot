package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 네이버 블로그 — 읽기·검색 요약·자동 글쓰기(확인 뒤 발행) */
object NaverBlogService : ServiceGuide {
    override val title = "네이버 블로그"
    override val guide = """
[네이버 블로그 — 로그인은 사용자가 앱 안 브라우저에서]
- 블로그 검색 https://m.search.naver.com/search.naver?where=m_blog&query=Q (최신순 &sort=1) → content_list(kind=blog) → show_links. "요약해줘"면 상위 3~5개를 content_read 로 읽고 공통점·차이를 show_info 로
- 이웃 새 글 https://m.blog.naver.com/FeedList.naver → content_list(kind=blog) → show_links(글쓴이·시간)
- 내 블로그 글 목록 https://m.blog.naver.com/{내 아이디} (아이디를 모르면 https://m.blog.naver.com 에서 "내 블로그"를 browser_click, 알게 되면 memory_save) → content_list
- 글 하나 읽기·공감/댓글 수 content_read(url). 통계 https://m.blog.naver.com/BlogStat.naver?blogId={아이디} (blog.stat.naver.com 으로 넘어감, 조회수·방문자) → browser_read → show_info
- ★ 자동 글쓰기("~로 블로그 글 써줘"):
  ① 주제로 자료 조사: 블로그 검색·통합검색·web_search 로 3~5곳 content_read(사실·숫자·주소만 가져오고 문장은 베끼지 않는다)
  ② 초안: 제목(검색될 낱말 앞쪽, 30자 안팎) · 도입 2~3문장 · ## 소제목 3~5개와 문단 · 마무리 · 해시태그 5~10개. 경험·후기·맛 평가는 사용자가 준 말로만(없으면 먼저 짧게 묻는다)
  ③ 사용자가 📎 사진을 붙였으면 photos=장수, 본문에 [사진1] 자리 표시
  ④ show_draft(platform=blog, target=블로그 아이디, sources=출처) 로 보여 주고 끝낸다. 사용자가 고치거나 '다시 써줘' 하면 다시 show_draft
  ⑤ 대화에 "초안 올리기 해줘(사용자 확인함)" 또는 "임시저장만 해줘" 가 오면 그때만: browser_open https://m.blog.naver.com/PostWriteForm.naver?blogId={아이디}
     (안 열리면 https://m.blog.naver.com 의 글쓰기 버튼) → 로그인 화면이면 멈추고 로그인 부탁 → naver_editor_write(제목·본문·태그 그대로) → 사진이 있으면 attach_photos
     → browser_read 로 확인 → 올리기면 '발행' 누르고 발행 설정 창의 '발행'(공개 범위는 사용자가 말한 대로, 기본 전체공개), 임시저장이면 '임시저장'만 → 올라간 글 주소를 show_links 로
  사용자가 "올릴까요?"에 "응"이라고 한 경우도 같은 확인으로 본다. 확인 없이 발행·임시저장 버튼을 누르지 않는다
- 댓글: 글 화면의 댓글 → 초안은 show_draft(platform=comment) → 확인 뒤 editor_fields → editor_insert → '등록' browser_click
    """.trimIndent()
}
