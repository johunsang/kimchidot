package com.kekestudio.kimchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 예약 모드를 말로 켜고 끄고, 받은 예약을 대화에서 본다(2026-11-20 사용자 "모드 중에 예약 모드를 만들어줘").
 * 예약 모드 = 가게로 온 전화(070 AI 비서가 받음)와 문자의 예약을 전부 받아 예약 장부(Shop)에 적는 것.
 */
internal object BookingModeDesk {
    enum class Ask { ON, OFF, BOARD }

    private val mode = Regex("""예약\s*모드|가게\s*모드""")
    private val off = Regex("""꺼|끄|그만|해제""")
    private val on = Regex("""켜|시작|해\s*줘|해줘|설정""")
    private val board = Regex("""^(?:오늘|내일|이번\s*주)?\s*(?:가게\s*)?(?:손님\s*)?예약\s*(?:현황|장부|목록|리스트|손님|몇\s*건|들어온\s*거)""")
    private val show = Regex("""보여|알려|현황|뭐\s*있|몇\s*건|상태""")

    fun parse(text: String, shopOn: Boolean): Ask? {
        val t = text.trim()
        if (t.length > 40) return null
        if (mode.containsMatchIn(t)) return when {
            off.containsMatchIn(t) -> Ask.OFF
            show.containsMatchIn(t) -> Ask.BOARD
            on.containsMatchIn(t) -> Ask.ON
            else -> Ask.BOARD
        }
        // 내가 손님으로 한 예약과 헷갈리지 않게, 장부 보기는 예약 모드가 켜져 있을 때만
        return if (shopOn && board.containsMatchIn(t)) Ask.BOARD else null
    }

    private fun reply(say: String, step: String, vararg cards: JSONObject) = Reply(say, JSONArray().apply { cards.forEach { put(it) } }, listOf(step))
    private fun choices(question: String, options: List<String>) =
        JSONObject().put("type", "choices").put("question", question).put("options", JSONArray(options)).put("recommend", 0)

    fun run(ctx: Context, ask: Ask, onStep: (String) -> Unit): Reply {
        val step = "예약 모드"; onStep(step)
        val p = Shop.profile(ctx)
        return when (ask) {
            Ask.OFF -> {
                Shop.saveProfile(ctx, p.put("on", false)); CallGuideSync.pushAsync(ctx, force = true)
                reply("예약 모드를 껐어요. 이제 손님 전화·문자를 예약으로 받지 않아요. 받아 둔 예약은 그대로 있어요.", step, choices("더 할 일이 있나요?", listOf("예약 현황 보여줘", "괜찮아")))
            }
            Ask.ON -> {
                Shop.saveProfile(ctx, p.put("on", true)); CallGuideSync.pushAsync(ctx, force = true)
                val phone = if (AiTel.configured(ctx)) "전화는 못 받을 때 AI가 가게 이름으로 받아 예약을 적어요." else "전화 예약은 AI 전화를 연결하면 받을 수 있어요. 지금은 문자 예약만 받아요."
                val reply = if (Shop.auto(ctx)) "답장은 바로 보내요." else "답장은 초안만 만들고 사장님이 눌러야 나가요."
                val info = "${p.optString("name").ifBlank { "가게 이름 없음" }} · ${p.optString("kind").ifBlank { "업종 없음" }} · ${p.optString("open", "10:00")}~${p.optString("close", "20:00")}"
                reply("예약 모드를 켰어요. 손님 문자의 예약을 받아 장부에 적어요. $phone $reply\n$info", step, choices("이어서 할까요?", listOf("예약 현황 보여줘", "괜찮아")))
            }
            Ask.BOARD -> reply((if (Shop.on(ctx)) "예약 모드가 켜져 있어요.\n\n" else "예약 모드는 꺼져 있어요.\n\n") + Shop.board(ctx), step,
                choices("이어서 할까요?", listOf(if (Shop.on(ctx)) "예약 모드 꺼줘" else "예약 모드 켜줘", "괜찮아")).put("recommend", -1))
        }
    }
}
