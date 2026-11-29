package com.kekestudio.kimchi.tools.ask

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `ask_choices`: 사용자에게 물을 때는 항상 객관식 버튼으로(질문 하나, 보기 2~6개, 추천 하나) */
class AskChoicesTool : AgentTool {
    override val name = "ask_choices"
    override fun schema(): JSONObject = fn(name,
        "사용자에게 무엇이든 물을 때 반드시 쓰는 객관식 카드. question 하나에 고를 보기 2~6개(짧게, 실제로 고를 수 있는 값: 찾은 병원·가게 이름, 시간, 날짜, 종류 등), 가장 나은 것 recommend 번호. 열린 질문만 글로 쓰지 말 것. 이 도구를 쓴 뒤 답 글은 한 줄로 짧게 하고 사용자가 고를 때까지 다음 일을 하지 않는다",
        JSONObject().put("question", s("묻는 말 한 문장"))
            .put("options", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "보기 2~6개"))
            .put("recommend", JSONObject().put("type", "integer").put("description", "추천 보기 번호(0부터), 없으면 -1")),
        listOf("question", "options"))
    override fun label(a: JSONObject) = "❓ " + a.optString("question").take(24)
    override fun run(env: ToolEnv, a: JSONObject): String {
        val opts = a.optJSONArray("options") ?: JSONArray()
        if (opts.length() < 2) return "보기는 2개 이상"
        val clean = JSONArray(); for (i in 0 until minOf(opts.length(), 6)) clean.put(opts.optString(i).take(60))
        env.cards.put(JSONObject().put("type", "choices").put("question", a.optString("question")).put("options", clean).put("recommend", a.optInt("recommend", -1)))
        return "객관식 카드를 띄웠음. 답 글은 한 줄로 끝내고 사용자가 고를 때까지 기다릴 것"
    }
}
