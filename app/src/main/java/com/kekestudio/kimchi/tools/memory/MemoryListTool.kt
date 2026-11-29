package com.kekestudio.kimchi.tools.memory

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `memory_list` 하나만 한다 */
class MemoryListTool : AgentTool {
    override val name = "memory_list"
    override fun schema(): JSONObject = fn("memory_list", "사용자에 대해 기억하는 사실 목록", JSONObject(), emptyList())
    override fun label(a: JSONObject): String = "🧠 ${ToolText.t(R.string.t_lb_023)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        env.store.memories().joinToString("\n").ifEmpty { "(없음)" }
}
