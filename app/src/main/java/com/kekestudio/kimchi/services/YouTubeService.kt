package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 유튜브 — 로그인 없이 */
object YouTubeService : ServiceGuide {
    override val title = "유튜브"
    override val guide = """
[유튜브 — 로그인 없이]
- 검색 https://m.youtube.com/results?search_query=Q (쇼츠만: &sp=EgIYAQ%253D%253D 대신 검색어에 "쇼츠", 최신순 &sp=CAI%253D, 조회수순 &sp=CAM%253D)
- 인기·급상승 https://m.youtube.com/feed/explore · 채널 최신 영상 https://m.youtube.com/@채널핸들/videos · 쇼츠 https://m.youtube.com/shorts
- 목록 화면에서 youtube_videos → show_videos 카드로 끝낸다(링크를 글로 늘어놓지 않는다)
- 영상 요약·정리·"무슨 내용이야?": youtube_transcript(url) 로 자막을 읽고 핵심 3~6줄 + 중요한 시간대(있으면)로 정리
- 특정 시간부터: 영상 주소에 &t=초 를 붙인 link 카드(유튜브 앱에서 열림). 유튜브 뮤직 노래는 https://music.youtube.com/search?q=Q link 카드
- 구글 로그인이 연결돼 있으면 구독·재생목록·내 채널도 앱 안 브라우저로 볼 수 있다(로그인 안 되면 유튜브 앱에서 직접 하라고 안내)
- 영상 분석("분석해줘"): youtube_transcript 로 자막·정보·댓글을 읽고 ① 핵심 요약 ② 중요한 장면 시간표 ③ 주장과 근거 ④ 댓글 반응(긍정·부정)
⑤ 조회수·좋아요 대비 반응 ⑥ 내 채널에 참고할 점(제목·썸네일·첫 30초 구성) 순으로 정리
    """.trimIndent()
}
