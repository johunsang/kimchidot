package com.kekestudio.kimchi.tools.report

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.ReportStore
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject
import java.io.File

/** 도구 `report_get`: 폰에 보관한 보고서 목록(id 없이)·본문(id) 꺼내기 — "아까 보고서 노션에 저장해줘" 용 */
class ReportGetTool : AgentTool {
    override val name = "report_get"
    override fun schema(): JSONObject = fn(name,
        "폰에 보관한 보고서·레포트 꺼내기. id 없으면 최근 목록(id·제목·노션 저장 여부), id 를 주면 본문 마크다운. '아까/방금 보고서 노션에 저장해줘'면 목록 → 본문 → 노션 저장 순서(make_report 다시 만들지 말 것)",
        JSONObject().put("id", s("보고서 id(비우면 목록)")), emptyList())
    override fun label(a: JSONObject) = if (a.optString("id").isBlank()) "📑 ${ToolText.t(R.string.t_lb_128)}" else "📑 ${ToolText.t(R.string.t_lb_129)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val id = a.optString("id").trim()
        val l = ReportStore.list(env.ctx)
        if (id.isEmpty()) {
            if (l.length() == 0) return "보관한 보고서 없음"
            return (l.length() - 1 downTo maxOf(0, l.length() - 10)).joinToString("\n") { i ->
                val o = l.getJSONObject(i)
                "[${o.optString("id")}] ${o.optString("title")} · ${java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.KOREA).format(java.util.Date(o.optLong("at")))}" +
                    (if (o.optString("notion").isNotBlank()) " · 노션 저장됨 ${o.optString("notion")}" else " · 노션 미저장")
            }
        }
        val f = File(File(env.ctx.filesDir, "reports"), "$id.md")
        if (!f.exists()) return "그 id 의 보고서가 없음. report_get 으로 목록부터"
        com.kekestudio.kimchi.Browser.publishAllowed += 4
        return "id=$id\n" + f.readText().take(12000) +
            "\n→ 노션 저장: show_draft 없이 browser_open https://www.notion.so/new → editor_fields → editor_insert 제목 → notion_append(본문) → notion_read → report_saved(id=$id) → show_links"
    }
}
