package com.kekestudio.kimchi.tools.report

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.ReportStore
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `report_saved`: 보고서를 노션에 저장한 주소를 보관 목록에 적는다 */
class ReportSavedTool : AgentTool {
    override val name = "report_saved"
    override fun schema(): JSONObject = fn(name, "보고서를 노션에 저장한 뒤 그 노션 페이지 주소를 기록",
        JSONObject().put("id", s("make_report 가 준 id")).put("url", s("노션 페이지 주소")), listOf("id", "url"))
    override fun label(a: JSONObject) = "📓 ${ToolText.t(R.string.t_lb_130)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        ReportStore.setNotion(env.ctx, a.optString("id"), a.optString("url"))
        return "기록했음"
    }
}
