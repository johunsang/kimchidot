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

/** 도구 `show_videos` 하나만 한다 */
class ShowVideosTool : AgentTool {
    override val name = "show_videos"
    override fun schema(): JSONObject = fn("show_videos", "영상 카드 보여 주기(3~6개). youtube_videos 결과 값을 그대로 옮긴다",
                JSONObject().put("title", s("카드 제목")).put("items", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties", JSONObject()
                    .put("title", s("영상 제목")).put("channel", s("채널")).put("meta", s("조회수·올린 때")).put("duration", s("길이"))
                    .put("url", s("영상 주소")).put("image", s("썸네일")).put("note", s("한 줄 추천 이유"))))), listOf("items"))
    override fun label(a: JSONObject): String = "🎬 ${ToolText.t(R.string.t_lb_044)} · ${ToolText.t(R.string.t_n_items, a.optJSONArray("items")?.length() ?: 0)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val items = a.optJSONArray("items") ?: JSONArray()
        if (items.length() == 0) return "영상이 없음"
        val urls = (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optString("url") }.filter { it.isNotBlank() }.toSet()
        for (index in env.cards.length() - 1 downTo 0) {
            val previous = env.cards.optJSONObject(index) ?: continue
            if (previous.optString("type") != "videos") continue
            val older = previous.optJSONArray("items") ?: continue
            if ((0 until older.length()).any { older.optJSONObject(it)?.optString("url") in urls }) {
                val seen = urls.toMutableSet()
                for (i in 0 until older.length()) older.optJSONObject(i)?.let { row ->
                    if (row.optString("url").isNotBlank() && seen.add(row.optString("url"))) items.put(row)
                }
                env.cards.remove(index)
            }
        }
        env.cards.put(JSONObject().put("type", "videos").put("title", a.optString("title")).put("items", items))
        return "영상 카드를 보여 줬음"
    }
}
