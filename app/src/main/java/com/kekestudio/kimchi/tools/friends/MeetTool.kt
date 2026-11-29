package com.kekestudio.kimchi.tools.friends

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.friends.FriendHub
import com.kekestudio.kimchi.friends.Friends
import com.kekestudio.kimchi.friends.Meet
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `meet`: 약속 확정까지(김치끼리 빈 시간 맞춰 후보 2~3개 → 친구가 고르면 양쪽 캘린더) */
class MeetTool : AgentTool {
    override val name = "meet"
    private val int = JSONObject().put("type", "integer")
    override fun schema(): JSONObject = fn(name,
        "📅 약속 확정까지: start(who, title, minutes, from, to, day_start, day_end, place: 친구 김치와 바쁜 시간만 주고받아 둘 다 비는 후보 2~3개를 친구에게 보냄 → 친구가 고르면 양쪽 캘린더에 자동 등록), " +
            "choose(who, n: 친구가 보낸 후보 중 n번으로 확정, 0 이면 다 안 됨 — 사용자가 직접 고른 번호만), list(진행 중·확정된 약속). " +
            "from/to 는 'yyyy-MM-dd' 또는 'yyyy-MM-dd HH:mm'(없으면 지금부터 7일), day_start/day_end 는 시(저녁이면 18~22, 점심이면 11~14)",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("start", "choose", "list"))))
            .put("who", s("친구 이름")).put("title", s("약속 이름(예: 저녁 식사)")).put("minutes", int).put("from", s("시작 날짜")).put("to", s("끝 날짜"))
            .put("day_start", int).put("day_end", int).put("place", s("장소(선택)")).put("n", int),
        listOf("action"))
    override fun label(a: JSONObject) = when (a.optString("action")) {
        "start" -> "📅 " + ToolText.t(R.string.t_lbm_meet, a.optString("who")); "choose" -> "📅 " + ToolText.t(R.string.t_lbm_meet_pick, a.optInt("n")); else -> "📅 " + ToolText.t(R.string.t_lbm_meet_list) }
    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        return runCatching {
            if (a.optString("action") == "list") return Meet.listText(ctx)
            val f = Friends.find(ctx, a.optString("who")) ?: Friends.sync(ctx).let { Friends.find(ctx, a.optString("who")) }
            if (a.optString("action") == "choose") {
                val o = Meet.latestOffer(ctx, f?.id) ?: return "받은 약속 후보가 없음"
                val ff = f ?: Friends.list(ctx).firstOrNull { it.id == o.optString("fid") } ?: return "그 친구가 없음"
                return Meet.choose(ctx, ff, o.optString("mid"), a.optInt("n", 1))
            }
            f ?: return "그런 친구 없음. 친구 목록: " + Friends.list(ctx).joinToString(", ") { it.label }.ifEmpty { "(없음)" }
            val now = System.currentTimeMillis()
            val from = Meet.parseTime(a.optString("from")) ?: now
            val to = Meet.parseTime(a.optString("to"))?.let { if (a.optString("to").trim().length <= 10) it + 86_400_000L else it } ?: (from + 7 * 86_400_000L)
            val mid = Meet.start(ctx, f, a.optString("title"), a.optInt("minutes", 60).takeIf { it > 0 } ?: 60, from, to,
                a.optInt("day_start", 10), a.optInt("day_end", 21).takeIf { it > 0 } ?: 21, a.optString("place"))
            // 친구 폰이 켜져 있으면 금방 답이 온다
            val end = System.currentTimeMillis() + 45_000
            while (System.currentTimeMillis() < end) {
                Thread.sleep(3000); FriendHub.poll(ctx)
                val o = Meet.get(ctx, mid) ?: break
                when (o.optString("state")) {
                    "offered" -> return "${f.label} 님 김치에게 후보를 보냄:\n" + Meet.slotsOf(o.optJSONArray("slots")).mapIndexed { i, s -> "${i + 1}) ${Meet.label(s)}" }.joinToString("\n") +
                        "\n${f.label} 님이 고르면 양쪽 캘린더에 자동으로 들어감(결과는 대화창에 알려 줌)"
                    "refused" -> return "${f.label} 님은 일정을 공개하지 않음 → 직접 시간을 물어보라고 안내"
                    "none" -> return "그 기간엔 둘 다 비는 시간이 없음 → 기간이나 시간대를 넓혀 다시"
                }
            }
            "${f.label} 님 김치에게 빈 시간을 물어봤음. 아직 답이 없음(폰이 꺼져 있을 수 있음) — 답이 오면 후보를 자동으로 보내고 대화창에 알려 줌"
        }.getOrElse { "약속 잡기 오류: ${it.message}" }
    }
}
