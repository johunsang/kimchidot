// 김치 외부 크롬 문지기: 열쇠(Bearer 토큰)가 맞는 요청만 로컬 Playwright MCP 로 넘긴다.
// 실행: KIMCHI_MCP_TOKEN=... node mcp-gate.mjs   (8932 → 127.0.0.1:8931)
import http from "node:http";
import crypto from "node:crypto";

const TOKEN = process.env.KIMCHI_MCP_TOKEN || "";
const UP_PORT = Number(process.env.UP_PORT || 8931);
const PORT = Number(process.env.PORT || 8932);
if (TOKEN.length < 32) { console.error("KIMCHI_MCP_TOKEN 이 없어요"); process.exit(1); }

const ok = (h) => {
  const got = Buffer.from(String(h || "").replace(/^Bearer\s+/i, ""));
  const want = Buffer.from(TOKEN);
  return got.length === want.length && crypto.timingSafeEqual(got, want);
};

http.createServer((req, res) => {
  if (!ok(req.headers["authorization"])) {
    res.writeHead(401, { "content-type": "text/plain" }); res.end("unauthorized");
    console.log(new Date().toISOString(), "401", req.method, req.url);
    return;
  }
  const headers = { ...req.headers, host: `localhost:${UP_PORT}` };
  delete headers["authorization"];
  const up = http.request({ host: "127.0.0.1", port: UP_PORT, method: req.method, path: req.url, headers }, (r) => {
    res.writeHead(r.statusCode || 502, r.headers);
    r.pipe(res);
  });
  up.on("error", (e) => { res.writeHead(502); res.end("upstream: " + e.message); });
  req.pipe(up);
  console.log(new Date().toISOString(), "ok", req.method, req.url);
}).listen(PORT, "127.0.0.1", () => console.log(`gate :${PORT} → :${UP_PORT}`));
