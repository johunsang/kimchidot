package com.kekestudio.kimchi.tools.gov

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 정부24 민원 목록·말 맞추기·안내 정리(단위 테스트용으로 화면과 떨어뜨려 둔다).
 * 코드(CappBizCD)는 정부24 민원 안내 화면(www.gov.kr/mw/AA020InfoCappView.do)에서 하나씩 확인한 값(2026-11).
 */
object Gov24 {
    data class Minwon(val id: String, val name: String, val code: String?, val keys: List<String>,
                      val icon: String = "📄", val note: String = "", val search: String = "", val alt: String = "")

    const val HOME = "https://plus.gov.kr/"
    const val LOGIN = "https://plus.gov.kr/login/"
    const val MY_APPLY = "https://plus.gov.kr/mypage/mbrAplySrvcList"
    const val MY_DOCS = "https://plus.gov.kr/mypage/elPrdoc"
    const val BENEFIT_ALL = "https://plus.gov.kr/portal/benefitV2/benefitTotalSrvcList"
    const val BENEFIT_MY = "https://plus.gov.kr/portal/benefitV2/myBenefit"
    const val BENEFIT_EASY = "https://plus.gov.kr/portal/benefitV2/benefitEasyFind"

    val ALL = listOf(
        Minwon("resident_copy", "주민등록표 등본(초본) 발급", "13100000015",
            listOf("주민등록등본", "주민등록초본", "주민등록표", "등본", "초본", "등초본"), "🏠", "인터넷 발급은 무료, 본인·세대원만"),
        Minwon("move_in", "전입신고", "13100000016", listOf("전입신고", "전입", "이사신고", "주소이전", "주소변경", "주소옮", "이사했"), "🚚", "이사한 날부터 14일 안에"),
        Minwon("family", "가족관계증명서(가족관계등록부 증명서) 발급", "97400000004",
            listOf("가족관계증명", "가족관계", "기본증명", "혼인관계증명", "입양관계증명", "친양자입양관계"), "👨‍👩‍👧", "대법원 전자가족관계등록시스템으로 이어질 수 있음"),
        Minwon("health_ins", "건강보험 자격득실확인서 발급", null,
            listOf("건강보험자격득실", "자격득실", "건강보험자격", "건강보험득실", "건보자격"), "🏥", "국민건강보험공단 발급", search = "건강보험 자격득실확인서",
            alt = "https://www.nhis.or.kr/"),
        Minwon("income", "소득금액증명 발급", "12100000021", listOf("소득금액증명", "소득증명", "소득금액", "소득확인"), "💵", "홈택스 발급과 같음"),
        Minwon("local_tax", "지방세 납세증명서 발급", "13100000056", listOf("지방세납세증명", "지방세완납", "지방세납세", "지방세증명"), "🏛️"),
        Minwon("national_tax", "국세 납세증명서 발급", "12100000011", listOf("국세납세증명", "국세완납", "납세증명", "완납증명"), "🧾"),
        Minwon("tax_paid", "국세 납부내역증명 발급", "12100000018", listOf("납부내역증명", "국세납부내역", "세금납부내역"), "🧾"),
        Minwon("biz_reg", "사업자등록증명 발급", "12100000016", listOf("사업자등록증명", "사업자등록증", "사업자증명"), "🏢"),
        Minwon("seal", "인감증명서 발급", "13100000025", listOf("인감증명", "인감"), "🔏", "인터넷 발급 불가(주민센터 방문). 대신 전자본인서명확인서 가능"),
        Minwon("building", "건축물대장 등본(초본) 발급(열람)", "15000000098", listOf("건축물대장", "건물대장", "집대장"), "🏢"),
        Minwon("land", "토지(임야)대장 등본 발급(열람)", "13100000026", listOf("토지대장", "임야대장", "땅대장"), "🗺️"),
        Minwon("driving_record", "운전경력증명서 발급", "13200000049", listOf("운전경력증명", "운전경력"), "🚗"),
        Minwon("license_renew", "운전면허증 갱신 신청", "13200000030", listOf("운전면허갱신", "면허갱신", "적성검사", "면허증갱신"), "🪪"),
        Minwon("license_reissue", "운전면허증 재발급 신청", "13200000029", listOf("운전면허재발급", "면허증재발급", "면허재발급", "면허증분실"), "🪪"),
        Minwon("military", "병적증명서 발급", "13000000016", listOf("병적증명", "군대증명", "병역증명", "군복무확인"), "🎖️"),
        Minwon("id_reissue", "주민등록증 재발급 신청", "13100000018", listOf("주민등록증재발급", "주민증재발급", "신분증재발급", "주민등록증분실", "주민증분실"), "🪪"),
        Minwon("passport", "여권 재발급 안내", null, listOf("여권재발급", "여권갱신", "여권만료", "여권신청", "여권발급", "여권"), "🛂",
            "기존 여권이 있으면 정부24에서 온라인 재발급 신청 가능(사진 규격 확인), 찾기는 신청한 기관 방문", search = "여권 재발급",
            alt = "https://www.passport.go.kr/"),
        Minwon("basic_pension", "기초연금 지급 신청", "13520000048", listOf("기초연금"), "👵"),
    )

    /** 자주 쓰는 민원 바로가기 순서 */
    val SHORTCUTS = listOf("resident_copy", "family", "health_ins", "income", "local_tax", "move_in", "passport", "building")

    fun byId(id: String) = ALL.firstOrNull { it.id == id }

    fun guideUrl(code: String) = "https://www.gov.kr/mw/AA020InfoCappView.do?CappBizCD=$code"
    fun searchUrl(q: String) = "https://plus.gov.kr/search/?srhQuery=" + URLEncoder.encode(q.trim(), "UTF-8")
    fun benefitSearchUrl() = BENEFIT_ALL

    /** 민원을 가리키는 말 외의 군말을 지우고 띄어쓰기를 없앤다 */
    fun norm(s: String): String = s.lowercase()
        .replace(Regex("떼\\s*(줘|주세요|어\\s*줘|어\\s*주세요|고\\s*싶어|려고)|뽑아\\s*(줘|주세요)|발급\\s*(해줘|받고|받을|받아)|신청\\s*(해줘|하고|할래)|어떻게\\s*해|어떻게|방법|알려\\s*줘|좀|정부\\s*24시?|정부이십사"), " ")
        .replace(Regex("[^0-9a-z가-힣]"), "")

    /** 말 → 가장 잘 맞는 민원(가장 긴 낱말이 맞은 것). 없으면 null */
    fun match(text: String): Minwon? {
        val n = norm(text)
        if (n.isBlank()) return null
        var best: Minwon? = null; var score = 0
        for (m in ALL) for (k in m.keys) {
            val kk = k.replace(" ", "")
            if (n.contains(kk) && kk.length > score) { best = m; score = kk.length }
        }
        // "등본"만 말하고 건물·토지 낱말이 같이 있으면 그쪽(건축물대장 등본 등)
        if (best?.id == "resident_copy" && Regex("건축물|건물|토지|임야|법인|등기").containsMatchIn(n))
            ALL.firstOrNull { m -> m.id != "resident_copy" && m.keys.any { n.contains(it) } }?.let { best = it }
        return best
    }

    /** 발급할 때 덧붙일 말: 주민등록 초본은 같은 민원 안에서 고른다 */
    fun subKind(text: String): String = when {
        text.contains("초본") -> "초본"
        text.contains("등본") -> "등본"
        else -> ""
    }

    /** 안내 화면 읽기 JS 가 준 JSON → 정보 카드(rows) */
    fun guideCard(raw: String, m: Minwon?, kind: String = ""): JSONObject? {
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val f = o.optJSONObject("fields") ?: JSONObject()
        if (f.length() == 0 && o.optString("title").isBlank()) return null
        fun v(vararg keys: String) = keys.firstNotNullOfOrNull { k -> f.optString(k).takeIf { it.isNotBlank() } }?.let(::clean).orEmpty()
        val docs = o.optJSONArray("docs")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty().map(::clean).filter { it.isNotBlank() }
        val rows = JSONArray()
        fun row(icon: String, label: String, value: String) { if (value.isNotBlank()) rows.put(JSONObject().put("icon", icon).put("label", label).put("value", value.take(160))) }
        row("📝", (ToolText.tn(R.string.t_gov_apply) ?: "신청 방법"), v("신청방법"))
        row("💰", (ToolText.tn(R.string.t_gov_fee) ?: "수수료"), v("수수료"))
        row("⏱️", (ToolText.tn(R.string.t_gov_time) ?: "처리 기간"), v("처리기간"))
        row("👤", (ToolText.tn(R.string.t_gov_who) ?: "신청 자격"), v("신청자격"))
        row("📄", (ToolText.tn(R.string.t_gov_docs) ?: "필요 서류"), docsSummary(docs).ifBlank { v("구비서류").replace("하단 참조", "").trim('(', ')', ' ') })
        row("🧾", (ToolText.tn(R.string.t_gov_get) ?: "받는 서류"), v("발급서류").replace(Regex("\\s*\\([^)]*(법|규칙|서식)[^)]*\\)"), ""))
        if (kind.isNotBlank()) row("☑️", (ToolText.tn(R.string.t_gov_pick) ?: "고를 것"), (ToolText.tn(R.string.t_gov_pick_v, kind) ?: "신청 화면에서 '${kind}' 선택"))
        val title = clean(o.optString("title")).ifBlank { m?.name ?: (ToolText.tn(R.string.t_gov_minwon) ?: "정부24 민원") }
        val apply = o.optString("apply").let { if (it.startsWith("/")) "https://www.gov.kr$it" else it }
        return JSONObject().put("type", "info").put("icon", m?.icon ?: "🏛️").put("title", title)
            .put("subtitle", (ToolText.tn(R.string.t_gov_sub) ?: "정부24 민원 안내"))
            .put("rows", rows)
            .put("note", listOf(m?.note.orEmpty(), (ToolText.tn(R.string.t_gov_note) ?: "로그인(간편인증·공동인증서)만 직접 하시면 신청 화면까지 이어서 해 드려요")).filter { it.isNotBlank() }.joinToString(" · "))
            .apply { if (apply.startsWith("https://")) put("url", apply).put("url_label", (if (title.contains("발급")) ToolText.tn(R.string.t_gov_issue) ?: "정부24에서 발급하기" else ToolText.tn(R.string.t_gov_apply_btn) ?: "정부24에서 신청하기")) }
            .put("guide", o.optString("url"))
    }

    /** 구비서류 줄들 → 짧게("본인: 신분증 / 대리인: 위임장, 신분증") */
    fun docsSummary(lines: List<String>): String {
        if (lines.isEmpty()) return ""
        val out = mutableListOf<String>(); var head = ""; val items = mutableListOf<String>()
        fun flush() { if (items.isNotEmpty()) out.add((if (head.isNotBlank()) "$head: " else "") + items.joinToString(", ")); items.clear() }
        var skip = false
        for (l in lines) {
            if (l.startsWith("※")) { flush(); skip = true; continue }   // 법 조항 예외 경우는 카드에서 뺀다
            if (Regex("^\\d+\\.|경우").containsMatchIn(l) && l.length < 80) {
                flush(); skip = false
                head = l.replace(Regex("^\\d+\\.\\s*"), "").replace("이 신청하는 경우", "").replace("가 신청하는 경우", "").replace("신청하는 경우", "").trim()
            } else if (!skip && !l.startsWith("「") && items.size < 3)
                items.add(l.substringBefore(" (").substringBefore("(다음").replace(Regex("\\([^)]*\\)"), "").replace(Regex("\\s+"), " ").trim().take(30))
        }
        flush()
        return out.filter { it.isNotBlank() }.take(3).joinToString(" / ").take(160)
    }

    fun clean(s: String) = s.replace(Regex("\\s+"), " ").trim()

    /** 안내 화면(옛 정부24 민원 안내)에서 개요·서류·발급 버튼 주소를 읽는 JS */
    val GUIDE_JS = """
        (function(){
          var o={url:location.href,title:'',fields:{},docs:[],apply:''};
          var h=document.querySelector('.wrap_col h2, #container h2, h2'); if(h) o.title=h.innerText.trim();
          document.querySelectorAll('.info_svc_list li').forEach(function(li){
            var t=li.querySelector('.tit'); if(!t) return;
            var xs=li.querySelectorAll('.txt'); var v=[]; xs.forEach(function(x){ var s=x.innerText.trim(); if(s) v.push(s); });
            o.fields[t.innerText.replace(/\s+/g,'')]=v.join(' / ');
          });
          var start=document.getElementById('RequiredDoc');
          if(start){
            var w=document.createTreeWalker(document.body,NodeFilter.SHOW_ELEMENT,null), on=false, n=0;
            while(w.nextNode() && n<40){
              var e=w.currentNode;
              if(e===start){ on=true; continue; }
              if(!on) continue;
              if(e.tagName==='H4' || e.tagName==='H3') break;
              if((e.tagName==='LI' && !e.querySelector('li')) || (e.tagName==='P' && e.className.indexOf('tit_dep_4')>=0)){
                var s=e.innerText.replace(/\s+/g,' ').trim(); if(s){ o.docs.push(s.slice(0,200)); n++; }
              }
            }
          }
          var a=document.querySelector('#applyBtn a, .mw_btn_box a'); if(a) o.apply=a.getAttribute('href')||'';
          return JSON.stringify(o);
        })()
    """.trimIndent()

    /** 페이지가 로그인 화면인지(주소·글자로) */
    fun isLoginPage(url: String, body: String = ""): Boolean =
        Regex("/login(/|\\?|$)|AA060UserLogin|nidlogin", RegexOption.IGNORE_CASE).containsMatchIn(url) ||
            (body.length < 4000 && Regex("간편인증|공동인증서|금융인증서").containsMatchIn(body) && body.contains("로그인") && !body.contains("로그아웃"))

    /** 혜택 찾기 화면의 검색칸에 낱말을 넣고 검색 단추를 누르는 JS */
    fun benefitSearchJs(q: String) = """
        (function(){
          var q=${JSONObject.quote(q)};
          var ins=[].slice.call(document.querySelectorAll('input[type=text],input[type=search],input:not([type])')).filter(function(i){var r=i.getBoundingClientRect();return r.width>40&&r.height>10;});
          var i=ins.filter(function(x){return /검색|혜택|서비스/.test((x.placeholder||'')+(x.title||'')+(x.getAttribute('aria-label')||''));})[0]||ins[0];
          if(!i) return 'no-input';
          var set=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set; set.call(i,q);
          i.dispatchEvent(new Event('input',{bubbles:true})); i.dispatchEvent(new Event('change',{bubbles:true}));
          var box=i.closest('form,div,fieldset')||document;
          var b=[].slice.call((box.parentElement||document).querySelectorAll('button,a,[role=button]')).filter(function(x){return /검색|search/i.test((x.innerText||'')+(x.title||'')+(x.getAttribute('aria-label')||'')+(x.className||''));})[0];
          if(b){ b.click(); return 'clicked'; }
          i.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',keyCode:13,bubbles:true})); i.dispatchEvent(new KeyboardEvent('keyup',{key:'Enter',keyCode:13,bubbles:true}));
          return 'enter';
        })()
    """.trimIndent()

    /** 페이지 본문만(혜택·처리 현황 읽기용) */
    const val BODY_JS = "(document.querySelector('main')||document.body).innerText.replace(/\\n\\s*\\n+/g,'\\n').slice(0,5000)"
}
