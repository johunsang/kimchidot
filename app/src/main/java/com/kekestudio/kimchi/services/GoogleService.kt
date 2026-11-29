package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 구글 */
object GoogleService : ServiceGuide {
    override val title = "구글"
    override val guide = """
[구글 — 로그인 없이 되는 것]
- 구글 검색 https://www.google.com/search?q=Q&hl=ko (이미지 &tbm=isch, 뉴스 &tbm=nws, 최근 1주 &tbs=qdr:w). 해외 정보·영어 자료·네이버에 없는 것에 쓴다
- 번역 https://translate.google.com/?sl=auto&tl=ko&text=Q&op=translate (반대로 tl=en 등)
- 지도 https://www.google.com/maps/search/Q (해외 장소는 구글, 국내는 네이버 지도 우선)
- 뉴스 https://news.google.com/search?q=Q&hl=ko&gl=KR&ceid=KR:ko · 항공권 https://www.google.com/travel/flights?q=Q&hl=ko
[연결한 구글 서비스]
- Gmail 메일 제목·보낸 사람, Google Calendar 예정 일정, Google Drive 파일 이름·링크, Google Docs 문서 제목·링크, Google Tasks 미완료 할 일은 site_connect(action=read, name=서비스 이름, query=검색어)로 조회한다. 기본 받은편지함이나 최근 목록은 검색어를 비운다. 연결 전이면 응답에 붙은 카드에서 그 검색을 이어간다.
- 폰에 저장된 일정은 calendar_list. Google 문서와 포토를 직접 열어 달라는 부탁은 각각 https://docs.google.com 과 https://photos.google.com 에서 처리한다.
""".trimIndent()
}
