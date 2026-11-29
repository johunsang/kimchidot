package com.kekestudio.kimchi.tools.calendar

import android.icu.util.Calendar
import android.icu.util.ULocale
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.ToolText
import org.json.JSONObject

/** 도구 `lunar_to_solar`: 음력 날짜를 해마다의 양력 날짜로(폰 안 한국 음력 달력으로 계산, 웹을 뒤지지 않는다) */
class LunarTool : AgentTool {
    override val name = "lunar_to_solar"
    override fun schema(): JSONObject = fn(name,
        "음력 날짜(월·일)를 양력으로 바꾼다. 음력 생일·제사·명절 날짜는 웹에서 찾지 말고 반드시 이것으로. from_year 부터 years 해 동안의 양력 날짜를 한 번에 돌려준다(기본 올해부터 10년).",
        JSONObject().put("month", JSONObject().put("type", "integer")).put("day", JSONObject().put("type", "integer"))
            .put("leap", JSONObject().put("type", "boolean").put("description", "윤달이면 true"))
            .put("from_year", JSONObject().put("type", "integer")).put("years", JSONObject().put("type", "integer")),
        listOf("month", "day"))
    override fun label(a: JSONObject) = "🌙 ${ToolText.t(R.string.t_lb_lunar)} · ${a.optInt("month")}/${a.optInt("day")}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val m = a.optInt("month"); val d = a.optInt("day")
        if (m !in 1..12 || d !in 1..30) return "음력 월(1~12)·일(1~30)을 다시 확인"
        val from = a.optInt("from_year", java.util.Calendar.getInstance().get(java.util.Calendar.YEAR))
        val out = StringBuilder("음력 ${if (a.optBoolean("leap")) "윤" else ""}${m}월 ${d}일의 양력 날짜\n")
        for (y in from until from + a.optInt("years", 10).coerceIn(1, 30)) out.append(solar(y, m, d, a.optBoolean("leap"))?.let { "$y 년: $it\n" } ?: "$y 년: 그 날짜 없음\n")
        return out.toString()
    }

    companion object {
        /** 양력 y 년에 드는 음력 m월 d일 → "yyyy-MM-dd (요일)". 그 달이 29일뿐이면 그믐(29일)로, 윤달이 없는 해는 평달로 */
        fun solar(y: Int, m: Int, d: Int, leap: Boolean): String? = runCatching {
            val c = Calendar.getInstance(ULocale("ko_KR@calendar=dangi"))
            // 양력 y 년 한가운데의 음력 해를 잡고, 설 전(양력 1~2월)에 드는 음력 11·12월은 앞 음력 해로
            val g = android.icu.util.GregorianCalendar(y, 6, 1); c.timeInMillis = g.timeInMillis
            fun at(ey: Int, wantLeap: Boolean): Calendar? {
                val x = c.clone() as Calendar
                x.set(Calendar.EXTENDED_YEAR, ey); x.set(Calendar.MONTH, m - 1); x.set(Calendar.IS_LEAP_MONTH, if (wantLeap) 1 else 0); x.set(Calendar.DAY_OF_MONTH, 1)
                if (x.get(Calendar.MONTH) != m - 1 || (x.get(Calendar.IS_LEAP_MONTH) == 1) != wantLeap) return null
                x.set(Calendar.DAY_OF_MONTH, minOf(d, x.getActualMaximum(Calendar.DAY_OF_MONTH)))
                return x
            }
            val ey = c.get(Calendar.EXTENDED_YEAR)
            val cands = listOf(ey - 1, ey, ey + 1).mapNotNull { at(it, leap) ?: if (leap) at(it, false) else null }
            val hit = cands.firstOrNull { val t = android.icu.util.GregorianCalendar(); t.timeInMillis = it.timeInMillis; t.get(Calendar.YEAR) == y } ?: return null
            val t = android.icu.util.GregorianCalendar(); t.timeInMillis = hit.timeInMillis
            "%04d-%02d-%02d (%s)".format(t.get(Calendar.YEAR), t.get(Calendar.MONTH) + 1, t.get(Calendar.DAY_OF_MONTH), "일월화수목금토"[t.get(Calendar.DAY_OF_WEEK) - 1])
        }.getOrNull()
    }
}
