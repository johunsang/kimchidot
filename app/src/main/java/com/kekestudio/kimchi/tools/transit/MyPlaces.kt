package com.kekestudio.kimchi.tools.transit

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.app.Activity
import android.content.Context
import android.widget.EditText
import android.widget.Toast
import com.kekestudio.kimchi.tr
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 내 집·내 회사: 이름·위도·경도를 폰 안(kimchi_prefs)에만 둔다. 보고·캡처에 실제 주소를 남기지 않는다.
 * 말("우리 집은 ○○", "회사는 ○○")은 route_find action=save_place 로, 화면은 ⋯ 메뉴 '집·회사'로 저장·수정한다.
 */
object MyPlaces {
    private const val KEY = "my_places"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    private fun all(ctx: Context) = runCatching { JSONObject(sp(ctx).getString(KEY, "{}")) }.getOrDefault(JSONObject())

    val KEYS = listOf("home", "work")
    fun label(key: String) = if (key == "home") "집" else "회사"
    /** 화면에 보이는 이름(고른 앱 언어). 저장값·AI 글은 label */
    fun shown(key: String) = ToolText.tn(if (key == "home") R.string.t_mp_home else R.string.t_mp_work) ?: label(key)
    fun icon(key: String) = if (key == "home") "🏠" else "🏢"

    /** "집에 가는 길" → home, "회사까지" → work. 장소 이름 안의 '집'(집합건물 등)은 빼려고 말머리·조사로 본다 */
    fun keyOf(text: String): String? {
        val t = text.replace(" ", "")
        if (Regex("^(우리|내)?(집|자택|home)(으로|에|까지|에서|가는|으로가는|길)?").containsMatchIn(t) && !Regex("^집[합중단계]").containsMatchIn(t)) return "home"
        if (Regex("퇴근").containsMatchIn(t)) return "home"
        if (Regex("^(우리|내)?(회사|직장|사무실|work|office)|출근").containsMatchIn(t)) return "work"
        return null
    }

    /** 출발지가 비었거나 '내 위치·여기·현재' */
    fun isHere(text: String) = text.isBlank() || Regex("^(내\\s*위치|여기|현재\\s*위치|지금\\s*위치|현위치|here)$").matches(text.trim())

    fun get(ctx: Context, key: String): RoutePlan.Place? = all(ctx).optJSONObject(key)?.let {
        RoutePlan.Place(it.optString("name"), it.optDouble("lat", 0.0), it.optDouble("lng", 0.0))
    }?.takeIf { it.name.isNotBlank() }

    fun save(ctx: Context, key: String, p: RoutePlan.Place) {
        val a = all(ctx).put(key, JSONObject().put("name", p.name).put("lat", p.lat).put("lng", p.lng).put("saved", System.currentTimeMillis()))
        sp(ctx).edit().putString(KEY, a.toString()).apply()
    }

    fun remove(ctx: Context, key: String) { val a = all(ctx); a.remove(key); sp(ctx).edit().putString(KEY, a.toString()).apply() }

    /** 이름·주소 → 위치(OpenStreetMap 공개 검색). 못 찾으면 null */
    fun geocode(q: String, near: RoutePlan.Place? = null): RoutePlan.Place? = runCatching {
        val box = near?.let { "&viewbox=${it.lng - 0.15},${it.lat + 0.12},${it.lng + 0.15},${it.lat - 0.12}&bounded=1" } ?: ""
        val u = "https://nominatim.openstreetmap.org/search?format=json&limit=1&countrycodes=kr&accept-language=ko$box&q=" + URLEncoder.encode(q, "UTF-8")
        val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
        c.setRequestProperty("User-Agent", "Kimchi-Android/0.2"); c.connectTimeout = 8000; c.readTimeout = 8000
        val a = org.json.JSONArray(c.inputStream.bufferedReader().readText())
        a.optJSONObject(0)?.let { RoutePlan.Place(q, it.getString("lat").toDouble(), it.getString("lon").toDouble()) }
    }.getOrNull()

    /** 찾아 둔 위치(역·정류장 이름 → 좌표). 폰 안에만 둔다 */
    fun savedGeo(ctx: Context, q: String): RoutePlan.Place? = runCatching {
        JSONObject(ctx.getSharedPreferences("kimchi_geo", Context.MODE_PRIVATE).getString("g", "{}")!!).optJSONArray(q)?.let { RoutePlan.Place(q, it.getDouble(0), it.getDouble(1)) } }.getOrNull()
    @Synchronized fun saveGeo(ctx: Context, q: String, p: RoutePlan.Place) { runCatching {
        val sp = ctx.getSharedPreferences("kimchi_geo", Context.MODE_PRIVATE); val o = JSONObject(sp.getString("g", "{}")!!)
        if (o.length() > 600) o.keys().asSequence().toList().take(200).forEach { o.remove(it) }
        o.put(q, org.json.JSONArray().put(p.lat).put(p.lng)); sp.edit().putString("g", o.toString()).apply() } }

    /** ⋯ 메뉴 '집·회사': 두 줄을 보여 주고 눌러서 고친다 */
    fun dialog(act: Activity) {
        val names = KEYS.map { k -> "${icon(k)}  ${shown(k)} · ${get(act, k)?.name ?: act.tr(R.string.t_mp_none)}" }.toTypedArray()
        androidx.appcompat.app.AlertDialog.Builder(act).setTitle("🏠 " + act.tr(R.string.t_lb_069))
            .setItems(names) { _, i -> edit(act, KEYS[i]) }
            .setNegativeButton(act.tr(R.string.t_mp_close), null).show()
    }

    private fun edit(act: Activity, key: String) {
        val input = EditText(act).apply { hint = act.tr(R.string.t_mp_hint); setText(get(act, key)?.name ?: ""); setSingleLine() }
        val box = android.widget.FrameLayout(act).apply { val p = (20 * act.resources.displayMetrics.density).toInt(); setPadding(p, p / 2, p, 0); addView(input) }
        androidx.appcompat.app.AlertDialog.Builder(act).setTitle("${icon(key)} ${shown(key)}").setView(box)
            .setPositiveButton(act.tr(R.string.t_lb_135)) { _, _ ->
                val q = input.text.toString().trim(); if (q.isEmpty()) return@setPositiveButton
                Thread {
                    val p = geocode(q)
                    act.runOnUiThread {
                        if (p == null) Toast.makeText(act, act.tr(R.string.t_mp_not_found), Toast.LENGTH_LONG).show()
                        else { save(act, key, p.copy(name = q)); Toast.makeText(act, act.tr(R.string.t_mp_saved, shown(key)), Toast.LENGTH_SHORT).show() }
                    }
                }.start()
            }
            .setNeutralButton(act.tr(R.string.t_mp_here)) { _, _ ->
                Thread {
                    val ll = com.kekestudio.kimchi.Device.location(act)
                    act.runOnUiThread {
                        if (ll == null) Toast.makeText(act, act.tr(R.string.t_mp_no_loc), Toast.LENGTH_LONG).show()
                        else { save(act, key, RoutePlan.Place(label(key), ll.first, ll.second)); Toast.makeText(act, act.tr(R.string.t_mp_set_here, shown(key)), Toast.LENGTH_SHORT).show() }
                    }
                }.start()
            }
            .setNegativeButton(act.tr(if (get(act, key) != null) R.string.t_lb_028 else R.string.t_mp_cancel)) { _, _ -> if (get(act, key) != null) remove(act, key) }
            .show()
    }
}
