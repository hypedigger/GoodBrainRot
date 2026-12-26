# -*- coding: utf-8 -*-
"""
Les sons de « Drôles d'enquêtes », tous fabriqués ici : la cloche du jardin, la flûte-carotte (une note, puis « Au clair de
la lune », air traditionnel, à deux voix), la valse du fantôme (écrite pour ce jeu) et la bulle de savon.

Écoutés et validés par le propriétaire le 26 décembre 2026 : le tirage est fixe, le script redonne exactement les mêmes.

Usage (depuis la racine du dépôt, numpy + soundfile + ffmpeg) :
    python scripts/make_sleuth_sounds.py <dossier des wav>      # écrit aussi app/src/main/res/raw/sfx_eq_*.ogg
"""
import subprocess
import sys
from pathlib import Path

import numpy as np
import soundfile as sf

SR = 44100
OUT = Path(sys.argv[1])
RAW = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "res" / "raw"
rg = np.random.default_rng(4)


def time(d):
    return np.arange(int(SR * d)) / SR


def room(x, wet=0.18, d=1.1):
    """Une petite pièce autour du son."""
    n = int(SR * d)
    h = rg.standard_normal(n) * np.exp(-np.linspace(0, 6.5, n))
    h = np.convolve(h, np.ones(9) / 9, "same")
    h /= np.sqrt((h ** 2).sum())
    size = len(x) + n
    y = np.fft.irfft(np.fft.rfft(x, size) * np.fft.rfft(h, size), size)
    return np.concatenate([x, np.zeros(n)])[:size] * (1 - wet * 0.5) + y * wet


def write(name, x, rate=SR):
    """[rate] : une longue musique est rangée à 32 kHz (un SoundPool ne garde qu'un mégaoctet par son)."""
    x = x / np.abs(x).max() * 0.8
    f = int(0.02 * SR)
    x[-f:] *= np.linspace(1, 0, f)
    wav = OUT / f"{name}.wav"
    sf.write(wav, x.astype(np.float32), SR)
    if name == "midnight":        # la cloche entière, seulement pour l'écoute : le jeu sonne chaque coup avec le battant
        return
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(wav), "-ac", "1", "-ar", str(rate), "-c:a", "libvorbis", "-q:a", "3",
                    "-map_metadata", "-1", "-bitexact", str(RAW / f"sfx_eq_{name}.ogg")], check=True)


def bell(f, d=3.2):
    """Les partiels d'une vraie cloche (bourdon, prime, tierce, quinte, nominal…) et le choc du battant."""
    t = time(d)
    y = 0
    for r, a, k in [(.5, .42, 1.0), (1, .70, 1.5), (1.19, .50, 1.9), (1.503, .28, 2.6), (2.0, .85, 2.3), (2.51, .30, 3.6), (2.66, .22, 4.0),
                    (3.01, .34, 4.4), (4.02, .22, 6), (5.4, .12, 9), (6.9, .07, 12)]:
        y = y + a * np.sin(2 * np.pi * f * r * (t + 0.0006 * np.sin(2 * np.pi * .7 * t)) + rg.random() * 6) * np.exp(-k * t * 1.25) * (1 + .10 * np.sin(2 * np.pi * (1.1 + r * .6) * t))
    c = rg.standard_normal(len(t)) * np.exp(-t * 260)
    return y * np.minimum(1, t / .002) + np.convolve(c, np.ones(6) / 6, "same") * .5


def flute(f, d):
    """Un souffle doux, un peu maladroit."""
    t = time(d + .09)
    vib = 1 + .006 * np.sin(2 * np.pi * 5.1 * t + rg.random() * 6) * np.clip((t - .12) * 6, 0, 1)
    ph = 2 * np.pi * np.cumsum(f * vib * (1 - .018 * np.exp(-t * 38))) / SR
    env = np.minimum(1, t / .045) * np.clip((d + .09 - t) / .09, 0, 1)
    n = rg.standard_normal(len(t))
    fr = np.fft.rfftfreq(len(n), 1 / SR)
    n = np.fft.irfft(np.fft.rfft(n) * np.exp(-((fr - f * 1.6) / (f * .9)) ** 2), len(n))
    n /= np.abs(n).max()
    return env * (np.sin(ph) + .24 * np.sin(2 * ph) + .10 * np.sin(3 * ph) + .04 * np.sin(4 * ph) + n * (.10 + .35 * np.exp(-t * 28)))


def tune(notes, beat):
    """[notes] : hauteur MIDI, durée en temps, et ainsi de suite."""
    s = np.zeros(int(SR * (sum(notes[1::2]) * beat + 1)))
    x = 0
    for m, l in zip(notes[::2], notes[1::2]):
        q = flute(440 * 2 ** ((m - 69) / 12), l * beat * .92)
        i = int(SR * x)
        s[i:i + len(q)] += q
        x += l * beat
    return s


OUT.mkdir(parents=True, exist_ok=True)
# (l'ordre compte : le tirage se suit d'un son à l'autre)
a, b = bell(523.3), bell(415.3)
write("ding", room(a))
write("dong", room(b))
s = np.zeros(int(SR * 6.2))
for k, q in enumerate([a, b, a, b]):
    i = int(SR * .70 * k)
    s[i:i + len(q)] += q
write("midnight", room(s))
MOON = [72, 1, 72, 1, 72, 1, 74, 1, 76, 2, 74, 2, 72, 1, 76, 1, 74, 1, 74, 1, 72, 4]
s = tune(MOON, .34)
third = tune([m - (4 if m in (76, 72) else 3) if i % 2 == 0 else m for i, m in enumerate(MOON)], .34)
write("flute", room(flute(523.3, .5)))
write("concert", room(s + .5 * third[:len(s)]))
write("waltz", room(tune([69, 1, 72, 1, 76, 1, 74, 2, 72, 1, 71, 1, 74, 1, 77, 1, 76, 3, 69, 1, 72, 1, 76, 1, 81, 2, 79, 1, 76, 1, 74, 1, 71, 1, 72, 3], .42), .32, 1.8), 32000)
t = time(.55)
g = np.sin(2 * np.pi * np.cumsum(260 + 420 * (t / .55) ** 1.6 + 22 * np.sin(2 * np.pi * 13 * t)) / SR) * np.sin(np.pi * t / .55) ** .7 * .5
u = time(.14)
pl = np.sin(2 * np.pi * np.cumsum(420 + 1500 * (u / .14) ** .6) / SR) * np.exp(-u * 34) * np.minimum(1, u / .002)
write("bubble", room(g, .1, .4))
write("plop", room(np.concatenate([pl, np.zeros(2000)]), .1, .4))
