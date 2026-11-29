package com.kekestudio.kimchi.phone

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/** 첨부 하나: 주소·종류·이름 */
data class Att(val uri: String, val mime: String, val name: String, val at: Long = System.currentTimeMillis()) {
    val isImage get() = mime.startsWith("image/")
    val isVideo get() = mime.startsWith("video/")
    fun toJson(): JSONObject = JSONObject().put("uri", uri).put("mime", mime).put("name", name).put("at", at)
}

/**
 * 📎 첨부: 다음 메시지에 붙을 사진·영상·파일. 폰 안에만 있다.
 * - 새로 붙인 사진은 다음 부탁 때 AI 가 볼 수 있게 보낸다(freshForAi)
 * - 웹페이지가 파일 올리기를 열면 여기 있는 것을 자동으로 넣는다
 */
object Attachments {
    private const val KEY = "phone_attachments"
    private val items = mutableListOf<Att>()
    private var loaded = false
    /** AI 에게 아직 안 보여 준 첨부 */
    @Volatile var freshForAi = false
    /** 첨부가 바뀌면 화면(📎 버튼) 다시 그리기 */
    var onChange: (() -> Unit)? = null

    @Synchronized fun list(ctx: Context): List<Att> { load(ctx); prune(ctx); return items.toList() }

    /** 지금 첨부를 AI 가 이미 봤는가(끝난 일의 첨부). 사용자가 새로 고르면 이것들은 비우고 새 묶음으로 시작한다 */
    @Volatile internal var seenByAi = false

    @Synchronized fun takeFresh(ctx: Context): List<Att> {
        if (!freshForAi) return emptyList()
        freshForAi = false
        return list(ctx).also { if (it.isNotEmpty()) seenByAi = true }
    }

    /** 날짜가 지난 첨부(어제 이전에 넣은 것)는 목록에서 뺀다. 갤러리의 사진·영상 파일은 지우지 않는다 */
    private fun prune(ctx: Context) {
        val today = dayStart(System.currentTimeMillis())
        if (items.removeAll { it.at < today }) { freshForAi = false; persist(ctx) }
    }
    internal fun dayStart(t: Long): Long = java.util.Calendar.getInstance().apply {
        timeInMillis = t; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    /**
     * [newBatch] 사용자가 화면에서 직접 새로 고르거나 찍은 것: 앞선 첨부를 AI 가 이미 봤으면(끝난 일) 비우고 새로 시작한다.
     * 지난 일의 사진이 다음 일에 섞이고 계속 쌓이던 문제(2026-11-30 사용자 의견). 도구가 일하는 중에 붙이는 것(편집 결과 등)은 그대로 더한다.
     */
    @Synchronized fun add(ctx: Context, a: List<Att>, replace: Boolean = false, newBatch: Boolean = false) {
        load(ctx); prune(ctx); if (replace || newBatch && seenByAi && a.isNotEmpty()) items.clear()
        if (a.isNotEmpty()) seenByAi = false
        a.forEach { n -> if (items.none { it.uri == n.uri }) items.add(n) }
        while (items.size > 10) items.removeAt(0)
        freshForAi = a.isNotEmpty(); persist(ctx)
    }

    @Synchronized fun clear(ctx: Context) { load(ctx); items.clear(); freshForAi = false; seenByAi = false; persist(ctx) }
    @Synchronized fun remove(ctx: Context, uri: String) { load(ctx); items.removeAll { it.uri == uri }; persist(ctx) }

    fun fromUris(ctx: Context, uris: List<Uri>): List<Att> = uris.map { u ->
        Att(u.toString(), ctx.contentResolver.getType(u) ?: guessMime(u.toString()), nameOf(ctx, u))
    }

    private fun load(ctx: Context) {
        if (loaded) return; loaded = true
        val a = runCatching { JSONArray(ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).getString(KEY, "[]")) }.getOrElse { JSONArray() }
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { items.add(Att(it.optString("uri"), it.optString("mime"), it.optString("name"), it.optLong("at", 0L))) }
    }
    private fun persist(ctx: Context) {
        ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).edit()
            .putString(KEY, JSONArray().apply { items.forEach { put(it.toJson()) } }.toString()).apply()
        android.os.Handler(android.os.Looper.getMainLooper()).post { onChange?.invoke() }
    }

    fun nameOf(ctx: Context, u: Uri): String = runCatching {
        ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: u.lastPathSegment.orEmpty()

    fun guessMime(s: String): String {
        val l = s.lowercase()
        return when {
            l.endsWith(".jpg") || l.endsWith(".jpeg") -> "image/jpeg"
            l.endsWith(".png") -> "image/png"
            l.endsWith(".webp") -> "image/webp"
            l.endsWith(".mp4") -> "video/mp4"
            l.endsWith(".pdf") -> "application/pdf"
            else -> "application/octet-stream"
        }
    }
}

/** 사진 읽기·줄이기·AI 용 data URL·갤러리 저장 */
object MediaIo {
    /** 긴 변이 max 를 넘지 않게 읽는다(회전 정보 반영) */
    fun loadBitmap(ctx: Context, uri: Uri, max: Int = 2048): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                val w = info.size.width; val h = info.size.height; val big = maxOf(w, h)
                if (big > max) d.setTargetSize(w * max / big, h * max / big)
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; d.isMutableRequired = true
            }
        } else {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1; while (maxOf(o.outWidth, o.outHeight) / s > max) s *= 2
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
        }
    }.getOrNull()

    /** AI(Responses API input_image)에 넣을 data URL. 1280px·JPEG 80 으로 줄여 보낸다 */
    fun dataUrl(ctx: Context, uri: Uri): String? {
        val b = loadBitmap(ctx, uri, 1280) ?: return null
        val out = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /** 영상 첫 화면(미리보기·AI 용) */
    fun videoFrame(ctx: Context, uri: Uri, atMs: Long = 0): Bitmap? = runCatching {
        android.media.MediaMetadataRetriever().run {
            setDataSource(ctx, uri)
            val f = getFrameAtTime(atMs * 1000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC); release(); f
        }
    }.getOrNull()

    fun bitmapDataUrl(b: Bitmap): String {
        val big = maxOf(b.width, b.height)
        val s = if (big > 1280) Bitmap.createScaledBitmap(b, b.width * 1280 / big, b.height * 1280 / big, true) else b
        val out = ByteArrayOutputStream(); s.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /** 갤러리 Pictures/Kimchi 에 저장 → 주소 */
    fun saveImage(ctx: Context, src: Bitmap, name: String = "kimchi_${System.currentTimeMillis()}.jpg"): Uri? = runCatching {
        // 투명한 곳(PNG)은 JPEG 에서 검게 되니 흰 바탕에 얹는다
        val b = if (!src.hasAlpha()) src else Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888).also {
            android.graphics.Canvas(it).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(src, 0f, 0f, null) } }
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Kimchi"); put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val u = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
            ctx.contentResolver.openOutputStream(u)!!.use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            ctx.contentResolver.update(u, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            u
        } else {
            val f = File(ctx.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Kimchi/$name").apply { parentFile?.mkdirs() }
            f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            fileUri(ctx, f)
        }
    }.getOrNull()

    /** 만든 영상 파일을 갤러리 Movies/Kimchi 로 옮긴다 → 주소 */
    fun saveVideo(ctx: Context, src: File, name: String = "kimchi_${System.currentTimeMillis()}.mp4"): Uri? = runCatching {
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name); put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Kimchi"); put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val u = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v)!!
            ctx.contentResolver.openOutputStream(u)!!.use { o -> src.inputStream().use { it.copyTo(o) } }
            ctx.contentResolver.update(u, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            src.delete(); u
        } else {
            val f = File(ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Kimchi/$name").apply { parentFile?.mkdirs() }
            src.copyTo(f, true); src.delete(); fileUri(ctx, f)
        }
    }.getOrNull()

    /** 앱 파일을 다른 앱에 넘길 수 있는 주소(FileProvider) */
    fun fileUri(ctx: Context, f: File): Uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    /** 카메라가 찍은 걸 받을 빈 파일 */
    fun newCaptureFile(ctx: Context, ext: String): File =
        File(ctx.cacheDir, "capture/kimchi_${System.currentTimeMillis()}.$ext").apply { parentFile?.mkdirs() }
}

/** 이번 턴에 AI 가 봐야 할 사진들(도구가 채우고 Agent 가 비운다) */
object Vision {
    private val images = ThreadLocal<MutableList<Pair<String, String>>>()
    private val pending get() = images.get() ?: mutableListOf<Pair<String, String>>().also(images::set)
    fun clear() = images.remove()

    @Synchronized fun add(label: String, dataUrl: String) { pending.add(label to dataUrl); while (pending.size > 4) pending.removeAt(0) }

    /** 쌓인 사진을 user 메시지 하나로 만들어 꺼낸다(없으면 null) */
    @Synchronized fun drain(): JSONObject? {
        if (pending.isEmpty()) return null
        val c = JSONArray().put(JSONObject().put("type", "input_text").put("text", "[사진 ${pending.size}장: " + pending.joinToString(", ") { it.first } + "]"))
        pending.forEach { c.put(JSONObject().put("type", "input_image").put("image_url", it.second).put("detail", "auto")) }
        pending.clear()
        return JSONObject().put("role", "user").put("content", c)
    }

    /** 새로 붙인 첨부를 AI 가 볼 수 있게 담는다(사진·영상 첫 화면). 첨부 설명 글을 돌려준다 */
    fun queueFreshAttachments(ctx: Context, list: List<Att> = Attachments.takeFresh(ctx)): String {
        if (list.isEmpty()) return ""
        list.takeLast(4).forEach { a ->
            val u = Uri.parse(a.uri)
            when {
                a.isImage -> MediaIo.dataUrl(ctx, u)?.let { add(a.name, it) }
                a.isVideo -> MediaIo.videoFrame(ctx, u)?.let { add("${a.name}(영상 첫 화면)", MediaIo.bitmapDataUrl(it)) }
            }
        }
        return "[📎 첨부 ${list.size}개: " + list.joinToString(", ") { "${it.name}(${it.mime})" } + " — photo_look·photo_edit·video_edit 는 source=attached 로 쓴다]"
    }
}
