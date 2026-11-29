package com.kekestudio.kimchi.tools.price

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `price_watch_list` 하나만 한다 */
class PriceWatchListTool : AgentTool {
    override val name = "price_watch_list"
    override fun schema(): JSONObject = fn("price_watch_list", "가격 알림 목록", JSONObject(), emptyList())
    override fun label(a: JSONObject): String = "🔔 ${ToolText.t(R.string.t_lb_091)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        PriceWatch.listText(env.ctx)
}
