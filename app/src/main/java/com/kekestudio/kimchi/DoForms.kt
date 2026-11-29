package com.kekestudio.kimchi

/**
 * 해줘 입력 창: 남에게 가는 일·예약·알림처럼 값이 틀리면 안 되는 항목은 AI 에게 넘기기 전에
 * 앱이 칸·선택지로 값을 직접 받는다(AI 가 시각·가게·인원·과를 지어낼 틈을 없앰).
 * 비워 둘 수 있는 '곳' 칸(병원·식당 등)은 비우면 후보만 보여 주고 사용자가 고를 때까지 문자·예약을 만들지 않는다.
 */
object DoForms {
    /** kind: text | choice | date | time | count | place */
    data class Slot(val key: String, val kind: String, val opts: List<String> = emptyList(), val optional: Boolean = false, val hint: String = "")

    private fun place(what: String) = Slot(what, "place", hint = "$what 이름 (모르면 비워 두세요. 근처 후보를 먼저 보여 드려요)")
    private val DATE = Slot("날짜", "date")
    private val TIME = Slot("시각", "time")
    private val PEOPLE = Slot("인원", "count")

    private val F: Map<String, List<Slot>> = mapOf(
        // 한국 생활 필수
        "근처 최저가 주유소 찾아 줘" to listOf(Slot("기름", "choice", listOf("휘발유", "경유", "고급휘발유", "LPG"))),
        "근처 전기차 충전소 빈자리 찾아 줘" to listOf(Slot("충전", "choice", listOf("급속", "완속", "상관없음"))),
        "지금 갈 수 있는 응급실 찾아 줘" to listOf(Slot("누가", "choice", listOf("어른", "아이(소아)"))),
        "고속도로 지금 막히는지 알려 줘" to listOf(Slot("목적지", "text", hint = "예: 가려는 도시나 휴게소·IC")),
        "명절 기차표 예매 열리는 날 챙겨 줘" to listOf(Slot("명절", "choice", listOf("설", "추석")), Slot("노선", "choice", listOf("경부선", "호남선", "전라선", "강릉선", "상관없음"))),
        "축의금 얼마 내야 할지 알려 줘" to listOf(Slot("경조사", "choice", listOf("결혼식", "장례식", "돌잔치", "개업")), Slot("사이", "choice", listOf("직장 동료", "친한 친구", "친척", "지인")), Slot("참석", "choice", listOf("직접 가요", "못 가요"))),
        "연말정산 미리 챙겨 줘" to listOf(Slot("해당하는 것", "choice", listOf("월세 살아요", "부양가족 있어요", "기부했어요", "해당 없음"))),
        "숨은 내 돈 찾아 줘" to listOf(Slot("먼저 볼 것", "choice", listOf("전부 차례로", "휴면예금·계좌", "보험금", "통신비 환급", "건강보험 환급금", "세금 환급금"))),
        "내 과태료 범칙금 확인해 줘" to listOf(Slot("무엇", "choice", listOf("교통 과태료·범칙금", "하이패스 미납", "주정차 위반"))),
        "자동차 검사랑 보험 만기 챙겨 줘" to listOf(Slot("검사 만료일", "text", optional = true, hint = "예: 2027년 3월 10일 (모르면 비워 두세요)"), Slot("보험 만기일", "text", optional = true, hint = "모르면 비워 두세요")),
        "운전면허 갱신이랑 여권 만료 챙겨 줘" to listOf(Slot("무엇", "choice", listOf("운전면허", "여권", "둘 다")), Slot("만료일", "text", optional = true, hint = "모르면 비워 두세요")),
        "주민등록등본 발급 도와줘" to listOf(Slot("서류", "choice", listOf("주민등록등본", "주민등록초본", "가족관계증명서", "건강보험 자격득실확인서", "소득금액증명", "납세증명서")), Slot("받는 방법", "choice", listOf("온라인 발급(PDF)", "프린터 출력"))),
        "이사 전입신고 확정일자 챙겨 줘" to listOf(Slot("이사 날짜", "date"), Slot("집", "choice", listOf("전세", "월세", "자가"))),
        "맞춤법 검사해 줘" to listOf(Slot("글", "text", hint = "검사할 글을 붙여 넣으세요")),
        "이 약 같이 먹어도 되는지 봐 줘" to listOf(Slot("약 이름", "text", hint = "약 이름을 쉼표로 (약 봉투 사진을 붙여도 돼요)")),
        "통신비 줄일 방법 찾아 줘" to listOf(Slot("통신사", "choice", listOf("SKT", "KT", "LG U+", "알뜰폰")), Slot("한 달 요금", "choice", listOf("3만 원 이하", "3~5만 원", "5~8만 원", "8만 원 이상")), Slot("데이터", "choice", listOf("많이 써요", "보통", "거의 안 써요"))),
        "K패스랑 기후동행카드 뭐가 이득인지 계산해 줘" to listOf(Slot("한 달 이용", "choice", listOf("15회 미만", "15~30회", "30~50회", "50회 이상")), Slot("주로 타는 곳", "choice", listOf("서울 안", "서울↔경기·인천", "그 밖 지역")), Slot("나이", "choice", listOf("만 19~34세", "만 35~64세", "만 65세 이상"))),
        "실손보험 청구 도와줘" to listOf(Slot("보험사", "text"), Slot("진료", "choice", listOf("통원", "입원", "약값"))),
        "우리 아이 예방접종 챙겨 줘" to listOf(Slot("아이 생년월일", "text", hint = "예: 2025-03-05")),
        "예비군 민방위 훈련 일정 챙겨 줘" to listOf(Slot("무엇", "choice", listOf("예비군", "민방위"))),
        "설 추석 명절 준비 챙겨 줘" to listOf(Slot("명절", "choice", listOf("설", "추석")), Slot("챙길 것", "choice", listOf("전부", "선물", "용돈·세뱃돈", "차례상 장보기", "귀성길"))),
        "떼인 돈 받는 방법 도와줘" to listOf(Slot("금액", "choice", listOf("100만 원 이하", "100만~3천만 원", "3천만 원 초과")), Slot("증거", "choice", listOf("계약서·차용증 있음", "이체 내역만 있음", "문자·카톡만 있음"))),
        "이 사업자 믿을 만한지 확인해 줘" to listOf(Slot("사업자번호", "text", hint = "10자리 (모르면 상호를 적어 주세요)")),
        "근처 주차장 찾아 줘" to listOf(Slot("어디 근처", "text", optional = true, hint = "비우면 지금 있는 곳")),
        // 알림·전화
        "아침에 전화로 깨워 줘" to listOf(Slot("시각", "time", listOf("06:00", "06:30", "07:00", "07:30", "08:00")), Slot("언제", "choice", listOf("내일 한 번", "평일마다", "매일"))),
        "정한 시간에 할 일 알려 줘" to listOf(Slot("할 일", "text", hint = "예: 은행 가기"), DATE, TIME),
        "할 일 추가해 줘" to listOf(Slot("할 일", "text"), Slot("기한", "date", optional = true)),
        "가족 생일 챙겨 줘" to listOf(Slot("누구", "text"), Slot("생일", "text", hint = "예: 3월 5일 (음력이면 '음력' 붙이기)")),
        "가게에 대신 전화해서 물어봐 줘" to listOf(Slot("가게 종류", "choice", listOf("식당", "카페", "미용실", "네일·속눈썹", "세탁소", "꽃집", "정비소")), place("가게"), Slot("물어볼 것", "choice", listOf("영업시간", "예약 가능한지", "재고 있는지", "가격"))),
        "고객센터에 대신 전화해 줘" to listOf(Slot("회사", "text"), Slot("용건", "text")),
        "부모님께 안부 전화 걸어 줘" to listOf(Slot("누구", "choice", listOf("엄마", "아빠")), Slot("물어볼 것", "text", optional = true)),
        "놓친 전화 다시 걸어서 용건 물어봐 줘" to listOf(Slot("누구(번호)", "text", optional = true, hint = "비우면 가장 최근 놓친 전화")),
        // 문자
        "병원에 문자로 물어봐 줘" to listOf(place("병원"), Slot("용건", "choice", listOf("진료 예약", "진료 가능한 시간", "검사·서류 문의", "비용 문의")), Slot("날짜", "date", optional = true), Slot("시각", "time", optional = true)),
        "가게에 문자로 물어봐 줘" to listOf(Slot("가게 종류", "choice", listOf("식당", "카페", "미용실", "네일·속눈썹", "세탁소", "꽃집", "정비소")), place("가게"), Slot("물어볼 것", "choice", listOf("예약 가능한지", "영업시간", "재고 있는지", "가격"))),
        "여러 사람에게 단체 문자 보내 줘" to listOf(Slot("받는 사람", "text", hint = "이름 여러 명, 쉼표로"), Slot("내용", "text")),
        "나중에 보낼 문자 예약해 줘" to listOf(Slot("받는 사람", "text"), Slot("내용", "text"), DATE, TIME),
        "고맙다는 말 대신 전해 줘" to listOf(Slot("누구", "text"), Slot("할 말", "text"), Slot("방법", "choice", listOf("문자", "전화"))),
        "친구랑 약속 잡아 줘" to listOf(Slot("누구", "text"), Slot("언제쯤", "choice", listOf("이번 주", "이번 주말", "다음 주")), Slot("무엇", "text", optional = true)),
        "예약한 숙소에 요청 사항 전해 줘" to listOf(Slot("숙소", "text"), Slot("요청", "text")),
        // 예약
        "식당 예약해 줘" to listOf(place("식당"), DATE, TIME, PEOPLE),
        "미용실 예약해 줘" to listOf(place("미용실"), DATE, TIME, Slot("시술", "choice", listOf("커트", "펌", "염색"))),
        "영화 좋은 자리로 예매해 줘" to listOf(Slot("영화", "text", optional = true, hint = "비우면 지금 상영작에서 고르기"), DATE, PEOPLE),
        "영화 시간표 찾아 줘" to listOf(Slot("영화", "text", optional = true), DATE),
        "렌터카 원하는 시간에 예약 도와줘" to listOf(Slot("빌릴 곳", "text"), DATE, TIME, Slot("반납", "text", hint = "예: 다음 날 18:00")),
        "골프 티타임 찾아 줘" to listOf(Slot("지역", "text"), DATE, PEOPLE),
        // 이동·여행
        "기차표 찾아 줘" to listOf(Slot("출발", "text"), Slot("도착", "text"), DATE, Slot("시간대", "choice", listOf("오전", "오후", "저녁", "상관없음")), PEOPLE),
        "고속버스 시간표 찾아 줘" to listOf(Slot("출발", "text"), Slot("도착", "text"), DATE),
        "항공권 최저가 찾아 줘" to listOf(Slot("출발", "text", listOf(), hint = "예: 인천"), Slot("도착", "text"), Slot("날짜", "text", hint = "가는 날 ~ 오는 날"), PEOPLE),
        "숙소 찾아 줘" to listOf(Slot("지역", "text"), Slot("체크인", "date"), Slot("박", "count"), PEOPLE),
        "여행 일정 짜 줘" to listOf(Slot("어디", "text"), Slot("기간", "text", hint = "예: 11/21~11/23")),
        "내 비행기 지연되는지 봐 줘" to listOf(Slot("편명", "text", hint = "예: KE123")),
        // 병원
        "지금 문 연 병원 찾아 줘" to listOf(Slot("진료과", "choice", listOf("상관없음", "소아과", "이비인후과", "내과", "정형외과", "피부과", "치과", "안과")), Slot("증상", "text", optional = true)),
        // 쇼핑·돈
        "이 물건 최저가 찾아 줘" to listOf(Slot("물건", "text", hint = "상품명이나 모델명")),
        "쿠팡에서 물건 찾아서 담아 줘" to listOf(Slot("물건", "text")),
        "지난번 산 물건 다시 주문해 줘" to listOf(Slot("물건", "text")),
        "당근에서 매물 찾아 줘" to listOf(Slot("물건", "text"), Slot("최대 가격", "text", optional = true)),
        "다이소에서 물건 찾아 줘" to listOf(Slot("물건", "text")),
        "물건 가격 흐름 알려 줘" to listOf(Slot("물건", "text")),
        "배달 음식 비교해 줘" to listOf(Slot("메뉴", "text")),
        "관심 종목 시세 알려 줘" to listOf(Slot("종목", "text", hint = "예: 삼성전자, 테슬라")),
        "관심 종목 크게 움직이면 알려 줘" to listOf(Slot("종목", "text"), Slot("기준", "choice", listOf("3%", "5%", "10%"))),
        // 만들기·재미
        "그림 만들어 줘" to listOf(Slot("무엇", "text"), Slot("느낌", "choice", listOf("사진처럼", "만화", "수채화", "3D"), optional = true), Slot("모양", "choice", listOf("정사각", "세로", "가로"))),
        "오늘의 운세 타로 심리테스트 봐 줘" to listOf(Slot("무엇", "choice", listOf("오늘의 운세", "타로", "심리테스트"))),
        "이 문자 번역해 줘" to listOf(Slot("어느 말로", "choice", listOf("영어", "일본어", "중국어"))),
        // 2026-11-14 전부 검수: 나머지 항목도 시작 전에 꼭 물을 것
        "나한테 시험 전화 걸어 줘" to listOf(Slot("언제", "choice", listOf("지금 바로", "5분 뒤"), false, "")),
        "바쁠 때 전화 대신 받아 줘" to listOf(Slot("언제", "choice", listOf("지금부터 1시간", "오늘 회의 시간", "직접 정하기"), false, ""), Slot("받을 때 할 말", "text", emptyList(), true, "예: 회의 중이라 나중에 연락드린다고")),
        "이 사람 문자 내 말투로 답해 줘" to listOf(Slot("누구", "text", emptyList(), false, "이름이나 번호"), Slot("답장 방향", "choice", listOf("알겠다고", "정중히 거절", "나중에 연락", "직접 적기"), false, "")),
        "이 번호 스팸인지 확인해 줘" to listOf(Slot("번호", "text", emptyList(), false, "예: 010-…, 02-…")),
        "연락처에서 사람 찾아 줘" to listOf(Slot("누구", "text", emptyList(), false, "이름 일부·회사·직함")),
        "단톡방 놓친 얘기 요약해 줘" to listOf(Slot("어느 방", "text", emptyList(), true, "방 이름"), Slot("기간", "choice", listOf("오늘", "어제부터", "이번 주"), false, "")),
        "광고 메일 정리해 줘" to listOf(Slot("메일", "choice", listOf("네이버", "지메일"), false, ""), Slot("어떻게", "choice", listOf("목록만 보여 줘", "보여 주고 지우기는 내가 고를게"), false, "")),
        "중요한 메일만 알려 줘" to listOf(Slot("메일", "choice", listOf("네이버", "지메일"), false, ""), Slot("기간", "choice", listOf("오늘", "이번 주"), false, "")),
        "이 메일 답장 써 줘" to listOf(Slot("어떤 메일", "text", emptyList(), false, "보낸 사람이나 제목"), Slot("답장 방향", "choice", listOf("수락", "정중히 거절", "확인 질문", "직접 적기"), false, "")),
        "내 예약 날짜 맞는지 확인해 줘" to listOf(Slot("무슨 예약", "choice", listOf("숙소", "항공", "식당", "전부"), false, ""), Slot("메일", "choice", listOf("네이버", "지메일"), false, "")),
        "안 쓰는 사이트 탈퇴 도와줘" to listOf(Slot("어떻게", "choice", listOf("가입한 곳 목록부터", "특정 사이트 하나"), false, ""), Slot("사이트", "text", emptyList(), true, "특정 사이트일 때")),
        "잊고 있던 구독 찾아서 해지 도와줘" to listOf(Slot("어디서 찾을까요", "choice", listOf("결제 문자", "메일 영수증", "둘 다"), false, "")),
        "다른 AI에 있는 내 정보 옮겨 줘" to listOf(Slot("어느 AI", "choice", listOf("ChatGPT", "제미나이", "클로드", "기타"), false, "")),
        "내 사이즈 기억해 줘" to listOf(Slot("무엇", "choice", listOf("신발", "상의", "하의", "반지·기타"), false, ""), Slot("사이즈", "text", emptyList(), false, "예: 270, M, 30")),
        "매일 아침 브리핑 해 줘" to listOf(Slot("시각", "time", listOf("06:30", "07:00", "07:30", "08:00"), false, ""), Slot("넣을 것", "choice", listOf("날씨·일정", "날씨·일정·뉴스", "날씨·일정·뉴스·환율"), false, "")),
        "매일 아침 관심 뉴스 요약해 줘" to listOf(Slot("관심 주제", "text", emptyList(), false, "예: AI, 부동산, 야구"), Slot("시각", "time", listOf("07:00", "08:00", "09:00"), false, "")),
        "이 캡처 일정 캘린더에 넣어 줘" to listOf(Slot("사진", "choice", listOf("방금 첨부한 사진", "갤러리 최근 사진"), false, ""), Slot("알림", "choice", listOf("하루 전", "1시간 전", "없음"), false, "")),
        "이번 주 일정 정리해 줘" to listOf(Slot("기간", "choice", listOf("오늘", "이번 주", "다음 주"), false, "")),
        "매일 운동 습관 챙겨 줘" to listOf(Slot("습관", "text", emptyList(), false, "예: 걷기 30분, 스쿼트 50개"), Slot("시각", "time", listOf("07:00", "12:30", "19:00", "21:00"), false, ""), Slot("요일", "choice", listOf("매일", "평일", "주말"), false, "")),
        "목표 세워 줘" to listOf(Slot("목표", "text", emptyList(), false, "예: 5kg 감량, 토익 800"), Slot("기간", "choice", listOf("1개월", "3개월", "6개월"), false, "")),
        "출근 루틴 만들어 줘" to listOf(Slot("출근 시각", "time", listOf("08:00", "08:30", "09:00", "10:00"), false, ""), Slot("넣을 것", "choice", listOf("날씨·교통", "날씨·교통·일정"), false, "")),
        "비 오면 아침에 알려 줘" to listOf(Slot("알려 줄 시각", "time", listOf("06:30", "07:00", "07:30"), false, ""), Slot("어디", "choice", listOf("지금 있는 곳", "집 근처", "회사 근처"), false, "")),
        "이 물건 가격 내려가면 알려 줘" to listOf(Slot("물건", "text", emptyList(), false, "상품명·모델명"), Slot("원하는 가격", "text", emptyList(), true, "예: 200000")),
        "이 사진이랑 비슷한 옷 찾아 줘" to listOf(Slot("사진", "choice", listOf("방금 첨부한 사진", "갤러리 최근 사진"), false, ""), Slot("최대 가격", "text", emptyList(), true, "")),
        "내 사이즈로 운동화 찾아 줘" to listOf(Slot("사이즈", "text", emptyList(), false, "예: 270"), Slot("브랜드", "text", emptyList(), true, ""), Slot("최대 가격", "text", emptyList(), true, "")),
        "내 택배 어디쯤 왔는지 알려 줘" to listOf(Slot("송장 번호", "text", emptyList(), true, "비우면 문자에서 찾기")),
        "내 기프티콘 정리해 줘" to listOf(Slot("어디서", "choice", listOf("갤러리 사진", "카카오톡 선물함"), false, "")),
        "이 물건 후기 써 줘" to listOf(Slot("물건", "text", emptyList(), false, ""), Slot("별점", "choice", listOf("5점", "4점", "3점", "2점", "1점"), false, ""), Slot("한마디 느낌", "text", emptyList(), false, "내가 쓴 느낌대로만 써요")),
        "오늘 출석 이벤트 챙겨 줘" to listOf(Slot("어디", "choice", listOf("네이버", "G마켓", "전부"), false, "")),
        "내가 받을 수 있는 정부 혜택 찾아 줘" to listOf(Slot("나이", "text", emptyList(), false, "예: 34"), Slot("사는 곳", "text", emptyList(), false, "시·구"), Slot("상황", "choice", listOf("직장인", "자영업", "학생", "구직 중", "육아 중", "어르신"), false, "")),
        "이번 달 세금 신고 기한 알려 줘" to listOf(Slot("나는", "choice", listOf("직장인", "자영업", "프리랜서"), false, "")),
        "근로장려금 받을 수 있는지 확인해 줘" to listOf(Slot("가구", "choice", listOf("1인", "맞벌이", "홑벌이"), false, ""), Slot("작년 소득", "text", emptyList(), true, "대략, 만 원 단위")),
        "매달 나가는 돈 정리해 줘" to listOf(Slot("어디서", "choice", listOf("결제 문자", "가계부 기록", "둘 다"), false, "")),
        "이번 달 지출 정리해 줘" to listOf(Slot("기간", "choice", listOf("이번 달", "지난달"), false, "")),
        "이 영수증 정리해 줘" to listOf(Slot("사진", "choice", listOf("방금 첨부한 사진", "갤러리 최근 사진"), false, "")),
        "경조사비 기록해 줘" to listOf(Slot("누구", "text", emptyList(), false, ""), Slot("무슨 일", "choice", listOf("결혼", "장례", "돌잔치", "생일"), false, ""), Slot("금액", "text", emptyList(), false, "예: 100000")),
        "환율 알려 줘" to listOf(Slot("통화", "choice", listOf("달러", "엔", "유로", "위안"), false, ""), Slot("금액", "text", emptyList(), true, "예: 100")),
        "오늘 금값이랑 코스피 알려 줘" to listOf(Slot("볼 것", "choice", listOf("금값·코스피", "코스피·코스닥", "금·은"), false, "")),
        "비트코인 시세랑 뉴스 알려 줘" to listOf(Slot("코인", "choice", listOf("비트코인", "이더리움", "리플"), false, "")),
        "지금 내 위를 나는 비행기 보여 줘" to listOf(Slot("어디", "choice", listOf("지금 있는 곳", "인천공항", "김포공항"), false, "")),
        "여행 갈 나라 경보 알려 줘" to listOf(Slot("나라", "text", emptyList(), false, "")),
        "공항 출국장 혼잡 알려 줘" to listOf(Slot("공항", "choice", listOf("인천 1터미널", "인천 2터미널", "김포"), false, "")),
        "이번 주말 갈 만한 곳 찾아 줘" to listOf(Slot("지역", "text", emptyList(), false, "예: 서울 마포"), Slot("누구랑", "choice", listOf("혼자", "연인", "아이", "친구", "부모님"), false, ""), Slot("실내·실외", "choice", listOf("상관없음", "실내", "실외"), false, "")),
        "예약 열리는 날 알려 줘" to listOf(Slot("어디", "text", emptyList(), false, "예: 경복궁 야간관람, 화담숲")),
        "공항 주차 자리 남았는지 봐 줘" to listOf(Slot("공항", "choice", listOf("인천 1터미널", "인천 2터미널", "김포"), false, ""), Slot("날짜", "date", emptyList(), false, "")),
        "공항버스 시간표 알려 줘" to listOf(Slot("타는 곳", "text", emptyList(), false, "동네나 정류장"), Slot("공항", "choice", listOf("인천 1터미널", "인천 2터미널", "김포"), false, "")),
        "공항 환전소 찾아 줘" to listOf(Slot("공항", "choice", listOf("인천 1터미널", "인천 2터미널", "김포"), false, ""), Slot("통화", "choice", listOf("달러", "엔", "유로"), false, "")),
        "가 볼 만한 곳 찾아 줘" to listOf(Slot("지역", "text", emptyList(), false, ""), Slot("무엇", "choice", listOf("맛집", "카페", "볼거리", "전부"), false, "")),
        "항공권 가격 흐름 알려 줘" to listOf(Slot("출발", "text", emptyList(), false, "예: 인천"), Slot("도착", "text", emptyList(), false, "")),
        "회사까지 가장 빠른 길 알려 줘" to listOf(Slot("회사 위치", "text", emptyList(), true, "비우면 저장해 둔 회사"), Slot("이동", "choice", listOf("대중교통", "자동차"), false, "")),
        "우리 집 앞 버스 언제 와" to listOf(Slot("정류장", "text", emptyList(), true, "비우면 저장해 둔 집 앞"), Slot("버스 번호", "text", emptyList(), true, "")),
        "근처 조용한 카페 찾아 줘" to listOf(Slot("어디", "choice", listOf("지금 있는 곳", "집 근처", "회사 근처"), false, ""), Slot("원하는 것", "choice", listOf("조용한", "콘센트 있는", "넓은", "디저트 맛있는"), false, "")),
        "아파트 실거래가 알려 줘" to listOf(Slot("지역·단지", "text", emptyList(), false, "예: 마포구 공덕동, ○○아파트")),
        "분리수거 날 알려 줘" to listOf(Slot("동네", "text", emptyList(), true, "비우면 지금 위치")),
        "우리 동네 소식 알려 줘" to listOf(Slot("동네", "text", emptyList(), true, "비우면 지금 위치")),
        "오늘 날씨 어때" to listOf(Slot("언제", "choice", listOf("지금", "오늘", "내일", "이번 주"), false, ""), Slot("어디", "choice", listOf("지금 있는 곳", "집 근처", "회사 근처"), false, "")),
        "다음 연휴 언제야" to listOf(Slot("궁금한 것", "choice", listOf("날짜만", "날짜와 연차 쓰면 쉬는 날"), false, "")),
        "오늘 점심 뭐 먹지" to listOf(Slot("끌리는 것", "choice", listOf("한식", "중식", "일식", "양식", "가볍게", "상관없음"), false, ""), Slot("어디", "choice", listOf("지금 있는 곳", "집 근처", "회사 근처"), false, "")),
        "우리 아이 학교 급식 알려 줘" to listOf(Slot("학교 이름", "text", emptyList(), false, ""), Slot("언제", "choice", listOf("오늘", "내일", "이번 주"), false, "")),
        "LH 임대 공고 알려 줘" to listOf(Slot("지역", "text", emptyList(), false, "시·도"), Slot("종류", "choice", listOf("행복주택", "국민임대", "전세임대", "전부"), false, "")),
        "지금 주요 뉴스 알려 줘" to listOf(Slot("분야", "choice", listOf("전체", "경제", "IT", "스포츠", "연예"), false, "")),
        "지금 문 연 약국 찾아 줘" to listOf(Slot("어디", "choice", listOf("지금 있는 곳", "집 근처", "회사 근처"), false, "")),
        "올해 건강검진 챙겨 줘" to listOf(Slot("태어난 해", "text", emptyList(), false, "예: 1985")),
        "미세먼지 나쁘면 알려 줘" to listOf(Slot("알려 줄 시각", "time", listOf("07:00", "08:00"), false, ""), Slot("어디", "choice", listOf("지금 있는 곳", "집 근처", "회사 근처"), false, "")),
        "이 주제로 보고서 써 줘" to listOf(Slot("주제", "text", emptyList(), false, ""), Slot("길이", "choice", listOf("1쪽", "3쪽", "자세히"), false, ""), Slot("누가 읽나요", "text", emptyList(), true, "예: 팀장님, 고객")),
        "유튜브 쇼츠 계속 틀어 줘" to listOf(Slot("얼마나", "choice", listOf("10분", "30분", "1시간", "멈출 때까지"), false, "")),
        "회의 녹음 시작해 줘" to listOf(Slot("어떻게", "choice", listOf("지금 녹음", "녹음 파일 불러오기", "지난 회의록 보기"), false, "")),
        "오늘 회의 내용 노션에 정리해 줘" to listOf(Slot("회의 내용", "choice", listOf("녹음 파일", "메모 붙여넣기", "방금 대화"), false, "")),
        "이 사진으로 블로그 글 써 줘" to listOf(Slot("주제", "text", emptyList(), false, "예: 성수동 카페 후기"), Slot("말투", "choice", listOf("친근하게", "정보 위주", "짧게"), false, "")),
        "이 유튜브 영상 요약해 줘" to listOf(Slot("영상 주소", "text", emptyList(), false, "")),
        "이 기사 요약해 줘" to listOf(Slot("기사 주소", "text", emptyList(), false, "")),
        "이거 조사해서 정리해 줘" to listOf(Slot("무엇을", "text", emptyList(), false, ""), Slot("깊이", "choice", listOf("한 장 요약", "자세히 비교"), false, "")),
        "면접 연습 같이 해 줘" to listOf(Slot("지원 직무", "text", emptyList(), false, ""), Slot("언어", "choice", listOf("한국어", "영어"), false, "")),
        "주말에 볼 영화 추천해 줘" to listOf(Slot("장르", "choice", listOf("상관없음", "액션", "코미디", "로맨스", "스릴러", "애니"), false, ""), Slot("어디서", "choice", listOf("극장", "OTT"), false, "")),
        "새 시즌 나오면 알려 줘" to listOf(Slot("작품", "text", emptyList(), false, "")),
        "좋아하는 가수 일정 알려 줘" to listOf(Slot("가수", "text", emptyList(), false, "")),
        "응원하는 팀 경기 알려 줘" to listOf(Slot("팀", "text", emptyList(), false, "예: LG 트윈스, 토트넘")),
        "오늘 운세 봐 줘" to listOf(Slot("생년월일", "text", emptyList(), false, "예: 1990-05-03")),
        "인스타 맞팔 정리해 줘" to listOf(Slot("파일", "choice", listOf("내보내기 파일 있음", "파일 받는 법부터"), false, "")),
        "이 영상 저장해 줘" to listOf(Slot("영상 주소", "text", emptyList(), false, "")),
        "리그 순위 보여 줘" to listOf(Slot("리그", "choice", listOf("KBO", "K리그", "EPL", "MLB", "NBA"), false, "")),
        "요즘 박스오피스 알려 줘" to listOf(Slot("어디", "choice", listOf("한국", "미국"), false, "")),
        "OTT 인기 순위 알려 줘" to listOf(Slot("서비스", "choice", listOf("넷플릭스", "티빙", "디즈니+", "쿠팡플레이"), false, "")),
        "이번 주 음악방송 라인업 알려 줘" to listOf(Slot("가수", "text", emptyList(), true, "비우면 전체")),
        "나한테 맞는 체험단 찾아서 신청해 줘" to listOf(Slot("관심 분야", "text", emptyList(), false, "예: 화장품, 육아용품"), Slot("사는 곳", "text", emptyList(), true, "방문형일 때")),
        "사라질 포인트랑 마일리지 챙겨 줘" to listOf(Slot("쓰는 카드·항공사", "text", emptyList(), false, "예: 신한카드, 대한항공")),
        "안 쌓인 비행 마일리지 사후적립해 줘" to listOf(Slot("항공사", "choice", listOf("대한항공", "아시아나", "기타"), false, ""), Slot("기간", "text", emptyList(), false, "예: 올해")),
        "내가 받을 문화 에너지 지원 찾아 줘" to listOf(Slot("나이", "text", emptyList(), false, ""), Slot("사는 곳", "text", emptyList(), false, ""), Slot("소득", "choice", listOf("기초·차상위", "해당 없음", "모름"), false, "")),
        "놓친 한달사용 후기 찾아서 써 줘" to listOf(Slot("어디", "choice", listOf("네이버쇼핑"), false, "")),
        "저장해 둔 가 볼 곳 지도로 정리해 줘" to listOf(Slot("어디 있나요", "choice", listOf("캡처 사진", "링크", "인스타 저장"), false, "")),
        "내 비행기 체크인 열리면 좋은 자리 챙겨 줘" to listOf(Slot("편명", "text", emptyList(), false, ""), Slot("출발 날짜", "date", emptyList(), false, ""), Slot("원하는 자리", "choice", listOf("창가", "복도", "앞쪽"), false, "")),
        "마일리지 보너스 좌석 남은 날 찾아 줘" to listOf(Slot("항공사", "choice", listOf("대한항공", "아시아나"), false, ""), Slot("노선", "text", emptyList(), false, "예: 인천-뉴욕"), Slot("기간", "text", emptyList(), false, "예: 3월")),
        "여행 계획 짜고 준비 도와줘" to listOf(Slot("어디", "text", emptyList(), false, ""), Slot("기간", "text", emptyList(), false, "예: 12/20~12/24"), Slot("누구랑", "choice", listOf("혼자", "연인", "가족", "친구"), false, "")),
        "늦지 않게 언제 출발해야 하는지 알려 줘" to listOf(Slot("어디로", "text", emptyList(), false, ""), Slot("도착할 시각", "time", emptyList(), false, ""), Slot("이동", "choice", listOf("대중교통", "자동차"), false, "")),
        "비행기 지연 보상 청구 도와줘" to listOf(Slot("편명", "text", emptyList(), false, ""), Slot("날짜", "date", emptyList(), false, "")),
        "미국 ESTA 공식 사이트로 신청 도와줘" to listOf(Slot("출국 날짜", "date", emptyList(), false, "")),
        "반려동물이랑 해외 가는 준비 챙겨 줘" to listOf(Slot("나라", "text", emptyList(), false, ""), Slot("항공사", "text", emptyList(), false, ""), Slot("출국 날짜", "date", emptyList(), false, ""), Slot("동물", "choice", listOf("강아지", "고양이"), false, "")),
        "결혼식 장례식 가는 길이랑 화환 챙겨 줘" to listOf(Slot("무슨 일", "choice", listOf("결혼식", "장례식"), false, ""), Slot("초대 내용", "choice", listOf("첨부한 사진", "문자에서 찾기"), false, "")),
        "가려는 곳 주차랑 반려견 되는지 확인해 줘" to listOf(Slot("장소", "text", emptyList(), false, ""), Slot("확인할 것", "choice", listOf("주차", "반려견", "둘 다"), false, "")),
        "팝업스토어 예약 열리면 챙겨 줘" to listOf(Slot("팝업 이름", "text", emptyList(), false, "")),
        "국립공원 야영장 빈자리 나오면 알려 줘" to listOf(Slot("야영장", "text", emptyList(), false, ""), Slot("날짜", "date", emptyList(), false, "")),
        "내 복권 당첨됐는지 확인해 줘" to listOf(Slot("복권", "choice", listOf("첨부한 사진", "번호 직접 적기"), false, "")),
        "팬사인회 응모 마감 챙겨 줘" to listOf(Slot("가수", "text", emptyList(), false, "")),
        "꽉 찬 식당 빈자리 나오면 알려 줘" to listOf(Slot("가게 종류", "choice", listOf("식당", "미용실", "네일·속눈썹"), false, ""), Slot("가게", "place", emptyList(), false, "가게 이름 (모르면 비워 두세요. 근처 후보를 먼저 보여 드려요)"), Slot("날짜", "date", emptyList(), false, ""), Slot("시각", "time", emptyList(), false, "")),
        "스키장 여행 챙겨 줘" to listOf(Slot("스키장", "text", emptyList(), true, "비우면 가까운 곳 추천"), Slot("가는 날", "date", emptyList(), false, ""), Slot("인원", "count", emptyList(), false, "")),
        "내 취향 영화 드라마 추천하고 어디서 보는지 알려 줘" to listOf(Slot("장르", "choice", listOf("상관없음", "액션", "코미디", "로맨스", "스릴러", "다큐"), false, ""), Slot("재밌게 본 작품", "text", emptyList(), true, "")),
        "아이랑 갈 체험 찾아 줘" to listOf(Slot("아이 나이", "text", emptyList(), false, "예: 6살"), Slot("지역", "text", emptyList(), false, ""), Slot("날짜", "date", emptyList(), false, "")),
        "결혼 준비 챙겨 줘" to listOf(Slot("결혼 날짜", "date", emptyList(), false, ""), Slot("지금 할 것", "choice", listOf("처음부터", "예식장", "스드메", "신혼여행"), false, "")),
        "부모님 음력 생신 캘린더에 넣어 줘" to listOf(Slot("누구", "choice", listOf("엄마", "아빠"), false, ""), Slot("음력 생일", "text", emptyList(), false, "예: 음력 3월 5일")),
        "내 차 리콜 대상인지 확인해 줘" to listOf(Slot("차종", "text", emptyList(), false, "예: 아반떼 CN7"), Slot("연식", "text", emptyList(), false, "예: 2021")),
        "나한테 맞는 청약 공고 알려 줘" to listOf(Slot("지역", "text", emptyList(), false, ""), Slot("무주택 여부", "choice", listOf("무주택", "유주택"), false, ""), Slot("가구", "choice", listOf("1인", "신혼부부", "다자녀", "일반"), false, "")),
        "조건 맞는 집 찾고 전세사기 위험 봐 줘" to listOf(Slot("지역", "text", emptyList(), false, ""), Slot("종류", "choice", listOf("전세", "월세", "매매"), false, ""), Slot("예산", "text", emptyList(), false, "예: 보증금 3억")),
        "타이어 교체 가격 비교해 줘" to listOf(Slot("차종", "text", emptyList(), false, ""), Slot("무엇", "choice", listOf("윈터타이어", "일반 타이어 교체", "보관"), false, "")),
        "대형폐기물 신청해 줘" to listOf(Slot("버릴 것", "text", emptyList(), false, "예: 소파, 냉장고"), Slot("사는 구", "text", emptyList(), true, "비우면 지금 위치")),
        "이사 견적 여러 곳 비교해 줘" to listOf(Slot("무엇", "choice", listOf("이사", "입주청소", "수리", "인테리어"), false, ""), Slot("날짜", "date", emptyList(), false, ""), Slot("지역", "text", emptyList(), false, "")),
        "잃어버린 물건 찾아 줘" to listOf(Slot("물건", "text", emptyList(), false, ""), Slot("잃은 곳", "text", emptyList(), false, "예: 2호선, 강남역 근처"), Slot("잃은 날", "date", emptyList(), false, "")),
        "근처 체육센터 강습 신청 챙겨 줘" to listOf(Slot("종목", "choice", listOf("수영", "헬스", "요가", "필라테스", "배드민턴"), false, ""), Slot("어디", "choice", listOf("지금 있는 곳", "집 근처", "회사 근처"), false, "")),
        "이 음식 칼로리 기록해 줘" to listOf(Slot("사진", "choice", listOf("방금 첨부한 사진", "갤러리 최근 사진"), false, ""), Slot("끼니", "choice", listOf("아침", "점심", "저녁", "간식"), false, "")),
        "내 명의로 개통된 휴대폰 확인해 줘" to listOf(Slot("무엇부터", "choice", listOf("개통 내역 확인", "새 개통 막기"), false, "")),
        "외국어 말하기 연습 해 줘" to listOf(Slot("언어", "choice", listOf("영어", "일본어", "중국어"), false, ""), Slot("상황", "choice", listOf("여행", "면접", "식당 주문", "자유 대화"), false, "")),
        "쇼츠 만들어 줘" to listOf(Slot("재료", "choice", listOf("갤러리 영상", "갤러리 사진"), false, ""), Slot("주제", "text", emptyList(), true, "")),
    )

    // ---- 주관식을 객관식으로(2026-11-20 사용자 "주관식이 너무 불편해. 객관식으로, 가능한 한 미리 선택") ----
    private val AREA = listOf("지금 있는 곳", "집 근처", "서울", "경기", "인천", "부산", "제주")
    private val CITY = listOf("서울", "경기", "인천", "부산", "대구", "대전", "광주")
    private val PEOPLE_FALLBACK = listOf("엄마", "아빠", "배우자", "친구", "직장 동료")
    private val GOODS = listOf("생수", "휴지", "세제", "물티슈", "커피", "라면")

    /** 칸 이름 → 보기. 부탁마다 다른 칸은 아래 [suggest] 에서 먼저 가른다 */
    private val S: Map<String, List<String>> = mapOf(
        "할 일" to listOf("은행 가기", "약 먹기", "장보기", "병원 예약", "공과금 내기"),
        "누구" to PEOPLE_FALLBACK, "받는 사람" to PEOPLE_FALLBACK,
        "회사" to listOf("SKT", "KT", "LG U+", "쿠팡", "카드사", "은행", "삼성전자 서비스", "LG전자 서비스"),
        "용건" to listOf("요금 문의", "해지·환불", "배송 문의", "고장·AS 접수", "상담원 연결"),
        "물어볼 것" to listOf("식사는 하셨는지", "건강은 어떠신지", "필요한 것 없는지"),
        "내용" to listOf("약속 확인", "감사 인사", "안부 인사", "모임 안내", "늦는다고 알림"),
        "할 말" to listOf("고맙다고", "덕분에 잘 됐다고", "선물 잘 받았다고", "도와줘서 고맙다고"),
        "숙소" to listOf("예약 메일에서 찾기"),
        "요청" to listOf("늦은 체크인", "이른 체크인", "짐 보관", "조용한 방", "아기 침대", "주차"),
        "빌릴 곳" to listOf("제주공항", "김포공항", "서울역", "부산역", "집 근처"),
        "반납" to listOf("당일 저녁", "다음 날 같은 시각", "2일 뒤", "3일 뒤"),
        "지역" to AREA, "사는 곳" to listOf("지금 있는 곳") + CITY, "사는 구" to listOf("지금 있는 곳"), "동네" to listOf("지금 있는 곳", "집 근처"),
        "타는 곳" to listOf("지금 있는 곳", "집 근처", "회사 근처"), "지역·단지" to listOf("지금 있는 곳", "집 근처"),
        "증상" to listOf("열·기침", "배탈", "두통", "다쳤어요", "피부"),
        "물건" to GOODS,
        "최대 가격" to listOf("1만 원", "3만 원", "5만 원", "10만 원", "20만 원"),
        "원하는 가격" to listOf("지금보다 5% 싸지면", "지금보다 10% 싸지면", "지금보다 20% 싸지면"),
        "메뉴" to listOf("치킨", "피자", "짜장면", "떡볶이", "족발", "햄버거", "초밥"),
        "종목" to listOf("삼성전자", "SK하이닉스", "현대차", "테슬라", "엔비디아", "애플"),
        "받을 때 할 말" to listOf("회의 중이라 나중에 연락드린다고", "운전 중이라고", "용건만 받아 두기"),
        "번호" to listOf("가장 최근 걸려 온 번호"),
        "어떤 메일" to listOf("가장 최근 받은 메일", "안 읽은 메일 중 첫 번째"),
        "사이즈" to listOf("230", "240", "250", "260", "270", "280", "S", "M", "L", "XL"),
        "관심 주제" to listOf("AI", "경제", "부동산", "주식", "야구", "축구", "연예"),
        "습관" to listOf("걷기 30분", "달리기", "스쿼트 50개", "스트레칭", "물 2리터", "헬스"),
        "목표" to listOf("5kg 감량", "매일 운동", "영어 공부", "한 달에 책 2권", "저축"),
        "브랜드" to listOf("나이키", "아디다스", "뉴발란스", "아식스", "호카"),
        "송장 번호" to listOf("문자에서 찾기"),
        "한마디 느낌" to listOf("만족해요", "가격 대비 좋아요", "배송이 빨라요", "기대보다 별로예요", "다시 살 거예요"),
        "나이" to listOf("20대", "30대", "40대", "50대", "60대 이상"),
        "아이 나이" to listOf("3살 이하", "4~5살", "6~7살", "초등 저학년", "초등 고학년"),
        "작년 소득" to listOf("1,000만 원 이하", "2,000만 원 이하", "3,000만 원 이하", "4,000만 원 이하"),
        "금액" to listOf("3만 원", "5만 원", "10만 원", "20만 원"),
        "나라" to listOf("일본", "베트남", "태국", "미국", "대만", "필리핀", "중국"),
        "누가 읽나요" to listOf("팀장님", "고객", "교수님", "나만 볼 거예요"),
        "영상 주소" to listOf("복사해 둔 주소 쓰기"), "기사 주소" to listOf("복사해 둔 주소 쓰기"),
        "지원 직무" to listOf("개발자", "마케팅", "영업", "디자이너", "사무직", "간호사"),
        "가수" to listOf("BTS", "아이유", "임영웅", "세븐틴", "에스파", "뉴진스"),
        "팀" to listOf("LG 트윈스", "KIA 타이거즈", "한화 이글스", "두산 베어스", "토트넘", "축구 국가대표"),
        "관심 분야" to listOf("화장품", "맛집", "육아용품", "생활용품", "반려동물"),
        "쓰는 카드·항공사" to listOf("신한카드", "삼성카드", "현대카드", "KB국민카드", "대한항공", "아시아나"),
        "노선" to listOf("인천-도쿄", "인천-오사카", "인천-방콕", "인천-뉴욕", "인천-LA", "인천-파리"),
        "어디로" to listOf("회사", "집", "서울역", "인천공항", "김포공항"),
        "항공사" to listOf("대한항공", "아시아나", "제주항공", "진에어", "티웨이"),
        "편명" to listOf("예약 메일·문자에서 찾기"),
        "야영장" to listOf("설악산", "지리산", "덕유산", "치악산", "태안해안"),
        "스키장" to listOf("비발디파크", "하이원", "용평", "휘닉스파크", "곤지암"),
        "차종" to listOf("아반떼", "쏘나타", "그랜저", "K5", "쏘렌토", "싼타페", "모닝", "테슬라 모델 Y"),
        "연식" to listOf("2025", "2024", "2023", "2022", "2021", "2020", "2019"),
        "예산" to listOf("보증금 1억", "보증금 2억", "보증금 3억", "보증금 5억", "월세 50만 원"),
        "버릴 것" to listOf("소파", "침대 매트리스", "냉장고", "장롱", "책상", "의자"),
        "잃은 곳" to listOf("지하철", "버스", "택시", "식당·카페", "길에서"),
    )

    /** 한 번 고르면 다음에도 맨 앞에 미리 골라 두는 칸(내 정보·취향처럼 잘 안 바뀌는 것) */
    val REMEMBER = setOf("사는 곳", "사는 구", "나이", "태어난 해", "생년월일", "차종", "연식", "사이즈", "학교 이름", "지역", "동네", "출발",
        "종목", "가수", "팀", "관심 주제", "관심 분야", "쓰는 카드·항공사", "브랜드", "지원 직무", "아이 나이", "습관", "회사 위치", "정류장", "버스 번호")

    /** 달력으로 고르는 글 칸 */
    fun calendar(key: String) = key in setOf("생일", "음력 생일", "생년월일")
    /** 직접 적을 때 숫자 자판 */
    fun numeric(key: String) = key in setOf("태어난 해", "연식", "번호", "송장 번호", "버스 번호", "금액", "최대 가격", "원하는 가격", "작년 소득")

    /** 주관식 칸의 보기(없으면 빈 목록 → 직접 적기만) */
    fun suggest(ask: String, sl: Slot): List<String> {
        val air = ask.contains("항공권")
        return when {
            sl.kind != "text" -> emptyList()
            sl.key == "무엇" && ask.contains("그림") -> listOf("강아지", "풍경", "생일 축하 카드", "프로필 캐릭터", "로고")
            sl.key == "무엇" -> listOf("밥", "커피", "술", "영화")
            sl.key == "출발" -> if (air) listOf("인천", "김포", "부산(김해)", "제주") else listOf("서울", "용산", "수서", "부산", "동대구", "대전", "광주송정")
            sl.key == "도착" -> if (air) listOf("제주", "도쿄", "오사카", "후쿠오카", "방콕", "다낭", "타이베이") else listOf("부산", "동대구", "대전", "광주송정", "강릉", "전주", "서울")
            sl.key == "날짜" -> listOf("이번 주말", "다음 주말", "다음 달 초", "다음 연휴")
            sl.key == "어디" && ask.contains("예약 열리는") -> listOf("경복궁 야간관람", "화담숲", "국립공원 야영장", "자연휴양림", "명절 기차표")
            sl.key == "어디" -> listOf("제주", "부산", "강릉", "경주", "도쿄", "오사카", "후쿠오카", "다낭")
            sl.key == "기간" && ask.contains("사후적립") -> listOf("올해", "최근 6개월", "최근 1년")
            sl.key == "기간" && ask.contains("보너스") -> listOf("다음 달", "3개월 안", "6개월 안", "내년")
            sl.key == "기간" -> listOf("당일치기", "1박 2일", "2박 3일", "3박 4일", "일주일")
            sl.key == "지역" && (ask.contains("LH") || ask.contains("청약") || ask.contains("집 찾고")) -> CITY
            sl.key == "물건" && ask.contains("잃어버린") -> listOf("지갑", "휴대폰", "이어폰", "가방", "우산", "카드")
            sl.key == "물건" && (ask.contains("후기") || ask.contains("다시 주문")) -> listOf("최근 주문에서 고르기")
            sl.key == "물건" && (ask.contains("최저가") || ask.contains("가격")) -> listOf("방금 첨부한 사진의 물건", "에어팟", "갤럭시 버즈", "다이슨 청소기", "닌텐도 스위치")
            sl.key == "금액" && ask.contains("환율") -> listOf("100", "500", "1,000")
            sl.key == "사이즈" && ask.contains("운동화") -> listOf("230", "240", "250", "260", "270", "280")
            sl.key == "주제" && ask.contains("블로그") -> listOf("맛집 후기", "카페 후기", "여행기", "제품 후기")
            else -> S[sl.key].orEmpty()
        }
    }

    /** 미리 골라 두는 값: null 이면 꼭 물어봐야 하는 칸, "" 이면 비워 둔 채로 시작해도 되는 칸 */
    fun preset(ask: String, sl: Slot, remembered: String = ""): String? = when {
        sl.key in REMEMBER && remembered.isNotBlank() -> remembered
        sl.kind == "choice" -> sl.opts.firstOrNull()
        sl.kind == "place" -> ""
        sl.optional -> ""
        sl.kind == "count" -> if (sl.key == "박") "1박" else "2명"
        sl.kind == "time" -> sl.opts.firstOrNull() ?: if (sl.key == "시각") "19:00" else null
        sl.kind == "date" -> if (sl.key == "날짜") "내일" else null
        // 글 칸: 내 위치로 시작할 수 있는 것만 미리 고른다. 사람·물건·내용은 지어내지 않는다
        sl.key in setOf("지역", "사는 곳", "동네", "타는 곳", "지역·단지") && suggest(ask, sl).firstOrNull() == "지금 있는 곳" -> "지금 있는 곳"
        else -> null
    }

    private val K = listOf(Slot("무엇을", "text", emptyList(), false, "지역·이름·조건처럼 찾을 것"))
    fun has(key: String) = F.containsKey(key) || key.startsWith("k:")
    fun slots(key: String): List<Slot> = F[key] ?: if (key.startsWith("k:")) K else emptyList()

    /** AI 에게 붙이는 규칙(입력 창으로 받은 값은 그대로만) */
    const val RULE = """
[입력 창 값 — 사용자가 직접 고르거나 적은 값]
- 아래 '- 이름: 값' 줄의 값만 쓴다. 바꾸거나 더하거나 짐작해 채우지 않는다(과·시각·인원·가게 등).
- '(정하지 않음)' 인 곳(병원·식당·가게 등)은 되묻지 말고 바로 찾는다: where_am_i 위치 근처에서 입력된 종류(가게 종류·진료과·식당 등)로 map_places/medical_find 를 불러 가까운·평 좋은 후보 3~5곳을 show_places 로 보여 주고 "어디로 할까요?"로 끝낸다. 고르기 전에는 문자·전화·예약 카드를 만들지 않는다.
- '(비움)' 인 칸은 없는 것으로 치고 문장에 넣지 않는다.
- 단, 그 일의 대상(물건·가수·사람·주소처럼 없으면 시작할 수 없는 것)이 '(비움)'이면 찾기 전에 ask_choices 하나로 묻는다: 보기는 taste_get·최근 대화·기억에서 2~5개 + '직접 적을게요'. 글로만 묻거나 대상 없이 검색을 반복하지 않는다.
- '마지막 메모 참고' 인 칸은 '- 메모:' 줄에서 그 값을 읽는다. 메모에 없는 것은 지어내지 않는다(꼭 필요한데 없으면 그것만 한 번 묻기).
- 그 밖에 더 물을 게 생기면 ask_choices 객관식 카드로만 묻는다.
- 남에게 보내는 글은 초안 카드로만 보여 주고, 보내기·예약 확정은 사용자가 누른다.
"""

    /** 입력값 → 대화로 보낼 부탁(보이는 말풍선도 이 글) */
    fun compose(ask: String, values: List<Pair<Slot, String>>, memo: String = ""): String =
        ask + "\n" + values.joinToString("\n") { (s, v) ->
            "- ${s.key}: " + when {
                v.isNotBlank() -> v
                s.kind == "place" -> "(정하지 않음)"
                else -> "(비움)"
            }
        } + if (memo.isNotBlank()) "\n- 메모: $memo" else ""
}
