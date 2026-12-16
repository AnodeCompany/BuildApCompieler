"""Спрайты интерфейса. Запуск из корня проекта: python3 tools/make_ui.py"""
import random
from PIL import Image, ImageDraw, ImageChops, ImageFilter
random.seed(7)

def noise(im, a):
    px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, al = px[x, y]; n = random.randint(-a, a)
            px[x, y] = (r + n, g + n, b + n, al)

def plate(w, h, fill, edge, corners=False, hatch=True, glow=None):
    im = Image.new("RGBA", (w, h), fill + (255,)); d = ImageDraw.Draw(im)
    if hatch:  # перекрёстная штриховка, бесшовная (шаг 8)
        c = tuple(v + 7 for v in fill) + (255,)
        for k in range(-h, w + h, 8):
            d.line([(k, 0), (k + h, h)], fill=c); d.line([(k, 0), (k - h, h)], fill=c)
    if glow:
        m = Image.new("L", (w, h), 0)
        ImageDraw.Draw(m).ellipse((w * .1, h * .1, w * .9, h * .9), fill=120)
        im.paste(Image.new("RGBA", (w, h), glow + (255,)), (0, 0), m.filter(ImageFilter.GaussianBlur(h / 4)))
    noise(im, 6); d = ImageDraw.Draw(im)
    d.rectangle((0, 0, w - 1, h - 1), outline=(8, 8, 6, 255))
    d.rectangle((1, 1, w - 2, h - 2), outline=edge + (255,))
    d.rectangle((3, 3, w - 4, h - 4), outline=(10, 10, 8, 255))
    if corners:
        c = (138, 136, 118, 255)
        for x, sx in ((6, 1), (w - 7, -1)):
            for y, sy in ((6, 1), (h - 7, -1)):
                d.line([(x, y), (x + 16 * sx, y)], fill=c, width=2); d.line([(x, y), (x, y + 16 * sy)], fill=c, width=2)
    return im

K = "assets/ui/kit/"
plate(120, 120, (26, 27, 23), (74, 74, 62), corners=True).save(K + "panel.png")
plate(64, 64, (13, 14, 11), (48, 49, 40), hatch=False).save(K + "inset.png")
for name, fill, edge, glow in [("normal", (34, 35, 29), (78, 78, 65), None),
        ("hover", (43, 33, 18), (201, 128, 31), (92, 66, 28)),
        ("pressed", (20, 18, 12), (232, 162, 58), (70, 48, 18)),
        ("disabled", (22, 23, 18), (42, 43, 36), None)]:
    plate(96, 36, fill, edge, hatch=False, glow=glow).save(K + f"btn_{name}.png")

