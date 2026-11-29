package com.kekestudio.kimchi.tools.shop

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.net.Uri
import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.ProductImages
import com.kekestudio.kimchi.phone.MediaIo
import com.kekestudio.kimchi.phone.PhoneActions
import com.kekestudio.kimchi.phone.Vision
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 도구 `similar_clothes`: 좋아하는 옷 사진과 비슷한 옷을 패션몰에서 찾아 비슷한 순·가격대별 상품 카드로 정리한다.
 * 1) 특징이 없으면 사진을 AI 에게 보여 주고(폰 안에서 줄인 사진 한 장만) 특징을 넣어 다시 부르게 한다
 * 2) 특징(종류·색·핏·소재·스타일)으로 검색어를 만들어 몰마다 검색 → 이름으로 비슷한 정도를 매긴다
 */
class SimilarClothesTool : AgentTool {
    override val name = "similar_clothes"

    private val MALLS = linkedMapOf(
        "무신사" to "https://www.musinsa.com/search/goods?keyword=Q",
        "29CM" to "https://www.29cm.co.kr/store/search?keyword=Q",
        "지그재그" to "https://zigzag.kr/search?keyword=Q",
        "에이블리" to "https://mobile.a-bly.com/search/search-result?query=Q",
        "쿠팡" to "https://www.coupang.com/np/search?q=Q",
        "네이버쇼핑" to "https://msearch.shopping.naver.com/search/all?query=Q",
    )

    private fun arr(desc: String) = JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", desc)

    override fun schema(): JSONObject = fn(name,
        "👗 좋아하는 옷 사진과 비슷한 옷 찾기(무신사·29CM·지그재그·에이블리·쿠팡·네이버쇼핑). '이 옷이랑 비슷한 거', '이런 스타일 옷 찾아줘'. " +
            "먼저 item 없이 source 만 주면 사진을 보여 준다 → 사진을 보고 item·colors·fit·material·style·details·gender 를 한국어 쇼핑 단어로 넣어 다시 부른다. " +
            "결과 카드(비슷한 순·가격대별)는 도구가 바로 만든다(show_products 다시 안 해도 됨). 1~2분 걸린다",
        JSONObject()
            .put("source", s("사진: attached(📎 첨부, 기본) | latest(갤러리 최신) | content://…"))
            .put("item", s("옷 종류 한 단어(셔츠·니트·가디건·자켓·코트·원피스·스커트·청바지·슬랙스 등)"))
            .put("colors", arr("주된 색 1~2개(네이비·베이지 등)"))
            .put("fit", s("핏(오버핏·슬림핏·와이드·크롭·레귤러)"))
            .put("material", s("소재(면·린넨·니트·데님·울·가죽·코듀로이 등)"))
            .put("style", s("스타일(캐주얼·미니멀·스트릿·빈티지·포멀·러블리 등)"))
            .put("details", arr("눈에 띄는 디테일(카라·브이넥·스트라이프·체크·단추·프린트 등)"))
            .put("gender", s("여성 | 남성 | 공용"))
            .put("budget_max", JSONObject().put("type", "integer").put("description", "이 값(원) 넘는 건 뺀다. 없으면 0"))
            .put("malls", arr("고를 몰(비우면 전부): " + MALLS.keys.joinToString(","))),
        emptyList())

    override fun label(a: JSONObject) =
        if (a.optString("item").isBlank()) "👗 ${ToolText.t(R.string.t_lb_050)}" else "👗 ${ToolText.t(R.string.t_lb_051)} · ${listOf(a.optJSONArray("colors")?.optString(0).orEmpty(), a.optString("item")).filter { it.isNotBlank() }.joinToString(" ")}"

    private fun list(a: JSONObject, k: String): List<String> = a.optJSONArray(k)?.let { j -> (0 until j.length()).map { j.optString(it) } }.orEmpty()

    override fun run(env: ToolEnv, a: JSONObject): String {
        val look = ClothesMatch.Look(a.optString("item"), list(a, "colors"), a.optString("fit"), a.optString("material"),
            a.optString("style"), list(a, "details"), a.optString("gender"))
        if (look.item.isBlank()) return showPhoto(env, a.optString("source", "attached").ifBlank { "attached" })

        val queries = ClothesMatch.queries(look)
        val want = list(a, "malls").filter { it in MALLS }
        val malls = if (want.isEmpty()) MALLS.keys.toList() else want
        val found = mutableListOf<ClothesMatch.Item>(); val miss = mutableListOf<String>()
        for ((i, m) in malls.withIndex()) {
            var got = 0
            for (q in queries) {
                Browser.status("👗 " + ToolText.t(R.string.t_bs_clothes, "$m", "$q", i + 1, malls.size))
                val items = search(m, q)
                if (items == null) { if (got == 0) miss += "$m(${lastWhy})"; break }
                items.forEach { found += it }; got += items.size
                if (got >= 6) break      // 넉넉하면 넓은 검색어는 건너뛴다
            }
        }
        val ranked = ClothesMatch.rank(found, look, a.optInt("budget_max", 0))
        if (ranked.isEmpty()) return JSONObject().put("검색어", JSONArray(queries)).put("모은_상품", found.size).put("못_본_곳", JSONArray(miss)).toString() +
            "\n→ 비슷한 옷을 못 찾았음. 지어내지 말고 검색어를 넓혀(색·핏 빼고 종류만) 한 번 더 부르거나 '못 찾았어요'라고 한 줄로"

        val top = ranked.take(5)
        env.cards.put(card(ToolText.t(R.string.t_sc_similar), top, look))
        val bands = ClothesMatch.byBand(ranked)
        if (bands.size >= 2) env.cards.put(card(ToolText.t(R.string.t_sc_bands), bands, look, withBand = true))
        val sum = ranked.groupBy { it.band }.entries.joinToString(" · ") { "${it.key} ${it.value.size}개" }
        return "비슷한 옷 카드 보여 줬음(검색어: ${queries.joinToString(" / ")}, 비슷한 것 ${ranked.size}개: $sum)" +
            (if (miss.isNotEmpty()) "\n못 본 곳: ${miss.joinToString(", ")}" else "") +
            "\n→ 말은 한두 줄: 사진 옷 특징 한 줄 + 못 본 곳 있으면 한 줄. 상품을 글로 다시 늘어놓지 않는다"
    }

    private fun showPhoto(env: ToolEnv, src: String): String {
        val at = PhoneActions.source(env.ctx, src, false) ?: return "볼 옷 사진이 없음. 📱 폰 → 🖼 사진·영상 으로 고르거나 file_pick(kind=images) 하게 한다"
        val url = MediaIo.dataUrl(env.ctx, Uri.parse(at.uri)) ?: return "사진을 읽지 못했음"
        Vision.add("옷 사진 ${at.name}", url)
        com.kekestudio.kimchi.phone.Attachments.freshForAi = false
        return "옷 사진을 다음 메시지에 붙였음. 사진 속 옷 한 벌(가장 크게 보이는 것)을 보고 similar_clothes 를 item·colors·fit·material·style·details·gender 를 넣어 다시 부를 것"
    }

    private var lastWhy = ""

    /** 몰 하나에서 검색 → 광고 뺀 상품(최대 8개). 못 읽으면 null */
    private fun search(mall: String, q: String): List<ClothesMatch.Item>? {
        val url = MALLS[mall]!!.replace("Q", URLEncoder.encode(q, "UTF-8"))
        runCatching { Browser.open(url) }
        Thread.sleep(2200)   // 패션몰은 화면을 늦게 그린다
        var raw = runCatching { Browser.products() }.getOrDefault("")
        var arr = parse(raw)
        if (arr == null || arr.length() == 0) { Thread.sleep(2000); raw = runCatching { Browser.products() }.getOrDefault(""); arr = parse(raw) }
        if (arr == null || arr.length() == 0) {
            lastWhy = when { raw.contains("보안 확인") -> "보안 확인"; raw.contains("로그인") -> "로그인 필요"; else -> "못 읽음" }
            return null
        }
        val out = mutableListOf<ClothesMatch.Item>()
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            if (p.optBoolean("ad")) continue
            p.put("source", mall)
            out += ClothesMatch.Item(p.optString("title"), p.optInt("price"), mall, p)
            if (out.size >= 8) break
        }
        return out
    }

    private fun parse(raw: String): JSONArray? = runCatching { JSONArray(raw.trim()) }.getOrNull()
        ?: runCatching { JSONObject(raw.trim()).let { it.optJSONArray("items") ?: it.optJSONArray("products") } }.getOrNull()

    private fun card(title: String, list: List<ClothesMatch.Scored>, look: ClothesMatch.Look, withBand: Boolean = false): JSONObject {
        val items = JSONArray()
        list.forEach { s ->
            val p = JSONObject((s.item.raw as? JSONObject)?.toString() ?: "{}")
            p.remove("id"); p.remove("ad")
            p.put("note", (if (withBand) "${ClothesMatch.bandShown(s.band)} · " else "") + ClothesMatch.why(s, look))
            ProductImages.fill(p)
            items.put(p)
        }
        return JSONObject().put("type", "products").put("title", title).put("items", items)
    }
}
