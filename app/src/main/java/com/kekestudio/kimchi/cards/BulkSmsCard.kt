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

/** 카드 `sms_bulk` 하나만 그린다 */
class BulkSmsCard(private val h: CardHost) : CardRenderer {
    override val type = "sms_bulk"
    override fun render(a: JSONObject): View = with(h.act) {

        val r = a.optJSONArray("recipients") ?: JSONArray()
        val card = Ui.vbox(this).apply {
            background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val head = Ui.hbox(this)
        head.addView(h.img(R.drawable.ic3_sms), lp(dp(36), dp(36)).apply { marginEnd = dp(10) })
        head.addView(text(tr(R.string.c_bulk_head, r.length()), 17f, c(R.color.ink), true), lp(0, WRAP, 1f))
        card.addView(head)
        // 이름 옆에 실제로 나가는 번호도 보인다(2026-11-27 보안 점검 B3)
        val names = (0 until r.length()).map { val o = r.getJSONObject(it); val n = o.optString("name").trim(); val num = o.optString("number").trim(); if (n.isBlank()) num else if (num.isBlank()) n else "$n($num)" }
        card.addView(text(tr(R.string.c_bulk_to, names.take(12).joinToString(", ") + if (names.size > 12) tr(R.string.c_bulk_more, names.size - 12) else ""), 13f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(6) })
        val edit = EditText(this).apply {
            setText(a.optString("body")); textSize = 14f; typeface = regular()
            background = round(c(R.color.bg), dp(10).toFloat()); setPadding(dp(10), dp(8), dp(10), dp(8))
            isEnabled = a.optString("status").isEmpty()
        }
        card.addView(edit, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        card.addView(text(tr(R.string.c_preview), 12f, c(R.color.sub), true), lp(MATCH, WRAP).apply { topMargin = dp(8) })
        for (i in 0 until minOf(3, r.length())) {
            val p = r.getJSONObject(i)
            card.addView(text("→ ${p.optString("name")}: " + BulkSms.personalize(a.optString("body"), p.optString("name")), 12f, c(R.color.ink)).apply { maxLines = 3 })
        }
        card.addView(text(tr(R.string.c_bulk_rule, BulkSms.MAX_BATCH, BulkSms.MAX_DAY - BulkSms.sentToday(this)), 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(6) })
        if (a.optString("status").isNotEmpty()) {
            card.addView(text("✔ ${a.optString("result")}", 13f, c(R.color.ok), true), lp(MATCH, WRAP).apply { topMargin = dp(8) })
            // 보내는 중이면 진행 숫자와 멈춤
            BulkSms.progress(this)?.takeIf { a.optString("status") == "done" }?.let { (d, t) ->
                val row = Ui.hbox(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
                row.addView(text("📨 $d/$t", 15f, c(R.color.ink), true), lp(0, WRAP, 1f))
                row.addView(pill(tr(R.string.c_pause), c(R.color.brand), 0xFFFFFFFF.toInt()) {
                    BulkSms.stop(this); a.put("result", a.optString("result") + tr(R.string.c_paused_at, d)); h.save(); h.refresh()
                })
                card.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(8) })
            }
            return card
        }
        val row = Ui.hbox(this)
        row.addView(pill(tr(R.string.c_send_to_n, minOf(r.length(), BulkSms.MAX_BATCH)), c(R.color.brand), 0xFFFFFFFF.toInt()) {
            if (!Phone.inService(this)) { android.widget.Toast.makeText(this, tr(R.string.c_no_service), android.widget.Toast.LENGTH_LONG).show(); return@pill }
            val res = BulkSms.start(this, r, edit.text.toString())
            a.put("body", edit.text.toString()).put("status", "done").put("result", res); h.save(); h.refresh()
        }, lp(0, WRAP, 1f))
        row.addView(pill(tr(R.string.c_cancel), c(R.color.bg), c(R.color.sub)) { a.put("status", "cancel").put("result", tr(R.string.c_canceled)); h.save(); h.refresh() },
            lp(WRAP, WRAP).apply { marginStart = dp(8) })
        card.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(10) })
        return card
    
    }
}
