package com.kekestudio.kimchi.phone

import android.content.Context
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient.FileChooserParams
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.kekestudio.kimchi.tr

/**
 * 앱 안 브라우저의 "파일 올리기"(input type=file).
 * 📎 첨부 중 받는 종류에 맞는 게 있으면 그걸 바로 넣고(블로그·인스타 올리기), 없으면 사진 고르기·파일 창을 띄운다.
 */
object WebUpload {
    fun choose(ctx: Context, cb: ValueCallback<Array<Uri>>?, p: FileChooserParams?): Boolean {
        if (cb == null) return false
        val accept = p?.acceptTypes.orEmpty().flatMap { it.split(",") }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val multiple = p?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
        val all = Attachments.list(ctx).filter { fits(it, accept) }
        val fit = all.filterNot { OthersMedia.isOthers(ctx, it.uri) }
        if (fit.isEmpty() && all.isNotEmpty()) PhoneHub.toast(ctx.tr(com.kekestudio.kimchi.R.string.p_others_block))
        if (fit.isNotEmpty()) {
            val pick = if (multiple) fit else listOf(fit.last())
            cb.onReceiveValue(pick.map { Uri.parse(it.uri) }.toTypedArray())
            PhoneHub.toast(ctx.tr(com.kekestudio.kimchi.R.string.p_uploaded, pick.size))
            return true
        }
        if (PhoneHub.activity == null) return false
        val mediaOnly = accept.isNotEmpty() && accept.all { it.startsWith("image/") || it.startsWith("video/") || it in IMG_EXT || it in VID_EXT }
        if (mediaOnly) {
            val img = accept.any { it.startsWith("image/") || it in IMG_EXT }; val vid = accept.any { it.startsWith("video/") || it in VID_EXT }
            val type = when { img && !vid -> ActivityResultContracts.PickVisualMedia.ImageOnly; vid && !img -> ActivityResultContracts.PickVisualMedia.VideoOnly
                else -> ActivityResultContracts.PickVisualMedia.ImageAndVideo }
            val req = PickVisualMediaRequest.Builder().setMediaType(type).build()
            if (multiple) PhoneHub.launch(ActivityResultContracts.PickMultipleVisualMedia(10), req) { cb.onReceiveValue(it.toTypedArray().takeIf { a -> a.isNotEmpty() }) }
            else PhoneHub.launch(ActivityResultContracts.PickVisualMedia(), req) { cb.onReceiveValue(it?.let { u -> arrayOf(u) }) }
        } else {
            val mimes = accept.filter { it.contains("/") }.ifEmpty { listOf("*/*") }.toTypedArray()
            if (multiple) PhoneHub.launch(ActivityResultContracts.OpenMultipleDocuments(), mimes) { cb.onReceiveValue(it.toTypedArray().takeIf { a -> a.isNotEmpty() }) }
            else PhoneHub.launch(ActivityResultContracts.OpenDocument(), mimes) { cb.onReceiveValue(it?.let { u -> arrayOf(u) }) }
        }
        return true
    }

    private val IMG_EXT = setOf(".jpg", ".jpeg", ".png", ".gif", ".webp", ".heic", ".heif", ".bmp")
    private val VID_EXT = setOf(".mp4", ".mov", ".m4v", ".webm", ".3gp", ".avi", ".mkv")

    private fun fits(a: Att, accept: List<String>): Boolean {
        if (accept.isEmpty() || accept.any { it == "*/*" || it == "*" }) return true
        val name = a.name.lowercase()
        return accept.any { t ->
            when {
                t.startsWith(".") -> name.endsWith(t)
                t.endsWith("/*") -> a.mime.startsWith(t.removeSuffix("*"))
                else -> a.mime == t
            }
        }
    }
}
