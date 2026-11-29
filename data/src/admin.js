// 관리 화면(data.gimchi.app/admin): ADMIN_TOKEN 이 있어야 데이터가 보인다. 김치 앱에는 없다. 읽기 전용.
import { LIMITS } from "./usage.js";

const TABLES = ["foreign_centers", "metrics", "dev_seen", "e2e_runs", "fx", "weather", "quotes", "news", "prices", "flights", "sports_events", "sports_table", "holidays", "tracked", "air", "travel_alarm", "festivals", "nonces", "api_calls", "runs"];
const kstDay = (off = 0) => new Date(Date.now() + 9 * 3600e3 + off * 86400e3).toISOString().slice(0, 10);

// 키 이름(값은 보이지 않음): 서버에 있나 + 상태
const KEYS = [
  ["RAPIDAPI_KEY", "RapidAPI"], ["APP_KEY", "앱 서명"], ["ADMIN_TOKEN", "관리"], ["DATA_GO_KR_KEY", "공공데이터포털"], ["NAVER_CLIENT_ID", "네이버 검색"], ["NAVER_CLIENT_SECRET", "네이버 검색"],
  ["KMDB_KEY", "KMDb(영화)"], ["OMDB_KEY", "OMDb(영화 평점)"], ["KOPIS_KEY", "KOPIS(공연)"], ["SPOTIFY_CLIENT_ID", "Spotify"], ["SPOTIFY_CLIENT_SECRET", "Spotify"], ["TMDB_KEY", "TMDB"], ["KOBIS_KEY", "KOBIS"],
  ["API_SPORTS_KEY", "API-Sports"], ["SEOUL_KEY", "서울 열린데이터"], ["ECOS_KEY", "한국은행 ECOS"], ["OPINET_KEY", "오피넷"], ["SAFETYDATA_KEY", "재난문자"], ["FOODSAFETY_KEY", "식품안전나라"],
  ["EX_KEY", "도로공사"], ["KOSIS_KEY", "KOSIS"], ["KAKAO_REST_KEY", "카카오"]];
async function relayInfo(env) {
  const t0 = Date.now();
  const h = await fetch("https://relay.gimchi.app/health", { signal: AbortSignal.timeout(8000) }).then(r => r.ok).catch(() => false);
  const ms = Date.now() - t0;
  const s = env.ADMIN_TOKEN ? await fetch("https://relay.gimchi.app/admin/stats", { headers: { authorization: "Bearer " + env.ADMIN_TOKEN }, signal: AbortSignal.timeout(8000) })
    .then(r => r.ok ? r.json() : null).catch(() => null) : null;
  const today = kstDay();
  const day = k => (s?.rows || []).filter(r => r.day === today && r.k === k).reduce((a, r) => a + r.n, 0);
  const tot = k => (s?.totals || []).find(r => r.k === k)?.n ?? 0;
  return { up: h, ms, msg_today: s ? day("message") : null, reg_today: s ? day("register") : null, reg_total: s ? tot("register") : null, since: s?.since ?? null,
    msg_7d: s ? (s.rows || []).filter(r => r.k === "message" && r.day >= kstDay(-6)).reduce((a, r) => a + r.n, 0) : null };
}

export async function usage(env, JOBS = {}) {
  const today = kstDay(), month = today.slice(0, 7);
  const q = (sql, ...a) => env.DB.prepare(sql).bind(...a).all().then(r => r.results);
  const [td, mo, last3, hourly, runs] = await Promise.all([
    q("SELECT api, SUM(n) n FROM api_calls WHERE day = ? GROUP BY api", today),
    q("SELECT api, SUM(n) n FROM api_calls WHERE day LIKE ? GROUP BY api", month + "%"),
    q("SELECT api, day, SUM(n) n FROM api_calls WHERE day >= ? AND day < ? GROUP BY api, day", kstDay(-3), today),
    q("SELECT day, hour, api, n FROM api_calls WHERE day >= ? ORDER BY day, hour", kstDay(-1)),
    q("SELECT * FROM runs ORDER BY job")]);
  const T = Object.fromEntries(td.map(r => [r.api, r.n])), MO = Object.fromEntries(mo.map(r => [r.api, r.n]));
  const R = Object.fromEntries(runs.map(r => [r.job, r]));
  const names = [...new Set([...Object.keys(LIMITS), ...Object.keys(T), ...Object.keys(MO)])];
  const apis = names.map(api => {
    const L = LIMITS[api] || {}, t = T[api] || 0, m = MO[api] || 0;
    const rem = L.rapid ? R["rapid:" + L.rapid]?.rows ?? null : null;
    const dayPct = L.day ? t / L.day * 100 : null;
    const monPct = L.month ? (rem != null ? (1 - rem / L.month) * 100 : m / L.month * 100) : null;
    // 운영계정 필요: 지난 3일 모두 하루 한도의 70% 이상
    const hot = L.day ? [1, 2, 3].every(k => (last3.find(r => r.api === api && r.day === kstDay(-k))?.n || 0) >= L.day * 0.7) : false;
    return { api, id: L.id || null, kind: L.kind || "기타", today: t, month: m, day_limit: L.day || null, month_limit: L.month || null, remaining: rem,
      unit: L.unit || null, note: L.note || null, day_pct: dayPct, month_pct: monPct, warn: (dayPct ?? 0) >= 80 || (monPct ?? 0) >= 80, need_prod: hot };
  }).sort((a, b) => (b.warn - a.warn) || ((b.day_pct ?? b.month_pct ?? 0) - (a.day_pct ?? a.month_pct ?? 0)) || (b.today - a.today));
  // 시간대별(최근 2일, 실시간 조회 API만)
  const RT = new Set(Object.entries(LIMITS).filter(([, v]) => v.kind === "realtime").map(([k]) => k));
  const series = {};
  for (const r of hourly) if (RT.has(r.api)) { const k = `${r.day.slice(5)} ${String(r.hour).padStart(2, "0")}`; (series[k] ||= {})[r.api] = r.n; }
  // 표 행 수·DB 용량
  const counts = {}; let size = null;
  for (const t of TABLES) {
    const r = await env.DB.prepare(`SELECT COUNT(*) c FROM ${t}`).run().catch(() => null);
    counts[t] = r?.results?.[0]?.c ?? null; size = r?.meta?.size_after ?? size;
  }
  const jobs = runs.filter(r => !r.job.includes(":") && r.job !== "odds_credits").map(r => {
    const every = JOBS[r.job]?.[0]; const next = every ? Math.max(r.at + (r.ok ? every : every / 4), 0) : null;
    return { job: r.job, at: r.at, ok: !!r.ok, rows: r.rows, note: r.note, next };
  });
  // 서비스·사용 현황(개수만)
  const met = await q("SELECT day, k, n FROM metrics WHERE day >= ?", kstDay(-13));
  const sumK = (pre, from) => met.filter(r => r.k.startsWith(pre) && r.day >= from).reduce((a, r) => a + r.n, 0);
  const features = {}; for (const r of met.filter(r => r.k.startsWith("f:"))) { const f = features[r.k.slice(2)] ||= { today: 0, d7: 0 }; if (r.day === today) f.today += r.n; if (r.day >= kstDay(-6)) f.d7 += r.n; }
  const dau = (await q("SELECT COUNT(*) c FROM dev_seen WHERE period = ?", "d:" + today))[0]?.c ?? 0;
  const dauDays = await q("SELECT substr(period, 3) day, COUNT(*) c FROM dev_seen WHERE substr(period, 1, 2) = 'd:' AND substr(period, 3) >= ? GROUP BY period ORDER BY period", kstDay(-13));
  const wk = await q("SELECT period, COUNT(*) c FROM dev_seen WHERE substr(period, 1, 2) = 'w:' GROUP BY period ORDER BY period DESC LIMIT 1");
  const vers = await q("SELECT ver, COUNT(*) c FROM dev_seen WHERE period = ? GROUP BY ver ORDER BY c DESC", "d:" + today);
  const vm = env.CF_VERSION_METADATA || {};
  const server = { data: { up: true, version: vm.id || null, deployed: vm.timestamp || null, err_today: sumK("err:", today), err_7d: sumK("err:", kstDay(-6)) }, relay: await relayInfo(env) };
  const keys = KEYS.map(([k, label]) => ({ key: k, label, present: !!env[k] }));
  const e2e = (await q("SELECT * FROM e2e_runs ORDER BY at DESC LIMIT 5")).map(r => ({ ...r, detail: (() => { try { return JSON.parse(r.detail || "[]"); } catch { return []; } })() }));
  const req = { today: met.filter(r => r.k === "cf:req" && r.day === today).reduce((a, r) => a + r.n, 0), cron: met.filter(r => r.k === "cf:cron" && r.day === today).reduce((a, r) => a + r.n, 0) };
  const cost = {
    items: [
      { name: "RapidAPI Live Sports Odds PRO", amount: "$30/월", note: "sport-agent 와 공용 · 카드 자동결제" },
      { name: "RapidAPI 그 밖 구독", amount: "$0", note: "ExchangeRate·코인 뉴스·AeroDataBox·Booking·Product Search·Streaming Availability·Netflix 무료 플랜" },
      { name: "gimchi.app 도메인", amount: "US$14.20/년", note: "Cloudflare Registrar · 갱신 2027-11-12 · 자동 갱신" },
      { name: "공공데이터포털·네이버", amount: "₩0", note: "개발계정·무료" },
      { name: "Cloudflare Workers·D1·DO", amount: "무료 한도 안", note: "아래 사용량" }],
    cf: { req_today: req.today, req_limit: 100000, cron_today: req.cron, db_bytes: size, db_limit: 5 * 1024 ** 3 },
  };
  return { today, month, apis, series, tables: counts, db_bytes: size, jobs, server, keys, e2e, cost,
    use: { dau, wau: wk[0]?.c ?? 0, week: wk[0]?.period?.slice(2) ?? null, dau_days: dauDays, versions: vers, features }, opensky: "OpenSky 는 폰이 직접 부른다(익명 하루 400크레딧/기기) — 서버 집계 없음",
    rule: "운영계정 필요 = 지난 3일 모두 하루 한도의 70% 이상 · 경고 = 오늘(또는 이번 달) 80% 이상", at: Math.floor(Date.now() / 1000) };
}

export const PAGE = `<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="robots" content="noindex"><title>김치 서비스 현황</title>
<style>
:root{--bg:#fafaf8;--card:#fff;--ink:#1d1d1f;--sub:#6e6e73;--line:#e5e5ea;--red:#E8412C;--amber:#c77700;--green:#1b8a4b}
@media (prefers-color-scheme:dark){:root{--bg:#141414;--card:#1e1e1e;--ink:#f2f2f2;--sub:#9a9a9a;--line:#333;--amber:#e6a23c;--green:#4cc27a}}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--ink);font:14px/1.5 -apple-system,BlinkMacSystemFont,"Apple SD Gothic Neo",system-ui,sans-serif}
main{max-width:1100px;margin:0 auto;padding:20px 16px 60px}h1{font-size:20px;margin:0 0 4px}h2{font-size:15px;margin:26px 0 8px}
.sub{color:var(--sub);font-size:12px}.card{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:12px 14px;overflow-x:auto}
table{border-collapse:collapse;width:100%;font-variant-numeric:tabular-nums}th,td{text-align:left;padding:6px 8px;border-bottom:1px solid var(--line);white-space:nowrap}
th{color:var(--sub);font-weight:600;font-size:12px}td.n{text-align:right}.bar{height:6px;background:var(--line);border-radius:3px;min-width:80px}
.bar i{display:block;height:6px;border-radius:3px;background:var(--green)}.w i{background:var(--amber)}.x i{background:var(--red)}
.tag{display:inline-block;padding:1px 7px;border-radius:9px;font-size:11px;font-weight:600}.t-warn{background:#fdecc8;color:#8a5300}.t-prod{background:#fde2dd;color:#a1260f}
.t-ok{background:#ddf3e6;color:#17663a}.kpi{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:10px}.kpi div{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:10px 12px}
.kpi b{display:block;font-size:22px}.kpi .sub{display:block}#login{max-width:360px;margin:80px auto}input,button{font:inherit;padding:9px 12px;border-radius:10px;border:1px solid var(--line);background:var(--card);color:var(--ink)}
button{background:var(--red);color:#fff;border:0;cursor:pointer}svg text{fill:var(--sub);font-size:10px}
</style></head><body><main>
<div id="login"><h1>🥬 김치 서비스 현황</h1><p class="sub">ADMIN_TOKEN 을 넣으세요(이 브라우저 탭에만 기억).</p>
<form onsubmit="go(event)"><input id="tok" type="password" placeholder="토큰" style="width:100%" autocomplete="off"><p><button>열기</button></p></form><p id="err" class="sub"></p></div>
<div id="app" hidden></div></main>
<script>
const $=s=>document.querySelector(s), esc=s=>String(s??"").replace(/[&<>"]/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;"}[c]));
const fmt=n=>n==null?"–":Number(n).toLocaleString("ko-KR"), pct=p=>p==null?"–":p.toFixed(p<10?1:0)+"%";
const ago=t=>{const s=Math.floor(Date.now()/1000-t);return s<60?s+"초 전":s<3600?Math.floor(s/60)+"분 전":s<86400?Math.floor(s/3600)+"시간 전":Math.floor(s/86400)+"일 전"};
async function go(e){e&&e.preventDefault();const t=$("#tok").value||sessionStorage.getItem("kd");if(!t)return;
 const r=await fetch("/admin/usage",{headers:{authorization:"Bearer "+t}});if(!r.ok){$("#err").textContent="토큰이 맞지 않아요";return}
 sessionStorage.setItem("kd",t);$("#login").hidden=true;$("#app").hidden=false;draw(await r.json())}
function bar(p){const c=p==null?"":p>=80?"x":p>=60?"w":"";return '<div class="bar '+c+'"><i style="width:'+Math.min(100,p||0)+'%"></i></div>'}
function chart(series){const ks=Object.keys(series).sort();if(!ks.length)return '<p class="sub">아직 실시간 호출 기록이 없어요</p>';
 const apis=[...new Set(ks.flatMap(k=>Object.keys(series[k])))],tot=ks.map(k=>Object.values(series[k]).reduce((a,b)=>a+b,0)),mx=Math.max(1,...tot);
 const W=Math.max(600,ks.length*22),H=170,bw=W/ks.length;const col=["#E8412C","#2f7de1","#1b8a4b","#c77700","#7a4fd6","#d14d8b","#0aa3a3","#888"];
 let s='<svg width="'+W+'" height="'+(H+34)+'" role="img" aria-label="시간대별 호출">';
 ks.forEach((k,i)=>{let y=H;apis.forEach((a,j)=>{const v=series[k][a]||0;if(!v)return;const h=v/mx*(H-10);y-=h;s+='<rect x="'+(i*bw+3)+'" y="'+y+'" width="'+(bw-6)+'" height="'+h+'" fill="'+col[j%col.length]+'"><title>'+esc(k+"시 "+a+": "+v)+'</title></rect>'});
  if(i%3==0)s+='<text x="'+(i*bw+2)+'" y="'+(H+14)+'">'+esc(k)+'시</text>'});
 s+='</svg><p class="sub">'+apis.map((a,j)=>'<span style="color:'+col[j%col.length]+'">■</span> '+esc(a)).join(" · ")+' (최대 '+fmt(mx)+'건/시간)</p>';return s}
function tagOk(ok,yes,no){return ok?'<span class="tag t-ok">'+yes+'</span>':'<span class="tag t-prod">'+no+'</span>'}
function sec(t,body){return '<h2>'+t+'</h2><div class="card">'+body+'</div>'}
function tbl(head,rows){return '<table><tr>'+head.map(x=>'<th>'+x+'</th>').join("")+'</tr>'+rows.join("")+'</table>'}
function draw(d){const warn=d.apis.filter(a=>a.warn),prod=d.apis.filter(a=>a.need_prod),S=d.server,U=d.use,E=d.e2e[0];
 const late=d.jobs.filter(j=>!j.ok);
 let h='<h1>🥬 김치 서비스 현황</h1><p class="sub">'+esc(d.today)+' · '+esc(ago(d.at))+'</p>';
 h+='<div class="kpi">'
  +'<div>🟢 데이터 서버<b>'+(S.data.up?'정상':'멈춤')+'</b><span class="sub">오류 오늘 '+fmt(S.data.err_today)+'</span></div>'
  +'<div>'+(S.relay.up?'🟢':'🔴')+' 친구 중계<b>'+(S.relay.up?S.relay.ms+'ms':'응답 없음')+'</b><span class="sub">메시지 오늘 '+fmt(S.relay.msg_today)+'</span></div>'
  +'<div>📱 오늘 기기<b>'+fmt(U.dau)+'</b><span class="sub">이번 주 '+fmt(U.wau)+'</span></div>'
  +'<div>🔌 바깥 호출<b>'+fmt(d.apis.reduce((a,b)=>a+b.today,0))+'</b><span class="sub">이번 달 '+fmt(d.apis.reduce((a,b)=>a+b.month,0))+'</span></div>'
  +'<div>⚠️ 한도 경고<b style="color:var(--amber)">'+warn.length+'</b><span class="sub">운영계정 '+prod.length+'</span></div>'
  +'<div>🧪 e2e<b>'+(E?fmt(E.pass)+' / '+fmt(E.pass+E.fail+(E.other||0)):'–')+'</b><span class="sub">'+(E?esc(E.date)+' · FAIL '+fmt(E.fail):'아직 없음')+'</span></div>'
  +'<div>🗂️ 수집 실패<b style="color:'+(late.length?'var(--red)':'inherit')+'">'+late.length+'</b><span class="sub">DB '+(d.db_bytes?(d.db_bytes/1048576).toFixed(1)+' MB':'–')+'</span></div></div>';
 // 1 서버
 h+=sec('🖥️ 서버',tbl(['서버','상태','배포','오류(오늘·7일)','기타'],[
  '<tr><td>kimchi-data</td><td>'+tagOk(S.data.up,'정상','멈춤')+'</td><td class="sub">'+esc((S.data.version||'–').slice(0,8))+' · '+esc(S.data.deployed?ago(Date.parse(S.data.deployed)/1000):'–')+'</td><td class="n">'+fmt(S.data.err_today)+' · '+fmt(S.data.err_7d)+'</td><td class="sub">data.gimchi.app</td></tr>',
  '<tr><td>kimchi-relay</td><td>'+tagOk(S.relay.up,'정상','응답 없음')+'</td><td class="sub">'+fmt(S.relay.ms)+'ms</td><td class="n">–</td><td class="sub">메시지 오늘 '+fmt(S.relay.msg_today)+' · 7일 '+fmt(S.relay.msg_7d)+' · 가입 오늘 '+fmt(S.relay.reg_today)+' · 누적 '+fmt(S.relay.reg_total)+' (11/13 집계 시작)'+'</td></tr>']));
 // 2 사용
 const days=U.dau_days||[],mx=Math.max(1,...days.map(x=>x.c));
 const spark='<svg width="'+Math.max(200,days.length*26)+'" height="70">'+days.map((x,i)=>'<rect x="'+(i*26+2)+'" y="'+(52-x.c/mx*48)+'" width="20" height="'+(x.c/mx*48)+'" fill="#E8412C"><title>'+esc(x.day+': '+x.c)+'</title></rect><text x="'+(i*26+2)+'" y="66">'+esc(x.day.slice(8))+'</text>').join("")+'</svg>';
 const feats=Object.entries(U.features||{}).sort((a,b)=>b[1].d7-a[1].d7);
 h+=sec('📱 사용(개수만)','<div class="kpi"><div>오늘 기기<b>'+fmt(U.dau)+'</b></div><div>이번 주('+esc(U.week||'')+')<b>'+fmt(U.wau)+'</b></div><div>앱 버전<b style="font-size:15px">'+(U.versions.map(v=>esc(v.ver)+' · '+fmt(v.c)).join('<br>')||'–')+'</b></div></div>'
  +'<p class="sub">하루 기기 수(14일)</p>'+spark
  +tbl(['기능','오늘','7일'],feats.map(([k,v])=>'<tr><td>'+esc(k)+'</td><td class="n">'+fmt(v.today)+'</td><td class="n">'+fmt(v.d7)+'</td></tr>')));
 // 3 수집
 h+=sec('🗂️ 데이터 수집',tbl(['작업','마지막','결과','다음','행','메모'],d.jobs.map(j=>'<tr><td>'+esc(j.job)+'</td><td>'+esc(ago(j.at))+'</td><td>'+tagOk(j.ok,'성공','실패')+'</td><td class="sub">'+(j.next?(()=>{const m=Math.round((j.next*1000-Date.now())/60000);return m<=0?'곧':m<60?m+'분 뒤':Math.round(m/60)+'시간 뒤'})():'–')+'</td><td class="n">'+fmt(j.rows)+'</td><td class="sub">'+esc((j.note||'').slice(0,50))+'</td></tr>'))
  +'<p class="sub">표 행 수 · DB '+(d.db_bytes?(d.db_bytes/1048576).toFixed(2)+' MB':'–')+'</p>'+tbl(['표','행'],Object.entries(d.tables).map(([t,c])=>'<tr><td>'+esc(t)+'</td><td class="n">'+fmt(c)+'</td></tr>')));
 // 4 한도
 h+=sec('🔌 운영계정 신청 필요',prod.length?prod.map(a=>'<span class="tag t-prod">'+esc(a.api)+(a.id?' ('+esc(a.id)+')':'')+'</span> ').join(""):'<span class="tag t-ok">없음</span>');
 h+=sec('📈 실시간 API 시간대별(2일)',chart(d.series));
 h+=sec('🔌 바깥 API 호출·한도',tbl(['API','종류','오늘','하루 한도','','이번 달','월 한도·남음','','상태'],d.apis.map(a=>'<tr><td>'+esc(a.api)+(a.id?' <span class="sub">'+esc(a.id)+'</span>':'')+'</td><td class="sub">'+(a.kind=="realtime"?"실시간":a.kind=="collect"?"수집":"기타")+'</td><td class="n">'+fmt(a.today)+'</td><td class="n">'+fmt(a.day_limit)+'</td><td>'+(a.day_limit?bar(a.day_pct)+'<span class="sub">'+pct(a.day_pct)+'</span>':'')+'</td><td class="n">'+fmt(a.month)+'</td><td class="n">'+fmt(a.month_limit)+(a.remaining!=null?' <span class="sub">'+fmt(a.remaining)+'</span>':'')+'</td><td>'+(a.month_limit?bar(a.month_pct)+'<span class="sub">'+pct(a.month_pct)+'</span>':'')+'</td><td>'+(a.need_prod?'<span class="tag t-prod">운영계정</span>':a.warn?'<span class="tag t-warn">80%↑</span>':'<span class="tag t-ok">여유</span>')+'</td></tr>'))+'<p class="sub">📡 OpenSky: 폰이 직접(서버 집계 없음)</p>');
 // 5 키
 h+=sec('🔑 키',d.keys.map(k=>'<span class="tag '+(k.present?'t-ok':'t-warn')+'">'+(k.present?'✓':'…')+' '+esc(k.label)+' <span style="opacity:.6">'+esc(k.key)+'</span></span> ').join("")+'<p class="sub">✓ 서버 반영 · … 사용자 조치 필요</p>');
 // 비용
 const C=d.cost;if(C){const rp=C.cf.req_today/C.cf.req_limit*100,dp=(C.cf.db_bytes||0)/C.cf.db_limit*100;
  h+=sec('💳 비용',tbl(['항목','금액','메모'],C.items.map(x=>'<tr><td>'+esc(x.name)+'</td><td class="n">'+esc(x.amount)+'</td><td class="sub">'+esc(x.note)+'</td></tr>'))
   +'<p class="sub">Cloudflare 무료 한도 대비(데이터 서버)</p>'+tbl(['','오늘','무료 한도','',''],[
    '<tr><td>Workers 요청</td><td class="n">'+fmt(C.cf.req_today)+'</td><td class="n">'+fmt(C.cf.req_limit)+'/일</td><td>'+bar(rp)+'</td><td class="sub">'+pct(rp)+' · cron '+fmt(C.cf.cron_today)+'</td></tr>',
    '<tr><td>D1 저장</td><td class="n">'+(C.cf.db_bytes?(C.cf.db_bytes/1048576).toFixed(1)+' MB':'–')+'</td><td class="n">5 GB</td><td>'+bar(dp)+'</td><td class="sub">'+pct(dp)+'</td></tr>']))}
 // 6 품질
 h+=sec('🧪 품질(e2e)',d.e2e.length?tbl(['날짜','PASS','FAIL','기타','실패 사례'],d.e2e.map(e=>'<tr><td>'+esc(e.date)+'</td><td class="n">'+fmt(e.pass)+'</td><td class="n">'+fmt(e.fail)+'</td><td class="n">'+fmt(e.other)+'</td><td class="sub">'+esc((e.detail||[]).slice(0,12).join(', '))+'</td></tr>')):'<span class="sub">아직 없음 · POST /admin/e2e</span>');
 $("#app").innerHTML=h}
if(sessionStorage.getItem("kd"))go();
</script></body></html>`;
