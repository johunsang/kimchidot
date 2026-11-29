package com.kekestudio.kimchi.tools.shopping

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.ShopPrefs
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `shop_profile`: 자주 가는 쇼핑몰 순위 보기·기록하기 */
class ShopProfileTool : AgentTool {
    override val name = "shop_profile"
    override fun schema(): JSONObject = fn(name,
        "자주 가는 쇼핑몰 순위(고른·담은·주문한 기록 + 로그인 여부). market 과 points 를 주면 기록을 더한다(주문 내역을 훑어 센 결과를 넣을 때: 주문 1건=3점)",
        JSONObject().put("market", s("쇼핑몰 이름(기록할 때만)")).put("points", JSONObject().put("type", "integer")), emptyList())
    override fun label(a: JSONObject) = if (a.optString("market").isNotBlank()) "🛍️ ${ToolText.t(R.string.t_lb_018)} · ${a.optString("market")}" else "🛍️ ${ToolText.t(R.string.t_lb_019)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val m = a.optString("market")
        if (m.isNotBlank()) ShopPrefs.bump(env.ctx, m, a.optInt("points", 1).coerceIn(1, 50))
        return ShopPrefs.profileText(env.ctx)
    }
}
