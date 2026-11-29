// 공공데이터포털(data.go.kr) 출처: 에어코리아 대기오염(측정소)·한국천문연구원 특일(공휴일)·외교부 여행경보·인천국제공항공사 출국장 혼잡도·주차.
// 키는 Worker 비밀값 DATA_GO_KR_KEY(디코딩 키 → 쿼리에 넣을 때 encodeURIComponent). 공공누리 출처 표시: 기관 이름을 src 로.

const H = 3600, D = 86400;
const now = () => Math.floor(Date.now() / 1000);
const GO = "https://apis.data.go.kr";
const key = env => encodeURIComponent(env.DATA_GO_KR_KEY || "");
async function go(env, path, ms = 20000) {
  if (!env.DATA_GO_KR_KEY) throw new Error("no key");
  const r = await fetch(`${GO}${path}${path.includes("?") ? "&" : "?"}serviceKey=${key(env)}`, { signal: AbortSignal.timeout(ms) });
  const t = await r.text();
  if (!r.ok || !t.trim().startsWith("{")) throw new Error(`data.go.kr ${r.status}`);
  return JSON.parse(t);
}
const items = d => { const x = d?.response?.body?.items; const v = Array.isArray(x) ? x : x?.item; return Array.isArray(v) ? v : v ? [v] : []; };

// 도시 → 에어코리아 시도 이름
export const SIDO = { 서울: "서울", 부산: "부산", 인천: "인천", 대구: "대구", 대전: "대전", 광주: "광주", 울산: "울산", 수원: "경기", 세종: "세종",
  제주: "제주", 강릉: "강원", 전주: "전북", 청주: "충북", 춘천: "강원", 창원: "경남", 포항: "경북" };

// 에어코리아 시도별 실시간(측정소 전부, 1번 호출) → 시도 평균만 저장
export async function airJob(env) {
  const list = items(await go(env, "/B552584/ArpltnInforInqireSvc/getCtprvnRltmMesureDnsty?returnType=json&numOfRows=1000&pageNo=1&sidoName=%EC%A0%84%EA%B5%AD&ver=1.0"));
  const by = {};
  for (const x of list) {
    const p10 = Number(x.pm10Value), p25 = Number(x.pm25Value);
    const b = by[x.sidoName] ||= { p10: [], p25: [], t: x.dataTime };
    if (p10 > 0) b.p10.push(p10); if (p25 > 0) b.p25.push(p25);
  }
  const avg = a => a.length ? Math.round(a.reduce((s, v) => s + v, 0) / a.length) : null, t = now();
  const rows = Object.entries(by).map(([sido, b]) => [sido, avg(b.p10), avg(b.p25), b.p10.length, b.t, "에어코리아(한국환경공단)", t]);
  if (!rows.length) throw new Error("no air");
  const st = env.DB.prepare("INSERT INTO air VALUES (?,?,?,?,?,?,?)");
  await env.DB.batch(rows.map(r => st.bind(...r)));
  return rows.length;
}
export async function airFor(env, city) {
  const sido = SIDO[city]; if (!sido) return null;
  return env.DB.prepare("SELECT * FROM air WHERE sido = ? ORDER BY at DESC LIMIT 1").bind(sido).first();
}

// 한국천문연구원 특일: 이번 달부터 12달(월마다 1번 호출) → holidays 표(대체공휴일 포함, 공식)
export async function holidaysKrJob(env) {
  const t = now(), rows = [];
  const d0 = new Date((t + 9 * H) * 1000);
  for (let k = 0; k < 12; k++) {
    const d = new Date(Date.UTC(d0.getUTCFullYear(), d0.getUTCMonth() + k, 1));
    const y = d.getUTCFullYear(), m = String(d.getUTCMonth() + 1).padStart(2, "0");
    for (const x of items(await go(env, `/B090041/openapi/service/SpcdeInfoService/getRestDeInfo?solYear=${y}&solMonth=${m}&_type=json&numOfRows=30`)))
      if (x.isHoliday === "Y") { const s = String(x.locdate); rows.push([`${s.slice(0, 4)}-${s.slice(4, 6)}-${s.slice(6)}`, x.dateName, "한국천문연구원", t]); }
  }
  if (!rows.length) throw new Error("no holidays");
  const st = env.DB.prepare("INSERT OR REPLACE INTO holidays VALUES (?,?,?,?)");
  await env.DB.batch(rows.map(r => st.bind(...r)));
  return rows.length;
}

// 외교부 여행경보(나라·지역별 단계 1~4), 하루 1번
export async function travelJob(env) {
  const list = items(await go(env, "/1262000/TravelAlarmService2/getTravelAlarmList2?returnType=JSON&numOfRows=500&pageNo=1"));
  if (!list.length) throw new Error("no travel");
  const t = now();
  await env.DB.prepare("DELETE FROM travel_alarm").run();
  const st = env.DB.prepare("INSERT INTO travel_alarm VALUES (?,?,?,?,?,?,?,?)");
  await env.DB.batch(list.map(x => st.bind(x.country_nm, x.country_eng_nm, x.country_iso_alp2, Number(x.alarm_lvl) || null, x.region_ty, x.remark, "외교부", t)));
  return list.length;
}
const LVL = { 1: "여행 유의", 2: "여행 자제", 3: "출국 권고", 4: "여행 금지" };
export async function qTravel(env, p) {
  const q = String(p.get("country") || p.get("query") || "").replace(/\s/g, "").toLowerCase();
  if (!q) return { rows: [], note: "나라 이름을 주세요" };
  const rows = (await env.DB.prepare("SELECT * FROM travel_alarm WHERE replace(country,' ','') LIKE ? OR lower(country_en) LIKE ? OR lower(iso) = ? ORDER BY level DESC LIMIT 12")
    .bind(`%${q}%`, `%${q}%`, q).all()).results.map(r => ({ ...r, level_name: LVL[r.level] || "" }));
  return { rows, note: rows.length ? "단계별 지역은 외교부 해외안전여행(0404.go.kr) 확인" : "여행경보가 없는 나라(또는 이름 확인)" };
}

// 인천공항 지금: 출국장 혼잡도 + 주차(저장 없이 5분 캐시)
const GATE = { DG1: "출국장 1", DG2: "출국장 2", DG3: "출국장 3", DG4: "출국장 4", DG5: "출국장 5", DG6: "출국장 6" };
export async function qAirport(env) {
  const ck = new Request("https://cache.kimchi-data/airport/icn"), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return hit.json();
  const [c, pk] = await Promise.all([
    go(env, "/B551177/statusOfDepartureCongestion/getDepartureCongestion?type=json&numOfRows=50&pageNo=1").catch(() => null),
    go(env, "/B551177/StatusOfParking/getTrackingParking?type=json&numOfRows=50&pageNo=1").catch(() => null)]);
  const gates = items(c).map(x => ({ terminal: x.terminalId === "P01" ? "T1" : x.terminalId === "P03" ? "T2" : x.terminalId,
    gate: (GATE[String(x.gateId).split("_")[0]] || x.gateId) + (String(x.gateId).endsWith("_E") ? " 동" : String(x.gateId).endsWith("_W") ? " 서" : ""),
    wait_min: Number(x.waitTime), people: Number(x.waitLength), hours: x.operatingTime || null, time: x.occurtime, src: "인천국제공항공사", at: now() }));
  const parking = items(pk).map(x => ({ lot: x.floor, used: Number(x.parking), total: Number(x.parkingarea), free: Math.max(0, Number(x.parkingarea) - Number(x.parking)) }));
  const out = { rows: gates, parking, src: "인천국제공항공사", at: now(), note: "출국장 대기 시간은 보안검색 기준 추정" };
  await cache.put(ck, new Response(JSON.stringify(out), { headers: { "cache-control": "public, max-age=300" } }));
  return out;
}

// ───────── 기상청 동네예보(단기)·중기예보 ─────────
// 앱은 정확한 위치 대신 기상청 격자(nx, ny, 약 5km)만 보낸다. 중기예보 지역은 격자에서 가까운 도시로.
const MID = [ // [nx, ny, 육상 regId, 기온 regId, 이름]
  [60, 127, "11B00000", "11B10101", "서울·인천·경기"], [55, 124, "11B00000", "11B20201", "서울·인천·경기"], [60, 121, "11B00000", "11B20601", "서울·인천·경기"],
  [73, 134, "11D10000", "11D10301", "강원 영서"], [92, 131, "11D20000", "11D20501", "강원 영동"], [69, 106, "11C10000", "11C10301", "충북"],
  [67, 100, "11C20000", "11C20401", "대전·세종·충남"], [63, 89, "11F10000", "11F10201", "전북"], [58, 74, "11F20000", "11F20501", "광주·전남"],
  [89, 90, "11H10000", "11H10701", "대구·경북"], [98, 76, "11H20000", "11H20201", "부산·울산·경남"], [91, 77, "11H20000", "11H20301", "부산·울산·경남"],
  [52, 38, "11G00000", "11G00201", "제주"]];
const kstNow = () => new Date(Date.now() + 9 * H * 1000);
const ymd = d => d.toISOString().slice(0, 10).replace(/-/g, "");
function vilageBase() {   // 단기예보 발표: 02·05·08·11·14·17·20·23시(+10분 뒤 제공)
  const d = kstNow(); d.setUTCMinutes(d.getUTCMinutes() - 15);
  const hs = [23, 20, 17, 14, 11, 8, 5, 2], h = d.getUTCHours(), b = hs.find(x => x <= h);
  if (b == null) { d.setUTCDate(d.getUTCDate() - 1); return [ymd(d), "2300"]; }
  return [ymd(d), String(b).padStart(2, "0") + "00"];
}
const SKY = { 1: "맑음", 3: "구름 많음", 4: "흐림" }, PTY = { 1: "비", 2: "비/눈", 3: "눈", 4: "소나기" };
export async function qForecast(env, p) {
  const nx = Math.round(Number(p.get("nx"))), ny = Math.round(Number(p.get("ny")));
  if (!(nx > 0 && nx < 160 && ny > 0 && ny < 260)) return { rows: [], note: "격자 nx·ny 필요" };
  const [bd, bt] = vilageBase();
  const ck = new Request(`https://cache.kimchi-data/fc/${nx}/${ny}/${bd}${bt}`), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return hit.json();
  const v = items(await go(env, `/1360000/VilageFcstInfoService_2.0/getVilageFcst?dataType=JSON&numOfRows=1000&pageNo=1&base_date=${bd}&base_time=${bt}&nx=${nx}&ny=${ny}`));
  const by = {};   // 날짜 → 시각 → 항목
  for (const x of v) ((by[x.fcstDate] ||= {})[x.fcstTime] ||= {})[x.category] = x.fcstValue;
  const days = Object.keys(by).sort().slice(0, 3).map(date => {
    const hrs = by[date], tm = Object.values(hrs).map(h => Number(h.TMP)).filter(n => !isNaN(n));
    const tmn = Object.values(hrs).find(h => h.TMN)?.TMN, tmx = Object.values(hrs).find(h => h.TMX)?.TMX;
    const pop = Math.max(...Object.values(hrs).map(h => Number(h.POP) || 0));
    const noon = hrs["1200"] || hrs[Object.keys(hrs).sort()[0]];
    const rainy = Object.values(hrs).find(h => Number(h.PTY) > 0);
    return { date, min: tmn != null ? Number(tmn) : Math.min(...tm), max: tmx != null ? Number(tmx) : Math.max(...tm), pop,
      sky: rainy ? PTY[rainy.PTY] : SKY[noon?.SKY] || "", src: "기상청", at: now() };
  });
  const firstDay = Object.keys(by).sort()[0], nowH = Object.keys(by[firstDay] || {}).sort()[0], cur = by[firstDay]?.[nowH] || {};
  const near = MID.reduce((a, b) => (Math.hypot(a[0] - nx, a[1] - ny) <= Math.hypot(b[0] - nx, b[1] - ny) ? a : b));
  // 중기(4~10일): 06시·18시 발표
  const d = kstNow(), hh = d.getUTCHours(); let tm = ymd(d) + (hh >= 18 ? "1800" : "0600");
  if (hh < 6) { d.setUTCDate(d.getUTCDate() - 1); tm = ymd(d) + "1800"; }
  const [land, ta] = await Promise.all([
    go(env, `/1360000/MidFcstInfoService/getMidLandFcst?dataType=JSON&numOfRows=10&pageNo=1&regId=${near[2]}&tmFc=${tm}`).catch(() => null),
    go(env, `/1360000/MidFcstInfoService/getMidTa?dataType=JSON&numOfRows=10&pageNo=1&regId=${near[3]}&tmFc=${tm}`).catch(() => null)]);
  const L = items(land)[0] || {}, T = items(ta)[0] || {}, mid = [];
  for (let k = 4; k <= 10; k++) {
    const day = new Date(Date.parse(`${tm.slice(0, 4)}-${tm.slice(4, 6)}-${tm.slice(6, 8)}T00:00:00Z`) + k * D * 1000);
    const date = ymd(day); if (days.some(x => x.date === date)) continue;
    const wf = L[`wf${k}Pm`] || L[`wf${k}`], pop = L[`rnSt${k}Pm`] ?? L[`rnSt${k}`];
    if (wf || T[`taMax${k}`] != null) mid.push({ date, min: T[`taMin${k}`] ?? null, max: T[`taMax${k}`] ?? null, pop: pop ?? null, sky: wf || "", src: "기상청", at: now() });
  }
  const out = { rows: [...days, ...mid], now: { temp: Number(cur.TMP), sky: Number(cur.PTY) > 0 ? PTY[cur.PTY] : SKY[cur.SKY] || "", pop: Number(cur.POP), hum: Number(cur.REH), wind: Number(cur.WSD), time: `${firstDay} ${nowH}` },
    region: near[4], uv: await uvFor(env, near[4]).catch(() => null), src: "기상청", at: now() };
  await cache.put(ck, new Response(JSON.stringify(out), { headers: { "cache-control": "public, max-age=1800" } }));
  return out;
}

// ───────── 약국·응급실(국립중앙의료원) — 시도·시군구 이름만 받는다(정확한 위치는 앱이 거리순 정렬) ─────────
function openNow(x, t) {   // dutyTime{요일}s/c, 요일 1=월…7=일, 8=공휴일
  const k = t.getUTCDay() === 0 ? 7 : t.getUTCDay(), s = x[`dutyTime${k}s`], c = x[`dutyTime${k}c`];
  if (s == null || c == null) return { open: false };
  const hm = t.getUTCHours() * 100 + t.getUTCMinutes(), S = Number(s), C = Number(c);
  return { open: C > S ? hm >= S && hm < C : hm >= S || hm < C - 2400, until: String(c).padStart(4, "0") };
}
export async function qPharmacy(env, p) {
  const sido = p.get("sido") || "", gu = p.get("gu") || "";
  if (!sido) return { rows: [], note: "시도 이름 필요" };
  const ck = new Request(`https://cache.kimchi-data/ph/${encodeURIComponent(sido)}/${encodeURIComponent(gu)}`), cache = caches.default;
  let list = await cache.match(ck).then(r => r?.json()).catch(() => null);
  if (!list) {
    list = items(await go(env, `/B552657/ErmctInsttInfoInqireService/getParmacyListInfoInqire?_type=json&numOfRows=1000&pageNo=1&Q0=${encodeURIComponent(sido)}` + (gu ? `&Q1=${encodeURIComponent(gu)}` : "")))
      .map(x => { const o = { name: x.dutyName, addr: x.dutyAddr, tel: x.dutyTel1, lat: x.wgs84Lat, lon: x.wgs84Lon }; for (let k = 1; k <= 8; k++) { o[`s${k}`] = x[`dutyTime${k}s`]; o[`c${k}`] = x[`dutyTime${k}c`]; } return o; });
    await cache.put(ck, new Response(JSON.stringify(list), { headers: { "cache-control": "public, max-age=21600" } }));
  }
  const t = kstNow();
  const rows = list.map(o => { const f = {}; for (let k = 1; k <= 8; k++) { f[`dutyTime${k}s`] = o[`s${k}`]; f[`dutyTime${k}c`] = o[`c${k}`]; } const st = openNow(f, t);
    return { name: o.name, addr: o.addr, tel: o.tel, lat: o.lat, lon: o.lon, open: st.open, until: st.until, src: "국립중앙의료원", at: now() }; }).filter(r => r.open);
  return { rows: rows.slice(0, 200), total: list.length, src: "국립중앙의료원", at: now(), note: "공휴일·임시 휴무는 다를 수 있으니 전화로 확인" };
}
export async function qEr(env, p) {
  const sido = p.get("sido") || "", gu = p.get("gu") || "";
  if (!sido) return { rows: [], note: "시도 이름 필요" };
  const list = items(await go(env, `/B552657/ErmctInfoInqireService/getEmrrmRltmUsefulSckbdInfoInqire?_type=json&numOfRows=100&pageNo=1&STAGE1=${encodeURIComponent(sido)}` + (gu ? `&STAGE2=${encodeURIComponent(gu)}` : "")));
  return { rows: list.map(x => ({ name: x.dutyName, tel: x.dutyTel3, beds: Number(x.hvec), ct: x.hvctayn === "Y", src: "국립중앙의료원", at: now() })).sort((a, b) => b.beds - a.beds), note: "응급실 가용 병상은 실시간 보고값, 가기 전 전화 확인" };
}

// ───────── 한국관광공사 축제(하루 1번, 오늘부터 시작·진행 중) ─────────
export async function festivalJob(env) {
  const d = kstNow(), from = new Date(d.getTime() - 30 * D * 1000);
  const list = items(await go(env, `/B551011/KorService2/searchFestival2?MobileOS=AND&MobileApp=kimchi&_type=json&numOfRows=500&pageNo=1&arrange=A&eventStartDate=${ymd(from)}`));
  if (!list.length) throw new Error("no festivals");
  const t = now();
  await env.DB.prepare("DELETE FROM festivals").run();
  const st = env.DB.prepare("INSERT INTO festivals VALUES (?,?,?,?,?,?,?,?,?,?)");
  await env.DB.batch(list.filter(x => Number(x.eventenddate) >= Number(ymd(d))).map(x => st.bind(x.contentid, x.title, x.addr1, x.eventstartdate, x.eventenddate,
    x.firstimage || null, Number(x.mapy) || null, Number(x.mapx) || null, "한국관광공사", t)));
  return list.length;
}
export async function qFestival(env, p) {
  const area = String(p.get("area") || p.get("query") || "").replace(/(특별시|광역시|특별자치시|특별자치도|도)$/, "").trim();
  const today = ymd(kstNow());
  let sql = "SELECT * FROM festivals WHERE end_d >= ?", args = [today];
  if (area) { sql += " AND (addr LIKE ? OR title LIKE ?)"; args.push(`%${area}%`, `%${area}%`); }
  const rows = (await env.DB.prepare(sql + " ORDER BY start_d LIMIT 12").bind(...args).all()).results;
  return { rows, note: "일정은 바뀔 수 있으니 주최 측 확인" };
}

// ───────── 식약처 e약은요 ─────────
export async function qDrug(env, p) {
  const name = String(p.get("name") || p.get("query") || "").trim();
  if (name.length < 2) return { rows: [], note: "약 이름 필요" };
  const ck = new Request(`https://cache.kimchi-data/drug/${encodeURIComponent(name)}`), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return hit.json();
  const d = await go(env, `/1471000/DrbEasyDrugInfoService/getDrbEasyDrugList?type=json&numOfRows=5&pageNo=1&itemName=${encodeURIComponent(name)}`);
  const list = Array.isArray(d?.body?.items) ? d.body.items : items(d);
  const clean = s => String(s || "").replace(/<[^>]+>/g, "").replace(/\s+/g, " ").trim();
  const out = { rows: list.map(x => ({ name: x.itemName, company: x.entpName, effect: clean(x.efcyQesitm).slice(0, 200), use: clean(x.useMethodQesitm).slice(0, 200),
    warn: clean(x.atpnWarnQesitm || x.atpnQesitm).slice(0, 200), side: clean(x.seQesitm).slice(0, 160), keep: clean(x.depositMethodQesitm).slice(0, 80), src: "식품의약품안전처", at: now() })),
    note: "복용은 약사·의사와 상의" };
  await cache.put(ck, new Response(JSON.stringify(out), { headers: { "cache-control": "public, max-age=604800" } }));
  return out;
}

// ───────── 인천공항 여객편(오늘) — 편명으로 체크인 카운터·게이트·현황 ─────────
export async function icnFlight(env, num) {
  const f = num.toUpperCase();
  const [dep, arr] = await Promise.all(["Departures", "Arrivals"].map(k =>
    go(env, `/B551177/StatusOfPassengerFlightsOdp/getPassenger${k}Odp?type=json&numOfRows=20&pageNo=1&flight_id=${f}`).catch(() => null)));
  const pick = (d, way) => items(d).filter(x => String(x.flightId).replace(/[A-Z]$/, "") === f || x.flightId === f).map(x => ({ way, flightId: x.flightId, airline: x.airline,
    city: x.airport, code: x.airportCode, sched: x.scheduleDateTime, est: x.estimatedDateTime, gate: x.gatenumber || null, chkin: x.chkinrange || null, belt: x.carousel || null,
    exit: x.exitnumber || null, terminal: x.terminalId === "P01" ? "T1" : x.terminalId === "P03" ? "T2" : x.terminalId, remark: x.remark || "" }));
  return [...pick(dep, "출발"), ...pick(arr, "도착")];
}

// ───────── 국토부 아파트 매매·전월세 실거래가(공개 자료, 시군구 코드·연월만 받음) — XML 그대로 넘기고 앱이 읽는다 ─────────
export async function qRtms(env, p) {
  const kind = p.get("kind") === "rent" ? "Rent" : "Trade", lawd = String(p.get("lawd") || "").replace(/\D/g, "").slice(0, 5), ym = String(p.get("ym") || "").replace(/\D/g, "").slice(0, 6);
  if (lawd.length !== 5 || ym.length !== 6) return { rows: [], note: "lawd(시군구 5자리)·ym(YYYYMM) 필요" };
  const ck = new Request(`https://cache.kimchi-data/rtms/${kind}/${lawd}/${ym}`), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return hit.json();
  if (!env.DATA_GO_KR_KEY) return { rows: [], note: "키 없음" };
  const r = await fetch(`${GO}/1613000/RTMSDataSvcApt${kind}/getRTMSDataSvcApt${kind}?serviceKey=${key(env)}&LAWD_CD=${lawd}&DEAL_YMD=${ym}&pageNo=1&numOfRows=1000`, { signal: AbortSignal.timeout(25000) });
  const xml = await r.text();
  if (!r.ok || !xml.includes("<response")) return { rows: [], note: "국토부 응답 없음" };
  const out = { rows: [], xml, src: "국토교통부", at: now() };
  await cache.put(ck, new Response(JSON.stringify(out), { headers: { "cache-control": "public, max-age=43200" } }));
  return out;
}

// ───────── 정부24 공공서비스(혜택) 찾기 ─────────
export async function qBenefit(env, p) {
  const q = String(p.get("query") || "").trim();
  if (q.length < 2) return { rows: [], note: "찾을 낱말 필요(예: 출산, 청년 월세, 노인 일자리)" };
  const ck = new Request(`https://cache.kimchi-data/benefit/${encodeURIComponent(q)}`), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return hit.json();
  const base = `https://api.odcloud.kr/api/gov24/v3/serviceList?page=1&perPage=8&serviceKey=${key(env)}`;
  const get = async field => { const r = await fetch(`${base}&cond%5B${encodeURIComponent(field + "::LIKE")}%5D=${encodeURIComponent(q)}`, { signal: AbortSignal.timeout(20000) }); return r.ok ? (await r.json()).data || [] : []; };
  let list = await get("서비스명"); if (list.length < 3) list = [...list, ...(await get("서비스목적요약"))];
  const seen = new Set();
  const rows = list.filter(x => !seen.has(x["서비스ID"]) && seen.add(x["서비스ID"])).slice(0, 8).map(x => ({ name: x["서비스명"], summary: String(x["서비스목적요약"] || "").slice(0, 80),
    who: String(x["지원대상"] || "").replace(/\s+/g, " ").slice(0, 90), how: x["신청방법"], until: x["신청기한"], org: x["소관기관명"], url: x["상세조회URL"], src: "행정안전부(정부24)", at: now() }));
  const out = { rows, note: "자격은 정부24 상세에서 확인, 신청은 사용자가" };
  await cache.put(ck, new Response(JSON.stringify(out), { headers: { "cache-control": "public, max-age=86400" } }));
  return out;
}

// ───────── LH 분양·임대 공고(공고 중) ─────────
const CNP = { 서울: 11, 부산: 26, 대구: 27, 인천: 28, 광주: 29, 대전: 30, 울산: 31, 세종: 36110, 경기: 41, 강원: 51, 충북: 43, 충남: 44, 전북: 52, 전남: 46, 경북: 47, 경남: 48, 제주: 50 };
export async function qLh(env, p) {
  const area = String(p.get("area") || p.get("query") || "").replace(/(특별시|광역시|특별자치시|특별자치도|도)$/, "").slice(0, 2);
  const cd = CNP[area];
  const ck = new Request(`https://cache.kimchi-data/lh/${cd || "all"}`), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return hit.json();
  const r = await fetch(`${GO}/B552555/lhLeaseNoticeInfo1/lhLeaseNoticeInfo1?serviceKey=${key(env)}&PG_SZ=30&PAGE=1&_type=json&PAN_SS=${encodeURIComponent("공고중")}` + (cd ? `&CNP_CD=${cd}` : ""), { signal: AbortSignal.timeout(20000) });
  const d = r.ok ? await r.json().catch(() => null) : null;
  const list = (Array.isArray(d) ? d.find(x => x.dsList)?.dsList : null) || [];
  const rows = list.slice(0, 12).map(x => ({ title: x.PAN_NM, type: x.AIS_TP_CD_NM, area: x.CNP_CD_NM, posted: x.PAN_NT_ST_DT, until: x.CLSG_DT, state: x.PAN_SS, url: x.DTL_URL_MOB || x.DTL_URL, src: "LH 한국토지주택공사", at: now() }));
  const out = { rows, note: "신청은 LH청약플러스에서 사용자가" };
  await cache.put(ck, new Response(JSON.stringify(out), { headers: { "cache-control": "public, max-age=21600" } }));
  return out;
}

// ───────── 한국공항공사 실시간 운항(김포·김해·제주·청주 등) — 편명으로 ─────────
export async function kacFlight(env, num, date) {
  const f = num.toUpperCase(), ymd8 = date.replace(/-/g, "");
  const [dep, arr] = await Promise.all(["depart", "arrival"].map(k =>
    go(env, `/B551178/flight-status/${k}?type=json&numOfRows=20&pageNo=1&flight_id=${f}`).catch(() => null)));
  const hm = v => v && v.length >= 12 ? `${v.slice(0, 4)}-${v.slice(4, 6)}-${v.slice(6, 8)} ${v.slice(8, 10)}:${v.slice(10, 12)}+09:00` : null;
  const mins = v => v ? Date.parse(hm(v).replace(" ", "T")) / 60000 : null;
  const rows = [];
  for (const [d, io] of [[dep, "O"], [arr, "I"]]) for (const x of items(d)) {
    if (String(x.flightid).replace(/[A-Z]$/, "") !== f || String(x.searchday) !== ymd8) continue;
    const delay = x.estimateddatetime && x.scheduledatetime ? Math.round(mins(x.estimateddatetime) - mins(x.scheduledatetime)) : null;
    const depSide = { iata: x.depAirportCode, name: x.depAirport, sched: hm(x.scheduledatetime), revised: io === "O" ? hm(x.estimateddatetime) : null, delay_min: io === "O" ? delay : null };
    const arrSide = { iata: x.arrvAirportCode, name: x.arrAirport, sched: io === "I" ? hm(x.scheduledatetime) : null, revised: io === "I" ? hm(x.estimateddatetime) : null, delay_min: io === "I" ? delay : null };
    rows.push({ number: x.flightid, status: x.rmkKor || "예정", airline: x.airline, dep: depSide, arr: arrSide, src: "한국공항공사", at: now() });
  }
  return rows;
}

// ───────── 자외선 지수(기상청 생활기상지수 V5) — 시도 단위 ─────────
const UV_AREA = { "서울·인천·경기": "1100000000", "강원 영서": "5100000000", "강원 영동": "5100000000", "충북": "4300000000", "대전·세종·충남": "3000000000",
  "전북": "5200000000", "광주·전남": "2900000000", "대구·경북": "2700000000", "부산·울산·경남": "2600000000", "제주": "5000000000" };
export async function uvFor(env, region) {
  const area = UV_AREA[region]; if (!area) return null;
  const d = kstNow(), h = d.getUTCHours(); const t = ymd(d) + String(h >= 18 ? 18 : h >= 6 ? 6 : 0).padStart(2, "0");
  const x = items(await go(env, `/1360000/LivingWthrIdxServiceV5/getUVIdxV5?dataType=JSON&areaNo=${area}&time=${h < 6 ? ymd(new Date(d.getTime() - D * 1000)) + "18" : t}`).catch(() => null))[0];
  if (!x) return null;
  const vals = Object.entries(x).filter(([k, v]) => /^h\d+$/.test(k) && Number(k.slice(1)) <= 21 && v !== "").map(([, v]) => Number(v));
  const max = vals.length ? Math.max(...vals) : null;
  return max == null ? null : { max, grade: max >= 11 ? "위험" : max >= 8 ? "매우 높음" : max >= 6 ? "높음" : max >= 3 ? "보통" : "낮음" };
}

// ───────── 버스 도착: 가까운 정류장(약 500m 로 뭉갠 좌표만 받음) + 도착 예정 ─────────
const SEOUL_BOX = (lat, lon) => lat > 37.42 && lat < 37.70 && lon > 126.76 && lon < 127.19;
export async function qBus(env, p) {
  const lat = Math.round(Number(p.get("lat")) * 200) / 200, lon = Math.round(Number(p.get("lon")) * 200) / 200;   // 0.005° 칸
  if (!(lat > 33 && lat < 39 && lon > 124 && lon < 132)) return { rows: [], note: "위치 칸(lat·lon) 필요" };
  const ck = new Request(`https://cache.kimchi-data/bus/${lat}/${lon}`), cache = caches.default;
  // fresh=1(출근 알림 직전 등)이면 캐시를 건너뛰고 새로 받는다
  if (p.get("fresh") !== "1") { const hit = await cache.match(ck); if (hit) return hit.json(); }
  const stops = [];
  // 서울: 정류소정보조회(좌표 주변) → 정류소별 도착
  if (SEOUL_BOX(lat, lon)) {
    const sj = async path => { const r = await fetch(`http://ws.bus.go.kr/api/rest/${path}&serviceKey=${key(env)}&resultType=json`, { signal: AbortSignal.timeout(15000) }); return r.ok ? r.json() : null; };
    const near = [].concat((await sj(`stationinfo/getStationByPos?tmX=${lon}&tmY=${lat}&radius=400`).catch(() => null))?.msgBody?.itemList || [])
      .sort((x, y) => Number(x.dist) - Number(y.dist)).filter(s => s.arsId && s.arsId !== "0").slice(0, 3);
    const mins = m => /곧 도착/.test(m) ? 0 : (m.match(/(\d+)분/) ? Number(m.match(/(\d+)분/)[1]) : null);
    for (const s of near) {
      const a = [].concat((await sj(`stationinfo/getStationByUid?arsId=${s.arsId}`).catch(() => null))?.msgBody?.itemList || []);
      const arr = a.map(b => ({ route: String(b.rtNm), min: mins(String(b.arrmsg1 || "")), next_min: mins(String(b.arrmsg2 || "")), msg: b.arrmsg1, to: b.adirection }))
        .filter(b => b.min != null).sort((x, y) => x.min - y.min);
      stops.push({ name: s.stationNm, no: s.arsId, lat: Number(s.gpsY), lon: Number(s.gpsX), arrivals: arr.slice(0, 8), src: "서울특별시 버스정보" });
    }
  }
  // 경기: 정류소 주변 → 도착 v2
  const gg = stops.length ? null : await go(env, `/6410000/busstationservice/v2/getBusStationAroundListv2?x=${lon}&y=${lat}&format=json`).catch(() => null);
  const ggList = [].concat(gg?.response?.msgBody?.busStationAroundList || []).filter(s => s.regionName && !/서울/.test(s.regionName)).slice(0, 3);
  for (const s of ggList) {
    const a = await go(env, `/6410000/busarrivalservice/v2/getBusArrivalListv2?stationId=${s.stationId}&format=json`).catch(() => null);
    const arr = [].concat(a?.response?.msgBody?.busArrivalList || []).map(b => ({ route: String(b.routeName), min: Number(b.predictTime1) || null, next_min: Number(b.predictTime2) || null,
      stops: Number(b.locationNo1) || null, seats: b.remainSeatCnt1 >= 0 ? b.remainSeatCnt1 : null, to: b.routeDestName })).filter(b => b.min != null).sort((x, y) => x.min - y.min);
    stops.push({ name: s.stationName, no: String(s.mobileNo || "").trim(), lat: s.y, lon: s.x, arrivals: arr.slice(0, 8), src: "경기도 버스정보" });
  }
  // TAGO(서울 밖 전국): 좌표 근처 정류소 → 도착 예정
  if (!stops.length && !SEOUL_BOX(lat, lon)) {
    const near = items(await go(env, `/1613000/BusSttnInfoInqireService/getCrdntPrxmtSttnList?gpsLati=${lat}&gpsLong=${lon}&numOfRows=6&pageNo=1&_type=json`).catch(() => null)).slice(0, 3);
    for (const s of near) {
      const a = items(await go(env, `/1613000/ArvlInfoInqireService/getSttnAcctoArvlPrearngeInfoList?cityCode=${s.citycode}&nodeId=${s.nodeid}&numOfRows=30&pageNo=1&_type=json`).catch(() => null));
      const arr = a.map(b => ({ route: String(b.routeno), min: Math.round(Number(b.arrtime) / 60), stops: Number(b.arrprevstationcnt) || null, type: b.routetp })).sort((x, y) => x.min - y.min);
      stops.push({ name: s.nodenm, no: s.nodeno ? String(s.nodeno) : "", lat: s.gpslati, lon: s.gpslong, arrivals: arr.slice(0, 8), src: "국토교통부(TAGO)" });
    }
  }
  const t0 = now(); stops.forEach(s => s.at = t0);
  const out = { rows: stops, at: t0, note: stops.length ? "도착 시간은 예측값" : "근처 정류장을 못 찾음" };
  await cache.put(ck, new Response(JSON.stringify(out), { headers: { "cache-control": "public, max-age=45" } }));
  return out;
}
