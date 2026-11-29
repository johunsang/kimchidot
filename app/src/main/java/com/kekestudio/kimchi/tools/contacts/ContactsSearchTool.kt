package com.kekestudio.kimchi.tools.contacts

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `contacts_search` 하나만 한다 */
class ContactsSearchTool : AgentTool {
    override val name = "contacts_search"
    override fun schema(): JSONObject = fn("contacts_search", "연락처에서 이름으로 전화번호 찾기(엄마, 김부장 등)",
                JSONObject().put("name", s("이름 일부")), listOf("name"))
    override fun label(a: JSONObject): String = "📒 ${ToolText.t(R.string.t_lb_047)} · ${a.optString("name")}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        ContactsBook.find(env.ctx, a.optString("name"))
}
