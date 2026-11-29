"""가격 알림 값 읽기 시험: 쇼핑몰마다 검색 화면에서 상품 3개를 골라 상품 화면을 열고, 읽은 값을 목록 값과 견준다.
실행: python3 tests/price_read.py [몰 이름 …]   (시험 통로 sms_test pwmall, DEBUG 빌드)
'기준 주고'가 실제 쓰임이다(등록할 때 지금 값·목표가를 알고 있다). '기준 없이'는 참고."""
import subprocess, re, time, sys, urllib.parse
T="DEVICE_SERIAL"; PKG="com.kekestudio.kimchi/.MainActivity"
q=urllib.parse.quote; RAMEN=q("신라면 5개입"); SOCK=q("나이키 양말"); CREAM=q("닥터지 수분크림")
MALLS={"쿠팡":f"https://www.coupang.com/np/search?q={RAMEN}","네이버쇼핑":f"https://msearch.shopping.naver.com/search/all?query={RAMEN}",
 "11번가":f"https://search.11st.co.kr/MW/search?searchKeyword={RAMEN}","G마켓":f"https://m.gmarket.co.kr/n/search?keyword={RAMEN}",
 "다나와":f"https://search.danawa.com/mobile/dsearch.php?keyword={RAMEN}","에누리":f"https://m.enuri.com/m/search.jsp?keyword={RAMEN}",
 "컬리":f"https://www.kurly.com/search?sword={q('신라면')}","올리브영":f"https://m.oliveyoung.co.kr/m/search/getSearchMain.do?query={CREAM}",
 "무신사":f"https://www.musinsa.com/search/goods?keyword={SOCK}","다이소몰":f"https://prdm.daisomall.co.kr/main/ds/dsl/SCR_DSL_0015?searchTerm={q('수세미')}",
 "지그재그":f"https://zigzag.kr/search?keyword={q('양말')}","에이블리":f"https://mobile.a-bly.com/search/search-result?query={q('양말')}",
 "29CM":f"https://www.29cm.co.kr/store/search?keyword={q('양말')}","알리":f"https://ko.aliexpress.com/w/wholesale-{q('양말')}.html",
 "SSG":f"https://m.ssg.com/search.ssg?query={RAMEN}","옥션":f"https://browse.auction.co.kr/m/search?keyword={RAMEN}"}
def sh(*a): return subprocess.run(["adb","-s",T,*a],capture_output=True,text=True,errors="replace",timeout=60,stdin=subprocess.DEVNULL).stdout
def hook(spec,wait=150):
    sh("logcat","-c"); sh("shell",f"am start -n {PKG} --es sms_test '{spec}'"); t0=time.time()
    while time.time()-t0<wait:
        time.sleep(2); m=re.search(r"smstest \w+ \d+ => (.*)",sh("logcat","-d","-s","KB:I"))
        if m: return m.group(1).replace(" ⏎ ","\n")
    return "(답 없음)"
good=bad=0
for name in (sys.argv[1:] or MALLS):
    out=hook(f"pwmall|0|{MALLS[name]}"); print(f"\n== {name}\n{out}",flush=True)
    good+=out.count("기준 주고")-len(re.findall(r"기준 주고 \d+\(다름\)",out)); bad+=len(re.findall(r"기준 주고 \d+\(다름\)",out))
    raw_bad=globals().get("raw_bad",0)+len(re.findall(r"기준 없이 \d+\(다름\)",out))
print(f"\n기준 주고 읽기: 맞음(같음·비슷) {good} · 다름 {bad} / 기준 없이 다름 {raw_bad}")
