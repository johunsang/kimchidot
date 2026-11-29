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

/** 도구 `browser_scroll` 하나만 한다 */
class BrowserScrollTool : AgentTool {
    override val name = "browser_scroll"
    override fun schema(): JSONObject = fn("browser_scroll", "아래로 스크롤하고 다시 읽기", JSONObject(), emptyList())
    override fun label(a: JSONObject): String = "🌐 ${ToolText.t(R.string.t_lb_082)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Browser.scroll()
}
