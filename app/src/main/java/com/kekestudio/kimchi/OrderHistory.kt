package com.kekestudio.kimchi

import org.json.JSONArray
import org.json.JSONObject

/**
 * "쿠팡 주문목록 가져와" → AI 를 거치지 않고 보이지 않는 보조 화면으로 주문목록을 읽어 대화에 카드로 보여 준다
 * (2026-11-20 사용자 "쿠팡 주문목록 가져와 하면 브라우저에서 정보를 가져와"). 읽기만 한다.
 */
internal object OrderHistory {
    private val what = Regex("""주문\s*(?:목록|내역|현황|한\s*거|한\s*것)|구매\s*(?:목록|내역)""")
    private val verb = Regex("""(?:가져와|가져와\s*줘|가져다\s*줘|불러와|불러\s*줘|보여\s*줘|보여줘|알려\s*줘|읽어\s*줘|확인해\s*줘|확인해줘|뭐\s*있어|뭐야)[.!?~]*$""")
    private val other = Regex("""취소|다시\s*주문|재주문|또\s*주문|반품|교환|환불|후기|리뷰""")
    private val names = linkedMapOf("쿠팡" to "쿠팡", "11번가" to "11번가", "G마켓" to "G마켓", "지마켓" to "G마켓",
        "네이버쇼핑" to "네이버쇼핑", "네이버페이" to "네이버쇼핑", "스마트스토어" to "네이버쇼핑", "네이버" to "네이버쇼핑")

    /** 주문목록 조회 부탁이면 판매처(안 말했으면 쿠팡) */
    fun parse(text: String): String? {
        val t = text.trim()
        if (t.length > 40 || !what.containsMatchIn(t) || !verb.containsMatchIn(t) || other.containsMatchIn(t)) return null
        return names.entries.firstOrNull { t.contains(it.key, ignoreCase = true) }?.value ?: "쿠팡"
    }

    /** 브라우저로 넘기지 않는다(2026-11-20 사용자 "절대 브라우저에 업무를 넘기지 마"): 보이지 않는 보조 화면에서 읽고 답은 대화에 카드로 */
    fun run(market: String, onStep: (String) -> Unit, cancelled: () -> Boolean): Reply {
        val list = OrderCancel.lists.getValue(market)
        val step = "$market 주문목록 읽기"
        onStep(step)
        fun reply(say: String, vararg cards: JSONObject) = Reply(say, JSONArray().apply { cards.forEach { put(it) } }, listOf(step))
        if (LoginGate.check(list) != null) return reply("$market 로그인이 안 돼 있어요. 🔗 연결에서 로그인한 뒤 다시 말해 주세요.")
        val count = { r: String -> runCatching { JSONObject(r).optInt("count") }.getOrDefault(0) }
        // 주문이 다 그려질 때까지: 건수가 두 번 연속 같으면 끝
        var seen = -1
        val raw = Browser.side(list, Browser.ORDERS_JS, 20_000) { r -> val n = count(r); (cancelled() || (n > 0 && n == seen)).also { seen = n } }
        if (cancelled()) return reply("그만했어요.")
        val items = runCatching { JSONObject(raw).optJSONArray("items") }.getOrNull() ?: JSONArray()
        if (items.length() == 0) return reply("$market 주문목록에서 주문을 읽지 못했어요. 주문이 없거나 로그인이 풀렸을 수 있어요.")
        for (i in 0 until items.length()) items.optJSONObject(i)?.put("source", market)
        val over = Regex("배송\\s*완료|도착\\s*완료|구매확정|취소완료")
        val going = (0 until items.length()).count { !over.containsMatchIn(items.optJSONObject(it)?.optString("status").orEmpty()) }
        val card = JSONObject().put("type", "deliveries").put("title", "$market 주문목록").put("items", items)
        // 읽어 주고 끝내지 않는다: 이어서 할 만한 일을 묻는다(2026-11-20 사용자 "뭐 해드릴까요? 애프터 서비스를 계속")
        val next = JSONObject().put("type", "choices").put("question", "이 주문들로 더 해 드릴 일이 있을까요?")
            .put("options", JSONArray().put(if (going > 0) "$market 주문 취소해줘" else "지난번 산 물건 다시 주문해 줘").put("내 택배 어디쯤 왔는지 알려 줘").put("괜찮아")).put("recommend", -1)
        return reply("$market 주문 ${items.length()}건을 읽었어요." + (if (going > 0) " 아직 오는 중인 주문이 ${going}건 있어요." else "") + " 더 해 드릴 일이 있을까요?", card, next)
    }
}
