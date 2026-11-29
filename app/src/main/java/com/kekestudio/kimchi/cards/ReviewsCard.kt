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

/** 카드 `reviews` 하나만 그린다 */
class ReviewsCard(private val h: CardHost) : CardRenderer {
    override val type = "reviews"
    override fun render(a: JSONObject): View = with(h.act) {

        val box = Ui.vbox(this)
        box.addView(text(tr(R.string.c_rv_head), 16f, c(R.color.ink), true), lp(MATCH, WRAP).apply { bottomMargin = dp(6) })
        val items = a.optJSONArray("items") ?: return box
        for (i in 0 until items.length()) {
            val p = items.getJSONObject(i)
            val card = Ui.vbox(this).apply {
                background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            card.addView(text("${i + 1} · [${p.optString("site")}] ${p.optString("product")}", 14f, c(R.color.ink), true).apply { maxLines = 2 })
            val stars = p.optInt("rating", 5).coerceIn(1, 5)
            card.addView(text("★".repeat(stars) + "☆".repeat(5 - stars), 16f, 0xFFF5A623.toInt(), true), lp(MATCH, WRAP).apply { topMargin = dp(4) })
            val edit = EditText(this).apply {
                setText(p.optString("text")); textSize = 14f; typeface = regular()
                background = round(c(R.color.bg), dp(10).toFloat()); setPadding(dp(10), dp(8), dp(10), dp(8))
                isEnabled = !p.optBoolean("posted")
            }
            card.addView(edit, lp(MATCH, WRAP).apply { topMargin = dp(6) })
            if (p.optBoolean("posted")) card.addView(text(tr(R.string.c_done_post), 13f, c(R.color.ok), true), lp(MATCH, WRAP).apply { topMargin = dp(6) })
            else {
                val r = Ui.hbox(this)
                r.addView(pill(tr(R.string.c_go_post), c(R.color.brand), 0xFFFFFFFF.toInt()) {
                    p.put("text", edit.text.toString()).put("posted", true); h.save(); h.refresh()
                    Browser.publishAllowed++
                    h.send(tr(R.string.c_ask_review, i + 1, p.optString("site"), p.optString("product"), stars.toString(), edit.text.toString(), p.optString("url")))
                }.apply { textSize = 13f; minHeight = dp(34) }, lp(WRAP, WRAP))
                r.addView(pill(tr(R.string.c_remove), c(R.color.bg), c(R.color.sub)) { p.put("posted", true).put("text", tr(R.string.c_removed_paren)); h.save(); h.refresh() }
                    .apply { textSize = 13f; minHeight = dp(34) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
                card.addView(r, lp(MATCH, WRAP).apply { topMargin = dp(8) })
            }
            box.addView(card, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        }
        return box
    
    }
}
