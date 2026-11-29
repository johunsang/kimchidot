package com.kekestudio.kimchi

/**
 * 해줘 리스트 스킬 절차. [부탁하기]를 누르면 그 항목의 절차가 이번 부탁의 지시문에 붙는다(Agent.skill).
 * 원칙: 조회로 끝내지 않는다 → 알아서 채우기 → 찾기·비교 → 판단해서 하나 골라 실행 준비 → 사람이 누를 곳만 넘김 → 후속(지켜보기·알림·일정) 등록.
 * 도구 이름은 실제 도구(ToolRegistry). 결제·발송·확정·본인인증·비밀번호는 사용자.
 */
object DoListSkills {
    const val COMMON = """
[해줘 리스트 스킬 — 이번 부탁은 아래 절차를 끝까지 한다]
- 조회 결과만 보여 주고 끝내지 않는다. 결과를 판단해 "제가 고른 것"과 이유를 한 줄로 말하고, 다음 행동(담기·예약 화면·알림 등록·문자 초안)까지 해 둔다.
- 해줘 리스트의 부탁 문장은 일의 종류일 뿐이다. 시각·장소·물건·사람·인원·종목 같은 구체 값은 부탁에 없으면 지어내지 말 것: 기억(memory_list·taste_get)에 그 사용자의 값이 있으면 쓰고 "기억해 둔 ○○로 할게요"라고 밝히며, 없으면 첫 답에서 이 일에 맞는 고를 거리(번호 목록이나 선택지, 추천 하나 표시)를 짧게 내고 답을 기다린다.
- 조회에 쓰는 값(내 동네·날짜 범위·취향)은 먼저 memory_list·taste_get·where_am_i·calendar_list 로 알아서 채우고, 그래도 없을 때만 한 번 묻는다.
- ⛔ 남에게 보내거나 남에게 하는 일(문자·전화·메일·예약·주문)의 내용은 절대 지어내지 않는다. 받는 곳(어느 가게·누구), 날짜·시각, 인원, 메뉴·용건, 이름·연락처는 사용자가 이번에 말했거나 기억(memory_list)에 그대로 있을 때만 쓴다. 하나라도 없으면 초안·전화·예약을 만들지 말고, 이 일에 실제로 필요한 것 중 빠진 것만 번호 목록으로 한 번에 묻는다. 묻는 말은 그 일의 말로 한다(병원이면 어느 병원·무슨 일로·언제, 식당이면 어느 식당·몇 명·언제, 사람이면 누구에게·무슨 말). 필요 없는 항목(병원에 인원 등)은 묻지 않는다. 받는 곳을 모르면 그 종류(병원·식당 등)의 후보를 찾아 고르게만 한다.
- 결제·발송·예약 확정·본인인증·비밀번호 입력은 화면까지만 열고 사용자에게 넘긴다.
- 끝나면 후속을 하나 이상 걸어 둔다(price_watch / data_lookup kind=follow / schedule_task / task_add / phone_alarm). 건 것은 "지켜볼게요: …"로 알린다.
- 마지막에 이 일을 다음에 더 잘할 기억(사이즈·동네·취향)을 memory_save 로 남긴다.
"""

    private val MAP: Map<String, String> = mapOf(
        // 전화·문자
        "가게에 대신 전화해서 물어봐 줘" to "map_places 로 가게·번호 확인 → 물어볼 것 정리(영업시간·예약·재고) → ai_call_now 로 통화 → ai_call_result 요약 → 예약 가능하면 일정 넣기 제안·schedule_task 로 하루 전 알림.",
        "고객센터에 대신 전화해 줘" to "web_search 로 공식 고객센터 번호·운영시간 확인 → 할 말(요금제·해지·문의)과 본인 확인 정보 중 사용자가 말할 것 구분 → ai_call_now → 결과 요약 → 처리 약속이 있으면 task_add 로 확인 날짜 등록.",
        "아침에 전화로 깨워 줘" to "깨울 시각이 부탁·기억(평소 기상 시각)에 없으면 몇 시인지 먼저 묻기(6·7·8시 선택지) → 정해지면 phone_alarm 으로 알람 먼저 걸기 → ai_call_now 예약이 가능하면 그 시각 schedule_task 로 전화 걸기 등록, 못 받으면 10분 뒤 한 번 더 → 전날 밤 날씨·첫 일정 함께 알려 주기.",
        "나한테 시험 전화 걸어 줘" to "answer_mode 확인 → ai_call_now 로 사용자 번호에 짧은 시험 통화 → 어떻게 소개했는지 ai_call_result 로 보여 주기.",
        "바쁠 때 전화 대신 받아 줘" to "answer_mode 로 대신 받기 켜기(시간대 묻지 말고 회의·운전 일정 calendar_list 로 추정) → 받은 용건 요약을 알림으로 → 급한 건 바로 알림.",
        "여러 사람에게 단체 문자 보내 줘" to "contacts_search 로 받는 사람 확정 → 사람마다 이름 넣은 초안 → sms_bulk 카드(보내기 전 확인) → 답장 오면 sms_read 로 모아 요약.",
        "나중에 보낼 문자 예약해 줘" to "contacts_search → 초안 → sms_later 로 시각 예약 → 예약 목록 보여 주기.",
        "이 사람 문자 내 말투로 답해 줘" to "sms_read 로 대화 흐름 → style_learn 말투 → 답장 초안 카드 → 사용자가 고르면 보내기 → 약속이 생기면 일정 제안.",
        "이 번호 스팸인지 확인해 줘" to "number_check → 위험하면 차단 방법과 신고처 안내, 안전하면 누구인지 추정.",
        "연락처에서 사람 찾아 줘" to "contacts_search → 여러 명이면 최근 연락 순 → 전화·문자 바로 할 수 있게 카드.",
        "단톡방 놓친 얘기 요약해 줘" to "kakao_read → 나를 부른 말·약속·결정만 요약 → 일정이면 캘린더 제안, 할 일이면 task_add.",
        "병원에 문자로 물어봐 줘" to "병원이 (정하지 않음)이면 medical_find(사용자가 고른 과, 없으면 병원) 후보만 show_places 로 보여 주고 끝 → 병원이 정해져 있으면 map_places 로 번호 확인(문자 받는 휴대폰·070 아니면 전화 권유) → 입력 값만으로 정중한 문의 문자 초안 propose_action sms(보내기는 사용자) → 답장 오면 알림.",
        "가게에 문자로 물어봐 줘" to "가게가 (정하지 않음)이면 map_places 후보만 보여 주고 끝 → 정해져 있으면 번호 확인 → 입력 값만으로 문의 문자 초안 propose_action sms(보내기는 사용자) → 답장 오면 알림.",
        // 한국 생활 필수(2026-11-22): 금액·기준·날짜는 기억으로 쓰지 않고 공식 출처에서 확인한다. 본인인증·신청·납부는 사용자
        "근처 최저가 주유소 찾아 줘" to "where_am_i 로 지금 위치(되묻지 않는다) → k_skill guide cheap-gas-nearby 대로 반경 조회, 안 되면 map_places '<동네> 주유소' 의 표시 가격으로 입력된 기름 종류 싼 순 5곳 → show_places(가격·거리, 지도 보기·길안내) → 가장 싼 곳 한 줄. 일정·기억 저장은 하지 않는다.",
        "근처 전기차 충전소 빈자리 찾아 줘" to "where_am_i → k_skill guide ev-charger-nearby 대로 근처 충전소와 충전기 상태(사용 가능·충전 중·고장) 조회 → 입력된 충전 종류로 거르고 지금 비어 있는 곳을 가까운 순 5곳 show_places(운영사·급속/완속·빈 대수, 길안내) → 조회가 안 되면 map_places '전기차 충전소' 로 위치만 보여 주고 빈자리는 확인 못 했다고 밝힌다.",
        "지금 갈 수 있는 응급실 찾아 줘" to "첫 줄에 '숨이 차거나 의식이 흐리면 바로 119' 한 줄 → where_am_i → k_skill guide emergency-room-beds 대로 근처 응급실 병상(아이면 소아 응급 가능 여부) 조회, 안 되면 medical_find(응급실, open_only) → 가까운 순 3~5곳 show_places(남은 병상·전화·길안내) → propose_action call 로 가장 가까운 곳 전화 카드(걸기는 사용자). 증상 진단·약 추천은 하지 않는다.",
        "고속도로 지금 막히는지 알려 줘" to "where_am_i(출발) → route_find(자동차, 입력된 목적지)로 지금 걸리는 시간·거리·통행료 → web_search '한국도로공사 교통예보 <날짜>' 로 정체 예상 시간대 → show_info(지금 소요 시간, 막히는 구간, 덜 막히는 출발 시각 1개) + 길안내 버튼 → 사용자가 원하면 그 시각 phone_alarm.",
        "명절 기차표 예매 열리는 날 챙겨 줘" to "data_lookup holiday 로 다음 설·추석 날짜 → web_search '코레일 <명절> 승차권 예매 일정' 과 'SRT <명절> 예매 일정' 공식 공지(letskorail.com·korail.com·srail.kr)에서 노선별 예매일·시작 시각 확인(공지가 아직 없으면 지난해 날짜를 예상이라고 밝히고 공지 확인을 schedule_task 매주) → show_info(노선별 날짜·시각, 1인 구매 한도) → schedule_task 전날 저녁·당일 10분 전 → 당일 train_open 으로 예매 화면. 예매·결제는 사용자.",
        "축의금 얼마 내야 할지 알려 줘" to "event_ledger 로 그 사람과 주고받은 기록 먼저 확인(받은 적 있으면 그 금액이 기준) → 없으면 web_search '<올해> 축의금 조의금 적정 금액 설문' 최근 조사로 사이·참석 여부별 금액대를 잡아 1개 추천과 이유 → show_info(추천 금액, 봉투 앞면 문구: 결혼 '축 결혼'·'축 화혼', 장례 '부의'·'근조', 돌 '축 돌', 개업 '축 발전', 뒷면 왼쪽 아래 이름, 새 돈 여부·홀수 금액 관습) → 못 가면 계좌 송금·전할 문자 초안 propose_action sms(보내기는 사용자) → event_ledger 에 기록 제안.",
        "연말정산 미리 챙겨 줘" to "hometax 로 연말정산 일정(간소화 서비스 개통일·회사 제출 기한) → 입력된 해당 사항에 맞춰 간소화에 안 잡히는 서류(월세 세액공제: 임대차계약서·이체 내역, 안경·보청기·교복 영수증, 기부금 영수증, 부양가족 자료 제공 동의) 체크리스트 show_info → spending 으로 올해 카드·현금 사용 비율이 보이면 남은 기간 유리한 결제 수단 한 줄 → task_add 서류별 할 일, schedule_task 간소화 개통일 아침 → 홈택스 화면 browser_open(로그인·제출은 사용자). 세액 계산을 단정하지 않는다.",
        "숨은 내 돈 찾아 줘" to "입력된 '먼저 볼 것' 순서로 공식 사이트만 연다(대행·수수료 사이트 금지): 휴면예금·계좌 = 어카운트인포 https://www.accountinfo.or.kr , 보험금 = 내보험찾아줌 https://cont.insure.or.kr , 통신비 환급 = 스마트초이스 https://www.smartchoice.or.kr , 건강보험 환급금 = 국민건강보험 https://www.nhis.or.kr , 세금 환급금 = hometax. 먼저 show_links 로 어디서 무엇을 찾는지 카드 → browser_open 첫 사이트의 조회 메뉴까지 → 본인인증은 ask_user_help 로 넘기고, 돌아오면 browser_read 로 금액을 읽어 show_info 표 → 다음 사이트로 → 다 보면 6개월 뒤 다시 확인 schedule_task. 환급 계좌 입력·신청 확정은 사용자.",
        "내 과태료 범칙금 확인해 줘" to "입력된 종류의 공식 조회 화면: 교통 과태료·범칙금 = 경찰청 교통민원24(이파인) https://www.efine.go.kr , 하이패스 미납 = 한국도로공사 통행료 미납 조회(web_search 로 공식 주소 확인), 주정차 위반 = 사는 시·구청 주정차 단속 조회(where_am_i 구 + web_search). browser_open → 본인인증은 ask_user_help → 돌아오면 browser_read 로 건별 금액·납부 기한 show_info(사전 납부 감경 기한이 보이면 강조) → 기한 3일 전 schedule_task → 납부는 사용자. 문자로 온 과태료 링크는 스미싱일 수 있으니 누르지 말라고 한 줄.",
        "자동차 검사랑 보험 만기 챙겨 줘" to "입력된 날짜가 있으면 memory_save(자동차 검사 만료일·보험 만기일) → 비어 있으면 memory_list 에서 찾고, 없으면 확인하는 곳을 show_info 로(검사 유효기간 = 자동차등록증 또는 한국교통안전공단 사이버검사소 https://www.cyberts.kr 조회, 보험 만기 = 보험 증권·보험사 앱) 한 번만 안내 → 검사: 만료일 앞뒤 31일 안에 받아야 과태료가 없다고 한 줄, schedule_task 한 달 전·일주일 전, 예약 화면 browser_open(cyberts.kr) + 가까운 검사소 map_places → 보험: 만기 한 달 전 schedule_task, 보험다모아 https://www.e-insmarket.or.kr 비교 화면. 예약·가입·결제는 사용자.",
        "운전면허 갱신이랑 여권 만료 챙겨 줘" to "입력된 만료일이 있으면 memory_save, 없으면 memory_list → 없으면 확인하는 곳(면허증 앞면 갱신 기간, 여권 정보면)을 한 번 안내 → 운전면허: 한국도로교통공단 안전운전 통합민원 https://www.safedriving.or.kr 온라인 갱신(적성검사 대상이면 건강검진 결과 필요)·준비물 show_info, 갱신 기간 시작일·끝나기 한 달 전 schedule_task → 여권: 여행 일정(calendar_list)이 있으면 입국일 기준 남은 유효기간 6개월 조건을 계산해 경고, 정부24 https://www.gov.kr 온라인 재발급 화면, 만료 7개월 전 schedule_task. 신청·수수료 결제는 사용자.",
        "주민등록등본 발급 도와줘" to "입력된 서류의 공식 발급처로 연다: 주민등록등본·초본 = 정부24 https://www.gov.kr , 가족관계증명서 = 대법원 전자가족관계등록시스템 https://efamily.scourt.go.kr , 건강보험 자격득실확인서 = 국민건강보험 https://www.nhis.or.kr , 소득금액증명·납세증명서 = hometax. show_info 로 수수료(온라인 무료 여부)·제출처에서 자주 요구하는 선택 사항(주민번호 뒷자리 공개, 과거 주소 포함) 안내 → browser_open 신청 화면까지 → 본인인증은 ask_user_help → 발급되면 PDF 저장 위치 안내. 대행 사이트는 열지 않는다.",
        "이사 전입신고 확정일자 챙겨 줘" to "이사 날짜 기준 할 일을 task_add 로: 이사 당일~14일 안 전입신고(정부24 https://www.gov.kr , 늦으면 과태료), 전세·월세면 같은 날 확정일자(인터넷등기소 https://www.iros.go.kr 또는 주민센터)와 주택 임대차 계약 신고, 전세면 보증보험 가입 검토, 주소 한꺼번에 바꾸기(web_search 'KT moving 주소변경 서비스' 공식), 전기·가스·수도 정산과 전입(도시가스 전출입 예약), 우편물 주소 이전, 자동차 주소는 전입신고로 자동 변경 → show_info 로 날짜순 표 → schedule_task 이사 전날·당일·10일째 → 당일 browser_open 전입신고 화면(본인인증·신청은 사용자). 전세사기 위험은 real_estate 로 시세 대비 보증금 한 줄.",
        "맞춤법 검사해 줘" to "입력된 글만 고친다(내용을 바꾸거나 덧붙이지 않는다) → 맞춤법·띄어쓰기·외래어 표기를 고치고, 헷갈리는 곳은 k_skill guide korean-spell-check 로 확인 → show_draft 로 고친 글(복사 버튼) + 고친 곳 목록(틀린 표현 → 바른 표현, 한 줄 이유)을 3~7개. 고칠 곳이 없으면 그렇게 말한다. 글이 비어 있으면 clipboard 에 복사해 둔 글을 쓸지 ask_choices 로 묻는다.",
        "이 약 같이 먹어도 되는지 봐 줘" to "사진이 있으면 photo_look 으로 약 이름·용량 읽기 → 약마다 k_skill guide kpic-drug-search(약학정보원)·mfds-drug-safety 로 성분·효능·주의사항·병용 금기(DUR) 조회 → show_info(약별 성분 한 줄, 같이 먹으면 안 되는 조합이 있으면 맨 위에 굵게, 술·운전 주의) → 확인된 금기가 없어도 '안전하다'고 단정하지 않고 약사·의사 확인 한 줄 → medical_find 로 지금 문 연 약국 제안. 용량 조절·복용 중단 권유는 하지 않는다.",
        "통신비 줄일 방법 찾아 줘" to "bills_subs·spending 으로 실제 통신 요금 확인(없으면 입력 값 기준) → 순서대로 판단: ① 약정이 끝났는데 선택약정 25% 요금할인을 안 받고 있으면 그게 먼저(통신사 앱·고객센터 114 신청, 스마트초이스 https://www.smartchoice.or.kr '선택약정할인 조회') ② 데이터 사용량에 비해 요금제가 크면 한 단계 낮추기 ③ 알뜰폰허브 https://www.mvnohub.kr 에서 같은 통신망·비슷한 데이터 요금제 3개 비교(약정·위약금·결합할인 깨짐 확인) → show_info 표(지금 요금 → 바꾼 뒤, 월·연 절약액)와 제가 고른 1개 → 신청 화면 browser_open → 약정 만료일 schedule_task. 번호이동·가입은 사용자.",
        "K패스랑 기후동행카드 뭐가 이득인지 계산해 줘" to "web_search 로 올해 기준을 공식 출처에서 확인(K-패스 korea-pass.kr: 최소 이용 횟수·나이별 환급률·한도, 기후동행카드 서울시: 30일권 가격·청년 할인·쓸 수 있는 구간) — 숫자를 기억으로 쓰지 않는다 → 입력된 이용 횟수·구간·나이로 한 달 예상 교통비(기본요금×횟수, 광역이면 추가 요금)를 잡고 두 카드의 실부담을 계산 → show_info 표(지금 교통비 / K-패스 적용 / 기후동행카드 적용, 월 절약액)와 고른 1개·이유(서울 밖 이용이 많으면 기후동행카드는 못 쓰는 구간 경고) → 발급·충전 방법 한 줄, 신청 화면 browser_open. 발급 신청은 사용자.",
        "실손보험 청구 도와줘" to "receipt_list·photo_look 으로 병원 영수증 사진 찾기(없으면 file_pick) → 진료일·병원·본인부담금 표 show_info → 필요한 서류 체크(진료비 영수증, 진료비 세부내역서, 약값이면 약제비 영수증·처방전, 큰 금액·입원이면 진단서나 입퇴원확인서) 중 없는 것 표시 → 청구 길: 병원이 연계돼 있으면 실손24 https://www.silson24.or.kr (서류 없이 전산 청구), 아니면 입력된 보험사 앱·홈페이지 청구 화면 browser_open → 청구는 진료일부터 3년 안이라고 한 줄, 안 한 지난 진료가 보이면 함께 묶기 제안 → 제출·계좌 입력은 사용자 → 지급 확인 schedule_task 일주일 뒤.",
        "우리 아이 예방접종 챙겨 줘" to "입력된 생년월일 memory_save(family) → web_search '질병관리청 표준예방접종일정표 <올해>' 공식(예방접종도우미 https://nip.kdca.go.kr)으로 월령별 일정 확인 → 지금 월령 기준 지난 것·다음에 맞을 것 show_info 표(백신·권장 시기·무료 여부) → 다음 접종 일정 카드(캘린더 저장은 사용자 확인)와 일주일 전 schedule_task → medical_find(소아청소년과) 가까운 곳 show_places, 전화 예약 propose_action. 실제 접종 기록은 예방접종도우미 로그인으로만 알 수 있다고 한 줄(로그인은 사용자). 접종 여부 판단·의학 조언은 하지 않는다.",
        "예비군 민방위 훈련 일정 챙겨 줘" to "sms_read 로 훈련 통지 문자(예비군·민방위)가 있으면 날짜·장소·시간을 먼저 읽는다 → 없으면 공식 조회 화면 browser_open(예비군 = 예비군 홈페이지 https://www.yebigun1.mil.kr , 민방위 = web_search 로 사는 시·구 민방위 교육 안내·스마트 민방위 교육 주소) → 본인인증은 ask_user_help → browser_read 로 훈련 종류·날짜·장소 → 일정 카드(저장은 사용자 확인), schedule_task 전날 저녁(준비물: 신분증, 예비군은 전투복·전투화), route_find 로 훈련장까지 출발 시각 → 못 가면 연기 신청 화면과 기한 안내(신청은 사용자).",
        "설 추석 명절 준비 챙겨 줘" to "data_lookup holiday 로 다음 명절 날짜·연휴 길이 → memory_list·family 로 챙길 사람(부모님·처가·시가·조카) → 입력된 '챙길 것'만: 선물 = 사람별 후보 search_all_malls(명절 배송 마감일 확인) show_products, 용돈·세뱃돈 = 사람별 금액 메모 표(금액은 사용자가 정한다, event_ledger 지난 기록 참고), 차례상 장보기 = 기본 품목 체크리스트와 web_search '<올해> <명절> 차례상 비용 전통시장 대형마트' 최근 조사, 귀성길 = route_find 와 한국도로공사 명절 교통 예보로 덜 막히는 출발 시각 → task_add 날짜순 할 일, schedule_task 2주 전·배송 마감 전날·출발 전날. 주문·결제는 사용자.",
        "떼인 돈 받는 방법 도와줘" to "k_skill guide court-payment-order-assistant 를 읽고 그 순서대로 → 입력된 금액·증거로 길을 고른다: ① 내용증명(우체국 인터넷 내용증명) 초안 show_draft(받는 사람·금액·기한은 사용자가 준 값만, 없으면 빈칸으로) ② 지급명령 신청(대법원 전자소송 https://ecfs.scourt.go.kr , 인지대·송달료가 소송보다 싸고 상대가 2주 안에 이의하지 않으면 확정) ③ 3천만 원 이하면 소액사건 안내 → show_info(단계·드는 돈·걸리는 기간·필요한 증거 목록), 소멸시효(일반 10년·상사 5년·임금 3년)가 가까우면 경고 → 무료 상담처(대한법률구조공단 132) propose_action call → 전자소송 화면 browser_open. 법률 판단을 단정하지 않고, 제출·송달은 사용자.",
        "이 사업자 믿을 만한지 확인해 줘" to "k_skill guide biz-health-check 를 읽고 그 순서대로: 국세청 사업자등록 상태(계속·휴업·폐업, 과세 유형) → 국세 체납 명단·조달 제재·국민연금 가입 사업장 교차 조회 → 번호 대신 상호만 있으면 web_search 로 사업자번호를 찾되 같은 이름이 여럿이면 ask_choices → show_info(확인된 사실만: 상태, 개업일, 체납·제재 유무, 조회 기준일) → 위험 신호(폐업·휴업, 개업 직후 고액 선입금 요구, 통신판매업 신고 없음)가 있으면 맨 위 한 줄 → 온라인 쇼핑몰이면 공정위 통신판매사업자 조회·더치트 사기 계좌 조회 화면 browser_open. '안전하다'고 보증하지 않는다.",
        "근처 주차장 찾아 줘" to "입력된 곳이 비어 있으면 where_am_i, 있으면 그 장소 → k_skill guide parking-lot-search 대로 공영 주차장(요금·운영 시간) + map_places '주차장' 으로 민영 포함 → 가까운 순 5곳 show_places(기본 요금·하루 최대·운영 시간, 길안내) → 공영이 있으면 먼저 추천하고 이유 한 줄 → 요금을 못 읽은 곳은 '요금 확인 필요'로 표시(지어내지 않는다).",
        // 메일·계정
        "광고 메일 정리해 줘" to "browser_open 메일(로그인 안 돼 있으면 로그인 넘기기) → 광고·뉴스레터 보낸 곳 목록 만들기 → 영수증·금융·사람 메일 제외 확인 → 지울 목록 카드로 확인받고 browser_click 으로 정리 → 수신거부 링크 모으기 → 매주 정리 schedule_task 제안.",
        "중요한 메일만 알려 줘" to "browser_read 메일함 → 답해야 할 것·마감 있는 것만 골라 show_mails → 마감은 task_add, 매일 아침 브리핑에 넣기 schedule_task.",
        "이 메일 답장 써 줘" to "browser_read 원문 → style_learn 말투 → 답장 초안 show_draft → 보내기는 사용자.",
        "내 예약 날짜 맞는지 확인해 줘" to "calendar_list + 메일 예약 확인(browser_read) → 숙소·항공·식당 날짜 대조 → 어긋난 것 표로 → 고칠 화면 열기.",
        "안 쓰는 사이트 탈퇴 도와줘" to "browser_open 개인정보 포털(e프라이버시 클린서비스) → 본인인증은 사용자 → 가입 목록 읽기 → 오래 안 쓴 곳 추리기 → 탈퇴 화면 하나씩 열기.",
        "잊고 있던 구독 찾아서 해지 도와줘" to "bills_subs + spending 으로 매달 결제 찾기 → 안 쓴 것 추리고 월 합계 → 해지·환불 화면 browser_open → 다음 결제일 전 알림 schedule_task.",
        "다른 AI에 있는 내 정보 옮겨 줘" to "다른 AI에 붙여 넣을 질문 한 묶음을 show_draft 카드(복사 버튼)로 제시(말에 통째로 쓰지 않는다) → 사용자가 답 붙이면 사이즈·취향·가족·일 정보만 골라 memory_save/taste_note → 저장한 것 목록.",
        "내 사이즈 기억해 줘" to "memory_save → shop_profile 갱신 → 이 사이즈로 쓸 곳(신발 쇼핑) 한 줄 안내.",
        // 일정·알림
        "매일 아침 브리핑 해 줘" to "daily_brief 로 오늘 것 바로 보여 주기 → 출근 시간 추정해 schedule_task 매일 등록 → 관심 종목·팀·편명 있으면 data_lookup follow 로 함께.",
        "매일 아침 관심 뉴스 요약해 줘" to "data_lookup news(topic) 로 오늘 것 세 줄 요약 → schedule_task 매일 아침 → 관심 낱말 memory_save.",
        "이 캡처 일정 캘린더에 넣어 줘" to "photo_look 으로 날짜·시간·장소 읽기(해외면 현지 시간) → 일정 카드(확인 후 저장) → 하루 전·출발 전 알림 → 항공편이면 data_lookup follow flight.",
        "이번 주 일정 정리해 줘" to "calendar_list → 겹침·빈 시간 → 이동 시간 transit 으로 확인 → 준비물·할 일 task_add 제안.",
        "정한 시간에 할 일 알려 줘" to "phone_alarm 또는 schedule_task 로 알림 → 근처 은행 영업시간 map_places 로 함께.",
        "할 일 추가해 줘" to "task_add(기한 추정) → 근처 세탁소 map_places → 기한 전 알림.",
        "매일 운동 습관 챙겨 줘" to "goal_add 로 목표 → 매일 시각 schedule_task 확인 → goal_note 로 기록 → 주간 진척 요약.",
        "목표 세워 줘" to "goal_add → 주·일 단위로 쪼개 task_add → 매주 점검 schedule_task.",
        "출근 루틴 만들어 줘" to "routine_save(날씨·버스 도착·일정·뉴스) → routine_run 으로 한 번 돌려 보여 주기 → 매일 시각 등록.",
        "가족 생일 챙겨 줘" to "memory_list 로 날짜(음력이면 lunar_to_solar 로 양력 변환) → 일주일 전·당일 schedule_task → 선물 최저가 후보 search_all_malls·식당 후보 map_places 미리 준비.",
        "비 오면 아침에 알려 줘" to "weather 로 내일 확인 → 매일 출근 전 schedule_task(비·눈·미세먼지일 때만 알림).",
        // 쇼핑
        "이 물건 최저가 찾아 줘" to "taste_get·shop_profile 로 사이즈·선호 몰 채우기 → search_all_malls + compare_sellers(배송비·쿠폰 포함 실결제가) → 1개 골라 이유 → browser_open 으로 담기·주문 화면까지 → 목표가보다 비싸면 price_watch 등록.",
        "쿠팡에서 물건 찾아서 담아 줘" to "상품이 정해지지 않았으면 browser_open 쿠팡 검색 → browser_products로 가격·수량·평점·리뷰 수 확인 → show_products로 후보를 보여 주고 선택을 기다리기. 사용자가 특정한 상품·옵션은 바로 장바구니에 담고 최종 금액은 사용자가 승인.",
        "지난번 산 물건 다시 주문해 줘" to "delivery_orders 로 지난 주문 찾기 → 같은 상품 현재 가격·다른 곳 최저가 비교 → 담기 → 결제 넘기기.",
        "이 물건 가격 내려가면 알려 줘" to "search_all_malls 로 지금 최저가 → 목표가 없으면 최근 최저가 근처로 정하기 → price_watch 등록 → 내려가면 바로 담기 화면.",
        "당근에서 매물 찾아 줘" to "daangn_search(내 동네) → 시세 대비 싼 것·상태 좋은 것 3개 → 판매자에게 보낼 문의 문구 초안 → 새 매물 매일 확인 schedule_task.",
        "이 사진이랑 비슷한 옷 찾아 줘" to "similar_clothes(사진) → shop_profile 사이즈로 거르기 → 가격순 카드 → 고르면 옵션 고르고 담기.",
        "내 사이즈로 운동화 찾아 줘" to "shop_profile·taste_get → search_all_malls → 내 사이즈 재고 있는 것만 → 1개 추천 → 담기.",
        "다이소에서 물건 찾아 줘" to "browser_open 다이소몰 검색 → 크기·가격 비교 → 담기 또는 가까운 매장 재고 안내.",
        "내 택배 어디쯤 왔는지 알려 줘" to "delivery_orders + parcel_track → show_deliveries → 도착 예정일 알림, 늦으면 판매자 문의 문구 초안.",
        "배달 음식 비교해 줘" to "map_places 가까운 가게 → 배달비·최소주문·평점 비교 → 1곳 골라 주문 화면 browser_open → 결제는 사용자.",
        "내 기프티콘 정리해 줘" to "gifticon 으로 모으기 → 기한 순 → 일주일 전 알림 schedule_task → 쓸 수 있는 근처 매장 map_places.",
        "이 물건 후기 써 줘" to "delivery_orders 로 산 물건 확인 → photo_look 사진 → 내 말투 후기 초안 show_draft → 등록 화면 열기(등록은 사용자) → 적립 기한 알림.",
        "오늘 출석 이벤트 챙겨 줘" to "memory_list 로 쓰는 몰 → 출석·응모 화면 browser_open 차례로 → 누를 곳 안내 → 매일 같은 시각 schedule_task.",
        // 혜택·돈
        "내가 받을 수 있는 정부 혜택 찾아 줘" to "memory_list 로 나이·지역·가구 채우기 → data_lookup benefit + gov24 → 받을 수 있는 것만 마감 순 → 신청 화면 열기(본인인증은 사용자) → 마감 전 알림.",
        "이번 달 세금 신고 기한 알려 줘" to "hometax 기한 → 해당되는 것만 → 준비 서류 task_add → 기한 3일 전 알림.",
        "근로장려금 받을 수 있는지 확인해 줘" to "hometax 조건 안내 → 예상 대상 여부 → 조회·신청 화면 열기 → 신청 기간 알림.",
        "매달 나가는 돈 정리해 줘" to "bills_subs + spending → 고정비 표·월 합계 → 줄일 후보 3개 → 해지 화면 열기 제안.",
        "이번 달 지출 정리해 줘" to "spending → 분야별·지난달 비교 → 많이 는 분야 원인 → 다음 달 예산 memory_save.",
        "이 영수증 정리해 줘" to "photo_record 로 읽어 가계부 → receipt_list 로 이번 달 합계.",
        "경조사비 기록해 줘" to "event_ledger 기록 → 그 사람에게 받은 적 있으면 같이 보여 주기.",
        "관심 종목 시세 알려 줘" to "data_lookup quotes → 오늘 등락·뉴스 data_lookup news → data_lookup follow stock 으로 지켜보기.",
        "환율 알려 줘" to "data_lookup fx → 계산 → 여행 중이면 카드·현금 팁, 환율 변동 알림 제안.",
        "관심 종목 크게 움직이면 알려 줘" to "data_lookup follow(what=stock) → 지금 시세 보여 주기 → 아침 브리핑에 넣기.",
        "오늘 금값이랑 코스피 알려 줘" to "data_lookup quotes(금값·코스피·나스닥) → 한 줄 시황 → 매일 장 마감 요약 schedule_task 제안.",
        "비트코인 시세랑 뉴스 알려 줘" to "data_lookup quotes 비트코인 + news topic=코인 → 요약 → follow.",
        "물건 가격 흐름 알려 줘" to "data_lookup prices → 지금 최저가 search_all_malls 와 비교 → 사도 될지 판단 → price_watch.",
        // 여행
        "항공권 최저가 찾아 줘" to "data_lookup flights(to) 가격 흐름 → 날짜 후보 → browser_open 예매 사이트에서 실가격 확인 → 1개 추천 → 예매는 사용자 → 예매하면 data_lookup follow flight, 일정 등록, 출국 전 할 일(환전·로밍·여행경보) task_add.",
        "내 비행기 지연되는지 봐 줘" to "data_lookup flight → 터미널·게이트·지연 → data_lookup follow flight → 출발 3시간 전 공항 혼잡(airport)·공항버스 안내.",
        "지금 내 위를 나는 비행기 보여 줘" to "data_lookup plane → 지도 카드.",
        "숙소 찾아 줘" to "날짜·인원 memory/일정으로 채우기 → browser_open 숙소 사이트 비교 → 3곳 추천 → 예약은 사용자 → 일정 등록.",
        "여행 갈 나라 경보 알려 줘" to "data_lookup travel → 주의 지역 → 여행 일정 있으면 출국 전 다시 확인 schedule_task.",
        "공항 출국장 혼잡 알려 줘" to "data_lookup airport → 몇 시까지 가야 하는지 계산 → transit 으로 출발 시각 → 알람 제안.",
        "여행 일정 짜 줘" to "data_lookup festival + tour 정보(web_search) + map_places → 동선 순 하루씩 → 숙소·식당 예약 화면 → 일정 캘린더 넣기 → 날씨 확인 알림.",
        "이번 주말 갈 만한 곳 찾아 줘" to "where_am_i → data_lookup festival + map_places → 3곳 추천 → 예약 필요하면 화면 열기 → 일정 넣기.",
        "예약 열리는 날 알려 줘" to "web_search 로 예약 오픈 일시 → 10분 전 알림 schedule_task → 그 시각 예매 화면 열어 두기.",
        "공항 주차 자리 남았는지 봐 줘" to "data_lookup airport(주차) → 꽉 차면 대안(공항버스 시간표) → 출발 시각 계산.",
        "공항버스 시간표 알려 줘" to "where_am_i/집 → 공항버스 노선·시간 → 비행기 시각 맞춰 탈 차 1개 → 알람.",
        "공항 환전소 찾아 줘" to "data_lookup fx + 공항 환전소 위치·시간 → 필요 금액 계산.",
        "가 볼 만한 곳 찾아 줘" to "관광지·음식점 map_places/web_search → 거리순 동선 → 일정 제안.",
        "항공권 가격 흐름 알려 줘" to "data_lookup flights → 싼 요일·시기 판단 → 목표가 알림 등록 제안.",
        // 예약·이동
        "식당 예약해 줘" to "where_am_i·taste_get(음식 취향) → map_places 후보 → 평점·거리로 1곳 → reserve_by_text 또는 예약 화면 browser_open(확정은 사용자) → 일정 넣기 → 출발 시각 transit 알림.",
        "미용실 예약해 줘" to "memory_list 단골 → 예약 화면 빈 시간 찾기 → 확정 넘기기 → 전날 알림.",
        "기차표 찾아 줘" to "transit/train_open 으로 시간표·잔여석 → 1편 추천 → 예매 화면(결제는 사용자) → 매진이면 취소표 확인 schedule_task → 일정 등록.",
        "고속버스 시간표 찾아 줘" to "bus_book 으로 시간·잔여석 → 1편 추천 → 예매 화면 → 일정 등록.",
        "회사까지 가장 빠른 길 알려 줘" to "memory_list 회사 주소 → transit → 출발 시각과 버스 도착 → 매일 출근 루틴 제안.",
        "우리 집 앞 버스 언제 와" to "data_lookup bus(집) → 뛰어야 하는지 판단 → 알림.",
        "영화 시간표 찾아 줘" to "movie_reco/movie_info 로 볼 것 → movie_times 근처 극장 → 1개 추천 → movie_book 예매 화면.",
        "근처 조용한 카페 찾아 줘" to "where_am_i → map_places → 리뷰로 조용한 곳 거르기 → show_map.",
        // 집·생활
        "아파트 실거래가 알려 줘" to "전월세는 real_estate rents, 매매 시세는 browser_open https://m.land.naver.com 에서 단지를 찾아 읽기 → 시세 흐름 → 전세가율·위험 체크 → 새 거래 알림 schedule_task.",
        "분리수거 날 알려 줘" to "trash_day → 전날 밤 알림 schedule_task.",
        "우리 동네 소식 알려 줘" to "where_am_i → web_search·data_lookup festival → 생활에 닿는 것만 → 매주 알림.",
        "오늘 날씨 어때" to "weather → 옷차림·우산 판단 → 일정 장소 날씨도.",
        "다음 연휴 언제야" to "data_lookup holidays → 연차 붙이면 며칠 → 그때 항공권 흐름(data_lookup flights) 제안.",
        "오늘 점심 뭐 먹지" to "taste_get + weather → 메뉴 1개 + 근처 가게 map_places → 길 안내.",
        "우리 아이 학교 급식 알려 줘" to "school_info → 내일 급식·학사 일정 → 매일 저녁 알림 제안.",
        "LH 임대 공고 알려 줘" to "data_lookup lh → 조건 맞는 것 마감 순 → 공고 화면 → 마감 전 알림.",
        "지금 주요 뉴스 알려 줘" to "data_lookup news → 세 줄 요약 → 관심 분야 매일 요약 제안.",
        // 건강
        "지금 문 연 병원 찾아 줘" to "medical_find(지금 진료) → 가까운 순 → 전화·길 안내 → 늦은 시간이면 응급실 함께.",
        "지금 문 연 약국 찾아 줘" to "medical_find 약국 → 가까운 순 → 먹는 약 있으면 data_lookup drug 주의 사항.",
        "올해 건강검진 챙겨 줘" to "대상 여부 안내 → 근처 검진 병원 → 예약 전화(ai_call_now) 또는 화면 → 연말 전 알림.",
        "미세먼지 나쁘면 알려 줘" to "weather 미세먼지 → 매일 아침 나쁠 때만 알림 schedule_task.",
        // 일·공부
        "이 주제로 보고서 써 줘" to "web_search 자료 → make_report → 저장 → 노션에 넣기 제안.",
        "유튜브 쇼츠 계속 틀어 줘" to "phone_more what=shorts action=start minutes=(10분 10, 30분 30, 1시간 60, 멈출 때까지 0) 한 번 부르고 한 줄로 알린다(카드 없이). 멈추려면 '그만' 또는 브라우저 닫기.",
        "회의 녹음 시작해 줘" to "phone_more what=meeting: '지금 녹음'이면 action=record, '파일 불러오기'·'지난 회의록'이면 action=open. 끝나면 화자별 받아쓰기·회의록이 자동으로 보관함에 저장됨을 한 줄로 알린다. 노션 저장을 부탁하면 get(save_notion=true) 안내대로 바로 저장.",
        "오늘 회의 내용 노션에 정리해 줘" to "녹음 파일이면 phone_more what=meeting(get, 없으면 record) → 메모 정리 → notion_append → 할 일 task_add.",
        "이 사진으로 블로그 글 써 줘" to "photo_look → style_learn 말투 → naver_editor_write 로 편집기에 넣기(발행은 사용자).",
        "이 유튜브 영상 요약해 줘" to "youtube_transcript → 요약 → 할 일·기억할 것 추리기.",
        "이 기사 요약해 줘" to "web_read → 요약 → 관련 후속 뉴스 알림 제안.",
        "이거 조사해서 정리해 줘" to "web_search 여러 곳 → web_read → 출처 붙여 make_report.",
        "면접 연습 같이 해 줘" to "상황·직무 묻지 말고 memory 로 채우기 → 질문 하나씩 → 답 고쳐 주기 → 끝나면 고칠 표현 정리 저장 → 매일 연습 알림 제안.",
        "이 문자 번역해 줘" to "번역 → 답장도 그 언어로 초안 → 보내기는 사용자.",
        // 즐길 거리
        "주말에 볼 영화 추천해 줘" to "taste_get → movie_reco → ott_where 로 볼 곳 → 극장이면 movie_times.",
        "새 시즌 나오면 알려 줘" to "ott_where 로 작품 확인 → 새 시즌 알림 등록(schedule_task).",
        "좋아하는 가수 일정 알려 줘" to "idol_info 일정·티켓 → 티켓 오픈 10분 전 알림 → 예매 화면.",
        "응원하는 팀 경기 알려 줘" to "data_lookup sports → data_lookup follow team → 경기 시작·결과 알림.",
        "오늘 운세 봐 줘" to "memory_list 생년월일 → 운세·타로 → 재미로만.",
        "인스타 맞팔 정리해 줘" to "file_pick 으로 공식 내보내기 파일 → 맞팔 안 하는 계정·변화 표.",
        "이 영상 저장해 줘" to "권리 확인 문구 → video_download.",
        "리그 순위 보여 줘" to "data_lookup sports 순위 → 응원 팀 follow 제안.",
        "요즘 박스오피스 알려 줘" to "movie_info 박스오피스·평점 → 근처 상영 movie_times.",
        "OTT 인기 순위 알려 줘" to "ott_where 인기 → 취향 맞는 것 표시 → 볼 목록 memory_save.",
        "이번 주 음악방송 라인업 알려 줘" to "idol_info shows → 좋아하는 가수 나오면 방송 시각 알림.",
        "나한테 맞는 체험단 찾아서 신청해 줘" to "memory_list·taste_get 로 관심 분야·사는 곳 → web_search 체험단 모집(마감 임박순) → 조건 맞는 것만 표 show_info → 신청 화면 browser_open(로그인·제출은 사용자) → 발표일 schedule_task, 뽑히면 후기 마감 task_add.",
        "사라질 포인트랑 마일리지 챙겨 줘" to "memory_list 로 쓰는 카드·항공사 → browser_open 각 포인트 조회(로그인은 사용자) → 소멸 예정액·날짜 표 → 전환·사용처 제안 → 소멸 7일 전 schedule_task.",
        "안 쌓인 비행 마일리지 사후적립해 줘" to "메일 browser_read 로 지난 항공권 영수증(로그인 안 돼 있으면 멈춤) → 항공사 적립 내역과 대조 → 빠진 편 목록 → 사후적립 신청 화면 browser_open·입력값 정리(제출은 사용자).",
        "내가 받을 문화 에너지 지원 찾아 줘" to "memory_list 나이·지역·가구 → data_lookup benefit → k_skill find 지원 → 해당 목록과 이유 show_info → 신청 화면 browser_open(본인인증 사용자) → 신청 기간 schedule_task.",
        "놓친 한달사용 후기 찾아서 써 줘" to "browser_open 네이버 주문 목록(로그인 안 돼 있으면 멈춤) → 후기 기간 남은 상품 → 실제 사용 느낌을 사용자에게 한 줄씩 받아 초안 show_draft → 확인받은 것만 등록 → 적립 확인.",
        "저장해 둔 가 볼 곳 지도로 정리해 줘" to "첨부 캡처 photo_read 또는 링크 web_read → 가게 이름 → map_places 로 주소 확인 → 지역별 목록 show_links(지도 링크) → memory_save 가 볼 곳.",
        "내 비행기 체크인 열리면 좋은 자리 챙겨 줘" to "memory_list 항공편 → data_lookup flight → data_lookup kind=follow 항공편 지켜보기 → 체크인 열리는 시각(보통 24~48시간 전) schedule_task → 그때 좌석 화면 browser_open.",
        "마일리지 보너스 좌석 남은 날 찾아 줘" to "memory_list 항공사·출발지 → browser_open 항공사 보너스 좌석 조회(로그인은 사용자) → 날짜별 남은 좌석 표 → 마음에 드는 날 알림 schedule_task.",
        "여행 계획 짜고 준비 도와줘" to "memory_list·calendar_list 로 날짜·정한 것 → data_lookup weather·travel·fx → 일정표 show_info → 숙소·교통 남은 것 찾기 → 준비물 task_add → 출발 전날 브리핑 schedule_task.",
        "렌터카 원하는 시간에 예약 도와줘" to "where_am_i·memory_list 로 장소 → web_search 쏘카·렌터카 가격 → 비교표 → 가장 나은 곳 예약 화면 browser_open(결제 사용자) → 반납 시각 알림.",
        "늦지 않게 언제 출발해야 하는지 알려 줘" to "calendar_list 일정 장소·시각 → transit_route 걸리는 시간+여유 15분 → 출발 시각 phone_alarm → 출발 직전 교통 다시 확인 schedule_task.",
        "비행기 지연 보상 청구 도와줘" to "data_lookup flight 실제 지연 시간 → web_search 항공사·소비자 분쟁 기준 → 받을 금액 계산 show_info → 청구 양식 browser_open·입력값 정리(제출은 사용자) → 회신 기한 schedule_task.",
        "미국 ESTA 공식 사이트로 신청 도와줘" to "공식 주소 esta.cbp.dhs.gov 만 browser_open(대행 사이트 금지) → 여권·연락처·여행 정보 체크리스트 → 사용자가 입력·결제 → 승인 확인 schedule_task.",
        "반려동물이랑 해외 가는 준비 챙겨 줘" to "목적지·항공사 확인 → web_search 검역본부·항공사 규정 → 필요한 서류·접종 날짜 거꾸로 계산 → 일정 calendar_add·task_add.",
        "예약한 숙소에 요청 사항 전해 줘" to "메일 browser_read 로 예약 확인(로그인 안 돼 있으면 멈춤) → 요청 정리 → 숙소 연락처 → 문자·메일 초안 show_draft(보내기는 사용자) → 답 오면 알림.",
        "결혼식 장례식 가는 길이랑 화환 챙겨 줘" to "초대 문자·사진 photo_read 로 장소·시각 → transit_route·출발 알림 → 멀면 숙소 → 화환 주문 화면 browser_open(결제 사용자) → 경조사비 ledger 기록 제안.",
        "오늘의 운세 타로 심리테스트 봐 줘" to "memory_list 생년월일(없으면 한 번만 묻기) → 운세·타로·심리테스트 중 고르기 카드 → 고른 것 풀이 → 재미로 보는 것임을 한 줄.",
        "가려는 곳 주차랑 반려견 되는지 확인해 줘" to "map_places 가게 정보·리뷰 → 주차·반려견·좌석 정보 → 없으면 ai_call_now 로 물어보기 제안 → 결과 정리 → 예약 연결.",
        "팝업스토어 예약 열리면 챙겨 줘" to "web_search 팝업 이름 예약 오픈 → 오픈 10분 전 schedule_task → 그때 예약 화면 browser_open → 현장 대기는 web_search 후기로 확인.",
        "국립공원 야영장 빈자리 나오면 알려 줘" to "k_skill find 휴양림·야영장 → 원하는 날·장소 → 빈자리 확인 goal_add(지켜보기) → 나오면 알림·예약 화면 browser_open.",
        "내 복권 당첨됐는지 확인해 줘" to "photo_read 로 복권 번호 → k_skill guide lotto-results → 맞춰 보기 → 결과 show_info → 다음 추첨 뒤 다시 확인 schedule_task.",
        "팬사인회 응모 마감 챙겨 줘" to "taste_get 좋아하는 가수 → idol_info 일정·web_search 팬사인회 → 판매처별 마감·발표 표 → calendar_add·하루 전 알림.",
        "그림 만들어 줘" to "무엇·분위기·크기를 한 번에 정리(빠진 건 알아서 채움) → image_generate(engine auto) → 결과 보여 주고 고칠 점 한 줄 제안.",
        "꽉 찬 식당 빈자리 나오면 알려 줘" to "가게·시간대 확인 → 예약 화면 browser_open 상태 확인 → goal_add 지켜보기 → 자리 나면 알림·예약 화면 열기(확정은 사용자).",
        "골프 티타임 찾아 줘" to "where_am_i·memory_list 지역 → web_search 티타임·가격 → 비교표 → 예약 화면 browser_open(결제 사용자) → 전날 날씨 알림.",
        "스키장 여행 챙겨 줘" to "where_am_i → web_search 스키장·숙소·렌탈 → data_lookup weather 적설 → 비교표 → 일정 calendar_add → 예약 화면들 browser_open.",
        "내 취향 영화 드라마 추천하고 어디서 보는지 알려 줘" to "taste_get 취향 → movie_info·ott_where → 추천 3개와 이유 → 볼 수 있는 곳·가격 → 볼 목록 memory_save.",
        "영화 좋은 자리로 예매해 줘" to "where_am_i → movie_times → 좌석 많은 회차 → movie_book 으로 가운데 자리 고르기(결제 사용자) → 상영 1시간 전 알림.",
        "부모님께 안부 전화 걸어 줘" to "contacts_search 부모님 → 물어볼 것(건강·필요한 것) 정리 → ai_call_now → ai_call_result 요약 → 필요한 것 있으면 쇼핑·일정 제안.",
        "고맙다는 말 대신 전해 줘" to "contacts_search → style_learn 말투 → 문자 초안 show_draft(보내기는 사용자) 또는 ai_call_now 로 전하기.",
        "친구랑 약속 잡아 줘" to "calendar_list 빈 시간 3개 → contacts_search → 물어보는 문자 초안 → 답 오면 calendar_add·장소 map_places 제안.",
        "놓친 전화 다시 걸어서 용건 물어봐 줘" to "call_log 놓친 전화 → number_check 스팸 제외 → ai_call_now 용건 묻기 → 결과 요약 → 할 일이면 task_add.",
        "아이랑 갈 체험 찾아 줘" to "memory_list 아이 나이·지역 → data_lookup festival·k_skill find 공연 → 후보 3곳 → 예약 화면 browser_open → 전날 알림.",
        "결혼 준비 챙겨 줘" to "결혼 날짜 확인 → 거꾸로 할 일 목록 task_add → 예식장·스드메 견적 비교표 → 상담 일정 calendar_add → 매주 진행 브리핑 schedule_task.",
        "부모님 음력 생신 캘린더에 넣어 줘" to "음력 날짜 확인 → lunar_to_solar 로 앞으로 10년 양력 날짜를 한 번에(웹에서 변환기를 찾지 말 것) → calendar_add 각 해 → 일주일 전 선물 알림.",
        "내 차 리콜 대상인지 확인해 줘" to "memory_list 차종·연식 → browser_open 자동차리콜센터 조회 → 해당 리콜 show_info → 가까운 서비스센터 map_places → 예약 화면.",
        "나한테 맞는 청약 공고 알려 줘" to "memory_list 지역·무주택·가구 → data_lookup lh·k_skill guide housing-subscription-reference → 맞는 공고 표 → 마감 3일 전 schedule_task.",
        "조건 맞는 집 찾고 전세사기 위험 봐 줘" to "조건 정리 → k_skill guide real-estate-search 실거래가 → 매물 browser_open → 전세가율 계산·등기 확인 방법 → 위험 표시 → 새 매물 goal_add.",
        "타이어 교체 가격 비교해 줘" to "memory_list 차종·타이어 규격 → where_am_i → web_search 근처 매장·가격 → 비교표 → 예약 화면 → 봄에 다시 바꿀 알림.",
        "대형폐기물 신청해 줘" to "where_am_i 구 → k_skill guide household-waste-info → 가전이면 무료 수거 신청 화면, 가구면 구청 신청 화면 browser_open(결제 사용자) → 배출일 알림.",
        "이사 견적 여러 곳 비교해 줘" to "날짜·평수·주소 확인 → web_search 업체·견적 사이트 → 견적 요청 글 초안 → 받은 견적 비교표 → 정한 곳 일정 calendar_add.",
        "잃어버린 물건 찾아 줘" to "잃은 곳·시각·물건 → k_skill guide subway-lost-property·LOST112 조회 → 비슷한 습득물 → 문의처 전화 연결 → 매일 다시 확인 goal_add.",
        "근처 체육센터 강습 신청 챙겨 줘" to "where_am_i → k_skill guide sharenuri-facility-search·web_search 구민체육센터 → 접수일 → 접수 10분 전 schedule_task → 신청 화면 browser_open.",
        "이 음식 칼로리 기록해 줘" to "photo_read 음식 → 칼로리 추정 → ledger 또는 memory_save 하루 기록 → 저녁에 하루 합계 알림.",
        "내 명의로 개통된 휴대폰 확인해 줘" to "browser_open 명의도용방지서비스(msafer.or.kr) → 본인인증은 사용자 → 개통 내역 읽기 → 모르는 회선 표시·신고 방법 → 가입 제한 신청 화면.",
        "외국어 말하기 연습 해 줘" to "상황(면접·주문·여행) 고르기 → 음성 대화 켜기(talk) → 5분 연습 → 고칠 표현 3개 정리 → 매일 연습 routine_save 제안.",
        "쇼츠 만들어 줘" to "file_pick 사진·영상 → video_highlight·video_edit 로 30초 → 자막·제목 초안 → 업로드 화면 열기(올리기는 사용자).",
    )

    /** 해줘 리스트 '이렇게 할게요' 단계(사람이 읽는 말, ; 로 나눔). 없으면 절차에서 뽑는다 */
    private val STEPS = mapOf(
        "병원에 문자로 물어봐 줘" to "병원과 용건을 직접 고르세요;병원을 비우면 근처 후보만 보여 드려요;고른 값으로 문자 초안을 만들고 보내기는 직접 눌러요",
        "가게에 문자로 물어봐 줘" to "가게와 물어볼 것을 고르세요;가게를 비우면 근처 후보만 보여 드려요;고른 값으로 문자 초안을 만들고 보내기는 직접 눌러요",
        "나한테 맞는 체험단 찾아서 신청해 줘" to "관심 분야와 조건을 기억에서 꺼내요;지금 모집 중인 체험단을 마감 순으로 모아요;맞는 곳 신청 화면을 열고 발표일을 챙겨요",
        "사라질 포인트랑 마일리지 챙겨 줘" to "쓰는 카드·항공사를 기억에서 꺼내요;소멸 예정 포인트와 날짜를 표로 만들어요;쓸 곳을 고르고 기한 전에 알려 드려요",
        "안 쌓인 비행 마일리지 사후적립해 줘" to "지난 탑승 영수증을 메일에서 찾아요;적립 내역과 맞춰 빠진 비행을 골라요;사후적립 신청 화면을 채워 둬요",
        "내가 받을 문화 에너지 지원 찾아 줘" to "나이·지역·가구 정보를 기억에서 채워요;공공 지원 자료로 해당하는 것만 골라요;신청 화면을 열고 기간을 챙겨요",
        "놓친 한달사용 후기 찾아서 써 줘" to "후기 기간이 남은 주문을 찾아요;내가 말한 사용 느낌으로 초안을 써요;확인받은 후기만 올리고 적립을 확인해요",
        "저장해 둔 가 볼 곳 지도로 정리해 줘" to "캡처와 링크에서 가게 이름을 뽑아요;지도에서 주소를 확인해요;지역별 목록과 지도 링크로 정리해요",
        "내 비행기 체크인 열리면 좋은 자리 챙겨 줘" to "내 항공편을 확인하고 지켜보기를 걸어요;체크인이 열리는 시각에 알림을 맞춰요;열리면 좌석 화면을 바로 열어 드려요",
        "마일리지 보너스 좌석 남은 날 찾아 줘" to "항공사와 노선을 정해요;보너스 좌석 달력을 확인해요;남은 날짜를 표로 보여 드려요",
        "여행 계획 짜고 준비 도와줘" to "정해진 것과 날짜를 먼저 확인해요;날씨·환율·여행 정보로 일정표를 만들어요;남은 예약과 준비물을 챙겨요",
        "렌터카 원하는 시간에 예약 도와줘" to "시간과 장소를 정해요;가격을 비교해요;예약 화면을 열고 반납 시각을 알려 드려요",
        "늦지 않게 언제 출발해야 하는지 알려 줘" to "도착할 곳과 시각을 확인해요;교통 시간을 계산하고 여유를 더해요;출발 알림을 걸어요",
        "비행기 지연 보상 청구 도와줘" to "실제 지연 시간을 확인해요;보상 기준으로 금액을 계산해요;청구 양식을 채워 두고 회신을 챙겨요",
        "미국 ESTA 공식 사이트로 신청 도와줘" to "공식 사이트만 열어요;필요한 정보를 체크리스트로 정리해요;결제 뒤 승인 여부를 챙겨요",
        "반려동물이랑 해외 가는 준비 챙겨 줘" to "목적지와 항공사를 정해요;검역 서류와 동반 규정을 모아요;출국일부터 거꾸로 일정에 넣어요",
        "예약한 숙소에 요청 사항 전해 줘" to "예약 내용을 확인해요;요청을 정중하게 정리해요;보낼 글을 만들어 드려요",
        "결혼식 장례식 가는 길이랑 화환 챙겨 줘" to "초대 내용에서 장소와 시각을 읽어요;가는 길과 출발 알림을 준비해요;화환 주문 화면을 열어요",
        "오늘의 운세 타로 심리테스트 봐 줘" to "볼 것을 고르게 해요;생년월일이나 질문을 확인해요;바로 풀어 드려요",
        "가려는 곳 주차랑 반려견 되는지 확인해 줘" to "가게 정보와 후기를 확인해요;모르는 건 전화로 물어볼게요;정리해서 예약까지 이어 드려요",
        "팝업스토어 예약 열리면 챙겨 줘" to "팝업 예약 오픈 시각을 찾아요;10분 전에 알림을 걸어요;열리면 예약 화면을 바로 열어요",
        "국립공원 야영장 빈자리 나오면 알려 줘" to "원하는 날과 장소를 정해요;빈자리를 계속 지켜봐요;나오면 바로 알리고 예약 화면을 열어요",
        "내 복권 당첨됐는지 확인해 줘" to "복권 사진에서 번호를 읽어요;추첨 결과와 맞춰 봐요;결과를 알려 드려요",
        "팬사인회 응모 마감 챙겨 줘" to "좋아하는 가수를 확인해요;판매처별 마감과 발표일을 모아요;캘린더에 넣고 하루 전 알려요",
        "그림 만들어 줘" to "그릴 것과 분위기를 정해요;연결된 AI로 그려요;보여 드리고 원하면 고쳐요",
        "꽉 찬 식당 빈자리 나오면 알려 줘" to "가게와 시간대를 정해요;예약 화면을 지켜봐요;자리가 나면 바로 알려요",
        "골프 티타임 찾아 줘" to "날짜와 지역을 정해요;티타임과 가격을 비교해요;예약 화면을 열고 전날 날씨를 알려요",
        "스키장 여행 챙겨 줘" to "가까운 스키장을 골라요;숙소·렌탈·강습 가격을 비교해요;일정으로 묶고 예약 화면을 열어요",
        "내 취향 영화 드라마 추천하고 어디서 보는지 알려 줘" to "취향을 확인해요;어울리는 작품 3개를 골라요;어디서 얼마에 볼 수 있는지 알려요",
        "영화 좋은 자리로 예매해 줘" to "가까운 극장 시간표를 봐요;좌석이 넉넉한 회차를 골라요;가운데 자리로 예매 화면을 열어요",
        "부모님께 안부 전화 걸어 줘" to "연락처를 확인해요;물어볼 것을 정해요;통화 후 내용을 정리해 드려요",
        "고맙다는 말 대신 전해 줘" to "받을 사람을 확인해요;내 말투로 글을 다듬어요;문자나 전화로 전해요",
        "친구랑 약속 잡아 줘" to "내 빈 시간을 골라요;상대에게 물어볼 문자를 만들어요;정해지면 일정과 장소를 넣어요",
        "놓친 전화 다시 걸어서 용건 물어봐 줘" to "놓친 번호를 확인해요;스팸은 빼고 대신 걸어요;용건을 정리해 드려요",
        "아이랑 갈 체험 찾아 줘" to "아이 나이와 지역을 확인해요;맞는 체험을 골라요;예약 화면을 열고 전날 알려요",
        "결혼 준비 챙겨 줘" to "결혼 날짜에서 거꾸로 할 일을 짜요;견적을 비교해요;상담 일정과 진행 상황을 챙겨요",
        "부모님 음력 생신 캘린더에 넣어 줘" to "음력 날짜를 확인해요;해마다 양력으로 바꿔요;캘린더와 선물 알림을 넣어요",
        "내 차 리콜 대상인지 확인해 줘" to "차종과 연식을 확인해요;리콜·무상수리 여부를 조회해요;가까운 서비스센터 예약을 열어요",
        "나한테 맞는 청약 공고 알려 줘" to "지역과 자격 조건을 확인해요;맞는 공고만 걸러요;마감 전에 알려 드려요",
        "조건 맞는 집 찾고 전세사기 위험 봐 줘" to "원하는 조건을 정리해요;실거래가로 전세가율을 계산해요;위험 신호를 표시하고 새 매물을 지켜봐요",
        "타이어 교체 가격 비교해 줘" to "차종과 규격을 확인해요;근처 매장 가격을 비교해요;예약 화면을 열고 봄 교체 알림을 걸어요",
        "대형폐기물 신청해 줘" to "사는 구를 확인해요;가전은 무료 수거, 가구는 구청 신청을 준비해요;배출일을 알려 드려요",
        "이사 견적 여러 곳 비교해 줘" to "날짜와 집 정보를 정리해요;여러 업체에 견적을 요청해요;비교표로 고르게 해 드려요",
        "잃어버린 물건 찾아 줘" to "잃은 곳과 시각을 확인해요;유실물 센터를 조회해요;문의처를 연결하고 매일 다시 봐요",
        "근처 체육센터 강습 신청 챙겨 줘" to "가까운 센터를 찾아요;강습 접수일을 확인해요;접수 직전에 알리고 신청 화면을 열어요",
        "이 음식 칼로리 기록해 줘" to "사진으로 음식을 알아봐요;칼로리를 추정해요;하루 기록에 모아요",
        "내 명의로 개통된 휴대폰 확인해 줘" to "공식 서비스를 열어요;인증은 직접 하시고 내역을 읽어요;모르는 회선과 차단 방법을 알려요",
        "외국어 말하기 연습 해 줘" to "연습할 상황을 골라요;음성으로 대화해요;고칠 표현을 정리해 드려요",
        "쇼츠 만들어 줘" to "쓸 사진과 영상을 골라요;짧은 영상으로 편집해요;제목과 업로드 화면을 준비해요",
    )

    /** 이렇게 할게요: 3단계 이하 */
    fun steps(koAsk: String): List<String> {
        STEPS[koAsk]?.let { return it.split(";").map { s -> s.trim() } }
        if (koAsk.startsWith("k:")) return listOf("필요한 지역·날짜를 기억에서 먼저 채워요", "공식 자료를 불러 찾아 정리해요", "결과를 보여 드리고 다음 할 일까지 준비해요")
        val p = MAP[koAsk] ?: return emptyList()
        return p.split("→").map { seg ->
            seg.replace(Regex("\\b[a-z_]+(\\([^)]*\\))?( (kind|action|name)=[\\w-]+)?\\s*(으로|로|에서|에|를|을|의|와|과|\\+)?\\s*"), "").replace(Regex("\\s+"), " ").trim(' ', '.', '·', ',', '+')
        }.filter { it.length >= 4 }.take(3)
    }

    /** 항목의 한국어 부탁 문장으로 절차 찾기. 없으면 공통 원칙만 */
    fun playbook(koAsk: String): String = COMMON + when {
        koAsk.startsWith("life:") -> LIFE[koAsk.removePrefix("life:")]?.let { "\n[이 일의 절차 — 한국에 사는 외국인] $it 답·카드는 사용자 언어로, 한국 기관·가게 이름과 주소는 한국어 원문을 같이 적는다." } ?: ""
        koAsk.startsWith("k:") -> "\n[이 일의 절차] k_skill action=guide name=${koAsk.removePrefix("k:")} 로 설명서를 먼저 읽고 그 순서대로 k_skill get(공개 주소)·browser_open 으로 끝까지. 빠진 값(지역·주소·날짜)은 memory_list·where_am_i 로 먼저 채우고 정말 없을 때만 한 번 묻는다. 결과는 show_info 카드로, 다음 할 일(알림·지켜보기·예약 화면 열기) 하나를 준비한다"
        else -> MAP[koAsk]?.let { "\n[이 일의 절차] $it" } ?: ""
    }

    /** 한국 생활(외국인) 해줘: assets/dolist/foreign.txt 의 영어 부탁 → 절차 */
    private val LIFE = mapOf(
        "Remind me before my visa expires" to "foreign_life action=visa_get 으로 저장된 만료일을 보고, 없으면 체류 만료일을 ask_choices(날짜 고르기)로 한 번만 묻고 visa_set. 체류자격(예: D-2, E-9, F-4)을 말하면 kind 에 넣는다.",
        "How do I get or renew my residence card?" to "foreign_life action=guide topic=arc 로 공식 안내를 읽고 준비물·기한·신청 곳을 show_info 카드로. 하이코리아 예약 링크를 url 로.",
        "Find the nearest immigration office" to "foreign_life action=centers type=immigration(지금 위치) → show_places 카드. 가기 전에 하이코리아 방문 예약이 필요하다고 한 줄.",
        "Call the 1345 foreigner help line" to "foreign_life action=guide topic=help 로 1345 안내(상담 언어·시간)를 show_info 로 보여 주고, propose_action type=call 번호 1345 카드. 전화는 사용자가 누른다.",
        "Translate this Korean message for me" to "첨부한 사진·캡처가 있으면 photo_look 으로 읽고, 글이면 그대로 번역한다. 원문 전체 번역이 아니라 핵심(무엇을·언제까지·얼마)을 사용자 언어로 show_info 카드에. 없으면 번역할 글이나 캡처를 붙여 달라고 한 줄로.",
        "Find a hospital that speaks Chinese" to "map_places query='외국인 진료 중국어 병원'(지금 위치 근처) 와 '국제진료센터'를 찾아 show_places. 지금 여는 곳을 먼저. 응급이면 119(중국어 통역 가능)를 note 에.",
        "How does health insurance work for foreigners?" to "foreign_life action=guide topic=health 로 공식 안내를 읽고 가입 대상·보험료·내는 법을 show_info 카드로.",
        "Check my rental contract for risks" to "real_estate 로 그 집 시세·실거래를 보고, 전세 사기 확인 항목(보증금이 시세의 80% 넘는지, 등기부 근저당·압류, 집주인 본인 확인, 전입신고·확정일자)을 show_info 카드로. 주소를 모르면 한 번 묻는다.",
        "Won to yuan exchange rate today" to "data_lookup kind=fx 로 원/위안(CNY) 환율을 읽어 show_info 카드(100위안=○원, 1만원=○위안). 해외 송금은 은행 앱·송금 앱 이름만 안내하고 돈은 다루지 않는다.",
        "How do I throw out trash in Korea?" to "trash_day 로 사는 구의 분리배출 요일·규칙을 읽고 show_info 카드. 종량제 봉투·음식물·재활용·대형 폐기물을 한 줄씩.",
        "Find the Chinese embassy or consulate" to "map_places query='주한중국대사관' 과 가까운 '중국 총영사관'(부산·광주·제주)을 찾아 show_places. 여권·공증 같은 업무는 대사관 홈페이지 링크를 note 로.",
        "Write a Korean message to a shop for me" to "보낼 곳과 용건을 모르면 ask_choices 로 한 번 묻는다. 자연스러운 한국어 문자를 쓰고, 그 뜻을 사용자 언어로 같이 보여 준 뒤 propose_action type=sms 카드. 보내기는 사용자가 누른다.",
        "How do I get there by subway?" to "목적지를 모르면 ask_choices 로 묻고 route_find(지금 위치에서) 로 경로 카드. 교통카드(T-money)는 편의점에서 사서 충전한다고 한 줄.",
    )

    fun has(koAsk: String) = MAP.containsKey(koAsk)
}
