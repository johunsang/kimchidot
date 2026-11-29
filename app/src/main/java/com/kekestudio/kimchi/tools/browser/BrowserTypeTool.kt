package com.kekestudio.kimchi.tools.browser

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `browser_type` 하나만 한다 */
class BrowserTypeTool : AgentTool {
    override val name = "browser_type"
    override fun schema(): JSONObject = fn("browser_type", "입력칸 [번호]에 글자 넣기. submit=true 면 엔터. " +
                "sms_code=true 면 text 대신, 방금 이 화면에서 [인증번호 받기]를 누른 뒤 문자로 오는 인증번호를 최대 90초 기다려 넣는다(번호 값은 돌려주지 않음, 결제·송금 인증은 넣지 않음)",
                JSONObject().put("id", JSONObject().put("type", "integer")).put("text", s("글자"))
                    .put("submit", JSONObject().put("type", "boolean")).put("sms_code", JSONObject().put("type", "boolean")), listOf("id"))
    override fun label(a: JSONObject): String =
        if (a.optBoolean("sms_code")) "🔢 ${ToolText.t(R.string.t_lb_sms_code)}" else "⌨️ ${ToolText.t(R.string.t_lb_086)} · ${a.optString("text").take(20)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        if (a.optBoolean("sms_code")) smsCode(env, a.optInt("id"), a.optBoolean("submit"))
        else Browser.type(a.optInt("id"), a.optString("text"), a.optBoolean("submit"))

    /** 문자 인증번호를 기다렸다가 넣는다. 번호는 AI 에게 돌려주지 않는다 */
    private fun smsCode(env: ToolEnv, id: Int, submit: Boolean): String {
        val hand = "ask_user_help(reason=\"문자 인증번호 입력\")로 사용자에게 맡길 것"
        if (!Sms.canRead(env.ctx)) return "이 폰에서는 김치가 문자를 읽을 수 없음 → $hand"
        val now = System.currentTimeMillis()
        val (code, body) = SmsCode.waitFor(now - 60_000, now + 90_000, { Agent.stopAll }) { Sms.inboxSince(env.ctx, it) }
            ?: return "90초 안에 인증번호 문자가 오지 않음. 화면에 [재전송]이 있으면 한 번만 누르고 다시 시도, 그래도 없으면 $hand"
        SmsCode.wrongSite(body, Browser.currentUrl())?.let { svc ->
            return "[보안] 방금 온 인증번호 문자는 '$svc' 것인데 지금 화면은 그 서비스의 사이트가 아니라 넣지 않았음. 다른 사이트가 인증번호를 가로채려는 것일 수 있다고 사용자에게 알리고 더 진행하지 말 것"
        }
        if (SmsCode.money(body, Browser.currentUrl())) return "결제·송금 인증번호라 김치가 넣지 않음 → ask_user_help(reason=\"결제 인증번호 입력\")로 사용자에게 맡길 것"
        val r = Browser.type(id, code, submit, secret = true)
        return if (r == "입력함") "문자 인증번호를 넣었음(번호 값은 알려 주지 않는다. 사용자에게도 번호를 말하지 말 것). browser_read 로 다음 화면을 볼 것" else r
    }
}
