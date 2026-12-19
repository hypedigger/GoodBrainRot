# -*- coding: utf-8 -*-
"""
Vroum Vrouuuuuuum — bruitages (hors voix et hors musiques).

Tout est synthétisé ici, sans aucun échantillon externe, avec les mêmes briques que les alarmes de
Crimson Sky (scripts/make_shmup_alarms.py) : oscillateurs anti-repliement, résonateurs, coups de grave,
bruit filtré, saturation douce, petite pièce stéréo, limiteur, puis mise au niveau.

    python scripts/make_vroum_sfx.py                    -> écrit les sons dans app/src/main/res/raw
    python scripts/make_vroum_sfx.py --out DOSSIER      -> écrit aussi les .wav et .ogg dans DOSSIER
    python scripts/make_vroum_sfx.py --only turbo,horn  -> ne rend que ces sons
    python scripts/make_vroum_sfx.py --no-install       -> ne touche pas à app/src/main/res/raw

Principes de la palette :
  - un téléphone ne rend presque rien sous 200 Hz : chaque choc a un « corps » entre 150 et 600 Hz
    (le grave pur n'est qu'un bonus au casque) et rien d'agressif au-dessus de 6 kHz ;
  - attaque nette, extinction sans clic (premier et dernier échantillons nuls) ;
  - niveaux réglés par son (sonie momentanée max, pondération K, fenêtre de 400 ms) en tenant compte du
    volume de lecture dans le code : les sons fréquents restent ~8 dB au-dessus de la musique, les gros
    évènements ~12 dB, le moteur en boucle ~3 dB en dessous ;
  - le moteur est une boucle EXACTEMENT périodique (nombre entier de cycles, filtres déjà en régime établi).

Dépendances : numpy, scipy, soundfile, et ffmpeg dans le PATH (encodage Vorbis).
"""
import argparse
import subprocess
import sys
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy import signal

sys.path.insert(0, str(Path(__file__).resolve().parent))
from make_shmup_alarms import (SR, CEILING, n_of, saw, pulse, sine, cents, glide, env_ar, bandpass, formants,  # noqa: E402
                               lowpass, highpass, svf_lowpass, drive, thump, noise, reverb_ir, limiter, to_ogg)

TAU = 2 * np.pi


# ----------------------------------------------------------------------------- petites briques
def tt(sec):
    return np.arange(n_of(sec)) / SR


def dec(sec, tau, attack=0.001):
    """Enveloppe percussive : attaque très courte puis décroissance exponentielle."""
    t = tt(sec)
    return np.minimum(1.0, t / attack) * np.exp(-t / tau)


def put(buf, x, t=0.0, gain=1.0):
    a = n_of(t)
    m = min(len(x), len(buf) - a)
    if m > 0:
        buf[a:a + m] += gain * x[:m]


def bell(f, sec, tau, ratio=3.01, index=1.6, itau=0.035):
    """Petite cloche FM (glockenspiel) : l'indice de modulation retombe vite, il reste une note pure."""
    t = tt(sec)
    mod = index * np.exp(-t / itau) * np.sin(TAU * f * ratio * t)
    return np.sin(TAU * f * t + mod) * np.exp(-t / tau) * np.minimum(1.0, t / 0.0012)


def knock(f0, f1, sec, tau, bright=0.5):
    """Coup de « tom » : fondamentale qui tombe + deux partiels plus brefs. Le corps du choc reste entre 150 et
    600 Hz, là où un haut-parleur de téléphone répond encore (un coup de grave pur y serait muet)."""
    t = tt(sec)
    ph = np.cumsum(f1 + (f0 - f1) * np.exp(-t / (tau * 0.5))) / SR
    x = np.sin(TAU * ph) * np.exp(-t / tau)
    x += bright * np.sin(TAU * 2.0 * ph + 0.5) * np.exp(-t / (tau * 0.6))
    x += 0.5 * bright * np.sin(TAU * 3.3 * ph + 1.0) * np.exp(-t / (tau * 0.35))
    return x * np.minimum(1.0, t / 0.0015) * np.clip((sec - t) / 0.02, 0, 1)


def punch(x, amount):
    """Tasse un choc (saturation douce) : plus de corps pour la même crête."""
    return drive(x / (np.abs(x).max() + 1e-9), amount)


def grain(center, q, tau, seed, sec=None):
    """Grain de bruit résonant (craquement, débris, claquement)."""
    sec = sec or tau * 7
    return bandpass(noise(sec, seed), center, q) * dec(sec, tau, 0.0006)


def space(x, rt60=0.22, wet=0.10, seed=1, lo=350.0, hi=5200.0, tail=None):
    """Mono -> stéréo : son direct au centre + petite pièce décorrélée gauche / droite."""
    n = len(x) + n_of(rt60 * 0.9 if tail is None else tail)
    out = np.zeros((n, 2))
    for ch in range(2):
        out[:len(x), ch] += x
        out[:, ch] += wet * signal.fftconvolve(x, reverb_ir(rt60, seed + ch, lo, hi, predelay=0.006), mode="full")[:n]
    return out


def fin(x, fade_out=0.03, fade_in=0.0006):
    """Coupe-bas, fondus aux deux bouts, premier et dernier échantillons nuls."""
    if x.ndim == 1:
        x = np.stack([x, x], axis=1)
    x = highpass(x, 38.0, 2)
    fi, fo = max(2, n_of(fade_in)), max(2, n_of(fade_out))
    x[:fi] *= np.linspace(0.0, 1.0, fi)[:, None]
    x[-fo:] *= (np.linspace(1.0, 0.0, fo) ** 2)[:, None]
    return x


def _kweight(x):
    """Pondération K (UIT-R BS.1770) à 44,1 kHz."""
    f0, g, q = 1681.974450955533, 3.999843853973347, 0.7071752369554196
    k = np.tan(np.pi * f0 / SR)
    vh = 10 ** (g / 20)
    vb = vh ** 0.4996667741545416
    a0 = 1 + k / q + k * k
    y = signal.lfilter([(vh + vb * k / q + k * k) / a0, 2 * (k * k - vh) / a0, (vh - vb * k / q + k * k) / a0],
                       [1, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0], x, axis=0)
    f0, q = 38.13547087602444, 0.5003270373238773
    k = np.tan(np.pi * f0 / SR)
    a0 = 1 + k / q + k * k
    return signal.lfilter([1, -2, 1], [1, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0], y, axis=0)


def mmax(x):
    """Sonie momentanée maximale (LUFS) : fenêtre de 400 ms, un son plus court est complété par du silence."""
    if x.ndim == 1:
        x = np.stack([x, x], axis=1)
    p = (_kweight(x) ** 2).sum(axis=1)
    w = n_of(0.4)
    if len(p) <= w:
        m = p.sum() / w
    else:
        c = np.cumsum(np.concatenate([[0.0], p]))
        m = ((c[w:] - c[:-w]) / w).max()
    return -0.691 + 10 * np.log10(max(m, 1e-12))


def mmax_phone(x):
    """La même mesure après un coupe-bas à 300 Hz : ce qu'il reste du son sur un petit haut-parleur."""
    return mmax(highpass(x if x.ndim == 2 else np.stack([x, x], axis=1), 300.0, 2))


# ----------------------------------------------------------------------------- moteur (modèle commun)
# résonances de l'échappement et de la caisse (f, Q, gain) : fixes, c'est le régime qui les traverse
ENGINE_BODY = [(108.0, 2.2, 0.40), (220.0, 2.6, 0.85), (445.0, 3.0, 1.0), (880.0, 3.2, 0.90), (1700.0, 3.6, 0.60), (2900.0, 4.0, 0.26)]
CYL = (1.0, 0.80, 0.93, 0.72)   # les quatre cylindres ne poussent pas pareil : c'est ce qui fait « brrr » et pas « biiip »


def _engine_voice(e, hiss_seed, hiss=0.10):
    """Train d'explosions [e] -> son de moteur : impulsion d'échappement, résonances, souffle, saturation."""
    k = tt(0.012)
    shot = (k / 0.00022) * np.exp(1.0 - k / 0.00022) - 0.30 * (k / 0.0026) * np.exp(1.0 - k / 0.0026)
    x = signal.fftconvolve(e, shot, mode="full")[:len(e)]
    y = sum(bandpass(x, f, q, g) for f, q, g in ENGINE_BODY) + 0.12 * lowpass(x, 700.0, 2)
    # souffle d'admission : du bruit qui « respire » avec les explosions
    puff = lowpass(np.abs(x), 70.0, 2)
    puff = puff / (np.abs(puff).max() + 1e-9)
    nz = bandpass(np.resize(noise(len(e) / SR + 0.01, hiss_seed), len(e)), 1400.0, 0.9) * puff
    y = y / (np.abs(y).max() + 1e-9)
    return lowpass(np.tanh(1.9 * (y + hiss * nz)) / np.tanh(1.9), 4200.0, 2)


def engine_run(ffire, amp, seed, jitter=0.03):
    """Moteur à régime variable : [ffire] = fréquence des explosions (Hz) par échantillon, [amp] = gaz (0..1)."""
    n = len(ffire)
    ph = np.cumsum(ffire / SR)
    hits = np.nonzero(np.diff(np.floor(ph)) > 0)[0] + 1
    rng = np.random.default_rng(seed)
    e = np.zeros(n)
    for j, i in enumerate(hits):
        e[i] += CYL[j % 4] * (1.0 + jitter * rng.standard_normal()) * amp[i]
    return _engine_voice(e, seed + 1)


def engine_loop(cycles=44, fcycle=20.5, seed=7):
    """Boucle de moteur EXACTEMENT périodique : [cycles] cycles moteur (4 explosions chacun) par boucle."""
    per = int(round(SR / fcycle))          # un cycle moteur en échantillons
    n = cycles * per
    rng = np.random.default_rng(seed)
    e = np.zeros(n)
    k = cycles * 4
    pos = (np.arange(k) + 0.012 * rng.standard_normal(k)) * (n / k)      # petite irrégularité d'allumage
    lvl = np.array([CYL[j % 4] for j in range(k)]) * (1.0 + 0.035 * rng.standard_normal(k))
    for p, a in zip(pos, lvl):
        i = int(np.floor(p)) % n
        fr = p - np.floor(p)
        e[i] += a * (1.0 - fr)
        e[(i + 1) % n] += a * fr
    # trois tours de boucle : les filtres sont en régime établi dans celui du milieu, qui reboucle donc sans couture
    y = _engine_voice(np.tile(e, 3), seed + 1)
    return y[n:2 * n]


# ----------------------------------------------------------------------------- les sons
HORN_BELL = [(880.0, 4.0, 1.0), (1480.0, 5.0, 0.75), (2650.0, 6.0, 0.35)]


def s_tick():
    """Tic générique (roulette, dépassement, feux d'artifice…) : lame de xylophone, joué de 0,45x à 1,9x."""
    d = 0.24
    t = tt(d)
    f = 880.0
    x = np.sin(TAU * f * t) * np.exp(-t / 0.042)
    x += 0.42 * np.sin(TAU * f * 3.0 * t + 0.4) * np.exp(-t / 0.015)
    x += 0.16 * np.sin(TAU * f * 6.2 * t) * np.exp(-t / 0.007)
    x *= np.minimum(1.0, t / 0.0008)
    put(x, grain(3000.0, 1.0, 0.0025, 3), 0.0, 0.55)
    put(x, thump(300.0, 180.0, 0.05, 0.012), 0.0, 0.35)          # le coup de mailloche
    return fin(space(x, 0.16, 0.07, 11), 0.03)


def _beep(f, d, release):
    t = tt(d)
    f = f * (1.0 - 0.012 * np.exp(-t / 0.006))                    # la note « arrive » par en dessous
    v = sine(f) + 0.34 * sine(2 * f, 0.1) + 0.12 * sine(3 * f, 0.3) + 0.05 * pulse(f, 0.5)
    return v * env_ar(d, 0.004, release, 0.78, 0.05)


def s_count():
    """Bip du décompte 3-2-1 : note ronde (mi5) avec un petit coup de grave, la même trois fois."""
    x = np.zeros(n_of(0.30))
    put(x, _beep(659.26, 0.26, 0.10), 0.0, 1.0)
    put(x, bell(1318.5, 0.12, 0.03, index=2.2, itau=0.012), 0.0, 0.22)
    put(x, knock(330.0, 220.0, 0.09, 0.022), 0.0, 0.30)
    return fin(space(x, 0.20, 0.10, 21), 0.04)


def s_go():
    """GO : le même bip une octave au-dessus, tenu, posé sur un accord de mi majeur, avec coup de pied et scintillement."""
    d = 0.95
    x = np.zeros(n_of(d))
    lead = _beep(1318.5, 0.60, 0.34)
    t = tt(0.60)
    lead *= 1.0 + 0.10 * np.sin(TAU * 7.0 * t) * np.clip((t - 0.2) / 0.2, 0, 1)      # léger trémolo sur la tenue
    put(x, lead, 0.0, 0.85)
    for i, f in enumerate((659.26, 830.61, 987.77)):                                  # mi - sol# - si
        v = lowpass(pulse(np.full(n_of(0.7), f * cents(4 * (i - 1))), 0.30, 0.2 * i) + 0.5 * saw(np.full(n_of(0.7), f), 0.3 * i), 3200.0, 2)
        put(x, v * env_ar(0.7, 0.006, 0.40, 0.55, 0.12), 0.0, 0.30)
    for i, f in enumerate((1318.5, 1661.2, 1975.5, 2637.0)):                          # arpège de clochettes
        put(x, bell(f, 0.30, 0.10), 0.035 * i, 0.26)
    put(x, knock(300.0, 150.0, 0.26, 0.06), 0.0, 0.55)
    put(x, thump(150.0, 62.0, 0.22, 0.06), 0.0, 0.25)
    put(x, highpass(noise(0.35, 5), 2500.0) * dec(0.35, 0.07, 0.004), 0.0, 0.16)
    return fin(space(x, 0.45, 0.16, 31), 0.10)


def s_ui():
    """Tape sur un bouton du menu : petit « pop » qui monte."""
    d = 0.12
    t = tt(d)
    f = glide(470.0, 830.0, 0.04, d, curve=0.6)
    x = (sine(f) + 0.28 * sine(2 * f, 0.2)) * np.exp(-t / 0.028) * np.minimum(1.0, t / 0.0015)
    put(x, grain(2400.0, 1.2, 0.002, 4), 0.0, 0.35)
    return fin(space(x, 0.12, 0.06, 41), 0.02)


def s_jump():
    """Saut : « boing » de ressort qui monte, avec un souffle d'air."""
    d = 0.36
    t = tt(d)
    f = glide(235.0, 760.0, 0.17, d, curve=0.72)
    f = f * (1.0 + 0.055 * np.sin(TAU * 25.0 * t) * np.clip((t - 0.10) / 0.05, 0, 1) * np.exp(-np.maximum(t - 0.10, 0) / 0.11))
    v = sine(f) + 0.36 * sine(2 * f, 0.15) + 0.14 * pulse(f, 0.30)
    x = v * env_ar(d, 0.004, 0.14, 0.55, 0.09)
    air = svf_lowpass(highpass(noise(d, 6), 500.0), glide(700.0, 3800.0, 0.20, d), q=2.0)
    x += 0.20 * air * np.sin(np.pi * np.clip(t / 0.22, 0, 1)) ** 1.5
    put(x, thump(260.0, 150.0, 0.06, 0.015), 0.0, 0.45)           # l'impulsion des roues
    return fin(space(x, 0.18, 0.08, 51), 0.04)


def s_land():
    """Réception : choc sourd audible même sur un petit haut-parleur, claque des pneus, rebond des amortisseurs."""
    d = 0.36
    x = np.zeros(n_of(d))
    put(x, knock(350.0, 185.0, 0.26, 0.06, 0.6), 0.0, 1.0)
    put(x, thump(160.0, 80.0, 0.20, 0.045), 0.0, 0.22)
    put(x, grain(420.0, 1.4, 0.03, 7, 0.22), 0.0, 0.9)
    put(x, grain(2100.0, 0.8, 0.011, 8), 0.0, 0.5)
    t = tt(0.10)
    f = glide(205.0, 300.0, 0.10)
    put(x, (sine(f) + 0.3 * sine(2 * f)) * np.sin(np.pi * t / 0.10) ** 1.2, 0.07, 0.30)
    return fin(space(punch(x, 2.6), 0.18, 0.08, 61), 0.04)


def s_bump():
    """Coup contre une autre voiture : « bonk » de tôle creuse, sans stridence."""
    d = 0.42
    t = tt(d)
    x = np.zeros(n_of(d))
    put(x, knock(350.0, 200.0, 0.22, 0.045, 0.4), 0.0, 0.85)
    put(x, thump(170.0, 80.0, 0.20, 0.045), 0.0, 0.28)
    bend = 1.0 + 0.035 * np.exp(-t / 0.018)
    for f, tau, g in ((318.0, 0.090, 1.0), (507.0, 0.075, 0.8), (822.0, 0.050, 0.55), (1290.0, 0.034, 0.36), (1985.0, 0.022, 0.20)):
        x += 0.42 * g * np.sin(TAU * np.cumsum(f * bend) / SR) * np.exp(-t / tau) * np.minimum(1.0, t / 0.0008)
    put(x, grain(1500.0, 0.7, 0.018, 9), 0.0, 0.6)
    return fin(space(lowpass(punch(x, 2.4), 6000.0, 2), 0.20, 0.10, 71), 0.04)


def s_horn():
    """Klaxon : deux coups joyeux (« pouet-pouet ») à deux trompes accordées en tierce."""
    x = np.zeros(n_of(0.46))
    for t0, d in ((0.0, 0.115), (0.175, 0.24)):
        t = tt(d)
        scoop = 2.0 ** (-0.5 * np.exp(-t / 0.010) / 12.0)
        fa, fb = 415.30 * scoop, 523.25 * scoop
        v = pulse(fa, 0.38) + 0.9 * pulse(fb, 0.42, 0.3) + 0.35 * saw(fa * cents(6), 0.6)
        v = formants(v, HORN_BELL, dry=0.38, dry_lp=3600.0)
        put(x, drive(v * 0.8, 1.5) * env_ar(d, 0.006, 0.035, 0.85, 0.05), t0, 1.0)
    return fin(space(lowpass(x, 6200.0, 2), 0.22, 0.10, 81), 0.04)


def s_crush():
    """Écrasement / coup d'épaule : craquements, corps sourd et « pfiou » de dessin animé qui s'aplatit."""
    d = 0.55
    x = np.zeros(n_of(d))
    put(x, knock(310.0, 150.0, 0.28, 0.06), 0.0, 1.0)
    put(x, thump(165.0, 70.0, 0.22, 0.05), 0.0, 0.30)
    rng = np.random.default_rng(10)
    for i in range(10):
        put(x, grain(rng.uniform(450.0, 2600.0), rng.uniform(1.0, 2.5), rng.uniform(0.007, 0.02), 100 + i),
            0.0 if i == 0 else rng.uniform(0.0, 0.17), 0.75 * (1.0 - 0.06 * i))
    t = tt(0.26)
    f = glide(640.0, 170.0, 0.24, 0.26, curve=0.8)
    put(x, (sine(f) + 0.30 * sine(2 * f, 0.2) + 0.10 * pulse(f, 0.4)) * env_ar(0.26, 0.004, 0.10, 0.6, 0.08), 0.015, 0.42)
    rat = bandpass(noise(0.3, 12), 3200.0, 2.0) * (0.5 + 0.5 * np.sign(np.sin(TAU * 58.0 * tt(0.3)))) * dec(0.3, 0.09)
    put(x, lowpass(rat, 5000.0, 2), 0.02, 0.14)
    return fin(space(lowpass(punch(x, 2.4), 6000.0, 2), 0.22, 0.10, 91), 0.05)


def s_thud():
    """Second temps des écrasements, pas du géant : cognement sourd et court."""
    x = np.zeros(n_of(0.32))
    put(x, knock(300.0, 160.0, 0.28, 0.065, 0.7), 0.0, 1.0)
    put(x, thump(150.0, 70.0, 0.22, 0.05), 0.0, 0.25)
    put(x, grain(420.0, 1.2, 0.035, 13, 0.25), 0.0, 0.9)
    put(x, grain(1250.0, 0.8, 0.010, 14), 0.0, 0.3)
    return fin(space(punch(x, 2.8), 0.20, 0.09, 101), 0.04)


def s_boom():
    """Explosion (bombe, géant qui retombe, gros takedown) : claquement, souffle qui s'assombrit, grondement, débris."""
    d = 1.20
    t = tt(d)
    x = np.zeros(n_of(d))
    blast = svf_lowpass(highpass(noise(d, 15), 140.0), 520.0 + 4200.0 * np.exp(-t / 0.11), q=0.8) * np.exp(-t / 0.20) * np.minimum(1.0, t / 0.002)
    am = 1.0 + 0.6 * lowpass(noise(d, 16), 18.0, 2) * 6.0
    rumble = bandpass(noise(d, 17), 300.0, 0.7) * np.exp(-t / 0.34) * np.clip(am, 0.2, 2.0)
    put(x, blast, 0.0, 1.0)
    put(x, rumble, 0.0, 1.3)
    put(x, knock(240.0, 95.0, 0.5, 0.12, 0.4), 0.0, 0.8)
    put(x, thump(120.0, 45.0, 0.5, 0.11), 0.0, 0.30)
    put(x, lowpass(highpass(noise(0.08, 18), 1800.0), 7000.0, 2) * dec(0.08, 0.012, 0.0005), 0.0, 0.7)
    x = drive(x * 0.9, 2.2)
    rng = np.random.default_rng(19)
    for i in range(6):                                              # débris qui retombent
        put(x, grain(rng.uniform(600.0, 1900.0), 2.0, rng.uniform(0.008, 0.02), 200 + i), rng.uniform(0.16, 0.62), 0.16)
    return fin(space(lowpass(x, 6500.0, 2), 0.70, 0.22, 111, lo=180.0, hi=4200.0), 0.20)


def s_turbo():
    """Turbo : coup de pied au départ, puis souffle résonant et note de moteur qui grimpent ensemble."""
    d = 0.80
    t = tt(d)
    x = np.zeros(n_of(d))
    put(x, knock(290.0, 130.0, 0.24, 0.05), 0.0, 0.80)
    put(x, thump(160.0, 65.0, 0.20, 0.05), 0.0, 0.25)
    put(x, grain(1800.0, 0.8, 0.008, 20), 0.0, 0.5)
    swell = np.minimum(1.0, t / 0.17) ** 1.5 * np.exp(-np.maximum(t - 0.17, 0) / 0.24)
    w = svf_lowpass(highpass(noise(d, 21), 320.0), glide(480.0, 5200.0, 0.58, d, curve=0.85), q=3.2)
    w *= 1.0 - 0.16 * (0.5 + 0.5 * np.sin(TAU * 38.0 * t))          # battement de post-combustion
    put(x, w * swell, 0.0, 0.50)
    f = glide(165.0, 680.0, 0.50, d, curve=0.8)
    tone = svf_lowpass(saw(f, 0.1) + 0.7 * saw(f * 2 * cents(7), 0.5) + 0.5 * pulse(f * 0.5, 0.4), np.minimum(f * 5.0, 6000.0), q=1.2)
    put(x, drive(tone * 0.7, 1.6) * np.minimum(1.0, t / 0.05) * np.exp(-np.maximum(t - 0.12, 0) / 0.26), 0.0, 0.42)
    return fin(space(lowpass(x, 7000.0, 2), 0.30, 0.14, 121), 0.10)


def s_splash():
    """Flaque : « plouf », gerbe qui retombe, gouttelettes."""
    d = 0.62
    t = tt(d)
    x = np.zeros(n_of(d))
    put(x, bandpass(noise(0.3, 22), 540.0, 1.0) * dec(0.3, 0.055, 0.003), 0.0, 1.0)
    put(x, knock(300.0, 180.0, 0.14, 0.035, 0.3), 0.0, 0.40)
    spray = svf_lowpass(highpass(noise(d, 23), 1700.0), 2600.0 + 6500.0 * np.exp(-t / 0.16), q=0.8)
    env = np.minimum(1.0, t / 0.008) * np.exp(-t / 0.10) + 0.55 * np.clip((t - 0.09) / 0.05, 0, 1) * np.exp(-np.maximum(t - 0.14, 0) / 0.15)
    put(x, spray * env, 0.0, 0.50)
    rng = np.random.default_rng(24)
    for i in range(9):                                              # gouttes : petits « bloup » qui montent
        dd = rng.uniform(0.018, 0.032)
        k = tt(dd)
        f = glide(rng.uniform(700.0, 1600.0), rng.uniform(1700.0, 3200.0), dd)
        put(x, sine(f) * np.sin(np.pi * k / dd) ** 1.5, rng.uniform(0.07, 0.46), 0.26 * (1.0 - 0.07 * i))
    return fin(space(x, 0.28, 0.14, 131, lo=500.0, hi=7000.0), 0.08)


def s_success():
    """Bonus obtenu (aimant, bouclier, passager, route élargie…) : arpège de clochettes qui monte."""
    x = np.zeros(n_of(0.70))
    notes = (783.99, 1046.50, 1318.51, 1567.98)                     # sol - do - mi - sol
    for i, f in enumerate(notes):
        last = i == len(notes) - 1
        tau = 0.22 if last else 0.11
        put(x, bell(f, 0.45, tau), 0.062 * i, 0.62 if last else 0.5)
        sq = lowpass(pulse(np.full(n_of(0.16), f), 0.25), 4800.0, 2) * dec(0.16, 0.05, 0.002)
        put(x, sq, 0.062 * i, 0.16)
    put(x, bell(3135.96, 0.30, 0.10, index=0.8), 0.062 * 3, 0.14)
    return fin(space(x, 0.40, 0.18, 141, lo=500.0, hi=6500.0), 0.10)


def s_fanfare():
    """Drapeau de passage, achat au garage, dernière ligne droite : quatre notes de trompette qui MONTENT (do-mi-sol-do)."""
    x = np.zeros(n_of(1.0))
    for i, (f, d) in enumerate(((523.25, 0.115), (659.26, 0.115), (783.99, 0.115), (1046.50, 0.56))):
        last = i == 3
        t = tt(d)
        e = env_ar(d, 0.008, 0.30 if last else 0.035, 0.78, 0.07)
        fr = f * 2.0 ** (-0.35 * np.exp(-t / 0.012) / 12.0)
        if last:
            fr = fr * (1.0 + 0.006 * np.sin(TAU * 5.8 * t) * np.clip((t - 0.15) / 0.15, 0, 1))
        v = saw(fr, 0.1) + 0.6 * saw(fr * cents(7), 0.6) + 0.35 * pulse(fr, 0.45, 0.3)
        v = svf_lowpass(v, 900.0 + 3800.0 * e, q=1.1)                 # le cuivre s'éclaircit quand on souffle fort
        v = formants(v, [(620.0, 2.5, 1.0), (1250.0, 3.5, 0.8), (2450.0, 5.0, 0.4)], dry=0.5, dry_lp=4200.0)
        put(x, v * e, 0.118 * i, 1.0)
        if last:                                                      # la dernière note est tenue en accord
            for g in (783.99, 659.26):
                h = lowpass(saw(np.full(len(t), g), 0.4) + 0.5 * pulse(np.full(len(t), g), 0.4), 2600.0, 2)
                put(x, h * e, 0.118 * i, 0.30)
            put(x, knock(300.0, 150.0, 0.22, 0.05), 0.118 * i, 0.55)
            put(x, lowpass(highpass(noise(0.4, 40), 3500.0), 8000.0, 2) * dec(0.4, 0.10, 0.004), 0.118 * i, 0.10)
    return fin(space(lowpass(x, 6500.0, 2), 0.45, 0.16, 191), 0.10)


def s_yahoo():
    """Gros moment (super boost, figure, bombe, coffre) : flûte à coulisse qui file vers l'aigu, puis trois clochettes."""
    d = 0.42
    t = tt(d)
    f = glide(500.0, 1760.0, 0.27, d, curve=0.85)
    f = f * (1.0 + 0.018 * np.sin(TAU * 8.5 * t) * np.clip((t - 0.26) / 0.05, 0, 1))
    e = env_ar(d, 0.012, 0.13, 0.9, 0.2)
    v = sine(f) + 0.22 * sine(2 * f, 0.2) + 0.07 * sine(3 * f, 0.5)
    air = svf_lowpass(highpass(noise(d, 41), 400.0), np.minimum(2.0 * f, 6000.0), q=3.0)
    x = np.zeros(n_of(0.78))
    put(x, (v + 0.10 * air) * e, 0.0, 1.0)
    for i, g in enumerate((1318.51, 1567.98, 2093.00)):
        put(x, bell(g, 0.34, 0.12), 0.255 + 0.052 * i, 0.50)
    return fin(space(x, 0.40, 0.18, 201, lo=500.0, hi=6500.0), 0.10)


def s_fuel():
    """Bidon d'essence : cinq « glou » qui montent comme un réservoir qui se remplit, puis deux tintements."""
    x = np.zeros(n_of(0.74))
    for i in range(5):
        dd = 0.082
        k = tt(dd)
        f = glide(200.0 + 42.0 * i, 420.0 + 78.0 * i, dd, curve=1.3)
        e = np.sin(np.pi * k / dd) ** 0.8
        v = sine(f) + 0.32 * sine(2 * f, 0.2) + 0.10 * sine(3 * f, 0.4)
        put(x, v * e, 0.088 * i, 0.9)
        put(x, bandpass(noise(dd, 300 + i), 950.0 + 120.0 * i, 2.0) * e, 0.088 * i, 0.16)
    put(x, bell(1567.98, 0.28, 0.10), 0.455, 0.42)
    put(x, bell(1975.53, 0.28, 0.12), 0.545, 0.46)
    return fin(space(x, 0.25, 0.12, 151), 0.06)


def s_roar():
    """Rugissement (dragon, T-Rex, pont du monstre) : source rauque à sous-harmonique, gueule qui s'ouvre puis se referme."""
    d = 0.95
    t = tt(d)
    wob = lowpass(noise(d, 25), 22.0, 2)
    wob = wob / (np.abs(wob).max() + 1e-9)
    f0 = (74.0 + 34.0 * np.minimum(1.0, t / 0.14) - 46.0 * np.clip((t - 0.25) / 0.70, 0, 1) ** 1.2) * (1.0 + 0.05 * wob)
    src = saw(f0, 0.1) + 0.7 * saw(f0 * cents(14), 0.5) + 0.75 * pulse(f0 * 0.5, 0.30, 0.2) + 0.4 * saw(f0 * 2.0 * cents(-9), 0.8)
    src *= 1.0 - 0.45 * (0.5 + 0.5 * np.sin(TAU * 27.0 * t + 3.0 * wob))               # raucité
    src = drive(src * 0.9, 2.2)
    src += 0.22 * highpass(noise(d, 26), 500.0) * (1.0 + 0.5 * wob)                    # souffle
    closed = formants(src, [(360.0, 3.0, 1.0), (980.0, 4.0, 0.6), (2300.0, 5.0, 0.25)], dry=0.18, dry_lp=2500.0)
    opened = formants(src, [(720.0, 3.0, 1.0), (1450.0, 4.0, 0.75), (2750.0, 5.0, 0.40)], dry=0.22, dry_lp=3500.0)
    m = np.minimum(1.0, t / 0.18) * (1.0 - 0.75 * np.clip((t - 0.40) / 0.50, 0, 1))
    x = (closed * (1.0 - m) + opened * m) * env_ar(d, 0.06, 0.36, 0.85, 0.20)
    return fin(space(highpass(lowpass(x, 5500.0, 2), 110.0, 2), 0.55, 0.20, 161, lo=200.0, hi=4500.0), 0.15)


def s_engine():
    """Ronronnement du moteur : boucle sans couture, jouée de 1,0x (croisière lente) à 2,0x (boost)."""
    return engine_loop()


def s_accel():
    """Montée en régime avec un passage de vitesse (portail de départ d'un décor)."""
    d = 2.0
    t = tt(d)
    f = np.where(t < 0.95, 62.0 + 98.0 * (t / 0.95) ** 0.85, 98.0 + 84.0 * np.clip((t - 0.95) / 0.95, 0, 1) ** 0.8)
    amp = 0.65 + 0.35 * np.minimum(1.0, t / 0.5)
    amp *= 1.0 - 0.75 * np.exp(-((t - 0.95) / 0.035) ** 2)          # on lève le pied pour passer la vitesse
    x = engine_run(f, amp, 30) * np.minimum(1.0, t / 0.03) * np.clip((d - t) / 0.30, 0, 1)
    return fin(space(x, 0.25, 0.10, 171), 0.05)


def s_stall():
    """Panne d'essence : le moteur tousse trois fois, s'étouffe, et lâche un dernier « pfff »."""
    d = 1.50
    t = tt(d)
    f = 64.0 * np.exp(-t / 1.05)
    gate = np.zeros(len(t))
    for a, b in ((0.0, 0.27), (0.37, 0.60), (0.73, 0.90), (1.01, 1.12)):
        gate += np.clip((t - a) / 0.012, 0, 1) * np.clip((b - t) / 0.05, 0, 1)
    x = engine_run(f, gate * (1.0 - 0.35 * t / d), 31, jitter=0.12)
    x *= lowpass(gate, 60.0, 1)
    puff = svf_lowpass(noise(0.34, 32), glide(2600.0, 350.0, 0.30, 0.34), q=1.0) * dec(0.34, 0.09, 0.01)
    put(x, puff, 1.14, 0.5)
    return fin(space(x, 0.25, 0.10, 181), 0.06)


# nom du fichier (res/raw/sfx_vv_<nom>.ogg) -> (fonction, sonie momentanée max visée en LUFS, mono ?)
# Sonie perçue = cible + 20·log10(volume de lecture dans SoundEngine / VroumScreen) ; la musique du jeu tourne
# vers -22 LUFS une fois son gain appliqué (0,6 × 0,85) ; les sons conservés (pièces, étoile, fanfares) sont entre -14 et -8.
SOUNDS = {
    "tick":    (s_tick,    -16.0, False),
    "count":   (s_count,   -11.5, False),
    "go":      (s_go,      -9.5, False),
    "ui":      (s_ui,      -18.0, False),
    "jump":    (s_jump,    -11.5, False),
    "land":    (s_land,    -13.0, False),
    "bump":    (s_bump,    -12.5, False),
    "horn":    (s_horn,    -10.5, False),
    "crush":   (s_crush,   -11.0, False),
    "thud":    (s_thud,    -13.5, False),
    "boom":    (s_boom,    -9.5, False),
    "turbo":   (s_turbo,   -10.0, False),
    "splash":  (s_splash,  -11.0, False),
    "success": (s_success, -11.0, False),
    "fuel":    (s_fuel,    -11.0, False),
    "fanfare": (s_fanfare, -10.5, False),
    "yahoo":   (s_yahoo,   -10.5, False),
    "roar":    (s_roar,    -10.0, False),
    "accel":   (s_accel,   -10.5, False),
    "stall":   (s_stall,   -11.5, False),
    "engine":  (s_engine,  -14.5, True),
}
MAX_SQUASH_DB = 3.0      # le limiteur ne doit pas écraser un son de plus que ça pour atteindre sa cible


def render(name):
    """Rend un son et le cale sur sa cible (gain, limiteur, mesure ; trois passes)."""
    fn, target, mono = SOUNDS[name]
    x = fn()
    if mono:                                   # boucle : gain seul (un limiteur casserait la périodicité)
        x = x * 10 ** ((target - mmax(x)) / 20.0)
        return x * min(1.0, CEILING / np.abs(x).max())
    x = x / max(1e-9, np.abs(x).max()) * CEILING
    for _ in range(4):
        cur = mmax(x)
        if abs(cur - target) < 0.2:
            break
        g = 10 ** ((target - cur) / 20.0)
        g = min(g, CEILING / np.abs(x).max() * 10 ** (MAX_SQUASH_DB / 20.0))
        y = x * g
        x = limiter(y) if np.abs(y).max() > CEILING else y
        if g < 10 ** ((target - cur) / 20.0):
            break
    x[0] = 0.0
    x[-1] = 0.0
    return x


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--out", metavar="DOSSIER", help="garde aussi les .wav et .ogg dans ce dossier")
    ap.add_argument("--only", metavar="NOMS", help="liste de sons séparés par des virgules")
    ap.add_argument("--no-install", action="store_true", help="ne touche pas à app/src/main/res/raw")
    a = ap.parse_args()
    root = Path(__file__).resolve().parents[1]
    raw = root / "app" / "src" / "main" / "res" / "raw"
    work = Path(a.out) if a.out else root / ".tmp" / "vroum_sfx"
    work.mkdir(parents=True, exist_ok=True)
    names = [n.strip() for n in a.only.split(",")] if a.only else list(SOUNDS)
    for n in names:
        x = render(n)
        wav = work / ("sfx_vv_%s.wav" % n)
        sf.write(wav, x, SR, subtype="PCM_16")
        to_ogg(wav, work / ("sfx_vv_%s.ogg" % n))
        if not a.no_install:
            to_ogg(wav, raw / ("sfx_vv_%s.ogg" % n))
        print("%-8s %5.2f s  %6.1f LUFS (max 400 ms)  %6.1f sur petit haut-parleur  crête %5.1f dB%s" % (
            n, len(x) / SR, mmax(x), mmax_phone(x), 20 * np.log10(np.abs(x).max() + 1e-12), "" if a.no_install else "  -> res/raw"))
    return 0


if __name__ == "__main__":
    sys.exit(main())
