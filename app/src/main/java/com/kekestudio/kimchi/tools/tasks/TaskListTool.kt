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

/** 도구 `task_list` 하나만 한다 */
class TaskListTool : AgentTool {
    override val name = "task_list"
    override fun schema(): JSONObject = fn("task_list", "할 일 목록", JSONObject(), emptyList())
    override fun label(a: JSONObject): String = "✅ ${ToolText.t(R.string.t_lb_017)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        env.store.tasks().joinToString("\n") { "${if (it.done) "[x]" else "[ ]"} ${it.text} ${it.due}" }.ifEmpty { "(없음)" }
}
