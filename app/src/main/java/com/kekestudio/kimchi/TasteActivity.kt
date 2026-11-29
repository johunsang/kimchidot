package com.kekestudio.kimchi

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.chip.ChipGroup
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text

/** 💛 내 취향: 분야별 칩. 누르면 확정·지우기, ＋ 로 직접 넣기. 모두 폰 안에만 */
class TasteActivity : AppCompatActivity() {
    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        box = Ui.vbox(this).apply { setPadding(dp(18), dp(14), dp(18), dp(32)) }
        setContentView(ScrollView(this).apply { setBackgroundColor(c(R.color.bg)); fitsSystemWindows = true; addView(box) })
        draw()
    }

    /** 분야 이름(TasteCore.FIELDS 는 AI·인식용 한국어 그대로, 화면엔 앱 언어로) */
    private fun fieldLabel(f: String): String = when (f) {
        "food" -> tr(R.string.s_tf_food); "brand" -> tr(R.string.s_tf_brand); "shoe" -> tr(R.string.s_tf_shoe)
        "top" -> tr(R.string.s_tf_top); "bottom" -> tr(R.string.s_tf_bottom); "fit" -> tr(R.string.s_tf_fit)
        "price" -> tr(R.string.s_tf_price); "mall" -> tr(R.string.s_tf_mall); "style" -> tr(R.string.s_tf_style)
        "movie" -> tr(R.string.s_tf_movie); "music" -> tr(R.string.s_tf_music); "travel" -> tr(R.string.s_tf_travel)
        "team" -> tr(R.string.s_tf_team); "stock" -> tr(R.string.s_tf_stock); "life" -> tr(R.string.s_tf_life)
        "buy" -> tr(R.string.s_tf_buy); else -> TasteCore.FIELDS[f] ?: f
    }

    private fun draw() {
        box.removeAllViews()
        val head = Ui.hbox(this)
        head.addView(text("‹", 28f, c(R.color.ink), true).apply { setPadding(dp(4), 0, dp(14), 0); contentDescription = tr(R.string.s_back); setOnClickListener { finish() } })
        head.addView(text(tr(R.string.s_t_title), 22f, c(R.color.ink), true), lp(0, WRAP, 1f))
        head.addView(text(tr(R.string.s_t_private), 12f, c(R.color.sub)))
        box.addView(head, lp(MATCH, WRAP).apply { bottomMargin = dp(12) })

        // 먼저 추천 켜기·끄기 + 오늘 횟수
        val on = TasteNudge.on(this)
        box.addView(text(tr(R.string.s_t_nudge, tr(if (on) R.string.s_on else R.string.s_off), TasteNudge.todayCount(this), NudgeCore.CAP), 15f, if (on) 0xFFFFFFFF.toInt() else c(R.color.ink), true).apply {
            background = round(if (on) c(R.color.brand) else c(R.color.card), dp(14).toFloat(), c(R.color.line), dp(1))
            setPadding(dp(14), dp(10), dp(14), dp(10)); contentDescription = tr(R.string.s_t_nudge_cd)
            setOnClickListener { TasteNudge.setOn(this@TasteActivity, !on); draw() }
        }, lp(MATCH, WRAP).apply { bottomMargin = dp(6) })

        val all = Taste.all(this); val now = System.currentTimeMillis()
        box.addView(text(tr(R.string.s_t_count, all.size, all.count { it.sure }, all.count { !it.sure }), 13f, c(R.color.sub)), lp(MATCH, WRAP).apply { bottomMargin = dp(4) })
        for (f in TasteCore.FIELDS.keys) {
            val label = fieldLabel(f)
            val xs = all.filter { it.field == f }.sortedByDescending { TasteCore.score(it, now) }
            val row = Ui.hbox(this)
            row.addView(text(label, 16f, c(R.color.ink), true), lp(0, WRAP, 1f))
            row.addView(text("＋", 20f, c(R.color.brand), true).apply {
                gravity = Gravity.CENTER; contentDescription = tr(R.string.s_t_add_cd, label); setOnClickListener { add(f, label) }
            }, lp(dp(44), dp(40)))
            box.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(12) })
            val g = ChipGroup(this).apply { chipSpacingHorizontal = dp(6); chipSpacingVertical = dp(6) }
            xs.take(20).forEach { t -> g.addView(chip(t)) }
            if (xs.isNotEmpty()) box.addView(g, lp(MATCH, WRAP))
        }
    }

    private fun chip(t: TItem) = text((if (t.neg) "✕ " else "") + t.value + (if (t.sure) "" else tr(R.string.s_t_guess)), 14f,
        if (t.sure) c(R.color.ink) else c(R.color.sub), t.sure).apply {
        background = if (t.sure) round(if (t.neg) c(R.color.line) else c(R.color.me), dp(16).toFloat())
            else round(c(R.color.card), dp(16).toFloat(), c(R.color.lineBrand), dp(1))
        setPadding(dp(12), dp(7), dp(12), dp(7)); maxLines = 1
        setOnClickListener { edit(t) }
    }

    private fun edit(t: TItem) {
        val opts = listOfNotNull(if (!t.sure && t.ext.isEmpty()) tr(R.string.s_t_right) else null, tr(R.string.s_t_fix), tr(R.string.s_t_del))
        AlertDialog.Builder(this).setTitle(t.value)
            .setItems(opts.toTypedArray()) { _, i ->
                when {
                    opts[i].startsWith("✔") -> Taste.confirm(this, t.field, t.value)
                    opts[i].startsWith("✏") -> { fix(t); return@setItems }
                    else -> Taste.forget(this, t)
                }
                draw()
            }.setNegativeButton(tr(R.string.s_close), null).show()
    }

    /** 고치기: 지우고 새 값을 확정으로(사이즈는 "나이키 270" 처럼 브랜드를 붙이면 브랜드별) */
    private fun fix(t: TItem) {
        val e = EditText(this).apply { inputType = InputType.TYPE_CLASS_TEXT; setText(t.value); setSelection(text.length) }
        AlertDialog.Builder(this).setTitle(fieldLabel(t.field)).setView(e)
            .setPositiveButton(tr(R.string.s_save)) { _, _ ->
                val v = e.text.toString().trim(); if (v.isEmpty() || v == t.value) return@setPositiveButton
                Taste.forget(this, t); Taste.note(this, t.field, v, true, "직접", t.neg); draw()
            }.setNegativeButton(tr(R.string.s_cancel), null).show()
    }

    private fun add(f: String, label: String) {
        val e = EditText(this).apply { inputType = InputType.TYPE_CLASS_TEXT; hint = label.substringAfter(' ') }
        AlertDialog.Builder(this).setTitle(label).setView(e)
            .setPositiveButton(tr(R.string.s_t_like)) { _, _ -> e.text.toString().takeIf { it.isNotBlank() }?.let { Taste.note(this, f, it, true, "직접"); draw() } }
            .setNeutralButton(tr(R.string.s_t_dislike)) { _, _ -> e.text.toString().takeIf { it.isNotBlank() }?.let { Taste.note(this, f, it, true, "직접", neg = true); draw() } }
            .setNegativeButton(tr(R.string.s_cancel), null).show()
    }
}
