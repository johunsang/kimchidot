package com.kekestudio.kimchi.tools.goal

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `goal_add` 하나만 한다 */
class GoalAddTool : AgentTool {
    override val name = "goal_add"
    override fun schema(): JSONObject = fn("goal_add", "장기 목표 등록: 김치가 every_hours 마다 스스로 기록을 읽고 다음 걸음을 진행·기록하고 의미 있는 변화만 알림",
                JSONObject().put("title", s("목표 한 줄(예: 생수 2L 24개 1만원 이하로 사기)")).put("detail", s("조건·기한·선호 등 자세히"))
                    .put("every_hours", JSONObject().put("type", "integer")), listOf("title"))
    override fun label(a: JSONObject): String = "🎯 ${ToolText.t(R.string.t_lb_147)} · ${a.optString("title").take(20)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Goals.add(env.ctx, a.optString("title"), a.optString("detail"), a.optInt("every_hours", 24).takeIf { it > 0 } ?: 24)
}
