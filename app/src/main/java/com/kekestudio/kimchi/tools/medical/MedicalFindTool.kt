package com.kekestudio.kimchi.tools.medical

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.map.MapPlacesTool
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** 검색어·영업 상태 거르기(단위 테스트용으로 따로) */
object Medical {
    /** when: now(지금 진료 중) | night(야간) | holiday(휴일) */
    fun query(area: String, kind: String, `when`: String): String {
        val k = kind.trim().ifEmpty { "병원" }
        val night = `when` == "night"
        val q = when {
            night && k.contains("약국") -> "심야약국"
            night && (k.contains("소아") || k.contains("어린이")) -> "달빛어린이병원"
            night && k.contains("병원") -> "야간진료 병원"
            k.contains("응급") -> "응급실"
            else -> k
        }
        return "${area.trim()} $q".trim()
    }

    private val closed = Regex("마감|휴무|휴업|휴진|준비\\s*중|휴게|영업\\s*(종료|전)|진료\\s*(종료|전)|브레이크", RegexOption.IGNORE_CASE)

    fun isOpen(open: String, hours: String = ""): Boolean {
        if (closed.containsMatchIn(open)) return false
        return Regex("영업\\s*중|진료\\s*중|24시간").containsMatchIn(open) ||
            (open.isBlank() && hours.trim() in setOf("24시간", "24시간 영업", "24시간 진료"))
    }

    fun currentLookup(text: String): Boolean {
        val medical = Regex("약국|병원|소아과|의원|치과|클리닉|pharmac(y|ies)|clinic|hospital|藥局|藥房|药店|药房|医院|醫院|兒科|儿科|薬局|小児科|病院", RegexOption.IGNORE_CASE)
        val now = Regex("지금|현재|이 시간|문 ?연|open now|currently open|現在|现在|今開|今も", RegexOption.IGNORE_CASE)
        val otherAction = Regex("예약|전화해|전화해서|보내|문자로|내일|다음 주|tomorrow|book an|call (the|a)|明日|明天|預約|预约|予約", RegexOption.IGNORE_CASE)
        return medical.containsMatchIn(text) && now.containsMatchIn(text) && !otherAction.containsMatchIn(text)
    }

    /** map_places 결과 JSON 에서 지금 문 연 곳만 남기고 예약 찾기 주소를 붙인다 */
    fun filter(placesJson: String, openOnly: Boolean): JSONObject {
        val o = runCatching { JSONObject(placesJson) }.getOrElse { return JSONObject().put("count", 0).put("error", placesJson.take(200)) }
        val src = o.optJSONArray("places") ?: JSONArray()
        val out = JSONArray()
        for (i in 0 until src.length()) {
            val p = src.getJSONObject(i)
            if (openOnly && !isOpen(p.optString("open"), p.optString("hours"))) continue
            p.put("booking_search", "https://m.search.naver.com/search.naver?query=" + URLEncoder.encode(p.optString("name") + " 예약", "UTF-8"))
            out.put(p)
        }
        return JSONObject().put("count", out.length()).put("total_seen", src.length()).put("places", out)
    }
}

/** 도구 `medical_find`: 진료 중 병원·소아과·야간·휴일 약국 찾기 + 예약 페이지 안내 */
class MedicalFindTool : AgentTool {
    override val name = "medical_find"
    override fun schema(): JSONObject = fn(name,
        "병원·약국 찾기: 지금 진료 중인 병원·소아과·치과, 야간·휴일 약국, 달빛어린이병원, 응급실. 약국은 official_pharmacies(국립중앙의료원 영업 시간, 가까운 순), 응급실은 official_er(실시간 가용 병상)를 먼저 쓰고 출처를 밝힌다. 카카오맵 영업 상태로 거르고 공식 안내(응급의료포털 E-Gen·휴일지킴이약국) 주소를 함께 준다. 결과는 show_places/show_map, 예약은 place url·booking_search 를 link 카드로(예약 확정은 사람이)",
        JSONObject().put("area", s("동네·역 이름. 모르면 where_am_i 먼저"))
            .put("kind", s("사용자가 말한 진료과·종류 그대로(약국·병원·소아과·이비인후과·치과·피부과·응급실 등). 사용자가 과를 말하지 않았으면 '병원'으로 두고 내과 등으로 짐작하지 말 것"))
            .put("when", JSONObject().put("type", "string").put("enum", JSONArray(listOf("now", "night", "holiday"))))
            .put("open_only", JSONObject().put("type", "boolean").put("description", "지금 문 연 곳만(기본 true)")),
        listOf("area", "kind"))
    override fun label(a: JSONObject) = "🏥 ${ToolText.t(R.string.t_lb_096)} · ${a.optString("area")} ${a.optString("kind")}".trim()
    override fun run(env: ToolEnv, a: JSONObject): String {
        val q = Medical.query(a.optString("area"), a.optString("kind"), a.optString("when", "now"))
        val raw = MapPlacesTool().run(env, JSONObject().put("query", q))
        val r = Medical.filter(raw, a.optBoolean("open_only", true))
        env.places = r.optJSONArray("places") ?: JSONArray()
        // 공식 자료(데이터 서버): 약국은 지금 영업 시간인 곳(거리순), 응급실은 실시간 가용 병상
        val kind = a.optString("kind")
        if (kind.contains("약국")) com.kekestudio.kimchi.tools.data.PublicKr.pharmacies(env.ctx, a.optString("area"))?.let { r.put("official_pharmacies", it) }
        if (kind.contains("응급")) com.kekestudio.kimchi.tools.data.PublicKr.ers(env.ctx, a.optString("area"))?.let { r.put("official_er", it) }
        return r.put("query", q)
            .put("official", JSONArray()
                .put(JSONObject().put("title", "응급의료포털 E-Gen(문 연 병원·약국)").put("url", "https://www.e-gen.or.kr/"))
                .put(JSONObject().put("title", "휴일지킴이약국(대한약사회)").put("url", "https://www.pharm114.or.kr/")))
            .put("note", "영업 상태는 지도 표시 기준이라 다를 수 있음. 휴일·야간은 가기 전 전화 확인. 예약 확정은 사용자가 예약 페이지에서")
            .toString().take(6000)
    }
}
