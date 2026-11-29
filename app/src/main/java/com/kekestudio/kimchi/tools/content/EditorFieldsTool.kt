package com.kekestudio.kimchi.tools.content

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import org.json.JSONObject

/** 도구 `editor_fields`: 글쓰기 칸 목록(일반 입력칸 + browser_read 에 안 나오는 편집기 칸) */
class EditorFieldsTool : AgentTool {
    override val name = "editor_fields"
    override fun schema(): JSONObject = fn(name,
        "지금 화면의 글쓰기 칸 목록 보기(인스타 캡션·DM·댓글, 노션 블록, 카페 댓글처럼 browser_read 에 안 나오는 편집기 칸 포함). 번호는 editor_insert 에 쓴다",
        JSONObject(), emptyList())
    override fun label(a: JSONObject) = "✏️ ${ToolText.t(R.string.t_lb_056)}"
    override fun run(env: ToolEnv, a: JSONObject): String { ContentJs.notionFocus(); return ContentJs.editor(env.ctx, "__ke.list()") }
}
