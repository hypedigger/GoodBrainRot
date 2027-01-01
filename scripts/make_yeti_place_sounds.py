# -*- coding: utf-8 -*-
"""
Le lancer du yéti, sur la plage et sur la Lune : les rebonds, le roulement et l'obstacle que la boule démolit. Rien de synthétique : les enregistrements
de sable et de chocs que l'appli a déjà (cu_sand, sl_sand, yt_bounce, yt_roll), remontés. Sur la Lune on n'entend que ce qui passe par le sol : sourd et lointain.

    python scripts/make_yeti_place_sounds.py --out DOSSIER [--ogg]   -> yb_* (plage), ym_* (Lune), et demo_plage.wav, demo_lune.wav
"""
import argparse
import subprocess
from pathlib import Path

import numpy as np
from scipy.io import wavfile

import make_end_sounds as end

R = end.R; RAW = end.APP / "res/raw"; rnd = np.random.default_rng(11)
rd = lambda k: end.rd(RAW / f"sfx_{k}.ogg")


def rate(x, r): t = np.arange(int(len(x) / r)) * r; return np.stack([np.interp(t, np.arange(len(x)), x[:, c]) for c in (0, 1)], 1)
def trim(x, th=.02): i = np.argmax(np.abs(x).max(1) > th); return x[max(0, i - 90):]
def tail(x, sec): x = x.copy(); n = min(len(x), int(sec * R)); x[-n:] *= np.linspace(1, 0, n)[:, None] ** 1.5; return x
def level(x, p): return x / max(1e-6, np.abs(x).max()) * p


def stack(sec, parts):
    y = np.zeros((int(sec * R), 2))
    for at, x, g in parts: i = int(at * R); n = min(len(x), len(y) - i); y[i:i + n] += x[:n] * g
    return y


def loop(x, sec, fade=.25):
    """Un bruit continu sans couture, tiré d'un frottement."""
    n, f = int(sec * R), int(fade * R); y = np.zeros((n + f, 2)); i = 0
    while i < n + f:
        a = trim(x, .05)[int(.05 * R):]; a = rate(a, rnd.uniform(.85, 1.1)); k = min(len(a), n + f - i); w = np.sin(np.linspace(0, np.pi, len(a)))[:k, None]; y[i:i + k] += a[:k] * w; i += max(1, len(a) // 4)
    y[:f] = y[:f] * np.linspace(0, 1, f)[:, None] + y[n:n + f] * np.linspace(1, 0, f)[:, None]; return y[:n]


def sounds():
    o = {}; sand = [trim(rd(f"cu_sand_{i}")) for i in (1, 2, 3)]; dig = [trim(rd(f"sl_sand_{i}")) for i in (1, 2, 3)]
    for i in range(1, 6):
        b = trim(rd(f"yt_bounce_{i}")); low = end.filt(b, 320, "low"); grain = end.filt(rate(dig[i % 3], .92 + .05 * i), 240, "high"); puff = end.filt(rate(sand[i % 3], .80 + .06 * i), 400, "high")
        o[f"yb_bounce_{i}"] = tail(level(stack(.85, [(0, level(low, 1), .85), (.004, level(grain, 1), .50), (.03, level(puff, 1), .30)]), .88), .3)
        o[f"ym_bounce_{i}"] = tail(level(stack(1.1, [(0, level(end.filt(rate(b, .72), 210, "low"), 1), 1.), (.02, level(end.filt(rate(grain, .6), 520, "low"), 1), .16)]), .80), .5)
    for i in (1, 2):
        fall = [(.05 * k + rnd.uniform(0, .03), end.filt(rate(dig[k % 3], .62 + .07 * k), 120, "high"), .8 * .80 ** k) for k in range(8)]; spill = [(.22 + .11 * k, rate(sand[(k + i) % 3], .7 + .08 * k), .34 * .84 ** k) for k in range(8)]
        o[f"yb_castle_{i}"] = tail(level(stack(1.7, [(0, level(end.filt(rate(trim(rd(f"yt_bounce_{i}")), .78), 300, "low"), 1), .9)] + [(t, level(x, 1), g) for t, x, g in fall + spill]), .92), .6)
        o[f"ym_crater_{i}"] = tail(level(stack(1.8, [(0, level(end.filt(rate(trim(rd(f"yt_bounce_{i + 2}")), .50), 180, "low"), 1), 1.), (.05, level(end.filt(rate(dig[i], .45), 420, "low"), 1), .30), (.28, level(end.filt(rate(dig[0], .5), 380, "low"), 1), .18)]), .88), .8)
    o["yb_roll"] = level(end.filt(loop(sand[1], 2.0), 260, "high"), .55); o["ym_roll"] = level(end.filt(loop(rate(sand[0], .6), 2.0), 420, "low"), .55); return o


def demo(o, p, wreck, gap):
    y = np.zeros((int(11 * R), 2))
    def put(t, x, g=1.): i = int(t * R); n = min(len(x), len(y) - i); y[i:i + n] += x[:n] * g
    put(.2, rd("yt_swing_1"), .6); put(.55, rd("yt_hit_2"), .9); t = .55 + 1.1 * gap; g = 1.; d = 1.25 * gap
    for k in range(4): put(t, o[f"{p}_bounce_{k + 1}"], .9 * g); t += d; d *= .74; g *= .86
    put(t, o[f"{p}_{wreck}_1"], .95); t += .75
    r = np.tile(o[f"{p}_roll"], (2, 1))[:int(2.2 * R)]; put(t, r * (np.linspace(1, 0, len(r))[:, None] ** 1.2), .8); return tail(level(y[:int((t + 2.3) * R)], .9), .3)


if __name__ == "__main__":
    q = argparse.ArgumentParser(); q.add_argument("--out", required=True); q.add_argument("--ogg", action="store_true"); a = q.parse_args(); out = Path(a.out); out.mkdir(parents=True, exist_ok=True); o = sounds()
    w = lambda n, y: wavfile.write(out / f"{n}.wav", R, (np.clip(y, -1, 1) * 32767).astype(np.int16))
    for k, y in o.items():
        w(k, y)
        if a.ogg: subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(out / f"{k}.wav"), "-ac", "1", "-c:a", "libvorbis", "-q:a", "4", str(RAW / f"sfx_{k}.ogg")], check=True)
    w("demo_plage", demo(o, "yb", "castle", 1.)); w("demo_lune", demo(o, "ym", "crater", 1.5)); print(len(o), "sons")
