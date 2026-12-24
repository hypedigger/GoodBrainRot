"""« Balai volant » : les sons du vol, tous fabriqués ici (bruit filtré, cloches et cordes calculées ; aucun enregistrement).

Rien n'entre dans l'appli : le script écrit les sons dans un dossier de travail, et une seule bande à écouter où ils se
suivent, séparés par un silence. Ils ne rejoindront res/raw qu'une fois écoutés et choisis.

Usage : python scripts/make_broom_sounds.py [dossier de sortie]      (ffmpeg doit être dans le PATH)
"""
import os
import subprocess
import sys

import numpy as np
from scipy.signal import butter, fftconvolve, sosfilt

SR = 44100
rng = np.random.default_rng(7)


def T(s): return np.arange(int(SR * s)) / SR
def noise(s): return rng.standard_normal(int(SR * s))


def band(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo / (SR / 2), min(hi, SR / 2.1) / (SR / 2)], "band", output="sos"), x)


def sweep(x, f0, f1, width=0.7, steps=64):
    """Bruit dont la hauteur glisse : une suite de filtres fondus l'un dans l'autre."""
    n = len(x); out = np.zeros(n); hop = n // steps + 1; win = np.hanning(2 * hop)
    for i in range(steps + 1):
        f = f0 * (f1 / f0) ** (i / steps); a = max(0, (i - 1) * hop); b = min(n, (i + 1) * hop)
        if b - a < 32: continue
        out[a:b] += band(x[a:b], f * (1 - width / 2), f * (1 + width / 2)) * win[a - (i - 1) * hop:b - (i - 1) * hop]
    return out


def env(n, a, r): t = np.arange(n) / SR; return np.minimum(1, t / a) * np.exp(-np.maximum(0, t - a) / r)
def add(o, x, at): i = int(at * SR); n = min(len(x), len(o) - i); o[i:i + n] += x[:n]; return o


def bell(f, s, bright=1.0):
    """Petite cloche de verre : partiels un peu faux, qui s'éteignent d'autant plus vite qu'ils sont hauts."""
    t = T(s); o = np.zeros_like(t)
    for k, (m, a) in enumerate([(1, 1), (2.01, .45), (3.02, .22 * bright), (4.17, .14 * bright), (5.43, .08 * bright)]): o += a * np.sin(2 * np.pi * f * m * t) * np.exp(-t * (2.2 + 2.6 * k))
    return o * np.minimum(1, t / .004)


def room(x, s=1.6, wet=.28, dark=3800):
    """Une grande salle de pierre."""
    t = T(s); ir = rng.standard_normal(len(t)) * np.exp(-t * 4.2 / s); ir = sosfilt(butter(1, dark / (SR / 2), output="sos"), ir); ir /= np.sqrt((ir ** 2).sum())
    d = np.concatenate([x, np.zeros(len(t))]); w = fftconvolve(d, ir)[:len(d)]; return d + wet * w * (np.abs(x).max() / max(1e-9, np.abs(w).max())) * 1.6


def wind():
    """Le vent dans les crins, en boucle de 6 s : deux souffles qui respirent ; la fin rejoint le début."""
    s = 7.0; t = T(s); a = band(noise(s), 180, 620, 1) * (.7 + .3 * np.sin(2 * np.pi * t / 3)); b = band(noise(s), 900, 2100, 1) * (.35 + .22 * np.sin(2 * np.pi * t / 2 + 1)); x = a + .5 * b
    n = SR; k = np.linspace(0, 1, n); y = x[:6 * SR].copy(); y[:n] = x[:n] * np.sqrt(k) + x[6 * SR:7 * SR] * np.sqrt(1 - k); return y


def rise(): x = sweep(noise(.55), 350, 1500); return x * np.sin(np.linspace(0, np.pi, len(x))) ** 1.4


def spell():
    o = np.zeros(int(SR * 1.7))
    for i, f in enumerate([523.25, 659.26, 783.99, 1046.5, 1318.5]): add(o, bell(f, 1.2) * (.6 + .1 * i), i * .075)
    add(o, sweep(noise(.8), 1800, 7000, .5) * np.hanning(int(SR * .8)) * .10, 0); return room(o, 1.8, .3, 6000)


def fizzle():
    """Une arche qui n'était pas la bonne : une petite bulle qui se dégonfle, sans reproche."""
    t = T(.42); f = 520 * np.exp(-t * 1.6); x = np.sin(2 * np.pi * np.cumsum(f) / SR) * env(len(t), .02, .16) * .6; return x + band(noise(.42), 700, 1800) * env(len(t), .03, .1) * .12


def pages(n=5, s=.75):
    o = np.zeros(int(SR * s))
    for i in range(n):
        d = .07 + .05 * rng.random(); x = band(noise(d), 900 + 500 * rng.random(), 5200) * np.hanning(int(SR * d)) ** .7; add(o, x * (.5 + .5 * rng.random()), i * s / (n + 1.2) + .02 * rng.random())
    return room(o, .6, .12)


def bump():
    t = T(.35); o = np.sin(2 * np.pi * (95 * t + 26 * np.exp(-t * 26))) * np.exp(-t * 15); add(o, pages(3, .3)[:int(SR * .3)] * .8, .02); return room(o, .8, .16)


def shield():
    t = T(1.0); x = sum(np.sin(2 * np.pi * f * t + 2 * np.sin(2 * np.pi * 5 * t)) / (i + 1) for i, f in enumerate([392, 587.3, 784])); return room(x * np.sin(np.linspace(0, np.pi, len(t))) ** 1.5 * .5, 1.4, .3, 5000)


def bird():
    """Les livres qui s'envolent tous ensemble, puis battent des ailes."""
    o = np.zeros(int(SR * 3.6))
    for i in range(46): d = .05 + .06 * rng.random(); add(o, band(noise(d), 800, 5200) * np.hanning(int(SR * d)) * (.15 + .5 * rng.random()), 1.3 * rng.random() ** .7)
    for i in range(5): x = sweep(noise(.34), 240, 700, 1.0) * np.hanning(int(SR * .34)); add(o, x * 1.9, 1.3 + i * .44)
    return room(o, 1.6, .25)


def stairs():
    """Les escaliers qui changent de place : pierre qui roule, puis le « clac » d'une marche qui se pose."""
    s = 2.6; t = T(s); o = band(noise(s), 55, 210) * (.6 + .4 * np.abs(np.sin(2 * np.pi * 7.5 * t))) * np.minimum(1, t / .3) * np.minimum(1, (s - t) / .5) * 1.5
    for i in range(8): u = T(.16); add(o, (np.sin(2 * np.pi * 190 * u) * np.exp(-u * 45) + band(noise(.16), 900, 2600) * np.exp(-u * 90) * .5) * .8, .35 + i * .26)
    return room(o, 2.0, .3, 2600)


def cauldron():
    o = np.zeros(int(SR * 2.4))
    for i in range(26): d = .05 + .07 * rng.random(); u = T(d); f = 170 + 420 * rng.random(); add(o, np.sin(2 * np.pi * (f * u + f * 3.2 * u ** 2)) * np.hanning(len(u)) * (.3 + .5 * rng.random()), 2.0 * rng.random())
    u = T(.7); add(o, np.sin(2 * np.pi * np.cumsum(180 + 420 * (u / .7) ** 1.5) / SR) * np.hanning(len(u)) * .9, 1.3); return room(o, 1.2, .2)


def forest():
    """La forêt s'allume : une vague de clochettes, du grave à l'aigu, et un souffle d'ailes."""
    o = np.zeros(int(SR * 3.4)); g = [293.66, 349.23, 440, 523.25, 587.33, 698.46, 880, 1046.5, 1174.7, 1396.9]
    for i in range(24): add(o, bell(g[min(9, int(i / 24 * 8 + 2.5 * rng.random()))], 1.4, .5) * (.25 + .3 * rng.random()), i * .085)
    for i in range(3): add(o, sweep(noise(.6), 200, 520, 1.0) * np.hanning(int(SR * .6)) * .9, 1.1 + i * .7)
    return room(o, 2.4, .35, 5000)


def whale():
    """Le chant de la baleine des nuages : deux longues notes qui glissent, dans une salle immense."""
    s = 3.4; t = T(s); k = t / s; f = 165 + 95 * np.sin(np.pi * k) ** 2 + 40 * np.sin(2 * np.pi * k * 1.5); p = 2 * np.pi * np.cumsum(f) / SR; x = sum(a * np.sin(m * p + .3 * m * np.sin(2 * np.pi * 4.2 * t)) for m, a in [(1, 1), (2, .5), (3, .22), (4, .10)]); return room(x * np.sin(np.pi * k) ** .8, 2.8, .45, 2200)


def arches():
    """Des arches approchent : trois notes qui se posent, avant que la question soit dite."""
    o = np.zeros(int(SR * 1.1))
    for i, f in enumerate([659.26, 783.99, 987.77]): add(o, bell(f, .9, .4) * .5, i * .11)
    return room(o, 1.6, .3)


SOUNDS = [("wind", wind, .30), ("rise", rise, .32), ("arches", arches, .5), ("spell", spell, .8), ("fizzle", fizzle, .45), ("pages", pages, .6), ("bump", bump, .85), ("shield", shield, .45), ("bird", bird, .8), ("stairs", stairs, .8), ("cauldron", cauldron, .75), ("forest", forest, .7), ("whale", whale, .7)]


def encode(x, path): subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "4", path], input=x.astype(np.float32).tobytes(), check=True)


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(".tmp", "broom_sounds"); os.makedirs(out, exist_ok=True); tape = []; at = 0.0
    for name, make, peak in SOUNDS:
        x = make(); x = x / np.abs(x).max() * peak; k = min(len(x) // 4, int(.03 * SR))
        if name != "wind": x[-k:] *= np.linspace(1, 0, k)
        encode(x, os.path.join(out, "sfx_bv_" + name + ".ogg")); print("%5.1f s  %s (%.1f s)" % (at, name, len(x) / SR)); tape += [x, np.zeros(int(.9 * SR))]; at += len(x) / SR + .9
    encode(np.concatenate(tape), os.path.join(out, "broom_listening.ogg"))
