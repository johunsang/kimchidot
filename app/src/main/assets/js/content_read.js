// 지금 열린 글 하나 읽기(네이버 블로그·카페 글, 인스타 게시물, 일반 기사): 제목·글쓴이·날짜·본문(소제목 표시)·사진·태그·공감/댓글 수·댓글
// 사용: (이 함수)({max:6000}) → JSON 문자열
(function(A){
  A = A || {}; var MAX = A.max || 6000;
  // 데스크톱 네이버 블로그는 본문이 iframe(mainFrame) 안에 있다
  var D = document;
  try { var f=document.querySelector('iframe#mainFrame,iframe#cafe_main'); if(f && f.contentDocument && f.contentDocument.body) D=f.contentDocument; } catch(e){}
  function q(s){ var l=s.split(/\s*,\s*/); for(var i=0;i<l.length;i++){ var e=D.querySelector(l[i]); if(e && (e.innerText||e.textContent||'').trim()) return e; } return null; }
  if(/nidlogin|accounts\/login|\/login(?:\/|\?|$)/.test(location.href)) return JSON.stringify({url:location.href, login_required:true, note:'로그인 화면. 사용자가 직접 로그인해야 함'});
  function txt(e){ return ((e && (e.innerText||e.textContent))||'').replace(/[​ ]/g,' ').replace(/[ \t]+/g,' ').trim(); }
  function meta(p){ var m=document.querySelector('meta[property="'+p+'"],meta[name="'+p+'"]'); return m?m.content||'':''; }
  var title = txt(q('.se-title-text, .se_title, .tit_h3, .ArticleTitle .title_text, h3.title_text, .tit_area h2, .post_title, h1')) || meta('og:title') || document.title;
  var author = txt(q('.blog_author, .nick, .ArticleWriterProfile .nickname, .nickname, .writer, .author, [rel=author]')) || meta('author') || meta('og:article:author');
  var root = q('.se-main-container, #postViewArea, .se_component_wrap, #postContent, .ArticleContentBox .article_viewer, .article_viewer, .post_ct, .se-viewer, article, main') || D.body;
  var lines = [];
  var comps = root.querySelectorAll('.se-component');
  if (comps.length) {
    // 스마트에디터 ONE: 덩어리마다 종류를 붙인다
    [].forEach.call(comps, function(c){
      var cl=c.className;
      if(/se-documentTitle/.test(cl)) return;
      if(/se-sectionTitle/.test(cl)) lines.push('## '+txt(c));
      else if(/se-quotation/.test(cl)) lines.push('> '+txt(c));
      else if(/se-image|se-imageStrip|se-imageGroup/.test(cl)) lines.push('[사진'+(txt(c)?': '+txt(c):'')+']');
      else if(/se-oglink|se-link/.test(cl)) lines.push('[링크] '+txt(c).slice(0,80));
      else if(/se-map/.test(cl)) lines.push('[지도] '+txt(c).slice(0,80));
      else if(/se-table/.test(cl)) lines.push('[표] '+txt(c).slice(0,300));
      else if(/se-horizontalLine/.test(cl)) lines.push('---');
      else { var t=txt(c); if(t) lines.push(t); }
    });
  } else {
    var t=(root.innerText||'').replace(/[​]/g,'').replace(/\n\s*\n+/g,'\n').trim();
    if(t.length<40) t = meta('og:description') || t;
    lines = t.split('\n');
  }
  var body = lines.filter(function(l){return l && l.trim()}).join('\n');
  var images = [].map.call(root.querySelectorAll('img'), function(i){ return (i.getAttribute('data-lazy-src')||i.currentSrc||i.src||'').replace(/type=w\d+_blur/,'type=w800'); })
    .filter(function(s){ return s && s.indexOf('data:')!=0 && !/sticker|emoticon|profile|static\/blog|btn_|ico_/.test(s); }).filter(function(s,i,a){return a.indexOf(s)==i}).slice(0,10);
  var tags = [];
  [].forEach.call(D.querySelectorAll('a'), function(a){ var t=txt(a); if(/^#[^\s#]{1,30}$/.test(t) && tags.indexOf(t)<0) tags.push(t); });
  (body.match(/#[가-힣A-Za-z0-9_]{2,30}/g)||[]).forEach(function(t){ if(tags.indexOf(t)<0) tags.push(t); });
  var head = txt(q('.blog_header, .se-documentTitle, .ArticleTopBtns, .article_info, .tit_area, header')) + ' ' + txt(D.body).slice(0,1500);
  var date = (head.match(/\d{4}\.\s?\d{1,2}\.\s?\d{1,2}\.?(?:\s?\d{1,2}:\d{2})?|\d+\s*(?:분|시간|일|주)\s*전/)||[''])[0];
  var all = txt(D.body);
  function num(re){ var m=all.match(re); return m?m[1]:''; }
  var likes = txt(q('.u_likeit_text, .like_count, .u_cnt._count')) || num(/(?:공감|좋아요)\s*([\d,.]+만?)/);
  var comments = txt(q('.comment_count, .num_comment, .CommentBox .comment_count')) || num(/댓글\s*([\d,]+)/);
  var views = num(/조회\s*([\d,]+)/);
  if(/instagram\.com/.test(location.hostname)){
    var od = meta('og:description'); // "좋아요 12개, 댓글 3개 - 아이디 님, 날짜: "캡션""
    var m1 = od.match(/([\d,.]+만?)\s*(?:likes|개의 좋아요|좋아요)/i) || od.match(/좋아요\s*([\d,.]+)/);
    var m2 = od.match(/([\d,.]+)\s*(?:comments|개의 댓글|댓글)/i) || od.match(/댓글\s*([\d,.]+)/);
    if(m1) likes=m1[1]; if(m2) comments=m2[1];
    var cap = od.split(/:\s*["“]/).slice(1).join(': ').replace(/["”]\s*$/,'');
    if(cap && body.length<40) body = cap;
  }
  var cmts = [].map.call(D.querySelectorAll('.u_cbox_comment, .comment_box, .CommentItem, li.comment, [class*=comment_item], ul ul li[role]'), function(c){
      var who=txt(c.querySelector('.u_cbox_nick, .comment_nickname, .nick, .nickname, a[role=link], h3, h2'));
      var said=txt(c.querySelector('.u_cbox_contents, .text_comment, .comment_text_view, .comment_text, span[dir=auto]')) || '';
      return said ? (who?who+': ':'')+said.slice(0,160) : '';
    }).filter(Boolean).slice(0,15);
  return JSON.stringify({url:location.href, title:title.slice(0,150), author:author.slice(0,40), date:date, likes:likes, comments:comments, views:views,
    tags:tags.slice(0,30), images:images, body:body.slice(0,MAX), more:body.length>MAX, comment_list:cmts});
})
