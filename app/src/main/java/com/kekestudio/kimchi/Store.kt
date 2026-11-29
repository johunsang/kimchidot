package com.kekestudio.kimchi

import android.content.Context
import com.kekestudio.kimchi.Prefs.chatJson
import com.kekestudio.kimchi.Prefs.memoryJson
import com.kekestudio.kimchi.Prefs.taskJson
import org.json.JSONArray
import org.json.JSONObject

/** 대화 한 줄. role = user | assistant, actions = 승인 카드(JSON 배열) */
data class Msg(val role: String, val text: String, val actions: JSONArray = JSONArray(), val ts: Long = System.currentTimeMillis(), val steps: String = "", val replay: String = "", val requestTime: Long = 0L)

data class Task(val id: Long, val text: String, val done: Boolean, val due: String = "")

/** 대화·기억·할 일 저장소 */
class Store(private val ctx: Context) {

    fun messages(): MutableList<Msg> {
        val a = JSONArray(ctx.chatJson)
        return MutableList(a.length()) {
            val o = a.getJSONObject(it)
            Msg(o.getString("role"), o.getString("text"), o.optJSONArray("actions") ?: JSONArray(), o.optLong("ts"), o.optString("steps"), o.optString("replay"), o.optLong("requestTime"))
        }
    }

    fun saveMessages(list: List<Msg>) {
        val a = JSONArray()
        list.takeLast(200).forEach {
            a.put(JSONObject().put("role", it.role).put("text", it.text).put("actions", it.actions).put("ts", it.ts).put("steps", it.steps).put("replay", it.replay).also { row -> if (it.requestTime != 0L) row.put("requestTime", it.requestTime) })
        }
        ctx.chatJson = a.toString()
    }

    fun memories(): MutableList<String> {
        val a = JSONArray(ctx.memoryJson)
        return MutableList(a.length()) { a.getString(it) }
    }

    fun saveMemories(list: List<String>) {
        ctx.memoryJson = JSONArray(list.distinct().takeLast(100)).toString()
    }

    fun remember(fact: String) {
        val f = fact.trim(); if (f.isEmpty()) return
        val m = memories(); if (m.none { it == f }) { m.add(f); saveMemories(m) }
    }

    @Synchronized fun tasks(): MutableList<Task> {
        val a = JSONArray(ctx.taskJson)
        val all = MutableList(a.length()) {
            val o = a.getJSONObject(it)
            Task(o.getLong("id"), o.getString("text"), o.optBoolean("done"), o.optString("due"))
        }
        // 날짜가 지난 할 일은 자동으로 지운다(날짜 없는 할 일은 그대로)
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.KOREA).format(java.util.Date())
        val keep = all.filterNot { expired(it.due, today) }.toMutableList()
        if (keep.size != all.size) saveTasks(keep)
        return keep
    }

    companion object {
        /** due 앞 10자(yyyy-MM-dd)가 오늘보다 앞이면 지난 것 */
        fun expired(due: String, today: String): Boolean {
            val d = Regex("^(\\d{4})[-./](\\d{1,2})[-./](\\d{1,2})").find(due.trim()) ?: return false
            val ymd = "%s-%02d-%02d".format(d.groupValues[1], d.groupValues[2].toInt(), d.groupValues[3].toInt())
            return ymd < today
        }
    }

    @Synchronized fun saveTasks(list: List<Task>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("text", it.text).put("done", it.done).put("due", it.due)) }
        ctx.taskJson = a.toString()
        KimchiWidget.refresh(ctx)
    }

    @Synchronized fun addTask(text: String, due: String = "") {
        val t = tasks(); t.add(Task(System.currentTimeMillis(), text, false, due)); saveTasks(t)
    }
}
