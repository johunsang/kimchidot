package com.kekestudio.kimchi.tools.idol

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 일정 한 칸. kind: comeback(컴백 발표)·release(발매)·concert(공연)·ticket(티켓 오픈)·show(음방)·birthday·anniversary·news */
data class IdolEvent(
    val kind: String, val artist: String, val title: String, val date: LocalDate?, val time: LocalTime? = null,
    val link: String = "", val image: String = "", val src: String = "", val place: String = "",
) {
    val icon get() = IdolSchedule.ICON[kind] ?: "📰"
    val at: LocalDateTime? get() = date?.let { d -> time?.let { d.atTime(it) } }
    val key get() = "$kind:${IdolNames.norm(artist)}:${date ?: ""}" + if (kind == "release" || kind == "news") ":" + IdolNames.norm(title).take(24) else ""
    fun json(): JSONObject = JSONObject().put("kind", kind).put("icon", icon).put("artist", artist).put("title", title)
        .put("date", date?.toString() ?: "").put("time", time?.toString() ?: "").put("link", link).put("image", image).put("src", src).put("place", place)
    companion object {
        fun of(o: JSONObject) = IdolEvent(o.optString("kind"), o.optString("artist"), o.optString("title"),
            runCatching { LocalDate.parse(o.optString("date")) }.getOrNull(), runCatching { LocalTime.parse(o.optString("time")) }.getOrNull(),
            o.optString("link"), o.optString("image"), o.optString("src"), o.optString("place"))
    }
}

/** 알림 한 건. urgent = 티켓 오픈처럼 시각이 중요한 것(상한 안에서 자리를 먼저 받는다) */
data class IdolAlert(val key: String, val title: String, val text: String, val urgent: Boolean = false, val rank: Int = 5, val link: String = "")

/** 음악방송: 이름·방송사·요일 */
data class MusicShow(val name: String, val ch: String, val day: DayOfWeek, val keys: List<String>)

/** 일정 정리(안드로이드 없이 시험): 뉴스 글에서 날짜·종류 뽑기, 합치기·정렬, 기념일, 티켓 알림 시각, 하루 알림 상한 */
object IdolSchedule {
    val ICON = mapOf("comeback" to "📢", "release" to "💿", "concert" to "🎤", "ticket" to "🎟", "show" to "📺",
        "birthday" to "🎂", "anniversary" to "🎉", "news" to "📰")
    private val ORDER = listOf("ticket", "release", "comeback", "concert", "show", "birthday", "anniversary", "news")

    val SHOWS = listOf(
        MusicShow("엠카운트다운", "Mnet", DayOfWeek.THURSDAY, listOf("엠카운트다운", "엠카", "m countdown")),
        MusicShow("뮤직뱅크", "KBS2", DayOfWeek.FRIDAY, listOf("뮤직뱅크", "뮤뱅", "music bank")),
        MusicShow("쇼! 음악중심", "MBC", DayOfWeek.SATURDAY, listOf("음악중심", "음중")),
        MusicShow("인기가요", "SBS", DayOfWeek.SUNDAY, listOf("인기가요", "인가")),
        MusicShow("쇼챔피언", "MBC M", DayOfWeek.WEDNESDAY, listOf("쇼챔피언", "쇼챔")),
    )
    fun showIn(text: String): MusicShow? = SHOWS.firstOrNull { s -> s.keys.any { k -> text.contains(k, ignoreCase = true) && (k.length >= 3 || Regex("$k\\s*(?:출연|무대|라인업|1위)").containsMatchIn(text)) } }

    // ---- 날짜·시각 뽑기 ----
    private val DATE = Regex("(?:(20\\d{2})\\s*[년.]\\s*)?(1[0-2]|0?[1-9])\\s*월\\s*(3[01]|[12]\\d|0?[1-9])\\s*일|(20\\d{2})\\.\\s*(1[0-2]|0?[1-9])\\.\\s*(3[01]|[12]\\d|0?[1-9])")
    private val TIME = Regex("(오전|오후|낮|저녁|밤|새벽)?\\s*(1[0-2]|0?[0-9]|1[3-9]|2[0-3])\\s*시(?:\\s*(\\d{1,2})\\s*분|\\s*반)?|(\\d{1,2}):(\\d{2})|정오")

    /** 글에서 날짜(+바로 뒤 시각) 모두. 연도가 없으면 기준일 해로, 기준일보다 한 주 넘게 앞이면 다음 해로 */
    fun dates(text: String, base: LocalDate): List<Pair<LocalDate, LocalTime?>> = DATE.findAll(text).mapNotNull { m ->
        val g = m.groupValues
        val (y, mo, d) = if (g[2].isNotEmpty()) Triple(g[1].toIntOrNull(), g[2].toInt(), g[3].toInt()) else Triple(g[4].toInt(), g[5].toInt(), g[6].toInt())
        var date = runCatching { LocalDate.of(y ?: base.year, mo, d) }.getOrNull() ?: return@mapNotNull null
        if (y == null && date.isBefore(base.minusDays(7))) date = date.plusYears(1)
        val after = text.substring(m.range.last + 1).take(18)
        val time = timeIn(after.replace(Regex("^\\s*\\([월화수목금토일]\\)"), ""))
        date to time
    }.toList()

    /** '오후 8시', '18시 30분', '20:00', '정오' → 시각. 앞 몇 글자 안에 있을 때만 */
    fun timeIn(s: String): LocalTime? {
        val m = TIME.find(s) ?: return null
        if (m.range.first > 6) return null
        if (m.value == "정오") return LocalTime.NOON
        val g = m.groupValues
        if (g[4].isNotEmpty()) return runCatching { LocalTime.of(g[4].toInt(), g[5].toInt()) }.getOrNull()
        var h = g[2].toInt(); val min = g[3].toIntOrNull() ?: if (m.value.endsWith("반")) 30 else 0
        if (g[1] in setOf("오후", "저녁", "밤") && h < 12) h += 12
        if (g[1] == "낮" && h in 1..5) h += 12
        if (g[1].isEmpty() && h in 1..7) h += 12   // '6시 발매'는 보통 저녁 6시
        return runCatching { LocalTime.of(h, min) }.getOrNull()
    }

    /** 글 종류: 티켓 오픈 > 공연 > 음방 > 발매/컴백 > 뉴스 */
    fun kindOf(text: String): String = when {
        Regex("티켓\\s*오픈|티켓팅|예매\\s*(?:오픈|시작|를 시작|가 시작)|선예매|일반\\s*예매|팬클럽\\s*예매").containsMatchIn(text) -> "ticket"
        Regex("콘서트|팬미팅|팬콘|월드\\s*투어|투어(?!스)|단독\\s*공연|앙코르").containsMatchIn(text) -> "concert"
        showIn(text) != null && Regex("출연|무대|라인업|컴백\\s*무대|1위|출격").containsMatchIn(text) -> "show"
        Regex("컴백|발매|정규|미니\\s*\\d|싱글|앨범|신곡|선공개|음원\\s*공개").containsMatchIn(text) -> "release"
        else -> "news"
    }

    /** 다음 그 요일(오늘이 그 요일이면 오늘) */
    fun nextDay(from: LocalDate, day: DayOfWeek): LocalDate { var d = from; while (d.dayOfWeek != day) d = d.plusDays(1); return d }

    /**
     * 뉴스 한 건 → 일정. 발매·공연·티켓은 날짜가 글에 있어야 일정으로 잡고, 없으면 뉴스로 둔다.
     * 음방은 날짜가 없으면 그 방송의 다음 방송일. pub = 기사 날짜
     */
    fun fromNews(title: String, desc: String, link: String, pub: LocalDate, artist: String, src: String = "네이버 뉴스"): IdolEvent {
        val text = "$title $desc"
        val kind = kindOf(text)
        val ds = dates(text, pub)
        val clean = title.trim().take(60)
        return when (kind) {
            "show" -> {
                val s = showIn(text)!!
                val d = ds.firstOrNull { it.first.dayOfWeek == s.day }?.first ?: nextDay(pub, s.day)
                IdolEvent("show", artist, "${s.name}(${s.ch})", d, null, link, "", src)
            }
            "ticket", "concert" -> {
                // 티켓 글은 '티켓 오픈' 가까이 있는 날짜를, 공연 글은 첫 날짜를
                val pick = if (kind == "ticket") nearDate(text, Regex("티켓|예매"), pub) ?: ds.firstOrNull() else ds.firstOrNull()
                if (pick == null) IdolEvent("news", artist, clean, pub, null, link, "", src)
                else IdolEvent(kind, artist, clean, pick.first, pick.second, link, "", src, place = placeIn(text))
            }
            "release" -> {
                val pick = ds.firstOrNull { !it.first.isBefore(pub) }
                when {
                    pick == null -> IdolEvent("news", artist, clean, pub, null, link, "", src)
                    pick.first.isAfter(pub) && Regex("컴백|발매\\s*(?:예정|확정)|확정|예고").containsMatchIn(text) -> IdolEvent("comeback", artist, clean, pick.first, pick.second, link, "", src)
                    else -> IdolEvent("release", artist, clean, pick.first, pick.second, link, "", src)
                }
            }
            else -> IdolEvent("news", artist, clean, pub, null, link, "", src)
        }
    }

    private fun nearDate(text: String, near: Regex, base: LocalDate): Pair<LocalDate, LocalTime?>? {
        val at = near.find(text)?.range?.first ?: return null
        // 낱말 바로 뒤 날짜('티켓 오픈은 11월 20일') 먼저, 없으면 바로 앞('11월 20일 티켓 오픈')
        dates(text.substring(at, (at + 30).coerceAtMost(text.length)), base).firstOrNull()?.let { return it }
        return dates(text.substring((at - 30).coerceAtLeast(0), at), base).lastOrNull()
    }

    private fun placeIn(text: String) = Regex("(KSPO\\s*DOME|고척(?:스카이)?돔|잠실(?:실내|주경기장|올림픽주경기장)?|인스파이어\\s*아레나|올림픽공원\\s*\\S+|킨텍스|월드컵경기장|체조경기장|핸드볼경기장|블루스퀘어|[가-힣]+아트홀)").find(text)?.value.orEmpty()

    /** 생일·데뷔 기념일: from 부터 days 날 안 */
    fun anniversaries(i: Idol, from: LocalDate, days: Int = 7): List<IdolEvent> {
        val out = mutableListOf<IdolEvent>()
        fun around(md: LocalDate): LocalDate? {
            for (y in listOf(from.year, from.year + 1)) {
                val d = runCatching { md.withYear(y) }.getOrNull() ?: continue
                if (!d.isBefore(from) && !d.isAfter(from.plusDays(days.toLong()))) return d
            }
            return null
        }
        i.members.forEach { m -> runCatching { LocalDate.parse(m.birth) }.getOrNull()?.let { b -> around(b)?.let { d ->
            out += IdolEvent("birthday", i.ko, if (i.solo) "${i.ko} 생일" else "${m.ko} 생일", d, null, "", "", "공개 프로필") } } }
        runCatching { LocalDate.parse(i.debut) }.getOrNull()?.let { b -> around(b)?.let { d ->
            val n = d.year - b.year; if (n > 0) out += IdolEvent("anniversary", i.ko, "${i.ko} 데뷔 ${n}주년", d, null, "", "", "공개 프로필") } }
        return out
    }

    /** 합치기·정렬: 같은 key 는 하나로(시각·사진·장소가 있는 쪽), from 앞은 버림(뉴스는 3일 전까지), 날짜→시각→종류 순 */
    fun tidy(events: List<IdolEvent>, from: LocalDate, days: Int = 120): List<IdolEvent> {
        val end = from.plusDays(days.toLong())
        return events.filter { e -> e.date != null && !e.date.isAfter(end) && (if (e.kind == "news") !e.date.isBefore(from.minusDays(3)) else !e.date.isBefore(from)) }
            .groupBy { it.key }.values.map { g -> g.maxByOrNull { (if (it.time != null) 4 else 0) + (if (it.image.isNotEmpty()) 2 else 0) + (if (it.place.isNotEmpty()) 1 else 0) }!! }
            .sortedWith(compareBy<IdolEvent>({ if (it.kind == "news") 1 else 0 }, { if (it.kind == "news") -it.date!!.toEpochDay() else it.date!!.toEpochDay() },
                { it.time ?: LocalTime.MAX }, { ORDER.indexOf(it.kind) }))
    }

    /** 이번 주(오늘~일요일, 일요일이면 다음 주 일요일까지) */
    fun thisWeek(events: List<IdolEvent>, today: LocalDate): List<IdolEvent> {
        val end = nextDay(today.plusDays(if (today.dayOfWeek == DayOfWeek.SUNDAY) 1 else 0), DayOfWeek.SUNDAY)
        return events.filter { it.date != null && !it.date.isBefore(today) && !it.date.isAfter(end) }
    }

    /** 티켓 오픈 알림 시각: 하루 전 같은 시각, 10분 전. 시각을 모르면 하루 전 오전 10시만 */
    fun ticketTimes(e: IdolEvent): List<Pair<LocalDateTime, String>> {
        if (e.kind != "ticket" || e.date == null) return emptyList()
        val at = e.at ?: return listOf(e.date.minusDays(1).atTime(10, 0) to "d1")
        return listOf(at.minusDays(1) to "d1", at.minusMinutes(10) to "m10")
    }

    /** 오늘(또는 새로 알게 된) 알릴 것. sent 에 있는 key 는 다시 안 함. known = 전에 본 일정 key(새로 뜬 발표만 알리기) */
    fun alerts(events: List<IdolEvent>, today: LocalDate, sent: Set<String>, known: Set<String>): List<IdolAlert> = events.mapNotNull { e ->
        val d = e.date ?: return@mapNotNull null
        val day = "${d.monthValue}/${d.dayOfMonth}" + (e.time?.let { " %02d:%02d".format(it.hour, it.minute) } ?: "")
        val a = when {
            e.kind == "release" && d == today -> IdolAlert("day:" + e.key, "💿 " + ToolText.t(R.string.t_is_release, e.artist), e.title + (e.time?.let { " · %02d:%02d".format(it.hour, it.minute) } ?: ""), false, 1, e.link)
            e.kind == "comeback" && d == today -> IdolAlert("day:" + e.key, "💿 " + ToolText.t(R.string.t_is_comeback_today, e.artist), e.title, false, 1, e.link)
            e.kind == "show" && d == today -> IdolAlert("day:" + e.key, "📺 " + ToolText.t(R.string.t_is_today, e.title), ToolText.t(R.string.t_is_appear, e.artist), false, 3, e.link)
            e.kind == "birthday" && d == today -> IdolAlert("day:" + e.key, "🎂 " + ToolText.t(R.string.t_is_today, e.title), e.artist, false, 4)
            e.kind == "anniversary" && d == today -> IdolAlert("day:" + e.key, "🎉 " + ToolText.t(R.string.t_is_today, e.title), e.artist, false, 4)
            e.kind == "comeback" && d.isAfter(today) && e.key !in known -> IdolAlert("new:" + e.key, "📢 " + ToolText.t(R.string.t_is_comeback, e.artist, day), e.title, false, 2, e.link)
            e.kind == "concert" && d.isAfter(today) && e.key !in known -> IdolAlert("new:" + e.key, "🎤 " + ToolText.t(R.string.t_is_concert, e.artist, day), e.title + if (e.place.isNotEmpty()) " · ${e.place}" else "", false, 2, e.link)
            e.kind == "ticket" && d.isAfter(today) && e.key !in known -> IdolAlert("new:" + e.key, "🎟 " + ToolText.t(R.string.t_is_ticket, e.artist, day), e.title, false, 2, e.link)
            else -> null
        }
        a?.takeIf { it.key !in sent }
    }.distinctBy { it.key }

    /** 하루 알림 상한. 급한 것(티켓 오픈 직전)은 마지막 한 자리까지 쓰고, 나머지는 한 자리를 남겨 둔다 */
    const val CAP = 4
    fun allow(sentToday: Int, urgent: Boolean, cap: Int = CAP) = if (urgent) sentToday < cap else sentToday < cap - 1

    /** 보낼 것 고르기: 급한 것·순위 먼저, 상한까지. 못 보낸 건 다음 날로 넘기지 않는다(그날 일정이라) */
    fun pick(cands: List<IdolAlert>, sentToday: Int, cap: Int = CAP): List<IdolAlert> {
        var n = sentToday
        return cands.sortedWith(compareBy({ !it.urgent }, { it.rank })).filter { a -> allow(n, a.urgent, cap).also { if (it) n++ } }
    }

    /** 브리핑 한 줄: 오늘 일정 */
    fun briefLine(events: List<IdolEvent>, today: LocalDate): String {
        val t = events.filter { it.date == today && it.kind != "news" }
        if (t.isEmpty()) return ""
        return t.groupBy { it.artist }.entries.joinToString(" / ") { (a, l) -> "$a: " + l.joinToString(", ") { e ->
            e.icon + " " + when (e.kind) { "show" -> "${e.title} 출연"; "ticket" -> "티켓 오픈"; "release", "comeback" -> "발매 " + e.title.take(20); else -> e.title.take(24) } +
                (e.time?.let { " %02d:%02d".format(it.hour, it.minute) } ?: "")
        } }
    }
}
