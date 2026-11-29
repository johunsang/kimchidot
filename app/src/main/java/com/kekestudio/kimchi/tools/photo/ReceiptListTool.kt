package com.kekestudio.kimchi.tools.photo

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Receipts
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `receipt_list`: 사진으로 적은 영수증 가계부 보기 */
class ReceiptListTool : AgentTool {
    override val name = "receipt_list"
    override fun schema(): JSONObject = fn(name, "🧾 영수증 가계부(사진으로 적은 것) 목록·합계. month=yyyy-MM, 빈칸이면 전부",
        JSONObject().put("month", s("yyyy-MM 또는 빈칸")), listOf())
    override fun label(a: JSONObject) = "🧾 ${ToolText.t(R.string.t_lb_143)}"
    override fun run(env: ToolEnv, a: JSONObject) = Receipts.listText(env.ctx, a.optString("month"))
}
