package com.kekestudio.kimchi.cards

import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import com.kekestudio.kimchi.phone.Attachments
import com.kekestudio.kimchi.phone.MediaIo
import com.kekestudio.kimchi.phone.PhoneFiles
import com.kekestudio.kimchi.phone.PhoneHub
import org.json.JSONObject

/** 파일 카드: 폰 파일·찍은 사진·편집 결과. 줄마다 미리보기 + 열기·공유·📎첨부 */
class FilesCard(private val h: CardHost, private val onChanged: (() -> Unit)? = null) : CardRenderer {
    override val type = "files"
    override fun render(a: JSONObject): View = with(h.act) {
        val card = Ui.vbox(this).apply {
            background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        card.addView(text(a.optString("title").ifBlank { tr(R.string.c_files) }, 16f, c(R.color.ink), true))
        a.optString("note").takeIf { it.isNotBlank() }?.let { card.addView(text(it, 13f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(2) }) }
        val items = a.optJSONArray("items")
        if (items == null || items.length() == 0) { card.addView(text(tr(R.string.c_none), 14f, c(R.color.sub))); return card }
        for (i in 0 until items.length()) {
            val f = items.getJSONObject(i)
            val uri = Uri.parse(f.optString("uri")); val mime = f.optString("mime")
            val row = Ui.hbox(this).apply { setPadding(0, dp(8), 0, 0) }
            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = round(c(R.color.bg), dp(10).toFloat()); clipToOutline = true
            }
            row.addView(thumb, lp(dp(56), dp(56)).apply { marginEnd = dp(10) })
            loadThumb(thumb, uri, mime)
            val mid = Ui.vbox(this)
            mid.addView(text(f.optString("name").ifBlank { uri.lastPathSegment.orEmpty() }, 14f, c(R.color.ink), true).apply {
                maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE })
            val meta = listOfNotNull(
                f.optLong("size").takeIf { it > 0 }?.let { PhoneFiles.sizeText(it) },
                f.optLong("date").takeIf { it > 0 && !a.optBoolean("attached") }?.let { PhoneFiles.dateText(it) },
                f.optString("folder").takeIf { it.isNotBlank() }).joinToString(" · ")
            if (meta.isNotEmpty()) mid.addView(text(meta, 12f, c(R.color.sub)))
            row.addView(mid, lp(0, WRAP, 1f))
            card.addView(row, lp(MATCH, WRAP))
            val btns = Ui.hbox(this).apply { setPadding(dp(66), dp(4), 0, 0) }
            fun btn(s: String, on: () -> Unit) = text(s, 13f, c(R.color.ink), true).apply {
                gravity = Gravity.CENTER; background = round(c(R.color.bg), dp(14).toFloat(), c(R.color.line), dp(1))
                setPadding(dp(12), dp(6), dp(12), dp(6)); setOnClickListener { on() }
            }
            btns.addView(btn(tr(R.string.c_open)) { if (!PhoneHub.start(this, PhoneFiles.openIntent(uri, mime, tr(R.string.c_open)))) toast(tr(R.string.c_no_app)) })
            val others = com.kekestudio.kimchi.phone.OthersMedia.labelOf(this, uri.toString())
            if (others == null) btns.addView(btn(tr(R.string.c_share)) { PhoneHub.start(this, PhoneFiles.shareIntent(listOf(uri), mime, tr(R.string.c_share))) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
            else mid.addView(text(tr(R.string.c_source_others, others), 12f, c(R.color.sub)))
            val already = Attachments.list(this).any { it.uri == uri.toString() }
            btns.addView(btn(tr(if (already) R.string.c_detach else R.string.c_attach)) {
                if (already) { Attachments.remove(this, uri.toString()); toast(tr(R.string.c_detached)) }
                else { Attachments.add(this, Attachments.fromUris(this, listOf(uri))); toast(tr(R.string.c_attached)) }
                onChanged?.invoke() ?: h.refresh()
            }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
            card.addView(btns, lp(MATCH, WRAP))
        }
        card
    }

    private fun toast(s: String) = android.widget.Toast.makeText(h.act, s, android.widget.Toast.LENGTH_SHORT).show()

    private fun loadThumb(v: ImageView, uri: Uri, mime: String) {
        val ctx = h.act
        v.setImageDrawable(null)
        val icon = when { mime.startsWith("audio/") -> "🎵"; mime.contains("pdf") -> "📕"; mime.startsWith("text/") -> "📄"; else -> "" }
        if (!mime.startsWith("image/") && !mime.startsWith("video/")) {
            v.contentDescription = icon; v.setImageBitmap(emojiBitmap(icon.ifEmpty { "📄" })); return
        }
        Thread {
            val b = runCatching {
                if (android.os.Build.VERSION.SDK_INT >= 29) ctx.contentResolver.loadThumbnail(uri, android.util.Size(160, 160), null)
                else null
            }.getOrNull() ?: if (mime.startsWith("video/")) MediaIo.videoFrame(ctx, uri) else MediaIo.loadBitmap(ctx, uri, 200)
            v.post { if (b != null) v.setImageBitmap(b) else v.setImageBitmap(emojiBitmap(if (mime.startsWith("video/")) "🎬" else "🖼")) }
        }.start()
    }

    private fun emojiBitmap(s: String): android.graphics.Bitmap {
        val b = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = 64f; textAlign = android.graphics.Paint.Align.CENTER }
        android.graphics.Canvas(b).drawText(s, 60f, 82f, p)
        return b
    }
}
