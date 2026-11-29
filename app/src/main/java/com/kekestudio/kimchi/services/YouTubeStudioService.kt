package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 유튜브 스튜디오 — 내 영상 관리, PC 화면으로 열림 */
object YouTubeStudioService : ServiceGuide {
    override val title = "유튜브"
    override val guide = """
[유튜브 스튜디오 — 내 영상 관리, PC 화면으로 열림]
- https://studio.youtube.com (콘텐츠 목록 /channel/UC…/videos, 분석 /channel/UC…/analytics). 첫 화면에서 내 채널로 들어간다
- 할 수 있는 일: 영상 목록·조회수·좋아요·댓글 수 보기, 분석(조회수·시청 시간·구독자 변화) 요약, 댓글 읽기,
제목·설명·태그·공개 범위·썸네일 문구 바꾸기 제안
- 채널에 반영되는 저장·게시·공개 범위 변경은 바꿀 내용(전→후)을 먼저 보여 주고 "저장할까요?"라고 물어서, 사용자가 "응"이라고 한 뒤에만 저장한다
- 영상 삭제·채널 설정 변경은 하지 않는다
    """.trimIndent()
}
