# -*- coding: utf-8 -*-
"""
Jardinier Zen — bruitages des trois modes (Tranche, Rush, Topiaire), avec leurs variantes.

Tout est synthétisé ici (numpy / scipy), sans aucun échantillon externe : claquements de bois (résonateurs
excités par une impulsion de bruit), froissements de feuilles (grains de bruit), jus (bulles et gouttes),
lames (souffle filtré qui balaie), lames de marimba / carillon / gong pour les récompenses et les fins de partie.
Chaque son existe en plusieurs VARIANTES (graine, hauteur, durée différentes) : le jeu en tire une au hasard,
jamais deux fois la même de suite (voir audio/GardenSfx.kt).

    python scripts/make_garden_sfx.py                -> écrit tous les sons dans app/src/main/res/raw
    python scripts/make_garden_sfx.py --only gz_splat gz_error   -> seulement ces familles
    python scripts/make_garden_sfx.py --out DOSSIER  -> écrit ailleurs (écoute, comparaison)
    python scripts/make_garden_sfx.py --list         -> liste familles / variantes / fichiers

Nom des fichiers : sfx_<clé>.ogg pour la première variante, puis sfx_<clé>_2.ogg, sfx_<clé>_3.ogg…
Les sons accordés suivent la musique du jardin (si bémol : gamme pentatonique si♭ do ré fa sol).
Niveau : sonie pondérée K (filtre BS.1770) mesurée sur la partie active du son, plafond à -1,2 dB.
Dépendances : numpy, scipy, soundfile, et ffmpeg dans le PATH (encodage Vorbis).
"""
import argparse
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy import signal
from scipy.ndimage import maximum_filter1d, minimum_filter1d, uniform_filter1d

SR = 44100
CEILING = 10 ** (-1.2 / 20)      # plafond du limiteur (marge pour l'encodage Vorbis)

# gamme de la musique du jardin (si bémol pentatonique majeur)
BB3, C4, D4, F4, G4 = 233.08, 261.63, 293.66, 349.23, 392.00
BB4, C5, D5, F5, G5 = 466.16, 523.25, 587.33, 698.46, 783.99
BB5, C6, D6, F6, G6 = 932.33, 1046.50, 1174.66, 1396.91, 1567.98
BB6, C7, D7 = 1864.66, 2093.00, 2349.32
SCALE = [BB4, C5, D5, F5, G5, BB5, C6, D6, F6, G6, BB6, C7, D7]


# ----------------------------------------------------------------------------- briques de synthèse
def n_of(sec):
    return int(round(sec * SR))


def tt(sec):
    return np.arange(n_of(sec)) / SR


def rng(seed):
    return np.random.default_rng(seed)


def noise(sec, seed):
    return rng(seed).standard_normal(n_of(sec))


def sine(freq, phase0=0.0):
    """Sinus de fréquence variable (tableau de fréquences par échantillon)."""
    return np.sin(2 * np.pi * (np.cumsum(np.asarray(freq, dtype=np.float64)) / SR + phase0))


def glide(f0, f1, sec, curve=1.0):
    k = np.linspace(0.0, 1.0, n_of(sec)) ** curve
    return f0 * (f1 / f0) ** k


def saw(freq, phase0=0.0):
    """Dent de scie anti-repliement (polyBLEP)."""
    dt = np.asarray(freq, dtype=np.float64) / SR
    ph = (np.cumsum(dt) + phase0) % 1.0
    y = 2.0 * ph - 1.0
    m = ph < dt
    x = ph[m] / dt[m]
    y[m] -= x + x - x * x - 1.0
    m = ph > 1.0 - dt
    x = (ph[m] - 1.0) / dt[m]
    y[m] -= x * x + x + x + 1.0
    return y


def lowpass(x, f, order=2):
    return signal.sosfilt(signal.butter(order, f, "lowpass", fs=SR, output="sos"), x)


def highpass(x, f, order=2):
    return signal.sosfilt(signal.butter(order, f, "highpass", fs=SR, output="sos"), x)


def band(x, lo, hi, order=2):
    return signal.sosfilt(signal.butter(order, [lo, hi], "bandpass", fs=SR, output="sos"), x)


def reson(x, f, q):
    """Résonateur (passe-bande RBJ, gain 1 au sommet)."""
    w = 2 * np.pi * min(f, SR * 0.45) / SR
    al = np.sin(w) / (2 * q)
    b = np.array([al, 0.0, -al])
    a = np.array([1 + al, -2 * np.cos(w), 1 - al])
    return signal.lfilter(b / a[0], a / a[0], x)


def svf(x, cutoff, q=1.0, mode="bp"):
    """Filtre d'état à fréquence variable (pas par pas) : passe-bande ou passe-bas."""
    g = np.tan(np.pi * np.clip(cutoff, 30.0, SR * 0.45) / SR)
    k = 1.0 / q
    y = np.empty(len(x))
    ic1 = ic2 = 0.0
    bp = mode == "bp"
    for i in range(len(x)):
        gi = g[i]
        a1 = 1.0 / (1.0 + gi * (gi + k))
        a2 = gi * a1
        a3 = gi * a2
        v3 = x[i] - ic2
        v1 = a1 * ic1 + a2 * v3
        v2 = ic2 + a2 * ic1 + a3 * v3
        ic1 = 2.0 * v1 - ic1
        ic2 = 2.0 * v2 - ic2
        y[i] = v1 if bp else v2
    return y


def hump(sec, peak=0.4, sharp=1.0):
    """Enveloppe en cloche : monte jusqu'à [peak] (fraction de la durée) puis redescend, sans clic."""
    n = n_of(sec)
    k = np.linspace(0.0, 1.0, n)
    up = np.clip(k / max(peak, 1e-3), 0, 1)
    dn = np.clip((1.0 - k) / max(1.0 - peak, 1e-3), 0, 1)
    return (np.sin(0.5 * np.pi * up) ** 2 * np.sin(0.5 * np.pi * dn) ** 2) ** sharp


def pluck(sec, tau, attack=0.0008):
    """Enveloppe percussive : attaque très courte puis extinction exponentielle."""
    t = tt(sec)
    return np.minimum(1.0, t / attack) * np.exp(-t / tau)


def unit(x):
    return x / (np.max(np.abs(x)) + 1e-12)


def drive(x, amount):
    """Saturation douce (tanh) calculée à 4 fois la fréquence d'échantillonnage : donne du corps à un son très bref
    (la pointe d'attaque s'arrondit, le reste remonte) sans repliement « sale »."""
    up = signal.resample_poly(unit(x), 4, 1)
    return signal.resample_poly(np.tanh(up * amount) / np.tanh(amount), 1, 4)[:len(x)]


class Buf:
    """Bande mono sur laquelle on pose les couches à leur instant."""

    def __init__(self, sec):
        self.x = np.zeros(n_of(sec))

    def add(self, y, t=0.0, gain=1.0):
        a = n_of(t)
        m = min(len(y), len(self.x) - a)
        if m > 0:
            self.x[a:a + m] += gain * y[:m]
        return self


# ----------------------------------------------------------------------------- matières
def crack(seed, freqs, taus, gains, sec=None, burst=0.0025):
    """Corps frappé : une impulsion de bruit excite des résonateurs (fréquence, durée, niveau)."""
    sec = sec or max(taus) * 7 + 0.02
    exc = np.zeros(n_of(sec))
    b = n_of(burst)
    exc[:b] = rng(seed).standard_normal(b) * np.hanning(b + 2)[1:-1]
    y = np.zeros(len(exc))
    for f, tau, g in zip(freqs, taus, gains):
        y += g * unit(reson(exc, f, max(0.7, np.pi * f * tau)))
    return y


def snap_click(seed, sec=0.005, hp=3000.0):
    """Tranchant : très court éclat de bruit aigu."""
    n = n_of(sec)
    return highpass(rng(seed).standard_normal(n), hp) * np.hanning(n + 2)[1:-1]


def thump(f0, f1, sec, tau):
    """Coup sourd : sinus qui tombe de f0 à f1."""
    t = tt(sec)
    f = f1 + (f0 - f1) * np.exp(-t / (tau * 0.4))
    return sine(f) * np.exp(-t / tau) * np.minimum(1.0, t / 0.002) * np.clip((sec - t) / 0.01, 0, 1)


def whoosh(sec, f0, fpk, f1, seed, q=1.3, peak=0.45, sharp=1.0):
    """Souffle d'un geste : bruit filtré dont la couleur passe de f0 à fpk puis f1, dans une cloche."""
    n = n_of(sec)
    k = np.linspace(0.0, 1.0, n)
    up = k < peak
    fc = np.where(up, f0 * (fpk / f0) ** (k / max(peak, 1e-3)), fpk * (f1 / fpk) ** ((k - peak) / max(1 - peak, 1e-3)))
    return unit(svf(rng(seed).standard_normal(n), fc, q)) * hump(sec, peak, sharp)


def rustle(sec, seed, lo=2200.0, hi=8500.0, density=120.0, early=1.6):
    """Froissement de feuilles : grains de bruit courts, serrés au début puis de plus en plus rares."""
    r = rng(seed)
    n = n_of(sec)
    x = np.zeros(n)
    for _ in range(max(3, int(density * sec))):
        p = int(r.random() ** early * (n - 8))
        g = min(n_of(r.uniform(0.003, 0.018)), n - p)
        if g < 6:
            continue
        x[p:p + g] += r.standard_normal(g) * np.hanning(g) * r.uniform(0.3, 1.0)
    return unit(band(x, lo, hi)) * np.exp(-tt(sec) / (sec * 0.42))


def drops(sec, seed, count, f_lo, f_hi, late=False):
    """Bulles / gouttes : petits sifflements qui montent, répartis au hasard."""
    r = rng(seed)
    n = n_of(sec)
    x = np.zeros(n)
    for _ in range(count):
        d = r.uniform(0.008, 0.026)
        m = n_of(d)
        p = int((r.random() ** (0.7 if late else 1.5)) * max(1, n - m - 1))
        f0 = r.uniform(f_lo, f_hi)
        y = sine(glide(f0, f0 * r.uniform(1.5, 2.3), d, 0.7)) * np.hanning(m) ** 0.7 * np.exp(-np.arange(m) / (m * 0.6))
        x[p:p + m] += y[:max(0, min(m, n - p))] * r.uniform(0.4, 1.0)
    return unit(x)


def mallet(f, sec, hard=0.5, seed=0, bend=0.0):
    """Lame de marimba / bois frappé par une mailloche (fondamentale + partiels 4 et 10 qui s'éteignent vite)."""
    t = tt(sec)
    ph = 2 * np.pi * np.cumsum(f * (1.0 + bend * (1.0 - np.exp(-t / 0.06)))) / SR
    y = np.sin(ph) * np.exp(-t / (sec * 0.26))
    y += 0.42 * np.sin(2.0 * ph) * np.exp(-t / (sec * 0.18))          # octave : reste audible sur un petit haut-parleur
    y += (0.20 + 0.25 * hard) * np.sin(3.98 * ph) * np.exp(-t / (sec * 0.07))
    y += 0.10 * hard * np.sin(9.7 * ph) * np.exp(-t / (sec * 0.03))
    y *= np.minimum(1.0, t / 0.0015)
    c = lowpass(rng(seed).standard_normal(n_of(0.010)), 1500.0 + 4000.0 * hard) * np.exp(-tt(0.010) / 0.003)
    y[:len(c)] += (0.25 + 0.3 * hard) * unit(c)
    return y * np.clip((sec - t) / 0.02, 0, 1)


def glock(f, sec, bright=1.0):
    """Carillon / glockenspiel : partiels d'une barre de métal (1 ; 2,76 ; 5,40 ; 8,93)."""
    t = tt(sec)
    y = np.sin(2 * np.pi * f * t) * np.exp(-t / (sec * 0.30))
    y += 0.42 * bright * np.sin(2 * np.pi * 2.76 * f * t) * np.exp(-t / (sec * 0.16))
    if 5.40 * f < SR * 0.45:
        y += 0.20 * bright * np.sin(2 * np.pi * 5.40 * f * t) * np.exp(-t / (sec * 0.08))
    if 8.93 * f < SR * 0.45:
        y += 0.08 * bright * np.sin(2 * np.pi * 8.93 * f * t) * np.exp(-t / (sec * 0.04))
    return y * np.minimum(1.0, t / 0.001) * np.clip((sec - t) / 0.03, 0, 1)


def gong(f, sec, seed):
    """Bol / gong de jardin zen : partiels inharmoniques en paires légèrement désaccordées (battements lents)."""
    r = rng(seed)
    t = tt(sec)
    y = np.zeros(len(t))
    for ratio, amp, dec in ((1.0, 1.0, 0.55), (1.48, 0.6, 0.45), (2.03, 0.85, 0.38), (2.71, 0.65, 0.30),
                            (3.44, 0.5, 0.22), (4.29, 0.34, 0.16), (5.6, 0.2, 0.10)):
        for det in (1.0, 1.0 + r.uniform(0.002, 0.006)):
            y += 0.5 * amp * np.sin(2 * np.pi * f * ratio * det * t + r.uniform(0, 6.28)) * np.exp(-t / (sec * dec))
    att = lowpass(rng(seed + 1).standard_normal(n_of(0.03)), 900.0) * np.exp(-tt(0.03) / 0.008)
    y[:len(att)] += 0.5 * unit(att)
    return y * np.minimum(1.0, t / 0.004) * np.clip((sec - t) / 0.08, 0, 1) ** 2


def shimmer(sec, seed, lo=6500.0, rate=27.0):
    """Scintillement : souffle très aigu qui tremble."""
    t = tt(sec)
    return unit(highpass(noise(sec, seed), lo, 4)) * (0.6 + 0.4 * np.sin(2 * np.pi * rate * t)) * np.exp(-t / (sec * 0.3)) \
        * np.minimum(1.0, t / 0.01)


def room(x, rt60, wet, seed, tail=None, lo=300.0, hi=5200.0):
    """Petit espace (jardin, cour) : queue de réverbération courte ajoutée derrière le son direct."""
    n_ir = n_of(rt60 * 1.2)
    t = np.arange(n_ir) / SR
    ir = rng(seed + 7919).standard_normal(n_ir) * 10 ** (-3.0 * t / rt60) * np.minimum(1.0, t / 0.003)
    ir = band(ir, lo, hi)
    ir = np.concatenate([np.zeros(n_of(0.008)), ir])
    ir /= np.sqrt(np.sum(ir ** 2))
    n = len(x) + n_of(rt60 * 0.8 if tail is None else tail)
    out = np.zeros(n)
    out[:len(x)] = x
    return out + wet * signal.fftconvolve(x, ir, mode="full")[:n]


# ----------------------------------------------------------------------------- niveau
def kweight(x):
    """Pré-filtre de sonie BS.1770 (plateau aigu + passe-haut), recalculé pour 44,1 kHz."""
    f0, g, q = 1681.974450955533, 3.999843853973347, 0.7071752369554196
    k = np.tan(np.pi * f0 / SR)
    vh = 10 ** (g / 20)
    vb = vh ** 0.4996667741545416
    a0 = 1 + k / q + k * k
    y = signal.lfilter([(vh + vb * k / q + k * k) / a0, 2 * (k * k - vh) / a0, (vh - vb * k / q + k * k) / a0],
                       [1.0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0], x)
    f0, q = 38.13547087602444, 0.5003270373238773
    k = np.tan(np.pi * f0 / SR)
    a0 = 1 + k / q + k * k
    return signal.lfilter([1.0, -2.0, 1.0], [1.0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0], y)


def loud(x):
    """Sonie de la partie ACTIVE du son (blocs de 50 ms à moins de 20 dB du plus fort) : marche aussi pour un son de 0,1 s."""
    y = kweight(x) ** 2
    w = n_of(0.05)
    b = np.array([y[i:i + w].mean() for i in range(0, max(1, len(y) - w + 1), w // 2)])
    return -0.691 + 10 * np.log10(b[b >= b.max() * 0.01].mean() + 1e-12)


def limiter(x, ceiling=CEILING, look=0.002):
    """Limiteur à anticipation : gain lissé, jamais au-dessus du plafond."""
    win = max(3, n_of(look) | 1)
    pk = maximum_filter1d(np.abs(x), size=win)
    g = np.minimum(1.0, ceiling / np.maximum(pk, 1e-9))
    g = uniform_filter1d(minimum_filter1d(g, size=win), size=win)
    rel = n_of(0.030) | 1
    g = np.minimum(g, uniform_filter1d(minimum_filter1d(g, size=rel), size=rel))
    return x * g


def finish(x, target, fade_out=0.03, fade_in=0.0005, loop=False):
    """Coupe le silence de fin, fondus (aucun clic), mise au niveau, limiteur."""
    x = np.asarray(x, dtype=np.float64)
    x = x - np.mean(x) if loop else highpass(x, 60.0)
    if not loop:
        env = maximum_filter1d(np.abs(x), size=n_of(0.01) | 1)
        live = np.nonzero(env > env.max() * 10 ** (-52 / 20))[0]
        x = x[:min(len(x), live[-1] + n_of(0.01))]
        fi, fo = max(2, n_of(fade_in)), min(len(x) // 2, n_of(fade_out))
        x[:fi] *= np.linspace(0.0, 1.0, fi)
        x[-fo:] *= np.linspace(1.0, 0.0, fo) ** 2
    for _ in range(3):
        x = x * 10 ** ((target - loud(x)) / 20.0)
        if loop:
            pk = np.max(np.abs(x))
            if pk > CEILING:           # une boucle ne passe pas dans le limiteur (il casserait le raccord)
                x *= CEILING / pk
                break
        else:
            x = limiter(x)
    return x


# ----------------------------------------------------------------------------- Tranche : gestes et coupes
def swish(v):
    """Lame qui fend l'air (début d'un geste de Tranche)."""
    s = 1100 + v
    sec, f0, fpk, f1, q = [(0.16, 800, 3800, 1500, 2.6), (0.20, 600, 3000, 1000, 2.3), (0.24, 1000, 4400, 1300, 2.9),
                           (0.28, 500, 2600, 800, 2.1), (0.19, 1200, 5000, 2000, 3.2)][v]
    out = Buf(sec + 0.02)
    out.add(whoosh(sec, f0, fpk, f1, s, q, peak=0.42), 0.0, 1.0)
    out.add(unit(highpass(noise(sec, s + 1), 5000, 4)) * hump(sec, 0.5, 1.6), 0.0, 0.22)      # air
    if v in (0, 2, 4):                                                                          # fil de la lame
        ring = sum(np.sin(2 * np.pi * f * tt(0.09)) for f in (5200.0 + 300 * v, 6900.0 + 200 * v))
        out.add(ring * hump(0.09, 0.3, 1.0), sec * 0.35, 0.05)
    return room(out.x, 0.18, 0.06, s)


def launch(v):
    """Objet lancé depuis le bas de l'écran : petit « fwoup » grave et doux."""
    s = 1200 + v
    sec, f0, fpk, f1 = [(0.20, 190, 620, 380), (0.24, 160, 520, 300), (0.18, 230, 760, 460), (0.22, 200, 680, 340)][v]
    out = Buf(sec + 0.02)
    out.add(lowpass(whoosh(sec, f0, fpk, f1, s, 1.0, peak=0.32), 2400.0), 0.0, 1.0)
    out.add(sine(glide(f0 * 0.9, fpk * 0.6, sec, 0.6)) * hump(sec, 0.25, 1.3), 0.0, 0.18)
    return room(out.x, 0.15, 0.05, s)


def chop(v):
    """Tranche : branche feuillue coupée net — bois vert qui claque, feuilles qui suivent."""
    s = 1300 + v
    r = rng(s)
    f = [0.92, 1.08, 0.84, 1.18, 1.0][v]
    out = Buf(0.34)
    d = r.uniform(0.93, 1.07, 4)
    out.add(crack(s, (620 * f, 1380 * f, 2450 * f, 3900 * f, 830 * f * d[0], 1730 * f * d[1], 3100 * f * d[2], 510 * f * d[3]),
                  (0.022, 0.016, 0.011, 0.008, 0.014, 0.011, 0.008, 0.018), (1.0, 0.8, 0.6, 0.35, 0.7, 0.6, 0.4, 0.6)), 0.0, 1.0)
    out.add(band(noise(0.045, s + 6), 450, 5200) * pluck(0.045, 0.009), 0.0, 0.75)                 # fibres qui se déchirent
    out.add(thump(250 * f, 125, 0.07, 0.018), 0.0, 0.5)
    out.add(snap_click(s + 1), 0.0, 0.6)
    if v % 2:                                                    # fibres qui lâchent un instant après
        out.add(crack(s + 5, (900 * f, 2100 * f), (0.012, 0.007), (1.0, 0.6)), r.uniform(0.030, 0.050), 0.32)
    out.add(rustle(0.26, s + 2, 2200, 8500, density=150 + 25 * v), 0.012, 0.5)
    return room(drive(out.x, 2.0), 0.20, 0.09, s)


def splat(v):
    """Fruit tranché : la peau cède, la chair gicle, des gouttes retombent."""
    s = 1400 + v
    r = rng(s)
    f = [1.0, 0.86, 1.15, 0.94, 1.24][v]
    out = Buf(0.44)
    out.add(thump(270 * f, 110, 0.10, 0.030), 0.0, 0.85)                                         # corps du fruit
    out.add(crack(s, (480 * f, 930 * f), (0.020, 0.012), (1.0, 0.6)), 0.0, 0.5)                  # peau
    w = whoosh(0.17, 2700 * f, 1500 * f, 460, s + 1, q=2.3, peak=0.12)
    out.add(w * (1.0 + 0.6 * np.sin(2 * np.pi * r.uniform(38, 56) * tt(0.17) + r.uniform(0, 6))), 0.004, 0.8)   # chair mouillée
    out.add(drops(0.15, s + 2, 7 + v % 3, 480, 1400), 0.008, 0.6)                                # bulles de jus
    out.add(drops(0.26, s + 3, 5 + v % 2, 1600, 3300, late=True), 0.09, 0.26)                    # gouttelettes
    out.add(snap_click(s + 4, 0.004, 2500), 0.0, 0.35)
    return room(lowpass(out.x, 9500.0), 0.20, 0.08, s)


def bamboo(v):
    """Bambou fendu : « toc » creux et accordé, puis l'éclat de la fente."""
    s = 1500 + v
    f = [G4, BB4, C5, D5][v]
    out = Buf(0.40)
    out.add(crack(s, (f, f * 2.76, f * 5.40, f * 8.93), (0.060, 0.038, 0.020, 0.010), (1.0, 0.85, 0.65, 0.40)), 0.0, 1.0)
    out.add(snap_click(s + 1, 0.006, 1800), 0.0, 0.9)
    out.add(lowpass(noise(0.03, s + 6), 5000.0) * pluck(0.03, 0.006), 0.0, 0.5)                       # fibres qui éclatent
    out.add(crack(s + 2, (f * 1.5, f * 4.1, f * 7.3), (0.030, 0.014, 0.008), (1.0, 0.7, 0.5)), 0.026 + 0.010 * (v % 2), 0.6)
    out.add(thump(f * 0.5, f * 0.3, 0.06, 0.020), 0.0, 0.3)
    out.add(rustle(0.12, s + 3, 3000, 8000, density=60), 0.03, 0.12)
    return room(out.x, 0.24, 0.10, s)


def snip(v):
    """Cisaille (Rush, Topiaire) : les lames glissent puis claquent, quelques feuilles tombent."""
    s = 1600 + v
    f = [1.0, 1.12, 0.9, 1.05][v]
    g = 0.040 + 0.006 * v
    out = Buf(0.32)
    out.add(whoosh(g + 0.008, 3200, 6800 * f, 8200, s, q=1.6, peak=0.8), 0.0, 0.33)             # glissement des lames
    out.add(crack(s + 1, (2900 * f, 4350 * f, 6200 * f, 1450 * f, 780 * f), (0.034, 0.027, 0.017, 0.016, 0.014), (0.8, 0.55, 0.35, 0.9, 0.6)), g, 1.0)
    out.add(snap_click(s + 2, 0.004, 4000), g, 0.6)
    out.add(thump(330, 180, 0.05, 0.014), g, 0.5)
    out.add(rustle(0.22, s + 3, 2500, 9000, density=120 + 20 * v), g + 0.010, 0.42)
    return room(drive(out.x, 1.8), 0.20, 0.08, s)


def zap(v):
    """Outil électrique : court grésillement d'arc puis la coupe."""
    s = 1700 + v
    r = rng(s)
    sec = [0.12, 0.10, 0.14][v]
    t = tt(sec)
    f0 = [104.0, 118.0, 96.0][v]
    buzz = saw(np.full(len(t), f0)) + 0.6 * saw(np.full(len(t), f0 * 2.01))
    gate = np.repeat((r.random(len(t) // 160 + 1) > 0.3).astype(float), 160)[:len(t)]
    gate = uniform_filter1d(gate, size=40)
    arc = band(buzz, 350, 5200) * (0.35 + 0.65 * gate) * hump(sec, 0.25, 0.7)
    spark = highpass((r.random(len(t)) > 0.985) * r.standard_normal(len(t)), 3000) * hump(sec, 0.3, 0.6)
    out = Buf(sec + 0.22)
    out.add(unit(arc), 0.0, 0.8)
    out.add(unit(spark), 0.0, 0.5)
    out.add(crack(s + 1, (1500, 3100, 5000), (0.020, 0.014, 0.008), (1.0, 0.7, 0.4)), sec * 0.75, 0.75)
    out.add(rustle(0.18, s + 2, 2500, 9000, density=110), sec * 0.8, 0.35)
    return room(out.x, 0.18, 0.07, s)


def chew(v):
    """Branche trop épaisse : la lame mord le bois sans le trancher (râpe + grincement)."""
    s = 1800 + v
    r = rng(s)
    sec = [0.16, 0.19, 0.14, 0.21][v]
    t = tt(sec)
    teeth = [74.0, 88.0, 96.0, 68.0][v]
    am = 0.25 + 0.75 * ((t * teeth) % 1.0) ** 2                                 # dents de la lame
    rasp = band(r.standard_normal(len(t)), 650 + 120 * v, 2600 + 200 * v) * am * hump(sec, 0.35, 0.8)
    creak = reson(saw(glide(170 + 12 * v, 235 + 14 * v, sec)), 900 + 90 * v, 5.0) * hump(sec, 0.5, 1.2)
    out = Buf(sec + 0.04)
    out.add(unit(rasp), 0.0, 1.0)
    out.add(unit(creak), 0.0, 0.3)
    out.add(crack(s + 1, (700, 1600), (0.012, 0.007), (1.0, 0.6)), 0.0, 0.3)
    return room(out.x, 0.16, 0.06, s)


# ----------------------------------------------------------------------------- récompenses
def combo(v):
    """Combo d'un seul geste (3 à 8 coupes) : montée de marimba de plus en plus longue et haute, carillon à l'arrivée."""
    hits = v + 3
    s = 2000 + v
    k0 = min(v, 4)
    notes = SCALE[k0:k0 + hits]
    step = 0.058 - 0.003 * v
    out = Buf(step * hits + 0.75)
    for i, f in enumerate(notes):
        out.add(mallet(f, 0.26, hard=0.55, seed=s + i), i * step, 0.55 + 0.45 * i / (hits - 1))
    top = notes[-1]
    t_end = (hits - 1) * step
    out.add(glock(top, 0.55 + 0.04 * v), t_end, 0.55)
    out.add(glock(top * 2.0 if top < 1600 else top * 1.5, 0.40), t_end + 0.012, 0.22 + 0.03 * v)
    out.add(shimmer(0.30 + 0.03 * v, s + 50), t_end, 0.05 + 0.012 * v)
    return room(out.x, 0.45, 0.14, s)


def slowmo(v):
    """Ralenti du combo : le temps s'étire (souffle et note qui plongent)."""
    s = 2100 + v
    sec = [0.55, 0.62][v]
    out = Buf(sec + 0.02)
    out.add(unit(svf(noise(sec, s), glide(3200 - 500 * v, 300, sec, 0.7), 2.4)) * hump(sec, 0.16, 1.0), 0.0, 1.0)
    dive = sine(glide(BB4 * (1.0 if v == 0 else 0.75), BB3 * 0.56, sec, 0.8) * (1.0 + 0.012 * np.sin(2 * np.pi * 7 * tt(sec))))
    out.add(dive * hump(sec, 0.12, 1.2), 0.0, 0.30)
    return room(out.x, 0.35, 0.12, s)


def gold(v):
    """Pousse / objet doré : arpège de carillon très vif, scintillement."""
    s = 2200 + v
    notes = [(D5, G5, BB5, D6), (C5, F5, BB5, C6), (F5, BB5, D6, F6)][v]
    out = Buf(0.75)
    for i, f in enumerate(notes):
        out.add(glock(f, 0.42 if i < 3 else 0.6, bright=1.0), i * 0.034, 0.55 + 0.15 * i)
        out.add(glock(f * 2.0, 0.25, bright=0.6), i * 0.034 + 0.006, 0.16)
    out.add(crack(s, (3150, 3420, 5200), (0.060, 0.050, 0.030), (1.0, 0.9, 0.5)), 0.0, 0.22)      # « ching » de pièce
    out.add(shimmer(0.42, s + 1), 0.02, 0.09)
    return room(out.x, 0.40, 0.14, s)


def tchak(v):
    """Hache du Titan : élan, impact lourd, éclats de bois, fer qui sonne."""
    s = 2300 + v
    r = rng(s)
    f = [1.0, 0.9, 1.1][v]
    t0 = 0.07
    out = Buf(0.80)
    out.add(whoosh(0.10, 500, 1900, 800, s, 1.2, peak=0.7), 0.0, 0.30)                              # élan
    out.add(thump(190 * f, 70, 0.26, 0.060), t0, 0.55)
    out.add(crack(s + 1, (210 * f, 430 * f, 790 * f, 1500 * f), (0.060, 0.042, 0.026, 0.014), (0.8, 1.0, 0.9, 0.6)), t0, 1.0)
    out.add(lowpass(noise(0.05, s + 2), 6000.0) * pluck(0.05, 0.010), t0, 0.6)
    out.add(crack(s + 3, (1180 * f, 2930 * f, 4100 * f, 5650 * f), (0.120, 0.090, 0.060, 0.040), (0.35, 0.30, 0.20, 0.10)), t0, 0.5)
    for i in range(6 + v):                                                                           # éclats qui retombent
        out.add(crack(s + 10 + i, (r.uniform(800, 2300), r.uniform(2500, 4200)), (0.010, 0.006), (1.0, 0.5)),
                t0 + r.uniform(0.05, 0.42), 0.30 * (1.0 - i / 9.0))
    out.add(rustle(0.4, s + 4, 1800, 7000, density=90), t0 + 0.02, 0.25)
    return room(out.x, 0.45, 0.17, s, lo=180.0)


def nuke(v):
    """Tronçonneuse nucléaire : le laser se charge, part, et tout l'écran saute."""
    s = 2400 + v
    ch = [0.20, 0.24][v]
    out = Buf(1.35)
    c = saw(glide(170, 1900 + 300 * v, ch, 1.4)) + saw(glide(171.5, 1915 + 300 * v, ch, 1.4), 0.3)
    out.add(unit(svf(c, glide(500, 6000, ch), 1.2, "lp")) * np.linspace(0.05, 1.0, n_of(ch)) ** 1.5, 0.0, 0.42)
    bs = 0.34
    tb = tt(bs)
    vib = 1.0 + 0.012 * np.sin(2 * np.pi * 31 * tb)
    beam = saw(BB4 * 2 * vib) + saw(BB4 * 2.007 * vib, 0.4) + 0.6 * saw(BB4 * 3 * vib, 0.2)
    out.add(unit(band(beam, 900, 5200)) * hump(bs, 0.06, 0.8), ch, 0.42)
    out.add(unit(highpass(noise(bs, s + 1), 4500)) * hump(bs, 0.1, 1.0), ch, 0.10)
    out.add(thump(170, 55, 0.5, 0.12), ch + 0.02, 0.5)
    out.add(crack(s + 2, (160, 330, 610, 1150), (0.11, 0.08, 0.05, 0.03), (0.7, 1.0, 0.9, 0.6)), ch + 0.02, 1.0)
    wash = svf(noise(0.8, s + 3), glide(6000, 380, 0.8, 0.5), 0.8, "lp") * pluck(0.8, 0.22, 0.004)
    out.add(unit(wash), ch + 0.02, 0.8)
    out.add(drops(0.45, s + 4, 9, 1800, 4200, late=True), ch + 0.30, 0.12)                           # étincelles qui retombent
    return room(out.x, 0.70, 0.22, s, lo=160.0)


# ----------------------------------------------------------------------------- erreurs (gentilles)
def uhoh(v):
    """Le « non » du jardin : deux notes de bois qui descendent (« oh-oh »), rondes, jamais un buzzer."""
    s = 2500 + v
    hi, lo, gap = [(BB4, G4, 0.150), (F5, D5, 0.140), (D5, BB4, 0.160)][v]
    out = Buf(0.50)
    out.add(mallet(hi, 0.20, hard=0.40, seed=s), 0.0, 0.85)
    out.add(mallet(lo, 0.30, hard=0.35, seed=s + 1, bend=-0.035), gap, 1.0)
    t2 = tt(0.22)                                                                                    # rebond caoutchouc sous la 2e note
    out.add(sine(lo * 0.5 * (1.0 - 0.18 * (1.0 - np.exp(-t2 / 0.07)))) * pluck(0.22, 0.07, 0.004), gap, 0.30)
    out.add(rustle(0.16, s + 2, 2000, 6500, density=60), 0.0, 0.07)
    return room(lowpass(out.x, 7000.0), 0.25, 0.10, s)


def sting(v):
    """Piqûre d'abeille : un bzz qui fonce, puis un « aïe » élastique qui retombe."""
    s = 2600 + v
    f = [1.0, 1.1, 0.92][v]
    bz = 0.13
    tb = tt(bz)
    wing = saw(glide(205 * f, 300 * f, bz)) * (0.55 + 0.45 * np.sin(2 * np.pi * 31 * tb))
    out = Buf(0.52)
    out.add(unit(band(wing, 380, 3200)) * hump(bz, 0.6, 0.8), 0.0, 0.6)
    out.add(glock(2350 * f, 0.07, bright=0.6), bz - 0.01, 0.35)                                      # la piqûre
    bo = 0.26
    t2 = tt(bo)
    fr = glide(660 * f, 300 * f, bo, 0.8) * (1.0 + 0.04 * np.sin(2 * np.pi * 17 * t2))
    ph = 2 * np.pi * np.cumsum(fr) / SR
    boing = (np.sin(ph) + 0.35 * np.sin(2 * ph) + 0.15 * np.sin(3 * ph)) * pluck(bo, 0.095, 0.005)
    out.add(boing, bz, 0.9)
    return room(lowpass(out.x, 7500.0), 0.22, 0.09, s)


def nest(v):
    """Nid de guêpes coupé : papier qui craque, coup creux, essaim furieux qui s'envole."""
    s = 2700 + v
    r = rng(s)
    out = Buf(0.66)
    out.add(rustle(0.13, s, 700, 3600, density=280, early=1.1), 0.0, 0.8)
    out.add(crack(s + 1, (235, 520, 1040), (0.050, 0.030, 0.015), (1.0, 0.7, 0.4)), 0.0, 0.8)
    sw = 0.56
    t = tt(sw)
    swarm = np.zeros(len(t))
    for i in range(5):
        f0 = r.uniform(170, 265)
        swarm += saw(glide(f0, f0 * r.uniform(1.10, 1.30), sw), r.random()) * (0.5 + 0.5 * np.sin(2 * np.pi * r.uniform(19, 36) * t + r.uniform(0, 6)))
    out.add(unit(band(swarm, 320, 2800)) * hump(sw, 0.22, 0.9), 0.04, 0.6)
    t2 = tt(0.22)
    out.add(sine(300 * (1.0 - 0.4 * (1.0 - np.exp(-t2 / 0.08)))) * pluck(0.22, 0.07, 0.004), 0.02, 0.4)   # « bwomp »
    return room(lowpass(out.x, 7000.0), 0.25, 0.10, s)


def miss(v):
    """Rush : une pousse a fané (raté) — petite glissade vers le bas et feuille sèche."""
    s = 2800 + v
    f, sec = [(1.0, 0.22), (1.12, 0.20), (0.9, 0.25)][v]
    t = tt(sec)
    ph = 2 * np.pi * np.cumsum(glide(900 * f, 430 * f, sec, 0.8)) / SR
    out = Buf(sec + 0.16)
    out.add((np.sin(ph) + 0.2 * np.sin(2 * ph)) * hump(sec, 0.15, 1.0), 0.0, 0.7)
    out.add(rustle(0.26, s, 1500, 6000, density=90, early=1.2), 0.04, 0.55)
    return room(lowpass(out.x, 6000.0), 0.22, 0.10, s)


def thud():
    """Chute sur la terre : coup mat et un peu de poussière."""
    s = 2900
    out = Buf(0.30)
    out.add(thump(240, 110, 0.20, 0.045), 0.0, 0.7)
    out.add(crack(s, (290, 540, 980), (0.035, 0.022, 0.012), (1.0, 0.9, 0.5)), 0.0, 1.0)
    out.add(lowpass(noise(0.08, s + 1), 2600.0) * pluck(0.08, 0.02), 0.0, 0.5)
    return room(out.x, 0.20, 0.08, s, lo=150.0)


def leaves():
    """Froissement de feuillage seul (touche « gz_rustle » conservée)."""
    s = 2950
    out = Buf(0.42)
    out.add(rustle(0.40, s, 1800, 8500, density=210, early=1.2), 0.0, 1.0)
    out.add(whoosh(0.22, 500, 1600, 900, s + 1, 1.0, peak=0.3), 0.0, 0.25)
    return room(out.x, 0.20, 0.08, s)


# ----------------------------------------------------------------------------- moments de la partie
def newbush(v):
    """Nouveau buisson (Topiaire) : le feuillage arrive, petit toc de bambou, deux notes qui montent."""
    s = 3000 + v
    a, b = [(F5, BB5), (G5, C6)][v]
    out = Buf(0.62)
    out.add(whoosh(0.24, 550, 2500, 1300, s, 1.1, peak=0.55), 0.0, 0.5)
    out.add(rustle(0.34, s + 1, 2000, 8500, density=200, early=0.9), 0.02, 0.5)
    out.add(crack(s + 2, (C5, C5 * 2.76, C5 * 5.4), (0.06, 0.03, 0.012), (1.0, 0.5, 0.25)), 0.17, 0.5)
    out.add(glock(a, 0.26, 0.7), 0.20, 0.20)
    out.add(glock(b, 0.34, 0.7), 0.27, 0.26)
    return room(out.x, 0.32, 0.12, s)


def done(v):
    """Buisson terminé (Topiaire) : arpège de lames de bois qui monte, carillon et scintillement."""
    s = 3100 + v
    notes = [(BB4, D5, F5, BB5), (C5, F5, G5, C6), (D5, F5, BB5, D6)][v]
    out = Buf(1.15)
    for i, f in enumerate(notes):
        out.add(mallet(f, 0.34, hard=0.5, seed=s + i), i * 0.075, 0.6 + 0.13 * i)
    te = 3 * 0.075
    out.add(glock(notes[-1], 0.75), te, 0.5)
    out.add(glock(notes[-1] * 1.5, 0.5), te + 0.02, 0.2)
    out.add(shimmer(0.45, s + 9), te, 0.07)
    return room(out.x, 0.5, 0.16, s)


def watered(v):
    """Arrosage réussi (Topiaire) : pluie fine de l'arrosoir, puis trois notes claires."""
    s = 3200 + v
    notes = [(F5, BB5, D6), (G5, C6, F6)][v]
    out = Buf(1.10)
    out.add(drops(0.55, s, 46, 1300, 4300), 0.0, 0.55)
    out.add(unit(highpass(noise(0.55, s + 1), 4200)) * hump(0.55, 0.25, 0.9), 0.0, 0.10)
    for i, f in enumerate(notes):
        out.add(glock(f, 0.55, 0.8), 0.16 + i * 0.085, 0.42 + 0.1 * i)
    out.add(shimmer(0.4, s + 2), 0.33, 0.05)
    return room(out.x, 0.5, 0.16, s)


def timeup(v):
    """Temps écoulé : deux coups de bois, puis le gong du jardin."""
    s = 3300 + v
    f = [BB3, C4][v]
    out = Buf(2.1)
    for i, tk in enumerate((0.0, 0.13)):
        out.add(crack(s + i, (980 + 90 * i, 2500, 4100), (0.035, 0.018, 0.009), (1.0, 0.5, 0.25)), tk, 0.55)
    out.add(gong(f, 1.75, s + 5), 0.28, 1.0)
    out.add(glock(f * 4, 0.9, 0.5), 0.285, 0.16)
    return room(out.x, 0.9, 0.22, s, tail=0.25, lo=160.0)


def dead(v):
    """Plus de vies (Tranche) : quatre notes de bois qui redescendent doucement, gong feutré."""
    s = 3400 + v
    notes = [(D5, BB4, G4, F4), (BB4, G4, F4, D4)][v]
    times = (0.0, 0.17, 0.34, 0.56)
    out = Buf(1.9)
    for i, (f, tk) in enumerate(zip(notes, times)):
        last = i == 3
        out.add(mallet(f, 0.6 if last else 0.3, hard=0.45, seed=s + i, bend=-0.03 if last else 0.0), tk, 1.0 if last else 0.8)
    out.add(gong(notes[-1], 1.25, s + 7), 0.56, 0.36)
    out.add(rustle(0.4, s + 8, 1500, 6000, density=60, early=1.0), 0.56, 0.10)
    return room(lowpass(out.x, 7500.0), 0.7, 0.2, s, lo=160.0)


# ----------------------------------------------------------------------------- interface
def tick():
    """Touche d'interface : petit toc de bloc de bois."""
    s = 3500
    out = Buf(0.09)
    out.add(crack(s, (BB5, BB5 * 2.76, BB5 * 5.4), (0.020, 0.012, 0.006), (1.0, 0.75, 0.45)), 0.0, 1.0)
    out.add(snap_click(s + 1, 0.004, 2000), 0.0, 0.55)
    return room(out.x, 0.12, 0.05, s)


def coin():
    """Pièce gagnée (compteur de fin de Rush, hauteur réglée par le jeu)."""
    s = 3600
    out = Buf(0.42)
    out.add(glock(BB5, 0.10, 1.0), 0.0, 0.7)
    out.add(glock(F6, 0.36, 1.0), 0.055, 1.0)
    out.add(glock(F6 * 2, 0.2, 0.6), 0.058, 0.15)
    out.add(crack(s, (3150, 3420), (0.05, 0.04), (1.0, 0.9)), 0.055, 0.12)
    return room(out.x, 0.30, 0.10, s)


def buy():
    """Achat à l'atelier : pièces qui tombent dans la caisse, puis accord qui monte."""
    s = 3700
    r = rng(s)
    out = Buf(0.85)
    for i in range(5):
        out.add(crack(s + i, (r.uniform(2900, 3500), r.uniform(4600, 5600)), (0.04, 0.025), (1.0, 0.7)), 0.03 * i + r.uniform(0, 0.01), 0.30)
    for i, f in enumerate((BB5, D6, F6, BB6)):
        out.add(glock(f, 0.5, 0.85), 0.16 + 0.05 * i, 0.5 + 0.12 * i)
    out.add(shimmer(0.35, s + 9), 0.3, 0.06)
    return room(out.x, 0.40, 0.14, s)


# ----------------------------------------------------------------------------- moteurs (boucles sans raccord)
def _periodic_noise(n, seed, lo, hi):
    """Bruit filtré dans le domaine fréquentiel : périodique par construction (aucun raccord audible en boucle)."""
    sp = np.fft.rfft(rng(seed).standard_normal(n))
    f = np.fft.rfftfreq(n, 1.0 / SR)
    sp *= 1.0 / (1.0 + (lo / np.maximum(f, 1.0)) ** 4) / (1.0 + (f / hi) ** 4)
    return np.fft.irfft(sp, n)


def _circular(fn, x):
    """Applique un filtre à une boucle : on la répète trois fois et on garde le tour du milieu."""
    n = len(x)
    return fn(np.tile(x, 3))[n:2 * n]


def trimmer():
    """Taille-haie électrique : moteur qui bourdonne, lames qui claquent en va-et-vient (boucle de 1,6 s)."""
    sec = 1.6
    n = n_of(sec)
    t = np.arange(n) / SR
    hum = saw(np.full(n, 100.0)) + 0.5 * saw(np.full(n, 200.0), 0.25)                 # 160 périodes exactes
    hum = _circular(lambda y: band(y, 180, 1500), hum) * (0.85 + 0.15 * np.sin(2 * np.pi * 25.0 * t))
    clack = np.zeros(n)
    r = rng(4100)
    step = n_of(1.0 / 25.0)                                                            # 40 claquements
    for i in range(40):
        p = i * step
        b = min(n_of(0.002), n - p)
        clack[p:p + b] += r.standard_normal(b) * (1.0 if i % 2 == 0 else 0.7)
    clack = _circular(lambda y: 1.0 * reson(y, 1900, 9.0) + 0.7 * reson(y, 3300, 12.0) + 0.5 * reson(y, 620, 5.0), clack)
    air = _periodic_noise(n, 4101, 1200, 5000) * (0.7 + 0.3 * np.sin(2 * np.pi * 50.0 * t))
    return 1.0 * unit(hum) + 0.55 * unit(clack) + 0.12 * unit(air)


def chainsaw():
    """Tronçonneuse : deux-temps qui pétarade, chaîne qui siffle (boucle de 1,6 s)."""
    sec = 1.6
    n = n_of(sec)
    t = np.arange(n) / SR
    f = 75.0 * (1.0 + 0.012 * np.sin(2 * np.pi * 5.0 * t))                             # 120 périodes, 8 ondulations
    ph = np.cumsum(f) / SR
    ph *= round(ph[-1]) / ph[-1]                                                        # nombre entier de tours
    eng = 2.0 * (ph % 1.0) - 1.0
    eng = _circular(lambda y: band(y, 230, 3000), eng) * (0.7 + 0.3 * np.sin(2 * np.pi * 37.5 * t))
    pop = _periodic_noise(n, 4200, 300, 3800) * np.clip(1.0 - ((ph % 1.0) / 0.35), 0, 1) ** 2   # échappement à chaque tour
    chain = _periodic_noise(n, 4201, 3200, 8000) * (0.8 + 0.2 * np.sin(2 * np.pi * 150.0 * t))
    return 1.0 * unit(eng) + 0.8 * unit(pop) + 0.16 * unit(chain)


# ----------------------------------------------------------------------------- catalogue
# clé, nombre de variantes, fonction (v) ou () si une seule, niveau visé (sonie pondérée K de la partie active), boucle
SOUNDS = [
    ("gz_swish", 5, swish, -20.0, False),
    ("gz_launch", 4, launch, -23.0, False),
    ("gz_chop", 5, chop, -17.0, False),
    ("gz_splat", 5, splat, -16.5, False),
    ("gz_bamboo", 4, bamboo, -16.5, False),
    ("gz_snip", 4, snip, -17.5, False),
    ("gz_zap", 3, zap, -18.0, False),
    ("gz_chew", 4, chew, -21.0, False),
    ("gz_combo3", 1, lambda: combo(0), -15.5, False),
    ("gz_combo4", 1, lambda: combo(1), -15.5, False),
    ("gz_combo5", 1, lambda: combo(2), -15.0, False),
    ("gz_combo6", 1, lambda: combo(3), -15.0, False),
    ("gz_combo7", 1, lambda: combo(4), -14.5, False),
    ("gz_combo8", 1, lambda: combo(5), -14.5, False),
    ("gz_slowmo", 2, slowmo, -20.0, False),
    ("gz_gold", 3, gold, -15.5, False),
    ("gz_tchak", 3, tchak, -13.5, False),
    ("gz_nuke", 2, nuke, -13.5, False),
    ("gz_error", 3, uhoh, -16.5, False),
    ("gz_sting", 3, sting, -16.0, False),
    ("gz_nest", 3, nest, -16.5, False),
    ("gz_miss", 3, miss, -22.0, False),
    ("gz_thud", 1, thud, -18.0, False),
    ("gz_rustle", 1, leaves, -22.0, False),
    ("gz_newbush", 2, newbush, -19.0, False),
    ("gz_done", 3, done, -15.5, False),
    ("gz_watered", 2, watered, -16.5, False),
    ("gz_timeup", 2, timeup, -15.5, False),
    ("gz_dead", 2, dead, -16.0, False),
    ("gz_tick", 1, tick, -19.0, False),
    ("gz_coin", 1, coin, -17.0, False),
    ("gz_buy", 1, buy, -16.0, False),
    ("gz_trimmer", 1, trimmer, -25.0, True),
    ("gz_chainsaw", 1, chainsaw, -24.0, True),
]


def file_name(key, v):
    return "sfx_%s.ogg" % key if v == 0 else "sfx_%s_%d.ogg" % (key, v + 1)


def render(key, count, fn, target, loop, v):
    x = fn(v) if count > 1 else fn()
    return finish(x, target, loop=loop, fade_out=0.06 if len(x) > SR else 0.03)


def to_ogg(x, ogg, tmp):
    wav = Path(tmp) / (Path(ogg).stem + ".wav")
    sf.write(wav, x, SR, subtype="PCM_16")
    subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", str(wav), "-c:a", "libvorbis", "-q:a", "5",
                    "-ac", "1", "-ar", str(SR), "-map_metadata", "-1", "-bitexact", str(ogg)], check=True)


def main():
    ap = argparse.ArgumentParser(description="Bruitages du Jardinier Zen (synthèse, variantes)")
    ap.add_argument("--out", default=None, help="dossier de sortie (défaut : app/src/main/res/raw)")
    ap.add_argument("--only", nargs="*", default=None, help="familles à produire (clés gz_…)")
    ap.add_argument("--wav", action="store_true", help="écrit aussi les .wav")
    ap.add_argument("--list", action="store_true", help="liste les familles et leurs fichiers")
    a = ap.parse_args()
    root = Path(__file__).resolve().parent.parent
    out = Path(a.out) if a.out else root / "app" / "src" / "main" / "res" / "raw"
    if a.list:
        for key, count, _, target, loop in SOUNDS:
            print("%-12s %d  %s%s" % (key, count, " ".join(file_name(key, v) for v in range(count)), "  (boucle)" if loop else ""))
        return 0
    out.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        for key, count, fn, target, loop in SOUNDS:
            if a.only and key not in a.only:
                continue
            for v in range(count):
                x = render(key, count, fn, target, loop, v)
                ogg = out / file_name(key, v)
                to_ogg(x, ogg, tmp)
                if a.wav:
                    sf.write(out / (ogg.stem + ".wav"), x, SR, subtype="PCM_16")
                print("%-22s %5.2f s  sonie %6.1f  crête %5.1f dB  %5.1f ko" % (
                    ogg.name, len(x) / SR, loud(x), 20 * np.log10(np.max(np.abs(x)) + 1e-12), ogg.stat().st_size / 1024.0))
    return 0


if __name__ == "__main__":
    sys.exit(main())
