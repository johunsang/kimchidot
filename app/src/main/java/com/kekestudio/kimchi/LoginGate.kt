package com.kekestudio.kimchi

import android.webkit.CookieManager

/**
 * 로그인이 필요한 곳(메일·주문목록·노션 등)은 들어가기 전에 로그인 쿠키부터 확인한다.
 * 로그인 안 돼 있으면 접속하지 않고 "로그인 안 됨"이라고만 말하게 한다(헛걸음·시간 초과 방지).
 */
object LoginGate {
    private data class G(val name: String, val url: Regex, val cookieHosts: List<String>, val keys: List<String>)
    private val GATES = listOf(
        G("네이버 메일", Regex("mail\\.naver\\.com"), listOf("https://naver.com", "https://www.naver.com"), listOf("NID_AUT")),
        G("네이버 페이·주문", Regex("pay\\.naver\\.com|order\\.pay\\.naver"), listOf("https://naver.com"), listOf("NID_AUT")),
        G("지메일", Regex("mail\\.google\\.com"), listOf("https://google.com", "https://mail.google.com", "https://accounts.google.com"), listOf("SID", "__Secure-1PSID")),
        G("쿠팡 주문목록", Regex("mc\\.coupang\\.com/ssr/mobile/order|cart\\.coupang\\.com"), listOf("https://coupang.com", "https://www.coupang.com"), listOf("CT_AT")),
        G("노션", Regex("notion\\.so/new|app\\.notion\\.com"), listOf("https://app.notion.com", "https://www.notion.so"), listOf("token_v2")),
    )

    /** 막아야 하면 그 이유 글, 괜찮으면 null */
    fun check(url: String): String? {
        val g = GATES.firstOrNull { it.url.containsMatchIn(url) } ?: return null
        val cm = CookieManager.getInstance()
        val cookie = g.cookieHosts.joinToString(";") { runCatching { cm.getCookie(it).orEmpty() }.getOrDefault("") }
        if (g.keys.any { cookie.contains("$it=") }) return null
        return "${g.name} 로그인이 안 돼 있음 → 접속하지 않았음. 사용자에게 '${g.name} 로그인이 안 돼 있어요. 🔗 연결에서 로그인해 주세요'라고만 짧게 말하고 멈출 것(다른 사이트로 대신 찾지 말 것)"
    }
}
