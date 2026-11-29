package com.kekestudio.kimchi

import android.content.Context
import com.kekestudio.kimchi.Prefs.mcpToken
import com.kekestudio.kimchi.Prefs.mcpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** 외부 크롬(Playwright MCP) 연결 확인. 5분 동안 결과를 기억한다 */
object ExternalChrome {
    private val http = OkHttpClient.Builder().callTimeout(6, TimeUnit.SECONDS).build()
    @Volatile private var checkedAt = 0L
    @Volatile private var ok = false

    fun alive(ctx: Context): Boolean {
        if (ctx.mcpUrl.isBlank() || ctx.mcpToken.isBlank()) return false
        if (System.currentTimeMillis() - checkedAt < 5 * 60_000) return ok
        ok = runCatching {
            val body = """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"kimchi","version":"1"}}}"""
            http.newCall(Request.Builder().url(ctx.mcpUrl)
                .header("Authorization", "Bearer " + ctx.mcpToken)
                .header("Accept", "application/json, text/event-stream")
                .post(body.toRequestBody("application/json".toMediaType())).build()).execute().use { it.code in 200..299 }
        }.getOrDefault(false)
        checkedAt = System.currentTimeMillis()
        return ok
    }

    fun reset() { checkedAt = 0 }
}
