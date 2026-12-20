# -*- coding: utf-8 -*-
"""
GoodBrainRot — fabrique les deux kits MPC (hip-hop / électro) :
  app/src/main/assets/kits/<kit>/<pad>.ogg   (24 pads par kit, 6 rangées de 4)

Sources, toutes redistribuables (CC0 / domaine public) :
  - Freesound (aperçus HQ, sons sous licence CC0 uniquement : la licence est revérifiée
    sur la page de chaque son avant usage, un son qui ne serait plus CC0 fait échouer le script) ;
  - Sonic Pi (github.com/sonic-pi-net/sonic-pi, etc/samples, CC0) ;
  - VCSL, Versilian Community Sample Library (github.com/sgossner/VCSL, CC0) : piano Steinway ;
  - synthèse maison (808, basses, accords, zap) : œuvre originale, même licence que le dépôt.
Le détail son par son est dans CREDITS-ASSETS.md (section « MPC kits »).

Tout ce qui est accordé l'est dans UNE tonalité par kit : hip-hop en do mineur, électro en la mineur,
pour que n'importe quelle combinaison de pads sonne juste.
Traitement : coupe au début de l'attaque, fondu de fin, transposition éventuelle, filtrage,
volume équilibré sur un « haut-parleur de téléphone » (passe-haut 150 Hz avant la mesure),
crêtes ≤ -1 dBFS, OGG Vorbis.

Prérequis : Python 3 + numpy, scipy, soundfile ; ffmpeg dans le PATH.
Usage : python scripts/build_mpc_kits.py          (télécharge dans .tmp/mpc_src, puis rend les kits)
        python scripts/build_mpc_kits.py --wav    (garde aussi les .wav rendus dans .tmp/mpc_render)
"""
import os, re, sys, json, subprocess, urllib.request
from fractions import Fraction
import numpy as np
import soundfile as sf
from scipy import signal

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, ".tmp", "mpc_src")
RENDER = os.path.join(ROOT, ".tmp", "mpc_render")
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets", "kits")
SR = 44100
UA = {"User-Agent": "Mozilla/5.0 (GoodBrainRot kit builder)"}

# ---------------------------------------------------------------------------------------------
# Sources
# ---------------------------------------------------------------------------------------------
SONICPI = "https://raw.githubusercontent.com/sonic-pi-net/sonic-pi/dev/etc/samples/{}.flac"
VCSL = ("https://raw.githubusercontent.com/sgossner/VCSL/master/Chordophones/Zithers/"
        "Grand%20Piano%2C%20Steinway%20B/NoSus/JHPiano_NoSus_Close_{}_vl3_rr1.wav")

def fetch(url, dst):
    if not os.path.exists(dst):
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        req = urllib.request.Request(url, headers=UA)
        data = urllib.request.urlopen(req, timeout=90).read()
        with open(dst, "wb") as f:
            f.write(data)
    return dst

def freesound(sid):
    """Aperçu HQ d'un son Freesound, après vérification de sa licence CC0."""
    dst = os.path.join(SRC, "freesound", f"{sid}.ogg")
    if os.path.exists(dst):
        return dst
    page = urllib.request.urlopen(urllib.request.Request(f"https://freesound.org/s/{sid}/", headers=UA),
                                  timeout=60).read().decode("utf-8", "replace")
    lic = re.search(r'title="Go to the full license text" href="([^"]+)"', page)
    if not lic or "publicdomain/zero" not in lic.group(1):
        raise SystemExit(f"Freesound {sid} : licence non CC0 ({lic.group(1) if lic else '?'}) — à remplacer")
    ogg = re.search(r'data-ogg="([^"]+)"', page).group(1).replace("-lq", "-hq")
    return fetch(ogg, dst)

def sonicpi(name):
    return fetch(SONICPI.format(name), os.path.join(SRC, "sonicpi", f"{name}.flac"))

def vcsl_piano(note):
    return fetch(VCSL.format(note.replace("#", "%23")), os.path.join(SRC, "vcsl", f"piano_{note}.wav"))

# ---------------------------------------------------------------------------------------------
# Outils audio (tableaux float (n, canaux))
# ---------------------------------------------------------------------------------------------
def load(path):
    x, sr = sf.read(path, always_2d=True, dtype="float64")
    if sr != SR:
        fr = Fraction(SR, sr).limit_denominator(1000)
        x = signal.resample_poly(x, fr.numerator, fr.denominator, axis=0)
    return x

def mono(x):
    return x.mean(axis=1, keepdims=True)

def stereo(x):
    return x if x.shape[1] == 2 else np.repeat(x, 2, axis=1)

def pitch(x, semis):
    """Transposition par rééchantillonnage (la durée change, comme sur une MPC)."""
    if not semis:
        return x
    fr = Fraction(2 ** (-semis / 12)).limit_denominator(2000)
    return signal.resample_poly(x, fr.numerator, fr.denominator, axis=0)

def cut(x, start=None, length=None, fade=0.03, fade_in=0.0015):
    """Démarre à l'attaque (ou à start s), garde length s, fondu de fin en cosinus."""
    if start is None:
        a = np.abs(x).max(axis=1)
        i = int(np.argmax(a > a.max() * 0.04))
        start_i = max(0, i - int(0.002 * SR))
    else:
        start_i = int(start * SR)
    y = x[start_i:]
    if length:
        y = y[: int(length * SR)]
    y = y.copy()
    n_in = int(fade_in * SR)
    if n_in and start_i > 0:
        y[:n_in] *= np.linspace(0, 1, n_in)[:, None]
    n = min(len(y), int(fade * SR))
    if n > 1:
        y[-n:] *= (0.5 + 0.5 * np.cos(np.linspace(0, np.pi, n)))[:, None]
    return y

def filt(x, kind, freq, order=2):
    sos = signal.butter(order, freq, btype=kind, fs=SR, output="sos")
    return signal.sosfilt(sos, x, axis=0)

def shelf_air(x, gain_db=3.0, freq=6000):
    """Petit relevé des aigus (pour l'articulation sur haut-parleur de téléphone)."""
    hp = filt(x, "highpass", freq, 1)
    return x + hp * (10 ** (gain_db / 20) - 1)

def phone_loudness(x):
    """Sonie « haut-parleur de téléphone » : RMS max sur 100 ms après passe-haut 150 Hz (dB)."""
    y = filt(mono(x)[:, 0], "highpass", 150, 2)
    w = int(0.1 * SR)
    if len(y) < w:
        y = np.pad(y, (0, w - len(y)))
    p = np.convolve(y ** 2, np.ones(w) / w, mode="valid")
    return 10 * np.log10(p.max() + 1e-12)

def limiter(x, ceiling_db=-1.0, max_red_db=5.0):
    """Limiteur à anticipation (1,5 ms) : crête ≤ ceiling ; si trop de réduction, baisse le gain."""
    thr = 10 ** (ceiling_db / 20)
    peak = np.abs(x).max()
    if peak <= thr:
        return x
    if 20 * np.log10(peak / thr) > max_red_db:
        x = x * (thr * 10 ** (max_red_db / 20) / peak)
    a = np.abs(x).max(axis=1)
    g = np.minimum(1.0, thr / np.maximum(a, 1e-9))
    la = int(0.0015 * SR)
    # minimum glissant vers l'avant : la réduction commence avant la crête
    gmin = np.minimum.reduce([np.pad(g[k:], (0, k), constant_values=1.0) for k in range(la + 1)])
    rel = np.exp(-1 / (0.05 * SR))
    out = np.empty_like(gmin)
    cur = 1.0
    for i, v in enumerate(gmin):
        cur = v if v < cur else rel * cur + (1 - rel) * v
        out[i] = cur
    y = x * out[:, None]
    return y * min(1.0, thr / (np.abs(y).max() + 1e-12))

def balance(x, target_db):
    g = 10 ** ((target_db - phone_loudness(x)) / 20)
    return limiter(x * g)

# ---------------------------------------------------------------------------------------------
# Synthèse
# ---------------------------------------------------------------------------------------------
def note_hz(name):
    names = {"C": 0, "C#": 1, "Db": 1, "D": 2, "Eb": 3, "E": 4, "F": 5, "F#": 6, "G": 7, "Ab": 8,
             "A": 9, "Bb": 10, "B": 11}
    m = re.match(r"([A-G][#b]?)(-?\d)", name)
    midi = 12 * (int(m.group(2)) + 1) + names[m.group(1)]
    return 440.0 * 2 ** ((midi - 69) / 12)

def env_exp(n, tau):
    return np.exp(-np.arange(n) / (tau * SR))

def saw(phase):
    """Dent de scie à bande limitée (polyBLEP) à partir d'une phase en cycles."""
    t = phase % 1.0
    dt = np.gradient(phase)
    y = 2 * t - 1
    m1 = t < dt
    tt = t[m1] / dt[m1]
    y[m1] -= tt + tt - tt * tt - 1
    m2 = t > 1 - dt
    tt = (t[m2] - 1) / dt[m2]
    y[m2] -= tt * tt + tt + tt + 1
    return y

def svf_lowpass(x, cutoff, q=0.9):
    """Passe-bas résonant à état variable (TPT), coupure variable dans le temps."""
    g = np.tan(np.pi * np.clip(cutoff, 20, SR * 0.45) / SR)
    k = 1 / q
    out = np.empty_like(x)
    ic1 = ic2 = 0.0
    for i in range(len(x)):
        gi = g[i]
        a1 = 1 / (1 + gi * (gi + k))
        v3 = x[i] - ic2
        v1 = a1 * ic1 + gi * a1 * v3
        v2 = ic2 + gi * v1
        ic1 = 2 * v1 - ic1
        ic2 = 2 * v2 - ic2
        out[i] = v2
    return out

def synth_808(note, length=1.4):
    """808 : sinus avec chute de hauteur, saturation douce (harmoniques audibles sur téléphone), clic."""
    n = int(length * SR)
    t = np.arange(n) / SR
    f0 = note_hz(note)
    f = f0 * (1 + 1.6 * np.exp(-t / 0.014))
    ph = 2 * np.pi * np.cumsum(f) / SR
    body = np.sin(ph) * (np.exp(-t / 0.6) * 0.85 + 0.15 * np.exp(-t / 0.12))
    drive = 2.8
    y = np.tanh(drive * (body + 0.12 * body ** 2)) / np.tanh(drive)
    click = np.random.default_rng(8).standard_normal(n) * np.exp(-t / 0.003) * 0.25
    click = filt(click, "highpass", 1500, 2)
    y = filt(y + click, "lowpass", 2500, 2)
    return cut(y[:, None], start=0, fade=0.25)

def synth_bass(note, length=0.7):
    """Basse électro « pluck » : 2 dents de scie désaccordées + sous-octave carrée, filtre à enveloppe."""
    n = int(length * SR)
    t = np.arange(n) / SR
    f0 = note_hz(note)
    y = np.zeros(n)
    for det in (-0.07, 0.07):
        y += saw(np.cumsum(np.full(n, f0 * 2 ** (det / 12))) / SR) * 0.5
    sub = np.sign(np.sin(2 * np.pi * f0 / 2 * t)) * 0.35
    y += filt(sub, "lowpass", 400, 2)
    cutoff = 220 + 3200 * np.exp(-t / 0.085)
    y = svf_lowpass(y, cutoff, q=1.6)
    amp = np.minimum(1, t / 0.002) * (0.75 * np.exp(-t / 0.28) + 0.25 * np.exp(-t / 0.08))
    y = np.tanh(1.6 * y * amp) / np.tanh(1.6)
    return cut(y[:, None], start=0, fade=0.12)

def synth_chord(notes, length=1.6, bpm=124):
    """Accord « stab » house : supersaw (5 voix par note, étalées en stéréo), filtre à enveloppe,
    écho ping-pong en croche pointée."""
    n = int(0.62 * SR)
    t = np.arange(n) / SR
    L = np.zeros(n)
    R = np.zeros(n)
    rng = np.random.default_rng(124)
    dets = (-0.16, -0.08, 0.0, 0.08, 0.16)
    for note in notes:
        f0 = note_hz(note)
        for j, det in enumerate(dets):
            ph = rng.random() + np.cumsum(np.full(n, f0 * 2 ** (det / 12))) / SR
            v = saw(ph) / len(dets)
            pan = (j / (len(dets) - 1)) * 0.8 + 0.1
            L += v * (1 - pan)
            R += v * pan
    cutoff = 700 + 5200 * np.exp(-t / 0.11)
    amp = np.minimum(1, t / 0.003) * np.exp(-t / 0.22)
    L = svf_lowpass(L, cutoff, 0.8) * amp
    R = svf_lowpass(R, cutoff, 0.8) * amp
    dry = np.stack([L, R], axis=1)
    total = int(length * SR)
    out = np.zeros((total, 2))
    out[:n] += dry
    d = int(60 / bpm * 0.75 * SR)          # croche pointée
    fb = 0.38
    for k in range(1, 6):
        off = k * d
        if off >= total:
            break
        seg = dry[: total - off] * (fb ** k) * 0.55
        seg = filt(seg, "lowpass", 3500, 1)
        ch = k % 2                          # ping-pong
        out[off:off + len(seg), ch] += seg[:, ch] * 1.4
        out[off:off + len(seg), 1 - ch] += seg[:, 1 - ch] * 0.3
    out = filt(out, "highpass", 90, 2)
    return cut(out, start=0, fade=0.3)

def synth_zap(length=0.32):
    """Zap électrique : carré + FM, glissando descendant rapide."""
    n = int(length * SR)
    t = np.arange(n) / SR
    f = 110 + 2600 * np.exp(-t / 0.045)
    ph = np.cumsum(f) / SR
    mod = np.sin(2 * np.pi * ph * 2.01) * 2.2
    y = np.sign(np.sin(2 * np.pi * ph + mod)) * 0.6 + np.sin(2 * np.pi * ph * 0.5) * 0.4
    y = filt(y, "lowpass", 7000, 2) * np.exp(-t / 0.09) * np.minimum(1, t / 0.001)
    return cut(y[:, None], start=0, fade=0.06)

def piano_chord(spec, length=1.9):
    """Accord de piano Steinway (VCSL) : notes (échantillon, transposition, pan, gain)."""
    out = None
    for note, semis, pan, gain in spec:
        x = mono(load(vcsl_piano(note)))
        x = cut(pitch(x, semis), length=length + 0.1, fade=0.4)
        st = np.concatenate([x * (1 - pan), x * pan], axis=1) * gain * 2
        if out is None:
            out = np.zeros((int((length + 0.1) * SR), 2))
        m = min(len(out), len(st))
        out[:m] += st[:m]
    out = filt(out, "lowpass", 7500, 2)                # un peu « vinyle »
    out = np.tanh(out * 1.3) / 1.3
    return cut(out, start=0, length=length, fade=0.5)

# ---------------------------------------------------------------------------------------------
# Les kits : pad -> (fonction de rendu, niveau cible dB « téléphone »)
# Niveau de base -15 dB ; les sons secondaires un peu en dessous.
# ---------------------------------------------------------------------------------------------
B = -15.0

def fs(sid, **kw):
    return lambda: process(load(freesound(sid)), **kw)

def sp(name, **kw):
    return lambda: process(load(sonicpi(name)), **kw)

def process(x, start=None, length=None, fade=0.03, semis=0, hp=30, lp=None, st=False, air=0.0, gain=1.0):
    x = x if st else mono(x)
    x = cut(pitch(x, semis), start=start, length=length, fade=fade)
    if hp:
        x = filt(x, "highpass", hp, 2)
    if lp:
        x = filt(x, "lowpass", lp, 2)
    if air:
        x = shelf_air(x, air)
    if st:
        x = stereo(x)
    return x * gain

HIPHOP = {  # do mineur, ~90 bpm
    # rangée 1 : batterie de base
    "kick":      (fs(509597, length=0.42, fade=0.08, hp=28), B + 1),
    "snare":     (fs(509601, length=0.42, fade=0.12, hp=90), B + 1),
    "clap":      (fs(561113, length=0.45, fade=0.15, hp=200), B),
    "hat":       (fs(45664, length=0.22, fade=0.08, hp=500), B - 4),
    # rangée 2 : batterie bis
    "kick2":     (fs(131336, length=0.38, fade=0.08, hp=28), B + 1),
    "rim":       (fs(132418, length=0.38, fade=0.18, hp=150), B - 2),
    "openhat":   (fs(104230, length=0.75, fade=0.25, hp=400), B - 4),
    "shaker":    (fs(792505, length=0.36, fade=0.1, hp=600), B - 5),
    # rangée 3 : basses 808 accordées (do mineur)
    "808_c":     (lambda: synth_808("C2"), B + 1),
    "808_eb":    (lambda: synth_808("Eb2"), B + 1),
    "808_f":     (lambda: synth_808("F2"), B + 1),
    "808_g":     (lambda: synth_808("G2"), B + 1),
    # rangée 4 : accords de piano, cuivres, cymbale
    "piano_cm":  (lambda: piano_chord([("C3", 0, 0.5, 0.8), ("D4", 1, 0.35, 0.75), ("G#4", -1, 0.6, 0.7),
                                       ("A#4", 0, 0.45, 0.65)]), B),
    "piano_ab":  (lambda: piano_chord([("G#2", 0, 0.5, 0.8), ("C4", 0, 0.35, 0.75), ("D4", 1, 0.6, 0.7),
                                       ("G#4", -1, 0.45, 0.65)]), B),
    "horn":      (fs(350433, start=0.66, length=0.5, fade=0.12, semis=2, hp=120, st=True), B),
    "crash":     (sp("drum_splash_hard", length=1.7, fade=0.9, hp=300), B - 3),
    # rangée 5 : platine (scratchs, arrêt de disque) et coup d'orchestre
    "scratch":   (fs(71853, length=0.45, fade=0.05, hp=80), B),
    "scratch2":  (fs(208759, length=0.71, fade=0.05, hp=80), B),
    "vinylstop": (fs(881747, length=0.85, fade=0.1, hp=60), B - 1),
    "orchhit":   (fs(570804, length=1.1, fade=0.45, semis=3, hp=80), B),
    # rangée 6 : voix et effets rigolos
    "yeah":      (fs(457917, length=1.3, fade=0.2, hp=120), B - 1),
    "hey":       (fs(57204, length=0.8, fade=0.15, hp=120), B - 1),
    "snap":      (fs(158615, length=0.25, fade=0.08, hp=300), B - 3),
    "airhorn":   (fs(581334, length=1.25, fade=0.25, hp=200, st=True), B - 2),
}

ELECTRO = {  # la mineur, 124 bpm
    # rangée 1 : batterie de base (909)
    "kick":      (fs(145775, length=0.46, fade=0.1, hp=28), B + 1),
    "clap":      (fs(239906, length=0.42, fade=0.15, hp=200), B),
    "snare":     (fs(172122, length=0.4, fade=0.12, hp=120), B),
    "hat":       (sp("hat_gem", length=0.13, fade=0.05, hp=600), B - 4),
    # rangée 2 : batterie bis et cymbales
    "kick2":     (sp("bd_tek", length=0.3, fade=0.08, hp=28), B + 1),
    "openhat":   (fs(414971, length=0.55, fade=0.2, hp=500), B - 4),
    "ride":      (sp("ride_tri", length=1.5, fade=0.9, hp=300), B - 5),
    "crash":     (fs(743638, length=1.0, fade=0.5, hp=300), B - 3),
    # rangée 3 : basses accordées (la mineur : fondamentales des accords la, do, fa, sol)
    "bass_a":    (lambda: synth_bass("A1"), B + 1),
    "bass_c":    (lambda: synth_bass("C2"), B + 1),
    "bass_f":    (lambda: synth_bass("F2"), B + 1),
    "bass_g":    (lambda: synth_bass("G2"), B + 1),
    # rangée 4 : accords (la mineur – fa – do – sol)
    "chord_am":  (lambda: synth_chord(["A3", "C4", "E4", "A4"]), B),
    "chord_f":   (lambda: synth_chord(["F3", "A3", "C4", "F4"]), B),
    "chord_c":   (lambda: synth_chord(["G3", "C4", "E4", "G4"]), B),
    "chord_g":   (lambda: synth_chord(["G3", "B3", "D4", "G4"]), B),
    # rangée 5 : effets
    "laser":     (fs(361471, length=0.9, fade=0.3, hp=100), B - 2),
    "zap":       (lambda: synth_zap(), B - 2),
    "riser":     (fs(685256, length=2.2, fade=0.06, hp=80, st=True), B - 2),
    "boom":      (sp("perc_impact1", length=1.0, fade=0.4, hp=35), B),
    # rangée 6 : voix et percus rigolotes
    "robot":     (fs(131006, length=1.5, fade=0.15, hp=120), B - 1),
    "hey":       (fs(639864, length=0.8, fade=0.15, hp=150), B - 1),
    "blip":      (sp("elec_ping", length=0.21, fade=0.05, hp=200), B - 4),
    "cowbell":   (fs(519303, length=0.5, fade=0.25, hp=300), B - 4),
}

def encode(x, dst):
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    tmp = dst + ".tmp.wav"
    sf.write(tmp, np.clip(x, -1, 1), SR, subtype="PCM_16")
    q = "5" if x.shape[1] == 2 else "6"
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-c:a", "libvorbis", "-q:a", q,
                    "-map_metadata", "-1", dst], check=True)
    os.remove(tmp)

def main():
    keep_wav = "--wav" in sys.argv
    report = {}
    for kit, pads in (("hiphop", HIPHOP), ("electro", ELECTRO)):
        outdir = os.path.join(ASSETS, kit)
        for name, (render, level) in pads.items():
            x = balance(render(), level)
            encode(x, os.path.join(outdir, f"{name}.ogg"))
            if keep_wav:
                os.makedirs(os.path.join(RENDER, kit), exist_ok=True)
                sf.write(os.path.join(RENDER, kit, f"{name}.wav"), x, SR, subtype="PCM_16")
            report[f"{kit}/{name}"] = (len(x) / SR, x.shape[1], 20 * np.log10(np.abs(x).max()), phone_loudness(x))
            print(f"{kit:8s} {name:10s} {len(x)/SR:5.2f}s ch={x.shape[1]} peak={report[f'{kit}/{name}'][2]:6.2f} dBFS "
                  f"phone={report[f'{kit}/{name}'][3]:6.1f} dB", flush=True)
    print("OK")

if __name__ == "__main__":
    main()
