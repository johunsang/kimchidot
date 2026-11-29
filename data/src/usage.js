// 바깥 API 호출 수 세기(관리 화면용). 원문·질문·사용자 정보는 남기지 않고 'API 이름·날짜·시각별 횟수'만.
// Worker 의 fetch 를 감싸 호출마다 메모리에 세고, 요청·cron 이 끝날 때 D1 api_calls 에 더한다.

const _fetch = globalThis.fetch.bind(globalThis);
const CALLS = new Map();   // "day|hour|api" → n

// 주소 → API 이름(관리 화면에 보일 이름)
const GO = {
  B552584: { ArpltnInforInqireSvc: "에어코리아 대기오염", ErmctInsttInfoInqireService: "중앙의료원 약국", ErmctInfoInqireService: "중앙의료원 응급실", EvCharger: "환경부 전기차 충전소" },
  B090041: "천문연 특일", "1262000": "외교부 여행경보", B551177: { BusInformation: "인천공항 버스정보", StatusOfFacility: "인천공항 상업시설", AirportRailroadOperationInfo: "인천공항 공항철도", statusOfDepartureCongestion: "인천공항 출국장 혼잡", StatusOfParking: "인천공항 주차", StatusOfPassengerFlightsOdp: "인천공항 여객편 운항" },
  B551178: "한국공항공사 운항", "1360000": { VilageFcstInfoService_2: "기상청 단기예보", MidFcstInfoService: "기상청 중기예보", LivingWthrIdxServiceV5: "기상청 생활기상지수" },
  B551011: { KorService2: "관광공사 국문관광", EngService2: "관광공사 영문관광", ChsService2: "관광공사 중문(간체)관광", ChtService2: "관광공사 중문(번체)관광", JpnService2: "관광공사 일문관광" }, "1471000": "식약처 e약은요", "1613000": { RTMSDataSvcAptTrade: "국토부 매매 실거래", RTMSDataSvcAptRent: "국토부 전월세 실거래", BusSttnInfoInqireService: "TAGO 버스정류소", ArvlInfoInqireService: "TAGO 버스도착" },
  "6410000": { busstationservice: "경기 버스정류소", busarrivalservice: "경기 버스도착" }, B552555: "LH 분양임대공고", "1383000": "다문화가족지원센터",
};
export function apiName(u) {
  const h = u.hostname, seg = u.pathname.split("/").filter(Boolean);
  if (h === "apis.data.go.kr") {
    const g = GO[seg[0]]; if (!g) return "data.go.kr " + seg[0];
    if (typeof g === "string") return g;
    const k = Object.keys(g).find(k => (seg[1] || "").startsWith(k)); return k ? g[k] : "data.go.kr " + seg[0] + "/" + seg[1];
  }
  if (h === "ws.bus.go.kr") return seg.includes("stationinfo") && /getStationByPos/.test(u.pathname) ? "서울 버스정류소" : "서울 버스도착";
  if (h === "api.odcloud.kr") return u.pathname.includes("15040715") ? "법무부 출입국관서" : "정부24 공공서비스";
  if (h.endsWith(".p.rapidapi.com")) return "RapidAPI " + h.split(".")[0];
  const M = { "api.open-meteo.com": "Open-Meteo 예보", "air-quality-api.open-meteo.com": "Open-Meteo 대기질", "query1.finance.yahoo.com": "Yahoo Finance",
    "ac.stock.naver.com": "네이버 증권 자동완성", "api.upbit.com": "업비트", "www.yna.co.kr": "연합뉴스 RSS", "news.google.com": "Google 뉴스 RSS",
    "site.api.espn.com": "ESPN", "www.thesportsdb.com": "TheSportsDB", "date.nager.at": "Nager.Date", "openapi.naver.com": "네이버 검색 API",
    "api.koreafilm.or.kr": "KMDb", "www.omdbapi.com": "OMDb", "accounts.spotify.com": "Spotify", "api.spotify.com": "Spotify", "itunes.apple.com": "iTunes", "www.kopis.or.kr": "KOPIS" };
  return M[h] || null;   // 캐시 주소(cache.kimchi-data) 등은 세지 않는다
}

globalThis.fetch = (input, init) => {
  try {
    const u = new URL(typeof input === "string" ? input : input.url);
    const name = apiName(u);
    if (name) {
      const d = new Date(Date.now() + 9 * 3600 * 1000), key = `${d.toISOString().slice(0, 10)}|${d.getUTCHours()}|${name}`;
      CALLS.set(key, (CALLS.get(key) || 0) + 1);
    }
  } catch { }
  return _fetch(input, init);
};

export async function flushCalls(env) {
  if (!CALLS.size) return;
  const rows = [...CALLS.entries()]; CALLS.clear();
  const st = env.DB.prepare("INSERT INTO api_calls VALUES (?,?,?,?) ON CONFLICT(day, hour, api) DO UPDATE SET n = n + excluded.n");
  await env.DB.batch(rows.map(([k, n]) => { const [day, hour, api] = k.split("|"); return st.bind(day, Number(hour), api, n); })).catch(() => {
    for (const [k, n] of rows) CALLS.set(k, (CALLS.get(k) || 0) + n);   // 실패하면 다음에 다시
  });
}

// ───────── 한도 표(일·월). 공공데이터포털 개발계정 한도(오퍼레이션마다, 2026-11-13 키 신청 세션 표 = DATA-SOURCES.md '하루 호출 한도') ─────────
// kind: realtime(사용자 조회마다 늘어남·운영계정 판단 대상) / collect(정해진 수집)
export const LIMITS = {
  "서울 버스정류소": { day: 1000, kind: "realtime", id: "15000303" }, "서울 버스도착": { day: 1000, kind: "realtime", id: "15000314" },
  "경기 버스정류소": { day: 1000, kind: "realtime", id: "15080666" }, "경기 버스도착": { day: 1000, kind: "realtime", id: "15080346" },
  "TAGO 버스정류소": { day: 10000, kind: "realtime", id: "15098534" }, "TAGO 버스도착": { day: 10000, kind: "realtime", id: "15098530" },
  "인천공항 여객편 운항": { day: 1000, kind: "realtime", id: "15095093" }, "인천공항 출국장 혼잡": { day: 1000, kind: "realtime", id: "15148225" },
  "인천공항 주차": { day: 1000, kind: "realtime", id: "15095047" }, "한국공항공사 운항": { day: 5000, kind: "realtime", id: "15158625" },
  "기상청 단기예보": { day: 10000, kind: "realtime", id: "15084084" }, "기상청 중기예보": { day: 10000, kind: "realtime", id: "15059468" },
  "기상청 생활기상지수": { day: 10000, kind: "realtime", id: "15085288" }, "에어코리아 대기오염": { day: 500, kind: "collect", id: "15073861" },
  "천문연 특일": { day: 10000, kind: "collect", id: "15012690" }, "외교부 여행경보": { day: 10000, kind: "collect", id: "15076237" },
  "중앙의료원 약국": { day: 1000, kind: "realtime", id: "15000576" }, "중앙의료원 응급실": { kind: "realtime", id: "15000563", note: "한도 표시 없음" },
  "관광공사 국문관광": { day: 1000, kind: "collect", id: "15101578" }, "식약처 e약은요": { day: 10000, kind: "realtime", id: "15075057" },
  "국토부 매매 실거래": { day: 10000, kind: "realtime", id: "15126469" }, "국토부 전월세 실거래": { day: 10000, kind: "realtime", id: "15126474" },
  "정부24 공공서비스": { day: 10000, kind: "realtime", id: "15113968" }, "LH 분양임대공고": { day: 10000, kind: "realtime", id: "15058530" },
  // RapidAPI(월 한도, 남은 양은 응답 헤더 → runs 'rapid:*')
  "RapidAPI exchangerate-api": { month: 500000, kind: "collect", rapid: "exchangerate-api" },
  "RapidAPI odds": { month: 20000, kind: "realtime", rapid: "odds", note: "sport-agent 와 공용, 김치 몫 하루 150" },
  "RapidAPI cryptocurrency-news2": { month: 100, kind: "collect", rapid: "cryptocurrency-news2" }, "RapidAPI aerodatabox": { month: 400, kind: "realtime", unit: "유닛(조회당 2)", rapid: "aerodatabox" },
  "RapidAPI booking-com15": { month: 20, kind: "collect", rapid: "booking-com15" }, "RapidAPI real-time-product-search": { month: 100, kind: "collect", rapid: "real-time-product-search" },
  "RapidAPI streaming-availability": { month: 1000, kind: "realtime", rapid: "streaming-availability" }, "RapidAPI netflix54": { month: 100, kind: "realtime", rapid: "netflix54" },
  "네이버 검색 API": { day: 25000, kind: "realtime" },
  "관광공사 영문관광": { day: 1000, kind: "realtime", id: "15101753" }, "관광공사 중문(간체)관광": { day: 1000, kind: "realtime", id: "15101764" },
  "관광공사 중문(번체)관광": { day: 1000, kind: "realtime", id: "15101769" }, "관광공사 일문관광": { day: 1000, kind: "realtime", id: "15101760" },
  "인천공항 버스정보": { day: 1000, kind: "realtime", id: "15095045" }, "인천공항 상업시설": { day: 1000, kind: "realtime", id: "15095043" },
  "TAGO 열차정보": { day: 10000, kind: "realtime", id: "15098552" },
  "OMDb": { day: 1000, kind: "realtime", note: "비상업(CC BY-NC) · 캐시만 · 900에서 멈춤" },
};

// ───────── 서비스 현황 집계(개수만) ─────────
const METRICS = new Map();   // "day|k" → n
const kday = () => new Date(Date.now() + 9 * 3600 * 1000).toISOString().slice(0, 10);
export function metric(k, n = 1) { const key = kday() + "|" + k; METRICS.set(key, (METRICS.get(key) || 0) + n); }

// 활성 기기: dev id 를 기간별 소금(APP_KEY 로 만든 HMAC)으로 해시해 앞 16자만. 같은 isolate 에서 한 번만 쓴다
const SEEN = new Set();
async function hmacHex(key, msg) {
  const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(key), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return [...new Uint8Array(await crypto.subtle.sign("HMAC", k, new TextEncoder().encode(msg)))].map(b => b.toString(16).padStart(2, "0")).join("");
}
function isoWeek(d) { const t = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate())); const day = t.getUTCDay() || 7; t.setUTCDate(t.getUTCDate() + 4 - day);
  const y = t.getUTCFullYear(); return y + "-W" + String(Math.ceil(((t - Date.UTC(y, 0, 1)) / 86400000 + 1) / 7)).padStart(2, "0"); }
const PENDING_DEV = [];
export async function seeDevice(env, dev, ver) {
  const d = new Date(Date.now() + 9 * 3600 * 1000), periods = ["d:" + d.toISOString().slice(0, 10), "w:" + isoWeek(d)];
  const v = /^[0-9A-Za-z._-]{1,20}$/.test(ver || "") ? ver : "?";
  for (const p of periods) {
    if (SEEN.has(p + dev)) continue; SEEN.add(p + dev); if (SEEN.size > 5000) SEEN.clear();
    PENDING_DEV.push([p, (await hmacHex(env.APP_KEY + "|seen|" + p, dev)).slice(0, 16), v]);
  }
}

export async function flushMetrics(env) {
  const m = [...METRICS.entries()]; METRICS.clear();
  const dv = PENDING_DEV.splice(0);
  const stmts = [];
  if (m.length) { const st = env.DB.prepare("INSERT INTO metrics VALUES (?,?,?) ON CONFLICT(day, k) DO UPDATE SET n = n + excluded.n"); for (const [key, n] of m) { const [day, k] = key.split("|"); stmts.push(st.bind(day, k, n)); } }
  if (dv.length) { const st = env.DB.prepare("INSERT INTO dev_seen VALUES (?,?,?) ON CONFLICT(period, h) DO UPDATE SET ver = excluded.ver"); for (const r of dv) stmts.push(st.bind(...r)); }
  if (stmts.length) await env.DB.batch(stmts).catch(() => {});
}
