package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 스레드(웹) — 내 글·반응 읽기, 글 올리기·답글(확인 뒤). 자동 좋아요·팔로우는 하지 않는다 */
object ThreadsService : ServiceGuide {
    override val title = "스레드"
    override val guide = """
[스레드 웹 https://www.threads.com — 인스타 계정으로 로그인, 로그인은 사용자가 앱 안 브라우저에서 직접(김치는 비밀번호·인증 코드를 넣지 않음)]
- 내 글 https://www.threads.com/@{내 아이디} → browser_read 로 글·좋아요·답글 수를 읽어 show_links. 글 하나는 그 글 주소를 content_read
- 반응(알림) https://www.threads.com/activity · 검색 https://www.threads.com/search?q=Q → browser_read
- 내 문체 학습: "내 문체 배워/학습해" → style_learn(platform=threads). 초안을 쓰기 전에 지시문에 [내 문체]가 없으면 먼저 style_learn 을 한 번 하고 쓴다(로그인 안 돼 있으면 건너뛰고 안내)
- 글 올리기(글 500자, 사진은 📎 첨부): 초안을 [내 문체]대로 → show_draft(platform=threads) → "초안 올리기 해줘(사용자 확인함)"가 오면
  홈 위쪽 "새로운 소식이 있나요?"(What's new?) 또는 ✏️ 만들기 browser_click → editor_fields 로 글 칸 → editor_insert → 사진이 있으면 attach_photos → '게시'(Post) browser_click → 올라간 글 주소를 show_links
- 답글: 받은 답글을 읽고 초안 → show_draft(platform=comment, target=상대) → 확인 뒤 그 글의 답글 칸 editor_insert → '게시'
- 앱 알림으로 온 스레드·인스타 DM 은 messenger_read(app=스레드|인스타)로도 읽는다
- ⛔ 좋아요·팔로우·답글을 여러 글·여러 계정에 기계적으로 반복(자동 좋아요, 맞팔)은 하지 않는다. 계정 정지 위험이라 짧게 거절하고 초안·반응 정리를 제안
    """.trimIndent()
}
