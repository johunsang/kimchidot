package com.kekestudio.kimchi.tools.map

import com.kekestudio.kimchi.Msg

internal object MealLookup {
    val cuisines = listOf("한식", "일식", "중식", "양식", "분식")
    private val meal = Regex("""배고|시켜\s*먹|뭐\s*먹|메뉴|가까운\s*데|음식|맛집|식당|라멘|초밥""")
    private val choice = Regex("""(한식|일식|중식|양식|분식)(?:으로|로)?\s*[ㄱㅋ.!~]*""")
    private val local = Regex("""([가-힣0-9·]+(?:\s+[가-힣0-9·]+){0,2}?)\s+(한식|일식|중식|양식|분식)\s*(?:맛집|식당)(?:을|를)?(?:\s*(?:추천해|찾아|보여)\s*(?:줘|주세요))?[?!.~]*""")
    private val menu = Regex("""(?:배고픈데\s*)?(?:오늘\s*)?(?:뭐\s*)+(?:시켜\s*)?먹을까[요?!.~]*""")
    private val areaWords = Regex("""(?:추천|저렴|가성비|제일|좋은|맛있는|배달|주차|가까운|조용|아이|근처|주변|우리|여기)""")
    private val areaReply = Regex("""어느 동네에서 (한식|일식|중식|양식|분식) 식당을 찾을까요\?""")
    private val locality = Regex("""[가-힣0-9·]{1,12}(?:\s+[가-힣0-9·]{1,12}){0,2}""")
    fun choosing(text: String) = menu.matches(text.trim())

    data class Request(val cuisine: String, val area: String = "")
    fun request(text: String, previous: List<Msg>): Request? {
        val last = previous.lastOrNull()?.takeIf { it.role == "assistant" }
        val waiting = areaReply.matchEntire(last?.text.orEmpty())
        if (waiting != null && locality.matches(text.trim()) && !areaWords.containsMatchIn(text) &&
            !choice.matches(text.trim()) && !Regex("""취소|그만|모르|됐어|싫어|말고|줘|주세요""").containsMatchIn(text))
            return Request(waiting.groupValues[1], text.trim())
        local.matchEntire(text.trim())?.let { match ->
            val area = match.groupValues[1]
            if (!areaWords.containsMatchIn(area)) return Request(match.groupValues[2], area)
        }
        val cuisine = choice.matchEntire(text.trim())?.groupValues?.get(1) ?: return null
        if (last == null || !meal.containsMatchIn(last.text) &&
            last.actions.optJSONObject(0)?.optString("question") != "어떤 음식을 찾을까요?") return null
        // A short answer selects a cuisine only within an ongoing meal conversation.
        val priorArea = previous.takeLast(4).asReversed().filter { it.role == "user" }.firstNotNullOfOrNull {
            local.matchEntire(it.text.trim())?.groupValues?.get(1)
        }
        return Request(cuisine, priorArea.orEmpty())
    }
}
