package com.kekestudio.kimchi.phone

import android.content.Context
import android.net.Uri
import com.kekestudio.kimchi.tr
import org.json.JSONObject

/** 주소 풀기·화질 고르기(안드로이드 없이 시험 가능한 부분) */
object YtLink {
    const val NOTICE = "개인 감상용 · 다시 올리기 금지"
    /** 화면용(고른 앱 언어) */
    fun notice(ctx: Context): String = ctx.tr(com.kekestudio.kimchi.R.string.p_notice)
    const val OFF_MESSAGE = "이 버전에서는 유튜브 영상 받기가 꺼져 있음. youtube_transcript 요약이나 ▶ 유튜브 앱 보기를 제안"

    data class Opt(val height: Int, val fps: Int, val codec: String, val idx: Int)

    fun idOf(v: String): String? {
        val t = v.trim()
        if (Regex("^[\\w-]{11}$").matches(t)) return t
        if (!Regex("(youtube\\.com|youtu\\.be|youtube-nocookie\\.com)", RegexOption.IGNORE_CASE).containsMatchIn(t)) return null
        return Regex("(?:[?&]v=|youtu\\.be/|shorts/|/live/|embed/|/v/)([\\w-]{11})(?![\\w-])").find(t)?.groupValues?.get(1)
    }

    fun heightOf(res: String?): Int = Regex("(\\d{3,4})p").find(res.orEmpty())?.groupValues?.get(1)?.toInt() ?: 0
    fun fpsOf(res: String?): Int = Regex("p(\\d{2})").find(res.orEmpty())?.groupValues?.get(1)?.toInt() ?: 30

    /** quality(best·1080·720·480·360) 이하에서 가장 높은 것. avc1(H.264) 우선(옛 폰도 재생), 없으면 아무 mp4 */
    fun pick(opts: List<Opt>, quality: String): Opt? {
        if (opts.isEmpty()) return null
        val cap = if (quality == "best") Int.MAX_VALUE else quality.filter { it.isDigit() }.toIntOrNull() ?: 720
        val pool = opts.filter { it.codec.startsWith("avc1") }.ifEmpty { opts }
        val under = pool.filter { it.height in 1..cap }
        return if (under.isNotEmpty()) under.maxWith(compareBy({ it.height }, { it.fps })) else pool.minBy { it.height }
    }

    /** Content-Range: bytes 0-99/1234 → 1234 */
    fun totalOf(cr: String?): Long? = cr?.substringAfter('/', "")?.trim()?.toLongOrNull()
}

/** 남의 영상(유튜브 등에서 받은 것)과 그걸로 만든 편집본 표시. 올리기·공유를 막는 데 쓴다 */
object OthersMedia {
    private const val KEY = "others_media"
    private fun map(ctx: Context): JSONObject = runCatching {
        JSONObject(ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).getString(KEY, "{}") ?: "{}")
    }.getOrElse { JSONObject() }

    @Synchronized fun mark(ctx: Context, uri: String, label: String) {
        val m = map(ctx).put(uri, label)
        while (m.length() > 300) m.remove(m.keys().next())
        ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).edit().putString(KEY, m.toString()).apply()
    }
    fun labelOf(ctx: Context, uri: String): String? = map(ctx).optString(uri).ifBlank { null }
    fun isOthers(ctx: Context, uri: String): Boolean = labelOf(ctx, uri) != null
    /** 편집본도 같은 출처로 */
    fun carry(ctx: Context, from: Uri, to: Uri?) { if (to != null) labelOf(ctx, from.toString())?.let { mark(ctx, to.toString(), it) } }

    const val BLOCK = "남의 영상은 올리거나 공유하지 않아요(개인 감상용)"
}
