package com.kekestudio.kimchi.tools.sms

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `sms_bulk` 하나만 한다 */
class SmsBulkTool : AgentTool {
    override val name = "sms_bulk"
    override fun schema(): JSONObject = fn("sms_bulk", "단체 문자 확인 카드 만들기(보내기는 사용자가 카드에서 누름). body 에 {이름} 을 쓰면 사람마다 이름이 들어감",
                JSONObject().put("recipients", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object")
                    .put("properties", JSONObject().put("name", s("이름")).put("number", s("번호")))))
                    .put("body", s("보낼 문자(광고면 맨 앞 (광고)·끝에 무료수신거부 안내)")), listOf("recipients", "body"))
    override fun label(a: JSONObject): String = "📨 ${ToolText.t(R.string.t_lb_034)} · ${ToolText.t(R.string.t_n_people, a.optJSONArray("recipients")?.length() ?: 0)}"
    override fun run(env: ToolEnv, a: JSONObject): String = run {
        val r = a.optJSONArray("recipients") ?: JSONArray()
        if (r.length() == 0) "받는 사람이 없음" else {
        env.cards.put(JSONObject().put("type", "sms_bulk").put("recipients", r).put("body", a.optString("body")))
        "단체 문자 확인 카드를 보여 줬음(${r.length()}명, 보내기는 사용자가 누름)"
        }
    }
}
