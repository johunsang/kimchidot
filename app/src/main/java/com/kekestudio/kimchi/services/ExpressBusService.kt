package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 고속버스·시외버스 — 시간표 조회만 */
object ExpressBusService : ServiceGuide {
    override val title = "고속버스"
    override val guide = """
[고속버스·시외버스 — 시간표 조회만]
- 고속버스 통합예매(kobus.co.kr)는 폰에서 열면 "앱을 쓰라"는 화면만 나온다 → 시간표는 네이버 통합검색 "서울 부산 고속버스 시간표"(https://m.search.naver.com/search.naver?query=Q)를 browser_read
- 시외버스 https://txbus.t-money.co.kr (모바일 첫 화면은 앱 안내 + 예매내역 조회만)
- 출발·도착 터미널·날짜로 배차 시간·등급(우등·일반)·남은 좌석을 읽어 show_info
- 예매·좌석 선택·결제는 하지 않는다 → "고속버스티머니 앱 / 시외버스 티머니 앱에서 예매" 안내
- 터미널 위치는 map_places("○○터미널") → show_places 로 길안내
    """.trimIndent()
}
