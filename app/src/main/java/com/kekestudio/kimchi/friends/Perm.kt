package com.kekestudio.kimchi.friends

import android.content.Context
import org.json.JSONObject

/**
 * 친구별 공개 범위: 친구 김치에게 무엇을 보여 줄지 친구마다 정한다.
 * - cal: none(일정 안 보여 줌) / busy(바쁨·한가만) / detail(무슨 일정인지까지)
 * - mem: 근황·취향(기억)을 말해도 되는지
 * - fam: 같이 쓰는 가족방 목록(장보기·할 일·일정)을 말해도 되는지
 * 연락처·주소·계좌·비밀번호는 어떤 범위에서도 보여 주지 않는다.
 * 정하지 않은 친구는 전체 설정(FriendHub.scope/calendarOk)을 따른다.
 */
object Perm {
    val CALS = listOf("none", "busy", "detail")
    data class P(val cal: String, val mem: Boolean, val fam: Boolean = true)

    fun defaults(scope: String, calendarOk: Boolean) = P(
        cal = if (!calendarOk || scope == "hello") "none" else if (scope == "time") "busy" else "detail",
        mem = scope == "daily")

    fun parse(o: JSONObject?, d: P): P = if (o == null) d else P(
        cal = o.optString("cal", d.cal).takeIf { it in CALS } ?: d.cal,
        mem = if (o.has("mem")) o.optBoolean("mem") else d.mem,
        fam = if (o.has("fam")) o.optBoolean("fam") else d.fam)

    fun text(p: P) = "일정 " + when (p.cal) { "none" -> "안 보여 줌"; "busy" -> "바쁨/한가만"; else -> "내용까지" } +
        " · 근황·기억 ${if (p.mem) "말함" else "안 말함"} · 가족방 ${if (p.fam) "보여 줌" else "안 보여 줌"} · 연락처 안 보여 줌"

    /** 일정 줄에서 시간만 남기고 '바쁨'으로: "2026-11-14 10:00~11:00 치과 @강남" → "2026-11-14 10:00~11:00 바쁨" */
    fun busyOnly(events: String): String = events.lines().mapNotNull { l ->
        Regex("""^(\d{4}-\d{2}-\d{2} (?:\d{2}:\d{2}~\d{2}:\d{2}|종일))""").find(l.trim())?.groupValues?.get(1)?.let { "$it 바쁨" }
    }.joinToString("\n").ifEmpty { "(바쁜 시간 없음)" }

    // ---------- 저장 ----------
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    private fun all(ctx: Context) = runCatching { JSONObject(sp(ctx).getString("friend_perm", "{}")) }.getOrDefault(JSONObject())
    fun get(ctx: Context, id: String): P = parse(all(ctx).optJSONObject(id), defaults(FriendHub.scope(ctx), FriendHub.calendarOk(ctx)))
    fun custom(ctx: Context, id: String) = all(ctx).has(id)
    fun set(ctx: Context, id: String, cal: String? = null, mem: Boolean? = null, fam: Boolean? = null) {
        val a = all(ctx); val cur = get(ctx, id)
        a.put(id, JSONObject().put("cal", cal?.takeIf { it in CALS } ?: cur.cal).put("mem", mem ?: cur.mem).put("fam", fam ?: cur.fam))
        sp(ctx).edit().putString("friend_perm", a.toString()).apply()
    }
    fun reset(ctx: Context, id: String) { val a = all(ctx); a.remove(id); sp(ctx).edit().putString("friend_perm", a.toString()).apply() }
}
