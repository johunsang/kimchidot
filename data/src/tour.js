// Kimchi 2(외국인·여행객)·김치: 한국관광공사 TourAPI 4.0 다국어. 저장 없이 캐시만(축제 6시간, 그 밖 12시간).
// 위치(lat·lon)는 받으면 0.01°(약 1km)로 뭉갠 뒤 쓴다.
const now = () => Math.floor(Date.now() / 1000);
const SVC = { ko: "KorService2", en: "EngService2", "zh-CN": "ChsService2", "zh-TW": "ChtService2", ja: "JpnService2" };
// 콘텐츠 종류: 국문 / 외국어 서비스 번호가 다르다
const TYPE = { spot: [12, 76], festival: [15, 85], food: [39, 82], shop: [38, 79], stay: [32, 80] };
const SIDO = { 서울: 11, 부산: 26, 대구: 27, 인천: 28, 광주: 29, 대전: 30, 울산: 31, 세종: 36, 경기: 41, 강원: 51, 충북: 43, 충남: 44, 전북: 52, 전남: 46, 경북: 47, 경남: 48, 제주: 50 };
const kday = (off = 0) => new Date(Date.now() + 9 * 3600e3 + off * 86400e3).toISOString().slice(0, 10).replace(/-/g, "");

async function call(env, svc, op, q) {
  const u = `https://apis.data.go.kr/B551011/${svc}/${op}?serviceKey=${encodeURIComponent(env.DATA_GO_KR_KEY)}&MobileOS=AND&MobileApp=kimchi&_type=json&numOfRows=20&pageNo=1&${q}`;
  const r = await fetch(u, { signal: AbortSignal.timeout(20000) }).catch(() => null);
  const t = r?.ok ? await r.text() : "";
  if (!t.trim().startsWith("{") || /SERVICE_KEY_IS_NOT_REGISTERED/.test(t)) return null;   // 미신청 서비스
  const it = JSON.parse(t)?.response?.body?.items?.item;
  return Array.isArray(it) ? it : it ? [it] : [];
}

export async function qTour(env, p) {
  let lang = SVC[p.get("lang")] ? p.get("lang") : "ko";
  const kind = TYPE[p.get("kind")] ? p.get("kind") : "spot";
  const areaName = String(p.get("area") || "").replace(/(특별시|광역시|특별자치시|특별자치도|도)$/, "").slice(0, 2);
  const code = SIDO[areaName] || null;
  const lat = Math.round(Number(p.get("lat")) * 100) / 100, lon = Math.round(Number(p.get("lon")) * 100) / 100, hasLL = lat > 33 && lat < 39 && lon > 124 && lon < 132;
  const kw = String(p.get("q") || "").trim().slice(0, 40);
  const ck = new Request(`https://cache.kimchi-data/tour2/${lang}/${kind}/${code || ""}/${hasLL ? lat + "," + lon : ""}/${encodeURIComponent(kw)}`), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return hit.json();
  if (!env.DATA_GO_KR_KEY) return { rows: [], note: "no key" };
  const run = async lg => {
    const svc = SVC[lg], ct = TYPE[kind][lg === "ko" ? 0 : 1];
    if (kind === "festival") return call(env, svc, "searchFestival2", `arrange=A&eventStartDate=${kday(-60)}` + (code ? `&lDongRegnCd=${code}` : ""))
      .then(l => l && l.filter(x => Number(x.eventenddate) >= Number(kday())));
    if (kw) return call(env, svc, "searchKeyword2", `keyword=${encodeURIComponent(kw)}&contentTypeId=${ct}` + (code ? `&lDongRegnCd=${code}` : ""));
    if (hasLL) return call(env, svc, "locationBasedList2", `mapX=${lon}&mapY=${lat}&radius=3000&arrange=E&contentTypeId=${ct}`);
    return call(env, svc, "areaBasedList2", `arrange=Q&contentTypeId=${ct}` + (code ? `&lDongRegnCd=${code}` : ""));
  };
  let list = await run(lang), note = null;
  if (list == null && lang !== "ko") { note = `${lang} 자료는 아직 신청 전이라 한국어 자료로 보여 줌`; lang = "ko"; list = await run("ko"); }
  if (list == null) return { rows: [], note: "관광공사 응답 없음" };
  const t = now(), src = "KTO TourAPI " + lang;
  const rows = list.slice(0, 20).map(x => ({ title: x.title, addr: [x.addr1, x.addr2].filter(Boolean).join(" "), tel: x.tel || null, lat: Number(x.mapy) || null, lon: Number(x.mapx) || null,
    img: x.firstimage || null, start: x.eventstartdate || null, end: x.eventenddate || null, cat: kind, id: x.contentid, dist_m: x.dist ? Math.round(Number(x.dist)) : null, url: null, src, at: t }));
  const out = { rows, lang, note: note || (rows.length ? null : "결과 없음") };
  // 다른 언어로 대신 준 답은 10분만(신청·승인 반영을 빨리)
  await cache.put(ck, new Response(JSON.stringify(out), { headers: { "cache-control": `public, max-age=${note ? 600 : kind === "festival" ? 21600 : 43200}` } }));
  return out;
}
