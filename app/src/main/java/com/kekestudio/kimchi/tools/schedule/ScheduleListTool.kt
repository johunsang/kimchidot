package com.kekestudio.kimchi.tools.schedule

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `schedule_list` 하나만 한다 */
class ScheduleListTool : AgentTool {
    override val name = "schedule_list"
    override fun schema(): JSONObject = fn("schedule_list", "예약 작업 목록", JSONObject(), emptyList())
    override fun label(a: JSONObject): String = "⏰ ${ToolText.t(R.string.t_lb_014)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Schedules.listText(env.ctx)
}
