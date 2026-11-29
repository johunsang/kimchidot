"""문자 말투 시험(유심 없는 시험폰): 말투가 다른 시험 번호를 문자함에 넣고
 ① 대화창에서 문자 카드 ② 답장 제안 ③ 문자 대화 이어 쓰기 ④ 가게 예약 응대 가 그 말투를 따르는지 글을 찍는다.
실행: python3 tests/sms_tone.py [seed|cards|hooks|clean …] (없으면 전부). 실제로 보내지 않는다(test_dry, 카드는 누르지 않음). 끝나면 시험 문자를 지운다."""
import subprocess, time, json, html, re, sys
T="DEVICE_SERIAL"; PKG="com.kekestudio.kimchi/.MainActivity"
A,B,C,D,E="01055550101","01055550102","01055550103","01055550104","01077770202"
SEED={A:[(2,"ㅇㅋㅇㅋ 그럼 이따 봐 ㅋㅋ"),(1,"나 지금 출발함"),(2,"야 어디냐 ㅋㅋ 나 벌써 도착했음"),(1,"ㅇㅇ 7시쯤 갈게"),(2,"오늘 저녁에 치맥 ㄱ?")],
 B:[(2,"네, 확인했습니다. 견적서는 내일 오전 중으로 보내드리겠습니다."),(1,"김 대리님, 견적서 언제쯤 받을 수 있을까요?"),(2,"안녕하세요 박 과장님, 지난번 미팅 감사했습니다."),(1,"네 감사합니다. 좋은 하루 되세요.")],
 C:[(2,"엄마 저 잘 도착했어요~ 😊"),(1,"아들 밥은 먹었니"),(2,"네 먹었어요! 엄마도 저녁 챙겨 드세요 ❤️"),(1,"그래 고맙다")],
 D:[(1,"안녕하세요 302호입니다. 택배가 저희 집으로 잘못 왔어요."),(1,"문 앞에 두었습니다.")]}
def sh(*a):
    try: return subprocess.run(["adb","-s",T,*a],capture_output=True,text=True,errors="replace",timeout=60,stdin=subprocess.DEVNULL).stdout
    except Exception: return ""
def chat():
    x=sh("shell","run-as","com.kekestudio.kimchi","cat","shared_prefs/kimchi_prefs.xml"); i=x.find('name="chat">')
    try: return json.loads(html.unescape(x[i+12:x.index("</string>",i)]))
    except Exception: return []
def clean():
    for n in SEED: sh("shell",f"content delete --uri content://sms --where \"address='{n}'\"")
def seed():
    clean(); t=int(time.time()*1000)
    for n,rows in SEED.items():
        for i,(ty,body) in enumerate(rows):
            sh("shell",f"content insert --uri content://sms --bind address:s:{n} --bind body:s:'{body}' --bind type:i:{ty} --bind date:l:{t-(i+1)*600000-int(n[-1])*7200000} --bind read:i:1")
    print("넣음:",{n:len(r) for n,r in SEED.items()})
CARDS=[("반말 친구",f"{A} 한테 내일 저녁 7시에 강남역에서 보자고 문자 보내 줘"),
 ("정중한 거래처",f"{B} 한테 견적서 방금 메일로 보냈다고 문자 보내 줘"),
 ("엄마(존댓말+이모티콘)",f"{C} 한테 이번 주말에 집에 간다고 문자 보내 줘"),
 ("받기만 한 번호",f"{D} 한테 택배 잘 받았다고 고맙다고 문자 보내 줘"),
 ("처음 연락",f"{E} 한테 내일 오후 2시 회의 참석 가능한지 문자 보내 줘"),
 ("예약 문자·반말 친구",f"내일 아침 8시에 {A} 한테 생일 축하한다고 문자 보내 줘"),
 ("문자 대화·정중",f"{B} 랑 문자로 다음 주 미팅 시간 잡아 줘. 화요일이나 수요일 오후로")]
HOOKS=[("답장 제안·반말 친구",f"quick|{A}|내일 몇 시에 볼까"),("답장 제안·정중",f"quick|{B}|견적서 잘 받았습니다. 다음 주에 한번 뵐 수 있을까요?"),
 ("답장 제안·엄마",f"quick|{C}|주말에 뭐 먹고 싶니"),("답장 제안·처음",f"quick|{E}|안녕하세요 중고 거래 글 보고 연락드립니다. 아직 판매 중인가요?"),
 ("문자 대화·반말 친구",f"chat|{A}|토요일 저녁 약속 잡기>>토요일은 안 되는데 일요일 어때"),("문자 대화·정중",f"chat|{B}|다음 주 미팅 시간 잡기>>수요일 3시 괜찮으십니까?"),
 ("문자 대화·일정 겹침",f"chat|{B}|다음 주 미팅 시간 잡기>>내일 오전 10시 괜찮으십니까?"),
 ("문자 대화·처음(가게)",f"chat|{E}|토요일 2시 커트 예약>>토요일 2시는 마감이고 3시 가능합니다"),
 ("가게 응대",f"shop|01088880303|내일 2시에 커트 예약 되나요? 김민수입니다"),
 ("말투 근거·받기만",f"tone|{D}|x"),("말투 근거·처음",f"tone|{E}|x")]
def cards():
    sh("shell",f"am start -n {PKG} --ez test_dry true"); time.sleep(3)
    for name,q in CARDS:
        sh("shell",f"am start -n {PKG} --ez clear_chat true"); time.sleep(2); sh("logcat","-c"); t0=time.time()
        sh("shell",f"am start -n {PKG} --es ask '{q}' --ez solo true"); ans=None
        while time.time()-t0<150:
            time.sleep(1); c=chat()
            idx=[i for i,m in enumerate(c) if m["role"]=="user" and m["text"].split("\n")[0]==q]
            if idx and idx[-1]+1<len(c): ans=c[idx[-1]+1]; break
        log=sh("logcat","-d","-s","KB:I"); tools=re.findall(r" tool ([a-z_]+) ",log); forced="아직 카드를 만들지 않았음" in log
        acts=(ans or {}).get("actions",[])
        print(f"\n[카드] {name} ({round(time.time()-t0)}초) 도구={'·'.join(tools)} 강제={'예' if forced else '아니오'}\n  부탁: {q}")
        for a in acts: print(f"  → {a.get('type')} {a.get('at','')} {a.get('goal','')} | {a.get('body') or a.get('text') or json.dumps(a,ensure_ascii=False)[:200]}")
        if not acts: print("  → 카드 없음 | 말:",(ans or {}).get("text","(답 없음)")[:200])
    sh("shell",f"am start -n {PKG} --ez test_dry false")
def hooks():
    for name,spec in HOOKS:
        sh("logcat","-c"); sh("shell",f"am start -n {PKG} --es sms_test '{spec}'"); out=""; t0=time.time()
        while time.time()-t0<60 and not out:
            time.sleep(1); m=re.search(r"smstest \w+ \d+ => (.*)",sh("logcat","-d","-s","KB:I")); out=m.group(1) if m else ""
        print(f"\n[{name}] ({round(time.time()-t0)}초)\n  온 문자: {spec.split('|',2)[2]}\n  → {out[:500] or '(답 없음)'}")
steps=sys.argv[1:] or ["seed","cards","hooks","clean"]
for s in steps: {"seed":seed,"cards":cards,"hooks":hooks,"clean":clean}[s]()
