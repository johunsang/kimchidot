package com.kekestudio.kimchi.tools.shop

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

/**
 * 옷 사진에서 뽑은 특징(종류·색·핏·소재·스타일)으로 검색어를 만들고,
 * 쇼핑몰 상품 이름이 얼마나 비슷한지 점수·이유·가격대를 매긴다. 안드로이드 없이 돌아 단위 테스트한다.
 */
object ClothesMatch {
    data class Look(
        val item: String,
        val colors: List<String> = emptyList(),
        val fit: String = "",
        val material: String = "",
        val style: String = "",
        val details: List<String> = emptyList(),
        val gender: String = "",
    )

    data class Item(val title: String, val price: Int, val mall: String, val raw: Any? = null)
    data class Scored(val item: Item, val score: Double, val why: List<String>, val band: String)

    /** 같은 말 묶음: 앞 단어가 대표 */
    private val SYN = listOf(
        listOf("블랙", "검정", "검은", "black"), listOf("화이트", "흰", "흰색", "white"), listOf("아이보리", "크림", "ivory"),
        listOf("네이비", "남색", "navy"), listOf("그레이", "회색", "차콜", "멜란지", "gray", "grey"), listOf("베이지", "샌드", "beige"),
        listOf("브라운", "갈색", "카멜", "모카", "brown"), listOf("카키", "올리브", "khaki"), listOf("레드", "빨강", "빨간", "red"),
        listOf("블루", "파랑", "파란", "하늘색", "스카이블루", "blue"), listOf("핑크", "분홍", "pink"), listOf("그린", "초록", "green"),
        listOf("옐로우", "노랑", "노란", "yellow"), listOf("퍼플", "보라", "라벤더", "purple"), listOf("오렌지", "주황", "orange"),
        listOf("오버핏", "오버사이즈", "루즈핏", "루즈", "박시", "오버"), listOf("슬림핏", "슬림", "스키니", "타이트"),
        listOf("와이드", "와이드핏", "통바지"), listOf("레귤러", "레귤러핏", "스탠다드"), listOf("크롭", "크롭트", "숏기장"), listOf("롱", "롱기장", "맥시"),
        listOf("셔츠", "남방", "shirt"), listOf("티셔츠", "티", "반팔티", "긴팔티", "tee"), listOf("반팔", "숏슬리브", "하프슬리브"), listOf("긴팔", "롱슬리브"), listOf("맨투맨", "스웨트셔츠", "스웻셔츠", "sweatshirt"),
        listOf("후드", "후디", "후드티", "hoodie"), listOf("니트", "스웨터", "knit"), listOf("가디건", "카디건", "cardigan"),
        listOf("자켓", "재킷", "jacket"), listOf("블레이저", "blazer"), listOf("코트", "coat"), listOf("패딩", "다운", "푸퍼", "padding"),
        listOf("원피스", "드레스", "dress"), listOf("스커트", "치마", "skirt"), listOf("청바지", "데님팬츠", "jeans"),
        listOf("슬랙스", "slacks"), listOf("바지", "팬츠", "pants"), listOf("조끼", "베스트", "vest"), listOf("블라우스", "blouse"),
        listOf("데님", "denim"), listOf("면", "코튼", "cotton"), listOf("린넨", "리넨", "linen"), listOf("울", "모직", "wool"),
        listOf("가죽", "레더", "leather"), listOf("스웨이드", "suede"), listOf("코듀로이", "골덴", "corduroy"), listOf("트위드", "tweed"),
        listOf("스트라이프", "줄무늬", "stripe"), listOf("체크", "check"), listOf("플라워", "꽃무늬", "floral"), listOf("도트", "땡땡이", "dot"),
        listOf("여성", "여자", "우먼", "women"), listOf("남성", "남자", "맨즈", "men"),
    )
    private val canon: Map<String, String> = SYN.flatMap { g -> g.map { it.lowercase() to g[0] } }.toMap()
    private val group: Map<String, List<String>> = SYN.associate { it[0] to it.map { s -> s.lowercase() } }

    fun canonical(word: String): String { val w = word.trim().lowercase(); return canon[w] ?: word.trim() }
    private fun variants(word: String): List<String> = group[canonical(word)] ?: listOf(word.trim().lowercase())

    /** 빈 값·겹침을 빼고 대표 말로 맞춘다. "네이비색" 같은 꼬리 '색'도 뗀다 */
    fun normalize(l: Look): Look {
        fun one(s: String): String {
            val t = s.trim(); val u = t.removeSuffix("색")
            return when { canon.containsKey(t.lowercase()) -> canonical(t); u.isNotBlank() -> canonical(u); else -> t }
        }
        fun many(xs: List<String>) = xs.flatMap { it.split(',', '/', '·') }.map { one(it) }.filter { it.isNotBlank() }.distinct().take(3)
        // "반팔 셔츠"처럼 두 단어면 마지막이 종류, 앞은 디테일
        val words = l.item.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val item = words.lastOrNull().orEmpty()
        return Look(one(item), many(l.colors), one(l.fit), one(l.material), one(l.style), many(words.dropLast(1) + l.details), one(l.gender))
    }

    /** 검색어 2개: 자세한 것(성별·색·핏·소재·종류) → 넓은 것(성별·스타일/색·종류) */
    fun queries(look: Look): List<String> {
        val l = normalize(look)
        if (l.item.isBlank()) return emptyList()
        val g = l.gender.takeIf { it == "여성" || it == "남성" }
        // 레귤러핏은 거의 모든 옷이라 검색어에 넣으면 오히려 좁아진다
        val fit = l.fit.takeIf { it.isNotBlank() && it != "레귤러" }
        val base = listOfNotNull(g, l.colors.firstOrNull(), fit, l.material.ifBlank { null })
        // 검색어가 짧으면 눈에 띄는 디테일(스트라이프·체크 등) 하나를 더한다
        val sharp = (base + listOfNotNull(l.details.firstOrNull()?.takeIf { base.size <= 2 }) + l.item).distinct().joinToString(" ")
        val wide = listOfNotNull(g, l.style.ifBlank { null } ?: l.colors.firstOrNull(), l.item).distinct().joinToString(" ")
        return listOf(sharp, wide).distinct()
    }

    /** 한 글자 말(울·면·티)은 앞 글자가 한글이면 다른 말의 일부(겨울·양면·니트티)라 안 친다 */
    private fun has(title: String, word: String) = word.isNotBlank() && variants(word).any { v ->
        if (v.length > 1) title.contains(v)
        else Regex("(?<![가-힣])" + Regex.escape(v)).containsMatchIn(title)
    }

    /** 상품 이름이 사진 옷과 얼마나 비슷한지(종류 3·색 2·핏 1.5·소재 1.5·스타일 1·디테일 1) */
    fun score(title: String, look: Look): Pair<Double, List<String>> {
        val l = normalize(look); val t = title.lowercase()
        var s = 0.0; val why = mutableListOf<String>()
        if (has(t, l.item)) { s += 3; why += "같은 ${l.item}" }
        l.colors.firstOrNull { has(t, it) }?.let { s += 2; why += it }
        if (has(t, l.fit)) { s += 1.5; why += l.fit }
        if (has(t, l.material)) { s += 1.5; why += l.material }
        if (has(t, l.style)) { s += 1.0; why += l.style }
        l.details.filter { has(t, it) }.take(2).forEach { s += 1.0; why += it }
        // 다른 성별 옷이면 뺀다
        val other = when (l.gender) { "여성" -> "남성"; "남성" -> "여성"; else -> "" }
        if (other.isNotEmpty() && has(t, other) && !has(t, l.gender)) s -= 2
        return s to why
    }

    fun band(price: Int): String = when {
        price <= 0 -> "가격 확인"
        price < 30000 -> "3만원 아래"
        price < 70000 -> "3~7만원"
        price < 150000 -> "7~15만원"
        else -> "15만원 넘게"
    }

    /** 화면에 보이는 가격대 이름(band 저장값은 한국어 그대로, byBand 가 비교한다) */
    fun bandShown(b: String): String = com.kekestudio.kimchi.tools.ToolText.tn(when (b) {
        "3만원 아래" -> com.kekestudio.kimchi.R.string.t_cm_b_30; "3~7만원" -> com.kekestudio.kimchi.R.string.t_cm_b_30_70
        "7~15만원" -> com.kekestudio.kimchi.R.string.t_cm_b_70_150; "15만원 넘게" -> com.kekestudio.kimchi.R.string.t_cm_b_150
        else -> com.kekestudio.kimchi.R.string.t_cm_b_check }) ?: b

    /** 점수 매겨 비슷한 순으로(같은 이름 빼고, 종류가 안 맞으면 빼고, 예산 넘으면 빼고) */
    fun rank(items: List<Item>, look: Look, budgetMax: Int = 0): List<Scored> {
        val seen = HashSet<String>()
        return items.mapNotNull { it ->
            val key = it.title.replace(Regex("\\s+"), "").take(28)
            if (!seen.add(key)) return@mapNotNull null
            if (budgetMax > 0 && it.price > budgetMax) return@mapNotNull null
            val (s, why) = score(it.title, look)
            if (why.none { w -> w.startsWith("같은 ") }) return@mapNotNull null
            Scored(it, s, why, band(it.price))
        }.sortedWith(compareByDescending<Scored> { it.score }.thenBy { if (it.item.price > 0) it.item.price else Int.MAX_VALUE })
    }

    /** 가격대마다 제일 비슷한 것 하나(싼 대부터) */
    fun byBand(ranked: List<Scored>): List<Scored> {
        val order = listOf("3만원 아래", "3~7만원", "7~15만원", "15만원 넘게")
        return order.mapNotNull { b -> ranked.firstOrNull { it.band == b } }
    }

    /** 카드에 붙일 짧은 이유: "비슷함 ★★★ · 같은 셔츠·네이비·오버핏" */
    fun why(s: Scored, look: Look): String {
        val max = 3 + 2 + (if (normalize(look).fit.isNotBlank()) 1.5 else 0.0) + (if (normalize(look).material.isNotBlank()) 1.5 else 0.0)
        val stars = when { s.score >= max * 0.8 -> "★★★"; s.score >= max * 0.55 -> "★★"; else -> "★" }
        return (com.kekestudio.kimchi.tools.ToolText.tn(com.kekestudio.kimchi.R.string.t_cm_similar, stars) ?: "비슷함 $stars") + " · " + s.why.take(4).joinToString("·")
    }
}
