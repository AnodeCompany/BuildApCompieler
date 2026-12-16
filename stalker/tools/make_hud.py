"""Генерирует 3 стиля HUD в assets/ui/hud/v1..v3. Запуск: python3 tools/make_hud.py"""
import os, random
from PIL import Image, ImageDraw, ImageFilter, ImageChops

S = 4  # суперсэмплинг
random.seed(1986)
STYLES = {
    1: dict(shape="plate", fill=(52,46,38), edge=(128,92,58), icon=(222,208,178), on=(232,162,58), hp=(168,52,38), st=(196,148,56)),
    2: dict(shape="cut",   fill=(22,32,22), edge=(96,138,66), icon=(166,220,112), on=(214,255,150), hp=(196,74,52), st=(128,188,72)),
    3: dict(shape="round", fill=(16,16,14), edge=(201,128,31), icon=(232,226,204), on=(255,190,80), hp=(204,58,48), st=(218,196,92)),
}

def grain(img, amount):
    n = Image.effect_noise((img.width // S, img.height // S), 60).resize(img.size)
    rgb = img.convert("RGB")
    mixed = Image.blend(rgb, ImageChops.overlay(rgb, Image.merge("RGB", (n, n, n))), amount)
    mixed.putalpha(img.getchannel("A"))
    return mixed

def body(w, h, st, on=False, alpha=205):
    W, H = w*S, h*S
    im = Image.new("RGBA", (W, H))
    d = ImageDraw.Draw(im)
    edge = st["on"] if on else st["edge"]
    fill = tuple(min(255, c + (38 if on else 0)) for c in st["fill"])
    def shape(i, col):
        i *= S
        box = [i, i, W-1-i, H-1-i]
        if st["shape"] == "round":
            d.rounded_rectangle(box, radius=(min(w, h)/2)*S - i, fill=col)
        elif st["shape"] == "plate":
            d.rounded_rectangle(box, radius=max(1, 9*S - i), fill=col)
        else:
            c = min(w, h) * 0.24 * S
            a, b, x, y = box
            d.polygon([(a+c,b),(x,b),(x,y-c),(x-c,y),(a,y),(a,b+c)], fill=col)
    shape(0, (0,0,0,alpha))
    shape(2, edge+(alpha,))
    shape(5 if min(w, h) > 40 else 3, fill+(alpha,))
    im = grain(im, 0.45 if st["shape"] == "plate" else 0.2)
    d = ImageDraw.Draw(im)
    if st["shape"] == "plate" and min(w, h) > 60:
        for x in (13, w-13):
            for y in (13, h-13):
                d.ellipse([(x-4)*S,(y-4)*S,(x+4)*S,(y+4)*S], fill=edge+(255,), outline=(0,0,0,220), width=S)
        for _ in range(40):
            x, y, r = random.randrange(8, w-8), random.randrange(8, h-8), random.randrange(1, 3)
            d.ellipse([x*S,y*S,(x+r)*S,(y+r)*S], fill=(122,66,30,130))
    if st["shape"] == "cut":
        for y in range(8, h-6, 4):
            d.line([(8*S,y*S),((w-8)*S,y*S)], fill=(0,0,0,70), width=S)
    return im

def icon(d, name, col):
    """Значки в координатах 0..100."""
    k = 128*S/100
    P = lambda pts: d.polygon([(x*k, y*k) for x, y in pts], fill=col)
    R = lambda a, b, c, e: d.rounded_rectangle([a*k,b*k,c*k,e*k], radius=2*k, fill=col)
    if name == "jump":
        P([(50,22),(72,46),(58,46),(58,64),(42,64),(42,46),(28,46)]); R(28,70,72,77)
    elif name == "run":
        for o in (0, 22):
            P([(26+o,28),(40+o,28),(58+o,50),(40+o,72),(26+o,72),(44+o,50)])
    elif name == "torch":
        R(18,43,46,57); P([(45,43),(58,35),(58,65),(45,57)])
        for y1, y2 in ((38,30),(50,50),(62,70)):
            d.line([(66*k,y1*k),(80*k,y2*k)], fill=col, width=int(4*k))
    elif name == "pause":
        R(34,28,45,72); R(55,28,66,72)

def save(im, path, size):
    im.resize(size, Image.LANCZOS).save(path)

for n, st in STYLES.items():
    out = f"assets/ui/hud/v{n}"
    os.makedirs(out, exist_ok=True)
    for name in ("jump", "run", "torch", "pause"):
        for on in (False, True):
            im = body(128, 128, st, on)
            layer = Image.new("RGBA", im.size)
            icon(ImageDraw.Draw(layer), name, (st["on"] if on else st["icon"])+(255,))
            if name == "torch":
                layer = layer.rotate(45, resample=Image.BICUBIC)
            im.alpha_composite(layer)
            save(im, f"{out}/{name}{'_on' if on else ''}.png", (128, 128))
    base = body(192, 192, dict(st, shape="round" if st["shape"] == "round" else st["shape"]), alpha=110)
    d = ImageDraw.Draw(base)
    for pts in ([(96,18),(108,34),(84,34)], [(96,174),(108,158),(84,158)], [(18,96),(34,84),(34,108)], [(174,96),(158,84),(158,108)]):
        d.polygon([(x*S,y*S) for x, y in pts], fill=st["icon"]+(170,))
    save(base, f"{out}/stick_base.png", (192, 192))
    save(body(80, 80, st, alpha=235), f"{out}/stick_knob.png", (80, 80))
    save(body(320, 26, dict(st, shape="plate" if st["shape"] == "plate" else st["shape"]), alpha=225), f"{out}/bar_frame.png", (320, 26))
    for key in ("hp", "st"):
        c = st[key]
        im = Image.new("RGBA", (308*S, 14*S), c+(255,))
        d = ImageDraw.Draw(im)
        d.rectangle([0,0,308*S,4*S], fill=tuple(min(255,v+45) for v in c)+(255,))
        d.rectangle([0,11*S,308*S,14*S], fill=tuple(v*2//3 for v in c)+(255,))
        im = grain(im, 0.3)
        if n != 3:
            d = ImageDraw.Draw(im)
            for x in range(22, 308, 22 if n == 1 else 11):
                d.line([(x*S,0),(x*S,14*S)], fill=(0,0,0,150), width=2*S)
        save(im, f"{out}/bar_{key}.png", (308, 14))
