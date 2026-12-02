package com.kekestudio.kimchi.friends

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * 미니앱: 김치가 부탁대로 만들어 준 작은 앱(HTML 한 장). 폰 안에 저장해 두고 목록에서 열어 쓴다(2026-12-02).
 * - 코드는 가둔 화면(MiniAppActivity)에서만 돈다: 인터넷·파일·다른 앱에 닿지 못하고, 자기 기록만 읽고 쓴다.
 * - 친구에게는 앱(코드)만 간다. 내 기록(load/save)은 가지 않는다.
 * - "함께 쓰기" 값(loadShared/saveShared)만 같이 쓰는 친구들과 맞춰진다(나중에 바꾼 쪽이 이긴다).
 */
object MiniApps {
    const val MAX_HTML = 300_000
    const val MAX_DATA = 200_000
    const val MAX_SHARED = 100_000
    private const val MAX_APPS = 60
    private const val MAX_PENDING = 10

    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_miniapps", Context.MODE_PRIVATE)
    private fun dir(ctx: Context) = File(ctx.filesDir, "miniapps").apply { mkdirs() }
    private fun file(ctx: Context, id: String, ext: String) = File(dir(ctx), "${id.filter { it.isLetterOrDigit() }}.$ext")

    @Synchronized private fun raw(ctx: Context): JSONArray = runCatching { JSONArray(sp(ctx).getString("apps", "[]")) }.getOrDefault(JSONArray())
    @Synchronized private fun store(ctx: Context, a: JSONArray) { sp(ctx).edit().putString("apps", a.toString()).apply() }
    private fun items(a: JSONArray) = (0 until a.length()).map { a.getJSONObject(it) }

    /** 내 미니앱(받아 두기만 하고 아직 안 받은 것은 뺌), 최근 쓴 순 */
    fun all(ctx: Context): List<JSONObject> = items(raw(ctx)).filter { !it.optBoolean("pending") }.sortedByDescending { maxOf(it.optLong("last"), it.optLong("at")) }
    fun byId(ctx: Context, id: String): JSONObject? = items(raw(ctx)).firstOrNull { it.optString("id") == id }
    fun byName(ctx: Context, name: String): JSONObject? = pick(all(ctx).map { it.optString("name") }, name)?.let { n -> all(ctx).first { it.optString("name") == n } }

    /** 이름 찾기: 같은 이름 먼저, 없으면 서로 들어 있는 이름 */
    internal fun pick(names: List<String>, want: String): String? {
        val w = want.trim(); if (w.isEmpty()) return null
        return names.firstOrNull { it == w } ?: names.firstOrNull { it.contains(w, true) || w.contains(it, true) }
    }

    fun html(ctx: Context, id: String): String = runCatching { file(ctx, id, "html").readText() }.getOrDefault("")
    fun data(ctx: Context, id: String): String = runCatching { file(ctx, id, "data").readText() }.getOrDefault("")
    fun shared(ctx: Context, id: String): String = runCatching { file(ctx, id, "shared").readText() }.getOrDefault("")
    fun saveData(ctx: Context, id: String, v: String): Boolean { if (v.length > MAX_DATA) return false; file(ctx, id, "data").writeText(v); return true }

    /** HTML 로 볼 수 있는 글인가(앞뒤 코드 울타리는 떼어 준다) */
    internal fun clean(html: String): String = html.trim().removePrefix("```html").removePrefix("```").removeSuffix("```").trim()
    internal fun problem(name: String, html: String): String? = when {
        name.isBlank() -> "이름이 필요함"
        html.length < 40 || !Regex("<(html|body|div|main|script|style|canvas|section)[\\s>]", RegexOption.IGNORE_CASE).containsMatchIn(html) -> "html 에 화면 코드(HTML 한 장 전체)가 필요함"
        html.length > MAX_HTML -> "html 이 너무 큼(${MAX_HTML / 1000}KB까지). 그림 파일을 넣지 말고 더 짧게"
        else -> null
    }

    /** 만들기·고치기. 같은 이름의 내 앱이 있으면 코드만 바꾸고 기록은 그대로 둔다. 돌려주는 값: 앱(실패면 error 글) */
    @Synchronized fun make(ctx: Context, name: String, emoji: String, desc: String, htmlIn: String): Pair<JSONObject?, String> {
        val html = clean(htmlIn); val nm = name.trim().take(24)
        problem(nm, html)?.let { return null to it }
        val a = raw(ctx)
        val old = items(a).firstOrNull { !it.optBoolean("pending") && it.optString("name") == nm }
        if (old == null && items(a).count { !it.optBoolean("pending") } >= MAX_APPS) return null to "미니앱은 ${MAX_APPS}개까지. 안 쓰는 것을 지운 뒤 다시"
        val o = old ?: JSONObject().put("id", UUID.randomUUID().toString().replace("-", "").take(16)).put("sid", UUID.randomUUID().toString().replace("-", ""))
            .put("from", "나").put("at", System.currentTimeMillis()).also { a.put(it) }
        o.put("name", nm).put("desc", desc.take(120)).put("ver", o.optInt("ver") + 1).put("last", System.currentTimeMillis())
        if (emoji.isNotBlank()) o.put("emoji", emoji.take(4))
        file(ctx, o.getString("id"), "html").writeText(html); store(ctx, a)
        return o to if (old != null) "미니앱 '$nm' 고침(기록은 그대로)" else "미니앱 '$nm' 만듦"
    }

    @Synchronized fun touch(ctx: Context, id: String) { val a = raw(ctx); items(a).firstOrNull { it.optString("id") == id }?.put("last", System.currentTimeMillis())?.let { store(ctx, a) } }

    @Synchronized fun delete(ctx: Context, id: String): Boolean {
        val a = raw(ctx); val i = items(a).indexOfFirst { it.optString("id") == id }; if (i < 0) return false
        a.remove(i); store(ctx, a); listOf("html", "data", "shared").forEach { file(ctx, id, it).delete() }; return true
    }

    /** 대화에 내는 여는 카드 */
    fun card(o: JSONObject): JSONObject = JSONObject().put("type", "miniapp").put("id", o.optString("id")).put("name", o.optString("name")).put("emoji", o.optString("emoji")).put("desc", o.optString("desc"))

    fun listText(ctx: Context): String = all(ctx).ifEmpty { return "(만든 미니앱 없음)" }.joinToString("\n") {
        "· ${it.optString("emoji")} ${it.optString("name")}${if (it.optString("from") != "나") " (${it.optString("from")}에게서)" else ""}${if (members(it).isNotEmpty()) " · 함께 쓰는 중" else ""}: ${it.optString("desc")}"
    }

    // ---------- 친구와 ----------
    internal fun members(o: JSONObject): List<String> = o.optJSONArray("with")?.let { w -> (0 until w.length()).map { w.getString(it) } } ?: emptyList()
    private fun addMember(o: JSONObject, fid: String) { if (fid !in members(o)) o.put("with", (o.optJSONArray("with") ?: JSONArray()).put(fid)) }

    /** 친구에게 앱 보내기(코드만. 내 기록은 안 감). 돌려주는 값: 보냈는가, AI 에게 줄 글 */
    fun share(ctx: Context, f: Friends.Friend, id: String): Pair<Boolean, String> {
        val o = byId(ctx, id) ?: return false to "그런 미니앱 없음"
        val code = html(ctx, id); if (code.isBlank()) return false to "앱 코드가 없음"
        Skills.privacyIssue(o.optString("name") + "\n" + o.optString("desc") + "\n" + code)?.let { return false to "미니앱 '${o.optString("name")}' 코드에 ${it}가 적혀 있어 보내지 않았음. 그 값을 빼고 다시 만들 것" }
        val ok = runCatching { Friends.send(ctx, f, "miniapp", JSONObject().put("app", JSONObject().put("sid", o.optString("sid")).put("name", o.optString("name"))
            .put("emoji", o.optString("emoji")).put("desc", o.optString("desc")).put("html", code))) }.getOrDefault(false)
        if (!ok) return false to "보내지 못함. 잠시 뒤에 다시"
        synchronized(this) { val a = raw(ctx); items(a).firstOrNull { it.optString("id") == id }?.let { addMember(it, f.id); store(ctx, a) } }
        FriendHub.addLog(ctx, f.id, "나→${f.label}", "${o.optString("emoji").ifBlank { "🧩" }} ${o.optString("name")}")
        return true to "미니앱 '${o.optString("name")}'을 ${f.label} 님에게 보냄(앱만 가고 내 기록은 안 감). 친구가 받으면 함께 쓰는 값이 서로 맞춰짐"
    }

    /** 친구가 보낸 앱을 받아만 둔다(사용자가 [받기]를 눌러야 목록에 생긴다). 받아 둔 번호(id), 버렸으면 "" */
    @Synchronized fun offer(ctx: Context, f: Friends.Friend, app: JSONObject): String {
        val name = app.optString("name").trim().take(24); val code = clean(app.optString("html")); val sid = app.optString("sid").filter { it.isLetterOrDigit() }.take(40)
        if (sid.length < 8 || problem(name, code) != null) return ""
        val a = raw(ctx)
        // 같은 친구가 같은 앱을 또 보냈으면 앞의 것을 버린다. 안 받은 것이 쌓이면 오래된 것부터 버린다
        val keep = JSONArray(); val drop = ArrayList<String>()
        val pend = items(a).filter { it.optBoolean("pending") && !(it.optString("sid") == sid && it.optString("fid") == f.id) }.sortedBy { it.optLong("at") }.takeLast(MAX_PENDING - 1)
        items(a).forEach { o -> if (!o.optBoolean("pending") || o in pend) keep.put(o) else drop.add(o.optString("id")) }
        val id = UUID.randomUUID().toString().replace("-", "").take(16)
        keep.put(JSONObject().put("id", id).put("sid", sid).put("name", name).put("emoji", app.optString("emoji").take(4)).put("desc", app.optString("desc").take(120))
            .put("from", f.label).put("fid", f.id).put("pending", true).put("at", System.currentTimeMillis()))
        file(ctx, id, "html").writeText(code); store(ctx, keep); drop.forEach { d -> file(ctx, d, "html").delete() }
        return id
    }

    /** [받기]: 목록에 넣고, 보낸 친구에게 받았다고 알려 함께 쓰는 값을 받아 온다 */
    fun accept(ctx: Context, f: Friends.Friend, id: String): String {
        val name: String; val sid: String
        synchronized(this) {
            val a = raw(ctx); val o = items(a).firstOrNull { it.optString("id") == id && it.optBoolean("pending") && it.optString("fid") == f.id } ?: return "받을 미니앱이 없어요"
            // 이미 같이 쓰는 앱의 새 판이면 코드만 바꾼다(기록 유지)
            val have = items(a).firstOrNull { !it.optBoolean("pending") && it.optString("sid") == o.optString("sid") && f.id in members(it) }
            if (have != null) {
                file(ctx, o.getString("id"), "html").copyTo(file(ctx, have.getString("id"), "html"), overwrite = true); file(ctx, o.getString("id"), "html").delete()
                have.put("ver", have.optInt("ver") + 1).put("last", System.currentTimeMillis())
                val keep = JSONArray(); items(a).filter { it !== o }.forEach { keep.put(it) }; store(ctx, keep)
                return "🧩 ${have.optString("name")}"
            }
            var nm = o.optString("name"); val used = items(a).filter { !it.optBoolean("pending") }.map { it.optString("name") }
            if (nm in used) nm = (nm.take(18) + " · " + f.label.take(4))
            o.remove("pending"); o.put("name", nm).put("last", System.currentTimeMillis()); addMember(o, f.id); store(ctx, a)
            name = nm; sid = o.optString("sid")
        }
        runCatching { Friends.send(ctx, f, "miniapp_join", JSONObject().put("sid", sid)) }
        return "🧩 $name"
    }

    private val sendQueue = java.util.concurrent.Executors.newSingleThreadExecutor()

    /** 함께 쓰는 값 저장 → 같이 쓰는 친구들에게 보냄 */
    fun saveShared(ctx: Context, id: String, v: String): Boolean {
        if (v.length > MAX_SHARED) return false
        val at = System.currentTimeMillis(); val o: JSONObject
        synchronized(this) { val a = raw(ctx); o = items(a).firstOrNull { it.optString("id") == id } ?: return false; file(ctx, id, "shared").writeText(v); o.put("sharedAt", at); store(ctx, a) }
        push(ctx.applicationContext, o, v, at, skip = "")
        return true
    }

    private fun push(app: Context, o: JSONObject, v: String, at: Long, skip: String) {
        val to = members(o).filter { it != skip }; if (to.isEmpty()) return
        sendQueue.execute {
            val fs = runCatching { Friends.list(app) }.getOrDefault(emptyList())
            to.forEach { fid -> fs.firstOrNull { it.id == fid }?.let { f -> runCatching { Friends.send(app, f, "miniapp_data", JSONObject().put("sid", o.optString("sid")).put("data", v).put("t", at)) } } }
        }
    }

    /** 열려 있는 미니앱 화면에 새 값을 알린다(앱 id, 값) */
    @Volatile var onShared: ((String, String) -> Unit)? = null

    /** 친구가 바꾼 함께 쓰는 값. 내가 만든 앱이면 다른 친구들에게도 넘겨 준다 */
    fun onData(ctx: Context, f: Friends.Friend, m: JSONObject) {
        val v = m.optString("data"); val t = m.optLong("t"); if (v.length > MAX_SHARED) return
        val o: JSONObject
        synchronized(this) {
            val a = raw(ctx); o = items(a).firstOrNull { !it.optBoolean("pending") && it.optString("sid") == m.optString("sid") && f.id in members(it) } ?: return
            if (!newer(t, o.optLong("sharedAt"), System.currentTimeMillis())) return
            file(ctx, o.getString("id"), "shared").writeText(v); o.put("sharedAt", t); store(ctx, a)
        }
        runCatching { onShared?.invoke(o.getString("id"), v) }
        if (o.optString("from") == "나") push(ctx.applicationContext, o, v, t, skip = f.id)
    }

    /** 받은 값이 내 것보다 새것인가(앞날 시각으로 보내 영영 이기는 것은 막는다: 10분 넘게 앞서면 버림) */
    internal fun newer(theirs: Long, mine: Long, now: Long): Boolean = theirs > mine && theirs <= now + 600_000

    /** 친구가 [받기]를 눌렀다 → 지금 함께 쓰는 값을 보내 준다 */
    fun onJoin(ctx: Context, f: Friends.Friend, m: JSONObject) {
        val o = items(raw(ctx)).firstOrNull { !it.optBoolean("pending") && it.optString("sid") == m.optString("sid") && f.id in members(it) } ?: return
        val v = shared(ctx, o.getString("id")); if (v.isEmpty()) return
        runCatching { Friends.send(ctx, f, "miniapp_data", JSONObject().put("sid", o.optString("sid")).put("data", v).put("t", o.optLong("sharedAt"))) }
    }
}
