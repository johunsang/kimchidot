// Kimchi 2(외국인·여행객): 인천공항 리무진·공항버스, 공항 환전소(인천공항 상업시설), KTX·열차 시간표(TAGO). 저장 없이 캐시만.
const now = () => Math.floor(Date.now() / 1000);
const G = "https://apis.data.go.kr";
const k = env => encodeURIComponent(env.DATA_GO_KR_KEY || "");
const kday = (off = 0) => new Date(Date.now() + 9 * 3600e3 + off * 86400e3).toISOString().slice(0, 10).replace(/-/g, "");
async function gj(url, ms = 20000) {
  const r = await fetch(url, { signal: AbortSignal.timeout(ms) }).catch(() => null);
  const t = r?.ok ? await r.text() : ""; if (!t.trim().startsWith("{")) return null;
  const b = JSON.parse(t)?.response?.body; const it = b?.items?.item ?? b?.items;
  return Array.isArray(it) ? it : it ? [it] : [];
}
async function cached(key, ttl, fn) {
  const ck = new Request("https://cache.kimchi-data/g/" + key), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return hit.json();
  const out = await fn(); if (out?.rows?.length) await cache.put(ck, new Response(JSON.stringify(out), { headers: { "cache-control": `public, max-age=${ttl}` } }));
  return out;
}
const hm = s => s && /^\d{4}$/.test(s) ? s.slice(0, 2) + ":" + s.slice(2) : s || null;

// GET /q/airport_bus?q=<목적지·노선 낱말, 한국어>  — 인천공항 리무진·공항버스 183노선(하루 캐시)
export async function qAirportBus(env, p) {
  const q = String(p.get("q") || "").trim();
  const all = await cached("icnbus", 86400, async () => ({ rows: (await gj(`${G}/B551177/BusInformation/getBusInfo?serviceKey=${k(env)}&type=json&numOfRows=300&pageNo=1`)) || [] }));
  let rows = all.rows || [];
  if (q) rows = rows.filter(b => [b.busnumber, b.routeinfo, b.busclass].some(v => String(v || "").includes(q)));
  return { rows: rows.slice(0, 15).map(b => ({ no: b.busnumber, kind: b.busclass, fare: Number(b.adultfare) || null,
    t1_first: hm(b.t1endfirst), t1_last: hm(b.t1endlast), t2_first: hm(b.t2endfirst), t2_last: hm(b.t2endlast), to_airport_first: hm(b.toawfirst), to_airport_last: hm(b.toawlast),
    stops: String(b.routeinfo || "").split(",").map(s => s.trim()).filter(Boolean).slice(0, 12), company: b.cpname, src: "인천국제공항공사", at: now() })),
    total: (all.rows || []).length, note: q && !rows.length ? "그 낱말이 들어간 노선 없음(한국어 정류장 이름으로)" : "시각은 첫차·막차, 요금은 어른" };
}

// GET /q/exchange?lang=ko|en — 인천공항 환전소·은행(상업시설에서 거름, 하루 캐시)
export async function qExchange(env, p) {
  const en = p.get("lang") && p.get("lang") !== "ko";
  const all = await cached("icnfac" + (en ? "en" : "ko"), 86400, async () => ({ rows: (await gj(`${G}/B551177/StatusOfFacility/getFacility${en ? "EN" : "KR"}?serviceKey=${k(env)}&type=json&numOfRows=1500&pageNo=1`)) || [] }));
  const name = x => en ? x.entrpsengnm : x.entrpskoreannm, what = x => en ? x.trtmntprdlstengnm : x.trtmntprdlstkoreannm, loc = x => en ? x.lcengm : x.lckoreannm;
  const re = en ? /exchange|bank|currency|ATM/i : /환전|은행|ATM|외화/;
  const rows = (all.rows || []).filter(x => re.test(name(x) + " " + (what(x) || ""))).map(x => ({ name: name(x), what: what(x) || null, where: loc(x),
    side: x.arrordep === "A" ? (en ? "Arrivals" : "입국장") : x.arrordep === "D" ? (en ? "Departures" : "출국장") : null, hours: x.servicetime || null, tel: x.tel || null, airport: "ICN", src: "인천국제공항공사", at: now() }));
  return { rows: rows.slice(0, 40), total: rows.length, note: en ? "Incheon Airport only for now" : "지금은 인천공항만" };
}

// GET /q/train?from=서울&to=부산&date=YYYYMMDD — KTX·열차 시간표(TAGO). 역 이름 → id 표는 7일 캐시
async function stations(env) {
  return cached("trainst", 7 * 86400, async () => {
    const cities = (await gj(`${G}/1613000/TrainInfo/GetCtyCodeList?serviceKey=${k(env)}&_type=json`)) || [];
    const rows = [];
    for (const c of cities.slice(0, 30)) for (const s of (await gj(`${G}/1613000/TrainInfo/GetCtyAcctoTrainSttnList?serviceKey=${k(env)}&_type=json&numOfRows=200&pageNo=1&cityCode=${c.citycode}`)) || [])
      rows.push({ id: s.nodeid, name: s.nodename });
    return { rows };
  });
}
export async function qTrain(env, p) {
  const from = String(p.get("from") || "").replace(/역$/, "").trim(), to = String(p.get("to") || "").replace(/역$/, "").trim();
  const date = /^\d{8}$/.test(p.get("date") || "") ? p.get("date") : kday();
  if (!from || !to) return { rows: [], note: "출발역·도착역(한국어 역 이름) 필요" };
  const st = (await stations(env)).rows || [];
  const find = n => st.find(s => s.name === n) || st.find(s => s.name.startsWith(n));
  const a = find(from), b = find(to);
  if (!a || !b) return { rows: [], note: `역을 못 찾음: ${!a ? from : to}` };
  const out = await cached(`train/${a.id}/${b.id}/${date}`, 1800, async () => {
    const list = (await gj(`${G}/1613000/TrainInfo/GetStrtpntAlocFndTrainInfo?serviceKey=${k(env)}&_type=json&numOfRows=100&pageNo=1&depPlaceId=${a.id}&arrPlaceId=${b.id}&depPlandTime=${date}`)) || [];
    const t = s => String(s || "").slice(8, 10) + ":" + String(s || "").slice(10, 12);
    return { rows: list.map(x => ({ train: x.traingradename, no: x.trainno, dep: t(x.depplandtime), arr: t(x.arrplandtime), fare: Number(x.adultcharge) || null,
      from: x.depplacename, to: x.arrplacename, src: "국토교통부(TAGO)", at: now() })), date, note: "예매는 코레일톡·letskorail.com(외국인용 Korail Pass)" };
  });
  // ktx=1 이면 KTX 만, 오늘이면 지금 이후 열차만(최대 20개)
  let rows = out.rows || [];
  if (p.get("ktx") === "1") rows = rows.filter(r => /KTX/.test(r.train || ""));
  if (date === kday()) { const d = new Date(Date.now() + 9 * 3600e3), nowHm = String(d.getUTCHours()).padStart(2, "0") + ":" + String(d.getUTCMinutes()).padStart(2, "0"); rows = rows.filter(r => r.dep >= nowHm); }
  return { ...out, rows: rows.slice(0, 20) };
}
