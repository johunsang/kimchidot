package com.kekestudio.kimchi.cards

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import com.kekestudio.kimchi.Ui
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import org.json.JSONArray
import org.json.JSONObject

/**
 * 카드 `route`(도구 route_find): 대중교통 경로 후보 2~3개(빠른 순) → 고른 경로의 지도(경로선·환승 지점)와 단계별 안내.
 * 단계: 🚶 어디까지 몇 분 → 🚇 몇 호선 ○○역 승차(방면·빠른환승·다음 차 몇 분 뒤) → 몇 개 역 → ○○역 하차(내리는 문) → … → 🏁 도착.
 * '지도 크게 보기'는 같은 경로 지도를 화면 가득 띄우고, '카카오맵'은 그 앱이 깔려 있을 때만 앱으로 연다(브라우저로 넘기지 않는다).
 */
class RouteCard(private val h: CardHost) : CardRenderer {
    override val type = "route"

    override fun render(a: JSONObject): View = with(h.act) {
        val routes = a.optJSONArray("routes") ?: JSONArray()
        // 경로 자료 없이 출발·도착만 있으면(길찾기 '버튼' propose_action type=route) 빈 카드 대신 지도 길찾기 버튼으로
        if (routes.length() == 0) return@with Ui.hbox(this).apply {
            background = round(c(R.color.card), dp(20).toFloat()); setPadding(dp(14), dp(14), dp(14), dp(14))
            addView(text("🧭", 20f), lp(WRAP, WRAP).apply { marginEnd = dp(10) })
            addView(text(com.kekestudio.kimchi.Actions.title(a, this@with), 16f, c(R.color.ink), true), lp(0, WRAP, 1f))
            // 길찾기 단추: 브라우저를 열지 않고 대화에서 길을 찾아 경로 카드로 답한다
            setOnClickListener { h.send((a.optString("from").takeIf { it.isNotBlank() }?.let { "‘$it’에서 " } ?: "") + "‘${a.optString("to")}’까지 가는 길 알려줘") }
        }
        val card = Ui.vbox(this).apply {
            background = round(c(R.color.card), dp(20).toFloat()); setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        card.addView(text("🧭 " + a.optString("title"), 16f, c(R.color.ink), true))
        a.optString("subtitle").takeIf { it.isNotBlank() }?.let { card.addView(text(it, 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { bottomMargin = dp(6) }) }
        val chips = Ui.hbox(this)
        val body = Ui.vbox(this)
        fun show(sel: Int) {
            a.put("sel", sel)
            for (i in 0 until chips.childCount) (chips.getChildAt(i) as? android.widget.TextView)?.apply {
                val on = i == sel
                background = round(if (on) c(R.color.brand) else c(R.color.bg), dp(16).toFloat(), if (on) 0 else c(R.color.line), if (on) 0 else dp(1))
                setTextColor(if (on) Color.WHITE else c(R.color.ink))
            }
            body.removeAllViews()
            routes.optJSONObject(sel)?.let { renderRoute(body, a, it) }
        }
        for (i in 0 until routes.length()) {
            val r = routes.getJSONObject(i)
            val label = listOfNotNull(r.optString("label").takeIf { it.isNotBlank() }?.let { com.kekestudio.kimchi.tools.Words.t(it) }, tr(R.string.c_min, r.optInt("min")), tr(R.string.c_rt_transfers, r.optInt("transfers")), r.optString("fare").takeIf { it.isNotBlank() }?.let { com.kekestudio.kimchi.tools.Words.t(it) }).joinToString(" · ")
            chips.addView(text(label, 13f, c(R.color.ink), true).apply {
                setPadding(dp(12), dp(8), dp(12), dp(8)); minHeight = dp(40); gravity = Gravity.CENTER_VERTICAL
                setOnClickListener { show(i) }
            }, lp(WRAP, WRAP).apply { marginEnd = dp(6) })
        }
        if (routes.length() > 1) card.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) }, lp(MATCH, WRAP).apply { bottomMargin = dp(8) })
        card.addView(body, lp(MATCH, WRAP))
        show(a.optInt("sel", 0).coerceIn(0, (routes.length() - 1).coerceAtLeast(0)))
        card
    }

    private fun renderRoute(body: LinearLayout, a: JSONObject, r: JSONObject) = with(h.act) {
        val steps = r.optJSONArray("steps") ?: JSONArray()
        // 한눈 요약: 걸리는 시간·도착 시각·도보·탈것
        val top = Ui.hbox(this)
        top.addView(text(tr(R.string.c_min, r.optInt("min")), 24f, c(R.color.ink), true), lp(WRAP, WRAP).apply { marginEnd = dp(8) })
        top.addView(Ui.vbox(this).apply {
            addView(text(tr(R.string.c_rt_arrive, r.optString("arrive"), r.optInt("walk"), com.kekestudio.kimchi.tools.Words.t(r.optString("fare"))), 13f, c(R.color.ink), true))
            addView(text(com.kekestudio.kimchi.tools.Words.t(r.optString("summary")), 12f, c(R.color.sub)))
        }, lp(0, WRAP, 1f))
        body.addView(top, lp(MATCH, WRAP).apply { bottomMargin = dp(8) })
        // 지도: 출발(S) → 승차·하차 → 도착(E) 경로선
        val naver = a.optString("naver")
        body.addView(MapCard(h).mapFrame(r.optJSONArray("pts") ?: JSONArray(), naver, path = true, height = 210), lp(MATCH, dp(210)))
        val btns = Ui.hbox(this).apply { setPadding(0, dp(8), 0, dp(4)) }
        // 크게 보기는 같은 경로 지도를 화면 가득(브라우저를 열지 않는다). 카카오맵은 그 앱이 깔려 있을 때만 앱으로 연다
        btns.addView(pill(tr(R.string.c_rt_map), c(R.color.bg), c(R.color.ink)) { MapCard(h).bigMap(r.optJSONArray("pts") ?: JSONArray(), naver, path = true) }.apply { textSize = 13f; minHeight = dp(40) }, lp(0, WRAP, 1f).apply { marginEnd = dp(6) })
        a.optString("kakao").takeIf { it.isNotBlank() && runCatching { packageManager.getPackageInfo("net.daum.android.map", 0) }.isSuccess }?.let { k ->
            btns.addView(pill(tr(R.string.c_ml_kakao), c(R.color.bg), c(R.color.ink)) {
                runCatching { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(k)).setPackage("net.daum.android.map")) }
            }.apply { textSize = 13f; minHeight = dp(40) }, lp(WRAP, WRAP))
        }
        body.addView(btns, lp(MATCH, WRAP))
        // 단계
        body.addView(stepRow("🟢", "#333333", tr(R.string.c_rt_start, r.optString("start")), r.optString("start_time"), "", ""))
        for (i in 0 until steps.length()) {
            val s = steps.getJSONObject(i)
            val color = (r.optJSONArray("colors")?.optString(i)).orEmpty().ifBlank { "#9AA0A6" }
            body.addView(stepRow(icon(s), color, title(s), "${s.optString("depart")}\n→${s.optString("arrive")}", sub(s), s.optString("eta")))
        }
        body.addView(stepRow("🏁", "#333333", tr(R.string.c_rt_end, r.optString("end")), r.optString("arrive"), "", ""))
    }

    private fun icon(s: JSONObject) = when (s.optString("kind")) { "walk" -> "🚶"; "bus" -> "🚌"; "subway" -> "🚇"; else -> "🚆" }

    private fun title(s: JSONObject): String = with(h.act) { when (s.optString("kind")) {
        "walk" -> (if (s.optString("from").contains("출구")) "${s.optString("from")} → " else "") + tr(R.string.c_rt_walk, s.optString("to").ifBlank { tr(R.string.c_rt_next_place) }, s.optInt("min")) + s.optString("dist").let { if (it.isNotBlank()) " · $it" else "" }
        "bus" -> tr(R.string.c_rt_bus, com.kekestudio.kimchi.tools.Words.t(s.optString("line")), s.optString("from"), s.optInt("stops"), s.optString("to"))
        else -> tr(R.string.c_rt_train, com.kekestudio.kimchi.tools.Words.t(s.optString("line")) + if (s.optBoolean("express")) tr(R.string.c_rt_express) else "", s.optString("from"), s.optInt("stops"), s.optString("to"))
    } }

    private fun sub(s: JSONObject): String = with(h.act) { listOfNotNull(
        s.optString("dir").takeIf { it.isNotBlank() }?.let { com.kekestudio.kimchi.tools.Words.t(it) },
        s.optString("head").takeIf { it.isNotBlank() }?.let { com.kekestudio.kimchi.tools.Words.head(it) },
        s.optString("fast").takeIf { it.isNotBlank() }?.replace(":", "")?.let { com.kekestudio.kimchi.tools.Words.t(it) },
        s.optString("door").takeIf { it.isNotBlank() }?.let { tr(R.string.c_rt_door, com.kekestudio.kimchi.tools.Words.t(it)) },
        (s.optJSONArray("buses")?.let { b -> (0 until b.length()).drop(1).map { b.optString(it) } }?.joinToString(" · "))?.takeIf { it.isNotBlank() }?.let { tr(R.string.c_rt_next, com.kekestudio.kimchi.tools.Words.t(it)) },
        tr(R.string.c_rt_ride, s.optInt("min")).takeIf { s.optString("kind") != "walk" && s.optInt("min") > 0 },
    ).joinToString(" · ") }

    private fun stepRow(icon: String, color: String, title: String, time: String, sub: String, eta: String): View = with(h.act) {
        val row = Ui.hbox(this).apply { gravity = Gravity.TOP; setPadding(0, dp(8), 0, dp(2)) }
        val col = runCatching { Color.parseColor(color) }.getOrDefault(Color.GRAY)
        row.addView(text(icon, 15f, c(R.color.ink)).apply { gravity = Gravity.CENTER; background = round(c(R.color.bg), dp(15).toFloat(), col, dp(2)) },
            lp(dp(30), dp(30)).apply { marginEnd = dp(8) })
        val mid = Ui.vbox(this)
        mid.addView(text(title, 14f, c(R.color.ink), true))
        if (sub.isNotBlank()) mid.addView(text(sub, 12f, c(R.color.sub)))
        row.addView(mid, lp(0, WRAP, 1f))
        val right = Ui.vbox(this).apply { gravity = Gravity.END }
        if (time.isNotBlank() && !time.startsWith("\n")) right.addView(text(time, 12f, c(R.color.sub), true).apply { gravity = Gravity.END })
        if (eta.isNotBlank()) right.addView(text(com.kekestudio.kimchi.tools.Words.t(eta), 11f, Color.WHITE, true).apply {
            background = round(c(R.color.brand), dp(8).toFloat()); setPadding(dp(6), dp(2), dp(6), dp(2)); maxWidth = dp(120)
        }, lp(WRAP, WRAP).apply { topMargin = dp(2) })
        row.addView(right, lp(WRAP, WRAP).apply { marginStart = dp(6) })
        row
    }
}
