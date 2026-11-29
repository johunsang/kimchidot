package com.kekestudio.kimchi.tools.aitel

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.AiCallRecord
import com.kekestudio.kimchi.AiTel
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `ai_call_result`: 한국AI통신 AI 전화의 상태·요약·받아쓰기 조회(읽기만, 발신은 propose_action ai_call 카드) */
class AiCallResultTool : AgentTool {
    override val name = "ai_call_result"
    override fun schema(): JSONObject = fn(name,
        "AI 전화(한국AI통신) 결과 보기: 김치가 건 전화와 070 으로 걸려 와 AI 비서가 받은 전화 모두. 상태·요약·받아쓰기. call_id 를 비우면 가장 최근 통화. list=yes 면 최근 통화 목록(받은 전화 포함). " +
            "전화를 새로 걸 때는 이 도구가 아니라 propose_action(type=ai_call) 카드",
        JSONObject().put("call_id", s("통화 ID(비우면 최근 통화)")).put("list", s("yes 면 최근 통화 목록")), listOf())
    override fun label(a: JSONObject) = "📞 ${ToolText.t(R.string.t_lb_030)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        if (!AiTel.configured(ctx)) return "AI 전화가 아직 연결 안 됨(${AiTel.missing(ctx)}). 사용자에게 설정 › AI 전화(한국AI통신)에서 키를 넣으라고 안내"
        val list = a.optString("list") == "yes"
        val id = if (!list && a.optString("call_id").isNotBlank()) a.getString("call_id") else {
            val recent = runCatching { AiTel.recentCalls(ctx, 10) }
            if (list) {
                val calls = recent.getOrElse { return "최근 AI 통화를 불러오지 못했어요. 잠시 뒤 다시 확인해 주세요." }
                if (calls.length() == 0) return "AI 전화 기록 없음"
                return (0 until calls.length()).joinToString("\n") { i ->
                    val call = calls.getJSONObject(i)
                    AiCallRecord.label(call) + " · id=" + call.optString("callId")
                }
            }
            val latest = recent.getOrElse { return "최근 AI 통화를 불러오지 못했어요. 잠시 뒤 다시 확인해 주세요." }
            latest.optJSONObject(0)?.optString("callId").orEmpty()
        }
        if (id.isEmpty()) return "조회할 통화가 없음"
        return runCatching { AiTel.report(ctx, id) }.getOrElse { "조회 실패: ${it.message}" }
    }
}
