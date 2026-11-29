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

/** 도구 `task_done` 하나만 한다 */
class TaskDoneTool : AgentTool {
    override val name = "task_done"
    override fun schema(): JSONObject = fn("task_done", "할 일 완료 표시", JSONObject().put("text", s("할 일 글자 일부")), listOf("text"))
    override fun label(a: JSONObject): String = "✅ ${ToolText.t(R.string.t_lb_016)} · ${a.optString("text")}"
    override fun run(env: ToolEnv, a: JSONObject): String = run {
        val q = a.optString("text"); var hit = false
        env.store.saveTasks(env.store.tasks().map { if (!hit && it.text.contains(q)) { hit = true; it.copy(done = true) } else it })
        if (hit) "완료 표시함" else "그런 할 일이 없음"
    }
}
