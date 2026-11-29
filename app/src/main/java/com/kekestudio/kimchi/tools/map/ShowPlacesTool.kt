package com.kekestudio.kimchi.tools.map

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `show_places`: 카드 `places`(cards/PlacesCard.kt)만 만든다 */
class ShowPlacesTool : AgentTool {
    override val name = "show_places"
    private fun num() = JSONObject().put("type", "number")
    override fun schema(): JSONObject = fn(name,
        "장소 카드 보여 주기(약국·병원·주유소·가게 3~8곳). 방금 map_places 로 찾은 곳이면 picks 에 id 만 넘긴다(items 를 쓰지 않는다). 그 밖에는 items 에 값을 옮긴다. 줄마다 지도 보기(네이버 지도)·길안내(네이버지도·카카오맵·T맵 앱) 버튼이 붙는다",
        JSONObject().put("title", s("카드 제목(예: 강남역 근처 지금 여는 약국)")).put("subtitle", s("기준 시각·출처(예: 08:10 기준 · 카카오맵)"))
            .put("query", s("지도 검색어(장소가 없을 때)")).put("note", s("한 줄 주의(예: 영업시간은 바뀔 수 있어요, 가기 전에 확인)"))
            .put("picks", JSONObject().put("type", "array").put("items", num()).put("description", "map_places 결과의 id 들(보여 줄 순서대로)"))
            .put("items", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties", JSONObject()
                .put("name", s("이름")).put("category", s("종류")).put("address", s("주소")).put("open", s("영업중·영업전·영업종료"))
                .put("hours", s("영업시간")).put("rating", s("별점")).put("reviews", s("리뷰 수")).put("extra", s("유가·대기 등 한 줄"))
                .put("distance", s("거리")).put("lat", num()).put("lng", num()).put("url", s("자세히 보기 주소")).put("note", s("한 줄 메모"))))),
        listOf("title"))
    override fun label(a: JSONObject) = "📍 ${ToolText.t(R.string.t_lb_089)} · ${ToolText.t(R.string.t_n_places, (a.optJSONArray("picks")?.length()?.takeIf { it > 0 } ?: a.optJSONArray("items")?.length() ?: 0))}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        var items = a.optJSONArray("items") ?: JSONArray()
        // picks: 방금 찾은 목록에서 id 로 꺼낸다(비서가 값을 다시 쓰지 않아도 된다)
        val picks = a.optJSONArray("picks"); val last = env.places
        if (picks != null && picks.length() > 0) {
            val results = env.placeResults.all
            val byId = (0 until results.length()).mapNotNull { results.optJSONObject(it) }.associateBy { it.optInt("id") }
            val got = JSONArray(); for (i in 0 until picks.length()) byId[picks.optInt(i)]?.let { got.put(JSONObject(it.toString())) }
            if (got.length() != picks.length()) return "목적지의 검색 ID를 확인할 수 없어요. 장소 이름으로 다시 검색하세요."
            items = got
        }
        // 번호를 잘못 넘겨 하나도 못 꺼냈으면(엑사원) 방금 찾은 목록 앞 5곳으로
        if (picks == null && items.length() == 0 && last.length() > 0) for (i in 0 until minOf(5, last.length())) last.optJSONObject(i)?.let { items.put(JSONObject(it.toString())) }
        if (items.length() == 0) return "장소가 없음"
        env.cards.put(JSONObject(a.toString()).put("type", "places").put("items", items).also { it.remove("picks") })
        return "장소 카드를 보여 줬음"
    }
}
