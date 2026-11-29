// Fastify 대체품(필요한 만큼만). Fastify 는 코드 생성(new Function)을 써서 Cloudflare Worker 에서 못 돈다.
// 원본 k-skill-proxy 의 server.js 가 쓰는 것: get/post, decorate, addHook(onRequest·onResponse·onSend), setErrorHandler, inject,
// request.{query,params,headers,body,url,ip,log,routeOptions.url}, reply.{code,status,header,headers,type,send,statusCode,getHeader}.
"use strict";

function compile(path) {
  const names = [];
  const re = new RegExp("^" + path.replace(/[.*+?^${}()|[\]\\]/g, "\\$&").replace(/:([A-Za-z0-9_]+)/g, (_, n) => { names.push(n); return "([^/]+)"; }) + "/?$");
  return { re, names };
}

function makeReply() {
  const r = {
    statusCode: 200, sent: false, payload: undefined, _headers: {},
    code(n) { r.statusCode = n; return r; }, status(n) { r.statusCode = n; return r; },
    header(k, v) { r._headers[String(k).toLowerCase()] = v; return r; },
    headers(o) { for (const [k, v] of Object.entries(o || {})) r.header(k, v); return r; },
    getHeader(k) { return r._headers[String(k).toLowerCase()]; }, hasHeader(k) { return String(k).toLowerCase() in r._headers; },
    removeHeader(k) { delete r._headers[String(k).toLowerCase()]; return r; },
    type(t) { return r.header("content-type", t); },
    send(p) { r.payload = p; r.sent = true; return r; },
    redirect(a, b) { const [c, u] = typeof a === "number" ? [a, b] : [302, a]; r.statusCode = c; r.header("location", u); return r.send(""); },
  };
  return r;
}

function serialize(reply, payload) {
  if (payload == null) return "";
  if (typeof payload === "string") { if (!reply.hasHeader("content-type")) reply.type("text/plain; charset=utf-8"); return payload; }
  if (payload instanceof Uint8Array) { if (!reply.hasHeader("content-type")) reply.type("application/octet-stream"); return payload; }
  if (!reply.hasHeader("content-type")) reply.type("application/json; charset=utf-8");
  return JSON.stringify(payload);
}

function Fastify(opts = {}) {
  const routes = [];
  const hooks = { onRequest: [], onResponse: [], onSend: [], preHandler: [] };
  let errorHandler = null;
  const parseQuery = (opts.routerOptions && opts.routerOptions.querystringParser) || ((q) => Object.fromEntries(new URLSearchParams(q)));
  const quiet = { info() {}, debug() {}, trace() {}, warn() {}, error() {}, fatal() {}, child() { return quiet; } };
  const log = opts.loggerInstance || quiet;
  const add = (method) => (path, a, b) => { const handler = typeof a === "function" ? a : b; routes.push({ method, path, handler, ...compile(path) }); return app; };

  const app = {
    log,
    decorate(k, v) { app[k] = v; return app; },
    addHook(name, fn) { (hooks[name] || (hooks[name] = [])).push(fn); return app; },
    setErrorHandler(fn) { errorHandler = fn; return app; },
    setNotFoundHandler() { return app; },
    register() { return app; },
    get: add("GET"), post: add("POST"), put: add("PUT"), delete: add("DELETE"), head: add("HEAD"),
    async ready() { return app; }, async close() {},
    async listen() { throw new Error("listen 은 Worker 에서 쓰지 않는다"); },

    async inject({ method = "GET", url, headers = {}, payload, remoteAddress = "127.0.0.1" }) {
      const m = String(method).toUpperCase();
      const qi = url.indexOf("?"); const pathname = qi < 0 ? url : url.slice(0, qi); const rawQuery = qi < 0 ? "" : url.slice(qi + 1);
      const reply = makeReply();
      const h = {}; for (const [k, v] of Object.entries(headers)) h[String(k).toLowerCase()] = v;
      const request = { method: m, url, headers: h, query: {}, params: {}, body: undefined, ip: remoteAddress, ips: [remoteAddress], hostname: h.host || "", log, id: Math.random().toString(36).slice(2), routeOptions: {} };
      let out;
      try {
        request.query = parseQuery(rawQuery) || {};
        let route = null;
        for (const r of routes) {
          if (r.method !== m && !(m === "HEAD" && r.method === "GET")) continue;
          const hit = r.re.exec(pathname); if (!hit) continue;
          route = r; r.names.forEach((n, i) => { request.params[n] = decodeURIComponent(hit[i + 1]); }); break;
        }
        if (route) request.routeOptions = { url: route.path, method: route.method };
        if (payload != null && payload.length) {
          const text = typeof payload === "string" ? payload : new TextDecoder().decode(payload);
          const ct = String(h["content-type"] || "");
          if (ct.includes("json")) { try { request.body = JSON.parse(text); } catch (_) { const e = new Error("Body is not valid JSON"); e.statusCode = 400; throw e; } }
          else if (ct.includes("x-www-form-urlencoded")) request.body = Object.fromEntries(new URLSearchParams(text));
          else request.body = text;
        }
        for (const fn of hooks.onRequest) { await fn(request, reply); if (reply.sent) break; }
        if (!reply.sent) {
          if (!route) reply.code(404).send({ message: `Route ${m}:${pathname} not found`, error: "Not Found", statusCode: 404 });
          else {
            for (const fn of hooks.preHandler) { await fn(request, reply); if (reply.sent) break; }
            if (!reply.sent) { const ret = await route.handler(request, reply); if (!reply.sent && ret !== reply) reply.send(ret); }
          }
        }
      } catch (error) {
        reply.sent = false; reply.payload = undefined;
        try {
          if (errorHandler) { const ret = await errorHandler(error, request, reply); if (!reply.sent && ret !== undefined && ret !== reply) reply.send(ret); }
          if (!reply.sent) { const sc = error && error.statusCode >= 400 ? error.statusCode : 500; reply.code(sc).send({ statusCode: sc, error: sc === 500 ? "Internal Server Error" : "Error", message: String((error && error.message) || error) }); }
        } catch (e2) { reply.code(500).send({ statusCode: 500, error: "Internal Server Error", message: String((e2 && e2.message) || e2) }); }
      }
      out = serialize(reply, reply.payload);
      for (const fn of hooks.onSend) { const next = await fn(request, reply, out); if (next !== undefined) out = next; }
      const raw = typeof out === "string" ? new TextEncoder().encode(out) : out;
      for (const fn of hooks.onResponse) { try { await fn(request, reply); } catch (_) {} }
      return { statusCode: reply.statusCode, headers: reply._headers, rawPayload: m === "HEAD" ? new Uint8Array() : raw, get body() { return new TextDecoder().decode(raw); }, json() { return JSON.parse(new TextDecoder().decode(raw)); } };
    },
  };
  return app;
}

Fastify.LogController = class LogController { constructor(o) { Object.assign(this, o || {}); } };
Fastify.fastify = Fastify; Fastify.default = Fastify;
module.exports = Fastify;
