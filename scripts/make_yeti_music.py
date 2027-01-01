# -*- coding: utf-8 -*-
"""
La musique du lancer du yéti : trois morceaux en boucle, joués par les vrais instruments du jeu de concert (voir make_end_sounds.py).
Aucun effet de saturation ; la fin de la résonance est repliée sur le début, la boucle ne s'entend pas.

    python scripts/make_yeti_music.py --out DOSSIER      -> yeti_<nom>.ogg, à écouter
"""
import argparse
import subprocess
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import fftconvolve

import make_end_sounds as end

R = end.R


def swing(t, s): i = np.floor(t); f = t - i; return i + (f * 2 * s if f <= .5 else s + (f - .5) * 2 * (1 - s))


class Loop(end.Mix):
    """[bars] mesures à quatre temps, plus de quoi laisser mourir les dernières notes."""
    def __init__(self, bars, bpm, s=.5): self.len = int(bars * 4 * 60 / bpm * R); super().__init__(self.len / R + 4, bpm); self.s = s; self.bus = {}
    def at(self, bar, t): return bar * 4 + swing(t, self.s)
    def line(self, inst, bar, notes, gain, pan=0., up=0, leg=.95, rel=.07):
        for t, d, n in notes: self.note(self.at(bar, t), inst, n + up, gain * (1.08 if t in (0, 2) else 1), max(.1, d * leg * self.beat), pan=pan, rel=min(rel + .05 * d, d * self.beat * .5))
    def loop(self, wet, room, level):
        y = self.y; n = int(room * R); t = np.arange(n) / R; ir = end.rnd.normal(size=(n, 2)) * np.exp(-6.9 * t / room)[:, None] * np.minimum(1, t / .012)[:, None]
        ir = end.filt(end.filt(ir, 300, "high"), 5200, "low"); ir /= np.sqrt((ir ** 2).sum(0)); src = end.filt(y, 180, "high")
        y = y + wet * np.stack([fftconvolve(src[:, c], ir[:, c])[:len(y)] for c in (0, 1)], 1); y = end.filt(y, 32, "high")
        out = y[:self.len].copy(); tail = y[self.len:]; out[:len(tail)] += tail
        # les pointes des percussions sont arrondies en douceur (gain lent), jamais coupées
        out *= level / np.sqrt((out ** 2).mean()); pk = np.abs(out).max(1); w = int(.004 * R); env = np.array(pk); k = np.ones(2 * w + 1) / (2 * w + 1)
        from scipy.ndimage import maximum_filter1d
        g = np.minimum(1, .70 / np.maximum(1e-6, maximum_filter1d(env, 2 * w + 1, mode="wrap"))); g = np.convolve(np.concatenate([g[-w:], g, g[:w]]), k, "valid"); return out * g[:, None]


UKE = {"C": (60, 64, 67, 72), "Am": (60, 64, 69, 76), "F": (60, 65, 69, 72), "G": (62, 67, 71, 74), "Em": (59, 64, 67, 71), "Dm": (62, 65, 69, 74)}
ROOT = {"C": 36, "Am": 33, "F": 41, "G": 43, "Em": 40, "Dm": 38, "Gm": 43, "Bb": 34, "C7": 36, "A7": 33, "E7": 40, "G7": 43}


def promenade():
    """Ukulélé, contrebasse et clarinette, tout tranquille, avec des grelots."""
    m = Loop(16, 108, .60); ch = ["C", "Am", "F", "G", "C", "Am", "F", "GC", "F", "Em", "Dm", "G", "C", "Am", "DmG", "C"]
    a = [[(0, .5, 67), (.5, .5, 72), (1, 1, 76), (2, .5, 74), (2.5, .5, 72), (3, 1, 69)], [(0, .5, 69), (.5, .5, 72), (1, 1, 74), (2, 1.6, 72)],
         [(0, .5, 69), (.5, .5, 72), (1, 1, 77), (2, .5, 76), (2.5, .5, 74), (3, 1, 72)], [(0, 2, 74), (2.5, .5, 71), (3, .8, 67)]]
    b = [[(0, 1, 77), (1, .5, 76), (1.5, .5, 74), (2, 1.6, 72)], [(0, 1, 76), (1, .5, 74), (1.5, .5, 71), (2, 1.6, 67)], [(0, 1, 74), (1, .5, 72), (1.5, .5, 69), (2, 1, 65), (3, 1, 69)], [(0, .5, 71), (.5, .5, 72), (1, 1, 74), (2, 1.5, 79)]]
    mel = a + a[:2] + [[(0, .5, 69), (.5, .5, 72), (1, .5, 77), (1.5, .5, 76), (2, .5, 74), (2.5, .5, 72), (3, 1, 69)], [(0, .5, 74), (.5, .5, 76), (1, .5, 74), (1.5, .5, 71), (2, 1.6, 72)]] + b + a[:2] + [[(0, .5, 74), (.5, .5, 77), (1, .5, 76), (1.5, .5, 74), (2, .5, 71), (2.5, .5, 74), (3, 1, 71)], [(0, 1.8, 72), (3, .5, 79), (3.5, .5, 76)]]
    for k, c in enumerate(ch):
        half = (c[:-1], c[-1]) if c in ("GC", "DmG") else (c, c)
        for t, g, up in ((0, .36, 0), (1, .44, 0), (1.5, .24, 1), (2, .33, 0), (2.5, .26, 1), (3, .45, 0), (3.5, .25, 1)):
            v = UKE[half[t >= 2]]; m.chord(m.at(k, t), "ukulele", v[::-1] if up else v, g * .8, .34, .012, pan=-.25, rel=.1)
        for t, n in ((0, ROOT[half[0]]), (2, ROOT[half[1]] + (7 if half[0] == half[1] and ROOT[half[1]] < 40 else 0)), (3.5, ROOT[half[1]])): m.note(m.at(k, t), "bass", n, .62 if t < 3 else .4, .45 if t < 3 else .2, rel=.12)
        for t in (1, 3): m.hit(m.at(k, t), "snap", .26, pan=.2)
        for t in (0, 2): m.hit(m.at(k, t), "kick", .34, 1)
        for t in (0, .5, 1, 1.5, 2, 2.5, 3, 3.5): m.hit(m.at(k, t), "shaker", .17 if t % 1 else .11, pan=.3)
        for t in (1, 3): m.hit(m.at(k, t), "sleigh", .12, pan=-.3)
        if 8 <= k < 12: m.line("vibes", k, mel[k], .34, .2, 0, 1.3, .25); m.line("xylophone", k, mel[k], .16, .2, 0)
        else: m.line("clarinet", k, mel[k], .36, .1)
        if k in (1, 5, 7, 13): m.line("glock", k, [(3, .5, 79), (3.5, .5, 84)], .10, .35, 0, 2, .3)
    return m.loop(.12, .9, .115)


def polka():
    """L'accordéon qui rebondit, la contrebasse qui fait « poum », le xylophone qui répond."""
    m = Loop(16, 126); ch = ["F", "F", "C7", "C7", "C7", "C7", "F", "F", "Bb", "Bb", "F", "F", "Gm", "C7", "F", "C7F"]
    V = {"F": (60, 65, 69), "C7": (58, 64, 67), "Bb": (58, 62, 65), "Gm": (58, 62, 67)}
    e = lambda *ns: [(i * .5, .5 if len(ns) > i + 1 and ns[i + 1] is not None else 1, n) for i, n in enumerate(ns) if n]
    mel = [e(65, 69, 72, 69, 74, 72, 69, None), e(65, 69, 72, 69, 67, 69, 65, None), e(64, 67, 70, 67, 72, 70, 67, None), e(64, 67, 70, 67, 65, 67, 64, None), e(64, 67, 70, 67, 72, 70, 67, None), e(72, 74, 76, 74, 72, 70, 67, None), e(69, 72, 77, None, 76, 74, 72, None), e(69, 67, 65, None, 72, None, None, None),
           e(70, 74, 77, None, 74, 70, 74, None), e(77, 74, 70, 74, 72, 70, 67, None), e(69, 72, 77, None, 72, 69, 72, None), e(77, 72, 69, 72, 70, 69, 65, None), e(70, 74, 79, None, 74, 70, 74, None), e(72, 70, 67, 70, 72, 74, 76, None), e(77, 76, 74, 72, 74, 72, 69, None), e(67, 70, 69, 67, 65, None, None, None)]
    for k, c in enumerate(ch):
        h = ("C7", "F") if c == "C7F" else (c, c)
        for t in (0, 2): n = ROOT[h[t > 1]]; m.note(m.at(k, t), "bass", n if t == 0 or n > 38 else n + 7, .78, .30, rel=.1); m.hit(m.at(k, t), "kick", .5, 1)
        for t in (1, 3): m.chord(m.at(k, t), "archtop", V[h[t > 1]], .34, .14, .004, pan=-.3, rel=.05); m.hit(m.at(k, t), "snare", .17, 1, pan=.1); m.hit(m.at(k, t), "tambourine", .13, pan=.3)
        for t in (.5, 1.5, 2.5, 3.5): m.hit(m.at(k, t), "hat", .09, pan=.3)
        if k < 8: m.line("accordion", k, mel[k], .30, 0, 0, .7, .05)
        else: m.line("xylophone", k, mel[k], .42, .2, 12 if max(n for _, _, n in mel[k]) < 76 else 0); m.line("accordion", k, mel[k], .20, -.1, 0, .6, .05)
        if k in (7, 15): m.hit(m.at(k, 3), "stick", .4); m.hit(m.at(k, 3.5), "stick", .3)
        if k in (3, 11): m.line("glock", k, [(3, .5, 79), (3.5, .5, 84)], .10, .35, 0, 2, .3)
    return m.loop(.10, .7, .115)


def swing_manouche():
    """Guitare qui pompe, clarinette espiègle : le yéti arrive sur la pointe des pieds."""
    m = Loop(16, 152, .63); ch = ["Dm", "Dm", "A7", "A7", "A7", "A7", "Dm", "Dm", "Gm", "Gm", "Dm", "Dm", "E7", "A7", "Dm", "A7"]
    V = {"Dm": (50, 57, 62, 65), "A7": (49, 55, 61, 64), "Gm": (50, 55, 58, 65), "E7": (50, 56, 59, 64)}
    mel = [[(0, .5, 69), (.5, .5, 74), (1, 1, 77), (2, .5, 76), (2.5, .5, 77), (3, .5, 76), (3.5, .5, 74)], [(0, 1.5, 69), (2.5, .5, 68), (3, .9, 69)], [(0, .5, 70), (.5, .5, 69), (1, 1, 73), (2, .5, 76), (2.5, .5, 73), (3, .9, 70)], [(0, 1.8, 69)],
           [(0, .5, 67), (.5, .5, 69), (1, .5, 73), (1.5, .5, 76), (2, 1, 79), (3, .5, 77), (3.5, .5, 76)], [(0, 1, 73), (1, 1, 70), (2, 1.4, 69)], [(0, .5, 74), (.5, .5, 76), (1, 1, 77), (2, .5, 76), (2.5, .5, 74), (3, .9, 69)], [(0, 1.8, 74)],
           [(0, .5, 70), (.5, .5, 74), (1, 1, 79), (2, .5, 77), (2.5, .5, 74), (3, .9, 70)], [(0, 1.5, 74), (2.5, .5, 73), (3, .9, 74)], [(0, .5, 69), (.5, .5, 74), (1, 1, 77), (2, .5, 76), (2.5, .5, 74), (3, .9, 69)], [(0, 1.8, 74)],
           [(0, .5, 76), (.5, .5, 74), (1, .5, 71), (1.5, .5, 68), (2, 1, 71), (3, .9, 76)], [(0, .5, 73), (.5, .5, 70), (1, .5, 69), (1.5, .5, 67), (2, 1.4, 64)], [(0, .5, 74), (.5, .5, 69), (1, 1, 65), (2, .5, 69), (2.5, .5, 70), (3, .9, 69)], [(0, .8, 74), (2, .5, 69), (2.5, .5, 71), (3, .9, 73)]]
    walk = {"Dm": (38, 41, 45, 41), "A7": (33, 37, 40, 43), "Gm": (43, 38, 34, 38), "E7": (40, 44, 47, 44)}
    for k, c in enumerate(ch):
        for t in range(4):
            m.chord(m.at(k, t), "archtop", V[c], .34 if t % 2 else .22, .11 if t % 2 else .2, .006, pan=-.3, rel=.05); m.note(m.at(k, t), "bass", walk[c][t], .58, .3, rel=.08)
            if t % 2: m.hit(m.at(k, t), "hatfoot", .25, pan=.25); m.hit(m.at(k, t), "sleigh", .08, pan=-.3)
            m.hit(m.at(k, t), "stir", .16, pan=.15)
        m.hit(m.at(k, 0), "kick", .26, 1)
        m.line("clarinet", k, mel[k], .38 if k not in (8, 9, 10, 11) else .26, .1, 0, .8, .05)
        if 8 <= k < 12: m.line("vibes", k, mel[k], .24, .25, 0, 1.1, .2)
        if k in (3, 7, 11): m.line("ukulele", k, [(2, .5, 69), (2.5, .5, 73), (3, .5, 76)] if c == "A7" else [(2, .5, 69), (2.5, .5, 72), (3, .5, 74)], .34, -.1)
    return m.loop(.11, .8, .115)


SONGS = {"promenade": promenade, "polka": polka, "swing": swing_manouche}
if __name__ == "__main__":
    p = argparse.ArgumentParser(); p.add_argument("--out", required=True); a = p.parse_args(); out = Path(a.out); out.mkdir(parents=True, exist_ok=True)
    for name, f in SONGS.items():
        w = out / f"yeti_{name}.wav"; wavfile.write(w, R, (np.clip(f(), -1, 1) * 32767).astype(np.int16)); subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(w), "-c:a", "libvorbis", "-q:a", "5", str(w.with_suffix(".ogg"))], check=True); w.unlink()
