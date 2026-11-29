package com.kekestudio.kimchi.tools.content

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `editor_insert`: editor_fields 의 칸에 글 넣기(올리기·보내기 버튼은 누르지 않는다) */
class EditorInsertTool : AgentTool {
    override val name = "editor_insert"
    override fun schema(): JSONObject = fn(name,
        "editor_fields 의 [번호] 칸에 글 넣기. 여러 줄·## 소제목·- 목록·- [ ] 체크·**굵게** 를 붙여넣기로 넣는다. 넣기만 하고 게시·전송 버튼은 누르지 않는다(그건 browser_click, 사용자 확인 뒤). 노션 칸은 넣는 순간 저장되므로 사용자 확인 뒤에만",
        JSONObject().put("id", JSONObject().put("type", "integer")).put("text", s("넣을 글"))
            .put("mode", JSONObject().put("type", "string").put("enum", org.json.JSONArray(listOf("paste", "type"))).put("description", "paste(기본) | type(한 줄씩 치기: 붙여넣기가 안 먹을 때)"))
            .put("clear", JSONObject().put("type", "boolean").put("description", "있던 글 지우고 넣기")),
        listOf("id", "text"))
    override fun label(a: JSONObject) = "✏️ ${ToolText.t(R.string.t_lb_055)} · ${a.optString("text").take(20)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val notion = ContentJs.url().contains("notion.")
        if (notion && !ContentJs.confirmed()) return ContentJs.NEED_OK
        if (notion) ContentJs.notionFocus()
        val o = JSONObject().put("mode", a.optString("mode", "paste")).put("clear", a.optBoolean("clear"))
        val r = ContentJs.editor(env.ctx, "__ke.insert(${a.optInt("id")}, ${ContentJs.q(a.optString("text"))}, $o)")
        if (notion) Browser.publishAllowed--
        Thread.sleep(500)
        return r
    }
}
