"""김치닷 v5 디자인 리소스 (2026-11-14 로고·디자인 다시 만들기)

로고 = 김치 빨강 둥근 네모 + 흰 눈 두 개 ("닷"). 원본 docs/art/v5/dot.svg
조작 아이콘 = Phosphor Icons (MIT) docs/art/v5/icons/*.svg → 흰색 VectorDrawable ic5_*.xml (코드에서 imageTintList 로 색)
필요: rsvg-convert, Pillow.  실행: python3 tools/make_logo_v5.py   (make_design.py 뒤에 돌려야 로고가 덮어써진다)
"""
import os, re, subprocess, tempfile
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ART = f"{ROOT}/docs/art/v5"
RES = f"{ROOT}/app/src/main/res"
TMP = tempfile.mkdtemp()


def raster(svg, px):
    out = f"{TMP}/{os.path.basename(svg)}.{px}.png"
    subprocess.run(["rsvg-convert", "-w", str(px), "-h", str(px), svg, "-o", out], check=True)
    return Image.open(out).convert("RGBA")


face = raster(f"{ART}/dot.svg", 1024)
face = face.crop(face.getbbox())                       # 둥근 네모만

nodpi = f"{RES}/drawable-nodpi"
# 1) 앱 안 얼굴(친구 대화 등 그림으로 쓰는 곳). 대화 화면은 DotFace 가 직접 그린다
face.resize((192, 192), Image.LANCZOS).save(f"{nodpi}/ic3_logo.webp", lossless=True)
face.resize((256, 256), Image.LANCZOS).save(f"{nodpi}/ic3_mascot.webp", lossless=True)
face.resize((720, 720), Image.LANCZOS).save(f"{nodpi}/ic3_mascot_wave.webp", quality=95)


# 2) 앱 아이콘: 바탕 = 빨강 그러데이션(ic_launcher_bg.xml), 앞면 = 흰 눈 두 개
def eyes(n, color=(255, 255, 255, 255)):
    """108dp 칸 기준: 타원 눈 두 개(너비 10dp·높이 14.5dp·간격 11dp) — 길쭉한 막대는 일시정지 표시처럼 보여서 타원"""
    k = n / 108
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    w, h, gap = 10 * k, 14.5 * k, 11 * k
    top = (n - h) / 2 - 1.5 * k
    for x in ((n - gap) / 2 - w, (n + gap) / 2):
        d.ellipse((x, top, x + w, top + h), fill=color)
    return im


for d, k in {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}.items():
    n = int(108 * k)
    big = eyes(n * 4).resize((n, n), Image.LANCZOS)       # 크게 그려 줄여서 가장자리 매끈하게
    big.save(f"{RES}/mipmap-{d}/ic_launcher_fg.png")
    big.save(f"{RES}/mipmap-{d}/ic_launcher_mono.png")
    m = int(48 * k)
    face.resize((m, m), Image.LANCZOS).save(f"{RES}/mipmap-{d}/ic_launcher.png")

open(f"{RES}/drawable/ic_launcher_bg.xml", "w").write('''<?xml version="1.0" encoding="utf-8"?>
<!-- 앱 아이콘 바탕: 김치 빨강 그러데이션 (tools/make_logo_v5.py) -->
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <gradient android:angle="270" android:startColor="#FF6A45" android:centerColor="#F03A23" android:endColor="#C81E12"/>
</shape>
''')

# 3) 문서·스토어용 로고
subprocess.run(["cp", f"{ART}/dot.svg", f"{ROOT}/docs/logo.svg"], check=True)
face.resize((512, 512), Image.LANCZOS).save(f"{ART}/dot-512.png")


# 4) 조작 아이콘: 흰색 벡터(코드에서 색을 입힘)
def vector(svg, out):
    s = open(svg).read()
    body = "\n    ".join(f'<path android:fillColor="#FFFFFF" android:pathData="{m.group(1)}"/>'
                         for m in re.finditer(r'<path[^>]*?\sd="([^"]+)"', s))
    open(out, "w").write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Phosphor Icons "{os.path.basename(svg)[:-4]}" (MIT, https://phosphoricons.com) — tools/make_logo_v5.py 로 생성 -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp" android:viewportWidth="256" android:viewportHeight="256">
    {body}
</vector>
''')


for f in sorted(os.listdir(f"{ART}/icons")):
    vector(f"{ART}/icons/{f}", f"{RES}/drawable/ic5_{f[:-4].replace('-', '_')}.xml")
print("ok")
