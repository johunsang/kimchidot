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

/** 카드 `links` 하나만 그린다 */
class LinksCard(private val h: CardHost) : CardRenderer {
    override val type = "links"
    override fun render(a: JSONObject): View = with(h.act) {

        val box = Ui.vbox(this)
        val mail = a.optString("type") == "mails"
        box.addView(text((if (mail) "✉️ " else "📰 ") + a.optString("title").ifEmpty { tr(if (mail) R.string.c_mail else R.string.c_results) }, 16f, c(R.color.ink), true), lp(MATCH, WRAP).apply { bottomMargin = dp(6) })
        val items = a.optJSONArray("items") ?: return box
        for (i in 0 until items.length()) {
            val p = items.getJSONObject(i)
            val card = Ui.vbox(this).apply {
                background = round(c(R.color.card), dp(20).toFloat())
                elevation = 0f; setPadding(dp(14), dp(12), dp(14), dp(12))
                setOnClickListener { p.optString("url").let { u -> if (CardAsk.isVideo(u)) h.openUrl(u) else h.send(CardAsk.read(p, u)) } }
            }
            val meta = listOf(p.optString("source"), p.optString("time")).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotEmpty()) card.addView(text("${i + 1}  ·  $meta", 12f, c(R.color.sub), true))
            card.addView(text(p.optString("title"), 15f, c(R.color.ink), true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END },
                lp(MATCH, WRAP).apply { topMargin = dp(3) })
            p.optString("summary").takeIf { it.isNotBlank() }?.let {
                card.addView(text(it, 13f, c(R.color.sub)).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(MATCH, WRAP).apply { topMargin = dp(4) })
            }
            val r = Ui.hbox(this)
            r.addView(pill(if (p.optString("url").let { it.contains("youtube.com") || it.contains("youtu.be") }) tr(R.string.c_yt_app) else tr(R.string.c_open), c(R.color.bg), c(R.color.ink)) { p.optString("url").let { u -> if (CardAsk.isVideo(u)) h.openUrl(u) else h.send(CardAsk.read(p, u)) } }
                .apply { textSize = 13f; minHeight = dp(34); setPadding(dp(14), dp(5), dp(14), dp(5)) })
            r.addView(pill(tr(if (mail) R.string.c_read_summary else R.string.c_more), c(R.color.me), c(R.color.ink)) { h.send(tr(if (mail) R.string.c_ask_mail else R.string.c_ask_detail, i + 1, p.optString("title"), p.optString("url"))) }
                .apply { textSize = 13f; minHeight = dp(34); setPadding(dp(14), dp(5), dp(14), dp(5)) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
            card.addView(r, lp(MATCH, WRAP).apply { topMargin = dp(8) })
            box.addView(card, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        }
        return box
    
    }
}
