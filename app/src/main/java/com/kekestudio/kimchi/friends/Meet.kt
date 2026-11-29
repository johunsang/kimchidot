package com.kekestudio.kimchi.friends

import com.kekestudio.kimchi.Lang
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * 약속 확정까지(김치끼리):
 * 1) 내 김치가 친구 김치에게 기간 안의 '바쁜 시간'만 묻는다(meet_ask) — 친구의 공개 범위가 none 이면 거절
 * 2) 친구 김치가 시간 구간만 돌려준다(meet_busy, 제목·장소 없음)
 * 3) 내 김치가 두 사람 다 비는 시간 2~3개를 골라 제안(meet_offer)
 * 4) 친구가 하나를 누르면(사람이 직접) 친구 캘린더에 넣고 meet_ok → 내 캘린더에도 넣는다
 * 모든 내용은 Friends.send 로 폰끼리 암호화.
 */
object Meet {
    data class Slot(val start: Long, val end: Long)

    // ---------- 순수 계산(단위 시험) ----------
    /**
     * busy 와 겹치지 않는 [from,to] 안의 minutes 길이 빈 시간을 n 개 고른다.
     * 하루 dayStart~dayEnd 시 안에서만, step 분 간격으로. 되도록 서로 다른 날로 퍼뜨린다.
     */
    fun freeSlots(busy: List<Slot>, from: Long, to: Long, minutes: Int, dayStart: Int = 10, dayEnd: Int = 21, n: Int = 3,
                  tz: TimeZone = TimeZone.getDefault(), step: Int = 30): List<Slot> {
        val dur = minutes.coerceIn(15, 12 * 60) * 60_000L; val st = step * 60_000L
        val cal = Calendar.getInstance(tz)
        var s = ((from + st - 1) / st) * st
        val cands = ArrayList<Slot>()
        while (s + dur <= to && cands.size < 2000) {
            cal.timeInMillis = s
            val h = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0
            val day = cal.get(Calendar.DAY_OF_YEAR)
            cal.timeInMillis = s + dur
            val he = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0
            val sameDay = cal.get(Calendar.DAY_OF_YEAR) == day
            if (h >= dayStart && sameDay && he <= dayEnd && he > h && busy.none { it.start < s + dur && s < it.end }) cands.add(Slot(s, s + dur))
            s += st
        }
        // 날마다 첫 빈 시간을 먼저, 모자라면 남은 것 중 앞에서부터(1시간 이상 떨어진 것)
        fun dayOf(x: Slot) = Calendar.getInstance(tz).apply { timeInMillis = x.start }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }
        val out = ArrayList<Slot>()
        cands.groupBy { dayOf(it) }.values.forEach { if (out.size < n) out.add(it.first()) }
        for (c in cands) { if (out.size >= n) break; if (out.none { kotlin.math.abs(it.start - c.start) < maxOf(dur, 3_600_000L) }) out.add(c) }
        return out.sortedBy { it.start }.take(n)
    }

    fun slotsJson(l: List<Slot>) = JSONArray(l.map { JSONObject().put("s", it.start).put("e", it.end) })
    fun slotsOf(a: JSONArray?): List<Slot> = if (a == null) emptyList() else (0 until a.length()).map { a.getJSONObject(it) }
        .map { Slot(it.optLong("s"), it.optLong("e")) }.filter { it.end > it.start }

    fun label(s: Slot, tz: TimeZone = TimeZone.getDefault(), loc: Locale = Locale.KOREA): String {
        val d = SimpleDateFormat("M/d(E) HH:mm", loc).apply { timeZone = tz }; val t = SimpleDateFormat("HH:mm", Locale.KOREA).apply { timeZone = tz }
        return "${d.format(Date(s.start))}~${t.format(Date(s.end))}"
    }

    /** "2026-11-15" 또는 "2026-11-15 18:00" → 밀리초 */
    fun parseTime(s: String, tz: TimeZone = TimeZone.getDefault()): Long? {
        val t = s.trim(); if (t.isEmpty()) return null
        for (p in listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd")) runCatching { return SimpleDateFormat(p, Locale.KOREA).apply { timeZone = tz; isLenient = false }.parse(t)!!.time }
        return null
    }

    // ---------- 기록 ----------
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun all(ctx: Context): JSONObject = runCatching { JSONObject(sp(ctx).getString("meets", "{}")) }.getOrDefault(JSONObject())
    private fun put(ctx: Context, o: JSONObject) { val a = all(ctx); a.put(o.getString("mid"), o)
        // 오래된 것 정리(50개)
        val keys = a.keys().asSequence().toList(); if (keys.size > 50) keys.map { it to a.getJSONObject(it).optLong("at") }.sortedBy { it.second }.take(keys.size - 50).forEach { a.remove(it.first) }
        sp(ctx).edit().putString("meets", a.toString()).apply() }
    fun get(ctx: Context, mid: String): JSONObject? = all(ctx).optJSONObject(mid)

    // ---------- 내 캘린더 ----------
    private fun has(ctx: Context, p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    /** 바쁜 시간(종일 일정·'한가함' 표시 일정은 뺌) */
    fun busy(ctx: Context, from: Long, to: Long): List<Slot> {
        if (!has(ctx, Manifest.permission.READ_CALENDAR)) return emptyList()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath(from.toString()).appendPath(to.toString()).build()
        val out = ArrayList<Slot>()
        runCatching { ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.AVAILABILITY),
            null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
            while (c.moveToNext() && out.size < 500) {
                if (c.getInt(2) == 1 || c.getInt(3) == CalendarContract.Events.AVAILABILITY_FREE) continue
                out.add(Slot(c.getLong(0), c.getLong(1)))
            }
        } }
        return out
    }

    /** 일정 넣기 → 일정 번호(실패 0) */
    fun insertEvent(ctx: Context, title: String, s: Slot, place: String): Long {
        if (!has(ctx, Manifest.permission.WRITE_CALENDAR)) return 0
        val calId = ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.IS_PRIMARY, CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL),
            CalendarContract.Calendars.VISIBLE + "=1", null, null)?.use { c ->
            var pick = -1L
            while (c.moveToNext()) { if (c.getInt(2) < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) continue
                if (pick < 0 || c.getInt(1) == 1) pick = c.getLong(0); if (c.getInt(1) == 1) break }
            pick
        } ?: -1L
        if (calId < 0) return 0
        val v = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calId); put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, s.start); put(CalendarContract.Events.DTEND, s.end)
            put(CalendarContract.Events.EVENT_LOCATION, place); put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        return runCatching { ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v)?.lastPathSegment?.toLong() ?: 0L }.getOrDefault(0L)
    }
    private fun deleteEvent(ctx: Context, id: Long) = runCatching {
        ctx.contentResolver.delete(android.content.ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), null, null) }

    // ---------- 1) 시작 ----------
    fun start(ctx: Context, f: Friends.Friend, title: String, minutes: Int, from: Long, to: Long, dayStart: Int, dayEnd: Int, place: String): String {
        val now = System.currentTimeMillis()
        val fr = maxOf(from, now + 30 * 60_000L); val t = to.coerceIn(fr + 3_600_000L, fr + 31 * 86_400_000L)
        val mid = UUID.randomUUID().toString().take(12)
        val o = JSONObject().put("mid", mid).put("fid", f.id).put("role", "host").put("state", "asking").put("title", title.take(40).ifBlank { "약속" })
            .put("minutes", minutes.coerceIn(15, 720)).put("from", fr).put("to", t).put("ds", dayStart.coerceIn(0, 23)).put("de", dayEnd.coerceIn(1, 24))
            .put("place", place.take(60)).put("at", now)
        put(ctx, o)
        Friends.send(ctx, f, "meet_ask", JSONObject().put("mid", mid).put("from", fr).put("to", t))
        FriendHub.addLog(ctx, f.id, "내 김치→${f.label} 김치", ctx.tr(R.string.f_meet_asked, o.optString("title")))
        return mid
    }

    // ---------- 받기 ----------
    fun handle(ctx: Context, f: Friends.Friend, m: JSONObject) {
        val mid = m.optString("mid"); if (mid.isEmpty()) return
        when (m.optString("kind")) {
            "meet_ask" -> {
                val p = Perm.get(ctx, f.id)
                if (p.cal == "none") {
                    Friends.send(ctx, f, "meet_busy", JSONObject().put("mid", mid).put("refused", true))
                    FriendHub.addLog(ctx, f.id, "내 김치(대신 답함)", ctx.tr(R.string.f_meet_refused_mine)); return
                }
                val from = m.optLong("from"); val to = minOf(m.optLong("to"), from + 31 * 86_400_000L)
                val b = busy(ctx, from, to)
                Friends.send(ctx, f, "meet_busy", JSONObject().put("mid", mid).put("busy", slotsJson(b)))
                FriendHub.addLog(ctx, f.id, "내 김치(대신 답함)", ctx.tr(R.string.f_meet_busy_sent, b.size))
            }
            "meet_busy" -> {
                val o = get(ctx, mid)?.takeIf { it.optString("role") == "host" && it.optString("fid") == f.id && it.optString("state") == "asking" } ?: return
                if (m.optBoolean("refused")) {
                    o.put("state", "refused"); put(ctx, o)
                    FriendHub.addLog(ctx, f.id, "${f.label} 김치(답)", ctx.tr(R.string.f_meet_refused, f.label))
                    FriendHub.postToChat(ctx, ctx.tr(R.string.f_meet_refused_chat, f.label)); return
                }
                val all = busy(ctx, o.optLong("from"), o.optLong("to")) + slotsOf(m.optJSONArray("busy"))
                val slots = freeSlots(all, o.optLong("from"), o.optLong("to"), o.optInt("minutes"), o.optInt("ds"), o.optInt("de"), 3)
                if (slots.isEmpty()) {
                    o.put("state", "none"); put(ctx, o)
                    FriendHub.addLog(ctx, f.id, "내 김치→${f.label} 김치", ctx.tr(R.string.f_meet_none))
                    FriendHub.postToChat(ctx, ctx.tr(R.string.f_meet_none_chat, f.label)); return
                }
                o.put("state", "offered").put("slots", slotsJson(slots)); put(ctx, o)
                Friends.send(ctx, f, "meet_offer", JSONObject().put("mid", mid).put("title", o.optString("title")).put("place", o.optString("place"))
                    .put("from_name", Friends.myName(ctx)).put("slots", slotsJson(slots)))
                val txt = ctx.tr(R.string.f_meet_offered, o.optString("title"), slots.mapIndexed { i, s -> "${i + 1}) ${label(s, loc = Lang.locale(ctx))}" }.joinToString("\n"), f.label)
                FriendHub.addLog(ctx, f.id, "내 김치→${f.label} 김치", txt)
                FriendHub.postToChat(ctx, txt)
            }
            "meet_offer" -> {
                val slots = slotsOf(m.optJSONArray("slots")).take(3); if (slots.isEmpty()) return
                val o = JSONObject().put("mid", mid).put("fid", f.id).put("role", "guest").put("state", "offered").put("title", m.optString("title").take(40))
                    .put("place", m.optString("place").take(60)).put("slots", slotsJson(slots)).put("at", System.currentTimeMillis())
                put(ctx, o)
                val btn = JSONArray(); slots.forEachIndexed { i, s -> btn.put(JSONObject().put("label", "${i + 1}) ${label(s, loc = Lang.locale(ctx))}").put("act", "meet:$mid:${i + 1}")) }
                btn.put(JSONObject().put("label", ctx.tr(R.string.f_meet_none_ok)).put("act", "meet:$mid:0"))
                FriendHub.addLog(ctx, f.id, "${f.label} 김치", ctx.tr(R.string.f_meet_pick, o.optString("title")) +
                    (o.optString("place").takeIf { it.isNotBlank() }?.let { "\n" + ctx.tr(R.string.f_meet_place, it) } ?: ""), JSONObject().put("buttons", btn).put("meet", mid))
                FriendHub.notifyPublic(ctx, ctx.tr(R.string.f_n_meet_t, f.label), ctx.tr(R.string.f_n_meet, o.optString("title"), slots.size))
            }
            "meet_ok" -> {
                val o = get(ctx, mid)?.takeIf { it.optString("role") == "host" && it.optString("fid") == f.id && it.optString("state") == "offered" } ?: return
                val s = slotsOf(o.optJSONArray("slots")).getOrNull(m.optInt("n") - 1) ?: return
                val ev = insertEvent(ctx, "${o.optString("title")} · ${f.label}", s, o.optString("place"))
                o.put("state", "booked").put("pick", m.optInt("n")).put("event", ev); put(ctx, o)
                val txt = ctx.tr(R.string.f_meet_booked_with, f.label, o.optString("title"), label(s, loc = Lang.locale(ctx))) + " · " + calNote(ctx, ev)
                FriendHub.addLog(ctx, f.id, "${f.label} 김치(답)", txt); FriendHub.postToChat(ctx, txt)
                FriendHub.notifyPublic(ctx, ctx.tr(R.string.f_n_booked_t), txt)
            }
            "meet_no" -> {
                val o = get(ctx, mid)?.takeIf { it.optString("role") == "host" && it.optString("fid") == f.id } ?: return
                o.put("state", "declined"); put(ctx, o)
                val txt = ctx.tr(R.string.f_meet_declined, f.label)
                FriendHub.addLog(ctx, f.id, "${f.label} 김치(답)", txt); FriendHub.postToChat(ctx, txt)
            }
        }
    }

    // ---------- 4) 고르기(사람이 누름) ----------
    fun choose(ctx: Context, f: Friends.Friend, mid: String, n: Int): String {
        val o = get(ctx, mid)?.takeIf { it.optString("role") == "guest" && it.optString("fid") == f.id } ?: return ctx.tr(R.string.f_meet_no_offer)
        if (o.optString("state") != "offered") return ctx.tr(R.string.f_meet_already)
        if (n == 0) {
            o.put("state", "declined"); put(ctx, o); Friends.send(ctx, f, "meet_no", JSONObject().put("mid", mid))
            FriendHub.addLog(ctx, f.id, "나", ctx.tr(R.string.f_meet_all_no)); return ctx.tr(R.string.f_meet_told_no)
        }
        val s = slotsOf(o.optJSONArray("slots")).getOrNull(n - 1) ?: return ctx.tr(R.string.f_meet_no_num)
        val ev = insertEvent(ctx, "${o.optString("title")} · ${f.label}", s, o.optString("place"))
        o.put("state", "booked").put("pick", n).put("event", ev); put(ctx, o)
        Friends.send(ctx, f, "meet_ok", JSONObject().put("mid", mid).put("n", n))
        val txt = ctx.tr(R.string.f_meet_booked, o.optString("title"), label(s, loc = Lang.locale(ctx))) + " · " + calNote(ctx, ev)
        FriendHub.addLog(ctx, f.id, "나", txt); return txt
    }

    private fun calNote(ctx: Context, ev: Long) = ctx.tr(if (ev > 0) R.string.f_meet_cal_ok else R.string.f_meet_cal_no)

    /** 가장 최근 받은 제안(말로 "1번으로 해줘" 할 때) */
    fun latestOffer(ctx: Context, fid: String?): JSONObject? = all(ctx).let { a -> a.keys().asSequence().map { a.getJSONObject(it) }
        .filter { it.optString("role") == "guest" && it.optString("state") == "offered" && (fid == null || it.optString("fid") == fid) }.maxByOrNull { it.optLong("at") } }

    fun listText(ctx: Context): String {
        val a = all(ctx); val fr = Friends.list(ctx).associateBy { it.id }
        val l = a.keys().asSequence().map { a.getJSONObject(it) }.sortedByDescending { it.optLong("at") }.take(10).toList()
        if (l.isEmpty()) return "(약속 잡기 기록 없음)"
        val st = mapOf("asking" to "빈 시간 묻는 중", "offered" to "후보 보냄·고르는 중", "booked" to "확정", "refused" to "상대가 일정 비공개", "none" to "빈 시간 없음", "declined" to "안 됨")
        return l.joinToString("\n") { o ->
            val pick = slotsOf(o.optJSONArray("slots")).getOrNull(o.optInt("pick") - 1)
            "· ${o.optString("title")} — ${fr[o.optString("fid")]?.label ?: "?"} · ${st[o.optString("state")] ?: o.optString("state")}" +
                (if (o.optString("role") == "guest" && o.optString("state") == "offered") " · 받은 후보: " + slotsOf(o.optJSONArray("slots")).mapIndexed { i, s -> "${i + 1}) ${label(s)}" }.joinToString(", ") else "") +
                (pick?.let { " · ${label(it)}" } ?: "")
        }
    }

    /** 시험용: 제목에 stamp 가 든 약속이 넣은 일정을 지우고 기록도 지운다 */
    fun cleanupForTest(ctx: Context, stamp: String): Int {
        val a = all(ctx); var n = 0
        a.keys().asSequence().toList().forEach { k -> val o = a.getJSONObject(k)
            if (o.optString("title").contains(stamp)) { if (o.optLong("event") > 0) { deleteEvent(ctx, o.optLong("event")); n++ }; a.remove(k) } }
        sp(ctx).edit().putString("meets", a.toString()).apply(); return n
    }
}
