package com.kekestudio.kimchi.tools.transit

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.tan

/**
 * 대중교통 경로 정리(순수 로직, 단위 테스트 대상).
 * 네이버 지도 길찾기(앱 안 브라우저로 보이게 연 화면)의 '상세보기' 글자를 단계로 나눈다:
 *   걷기 → 승차(호선·방면·빠른환승·다음 차 시각·버스 도착) → 몇 정거장 → 하차(내리는 문) → … → 도착
 * 각 단계에 출발·도착 시각을 채우고, 지금 도착 정보(몇 분 뒤)를 붙인다.
 */
object RoutePlan {
    data class Place(val name: String, val lat: Double, val lng: Double)

    class Step(
        var kind: String,            // walk | subway | bus | train
        var line: String = "",       // 2호선 · 간선 740
        var from: String = "",
        var to: String = "",
        var min: Int = 0,
        var dir: String = "",        // 교대역 방면
        var head: String = "",       // 내선순환행
        var stops: Int = 0,
        var via: MutableList<String> = mutableListOf(),
        var fast: String = "",       // 빠른환승: 6-1
        var door: String = "",       // 내리는 문: 오른쪽
        var dist: String = "",       // 155m
        var next: String = "",       // 다음 차 시각 09:07 (지하철)
        var buses: MutableList<String> = mutableListOf(),  // 740 13분 7정류장 전
        var express: Boolean = false,
        var depart: String = "",
        var arrive: String = "",
        var eta: String = "",        // 지금 도착 정보: 3분 뒤 · 곧 도착
    ) {
        fun toJson(): JSONObject = JSONObject().put("kind", kind).put("line", line).put("from", from).put("to", to).put("min", min)
            .put("dir", dir).put("head", head).put("stops", stops).put("via", JSONArray(via)).put("fast", fast).put("door", door)
            .put("dist", dist).put("next", next).put("buses", JSONArray(buses)).put("express", express)
            .put("depart", depart).put("arrive", arrive).put("eta", eta)
    }

    class Route(var min: Int = 0, var arrive: String = "", var fare: String = "", var transfers: Int = 0, var walk: Int = 0,
                var start: String = "", var end: String = "", var startTime: String = "", var label: String = "",
                val steps: MutableList<Step> = mutableListOf()) {
        /** 2호선 → 4호선 · 간선 740 → 421 */
        fun summary(): String = steps.filter { it.kind != "walk" }.joinToString(" → ") { it.line }.ifBlank { "도보" }
        fun toJson(): JSONObject = JSONObject().put("min", min).put("arrive", arrive).put("fare", fare).put("transfers", transfers)
            .put("walk", walk).put("start", start).put("end", end).put("start_time", startTime).put("label", label)
            .put("summary", summary()).put("steps", JSONArray().apply { steps.forEach { put(it.toJson()) } })
    }

    private val MIN = Regex("^(\\d+)분$")
    private val HHMM = Regex("^(\\d{1,2}):(\\d{2})$")
    private val NEXT = Regex("^(\\d{1,2}:\\d{2})(\\S*?행)(급)?$")
    private val BUS_ETA = Regex("^(곧 도착|\\d+분)\\s*(?:(\\d+)정류장)?(.*)$")
    private val ROUTE_NO = Regex("^[0-9A-Za-z가-힣-]{1,12}$")
    private val WALK_DIST = Regex("^도보\\s*([\\d.,]+\\s*k?m)$")
    private val MOVE = Regex("^(\\d+)개\\s*(역|정류장)\\s*이동$")
    private val NOISE = Regex("^(파노라마 보기|실시간시간표|실시간|시간표|버스 도착정보 더보기|도착정보|상세정보|정보수정 제안|새로고침|상세정보닫기|패널 접기|중앙|[\\d, ]{4,})$")

    /** "1시간 5분" · "36분" → 분 */
    fun minutes(s: String): Int {
        val h = Regex("(\\d+)\\s*시간").find(s)?.groupValues?.get(1)?.toInt() ?: 0
        val m = Regex("(\\d+)\\s*분").find(s)?.groupValues?.get(1)?.toInt() ?: 0
        return h * 60 + m
    }

    /** "오전 9:43" · "오후 1:05" · "13:05" → "09:43" */
    fun clock(s: String): String {
        val m = Regex("(오전|오후)?\\s*(\\d{1,2}):(\\d{2})").find(s) ?: return ""
        var h = m.groupValues[2].toInt()
        if (m.groupValues[1] == "오후" && h < 12) h += 12
        if (m.groupValues[1] == "오전" && h == 12) h = 0
        return "%02d:%s".format(h, m.groupValues[3])
    }

    fun toMin(hhmm: String): Int? = HHMM.find(hhmm.trim())?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
    fun fmt(m: Int): String = "%02d:%02d".format((m / 60) % 24, m % 60)

    private fun kindOf(label: String) = when {
        label.contains("지하철") || label.contains("호선") || label.contains("철도") -> "subway"
        label.contains("버스") -> "bus"
        else -> "train"
    }

    /** 네이버 '상세보기' 화면 글자 → 경로 하나. 못 읽으면 단계가 빈 경로 */
    fun parseDetail(text: String): Route {
        val L = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val r = Route()
        L.take(3).firstOrNull { Regex("^(\\d+시간\\s*)?(\\d+분)?$").matches(it) && it.isNotEmpty() }?.let { r.min = minutes(it) }
        L.getOrNull(0)?.takeIf { minutes(it) == 0 && it.length <= 6 }?.let { r.label = it }
        L.take(4).firstOrNull { it.endsWith("도착") }?.let { r.arrive = clock(it) }
        L.take(5).firstOrNull { it.startsWith("환승") || it.contains("원") && it.contains("도보") }?.let { h ->
            r.transfers = Regex("환승\\s*(\\d+)회").find(h)?.groupValues?.get(1)?.toInt() ?: 0
            r.walk = Regex("도보\\s*(\\d+)분").find(h)?.groupValues?.get(1)?.toInt() ?: 0
            r.fare = Regex("([\\d,]+원)").find(h)?.groupValues?.get(1) ?: ""
        }
        val iStart = L.indexOf("출발").takeIf { it > 0 } ?: return r
        r.startTime = L[iStart - 1].takeIf { HHMM.matches(it) } ?: ""
        r.start = L.getOrNull(iStart + 1) ?: ""
        var pendingWalk: Int? = if (iStart >= 3 && L[iStart - 3] == "도보" && MIN.matches(L[iStart - 2])) MIN.find(L[iStart - 2])!!.groupValues[1].toInt() else null
        var walkTo = ""; var walkFrom = ""
        var pendingRide: Pair<String, Int>? = null
        var ride: Step? = null; var last: Step? = null
        var collecting = false
        var i = iStart + 2
        while (i < L.size) {
            val s = L[i]; val n1 = L.getOrNull(i + 1) ?: ""; val n2 = L.getOrNull(i + 2) ?: ""
            when {
                s == "도착" && n1.isNotEmpty() -> {
                    collecting = false
                    if (HHMM.matches(n1)) { if (r.arrive.isEmpty()) r.arrive = n1; r.end = n2 } else r.end = n1
                    break
                }
                s == "도보" && MIN.matches(n1) -> { pendingWalk = MIN.find(n1)!!.groupValues[1].toInt(); collecting = false; i += 2; continue }
                MIN.matches(n1) && n2.endsWith(" 승차") -> { pendingRide = s to MIN.find(n1)!!.groupValues[1].toInt(); collecting = false; i += 2; continue }
                s.endsWith(" 승차") -> {
                    collecting = false
                    val (label, m) = pendingRide ?: ("" to 0); pendingRide = null
                    val kind = kindOf(label)
                    var st = s.removeSuffix(" 승차").trim()
                    val line = if (kind == "subway") label.removeSuffix("지하철").trim() else label.removeSuffix("버스").trim()
                    if (kind == "subway") for (p in listOf(line + "선", line)) if (p.isNotEmpty() && st.startsWith(p)) { st = st.removePrefix(p); break }
                    val express = st.startsWith("(급)"); st = st.removePrefix("(급)")
                    ride = Step(kind, line = line, from = st, min = m, express = express)
                }
                s.endsWith(" 하차") || Regex("^.+ 하차\\S*$").matches(s) -> {
                    collecting = false
                    ride?.let { it.to = s.substringBefore(" 하차").trim(); r.steps.add(it); last = it }
                    ride = null
                }
                s.startsWith("내리는 문:") -> last?.door = s.substringAfter(":").trim()
                s.startsWith("빠른환승:") || s.startsWith("빠른하차:") -> ride?.fast = s
                s.endsWith(" 방면") -> ride?.dir = s
                NEXT.matches(s) && ride != null -> NEXT.find(s)!!.let { m ->
                    if (ride!!.next.isEmpty()) { ride!!.next = m.groupValues[1]; ride!!.head = m.groupValues[2] }
                    if (m.groupValues[3].isNotEmpty()) ride!!.express = true
                }
                MOVE.matches(s) -> { ride?.stops = MOVE.find(s)!!.groupValues[1].toInt(); collecting = true }
                ride?.kind == "bus" && ROUTE_NO.matches(s) && BUS_ETA.matches(n1) && !MIN.matches(s) -> {
                    val m = BUS_ETA.find(n1)!!
                    val eta = m.groupValues[1] + (if (m.groupValues[2].isNotEmpty()) " (${m.groupValues[2]}정류장 전)" else "")
                    val no = s
                    if (ride!!.buses.none { it.startsWith("$no ") }) ride!!.buses.add("$no $eta")
                    if (!ride!!.line.contains(no)) ride!!.line = (ride!!.line + " " + no).trim().let { if (it.count { c -> c == ' ' } > 3) ride!!.line else it }
                    i += 2; continue
                }
                WALK_DIST.matches(s) -> {
                    collecting = false
                    val w = Step("walk", min = pendingWalk ?: 0, dist = WALK_DIST.find(s)!!.groupValues[1].replace(" ", ""),
                        from = walkFrom.ifEmpty { last?.to ?: r.start }, to = walkTo)
                    r.steps.add(w); last = w
                    pendingWalk = null; walkTo = ""; walkFrom = ""
                }
                s.endsWith("까지") && s.length < 40 -> walkTo = s.removeSuffix("까지")
                s.endsWith("에서") && s.length < 40 -> walkFrom = s.removeSuffix("에서")
                NOISE.matches(s) -> {}
                collecting && ride != null && s.length < 30 -> ride!!.via.add(s)
            }
            i++
        }
        // 걷기 목적지 채우기: 다음 승차 정류장, 마지막이면 도착지
        for ((k, st) in r.steps.withIndex()) if (st.kind == "walk" && st.to.isEmpty())
            st.to = r.steps.drop(k + 1).firstOrNull { it.kind != "walk" }?.from ?: r.end
        if (r.transfers == 0) r.transfers = (r.steps.count { it.kind != "walk" } - 1).coerceAtLeast(0)
        if (r.walk == 0) r.walk = r.steps.filter { it.kind == "walk" }.sumOf { it.min }
        return r
    }

    /** 단계마다 출발·도착 시각과 지금 도착 정보. now=지금 시각(분, 0~1439) */
    fun fillTimes(r: Route, nowMin: Int) {
        var t = toMin(r.startTime) ?: nowMin
        for (s in r.steps) {
            var dep = t
            toMin(s.next)?.let { nx -> if (nx >= t - 2 && nx - t < 120) dep = maxOf(t, nx) }
            s.depart = fmt(dep); s.arrive = fmt(dep + s.min); t = dep + s.min
            s.eta = when (s.kind) {
                "subway", "train" -> toMin(s.next)?.let { nx -> val d = nx - nowMin; if (d in 0..120) (if (d == 0) "곧 출발" else "${d}분 뒤 출발") else "" } ?: ""
                "bus" -> s.buses.firstOrNull()?.let { b -> busEta(b.substringAfter(" ")) } ?: ""
                else -> ""
            }
        }
        if (r.arrive.isEmpty() && r.steps.isNotEmpty()) r.arrive = r.steps.last().arrive
    }

    /** "13분 (7정류장 전)" → "13분 뒤 도착 (7정류장 전)", "곧 도착 …" 그대로 */
    fun busEta(e: String): String {
        val head = e.substringBefore(" (").trim(); val tail = e.substringAfter(" (", "").let { if (it.isEmpty()) "" else " ($it" }
        return (if (head.startsWith("곧")) head else "$head 뒤 도착") + tail
    }

    /** 경로 후보: 시간 짧은 순, 같으면 환승 적은 순으로 n개 */
    fun pickFastest(min: List<Int>, transfers: List<Int>, n: Int = 3): List<Int> =
        min.indices.sortedWith(compareBy({ min[it] }, { transfers.getOrElse(it) { 0 } })).take(n)

    /** 단계 한 줄(카드·답에 쓰는 말) */
    fun stepLine(s: Step): String = when (s.kind) {
        "walk" -> "🚶 ${s.to.ifEmpty { "다음 곳" }}까지 걸어서 ${s.min}분" + (if (s.dist.isNotEmpty()) " (${s.dist})" else "")
        "bus" -> "🚌 ${s.line} · ${s.from} 승차 → ${s.stops}정거장 → ${s.to} 하차"
        else -> "🚇 ${s.line}${if (s.express) "(급행)" else ""} · ${s.from} 승차" + (if (s.dir.isNotEmpty()) " (${s.dir})" else "") +
            " → ${s.stops}개 역 → ${s.to} 하차"
    }

    /** 단계 아래 작은 글자: 방면·빠른환승·내리는 문·시각 */
    fun stepSub(s: Step): String = listOfNotNull(
        "${s.depart}→${s.arrive}".takeIf { s.depart.isNotEmpty() },
        "${s.min}분".takeIf { s.kind != "walk" && s.min > 0 },
        s.head.takeIf { it.isNotEmpty() },
        s.fast.takeIf { it.isNotEmpty() }?.replace(":", ""),
        s.door.takeIf { it.isNotEmpty() }?.let { "내리는 문 $it" },
    ).joinToString(" · ")

    /** AI 에게 돌려줄 짧은 글 */
    fun brief(r: Route): String = buildString {
        append("${r.label.ifEmpty { "경로" }} ${r.min}분 · ${r.arrive} 도착 · 환승 ${r.transfers}회 · 도보 ${r.walk}분 · ${r.fare} · ${r.summary()}\n")
        r.steps.forEach { s -> append("  ").append(stepLine(s)).append(" [").append(stepSub(s)).append("]")
            if (s.eta.isNotEmpty()) append(" 지금: ").append(s.eta); append('\n') }
    }

    // ---- 주소 ----
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** 위도·경도 → 네이버 지도 좌표(웹 메르카토르) */
    fun mercator(lat: Double, lng: Double): Pair<Double, Double> {
        val x = lng * 20037508.34 / 180
        val y = ln(tan((90 + lat) * PI / 360)) / (PI / 180) * 20037508.34 / 180
        return x to y
    }

    /** 네이버 지도 대중교통 길찾기(웹, 앱 안 브라우저로 연다) */
    fun naverUrl(a: Place, b: Place): String {
        val (ax, ay) = mercator(a.lat, a.lng); val (bx, by) = mercator(b.lat, b.lng)
        return "https://map.naver.com/p/directions/%.2f,%.2f,%s,,/%.2f,%.2f,%s,,/-/transit".format(ax, ay, enc(a.name), bx, by, enc(b.name))
    }

    /** 카카오맵 길찾기(공개 링크 형식) */
    fun kakaoUrl(a: Place, b: Place): String =
        "https://map.kakao.com/link/from/${enc(a.name)},${a.lat},${a.lng}/to/${enc(b.name)},${b.lat},${b.lng}"

    /** 역·정류장 이름 → 위치 검색어: '강남역9번출구' → '강남역', '지하철2호선강남역(중)' → '강남역' */
    fun geoQuery(name: String): String = name.replace(Regex("\\d+번\\s*출구.*$"), "").replace(Regex("^지하철\\d호선"), "")
        .replace(Regex("\\(.*?\\)"), "").replace(Regex("\\d+번승강장"), "").trim().let { if (it.contains(".")) it.substringBefore(".") else it }

    /** 지하철·버스 선 색(카드·지도 선) */
    fun color(s: Step): String {
        if (s.kind == "walk") return "#9AA0A6"
        val l = s.line
        LINE_COLORS.entries.firstOrNull { l.startsWith(it.key) }?.let { return it.value }
        return when {
            s.kind == "bus" && l.startsWith("간선") -> "#3D5BAB"
            s.kind == "bus" && l.startsWith("지선") -> "#5BB025"
            s.kind == "bus" && (l.startsWith("광역") || l.startsWith("직행")) -> "#E60012"
            s.kind == "bus" && l.startsWith("마을") -> "#53B332"
            s.kind == "bus" -> "#3D5BAB"
            else -> "#FF6B4A"
        }
    }

    val LINE_COLORS = linkedMapOf("1호선" to "#0052A4", "2호선" to "#00A84D", "3호선" to "#EF7C1C", "4호선" to "#00A5DE", "5호선" to "#996CAC",
        "6호선" to "#CD7C2F", "7호선" to "#747F00", "8호선" to "#E6186C", "9호선" to "#BDB092", "신분당" to "#D4003B", "수인분당" to "#F5A200",
        "경의중앙" to "#77C4A3", "공항철도" to "#0090D2", "경춘" to "#0C8E72", "우이신설" to "#B0CE18", "신림" to "#6789CA", "서해" to "#8FC31F",
        "GTX" to "#9A6292", "김포골드" to "#A17800", "인천1" to "#7CA8D5", "인천2" to "#ED8B00")
}
