package com.kekestudio.kimchi.tools.messenger

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Messengers
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `messenger_read`: 슬랙·디스코드·왓츠앱에서 온 메시지(폰 알림으로 받은 것) 읽기 */
class MessengerReadTool : AgentTool {
    override val name = "messenger_read"
    override fun schema(): JSONObject = fn(name,
        "슬랙·디스코드·왓츠앱·인스타 DM·스레드에서 온 최근 메시지 읽기(폰 알림으로 받은 것, 김치 연결 뒤부터). app 으로 거르기(슬랙|디스코드|왓츠앱|인스타|스레드), query 로 대화방·사람·글자 찾기. " +
            "답장은 propose_action type=messenger_reply(app, to=대화 이름 그대로, body) 카드로만, '답장 가능'인 대화에만",
        JSONObject().put("app", s("슬랙|디스코드|왓츠앱|인스타|스레드 (비우면 전부)")).put("query", s("대화방·사람·글자")).put("n", JSONObject().put("type", "integer")),
        emptyList())
    override fun label(a: JSONObject) = "💬 ${ToolText.t(R.string.t_lb_093)}${a.optString("app").let { if (it.isBlank()) "" else " · $it" }}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Messengers.recent(env.ctx, a.optString("app"), a.optString("query"), a.optInt("n", 30).coerceIn(1, 80))
}
