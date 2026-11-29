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

/** 도구 `browser_read` 하나만 한다 */
class BrowserReadTool : AgentTool {
    override val name = "browser_read"
    override fun schema(): JSONObject = fn("browser_read", "지금 브라우저 페이지 다시 읽기", JSONObject(), emptyList())
    override fun label(a: JSONObject): String = "🌐 ${ToolText.t(R.string.t_lb_081)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Browser.read()
}
