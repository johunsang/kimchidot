package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.phone.PhoneInfo
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `phone_alarm`: 시계 앱에 알람·타이머 넣기, 알람 목록 열기 */
class AlarmTool : AgentTool {
    override val name = "phone_alarm"
    override fun schema(): JSONObject = fn(name,
        "폰 시계 앱 알람·타이머: alarm(시·분, 반복 요일), timer(초), list(알람 목록 열기). '7시에 깨워줘'·'라면 3분 타이머' 같은 부탁. 김치 앱 안 알림(N분 뒤 알려줘)은 propose_action type=reminder 를 쓴다",
        JSONObject().put("kind", PhoneToolKit.e("종류", "alarm", "timer", "list"))
            .put("hour", PhoneToolKit.n("알람 시(0~23)")).put("minute", PhoneToolKit.n("알람 분"))
            .put("seconds", PhoneToolKit.n("타이머 길이(초)")).put("label", s("이름(예: 약 먹기)"))
            .put("days", JSONObject().put("type", "array").put("items", JSONObject().put("type", "number"))
                .put("description", "반복 요일(1=일,2=월,…,7=토). 없으면 한 번")),
        listOf("kind"))
    override fun label(a: JSONObject) = when (a.optString("kind")) {
        "timer" -> "⏲ " + ToolText.t(R.string.t_lbm_timer, a.optInt("seconds") / 60); "list" -> "⏰ " + ToolText.t(R.string.t_lbm_alarms)
        else -> "⏰ " + ToolText.t(R.string.t_lbm_alarm) + " %02d:%02d".format(a.optInt("hour"), a.optInt("minute"))
    }
    override fun run(env: ToolEnv, a: JSONObject): String = when (a.optString("kind")) {
        "timer" -> { val s = a.optInt("seconds"); if (s <= 0) "seconds 가 필요함" else PhoneInfo.setTimer(env.ctx, s, a.optString("label")) }
        "list" -> PhoneInfo.showAlarms(env.ctx)
        else -> {
            val d = a.optJSONArray("days") ?: JSONArray()
            PhoneInfo.setAlarm(env.ctx, a.optInt("hour").coerceIn(0, 23), a.optInt("minute").coerceIn(0, 59), a.optString("label"),
                (0 until d.length()).map { d.optInt(it) }.filter { it in 1..7 })
        }
    }
}
