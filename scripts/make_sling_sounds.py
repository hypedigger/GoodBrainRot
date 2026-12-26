# -*- coding: utf-8 -*-
"""
Badaboum Pastèque — la banque de sons du lance-pierre (sfx_sl_*.ogg), tirée de VRAIS enregistrements libres : bois fendu,
bûches qui tombent, glace cassée au pic, ananas écrasés, ballons, torches qu'on agite, cuir et caoutchouc qu'on tord.
Chaque son est un empilement (corps grave 100-250 Hz + matière + éclat), avec une attaque franche, un aigu adouci et un
niveau tenu par un limiteur. SlingMix.kt dit quand et à quel niveau ils sont joués.

    python scripts/make_sling_sounds.py --out DOSSIER      -> écrit les .ogg dans DOSSIER (à écouter d'abord)
    python scripts/make_sling_sounds.py                    -> écrit dans app/src/main/res/raw
    python scripts/make_sling_sounds.py --only wood,ice    -> seulement ces familles

Prises : FSD50K (extraits de Freesound, chacun sous sa licence ; ici seulement CC0 et CC BY) et VSCO 2 Community Edition
(CC0) pour la fanfare. Elles sont téléchargées une fois dans --cache (défaut : .tmp/sling_src, ignoré par git).
Auteurs et licences : SOURCES ci-dessous et CREDITS-ASSETS.md. Dépendances : numpy, scipy, soundfile, ffmpeg (PATH).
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
FSD = "https://huggingface.co/datasets/Fhrozen/FSD50k/resolve/main/clips/%s/%s.wav"
VSCO = "https://raw.githubusercontent.com/sgossner/VSCO-2-CE/master/"

# numéro Freesound -> (partie de FSD50K, licence, auteur, titre)
SOURCES = {
    "330247": ("dev", "CC0", "Adam_N", "Rubber squeeze 8.wav"),
    "234178": ("dev", "CC BY", "Terhen", "Balloon_Creak_Long_Twist_2.wav"),
    "234204": ("dev", "CC BY", "Terhen", "Balloon_Creak_Long_Twist_5.wav"),
    "234195": ("dev", "CC BY", "Terhen", "Balloon_Creak_Short_Twist_Multiple_4.wav"),
    "234172": ("dev", "CC BY", "Terhen", "Balloon_Burst_Pop_2.wav"),
    "127555": ("dev", "CC0", "romulofs", "Leather.wav"),
    "145034": ("dev", "CC BY", "D W", "Effect-LeatherSqueak-001.wav"),
    "383664": ("dev", "CC0", "pjcohen", "Standup_Bass_Stop_Bartok_E1.wav"),
    "383645": ("dev", "CC0", "pjcohen", "Standup_Bass_Stop_Bartok_D2.wav"),
    "383635": ("dev", "CC0", "pjcohen", "Standup_Bass_Stop_Bartok_C#2.wav"),
    "394099": ("dev", "CC0", "deleted_user_6479820", "Whip Crack Swish"),
    "394180": ("eval", "CC0", "saturdaysoundguy", "Arrow Loose and Flyby"),
    "387753": ("dev", "CC BY", "Jagadamba", "Slap 10"),
    "426206": ("dev", "CC BY", "kev_durr", "Torch_Swinging Quickly 1.wav"),
    "426207": ("dev", "CC BY", "kev_durr", "Torch_Swinging_ medium speed 1.wav"),
    "426209": ("dev", "CC BY", "kev_durr", "Fire Torch_Whoosh 2(medium speed).wav"),
    "336014": ("dev", "CC BY", "S. Dedalus", "windwand2.aiff"),
    "93959": ("dev", "CC BY", "CGEffex", "Concrete block hitting the ground.flac"),
    "232358": ("dev", "CC BY", "RICHERlandTV", "Heavy Impacts"),
    "332668": ("dev", "CC0", "Reitanna", "big thud2.wav"),
    "346693": ("dev", "CC0", "Adam_N", "Body fall_03.wav"),
    "346694": ("dev", "CC0", "Adam_N", "Body fall_02.wav"),
    "348244": ("dev", "CC0", "newagesoup", "PUNCH-BOXING-01.wav"),
    "204026": ("dev", "CC BY", "duckduckpony", "Impacts_Splatter_Pineapple_001.wav"),
    "361030": ("dev", "CC0", "gprosser", "splat2.ogg"),
    "88511": ("dev", "CC BY", "GagaMan", "squish.wav"),
    "85604": ("dev", "CC BY", "JanKoehl", "walk-mud01.wav"),
    "178021": ("dev", "CC0", "LampEight", "Soapy Hands"),
    "258040": ("dev", "CC BY", "Jagadamba", "Chopping Wood 01"),
    "320376": ("dev", "CC BY", "yadronoff", "Axe Chopping.wav"),
    "258042": ("dev", "CC BY", "Jagadamba", "Falling logs 01"),
    "158199": ("eval", "CC BY", "davilca", "sfx-creaks-1.wav"),
    "386222": ("dev", "CC0", "ldezem", "Wood - Chopping 4"),
    "352207": ("dev", "CC BY", "InspectorJ", "Crunching, Wooden Fence, A.wav"),
    "164472": ("dev", "CC0", "Adam_N", "Crack of branch 3.wav"),
    "248258": ("eval", "CC0", "stondi", "floorboards creaking"),
    "159645": ("dev", "CC0", "rightpurdy", "CHAIR,_WOODEN_SQUEAKS2.wav"),
    "426204": ("dev", "CC BY", "kev_durr", "Chipping Large Ice Block 2.wav"),
    "426205": ("dev", "CC BY", "kev_durr", "Chipping large Ice Block 1.wav"),
    "420876": ("dev", "CC BY", "InspectorJ", "Digging, Ice, Hammer, C.wav"),
    "420877": ("dev", "CC BY", "InspectorJ", "Digging, Ice, Hammer, B.wav"),
    "420878": ("dev", "CC BY", "InspectorJ", "Digging, Ice, Hammer, A.wav"),
    "406073": ("dev", "CC0", "Anthousai", "water - ice - cooler - dropping a chunk of ice into cooler 01.wav"),
    "406074": ("dev", "CC0", "Anthousai", "water - ice - cooler - dropping a chunk of ice into cooler 08.wav"),
    "406076": ("dev", "CC0", "Anthousai", "water - ice - cooler - dropping a chunk of ice into cooler 06.wav"),
    "405632": ("dev", "CC0", "Anthousai", "footsteps - ice 03.wav"),
    "405633": ("dev", "CC0", "Anthousai", "footsteps - ice 02.wav"),
    "28658": ("dev", "CC BY", "Corsica_S", "amy breaking ice.flac"),
    "342546": ("eval", "CC0", "timbreknight", "Ice cracking"),
    "70112": ("dev", "CC BY", "JustinBW", "Crack and Stress.wav"),
    "82110": ("dev", "CC0", "Gniffelbaf", "Balloon-Burst-02-edit.wav"),
    "82114": ("dev", "CC0", "Gniffelbaf", "Balloon-Burst-04-edit.wav"),
    "222373": ("dev", "CC BY", "qubodup", "Balloon Pop"),
    "403570": ("eval", "CC0", "LamaMakesMusic", "Balloon_Pop.wav"),
    "13959": ("dev", "CC0", "adcbicycle", "7.wav"),
    "138343": ("dev", "CC BY", "Tdude9000", "Running_Slip_on_Gravel.wav"),
    "132929": ("dev", "CC0", "CkSned", "Explosion and Rubble/Debris"),
    "419447": ("dev", "CC BY", "Mativve", "Snow step 3"),
    "269856": ("dev", "CC BY", "iujhu", "snow_9.wav"),
    "387694": ("dev", "CC BY", "Jagadamba", "Electric drill 1"),
    "346933": ("dev", "CC BY", "klankbeeld", "Woods NL 01 160603_0902.wav"),
    "392078": ("dev", "CC BY", "klankbeeld", "surf close 01 Dishoek NL 170510_1137.wav"),
    "180328": ("dev", "CC0", "Aeonemi", "Soft Wind Blowing.mp3"),
}
# orchestre (VSCO 2 CE, CC0) : nom court -> (fichier, note réelle en demi-tons MIDI)
ORCH = {
    "horn_a3": ("Brass/F Horn/sus/MOHorn_sus_A2_v3_1.wav", 56.95), "horn_d3": ("Brass/F Horn/sus/MOHorn_sus_D2_v3_1.wav", 49.98),
    "horn_f3": ("Brass/F Horn/sus/MOHorn_sus_F2_v3_1.wav", 52.94), "horn_c4": ("Brass/F Horn/sus/MOHorn_sus_C3_v3_1.wav", 59.99),
    "hstac_a3": ("Brass/F Horn/stac/MOHorn_stac_A2_v3_rr1.wav", 56.84), "hstac_f3": ("Brass/F Horn/stac/MOHorn_stac_F2_v3_rr1.wav", 53.09),
    "cello_d3": ("Strings/Cello Section/susvib/susvib_D2_v3_1.wav", 49.99), "cello_g2": ("Strings/Cello Section/susvib/susvib_G1_v3_1.wav", 42.99),
    "viola_d4": ("Strings/Viola Section/susvib/ViolaEns_susvib_D3_v2_1.wav", 61.84), "viola_a4": ("Strings/Viola Section/susvib/ViolaEns_susvib_A3_v2_1.wav", 69.06),
    "violin_fs4": ("Strings/Violin Section/susVib/VlnEns_susVib_F#3_v2.wav", 65.91), "violin_a4": ("Strings/Violin Section/susVib/VlnEns_susVib_A3_v2.wav", 69.05),
    "bass_d2": ("Strings/Solo Contrabass/Pizz/BKCtbss_Pizz_D1_v1_rr1.wav", 38.10),
    "timp": ("Percussion/Timpani/Timpani3_Hit_v3_rr1_Sum.wav", 37.32),
    "roll": ("Percussion/Timpani/Timpani3_Roll_v3_rr1_Sum.wav", 37.32),
    "harp_d4": ("Strings/Harp/KSHarp_D4_mf.wav", 61.87), "harp_a4": ("Strings/Harp/KSHarp_A4_mf.wav", 68.90), "harp_d6": ("Strings/Harp/KSHarp_D6_mf.wav", 85.94),
}

CACHE = ROOT / ".tmp" / "sling_src"
_mem = {}


def fetch(url, dst):
    if not dst.exists():
        dst.parent.mkdir(parents=True, exist_ok=True)
        data = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"}), timeout=90).read()
        if data[:4] != b"RIFF":
            raise RuntimeError("pas un WAV : " + url)
        dst.write_bytes(data)
    return dst


def src(k):
    """La prise [k], mono, 44,1 kHz, crête à 1."""
    if k not in _mem:
        if k in ORCH:
            f = ORCH[k][0]
            p = fetch(VSCO + urllib.parse.quote(f), CACHE / Path(f).name)
        else:
            p = fetch(FSD % (SOURCES[k][0], k), CACHE / (k + ".wav"))
        x, sr = sf.read(str(p), always_2d=True)
        x = x.mean(axis=1)
        if sr != SR:
            x = signal.resample_poly(x, SR, sr)
        x = x - x.mean()
        _mem[k] = x / (np.abs(x).max() + 1e-9)
    return _mem[k]


# ----------------------------------------------------------------------------- petits outils
def n_(t):
    return int(round(t * SR))


def rng(*k):
    return np.random.default_rng(list(k))


def hp(x, f, o=2):
    return signal.sosfilt(signal.butter(o, f, "highpass", fs=SR, output="sos"), x)


def lp(x, f, o=2):
    return signal.sosfilt(signal.butter(o, min(f, SR * .45), "lowpass", fs=SR, output="sos"), x)


def bp(x, a, b, o=2):
    return lp(hp(x, a, o), b, o)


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


def cut(k, t0, sec, fi=.0015, fo=.03, norm=True):
    x = src(k) if isinstance(k, str) else k
    y = x[max(0, n_(t0)):n_(t0 + sec)].copy()
    a, b = max(2, n_(fi)), min(len(y) // 2, max(2, n_(fo)))
    y[:a] *= np.linspace(0, 1, a)
    y[-b:] *= np.linspace(1, 0, b) ** 2
    return y / (np.abs(y).max() + 1e-9) if norm else y


def hit(k, t, sec, pre=.0012, fo=None, back=.06, ahead=.12, thr=.18):
    """La frappe la plus proche de [t] : coupée juste avant son attaque, pour que toutes les couches tombent ensemble."""
    x = src(k) if isinstance(k, str) else k
    a, b = max(0, n_(t - back)), min(len(x), n_(t + ahead))
    w = np.abs(x[a:b])
    i = a + int(np.argmax(w > thr * w.max()))
    return cut(k, max(0, i / SR - pre), sec, .0008, sec * .55 if fo is None else fo)


def dec(x, tau, hold=.0):
    t = np.maximum(0, np.arange(len(x)) / SR - hold)
    return x * np.exp(-t / tau)


def mix(sec, *layers):
    """[(son, instant, niveau)] posés sur une bande de [sec] secondes."""
    y = np.zeros(n_(sec))
    for x, at, g in layers:
        i = n_(at)
        m = min(len(x), len(y) - i)
        if m > 0:
            y[i:i + m] += x[:m] * g
    return y


def sat(x, k):
    x = x / (np.abs(x).max() + 1e-9)
    y = np.tanh(signal.resample_poly(x, 4, 1) * k) / np.tanh(k)
    return signal.resample_poly(y, 1, 4)[:len(x)]


def snap(x, body, tau, tip=.014):
    """Rend son attaque à un empilement que la saturation a aplati : une pointe, puis un corps [body] qui s'éteint en [tau]."""
    t = np.arange(len(x)) / SR
    return x * (body + (1 - body) * np.exp(-t / tip)) * np.exp(-t / tau)


def tail(x, rt, wet, tone=3500, pre=.012, seed=1, extra=None, low=160):
    """Un peu d'espace derrière le son."""
    m = n_(rt * 1.1)
    t = np.arange(m) / SR
    ir = bp(rng(seed, 99).standard_normal(m), low, tone) * 10 ** (-3 * t / rt) * np.minimum(1, t / .004)
    ir = np.concatenate([np.zeros(n_(pre)), ir / np.sqrt((ir ** 2).sum())])
    n = len(x) + n_(rt * .8 if extra is None else extra)
    return np.concatenate([x, np.zeros(n - len(x))]) + wet * signal.fftconvolve(x, ir)[:n] if len(x) + len(ir) - 1 >= n else \
        np.concatenate([x, np.zeros(n - len(x))]) + wet * np.pad(signal.fftconvolve(x, ir), (0, n - len(x) - len(ir) + 1))


def seamless(y, xf):
    """Boucle sans raccord : la fin se fond (puissance constante) dans le début."""
    m = n_(xf)
    a = y[:-m].copy()
    w = np.linspace(0, np.pi / 2, m)
    a[:m] = a[:m] * np.sin(w) + y[-m:] * np.cos(w)
    return a


def cloud(sec, grains, per_s, seed, lo=.75, hi=1.3, gmin=.25, wrap=True):
    """Nuée de vrais chocs, tirés au hasard : la matière d'un écroulement qui dure. Boucle parfaite ([wrap])."""
    r = rng(seed)
    y = np.zeros(n_(sec))
    last = -1
    for k in range(int(sec * per_s)):
        g = int(r.integers(len(grains)))
        if g == last:
            g = (g + 1) % len(grains)
        last = g
        x = rate(grains[g], r.uniform(lo, hi)) * (gmin + (1 - gmin) * r.random() ** 2)
        i = int((k + r.uniform(-.45, .45)) / per_s * SR) % len(y)
        if wrap:
            np.add.at(y, (i + np.arange(len(x))) % len(y), x)
        else:
            m = min(len(x), len(y) - i)
            y[i:i + m] += x[:m]
    return y


OUT = {}


def put(name, x, lufs, top=9500, low=55, fade=.03, loop=False, ceil=.89, q=4, sr=SR):
    """Finition : coupe le grave inutile, adoucit l'aigu, règle la sonie (partie active), limite les crêtes."""
    x, low = np.asarray(x, float), max(low, 92)                                          # (un téléphone ne rend rien dessous : ce serait de la place perdue)
    if loop:
        y = np.tile(x, 3)
        x = lp(hp(y, low, 3), top)[len(x):2 * len(x)]
    else:
        x = lp(hp(x, low, 3), top)
        e = np.abs(x)
        live = np.nonzero(e > e.max() * 10 ** (-54 / 20))[0]
        x = x[:live[-1] + 1]
        k = min(len(x) // 2, n_(fade))
        x[-k:] *= np.linspace(1, 0, k) ** 2
    for _ in range(4):
        x = x * 10 ** ((lufs - gs.loud(x)) / 20)
        x = np.tile(gs.limiter(np.tile(x, 3), ceil)[len(x):2 * len(x)], 1) if loop else gs.limiter(x, ceil)
    if not loop:
        m = min(24, len(x))
        x[:m] *= np.linspace(0, 1, m)
        x[-64:] *= np.linspace(1, 0, 64)
    OUT[name] = (x, q, sr)


# ----------------------------------------------------------------------------- 1. TIRER
def pull():
    # le caoutchouc qui se tord (ballon, câble) ralenti jusqu'à devenir épais, et le cuir de la poche qui frotte
    rub = [("234178", 2.6, .62), ("234204", 1.6, .60), ("234178", 3.7, .66), ("330247", .55, .58), ("234204", 3.3, .64), ("234178", 5.0, .68), ("330247", .80, .62), ("234178", 6.2, .70)]
    lea = [(1.33, .8), (1.78, .75), (.80, .8), (2.75, .8), (3.55, .75), (4.0, .8), (4.55, .8), (4.9, .85)]
    for i, ((k, t, r), (t2, r2)) in enumerate(zip(rub, lea)):
        a = rate(cut(k, t, .16 + .012 * i, .02, .06), r)
        b = rate(hit("127555", t2, .20, fo=.12, back=.1), r2)
        y = mix(.34, (bell(lp(a, 4200), 420, 5, .8), 0, .8), (bp(b, 110, 2600), .012, .9))
        put(f"pull_{i + 1}", tail(y, .12, .10, 2500, seed=i), -21, 5200, 90, .06)
    # à fond : un râle de caoutchouc tendu qui tremble, en boucle
    a = rate(cut("234178", 5.3, 2.2, .01, .01), .60)
    b = rate(cut("145034", 3.35, 1.0, .01, .01), .42)
    m = min(len(a), len(b) * 2, n_(2.3))
    b = np.tile(b, 2)[:m]
    y = lp(a[:m], 3000) + .35 * bp(b, 150, 2600)
    y = y / (np.sqrt(lp(y ** 2, 3)).clip(.02) + .02)
    put("taut", seamless(y, .35), -25, 4200, 90, loop=True, q=3)
    # relâché sans tirer : la gomme revient, mollement
    y = mix(.4, (dec(rate(hit("383645", .02, .5), 1.2), .05), 0, .7), (rate(hit("127555", 3.05, .25), .8), .01, .6), (dec(hit("387753", .05, .2), .03), 0, .12))
    put("slack", y, -21, 5000, 80)


# ----------------------------------------------------------------------------- 2. LANCER
def throw():
    for i, (k, r, tw) in enumerate([("383664", 1.32, .10), ("383635", 1.10, .10), ("383645", 1.02, .10)]):
        s = src(k)
        low = dec(rate(hit(k, .02, .7), r), .075, .015)                               # le corps : la corde grave qui claque et s'étouffe
        n = len(low)
        low = np.interp(np.cumsum(1 + .35 * np.exp(-np.arange(n) / SR / .03)) - 1, np.arange(n), low, right=0)   # (la tension tombe d'un coup)
        crack = hit("394099", .13, .22, fo=.12, thr=.5)
        slap = hit("387753", .05, .16, fo=.1)
        loose = hit("394180", .06, .30, fo=.2)
        thud = dec(rate(hit("332668", .04, .4), 1.25), .06)
        y = mix(.62, (sat(low, 1.6), .002, 1.0), (thud, .003, .75), (hp(crack, 300), 0, .85), (bp(slap, 500, 7000), .001, .42), (bp(loose, 300, 5000), .004, .28),
                (lp(cut("426207", [1.16, 2.38, 3.55][i], .42, .02, .2), 2500), .03, .30))
        put(f"throw_{i + 1}", tail(snap(sat(y, 1.4), .45, .13), .22, .10, 3000, seed=20 + i), -12.5, 8800, 60, .08)
    for i, (t, r) in enumerate([(1.05, .95), (3.45, .88), (4.68, 1.02), (6.05, .92)]):   # l'air déplacé : de vraies torches qu'on agite, avec leur grave
        put(f"swoosh_{i + 1}", bell(rate(cut("426207", t, .62, .10, .3), r), 190, 3), -15, 6500, 70, .1)
    # l'air qui file autour du fruit : boucle, le jeu règle le niveau et la hauteur sur la vitesse
    g = [cut("426206", t, .24, .11, .11) for t in (.14, .92, 1.02, 1.30, 1.42, 1.55, 2.05, 2.18, 2.30, 3.24)] + [cut("426209", t, .24, .11, .11) for t in (1.22, 1.32, 1.42)]
    y = cloud(1.6, g, 34, 5, .85, 1.1, .75)
    put("air", bell(y, 320, 3), -19, 5200, 80, loop=True, q=3)
    y = seamless(cut("336014", 6.2, 1.9, .001, .001), .3)                               # rhombe : ce qui tourne en volant (banane, ananas)
    put("whirl", bell(rate(np.tile(y, 2), .8)[:int(len(y) / .8)], 230, 5), -20, 4200, 90, loop=True, q=3)


# ----------------------------------------------------------------------------- 3. FRAPPER
CB = [1.11, 2.65, 4.88, 6.25]                                                          # bloc de béton lâché


def punch():
    sack = [1.23, 2.15, 3.73, .52]
    for i in range(4):
        a = dec(rate(hit("93959", CB[i], .7), 1.75 + .07 * i), .10, .03)                # le poids (remonté là où une tablette le rend)
        b = dec(rate(hit("232358", sack[i], .5), 1.0 + .04 * i), .09, .03)
        c = rate(hit("348244", .10, .5, back=.1, ahead=.3), 1.15 + .05 * i)
        d = dec(rate(hit("332668", .04, .45), 1.05 + .06 * i), .08, .02)
        y = mix(.62, (a, 0, .8), (b, 0, .95), (hp(c, 90), 0, .55), (d, 0, .9), (bp(hit("387753", .05, .1), 700, 6000), 0, .30), (dec(hit("320376", AX[i], .25), .045), 0, .55), (dec(rate(hit("204026", [.04, 1.73, 3.81, 6.23][i], .3), .9), .07), .002, .40))
        put(f"punch_{i + 1}", tail(snap(bell(bell(sat(bell(y, 170, -2, .8), 3.6), 480, 8, .7), 160, -1.5, .8), .66, .20, .02), .22, .10, 1800, seed=30 + i), -9.5, 7500, 65, .1, ceil=.94, q=5)
    for i, (k, t, r) in enumerate([("346693", .89, 1.1), ("346694", .57, 1.35), ("232358", 4.63, 1.15), ("232358", 3.0, 1.2)]):
        y = dec(rate(hit(k, t, .5), r), .08, .02)
        put(f"thump_{i + 1}", bell(sat(y, 1.6), 180, 4, .8), -16, 5000, 65, .1)


def juice():
    pine, wet = [.04, 1.73, 3.81, 6.23, 1.73], [("88511", 1.46), ("361030", .01), ("85604", .72), ("88511", 4.49), ("85604", .12)]
    for i in range(5):
        a = rate(hit("204026", pine[i], .75, fo=.45), [.80, .84, .78, .82, .70][i])      # ananas écrasé au poing, un peu ralenti : plus gros
        b = rate(hit(wet[i][0], wet[i][1], .45), .82)
        c = rate(cut("204026", [.35, 2.05, 4.25, 6.55, 4.9][i], .5, .03, .3), .8)        # le jus et la pulpe qui retombent
        d = dec(rate(hit("232358", 1.23, .3), 1.25), .05)
        y = mix(.85, (snap(bell(a, 700, 5), .55, 1., .03), 0, 1.0), (bell(b, 350, 5), .008, .75), (c, .10, .50), (d, 0, .70))
        put(f"juice_{i + 1}", lp(sat(y, 1.8), 7200), -14.5, 7600, 80, .18)


# ----------------------------------------------------------------------------- 4. LES MATIÈRES
AX = [3.75, 5.62, 7.52, 11.30, 14.38, 17.87]
CW = [.73, 2.79, 5.32, 8.46, 11.24, 17.95]
CAB = [.14, 1.06, 2.42, 3.16, 1.71]


def wood():
    for i in range(6):                                                                  # un cube de bois plein
        y = mix(.36, (dec(hit("320376", AX[i], .34), .07, .02), 0, .8), (dec(rate(hit("258040", CW[i], .34), 1.12), .06, .02), 0, .8), (dec(hit("158199", CAB[i % 5], .3), .05), 0, .35))
        put(f"wood_{i + 1}", bell(sat(y, 1.4), 210, 2.5), -14.5, 8200, 75, .08)
    for i in range(5):                                                                  # une grosse poutre : plus grave, plus longue, avec du coffre
        y = mix(.6, (dec(rate(hit("258040", CW[(i + 2) % 6], .5), .74), .10, .03), 0, .85), (dec(rate(hit("158199", CAB[i % 4], .5), .82 - .1 * (i // 4)), .11, .03), 0, .85),
                (dec(rate(hit("93959", CB[i % 4], .5), 1.7), .08, .02), 0, .55), (rate(hit("320376", AX[(i + 3) % 6], .4), .8), .002, .45))
        put(f"beam_{i + 1}", tail(bell(sat(y, 2.4), 420, 5, .7), .2, .07, 1600, seed=50 + i), -12.5, 7000, 60, .1)
    sp = [("164472", .16), ("352207", .40), ("386222", 6.0), ("352207", 1.88)]
    for i, (k, t) in enumerate(sp):                                                     # le bois qui craque sous un coup très fort
        y = mix(.5, (hit(k, t, .45, fo=.3), 0, .8), (rate(hit("386222", [3.02, 12.08, 8.96, 15.04][i], .4), .8), .004, .7), (cut("352207", [.62, 1.62, .52, 1.70][i], .22, .01, .15), .05, .35))
        put(f"split_{i + 1}", lp(sat(y, 1.5), 7000), -16, 7600, 120, .15)


def wob(x, f, depth, tau):
    """La gelée tremblote : le volume et la hauteur ondulent, de moins en moins (même cadence que le ressort à l'écran)."""
    t = np.arange(len(x)) / SR
    e = np.exp(-t / tau)
    pos = np.cumsum(1 + .22 * depth * e * np.sin(2 * np.pi * f * t)) - 1
    return np.interp(pos, np.arange(len(x)), x, right=0) * (1 - depth * .5 * (1 - e * np.cos(2 * np.pi * f * t)) * np.minimum(1, t / .02))


def jelly():
    sq = [("178021", 7.73), ("88511", 1.46), ("178021", 9.62), ("85604", .72), ("178021", 11.2), ("88511", 3.0)]
    for i, (k, t) in enumerate(sq):
        a = rate(hit(k, t, .5, back=.12, ahead=.2), .72)
        b = np.concatenate([dec(rate(hit("13959", .02, .36), .62 + .05 * (i % 3)), .16), np.zeros(n_(.1))])   # la peau tendue d'un ballon de basket : l'élastique
        c = dec(rate(hit("232358", [1.23, 2.15, 3.73, .52, 3.0, 4.63][i], .5), 1.1), .10)
        y = mix(.62, (bell(lp(a, 5200), 500, 4), .006, .62), (lp(b, 1500), 0, .75), (c, 0, .75))
        put(f"jelly_{i + 1}", bell(bell(wob(sat(y, 2.2), 9.5 + .8 * (i % 3), .75, .28), 230, 2), 520, 4.5, .8), -14, 5200, 75, .14)


def shards(seed, sec=.9, per=26, start=.04):
    """Les éclats de glace qui retombent, de plus en plus rares."""
    r = rng(seed)
    pool = [hit("342546", t, .14, fo=.1) for t in (.47, .56, 1.02, 1.32, 1.92)] + [cut("426204", t, .10, .002, .07) for t in (.33, .51, .72, .81)] + [cut("426205", t, .10, .002, .07) for t in (.42, .54, .81, .92)]
    y = np.zeros(n_(sec))
    for _ in range(int(per * sec)):
        t = start + (sec - start - .16) * r.beta(1.1, 2.6)
        x = rate(pool[int(r.integers(len(pool)))], r.uniform(.8, 1.35)) * r.uniform(.15, .7) * (1 - .7 * t / sec)
        i = n_(t)
        m = min(len(x), len(y) - i)
        y[i:i + m] += x[:m]
    return y


def ice():
    cub = [("420876", .09), ("420878", .08), ("420877", .15), ("406073", .02), ("406074", .02), ("406076", .02)]
    for i, (k, t) in enumerate(cub):                                                    # deux blocs de glace qui se cognent
        y = mix(.42, (dec(hit(k, t, .4), .08, .03), 0, .9), (dec(hit(*[("420878", .08), ("406073", .02), ("420876", .09), ("420878", .08), ("420876", .09), ("420877", .15)][i], .3), .05), 0, .5),
                (dec(rate(hit("232358", 1.23, .3), 1.45), .04), 0, .35), (shards(60 + i, .40, 12, .02), 0, .35))
        put(f"ice_{i + 1}", bell(sat(y, 1.4), 220, 2), -15.5, 9500, 90, .1)
    for i in range(5):                                                                  # un bloc éclate : le coup sourd du pic, la fissure, la pluie d'éclats
        a = hit(["426204", "426205"][i % 2], .02, 1.05, back=.02, fo=.5)
        b = hit("28658", [2.67, .69, 4.86, 2.67, .69][i], .4)
        c = hit("342546", [3.95, 2.45, 4.35, 1.92, 3.95][i], .4, back=.1, ahead=.2)
        y = mix(1.1, (rate(a, [.92, .96, 1.04, .88, 1.08][i]), 0, .95), (rate(b, .9 + .05 * i), 0, .55), (c, .006, .40), (dec(rate(hit("93959", CB[i % 4], .4), 1.9), .06), 0, .50), (shards(70 + i, 1.0, 26), .02, .50))
        put(f"shatter_{i + 1}", tail(bell(snap(sat(y, 2.0), .5, .9, .06), 700, 3, .8), .5, .10, 6500, seed=70 + i, low=400), -12, 9800, 80, .3)


def balloon():
    for i, t in enumerate([.18, .84, 1.46, 3.27, 3.83]):                                # la peau d'un ballon qui frotte
        put(f"rub_{i + 1}", mix(.24, (rate(cut("234195", t - .03, .2, .01, .08), .74), 0, 1.), (dec(rate(hit("13959", .02, .2), 1.3), .04), 0, .25)), -19, 5500, 110, .05)
    pops = [("82110", .02), ("222373", .02), ("234172", .18), ("403570", .02), ("82114", .02)]
    for i, (k, t) in enumerate(pops):                                                   # il éclate pour de vrai, dehors : court, plein, sans siffler
        y = mix(.42, (dec(rate(hit(k, t, .42, back=.02), .88), .07, .01), 0, 1.0), (dec(rate(hit("332668", .04, .3), 1.35), .045), 0, .6))
        put(f"pop_{i + 1}", lp(sat(y, 1.7), 7000), -14.5, 7500, 85, .12)


# ----------------------------------------------------------------------------- 5. L'ÉCROULEMENT
def fall():
    # la tour penche : le bois se plaint
    for i, (k, t, d, r) in enumerate([("248258", .80, .5, .62), ("159645", .80, .55, .50), ("248258", 1.95, .6, .66)]):
        y = rate(cut(k, t, d, .03, .2), r)
        put(f"lean_{i + 1}", tail(bell(lp(y, 3800), 260, 5), .25, .10, 2200, seed=80 + i), -18, 4800, 70, .15)
    for i, t in enumerate([.30, 1.42]):                                                 # la glace sous contrainte
        put(f"icelean_{i + 1}", bell(rate(cut("70112", t, .55, .02, .2), .72), 350, 4), -18.5, 7000, 90, .12)
    # le grondement : des dizaines de vrais chocs mêlés, en boucle ; son niveau suit ce qui bouge vraiment
    logs = [rate(cut("258042", t, .30, .01, .16), .8) for t in (.35, .70, .84, 1.08, 1.28, 1.50, 1.62)]
    blk = [dec(rate(hit("258040", t, .4), .8), .08, .02) for t in CW] + [dec(rate(hit("158199", t, .4), .85), .09) for t in CAB]
    con = [dec(rate(hit("93959", t, .6), 1.35), .13) for t in CB]
    y = 1.0 * cloud(3.0, logs, 9, 90, .8, 1.15) + .9 * cloud(3.0, blk, 11, 91, .75, 1.3) + 1.1 * cloud(3.0, con, 5, 92, .85, 1.2, .5)
    put("rumble", lp(sat(y, 1.3), 3800), -16, 4200, 60, loop=True)
    pile = [cut("405632", t, .22, .01, .12) for t in (.60, .72, 1.05, 1.15, 1.25)] + [cut("405633", t, .22, .01, .12) for t in (.02, .57, .76, 1.06)] + [hit(k, .02, .4) for k in ("406073", "406074", "406076")]
    y = 1.0 * cloud(3.0, pile, 13, 95, .75, 1.2) + .9 * cloud(3.0, con, 5, 96, .9, 1.25, .5) + .4 * cloud(3.0, blk, 5, 97, .9, 1.3)
    put("icefall", lp(sat(y, 1.3), 6500), -16.5, 7000, 70, loop=True)
    soft = [dec(rate(hit("232358", t, .4), .95), .10) for t in (.52, 1.23, 2.15, 3.0, 3.73, 4.63)] + [dec(rate(hit("346693", .89, .4), 1.1), .1)]
    rubs = [bell(rate(cut("178021", t, .3, .02, .15), .65), 450, 4) for t in (7.70, 9.6, 11.2, 13.0)]
    y = 1.0 * cloud(3.0, soft, 11, 100, .8, 1.25) + .45 * cloud(3.0, rubs, 6, 101, .8, 1.1) + .45 * cloud(3.0, blk, 5, 102, .8, 1.2)
    put("softfall", lp(sat(y, 1.3), 3200), -16.5, 3800, 65, loop=True)
    # les derniers cubes : ils basculent, cognent de plus en plus vite et se posent
    wd = [dec(hit("320376", t, .22), .045) for t in AX] + [dec(rate(hit("258040", t, .22), 1.2), .045) for t in CW]
    ic = [dec(hit("420876", .09, .2), .04), dec(hit("420878", .08, .2), .04), dec(hit("420877", .15, .2), .04), dec(hit("406074", .02, .2), .04)]

    def settle(pool, seed, count, first):
        r = rng(seed)
        y, t, g, step = np.zeros(n_(1.2)), 0., 1., first
        for k in range(count):
            x = rate(pool[int(r.integers(len(pool)))], r.uniform(.9, 1.12)) * g
            i = n_(t)
            y[i:i + len(x)] += x[:len(y) - i]
            t, g, step = t + step, g * .74, step * .76
        return y
    for i in range(4):
        put(f"settle_{i + 1}", settle(wd, 110 + i, 5 + i % 3, [.19, .23, .17, .21][i]), -18, 6500, 80, .1)
    for i in range(2):
        put(f"icesettle_{i + 1}", settle(ic, 120 + i, 6, [.16, .20][i]) + .3 * mix(1.2, (shards(125 + i, .9, 10), 0, 1.)), -18.5, 8500, 90, .1)
    for i, (k, t) in enumerate([("138343", .30), ("132929", 5.2)]):                      # un peu de terre et de poussière qui retombe
        y = cut(k, t, 1.25, .05, 1.0)
        y = y / (np.sqrt(lp(y ** 2, 12).clip(0)) + .06)                                    # (un voile égal, sans cailloux qui dépassent)
        put(f"dust_{i + 1}", bp(y, 350, 5200), -24, 5500, 300, .3, q=3)
    # le sol de chaque décor : herbe, sable, neige
    for i, (t, g) in enumerate([(1.23, 1.05), (3.73, .95), (.52, 1.12)]):
        th = dec(rate(hit("232358", t, .4), g), .08, .02)
        bl = dec(rate(hit("93959", CB[i], .4), 1.7), .07)
        put(f"grass_{i + 1}", bell(sat(mix(.45, (th, 0, .9), (bl, 0, .6), (dec(rate(hit("258040", CW[i], .3), .85), .05), 0, .30)), 1.6), 160, 3), -15, 4500, 65, .1)
        sd = cut("138343", [.50, 1.02, 1.70][i], .28, .004, .2)
        put(f"sand_{i + 1}", sat(mix(.45, (th, 0, .9), (bl, 0, .45), (bp(sd, 500, 6000), 0, .5)), 1.5), -15.5, 6000, 65, .1)
        sn = rate(cut(*[("419447", .05), ("269856", .01), ("419447", .16)][i], .30, .004, .2), .8)
        put(f"snow_{i + 1}", sat(mix(.45, (lp(th, 1400), 0, .9), (lp(bl, 1200), 0, .45), (bp(sn, 300, 5500), 0, .55)), 1.5), -16, 5000, 65, .1)
    # l'espace du décor derrière un très gros coup : lisière au loin, plage ouverte, neige feutrée, nuages
    k = mix(.4, (dec(rate(hit("93959", 1.11, .5), 1.6), .08), 0, 1.), (dec(rate(hit("258040", 2.79, .3), .8), .06), 0, .8))
    for i, (rt, tone, pre, taps) in enumerate([(.9, 2200, .045, (.19, .31)), (.55, 1500, .03, ()), (.45, 900, .02, ()), (1.7, 2600, .06, (.26,))]):
        w = tail(k, rt, 1., tone, pre, 130 + i, rt)
        w[:len(k)] -= k
        for a in taps:
            w += mix(len(w) / SR, (lp(k, 1100), a, .10))
        put(f"space_{i}", w, -23, 3000, 90, .3, q=3)


# ----------------------------------------------------------------------------- 6. LES POUVOIRS
def power():
    # la grappe s'ouvre : la rafle casse, les grains sautent
    y = np.zeros(n_(.75))
    r = rng(140)
    y += mix(.75, (hit("164472", .16, .2), 0, .55), (rate(hit("204026", 1.73, .5), 1.1), .01, .8))
    for j in range(9):
        y += mix(.75, (dec(rate(hit(*[("178021", 7.73), ("88511", 1.46), ("85604", .72)][j % 3], .16, back=.1), 1.15 + .08 * j), .035), .03 + .034 * j + .008 * r.random(), .55), (dec(rate(hit("13959", .02, .12), 1.5 + .05 * j), .02), .03 + .034 * j, .35))
    put("grapes", bell(sat(y, 1.5), 260, 3), -15, 7500, 85, .1)
    # le melon-bombe : un vrai grand boum, puis la chair et l'écorce qui pleuvent
    for i in range(2):
        b = cut("132929", .05, 1.3, .001, .9)
        p = mix(1.9, (bell(rate(b, 1.45 + .1 * i), 140, 4, .7), 0, .9), (dec(rate(hit("93959", CB[i], .7), 1.45), .16, .03), 0, .9), (dec(rate(hit("332668", .04, .45), .95), .12), 0, .8),
                (rate(hit("204026", [3.81, 6.23][i], .8), .66), .012, .8), (rate(cut("204026", [4.2, 1.95][i], .9, .05, .6), .75), .22, .55), (hit("352207", [.40, 1.88][i], .3), .005, .30))
        for j in range(7):
            p += mix(1.9, (dec(rate(hit("85604", [.12, .72][j % 2], .25), .8 + .06 * j), .06), .32 + .13 * j + .03 * rng(150, i, j).random(), .30 * .86 ** j))
        put(f"bomb_{i + 1}", tail(snap(bell(sat(p, 3.4), 480, 6.5, .7), .62, .9, .05), .7, .12, 2200, seed=150 + i), -10, 7000, 55, .4, ceil=.94, q=5)
    # l'ananas perce : une vraie mèche, ralentie, dans du bois qui s'effrite (une seconde, comme à l'écran)
    m = rate(cut("387694", .05, .95, .01, .01), .60)[:n_(1.15)]
    m = m * (1 + .35 * signal.sawtooth(2 * np.pi * 23 * np.arange(len(m)) / SR, .3))
    cr = cloud(1.15, [cut("352207", t, .10, .004, .06) for t in (.42, .55, .60, .66, 1.66, 1.75, 1.82, 1.88)], 24, 160, .55, .9, .35, False)
    kn = cloud(1.15, [dec(rate(hit("258040", t, .2), .9), .04) for t in CW], 13, 161, .8, 1.1, .5, False)
    y = mix(1.3, (hit("164472", .16, .2), 0, .5), (bp(m, 110, 2400), .0, .55), (lp(cr, 5000), .02, .7), (kn, .02, .8))
    e = np.interp(np.arange(len(y)) / SR, [0, .02, .95, 1.12, 1.3], [.7, 1, .9, .0, 0])
    put("drill", bell(sat(y * e, 1.7), 190, 4), -15, 6000, 80, .08)
    # la banane revient : elle tournoie, chaque tour souffle, elle s'éloigne puis revient plus fort
    y = np.zeros(n_(1.6))
    for j in range(8):
        t = .02 + .155 * j
        g = [.75, .6, .45, .42, .55, .75, .95, 1.][j]
        y += mix(1.6, (rate(cut("426206", [.12, .90, 3.22, .90][j % 4], .26, .08, .14), [1.15, 1.08, 1.0, .98, 1.04, 1.12, 1.2, 1.26][j]), t, g))
    wd_ = rate(cut("336014", 7.0, 1.5, .15, .3), .95)
    y += mix(1.6, (bp(wd_ * np.interp(np.arange(len(wd_)), [0, .5 * SR, 1.5 * SR], [.4, .25, .7]), 180, 2600), 0, .35))
    put("turn", bell(y, 200, 3), -16, 6000, 80, .2)
    # la noix de coco rebondit : coque de bois creux et ballon bien gonflé
    for i in range(3):
        y = mix(.42, (dec(rate(hit("13959", .02, .38), .95 + .07 * i), .09), 0, .9), (dec(rate(hit("158199", CAB[i], .3), 1.25), .05), 0, .7), (dec(rate(hit("258040", CW[i], .2), 1.35), .03), 0, .5))
        put(f"bounce_{i + 1}", bell(sat(y, 1.5), 230, 3), -14.5, 6000, 80, .1)


# ----------------------------------------------------------------------------- LA VICTOIRE
def orch(k, midi, sec, g=1., at=0., att=.02, rel=.25, skip=.0):
    x = rate(src(k)[n_(skip):], 2 ** ((midi - ORCH[k][1]) / 12))[:n_(sec)]
    x = cut(x, 0, sec, att, rel)
    return x / (np.sqrt(np.mean(x ** 2)) + 1e-9) * .1, at, g


def win():
    """Ré majeur, orchestre vrai : cors, cordes, timbale. Trois appels qui montent pendant la dernière chute, l'accord sur le bouquet (1,0 s)."""
    T, L = 1.0, 3.6
    p = [orch("timp", 38, .9, .9, 0, .002, .5), orch("bass_d2", 38, .8, .8, 0, .002, .4),
         orch("hstac_a3", 57, .34, .75, 0, .004, .12), orch("hstac_f3", 54, .34, .6, 0, .004, .12), orch("cello_d3", 50, .5, .55, 0, .012, .2, .02),
         orch("hstac_a3", 59, .30, .8, .36, .004, .12), orch("hstac_f3", 55, .30, .62, .36, .004, .12), orch("cello_g2", 43, .5, .6, .36, .012, .2, .02),
         orch("hstac_a3", 61, .30, .9, .68, .004, .12), orch("hstac_f3", 57, .30, .7, .68, .004, .12), orch("cello_g2", 45, .45, .65, .68, .012, .2, .02),
         orch("viola_d4", 62, .95, .35, .05, .35, .1, .1)]
    p += [orch("timp", 38, 2.2, 1.5, T, .002, 1.4), orch("bass_d2", 38, 1.8, 1.2, T, .002, 1.), orch("cello_d3", 50, 2.3, .85, T, .010, 1.5, .02), orch("cello_g2", 45, 2.2, .5, T, .010, 1.4, .02),
          orch("horn_d3", 50, 2.2, .75, T, .008, 1.5, .01), orch("horn_a3", 57, 2.2, .85, T, .008, 1.5, .01), orch("horn_c4", 62, 2.2, .95, T, .008, 1.5, .02), orch("horn_f3", 54, 2.2, .55, T, .008, 1.5, .03),
          orch("viola_a4", 69, 2.2, .35, T, .015, 1.4, .03), orch("violin_fs4", 66, 2.3, .45, T, .015, 1.5, .12), orch("violin_a4", 74, 2.3, .30, T, .02, 1.5, .05)]
    p += [orch(k, m, 1.2, .16 + .02 * i, .72 + .047 * i, .002, .9) for i, (k, m) in enumerate([("harp_d4", 62), ("harp_d4", 66), ("harp_a4", 69), ("harp_a4", 74), ("harp_a4", 78), ("harp_d6", 81), ("harp_d6", 86)])]
    y = mix(L, *p)
    put("win", bell(tail(y, 1.5, .28, 4200, .022, 170, .5, 200), 600, 2.5, .7), -14, 8500, 50, .9, q=5)
    # avant l'appel : roulement de timbale et cordes qui enflent, dès que la tour est vaincue et tant que ça tombe encore
    r = [orch("roll", 38, 3.2, 1.1, 0, .05, .5, 1.), orch("cello_d3", 50, 3.2, .8, 0, .05, .5, .3), orch("cello_g2", 45, 3.2, .5, 0, .05, .5, .3), orch("viola_d4", 57, 3.2, .4, 0, .05, .5, .3)]
    y = mix(3.2, *r)
    put("swell", y * np.interp(np.arange(len(y)) / SR, [0, .15, 1.6, 3.2], [.12, .2, 1, 1]) ** 1.3, -17, 5500, 50, .5)
    y = mix(.12, (dec(hit("320376", 5.62, .1), .022), 0, 1.), (dec(rate(hit("258040", .73, .1), 1.4), .02), 0, .6))
    put("tap", y, -20, 5500, 120, .04)


# ----------------------------------------------------------------------------- L'AIR DU DÉCOR
def ambience():
    def bed(k, t, sec, lo, hi):
        return seamless(bp(cut(k, t, sec + 1.2, .001, .001, False), lo, hi), 1.2)
    x = src("346933")
    e = np.sqrt(lp(hp(x, 1300) ** 2, 1.2).clip(0))                                       # oiseaux lointains, ramenés tous au même plan : aucun appel ne revient en refrain
    y = lp(x, 1300) * .8 + hp(x, 1300) * (np.median(e) / (e + .5 * np.median(e))) ** .9
    put("amb_0", bed(y, 13.0, 9.0, 250, 5500), -31, 8000, 200, loop=True, q=1, sr=32000)
    put("amb_1", bed("392078", 4.0, 9.0, 90, 5200), -30, 5500, 80, loop=True, q=1, sr=32000)
    y = bed("180328", .3, 6.2, 90, 2600)
    put("amb_2", bell(y, 480, -5), -32, 2600, 80, loop=True, q=1, sr=32000)
    put("amb_3", rate(np.tile(bell(y, 480, -8), 2), .78)[:int(len(y) / .78)], -33, 2000, 80, loop=True, q=1, sr=32000)


FAM = dict(pull=pull, throw=throw, punch=punch, juice=juice, wood=wood, jelly=jelly, ice=ice, balloon=balloon, fall=fall, power=power, win=win, ambience=ambience)


def write(dst):
    dst.mkdir(parents=True, exist_ok=True)
    total = 0
    for name, (x, q, sr) in OUT.items():
        f = dst / f"sfx_sl_{name}.ogg"
        if sr != SR:
            x = signal.resample_poly(x, sr // 100, SR // 100)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(sr), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", str(q), str(f)],
                       input=x.astype("<f4").tobytes(), check=True)
        total += f.stat().st_size
        pw = np.abs(np.fft.rfft(x)) ** 2
        fr = np.fft.rfftfreq(len(x), 1 / sr)
        body = pw[(fr >= 100) & (fr < 300)].sum() / pw.sum()
        print(f"{name:12s} {len(x) / sr:5.2f} s  {f.stat().st_size / 1024:5.1f} Ko  sonie {gs.loud(x if sr == SR else signal.resample_poly(x, SR // 100, sr // 100)):6.1f}  crete {np.abs(x).max():.2f}  100-300 Hz {100 * body:3.0f} %")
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
