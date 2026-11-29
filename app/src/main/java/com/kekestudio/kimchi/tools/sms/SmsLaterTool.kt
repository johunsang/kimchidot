package com.kekestudio.kimchi.tools.sms

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.SmsLater
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `sms_later`: 예약 문자 목록 보기·지우기(새 예약은 propose_action type=sms_later 카드로만) */
class SmsLaterTool : AgentTool {
    override val name = "sms_later"
    override fun schema(): JSONObject = fn(name,
        "예약 문자 목록 보기(list)·지우기(cancel). 새 예약은 이 도구가 아니라 propose_action type=sms_later 카드로 만든다(사용자가 '예약하기'를 눌러야 걸린다)",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("list", "cancel"))))
            .put("id", s("cancel 할 예약 [번호]")), listOf("action"))
    override fun label(a: JSONObject) = if (a.optString("action") == "cancel") "⏰ ${ToolText.t(R.string.t_lb_035)}" else "⏰ ${ToolText.t(R.string.t_lb_036)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        if (a.optString("action") == "cancel") SmsLater.cancel(env.ctx, a.optString("id")) else SmsLater.listText(env.ctx)
}
