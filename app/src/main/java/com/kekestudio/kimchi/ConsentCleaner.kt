package com.kekestudio.kimchi

import android.webkit.WebView

/**
 * 쿠키·개인정보 동의 창 치우기. 비서가 일하다 이런 창에 막히던 것을 없앤다(2026-11-14 사용자 지시).
 * 원칙: 가장 덜 내주는 쪽을 누른다 — "모두 거부·필수만". 거부 버튼이 없으면 동의하지 않고 창만 숨긴다.
 * 규칙은 널리 쓰이는 동의 창 제품들의 공개된 버튼 이름이다(OneTrust·Cookiebot·Didomi·Quantcast·Usercentrics·TrustArc·Osano·Klaro·
 * Complianz·CookieYes·Borlabs·Iubenda·구글 동의 화면) + 글자로 찾는 공통 규칙. 더 넓게 하려면 DuckDuckGo autoconsent(MPL-2.0) 규칙을 들일 수 있다.
 */
object ConsentCleaner {
    val JS = """
        (function(){
          if(window.__kcConsentBusy) return 0; window.__kcConsentBusy=1;
          var hit=0;
          function vis(e){ if(!e) return false; var r=e.getBoundingClientRect(), s=getComputedStyle(e); return r.width>2&&r.height>2&&s.display!='none'&&s.visibility!='hidden'; }
          function click(e){ try{ e.click(); hit++; return true }catch(x){ return false } }
          function q(sel,root){ try{ return (root||document).querySelector(sel) }catch(x){ return null } }
          // 1) 제품별 "거부·필수만" 버튼
          var REJECT=['#onetrust-reject-all-handler','.ot-pc-refuse-all-handler','#CybotCookiebotDialogBodyButtonDecline','#CybotCookiebotDialogBodyLevelButtonLevelOptinDeclineAll',
            '#didomi-notice-disagree-button','.didomi-continue-without-agreeing','.qc-cmp2-summary-buttons button[mode=secondary]','#truste-consent-required',
            '.osano-cm-denyAll','.osano-cm-deny','.cn-decline','.cm-btn-decline','.cmplz-deny','.cky-btn-reject','a._brlbs-refuse-btn','._brlbs-refuse-btn',
            '.iubenda-cs-reject-btn','button[data-testid=uc-deny-all-button]','#uc-btn-deny-banner','.cc-deny','.cc-dismiss','#cookie-reject','#rejectAll','.reject-all',
            'button[aria-label="Reject all"]','button[aria-label="모두 거부"]','[data-cookiebanner=accept_only_essential_button]','#W0wltc'];
          for(var i=0;i<REJECT.length;i++){ var b=q(REJECT[i]); if(vis(b) && click(b)) break; }
          // Usercentrics 는 그림자 뿌리 안에 있다
          var uc=q('#usercentrics-root'); if(uc&&uc.shadowRoot){ var d=q('button[data-testid=uc-deny-all-button]',uc.shadowRoot); if(vis(d)) click(d); }
          // 2) 글자로 찾기: 쿠키·동의 띠 안의 "거부·필수만" 버튼
          var NO=/^(모두\s*거부|전체\s*거부|거부|거절|동의\s*안\s*함|동의하지\s*않음|동의하지\s*않습니다|필수만|필수\s*쿠키만|필수\s*항목만|필수만\s*허용|reject\s*all|reject|decline|decline\s*all|deny|deny\s*all|refuse|refuse\s*all|only\s*necessary|necessary\s*only|essential\s*only|use\s*necessary\s*cookies\s*only|continue\s*without\s*accepting|no,?\s*thanks)$/i;
          var BOX='[id*=cookie i],[class*=cookie i],[id*=consent i],[class*=consent i],[class*=gdpr i],[id*=gdpr i],[aria-label*=cookie i],[aria-label*=쿠키],[id*=privacy-banner i],[class*=privacy-banner i],[class*=cmp i][role=dialog]';
          var boxes=[]; try{ boxes=[].slice.call(document.querySelectorAll(BOX)) }catch(x){}
          boxes=boxes.filter(function(e){ if(!vis(e)) return false; var t=(e.innerText||''); return t.length>10 && t.length<2500 && /쿠키|cookie|개인정보|consent|동의/i.test(t); });
          if(!hit) for(var j=0;j<boxes.length&&!hit;j++){
            var bs=boxes[j].querySelectorAll('button,a,[role=button],input[type=button],input[type=submit]');
            for(var n=0;n<bs.length;n++){ var t=(bs[n].innerText||bs[n].value||bs[n].getAttribute('aria-label')||'').trim().replace(/\s+/g,' '); if(NO.test(t)&&vis(bs[n])){ click(bs[n]); break; } }
          }
          // 3) 거부 버튼이 없는 띠(국내 사이트에 흔한 "확인"만 있는 쿠키 안내): 동의하지 않고 숨긴다. 화면을 다 덮는 것은 건드리지 않는다(비서에게 알려진다)
          if(!hit) boxes.forEach(function(e){
            var r=e.getBoundingClientRect(), s=getComputedStyle(e);
            if((s.position=='fixed'||s.position=='sticky') && r.height<innerHeight*0.6 && !e.__kcc){ e.__kcc=1; e.style.setProperty('display','none','important'); hit++; }
          });
          if(hit){ try{ document.documentElement.style.overflow='auto'; document.body.style.overflow='auto'; }catch(x){} }
          window.__kcConsentBusy=0;
          return hit;
        })()
    """.trimIndent()

    /** 페이지가 열릴 때: 지금 한 번, 늦게 뜨는 창을 위해 1.5초·4초 뒤에 다시 */
    fun run(w: WebView?) {
        runCatching {
            w?.evaluateJavascript(JS, null)
            w?.postDelayed({ runCatching { w.evaluateJavascript(JS, null) } }, 1500)
            w?.postDelayed({ runCatching { w.evaluateJavascript(JS, null) } }, 4000)
        }
    }
}
