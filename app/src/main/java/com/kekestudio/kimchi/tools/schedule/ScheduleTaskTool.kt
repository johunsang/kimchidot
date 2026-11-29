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

/** 도구 `schedule_task` 하나만 한다 */
class ScheduleTaskTool : AgentTool {
    override val name = "schedule_task"
    override fun schema(): JSONObject = fn("schedule_task", "예약·반복 작업 만들기: 정한 시각에 김치가 prompt 를 스스로 실행하고 결과를 알림으로 보냄",
                JSONObject().put("prompt", s("그때 할 일(예: 쿠팡 휴지 30롤 최저가 확인해서 알려줘)"))
                    .put("at", s("yyyy-MM-dd HH:mm 또는 HH:mm"))
                    .put("repeat", JSONObject().put("type", "string").put("enum", JSONArray(listOf("none", "hourly", "daily", "weekly")))),
                listOf("prompt", "at", "repeat"))
    override fun label(a: JSONObject): String = "⏰ ${ToolText.t(R.string.t_lb_013)} · ${a.optString("at")} ${a.optString("repeat")}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Schedules.add(env.ctx, a.optString("prompt"), a.optString("at"), a.optString("repeat", "none"))
}
