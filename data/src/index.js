// 김치 공개 데이터 Worker: 정해진 주기에 공개 API 를 불러 D1 에 쌓고, 김치 앱이 읽기 전용으로 조회한다.
// 원칙: 개인정보·사용자 질문 원문은 저장하지도 기록(log)하지도 않는다. 공개 데이터만.
import { flushCalls, flushMetrics, metric, seeDevice } from "./usage.js";
import { usage, PAGE } from "./admin.js";
import { airJob, airFor, holidaysKrJob, travelJob, qTravel, qAirport, qForecast, qPharmacy, qEr, festivalJob, qFestival, qDrug, icnFlight, qRtms, qBenefit, qLh, kacFlight, qBus } from "./kr.js";
import { sportsJob, standingsJob, holidaysJob, oddsJob, qSports, qHolidays, resolveSymbol } from "./more.js";
import { qIdol } from "./idol.js";
import { foreignJob, qForeignCenter } from "./foreign.js";
import { qTour } from "./tour.js";
import { qAirportBus, qExchange, qTrain } from "./global.js";

const H = 3600, D = 86400;
const now = () => Math.floor(Date.now() / 1000);
const UA = { "user-agent": "Mozilla/5.0 (kimchi-data)" };

// ───────── 수집 대상 (공개 목록) ─────────
const CITIES = {
  서울: [37.5665, 126.978], 부산: [35.1796, 129.0756], 인천: [37.4563, 126.7052], 대구: [35.8714, 128.6014],
  대전: [36.3504, 127.3845], 광주: [35.1595, 126.8526], 울산: [35.5384, 129.3114], 수원: [37.2636, 127.0286],
  세종: [36.48, 127.289], 제주: [33.4996, 126.5312], 강릉: [37.7519, 128.8761], 전주: [35.8242, 127.148],
  청주: [36.6424, 127.489], 춘천: [37.8813, 127.7298], 창원: [35.2279, 128.6811], 포항: [36.019, 129.3435],
};
const FX = ["USD", "JPY", "EUR", "CNY", "GBP", "AUD", "CAD", "HKD", "SGD", "THB", "VND", "TWD", "PHP", "CHF", "NZD", "MYR", "IDR"];
const FX_NAME = { USD: "미국 달러", JPY: "일본 엔", EUR: "유로", CNY: "중국 위안", GBP: "영국 파운드", AUD: "호주 달러",
  CAD: "캐나다 달러", HKD: "홍콩 달러", SGD: "싱가포르 달러", THB: "태국 바트", VND: "베트남 동", TWD: "대만 달러",
  PHP: "필리핀 페소", CHF: "스위스 프랑", NZD: "뉴질랜드 달러", MYR: "말레이시아 링깃", IDR: "인도네시아 루피아" };
// [기호, 이름, 종류, 별칭…]
const STOCKS = [
  ["^KS11", "코스피", "index", "kospi"], ["^KQ11", "코스닥", "index", "kosdaq"], ["^GSPC", "S&P 500", "index", "에스앤피", "sp500"],
  ["^IXIC", "나스닥", "index", "nasdaq"], ["^DJI", "다우존스", "index", "다우"], ["^N225", "니케이225", "index", "닛케이", "일본 증시"],
  ["005930.KS", "삼성전자", "stock", "삼전"], ["000660.KS", "SK하이닉스", "stock", "하이닉스"], ["373220.KS", "LG에너지솔루션", "stock", "엘지엔솔"],
  ["005380.KS", "현대차", "stock", "현대자동차"], ["000270.KS", "기아", "stock"], ["035420.KS", "NAVER", "stock", "네이버"],
  ["035720.KS", "카카오", "stock"], ["068270.KS", "셀트리온", "stock"], ["207940.KS", "삼성바이오로직스", "stock", "삼바"],
  ["005490.KS", "POSCO홀딩스", "stock", "포스코"], ["105560.KS", "KB금융", "stock"], ["012450.KS", "한화에어로스페이스", "stock", "한화에어로"],
  ["AAPL", "애플", "stock", "apple"], ["NVDA", "엔비디아", "stock", "nvidia"], ["TSLA", "테슬라", "stock", "tesla"],
  ["MSFT", "마이크로소프트", "stock", "microsoft", "마소"], ["GOOGL", "알파벳(구글)", "stock", "구글", "google"],
  ["AMZN", "아마존", "stock", "amazon"], ["META", "메타", "stock", "페이스북"], ["GC=F", "금 선물", "commodity", "금값", "gold", "금"],
  ["CL=F", "WTI 원유", "commodity", "유가", "기름값", "원유"],
];
const COINS = [["KRW-BTC", "비트코인", "btc"], ["KRW-ETH", "이더리움", "eth"], ["KRW-XRP", "리플", "xrp"], ["KRW-SOL", "솔라나", "sol"],
  ["KRW-DOGE", "도지코인", "doge", "도지"], ["KRW-ADA", "에이다", "ada"], ["KRW-USDT", "테더", "usdt"]];
// 주제: [구글 뉴스 주제, 연합뉴스 RSS]. 구글은 Cloudflare 에서 막힐 때가 있어 연합뉴스로 대신한다.
const NEWS_TOPICS = { 주요: ["", "news"], 경제: ["BUSINESS", "economy"], 기술: ["TECHNOLOGY", "industry"], 연예: ["ENTERTAINMENT", "entertainment"],
  스포츠: ["SPORTS", "sports"], 사회: ["NATION", "society"], 세계: ["WORLD", "international"], 건강: ["HEALTH", "health"],
  정치: ["", "politics"], 문화: ["", "culture"], 코인: ["", ""] };   // 코인은 cryptoNewsJob 이 채운다
// 가격 추적 공개 목록(RapidAPI product-search 구독 시). 하루 몇 개씩 돌아가며.
const PRICE_ITEMS = ["아이폰 17", "갤럭시 S26", "에어팟 프로 3", "갤럭시 버즈3 프로", "닌텐도 스위치 2", "플레이스테이션 5",
  "다이슨 에어랩", "맥북 에어 M4", "아이패드 에어", "로봇청소기", "애플워치", "갤럭시 워치"];
// 항공권 노선(RapidAPI booking 구독 시). 30일 뒤 출발 편도 최저가.
const ROUTES = [["ICN", "NRT", "도쿄"], ["ICN", "KIX", "오사카"], ["ICN", "FUK", "후쿠오카"], ["ICN", "BKK", "방콕"],
  ["ICN", "DAD", "다낭"], ["ICN", "TPE", "타이베이"], ["ICN", "CEB", "세부"], ["ICN", "HKG", "홍콩"], ["GMP", "CJU", "제주"],
  ["ICN", "SIN", "싱가포르"], ["ICN", "GUM", "괌"], ["ICN", "CDG", "파리"], ["ICN", "LAX", "로스앤젤레스"]];

// 보관 기간(일)
const KEEP = { fx: 400, weather: 14, quotes: 90, news: 7, prices: 180, flights: 60, sports_events: 30, sports_table: 30, air: 3 };

// ───────── 수집 작업: [주기(초), 함수, 필요한 RapidAPI 구독, 바깥 요청 수] ─────────
// 무료 Workers 는 실행 한 번에 바깥 요청 50번까지 → 합이 BUDGET 을 넘는 작업은 다음 실행(30분 뒤)으로 미룬다
const BUDGET = 45;
const JOBS = {
  fx: [3 * H, fxJob, "exchangerate", 1],
  weather: [H, weatherJob, null, 2],
  stocks: [30 * 60, stocksJob, null, 4],
  coins: [30 * 60, coinsJob, null, 1],
  sports: [30 * 60, sportsJob, null, 8],
  standings: [6 * H, standingsJob, null, 6],
  news: [2 * H, newsJob, null, 10],
  holidays: [7 * D, holidaysJob, null, 2],                 // Nager.Date(예비)
  holidays_kr: [7 * D, holidaysKrJob, "go", 12],          // 한국천문연구원 특일(공식, 나중에 써서 덮어씀)
  air: [H, airJob, "go", 1],                               // 에어코리아 측정소(공식 미세먼지)
  travel: [D, travelJob, "go", 1],                         // 외교부 여행경보
  festival: [D, festivalJob, "go", 1],
  foreign: [7 * D, foreignJob, "go", 2],                   // 출입국·외국인관서 + 가족센터(다국어 김치)                     // 한국관광공사 축제
  odds: [3 * H, oddsJob, "odds", 2],
  cryptonews: [12 * H, cryptoNewsJob, "crypto-news", 1],
  prices: [D, pricesJob, "product-search", 3],          // 월 100회 중 약 90
  flights: [2 * D, flightsJob, "booking", 1],           // 월 20회 중 약 15(이틀에 노선 하나)
  cleanup: [6 * H, cleanupJob, null, 0],
};

async function j(url, init = {}, ms = 15000) {
  const r = await fetch(url, { ...init, signal: AbortSignal.timeout(ms) });
  if (!r.ok) throw new Error(`${r.status} ${new URL(url).host}`);
  return r.json();
}
// RapidAPI: 응답 헤더의 남은 한도를 runs 'rapid:<이름>' 에 남긴다(관리 화면)
async function rapid(env, host, path) {
  const r = await fetch(`https://${host}${path}`, { headers: { "x-rapidapi-key": env.RAPIDAPI_KEY, "x-rapidapi-host": host }, signal: AbortSignal.timeout(25000) });
  const rem = [...r.headers].find(([k]) => /x-ratelimit-(.*requests?|api-request|api-units)-remaining/i.test(k) && !/hard-limit/i.test(k))?.[1];
  if (rem != null) await env.DB.prepare("INSERT OR REPLACE INTO runs VALUES (?,?,?,?,NULL)").bind("rapid:" + host.split(".")[0], now(), r.ok ? 1 : 0, Number(rem)).run().catch(() => {});
  if (!r.ok) throw new Error(`${r.status} ${host}`);
  return r.json();
}
const subs = env => new Set([...String(env.RAPID_SUBS || "").split(",").map(s => s.trim()).filter(Boolean), ...(env.DATA_GO_KR_KEY ? ["go"] : [])]);
async function insert(env, sql, rows) {
  if (!rows.length) return 0;
  const st = env.DB.prepare(sql);
  await env.DB.batch(rows.map(r => st.bind(...r)));
  return rows.length;
}

async function fxJob(env) {
  const d = await rapid(env, "exchangerate-api.p.rapidapi.com", "/rapid/latest/USD");
  const krw = d.rates?.KRW; if (!krw) throw new Error("no KRW");
  const t = now();
  return insert(env, "INSERT INTO fx VALUES (?,?,?,?)",
    FX.filter(c => d.rates[c]).map(c => [c, krw / d.rates[c], "ExchangeRate-API", t]));
}

async function weatherJob(env) {
  const names = Object.keys(CITIES), lat = names.map(n => CITIES[n][0]).join(","), lon = names.map(n => CITIES[n][1]).join(",");
  const [w, a] = await Promise.all([
    j(`https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code&forecast_days=2&timezone=Asia%2FSeoul`, {}, 25000),
    j(`https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${lat}&longitude=${lon}&current=pm10,pm2_5`, {}, 25000).catch(() => null),
  ]);
  const ws = Array.isArray(w) ? w : [w], as = Array.isArray(a) ? a : a ? [a] : [];
  const t = now();
  return insert(env, "INSERT INTO weather VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)", names.map((n, i) => {
    const c = ws[i]?.current || {}, dd = ws[i]?.daily || {}, q = as[i]?.current || {};
    const tomorrow = dd.time?.[1] ? `${wcode(dd.weather_code?.[1])} ${dd.temperature_2m_min?.[1]}~${dd.temperature_2m_max?.[1]}° 비 ${dd.precipitation_probability_max?.[1] ?? "?"}%` : null;
    return [n, c.temperature_2m, c.apparent_temperature, c.relative_humidity_2m, c.wind_speed_10m, c.weather_code,
      dd.temperature_2m_max?.[0], dd.temperature_2m_min?.[0], dd.precipitation_probability_max?.[0], tomorrow,
      q.pm10 ?? null, q.pm2_5 ?? null, "Open-Meteo", t];
  }));
}

async function spark(syms) {
  const out = {};
  for (let i = 0; i < syms.length; i += 20) {
    const d = await j(`https://query1.finance.yahoo.com/v8/finance/spark?symbols=${syms.slice(i, i + 20).map(encodeURIComponent).join(",")}&range=1d&interval=1d`, { headers: UA }).catch(() => ({}));
    Object.assign(out, d);
  }
  return out;
}
function quoteRows(d, list, t) {
  const rows = [];
  for (const [sym, name, kind] of list) {
    const m = d[sym], price = m?.close?.filter(v => v != null).pop(); if (!price) continue;
    const prev = m.chartPreviousClose ?? m.previousClose;
    rows.push([sym, name, kind, price, prev, prev ? (price / prev - 1) * 100 : null, sym.endsWith(".KS") || sym.endsWith(".KQ") || sym.startsWith("^K") ? "KRW" : "USD", "Yahoo Finance", t]);
  }
  return rows;
}
async function stocksJob(env) {
  const t = now();
  const tracked = (await env.DB.prepare("SELECT symbol, name, kind FROM tracked WHERE last_q > ? ORDER BY last_q DESC LIMIT 40").bind(t - 14 * D).all()).results
    .map(r => [r.symbol, r.name, r.kind]).filter(r => !STOCKS.some(s => s[0] === r[0]));
  const list = [...STOCKS, ...tracked];
  const rows = quoteRows(await spark(list.map(x => x[0])), list, t);
  if (!rows.length) throw new Error("no quotes");
  return insert(env, "INSERT INTO quotes VALUES (?,?,?,?,?,?,?,?,?)", rows);
}

async function coinsJob(env) {
  const d = await j(`https://api.upbit.com/v1/ticker?markets=${COINS.map(c => c[0]).join(",")}`);
  const t = now(), by = Object.fromEntries(d.map(x => [x.market, x]));
  return insert(env, "INSERT INTO quotes VALUES (?,?,?,?,?,?,?,?,?)", COINS.filter(c => by[c[0]]).map(([m, name]) => {
    const x = by[m]; return [m, name, "coin", x.trade_price, x.prev_closing_price, x.signed_change_rate * 100, "KRW", "업비트", t];
  }));
}

const unxml = s => s.replace(/<!\[CDATA\[|\]\]>/g, "").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&amp;/g, "&").trim();
async function rss(url) {
  const r = await fetch(url, { headers: UA, signal: AbortSignal.timeout(15000) }).catch(() => null);
  if (!r?.ok) return [];
  return (await r.text()).split("<item>").slice(1, 31).map(it => {
    const g = tag => unxml((it.match(new RegExp(`<${tag}[^>]*>([\\s\\S]*?)</${tag}>`)) || [])[1] || "");
    let title = g("title"), press = g("source");
    if (press && title.endsWith(" - " + press)) title = title.slice(0, -press.length - 3);
    return { title, link: g("link"), guid: g("guid") || g("link") || title, press, pub: Math.floor(Date.parse(g("pubDate")) / 1000) || now() };
  }).filter(x => x.title);
}
async function newsJob(env) {
  const t = now(); let n = 0;
  for (const [topic, [g, y]] of Object.entries(NEWS_TOPICS)) {
    if (!g && !y) continue;
    let items = [], src = "Google 뉴스";
    if (env.NEWS_GOOGLE && (topic === "주요" || g)) items = await rss(g ? `https://news.google.com/rss/headlines/section/topic/${g}?hl=ko&gl=KR&ceid=KR:ko` : "https://news.google.com/rss?hl=ko&gl=KR&ceid=KR:ko");
    if (!items.length) { items = (await rss(`https://www.yna.co.kr/rss/${y}.xml`)).map(x => ({ ...x, press: "연합뉴스" })); src = "연합뉴스"; }
    n += await insert(env, "INSERT OR REPLACE INTO news VALUES (?,?,?,?,?,?,?,?)",
      items.map(x => [topic + ":" + x.guid.slice(-60), topic, x.title, x.link, x.press, x.pub, src, t]));
  }
  if (!n) throw new Error("no news");
  return n;
}

// RapidAPI Cryptocurrency News(사용자 BASIC 구독, 월 100회) → 12시간마다 출처 하나씩 돌아가며(월 60회)
async function cryptoNewsJob(env) {
  const NAMES = { coindesk: "CoinDesk", cointelegraph: "Cointelegraph", decrypt: "Decrypt" };
  const srcs = ["coindesk", "cointelegraph", "decrypt"], i = Math.floor(now() / (12 * H)) % srcs.length, t = now();
  const d = await rapid(env, "cryptocurrency-news2.p.rapidapi.com", "/v1/" + srcs[i]);
  return insert(env, "INSERT OR REPLACE INTO news VALUES (?,?,?,?,?,?,?,?)", (d.data || []).slice(0, 20).map(x =>
    ["코인:" + String(x.url).slice(-60), "코인", x.title, x.url, NAMES[srcs[i]], Math.floor(Date.parse(x.createdAt) / 1000) || t, NAMES[srcs[i]], t]));
}

// RapidAPI Real-Time Product Search(구글 쇼핑). 무료 한도가 작아 하루 3개씩 돌아가며.
async function pricesJob(env) {
  const per = Number(env.PRICE_PER_RUN || 3), day = Math.floor(now() / D), t = now(), rows = [];
  for (let k = 0; k < per; k++) {
    const item = PRICE_ITEMS[(day * per + k) % PRICE_ITEMS.length];
    const d = await rapid(env, "real-time-product-search.p.rapidapi.com", `/search?q=${encodeURIComponent(item)}&country=kr&language=ko&limit=20`);
    const list = (d.data?.products || []).map(p => ({ p, price: num(p.offer?.price ?? p.price) })).filter(x => x.price);
    // 케이스·필름 같은 부속품 빼기: 값이 중앙값의 35% 미만이면 버린다
    const sorted = list.map(x => x.price).sort((a, b) => a - b), med = sorted[Math.floor(sorted.length / 2)] || 0;
    for (const { p, price } of list.filter(x => x.price >= med * 0.35).sort((a, b) => a.price - b.price).slice(0, 5))
      rows.push([item, p.product_title, price, "KRW", p.offer?.store_name || p.store_name || null, p.offer?.offer_page_url || p.product_page_url || null, "Google 쇼핑", t]);
  }
  return insert(env, "INSERT INTO prices VALUES (?,?,?,?,?,?,?,?)", rows);
}

// RapidAPI Booking.com(booking-com15) 항공권. 하루 2노선씩 돌아가며, 30일 뒤 편도.
async function flightsJob(env) {
  const per = Number(env.FLIGHT_PER_RUN || 1), day = Math.floor(now() / (2 * D)), t = now(), rows = [];
  const dep = new Date(Date.now() + 30 * D * 1000).toISOString().slice(0, 10);
  for (let k = 0; k < per; k++) {
    const [a, b, name] = ROUTES[(day * per + k) % ROUTES.length];
    const d = await rapid(env, "booking-com15.p.rapidapi.com",
      `/api/v1/flights/searchFlights?fromId=${a}.AIRPORT&toId=${b}.AIRPORT&departDate=${dep}&adults=1&sort=CHEAPEST&cabinClass=ECONOMY&currency_code=KRW`);
    for (const o of (d.data?.flightOffers || []).slice(0, 5)) {
      const pb = o.priceBreakdown?.total, seg = o.segments?.[0];
      const price = pb ? pb.units + (pb.nanos || 0) / 1e9 : null;
      const airline = seg?.legs?.[0]?.carriersData?.[0]?.name || null;
      if (price) rows.push([`${a}-${b}`, dep, price, pb.currencyCode || "KRW", airline, Math.max(0, (seg?.legs?.length || 1) - 1), "Booking.com", t]);
    }
  }
  return insert(env, "INSERT INTO flights VALUES (?,?,?,?,?,?,?,?)", rows);
}

async function cleanupJob(env) {
  const t = now(); let n = 0;
  for (const [tb, days] of Object.entries(KEEP)) {
    const r = await env.DB.prepare(`DELETE FROM ${tb} WHERE at < ?`).bind(t - days * D).run();
    n += r.meta?.changes || 0;
  }
  await env.DB.prepare("DELETE FROM tracked WHERE last_q < ?").bind(t - 14 * D).run();
  await env.DB.prepare("DELETE FROM nonces WHERE at < ?").bind(t - 600).run();
  const d60 = new Date((t - 60 * D + 9 * H) * 1000).toISOString().slice(0, 10);
  await env.DB.prepare("DELETE FROM dev_seen WHERE substr(period, 1, 2) = 'd:' AND substr(period, 3) < ?").bind(d60).run();
  await env.DB.prepare("DELETE FROM metrics WHERE day < ?").bind(d60).run();
  await env.DB.prepare("DELETE FROM api_calls WHERE day < ?").bind(new Date((t - 90 * D + 9 * H) * 1000).toISOString().slice(0, 10)).run();
  return n;
}

async function run(env, only, force = false) {
  const s = subs(env), t = now(), out = {};
  const last = Object.fromEntries((await env.DB.prepare("SELECT job, at, ok, note FROM runs").all()).results.map(r => [r.job, r]));
  let spent = 0;
  for (const [name, [every, fn, need, cost = 1]] of Object.entries(JOBS)) {
    if (only && only !== name) continue;
    if (need && !s.has(need)) { out[name] = "구독 안 됨"; continue; }
    const l = last[name];
    // 실패한 작업은 주기의 1/4 뒤 다시 시도
    if (!force && l && t - l.at < (l.ok ? every : every / 4) - 60) continue;
    if (!only && spent + cost > BUDGET) { out[name] = "다음 실행으로"; continue; }
    spent += cost;
    try {
      fn.note = null;
      const rows = await fn(env);
      out[name] = rows;
      await env.DB.prepare("INSERT OR REPLACE INTO runs VALUES (?,?,1,?,?)").bind(name, t, rows, fn.note || null).run();
    } catch (e) {
      out[name] = "실패: " + String(e.message || e).slice(0, 120);
      await env.DB.prepare("INSERT OR REPLACE INTO runs VALUES (?,?,0,0,?)").bind(name, t, out[name] + (l?.note?.startsWith("cur=") ? " " + l.note : "")).run();
    }
  }
  return out;
}

// ───────── 조회 ─────────
const norm = s => String(s || "").toLowerCase().replace(/\s+/g, "");
const num = v => { const n = typeof v === "number" ? v : parseFloat(String(v ?? "").replace(/[^0-9.]/g, "")); return isFinite(n) && n > 0 ? n : null; };
function wcode(c) {
  if (c == null) return "";
  if (c === 0) return "맑음"; if (c <= 2) return "구름 조금"; if (c === 3) return "흐림"; if (c <= 48) return "안개";
  if (c <= 57) return "이슬비"; if (c <= 67) return "비"; if (c <= 77) return "눈"; if (c <= 82) return "소나기"; if (c <= 86) return "눈 소나기";
  return "뇌우";
}
const pmGrade = (v, pm25) => v == null ? null : (pm25 ? (v <= 15 ? "좋음" : v <= 35 ? "보통" : v <= 75 ? "나쁨" : "매우 나쁨")
  : (v <= 30 ? "좋음" : v <= 80 ? "보통" : v <= 150 ? "나쁨" : "매우 나쁨"));

function matchSymbols(query) {
  const q = norm(query); if (!q) return [];
  const all = [...STOCKS.map(([sym, name, kind, ...al]) => [sym, name, al]), ...COINS.map(([sym, name, ...al]) => [sym, name, al])];
  return all.filter(([sym, name, al]) => [sym, name, ...al].some(k => { const n = norm(k); return n === q || (q.length >= 2 && (n.includes(q) || q.includes(n) && n.length >= 2)); }))
    .map(x => x[0]);
}

async function latestPer(env, table, key, keys, extra = "") {
  if (!keys.length) return [];
  const ph = keys.map(() => "?").join(",");
  return (await env.DB.prepare(`SELECT * FROM ${table} t WHERE ${key} IN (${ph}) ${extra} AND at = (SELECT MAX(at) FROM ${table} WHERE ${key} = t.${key})`).bind(...keys).all()).results;
}
async function ago(env, table, key, val, col, secs) {
  const r = await env.DB.prepare(`SELECT ${col} v, at FROM ${table} WHERE ${key} = ? AND at <= ? ORDER BY at DESC LIMIT 1`).bind(val, now() - secs).first();
  return r?.v ?? null;
}

const Q = {
  async fx(env, p) {
    const want = (p.get("cur") || "").toUpperCase().split(/[ ,]+/).filter(c => FX.includes(c));
    const keys = want.length ? want : FX;
    const rows = await latestPer(env, "fx", "cur", keys);
    for (const r of rows) {
      r.name = FX_NAME[r.cur];
      r.unit = ["JPY", "VND", "IDR"].includes(r.cur) ? 100 : 1;   // 엔·동·루피아는 100 단위
      r.krw_unit = r.krw * r.unit;
      const w = await ago(env, "fx", "cur", r.cur, "krw", 7 * D), m = await ago(env, "fx", "cur", r.cur, "krw", 30 * D);
      r.chg7d_pct = w ? (r.krw / w - 1) * 100 : null; r.chg30d_pct = m ? (r.krw / m - 1) * 100 : null;
    }
    return { rows, note: "1단위(엔·동·루피아는 100단위)당 원화. 은행 고시 매매기준율과 조금 다를 수 있음" };
  },
  async weather(env, p) {
    const c = (p.get("city") || "서울").replace(/(특별시|광역시|특별자치시|특별자치도|시|도)$/, "");
    const city = Object.keys(CITIES).find(n => norm(c).includes(norm(n)) || norm(n).includes(norm(c)));
    if (!city) return { rows: [], cities: Object.keys(CITIES), note: "모아 두는 도시가 아님 → weather 도구를 쓸 것" };
    const rows = await latestPer(env, "weather", "city", [city]);
    const air = await airFor(env, city).catch(() => null);
    for (const r of rows) {
      // 공식 측정소 값(에어코리아 시도 평균)이 있으면 그걸 쓴다
      if (air?.pm10 != null) { r.pm10 = air.pm10; r.pm25 = air.pm25; r.air_src = `${air.src} ${air.data_time}`; r.src = `${r.src}, 에어코리아`; }
      r.sky = wcode(r.code); r.pm10_grade = pmGrade(r.pm10); r.pm25_grade = pmGrade(r.pm25, true);
    }
    return { rows };
  },
  async quotes(env, p) {
    const query = p.get("query") || "", kind = p.get("kind") || "";
    let syms = matchSymbols(query);
    if (!syms.length && query) {
      const r = await resolveSymbol(env, query);
      if (r) {
        syms = [r.symbol];
        const have = await env.DB.prepare("SELECT MAX(at) m FROM quotes WHERE symbol = ?").bind(r.symbol).first();
        if (!have?.m || now() - have.m > 30 * 60) await insert(env, "INSERT INTO quotes VALUES (?,?,?,?,?,?,?,?,?)", quoteRows(await spark([r.symbol]), [[r.symbol, r.name, r.kind]], now()));
      }
    }
    if (!syms.length && !query) syms = kind === "coin" ? COINS.map(c => c[0]) : STOCKS.filter(s => s[2] === "index").map(s => s[0]);
    const rows = await latestPer(env, "quotes", "symbol", syms.slice(0, 12));
    for (const r of rows) {
      const hist = (await env.DB.prepare("SELECT price, at FROM quotes WHERE symbol = ? AND at >= ? ORDER BY at").bind(r.symbol, now() - 7 * D).all()).results;
      // 하루에 하나(그날 마지막 값)만
      const byDay = {}; for (const h of hist) byDay[new Date((h.at + 9 * H) * 1000).toISOString().slice(5, 10)] = h.price;
      r.week = byDay;
    }
    return { rows, known: rows.length ? undefined : [...STOCKS.map(s => s[1]), ...COINS.map(c => c[1])] };
  },
  async news(env, p) {
    const topic = p.get("topic") || "", query = norm(p.get("query") || ""), lim = Math.min(20, Number(p.get("limit") || 8));
    const tp = Object.keys(NEWS_TOPICS).find(k => topic.includes(k));
    let rows = (await env.DB.prepare(`SELECT topic, title, url, press, pub, src, at FROM news ${tp ? "WHERE topic = ?" : ""} ORDER BY pub DESC LIMIT 300`).bind(...(tp ? [tp] : [])).all()).results;
    if (query) rows = rows.filter(r => query.split(/[,|]/).some(w => norm(r.title).includes(w)));
    const seen = new Set(); rows = rows.filter(r => !seen.has(r.title) && seen.add(r.title));
    return { rows: rows.slice(0, lim), topics: Object.keys(NEWS_TOPICS) };
  },
  async prices(env, p) {
    const q = norm(p.get("query") || "");
    const items = PRICE_ITEMS.filter(i => !q || norm(i).includes(q) || q.includes(norm(i)));
    const rows = [];
    for (const item of items) {
      if (rows.length >= 6) break;
      const r = await env.DB.prepare("SELECT item, title, MIN(price) price, cur, seller, url, src, at FROM prices WHERE item = ? AND at = (SELECT MAX(at) FROM prices WHERE item = ?)").bind(item, item).first();
      if (!r?.price) continue;
      const lo = await env.DB.prepare("SELECT MIN(price) lo, MAX(price) hi FROM prices WHERE item = ? AND at >= ?").bind(item, now() - 90 * D).first();
      rows.push({ ...r, low90: lo?.lo, high90: lo?.hi });
    }
    return { rows, tracked: PRICE_ITEMS };
  },
  async flights(env, p) {
    const to = norm(p.get("to") || "");
    const rs = ROUTES.filter(([a, b, name]) => !to || norm(name).includes(to) || to.includes(norm(name)) || norm(b) === to);
    const rows = [];
    for (const [a, b, name] of rs) {
      const r = await env.DB.prepare("SELECT route, dep_date, MIN(price) price, cur, airline, stops, src, at FROM flights WHERE route = ? AND at = (SELECT MAX(at) FROM flights WHERE route = ?)").bind(`${a}-${b}`, `${a}-${b}`).first();
      if (r?.price) rows.push({ ...r, city: name });
    }
    return { rows, routes: ROUTES.map(r => r[2]) };
  },
  sports: qSports, holidays: qHolidays, flight: qFlight, travel: qTravel, airport: qAirport, forecast: qForecast, pharmacy: qPharmacy, er: qEr, festival: qFestival, drug: qDrug, rtms: qRtms, benefit: qBenefit, lh: qLh, bus: qBus, foreign_center: qForeignCenter, tour: qTour, airport_bus: qAirportBus, exchange: qExchange, train: qTrain, idol: qIdol,   // 비행기 위치는 OpenSky 가 Cloudflare 를 막아 앱(Planes.kt)에서 바로
};

// ───────── 편명 운항(AeroDataBox, 사용자 BASIC 구독 월 400유닛·조회당 2유닛) — 저장 없이 10분 캐시, 출처 표시 필수 ─────────
// 항공편 캐시: 출발·도착이 3시간 안이면 2분, 아니면 10분
function flightTtl(rows) {
  const t = now(), soon = (rows || []).some(r => [r.dep, r.arr].some(x => [x?.revised, x?.sched].some(v => {
    const s = v ? Date.parse(String(v).replace(" ", "T")) / 1000 : NaN; return isFinite(s) && Math.abs(s - t) < 3 * H; })));
  return soon ? 120 : 600;
}
const putFlight = (cache, ck, out) => cache.put(ck, new Response(JSON.stringify(out), { headers: { "cache-control": `public, max-age=${flightTtl(out.rows)}` } }));
async function qFlight(env, p) {
  if (!subs(env).has("aerodatabox")) return { rows: [], note: "운항 정보 구독 안 됨" };
  const num = String(p.get("number") || "").toUpperCase().replace(/\s/g, "");
  if (!/^[A-Z0-9]{2}\d{1,4}$/.test(num)) return { rows: [], note: "편명을 KE123 처럼 주세요" };
  const date = /^\d{4}-\d{2}-\d{2}$/.test(p.get("date") || "") ? p.get("date") : new Date((now() + 9 * H) * 1000).toISOString().slice(0, 10);
  const ck = new Request(`https://cache.kimchi-data/flight/${num}/${date}`), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return hit.json();
  // 오늘 인천공항 편이면 인천국제공항공사 자료(체크인 카운터·게이트·수하물)를 먼저 — 무료, AeroDataBox 한도를 아낀다
  if (env.DATA_GO_KR_KEY && date === new Date((now() + 9 * H) * 1000).toISOString().slice(0, 10)) {
    const icn = await icnFlight(env, num).catch(() => []);
    if (!icn.length) {   // 김포·김해·제주 등은 한국공항공사
      const kac = await kacFlight(env, num, date).catch(() => []);
      if (kac.length) { const out = { rows: kac, date }; await putFlight(cache, ck, out); return out; }
    }
    if (icn.length) {
      const hm = v => v && /^\d{4}$/.test(v) ? `${date} ${v.slice(0, 2)}:${v.slice(2)}+09:00` : null;
      const delay = (a, b) => a && b ? ((Number(b.slice(0, 2)) * 60 + Number(b.slice(2))) - (Number(a.slice(0, 2)) * 60 + Number(a.slice(2))) + 1440 + 720) % 1440 - 720 : null;
      const rows = icn.map(x => {
        const here = { iata: "ICN", name: `인천 ${x.terminal || ""}`.trim(), sched: hm(x.sched), revised: hm(x.est), terminal: x.terminal, delay_min: delay(x.sched, x.est),
          gate: x.way === "출발" ? x.gate : null, checkin: x.way === "출발" ? x.chkin : null, belt: x.way === "도착" ? x.belt : null };
        const there = { iata: x.code, name: x.city };
        return { number: x.flightId, status: x.remark || "예정", airline: x.airline, dep: x.way === "출발" ? here : there, arr: x.way === "출발" ? there : here,
          src: "인천국제공항공사", at: now() };
      });
      const out = { rows, date };
      await putFlight(cache, ck, out);
      return out;
    }
  }
  const last = await env.DB.prepare("SELECT rows FROM runs WHERE job = 'rapid:aerodatabox'").first();
  if (last && last.rows < 20) return { rows: [], note: "이번 달 운항 조회 한도를 거의 다 씀" };
  const r = await fetch(`https://aerodatabox.p.rapidapi.com/flights/number/${num}/${date}?withAircraftImage=false&withLocation=false`,
    { headers: { "x-rapidapi-key": env.RAPIDAPI_KEY, "x-rapidapi-host": "aerodatabox.p.rapidapi.com" }, signal: AbortSignal.timeout(20000) }).catch(() => null);
  if (!r) return { rows: [], note: "운항 정보 서버 응답 없음" };
  const units = r.headers.get("x-ratelimit-api-units-remaining");
  if (units != null) await env.DB.prepare("INSERT OR REPLACE INTO runs VALUES ('rapid:aerodatabox', ?, ?, ?, NULL)").bind(now(), r.ok ? 1 : 0, Number(units)).run();
  const list = r.status === 200 ? await r.json() : [];
  const side = x => x && ({ iata: x.airport?.iata, name: x.airport?.shortName || x.airport?.name, sched: x.scheduledTime?.local, revised: x.revisedTime?.local,
    actual: x.runwayTime?.local, terminal: x.terminal, gate: x.gate, checkin: x.checkInDesk, belt: x.baggageBelt,
    delay_min: x.revisedTime?.utc && x.scheduledTime?.utc ? Math.round((Date.parse(x.revisedTime.utc.replace(" ", "T")) - Date.parse(x.scheduledTime.utc.replace(" ", "T"))) / 60000) : null });
  const out = { rows: (Array.isArray(list) ? list : []).slice(0, 3).map(f => ({ number: f.number, status: f.status, airline: f.airline?.name, aircraft: f.aircraft?.model,
    dep: side(f.departure), arr: side(f.arrival), src: "AeroDataBox", at: now() })), date };
  if (!out.rows.length) out.note = "그날 그 편명이 없음(날짜 확인)";
  await putFlight(cache, ck, out);
  return out;
}

// ───────── 영화 중계 ─────────
const MOVIE = {
  "/movie/sa/search": { host: "streaming-availability.p.rapidapi.com", floor: 50, ttl: D,
    path: p => `/shows/search/title?country=kr&title=${encodeURIComponent(p.get("title") || "")}&series_granularity=show&output_language=en` + (p.get("show_type") ? `&show_type=${encodeURIComponent(p.get("show_type"))}` : ""),
    key: p => "t=" + (p.get("title") || "").toLowerCase().trim() + "&s=" + (p.get("show_type") || ""), need: "title" },
  "/movie/sa/new": { host: "streaming-availability.p.rapidapi.com", floor: 50, ttl: 6 * H,
    path: p => `/changes?country=kr&change_type=new&item_type=${p.get("item_type") === "season" ? "season" : "show"}&catalogs=${encodeURIComponent(p.get("catalog") || "netflix")}&order_direction=desc&output_language=en` + (p.get("show_type") ? `&show_type=${encodeURIComponent(p.get("show_type"))}` : ""),
    key: p => "c=" + (p.get("catalog") || "netflix") + "&s=" + (p.get("show_type") || "") + "&i=" + (p.get("item_type") === "season" ? "season" : "show") },
  "/movie/netflix/title": { host: "netflix54.p.rapidapi.com", floor: 10, ttl: 30 * D,
    path: p => `/title/details/?ids=${encodeURIComponent(p.get("id") || "")}&lang=en`, key: p => "id=" + (p.get("id") || ""), need: "id" },
  // 추천용: 장르·서비스·평점 65 이상, 평점순
  "/movie/sa/filters": { host: "streaming-availability.p.rapidapi.com", floor: 50, ttl: D,
    path: p => { const ob = ["popularity_1week", "popularity_1month", "rating"].includes(p.get("order_by")) ? p.get("order_by") : "rating";
      return `/shows/search/filters?country=kr&series_granularity=show&output_language=en&order_by=${ob}&order_direction=desc` + (ob === "rating" ? "&rating_min=65" : "") +
      ["genres", "show_type", "catalogs", "keyword"].filter(k => p.get(k)).map(k => `&${k}=${encodeURIComponent(p.get(k))}`).join(""); },
    key: p => ["genres", "show_type", "catalogs", "keyword", "order_by"].map(k => k + "=" + (p.get(k) || "").toLowerCase()).join("&") },
  // 한국영상자료원 KMDb(공공누리, 출처 표시). 키(KMDB_KEY) 없으면 503
  "/movie/kmdb": { direct: true, secret: "KMDB_KEY", ttl: 7 * D, need: "title",
    url: (p, env) => `http://api.koreafilm.or.kr/openapi-data2/wisenut/search_api/search_json2.jsp?collection=kmdb_new2&detail=Y&listCount=10&title=${encodeURIComponent(p.get("title"))}` +
      (/^\d{4}$/.test(p.get("year") || "") ? `&createDts=${p.get("year")}&createDte=${p.get("year")}` : "") + `&ServiceKey=${encodeURIComponent(env.KMDB_KEY)}`,
    key: p => "t=" + (p.get("title") || "").toLowerCase().trim() + "&y=" + (p.get("year") || "") },
};
// OMDb(CC BY-NC, 비상업): 저장 없이 캐시만. 성공 7일·없음 1일, 하루 900회 넘으면 429(runs 'omdb:<날짜>')
async function omdbRelay(env, url) {
  const i = url.searchParams.get("i") || "";
  if (!/^tt\d{7,9}$/.test(i)) return json({ error: "need i=tt…" }, 400);
  if (!env.OMDB_KEY) return json({ error: "unavailable" }, 503);
  const ck = new Request("https://cache.kimchi-data/movie/omdb?i=" + i), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return new Response(hit.body, { headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" } });
  const day = new Date((now() + 9 * H) * 1000).toISOString().slice(0, 10), job = "omdb:" + day;
  const cnt = (await env.DB.prepare("SELECT rows FROM runs WHERE job = ?").bind(job).first())?.rows || 0;
  if (cnt >= 900) return json({ error: "quota", used: cnt }, 429);
  await env.DB.prepare("INSERT INTO runs VALUES (?, ?, 1, 1, NULL) ON CONFLICT(job) DO UPDATE SET rows = rows + 1, at = excluded.at").bind(job, now()).run();
  const r = await fetch(`https://www.omdbapi.com/?apikey=${encodeURIComponent(env.OMDB_KEY)}&i=${i}`, { signal: AbortSignal.timeout(15000) }).catch(() => null);
  if (!r?.ok) return json({ error: "upstream" }, 502);
  const body = await r.text();
  if (!body.trim().startsWith("{")) return json({ error: "upstream" }, 502);
  const miss = /"Response"\s*:\s*"False"/.test(body);
  if (miss && /api key|limit/i.test(body)) return json({ error: "upstream" }, 502);   // 키·한도 오류 문구는 넘기지 않고 캐시도 안 함
  await cache.put(ck, new Response(body, { headers: { "content-type": "application/json; charset=utf-8", "cache-control": `public, max-age=${miss ? D : 7 * D}` } }));
  return new Response(body, { headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" } });
}

async function movieRelay(env, url) {
  if (url.pathname === "/movie/omdb") return omdbRelay(env, url);
  const m = MOVIE[url.pathname]; if (!m) return json({ error: "not found" }, 404);
  const p = url.searchParams; if (m.need && !p.get(m.need)) return json({ error: "need " + m.need }, 400);
  const ck = new Request("https://cache.kimchi-data" + url.pathname + "?" + m.key(p)), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return hit;
  if (m.direct) {
    if (!env[m.secret]) return json({ error: "unavailable" }, 503);
    const r = await fetch(m.url(p, env), { signal: AbortSignal.timeout(20000) }).catch(() => null);
    if (!r?.ok) return json({ error: "upstream" }, 502);
    const body = await r.text();
    if (!body.trim().startsWith("{")) return json({ error: "upstream" }, 502);
    await cache.put(ck, new Response(body, { headers: { "content-type": "application/json; charset=utf-8", "cache-control": `public, max-age=${m.ttl}` } }));
    return new Response(body, { headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" } });
  }
  const job = "rapid:" + m.host.split(".")[0], last = await env.DB.prepare("SELECT rows FROM runs WHERE job = ?").bind(job).first();
  if (last && last.rows < m.floor) return json({ error: "quota", remaining: last.rows }, 429);
  const r = await fetch("https://" + m.host + m.path(p), { headers: { "x-rapidapi-key": env.RAPIDAPI_KEY, "x-rapidapi-host": m.host }, signal: AbortSignal.timeout(20000) }).catch(() => null);
  if (!r) return json({ error: "upstream" }, 502);
  const rem = [...r.headers].find(([k]) => /x-ratelimit-(.*requests?|api-request)-remaining/i.test(k) && !/hard-limit/i.test(k))?.[1];
  if (rem != null) await env.DB.prepare("INSERT OR REPLACE INTO runs VALUES (?,?,?,?,NULL)").bind(job, now(), r.ok ? 1 : 0, Number(rem)).run();
  if (!r.ok) return json({ error: r.status === 429 ? "quota" : "upstream" }, r.status === 429 ? 429 : 502);   // 업스트림 오류 내용은 넘기지 않는다
  const body = await r.text();
  const res = new Response(body, { status: r.status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": `public, max-age=${m.ttl}` } });
  await cache.put(ck, res.clone());
  return new Response(body, { status: r.status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" } });
}

// ───────── 인증: X-Kimchi-Ts(유닉스 초) + X-Kimchi-Sig = hex(HMAC-SHA256(APP_KEY, ts + "\n" + 경로?쿼리)) ─────────
async function hmac(key, msg) {
  const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(key), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return [...new Uint8Array(await crypto.subtle.sign("HMAC", k, new TextEncoder().encode(msg)))].map(b => b.toString(16).padStart(2, "0")).join("");
}
function same(a, b) { if (a.length !== b.length) return false; let x = 0; for (let i = 0; i < a.length; i++) x |= a.charCodeAt(i) ^ b.charCodeAt(i); return x === 0; }
// v2: X-Kimchi-Ts(±120초) · X-Kimchi-Nonce(16~64 hex, 한 번만) · X-Kimchi-Dev(설치마다 무작위 id) · X-Kimchi-Sig
//     = hex(HMAC-SHA256(APP_KEY, "v2\n" + ts + "\n" + nonce + "\n" + dev + "\n" + 경로?쿼리))
async function authed(req, env, url) {
  const ts = req.headers.get("x-kimchi-ts") || "", sig = (req.headers.get("x-kimchi-sig") || "").toLowerCase();
  const nonce = req.headers.get("x-kimchi-nonce") || "", dev = req.headers.get("x-kimchi-dev") || "";
  if (!env.APP_KEY || !/^\d{10}$/.test(ts) || Math.abs(now() - Number(ts)) > 120) return null;
  if (!/^[0-9a-f]{16,64}$/.test(nonce) || !/^[A-Za-z0-9_-]{8,64}$/.test(dev) || !/^[0-9a-f]{64}$/.test(sig)) return null;
  if (!same(sig, await hmac(env.APP_KEY, `v2\n${ts}\n${nonce}\n${dev}\n${url.pathname}${url.search}`))) return null;
  // 같은 논스를 두 번 쓰면 거절(리플레이)
  try { await env.DB.prepare("INSERT INTO nonces VALUES (?, ?)").bind(nonce, now()).run(); } catch { return null; }
  return dev;
}

const json = (o, s = 200) => new Response(JSON.stringify(o), { status: s, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", "x-content-type-options": "nosniff" } });

const deny = (o, st) => json(o, st);
const ADMIN = (req, env) => !!env.ADMIN_TOKEN && same(req.headers.get("authorization") || "", "Bearer " + env.ADMIN_TOKEN);

export default {
  async fetch(req, env, ctx) {
    let res; metric("cf:req");   // Cloudflare 무료 한도 대비(요청 수)
    try { res = await handle(req, env); return res; }
    catch (e) { metric("err:worker"); return new Response(JSON.stringify({ error: "server" }), { status: 500, headers: { "content-type": "application/json" } }); }
    finally { if (res && res.status >= 500) metric("err:5xx"); ctx.waitUntil(flushCalls(env).then(() => flushMetrics(env))); }
  },
  async scheduled(ev, env, ctx) { metric("cf:cron"); ctx.waitUntil(run(env).then(out => { for (const [k, v] of Object.entries(out)) if (String(v).startsWith("실패")) metric("err:job:" + k); })
    .finally(() => flushCalls(env).then(() => flushMetrics(env)))); },
};

async function handle(req, env) {
  {
    const url = new URL(req.url);
    // 웹페이지에서는 못 부르게: Origin 이 붙은 요청(브라우저 CORS)·OPTIONS 는 거절, CORS 헤더는 주지 않는다
    const origin = req.headers.get("origin");
    if (origin && !(origin === "https://data.gimchi.app" && url.pathname.startsWith("/admin"))) return deny({ error: "forbidden" }, 403);
    if (req.method === "OPTIONS") return deny({ error: "method" }, 405);
    // 서명 없는 공개 경로는 상태 확인 하나
    if (url.pathname === "/") return req.method === "GET" ? json({ ok: true }) : deny({ error: "method" }, 405);
    // 관리(ADMIN_TOKEN): 정해진 수집 작업을 지금 돌리기(밖의 데이터를 받지 않음)·상태 보기(읽기)
    if (url.pathname === "/admin/collect") {
      if (req.method !== "POST") return deny({ error: "method" }, 405);
      if (!ADMIN(req, env)) return deny({ error: "auth" }, 401);
      const job = url.searchParams.get("job") || "";
      if (job && !JOBS[job]) return deny({ error: "job" }, 400);
      return json(await run(env, job, true));
    }
    // 관리 화면: 페이지는 누구나 받지만 데이터(/admin/usage)는 ADMIN_TOKEN 이 있어야 한다
    if (url.pathname === "/admin" || url.pathname === "/admin/") {
      if (req.method !== "GET") return deny({ error: "method" }, 405);
      return new Response(PAGE, { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store", "x-robots-tag": "noindex",
        "content-security-policy": "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; img-src 'self' data:; frame-ancestors 'none'",
        "x-frame-options": "DENY" } });
    }
    // 마지막 e2e 요약 올리기(관리자): e2e.jsonl 원문(최대 300KB) 또는 {date, pass, fail}
    if (url.pathname === "/admin/e2e") {
      if (req.method !== "POST") return deny({ error: "method" }, 405);
      if (!ADMIN(req, env)) return deny({ error: "auth" }, 401);
      const text = (await req.text()).slice(0, 300000);
      let rows = []; try { const j = JSON.parse(text); rows = Array.isArray(j) ? j : j.cases || []; if (!rows.length && j.pass != null) rows = null; } catch { rows = text.split("\n").filter(Boolean).map(l => { try { return JSON.parse(l); } catch { return null; } }).filter(Boolean); }
      const date = url.searchParams.get("date") || new Date(Date.now() + 9 * 3600e3).toISOString().slice(0, 10);
      let pass, fail, other, detail;
      if (rows) { const last = {}; for (const c of rows) if (c.name) last[c.name] = c.grade;   // 같은 사례는 마지막 결과
        const g = Object.values(last); pass = g.filter(x => x === "PASS").length; fail = g.filter(x => x === "FAIL").length; other = g.length - pass - fail;
        detail = JSON.stringify(Object.entries(last).filter(([, v]) => v !== "PASS").map(([k, v]) => k + ":" + v).slice(0, 200)); }
      else { const j = JSON.parse(text); pass = j.pass; fail = j.fail; other = j.other || 0; detail = JSON.stringify(j.failed || []); }
      await env.DB.prepare("INSERT INTO e2e_runs VALUES (?,?,?,?,?,?)").bind(date, Math.floor(Date.now() / 1000), pass, fail, other, detail).run();
      return json({ ok: true, date, pass, fail, other });
    }
    if (url.pathname === "/admin/usage") {
      if (req.method !== "GET") return deny({ error: "method" }, 405);
      if (!ADMIN(req, env)) return deny({ error: "auth" }, 401);
      return json(await usage(env, JOBS));
    }
    if (url.pathname === "/admin/status") {
      if (req.method !== "GET") return deny({ error: "method" }, 405);
      if (!ADMIN(req, env)) return deny({ error: "auth" }, 401);
      return json({ rows: (await env.DB.prepare("SELECT * FROM runs ORDER BY job").all()).results, subs: [...subs(env)] });
    }
    const isQ = /^\/q\/[a-z_]+$/.test(url.pathname), isMovie = url.pathname.startsWith("/movie/");
    if (!isQ && !isMovie) return deny({ error: "not found" }, 404);
    if (req.method !== "GET") return deny({ error: "method" }, 405);   // 읽기 전용: 쓰기 방법 없음
    const ip = req.headers.get("cf-connecting-ip") || "local";
    if (env.LIMIT && !(await env.LIMIT.limit({ key: "ip:" + ip })).success) return deny({ error: "too many" }, 429);
    const dev = await authed(req, env, url);
    if (!dev) return deny({ error: "auth" }, 401);
    if (env.LIMIT_DEV && !(await env.LIMIT_DEV.limit({ key: "dev:" + dev })).success) return deny({ error: "too many" }, 429);
    // 개수만: 활성 기기(해시)·앱 버전·기능별 호출
    await seeDevice(env, dev, req.headers.get("x-kimchi-ver")).catch(() => {});
    metric(isMovie ? "f:movie" + url.pathname.slice(6).replace(/\//g, ".") : "f:" + url.pathname.slice(3));
    if (isMovie) return movieRelay(env, url);
    const kind = url.pathname.slice(3);
    // Q 에 직접 적어 둔 이름만 받는다. 안 그러면 /q/constructor 가 Object 를 불러 env(비밀값 전체)를 그대로 응답에 실어 보낸다(2026-11-27 보안 점검)
    if (!Object.hasOwn(Q, kind) || typeof Q[kind] !== "function") return deny({ error: "not found" }, 404);
    try { return json({ kind, ...(await Q[kind](env, url.searchParams)) }); }
    catch (e) { return deny({ error: "server" }, 500); }   // 질문 내용·내부 정보는 응답·기록에 남기지 않는다
  }
}
