package com.kekestudio.kimchi.tools.ledger

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.net.Uri
import com.kekestudio.kimchi.Sms
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 도구 `spending`: 받은 카드·은행 승인 문자로 가계부(폰 안에서만 읽고 요약) */
class SpendingTool : AgentTool {
    override val name = "spending"
    override fun schema(): JSONObject = fn(name,
        "💳 결제 문자 가계부: 받은 카드·은행 승인 문자를 읽어 달(month)별 합계·카테고리(배달·카페·편의점·교통·마트·쇼핑·식비·구독·통신·의료·기타)·카드별·많이 쓴 곳과 최근 결제 목록. " +
            "'이번 달 배달비 얼마?'는 category=배달, '스벅에 얼마 썼어?'는 query=스타벅스. 결과는 show_info 카드로",
        JSONObject().put("month", s("yyyy-MM (비우면 이번 달)")).put("category", s("카테고리(비우면 전부)")).put("query", s("가게·카드 이름 글자")),
        emptyList())
    override fun label(a: JSONObject) = "💳 ${ToolText.t(R.string.t_lb_010)} ${a.optString("month")} ${a.optString("category")}".trim()

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        if (!Sms.canRead(ctx)) return "문자 읽기 권한이 없음. 사용자에게 설정에서 허용해 달라고 말할 것"
        val month = a.optString("month").ifBlank { SimpleDateFormat("yyyy-MM", Locale.KOREA).format(Date()) }
        val start = runCatching { SimpleDateFormat("yyyy-MM", Locale.KOREA).parse(month)!!.time }.getOrNull() ?: return "month 는 yyyy-MM"
        val end = Calendar.getInstance().apply { timeInMillis = start; add(Calendar.MONTH, 1) }.timeInMillis
        val list = ArrayList<Pay>(); val seen = HashSet<String>()
        ctx.contentResolver.query(Uri.parse("content://sms/inbox"), arrayOf("body", "date"), "date >= ? AND date < ?",
            arrayOf(start.toString(), end.toString()), "date DESC")?.use { c ->
            while (c.moveToNext() && list.size < 1000) {
                val body = c.getString(0) ?: continue
                val p = PayParser.parse(body) ?: continue
                // 같은 승인 문자가 두 번 온 경우(카드사+간편결제) 겹치지 않게
                if (!seen.add("${p.card}|${p.amount}|${p.time.ifEmpty { c.getLong(1).toString() }}")) continue
                list.add(p)
            }
        }
        val cat = a.optString("category").trim(); val q = a.optString("query").trim()
        val picked = list.filter { (cat.isEmpty() || it.category.contains(cat) || cat.contains(it.category)) &&
            (q.isEmpty() || it.merchant.contains(q, true) || it.card.contains(q, true)) }
        val head = "$month${if (cat.isNotEmpty()) " · $cat" else ""}${if (q.isNotEmpty()) " · $q" else ""} (승인 문자 ${list.size}건 중 ${picked.size}건)\n"
        if (picked.isEmpty()) return head + "(해당 결제 문자 없음 — 카드 승인 문자를 받는 폰에서만 집계돼요)"
        return head + PayParser.summarize(picked) + "\n최근:\n" +
            picked.take(10).joinToString("\n") { "${it.time} ${it.card} ${it.merchant} ${PayParser.won(it.amount)}${if (it.kind == "취소") " (취소)" else ""}" }
    }
}
