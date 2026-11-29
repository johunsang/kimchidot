#!/bin/bash
# 가진 키를 한국형 스킬 중계 서버(kimchi-kskill)에 넣는다. 값은 화면에 나오지 않는다.
# 실행: cd ~/Documents/dev/kimchi/kskill-api && bash put-secrets.sh
# 키 원본: ~/Documents/dev/_secrets/kimchi/ (data.env · data-go-kr.key · naver.key). KOPIS 키 파일(kopis.key)이 있으면 그것도 넣는다.
set -u
cd "$(dirname "$0")"
S="$HOME/Documents/dev/_secrets/kimchi"
put() {  # put <이름> <값>
  if [ -z "$2" ]; then echo "건너뜀(값 없음): $1"; return; fi
  if printf '%s' "$2" | npx wrangler secret put "$1" >/dev/null 2>&1; then echo "넣음: $1"; else echo "실패: $1"; fi
}
val() { grep "^$1=" "$2" 2>/dev/null | head -1 | cut -d= -f2-; }   # NAME=값 파일에서 값만

DATA_GO="$(tr -d '\n\r ' < "$S/data-go-kr.key" 2>/dev/null)"
put APP_KEY                    "$(val APP_KEY "$S/data.env")"
put DATA_GO_KR_API_KEY         "$DATA_GO"
put AIR_KOREA_OPEN_API_KEY     "$DATA_GO"     # 에어코리아는 공공데이터포털 키를 그대로 쓴다
put NAVER_SEARCH_CLIENT_ID     "$(val NAVER_CLIENT_ID "$S/naver.key")"
put NAVER_SEARCH_CLIENT_SECRET "$(val NAVER_CLIENT_SECRET "$S/naver.key")"
[ -f "$S/kopis.key" ] && put KOPIS_API_KEY "$(tr -d '\n\r ' < "$S/kopis.key")"
# 새로 받은 키는 _secrets/kimchi/kskill.env 에 이름=값 으로 적어 두면 여기서 한꺼번에 넣는다
if [ -f "$S/kskill.env" ]; then
  while IFS='=' read -r k v; do case "$k" in ''|\#*) ;; *) put "$k" "$v";; esac; done < "$S/kskill.env"
fi
echo "--- 지금 들어 있는 키 이름"
npx wrangler secret list 2>/dev/null | grep -o '"name": *"[A-Z0-9_]*"' | sed 's/"name": *//; s/"//g' | tr '\n' ' '; echo
