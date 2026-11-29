package com.kekestudio.kimchi.tools.cards

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `show_mails` 하나만 한다 */
class ShowMailsTool : AgentTool {
    override val name = "show_mails"
    override fun schema(): JSONObject = fn("show_mails", "메일함 목록을 메일 카드로 보여 주기(3~8개). title=제목, source=보낸 사람, time=받은 시각, summary=미리보기, url=메일 주소",
                JSONObject().put("title", s("카드 제목(예: 안 읽은 메일)"))
                    .put("items", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties", JSONObject()
                        .put("title", s("제목")).put("source", s("보낸 사람")).put("time", s("시각"))
                        .put("summary", s("미리보기")).put("url", s("메일 주소"))))),
                listOf("items"))
    override fun label(a: JSONObject): String = "✉️ ${ToolText.t(R.string.t_lb_043)} · ${ToolText.t(R.string.t_n_items, a.optJSONArray("items")?.length() ?: 0)}"
    override fun run(env: ToolEnv, a: JSONObject): String = run {
        val items = a.optJSONArray("items") ?: JSONArray()
        if (items.length() == 0) "메일이 없음" else { env.cards.put(JSONObject().put("type", "mails").put("title", a.optString("title")).put("items", items)); "메일 카드를 보여 줬음" }
    }
}
