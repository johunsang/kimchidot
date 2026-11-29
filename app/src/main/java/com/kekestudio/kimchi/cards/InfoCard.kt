package com.kekestudio.kimchi.cards

import android.view.Gravity
import android.view.View
import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import org.json.JSONObject

/** 정보 카드: 제목 + 아이콘·항목·값 줄들(날씨·주가·일정·요약 등 다른 카드가 없을 때) */
class InfoCard(private val h: CardHost) : CardRenderer {
    override val type = "info"
    override fun render(a: JSONObject): View = with(h.act) {
        val card = Ui.vbox(this).apply { background = round(c(R.color.card), dp(20).toFloat()); setPadding(dp(14), dp(14), dp(14), dp(14)) }
        // 머리: 그림 칸 + 제목(+작은 부제)
        val head = Ui.hbox(this)
        head.addView(text(a.optString("icon").ifBlank { "📌" }, 20f).apply { gravity = Gravity.CENTER; background = round(c(R.color.soft), dp(12).toFloat()) }, lp(dp(40), dp(40)).apply { marginEnd = dp(10) })
        val ht = Ui.vbox(this)
        ht.addView(text(a.optString("title"), 16f, c(R.color.ink), true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
        a.optString("subtitle").takeIf { it.isNotBlank() }?.let { ht.addView(text(com.kekestudio.kimchi.tools.Words.t(it), 12f, c(R.color.sub)).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }) }
        head.addView(ht, lp(0, WRAP, 1f)); card.addView(head)
        val rows = a.optJSONArray("rows")
        val all = if (rows == null) emptyList() else (0 until rows.length()).map { rows.getJSONObject(it) }
        // 첫 줄 값이 짧은 숫자면 크게(기온·가격·환율·남은 시간)
        val hero = all.firstOrNull()?.takeIf { r -> r.optString("value").let { v -> v.length <= 14 && v.any { ch -> ch.isDigit() } } }
        hero?.let { r ->
            card.addView(text(r.optString("value"), 30f, c(R.color.ink), true), lp(MATCH, WRAP).apply { topMargin = dp(12) })
            card.addView(text(r.optString("label"), 13f, c(R.color.sub)))
        }
        // 나머지: 짧은 값은 2칸 타일(작은 이름 위·굵은 값 아래), 긴 값은 한 줄 전체
        val rest = if (hero != null) all.drop(1) else all
        var line: android.widget.LinearLayout? = null
        fun tile(r: JSONObject) = Ui.vbox(this).apply {
            background = round(c(R.color.soft), dp(14).toFloat()); setPadding(dp(12), dp(10), dp(12), dp(10))
            addView(text((r.optString("icon").takeIf { it.isNotBlank() }?.let { "$it " } ?: "") + r.optString("label"), 12f, c(R.color.sub)).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            addView(text(r.optString("value"), 15f, c(R.color.ink), true), lp(MATCH, WRAP).apply { topMargin = dp(2) })
        }
        rest.forEach { r ->
            if (r.optString("value").length > 14) { line = null; card.addView(tile(r), lp(MATCH, WRAP).apply { topMargin = dp(8) }) }
            else {
                val l = line
                if (l == null) { val n = Ui.hbox(this).apply { gravity = Gravity.TOP }; n.addView(tile(r), lp(0, WRAP, 1f)); card.addView(n, lp(MATCH, WRAP).apply { topMargin = dp(8) }); line = n }
                else { l.addView(tile(r), lp(0, WRAP, 1f).apply { marginStart = dp(8) }); line = null }
            }
        }
        // 혼자 남은 타일은 반 칸만 차지하게 빈 칸을 채운다
        line?.addView(View(this), lp(0, 1, 1f).apply { marginStart = dp(8) })
        a.optString("note").takeIf { it.isNotBlank() }?.let { card.addView(text(it, 13f, c(R.color.sub)).apply { background = round(c(R.color.soft), dp(12).toFloat()); setPadding(dp(12), dp(8), dp(12), dp(8)) }, lp(MATCH, WRAP).apply { topMargin = dp(8) }) }
        a.optString("url").takeIf { it.isNotBlank() }?.let { u ->
            card.addView(Ui.run { this@with.pill(a.optString("url_label").ifBlank { this@with.tr(R.string.c_details) }, c(R.color.ink), c(R.color.bg)) { if (CardAsk.isVideo(u)) h.openUrl(u) else h.send(CardAsk.more(a.optString("title"), u)) } }, lp(MATCH, WRAP).apply { topMargin = dp(10) })
        }
        card
    }
}
