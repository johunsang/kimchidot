package com.kekestudio.kimchi.cards

import android.view.Gravity
import android.view.View
import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import org.json.JSONObject

/** 대화 속 '연결된 앱 및 서비스' 카드: 행마다 아이콘·이름·[연결하기]/연결됨, 위에 더보기(🔗 연결 전체) */
class ConnectCard(private val h: CardHost) : CardRenderer {
    override val type = "connect"
    override fun render(a: JSONObject): View = with(h.act) {
        val card = Ui.vbox(this).apply { background = round(c(R.color.card), dp(20).toFloat()); setPadding(dp(6), dp(6), dp(6), dp(6)) }
        val head = Ui.hbox(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(10), dp(10), dp(8)) }
        head.addView(text("🔌  " + tr(R.string.m_conn_title), 17f, c(R.color.ink), true), lp(0, WRAP, 1f))
        head.addView(text(tr(R.string.m_conn_more), 15f, c(R.color.sub)).apply { setPadding(dp(10), dp(6), dp(4), dp(6)); setOnClickListener { Browser.onConnections?.invoke() } })
        card.addView(head, lp(MATCH, WRAP))
        val rows = a.optJSONArray("rows") ?: org.json.JSONArray()
        for (i in 0 until rows.length()) {
            val o = rows.getJSONObject(i); val name = o.optString("name"); val url = o.optString("url")
            val read = o.optJSONObject("read")
            val service = GoogleWorkspace.named(name)
            val on = service?.linked(this) ?: (Browser.isConnected?.invoke(name) == true)
            val r = Ui.hbox(this).apply {
                gravity = Gravity.CENTER_VERTICAL; background = round(c(R.color.bg), dp(16).toFloat()); setPadding(dp(14), dp(14), dp(14), dp(14))
                setOnClickListener {
                    if (service != null && read != null) h.readWorkspace(service, read.optString("query"), read.optInt("days", 7))
                    else if (on) Browser.onConnections?.invoke() else Browser.onConnect?.invoke(name, url)
                }
            }
            r.addView(text(o.optString("icon", "🔗"), 22f), lp(dp(36), WRAP))
            r.addView(text(o.optString("label", name), 17f, c(R.color.ink), true), lp(0, WRAP, 1f))
            r.addView(text(tr(if (on && read != null) R.string.workspace_show_results else if (on) R.string.m_on else R.string.m_conn_do), 16f, c(if (on) R.color.ok else R.color.brand), true))
            card.addView(r, lp(MATCH, WRAP).apply { topMargin = dp(4) })
        }
        card
    }
}
