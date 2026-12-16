"""HUD v4: текстуры из тех же панелей и кнопок, что в меню. Запуск: python tools/make_hud_v4.py"""
from pathlib import Path
from PIL import Image, ImageDraw
UI = Path(__file__).resolve().parent.parent / "assets" / "ui"
OUT = UI / "hud" / "v4"; OUT.mkdir(parents=True, exist_ok=True)
load = lambda n: Image.open(UI / "kit" / f"{n}.png").convert("RGBA")
PANEL, NORMAL, PRESSED, INSET = map(load, ("panel", "btn_normal", "btn_pressed", "inset"))
CREAM, AMBER, LINE = (224, 220, 196, 255), (232, 162, 58, 255), (138, 139, 124, 255)

def nine(src, w, h, m):
    out = Image.new("RGBA", (w, h)); sw, sh = src.size
    xs = [(0, m, 0, m), (m, sw - m, m, w - m), (sw - m, sw, w - m, w)]
    ys = [(0, m, 0, m), (m, sh - m, m, h - m), (sh - m, sh, h - m, h)]
    for a, b, c, d in xs:
        for e, f, g, i in ys:
            out.paste(src.crop((a, e, b, f)).resize((d - c, i - g)), (c, g))
    return out

def save(im, name): im.save(OUT / f"{name}.png")

# кольцо миникарты: фактура панели, вырезанная по кругу
S = 4
mask = Image.new("L", (212 * S, 212 * S), 0); d = ImageDraw.Draw(mask)
d.ellipse((0, 0, 212 * S - 1, 212 * S - 1), fill=255)
d.ellipse((12 * S, 12 * S, 200 * S, 200 * S), fill=0)
ring = nine(PANEL, 212, 212, 26); ring.putalpha(mask.resize((212, 212), Image.LANCZOS))
edge = Image.new("RGBA", (212 * S, 212 * S)); d = ImageDraw.Draw(edge)
for r, c in ((1, (0, 0, 0, 255)), (4, LINE), (41, LINE), (46, (0, 0, 0, 255))):
    d.ellipse((r * S, r * S, (212 - r) * S, (212 - r) * S), outline=c, width=2 * S)
ring.alpha_composite(edge.resize((212, 212), Image.LANCZOS)); save(ring, "map_ring")

save(nine(PANEL, 84, 32, 12), "time_plate")
save(nine(INSET, 260, 34, 6), "bar_frame")
for name, col in (("seg_hp", (190, 66, 50)), ("seg_st", (232, 162, 58)), ("seg_off", (52, 53, 45))):
    s = Image.new("RGBA", (7, 9), col + (255,))
    ImageDraw.Draw(s).line((0, 0, 6, 0), fill=tuple(min(255, c + 45) for c in col) + (255,))
    save(s, name)

def icon(kind, col):
    im = Image.new("RGBA", (128, 128)); d = ImageDraw.Draw(im)
    P = lambda *p: d.polygon(p, fill=col)
    if kind == "jump":
        P((64, 24), (98, 62), (78, 62), (78, 86), (50, 86), (50, 62), (30, 62)); d.rectangle((32, 94, 96, 104), fill=col)
    elif kind == "run":
        for o in (30, 62): P((o, 34), (o + 16, 34), (o + 44, 64), (o + 16, 94), (o, 94), (o + 26, 64))
    elif kind == "pause":
        d.rectangle((42, 34, 56, 94), fill=col); d.rectangle((72, 34, 86, 94), fill=col)
    else:
        P((26, 88), (58, 56), (52, 44), (64, 36), (90, 62), (82, 74), (70, 68), (40, 102))
        for l in ((76, 36, 86, 22), (88, 48, 104, 36), (94, 62, 110, 62)): d.line(l, fill=col, width=7)
    return im

for kind in ("jump", "run", "torch", "pause"):
    for suffix, bg, col in (("", NORMAL, CREAM), ("_on", PRESSED, AMBER)):
        b = nine(bg, 64, 64, 6).resize((128, 128), Image.NEAREST); b.alpha_composite(icon(kind, col)); save(b, kind + suffix)
base = nine(PANEL, 96, 96, 26).resize((192, 192), Image.NEAREST)
base.putalpha(base.getchannel("A").point(lambda v: v * 7 // 10)); save(base, "stick_base")
save(nine(PRESSED, 40, 40, 6).resize((80, 80), Image.NEAREST), "stick_knob")
