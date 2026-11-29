package com.kekestudio.kimchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class WaitingAsk(val message: String, val solo: Boolean, val skill: String?, val title: String,
    val id: String = UUID.randomUUID().toString())

/** 대기열에서 실행 기록으로 옮기는 작업을 하나의 디스크 커밋으로 처리한다. */
internal class WaitingRequests(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    private companion object { val lock = Any(); const val KEY = "waiting_requests_v1"; const val RUNS = "running_requests_v1"; val live = mutableSetOf<String>() }

    fun snapshot(): List<WaitingAsk> = synchronized(lock) {
        val rows = JSONArray(prefs.getString(KEY, "[]"))
        List(rows.length()) { i ->
            val row = rows.getJSONObject(i)
            WaitingAsk(row.getString("message"), row.optBoolean("solo"),
                if (row.isNull("skill")) null else row.getString("skill"), row.optString("title"), row.getString("id"))
        }
    }

    private fun encode(rows: List<WaitingAsk>): String {
        val json = JSONArray()
        rows.forEach { json.put(JSONObject().put("id", it.id).put("message", it.message)
            .put("solo", it.solo).put("skill", it.skill).put("title", it.title)) }
        return json.toString()
    }
    private fun save(rows: List<WaitingAsk>): Boolean {
        val edit = if (rows.isEmpty()) prefs.edit().remove(KEY) else prefs.edit().putString(KEY, encode(rows))
        edit.apply()
        return true
    }

    private fun runs() = JSONObject(prefs.getString(RUNS, "{}") ?: "{}")

    fun begin(item: WaitingAsk, queued: Boolean, time: Long): Boolean = synchronized(lock) {
        val edit = prefs.edit()
        if (queued) {
            val queue = snapshot()
            if (queue.none { it == item }) return@synchronized false
            edit.putString(KEY, encode(queue.filterNot { it.id == item.id }))
        }
        val active = runs()
        if (active.has(item.id)) return@synchronized false
        active.put(item.id, JSONObject().put("id", item.id).put("text", item.message).put("time", time))
        val saved = edit.putLong("last_recovery_check", time).putString(RUNS, active.toString()).commit()
        if (saved) live.add(item.id)
        saved
    }

    fun checkpoint(id: String, step: String) = synchronized(lock) {
        val rows = runs()
        val row = rows.optJSONObject(id) ?: return@synchronized
        row.put("step", step.take(200))
        prefs.edit().putString(RUNS, rows.toString()).apply()
    }
    fun release(id: String) = synchronized(lock) { live.remove(id) }
    fun finish(id: String) = synchronized(lock) {
        val rows = runs()
        rows.remove(id); live.remove(id)
        prefs.edit().putString(RUNS, rows.toString()).commit()
    }
    fun adoptLastUnanswered(messages: List<Msg>) = synchronized(lock) {
        val last = messages.lastOrNull()?.takeIf { it.role == "user" } ?: return@synchronized
        if (prefs.getLong("last_recovery_check", -1L) == last.ts) return@synchronized
        val rows = runs()
        if (!rows.keys().asSequence().any { rows.getJSONObject(it).optLong("time") == last.ts }) {
            val id = "previous-" + last.ts
            rows.put(id, JSONObject().put("id", id).put("time", last.ts).put("text", last.text).put("step", "마지막 요청 저장"))
        }
        prefs.edit().putString(RUNS, rows.toString()).putLong("last_recovery_check", last.ts).commit()
    }
    fun dismissInterrupted(ids: Collection<String>) = synchronized(lock) {
        val rows = runs()
        val dismissed = ids.filter { it !in live && rows.has(it) }
        if (dismissed.isNotEmpty()) {
            dismissed.forEach { rows.remove(it) }
            prefs.edit().putString(RUNS, rows.toString()).apply()
        }
    }

    fun interrupted(answered: Set<Long> = emptySet()): List<JSONObject> = synchronized(lock) {
        val rows = runs()
        val (completed, pending) = rows.keys().asSequence().filterNot(live::contains).map(rows::getJSONObject)
            .partition { it.optLong("time") in answered }
        if (completed.isNotEmpty()) {
            completed.forEach { rows.remove(it.getString("id")) }
            prefs.edit().putString(RUNS, rows.toString()).apply()
        }
        pending.sortedByDescending { it.optLong("time") }
    }

    fun add(item: WaitingAsk) = synchronized(lock) { save(snapshot() + item) }
    fun remove(id: String) = synchronized(lock) {
        val rows = snapshot()
        rows.any { it.id == id } && save(rows.filterNot { it.id == id })
    }
    fun edit(id: String, text: String) = synchronized(lock) {
        val rows = snapshot()
        rows.any { it.id == id } && save(rows.map { if (it.id == id) it.copy(message = text) else it })
    }
    fun clear() = synchronized(lock) { save(emptyList()) }

}
