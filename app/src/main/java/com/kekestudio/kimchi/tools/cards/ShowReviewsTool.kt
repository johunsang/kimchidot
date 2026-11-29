package com.kekestudio.kimchi.tools.cards

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `show_reviews` 하나만 한다 */
class ShowReviewsTool : AgentTool {
    override val name = "show_reviews"
    override fun schema(): JSONObject = fn("show_reviews", "리뷰 초안 카드 보여 주기. 사용자가 준 별점·느낌으로만 쓴 초안이어야 한다(지어내지 않음). 사용자가 '올리기'를 누르면 그 리뷰만 올릴 수 있다",
                JSONObject().put("items", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties", JSONObject()
                    .put("site", s("쿠팡·네이버")).put("product", s("상품명")).put("rating", JSONObject().put("type", "integer"))
                    .put("text", s("리뷰 초안")).put("url", s("리뷰 쓰는 화면 주소")).put("image", s("상품 사진"))))), listOf("items"))
    override fun label(a: JSONObject): String = "✍️ ${ToolText.t(R.string.t_lb_046)} · ${ToolText.t(R.string.t_n_items, a.optJSONArray("items")?.length() ?: 0)}"
    override fun run(env: ToolEnv, a: JSONObject): String = run {
        val items = a.optJSONArray("items") ?: JSONArray()
        if (items.length() == 0) "초안이 없음" else { env.cards.put(JSONObject().put("type", "reviews").put("items", items)); "리뷰 초안 카드를 보여 줬음(올리기는 사용자가 누름)" }
    }
}
