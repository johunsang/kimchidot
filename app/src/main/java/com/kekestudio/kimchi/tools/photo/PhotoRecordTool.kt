package com.kekestudio.kimchi.tools.photo

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.PhotoParse
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

/** 도구 `photo_record`: 사진에서 읽은 글자로 영수증→가계부, 명함→연락처, 서류→할 일·일정 확인 카드를 만든다 */
class PhotoRecordTool : AgentTool {
    override val name = "photo_record"
    override fun schema(): JSONObject = fn(name,
        "📸 사진 한 장으로 처리: photo_look 으로 본 사진의 글자를 줄 바꿈 그대로 text 에 넣으면 정리해서 확인 카드를 만든다. " +
            "kind=receipt(영수증→🧾 가계부 카드) | card(명함→👤 연락처 저장 카드) | doc(안내문·공문·청구서·가정통신문→📅 일정·✅ 할 일 카드). " +
            "저장·등록은 사용자가 카드를 눌러야 된다. 읽은 값이 틀렸으면 fix 에 바로잡을 값(JSON: store,total,date,name,company,mobile …)",
        JSONObject().put("kind", JSONObject().put("type", "string").put("enum", JSONArray(listOf("receipt", "card", "doc"))))
            .put("text", s("사진 속 글자 그대로(줄 바꿈 유지)")).put("fix", s("선택: 바로잡을 값 JSON")),
        listOf("kind", "text"))
    override fun label(a: JSONObject) = when (a.optString("kind")) { "receipt" -> "🧾 ${ToolText.t(R.string.t_lb_144)}"; "card" -> "👤 ${ToolText.t(R.string.t_lb_145)}"; else -> "📄 ${ToolText.t(R.string.t_lb_146)}" }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val text = a.optString("text"); if (text.isBlank()) return "글자가 없음. photo_look 으로 사진을 먼저 본다"
        val fix = runCatching { JSONObject(a.optString("fix").ifBlank { "{}" }) }.getOrDefault(JSONObject())
        fun JSONObject.fixed(): JSONObject { fix.keys().forEach { k -> if (fix.optString(k).isNotBlank()) put(k, fix.get(k)) }; return this }
        val cards = cardsFor(a.optString("kind"), text, System.currentTimeMillis()).map { it.fixed() }
        if (cards.isEmpty()) return "정리할 날짜·일정을 못 찾았음. 내용을 요약해 show_info 로 보여 줄 것"
        val room = (3 - env.cards.length()).coerceAtLeast(0)
        cards.take(room).forEach { env.cards.put(it) }
        return "확인 카드 ${cards.take(room).size}개를 만들었음(사용자가 눌러야 저장됨): " + cards.joinToString(" / ") { c -> c.toString().take(160) } +
            if (room < cards.size) " · 카드는 3개까지라 ${cards.size - room}개는 답에 글로 적을 것" else ""
    }

    companion object {
        private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA)

        /** 순수: 종류별 카드 만들기(단위 테스트 대상) */
        fun cardsFor(kind: String, text: String, now: Long): List<JSONObject> = when (kind) {
            "receipt" -> PhotoParse.receipt(text).let { r ->
                listOf(JSONObject().put("type", "ledger").put("confirm", true).put("store", r.store).put("date", r.date)
                    .put("total", r.total).put("items", r.items.take(6).joinToString(", ") { "${it.first} %,d".format(it.second) }))
            }
            "card" -> PhotoParse.card(text).let { c ->
                listOf(JSONObject().put("type", "contact").put("confirm", true).put("name", c.name).put("company", c.company).put("title", c.title)
                    .put("mobile", c.mobile).put("tel", c.tel).put("email", c.email).put("address", c.address))
            }
            else -> PhotoParse.doc(text, now).map { d ->
                if (d.kind == "calendar") {
                    val start = "${d.date} ${d.time}"
                    val end = runCatching { fmt.format(fmt.parse(start)!!.time + 3_600_000) }.getOrDefault("")
                    JSONObject().put("type", "calendar").put("confirm", true).put("title", d.text).put("start", start).put("end", end)
                } else JSONObject().put("type", "task").put("confirm", true).put("text", "${d.text} (${d.date.substring(5).replace('-', '/')}까지)").put("due", d.date)
            }
        }
    }
}
