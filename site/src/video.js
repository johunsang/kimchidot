// The static asset binding can return the entire film for a byte-range request.
// Serving the requested bytes allows native players to seek to a chapter.
// 직접 설치 APK: 정적 파일은 한 개 25MB 까지라 조각(/dl/kimchidot.apk.NN, tools/publish-apk.sh)을 차례로 이어 붙여 내려 준다.
async function apk(request, env, ctx) {
  const at = path => env.ASSETS.fetch(new Request(new URL(path, request.url)));
  const metaRes = await at('/dl/meta.json');
  if (metaRes.status !== 200) return new Response('Not found', { status: 404 });
  const meta = await metaRes.json();
  const headers = new Headers({
    'Content-Type': 'application/vnd.android.package-archive',
    'Content-Disposition': 'attachment; filename="kimchidot-' + meta.version + '.apk"',
    'Content-Length': String(meta.size),
    'Cache-Control': 'public, max-age=300',
    'X-Content-Type-Options': 'nosniff',
  });
  if (request.method === 'HEAD') return new Response(null, { headers });
  if (request.method !== 'GET') return new Response('Method not allowed', { status: 405 });
  // 세기: 앱이 스스로 받는 것(자동 업데이트)과 사람이 브라우저로 받는 것을 나눈다. 누가 받았는지는 남기지 않는다
  const ua = request.headers.get('User-Agent') || '';
  const fromApp = new URL(request.url).searchParams.has('u') || /okhttp/i.test(ua);
  const kind = fromApp ? 'update_download' : (/bot|spider|crawl|curl|wget|python|preview|facebookexternalhit|kakaotalk-scrap|slack/i.test(ua) || !ua ? 'other' : 'download');
  ctx.waitUntil(bump(env, kind, meta.version));
  const out = new FixedLengthStream(meta.size);
  ctx.waitUntil((async () => {
    try {
      for (const part of meta.parts) {
        const res = await at('/dl/' + part);
        if (res.status !== 200) throw new Error('missing ' + part);
        await res.body.pipeTo(out.writable, { preventClose: true });
      }
      await out.writable.close();
    } catch (error) { await out.writable.abort(error).catch(() => {}); }
  })());
  return new Response(out.readable, { headers });
}

// ---------- 받기·업데이트 횟수(D1 kimchi-site-stats: 날짜·종류·버전별 합계만) ----------
const day = () => new Date(Date.now() + 9 * 3600e3).toISOString().slice(0, 10);   // 한국 날짜
async function bump(env, kind, ver) {
  try {
    await env.STATS.prepare('INSERT INTO hits(day,kind,ver,n) VALUES(?,?,?,1) ON CONFLICT(day,kind,ver) DO UPDATE SET n=n+1')
      .bind(day(), kind, String(ver || '').slice(0, 20)).run();
  } catch (error) { /* 세기가 실패해도 받기는 계속 */ }
}
// 앱이 업데이트를 끝냈다고 알림(버전 숫자만 받는다)
async function done(request, env) {
  if (request.method !== 'POST') return new Response('Method not allowed', { status: 405 });
  const to = (new URL(request.url).searchParams.get('to') || '').replace(/[^0-9.]/g, '').slice(0, 20);
  if (!to) return new Response('bad', { status: 400 });
  // 지금 올려 둔 버전일 때만 센다(아무 숫자나 보내 집계 표를 끝없이 늘리는 것 방지, 2026-11-27 보안 점검 E6)
  const meta = await env.ASSETS.fetch(new Request(new URL('/dl/meta.json', request.url))).then((r) => r.json()).catch(() => null);
  if (!meta || meta.version !== to) return new Response('ok');
  await bump(env, 'updated', to);
  return new Response('ok');
}
// 글자 수와 상관없이 끝까지 비교한다(비밀값을 한 글자씩 맞혀 가는 것 방지)
function sameText(a, b) { a = String(a || ''); b = String(b); let x = a.length ^ b.length; for (let i = 0; i < b.length; i++) x |= (a.charCodeAt(i % (a.length || 1)) || 0) ^ b.charCodeAt(i); return x === 0; }
const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
async function stats(request, env) {
  const page = (body) => new Response('<!doctype html><html lang="ko"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex"><title>김치닷 받기 현황</title>' +
    '<style>body{margin:0;background:#0e0f12;color:#f4f5f7;font:15px/1.6 -apple-system,BlinkMacSystemFont,"Apple SD Gothic Neo",system-ui,sans-serif}main{max-width:760px;margin:0 auto;padding:28px 16px 60px}h1{font-size:24px}h2{font-size:17px;margin:28px 0 8px}table{border-collapse:collapse;width:100%}td,th{padding:7px 10px;border-bottom:1px solid #2b2e36;text-align:right}td:first-child,th:first-child{text-align:left}th{color:#9ba1ac;font-weight:600}.big{display:flex;gap:12px;flex-wrap:wrap}.big div{flex:1;min-width:150px;background:#1b1d22;border-radius:16px;padding:14px 16px}.big b{display:block;font-size:30px}.big span{color:#9ba1ac;font-size:13px}input,button{font:inherit;padding:10px 14px;border-radius:12px;border:1px solid #4a4f5a;background:#262930;color:#fff}button{background:#f2452e;border:0;font-weight:700}small{color:#9ba1ac}</style><main>' + body + '</main></html>',
    { headers: { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store' } });
  const form = (msg) => page('<h1>김치닷 받기 현황</h1><form method="post"><p><input type="password" name="k" placeholder="관리 비밀값" autofocus> <button>보기</button></p></form>' + (msg ? '<p><small>' + esc(msg) + '</small></p>' : ''));
  if (request.method !== 'POST') return form('');
  const k = (await request.formData()).get('k') || '';
  if (!env.STATS_TOKEN || !sameText(k, env.STATS_TOKEN)) return form('비밀값이 맞지 않아요');
  const rows = (await env.STATS.prepare('SELECT day,kind,ver,n FROM hits ORDER BY day DESC, ver DESC').all()).results || [];
  const sum = (f) => rows.filter(f).reduce((a, r) => a + r.n, 0);
  const today = day();
  const label = { download: '직접 받기', update_download: '자동 업데이트 받기', updated: '업데이트 완료', other: '그 밖(봇·점검)' };
  const kinds = ['download', 'update_download', 'updated'];
  let h = '<h1>김치닷 받기 현황</h1><p><small>2026-11-26부터 셉니다. 누가 받았는지는 남기지 않고 날짜·버전별 합계만 있어요. 받기는 시작한 횟수라 중간에 끊긴 것도 들어가요.</small></p>';
  h += '<div class="big">' + kinds.map((x) => '<div><span>' + label[x] + '</span><b>' + sum((r) => r.kind === x) + '</b><span>오늘 ' + sum((r) => r.kind === x && r.day === today) + '</span></div>').join('') + '</div>';
  const days = [...new Set(rows.map((r) => r.day))];
  h += '<h2>날짜별</h2><table><tr><th>날짜</th>' + kinds.map((x) => '<th>' + label[x] + '</th>').join('') + '<th>' + label.other + '</th></tr>' +
    days.map((d) => '<tr><td>' + esc(d) + '</td>' + [...kinds, 'other'].map((x) => '<td>' + sum((r) => r.day === d && r.kind === x) + '</td>').join('') + '</tr>').join('') + '</table>';
  const vers = [...new Set(rows.map((r) => r.ver))];
  h += '<h2>버전별</h2><table><tr><th>버전</th>' + kinds.map((x) => '<th>' + label[x] + '</th>').join('') + '</tr>' +
    vers.map((v) => '<tr><td>' + esc(v) + '</td>' + kinds.map((x) => '<td>' + sum((r) => r.ver === v && r.kind === x) + '</td>').join('') + '</tr>').join('') + '</table>';
  return page(h);
}

// ---------- 보안 헤더와 https 강제(2026-11-27 보안 점검) ----------
// PC 화면(/pc/)은 폰과 주고받는 열쇠를 브라우저에 두므로 가장 좁게: 스크립트는 이 사이트 것만, 연결은 중계 서버만.
const CSP_PC = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' https: data: blob:; connect-src 'self' https://relay.gimchi.app wss://relay.gimchi.app; font-src 'self'; frame-ancestors 'none'; base-uri 'none'; object-src 'none'; form-action 'none'";
const CSP_SITE = "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; img-src 'self' https: data:; media-src 'self'; font-src 'self'; connect-src 'self'; frame-src https://www.youtube-nocookie.com https://www.youtube.com; frame-ancestors 'none'; base-uri 'self'; object-src 'none'; form-action 'self'";
function secure(response, path) {
  const h = new Headers(response.headers);
  const pc = path === '/pc' || path.startsWith('/pc/');
  h.set('Strict-Transport-Security', 'max-age=15552000; includeSubDomains');
  h.set('X-Content-Type-Options', 'nosniff');
  h.set('X-Frame-Options', 'DENY');
  h.set('Referrer-Policy', pc ? 'no-referrer' : 'strict-origin-when-cross-origin');
  h.set('Permissions-Policy', `camera=(), geolocation=(), payment=(), microphone=(${pc ? 'self' : ''})`);
  if ((h.get('content-type') || '').includes('text/html')) h.set('Content-Security-Policy', pc ? CSP_PC : CSP_SITE);
  return new Response(response.body, { status: response.status, statusText: response.statusText, headers: h });
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    // 암호화 없는 http 로 들어오면 https 로 보낸다(공용 와이파이에서 설치 파일·PC 화면 스크립트 바꿔치기 방지). 로컬 개발은 그대로
    if (url.protocol === 'http:' && url.hostname !== 'localhost' && url.hostname !== '127.0.0.1') {
      url.protocol = 'https:';
      return new Response(null, { status: 301, headers: { Location: url.toString(), 'Strict-Transport-Security': 'max-age=15552000; includeSubDomains' } });
    }
    return secure(await route(request, env, ctx), url.pathname);
  },
};

const site = {
  async fetch(request, env, ctx) {
    const path = new URL(request.url).pathname;
    if (path === '/download/kimchidot.apk') return apk(request, env, ctx);
    if (path === '/dl/done') return done(request, env);
    if (path === '/dl/stats') return stats(request, env);
    const resource = await env.ASSETS.fetch(request);
    if (resource.status !== 200) return resource;

    const headers = new Headers(resource.headers);
    headers.set('Accept-Ranges', 'bytes');
    const range = request.headers.get('Range');
    const full = () => new Response(resource.body, { status: 200, headers });
    if (!range || request.method !== 'GET') return full();

    const match = /^bytes=(\d*)-(\d*)$/.exec(range);
    if (!match || (!match[1] && !match[2])) return full();
    const knownSize = Number(headers.get('Content-Length'));
    const file = knownSize ? null : await resource.blob();
    const size = knownSize || file.size;
    const [, first, last] = match;
    const start = first ? Number(first) : Math.max(0, size - Number(last));
    const end = first && last ? Math.min(size - 1, Number(last)) : size - 1;
    if (start > end || start >= size) {
      if (!file) await resource.body.cancel();
      return new Response(null, { status: 416, headers: { 'Content-Range': 'bytes */' + size } });
    }

    headers.set('Content-Range', 'bytes ' + start + '-' + end + '/' + size);
    headers.set('Content-Length', String(end - start + 1));
    const body = start === 0 && end === size - 1
      ? file || resource.body
      : (file || await resource.blob()).slice(start, end + 1);
    return new Response(body, { status: 206, headers });
  }
};
const route = (request, env, ctx) => site.fetch(request, env, ctx);
