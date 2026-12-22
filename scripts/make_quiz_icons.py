# -*- coding: utf-8 -*-
"""
Objets à compter du quiz « Compte ! », sans visage : pomme et étoile.

Part des autocollants de l'appli (ic_apple, ic_star), efface les yeux, la bouche et les joues, puis
ajoute un reflet. Les images sont rognées au plus juste.

Usage (depuis la racine du dépôt) : python scripts/make_quiz_icons.py
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

RES = Path(__file__).resolve().parent.parent / "app/src/main/res/drawable-nodpi"
K = 4   # on dessine quatre fois plus grand, puis on réduit : bords lisses


def layer(size, draw, blur=0):
    im = Image.new("RGBA", size, (0, 0, 0, 0))
    draw(ImageDraw.Draw(im))
    return im.filter(ImageFilter.GaussianBlur(blur)) if blur else im


def shine(d, x, y, w, h):
    """Reflet d'autocollant : un ovale et un point."""
    d.ellipse((x, y, x + w, y + h), fill=(255, 255, 255, 215))
    d.ellipse((x + w * 1.2, y - h * 0.55, x + w * 1.2 + h * 0.8, y + h * 0.25), fill=(255, 255, 255, 215))


def make(name, face, sample, extra):
    im = Image.open(RES / f"ic_{name}.webp").convert("RGBA")
    base = im.getpixel(sample)
    im = im.resize((256 * K, 256 * K), Image.LANCZOS)
    ImageDraw.Draw(im).rounded_rectangle([v * K for v in face], radius=8 * K, fill=base)
    for lay in extra(im.size):
        im.alpha_composite(lay)
    im = im.crop(im.getchannel("A").point(lambda a: 255 if a > 20 else 0).getbbox())
    im.thumbnail((320, 320), Image.LANCZOS)
    im.save(RES / f"quiz_{name}.webp", quality=90, method=6)
    print(name, im.size)


def tilted(size, x, y, w, h, angle):
    lay = layer(size, lambda d: shine(d, x * K, y * K, w * K, h * K))
    return lay.rotate(angle, center=((x + w / 2) * K, (y + h / 2) * K), resample=Image.BICUBIC)


make("apple", (80, 122, 176, 156), (128, 110), lambda s: [tilted(s, 58, 102, 22, 10, 55)])
make("star", (78, 112, 178, 148), (128, 90), lambda s: [tilted(s, 108, 66, 16, 8, 58)])
