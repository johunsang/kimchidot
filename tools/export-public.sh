#!/bin/bash
# 공개 저장소용 깨끗한 사본을 만든다: 마지막 커밋(HEAD)에서 내부 문서·홍보물을 빼고, 키·개인정보가 없는지 검사한다.
# 기록(커밋 내역)은 가져가지 않는다. 실행: tools/export-public.sh [나올 폴더]   (기본 ~/Documents/dev/kimchidot-public)
# 올리는 일(공개 저장소 만들기·push)은 이 스크립트가 하지 않는다.
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="${1:-$HOME/Documents/dev/kimchidot-public}"
[ -e "$OUT/.git" ] && { echo "이미 저장소가 있다: $OUT (지우고 다시 실행)"; exit 1; }
rm -rf "$OUT"; mkdir -p "$OUT"
if [ "${WORKTREE:-0}" = 1 ]; then  # 시험용: 커밋 전 작업 폴더 그대로
  git ls-files -co --exclude-standard -z | while IFS= read -r -d '' f; do [ -f "$f" ] && printf '%s\0' "$f"; done | tar --null -T - -cf - | tar -x -C "$OUT"
else
  git archive HEAD | tar -x -C "$OUT"
fi

# 공개하지 않는 것: 작업 규칙, 홍보물, 스토어 심사 자료, 내부 검토·경쟁 분석 문서
cd "$OUT"
rm -rf CLAUDE.md AGENTS.md promo mac docs/promo docs/store docs/research docs/shots docs/demo docs/qa docs/pc-web
rm -f tools/store_capture.py tools/store_shots.py   # 시험폰 번호가 든 스토어 화면 찍기 도구
# 공개용 README 는 따로 관리한다(tools/public/README.md). 개발 저장소 README 는 내부용
cp tools/public/README.md README.md; rm -rf tools/public
# 전체 부탁 목록은 홈페이지 안내 페이지(site/public/guide/index.html)에서 뽑아 넣는다
python3 - <<'PY'
import re,html
g=open("site/public/guide/index.html").read()
out=[]
for m in re.finditer(r"<details><summary>(.*?)</summary>(.*?)</details>",g,re.S):
    title=html.unescape(re.sub(r"<[^>]+>"," ",m.group(1))); title=re.sub(r"\s+"," ",title).strip()
    items=[]
    for a in re.findall(r"<article>(.*?)</article>",m.group(2),re.S):
        st=re.search(r"<strong>(.*?)</strong>",a,re.S); ask=re.search(r"<p class=\"ask\">(.*?)</p>",a,re.S); desc=re.search(r"<p>(.*?)</p>",a,re.S)
        items.append((st.group(1) if st else "", desc.group(1) if desc else "", ask.group(1) if ask else ""))
    out.append(f"<details><summary><b>{title}</b></summary>\n\n| 부탁 | 하는 일 |\n|---|---|")
    for st,desc,ask in items:
        c=lambda x: html.unescape(re.sub(r"<[^>]+>","",x)).replace("|","/").strip()
        out.append(f"| {c(ask)} | {(c(st)+' '+c(desc)).strip()} |")
    out.append("\n</details>\n")
r=open("README.md").read()
assert "<!-- FEATURES -->" in r and out
open("README.md","w").write(r.replace("<!-- FEATURES -->","\n".join(out)))
PY
# 시험폰 기기 번호는 자리표시로 바꾼다
grep -rIlE 'DEVICE_SERIAL' . | while IFS= read -r f; do LC_ALL=C sed -i '' 's/DEVICE_SERIAL/DEVICE_SERIAL/g' "$f"; done
grep -rIlE 'DEVICE_SERIAL_2' . | while IFS= read -r f; do LC_ALL=C sed -i '' 's/DEVICE_SERIAL_2/DEVICE_SERIAL_2/g' "$f"; done   # 둘째 시험폰
find docs -maxdepth 1 -name '*.md' ! -name 'DATA-SECURITY.md' ! -name 'DATA-SOURCES.md' ! -name 'KOREA-SERVICES.md' ! -name 'TEST-PLAN.md' -delete

# 검사: 키 모양 문자열, 개인 경로·메일, 추적되면 안 되는 파일
bad=0
chk() {  # chk <설명> <정규식>
  local hits; hits=$(grep -rIlE "$2" . 2>/dev/null | grep -vE '^./(kskill-api/vendor/|tools/export-public.sh)' | head -5 || true)
  [ -n "$hits" ] && { echo "걸림: $1"; echo "$hits" | sed 's/^/   /'; bad=1; } || true
}
chk "구글 키"        'AIza[0-9A-Za-z_-]{35}'
chk "sk- 키"         'sk-[A-Za-z0-9_-]{24,}'
chk "깃허브 토큰"    'ghp_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{20,}'
chk "개인 키 파일"   'PRIVATE KEY-----'
chk "JWT"            'eyJhbGciOi[A-Za-z0-9_-]{20,}'
chk "개인 메일"      '@gmail\.com'
chk "시험폰 번호"    'DEVICE_SERIAL|DEVICE_SERIAL_2' 
find . \( -name '*.jks' -o -name '*.keystore' -o -name '.env' -o -name '.dev.vars' -o -name 'local.properties' -o -name '*.p12' -o -name '*.pem' \) | grep . && { echo "걸림: 키 파일"; bad=1; } || true
# 보관 중인 실제 키 값과 대조(값은 출력하지 않는다)
S="$HOME/Documents/dev/_secrets/kimchi"
if [ -d "$S" ]; then
  python3 - "$S" "$OUT" <<'PY' || bad=1
import os,re,sys
sec,out=sys.argv[1],sys.argv[2]
vals=set()
for dp,_,fn in os.walk(sec):
    for f in fn:
        p=os.path.join(dp,f)
        if os.path.getsize(p)>200000: continue
        for t in re.findall(r"[A-Za-z0-9_\-+/=%.]{16,}",open(p,errors="ignore").read()):
            if not re.fullmatch(r"[a-z_.\-/]+",t) and not t.startswith("http"): vals.add(t)
hit=0
for dp,_,fn in os.walk(out):
    for f in fn:
        p=os.path.join(dp,f)
        if os.path.getsize(p)>3_000_000: continue
        try: s=open(p,errors="ignore").read()
        except OSError: continue
        if any(v in s for v in vals): print("걸림: 실제 키 값 →",os.path.relpath(p,out)); hit=1
sys.exit(hit)
PY
fi
echo "파일 $(find . -type f | wc -l | tr -d ' ')개, $(du -sh . | cut -f1)"
[ "$bad" = 0 ] && echo "검사 통과: $OUT" || { echo "검사 실패. 올리지 말 것."; exit 1; }
