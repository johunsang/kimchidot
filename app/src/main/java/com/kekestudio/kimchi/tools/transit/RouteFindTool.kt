package com.kekestudio.kimchi.tools.transit

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.Device
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/**
 * 도구 `route_find`: 대중교통 최단 경로 길찾기.
 * 네이버 지도 길찾기 웹 화면을 앱 안 브라우저로 '보이게' 열어 경로 목록과 경로마다 '상세보기' 글자를 읽고(RoutePlan 이 단계로 정리),
 * 카드 `route`(cards/RouteCard.kt: 후보 2~3개·단계·경로선 지도·지도 크게 보기)를 만든다. 집·회사는 MyPlaces(폰 안에만).
 */
class RouteFindTool : AgentTool {
    override val name = "route_find"
    override fun schema(): JSONObject = fn(name,
        "🧭 대중교통 길찾기(최단 경로·무엇을 타고 어디서 갈아타는지·지도). action=find: from(비우면 내 위치, '집'·'회사' 가능)·to(장소 이름·역·주소, '집'·'회사' 가능) → " +
            "빠른 순 경로 2~3개(시간·환승·요금·도보)와 단계(걷기·몇 호선 몇 번 출구·방면·몇 정거장·빠른환승·내리는 문·지금 도착)를 카드 route 로 보여 준다. 지도·단계가 카드에 다 있으니 show_map·show_info 를 따로 부르지 않는다. " +
            "action=save_place: place=home|work, name(장소 이름·주소) — '우리 집은 ○○', '회사는 ○○'. action=places: 저장한 집·회사. action=remove_place: place. " +
            "집·회사가 저장 안 됐으면 결과대로 사용자에게 물어보고 save_place 로 기억한다. 버스·지하철 도착만 물으면 transit",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("find", "save_place", "places", "remove_place"))))
            .put("from", s("출발: 비우면 내 위치. '집'·'회사' 또는 장소 이름")).put("to", s("도착: 장소 이름·역·주소, 또는 '집'·'회사'"))
            .put("place", s("save_place·remove_place: home | work")).put("name", s("save_place: 장소 이름·주소")),
        listOf("action"))

    override fun label(a: JSONObject) = when (a.optString("action")) {
        "save_place" -> "${MyPlaces.icon(a.optString("place"))} " + ToolText.t(R.string.t_lbm_save_x, MyPlaces.shown(a.optString("place")))
        "places" -> "🏠 ${ToolText.t(R.string.t_lb_069)}"; "remove_place" -> "🏠 ${ToolText.t(R.string.t_lb_028)}"
        else -> "🧭 ${ToolText.t(R.string.t_lb_071)} · ${a.optString("from").ifBlank { ToolText.t(R.string.t_lb_070) }} → ${a.optString("to")}"
    }

    private fun placeKey(a: JSONObject) = a.optString("place").let { if (it in MyPlaces.KEYS) it else MyPlaces.keyOf(it) }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        when (a.optString("action")) {
            "save_place" -> {
                val key = placeKey(a) ?: return "place 는 home 또는 work"
                val nm = a.optString("name").trim(); if (nm.isEmpty()) return "name(장소 이름·주소)이 필요함"
                val p = if (MyPlaces.isHere(nm)) Device.locationOrAsk(ctx)?.let { RoutePlan.Place(MyPlaces.label(key), it.first, it.second) } else locate(env, nm)
                p ?: return "‘$nm’ 위치를 못 찾음. 사용자에게 더 자세한 이름(동·건물·역)을 물어볼 것"
                MyPlaces.save(ctx, key, p.copy(name = nm.takeUnless { MyPlaces.isHere(it) } ?: MyPlaces.label(key)))
                return "${MyPlaces.label(key)} 저장했음(폰 안에만). 답에 주소를 길게 되풀이하지 말 것"
            }
            "places" -> return MyPlaces.KEYS.joinToString("\n") { k -> "${MyPlaces.label(k)}: ${MyPlaces.get(ctx, k)?.name ?: "(없음)"}" }
            "remove_place" -> { val k = placeKey(a) ?: return "place 는 home 또는 work"; MyPlaces.remove(ctx, k); return "${MyPlaces.label(k)} 지웠음" }
        }
        val from = point(env, a.optString("from")).getOrElse { return it.message ?: "출발지를 모름" }
        val to = point(env, a.optString("to")).getOrElse { return it.message ?: "도착지를 모름" }
        if (to.name == from.name) return "출발과 도착이 같음"
        return find(env, from, to)
    }

    /** 출발·도착 말 → 위치 */
    private fun point(env: ToolEnv, said: String): Result<RoutePlan.Place> {
        val t = said.trim()
        if (MyPlaces.isHere(t)) {
            if (Device.locationOff(env.ctx) && !Device.ensureLocation(env.ctx)) return Result.failure(Exception("폰 위치가 꺼져 있음. 사용자에게 위치를 켜 달라고 하거나 출발지를 물어볼 것"))
            val ll = Device.locationOrAsk(env.ctx) ?: return Result.failure(Exception("지금 위치를 모름. 출발지를 물어볼 것"))
            return Result.success(RoutePlan.Place("내 위치", ll.first, ll.second))
        }
        MyPlaces.keyOf(t)?.let { k ->
            val p = MyPlaces.get(env.ctx, k) ?: return Result.failure(Exception("${MyPlaces.label(k)}이(가) 저장 안 됨. 사용자에게 ${MyPlaces.label(k)} 위치(동·건물·역)를 묻고 route_find action=save_place 로 기억한 뒤 다시 찾을 것"))
            if (p.lat == 0.0) return Result.failure(Exception("${MyPlaces.label(k)} 위치 좌표가 없음. save_place 로 다시 저장"))
            return Result.success(RoutePlan.Place(MyPlaces.label(k), p.lat, p.lng))   // 이름은 '집'·'회사'만(주소를 화면·보고에 남기지 않는다)
        }
        return locate(env, t)?.let { Result.success(it) } ?: Result.failure(Exception("‘$t’ 위치를 못 찾음. 더 자세한 이름을 물어볼 것"))
    }

    /** 장소 이름 → 위치: 역·주소는 OpenStreetMap 검색, 가게·건물은 카카오맵 검색(앱 안 브라우저) */
    private fun locate(env: ToolEnv, q: String): RoutePlan.Place? {
        val simple = Regex("역$|정류장$|\\d+(번길|로|길)\\s*\\d|[시구군동읍면]$").containsMatchIn(q.trim())
        if (simple) MyPlaces.geocode(q)?.let { return it }
        val k = runCatching {
            val j = JSONObject(com.kekestudio.kimchi.tools.map.MapPlacesTool().run(env, JSONObject().put("query", q)))
            j.optJSONArray("places")?.optJSONObject(0)?.takeIf { it.optDouble("lat", 0.0) != 0.0 }
                ?.let { RoutePlan.Place(q, it.optDouble("lat"), it.optDouble("lng")) }
        }.getOrNull()
        return k ?: if (!simple) MyPlaces.geocode(q) else null
    }

    private fun find(env: ToolEnv, from: RoutePlan.Place, to: RoutePlan.Place): String {
        val url = RoutePlan.naverUrl(from, to)
        Browser.open(url)
        Browser.status("🧭 " + ToolText.t(R.string.t_bs_route, from.name, to.name))
        // 경로 목록이 그려질 때까지
        var n = 0
        val end = System.currentTimeMillis() + 15000
        while (System.currentTimeMillis() < end) {
            n = Browser.evalJs("document.querySelectorAll('button.btn_summary_detail').length").trim().toIntOrNull() ?: 0
            if (n > 0) break; Thread.sleep(600)
        }
        if (n == 0) {
            val t = Browser.evalJs("(document.body&&document.body.innerText||'').slice(0,800)")
            return "네이버 지도에서 경로 목록을 못 읽음(주소: $url). 화면 글자 앞부분: $t\n지어내지 말고 '지도 크게 보기'용 링크 카드로 안내할 것"
        }
        val sum = runCatching { JSONArray(Browser.evalJs(SUMMARY_JS).trim()) }.getOrDefault(JSONArray())
        val mins = (0 until sum.length()).map { RoutePlan.minutes(sum.getJSONObject(it).optString("min")) }
        val trs = (0 until sum.length()).map { sum.getJSONObject(it).optInt("rides", 1) }
        val pick = if (mins.isNotEmpty()) RoutePlan.pickFastest(mins, trs, 3) else (0 until minOf(3, n)).toList()
        val now = java.util.Calendar.getInstance().let { it.get(java.util.Calendar.HOUR_OF_DAY) * 60 + it.get(java.util.Calendar.MINUTE) }
        val routes = ArrayList<RoutePlan.Route>()
        // 환승역 위치 찾기는 느리다(OpenStreetMap, 1초 간격). 다음 경로를 읽는 동안 뒤에서 미리 찾고, 찾은 곳은 폰에 적어 둬 다음에는 바로 쓴다
        // (2026-11-15: 다 읽은 뒤 하나씩 찾느라 11초가 걸렸다)
        val ex = java.util.concurrent.Executors.newSingleThreadExecutor()
        val futs = HashMap<String, java.util.concurrent.Future<RoutePlan.Place?>>()
        val net = java.util.concurrent.atomic.AtomicInteger(0)
        fun ask(name: String) {
            val q = RoutePlan.geoQuery(name); if (q.length < 2 || futs.containsKey(q)) return
            val saved = MyPlaces.savedGeo(env.ctx, q)
            if (saved == null && futs.size >= 10) return
            futs[q] = ex.submit<RoutePlan.Place?> { saved ?: run { if (net.getAndIncrement() > 0) Thread.sleep(1100); MyPlaces.geocode(q, from)?.also { MyPlaces.saveGeo(env.ctx, q, it) } } }
        }
        for (i in pick) {
            Browser.status("🧭 " + ToolText.t(R.string.t_bs_route_detail, routes.size + 1))
            val before = Browser.evalJs(PANEL_JS)
            if (Browser.evalJs(CLICK_JS.replace("__I__", i.toString())) != "ok") continue
            var txt = ""
            val t0 = System.currentTimeMillis(); var again = false
            while (System.currentTimeMillis() < t0 + (if (routes.isEmpty()) 8000 else 5000)) {   // 첫 경로는 화면이 늦게 열린다
                Thread.sleep(300); txt = Browser.evalJs(PANEL_JS)
                if (txt.isNotEmpty() && txt != before && txt.contains("도착")) break
                // 화면이 준비되기 전에 누르면 안 열린다(첫 경로에서 5초를 버리던 것): 1.5초 안에 안 열리면 한 번 더 누른다
                if (!again && txt.isEmpty() && System.currentTimeMillis() > t0 + 1500) { again = true; Browser.evalJs(CLICK_JS.replace("__I__", i.toString())) }
            }
            val r = RoutePlan.parseDetail(txt)
            if (r.steps.isEmpty()) continue
            r.label = sum.optJSONObject(i)?.optString("label").orEmpty().ifBlank { r.label }
            r.start = from.name; r.end = to.name
            RoutePlan.fillTimes(r, now)
            routes.add(r)
            r.steps.filter { it.kind != "walk" }.forEach { ask(it.from); ask(it.to) }
        }
        ex.shutdown()
        if (routes.isEmpty()) return "경로 상세를 못 읽음(주소: $url). 지어내지 말 것"
        routes.sortWith(compareBy({ it.min }, { it.transfers }))
        // 지도 점: 출발 → 승차·하차(환승) → 도착. 위치는 OpenStreetMap 검색(최대 8곳, 1초 간격)
        Browser.status("🗺️ " + ToolText.t(R.string.t_bs_transfer))
        fun geo(name: String): RoutePlan.Place? = runCatching { futs[RoutePlan.geoQuery(name)]?.get(12, java.util.concurrent.TimeUnit.SECONDS) }.getOrNull()
        val cardRoutes = JSONArray()
        for ((k, r) in routes.withIndex()) {
            val pts = JSONArray().put(pt("출발", from.name, from.lat, from.lng, "#333333"))
            for ((no, s) in r.steps.filter { it.kind != "walk" }.withIndex()) {
                val c = RoutePlan.color(s)
                geo(s.from)?.let { pts.put(pt("승차", s.from, it.lat, it.lng, c).put("label", "${no + 1}")) }
                geo(s.to)?.let { pts.put(pt("하차", s.to, it.lat, it.lng, c).put("label", "${no + 1}")) }
            }
            pts.put(pt("도착", to.name, to.lat, to.lng, "#333333"))
            cardRoutes.put(r.toJson().put("pts", pts).put("colors", JSONArray(r.steps.map { RoutePlan.color(it) })))
        }
        val card = JSONObject().put("type", "route").put("title", "${from.name} → ${to.name}")
            .put("subtitle", ToolText.t(R.string.t_rf_sub, RoutePlan.fmt(now))).put("routes", cardRoutes)
            .put("naver", url).put("kakao", RoutePlan.kakaoUrl(from, to))
        if (env.cards.length() < 3) env.cards.put(card)
        return "경로 카드(route)를 만들었음(빠른 순 ${routes.size}개, 지도·단계 포함). 답은 1~2줄로 제일 빠른 길 요약만:\n" +
            routes.joinToString("\n") { RoutePlan.brief(it) }
    }

    private fun pt(kind: String, name: String, lat: Double, lng: Double, color: String) =
        JSONObject().put("kind", kind).put("name", name).put("lat", lat).put("lng", lng).put("color", color)

    /** 경로 목록: 순서·이름표(최적·최소시간·최소환승)·시간·탈것 수 */
    private val SUMMARY_JS = """
        (function(){
          var li=[].slice.call(document.querySelectorAll('.list_pubtrans_directions_summary > li'));
          return JSON.stringify(li.map(function(x,i){
            var t=function(s){var e=x.querySelector(s);return e?e.innerText.trim():''};
            var rides=x.querySelectorAll('._pubtrans_directions_timeline_total_bar li:not(._adjust_visible_target_type_walking)').length;
            return {i:i,label:t('.label_recommend'),min:t('.wrap_time_taken').replace(/\s+/g,''),arrive:t('.pubtrans_base_info .base_info:not(.wrap_time_taken):not(.pubtrans_fare)'),fare:t('.pubtrans_fare'),rides:Math.max(0,rides-1)};
          }));
        })()
    """.trimIndent()

    /** i 번째 '상세보기' 누르기(상세 글자는 #sub_panel 에 그려진다) */
    private val CLICK_JS = "(function(){var b=document.querySelectorAll('button.btn_summary_detail')[__I__];if(!b)return 'no';b.scrollIntoView({block:'center'});b.click();return 'ok'})()"
    private val PANEL_JS = "(function(){var p=document.querySelector('#sub_panel');return p?p.innerText:''})()"
}
