"""한국형 스킬 전수 시험 결과를 문서로. 실행: python3 tests/kskill_report.py [날짜] → docs/KSKILL-TEST-<날짜>.md (시험이 도는 중에도 된다)"""
import json, os, sys, datetime, collections
HERE=os.path.dirname(os.path.abspath(__file__)); ROOT=os.path.dirname(HERE)
DAY=sys.argv[1] if len(sys.argv)>1 else datetime.date.today().isoformat()
sys.path.insert(0,HERE); from kskill_all import judge
f=f"{HERE}/out/{DAY}/kskill/result.json"; rs=json.load(open(f)) if os.path.exists(f) else []
TOTAL=len(json.load(open(f"{ROOT}/app/src/main/assets/kskill/index.json")))
NAME={"PASS":"값","ASK":"되물음","SLOW":"느림","FAIL":"실패"}
c=collections.Counter(r["verdict"] for r in rs)
L=[f"# 한국형 스킬(k-skill) 전수 시험 결과 ({DAY})","",f"시험폰 DEVICE_SERIAL에서 한국형 스킬 {TOTAL}개를 해줘 리스트에서 누를 때와 같은 부탁으로 하나씩 돌린다. 도구 `tests/kskill_all.py`.","",
 "판정: **값**(조회해서 답함) / **되물음**(필요한 값을 선택 카드로 물음) / **느림**(답은 했지만 2분 넘김) / **실패**(답 없음, 못 했다는 답, 스킬을 안 씀, 주소가 전부 오류, 글로만 질문, 카드가 있는데 말이 120자 넘음).","",
 "## 요약","","| 진행 | 값 | 되물음 | 느림 | 실패 | 평균 시간 |","|---|---|---|---|---|---|",
 f"| {len(rs)}/{TOTAL} | {c['PASS']} | {c['ASK']} | {c['SLOW']} | {c['FAIL']} | {(sum(r['sec'] for r in rs)//len(rs)) if rs else 0}초 |",""]
if len(rs)<TOTAL: L+=["**시험이 아직 도는 중**이다. 끝나면 이 문서를 다시 만든다.",""]
why=collections.Counter(w.split("(")[0] for r in rs for w in r["why"])
if why: L+=["## 실패 까닭별","","| 까닭 | 건수 |","|---|---|"]+[f"| {k} | {n} |" for k,n in why.most_common()]+[""]
cat=collections.defaultdict(collections.Counter)
for r in rs: cat[r["cat"]][r["verdict"]]+=1
L+=["## 분야별","","| 분야 | 값 | 되물음 | 느림 | 실패 |","|---|---|---|---|---|"]+[f"| {k} | {v['PASS']} | {v['ASK']} | {v['SLOW']} | {v['FAIL']} |" for k,v in cat.items()]+[""]
# 풀이: 주소 응답 번호로 실패 까닭을 묶는다
def group(r):
    h=set(r["http"])
    if not r["http"]: return "그 밖"
    if h & {503}: return "우리 중계 서버에 키가 없음(503)"
    if h & {403, 502} and not h & {200}: return "공공 자료 신청이 안 됨·원본 거절(403·502)"
    if h & {401}: return "서명 오류(401)"
    return "주소·값이 틀림(400·404·405)"
fails=[r for r in rs if r["verdict"]=="FAIL"]
if fails:
    g=collections.defaultdict(list)
    for r in fails: g[group(r)].append(r["name"])
    L+=["## 실패 풀이","","| 까닭 | 수 | 스킬 |","|---|---|---|"]+[f"| {k} | {len(v)} | {', '.join(v)} |" for k,v in sorted(g.items(),key=lambda x:-len(x[1]))]+["",
     "- 실패로 찍힌 것 가운데 다수는 **공식 주소가 막혀도 웹 화면 등 다른 길로 답을 냈다**(날씨·주식·주유소·주차장 등). 판정은 \"스킬이 정해 둔 공식 주소가 동작했는가\"를 본다.",
     "- 키가 없는 것은 `kskill-api/README.md` 의 키를 받아 넣으면 풀린다. 자료 신청이 안 된 것은 공공데이터포털에서 그 자료를 신청해야 한다.",
     "- 한 회사용·PC용 스킬 25개는 2026-11-14 에 지워서 이 표에 없다(132 → 107).",""]
bad=[r for r in rs if r["verdict"] in("FAIL","SLOW")]
if bad:
    L+=["## 실패·느림","","| 스킬 | 부탁 | 판정 | 시간 | 까닭 | 답(앞부분) |","|---|---|---|---|---|---|"]
    for r in bad: L.append(f"| {r['name']} | {r['ask']} | {NAME[r['verdict']]} | {r['sec']}초 | {'·'.join(r['why']) or '-'} | {r['answer'][:70].replace(chr(10),' ').replace('|','/')} |")
    L.append("")
L+=["## 전체","","| 번호 | 스킬 | 분야 | 판정 | 시간 | 주소 응답 | 카드 |","|---|---|---|---|---|---|---|"]
for r in rs: L.append(f"| {r['n']} | {r['name']} | {r['cat']} | {NAME[r['verdict']]} | {r['sec']}초 | {','.join(map(str,r['http'])) or '-'} | {', '.join(r['cards']) or '-'} |")
L+=["",f"화면 캡처와 답 전문: `tests/out/{DAY}/kskill/`",""]
out=f"{ROOT}/docs/KSKILL-TEST-{DAY}.md"; open(out,"w").write("\n".join(L)); print(out,dict(c))
