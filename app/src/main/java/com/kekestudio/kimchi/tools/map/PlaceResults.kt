package com.kekestudio.kimchi.tools.map

import org.json.JSONArray
import org.json.JSONObject

/** 검색을 여러 번 해도 한 부탁에서 발급한 장소 ID는 다른 곳을 가리키지 않는다. */
class PlaceResults {
    val all = JSONArray()

    fun remember(batch: JSONArray) {
        for (i in 0 until batch.length()) {
            val place = batch.optJSONObject(i) ?: continue
            place.put("id", all.length() + 1)
            all.put(place)
        }
    }

    companion object {
        private val originSuffix = Regex("""^\s*(근처|주변|부근|인근|에서|을 출발|를 출발|\d+\s*번\s*출구)""")
        private val originPrefix = Regex("""(?:near|around|from|walk of)\s*$""", RegexOption.IGNORE_CASE)

        fun destinations(text: String, places: JSONArray): List<JSONObject> {
            val matches = (0 until places.length()).mapNotNull { places.optJSONObject(it) }.flatMap { place ->
                val name = place.optString("name").trim()
                if (name.length < 2) emptyList() else Regex(Regex.escape(name), RegexOption.IGNORE_CASE)
                    .findAll(text).map { place to it.range }.toList()
            }
            val named = matches.filter { (_, range) ->
                val partOfLongerName = matches.any { (_, other) ->
                    other != range && other.first <= range.first && other.last >= range.last
                }
                !partOfLongerName && !originSuffix.containsMatchIn(text.substring(range.last + 1)) &&
                    !originPrefix.containsMatchIn(text.substring(0, range.first))
            }.map { it.first }
            // 이름만 같은 지점은 주소가 특정될 때만 자동으로 고른다.
            return named.groupBy { it.optString("name") }.mapNotNull { (_, rows) ->
                val distinct = rows.distinctBy { it.optString("address") }
                distinct.singleOrNull() ?: distinct.singleOrNull {
                    val address = it.optString("address")
                    address.isNotBlank() && text.contains(address)
                }
            }.take(5)
        }
    }
}
