package com.kekestudio.kimchi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 녹화 다시 보기: 김치가 브라우저에서 한 일(열기·누르기·입력)마다 그 순간 화면을 작은 사진으로 폰 안에 남긴다.
 * 답 하나 = 녹화 하나. 최근 30개만 남긴다. 밖으로 보내지 않는다.
 */
object Recorder {
    private class Recording {
        val id = "${System.currentTimeMillis()}-${java.util.UUID.randomUUID()}"
        val steps = JSONArray()
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.KOREA)
    }
    private val current = ThreadLocal<Recording>()
    private fun dir(ctx: Context) = File(ctx.filesDir, "replay").apply { mkdirs() }

    fun begin() { current.set(Recording()) }

    /** 브라우저 동작 하나 기록(화면 사진 + 설명) */
    fun capture(ctx: Context, label: String) {
        val record = current.get() ?: return
        val id = record.id
        val steps = record.steps
        val shot = Browser.snapshot() ?: return
        val f = File(dir(ctx), "${id}_${steps.length()}.jpg")
        runCatching { f.outputStream().use { shot.compress(Bitmap.CompressFormat.JPEG, 70, it) } }
        val url = Browser.currentUrl()
        steps.put(JSONObject().put("t", record.fmt.format(Date())).put("label", label).put("url", url).put("img", f.name))
    }

    /** 끝: 기록이 있으면 녹화 번호를 돌려준다 */
    fun end(ctx: Context): String {
        val record = current.get() ?: return ""
        current.remove()
        val id = record.id
        val steps = record.steps
        if (steps.length() == 0) return ""
        File(dir(ctx), "$id.json").writeText(steps.toString())
        prune(ctx)
        return id
    }

    fun load(ctx: Context, id: String): JSONArray = runCatching { JSONArray(File(dir(ctx), "$id.json").readText()) }.getOrDefault(JSONArray())
    fun image(ctx: Context, name: String) = File(dir(ctx), name)

    private fun prune(ctx: Context) {
        val runs = dir(ctx).listFiles { f -> f.name.endsWith(".json") }?.sortedByDescending { it.name } ?: return
        runs.drop(30).forEach { old ->
            val id = old.name.removeSuffix(".json")
            dir(ctx).listFiles { f -> f.name.startsWith(id) }?.forEach { it.delete() }
        }
    }
}
