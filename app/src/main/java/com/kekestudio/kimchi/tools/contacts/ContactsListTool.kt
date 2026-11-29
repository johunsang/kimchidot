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

/** 도구 `contacts_list` 하나만 한다 */
class ContactsListTool : AgentTool {
    override val name = "contacts_list"
    override fun schema(): JSONObject = fn("contacts_list", "연락처 여러 명 가져오기(단체 문자용). query 로 이름 일부·그룹 거르기, 없으면 전부(최대 200)",
                JSONObject().put("query", s("이름 일부, 없으면 빈칸")).put("limit", JSONObject().put("type", "integer")), emptyList())
    override fun label(a: JSONObject): String = "📒 ${ToolText.t(R.string.t_lb_048)} · ${a.optString("query")}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        ContactsBook.list(env.ctx, a.optString("query"), a.optInt("limit", 200).coerceIn(1, 200))
}
