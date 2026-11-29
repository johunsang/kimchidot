// 엑사원 API 키 자동 발급(김치닷 '엑사원 무료 연결' 스킬, 2026-11-16). docs.exaone.ai/ko/my-profile/api-key 화면에서 돈다.
// 단계: state → (delete → confirm) → create → read → close. 버튼 글은 한국어·영어 둘 다 본다.
(function(o){
  function B(re){ return [].slice.call(document.querySelectorAll('button')).find(function(b){ var t=(b.innerText||'').trim()||b.getAttribute('aria-label')||''; return re.test(t); }); }
  function D(){ return document.querySelector('[role=dialog],[role=alertdialog]'); }
  function setVal(e,v){ var proto=e.tagName=='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;
    Object.getOwnPropertyDescriptor(proto,'value').set.call(e,v); e.dispatchEvent(new Event('input',{bubbles:true})); e.dispatchEvent(new Event('change',{bubbles:true})); }
  var s=o.step;
  var docs=location.origin==='https://docs.exaone.ai';
  var keyPage=docs && /^\/(?:[a-z]{2}\/)?my-profile\/api-key\/?$/.test(location.pathname);
  if (!keyPage || /^chrome-error:/.test(document.documentURI)) {
    if (s!=='state') return 'wrong-page';
    return JSON.stringify({
      keyPage:false,
      auth:location.origin==='https://id.exaone.ai' || location.origin==='https://api-id.exaone.ai' ||
        (docs && location.pathname.indexOf('/api/auth/')===0),
      home:docs && /^\/(?:[a-z]{2}\/?)?$/.test(location.pathname),
      loadError:/^chrome-error:/.test(document.documentURI)
    });
  }
  var t=document.body ? document.body.innerText : '';
  if(s=='state'){
    var m=t.match(/생성된 API Key:\s*(\d+)|API Keys?[^:\n]*:\s*(\d+)/i);
    var masked=(t.match(/sk-\*+[A-Za-z0-9_\-]{2,6}/g)||[]).map(function(x){return x.replace(/^sk-\*+/,'')});
    return JSON.stringify({auth:false, keyPage:true, masked:masked,
      count:m?+(m[1]||m[2]):null, canCreate:!!B(/^(API Key 생성하기|Create API Key)$/i), canDelete:!!B(/^(API Key 삭제|Delete API Key)$/i)});
  }
  if(s=='delete'){ var d=B(/^(API Key 삭제|Delete API Key)$/i); if(!d) return 'no'; d.click(); return 'ok'; }
  if(s=='confirm'){ var g=D(); if(!g) return 'no'; var c=[].slice.call(g.querySelectorAll('button')).find(function(b){return /^(확인|Confirm|OK|Delete|삭제)$/i.test((b.innerText||'').trim());}); if(!c) return 'no'; c.click(); return 'ok'; }
  if(s=='create'){
    var g2=D();
    if(!g2){ var b=B(/^(API Key 생성하기|Create API Key)$/i); if(!b) return 'no-button'; b.click(); return 'opened'; }
    var i=g2.querySelector('input'); if(i && !i.value) setVal(i, o.name||'kimchidot');
    var go=[].slice.call(g2.querySelectorAll('button')).find(function(b){return /^(API key 생성|Create( API key)?|생성)$/i.test((b.innerText||'').trim());});
    if(!go) return 'no-submit'; go.click(); return 'submitted';
  }
  if(s=='read'){
    var g3=D(); var all=(g3?g3.innerText:t)+' '+[].slice.call((g3||document).querySelectorAll('input,textarea,code')).map(function(e){return e.value||e.textContent||'';}).join(' ');
    var k=all.match(/sk-[A-Za-z0-9_\-]{20,}/); return k?k[0]:'';
  }
  if(s=='close'){ var g4=D(); if(!g4) return 'ok'; var c2=[].slice.call(g4.querySelectorAll('button')).find(function(b){return /^(확인|OK|Done|닫기)$/i.test((b.innerText||'').trim());}); if(c2) c2.click(); return 'ok'; }
  return 'unknown';
})
