"""김치 디자인 리소스 만들기 (v4: 빨간 배추김치 로고 A + 캐릭터 E)

원본: docs/art/v4/
  mascot_cute.svg               fal Recraft V3 생성(배경 사각형만 지움), 사용자 선택 시안 4
  logo_A.svg, mascot_E.svg       이전 v4 시안(보관)
  icons-phosphor/*.svg           Phosphor Icons (MIT) — 위 막대·입력줄 조작 아이콘
  icons-fluent/*.svg             Microsoft Fluent Emoji Flat (MIT) — 부탁 칩·카드 아이템
필요: rsvg-convert, Pillow.  실행: python3 tools/make_design.py
"""
import os, re, subprocess, tempfile
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ART = f"{ROOT}/docs/art/v4"
RES = f"{ROOT}/app/src/main/res"
BRAND = (232, 65, 44, 255)
INK = "#E6E8EC"   # v5: 어두운 바탕
TMP = tempfile.mkdtemp()


def raster(svg, px):
    out = f"{TMP}/{os.path.basename(svg)}.{px}.png"
    subprocess.run(["rsvg-convert", "-w", str(px), "-h", str(px), svg, "-o", out], check=True)
    return Image.open(out).convert("RGBA")


def trimmed(img):
    return img.crop(img.getbbox())


def fit(img, box):
    w, h = img.size
    s = min(box / w, box / h)
    return img.resize((max(1, round(w * s)), max(1, round(h * s))), Image.LANCZOS)


def center(canvas, img, dy=0):
    canvas.alpha_composite(img, ((canvas.width - img.width) // 2, (canvas.height - img.height) // 2 + dy))


def rounded_mask(n, r):
    m = Image.new("L", (n, n), 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, n - 1, n - 1), radius=r, fill=255)
    return m


# v5: 귀여운 캐릭터(시안 4, mascot_cute.svg) 하나로 아이콘·로고·얼굴·환영 화면 통일
full = raster(f"{ART}/mascot_cute.svg", 2048)          # 투명 배경
mascot = trimmed(full)
PASTEL = (255, 214, 204, 255)                           # 아이콘 바탕(파스텔 코랄)


def crop1024(x0, y0, x1, y1):
    k = full.width / 1024
    return full.crop((int(x0 * k), int(y0 * k), int(x1 * k), int(y1 * k)))


face_big = crop1024(90, 70, 890, 870)      # 머리띠·얼굴·잎
face = crop1024(100, 200, 720, 820)         # 얼굴 위주


def tile(img, n, bg=PASTEL, radius=0.30):
    t = Image.new("RGBA", (n, n), bg)
    t.alpha_composite(img.resize((n, n), Image.LANCZOS))
    out = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    out.paste(t, (0, 0), rounded_mask(n, int(n * radius)) if radius < 0.5 else circle_mask(n))
    return out


def circle_mask(n):
    m = Image.new("L", (n, n), 0)
    ImageDraw.Draw(m).ellipse((0, 0, n - 1, n - 1), fill=255)
    return m


# 1) 앱 아이콘: 적응형 앞면은 108dp 칸을 꽉 채운 얼굴(가장자리는 런처 모양이 잘라 냄), 바탕은 ic_launcher_bg(파스텔)
for d, k in {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}.items():
    n = int(108 * k)
    fg = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    inner = int(n * 0.86)
    fg.alpha_composite(face_big.resize((inner, inner), Image.LANCZOS), ((n - inner) // 2, (n - inner) // 2))
    fg.save(f"{RES}/mipmap-{d}/ic_launcher_fg.png")
    tile(face_big, int(48 * k), radius=0.24).save(f"{RES}/mipmap-{d}/ic_launcher.png")

nodpi = f"{RES}/drawable-nodpi"
os.makedirs(nodpi, exist_ok=True)
# 3) 환영 화면 전신 / 말풍선 옆 얼굴(동그라미)
wave = Image.new("RGBA", (720, 720), (0, 0, 0, 0)); center(wave, fit(mascot, 700))
wave.save(f"{nodpi}/ic3_mascot_wave.webp", quality=92)
tile(face, 256, bg=(255, 228, 220, 255), radius=0.5).save(f"{nodpi}/ic3_mascot.webp", quality=92)

# 4) 아이템 아이콘(칩·카드): Fluent Emoji Flat → webp (이름 그대로 두면 코드 수정 없음)
for f in sorted(os.listdir(f"{ART}/icons-fluent")):
    name = f[:-4]
    img = Image.new("RGBA", (144, 144), (0, 0, 0, 0))
    center(img, fit(trimmed(raster(f"{ART}/icons-fluent/{f}", 512)), 132))
    img.save(f"{nodpi}/ic3_{name}.webp", quality=92)
    xml = f"{RES}/drawable/ic3_{name}.xml"
    if os.path.exists(xml):
        os.remove(xml)


# 5) 조작 아이콘: Phosphor duotone → VectorDrawable(진한 선 + 빨간 반투명 면)
def vector(svg, out, color=INK, duo=("#F2553F", 0.35), circle=None, size=24, pad=0):
    s = open(svg).read()
    vb = 256 + pad * 2
    paths = []
    bg = ""
    if circle:
        bg = (f'<path android:fillColor="{circle}" android:pathData="M{vb/2},0a{vb/2},{vb/2} 0 1,1 0,{vb}a{vb/2},{vb/2} 0 1,1 0,-{vb}z"/>\n    ')
    for m in re.finditer(r'<path ([^>]*?)/?>', s):
        a = m.group(1)
        d = re.search(r'd="([^"]+)"', a).group(1)
        if 'opacity="0.2"' in a:
            if not duo:
                continue
            paths.append(f'<path android:fillColor="{duo[0]}" android:fillAlpha="{duo[1]}" android:pathData="{d}"/>')
        else:
            paths.append(f'<path android:fillColor="{color}" android:pathData="{d}"/>')
    body = "\n        ".join(paths)
    open(out, "w").write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Phosphor Icons "{os.path.basename(svg)[:-4]}" (MIT, https://phosphoricons.com) — tools/make_design.py 로 생성 -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{size}dp" android:height="{size}dp" android:viewportWidth="{vb}" android:viewportHeight="{vb}">
    {bg}<group android:translateX="{pad}" android:translateY="{pad}">
        {body}
    </group>
</vector>
''')


ph = f"{ART}/icons-phosphor"
dr = f"{RES}/drawable"
for src, dst in [("waveform", "ic3_t_voice"), ("globe", "ic3_browser"), ("link", "ic3_link"),
                 ("alarm", "ic3_t_alarm"), ("brain", "ic3_memory"), ("list-checks", "ic3_t_tasks"),
                 ("gear-six", "ic3_settings"), ("microphone", "ic3_mic"), ("paperclip", "ic_attach")]:
    vector(f"{ph}/{src}-duotone.svg", f"{dr}/{dst}.xml")
# 친구 화면(탭·대화·통화) 아이콘: 코드에서 imageTintList 로 색을 입힌다
for src in ["phone", "video-camera", "user-plus", "users", "chats-circle", "gear-six", "caret-left", "plus", "image",
            "microphone", "camera"]:
    vector(f"{ph}/{src}-duotone.svg", f"{dr}/ic4_{src.replace('-', '_')}.xml", duo=None if src in ("caret-left", "plus") else ("#F2553F", 0.35))
for src in ["phone", "phone-disconnect", "microphone", "microphone-slash", "speaker-high", "speaker-slash",
            "video-camera", "video-camera-slash"]:
    vector(f"{ph}/{src}-fill.svg", f"{dr}/ic4_f_{src.replace('-', '_')}.xml", duo=None)
# 보내기: 빨간 원 + 흰 화살표
vector(f"{ph}/arrow-up-bold.svg", f"{dr}/ic3_send.xml", color="#FFFFFF", duo=None, circle="#F2553F", size=36, pad=80)

# 6) 위 막대 로고 그림: 한글 워드마크 '김치' (케케폰트 KekeFont-Bold v1.200, 사용자 지시로 로고 글자만 예외 — docs/art/v4/fonts/OFL-KekeFont.txt) + 배추잎
from PIL import ImageFont
RED = (242, 85, 63, 255)
fnt = ImageFont.truetype(f"{ART}/fonts/KekeFont-Bold.ttf", 400)
bb = ImageDraw.Draw(Image.new("RGBA", (1, 1))).textbbox((0, 0), "김치", font=fnt, stroke_width=14)
word = Image.new("RGBA", (bb[2] - bb[0] + 4, bb[3] - bb[1] + 4))
ImageDraw.Draw(word).text((-bb[0] + 2, -bb[1] + 2), "김치", font=fnt, fill=RED, stroke_width=14, stroke_fill=RED)  # 작은 아이콘에서도 보이게 획을 조금 굵게
s_ = 80
lf = Image.new("RGBA", (s_ * 2, s_ * 2)); ld = ImageDraw.Draw(lf)
ld.ellipse((s_ * 0.55, s_ * 0.2, s_ * 1.45, s_ * 1.8), fill=(124, 190, 84, 255))
ld.line((s_, s_ * 0.45, s_, s_ * 1.75), fill=(230, 247, 214, 255), width=8)
lf = lf.rotate(15, resample=Image.BICUBIC)
wm = Image.new("RGBA", (word.width + s_ * 2, word.height + s_ * 2)); wm.alpha_composite(word, (s_, s_))
wm.alpha_composite(lf, (s_ + int(word.width * 0.95) - s_, s_ + int(word.height * -0.12) - s_ // 2))
wm = trimmed(wm)
wm = wm.resize((round(wm.width * 128 / wm.height), 128), Image.LANCZOS)
# 위 막대에는 글자를 따로 두지 않는다(사용자 지시). 로고 그림 = 파스텔 둥근 타일 속 '김치' 워드마크
lg = Image.new("RGBA", (192, 192), PASTEL)
w2 = fit(wm, 192 * 0.74); lg.alpha_composite(w2, ((192 - w2.width) // 2, (192 - w2.height) // 2))
out = Image.new("RGBA", (192, 192), (0, 0, 0, 0)); out.paste(lg, (0, 0), rounded_mask(192, int(192 * 0.30)))
out.save(f"{nodpi}/ic3_logo.webp", lossless=True)

# 7) 로고 전부 한글 '김치'로 (사용자 지시 "로고는 전부 바꿔줘"): 앱 아이콘·스플래시(런처 아이콘 사용)·첫 화면
for d, k in {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}.items():
    n = int(108 * k)
    w3 = fit(wm, n * 0.56)                                   # 적응형 안전 구역(66dp) 안
    fg = Image.new("RGBA", (n, n), (0, 0, 0, 0)); fg.alpha_composite(w3, ((n - w3.width) // 2, (n - w3.height) // 2))
    fg.save(f"{RES}/mipmap-{d}/ic_launcher_fg.png")

    Image.merge("RGBA", (*Image.new("RGB", (n, n), (255, 255, 255)).split(), fg.getchannel("A"))).save(f"{RES}/mipmap-{d}/ic_launcher_mono.png")
    m = int(48 * k); lg2 = Image.new("RGBA", (m, m), PASTEL); w4 = fit(wm, m * 0.72)
    lg2.alpha_composite(w4, ((m - w4.width) // 2, (m - w4.height) // 2))
    o2 = Image.new("RGBA", (m, m), (0, 0, 0, 0)); o2.paste(lg2, (0, 0), rounded_mask(m, int(m * 0.24))); o2.save(f"{RES}/mipmap-{d}/ic_launcher.png")
# 첫 화면 큰 그림(이름은 그대로 ic3_mascot_wave, 코드 수정 없음): 큰 '김치' 타일
big = Image.new("RGBA", (720, 720), PASTEL); w5 = fit(wm, 720 * 0.72); big.alpha_composite(w5, ((720 - w5.width) // 2, (720 - w5.height) // 2))
o3 = Image.new("RGBA", (720, 720), (0, 0, 0, 0)); o3.paste(big, (0, 0), rounded_mask(720, int(720 * 0.30))); o3.save(f"{nodpi}/ic3_mascot_wave.webp", quality=92)
print("ok")
