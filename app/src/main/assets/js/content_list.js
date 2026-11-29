// 지금 화면의 글 목록 뽑기(블로그·카페 검색, 이웃 새 글, 내 블로그 글 목록, 카페 글 목록, 인스타 게시물 칸, 노션 검색 결과)
// 사용: (이 함수)({max:20, kind:'blog'|'cafe'|'insta'|'notion'(선택)}) → JSON 문자열
(function(A){
  A = A || {}; var MAX = A.max || 20;
  var host = location.hostname;
  var POST = [
    /blog\.naver\.com\/[A-Za-z0-9_-]+\/\d{6,}/, /blog\.naver\.com\/PostView/,
    /cafe\.naver\.com\/[^?#]*\/\d{3,}/, /cafe\.naver\.com\/.*articles\/\d+/, /ArticleRead/, /cafes\/\d+\/articles\/\d+/,
    /instagram\.com\/(?:[^\/]+\/)?(?:p|reel)\/[\w-]+/,
    /notion\.(?:so|site|com)\/.*[0-9a-f]{32}/, /notion\.(?:so|site|com)\/[^?#]*-[0-9a-f]{32}/
  ];
  var TIME = /(\d+\s*(?:초|분|시간|일|주|개월|달|년)\s*전|방금|어제|\d{4}\s*[.\-]\s*\d{1,2}\s*[.\-]\s*\d{1,2}\.?|\d{1,2}\.\s?\d{1,2}\.|\d{1,2}:\d{2})/;
  function norm(h){
    try{ var u=new URL(h, location.href);
      if(/PostView|ArticleRead/.test(u.pathname)){ var k=['blogId','logNo','clubid','articleid']; var q=k.filter(function(x){return u.searchParams.get(x)}).map(function(x){return x+'='+u.searchParams.get(x)}).join('&'); return u.origin+u.pathname+'?'+q; }
      return u.origin+u.pathname.replace(/\/$/,'');
    }catch(e){ return h; }
  }
  function txt(e){ return ((e && (e.innerText||e.textContent))||'').replace(/\s+/g,' ').trim(); }
  var KIND = {blog:/blog\.naver\.com/, cafe:/cafe\.naver\.com/, insta:/instagram\.com/, notion:/notion\.(?:so|site|com)/}[A.kind||''];
  var isPost = function(h){ return (!KIND || KIND.test(h)) && POST.some(function(r){return r.test(h)}); };
  var groups = {}, order = [];
  [].forEach.call(document.querySelectorAll('a[href]'), function(a){
    var h=a.href; if(!h||h.indexOf('javascript')==0) return;
    if(!isPost(h)) return;
    if(/[?&](?:commentNo|cpage)=|#comment|\/comments?(?:$|[\/?])/.test(h)) return;
    var k=norm(h); if(!groups[k]){ groups[k]=[]; order.push(k); } groups[k].push(a);
  });
  // 글 링크가 없으면(일반 사이트) 글자가 긴 링크를 쓴다
  if(!order.length) [].forEach.call(document.querySelectorAll('a[href]'), function(a){
    var t=txt(a); if(t.length<12||t.length>160||/^javascript/.test(a.href)) return;
    var k=norm(a.href); if(!groups[k]){ groups[k]=[]; order.push(k); } groups[k].push(a);
  });
  function common(list){
    var c=list[0];
    while(c && !list.every(function(x){return c.contains(x)})) c=c.parentElement;
    // 한 글짜리 덩어리로 넓히기: 글 링크가 이 글 것뿐인 동안 위로
    var up=c, k=0;
    while(up && up.parentElement && k<6){
      var p=up.parentElement, other=[].some.call(p.querySelectorAll('a[href]'), function(a){ return isPost(a.href) && norm(a.href)!==norm(list[0].href); });
      if(other || txt(p).length>1200) break; up=p; k++;
    }
    return up||c;
  }
  var out=[];
  for(var i=0;i<order.length && out.length<MAX;i++){
    var k=order[i], as=groups[k], box=common(as); if(!box) continue;
    var texts=as.map(txt).filter(function(t){return t.length>=2 && !TIME.test(t.length<16?t:'@@')});
    var heads=[].map.call(box.querySelectorAll('h1,h2,h3,h4,strong,.title,.tit,[class*=title]'),txt).filter(function(t){return t.length>=4&&t.length<=120});
    var title=(texts.filter(function(t){return t.length>=4&&t.length<=120})[0])||heads[0]||'';
    var img=null, best=0;
    [].forEach.call(box.querySelectorAll('img'), function(m){ var r=m.getBoundingClientRect(); var s=(m.naturalWidth||r.width)*(m.naturalHeight||r.height); if(s>best && (r.width>=40||m.naturalWidth>=80)){best=s; img=m;} });
    if(!title && img && img.alt && img.alt.length>3) title=img.alt;
    if(!title) continue;
    var summary=texts.filter(function(t){return t!==title && t.length>title.length && t.indexOf(title)<0}).sort(function(a,b){return b.length-a.length})[0]||'';
    var all=txt(box);
    if(!summary){ var rest=all.replace(title,'').trim(); if(rest.length>30) summary=rest; }
    var time=(all.match(TIME)||[''])[0];
    var author='';
    [].some.call(box.querySelectorAll('a[href]'), function(a){
      var t=txt(a); if(!t||t===title||t.length>30||TIME.test(t)) return false;
      if(/blog\.naver\.com\/[A-Za-z0-9_-]+\/?$|cafe\.naver\.com\/[A-Za-z0-9_-]+\/?$|cafes\/\d+\/?$|instagram\.com\/[\w.]+\/?$/.test(a.href)){ author=t; return true; }
      return false;
    });
    if(!author && time){ var ls=(box.innerText||'').split('\n').map(function(x){return x.trim()}).filter(Boolean); var ti=ls.findIndex(function(x){return x.indexOf(time)>=0}); for(var j=ti-1;j>=0&&j>=ti-2;j--){ if(ls[j].length<=25 && ls[j]!==title && !/^[·・]$/.test(ls[j])){ author=ls[j]; break; } } }
    var nums={};
    [['like',/(?:공감|좋아요|likes?)\s*([\d,.]+만?)/i],['comments',/(?:댓글|comments?)\s*([\d,.]+만?)/i],['views',/(?:조회수?|views?)\s*([\d,.]+만?)/i]].forEach(function(p){ var m=all.match(p[1]); if(m) nums[p[0]]=m[1]; });
    var src=img?(img.currentSrc||img.src||img.getAttribute('data-src')||''):'';
    out.push({id:out.length+1,title:title.slice(0,120),summary:summary.slice(0,200),author:author,time:time,image:src.indexOf('data:')==0?'':src,
      url:as[0].href,counts:nums});
  }
  return JSON.stringify({site:host,page:document.title.slice(0,60),count:out.length,items:out});
})
