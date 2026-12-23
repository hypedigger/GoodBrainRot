# -*- coding: utf-8 -*-
"""
Icônes de menu des activités « Les lettres » (school_*.webp).

Assemblées à partir des autocollants de l'appli (let_*, ic_bus…) et de dessins faits ici (crayon, haut-parleur, étiquettes),
avec le même contour violet nuit et le même liseré blanc. Aucune image extérieure.

Usage (depuis la racine du dépôt) : python scripts/make_school_icons.py
"""
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

RES = Path(__file__).resolve().parent.parent / "app/src/main/res/drawable-nodpi"
S = 220          # taille finale
K = 4            # on dessine quatre fois plus grand, puis on réduit : bords lisses
INK = (43, 26, 92, 255)


def canvas():
    return Image.new("RGBA", (S * K, S * K), (0, 0, 0, 0))


def art(name, size, angle=0):
    """Un autocollant de l'appli, rogné, à [size] pixels finaux dans sa plus grande dimension."""
    im = Image.open(RES / f"{name}.webp").convert("RGBA")
    im = im.crop(im.getchannel("A").point(lambda a: 255 if a > 24 else 0).getbbox())
    f = size * K / max(im.size)
    im = im.resize((round(im.width * f), round(im.height * f)), Image.LANCZOS)
    return im.rotate(angle, Image.BICUBIC, expand=True) if angle else im


def put(base, im, cx, cy):
    base.alpha_composite(im, (round(cx * K - im.width / 2), round(cy * K - im.height / 2)))


def sticker(im, border=5):
    """Liseré blanc autour du dessin."""
    a = im.getchannel("A")
    fat = a.filter(ImageFilter.GaussianBlur(border * K * 0.55)).point(lambda v: 255 if v > 26 else 0).filter(ImageFilter.GaussianBlur(K * 0.6))
    out = Image.new("RGBA", im.size, (255, 255, 255, 0))
    out.putalpha(ImageChops.lighter(fat, a))
    out.alpha_composite(im)
    return out


def shape(draw):
    im = canvas()
    draw(ImageDraw.Draw(im))
    return im


def save(im, name):
    im.resize((S, S), Image.LANCZOS).save(RES / f"{name}.webp", quality=92, method=6)


def k(*v):
    return [x * K for x in v]


def crayon():
    """Un crayon debout, la pointe en bas, à tourner ensuite."""
    def d(g):
        w = 5 * K
        g.rounded_rectangle(k(88, 14, 132, 152), 10 * K, fill=(255, 122, 150, 255), outline=INK, width=w)
        g.rectangle(k(88, 44, 132, 58), fill=(255, 214, 224, 255)); g.rectangle(k(88, 120, 132, 134), fill=(255, 214, 224, 255))
        g.line(k(88, 44, 132, 44), fill=INK, width=w // 2); g.line(k(88, 58, 132, 58), fill=INK, width=w // 2)
        g.line(k(88, 120, 132, 120), fill=INK, width=w // 2); g.line(k(88, 134, 132, 134), fill=INK, width=w // 2)
        g.rounded_rectangle(k(88, 14, 132, 152), 10 * K, outline=INK, width=w)
        g.line(k(99, 66, 99, 112), fill=(255, 205, 216, 255), width=6 * K)
        g.polygon(k(92, 152, 128, 152, 116, 186, 104, 186), fill=(255, 150, 172, 255))
        g.line(k(92, 152, 104, 186, 116, 186, 128, 152, 92, 152), fill=INK, width=w, joint="curve")
        for x, y in ((92, 152), (104, 186), (116, 186), (128, 152)):
            g.ellipse(k(x - 2.5, y - 2.5, x + 2.5, y + 2.5), fill=INK)
    return shape(d)


def speaker():
    def d(g):
        w = 5 * K
        body = k(20, 92, 52, 92, 92, 58, 92, 162, 52, 128, 20, 128)
        g.polygon(body, fill=(134, 197, 255, 255)); g.line(body + body[:4], fill=INK, width=w, joint="curve")
        for x, y in ((20, 92), (52, 92), (92, 58), (92, 162), (52, 128), (20, 128)):
            g.ellipse(k(x - 2.5, y - 2.5, x + 2.5, y + 2.5), fill=INK)
        for r, c in ((26, (255, 157, 189, 255)), (46, (255, 201, 61, 255))):
            for width, col in ((13, INK), (6, c)):
                g.arc(k(92 - r, 110 - r, 92 + r, 110 + r), -48, 48, fill=col, width=width * K)
    return shape(d)


def letters():
    im = canvas()
    put(im, art("let_c", 92, -12), 164, 84); put(im, art("let_b", 92, 10), 60, 82); put(im, art("let_a", 122), 112, 136)
    save(im, "school_letters")


def trace():
    im = canvas()
    put(im, art("let_a", 150), 92, 112)
    put(im, sticker(crayon()).rotate(-38, Image.BICUBIC).resize((190 * K, 190 * K), Image.LANCZOS), 152, 116)
    save(im, "school_trace")


def sound():
    im = canvas()
    im.alpha_composite(sticker(speaker()))
    put(im, art("let_a", 88, 8), 176, 112)
    save(im, "school_sound")


def words():
    im = canvas()
    put(im, art("ic_bus", 128), 110, 72)
    for i, (l, tint) in enumerate((("b", (255, 224, 231)), ("u", (255, 246, 201)), ("s", (221, 246, 229)))):
        x = 46 + 64 * i
        def tile(g, x=x, tint=tint):
            g.rounded_rectangle(k(x - 29, 136, x + 29, 194), 12 * K, fill=tint + (255,), outline=INK, width=5 * K)
        im.alpha_composite(sticker(shape(tile), 4)); put(im, art(f"let_{l}", 46), x, 165)
    save(im, "school_words")


if __name__ == "__main__":
    letters(); trace(); sound(); words()
