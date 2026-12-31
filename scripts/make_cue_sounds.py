# -*- coding: utf-8 -*-
"""
Deux petits sons entendus partout, « réussite » et « magie » : quatre propositions chacun (en service : ok_bois et mg_lames), jouées par les vrais instruments du jeu de concert
(voir make_end_sounds.py), pour remplacer les sons calculés par l'appli.

    python scripts/make_cue_sounds.py --out DOSSIER          -> cue_<nom>.wav, à écouter
                                      --ogg                  -> écrit aussi les deux sons en service, app/src/main/res/raw/sfx_sig_{ok,magic}.ogg
"""
import argparse
import subprocess
from pathlib import Path

import numpy as np
from scipy.io import wavfile

import make_end_sounds as end

R = end.R


def finish(m, wet, room, tail=.35):
    y = m.done(wet, room); n = int(tail * R); y[-n:] *= np.linspace(1, 0, n)[:, None]; return y


def ok_cordes():
    """Trois notes pincées qui montent, et le vibraphone qui répond : la petite soeur du jardin de sable."""
    m = end.Mix(1.5, 132)
    for i, n in enumerate((62, 67, 69)): m.note(i * .22, "nylon" if i == 0 else "ukulele", n, .55, .8, pan=-.2 + .1 * i, rel=.4)
    m.chord(.7, "ukulele", (74, 69), .46, 1.1, .02, rel=.6); m.note(.72, "vibes", 74, .34, 1.1, pan=.2, rel=.7); m.note(.95, "vibes", 81, .22, 1.0, pan=.3, rel=.6)
    return finish(m, .16, 1.0)


def ok_bois():
    """Xylophone et claquement de doigts : bref et gai."""
    m = end.Mix(1.1, 150)
    for i, n in enumerate((72, 76, 79)): m.note(i * .25, "xylophone", n, .55, .4, pan=-.1 + .1 * i)
    m.note(.8, "xylophone", 84, .62, .7, rel=.3); m.hit(.8, "snap", .5, pan=.2); m.note(.8, "bass", 36, .5, .5, rel=.3)
    return finish(m, .10, .6)


def ok_piano():
    """Deux accords de piano, doux et ronds."""
    m = end.Mix(1.6, 120)
    m.chord(0, "piano", (60, 65, 69), .36, .3, .008, rel=.15); m.chord(.5, "piano", (60, 64, 67, 72), .44, 1.3, .016, rel=.8); m.note(.55, "vibes", 79, .24, 1.1, pan=.25, rel=.7)
    return finish(m, .15, 1.0)


def ok_mains():
    """Deux frappes de mains et un accord de ukulélé."""
    m = end.Mix(1.2, 150)
    m.hit(0, "claps", .55); m.hit(.5, "claps", .6); m.chord(0, "ukulele", (64, 67, 72), .34, .2, .006, rel=.08); m.chord(.5, "ukulele", (67, 72, 76), .44, .9, .012, rel=.5); m.hit(.5, "tambourine", .22, pan=.3)
    return finish(m, .10, .6)


def mg_lames():
    """Une cascade de vibraphone qui monte et scintille."""
    m = end.Mix(1.9, 120)
    for i, n in enumerate((74, 76, 79, 81, 86, 88)): m.note(i * .13, "vibes", n, .30 + .02 * i, 1.4, pan=-.3 + .12 * i, rel=.8)
    m.note(.85, "glock", 91, .12, 1.2, pan=.3, rel=.7)
    return finish(m, .22, 1.4)


def mg_harpe():
    """Des cordes pincées qui s'envolent, comme une harpe."""
    m = end.Mix(1.9, 120)
    for i, n in enumerate((50, 57, 62, 64, 67, 69, 74, 76, 81)): m.note(i * .10, "nylon" if n < 66 else "ukulele", n, .36 + .015 * i, 1.3, pan=-.3 + .07 * i, rel=.7)
    m.note(.95, "vibes", 86, .20, 1.2, pan=.25, rel=.7)
    return finish(m, .24, 1.5)


def mg_triangle():
    """Un triangle, et deux notes claires au-dessus."""
    m = end.Mix(1.7, 120)
    m.hit(0, "triangle", .32, pan=.2); m.note(.06, "glock", 84, .22, 1.2, pan=-.15, rel=.7); m.note(.3, "glock", 91, .20, 1.2, pan=.2, rel=.7); m.note(.3, "vibes", 79, .30, 1.2, rel=.7)
    return finish(m, .20, 1.3)


def mg_grelots():
    """Des grelots qui frémissent et trois notes de vibraphone."""
    m = end.Mix(1.7, 120)
    m.hit(0, "sleigh", .34, pan=.15)
    for i, n in enumerate((74, 81, 86)): m.note(.12 + i * .2, "vibes", n, .36, 1.3, pan=-.2 + .2 * i, rel=.7)
    return finish(m, .18, 1.2)


SOUNDS = {f.__name__: f for f in (ok_cordes, ok_bois, ok_piano, ok_mains, mg_lames, mg_harpe, mg_triangle, mg_grelots)}
if __name__ == "__main__":
    ap = argparse.ArgumentParser(); ap.add_argument("--out", type=Path, required=True); ap.add_argument("--ogg", action="store_true"); a = ap.parse_args(); a.out.mkdir(parents=True, exist_ok=True)
    for name, make in SOUNDS.items():
        end.rnd = np.random.default_rng(5); y = make(); wavfile.write(a.out / f"cue_{name}.wav", R, (y * 32767).astype("int16")); print(name, f"{len(y) / R:.1f} s")
        key = {"ok_bois": "ok", "mg_lames": "magic"}.get(name)
        if a.ogg and key: subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(a.out / f"cue_{name}.wav"), "-c:a", "libvorbis", "-q:a", "5", "-map_metadata", "-1", str(end.APP / f"res/raw/sfx_sig_{key}.ogg")], check=True)
