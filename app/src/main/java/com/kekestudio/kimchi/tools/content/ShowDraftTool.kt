package com.kekestudio.kimchi.tools.content

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `show_draft`: 블로그·카페·인스타·노션 글, 댓글·DM 답장 초안 카드(고칠 수 있음, 올리기는 사용자가 누름) */
class ShowDraftTool : AgentTool {
    override val name = "show_draft"
    override fun schema(): JSONObject = fn(name,
        "글 초안 카드 보여 주기(블로그·카페 글, 인스타 게시물, 노션 정리, 댓글·DM 답장). 사용자가 카드에서 고치고 '올리기'(블로그·카페는 '임시저장'도)를 눌러야만 올릴 수 있다. " +
            "본문은 ## 소제목, - 목록, 빈 줄 문단. 사실은 조사한 것만, 후기·느낌은 사용자가 준 말로만(지어내지 않음)",
        JSONObject()
            .put("platform", JSONObject().put("type", "string").put("enum", JSONArray(listOf("blog", "cafe", "instagram", "threads", "notion", "comment", "dm"))))
            .put("title", s("제목(인스타·댓글·DM은 비워도 됨)"))
            .put("body", s("본문"))
            .put("tags", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "해시태그"))
            .put("photos", JSONObject().put("type", "integer").put("description", "넣을 첨부 사진 수"))
            .put("target", s("올릴 곳(블로그 아이디·카페 이름과 게시판·노션 페이지 주소·답장할 사람)"))
            .put("url", s("올리는 화면 주소(있으면)"))
            .put("sources", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "조사한 출처 주소")),
        listOf("platform", "body"))
    override fun label(a: JSONObject) = "✍️ ${ToolText.t(R.string.t_lb_058)} · ${a.optString("title").ifBlank { a.optString("body") }.take(20)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        if (a.optString("body").isBlank()) return "본문이 없음"
        val n = Attachments.count()
        val card = JSONObject(a.toString()).put("type", "draft")
        if (a.optInt("photos") > 0 && (n ?: 0) > 0) card.put("photos", minOf(a.optInt("photos"), n ?: 0))
        env.cards.put(card)
        return "초안 카드를 보여 줬음. 사용자가 '올리기'/'임시저장'을 누르면 대화에 내용이 온다(그 전에는 올리지 않음). 사진: ${Attachments.status()}"
    }
}
