package com.kekestudio.kimchi.tools.delivery

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 도구 `parcel_track`: 운송장 번호로 택배사 공식 조회 화면을 열고 단계(시각·위치·상태)를 뽑는다. 비로그인.
 * 택배사를 모르면 네이버 검색 "운송장번호 택배"로 연다(화면 글자로 판단).
 */
class ParcelTrackTool : AgentTool {
    override val name = "parcel_track"
    override fun schema(): JSONObject = fn(name,
        "택배 조회: 택배사와 운송장 번호로 공식 조회 화면을 열어 배송 단계(시각·위치·상태)와 지금 상태를 JSON 으로. 택배사: CJ대한통운·우체국·롯데·로젠은 공식 화면, 한진·그 밖은 네이버 검색으로·쿠팡(쿠팡은 주문목록 delivery_orders 로). 결과는 show_deliveries 카드로(status=지금 상태, arrive=마지막 단계 시각·위치, track=조회 주소)",
        JSONObject().put("carrier", s("택배사 이름(모르면 빈칸)")).put("number", s("운송장 번호(숫자만)")), listOf("number"))
    override fun label(a: JSONObject) = "📦 ${ToolText.t(R.string.t_lb_124)} · ${a.optString("carrier")} ${a.optString("number").takeLast(4)}"

    fun urlFor(carrier: String, n: String): String = when {
        Regex("CJ|대한통운|씨제이", RegexOption.IGNORE_CASE).containsMatchIn(carrier) -> "https://trace.cjlogistics.com/next/tracking.html?wblNo=$n"
        Regex("우체국|epost|우편").containsMatchIn(carrier) -> "https://service.epost.go.kr/trace.RetrieveDomRigiTraceList.comm?sid1=$n&displayHeader=N"
        Regex("롯데").containsMatchIn(carrier) -> "https://www.lotteglogis.com/mobile/reservation/tracking/linkView?InvNo=$n"
        Regex("로젠").containsMatchIn(carrier) -> "https://www.ilogen.com/m/personal/trace/$n"
        else -> "https://m.search.naver.com/search.naver?query=" + URLEncoder.encode("$carrier 운송장 $n".trim(), "UTF-8")
    }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val n = a.optString("number").replace(Regex("[^0-9A-Za-z]"), "")
        if (n.length < 8) return "운송장 번호가 너무 짧음(8자리 이상)"
        val url = urlFor(a.optString("carrier"), n)
        val page = Browser.open(url)
        if (url.contains("search.naver.com")) return "택배사를 몰라 네이버 검색으로 열었음. 화면 글자에서 택배사·상태를 찾아 show_deliveries 로:\n" + page.take(3000)
        Thread.sleep(800)
        return Browser.evalJs(TRACK_JS)
    }

    private val TRACK_JS = """
        (function(){
          var txt=function(e){return e?(e.innerText||e.textContent||'').replace(/\s+/g,' ').trim():''};
          var TIME=/\d{4}[.\-\/]\s?\d{1,2}[.\-\/]\s?\d{1,2}|\d{1,2}[.\-\/]\d{1,2}\s+\d{1,2}:\d{2}|\d{1,2}:\d{2}/;
          var ST=/배송\s*완료|배달\s*완료|배송\s*출발|배달\s*준비|배송\s*중|간선\s*상차|간선\s*하차|터미널\s*입고|집하|접수|인수|발송|도착|상품\s*이동|출고|미배달/;
          var steps=[];
          document.querySelectorAll('table').forEach(function(tb){
            var heads=[].map.call(tb.querySelectorAll('thead th, tr:first-child th'),txt);
            tb.querySelectorAll('tbody tr, tr').forEach(function(tr){
              var cells=[].map.call(tr.querySelectorAll('td'),txt); if(cells.length<2) return;
              var t=cells.join(' | '); if(!TIME.test(t)) return;
              var row={}; heads.forEach(function(h,i){ if(cells[i]!==undefined && h) row[h]=cells[i] });
              var when=cells.filter(function(c){return TIME.test(c)}).join(' ');
              var status=(cells.find(function(c){return ST.test(c)&&c.length<40})||'');
              var place=(cells.find(function(c){return c!==status&&!TIME.test(c)&&/[가-힣]/.test(c)&&c.length<30})||'');
              steps.push({when:when.slice(0,30),status:status.slice(0,40),place:place,detail:t.slice(0,140)});
            });
          });
          if(!steps.length){
            document.querySelectorAll('li').forEach(function(li){ var t=txt(li); if(t.length>8&&t.length<200&&TIME.test(t)&&ST.test(t)) steps.push({when:(t.match(TIME)||[''])[0],status:(t.match(ST)||[''])[0],place:'',detail:t.slice(0,140)}) });
          }
          var body=txt(document.body);
          var none=/찾지 못했|조회된? 결과가 없|정보가 없|존재하지 않|확인되지 않|발송 준비중|잘못된/.test(body);
          var last=steps.length?steps[steps.length-1]:null, first=steps[0];
          /* 최신 줄이 위에 오는 화면도 있다: 날짜가 더 늦은 쪽을 지금 상태로 */
          if(first&&last&&first.when>last.when) last=first;
          return JSON.stringify({site:location.hostname,url:location.href,count:steps.length,now:last?last.status||last.detail:'',
            done:last?/완료/.test(last.status):false,not_found:!steps.length&&none,
            message:!steps.length?(body.match(/[^.。]{0,40}(찾지 못했|결과가 없|발송 준비중)[^.。]{0,30}/)||[''])[0]:'',steps:steps.slice(-15)});
        })()
    """.trimIndent()
}
