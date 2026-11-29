package com.kekestudio.kimchi.tools.gifticon

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `gifticon`: 기프티콘 지갑(넣기·찾기·썼음·지우기). 사진은 photo_look 으로 먼저 보고 글자를 text 로 넘긴다 */
class GifticonTool : AgentTool {
    override val name = "gifticon"
    override fun schema(): JSONObject = fn(name,
        "🎁 기프티콘 지갑(폰에만 보관). action=add: 기프티콘 사진을 photo_look 으로 보고 읽은 글자 전부를 text 에(브랜드·상품·만료일·바코드를 앱이 뽑음, 읽은 값이 있으면 brand·item·expires 도), 만료 3일·1일 전 알림이 자동으로 걸림. " +
            "action=list: query(브랜드·줄임말 '스벅' 등)로 찾기, 남은 날 순. action=use|delete: id. 결과는 show_info 카드로",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("add", "list", "use", "delete"))))
            .put("text", s("사진에서 읽은 글자 전부(add)")).put("brand", s("브랜드")).put("item", s("상품 이름"))
            .put("expires", s("만료일 yyyy-MM-dd")).put("code", s("바코드 번호")).put("photo", s("사진 주소 content://(있으면)"))
            .put("query", s("찾을 브랜드·상품(list)")).put("id", s("기프티콘 id(use·delete)"))
            .put("include_used", JSONObject().put("type", "boolean")),
        listOf("action"))
    override fun label(a: JSONObject) = "🎁 ${ToolText.t(R.string.t_lb_025)} · " + when (a.optString("action")) { "add" -> ToolText.t(R.string.t_lb_026); "use" -> ToolText.t(R.string.t_lb_027); "delete" -> ToolText.t(R.string.t_lb_028); else -> "${ToolText.t(R.string.t_lb_029)} ${a.optString("query")}" }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        return when (a.optString("action")) {
            "add" -> {
                val text = a.optString("text")
                val brand = a.optString("brand").ifBlank { null }?.let { Gifticons.parseBrand(it) ?: it } ?: Gifticons.parseBrand(text)
                val expires = a.optString("expires").ifBlank { null }?.let { Gifticons.parseExpiry(it) ?: it } ?: Gifticons.parseExpiry(text)
                val item = a.optString("item").ifBlank { null } ?: Gifticons.parseItem(text, brand)
                val code = a.optString("code").filter { it.isDigit() }.ifBlank { null } ?: Gifticons.parseCode(text)
                if (brand == null && item == null) return "기프티콘 글자를 못 읽었음(브랜드·상품 없음). 사진을 다시 보거나 사용자에게 물어볼 것"
                val o = Gifticons.add(ctx, JSONObject().put("brand", brand ?: "").put("item", item ?: "").put("expires", expires ?: "")
                    .put("code", code ?: "").put("photo", a.optString("photo")))
                val left = expires?.let { Gifticons.daysLeft(it) }
                // 넣은 것을 카드로 바로 보여 준다(비서가 카드를 빼먹고 말로만 답하던 것)
                if (env.cards.length() < 3) env.cards.put(JSONObject().put("type", "info").put("icon", "🎁").put("title", listOf(brand, item).filterNotNull().joinToString(" ").ifBlank { "기프티콘" })
                    .put("rows", JSONArray().put(JSONObject().put("label", "만료").put("value", (expires ?: "모름") + (left?.let { if (it < 0) " (지남)" else " (D-$it)" } ?: "")))
                        .put(JSONObject().put("label", "바코드").put("value", code ?: "없음"))))
                "넣었음: ${o.optString("id")} ${brand ?: ""} ${item ?: ""} · 만료 ${expires ?: "모름(사용자에게 확인)"}" +
                    (left?.let { if (it < 0) " (이미 지남)" else " (D-$it, 3일·1일 전 알림)" } ?: "")
            }
            "use", "delete" -> {
                val id = a.optString("id"); val all = Gifticons.all(ctx); var hit: JSONObject? = null
                val keep = JSONArray()
                for (i in 0 until all.length()) {
                    val o = all.getJSONObject(i)
                    if (o.optString("id") == id) { hit = o; if (a.optString("action") == "use") keep.put(o.put("used", true)) } else keep.put(o)
                }
                if (hit == null) return "그 id 의 기프티콘이 없음. list 로 먼저 확인"
                Gifticons.save(ctx, keep)
                if (a.optString("action") == "use") "썼음으로 표시: ${hit.optString("brand")} ${hit.optString("item")}" else "지웠음"
            }
            else -> {
                val q = a.optString("query"); val all = Gifticons.all(ctx); val list = ArrayList<JSONObject>()
                for (i in 0 until all.length()) {
                    val o = all.getJSONObject(i)
                    if (o.optBoolean("used") && !a.optBoolean("include_used")) continue
                    if (Gifticons.matches(o, q)) list.add(o)
                }
                if (list.isEmpty()) return if (all.length() == 0) "(지갑이 비어 있음 — 기프티콘 사진을 보여 주면 넣어 둘게요)" else "(‘$q’ 기프티콘 없음, 전체 ${all.length()}개)"
                list.sortedBy { it.optString("expires").ifEmpty { "9999" } }.joinToString("\n") { o ->
                    val left = Gifticons.daysLeft(o.optString("expires"))
                    "${o.optString("id")} · ${o.optString("brand")} ${o.optString("item")} · 만료 ${o.optString("expires").ifEmpty { "모름" }}" +
                        (if (left == 9999) "" else if (left < 0) " (지남)" else " (D-$left)") + (if (o.optBoolean("used")) " · 씀" else "") +
                        (if (o.optString("photo").isNotEmpty()) " · 사진 ${o.optString("photo")}" else "")
                }
            }
        }
    }
}
