// 스포츠·공휴일·종목 찾기·비행기 위치. index.js 에서 가져다 쓴다.
// 무료 Workers 는 한 번 실행에 바깥 요청 50번까지라, 작업마다 조금씩 돌아가며 모은다.

const D = 86400;
const now = () => Math.floor(Date.now() / 1000);
const UA = { "user-agent": "Mozilla/5.0 (kimchi-data)" };
async function j(url, init = {}, ms = 15000, tries = 2) {
  for (let i = 0; ; i++) {
    const r = await fetch(url, { ...init, signal: AbortSignal.timeout(ms) }).catch(e => ({ ok: false, status: 0 }));
    if (r.ok) return r.json();
    // 무료 TheSportsDB 는 1분 30번 제한: 잠깐 쉬고 한 번 더
    if (i + 1 >= tries || ![0, 429, 500, 502, 503].includes(r.status)) throw new Error(`${r.status} ${new URL(url).host}`);
    await new Promise(z => setTimeout(z, 1500));
  }
}
const norm = s => String(s || "").toLowerCase().replace(/[\s.\-·]/g, "");
const kstDate = (t, off = 0) => new Date((t + 9 * 3600 + off * D) * 1000).toISOString().slice(0, 10);

// [키, 한글 이름, ESPN 경로(없으면 null), TheSportsDB 리그 id, 별칭…]
export const LEAGUES = [
  ["epl", "프리미어리그", "soccer/eng.1", 4328, "epl", "프리미어", "영국 축구"],
  ["laliga", "라리가", "soccer/esp.1", 4335, "스페인 축구"],
  ["ucl", "챔피언스리그", "soccer/uefa.champions", 4480, "챔스", "ucl"],
  ["bundesliga", "분데스리가", "soccer/ger.1", 4331, "독일 축구"],
  ["seriea", "세리에A", "soccer/ita.1", 4332, "이탈리아 축구"],
  ["ligue1", "리그1", "soccer/fra.1", 4334, "프랑스 축구"],
  ["mls", "MLS", "soccer/usa.1", 4346, "미국 축구"],
  ["k1", "K리그1", null, 4689, "k리그", "케이리그"],
  ["kbo", "KBO", null, 4830, "프로야구", "한국 야구", "kbo리그"],
  ["mlb", "MLB", "baseball/mlb", 4424, "메이저리그", "미국 야구"],
  ["nba", "NBA", "basketball/nba", 4387, "미국 농구"],
];
const LG = Object.fromEntries(LEAGUES.map(l => [l[0], l]));
// The Odds API(RapidAPI 'Live Sports Odds', 사용자 유료 구독 — sport-agent 와 같이 씀) 리그 키. 배당은 안 쓰고 점수만.
const ODDS = { epl: "soccer_epl", laliga: "soccer_spain_la_liga", ucl: "soccer_uefa_champs_league", bundesliga: "soccer_germany_bundesliga",
  seriea: "soccer_italy_serie_a", ligue1: "soccer_france_ligue_one", mls: "soccer_usa_mls", k1: "soccer_korea_kleague1", kbo: "baseball_kbo",
  mlb: "baseball_mlb", nba: "basketball_nba" };
// 김치 몫 하루 점수 요청 한도(크레딧). 월 2만 중 약 4,500 이하, 남은 양이 5,000 아래면 멈춘다
const ODDS_DAY = 150, ODDS_FLOOR = 5000;
async function oddsScores(env, league, daysFrom) {
  if (!env.RAPIDAPI_KEY || !ODDS[league]) return null;
  const day = kstDate(now()), row = await env.DB.prepare("SELECT note FROM runs WHERE job = 'odds_credits'").first();
  const [d0, used0] = String(row?.note || "").split(":"), used = d0 === day ? Number(used0) : 0, cost = daysFrom ? 2 : 1;
  if (used + cost > ODDS_DAY) return null;
  const r = await fetch(`https://odds.p.rapidapi.com/v4/sports/${ODDS[league]}/scores${daysFrom ? "?daysFrom=" + daysFrom : ""}`,
    { headers: { "x-rapidapi-key": env.RAPIDAPI_KEY, "x-rapidapi-host": "odds.p.rapidapi.com" }, signal: AbortSignal.timeout(15000) }).catch(() => null);
  await env.DB.prepare("INSERT OR REPLACE INTO runs VALUES ('odds_credits', ?, 1, ?, ?)").bind(now(), used + cost, `${day}:${used + cost}`).run();
  if (!r?.ok) return null;
  const rem = r.headers.get("x-ratelimit-requests-remaining");
  if (rem != null) await env.DB.prepare("INSERT OR REPLACE INTO runs VALUES ('rapid:odds', ?, 1, ?, NULL)").bind(now(), Number(rem)).run().catch(() => {});
  if (Number(rem ?? 1e9) < ODDS_FLOOR) return null;
  return r.json();
}
// 점수 → 이미 있는 경기 줄(같은 리그·시작 3시간 안·홈팀 앞 5글자)에 덮어쓰고, 없으면 새 줄
async function mergeOdds(env, league, list) {
  if (!Array.isArray(list) || !list.length) return 0;
  const t = now(), ex = (await env.DB.prepare("SELECT id, start_at, home FROM sports_events WHERE league = ? AND start_at BETWEEN ? AND ?").bind(league, t - 5 * D, t + 2 * D).all()).results;
  const key = s => norm(s).replace(/^fc/, "").slice(0, 5);
  const rows = [];
  for (const g of list) {
    const start = Math.floor(Date.parse(g.commence_time) / 1000), sc = Object.fromEntries((g.scores || []).map(x => [x.name, Number(x.score)]));
    const hit = ex.find(e => Math.abs(e.start_at - start) < 3 * 3600 && key(e.home) === key(g.home_team));
    const state = g.completed ? "post" : g.scores ? "in" : "pre";
    rows.push([hit?.id || "odds:" + g.id, league, start, hit ? null : g.home_team, hit ? null : g.away_team,
      sc[g.home_team] ?? null, sc[g.away_team] ?? null, state, g.completed ? "종료" : g.scores ? "진행 중" : null, null, "The Odds API", hit]);
  }
  for (const r of rows) {
    const hit = r.pop();
    if (hit) await env.DB.prepare("UPDATE sports_events SET hs = ?, as_ = ?, state = ?, detail = COALESCE(?, detail), src = ?, at = ? WHERE id = ?").bind(r[5], r[6], r[7], r[8], r[10], t, r[0]).run();
    else await env.DB.prepare("INSERT OR REPLACE INTO sports_events VALUES (?,?,?,?,?,?,?,?,?,?,?,?)").bind(...r, t).run();
  }
  return rows.length;
}
// K리그1·KBO 는 ESPN 이 없어 3시간마다 공식 유료 점수로(리그당 2크레딧)
export async function oddsJob(env) {
  let n = 0;
  for (const lg of ["k1", "kbo"]) n += await mergeOdds(env, lg, await oddsScores(env, lg, 3));
  return n;
}
// 한글 팀 이름 → 영문 이름 일부 (자주 찾는 팀만, 나머지는 영문으로)
export const TEAMS = {
  토트넘: "tottenham", 맨시티: "manchestercity", 맨체스터시티: "manchestercity", 맨유: "manchesterunited", 맨체스터유나이티드: "manchesterunited",
  리버풀: "liverpool", 아스널: "arsenal", 첼시: "chelsea", 뉴캐슬: "newcastle", 울버햄튼: "wolverhampton", 울브스: "wolverhampton",
  아스톤빌라: "astonvilla", 브라이턴: "brighton", 레알마드리드: "realmadrid", 레알: "realmadrid", 바르셀로나: "barcelona", 바르사: "barcelona",
  아틀레티코: "atletico", 파리생제르맹: "parissaint", psg: "parissaint", 파리: "parissaint", 바이에른: "bayern", 뮌헨: "bayern",
  도르트문트: "dortmund", 인터밀란: "inter", ac밀란: "acmilan", 유벤투스: "juventus", 나폴리: "napoli", lafc: "losangelesfc", 로스앤젤레스fc: "losangelesfc",
  // KBO
  lg트윈스: "lgtwins", lg: "lgtwins", 엘지: "lgtwins", 두산: "doosan", 키움: "kiwoom", ssg: "ssglanders", 랜더스: "ssglanders",
  kt: "ktwiz", kt위즈: "ktwiz", nc: "ncdinos", 엔씨: "ncdinos", 롯데: "lottegiants", 삼성라이온즈: "samsunglions", 삼성: "samsunglions",
  한화: "hanwha", 기아: "kiatigers", kia: "kiatigers", 기아타이거즈: "kiatigers",
  // K리그
  울산: "ulsan", 전북: "jeonbuk", 포항: "pohang", fc서울: "fcseoul", 서울fc: "fcseoul", 수원fc: "suwonfc", 대구fc: "daegu", 광주fc: "gwangju",
  인천유나이티드: "incheon", 강원: "gangwon", 대전: "daejeon", 제주: "jeju", 김천: "gimcheon",
  // MLB·NBA
  다저스: "dodgers", 자이언츠: "giants", 샌프란시스코: "sanfrancisco", 파드리스: "padres", 샌디에이고: "sandiego", 양키스: "yankees",
  레드삭스: "redsox", 메츠: "mets", 컵스: "cubs", 브레이브스: "braves", 애틀랜타: "atlanta", 레이커스: "lakers", 워리어스: "warriors", 셀틱스: "celtics",
};

function espnEvents(d, league) {
  return (d.events || []).map(e => {
    const c = e.competitions?.[0] || {}, h = c.competitors?.find(x => x.homeAway === "home"), a = c.competitors?.find(x => x.homeAway === "away");
    const st = e.status?.type || {};
    return ["espn:" + e.id, league, Math.floor(Date.parse(e.date) / 1000), h?.team?.displayName, a?.team?.displayName,
      st.state === "pre" ? null : Number(h?.score ?? null), st.state === "pre" ? null : Number(a?.score ?? null),
      st.state || null, st.shortDetail || null, c.venue?.fullName || null, "ESPN"];
  });
}
function tsdbEvents(d, league) {
  return (d.events || []).map(e => {
    const fin = /FT|Finished|AET|PEN/i.test(e.strStatus || ""), pre = !e.strStatus || /NS|Not Started|TBD/i.test(e.strStatus);
    return ["tsdb:" + e.idEvent, league, Math.floor(Date.parse((e.strTimestamp || e.dateEvent + "T00:00:00") + "Z") / 1000), e.strHomeTeam, e.strAwayTeam,
      e.intHomeScore == null ? null : Number(e.intHomeScore), e.intAwayScore == null ? null : Number(e.intAwayScore),
      fin ? "post" : pre ? "pre" : "in", e.strStatus || null, e.strVenue || null, "TheSportsDB"];
  });
}
async function fetchDay(league, date) {
  const [, , espn, tsdb] = LG[league];
  if (espn) return espnEvents(await j(`https://site.api.espn.com/apis/site/v2/sports/${espn}/scoreboard?dates=${date.replace(/-/g, "")}`, { headers: UA }), league);
  return tsdbEvents(await j(`https://www.thesportsdb.com/api/v1/json/123/eventsday.php?d=${date}&l=${tsdb}`), league);
}
async function putEvents(env, rows) {
  if (!rows.length) return 0;
  const t = now(), st = env.DB.prepare("INSERT OR REPLACE INTO sports_events VALUES (?,?,?,?,?,?,?,?,?,?,?,?)");
  await env.DB.batch(rows.map(r => st.bind(...r, t)));
  return rows.length;
}

// 경기: 실행마다 (오늘·리그 2개) + (리그·날짜 쌍 6개)를 돌아가며. 한 바퀴 = 리그 11 × 날짜 9(그제~6일 뒤)
export async function sportsJob(env) {
  const t = now(), last = await env.DB.prepare("SELECT note FROM runs WHERE job = 'sports'").first();
  let cur = Number(String(last?.note || "").match(/cur=(\d+)/)?.[1] || 0);
  const pairs = [];
  const days = [-2, -1, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10];
  for (let k = 0; k < 2; k++) pairs.push([LEAGUES[(cur + k) % LEAGUES.length][0], kstDate(t)]);
  for (let k = 0; k < 6; k++) { const i = (cur * 6 + k) % (LEAGUES.length * days.length); pairs.push([LEAGUES[i % LEAGUES.length][0], kstDate(t, days[Math.floor(i / LEAGUES.length)])]); }
  let n = 0;
  for (const [lg, date] of pairs) n += await putEvents(env, await fetchDay(lg, date).catch(() => []));
  sportsJob.note = `cur=${cur + 1}`;
  return n;
}

// 순위: 실행마다 리그 3개씩
export async function standingsJob(env) {
  const t = now(), last = await env.DB.prepare("SELECT note FROM runs WHERE job = 'standings'").first();
  const cur = Number(String(last?.note || "").match(/cur=(\d+)/)?.[1] || 0), rows = [], errs = [];
  for (let k = 0; k < 3; k++) {
    const [key, , espn, tsdb] = LEAGUES[(cur * 3 + k) % LEAGUES.length];
    try {
      if (espn) {
        const d = await j(`https://site.api.espn.com/apis/v2/sports/${espn}/standings`, { headers: UA });
        const groups = d.children || [d];
        for (const g of groups) (g.standings?.entries || []).forEach((e, idx) => {
          const s = Object.fromEntries((e.stats || []).map(x => [x.name, x.displayValue ?? x.value]));
          rows.push([groups.length > 1 ? `${key}:${g.abbreviation || g.name}` : key, Number(s.rank || s.playoffSeed || 0) || idx + 1, e.team?.displayName,
            Number(s.gamesPlayed || 0), Number(s.wins || 0), Number(s.ties || 0), Number(s.losses || 0),
            Number(s.points ?? s.wins ?? 0), String(s.pointDifferential ?? s.gamesBehind ?? s.winPercent ?? ""), "ESPN", t]);
        });
      } else {
        const season = (await j(`https://www.thesportsdb.com/api/v1/json/123/lookupleague.php?id=${tsdb}`)).leagues?.[0]?.strCurrentSeason;
        for (const e of (await j(`https://www.thesportsdb.com/api/v1/json/123/lookuptable.php?l=${tsdb}&s=${season}`)).table || [])
          rows.push([key, Number(e.intRank), e.strTeam, Number(e.intPlayed), Number(e.intWin), Number(e.intDraw), Number(e.intLoss), Number(e.intPoints), String(e.intGoalDifference ?? ""), "TheSportsDB(상위 5팀만)", t]);
      }
    } catch (e) { errs.push(key + ":" + String(e.message || e).slice(0, 60)); }
  }
  if (rows.length) {
    const st = env.DB.prepare("INSERT INTO sports_table VALUES (?,?,?,?,?,?,?,?,?,?,?)");
    await env.DB.batch(rows.map(r => st.bind(...r)));
  }
  standingsJob.note = `cur=${cur + 1}` + (errs.length ? " " + errs.join(" ") : "");
  return rows.length;
}

export async function holidaysJob(env) {
  const y = Number(kstDate(now()).slice(0, 4)), t = now(), rows = [];
  for (const yr of [y, y + 1]) for (const h of await j(`https://date.nager.at/api/v3/PublicHolidays/${yr}/KR`)) rows.push([h.date, h.localName || h.name, "Nager.Date", t]);
  const st = env.DB.prepare("INSERT OR REPLACE INTO holidays VALUES (?,?,?,?)");
  await env.DB.batch(rows.map(r => st.bind(...r)));
  return rows.length;
}

// ───────── 조회 ─────────
function findLeagues(q) {
  const n = norm(q);
  return LEAGUES.filter(([key, ko, , , ...al]) => [key, ko, ...al].some(k => { const m = norm(k); return m && (n.includes(m) || m === n); })).map(l => l[0]);
}
function findTeam(q) {
  const n = norm(q); if (!n) return null;
  const hit = Object.keys(TEAMS).sort((a, b) => b.length - a.length).find(k => n.includes(norm(k)));
  return hit ? TEAMS[hit] : n.length >= 3 && /^[a-z0-9]+$/.test(n) ? n : null;
}
const evRow = r => ({ league: LG[r.league]?.[1] || r.league, start: r.start_at, home: r.home, away: r.away, hs: r.hs, as: r.as_, state: r.state, detail: r.detail, venue: r.venue, src: r.src, at: r.at });

export async function qSports(env, p) {
  const q = p.get("query") || "", lgs = findLeagues(q), team = findTeam(q.replace(/(오늘|내일|어제|다음|경기|결과|일정|순위|점수|언제|몇|대|vs)/g, " "));
  const want = p.get("want") || (/순위|랭킹|몇 ?위/.test(q) ? "table" : "games");
  const t = now();
  if (want === "table") {
    const keys = lgs.length ? lgs : ["epl", "k1", "kbo"];
    const rows = [];
    for (const k of keys.slice(0, 2)) {
      const last = await env.DB.prepare("SELECT MAX(at) m FROM sports_table WHERE league = ? OR league LIKE ?").bind(k, k + ":%").first();
      if (!last?.m) continue;
      const r = (await env.DB.prepare("SELECT * FROM sports_table WHERE (league = ? OR league LIKE ?) AND at = ? ORDER BY league, rank LIMIT 30").bind(k, k + ":%", last.m).all()).results;
      rows.push(...r.map(x => ({ ...x, league: LG[k][1] + (x.league.includes(":") ? " " + x.league.split(":")[1] : "") })));
    }
    return { want, rows, leagues: LEAGUES.map(l => l[1]) };
  }
  // 경기: 팀이면 그 팀 경기 지난 3·다음 3, 리그면 오늘 앞뒤
  let sql = "SELECT * FROM sports_events WHERE start_at BETWEEN ? AND ?", args = [t - 4 * D, t + 8 * D];
  if (lgs.length) { sql += ` AND league IN (${lgs.map(() => "?").join(",")})`; args.push(...lgs); }
  let rows = (await env.DB.prepare(sql + " ORDER BY start_at").bind(...args).all()).results;
  if (team) rows = rows.filter(r => norm(r.home).includes(team) || norm(r.away).includes(team));
  // 지금 하는 경기가 있으면 바로 새로 받아 온다(2분 넘었으면)
  const live = rows.filter(r => r.start_at <= t && r.start_at > t - 4 * 3600 && r.state !== "post" && t - r.at > 120);
  if (live.length) {
    const fresh = [];
    let viaOdds = false;
    for (const lg of [...new Set(live.map(r => r.league))].slice(0, 3)) {
      const o = await oddsScores(env, lg, 0);   // 공식 유료 실시간 점수(1크레딧), 안 되면 ESPN
      if (o) { await mergeOdds(env, lg, o); viaOdds = true; }
      else fresh.push(...await fetchDay(lg, kstDate(live[0].start_at)).catch(() => []));
    }
    if (fresh.length) await putEvents(env, fresh);
    if (fresh.length || viaOdds) {
      const ids = rows.map(r => r.id), upd = (await env.DB.prepare(`SELECT * FROM sports_events WHERE id IN (${ids.map(() => "?").join(",")})`).bind(...ids).all()).results;
      const by = Object.fromEntries(upd.map(u => [u.id, u])); rows = rows.map(r => by[r.id] || r);
    }
  }
  if (team) { const past = rows.filter(r => r.start_at <= t).slice(-3), next = rows.filter(r => r.start_at > t).slice(0, 3); rows = [...past, ...next]; }
  else { rows = rows.filter(r => Math.abs(r.start_at - t) < 1.5 * D).slice(0, 20); }
  return { want, team, rows: rows.map(evRow), leagues: LEAGUES.map(l => l[1]), note: "KBL·V리그는 아직 모으지 않음" };
}

export async function qHolidays(env, p) {
  const from = p.get("from") || kstDate(now());
  const rows = (await env.DB.prepare("SELECT * FROM holidays WHERE date >= ? ORDER BY date LIMIT ?").bind(from, Number(p.get("limit") || 8)).all()).results;
  return { rows };
}

// 종목 찾기: 모아 둔 목록에 없으면 네이버 자동완성으로 코드 → 야후 기호, tracked 에 넣어 2주 동안 함께 모은다
export async function resolveSymbol(env, query) {
  const q = query.trim(); if (q.length < 2) return null;
  const known = await env.DB.prepare("SELECT symbol, name, kind FROM tracked WHERE name = ? OR symbol = ?").bind(q, q.toUpperCase()).first();
  if (known) { await env.DB.prepare("UPDATE tracked SET last_q = ? WHERE symbol = ?").bind(now(), known.symbol).run(); return known; }
  const d = await j(`https://ac.stock.naver.com/ac?q=${encodeURIComponent(q)}&target=stock,index`, { headers: UA }).catch(() => null);
  const it = d?.items?.[0]; if (!it) return null;
  let symbol;
  if (it.nationCode === "KOR") symbol = it.code + (it.typeCode === "KOSDAQ" ? ".KQ" : ".KS");
  else symbol = String(it.reutersCode || it.code).replace(/\.(O|N|K|A)$/, "");
  const row = { symbol, name: it.name, kind: "stock" };
  // 조회로 늘어나는 목록에 상한(밖에서 넣는 길이 아니라 서버가 공개 시세를 받아 오는 목록)
  const cnt = await env.DB.prepare("SELECT COUNT(*) c FROM tracked").first();
  if ((cnt?.c || 0) >= 300) return row;
  await env.DB.prepare("INSERT OR REPLACE INTO tracked VALUES (?,?,?,?)").bind(symbol, it.name, "stock", now()).run();
  return row;
}

// 비행기 위치: OpenSky(저장 안 함, 1분 캐시). 편명(KE123) → 호출부호(KAL123)
const ICAO = { KE: "KAL", OZ: "AAR", "7C": "JJA", LJ: "JNA", TW: "TWB", BX: "ABL", ZE: "ESR", RS: "ASV", YP: "APZ", RF: "EOK",
  JL: "JAL", NH: "ANA", CX: "CPA", SQ: "SIA", TG: "THA", VN: "HVN", CI: "CAL", BR: "EVA", MU: "CES", CA: "CCA", CZ: "CSN", UA: "UAL", DL: "DAL", AA: "AAL" };
let skyCache = { at: 0, states: [] };
export async function qPlane(env, p) {
  const f = String(p.get("flight") || "").toUpperCase().replace(/\s/g, "");
  const m = f.match(/^([A-Z0-9]{2})(\d{1,4})$/) || f.match(/^([A-Z]{3})(\d{1,4})$/);
  if (!m) return { rows: [], note: "편명을 KE123 처럼 주세요" };
  const call = (ICAO[m[1]] || m[1]) + m[2];
  if (Date.now() - skyCache.at > 60000) {
    const d = await j("https://opensky-network.org/api/states/all?lamin=20&lomin=100&lamax=50&lomax=150", {}, 20000).catch(() => null);
    if (d?.states) skyCache = { at: Date.now(), states: d.states };
  }
  const s = skyCache.states.find(x => String(x[1] || "").trim() === call);
  if (!s) return { rows: [], call, note: "동아시아 하늘에서 지금 안 보임(이륙 전·착륙 뒤·범위 밖). 출발·도착 시각은 공항 운항 정보가 필요(키 신청 대기)" };
  return { rows: [{ flight: f, call, lat: s[6], lon: s[5], alt_m: s[7] ?? s[13], speed_kmh: s[9] != null ? Math.round(s[9] * 3.6) : null,
    on_ground: s[8], heading: s[10], country: s[2], src: "opensky-network", at: s[3] || now(),
    map: `https://www.google.com/maps?q=${s[6]},${s[5]}` }] };
}
