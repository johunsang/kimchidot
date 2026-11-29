"""한국형 스킬(k-skill) 132개 전수 시험. 해줘 리스트에서 누를 때와 같은 부탁("<이름> 해 줘" + 그 스킬 절차)을 시험폰에 보낸다.
실행: python3 tests/kskill_all.py [스킬이름,…]   (이어 하기: 이미 한 것은 건너뜀)
결과: tests/out/<날짜>/kskill/result.json · 화면 NNN-<이름>.png, 문서는 python3 tests/kskill_report.py
판정: 값(조회해서 답함) / 되물음(필요한 값을 선택 카드로 물음) / 느림(2분 넘김) / 실패(답 없음·오류·못 불러옴·글로만 질문)
시험 중에는 test_dry 로 전화·문자가 실제로 나가지 않는다. 시험폰을 사용자가 쓰고 있으면 돌리지 말 것.
"""
import subprocess, time, json, html, re, os, sys, datetime
T="DEVICE_SERIAL"; PKG="com.kekestudio.kimchi/.MainActivity"
HERE=os.path.dirname(os.path.abspath(__file__))
OUT=f"{HERE}/out/{datetime.date.today().isoformat()}/kskill"; os.makedirs(OUT,exist_ok=True)
items=json.load(open(f"{HERE}/../app/src/main/assets/kskill/index.json"))
only=set(sys.argv[1].split(",")) if len(sys.argv)>1 else None
FAILWORDS=re.compile(r"불러오지 못|못 불러|가져오지 못|실패했|오류|연결이 잠깐 끊겼|접속이 안|열리지 않|응답이 없|막혀|차단|그만했어요|시간이 오래 걸려")
def sh(*a):
    try: return subprocess.run(["adb","-s",T,*a],capture_output=True,text=True,timeout=60).stdout
    except Exception: return ""
def chat():
    x=sh("shell","run-as","com.kekestudio.kimchi","cat","shared_prefs/kimchi_prefs.xml"); i=x.find('name="chat">')
    try: return json.loads(html.unescape(x[i+12:x.index("</string>",i)]))
    except Exception: return []
def judge(ans,text,cards,tools,http,sec):
    body=" ".join(l for l in text.splitlines() if not l.strip().startswith("출처")).strip(); bad=[]
    if not ans: bad.append("답 없음")
    if FAILWORDS.search(text): bad.append("못 했다는 답")
    if "k_skill" not in tools and ans: bad.append("스킬을 쓰지 않음")
    if http and all(c>=400 for c in http): bad.append("주소가 전부 오류(%s)"%",".join(map(str,sorted(set(http)))))
    if body.endswith("?") and "choices" not in cards and "places" not in cards: bad.append("글로만 질문")
    if len(body)>120 and cards: bad.append("말이 김(%d자)"%len(body))
    if bad: return "FAIL",bad
    if sec>120: return "SLOW",[]
    return ("ASK" if cards==["choices"] or (cards and all(c in("choices","connect") for c in cards)) else "PASS"),[]
if __name__=="__main__":
    while True:
        try: os.mkdir("/tmp/kimchi-device.lock"); break
        except FileExistsError: time.sleep(15)
    open("/tmp/kimchi-device.lock/owner","w").write("kskill-all")
    try:
        sh("shell","input","keyevent","KEYCODE_WAKEUP")
        sh("shell",f"am start -n {PKG} --ez test_dry true"); time.sleep(3)
        rf=f"{OUT}/result.json"; res=json.load(open(rf)) if os.path.exists(rf) else []
        done={r["name"] for r in res}
        for n,it in enumerate(items,1):
            name=it["name"]
            if (only and name not in only) or name in done: continue
            ask=it["ko"].split(" (")[0].strip()+" 해 줘"; qq=ask.replace("'","")
            sh("shell",f"am start -n {PKG} --ez clear_chat true"); time.sleep(2); sh("logcat","-c"); t0=time.time()
            sh("shell",f"am start -n {PKG} --es ask '{qq}' --es skill 'k:{name}' --ez solo true"); ans=None
            while time.time()-t0<240:
                time.sleep(4); c=chat()
                idx=[i for i,m in enumerate(c) if m["role"]=="user" and m["text"].split("\n")[0]==ask]
                if idx and idx[-1]+1<len(c): ans=c[idx[-1]+1]; break
            log=sh("logcat","-d","-s","KB:I")
            tools=[m.group(1) for m in re.finditer(r" tool ([a-z_]+) ",log)]
            http=[int(m.group(1)) for m in re.finditer(r"tool k_skill \{[^\n]*?\"action\":\"get\"[^\n]*? => HTTP (\d{3})",log)]
            guides=re.findall(r"tool k_skill \{[^\n]*?\"name\":\"([a-z0-9-]+)\"",log)
            cards=[x.get('type') for x in (ans or {}).get('actions',[])]; text=(ans or {}).get("text",""); sec=int(time.time()-t0)
            v,bad=judge(ans,text,cards,tools,http,sec)
            if ans and name not in guides and "k_skill" in tools: bad.append("다른 스킬 설명서를 읽음(%s)"%",".join(sorted(set(guides))[:2])) ; v="FAIL" if v in("PASS","ASK") and not guides else v
            res.append({"n":n,"name":name,"cat":it["cat"],"ask":ask,"sec":sec,"tools":tools,"http":http,"guides":guides,"cards":cards,"answer":text,"verdict":v,"why":bad})
            print(f"[{v}] {n}. {name} · {ask[:30]} ({sec}s) {'·'.join(bad)} | http {http} | 카드 {cards}",flush=True)
            with open(f"{OUT}/{n:03d}-{name}.png","wb") as f: subprocess.run(["adb","-s",T,"exec-out","screencap","-p"],stdout=f)
            json.dump(res,open(rf,"w"),ensure_ascii=False,indent=1)
    finally:
        sh("shell",f"am start -n {PKG} --ez test_dry false")
        subprocess.run(["rm","-rf","/tmp/kimchi-device.lock"])
    print("끝")
