"""화면 들여다보기(시험 통로 sms_test probe): python3 tests/probe.py <주소> [js 식]"""
import subprocess, re, time, sys
T="DEVICE_SERIAL"; PKG="com.kekestudio.kimchi/.MainActivity"
def sh(*a): return subprocess.run(["adb","-s",T,*a],capture_output=True,text=True,errors="replace",timeout=60,stdin=subprocess.DEVNULL).stdout
spec="probe|"+__import__("os").environ.get("W","0")+"|"+(f"js:{sys.argv[2]}>>" if len(sys.argv)>2 else "")+sys.argv[1]
sh("logcat","-c"); subprocess.run(["adb","-s",T,"shell","am","start","-n",PKG,"--es","sms_test","'"+spec.replace("'","'\\''")+"'"],capture_output=True,stdin=subprocess.DEVNULL); t0=time.time()
while time.time()-t0<90:
    time.sleep(2); m=re.search(r"smstest probe \d+ => (.*)",sh("logcat","-d","-s","KB:I"))
    if m: print(m.group(1).replace(" ⏎ ","\n")); break
else: print("(답 없음)")
