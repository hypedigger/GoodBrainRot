# -*- coding: utf-8 -*-
"""
Crimson Sky — alarmes des bandeaux WARNING (mid-boss) et DANGER (boss).

Tout est synthétisé ici (numpy / scipy), sans aucun échantillon externe : oscillateurs
anti-repliement (polyBLEP), filtres à formants, coups de sub, montée de bruit, réverbération
courte, saturation douce, limiteur, puis mise au niveau en LUFS (mesure par ffmpeg).

    python scripts/make_shmup_alarms.py                 -> écrit les deux sons retenus dans app/src/main/res/raw
    python scripts/make_shmup_alarms.py --all DOSSIER   -> écrit en plus les 4 candidats (.wav + .ogg) dans DOSSIER

Calage : le bandeau reste 1,3 s et clignote toutes les 0,26 s ; les impulsions tombent sur cette grille
et la queue de réverbération finit juste après la fermeture du bandeau.
Dépendances : numpy, scipy, soundfile, et ffmpeg dans le PATH (encodage Vorbis, mesure du niveau).
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy import signal
from scipy.ndimage import maximum_filter1d, minimum_filter1d, uniform_filter1d

SR = 44100
BLINK = 0.26                     # demi-période du clignotement du bandeau (s)
PANEL = 1.30                     # durée d'affichage du bandeau (s)
TARGET_LUFS = -12.5              # même zone que sfx_bomb (-12,8) et sfx_powerup (-11,3)
CEILING = 10 ** (-1.2 / 20)      # plafond du limiteur (marge pour l'encodage Vorbis)


# ----------------------------------------------------------------------------- briques de synthèse
def n_of(sec):
    return int(round(sec * SR))


def _blep_saw(ph, dt):
    """Dent de scie anti-repliement à partir d'une phase 0..1 et de son pas par échantillon."""
    y = 2.0 * ph - 1.0
    m = ph < dt
    x = ph[m] / dt[m]
    y[m] -= x + x - x * x - 1.0
    m = ph > 1.0 - dt
    x = (ph[m] - 1.0) / dt[m]
    y[m] -= x * x + x + x + 1.0
    return y


def saw(freq, phase0=0.0):
    dt = np.asarray(freq, dtype=np.float64) / SR
    ph = (np.cumsum(dt) + phase0) % 1.0
    return _blep_saw(ph, dt)


def pulse(freq, width=0.5, phase0=0.0):
    """Onde rectangulaire anti-repliement = différence de deux dents de scie décalées."""
    dt = np.asarray(freq, dtype=np.float64) / SR
    ph = (np.cumsum(dt) + phase0) % 1.0
    return 0.5 * (_blep_saw(ph, dt) - _blep_saw((ph + width) % 1.0, dt))


def sine(freq, phase0=0.0):
    return np.sin(2 * np.pi * (np.cumsum(np.asarray(freq, dtype=np.float64) / SR) + phase0))


def cents(c):
    return 2.0 ** (c / 1200.0)


def glide(f0, f1, sec, total=None, curve=1.0):
    """Glissé exponentiel de f0 à f1 en [sec], puis tenue jusqu'à [total]."""
    n = n_of(sec)
    k = np.linspace(0.0, 1.0, n) ** curve
    g = f0 * (f1 / f0) ** k
    if total is not None and n_of(total) > n:
        g = np.concatenate([g, np.full(n_of(total) - n, f1)])
    return g


def env_ar(sec, attack, release, hold_level=1.0, decay=0.0):
    """Enveloppe attaque / (petite chute) / tenue / relâche, sans clic."""
    n = n_of(sec)
    t = np.arange(n) / SR
    e = np.ones(n)
    if decay > 0:
        e = hold_level + (1.0 - hold_level) * np.exp(-t / decay)
    a = np.minimum(1.0, t / max(attack, 1e-4))
    r = np.minimum(1.0, (sec - t) / max(release, 1e-4))
    return e * (0.5 - 0.5 * np.cos(np.pi * a)) * np.clip(r, 0, 1) ** 1.5


def bandpass(x, f, q, gain=1.0):
    """Résonateur (passe-bande RBJ, gain 1 au sommet)."""
    w = 2 * np.pi * f / SR
    al = np.sin(w) / (2 * q)
    b = np.array([al, 0.0, -al])
    a = np.array([1 + al, -2 * np.cos(w), 1 - al])
    return gain * signal.lfilter(b / a[0], a / a[0], x)


def formants(x, table, dry=0.3, dry_lp=4500.0):
    """Somme de résonateurs (f, Q, gain) + un peu de son direct adouci : couleur de corne / de voix."""
    y = sum(bandpass(x, f, q, g) for f, q, g in table)
    if dry > 0:
        y = y + dry * lowpass(x, dry_lp, 2)
    return y


def lowpass(x, f, order=4):
    return signal.sosfilt(signal.butter(order, f, "lowpass", fs=SR, output="sos"), x, axis=0)


def highpass(x, f, order=2):
    return signal.sosfilt(signal.butter(order, f, "highpass", fs=SR, output="sos"), x, axis=0)


def svf_lowpass(x, cutoff, q=0.9):
    """Passe-bas à fréquence de coupure variable (filtre d'état, pas par pas)."""
    g = np.tan(np.pi * np.clip(cutoff, 20.0, SR * 0.45) / SR)
    k = 1.0 / q
    y = np.empty_like(x)
    ic1 = ic2 = 0.0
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
        y[i] = v2
    return y


def drive(x, amount):
    """Saturation douce (tanh), calculée à 4 fois la fréquence d'échantillonnage : pas de repliement « sale »."""
    up = signal.resample_poly(x, 4, 1)
    return signal.resample_poly(np.tanh(up * amount) / np.tanh(amount), 1, 4)[:len(x)]


def thump(f0, f1, sec, tau):
    """Coup de sub : sinus qui tombe de f0 à f1, enveloppe exponentielle."""
    n = n_of(sec)
    t = np.arange(n) / SR
    f = f1 + (f0 - f1) * np.exp(-t / (tau * 0.35))
    return sine(f) * np.exp(-t / tau) * np.minimum(1.0, t / 0.003) * np.clip((sec - t) / 0.02, 0, 1)


def noise(sec, seed):
    return np.random.default_rng(seed).standard_normal(n_of(sec))


def riser(sec, f0, f1, seed, power=2.0):
    """Montée de bruit : souffle filtré dont la coupure et le niveau grimpent jusqu'à la fin."""
    n = n_of(sec)
    k = np.linspace(0.0, 1.0, n)
    x = svf_lowpass(noise(sec, seed), f0 * (f1 / f0) ** k, q=2.2)
    x = highpass(x, f0 * 0.6)
    return x * k ** power * np.clip((sec - np.arange(n) / SR) / 0.03, 0, 1)


def slam(seed):
    """Impact d'ouverture du bandeau : claquement de bruit + coup grave."""
    c = bandpass(noise(0.22, seed), 900.0, 0.7) * np.exp(-np.arange(n_of(0.22)) / SR / 0.035)
    b = thump(130.0, 42.0, 0.42, 0.13)
    out = np.zeros(n_of(0.42))
    out[:len(c)] += 0.9 * c
    out += 1.0 * b
    return out


class Mix:
    """Table de mixage mono : on y pose les couches à leur instant, par bus (alarme / grave / bruit)."""

    def __init__(self, sec):
        self.n = n_of(sec)
        self.bus = {}

    def add(self, name, x, t=0.0, gain=1.0):
        b = self.bus.setdefault(name, np.zeros(self.n))
        a = n_of(t)
        m = min(len(x), self.n - a)
        if m > 0:
            b[a:a + m] += gain * x[:m]


def reverb_ir(rt60, seed, lo=260.0, hi=4200.0, predelay=0.012):
    n = n_of(rt60 * 1.25)
    t = np.arange(n) / SR
    ir = np.random.default_rng(seed).standard_normal(n) * 10 ** (-3.0 * t / rt60)
    ir = signal.sosfilt(signal.butter(2, [lo, hi], "bandpass", fs=SR, output="sos"), ir)
    ir *= np.minimum(1.0, t / 0.004)                       # pas de claquement au début de la queue
    ir = np.concatenate([np.zeros(n_of(predelay)), ir])
    return ir / np.sqrt(np.sum(ir ** 2))


def limiter(x, ceiling=CEILING, look=0.003):
    """Limiteur à anticipation : gain lissé, jamais au-dessus du plafond."""
    win = max(3, n_of(look) | 1)
    pk = maximum_filter1d(np.abs(x).max(axis=1), size=win)
    g = np.minimum(1.0, ceiling / np.maximum(pk, 1e-9))
    g = uniform_filter1d(minimum_filter1d(g, size=win), size=win)
    rel = n_of(0.060) | 1                                   # relâche lente pour ne pas pomper
    g = np.minimum(g, uniform_filter1d(minimum_filter1d(g, size=rel), size=rel))
    return x * g[:, None]


def master(mix, rt60, wet, seed, alarm_lp=6200.0, total=None):
    """Bus -> stéréo : alarme adoucie au-dessus de 6 kHz, grave au centre, réverbération large, fondus."""
    alarm = lowpass(mix.bus.get("alarm", np.zeros(mix.n)), alarm_lp, 4)
    alarm = signal.sosfilt(signal.butter(2, 150.0, "highpass", fs=SR, output="sos"), alarm)
    air = lowpass(mix.bus.get("noise", np.zeros(mix.n)), 7000.0, 2)
    low = lowpass(mix.bus.get("low", np.zeros(mix.n)), 260.0, 4)
    dry = alarm + air + low
    send = alarm + 0.7 * air                                # (le grave ne part pas dans la réverbération)
    n = mix.n if total is None else n_of(total)
    out = np.zeros((n, 2))
    for ch in range(2):
        w = signal.fftconvolve(send, reverb_ir(rt60, seed + ch), mode="full")[:n]
        d = np.zeros(n)
        d[:min(n, len(dry))] = dry[:n]
        out[:, ch] = d + wet * w
    out = highpass(out, 32.0, 2)
    return out


def finish(x):
    """Fondus d'entrée / de sortie (aucun clic) puis limiteur."""
    n = len(x)
    fi = n_of(0.002)
    fo = n_of(0.12)
    x[:fi] *= np.linspace(0.0, 1.0, fi)[:, None]
    x[-fo:] *= (np.linspace(1.0, 0.0, fo) ** 2)[:, None]
    return limiter(x)


# ----------------------------------------------------------------------------- les quatre candidats
HORN = [(820.0, 4.0, 1.0), (1320.0, 5.0, 0.85), (2550.0, 6.0, 0.5)]
KLAXON = [(780.0, 3.5, 1.0), (1380.0, 4.5, 0.90), (2600.0, 5.5, 0.45)]
BRASS = [(520.0, 2.5, 1.0), (1100.0, 3.5, 0.8), (2300.0, 5.0, 0.45)]


def warning_a():
    """WARNING A — « whoop » de sirène d'approche : trois montées d'une octave calées sur le clignotement."""
    m = Mix(1.95)
    m.add("alarm", slam(11), 0.0, 0.30)
    m.add("low", slam(11), 0.0, 0.65)
    for k in range(3):
        t0 = k * 2 * BLINK
        f = glide(392.0, 784.0, 0.29, 0.42, curve=0.8)
        f = f * (1.0 + 0.010 * np.sin(2 * np.pi * 6.5 * np.arange(len(f)) / SR) * np.linspace(0, 1, len(f)) ** 2)
        v = (saw(f * cents(-9), 0.13) + saw(f, 0.41) + saw(f * cents(9), 0.77)) / 3.0
        v = v + 0.45 * pulse(f * 0.5, 0.42) + 0.20 * saw(f * 1.5 * cents(4), 0.3)
        v = formants(v, HORN, dry=0.30)
        v = drive(v * 0.9, 1.7) * env_ar(0.42, 0.006, 0.075, 0.82, 0.10)
        m.add("alarm", v, t0, 0.85 + 0.05 * k)            # (chaque montée un rien plus forte : ça approche)
        m.add("low", thump(88.0, 47.0, 0.26, 0.085), t0, 0.80)
    m.add("noise", riser(PANEL + 0.06, 420.0, 3600.0, 5), 0.0, 0.11)
    return finish(master(m, 0.55, 0.20, 100))


def warning_b():
    """WARNING B — alerte « radar » : cinq impulsions brèves en quinte, tintement métallique, écho court."""
    m = Mix(1.90)
    m.add("low", slam(12), 0.0, 0.55)
    m.add("alarm", slam(12), 0.0, 0.22)
    for k in range(5):
        t0 = k * BLINK
        acc = 1.0 if k % 2 == 0 else 0.72
        d = 0.17
        fa = np.full(n_of(d), 587.33)
        fb = np.full(n_of(d), 880.0)
        pw = 0.50 - 0.22 * np.linspace(0, 1, n_of(d))                  # la largeur d'impulsion se resserre : le timbre s'éclaircit
        v = 0.6 * pulse(fa, pw) + 0.5 * pulse(fb, 0.35, 0.2) + 0.35 * saw(fa * cents(8), 0.6)
        v = formants(v, [(880.0, 4.0, 1.0), (1760.0, 6.0, 0.7), (2640.0, 7.0, 0.4)], dry=0.35)
        v = drive(v * 0.8, 1.4) * env_ar(d, 0.003, 0.045, 0.45, 0.05)
        # tintement : petite cloche FM à l'attaque
        tt = np.arange(n_of(0.14)) / SR
        bell = np.sin(2 * np.pi * 1760.0 * tt + 2.4 * np.exp(-tt / 0.03) * np.sin(2 * np.pi * 1760.0 * 1.41 * tt)) * np.exp(-tt / 0.045)
        m.add("alarm", v, t0, 0.95 * acc)
        m.add("alarm", bell * np.minimum(1, tt / 0.002), t0, 0.22 * acc)
        if k % 2 == 0:
            m.add("low", thump(74.0, 50.0, 0.20, 0.07), t0, 0.70)
    # chute finale : la dernière note retombe d'une octave
    f = glide(880.0, 440.0, 0.24, 0.26, curve=1.4)
    v = formants(0.6 * pulse(f, 0.5) + 0.4 * saw(f * cents(7)), [(700.0, 3.0, 1.0), (1400.0, 5.0, 0.6)], dry=0.3)
    m.add("alarm", drive(v, 1.3) * env_ar(0.26, 0.004, 0.12), 5 * BLINK - 0.02, 0.60)
    # écho court (une répétition filtrée) pour l'espace
    a = m.bus["alarm"].copy()
    e = lowpass(a, 2600.0, 2)
    d = n_of(BLINK / 2)
    m.bus["alarm"][d:] += 0.22 * e[:-d]
    m.add("noise", riser(PANEL, 600.0, 3000.0, 6, power=1.5), 0.0, 0.06)
    return finish(master(m, 0.45, 0.16, 200))


def danger_a():
    """DANGER A — klaxon deux tons rapide (triton), plein et musclé sans être strident, grave qui pulse, chute de puissance finale."""
    m = Mix(2.15)
    m.add("low", slam(21), 0.0, 0.85)
    m.add("alarm", slam(21), 0.0, 0.40)
    seg = BLINK / 2
    for k in range(10):
        hz = 587.33 if k % 2 == 0 else 415.30           # ré5 / sol#4 : un triton, l'intervalle de l'urgence
        f = np.full(n_of(seg), hz)
        f = f * (1.0 + 0.012 * np.exp(-np.arange(len(f)) / SR / 0.012))       # petit coup de hauteur à l'attaque
        v = (saw(f * cents(-12), 0.07) + saw(f, 0.52) + saw(f * cents(12), 0.81)) / 3.0
        v = v + 0.55 * pulse(f, 0.5, 0.2) + 0.50 * saw(f * 0.5 * cents(5), 0.4)
        v = drive(v * 1.1, 2.2)
        v = formants(v, KLAXON, dry=0.28)
        v = drive(v * 0.8, 1.5) * env_ar(seg, 0.004, 0.016, 0.78, 0.045)
        m.add("alarm", v, k * seg, 0.90)
    # grave : ronflement qui pompe sur le clignotement + coup de sub à chaque temps
    nb = n_of(PANEL)
    t = np.arange(nb) / SR
    growl = lowpass(saw(np.full(nb, 51.91), 0.1) + saw(np.full(nb, 52.40), 0.6), 240.0, 4)
    pump = 0.35 + 0.65 * np.exp(-(t % BLINK) / 0.09)
    m.add("low", growl * pump * np.clip((PANEL - t) / 0.03, 0, 1), 0.0, 0.42)
    for k in range(5):
        m.add("low", thump(115.0, 46.0, 0.24, 0.075), k * BLINK, 0.85)
    m.add("noise", riser(PANEL, 500.0, 4200.0, 7), 0.0, 0.15)
    # fin : impact puis chute de puissance (le klaxon s'effondre de trois octaves)
    f = glide(587.33, 73.4, 0.46, 0.50, curve=0.75)
    v = (saw(f * cents(-12), 0.2) + saw(f, 0.5) + saw(f * cents(12), 0.9)) / 3.0 + 0.5 * pulse(f, 0.5)
    v = svf_lowpass(drive(v, 2.2), glide(5200.0, 420.0, 0.46, 0.50), q=1.3)
    m.add("alarm", v * env_ar(0.50, 0.004, 0.30), PANEL, 0.62)
    m.add("low", thump(120.0, 38.0, 0.50, 0.16), PANEL, 0.95)
    return finish(master(m, 0.70, 0.22, 300, alarm_lp=5400.0))


def danger_b():
    """DANGER B — trois coups de corne graves et rugueux (« BWAAH ») + bip d'alerte aigu sur le clignotement."""
    m = Mix(2.15)
    m.add("low", slam(22), 0.0, 0.80)
    m.add("alarm", slam(22), 0.0, 0.32)
    step = PANEL / 3.0
    for k in range(3):
        d = 0.37
        n = n_of(d)
        t = np.arange(n) / SR
        bend = 2.0 ** ((-1.0 * np.exp(-t / 0.018) - 0.55 * (t / d) ** 1.5) / 12.0)      # arrive par en dessous, puis s'affaisse
        f0 = 155.56 * bend
        v = (saw(f0 * cents(-10), 0.1) + saw(f0, 0.45) + saw(f0 * cents(10), 0.8)) / 3.0
        v = v + 0.55 * saw(f0 * 1.4983, 0.3) + 0.50 * saw(f0 * 2.0 * cents(-6), 0.7) + 0.35 * pulse(f0 * 2.0, 0.5)
        cut = 520.0 + 3000.0 * (1.0 - np.exp(-t / 0.035)) * np.exp(-t / 0.30)
        v = svf_lowpass(v, cut, q=1.6)
        v = v * (1.0 - 0.22 * (0.5 + 0.5 * np.sin(2 * np.pi * 33.0 * t)))               # rugosité
        v = formants(drive(v * 1.2, 2.6), BRASS, dry=0.45, dry_lp=3200.0)
        m.add("alarm", v * env_ar(d, 0.010, 0.11, 0.80, 0.16), k * step, 1.0)
        m.add("low", thump(96.0, 52.0, 0.36, 0.14), k * step, 0.95)
    for k in range(5):
        tt = np.arange(n_of(0.085)) / SR
        ping = (np.sin(2 * np.pi * 1568.0 * tt) + 0.25 * np.sin(2 * np.pi * 3136.0 * tt)) * np.exp(-tt / 0.022) * np.minimum(1, tt / 0.002)
        m.add("alarm", ping, k * BLINK + BLINK / 2, 0.20)
    m.add("noise", riser(PANEL, 380.0, 3200.0, 8), 0.0, 0.12)
    m.add("low", thump(110.0, 36.0, 0.55, 0.18), PANEL, 0.85)
    return finish(master(m, 0.95, 0.26, 400))


CANDIDATES = {"warning_a": warning_a, "warning_b": warning_b, "danger_a": danger_a, "danger_b": danger_b}
CHOSEN = {"sfx_sh_warning": "warning_b", "sfx_sh_danger": "danger_b"}


# ----------------------------------------------------------------------------- niveau, fichiers
def lufs(path):
    err = subprocess.run(["ffmpeg", "-hide_banner", "-nostats", "-i", str(path), "-af", "ebur128", "-f", "null", "-"],
                         capture_output=True, text=True).stderr
    m = re.findall(r"I:\s+(-?[\d.]+) LUFS", err)
    return float(m[-1]) if m else None


def render(name, tmp):
    """Rend un candidat et le cale au niveau visé (deux passes : gain, limiteur, mesure)."""
    x = CANDIDATES[name]()
    x = x / max(1e-9, np.abs(x).max()) * CEILING
    wav = Path(tmp) / (name + ".wav")
    for _ in range(4):
        sf.write(wav, x, SR, subtype="PCM_16")
        cur = lufs(wav)
        if cur is None or abs(cur - TARGET_LUFS) < 0.25:
            break
        x = limiter(x * 10 ** ((TARGET_LUFS - cur) / 20.0))
    sf.write(wav, x, SR, subtype="PCM_16")
    return wav


def to_ogg(wav, ogg):
    subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", str(wav), "-c:a", "libvorbis", "-q:a", "5",
                    "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", str(ogg)], check=True)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--all", metavar="DOSSIER", help="écrit aussi les quatre candidats (.wav et .ogg) dans ce dossier")
    ap.add_argument("--no-install", action="store_true", help="ne touche pas à app/src/main/res/raw")
    a = ap.parse_args()
    root = Path(__file__).resolve().parents[1]
    raw = root / "app" / "src" / "main" / "res" / "raw"
    work = Path(a.all) if a.all else root / ".tmp" / "alarms"
    work.mkdir(parents=True, exist_ok=True)
    names = list(CANDIDATES) if a.all else sorted(set(CHOSEN.values()))
    wavs = {}
    for n in names:
        wavs[n] = render(n, work)
        to_ogg(wavs[n], work / (n + ".ogg"))
        print("%-10s %.2f s  %s LUFS" % (n, sf.info(str(wavs[n])).duration, lufs(wavs[n])))
    if not a.no_install:
        for res, n in CHOSEN.items():
            to_ogg(wavs[n], raw / (res + ".ogg"))
            print("->", (raw / (res + ".ogg")).relative_to(root))
    return 0


if __name__ == "__main__":
    sys.exit(main())
