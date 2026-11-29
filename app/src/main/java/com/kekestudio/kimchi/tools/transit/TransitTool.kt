package com.kekestudio.kimchi.tools.transit

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.WebText
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `transit`: 버스·지하철 도착 정보와 자주 가는 정류장 기억 */
class TransitTool : AgentTool {
    override val name = "transit"
    override fun schema(): JSONObject = fn(name,
        "🚌 버스·지하철 도착. action=arrival: stop(정류장·역 이름, 또는 '회사 가는 버스'처럼 저장한 이름표), route(버스 번호·호선), kind(bus|subway, 모르면 비움). " +
            "action=save: label(예: 회사 가는 버스)·stop·route·kind 로 자주 가는 정류장 기억. action=list|remove(label). " +
            "action=open: target=bus|subway|map|route 로 카카오버스·카카오지하철·카카오맵 앱(없으면 카카오맵 웹)을 여는 카드, route 는 from·to(환승 길찾기). 막차·첫차는 arrival 결과나 web_search '역 막차 시간'. " +
            "방향·노선을 모르면 되묻지 말고 받은 도착 줄을 방면별로 모두 카드에 담는다. " +
            "출근 시간 도착 알림은 schedule_task(매일 평일 그 시각, '회사 가는 버스 도착 알려줘')로. 결과는 show_info 카드로, 지어내지 않는다",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("arrival", "save", "list", "remove", "open"))))
            .put("stop", s("정류장·역 이름 또는 저장한 이름표")).put("route", s("버스 번호·호선(있으면)"))
            .put("kind", s("bus | subway")).put("label", s("저장 이름표(save·remove)")).put("dir", s("방향·방면(있으면)"))
            .put("target", s("open: bus | subway | map | route")).put("from", s("길찾기 출발(비우면 내 위치)")).put("to", s("길찾기 도착")),
        listOf("action"))
    override fun label(a: JSONObject) = when (a.optString("action")) {
        "save" -> "🚏 ${ToolText.t(R.string.t_lb_072)} · ${a.optString("label")}"; "list" -> "🚏 ${ToolText.t(R.string.t_lb_073)}"; "remove" -> "🚏 ${ToolText.t(R.string.t_lb_074)}"; "open" -> "🗺️ ${ToolText.t(R.string.t_lb_075)} · ${a.optString("stop")}${a.optString("to")}"
        else -> "🚌 ${ToolText.t(R.string.t_lb_076)} · ${a.optString("stop")} ${a.optString("route")}".trim()
    }

    /** 카카오맵 웹에서 정류장·역 결과를 눌러 들어간 페이지(주소, 글자). 못 찾으면 null */
    private fun kakaoArrival(stop: String, kind: String): Pair<String, String>? {
        Browser.open(Transit.kakaoSearchUrl(stop))
        val want = if (kind == "subway") "subway|metro|station" else "bus"
        val href = Browser.evalJs(PICK_JS.replace("__WANT__", want)).trim().trim('"')
        android.util.Log.i("KB", "kakao pick $href")
        if (!href.startsWith("http")) return null
        val text = Browser.open(href)
        Thread.sleep(1500)
        return href to (text + "\n" + Browser.evalJs("(document.body&&document.body.innerText||'')"))
    }

    private val PICK_JS = """
        (function(){
          var re=new RegExp('__WANT__','i');
          var as=[].slice.call(document.querySelectorAll('a[href]'));
          var hit=as.find(function(a){return re.test(a.href)&&!/search|login|app\.|install|kakao\.com\/?$/.test(a.href)});
          return hit?hit.href:('none:'+as.slice(0,30).map(function(a){return a.href}).join(' '));
        })()
    """.trimIndent()

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        val favs = Transit.favs(ctx)
        when (a.optString("action")) {
            "save" -> {
                val stop = a.optString("stop").trim(); if (stop.isEmpty()) return "stop(정류장·역 이름)이 필요함"
                val label = a.optString("label").ifBlank { stop }
                val keep = JSONArray()
                for (i in 0 until favs.length()) favs.getJSONObject(i).let { if (it.optString("label") != label) keep.put(it) }
                keep.put(JSONObject().put("label", label).put("stop", stop).put("route", a.optString("route").trim())
                    .put("kind", Transit.kindOf(stop, a.optString("kind"))).put("dir", a.optString("dir").trim()))
                Transit.saveFavs(ctx, keep); return "기억했음: $label = $stop ${a.optString("route")}".trim()
            }
            "list" -> return if (favs.length() == 0) "(저장한 정류장 없음)" else
                (0 until favs.length()).joinToString("\n") { favs.getJSONObject(it).let { f -> "${f.optString("label")}: ${f.optString("stop")} ${f.optString("route")} (${f.optString("kind")})" } }
            "remove" -> {
                val keep = JSONArray(); var n = 0
                for (i in 0 until favs.length()) favs.getJSONObject(i).let { if (it.optString("label") == a.optString("label")) n++ else keep.put(it) }
                Transit.saveFavs(ctx, keep); return if (n > 0) "지웠음" else "그 이름표가 없음"
            }
        }
        // 도착·열기: 저장한 이름표면 그 정류장으로
        val said = a.optString("stop")
        val fav = Transit.resolve(favs, said)
        val stop = fav?.optString("stop") ?: said.trim()
        if (a.optString("action") == "open") {
            val target = a.optString("target").ifBlank { if (a.optString("to").isNotBlank()) "route" else Transit.kindOf(stop, fav?.optString("kind").orEmpty()) }
            if (target != "route" && stop.isEmpty()) return "stop 이 필요함"
            if (target == "route" && a.optString("to").isBlank()) return "to(도착지)가 필요함"
            val (title, url) = Transit.openLink(target, stop, a.optString("from"), a.optString("to")) { p ->
                runCatching { ctx.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false) }
            if (env.cards.length() >= 3) return "카드는 3개까지만"
            env.cards.put(JSONObject().put("type", "link").put("title", title).put("url", url))
            return "카드를 만들었음: $title ($url)"
        }
        if (stop.isEmpty()) return "어느 정류장·역인지 모름. 저장한 정류장도 없으니 사용자에게 물어볼 것(다음부터는 save 로 기억)"
        val route = a.optString("route").ifBlank { fav?.optString("route").orEmpty() }
        val dir = a.optString("dir").ifBlank { fav?.optString("dir").orEmpty() }
        val kind = Transit.kindOf(stop, a.optString("kind").ifBlank { fav?.optString("kind").orEmpty() })
        val head = (if (fav != null) "[${fav.optString("label")}] " else "") + "$stop ${route}".trim() + " · " + (if (kind == "subway") "지하철" else "버스") + "\n"
        if (kind == "subway") {
            val key = Transit.seoulKey(ctx)
            if (key.isNotEmpty()) {
                val lines = runCatching { Transit.parseSubway(WebText.raw(Transit.apiUrl(key, stop)), route, dir) }.getOrDefault(emptyList())
                if (lines.isNotEmpty()) return head + "서울 실시간 도착(열린데이터):\n" + lines.joinToString("\n")
            }
        }
        if (kind == "bus") Transit.dataGoKrKey(ctx).takeIf { it.isNotEmpty() }?.let { /* 공공데이터 버스 도착: 정류장 ID 가 필요해 아직 카카오맵 웹으로 */ }
        // 카카오맵 웹: 검색 → 정류장·역 페이지 → 실시간 도착 글자
        val kpage = runCatching { kakaoArrival(stop, kind) }.getOrNull()
        if (kpage != null) {
            val lines = Transit.arrivalLines(kpage.second, route)
            if (lines.isNotEmpty()) return head + "카카오맵 실시간 도착(화면 글자):\n" + lines.joinToString("\n") + "\n주소: ${kpage.first}"
        }
        val url = Transit.searchUrl(kind, stop, route)
        val page = Browser.open(url)
        val lines = Transit.arrivalLines(page, route)
        return head + (if (lines.isEmpty()) "도착 정보 줄을 못 찾음. 화면 글자(앞부분):\n" + (kpage?.second ?: page).take(1500)
            else "네이버 실시간 도착(화면 글자):\n" + lines.joinToString("\n")) + "\n주소: $url"
    }
}
