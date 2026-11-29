package com.kekestudio.kimchi.cards

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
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

/** 카드 `products` 하나만 그린다 */
class ProductsCard(private val h: CardHost) : CardRenderer {
    override val type = "products"
    private fun won(n: Int) = h.act.tr(R.string.c_won, String.format("%,d", n))

    override fun render(a: JSONObject): View = Ui.vbox(h.act).also { draw(a, it) }

    private fun draw(a: JSONObject, box: LinearLayout): Unit = with(h.act) {
        val orderChoice = a.optInt("orderChoice")
        val directOrder = a.optBoolean("openProduct") || a.optBoolean("marketPurchase")
        fun order(no: Int, offer: JSONObject) {
            if (a.optInt("orderChoice") != 0) return
            h.prepareProductOrder(offer) {
                a.put("orderChoice", no)
                h.save()
                box.removeAllViews()
                draw(a, box)
            }
        }

        val chosen = a.optInt("chosen", 0)
        box.addView(text("🛒 " + a.optString("title").ifEmpty { tr(R.string.c_pick) }, 16f, c(R.color.ink), true), lp(MATCH, WRAP).apply { bottomMargin = dp(6) })
        val links = a.optJSONArray("unavailableLinks")
        if (links != null) for (i in 0 until links.length()) {
            val link = links.getJSONObject(i)
            box.addView(text("${link.optString("title")} · 상품 미확인 · 검색 결과 보기", 12f, c(R.color.sub)).apply {
                setPadding(0, dp(4), 0, dp(4))
                setOnClickListener { h.send(CardAsk.read(link, link.getString("url"))) }
            })
        }
        val items = a.optJSONArray("items") ?: return@with
        for (i in 0 until items.length()) {
            val p = items.getJSONObject(i); val no = i + 1
            val comparison = p.optBoolean("comparisonOnly")
            val picked = (if (orderChoice != 0) orderChoice else chosen) == no
            val card = Ui.hbox(this).apply {
                gravity = Gravity.TOP
                background = round(c(R.color.card), dp(18).toFloat(), if (picked) c(R.color.brand) else c(R.color.line), dp(if (picked) 2 else 1))
                elevation = 0f
                setPadding(dp(10), dp(10), dp(12), dp(10))
                alpha = if ((orderChoice != 0 || chosen != 0) && !picked) 0.55f else 1f
            }
            // 사진 + 번호
            val pic = android.widget.FrameLayout(this)
            val iv = android.widget.ImageView(this).apply {
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                background = round(c(R.color.soft), dp(12).toFloat()); clipToOutline = true
            }
            ImageLoad.into(iv, p.optString("image"))
            pic.addView(iv, android.widget.FrameLayout.LayoutParams(dp(92), dp(92)))
            pic.addView(text("$no", 13f, 0xFFFFFFFF.toInt(), true).apply {
                gravity = Gravity.CENTER; background = round(c(R.color.brand), dp(12).toFloat())
            }, android.widget.FrameLayout.LayoutParams(dp(24), dp(24)).apply { setMargins(dp(4), dp(4), 0, 0) })
            card.addView(pic, lp(dp(92), dp(92)).apply { marginEnd = dp(10) })

            val info = Ui.vbox(this)
            val src = p.optString("source")
            info.addView(text((if (src.isNotEmpty()) "[$src] " else "") + p.optString("title"), 14f, c(R.color.ink)).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            val priceRow = Ui.hbox(this).apply { gravity = Gravity.BOTTOM }
            // 할인율: 자료에 % 가 이미 붙어 오면 두 번 찍히던 것(48%%)
            p.optString("discount").takeIf { it.isNotBlank() && it != "0" }?.let {
                priceRow.addView(text(it.trim().trimEnd('%').trim() + "%", 16f, c(R.color.brand), true), lp(WRAP, WRAP).apply { marginEnd = dp(6) })
            }
            priceRow.addView(text((if (comparison) "최저 " else "") + if (p.optInt("price") > 0) won(p.optInt("price")) else tr(R.string.c_price_check), 18f, c(R.color.ink), true))
            if (p.optInt("original") > p.optInt("price")) priceRow.addView(text(won(p.optInt("original")), 12f, c(R.color.sub)).apply {
                paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
            info.addView(priceRow, lp(MATCH, WRAP).apply { topMargin = dp(2) })
            // 배지
            val badges = p.optJSONArray("badges")
            val chips = Ui.hbox(this)
            if (badges != null) for (k in 0 until minOf(3, badges.length())) {
                val b = badges.optString(k)
                val rocket = b.contains("로켓")
                chips.addView(text(b, 11f, if (rocket) 0xFF1E6BFF.toInt() else c(R.color.ok), true).apply {
                    background = round(if (rocket) 0xFFE8F0FF.toInt() else c(R.color.leafSoft), dp(8).toFloat())
                    setPadding(dp(6), dp(2), dp(6), dp(2))
                }, lp(WRAP, WRAP).apply { marginEnd = dp(4) })
            }
            if (chips.childCount > 0) info.addView(chips, lp(MATCH, WRAP).apply { topMargin = dp(4) })
            val meta = listOfNotNull(
                p.optString("rating").takeIf { it.isNotBlank() }?.let { "★ $it" },
                p.optString("reviews").takeIf { it.isNotBlank() }?.let { tr(R.string.c_reviews_n, it.toIntOrNull()?.let { n -> String.format("%,d", n) } ?: it) },
                p.optString("arrive").takeIf { it.isNotBlank() })
            if (meta.isNotEmpty()) info.addView(text(meta.joinToString(" · "), 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(3) })
            p.optString("note").takeIf { it.isNotBlank() }?.let { info.addView(text(it, 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(3) }) }
            // 버튼
            if (comparison) {
                info.addView(pill("판매처·배송비 보기", c(R.color.soft), c(R.color.ink)) {
                    h.send(CardAsk.sellers(p, p.getString("url")))
                }, lp(WRAP, WRAP).apply { topMargin = dp(6) })
            } else if (orderChoice != 0) {
                if (picked) info.addView(text("주문서 요청됨", 13f, c(R.color.ok), true), lp(WRAP, WRAP).apply { topMargin = dp(6) })
            } else if (directOrder) {
                info.addView(pill("이 상품 주문하기", c(R.color.brand), android.graphics.Color.WHITE) {
                    order(no, p)
                }, lp(WRAP, WRAP).apply { topMargin = dp(6) })
            } else if (chosen == 0) {
                val r = Ui.hbox(this)
                r.addView(pill(tr(R.string.c_this_one), c(R.color.brand), 0xFFFFFFFF.toInt()) {
                    a.put("chosen", no); h.save(); h.refresh()
                    ShopPrefs.bump(this, p.optString("url").ifEmpty { p.optString("source") }, 1)
                    Taste.fromProduct(this, p)
                    h.send(tr(R.string.c_ask_this_one, no, p.optString("title"), p.optString("url")))
                }.apply { textSize = 13f; minHeight = dp(36); setPadding(dp(14), dp(6), dp(14), dp(6)) }, lp(WRAP, WRAP))
                r.addView(pill(tr(R.string.c_view), c(R.color.bg), c(R.color.ink)) {
                    h.send(CardAsk.product(p, MarketPurchase.productUrl(p.optString("url"))))
                }.apply { textSize = 13f; minHeight = dp(36); setPadding(dp(14), dp(6), dp(14), dp(6)) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
                r.addView(pill("🔔", c(R.color.bg), c(R.color.ink)) { h.watchDialog(p) }
                    .apply { textSize = 13f; minHeight = dp(36); setPadding(dp(12), dp(6), dp(12), dp(6)) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
                info.addView(r, lp(MATCH, WRAP).apply { topMargin = dp(6) })
                if (p.optBoolean("orderable")) info.addView(pill("이 상품 주문하기", c(R.color.brand), 0xFFFFFFFF.toInt()) {
                    order(no, p)
                }, lp(WRAP, WRAP).apply { topMargin = dp(6) })
            } else if (picked) info.addView(text(tr(R.string.c_picked), 13f, c(R.color.ok), true), lp(MATCH, WRAP).apply { topMargin = dp(6) })
            card.addView(info, lp(0, WRAP, 1f))
            if (!directOrder || comparison) card.setOnClickListener { h.send(CardAsk.product(p, MarketPurchase.productUrl(p.optString("url")))) }
            else if (orderChoice == 0) card.setOnClickListener { order(no, p) }
            box.addView(card, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        }
        val missing = a.optJSONArray("unavailable")
        if (links == null && missing != null && missing.length() > 0) {
            val stores = (0 until missing.length()).joinToString("·") { missing.optString(it).substringBefore("(") }
            box.addView(text("구매 가능한 상품 미확인 · $stores", 12f, c(R.color.sub)))
        }
    }
}
