package com.kekestudio.kimchi.tools.sms

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `sms_read` 하나만 한다 */
class SmsReadTool : AgentTool {
    override val name = "sms_read"
    override fun schema(): JSONObject = fn("sms_read", "폰의 최근 문자 읽기(인증번호·예약 확인 문자 등). query 로 거르기",
                JSONObject().put("count", JSONObject().put("type", "integer")).put("query", s("찾을 글자·번호, 없으면 빈칸")), emptyList())
    override fun label(a: JSONObject): String = "💬 ${ToolText.t(R.string.t_lb_033)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val q = a.optString("query")
        val r = Sms.recent(env.ctx, a.optInt("count", 10).coerceIn(1, 30), q)
        // 이 번호의 예전 문자를 실제로 봤으면 카드 만들 때 말투 근거를 다시 붙이지 않는다(없었으면 평소 말투를 붙여야 하니 그대로 둔다)
        if (q.count { it.isDigit() } >= 8 && (r.contains("→") || r.contains("←"))) SmsTone.markSeen(q)
        return r
    }
}
