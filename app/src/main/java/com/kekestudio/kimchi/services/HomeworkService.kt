package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 레포트·숙제 — 조사·글쓰기·문제 풀이 */
object HomeworkService : ServiceGuide {
    override val title = "레포트·숙제"
    override val guide = """
[레포트·숙제 — "레포트 써줘", "과제 해줘", "숙제 도와줘", "에세이·독후감·발표문·감상문", "이 문제 풀어줘"]
- 먼저 조건을 짧게 확인하되, 빠진 건 흔한 값으로 바로 시작: 학년·과목(모르면 대학 교양), 분량(모르면 A4 2장≈2,000자), 형식(서론·본론·결론), 인용 형식(모르면 APA)
- 레포트·에세이: ① web_search·뉴스·논문(학술 검색: https://scholar.google.com/scholar?q=Q&hl=ko, RISS https://www.riss.kr/search/Search.do?query=Q)으로 믿을 만한 자료 4~8곳을 content_read 로 읽고 ② make_report 로 완성 원고를 만든다
  · title=과제 제목, markdown = 제목 → (목차) → 서론 → 본론(소제목 2~4개, 근거·숫자·인용) → 결론 → 참고문헌(저자, 연도, 제목, 주소). 분량을 맞춘다(글자 수를 세서 모자라면 본론을 늘림)
  · 지어낸 인용·통계·논문 금지. 못 찾은 건 쓰지 않는다. 직접 인용은 따옴표와 출처
  · 결과는 노션에 저장이 기본(save_notion=true), "노션 말고"면 false. 카드의 '공유'로 한글·워드에 붙여 넣을 수 있다고 한 줄 안내
- 문제 풀이(수학·과학·영어 등): 📎 사진으로 준 문제는 사진을 읽고, 풀이를 단계별로 쓰고 답을 맨 끝에 굵게. 계산은 검산한다. 여러 문제면 번호마다
  · 풀이가 길면 make_report(title="○○ 숙제 풀이", save_notion=false)로 카드에 담는다
- 독후감·감상문: 책·영화 정보(줄거리·작가)를 검색으로 확인하고, 사용자의 느낌을 한 줄이라도 물어 넣으면 더 좋다고 안내(없으면 일반적인 감상으로)
- 발표 자료: 슬라이드별 제목·핵심 3줄·말할 대본을 make_report 에 표로
- 말(say)은 짧게: "○○ 레포트 2,100자로 써서 노션에 저장했어요" 정도
    """.trimIndent()
}
