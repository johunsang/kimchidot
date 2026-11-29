package com.kekestudio.kimchi.tools.movie

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.content.Context
import android.webkit.CookieManager
import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 극장 로그인 확인: 🔗 연결에서 배운 로그인 쿠키(login_keys)가 있을 때만 로그인으로 본다 */
object MovieLogin {
    data class Site(val chain: String, val siteName: String, val hosts: List<String>, val booking: String)
    val SITES = listOf(
        Site(MovieData.MEGABOX, "메가박스 (영화 예매)", listOf("https://www.megabox.co.kr", "https://m.megabox.co.kr", "https://megabox.co.kr"), "https://m.megabox.co.kr/booking"),
        Site(MovieData.LOTTE, "롯데시네마 (영화 예매)", listOf("https://www.lottecinema.co.kr", "https://lottecinema.co.kr"), "https://www.lottecinema.co.kr/NLCMW/Ticketing"),
        Site(MovieData.CGV, "CGV (영화 예매)", listOf("https://cgv.co.kr", "https://www.cgv.co.kr", "https://m.cgv.co.kr"), "https://cgv.co.kr/"),
    )
    fun site(chain: String) = SITES.first { it.chain == chain }

    fun isOn(ctx: Context, s: Site): Boolean {
        val learned = runCatching {
            JSONObject(ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).getString("login_keys", "{}")!!).optJSONArray(s.siteName)
        }.getOrNull() ?: return false
        val keys = (0 until learned.length()).map { learned.getString(it) }
        val cm = CookieManager.getInstance()
        val names = s.hosts.flatMap { h -> runCatching { cm.getCookie(h).orEmpty() }.getOrDefault("").split(";").map { it.substringBefore("=").trim() } }.toSet()
        return keys.any { it in names }
    }
}

/** 화면 글로 단계 알기(단위 테스트용) */
object MovieStep {
    private val PAY = Regex("결제하기|결제 수단|결제수단|최종 결제|총 결제|결제 금액|결제금액|간편결제|신용카드|카카오페이|네이버페이|토스페이")
    private val SEAT = Regex("좌석 선택|좌석선택|SCREEN|스크린")
    private val BLOCK = Regex("자동입력 방지|보안문자|캡차|captcha|로봇이 아닙니다|비정상적인 접근|매크로", RegexOption.IGNORE_CASE)
    fun step(text: String) = when {
        BLOCK.containsMatchIn(text) -> "blocked"
        PAY.containsMatchIn(text) -> "payment"
        SEAT.containsMatchIn(text) -> "seat"
        else -> "other"
    }
    /** 김치가 절대 누르지 않는 버튼 글자 */
    val NEVER = Regex("결제|동의|약관|포인트|쿠폰|관람권|할인|구매")
}

/** 도구 `movie_book`: 극장 앱 안 브라우저 예매 진행(극장·영화·시간·인원·좌석) — 결제 화면에서 멈춘다 */
class MovieBookTool : AgentTool {
    override val name = "movie_book"
    override fun schema(): JSONObject = fn(name,
        "영화 예매 진행(앱 안 브라우저). action: start(chain=메가박스|롯데시네마|CGV: 로그인 확인 후 예매 화면을 연다. 이후 browser_read/click 으로 극장→영화→날짜→시간→인원) | seats(people: 좌석 화면에서 가운데 가까운 붙은 자리 N개를 골라 누름) | check(지금 화면이 좌석·결제 단계인지, 결제 화면이면 멈춤). 결제·포인트·쿠폰·약관 동의 버튼은 절대 누르지 않는다. 캡차·매크로 차단은 우회하지 말고 ask_user_help",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("start", "seats", "check"))))
            .put("chain", s("메가박스|롯데시네마|CGV")).put("people", JSONObject().put("type", "integer")),
        listOf("action"))
    override fun label(a: JSONObject) = "🎟️ ${ToolText.t(R.string.t_lb_006)} · ${a.optString("action")} ${a.optString("chain")}".trim()

    override fun run(env: ToolEnv, a: JSONObject): String { return when (a.optString("action")) {
        "start" -> {
            val chain = MovieData.chainOf(a.optString("chain")) ?: return "chain 은 메가박스|롯데시네마|CGV"
            val s = MovieLogin.site(chain)
            if (!MovieLogin.isOn(env.ctx, s)) "${chain} 로그인이 안 돼 있음 → 진행하지 않았음. 사용자에게 '${chain} 로그인해 주세요(🔗 연결에서)'라고만 짧게 답하고 이번 부탁을 끝낼 것(ask_user_help·browser_open 은 쓰지 않음)"
            else { Browser.open(s.booking); Thread.sleep(1500)
                "${chain} 예매 화면을 열었음. browser_read 로 보고 극장→영화→날짜→시간→인원 순서로 browser_click. 좌석 화면이 나오면 movie_book(action=seats, people=N), 그다음 check. 결제 화면에서는 멈추고 사용자에게 직접 결제하라고 한다" }
        }
        "seats" -> {
            val n = a.optInt("people", 1).coerceIn(1, 8)
            val raw = Browser.evalJs(SEATS_JS)
            val o = runCatching { JSONObject(raw) }.getOrElse { return "좌석을 못 읽었어요($raw). browser_read 로 좌석 번호를 보고 browser_click 으로 직접" }
            val free = o.optJSONArray("free") ?: JSONArray()
            val seats = List(free.length()) { free.getJSONObject(it) }.map { SeatPick.Seat(it.getInt("i"), it.getDouble("x"), it.getDouble("y"), it.optString("t")) }
            val xs = o.optJSONArray("xs")?.let { x -> List(x.length()) { x.getDouble(it) } } ?: seats.map { it.x }
            val ys = o.optJSONArray("ys")?.let { y -> List(y.length()) { y.getDouble(it) } } ?: seats.map { it.y }
            val pick = SeatPick.pick(seats, n, xs.ifEmpty { seats.map { it.x } }, ys.ifEmpty { seats.map { it.y } })
            if (pick.isEmpty()) "붙은 빈자리 ${n}개를 못 찾았어요(빈자리 ${seats.size}개). 떨어져 앉아도 되는지 사용자에게 묻기"
            else {
                val clicked = Browser.evalJs("(function(){var l=window.__kimchiSeats||[];var ids=${JSONArray(pick.map { it.i })};ids.forEach(function(i){var e=l[i];if(e){e.scrollIntoView({block:'center'});e.click();}});return 'ok'})()")
                Thread.sleep(800)
                "좌석 ${pick.joinToString(", ") { it.label.ifBlank { "#${it.i}" } }} 를 눌렀음($clicked). browser_read 로 선택됐는지 확인하고 다음 단계로(결제 버튼은 누르지 않음)"
            }
        }
        "check" -> {
            val t = Browser.evalJs("(function(){var s=document.body.innerText;[].forEach.call(document.querySelectorAll('iframe'),function(f){try{s+='\\n'+f.contentDocument.body.innerText}catch(e){}});return s.slice(0,4000)})()")
            when (MovieStep.step(t)) {
                "blocked" -> "자동 예매 방지(캡차·매크로 차단) 화면 → 우회하지 말고 ask_user_help 로 사용자에게 넘긴다"
                "payment" -> "결제 화면 도착 → 여기서 멈춤. 화면의 영화·극장·시간·좌석·금액을 정리해 알려 주고 '🌐 화면에서 직접 결제해 주세요'라고 한다. 결제·포인트·약관 버튼은 누르지 않는다\n화면 글: ${t.take(1200)}"
                "seat" -> "좌석 선택 화면 → movie_book(action=seats, people=N)"
                else -> "아직 결제 화면 아님. browser_read 로 다음 단계를 진행\n화면 글: ${t.take(800)}"
            }
        }
        else -> "action 은 start|seats|check"
    } }

    /** 좌석 버튼 모으기: 같은 출처 iframe 안까지, 비활성·판매된 자리는 뺀다. 좌표는 화면 기준 */
    private val SEATS_JS = """
        (function(){
          var docs=[document];[].forEach.call(document.querySelectorAll('iframe'),function(f){try{if(f.contentDocument)docs.push(f.contentDocument)}catch(e){}});
          var bad=/disabled|sold|finish|impossible|reserv|block|unable|occupied|soldout|exc|blank|empty-space|handicap|wheel|selected|on$/i;
          var all=[],free=[],xs=[],ys=[];
          docs.forEach(function(d){
            var off=(d===document)?{x:0,y:0}:(function(){var f=[].find.call(document.querySelectorAll('iframe'),function(x){try{return x.contentDocument===d}catch(e){return false}});var r=f?f.getBoundingClientRect():{left:0,top:0};return {x:r.left,y:r.top}})();
            d.querySelectorAll('button,a,div,span,li,td').forEach(function(e){
              var c=(e.className&&e.className.baseVal!==undefined?e.className.baseVal:e.className)||'';
              var hint=c+' '+(e.id||'')+' '+(e.getAttribute('data-seat')||'')+' '+(e.getAttribute('aria-label')||'');
              if(!/seat|좌석/i.test(hint)) return;
              var r=e.getBoundingClientRect(); if(r.width<8||r.width>70||r.height<8||r.height>70) return;
              if(e.querySelector('button,a')) return;
              var t=(e.innerText||e.getAttribute('aria-label')||'').trim(); if(t.length>12) return;
              var x=r.left+r.width/2+off.x, y=r.top+r.height/2+off.y; xs.push(x); ys.push(y);
              var dis=e.disabled||e.getAttribute('aria-disabled')==='true'||bad.test(c)||/판매|불가|선택불가/.test(e.getAttribute('title')||'');
              if(!dis){ free.push({i:all.length,x:x,y:y,t:t}); }
              all.push(e);
            });
          });
          window.__kimchiSeats=all;
          return JSON.stringify({total:all.length,free:free,xs:xs,ys:ys});
        })()
    """.trimIndent()
}
