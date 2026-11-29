package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.phone.PhoneInfo
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `phone_status`: 배터리·저장공간·메모리·기종 → 정보 카드 */
class PhoneStatusTool : AgentTool {
    override val name = "phone_status"
    override fun schema(): JSONObject = fn(name, "🔋 폰 상태: 배터리(%, 충전, 온도, 절전)·저장공간·메모리·기종을 정보 카드로 보여 준다",
        JSONObject().put("what", PhoneToolKit.e("볼 것", "all", "battery", "storage")), emptyList())
    override fun label(a: JSONObject) = "🔋 ${ToolText.t(R.string.t_lb_103)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val what = a.optString("what", "all")
        val rows = JSONArray()
        fun addAll(x: JSONArray) { for (i in 0 until x.length()) rows.put(x.get(i)) }
        if (what != "storage") addAll(PhoneInfo.batteryRows(env.ctx))
        if (what != "battery") addAll(PhoneInfo.storageRows(env.ctx))
        if (what == "all") addAll(PhoneInfo.deviceRows(env.ctx))
        PhoneToolKit.info(env, "📱", ToolText.t(R.string.t_lb_103), rows, subtitle = ToolText.t(R.string.t_pc_asof, java.text.SimpleDateFormat("HH:mm", java.util.Locale.KOREA).format(java.util.Date())))
        return "정보 카드를 보여 줬음: " + (0 until rows.length()).joinToString(" / ") { rows.getJSONObject(it).let { r -> "${r.optString("label")} ${r.optString("value")}" } }
    }
}
