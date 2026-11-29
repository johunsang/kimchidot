package com.kekestudio.kimchi.tools.browser

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `ask_user_help`: 로그인·캡차·보안 키패드·본인인증에서 사용자에게 잠깐 맡기고 기다린다 */
class AskUserHelpTool : AgentTool {
    override val name = "ask_user_help"
    override fun schema(): JSONObject = fn(name,
        "로그인·비밀번호·캡차·보안 키패드·본인인증·문자 인증처럼 김치가 하면 안 되거나 못 하는 단계에서 브라우저를 사용자에게 넘기고, 사용자가 해결하고 '이어서 해'를 누를 때까지 기다린다(최대 5분)",
        JSONObject().put("reason", s("사용자가 할 일 한 줄(예: 쿠팡 로그인, 보안문자 입력)")), listOf("reason"))
    override fun label(a: JSONObject) = "🙋 ${ToolText.t(R.string.t_lb_083)} · ${a.optString("reason").take(24)}"
    override fun run(env: ToolEnv, a: JSONObject): String = Browser.askHelp(a.optString("reason"))
}
