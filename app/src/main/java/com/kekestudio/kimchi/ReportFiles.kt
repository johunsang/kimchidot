package com.kekestudio.kimchi

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/** 텍스트를 A4에 맞춰 줄바꿈하고, 다음 쪽은 잘리지 않은 줄에서 시작한다. */
object ReportFiles {
    val mime = mapOf("pdf" to "application/pdf",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation")
    fun file(ctx: Context, id: String, format: String): File {
        require(format in mime)
        require(id.matches(Regex("[0-9]+")))
        val current = File(ctx.filesDir, "report_attachments/$id.$format")
        if (format == "pdf" && !current.exists()) {
            val old = File(ctx.filesDir, "report_pdfs/$id.pdf")
            if (old.isFile) return old
        }
        return current
    }

    fun writePdf(file: File, title: String, body: String) {
        val width = 595
        val height = 842
        val margin = 40
        fun layout(text: String, size: Float, bold: Boolean): StaticLayout {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            return StaticLayout.Builder.obtain(text, 0, text.length, paint, width - 2 * margin)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
                .setLineSpacing(3f, 1f).build()
        }
        val heading = layout(title, 22f, true)
        val printable = body.lineSequence().map {
            it.trimStart('#').trimStart().replace("**", "").replace("- [ ]", "☐").replace("- [x]", "☑")
        }.dropWhile { it.isEmpty() || it.equals(title, true) }.joinToString("\n")
        val content = layout(printable, 13f, false)
        file.parentFile?.mkdirs()
        val doc = PdfDocument()
        try {
            var line = 0
            var number = 1
            while (line < content.lineCount) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, number).create())
                var top = margin
                if (number == 1) {
                    page.canvas.save()
                    page.canvas.translate(margin.toFloat(), top.toFloat())
                    heading.draw(page.canvas)
                    page.canvas.restore()
                    top += heading.height + 18
                }
                val start = content.getLineTop(line)
                var end = line + 1
                while (end < content.lineCount && content.getLineBottom(end) - start <= height - margin - top) end++
                val canvas = page.canvas
                canvas.save()
                canvas.clipRect(margin, top, width - margin, top + content.getLineTop(end) - start)
                canvas.translate(margin.toFloat(), (top - start).toFloat())
                content.draw(canvas)
                canvas.restore()
                doc.finishPage(page)
                line = end
                number++
            }
            file.outputStream().use(doc::writeTo)
        } finally {
            doc.close()
        }
    }

    fun open(activity: Activity, id: String, title: String, format: String, share: Boolean = false) {
        runCatching {
            val file = file(activity, id, format)
            check(file.isFile)
            val filename = title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
                .trim().take(100).ifBlank { "문서" }.removeSuffix(".$format") + ".$format"
            val uri = FileProvider.getUriForFile(activity, activity.packageName + ".files", file, filename)
            val intent = if (share) Intent(Intent.ACTION_SEND).setType(mime.getValue(format))
                .putExtra(Intent.EXTRA_STREAM, uri) else Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime.getValue(format))
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.clipData = ClipData.newRawUri(filename, uri)
            activity.startActivity(if (share) Intent.createChooser(intent, activity.getString(R.string.file_share_format, format.uppercase())) else intent)
        }.onFailure { Toast.makeText(activity, activity.getString(R.string.file_no_viewer), Toast.LENGTH_LONG).show() }
    }
}
