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

/** 도구 `goal_list` 하나만 한다 */
class GoalListTool : AgentTool {
    override val name = "goal_list"
    override fun schema(): JSONObject = fn("goal_list", "장기 목표 목록과 최근 기록", JSONObject(), emptyList())
    override fun label(a: JSONObject): String = "🎯 ${ToolText.t(R.string.t_lb_148)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Goals.listText(env.ctx)
}
