package com.kekestudio.kimchi.tools.tasks

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `task_add` 하나만 한다 */
class TaskAddTool : AgentTool {
    override val name = "task_add"
    override fun schema(): JSONObject = fn("task_add", "할 일 추가", JSONObject().put("text", s("할 일")).put("due", s("yyyy-MM-dd 또는 빈칸")), listOf("text"))
    override fun label(a: JSONObject): String = "✅ ${ToolText.t(R.string.t_lb_015)} · ${a.optString("text")}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        env.store.addTask(a.optString("text"), a.optString("due"))
        return "추가함"
    }
}
