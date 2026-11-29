package com.kekestudio.kimchi.tools.routine

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Routines
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `routine_save`: 자주 하는 부탁을 이름 붙여 버튼·시각으로 */
class RoutineSaveTool : AgentTool {
    override val name = "routine_save"
    override fun schema(): JSONObject = fn(name,
        "🔁 루틴 만들기·고치기: 자주 하는 부탁 묶음에 이름을 붙인다. 홈 화면 위젯·대화의 버튼으로 누르거나, time 을 주면 그 시각(days 요일)에 저절로 돌고 결과를 알림. " +
            "예: name=퇴근, prompt='집 근처 마트 할인 행사 찾고 내일 날씨 알려줘', time=18:30, days=평일",
        JSONObject().put("name", s("짧은 이름(퇴근·출근·주말 장보기)")).put("prompt", s("그때 할 부탁 전부"))
            .put("time", s("HH:mm, 버튼으로만이면 빈칸")).put("days", s("매일|평일|주말|월수금 …, 빈칸=매일")),
        listOf("name", "prompt"))
    override fun label(a: JSONObject) = "🔁 ${ToolText.t(R.string.t_lb_037)} · ${a.optString("name")}"
    override fun run(env: ToolEnv, a: JSONObject) = Routines.save(env.ctx, a.optString("name"), a.optString("prompt"), a.optString("time"), a.optString("days"))
}

class RoutineListTool : AgentTool {
    override val name = "routine_list"
    override fun schema(): JSONObject = fn(name, "🔁 루틴 목록", JSONObject(), listOf())
    override fun label(a: JSONObject) = "🔁 ${ToolText.t(R.string.t_lb_038)}"
    override fun run(env: ToolEnv, a: JSONObject) = Routines.listText(env.ctx)
}

/** 도구 `routine_run`: 루틴 부탁을 꺼내 지금 바로 처리하게 한다 */
class RoutineRunTool : AgentTool {
    override val name = "routine_run"
    override fun schema(): JSONObject = fn(name, "🔁 루틴 지금 실행: 이름으로 루틴의 부탁을 꺼낸다. 돌려받은 부탁을 바로 이어서 처리할 것",
        JSONObject().put("name", s("루틴 이름")), listOf("name"))
    override fun label(a: JSONObject) = "🔁 ${ToolText.t(R.string.t_lb_039)} · ${a.optString("name")}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val o = Routines.find(env.ctx, a.optString("name")) ?: return "그런 루틴이 없음. 목록: " + Routines.listText(env.ctx)
        return "루틴 '${o.optString("name")}' 의 부탁을 지금 처리할 것: ${o.optString("prompt")}"
    }
}

class RoutineDeleteTool : AgentTool {
    override val name = "routine_delete"
    override fun schema(): JSONObject = fn(name, "🔁 루틴 지우기", JSONObject().put("name", s("루틴 이름")), listOf("name"))
    override fun label(a: JSONObject) = "🔁 ${ToolText.t(R.string.t_lb_040)} · ${a.optString("name")}"
    override fun run(env: ToolEnv, a: JSONObject) = Routines.delete(env.ctx, a.optString("name"))
}
