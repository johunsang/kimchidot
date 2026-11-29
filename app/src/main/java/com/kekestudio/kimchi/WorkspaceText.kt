package com.kekestudio.kimchi

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 구글 서비스(지메일·캘린더·할 일)에서 읽어 온 줄을 화면에 보기 좋게 다듬는다(2026-11-20 사용자 "디자인이 하나도 안 돼 있어").
 * "Thu, 19 Nov 2026 17:43:13 -0800 · "보낸이" <주소> · 제목" → 제목 / 보낸이 · 11월 20일 10:43
 * "2026-11-20T14:00:00+09:00 학부모 총회" → 학부모 총회 / 11월 20일 14:00
 */
internal object WorkspaceText {
    data class Line(val title: String, val sub: String)

    private val ISO = Regex("""(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::\d{2}(?:\.\d+)?)?(Z|[+-]\d{2}:?\d{2})?""")
    private val DAY = Regex("""(?<!\d)(\d{4})-(\d{2})-(\d{2})(?![\dT])""")
    private val MAIL = Regex("""^(?:[A-Z][a-z]{2}, )?\d{1,2} [A-Z][a-z]{2} \d{4} \d{2}:\d{2}(?::\d{2})? [+-]\d{4}(?: \([A-Z]+\))?""")
    private val FROM = Regex("""^"?([^"<]*?)"?\s*<([^>]+)>$""")

    private fun stamp(d: Date, zone: TimeZone, time: Boolean = true) =
        SimpleDateFormat(if (time) "M월 d일 HH:mm" else "M월 d일", Locale.KOREA).apply { timeZone = zone }.format(d)

    /** 글 속의 날짜·시각 표기를 "11월 20일 14:00"으로(시간대가 붙어 있으면 이 폰의 시간대로 옮긴다) */
    fun dates(s: String, zone: TimeZone = TimeZone.getDefault()): String {
        val a = ISO.replace(s) { m ->
            val (y, mo, d, h, mi) = m.destructured; val off = m.groupValues[6]
            if (off.isEmpty()) "${mo.toInt()}월 ${d.toInt()}일 $h:$mi"
            else runCatching {
                val o = if (off == "Z") "+0000" else off.replace(":", "")
                stamp(SimpleDateFormat("yyyy-MM-dd'T'HH:mmZ", Locale.US).parse("$y-$mo-${d}T$h:$mi$o")!!, zone)
            }.getOrDefault(m.value)
        }
        return DAY.replace(a) { m -> "${m.groupValues[2].toInt()}월 ${m.groupValues[3].toInt()}일" }
    }

    private fun mailDate(s: String, zone: TimeZone): String? = runCatching {
        val clean = s.replace(Regex(""" \([A-Z]+\)$"""), "")
        val fmt = if (clean.first().isDigit()) "d MMM yyyy HH:mm:ss Z" else "EEE, d MMM yyyy HH:mm:ss Z"
        stamp(SimpleDateFormat(fmt, Locale.US).parse(clean)!!, zone)
    }.getOrNull()

    fun sender(s: String): String = FROM.matchEntire(s.trim())?.let { m -> m.groupValues[1].trim().ifEmpty { m.groupValues[2] } } ?: s.trim().trim('"')

    /** 한 덩어리 → 굵게 보일 제목과 아래 작은 글 */
    fun line(part: String, zone: TimeZone = TimeZone.getDefault()): Line {
        val t = part.trim()
        // 메일: 날짜 · 보낸이 · 제목
        MAIL.find(t)?.let { m ->
            val rest = t.substring(m.range.last + 1).trim().removePrefix("·").trim()
            val cut = rest.indexOf(" · ")
            val from = if (cut >= 0) rest.substring(0, cut) else rest
            val subject = if (cut >= 0) rest.substring(cut + 3).replace(Regex("\\s*\\n\\s*"), " ").trim() else ""
            val whenText = mailDate(m.value, zone) ?: m.value
            return Line(subject.ifEmpty { sender(from) }, if (subject.isEmpty()) whenText else "${sender(from)} · $whenText")
        }
        // 일정: 맨 앞이 날짜·시각이면 그것을 아래로
        ISO.find(t)?.takeIf { it.range.first == 0 }?.let { m ->
            val title = t.substring(m.range.last + 1).trim().trimStart('·', '-', '~').trim()
            if (title.isNotEmpty()) return Line(dates(title, zone), dates(m.value, zone))
        }
        val lines = dates(t, zone).lines().map { it.trim() }.filter { it.isNotEmpty() }
        return Line(lines.firstOrNull().orEmpty(), lines.drop(1).joinToString("\n"))
    }
}
