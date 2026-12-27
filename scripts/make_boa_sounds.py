# -*- coding: utf-8 -*-
"""
Boa glouton — ses sons, tirés de vrais enregistrements libres : le corps qui glisse sur le sable (boucle), la langue, le fruit
avalé. Trois prises de chaque ont été écoutées ; le propriétaire en a gardé une (KEPT), que BoaSounds.kt joue.

    python scripts/make_boa_sounds.py --out DOSSIER      -> écrit les .mp3 à écouter dans DOSSIER
    python scripts/make_boa_sounds.py                      -> écrit les trois sons gardés dans app/src/main/res/raw (sfx_bo_*.ogg)

Prises : FSD50K (extraits de Freesound, ici seulement CC0 et CC BY), téléchargées une fois dans .tmp/boa_src (ignoré par git).
"""
import argparse
import subprocess
from pathlib import Path

import numpy as np

import make_sling_sounds as m
import sound_bank as sb

KEPT = {"glisse_1": "glide", "langue_2": "tongue", "avale_2": "gulp"}

# numéro Freesound -> (partie de FSD50K, licence, auteur, titre)
SOURCES = {
    "432686": ("dev", "CC0", "Vortichez", "Boots gravel wind"),
    "88470": ("eval", "CC0", "davidou", "PapierSablé.wav"),
    "176157": ("dev", "CC BY", "retropttam", "Tss Hiss"),
    "352449": ("dev", "CC0", "tmontgomeryd", "Hissing.mp3"),
    "418853": ("dev", "CC0", "Wizage", "clean wet gulps.wav"),
    "320139": ("dev", "CC0", "OwlStorm", "Drink Sip and Swallow"),
}


def soft(k, t, sec):
    """Un grain sans attaque : il gonfle et s'efface."""
    x = m.cut(k, t, sec, .004, .004)
    return x * np.hanning(len(x))


def slide():
    a = [soft("432686", t, .34) for t in (2.55, 2.85, 3.10, 3.35, 5.20, 5.60, 7.35, 7.70, 7.95, 8.20)]
    m.put("glisse_1", m.bp(m.cloud(4, a, 13, 5, .6, .8, .5), 420, 3600), -27, top=4500, loop=True)
    b = [soft("88470", t, .30) for t in (.45, .70, 1.00, 1.30, 1.60, 2.40, 2.65)]
    m.put("glisse_2", m.bp(m.cloud(4, b, 11, 9, .38, .55, .5), 180, 2600), -27, top=3400, loop=True)
    m.put("glisse_3", m.bp(m.cloud(4, a, 9, 7, .55, .75, .4) + .6 * m.cloud(4, b, 9, 8, .4, .6, .4), 200, 3000), -27, top=4000, loop=True)


def tongue():
    m.put("langue_1", m.lp(m.cut("176157", .50, .30, .01, .15), 7000), -25, top=7500)
    m.put("langue_2", m.lp(m.mix(.42, (m.cut("176157", 1.08, .16, .01, .08), 0, .8), (m.cut("176157", 1.72, .18, .01, .1), .17, 1.)), 6500), -25, top=7000)
    m.put("langue_3", m.lp(m.cut("352449", 6.30, .32, .006, .16), 6500), -25, top=7000)


def gulp():
    m.put("avale_1", m.rate(m.cut("418853", .05, .30, .002, .12), .80), -19, top=6500)
    m.put("avale_2", m.rate(m.cut("418853", .95, .38, .002, .14), .72), -19, top=6000)
    m.put("avale_3", m.rate(m.cut("320139", 1.52, .55, .004, .2), .85), -19, top=6000)


def main():
    a = argparse.ArgumentParser()
    a.add_argument("--out", default="")
    out = a.parse_args().out
    m.CACHE = m.ROOT / ".tmp" / "boa_src"
    m.SOURCES.update(SOURCES)
    slide(), tongue(), gulp()
    if not out:
        sb.OUT.update({KEPT[k]: v for k, v in m.OUT.items() if k in KEPT})
        sb.write(m.ROOT / "app/src/main/res/raw", "bo")
        return
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    for name, (x, _, sr) in m.OUT.items():
        if name.startswith("glisse"):
            x = np.tile(x, 2)                       # deux tours : on entend si la boucle se referme bien
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(sr), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-q:a", "3", str(out / f"boa_{name}.mp3")], input=x.astype("<f4").tobytes(), check=True)
        s = np.abs(np.fft.rfft(x)) ** 2
        f = np.fft.rfftfreq(len(x), 1 / sr)
        print(f"{name:10s} {len(x) / sr:4.2f} s  crete {np.abs(x).max():.2f}  centre {(s * f).sum() / s.sum():5.0f} Hz")


if __name__ == "__main__":
    main()
