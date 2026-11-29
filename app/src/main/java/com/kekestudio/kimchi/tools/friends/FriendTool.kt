package com.kekestudio.kimchi.tools.friends

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.friends.FriendHub
import com.kekestudio.kimchi.friends.Friends
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `friend`: 친구 김치 목록·초대·묻기(ask)·전해 주기(tell)·대화 기록·공개 범위 */
class FriendTool : AgentTool {
    override val name = "friend"
    override fun schema(): JSONObject = fn(name,
        "👥 친구 김치: list(친구 목록), invite(초대 코드 만들기), accept(code: 받은 초대 코드로 친구 맺기), " +
            "ask(who, text: 친구 김치에게 물어보고 답을 기다림 — 약속 잡기·빈 시간·취향 묻기), tell(who, text: 친구에게 말 전해 주기), " +
            "log(who: 친구 김치와 나눈 대화), rules(공개 범위·비밀 목록 보기), perm(who, cal, mem, fam: 이 친구에게 보여 줄 범위 바꾸기 — cal 은 none(안 보여 줌)·busy(바쁨/한가만)·detail(내용까지), 사용자가 시킬 때만). 약속 잡기는 meet 도구",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("list", "invite", "accept", "ask", "tell", "log", "rules", "perm"))))
            .put("who", s("친구 이름·별명")).put("text", s("묻거나 전할 말")).put("code", s("초대 코드 8자"))
            .put("cal", JSONObject().put("type", "string").put("enum", JSONArray(listOf("none", "busy", "detail")))).put("mem", JSONObject().put("type", "boolean")).put("fam", JSONObject().put("type", "boolean")),
        listOf("action"))
    override fun label(a: JSONObject) = when (a.optString("action")) {
        "ask" -> "🤝 " + ToolText.t(R.string.t_lbm_ask_friend, a.optString("who")); "tell" -> "💌 " + ToolText.t(R.string.t_lbm_tell, a.optString("who")); "invite" -> "👥 " + ToolText.t(R.string.t_lbm_invite)
        "accept" -> "👥 ${ToolText.t(R.string.t_lb_136)}"; else -> "👥 ${ToolText.t(R.string.t_lb_137)}"
    }
    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        return runCatching {
            when (a.optString("action")) {
                "list" -> { val l = Friends.sync(ctx); if (l.isEmpty()) "친구 없음. invite 로 초대 코드를 만들어 친구에게 주거나, 친구 코드로 accept" else l.joinToString("\n") { "· ${it.label}" } }
                "invite" -> { val (code, link) = Friends.invite(ctx); "초대 코드 $code (24시간, 한 번만). 링크 $link → 친구에게 보내고, 친구 김치에서 '초대 코드 $code 로 친구 맺어줘' 하면 됨. 코드를 show_info 로 크게 보여 줄 것" }
                "accept" -> { val f = Friends.accept(ctx, a.optString("code")); FriendHub.schedule(ctx); "${f.label} 님과 친구가 됨" }
                "rules" -> FriendHub.rulesText(ctx) + "\n바꾸기: 🔗 연결 → 👥 친구 화면"
                "ask", "tell", "log", "perm" -> {
                    val f = Friends.find(ctx, a.optString("who")) ?: Friends.sync(ctx).let { Friends.find(ctx, a.optString("who")) }
                        ?: return "그런 친구 없음. 친구 목록: " + Friends.list(ctx).joinToString(", ") { it.label }.ifEmpty { "(없음)" }
                    when (a.optString("action")) {
                        "log" -> FriendHub.logText(ctx, f)
                        "perm" -> { if (a.has("cal") || a.has("mem") || a.has("fam")) com.kekestudio.kimchi.friends.Perm.set(ctx, f.id, a.optString("cal").ifBlank { null },
                                if (a.has("mem")) a.optBoolean("mem") else null, if (a.has("fam")) a.optBoolean("fam") else null)
                            "${f.label} 님 김치에게: " + com.kekestudio.kimchi.friends.Perm.text(com.kekestudio.kimchi.friends.Perm.get(ctx, f.id)) }
                        "tell" -> { FriendHub.tell(ctx, f, a.optString("text")); "${f.label} 님 김치에게 전함" }
                        else -> {
                            val qid = FriendHub.ask(ctx, f, a.optString("text"))
                            // 친구 폰이 켜져 있으면 1분 안에 답이 온다
                            val end = System.currentTimeMillis() + 60_000
                            var ans: String? = null
                            while (System.currentTimeMillis() < end) {
                                Thread.sleep(4000); FriendHub.poll(ctx)
                                ans = FriendHub.answer(qid); if (ans != null) break
                            }
                            ans?.let { "${f.label} 님 김치 답: $it" } ?: "${f.label} 님 김치에게 물어봤음. 친구 폰이 꺼져 있는지 아직 답이 없음 — 답이 오면 대화창에 알려 줌"
                        }
                    }
                }
                else -> "action 확인"
            }
        }.getOrElse { "친구 연결 오류: ${it.message}" }
    }
}
