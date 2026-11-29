package com.kekestudio.kimchi.tools.content

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `content_list`: 지금 화면의 글 목록(블로그·카페·인스타·노션)을 뽑는다 */
class ContentListTool : AgentTool {
    override val name = "content_list"
    override fun schema(): JSONObject = fn(name,
        "지금 브라우저 화면의 글 목록 뽑기(블로그·카페 검색 결과, 이웃 새 글, 내 블로그 글 목록, 카페 글 목록, 인스타 게시물, 노션 검색): 제목·요약·글쓴이·시간·사진·주소·공감/댓글 수. 결과는 show_links 카드로",
        JSONObject().put("kind", JSONObject().put("type", "string").put("enum", org.json.JSONArray(listOf("blog", "cafe", "insta", "notion", "any")))
                .put("description", "이 종류 글만(검색 결과에 섞여 있을 때)"))
            .put("max", JSONObject().put("type", "integer").put("description", "최대 개수(기본 15)")),
        emptyList())
    override fun label(a: JSONObject) = "📝 ${ToolText.t(R.string.t_lb_054)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        com.kekestudio.kimchi.Browser.evalJs("(function(){window.scrollBy(0, window.innerHeight*1.5);return 'ok'})()")
        Thread.sleep(800)
        val args = JSONObject().put("max", a.optInt("max", 15).coerceIn(1, 30))
        a.optString("kind").takeIf { it.isNotBlank() && it != "any" }?.let { args.put("kind", it) }
        return ContentJs.call(env.ctx, "content_list.js", args)
    }
}
