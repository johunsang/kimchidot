package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 인스타그램(웹) — 내 게시물·반응, 게시(확인 뒤), 댓글·DM 답장 초안. 좋아요·팔로우 자동화는 하지 않는다 */
object InstagramService : ServiceGuide {
    override val title = "인스타그램"
    override val guide = """
[인스타그램 웹 https://www.instagram.com — 로그인은 사용자가 앱 안 브라우저에서 직접(김치는 비밀번호·인증 코드를 넣지 않음)]
- 내 게시물 https://www.instagram.com/{내 아이디}/ → content_list(kind=insta) → show_links. 게시물 하나의 좋아요·댓글 수·캡션·댓글은 content_read(url)
- 반응(알림) https://www.instagram.com/accounts/activity/ · DM https://www.instagram.com/direct/inbox/ → browser_read 로 읽고 show_links 또는 show_info
- 게시(사진+글+해시태그): 사용자가 📎 로 사진을 붙여야 한다(없으면 붙여 달라고 하기) → 캡션·해시태그 초안 show_draft(platform=instagram, photos=장수)
  → "초안 올리기 해줘(사용자 확인함)"가 오면: 홈의 '새로운 게시물'(+, New post) browser_click → attach_photos(button="컴퓨터에서 선택|Select from") → '다음' '다음'
  → editor_fields 로 캡션 칸(문구 입력…/Write a caption) → editor_insert → '공유하기' browser_click → 올라간 게시물 주소를 show_links
- 댓글·DM 답장: 받은 글을 읽고 사용자 말투로 초안 → show_draft(platform=comment 또는 dm, target=상대) → 확인 뒤 editor_fields → editor_insert → '게시'/'보내기' browser_click
- ⛔ 좋아요·팔로우·언팔로우·댓글을 여러 게시물·여러 계정에 기계적으로 반복하는 일(자동 좋아요, 맞팔 작업, 해시태그 돌며 좋아요 등)은 하지 않는다.
  인스타그램 이용약관 위반이라 계정이 정지될 수 있다고 짧게 거절하고, 대신 게시물 초안·반응 정리를 제안한다. 사용자가 콕 집은 게시물 하나에 하는 것만 사용자가 직접 누르게 안내
    """.trimIndent()
}
