#!/usr/bin/env python3
"""두 폰 미니앱 e2e(개발용 빌드 + test_hook): 보내기 → 받기 전에는 목록에 없음 → [받기] → 함께 쓰는 값 양쪽 왕복 → 새 판 보내기 → 뒷정리.
   python3 tests/miniapp_e2e.py   (친구가 아니면 시험 통로로 먼저 친구를 맺는다)"""
import subprocess, json, html, time, sys, datetime
T, M = "DEVICE_SERIAL", "DEVICE_SERIAL_2"
PKG = "com.kekestudio.kimchi/.MainActivity"
def sh(d, *a): return subprocess.run(["adb", "-s", d, *a], capture_output=True, text=True).stdout
def q(s): return "'" + s.replace("'", "") + "'"
def am(d, extra): sh(d, "shell", f"am start -n {PKG} {extra}")
def xml(d, f): return sh(d, "shell", "run-as", "com.kekestudio.kimchi", "cat", f"shared_prefs/{f}.xml")
def pref(d, f, key):
    x = xml(d, f); i = x.find(f'name="{key}">')
    if i < 0: return None
    try: return json.loads(html.unescape(x[i + len(key) + 8:x.index("</string>", i)]))
    except Exception: return None
def ftest(d, obj, wait=25):
    obj = dict(obj, id=str(time.time())); am(d, f"--es ftest {q(json.dumps(obj, ensure_ascii=False))}")
    t0 = time.time()
    while time.time() - t0 < wait:
        time.sleep(1.5); o = pref(d, "kimchi_prefs", "ftest_out")
        if o and o.get("id") == obj["id"]: return o.get("out", "")
    return None
def apps(d): return pref(d, "kimchi_miniapps", "apps") or []
def app(d, name, pending=False): return next((a for a in apps(d) if name in a.get("name", "") and bool(a.get("pending")) == pending), None)
def shared(d, a): return sh(d, "shell", "run-as", "com.kekestudio.kimchi", "cat", f"files/miniapps/{a['id']}.shared") if a else ""
def code(d, a): return sh(d, "shell", "run-as", "com.kekestudio.kimchi", "cat", f"files/miniapps/{a['id']}.html") if a else ""
def until(check, poll=(), secs=60):
    t0 = time.time()
    while time.time() - t0 < secs:
        v = check()
        if v: return v
        for d in poll: ftest(d, {"do": "poll"}, wait=12)
        time.sleep(1.5)
    return None
issues = []
def want(ok, what):
    print(("  ok   " if ok else "  FAIL ") + what); 
    if not ok: issues.append(what)

st = datetime.datetime.now().strftime("%H%M%S"); NAME = f"시험장보기{st}"
PAGE = "<!doctype html><html><body><div id=l></div><script>var s=JSON.parse(KimchiApp.loadShared()||'[]');function d(){document.getElementById('l').textContent=s.join(',')}window.onKimchiShared=function(v){s=JSON.parse(v);d()};d()</script></body></html>"

for d in (T, M): am(d, ""); 
time.sleep(4)
ids = {d: (ftest(d, {"do": "friend_ids"}) or "|") for d in (T, M)}
tid, mid = ids[T].split("|")[1], ids[M].split("|")[1]
print("ids", tid[:8], mid[:8])
if mid not in ids[T].split("|")[0].split(",") or tid not in ids[M].split("|")[0].split(","):
    c = ftest(T, {"do": "friend_invite"}); print("친구 맺기: 초대 코드 받음", bool(c))
    r = ftest(M, {"do": "friend_accept", "code": c}); print("  수락", (r or "")[:8])
    ftest(T, {"do": "poll"}); ids = {d: (ftest(d, {"do": "friend_ids"}) or "|") for d in (T, M)}
want(mid in ids[T] and tid in ids[M], "두 폰이 서로 친구")
if issues: sys.exit(1)

print("1. 만들기·보내기")
want("만듦" in (ftest(T, {"do": "miniapp_make", "name": NAME, "emoji": "🛒", "desc": "두 폰 시험", "html": PAGE}) or ""), "시험폰에서 만들기")
ftest(T, {"do": "miniapp_set_shared", "name": NAME, "data": json.dumps(["우유"], ensure_ascii=False)})
out = ftest(T, {"do": "miniapp_share", "name": NAME, "who": mid}) or ""; want("보냄" in out, f"보내기: {out[:40]}")
p = until(lambda: app(M, NAME, pending=True), poll=(M,), secs=60); want(bool(p), "메인폰에 도착(받아 두기)")
want(app(M, NAME) is None, "받기 전에는 메인폰 목록에 없음")
log = pref(M, "kimchi_prefs", f"flog_{tid}") or []
print("2. 받기")
if p:
    r = ftest(M, {"do": "miniapp_accept", "who": tid, "pid": p["id"]}) or ""; want(NAME in r, f"[받기] 결과: {r}")
    a = app(M, NAME); want(bool(a) and a.get("with") == [tid], "메인폰 목록에 생기고 보낸 친구와 함께 쓰는 중")
    want(len(code(M, a)) > 100 and code(M, a) == code(T, app(T, NAME)), "받은 코드가 보낸 것과 같음")   # adb 로 넘길 때 따옴표가 빠지므로 PAGE 가 아니라 시험폰에 저장된 것과 견준다
    want(until(lambda: "우유" in shared(M, app(M, NAME)), poll=(T, M), secs=60) is not None, "받자마자 지금 함께 쓰는 값(우유)이 옴")
    print("3. 함께 쓰는 값 왕복")
    ftest(M, {"do": "miniapp_set_shared", "name": NAME, "data": json.dumps(["우유", "두부"], ensure_ascii=False)})
    want(until(lambda: "두부" in shared(T, app(T, NAME)), poll=(T,), secs=60) is not None, "메인폰이 바꾼 값이 시험폰에 옴")
    ftest(T, {"do": "miniapp_set_shared", "name": NAME, "data": json.dumps(["두부", "계란"], ensure_ascii=False)})
    want(until(lambda: "계란" in shared(M, app(M, NAME)) and "우유" not in shared(M, app(M, NAME)), poll=(M,), secs=60) is not None, "시험폰이 바꾼 값이 메인폰에 옴")
    print("4. 새 판 보내기")
    ftest(T, {"do": "miniapp_make", "name": NAME, "emoji": "🛒", "desc": "두 폰 시험", "html": PAGE.replace("<div id=l>", "<h3>v2</h3><div id=l>")})
    ftest(T, {"do": "miniapp_share", "name": NAME, "who": mid})
    p2 = until(lambda: app(M, NAME, pending=True), poll=(M,), secs=60); want(bool(p2), "새 판이 받아 두기로 도착")
    want("v2" not in code(M, app(M, NAME)), "[받기] 전에는 코드가 안 바뀜")
    if p2:
        ftest(M, {"do": "miniapp_accept", "who": tid, "pid": p2["id"]})
        want("v2" in code(M, app(M, NAME)) and len([x for x in apps(M) if NAME in x.get("name", "")]) == 1, "[받기] 뒤 코드만 바뀌고 앱은 하나")
        want("계란" in shared(M, app(M, NAME)), "새 판을 받아도 함께 쓰는 값은 그대로")
print("5. 뒷정리")
for d in (T, M): ftest(d, {"do": "miniapp_delete", "name": NAME})
want(all(not [x for x in apps(d) if NAME in x.get("name", "")] for d in (T, M)), "두 폰에서 시험 앱 지움")
print("PASS" if not issues else "FAIL: " + "; ".join(issues)); sys.exit(1 if issues else 0)
