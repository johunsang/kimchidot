// 서명(v2) 붙여 조회: node test/q.mjs <base> /q/fx?cur=USD   (APP_KEY 는 .dev.vars 또는 환경변수)
// DNS 가 안 되는 맥에서는 RESOLVE=104.21.89.137 로 data.gimchi.app 을 그 IP 로 붙는다(curl --resolve 와 같음)
import { readFileSync } from "node:fs";
import { createHmac, randomBytes } from "node:crypto";
const [base, path] = process.argv.slice(2);
const key = process.env.APP_KEY || readFileSync(new URL("../.dev.vars", import.meta.url), "utf8").match(/APP_KEY=(\S+)/)[1];
const u = new URL(path, base), ts = String(Math.floor(Date.now() / 1000)), nonce = randomBytes(16).toString("hex"), dev = process.env.DEV || "test-mac-0001";
const sig = createHmac("sha256", key).update(`v2\n${ts}\n${nonce}\n${dev}\n${u.pathname}${u.search}`).digest("hex");
const r = await fetch(u, { headers: { "x-kimchi-ts": ts, "x-kimchi-nonce": nonce, "x-kimchi-dev": dev, "x-kimchi-sig": sig } });
const t = await r.text();
console.log(r.status, t.slice(0, Number(process.env.MAX || 1500)));
if (process.env.REPLAY) { const r2 = await fetch(u, { headers: { "x-kimchi-ts": ts, "x-kimchi-nonce": nonce, "x-kimchi-dev": dev, "x-kimchi-sig": sig } }); console.log("replay", r2.status, await r2.text()); }
