package com.kekestudio.kimchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 취향 한 칸: 분야·값·쌓인 무게·확정 여부·근거·마지막으로 본 때·본 횟수·싫어함 */
data class TItem(
    val field: String, val value: String, var w: Double = 1.0, var sure: Boolean = false,
    var src: String = "", var at: Long = 0, var n: Int = 1, var neg: Boolean = false,
    /** 다른 저장소(쇼핑몰 기록·영화 기억·관심 종목·기억)에서 읽어 온 것. 지울 때 그 저장소에서 지운다 */
    val ext: String = "",
) {
    fun json(): JSONObject = JSONObject().put("f", field).put("v", value).put("w", w).put("s", sure).put("src", src).put("at", at).put("n", n).put("neg", neg)
    companion object {
        fun of(o: JSONObject) = TItem(o.optString("f"), o.optString("v"), o.optDouble("w", 1.0), o.optBoolean("s"), o.optString("src"), o.optLong("at"), o.optInt("n", 1), o.optBoolean("neg"))
    }
}

/**
 * 취향 계산(안드로이드 없이 시험 가능): 합치기·추정→확정·점수·요약 줄.
 * 사용자가 직접 말한 건 확정, 기록에서 짐작한 건 '추정'. 같은 짐작이 SURE_AT 번 쌓이면 확정으로 올린다.
 */
object TasteCore {
    val FIELDS = linkedMapOf(
        "food" to "🍽️ 음식", "brand" to "🏷️ 브랜드", "shoe" to "👟 신발", "top" to "👕 상의", "bottom" to "👖 하의", "fit" to "📐 발볼·핏",
        "price" to "💰 가격대", "mall" to "🛍️ 쇼핑몰", "style" to "🧥 옷 스타일", "movie" to "🎬 영화·OTT", "music" to "🎵 음악", "travel" to "✈️ 여행·장소",
        "team" to "⚽ 팀", "stock" to "📈 종목", "life" to "⏰ 생활", "buy" to "🔁 자주 사는 것")
    const val SURE_AT = 3
    private const val HALF_LIFE_DAYS = 120.0
    private const val DAY = 86_400_000L

    fun field(raw: String): String {
        val r = raw.trim().lowercase()
        if (r in FIELDS) return r
        if (r == "size") return "top"
        return FIELDS.entries.firstOrNull { (_, label) -> label.substringAfter(' ').split('·').any { it.isNotBlank() && it in raw } }?.key ?: when {
            Regex("운동화|구두|발 ?크기|mm").containsMatchIn(raw) -> "shoe"
            Regex("바지|허리|청바지|팬츠").containsMatchIn(raw) -> "bottom"
            Regex("사이즈|치수|티셔츠|셔츠").containsMatchIn(raw) -> "top"
            Regex("식당|맛집|요리|메뉴").containsMatchIn(raw) -> "food"
            Regex("드라마|ott|넷플", RegexOption.IGNORE_CASE).containsMatchIn(raw) -> "movie"
            Regex("노래|가수").containsMatchIn(raw) -> "music"
            Regex("장소|여행|동네").containsMatchIn(raw) -> "travel"
            Regex("스타일|패션").containsMatchIn(raw) -> "style"
            Regex("출퇴근|운동|잠|기상|패턴").containsMatchIn(raw) -> "life"
            Regex("주식|코인").containsMatchIn(raw) -> "stock"
            Regex("몰|쇼핑").containsMatchIn(raw) -> "mall"
            else -> "food"
        }
    }

    fun norm(v: String) = v.lowercase().replace(Regex("[\\s·,./()\\[\\]-]+"), "")

    /** 하나 더하기: 같은 분야·같은 값이면 무게를 더하고, 확정이 오거나 SURE_AT 번 쌓이면 확정. 반대(좋아함↔싫어함)를 새로 말하면 바꾼다 */
    fun merge(list: List<TItem>, field: String, value: String, sure: Boolean, src: String, now: Long, w: Double = 1.0, neg: Boolean = false): List<TItem> {
        val v = value.trim().take(40); if (v.isEmpty()) return list
        val k = norm(v)
        // 사이즈는 칸(브랜드·부위)마다 값 하나: 같은 칸에 새 값이 오면 바꾼다. 확정 값은 주문에서 읽은 추정으로 덮지 않는다
        val slot = slotOf(field, v)
        if (slot != null) {
            val same = list.firstOrNull { it.field == field && slotOf(field, it.value) == slot }
            if (same != null && norm(same.value) != k) {
                if (same.sure && !sure) return list
                return list.map { if (it === same) TItem(field, v, w, sure, src, now, 1, neg) else it }
            }
        }
        val old = list.firstOrNull { it.field == field && norm(it.value) == k }
        if (old == null) return list + TItem(field, v, w, sure, src, now, 1, neg)
        val flipped = old.neg != neg
        val n = if (flipped) 1 else old.n + 1
        val up = old.copy(
            w = if (flipped) w else old.w + w, n = n, at = now, neg = neg,
            sure = if (flipped) sure else old.sure || sure || n >= SURE_AT,
            src = if (sure || old.src.isEmpty()) src else old.src)
        return list.map { if (it === old) up else it }
    }

    // ---- 사이즈 ----
    val SIZE_FIELDS = setOf("shoe", "top", "bottom", "fit")
    private val BRANDS = listOf("나이키", "아디다스", "뉴발란스", "컨버스", "반스", "아식스", "푸마", "휠라", "호카", "살로몬", "리복", "크록스", "닥터마틴", "미즈노", "언더아머", "스케쳐스", "디스커버리", "노스페이스",
        "유니클로", "자라", "에이치앤엠", "H&M", "무신사 스탠다드", "탑텐", "스파오", "폴로", "리바이스", "게스", "타미힐피거", "캘빈클라인", "MLB", "nike", "adidas", "new balance")
    private val TOP_SZ = Regex("(?<![A-Za-z0-9])(XS|S|M|L|XL|XXL|2XL|3XL|8[05]|9[05]|10[05]|110)(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)

    fun brandIn(text: String): String = BRANDS.firstOrNull { text.contains(it, ignoreCase = true) }?.let { b ->
        when (b.lowercase()) { "nike" -> "나이키"; "adidas" -> "아디다스"; "new balance" -> "뉴발란스"; else -> b } } ?: ""

    /** 사이즈 칸: 브랜드 + 부위(허리·발볼·핏). 사이즈가 아니면 null */
    fun slotOf(field: String, v: String): String? {
        if (field !in SIZE_FIELDS) return null
        val b = brandIn(v)
        val part = when (field) {
            "bottom" -> if ("허리" in v) "허리" else "하의"
            "fit" -> when { "발볼" in v -> "발볼"; Regex("치수|작게|크게").containsMatchIn(v) -> "치수"; else -> "핏" }
            else -> field
        }
        return "$b|$part"
    }

    /**
     * 말·주문 옵션·반품 사유에서 사이즈 읽기 → (분야, 값) 목록.
     * "신발 265 신어"→shoe 265, "나이키는 270"→shoe 나이키 270, "상의 L"→top L, "허리 30"→bottom 허리 30, "발볼 넓어"→fit 발볼 넓음, "작았어"→fit 한 치수 크게
     */
    fun sizes(text: String): List<Pair<String, String>> {
        val t = text.replace(Regex("\\s+"), " ")
        val out = mutableListOf<Pair<String, String>>()
        val brand = brandIn(t)
        fun withB(v: String) = if (brand.isNotEmpty()) "$brand $v" else v
        val shoeWord = Regex("신발|운동화|구두|스니커즈|부츠|샌들|슬리퍼|러닝화|(?<!출|개|폭|촉|증|자)발(?!송|표|견|생|급|전)|mm|신어|신는|신고|켤레").containsMatchIn(t)
        Regex("(?<!\\d)(2[0-9]{2}|3[0-2][05])(?![\\d,원만천])\\s*(mm|㎜)?").findAll(t).forEach { m ->
            val n = m.groupValues[1].toInt()
            if (n in 200..320 && n % 5 == 0 && (shoeWord || m.groupValues[2].isNotEmpty() || brand.isNotEmpty() && !Regex("상의|하의|바지|허리").containsMatchIn(t))) out += "shoe" to withB("$n")
        }
        Regex("(?:허리|하의|바지|청바지|슬랙스|팬츠)[^0-9A-Za-z]{0,6}(2[4-9]|3[0-8]|XS|S|M|L|XL|XXL)(?:\\s*인치)?(?![0-9A-Za-z])", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            val v = m.groupValues[1].uppercase(); out += "bottom" to withB(if (v.first().isDigit()) "허리 $v" else v)
        }
        Regex("(?:상의|티셔츠|티|셔츠|후드|맨투맨|니트|자켓|재킷|코트|옷)[^0-9A-Za-z]{0,6}").find(t)?.let { m ->
            TOP_SZ.find(t, m.range.first)?.takeIf { it.range.first - m.range.last <= 8 }?.let { out += "top" to withB(it.groupValues[1].uppercase()) }
        }
        when {
            Regex("발볼\\s*(이|가)?\\s*(넓|크)").containsMatchIn(t) -> out += "fit" to "발볼 넓음"
            Regex("발볼\\s*(이|가)?\\s*(좁|작)").containsMatchIn(t) -> out += "fit" to "발볼 좁음"
        }
        when {
            Regex("작았|작아서|작음|꽉 껴|끼어서|끼었").containsMatchIn(t) -> out += "fit" to withB("한 치수 크게")
            Regex("컸어|컸음|커서|헐렁|커요|컸다").containsMatchIn(t) -> out += "fit" to withB("한 치수 작게")
            Regex("넉넉|오버핏|루즈|여유 ?있게").containsMatchIn(t) -> out += "fit" to "넉넉하게"
            Regex("딱 ?맞|슬림|정핏|타이트").containsMatchIn(t) -> out += "fit" to "딱 맞게"
        }
        return out.distinct()
    }

    /** 이 브랜드에서 신을·입을 사이즈: 브랜드 값 먼저, 없으면 기본 값 */
    fun sizeFor(list: List<TItem>, field: String, brand: String = ""): String? {
        val xs = list.filter { it.field == field && !it.neg }
        val b = brandIn(brand)
        return (xs.firstOrNull { b.isNotEmpty() && brandIn(it.value) == b } ?: xs.filter { brandIn(it.value).isEmpty() }.maxByOrNull { (if (it.sure) 10 else 0) + it.n })
            ?.value?.removePrefix(b)?.trim()
    }

    fun confirm(list: List<TItem>, field: String, value: String) = list.map { if (it.field == field && norm(it.value) == norm(value)) it.copy(sure = true) else it }
    fun forget(list: List<TItem>, field: String, value: String) = list.filterNot { it.field == field && norm(it.value) == norm(value) }

    /** 점수: 무게 × 시간이 지나면 반씩 줄기 × 확정 1.5배 */
    fun score(t: TItem, now: Long): Double {
        val days = ((now - t.at).coerceAtLeast(0)) / DAY.toDouble()
        return t.w * Math.pow(0.5, days / HALF_LIFE_DAYS) * (if (t.sure) 1.5 else 1.0)
    }

    fun top(list: List<TItem>, field: String, now: Long, k: Int = 4, neg: Boolean = false) =
        list.filter { it.field == field && it.neg == neg }.sortedByDescending { score(it, now) }.take(k)

    /** 가격 → 가격대 말 */
    fun priceBand(price: Int): String = when {
        price <= 0 -> ""
        price < 10_000 -> "1만원 아래"
        price < 100_000 -> "${price / 10_000}만원대"
        price < 1_000_000 -> "${price / 100_000 * 10}만원대"
        else -> "${price / 1_000_000 * 100}만원대"
    }

    /** 상품 이름 첫 말이 브랜드처럼 보이면(대괄호 안·영문·한글 2자 이상, 숫자·용량 아님) */
    fun brandOf(title: String, brand: String = ""): String {
        if (brand.isNotBlank()) return brand.trim().take(20)
        Regex("^\\s*\\[([^\\]]{2,15})]").find(title)?.let { val b = it.groupValues[1].trim(); if (!Regex("무료|특가|당일|로켓|공식|단독|세일|\\d").containsMatchIn(b)) return b }
        val w = title.trim().split(Regex("\\s+")).firstOrNull().orEmpty().trim('[', ']', '(', ')')
        if (w.length < 2 || w.length > 15 || Regex("\\d|[+%]|무료|특가|1\\+1|정품|국내|공식|신상|남성|여성|남자|여자").containsMatchIn(w)) return ""
        return w
    }

    /** 대화 지시문에 넣을 짧은 요약(분야마다 위 몇 개, 추정은 ~ 표시). AI 호출에는 이 줄만 간다 */
    fun promptLine(list: List<TItem>, now: Long, max: Int = 500): String {
        val parts = FIELDS.mapNotNull { (f, label) ->
            val like = top(list, f, now, 4).map { if (it.sure) it.value else "${it.value}~" }
            val no = top(list, f, now, 3, neg = true).map { "✕${it.value}" }
            (like + no).takeIf { it.isNotEmpty() }?.let { "${label.substringAfter(' ')}: ${it.joinToString(", ")}" }
        }
        if (parts.isEmpty()) return ""
        return parts.joinToString(" / ").take(max)
    }

    /** 자주 사는 물건이 떨어질 때쯤: 두 번 이상 산 것의 평균 간격의 90% 가 지났으면 */
    fun restockDue(times: List<Long>, now: Long): Boolean {
        val t = times.sorted(); if (t.size < 2) return false
        val gaps = t.zipWithNext { a, b -> b - a }.filter { it > DAY }
        if (gaps.isEmpty()) return false
        val avg = gaps.average()
        return now - t.last() >= avg * 0.9 && now - t.last() <= avg * 3
    }

    /** 기억 문장 → 칩에 쓸 짧은 값: "사용자가 좋아하는 음식은 김치찌개다." → "김치찌개", "상의 사이즈는 L" → "상의 L" */
    fun memoShort(m: String): String {
        val t = m.trim().trimEnd('.', '!', ' ')
        val v = (if (':' in t) t.substringAfterLast(':') else Regex("^.*(?:은|는|이|가)\\s+(.+)$").find(t)?.groupValues?.get(1) ?: t)
            .trim().replace(Regex("(입니다|이에요|예요|이다|다|야|이야|임|함)$"), "").trim()
        val head = t.split(Regex("\\s+")).first()
        val out = if (v.length <= 3 && Regex("사이즈|치수").containsMatchIn(t) && !head.startsWith("사용자") && head != "내" && head != "나는") "$head $v" else v
        return out.ifBlank { t }.take(24)
    }

    /** 기억(memory_save) 한 줄이 어느 분야 취향인지(아니면 null). 영화 기억(🎬·📺)은 따로 읽으니 뺀다 */
    fun memoField(m: String): String? = when {
        m.startsWith("🎬") || m.startsWith("📺") -> null
        Regex("사이즈|치수|발\\s*\\d{3}|\\b(S|M|L|XL|XXL)\\b").containsMatchIn(m) -> sizes(m).firstOrNull()?.first ?: "top"
        Regex("알레르기|못 먹|안 먹|좋아하는 음식|맛집|먹는|매운|채식|음식").containsMatchIn(m) -> "food"
        Regex("브랜드").containsMatchIn(m) -> "brand"
        Regex("스타일|옷|패션").containsMatchIn(m) -> "style"
        Regex("음악|노래|가수|플레이리스트").containsMatchIn(m) -> "music"
        Regex("여행|가 보고|가고 싶").containsMatchIn(m) -> "travel"
        Regex("출근|퇴근|운동|헬스|러닝|자는|일어나|기상").containsMatchIn(m) -> "life"
        Regex("주로 .+에서 산다|쇼핑몰").containsMatchIn(m) -> "mall"
        else -> null
    }
}

/** 폰에만 두는 하나의 취향 프로필. 다른 저장소(쇼핑몰 기록·영화 기억·관심 종목·기억)도 여기서 같이 보여 준다 */
object Taste {
    private const val KEY = "taste_v1"
    private const val BUYS = "taste_buys"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)

    fun own(ctx: Context): List<TItem> = runCatching { JSONArray(sp(ctx).getString(KEY, "[]")).let { a -> List(a.length()) { TItem.of(a.getJSONObject(it)) } } }.getOrDefault(emptyList())
        .map { t -> if (t.field != "size") t else TasteCore.sizes(t.value).firstOrNull()?.let { (f, v) -> t.copy(field = f, value = v) } ?: t.copy(field = "top") }
    private fun save(ctx: Context, l: List<TItem>) = sp(ctx).edit().putString(KEY, JSONArray(l.sortedByDescending { it.at }.take(300).map { it.json() }).toString()).apply()

    /** 취향 하나 쌓기(다른 세션·도구도 이걸 부른다) */
    @Synchronized
    fun note(ctx: Context, field: String, value: String, sure: Boolean = false, src: String = "", neg: Boolean = false, w: Double = 1.0) {
        // 사이즈 말("신발 265 신어", "나이키는 270", "작았어")은 읽어서 칸마다 넣는다
        if (field.lowercase() in TasteCore.SIZE_FIELDS + "size" || TasteCore.field(field) in TasteCore.SIZE_FIELDS) {
            val got = TasteCore.sizes(value).let { g -> if (g.isEmpty() && field.lowercase() in TasteCore.SIZE_FIELDS) listOf(field.lowercase() to value.trim()) else g }
            got.forEach { (f, v) -> save(ctx, TasteCore.merge(own(ctx), f, v, sure, src, System.currentTimeMillis(), w, neg)) }
            if (got.isNotEmpty()) return
        }
        val f = TasteCore.field(field)
        save(ctx, TasteCore.merge(own(ctx), f, value, sure, src, System.currentTimeMillis(), w, neg))
        if (f == "buy") bought(ctx, value)
    }

    fun confirm(ctx: Context, field: String, value: String) = save(ctx, TasteCore.confirm(own(ctx), field, value))

    /** 지우기: 내 것이면 여기서, 다른 저장소에서 온 것이면 그곳에서 */
    fun forget(ctx: Context, t: TItem) {
        when (t.ext) {
            "mall" -> ShopPrefs.forget(ctx, t.value)
            "follow" -> com.kekestudio.kimchi.tools.data.DataWatch.unfollow(ctx, t.value)
            "memo" -> Store(ctx).let { s -> s.saveMemories(s.memories().filterNot { it == t.src }) }
            "movie" -> Store(ctx).let { s -> s.saveMemories(s.memories().filterNot { m -> m.startsWith("🎬") && TasteCore.norm(m.substringAfter(":")) == TasteCore.norm(t.value) || (t.src == "내 OTT" && m.startsWith("📺")) }) }
        }
        save(ctx, TasteCore.forget(own(ctx), t.field, t.value))
        if (t.field == "buy") sp(ctx).edit().putString(BUYS, buys(ctx).apply { remove(t.value) }.toString()).apply()
    }

    /** 산 때 기록(떨어질 때쯤 최저가 알림용) */
    private fun buys(ctx: Context) = runCatching { JSONObject(sp(ctx).getString(BUYS, "{}")) }.getOrDefault(JSONObject())
    private fun bought(ctx: Context, item: String) {
        val o = buys(ctx); val a = o.optJSONArray(item) ?: JSONArray()
        val now = System.currentTimeMillis()
        if (a.length() == 0 || now - a.optLong(a.length() - 1) > 86_400_000L) a.put(now)
        while (a.length() > 8) a.remove(0)
        o.put(item, a); sp(ctx).edit().putString(BUYS, o.toString()).apply()
    }
    fun dueBuys(ctx: Context, now: Long = System.currentTimeMillis()): List<String> {
        val o = buys(ctx)
        return o.keys().asSequence().filter { k -> o.optJSONArray(k)?.let { a -> TasteCore.restockDue(List(a.length()) { a.optLong(it) }, now) } == true }.toList()
    }

    /** 쇼핑할 때 쓸 사이즈 한 줄: "신발 265(나이키 270) · 상의 L · 허리 30 · 발볼 넓음" */
    fun sizeLine(ctx: Context): String {
        val l = all(ctx).filter { it.field in TasteCore.SIZE_FIELDS && !it.neg }
        return TasteCore.SIZE_FIELDS.mapNotNull { f -> l.filter { it.field == f }.takeIf { it.isNotEmpty() }?.let { xs ->
            TasteCore.FIELDS[f]!!.substringAfter(' ') + " " + xs.joinToString(", ") { it.value + if (it.sure) "" else "~" } } }.joinToString(" · ")
    }

    /** 고른 상품(ProductsCard '이걸로')에서 짐작: 브랜드·가격대 */
    fun fromProduct(ctx: Context, p: JSONObject) {
        runCatching {
            TasteCore.brandOf(p.optString("title"), p.optString("brand")).takeIf { it.isNotBlank() }?.let { note(ctx, "brand", it, false, "고른 상품") }
            TasteCore.priceBand(p.optInt("price")).takeIf { it.isNotBlank() }?.let { note(ctx, "price", it, false, "고른 상품", w = 0.5) }
        }
    }

    /** 모든 저장소를 합친 프로필 */
    fun all(ctx: Context): List<TItem> {
        val now = System.currentTimeMillis()
        val out = own(ctx).toMutableList()
        fun addExt(t: TItem) { if (out.none { it.field == t.field && TasteCore.norm(it.value) == TasteCore.norm(t.value) }) out.add(t) }
        runCatching { ShopPrefs.ranking(ctx).take(5).forEach { (m, s) -> addExt(TItem("mall", m, s.toDouble(), s >= 5, "쇼핑몰 기록", now, s, ext = "mall")) } }
        val mem = runCatching { Store(ctx).memories() }.getOrDefault(mutableListOf())
        runCatching {
            val mv = com.kekestudio.kimchi.tools.movie.RecoAsk.taste(mem)
            mv.myOtt.forEach { addExt(TItem("movie", it, 3.0, true, "내 OTT", now, ext = "movie")) }
            mv.liked.takeLast(6).forEach { addExt(TItem("movie", it, 2.0, true, "좋아함", now, ext = "movie")) }
            mv.disliked.takeLast(3).forEach { addExt(TItem("movie", it, 1.0, true, "별로", now, neg = true, ext = "movie")) }
        }
        runCatching {
            com.kekestudio.kimchi.tools.data.DataWatch.all(ctx).forEach { f ->
                when (f.optString("what")) { "team" -> "team"; "stock" -> "stock"; else -> null }?.let { addExt(TItem(it, f.optString("name"), 3.0, true, "관심", now, ext = "follow")) }
            }
        }
        mem.forEach { m -> TasteCore.memoField(m)?.let { f ->
            val v = if (f in TasteCore.SIZE_FIELDS) TasteCore.sizes(m).firstOrNull { it.first == f }?.second ?: TasteCore.memoShort(m) else TasteCore.memoShort(m)
            addExt(TItem(f, v, 2.0, true, m, now, ext = "memo")) } }
        return out
    }

    /** 대화 지시문 블록: 한두 줄. 없으면 빈 줄 */
    fun promptBlock(ctx: Context): String {
        val line = runCatching { TasteCore.promptLine(all(ctx), System.currentTimeMillis()) }.getOrDefault("")
        return if (line.isEmpty()) "취향 프로필: 아직 없음(대화·고른 것에서 taste_note 로 알아서 쌓는다)"
        else "취향 프로필(~ 는 추정, ✕ 는 싫어함): $line"
    }

    /** 사람이 읽을 목록(taste_get) */
    fun text(ctx: Context, field: String = ""): String {
        val now = System.currentTimeMillis(); val l = all(ctx)
        val fs = if (field.isBlank()) TasteCore.FIELDS.keys else listOf(TasteCore.field(field))
        return fs.mapNotNull { f ->
            val xs = l.filter { it.field == f }.sortedByDescending { TasteCore.score(it, now) }
            if (xs.isEmpty()) null else TasteCore.FIELDS[f] + ": " + xs.take(8).joinToString(", ") { (if (it.neg) "✕" else "") + it.value + if (it.sure) "" else "(추정)" }
        }.joinToString("\n").ifEmpty { "아직 쌓인 취향 없음" }
    }
}
