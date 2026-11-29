package com.kekestudio.kimchi

import android.webkit.WebView

/** "앱으로 보기·앱 설치" 띠와 팝업만 없앤다(쿠팡 등). 페이지가 열릴 때마다 실행 */
object AppBannerCleaner {
    private val JS = """
        (function(){
          var RE=/앱으로\s*보기|앱에서\s*보기|앱으로\s*열기|앱\s*열기|앱\s*설치|앱\s*다운|앱에서\s*열기|APP\s*으로|앱 전용|앱에서 더|쿠팡\s*앱|쉽게 찾을 수 있어요/;
          var STAY=/모바일\s*웹|웹으로|웹에서\s*(볼게|계속)|계속\s*보기|그냥\s*볼게|괜찮아요|다음에|닫기|×|✕/;
          var SEL='#fullBanner,[id*=fullBanner],[class*=go-app-banner],[class*=app-banner],[class*=appBanner],[class*=AppBanner],[class*=smart-banner],[class*=smartBanner],[class*=app_banner],[class*=appDownload],[class*=AppDownload],[id*=appBanner],[id*=app-banner]';
          function clean(){
            var hit=0;
            // 이름으로 알려진 앱 유도 배너: 닫기 버튼 → 없으면 숨김
            document.querySelectorAll(SEL).forEach(function(b){
              if(b.__kc) return; b.__kc=1;
              var x=b.querySelector('[class*=close],button[aria-label*=닫기],button[title*=닫기]');
              if(x){ try{x.click()}catch(e){} }
              b.style.setProperty('display','none','important'); hit++;
            });
            document.querySelectorAll('div,section,aside,a,button,[role=dialog]').forEach(function(e){
              if(e.__kc) return;
              var t=(e.innerText||'').trim(); if(!t||t.length>160||!RE.test(t)) return;
              // 이 띠·팝업 안의 "웹으로 계속" 버튼이 있으면 누른다
              var stay=[].find.call(e.querySelectorAll('button,a,span'),function(b){return STAY.test((b.innerText||b.getAttribute('aria-label')||'').trim())});
              if(stay){ e.__kc=1; try{stay.click()}catch(x){} hit++; return; }
              // 화면 위에 떠 있는 띠·팝업이면 숨긴다
              var box=e, k=0;
              while(box && k<5){ var st=getComputedStyle(box); if(st.position=='fixed'||st.position=='sticky'||box.getAttribute('role')=='dialog') break; box=box.parentElement; k++; }
              if(box && k<5 && box!==document.body){ box.__kc=1; box.style.setProperty('display','none','important'); hit++; }
            });
            // 공지·행사 팝업(코레일 등): "창닫기·오늘 하루 보지 않기" 버튼을 눌러 닫는다
            var NOTICE=/^(창\s*닫기|닫기|오늘\s*하루\s*(보지\s*않기|그만\s*보기|열지\s*않기)|\d+일간\s*(그만\s*보기|보지\s*않기)|다시\s*보지\s*않기|하루\s*동안\s*보지\s*않기|close)$/i;
            document.querySelectorAll('[class*=ReactModal] button,[class*=ReactModal] a,[class*=layer] button,[class*=layer] a,[class*=popup] button,[class*=popup] a,[class*=modal] button,[class*=modal] a,[role=dialog] button,[role=dialog] a').forEach(function(b){
              if(b.__kc) return; var t=(b.innerText||b.getAttribute('aria-label')||b.title||'').trim();
              if(!NOTICE.test(t)) return; var r=b.getBoundingClientRect(); if(r.width<2||r.height<2) return;
              b.__kc=1; try{b.click()}catch(e){} hit++;
            });
            // 어둡게 덮는 바탕 지우고 스크롤 풀기
            document.querySelectorAll('[class*=dim],[class*=Dim],[class*=overlay],[class*=backdrop]').forEach(function(d){ var st=getComputedStyle(d); if(st.position=='fixed' && (d.innerText||'').trim().length<5){ d.style.setProperty('display','none','important'); } });
            if(hit){ document.documentElement.style.overflow='auto'; document.body.style.overflow='auto'; }
            return hit;
          }
          clean();
          if(!window.__kcObs){ window.__kcObs=new MutationObserver(function(){ clean(); }); window.__kcObs.observe(document.documentElement,{childList:true,subtree:true});
            setTimeout(function(){ if(window.__kcObs){ window.__kcObs.disconnect(); window.__kcObs=null; } }, 15000); }
          return 'ok';
        })()
    """.trimIndent()

    fun run(w: WebView?) { runCatching { w?.evaluateJavascript(JS, null) } }
}
