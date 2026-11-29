package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.phone.PhoneInfo
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import org.json.JSONObject

/** 도구 `flashlight`: 손전등 켜기·끄기 */
class FlashlightTool : AgentTool {
    override val name = "flashlight"
    override fun schema(): JSONObject = fn(name, "🔦 손전등(카메라 플래시) 켜기·끄기",
        JSONObject().put("on", PhoneToolKit.b("true=켜기, false=끄기")), listOf("on"))
    override fun label(a: JSONObject) = if (a.optBoolean("on", true)) "🔦 ${ToolText.t(R.string.t_lb_121)}" else "🔦 ${ToolText.t(R.string.t_lb_122)}"
    override fun run(env: ToolEnv, a: JSONObject): String = PhoneInfo.torch(env.ctx, a.optBoolean("on", true))
}
