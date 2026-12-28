# -*- coding: utf-8 -*-
"""
Fin de partie des jeux d'action : cinq propositions, jouées par les vrais instruments du jeu de concert
(app/src/main/assets/concert, bibliothèques CC0, scripts/build_concert_samples.py). Aucun son de synthèse. Le jardin est en service (SoundEngine.playFanfare).

    python scripts/make_end_sounds.py --out DOSSIER          -> fin_<nom>.wav, à écouter
                                      --ogg NOM              -> écrit aussi app/src/main/res/raw/sfx_end_run.ogg
"""
import argparse
import subprocess
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, fftconvolve, sosfiltfilt

R = 44100
APP = Path(__file__).resolve().parent.parent / "app/src/main"
BOX = APP / "assets/concert"
rnd = np.random.default_rng(5)
seen = {}


def rd(f):
    if f not in seen:
        x = np.frombuffer(subprocess.run(["ffmpeg", "-v", "error", "-i", str(f), "-ac", "2", "-ar", str(R), "-f", "f32le", "-"], capture_output=True, check=True).stdout, "<f4").reshape(-1, 2).astype(float)
        seen[f] = x / np.abs(x).max()
    return seen[f]


def filt(x, f, kind): return sosfiltfilt(butter(2, f, kind, fs=R, output="sos"), x, axis=0)


class Mix:
    def __init__(self, sec, bpm): self.y = np.zeros((int(sec * R), 2)); self.beat = 60 / bpm

    def put(self, at, x, gain, pan=0.0, sec=None, rel=.12):
        """[x] au temps [at] (en temps de la mesure), à quelques millisecondes près, comme une main."""
        if sec: x = x[:int(sec * R)].copy(); m = min(len(x), int(rel * R)); x[-m:] *= np.linspace(1, 0, m)[:, None] ** 1.5
        i = max(0, int((at * self.beat + rnd.normal(0, .003)) * R)); n = min(len(x), len(self.y) - i)
        self.y[i:i + n] += x[:n] * gain * rnd.uniform(.93, 1.0) * np.array([1 - max(0, pan), 1 + min(0, pan)])

    def note(self, at, inst, midi, gain, sec=None, loud=False, pan=0.0, rel=.12):
        fs = sorted(BOX.glob(f"{inst}/*.ogg")); m = min({int(f.name.split("_")[0]) for f in fs}, key=lambda k: abs(k - midi)); fs = [f for f in fs if f.name.startswith(f"{m}_")]
        top = max(f.name.split("_")[1] for f in fs) if loud else "1"; fs = [f for f in fs if f.name.split("_")[1] == top]
        x = rd(fs[rnd.integers(len(fs))]); r = 2 ** ((midi - m) / 12); t = np.arange(int(len(x) / r)) * r
        self.put(at, np.stack([np.interp(t, np.arange(len(x)), x[:, c]) for c in (0, 1)], 1), gain, pan, sec, rel)

    def chord(self, at, inst, notes, gain, sec=None, roll=.012, loud=False, pan=0.0, rel=.12):
        for i, n in enumerate(notes): self.note(at + i * roll / self.beat, inst, n, gain, sec, loud, pan, rel)

    def hit(self, at, name, gain, layer=1, rate=1.0, pan=0.0, sec=None, rel=.12):
        fs = sorted(BOX.glob(f"drums/{name}_{layer}_*.ogg")); x = rd(fs[rnd.integers(len(fs))])
        if rate != 1: t = np.arange(int(len(x) / rate)) * rate; x = np.stack([np.interp(t, np.arange(len(x)), x[:, c]) for c in (0, 1)], 1)
        self.put(at, x, gain, pan, sec, rel)

    def done(self, wet=.12, room=.9):
        """La salle, un peu de colle, et une fin qui s'éteint d'elle-même."""
        y = self.y; n = int(room * R); t = np.arange(n) / R; ir = rnd.normal(size=(n, 2)) * np.exp(-6.9 * t / room)[:, None] * np.minimum(1, t / .012)[:, None]
        ir = filt(filt(ir, 300, "high"), 5200, "low"); ir /= np.sqrt((ir ** 2).sum(0)); src = filt(y, 180, "high")
        y = y + wet * np.stack([fftconvolve(src[:, c], ir[:, c])[:len(y)] for c in (0, 1)], 1)
        y = np.tanh(y / np.abs(y).max() * 1.15); m = int(.9 * R); y[-m:] *= np.linspace(1, 0, m)[:, None] ** 1.5
        return y / np.abs(y).max() * .89


def jazz():
    """Contrebasse qui marche, claquements de doigts, guitare, et l'accord du trio avec le vibraphone."""
    m = Mix(4.2, 168)
    for i, n in enumerate((43, 45, 47)): m.note(i, "bass", n, .8, .34, True)
    for t in (1, 3): m.hit(t, "snap", .42, pan=.2)
    for t in (0, 1, 1.66, 2): m.hit(t, "hat", .16, pan=.3)
    for t, n in ((0, 62), (.66, 64), (1, 67), (1.66, 64), (2, 65), (2.66, 66)): m.note(t, "archtop", n, .40, .30, True, -.25)
    m.hit(2.66, "snare", .30, 2)
    m.note(3, "bass", 36, .95, 2.6, True, rel=1.2); m.hit(3, "kick", .7, 2); m.hit(3, "crash", .20, 1, pan=.3)
    m.chord(3, "piano", (52, 57, 62, 67), .30, 2.6, .010, rel=1.2); m.chord(3, "archtop", (55, 64), .26, 2.2, pan=-.25, rel=1.0)
    for i, n in enumerate((74, 76, 79, 81, 86)): m.note(3.5 + i * .333, "vibes", n, .30, 2.4, pan=.2, rel=1.2)
    return m.done()


def funk():
    """Roulement de caisse claire, guitare étouffée, basse, et deux coups secs tous ensemble."""
    m = Mix(3.8, 112)
    for i, t in enumerate((0, .25, .5, .75)): m.hit(t, "snare", .38 + .12 * i, 2 + (i > 1))
    m.hit(0, "kick", .8, 2); m.hit(.5, "kick", .6, 2)
    for t, n in ((1, 40), (1.5, 43), (1.75, 45), (2.25, 38), (2.5, 40)): m.note(t, "bass", n, .9, .20, True, rel=.05)
    for t in (1, 1.25, 1.75, 2.25, 2.5): m.chord(t, "archtop", (56, 62, 66), .30, .10, .006, True, -.3, .04)
    for t in (1, 1.75, 2.5): m.hit(t, "kick", .8, 2)
    m.hit(2, "snare", .75, 4); m.hit(2, "claps", .5)
    for t in (1, 1.5, 2, 2.5): m.hit(t, "hat", .22, 2, pan=.3)
    for i in range(3): m.hit(2.75 + i * .083, "snare", .34 + .1 * i, 2)
    for t, s in ((3, .16), (3.5, 2.2)):
        r = .06 if s < 1 else 1.1
        m.note(t, "bass", 33 if s > 1 else 40, 1.0, s, True, rel=r); m.hit(t, "kick", .95, 2); m.hit(t, "snare", .6, 4); m.hit(t, "claps", .55)
        m.chord(t, "archtop", (57, 61, 64, 67), .34, s, .008, True, -.3, r); m.chord(t, "piano", (61, 67, 71, 76), .34, s, .004, rel=r)
    m.hit(3.5, "crash", .38, 2, pan=.3); m.hit(3.5, "tambourine", .3)
    return m.done(.10, .7)


def jardin():
    """L'esprit du jardin de sable : cordes pincées, gros tambour, lames, tout sur cinq notes."""
    m = Mix(4.4, 132)
    for t, g in ((0, .75), (.5, .4), (.75, .45), (1, .8), (1.5, .5), (1.75, .55), (2, .85)): m.hit(t, "kick", g, 2, .72)
    for i, t in enumerate((0, 1, 1.5, 1.75)): m.hit(t, "stick", .20 + .04 * i, rate=.8, pan=.3)
    for i, n in enumerate((50, 57, 62, 64, 67, 69, 74, 76)): m.note(i * .25, "ukulele" if n > 65 else "nylon", n, .42 + .03 * i, 1.0, pan=-.25 + .06 * i, rel=.4)
    m.hit(2.5, "kick", 1.0, 2, .58); m.note(2.5, "bass", 38, .9, 2.8, True, rel=1.4)
    m.chord(2.5, "nylon", (50, 57, 62, 64), .42, 2.8, .035, pan=-.2, rel=1.4)
    for i, n in enumerate((81, 79, 76, 74)): m.note(2.75 + i * .25, "vibes", n, .30, 2.2, pan=.25, rel=1.1)
    m.note(3.75, "glock", 86, .13, 2.0, pan=.3, rel=1.0)
    return m.done(.20, 1.5)


def lofi():
    """Batterie posée, piano rond, contrebasse, et le vibraphone qui répond."""
    m = Mix(4.6, 92)
    m.chord(0, "piano", (53, 57, 60, 64), .36, .62, .014, rel=.2); m.note(0, "bass", 41, .85, .6, rel=.15)
    m.chord(1, "piano", (55, 59, 62, 65), .36, .62, .014, rel=.2); m.note(1, "bass", 43, .85, .6, rel=.15)
    for t in (0, 1.5): m.hit(t, "kick", .85, 1)
    m.hit(1, "snare", .50, 2); m.hit(1, "snap", .30)
    for i in range(4): m.hit(.02 + i * .5 + (.09 if i % 2 else 0), "hat", .17, pan=.3)
    for t, n in ((.5, 72), (1.09, 74), (1.59, 79)): m.note(t, "vibes", n, .32, .9, pan=.2, rel=.4)
    m.hit(2, "kick", .9, 1); m.hit(2, "crash", .13, 1, pan=.3); m.note(2, "bass", 36, .95, 2.8, rel=1.4)
    m.chord(2, "piano", (52, 55, 59, 62), .42, 3.0, .022, rel=1.6); m.note(2.09, "vibes", 76, .34, 2.6, pan=.2, rel=1.4); m.note(2.59, "vibes", 83, .22, 2.4, pan=.3, rel=1.3)
    return m.done(.14, 1.1)


def rue():
    """Un petit orchestre de rue : clarinette, accordéon, ukulélé, et les mains qui tapent."""
    m = Mix(3.8, 138)
    for t, n in ((0, 67), (.5, 69), (1, 71), (1.33, 72), (1.66, 74), (2, 76), (2.5, 71)): m.note(t, "clarinet", n, .46, .24 if t < 2 else .2, True, .15, .06)
    for t, b, c in ((0, 43, (62, 65, 67, 71)), (1, 38, (62, 65, 67, 71)), (2, 43, (62, 65, 67, 71))):
        m.note(t, "bass", b, .85, .32, True, rel=.08); m.chord(t + .5, "ukulele", c, .30, .22, .008, pan=-.3, rel=.08); m.hit(t, "kick", .7, 1); m.hit(t + .5, "claps", .42)
    for t in (0, .5, 1, 1.5, 2, 2.5): m.hit(t, "tambourine", .18, pan=.3)
    for t, s, r in ((3, .15, .05), (3.5, 1.9, .9)):
        m.note(t, "bass", 36, .95, s, True, rel=r); m.hit(t, "kick", .8, 2); m.hit(t, "claps", .55); m.chord(t, "accordion", (60, 64, 67, 72), .22, min(s, .55), .004, rel=min(r, .25))
        m.chord(t, "ukulele", (64, 67, 72, 76), .32, s, .012, pan=-.3, rel=r); m.note(t, "clarinet", 72 if s < 1 else 76, .42, min(s, .6), True, .15, min(r, .3))
    m.hit(3.5, "crash", .24, 1, pan=.3); m.note(3.5, "glock", 84, .14, 1.8, rel=.8)
    return m.done(.10, .8)


SOUNDS = {"jazz": jazz, "funk": funk, "jardin": jardin, "lofi": lofi, "rue": rue}
if __name__ == "__main__":
    ap = argparse.ArgumentParser(); ap.add_argument("--out", type=Path, required=True); ap.add_argument("--ogg", choices=SOUNDS); a = ap.parse_args(); a.out.mkdir(parents=True, exist_ok=True)
    for name, make in SOUNDS.items():
        rnd = np.random.default_rng(5); f = a.out / f"fin_{name}.wav"; y = make(); wavfile.write(f, R, (y * 32767).astype("int16")); print(name, f"{len(y) / R:.1f} s")
        if a.ogg == name: subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(f), "-c:a", "libvorbis", "-q:a", "5", "-map_metadata", "-1", str(APP / "res/raw/sfx_end_run.ogg")], check=True)
