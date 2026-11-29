#!/usr/bin/env python3
"""해줘 전수 시험 — 원스토어판(스토어 빌드, com.kekestudio.kimchi.one)에서. 디버그판 dolist_all.py 와 같은 부탁·판정을 쓰되
부탁은 계측 시험(OnestoreDoListTest)이 해줘 화면과 같은 인텐트로 넣는다. 실제 전화·문자 예약·알람은 하지 않는다.
  python3 tests/dolist_one.py base [번호,번호]"""
import subprocess,json,base64,re,sys,os,time,datetime,importlib.util
HERE=os.path.dirname(os.path.abspath(__file__)); T="DEVICE_SERIAL"
src=open(f"{HERE}/dolist_all.py").read()
ns={"__file__":f"{HERE}/dolist_all.py"}; sys.path.insert(0,HERE); exec(src[:src.index("while True:")].replace('OUT=f"{HERE}/out/{datetime.date.today().isoformat()}/dolist"','OUT=f"{HERE}/out/{datetime.date.today().isoformat()}/dolist-"+("play" if os.environ.get("KIMCHI_PKG")=="com.kekestudio.kimchi" else "one")'),ns)
items,compose,judge,OUT=ns["items"],ns["compose"],ns["judge"],ns["OUT"]
# 다른 항목 파일로(KIMCHI_FIXTURE=app/build/doforms.json), 결과 이름 바꾸기(KIMCHI_TAG=kr), 분야만(KIMCHI_SECTION=한국 생활 필수)
if os.environ.get("KIMCHI_FIXTURE"): items=json.load(open(os.environ["KIMCHI_FIXTURE"]))
TAG=os.environ.get("KIMCHI_TAG",""); SECT=os.environ.get("KIMCHI_SECTION","")
SC=sys.argv[1] if len(sys.argv)>1 else "base"; only=set(sys.argv[2].split(",")) if len(sys.argv)>2 else None
PKGID=os.environ.get("KIMCHI_PKG","com.kekestudio.kimchi.one"); RUN=PKGID+".test/androidx.test.runner.AndroidJUnitRunner"
def inst(method,**a):
    cmd=["adb","-s",T,"shell","am","instrument","-w","-r"]+sum([["-e",k,v] for k,v in a.items()],[])+["-e","class",f"com.kekestudio.kimchi.OnestoreDoListTest#{method}",RUN]
    try: o=subprocess.run(cmd,capture_output=True,text=True,timeout=330).stdout
    except Exception as e: return {"err":str(e)}
    m=re.search(r"result64=(\S+)",o)
    return json.loads(base64.b64decode(m.group(1))) if m else {"err":o[-400:]}
def q1(s): return "'"+s.replace("'","")+"'"
subprocess.run(["adb","-s",T,"shell","input","keyevent","KEYCODE_WAKEUP"])
print("backup",inst("backup"),flush=True)
rf=f"{OUT}/result-{SC}{TAG}.json"; res=json.load(open(rf)) if os.path.exists(rf) else []; done={r["n"] for r in res}
try:
    for n,it in enumerate(items,1):
        if (only and str(n) not in only) or n in done or (SECT and it["section"]!=SECT): continue
        q=compose(it,SC)
        r=inst("one",q64=base64.b64encode(q.encode()).decode(),key=q1(it["ask"]),title=q1(it.get("title","")))
        if "err" in r: r={"sec":0,"answered":False,"text":"(시험 오류) "+r["err"][-200:],"actions":[],"tools":[],"hand":"","focus":""}
        cards=[x.get("type") for x in r["actions"]]; text=r["text"]
        verdict,bad=judge(it,SC,text,cards,r["tools"],r["sec"],answered=r["answered"])
        if r["hand"] and not r["answered"]: verdict,bad,text="PASS",["사용자에게 넘김"],"(넘김) "+r["hand"]
        res.append({"n":n,"scenario":SC,"section":it["section"],"ask":it["ask"],"q":q,"sec":r["sec"],"tools":r["tools"],"cards":cards,"actions":r["actions"],"answer":text,"verdict":verdict,"why":bad,"focus":r["focus"]})
        print(f"[{SC}][{verdict}] {n}. {it['ask']} ({r['sec']}s) {'·'.join(bad)} | 도구 {r['tools']} | 카드 {cards}",flush=True)
        with open(f"{OUT}/{SC}{TAG}-{n:03d}.png","wb") as f: subprocess.run(["adb","-s",T,"exec-out","screencap","-p"],stdout=f)
        json.dump(res,open(rf,"w"),ensure_ascii=False,indent=1)
finally:
    print("restore",inst("restore"),flush=True)
