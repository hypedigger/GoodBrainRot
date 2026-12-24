#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
GoodBrainRot — les sons de « Roulacolle » : ce qu'on entend quand un objet se colle, et quand la boule grandit.

Chaque son est un vrai bruit de matière (packs CC0 « Impact Sounds » et « Interface Sounds » de Kenney) posé sur une note
d'instrument enregistré (xylophone et guitare nylon de l'appli). Tous les sons de matière sont accordés sur do : le jeu les
transpose sur une gamme, si bien qu'une suite d'objets fait une mélodie qui monte.

Usage : python scripts/make_ball_sounds.py <dossier des packs Kenney> <dossier de sortie>
"""
import glob, os, sys
import numpy as np, soundfile as sf
from scipy.signal import butter, sosfilt, resample_poly

SR = 44100
K, OUT = sys.argv[1], sys.argv[2]
INST = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "instruments")
rng = np.random.default_rng(4)
C = 523.25          # do : la note sur laquelle tout est accordé


def load(path):
    x, sr = sf.read(path, always_2d=True); x = x.mean(1)
    if sr != SR: x = resample_poly(x, SR, sr)
    s = np.argmax(np.abs(x) > 0.02 * np.abs(x).max()); return x[max(0, s - 30):]
def k(name, i): return load(os.path.join(K, "impact", "Audio", f"{name}_{i:03d}.ogg"))
def ui(name, i): return load(os.path.join(K, "interface", "Audio", f"{name}_{i:03d}.ogg"))
def speed(x, r): n = int(len(x) / r); return np.interp(np.arange(n) * r, np.arange(len(x)), x)
def note(inst, midi, target, dur, tail=0.12):
    x = speed(load(os.path.join(INST, inst, f"{midi}.ogg")), 2 ** ((target - midi) / 12))[: int(dur * SR)].copy()
    n = min(len(x), int(tail * SR)); x[-n:] *= np.linspace(1, 0, n) ** 2; return x / (np.abs(x).max() + 1e-9)
def xylo(m, dur=0.6): return note("xylophone", 72 if m < 79 else 84 if m < 91 else 96, m, dur)
def nylon(m, dur=0.6): return note("nylon", min((40, 42, 44, 50, 52), key=lambda q: abs(q - m)) if not GUITAR else min(GUITAR, key=lambda q: abs(q - m)), m, dur)
GUITAR = sorted(int(os.path.basename(f)[:-4]) for f in glob.glob(os.path.join(INST, "nylon", "*.ogg")))
PIANO = sorted(int(os.path.basename(f)[:-4]) for f in glob.glob(os.path.join(INST, "piano", "*.ogg")))
def piano(m, dur=0.6): return note("piano", min(PIANO, key=lambda q: abs(q - m)), m, dur)
def filt(x, kind, f): return sosfilt(butter(2, f, kind, fs=SR, output="sos"), x)
def norm(x, p=1.0): return x / (np.abs(x).max() + 1e-9) * p
def tone(f, dur, decay, shape=lambda p: np.sin(p)):
    t = np.arange(int(dur * SR)) / SR; f = f(t) if callable(f) else np.full(len(t), f)
    return shape(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * decay) * np.minimum(1, t / 0.002)
def mix(*layers):
    n = max(int(a * SR) + len(x) for a, g, x in layers); o = np.zeros(n)
    for a, g, x in layers: i = int(a * SR); o[i:i + len(x)] += g * x
    return o
def room(x, wet=0.16, dur=0.5):
    """Une petite pièce claire, la même pour tous : les sons vont ensemble."""
    n = int(dur * SR); ir = np.random.default_rng(9).normal(size=n) * np.exp(-np.arange(n) / SR * 11); ir = filt(ir, "bandpass", [500, 6500]); ir /= np.sqrt((ir ** 2).sum())
    L = len(x) + n; f = np.fft.rfft(x, L) * np.fft.rfft(ir, L); return np.concatenate([x, np.zeros(n)]) + wet * np.fft.irfft(f, L)
def save(name, x, peak=0.82):
    x = room(x); e = np.abs(x); last = len(x) - np.argmax(e[::-1] > 0.004 * e.max()); x = x[:last]; m = min(len(x), 900); x[-m:] *= np.linspace(1, 0, m)
    x = np.tanh(norm(x, 1.15)); x = norm(x, peak); loud = np.sqrt(np.mean(x[: SR // 4] ** 2))
    if not name.startswith(("big", "grow")): x *= min(1.0, 0.21 / loud)          # même force à l'oreille pour toutes les matières
    sf.write(os.path.join(OUT, name + ".wav"), x, SR); SET[name] = x
SET = {}
def pop(f0, up=2.1, dur=0.11): return tone(lambda t: f0 * (1 + (up - 1) * np.minimum(1, t / 0.05)), dur, 26)
def boing(f0, dur=0.42): return tone(lambda t: f0 * (1 + 0.55 * np.exp(-t * 9)) * (1 + 0.09 * np.sin(2 * np.pi * 15 * t) * np.exp(-t * 4)), dur, 7, lambda p: np.sin(p) + 0.35 * np.sin(2 * p) + 0.12 * np.sin(3 * p))
def squeak(a, b, dur=0.13): return filt(tone(lambda t: a + (b - a) * np.sin(np.pi * np.minimum(1, t / dur) * 0.75), dur, 6, lambda p: np.sin(p + 1.4 * np.sin(p))) * np.hanning(int(dur * SR)) ** 0.4, "highpass", 500)


def build():
    os.makedirs(OUT, exist_ok=True)
    for v in range(3):
        n = v + 1; det = (0, 4, 7)[v]           # do, mi, sol : trois couleurs du même accord
        save(f"pearl_{n}", mix((0, 0.9, xylo(84 + 12, 0.5)), (0, 0.55, norm(speed(k("impactGlass_light", v), 1.4))), (0.05, 0.22, xylo(96 + det, 0.4))))
        save(f"wood_{n}", mix((0, 1.0, xylo(72, 0.45)), (0, 0.7, norm(k("impactWood_light", v))), (0, 0.45, norm(k("impactWood_medium", v)))))
        save(f"glass_{n}", mix((0, 0.8, norm(speed(ui("glass", v + 1), C * 4 / 1972))), (0, 0.5, xylo(96, 0.7)), (0.07, 0.30, xylo(96 + det, 0.6)), (0, 0.35, norm(k("impactGlass_medium", v)))))
        save(f"metal_{n}", mix((0, 0.75, norm(k("impactTin_medium", v))), (0, 0.55, tone(C * 2, 0.7, 6) + 0.6 * tone(C * 5.4, 0.7, 11) + 0.35 * tone(C * 8.9, 0.7, 16)), (0, 0.5, xylo(84, 0.4)), (0, 0.3, norm(k("impactMetal_light", v)))))
        save(f"fruit_{n}", mix((0, 0.8, pop(C * 0.9)), (0.055, 0.6, pop(C * 1.35)), (0, 0.55, norm(filt(k("impactSoft_medium", v), "lowpass", 1800))), (0.02, 0.40, nylon(72, 0.35)), (0.02, 0.25, norm(filt(k("footstep_grass", v)[:5000], "bandpass", [900, 4500])))))
        save(f"plush_{n}", mix((0, 0.55, squeak(900 + 60 * v, 1500 + 120 * v)), (0.15, 0.40, squeak(1500 + 80 * v, 1000, 0.09)), (0, 0.6, norm(k("impactSoft_medium", v))), (0, 0.40, nylon(72, 0.4))))
        save(f"paper_{n}", mix((0, 0.8, norm(filt(k("footstep_carpet", v), "lowpass", 4500))), (0, 0.8, nylon(72, 0.5)), (0.045, 0.45, nylon(72 + max(det, 3) + (1 if det == 0 else 0), 0.45)), (0.03, 0.10, norm(filt(ui("scratch", v + 1), "lowpass", 3500)))))
        save(f"leaf_{n}", mix((0, 0.55, norm(filt(k("footstep_grass", v)[:14000] * np.linspace(1, 0, min(14000, len(k("footstep_grass", v)))) , "highpass", 900))), *[(0.035 * i, 0.55 - 0.08 * i, nylon(72 + s, 0.6)) for i, s in enumerate((0, 4, 7, 12))]))
        save(f"snow_{n}", mix((0, 0.9, norm(k("footstep_snow", v))), (0.02, 0.5, xylo(96, 0.6)), (0.09, 0.35, xylo(96 + 7, 0.6)), (0.16, 0.22, xylo(108, 0.5))))
        save(f"bounce_{n}", mix((0, 0.9, boing(C * 0.5)), (0, 0.6, norm(k("impactSoft_medium", v + 1))), (0, 0.3, xylo(72, 0.35))))
        low = tone(lambda t: 62 + 70 * np.exp(-t * 26), 0.7, 5.5)
        save(f"big_{n}", mix((0, 1.0, low), (0, 0.7, norm(k("impactPlank_medium", v))), (0.02, 0.4, norm(k("impactWood_heavy", v))), *[(0.06 + 0.055 * i, 0.42, xylo(72 + s, 0.7)) for i, s in enumerate((0, 4, 7, 12, 16 + v))]), 0.92)
    # les instruments jouent vraiment
    save("xylophone", mix(*[(0.045 * i, 0.7, xylo(72 + s, 0.8)) for i, s in enumerate((0, 2, 4, 7, 9, 12, 14, 16, 19, 24))]))
    save("guitar", mix(*[(0.028 * i, 0.7, nylon(48 + s, 1.6)) for i, s in enumerate((0, 4, 7, 12, 16, 19))]))
    save("piano", mix(*[(0.10 * (i // 3), 0.6, piano(s, 1.2)) for i, s in enumerate((60, 64, 67, 67, 72, 76, 72, 76, 84))]))
    drum = lambda f: tone(lambda t: f * (1 + 0.9 * np.exp(-t * 34)), 0.35, 11) + 0.25 * norm(filt(rng.normal(size=int(0.35 * SR)) * np.exp(-np.arange(int(0.35 * SR)) / SR * 45), "bandpass", [300, 3500]))
    save("drum", mix((0, 0.8, drum(190)), (0.10, 0.8, drum(150)), (0.20, 1.0, drum(105)), (0.32, 0.5, norm(k("impactTin_medium", 2)))))
    # la boule grandit : trois idées
    air = lambda d: norm(filt(rng.normal(size=int(d * SR)), "bandpass", [500, 5000]) * np.sin(np.pi * np.linspace(0, 1, int(d * SR))) ** 2)
    boom = tone(lambda t: 48 + 95 * np.exp(-t * 16), 1.2, 3.6)
    run = [(0.030 * i, 0.30 + 0.022 * i, xylo(60 + s, 0.6)) for i, s in enumerate((0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24, 26, 28, 31, 33, 36))]
    save("grow_1", mix(*run, (0.10, 0.35, air(0.5)), (0.50, 1.0, boom), *[(0.50, 0.42, piano(m, 1.5)) for m in (48, 60, 64, 67, 72)], *[(0.50 + 0.07 * i, 0.35, xylo(m, 0.9)) for i, m in enumerate((84, 88, 91, 96))]), 0.95)
    blow = tone(lambda t: 130 * 2 ** (np.minimum(1, t / 0.55) * 2.4) * (1 + 0.03 * np.sin(2 * np.pi * 22 * t)), 0.58, 0.2, lambda p: np.sin(p + 0.9 * np.sin(p))) * np.linspace(0.25, 1, int(0.58 * SR))
    save("grow_2", mix((0, 0.45, blow), (0.05, 0.3, air(0.5)), (0.57, 0.8, pop(300, 2.6, 0.16)), (0.57, 0.9, boom), (0.60, 0.7, boing(C * 0.5, 0.6)), *[(0.66 + 0.09 * i, 0.5, xylo(m, 0.9)) for i, m in enumerate((72, 79, 84, 88, 91, 96))]), 0.95)
    save("grow_3", mix(*[(0.13 * i, 0.55, nylon(m, 0.7)) for i, m in enumerate((60, 64, 67))], *[(0.13 * i, 0.4, xylo(m + 12, 0.6)) for i, m in enumerate((60, 64, 67))], (0.12, 0.4, air(0.45)), (0.40, 1.0, boom), *[(0.40 + 0.022 * i, 0.5, nylon(m, 1.8)) for i, m in enumerate((48, 55, 60, 64, 67, 72))], *[(0.40 + 0.055 * i, 0.30, xylo(m, 0.8)) for i, m in enumerate((84, 86, 88, 91, 93, 96, 98, 100, 103, 108))]), 0.95)


if __name__ == "__main__":
    build(); print(len(SET), "sons ->", OUT)
