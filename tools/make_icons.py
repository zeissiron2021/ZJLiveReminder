# -*- coding: utf-8 -*-
"""枝江日程 候选应用图标生成器：Pillow 程序化绘制 10 款 512x512 PNG + 预览拼图。
元素依据：A-SOUL 团体应援色 #FC966E、五成员代表色（贝拉/嘉然/乃琳/心宜/思诺）、
吉祥物阿草、枝江娱乐 ZJ 字母标意象、虚拟城市枝江（江水意象）。全部原创几何绘制。"""
import math
import os

from PIL import Image, ImageDraw, ImageFont

SS = 4                      # 超采样倍数，最终 512
S = 512 * SS               # 画布 2048
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "icons_candidate")
OUT = os.path.normpath(OUT)
os.makedirs(OUT, exist_ok=True)

FONT_B = "C:/Windows/Fonts/arialbd.ttf"

BRAND = (252, 150, 110)
BRAND_D = (214, 110, 78)
BELLA = (203, 68, 55)
DIANA = (216, 91, 128)
EILEEN = (87, 102, 144)
FIONA = (201, 45, 112)
GLADYS = (114, 82, 193)
MEMBERS = [BELLA, DIANA, EILEEN, FIONA, GLADYS]
DARK = (23, 24, 28)
NIGHT1 = (27, 36, 64)
NIGHT2 = (44, 58, 102)
SLATE = (42, 45, 62)
CARD_GRAY = (215, 216, 222)


def v_gradient(c1, c2, size=S):
    img = Image.new("RGBA", (size, size))
    d = ImageDraw.Draw(img)
    for y in range(size):
        t = y / (size - 1)
        col = tuple(int(c1[i] + (c2[i] - c1[i]) * t) for i in range(3))
        d.line([(0, y), (size, y)], fill=col + (255,))
    return img


def squircle(bg, radius=None):
    """把背景裁成圆角方形，其余透明。"""
    r = radius if radius is not None else int(S * 0.18)
    mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, S - 1, S - 1], r, fill=255)
    bg.putalpha(mask)
    return bg


def save(img, name):
    img = img.convert("RGBA").resize((512, 512), Image.LANCZOS)
    img.save(os.path.join(OUT, name))


def text(img, xy, s, size, fill, anchor="mm"):
    ImageDraw.Draw(img).text(xy, s, font=ImageFont.truetype(FONT_B, size),
                             fill=fill, anchor=anchor)


# ---------------------------------------------------------------- 01 品牌A+五色弧
def icon01():
    img = squircle(v_gradient(BRAND, BRAND_D))
    d = ImageDraw.Draw(img)
    cx, cy, R = S // 2, int(S * 0.58), int(S * 0.37)
    for i, col in enumerate(MEMBERS):
        a = math.radians(150 - i * 30)
        x, y = cx + R * math.cos(a), cy - R * math.sin(a)
        r = int(S * 0.042)
        d.ellipse([x - r, y - r, x + r, y + r], fill=col)
    text(img, (S // 2, int(S * 0.60)), "A", int(S * 0.52), (255, 255, 255))
    return img


# ---------------------------------------------------------------- 02 枝江波浪+音符
def icon02():
    img = squircle(v_gradient((31, 111, 178), (127, 182, 232)))
    d = ImageDraw.Draw(img)
    for k, base in enumerate((1300, 1500, 1700)):
        pts = [(x, base + 55 * math.sin(x / 150 + k * 1.1)) for x in range(280, 1780, 8)]
        d.line(pts, fill=(255, 255, 255), width=44, joint="curve")
    d.ellipse([1230, 960, 1510, 1170], fill=(255, 255, 255))
    d.line([(1495, 1065), (1495, 620)], fill=(255, 255, 255), width=46)
    d.line([(1495, 620), (1670, 750)], fill=(255, 255, 255), width=46)
    return img


# ---------------------------------------------------------------- 03 五色环+日历
def icon03():
    img = squircle(v_gradient((35, 39, 52), (24, 26, 36)))
    d = ImageDraw.Draw(img)
    cx = cy = S // 2
    R = int(S * 0.29)
    for i, col in enumerate(MEMBERS):
        start = -90 + i * 72 + 7
        d.arc([cx - R, cy - R, cx + R, cy + R], start, start + 58, fill=col, width=120)
    d.rounded_rectangle([694, 724, 1354, 1384], 70, fill=(255, 255, 255))
    d.rounded_rectangle([694, 724, 1354, 900], 70, fill=BRAND)
    d.rectangle([694, 830, 1354, 900], fill=BRAND)
    d.rounded_rectangle([824, 660, 904, 790], 40, fill=(255, 255, 255))
    d.rounded_rectangle([1144, 660, 1224, 790], 40, fill=(255, 255, 255))
    for gx in (864, 1024, 1184):
        for gy in (1030, 1210):
            d.ellipse([gx - 36, gy - 36, gx + 36, gy + 36], fill=CARD_GRAY)
    return img


# ---------------------------------------------------------------- 04 ZJ字标+阿草
def icon04():
    img = squircle(v_gradient(BRAND, FIONA))
    d = ImageDraw.Draw(img)
    w = 108
    d.line([(500, 380), (980, 380), (500, 900), (980, 900)], fill=(255, 255, 255),
           width=w, joint="curve")
    d.line([(1250, 380), (1250, 760)], fill=(255, 255, 255), width=w)
    d.arc([1010, 640, 1250, 880], 0, 180, fill=(255, 255, 255), width=w)
    # 阿草头
    cx, cy, r = S // 2, 1470, 330
    d.ellipse([cx - 250 - 120, cy - 260 - 120, cx - 250 + 120, cy - 260 + 120], fill=(255, 255, 255))
    d.ellipse([cx + 250 - 120, cy - 260 - 120, cx + 250 + 120, cy - 260 + 120], fill=(255, 255, 255))
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(255, 255, 255))
    d.ellipse([cx - 110 - 45, 1470 - 45, cx - 110 + 45, 1470 + 45], fill=DARK)
    d.ellipse([cx + 110 - 45, 1470 - 45, cx + 110 + 45, 1470 + 45], fill=DARK)
    # 右耳蝴蝶结（嘉然色）
    bx, by = cx + 250, cy - 260
    d.polygon([(bx, by), (bx + 150, by - 90), (bx + 150, by + 90)], fill=DIANA)
    d.polygon([(bx, by), (bx - 150, by - 90), (bx - 150, by + 90)], fill=DIANA)
    d.ellipse([bx - 45, by - 45, bx + 45, by + 45], fill=DIANA)
    return img


# ---------------------------------------------------------------- 05 Material日历+音符
def icon05():
    img = squircle(v_gradient(BRAND, BRAND_D))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([700, 380, 790, 560], 45, fill=(255, 255, 255))
    d.rounded_rectangle([1310, 380, 1400, 560], 45, fill=(255, 255, 255))
    d.rounded_rectangle([424, 474, 1624, 1724], 90, fill=(255, 255, 255))
    d.rounded_rectangle([424, 474, 1624, 760], 90, fill=BRAND)
    d.rectangle([424, 670, 1624, 760], fill=BRAND)
    d.ellipse([824, 1150, 1104, 1360], fill=BRAND)
    d.line([(1084, 1255), (1084, 830)], fill=BRAND, width=50)
    d.line([(1084, 830), (1260, 950)], fill=BRAND, width=50)
    return img


# ---------------------------------------------------------------- 06 聚光灯+麦克风
def icon06():
    img = squircle(v_gradient((48, 51, 70), (26, 28, 40)))
    overlay = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(overlay).polygon([(1024, 140), (1720, 1900), (328, 1900)],
                                    fill=(252, 150, 110, 60))
    img = Image.alpha_composite(img, overlay)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([894, 820, 1154, 1420], 130, fill=(255, 255, 255))
    d.arc([764, 1180, 1284, 1700], 20, 160, fill=(255, 255, 255), width=56)
    d.line([(1024, 1690), (1024, 1830)], fill=(255, 255, 255), width=56)
    d.line([(824, 1830), (1224, 1830)], fill=(255, 255, 255), width=56)
    return img


# ---------------------------------------------------------------- 07 一个魂（小幽灵）
def icon07():
    img = squircle(v_gradient(NIGHT1, NIGHT2))
    d = ImageDraw.Draw(img)
    cx, cy, r = S // 2, 900, 380
    pts = []
    for a in range(180, 361, 6):
        pts.append((cx + r * math.cos(math.radians(a)), cy + r * math.sin(math.radians(a))))
    pts += [(cx + r, 1500)]
    bw = (2 * r) / 3
    x = cx + r
    for _ in range(3):
        for a in range(0, 181, 12):
            pts.append((x - bw / 2 + (bw / 2) * math.cos(math.radians(a)),
                        1500 + (bw / 2) * 0.8 * math.sin(math.radians(a))))
        x -= bw
    d.polygon(pts, fill=(255, 255, 255))
    d.ellipse([884 - 45, 980 - 70, 884 + 45, 980 + 70], fill=NIGHT1)
    d.ellipse([1164 - 45, 980 - 70, 1164 + 45, 980 + 70], fill=NIGHT1)
    d.ellipse([1024 - 40, 1120 - 55, 1024 + 40, 1120 + 55], fill=NIGHT1)
    # 星芒
    sx, sy = 1560, 620
    d.polygon([(sx, sy - 150), (sx + 45, sy - 45), (sx + 150, sy), (sx + 45, sy + 45),
               (sx, sy + 150), (sx - 45, sy + 45), (sx - 150, sy), (sx - 45, sy - 45)],
              fill=(255, 255, 255))
    return img


# ---------------------------------------------------------------- 08 四指问候手形
def icon08():
    img = squircle(v_gradient(EILEEN, GLADYS))
    d = ImageDraw.Draw(img)
    for cx in (829, 959, 1089, 1219):
        d.rounded_rectangle([cx - 55, 640, cx + 55, 1000], 55, fill=(255, 255, 255))
    d.rounded_rectangle([614, 1240, 804, 1350], 55, fill=(255, 255, 255))  # 拇指
    d.rounded_rectangle([764, 930, 1284, 1410], 120, fill=(255, 255, 255))
    text(img, (S // 2, 1660), "A-SOUL", 200, (255, 255, 255))
    return img


# ---------------------------------------------------------------- 09 像素风字标
PIX = {
    "A": ["01110", "10001", "10001", "11111", "10001", "10001", "10001"],
    "S": ["01111", "10000", "10000", "01110", "00001", "00001", "11110"],
    "O": ["01110", "10001", "10001", "10001", "10001", "10001", "01110"],
    "U": ["10001", "10001", "10001", "10001", "10001", "10001", "01110"],
    "L": ["10000", "10000", "10000", "10000", "10000", "10000", "11111"],
}


def icon09():
    img = squircle(v_gradient(DARK, (38, 40, 46)))
    d = ImageDraw.Draw(img)
    px = 64
    cols = 5 * 5 + 4
    x0 = (S - cols * px) // 2
    y0 = 780
    for ci, ch in enumerate("ASOUL"):
        for ry, row in enumerate(PIX[ch]):
            for rx, v in enumerate(row):
                if v == "1":
                    x = x0 + (ci * 6 + rx) * px
                    y = y0 + ry * px
                    d.rectangle([x, y, x + px - 6, y + px - 6], fill=BRAND)
    # 像素爱心（嘉然色）
    heart = ["0110110", "1111111", "1111111", "0111110", "0011100", "0001000"]
    hpx = 72
    hx = (S - 7 * hpx) // 2
    hy = 1360
    for ry, row in enumerate(heart):
        for rx, v in enumerate(row):
            if v == "1":
                d.rectangle([hx + rx * hpx, hy + ry * hpx,
                             hx + rx * hpx + hpx - 6, hy + ry * hpx + hpx - 6], fill=DIANA)
    return img


# ---------------------------------------------------------------- 10 枝叶+音符线稿
def _leaf(a, b, bulge):
    mx, my = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2
    dx, dy = b[0] - a[0], b[1] - a[1]
    L = math.hypot(dx, dy)
    nx, ny = -dy / L, dx / L
    pts = []
    for t in range(11):
        tt = t / 10
        pts.append((a[0] + dx * tt + nx * bulge * math.sin(math.pi * tt),
                    a[1] + dy * tt + ny * bulge * math.sin(math.pi * tt)))
    for t in range(11):
        tt = 1 - t / 10
        pts.append((a[0] + dx * tt - nx * bulge * math.sin(math.pi * tt),
                    a[1] + dy * tt - ny * bulge * math.sin(math.pi * tt)))
    return pts


def icon10():
    img = squircle(v_gradient((32, 36, 46), (22, 24, 32)))
    d = ImageDraw.Draw(img)
    # 主茎：二次贝塞尔
    p0, p1, p2 = (560, 1720), (760, 1000), (1260, 780)
    pts = []
    for t in range(41):
        tt = t / 40
        x = (1 - tt) ** 2 * p0[0] + 2 * (1 - tt) * tt * p1[0] + tt ** 2 * p2[0]
        y = (1 - tt) ** 2 * p0[1] + 2 * (1 - tt) * tt * p1[1] + tt ** 2 * p2[1]
        pts.append((x, y))
    d.line(pts, fill=(255, 255, 255), width=44, joint="curve")
    d.ellipse([1240, 680, 1520, 890], fill=(255, 255, 255))  # 音符头收尾
    for a, b, bl in (((830, 1290), (1210, 1010), 130), ((760, 1480), (480, 1290), 110)):
        d.line(_leaf(a, b, bl) + [a], fill=(255, 255, 255), width=36, joint="curve")
    return img


ICONS = [
    ("icon01.png", icon01), ("icon02.png", icon02), ("icon03.png", icon03),
    ("icon04.png", icon04), ("icon05.png", icon05), ("icon06.png", icon06),
    ("icon07.png", icon07), ("icon08.png", icon08), ("icon09.png", icon09),
    ("icon10.png", icon10),
]


def preview(images):
    cell, lab, m = 320, 60, 40
    W = 5 * cell + 6 * m
    H = 2 * (cell + lab) + 3 * m
    sheet = Image.new("RGBA", (W, H), (250, 250, 252, 255))
    d = ImageDraw.Draw(sheet)
    for i, im in enumerate(images):
        r, c = divmod(i, 5)
        x = m + c * (cell + m)
        y = m + r * (cell + lab + m)
        sheet.paste(im.resize((cell, cell), Image.LANCZOS), (x, y))
        text(sheet, (x + cell // 2, y + cell + lab // 2 + 6), f"{i + 1:02d}", 52, (70, 70, 78))
    sheet.save(os.path.join(OUT, "preview.png"))


def main():
    imgs = []
    for name, fn in ICONS:
        im = fn()
        save(im, name)
        imgs.append(im)
        print("wrote", name)
    preview(imgs)
    print("wrote preview.png")


if __name__ == "__main__":
    main()