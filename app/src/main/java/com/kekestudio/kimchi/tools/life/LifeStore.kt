package com.kekestudio.kimchi.tools.life

import android.content.Context
import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/** 생활 기능(급식·경조사·구독·분리배출·청약 등)이 같이 쓰는 폰 안 저장소. 서버로 보내지 않는다 */
object LifeStore {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_life", Context.MODE_PRIVATE)
    fun list(ctx: Context, key: String): MutableList<JSONObject> {
        val a = runCatching { JSONArray(sp(ctx).getString(key, "[]")) }.getOrDefault(JSONArray())
        return MutableList(a.length()) { a.getJSONObject(it) }
    }
    fun save(ctx: Context, key: String, l: List<JSONObject>) = sp(ctx).edit().putString(key, JSONArray(l).toString()).apply()
    fun obj(ctx: Context, key: String): JSONObject = runCatching { JSONObject(sp(ctx).getString(key, "{}")!!) }.getOrDefault(JSONObject())
    fun putObj(ctx: Context, key: String, o: JSONObject) = sp(ctx).edit().putString(key, o.toString()).apply()
}

/** 받은 문자 한 통 */
data class SmsItem(val date: Long, val addr: String, val body: String)

/** 받은 문자에서 정규식에 맞는 것만 골라 읽는다(폰 안에서만) */
object SmsScan {
    fun find(ctx: Context, re: Regex, days: Int = 400, max: Int = 300): List<SmsItem> {
        if (!canRead(ctx)) return emptyList()
        val since = System.currentTimeMillis() - days * 86_400_000L
        val out = mutableListOf<SmsItem>()
        ctx.contentResolver.query(Uri.parse("content://sms/inbox"), arrayOf("address", "body", "date"),
            "date > ?", arrayOf(since.toString()), "date DESC")?.use { c ->
            while (c.moveToNext() && out.size < max) {
                val body = c.getString(1) ?: continue
                if (re.containsMatchIn(body)) out.add(SmsItem(c.getLong(2), c.getString(0) ?: "", body))
            }
        }
        return out
    }
    fun canRead(ctx: Context) = com.kekestudio.kimchi.Sms.canRead(ctx)
}

/** 공공 자료 받기(공식 공개 API·웹만) */
object LifeHttp {
    private val http = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).followRedirects(true).build()
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130 Mobile Safari/537.36"
    /** PC 화면 UA: 휴대폰 UA 면 모바일 사이트로 넘기는 곳(메가박스 등)에 쓴다 */
    const val PC_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130 Safari/537.36"
    fun get(url: String, ua: String = UA): String {
        val req = Request.Builder().url(url).header("User-Agent", ua).header("Accept-Language", "ko-KR").build()
        http.newCall(req).execute().use { r -> return r.body?.string().orEmpty() }
    }
    /** 공개 시간표 API(POST). contentType 예: application/json, application/x-www-form-urlencoded */
    fun post(url: String, body: String, contentType: String, ua: String = UA): String {
        val req = Request.Builder().url(url).header("User-Agent", ua).header("Accept-Language", "ko-KR")
            .post(body.toRequestBody("$contentType; charset=utf-8".toMediaType())).build()
        http.newCall(req).execute().use { r -> return r.body?.string().orEmpty() }
    }
}

/** 날짜 말 → yyyy-MM-dd */
object LifeDates {
    val YMD: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    fun parse(s: String, today: LocalDate = LocalDate.now()): LocalDate? {
        val t = s.trim()
        if (t.isEmpty()) return null
        when (t) { "오늘" -> return today; "내일" -> return today.plusDays(1); "모레" -> return today.plusDays(2); "어제" -> return today.minusDays(1) }
        Regex("(\\d{4})[-./년\\s]*(\\d{1,2})[-./월\\s]*(\\d{1,2})").find(t)?.let { m ->
            return runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
        }
        Regex("(\\d{1,2})[-./월\\s]+(\\d{1,2})").find(t)?.let { m ->
            val d = runCatching { LocalDate.of(today.year, m.groupValues[1].toInt(), m.groupValues[2].toInt()) }.getOrNull() ?: return null
            return if (d.isBefore(today.minusDays(60))) d.plusYears(1) else d
        }
        return null
    }
}
