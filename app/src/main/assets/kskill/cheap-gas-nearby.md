# Cheap Gas Nearby

## What this skill does

유저가 알려준 현재 위치를 기준으로 **근처에서 가장 싼 주유소**를 찾아준다.

- 위치는 **폰의 지금 위치를 먼저 쓴다**(프롬프트의 [지금 위치] 또는 `where_am_i`). 사용자가 동네·역 이름을 말했으면 그곳을 쓴다.
- 폰 위치를 알 수 없을 때만(권한 거절·위치 꺼짐) 위치를 한 번 묻는다. 위치를 아는데 다시 묻지 않는다.
- 결과는 **장소 카드로 보여 주고 길안내를 붙인다**. 가격 표만 보여 주고 끝내지 않는다.
- 가격 데이터는 한국석유공사 **Opinet 공식 API**를 우선 사용한다.
- 동네/역명/랜드마크 입력은 Kakao Map anchor 검색으로 좌표를 잡은 뒤 Opinet nearby 검색으로 연결한다.
- 기본 제품은 **휘발유(B027)** 이고, 유저가 경유라고 명시하면 **경유(D047)** 로 바꾼다.

## When to use

- "근처 가장 싼 주유소 찾아줘"
- "서울역 근처 휘발유 제일 싼 데 어디야?"
- "강남에서 경유 싼 주유소 몇 군데만 보여줘"
- "지금 여기 근처 셀프주유소 중 싼 순으로 알려줘"

## Mandatory first question

폰 위치나 사용자가 말한 곳이 있으면 묻지 않고 바로 찾는다. 위치를 전혀 알 수 없을 때만 묻는다.

- 위치를 모를 때만: `어느 동네나 역 근처에서 찾을까요?`
- 제품은 묻지 않는다. 말이 없으면 휘발유로 찾고, 답에 "휘발유 기준"이라고 밝힌다.
- 위치가 애매하면: `가까운 역명이나 동 이름으로 한 번만 더 알려주세요.`

## Default path

기본적으로 `https://kskill.gimchi.app/v1/opinet/around` 와 `/v1/opinet/detail` 을 경유해 조회한다. 사용자 쪽에서 별도 `OPINET_API_KEY` 를 준비할 필요가 없다.

## Official Opinet surfaces

- 오픈 API 안내: `https://www.opinet.co.kr/user/custapi/openApiInfo.do`
- 반경 내 주유소: `https://www.opinet.co.kr/api/aroundAll.do`
- 주유소 상세정보(ID): `https://www.opinet.co.kr/api/detailById.do`
- 지역코드: `https://www.opinet.co.kr/api/areaCode.do`

반경 검색 핵심 파라미터:

- `x`, `y`: 기준 위치 **KATEC** 좌표
- `radius`: 반경(m, 최대 5000)
- `prodcd`: `B027`(휘발유), `D047`(경유), `B034`(고급휘발유), `C004`(등유), `K015`(LPG)
- `sort=1`: 가격순

## Location resolution surface

- Kakao Map 모바일 검색: `https://m.map.kakao.com/actions/searchView?q=<query>`
- Kakao Map 장소 패널 JSON: `https://place-api.map.kakao.com/places/panel3/<confirmId>`

위치 문자열은 Kakao Map으로 **anchor 좌표(WGS84)** 를 구한 뒤, 내부적으로 **WGS84 → KATEC** 변환을 적용해 Opinet `aroundAll.do` 에 넘긴다.

## Workflow

1. 폰의 지금 위치(위도·경도)를 쓴다. 모를 때만 묻는다.
2. 위치 문자열을 받으면 Kakao Map anchor 검색으로 좌표를 찾는다.
   - 위도/경도를 직접 받으면 anchor 검색을 생략한다.
3. `/v1/opinet/around?lat=<위도>&lng=<경도>&radius=3000&prodcd=B027&sort=1` 로 부른다. 앱이 위도·경도를 KATEC x·y 로 바꿔서 보낸다(직접 변환하지 않는다).
4. Opinet `aroundAll.do` 를 `sort=1` 가격순으로 조회한다.
5. 상위 후보에 대해 `detailById.do` 를 호출해 도로명주소, 전화번호, 셀프 여부, 세차장, 경정비, 품질인증 여부를 보강한다.
6. 싼 순서로 3곳을 고른다.
7. 고른 곳을 `map_places`(query=`<주유소 이름> <구·동>`)로 찾아 `show_places` 장소 카드로 보여 준다. 가격(원/L)·셀프 여부는 카드 메모에 넣는다. 장소 카드에는 지도 보기·길안내 버튼이 붙는다.
8. 가장 싼 곳 하나는 `propose_action`(type=route)으로 길안내 카드를 같이 낸다.
9. 사용자가 시키지 않은 예약(schedule_task)·기억 저장은 하지 않는다.

## Responding

결과는 보통 아래 필드를 포함해 짧게 정리한다.

- 주유소명
- 가격(휘발유/경유 중 요청한 제품)
- 거리
- 주소
- 셀프 여부
- 세차장/경정비/품질인증 여부(있으면)

## Node.js example

```js
const { searchCheapGasStationsByLocationQuery } = require("cheap-gas-nearby");

async function main() {
  const result = await searchCheapGasStationsByLocationQuery("서울역", {
    productCode: "B027",
    radius: 1000,
    limit: 3
  });

  console.log(result.anchor);
  console.log(result.items);
}

main().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
```

## Done when

- 폰 위치나 사용자가 말한 곳으로 바로 찾았다(위치를 아는데 되묻지 않았다).
- 장소 카드와 길안내를 보여 줬다.
- 기본 proxy 경유로 Opinet 데이터를 조회했다.
- 공식 Opinet nearby 결과를 최소 1개 이상 찾았거나, 못 찾은 이유와 다음 질문을 제시했다.
- 가격순 상위 결과를 3~5개 이내로 정리했다.

## Failure modes

- 프록시 서버가 내려가 있거나 `OPINET_API_KEY` 가 서버에 설정되지 않은 경우.
- Kakao Map anchor가 애매하면 좌표가 잘못 잡힐 수 있어 추가 위치 확인이 필요하다.
- Opinet Open API 응답이 일시적으로 비거나 갱신 중일 수 있다.
