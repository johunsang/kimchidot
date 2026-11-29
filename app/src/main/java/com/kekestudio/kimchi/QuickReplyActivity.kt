package com.kekestudio.kimchi

import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.regular
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import org.json.JSONObject

/** 문자 오면 뜨는 작은 창: 지난 문자·새 문자·김치 제안, 보내기 / 김치에게 맡기기 */
class QuickReplyActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val from = intent.getStringExtra("from") ?: return finish()
        val body = intent.getStringExtra("body").orEmpty()
        val sug = intent.getStringExtra("suggest").orEmpty()
        val name = SmsChat.contactName(this, from).ifEmpty { from }

        val box = Ui.vbox(this).apply { setPadding(dp(18), dp(16), dp(18), dp(16)); background = round(c(R.color.bg), dp(20).toFloat()) }
        box.addView(text("💬 $name", 17f, c(R.color.ink), true))
        // 지난 문자(짧게)
        val past = runCatching { Sms.recent(this, 6, from.filter { it.isDigit() }.takeLast(8)) }.getOrDefault("")
        if (past.isNotBlank()) box.addView(text(past.trim(), 12f, c(R.color.sub)).apply { maxLines = 8 }, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        box.addView(text(body, 15f, c(R.color.ink)).apply {
            background = round(c(R.color.card), dp(14).toFloat()); setPadding(dp(12), dp(8), dp(12), dp(8))
        }, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        box.addView(text(tr(R.string.s_qr_suggest), 12f, c(R.color.sub), true), lp(MATCH, WRAP).apply { topMargin = dp(10) })
        val edit = EditText(this).apply {
            setText(sug); textSize = 15f; typeface = regular()
            background = round(c(R.color.me), dp(12).toFloat()); setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        box.addView(edit, lp(MATCH, WRAP).apply { topMargin = dp(4) })
        val r = Ui.hbox(this)
        r.addView(pill(tr(R.string.s_qr_send), c(R.color.brand), 0xFFFFFFFF.toInt()) {
            val t = edit.text.toString().trim(); if (t.isEmpty()) return@pill
            Toast.makeText(this, Sms.send(this, from, t), Toast.LENGTH_SHORT).show(); finish()
        }, lp(0, WRAP, 1f))
        r.addView(pill(tr(R.string.s_qr_handoff, with(Prefs) { agentName }), c(R.color.ink), c(R.color.bg)) {
            // 이 번호와 김치가 계속 대화(목표: 자연스럽게 대화 이어가기). 첫 답은 지금 제안으로
            val t = edit.text.toString().trim()
            SmsChat.start(this, JSONObject().put("number", from).put("to", name)
                .put("goal", "사용자 대신 자연스럽게 대화를 이어가기. 약속·돈·개인정보는 정하지 말고 사용자에게 확인").put("body", t), auto = true)
            Toast.makeText(this, tr(R.string.s_qr_handoff_done, with(Prefs) { agentName }), Toast.LENGTH_LONG).show(); finish()
        }, lp(0, WRAP, 1f).apply { marginStart = dp(8) })
        box.addView(r, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        box.addView(text(tr(R.string.s_close), 14f, c(R.color.sub), true).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0); setOnClickListener { finish() } }, lp(MATCH, WRAP))
        setContentView(ScrollView(this).apply { addView(box) })
        window.setLayout((resources.displayMetrics.widthPixels * 0.92).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
    }
}
