package com.kekestudio.kimchi

import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** 웹페이지를 받아 글자만 뽑는다 */
object WebText {
    private val http = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).followRedirects(true).build()
    private const val ua = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130 Mobile Safari/537.36"

    /** 글자 뽑기 없이 본문 그대로(JSON API 용) */
    fun raw(url: String): String = http.newCall(Request.Builder().url(url).header("User-Agent", ua).build()).execute().use { it.body?.string().orEmpty() }

    fun fetch(url: String, mainOnly: Boolean = false): String {
        // 김치 화면이 앞에 있으면 숨은 요청 대신 앱 안 브라우저로 직접 열어 보이게 읽는다(크림 등 사이트도 그대로 보임)
        if (!Browser.headless && (url.startsWith("https://") || url.startsWith("http://")) &&
            CommandSession.bound?.tryAcquire() != false) {
            val r = runCatching { Browser.open(url) }.getOrNull()
            if (!r.isNullOrBlank()) return r.take(6000)
        }
        val req = Request.Builder().url(url).header("User-Agent", ua).header("Accept-Language", "ko-KR").build()
        http.newCall(req).execute().use { r ->
            var html = r.body?.string().orEmpty()
            // 네이버 검색: 위쪽 메뉴를 건너뛰고 결과 본문부터
            if (mainOnly) listOf("id=\"main_pack\"", "id=\"ct\"", "class=\"api_subject_bx").map { html.indexOf(it) }.filter { it > 0 }.minOrNull()?.let { html = html.substring(it) }
            return htmlToText(html).take(5000).ifEmpty { "빈 페이지(${r.code})" }
        }
    }

    private fun htmlToText(html: String): String = html
        .replace(Regex("(?is)<(script|style|noscript|svg)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?i)<br\\s*/?>|</(p|div|li|h\\d|tr)>"), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex("\\n\\s*\\n+"), "\n")
        .trim()
}
