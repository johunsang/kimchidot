package com.kekestudio.kimchi.tools.ledger

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.life.LifeStore
import com.kekestudio.kimchi.tools.life.SmsScan
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 장부 계산(단위 테스트용) */
object Ledger {
    fun matches(e: JSONObject, q: String) = q.isBlank() || q.split(Regex("\\s+")).all { w ->
        listOf("person", "kind", "note", "date").any { e.optString(it).contains(w) }
    }
    fun summary(list: List<JSONObject>): String {
        val give = list.filter { it.optString("dir") != "받음" }.sumOf { it.optInt("amount") }
        val got = list.filter { it.optString("dir") == "받음" }.sumOf { it.optInt("amount") }
        return "낸 돈 합계 ${"%,d".format(give)}원 · 받은 돈 합계 ${"%,d".format(got)}원 · ${list.size}건"
    }
    /** "10만원", "100,000", "5만" → 원 */
    fun amount(s: String): Int {
        val t = s.replace(",", "").replace(" ", "")
        Regex("(\\d+(?:\\.\\d+)?)만").find(t)?.let { return (it.groupValues[1].toDouble() * 10000).toInt() }
        return Regex("\\d+").find(t)?.value?.toIntOrNull() ?: 0
    }
}

/** 도구 `event_ledger`: 청첩장·부고 문자 인식 → 일정, 축의금·조의금 장부(폰 안에만) */
class EventLedgerTool : AgentTool {
    override val name = "event_ledger"
    override fun schema(): JSONObject = fn(name,
        "경조사 장부. action: scan(최근 문자에서 청첩장·부고·돌잔치를 찾아 종류·누구·날짜·시간·장소·발인·계좌를 뽑음 → 일정은 propose_action calendar 카드) | add(person,kind,amount,dir=냄|받음,date,note 기록) | list(query 로 사람·종류 찾기, 합계 포함: '민수 결혼식 얼마 냈지?') | delete(id). 돈 보내기는 하지 않는다",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("scan", "add", "list", "delete"))))
            .put("days", JSONObject().put("type", "integer").put("description", "scan: 며칠 전 문자까지(기본 60)"))
            .put("person", s("누구(예: 김민수)")).put("kind", s("결혼|부고|돌잔치|생일|기타"))
            .put("amount", s("금액(예: 10만원)")).put("dir", JSONObject().put("type", "string").put("enum", JSONArray(listOf("냄", "받음"))))
            .put("date", s("yyyy-MM-dd")).put("note", s("메모(예: 회사 동기, 화환)")).put("query", s("찾을 이름·종류")).put("id", s("지울 기록 id")),
        listOf("action"))
    override fun label(a: JSONObject) = "💌 ${ToolText.t(R.string.t_lb_011)} · ${a.optString("action")} ${a.optString("person")}".trim()

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        val book = LifeStore.list(ctx, "ledger")
        return when (a.optString("action")) {
            "scan" -> {
                if (!SmsScan.canRead(ctx)) return "문자 읽기 권한이 없음. 설정에서 허용해 달라고 안내"
                val found = SmsScan.find(ctx, Regex("청첩|결혼|웨딩|부고|별세|장례|발인|빈소|돌잔치|첫돌|소천|영면"), a.optInt("days", 60).coerceIn(1, 365), 40)
                val out = JSONArray()
                found.forEach { m ->
                    val rec = Instant.ofEpochMilli(m.date).atZone(ZoneId.systemDefault()).toLocalDate()
                    val inv = EventParse.parse(m.body, rec) ?: return@forEach
                    out.put(JSONObject().put("kind", inv.kind).put("who", inv.who).put("date", inv.date).put("time", inv.time)
                        .put("place", inv.place).put("until", inv.until).put("account", inv.account).put("received", rec.toString())
                        .put("past", inv.date.isNotEmpty() && LocalDate.parse(inv.date).isBefore(LocalDate.now())))
                }
                if (out.length() == 0) "최근 문자에 청첩장·부고가 없어요"
                else JSONObject().put("count", out.length()).put("events", out)
                    .put("note", "past=false 인 것만 일정 카드(propose_action calendar)로. 누가 보낸 건지 모르면 who 비워 둠. 계좌로 돈 보내기는 사용자가 직접").toString().take(5000)
            }
            "add" -> {
                val amt = Ledger.amount(a.optString("amount"))
                val person = a.optString("person").trim().ifEmpty { return "person(누구)이 필요해요" }
                val e = JSONObject().put("id", System.currentTimeMillis().toString()).put("person", person).put("kind", a.optString("kind", "기타"))
                    .put("amount", amt).put("dir", a.optString("dir", "냄")).put("date", a.optString("date").ifBlank { LocalDate.now().toString() }).put("note", a.optString("note"))
                book.add(e); LifeStore.save(ctx, "ledger", book)
                "기록했어요: ${e.optString("date")} $person ${e.optString("kind")} ${"%,d".format(amt)}원 ${e.optString("dir")}"
            }
            "list" -> {
                val q = a.optString("query").ifBlank { a.optString("person") }
                val hit = book.filter { Ledger.matches(it, q) }.sortedByDescending { it.optString("date") }
                if (hit.isEmpty()) "장부에 '${q}' 기록이 없어요"
                else hit.take(30).joinToString("\n") { "[${it.optString("id")}] ${it.optString("date")} ${it.optString("person")} ${it.optString("kind")} ${"%,d".format(it.optInt("amount"))}원 ${it.optString("dir")} ${it.optString("note")}".trim() } +
                    "\n" + Ledger.summary(hit)
            }
            "delete" -> {
                val ok = book.removeAll { it.optString("id") == a.optString("id") }; LifeStore.save(ctx, "ledger", book)
                if (ok) "지웠어요" else "그런 기록이 없어요"
            }
            else -> "action 은 scan|add|list|delete"
        }
    }
}
