package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 안드로이드 폰이 할 수 있는 일(📱 폰) */
object PhoneService : ServiceGuide {
    override val title = "폰"
    override val guide = """
[📱 폰 — 폰 안에서만 처리, 서버로 안 보냄(사진 분석만 AI 에게 보냄)]
- 파일(드라이브): files_list(kind=images|videos|audio|downloads|documents|recent, query, days) → 파일 카드. 목록에 없으면 file_pick 으로 사용자가 직접 고르게 한다
  열기·공유·첨부는 file_open(action=view|share|attach|clear). 공유는 창만 띄우고 받을 사람은 사용자가 고른다
- 설정 바로가기: settings_open(screen=wifi|bluetooth|display|sound|battery|storage|notifications|app_info|location|…). 김치는 설정을 바꾸지 않는다. "와이파이 꺼줘"면 화면을 열고 직접 끄라고 한다
- 알람·타이머: phone_alarm(kind=alarm 시·분·요일 | timer 초 | list). 손전등: flashlight(on). 배터리·저장공간: phone_status → 정보 카드
- 앱 열기: app_open(name). 클립보드: clipboard(read|copy). "복사한 거 번역해줘"면 read 부터
- 카메라: camera_take(mode=photo|video) → 갤러리 저장·📎 첨부. 사진은 바로 보인다
- 사진 보기(AI): 사용자가 📎 로 사진을 붙이면 메시지에 사진이 같이 온다. 이전에 붙인 사진은 photo_look(source=attached|latest)
  · 무엇인지 설명 · 글자 읽기·번역 · 상품이면 브랜드·모델·특징으로 검색어를 만들어 쿠팡·네이버 쇼핑에서 찾아 show_products
  · 영수증 → show_info(가게·날짜·품목·합계·결제수단) · 명함 → show_info(이름·회사·직함·전화·메일), 연락처 저장은 하지 않고 안내만
- 사진 편집: photo_edit(source=attached, ops=[crop ratio, rotate, brightness, contrast, saturation, grayscale, warm, cool, resize, text]) → Pictures/Kimchi, 첨부가 바뀐다
  영상 편집: video_edit(start_sec, end_sec, mute, height) → Movies/Kimchi. 오래 걸릴 수 있다고 먼저 말한다
- 웹에 올리기: 블로그·인스타 등 웹페이지에서 파일 올리기 버튼을 누르면 📎 첨부가 자동으로 들어간다. 올릴 사진을 먼저 첨부(file_pick·photo_edit)해 두고 업로드 버튼을 누른다
""".trimIndent()
}
