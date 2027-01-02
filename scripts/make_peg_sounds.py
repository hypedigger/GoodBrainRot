# -*- coding: utf-8 -*-
"""
Les notes du jeu de perles : une gamme qui monte à chaque perle touchée, jouée par les vrais instruments du jeu de concert (voir make_end_sounds.py).
Pour chaque monde : pg_<monde>_n00 … n13 (perle ordinaire), pg_<monde>_g00 … g13 (perle à allumer, doublée par les lames), pg_<monde>_shot et pg_<monde>_end (la fête).

    python scripts/make_peg_sounds.py --out DOSSIER [--ogg]     -> wav à écouter ; --ogg : écrit aussi app/src/main/res/raw/
"""
import argparse
import subprocess
from pathlib import Path

import numpy as np
from scipy.io import wavfile

import make_end_sounds as end

R = end.R
WORLDS = {"lanterns": ("ukulele", "vibes", (0, 2, 5, 7, 9), 62, 86, .20, 1.5), "dome": ("vibes", "glock", (0, 2, 4, 7, 11), 60, 89, .24, 2.0), "reef": ("archtop", "vibes", (0, 3, 5, 7, 10), 50, 79, .30, 2.4)}


def scale(w, j): _, _, s, low, up, _, _ = WORLDS[w]; n = low + s[j % len(s)] + 12 * (j // len(s)); return n if n <= up else n - 12


def quiet(m, wet, room, peak, fade): y = m.done(wet, room); k = int(fade * R); y[-k:] *= np.linspace(1, 0, k)[:, None] ** 1.5; return y / np.abs(y).max() * peak


def make(w):
    inst, top, s, low, up, wet, room = WORLDS[w]; out = {}
    for j in range(14):
        n = scale(w, j); m = end.Mix(1.25, 60); m.note(.004, inst, n, .6, 1.1, rel=.5); out[f"n{j:02d}"] = quiet(m, wet, room * .6, .50, .5)
        m = end.Mix(1.7, 60); m.note(.004, inst, n, .6, 1.3, rel=.6); m.note(.004, top, n + 12 if n + 12 <= 91 else n, .34, 1.5, pan=.15, rel=.8); out[f"g{j:02d}"] = quiet(m, wet, room * .7, .72, .7)
    m = end.Mix(1.6, 60); m.hit(0, "kick", .8, 1, .8); m.hit(0, "stick", .30, rate=.7); y = quiet(m, .06, .4, .55, .2)[:int(.6 * R)]; y[-9000:] *= np.linspace(1, 0, 9000)[:, None]; out["shot"] = y
    m = end.Mix(4.2, 60); r = low - 12 if low >= 57 else low
    for q, d in enumerate((0, 7, 12, 12 + s[2], 19, 24)): m.note(.02 * q, "nylon" if q < 3 else inst, r + d if r + d <= up else r + d - 12, .45, 2.9, rel=1.4)
    b = 38 + (r - 38) % 12; m.hit(0, "kick", .9, 2, .6); m.note(0, "bass", b - 12 if b > 45 else b, .7, 2.8, rel=1.3)
    for q in range(9): m.note(.25 + q * .085, top, min(low + 12 + s[q % len(s)] + 12 * (q // len(s)), 96), .26, 1.9, pan=-.3 + .07 * q, rel=1.0)
    out["end"] = quiet(m, wet, room, .88, 1.2); return out


if __name__ == "__main__":
    q = argparse.ArgumentParser(); q.add_argument("--out", required=True); q.add_argument("--ogg", action="store_true"); q.add_argument("--only"); a = q.parse_args(); out = Path(a.out); out.mkdir(parents=True, exist_ok=True)
    for w in WORLDS:
        if a.only and w not in a.only.split(","): continue
        for k, y in make(w).items():
            f = out / f"pg_{w}_{k}.wav"; wavfile.write(f, R, (y * 32767).astype(np.int16))
            if a.ogg: subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(f), "-ac", "1" if k != "end" else "2", "-c:a", "libvorbis", "-q:a", "3", str(end.APP / f"res/raw/sfx_pg_{w}_{k}.ogg")], check=True)
        print(w)
