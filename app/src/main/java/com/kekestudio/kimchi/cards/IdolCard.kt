package com.kekestudio.kimchi.cards

import android.view.Gravity
import android.view.View
import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import org.json.JSONObject

/** 카드 `idol`: 사진·이름·일정 줄(아이콘·날짜·D-day·이름·장소, 누르면 원문)·앨범 줄·버튼(뮤비·예매 화면·최애로) */
class IdolCard(private val h: CardHost) : CardRenderer {
    override val type = "idol"

    override fun render(a: JSONObject): View = with(h.act) {
        val box = Ui.vbox(this)
        val head = Ui.hbox(this)
        a.optString("image").takeIf { it.isNotBlank() }?.let { u ->
            val iv = android.widget.ImageView(this).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; background = round(0xFF1A1A1A.toInt(), dp(12).toFloat()); clipToOutline = true }
            ImageLoad.into(iv, u)
            head.addView(iv, lp(dp(64), dp(64)).apply { marginEnd = dp(10) })
        }
        val hv = Ui.vbox(this)
        hv.addView(text(a.optString("title").ifEmpty { "🎤 " + a.optString("name") }, 16f, c(R.color.ink), true).apply { maxLines = 2 })
        a.optString("sub").takeIf { it.isNotBlank() }?.let { hv.addView(text(it, 12f, c(R.color.sub)).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }) }
        a.optString("source").takeIf { it.isNotBlank() }?.let { hv.addView(text(com.kekestudio.kimchi.tools.Words.t(it), 11f, c(R.color.sub)).apply { maxLines = 1 }) }
        head.addView(hv, lp(0, WRAP, 1f))
        box.addView(head, lp(MATCH, WRAP))

        val items = a.optJSONArray("items")
        if (items != null) for (i in 0 until items.length()) {
            val r = items.getJSONObject(i)
            val row = Ui.hbox(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = round(c(R.color.card), dp(20).toFloat())
                setPadding(dp(10), dp(8), dp(10), dp(8))
                r.optString("link").takeIf { it.isNotBlank() }?.let { u -> setOnClickListener { if (CardAsk.isVideo(u)) h.openUrl(u) else h.send(if (r.optString("kind") == "ticket") CardAsk.ticket(r, u) else CardAsk.read(r, u)) } }
            }
            row.addView(text(r.optString("icon"), 18f), lp(dp(28), WRAP))
            val dv = Ui.vbox(this).apply { gravity = Gravity.CENTER_HORIZONTAL }
            dv.addView(text(r.optString("date"), 12f, c(R.color.ink), true))
            r.optString("time").takeIf { it.isNotBlank() }?.let { dv.addView(text(it, 11f, c(R.color.sub))) }
            row.addView(dv, lp(dp(62), WRAP).apply { marginEnd = dp(6) })
            val tv = Ui.vbox(this)
            tv.addView(text(r.optString("title"), 13f, c(R.color.ink)).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            r.optString("place").takeIf { it.isNotBlank() }?.let { tv.addView(text(it, 11f, c(R.color.sub)).apply { maxLines = 2 }) }
            row.addView(tv, lp(0, WRAP, 1f))
            r.optString("dday").takeIf { it.isNotBlank() }?.let {
                row.addView(text(it, 11f, 0xFFFFFFFF.toInt(), true).apply { background = round(c(R.color.brand), dp(8).toFloat()); setPadding(dp(6), dp(2), dp(6), dp(2)) }, lp(WRAP, WRAP).apply { marginStart = dp(4) })
            }
            box.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        }

        // 앨범: 표지 가로 줄(누르면 음원 페이지)
        val albums = a.optJSONArray("albums")
        if (albums != null && albums.length() > 0) {
            val strip = Ui.hbox(this).apply { gravity = Gravity.TOP }
            for (i in 0 until albums.length()) albums.getJSONObject(i).let { al ->
                val col = Ui.vbox(this).apply { al.optString("link").takeIf { it.isNotBlank() }?.let { u -> setOnClickListener { if (CardAsk.isVideo(u)) h.openUrl(u) else h.send(CardAsk.read(al, u)) } } }
                val iv = android.widget.ImageView(this).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; background = round(0xFF1A1A1A.toInt(), dp(10).toFloat()); clipToOutline = true }
                ImageLoad.into(iv, al.optString("image"))
                col.addView(iv, lp(dp(84), dp(84)))
                col.addView(text("💿 " + al.optString("title"), 11f, c(R.color.ink)).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(dp(84), WRAP))
                col.addView(text(al.optString("date").replace("-", "."), 10f, c(R.color.sub)))
                strip.addView(col, lp(dp(84), WRAP).apply { marginEnd = dp(8) })
            }
            box.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(strip) }, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        }

        val btns = a.optJSONArray("buttons")
        if (btns != null && btns.length() > 0) {
            val r = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
            for (i in 0 until btns.length()) btns.getJSONObject(i).let { b ->
                r.addView(pill(b.optString("label"), c(R.color.me), c(R.color.ink)) {
                    b.optString("url").takeIf { it.isNotBlank() }?.let { if (CardAsk.isVideo(it)) h.openUrl(it) else h.send(CardAsk.more(b.optString("label"), it)) } ?: b.optString("send").takeIf { it.isNotBlank() }?.let { h.send(it) }
                }.apply { textSize = 12f; minHeight = dp(32) }, lp(WRAP, WRAP).apply { marginEnd = dp(6) })
            }
            box.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(r) }, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        }
        return box
    }
}
