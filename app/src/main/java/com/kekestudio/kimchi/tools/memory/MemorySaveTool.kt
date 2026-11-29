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

/** 도구 `memory_save` 하나만 한다 */
class MemorySaveTool : AgentTool {
    override val name = "memory_save"
    override fun schema(): JSONObject = fn("memory_save", "사용자에 대한 오래 쓸 사실을 저장(취향·가족·주소·알레르기 등)",
                JSONObject().put("fact", s("한 문장")), listOf("fact"))
    override fun label(a: JSONObject): String = "🧠 ${ToolText.t(R.string.t_lb_024)} · ${a.optString("fact")}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        env.store.remember(a.optString("fact"))
        return "저장함"
    }
}
