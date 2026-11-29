package com.kekestudio.kimchi

import android.content.Context
import com.kekestudio.kimchi.Prefs.gptKey
import com.kekestudio.kimchi.Prefs.oauthLoggedIn
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** 지금 로그인(또는 API 키)으로 쓸 수 있는 모델 목록 */
object ModelList {
    /** 로그인 전에도 고를 수 있는 최신 GPT (2026-11 기준). 로그인하면 실제 목록을 더한다 */
    val DEFAULTS = listOf("gpt-6.1-terra", "gpt-6.1-sol", "gpt-6-astra", "gpt-5.6-sol", "gpt-5.5")

    private val http = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    fun fetch(ctx: Context): List<String> {
        val bearer = when {
            ctx.oauthLoggedIn -> OAuthManager.validAccessToken(ctx)
            ctx.gptKey.isNotEmpty() -> ctx.gptKey
            else -> null
        } ?: return emptyList()
        val req = Request.Builder().url("https://api.openai.com/v1/models")
            .addHeader("Authorization", "Bearer $bearer").get().build()
        return runCatching {
            http.newCall(req).execute().use { r ->
                val o = JSONObject(r.body?.string().orEmpty())
                val arr = o.optJSONArray("models") ?: o.optJSONArray("data") ?: return emptyList()
                (0 until arr.length()).mapNotNull {
                    val m = arr.getJSONObject(it)
                    val id = m.optString("slug", m.optString("id"))
                    // 대화용 모델만(그림·음성·임베딩 제외)
                    if (m.optString("visibility", "list") != "list" || id.isEmpty()) null
                    else if (Regex("embed|whisper|tts|dall|image|audio|realtime|moderation|transcribe|search").containsMatchIn(id)) null
                    else id
                }
            }
        }.getOrElse { emptyList() }
    }
}
