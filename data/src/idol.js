// 아이돌·가수 조회(/q/idol). 앱은 가수 이름(공개 검색어)만 보낸다. D1 에 쌓지 않고 edge cache 만 쓴다
// (네이버 검색 결과 DB화 제한, Spotify 메타데이터 캐시 제한 — 그때그때 조회).
//   what=news     네이버 뉴스 검색(NAVER_CLIENT_ID/SECRET) 최신 20건, 30분
//   what=albums   Spotify(SPOTIFY_CLIENT_ID/SECRET 있으면) → 없으면 iTunes Search(키 없음), 6시간
//   what=concerts KOPIS 공연목록(KOPIS_KEY 있으면, 대중음악·앞으로 120일), 6시간
//   what=shows    음악방송 라인업 기사(네이버 뉴스, 방송별 최신 10건, 7일 안), 3시간
const H = 3600;
const KST = 9 * H * 1000;
const day = ms => new Date(ms + KST).toISOString().slice(0, 10);
const nowS = () => Math.floor(Date.now() / 1000);
const strip = s => String(s || "").replace(/<[^>]+>/g, "").replace(/&quot;/g, "\"").replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&#39;|&apos;/g, "'").trim();

async function cached(key, ttl, make) {
  const ck = new Request("https://cache.kimchi-data/idol/" + key), cache = caches.default;
  const hit = await cache.match(ck); if (hit) return hit.json();
  const out = await make();
  if (out && !out.fail) await cache.put(ck, new Response(JSON.stringify(out), { headers: { "cache-control": `public, max-age=${ttl}` } }));
  if (out?.fail) delete out.fail;
  return out;
}

async function naverNews(env, query, display = 20) {
  if (!env.NAVER_CLIENT_ID) return null;
  const r = await fetch(`https://openapi.naver.com/v1/search/news.json?query=${encodeURIComponent(query)}&display=${display}&sort=date`, {
    headers: { "X-Naver-Client-Id": env.NAVER_CLIENT_ID, "X-Naver-Client-Secret": env.NAVER_CLIENT_SECRET }, signal: AbortSignal.timeout(10000) }).catch(() => null);
  if (!r?.ok) return null;
  const d = await r.json().catch(() => null);
  return (d?.items || []).map(i => ({ title: strip(i.title), desc: strip(i.description).slice(0, 200), link: i.originallink || i.link,
    date: day(Date.parse(i.pubDate) || Date.now()), src: "네이버 뉴스", at: nowS() }));
}

async function spotifyToken(env) {
  return cached("sp-token", 50 * 60, async () => {
    const r = await fetch("https://accounts.spotify.com/api/token", { method: "POST",
      headers: { "content-type": "application/x-www-form-urlencoded", authorization: "Basic " + btoa(env.SPOTIFY_CLIENT_ID + ":" + env.SPOTIFY_CLIENT_SECRET) },
      body: "grant_type=client_credentials", signal: AbortSignal.timeout(8000) }).catch(() => null);
    const d = r?.ok ? await r.json().catch(() => null) : null;
    return d?.access_token ? { t: d.access_token } : { fail: 1 };
  }).then(o => o?.t);
}

async function spotifyAlbums(env, name) {
  const t = await spotifyToken(env); if (!t) return null;
  const h = { authorization: "Bearer " + t };
  const s = await fetch(`https://api.spotify.com/v1/search?type=artist&limit=5&market=KR&q=${encodeURIComponent(name)}`, { headers: h, signal: AbortSignal.timeout(8000) }).then(r => r.ok ? r.json() : null).catch(() => null);
  const n = name.toLowerCase().replace(/\s+/g, "");
  const a = (s?.artists?.items || []).find(x => x.name.toLowerCase().replace(/\s+/g, "") === n) || s?.artists?.items?.[0];
  if (!a) return [];
  const al = await fetch(`https://api.spotify.com/v1/artists/${a.id}/albums?include_groups=album,single&market=KR&limit=20`, { headers: h, signal: AbortSignal.timeout(8000) }).then(r => r.ok ? r.json() : null).catch(() => null);
  return (al?.items || []).map(x => ({ title: x.name, date: (x.release_date || "").slice(0, 10), image: x.images?.[0]?.url || "", link: x.external_urls?.spotify || "",
    kind: x.album_type, src: "Spotify", at: nowS() }));
}

async function itunesAlbums(name, ko) {
  const r = await fetch(`https://itunes.apple.com/search?term=${encodeURIComponent(name)}&entity=album&limit=60`, { signal: AbortSignal.timeout(10000) }).catch(() => null);
  const d = r?.ok ? await r.json().catch(() => null) : null;
  const k = s => String(s || "").toLowerCase().replace(/\s+/g, "");
  return (d?.results || []).filter(x => [k(name), k(ko)].includes(k(x.artistName)) || k(x.artistName).startsWith(k(name) + "&"))
    .map(x => ({ title: x.collectionName, date: (x.releaseDate || "").slice(0, 10), image: (x.artworkUrl100 || "").replace("100x100bb", "600x600bb"),
      link: (x.collectionViewUrl || "").split("?")[0], kind: x.collectionType, src: "iTunes", at: nowS() }));
}

async function kopis(env, name) {
  if (!env.KOPIS_KEY) return { rows: [], note: "no key" };
  const ymd = ms => day(ms).replace(/-/g, "");
  const u = `http://www.kopis.or.kr/openApi/restful/pblprfr?service=${encodeURIComponent(env.KOPIS_KEY)}&stdate=${ymd(Date.now())}&eddate=${ymd(Date.now() + 120 * 24 * H * 1000)}&cpage=1&rows=20&shcate=CCCD&shprfnm=${encodeURIComponent(name)}`;
  const r = await fetch(u, { signal: AbortSignal.timeout(10000) }).catch(() => null);
  if (!r?.ok) return { rows: [], note: "upstream", fail: 1 };
  const x = await r.text();
  const tag = (s, t) => (s.match(new RegExp(`<${t}>([\\s\\S]*?)</${t}>`)) || [])[1] || "";
  const rows = [...x.matchAll(/<db>([\s\S]*?)<\/db>/g)].map(m => m[1]).map(b => ({
    title: strip(tag(b, "prfnm")), from: tag(b, "prfpdfrom").replace(/\./g, "-"), to: tag(b, "prfpdto").replace(/\./g, "-"), place: strip(tag(b, "fcltynm")),
    image: tag(b, "poster").replace(/^http:/, "https:"), state: tag(b, "prfstate"),
    link: `https://www.kopis.or.kr/por/db/pblprfr/pblprfrView.do?menuId=MNU_00020&mt20Id=${tag(b, "mt20id")}`, src: "KOPIS(예술경영지원센터)", at: nowS() }));
  return { rows };
}

const SHOWS = ["뮤직뱅크", "음악중심", "인기가요", "엠카운트다운", "쇼챔피언"];

export async function qIdol(env, p) {
  const what = p.get("what") || "news";
  const name = (p.get("name") || "").trim().slice(0, 40);
  if (!name) return { rows: [], note: "need name" };
  const k = encodeURIComponent(name.toLowerCase());
  if (what === "news") return cached(`news?${k}`, 30 * 60, async () => { const rows = await naverNews(env, name); return rows ? { rows } : { rows: [], note: "upstream", fail: 1 }; });
  if (what === "albums") {
    const ko = (p.get("ko") || "").trim().slice(0, 40);
    return cached(`albums?${k}&${encodeURIComponent(ko)}`, 6 * H, async () => {
      const sp = env.SPOTIFY_CLIENT_ID ? await spotifyAlbums(env, name) : null;
      const rows = sp?.length ? sp : await itunesAlbums(name, ko);
      if (!rows.length) return { rows: [], note: "empty", fail: 1 };   // iTunes 가 Cloudflare 에서 막히면 비어 옴 → 캐시하지 않고 앱이 직접 찾는다
      return { rows: rows.sort((a, b) => (b.date || "").localeCompare(a.date || "")).slice(0, 30) };
    });
  }
  if (what === "concerts") return cached(`concerts?${k}`, 6 * H, () => kopis(env, name));
  if (what === "shows") return cached("shows", 3 * H, async () => {
    const since = day(Date.now() - 7 * 24 * H * 1000);
    const lists = await Promise.all(SHOWS.map(s => naverNews(env, `${s} 라인업`, 10)));
    const rows = lists.flatMap(l => l || []).filter(r => r.date >= since);
    return lists.every(l => l == null) ? { rows: [], note: "upstream", fail: 1 } : { rows };
  });
  return { rows: [], note: "unknown what" };
}
