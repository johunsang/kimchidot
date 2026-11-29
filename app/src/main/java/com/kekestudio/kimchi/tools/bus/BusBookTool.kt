package com.kekestudio.kimchi.tools.bus

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.content.Context
import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.life.LifeDates
import com.kekestudio.kimchi.tools.life.LifeStore
import com.kekestudio.kimchi.tools.movie.SeatPick
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** 버스 사이트 공개 배차 받기: 코버스는 세션 쿠키가 있어야 답을 줘서 쿠키를 들고 다닌다 */
object BusHttp {
    private val jar = object : CookieJar {
        private val m = mutableMapOf<String, List<Cookie>>()
        @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) { m[url.host] = (m[url.host].orEmpty().filter { c -> cookies.none { it.name == c.name } } + cookies) }
        @Synchronized override fun loadForRequest(url: HttpUrl): List<Cookie> = m[url.host].orEmpty()
    }
    private val http = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).cookieJar(jar).build()
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130 Safari/537.36"
    fun get(url: String): String = http.newCall(Request.Builder().url(url).header("User-Agent", UA).build()).execute().use { it.body?.string().orEmpty() }
    fun post(url: String, form: Map<String, String>): String {
        val body = form.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
        return http.newCall(Request.Builder().url(url).header("User-Agent", UA).header("X-Requested-With", "XMLHttpRequest")
            .post(body.toRequestBody("application/x-www-form-urlencoded; charset=utf-8".toMediaType())).build()).execute().use { it.body?.string().orEmpty() }
    }
}

/** 버스 예매 로그인 확인: 코버스는 🔗 연결에서 배운 로그인 쿠키, 없으면 화면의 '로그아웃' 글자로 본다. 티머니 시외는 사이트에 로그인이 없다(비회원 예매) */
object BusLogin {
    const val KOBUS_SITE = "코버스 (고속버스 예매)"
    const val TX_SITE = "티머니 시외버스 (비회원 예매)"
    fun learned(ctx: Context): Boolean {
        val learned = runCatching { JSONObject(ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).getString("login_keys", "{}")!!).optJSONArray(KOBUS_SITE) }.getOrNull() ?: return false
        val keys = (0 until learned.length()).map { learned.getString(it) }
        val cm = android.webkit.CookieManager.getInstance()
        val names = runCatching { cm.getCookie(BusData.KOBUS).orEmpty() }.getOrDefault("").split(";").map { it.substringBefore("=").trim() }.toSet()
        return keys.any { it in names }
    }
}

/** 도구 `bus_book`: 고속(코버스)·시외(티머니) 버스 배차 조회 → 고른 차의 좌석·인원까지 → 결제 화면에서 멈춤 */
class BusBookTool : AgentTool {
    override val name = "bus_book"
    override fun schema(): JSONObject = fn(name,
        "고속·시외버스 예매(시내버스·지하철 경로는 transit). action: search(from·to=도시나 터미널 이름, date=yyyy-MM-dd|오늘|내일|금요일|다음 주 토요일, part=새벽|아침|오전|점심|오후|저녁|밤 또는 after·before HH:mm, people, kind=all|express|intercity, grade=우등|일반|프리미엄: 배차를 카드로 보여 줌. 결과 번호 pick 으로 고른다) | start(pick, people: 로그인 확인 후 앱 안 브라우저로 그 차의 좌석 화면까지) | seats(people: 붙은 빈자리 N개를 누름) | check(좌석·결제 단계 확인, 결제 화면이면 멈춤). 결제·약관 동의·할인 버튼은 절대 누르지 않는다. 캡차·매크로 차단은 우회하지 말고 ask_user_help",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("search", "start", "seats", "check"))))
            .put("from", s("출발 도시·터미널(예: 서울, 동서울)")).put("to", s("도착 도시·터미널(예: 대전)"))
            .put("date", s("가는 날")).put("part", s("시간대 말(저녁 등)")).put("after", s("HH:mm 이후 출발")).put("before", s("HH:mm 이전 출발"))
            .put("people", JSONObject().put("type", "integer").put("description", "인원(어른)"))
            .put("kind", JSONObject().put("type", "string").put("enum", JSONArray(listOf("all", "express", "intercity"))))
            .put("grade", s("등급 거르기(우등|일반|프리미엄)")).put("pick", JSONObject().put("type", "integer").put("description", "search 결과 번호(1부터)")),
        listOf("action"))
    override fun label(a: JSONObject) = "🚌 ${ToolText.t(R.string.t_lb_052)} · ${a.optString("action")} ${a.optString("from")}${if (a.has("to")) "→" + a.optString("to") else ""}".trim()

    override fun run(env: ToolEnv, a: JSONObject): String = when (a.optString("action")) {
        "search" -> search(env, a)
        "start" -> start(env, a)
        "seats" -> seats(a.optInt("people", LifeStore.obj(env.ctx, LAST).optInt("people", 1)))
        "check" -> check()
        else -> "action 은 search|start|seats|check"
    }

    // ---------- 배차 조회 ----------

    private fun kobusRoutes(ctx: Context): Pair<List<Terminal>, Set<String>> {
        val c = LifeStore.obj(ctx, "bus_kobus_routes"); val today = LocalDate.now().toString()
        val raw = if (c.optString("day") == today && BusData.kobusRoutes(c.optString("data")).first.isNotEmpty()) c.optString("data") else {
            BusHttp.get("${BusData.KOBUS}/oprninf/alcninqr/oprnAlcnPage.do")
            BusHttp.post("${BusData.KOBUS}/oprninf/alcninqr/oprnAlcnInqr.ajax", emptyMap()).also {
                if (BusData.kobusRoutes(it).first.isNotEmpty()) LifeStore.putObj(ctx, "bus_kobus_routes", JSONObject().put("day", today).put("data", it))
            }
        }
        return BusData.kobusRoutes(raw)
    }

    private fun express(ctx: Context, from: String, to: String, date: LocalDate, notes: MutableList<String>): List<Bus> {
        val (terms, pairs) = kobusRoutes(ctx)
        val deps = BusData.match(terms, from); val arrs = BusData.match(terms, to)
        val tried = deps.flatMap { d -> arrs.map { d to it } }.filter { (d, r) -> "${d.code}>${r.code}" in pairs }.take(4)
        if (tried.isEmpty()) { notes.add("고속: ${from}→${to} 노선 없음"); return emptyList() }
        BusHttp.get("${BusData.KOBUS}/oprninf/alcninqr/oprnAlcnPage.do")
        val ymd = date.toString().replace("-", "")
        return tried.flatMap { (d, r) ->
            runCatching { BusData.kobusBuses(BusHttp.post("${BusData.KOBUS}/oprninf/alcninqr/readAlcnSrch.ajax",
                mapOf("deprCd" to d.code, "deprNm" to d.name, "arvlCd" to r.code, "arvlNm" to r.name, "crchDeprArvlYn" to "N",
                    "deprDtm" to ymd, "busClsCd" to "0", "prmmDcYn" to "N")), d.name, r.name) }
                .getOrElse { notes.add("고속 ${d.name}→${r.name}: 받기 실패"); emptyList() }
        }
    }

    private fun txSearch(word: String, pre: String) = BusData.txTerminals(BusHttp.post("${BusData.TXBUS}/otck/readTrmlList.do",
        mapOf("cty_Bus_Area_Cd" to "", "trml_Nm" to word, "pre_Trml_Cd" to pre, "rtnGbn" to "01")))

    private fun intercity(from: String, to: String, date: LocalDate, after: String, people: Int, notes: MutableList<String>): List<Bus> {
        val deps = BusData.match(txSearch(BusData.word(from).take(4), ""), from, 2)
        val tried = deps.flatMap { d -> BusData.match(txSearch(BusData.word(to).take(4), d.code), to, 2).map { d to it } }.take(3)
        if (tried.isEmpty()) { notes.add("시외: ${from}→${to} 노선 없음"); return emptyList() }
        val t = (BusData.minutes(after) ?: 0).let { "%02d%02d00".format(it / 60, it % 60) }
        return tried.flatMap { (d, r) ->
            runCatching { BusData.txBuses(BusHttp.post("${BusData.TXBUS}/otck/readAlcnList.do",
                mapOf("depr_Trml_Cd" to d.code, "depr_Trml_Nm" to d.name, "arvl_Trml_Cd" to r.code, "arvl_Trml_Nm" to r.name,
                    "depr_Dt" to date.toString(), "bef_Aft_Dvs" to "D", "req_Rec_Num" to "40", "depr_Time" to t,
                    "ig" to people.coerceIn(1, 9).toString(), "im" to "0", "ic" to "0", "iv" to "0")), d.name, r.name, date.toString().replace("-", "")) }
                .getOrElse { notes.add("시외 ${d.name}→${r.name}: 받기 실패"); emptyList() }
        }
    }

    private fun search(env: ToolEnv, a: JSONObject): String {
        val from = a.optString("from").trim(); val to = a.optString("to").trim()
        if (from.isEmpty() || to.isEmpty()) return "from(출발)·to(도착)가 필요해요"
        val dateWord = a.optString("date")
        val date = LifeDates.parse(dateWord) ?: BusData.weekday(dateWord) ?: LocalDate.now()
        val part = BusData.part(a.optString("part") + " " + dateWord)
        val after = a.optString("after").ifBlank { part?.first.orEmpty() }; val before = a.optString("before").ifBlank { part?.second.orEmpty() }
        val people = a.optInt("people", 1).coerceIn(1, 9)
        val kind = a.optString("kind", "all")
        val notes = mutableListOf<String>()
        val all = mutableListOf<Bus>()
        if (kind != BusData.INTERCITY) all += runCatching { express(env.ctx, from, to, date, notes) }.getOrElse { notes.add("고속 조회 실패(${it.message?.take(40)})"); emptyList() }
        if (kind != BusData.EXPRESS) all += runCatching { intercity(from, to, date, after, people, notes) }.getOrElse { notes.add("시외 조회 실패(${it.message?.take(40)})"); emptyList() }
        val l = BusData.filter(all.distinctBy { "${it.kind}${it.depName}${it.arrName}${it.time}${it.company}" }, after, before, people, a.optString("grade")).take(12)
        LifeStore.putObj(env.ctx, LAST, JSONObject().put("people", people).put("buses", JSONArray(l.map { it.toJson() })))
        val dayName = "${date.monthValue}/${date.dayOfMonth}(${"월화수목금토일"[date.dayOfWeek.value - 1]})"
        if (l.isEmpty()) return "$dayName ${from}→${to} ${after.ifBlank { "" }}~${before} 조건에 맞는 버스 없음(남은 좌석 ${people}석 이상). ${notes.joinToString(" / ")}"
        if (env.cards.length() < 3) env.cards.put(JSONObject().put("type", "info").put("icon", "🚌").put("title", "$from → $to · ${date.monthValue}/${date.dayOfMonth}(${date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, ToolText.locale())})")
            .put("subtitle", listOfNotNull(if (after.isNotBlank() || before.isNotBlank()) ToolText.t(R.string.t_bus_depart, "${after}~${before}") else null,
                ToolText.t(R.string.t_n_people, people), ToolText.t(R.string.t_bus_seats_basis)).joinToString(" · "))
            .put("rows", JSONArray(l.mapIndexed { i, b ->
                JSONObject().put("icon", if (b.kind == BusData.EXPRESS) "🚌" else "🚍")
                    .put("label", "${i + 1}. ${b.time} ${b.grade}\n${b.depName}→${b.arrName} · ${b.company}")
                    .put("value", "${BusData.won(b.fare)}\n" + ToolText.t(R.string.t_bus_left, "${b.rest}", "${b.total}") + " · ${BusData.dur(b.minutes)}")
            }))
            .put("note", ToolText.t(R.string.t_bus_note, "${l[0].time}", "$people")))
        return "배차 카드를 보여 줬음(🚌 고속=코버스, 🚍 시외=티머니). 사용자가 고르면 bus_book(action=start, pick=번호, people=$people)\n" +
            l.mapIndexed { i, b -> "${i + 1}. ${b.time} ${b.kind} ${b.grade} ${b.depName}→${b.arrName} ${b.company} ${b.fare}원 남은 ${b.rest}/${b.total} ${BusData.dur(b.minutes)}" }.joinToString("\n") +
            notes.takeIf { it.isNotEmpty() }?.joinToString(" / ", "\n참고: ").orEmpty()
    }

    // ---------- 예매 진행(앱 안 브라우저) ----------

    /** 화면이 바뀌어 다 그려질 때까지(표시 → 사라짐 → readyState complete) */
    private fun waitNext(secs: Int = 15) {
        val end = System.currentTimeMillis() + secs * 1000
        var ok = 0   // 새 화면이 다 그려지고 글자가 나온 상태가 두 번 이어져야 끝
        while (System.currentTimeMillis() < end && ok < 2) {
            Thread.sleep(400)
            val r = Browser.evalJs("window.__kimchiMark?'old':(document.readyState+':'+((document.body&&document.body.innerText)||'').length)")
            ok = if (Regex("^complete:(\\d+)").find(r)?.groupValues?.get(1)?.toInt()?.let { it > 200 } == true) ok + 1 else 0
        }
        Thread.sleep(800)
    }
    private fun mark() = Browser.evalJs("window.__kimchiMark=1;'m'")
    private fun pageText() = Browser.evalJs("(document.body&&document.body.innerText||'').slice(0,3000)")

    private fun start(env: ToolEnv, a: JSONObject): String {
        val last = LifeStore.obj(env.ctx, LAST)
        val arr = last.optJSONArray("buses") ?: return "먼저 bus_book(action=search) 로 배차를 찾아야 해요"
        val pick = a.optInt("pick", 0)
        if (pick < 1 || pick > arr.length()) return "pick 은 1~${arr.length()} (search 결과 번호)"
        val b = Bus.of(arr.getJSONObject(pick - 1))
        val people = a.optInt("people", last.optInt("people", 1)).coerceIn(1, 9)
        last.put("people", people).put("picked", b.toJson()); LifeStore.putObj(env.ctx, LAST, last)
        val hhmm = b.time.replace(":", "")
        return if (b.kind == BusData.EXPRESS) {
            Browser.open("${BusData.KOBUS}/main.do")
            val on = BusLogin.learned(env.ctx) || pageText().contains("로그아웃")
            if (!on) return "코버스 로그인이 안 돼 있음 → 진행하지 않았음. 사용자에게 '로그인이 안 되어 있어요(🔗 연결 → 코버스)'라고만 짧게 답하고 끝낼 것(ask_user_help·browser_open 은 쓰지 않음)"
            mark()
            val r = Browser.evalJs(formJs("${BusData.KOBUS}/mrs/alcnSrch.do", "rotInfFrm", mapOf(
                "deprCd" to b.depCode, "deprNm" to b.depName, "arvlCd" to b.arrCode, "arvlNm" to b.arrName, "pathDvs" to "sngl", "pathStep" to "1",
                "crchDeprArvlYn" to "N", "deprDtm" to b.date, "deprDtmAll" to dotDate(b.date), "arvlDtm" to b.date, "arvlDtmAll" to "",
                "busClsCd" to "0", "abnrData" to "", "prmmDcYn" to "N", "tfrCd" to "", "tfrNm" to "", "tfrArvlFullNm" to "", "mainYn" to "Y")))
            waitNext()
            mark()
            val hit = clickJs("fnSatsChc", listOf("'${b.date}','${hhmm}00'"))
            if (hit != "ok") return "배차 목록에서 ${b.time} 차를 못 찾았어요($r/$hit). browser_read 로 목록을 보고 browser_click 으로 ${b.time} 차를 누를 것"
            waitNext()
            afterOpen(b, people)
        } else {
            Browser.open("${BusData.TXBUS}/main.do")
            mark()
            val r = Browser.evalJs(formJs("${BusData.TXBUS}/otck/readAlcnList.do", "", mapOf(
                "depr_Trml_Cd" to b.depCode, "depr_Trml_Nm" to b.depName, "arvl_Trml_Cd" to b.arrCode, "arvl_Trml_Nm" to b.arrName,
                "depr_Dt" to "${b.date.take(4)}-${b.date.substring(4, 6)}-${b.date.takeLast(2)}", "bef_Aft_Dvs" to "D", "req_Rec_Num" to "10",
                "depr_Time" to "${hhmm}00", "ig" to people.toString(), "im" to "0", "ic" to "0", "iv" to "0")))
            waitNext()
            mark()
            // 티머니는 차를 누르면 "출발일자가 M월 D일이 맞습니까?" 확인창이 뜬다 → 고른 날짜와 같을 때만 '예'(다른 확인창은 '아니오')
            val hit = clickJs("readSasFeeInf", listOf("'${hhmm}00'", "'${b.depCode}','${b.arrCode}'"),
                "출발일자가\\s*${b.date.substring(4, 6).toInt()}월\\s*${b.date.takeLast(2).toInt()}일이 맞습니까")
            if (hit != "ok") return "배차 목록에서 ${b.time} 차를 못 찾았어요($r/$hit). browser_read 로 목록을 보고 browser_click 으로 ${b.time} 차를 누를 것"
            waitNext()
            afterOpen(b, people)
        }
    }

    /** onclick 에 fn 이름과 모든 조각이 든 것 중 보이는 첫 것을 누른다. 티머니는 옛 prototype.js 가 배열 함수를 덮어써서 for 문만 쓴다 */
    private fun clickJs(fn: String, parts: List<String>, okConfirm: String = ""): String {
        repeat(3) { val r = clickOnce(fn, parts, okConfirm); if (r == "ok" || r == "none") return r; Thread.sleep(1500) }
        return clickOnce(fn, parts, okConfirm)
    }
    /** 확인창(confirm)이 뜨면 화면이 멈추므로, 누르는 동안만 okConfirm 에 맞는 날짜 확인에 '예', 나머지는 '아니오'로 답한다 */
    private fun clickOnce(fn: String, parts: List<String>, okConfirm: String): String = Browser.evalJs("(function(){var a=document.querySelectorAll('[onclick*=$fn]'),p=${JSONArray(parts)};" +
        "var hit=null,any=null;for(var i=0;i<a.length;i++){var o=a[i].getAttribute('onclick'),ok=true;for(var j=0;j<p.length;j++)if(o.indexOf(p[j])<0)ok=false;" +
        "if(!ok)continue;if(!any)any=a[i];var r=a[i].getBoundingClientRect();if(r.width>0&&r.height>0){hit=a[i];break}}hit=hit||any;" +
        "if(!hit)return 'none';hit.scrollIntoView({block:'center'});var oc=window.confirm,re=${JSONObject.quote(okConfirm)};" +
        "if(re)window.confirm=function(m){return new RegExp(re).test(m)};try{hit.click()}finally{window.confirm=oc}return 'ok'})()")

    private fun afterOpen(b: Bus, people: Int): String {
        val t = pageText()
        return when (BusStep.step(Browser.currentUrl(), t)) {
            "blocked" -> "자동 예매 방지(캡차·매크로 차단) 화면 → 우회하지 말고 ask_user_help 로 사용자에게 넘긴다"
            "seat" -> "${b.time} ${b.depName}→${b.arrName} ${b.grade} 좌석 선택 화면을 열었음. 다음: bus_book(action=seats, people=$people) → check. 결제 버튼은 누르지 않음\n화면 글: ${t.take(600)}"
            else -> "${b.time} 차를 눌렀음. browser_read 로 확인하고 좌석 화면이면 bus_book(action=seats, people=$people)\n화면 글: ${t.take(800)}"
        }
    }

    private fun dotDate(ymd: String): String = runCatching {
        val d = LocalDate.of(ymd.take(4).toInt(), ymd.substring(4, 6).toInt(), ymd.takeLast(2).toInt())
        "${d.year}. ${d.monthValue}. ${d.dayOfMonth}. ${"월화수목금토일"[d.dayOfWeek.value - 1]}"
    }.getOrDefault("")

    /** 사이트의 예매 조회 양식을 사람이 고른 값으로 채워 보낸다(양식이 없으면 같은 이름으로 만든다) */
    private fun formJs(action: String, formName: String, v: Map<String, String>): String {
        val o = JSONObject(); v.forEach { (k, x) -> o.put(k, x) }
        return "(function(){var v=$o;var f=${if (formName.isNotEmpty()) "document.forms['$formName']" else "null"};" +
            "if(!f){f=document.createElement('form');document.body.appendChild(f);}" +
            "for(var k in v){if(!v.hasOwnProperty(k))continue;var e=f.querySelector('[name=\"'+k+'\"]');if(!e){e=document.createElement('input');e.type='hidden';e.name=k;f.appendChild(e);}e.value=v[k];}" +
            "f.action='$action';f.method='post';f.removeAttribute('target');HTMLFormElement.prototype.submit.call(f);return 'sent'})()"
    }

    // ---------- 좌석·단계 ----------

    private fun seats(n0: Int): String {
        val n = n0.coerceIn(1, 9)
        // 인원(어른): 티머니는 fnTckSumInfo('ig','N')
        Browser.evalJs("(function(){var a=document.querySelectorAll('[onclick*=fnTckSumInfo]');for(var i=0;i<a.length;i++){if(a[i].getAttribute('onclick').indexOf(\"'ig','$n'\")>=0){a[i].click();return 'ok'}}return 'none'})()")
        Thread.sleep(500)
        val raw = Browser.evalJs(SEATS_JS)
        val o = runCatching { JSONObject(raw) }.getOrElse { return "좌석을 못 읽었어요($raw). browser_read 로 좌석 번호를 보고 browser_click 으로 직접" }
        val free = o.optJSONArray("free") ?: JSONArray()
        val seats = List(free.length()) { free.getJSONObject(it) }.map { SeatPick.Seat(it.getInt("i"), it.getDouble("x"), it.getDouble("y"), it.optString("t")) }
        if (seats.isEmpty()) return "빈자리 버튼을 못 찾았어요(좌석 ${o.optInt("total")}개). browser_read 로 보고 browser_click 으로 직접"
        val xs = o.optJSONArray("xs")?.let { x -> List(x.length()) { x.getDouble(it) } }.orEmpty().ifEmpty { seats.map { it.x } }
        val ys = o.optJSONArray("ys")?.let { y -> List(y.length()) { y.getDouble(it) } }.orEmpty().ifEmpty { seats.map { it.y } }
        // 버스는 앞자리가 좋다: 붙은 자리를 먼저, 없으면 앞에서부터 따로
        val pick = SeatPick.pick(seats, n, xs, ys).ifEmpty { seats.sortedWith(compareBy({ it.y }, { it.x })).take(n) }
        val clicked = Browser.evalJs("(function(){var l=window.__kimchiSeats||[];var ids=${JSONArray(pick.map { it.i })};var c=0;for(var k=0;k<ids.length;k++){var e=l[ids[k]];if(e){e.scrollIntoView({block:'center'});e.click();c++;}}return ''+c})()")
        Thread.sleep(800)
        return "좌석 ${pick.joinToString(", ") { it.label.ifBlank { "#${it.i}" } }} 를 눌렀음(${clicked}개). browser_read 로 선택·인원이 맞는지 확인하고 '선택 완료' 같은 다음 버튼까지만(결제·약관 동의 버튼은 누르지 않음). 그다음 bus_book(action=check)"
    }

    private fun check(): String {
        val end = System.currentTimeMillis() + 10000
        while (System.currentTimeMillis() < end && Browser.evalJs("document.readyState") != "complete") Thread.sleep(400)
        Thread.sleep(800)
        val t = Browser.evalJs("(function(){var s=document.body.innerText,a=document.querySelectorAll('iframe');for(var i=0;i<a.length;i++){try{s+='\\n'+a[i].contentDocument.body.innerText}catch(e){}}return s.slice(0,4000)})()")
        return when (BusStep.step(Browser.currentUrl(), t)) {
            "blocked" -> "자동 예매 방지(캡차·매크로 차단) 화면 → 우회하지 말고 ask_user_help 로 사용자에게 넘긴다"
            "payment" -> "결제 화면 도착 → 여기서 멈춤. 출발 시각·구간·좌석·인원·금액을 정리해 알려 주고 '🌐 화면에서 결제는 직접 눌러 주세요'라고 한다. 결제·약관 버튼은 누르지 않는다\n화면 글: ${t.take(1200)}"
            "seat" -> "좌석 선택 화면 → bus_book(action=seats, people=N), 고른 뒤 다음 단계 버튼(결제 버튼 아님)\n화면 글: ${t.take(800)}"
            else -> "아직 결제 화면 아님. browser_read 로 다음 단계를 진행\n화면 글: ${t.take(800)}"
        }
    }

    companion object {
        const val LAST = "bus_last_search"

        /** 좌석 버튼 모으기: 좌석 표시(글자·그림)가 있는 숫자 칸, 팔린 자리는 뺀다. 좌표는 문서 기준. 티머니의 옛 prototype.js 때문에 for 문·toJSON 끄기 */
        private val SEATS_JS = """
            (function(){
              var bad=/disabled|sold|finish|impossible|reserv|block|unable|occupied|soldout|cmpl|sel_no|selected|checked|\bon\b/i;
              var badImg=/disabled|sold|end|reserv|_on\.|select|cmpl|dim/i;
              var all=[],free=[],xs=[],ys=[];
              var a=document.querySelectorAll('a,button,label,li,span,div,td');
              for(var k=0;k<a.length;k++){
                var e=a[k];
                var c=(typeof e.className=='string'?e.className:'')||'';
                var img=e.querySelector('img');
                var hint=c+' '+(e.id||'')+' '+(e.getAttribute('onclick')||'')+' '+(e.getAttribute('data-seat')||'')+' '+(e.getAttribute('title')||'')+' '+(img?(img.alt||'')+' '+img.src:'');
                if(!/seat|sats|좌석|sit/i.test(hint)) continue;
                var t=(e.innerText||'').trim(); if(!/^\d{1,2}${'$'}/.test(t)) continue;
                if(!/^(A|BUTTON|LABEL)${'$'}/.test(e.tagName)&&e.querySelector('a,button,label')) continue;
                if(e.parentElement&&/^(A|BUTTON|LABEL)${'$'}/.test(e.parentElement.tagName)) continue;
                var r=e.getBoundingClientRect(); if(r.width<10||r.width>110||r.height<10||r.height>110) continue;
                var x=r.left+r.width/2+window.scrollX,y=r.top+r.height/2+window.scrollY; xs.push(x); ys.push(y);
                var p=e.parentElement,pc=(p&&typeof p.className=='string')?p.className:'';
                var inp=e.querySelector('input')||(e.htmlFor?document.getElementById(e.htmlFor):null)||(e.previousElementSibling&&e.previousElementSibling.tagName=='INPUT'?e.previousElementSibling:null);
                var dis=e.disabled||e.getAttribute('aria-disabled')==='true'||e.getAttribute('aria-selected')==='true'||bad.test(c)||bad.test(pc)||(img&&badImg.test(img.src))||(inp&&(inp.disabled||inp.checked))||/판매|불가|예약됨/.test(e.getAttribute('title')||'');
                if(!dis) free.push({i:all.length,x:x,y:y,t:t});
                all.push(e);
              }
              window.__kimchiSeats=all;
              var tj=Array.prototype.toJSON; delete Array.prototype.toJSON;
              var out=JSON.stringify({total:all.length,free:free,xs:xs,ys:ys});
              if(tj) Array.prototype.toJSON=tj;
              return out;
            })()
        """.trimIndent()
    }
}
