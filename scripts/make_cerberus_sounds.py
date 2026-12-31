# -*- coding: utf-8 -*-
"""
Le village aux cerbères : la gueule qui s'ouvre, le cerbère qui prend feu, la montagne de feu. Trois sons composés
uniquement d'enregistrements que l'appli a déjà (res/raw, assets/sounds), ralentis et superposés.

    python scripts/make_cerberus_sounds.py      -> app/src/main/res/raw/sfx_vi_{gape,fire,peak}.ogg
"""
import subprocess
from pathlib import Path

import numpy as np

SR = 44100
APP = Path(__file__).resolve().parent.parent / "app/src/main"


def load(name, rate=1.0, end=None):
    f = APP / (f"assets/sounds/{name[1:]}.ogg" if name[0] == "@" else f"res/raw/sfx_{name}.ogg")
    x = np.frombuffer(subprocess.run(["ffmpeg", "-v", "error", "-i", str(f), "-af", f"aresample={SR},asetrate={int(SR * rate)},aresample={SR}", "-ac", "1", "-f", "f32le", "-"], capture_output=True, check=True).stdout, "<f4").astype(float)
    x = x[:None if end is None else int(end * SR)].copy(); x /= max(np.abs(x).max(), 1e-6); n = min(len(x) // 4, int(.12 * SR))
    x[-n:] *= np.linspace(1, 0, n); x[:200] *= np.linspace(0, 1, 200); return x


def mix(*parts):
    y = np.zeros(max(int(t * SR) + len(x) for x, t, _ in parts))
    for x, t, g in parts: i = int(t * SR); y[i:i + len(x)] += g * x
    return y


SOUNDS = {
    "gape": lambda: mix((load("fr_pup_growl_1", .62), 0, 1)),
    "fire": lambda: mix((load("gt_flame_ignite", .85), 0, 1), (load("@wolf", 1.0, 2.4), .35, .8)),
    "peak": lambda: mix((load("ar_boom_1", .8), 0, .8), (load("rn_roar_1", .9), .25, 1)),
}
if __name__ == "__main__":
    for name, make in SOUNDS.items():
        y = make(); y *= .89 / np.abs(y).max()
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "5", "-map_metadata", "-1", str(APP / f"res/raw/sfx_vi_{name}.ogg")], input=y.astype("<f4").tobytes(), check=True); print(name, f"{len(y) / SR:.1f} s")
