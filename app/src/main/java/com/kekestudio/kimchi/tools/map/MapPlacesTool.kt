package com.kekestudio.kimchi.tools.map

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 도구 `map_places`: 장소 목록 뽑기(약국·병원·주유소·가게). query 가 있으면 카카오맵 모바일 검색을 열고,
 * 없으면 지금 열린 지도 화면(카카오맵·네이버 지도/플레이스 목록)에서 뽑는다. 이름·종류·주소·영업 상태·시간·별점·유가·위도경도.
 * 카카오맵은 비로그인으로 열리고 목록에 좌표가 있어 지도 카드·길안내에 바로 쓴다(확인 예시 docs/PLAYWRIGHT-CHECKS.md)
 */
class MapPlacesTool : AgentTool {
    /** 약국을 찾았는데 이름에 약국이 없고 영업 정보도 없는 곳(의약품 도매업체 등)은 뺀다(2026-11-20 검수: "동안팜"). 다 빠지면 그대로 둔다 */
    private fun realOnly(q: String, l: org.json.JSONArray): org.json.JSONArray {
        if (!Regex("약국|pharmac|药店|藥局|薬局", RegexOption.IGNORE_CASE).containsMatchIn(q)) return l
        val keep = org.json.JSONArray()
        for (i in 0 until l.length()) { val o = l.optJSONObject(i) ?: continue
            if (o.optString("name").contains("약국") || o.optString("hours").isNotBlank() || o.optString("open").isNotBlank()) keep.put(o) }
        return if (keep.length() > 0) keep else l
    }
    override val name = "map_places"
    override fun schema(): JSONObject = fn(name,
        "장소 목록 뽑기: query(예: '강남역 약국', '역삼동 주유소', '분당 일요일 문 연 병원')로 **카카오맵·네이버·구글 세 곳을 함께 찾아 합친다**(sources 로 줄일 수 있음: all|kakao|naver|google, 기본 all). 맛집·카페·술집·가게 추천은 반드시 all. 결과의 sources=어디에 나왔는지, extra=곳별 별점(구글·카카오). 세 곳에 다 나오고 리뷰가 많은 곳을 먼저 추천한다. 급한 조회(약국·병원·주유소)는 sources=kakao 로 빠르게. 카카오맵 검색을 열어 이름·주소·영업 상태·영업시간·별점·유가(주유소)·위도경도를 JSON 으로. query 를 비우면 지금 열린 지도 화면에서. 결과는 show_places(목록) 또는 show_map(지도)로 보여 준다",
        JSONObject().put("query", s("검색어: 동네/역 이름 + 찾는 것. 비우면 지금 화면"))
            .put("sources", s("all | kakao | naver | google (기본 all: 세 곳을 함께)"))
            .put("need_mobile", JSONObject().put("type", "integer").put("description", "문자로 연락할 가게가 필요할 때: 문자 받는 번호(010·070·0507) 가게를 이만큼 찾을 때까지 목록을 더 넘긴다(최대 8쪽). 결과는 휴대폰 번호 가게만")),
        emptyList())
    override fun label(a: JSONObject) = "📍 ${ToolText.t(R.string.t_lb_090)} · ${a.optString("query").take(20)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        env.places = JSONArray()
        val q = a.optString("query").trim()
        val src = a.optString("sources", "all").ifBlank { "all" }
        // 세 곳을 함께: 카카오(좌표·전화) + 네이버(영업 상태) + 구글(별점·리뷰 수)을 이름으로 합친다. 문자 연락용(need_mobile)은 카카오만
        if (q.isNotEmpty() && src != "kakao" && a.optInt("need_mobile", 0) <= 0) {
            val enc = URLEncoder.encode(q, "UTF-8"); val got = LinkedHashMap<String, org.json.JSONArray>()
            fun places(raw: String) = runCatching { JSONObject(raw).optJSONArray("places") }.getOrNull() ?: org.json.JSONArray()
            // 2026-11-14: 세 곳을 차례로 열면 18~25초. 네이버·구글은 보이지 않는 보조 화면에서 동시에 읽고, 보이는 화면은 카카오맵(all) 하나만 연다
            fun has(raw: String) = places(raw).length() > 0
            val naverUrl = "https://m.place.naver.com/place/list?query=" + enc.replace("+", "%20"); val googleUrl = "https://www.google.com/search?q=$enc&tbm=lcl&hl=ko&gl=kr"
            val pool = java.util.concurrent.Executors.newFixedThreadPool(2)
            val nav = if (src == "all" || src == "naver") pool.submit<org.json.JSONArray> { places(Browser.side(naverUrl, PLACES_JS) { has(it) }) } else null
            val goo = if (src == "all" || src == "google") pool.submit<org.json.JSONArray> { places(Browser.side(googleUrl, GOOGLE_JS) { has(it) }) } else null
            pool.shutdown()
            if (src == "all") { Browser.status("📍 카카오맵 · 네이버 · 구글"); runCatching {
                // 카카오맵도 보이지 않는 보조 화면에서 먼저 읽는다(사용자 화면에 지도를 띄우지 않는다). 못 읽었을 때만 전처럼 연다
                val kakaoUrl = "https://m.map.kakao.com/actions/searchView?q=$enc"
                got["카카오"] = places(Browser.side(kakaoUrl, PLACES_JS) { has(it) })
                if (got["카카오"]!!.length() == 0) { Browser.open(kakaoUrl); got["카카오"] = places(Browser.evalJs(PLACES_JS)) } }
                env.onFound?.invoke("카카오맵 ${got["카카오"]?.length() ?: 0}곳") }
            fun take(f: java.util.concurrent.Future<org.json.JSONArray>?) = runCatching { f?.get(12, java.util.concurrent.TimeUnit.SECONDS) }.getOrNull() ?: org.json.JSONArray()
            if (nav != null) { got["네이버"] = take(nav)
                // 보조 화면에서 못 읽었으면(차단·늦음) 전처럼 보이는 화면으로 한 번 더
                if (got["네이버"]!!.length() == 0) runCatching { Browser.open(naverUrl); Thread.sleep(800); got["네이버"] = places(Browser.evalJs(PLACES_JS)) }
                env.onFound?.invoke("네이버 ${got["네이버"]?.length() ?: 0}곳") }
            if (goo != null) { got["구글"] = take(goo)
                if (got["구글"]!!.length() == 0) runCatching { Browser.open(googleUrl); got["구글"] = places(Browser.evalJs(GOOGLE_JS)) }
                env.onFound?.invoke("구글 ${got["구글"]?.length() ?: 0}곳") }
            val merged = realOnly(q, merge(got))
            env.placeResults.remember(merged)
            env.places = merged
            if (merged.length() > 0) return JSONObject().put("count", merged.length()).put("found", JSONObject(got.mapValues { it.value.length() }))
                .put("note", "sources=이 곳이 나온 곳(많을수록 믿을 만함). extra=곳별 별점(리뷰 수). open=영업 상태(사이트 표시 그대로). lat/lng·phone 은 카카오맵 값. 네이버 목록에는 별점이 없다. show_places 에는 고른 곳의 id 만 picks=[…] 로 넘길 것(값을 다시 쓰지 않는다 — 훨씬 빠르다)")
                .put("places", merged).toString()
        }
        if (q.isNotEmpty()) Browser.open("https://m.map.kakao.com/actions/searchView?q=" + URLEncoder.encode(q, "UTF-8"))
        Browser.evalJs("(function(){window.scrollBy(0, window.innerHeight*2);return 'ok'})()"); Thread.sleep(700)
        val need = a.optInt("need_mobile", 0)
        fun readPlaces(script: String): String {
            val raw = Browser.evalJs(script)
            val result = runCatching { JSONObject(raw) }.getOrNull() ?: return raw
            val items = realOnly(q, result.optJSONArray("places") ?: return raw).also { result.put("places", it) }
            env.placeResults.remember(items)
            env.places = items
            return result.toString()
        }
        if (need <= 0 || !Browser.currentUrl().contains("map.kakao.com")) return readPlaces(PLACES_JS)
        // 문자 연락용: 카카오맵 '장소 더보기'를 눌러 가며 문자 받는 번호(010·070·0507) 가게를 모은다
        for (page in 0 until 8) {
            val n = Browser.evalJs("[].filter.call(document.querySelectorAll('#placeList li.search_item'),function(li){return /^(01[016789]|070|050)/.test(li.getAttribute('data-phone')||'')}).length").toIntOrNull() ?: 0
            if (n >= need) break
            Browser.status("📍 " + ToolText.t(R.string.t_bs_shops, "$n", "$need"))
            val more = Browser.evalJs("(function(){var m=[].find.call(document.querySelectorAll('a.link_more,a,button'),function(e){return /장소\\s*더보기/.test((e.innerText||'').trim())&&e.offsetParent});if(!m)return 'no';m.click();return 'ok'})()")
            if (more != "ok") break
            Thread.sleep(1600)
        }
        return readPlaces(PLACES_JS.replace("/*MOBILE_ONLY*/false", "true"))
    }

    /** 구글 지역 검색 결과: "이름 / 4.8 / (247) / · 값 · 종류 / 주소·영업" 줄 무늬로 읽는다 */
    private val GOOGLE_JS = """
        (function(){
          var L=(document.body.innerText||'').split('\n').map(function(s){return s.replace(/[\u2066-\u2069]/g,'').trim()}).filter(Boolean), out=[];
          for(var i=1;i<L.length-1&&out.length<15;i++){
            if(!/^[0-5]\.\d$/.test(L[i])||!/^\([\d,.]+[천만]?\)$/.test(L[i+1])) continue;
            var name=L[i-1]; if(!name||name.length>40||/^(모두 보기|지도|검색결과|\d+:\d+)$/.test(name)) continue;
            var info=(L[i+2]||'').replace(/^·\s*/,''), more=L[i+3]||'';
            var parts=info.split('·').map(function(x){return x.trim()}).filter(Boolean);
            var cat=parts.filter(function(x){return !/₩|원|\$/.test(x)}).pop()||'', price=parts.filter(function(x){return /₩|원/.test(x)})[0]||'';
            var open=(more.match(/영업 중|영업 종료|곧 영업 종료|24시간 영업|임시 휴업/)||[''])[0];
            var addr=more.split('·').map(function(x){return x.trim()}).filter(function(x){return /(로|길|동|번지|시|구)\s?\d|[가-힣]+(동|구|시|읍|면)$/.test(x)}).pop()||'';
            out.push({name:name,category:cat.slice(0,20),address:addr.slice(0,40),open:open,rating:L[i],reviews:L[i+1].replace(/[()]/g,''),extra:price});
          }
          return JSON.stringify({site:'google',count:out.length,places:out});
        })()
    """.trimIndent()

    companion object {
        // 위치와 업종이 명시된 단순 지도 요청. 영업 조건·경로·예약이 붙으면 일반 대화에서 처리한다.
        private val nearbyMapPatterns = listOf(
            Regex("""[가-힣0-9·-]{1,25}(?:역|동|구|시)\s*(?:근처|주변)(?:의|에\s*있는)?\s*(?:약국|병원|카페|식당|편의점|주차장)(?:을|를)?\s*지도(?:로|에서|에)\s*(?:보여|표시해)\s*(?:줘|주세요)?[.!?]?"""),
            Regex("""[一-鿿ぁ-ヿ가-힣A-Za-z0-9・ー]{1,25}(?:駅|区|市)(?:の近くの|周辺の|付近の)(?:薬局|病院|カフェ|レストラン|コンビニ|駐車場)を地図(?:で|に)(?:見せて|表示して)(?:ください)?[。！!？?]?"""),
            Regex("""(?:show|display) (?:me )?(?:pharmacies|hospitals|cafes|restaurants|parking lots) near [a-z0-9 -]{1,32} station on (?:a|the) map[.!?]?""", RegexOption.IGNORE_CASE),
            Regex("""(?:在地[图圖]上)(?:给我|給我)?(?:显示|顯示)[一-鿿A-Za-z0-9·]{1,25}(?:站|区|區|市)附近的(?:药店|藥局|藥房|医院|醫院|咖啡店|餐厅|餐廳|便利店|停车场|停車場)[。！!？?]?""")
        )
        fun isSimpleNearbyMap(request: String) = nearbyMapPatterns.any { it.matches(request.trim()) }

        /** 이름 비교용: 띄어쓰기·기호를 없애고 소문자로 */
        fun norm(n: String) = n.lowercase().replace(Regex("[^0-9a-z가-힣]"), "")
        /** 같은 가게인가: 이름이 같거나, 한쪽이 다른 쪽을 품고 있거나(4자 이상), 앞 4자와 지점 이름이 같다 */
        fun same(a: String, b: String): Boolean {
            val x = norm(a); val y = norm(b); if (x.isEmpty() || y.isEmpty()) return false
            if (x == y) return true
            val (s, l) = if (x.length <= y.length) x to y else y to x
            return s.length >= 4 && l.contains(s)
        }
        /** 곳별 목록을 이름으로 합친다. 여러 곳에 나온 가게, 리뷰 많은 가게가 앞으로 */
        /** 마지막으로 합친 장소 목록(show_places 의 picks 가 id 로 찾아 쓴다) */

        fun merge(got: Map<String, org.json.JSONArray>): org.json.JSONArray {
            val rows = ArrayList<JSONObject>()
            for ((src, arr) in got) for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue; val name = p.optString("name"); if (name.isBlank()) continue
                val hit = rows.firstOrNull { same(it.optString("name"), name) && src !in it.optString("sources") }
                val o = hit ?: JSONObject().put("name", name).put("sources", "").also { rows.add(it) }
                o.put("sources", listOf(o.optString("sources"), src).filter { it.isNotEmpty() }.joinToString("·"))
                for (k in listOf("category", "address", "open", "hours", "lat", "lng", "phone", "sms_ok", "place_id", "url")) if (!o.has(k) && p.has(k)) o.put(k, p.get(k))
                val r = p.optString("rating"); val rv = p.optString("reviews")
                if (r.isNotBlank()) { o.put("extra", listOf(o.optString("extra"), "$src $r" + if (rv.isNotBlank()) "($rv)" else "").filter { it.isNotEmpty() }.joinToString(" · "))
                    if (!o.has("rating") || src == "구글") { o.put("rating", r); if (rv.isNotBlank()) o.put("reviews", rv) } }
                o.put("_rv", o.optInt("_rv") + (rv.replace(",", "").toIntOrNull() ?: 0))
            }
            rows.sortWith(compareByDescending<JSONObject> { it.optString("sources").count { c -> c == '·' } }.thenByDescending { it.optInt("_rv") })
            val out = org.json.JSONArray(); rows.take(12).forEachIndexed { i, o -> o.remove("_rv"); o.put("id", i + 1); out.put(o) }
            return out
        }
    }

    private val PLACES_JS = """
        (function(){
          var txt=function(e){return e?(e.innerText||e.textContent||'').replace(/\s+/g,' ').trim():''};
          /* 카카오맵 좌표(WCONGNAMUL) → 위도·경도. TM(중부원점 127°, GRS80) 역변환, 오차 수십 m */
          var wcong=function(wx,wy){var a=6378137,f=1/298.257222101,e2=2*f-f*f,ep2=e2/(1-e2),x=wx/2.5-200000,y=wy/2.5-500000,l0=38*Math.PI/180;
            var e4=e2*e2,e6=e4*e2,A0=1-e2/4-3*e4/64-5*e6/256;
            var M0=a*(A0*l0-(3*e2/8+3*e4/32+45*e6/1024)*Math.sin(2*l0)+(15*e4/256+45*e6/1024)*Math.sin(4*l0)-(35*e6/3072)*Math.sin(6*l0));
            var mu=(M0+y)/(a*A0),e1=(1-Math.sqrt(1-e2))/(1+Math.sqrt(1-e2));
            var p=mu+(3*e1/2-27*Math.pow(e1,3)/32)*Math.sin(2*mu)+(21*e1*e1/16-55*Math.pow(e1,4)/32)*Math.sin(4*mu)+(151*Math.pow(e1,3)/96)*Math.sin(6*mu)+(1097*Math.pow(e1,4)/512)*Math.sin(8*mu);
            var s=Math.sin(p),c=Math.cos(p),C=ep2*c*c,T=Math.tan(p)*Math.tan(p),N=a/Math.sqrt(1-e2*s*s),R=a*(1-e2)/Math.pow(1-e2*s*s,1.5),D=x/N;
            var lat=p-(N*Math.tan(p)/R)*(D*D/2-(5+3*T+10*C-4*C*C-9*ep2)*Math.pow(D,4)/24+(61+90*T+298*C+45*T*T-252*ep2-3*C*C)*Math.pow(D,6)/720);
            var lon=127*Math.PI/180+(D-(1+2*T+C)*Math.pow(D,3)/6+(5-2*C+28*T-3*C*C+8*ep2+24*T*T)*Math.pow(D,5)/120)/c;
            return [Math.round(lat*180/Math.PI*1e6)/1e6,Math.round(lon*180/Math.PI*1e6)/1e6]};
          var out=[], host=location.hostname;
          if(/map\.kakao\.com/.test(host)){
            document.querySelectorAll('#placeList li.search_item').forEach(function(li){
              var ph=li.getAttribute('data-phone')||'', mob=/^(01[016789]|070|050)/.test(ph);
              if(/*MOBILE_ONLY*/false){ if(!mob||out.length>=10) return; } else if(out.length>=15) return;
              var wx=+li.getAttribute('data-wx'), wy=+li.getAttribute('data-wy'), ll=(wx&&wy)?wcong(wx,wy):[0,0];
              var id=li.getAttribute('data-id')||'';
              var open=txt(li.querySelector('.tag_openoff')), hours=txt(li.querySelector('.txt_openoff'))||txt(li.querySelector('.info_openoff')).replace(open,'').trim();
              var extra=[].map.call(li.querySelectorAll('.info_result > span, .info_result .txt_g'),txt).filter(function(x){return /휘발유|경유|LPG|원|대기|주차/.test(x)&&x.length<80}).join(' ');
              out.push({id:out.length+1,name:li.getAttribute('data-title')||txt(li.querySelector('.tit_g')),category:txt(li.querySelector('.txt_ginfo')),
                address:txt(li.querySelector('.txt_g')),open:open,hours:hours.replace(/^영업시간\s*/,''),rating:txt(li.querySelector('.num_rate')),
                reviews:(txt(li.querySelector('.info_detail')).match(/리뷰\s*([\d,]+)/)||[])[1]||'',extra:extra,lat:ll[0],lng:ll[1],
                phone:ph,sms_ok:mob,place_id:id,url:id?('https://place.map.kakao.com/m/'+id):location.href});
            });
          } else {
            /* 네이버 지도·플레이스 목록 등: 장소 이름 링크(/place/ID, /restaurant/ID 등) 줄 단위 */
            var seen={};
            document.querySelectorAll('li').forEach(function(li){
              if(out.length>=15) return; var a=li.querySelector('a[href*="/place/"],a[href*="/restaurant/"],a[href*="/hospital/"],a[href*="/pharmacy/"]'); if(!a) return;
              var m=a.href.match(/\/(\d{5,})/); if(!m||seen[m[1]]) return; seen[m[1]]=1;
              var raw=(li.innerText||'').split('\n').map(function(s){return s.trim()}).filter(Boolean);
              if(raw.indexOf('광고')>=0) return;   /* 돈 낸 광고 줄은 뺀다 */
              var BADGE=/^(플레이스 플러스|톡톡|쿠폰|예약|새로오픈|네이버페이|주문|배달|포장|N예약|현재 위치에서|상세주소 열기|전화|길찾기|공유|저장|\d+(\.\d+)?k?m)$/;
              var lines=raw.filter(function(l){return !BADGE.test(l)});
              var t=raw.join(' ');
              out.push({id:out.length+1,name:lines[0]||'',category:lines[1]&&lines[1].length<15?lines[1]:'',address:(lines.find(function(l){return /(시|구|군|동|로|길)\s?\d|[가-힣]+(동|구|읍|면)$/.test(l)})||''),
                open:(t.match(/영업\s*중|영업\s*전|영업\s*종료|휴무|곧 영업 종료|24시간 영업/)||[''])[0],hours:(t.match(/\d{1,2}:\d{2}\s*[~-]\s*\d{1,2}:\d{2}|\d{1,2}:\d{2}에\s*(영업\s*)?(시작|종료)/)||[''])[0],
                rating:(t.match(/별점\s*([0-5]\.\d+)/)||[])[1]||'',reviews:(t.match(/리뷰\s*([\d,]+)/)||[])[1]||'',extra:'',lat:0,lng:0,place_id:m[1],url:a.href});
            });
          }
          /* 결과가 6천 자에서 잘리지 않게: 빈 값은 빼고 주소는 줄인다 */
          out.forEach(function(o){ for(var k in o){ if(o[k]===''||o[k]===0) delete o[k]; } if(o.address) o.address=o.address.slice(0,40); if(o.category) o.category=o.category.slice(0,20); });
          return JSON.stringify({site:host,count:out.length,note:'open=지금 영업 상태(사이트 표시 그대로, 실제와 다를 수 있음). lat/lng 는 지도·길안내용. phone=가게 번호, sms_ok=문자 가능 번호(010 휴대폰·070·0507 안심번호), 02·031 같은 일반전화는 문자 불가',places:out});
        })()
    """.trimIndent()
}
