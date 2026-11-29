package com.kekestudio.kimchi.tools.data

import android.content.Context
import android.location.Geocoder
import com.kekestudio.kimchi.Device
import com.kekestudio.kimchi.tools.transit.MyPlaces
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.*

/**
 * 공공데이터(김치 데이터 서버 경유): 기상청 동네예보·약국·응급실.
 * 정확한 위치는 서버로 보내지 않는다 — 기상청 격자(약 5km)나 시도·시군구 이름만 보내고, 거리순 정렬은 폰에서 한다.
 */
object PublicKr {
    /** 기상청 격자 변환(Lambert Conformal Conic, 기상청 공식 상수) */
    fun grid(lat: Double, lon: Double): Pair<Int, Int> {
        val re = 6371.00877 / 5.0; val deg = PI / 180.0
        val slat1 = 30.0 * deg; val slat2 = 60.0 * deg; val olon = 126.0 * deg; val olat = 38.0 * deg
        var sn = tan(PI * 0.25 + slat2 * 0.5) / tan(PI * 0.25 + slat1 * 0.5); sn = ln(cos(slat1) / cos(slat2)) / ln(sn)
        var sf = tan(PI * 0.25 + slat1 * 0.5); sf = sf.pow(sn) * cos(slat1) / sn
        var ro = tan(PI * 0.25 + olat * 0.5); ro = re * sf / ro.pow(sn)
        var ra = tan(PI * 0.25 + lat * deg * 0.5); ra = re * sf / ra.pow(sn)
        var theta = lon * deg - olon; if (theta > PI) theta -= 2 * PI; if (theta < -PI) theta += 2 * PI; theta *= sn
        return (floor(ra * sin(theta) + 43 + 0.5)).toInt() to (floor(ro - ra * cos(theta) + 136 + 0.5)).toInt()
    }

    /** 기상청 예보 글자 — Device.weather 와 같은 모양(브리핑이 '날짜: 최저~최고°C, 하늘, 비 확률 N%' 줄을 읽는다). 못 하면 null */
    fun weather(ctx: Context, place: String): String? = runCatching {
        val (lat, lon, label) = where(ctx, place) ?: return null
        val (nx, ny) = grid(lat, lon)
        KimchiData.bind(ctx)
        val d = KimchiData.get("forecast", mapOf("nx" to nx.toString(), "ny" to ny.toString()))
        val rows = d.optJSONArray("rows") ?: return null
        if (rows.length() == 0) return null
        val n = d.optJSONObject("now") ?: JSONObject()
        val sb = StringBuilder("$label 지금 ${n.optDouble("temp")}°C, ${n.optString("sky")}, 습도 ${n.optInt("hum")}%, 바람 ${n.optDouble("wind")}m/s (기상청 동네예보, ${d.optString("region")})\n")
        for (i in 0 until rows.length()) {
            val r = rows.getJSONObject(i); val dt = r.optString("date")
            sb.append("${dt.take(4)}-${dt.substring(4, 6)}-${dt.substring(6, 8)}: ${r.opt("min")}~${r.opt("max")}°C, ${r.optString("sky")}, 비 확률 ${r.opt("pop")}%\n")
        }
        d.optJSONObject("uv")?.let { sb.append("자외선 오늘 최고 ${it.optInt("max")}(${it.optString("grade")})\n") }
        sb.append("(출처: 기상청)")
        sb.toString()
    }.getOrNull()

    /** 장소 → 위도·경도·이름. place 가 비면 폰 위치 */
    fun where(ctx: Context, place: String): Triple<Double, Double, String>? {
        if (place.isBlank()) { val l = Device.locationOrAsk(ctx) ?: return null; return Triple(l.first, l.second, "현재 위치") }
        val a = runCatching { Geocoder(ctx, Locale.KOREA).getFromLocationName(place, 1)?.firstOrNull() }.getOrNull() ?: return null
        return Triple(a.latitude, a.longitude, place)
    }

    /** 시도·시군구 이름(폰 안 Geocoder). 경기도 수원시 영통구 → ("경기도", "수원시 영통구") */
    fun region(ctx: Context, lat: Double, lon: Double): Pair<String, String>? {
        val a = runCatching { Geocoder(ctx, Locale.KOREA).getFromLocation(lat, lon, 1)?.firstOrNull() }.getOrNull() ?: return null
        val sido = a.adminArea ?: return null
        val city = a.locality.orEmpty(); val sub = a.subLocality.orEmpty()
        val gu = when {
            sido.endsWith("도") && city.endsWith("시") && sub.endsWith("구") -> "$city $sub"
            sub.endsWith("구") || sub.endsWith("군") -> sub
            city.isNotBlank() -> city
            else -> sub
        }
        return sido to gu
    }

    /** 가까운 정류장 버스 도착(경기·전국 TAGO). 서버에는 약 500m 칸으로 뭉갠 좌표만 보낸다 */
    fun bus(ctx: Context, place: String, fresh: Boolean = false): JSONObject? = runCatching {
        val (lat, lon, label) = MyPlaces.keyOf(place)?.let { k -> MyPlaces.get(ctx, k)?.let { Triple(it.lat, it.lng, MyPlaces.label(k)) } } ?: where(ctx, place) ?: return null
        KimchiData.bind(ctx)
        val d = KimchiData.get("bus", mapOf("lat" to "%.3f".format(Math.round(lat * 200) / 200.0), "lon" to "%.3f".format(Math.round(lon * 200) / 200.0), "fresh" to if (fresh) "1" else ""))
        val rows = d.optJSONArray("rows") ?: JSONArray()
        // 거리순(폰에서), 정류장마다 가까운 도착 4개
        val list = (0 until rows.length()).map { rows.getJSONObject(it) }.sortedBy { km(lat, lon, it.optDouble("lat"), it.optDouble("lon")) }
        d.put("rows", JSONArray(list)).put("label", label)
    }.getOrNull()

    /** 버스 한 줄 요약: "정류장: 4500 1분, 20-2 1분 …" */
    fun busLine(d: JSONObject, n: Int = 4): String? {
        val s = d.optJSONArray("rows")?.optJSONObject(0) ?: return null
        val a = s.optJSONArray("arrivals") ?: return null
        if (a.length() == 0) return null
        return s.optString("name") + ": " + (0 until minOf(n, a.length())).joinToString(", ") { a.getJSONObject(it).let { b -> "${b.optString("route")} ${b.optInt("min")}분" } }
    }

    fun km(lat1: Double, lon1: Double, lat2: Double, lon2: Double) = Planes.km(lat1, lon1, lat2, lon2)

    /** 지금 문 연 약국(국립중앙의료원) — 가까운 순 n개 */
    fun pharmacies(ctx: Context, area: String, n: Int = 8): JSONObject? = runCatching {
        val (lat, lon, _) = where(ctx, area) ?: return null
        val (sido, gu) = region(ctx, lat, lon) ?: return null
        KimchiData.bind(ctx)
        val d = KimchiData.get("pharmacy", mapOf("sido" to sido, "gu" to gu))
        val rows = d.optJSONArray("rows") ?: JSONArray()
        val list = (0 until rows.length()).map { rows.getJSONObject(it) }
            .onEach { it.put("km", "%.1f".format(km(lat, lon, it.optDouble("lat"), it.optDouble("lon"))).toDouble()) }
            .sortedBy { it.optDouble("km") }.take(n)
        JSONObject().put("source", "국립중앙의료원(공식, 지금 영업 시간인 곳)").put("region", "$sido $gu").put("open_now", JSONArray(list.map {
            JSONObject().put("name", it.optString("name")).put("tel", it.optString("tel")).put("addr", it.optString("addr"))
                .put("km", it.optDouble("km")).put("until", it.optString("until").let { u -> if (u.length == 4) "${u.take(2)}:${u.drop(2)}까지" else u })
                .put("lat", it.optDouble("lat")).put("lng", it.optDouble("lon"))
        })).put("note", d.optString("note"))
    }.getOrNull()

    /** 응급실 실시간 가용 병상(국립중앙의료원) */
    fun ers(ctx: Context, area: String): JSONObject? = runCatching {
        val (lat, lon, _) = where(ctx, area) ?: return null
        val (sido, gu) = region(ctx, lat, lon) ?: return null
        KimchiData.bind(ctx)
        var d = KimchiData.get("er", mapOf("sido" to sido, "gu" to gu))
        if ((d.optJSONArray("rows")?.length() ?: 0) == 0) d = KimchiData.get("er", mapOf("sido" to sido))
        val rows = d.optJSONArray("rows") ?: JSONArray()
        JSONObject().put("source", "국립중앙의료원 응급실 실시간 가용 병상").put("region", "$sido $gu").put("er", JSONArray((0 until rows.length()).map { rows.getJSONObject(it) }.map {
            JSONObject().put("name", it.optString("name")).put("tel", it.optString("tel"))
                .put("beds", it.optInt("beds").let { b -> if (b < 0) "포화(${b})" else "${b}병상" }).put("ct", it.optBoolean("ct"))
        })).put("note", d.optString("note"))
    }.getOrNull()
}
