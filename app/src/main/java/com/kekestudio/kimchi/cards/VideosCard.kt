package com.kekestudio.kimchi.cards

import android.view.Gravity
import android.view.View
import android.widget.EditText
import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.regular
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import org.json.JSONArray
import org.json.JSONObject

/** 카드 `videos` 하나만 그린다 */
class VideosCard(private val h: CardHost) : CardRenderer {
    override val type = "videos"
    override fun render(a: JSONObject): View = with(h.act) {

        val box = Ui.vbox(this)
        val items = a.optJSONArray("items") ?: return box
        // 머리: 제목 + [모두 요약] — 카드에 있는 영상 전부를 한 번에 내용 요약
        val head = Ui.hbox(this)
        head.addView(text(a.optString("title").ifEmpty { tr(R.string.c_video) }, 16f, c(R.color.ink), true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(0, WRAP, 1f))
        if (items.length() > 1) head.addView(pill(tr(R.string.c_sum_all), c(R.color.soft), c(R.color.ink)) {
            val list = (0 until items.length()).joinToString("\n") { k -> items.getJSONObject(k).let { v -> "${k + 1}) ${v.optString("title")} (${v.optString("url")})" } }
            h.send(tr(R.string.c_ask_video_sum_all, items.length()) + "\n" + list)
        }.apply { textSize = 13f; minHeight = dp(34); setPadding(dp(12), dp(5), dp(12), dp(5)) }, lp(WRAP, WRAP).apply { marginStart = dp(8) })
        box.addView(head, lp(MATCH, WRAP).apply { bottomMargin = dp(4) })
        for (i in 0 until items.length()) {
            val p = items.getJSONObject(i)
            val card = Ui.vbox(this).apply {
                background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
                setPadding(dp(10), dp(10), dp(10), dp(10))
                setOnClickListener { h.openUrl(p.optString("url")) }
            }
            val thumb = android.widget.FrameLayout(this)
            val iv = android.widget.ImageView(this).apply {
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                background = round(0xFF1A1A1A.toInt(), dp(12).toFloat()); clipToOutline = true
            }
            val videoUrl = p.optString("url")
            val thumbUrl = p.optString("image").takeIf { it.startsWith("http") || it.startsWith("//") }
                ?: videoUrl.takeIf { runCatching { java.net.URI(it).host }.getOrNull() in setOf("www.youtube.com", "m.youtube.com", "youtube.com", "youtu.be") }
                    ?.let { com.kekestudio.kimchi.tools.youtube.MyVideoDownloadTool().idOf(it) }
                    ?.let { "https://i.ytimg.com/vi/$it/mqdefault.jpg" }
            ImageLoad.into(iv, thumbUrl.orEmpty())
            thumb.addView(iv, android.widget.FrameLayout.LayoutParams(MATCH, dp(170)))
            p.optString("duration").takeIf { it.isNotBlank() }?.let {
                thumb.addView(text(it, 12f, 0xFFFFFFFF.toInt(), true).apply { background = round(0xCC000000.toInt(), dp(6).toFloat()); setPadding(dp(6), dp(2), dp(6), dp(2)) },
                    android.widget.FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(8), dp(8)) })
            }
            thumb.addView(text("${i + 1}", 13f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER; background = round(c(R.color.brand), dp(12).toFloat()) },
                android.widget.FrameLayout.LayoutParams(dp(24), dp(24)).apply { setMargins(dp(8), dp(8), 0, 0) })
            card.addView(thumb, lp(MATCH, dp(170)))
            card.addView(text(p.optString("title"), 15f, c(R.color.ink), true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(MATCH, WRAP).apply { topMargin = dp(8) })
            val meta = listOf(p.optString("channel"), p.optString("meta")).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotEmpty()) card.addView(text(meta, 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(2) })
            p.optString("note").takeIf { it.isNotBlank() }?.let { card.addView(text(it, 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(3) }) }
            val r = Ui.hbox(this)
            r.addView(pill(tr(R.string.c_yt_app), c(R.color.brand), 0xFFFFFFFF.toInt()) { h.openUrl(p.optString("url")) }.apply { textSize = 13f; minHeight = dp(34) }, lp(WRAP, WRAP))
            r.addView(pill(tr(R.string.c_sum_one), c(R.color.soft), c(R.color.ink)) { h.send(tr(R.string.c_ask_video_sum, i + 1, p.optString("title"), p.optString("url"))) }
                .apply { textSize = 13f; minHeight = dp(34) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
            if (com.kekestudio.kimchi.phone.YtLink.idOf(p.optString("url")) != null && com.kekestudio.kimchi.phone.YtDownload.enabled)
                r.addView(pill(tr(R.string.c_download), c(R.color.soft), c(R.color.ink)) { h.send(tr(R.string.c_ask_video_dl, i + 1, p.optString("title"), p.optString("url"))) }
                    .apply { textSize = 13f; minHeight = dp(34) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
            card.addView(r, lp(MATCH, WRAP).apply { topMargin = dp(8) })
            box.addView(card, lp(MATCH, WRAP).apply { topMargin = dp(10) })
        }
        return box
    
    }
}
