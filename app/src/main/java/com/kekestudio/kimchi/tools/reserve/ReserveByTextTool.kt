package com.kekestudio.kimchi.tools.reserve

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.ReserveCampaign
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `reserve_by_text`: 여러 가게에 문자로 예약 문의하는 확인 카드만 만든다 */
class ReserveByTextTool : AgentTool {
    override val name = "reserve_by_text"
    override fun schema(): JSONObject = fn(name,
        "여러 가게에 동시에 문자로 예약 문의(확인 카드). 사용자가 누르면 보내고, 답장은 김치가 이어서 대화해 가게 답장과 금액을 검토한 사용자가 한 곳을 확정하면 나머지 문의는 철회. 번호는 문자 받는 번호(010 휴대폰·070·0507 안심번호)만, 02 같은 일반전화는 빠짐",
        JSONObject().put("goal", s("예약 조건(예: 11/14 토 오후 2~5시 여자 커트 1명)"))
            .put("body", s("첫 문의 문자. {가게} 를 쓰면 가게 이름이 들어감"))
            .put("places", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object")
                .put("properties", JSONObject().put("name", s("가게 이름")).put("number", s("전화번호")).put("address", s("주소·거리"))))),
        listOf("goal", "body", "places"))
    override fun label(a: JSONObject) = "📨 ${ToolText.t(R.string.t_lb_131)} · ${ToolText.t(R.string.t_n_places, a.optJSONArray("places")?.length() ?: 0)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val places = a.optJSONArray("places") ?: JSONArray()
        val ok = JSONArray(); val no = mutableListOf<String>()
        for (i in 0 until places.length()) {
            val p = places.getJSONObject(i)
            if (ReserveCampaign.isMobile(p.optString("number"))) ok.put(p) else no.add("${p.optString("name")}(${p.optString("number")})")
        }
        if (ok.length() == 0) return "문자를 받을 수 있는 휴대폰 번호가 하나도 없음: ${no.joinToString()}. 네이버 예약·톡톡을 쓰거나 번호를 안내할 것"
        env.cards.put(JSONObject().put("type", "reserve_campaign").put("reservationId", java.util.UUID.randomUUID().toString()).put("goal", a.optString("goal")).put("body", a.optString("body"))
            .put("places", ok).put("skipped", JSONArray(no)))
        return "예약 문의 카드를 보여 줬음(${ok.length()}곳, 보내기는 사용자가 누름)" + if (no.isNotEmpty()) " · 문자 불가로 뺀 곳: ${no.joinToString()}" else ""
    }
}
