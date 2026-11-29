package com.kekestudio.kimchi.tools.bills

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Schedules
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

/** 도구 `bills_subs`: 관리비·통신비·구독 결제 문자로 매달 나가는 돈 목록 + 결제 전날 알림 */
class BillsSubsTool : AgentTool {
    override val name = "bills_subs"
    override fun schema(): JSONObject = fn(name,
        "공과금·구독 관리: 결제·자동이체·고지 문자(폰 안에서만 읽음)로 매달 나가는 돈 목록. action: scan(문자를 읽어 목록 갱신·월 합계) | list(저장된 목록) | remind(merchant 비우면 전부: 다음 결제 전날 20시 알림) | add(merchant,amount,day 직접 추가) | remove(merchant). 해지·결제는 하지 않는다",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("scan", "list", "remind", "add", "remove"))))
            .put("merchant", s("서비스 이름(예: 넷플릭스)")).put("amount", JSONObject().put("type", "integer")).put("day", JSONObject().put("type", "integer").put("description", "매달 결제일"))
            .put("months", JSONObject().put("type", "integer").put("description", "scan: 몇 달 문자까지(기본 4)")),
        listOf("action"))
    override fun label(a: JSONObject) = "💳 ${ToolText.t(R.string.t_lb_095)} · ${a.optString("action")} ${a.optString("merchant")}".trim()

    private fun rowText(o: JSONObject, today: LocalDate) =
        "${o.optString("merchant")} · ${"%,d".format(o.optInt("amount"))}원 · 매달 ${o.optInt("day")}일(${o.optString("category")}) · 다음 ${BillParse.nextDue(o.optInt("day"), today)}"

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx; val today = LocalDate.now()
        val saved = LifeStore.list(ctx, "bills")
        return when (a.optString("action")) {
            "scan" -> {
                if (!SmsScan.canRead(ctx)) return "문자 읽기 권한이 없음. 설정에서 허용해 달라고 안내"
                val sms = SmsScan.find(ctx, Regex("승인|결제|자동이체|출금|청구|납부|고지|이용요금"), a.optInt("months", 4).coerceIn(1, 12) * 31, 300)
                val bills = sms.mapNotNull { BillParse.parse(it.body, Instant.ofEpochMilli(it.date).atZone(ZoneId.systemDefault()).toLocalDate()) }
                val rec = BillParse.recurring(bills)
                val manual = saved.filter { it.optBoolean("manual") }
                val merged = rec.map { JSONObject().put("merchant", it.merchant).put("amount", it.amount).put("category", it.category).put("day", it.day).put("months", it.months).put("last", it.last.toString()) } +
                    manual.filter { m -> rec.none { it.merchant == m.optString("merchant") } }
                LifeStore.save(ctx, "bills", merged)
                if (merged.isEmpty()) "결제 문자 ${sms.size}통에서 매달 나가는 돈을 못 찾았어요(카드 앱 알림만 쓰면 문자가 없을 수 있음)"
                else "결제 문자 ${sms.size}통 → 매달 나가는 돈 ${merged.size}건, 한 달 약 ${"%,d".format(merged.sumOf { it.optInt("amount") })}원:\n" +
                    merged.joinToString("\n") { rowText(it, today) } + "\n(금액은 마지막 문자 기준)"
            }
            "list" -> if (saved.isEmpty()) "아직 목록이 없어요. bills_subs(action=scan) 먼저"
                else saved.joinToString("\n") { rowText(it, today) } + "\n한 달 약 ${"%,d".format(saved.sumOf { it.optInt("amount") })}원"
            "add" -> {
                val m = a.optString("merchant").trim().ifEmpty { return "merchant 가 필요해요" }
                val day = a.optInt("day", 0).takeIf { it in 1..31 } ?: return "day(매달 결제일 1~31)가 필요해요"
                val l = saved.filterNot { it.optString("merchant") == m } + JSONObject().put("merchant", m).put("amount", a.optInt("amount")).put("category", "직접").put("day", day).put("manual", true)
                LifeStore.save(ctx, "bills", l); "추가했어요: $m 매달 ${day}일"
            }
            "remove" -> {
                val m = a.optString("merchant"); LifeStore.save(ctx, "bills", saved.filterNot { it.optString("merchant") == m })
                Schedules.all(ctx).filter { it.optString("prompt").startsWith("[결제 알림] $m ") }.forEach { Schedules.cancel(ctx, it.optString("id")) }
                "목록과 알림에서 뺐어요: $m"
            }
            "remind" -> {
                if (saved.isEmpty()) return "아직 목록이 없어요. bills_subs(action=scan) 먼저"
                val m = a.optString("merchant").trim()
                val pick = saved.filter { m.isEmpty() || it.optString("merchant") == m }.ifEmpty { return "목록에 '$m' 이 없어요" }
                pick.map { o ->
                    val name = o.optString("merchant")
                    Schedules.all(ctx).filter { it.optString("prompt").startsWith("[결제 알림] $name ") }.forEach { Schedules.cancel(ctx, it.optString("id")) }
                    val due = BillParse.nextDue(o.optInt("day"), today)
                    val at = due.minusDays(1).let { if (it.isAfter(today)) it else today }
                    Schedules.add(ctx, "[결제 알림] $name 내일(${due}) 약 ${"%,d".format(o.optInt("amount"))}원 결제 예정. show_info 로 짧게 알려 주고, bills_subs(action=remind, merchant=$name) 로 다음 달 알림을 다시 걸어 줘",
                        "$at 20:00", "none") + " (${name} 결제 전날 20시. 알림이 울리면 다음 달 것을 스스로 다시 걸어 매달 이어짐)"
                }.joinToString("\n")
            }
            else -> "action 은 scan|list|remind|add|remove"
        }
    }
}
