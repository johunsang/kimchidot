"""글·콘텐츠 도구의 화면 스크립트(app/src/main/assets/js)를 로그인 없이 볼 수 있는 화면에서 시험한다.
앱(ContentJs.call)과 같은 모양: 파일 글자 + "(" + 인자 JSON + ")".  사용: python3 tests/content_js_check.py
(이 맥은 무거운 일 전에 sh ~/Documents/dev/keke-play/tools/local-gate.sh 로 감싼다)"""
import json, os, sys
from playwright.sync_api import sync_playwright
JS = os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'assets', 'js')
def src(f): return open(os.path.join(JS, f), encoding='utf-8').read().strip().rstrip(';')
def call(pg, f, args): return json.loads(pg.evaluate(src(f) + '(' + json.dumps(args, ensure_ascii=False) + ')'))
CASES = [
  ('블로그 검색', 'https://m.search.naver.com/search.naver?where=m_blog&query=%EA%B9%80%EC%B9%98%EC%B0%8C%EA%B0%9C', 'content_list.js', {'max': 5, 'kind': 'blog'},
     lambda r: r['count'] >= 3 and all(i['title'] and 'blog.naver.com' in i['url'] for i in r['items'])),
  ('카페 검색', 'https://m.search.naver.com/search.naver?where=m_cafe&query=%EA%B9%80%EC%B9%98%EC%B0%8C%EA%B0%9C', 'content_list.js', {'max': 5, 'kind': 'cafe'},
     lambda r: r['count'] >= 3 and all('cafe.naver.com' in i['url'] for i in r['items'])),
  ('공개 블로그 글 목록', 'https://m.blog.naver.com/dailyez', 'content_list.js', {'max': 5},
     lambda r: r['count'] >= 3),
  ('공개 블로그 글 읽기', 'https://m.blog.naver.com/dailyez/224465239494', 'content_read.js', {'max': 3000},
     lambda r: len(r['title']) > 5 and len(r['body']) > 500 and r['author'] and r['images']),
  ('카페 글(비회원→로그인 감지)', 'https://m.cafe.naver.com/ca-fe/web/cafes/babharu/articles/write', 'content_read.js', {},
     lambda r: r.get('login_required') is True),
  ('노션 공개 페이지(체크리스트·토글)', 'https://pouncing-venus-0eb.notion.site/Getting-Started-bc8ae5b4c2794a59a9d39d682e2cc766', 'notion_read.js', {'max': 4000},
     lambda r: '- [ ] Click anywhere' in r['body'] and '- [x]' in r['body'] and '▸ ' in r['body']),
  ('노션 공개 페이지(데이터베이스)', 'https://elllla.notion.site/Tasks-632c1d3931bf456199d171f553a7a0e3', 'notion_read.js', {},
     lambda r: r['databases'] and r['databases'][0]['columns'][:2] == ['Task', 'Status'] and len(r['databases'][0]['rows']) >= 5),
]
MOCK = '''<div class="se-documentTitle"><div class="se-text-paragraph" contenteditable="true"></div></div>
<div class="se-content"><div class="se-component se-text"><p class="se-text-paragraph" contenteditable="true"></p></div></div>
<textarea placeholder="문구 입력..."></textarea><div contenteditable="true" aria-label="캡션" id="lex"></div><input type="password">
<div class="notion-page-content"><div data-block-id="1"><div contenteditable="true" id="n1">첫 줄</div></div></div>
<script>window.got=[];
lex.addEventListener('paste',e=>{e.preventDefault();got.push(['lex',e.clipboardData.getData('text/plain')])});
n1.addEventListener('keydown',e=>{if(e.key=='Enter'){e.preventDefault();var d=document.createElement('div');d.setAttribute('data-block-id','2');d.innerHTML='<div contenteditable=true id=n2></div>';document.querySelector('.notion-page-content').appendChild(d);document.getElementById('n2').focus()}});
document.addEventListener('paste',e=>{if(e.target.id=='n2'){e.preventDefault();got.push(['notion',e.clipboardData.getData('text/plain')])}},true);</script>'''
fails = 0
with sync_playwright() as p:
    b = p.chromium.launch(channel='chrome', headless=True)
    ctx = b.new_context(**p.devices['Pixel 7'], locale='ko-KR')
    for name, url, f, args, ok in CASES:
        pg = ctx.new_page()
        try:
            pg.goto(url, wait_until='domcontentloaded', timeout=30000); pg.wait_for_timeout(3500)
            if 'notion' in url: pg.wait_for_selector('.notion-page-content [data-block-id]', timeout=25000); pg.wait_for_timeout(2500)
            r = call(pg, f, args); good = bool(ok(r))
        except Exception as e:
            r, good = {'error': str(e)[:200]}, False
        fails += not good
        print(('✅' if good else '❌'), name, '·', json.dumps(r, ensure_ascii=False)[:(220 if good else 1500)])
        pg.close()
    pg = ctx.new_page(); pg.set_content(MOCK)
    pg.evaluate(src('editor.js'))
    fields = json.loads(pg.evaluate('__ke.list()'))['fields']
    nv = json.loads(pg.evaluate("__ke.naver(" + json.dumps({'title': '김치찌개 끓이는 법', 'body': '## 재료\n- 김치\n\n오늘은 **맛있게** 끓였어요.', 'tags': ['김치찌개', '집밥']}, ensure_ascii=False) + ")"))
    ins = json.loads(pg.evaluate("__ke.insert(4, '캡션 글\\n#태그', {})"))
    pg.evaluate('__ke.notionEnd()'); pg.evaluate("__ke.pasteActive('# 제목\\n- [ ] 할 일', '')")
    got = pg.evaluate('got')
    checks = [('편집 칸 목록(비밀번호 칸 뺌)', len(fields) == 5 and fields[0]['label'] == '제목'),
              ('네이버 에디터 제목·본문', nv['title'] and nv['body'] and '#김치찌개' in pg.inner_text('.se-content')),
              ('인스타 캡션 붙여넣기', ins['how'] == 'paste' and ['lex', '캡션 글\n#태그'] in got),
              ('노션 끝에 블록 만들고 붙여넣기', ['notion', '# 제목\n- [ ] 할 일'] in got)]
    for n, g in checks:
        fails += not g; print(('✅' if g else '❌'), '편집 모의 화면 ·', n)
    b.close()
print('실패', fails); sys.exit(1 if fails else 0)
