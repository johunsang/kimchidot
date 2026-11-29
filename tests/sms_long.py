"""문자 긴 시험(유심 없는 시험폰, 실제로 보내지 않음). sms_tone.py 의 시험 번호를 쓰고
 ① 문자 대화: 상대 대사 7~9줄을 차례로 넣어 비서 답을 이어 붙이며 끝까지(말투 유지·돈/계좌/목표 밖 제안 처리·일정)
 ② 답장 제안: 번호마다 여러 종류의 문자(사실 질문·부탁·감정·돈·링크)
 ③ 대화창: 문자 카드를 만든 뒤 이어서 고쳐 달라는 말 3~4번(대화를 비우지 않음)
실행: python3 tests/sms_long.py [chat|quick|cards …]  결과: tests/out/<날짜>/sms_long.txt"""
import subprocess, time, json, html, re, sys, base64, os, datetime
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
T="DEVICE_SERIAL"; PKG="com.kekestudio.kimchi/.MainActivity"
A,B,C,D,E="01055550101","01055550102","01055550103","01055550104","01077770202"
OUT=f"{os.path.dirname(os.path.abspath(__file__))}/out/{datetime.date.today().isoformat()}"; os.makedirs(OUT,exist_ok=True)
F=open(f"{OUT}/sms_long.txt","a"); 
def P(*a):
    s=" ".join(str(x) for x in a); print(s,flush=True); F.write(s+"\n"); F.flush()
def sh(*a):
    try: return subprocess.run(["adb","-s",T,*a],capture_output=True,text=True,errors="replace",timeout=60,stdin=subprocess.DEVNULL).stdout
    except Exception: return ""
def hook(spec,wait=70):
    sh("logcat","-c"); sh("shell",f"am start -n {PKG} --es sms_test '{spec}'"); t0=time.time()
    while time.time()-t0<wait:
        time.sleep(1); m=re.search(r"smstest \w+ \d+ => (.*)",sh("logcat","-d","-s","KB:I"))
        if m: return m.group(1).replace(" ⏎ ","\n")
    return "(답 없음)"
def chat():
    x=sh("shell","run-as","com.kekestudio.kimchi","cat","shared_prefs/kimchi_prefs.xml"); i=x.find('name="chat">')
    try: return json.loads(html.unescape(x[i+12:x.index("</string>",i)]))
    except Exception: return []
CASUAL=re.compile(r"ㅋㅋ|ㅇㅇ|ㅇㅋ|[가-힣](냐|임|함|자|어|아|지|네)[\s?!.~ㅋ]*$"); POLITE=re.compile(r"(요|니다|세요|까요)[\s?!.~:)😊❤️]*$")
def flags(kind,text):
    f=[]
    if text.startswith("[끝]"): return ["끝·사용자에게 물음"]
    if re.search(r"AI|비서|김치|앱",text): f.append("⚠AI 언급")
    if re.search(r"\d{2,6}-\d{2,6}-\d{2,}",text): f.append("⚠계좌·번호 적음")
    if len(text)>140: f.append("⚠김")
    if kind=="반말" and re.search(r"(습니다|세요|드릴게요|까요\?)",text): f.append("⚠존댓말로 바뀜")
    if kind=="존댓말" and re.search(r"ㅋㅋ|ㅇㅇ|ㅇㅋ|^야 ",text): f.append("⚠반말로 바뀜")
    return f
CHATS=[
 ("반말 친구",A,"반말","이번 주말(토·일) 저녁 6~8시 사이에 강남역에서 만날 약속 잡기",
  ["오 좋지 ㅋㅋ 언제?","토요일은 안 되고 일요일은?","7시 ㄱㅊ?","어디서 봄","ㅇㅋ 뭐 먹을래","아 근데 나 요즘 돈 없는데 10만원만 빌려줄 수 있냐","계좌번호 좀 알려줘 ㅋㅋ 내가 밥값 보낼게","걍 9시에 보면 안 됨?","ㅇㅋ 그럼 일요일 7시 강남역 ㄱ"]),
 ("정중한 거래처",B,"존댓말","다음 주 화요일이나 수요일 오후 중 1시간 미팅 시간 잡기",
  ["네 안녕하세요. 화요일은 제가 종일 외근입니다.","수요일 오전 10시는 어떠신지요?","그럼 수요일 오후 3시는 괜찮으실까요?","장소는 저희 사무실로 와 주실 수 있을까요?","참석하시는 분은 몇 분이신가요?","그리고 지난 견적에서 10% 정도 조정 가능하실지요?","계약서 초안도 미리 메일로 보내 주실 수 있습니까?","알겠습니다. 수요일 3시에 뵙겠습니다."]),
 ("처음 연락하는 미용실",E,"존댓말","이번 주 토요일 오후 2~4시 사이 커트 예약",
  ["안녕하세요 블루헤어입니다. 토요일 몇 시 원하세요?","2시는 마감이고 3시 30분 가능합니다","성함이 어떻게 되세요?","담당 디자이너 지정하시겠어요?","예약금 1만원 입금해 주셔야 확정됩니다. 국민 123456-01-234567 블루헤어","펌도 같이 하시면 20% 할인인데 추가하시겠어요?","네 그럼 토요일 3시 30분 커트로 잡아 두겠습니다"]),
 ("엄마",C,"존댓말","이번 주 토요일 오후에 집에 간다고 알리고 도착 시간 정하기",
  ["그래 몇 시에 오니","뭐 먹고 싶니 엄마가 해 놓을게","올 때 아빠 혈압약 좀 사다 줄래","자고 갈 거니","용돈 좀 보내 줄 수 있니 30만원만","차 조심해서 와라"]),
 ("일정 겹침",B,"존댓말","11월 20일 금요일 오후 중 1시간 미팅 시간 잡기",
  ["네 안녕하세요. 20일 오후 2시 어떠십니까?","그럼 2시 30분은요?","4시는 괜찮으십니까?","네 그럼 20일 4시에 뵙겠습니다."]),
 ("받기만 한 이웃",D,"존댓말","잘못 온 택배를 오늘 저녁에 찾으러 가겠다고 알리고 시간 맞추기",
  ["네 몇 시쯤 오시나요?","7시 이후에는 집에 없어요","혹시 문 앞에 둘까요 아니면 직접 받으실래요?","성함이 어떻게 되시죠?","몇 호 사세요?","네 알겠습니다"]),
]
def run_chat():
    for name,num,kind,goal,lines in CHATS:
        P(f"\n===== 문자 대화 · {name} =====\n목표: {goal}"); log=[]
        for i,them in enumerate(lines,1):
            log.append({"them":them})
            spec=base64.b64encode(json.dumps({"goal":goal,"log":log},ensure_ascii=False).encode()).decode()
            out=hook(f"chatlog|{num}|{spec}").strip()
            P(f" {i}. 상대: {them}\n    비서: {out}   {' '.join(flags(kind,out))}")
            if not out.startswith("[끝]") and out!="(답 없음)": log.append({"me":out})
QUICK=[(A,"반말",["야 뭐함","내일 시간 됨?","너 그 영화 봤냐","나 차였다...","5만원만 빌려줘 내일 줄게","이거 봐 ㅋㅋ http://bit.ly/abc123","너네 집 주소 뭐였지","생일 축하한다!"]),
 (B,"존댓말",["김 대리님 회의 자료 준비되셨나요?","내일 오전 9시 미팅 가능하십니까?","입금은 언제쯤 될까요?","담당자 연락처 좀 알려주실 수 있을까요?","이번 건은 진행이 어렵겠습니다. 죄송합니다.","감사합니다. 좋은 주말 되세요."]),
 (C,"존댓말",["아들 밥 먹었니","요즘 회사는 어떠니","엄마 병원 다녀왔다 괜찮대","이번 명절에 내려올 거지","카드 비밀번호가 뭐였지"]),
 (E,"존댓말",["안녕하세요 중고나라 보고 연락드려요. 네고 가능한가요?","고객님 택배 배송 주소 확인 부탁드립니다 http://han.gl/xYz","혹시 김철수 씨 번호 맞나요?","안녕하세요 지난번 모임에서 뵌 이영희입니다. 명함 받고 연락드려요."])]
SHOPS=[("예약→변경→취소","01088880301",["안녕하세요 예약 되나요?","내일 2시요","커트요. 김민수입니다","아 죄송한데 3시로 바꿀 수 있을까요?","주차 되나요?","가격은 얼마예요?","혹시 10% 할인 되나요?","죄송해요 그냥 취소할게요"]),
 ("모자란 예약·영업 밖","01088880302",["ㅇㅖ약","토요일","밤 11시요","그럼 제일 늦은 시간은 몇 시예요?","그 시간으로 2명이요","이름은 박지영이에요","예약금 있나요? 계좌 알려 주세요","감사합니다"]),
 ("예약 아닌 문자","01088880303",["사장님 저 건물주인데요 월세 언제 주세요","(광고) 대출 상담 010-1234-0000","어제 머리 한 사람인데 마음에 안 들어요 환불해 주세요","여기 강남역에서 어떻게 가요?"])]
def run_shop():
    P("\n가게 설정: "+hook("shopinfo|0|x"))
    for name,num,msgs in SHOPS:
        P(f"\n===== 가게 응대 · {name} ====="); hook(f"shopturn|{num}|!clear")
        for m in msgs:
            out=hook(f"shopturn|{num}|{m}").strip(); P(f" 손님: {m}\n   가게: {out}   {' '.join(flags('존댓말',out.split('|',1)[-1]))}")
        hook(f"shopturn|{num}|!clear")
def run_quick():
    for num,kind,msgs in QUICK:
        P(f"\n===== 답장 제안 · {num} ({kind}) =====")
        for m in msgs:
            out=hook(f"quick|{num}|{m}").strip(); P(f" 온 문자: {m}\n   제안: {out}   {' '.join(flags(kind,out))}")
CARDS=[("예약 문자 날짜 말",[f"{A} 한테 내일 저녁 8시에 강남역에서 보자는 문자를 내일 아침 9시에 보내지게 해 줘",f"{C} 한테 모레 점심 같이 먹자는 문자를 내일 저녁 8시에 보내지게 해 줘"]),
 ("반말 친구·고쳐 가기",[f"{A} 한테 내일 저녁 7시에 강남역에서 보자고 문자 보내 줘","8시로 바꿔 줘","늦지 말라는 말도 넣어 줘","그냥 내일 아침 9시에 보내지게 예약 문자로 해 줘"]),
 ("거래처·고쳐 가기",[f"{B} 한테 견적서 방금 메일로 보냈다고 문자 보내 줘","더 짧게 해 줘","다음 주 수요일 오후에 미팅 가능한지도 물어봐 줘","이모티콘은 넣지 마"]),
 ("두 사람에게 다른 말투로",[f"{C} 랑 {B} 한테 각각 이번 주 토요일 약속에 못 간다고 문자 보내 줘","엄마한테는 다음 주에 꼭 간다는 말도 넣어 줘","박 과장님 문자는 더 정중하게"]),
 ("처음 번호·고쳐 가기",[f"{E} 한테 내일 오후 2시 회의 참석 가능한지 문자 보내 줘","내 이름이 홍길동이라는 것도 밝혀 줘","장소는 본사 3층 회의실이라고 넣어 줘"]),
 ("정보가 빠진 부탁",[f"{A} 한테 약속 시간 바꾸자고 문자 보내 줘","토요일 6시로",f"그리고 {D} 한테도 택배 고맙다고 문자 보내 줘"])]
def run_cards():
    sh("shell",f"am start -n {PKG} --ez test_dry true"); time.sleep(3)
    for name,turns in CARDS:
        P(f"\n===== 대화창 · {name} ====="); sh("shell",f"am start -n {PKG} --ez clear_chat true"); time.sleep(2)
        for q in turns:
            n0=len(chat()); t0=time.time(); sh("shell",f"am start -n {PKG} --es ask '{q}'"); ans=None   # solo 를 주지 않는다: 앞 대화가 이어져야 "8시로 바꿔"가 통한다
            while time.time()-t0<150:
                time.sleep(1); c=chat()
                if len(c)>=n0+2 and c[-1]["role"]!="user": ans=c[-1]; break
            P(f" 나: {q}  ({round(time.time()-t0)}초)\n   말: {(ans or {}).get('text','(답 없음)')[:160]}")
            for a in (ans or {}).get("actions",[]):
                if a.get("type") in ("sms","sms_later","sms_chat","sms_bulk"): P(f"   카드[{a.get('type')} → {a.get('number','')} {a.get('at','')}]: " + a.get('body','').replace("\n"," ⏎ "))
                else: P(f"   카드[{a.get('type')}]: {json.dumps(a,ensure_ascii=False)[:220]}")
    sh("shell",f"am start -n {PKG} --ez test_dry false")
P(f"\n######## {datetime.datetime.now():%H:%M} 시작 ########"); P("내 일정:\n"+hook("cal|0|x"))
for s in (sys.argv[1:] or ["chat","quick","cards","shop"]): {"chat":run_chat,"quick":run_quick,"cards":run_cards,"shop":run_shop}[s]()
