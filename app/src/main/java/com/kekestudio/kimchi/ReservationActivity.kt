package com.kekestudio.kimchi

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.widget.*

class ReservationActivity : Activity() {
    private lateinit var rows: LinearLayout
    private val prefs by lazy { getSharedPreferences("kimchi_prefs", MODE_PRIVATE) }
    private val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "reserve_campaigns") runOnUiThread { render() }
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        title = "예약 관리"
        rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 48, 32, 40) }
        setContentView(ScrollView(this).apply { addView(rows) })
    }
    override fun onStart() { super.onStart(); Thread { runCatching { ReserveCampaign.recover(applicationContext) } }.start(); render(); prefs.registerOnSharedPreferenceChangeListener(listener) }
    override fun onStop() { prefs.unregisterOnSharedPreferenceChangeListener(listener); super.onStop() }
    private fun label(s: String, size: Float) { rows.addView(TextView(this).apply { text = s; textSize = size; setPadding(0, 16, 0, 8) }) }
    private fun render() {
        rows.removeAllViews()
        label("예약 관리", 24f)
        val all = ReserveCampaign.all(this)
        if (all.isEmpty()) label("채팅에서 문자 예약을 맡기면 이곳에서 이어갈 수 있어요.", 16f)
        for (c in all.asReversed()) {
            label(c.optString("goal"), 19f)
            val places = c.getJSONArray("places")
            for (i in 0 until places.length()) {
                val p = places.getJSONObject(i)
                val n = p.optString("number")
                label(p.optString("name") + " · " + p.optString("status"), 17f)
                for ((field, name) in listOf("outgoing" to "최근 요청", "reply" to "가게 답장")) {
                    if (p.optString(field).isNotBlank()) label("$name · " + p.optString(field), 15f)
                }
                if (ReserveCampaign.closed(p)) continue
                val fresh = p.optBoolean("replyFresh")
                val pending = p.optString("pending")
                val options = mutableListOf("상태 조회")
                if (p.optString("status") == "발송 전") options.add("문의")
                options.addAll(listOf("변경", "취소").filter { it != pending || fresh })
                if (fresh && pending in listOf("", "문의") && !p.optBoolean("winner") && p.optString("status") != "확정") options.add("확정")
                if (fresh && pending !in listOf("", "문의")) { options.add("조건 승인"); if (!p.optBoolean("needsApproval") && pending in listOf("확정","변경","취소")) options.add("회신 확인") }
                options.add("관리 종료")
                rows.addView(Button(this).apply { text = "예약 요청 관리"; setOnClickListener {
                    AlertDialog.Builder(this@ReservationActivity).setTitle(p.optString("name"))
                        .setItems(options.toTypedArray()) { _, index ->
                            val action = options[index]
                            val edit = EditText(this@ReservationActivity).apply { hint = "변경할 날짜·시간·인원" }
                            val msg = if (action == "관리 종료") "이 기기에서 관리만 종료할까요? 가게의 예약은 유지됩니다.\n" else if (action == "회신 확인") "가게가 요청을 처리했다는 답장인가요?\n" else "이 가게에 '$action' 요청 문자를 보낼까요?\n"
                            AlertDialog.Builder(this@ReservationActivity).setTitle(action)
                                .setMessage(msg + listOf(p.optString("reply"), p.optString("quoteText").takeIf { p.optBoolean("needsApproval") }.orEmpty()).filter(String::isNotBlank).distinct().joinToString("\n")).apply { if (action == "변경") setView(edit) }
                                .setNegativeButton("닫기", null).setPositiveButton(if (action == "관리 종료") "관리 종료" else if (action == "회신 확인") "처리 완료 확인" else "문자 보내기") { _, _ ->
                                    val result = ReserveCampaign.act(this@ReservationActivity, c.getString("id"), n,
                                        p.optInt("rev"), action, edit.text.toString())
                                    Toast.makeText(this@ReservationActivity, result, Toast.LENGTH_LONG).show(); render()
                                }.show()
                        }.show()
                } })
            }
        }
    }
}
