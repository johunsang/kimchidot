package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/**
 * 도구 `phone_more`: 통화 기록 · 지금 재생 중 · 도착 알림을 한 도구로 묶었다.
 * AI 에 넘길 수 있는 도구가 128개까지라 따로 두면 넘친다(ToolSchemaTest). 하는 일은 CallLogTool·NowPlayingTool·ArriveTool 그대로.
 */
class PhoneMoreTool : AgentTool {
    private val calls = CallLogTool(); private val playing = NowPlayingTool(); private val arrive = ArriveTool(); private val meeting = MeetingTool()
    override val name = "phone_more"
    override fun schema(): JSONObject = fn(name,
        "폰 기능 세 가지. what=calls: 통화 기록(kind=missed 놓친 전화|incoming|outgoing|all, query 이름·번호, n) — '놓친 전화 있어?', '어제 누구랑 통화했지'. 다시 걸기는 하지 않는다. " +
            "what=playing: 지금 나오는 노래·영상(action=info|pause|play|next|prev) — '지금 나오는 노래 뭐야', '다음 곡'. " +
            "what=arrive: 어떤 곳에 도착하거나 떠날 때 알림(action=add|list|remove, place 곳 이름, address 주소, text 알릴 말, on=enter|exit, radius 미터) — '집에 도착하면 빨래 꺼내라고 알려 줘'. " +
            "what=shorts: 유튜브 쇼츠 자동으로 계속 보기(앱 안 브라우저, 끝나면 다음 쇼츠). action=start(minutes 0=멈출 때까지)|stop — '쇼츠 계속 틀어 줘', '쇼츠 그만'. 시작하면 한 줄로만 알리고 카드는 붙이지 않는다. " +
            "what=setup: 처음 설정 안내([처음 설정 안내 중] 블록이 있을 때만). action=status|name(value)|autofill|briefing(hour 0=안 받기)|aitel|skip(step)|done. " +
            "what=meeting: 회의 녹음·회의록(화자 구분 받아쓰기 → 요약·결정·할 일 자동 정리). action=record 녹음 시작|open 화면|list 지난 회의록|get(id, 없으면 최근) 회의록 마크다운, 노션 저장을 부탁받으면 get+save_notion=true(초안 카드 없이 바로 저장) — '회의 녹음해 줘', '회의록 노션에 저장해 줘'.",
        JSONObject().put("what", s("calls | playing | arrive | meeting | setup | shorts")).put("action", s("playing: info|pause|play|next|prev · arrive: add|list|remove · meeting: record|open|list|get")).put("id", s("meeting: 회의 id")).put("save_notion", JSONObject().put("type", "boolean")).put("value", s("setup: 이름")).put("hour", JSONObject().put("type", "integer")).put("minutes", JSONObject().put("type", "integer")).put("step", s("setup: 넘길 단계"))
            .put("kind", s("calls: missed|incoming|outgoing|all")).put("query", s("calls: 이름·번호 일부")).put("n", JSONObject().put("type", "integer"))
            .put("place", s("arrive: 곳 이름")).put("address", s("arrive: 주소")).put("text", s("arrive: 알릴 말")).put("on", s("arrive: enter|exit"))
            .put("radius", JSONObject().put("type", "integer")).put("lat", JSONObject().put("type", "number")).put("lng", JSONObject().put("type", "number")),
        listOf("what"))
    override fun run(env: ToolEnv, a: JSONObject): String =
        if (a.optString("what") == "shorts") (if (a.optString("action") == "stop") com.kekestudio.kimchi.ShortsAuto.stop() else com.kekestudio.kimchi.ShortsAuto.start(a.optInt("minutes", 0)))
        else if (a.optString("what") == "setup") com.kekestudio.kimchi.SetupGuide.run(env.ctx, a.optString("action"), a.optString("value"), a.optInt("hour", 0), a.optString("step")).also {
            if (a.optString("action") != "status") com.kekestudio.kimchi.SetupGuide.card(env.ctx, com.kekestudio.kimchi.SetupGuide.left(env.ctx).firstOrNull())?.let { c -> env.cards.put(c) }
        } + (if (a.optString("action") != "status") " (다음 단계 카드는 이미 띄웠음)" else "")
        else pick(a).run(env, a)
    private fun pick(a: JSONObject): AgentTool = when (a.optString("what")) { "playing" -> playing; "arrive" -> arrive; "meeting" -> meeting; else -> calls }
    override fun label(a: JSONObject) = if (a.optString("what") == "shorts") "▶️ Shorts" else if (a.optString("what") == "setup") "⚙️ " + com.kekestudio.kimchi.tools.ToolText.t(com.kekestudio.kimchi.R.string.setup_lb) else pick(a).label(a)
}
