package com.kekestudio.kimchi.cards

import android.content.Intent
import android.graphics.Typeface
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

/** 보고서 카드: 제목·요약·본문(접기/펼치기)·출처 수, 노션 저장·공유 버튼 */
class ReportCard(private val h: CardHost) : CardRenderer {
    override val type = "report"
    override fun render(a: JSONObject): View = with(h.act) {
        val card = Ui.vbox(this).apply {
            background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val title = a.optString("title")
        card.addView(text("📑  $title", 17f, c(R.color.ink), true))
        val format = a.optString("format")
        if (format in ReportFiles.mime) {
            val id = a.optString("id")
            val row = Ui.hbox(this)
            row.addView(Ui.run { pill(getString(R.string.file_open_format, format.uppercase()), c(R.color.brand), 0xFFFFFFFF.toInt()) { ReportFiles.open(h.act, id, title, format) } }, lp(0, WRAP, 1f))
            row.addView(Ui.run { pill(getString(R.string.file_share_format, format.uppercase()), c(R.color.soft), c(R.color.ink)) { ReportFiles.open(h.act, id, title, format, share = true) } }, lp(0, WRAP, 1f).apply { marginStart = dp(8) })
            card.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(10) })
            return@with card
        }
        a.optString("summary").takeIf { it.isNotBlank() }?.let {
            card.addView(text(it, 14f, c(R.color.sub)).apply {
                background = round(c(R.color.soft), dp(12).toFloat()); setPadding(dp(10), dp(8), dp(10), dp(8))
            }, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        }
        val md = a.optString("markdown")
        val body = Ui.vbox(this)
        md.lines().forEach { raw ->
            val l = raw.trimEnd()
            when {
                l.isBlank() -> {}
                l.startsWith("#") -> body.addView(text(l.trimStart('#', ' '), 15.5f, c(R.color.ink), true), lp(MATCH, WRAP).apply { topMargin = dp(10) })
                l.startsWith("|") -> if (!Regex("^\\|[\\s:|-]+\\|$").matches(l)) body.addView(text(l.trim('|').split("|").joinToString("  ·  ") { it.trim() }, 13f, c(R.color.ink)).apply {
                    typeface = Typeface.MONOSPACE; background = round(c(R.color.soft), dp(6).toFloat()); setPadding(dp(8), dp(4), dp(8), dp(4))
                }, lp(MATCH, WRAP).apply { topMargin = dp(2) })
                l.trimStart().startsWith("- [") -> body.addView(text((if (l.contains("[x]")) "☑ " else "☐ ") + l.substringAfter("]").trim(), 14f, c(R.color.ink)), lp(MATCH, WRAP).apply { topMargin = dp(3) })
                l.trimStart().startsWith("- ") || l.trimStart().startsWith("* ") -> body.addView(text("•  " + l.trimStart().drop(2).replace("**", ""), 14f, c(R.color.ink)), lp(MATCH, WRAP).apply { topMargin = dp(3) })
                else -> body.addView(text(l.replace("**", ""), 14f, c(R.color.ink)), lp(MATCH, WRAP).apply { topMargin = dp(4) })
            }
        }
        // 길면 처음엔 앞부분만
        val many = body.childCount > 12
        if (many) for (i in 12 until body.childCount) body.getChildAt(i).visibility = View.GONE
        card.addView(body, lp(MATCH, WRAP).apply { topMargin = dp(4) })
        val src = a.optJSONArray("sources")?.length() ?: 0
        val row = Ui.hbox(this).apply { setPadding(0, dp(12), 0, 0) }
        if (many) {
            var open = false
            lateinit var more: android.widget.TextView
            more = Ui.run { this@with.pill(this@with.tr(R.string.c_expand), c(R.color.bg), c(R.color.ink)) {
                open = !open
                for (i in 12 until body.childCount) body.getChildAt(i).visibility = if (open) View.VISIBLE else View.GONE
                more.text = tr(if (open) R.string.c_collapse else R.string.c_expand)
            } } as android.widget.TextView
            row.addView(more, lp(WRAP, WRAP).apply { marginEnd = dp(6) })
        }
        row.addView(Ui.run { this@with.pill(this@with.tr(R.string.c_save_notion), c(R.color.brand), 0xFFFFFFFF.toInt()) {
            Browser.publishAllowed += 4
            h.send(tr(R.string.c_ask_report_notion, title, a.optString("id")))
        } }, lp(WRAP, WRAP).apply { marginEnd = dp(6) })
        row.addView(Ui.run { this@with.pill(this@with.tr(R.string.c_share), c(R.color.bg), c(R.color.ink)) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, "# $title\n\n$md"), tr(R.string.c_share_report)))
        } }, lp(WRAP, WRAP))
        card.addView(row, lp(MATCH, WRAP))
        if (src > 0) card.addView(text(tr(R.string.c_src_n, src), 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(6) })
        card
    }
}
