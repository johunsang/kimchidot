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

/** 카드 `places`: 약국·병원·주유소·가게 같은 장소 목록. 줄마다 지도 보기·길안내 — 둘 다 브라우저로 넘기지 않고 대화에 카드로 답한다 */
class PlacesCard(private val h: CardHost) : CardRenderer {
    override val type = "places"
    override fun render(a: JSONObject): View = with(h.act) {
        val box = Ui.vbox(this)
        box.addView(text("📍 " + a.optString("title").ifEmpty { tr(R.string.c_place) }, 16f, c(R.color.ink), true), lp(MATCH, WRAP).apply { bottomMargin = dp(2) })
        a.optString("subtitle").takeIf { it.isNotBlank() }?.let { box.addView(text(it, 12f, c(R.color.sub))) }
        val items = a.optJSONArray("items") ?: return box
        for (i in 0 until items.length()) {
            val p = items.getJSONObject(i)
            val card = Ui.vbox(this).apply {
                background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            val head = Ui.hbox(this).apply { gravity = Gravity.CENTER_VERTICAL }
            head.addView(text("${i + 1}", 12f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER; background = round(c(R.color.brand), dp(11).toFloat()) }, lp(dp(22), dp(22)).apply { marginEnd = dp(8) })
            head.addView(text(MapLinks.name(p), 15f, c(R.color.ink), true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(0, WRAP, 1f))
            p.optString("category").takeIf { it.isNotBlank() }?.let { head.addView(text(com.kekestudio.kimchi.tools.Words.t(it), 12f, c(R.color.sub)), lp(WRAP, WRAP).apply { marginStart = dp(6) }) }
            card.addView(head, lp(MATCH, WRAP))
            val open = p.optString("open")
            val openColor = when { open.contains("중") || open.contains("24") -> c(R.color.ok); open.contains("종료") || open.contains("휴무") -> c(R.color.brand); else -> c(R.color.sub) }
            listOf(open, p.optString("hours")).filter { it.isNotBlank() }.joinToString(" · ").replace(Regex("\\s*\\|\\s*"), " · ").takeIf { it.isNotBlank() }?.let {
                card.addView(text("🕘 " + com.kekestudio.kimchi.tools.Words.t(it), 13f, openColor, true), lp(MATCH, WRAP).apply { topMargin = dp(4) })
            }
            p.optString("address").takeIf { it.isNotBlank() }?.let { card.addView(text(it, 13f, c(R.color.sub)).apply { maxLines = 2 }, lp(MATCH, WRAP).apply { topMargin = dp(2) }) }
            // extra: 주유소면 기름값(⛽), 그 밖에는 곳별 별점(★). 별점이 여기 있으면 아래 줄에 또 쓰지 않는다(2026-11-20: 식당에 주유소 그림·별점 두 번)
            // extra 가 주소를 그대로 되풀이하면 뺀다(2026-11-20 검수: 약국 카드에 같은 주소 두 줄)
            val addrKey = p.optString("address").filter { it.isLetterOrDigit() }.take(14)
            val extra = p.optString("extra").replace("|", " · ").let { e -> if (addrKey.length >= 8 && e.filter { it.isLetterOrDigit() }.contains(addrKey)) "" else e }
            val fuel = Regex("휘발유|경유|LPG|등유|고급유").containsMatchIn(extra)
            val rated = !fuel && Regex("\\d\\.\\d").containsMatchIn(extra)
            if (extra.isNotBlank()) card.addView(text((if (fuel) "⛽ " else if (rated) "★ " else "") + extra, 13f, c(R.color.ink), true), lp(MATCH, WRAP).apply { topMargin = dp(3) })
            val meta = listOfNotNull(p.optString("rating").takeIf { it.isNotBlank() && !rated }?.let { "★ $it" },
                p.optString("reviews").takeIf { it.isNotBlank() && !rated }?.let { tr(R.string.c_reviews_n, it) }, p.optString("distance").takeIf { it.isNotBlank() })
            if (meta.isNotEmpty()) card.addView(text(meta.joinToString(" · "), 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(2) })
            p.optString("note").takeIf { it.isNotBlank() }?.let { card.addView(text(it, 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(3) }) }
            val r = Ui.hbox(this)
            fun btn(s: String, fill: Int, fg: Int, f: () -> Unit) = pill(s, fill, fg) { f() }.apply { textSize = 13f; minHeight = dp(34); setPadding(dp(12), dp(5), dp(12), dp(5)) }
            r.addView(btn(tr(R.string.c_map_view), c(R.color.bg), c(R.color.ink)) { h.send(MapLinks.mapAsk(p)) })   // 브라우저를 열지 않고 대화에 지도 카드로
            r.addView(btn(tr(R.string.c_directions), c(R.color.brand), 0xFFFFFFFF.toInt()) { MapLinks.directions(h, p) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
            p.optString("url").takeIf { it.isNotBlank() }?.let { u ->
                // 자세히도 브라우저를 열지 않는다: 그 곳의 메뉴·가격·후기를 읽어 대화에 답한다
                r.addView(btn(tr(R.string.c_more), c(R.color.bg), c(R.color.ink)) { h.send(MapLinks.moreAsk(p, u)) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
            }
            card.addView(r, lp(MATCH, WRAP).apply { topMargin = dp(8) })
            box.addView(card, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        }
        a.optString("note").takeIf { it.isNotBlank() }?.let { box.addView(text(it, 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(6) }) }
        return box
    }
}
