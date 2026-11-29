package com.kekestudio.kimchi.tools.phone

import android.Manifest
import android.provider.CallLog
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.phone.PhoneHub
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.ToolText
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 도구 `call_log`: 통화 기록 읽기(놓친 전화·건 전화·받은 전화). 전화를 걸지는 않는다 */
class CallLogTool : AgentTool {
    override val name = "call_log"
    override fun schema(): JSONObject = fn(name,
        "통화 기록 읽기. kind=missed(놓친 전화)|incoming|outgoing|all, query 로 이름·번호 거르기, n 개(기본 15). '놓친 전화 있어?', '어제 누구랑 통화했지', '이 번호 언제 왔어'에 쓴다. " +
            "다시 걸기는 여기서 하지 않는다(사용자가 고르면 ai_call 카드나 전화 화면으로).",
        JSONObject().put("kind", s("missed | incoming | outgoing | all")).put("query", s("이름·번호 일부")).put("n", JSONObject().put("type", "integer")), emptyList())
    override fun label(a: JSONObject) = "📞 ${ToolText.t(R.string.t_lb_calllog)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        if (!PhoneHub.ensure(env.ctx, listOf(Manifest.permission.READ_CALL_LOG))) return "통화 기록 허락이 없음. 사용자에게 허락이 필요하다고 한 줄로 알릴 것"
        val kind = a.optString("kind", "all"); val q = a.optString("query").trim(); val n = a.optInt("n", 15).coerceIn(1, 60)
        val sel = when (kind) { "missed" -> "${CallLog.Calls.TYPE}=${CallLog.Calls.MISSED_TYPE}"; "incoming" -> "${CallLog.Calls.TYPE}=${CallLog.Calls.INCOMING_TYPE}"
            "outgoing" -> "${CallLog.Calls.TYPE}=${CallLog.Calls.OUTGOING_TYPE}"; else -> null }
        val rows = ArrayList<Row>()
        runCatching {
            env.ctx.contentResolver.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
                sel, null, CallLog.Calls.DATE + " DESC")?.use { c ->
                while (c.moveToNext() && rows.size < 400) rows.add(Row(c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getInt(2), c.getLong(3), c.getLong(4)))
            }
        }.onFailure { return "통화 기록을 읽지 못함: ${it.message}" }
        return format(rows.filter { q.isEmpty() || it.name.contains(q, true) || it.number.filter { ch -> ch.isDigit() }.contains(q.filter { ch -> ch.isDigit() }.ifEmpty { "\u0000" }) }.take(n))
    }

    data class Row(val number: String, val name: String, val type: Int, val at: Long, val sec: Long)
    companion object {
        private val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.KOREA)
        fun kindWord(t: Int) = when (t) { CallLog.Calls.MISSED_TYPE -> "놓침"; CallLog.Calls.INCOMING_TYPE -> "받음"; CallLog.Calls.OUTGOING_TYPE -> "걺"; CallLog.Calls.REJECTED_TYPE -> "거절"; else -> "기타" }
        fun format(rows: List<Row>): String = if (rows.isEmpty()) "(해당하는 통화 기록 없음)" else rows.joinToString("\n") { r ->
            "${fmt.format(Date(r.at))} · ${kindWord(r.type)} · ${r.name.ifEmpty { "모르는 번호" }} ${r.number}" + if (r.sec > 0) " · ${r.sec / 60}분 ${r.sec % 60}초" else ""
        }
    }
}
