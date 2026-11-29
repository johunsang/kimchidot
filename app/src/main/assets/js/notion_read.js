// 노션 페이지 읽기: 제목·블록(제목/목록/체크리스트/토글/인용/콜아웃/코드/하위 페이지)·데이터베이스 표(열 이름+행)
// 사용: (이 함수)({max:8000}) → JSON 문자열
(function(A){
  A = A || {}; var MAX = A.max || 8000;
  function txt(e){ return ((e && (e.innerText||e.textContent))||'').replace(/[​ ]/g,' ').replace(/[ \t]+/g,' ').trim(); }
  if(/\/login|\/signup/.test(location.pathname)) return JSON.stringify({url:location.href, login_required:true, note:'노션 로그인 화면. 사용자가 직접 로그인해야 함(이메일 로그인)'});
  var frame = document.querySelector('.notion-frame, .notion-peek-renderer') || document;
  var titleEl = frame.querySelector('.notion-page-block h1, h1.notranslate, [placeholder="Untitled"], [placeholder="제목 없음"]');
  var title = txt(titleEl) || document.title;
  var content = frame.querySelector('.notion-page-content') || frame;
  function own(b){
    // 블록 자기 글자만(안쪽 블록 글자 빼기)
    var leaves = b.querySelectorAll('[data-content-editable-leaf], .notranslate, [contenteditable]');
    var best='';
    for(var i=0;i<leaves.length;i++){ if(leaves[i].closest('[data-block-id]')===b){ var t=txt(leaves[i]); if(t.length>best.length) best=t; } }
    return best;
  }
  function depth(b){ var d=0, p=b.parentElement; while(p && p!==content){ if(p.hasAttribute && p.hasAttribute('data-block-id') && !/column/.test(p.className)) d++; p=p.parentElement; } return d; }
  function kind(b){ var m=b.className.match(/notion-([a-z_]+)-block/g)||[]; return (m[m.length-1]||'').replace(/^notion-|-block$/g,''); }
  var lines=[], tables=[], pages=[], num=0;
  var blocks = content.querySelectorAll('[data-block-id]');
  [].forEach.call(blocks, function(b){
    if(b.closest('.notion-collection_view-block, .notion-collection_view_page-block') && !/collection_view/.test(b.className)) return;
    var k=kind(b), t=own(b), ind=new Array(depth(b)+1).join('  ');
    if(/collection_view/.test(k)){
      if(b.parentElement && b.parentElement.closest('.notion-collection_view-block')) return;
      var heads=[].map.call(b.querySelectorAll('.notion-table-view-header-cell, [role=columnheader]'), txt).filter(Boolean);
      var rows=[].map.call(b.querySelectorAll('.notion-collection-item'), function(r){
        var cells=r.querySelectorAll('.notion-table-view-cell, [role=cell], [data-col-index]');
        var vals = cells.length ? [].map.call(cells, function(c){ return txt(c).replace(/^(?:열기|Open)\s+/,''); }) : [txt(r).replace(/^열기\s*|^Open\s*/,'')];
        var a=r.querySelector('a[href]'); return {cells:vals, url:a?a.href:''};
      });
      var name = txt(b.querySelector('.notion-collection_view-block [contenteditable], .notion-collection-view-title, [placeholder]')) || own(b);
      if(rows.length || heads.length){ tables.push({name:name.slice(0,60), columns:heads.slice(0,12), rows:rows.slice(0,40)}); lines.push(ind+'[데이터베이스 '+tables.length+'] '+name+' · '+rows.length+'행'); }
      return;
    }
    if(k!=='numbered_list') num=0;
    switch(k){
      case 'header': lines.push('# '+t); break;
      case 'sub_header': lines.push('## '+t); break;
      case 'sub_sub_header': lines.push('### '+t); break;
      case 'to_do':
        var chk = b.querySelector('[role=checkbox]'), done = chk ? chk.getAttribute('aria-checked')==='true' : !!b.querySelector('.check, svg.check, [style*="line-through"]');
        lines.push(ind+(done?'- [x] ':'- [ ] ')+t); break;
      case 'bulleted_list': lines.push(ind+'- '+t); break;
      case 'numbered_list': num++; lines.push(ind+num+'. '+t); break;
      case 'toggle': lines.push(ind+'▸ '+t); break;
      case 'quote': lines.push(ind+'> '+t); break;
      case 'callout': lines.push(ind+'💡 '+(t||txt(b)).slice(0,300)); break;
      case 'code': lines.push('```\n'+txt(b).slice(0,800)+'\n```'); break;
      case 'divider': lines.push('---'); break;
      case 'image': lines.push(ind+'[이미지]'); break;
      case 'bookmark': case 'embed': lines.push(ind+'[링크] '+txt(b).slice(0,100)); break;
      case 'table': lines.push(ind+'[표] '+[].map.call(b.querySelectorAll('tr'), function(r){ return [].map.call(r.querySelectorAll('td,th'), txt).join(' | '); }).join(' / ').slice(0,600)); break;
      case 'page': case 'alias':
        var a=b.querySelector('a[href]'); var pt=txt(b);
        if(b===content || b.querySelector('h1')===titleEl) return;
        pages.push({title:pt.slice(0,80), url:a?a.href:''}); lines.push(ind+'[페이지] '+pt.slice(0,80)); break;
      case 'column_list': case 'column': break;
      default: if(t) lines.push(ind+t);
    }
  });
  var body = lines.filter(function(l){ return l.trim(); }).join('\n');
  if(!blocks.length) body = txt(content).slice(0,MAX);
  // 사이드바(로그인했을 때) 페이지 목록
  var side = [].map.call(document.querySelectorAll('.notion-sidebar a[href], nav a[href]'), function(a){ return {title:txt(a).slice(0,60), url:a.href}; })
    .filter(function(x){ return x.title && /[0-9a-f]{32}/.test(x.url); }).slice(0,30);
  return JSON.stringify({url:location.href, title:title.slice(0,120), body:body.slice(0,MAX), more:body.length>MAX, databases:tables, subpages:pages.slice(0,30), sidebar:side,
    editable: !!document.querySelector('.notion-page-content [contenteditable=true]')});
})
