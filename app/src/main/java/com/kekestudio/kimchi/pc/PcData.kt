package com.kekestudio.kimchi.pc

import android.content.Context
import com.kekestudio.kimchi.DoListData
import com.kekestudio.kimchi.Lang
import com.kekestudio.kimchi.Schedules
import com.kekestudio.kimchi.Shop
import com.kekestudio.kimchi.Store
import com.kekestudio.kimchi.phone.Att
import com.kekestudio.kimchi.phone.Attachments
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * PC 화면이 폰과 비슷하게 보이도록 넘겨주는 자료(2026-11-27 사용자 "연결된 PC 에서도 폰과 비슷한 기능"):
 * 대화 기록 · 해줘 목록 · 예약 작업 · 예약 모드 장부, 그리고 PC 에서 붙인 사진·파일 받기.
 * 전부 보기용이다. 폰의 자료를 PC 에서 바꾸지 않는다(바꾸려면 PC 에서 글로 부탁한다).
 */
object PcData {
    /** 봉인해서 보내는 한 통의 한도(중계 서버 150만 자)에 넉넉히 들어가게 */
    private const val MAX = 500_000

    fun build(ctx: Context, what: String, lang: String): JSONObject = when (what) {
        "history" -> history(ctx)
        "dolist" -> doList(ctx, lang)
        "schedules" -> JSONObject().put("items", schedules(Schedules.all(ctx)))
        "ledger" -> JSONObject().put("on", Shop.on(ctx)).put("items", ledger(Shop.bookings(ctx)))
        "chongmu" -> com.kekestudio.kimchi.Chongmu.pcData(ctx)
        else -> JSONObject()
    }

    /** 폰의 최근 대화. 카드는 PC 가 그릴 수 있는 꼴로 바꾸고, 너무 크면 오래된 것부터 카드를 뺀다 */
    private fun history(ctx: Context): JSONObject {
        val rows = Store(ctx).messages().takeLast(40).map { m ->
            JSONObject().put("role", if (m.role == "user") "me" else "bot").put("text", m.text.take(20_000)).put("ts", m.ts)
                .put("cards", if (m.role == "user") JSONArray() else PcLink.forPc(ctx, m.actions))
        }
        return JSONObject().put("items", fit(rows))
    }
    internal fun fit(rows: List<JSONObject>): JSONArray {
        var size = rows.sumOf { it.toString().length }
        for (r in rows) { if (size <= MAX) break; val c = r.optJSONArray("cards") ?: continue; if (c.length() == 0) continue; size -= c.toString().length; r.put("cards", JSONArray()) }
        val keep = ArrayList(rows); while (size > MAX && keep.isNotEmpty()) size -= keep.removeAt(0).toString().length
        return JSONArray(keep)
    }

    /** 해줘 목록. PC 가 한국어면 한국어, 아니면 폰 언어에 맞춘 번역 자리(영어·중국어) */
    private fun doList(ctx: Context, lang: String): JSONObject {
        val ko = lang == "ko" || (lang.isEmpty() && Lang.code(ctx) == "ko")
        val secs = if (ko) DoListData.SECTIONS else DoListData.localized(ctx)
        return JSONObject().put("sections", sections(secs, ko))
    }
    internal fun sections(secs: List<DoListData.Section>, ko: Boolean) = JSONArray(secs.map { s ->
        JSONObject().put("title", if (ko) s.ko else s.en.ifBlank { s.ko }).put("items", JSONArray(s.items.map { i ->
            JSONObject().put("e", i.emoji).put("t", if (ko) i.ko else i.en.ifBlank { i.ko }).put("s", if (ko) i.koSub else i.enSub.ifBlank { i.koSub })
                .put("a", if (ko) i.koAsk else i.enAsk.ifBlank { i.koAsk })
        }))
    })

    internal fun schedules(all: List<JSONObject>) = JSONArray(all.sortedBy { it.optLong("next") }.take(100).map {
        JSONObject().put("id", it.optString("id")).put("prompt", it.optString("prompt").take(400)).put("repeat", it.optString("repeat")).put("next", it.optLong("next"))
    })

    /** 예약 장부: 오늘부터 가까운 날짜 순, 지난 것은 뒤에 최근 순 */
    internal fun ledger(a: JSONArray, today: String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.KOREA).format(java.util.Date())): JSONArray {
        val l = Shop.list(a)
        val key = { o: JSONObject -> o.optString("date") + " " + o.optString("time") }
        val coming = l.filter { it.optString("date") >= today }.sortedBy(key)
        val past = l.filter { it.optString("date") < today }.sortedByDescending(key)
        return JSONArray((coming + past).take(150).map { o ->
            JSONObject().put("id", o.optString("id")).put("name", o.optString("name")).put("number", o.optString("number")).put("date", o.optString("date"))
                .put("time", o.optString("time")).put("people", o.optInt("people")).put("menu", o.optString("menu")).put("note", o.optString("note").take(200))
                .put("status", o.optString("status")).put("past", o.optString("date") < today)
        })
    }

    // ---------- PC 에서 붙인 사진·파일 ----------
    private val files = ConcurrentHashMap<String, MutableList<Att>>()   // 부탁 번호 → 받은 파일
    private val OK_MIME = Regex("^(image/(jpeg|png|webp|gif)|application/pdf|text/(plain|csv))$")

    /** 파일 한 개를 폰 임시 폴더에 받아 둔다(부탁 하나에 3개, 한 개 60만 바이트까지) */
    fun receive(ctx: Context, rid: String, name: String, mime: String, b64: String): Boolean {
        if (rid.isEmpty() || !OK_MIME.matches(mime) || b64.length > 820_000) return false
        val list = files.getOrPut(rid) { java.util.Collections.synchronizedList(ArrayList()) }
        if (list.size >= 3) return false
        return runCatching {
            val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
            val dir = File(ctx.cacheDir, "capture").apply { mkdirs() }
            val f = File(dir, "pc_${System.currentTimeMillis()}_${list.size}." + ext(mime))
            f.writeBytes(bytes)
            list.add(Att(com.kekestudio.kimchi.phone.MediaIo.fileUri(ctx, f).toString(), mime, safeName(name).ifEmpty { f.name }))
            if (files.size > 20) files.keys.firstOrNull { it != rid }?.let { files.remove(it) }
            true
        }.getOrDefault(false)
    }
    /** 부탁을 시작하기 직전에 부른다: 받아 둔 파일을 이번 부탁의 첨부로 올린다 */
    fun attach(ctx: Context, rid: String): Int {
        val l = files.remove(rid)?.toList().orEmpty()
        if (l.isNotEmpty()) Attachments.add(ctx, l, replace = true)
        return l.size
    }
    internal fun ext(mime: String) = when (mime) { "image/jpeg" -> "jpg"; "image/png" -> "png"; "image/webp" -> "webp"; "image/gif" -> "gif"; "application/pdf" -> "pdf"; "text/csv" -> "csv"; else -> "txt" }
    internal fun safeName(n: String) = n.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_").trim().take(80)
}
