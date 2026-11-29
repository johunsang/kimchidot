#!/bin/zsh
# 김치 외부 크롬 켜기: Playwright MCP(진짜 크롬, 로그인 유지) + 문지기 + 클라우드플레어 임시 터널
set -e
cd "$(dirname "$0")"
source ~/Documents/dev/_secrets/kimchi/mcp.env
export KIMCHI_MCP_TOKEN
mkdir -p logs
# 크롬이 없으면 Playwright 크로미움을 자동 설치해서 쓴다
BROWSER=chrome
if [ ! -d "/Applications/Google Chrome.app" ] && ! command -v google-chrome >/dev/null; then
  npx -y playwright@latest install chromium && BROWSER=chromium
fi
npx -y @playwright/mcp@latest --port 8931 --browser $BROWSER --user-data-dir "$HOME/.kimchi-chrome" --viewport-size 1280x900 > logs/mcp.log 2>&1 &
node mcp-gate.mjs > logs/gate.log 2>&1 &
sleep 3
cloudflared tunnel --no-autoupdate --url http://localhost:8932 > logs/tunnel.log 2>&1 &
for i in {1..30}; do U=$(grep -oE "https://[a-z0-9-]+\.trycloudflare\.com" logs/tunnel.log | head -1); [ -n "$U" ] && break; sleep 1; done
echo "$U" > logs/url.txt
LINK="kimchi://pair?u=$U/mcp&t=$KIMCHI_MCP_TOKEN"
echo ""
echo "📱 폰 카메라로 아래 QR 을 찍으면 김치가 외부 크롬에 연결돼요 (다른 사람에게 보여 주지 마세요)"
npx -y qrcode-terminal@0.12.0 "$LINK" --small 2>/dev/null || npx -y qrcode-terminal@0.12.0 "$LINK"
echo ""
echo "그다음 이 컴퓨터에 뜬 크롬 창에서 구글·쿠팡에 한 번 로그인하세요."
wait
