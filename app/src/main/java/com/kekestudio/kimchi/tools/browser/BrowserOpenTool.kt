package com.kekestudio.kimchi.tools.browser

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `browser_open` 하나만 한다 */
class BrowserOpenTool : AgentTool {
    override val name = "browser_open"
    override fun schema(): JSONObject = fn("browser_open", "앱 안 브라우저로 주소 열기(네이버·쿠팡 등, 사용자가 로그인해 둔 상태 그대로). 페이지 글자와 누를 수 있는 요소 목록을 돌려줌. " +
            "탭을 여러 개 쓸 수 있다: tab=new 는 지금 화면을 그대로 두고 새 탭에서 연다(여러 곳 비교, 하던 화면으로 돌아와야 할 때), tab=번호 는 그 탭으로 바꾼다(url 을 비우면 바꾸기만), tab=close 는 지금 탭을 닫는다",
                JSONObject().put("url", s("https 주소")).put("tab", s("new | close | 탭 번호(1부터). 비우면 지금 탭")), emptyList())
    override fun label(a: JSONObject): String = "🌐 " + (a.optString("tab").takeIf { it.isNotBlank() }?.let { "탭 $it " } ?: "") + a.optString("url").removePrefix("https://").take(40)
    override fun run(env: ToolEnv, a: JSONObject): String {
        val t = a.optString("tab").trim(); val url = a.optString("url").trim()
        if (t.isNotEmpty()) Browser.tab(t)?.let { return it }
        return if (url.isEmpty()) (if (t.isEmpty()) "url 이 필요함" else Browser.read()) else Browser.open(url)
    }
}
