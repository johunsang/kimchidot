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

/** 도구 `browser_back` 하나만 한다 */
class BrowserBackTool : AgentTool {
    override val name = "browser_back"
    override fun schema(): JSONObject = fn("browser_back", "뒤로 가기", JSONObject(), emptyList())
    override fun label(a: JSONObject): String = "🌐 ${ToolText.t(R.string.t_lb_085)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Browser.back()
}
