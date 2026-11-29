package com.kekestudio.kimchi.tools.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.*

/**
 * 비행기 위치: OpenSky Network 공개 상태·항적(키 없음, 비상업, 익명 하루 400크레딧), 노선은 adsbdb → hexdb(키 없음).
 * 저장하지 않는다(Cloudflare 가 막혀 폰에서 바로). 지도는 PlaneMap(OpenFreeMap 타일).
 */
object Planes {
    private val http = OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS).build()
    private const val OS = "https://opensky-network.org/api"
    /** 항공사 2자리(IATA) → 호출부호 3자리(ICAO) */
    val ICAO = mapOf("KE" to "KAL", "OZ" to "AAR", "7C" to "JJA", "LJ" to "JNA", "TW" to "TWB", "BX" to "ABL", "ZE" to "ESR", "RS" to "ASV",
        "YP" to "APZ", "RF" to "EOK", "JL" to "JAL", "NH" to "ANA", "CX" to "CPA", "SQ" to "SIA", "TG" to "THA", "VN" to "HVN", "CI" to "CAL",
        "BR" to "EVA", "MU" to "CES", "CA" to "CCA", "CZ" to "CSN", "UA" to "UAL", "DL" to "DAL", "AA" to "AAL", "VJ" to "VJC", "5J" to "CEB")

    /** KE123 → KAL123, 이미 3글자면 그대로. 모양이 틀리면 null */
    fun callsign(flight: String): String? {
        val f = flight.uppercase().replace(" ", "")
        Regex("^([A-Z]{3})(\\d{1,4})$").find(f)?.let { return f }
        val m = Regex("^([A-Z0-9]{2})(\\d{1,4})$").find(f) ?: return null
        return (ICAO[m.groupValues[1]] ?: return null) + m.groupValues[2]
    }

    /** 두 점 사이 거리(km) */
    fun km(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0; val dLat = Math.toRadians(lat2 - lat1); val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }

    private fun get(url: String): String = http.newCall(Request.Builder().url(url).header("User-Agent", "Kimchi-Android (open-source assistant)").build())
        .execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }

    /** OpenSky 상태 한 줄 → 비행기 */
    private fun plane(s: JSONArray) = JSONObject().put("icao24", s.optString(0)).put("call", s.optString(1).trim())
        .put("lat", s.optDouble(6)).put("lon", s.optDouble(5)).put("alt_m", if (s.isNull(7)) s.optDouble(13, 0.0) else s.optDouble(7))
        .put("speed_kmh", if (s.isNull(9)) 0 else (s.optDouble(9) * 3.6).toInt()).put("heading", s.optDouble(10, 0.0))
        .put("on_ground", s.optBoolean(8)).put("at", s.optLong(3))

    /** 영역 안 비행기들(크게 보기의 주변 비행기) */
    fun area(lamin: Double, lomin: Double, lamax: Double, lomax: Double): JSONArray {
        val st = JSONObject(get("$OS/states/all?lamin=$lamin&lomin=$lomin&lamax=$lamax&lomax=$lomax").ifBlank { "{}" }).optJSONArray("states") ?: JSONArray()
        return JSONArray().apply { for (i in 0 until st.length()) st.optJSONArray(i)?.takeIf { !it.isNull(6) }?.let { put(plane(it)) } }
    }

    /** 노선(출발·도착 공항). adsbdb 먼저, 없으면 hexdb */
    fun route(call: String): Pair<JSONObject, JSONObject>? = runCatching {
        val a = JSONObject(get("https://api.adsbdb.com/v0/callsign/$call").ifBlank { "{}" }).optJSONObject("response")?.optJSONObject("flightroute")
        if (a != null) {
            fun ap(o: JSONObject) = JSONObject().put("code", o.optString("iata_code").ifBlank { o.optString("icao_code") }).put("name", o.optString("municipality").ifBlank { o.optString("name") })
                .put("lat", o.optDouble("latitude")).put("lon", o.optDouble("longitude"))
            return@runCatching ap(a.getJSONObject("origin")) to ap(a.getJSONObject("destination"))
        }
        val r = JSONObject(get("https://hexdb.io/api/v1/route/icao/$call").ifBlank { "{}" }).optString("route").split("-")
        if (r.size < 2) return@runCatching null
        fun ap(icao: String) = JSONObject(get("https://hexdb.io/api/v1/airport/icao/$icao")).let {
            JSONObject().put("code", it.optString("iata").ifBlank { icao }).put("name", it.optString("airport")).put("lat", it.optDouble("latitude")).put("lon", it.optDouble("longitude"))
        }
        ap(r.first()) to ap(r.last())
    }.getOrNull()

    /** 지나온 경로(OpenSky tracks) — 점이 많으면 150개로 줄인다 */
    fun track(icao24: String): JSONArray {
        val p = JSONObject(get("$OS/tracks/all?icao24=$icao24&time=0").ifBlank { "{}" }).optJSONArray("path") ?: return JSONArray()
        val step = max(1, p.length() / 150)
        return JSONArray().apply { for (i in 0 until p.length() step step) p.getJSONArray(i).let { put(JSONArray().put(it.optDouble(1)).put(it.optDouble(2))) } }
    }

    /** 남은 거리·도착 예상(분). 노선이 지나온 경로와 맞지 않으면(출발 공항이 200km 넘게 떨어짐) 노선을 버린다 */
    fun enrich(p: JSONObject, dep: JSONObject?, arr: JSONObject?, trk: JSONArray): JSONObject {
        var d = dep; var a = arr
        if (d != null && trk.length() > 0) {
            val s = trk.getJSONArray(0)
            val nearTakeoff = p.optDouble("alt_m") > 3000 && s.optDouble(0) != 0.0 && km(s.optDouble(0), s.optDouble(1), d.optDouble("lat"), d.optDouble("lon")) > 200
            if (nearTakeoff) { d = null; a = null }
        }
        d?.let { p.put("dep", it) }; a?.let { p.put("arr", it) }
        p.put("track", trk)
        if (a != null) {
            val left = km(p.optDouble("lat"), p.optDouble("lon"), a.optDouble("lat"), a.optDouble("lon"))
            p.put("left_km", left.roundToInt())
            val v = p.optDouble("speed_kmh")
            if (v > 150 && !p.optBoolean("on_ground")) p.put("eta_min", (left / v * 60).roundToInt())
        }
        return p
    }

    fun find(flight: String): JSONObject {
        val call = callsign(flight) ?: return JSONObject().put("rows", JSONArray()).put("note", "편명을 KE123 처럼 주세요")
        val st = JSONObject(get("$OS/states/all?lamin=-10&lomin=60&lamax=65&lomax=180").ifBlank { "{}" }).optJSONArray("states") ?: JSONArray()
        for (i in 0 until st.length()) {
            val s = st.getJSONArray(i)
            if (s.optString(1).trim() != call || s.isNull(6)) continue
            val p = plane(s).put("flight", flight.uppercase().replace(" ", "")).put("src", "OpenSky Network")
                .put("map", "https://www.google.com/maps?q=${s.optDouble(6)},${s.optDouble(5)}")
            val r = route(call)
            enrich(p, r?.first, r?.second, runCatching { track(p.optString("icao24")) }.getOrDefault(JSONArray()))
            return JSONObject().put("rows", JSONArray().put(p))
        }
        return JSONObject().put("rows", JSONArray()).put("note", "$call 은 지금 아시아·태평양 하늘에 안 보임(이륙 전·착륙 뒤·범위 밖)")
    }

    /** 지금 위치만 다시(30초 갱신용): 비행기 주변 좁은 영역 1크레딧 */
    fun refresh(icao24: String, lat: Double, lon: Double): JSONObject? =
        area(lat - 2, lon - 2, lat + 2, lon + 2).let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optString("icao24") == icao24 } }
}
