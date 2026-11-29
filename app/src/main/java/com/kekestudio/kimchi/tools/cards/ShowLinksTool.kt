package com.kekestudio.kimchi.tools.cards

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `show_links` 하나만 한다 */
class ShowLinksTool : AgentTool {
    override val name = "show_links"
    override fun schema(): JSONObject = fn("show_links", "검색·뉴스 결과를 예쁜 카드 목록으로 보여 주기(3~6개). browser_read 의 →주소를 그대로 쓴다",
                JSONObject().put("title", s("카드 제목(예: 오늘 주요 뉴스)"))
                    .put("items", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties", JSONObject()
                        .put("title", s("제목")).put("source", s("언론사·사이트")).put("time", s("시간(예: 1시간 전)"))
                        .put("summary", s("한두 줄 요약")).put("url", s("주소"))))),
                listOf("items"))
    override fun label(a: JSONObject): String = "📰 ${ToolText.t(R.string.t_lb_045)} · ${ToolText.t(R.string.t_n_items, a.optJSONArray("items")?.length() ?: 0)}"
    override fun run(env: ToolEnv, a: JSONObject): String = run {
        val items = a.optJSONArray("items") ?: JSONArray()
        if (items.length() == 0) "결과가 없음" else {
        val card = JSONObject().put("type", "links").put("title", a.optString("title")).put("items", items)
        // 같은 링크를 담은 카드가 이미 있으면(자료 도구가 붙인 뉴스 카드 등) 새로 붙이지 않고 그 자리를 바꾼다 — 같은 카드가 두 장 나오던 것
        val dup = sameLinks(env.cards, items)
        if (dup >= 0) env.cards.put(dup, card) else env.cards.put(card)
        "결과 카드를 보여 줬음"
        }
    }

    companion object {
        private fun key(u: String) = u.substringBefore("#").trimEnd('/').removePrefix("https://").removePrefix("http://").removePrefix("www.").removePrefix("m.").removePrefix("n.")
        /** cards 안에서 items 와 주소가 하나라도 겹치는 링크 카드의 자리(없으면 -1) */
        fun sameLinks(cards: JSONArray, items: JSONArray): Int {
            val mine = (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optString("url")?.takeIf { u -> u.isNotBlank() }?.let(::key) }.toSet()
            if (mine.isEmpty()) return -1
            for (i in 0 until cards.length()) { val c = cards.optJSONObject(i) ?: continue
                if (c.optString("type") != "links") continue
                val its = c.optJSONArray("items") ?: continue
                if ((0 until its.length()).any { key(its.optJSONObject(it)?.optString("url").orEmpty()) in mine }) return i }
            return -1
        }
    }
}
