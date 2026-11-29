# 함께 만들기 (Contributing)

## 빌드
Android SDK(platform 34)와 JDK 17 이상이 필요합니다. 키나 계정 없이 디버그 빌드가 됩니다.

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

- `local.properties` 의 `kimchi.dataKey` 가 없으면 공개 데이터 조회(`data_lookup`)만 꺼집니다. 나머지는 그대로 동작합니다.
- 배포용 서명 키는 저장소에 없습니다. `release`·`store`·`onestore`·`direct` 빌드는 자기 키(`KIMCHI_KEYSTORE` 환경 변수)로 서명해야 합니다.

## 폴더
| 폴더 | 내용 |
|---|---|
| `app/` | 안드로이드 앱 (Kotlin) |
| `site/` | 홈페이지 gimchi.app (Cloudflare Worker + 정적 파일) |
| `relay/` | 친구·PC 연결 중계 서버 (Cloudflare Worker) |
| `data/` | 공개 데이터 서버 (Cloudflare Worker + D1) |
| `kskill-api/` | 한국 생활 스킬 중계. `vendor/` 는 [k-skill](https://github.com/NomaDamas/k-skill)(MIT) |
| `tests/` | 대화 시나리오 시험 |

## 지키는 것
- 전화·문자·결제·주문은 사용자가 승인 카드를 눌러야만 나갑니다. 이 원칙을 깨는 변경은 받지 않습니다.
- 키·토큰·비밀번호, 실제 전화번호·이름·주소를 코드와 시험에 넣지 않습니다. 시험에는 `010-5555-01xx` 같은 가짜 값을 씁니다.
- 화면 글자는 5개 언어(`values`, `values-en`, `values-ja`, `values-zh-rCN`, `values-zh-rTW`)를 함께 고칩니다. 가게·역·도시 같은 고유명사는 번역하지 않습니다.
- 바꾼 뒤에는 `./gradlew testDebugUnitTest` 가 통과해야 합니다.

## 보안 문제
[SECURITY.md](SECURITY.md) 를 봐 주세요. 공개 이슈로 올리지 않습니다.

## 라이선스
보낸 코드는 [Apache License 2.0](LICENSE) 으로 공개됩니다.
