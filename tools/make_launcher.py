# -*- coding: utf-8 -*-
"""生成 adaptive-icon 前景层 PNG：候选 03 号（五成员代表色环 + 白色日历）。
前景画布 108dp，图形整体缩至 ~92% 以保证掩膜安全区；背景层另由渐变 drawable 提供。"""
import os

from PIL import Image, ImageDraw

BASE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..",
                    "app", "src", "main", "res")
S = 2048
SAFE = 0.92  # 前景内容相对 108dp 画布的占比（安全区余量）

BRAND = (252, 150, 110)
BELLA = (203, 68, 55)
DIANA = (216, 91, 128)
EILEEN = (87, 102, 144)
FIONA = (201, 45, 112)
GLADYS = (114, 82, 193)
MEMBERS = [BELLA, DIANA, EILEEN, FIONA, GLADYS]
DARK = (23, 24, 28)
CARD_GRAY = (215, 216, 222)

DENSITIES = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}


def draw_art():
    """透明画布上绘制 03 号图形（坐标与候选 03 的 2048 画布一致）。"""
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    cx = cy = S // 2
    R = int(S * 0.29)
    for i, col in enumerate(MEMBERS):
        start = -90 + i * 72 + 7
        d.arc([cx - R, cy - R, cx + R, cy + R], start, start + 58,
              fill=col, width=120)
    d.rounded_rectangle([694, 724, 1354, 1384], 70, fill=(255, 255, 255))
    d.rounded_rectangle([694, 724, 1354, 900], 70, fill=BRAND)
    d.rectangle([694, 830, 1354, 900], fill=BRAND)
    d.rounded_rectangle([824, 660, 904, 790], 40, fill=(255, 255, 255))
    d.rounded_rectangle([1144, 660, 1224, 790], 40, fill=(255, 255, 255))
    for gx in (864, 1024, 1184):
        for gy in (1030, 1210):
            d.ellipse([gx - 36, gy - 36, gx + 36, gy + 36], fill=CARD_GRAY)
    return img


def main():
    art = draw_art()
    for dpi, px in DENSITIES.items():
        small = int(round(px * SAFE))
        layer = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        resized = art.resize((small, small), Image.LANCZOS)
        off = (px - small) // 2
        layer.paste(resized, (off, off), resized)
        out_dir = os.path.join(BASE, f"mipmap-{dpi}")
        os.makedirs(out_dir, exist_ok=True)
        layer.save(os.path.join(out_dir, "ic_launcher_foreground.png"))
        print("wrote", f"mipmap-{dpi}/ic_launcher_foreground.png")


if __name__ == "__main__":
    main()