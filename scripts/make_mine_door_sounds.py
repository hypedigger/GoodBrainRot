# -*- coding: utf-8 -*-
"""
« Mine de rien » — trois propositions pour la porte qui s'ouvre : la voie est libre. De vrais enregistrements seulement, montés :
pierre et bois (Kenney, Impact Sounds, CC0), gravier (Freesound 138343, Tdude9000, CC BY 3.0), porte de bois (Freesound 216881,
CastIronCarousel, CC0), guitare, vibraphone, piano et glockenspiel du jeu de concert (bibliothèques CC0,
scripts/build_concert_samples.py).

    python scripts/make_mine_door_sounds.py --kenney DOSSIER --gravel 138343.wav --concert DOSSIER --out DOSSIER    -> mine_porte_1..3.mp3, à écouter
                                            --ogg N   -> écrit aussi sfx_mi_way.ogg avec la proposition N

La première est en service (MineSounds.OPEN).
"""
import argparse
import subprocess
from pathlib import Path

import numpy as np
from scipy.signal import butter, fftconvolve, sosfiltfilt

ap = argparse.ArgumentParser()
ap.add_argument("--kenney", type=Path, required=True)
ap.add_argument("--gravel", type=Path, required=True)
ap.add_argument("--concert", type=Path, required=True)
ap.add_argument("--out", type=Path, required=True)
ap.add_argument("--ogg", type=int, default=0)
A = ap.parse_args()
A.out.mkdir(parents=True, exist_ok=True)
R = 44100
APP = Path(__file__).resolve().parent.parent / "app/src/main"


def rd(f, rate=1.0, a=0.0, b=None):
    """La prise [f], de [a] à [b] secondes, jouée [rate] fois plus vite."""
    x = np.frombuffer(subprocess.run(["ffmpeg", "-v", "error", "-i", str(f), "-ac", "1", "-ar", str(R), "-f", "f32le", "-"], capture_output=True, check=True).stdout, "<f4").astype(float)
    x = x[int(a * R):int(b * R) if b else None]
    n = int(len(x) / rate)
    x = np.interp(np.arange(n) * rate, np.arange(len(x)), x)
    return x / np.abs(x).max()


def filt(x, f, kind): return sosfiltfilt(butter(2, f, kind, fs=R, output="sos"), x)
def lp(x, f): return filt(x, f, "low")
def hp(x, f): return filt(x, f, "high")
def fade(x, a=.004, b=.08):
    x = x.copy(); n, m = int(a * R), min(len(x) // 2, int(b * R)); x[:n] *= np.linspace(0, 1, n); x[-m:] *= np.linspace(1, 0, m) ** 1.5; return x
def shape(x, pts): return x * np.interp(np.linspace(0, 1, len(x)), [p[0] for p in pts], [p[1] for p in pts])
def mix(sec, *p):
    y = np.zeros(int(sec * R))
    for at, x, g in p:
        i = int(at * R); n = min(len(x), len(y) - i); y[i:i + n] += g * x[:n]
    return y
def cave(x, wet=.16):
    """La galerie autour du son : la résonance d'un vrai choc de mine, étirée."""
    ir = lp(rd(A.kenney / "impactMining_003.ogg", .45), 2600); ir = ir[int(.03 * R):]; ir = fade(ir, .002, .4); ir /= np.sqrt((ir ** 2).sum())
    y = fftconvolve(hp(x, 180), ir)[:len(x)]; return x + wet * y / (np.abs(y).max() + 1e-9) * np.abs(x).max() * 1.6
def kenney(n, rate=1.0): return rd(A.kenney / f"{n}.ogg", rate)
def note(inst, midi, sec):
    """Une vraie note de l'instrument : la prise la plus proche, menée à la hauteur [midi]."""
    m = min((int(f.name.split("_")[0]) for f in (A.concert / inst).glob("*_1_1.wav")), key=lambda k: abs(k - midi))
    return fade(rd(A.concert / inst / f"{m}_1_1.wav", 2 ** ((midi - m) / 12))[:int(sec * R)], .001, sec * .45)
def gravel(rate, a, b, f): return fade(lp(rd(A.gravel, rate, a, b), f), .06, .25)


def pierre():
    """1 : la dalle glisse, se cale, et la guitare s'ouvre vers le haut."""
    drag = shape(gravel(.62, .35, 1.0, 1500), [(0, .3), (.35, 1), (.8, .8), (1, .1)])
    gs = (55, 60, 64, 67, 72, 76)
    return mix(2.7, (0, fade(lp(kenney("impactMining_001", .8), 2400)), .42), (.04, drag, .95), (.86, fade(lp(kenney("impactSoft_heavy_001", .7), 1500)), .75),
               *[(.90 + .075 * i, note("nylon", m, 1.7), .27 + .025 * i) for i, m in enumerate(gs)])


def bois():
    """2 : le loquet, la porte de bois qui tourne, puis trois lames de vibraphone."""
    creak = shape(lp(rd(APP / "res/raw/sfx_tr_door.ogg", 1.12, .42, 1.75), 3400), [(0, .5), (.3, 1), (.75, .8), (1, 0)])
    return mix(2.6, (0, fade(kenney("impactMetal_light_002", .62)), .55), (.075, fade(kenney("impactWood_medium_001", .8)), .80), (.13, fade(creak, .03, .2), .85), (1.02, fade(lp(kenney("impactWood_heavy_002", .72), 1800)), .75),
               (.80, note("vibes", 67, 1.7), .22), (.95, note("vibes", 72, 1.6), .23), (1.12, note("vibes", 76, 1.45), .25), (1.12, note("vibes", 67, 1.4), .12))


def cloche():
    """3 : la cloche de la mine, deux coups pour dire « allez-y », sur les cailloux qui s'écartent ; un accord de piano la porte."""
    peb = shape(gravel(.85, .85, 1.75, 2600), [(0, 1), (.4, .7), (1, 0)])
    def bell(to, s): return mix(1.9, (0, fade(kenney("impactBell_heavy_000", 2 ** ((to - 66.42) / 12)), .001, .5), .55), (0, note("glock", to + 12, 1.6), .22 * s), (0, note("vibes", to, 1.8), .3))
    return mix(2.6, (0, lp(kenney("impactMining_002", .9), 2000), .55), (.05, peb, .60), (.30, bell(67, 1), .62), (.62, bell(72, 1), .80), *[(.62 + .012 * i, note("piano", m, 1.9), .20) for i, m in enumerate((48, 60, 64, 67))])


def loud(f):
    e = subprocess.run(["ffmpeg", "-i", str(f), "-af", "ebur128", "-f", "null", "-"], capture_output=True, text=True).stderr; return float(e.split("I:")[-1].split("LUFS")[0])
def write(x, f, *codec): subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "f32le", "-ar", str(R), "-ac", "1", "-i", "-", "-map_metadata", "-1", *codec, str(f)], input=x.astype("<f4").tobytes(), check=True)


ref = -16.9      # (la sonie du premier son de porte)
for k, make in enumerate((pierre, bois, cloche), 1):
    x = fade(cave(hp(make(), 60)), .002, .5); x /= np.abs(x).max(); f = A.out / f"mine_porte_{k}.mp3"
    for _ in range(3):      # (aussi fort à l'oreille que le son actuel, sans écrêter)
        write(x, f, "-c:a", "libmp3lame", "-q:a", "2"); x = x * 10 ** ((ref - loud(f)) / 20); p = np.abs(x).max(); x = np.where(np.abs(x) > .7, np.sign(x) * (.7 + .25 * np.tanh((np.abs(x) - .7) / .25)), x)
    write(x, f, "-c:a", "libmp3lame", "-q:a", "2")
    if A.ogg == k: write(x, APP / "res/raw/sfx_mi_way.ogg", "-c:a", "libvorbis", "-q:a", "5")
    print(f.name, make.__name__, f"{len(x) / R:.2f} s, sonie {loud(f):.1f} (actuel {ref:.1f}), crete {np.abs(x).max():.2f}")
