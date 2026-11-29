package com.kekestudio.kimchi.tools.delivery

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `show_deliveries`: 배송 카드만 보여 준다 */
class ShowDeliveriesTool : AgentTool {
    override val name = "show_deliveries"
    override fun schema(): JSONObject = fn(name,
        "배송 카드 보여 주기(도착 예정이 가까운 순). delivery_orders·택배 문자에서 읽은 값을 옮긴다",
        JSONObject().put("title", s("카드 제목(예: 오는 중인 택배)"))
            .put("items", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties", JSONObject()
                .put("title", s("상품명")).put("source", s("쿠팡·네이버·택배사")).put("status", s("배송중·배송완료 등"))
                .put("date", s("도착(예정)일")).put("arrive", s("도착 안내 원문")).put("image", s("사진")).put("track", s("배송조회 주소")).put("url", s("주문 주소"))))),
        listOf("items"))
    override fun label(a: JSONObject) = "📦 ${ToolText.t(R.string.t_lb_125)} · ${ToolText.t(R.string.t_n_items, a.optJSONArray("items")?.length() ?: 0)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val items = a.optJSONArray("items") ?: JSONArray()
        if (items.length() == 0) return "배송 정보가 없음"
        env.cards.put(JSONObject().put("type", "deliveries").put("title", a.optString("title")).put("items", items))
        return "배송 카드를 보여 줬음"
    }
}
