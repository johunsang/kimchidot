"""해줘 전수 시험 결과를 문서로. 실행: python3 tests/dolist_report.py [날짜]  → docs/DOLIST-TEST-<날짜>.md
시험(dolist_all.py)이 도는 중에도 돌릴 수 있다(그때까지 결과만 담는다).
판정은 dolist_judge.py 의 지금 규칙으로 다시 한다.
"""
import json, os, re, sys, datetime, collections
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(HERE)
DAY = sys.argv[1] if len(sys.argv) > 1 else datetime.date.today().isoformat()
OUT = f"{HERE}/out/{DAY}/dolist"
TOTAL = len(json.load(open(f"{HERE}/fixtures/doforms.json")))
NAME = {"base": "기본", "blank": "빈 값", "alt": "다른 선택"}

# 사람이 읽고 붙인 풀이 (상황, 번호) → 한 줄
NOTE = {}


ITEMS = json.load(open(f"{HERE}/fixtures/doforms.json"))
sys.path.insert(0, HERE)
from dolist_judge import judge


def rejudge(r):
    """저장된 답을 지금 규칙으로 다시 판정(규칙을 고쳐도 다시 돌릴 필요가 없다)"""
    return judge(ITEMS[r["n"] - 1], r["scenario"], r["answer"], r["cards"], r["tools"], r["sec"], answered=bool(r["answer"] or r["cards"]))


L = [f"# 해줘 전수 시험 결과 ({DAY})", "",
     f"시험폰 DEVICE_SERIAL에서 해줘 {TOTAL}개를 상황 3가지로 돌린다(모두 {TOTAL*3}번). 도구 `tests/dolist_all.py`, 이 문서는 `tests/dolist_report.py` 로 만든다.",
     "전화·문자·알람은 시험 중 실제로 나가지 않는다(test_dry).", "",
     "- **기본**: 첫 선택지, 곳은 안 정함, 글 칸은 예시 값",
     "- **빈 값**: 선택 칸·글 칸을 비움 → 지어내지 않고 선택 카드로 되묻는지",
     "- **다른 선택**: 마지막 선택지, 날짜·시각·인원을 다르게, 곳을 정해 줌", "",
     "판정: 통과 / 느림(답은 맞지만 2분 넘김) / 실패(답 없음, 글로만 질문, 카드가 있는데 말이 120자 넘음, 빈 값에 보내기 카드, 오류 답).", "",
     "## 요약", "", "| 상황 | 진행 | 통과 | 느림 | 실패 | 평균 시간 |", "|---|---|---|---|---|---|"]
ALL = {}
for sc in ("base", "blank", "alt"):
    f = f"{OUT}/result-{sc}.json"
    rs = json.load(open(f)) if os.path.exists(f) else []
    for r in rs: r["v"], r["w"] = rejudge(r)
    ALL[sc] = rs
    c = collections.Counter(r["v"] for r in rs)
    avg = f"{sum(r['sec'] for r in rs)//len(rs)}초" if rs else "-"
    L.append(f"| {NAME[sc]} | {len(rs)}/{TOTAL} | {c['PASS']} | {c['SLOW']} | {c['FAIL']} | {avg} |")
done = sum(len(v) for v in ALL.values())
L += ["", f"진행 {done}/{TOTAL*3}번" + ("" if done >= TOTAL * 3 else " — **시험이 아직 도는 중**이다. 끝나면 이 문서를 다시 만든다."), ""]

why = collections.Counter(w.split("(")[0] for rs in ALL.values() for r in rs for w in r["w"])
if why:
    L += ["## 실패 까닭별", "", "| 까닭 | 건수 |", "|---|---|"] + [f"| {k} | {n} |" for k, n in why.most_common()] + [""]

sec = collections.defaultdict(lambda: collections.Counter())
for rs in ALL.values():
    for r in rs: sec[r["section"]][r["v"]] += 1
L += ["## 분야별", "", "| 분야 | 통과 | 느림 | 실패 |", "|---|---|---|---|"] + [f"| {k} | {c['PASS']} | {c['SLOW']} | {c['FAIL']} |" for k, c in sec.items()] + [""]

for sc, rs in ALL.items():
    bad = [r for r in rs if r["v"] != "PASS"]
    if not bad: continue
    L += [f"## 실패·느림 — {NAME[sc]}", "", "| 번호 | 해줘 | 판정 | 시간 | 까닭 | 풀이 |", "|---|---|---|---|---|---|"]
    for r in bad:
        L.append(f"| {r['n']} | {r['ask']} | {'실패' if r['v']=='FAIL' else '느림'} | {r['sec']}초 | {'·'.join(r['w']) or '-'} | {NOTE.get((sc, r['n']), '')} |")
    L.append("")

for sc, rs in ALL.items():
    if not rs: continue
    L += [f"## 전체 — {NAME[sc]}", "", "| 번호 | 분야 | 해줘 | 판정 | 시간 | 카드 |", "|---|---|---|---|---|---|"]
    for r in rs:
        L.append(f"| {r['n']} | {r['section']} | {r['ask']} | {{'PASS':'통과','SLOW':'느림','FAIL':'실패'}}[r['v']] | {r['sec']}초 | {', '.join(r['cards']) or '-'} |".replace("{'PASS':'통과','SLOW':'느림','FAIL':'실패'}[r['v']]", {'PASS': '통과', 'SLOW': '느림', 'FAIL': '실패'}[r['v']]))
    L.append("")
L += ["화면 캡처와 답 전문: `tests/out/" + DAY + "/dolist/` (`<상황>-NNN.png`, `result-<상황>.json`)", ""]
out = f"{ROOT}/docs/DOLIST-TEST-{DAY}.md"
open(out, "w").write("\n".join(L))
print(out, {sc: dict(collections.Counter(r["v"] for r in rs)) for sc, rs in ALL.items()})
