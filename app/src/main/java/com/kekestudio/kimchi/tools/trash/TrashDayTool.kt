package com.kekestudio.kimchi.tools.trash

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Schedules
import com.kekestudio.kimchi.WebText
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.life.LifeStore
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** 분리배출 요일 계산(단위 테스트용) */
object TrashPlan {
    private val NAMES = "월화수목금토일"
    /** "월수금", "화요일", "매일", "평일", "월,목" → 요일 집합(월=1 … 일=7) */
    fun days(s: String): Set<Int> = when {
        s.contains("매일") -> (1..7).toSet()
        s.contains("평일") -> (1..5).toSet() + days(s.replace("평일", ""))
        else -> s.replace("요일", "").mapNotNull { c -> NAMES.indexOf(c).takeIf { it >= 0 }?.plus(1) }.toSet()
    }
    fun dayName(d: Int) = NAMES[d - 1] + "요일"

    /** 수거일 전날 밤에 내놓기: 알림 요일 → 그날 밤 내놓을 종류들 */
    fun eveningsBefore(plan: Map<String, Set<Int>>): Map<Int, List<String>> {
        val out = sortedMapOf<Int, MutableList<String>>()
        plan.forEach { (type, ds) -> ds.forEach { d -> out.getOrPut(if (d == 1) 7 else d - 1) { mutableListOf() }.add(type) } }
        return out
    }

    /** 오늘 이후(오늘 포함) 그 요일 첫 날 */
    fun nextDate(dow: Int, today: LocalDate): LocalDate = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(dow)))
}

/** 도구 `trash_day`: 동네 분리배출 요일 저장 + 내놓는 날 전날 밤 알림 */
class TrashDayTool : AgentTool {
    override val name = "trash_day"
    override fun schema(): JSONObject = fn(name,
        "쓰레기·분리배출 요일. action: find(area: 구청·주민센터 공식 안내를 찾아 글자로) | set(area, items=[{type:'재활용', days:'화'}…], time=HH:mm: 저장하고 수거 전날 밤 그 시각 매주 알림) | get(저장된 요일·오늘 밤 내놓을 것) | off(알림 끄기). 요일을 모르면 find 로 찾아 사용자에게 확인 뒤 set",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("find", "set", "get", "off"))))
            .put("area", s("동네(예: 서울 마포구 망원동)")).put("time", s("알림 시각 HH:mm(기본 20:00)"))
            .put("items", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object")
                .put("properties", JSONObject().put("type", s("일반쓰레기|재활용|음식물|대형폐기물 등")).put("days", s("수거 요일(예: 월수금, 화, 매일)"))))),
        listOf("action"))
    override fun label(a: JSONObject) = "🗑️ ${ToolText.t(R.string.t_lb_062)} · ${a.optString("action")} ${a.optString("area")}".trim()

    private fun cancelAll(ctx: android.content.Context) =
        Schedules.all(ctx).filter { it.optString("prompt").startsWith("[분리배출]") }.forEach { Schedules.cancel(ctx, it.optString("id")) }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx; val today = LocalDate.now()
        return when (a.optString("action")) {
            "find" -> {
                val area = a.optString("area").trim().ifEmpty { return "area(동네)가 필요해요. 모르면 where_am_i" }
                val q = "$area 생활쓰레기 분리배출 요일 배출시간"
                val txt = runCatching { WebText.fetch("https://m.search.naver.com/search.naver?query=" + URLEncoder.encode(q, "UTF-8"), mainOnly = true) }.getOrDefault("")
                "검색: $q\n${txt.take(2500)}\n(구청·시청 공식 누리집 내용만 믿고, 동마다 다를 수 있으니 사용자에게 확인받은 뒤 set)"
            }
            "set" -> {
                val items = a.optJSONArray("items") ?: return "items(종류별 요일)가 필요해요"
                val plan = linkedMapOf<String, Set<Int>>()
                for (i in 0 until items.length()) items.optJSONObject(i)?.let { o -> TrashPlan.days(o.optString("days")).takeIf { it.isNotEmpty() }?.let { plan[o.optString("type").ifBlank { "쓰레기" }] = it } }
                if (plan.isEmpty()) return "요일을 못 읽었어요(예: days='월수금')"
                val time = a.optString("time").ifBlank { "20:00" }
                LifeStore.putObj(ctx, "trash", JSONObject().put("area", a.optString("area")).put("time", time)
                    .put("plan", JSONObject().apply { plan.forEach { (k, v) -> put(k, v.sorted().joinToString("") { TrashPlan.dayName(it).take(1) }) } }))
                cancelAll(ctx)
                TrashPlan.eveningsBefore(plan).map { (dow, types) ->
                    val d = TrashPlan.nextDate(dow, today)
                    Schedules.add(ctx, "[분리배출] 오늘 밤 내놓을 것: ${types.joinToString("·")}. show_info 로 짧게 알려 줘(도구는 더 쓰지 않음)", "$d $time", "weekly")
                }.joinToString("\n", "저장했어요(${a.optString("area")}). 매주 알림:\n")
            }
            "get" -> {
                val t = LifeStore.obj(ctx, "trash"); val p = t.optJSONObject("plan") ?: return "아직 요일을 안 정했어요. trash_day(action=find|set)"
                val plan = p.keys().asSequence().associateWith { TrashPlan.days(p.optString(it)) }
                val tonight = TrashPlan.eveningsBefore(plan)[today.dayOfWeek.value].orEmpty()
                "${t.optString("area")} 수거 요일: " + plan.entries.joinToString(", ") { "${it.key} ${p.optString(it.key)}" } +
                    "\n오늘 밤 내놓을 것: ${tonight.joinToString("·").ifEmpty { "없음" }} (알림 ${t.optString("time")})"
            }
            "off" -> { cancelAll(ctx); "분리배출 알림을 껐어요" }
            else -> "action 은 find|set|get|off"
        }
    }
}
