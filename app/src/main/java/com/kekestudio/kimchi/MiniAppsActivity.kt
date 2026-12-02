package com.kekestudio.kimchi

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.iconBtn
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import com.kekestudio.kimchi.friends.MiniApps

/** 🧩 미니앱 목록: 누르면 열고, 길게 누르면 친구에게 보내기·지우기. ＋ 는 만들 앱을 한 줄로 적어 김치에게 부탁 */
class MiniAppsActivity : AppCompatActivity() {
    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        box = Ui.vbox(this).apply { setPadding(dp(18), dp(14), dp(18), dp(32)) }
        setContentView(ScrollView(this).apply { setBackgroundColor(c(R.color.bg)); fitsSystemWindows = true; addView(box) })
    }

    override fun onResume() { super.onResume(); draw() }

    private fun draw() {
        box.removeAllViews()
        val head = Ui.hbox(this)
        head.addView(iconBtn(R.drawable.ic5_arrow_left, tr(R.string.s_back), fill = 0) { finish() }, lp(dp(44), dp(44)))
        head.addView(text(tr(R.string.ma_title), 22f, c(R.color.ink), true), lp(0, WRAP, 1f).apply { marginStart = dp(4) })
        head.addView(iconBtn(R.drawable.ic5_plus_bold, tr(R.string.ma_new), fill = c(R.color.brand), tint = 0xFFFFFFFF.toInt()) { askNew() }, lp(dp(44), dp(44)))
        box.addView(head, lp(MATCH, WRAP).apply { bottomMargin = dp(14) })

        val apps = MiniApps.all(this)
        if (apps.isEmpty()) {
            // 처음: 만들 만한 것 몇 개를 눌러 바로 부탁
            listOf(R.string.ma_ex_1, R.string.ma_ex_2, R.string.ma_ex_3, R.string.ma_ex_4).forEach { ex ->
                box.addView(text(tr(ex), 16f, c(R.color.ink), true).apply {
                    background = round(c(R.color.card), dp(18).toFloat()); setPadding(dp(16), dp(16), dp(16), dp(16))
                    setOnClickListener { ask(tr(ex)) }
                }, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
            }
            return
        }
        apps.chunked(2).forEach { pair ->
            val row = Ui.hbox(this).apply { minimumHeight = dp(116) }
            pair.forEachIndexed { i, a ->
                val id = a.optString("id"); val together = MiniApps.members(a).isNotEmpty()
                val v = Ui.vbox(this).apply {
                    background = round(c(R.color.card), dp(20).toFloat(), if (together) c(R.color.lineBrand) else 0, if (together) dp(1) else 0)
                    setPadding(dp(16), dp(14), dp(16), dp(14)); contentDescription = a.optString("name")
                    setOnClickListener { MiniAppActivity.open(this@MiniAppsActivity, id) }
                    setOnLongClickListener { more(id, a.optString("name")); true }
                }
                v.addView(text(a.optString("emoji").ifBlank { "🧩" }, 26f).apply { gravity = Gravity.CENTER; background = round(c(R.color.soft), dp(14).toFloat()) }, lp(dp(48), dp(48)))
                v.addView(text(a.optString("name"), 16f, c(R.color.ink), true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(MATCH, WRAP).apply { topMargin = dp(10) })
                val sub = listOfNotNull(if (together) tr(R.string.ma_together) else null, a.optString("from").takeIf { it != "나" }).joinToString(" · ")
                if (sub.isNotEmpty()) v.addView(text(sub, 12f, c(R.color.sub)).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
                row.addView(v, lp(0, MATCH, 1f).apply { if (i == 0) marginEnd = dp(5) else marginStart = dp(5) })
            }
            if (pair.size == 1) row.addView(android.view.View(this), lp(0, 1, 1f).apply { marginStart = dp(5) })
            box.addView(row, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
        }
    }

    private fun more(id: String, name: String) {
        AlertDialog.Builder(this).setTitle(name).setItems(arrayOf(tr(R.string.ma_share), tr(R.string.ma_edit), tr(R.string.ma_delete))) { _, w ->
            when (w) {
                0 -> MiniAppActivity.shareDialog(this, id)
                1 -> askEdit(name)
                2 -> AlertDialog.Builder(this).setMessage(tr(R.string.ma_delete_q, name))
                    .setPositiveButton(tr(R.string.ma_delete)) { _, _ -> MiniApps.delete(this, id); draw() }.setNegativeButton(getString(R.string.b_cancel), null).show()
            }
        }.show()
    }

    private fun input(hint: String, done: (String) -> Unit) {
        val e = EditText(this).apply { this.hint = hint; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE; maxLines = 4 }
        val wrap = Ui.vbox(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(e) }
        AlertDialog.Builder(this).setView(wrap).setPositiveButton(tr(R.string.ma_make)) { _, _ -> e.text.toString().trim().takeIf { it.isNotEmpty() }?.let(done) }
            .setNegativeButton(getString(R.string.b_cancel), null).show()
        e.requestFocus()
    }

    private fun askNew() = input(tr(R.string.ma_new_hint)) { ask(it) }
    private fun askEdit(name: String) = input(tr(R.string.ma_edit_hint)) { askRaw(tr(R.string.ma_ask_edit, name, it)) }
    private fun ask(what: String) = askRaw(tr(R.string.ma_ask_make, what))
    private fun askRaw(t: String) {
        startActivity(Trusted.main(this).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(DoListActivity.EXTRA_ASK, t)); finish()
    }
}
