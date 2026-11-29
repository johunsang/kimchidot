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

/** 카드 `reserve_campaign` 하나만 그린다 */
class ReserveCampaignCard(private val h: CardHost) : CardRenderer {
    override val type = "reserve_campaign"
    override fun render(a: JSONObject): View = with(h.act) {

        val places = a.optJSONArray("places") ?: JSONArray()
        val card = Ui.vbox(this).apply {
            background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val head = Ui.hbox(this)
        head.addView(h.img(R.drawable.ic3_calendar), lp(dp(36), dp(36)).apply { marginEnd = dp(10) })
        head.addView(text(tr(R.string.c_rc_head, places.length()), 17f, c(R.color.ink), true), lp(0, WRAP, 1f))
        card.addView(head)
        card.addView(text(tr(R.string.c_rc_goal, a.optString("goal")), 13f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(6) })
        for (i in 0 until places.length()) {
            val p = places.getJSONObject(i)
            card.addView(text("${i + 1}. ${p.optString("name")} · ${p.optString("number")} ${p.optString("address")}", 13f, c(R.color.ink)), lp(MATCH, WRAP).apply { topMargin = dp(3) })
        }
        val sk = a.optJSONArray("skipped")
        if (sk != null && sk.length() > 0) card.addView(text(tr(R.string.c_rc_skipped, (0 until sk.length()).joinToString(", ") { sk.getString(it) }), 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(4) })
        card.addView(pill("예약 관리 · 변경 및 취소", c(R.color.bg), c(R.color.ink)) {
            startActivity(android.content.Intent(this, ReservationActivity::class.java))
        })
        val edit = EditText(this).apply {
            setText(a.optString("body")); textSize = 14f; typeface = regular()
            background = round(c(R.color.bg), dp(10).toFloat()); setPadding(dp(10), dp(8), dp(10), dp(8)); isEnabled = a.optString("status").isEmpty()
        }
        card.addView(edit, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        card.addView(text(tr(R.string.c_rc_note), 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(6) })
        if (a.optString("status").isNotEmpty()) { card.addView(text("✔ ${a.optString("result")}", 13f, c(R.color.ok), true), lp(MATCH, WRAP).apply { topMargin = dp(8) }); return card }
        val row = Ui.hbox(this)
        row.addView(pill(tr(R.string.c_rc_send, places.length()), c(R.color.brand), 0xFFFFFFFF.toInt()) {
            if (!Phone.inService(this)) { android.widget.Toast.makeText(this, tr(R.string.c_no_service), android.widget.Toast.LENGTH_LONG).show(); return@pill }
            a.put("body", edit.text.toString())
            if (a.optString("reservationId").isBlank()) a.put("reservationId", java.util.UUID.randomUUID().toString())
            h.save()
            val res = ReserveCampaign.start(this, a)
            if (ReserveCampaign.all(this).none { it.optString("id") == a.optString("reservationId") }) {
                android.widget.Toast.makeText(this, res, android.widget.Toast.LENGTH_LONG).show(); return@pill
            }
            a.put("status", "done").put("result", res); h.save(); h.refresh()
        }, lp(0, WRAP, 1f))
        row.addView(pill(tr(R.string.c_cancel), c(R.color.bg), c(R.color.sub)) { a.put("status", "cancel").put("result", tr(R.string.c_canceled)); h.save(); h.refresh() }, lp(WRAP, WRAP).apply { marginStart = dp(8) })
        card.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(10) })
        return card
    
    }
}
