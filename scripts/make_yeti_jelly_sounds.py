# -*- coding: utf-8 -*-
"""
« Le lancer du yéti » (sfx_yt_*.ogg) et « Les Gommimaux » (sfx_gm_*.ogg) : leurs sons, tirés de VRAIS enregistrements libres.

Yéti : boules de neige qui s'écrasent, pas dans la neige profonde, massue de bois, règle qui vibre, tambours, souffles, grelots.
Gommimaux : bulles aspirées, boue, savon, mousse mouillée, ballons, glace, célesta, marimba et harpe.
Chaque son est un empilement (attaque + corps + queue), l'aigu adouci, le niveau tenu par un limiteur ; plusieurs prises pour
ce qui revient souvent. Les notes suivent la musique de chaque jeu (sol majeur pour le yéti, mi bémol majeur pour les Gommimaux).
TossSound.kt et JellyEar.kt disent quand, à quelle hauteur et à quel niveau on les joue.

    python scripts/make_yeti_jelly_sounds.py --out DOSSIER       -> écrit les .ogg dans DOSSIER (à écouter d'abord)
    python scripts/make_yeti_jelly_sounds.py                     -> écrit dans app/src/main/res/raw
    python scripts/make_yeti_jelly_sounds.py --only hit,burst    -> seulement ces familles

Prises : FSD50K (extraits de Freesound, chacun sous sa licence ; ici seulement CC0 et CC BY), VSCO 2 CE et VCSL (CC0).
Elles sont téléchargées une fois dans --cache (défaut : .tmp/src, ignoré par git). Auteurs et licences : SOURCES et
CREDITS-ASSETS.md. Dépendances : numpy, scipy, soundfile, ffmpeg (PATH).
"""
import argparse
import subprocess
import sys
import urllib.parse
import urllib.request
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy import signal

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_garden_sfx as gs   # noqa: E402  (sonie BS.1770, limiteur)

SR = 44100
ROOT = Path(__file__).resolve().parent.parent
CACHE = ROOT / ".tmp" / "src"
FSD = "https://huggingface.co/datasets/Fhrozen/FSD50k/resolve/main/clips/%s/%s.wav"
VSCO = "https://raw.githubusercontent.com/sgossner/VSCO-2-CE/master/"
VCSL = "https://raw.githubusercontent.com/sgossner/VCSL/master/"

# numéro Freesound -> (partie de FSD50K, licence, auteur, titre)
SOURCES = {
    "32638": ("dev", "CC0", "carrigsound", "Step 12.wav"),
    "53764": ("dev", "CC BY", "digifishmusic", "PloppyMix_2.wav"),
    "54850": ("dev", "CC0", "qubodup", "Rubber Metal Wood Impact Collision Bang"),
    "65925": ("eval", "CC BY", "juskiddink", "snowball to door.wav"),
    "82110": ("dev", "CC0", "Gniffelbaf", "Balloon-Burst-02-edit.wav"),
    "82801": ("dev", "CC0", "payattention", "snapping ruler vibration.aif"),
    "85604": ("dev", "CC BY", "JanKoehl", "walk-mud01.wav"),
    "88511": ("dev", "CC BY", "GagaMan", "squish.wav"),
    "148972": ("dev", "CC0", "Adam_N", "Squelch_4.wav"),
    "178021": ("dev", "CC0", "LampEight", "Soapy Hands"),
    "180328": ("dev", "CC0", "Aeonemi", "Soft Wind Blowing.mp3"),
    "211160": ("dev", "CC BY", "S. Dedalus", "Ice in glass 5.wav"),
    "215137": ("dev", "CC BY", "THEWULFMAN", "Snow Footsteps Foley 1222014.flac"),
    "231852": ("eval", "CC0", "alegemaate", "Walk Snow"),
    "234172": ("dev", "CC BY", "Terhen", "Balloon_Burst_Pop_2.wav"),
    "234195": ("dev", "CC BY", "Terhen", "Balloon_Creak_Short_Twist_Multiple_4.wav"),
    "235373": ("dev", "CC BY", "jessepash", "Creature10.wav"),
    "235377": ("dev", "CC BY", "jessepash", "Creature3.wav"),
    "257050": ("dev", "CC BY", "Jagadamba", "Door handle spring"),
    "257052": ("dev", "CC BY", "Jagadamba", "Door handle spring"),
    "262699": ("dev", "CC0", "mamos2", "Walking on Snow"),
    "263905": ("dev", "CC0", "JarredGibb", "Ice 1"),
    "265109": ("eval", "CC BY", "nickrave", "Soapy SQUELCH.wav"),
    "269847": ("dev", "CC BY", "iujhu", "snow_5.wav"),
    "269860": ("dev", "CC BY", "iujhu", "snow_24.wav"),
    "269864": ("dev", "CC BY", "iujhu", "snow_22.wav"),
    "324529": ("dev", "CC0", "Adam_N", "Pop Balloon 3.wav"),
    "330247": ("dev", "CC0", "Adam_N", "Rubber squeeze 8.wav"),
    "333900": ("dev", "CC BY", "TheDweebMan", "Winter, Windy (Looped)"),
    "335760": ("dev", "CC0", "j1987", "wet_rubber_footsteps.wav"),
    "336014": ("dev", "CC BY", "S. Dedalus", "windwand2.aiff"),
    "337467": ("dev", "CC BY", "eardeer", "blub_short_12.wav"),
    "337471": ("dev", "CC BY", "eardeer", "blub_short_16.wav"),
    "337474": ("dev", "CC BY", "eardeer", "blub_short_13.wav"),
    "337475": ("dev", "CC BY", "eardeer", "blub_short_18.wav"),
    "337476": ("dev", "CC BY", "eardeer", "blub_short_17.wav"),
    "337484": ("dev", "CC BY", "eardeer", "suck_out_6.wav"),
    "337487": ("dev", "CC BY", "eardeer", "blubbels_soft_long_2.wav"),
    "337495": ("dev", "CC BY", "eardeer", "suck_out_3.wav"),
    "337498": ("dev", "CC BY", "eardeer", "blub_short_21.wav"),
    "337499": ("dev", "CC BY", "eardeer", "blub_short_20.wav"),
    "337500": ("dev", "CC BY", "eardeer", "blub_short_2.wav"),
    "337501": ("dev", "CC BY", "eardeer", "blub_short_19.wav"),
    "337503": ("dev", "CC BY", "eardeer", "blub_short_4.wav"),
    "337504": ("dev", "CC BY", "eardeer", "blub_short_3.wav"),
    "337506": ("dev", "CC BY", "eardeer", "blub_short_7.wav"),
    "337508": ("dev", "CC BY", "eardeer", "suck_in_9.wav"),
    "337513": ("dev", "CC BY", "eardeer", "suck_in_3.wav"),
    "340861": ("eval", "CC BY", "passAirmangrace", "BabyBirdChirp_Single_Mono_bip.wav"),
    "361030": ("dev", "CC0", "gprosser", "splat2.ogg"),
    "380273": ("dev", "CC0", "Glitchedtones", "Ice Cubes Drop Glass 04.wav"),
    "386222": ("dev", "CC0", "ldezem", "Wood - Chopping 4"),
    "398897": ("dev", "CC0", "Anthousai", "paper - crumple 02.wav"),
    "404327": ("dev", "CC BY", "pfranzen", "Male grunts and groans"),
    "405632": ("dev", "CC0", "Anthousai", "footsteps - ice 03.wav"),
    "406073": ("dev", "CC0", "Anthousai", "water - ice - cooler - dropping a chunk of ice into cooler 01.wav"),
    "406074": ("dev", "CC0", "Anthousai", "water - ice - cooler - dropping a chunk of ice into cooler 08.wav"),
    "406076": ("dev", "CC0", "Anthousai", "water - ice - cooler - dropping a chunk of ice into cooler 06.wav"),
    "406270": ("dev", "CC0", "Anthousai", "hit - wooden 04.wav"),
    "406273": ("dev", "CC0", "Anthousai", "hit - wooden 01.wav"),
    "406276": ("dev", "CC0", "Anthousai", "hit - wooden 06.wav"),
    "406278": ("dev", "CC0", "Anthousai", "hit - wooden 09.wav"),
    "406643": ("dev", "CC0", "tlcolbe", "Blowing Out Candle_harsh.wav"),
    "406645": ("dev", "CC0", "tlcolbe", "Blowing Out Candle_bigger breath.wav"),
    "409643": ("dev", "CC0", "las98", "7. Aleteo 2.wav"),
    "410629": ("dev", "CC BY", "pjcohen", "Celesta_D6.wav"),
    "410632": ("dev", "CC BY", "pjcohen", "Celesta_E5.wav"),
    "410637": ("dev", "CC BY", "pjcohen", "Celesta_E6.wav"),
    "410640": ("dev", "CC BY", "pjcohen", "Celesta_C5.wav"),
    "410641": ("dev", "CC BY", "pjcohen", "Celesta_C4.wav"),
    "410643": ("dev", "CC BY", "pjcohen", "Celesta_C6.wav"),
    "410648": ("dev", "CC BY", "pjcohen", "Celesta_D#4.wav"),
    "410649": ("dev", "CC BY", "pjcohen", "Celesta_G5.wav"),
    "410651": ("dev", "CC BY", "pjcohen", "Celesta_G6.wav"),
    "410653": ("dev", "CC BY", "pjcohen", "Celesta_G4.wav"),
    "410656": ("dev", "CC BY", "pjcohen", "Celesta_A3.wav"),
    "410658": ("dev", "CC BY", "pjcohen", "Celesta_A#5.wav"),
    "410669": ("dev", "CC BY", "pjcohen", "Celesta_F4.wav"),
    "410676": ("dev", "CC BY", "pjcohen", "Celesta_A#4.wav"),
    "416967": ("dev", "CC BY", "InspectorJ", "Running, Ice, A.wav"),
    "420876": ("dev", "CC BY", "InspectorJ", "Digging, Ice, Hammer, C.wav"),
    "420878": ("dev", "CC BY", "InspectorJ", "Digging, Ice, Hammer, A.wav"),
    "422496": ("dev", "CC BY", "Nightflame", "Swinging staff whoosh (low) 02.wav"),
    "422498": ("dev", "CC BY", "Nightflame", "Swinging staff whoosh (low) 08.wav"),
    "422511": ("dev", "CC BY", "Nightflame", "Swinging staff whoosh (strong) 06.wav"),
    "422512": ("dev", "CC BY", "Nightflame", "Swinging staff whoosh (strong) 10.wav"),
    "422513": ("dev", "CC BY", "Nightflame", "Swinging staff whoosh (strong) 04.wav"),
    "426204": ("dev", "CC BY", "kev_durr", "Chipping Large Ice Block 2.wav"),
    "426205": ("dev", "CC BY", "kev_durr", "Chipping large Ice Block 1.wav"),
    "426206": ("dev", "CC BY", "kev_durr", "Torch_Swinging Quickly 1.wav"),
    "426207": ("dev", "CC BY", "kev_durr", "Torch_Swinging_ medium speed 1.wav"),
}

# ----------------------------------------------------------------------------- instruments : note MIDI réelle -> fichier
_M, _P = "Percussion/Marimba/Marimba_hit_Outrigger_%s_loud_01.wav", "Percussion/%s_Sum.wav"
INSTR = {
    "marimba": (VSCO, {48: _M % "C2", 55: _M % "G2", 59: _M % "B2", 65: _M % "F3", 72: _M % "C4", 79: _M % "G4", 83: _M % "B4", 89: _M % "F5", 96: _M % "C6"}),
    "glock": (VSCO, {k: f"Percussion/Glock/glock_medium_{v}.wav" for k, v in {79: "G4", 84: "C5", 91: "G5", 96: "C6", 103: "G6"}.items()}),
    "celesta": (None, {57: "410656", 60: "410641", 63: "410648", 65: "410669", 67: "410653", 70: "410676", 72: "410640", 76: "410632", 79: "410649", 82: "410658", 84: "410643", 86: "410629", 88: "410637", 91: "410651"}),
    "harp": (VCSL, {k: f"Chordophones/Composite Chordophones/Concert Harp/KSHarp_{v}_mf1.wav" for k, v in {52: "E3", 55: "G3", 59: "B3", 62: "D4", 65: "F4", 69: "A4", 72: "C5", 76: "E5", 79: "G5", 83: "B5", 86: "D6", 89: "F6"}.items()}),
    "cello": (VSCO, {k: f"Strings/Cello Section/susvib/susvib_{v}_v1_1.wav" for k, v in {43: "G1", 47: "B1", 57: "A2", 60: "C3", 64: "E3"}.items()}),
    "viola": (VSCO, {k: f"Strings/Viola Section/susvib/ViolaEns_susvib_{v}_v1_1.wav" for k, v in {55: "G2", 59: "B2", 62: "D3", 65: "F3", 69: "A3", 72: "C4"}.items()}),
    "violin": (VSCO, {k: f"Strings/Violin Section/susVib/VlnEns_susVib_{v}_v1.wav" for k, v in {66: "F#3", 69: "A3", 72: "C4", 76: "E4", 79: "G4", 83: "B4", 86: "D5"}.items()}),
    "horn": (VSCO, {k: f"Brass/F Horn/sus/MOHorn_sus_{v}_v2_1.wav" for k, v in {51: "D#1", 53: "F2", 55: "G1", 57: "A2", 60: "C3"}.items()}),
    "pizz": (VSCO, {k: f"Strings/Cello Section/pizzT/pizzT_{v}_v1_RR1.wav" for k, v in {48: "C1", 50: "D2", 53: "F2", 57: "A2", 60: "C3", 64: "E3", 67: "G3", 71: "B3"}.items()}),
}
DRUMS = {
    "bd3": _P % "BDrumNewhit_v3_rr1", "bd5": _P % "BDrumNewhit_v5_rr1", "bd5b": _P % "BDrumNewhit_v5_rr2", "bd6": _P % "BDrumNewhit_v6_rr1", "bd7": _P % "BDrumNewhit_v7_rr1", "bd7b": _P % "BDrumNewhit_v7_rr2",
    "tumba": _P % "Tumba-HitN_v3_rr1", "conga": _P % "Conga-HitN_v3_rr1", "quinto": _P % "Quinto-HitN_v3_rr1",
    "loghi": _P % "LogDrumHi_MedM_v3_rr1", "loglo": _P % "LogDrumLo_MedM_v3_rr1",
    "bells1": "Percussion/Sleighbells_Hit_v1_rr1_Mid.wav", "bells2": "Percussion/Sleighbells_Hit_v1_rr2_Mid.wav",
    "tree1": _P % "BellTree_Stroke1_v1", "tree2": _P % "BellTree_Stroke2_v1", "tree3": _P % "BellTree_Stroke3_v1", "timp": "Percussion/Timpani/Timpani1_Hit_v3_rr1_Sum.wav",
}
_mem = {}


def fetch(url, dst):
    if not dst.exists():
        dst.parent.mkdir(parents=True, exist_ok=True)
        data = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"}), timeout=90).read()
        if data[:4] != b"RIFF":
            raise RuntimeError("pas un WAV : " + url)
        dst.write_bytes(data)
    return dst


def load(p):
    x, sr = sf.read(str(p), always_2d=True)
    x = x.mean(axis=1)
    if sr != SR:
        g = np.gcd(SR, sr)
        x = signal.resample_poly(x, SR // g, sr // g)
    x = x - x.mean()
    return x / (np.abs(x).max() + 1e-9)


def src(k):
    """La prise [k], mono, 44,1 kHz, crête à 1."""
    if k not in _mem:
        if k in DRUMS or "/" in k:
            f = DRUMS.get(k, k)
            lib, d = (VCSL, "vcsl") if "Harp/" in f else (VSCO, "vsco-2-ce")
            _mem[k] = load(fetch(lib + urllib.parse.quote(f), CACHE / d / Path(f).name.replace("#", "s")))
        else:
            _mem[k] = load(fetch(FSD % (SOURCES[k][0], k), CACHE / "fsd" / (k + ".wav")))
    return _mem[k]


# ----------------------------------------------------------------------------- petits outils
def n_(t): return int(round(t * SR))
def rng(*k): return np.random.default_rng(list(k))
def hp(x, f, o=2): return signal.sosfilt(signal.butter(o, f, "highpass", fs=SR, output="sos"), x)
def lp(x, f, o=2): return signal.sosfilt(signal.butter(o, min(f, SR * .45), "lowpass", fs=SR, output="sos"), x)
def bp(x, a, b, o=2): return lp(hp(x, a, o), b, o)


def bell(x, f, db, q=1.0):
    a, w = 10 ** (db / 40), 2 * np.pi * f / SR
    al = np.sin(w) / (2 * q)
    b = np.array([1 + al * a, -2 * np.cos(w), 1 - al * a])
    c = np.array([1 + al / a, -2 * np.cos(w), 1 - al / a])
    return signal.lfilter(b / c[0], c / c[0], x)


def rate(x, r):
    """Lu [r] fois plus vite (plus aigu et plus court)."""
    m = max(2, int(len(x) / r))
    if r > 1.02:
        x = lp(x, SR * .46 / r, 4)
    return np.interp(np.arange(m) * r, np.arange(len(x)), x)


def bend(x, semis):
    """Hauteur qui glisse : des demi-tons régulièrement répartis sur la durée."""
    s = np.interp(np.linspace(0, 1, len(x)), np.linspace(0, 1, len(semis)), semis)
    p = np.cumsum(2 ** (s / 12))
    return np.interp(p[p < len(x) - 1], np.arange(len(x)), x)


def unit(x, win=.03):
    """Le passage le plus fort ramené à 1 (efficace) : les dosages des couches deviennent comparables."""
    n = max(2, min(n_(win), len(x)))
    c = np.concatenate([[0], np.cumsum(np.asarray(x, float) ** 2)])
    return x / (np.sqrt((c[n:] - c[:-n]).max() / n) + 1e-9)


def cut(k, t0, sec, fi=.0015, fo=.03):
    x = src(k) if isinstance(k, str) else k
    y = x[max(0, n_(t0)):n_(t0 + sec)].copy()
    a, b = max(2, n_(fi)), min(len(y) // 2, max(2, n_(fo)))
    y[:a] *= np.linspace(0, 1, a)
    y[-b:] *= np.linspace(1, 0, b) ** 2
    return unit(y)


def hit(k, t, sec, pre=.0012, fo=None, back=.06, ahead=.12, thr=.18):
    """La frappe la plus proche de [t], coupée juste avant son attaque : toutes les couches tombent ensemble."""
    x = src(k) if isinstance(k, str) else k
    a, b = max(0, n_(t - back)), min(len(x), n_(t + ahead))
    w = np.abs(x[a:b])
    i = a + int(np.argmax(w > thr * w.max()))
    return cut(k, max(0, i / SR - pre), sec, .0008, sec * .55 if fo is None else fo)


def swell(k, t, before, after, r=1.0, span=.35):
    """Un souffle dont le plus fort tombe à [before] secondes du début ([t] : à peu près où il culmine dans la prise)."""
    x = src(k)
    a = max(0, n_(t - span))
    e = signal.fftconvolve(x[a:n_(t + span)] ** 2, np.ones(n_(.03)), "same")
    p = (a + int(np.argmax(e))) / SR
    return rate(cut(k, max(0, p - before * r), (before + after) * r, before * r * .5, after * r * .7), r)


def dec(x, tau, hold=.0): return x * np.exp(-np.maximum(0, np.arange(len(x)) / SR - hold) / tau)
def env(x, *pts): return x * np.interp(np.arange(len(x)) / SR, [p[0] for p in pts], [p[1] for p in pts])
def db(v): return 10 ** (v / 20)


def mix(sec, *layers):
    """[(son, instant, décibels)] posés sur une bande de [sec] secondes."""
    y = np.zeros(n_(sec))
    for x, at, g in layers:
        i = n_(at)
        m = min(len(x), len(y) - i)
        if m > 0:
            y[i:i + m] += x[:m] * db(g)
    return y


def sat(x, k):
    x = x / (np.abs(x).max() + 1e-9)
    return signal.resample_poly(np.tanh(signal.resample_poly(x, 4, 1) * k) / np.tanh(k), 1, 4)[:len(x)]


def tail(x, rt, wet, tone=3500, pre=.012, seed=1, low=180, taps=()):
    """Un peu d'espace derrière le son ; [taps] : des échos lointains (seconde, décibels)."""
    m = n_(rt * 1.1)
    t = np.arange(m) / SR
    ir = bp(rng(seed, 99).standard_normal(m), low, tone) * 10 ** (-3 * t / rt) * np.minimum(1, t / .004)
    ir = np.concatenate([np.zeros(n_(pre)), ir / np.sqrt((ir ** 2).sum())])
    n = len(x) + n_(rt * .8 + (max(a for a, _ in taps) if taps else 0))
    y = np.zeros(n)
    y[:len(x)] = x
    w = signal.fftconvolve(x, ir)[:n]
    y[:len(w)] += wet * w
    for a, g in taps:
        e = lp(signal.fftconvolve(x, ir), 1500)
        i = n_(a)
        q = min(len(e), n - i)
        y[i:i + q] += e[:q] * db(g)
    return y


def seamless(y, xf):
    """Boucle sans raccord : la fin se fond (puissance constante) dans le début."""
    m = n_(xf)
    a = y[:-m].copy()
    w = np.linspace(0, np.pi / 2, m)
    a[:m] = a[:m] * np.sin(w) + y[-m:] * np.cos(w)
    return a


def steady(x, win=.4):
    """Gomme les à-coups lents d'une prise qu'on va mettre en boucle."""
    n = n_(win)
    e = np.sqrt(np.maximum(signal.fftconvolve(np.pad(x ** 2, n, "reflect"), np.hanning(n) / np.hanning(n).sum(), "same")[n:-n], 0))
    return x / (e + .15 * e.max())


def cloud(sec, grains, per_s, seed, lo=.75, hi=1.3, gmin=.25, wrap=True):
    """Nuée de vrais grains tirés au hasard : la matière d'un son qui dure. Boucle parfaite ([wrap])."""
    r = rng(seed)
    y = np.zeros(n_(sec))
    last = -1
    for k in range(int(sec * per_s)):
        g = int(r.integers(len(grains)))
        g = (g + 1) % len(grains) if g == last else g
        last = g
        x = rate(grains[g], r.uniform(lo, hi)) * (gmin + (1 - gmin) * r.random() ** 2)
        i = int((k + r.uniform(-.45, .45)) / per_s * SR) % len(y)
        if wrap:
            np.add.at(y, (i + np.arange(len(x))) % len(y), x)
        else:
            m = min(len(x), len(y) - i)
            y[i:i + m] += x[:m]
    return y


def note(kind, midi, sec, g=0., at=0., att=.001, rel=None, tone=6000, skip=0.):
    """La note [midi] jouée par la prise la plus proche, à peine transposée : (son, instant, décibels)."""
    table = INSTR[kind][1]
    root = min(table, key=lambda k: abs(k - midi))
    x = src(table[root])
    on = int(np.argmax(np.abs(x) > (.03 if att < .01 else .01)))
    r = 2 ** ((midi - root) / 12)
    y = rate(x[max(0, on - 40) + n_(skip):][:n_((sec + .1) * r)], r)[:n_(sec)]
    return lp(cut(y, 0, sec, att, sec * .6 if rel is None else rel), tone), at, g


OUT = {}


def put(name, x, lufs, top=8000, low=92, fade=.03, loop=False, ceil=.84, q=3, sr=SR):
    """Finition : coupe le grave qu'un téléphone ne rend pas, adoucit l'aigu, règle la sonie de la partie active, limite les crêtes."""
    x = np.asarray(x, float)
    if loop:
        x = lp(hp(np.tile(x, 3), low, 3), top)[len(x):2 * len(x)]
    else:
        x = lp(hp(x, low, 3), top)
        e = np.abs(x)
        x = x[:np.nonzero(e > e.max() * db(-52))[0][-1] + 1]
        k = min(len(x) // 2, n_(fade))
        x[-k:] *= np.linspace(1, 0, k) ** 2
    for _ in range(4):
        x = x * 10 ** ((lufs - gs.loud(x)) / 20)
        x = gs.limiter(np.tile(x, 3), ceil)[len(x):2 * len(x)] if loop else gs.limiter(x, ceil)
    if not loop:
        x[:24] *= np.linspace(0, 1, 24)
        x[-64:] *= np.linspace(1, 0, 64)
    OUT[name] = (x, q, sr)


# =============================================================================================== LE YÉTI (sol majeur)
G3, B3, D4, E4, G4, A4, B4, D5, E5, G5, A5, B5, D6, E6, G6, B6 = 55, 59, 62, 64, 67, 69, 71, 74, 76, 79, 81, 83, 86, 88, 91, 95
BALLS = [.33, 1.56, 2.54]                        # « snowball to door » : trois boules de neige contre une porte
STEPS = [("269847", .03), ("269860", .04), ("269864", .03), ("215137", 1.73), ("215137", 2.29), ("262699", .65), ("262699", 1.19)]


def crunch(i, sec, r=1., lo=250, hi=6000):
    k, t = STEPS[i % len(STEPS)]
    return bp(rate(hit(k, t, sec * r, fo=sec * r * .5), r), lo, hi)


def spring():
    # le petit tremplin : la règle qui vibre donne le « doïng », un ressort de porte le métal, un peu de neige saute
    for i in range(3):
        b = bend(cut("82801", .905, .62, .002, .4), [[-3, 2, 4, 5], [-4, 0, 3, 4], [-2, 3, 5, 6]][i])
        y = mix(.6, (dec(bp(b, 110, 1700), .16, .02), 0, 0), (dec(bp(hit("257050" if i % 2 else "257052", 1.48, .3), 400, 5200), .05), 0, -9), (dec(hit("loghi", 0, .25), .05), 0, -8), (crunch(i, .28, 1.2), .015, -11))
        put(f"yt_spring_{i + 1}", bell(y, 240, 3), -21, 5200, 100, .12)


def swing():
    # la massue fend l'air : le plus fort du souffle tombe à 115 ms, juste avant le choc (130 ms)
    for i, (k, t, r) in enumerate([("422511", .4, .82), ("422512", .4, .78), ("422513", .4, .86)]):
        w = swell(k, t, .115, .20, r)
        lo = swell("422498", .4, .11, .22, .8)
        put(f"yt_swing_{i + 1}", mix(.36, (unit(bell(bp(w, 620, 6000, 3), 1500, 5, .7)), 0, 0), (unit(bp(lo, 170, 1500)), 0, -6)), -19, 6000, 120, .1)


def strike(i, big):
    wood = [("54850", .19), ("54850", 1.50), ("54850", 2.93), ("54850", 4.36)][i % 4]
    ball = BALLS[i % 3]
    r = [.92, 1.0, .88, .96][i % 4] * (.92 if big else 1.)
    return [(dec(bp(rate(hit(*wood, .35), r), 130, 5200), .075), 0, 0), (dec(rate(hit(["406273", "406276", "406270", "406278"][i % 4], .02, .3, back=.02, ahead=.3), .8 * r), .05), 0, -3),
            (rate(hit("65925", ball, .55), .95 * r), .001, 1 if big else -1), (dec(rate(hit("bd7" if big else "bd5", 0, .8), 1.55 * r), .15 if big else .09), 0, 1 if big else -3),
            (crunch(i, .34, .95), .004, -7), (crunch(i + 3, .30, 1.15, 500, 7000), .05, -11)]


def hits():
    for i in range(4):
        put(f"yt_hit_{i + 1}", tail(sat(mix(.62, *strike(i, False)), 1.5), .5, .16, 2600, .02, i), -14.5, 6500, 92, .15)
    for i in range(2):
        # le coup parfait : plus lourd, un éclat de glace, l'écho de la montagne
        ice = cloud(.5, [dec(rate(hit(k, t, .16), 1.2), .04) for k, t in (("406073", .1), ("406074", .1), ("406076", .1), ("380273", .35))], 26, 11 + i, .9, 1.5, .3, False)
        y = mix(.9, (sat(mix(.62, *strike(1 + i * 2, True)), 1.7) * 4, 0, 0), (env(hp(unit(ice), 1500), (0, 1), (.5, 0)), .03, -9), note("glock", B5 + 3 * i, .8, -13, .012, tone=7500), note("glock", G6, .8, -15, .05, tone=7500))
        put(f"yt_perfect_{i + 1}", tail(y, 1.1, .20, 2600, .03, 20 + i, taps=((.30, -13), (.62, -19))), -13.5, 7200, 92, .5)


def voices():
    # une grosse bête gentille : de vraies voix d'homme et de créature, descendues d'une quarte environ
    def beast(k, t, sec, r, semis=(0, 0)): return bell(bell(bp(bend(rate(cut(k, t, sec, .008, .09), r), semis), 130, 4200), 700, 7, .7), 2900, -4, .8)
    for i, (t, s, r) in enumerate([(.17, .32, .74), (.66, .38, .70), (2.74, .40, .72)]):
        put(f"yt_heave_{i + 1}", tail(beast("404327", t, s, r, (1, -1)), .35, .12, 2200, .015, 30 + i), -19, 4200, 95, .08)
    for i, (k, t, s, r) in enumerate([("235377", .22, 1.0, .92), ("235373", .20, .95, .86)]):
        put(f"yt_joy_{i + 1}", tail(beast(k, t, s, r, (0, 2, 1)), .5, .14, 2400, .02, 33 + i), -18, 4600, 95, .15)
    for i, (t, r) in enumerate([(1.52, .74), (3.77, .66)]):
        put(f"yt_oops_{i + 1}", tail(beast("404327", t, .5, r, (1, 0, -4)), .35, .12, 2000, .015, 36 + i), -21, 3800, 95, .1)


def snow():
    for i in range(2):
        # la boule manquée retombe mollement
        put(f"yt_plop_{i + 1}", mix(.5, (lp(rate(hit("65925", BALLS[i], .4), .8), 1500), 0, 0), (crunch(i + 1, .4, .85, 200, 3500), .005, -4), (dec(rate(hit("bd3", 0, .4), 1.7), .06), 0, -6)), -20, 4000, 95, .12)
    for i in range(5):
        b = rate(hit("65925", BALLS[i % 3], .5), [.86, .78, .92, .82, .74][i])
        y = mix(.62, (b, 0, 0), (dec(rate(hit("bd5" if i % 2 else "bd5b", 0, .6), [1.6, 1.45, 1.7, 1.5, 1.4][i]), .10), 0, 0), (crunch(i, .42, [.9, .8, .95, .85, .9][i]), .004, -3), (crunch(i + 2, .3, 1.2, 700, 6500), .07, -10))
        put(f"yt_bounce_{i + 1}", sat(y, 1.35), -16, 5600, 92, .15)
    for i in range(2):
        # la congère : on s'y enfonce, la poudreuse retombe
        g = [bp(cut(k, t, .16, .02, .09), 300, 5200) for k, t in (("215137", .3), ("215137", 1.73), ("269860", .1), ("262699", .65), ("269864", .1), ("269847", .15))]
        pow_ = env(unit(cloud(1.0, g, 22, 40 + i, .7, 1.1, .3, False)), (0, .7), (.08, 1), (.4, .5), (1., 0))
        y = mix(1.05, (rate(hit("65925", BALLS[2 - i], .6), .68), 0, 0), (dec(rate(hit("bd6", 0, .8), 1.35), .14), 0, 1), (pow_, .01, -2))
        put(f"yt_drift_{i + 1}", sat(y, 1.3), -16, 5200, 92, .3)


def drums():
    # les tambours de la piste : une vraie peau, le rebond qui remonte, et trois lames de marimba toujours plus haut
    for i, (k, ns) in enumerate([("tumba", (G4, B4, D5)), ("conga", (B4, D5, G5)), ("quinto", (D5, G5, B5))]):
        skin = dec(bend(rate(hit(k, 0, .7), .92), [0, 1.5, 3]), .14)
        bdr = dec(bend(rate(hit("bd6", 0, .8), 1.5 + .12 * i), [-2, 2, 5]), .15)
        b = dec(bp(bend(cut("82801", .905, .62, .002, .4), [0, 4, 7, 9]), 130, 1500), .14)
        y = mix(1.25, (skin, 0, 0), (bdr, 0, 0), (b, .01, -5), (crunch(i, .25, 1.2), .004, -12), *[note("marimba", n, .9, -4 - j, .03 + .075 * j, tone=5000) for j, n in enumerate(ns)], *[note("glock", n + 12, .8, -17, .03 + .075 * j) for j, n in enumerate(ns)])
        put(f"yt_drum_{i + 1}", tail(sat(y, 1.25), .6, .12, 3000, .02, 50 + i), -14.5, 6500, 92, .35)


def puffs():
    # un grand souffle qui relève la boule
    for i, (k, t) in enumerate([("406645", .5), ("406643", .5)]):
        a = bend(swell(k, t, .10, .42, .85, .6), [-3, 2, 6])
        w = unit(bell(bend(swell(["426206", "426207"][i], .9, .12, .40, .8), [-2, 3, 7]), 900, 6, .7))
        put(f"yt_puff_{i + 1}", mix(.62, (unit(bell(bp(a, 330, 5000), 1600, 5, .7)), 0, 0), (bp(w, 200, 3000), .01, -2)), -17.5, 5200, 110, .2)


def posts():
    # un panneau dépassé : lame de bois, un rien de grelots ; la suite des panneaux monte la gamme
    for i, n in enumerate((G4, D5, A5, E6)):
        y = mix(1.0, note("marimba", n, .95, 0, 0, tone=4800), note("harp", n, .9, -6, .002, tone=4500), (dec(bp(hit(["bells1", "bells2"][i % 2], .01, .5), 2500, 8000), .09), 0, -15))
        put(f"yt_post_{i + 1}", tail(y, .5, .10, 3200, .015, 60 + i), -19.5, 7000, 120, .35)


def orch(root, sec, at, g, kinds=(("cello", 0, 0), ("cello", 7, -2), ("viola", 16, -3), ("violin", 24, -6)), att=.03, rel=1.2):
    return [note(k, root + d, sec, g + e, at, att, rel, 4200, .05) for k, d, e in kinds]


def flag(i): return [(dec(rate(hit("386222", .0, .3, back=0, ahead=3.), .8), .05), 0, -2), (crunch(i, .3, .95), .003, -4), (dec(rate(hit("bd3", 0, .3), 1.8), .05), 0, -6)] + [(bp(hit("409643", .19, .16, back=.03), 250, 3600), .12 + .13 * j, -12 - 3 * j) for j in range(3)]


def stops():
    pop = [(dec(hit("324529", .0, .2, back=0, ahead=3.), .03), .10, -9), (env(bp(cut("398897", .17, .9, .02, .4), 1200, 6500), (0, .5), (.1, 1), (.9, 0)), .13, -15)]
    run = lambda ns, at, g, step=.085: [note("marimba", n, .9, g, at + step * j, tone=5200) for j, n in enumerate(ns)] + [note("harp", n, 1.1, g - 3, at + step * j) for j, n in enumerate(ns)]
    put("yt_stop_1", tail(mix(1.9, *flag(0), *pop, *run((D5, G5, B5), .16, -4), *orch(G3 - 12, 1.5, .30, -13)), .8, .13, 3600, .02, 70), -17, 7000, 95, .6)
    # plus loin que les autres : le cor répond, l'arbre à clochettes scintille
    put("yt_stop_2", tail(mix(2.5, *flag(1), *pop, *run((D5, G5, B5, D6, G6), .16, -4), *orch(G3 - 12, 2.0, .30, -10), note("horn", G3, 1.7, -10, .28, .03, 1.0, 3000), note("horn", B3, 1.7, -11, .28, .03, 1.0, 3000), (env(bp(cut("tree3", 0, 1.6, .02, .8), 2500, 8000), (0, 1), (1.5, 0)), .45, -20), (dec(bp(hit("bells1", .01, .6), 2500, 8000), .15), .56, -15)), 1.1, .16, 4000, .02, 71), -16, 7500, 95, .8)
    # moins loin : doux, sans reproche
    put("yt_stop_3", tail(mix(1.7, *flag(2), *run((B4, D5, G5), .16, -5, .11), *orch(G3 - 12, 1.3, .34, -15, (("cello", 0, 0), ("viola", 16, -3)))), .7, .12, 3200, .02, 72), -18.5, 6500, 95, .5)


def moments():
    shake = lambda at, g: (dec(bp(hit("bells1" if int(at * 10) % 2 else "bells2", .01, .6), 2200, 8000), .10), at, g)
    # la partie commence : grelots, deux coups de massue au sol, trois lames
    put("yt_start", tail(mix(1.3, shake(0, -10), shake(.17, -12), shake(.34, -10), (dec(hit("loglo", 0, .4), .08), 0, -2), (dec(hit("loghi", 0, .4), .08), .17, -4), (dec(rate(hit("bd5", 0, .5), 1.6), .08), 0, -2), *[note("marimba", n, .9, -4, .34 + .09 * j) for j, n in enumerate((G4, D5, G5))]), .6, .12, 3400, .02, 80), -18, 7000, 95, .4)
    # l'étoile du record est dépassée
    put("yt_star", tail(mix(1.7, (env(bp(cut("tree2", .08, 1.6, .01, 1.), 2200, 8000), (0, 1), (1.5, 0)), 0, -13), *[note("harp", n, 1.2, -2 - j * .5, .055 * j) for j, n in enumerate((G5, B5, D6, G6))], *[note("glock", n, 1.0, -9, .055 * j + .01) for j, n in enumerate((G5, B5, D6, G6))]), .9, .16, 5000, .02, 81), -18, 8000, 150, .6)
    full = (("cello", 0, 0), ("cello", 7, -2), ("viola", 16, -2), ("violin", 24, -4), ("violin", 28, -6))
    # le tableau : une cadence tranquille
    put("yt_end", tail(mix(2.9, *orch(D4 - 24, .75, 0, -6, (("cello", 0, 0), ("viola", 16, -3), ("violin", 21, -5)), .03, .35), *orch(G3 - 12, 2.2, .62, -5, full, .05, 1.5), *[note("marimba", n, 1.2, -5, at) for n, at in ((A4, 0), (D5, .20), (A5, .41), (G5, .62), (B5, .74), (D6, .86))], *[note("harp", n, 1.6, -7, .62 + .06 * j) for j, n in enumerate((G3, D4, G4, B4, D5, G5))], shake(.62, -16)), 1.2, .18, 4200, .02, 82), -16.5, 7500, 92, .9, q=4)
    # nouveau record : le cor s'élance, tout l'orchestre et les grelots
    put("yt_record", tail(mix(3.8, note("horn", D4 - 12, .30, -3, 0, .02, .1, 3200), note("horn", G3, .30, -2, .24, .02, .1, 3200), note("horn", B3, .30, -2, .48, .02, .1, 3200), note("horn", D4, 2.4, -2, .72, .02, 1.5, 3400), note("horn", G3, 2.4, -5, .72, .02, 1.5, 3000),
        *orch(G3 - 12, 2.8, .72, -3, full, .03, 1.9), (dec(rate(hit("timp", 0, 1.4), 2 ** ((43 - 41.49) / 12)), .5), 0, -5), (dec(rate(hit("timp", 0, 1.8), 2 ** ((43 - 41.49) / 12)), .7), .72, -1), (dec(rate(hit("bd7", 0, 1.2), 1.2), .25), .72, -4),
        *[note("harp", n, 1.6, -7, .76 + .05 * j) for j, n in enumerate((G4, B4, D5, G5, B5, D6, G6))], *[note("glock", n, 1.4, -13, .76 + .05 * j) for j, n in enumerate((G5, B5, D6, G6))], *[shake(a, -13) for a in (0, .24, .48, .72, .96, 1.20, 1.44)], (env(bp(cut("tree3", 0, 2.2, .02, 1.2), 2500, 8000), (0, 1), (2, 0)), .8, -19)), 1.4, .2, 4600, .02, 83), -15.5, 8000, 92, 1.2, q=4)


def loops():
    # l'air de la montagne ; la boule qui fend l'air ; celle qui roule ; celle qui glisse sur la glace
    a = steady(bp(src("180328")[n_(.2):n_(7.4)], 120, 1800), 1.2)
    put("yt_air", seamless(bell(unit(a, .4), 480, -5), 1.4), -27, 2400, 110, loop=True, q=1, sr=32000)
    r = steady(bp(src("333900")[n_(1):n_(6.2)], 220, 3800), .5)
    w = steady(bp(rate(src("336014")[n_(6.5):n_(9.5)], .75), 200, 2400), .5)[:n_(3.8)]
    y = unit(r, .3)[:n_(3.8)] + .5 * np.pad(unit(w, .3), (0, max(0, n_(3.8) - len(w))))[:n_(3.8)]
    put("yt_rush", seamless(y, .8), -21, 4200, 180, loop=True, q=1, sr=32000)
    g = [bp(cut(k, t, .13, .015, .07), 170, 5000) for k, t in (("215137", .30), ("215137", .41), ("215137", 1.73), ("215137", 1.88), ("215137", 2.29), ("269860", .08), ("269860", .22), ("269864", .10), ("262699", .65), ("262699", 1.19), ("231852", 1.44), ("269847", .12))]
    low = [dec(rate(hit("65925", t, .2), .7), .05) for t in BALLS]
    put("yt_roll", sat(unit(cloud(2.6, g, 34, 90, .65, 1.1, .5), .3) + .5 * unit(cloud(2.6, low, 9, 91, .7, 1.1, .4), .3), 1.2), -20, 5000, 100, loop=True, q=2, sr=32000)
    ic = [bp(cut(k, t, .10, .012, .06), 700, 7000) for k, t in (("405632", .12), ("405632", .72), ("405632", .82), ("416967", 1.2), ("416967", 2.1), ("416967", 3.3), ("231852", 1.82), ("231852", .85))]
    put("yt_glide", unit(cloud(2.2, ic, 42, 92, .9, 1.5, .6), .3), -23, 6500, 300, loop=True, q=2, sr=32000)


# =============================================================================================== LES GOMMIMAUX (mi bémol majeur)
Eb3, F3_, G3_, Bb3, C4_, Eb4, F4_, G4_, Bb4, C5_, Eb5, F5_, G5_, Bb5, C6_, Eb6, G6_, Bb6 = 51, 53, 55, 58, 60, 63, 65, 67, 70, 72, 75, 77, 79, 82, 84, 87, 91, 94
BLUB = [("337504", .115), ("337500", .075), ("337471", .09), ("337476", .08), ("337503", .09), ("337506", .05), ("337498", .10), ("337501", .08), ("337499", .05), ("337474", .11), ("337475", .10), ("337467", .08)]
WET = [("88511", 1.46), ("85604", .72), ("53764", .21), ("335760", .73), ("32638", .03), ("85604", .12), ("335760", 1.44), ("88511", 3.0)]


def blub(i, sec=.22, r=1., lo=130, hi=3800):
    k, t = BLUB[i % len(BLUB)]
    return bp(rate(hit(k, t, sec * r, back=.03, ahead=.06, fo=sec * r * .6), r), lo, hi)


def wet(i, sec=.14, r=1., lo=160, hi=5200):
    k, t = WET[i % len(WET)]
    return bp(rate(hit(k, t, sec * r), r), lo, hi)


def round_(tau=.045, r=2.1): return dec(rate(hit("bd5", 0, .4), r), tau)


def drops(sec, per_s, seed, lo=1.3, hi=2.4):
    """Les éclats de gelée qui retombent : de toutes petites bulles."""
    return cloud(sec, [dec(blub(i, .10), .03) for i in range(10)], per_s, seed, lo, hi, .2, False)


def touch():
    for i in range(3):
        s = env(bp(rate(cut("330247", [.55, .80, .30][i], .16, .02, .08), .7), 180, 2600), (0, 0), (.04, 1), (.18, 0))
        put(f"gm_grab_{i + 1}", mix(.26, (dec(blub(i + 1, .16, 1.35), .06), 0, 0), (s, 0, -9), (dec(wet(i + 1, .06, 1.2), .015), 0, -10)), -21, 4800, 130, .06)
    for i in range(3):
        # deux gelées se croisent : elles glissent l'une contre l'autre, un « bl » grave puis un « oup » aigu
        s = env(bp(cut(["178021", "265109", "148972"][i], [7.70, .5, .16][i], .26, .03, .12), 350, 4200), (0, .2), (.06, 1), (.24, 0))
        put(f"gm_swap_{i + 1}", mix(.36, (dec(blub(i + 4, .16, .95), .06), 0, -1), (dec(blub(i + 7, .18, 1.35), .07), .085, 0), (s, 0, -4), (round_(.03, 2.4), 0, -10)), -19, 5000, 200, .08)
    for i in range(2):
        # elle résiste : un tremblement qui redescend
        b = bend(blub(9 + i, .34, .8), [0, -3, -1, -5, -4, -7])
        t = np.arange(len(b)) / SR
        put(f"gm_refuse_{i + 1}", mix(.42, (b * (1 + .55 * np.sin(2 * np.pi * 15 * t)), 0, 0), (round_(.05, 1.7), 0, -4), (bp(rate(cut("234195", [.4, 1.2][i], .2, .02, .1), .6), 200, 1800), .02, -12)), -20, 3200, 110, .1)
    for i in range(3):
        # on la titille : elle ballotte, de moins en moins
        put(f"gm_poke_{i + 1}", mix(.48, *[(dec(blub(i + 2 * j, .13, [1.2, 1.05, 1.15, 1.0][j]), .045), [0, .095, .185, .27][j], [0, -5, -10, -15][j]) for j in range(4)], (round_(.04, 2.), 0, -5), (wet(i, .06), 0, -11)), -19.5, 4600, 120, .1)


def bursts():
    # la gelée éclate : une peau humide qui cède, un corps rond, la bulle qui s'échappe, les miettes qui retombent
    for i in range(6):
        y = mix(.52, (dec(wet(i, .15, [1.05, .9, 1., .95, 1.1, 1.][i]), .035), 0, 0), (round_(.055, [2., 1.8, 2.2, 1.9, 2.1, 1.7][i]), 0, 1), (dec(blub(i * 2, .2, [1.15, 1.3, 1.2, 1.1, 1.25, 1.2][i]), .075), .008, 1), (dec(wet(i + 3, .12, 1.5, 900, 6500), .02), .004, -9), (drops(.34, 26, 200 + i), .10, -13))
        put(f"gm_burst_{i + 1}", sat(bell(bell(y, 210, -4, .8), 1500, 5, .7), 1.35), -15.5, 5600, 110, .12)
    for i in range(5):
        y = mix(.24, (dec(lp(wet([4, 3, 6, 2, 4][i], .14, [1., .85, .9, .8, 1.15][i]), 1700), .035), 0, 0), (round_(.03, [2.2, 2., 2.4, 2.1, 1.9][i]), 0, 0), (dec(blub(i + 5, .12, .9), .035), .012, -6))
        put(f"gm_land_{i + 1}", y, -21, 2800, 120, .06)
    for i in range(3):
        # une gelée arrive à son but : une goutte
        put(f"gm_tick_{i + 1}", mix(.2, (dec(blub([1, 3, 5][i], .14, 1.75), .04), 0, 0), (dec(wet(i + 1, .04, 1.6), .01), 0, -10)), -22, 5200, 200, .05)


def notes():
    for i, n in enumerate((Eb4, G4_, C5_, F5_, Bb5)):
        y = mix(1.2, note("celesta", n, 1.1, 0, 0, tone=5600), note("marimba", n, .9, -2, 0, tone=4600), note("celesta", n + 12, .8, -15, .003), note("pizz", n - 12 if n < 80 else n - 24, .7, -9, 0, tone=2600))
        put(f"gm_note_{i + 1}", tail(y, .6, .12, 3800, .015, 210 + i), -19.5, 7000, 120, .4)


def arp(kind, ns, at, step, g, sec=1.2): return [note(kind, n, sec, g, at + step * j) for j, n in enumerate(ns)]


def blooms():
    # la cascade continue : chaque fois un accord plus haut et plus riche
    sets = [((Eb4, G4_, Bb4), 0), ((G4_, Bb4, Eb5), 1), ((Bb4, Eb5, G5_, C6_), 2), ((Eb5, G5_, Bb5, Eb6, G6_), 3)]
    for i, (ns, k) in enumerate(sets):
        L = 1.2 + .3 * k
        p = arp("celesta", ns, 0, .055, -1) + arp("harp", ns, .004, .055, -3) + [note("pizz", Eb3 + 12 * (k > 1), .8, -5)]
        if k: p += orch(Eb3 - 0, L, 0, -13 + 1.5 * k, (("cello", 0, 0), ("viola", 7, -1), ("viola", 16, -2), ("violin", 19 + 4 * (k > 2), -4)), .08, L * .7)
        if k > 1: p += [(env(bp(cut("tree2", .08, 1.4, .02, .8), 2600, 8000), (0, 1), (1.3, 0)), .08, -21 + k)]
        put(f"gm_bloom_{i + 1}", tail(mix(L + .1, *p, (env(unit(drops(.6, 14 + 6 * k, 220 + i)), (0, 1), (.6, 0)), .05, -16)), .8 + .1 * k, .15, 4200, .02, 220 + i), -18.5 + .6 * k, 7500, 110, .6)


def powers():
    # quatre gelées se fondent en une : tout est aspiré, puis « plop », et elle brille
    suck = env(bend(bp(cut("337513", .02, .5, .1, .06), 200, 4200), [-4, 0, 6, 10]), (0, .2), (.18, 1), (.30, .2))
    for name, ns, L in (("born", (Eb5, G5_, Bb5, Eb6), 1.3), ("bornstar", (Eb5, G5_, Bb5, C6_, Eb6, G6_), 1.9)):
        p = [(suck, 0, -5), (dec(blub(0, .22, 1.0), .09), .10, 0), (round_(.06, 1.9), .10, -1)] + arp("celesta", ns, .12, .05, -3) + arp("glock", ns[-3:], .20, .05, -14)
        if L > 1.5: p += [(env(bp(cut("tree3", 0, 1.6, .02, .9), 2500, 8000), (0, 1), (1.5, 0)), .14, -16)] + arp("harp", ns, .12, .05, -5)
        put(f"gm_{name}", tail(mix(L, *p), .8, .15, 4600, .02, 230), -17, 7800, 110, .5)
    for i in range(2):
        # la gelée file d'un bord à l'autre : un souffle, et une traînée de bulles
        run = cloud(.42, [dec(blub(j, .10), .035) for j in range(12)], 34, 240 + i, 1.0, 1.9, .5, False)
        w = bend(swell(["422498", "422496"][i], .4, .12, .42, .9), [-2, 4, 1])
        put(f"gm_dash_{i + 1}", sat(mix(.66, (unit(bell(bp(w, 520, 5000, 3), 1300, 6, .7)), 0, 0), (env(unit(run), (0, .3), (.1, 1), (.42, .2)), .01, -1), (round_(.07, 1.6), 0, -5), (wet(1 + i, .14, .9), 0, -4)), 1.3), -15.5, 5600, 100, .2)
    # la grosse gelée éclate en rond : un « boum » mou, de la gelée partout
    y = mix(1.25, (dec(rate(hit("bd7", 0, 1.1), 1.35), .20), 0, 2), (wet(2, .32, .72), 0, 1), (rate(hit("361030", .02, .5, back=.02), .8), .005, -5), (dec(blub(6, .4, .62), .14), .01, 0), (env(unit(drops(.8, 34, 250, .9, 2.)), (0, 1), (.8, 0)), .12, -8), (bp(swell("426207", .9, .08, .6, .7), 120, 1600), 0, -5))
    put("gm_boom", tail(sat(y, 1.5), .6, .12, 2400, .02, 251), -14, 5600, 92, .4)
    # l'étoile : la harpe déroule toute la gamme, les bulles s'envolent avec elle
    ns = (Eb4, G4_, Bb4, C5_, Eb5, F5_, G5_, Bb5, C6_, Eb6, G6_)
    up = env(unit(bend(bp(src("337487")[n_(.2):n_(2.2)], 250, 4200), [0, 5, 11])), (0, .3), (.2, 1), (1.1, 0))
    put("gm_star", tail(mix(2.2, *arp("harp", ns, 0, .045, -2), *arp("celesta", ns[4:], .18, .045, -5), (env(bp(cut("tree1", .25, 2.0, .02, 1.2), 2400, 8000), (0, .6), (.4, 1), (1.9, 0)), 0, -15), (up, 0, -7), note("pizz", Eb3, 1., -3), (round_(.08, 1.7), 0, -3), *orch(Eb3, 1.6, .1, -13, (("cello", 0, 0), ("viola", 7, -2), ("violin", 16, -4)), .1, 1.1)), 1., .17, 4600, .02, 252), -16, 8000, 100, .7)


def obstacles():
    cr = [("426205", None), ("420876", None), ("420878", None)]
    for i in range(3):
        k = cr[i][0]
        t = strongest(k, i)
        put(f"gm_ice_{i + 1}", mix(.36, (dec(bp(rate(hit(k, t, .22), 1.1), 250, 7500), .05), 0, 0), (dec(rate(hit(["405632", "405632", "263905"][i], [.12, .72, .1][i], .2), 1.2), .05), .012, -6), (dec(blub(i, .14, 1.5), .04), .02, -9), (round_(.03, 2.4), 0, -7)), -18, 7000, 140, .1)
    for i in range(2):
        sh = cloud(.55, [dec(rate(hit(k, t, .2), 1.15), .05) for k, t in (("406073", .1), ("406074", .1), ("406076", .1), ("380273", .35), ("211160", .1))], 24, 260 + i, .85, 1.5, .35, False)
        put(f"gm_thaw_{i + 1}", tail(mix(.95, (dec(bp(hit("426204", strongest("426204", i), .4), 200, 7500), .09), 0, 0), (env(unit(sh), (0, 1), (.5, .1)), .02, -4), (dec(blub(4 + i, .2, 1.2), .07), .07, -2), (round_(.05, 1.9), 0, -2), *arp("glock", (Bb5, Eb6), .09, .06, -14, .7)), .5, .12, 5000, .015, 261 + i), -16.5, 7600, 120, .3)
    for i in range(3):
        # le miel : épais, il colle puis lâche
        s = env(bend(bp(rate(cut(["337484", "265109", "337495"][i], [.04, .4, .06][i], .36, .04, .1), .75), 140, 2800), [0, -2, 3]), (0, .3), (.15, 1), (.40, 0))
        put(f"gm_honey_{i + 1}", sat(mix(.55, (s, 0, -1), (dec(blub(5 + i, .28, .72), .10), .13, 0), (dec(wet(1 + 2 * i, .2, .62), .06), .02, -4), (round_(.05, 1.6), .13, -3)), 1.25), -18, 3800, 110, .12)
    for i, (k, t) in enumerate([("234172", .0), ("82110", .0), ("324529", .0)]):
        # un vrai ballon, son claquement adouci, et les confettis
        put(f"gm_balloon_{i + 1}", mix(.75, (dec(bell(bp(hit(k, t, .3, back=0, ahead=4.), 140, 5200), 3000, -4), .05), 0, 0), (round_(.05, 1.9), 0, -2), (env(bp(cut("398897", .17 + .14 * i, .5, .02, .3), 1200, 6500), (0, .6), (.08, 1), (.5, 0)), .03, -14), (dec(blub(i + 2, .16, 1.4), .05), .03, -7)), -16, 6200, 120, .2)
    # l'œuf se pose dans la paille, et le poussin répond
    nest = env(bp(cut("398897", .42, .4, .02, .25), 500, 4200), (0, 1), (.4, 0))
    ch = [(bp(rate(hit("340861", .20, .16, back=.03), r), 900, 7500), a, g) for r, a, g in ((.9, .30, -5), (.97, .47, -4), (1.04, .62, -5))]
    put("gm_egg", tail(mix(1.3, (nest, 0, -7), (dec(hit("loghi", 0, .3), .05), 0, 0), (dec(blub(1, .15, 1.2), .05), .01, -4), *ch, *arp("celesta", (Bb4, Eb5, G5_), .10, .08, -5, .9)), .5, .12, 4600, .015, 270), -18, 7600, 120, .4)


def strongest(k, i=0, gap=.25):
    """Instant de la [i]-ième plus forte frappe d'une prise."""
    x = np.abs(src(k))
    e = np.maximum.reduceat(x, np.arange(0, len(x), n_(.01)))
    got = []
    for j in np.argsort(e)[::-1]:
        t = j * .01
        if all(abs(t - g) > gap for g in got) and .03 < t < len(x) / SR - .3:
            got.append(t)
            if len(got) > i:
                break
    return got[min(i, len(got) - 1)]


def places():
    put("gm_node", tail(mix(.7, (dec(hit("loghi", 0, .4), .07), 0, 0), (dec(blub(0, .2, 1.1), .07), .005, 0), note("celesta", Eb5, .6, -5, .03), note("celesta", Bb5, .6, -7, .11)), .4, .1, 3600, .015, 280), -18, 6000, 110, .25)
    put("gm_locked", mix(.4, (dec(hit("loglo", 0, .35), .06), 0, 0), (dec(bend(blub(6, .3, .7), [0, -5]), .08), 0, -3), (dec(hit("loglo", 0, .35), .05), .13, -5)), -20.5, 2200, 110, .1)
    y = env(unit(cloud(.95, [dec(blub(i, .15), .06) for i in range(12)], 24, 281, .7, 1.4, .5, False)), (0, .5), (.35, 1), (.95, .3))
    put("gm_shuffle", mix(1.05, (y, 0, 0), (bp(bend(swell("426207", .9, .4, .5, .8, .6), [-3, 4, -2]), 160, 3000), 0, -3), (env(bp(cut("337508", .1, .9, .1, .3), 200, 3600), (0, .3), (.4, 1), (.9, 0)), 0, -6)), -18, 5200, 110, .2)


def ends_():
    # un but atteint
    put("gm_goal", tail(mix(1.6, *arp("celesta", (Bb4, Eb5, G5_, Bb5), 0, .075, -1), *arp("marimba", (Bb4, Eb5, G5_, Bb5), 0, .075, -3), *arp("harp", (Eb4, Bb4, Eb5), .225, .02, -6), (dec(blub(0, .2, 1.2), .07), .225, -4), *orch(Eb3, 1.2, .2, -12, (("cello", 0, 0), ("viola", 7, -1), ("viola", 16, -2)), .06, .8), (dec(bp(hit("bells1", .01, .5), 2500, 8000), .1), .225, -18)), .8, .15, 4200, .02, 290), -16.5, 7500, 110, .5)
    # niveau gagné : l'orchestre, la harpe qui grimpe, des bulles
    full = (("cello", 0, 0), ("cello", 7, -2), ("viola", 16, -2), ("violin", 24, -3), ("violin", 28, -6))
    put("gm_party", tail(mix(3.3, *orch(Bb3 - 12, .5, 0, -6, (("cello", 0, 0), ("viola", 16, -2), ("violin", 19, -4)), .02, .2), *orch(Eb3, 2.7, .42, -4, full, .03, 1.8), note("horn", Bb3, .42, -5, 0, .02, .15, 3000), note("horn", Eb4 - 12, 2.2, -5, .42, .02, 1.4, 3000), note("horn", G4_ - 12, 2.2, -6, .42, .02, 1.4, 3000),
        (dec(rate(hit("timp", 0, 1.6), 2 ** ((46 - 41.49) / 12)), .3), 0, -5), (dec(rate(hit("timp", 0, 1.6), 2 ** ((39 - 41.49) / 12)), .5), .42, -3), *arp("celesta", (Bb4, C5_, D5), 0, .14, -3, .6), *arp("celesta", (Eb5, G5_, Bb5, Eb6, G6_), .42, .07, -3), *arp("harp", (Eb4, G4_, Bb4, Eb5, G5_, Bb5, Eb6), .42, .05, -5, 1.6), (env(unit(drops(1.4, 22, 291, 1., 2.)), (0, 1), (1.4, 0)), .45, -14), (env(bp(cut("tree3", 0, 2., .02, 1.2), 2500, 8000), (0, 1), (2, 0)), .5, -19)), 1.2, .18, 4600, .02, 292), -15.5, 8000, 100, 1.1, q=4)
    # les étoiles du bilan, l'une après l'autre, puis la fin du mode calme
    for i, ns in enumerate([(Bb4, Eb5), (Eb5, G5_), (G5_, Bb5, Eb6, G6_)]):
        p = arp("celesta", ns, .01, .06, -1, 1.3) + arp("harp", ns, .01, .06, -3, 1.3) + arp("glock", [n + 12 for n in ns[:2]], .02, .06, -14) + [(dec(blub(i, .2, 1.1 + .1 * i), .07), 0, -2), (round_(.05, 1.9), 0, -3), note("pizz", [Eb3, G3_, Eb3 + 12][i], .8, -4)]
        if i == 2: p += orch(Eb3, 2.0, .05, -8, full, .04, 1.4) + [(env(bp(cut("tree2", .08, 1.8, .02, 1.), 2500, 8000), (0, 1), (1.8, 0)), .1, -15)]
        put(f"gm_medal_{i + 1}", tail(mix([1.4, 1.4, 2.4][i], *p), 1., .16, 4600, .02, 295 + i), [-17.5, -17, -16][i], 8000, 110, .6)
    put("gm_calm", tail(mix(2.6, *arp("harp", (Eb4, G4_, Bb4, Eb5, G5_), 0, .11, -2, 1.7), *arp("celesta", (Eb5, G5_, Bb5), .33, .11, -6, 1.5), *orch(Eb3, 2.3, .1, -8, (("cello", 0, 0), ("viola", 7, -1), ("viola", 16, -2), ("violin", 19, -5)), .25, 1.4)), 1.2, .18, 4200, .02, 299), -17.5, 7200, 110, .9)


FAM = dict(spring=spring, swing=swing, hit=hits, voice=voices, snow=snow, drum=drums, puff=puffs, post=posts, stop=stops, moment=moments, loop=loops,
           touch=touch, burst=bursts, note=notes, bloom=blooms, power=powers, obstacle=obstacles, place=places, end=ends_)


def write(dst):
    dst.mkdir(parents=True, exist_ok=True)
    total = 0
    for name, (x, q, sr) in OUT.items():
        f = dst / f"sfx_{name}.ogg"
        y = x if sr == SR else signal.resample_poly(x, sr // 100, SR // 100)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(sr), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", str(q), str(f)],
                       input=y.astype("<f4").tobytes(), check=True)
        total += f.stat().st_size
        pw = np.abs(np.fft.rfft(x)) ** 2
        fr = np.fft.rfftfreq(len(x), 1 / SR)
        b = [int(round(100 * pw[(fr >= a) & (fr < c)].sum() / pw.sum())) for a, c in ((0, 120), (120, 350), (350, 1000), (1000, 3000), (3000, 22050))]
        e = np.abs(x)
        print(f"{name:14s} {len(x) / SR:5.2f} s {f.stat().st_size / 1024:5.1f} Ko sonie {gs.loud(x):6.1f} crete {e.max():.2f} attaque {1000 * np.argmax(e > .3 * e.max()) / SR:4.0f} ms  bandes {b}")
    print(f"{len(OUT)} sons, {total / 1024:.0f} Ko")


def main():
    global CACHE
    a = argparse.ArgumentParser()
    a.add_argument("--out", default=str(ROOT / "app/src/main/res/raw"))
    a.add_argument("--cache", default=str(CACHE))
    a.add_argument("--only", default="")
    o = a.parse_args()
    CACHE = Path(o.cache)
    for k, f in FAM.items():
        if not o.only or k in o.only.split(","):
            f()
    write(Path(o.out))


if __name__ == "__main__":
    main()
