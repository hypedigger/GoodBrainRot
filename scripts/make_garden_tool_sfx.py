# -*- coding: utf-8 -*-
"""
Jardinier Zen — sons des OUTILS de l'atelier, tirés d'enregistrements réels (Freesound, licence CC0).

Chaque outil a son jeu : coupe (3-4 variantes), et pour les outils électriques un moteur en boucle sans raccord, plus
selon l'outil un accent au démarrage (allumage du sabre, coup d'accélérateur) et des élans (hache, sabre).
Une couche commune « brindille + feuilles » (gt_leaf) est jouée sous chaque coupe par le jeu (audio/GardenSfx.kt).

Les prises sont découpées automatiquement (détection des attaques), puis retravaillées : égalisation, attaque
renforcée, saturation douce, petite pièce, mise au niveau (sonie BS.1770 de la partie active) et limiteur — mêmes
outils de mesure que scripts/make_garden_sfx.py. Le sabre laser est une création originale (synthèse + étincelles).

    python scripts/make_garden_tool_sfx.py                 -> écrit tout dans app/src/main/res/raw
    python scripts/make_garden_tool_sfx.py --only gt_saw    -> seulement les familles dont la clé commence ainsi
    python scripts/make_garden_tool_sfx.py --out DOSSIER    -> écrit ailleurs (écoute)
    python scripts/make_garden_tool_sfx.py --demo FICHIER.ogg  -> planche d'écoute (outil par outil, ordre de l'atelier)

Les pré-écoutes HQ des prises sont téléchargées une fois dans --cache (défaut : .tmp/garden_tool_src, ignoré par git).
Sources et auteurs : voir SOURCES ci-dessous et CREDITS-ASSETS.md (CC0 : aucune obligation, auteurs cités quand même).
Dépendances : numpy, scipy, soundfile, ffmpeg dans le PATH.
"""
import argparse
import os
import re
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy import signal
from scipy.ndimage import maximum_filter1d

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_garden_sfx as gs   # noqa: E402  (mesure de sonie, limiteur, pièce, encodage)

SR = gs.SR
ROOT = Path(__file__).resolve().parent.parent

# id Freesound -> (auteur, titre) ; toutes en CC0 (vérifié sur la page de chaque son)
SOURCES = {
    "154445": ("lucaslara", "Nail Clippers_1-2.aif"),
    "189676": ("sangtao", "cutting nail"),
    "788314": ("RealSquink", "Scissors - Kitchen"),
    "789033": ("Sadiquecat", "Pruning shears Opening and closing Multi-take"),
    "527489": ("LucasDuff", "Teeth Snapping.mp3"),
    "842171": ("AardsReal", "Basic Metal Clang Free"),
    "753925": ("xkeril", "Axe chopping wood"),
    "767326": ("Hano_van_Dalen", "WOODImpt_Large Axe Chopping Small Log_HvD_OwSFX"),
    "706978": ("JesterWhoo", "Chopping a tree trunk with an Axe. OWI.wav"),
    "59992": ("qubodup", "Swosh Sword Swing"),
    "367182": ("GaussTheWizard", "swing.mp3"),
    "658323": ("Tom_Kaszuba", "Electric Beard Trimmer."),
    "383446": ("deleted_user_7146007", "Cordless Drill Drilling Wood"),
    "537754": ("Tim_Verberne", "Hedge Trimmer 01.wav"),           # (cisaille manuelle, malgré le titre)
    "654598": ("frenkfurth", "Hedge Trimmers 001"),
    "202767": ("alimcl24", "Hedgetrimmer.aiff"),
    "431741": ("Stefan021", "Chainsaw - Start Cut and Idle.wav"),
    "402752": ("Philadelphus", "chainsaw_revving.flac"),
    "185579": ("lonemonk", "Chainsaw Cutting.wav"),
    "592573": ("magnuswaker", "Laser Charge Up (Stronger)"),
    "189630": ("elliott.klein", "Spark"),
    "396470": ("kev_durr", "Electric Sparks.wav"),
    "452570": ("kyles", "branch breaking forest twig snap crunch.wav"),
    "452109": ("kyles", "branch break snap crunch nice.wav"),
    "251464": ("martian", "twig snap classic.wav"),
    "327894": ("Kreastricon62", "Bush Cut.wav"),
    "538152": ("Fupicat", "Game Rustle Leaves"),
}


# ----------------------------------------------------------------------------- prises
class Src:
    def __init__(self, cache):
        self.cache = Path(cache)
        self.cache.mkdir(parents=True, exist_ok=True)
        self.mem = {}

    def _fetch(self, sid):
        dst = self.cache / (sid + ".ogg")
        if dst.exists():
            return dst
        ua = {"User-Agent": "Mozilla/5.0"}
        for k in range(6):
            try:
                h = urllib.request.urlopen(urllib.request.Request("https://freesound.org/s/%s/" % sid, headers=ua), timeout=60).read().decode("utf-8", "replace")
                url = re.search(r'data-ogg="([^"]+)"', h).group(1).replace("-lq.", "-hq.")
                dst.write_bytes(urllib.request.urlopen(urllib.request.Request(url, headers=ua), timeout=60).read())
                return dst
            except urllib.error.HTTPError as e:
                if e.code != 429:
                    raise
                time.sleep(15 * (k + 1))
        raise RuntimeError("téléchargement impossible : %s" % sid)

    def __call__(self, sid):
        if sid not in self.mem:
            x, sr = sf.read(str(self._fetch(sid)), always_2d=True)
            x = x.mean(axis=1)
            if sr != SR:
                x = signal.resample_poly(x, SR, sr)
            self.mem[sid] = x - np.mean(x)
        return self.mem[sid]


SRC = None


def n_of(sec):
    return int(round(sec * SR))


def seg(x, t0, t1, fi=0.002, fo=0.02):
    """Extrait [t0, t1] (secondes) avec fondus (aucun clic)."""
    a, b = max(0, n_of(t0)), min(len(x), n_of(t1))
    y = x[a:b].copy()
    fi, fo = min(n_of(fi), len(y) // 2), min(n_of(fo), len(y) // 2)
    if fi > 1:
        y[:fi] *= np.linspace(0, 1, fi) ** 2
    if fo > 1:
        y[-fo:] *= np.linspace(1, 0, fo) ** 2
    return y


def onsets(x, lo=1500.0, hi=12000.0, rise=12.0, rel=24.0, sep=0.08, t0=0.0, t1=None):
    """Attaques nettes (bande lo-hi) : montée de [rise] dB en 15 ms, à moins de [rel] dB de la plus forte.
    Renvoie [(instant, crête dB)] triés par instant."""
    y = gs.band(x, lo, min(hi, SR * 0.45))
    hop = n_of(0.001)
    e = 20 * np.log10(maximum_filter1d(np.abs(y), size=hop * 3)[::hop] + 1e-9)
    a = int(t0 / 0.001)
    b = len(e) if t1 is None else min(len(e), int(t1 / 0.001))
    top = e[a:b].max()
    out, last = [], -1e9
    for i in range(max(a, 15), b):
        if e[i] - e[i - 15:i].min() >= rise and e[i] >= top - rel and (i - last) * 0.001 >= sep:
            j = i + int(np.argmax(e[i:i + 12]))
            k = i
            while k > i - 15 and e[k - 1] < e[k] - 0.5:   # recule jusqu'au pied de l'attaque
                k -= 1
            out.append((k * 0.001, float(e[j])))
            last = i
    return out


def best(x, count, **kw):
    """Les [count] attaques les plus fortes (dans l'ordre du fichier)."""
    ev = onsets(x, **kw)
    ev = sorted(sorted(ev, key=lambda e: -e[1])[:count])
    return [t for t, _ in ev]


def pitch(x, ratio):
    """Change la hauteur (et la durée) d'un facteur [ratio] (> 1 = plus aigu)."""
    if abs(ratio - 1.0) < 1e-3:
        return x
    up, down = int(round(1000 / ratio)), 1000
    g = np.gcd(up, down)
    return signal.resample_poly(x, up // g, down // g)


def peq(x, f, gain_db, q=1.0):
    """Égaliseur en cloche (RBJ)."""
    a_ = 10 ** (gain_db / 40)
    w = 2 * np.pi * f / SR
    al = np.sin(w) / (2 * q)
    b = [1 + al * a_, -2 * np.cos(w), 1 - al * a_]
    a = [1 + al / a_, -2 * np.cos(w), 1 - al / a_]
    return signal.lfilter(np.array(b) / a[0], np.array(a) / a[0], x)


def shelf(x, f, gain_db, high=True):
    """Plateau aigu ou grave (RBJ, pente 1)."""
    a_ = 10 ** (gain_db / 40)
    w = 2 * np.pi * f / SR
    al = np.sin(w) / 2 * np.sqrt(2)
    c, s2 = np.cos(w), 2 * np.sqrt(a_) * al
    if high:
        b = [a_ * ((a_ + 1) + (a_ - 1) * c + s2), -2 * a_ * ((a_ - 1) + (a_ + 1) * c), a_ * ((a_ + 1) + (a_ - 1) * c - s2)]
        a = [(a_ + 1) - (a_ - 1) * c + s2, 2 * ((a_ - 1) - (a_ + 1) * c), (a_ + 1) - (a_ - 1) * c - s2]
    else:
        b = [a_ * ((a_ + 1) - (a_ - 1) * c + s2), 2 * a_ * ((a_ - 1) - (a_ + 1) * c), a_ * ((a_ + 1) - (a_ - 1) * c - s2)]
        a = [(a_ + 1) + (a_ - 1) * c + s2, -2 * ((a_ - 1) + (a_ + 1) * c), (a_ + 1) + (a_ - 1) * c - s2]
    return signal.lfilter(np.array(b) / a[0], np.array(a) / a[0], x)


def punch(x, amount=1.0, fast=0.002, slow=0.040):
    """Renforce l'attaque (« transient shaper ») : gain = écart entre enveloppe rapide et lente."""
    ax = np.abs(x) + 1e-9
    ef = signal.lfilter([1 - np.exp(-1 / (fast * SR))], [1, -np.exp(-1 / (fast * SR))], ax)
    es = signal.lfilter([1 - np.exp(-1 / (slow * SR))], [1, -np.exp(-1 / (slow * SR))], ax)
    g = np.clip(ef / es, 1.0, 8.0) ** (0.5 * amount)
    return x * g


def comp(x, thr_db=-18.0, ratio=3.0, att=0.003, rel=0.08, makeup=True):
    """Compresseur simple (crête lissée) : resserre la dynamique des moteurs et des queues."""
    ax = np.abs(x)
    ka, kr = np.exp(-1 / (att * SR)), np.exp(-1 / (rel * SR))
    env = np.empty(len(x))
    e = 0.0
    for i in range(len(x)):
        v = ax[i]
        e = ka * e + (1 - ka) * v if v > e else kr * e + (1 - kr) * v
        env[i] = e
    lv = 20 * np.log10(env + 1e-9) - 20 * np.log10(np.max(ax) + 1e-9)
    gr = np.where(lv > thr_db, (thr_db - lv) * (1 - 1 / ratio), 0.0)
    y = x * 10 ** (gr / 20)
    return y / (np.max(np.abs(y)) + 1e-9) * np.max(ax) if makeup else y


def unit(x):
    return x / (np.max(np.abs(x)) + 1e-12)


def mix(*layers, sec=None):
    """Superpose (signal, instant, gain)."""
    n = max(n_of(t) + len(y) for y, t, g in layers) if sec is None else n_of(sec)
    out = np.zeros(n)
    for y, t, g in layers:
        a = n_of(t)
        m = min(len(y), n - a)
        if m > 0:
            out[a:a + m] += g * y[:m]
    return out


def decay(x, tau, start=0.0):
    """Enveloppe exponentielle après [start] s (raccourcit une queue trop longue)."""
    t = np.arange(len(x)) / SR
    return x * np.where(t < start, 1.0, np.exp(-(t - start) / tau))


def loop_xfade(x, length, xf):
    """Boucle sans raccord : [length] s de [x] dont le début est fondu avec ce qui suit la fin (puissance constante)."""
    L, C = n_of(length), n_of(xf)
    s = x[:L + C].copy()
    out = s[:L].copy()
    k = np.linspace(0, 1, C)
    out[:C] = s[:C] * np.sin(0.5 * np.pi * k) + s[L:L + C] * np.cos(0.5 * np.pi * k)
    return out


def best_loop(x, t0, length, xf=0.06, search=0.03):
    """Choisit autour de [length] la longueur dont la fin ressemble le plus au début (corrélation), puis boucle."""
    a = n_of(t0)
    y = x[a:]
    C = n_of(xf)
    ref = y[:C]
    best_l, best_c = n_of(length), -2.0
    for L in range(n_of(length - search), n_of(length + search), 4):
        c = np.dot(ref, y[L:L + C]) / (np.linalg.norm(ref) * np.linalg.norm(y[L:L + C]) + 1e-12)
        if c > best_c:
            best_c, best_l = c, L
    return loop_xfade(y, best_l / SR, xf)


def sizzle_noise(sec, seed, lo=2500, hi=11000):
    r = np.random.default_rng(seed)
    n = n_of(sec)
    crackle = (r.random(n) > 0.992) * r.standard_normal(n) * 3.0 + r.standard_normal(n) * 0.25
    return unit(gs.band(crackle, lo, hi))


# ----------------------------------------------------------------------------- couche commune
def leaf(v):
    """Brindille qui casse + feuillage froissé (sous chaque coupe)."""
    sid, ts = [("452570", 0.0), ("452109", 0.47), ("251464", 0.03), ("452109", 1.43), ("251464", 0.03)][v]
    x = SRC(sid)
    t = best(x, 1, lo=1200, rel=30, t0=ts, t1=ts + 0.15)[0]
    snap = gs.highpass(seg(x, t - 0.003, t + 0.16, fo=0.06), 250)
    snap = decay(punch(snap, 0.8), 0.05, 0.02)
    rid, r0 = [("327894", 0.0), ("538152", 0.0), ("327894", 0.06), ("538152", 0.08), ("327894", 0.03)][v]
    rus = gs.band(seg(SRC(rid), r0, r0 + 0.34, fi=0.004, fo=0.12), 900, 11000)
    rus = decay(rus, 0.09, 0.03)
    out = mix((unit(snap), 0.0, 0.9), (unit(rus), 0.004, 0.55))
    return pitch(out, [1.0, 1.06, 0.95, 1.12, 0.88][v])


# ----------------------------------------------------------------------------- filière manuelle
def clip(v):
    """Coupe-ongles : « clic » sec et brillant, petit corps métallique."""
    x = SRC("154445")
    ts = best(x, 8, rel=12)
    t = ts[[0, 2, 4, 6][v] % len(ts)]
    y = seg(x, t - 0.002, t + 0.06, fo=0.03)                  # le « clic » de la lame
    c = SRC("189676")                                           # vraie coupe d'ongle : craquement et petite queue
    tc = best(c, 1)[0]
    nail = decay(seg(c, tc - 0.002, tc + 0.2, fo=0.08), 0.04, 0.01)
    rel = seg(x, t + 0.06, t + 0.2, fi=0.01, fo=0.05)          # le levier qui revient (ce qui suit dans la prise)
    body = np.r_[np.ones(20), np.zeros(n_of(0.1))]
    body = gs.reson(body, [2600, 2900, 2450, 3100][v], 9.0) * np.exp(-np.arange(len(body)) / (SR * 0.02))   # « tic » de métal
    out = mix((unit(punch(gs.highpass(y, 400), 0.6)), 0.0, 1.0), (unit(gs.highpass(nail, 600)), 0.001, 0.55),
              (unit(body), 0.0, 0.25), (rel, 0.06, 0.6 / (np.abs(y).max() + 1e-9)))
    out = peq(out, 5500, 2.5, 1.2)
    return pitch(out, [1.0, 1.04, 0.96, 1.08][v])


def scis(v):
    """Ciseaux de cuisine : glissement des lames puis « snip »."""
    x = SRC("788314")
    ts = best(x, 8, rel=10, sep=0.3)
    t = ts[[0, 2, 4, 6][v] % len(ts)]
    y = seg(x, t - 0.045, t + 0.20, fi=0.02, fo=0.08)         # le glissement qui précède compte
    y = punch(gs.highpass(y, 300), 0.5)
    y = peq(y, 3800, 2.5, 1.0)
    y = shelf(y, 9000, -2.0)
    return pitch(y, [1.0, 1.05, 0.95, 1.1][v])


def secat(v):
    """Sécateur : ressort, lames qui se croisent, « schlick » franc dans la tige."""
    x = SRC("789033")
    ts = best(x, 10, rel=10, sep=0.25)
    t = ts[[1, 3, 5, 7][v] % len(ts)]
    y = seg(x, t - 0.03, t + 0.22, fi=0.01, fo=0.08)
    y = punch(gs.highpass(y, 180), 0.8)
    y = peq(y, 2400, 3.0, 0.9)
    stem = SRC("452109")                                        # la tige verte qui cède sous la lame
    st = best(stem, 2, lo=1500, rel=30)[0]
    s = decay(gs.highpass(seg(stem, st - 0.002, st + 0.1, fo=0.04), 900), 0.02, 0.01)
    out = mix((unit(y), 0.0, 1.0), (unit(s), 0.03, 0.30))
    return gs.drive(pitch(out, [1.0, 0.95, 1.05, 0.92][v]), 1.4)


def shears(v):
    """Cisaille à haie : deux grandes lames qui claquent dans la haie — « tchac », corps grave, feuilles."""
    x = SRC("537754")                                           # vraie cisaille à haie manuelle : quatre coups francs
    ts = best(x, 4, rel=10, sep=0.6)
    t = ts[v % len(ts)]
    y = seg(x, t - 0.012, t + 0.32, fi=0.006, fo=0.12)
    y = punch(gs.highpass(y, 90), 0.8)
    out = y
    out = peq(out, 2200, 2.0, 0.8)
    return gs.drive(pitch(out, [1.0, 0.96, 1.04, 0.93][v]), 1.4)


def shark(v):
    """Requin-cisaille : mâchoire de métal qui claque (« CHOMP-schling ») et petit coup de dents rigolo."""
    x = SRC("537754")
    ts = best(x, 4, rel=10, sep=0.6)
    t = ts[(v + 2) % len(ts)]
    blade = punch(pitch(gs.highpass(seg(x, t - 0.01, t + 0.3, fo=0.1), 100), 0.82), 1.0)
    teeth = SRC("527489")
    tt_ = best(teeth, 12, rel=8, sep=0.1)
    tk = tt_[[0, 3, 6, 9][v] % len(tt_)]
    bite = punch(seg(teeth, tk - 0.004, tk + 0.12, fo=0.05), 1.0)
    clang = SRC("842171")
    ct = best(clang, 1)[0]
    ring = decay(seg(clang, ct, ct + 0.6, fo=0.2), 0.12, 0.03)
    ring = pitch(gs.highpass(ring, 600), [1.25, 1.12, 1.35, 1.18][v])
    out = mix((unit(blade), 0.0, 1.0), (unit(bite), 0.004, 0.75), (unit(ring), 0.008, 0.2),
              (gs.thump(230, 120, 0.12, 0.03), 0.0, 0.2))
    out = peq(out, 900, 2.0, 0.8)
    return gs.drive(out, 1.8)


def axe(v):
    """Hache du titan, coupes suivantes : « tchok » de bois lourd, éclats."""
    srcs = [("753925", 0), ("753925", 2), ("706978", 0), ("706978", 2)]
    sid, k = srcs[v]
    x = SRC(sid)
    ts = best(x, 6, lo=400, hi=8000, rel=10, sep=0.5)
    t = ts[k % len(ts)]
    y = seg(x, t - 0.004, t + 0.32, fo=0.12)
    y = punch(gs.highpass(y, 70), 0.9)
    y = shelf(y, 200, 2.0, high=False)
    y = peq(y, 2200, 2.5, 0.9)
    out = y
    return gs.drive(pitch(out, [1.0, 0.95, 1.04, 0.9][v]), 1.5)


WHOOSH = {"59992": (0.0, 0.42), "367182": (0.08, 0.5)}


def whoosh_src(sid):
    """Souffle de lame entier (son attaque est progressive : pas de détection d'attaque)."""
    t0, t1 = WHOOSH[sid]
    return seg(SRC(sid), t0, t1, fi=0.01, fo=0.08)


def axe_swing(v):
    """Élan de la hache : souffle lourd, grave mais audible sur un haut-parleur de téléphone."""
    y = pitch(whoosh_src(["59992", "367182", "59992"][v]), [0.72, 0.78, 0.66][v])
    y = gs.highpass(y, 120)
    y = peq(y, 900, 4.0, 0.7)
    y = peq(y, 2500, 3.0, 1.0)
    return gs.lowpass(y, 6000)


def tchak(v):
    """TCHAK ! (hache du titan, première coupe d'un geste) : élan, impact énorme, éclats, fer qui sonne."""
    x = SRC("767326")                                          # prise avec son propre élan avant l'impact
    ts = best(x, 4, lo=400, hi=8000, rel=8, sep=0.6)
    t = ts[[0, 1, 2][v] % len(ts)]
    hit = seg(x, t - 0.004, t + 0.6, fo=0.2)
    hit = shelf(punch(gs.highpass(hit, 50), 1.0), 140, 5.0, high=False)
    y2 = SRC("753925")
    t2 = best(y2, 6, lo=400, hi=8000, rel=10, sep=0.5)[[1, 3, 5][v] % 6]
    hit2 = punch(seg(y2, t2 - 0.004, t2 + 0.4, fo=0.15), 1.0)
    clang = SRC("842171")
    ct = best(clang, 1)[0]
    ring = pitch(decay(seg(clang, ct, ct + 0.6, fo=0.25), 0.2, 0.02), [0.55, 0.6, 0.5][v])
    swing = axe_swing(v % 3)
    pre = 0.07
    out = mix((swing[-n_of(0.12):] * np.linspace(0.3, 1, n_of(0.12)), 0.0, 0.5),
              (unit(hit), pre, 1.0), (unit(hit2), pre + 0.003, 0.5), (unit(ring), pre, 0.16),
              (gs.thump(170, 80, 0.3, 0.07), pre, 0.35))
    return gs.room(gs.drive(out, 1.6), 0.45, 0.12, 2300 + v, lo=160.0)


# ----------------------------------------------------------------------------- filière électrique
_LOOPS = {}


def motor_loop(sid, t0, length, lo=60.0, hi=14000.0, eq=None, xf=0.08):
    """Boucle de moteur : passage stable de la prise, égalisé, compressé, bouclé là où la forme d'onde se raccorde."""
    key = (sid, t0, length)
    if key not in _LOOPS:
        x = SRC(sid)
        y = gs.band(x, lo, hi)
        if eq:
            for f, g, q in eq:
                y = peq(y, f, g, q)
        y = y[n_of(t0):n_of(t0 + length + xf + 0.1)]
        y = comp(y, -10.0, 2.5, 0.005, 0.2)
        _LOOPS[key] = best_loop(y, 0.0, length, xf=xf)
    return _LOOPS[key].copy()


def steady_start(x, length, lo=200, hi=8000, skip=0.5):
    """Instant de départ du passage le plus stable (niveau régulier, fort) de [length] s."""
    y = gs.band(x, lo, hi)
    w = n_of(0.05)
    e = np.sqrt(np.convolve(y * y, np.ones(w) / w, mode="valid")[::w] + 1e-12)
    m = int(length / 0.05)
    best_i, best_s = 0, -1e9
    for i in range(int(skip / 0.05), len(e) - m):
        blk = 20 * np.log10(e[i:i + m])
        s = blk.mean() - 3.0 * blk.std()
        if s > best_s:
            best_s, best_i = s, i
    return best_i * 0.05


def mous_loop():
    x = SRC("658323")
    t = steady_start(x, 1.4)
    return motor_loop("658323", t, 1.2, 80, 12000, eq=[(3500, 2.0, 1.0)])


def mous_cut(v):
    """Tondeuse à moustache qui mord : le moteur ralentit un instant, les poils/brindilles crépitent."""
    loop = mous_loop()
    burst = np.tile(loop, 2)[:n_of(0.2)]
    k = np.linspace(0, 1, len(burst))
    rate = 1.0 - 0.10 * np.sin(np.pi * k)                       # charge : la hauteur plonge puis remonte
    idx = np.cumsum(rate)
    idx = idx[idx < len(burst) - 1]
    bog = np.interp(idx, np.arange(len(burst)), burst) * np.sin(np.pi * np.linspace(0, 1, len(idx))) ** 0.5
    x = SRC("154445")
    ts = best(x, 6, rel=12)
    c = seg(x, ts[v * 2 % len(ts)] - 0.002, ts[v * 2 % len(ts)] + 0.08, fo=0.04)
    crunch = sizzle_noise(0.12, 700 + v, 3000, 12000) * np.exp(-np.arange(n_of(0.12)) / (SR * 0.03))
    out = mix((unit(bog), 0.0, 0.75), (unit(c), 0.01, 0.6), (crunch, 0.012, 0.35))
    return pitch(out, [1.0, 1.05, 0.96][v])


def mini_loop():
    x = SRC("383446")
    t = steady_start(x, 1.3, 300, 6000)
    return motor_loop("383446", t, 1.1, 90, 11000, eq=[(1200, 2.0, 0.8)])


def mini_cut(v):
    """Mini-sécateur à pile : « vzzt » du moteur qui force + coup de lame."""
    loop = mini_loop()
    burst = np.tile(loop, 2)[:n_of(0.24)]
    burst = burst * np.sin(np.pi * np.linspace(0, 1, len(burst))) ** 0.7
    burst = pitch(burst, 1.12)                                  # moteur qui monte quand la gâchette claque
    blade = secat(v)
    return mix((unit(burst), 0.0, 0.55), (unit(blade), 0.03, 1.0))


def hedge_loop():
    x = SRC("654598")
    t = steady_start(x, 1.3, 150, 8000)
    return motor_loop("654598", t, 1.0, 70, 12000, eq=[(2500, 1.5, 0.8)])


def hedge_cut(v):
    """Taille-haie qui mord dans la haie : lames qui hachent, feuillage déchiqueté."""
    x = SRC("202767")                                           # début de la prise : les lames hachent (va-et-vient)
    t = 0.35 + 0.45 * v
    chew = seg(x, t, t + 0.26, fi=0.005, fo=0.06)
    chew = punch(gs.highpass(chew, 120), 0.7)
    leaf_ = leaf((v + 2) % 5)
    rip = sizzle_noise(0.2, 900 + v, 1800, 9000) * np.exp(-np.arange(n_of(0.2)) / (SR * 0.06))
    out = mix((unit(chew), 0.0, 0.8), (unit(leaf_), 0.005, 0.7), (rip, 0.0, 0.25))
    return pitch(out, [1.0, 1.04, 0.96][v])


# --- sabre laser de jardin : création originale (pas un son de film) : accord de deux bourdonnements désaccordés,
# formant de « verre » qui ondule, grésillement d'étincelles. Hauteur : si bémol (la musique du jardin).
SABER_F = 116.54


def _saber_core(sec, f, seed, wobble=1.0):
    t = np.arange(n_of(sec)) / SR
    r = np.random.default_rng(seed)
    a = gs.saw(np.full(len(t), f)) + 0.8 * gs.saw(np.full(len(t), f * 1.5017), 0.3) + 0.5 * gs.saw(np.full(len(t), f * 2.003), 0.6)
    body = gs.band(a, 140, 3200)
    form = 900 + 300 * wobble * np.sin(2 * np.pi * 0.625 * t + r.uniform(0, 6))
    glassy = gs.svf(a, form, 3.0)
    return unit(body) + 0.5 * unit(glassy)


def saber_loop():
    """Bourdonnement du sabre : boucle de 1,6 s, périodique par construction (aucun raccord)."""
    sec = 1.6                                                    # 1,6 s : nombre entier de périodes pour chaque oscillateur
    t = np.arange(n_of(sec)) / SR
    f = 1.0 / sec * round(SABER_F * sec)
    a = gs.saw(np.full(len(t), f)) + 0.8 * gs.saw(np.full(len(t), round(f * 1.5 * sec) / sec), 0.3) \
        + 0.5 * gs.saw(np.full(len(t), round(f * 2 * sec + 1) / sec), 0.6)
    a = gs._circular(lambda y: gs.band(y, 140, 3200), a)
    am = 1.0 + 0.06 * np.sin(2 * np.pi * 2.5 * t) + 0.03 * np.sin(2 * np.pi * 7.5 * t)
    spark = gs._periodic_noise(len(t), 5100, 3000, 9000)
    spark = spark * (0.4 + 0.6 * (np.sin(2 * np.pi * 5.0 * t) > 0.6))
    return comp(unit(a) * am + 0.08 * unit(spark), -12, 2.0, 0.005, 0.2)


def saber_on(v):
    """Allumage : la lame jaillit (montée de hauteur), crépite et se stabilise."""
    sec = 0.55
    n = n_of(sec)
    t = np.arange(n) / SR
    f = SABER_F * (0.45 + 0.55 * (1 - np.exp(-t / 0.07))) * [1.0, 1.06][v]
    a = gs.saw(f) + 0.8 * gs.saw(f * 1.5017, 0.3) + 0.5 * gs.saw(f * 2.003, 0.6)
    a = gs.svf(a, 300 + 3500 * np.exp(-t / 0.12), 1.5, "lp")
    env = np.minimum(1, t / 0.01) * (0.6 + 0.4 * np.exp(-t / 0.15)) * np.clip((sec - t) / 0.2, 0, 1)
    sp = SRC("189630")
    st = best(sp, 1)[0]
    spark = seg(sp, st, st + 0.15, fo=0.06)
    whoosh = gs.whoosh(0.25, 600, 4000, 1500, 5200 + v, 1.4, peak=0.25)
    return mix((unit(a) * env, 0.0, 1.0), (unit(spark), 0.0, 0.45), (whoosh, 0.0, 0.35))


def saber_swing(v):
    """Élan du sabre : le bourdonnement passe devant l'oreille (montée-descente) et souffle."""
    sec = [0.38, 0.42, 0.34, 0.46][v]
    n = n_of(sec)
    k = np.linspace(0, 1, n)
    bend = 1.0 + [0.22, 0.18, 0.26, 0.15][v] * np.sin(np.pi * k) ** 2
    t = np.arange(n) / SR
    f = SABER_F * bend
    a = gs.saw(f) + 0.8 * gs.saw(f * 1.5017, 0.3) + 0.5 * gs.saw(f * 2.003, 0.6)
    a = gs.svf(a, 600 + 2600 * np.sin(np.pi * k) ** 2, 1.4, "lp")
    env = np.sin(np.pi * k) ** 1.5
    w = pitch(whoosh_src(["59992", "367182", "59992", "367182"][v]), [1.1, 0.95, 1.2, 0.9][v])
    w = peq(gs.highpass(w, 300), 2500, 4.0, 0.8)
    return mix((unit(a) * env, 0.0, 1.0), (unit(w), 0.03, 0.55))


def saber_cut(v):
    """Coupe au sabre : la lame grésille dans la sève (étincelles, chuintement), le bourdonnement hoquette."""
    sp = SRC("396470")
    t0 = [1.0, 4.6, 8.9][v]
    crackle = gs.highpass(seg(sp, t0, t0 + 0.3, fi=0.002, fo=0.12), 1800)
    crackle = decay(crackle, 0.07, 0.03)
    hiss = sizzle_noise(0.4, 5400 + v, 3000, 12000) * np.exp(-np.arange(n_of(0.4)) / (SR * 0.09))   # sève qui chuinte
    hiss = hiss * np.minimum(1, np.arange(len(hiss)) / n_of(0.01))
    sec = 0.3
    n = n_of(sec)
    tt_ = np.arange(n) / SR
    f = SABER_F * (1.35 - 0.35 * (1 - np.exp(-tt_ / 0.05))) * [1.0, 1.05, 0.95][v]
    a = gs.saw(f) + 0.8 * gs.saw(f * 1.5017, 0.3)
    a = gs.band(a, 200, 4000) * np.exp(-tt_ / 0.09) * np.minimum(1, tt_ / 0.004)
    out = mix((unit(crackle), 0.0, 0.8), (hiss, 0.004, 0.4), (unit(a), 0.0, 0.65))
    return gs.room(out, 0.2, 0.08, 5300 + v)


def saw_loop():
    x = SRC("431741")
    t = steady_start(x, 1.5, 150, 6000, skip=8.0)
    return motor_loop("431741", t, 1.2, 60, 12000, eq=[(180, 2.0, 0.8), (3000, 1.5, 1.0)])


def saw_rev(v):
    """Coup d'accélérateur de la tronçonneuse (au moment où le doigt se pose)."""
    x = SRC("402752")
    ts = best(x, 4, lo=100, hi=4000, rel=10, rise=8, sep=1.0)
    t = ts[v % len(ts)]
    y = seg(x, t - 0.02, t + 0.6, fi=0.01, fo=0.2)
    return comp(gs.highpass(y, 60), -12, 2.5)


def saw_cut(v):
    """La chaîne mord le bois : grognement du moteur qui peine, copeaux."""
    x = SRC("185579")
    t = steady_start(x, 0.6, 200, 6000, skip=5.0) + 0.7 * v
    bite = seg(x, t, t + 0.36, fi=0.01, fo=0.12)
    bite = punch(gs.highpass(bite, 70), 0.6)
    chips = sizzle_noise(0.3, 1100 + v, 1500, 7000) * np.exp(-np.arange(n_of(0.3)) / (SR * 0.08))
    snap = leaf((v + 1) % 5)
    out = mix((unit(bite), 0.0, 1.0), (chips, 0.02, 0.25), (unit(snap), 0.01, 0.4))
    return pitch(out, [1.0, 1.05, 0.95][v])


def _scifi_layer(n, f0, seed):
    """Couche « réacteur » de la tronçonneuse nucléaire : bourdonnement chorus + gazouillis d'énergie, périodique."""
    t = np.arange(n) / SR
    sec = n / SR
    f = round(f0 * sec) / sec
    a = gs.saw(np.full(n, f)) + gs.saw(np.full(n, (round(f0 * sec) + 1) / sec), 0.5) + 0.6 * gs.saw(np.full(n, round(f0 * 2 * sec + 3) / sec), 0.2)
    a = gs._circular(lambda y: gs.band(y, 250, 5000), a)
    wob = 1.0 + 0.35 * np.sin(2 * np.pi * round(3.0 * sec) / sec * t)
    zz = gs._periodic_noise(n, seed, 4000, 10000) * (np.sin(2 * np.pi * round(10 * sec) / sec * t) > 0.7)
    return unit(a) * wob + 0.35 * unit(zz)


def nuke_loop():
    base = saw_loop()
    sci = _scifi_layer(len(base), 233.08, 6100)
    return comp(unit(base) + 0.45 * sci, -10, 2.5, 0.005, 0.2)


def nuke_rev(v):
    """Tronçonneuse NUCLÉAIRE au démarrage : coup d'accélérateur + charge d'énergie qui monte."""
    rev = saw_rev(v)
    charge = seg(SRC("592573"), 0.0, 0.9, fi=0.005, fo=0.2)   # la charge monte dès le début de la prise
    charge = pitch(charge, [1.25, 1.4][v])
    return mix((unit(rev), 0.0, 0.8), (unit(charge), 0.0, 0.5))


def nuke_cut(v):
    """Coupe NUCLÉAIRE : la chaîne mord + décharge électrique qui claque + petit « piou » d'énergie."""
    bite = saw_cut(v)
    sp = SRC("396470")
    ts = best(sp, 6, lo=2000, rel=12, sep=0.12)
    zap = punch(seg(sp, ts[(v * 2 + 1) % len(ts)] - 0.002, ts[(v * 2 + 1) % len(ts)] + 0.15, fo=0.06), 1.0)
    sec = 0.18
    tt_ = np.arange(n_of(sec)) / SR
    f = 2200 * np.exp(-tt_ / 0.05) + 500
    pew = gs.sine(f) * np.exp(-tt_ / 0.05) * np.minimum(1, tt_ / 0.002)
    return mix((unit(bite), 0.0, 1.0), (unit(zap), 0.0, 0.6), (pew, 0.005, 0.25))


def nuke(v):
    """Laser de la tronçonneuse NUCLÉAIRE : la charge monte, le rayon part, tout l'écran est tranché."""
    charge = pitch(seg(SRC("592573"), 0.0, 1.0, fi=0.005, fo=0.05), [1.6, 1.8][v])
    cl = len(charge) / SR
    bs = 0.45
    tb = np.arange(n_of(bs)) / SR
    vib = 1.0 + 0.012 * np.sin(2 * np.pi * 31 * tb)
    beam = gs.saw(gs.BB4 * 2 * vib) + gs.saw(gs.BB4 * 2.007 * vib, 0.4) + 0.6 * gs.saw(gs.BB4 * 3 * vib, 0.2)
    beam = unit(gs.band(beam, 700, 6000)) * gs.hump(bs, 0.06, 0.8)
    sp = SRC("396470")
    ts = best(sp, 6, lo=2000, rel=12, sep=0.12)
    zaps = [punch(seg(sp, tz - 0.002, tz + 0.15, fo=0.06), 1.0) for tz in ts[:4]]
    rev = saw_rev(v)
    whoosh = gs.whoosh(0.7, 5000, 2500, 300, 6200 + v, 0.9, peak=0.08)
    layers = [(unit(charge), 0.0, 0.6), (beam, cl - 0.02, 0.5), (unit(rev), cl - 0.08, 0.6),
              (gs.thump(180, 80, 0.4, 0.09), cl, 0.35), (whoosh, cl, 0.6)]
    for i, z in enumerate(zaps):
        layers.append((unit(z), cl + 0.02 + 0.07 * i, 0.5 - 0.08 * i))
    return gs.room(mix(*layers), 0.6, 0.18, 6300 + v, lo=160.0)


# ----------------------------------------------------------------------------- Tranche : lame qui fend l'air
def swish(v):
    """Lame qui fend l'air (début d'un geste de Tranche, outils manuels) : vrai souffle de lame."""
    y = pitch(whoosh_src(["59992", "367182", "59992", "367182", "59992"][v]), [1.0, 1.0, 1.15, 1.12, 0.88][v])
    y = peq(gs.highpass(y, 250), 2800, 5.0, 0.7)               # l'air qui siffle, audible sur un téléphone
    return y


# ----------------------------------------------------------------------------- catalogue
# clé, variantes, fonction, sonie visée (pondérée K, partie active), boucle
SOUNDS = [
    ("gt_leaf", 5, leaf, -19.0, False),
    ("gt_clip", 4, clip, -19.0, False),
    ("gt_scis", 4, scis, -18.5, False),
    ("gt_secat", 4, secat, -17.5, False),
    ("gt_shears", 4, shears, -16.5, False),
    ("gt_shark", 4, shark, -16.0, False),
    ("gt_axe", 4, axe, -15.5, False),
    ("gt_axe_swing", 3, axe_swing, -20.0, False),
    ("gz_tchak", 3, tchak, -13.5, False),
    ("gt_mous_loop", 1, mous_loop, -24.0, True),
    ("gt_mous_cut", 3, mous_cut, -19.0, False),
    ("gt_mini_loop", 1, mini_loop, -24.0, True),
    ("gt_mini_cut", 3, mini_cut, -17.5, False),
    ("gt_hedge_loop", 1, hedge_loop, -23.0, True),
    ("gt_hedge_cut", 3, hedge_cut, -17.5, False),
    ("gt_saber_loop", 1, saber_loop, -24.0, True),
    ("gt_saber_on", 2, saber_on, -17.0, False),
    ("gt_saber_swing", 4, saber_swing, -19.0, False),
    ("gt_saber_cut", 3, saber_cut, -17.0, False),
    ("gt_saw_loop", 1, saw_loop, -22.5, True),
    ("gt_saw_rev", 2, saw_rev, -18.0, False),
    ("gt_saw_cut", 3, saw_cut, -16.5, False),
    ("gt_nuke_loop", 1, nuke_loop, -22.0, True),
    ("gt_nuke_rev", 2, nuke_rev, -17.0, False),
    ("gt_nuke_cut", 3, nuke_cut, -16.0, False),
    ("gz_nuke", 2, nuke, -13.5, False),
    ("gz_swish", 5, swish, -20.0, False),
]


def file_name(key, v):
    return "sfx_%s.ogg" % key if v == 0 else "sfx_%s_%d.ogg" % (key, v + 1)


def render(key, count, fn, target, loop, v):
    x = fn(v) if count > 1 else fn()
    y = gs.finish(x, target, loop=loop, fade_out=0.06 if len(x) > SR else 0.03)
    # son très bref et pointu que le limiteur empêche d'atteindre son niveau : on le densifie (saturation douce),
    # pour que toutes les variantes d'un outil sonnent aussi fort
    for _ in range(3):
        if loop or gs.loud(y) >= target - 1.0:
            break
        x = gs.drive(x, 2.0)
        y = gs.finish(x, target, loop=loop, fade_out=0.06 if len(x) > SR else 0.03)
    return y


# ----------------------------------------------------------------------------- planche d'écoute
ORDER = [  # atelier : filière manuelle puis électrique
    ("Coupe-ongles", "gt_clip", None, None, None), ("Ciseaux de cuisine", "gt_scis", None, None, None),
    ("Sécateur", "gt_secat", None, None, None), ("Cisaille à haie", "gt_shears", None, None, None),
    ("Requin-cisaille", "gt_shark", None, None, None), ("Hache du titan", "gt_axe", None, None, "gt_axe_swing"),
    ("Tondeuse à moustache", "gt_mous_cut", "gt_mous_loop", None, None),
    ("Mini-sécateur à pile", "gt_mini_cut", "gt_mini_loop", None, None),
    ("Taille-haie", "gt_hedge_cut", "gt_hedge_loop", None, None),
    ("Sabre laser de jardin", "gt_saber_cut", "gt_saber_loop", "gt_saber_on", "gt_saber_swing"),
    ("Tronçonneuse", "gt_saw_cut", "gt_saw_loop", "gt_saw_rev", None),
    ("Tronçonneuse NUCLÉAIRE", "gt_nuke_cut", "gt_nuke_loop", "gt_nuke_rev", None),
]
# volumes du jeu (audio/GardenSfx.kt) pour que la planche sonne comme dans la partie
GAIN = {"gt_clip": 0.80, "gt_scis": 0.85, "gt_secat": 0.90, "gt_shears": 0.95, "gt_shark": 0.95, "gt_axe": 1.0,
        "gt_mous_cut": 0.70, "gt_mini_cut": 0.80, "gt_hedge_cut": 0.80, "gt_saber_cut": 0.85, "gt_saw_cut": 0.85, "gt_nuke_cut": 0.90}
LEAFG = {"gt_clip": 0.30, "gt_scis": 0.40, "gt_secat": 0.50, "gt_shears": 0.55, "gt_shark": 0.50, "gt_axe": 0.55,
         "gt_mous_cut": 0.30, "gt_mini_cut": 0.45, "gt_hedge_cut": 0.55, "gt_saber_cut": 0.30, "gt_saw_cut": 0.50, "gt_nuke_cut": 0.40}
LOOPV = {"gt_mous_loop": 0.42, "gt_mini_loop": 0.42, "gt_hedge_loop": 0.48, "gt_saber_loop": 0.45, "gt_saw_loop": 0.50, "gt_nuke_loop": 0.50}


def demo(bank, path):
    rng = np.random.default_rng(7)
    out = [np.zeros(n_of(0.5))]
    for name, cut, loop, start, swing in ORDER:
        cuts = bank[cut]
        leaves = bank["gt_leaf"]
        if loop is None:
            sec = 3.2
            buf = np.zeros(n_of(sec))

            def put(y, t, g):
                a = n_of(t)
                m = min(len(y), len(buf) - a)
                buf[a:a + m] += g * y[:m]
            times = [0.25, 0.85, 1.35, 1.95, 2.4]
            for i, t in enumerate(times):
                if swing:
                    sw = bank[swing][i % len(bank[swing])]
                    put(sw, t - 0.12, 0.75)
                if cut == "gt_axe" and i == 0:
                    put(bank["gz_tchak"][0], t - 0.07, 1.0)
                else:
                    put(pitch(cuts[i % len(cuts)], rng.uniform(0.95, 1.06)), t, GAIN[cut])
                put(pitch(leaves[i % len(leaves)], rng.uniform(0.9, 1.12)), t, LEAFG[cut])
        else:
            sec = 4.2
            buf = np.zeros(n_of(sec))

            def put(y, t, g):
                a = n_of(t)
                m = min(len(y), len(buf) - a)
                buf[a:a + m] += g * y[:m]
            lp = bank[loop][0]
            run = np.tile(lp, int(np.ceil(3.6 * SR / len(lp))) + 1)[:n_of(3.6)]
            # le geste accélère au milieu : légère montée de hauteur (comme setRate dans le jeu)
            k = np.linspace(0, 1, len(run))
            rate = 1.0 + 0.08 * np.sin(np.pi * k) ** 2
            idx = np.cumsum(rate)
            idx = idx[idx < len(run) - 1]
            run = np.interp(idx, np.arange(len(run)), run)
            env = np.minimum(1, np.arange(len(run)) / n_of(0.03)) * np.clip((len(run) - np.arange(len(run))) / n_of(0.14), 0, 1) ** 2
            put(run * env, 0.1, LOOPV[loop])
            if start:
                put(bank[start][0], 0.1, 0.75)
            times = [1.6, 2.05, 2.45, 2.9, 3.3]
            for i, t in enumerate(times):
                if swing:
                    put(bank[swing][i % len(bank[swing])], t - 0.15, 0.65)
                put(pitch(cuts[i % len(cuts)], rng.uniform(0.95, 1.06)), t, GAIN[cut])
                put(pitch(leaves[i % len(leaves)], rng.uniform(0.9, 1.12)), t, LEAFG[cut])
            if cut == "gt_nuke_cut":
                put(bank["gz_nuke"][0], 3.45, 1.0)
                buf = np.concatenate([buf, np.zeros(n_of(1.0))])
        out.append(buf)
        out.append(np.zeros(n_of(1.0)))
    x = np.concatenate(out)
    pk = np.max(np.abs(x))
    if pk > gs.CEILING:
        x = gs.limiter(x)
    with tempfile.TemporaryDirectory() as tmp:
        gs.to_ogg(x, path, tmp)
    return x


def main():
    global SRC
    ap = argparse.ArgumentParser(description="Sons des outils du Jardinier Zen (enregistrements CC0 retravaillés)")
    ap.add_argument("--out", default=None, help="dossier de sortie (défaut : app/src/main/res/raw)")
    ap.add_argument("--cache", default=str(ROOT / ".tmp" / "garden_tool_src"), help="dossier des prises téléchargées")
    ap.add_argument("--only", nargs="*", default=None, help="préfixes de clés à produire")
    ap.add_argument("--wav", action="store_true", help="écrit aussi les .wav")
    ap.add_argument("--demo", default=None, help="planche d'écoute .ogg (n'écrit pas les sons)")
    a = ap.parse_args()
    SRC = Src(a.cache)
    if a.demo:
        bank = {}
        for key, count, fn, target, loop in SOUNDS:
            bank[key] = [render(key, count, fn, target, loop, v) for v in range(count)]
        demo(bank, a.demo)
        print("planche :", a.demo)
        return 0
    out = Path(a.out) if a.out else ROOT / "app" / "src" / "main" / "res" / "raw"
    out.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        for key, count, fn, target, loop in SOUNDS:
            if a.only and not any(key.startswith(p) for p in a.only):
                continue
            for v in range(count):
                x = render(key, count, fn, target, loop, v)
                ogg = out / file_name(key, v)
                gs.to_ogg(x, ogg, tmp)
                if a.wav:
                    sf.write(out / (ogg.stem + ".wav"), x, SR, subtype="PCM_16")
                print("%-26s %5.2f s  sonie %6.1f  crête %5.1f dB  %5.1f ko" % (
                    ogg.name, len(x) / SR, gs.loud(x), 20 * np.log10(np.max(np.abs(x)) + 1e-12), ogg.stat().st_size / 1024.0))
    return 0


if __name__ == "__main__":
    sys.exit(main())
