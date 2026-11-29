package com.kekestudio.kimchi.cards

import android.text.InputType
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

/** 카드 `draft`: 블로그·카페·인스타·노션 글과 댓글·DM 답장 초안. 고칠 수 있고, "올리기"를 눌러야만 김치가 게시 버튼을 누를 수 있다 */
class DraftCard(private val h: CardHost) : CardRenderer {
    override val type = "draft"

    private fun head(p: String) = h.act.tr(when (p) {
        "blog" -> R.string.c_draft_blog; "cafe" -> R.string.c_draft_cafe; "instagram" -> R.string.c_draft_instagram; "threads" -> R.string.c_draft_threads
        "notion" -> R.string.c_draft_notion; "comment" -> R.string.c_draft_comment; "dm" -> R.string.c_draft_dm; else -> R.string.c_draft
    })

    override fun render(a: JSONObject): View = with(h.act) {
        val p = a.optString("platform")
        val card = Ui.vbox(this).apply {
            background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        card.addView(text(head(p), 16f, c(R.color.ink), true))
        a.optString("target").takeIf { it.isNotBlank() }?.let { card.addView(text(tr(R.string.c_post_to, it), 13f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(2) }) }
        val done = a.optString("done")
        fun field(v: String, hint: String, size: Float, lines: Int) = EditText(this).apply {
            setText(v); this.hint = hint; textSize = size; typeface = regular()
            background = round(c(R.color.bg), dp(10).toFloat()); setPadding(dp(10), dp(8), dp(10), dp(8))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 1; maxLines = lines; isEnabled = done.isEmpty()
        }
        val hasTitle = p in listOf("blog", "cafe", "notion")
        val title = field(a.optString("title"), tr(R.string.c_hint_title), 15f, 2)
        if (hasTitle) card.addView(title, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        val body = field(a.optString("body"), tr(R.string.c_hint_body), 14f, 14)
        card.addView(body, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        val tagsArr = a.optJSONArray("tags") ?: JSONArray()
        val tagText = (0 until tagsArr.length()).joinToString(" ") { tagsArr.optString(it).let { t -> if (t.startsWith("#")) t else "#$t" } }
        val tags = field(tagText, tr(R.string.c_hint_tags), 13f, 3)
        if (p in listOf("blog", "cafe", "instagram")) card.addView(tags, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        val info = mutableListOf<String>()
        if (a.optInt("photos") > 0) info.add(tr(R.string.c_photos_n, a.optInt("photos")))
        a.optJSONArray("sources")?.takeIf { it.length() > 0 }?.let { info.add(tr(R.string.c_sources_n, it.length())) }
        if (info.isNotEmpty()) card.addView(text(info.joinToString(" · "), 13f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(6) })

        fun content(): String {
            val tl = tags.text.toString().split(Regex("\\s+")).filter { it.isNotBlank() }
            a.put("title", title.text.toString()).put("body", body.text.toString()).put("tags", JSONArray(tl))
            return buildString {
                append(tr(R.string.c_dc_platform, p))
                a.optString("target").takeIf { it.isNotBlank() }?.let { append(tr(R.string.c_dc_target, it)) }
                a.optString("url").takeIf { it.isNotBlank() }?.let { append(tr(R.string.c_dc_url, it)) }
                if (a.optInt("photos") > 0) append(tr(R.string.c_dc_photos, a.optInt("photos")))
                if (hasTitle) append(tr(R.string.c_dc_title, title.text.toString()))
                append(tr(R.string.c_dc_body, body.text.toString()))
                if (tl.isNotEmpty()) append(tr(R.string.c_dc_tags, tl.joinToString(" ")))
            }
        }
        if (done.isNotEmpty()) {
            card.addView(text(tr(if (done == "save") R.string.c_done_save else if (done == "drop") R.string.c_dropped else R.string.c_done_post), 13f, c(R.color.ok), true),
                lp(MATCH, WRAP).apply { topMargin = dp(8) })
            return card
        }
        val row = Ui.hbox(this)
        val go = tr(when (p) { "comment" -> R.string.c_go_comment; "dm" -> R.string.c_go_dm; "notion" -> R.string.c_go_notion; else -> R.string.c_go_post })
        row.addView(pill(go, c(R.color.brand), 0xFFFFFFFF.toInt()) {
            val msg = content(); a.put("done", "post"); h.save(); h.refresh()
            // 블로그는 발행 → 발행 설정 창 발행 두 번, 인스타는 "새로운 게시물"·"공유하기", 노션은 붙여넣기 여러 번
            Browser.publishAllowed += if (p == "notion" || p == "instagram" || p == "threads") 4 else 3
            h.send(tr(R.string.c_ask_post, go, msg))
        }.apply { textSize = 13f; minHeight = dp(34) }, lp(WRAP, WRAP))
        if (p == "blog" || p == "cafe") row.addView(pill(tr(R.string.c_save_draft), c(R.color.me), c(R.color.ink)) {
            val msg = content(); a.put("done", "save"); h.save(); h.refresh()
            Browser.publishAllowed += 2
            h.send(tr(R.string.c_ask_save, msg))
        }.apply { textSize = 13f; minHeight = dp(34) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
        row.addView(pill(tr(R.string.c_rewrite), c(R.color.bg), c(R.color.sub)) {
            val msg = content(); h.save()
            h.send(tr(R.string.c_ask_rewrite, msg))
        }.apply { textSize = 13f; minHeight = dp(34) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
        row.addView(pill(tr(R.string.c_remove), c(R.color.bg), c(R.color.sub)) { a.put("done", "drop"); h.save(); h.refresh() }
            .apply { textSize = 13f; minHeight = dp(34) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
        val scroll = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
        card.addView(scroll, lp(MATCH, WRAP).apply { topMargin = dp(10) })
        card
    }
}
