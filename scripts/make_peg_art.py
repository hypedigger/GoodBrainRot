# -*- coding: utf-8 -*-
"""
Les images du jeu de perles : pour chaque monde, le décor, debout et couché, et les cinq visages d'une perle (le lanceur et le panier : make_peg_tools.py).
Les images de départ sont générées en local (Z-Image Turbo) ; ce script les détoure, les teinte et les range.

    python scripts/make_peg_art.py --src DOSSIER --out app/src/main/res/drawable-nodpi
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image

F = np.float32
# décor, perle, puis pour chaque visage : teinte, force de la teinte, lumière, couleur gardée
WORLDS = {
    "lanterns": ("lanternes", "lanterne", dict(plain=((.52, .48, .46), .75, .62, .3), goal=((1, .16, .10), .75, 1.05, 1), power=((.35, .62, 1.15), .85, 1.25, 1), gold=((1.40, .92, .20), .85, 1.25, 1), lit=(None, 0, 1.35, 1))),
    "dome": ("observatoire", "gemme", dict(plain=(None, 0, 1.15, 1), goal=((1.5, .50, .12), .75, 2.6, 1), power=((.40, 1.5, .80), .85, 2.6, 1), gold=((1.5, 1.2, .25), .9, 4.2, 1), lit=((1.5, 1.15, .50), .75, 3.4, 1))),
    "reef": ("recif", "perle", dict(plain=((.50, .72, .80), .75, .80, 1), goal=((1, .38, .62), .75, 1.25, 1), power=((.72, .55, 1.3), .85, 1.15, 1), gold=((1.35, 1.0, .35), .85, 1.15, 1), lit=((.45, 1.05, .92), .75, 1.15, 1)))}


def peg(img, d, hue, k, gain, sat):
    """Le disque de la perle, sans son fond noir, teinté."""
    a = np.asarray(img.convert("RGB")).astype(F) / 255; ys, xs = np.where(a.max(2) > .13); y0, y1 = np.percentile(ys, [1, 99]); x0, x1 = np.percentile(xs, [1, 99])
    cx, cy, r = (x0 + x1) / 2, (y0 + y1) / 2, max(x1 - x0, y1 - y0) / 2 * 1.03
    a = np.asarray(img.convert("RGB").crop((int(cx - r), int(cy - r), int(cx + r), int(cy + r))).resize((d * 3, d * 3), Image.LANCZOS)).astype(F) / 255
    g = a @ np.array([.3, .59, .11], F); a = g[..., None] + (a - g[..., None]) * sat
    if hue is not None: a = g[..., None] * np.array(hue, F) * 1.5 * k + a * (1 - k)
    yy, xx = np.mgrid[0:d * 3, 0:d * 3]; al = np.clip((1 - np.hypot(xx - d * 1.5, yy - d * 1.5) / (d * 1.5)) * d * .6, 0, 1)
    return Image.fromarray((np.dstack([np.clip(a * gain, 0, 1), al]) * 255).astype(np.uint8), "RGBA").resize((d, d), Image.LANCZOS)


def main():
    p = argparse.ArgumentParser(); p.add_argument("--src", type=Path, required=True); p.add_argument("--out", type=Path, required=True); p.add_argument("--only"); a = p.parse_args(); a.out.mkdir(parents=True, exist_ok=True)
    for w, (ground, face, faces) in WORLDS.items():
        if a.only and a.only != w: continue
        Image.open(a.src / f"{ground}.png").convert("RGB").save(a.out / f"pg_{w}.webp", quality=88, method=6)
        if (a.src / f"{ground}_large.png").exists(): Image.open(a.src / f"{ground}_large.png").convert("RGB").save(a.out / f"pg_{w}_wide.webp", quality=88, method=6)
        for k, v in faces.items(): peg(Image.open(a.src / f"{face}.png"), 160, *v).save(a.out / f"pg_{w}_{k}.webp", quality=92, method=6)


if __name__ == "__main__": main()
