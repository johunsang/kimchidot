"""플레이스토어 아이콘(512)·그래픽 이미지(1024x500)를 앱 로고(김치닷 얼굴, docs/art/v5/dot.svg)로 만든다.
2026-11-17 사용자 "로고도 바꿔줘" → 스토어에 남아 있던 옛 '김치' 글자 로고를 앱과 같은 김치닷 얼굴로.
아이콘: 정사각형 꽉 채움(구글이 모서리를 둥글게 깎는다). 그래픽: 홈페이지 공유 그림(og.png)과 같은 어두운 바탕+빨간 빛+얼굴+글자.
글자는 케케폰트 Bold(로고 글자만 케케폰트). 실행: python3 tools/make_store_art.py
"""
import os, subprocess, tempfile
from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
G = f"{ROOT}/docs/store/graphics"
FONT = os.path.expanduser("~/Documents/ChatGPT/게임/keke-studio-font/fonts/KekeFont-Bold.ttf")
BG, RED, INK = (14, 15, 18), (242, 69, 46), (244, 245, 247)


def face(px):
    out = os.path.join(tempfile.mkdtemp(), "dot.png")
    subprocess.run(["rsvg-convert", "-w", str(px * 2), "-h", str(px * 2), f"{ROOT}/docs/art/v5/dot.svg", "-o", out], check=True)
    im = Image.open(out).convert("RGBA")
    return im.crop(im.getbbox())


# 1) 아이콘 512: 앱 아이콘(적응형) 그대로 — 바탕 그러데이션(ic_launcher_bg.xml) + 눈(ic_launcher_fg, 보이는 가운데 72/108)
icon = Image.new("RGB", (512, 512))
d = ImageDraw.Draw(icon)
stops = [(0, (0xFF, 0x6A, 0x45)), (0.5, (0xF0, 0x3A, 0x23)), (1, (0xC8, 0x1E, 0x12))]
for y in range(512):
    t = y / 511
    (a, ca), (b, cb) = (stops[0], stops[1]) if t <= 0.5 else (stops[1], stops[2])
    u = (t - a) / (b - a)
    d.line([(0, y), (511, y)], fill=tuple(int(ca[k] + (cb[k] - ca[k]) * u) for k in range(3)))
fg = Image.open(f"{ROOT}/app/src/main/res/mipmap-xxxhdpi/ic_launcher_fg.png").convert("RGBA")
m = fg.width * 18 // 108                                   # 바깥 18dp 씩은 잘리는 여백
fg = fg.crop((m, m, fg.width - m, fg.height - m)).resize((512, 512), Image.LANCZOS)
icon.paste(fg, (0, 0), fg)
icon.save(f"{G}/icon-512.png")

# 2) 그래픽 1024x500
W, H = 1024, 500
c = Image.new("RGB", (W, H), BG)
glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
ImageDraw.Draw(glow).ellipse((60, -40, 700, 560), fill=RED + (70,))
glow = glow.filter(ImageFilter.GaussianBlur(110)); c.paste(glow, (0, 0), glow)
fs = 230
fc = face(fs).resize((fs, fs), Image.LANCZOS)
font = ImageFont.truetype(FONT, 150)
d = ImageDraw.Draw(c)
word = "김치닷"
tw = d.textlength(word, font=font); gap = 56
x0 = (W - (fs + gap + tw)) // 2
c.paste(fc, (int(x0), (H - fs) // 2), fc)
bb = d.textbbox((0, 0), word, font=font)
d.text((x0 + fs + gap, (H - (bb[3] - bb[1])) // 2 - bb[1]), word, font=font, fill=INK)
c.save(f"{G}/feature-1024x500.png")
print("ok", f"{G}/icon-512.png", f"{G}/feature-1024x500.png")
