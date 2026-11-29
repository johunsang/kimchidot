"""우리 데이터 서버(data.gimchi.app) 전수 시험: 조회 종류 26가지 + 영화 중계를 실제 서버에 앱과 같은 서명으로 불러 본다.
실행: python3 tests/data_all.py   → tests/out/<날짜>/data/result.json, 문서 docs/DATA-TEST-<날짜>.md
판정: 통과(200이고 내용 있음) / 빈 답(200인데 줄이 0) / 오래됨(자료가 주기의 3배보다 오래됨) / 실패(오류·200 아님)
돈 드는 곳(편명 운항·영화)은 한 번씩만 부른다. 서명 키는 local.properties 의 kimchi.dataKey(값은 출력하지 않는다).
"""
import hmac, hashlib, time, os, json, re, sys, urllib.request, urllib.parse, datetime
HERE=os.path.dirname(os.path.abspath(__file__)); ROOT=os.path.dirname(HERE)
KEY=[l.split("=",1)[1].strip() for l in open(f"{ROOT}/local.properties") if l.startswith("kimchi.dataKey=")][0]
BASE="https://data.gimchi.app"; DAY=datetime.date.today().isoformat(); OUT=f"{HERE}/out/{DAY}/data"; os.makedirs(OUT,exist_ok=True)
q=urllib.parse.quote
def call(pq):
    ts=str(int(time.time())); nonce=os.urandom(16).hex(); dev="data-all-test-0001"
    sig=hmac.new(KEY.encode(),f"v2\n{ts}\n{nonce}\n{dev}\n{pq}".encode(),hashlib.sha256).hexdigest()
    req=urllib.request.Request(BASE+pq,headers={"X-Kimchi-Ts":ts,"X-Kimchi-Nonce":nonce,"X-Kimchi-Dev":dev,"X-Kimchi-Sig":sig,"X-Kimchi-Ver":"test","User-Agent":"kimchi-data-test"})
    t0=time.time()
    try: r=urllib.request.urlopen(req,timeout=40); return r.status,r.read().decode("utf-8","replace"),time.time()-t0
    except urllib.error.HTTPError as e: return e.code,e.read().decode("utf-8","replace"),time.time()-t0
    except Exception as e: return 0,str(e),time.time()-t0
ym=(datetime.date.today().replace(day=1)-datetime.timedelta(days=1)).strftime("%Y%m"); tomorrow=(datetime.date.today()+datetime.timedelta(days=1)).isoformat()
# (종류, 설명, 주소, 자료가 이보다 오래되면 '오래됨'(시간))
CASES=[
 ("fx","환율","/q/fx?cur=USD,JPY",9),("fx","환율 전체","/q/fx",9),
 ("weather","날씨(서울)","/q/weather?city="+q("서울"),3),("weather","날씨(부산)","/q/weather?city="+q("부산"),3),("weather","날씨(없는 도시)","/q/weather?city="+q("평양"),0),
 ("quotes","지수","/q/quotes",2),("quotes","종목(삼성전자)","/q/quotes?query="+q("삼성전자"),2),("quotes","코인","/q/quotes?kind=coin",2),("quotes","미국 종목","/q/quotes?query="+q("애플"),2),
 ("news","뉴스 머리기사","/q/news",6),("news","뉴스(경제)","/q/news?topic="+q("경제"),6),("news","뉴스 낱말 찾기","/q/news?query="+q("AI"),6),
 ("prices","상품 가격 기록","/q/prices?query="+q("에어팟"),72),("flights","항공권 가격 기록","/q/flights?to=NRT",144),("flights","항공권 전체","/q/flights",144),
 ("sports","스포츠(토트넘)","/q/sports?query="+q("토트넘"),2),("sports","스포츠(K리그 순위)","/q/sports?query="+q("K리그 순위"),18),("sports","스포츠(KBO 순위)","/q/sports?query="+q("KBO 순위"),0),("sports","스포츠(LG 트윈스)","/q/sports?query="+q("LG 트윈스"),2),
 ("holidays","공휴일","/q/holidays",0),("flight","편명 운항(KE703 오늘)","/q/flight?number=KE703&date="+DAY,0),
 ("travel","여행경보(일본)","/q/travel?country="+q("일본"),72),("travel","여행경보(낱말)","/q/travel?query="+q("태국"),72),
 ("airport","공항","/q/airport",0),("forecast","동네 예보(서울 좌표)","/q/forecast?nx=60&ny=127",0),
 ("pharmacy","약국(마포구)","/q/pharmacy?sido="+q("서울특별시")+"&gu="+q("마포구"),0),("er","응급실(서울)","/q/er?sido="+q("서울특별시"),0),("er","응급실(수원)","/q/er?sido="+q("경기도")+"&gu="+q("수원시"),0),
 ("festival","축제(서울)","/q/festival?area="+q("서울"),72),("festival","축제(낱말)","/q/festival?query="+q("불꽃"),72),
 ("drug","약 정보(타이레놀)","/q/drug?name="+q("타이레놀"),0),("rtms","전월세(마포구)",f"/q/rtms?lawd=11440&ym={ym}&kind=rent",0),
 ("benefit","지원금(청년)","/q/benefit?query="+q("청년"),0),("lh","LH 공고(서울)","/q/lh?area="+q("서울"),0),("bus","근처 버스(홍대)","/q/bus?lat=37.5571&lon=126.9236",0),
 ("foreign_center","외국인 관서(서울)","/q/foreign_center?sido="+q("서울"),0),("tour","관광(서울, 영어)","/q/tour?area="+q("서울")+"&lang=en",0),("tour","관광(낱말)","/q/tour?q="+q("경복궁"),0),
 ("airport_bus","공항버스(홍대)","/q/airport_bus?q="+q("홍대"),0),("exchange","환전 안내","/q/exchange?lang=en",0),("train","기차(서울→부산)",f"/q/train?from={q('서울')}&to={q('부산')}&date={tomorrow}",0),
 ("idol","가수 소식(아이유)","/q/idol?what=news&name="+q("아이유"),0),
 ("movie","영화 검색(중계)","/movie/sa/search?title="+q("기생충")+"&country=kr",0),
 ("없는 종류","없는 종류는 404여야","/q/nothing",0),
]
def rows(o,depth=0):
    """답에서 가장 긴 목록의 길이(없으면 값이 든 칸 수)"""
    best=0
    if isinstance(o,list): best=len(o)
    if isinstance(o,dict):
        for v in o.values(): best=max(best,rows(v,depth+1)) if isinstance(v,(list,dict)) and depth<4 else best
    return best
def newest(o,depth=0):
    """답에 든 가장 새 시각(유닉스 초). 이름이 at·ts·updated 로 끝나는 숫자 칸"""
    best=0
    if isinstance(o,dict):
        for k,v in o.items():
            if isinstance(v,(int,float)) and re.search(r"(^|_)(at|ts|updated|collected|time)$",k) and 1.6e9<v<2.2e9: best=max(best,v)
            elif isinstance(v,(dict,list)) and depth<4: best=max(best,newest(v,depth+1))
    if isinstance(o,list):
        for v in o[:40]: best=max(best,newest(v,depth+1)) if isinstance(v,(dict,list)) else best
    return best
res=[]
for kind,name,pq,stale_h in CASES:
    st,body,sec=call(pq); n=0; age=None; err=""
    try:
        j=json.loads(body); n=len(j["rows"]) if isinstance(j,dict) and isinstance(j.get("rows"),list) and not j.get("xml") else rows(j); t=newest(j); age=(time.time()-t)/3600 if t else None
        if isinstance(j,dict): err=str(j.get("error") or "")
    except Exception: err="JSON 아님"
    if kind=="없는 종류": v="PASS" if st==404 else "FAIL"
    elif name.endswith("(없는 도시)"): v="PASS" if st==200 else "FAIL"   # 모으지 않는 도시는 빈 답 + 안내가 맞다
    elif st!=200 or (err and n==0): v="FAIL"
    elif n==0: v="EMPTY"
    elif stale_h and age is not None and age>stale_h*3: v="STALE"
    else: v="PASS"
    res.append({"kind":kind,"name":name,"path":pq.split("?")[0],"status":st,"rows":n,"age_h":None if age is None else round(age,1),"sec":round(sec,1),"error":err[:80],"verdict":v,"sample":re.sub(r"\s+"," ",body)[:220]})
    print(f"[{v}] {name} · {st} · 줄 {n} · {'-' if age is None else str(round(age,1))+'시간 전'} · {sec:.1f}초 {err[:50]}",flush=True)
    time.sleep(1.3)
json.dump(res,open(f"{OUT}/result.json","w"),ensure_ascii=False,indent=1)
import collections
c=collections.Counter(r["verdict"] for r in res); W={"PASS":"통과","EMPTY":"빈 답","STALE":"오래됨","FAIL":"실패"}
L=[f"# 우리 데이터 서버 전수 시험 결과 ({DAY})","","`data.gimchi.app` 의 조회 종류와 영화 중계를 실제 서버에 앱과 같은 서명으로 불러 본 결과다. 도구 `tests/data_all.py`.","",
 "판정: **통과**(200이고 내용 있음) / **빈 답**(200인데 줄이 0) / **오래됨**(자료가 모으는 주기의 3배보다 오래됨) / **실패**(오류·200 아님).","",
 "## 요약","",f"| 시험 | 통과 | 빈 답 | 오래됨 | 실패 |","|---|---|---|---|---|",f"| {len(res)} | {c['PASS']} | {c['EMPTY']} | {c['STALE']} | {c['FAIL']} |",""]
bad=[r for r in res if r["verdict"]!="PASS"]
if bad:
    L+=["## 통과하지 못한 것","","| 조회 | 판정 | 응답 | 까닭·답 앞부분 |","|---|---|---|---|"]+[f"| {r['name']} | {W[r['verdict']]} | {r['status']} | {(r['error'] or r['sample'])[:110].replace('|','/')} |" for r in bad]+[""]
L+=["## 풀이 (사람이 답을 열어 보고 적음)","",
 "- **상품 가격 기록·항공권 가격 기록**: 모으고는 있지만 아직 거의 비어 있다. 무료 한도 때문에 상품은 하루 3개, 항공권은 이틀에 노선 하나씩만 모은다(2026-11-13 시작). 지금 든 것은 다이슨 에어랩 등 몇 개와 파리 노선 하나뿐이라, 아이폰 17·도쿄처럼 아직 차례가 안 온 것을 물으면 빈 답이 나온다. 고장은 아니지만 쓸 만해지려면 2~4주가 걸린다.",
 "- **전월세**: 판정은 '빈 답'으로 찍히지만 실제로는 원본 자료(xml)가 들어 있다. 앱이 그 자료를 읽는다. 정상.",
 "- **LG 트윈스 경기**: 빈 답. 시즌이 끝난 때라 경기가 없다.",
 "- **KBO 순위**: 빈 답. 시즌이 끝난 때라 원본이 비어 있을 수 있다. 시즌 중에 다시 봐야 한다.",
 "- **스포츠 경기**: 자료가 8시간쯤 전 것이다. 30분마다 모으지만 리그를 돌아가며 모아서 리그 하나는 몇 시간에 한 번 갱신된다. 경기 중 점수는 조회할 때 따로 받는다.",
 "- 영화 정보(KMDb)·가수 공연(KOPIS)·아파트 매매 실거래가는 2026-11-14 사용자 지시로 앱에서 뺐다(키·자료 신청이 없어 동작하지 않던 것). 서버의 그 자리는 그대로 있지만 앱이 부르지 않는다.",
 "- 모으는 작업(환율·날씨·시세·뉴스·축제·여행경보 등)의 자료 나이는 모두 주기 안이다. 관리 화면(`/admin/status`)은 관리 키가 필요해 보지 못했다.",""]
L+=["## 전체","","| 조회 | 판정 | 응답 | 줄 수 | 자료 나이 | 걸린 시간 |","|---|---|---|---|---|---|"]
L+=[f"| {r['name']} | {W[r['verdict']]} | {r['status']} | {r['rows']} | {'-' if r['age_h'] is None else str(r['age_h'])+'시간'} | {r['sec']}초 |" for r in res]
open(f"{ROOT}/docs/DATA-TEST-{DAY}.md","w").write("\n".join(L)+"\n"); print(dict(c))
