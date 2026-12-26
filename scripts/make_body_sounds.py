"""« Le voyage dans le corps » : les sons des touchers, montés à partir de vrais enregistrements libres (CC0).

Chaque son suit ce que montre l'écran à l'instant du toucher (voir audio/BodySfx.kt) : pomme croquée puis mâchée, gorge qui
avale, ventre qui gargouille, gouttes d'or, sang qui file, globules qui rient, cœur, souffle, idées.

Sources, à poser telles quelles dans le dossier donné (liens et auteurs : CREDITS-ASSETS.md) :
  apple_bite_0.ogg ; crunch_1_0.ogg … crunch_6_0.ogg ; crunch.1.ogg … crunch.7.ogg ; slime_01.ogg … splash_15.ogg, bubble_*, loop_*
  Drink_01.wav … Drink_06.wav ; swallow-01.flac … ; bubbles-single1..3.wav ; bubbles.wav ; pop1..3.ogg
  human_heart.flac ; ghostbreath.flac ; balloon_inflate.flac
Le vibraphone et l'arbre à clochettes viennent de res/raw (sfx_mn_music_*, sfx_mn_recog_*).

Usage : python scripts/make_body_sounds.py <dossier des sources> <dossier de sortie>      (numpy, scipy ; ffmpeg dans le PATH)
"""
import glob
import os
import subprocess
import sys

import numpy as np
from scipy.signal import bilinear_zpk, butter, fftconvolve, find_peaks, sosfilt, sosfiltfilt, zpk2sos

R = 44100
SRC, OUT = sys.argv[1], sys.argv[2]
RAW = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res", "raw")
FILES = {os.path.basename(p): p for p in glob.glob(os.path.join(SRC, "**", "*.*"), recursive=True) if "__MACOSX" not in p}
os.makedirs(OUT, exist_ok=True)
rng = np.random.default_rng(11)
_cache = {}


def load(name, a=0.0, b=None):
    """Le fichier [name], de [a] à [b] secondes, crête à 1, sans grondement continu."""
    if name not in _cache:
        p = FILES.get(name) or os.path.join(RAW, name)
        x = np.frombuffer(subprocess.run(["ffmpeg", "-v", "error", "-i", p, "-f", "f32le", "-ac", "1", "-ar", str(R), "-"], capture_output=True, check=True).stdout, np.float32).astype(float)
        _cache[name] = x
    x = _cache[name][int(a * R):None if b is None else int(b * R)].copy()
    return x / (np.abs(x).max() + 1e-9)


def filt(x, kind, f, o=2): return sosfilt(butter(o, np.array(f) / (R / 2), kind, output="sos"), x)
def lp(x, f, o=2): return filt(x, "low", f, o)
def hp(x, f, o=2): return filt(x, "high", f, o)
def bp(x, a, b, o=2): return filt(x, "band", [a, b], o)
def speed(x, r): return np.interp(np.arange(0, len(x) - 1, r), np.arange(len(x)), x)
def fade(x, i=0.004, o=0.03):
    x = x.copy(); a = min(len(x), int(i * R)); b = min(len(x), int(o * R)); x[:a] *= np.linspace(0, 1, a); x[len(x) - b:] *= np.linspace(1, 0, b) ** 1.5; return x
def tame(x, k=2.5): return np.tanh(x / (np.abs(x).max() + 1e-9) * k) / np.tanh(k)       # les pointes s'arrondissent, le corps remonte
def curve(n, pts): t = np.arange(n) / R; return np.interp(t, [p[0] for p in pts], [p[1] for p in pts])
def silence(t): return np.zeros(int(R * t))
def add(y, x, at, k=1.0):
    i = int(at * R); m = min(len(x), len(y) - i)
    if m > 0: y[i:i + m] += k * x[:m]
def room(x, t=0.18, wet=0.18, tone=1800):
    """Une petite cavité douce autour du son."""
    n = int(R * t); ir = lp(rng.standard_normal(n), tone) * np.exp(-np.arange(n) / n * 5); ir /= np.sqrt((ir ** 2).sum()); return np.concatenate([x, np.zeros(n)]) + wet * np.concatenate([fftconvolve(x, ir), [0.0]])
def sweep(x, pts, width=1.2):
    """Passe-bande dont le centre se promène : [pts] = (seconde, hertz)."""
    n = len(x); y = np.zeros(n); w = 2048; win = np.hanning(w); c = curve(n, pts); f = np.fft.rfftfreq(w, 1 / R)
    for i in range(0, n - w, w // 4): g = np.exp(-(np.log2(np.maximum(f, 20) / c[i + w // 2]) / width) ** 2); y[i:i + w] += np.fft.irfft(np.fft.rfft(x[i:i + w] * win) * g) * win / 1.5
    return y
def grains(x, t, size=0.16):
    """Une matière continue de [t] secondes tirée d'un court enregistrement de souffle : grains fondus, pris au hasard."""
    n = int(size * R); y = np.zeros(int(t * R) + 2 * n); win = np.sin(np.pi * np.arange(n) / n)
    for i in range(0, len(y) - n, n // 2): j = rng.integers(0, len(x) - n); g = x[j:j + n]; y[i:i + n] += g / (np.sqrt((g ** 2).mean()) + 1e-6) * win
    return y[n:n + int(t * R)]


_z, _p, _k = bilinear_zpk([0] * 4, [-2 * np.pi * f for f in (20.6, 20.6, 12194, 12194, 107.7, 737.9)], (2 * np.pi * 12194) ** 2, R)
_A = zpk2sos(_z, _p, _k)
def loud(x):
    """Niveau ressenti (dB pondérés A) des 100 ms les plus fortes."""
    def raw(v): n = R // 10; c = np.cumsum(np.concatenate([np.zeros(n), sosfilt(_A, v) ** 2, np.zeros(n)])); return 10 * np.log10(((c[n:] - c[:-n]) / n).max() + 1e-12)
    return raw(x) - raw(np.sin(2 * np.pi * 1000 * np.arange(R) / R)) - 3.01


COUNT = {}
def save(name, x, level, low=70):
    x = fade(hp(x, low), 0.002, 0.04)
    for _ in range(6): x = x * 10 ** ((level - loud(x)) / 20); x = np.where(np.abs(x) > 0.6, np.sign(x) * (0.6 + 0.28 * np.tanh((np.abs(x) - 0.6) / 0.28)), x)   # les pointes plient, le niveau reste
    COUNT[name] = COUNT.get(name, 0) + 1; key = name if COUNT[name] == 1 else f"{name}_{COUNT[name]}"
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(R), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "4", f"{OUT}/sfx_bd_{key}.ogg"], input=x.astype("<f4").tobytes(), check=True)
    print(f"{key:12s} {len(x) / R:4.2f} s  {loud(x):6.1f} dB  crête {np.abs(x).max():.2f}")


# --- la bouche : les dents se ferment 0,2 s après le toucher. Première bouchée franche, puis ça croque, puis ça mâche, plus mouillé
def crunch(name, a, b, r=1.0, k=2.2): return fade(tame(hp(speed(load(name, a, b), r), 120), k), 0.003, 0.06)
def bite(main, second, at, wet):
    y = silence(0.85); add(y, main, 0.05); add(y, second, 0.05 + at, 0.55); add(y, lp(main, 420, 3), 0.05, 0.9); add(y, lp(crunch(wet, 0.02, 0.4, 0.9), 4500), 0.24, 0.20); return room(y, 0.12, 0.10, 3000)
save("bite", bite(crunch("apple_bite_0.ogg", 0.16, 0.66, 1.15), crunch("crunch_6_0.ogg", 0.18, 0.70), 0.03, "slime_02.ogg"), -17.5)
save("bite", bite(crunch("crunch.2.ogg", 0.38, 0.86), crunch("apple_bite_0.ogg", 0.33, 0.70, 1.10), 0.05, "slime_05.ogg"), -17.5)
save("bite", bite(crunch("crunch_6_0.ogg", 0.17, 0.70, 0.94), crunch("crunch.5.ogg", 0.33, 0.62), 0.08, "slime_16.ogg"), -17.5)
for n, a, b, w in (("crunch.3.ogg", 0.20, 0.52, "slime_05.ogg"), ("crunch.7.ogg", 0.18, 0.44, "slime_02.ogg"), ("crunch_2_0.ogg", 0.34, 0.69, "slime_08.ogg"), ("crunch.4.ogg", 0.13, 0.36, "slime_16.ogg")):
    y = silence(0.55); add(y, crunch(n, a, b), 0.06); add(y, lp(crunch(n, a, b), 400, 3), 0.06, 0.8); add(y, crunch(w, 0.03, 0.4, 0.85), 0.16, 0.32); save("munch", room(lp(y, 7000), 0.10, 0.10, 2500), -19.5)
for n, a, b, w in (("crunch.3.ogg", 0.21, 0.40, "slime_14.ogg"), ("crunch.6.ogg", 0.19, 0.42, "slime_05.ogg"), ("crunch_5_0.ogg", 0.20, 0.40, "slime_08.ogg"), ("crunch.7.ogg", 0.20, 0.38, "slime_16.ogg"), ("crunch_3_0.ogg", 0.28, 0.48, "slime_02.ogg")):
    y = silence(0.50); add(y, lp(crunch(n, a, b, 0.86), 3200), 0.06, 0.8); add(y, lp(crunch(w, 0.02, 0.42, 0.72, 3.0), 2600), 0.09, 0.85); save("chew", room(y, 0.09, 0.14, 1500), -21.0)

# --- la gorge : une vraie gorgée, un « gloup » rond, et la vague qui l'emmène
def bubble(name, r, top=2400, a=0.0, b=None): return fade(lp(hp(speed(load(name, a, b), r), 60), top, 3), 0.004, 0.05)
for n, a, b, r, bub, br in (("Drink_04.wav", 0.06, 0.40, 0.88, "bubble_02.ogg", 0.62), ("Drink_02.wav", 0.07, 0.36, 0.90, "bubbles-single1.wav", 0.60), ("swallow-01.flac", 0.02, 0.22, 0.95, "bubble_02.ogg", 0.54), ("Drink_03.wav", 0.02, 0.30, 0.95, "bubbles-single2.wav", 0.66)):
    y = silence(1.35); add(y, lp(tame(hp(speed(load(n, a, b), r), 150), 2.0), 3800), 0.0, 0.9); add(y, bubble(bub, br, 1500), 0.17, 0.75)
    wave = lp(load("loop_water_03.ogg", 0.4, 1.9), 3000); wave = sweep(wave, [(0, 900), (0.9, 320)], 0.7); add(y, wave / np.abs(wave).max() * curve(len(wave), [(0, 0), (0.18, 1), (0.95, 0)]), 0.28, 0.30); save("gulp", room(y, 0.16, 0.22, 1100), -20.0)

# --- l'estomac : la compote tourne 3,5 s ; de gros gargouillis ronds, comme derrière un coussin
GLUG = (("bubble_01.ogg", 0.05, 0.36), ("bubble_01.ogg", 0.17, 0.62), ("bubble_02.ogg", 0.02, 0.27), ("bubbles-single1.wav", 0.0, None), ("bubbles-single2.wav", 0.0, 0.17), ("bubbles-single2.wav", 0.15, None), ("bubbles.wav", 0.08, 0.36), ("bubbles-single3.wav", 0.14, None))
for v in range(4):
    y = silence(3.4); t = 0.02
    while t < 2.75:
        n, a, b = GLUG[rng.integers(len(GLUG))]; r = rng.uniform(0.34, 0.62); g = bubble(n, r, 1300, a, b); g /= np.abs(g).max(); add(y, g, t, rng.uniform(0.45, 1.0)); t += rng.choice([0.13, 0.17, 0.24, 0.38]) * rng.uniform(0.85, 1.2)
    bed = lp(speed(load("loop_bubbles_1.ogg", 0.2 * v, 3.4), 0.5), 650, 3); add(y, bed / np.abs(bed).max(), 0, 0.30); y = lp(y, 1500) + 0.8 * bp(y, 170, 420); save("belly", room(y * curve(len(y), [(0, 0.9), (0.4, 1), (2.2, 0.85), (3.3, 0)]), 0.2, 0.25, 700), -22.0, 90)

# --- l'intestin : les gouttes d'or filent vers les parois et s'y posent en étoiles
for v in range(3):
    y = silence(3.3); t = 0.0; k = 0; notes = [0, 4, 7, 9, 12, 16, 19]
    while t < 2.7:
        n = ("splash_09.ogg", "splash_10.ogg", "bubble_02.ogg")[k % 3]; r = 2 ** (notes[(k * 3 + v) % 7] / 12) * (0.80 if k % 3 < 2 else 1.3); d = fade(hp(speed(load(n), r), 250), 0.002, 0.05); add(y, d / np.abs(d).max(), t, rng.uniform(0.35, 0.8) * (1 - 0.18 * t)); t += 0.11 + 0.05 * t + 0.09 * rng.random(); k += 1
    for t in (0.55, 1.25, 2.0): add(y, load(f"sfx_mn_recog_{1 + (v + int(t * 2)) % 4}.ogg"), t + 0.1 * rng.random(), 0.13)
    save("drops", room(y, 0.4, 0.22, 4500), -22.0, 180)

# --- le sang : une poussée, le courant file autour du sous-marin
for v in range(3):
    w = load("loop_water_02.ogg", 0.6 + 1.7 * v, 2.6 + 1.7 * v); w = sweep(w, [(0, 260), (0.45, 1000 + 150 * v), (1.8, 280)], 0.9); w = w / np.abs(w).max() * curve(len(w), [(0, 0), (0.30, 1), (0.7, 0.75), (1.75, 0)]) ** 1.3; y = silence(2.0); add(y, w, 0)
    b = bubble("loop_bubbles_02.ogg", 0.8, 1600, 0.8 * v, 0.8 * v + 1.2); add(y, b * curve(len(b), [(0, 0), (0.3, 1), (1.4, 0)]), 0.1, 0.5); save("flow", room(y, 0.25, 0.2, 900), -22.0)

# --- un globule touché : il saute, fait un tour et rit, en trois petites bulles qui grimpent (jamais de voix)
for v, (r0, step, gap) in enumerate(((1.00, 1.22, 0.085), (1.12, 1.18, 0.095), (0.92, 1.26, 0.080), (1.05, 1.15, 0.075), (1.18, 1.20, 0.100))):
    y = silence(0.62); p = load(f"pop{1 + v % 3}.ogg", (0.10, 0.09, 0.07)[v % 3]); add(y, fade(lp(p, 5000)), 0.0, 0.40)
    for k in range(3 + v % 2): g = bubble("bubble_02.ogg", r0 * step ** k, 3800, 0.10, 0.27); add(y, g / np.abs(g).max(), 0.03 + gap * k, 0.95 - 0.16 * k)
    save("cell", room(y, 0.12, 0.12, 3500), -20.5, 140)

# --- le cœur : de vrais battements ; un peu de chaleur en plus pour que les petits haut-parleurs les rendent
h = load("human_heart.flac", 0, 40); low = sosfiltfilt(butter(2, [30 / (R / 2), 220 / (R / 2)], "band", output="sos"), h); e = np.sqrt(np.convolve(low ** 2, np.ones(2205) / 2205, "same")); pk, _ = find_peaks(e, distance=int(0.25 * R), height=0.15 * np.percentile(e, 99.5)); big = [p for p in pk if e[p] > 0.6 * np.percentile(e, 99.5) and p > R and p < len(h) - R]
def beat(p, r, k):
    x = h[p - int(0.06 * R):p + int(0.20 * R)]; x = lp(speed(x, r), 420, 3); x = x / np.abs(x).max(); warm = np.tanh(x * k); y = fade(0.55 * x + 0.75 * lp(warm, 700), 0.012, 0.09); return y
for v in range(4): save("lub", room(beat(big[2 + v * 3], 1.35, 3.0), 0.10, 0.12, 500), -26.0, 45)
for v in range(4): save("dub", room(beat(big[3 + v * 3], 1.85, 2.6)[:int(0.15 * R)], 0.08, 0.10, 600), -30.0, 55)

# --- les poumons : l'air entre (clair, qui monte), l'air sort (chaud, qui descend) ; l'écran règle le volume sur le mouvement
air = load("balloon_inflate.flac", 0.3, 1.8); breath = speed(load("ghostbreath.flac", 0.6, 2.9), 2.0)
for v in range(3): a = grains(air, 2.8); b = grains(breath, 2.8); c = 1450 + 120 * v; x = sweep(a * 0.35 + b, [(0, c * 0.75), (2.0, c * 1.5)], 0.62) + 0.35 * sweep(a, [(0, 3000), (2, 4200)], 0.4); save("in", x, -25.0, 200)
for v in range(3): b = grains(breath, 2.8); c = 900 - 70 * v; x = sweep(b, [(0, c * 1.35), (2.0, c * 0.7)], 0.68) + 0.22 * sweep(b, [(0, 2500), (2, 1700)], 0.4); save("out", x, -25.0, 130)

# --- le cerveau : les idées courent sur les plis et s'allument ; vibraphone doux et clochettes
def vibe(semi): return speed(load("sfx_mn_music_1.ogg"), 2 ** (semi / 12))
for tune in ([0, 4, 7, 12, 9, 14, 16], [0, 7, 4, 9, 12, 16, 12], [4, 7, 12, 9, 16, 14, 19]):
    y = silence(3.4); t = 0.0
    for k, s in enumerate(tune): add(y, vibe(s), t, 0.85 - 0.07 * k); t += (0.13, 0.13, 0.15, 0.24, 0.17, 0.20, 0.3)[k]
    for k in range(4): add(y, load(f"sfx_mn_recog_{1 + (k + tune[1]) % 4}.ogg"), 0.35 + 0.52 * k, 0.24 - 0.04 * k)
    save("idea", room(y, 0.7, 0.25, 5000), -20.5, 120)

# --- le sous-marin part (l'hélice brasse l'eau, les bulles montent) et arrive (deux notes douces)
for v in range(2):
    w = load("loop_water_02.ogg", 1.0 + 2.2 * v, 3.6 + 2.2 * v); w = sweep(w, [(0, 240), (1.1, 1300), (2.5, 420)], 0.9); y = silence(2.7); add(y, w / np.abs(w).max() * curve(len(w), [(0, 0), (0.7, 1), (2.5, 0)]), 0, 0.75); b = bubble("loop_bubbles_02.ogg", 1.0, 3000, 1.2 * v, 1.2 * v + 2.4); add(y, b * curve(len(b), [(0, 1), (0.8, 0.8), (2.3, 0)]), 0.03, 0.9); save("go", room(y, 0.3, 0.2, 1200), -21.5, 90)
for a, b in ((7, 12), (4, 12)): y = silence(1.5); add(y, vibe(a), 0, 0.8); add(y, vibe(b), 0.16, 0.8); add(y, bubble("bubble_02.ogg", 1.0, 2600), 0.0, 0.20); save("land", room(y, 0.5, 0.22, 4000), -22.0, 120)
