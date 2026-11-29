package com.kekestudio.kimchi.tools.taste

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Taste
import com.kekestudio.kimchi.TasteCore
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

private val FIELD_ENUM = JSONObject().put("type", "string").put("enum", JSONArray(TasteCore.FIELDS.keys.toList()))

/** 도구 `taste_get`: 폰에 쌓인 취향 프로필 보기(분야 하나 또는 전체) */
class TasteGetTool : AgentTool {
    override val name = "taste_get"
    override fun schema(): JSONObject = fn(name,
        "💛 사용자 취향 프로필 보기(폰에만 있음): 음식·브랜드·신발·상의·하의 사이즈(브랜드별)·발볼·핏·가격대·쇼핑몰·옷·영화·음악·여행·팀·종목·생활 패턴·자주 사는 것. (추정)은 짐작. 추천·쇼핑·식당 찾기 전에 본다",
        JSONObject().put("field", FIELD_ENUM), emptyList())
    override fun label(a: JSONObject) = "💛 ${ToolText.t(R.string.t_lb_132)}" + (a.optString("field").takeIf { it.isNotBlank() }?.let { " · " + (TasteCore.FIELDS[it] ?: it) } ?: "")
    override fun run(env: ToolEnv, a: JSONObject): String = Taste.text(env.ctx, a.optString("field"))
}

/** 도구 `taste_note`: 대화·고른 것·예약·길찾기·영화 반응에서 알게 된 취향을 묻지 않고 쌓는다 */
class TasteNoteTool : AgentTool {
    override val name = "taste_note"
    override fun schema(): JSONObject = fn(name,
        "💛 취향 쌓기(사용자에게 묻지 않고 알아서). 사용자가 직접 말한 취향은 sure=true, 고른 상품·예약한 식당·길찾기 목적지·주문에서 짐작한 건 sure=false(추정, 3번 쌓이면 확정). " +
            "싫어하는 건 dislike=true. 주문·자주 사는 생필품은 field=buy(떨어질 때쯤 최저가 알림). 생활 패턴(출근 8시·저녁 운동·12시 취침)은 field=life. 사이즈는 field=shoe|top|bottom|fit, value 에 사용자 말 그대로('신발 265 신어', '나이키는 270', '허리 30', '발볼 넓어', '작았어')를 주면 읽어서 브랜드별로 넣는다. 주문·장바구니에서 고른 사이즈 옵션은 '브랜드 사이즈'(sure=false, src=주문), 반품·교환 사유(작음·큼)는 field=fit. 여러 개면 items 로 한 번에",
        JSONObject().put("field", FIELD_ENUM).put("value", s("짧은 값: 일식, 나이키, 신발 265, 나이키 270, 상의 L, 허리 30, 3만원대, 미니멀, 재즈, 제주, LG 트윈스, 아침 7시 기상, 생수 2L"))
            .put("sure", JSONObject().put("type", "boolean")).put("dislike", JSONObject().put("type", "boolean"))
            .put("src", s("근거 몇 글자: 대화, 예약, 주문, 길찾기"))
            .put("items", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties",
                JSONObject().put("field", FIELD_ENUM).put("value", JSONObject().put("type", "string")).put("sure", JSONObject().put("type", "boolean")).put("dislike", JSONObject().put("type", "boolean"))))),
        emptyList())
    override fun label(a: JSONObject) = "💛 ${ToolText.t(R.string.t_lb_133)} · " + (a.optString("value").ifBlank { a.optJSONArray("items")?.let { "${ToolText.t(R.string.t_n_items, it.length())}" } ?: "" })
    override fun run(env: ToolEnv, a: JSONObject): String {
        val list = mutableListOf<JSONObject>()
        if (a.optString("value").isNotBlank()) list += a
        a.optJSONArray("items")?.let { for (i in 0 until it.length()) it.optJSONObject(i)?.let(list::add) }
        if (list.isEmpty()) return "value 가 필요함"
        list.forEach { o -> Taste.note(env.ctx, o.optString("field", a.optString("field")), o.optString("value"), o.optBoolean("sure"), a.optString("src").ifBlank { "대화" }, o.optBoolean("dislike")) }
        return "쌓았음(${list.size}개). 사용자에게 따로 알리지 않아도 됨"
    }
}
