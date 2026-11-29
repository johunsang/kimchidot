package com.kekestudio.kimchi.tools.kakao

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Messengers
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 도구 `kakao_read`: 폰에 온 카톡 알림을 방별로 묶어 읽기(요약용). 답장은 messenger_reply 카드 */
class KakaoReadTool : AgentTool {
    override val name = "kakao_read"
    override fun schema(): JSONObject = fn(name,
        "💛 카톡 알림 읽기(김치 알림 연결 뒤에 온 것, 폰 안에서만): 방별로 묶어 메시지 수·사람·최근 메시지. query 로 방 이름·사람·글자 찾기, hours 로 기간(기본 24). " +
            "'단톡방 뭐래?'면 방마다 2~3줄로 요약해 show_info 카드. 답장은 propose_action type=messenger_reply(app=카톡, to=방 이름 그대로, body) 카드로만 — '답장 가능'인 방에만, 보내기는 사용자가 누름",
        JSONObject().put("query", s("방 이름·사람·글자(비우면 전부)")).put("hours", JSONObject().put("type", "integer")),
        emptyList())
    override fun label(a: JSONObject) = "💛 ${ToolText.t(R.string.t_lb_150)}${a.optString("query").let { if (it.isBlank()) "" else " · $it" }}"

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        if (!Messengers.enabled(ctx)) return "알림 읽기 연결이 꺼져 있음. 사용자에게 🔗 연결 → 메신저에서 '김치' 알림 접근을 켜 달라고 할 것"
        val hours = a.optInt("hours", 24).coerceIn(1, 24 * 14)
        val rooms = KakaoRooms.group(Messengers.log(ctx), System.currentTimeMillis() - hours * 3_600_000L, a.optString("query"))
        if (rooms.isEmpty()) return "(최근 ${hours}시간 카톡 알림 없음 — 김치 연결 뒤, 알림이 켜진 방만 보여요)"
        val rows = JSONArray()
        for (room in rooms.take(12)) rows.put(JSONObject()
            .put("label", room.name)
            .put("value", room.recent.lastOrNull()?.optString("text").orEmpty().take(100)))
        env.cards.put(JSONObject().put("type", "info").put("icon", "💬")
            .put("title", ToolText.t(R.string.kakao_recent)).put("rows", rows))
        val f = SimpleDateFormat("MM-dd HH:mm", Locale.KOREA)
        return rooms.take(12).joinToString("\n") { r ->
            "[${r.name}] ${if (KakaoRooms.isGroup(r)) "단톡" else "1:1"} · ${r.count}개 · 마지막 ${f.format(Date(r.lastAt))}" +
                (if (Messengers.canReply("카톡", r.name)) " · 답장 가능" else "") + "\n" +
                r.recent.joinToString("\n") { "  ${it.optString("from")}: ${it.optString("text").take(200)}" }
        }
    }
}
