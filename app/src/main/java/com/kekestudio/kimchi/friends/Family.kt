package com.kekestudio.kimchi.friends

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 가족 김치방: 가족끼리 장보기(shop)·할 일(todo)·일정(event) 목록을 같이 쓴다.
 * 방을 만든 사람 폰이 기준(owner): 다른 사람은 바꿀 내용(fam_op)을 owner 에게 보내고,
 * owner 가 적용해 모두에게 새 목록(fam_state)을 보낸다. 그래서 가족끼리 서로 친구가 아니어도 owner 와만 친구면 된다.
 * 모든 내용은 Friends.send(폰끼리 암호)로만 오간다.
 */
object Family {
    val LISTS = mapOf("shop" to "🛒 장보기", "todo" to "✅ 할 일", "event" to "📅 일정")
    /** 화면에 보이는 목록 이름(LISTS 는 AI·저장용 한국어 그대로) */
    fun listName(ctx: Context, key: String): String = when (key) { "shop" -> ctx.tr(R.string.f_list_shop); "todo" -> ctx.tr(R.string.f_list_todo); "event" -> ctx.tr(R.string.f_list_event); else -> LISTS[key] ?: key }

    // ---------- 순수(단위 시험) ----------
    fun newRoom(rid: String, name: String, owner: String, members: List<Pair<String, String>>) = JSONObject()
        .put("rid", rid).put("name", name.take(20).ifBlank { "우리집" }).put("owner", owner).put("ver", 0)
        .put("members", JSONArray(members.distinctBy { it.first }.map { JSONObject().put("id", it.first).put("name", it.second) }))
        .put("items", JSONArray())

    /** op 적용(원본은 그대로 두고 새 상태). 같은 iid 를 두 번 더하면 한 번만 */
    fun apply(state: JSONObject, op: JSONObject): JSONObject {
        val s = JSONObject(state.toString()); val items = s.optJSONArray("items") ?: JSONArray()
        fun idx(iid: String) = (0 until items.length()).firstOrNull { items.getJSONObject(it).optString("iid") == iid } ?: -1
        when (op.optString("op")) {
            "add" -> {
                val iid = op.optString("iid").ifBlank { UUID.randomUUID().toString().take(10) }
                val text = op.optString("text").trim().take(80); val list = op.optString("list").takeIf { it in LISTS } ?: "shop"
                if (text.isEmpty() || idx(iid) >= 0 || items.length() >= 200) return s
                items.put(JSONObject().put("iid", iid).put("list", list).put("text", text).put("when", op.optString("when").take(20))
                    .put("by", op.optString("by").take(20)).put("done", false).put("at", op.optLong("at", System.currentTimeMillis())))
            }
            "done" -> { val i = idx(op.optString("iid")); if (i < 0) return s; items.getJSONObject(i).put("done", op.optBoolean("done", true)).put("doneBy", op.optString("by").take(20)) }
            "del" -> { val i = idx(op.optString("iid")); if (i < 0) return s; items.remove(i) }
            "clear" -> { val list = op.optString("list")
                val keep = JSONArray(); for (i in 0 until items.length()) { val it = items.getJSONObject(i); if (!(it.optBoolean("done") && (list.isEmpty() || it.optString("list") == list))) keep.put(it) }
                s.put("items", keep); s.put("ver", s.optInt("ver") + 1); return s }
            else -> return s
        }
        s.put("items", items); s.put("ver", s.optInt("ver") + 1); return s
    }

    /** 글자로 항목 찾기(정확히 같은 것 → 들어 있는 것, 안 끝난 것 먼저) */
    fun findItem(state: JSONObject, text: String, list: String = ""): JSONObject? {
        val a = state.optJSONArray("items") ?: return null; val t = text.trim(); if (t.isEmpty()) return null
        val l = (0 until a.length()).map { a.getJSONObject(it) }.filter { list.isEmpty() || it.optString("list") == list }.sortedBy { it.optBoolean("done") }
        return l.firstOrNull { it.optString("text") == t } ?: l.firstOrNull { it.optString("text").contains(t) || t.contains(it.optString("text")) }
    }

    fun text(state: JSONObject): String {
        val a = state.optJSONArray("items") ?: JSONArray()
        val items = (0 until a.length()).map { a.getJSONObject(it) }
        val who = state.optJSONArray("members")?.let { m -> (0 until m.length()).joinToString(", ") { m.getJSONObject(it).optString("name") } }.orEmpty()
        return "🏠 ${state.optString("name")} (${who})\n" + LISTS.map { (k, l) ->
            val xs = items.filter { it.optString("list") == k }
            "$l: " + if (xs.isEmpty()) "(없음)" else xs.joinToString(", ") { (if (it.optBoolean("done")) "✔" else "") + it.optString("text") + (it.optString("when").takeIf { w -> w.isNotBlank() }?.let { w -> "($w)" } ?: "") }
        }.joinToString("\n")
    }

    fun isMember(state: JSONObject, id: String): Boolean = state.optJSONArray("members")?.let { m -> (0 until m.length()).any { m.getJSONObject(it).optString("id") == id } } ?: false

    // ---------- 저장 ----------
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun rooms(ctx: Context): List<JSONObject> = runCatching { JSONArray(sp(ctx).getString("family_rooms", "[]")) }.getOrDefault(JSONArray()).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    @Synchronized private fun save(ctx: Context, s: JSONObject) {
        val l = rooms(ctx).filter { it.optString("rid") != s.optString("rid") } + s
        sp(ctx).edit().putString("family_rooms", JSONArray(l.takeLast(10)).toString()).apply()
    }
    fun room(ctx: Context, nameOrId: String = ""): JSONObject? {
        val l = rooms(ctx); val n = nameOrId.trim()
        if (n.isEmpty()) return l.lastOrNull()
        return l.firstOrNull { it.optString("rid") == n || it.optString("name") == n } ?: l.firstOrNull { it.optString("name").contains(n) || n.contains(it.optString("name")) }
    }
    /** 이 친구와 같이 쓰는 방들 */
    fun roomsWith(ctx: Context, fid: String) = rooms(ctx).filter { isMember(it, fid) }

    // ---------- 만들기·바꾸기 ----------
    fun create(ctx: Context, name: String, friends: List<Friends.Friend>): JSONObject {
        val me = Friends.ensureRegistered(ctx)
        val s = newRoom(UUID.randomUUID().toString().take(10), name, me, listOf(me to Friends.myName(ctx).ifBlank { "나" }) + friends.map { it.id to (it.name.ifBlank { it.label }) })
        save(ctx, s); broadcast(ctx, s); return s
    }

    fun change(ctx: Context, s: JSONObject, op: JSONObject): JSONObject {
        op.put("by", Friends.myName(ctx).ifBlank { "나" }).put("at", System.currentTimeMillis())
        if (op.optString("op") == "add" && op.optString("iid").isBlank()) op.put("iid", UUID.randomUUID().toString().take(10))
        val next = apply(s, op); save(ctx, next)
        val me = Friends.myId(ctx)
        if (s.optString("owner") == me) broadcast(ctx, next)
        else Friends.list(ctx).firstOrNull { it.id == s.optString("owner") }?.let { Friends.send(ctx, it, "fam_op", JSONObject().put("rid", s.optString("rid")).put("op", op)) }
            ?: error(ctx.tr(R.string.f_fam_cant_change))
        return next
    }

    private fun broadcast(ctx: Context, s: JSONObject) {
        val me = Friends.myId(ctx); val fr = Friends.list(ctx).associateBy { it.id }
        val m = s.optJSONArray("members") ?: return
        for (i in 0 until m.length()) { val id = m.getJSONObject(i).optString("id"); if (id == me) continue
            fr[id]?.let { f -> runCatching { Friends.send(ctx, f, "fam_state", JSONObject().put("state", s)) } } }
    }

    fun handle(ctx: Context, f: Friends.Friend, m: JSONObject) {
        when (m.optString("kind")) {
            "fam_state" -> {
                val s = m.optJSONObject("state") ?: return
                if (s.optString("owner") != f.id || !isMember(s, Friends.myId(ctx))) return   // 방 주인이 보낸 것만 믿는다
                val old = rooms(ctx).firstOrNull { it.optString("rid") == s.optString("rid") }
                if (old != null && old.optString("owner") != f.id) return
                save(ctx, s)
                if (old == null) {
                    FriendHub.addLog(ctx, f.id, "${f.label} 김치", ctx.tr(R.string.f_fam_joined, s.optString("name")))
                    FriendHub.notifyPublic(ctx, ctx.tr(R.string.f_n_fam_t, s.optString("name")), ctx.tr(R.string.f_n_fam, f.label))
                }
                FriendHub.onUpdate?.invoke()
            }
            "fam_op" -> {
                val s = rooms(ctx).firstOrNull { it.optString("rid") == m.optString("rid") } ?: return
                if (s.optString("owner") != Friends.myId(ctx) || !isMember(s, f.id)) return
                val op = m.optJSONObject("op") ?: return
                op.put("by", (op.optString("by").ifBlank { f.label }).take(20))
                val next = apply(s, op); save(ctx, next); broadcast(ctx, next)
                FriendHub.onUpdate?.invoke()
            }
        }
    }
}
