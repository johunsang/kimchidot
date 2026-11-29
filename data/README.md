# kimchi-data — 김치 공개 데이터 서버

공개 API를 정해진 주기로 불러 Cloudflare D1(`kimchi-data`)에 쌓고, 김치 앱의 `data_lookup` 도구가 읽기 전용으로 조회한다.
개인정보·사용자 질문 원문은 저장하지도 로그에 남기지도 않는다. 앱은 검색어 한두 낱말만 보낸다.

- 주소: https://data.gimchi.app 하나(workers.dev·미리보기 주소는 2026-11-13 잠금 때 끔)
- D1 `kimchi-data` 6094c787-6705-4bb5-9089-84826cd1fc6f
- 친구 중계(`../relay`, kimchi-relay)와 별개 Worker

## 수집 (Cron `*/30 * * * *`, 작업마다 주기)
| 표 | 내용 | 출처 | 주기 | 보관 |
|---|---|---|---|---|
| fx | 원화 환율 17개 통화 | RapidAPI exchangerate-api | 3시간 | 400일 |
| weather | 16개 도시 날씨·내일·미세먼지 | Open-Meteo(날씨·대기질) | 1시간 | 14일 |
| quotes | 지수·국내외 주식·금·유가 / 코인 | Yahoo spark(20개씩 묶음) / 업비트 | 30분 | 90일 |
| news | 10개 분야 헤드라인 | 연합뉴스 RSS(구글 뉴스 RSS 는 Cloudflare 에서 막혀 NEWS_GOOGLE 로만 켬) | 2시간 | 7일 |
| prices | 인기 상품 12개 최저가(하루 3개씩) | RapidAPI real-time-product-search | 하루 | 180일 |
| flights | 인천발 13노선 30일 뒤 편도(하루 2개씩) | RapidAPI booking-com15 | 하루 | 60일 |
| sports_events | EPL·라리가·챔스·분데스·세리에·리그1·MLS·MLB·NBA / K리그1·KBO | ESPN(비공식) / TheSportsDB | 30분(리그·날짜 순환) | 30일 |
| sports_table | 위 리그 순위 | ESPN / TheSportsDB | 6시간(3리그씩) | 30일 |
| holidays | 올해·내년 공휴일 | Nager.Date | 7일 | 덮어씀 |
| tracked | 사람들이 찾은 종목(사용자와 연결 안 함) | 네이버 증권 자동완성 → Yahoo | 찾을 때 | 2주 |

무료 Workers 는 실행 한 번에 바깥 요청 50번 → 작업마다 요청 수(BUDGET 45)를 세어 넘치면 다음 실행으로 미룬다. 비행기 위치는 OpenSky 가 Cloudflare 를 막아 앱(`Planes.kt`)이 바로 부른다. 출처 판정 전체는 `../docs/DATA-SOURCES.md`.

prices·flights 는 RapidAPI 구독 뒤 `wrangler.toml` 의 `RAPID_SUBS` 에 `product-search`, `booking` 을 더하고 배포하면 돈다(응답 모양은 구독 뒤 확인 필요).

## 조회 (GET, 서명 필요, IP당 1분 60번)
`/q/fx?cur=USD,JPY` · `/q/weather?city=부산` · `/q/sports?query=토트넘|K리그 순위` · `/q/holidays` · `/q/quotes?query=삼성전자` · `/q/news?topic=경제&query=낱말` · `/q/prices?query=` · `/q/flights?to=도쿄` · `/q/status`
`/q/idol?what=news|albums|concerts|shows&name=가수` — 아이돌·가수(`src/idol.js`): 네이버 뉴스(30분)·앨범 Spotify 키 있으면/없으면 iTunes(6시간, Cloudflare 에서 비면 앱이 직접)·KOPIS 공연(KOPIS_KEY 있으면)·음방 라인업 기사(3시간). D1 에 쌓지 않고 edge cache 만

서명 v2: `X-Kimchi-Ts`(유닉스 초, ±120초) · `X-Kimchi-Nonce`(16~64 hex, 한 번만 — D1 `nonces` 10분) · `X-Kimchi-Dev`(설치마다 무작위 id) · `X-Kimchi-Sig` = hex(HMAC-SHA256(APP_KEY, "v2\n" + ts + "\n" + nonce + "\n" + dev + "\n" + 경로?쿼리)). 앱은 `KimchiData.authHeaders()` 하나로 만든다(영화 `MovieApi` 도 같음).
앱 키는 `local.properties` 의 `kimchi.dataKey` → `BuildConfig.DATA_KEY`(저장소에 넣지 않음).

## 잠금(2026-11-13, "우리 정보는 우리 서버에서만 넣고, API 데이터는 우리 앱에서만")
- **쓰기는 서버만**: D1 에 쓰는 것은 Worker 자신(cron 수집, 그리고 조회 때 공개 출처에서 새로 받아 오는 시세·점수·종목 목록 — 요청 본문은 받지 않음)뿐. 밖에서 넣기·바꾸기·지우기 경로 없음(POST·PUT·DELETE → 405). D1 은 이 Worker 바인딩으로만, 다른 Worker·공개 경로 없음.
- **관리**: `POST /admin/collect?job=`(정해진 수집 작업 이름만, ADMIN_TOKEN 상수 시간 비교) · `GET /admin/status`(읽기). 임의 주소를 부르던 `/admin/probe`, 내부 상태를 보이던 `/q/status` 는 없앰.
- **읽기는 앱만**: `/` 상태 확인만 서명 없이. `/q/*`·`/movie/*` 는 서명 v2 없으면 401, 같은 서명 다시 쓰면 401. `Origin` 머리글이 붙은 요청(웹페이지 CORS)·OPTIONS 는 403/405, CORS 헤더는 주지 않음. IP당 1분 120번 + 기기당 1분 60번(429).
- **응답**: 원본 API 키·업스트림 오류 내용·내부 상태는 내보내지 않음(영화 중계도 업스트림 오류면 `{"error":"upstream"}` 만).
- **APK 키의 한계와 다음 단계**: `../docs/DATA-SECURITY.md`.

## 비밀값·운영
- Worker secret: `RAPIDAPI_KEY`(원본 `_secrets/rapidapi.key`), `APP_KEY`·`ADMIN_TOKEN`(원본 `_secrets/kimchi/data.env`)
- 로컬: `.dev.vars` 에 같은 세 값 → `npx wrangler dev --port 8799`, `node test/q.mjs http://localhost:8799 "/q/fx"` (`REPLAY=1` 이면 같은 서명을 한 번 더 보내 401 확인)
- 상태: `curl https://data.gimchi.app/admin/status -H "authorization: Bearer $ADMIN_TOKEN"`
- 수동 수집: `curl -X POST https://data.gimchi.app/admin/collect[?job=news] -H "authorization: Bearer $ADMIN_TOKEN"`
- 배포: `npx wrangler deploy`, DB 바꿈은 `migrations/` 에 추가 후 `npx wrangler d1 migrations apply kimchi-data --remote`
- 롤백: `npx wrangler rollback <버전 ID>` (배포 기록은 `~/Documents/dev/PROJECTS.md` 김치 항목)
