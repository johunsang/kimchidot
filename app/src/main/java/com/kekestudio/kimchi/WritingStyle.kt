package com.kekestudio.kimchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 내 문체: 사용자가 실제로 쓴 글(스레드 등)에서 말투·길이·줄바꿈·이모지·해시태그 습관을 뽑아 폰에 보관.
 * 초안을 쓸 때 김치 지시문에 들어가 "내가 쓴 것처럼" 쓰게 한다.
 */
object WritingStyle {
    private const val KEY = "writing_style"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun all(ctx: Context): JSONObject = runCatching { JSONObject(sp(ctx).getString(KEY, "{}")) }.getOrDefault(JSONObject())

    fun save(ctx: Context, platform: String, guide: String, samples: List<String>, count: Int) {
        val o = all(ctx)
        o.put(platform, JSONObject().put("guide", guide.take(2500)).put("samples", JSONArray(samples.take(4).map { it.take(400) }))
            .put("count", count).put("at", System.currentTimeMillis()))
        sp(ctx).edit().putString(KEY, o.toString()).apply()
    }

    fun clear(ctx: Context, platform: String) { val o = all(ctx); o.remove(platform); sp(ctx).edit().putString(KEY, o.toString()).apply() }

    private fun label(p: String) = when (p) { "threads" -> "스레드"; "instagram" -> "인스타그램"; "blog" -> "블로그"; else -> p }

    /** 지시문에 넣을 글(없으면 빈 글) */
    fun prompt(ctx: Context): String {
        val o = all(ctx); if (o.length() == 0) return ""
        val sb = StringBuilder("\n[내 문체 — 글 초안(스레드·인스타·블로그·댓글)은 반드시 이 문체로, 내가 직접 쓴 것처럼]\n")
        o.keys().forEach { k ->
            val s = o.optJSONObject(k) ?: return@forEach
            sb.append("· ${label(k)}(내 글 ${s.optInt("count")}개에서 배움):\n").append(s.optString("guide")).append("\n")
            val ex = s.optJSONArray("samples") ?: JSONArray()
            for (i in 0 until minOf(2, ex.length())) sb.append("  예시: ").append(ex.optString(i).replace("\n", " / ").take(200)).append("\n")
        }
        return sb.toString()
    }
}
