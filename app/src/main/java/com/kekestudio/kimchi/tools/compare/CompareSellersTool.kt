package com.kekestudio.kimchi.tools.compare

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import org.json.JSONObject

/** 도구 `compare_sellers`: 가격비교 상품 화면에서 판매처별 가격만 뽑는다 */
class CompareSellersTool : AgentTool {
    override val name = "compare_sellers"
    override fun schema(): JSONObject = fn(name,
        "지금 열린 다나와·에누리 상품 화면에서 판매처별 가격(쇼핑몰·가격·배송비·합계·구매 링크)을 합계 싼 순으로 뽑기",
        JSONObject(), emptyList())
    override fun label(a: JSONObject) = "💰 ${ToolText.t(R.string.t_lb_098)}"
    override fun run(env: ToolEnv, a: JSONObject): String = Browser.sellers()
}
