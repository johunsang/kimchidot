package com.kekestudio.kimchi.phone

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 폰 파일(사진·영상·음악·다운로드) 찾기. MediaStore 로 읽고, 권한은 필요한 종류만 묻는다 */
object PhoneFiles {
    data class F(val uri: Uri, val name: String, val mime: String, val size: Long, val date: Long, val folder: String) {
        fun toJson(): JSONObject = JSONObject().put("uri", uri.toString()).put("name", name).put("mime", mime)
            .put("size", size).put("date", date).put("folder", folder)
    }

    fun permsFor(kind: String): List<String> = when {
        Build.VERSION.SDK_INT >= 33 -> when (kind) {
            "images" -> listOf(Manifest.permission.READ_MEDIA_IMAGES)
            "videos" -> listOf(Manifest.permission.READ_MEDIA_VIDEO)
            "audio" -> listOf(Manifest.permission.READ_MEDIA_AUDIO)
            else -> listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        }
        else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /**
     * kind: images | videos | audio | downloads | documents | recent
     * query: 이름에 들어간 글자, days: 최근 며칠, limit: 개수
     * (안드로이드 11 이상에서 다른 앱이 만든 문서·다운로드 파일은 권한 없이 목록에 안 보인다 → file_pick 으로 사용자가 고른다)
     */
    fun list(ctx: Context, kind: String, query: String = "", days: Int = 0, limit: Int = 20): List<F> {
        val (base, folderCol) = when (kind) {
            "images" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to MediaStore.Images.Media.BUCKET_DISPLAY_NAME
            "videos" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to MediaStore.Video.Media.BUCKET_DISPLAY_NAME
            "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to MediaStore.Audio.Media.ALBUM
            "downloads" -> (if (Build.VERSION.SDK_INT >= 29) MediaStore.Downloads.EXTERNAL_CONTENT_URI else MediaStore.Files.getContentUri("external")) to null
            else -> MediaStore.Files.getContentUri("external") to null
        }
        val cols = mutableListOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED)
        if (folderCol != null) cols.add(folderCol)
        if (Build.VERSION.SDK_INT >= 29 && folderCol == null) cols.add(MediaStore.MediaColumns.RELATIVE_PATH)
        val where = mutableListOf<String>(); val args = mutableListOf<String>()
        if (query.isNotBlank()) { where.add("${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"); args.add("%${query.trim()}%") }
        if (days > 0) { where.add("${MediaStore.MediaColumns.DATE_MODIFIED} >= ?"); args.add(((System.currentTimeMillis() / 1000) - days * 86400L).toString()) }
        if (kind == "documents") { where.add("(${MediaStore.MediaColumns.MIME_TYPE} LIKE 'application/%' OR ${MediaStore.MediaColumns.MIME_TYPE} LIKE 'text/%')") }
        if (kind == "downloads" && Build.VERSION.SDK_INT < 29) { where.add("${MediaStore.MediaColumns.DATA} LIKE ?"); args.add("%/Download/%") }
        if (kind == "recent") where.add("${MediaStore.MediaColumns.MIME_TYPE} IS NOT NULL")
        val out = mutableListOf<F>()
        runCatching {
            ctx.contentResolver.query(base, cols.toTypedArray(), where.joinToString(" AND ").ifEmpty { null }, args.toTypedArray(),
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val id = c.getLong(0)
                    val mime = c.getString(2) ?: Attachments.guessMime(c.getString(1).orEmpty())
                    val uri = when {
                        kind == "images" || kind == "videos" || kind == "audio" || kind == "downloads" -> ContentUris.withAppendedId(base, id)
                        mime.startsWith("image/") -> ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                        mime.startsWith("video/") -> ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                        else -> ContentUris.withAppendedId(base, id)
                    }
                    out.add(F(uri, c.getString(1).orEmpty(), mime, c.getLong(3), c.getLong(4) * 1000, if (cols.size > 5) c.getString(5).orEmpty().trimEnd('/') else ""))
                }
            }
        }
        return out
    }

    fun sizeText(b: Long): String = when {
        b >= 1L shl 30 -> "%.1fGB".format(b / (1L shl 30).toDouble())
        b >= 1L shl 20 -> "%.1fMB".format(b / (1L shl 20).toDouble())
        b >= 1024 -> "${b / 1024}KB"
        else -> "${b}B"
    }

    fun dateText(ms: Long): String = SimpleDateFormat("M/d HH:mm", Locale.KOREA).format(Date(ms))

    /** 다른 앱으로 보기 */
    fun openIntent(uri: Uri, mime: String, title: String = "열기"): Intent = Intent.createChooser(
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime.ifBlank { "*/*" }).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), title)

    /** 공유(카톡·메일 등 고르는 창) */
    fun shareIntent(uris: List<Uri>, mime: String, title: String = "공유"): Intent {
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        i.type = mime.ifBlank { "*/*" }; i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = android.content.ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
        return Intent.createChooser(i, title)
    }

    /** 카드에 넣을 파일 목록 */
    fun card(title: String, files: List<F>, note: String = ""): JSONObject = JSONObject().put("type", "files").put("title", title).put("note", note)
        .put("items", org.json.JSONArray().apply { files.forEach { put(it.toJson()) } })

    fun one(ctx: Context, uri: Uri): F {
        var size = 0L
        runCatching { ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) size = it.getLong(0) } }
        return F(uri, Attachments.nameOf(ctx, uri), ctx.contentResolver.getType(uri) ?: Attachments.guessMime(uri.toString()), size, System.currentTimeMillis(), "")
    }
}
