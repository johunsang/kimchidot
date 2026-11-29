package com.kekestudio.kimchi.tools.kakao

import org.json.JSONArray
import org.json.JSONObject

/** 카톡 알림 기록(Messengers 로그)을 방별로 묶는다. 안드로이드 없이 단위 테스트한다 */
object KakaoRooms {
    data class Room(val name: String, val count: Int, val lastAt: Long, val people: List<String>, val recent: List<JSONObject>)

    /** app=카톡 인 것만, since 이후, query(방·사람·글자)로 거르고 최근 방부터 */
    fun group(log: JSONArray, since: Long, query: String, perRoom: Int = 15): List<Room> {
        val by = LinkedHashMap<String, MutableList<JSONObject>>()
        for (i in 0 until log.length()) {
            val o = log.optJSONObject(i) ?: continue
            if (o.optString("app") != "카톡" || o.optLong("at") < since) continue
            if (query.isNotBlank() && !(o.optString("conv") + " " + o.optString("from") + " " + o.optString("text")).contains(query.trim(), true)) continue
            by.getOrPut(o.optString("conv")) { ArrayList() }.add(o)
        }
        return by.map { (name, l) ->
            Room(name, l.size, l.maxOf { it.optLong("at") }, l.map { it.optString("from") }.filter { it.isNotBlank() }.distinct(), l.takeLast(perRoom))
        }.sortedByDescending { it.lastAt }
    }

    /** 방 하나가 단톡방인지: 보낸 사람이 방 이름과 다르거나 둘 이상 */
    fun isGroup(r: Room) = r.people.size > 1 || r.people.any { it != r.name }
}
