// 글쓰기 칸 입력 도우미. 한 번 넣으면 window.__ke 로 쓴다(누르기·발행은 하지 않는다 — 발행 버튼은 Browser.click 의 PUBLISH 확인을 거친다)
//  __ke.list()                         → 입력 칸 목록 JSON (번호 = data-kbe)
//  __ke.insert(n, text, {mode, html, clear}) → 그 칸에 넣기. mode: 'paste'(기본, 여러 줄·서식) | 'type'(한 줄씩)
//  __ke.naver({title, body, tags})     → 네이버 스마트에디터(블로그·카페 글쓰기) 제목·본문 채우기
//  __ke.notionEnd()                    → 노션 페이지 맨 끝에 빈 블록 만들고 커서 두기(다음에 __ke.pasteActive)
//  __ke.pasteActive(text, html)        → 지금 커서 위치에 붙여넣기
(function(){
  if (window.__ke && window.__ke.v === 3) return 'ok';
  function txt(e){ return ((e && (e.innerText||e.value||e.textContent))||'').replace(/\s+/g,' ').trim(); }
  function vis(e){ var r=e.getBoundingClientRect(), s=getComputedStyle(e); return r.width>4 && r.height>4 && s.visibility!='hidden' && s.display!='none'; }
  function esc(s){ return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;'); }
  // 간단 마크다운 → HTML (## 소제목, - 목록, - [ ] 체크, > 인용, **굵게**)
  function md2html(md){
    var out=[], list=null;
    function close(){ if(list){ out.push('</'+list+'>'); list=null; } }
    String(md).split('\n').forEach(function(l){
      var m;
      var inl=function(s){ return esc(s).replace(/\*\*(.+?)\*\*/g,'<b>$1</b>'); };
      if(!l.trim()){ close(); out.push('<p><br></p>'); return; }
      if((m=l.match(/^(#{1,3})\s+(.*)/))){ close(); var h=m[1].length+1; out.push('<h'+h+'><b>'+inl(m[2])+'</b></h'+h+'>'); return; }
      if((m=l.match(/^\s*[-*]\s+\[( |x)\]\s+(.*)/i))){ close(); out.push('<p>'+(m[1]==' '?'☐ ':'☑ ')+inl(m[2])+'</p>'); return; }
      if((m=l.match(/^\s*[-*•]\s+(.*)/))){ if(list!='ul'){ close(); out.push('<ul>'); list='ul'; } out.push('<li>'+inl(m[1])+'</li>'); return; }
      if((m=l.match(/^\s*\d+[.)]\s+(.*)/))){ if(list!='ol'){ close(); out.push('<ol>'); list='ol'; } out.push('<li>'+inl(m[1])+'</li>'); return; }
      if((m=l.match(/^>\s?(.*)/))){ close(); out.push('<blockquote>'+inl(m[1])+'</blockquote>'); return; }
      if(/^---+$/.test(l.trim())){ close(); out.push('<hr>'); return; }
      close(); out.push('<p>'+inl(l)+'</p>');
    });
    close(); return out.join('');
  }
  function caretEnd(e){
    e.focus();
    if(e.isContentEditable){ var r=document.createRange(); r.selectNodeContents(e); r.collapse(false); var s=getSelection(); s.removeAllRanges(); s.addRange(r); }
  }
  function paste(e, text, html){
    var dt = new DataTransfer(); dt.setData('text/plain', text); if(html) dt.setData('text/html', html);
    var ev; try { ev = new ClipboardEvent('paste', {clipboardData: dt, bubbles:true, cancelable:true}); } catch(x){ ev=null; }
    var handled=false;
    if(ev){ handled = !(e||document.activeElement).dispatchEvent(ev); }
    if(!handled){
      // 붙여넣기를 받는 편집기가 없으면 브라우저 기본 입력으로
      if(html && document.queryCommandSupported && document.queryCommandSupported('insertHTML')) document.execCommand('insertHTML', false, html);
      else document.execCommand('insertText', false, text);
    }
    return handled ? 'paste' : 'exec';
  }
  function setValue(e, v){
    var proto = e.tagName=='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;
    Object.getOwnPropertyDescriptor(proto,'value').set.call(e, v);
    e.dispatchEvent(new Event('input',{bubbles:true})); e.dispatchEvent(new Event('change',{bubbles:true}));
  }
  function label(e){
    var l = e.getAttribute('aria-label')||e.getAttribute('placeholder')||e.getAttribute('data-placeholder')||e.getAttribute('title')||'';
    if(!l){ var p=e.querySelector('[data-placeholder],[placeholder]'); if(p) l=p.getAttribute('data-placeholder')||p.getAttribute('placeholder'); }
    if(!l){ var c=(e.className||'')+' '+((e.parentElement||{}).className||'')+' '+(((e.parentElement||{}).parentElement||{}).className||''); if(/title/i.test(c)) l='제목'; else if(/se-text|se-content|comment|caption|message/i.test(c)) l='본문'; }
    return (l||'').slice(0,40);
  }
  function list(){
    var els=[].filter.call(document.querySelectorAll('textarea, input:not([type]), input[type=text], input[type=search], input[type=url], input[type=email], input[type=number], [contenteditable=""], [contenteditable=true], [contenteditable=plaintext-only]'), function(e){
      if(!vis(e)) return false;
      if(e.type=='password') return false;
      var p=e.parentElement && e.parentElement.closest('[contenteditable=""],[contenteditable=true]'); return !p;
    });
    var out=[];
    els.slice(0,40).forEach(function(e,i){ e.setAttribute('data-kbe', i+1); out.push({id:i+1, kind:e.isContentEditable?'editor':e.tagName.toLowerCase(), label:label(e), now:txt(e).slice(0,60)}); });
    return JSON.stringify({url:location.href, fields:out});
  }
  function insert(n, text, o){
    o=o||{}; var e=document.querySelector('[data-kbe="'+n+'"]'); if(!e) return JSON.stringify({ok:false, why:'그 번호 칸이 없음. 목록을 다시 볼 것'});
    if(e.type=='password') return JSON.stringify({ok:false, why:'비밀번호 칸'});
    e.scrollIntoView({block:'center'});
    var before=txt(e).length, how;
    if(!e.isContentEditable){ setValue(e, (o.clear?'':(e.value?e.value+(o.newline===false?'':'\n'):''))+text); how='value'; }
    else {
      caretEnd(e);
      if(o.clear){ document.execCommand('selectAll'); document.execCommand('delete'); }
      if(o.mode=='type'){ text.split('\n').forEach(function(l,i){ if(i) document.execCommand('insertParagraph'); if(l) document.execCommand('insertText', false, l); }); how='type'; }
      else how=paste(e, text, o.html===false?'':(o.html||md2html(text)));
    }
    return JSON.stringify({ok:true, how:how, before:before, after:txt(e).length, now:txt(e).slice(-80)});
  }
  function pasteActive(text, html){
    var e=document.activeElement; if(!e) return JSON.stringify({ok:false, why:'커서가 없음'});
    var how=paste(e, text, html);
    return JSON.stringify({ok:true, how:how, now:txt(e.closest('[data-block-id]')||e).slice(-80)});
  }
  // 네이버 스마트에디터 ONE(블로그·카페 모바일 글쓰기)
  function naver(a){
    var r={title:false, body:false};
    var t=document.querySelector('.se-documentTitle [contenteditable], .se-documentTitle .se-text-paragraph, textarea[placeholder*="제목"], input[placeholder*="제목"], .textarea_input');
    if(t && a.title){
      if(t.isContentEditable || !('value' in t)){ var ce=t.isContentEditable?t:(t.closest('[contenteditable]')||t); caretEnd(t); document.execCommand('selectAll'); document.execCommand('insertText', false, a.title); }
      else setValue(t, a.title);
      r.title = txt(t).indexOf(a.title.slice(0,10))>=0;
    }
    var b=null;
    var cands=document.querySelectorAll('.se-component.se-text .se-text-paragraph, .se-content [contenteditable=true], .se-component-content [contenteditable], [contenteditable=true]');
    for(var i=0;i<cands.length;i++){ if(!cands[i].closest('.se-documentTitle') && vis(cands[i])){ b=cands[i]; break; } }
    if(b && a.body){
      var body=a.body + (a.tags && a.tags.length ? '\n\n'+a.tags.map(function(x){return x.charAt(0)=='#'?x:'#'+x}).join(' ') : '');
      caretEnd(b); r.how=paste(b, body, md2html(body));
      var all=txt(document.querySelector('.se-content, .se-components-wrap')||b);
      var first=(a.body.split('\n').map(function(l){return l.replace(/^[#>*\-\d.\s\[\]x]+/,'').replace(/\*\*/g,'').trim()}).filter(Boolean)[0]||'').slice(0,8);
      r.body = all.indexOf(first)>=0;
    }
    r.found={title:!!t, body:!!b};
    if(!t && !b) r.why='네이버 글쓰기 화면이 아님(또는 로그인 필요)';
    return JSON.stringify(r);
  }
  function notionEnd(){
    var c=document.querySelector('.notion-page-content'); if(!c) return JSON.stringify({ok:false, why:'노션 페이지 본문이 없음'});
    var leaves=[].filter.call(c.querySelectorAll('[contenteditable=true]'), vis);
    if(!leaves.length){ // 빈 페이지: 제목 칸에서 엔터
      var h=document.querySelector('.notion-page-block h1[contenteditable=true], [placeholder="Untitled"], [placeholder="제목 없음"]'); if(!h) return JSON.stringify({ok:false, why:'편집할 수 없음(보기 전용이거나 로그인 필요)'});
      leaves=[h];
    }
    var last=leaves[leaves.length-1]; caretEnd(last);
    if(txt(last)) ['keydown','keypress','keyup'].forEach(function(t){ last.dispatchEvent(new KeyboardEvent(t,{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true,cancelable:true})); });
    return JSON.stringify({ok:true, blocks:leaves.length});
  }
  window.__ke = {v:3, list:list, insert:insert, naver:naver, notionEnd:notionEnd, pasteActive:pasteActive, md2html:md2html};
  return 'ok';
})()
