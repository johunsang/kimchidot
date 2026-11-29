# 김치 데이터 서버 보안 메모 (2026-11-13)

## 지금 상태
- 서버 `kimchi-data`(https://data.gimchi.app)는 서명 v2(시각·한 번 쓰는 논스·기기 id·HMAC)가 맞아야만 읽힌다. 쓰기 경로 없음, CORS 없음, IP·기기별 요청 수 제한. 자세한 것은 `data/README.md` 잠금 절.
- 서명 키(APP_KEY)는 저장소에 없고 빌드할 때 `local.properties` 의 `kimchi.dataKey` 로 들어간다(원본 `_secrets/kimchi/data.env`).

## 한계
- 키가 APK 안에 들어가므로, APK 를 뜯으면 키를 꺼낼 수 있다. 그러면 남이 서버를 부를 수 있다(요청 수 제한·쓰기 없음 덕에 피해는 '공개 데이터 조회'와 우리 RapidAPI 한도 소모로 한정).
- 키가 새면: `openssl rand -hex 32` 로 새 키 → `npx wrangler secret put APP_KEY` + `local.properties` 바꿔 다시 빌드. 옛 APK 는 그 순간부터 401.

## Google Play Integrity 검토
- 결론: **지금은 넣지 않는다.** 김치는 Play 스토어가 아니라 APK 직접 설치로 배포한다(문자·전화 권한 때문, PROJECTS.md). Play Integrity 의 앱 판정(`appRecognitionVerdict=PLAY_RECOGNIZED`)은 Play 에서 받은 설치에만 나온다. 사이드로드 설치는 `UNRECOGNIZED_VERSION` 이라 '진짜 김치'를 가려내지 못한다.
- 서버에서 토큰을 풀려면 Google Cloud 프로젝트·Play Console 연결·서비스 계정 키(사용자 계정 작업)가 필요하다. Play 배포를 시작하면 다시 본다.

## 대신 할 수 있는 것: Android 키 증명(Key Attestation) — 다음 단계 제안
사이드로드 앱에도 된다. 폰의 보안 칩이 "이 키는 패키지 `com.kekestudio.kimchi`, 서명 인증서 SHA-256 = X 인 앱이 만들었다"고 Google 루트로 서명해 준다.
1. 앱 처음 실행: Android Keystore 에 EC 키를 만들며 서버가 준 챌린지를 `setAttestationChallenge` 로 넣는다 → 인증서 체인을 `POST /register` 로 보낸다(개인정보 없음).
2. 서버: 체인이 Google 하드웨어 증명 루트까지 이어지는지, 확장(1.3.6.1.4.1.11129.2.1.17)의 `attestationApplicationId` 가 우리 패키지·**릴리스 서명 인증서 지문**인지, 챌린지가 맞는지 확인 → 기기별 토큰 발급(D1 에 토큰 해시만).
3. 이후 조회: 공용 APP_KEY 대신 기기 토큰으로 서명. 뜯어낸 APK 로는 토큰을 못 받는다(다른 서명으로 다시 빌드하면 인증서 지문이 달라짐).
4. **디버그 빌드 예외**: 서버 비밀값 `DEBUG_CERT_SHA256` 에 빌드맥 디버그 키 지문을 등록해 그 지문도 받는다. 내부 시험이 끝나면 지우면 끝. 에뮬레이터(소프트웨어 증명)는 받지 않는다.
5. 옮겨 가는 동안 APP_KEY 서명도 함께 받다가, 새 버전이 퍼지면 APP_KEY 를 끈다.
- 남은 일: 서버의 X.509 체인·ASN.1 확인(약 200줄, Google 증명 루트·폐기 목록), 앱 등록 흐름. 따로 작업으로 진행할 것.
