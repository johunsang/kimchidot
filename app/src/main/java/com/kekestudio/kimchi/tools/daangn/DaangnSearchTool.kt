package com.kekestudio.kimchi.tools.daangn

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject
import java.net.URLEncoder

/** 도구 `daangn_search`: 당근 중고거래 검색(비로그인 웹)에서 글 제목·가격·동네·올린 시간·상태와 시세(최저·중간·최고)를 뽑는다. 읽기만 */
class DaangnSearchTool : AgentTool {
    override val name = "daangn_search"
    override fun schema(): JSONObject = fn(name,
        "당근 중고 검색: 물건 이름으로 당근 웹 검색을 열어 글(제목·가격·동네·시간·예약중/거래완료)과 시세(최저·중간·최고가)를 JSON 으로. 결과는 show_products(source='당근 · 동네')와 show_info(시세)로. 채팅·글 올리기는 하지 않는다(당근 앱으로 안내)",
        JSONObject().put("query", s("물건 이름(예: 아이패드 10세대)")), listOf("query"))
    override fun label(a: JSONObject) = "🥕 ${ToolText.t(R.string.t_lb_022)} · ${a.optString("query").take(20)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        Browser.open("https://www.daangn.com/kr/search/buy-sell/?q=" + URLEncoder.encode(a.optString("query"), "UTF-8"))
        Browser.evalJs("(function(){window.scrollBy(0, window.innerHeight*2);return 'ok'})()"); Thread.sleep(800)
        return Browser.evalJs(DAANGN_JS)
    }

    private val DAANGN_JS = """
        (function(){
          var txt=function(e){return e?(e.innerText||e.textContent||'').replace(/\s+/g,' ').trim():''};
          var ST=/^(예약중|거래완료|판매완료|나눔완료)$/;
          var out=[], seen={}, prices=[];
          document.querySelectorAll('a[href*="/buy-sell/"]').forEach(function(a){
            if(out.length>=20) return; var href=a.href; if(seen[href]||/search|\?/.test(a.getAttribute('href')||'')) return;
            var spans=[].map.call(a.querySelectorAll('span'),function(s){return txt(s)}).filter(function(x){return x&&x.length<120});
            var priceS=spans.find(function(x){return /^[\d,]+원$|^나눔$/.test(x)}); if(!priceS) return;
            var where=spans.find(function(x){return / · /.test(x)})||'';
            var status=spans.find(function(x){return ST.test(x)})||'';
            var title=spans.filter(function(x){return x!==priceS&&x!==where&&!ST.test(x)&&!/원$/.test(x)}).sort(function(p,q){return q.length-p.length})[0]||'';
            var price=/나눔/.test(priceS)?0:parseInt(priceS.replace(/[^\d]/g,''));
            var wp=where.split(' · ');
            var img=a.querySelector('img'); seen[href]=1;
            if(price>=1000) prices.push(price);
            out.push({id:out.length+1,title:title.slice(0,80),price:price,region:wp[0]||'',time:wp.slice(1).join(' · '),status:status,
              image:img?(img.currentSrc||img.src):'',url:href});
          });
          prices.sort(function(x,y){return x-y});
          return JSON.stringify({site:location.hostname,count:out.length,price_low:prices[0]||0,price_median:prices.length?prices[Math.floor(prices.length/2)]:0,
            price_high:prices[prices.length-1]||0,note:'1천원 미만 가격은 시세 계산에서 뺌',items:out});
        })()
    """.trimIndent()
}
