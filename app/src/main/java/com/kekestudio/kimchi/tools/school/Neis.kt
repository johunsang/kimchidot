package com.kekestudio.kimchi.tools.school

import org.json.JSONArray
import org.json.JSONObject

/** 나이스 교육정보 개방 포털(open.neis.go.kr) 공개 API 응답 읽기. 키 없이도 쪽당 5줄까지 받는다 */
object Neis {
    const val BASE = "https://open.neis.go.kr/hub/"

    data class School(val office: String, val code: String, val name: String, val kind: String, val addr: String)
    data class Meal(val date: String, val type: String, val dishes: List<String>, val kcal: String)
    data class Event(val date: String, val name: String)

    private fun rows(json: String, key: String): JSONArray =
        runCatching { JSONObject(json).optJSONArray(key)?.optJSONObject(1)?.optJSONArray("row") }.getOrNull() ?: JSONArray()

    /** 결과 없음·오류 문구(INFO-200 등) */
    fun error(json: String): String? = runCatching {
        val r = JSONObject(json).optJSONObject("RESULT") ?: return@runCatching null
        r.optString("MESSAGE").ifBlank { null }
    }.getOrNull()

    fun schools(json: String): List<School> = rows(json, "schoolInfo").let { a ->
        List(a.length()) { a.getJSONObject(it) }.map {
            School(it.optString("ATPT_OFCDC_SC_CODE"), it.optString("SD_SCHUL_CODE"), it.optString("SCHUL_NM"),
                it.optString("SCHUL_KND_SC_NM"), it.optString("ORG_RDNMA"))
        }
    }

    /** 반찬 이름만: 알레르기 번호 (1.5.6) · 별표 · 줄바꿈 태그를 뺀다 */
    fun cleanDish(s: String) = s.replace(Regex("\\([0-9.\\s]+\\)"), "").replace(Regex("[*#~]+"), "").replace(Regex("\\s+"), " ").trim()

    fun meals(json: String): List<Meal> = rows(json, "mealServiceDietInfo").let { a ->
        List(a.length()) { a.getJSONObject(it) }.map {
            val ymd = it.optString("MLSV_YMD")
            Meal(if (ymd.length == 8) "${ymd.substring(0, 4)}-${ymd.substring(4, 6)}-${ymd.substring(6)}" else ymd,
                it.optString("MMEAL_SC_NM"),
                it.optString("DDISH_NM").split(Regex("<br\\s*/?>")).map(::cleanDish).filter { d -> d.isNotEmpty() },
                it.optString("CAL_INFO"))
        }
    }

    /** 학사일정: 토요휴업일은 빼고 같은 날 같은 행사는 하나로 */
    fun events(json: String): List<Event> = rows(json, "SchoolSchedule").let { a ->
        List(a.length()) { a.getJSONObject(it) }.map {
            val ymd = it.optString("AA_YMD")
            Event(if (ymd.length == 8) "${ymd.substring(0, 4)}-${ymd.substring(4, 6)}-${ymd.substring(6)}" else ymd, it.optString("EVENT_NM").trim())
        }.filter { it.name.isNotEmpty() && it.name != "토요휴업일" }.distinct()
    }
}
