package com.kekestudio.kimchi.tools.price

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `price_watch` 하나만 한다 */
class PriceWatchTool : AgentTool {
    override val name = "price_watch"
    override fun schema(): JSONObject = fn("price_watch", "🔔 대신 기다리기: every_hours 마다 화면을 직접 열어 확인하고 바뀌면 알림. kind: price(목표가 이하·가격 하락, target_price 0 이면 내려가기만 하면), restock(재입고), " +
                "slot(예약 빈자리: keyword 가 나타나거나 gone(기본 '마감|매진|예약 불가')이 사라지면), ticket(티켓 오픈: open_at 'yyyy-MM-dd HH:mm' 10분 전 알림 + '오픈 예정' 표시가 사라지거나 keyword(예: 예매하기)가 나타나면), text(keyword 나타남/gone 사라짐). 예매·결제는 하지 않고 알리기만",
                JSONObject().put("url", s("지켜볼 화면 주소. price·restock 은 반드시 그 상품의 상품 화면 주소(검색 결과·목록 화면 주소는 거절된다)")).put("title", s("이름"))
                    .put("kind", JSONObject().put("type", "string").put("enum", JSONArray(listOf("price", "restock", "slot", "ticket", "text"))))
                    .put("keyword", s("나타나면 알릴 글자('|'로 여러 개)")).put("gone", s("사라지면 알릴 글자('|'로 여러 개)")).put("open_at", s("티켓 오픈 시각 yyyy-MM-dd HH:mm"))
                    .put("target_price", JSONObject().put("type", "integer")).put("now_price", JSONObject().put("type", "integer"))
                    .put("every_hours", JSONObject().put("type", "integer")), listOf("url", "title"))
    override fun label(a: JSONObject): String = "🔔 ${ToolText.t(R.string.t_lb_092)} · ${a.optString("title").take(20)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        PriceWatch.add(env.ctx, a.optString("title"), a.optString("url"), a.optInt("target_price", 0), a.optInt("now_price", 0), a.optInt("every_hours", 6).takeIf { it > 0 } ?: 6,
            a.optString("kind", "price"), a.optString("keyword"), a.optString("gone"), com.kekestudio.kimchi.friends.Meet.parseTime(a.optString("open_at")) ?: 0L)
}
