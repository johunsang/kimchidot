package com.kekestudio.kimchi.tools.aitel

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.AiTel
import com.kekestudio.kimchi.AnswerMode
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `answer_mode`: 응답원 모드 켜기·끄기(못 받은 전화를 070 AI 비서에게 넘기는 착신전환 코드를 다이얼에 채움) */
class AnswerModeTool : AgentTool {
    override val name = "answer_mode"
    override fun schema(): JSONObject = fn(name,
        "응답원 모드: '내가 못 받으면 AI 가 받게 해줘', '응답원 모드 켜/꺼'. on=무응답 20초 뒤 넘기기, busy=통화 중일 때도, off=모든 착신전환 끄기. " +
            "다이얼에 통신사 착신전환 코드를 채우고, 통화 버튼은 사용자가 누른다(회선 설정이라). AI 전화(070)가 연결돼 있어야 함",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("on", "busy", "off")))), listOf("action"))
    override fun label(a: JSONObject) = "🙋 ${ToolText.t(R.string.t_lb_031)} · ${a.optString("action")}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val to = AiTel.fromNumber(env.ctx)
        if (to.isEmpty()) return "AI 전화(070 번호)가 연결 안 됨. 설정 › AI 전화"
        val code = if (a.optString("action") == "off") AnswerMode.off(AnswerMode.carrier(env.ctx)) else AnswerMode.on(to)   // 국내 통신사: *71 + 번호(부가서비스 가입 필요)
        android.os.Handler(android.os.Looper.getMainLooper()).post { AnswerMode.dial(env.ctx, code) }
        return "다이얼에 $code 를 채웠음. 사용자에게 '통화 버튼을 누르면 신청돼요(끄려면 응답원 모드 꺼줘)'라고 안내"
    }
}
