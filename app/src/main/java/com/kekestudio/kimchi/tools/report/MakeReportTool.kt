package com.kekestudio.kimchi.tools.report

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.ReportStore
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `make_report`: 조사한 내용으로 보고서를 만들어 카드로 보여 주고 폰에 보관, 원하면 노션 저장 단계로 넘긴다 */
class MakeReportTool : AgentTool {
    override val name = "make_report"
    override fun schema(): JSONObject = fn(name,
        "문서·체크리스트·보고서 만들기. PDF, Word, Excel, PowerPoint 파일을 만들어 채팅에 첨부하고 보관함에 저장. 일반 보고서만 다음 형식 사용. 마크다운 본문: ## 한 줄 결론, ## 핵심 요약(3~5줄), ## 소제목별 내용(숫자·날짜는 출처 있는 것만), 비교는 | 표 |, ## 추천·다음 할 일(- [ ]), 맨 아래 ## 출처. " +
            "보고서 카드가 뜨고 폰에 보관된다. save_notion=true 면 바로 노션에 새 페이지로 저장하는 단계로 넘어간다",
        JSONObject().put("title", s("문서 제목"))
            .put("format", s("pdf, docx, xlsx 또는 pptx. 엑셀 본문은 탭으로 열, 줄바꿈으로 행을 구분. 슬라이드는 ## 제목으로 구분. 생략하면 기존 보고서 카드"))
            .put("summary", s("한두 줄 요약(카드 맨 위)"))
            .put("markdown", s("보고서 본문 전체(마크다운)"))
            .put("sources", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "출처 주소"))
            .put("save_notion", JSONObject().put("type", "boolean").put("description", "노션에 저장(사용자가 보고서·노션 저장을 부탁했으면 true)")),
        listOf("title", "markdown"))
    override fun label(a: JSONObject) = "📑 ${ToolText.t(R.string.t_lb_127)} · ${a.optString("title").take(20)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val title = a.optString("title").ifBlank { "보고서" }
        val md = a.optString("markdown")
        val format = a.optString("format").lowercase().trim()
        val attachment = format in com.kekestudio.kimchi.ReportFiles.mime
        if (format.isNotEmpty() && !attachment && format !in setOf("markdown", "md")) return "지원하는 형식: pdf, docx, xlsx, pptx"
        if (attachment && (title.length > 120 || title.contains('\n') || md.isBlank() || md.length > 60000))
            return "제목은 한 줄 120자 이내, 본문은 1~60000자로 입력해 주세요."
        if (!attachment && md.length < 40) return "본문이 너무 짧음. 조사한 내용을 소제목·표·출처까지 채워서 다시"
        val src = a.optJSONArray("sources") ?: JSONArray()
        val full = buildString {
            append(md.trim())
            if (src.length() > 0 && !md.contains("## 출처")) { append("\n\n## 출처\n"); for (i in 0 until src.length()) append("- ").append(src.optString(i)).append('\n') }
        }
        val id = ReportStore.add(env.ctx, title, if (attachment) full else "# $title\n\n$full", format = if (attachment) format else "")
        env.cards.put(JSONObject().put("type", "report").put("id", id).put("title", title)
            .put("summary", a.optString("summary")).put("markdown", full).put("sources", src)
            .also { if (attachment) it.put("format", format) })
        if (attachment && !a.optBoolean("save_notion")) return "${format.uppercase()} 파일을 채팅에 첨부하고 보관함에 저장했어요."
        if (!a.optBoolean("save_notion")) return "보고서 카드를 보여 주고 폰에 보관했음(id=$id). 노션 저장은 사용자가 카드의 '노션에 저장'을 누르면"
        // 사용자가 보고서를 노션에 저장해 달라고 부탁한 것이 확인이다
        Browser.publishAllowed += 4
        return "보고서 카드를 보여 주고 폰에 보관했음(id=$id). 사용자가 이미 노션 저장을 부탁했으니 show_draft 를 띄우지 말고 바로 노션에 저장: " +
            "① browser_open https://www.notion.so/new (새 페이지가 열림, 로그인 화면이면 '노션 로그인이 필요해요' 하고 멈춤) " +
            "② editor_fields → 제목 칸에 editor_insert(\"$title\") ③ notion_append(markdown=보고서 본문 그대로) " +
            "④ notion_read 로 들어갔는지 확인 ⑤ report_saved(id=$id, url=지금 노션 주소) ⑥ show_links 로 노션 페이지 주소"
    }
}
