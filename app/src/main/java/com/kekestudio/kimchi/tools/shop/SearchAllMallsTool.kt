package com.kekestudio.kimchi.tools.shop

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.MarketPurchase
import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 도구 `search_all_malls`: 한 상품을 여러 쇼핑몰에서 차례로 검색해 몰마다 앞쪽 상품(광고 빼고)을 모은다.
 * 가격비교(다나와·에누리)도 함께 본다. 로그인·결제는 하지 않는다.
 */
class SearchAllMallsTool : AgentTool {
    override val name = "search_all_malls"

    private val MALLS = linkedMapOf(
        "크림" to "https://kream.co.kr/search?keyword=Q",
        "쿠팡" to "https://www.coupang.com/np/search?q=Q",
        "네이버쇼핑" to "https://msearch.shopping.naver.com/search/all?query=Q",
        "다나와" to "https://search.danawa.com/mobile/dsearch.php?keyword=Q",
        "에누리" to "https://m.enuri.com/m/search.jsp?keyword=Q",
        "11번가" to "https://search.11st.co.kr/MW/search?searchKeyword=Q",
        "G마켓" to "https://m.gmarket.co.kr/n/search?keyword=Q",
        "알리" to "https://ko.aliexpress.com/w/wholesale-Q.html",
        "테무" to "https://www.temu.com/kr/search_result.html?search_key=Q",
        "컬리" to "https://www.kurly.com/search?sword=Q",
        "다이소몰" to "https://prdm.daisomall.co.kr/main/ds/dsl/SCR_DSL_0015?searchTerm=Q",
        "지그재그" to "https://zigzag.kr/search?keyword=Q",
        "에이블리" to "https://mobile.a-bly.com/search/search-result?query=Q",
    )

    companion object {
        private val explicitPrice = Regex("""^\s*(크림|KREAM|다나와|11번가)\s*에서\s+(.{2,90}?)\s+(?:가격|시세|최저가|싼\s*(?:거|것))(?:을|를|이|가)?(?:\s*(?:얼마(?:인지|야)?|알려|확인|찾아|검색|보여|해|봐|줘|주세요|줄래|요|해줘|알려줘|[.?!]))*\s*$""", RegexOption.IGNORE_CASE)
        fun explicitPriceQuery(text: String): Pair<String, String>? = explicitPrice.matchEntire(text)?.let {
            val mall = if (it.groupValues[1].equals("KREAM", ignoreCase = true)) "크림" else it.groupValues[1]
            mall to it.groupValues[2].trim()
        }
        private val firstResultForCart = Regex("""^\s*(지그재그|에이블리)에서\s+([^\n,.?!]{1,70}?)\s*검색(?:해서|하고|한\s*뒤|한\s*후)\s*첫\s*(?:번째|번(?:째)?|상품)(?:\s*(?:상품|제품))?(?:을|를)?\s*(?:열고|열어서|골라|선택해).*?장바구니에\s*(?:담아|넣어)\s*(?:줘|주세요|줄래)?[.!?]?\s*$""")
        fun firstCartQuery(text: String): Pair<String, String>? = firstResultForCart.matchEntire(text)?.let {
            val query = it.groupValues[2].trim()
            if (query.isEmpty()) null else it.groupValues[1] to query
        }

        fun isFashionProduct(mall: String, url: String): Boolean {
            val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
            if (uri.scheme != "https" || uri.userInfo != null || uri.port != -1) return false
            return when (mall) {
                "지그재그" -> uri.host in setOf("zigzag.kr", "www.zigzag.kr") && Regex("""/catalog/products/\d+/?""").matches(uri.path)
                "에이블리" -> uri.host in setOf("m.a-bly.com", "mobile.a-bly.com") && Regex("""/goods/\d+/?""").matches(uri.path)
                else -> false
            }
        }

        // 버즈3 프로를 찾을 때 검색 상단의 버즈4·일반형이 최저가로 섞이지 않도록 한다.
        fun modelMatches(query: String, title: String): Boolean {
            val parts = Regex("""[가-힣a-zA-Z]+-?\d+[a-zA-Z]*|(?i:\b(?:pro|max|plus|ultra|lite)\b)|프로|울트라|플러스|라이트""")
                .findAll(query).map { it.value.lowercase().replace(" ", "") }
            val name = title.lowercase().replace(" ", "")
            val accessories = listOf("이어팁", "이어핏", "케이스", "단품", "보호필름", "한쪽", "유닛")
            if (Regex("""버즈\s*\d|에어팟""").containsMatchIn(query) &&
                accessories.any { it in title && it !in query }) return false
            return parts.all { part ->
                val suffix = if (part.last().isDigit()) "(?![0-9])" else ""
                Regex(Regex.escape(part) + suffix).containsMatchIn(name)
            }
        }

    }

    /** 고르지 않으면 보는 곳: 가격비교 한 곳 + 큰 몰 세 곳. 12곳을 다 돌면 2분 가까이 걸려 멈춘 것처럼 보였다 */
    private val BASIC = listOf("다나와", "네이버쇼핑", "쿠팡", "11번가")
    /** 이 시간을 넘기면 남은 몰은 보지 않고 찾은 것으로 돌아간다 */
    private val LIMIT_MS = 50_000L

    override fun schema(): JSONObject = fn(name,
        "상품 하나를 여러 쇼핑몰(쿠팡·네이버쇼핑·다나와·에누리·11번가·G마켓·알리·테무·컬리·다이소몰·지그재그·에이블리·크림)에서 한꺼번에 검색해 몰마다 상품 2~3개를 모은다. " +
            "malls 를 비우면 기본 4곳(다나와·네이버쇼핑·쿠팡·11번가)만 본다(한꺼번에 열어 10~20초). 물건에 맞는 곳만 골라 넣을 것: 옷=지그재그·에이블리, 식품=컬리, 생활용품=다이소몰, 해외직구=알리·테무. " +
            "사용자가 '모든 곳·전체 쇼핑몰'이라고 분명히 말했을 때만 all=true(2분 가까이 걸림). 상품 카드는 이 도구가 바로 띄운다(show_products 다시 부르지 말 것)",
        JSONObject().put("query", s("검색어(상품명·모델명)"))
            .put("malls", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string"))
                .put("description", "고를 몰(비우면 기본 4곳): " + MALLS.keys.joinToString(",")))
            .put("all", JSONObject().put("type", "boolean").put("description", "지원하는 몰 전부(사용자가 '모든 곳'이라고 했을 때만)")),
        listOf("query"))

    override fun label(a: JSONObject) = "🛒 ${ToolText.t(R.string.t_lb_049)} · ${a.optString("query").take(20)}"

    override fun run(env: ToolEnv, a: JSONObject): String {
        val q = a.optString("query").trim()
        if (q.isEmpty()) return "검색어가 없음"
        val want = a.optJSONArray("malls")?.let { arr -> (0 until arr.length()).map { arr.optString(it) }.filter { it in MALLS } }.orEmpty()
        val all = a.optBoolean("all")
        val buying = a.optBoolean("purchase")
        val list = when {
            want.isNotEmpty() -> want.distinct()
            buying -> MarketPurchase.markets
            all -> MALLS.keys.toList()
            else -> BASIC
        }
        val t0 = System.currentTimeMillis(); val limit = if (all) LIMIT_MS * 3 else LIMIT_MS
        val enc = URLEncoder.encode(q, "UTF-8")
        val out = JSONArray(); val miss = mutableListOf<String>()
        fun urlOf(m: String) = MALLS[m]!!.replace("Q", if (m == "알리") enc.replace("+", "-") else enc)
        fun take(m: String, raw: String): Boolean {
            val arr = runCatching { JSONArray(raw.trim()) }.getOrNull()
                ?: runCatching { JSONObject(raw.trim()).let { it.optJSONArray("items") ?: it.optJSONArray("products") } }.getOrNull()
            if (arr == null || arr.length() == 0) return false
            var n = 0; var low = 0
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                if (p.optBoolean("ad") || p.optString("title").isBlank()) continue
                val orderable = MarketPurchase.eligible(m, q, p)
                val comparison = m == "네이버쇼핑" && p.optBoolean("comparisonOnly") &&
                    Regex("""https://search\.shopping\.naver\.com/catalog/\d+""").matches(p.optString("url")) &&
                    MarketPurchase.relevant(q, p)
                if (buying && !orderable && !comparison) continue
                if (orderable) p.put("orderable", true)
                if (m == "다나와" && !modelMatches(q, p.optString("title"))) continue
                if (low == 0) low = p.optInt("price")   // 맨 앞(가장 맞는) 상품 값: 가장 싼 값을 고르면 케이스 같은 딴 물건 값이 뜬다
                p.put("mall", m); p.put("source", m); synchronized(out) { out.put(p) }; if (++n >= 3) break
            }
            if (low > 0) env.onFound?.invoke("$m %,d원".format(low))
            return n > 0
        }
        // 1) 몰을 한꺼번에 연다(안 보이는 보조 화면 여러 개). 하나씩 돌던 때는 4곳에 40초 넘게 걸렸다(2026-11-16 사용자 "왜 이리 오래 걸려")
        if (!buying) Browser.status("🛒 " + ToolText.t(R.string.t_bs_mall, list.joinToString("·"), list.size, list.size))
        val got = java.util.concurrent.ConcurrentHashMap<String, String>()
        val pool = java.util.concurrent.Executors.newFixedThreadPool(minOf(list.size, 6))
        try {
            // Read one real store in the chat preview. A checkout on another command keeps its own page.
            val session = com.kekestudio.kimchi.CommandSession.bound
            val live = if (!Browser.headless && session?.tryAcquire() == true)
                list.firstOrNull { it == "네이버쇼핑" } ?: list.first() else null
            val deadline = android.os.SystemClock.elapsedRealtime() + if (all) 75_000 else 25_000
            val searches = list.filterNot { it == live }.map { mall ->
                pool.submit {
                    Browser.sideProducts(urlOf(mall), 10_000).let { got[mall] = it }
                }
            }
            if (live != null) {
                got[live] = if (live == "쿠팡") Browser.liveCoupangProducts(urlOf(live)) { Thread.currentThread().isInterrupted }
                    else if (live == "네이버쇼핑") Browser.liveSearchProducts(urlOf(live), "query") { Thread.currentThread().isInterrupted }
                    else { Browser.open(urlOf(live)); Browser.products() }
            }
            for (search in searches) try {
                search.get((deadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0), java.util.concurrent.TimeUnit.MILLISECONDS)
            } catch (_: java.util.concurrent.TimeoutException) {
                search.cancel(true)
            } catch (_: java.util.concurrent.ExecutionException) {
                // Try unreadable stores through the fallback below.
            }
        } finally { pool.shutdownNow() }
        val left = list.filter { m -> !take(m, got[m].orEmpty()) }
        // 2) 보조 화면으로 못 읽은 몰만 보이는 브라우저로 하나씩(로그인 쿠키·늦게 그리는 사이트)
        val fallback = if (buying && (0 until out.length()).map { out.getJSONObject(it).optString("mall") }.distinct().size >= 2)
            emptyList() else left
        left.filterNot { it in fallback }.forEach { miss += it }
        for (m in fallback) {
            if (System.currentTimeMillis() - t0 > limit) { miss += "$m(시간 부족)"; continue }
            com.kekestudio.kimchi.CommandSession.requirePhone()
            Browser.status("🛒 " + ToolText.t(R.string.t_bs_mall, "$m", left.indexOf(m) + 1, left.size))
            runCatching { Browser.open(urlOf(m)) }
            Thread.sleep(1200)
            val raw = runCatching { Browser.products() }.getOrDefault("")
            if (!take(m, raw)) miss += "$m(${if (raw.contains("보안 확인")) "보안 확인" else if (raw.contains("로그인")) "로그인 필요" else "못 읽음"})"
        }
        // 3) 카드는 여기서 바로: 몰마다 첫 상품부터 번갈아 6개(엑사원이 카드를 건너뛰거나 한 번 더 부르느라 늦던 것)
        val byMall = (0 until out.length()).mapNotNull { out.optJSONObject(it) }.groupBy { it.optString("mall") }
        val pick = JSONArray(); var r = 0
        while (pick.length() < 6 && byMall.values.any { it.size > r }) { byMall.values.forEach { l -> if (l.size > r && pick.length() < 6) pick.put(l[r]) }; r++ }
        if (pick.length() > 0) {
            for (i in 0 until pick.length()) {
                val item = pick.getJSONObject(i)
                com.kekestudio.kimchi.ProductImages.fill(item)
                if (item.optString("mall") == "11번가" && item.optString("image").isBlank()) {
                    Browser.elevenStreetPhoto(item.optString("url"))?.let { item.put("image", it) }
                }
            }
            for (i in env.cards.length() - 1 downTo 0) if (env.cards.optJSONObject(i)?.optString("type") == "products") env.cards.remove(i)   // 다시 찾으면 새 카드로 바꾼다
            val card = JSONObject().put("type", "products").put("title", q).put("items", pick)
            if (buying) {
                card.put("marketPurchase", true).put("unavailable", JSONArray(miss))
                card.put("unavailableLinks", JSONArray(miss.map {
                    val mall = it.substringBefore("(")
                    JSONObject().put("title", mall).put("url", urlOf(mall))
                }))
            }
            env.cards.put(card)
        }
        if (buying && pick.length() == 0) {
            val links = list.map { mall -> JSONObject().put("title", "$mall 검색 결과 보기").put("url", urlOf(mall)) }
            env.cards.put(JSONObject().put("type", "links").put("title", "$q · 조회한 마켓").put("items", JSONArray(links)))
        }
        return JSONObject().put("query", q).put("products", out)
            .put("못_본_곳", JSONArray(miss)).toString().take(14000) +
            (com.kekestudio.kimchi.Taste.sizeLine(env.ctx).takeIf { it.isNotEmpty() }?.let { "\n[저장된 사이즈] $it — 옷·신발이면 답 첫 줄에 그 사이즈 기준이라고 말할 것" } ?: "") + (if (pick.length() > 0) "\n→ 상품 카드는 이미 보여 줬음. show_products 를 다시 부르지 말고, 찾은 결과를 한 줄로 답할 것(옷·신발이면 저장된 사이즈를 같이 말하기, 배송비·같은 모델인지 주의). 못 본 곳이 있으면 짧게" else "\n→ 상품을 못 찾았음. 못 본 곳을 한 줄로 알릴 것")
    }
}
