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

/** 카드 `deliveries` 하나만 그린다 */
class DeliveriesCard(private val h: CardHost) : CardRenderer {
    override val type = "deliveries"
    override fun render(a: JSONObject): View = with(h.act) {

        val box = Ui.vbox(this)
        box.addView(text("📦 " + a.optString("title").ifEmpty { tr(R.string.c_delivery) }, 16f, c(R.color.ink), true), lp(MATCH, WRAP).apply { bottomMargin = dp(6) })
        val items = a.optJSONArray("items") ?: return box
        for (i in 0 until items.length()) {
            val p = items.getJSONObject(i)
            val st = p.optString("status")
            val color = when { st.contains("완료") || st.contains("확정") -> c(R.color.ok); st.contains("배송") || st.contains("도착") || st.contains("출") -> 0xFF1E6BFF.toInt(); else -> c(R.color.sub) }
            val card = Ui.hbox(this).apply {
                gravity = Gravity.TOP; background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
                setPadding(dp(10), dp(10), dp(12), dp(10))
                setOnClickListener { p.optString("track").ifEmpty { p.optString("url") }.takeIf { it.isNotBlank() }?.let { h.send(CardAsk.delivery(p, it)) } }
            }
            val iv = android.widget.ImageView(this).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; background = round(c(R.color.soft), dp(12).toFloat()); clipToOutline = true }
            ImageLoad.into(iv, p.optString("image"))
            if (p.optString("image").isBlank()) iv.setImageResource(R.drawable.ic3_cart)
            card.addView(iv, lp(dp(72), dp(72)).apply { marginEnd = dp(10) })
            val info = Ui.vbox(this)
            info.addView(text(st.ifEmpty { tr(R.string.c_checking) }, 14f, color, true))
            listOf(p.optString("date"), p.optString("arrive")).filter { it.isNotBlank() }.distinct().joinToString(" · ").takeIf { it.isNotBlank() }?.let {
                info.addView(text("🗓️ $it", 13f, c(R.color.ink), true), lp(MATCH, WRAP).apply { topMargin = dp(2) })
            }
            info.addView(text((p.optString("source").takeIf { it.isNotBlank() }?.let { "[$it] " } ?: "") + p.optString("title"), 13f, c(R.color.sub)).apply { maxLines = 2 }, lp(MATCH, WRAP).apply { topMargin = dp(2) })
            if (p.optString("track").isNotBlank()) info.addView(pill(tr(R.string.c_track), c(R.color.bg), c(R.color.ink)) { h.send(CardAsk.delivery(p, p.optString("track"))) }
                .apply { textSize = 12f; minHeight = dp(30); setPadding(dp(12), dp(4), dp(12), dp(4)) }, lp(WRAP, WRAP).apply { topMargin = dp(6) })
            card.addView(info, lp(0, WRAP, 1f))
            box.addView(card, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        }
        return box
    
    }
}
