package com.kekestudio.kimchi.tools.content

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `content_read`: 글 하나(블로그·카페 글, 인스타 게시물, 기사)를 읽는다 */
class ContentReadTool : AgentTool {
    override val name = "content_read"
    override fun schema(): JSONObject = fn(name,
        "글 하나 읽기: url 을 열고(없으면 지금 화면) 제목·글쓴이·날짜·본문(## 소제목, [사진] 표시)·사진·태그·공감/댓글 수·댓글을 뽑는다. 조사·요약·답장 초안용",
        JSONObject().put("url", s("열 글 주소(없으면 지금 화면)")).put("max", JSONObject().put("type", "integer").put("description", "본문 최대 글자(기본 5000)")),
        emptyList())
    override fun label(a: JSONObject) = "📖 ${ToolText.t(R.string.t_lb_057)} · ${a.optString("url").removePrefix("https://").take(30)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        a.optString("url").takeIf { it.startsWith("http") }?.let { Browser.open(it) }
        Thread.sleep(700)
        return ContentJs.call(env.ctx, "content_read.js", JSONObject().put("max", a.optInt("max", 5000).coerceIn(500, 12000)))
    }
}
