"""속도 재기: 부탁 몇 개를 시험폰에서 돌려 걸린 초·AI 호출 수·카드·답을 찍는다.
실행: python3 tests/speed.py ["부탁1" "부탁2" …]   (없으면 기본 6개). 항목마다 대화를 비운다."""
import subprocess, time, json, html, re, sys
T="DEVICE_SERIAL"; PKG="com.kekestudio.kimchi/.MainActivity"
ASKS=sys.argv[1:] or ["오늘 날씨 어때","엔화 환율 얼마야","근처 맛집 찾아 줘","쿠팡에서 생수 2리터 제일 싼 거 찾아 줘","내일 오후 3시에 치과 일정 넣어 줘","강남역에서 서울역 가는 법"]
def sh(*a):
    try: return subprocess.run(["adb","-s",T,*a],capture_output=True,text=True,timeout=60).stdout
    except Exception: return ""
def chat():
    x=sh("shell","run-as","com.kekestudio.kimchi","cat","shared_prefs/kimchi_prefs.xml"); i=x.find('name="chat">')
    try: return json.loads(html.unescape(x[i+12:x.index("</string>",i)]))
    except Exception: return []
sh("shell",f"am start -n {PKG} --ez test_dry true"); time.sleep(3)
try:
    for q in ASKS:
        sh("shell",f"am start -n {PKG} --ez clear_chat true"); time.sleep(2); sh("logcat","-c"); t0=time.time()
        sh("shell",f"am start -n {PKG} --es ask '{q}' --ez solo true"); ans=None
        while time.time()-t0<240:
            time.sleep(1); c=chat()
            idx=[i for i,m in enumerate(c) if m["role"]=="user" and m["text"].split("\n")[0]==q]
            if idx and idx[-1]+1<len(c): ans=c[idx[-1]+1]; break
        sec=round(time.time()-t0); log=sh("logcat","-d","-s","KB:I")
        calls=len(re.findall(r"chat msgs ",log)); picked=re.findall(r"tools picked (-?\d+)",log); size=re.findall(r"prompt (\d+)",log)
        cards=[x.get('type') for x in (ans or {}).get('actions',[])]
        print(f"{sec:>3}초 · AI {calls}번 · 도구 {picked[-1] if picked else '?'}개 · 지시문 {size[-1] if size else '?'}자 | {q} → {cards} {(ans or {}).get('text','(답 없음)')[:70]!r}",flush=True)
finally:
    sh("shell",f"am start -n {PKG} --ez test_dry false")
