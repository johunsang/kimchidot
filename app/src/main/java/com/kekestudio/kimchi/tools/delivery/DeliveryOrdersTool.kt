package com.kekestudio.kimchi.tools.delivery

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import org.json.JSONObject

/** 도구 `delivery_orders`: 지금 열린 주문목록 화면에서 주문·배송 상태만 뽑는다 */
class DeliveryOrdersTool : AgentTool {
    override val name = "delivery_orders"
    override fun schema(): JSONObject = fn(name,
        "지금 브라우저에 열린 주문목록(쿠팡 https://mc.coupang.com/ssr/mobile/order/list · 네이버페이 https://m.pay.naver.com/o/home · 알리 https://ko.aliexpress.com/p/order/index.html · 테무 https://www.temu.com/kr/bgt_orders.html)에서 주문별 상품·상태·도착 예정·배송조회 주소를 JSON 으로 뽑기",
        JSONObject(), emptyList())
    override fun label(a: JSONObject) = "📦 ${ToolText.t(R.string.t_lb_126)}"
    override fun run(env: ToolEnv, a: JSONObject): String = Browser.orders()
}
