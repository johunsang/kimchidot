// 한국형 스킬 중계 서버. 원본 k-skill-proxy(Fastify)를 고치지 않고 그대로 불러, 요청을 inject 로 넘긴다.
// 키가 없는 경로는 원본이 알아서 503(설정 안 됨)을 돌려준다.
import server from "../vendor/packages/k-skill-proxy/src/server.js";

const quiet = { info() {}, debug() {}, trace() {}, warn: (...a) => console.warn(...a), error: (...a) => console.error(...a), fatal: (...a) => console.error(...a), child() { return quiet; }, level: "warn" };
let app = null;

async function build(env) {
  const e = {};
  for (const [k, v] of Object.entries(env)) if (typeof v === "string") e[k] = v;
  const a = server.buildServer({ env: e, loggerInstance: quiet });
  await a.ready();
  return a;
}

// 앱 서명 확인: 데이터 서버(kimchi/data)와 같은 방식·같은 APP_KEY.
//   X-Kimchi-Ts(±120초) · X-Kimchi-Nonce · X-Kimchi-Dev · X-Kimchi-Sig = hex(HMAC-SHA256(APP_KEY, "v2\n" + ts + "\n" + nonce + "\n" + dev + "\n" + 경로?쿼리))
async function hmac(key, msg) {
  const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(key), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return [...new Uint8Array(await crypto.subtle.sign("HMAC", k, new TextEncoder().encode(msg)))].map((b) => b.toString(16).padStart(2, "0")).join("");
}
function same(a, b) { if (a.length !== b.length) return false; let x = 0; for (let i = 0; i < a.length; i++) x |= a.charCodeAt(i) ^ b.charCodeAt(i); return x === 0; }
export async function authed(req, env, url, nowSec = Math.floor(Date.now() / 1000)) {
  const ts = req.headers.get("x-kimchi-ts") || "", sig = (req.headers.get("x-kimchi-sig") || "").toLowerCase();
  const nonce = req.headers.get("x-kimchi-nonce") || "", dev = req.headers.get("x-kimchi-dev") || "";
  if (!env.APP_KEY || !/^\d{10}$/.test(ts) || Math.abs(nowSec - Number(ts)) > 120) return null;
  if (!/^[0-9a-f]{16,64}$/.test(nonce) || !/^[A-Za-z0-9_-]{8,64}$/.test(dev) || !/^[0-9a-f]{64}$/.test(sig)) return null;
  if (!same(sig, await hmac(env.APP_KEY, `v2\n${ts}\n${nonce}\n${dev}\n${url.pathname}${url.search}`))) return null;
  return dev;
}
const deny = (status, error) => new Response(JSON.stringify({ error }), { status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" } });

export default {
  async fetch(req, env) {
    try {
      const u = new URL(req.url);
      if (u.pathname !== "/health" && u.pathname !== "/privacy" && env.DEV_OPEN !== "1") {
        const dev = await authed(req, env, u);
        if (!dev) return deny(401, "unauthorized");
        if (env.LIMIT_DEV && !(await env.LIMIT_DEV.limit({ key: dev })).success) return deny(429, "too_many_requests");
        if (env.LIMIT_IP && !(await env.LIMIT_IP.limit({ key: req.headers.get("cf-connecting-ip") || "x" })).success) return deny(429, "too_many_requests");
      }
      if (!app) app = await build(env);
      const headers = {};
      for (const [k, v] of req.headers) headers[k] = v;
      const body = req.method === "GET" || req.method === "HEAD" ? undefined : Buffer.from(await req.arrayBuffer());
      const r = await app.inject({ method: req.method, url: u.pathname + u.search, headers, payload: body, remoteAddress: req.headers.get("cf-connecting-ip") || "127.0.0.1" });
      const h = new Headers();
      for (const [k, v] of Object.entries(r.headers)) { if (v == null || k === "content-length" || k === "connection") continue; h.set(k, Array.isArray(v) ? v.join(", ") : String(v)); }
      return new Response(r.rawPayload, { status: r.statusCode, headers: h });
    } catch (err) {
      console.error(err);
      return new Response(JSON.stringify({ error: "server_error", message: String(err && err.message || err).slice(0, 200) }), { status: 500, headers: { "content-type": "application/json; charset=utf-8" } });
    }
  },
};
