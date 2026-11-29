package com.kekestudio.kimchi

import org.json.JSONObject
import java.net.URI

/** A purchase card links to a seller's product, never to an ad, search, or price-comparison page. */
internal object MarketPurchase {
    val markets = listOf("쿠팡", "네이버쇼핑", "11번가", "G마켓")
    private val order = Regex("""^(.{1,110}?)\s*(?:사|구매해|주문해)\s*(?:줘|주세요)[.!?~]*$""")
    private val scope = Regex("""(?:여러|각|다른)\s*(?:쇼핑몰|마켓|판매처|몰)(?:들)?(?:에서|을|를|의)?""")
    private val compare = Regex("""(?:한\s*번에|동시에|가격을?\s*비교해서|비교해서|찾아서|검색해서)""")
    private val conditions = Regex("""[\n:/]|대신|말고|제외|취소|하지|이하면|이상|이하|지난번|배송|장바구니|다시|최저|가장|저렴|저장|예약|그중|이걸로|이 상품|그리고|[\d만천백]\s*원|쿠팡|11번가|G마켓|지마켓|네이버|컬리|다이소|다나와|에누리|테무|알리|크림|에이블리|지그재그""", RegexOption.IGNORE_CASE)

    data class Search(val product: String, val stores: List<String>)

    private val names = "쿠팡|11번가|G마켓|지마켓|네이버쇼핑|스마트스토어"
    private val namedScope = Regex("""^((?:$names)(?:(?:\s*[,·/&]\s*|\s*(?:이랑|랑|와|과|하고)\s*|\s+)(?:$names))*)\s*에서\s*""", RegexOption.IGNORE_CASE)
    private val name = Regex(names, RegexOption.IGNORE_CASE)

    fun parse(text: String): Search? {
        val term = order.matchEntire(text.trim())?.groupValues?.get(1) ?: return null
        val named = namedScope.find(term)
        val stores = named?.let { match -> name.findAll(match.groupValues[1]).map {
            when (val value = it.value) {
                "스마트스토어" -> "네이버쇼핑"
                "지마켓" -> "G마켓"
                else -> markets.first { market -> market.equals(value, ignoreCase = true) }
            }
        }.distinct().toList() } ?: markets
        if (stores == listOf("쿠팡")) return null
        val rest = if (named == null) term else term.removeRange(named.range)
        if (conditions.containsMatchIn(rest)) return null
        val product = compare.replace(scope.replace(rest, " "), " ").trim()
            .removeSuffix("을").removeSuffix("를").trim().replace(Regex("""\s+"""), " ")
        return product.takeIf { it.length in 1..55 && !it.contains("에서") }?.let { Search(it, stores) }
    }

    fun seller(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.rawUserInfo != null || uri.port != -1) return null
        val path = uri.path.orEmpty()
        val params = uri.rawQuery.orEmpty().split('&')
        return when {
            uri.host == "www.coupang.com" && Regex("""/vp/products/\d+/?""").matches(path) &&
                listOf("itemId", "vendorItemId").all { key -> params.any { it.matches(Regex("$key=\\d+")) } } -> "쿠팡"
            uri.host in setOf("www.11st.co.kr", "m.11st.co.kr") && Regex("""/products/(?:m/|ma/)?\d+/?""").matches(path) -> "11번가"
            uri.host == "item.gmarket.co.kr" && path.equals("/Item", true) && params.any { it.matches(Regex("""(?i)goodscode=\d+""")) } -> "G마켓"
            uri.host == "m.gmarket.co.kr" && Regex("""(?i)/item(?:pages)?/\d+/?""").matches(path) -> "G마켓"
            uri.host in setOf("smartstore.naver.com", "m.smartstore.naver.com", "brand.naver.com") &&
                Regex("""/[^/]+/products/\d+/?""").matches(path) -> "네이버쇼핑"
            else -> null
        }
    }

    fun eligible(market: String, query: String, row: JSONObject): Boolean {
        return seller(row.optString("url")) == market && relevant(query, row)
    }

    fun relevant(query: String, row: JSONObject): Boolean {
        val title = row.optString("title").lowercase().filter(Char::isLetterOrDigit)
        return !row.optBoolean("ad") && row.optInt("price") > 0 &&
            query.lowercase().split(Regex("""\s+""")).map { it.filter(Char::isLetterOrDigit) }.filter(String::isNotBlank).all(title::contains) &&
            com.kekestudio.kimchi.tools.shop.SearchAllMallsTool.modelMatches(query, row.optString("title"))
    }

    // The mobile detail URL redirects to an HTTP app shell. Use the seller's HTTPS canonical product page.
    fun productUrl(url: String): String = if (seller(url) == "11번가")
        "https://m.11st.co.kr/products/ma/" + URI(url).path.trimEnd('/').substringAfterLast('/') else url

    fun sameProduct(original: String, current: String): Boolean {
        val market = seller(original) ?: return false
        if (seller(current) != market) return false
        fun identity(url: String): String {
            val uri = URI(url)
            return when (market) {
                "11번가" -> uri.path.trimEnd('/').substringAfterLast('/')
                "G마켓" -> uri.rawQuery.orEmpty().split('&').firstOrNull { it.startsWith("goodscode=", true) }
                    ?.substringAfter('=') ?: uri.path.trimEnd('/').substringAfterLast('/')
                else -> uri.path.trimEnd('/')
            }
        }
        return identity(original) == identity(current)
    }

    fun checkoutHost(market: String, url: String): Boolean {
        val u = runCatching { URI(url) }.getOrNull() ?: return false
        if (u.scheme != "https" || u.rawUserInfo != null || u.port != -1) return false
        return when (market) {
            "11번가" -> u.host in setOf("order.11st.co.kr", "buy.11st.co.kr", "m.11st.co.kr")
            "G마켓" -> u.host in setOf("buy.gmarket.co.kr", "m.gmarket.co.kr")
            "네이버쇼핑" -> u.host in setOf("order.pay.naver.com", "orders.pay.naver.com", "m.pay.naver.com", "pay.naver.com")
            else -> false
        }
    }
}
