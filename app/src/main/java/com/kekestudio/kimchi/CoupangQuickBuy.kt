package com.kekestudio.kimchi

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/** A short shopping request opens a shortlist. Only the customer chooses a SKU. */
internal object CoupangQuickBuy {
    private val purchase = Regex("""^쿠팡(?:에서|으로)?\s*(.{1,42}?)\s*(?:사|구매해|주문해)\s*(?:줘|주세요)[.!?~]*$""")
    private val complex = Regex("""[\n,;:/]|대신|말고|제외|취소|말아|않|말라|마세요|지난번|장바구니|결제|[만천백\d]\s*원|비교|골라|있으면|그리고""")
    private val pack = Regex("""(\d+)\s*(?:개|캔|병|팩)\s*$""")

    fun query(text: String): String? {
        val term = purchase.matchEntire(text.trim())?.groupValues?.get(1)?.trim() ?: return null
        return term.removeSuffix("을").removeSuffix("를").trim().takeIf { it.isNotEmpty() && !complex.containsMatchIn(term) }
    }

    fun shortlist(query: String, items: JSONArray): List<JSONObject> {
        val words = query.lowercase().split(Regex("""\s+"""))
        val candidates = (0 until items.length()).mapNotNull(items::optJSONObject).filter { row ->
            val title = row.optString("title").lowercase()
            val uri = runCatching { URI(row.optString("url")) }.getOrNull()
            !row.optBoolean("ad") && row.optInt("price") > 0 && uri?.scheme == "https" &&
                uri.host in setOf("www.coupang.com", "m.coupang.com", "coupang.com") &&
                uri.path.startsWith("/vp/products/") && words.all(title::contains)
        }.sortedWith(compareByDescending<JSONObject> { it.optString("reviews").replace(",", "").toIntOrNull() ?: -1 }
            .thenByDescending { it.optDouble("rating", -1.0) }.thenBy { it.optInt("price") })
        return candidates.distinctBy { it.optString("title").trim() }.take(3)
    }

    fun run(query: String, onStep: (String) -> Unit, cancelled: () -> Boolean): Reply {
        val url = "https://www.coupang.com/np/search?q=" + URLEncoder.encode(query, "UTF-8")
        val step = "쿠팡에서 가격과 상품평 확인"
        onStep(step)
        val raw = runCatching { Browser.liveCoupangProducts(url, cancelled) }.getOrDefault("")
        if (cancelled()) return Reply("그만했어요.", JSONArray(), listOf(step))
        val items = runCatching { JSONObject(raw).optJSONArray("items") }.getOrNull() ?: JSONArray()
        val picks = shortlist(query, items)
        if (picks.isEmpty()) {
            val link = JSONObject().put("title", "쿠팡 검색 결과 열기").put("url", url)
            val card = JSONObject().put("type", "links").put("title", query).put("items", JSONArray().put(link))
            return Reply("가격을 확인할 수 없어요. 쿠팡 검색 결과를 열어 주세요.", JSONArray().put(card), listOf(step))
        }
        for (p in picks) {
            p.put("source", "쿠팡")
            val quantity = pack.find(p.optString("title"))?.groupValues?.get(1)?.toIntOrNull()
            if (quantity != null && quantity > 1) {
                p.put("note", "1개당 " + String.format(Locale.KOREA, "%,.0f", p.optInt("price").toDouble() / quantity) + "원")
            }
        }
        val card = JSONObject().put("type", "products").put("title", "쿠팡 · $query")
            .put("openProduct", true).put("items", JSONArray(picks))
        return Reply("상품을 고르면 한 묶음으로 주문서를 준비해요. 최종 금액을 확인하면 결제가 진행돼요.", JSONArray().put(card), listOf(step))
    }
}
