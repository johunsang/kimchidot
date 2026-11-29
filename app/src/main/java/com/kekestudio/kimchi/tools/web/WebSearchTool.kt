package com.kekestudio.kimchi.tools.web

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** 도구 `web_search` 하나만 한다 */
class WebSearchTool : AgentTool {
    override val name = "web_search"
    override fun schema(): JSONObject = fn("web_search", "네이버 검색 결과 글자(가게 번호·영업시간·정보 찾기)",
                JSONObject().put("query", s("검색어")), listOf("query"))
    override fun label(a: JSONObject): String = "🔎 ${a.optString("query")}"
    override fun run(env: ToolEnv, a: JSONObject): String = run {
        val q = a.optString("query")
        val news = q.contains("뉴스") || q.contains("속보") || q.contains("기사")
        val url = if (news) "https://m.search.naver.com/search.naver?where=m_news&sort=1&query=" + URLEncoder.encode(q, "UTF-8")
        else "https://m.search.naver.com/search.naver?query=" + URLEncoder.encode(q, "UTF-8")
        WebText.fetch(url, mainOnly = true)
    }
}
