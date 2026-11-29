package com.kekestudio.kimchi.cards

import android.content.Intent
import android.net.Uri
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
import com.kekestudio.kimchi.tools.movie.MovieParse
import org.json.JSONObject

/** 카드 `movies`: 포스터·제목·연도/장르/길이·평점·볼 수 있는 곳, OTT 앱 열기·예고편·시간표·👍 */
class MoviesCard(private val h: CardHost) : CardRenderer {
    override val type = "movies"

    override fun render(a: JSONObject): View = with(h.act) {
        val box = Ui.vbox(this)
        box.addView(text(a.optString("title").ifEmpty { tr(R.string.c_movie) }, 16f, c(R.color.ink), true), lp(MATCH, WRAP).apply { bottomMargin = dp(2) })
        a.optString("source").takeIf { it.isNotBlank() }?.let { box.addView(text(it, 11f, c(R.color.sub)), lp(MATCH, WRAP).apply { bottomMargin = dp(4) }) }
        val items = a.optJSONArray("items") ?: return box
        for (i in 0 until items.length()) {
            val p = items.getJSONObject(i)
            val name = p.optString("title")
            val card = Ui.hbox(this).apply {
                gravity = Gravity.TOP
                background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
                setPadding(dp(10), dp(10), dp(12), dp(10))
                // 예고편 주소가 없는 작품(무료 자료)은 예고편을 찾아 달라는 부탁을 보낸다 → 영상 카드로 답
                setOnClickListener { p.optString("trailer").takeIf { it.isNotBlank() }?.let { h.openUrl(it) } ?: h.send(tr(R.string.c_ask_trailer, name)) }
            }
            // 포스터 + 순위
            val pic = android.widget.FrameLayout(this)
            val iv = android.widget.ImageView(this).apply {
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                background = round(0xFF1A1A1A.toInt(), dp(10).toFloat()); clipToOutline = true
            }
            ImageLoad.into(iv, p.optString("image"))
            pic.addView(iv, android.widget.FrameLayout.LayoutParams(dp(88), dp(132)))
            if (p.optInt("rank") > 0) pic.addView(text("${p.optInt("rank")}", 13f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER; background = round(c(R.color.brand), dp(12).toFloat()) },
                android.widget.FrameLayout.LayoutParams(dp(24), dp(24)).apply { setMargins(dp(4), dp(4), 0, 0) })
            card.addView(pic, lp(dp(88), dp(132)).apply { marginEnd = dp(10) })

            val info = Ui.vbox(this)
            info.addView(text(name, 15f, c(R.color.ink), true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            p.optString("original").takeIf { it.isNotBlank() }?.let { info.addView(text(it, 11f, c(R.color.sub)).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }) }
            p.optString("meta").takeIf { it.isNotBlank() }?.let { info.addView(text(com.kekestudio.kimchi.tools.Words.t(it), 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(2) }) }
            // 평점: IMDb ⭐ · 🍅 로튼 · Ⓜ 메타 · TMDB
            MovieParse.scoreLine(p).takeIf { it.isNotBlank() }?.let { info.addView(text(com.kekestudio.kimchi.tools.Words.t(it), 12f, c(R.color.ink), true).apply { maxLines = 2 }, lp(MATCH, WRAP).apply { topMargin = dp(2) }) }
            p.optString("people").takeIf { it.isNotBlank() }?.let { info.addView(text(com.kekestudio.kimchi.tools.Words.t(it), 12f, c(R.color.sub)).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(MATCH, WRAP).apply { topMargin = dp(2) }) }
            // 볼 수 있는 곳 작은 딱지
            val pv = p.optJSONArray("providers")
            val chips = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
            // OTT 딱지: 그 서비스 색, 누르면 그 OTT 앱(작품 링크 → 앱 검색 → 웹)
            fun chip(label: String, bg: Int, fg: Int, go: (() -> Unit)?) = chips.addView(text(label, 11f, fg, true).apply {
                background = round(bg, dp(8).toFloat()); setPadding(dp(7), dp(3), dp(7), dp(3)); go?.let { g -> setOnClickListener { g() } }
            }, lp(WRAP, WRAP).apply { marginEnd = dp(4) })
            if (p.optBoolean("theater")) chip(tr(R.string.c_theater), c(R.color.me), c(R.color.ink)) { h.send(tr(R.string.c_ask_theater, name)) }
            if (pv != null) for (k in 0 until minOf(pv.length(), 6)) pv.getJSONObject(k).let { o ->
                val svc = com.kekestudio.kimchi.tools.movie.Ott.get(o.optString("name"))
                val label = "▶ " + com.kekestudio.kimchi.tools.Words.t(o.optString("name")) + if (o.optString("kind") == "구독") "" else " " + com.kekestudio.kimchi.tools.Words.t(o.optString("kind"))
                if (svc != null) chip(label, svc.color, 0xFFFFFFFF.toInt()) { openOtt(svc.name, name, p.optJSONObject("links")?.optString(svc.name).orEmpty()) }
                else chip(com.kekestudio.kimchi.tools.Words.t(o.optString("name") + " " + o.optString("kind")), c(R.color.me), c(R.color.ink), null)
            }
            if (chips.childCount == 0) chip(tr(R.string.c_no_ott), c(R.color.me), c(R.color.sub), null)
            info.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) }, lp(MATCH, WRAP).apply { topMargin = dp(4) })
            p.optString("note").takeIf { it.isNotBlank() }?.let { info.addView(text(com.kekestudio.kimchi.tools.Words.t(it), 12f, c(R.color.sub)).apply { maxLines = 1 }, lp(MATCH, WRAP).apply { topMargin = dp(3) }) }

            // 버튼: 구독 OTT 앱 열기 / 예고편 / 시간표 / 👍
            val r = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
            fun btn(label: String, bg: Int, fg: Int, go: () -> Unit) = r.addView(pill(label, bg, fg) { go() }.apply { textSize = 12f; minHeight = dp(32) }, lp(WRAP, WRAP).apply { marginEnd = dp(5) })
            btn(tr(R.string.c_trailer), c(R.color.me), c(R.color.ink)) { p.optString("trailer").takeIf { it.isNotBlank() }?.let { h.openUrl(it) } ?: h.send(tr(R.string.c_ask_trailer, name)) }
            btn("👍", c(R.color.soft), c(R.color.ink)) { h.send(tr(R.string.c_ask_liked, name)) }
            info.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(r) }, lp(MATCH, WRAP).apply { topMargin = dp(6) })

            card.addView(info, lp(0, WRAP, 1f))
            box.addView(card, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        }
        return box
    }

    /** OTT 앱에서 그 작품 찾기 화면을 연다. 앱이 없으면 그 OTT 웹 검색(앱 안 브라우저) */
    private fun openOtt(service: String, title: String, link: String = "") {
        val act = h.act
        val svc = com.kekestudio.kimchi.tools.movie.Ott.get(service) ?: return
        val web = svc.search(title)
        // 작품 바로가기(예: netflix.com/title/번호)가 있으면 그 작품 화면을 앱으로 바로 연다
        if (link.isNotBlank() && runCatching { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(svc.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        val ok = runCatching { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web)).setPackage(svc.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess ||
            runCatching { act.packageManager.getLaunchIntentForPackage(svc.pkg)?.let { act.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } ?: false }.getOrDefault(false)
        if (!ok) h.openUrl(link.ifBlank { web })
    }
}
