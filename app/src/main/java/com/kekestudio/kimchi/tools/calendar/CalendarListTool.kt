package com.kekestudio.kimchi.tools.calendar

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `calendar_list` 하나만 한다 */
class CalendarListTool : AgentTool {
    override val name = "calendar_list"
    override fun schema(): JSONObject = fn("calendar_list", "폰 캘린더 일정 보기(오늘부터 days 일)",
                JSONObject().put("days", JSONObject().put("type", "integer")), emptyList())
    override fun label(a: JSONObject): String = "📅 ${ToolText.t(R.string.t_lb_021)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Device.events(env.ctx, a.optInt("days", 7))
}
