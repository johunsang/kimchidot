package com.kekestudio.kimchi.tools.place

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `where_am_i` 하나만 한다 */
class WhereAmITool : AgentTool {
    override val name = "where_am_i"
    override fun schema(): JSONObject = fn("where_am_i", "지금 내 위치(대략)", JSONObject(), emptyList())
    override fun label(a: JSONObject): String = "📍 ${ToolText.t(R.string.t_lb_070)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Device.whereAmI(env.ctx)
}
