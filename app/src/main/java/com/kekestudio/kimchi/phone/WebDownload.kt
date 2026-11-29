package com.kekestudio.kimchi.phone

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.widget.Toast
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 앱 안 브라우저의 "다운로드"를 받는다(유튜브 스튜디오의 내 영상 다운로드, 무료 영상·사진 사이트의 다운로드 버튼 등).
 * 로그인 쿠키는 폰 안에서만 쓰고, 받은 파일은 갤러리(Movies/Kimchi·Pictures/Kimchi)에 넣고 📎 첨부로 올린다.
 * 영상이면 김치 편집기를 바로 연다.
 */
object WebDownload {
    data class Done(val uri: Uri?, val name: String, val mime: String, val message: String, val at: Long = System.currentTimeMillis())

    @Volatile var last: Done? = null
    @Volatile var running = false
    /** 도구가 기다리는 중이면 편집기는 도구 쪽에서 연다 */
    @Volatile var quiet = false
    /** 화면 쪽이 넣어 준다: 받은 결과를 대화에 알린다 */
    var onDone: ((Done) -> Unit)? = null

    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private val main = Handler(Looper.getMainLooper())
    private const val MAX_BYTES = 2L * 1024 * 1024 * 1024   // 2GB

    fun start(ctx: Context, url: String, ua: String?, disposition: String?, mimeIn: String?) {
        if (running) { toast(ctx, ctx.tr(R.string.p_dl_running)); return }
        if (!url.startsWith("https://") && !url.startsWith("http://")) { toast(ctx, ctx.tr(R.string.p_dl_unsupported)); return }
        running = true
        val app = ctx.applicationContext
        val name0 = URLUtil.guessFileName(url, disposition, mimeIn)
        toast(app, app.tr(R.string.p_dl_start, name0))
        Thread {
            val d = runCatching { fetch(app, url, ua, name0, mimeIn) }.getOrElse { Done(null, name0, mimeIn ?: "", app.tr(R.string.p_dl_fail, it.message?.take(80).orEmpty())) }
            last = d; running = false
            main.post {
                toast(app, d.message)
                onDone?.invoke(d)
                if (!quiet && d.uri != null && d.mime.startsWith("video/"))
                    runCatching { MediaEditorActivity.open(app.let { c -> c }, d.uri.toString(), true) }
            }
        }.start()
    }

    private fun fetch(ctx: Context, url: String, ua: String?, name0: String, mimeIn: String?): Done {
        val rb = Request.Builder().url(url)
        CookieManager.getInstance().getCookie(url)?.let { rb.header("Cookie", it) }
        if (!ua.isNullOrBlank()) rb.header("User-Agent", ua)
        http.newCall(rb.build()).execute().use { r ->
            if (!r.isSuccessful) return Done(null, name0, mimeIn ?: "", ctx.tr(R.string.p_dl_fail_code, r.code))
            val body = r.body ?: return Done(null, name0, mimeIn ?: "", ctx.tr(R.string.p_dl_fail_empty))
            // 서버가 알려 준 파일 이름(유튜브 스튜디오는 영상 제목)
            val cd = r.header("Content-Disposition").orEmpty()
            val star = starName(cd)
            val name0 = star ?: cd.takeIf { it.isNotBlank() }?.let { URLUtil.guessFileName(url, it, mimeIn) } ?: name0
            val mime = (body.contentType()?.let { "${it.type}/${it.subtype}" }?.takeIf { it != "application/octet-stream" }
                ?: mimeIn?.takeIf { it.isNotBlank() && it != "application/octet-stream" } ?: guess(name0))
            val len = body.contentLength()
            if (len > MAX_BYTES) return Done(null, name0, mime, ctx.tr(R.string.p_dl_too_big))
            val ext = when { mime.startsWith("video/") -> "mp4"; mime == "image/png" -> "png"; mime.startsWith("image/") -> "jpg"; else -> name0.substringAfterLast('.', "bin") }
            val tmp = File(ctx.cacheDir, "dl/${System.currentTimeMillis()}.$ext").apply { parentFile?.mkdirs() }
            var got = 0L; var lastToast = System.currentTimeMillis()
            tmp.outputStream().use { o ->
                body.byteStream().use { inp ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        o.write(buf, 0, n); got += n
                        if (got > MAX_BYTES) { tmp.delete(); return Done(null, name0, mime, ctx.tr(R.string.p_dl_too_big)) }
                        if (System.currentTimeMillis() - lastToast > 8000 && len > 0) {
                            lastToast = System.currentTimeMillis(); val p = (got * 100 / len).toInt()
                            main.post { Toast.makeText(ctx, "⬇️ $p%", Toast.LENGTH_SHORT).show() }
                        }
                    }
                }
            }
            val base = name0.substringBeforeLast('.').replace(Regex("[^\\w가-힣 .-]"), "_").take(60).ifBlank { "download" }
            val uri = when {
                mime.startsWith("video/") -> MediaIo.saveVideo(ctx, tmp, "$base.mp4")
                mime.startsWith("image/") -> runCatching {
                    val b = android.graphics.BitmapFactory.decodeFile(tmp.path); tmp.delete()
                    b?.let { MediaIo.saveImage(ctx, it, "$base.jpg") }
                }.getOrNull()
                isPdf(mime, name0, tmp) -> {
                    // 정부24 등에서 발급한 증명서 PDF → 다운로드/Kimchi, 📎 첨부
                    val u = savePdf(ctx, tmp, "$base.pdf") ?: return Done(null, name0, mime, ctx.tr(R.string.p_dl_pdf_fail))
                    Attachments.add(ctx, Attachments.fromUris(ctx, listOf(u)))
                    return Done(u, "$base.pdf", "application/pdf", ctx.tr(R.string.p_dl_pdf_ok, "%.1f".format(got / 1048576.0)))
                }
                else -> { tmp.delete(); return Done(null, name0, mime, ctx.tr(R.string.p_dl_type, mime)) }
            } ?: return Done(null, name0, mime, ctx.tr(R.string.p_dl_gallery_fail))
            Attachments.add(ctx, Attachments.fromUris(ctx, listOf(uri)))
            val mb = "%.1f".format(got / 1048576.0)
            return Done(uri, "$base.${if (mime.startsWith("video/")) "mp4" else "jpg"}", mime, ctx.tr(R.string.p_dl_ok, mb))
        }
    }

    /** Content-Disposition 의 filename*=UTF-8''… (한글 제목) 풀기 */
    internal fun starName(cd: String): String? = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(cd)?.groupValues?.get(1)
        ?.let { runCatching { java.net.URLDecoder.decode(it.trim().trim('"'), "UTF-8") }.getOrNull() }

    /** 형식이 PDF 이거나 이름이 .pdf 이거나 내용이 %PDF 로 시작 */
    internal fun isPdf(mime: String, name: String, f: File? = null): Boolean =
        mime == "application/pdf" || name.lowercase().endsWith(".pdf") ||
            (f != null && runCatching { f.inputStream().use { i -> ByteArray(4).also { i.read(it) } }.contentEquals("%PDF".toByteArray()) }.getOrDefault(false))

    private fun savePdf(ctx: Context, src: File, name: String): Uri? = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val v = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name); put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Kimchi")
                put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
            }
            val u = ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
            ctx.contentResolver.openOutputStream(u)!!.use { o -> src.inputStream().use { it.copyTo(o) } }
            ctx.contentResolver.update(u, android.content.ContentValues().apply { put(android.provider.MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            src.delete(); u
        } else {
            val f = File(ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), "Kimchi/$name").apply { parentFile?.mkdirs() }
            src.copyTo(f, true); src.delete()
            androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        }
    }.getOrNull()

    internal fun guess(name: String): String = when (name.substringAfterLast('.').lowercase()) {
        "mp4", "m4v", "mov", "webm", "3gp" -> "video/mp4"
        "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"
        else -> "application/octet-stream"
    }

    private fun toast(ctx: Context, s: String) = main.post { Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show() }
}
