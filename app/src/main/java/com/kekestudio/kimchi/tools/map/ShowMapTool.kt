package com.kekestudio.kimchi.tools.map

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `show_map`: 카드 `map`(cards/MapCard.kt)만 만든다 */
class ShowMapTool : AgentTool {
    override val name = "show_map"
    private fun num() = JSONObject().put("type", "number")
    override fun schema(): JSONObject = fn(name,
        "지도 카드 보여 주기(‘지도로 보여줘’). 위도·경도가 있으면 작은 지도에 번호 핀, 없으면 네이버 지도 검색 화면. 아래에 장소별 길안내 버튼. query 는 장소가 없을 때 지도에서 찾을 말(예: 강남역)",
        JSONObject().put("title", s("카드 제목(예: 강남역 근처 지금 여는 약국)")).put("subtitle", s("기준 시각·출처(예: 08:10 기준 · 카카오맵)"))
            .put("query", s("지도 검색어(장소가 없을 때)"))
            .put("path", JSONObject().put("type", "boolean").put("description", "true 면 items 를 순서대로 선으로 이어 경로선(점마다 kind=출발·승차·하차·도착, color). 대중교통 길찾기는 route_find 가 카드를 만든다"))
            .put("big_url", s("지도 크게 보기 주소(비우면 네이버 지도 검색)")).put("note", s("한 줄 주의(예: 영업시간은 바뀔 수 있어요, 가기 전에 확인)"))
            .put("items", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties", JSONObject()
                .put("name", s("이름")).put("category", s("종류")).put("address", s("주소")).put("open", s("영업중·영업전·영업종료"))
                .put("hours", s("영업시간")).put("rating", s("별점")).put("reviews", s("리뷰 수")).put("extra", s("유가·대기 등 한 줄"))
                .put("distance", s("거리")).put("lat", num()).put("lng", num()).put("url", s("자세히 보기 주소")).put("note", s("한 줄 메모"))
                .put("kind", s("경로선일 때: 출발·승차·하차·도착")).put("color", s("경로선 색 #RRGGBB"))))),
        listOf("title"))
    override fun label(a: JSONObject) = "🗺️ ${ToolText.t(R.string.t_lb_088)} · ${ToolText.t(R.string.t_n_places, a.optJSONArray("items")?.length() ?: 0)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val items = a.optJSONArray("items") ?: JSONArray()
        env.cards.put(JSONObject(a.toString()).put("type", "map").put("items", items))
        return "지도 카드를 보여 줬음"
    }
}
