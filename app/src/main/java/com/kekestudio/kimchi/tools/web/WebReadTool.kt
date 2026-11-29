package com.kekestudio.kimchi.tools.web

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `web_read` 하나만 한다 */
class WebReadTool : AgentTool {
    override val name = "web_read"
    override fun schema(): JSONObject = fn("web_read", "웹페이지 본문 글자 읽기", JSONObject().put("url", s("https 주소")), listOf("url"))
    override fun label(a: JSONObject): String = "📄 ${a.optString("url").removePrefix("https://").take(40)}"
    override fun run(env: ToolEnv, a: JSONObject): String = run {
        val u = a.optString("url")
        if (!u.startsWith("https://")) "https 주소만 읽을 수 있음" else WebText.fetch(u)
    }
}
