package com.kekestudio.kimchi.tools.transit

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 버스·지하철 도착: 자주 가는 정류장(이름표 '회사 가는 버스' 등)을 폰에 기억하고,
 * 지하철은 서울 열린데이터 실시간 도착(키가 있으면), 없으면 네이버 검색 화면(공개 웹)의 실시간 도착 글자를 읽는다.
 */
object Transit {
    private const val KEY = "transit_favs"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun favs(ctx: Context): JSONArray = runCatching { JSONArray(sp(ctx).getString(KEY, "[]")) }.getOrDefault(JSONArray())
    fun saveFavs(ctx: Context, a: JSONArray) = sp(ctx).edit().putString(KEY, a.toString()).apply()
    /** 서울 열린데이터 광장 키(사용자가 설정에 넣으면) */
    fun seoulKey(ctx: Context) = sp(ctx).getString("seoul_api_key", "").orEmpty()
    /** 공공데이터포털 버스 도착 키(설정 칸) */
    fun dataGoKrKey(ctx: Context) = sp(ctx).getString("data_go_kr_key", "").orEmpty()

    /** "회사 가는 버스" 처럼 말한 것에 맞는 즐겨찾기: 이름표·정류장 이름 글자로 */
    fun resolve(favs: JSONArray, text: String): JSONObject? {
        val t = text.replace(" ", "")
        if (t.isEmpty()) return null
        var best: JSONObject? = null; var score = 0
        for (i in 0 until favs.length()) {
            val f = favs.optJSONObject(i) ?: continue
            val label = f.optString("label").replace(" ", ""); val stop = f.optString("stop").replace(" ", "")
            val s = when {
                label.isNotEmpty() && (t.contains(label) || label.contains(t)) -> 3
                label.isNotEmpty() && Regex("회사|출근|집|퇴근|학교").findAll(label).any { t.contains(it.value) } -> 2
                stop.isNotEmpty() && (t.contains(stop) || stop.contains(t)) -> 1
                else -> 0
            }
            if (s > score) { score = s; best = f }
        }
        return best
    }

    fun kindOf(stop: String, kind: String): String = when {
        kind == "bus" || kind == "subway" -> kind
        Regex("역$|호선|역\\s").containsMatchIn(stop.trim()) && !stop.contains("정류장") -> "subway"
        else -> "bus"
    }

    /** 역 이름: '강남역' → '강남' (서울 API 는 '역' 없이) */
    fun stationName(stop: String) = stop.trim().replace(Regex("\\s*\\d호선|\\s*(신분당|경의중앙|수인분당|공항철도)선?"), "").removeSuffix("역").trim()

    fun apiUrl(key: String, stop: String) = "http://swopenapi.seoul.go.kr/api/subway/$key/json/realtimeStationArrival/0/8/" +
        URLEncoder.encode(stationName(stop), "UTF-8")

    /** 서울 실시간 도착 JSON → 줄. line(예: 2호선)·dir(상행·하행·외선·내선·방면 글자)로 거른다 */
    fun parseSubway(json: String, line: String = "", dir: String = ""): List<String> {
        val a = runCatching { JSONObject(json).optJSONArray("realtimeArrivalList") }.getOrNull() ?: return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val ln = LINES[o.optString("subwayId")] ?: o.optString("subwayId")
            if (line.isNotBlank() && !ln.contains(line.replace(" ", ""))) continue
            val head = o.optString("trainLineNm")   // "성수행 - 역삼방면"
            if (dir.isNotBlank() && !(head + o.optString("updnLine")).contains(dir)) continue
            val sec = o.optString("barvlDt").toIntOrNull() ?: 0
            val msg = o.optString("arvlMsg2")
            val eta = if (sec > 0) "${sec / 60}분 ${sec % 60}초" else msg
            out.add("$ln $head · $eta${if (msg.isNotBlank() && sec > 0) " ($msg)" else ""}${if (o.optString("btrainSttus") == "급행") " 급행" else ""}")
        }
        return out
    }

    val LINES = mapOf("1001" to "1호선", "1002" to "2호선", "1003" to "3호선", "1004" to "4호선", "1005" to "5호선", "1006" to "6호선",
        "1007" to "7호선", "1008" to "8호선", "1009" to "9호선", "1063" to "경의중앙선", "1065" to "공항철도", "1067" to "경춘선",
        "1075" to "수인분당선", "1077" to "신분당선", "1092" to "우이신설선", "1093" to "서해선", "1081" to "경강선", "1032" to "GTX-A")

    fun searchUrl(kind: String, stop: String, route: String): String {
        val q = if (kind == "subway") "${stop.trim().let { if (it.endsWith("역")) it else it + "역" }} 실시간 도착" else "${stop.trim()} 정류장 ${route.trim()} 버스 도착".replace(Regex("\\s+"), " ")
        return "https://m.search.naver.com/search.naver?query=" + URLEncoder.encode(q.trim(), "UTF-8")
    }

    // ---- 카카오 연결 ----
    const val PKG_MAP = "net.daum.android.map"
    const val PKG_BUS = "com.kakao.bus"
    const val PKG_METRO = "com.kakao.metro"

    fun enc(s: String): String = URLEncoder.encode(s.trim(), "UTF-8")

    /** 카카오맵 웹 검색(앱 안 브라우저로 정류장·역 페이지를 찾을 때) */
    fun kakaoSearchUrl(stop: String) = "https://m.map.kakao.com/actions/searchView?q=" + enc(stop)

    /**
     * 열기 카드 주소: target=bus|subway|map|route. 앱이 깔려 있으면 그 앱(app:패키지 또는 kakaomap://), 없으면 카카오맵 웹.
     * 반환: 카드 제목 to 주소
     */
    fun openLink(target: String, stop: String, from: String, to: String, installed: (String) -> Boolean): Pair<String, String> = when (target) {
        "route" -> if (installed(PKG_MAP) && from.isBlank()) "카카오맵 길찾기 · $to" to "kakaomap://search?q=" + enc(to)
            else "카카오맵 길찾기 · ${from.ifBlank { "내 위치" }} → $to" to "https://map.kakao.com/?sName=${enc(from)}&eName=${enc(to)}"
        "bus" -> if (installed(PKG_BUS)) "카카오버스 열기 · $stop" to "app:$PKG_BUS"
            else if (installed(PKG_MAP)) "카카오맵 · $stop" to "kakaomap://search?q=" + enc(stop)
            else "카카오맵 웹 · $stop" to kakaoSearchUrl(stop)
        "subway" -> if (installed(PKG_METRO)) "카카오지하철 열기 · $stop" to "app:$PKG_METRO"
            else if (installed(PKG_MAP)) "카카오맵 · $stop" to "kakaomap://search?q=" + enc(stop)
            else "카카오맵 웹 · $stop" to kakaoSearchUrl(stop)
        else -> if (installed(PKG_MAP)) "카카오맵 · $stop" to "kakaomap://search?q=" + enc(stop) else "카카오맵 웹 · $stop" to kakaoSearchUrl(stop)
    }

    /** 화면 글자에서 도착 정보 줄만(곧 도착·N분·N번째 전·N정거장) — route 가 있으면 그 노선 줄을 앞에 */
    fun arrivalLines(text: String, route: String = ""): List<String> {
        val re = Regex("곧\\s*도착|\\d+\\s*분(\\s*\\d+\\s*초)?|\\d+\\s*(번째|정거장|정류장)\\s*전|전역\\s*출발|전역\\s*도착|진입|도착\\s*정보\\s*없|운행\\s*종료|차고지|출발\\s*대기|막차|첫차|도착예정|회차")
        val lines = text.lines().map { it.trim() }.filter { it.length in 2..120 && re.containsMatchIn(it) && !Regex("블로그|카페|지식iN|뉴스|광고|리뷰").containsMatchIn(it) }.distinct()
        val r = route.trim()
        return if (r.isEmpty()) lines.take(20) else (lines.filter { it.contains(r) } + lines.filterNot { it.contains(r) }).take(20)
    }
}
