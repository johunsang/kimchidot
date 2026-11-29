package com.kekestudio.kimchi.tools.notion

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `notion_tips`: 노션 입력 요령(슬래시 명령·마크다운 단축키·표·체크리스트·토글·데이터베이스 행) */
class NotionTipsTool : AgentTool {
    override val name = "notion_tips"
    override fun schema(): JSONObject = fn(name,
        "노션에 쓰기 전에 보는 입력 요령: 슬래시 명령, 마크다운 단축키, 표·체크리스트·토글 만드는 법, 새 페이지·데이터베이스 행 추가 순서",
        JSONObject().put("topic", s("궁금한 것(table, todo, toggle, page, database, 비우면 전부)")), emptyList())
    override fun label(a: JSONObject) = "📓 ${ToolText.t(R.string.t_lb_080)}"
    override fun run(env: ToolEnv, a: JSONObject): String = TIPS

    private val TIPS = """
[노션 입력 요령]
■ 붙여넣기(notion_append·editor_insert 기본)로 되는 것 — 마크다운을 노션이 블록으로 바꾼다
  # 제목1 / ## 제목2 / ### 제목3 · - 글머리 목록 · 1. 번호 목록 · - [ ] 할 일(체크리스트), - [x] 끝낸 할 일
  > 인용 · ``` 코드 ``` · --- 구분선 · **굵게** *기울임* `코드` · [글자](주소) 링크
  표: | 열1 | 열2 |  다음 줄 | --- | --- |  다음 줄부터 | 값 | 값 |  (노션 단순 표가 된다)
■ 한 줄씩 치기(editor_insert mode=type)에서 먹는 단축키: 줄 맨 앞에 "# " "- " "[] " "1. " "> "(토글!) "\"" (인용) "---"
  ※ 붙여넣기의 > 는 인용, 치기의 > + 띄어쓰기는 토글. 토글이 꼭 필요하면 새 줄에서 mode=type 으로 "> 토글 제목" 을 친다
■ 슬래시 명령: 빈 블록에서 /를 치고 이름 입력 → 엔터. 한국어 노션은 한글 이름도 됨
  /토글(/toggle) /할 일 목록(/todo) /표(/table) /데이터베이스 - 인라인(/database) /페이지(/page) /콜아웃(/callout) /코드(/code) /구분선(/divider) /목차(/toc)
  → editor_insert mode=type 으로 "/표" 를 넣고 browser_read 로 뜬 메뉴를 보고 browser_click
■ 새 페이지: 사이드바 "+ 새 페이지"(New page) 또는 부모 페이지 안에서 /페이지. 제목 칸(제목 없음/Untitled)에 editor_insert 로 제목 → notion_append 로 본문
■ 데이터베이스에 행 추가: 표 보기 아래 "+ 새로 만들기"(+ New) 또는 오른쪽 위 "새로 만들기" 버튼 browser_click → 열린 행 페이지에서
  제목 칸 editor_insert → 속성(상태·날짜·태그)은 그 칸을 browser_click 해서 고르기 → 본문은 notion_append
■ 기존 페이지에 덧붙이기: notion_read 로 끝부분을 확인 → notion_append(마크다운)
■ 노션은 저장 버튼 없이 넣는 즉시 저장된다. 그래서 쓰기 전에 항상 show_draft(platform=notion) 로 보여 주고 '올리기' 뒤에만 넣는다
■ 로그인은 사용자가 앱 안 브라우저에서 직접(이메일 로그인 → 메일로 온 코드 입력). 김치는 코드·비밀번호를 넣지 않는다
    """.trimIndent()
}
