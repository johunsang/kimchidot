# 한국형 스킬 중계 서버 (kskill.gimchi.app)

한국형 스킬(k-skill) 132개 가운데 38개는 공공·금융 자료를 "중계 서버"를 거쳐 받는다. 원래는 k-skill 쪽 서버
(`k-skill-proxy.nomadamas.org`)를 썼는데, 2026-11-14 사용자 지시로 **원본 서버 전체를 가져와 우리 서버로 돌린다.**

- 원본: `vendor/packages/k-skill-proxy` (MIT, github.com/NomaDamas/k-skill, 가져온 판은 `vendor/README.txt`)
- 돌리는 곳: Cloudflare Worker `kimchi-kskill` → https://kskill.gimchi.app (계정은 다른 김치 Worker 와 같음)
- 원본은 Fastify 서버인데 Fastify 는 Worker 에서 못 돈다(코드 생성 금지). `src/fastify-shim.js` 가 원본이 쓰는 만큼만 대신한다.
  원본 코드는 한 줄(개인정보 안내 파일 읽기)만 고쳤다.
- 앱 서명이 있어야 답한다(`/health`·`/privacy` 제외). 방식·키는 데이터 서버(`kimchi/data`)와 같다(`APP_KEY`).
- 호출 제한: 기기마다 분당 60번, IP 마다 분당 120번.

## 실행·배포

```bash
cd kimchi/kskill-api && npm install
npx wrangler dev --local --port 8791   # 내 컴퓨터(.dev.vars 의 DEV_OPEN=1 이면 서명 없이)
npx wrangler deploy                    # 배포(사용자가 직접)
```

## 키 (값은 `_secrets/kimchi/` 에만, 여기는 이름만)

`npx wrangler secret put <이름>` 으로 넣는다. 없는 키의 경로는 503 `upstream_not_configured` 를 돌려준다.

| 이름 | 쓰는 곳 | 가진 것 |
|---|---|---|
| `APP_KEY` | 앱 서명 확인(필수) | 있음 — 데이터 서버와 같은 값 |
| `DATA_GO_KR_API_KEY` | 공공데이터포털: 실거래가·건축물대장·국민연금·금융위·조달·전기차 충전·식약처 등 | 있음(데이터 서버의 `DATA_GO_KR_KEY`). API 마다 활용 신청이 따로 필요 |
| `AIR_KOREA_OPEN_API_KEY` | 미세먼지 | 공공데이터포털 키와 같은 값(에어코리아 활용 신청 필요) |
| `KOPIS_API_KEY` | 공연 | 있음(데이터 서버의 `KOPIS_KEY`) |
| `NAVER_SEARCH_CLIENT_ID`·`NAVER_SEARCH_CLIENT_SECRET` | 네이버 뉴스 검색 | 있음(데이터 서버의 `NAVER_CLIENT_ID`·`SECRET`) |
| `KAKAO_REST_API_KEY` | 카카오 주소→좌표·길찾기 계산(장소 찾기는 앱이 브라우저로 한다) | 있음 — 카카오 앱 `김치닷` ID 1649941, `_secrets/kimchi/kskill.env` |
| `KRX_API_KEY` | 주식 시세 | 한국거래소 정보데이터시스템 신청 필요 |
| `LAW_OC` | 법령·판례 | 법제처 국가법령정보 공동활용 신청 필요 |
| `OPINET_API_KEY` | 주유소 가격 | 오피넷 신청 필요 |
| `KMA_OPEN_API_KEY` | 날씨 | 기상청 API 허브 신청 필요 |
| `SEOUL_OPEN_API_KEY` | 따릉이·지하철 | 서울 열린데이터광장 신청 필요 |
| `ASSEMBLY_API_KEY` | 국회 의안·표결 | 열린국회정보 신청 필요 |
| `KEDU_INFO_KEY` | 학교 급식·시간표(나이스) | 나이스 교육정보 개방 포털 신청 필요 |
| `DATA4LIBRARY_AUTH_KEY` | 도서관 | 도서관 정보나루 신청 필요 |
| `HRFCO_OPEN_API_KEY` | 한강 수위 | 한강홍수통제소 신청 필요 |
| `KOSIS_API_KEY` | 통계 | 통계청 KOSIS 신청 필요 |
| `KAMIS_API_KEY` | 농산물 가격 | KAMIS 신청 필요 |
| `FOODSAFETYKOREA_API_KEY` | 식품 안전 | 식품안전나라 신청 필요 |
| `KOMSA_MTIS_API_KEY` | 여객선 | 해양교통안전공단 신청 필요 |
| `COUPANG_ACCESS_KEY`·`COUPANG_SECRET_KEY` | 쿠팡 상품 검색(파트너스) | 쿠팡 파트너스 승인 필요 |

키가 없어도 되는 경로: 법정동 코드 찾기, .kr 도메인 조회 등.

## 원본 갱신

저장소를 새로 받은 뒤 `vendor/packages/k-skill-proxy`·`parking-lot-search` 를 덮어쓰고(test 폴더 제외),
`server.js` 의 `PRIVACY_POLICY_HTML = fs.readFileSync(...)` 를 글자 상수로 바꾼다. 그다음 내 컴퓨터에서 `/health` 확인.
