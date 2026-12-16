"""Значки группировок (металл + эмаль) и нарезка брони. python3 tools/make_icons.py [лист_брони.png]"""
import sys, numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage as nd
S = 512
rng = np.random.default_rng(5)
def mask(fn):
    m = Image.new("L", (S, S), 0); fn(ImageDraw.Draw(m)); return np.array(m) > 127
def pts(l): return [(x * 4, y * 4) for x, y in l]
def poly(d, l, v=255): d.polygon(pts(l), fill=v)
def line(d, l, w, v=255): d.line(pts(l), fill=v, width=w * 4, joint="curve")
def oval(d, b, v=255): d.ellipse([c * 4 for c in b], fill=v)
def noise(sig):
    n = nd.gaussian_filter(rng.standard_normal((S, S)), sig); return n / n.std()
def bevel(m, w, h):
    t = np.clip(nd.distance_transform_edt(m) / w, 0, 1); return h * np.sqrt(1 - (1 - t) ** 2)

SHIELD = [(64, 4), (112, 20), (112, 70), (96, 100), (64, 124), (32, 100), (16, 70), (16, 20)]
def badge(key, hexcol, sym):
    col = np.array(list(bytes.fromhex(hexcol)), float)
    outer = mask(lambda d: poly(d, SHIELD))
    field = nd.binary_erosion(outer, iterations=34)
    s = mask(sym) & field
    rivets = mask(lambda d: [oval(d, (x - 3, y - 3, x + 3, y + 3)) for x, y in [(23, 27), (105, 27), (64, 114)]])
    height = bevel(outer, 34, 22) - bevel(field, 10, 12) + bevel(s, 14, 16) + bevel(rivets, 12, 9)
    height += noise(1.2) * .35 + noise(7) * .6
    gy, gx = np.gradient(nd.gaussian_filter(height, 1.2))
    n = np.dstack((-gx, -gy, np.ones_like(gx))); n /= np.linalg.norm(n, axis=2, keepdims=True)
    l = np.array((-.5, -.65, .57)); l /= np.linalg.norm(l)
    diff = np.clip(n @ l, 0, 1)
    half = l + (0, 0, 1); half /= np.linalg.norm(half)
    spec = np.clip(n @ half, 0, 1) ** 30
    rgb = np.zeros((S, S, 3)) + (112, 110, 100)          # сталь рамки
    rgb[field] = col * .28 + 10                            # тёмная эмаль
    rgb[s] = col * .9
    rgb[rivets] = (130, 126, 112)
    wear = (noise(3) + noise(14) > 2.2) & (s | (outer & ~field))
    rgb[wear] = rgb[wear] * .5 + (50, 40, 30)              # потёртости и ржавчина
    scratch = Image.new("L", (S, S), 0); d = ImageDraw.Draw(scratch)
    for _ in range(45):
        x, y = rng.integers(40, 470, 2); d.line((x, y, x + rng.integers(-40, 40), y + rng.integers(-25, 25)), fill=255, width=2)
    rgb[np.array(scratch) > 0] += 28
    ao = 1 - np.clip((nd.gaussian_filter(height, 9) - height) / 22, 0, .5)
    out = rgb * ((.35 + .95 * diff) * ao)[..., None] + (spec * 75)[..., None] + noise(.7)[..., None] * 6
    a = nd.gaussian_filter(outer.astype(float), 1) * 255
    Image.fromarray(np.dstack((np.clip(out, 0, 255), a)).astype(np.uint8), "RGBA").resize((160, 160), Image.LANCZOS).save(f"assets/factions/{key}.png")

def loners(d):  # компас
    for a in range(8):
        t = a * np.pi / 4; r = 42 if a % 2 == 0 else 25
        p = lambda ang, k: (64 + np.cos(ang) * k, 60 + np.sin(ang) * k)
        poly(d, [p(t, r), p(t + .5, 9), (64, 60), p(t - .5, 9)])
    oval(d, (59, 55, 69, 65), 0)
def duty(d):  # меч и крылья-шевроны
    poly(d, [(64, 18), (71, 32), (68, 82), (60, 82), (57, 32)]); line(d, [(46, 84), (82, 84)], 7); line(d, [(64, 84), (64, 102)], 7)
    for y in (38, 53, 68):
        line(d, [(28, y - 6), (50, y + 6)], 7); line(d, [(100, y - 6), (78, y + 6)], 7)
def freedom(d):  # разорванная цепь
    for b in ((24, 56, 70, 90), (58, 32, 104, 66)):
        d.rounded_rectangle([c * 4 for c in b], 68, outline=255, width=36)
    line(d, [(52, 34), (74, 88)], 9, 0)
    for p in ([(40, 34), (50, 46)], [(56, 26), (58, 40)], [(88, 84), (76, 76)], [(74, 98), (68, 86)]): line(d, p, 5)
def sky(d):  # восход
    oval(d, (40, 36, 88, 84)); d.rectangle((0, 62 * 4, S, S), fill=0)
    for a in np.linspace(np.pi, 2 * np.pi, 7):
        line(d, [(64 + np.cos(a) * 30, 60 + np.sin(a) * 30), (64 + np.cos(a) * 42, 60 + np.sin(a) * 42)], 6)
    for y, x in ((68, 26), (80, 36), (92, 48)): line(d, [(x, y), (128 - x, y)], 6)
def mercs(d):  # прицел
    oval(d, (34, 30, 94, 90)); oval(d, (43, 39, 85, 81), 0); oval(d, (59, 55, 69, 65))
    for p in ([(64, 18), (64, 50)], [(64, 70), (64, 104)], [(24, 60), (54, 60)], [(74, 60), (104, 60)]): line(d, p, 6)
def bandits(d):  # череп и ножи
    for f in (lambda x: x, lambda x: 128 - x):
        poly(d, [(f(26), 28), (f(40), 33), (f(84), 82), (f(76), 89)]); line(d, [(f(72), 94), (f(90), 76)], 6); line(d, [(f(82), 86), (f(96), 100)], 9)
    oval(d, (40, 30, 88, 76), 0); oval(d, (43, 33, 85, 73)); d.rectangle((208, 260, 304, 340), fill=255)
    for x in (50, 67): oval(d, (x, 49, x + 12, 62), 0)
    poly(d, [(64, 62), (60, 71), (68, 71)], 0)
    for x in (58, 64, 70): line(d, [(x, 75), (x, 86)], 2, 0)
def monolith(d):  # кристалл
    poly(d, [(64, 20), (82, 46), (76, 96), (52, 96), (46, 46)]); line(d, [(64, 22), (60, 52), (64, 96)], 2, 0); line(d, [(46, 46), (60, 52), (82, 46)], 2, 0)
    poly(d, [(34, 60), (45, 72), (45, 96), (32, 92)]); poly(d, [(96, 54), (84, 70), (83, 96), (97, 90)])

for key, c, f in [("loners", "d2b27a", loners), ("duty", "c8402f", duty), ("freedom", "68a83c", freedom), ("clearsky", "4f97c4", sky),
                  ("mercs", "c29b3a", mercs), ("bandits", "a8573d", bandits), ("monolith", "9b78c8", monolith)]:
    badge(key, c, f)

if len(sys.argv) > 1:  # 6 бронекостюмов: два ряда по три
    sheet = Image.open(sys.argv[1]).convert("RGBA")
    lab, num = nd.label(np.array(sheet)[..., 3] > 40)
    big = np.argsort(nd.sum_labels(np.ones_like(lab), lab, range(1, num + 1)))[::-1][:6] + 1
    boxes = [(nd.find_objects((lab == i).astype(int))[0], i) for i in big]
    boxes.sort(key=lambda b: (b[0][0].start > sheet.height * .4, b[0][1].start))
    for key, ((ys, xs), i) in zip(["bulletproof", "zarya", "berill", "seva", "kikimora", "assault"], boxes):
        a = np.array(sheet)[ys, xs].copy()
        a[..., 3] *= nd.binary_dilation(lab[ys, xs] == i, iterations=2)
        im = Image.fromarray(a); side = max(im.size)
        sq = Image.new("RGBA", (side, side)); sq.paste(im, ((side - im.width) // 2, (side - im.height) // 2))
        sq.resize((256, 256), Image.LANCZOS).save(f"assets/armor/{key}.png")
