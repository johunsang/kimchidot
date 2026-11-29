package com.kekestudio.kimchi.cards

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

/** 통화 뒤 응대 지침 고치기 제안(CallLearn). '응'을 눌러야만 반영, '아니'는 닫기 */
class GuideSuggestCard(private val h: CardHost) : CardRenderer {
    override val type = "guide_suggest"
    override fun render(a: JSONObject): View = with(h.act) {
        val card = Ui.vbox(this).apply {
            background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        card.addView(text("🧭  " + a.optString("title"), 17f, c(R.color.ink), true))
        card.addView(text(a.optString("detail"), 15f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(6) })
        val st = a.optString("status")
        if (st.isNotEmpty()) {
            card.addView(text(if (st == "cancel") tr(R.string.c_left_as_is) else "✔ ${a.optString("result", tr(R.string.c_applied))}", 14f,
                c(if (st == "cancel") R.color.sub else R.color.ok), true), lp(MATCH, WRAP).apply { topMargin = dp(10) })
            card.alpha = if (st == "cancel") 0.5f else 1f
            return card
        }
        val row = Ui.hbox(this)
        row.addView(pill(tr(R.string.c_yes), c(R.color.brand), 0xFFFFFFFF.toInt()) {
            val r = CallLearn.accept(this, a)
            a.put("status", "done").put("result", r); h.save(); h.refresh()
        }, lp(0, WRAP, 1f))
        row.addView(pill(tr(R.string.c_no), c(R.color.bg), c(R.color.sub)) {
            a.put("status", "cancel"); h.save(); h.refresh()
        }, lp(0, WRAP, 1f).apply { marginStart = dp(8) })
        card.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        card
    }
}
