package com.kekestudio.kimchi.tools.bus

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate

/** 버스 터미널: kind = express(고속, 코버스) | intercity(시외, 티머니) */
data class Terminal(val kind: String, val code: String, val name: String)

/** 배차 한 편 */
data class Bus(val kind: String, val depCode: String, val depName: String, val arrCode: String, val arrName: String,
               val date: String, val time: String, val grade: String, val company: String, val fare: Int,
               val rest: Int, val total: Int, val minutes: Int) {
    fun toJson(): JSONObject = JSONObject().put("kind", kind).put("depCode", depCode).put("depName", depName).put("arrCode", arrCode)
        .put("arrName", arrName).put("date", date).put("time", time).put("grade", grade).put("company", company)
        .put("fare", fare).put("rest", rest).put("total", total).put("minutes", minutes)
    companion object {
        fun of(o: JSONObject) = Bus(o.optString("kind"), o.optString("depCode"), o.optString("depName"), o.optString("arrCode"), o.optString("arrName"),
            o.optString("date"), o.optString("time"), o.optString("grade"), o.optString("company"), o.optInt("fare"),
            o.optInt("rest"), o.optInt("total"), o.optInt("minutes"))
    }
}

/** 코버스(고속)·티머니(시외) 공개 배차 자료 읽기, 터미널 이름 맞추기, 날짜·시간대 말 풀기 */
object BusData {
    const val EXPRESS = "express"; const val INTERCITY = "intercity"
    const val KOBUS = "https://www.kobus.co.kr"
    const val TXBUS = "https://txbus.t-money.co.kr"

    /** 도시 이름 → 그 도시 큰 터미널(앞이 먼저) */
    private val CITY = mapOf(
        "서울" to listOf("서울경부", "센트럴시티(서울)", "동서울", "서울남부", "상봉"),
        "대전" to listOf("대전복합", "대전청사(샘머리)", "대전청사(선사유적)", "유성복합", "대전도룡"),
        "부산" to listOf("부산", "서부산(사상)", "부산서부(사상)", "부산동부", "부산해운대"),
        "대구" to listOf("동대구", "서대구", "대구서부"),
        "광주" to listOf("광주(유·스퀘어)", "광주비아"),
        "청주" to listOf("청주고속터미널", "청주(센트럴)", "청주", "청주북부"),
        "전주" to listOf("전주고속터미널", "전주호남제일문", "전주"),
        "세종" to listOf("세종터미널", "세종청사", "세종시청"),
        "인천" to listOf("인천", "인천공항T1", "인천공항T2"),
        "강남" to listOf("서울경부", "센트럴시티(서울)"),
        "고터" to listOf("서울경부", "센트럴시티(서울)"),
        "센트럴" to listOf("센트럴시티(서울)"),
        "남부터미널" to listOf("서울남부"),
        "사상" to listOf("서부산(사상)", "부산서부(사상)"),
    )

    /** "서울 고속버스터미널" → "서울" */
    fun word(name: String) = name.replace(Regex("고속버스|시외버스|버스|종합|터미널|정류장|정류소|에서|으로|까지|가는|출발|도착|\\s+"), "").trim()

    /** 이름에 맞는 터미널(많아야 max 곳): 똑같음 > 도시 대표 > 앞이 같음 > 포함. 휴게소는 뺀다 */
    fun match(terms: List<Terminal>, name: String, max: Int = 3): List<Terminal> {
        val w = word(name); if (w.isEmpty()) return emptyList()
        val pool = terms.filter { !it.name.contains("(휴)") }.distinctBy { it.kind + it.name }
        fun n(t: Terminal) = t.name.replace(" ", "")
        val out = mutableListOf<Terminal>()
        fun add(l: List<Terminal>) = l.forEach { if (out.none { o -> o.kind == it.kind && o.name == it.name }) out.add(it) }
        add(pool.filter { n(it) == w })
        CITY[w]?.forEach { c -> add(pool.filter { n(it) == c.replace(" ", "") }) }
        add(pool.filter { n(it).startsWith(w) }.sortedBy { it.name.length })
        add(pool.filter { n(it).contains(w) }.sortedBy { it.name.length })
        return out.take(max)
    }

    /** 코버스 노선 목록(/oprninf/alcninqr/oprnAlcnInqr.ajax): 터미널과 이어진 노선 */
    fun kobusRoutes(json: String): Pair<List<Terminal>, Set<String>> {
        val a = runCatching { JSONObject(json).optJSONArray("rotInfList") }.getOrNull() ?: JSONArray()
        val t = mutableListOf<Terminal>(); val pairs = mutableSetOf<String>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            t.add(Terminal(EXPRESS, o.optString("deprCd"), o.optString("deprNm"))); t.add(Terminal(EXPRESS, o.optString("arvlCd"), o.optString("arvlNm")))
            pairs.add(o.optString("deprCd") + ">" + o.optString("arvlCd"))
        }
        return t.distinctBy { it.code } to pairs
    }

    /** 코버스 배차(/oprninf/alcninqr/readAlcnSrch.ajax) */
    fun kobusBuses(json: String, depName: String, arrName: String): List<Bus> {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val mins = o.optJSONObject("alcnCmnMap")?.optString("TAKE_DRTM")?.toIntOrNull() ?: 0
        val a = o.optJSONArray("alcnAllList") ?: return emptyList()
        return List(a.length()) { a.getJSONObject(it) }.map {
            val t = it.optString("DEPR_TIME").padEnd(4, '0')
            Bus(EXPRESS, it.optString("DEPR_TRML_NO"), depName, it.optString("ARVL_TRML_NO"), arrName, it.optString("DEPR_DT"),
                "${t.take(2)}:${t.substring(2, 4)}", it.optString("BUS_CLS_NM"), it.optString("CACM_MN").replace(Regex("\\(주\\)|㈜"), "").trim(),
                it.optString("ADLT_FEE").toIntOrNull() ?: 0, it.optString("RMN_SATS_NUM").toIntOrNull() ?: 0, it.optString("TOT_SATS_NUM").toIntOrNull() ?: 0, mins)
        }
    }

    /** 티머니 시외 터미널 검색(/otck/readTrmlList.do) */
    fun txTerminals(json: String): List<Terminal> {
        val a = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return List(a.length()) { a.getJSONObject(it) }.filter { !it.optString("trml_Nm").startsWith("기본") }
            .map { Terminal(INTERCITY, it.optString("trml_Cd"), it.optString("trml_Nm")) }
    }

    /** 티머니 시외 배차 화면(/otck/readAlcnList.do) PC 표 */
    fun txBuses(html: String, depName: String, arrName: String, date: String): List<Bus> {
        val s = html.indexOf("accordian_table pc_ver").takeIf { it >= 0 } ?: return emptyList()
        val body = html.substring(s, html.indexOf("</table>", s).takeIf { it > 0 } ?: html.length)
        return body.split(Regex("<tr[\\s>]")).mapNotNull { r ->
            val time = Regex("td_wrap1\">\\s*(\\d{1,2}:\\d{2})").find(r)?.groupValues?.get(1) ?: return@mapNotNull null
            val call = Regex("readSasFeeInf\\((.*?)\\);").find(r)?.groupValues?.get(1)?.let { c -> Regex("'([^']*)'").findAll(c).map { it.groupValues[1] }.toList() }
            val cells = Regex("<td[^>]*>(.*?)</td>", RegexOption.DOT_MATCHES_ALL).findAll(r).map { strip(it.groupValues[1]) }.toList()
            val dur = Regex("(\\d{1,2}):(\\d{2})\\s*소요").find(r)?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() } ?: 0
            val company = Regex("<strong>([^<]+)</strong>").find(r)?.groupValues?.get(1)?.trim().orEmpty()
            val seats = Regex("(\\d+)석\\s*(?:<[^>]+>\\s*)*/총\\s*(?:<[^>]+>\\s*)*(\\d+)석").find(r)
            val rest = call?.getOrNull(16)?.toIntOrNull() ?: seats?.groupValues?.get(1)?.toInt() ?: 0
            val total = call?.getOrNull(17)?.toIntOrNull() ?: seats?.groupValues?.get(2)?.toInt() ?: 0
            Bus(INTERCITY, call?.getOrNull(4).orEmpty(), call?.getOrNull(6) ?: depName, call?.getOrNull(5).orEmpty(), call?.getOrNull(7) ?: arrName,
                call?.getOrNull(2) ?: date, time.padStart(5, '0'), cells.getOrNull(2).orEmpty().ifBlank { call?.getOrNull(12).orEmpty() }, company,
                cells.getOrNull(3)?.let { Regex("([\\d,]+)원").find(it)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull() } ?: 0,
                rest, total, dur)
        }
    }

    private fun strip(h: String) = h.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()

    fun minutes(hhmm: String): Int? = Regex("(\\d{1,2}):(\\d{2})").find(hhmm)?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }

    /** 시간대 말 → (이후, 이전) HH:mm */
    fun part(s: String): Pair<String, String>? = when {
        s.contains("새벽") -> "00:00" to "06:00"
        s.contains("아침") -> "06:00" to "10:00"
        s.contains("점심") -> "11:00" to "14:00"
        s.contains("오전") -> "06:00" to "12:00"
        s.contains("오후") -> "12:00" to "18:00"
        s.contains("저녁") -> "17:00" to "21:00"
        s.contains("밤") -> "20:00" to "23:59"
        else -> null
    }

    /** 날짜 말: 금요일·이번 주 토요일·다음 주 월요일 (나머지는 LifeDates 가 푼다) */
    fun weekday(s: String, today: LocalDate = LocalDate.now()): LocalDate? {
        val days = listOf("월" to DayOfWeek.MONDAY, "화" to DayOfWeek.TUESDAY, "수" to DayOfWeek.WEDNESDAY, "목" to DayOfWeek.THURSDAY,
            "금" to DayOfWeek.FRIDAY, "토" to DayOfWeek.SATURDAY, "일" to DayOfWeek.SUNDAY)
        val d = days.firstOrNull { s.contains(it.first + "요일") }?.second ?: return null
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        return when {
            Regex("다음\\s*주|담주|다음주").containsMatchIn(s) -> monday.plusWeeks(1).plusDays((d.value - 1).toLong())
            Regex("이번\\s*주").containsMatchIn(s) -> monday.plusDays((d.value - 1).toLong())
            else -> today.plusDays(((d.value - today.dayOfWeek.value + 7) % 7).toLong())
        }
    }

    /** 시간대·인원·등급으로 거르고 출발 순서로 */
    fun filter(buses: List<Bus>, after: String, before: String, people: Int, grade: String = ""): List<Bus> {
        val a = minutes(after); val b = minutes(before)
        return buses.filter { x ->
            val m = minutes(x.time) ?: return@filter false
            (a == null || m >= a) && (b == null || m <= b) && x.rest >= people.coerceAtLeast(1) && (grade.isBlank() || x.grade.contains(grade))
        }.sortedWith(compareBy({ it.date }, { minutes(it.time) }, { it.fare }))
    }

    fun dur(m: Int) = if (m <= 0) "" else if (m % 60 == 0) "${m / 60}시간" else if (m < 60) "${m}분" else "${m / 60}시간 ${m % 60}분"
    fun won(n: Int) = "%,d원".format(n)
}

/** 예매 화면 단계 알기(단위 테스트용) */
object BusStep {
    private val PAY = Regex("결제하기|결제수단|결제 수단|카드번호|간편결제|카카오페이|네이버페이|토스페이|약관에 동의|결제정보")
    private val SEAT = Regex("좌석\\s*선택|좌석선택|매수\\s*선택|매수선택|운전석|출입구")
    private val BLOCK = Regex("자동입력 방지|보안문자|캡차|captcha|로봇이 아닙니다|비정상적인 접근|매크로", RegexOption.IGNORE_CASE)
    private val PAY_URL = Regex("stplcfmpym|pymFrm|readPymInf|payment|pay\\.do|stlm", RegexOption.IGNORE_CASE)
    private val SEAT_URL = Regex("satschc|satsChc|readSatsList|seat", RegexOption.IGNORE_CASE)
    fun step(url: String, text: String) = when {
        BLOCK.containsMatchIn(text) -> "blocked"
        PAY_URL.containsMatchIn(url) -> "payment"
        SEAT_URL.containsMatchIn(url) || SEAT.containsMatchIn(text) -> "seat"
        PAY.containsMatchIn(text) -> "payment"
        else -> "other"
    }
    /** 김치가 절대 누르지 않는 버튼 글자 */
    val NEVER = Regex("결제|동의|약관|포인트|쿠폰|할인|구매|발권")
}
