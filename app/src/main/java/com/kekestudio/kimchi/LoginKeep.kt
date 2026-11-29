package com.kekestudio.kimchi

import android.webkit.WebView

/**
 * 로그인 화면이 열리면 "로그인 상태 유지·자동 로그인" 칸을 미리 켜 둔다.
 * 이 칸이 꺼진 채 로그인하면 사이트가 몇 시간 뒤 로그인을 끊어 '로그인이 자꾸 풀리는' 원인이 된다.
 * 아이디·비밀번호는 건드리지 않는다(사람이 넣는다).
 */
object LoginKeep {
    val LOGIN_PAGE = Regex("login|signin|sign-in|nidlogin|auth|member/Login|/ct/login|SCR_MSB_0011", RegexOption.IGNORE_CASE)
    private val JS = """
        (function(){
          var RE=/로그인\s*상태\s*유지|로그인\s*유지|자동\s*로그인|아이디\s*저장하고\s*자동|keep\s*me\s*(signed|logged)\s*in|stay\s*signed\s*in|remember\s*me/i;
          function on(){
            var hit=0;
            if(!document.querySelector('input[type=password]')) return 0;   // 로그인 화면일 때만
            document.querySelectorAll('input[type=checkbox],[role=checkbox],[role=switch],button[aria-pressed],label').forEach(function(e){
              if(e.__kk) return;
              var lab=(e.innerText||e.getAttribute('aria-label')||e.title||'').trim();
              if(!lab && e.id){ var l=document.querySelector('label[for="'+e.id+'"]'); if(l) lab=(l.innerText||'').trim(); }
              if(!lab && e.closest('label')) lab=(e.closest('label').innerText||'').trim();
              if(!lab && e.parentElement) lab=(e.parentElement.innerText||'').trim().slice(0,40);
              if(!RE.test(lab)) return;
              var box = e.tagName=='LABEL' ? (e.control || e.querySelector('input[type=checkbox]')) : e;
              var checked = box ? (box.checked===true || box.getAttribute('aria-checked')=='true' || box.getAttribute('aria-pressed')=='true') : false;
              if(e.tagName=='LABEL' && !box){ var c=e.className||''; if(/on|checked|active/i.test(c)) checked=true; }
              e.__kk=1; if(box) box.__kk=1;
              if(!checked){ try{ (e.tagName=='LABEL'?e:box).click(); hit++; }catch(x){} }
            });
            return hit;
          }
          on();
          if(window.__kkT) return 'running';
          var n=0; window.__kkT=setInterval(function(){ on(); if(++n>40){ clearInterval(window.__kkT); window.__kkT=0; } }, 800);
          return 'ok';
        })()
    """.trimIndent()

    /** 모든 페이지에서 돌리되, 비밀번호 칸이 보일 때만 손댄다(주소가 바뀌지 않는 앱식 화면 전환도 잡게 30초 지켜봄) */
    fun run(w: WebView?, url: String?) {
        if (url == null) return
        runCatching { w?.evaluateJavascript(JS, null) }
    }
}
