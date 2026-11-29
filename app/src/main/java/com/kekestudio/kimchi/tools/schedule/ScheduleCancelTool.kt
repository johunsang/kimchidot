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

/** 도구 `schedule_cancel` 하나만 한다 */
class ScheduleCancelTool : AgentTool {
    override val name = "schedule_cancel"
    override fun schema(): JSONObject = fn("schedule_cancel", "예약 작업 지우기", JSONObject().put("id", s("schedule_list 의 [번호]")), listOf("id"))
    override fun label(a: JSONObject): String = "⏰ ${ToolText.t(R.string.t_lb_012)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Schedules.cancel(env.ctx, a.optString("id"))
}
