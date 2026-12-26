# -*- coding: utf-8 -*-
"""
Ce que les banques de sons de jeux ont en commun (machine à billes, arène) : les outils de make_sling_sounds.py, la recherche
des prises dans FSD50K et VSCO 2, l'écriture des .ogg avec leurs mesures, et le tableau des crédits.
"""
import argparse
import subprocess
import sys
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy import signal

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_sling_sounds as sl   # noqa: E402

gs, SR = sl.gs, sl.SR
OUT = {}


def body(x, k, t, sec=.25, wet=1., tau=.05):
    """[x] entendu à travers un objet : un vrai choc sur cet objet, pris en [t] dans la prise [k], sert de résonance."""
    ir = sl.dec(sl.hit(k, t, sec), tau)
    y = signal.fftconvolve(x, ir / np.sqrt((ir ** 2).sum()))[:len(x)]
    return (1 - wet) * x + wet * y


def even(x, hz=6., floor=.25):
    """Égalise une prise dans la durée (aucun accident ne revient en refrain dans une boucle)."""
    e = np.sqrt(sl.lp(x ** 2, hz).clip(0))
    return x / (e + floor * np.median(e) + 1e-9)


def norm(x, r=.1):
    return x / (np.sqrt(np.mean(x ** 2)) + 1e-9) * r


def put(name, x, lufs, **kw):
    sl.OUT.clear()
    sl.put(name, x, lufs, **kw)
    OUT.update(sl.OUT)


def write(dst, prefix):
    dst.mkdir(parents=True, exist_ok=True)
    total = 0
    for name, (x, q, sr) in OUT.items():
        f = dst / f"sfx_{prefix}_{name}.ogg"
        if sr != SR:
            x = signal.resample_poly(x, sr // 100, SR // 100)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(sr), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", str(q), str(f)],
                       input=np.asarray(x).astype("<f4").tobytes(), check=True)
        total += f.stat().st_size
        z, _ = sf.read(str(f))                                                          # (mesuré sur le fichier fini)
        e, pw, fr = np.abs(z), np.abs(np.fft.rfft(z)) ** 2, np.fft.rfftfreq(len(z), 1 / sr)
        b = [int(round(100 * pw[(fr >= lo) & (fr < hi)].sum() / pw.sum())) for lo, hi in ((0, 300), (300, 1000), (1000, 4000), (4000, 30000))]
        print(f"{name:14s} {len(z) / sr:5.2f} s {f.stat().st_size / 1024:5.1f} Ko sonie {gs.loud(z if sr == SR else signal.resample_poly(z, SR // 100, sr // 100)):6.1f} crete {e.max():.2f} a {1000 * np.argmax(e > .5 * e.max()) / sr:4.0f} ms  bandes {b}")
    print(f"{len(OUT)} sons, {total / 1024:.0f} Ko")


def run(prefix, fam, sources, orch, cache):
    sl.SOURCES, sl.ORCH = sources, orch
    a = argparse.ArgumentParser()
    a.add_argument("--out", default=str(sl.ROOT / "app/src/main/res/raw"))
    a.add_argument("--cache", default=str(sl.ROOT / ".tmp" / cache))
    a.add_argument("--only", default="")
    o = a.parse_args()
    sl.CACHE = Path(o.cache)
    for k, f in fam.items():
        if not o.only or k in o.only.split(","):
            f()
    write(Path(o.out), prefix)
