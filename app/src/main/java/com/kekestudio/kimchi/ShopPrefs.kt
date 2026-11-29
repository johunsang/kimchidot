package com.kekestudio.kimchi

import android.content.Context
import android.webkit.CookieManager
import org.json.JSONObject

/** 자주 가는 쇼핑몰 기억: 고른 상품·주문한 곳을 세고, 로그인된 곳을 더해 순위를 만든다 */
object ShopPrefs {
    private const val KEY = "shop_counts"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)

    /** 주소·이름 → 쇼핑몰 이름 */
    fun market(urlOrName: String): String? {
        val u = urlOrName.lowercase()
        return when {
            "coupang" in u || "쿠팡" in u -> "쿠팡"
            "naver" in u || "smartstore" in u || "네이버" in u -> "네이버"
            "gmarket" in u || "g마켓" in u || "지마켓" in u -> "G마켓"
            "11st" in u || "11번가" in u -> "11번가"
            "musinsa" in u || "무신사" in u -> "무신사"
            "oliveyoung" in u || "올리브영" in u -> "올리브영"
            "daiso" in u || "다이소" in u -> "다이소몰"
            "kream" in u -> "KREAM"
            "kurly" in u || "컬리" in u -> "컬리"
            "aliexpress" in u || "알리익스프레스" in u || u.trim() == "알리" -> "알리"
            "temu" in u || "테무" in u -> "테무"
            else -> null
        }
    }

    private val LOGIN = mapOf(
        "쿠팡" to ("https://coupang.com" to "CT_AT"), "네이버" to ("https://naver.com" to "NID_AUT"),
        "G마켓" to ("https://gmarket.co.kr" to "user%5Finfo"), "11번가" to ("https://11st.co.kr" to ""), "무신사" to ("https://musinsa.com" to ""),
        "올리브영" to ("https://oliveyoung.co.kr" to ""), "다이소몰" to ("https://www.daisomall.co.kr" to ""),
        "알리" to ("https://aliexpress.com" to ""), "테무" to ("https://www.temu.com" to "user_uin"))

    fun loggedIn(m: String): Boolean {
        val (host, key) = LOGIN[m] ?: return false
        val c = runCatching { CookieManager.getInstance().getCookie(host).orEmpty() }.getOrDefault("")
        return key.isNotEmpty() && c.contains("$key=")
    }

    fun counts(ctx: Context): JSONObject = JSONObject(sp(ctx).getString(KEY, "{}"))

    /** 고름 1점, 장바구니 2점, 주문 3점 */
    fun bump(ctx: Context, urlOrName: String, points: Int = 1) {
        val m = market(urlOrName) ?: return
        val o = counts(ctx); o.put(m, o.optInt(m) + points)
        sp(ctx).edit().putString(KEY, o.toString()).apply()
    }

    /** 기록 지우기('내 취향' 화면). 로그인 점수는 남는다 */
    fun forget(ctx: Context, m: String) {
        val o = counts(ctx); o.remove(m); sp(ctx).edit().putString(KEY, o.toString()).apply()
    }

    /** 순위(점수 + 로그인 5점) */
    fun ranking(ctx: Context): List<Pair<String, Int>> {
        val o = counts(ctx)
        val names = (o.keys().asSequence().toSet() + LOGIN.keys)
        return names.map { it to (o.optInt(it) + if (loggedIn(it)) 5 else 0) }.filter { it.second > 0 }.sortedByDescending { it.second }
    }

    fun profileText(ctx: Context): String {
        val r = ranking(ctx)
        if (r.isEmpty()) return "아직 자주 가는 쇼핑몰 기록이 없음(로그인된 곳도 없음). 쿠팡·네이버 쇼핑을 기본으로 보고, 사용자에게 주로 어디서 사는지 한 번 물어볼 것"
        return "자주 가는 쇼핑몰 순위: " + r.joinToString(" > ") { (m, s) -> "$m(${s}점${if (loggedIn(m)) "·로그인됨" else ""})" }
    }

    /** 대화 지시문에 넣을 한 줄 */
    fun promptLine(ctx: Context): String {
        val r = ranking(ctx).take(3); if (r.isEmpty()) return ""
        return "사용자가 자주 가는 쇼핑몰: " + r.joinToString(" > ") { it.first } + " (쇼핑몰을 말하지 않으면 1순위에서 먼저 찾고 주문까지)"
    }
}
