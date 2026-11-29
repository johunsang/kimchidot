package com.kekestudio.kimchi.tools.school

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Schedules
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.life.LifeDates
import com.kekestudio.kimchi.tools.life.LifeHttp
import com.kekestudio.kimchi.tools.life.LifeStore
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate

/** 도구 `school_info`: 아이 학교 급식·학사일정(나이스 공개 자료) */
class SchoolInfoTool : AgentTool {
    override val name = "school_info"
    override fun schema(): JSONObject = fn(name,
        "학교 급식·학사일정(나이스 공개 자료). action: set(school=학교 이름, 아이 학교로 저장. 여러 곳이면 목록을 주니 pick 번호로 다시) | meal(date 하루 급식, days 로 여러 날) | schedule(from~to 시험·방학·행사) | alert(at=HH:mm 매일 그 시각에 내일 급식·일정 알림). 학교를 안 정했으면 먼저 set",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("set", "meal", "schedule", "alert"))))
            .put("school", s("학교 이름(예: 대치초등학교)")).put("pick", JSONObject().put("type", "integer").put("description", "set 결과 목록의 번호"))
            .put("date", s("yyyy-MM-dd 또는 오늘/내일. 비우면 내일")).put("days", JSONObject().put("type", "integer"))
            .put("from", s("yyyy-MM-dd")).put("to", s("yyyy-MM-dd")).put("at", s("HH:mm")),
        listOf("action"))
    override fun label(a: JSONObject) = "🏫 ${ToolText.t(R.string.t_lb_142)} · ${a.optString("action")} ${a.optString("school")}".trim()

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        val saved = LifeStore.obj(ctx, "school")
        return when (a.optString("action")) {
            "set" -> {
                val q = a.optString("school").trim().ifEmpty { return "school(학교 이름)이 필요해요" }
                val list = Neis.schools(LifeHttp.get("${Neis.BASE}schoolInfo?Type=json&pIndex=1&pSize=5&SCHUL_NM=" + URLEncoder.encode(q, "UTF-8")))
                if (list.isEmpty()) return "'$q' 학교를 나이스에서 못 찾았어요. 정식 이름(예: 서울대치초등학교)으로 다시"
                val pick = a.optInt("pick", 0)
                val one = when {
                    list.size == 1 -> list[0]
                    pick in 1..list.size -> list[pick - 1]
                    else -> list.firstOrNull { it.name == q } ?: return "여러 학교가 있어요. pick 번호로 다시:\n" +
                        list.mapIndexed { i, s -> "${i + 1}. ${s.name} · ${s.addr}" }.joinToString("\n")
                }
                LifeStore.putObj(ctx, "school", JSONObject().put("office", one.office).put("code", one.code).put("name", one.name).put("addr", one.addr))
                "아이 학교로 저장: ${one.name} (${one.addr})"
            }
            "meal" -> {
                if (!saved.has("code")) return "아직 학교를 안 정했어요. school_info(action=set, school=…) 먼저"
                val from = LifeDates.parse(a.optString("date")) ?: LocalDate.now().plusDays(1)
                val to = from.plusDays((a.optInt("days", 1).coerceIn(1, 7) - 1).toLong())
                val json = LifeHttp.get("${Neis.BASE}mealServiceDietInfo?Type=json&pIndex=1&pSize=15&ATPT_OFCDC_SC_CODE=${saved.optString("office")}&SD_SCHUL_CODE=${saved.optString("code")}" +
                    "&MLSV_FROM_YMD=${ymd(from)}&MLSV_TO_YMD=${ymd(to)}")
                val meals = Neis.meals(json)
                if (meals.isEmpty()) "${saved.optString("name")} ${from}~${to} 급식 정보 없음(방학·주말·휴일이거나 아직 안 올라옴)"
                else "${saved.optString("name")} 급식(나이스):\n" + meals.joinToString("\n") { "${it.date} ${it.type}: ${it.dishes.joinToString(", ")} ${it.kcal}" }
            }
            "schedule" -> {
                if (!saved.has("code")) return "아직 학교를 안 정했어요. school_info(action=set, school=…) 먼저"
                val from = LifeDates.parse(a.optString("from")) ?: LocalDate.now()
                val to = LifeDates.parse(a.optString("to")) ?: from.plusDays(45)
                val json = LifeHttp.get("${Neis.BASE}SchoolSchedule?Type=json&pIndex=1&pSize=100&ATPT_OFCDC_SC_CODE=${saved.optString("office")}&SD_SCHUL_CODE=${saved.optString("code")}" +
                    "&AA_FROM_YMD=${ymd(from)}&AA_TO_YMD=${ymd(to)}")
                val ev = Neis.events(json)
                if (ev.isEmpty()) "${saved.optString("name")} ${from}~${to} 학사일정 없음"
                else "${saved.optString("name")} 학사일정(나이스):\n" + ev.joinToString("\n") { "${it.date} ${it.name}" }
            }
            "alert" -> {
                if (!saved.has("code")) return "아직 학교를 안 정했어요. school_info(action=set, school=…) 먼저"
                val at = a.optString("at").ifBlank { "19:00" }
                Schedules.all(ctx).filter { it.optString("prompt").startsWith("[학교 알림]") }.forEach { Schedules.cancel(ctx, it.optString("id")) }
                Schedules.add(ctx, "[학교 알림] school_info 로 ${saved.optString("name")} 내일 급식(action=meal)과 앞으로 7일 학사일정(action=schedule)을 보고 show_info 카드로 짧게 알려줘", at, "daily")
            }
            else -> "action 은 set|meal|schedule|alert"
        }
    }

    private fun ymd(d: LocalDate) = d.toString().replace("-", "")
}
