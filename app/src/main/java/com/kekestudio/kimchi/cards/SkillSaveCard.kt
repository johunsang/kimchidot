package com.kekestudio.kimchi.cards

import android.view.Gravity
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
import com.kekestudio.kimchi.friends.Skills
import org.json.JSONObject

/** 스킬 저장 카드: 방금 해낸 일을 스킬로 굳힌다. 그림 칸 + 이름 + 단계 줄(최대 4) + [다음에도 이렇게]. 눌러야만 저장 */
class SkillSaveCard(private val h: CardHost) : CardRenderer {
    override val type = "skill_save"
    override fun render(a: JSONObject): View = with(h.act) {
        val status = a.optString("status")
        val card = Ui.vbox(this).apply { background = round(c(R.color.card), dp(20).toFloat(), c(R.color.lineBrand), dp(1)); setPadding(dp(12), dp(10), dp(10), dp(10)) }
        val head = Ui.hbox(this)
        head.addView(text(a.optString("emoji").ifBlank { "🧩" }, 18f).apply { gravity = Gravity.CENTER; background = round(c(R.color.soft), dp(11).toFloat()) }, lp(dp(36), dp(36)).apply { marginEnd = dp(10) })
        val ht = Ui.vbox(this)
        ht.addView(text(a.optString("name"), 15f, c(R.color.ink), true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        ht.addView(text(tr(if (status == "saved") R.string.c_skill_saved else R.string.c_skill_new), 12f, if (status == "saved") c(R.color.ok) else c(R.color.sub)))
        head.addView(ht, lp(0, WRAP, 1f)); card.addView(head)
        if (status == "saved") return@with card
        // 단계는 접어 두고 카드를 누르면 펼친다
        val steps = Ui.vbox(this).apply { visibility = View.GONE }
        Skills.stepLines(a.optString("steps")).filterNot { it.startsWith("부탁:") }.take(5).forEachIndexed { i, st ->
            val r = Ui.hbox(this).apply { gravity = Gravity.CENTER_VERTICAL; background = round(c(R.color.soft), dp(12).toFloat()); setPadding(dp(10), dp(7), dp(12), dp(7)) }
            r.addView(text("${i + 1}", 12f, c(R.color.sub), true).apply { gravity = Gravity.CENTER; background = round(c(R.color.card), dp(8).toFloat()) }, lp(dp(22), dp(22)).apply { marginEnd = dp(10) })
            r.addView(text(st, 13f, c(R.color.ink)).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(0, WRAP, 1f))
            steps.addView(r, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        }
        card.addView(steps, lp(MATCH, WRAP).apply { topMargin = dp(4) })
        card.setOnClickListener { steps.visibility = if (steps.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        head.addView(pill(tr(R.string.c_skill_keep), c(R.color.brand), 0xFFFFFFFF.toInt()) {
            Skills.add(this, a.optString("name"), a.optString("desc"), a.optString("steps"), emoji = a.optString("emoji"), ask = a.optString("ask"), whenWords = a.optString("when"))
            a.put("status", "saved"); h.save(); h.refresh()
        }.apply { textSize = 13f; minHeight = dp(36); setPadding(dp(14), dp(6), dp(14), dp(6)) }, lp(WRAP, WRAP).apply { marginStart = dp(8) })
        card
    }
}
