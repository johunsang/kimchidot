package com.kekestudio.kimchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 만든 보고서를 폰에 보관(마크다운 파일 + 목록), 노션에 저장한 주소도 기록 */
object ReportStore {
    private fun dir(ctx: Context) = File(ctx.filesDir, "reports").apply { mkdirs() }
    private fun index(ctx: Context) = File(dir(ctx), "index.json")

    @Synchronized fun list(ctx: Context): JSONArray = runCatching {
        JSONArray(android.util.AtomicFile(index(ctx)).openRead().bufferedReader().use { it.readText() })
    }.getOrDefault(JSONArray())

    private fun saveIndex(ctx: Context, rows: JSONArray) {
        val index = android.util.AtomicFile(index(ctx))
        val output = index.startWrite()
        try {
            output.write(rows.toString().toByteArray(Charsets.UTF_8))
            index.finishWrite(output)
        } catch (e: Exception) {
            index.failWrite(output)
            throw e
        }
    }

    /** 새 보고서 저장, id 를 돌려준다 */
    @Synchronized fun add(ctx: Context, title: String, markdown: String, format: String = ""): String {
        val now = System.currentTimeMillis()
        var key = now
        while (File(dir(ctx), "$key.md").exists()) key++
        val id = key.toString()
        val source = File(dir(ctx), "$id.md")
        val attachment = if (format.isEmpty()) null else ReportFiles.file(ctx, id, format)
        try {
            if (attachment != null) {
                if (format == "pdf") ReportFiles.writePdf(attachment, title, markdown)
                else OfficeDocument.write(attachment, format, title, markdown) { ctx.assets.open("documents/slides.pptx") }
            }
            source.writeText(markdown)
            val entry = JSONObject().put("id", id).put("title", title).put("at", now).put("notion", "")
            if (attachment != null) entry.put("format", format)
            val rows = list(ctx).put(entry)
            while (rows.length() > 100) rows.remove(0)
            saveIndex(ctx, rows)
            return id
        } catch (e: Exception) {
            source.delete()
            attachment?.delete()
            throw e
        }
    }

    /** 보관함에서 하나 지우기(회의록을 지우거나 다시 정리할 때) */
    @Synchronized fun remove(ctx: Context, id: String) {
        if (id.isBlank()) return
        val l = list(ctx); val out = JSONArray()
        for (i in 0 until l.length()) l.getJSONObject(i).let { if (it.optString("id") != id) out.put(it) }
        saveIndex(ctx, out)
        File(dir(ctx), "$id.md").delete()
        if (id.matches(Regex("[0-9]+"))) ReportFiles.mime.keys.forEach { ReportFiles.file(ctx, id, it).delete() }
    }

    fun last(ctx: Context): JSONObject? = list(ctx).let { if (it.length() == 0) null else it.getJSONObject(it.length() - 1) }

    @Synchronized fun setNotion(ctx: Context, id: String, url: String) {
        val l = list(ctx)
        for (i in 0 until l.length()) if (l.getJSONObject(i).optString("id") == id) l.getJSONObject(i).put("notion", url)
        saveIndex(ctx, l)
    }
}
