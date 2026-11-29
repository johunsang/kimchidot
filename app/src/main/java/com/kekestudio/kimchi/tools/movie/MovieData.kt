package com.kekestudio.kimchi.tools.movie

import org.json.JSONArray
import org.json.JSONObject

/** 상영 한 회차 */
data class Show(val chain: String, val theater: String, val movie: String, val start: String, val end: String,
                val screen: String, val format: String, val rest: Int, val total: Int, val id: String, val rating: String)

/** 극장 지점 */
data class Branch(val chain: String, val id: String, val name: String, val lat: Double = 0.0, val lng: Double = 0.0)

/** 메가박스·롯데시네마 공개 시간표 자료 읽기, 극장 이름 맞추기, 시간 거르기 */
object MovieData {
    const val MEGABOX = "메가박스"; const val LOTTE = "롯데시네마"; const val CGV = "CGV"

    fun chainOf(name: String): String? = when {
        Regex("메가박스|megabox", RegexOption.IGNORE_CASE).containsMatchIn(name) -> MEGABOX
        Regex("롯데\\s*시네마|lotte", RegexOption.IGNORE_CASE).containsMatchIn(name) -> LOTTE
        Regex("CGV|씨지브이", RegexOption.IGNORE_CASE).containsMatchIn(name) -> CGV
        else -> null
    }

    /** "메가박스 코엑스점" → "코엑스" */
    fun branchWord(name: String) = name.replace(Regex("메가박스|롯데\\s*시네마|CGV|씨지브이|megabox|lotte\\s*cinema", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\(.*?\\)"), "").replace(Regex("점$|\\s+점\\s*$"), "").trim()

    /** 지점 목록에서 이름이 가장 잘 맞는 곳: 똑같음 > 포함 > 포함됨 */
    fun match(branches: List<Branch>, name: String): Branch? {
        val w = branchWord(name).replace(" ", ""); if (w.isEmpty()) return null
        fun n(b: Branch) = b.name.replace(" ", "")
        return branches.firstOrNull { n(it) == w } ?: branches.filter { n(it).contains(w) }.minByOrNull { it.name.length }
            ?: branches.filter { w.contains(n(it)) }.maxByOrNull { it.name.length }
    }

    /** 메가박스 극장 목록(https://www.megabox.co.kr/theater/list) */
    fun megaboxBranches(html: String): List<Branch> = Regex("brchNo=(\\d+)\"[^>]*title=\"([^\"]+?) 상세보기\"").findAll(html)
        .map { Branch(MEGABOX, it.groupValues[1], it.groupValues[2].trim()) }.distinctBy { it.id }.toList()

    /** 메가박스 시간표(/on/oh/ohc/Brch/schedulePage.do) */
    fun megaboxShows(json: String): List<Show> {
        val a = runCatching { JSONObject(json).optJSONObject("megaMap")?.optJSONArray("movieFormList") }.getOrNull() ?: JSONArray()
        return List(a.length()) { a.getJSONObject(it) }.filter { it.optString("bokdAbleAt", "Y") == "Y" }.map {
            Show(MEGABOX, it.optString("brchNm"), it.optString("movieNm").ifEmpty { it.optString("rpstMovieNm") }, it.optString("playStartTime"), it.optString("playEndTime"),
                it.optString("theabExpoNm"), unescape(it.optString("playKindNm")), it.optInt("restSeatCnt"), it.optInt("totSeatCnt", it.optInt("theabSeatCnt")),
                it.optString("playSchdlNo"), it.optString("admisClassCdNm"))
        }
    }

    /** 롯데시네마 극장 목록(GetCinemaItems) */
    fun lotteCinemas(json: String): List<Branch> {
        val a = runCatching { JSONObject(json).optJSONObject("Cinemas")?.optJSONArray("Items") }.getOrNull() ?: JSONArray()
        return List(a.length()) { a.getJSONObject(it) }.filter { it.optInt("CinemaID") > 0 }.map {
            Branch(LOTTE, "${it.optInt("DivisionCode")}|${it.optString("DetailDivisionCode")}|${it.optInt("CinemaID")}", it.optString("CinemaNameKR"),
                it.optString("Latitude").toDoubleOrNull() ?: 0.0, it.optString("Longitude").toDoubleOrNull() ?: 0.0)
        }.distinctBy { it.id }
    }

    /** 롯데시네마 시간표(GetPlaySequence). BookingSeatCount = 남은 좌석 */
    fun lotteShows(json: String): List<Show> {
        val a = runCatching { JSONObject(json).optJSONObject("PlaySeqs")?.optJSONArray("Items") }.getOrNull() ?: JSONArray()
        return List(a.length()) { a.getJSONObject(it) }.filter { it.optString("IsBookingYN", "Y") != "N" }.map {
            Show(LOTTE, it.optString("CinemaNameKR"), it.optString("MovieNameKR"), it.optString("StartTime"), it.optString("EndTime"),
                it.optString("ScreenNameKR"), listOf(it.optString("FilmNameKR"), it.optString("ScreenDivisionNameKR").takeIf { s -> s != "일반" }.orEmpty()).filter { s -> s.isNotBlank() }.joinToString(" "),
                it.optInt("BookingSeatCount"), it.optInt("TotalSeatCount"), "${it.optInt("ScreenID")}-${it.optInt("PlaySequence")}", it.optString("ViewGradeNameKR"))
        }
    }

    private fun unescape(s: String) = s.replace("&#40;", "(").replace("&#41;", ")").replace("&amp;", "&")

    fun minutes(hhmm: String): Int? = Regex("(\\d{1,2}):(\\d{2})").find(hhmm)?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }

    /** 시간대·영화 이름·인원으로 거르기 */
    fun filter(shows: List<Show>, movie: String, after: String, before: String, people: Int): List<Show> {
        val a = minutes(after); val b = minutes(before)
        val words = movie.replace(Regex("\\s+"), "").lowercase()
        return shows.filter { s ->
            val m = minutes(s.start) ?: return@filter false
            (a == null || m >= a) && (b == null || m <= b) && s.rest >= people.coerceAtLeast(1) &&
                (words.isEmpty() || s.movie.replace(Regex("\\s+"), "").lowercase().contains(words))
        }.sortedWith(compareBy({ minutes(it.start) }, { it.theater }))
    }

    /** 두 점 거리(km) */
    fun km(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0; val dLat = Math.toRadians(lat2 - lat1); val dLng = Math.toRadians(lng2 - lng1)
        val h = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(h))
    }
}

/**
 * 좌석 고르기: 화면 위 좌석 버튼 좌표(x, y)로 줄을 나누고, 일행이 붙어 앉는 N자리 중 가운데에 가까운 곳.
 * 줄은 앞에서 60% 쯤(보기 좋은 줄)을 가장 먼저 본다
 */
object SeatPick {
    data class Seat(val i: Int, val x: Double, val y: Double, val label: String = "")

    fun rows(seats: List<Seat>): List<List<Seat>> {
        val out = mutableListOf<MutableList<Seat>>()
        seats.sortedBy { it.y }.forEach { s -> val last = out.lastOrNull(); if (last != null && Math.abs(last[0].y - s.y) < 6) last.add(s) else out.add(mutableListOf(s)) }
        return out.map { r -> r.sortedBy { it.x } }
    }

    /** allYs: 빈자리·찬자리 모두의 줄 높이(없으면 빈자리 줄로), allX: 모든 좌석 x(가운데 계산) */
    fun pick(free: List<Seat>, n: Int, allXs: List<Double> = free.map { it.x }, allYs: List<Double> = free.map { it.y }): List<Seat> {
        if (n <= 0 || free.size < n) return emptyList()
        val center = (allXs.minOrNull()!! + allXs.maxOrNull()!!) / 2
        val ys = allYs.sorted().fold(mutableListOf<Double>()) { l, y -> if (l.isEmpty() || y - l.last() >= 6) l.add(y); l }
        val ideal = ys.getOrElse((ys.size * 0.6).toInt().coerceAtMost(ys.size - 1)) { ys.last() }
        val rowGap = if (ys.size > 1) (ys.last() - ys.first()) / (ys.size - 1) else 1.0
        // 좌석 간격은 찬자리까지 모든 좌석 x 로 잰다(빈자리만 재면 한 칸 건너 빈 줄도 붙은 걸로 보임)
        val spacing = allXs.map { Math.round(it) }.distinct().sorted().zipWithNext { a, b -> (b - a).toDouble() }.filter { it >= 4 }.sorted().let { if (it.isEmpty()) 30.0 else it[it.size / 2] }
        var best: List<Seat> = emptyList(); var bestScore = Double.MAX_VALUE
        rows(free).forEach { row ->
            for (k in 0..row.size - n) {
                val run = row.subList(k, k + n)
                if (run.zipWithNext().any { (a, b) -> b.x - a.x > spacing * 1.6 }) continue
                val cx = (run.first().x + run.last().x) / 2
                val score = Math.abs(cx - center) / spacing + Math.abs(run[0].y - ideal) / rowGap * 1.5
                if (score < bestScore) { bestScore = score; best = run }
            }
        }
        return best
    }
}
