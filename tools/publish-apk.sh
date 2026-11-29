#!/bin/bash
# 홈페이지(gimchi.app/download/)에서 받는 직접 설치 APK 를 준비한다(2026-11-25 사용자 "apk를 우리 홈피에 올려놓고 테스트하게 하자").
# 올리는 것은 직접 설치판 APK(release/kimchi-direct-<버전>-<코드>.apk, 패키지 com.kekestudio.kimchi.one, 자동 업데이트 포함):
#   Play 판과 따로 깔리고, 기본 어시스턴트 지정 없이 문자 기능을 쓴다. 남의 유튜브 영상 받기는 꺼져 있다.
# Cloudflare 정적 파일은 한 개 25MB 까지라 20MB 조각으로 나눠 site/public/dl/ 에 두고, Worker(site/src/video.js)가 이어 붙여 내려 준다.
# 쓰는 법: tools/build-direct.sh → tools/publish-apk.sh → (cd site && npx wrangler deploy)
set -euo pipefail
cd "$(dirname "$0")/.."
APK=$(ls release/kimchi-direct-*.apk | tail -1)
VER=$(basename "$APK" .apk | sed -E 's/kimchi-direct-([0-9.]+)-([0-9]+)/\1/'); VC=$(basename "$APK" .apk | sed -E 's/.*-([0-9]+)$/\1/')
DL=site/public/dl; mkdir -p "$DL"; rm -f "$DL"/kimchidot.apk.* "$DL"/meta.json
split -b 20m -d -a 2 "$APK" "$DL/kimchidot.apk."
python3 - "$APK" "$DL" "$VER" "$VC" <<'PY'
import sys, os, json, hashlib, datetime
apk, dl, ver, vc = sys.argv[1:]
parts = sorted(f for f in os.listdir(dl) if f.startswith('kimchidot.apk.'))
assert sum(os.path.getsize(os.path.join(dl, p)) for p in parts) == os.path.getsize(apk)
json.dump({"version": ver, "code": int(vc), "size": os.path.getsize(apk), "sha256": hashlib.sha256(open(apk, 'rb').read()).hexdigest(),
           "date": datetime.date.today().isoformat(), "parts": parts}, open(os.path.join(dl, 'meta.json'), 'w'))
print(open(os.path.join(dl, 'meta.json')).read())
PY
