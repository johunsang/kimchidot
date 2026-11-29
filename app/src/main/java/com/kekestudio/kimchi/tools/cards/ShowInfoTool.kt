package com.kekestudio.kimchi.tools.cards

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `show_info`: 정보 카드만 만든다(다른 카드가 맞지 않을 때) */
class ShowInfoTool : AgentTool {
    override val name = "show_info"
    override fun schema(): JSONObject = fn(name,
        "정보 카드 보여 주기: 날씨·주가·환율·일정·요약·설명·확인 결과처럼 상품/결과/영상/배송 카드가 맞지 않는 모든 답. rows 는 아이콘·항목·값 줄",
        JSONObject().put("icon", s("제목 이모지")).put("title", s("카드 제목")).put("subtitle", s("한 줄 부제(기준 시각 등)"))
            .put("rows", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object")
                .put("properties", JSONObject().put("icon", s("이모지")).put("label", s("항목")).put("value", s("값")))))
            .put("note", s("한 줄 팁·주의")).put("url", s("자세히 보기 주소(있으면)")),
        listOf("title", "rows"))
    override fun label(a: JSONObject) = "📌 ${ToolText.t(R.string.t_lb_042)} · ${a.optString("title").take(20)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        env.cards.put(JSONObject(a.toString()).put("type", "info").put("rows", a.optJSONArray("rows") ?: JSONArray()))
        return "정보 카드를 보여 줬음"
    }
}
