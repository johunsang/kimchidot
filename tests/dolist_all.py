"""해줘 전수 시험(상황별). 시험폰에서 해줘 항목 159개를 상황 3가지로 돌린다.
  base  = 기본(첫 선택지, 곳은 안 정함, 글 칸은 예시 값)
  blank = 빈 값(선택 칸·글 칸을 비움 → 지어내지 않고 객관식으로 되묻는지)
  alt   = 다른 선택(마지막 선택지, 날짜·시각·인원을 다르게, 곳을 정해 줌)
실행: python3 tests/dolist_all.py [base,blank,alt] [항목번호,…]   (이어 하기: 이미 한 것은 건너뜀)
결과: tests/out/<날짜>/dolist/result-<상황>.json · 화면 <상황>-NNN.png. 시험 중에는 test_dry 로 전화·문자·알람이 실제로 나가지 않는다.
주의: 항목마다 대화를 비운다. 시험폰을 사용자가 쓰고 있으면 돌리지 말 것.
"""
import subprocess, time, json, html, re, os, sys, datetime
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from dolist_judge import judge
T="DEVICE_SERIAL"; PKG="com.kekestudio.kimchi/.MainActivity"
HERE=os.path.dirname(os.path.abspath(__file__))
OUT=f"{HERE}/out/{datetime.date.today().isoformat()}/dolist"; os.makedirs(OUT,exist_ok=True)
items=json.load(open(f"{HERE}/fixtures/doforms.json"))
SCEN=(sys.argv[1].split(",") if len(sys.argv)>1 else ["base","blank","alt"])
only=set(sys.argv[2].split(",")) if len(sys.argv)>2 else None
SAMPLE={"물건":"에어팟 프로 2","누구":"엄마","받는 사람":"엄마","내용":"오늘 조금 늦어요","할 일":"은행 가기","생일":"3월 5일","회사":"SK텔레콤","용건":"요금제 문의",
 "번호":"010-1234-5678","종목":"삼성전자","편명":"KE123","출발":"서울","도착":"부산","지역":"서울 마포구","어디":"제주","나라":"일본","가수":"아이유","팀":"LG 트윈스",
 "주제":"동네 카페 후기","무엇":"바닷가에서 뛰노는 강아지","무엇을":"서울 마포구","학교 이름":"서울초등학교","영상 주소":"https://www.youtube.com/watch?v=dQw4w9WgXcQ",
 "기사 주소":"https://news.naver.com","작품":"오징어 게임","생년월일":"1990-05-03","나이":"34","사는 곳":"서울 마포구","차종":"아반떼","연식":"2021","사이즈":"270",
 "관심 주제":"AI","습관":"걷기 30분","목표":"5kg 감량","지원 직무":"마케팅","팝업 이름":"무신사 팝업","야영장":"설악산","장소":"서울숲","숙소":"롯데호텔 서울","요청":"늦은 체크인",
 "빌릴 곳":"김포공항","반납":"다음 날 18:00","노선":"인천-뉴욕","기간":"12/20~12/24","타는 곳":"마포","음력 생일":"음력 3월 5일","버릴 것":"소파","잃은 곳":"2호선 강남역",
 "어느 방":"가족방","어떤 메일":"택배 안내 메일","할 말":"고마워요","예산":"보증금 3억","스키장":"","항공사":"대한항공","쓰는 카드·항공사":"신한카드","관심 분야":"화장품",
 "회사 위치":"","정류장":"","버스 번호":"","동네":"","송장 번호":"","브랜드":"","최대 가격":"","원하는 가격":"","증상":"","물어볼 것":"","받을 때 할 말":"","누구(번호)":"",
 "목적지":"부산","보험사":"삼성화재","글":"오늘 회의는 몇일에 하는게 좋을까요 않되면 내일 뵈요","약 이름":"타이레놀, 이부프로펜","아이 생년월일":"2025-03-05","사업자번호":"124-81-00998","어디 근처":"","검사 만료일":"","보험 만기일":"","만료일":"",
 "영화":"","재밌게 본 작품":"","한마디 느낌":"소리가 좋아요","어느 말로":"영어","사이트":"","누가 읽나요":"","작년 소득":"","아이 나이":"6살","도착할 시각":"18:00","어디로":"강남역"}
PLACE={"가게":"스타벅스 홍대입구역점","병원":"연세세브란스병원","식당":"명동교자 본점","미용실":"준오헤어 홍대점","숙소":"롯데호텔 서울","곳":"서울숲"}
def sh(*a):
    try: return subprocess.run(["adb","-s",T,*a],capture_output=True,text=True,timeout=60).stdout
    except Exception: return ""
def chat():
    x=sh("shell","run-as","com.kekestudio.kimchi","cat","shared_prefs/kimchi_prefs.xml"); i=x.find('name="chat">')
    try: return json.loads(html.unescape(x[i+12:x.index("</string>",i)]))
    except Exception: return []
def compose(it,sc):
    lines=[]; memo=[]
    for s in it["slots"]:
        k,kind,opts,optional=s["key"],s["kind"],s["opts"],s.get("optional",False)
        if kind=="place":
            v="" if sc!="alt" else "마지막 메모 참고"
            if sc=="alt": memo.append(f"{k}: {PLACE.get(k,'홍대입구역 근처 '+k)}")
        elif kind=="text":
            v=SAMPLE.get(k,"") if sc!="blank" else ""
            if v: memo.append(f"{k}: {v}"); v="마지막 메모 참고"
        elif kind=="date": v={"base":"내일","blank":"" if optional else "내일","alt":"이번 주 토요일"}[sc]
        elif kind=="time": v={"base":(opts or ["19:00"])[0],"blank":"" if optional else (opts or ["19:00"])[0],"alt":(opts or ["10:00"])[-1]}[sc]
        elif kind=="count": v={"base":"2박" if k=="박" else "2명","blank":"" if optional else ("1박" if k=="박" else "1명"),"alt":"3박" if k=="박" else "4명"}[sc]
        else: v=("" if (sc=="blank" and optional) else (opts[-1] if sc=="alt" else opts[0])) if opts else ""
        lines.append(f"- {k}: "+(v if v else ("(정하지 않음)" if kind=="place" else "(비움)")))
    if memo: lines.append("- 메모: "+", ".join(memo))
    return it["ask"]+"\n"+"\n".join(lines)
while True:
    try: os.mkdir("/tmp/kimchi-device.lock"); break
    except FileExistsError: time.sleep(15)
open("/tmp/kimchi-device.lock/owner","w").write("dolist-all")
try:
    sh("shell","input","keyevent","KEYCODE_WAKEUP")
    sh("shell",f"am start -n {PKG} --ez test_dry true"); time.sleep(3)
    for sc in SCEN:
        rf=f"{OUT}/result-{sc}.json"
        res=json.load(open(rf)) if os.path.exists(rf) else []
        done={r["n"] for r in res}
        for n,it in enumerate(items,1):
            if (only and str(n) not in only) or n in done: continue
            q=compose(it,sc); qq=q.replace("\n","\\n").replace("'","")
            # 앞 항목이 회의 녹음 같은 다른 화면을 띄워 두면 그 뒤 부탁이 전부 막힌다(2026-11-22: 95번 뒤 18개 답 없음). 메인 화면이 아니면 앱을 껐다 켠다
            fw=sh("shell","dumpsys window | grep mCurrentFocus")
            if "com.kekestudio.kimchi/" in fw and "MainActivity" not in fw:
                sh("shell","am force-stop com.kekestudio.kimchi"); time.sleep(1); sh("shell",f"am start -n {PKG} --ez test_dry true"); time.sleep(4)
            sh("shell",f"am start -n {PKG} --ez clear_chat true"); time.sleep(2); sh("logcat","-c"); t0=time.time()
            hand=None
            sh("shell",f"am start -n {PKG} --es ask '{qq}' --es skill '{it['ask']}' --ez form true --ez solo true"); ans=None
            while time.time()-t0<240:
                time.sleep(4); c=chat()
                idx=[i for i,m in enumerate(c) if m["role"]=="user" and m["text"].split("\n")[0]==it["ask"]]
                if idx and idx[-1]+1<len(c): ans=c[idx[-1]+1]; break
                # 로그인·본인인증에서 사용자에게 넘기고 기다리는 중이면('이어서 해' 막대) 답 없음이 아니라 넘김이다(2026-11-15: 이것을 실패로 세고 있었다)
                if time.time()-t0>30:
                    sh("shell","uiautomator","dump","/sdcard/u.xml"); x=sh("exec-out","cat","/sdcard/u.xml")
                    if 'text="이어서 해"' in x:
                        tx=re.findall(r'text="([^"]{6,})"',x); k=[i for i,v in enumerate(tx) if v=="이어서 해"]
                        hand=html.unescape(tx[k[0]-1]) if k and k[0]>0 else "사용자 차례"; break
            log=sh("logcat","-d","-s","KB:I")
            tools=[m.group(1) for m in re.finditer(r" tool ([a-z_]+) ",log)]
            cards=[x.get('type') for x in (ans or {}).get('actions',[])]
            text=(ans or {}).get("text","")
            sec=int(time.time()-t0)
            verdict,bad=judge(it,sc,text,cards,tools,sec,answered=bool(ans))
            if hand and not ans: verdict,bad,text="PASS",["사용자에게 넘김"],"(넘김) "+hand
            res.append({"n":n,"scenario":sc,"section":it["section"],"ask":it["ask"],"q":q,"sec":sec,"tools":tools,"cards":cards,"answer":text,"verdict":verdict,"why":bad})
            print(f"[{sc}][{verdict}] {n}. {it['ask']} ({sec}s) {'·'.join(bad)} | 카드 {cards}",flush=True)
            with open(f"{OUT}/{sc}-{n:03d}.png","wb") as f: subprocess.run(["adb","-s",T,"exec-out","screencap","-p"],stdout=f)
            json.dump(res,open(rf,"w"),ensure_ascii=False,indent=1)
finally:
    sh("shell",f"am start -n {PKG} --ez test_dry false")
    subprocess.run(["rm","-rf","/tmp/kimchi-device.lock"])
print("끝")
