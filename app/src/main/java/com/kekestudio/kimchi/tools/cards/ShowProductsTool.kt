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

/** 도구 `show_products` 하나만 한다 */
class ShowProductsTool : AgentTool {
    override val name = "show_products"
    override fun schema(): JSONObject = fn("show_products", "사용자에게 상품을 예쁜 객관식 카드로 보여 주기(3~5개). browser_products 결과의 값을 그대로 옮겨 넣는다. 사용자가 하나를 고르면 그 번호로 대화가 이어진다",
                JSONObject().put("title", s("카드 제목(예: 강아지 간식 · 싼 순)"))
                    .put("items", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties", JSONObject()
                        .put("title", s("상품명")).put("price", JSONObject().put("type", "integer")).put("original", JSONObject().put("type", "integer"))
                        .put("discount", s("할인율 숫자")).put("badges", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")))
                        .put("rating", s("별점")).put("reviews", s("리뷰 수")).put("arrive", s("도착 안내")).put("image", s("사진 주소"))
                        .put("url", s("상품 주소")).put("source", s("쿠팡·네이버 등")).put("note", s("한 줄 추천 이유(짧게)"))))),
                listOf("items"))
    override fun label(a: JSONObject): String = "🛒 ${ToolText.t(R.string.t_lb_041)} · ${ToolText.t(R.string.t_n_items, a.optJSONArray("items")?.length() ?: 0)}"
    override fun run(env: ToolEnv, a: JSONObject): String = run {
        val items = a.optJSONArray("items") ?: JSONArray()
        if (items.length() == 0) "상품이 없음" else {
        for (i in 0 until items.length()) items.optJSONObject(i)?.let { ProductImages.fill(it) }
        runCatching { Browser.completeProductImages(items) }
        // 앞서 search_all_malls 가 띄운 카드가 있으면 이 카드로 바꾼다(카드 두 장 겹치지 않게)
        for (i in env.cards.length() - 1 downTo 0) if (env.cards.optJSONObject(i)?.optString("type") == "products") env.cards.remove(i)
        env.cards.put(JSONObject().put("type", "products").put("title", a.optString("title")).put("items", items))
        "상품 카드를 보여 줬음(사용자가 고르면 그 번호로 이어짐)"
        }
    }
}
