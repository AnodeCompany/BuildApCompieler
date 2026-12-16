"""HUD v5: круглые кнопки одного размера, круглый джойстик, тонкие сегментные полоски без фона.
Запуск: python tools/make_hud_v5.py"""
import random, shutil
from pathlib import Path
from PIL import Image, ImageDraw

UI = Path(__file__).resolve().parent.parent / "assets" / "ui" / "hud"
OUT = UI / "v5"; OUT.mkdir(parents=True, exist_ok=True)
for n in ("map_ring", "time_plate"):
    shutil.copy(UI / "v4" / f"{n}.png", OUT / f"{n}.png")

CREAM, AMBER = (226, 222, 200), (236, 166, 60)
SS = 4  # суперсэмплинг для гладких краёв

def circle_layer(size, fill, ring, ring_w):
    im = Image.new("RGBA", (size * SS, size * SS)); d = ImageDraw.Draw(im)
    e = size * SS - 1
    d.ellipse((0, 0, e, e), fill=fill)
    w = ring_w * SS
    d.ellipse((w, w, e - w, e - w), outline=ring, width=w)  # кольцо внутри круга
    return im

def icon(kind, col, size):
    k = size * SS / 128
    im = Image.new("RGBA", (size * SS, size * SS)); d = ImageDraw.Draw(im)
    P = lambda *p: d.polygon([(x * k, y * k) for x, y in p], fill=col)
    R = lambda a, b, c, e: d.rectangle((a * k, b * k, c * k, e * k), fill=col)
    if kind == "jump":
        P((64, 26), (96, 60), (77, 60), (77, 84), (51, 84), (51, 60), (32, 60)); R(34, 92, 94, 101)
    elif kind == "run":
        for o in (30, 60): P((o, 36), (o + 15, 36), (o + 42, 64), (o + 15, 92), (o, 92), (o + 25, 64))
    elif kind == "pause":
        R(43, 36, 56, 92); R(72, 36, 85, 92)
    else:  # фонарь
        P((28, 88), (58, 58), (52, 46), (64, 38), (90, 62), (82, 74), (70, 68), (42, 100))
        for l in ((76, 38, 86, 24), (88, 50, 104, 38), (94, 64, 110, 64)):
            d.line([(l[0] * k, l[1] * k), (l[2] * k, l[3] * k)], fill=col, width=int(6 * k))
    return im

def button(kind, on):
    S = 256
    col = AMBER if on else CREAM
    fill = (*AMBER, 70) if on else (14, 15, 13, 120)
    ring = (*AMBER, 235) if on else (*CREAM, 170)
    im = circle_layer(S, fill, ring, 4)
    im.alpha_composite(icon(kind, col + (255,), S))
    return im.resize((S, S), Image.LANCZOS)

for kind in ("jump", "run", "torch", "pause"):
    button(kind, False).save(OUT / f"{kind}.png")
    button(kind, True).save(OUT / f"{kind}_on.png")

# джойстик: круглое кольцо и круглая рукоять
circle_layer(384, (0, 0, 0, 55), (*CREAM, 120), 3).resize((384, 384), Image.LANCZOS).save(OUT / "stick_base.png")
knob = circle_layer(160, (*CREAM, 120), (*CREAM, 220), 3)
knob.resize((160, 160), Image.LANCZOS).save(OUT / "stick_knob.png")

# сегмент полоски: 8x24 px (рисуется 4x12), вертикальный градиент + мелкая зернистость
random.seed(5)
def seg(top, bot, alpha, name, grain=True):
    W, H = 8, 24
    im = Image.new("RGBA", (W, H))
    px = im.load()
    for y in range(H):
        t = y / (H - 1)
        base = [top[i] + (bot[i] - top[i]) * t for i in range(3)]
        for x in range(W):
            g = random.randint(-9, 9) if grain else 0
            edge = 0.78 if x in (0, W - 1) else 1.0  # лёгкое затемнение боков — объём
            a = alpha if (y > 0 and y < H - 1) else int(alpha * 0.55)
            px[x, y] = tuple(max(0, min(255, int(c * edge + g))) for c in base) + (a,)
    # блик сверху
    d = ImageDraw.Draw(im)
    d.line((1, 1, W - 2, 1), fill=tuple(min(255, int(c + 55)) for c in top) + (alpha,))
    im.save(OUT / f"{name}.png")

seg((246, 178, 82), (206, 108, 34), 235, "seg_hp")
seg((120, 196, 238), (52, 112, 176), 235, "seg_st")
seg((120, 122, 112), (70, 72, 66), 70, "seg_off", grain=False)
print("ok", sorted(p.name for p in OUT.iterdir()))
