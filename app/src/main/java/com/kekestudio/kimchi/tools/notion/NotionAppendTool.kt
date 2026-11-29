package com.kekestudio.kimchi.tools.notion

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.content.ContentJs
import org.json.JSONObject

/** 도구 `notion_append`: 지금 열린 노션 페이지 맨 끝에 마크다운 내용을 붙여 넣는다(노션이 블록으로 바꾼다) */
class NotionAppendTool : AgentTool {
    override val name = "notion_append"
    override fun schema(): JSONObject = fn(name,
        "지금 열린 노션 페이지 맨 끝에 내용 덧붙이기. 마크다운으로 주면 노션이 블록으로 바꾼다(# 제목, - 목록, - [ ] 할 일, 1. 번호, > 인용, ``` 코드, | 표 |, ---). 노션은 넣는 즉시 저장되므로 사용자가 초안 카드에서 '올리기'를 누른 뒤에만. 토글은 notion_tips 참고",
        JSONObject().put("markdown", s("덧붙일 내용(마크다운)")), listOf("markdown"))
    override fun label(a: JSONObject) = "📓 ${ToolText.t(R.string.t_lb_079)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        if (!ContentJs.url().contains("notion.")) return "지금 화면이 노션이 아님. 먼저 browser_open 으로 저장할 노션 페이지를 열 것"
        if (!ContentJs.confirmed()) return ContentJs.NEED_OK
        val md = a.optString("markdown")
        ContentJs.notionFocus()
        val end = ContentJs.editor(env.ctx, "__ke.notionEnd()")
        if (end.contains("\"ok\":false")) return end
        Thread.sleep(700)
        val r = ContentJs.editor(env.ctx, "__ke.pasteActive(${ContentJs.q(md)}, '')")
        Browser.publishAllowed--
        Thread.sleep(1500)
        val first = md.lines().map { it.trimStart('#', '-', '>', ' ', '*', '[', ']', 'x').trim() }.firstOrNull { it.length >= 2 }?.take(12).orEmpty()
        val seen = Browser.evalJs("(function(){var c=document.querySelector('.notion-page-content');return c&&c.innerText.indexOf(${ContentJs.q(first)})>=0?'yes':'no'})()")
        return "$r\n들어갔는지: ${if (seen == "yes") "확인됨" else "못 찾음 — notion_read 로 확인하고, 안 들어갔으면 editor_fields → editor_insert(mode=type) 로 다시"}"
    }
}
