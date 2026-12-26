"""Sounds of the letter game: real recordings only (Freesound CC0, see the numbers below, and the CC0 instruments of assets/concert).

python scripts/make_words_sounds.py <folder with the Freesound previews, named by number> <output folder> [app]
Needs numpy, scipy and ffmpeg. Writes one mp3 per sound to listen to, and mix.mp3: twenty seconds of play.
With "app", also writes the same sounds as res/raw/sfx_wo_*.ogg.
"""
import os, subprocess, sys
import numpy as np
from scipy.signal import butter, sosfilt, resample_poly, fftconvolve

R = 44100; SRC, OUT = sys.argv[1:3]; os.makedirs(OUT, exist_ok=True); rng = np.random.default_rng(4)
BAND = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "app/src/main/assets/concert")


def load(p, a=0., d=None):
    c = ["ffmpeg", "-loglevel", "error", "-i", p, "-ac", "1", "-ar", str(R), "-f", "f32le", "-"]
    x = np.frombuffer(subprocess.run(c, capture_output=True, check=True).stdout, np.float32).astype(float)
    return x[int(a * R):int((a + d) * R) if d else None].copy()


def fade(x, a=.003, b=.04):
    x = x.copy(); n, m = max(1, int(a * R)), min(len(x), max(1, int(b * R))); x[:n] *= np.linspace(0, 1, n)[:len(x)]; x[-m:] *= np.linspace(1, 0, m) ** 1.5; return x


def attack(x):
    """Cuts what comes before the strike: a touch must be heard at once."""
    i = np.argmax(abs(x) > .16 * abs(x).max()); return x[max(0, i - int(.0015 * R)):]


def fs(i, a=0., d=None, peak=1., out=.04):
    x = fade(attack(load(f"{SRC}/{i}.mp3", a, d)), .001, out); return x / (abs(x).max() + 1e-9) * peak


def tune(x, semis):
    """Plays a recording faster or slower, like a tape: a small change keeps it natural."""
    n = 2 ** (semis / 12); t = np.arange(0, len(x) - 1, n); return np.interp(t, np.arange(len(x)), x)


def band(x, lo=None, hi=None, o=2):
    if lo: x = sosfilt(butter(o, lo / (R / 2), "high", output="sos"), x)
    if hi: x = sosfilt(butter(o, hi / (R / 2), "low", output="sos"), x)
    return x


NOTES = {}
def note(inst, midi, peak=1., d=1.2, soft=False):
    """A note of the app's own recorded instruments, from the nearest sample."""
    if inst not in NOTES: NOTES[inst] = sorted({int(f.split("_")[0]) for f in os.listdir(f"{BAND}/{inst}") if f[0].isdigit()})
    m = min(NOTES[inst], key=lambda q: abs(q - midi)); layer = 1
    x = attack(load(f"{BAND}/{inst}/{m}_{layer}_1.ogg")) if inst not in ("clarinet", "accordion") else load(f"{BAND}/{inst}/{m}_{layer}_1.ogg"); x = tune(x, midi - m)[:int(d * R)]; x = fade(x, .001, min(.35, d * .4)); return x / (abs(x).max() + 1e-9) * peak


def drum(n, peak=1.): x = attack(load(f"{BAND}/drums/{n}.ogg")); return fade(x, .001, .1) / (abs(x).max() + 1e-9) * peak


class Mix:
    def __init__(s, d): s.y = np.zeros(int(d * R))
    def add(s, x, at=0., k=1.):
        i = int(at * R); n = min(len(x), len(s.y) - i)
        if n > 0: s.y[i:i + n] += x[:n] * k
        return s


ROOM = band(rng.standard_normal(int(.55 * R)), 250, 5200) * np.exp(-np.arange(int(.55 * R)) / R / .11); ROOM[:int(.009 * R)] = 0; ROOM /= np.sqrt((ROOM ** 2).sum())
def room(y, wet=.10): z = np.concatenate([y, np.zeros(len(ROOM) - 1)]); return z + wet * fftconvolve(y, ROOM)


def loud(x):
    """How loud the ear finds it: the strongest 200 ms, without the deep bass."""
    e = np.convolve(band(x, 120) ** 2, np.ones(int(.2 * R)) / (.2 * R), "same"); return 10 * np.log10(e.max() + 1e-12)


MADE = {}
def save(name, y, target, wet=.10):
    y = room(y, wet); y *= 10 ** ((target - loud(y)) / 20); p = abs(y).max()
    if p > .89: y = np.tanh(y / p * 1.2) / np.tanh(1.2) * .89
    end = np.nonzero(abs(y) > 10 ** (-58 / 20))[0]; y = fade(y[:end[-1] + 1], .001, .03); MADE[name] = y; write(name, y); print(f"{name:12} {len(y) / R:.2f} s  {loud(y):.0f} dB")
APP = {**{f"touche_{k}": f"touch_{k}" for k in range(1, 9)}, "mot_court": "short", "mot_long": "long", "mot_enorme": "huge", "chute": "land", "braise": "ember", "brule": "burn",
       "glace": "ice", "danger": "danger", "lieu_suivant": "level", "fin": "over", "mastication": "chew"}
def write(name, y):
    c = ["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(R), "-ac", "1", "-i", "-"]; x = y.astype("<f4").tobytes()
    subprocess.run(c + ["-b:a", "192k", f"{OUT}/{name}.mp3"], input=x, check=True)
    if sys.argv[3:] == ["app"] and name in APP:
        raw = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "app/src/main/res/raw")
        subprocess.run(c + ["-c:a", "libvorbis", "-q:a", "5", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags", "+bitexact", f"{raw}/sfx_wo_{APP[name]}.ogg"], input=x, check=True)


# ---- the finger touches a tile: a small wooden tap under one xylophone note, one step higher each time
tap = band(fs(676457, .05, .14, 1., .06)[:int(.045 * R)], 180, 6500); tap = fade(tap, .0005, .025); knock = band(fs(745030, .10, .14, 1., .05), 300, 7000)
SCALE = [72, 74, 76, 79, 81, 84, 86, 88]
for i, m in enumerate(SCALE): save(f"touche_{i + 1}", Mix(.8).add(tune(tap, i * .5 - 2), 0, .55).add(knock, .002, .22).add(note("xylophone", m, 1., .55), .004, .50).y, -24 + i * .25)

# ---- BrainRot eats: real bites, and the band answers as much as the word deserves
bite = [fs(718593, .05, .26, 1., .08), fs(699846, .11, .24, 1., .08), fs(535012, .31, .30, 1., .1), fs(535012, 2.60, .32, 1., .1), fs(690478, .60, .30, 1., .1)]
bite = [band(b, 90, 8200) for b in bite]; gulp = band(fs(400374, 0, None, 1., .05), 70)
y = Mix(1.1).add(bite[0], 0, .9).add(note("xylophone", 79, 1, .5), .10, .34).add(note("xylophone", 84, 1, .7), .20, .38)
save("mot_court", y.y, -20)
y = Mix(1.9).add(bite[1], 0, .9).add(bite[0], .19, .7)
for k, m in enumerate([72, 76, 79, 84]): y.add(note("xylophone", m, 1, .6), .16 + .085 * k, .34); y.add(note("ukulele", m - 12, 1, 1.), .16 + .085 * k, .30)
y.add(note("glock", 96, 1, 1.2), .50, .16).add(note("bass", 36, 1, .7), .16, .45).add(gulp, .74, .30); save("mot_long", y.y, -18.5)
y = Mix(3.6)
for k, (b, t) in enumerate([(2, 0), (1, .20), (3, .40)]): y.add(bite[b], t, .85)
for k, m in enumerate([67, 72, 76, 79, 84, 88]): y.add(note("xylophone", m, 1, .6), .34 + .075 * k, .30); y.add(note("glock", m + 12, 1, .9), .34 + .075 * k, .08)
for m in (60, 64, 67, 72): y.add(note("accordion", m, 1, 1.0), .82, .15); y.add(note("ukulele", m, 1, 1.4), .82 + .012 * (m - 60) / 4, .26)
y.add(note("clarinet", 76, 1, .30), .60, .20).add(note("clarinet", 79, 1, .95), .82, .26).add(note("bass", 43, 1, .5), .34, .45).add(note("bass", 36, 1, 1.2), .82, .60)
y.add(drum("snare_2_1"), .60, .22).add(drum("kick_2_1"), .82, .50).add(drum("crash_1_1")[:int(1.6 * R)], .82, .16).add(drum("claps_1_1"), .82, .18).add(band(fs(426897, .10, .45, 1., .12), 80), 1.95, .55)
save("mot_enorme", y.y, -17)

# ---- six tiles land one after the other: hard wood on a wooden table, each a little different, lighter and lighter
wood = [band(fs(521010, t - .01, .20, 1., .10), 110, 5200) for t in (6.47, 6.85, 7.50, 7.76, 8.03)] + [band(fs(218460, 0, .22, 1., .1), 120, 5000)]
y = Mix(1.3); t = .0
for k in range(6): y.add(tune(wood[k], rng.uniform(-1.5, 2.)), t, [.95, .72, .82, .55, .62, .4][k]); y.add(knock, t + .004, .13); y.add(tune(wood[(k + 2) % 6], 5), t + .075, .10); t += rng.uniform(.055, .095)
save("chute", y.y, -21)

# ---- fire: a match catches, then the tile keeps crackling
crackle = lambda a, d: band(fs(588401, a, d, 1., .15), 160, 9000)
y = Mix(1.9).add(band(fs(256799, .03, .9, 1., .35), 90, 7800), 0, .8).add(tune(band(fs(398448, 0, None, 1., .3), 60, 2200), -5), .04, .6).add(crackle(17.55, 1.2), .55, .32); save("braise", y.y, -20)
y = Mix(1.6).add(crackle(17.60, .9), 0, .75).add(crackle(10.86, .8), .10, .5).add(tune(bite[2], -5), .14, .50).add(tune(bite[4], -7), .30, .34).add(tune(band(fs(398448, 0, .6, 1., .3), 60, 1800), -7), .02, .5); save("brule", y.y, -20)
hiss = fs(119116, 1.5, 1.7, 1., .8); hiss *= np.minimum(1, np.arange(len(hiss)) / R / .12)
y = Mix(2.2).add(band(fs(855116, 2.56, .5, 1., .2), 140, 9000), 0, .9).add(band(fs(206155, 4.55, .5, 1., .2), 140, 9000), .12, .45).add(band(hiss, 500, 9000), .16, .36); save("glace", y.y, -19)

# ---- danger: the double bass beats like a heart, and the tummy knots. Loops
y = Mix(2.4)
for t in (0, 1.2): y.add(note("bass", 31, 1, .45), t, .85).add(note("bass", 31, 1, .55), t + .26, .60).add(band(drum("kick_1_1"), 40, 300), t, .35).add(band(drum("kick_1_2"), 40, 300), t + .26, .25)
y.add(note("clarinet", 56, 1, 1.0), .02, .13).add(note("clarinet", 57, 1, 1.0), 1.22, .13); save("danger", y.y, -22, .06)

# ---- next place: four bars of our own, played by the little band
y = Mix(4.2); b = .185
for k, (m, n) in enumerate([(67, 1), (72, 1), (76, 1), (79, 2), (76, 1), (81, 1), (79, 1), (84, 4)]):
    at = b * sum(q[1] for q in [(67, 1), (72, 1), (76, 1), (79, 2), (76, 1), (81, 1), (79, 1), (84, 4)][:k]); y.add(note("clarinet", m, 1, b * n * 1.05 + .05), at, .30).add(note("xylophone", m + (12 if m < 76 else 0), 1, .6), at, .22).add(note("glock", m + 12, 1, .9), at, .07)
for at, c in [(0, (60, 64, 67)), (3 * b, (60, 64, 67)), (5 * b, (65, 69, 72)), (7 * b, (67, 71, 74)), (8 * b, (60, 67, 72, 76))]:
    for j, m in enumerate(c): y.add(note("ukulele", m, 1, 1. if at < 8 * b else 1.8), at + .012 * j, .24)
for at, m in [(0, 36), (3 * b, 43), (5 * b, 41), (7 * b, 43), (8 * b, 36)]: y.add(note("bass", m, 1, .5 if at < 8 * b else 1.4), at, .55)
for k in range(8): y.add(drum(f"shaker_1_{k % 4 + 1}"), k * b, .10 if k % 2 else .16)
y.add(drum("snare_2_2"), 7 * b, .22).add(drum("kick_2_1"), 8 * b, .45).add(drum("crash_1_2")[:int(2 * R)], 8 * b, .15).add(drum("claps_1_2"), 8 * b, .16); save("lieu_suivant", y.y, -17)

# ---- the end: the clarinet shrugs, the tummy grumbles, the last note still smiles
y = Mix(4.2)
for at, m, d in [(0, 67, .34), (.34, 65, .34), (.68, 63, .34), (1.02, 62, .9)]: y.add(note("clarinet", m, 1, d + .05), at, .36)
for at, m in [(0, 43), (.68, 39), (1.02, 38)]: y.add(note("bass", m, 1, .8), at, .55)
y.add(drum("stir_1_1")[:int(.9 * R)], 1.0, .16).add(band(fs(618147, .5, 1.1, 1., .4), 60, 1800), 1.85, .34).add(note("xylophone", 67, 1, .5), 3.0, .26).add(note("xylophone", 72, 1, .8), 3.16, .30).add(note("bass", 36, 1, .8), 3.16, .45); save("fin", y.y, -19)

# ---- chewing while the word goes down: mouth full, then the gulp
c = band(fs(807393, 0, None, 1.), 90, 7000); y = Mix(2.3)
for k, a in enumerate([.72, 1.14, 2.33, 1.86]): y.add(fade(c[int(a * R):int((a + .32) * R)], .004, .12) / (abs(c[int(a * R):int((a + .32) * R)]).max()), .30 * k, [.9, .75, .7, .5][k])
y.add(gulp, 1.32, .55); save("mastication", y.y, -21, .04)

# ---- twenty seconds of play
m = Mix(22); G = MADE
def word(t, n, kind, land=.75):
    for k in range(n): m.add(G[f"touche_{min(8, k + 1)}"], t + .27 * k)
    e = t + .27 * n + .18; m.add(G[kind], e); m.add(G["mastication"], e + (.35 if kind == "mot_court" else .9 if kind == "mot_long" else 2.1), .55); m.add(G["chute"], e + land); return e
word(.2, 3, "mot_court"); m.add(G["braise"], 3.35); word(4.6, 5, "mot_long", 1.0); m.add(G["brule"], 7.45); m.add(G["danger"], 8.6, .8); word(9.0, 4, "mot_court"); m.add(G["glace"], 11.6); word(12.6, 8, "mot_enorme", 1.3); m.add(G["lieu_suivant"], 18.2)
y = m.y; y = y / max(1, abs(y).max() / .89); write("mix", fade(y, .01, .3)); print("mix", round(len(y) / R, 1), "s")
