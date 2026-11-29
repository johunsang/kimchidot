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

/** 고를 거리 카드: 질문 + 객관식 버튼(추천 👍). 누르면 그 답을 내 말로 보내고 카드는 고른 것만 남김 */
class ChoicesCard(private val h: CardHost) : CardRenderer {
    override val type = "choices"
    override fun render(a: JSONObject): View = with(h.act) {
        val card = Ui.vbox(this).apply { background = round(c(R.color.card), dp(20).toFloat()); setPadding(dp(12), dp(14), dp(12), dp(8)) }
        card.addView(text(a.optString("question"), 16f, c(R.color.ink), true).apply { setPadding(dp(4), 0, dp(4), 0) }, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
        val opts = a.optJSONArray("options") ?: org.json.JSONArray()
        val picked = a.optString("picked")
        val rec = a.optInt("recommend", -1)
        for (i in 0 until opts.length()) {
            val o = opts.optString(i)
            val done = picked.isNotEmpty()
            val on = done && picked == o
            val r = Ui.hbox(this).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), dp(10), dp(12), dp(10))
                background = round(if (on) c(R.color.me) else c(R.color.soft), dp(14).toFloat())
                alpha = if (done && !on) 0.45f else 1f
                if (!done) setOnClickListener { a.put("picked", o); h.save(); h.refresh(); h.send(o) }
            }
            // 번호 칸 · 선택지 · (추천)
            r.addView(text("${i + 1}", 13f, c(R.color.sub), true).apply { gravity = Gravity.CENTER; background = round(c(R.color.card), dp(8).toFloat()) }, lp(dp(26), dp(26)).apply { marginEnd = dp(10) })
            r.addView(text(o, 15f, if (on) 0xFFFFFFFF.toInt() else c(R.color.ink), true), lp(0, WRAP, 1f))
            if (i == rec) r.addView(text("추천", 12f, if (on) 0xFFFFFFFF.toInt() else c(R.color.brand), true))
            card.addView(r, lp(MATCH, WRAP).apply { bottomMargin = dp(6) })
        }
        card
    }
}
