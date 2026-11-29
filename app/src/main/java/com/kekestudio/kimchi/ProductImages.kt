package com.kekestudio.kimchi

import org.json.JSONArray
import org.json.JSONObject

/** 상품 사진 주소 기억: AI 가 카드에 사진을 빠뜨리거나 잘못 옮겨도 뽑아 둔 원래 주소로 채운다 */
object ProductImages {
    private val siteArtwork = Regex("""/logo/|/sns_danawa\.|/(?:no[_-]?(?:img|image)|placeholder)[_./-]""", RegexOption.IGNORE_CASE)
    fun isPhoto(url: String) = (url.startsWith("https://") || url.startsWith("http://")) && !siteArtwork.containsMatchIn(url)

    private val byUrl = LinkedHashMap<String, String>()
    private val byTitle = LinkedHashMap<String, String>()

    private val byPath = LinkedHashMap<String, String>()
    private val titles = LinkedHashMap<String, String>()   // 원래 상품명 → 사진 (낱말 겹침 비교용)

    /** 주소 비교용: 물음표 뒤(추적 값)를 떼고 호스트+경로만. 경로가 상품을 가리키지 않는 주소(검색·광고 중계)는 쓰지 않는다 */
    fun pathKey(u: String): String? {
        val m = Regex("^https?://([^/?#]+)(/[^?#]*)").find(u) ?: return null
        val path = m.groupValues[2]
        if (!Regex("\\d{5,}").containsMatchIn(path)) return null
        return m.groupValues[1].removePrefix("www.").removePrefix("m.") + path
    }
    private fun words(t: String) = t.lowercase().split(Regex("[^0-9a-z가-힣]+")).filter { it.length >= 2 }.toSet()

    private fun key(t: String) = t.replace(Regex("[^0-9A-Za-z가-힣]"), "").lowercase()

    /** 추출 결과(JSON 문자열)를 그대로 돌려주면서 사진 주소를 기억 */
    fun remember(raw: String): String {
        runCatching {
            // 결과 모양이 셋이다: [상품…] 배열, {items:[…]}, {products:[…]}. 배열일 때 기억을 못 해 카드 사진이 비던 것을 고침
            val t = raw.trim()
            val o = if (t.startsWith("[")) JSONObject().put("items", JSONArray(t)) else JSONObject(t)
            val offerImage = if (o.has("product") && o.has("page")) o.optString("image") else ""
            val items = o.optJSONArray("items") ?: o.optJSONArray("products") ?: JSONArray()
            synchronized(this) {
                for (i in 0 until items.length()) {
                    val p = items.optJSONObject(i) ?: continue
                    val img = p.optString("image").ifBlank { offerImage }
                    if (!isPhoto(img)) continue
                    p.optString("url").takeIf { it.isNotBlank() }?.let { byUrl[it] = img; pathKey(it)?.let { k -> byPath[k] = img } }
                    p.optString("title").takeIf { it.length > 3 }?.let { byTitle[key(it)] = img; titles[it] = img }
                }
                while (byUrl.size > 400) byUrl.remove(byUrl.keys.first())
                while (byTitle.size > 400) byTitle.remove(byTitle.keys.first())
                while (byPath.size > 400) byPath.remove(byPath.keys.first())
                while (titles.size > 400) titles.remove(titles.keys.first())
            }
        }
        return raw
    }

    /** 카드 상품 하나의 사진을 기억해 둔 원래 주소로 맞춘다 */
    fun fill(p: JSONObject) = synchronized(this) {
        val url = p.optString("url"); val t = key(p.optString("title"))
        // AI 가 주소의 추적 값을 떼거나 상품명을 줄여 옮겨도 찾게: 경로만 비교 → 이름 낱말이 가장 많이 겹치는 상품
        val w = words(p.optString("title"))
        val known = byUrl[url]
            ?: pathKey(url)?.let { byPath[it] }
            ?: byTitle[t]
            ?: w.takeIf { it.size >= 3 }?.let { ws -> titles.entries.map { it to words(it.key).intersect(ws).size }.filter { it.second >= maxOf(3, ws.size * 2 / 3) }.maxByOrNull { it.second }?.first?.value }
            ?: t.takeIf { it.length >= 6 }?.let { k -> byTitle.entries.lastOrNull { it.key.contains(k) || k.contains(it.key) }?.value }
        val cur = p.optString("image")
        if (cur.isNotEmpty() && !isPhoto(cur)) p.remove("image")
        if (known != null && (!isPhoto(cur) || cur != known && byUrl[url] != null)) p.put("image", known)
    }
}
