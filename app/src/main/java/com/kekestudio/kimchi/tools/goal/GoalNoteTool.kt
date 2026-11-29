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

/** 도구 `goal_note` 하나만 한다 */
class GoalNoteTool : AgentTool {
    override val name = "goal_note"
    override fun schema(): JSONObject = fn("goal_note", "장기 목표에 진행 기록 남기기(status: active|done|paused, 바꿀 때만)",
                JSONObject().put("id", s("목표 번호")).put("note", s("한 일·알게 된 것")).put("status", s("바꿀 때만")), listOf("id", "note"))
    override fun label(a: JSONObject): String = "🎯 ${ToolText.t(R.string.t_lb_149)} · ${a.optString("note").take(24)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Goals.note(env.ctx, a.optString("id"), a.optString("note"), a.optString("status").takeIf { it.isNotBlank() })
}
