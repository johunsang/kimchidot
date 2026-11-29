package com.kekestudio.kimchi

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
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

/**
 * 설정 › AI 전화 › 🧭 응대 지침: 상황 이름 + 짧은 답 목록. 누르면 고치고, 저장하면 AI 비서에 바로 다시 넣는다.
 * 통화 뒤 제안 카드의 '응'(답을 적어야 하는 것)도 여기로 온다(new_key·new_name).
 */
class CallGuideActivity : AppCompatActivity() {
    private lateinit var g: CallGuide.Guide

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        g = CallGuide.load(this)
        draw()
        intent.getStringExtra("new_key")?.let { k -> intent.removeExtra("new_key"); edit(CallGuide.Rule(k, intent.getStringExtra("new_name").orEmpty(), ""), isNew = true) }
    }

    private fun field(hint: String, value: String) = EditText(this).apply {
        this.hint = hint; setText(value); typeface = regular(); textSize = 16f
        setTextColor(c(R.color.ink)); setHintTextColor(c(R.color.sub))
        background = round(c(R.color.card), dp(14).toFloat(), c(R.color.line), dp(1))
        setPadding(dp(14), dp(12), dp(14), dp(12)); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    }

    private fun saveAndPush(msg: String) {
        CallGuide.save(this, g); draw()
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        CallGuideSync.pushAsync(this) { r -> runOnUiThread { draw(); Toast.makeText(this, r, Toast.LENGTH_LONG).show() } }
    }

    private fun draw() {
        val box = Ui.vbox(this).apply { setPadding(dp(20), dp(16), dp(20), dp(40)); setBackgroundColor(c(R.color.bg)) }
        fun gap(t: Int = 12) = lp(MATCH, WRAP).apply { topMargin = dp(t) }
        val top = Ui.hbox(this)
        top.addView(text("←", 26f, c(R.color.ink), true).apply { gravity = Gravity.CENTER; setOnClickListener { finish() } }, lp(dp(48), dp(48)))
        top.addView(text(tr(R.string.s_cg_title), 22f, c(R.color.ink), true), lp(0, WRAP, 1f))
        box.addView(top)
        box.addView(text(tr(R.string.s_cg_private), 12f, c(R.color.sub)), gap(4))

        // 김치가 연락처·일정·기억·택배 문자로 알아서 채운 지침(사용자가 고친 줄은 그대로)
        val (eff, today) = runCatching { CallGuideSync.effective(this) }.getOrElse { g to emptyList() }
        box.addView(text(tr(R.string.s_cg_rules), 14f, c(R.color.sub), true), gap(20))
        eff.rules.forEach { r -> box.addView(row(r), gap(8)) }
        box.addView(pill(tr(R.string.s_cg_add), c(R.color.card), c(R.color.ink)) {
            edit(CallGuide.Rule("c" + System.currentTimeMillis().toString(36), "", ""), isNew = true)
        }, gap(10))

        if (today.isNotEmpty()) {
            box.addView(text(tr(R.string.s_cg_today), 14f, c(R.color.sub), true), gap(24))
            today.forEach { box.addView(text("• $it", 13f, c(R.color.ink)), gap(4)) }
        }

        box.addView(text(tr(R.string.s_cg_tone_head), 14f, c(R.color.sub), true), gap(24))
        box.addView(simple(tr(R.string.s_cg_honorific), g.honorific) { v -> g = g.copy(honorific = v) }, gap(8))
        box.addView(simple(tr(R.string.s_cg_tone), g.tone) { v -> g = g.copy(tone = v) }, gap(8))
        box.addView(simple(tr(R.string.s_cg_fallback), g.fallback) { v -> g = g.copy(fallback = v) }, gap(8))
        val autoVip = eff.vip.size - g.vip.size
        box.addView(simple(tr(R.string.s_cg_vip), (if (autoVip > 0) tr(R.string.s_cg_auto_n, autoVip) else "") + g.vip.joinToString(", ").ifEmpty { tr(if (autoVip > 0) R.string.s_cg_none_mine else R.string.s_cg_none) }, number = true) { v ->
            g = g.copy(vip = v.split(",", " ", "\n").map { CallGuide.normNumber(it) }.filter { it.length >= 8 }.distinct())
        }, gap(8))

        box.addView(text(tr(R.string.s_cg_never), 14f, c(R.color.sub), true), gap(24))
        box.addView(text(CallGuide.NEVER_SAY.joinToString(" · "), 13f, c(R.color.ink)), gap(6))

        // 이번 주 받은 전화(상황별 개수)
        val week = CallLearn.calls(this).filter { System.currentTimeMillis() - it.at < 7 * 86_400_000L }
        if (week.isNotEmpty()) {
            box.addView(text(tr(R.string.s_cg_week), 14f, c(R.color.sub), true), gap(24))
            box.addView(text(week.groupingBy { CallGuide.KIND_NAME[it.kind] ?: it.kind }.eachCount().entries
                .joinToString("  ") { "${it.key} ${it.value}" } + (week.count { it.unanswered != null }.takeIf { it > 0 }?.let { "  ❓ $it" } ?: ""),
                14f, c(R.color.ink)), gap(6))
        }

        box.addView(text(tr(R.string.s_cg_sync), 14f, c(R.color.sub), true), gap(24))
        box.addView(text(CallGuideSync.status(this), 13f, c(R.color.ink)), gap(6))
        val row = Ui.hbox(this)
        row.addView(pill(tr(R.string.s_cg_push), c(R.color.brand), 0xFFFFFFFF.toInt()) {
            Toast.makeText(this, tr(R.string.s_cg_pushing), Toast.LENGTH_SHORT).show()
            CallGuideSync.pushAsync(this, force = true) { r -> runOnUiThread { draw(); Toast.makeText(this, r, Toast.LENGTH_LONG).show() } }
        }, lp(0, WRAP, 1f).apply { marginEnd = dp(8) })
        row.addView(pill(tr(R.string.s_cg_view), c(R.color.card), c(R.color.ink)) {
            val t = text(CallGuideSync.currentInstruction(this), 13f, c(R.color.ink)).apply { setTextIsSelectable(true); setPadding(dp(20), dp(12), dp(20), dp(12)) }
            AlertDialog.Builder(this).setTitle(tr(R.string.s_cg_view_title)).setView(ScrollView(this).apply { addView(t) }).setPositiveButton(tr(R.string.s_close), null).show()
        }, lp(0, WRAP, 1f))
        box.addView(row, gap(10))
        box.addView(pill(tr(R.string.s_cg_reset), c(R.color.bg), c(R.color.sub)) {
            AlertDialog.Builder(this).setMessage(tr(R.string.s_cg_reset_q)).setPositiveButton(tr(R.string.s_cg_reset_btn)) { _, _ ->
                g = CallGuide.default(getSharedPreferences("kimchi_prefs", MODE_PRIVATE).getString("user_name", "").orEmpty()).copy(vip = g.vip)
                saveAndPush(tr(R.string.s_cg_reset_done))
            }.setNegativeButton(tr(R.string.s_cancel), null).show()
        }, gap(16))

        setContentView(ScrollView(this).apply { setBackgroundColor(c(R.color.bg)); addView(box) })
    }

    /** 상황 한 줄: 이름(굵게) · 답(짧게) · 켜짐/꺼짐 */
    private fun row(r: CallGuide.Rule) = Ui.hbox(this).apply {
        background = round(c(R.color.card), dp(16).toFloat(), c(R.color.line), dp(1))
        setPadding(dp(14), dp(12), dp(10), dp(12)); alpha = if (r.on) 1f else 0.5f
        val col = Ui.vbox(this@CallGuideActivity)
        col.addView(text(r.name + if (r.mine) "" else tr(R.string.s_cg_auto), 16f, c(R.color.ink), true))
        col.addView(text(r.answer.ifBlank { tr(R.string.s_cg_no_answer) }, 13f, c(R.color.sub)).apply { maxLines = 2 }, lp(MATCH, WRAP).apply { topMargin = dp(2) })
        addView(col, lp(0, WRAP, 1f))
        addView(text(tr(if (r.on) R.string.s_on else R.string.s_off), 13f, c(if (r.on) R.color.ok else R.color.sub), true).apply {
            gravity = Gravity.CENTER; setPadding(dp(10), dp(8), dp(4), dp(8))
            setOnClickListener {
                g = g.copy(rules = g.rules.map { if (it.key == r.key) it.copy(on = !it.on) else it })
                saveAndPush(tr(if (r.on) R.string.s_cg_turned_off else R.string.s_cg_turned_on, r.name))
            }
        }, lp(WRAP, WRAP))
        setOnClickListener { edit(r, isNew = false) }
    }

    private fun simple(label: String, value: String, number: Boolean = false, set: (String) -> Unit) = Ui.hbox(this).apply {
        background = round(c(R.color.card), dp(16).toFloat(), c(R.color.line), dp(1)); setPadding(dp(14), dp(12), dp(14), dp(12))
        addView(text(label, 15f, c(R.color.ink), true), lp(dp(110), WRAP))
        addView(text(value, 14f, c(R.color.sub)).apply { maxLines = 2 }, lp(0, WRAP, 1f))
        setOnClickListener {
            val f = field(label, if (number) g.vip.joinToString(", ") else value).apply { if (number) inputType = InputType.TYPE_CLASS_PHONE }
            AlertDialog.Builder(this@CallGuideActivity).setTitle(label).setView(pad(f)).setPositiveButton(tr(R.string.s_save)) { _, _ ->
                val v = f.text.toString().trim()
                if (!number) CallGuide.sensitive(v).takeIf { it.isNotEmpty() }?.let {
                    Toast.makeText(this@CallGuideActivity, tr(R.string.s_cg_sensitive, it.joinToString("·")), Toast.LENGTH_LONG).show(); return@setPositiveButton
                }
                if (v.isNotEmpty() || number) { set(v); saveAndPush(tr(R.string.s_saved)) }
            }.setNegativeButton(tr(R.string.s_cancel), null).show()
        }
    }

    private fun pad(v: android.view.View) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0); addView(v) }

    /** 상황 고치기: 이름 + 짧은 답. 민감 정보면 저장 안 함 */
    private fun edit(r: CallGuide.Rule, isNew: Boolean) {
        val name = field(tr(R.string.s_cg_name_hint), r.name)
        val ans = field(tr(R.string.s_cg_ans_hint), r.answer)
        val col = Ui.vbox(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(name); addView(ans, lp(MATCH, WRAP).apply { topMargin = dp(10) }) }
        val base = CallGuide.BASE.any { it.key == r.key }
        val d = AlertDialog.Builder(this).setTitle(if (isNew) tr(R.string.s_cg_add_title) else r.name).setView(col)
            .setPositiveButton(tr(R.string.s_save), null).setNegativeButton(tr(R.string.s_cancel), null)
        if (!isNew && !base) d.setNeutralButton(tr(R.string.s_delete)) { _, _ -> g = g.copy(rules = g.rules.filter { it.key != r.key }); saveAndPush(tr(R.string.s_deleted)) }
        val dlg = d.show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (name.text.isBlank()) { name.error = tr(R.string.s_cg_need_name); return@setOnClickListener }
            val (ng, err) = CallGuide.setRule(g, r.key, name.text.toString(), ans.text.toString(), r.on)
            if (err != null) { ans.error = err; return@setOnClickListener }
            g = ng; dlg.dismiss(); saveAndPush(tr(R.string.s_saved))
        }
    }
}
