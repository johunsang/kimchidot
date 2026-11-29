// 근처 외국인 센터(다국어 김치): 출입국·외국인관서(법무부, 좌표는 주소를 한 번 지오코딩한 imm_geo.json — OSM Nominatim, 10곳은 시군구 수준)
// + 가족센터·다문화가족지원센터(성평등가족부, 좌표·운영시간·제공 언어 포함). 공개 기관 목록만, 주 1회.
import IMM_GEO from "./imm_geo.json";
const now = () => Math.floor(Date.now() / 1000);
const key = env => encodeURIComponent(env.DATA_GO_KR_KEY || "");
const tel = s => { const d = String(s || "").replace(/\D/g, "");
  if (/^1\d{7}$/.test(d)) return d.slice(0, 4) + "-" + d.slice(4);   // 1577-0000
  return d.length >= 9 ? d.replace(/^(02|0\d{2})(\d{3,4})(\d{4})$/, "$1-$2-$3") : String(s || ""); };

export async function foreignJob(env) {
  if (!env.DATA_GO_KR_KEY) throw new Error("no key");
  const t = now(), rows = [];
  const imm = await fetch(`https://api.odcloud.kr/api/15040715/v1/uddi:78a9ee26-2a6d-494f-93c3-f6adb2f7e249?page=1&perPage=200&serviceKey=${key(env)}`, { signal: AbortSignal.timeout(20000) }).then(r => r.ok ? r.json() : null).catch(() => null);
  for (const x of imm?.data || []) {
    const g = IMM_GEO[x["주소"]] || [];
    rows.push(["immigration", x["기관명"], x["주소"], x["전화"], g[0] ?? null, g[1] ?? null, null, "한국어·영어(1345 다국어 상담)", "https://www.hikorea.go.kr", x["관할구역"] || null, "법무부", t]);
  }
  const fam = await fetch(`https://apis.data.go.kr/1383000/gmis/mtpcltFamSpcnServiceV2/getMtpcltFamSpcnListV2?serviceKey=${key(env)}&pageNo=1&numOfRows=500&type=json`, { signal: AbortSignal.timeout(20000) }).then(r => r.ok ? r.json() : null).catch(() => null);
  const it = fam?.response?.body?.items?.item; for (const x of (Array.isArray(it) ? it : it ? [it] : [])) {
    if (x.expsrYn === "N") continue;
    rows.push(["family", x.cnterNm, x.roadNmAddr || x.lotnoAddr, tel(x.dscsnTelno || x.rprsTelno), Number(x.lat) || null, Number(x.lot) || null, x.operHrCn || null, x.pvsnLngNm || null, x.hmpgAddr || null, null, "성평등가족부", t]);
  }
  if (!rows.length) throw new Error("no rows");
  await env.DB.prepare("DELETE FROM foreign_centers").run();
  const st = env.DB.prepare("INSERT INTO foreign_centers VALUES (?,?,?,?,?,?,?,?,?,?,?,?)");
  await env.DB.batch(rows.map(r => st.bind(...r)));
  return rows.length;
}

// GET /q/foreign_center?sido=&gu=&type= — 시도·시군구 이름만 받는다(거리순 정렬은 폰)
export async function qForeignCenter(env, p) {
  const sido = String(p.get("sido") || "").replace(/(특별시|광역시|특별자치시|특별자치도|도)$/, "").slice(0, 2);
  const gu = String(p.get("gu") || "").split(" ").pop() || "";
  const type = ["immigration", "family", "worker"].includes(p.get("type")) ? p.get("type") : "";
  if (type === "worker") return { rows: [], note: "외국인력지원센터 전국 목록은 공공데이터에 없음 — 1345·고용노동부(1350) 안내" };
  let sql = "SELECT * FROM foreign_centers WHERE 1=1", args = [];
  if (type) { sql += " AND type = ?"; args.push(type); }
  let rows = (await env.DB.prepare(sql).bind(...args).all()).results;
  if (sido) {
    const inSido = rows.filter(r => String(r.addr || "").includes(sido) || String(r.area || "").includes(sido));
    if (inSido.length) rows = inSido;
  }
  if (gu) rows.sort((a, b) => (String(b.addr).includes(gu) ? 1 : 0) - (String(a.addr).includes(gu) ? 1 : 0));
  return { rows: rows.slice(0, 40).map(r => ({ name: r.name, type: r.type, addr: r.addr, tel: r.tel, lat: r.lat, lon: r.lon, hours: r.hours, langs: r.langs, url: r.url, area: r.area, src: r.src, at: r.at })),
    note: "출입국 업무는 예약·문의 1345(다국어)" };
}
