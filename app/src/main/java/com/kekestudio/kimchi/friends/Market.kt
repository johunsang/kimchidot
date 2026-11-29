package com.kekestudio.kimchi.friends

import android.content.Context
import org.json.JSONObject

/**
 * 김치 스킬 마켓(relay.gimchi.app 의 /v1/market/… 주소): 내 스킬을 개인정보 없이 올리고, 남의 스킬을 인기순으로 보고 받고 평가한다.
 * 올리기 전에 폰에서 한 번(sanitize·privacyIssue), 서버에서 한 번 더 거른다. 받은 스킬은 from="마켓" — 내 폰에서만 돌고 결제·발송은 늘 사용자 확인.
 */
object Market {
    /** 올릴 글에서 그때그때 값 지우기: 주소의 ? 뒤, 긴 숫자, "부탁:" 줄의 원문은 ask 로 따로 가므로 뺀다 */
    fun sanitize(steps: String): String = steps.lines().filterNot { it.trim().startsWith("부탁:") }.joinToString("\n") {
        it.replace(Regex("(https?://[^\\s?#]+)[?#][^\\s)]*"), "$1").replace(Regex("\\d{7,}"), "…").trim()
    }.trim()

    fun list(ctx: Context, sort: String = "popular"): List<JSONObject> {
        Friends.ensureRegistered(ctx)
        val a = Friends.call(ctx, "GET", "/v1/market/list" + if (sort == "new") "?sort=new" else "").optJSONArray("skills") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    /** 내 스킬 올리기 → 마켓 번호. 개인정보가 있으면 예외(이유) */
    fun publish(ctx: Context, name: String): String {
        val o = Skills.byName(ctx, name) ?: error("그런 스킬 없음")
        val steps = sanitize(o.optString("steps")); val desc = o.optString("desc").take(200)
        Skills.privacyIssue(listOf(name, steps, desc, o.optString("ask")).joinToString("\n"))?.let { error("${it}가 들어 있어 올리지 않았어요") }
        Friends.ensureRegistered(ctx)
        val r = Friends.call(ctx, "POST", "/v1/market/publish", JSONObject().put("name", o.optString("name")).put("emoji", o.optString("emoji"))
            .put("desc", desc).put("steps", steps).put("ask", o.optString("ask")))
        r.optString("error").takeIf { it.isNotEmpty() }?.let { error(it) }
        return r.optString("id").also { Skills.mark(ctx, name, "mid", it) }
    }

    /** 받기: 내 스킬로 저장(from=마켓) */
    fun take(ctx: Context, id: String): String {
        val r = Friends.call(ctx, "POST", "/v1/market/get", JSONObject().put("id", id))
        val name = r.optString("name")
        Skills.add(ctx, name, r.optString("desc"), r.optString("steps"), "마켓", r.optString("emoji"), r.optString("ask"))
        Skills.mark(ctx, name, "mid", id)
        return name
    }

    fun rate(ctx: Context, name: String, good: Boolean) {
        val mid = Skills.byName(ctx, name)?.optString("mid").orEmpty(); if (mid.isEmpty()) return
        Friends.call(ctx, "POST", "/v1/market/rate", JSONObject().put("id", mid).put("good", good)); Skills.mark(ctx, name, "my", if (good) 1 else -1)
    }

    fun report(ctx: Context, id: String) { Friends.call(ctx, "POST", "/v1/market/report", JSONObject().put("id", id)) }
    fun remove(ctx: Context, name: String) {
        val mid = Skills.byName(ctx, name)?.optString("mid").orEmpty(); if (mid.isEmpty()) return
        Friends.call(ctx, "POST", "/v1/market/remove", JSONObject().put("id", mid)); Skills.mark(ctx, name, "mid", "")
    }
}
