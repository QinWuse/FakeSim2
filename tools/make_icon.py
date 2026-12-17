# -*- coding: utf-8 -*-
"""生成 U30 Pro 信号映射 的 App 图标（adaptive icon 前景 + 传统圆角/圆形 PNG）。

设计：蓝紫渐变底 + 两排信号柱（上排 4 格全亮、下排 3 格亮 + 1 格半透明），
直接呼应状态栏里的"双卡两组信号"。
"""
import os
import sys
from PIL import Image, ImageDraw

ROOT = r"C:/Users/13223/WorkBuddy/2026-12-17-15-38-13/fake-sim2/app/src/main/res"
PREVIEW = r"C:/Users/13223/WorkBuddy/2026-12-17-15-38-13/.workbuddy/tmp/icon_preview.png"

# 渐变：左上亮蓝 -> 右下深蓝
C_TL = (86, 160, 255)
C_BR = (28, 78, 214)

# 108dp 画布上的几何（单位 dp）
BAR_W = 8.8
GAP = 4.2
N = 4
HEIGHTS = [9.2, 13.4, 17.6, 21.8]
ROW_GAP = 6.8
TOTAL_W = N * BAR_W + (N - 1) * GAP          # 41.6
X0 = (108 - TOTAL_W) / 2.0                    # 33.2
TOP = 54.0 - (19.0 * 2 + ROW_GAP) / 2.0       # 上排最高柱顶部 y
BASE1 = TOP + 21.8                            # 上排基线
BASE2 = BASE1 + ROW_GAP + 21.8                # 下排基线


def gradient(w, h):
    """左上到右下的线性渐变 RGBA（小图逐像素算完再放大，避免依赖 numpy）。"""
    n = 192
    small = Image.new("RGBA", (n, n))
    px = small.load()
    for y in range(n):
        for x in range(n):
            t = (x / (n - 1)) * 0.55 + (y / (n - 1)) * 0.45
            r = C_TL[0] * (1 - t) + C_BR[0] * t
            g = C_TL[1] * (1 - t) + C_BR[1] * t
            b = C_TL[2] * (1 - t) + C_BR[2] * t
            # 左上角柔光
            d = ((x / n) ** 2 + (y / n) ** 2) ** 0.5
            glow = max(0.0, 1 - d / 0.75) * 26
            px[x, y] = (min(255, int(r + glow)), min(255, int(g + glow)), min(255, int(b + glow)), 255)
    return small.resize((w, h), Image.BICUBIC)


def draw_bars(img, s, alpha_scale=1.0):
    """在 img 上画双排信号柱。s = 每 dp 的像素数。"""
    d = ImageDraw.Draw(img)
    r = BAR_W * s / 2.0

    def bar(i, base, h, fill):
        x = (X0 + i * (BAR_W + GAP)) * s
        y1 = base * s
        y0 = y1 - h * s
        d.rounded_rectangle([x, y0, x + BAR_W * s, y1], radius=r, fill=fill)

    # 上排：4 格全亮（真实卡）
    for i in range(N):
        bar(i, BASE1, HEIGHTS[i], (255, 255, 255, 255))
    # 下排：3 格亮 + 第 4 格半透明（假卡2，3/4 格信号）
    for i in range(N):
        if i < 3:
            fill = (214, 228, 255, 255)
        else:
            fill = (255, 255, 255, int(255 * 0.32 * alpha_scale))
        bar(i, BASE2, HEIGHTS[i], fill)


def make_foreground(px):
    """adaptive icon 前景：108dp 透明画布，图形居中。"""
    ss = 4
    big = px * ss
    s = big / 108.0
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    draw_bars(img, s)
    return img.resize((px, px), Image.LANCZOS)


def make_legacy(px, round_icon=False, padding_ratio=0.0):
    """传统图标：圆角方形 / 圆形底 + 双排信号柱。"""
    ss = 4
    big = px * ss
    # 底
    bg = gradient(big, big)
    mask = Image.new("L", (big, big), 0)
    md = ImageDraw.Draw(mask)
    if round_icon:
        md.ellipse([0, 0, big - 1, big - 1], fill=255)
    else:
        radius = big * 0.235
        md.rounded_rectangle([0, 0, big - 1, big - 1], radius=radius, fill=255)
    out = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    out.paste(bg, (0, 0), mask)

    # 图形：放大到画布 118%（四周留白更少，小尺寸下更饱满）
    inner = int(big * (1.18 - padding_ratio))
    fg = Image.new("RGBA", (inner, inner), (0, 0, 0, 0))
    draw_bars(fg, inner / 108.0)
    off = (big - inner) // 2
    out.alpha_composite(fg, (off, off))
    return out.resize((px, px), Image.LANCZOS)


def main():
    densities = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
    for name, k in densities.items():
        d = os.path.join(ROOT, "mipmap-" + name)
        os.makedirs(d, exist_ok=True)
        make_foreground(int(round(108 * k))).save(os.path.join(d, "ic_launcher_foreground.png"))
        make_legacy(int(round(48 * k))).save(os.path.join(d, "ic_launcher.png"))
        make_legacy(int(round(48 * k)), round_icon=True).save(os.path.join(d, "ic_launcher_round.png"))

    # 预览：108dp 背景 + 前景，再套超椭圆遮罩模拟 HyperOS 桌面
    size = 432
    bg = gradient(size, size)
    fg = make_foreground(size)
    comp = Image.alpha_composite(bg, fg)
    # 桌面遮罩（超椭圆近似）
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, size - 1, size - 1], radius=int(size * 0.23), fill=255)
    rounded = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    rounded.paste(comp, (0, 0), mask)

    canvas = Image.new("RGBA", (size * 3 + 80, size + 40), (245, 246, 248, 255))
    canvas.alpha_composite(comp, (20, 20))
    canvas.alpha_composite(rounded, (size + 40, 20))
    legacy = make_legacy(size)
    canvas.alpha_composite(legacy, (size * 2 + 60, 20))
    canvas.convert("RGB").save(PREVIEW)
    print("preview saved:", PREVIEW)


if __name__ == "__main__":
    main()
