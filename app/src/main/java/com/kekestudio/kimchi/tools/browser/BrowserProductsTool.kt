package com.kekestudio.kimchi.tools.browser

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `browser_products` 하나만 한다 */
class BrowserProductsTool : AgentTool {
    override val name = "browser_products"
    override fun schema(): JSONObject = fn("browser_products", "지금 브라우저의 쇼핑 검색 결과에서 상품 목록(이름·가격·원래가격·할인·배송 배지·도착·별점·리뷰수·사진·링크·광고 여부)을 JSON 으로 뽑기",
                JSONObject(), emptyList())
    override fun label(a: JSONObject): String = "🛍️ ${ToolText.t(R.string.t_lb_084)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Browser.products()
}
