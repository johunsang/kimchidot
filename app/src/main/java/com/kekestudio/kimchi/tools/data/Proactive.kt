package com.kekestudio.kimchi.tools.data

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.content.Context
import com.kekestudio.kimchi.Device
import com.kekestudio.kimchi.tools.transit.MyPlaces
import com.kekestudio.kimchi.tr
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/**
 * 알아서 챙기기(묻지 않아도): DataWatchWorker 가 1시간마다 부른다. 같은 일은 하루 한 번(seen 열쇠).
 * ① 평일 출근 전(6~8시) 비·미세먼지 ② 공휴일 전날 저녁 ③ 비행 당일 인천공항 대기·주차
 * ④ 일정의 여행지: 해외면 외교부 여행경보 2단계 이상, 국내면 전날 저녁 날씨 ⑤ 토요일 오전 근처 축제.
 * 위치는 서버로 보내지 않는다(기상청 격자·시도 이름만). 결제·발송·확정은 하지 않는다.
 */
object Proactive {
    /** 여행지 낱말 → 나라(해외). 일정 제목·장소에서 찾는다 */
    val ABROAD = mapOf(
        "일본" to "일본", "도쿄" to "일본", "오사카" to "일본", "후쿠오카" to "일본", "삿포로" to "일본", "오키나와" to "일본", "교토" to "일본", "나고야" to "일본",
        "태국" to "태국", "방콕" to "태국", "푸켓" to "태국", "치앙마이" to "태국", "파타야" to "태국",
        "베트남" to "베트남", "다낭" to "베트남", "나트랑" to "베트남", "하노이" to "베트남", "호치민" to "베트남", "푸꾸옥" to "베트남",
        "필리핀" to "필리핀", "세부" to "필리핀", "보라카이" to "필리핀", "마닐라" to "필리핀", "보홀" to "필리핀",
        "대만" to "대만", "타이베이" to "대만", "홍콩" to "홍콩", "마카오" to "마카오", "중국" to "중국", "상하이" to "중국", "베이징" to "중국", "칭다오" to "중국",
        "싱가포르" to "싱가포르", "말레이시아" to "말레이시아", "코타키나발루" to "말레이시아", "쿠알라룸푸르" to "말레이시아",
        "인도네시아" to "인도네시아", "발리" to "인도네시아", "괌" to "미국", "사이판" to "미국", "하와이" to "미국", "미국" to "미국", "뉴욕" to "미국", "LA" to "미국",
        "프랑스" to "프랑스", "파리" to "프랑스", "이탈리아" to "이탈리아", "로마" to "이탈리아", "스페인" to "스페인", "바르셀로나" to "스페인", "영국" to "영국", "런던" to "영국",
        "튀르키예" to "튀르키예", "터키" to "튀르키예", "이스탄불" to "튀르키예", "호주" to "호주", "시드니" to "호주", "캐나다" to "캐나다", "몽골" to "몽골", "이집트" to "이집트")
    /** 국내 여행지 */
    val DOMESTIC = listOf("제주", "부산", "강릉", "속초", "여수", "경주", "전주", "포항", "통영", "거제", "남해", "가평", "양양", "춘천", "대구", "광주", "대전", "울산", "인천")

    data class Trip(val place: String, val country: String?)
    /** 일정 글자에서 여행지 찾기(순수 함수, 단위 시험). '여행·출장·휴가·항공·비행·숙소·호텔' 같은 말이 같은 줄에 있을 때만 */
    fun trips(eventsText: String): List<Trip> = eventsText.lines().filter { Regex("여행|출장|휴가|항공|비행|숙소|호텔|리조트|공항|✈").containsMatchIn(it) }.flatMap { line ->
        val abroad = ABROAD.entries.filter { line.contains(it.key) }.map { Trip(it.key, it.value) }
        abroad.ifEmpty { DOMESTIC.filter { line.contains(it) }.map { Trip(it, null) } }
    }.distinctBy { it.place }

    /** 시험용 시각(개발 빌드 시험 통로만 씀). null 이면 지금 */
    @Volatile var testNow: Calendar? = null
    private fun kst(): Calendar = (testNow?.clone() as? Calendar) ?: Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"))
    private fun today(c: Calendar = kst()) = "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))

    fun run(ctx: Context, seen: MutableSet<String>): List<String> {
        val c = kst(); val h = c.get(Calendar.HOUR_OF_DAY); val dow = c.get(Calendar.DAY_OF_WEEK); val d = today(c)
        val out = mutableListOf<String>()
        fun once(key: String, block: () -> String?) { if ("p|$key|$d" in seen) return; runCatching(block).getOrNull()?.let { seen += "p|$key|$d"; out += it } }

        // ① 평일 출근 전: 집(없으면 지금 위치) 기준 비·미세먼지
        if (dow in Calendar.MONDAY..Calendar.FRIDAY && h in 6..8) once("commute") {
            val home = MyPlaces.get(ctx, "home")
            val place = home?.name.orEmpty()
            val w = PublicKr.weather(ctx, place) ?: return@once null
            val pop = Regex("비 확률 (\\d+)%").find(w.lines().getOrNull(1).orEmpty())?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val (lat, lon) = home?.let { it.lat to it.lng } ?: Device.location(ctx) ?: return@once null
            val air = PublicKr.region(ctx, lat, lon)?.first?.let { sido ->
                runCatching { KimchiData.get("weather", mapOf("city" to sido.take(2))).optJSONArray("rows")?.optJSONObject(0) }.getOrNull() }
            val bad = air?.optString("pm25_grade")?.takeIf { it == "나쁨" || it == "매우 나쁨" } ?: air?.optString("pm10_grade")?.takeIf { it == "나쁨" || it == "매우 나쁨" }
            // 집 앞 버스(집이 저장돼 있으면 출근 시간에 함께)
            val bus = home?.let { PublicKr.bus(ctx, "집", fresh = true) }?.let { PublicKr.busLine(it, 3) }
            if (pop < 50 && bad == null && bus == null) null
            else listOfNotNull(if (pop >= 50) "☔ " + ctx.tr(R.string.t_pa_rain, pop) else null,
                bad?.let { g -> "😷 " + ctx.tr(R.string.t_pa_dust, ctx.tr(if (g == "매우 나쁨") R.string.t_pa_grade_vbad else R.string.t_pa_grade_bad)) },
                bus?.let { "🚌 " + ctx.tr(R.string.t_pa_bus, it) }).joinToString(" · ") + " (" + ctx.tr(R.string.t_pa_src_weather) + (if (bus != null) "·" + ctx.tr(R.string.t_pa_src_bus) else "") + ")"
        }

        // ② 공휴일 전날 저녁
        if (h in 18..21) once("holiday-eve") {
            val t = kst().apply { add(Calendar.DAY_OF_MONTH, 1) }
            val rows = KimchiData.get("holidays", mapOf("from" to today(t), "limit" to "1")).optJSONArray("rows")?.optJSONObject(0)
            rows?.takeIf { it.optString("date") == today(t) }?.let { "📅 " + ctx.tr(R.string.t_pa_holiday, it.optString("name")) }
        }

        // ③ 비행 당일: 출발 3~5시간 전 인천공항 대기·주차
        DataWatch.all(ctx).filter { it.optString("what") == "flight" && it.optString("date") == d }.forEach { f ->
            val dep = f.optLong("dep_at", 0); val left = dep - System.currentTimeMillis() / 1000
            if (dep > 0 && left in 3 * 3600..5 * 3600) once("airport-${f.optString("q")}") {
                val a = KimchiData.get("airport", emptyMap())
                val g = a.optJSONArray("rows"); val pk = a.optJSONArray("parking")
                val worst = (0 until (g?.length() ?: 0)).map { g!!.getJSONObject(it) }.maxByOrNull { it.optInt("wait_min") }
                val free = (0 until (pk?.length() ?: 0)).sumOf { pk!!.getJSONObject(it).optInt("free") }
                "🛂 " + ctx.tr(R.string.t_pa_airport, f.optString("q"), (left / 3600).toInt(), "${worst?.optInt("wait_min") ?: "?"}", "${worst?.optString("terminal")}", "${worst?.optString("gate")}", "%,d".format(free))
            }
        }

        // ④ 일정의 여행지
        val ev30 = runCatching { Device.events(ctx, 30) }.getOrDefault("")
        if (!ev30.startsWith("캘린더 권한")) {
            // 일정에 나온 여행지는 취향(travel)으로 기억 — 추정이라 sure=false, 같은 곳은 하루 한 번
            trips(ev30).forEach { t -> if ("p|taste-${t.place}|$d" !in seen) { seen += "p|taste-${t.place}|$d"; runCatching { com.kekestudio.kimchi.Taste.note(ctx, "travel", t.place, sure = false, src = "calendar") } } }
            trips(ev30).filter { it.country != null }.forEach { t ->
                once("travel-${t.country}") {
                    val r = KimchiData.get("travel", mapOf("country" to t.country!!)).optJSONArray("rows")
                    val top = (0 until (r?.length() ?: 0)).map { r!!.getJSONObject(it) }.maxByOrNull { it.optInt("level") }
                    top?.takeIf { it.optInt("level") >= 2 }?.let { "🧳 " + ctx.tr(R.string.t_pa_travel, t.place, t.country!!, it.optInt("level"), it.optString("level_name"), it.optString("remark").take(40)) }
                }
            }
            if (h in 18..21) {
                val tomorrow = kst().apply { add(Calendar.DAY_OF_MONTH, 1) }
                val tLine = ev30.lines().filter { it.contains(today(tomorrow)) || it.startsWith("%02d/%02d".format(tomorrow.get(Calendar.MONTH) + 1, tomorrow.get(Calendar.DAY_OF_MONTH))) }.joinToString("\n")
                trips(tLine).filter { it.country == null }.forEach { t ->
                    once("trip-weather-${t.place}") {
                        val w = PublicKr.weather(ctx, t.place) ?: return@once null
                        "🧳 " + ctx.tr(R.string.t_pa_trip_weather, t.place, w.lines().getOrNull(2)?.substringAfter(": ") ?: w.lines().first())
                    }
                }
            }
        }

        // ⑤ 토요일 오전: 근처 축제
        if (dow == Calendar.SATURDAY && h in 9..11) once("festival") {
            val (lat, lon) = Device.location(ctx) ?: MyPlaces.get(ctx, "home")?.let { it.lat to it.lng } ?: return@once null
            val sido = PublicKr.region(ctx, lat, lon)?.first?.replace(Regex("(특별시|광역시|특별자치시|특별자치도|도)$"), "") ?: return@once null
            val r = KimchiData.get("festival", mapOf("area" to sido)).optJSONArray("rows") ?: return@once null
            val list = (0 until r.length()).map { r.getJSONObject(it) }.filter { it.optString("start_d") <= d.replace("-", "") }.take(3)
            if (list.isEmpty()) null else "🎪 " + ctx.tr(R.string.t_pa_festival, sido, list.joinToString(", ") { it.optString("title") })
        }
        return out
    }
}
