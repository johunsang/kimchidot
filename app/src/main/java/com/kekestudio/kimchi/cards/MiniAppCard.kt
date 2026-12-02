package com.kekestudio.kimchi.cards

import android.view.Gravity
import android.view.View
import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import com.kekestudio.kimchi.friends.MiniApps
import org.json.JSONObject

/** 미니앱 카드: 그림 칸 + 이름 + 한 줄 + [열기]. 지운 앱이면 단추가 없다 */
class MiniAppCard(private val h: CardHost) : CardRenderer {
    override val type = "miniapp"
    override fun render(a: JSONObject): View = with(h.act) {
        val id = a.optString("id"); val live = MiniApps.byId(this, id)?.takeIf { !it.optBoolean("pending") }
        val card = Ui.hbox(this).apply { background = round(c(R.color.card), dp(20).toFloat(), c(R.color.lineBrand), dp(1)); setPadding(dp(12), dp(10), dp(10), dp(10)) }
        card.addView(text(a.optString("emoji").ifBlank { "🧩" }, 22f).apply { gravity = Gravity.CENTER; background = round(c(R.color.soft), dp(12).toFloat()) }, lp(dp(44), dp(44)).apply { marginEnd = dp(10) })
        val t = Ui.vbox(this)
        t.addView(text(live?.optString("name") ?: a.optString("name"), 15f, c(R.color.ink), true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        a.optString("desc").takeIf { it.isNotBlank() }?.let { t.addView(text(it, 12f, c(R.color.sub)).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }) }
        card.addView(t, lp(0, WRAP, 1f))
        if (live != null) {
            card.addView(pill(tr(R.string.ma_open), c(R.color.brand), 0xFFFFFFFF.toInt()) { MiniAppActivity.open(this, id) }
                .apply { textSize = 13f; minHeight = dp(36); setPadding(dp(14), dp(6), dp(14), dp(6)) }, lp(WRAP, WRAP).apply { marginStart = dp(8) })
            card.setOnClickListener { MiniAppActivity.open(this, id) }
        }
        card
    }
}
