package com.kekestudio.kimchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * AI 가 대신 받은(건) 전화를 대화에서 바로 본다: 목록과 무슨 말을 했는지
 * (2026-11-20 사용자 "대답은 한 것 같은데 뭐라고 했는지 리스트나 히스토리가 없어").
 * 설정 › AI 전화 › 최근 AI 통화에만 있던 기록을 말 한마디로 꺼낸다. 기존 자료만 읽어 요약·받아쓰기 생성 비용은 들지 않는다.
 */
internal object AiCallDesk {
    sealed class Ask {
        object Recent : Ask()
        /** nth: 1 = 가장 최근 */
        data class Detail(val nth: Int) : Ask()
    }

    private val call = Regex("""전화|통화""")
    private val ai = Regex("""AI|에이아이|비서|대신\s*받|응답\s*모드|070""", RegexOption.IGNORE_CASE)
    private val history = Regex("""기록|내역|히스토리|목록|리스트|누가|누구|왔어|왔었|있었""")
    private val said = Regex("""뭐라고|뭐라\s*했|뭐랬|무슨\s*말|내용|대화|받아쓰기|자세히""")
    private val other = Regex("""걸어|해\s*줘$|예약|켜|꺼|끄|설정|지침|요금|얼마|결제|방법|어떻게\s*해""")
    private val nth = Regex("""(\d{1,2})\s*번""")

    fun parse(text: String): Ask? {
        val t = text.trim()
        if (t.length > 60 || !call.containsMatchIn(t) || !ai.containsMatchIn(t)) return null
        val detail = said.containsMatchIn(t)
        if (!detail && (!history.containsMatchIn(t) || other.containsMatchIn(t))) return null
        if (detail) return Ask.Detail(nth.find(t)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 20) ?: 1)
        return Ask.Recent
    }

    private fun reply(say: String, step: String, vararg cards: JSONObject) = Reply(say, JSONArray().apply { cards.forEach { put(it) } }, listOf(step))
    private fun choices(question: String, options: List<String>) =
        JSONObject().put("type", "choices").put("question", question).put("options", JSONArray(options)).put("recommend", 0)

    fun run(ctx: Context, ask: Ask, onStep: (String) -> Unit): Reply {
        val step = "AI 통화 기록 읽기"; onStep(step)
        if (!AiTel.configured(ctx)) return reply("이 폰에는 AI 전화가 연결돼 있지 않아서 통화 기록이 없어요. AI 전화를 연결한 폰에서 물어봐 주세요.", step)
        val calls = runCatching { AiTel.recentCalls(ctx, 20) }.getOrNull()
            ?: return reply("AI 통화 기록을 불러오지 못했어요. 인터넷 연결을 확인하고 다시 말해 주세요.", step)
        val list = (0 until calls.length()).mapNotNull { calls.optJSONObject(it) }
        if (list.isEmpty()) return reply("아직 AI 통화 기록이 없어요.", step)
        if (ask is Ask.Detail) {
            // 무슨 말을 했는지는 끝난 통화에만 있다
            val done = list.filter { it.optString("status") == "completed" }
            val c = done.getOrNull(ask.nth - 1) ?: return reply("${ask.nth}번째로 끝난 AI 통화가 없어요. 끝난 통화는 ${done.size}건이에요.", step)
            val text = runCatching { AiTel.savedReport(ctx, c.optString("callId")) }.getOrElse { return reply("그 통화 내용을 불러오지 못했어요.", step) }
            val more = if (done.size > ask.nth) listOf("AI 전화 ${ask.nth + 1}번 통화 내용 보여줘") else emptyList()
            return reply(text, step, choices("더 볼까요?", more + listOf("AI 전화 기록 보여줘", "괜찮아")))
        }
        val show = list.take(8)
        var k = 0
        val lines = show.joinToString("\n\n") { c ->
            val n = if (c.optString("status") == "completed") "${++k}. " else "· "
            n + AiCallRecord.label(c).replace("\n", "\n   ")
        }
        val options = (1..minOf(k, 3)).map { "AI 전화 ${it}번 통화 내용 보여줘" } + "괜찮아"
        return reply("최근 AI 통화 ${show.size}건이에요.\n\n$lines" + if (k > 0) "\n\n무슨 말을 했는지 볼 통화를 골라 주세요." else "", step,
            *(if (k > 0) arrayOf(choices("어느 통화를 볼까요?", options)) else emptyArray()))
    }
}
