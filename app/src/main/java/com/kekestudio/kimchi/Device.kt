package com.kekestudio.kimchi

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.provider.CalendarContract
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/** 폰 안의 일정·위치, 무료 날씨(Open-Meteo, 키 없음) */
object Device {
    private val http = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA)
    private fun has(ctx: Context, p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** 오늘부터 days 일 동안의 일정 */
    fun events(ctx: Context, days: Int): String {
        if (!has(ctx, Manifest.permission.READ_CALENDAR)) return "캘린더 권한이 없음. 사용자에게 허용해 달라고 말할 것"
        val start = System.currentTimeMillis() - 60 * 60 * 1000
        val end = start + days.coerceIn(1, 31) * 86_400_000L
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(start.toString()).appendPath(end.toString()).build()
        val out = StringBuilder()
        ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.ALL_DAY),
            null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
            while (c.moveToNext() && out.length < 4000) {
                val allDay = c.getInt(4) == 1
                out.append(if (allDay) SimpleDateFormat("yyyy-MM-dd", Locale.KOREA).format(Date(c.getLong(1))) + " 종일"
                    else fmt.format(Date(c.getLong(1))) + "~" + SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(c.getLong(2))))
                out.append(" ").append(c.getString(0) ?: "")
                c.getString(3)?.takeIf { it.isNotBlank() }?.let { out.append(" @").append(it) }
                out.append("\n")
            }
        }
        return out.toString().ifEmpty { "(일정 없음)" }
    }

    /** 승인 카드에서 바로 일정 넣기. 실패하면 null → 캘린더 화면으로 */
    fun addEvent(ctx: Context, title: String, start: Long, end: Long, place: String): String? {
        if (!has(ctx, Manifest.permission.WRITE_CALENDAR)) return null
        // 구글 계정 캘린더(구글 캘린더로 동기화)를 먼저, 없으면 쓸 수 있는 기본 캘린더
        val calId = ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.IS_PRIMARY, CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.Calendars.OWNER_ACCOUNT, CalendarContract.Calendars.ACCOUNT_NAME),
            CalendarContract.Calendars.VISIBLE + "=1", null, null)?.use { c ->
            var best: Long? = null; var score = -1
            while (c.moveToNext()) {
                if (c.getInt(2) < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) continue
                val google = c.getString(3) == "com.google"
                val own = c.getString(4) == c.getString(5)   // 내 계정 이름과 같은 캘린더 = 기본 구글 캘린더
                val sc = (if (google) 4 else 0) + (if (own) 2 else 0) + (if (c.getInt(1) == 1) 1 else 0)
                if (sc > score) { score = sc; best = c.getLong(0) }
            }
            best
        } ?: return null
        val v = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calId)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, start)
            put(CalendarContract.Events.DTEND, if (end > start) end else start + 3_600_000)
            put(CalendarContract.Events.EVENT_LOCATION, place)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        return runCatching { ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v); "캘린더에 넣었어요" }.getOrNull()
    }

    /** 지금 위치가 필요한 부탁(날씨·길찾기)에서 쓴다. 권한이 없으면 그 자리에서 한 번 묻고 받는다(작업 스레드에서만 묻는다)
     *  2026-11-22 사용자 "왜 위치를 기본으로 가지고 오질 않지?": 새로 깐 폰에서 권한을 묻지 않고 "어디세요?"라고 되물었다 */
    @Volatile private var locAskedAt = 0L
    fun locationOrAsk(ctx: Context): Pair<Double, Double>? {
        // 거절했으면 5분 동안은 다시 묻지 않는다(부탁마다 창이 뜨지 않게)
        if (!has(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) && android.os.Looper.myLooper() != android.os.Looper.getMainLooper() &&
            System.currentTimeMillis() - locAskedAt > 5 * 60_000) {
            locAskedAt = System.currentTimeMillis()
            if (Perms.ensure(ctx, arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), "📍 지금 위치")) locAskedAt = 0L
        }
        if (has(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) && locationOff(ctx)) ensureLocation(ctx)
        return location(ctx)
    }

    @SuppressLint("MissingPermission")
    fun location(ctx: Context): Pair<Double, Double>? {
        if (!has(ctx, Manifest.permission.ACCESS_COARSE_LOCATION)) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val last = lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 30 * 60_000) return last.latitude to last.longitude
        // 최근 위치가 없으면 새로 한 번 받는다(최대 10초)
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER)
                .firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            if (provider != null) {
                val latch = java.util.concurrent.CountDownLatch(1)
                var got: android.location.Location? = null
                runCatching {
                    lm.getCurrentLocation(provider, null, ctx.mainExecutor) { got = it; latch.countDown() }
                    latch.await(10, java.util.concurrent.TimeUnit.SECONDS)
                }
                got?.let { return it.latitude to it.longitude }
            }
        }
        return last?.let { it.latitude to it.longitude }
    }

    /** 화면 쪽이 "위치 켜기" 창을 띄운다(MainActivity 가 채움) */
    var requestLocationOn: (() -> Unit)? = null

    /** 위치가 꺼져 있으면 켜기 창을 띄우고 최대 20초 기다린다. 켜졌으면 true */
    fun ensureLocation(ctx: Context): Boolean {
        if (!locationOff(ctx)) return true
        val ask = requestLocationOn ?: return false
        ask()
        val end = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < end) { if (!locationOff(ctx)) { Thread.sleep(1500); return true }; Thread.sleep(500) }
        return false
    }

    fun locationOff(ctx: Context) = ctx.getSystemService(LocationManager::class.java)?.let { !androidx.core.location.LocationManagerCompat.isLocationEnabled(it) } == true

    fun whereAmI(ctx: Context): String {
        if (locationOff(ctx) && !ensureLocation(ctx)) return "폰의 위치 기능이 꺼져 있음(켜기 창을 띄웠지만 켜지 않음). 사용자에게 상단 빠른 설정에서 '위치'를 켜 달라고 말하고, 그동안은 동네 이름을 물어볼 것"
        val (lat, lon) = location(ctx) ?: return "위치를 모름(위치 권한이 없거나 최근 위치 없음)"
        val name = runCatching {
            val j = get("https://nominatim.openstreetmap.org/reverse?format=json&accept-language=ko&lat=$lat&lon=$lon")
            JSONObject(j).optString("display_name")
        }.getOrDefault("")
        return "위도 $lat, 경도 $lon ${if (name.isNotEmpty()) "($name)" else ""}"
    }

    /** 묻지 않고 바로 아는 위치만(위치가 꺼져 있거나 권한이 없으면 null — 창을 띄우지 않는다) */
    fun hereQuick(ctx: Context): String? {
        if (locationOff(ctx)) return null
        location(ctx) ?: return null
        return whereAmI(ctx).takeIf { it.startsWith("위도") }
    }

    /** place 가 비면 현재 위치 날씨 */
    fun weather(ctx: Context, place: String): String {
        val (lat, lon, label) = if (place.isBlank()) {
            val l = locationOrAsk(ctx)
            if (l == null) Triple(37.5665, 126.9780, if (locationOff(ctx)) "서울(폰 위치가 꺼져 있어 서울 기준. 사용자에게 위치를 켜 달라고 말할 것)" else "서울(위치 모름)") else Triple(l.first, l.second, "현재 위치")
        } else {
            val g = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=ko&name=" + URLEncoder.encode(place, "UTF-8")))
            val r = g.optJSONArray("results")?.optJSONObject(0) ?: return "‘$place’ 위치를 못 찾음"
            Triple(r.getDouble("latitude"), r.getDouble("longitude"), r.optString("name"))
        }
        val w = JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&timezone=Asia%2FSeoul" +
                "&current=temperature_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code&forecast_days=3"))
        val cur = w.getJSONObject("current"); val d = w.getJSONObject("daily")
        val sb = StringBuilder("$label 지금 ${cur.optDouble("temperature_2m")}°C(체감 ${cur.optDouble("apparent_temperature")}°C), ${code(cur.optInt("weather_code"))}, 바람 ${cur.optDouble("wind_speed_10m")}km/h\n")
        val days = d.getJSONArray("time")
        for (i in 0 until days.length()) sb.append("${days.getString(i)}: ${d.getJSONArray("temperature_2m_min").optDouble(i)}~${d.getJSONArray("temperature_2m_max").optDouble(i)}°C, ${code(d.getJSONArray("weather_code").optInt(i))}, 비 확률 ${d.getJSONArray("precipitation_probability_max").optInt(i)}%\n")
        return sb.toString()
    }

    private fun code(c: Int) = when (c) {
        0 -> "맑음"; 1, 2 -> "구름 조금"; 3 -> "흐림"; 45, 48 -> "안개"
        in 51..57 -> "이슬비"; in 61..67 -> "비"; in 71..77 -> "눈"; in 80..82 -> "소나기"; in 85..86 -> "눈 소나기"
        in 95..99 -> "뇌우"; else -> "날씨 코드 $c"
    }

    private fun get(url: String): String = http.newCall(Request.Builder().url(url)
        .header("User-Agent", "Kimchi-Android/0.2 (open-source assistant)").build()).execute().use { it.body?.string().orEmpty() }
}
