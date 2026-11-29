package com.kekestudio.kimchi.tools.aitel

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.AiTel
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/**
 * 도구 `ai_call_now`: 사용자가 이번 말에서 직접 "전화해줘/전화로 물어봐줘"라고 했을 때 카드 없이 바로 AI 전화를 건다.
 * 김치가 먼저 제안하는 전화는 이 도구가 아니라 propose_action type=ai_call 카드(사용자가 눌러야 걸림).
 */
class AiCallNowTool : AgentTool {
    override val name = "ai_call_now"
    override fun schema(): JSONObject = fn(name,
        "사용자가 방금 직접 '○○에 전화해줘/전화로 물어봐줘'라고 했을 때만: 한국AI통신 AI 가 사용자 070 번호로 바로 전화를 건다(카드 없이). " +
            "번호는 사용자가 말했거나 장소 검색으로 찾은 가게 번호. 끝나면 ai_call_result 로 결과 확인. 사용자가 전화를 원하지 않았으면 쓰지 말 것",
        JSONObject().put("number", s("받는 번호")).put("to", s("상대 이름(가게 이름)")).put("goal", s("통화 목표")).put("body", s("물어볼·전할 말")),
        listOf("number", "goal"))
    override fun label(a: JSONObject) = "📞 ${ToolText.t(R.string.t_lb_032)} · ${a.optString("to").ifEmpty { a.optString("number") }}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        if (!AiTel.configured(env.ctx)) return "AI 전화가 연결 안 됨(${AiTel.missing(env.ctx)}). 설정 › AI 전화"
        // 전화·문자·결제는 항상 사용자 허락 뒤에(2026-11-14 사용자 지시): 바로 걸지 않고 전화 카드를 낸다. 카드의 버튼을 눌러야 걸린다
        env.cards.put(JSONObject(a.toString()).put("type", "ai_call"))
        return "전화 카드를 냈음(받는 곳·물어볼 말 표시). 사용자가 카드에서 눌러야 걸린다. 지금은 '카드에서 전화 걸기를 눌러 주세요'라고 한 줄만"
    }
}
