package com.kekestudio.kimchi.tools.idol

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** 카드 `idol` JSON 만들기(순수). 사진·일정 줄(아이콘·날짜·이름)·앨범·버튼. 출처는 실제 제공처 이름만 */
object IdolCards {
    fun day(d: LocalDate?, today: LocalDate): String {
        d ?: return ""
        val w = d.dayOfWeek.getDisplayName(TextStyle.SHORT, ToolText.locale())
        return when (d) { today -> ToolText.tn(R.string.t_ic_today) ?: "오늘"; today.plusDays(1) -> ToolText.tn(R.string.t_ic_tomorrow) ?: "내일"; else -> "${d.monthValue}/${d.dayOfMonth}($w)" }
    }

    fun row(e: IdolEvent, today: LocalDate): JSONObject = JSONObject().put("icon", e.icon).put("kind", e.kind)
        .put("date", day(e.date, today)).put("time", e.time?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "")
        .put("title", e.title).put("place", e.place).put("link", e.link).put("artist", e.artist)
        .put("dday", e.date?.let { val n = it.toEpochDay() - today.toEpochDay(); if (n in 1..99 && e.kind != "news") "D-$n" else "" } ?: "")

    fun albumJson(a: Album) = JSONObject().put("title", a.title).put("date", a.date?.toString() ?: "").put("image", a.image).put("link", a.link).put("kind", a.kind)

    fun sources(ev: List<IdolEvent>, al: List<Album>) = (ev.map { it.src } + al.map { it.src }).filter { it.isNotBlank() }.distinct().joinToString(" · ")

    /** 가수 한 명 카드 */
    fun card(hit: IdolHit, title: String, ev: List<IdolEvent>, al: List<Album>, today: LocalDate, mine: Boolean, maxRows: Int = 8): JSONObject {
        val img = al.firstOrNull { it.image.isNotBlank() }?.image ?: ev.firstOrNull { it.image.isNotBlank() }?.image.orEmpty()
        val sub = listOfNotNull(hit.idol?.en?.takeIf { it != hit.label }, hit.idol?.debut?.takeIf { it.isNotBlank() }?.let { ToolText.t(R.string.t_ic_debut, it.take(4)) },
            al.firstOrNull()?.let { ToolText.t(R.string.t_ic_latest, it.title.take(22)) }).joinToString(" · ")
        val btn = JSONArray()
        btn.put(JSONObject().put("label", ToolText.t(R.string.t_ic_mv)).put("send", ToolText.t(R.string.t_ic_mv_send, hit.label)))
        ev.firstOrNull { it.kind == "ticket" && it.link.isNotBlank() }?.let { btn.put(JSONObject().put("label", ToolText.t(R.string.t_ic_ticket)).put("url", it.link)) }
        if (!mine) btn.put(JSONObject().put("label", ToolText.t(R.string.t_ic_fav)).put("send", ToolText.t(R.string.t_ic_fav_send, hit.label)))
        return JSONObject().put("type", "idol").put("title", title).put("name", hit.label).put("sub", sub).put("image", img)
            .put("source", sources(ev, al)).put("mine", mine)
            .put("items", JSONArray(ev.take(maxRows).map { row(it, today) }))
            .put("albums", JSONArray(al.take(4).map { albumJson(it) }))
            .put("buttons", btn)
    }

    /** 알림이 대화창에 남길 카드 */
    fun alertCard(hit: IdolHit, a: IdolAlert, ev: List<IdolEvent>, today: LocalDate = IdolWatch.today()): JSONObject =
        card(hit, a.title, ev, emptyList(), today, mine = true, maxRows = 5)

    /** 이번 주 음방 라인업 카드: 방송마다 한 줄, 내 가수는 💛 */
    fun lineupCard(rows: List<Pair<MusicShow, List<String>>>, mine: List<String>, today: LocalDate): JSONObject =
        JSONObject().put("type", "idol").put("title", "📺 " + ToolText.t(R.string.t_ic_lineup)).put("source", ToolText.t(R.string.t_ic_lineup_src)).put("mine", true)
            .put("items", JSONArray(rows.map { (s, names) ->
                val d = IdolSchedule.nextDay(today, s.day)
                val sorted = names.sortedByDescending { n -> mine.any { it.contains(n) } }
                JSONObject().put("icon", "📺").put("kind", "show").put("date", day(d, today)).put("title", "${s.name}(${s.ch})")
                    .put("place", sorted.take(8).joinToString(", ") { n -> if (mine.any { it.contains(n) }) "💛$n" else n }).put("link", "")
            }))
            .put("albums", JSONArray()).put("buttons", JSONArray())
}
