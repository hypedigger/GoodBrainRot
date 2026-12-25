"""« La grenouille sauteuse » : fabrique ses sons (res/raw/sfx_jp_*.ogg) à partir d'enregistrements réels, tous CC0.

Chaque son superpose plusieurs prises (coussin, pieds mouillés, élastique, tissu, brûleur de montgolfière, cordes, harpe...),
accordées sur la musique du jeu (mi bémol majeur, gamme pentatonique mi b, fa, sol, si b, do) puis mises à niveau.
JumpSound (Kotlin) dit quand et à quel niveau on les joue ; les crédits sont dans CREDITS-ASSETS.md.

Usage : python -I scripts/make_jump_sounds.py <dossier des sources> <dossier de sortie> [nom...]
        (numpy, scipy ; ffmpeg dans le PATH ; ce qui manque dans le dossier des sources est téléchargé)
"""
import os
import re
import subprocess
import sys
import urllib.parse
import urllib.request

import numpy as np
from scipy.signal import bilinear_zpk, butter, fftconvolve, sosfilt, sosfiltfilt, zpk2sos

R = 44100
SRC, OUT = (sys.argv + ["", ""])[1:3]
ONLY = sys.argv[3:]
rng = np.random.default_rng(11)
UA = {"User-Agent": "Mozilla/5.0"}

# ------------------------------------------------------------------ sources (toutes CC0 1.0)
FREESOUND = {
    "pillow1": 388035, "pillow2": 872227, "pillow3": 582114, "pillow4": 728541, "pillow5": 640869, "pillow6": 640870,
    "splat": 495118, "steps_out": 624169, "steps_in": 326543, "drop": 792927,
    "elastic": 708182, "gymband": 689246, "trampoline": 593480, "swish": 496188, "slow_swish": 349698,
    "frog_small": 802737, "frog_deep": 251938, "frog_ribbit": 536759,
    "burner": 243763, "fire": 260555, "cloth": 391945, "unfurl": 637534, "canopy": 393056, "creak": 664929,
    "slurp": 728585, "tongue": 691911, "fizz": 382634, "falling": 842984, "gust": 726317,
    "breeze": 697217, "birds": 855953,
}
VCSL = "https://raw.githubusercontent.com/sgossner/VCSL/master/"
VSCO = "https://raw.githubusercontent.com/sgossner/VSCO-2-CE/master/"
HARP = {45: "A2_mf1", 48: "C3_mf3", 52: "E3_mf1", 55: "G3_mf1", 59: "B3_mf1", 62: "D4_mf1", 65: "F4_mf1", 69: "A4_mf1", 72: "C5_mf1", 76: "E5_mf1", 79: "G5_mf1", 83: "B5_mf1", 86: "D6_mf1", 89: "F6_mf1"}
PIZZ = {48: "C1", 50: "D2", 53: "F2", 57: "A2", 60: "C3", 64: "E3", 67: "G3", 71: "B3"}                       # violoncelles (le nom du fichier compte les octaves autrement)
CELLI = {43: "G1", 47: "B1", 50: "D2", 57: "A2", 60: "C3", 64: "E3", 67: "G3", 71: "B3"}
VIOLE = {55: "G2", 59: "B2", 62: "D3", 65: "F3", 69: "A3", 72: "C4", 76: "E4", 79: "G4"}
VIOLIN = {66: "Fs3", 69: "A3", 72: "C4", 76: "E4", 79: "G4", 83: "B4", 86: "D5"}
HORN = {51: "Ds1", 53: "F2", 55: "G1", 57: "A2", 60: "C3"}
FLUTE = {64: "E3", 69: "A3", 72: "C4", 76: "E4", 81: "A4", 84: "C5"}


def fetch(url, path):
    if not os.path.exists(path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        data = urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=90).read()
        with open(path, "wb") as f:
            f.write(data)
    return path


def decode(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-f", "f32le", "-ac", "1", "-ar", str(R), "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).astype(float)


_cache = {}


def fs(name, a=0.0, b=None):
    """Extrait [a, b] secondes d'un enregistrement de Freesound (écoute en haute qualité)."""
    sid = str(FREESOUND[name])
    if name not in _cache:
        path = os.path.join(SRC, "fs", sid, "s.ogg")
        if not os.path.exists(path):
            page = urllib.request.urlopen(urllib.request.Request(f"https://freesound.org/s/{sid}/", headers=UA), timeout=60).read().decode("utf-8", "replace")
            if "creativecommons.org/publicdomain/zero" not in page:
                raise SystemExit(f"{sid}: no longer CC0, check its licence")
            fetch(re.search(r"https://cdn\.freesound\.org/previews/\d+/\d+_\d+-[hl]q\.ogg", page)[0].replace("-lq", "-hq"), path)
        x = decode(path)
        _cache[name] = x / np.max(np.abs(x))
    x = _cache[name]
    return x[int(a * R):None if b is None else int(b * R)].copy()


def vs(kind, tag):
    """Une note d'instrument, coupée à son attaque."""
    key = kind + tag
    if key not in _cache:
        lib, folder, name = {
            "harp": ("vcsl", "Chordophones/Composite Chordophones/Concert Harp/", f"KSHarp_{tag}.wav"),
            "chimes": ("vcsl", "Idiophones/Struck Idiophones/Mark Trees/Legacy/", f"windchimes_{tag}.wav"),
            "glass": ("vcsl", "Idiophones/Friction Idiophones/Wine Glasses/Sustains/Slow/", f"glass{tag}_Main.wav"),
            "bowed": ("vcsl", "Idiophones/Struck Idiophones/Vibraphone/Bowed/", f"Vibes_bowed_{tag}_rr1_Main.wav"),
            "drum": ("vcsl", "Membranophones/Struck Membranophones/Frame Drum/", f"HDrumL_HitMuted_v2_{tag}_Sum.wav"),
            "pizz": ("vsco-2-ce", "Strings/Cello Section/pizzT/", f"pizzT_{tag}_v1_RR1.wav"),
            "pizz2": ("vsco-2-ce", "Strings/Cello Section/pizzT/", f"pizzT_{tag}_v1_RR2.wav"),
            "celli": ("vsco-2-ce", "Strings/Cello Section/susvib/", f"susvib_{tag}_v1_1.wav"),
            "viole": ("vsco-2-ce", "Strings/Viola Section/susvib/", f"ViolaEns_susvib_{tag}_v1_1.wav"),
            "violin": ("vsco-2-ce", "Strings/Violin Section/susVib/", f"VlnEns_susVib_{tag}_v1.wav"),
            "horn": ("vsco-2-ce", "Brass/F Horn/sus/", f"MOHorn_sus_{tag}_v2_1.wav"),
            "flute": ("vsco-2-ce", "Woodwinds/Flute/susvib/", f"LDFlute_susvib_{tag}_v1_1.wav"),
        }[kind]
        local = os.path.join(SRC, lib, name.replace("#", "s"))
        real = re.sub(r"(?<=[ADFG])s(?=\d)", "#", name) if kind in ("glass", "violin", "horn") else name
        x = decode(fetch((VCSL if lib == "vcsl" else VSCO) + urllib.parse.quote(folder + real), local))
        x = x / np.max(np.abs(x))
        on = np.argmax(np.abs(x) > (0.02 if kind in ("harp", "pizz", "pizz2", "drum") else 0.01))
        _cache[key] = x[max(0, on - 60):]
    return _cache[key].copy()


# ------------------------------------------------------------------ outils
def lp(x, f, o=2): return sosfiltfilt(butter(o, f / (R / 2), "low", output="sos"), x, axis=0)
def hp(x, f, o=2): return sosfiltfilt(butter(o, f / (R / 2), "high", output="sos"), x, axis=0)


def bell(x, f, db, q=1.0):
    """Creux ou bosse autour de [f] Hz."""
    a = 10 ** (db / 40); w = 2 * np.pi * f / R; al = np.sin(w) / (2 * q)
    b = np.array([1 + al * a, -2 * np.cos(w), 1 - al * a]); c = np.array([1 + al / a, -2 * np.cos(w), 1 - al / a])
    return sosfilt(np.concatenate([b, c])[None] / c[0], x, axis=0)


def tune(x, semis): r = 2 ** (semis / 12); return np.interp(np.arange(0, len(x) - 1, r), np.arange(len(x)), x)
def bend(x, semis):
    """Hauteur qui glisse : [semis], une valeur par point régulièrement répartis, en demi-tons."""
    s = np.interp(np.linspace(0, 1, len(x)), np.linspace(0, 1, len(semis)), semis); pos = np.cumsum(2 ** (s / 12)); return np.interp(pos[pos < len(x) - 1], np.arange(len(x)), x)
def fade(x, a=.003, d=.03):
    n = len(x); i, j = min(n, max(1, int(a * R))), min(n, max(1, int(d * R))); e = np.ones(n); e[:i] *= .5 - .5 * np.cos(np.pi * np.arange(i) / i); e[n - j:] *= .5 + .5 * np.cos(np.pi * np.arange(j) / j); return x * (e if x.ndim == 1 else e[:, None])
def shape(x, pts):
    """Enveloppe par points (seconde, gain)."""
    t = np.arange(len(x)) / R; return x * np.interp(t, [p[0] for p in pts], [p[1] for p in pts])
def unit(x, win=.05):
    """Ramène le passage le plus fort à 1 (efficace) : les dosages des couches sont alors comparables."""
    n = min(int(win * R), len(x)); c = np.concatenate([[0], np.cumsum(x ** 2)]); return x / np.sqrt(((c[n:] - c[:-n]) / n).max() + 1e-12)


class Mix:
    def __init__(self, seconds, wide=False): self.y = np.zeros((int(seconds * R), 2 if wide else 1))
    def put(self, x, at=0.0, db=0.0, pan=0.0):
        i = int(at * R); n = min(len(x), len(self.y) - i)
        if n <= 0: return self
        g = 10 ** (db / 20)
        if self.y.shape[1] == 1: self.y[i:i + n, 0] += x[:n] * g
        else:
            a = (pan + 1) * np.pi / 4; self.y[i:i + n, 0] += x[:n] * g * np.cos(a) * 1.414; self.y[i:i + n, 1] += x[:n] * g * np.sin(a) * 1.414
        return self
    def air(self, seconds=.5, wet=.12, tone=4000):
        """Un peu d'espace ouvert : queue courte, douce, différente à gauche et à droite."""
        n = int(seconds * R); out = []
        for c in range(self.y.shape[1]):
            ir = lp(rng.standard_normal(n), tone) * np.exp(-np.arange(n) / R / (seconds / 5)); ir[:int(.012 * R)] = 0; ir /= np.sqrt((ir ** 2).sum()); d = self.y[:, c]
            out.append(d + wet * fftconvolve(d, ir)[:len(d)])
        self.y = np.stack(out, 1); return self


_p = 2 * np.pi
_z, _pp, _k = bilinear_zpk([0] * 4, [-_p * 20.6] * 2 + [-_p * 12194] * 2 + [-_p * 107.7, -_p * 737.9], (_p * 12194) ** 2, R)
AW = zpk2sos(_z, _pp, _k); _s = np.sin(_p * 1000 * np.arange(R) / R); _ref = np.sqrt(np.mean(sosfilt(AW, _s)[R // 4:] ** 2)) / np.sqrt(.5)


def level(x, win=.1):
    """Niveau A le plus fort sur un dixième de seconde, en dB."""
    m = x.mean(1) if x.ndim > 1 else x; y = np.pad((sosfilt(AW, m) / _ref) ** 2, (0, int(win * R))); c = np.concatenate([[0], np.cumsum(y)]); n = int(win * R); return 10 * np.log10(((c[n:] - c[:-n]) / n).max() + 1e-12)


def save(name, m, target, q=3, top=11000, peak=.80, ends=(.002, .04), loop=False, hz=R):
    """Dernière étape commune : aigu adouci, niveau visé, crêtes arrondies puis bornées."""
    y = m.y if isinstance(m, Mix) else m[:, None] if m.ndim == 1 else m
    if not loop: y = fade(lp(hp(y, 45), top), *ends)
    y = y * 10 ** ((target - level(y)) / 20); over = 20 * np.log10(np.abs(y).max() / peak)
    if over > 1.5: y = y * 10 ** ((1.5 - over) / 20)                      # jamais plus d'un décibel et demi de crêtes arrondies : un son grave reste rond, on le fait plutôt moins fort
    k = .6 * peak; a = np.abs(y); y = np.where(a > k, np.sign(y) * (k + (peak - k) * np.tanh((a - k) / (peak - k))), y)
    path = os.path.join(OUT, f"sfx_jp_{name}.ogg")
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "f32le", "-ar", str(R), "-ac", str(y.shape[1]), "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-ar", str(hz), "-c:a", "libvorbis", "-q:a", str(q), path], input=y.astype("<f4").tobytes(), check=True)
    print(f"{name:10s} {len(y) / R:5.2f} s  {level(y):6.1f} dBA  peak {np.abs(y).max():.2f}  {os.path.getsize(path) / 1024:5.1f} KB", flush=True)


def play(table, kind, midi, seconds, cents=0.0, db=0.0, attack=.004, release=.25, dark=6000):
    """Joue [midi] avec la prise la plus proche, transposée."""
    root = min(table, key=lambda k: abs(k - midi)); x = tune(vs(kind, table[root])[:int((seconds + .3) * R * 2.2)], midi - root + cents / 100)[:int(seconds * R)]
    return fade(lp(unit(x), min(dark, 18000)), attack, min(release, seconds * .8)) * 10 ** (db / 20)


def harp(n, s=1.6, db=0., dark=5200): return play(HARP, "harp", n, s, 8, db, .001, s * .6, dark)
def pizz(n, s=1.0, db=0., dark=3600): return play(PIZZ, "pizz", n, s, 0, db, .001, s * .6, dark)
def bow(table, kind, n, s, db=0., rise=.35, fall=.6, dark=4200): return play(table, kind, n, s, 0, db, rise, fall, dark)


# mi bémol 4 = 63 ; gamme du jeu : mi b, fa, sol, si b, do
EB3, F3, G3, BB3, C4, EB4, F4, G4, BB4, C5, EB5, F5, G5, BB5, C6, EB6 = 51, 53, 55, 58, 60, 63, 65, 67, 70, 72, 75, 77, 79, 82, 84, 87


# ------------------------------------------------------------------ le saut
def onset(x, before=.004, th=.25):
    i = np.argmax(np.abs(x) > th * np.max(np.abs(x))); return x[max(0, i - int(before * R)):]


def feet(k):
    """Deux pieds mouillés qui se posent l'un après l'autre, tout doux."""
    a = [("steps_out", .18, .42), ("steps_in", .77, 1.0), ("splat", .06, .26), ("steps_out", 1.88, 2.12), ("steps_in", 1.93, 2.15), ("steps_out", 3.42, 3.66)]
    m = Mix(.30)
    for j, at, db in ((0, 0., 0.), (1 + k % 2, .021 + .003 * (k % 4), -4.)):
        s = a[(k + j) % 6]; x = unit(onset(fs(*s)), .01); x = tune(x, [0, 2, -2, 1, -1, 3][(k + j) % 6]); x = shape(x, [(0, 1), (.03, .7), (.12, .12), (.2, 0)]); m.put(lp(hp(x, 380), 4200), at, db)
    return m.y[:, 0]


def cushion(k, s=.42):
    """Un coussin moelleux : l'attaque adoucie, du corps entre 100 et 250 Hz."""
    x = onset(fs(f"pillow{k % 6 + 1}"), .008, .3)[:int(s * R)]; x = np.pad(x, (0, max(0, int(s * R) - len(x)))); x = tune(x, [0, 0, -1, 1, 2, 1][k % 6]); return fade(bell(bell(lp(hp(x, 75), 3600), 165, 3, .8), 900, 5, .7), .007, .16)


def lands():
    for k in range(6):
        m = Mix(.42); m.put(unit(cushion(k)), 0, 0)
        d = tune(vs("drum", "rr1" if k % 2 else "rr2"), 12 + [0, 1, 0, 2, 1, 2][k])[:int(.26 * R)]      # la peau grave d'un tambour, montée d'une octave : le poids que les petits haut-parleurs rendent
        m.put(fade(lp(unit(d), 700), .003, .18), .002, -6); m.put(feet(k), .001, -11)
        puff = lp(hp(unit(tune(fs("slow_swish", .5 + .12 * k, .95 + .12 * k), -2 + k % 3)), 220), 1700); m.put(shape(puff, [(0, 0), (.05, 1), (.14, .6), (.34, 0)]), .006, -9)      # l'air chassé du coussin
        if k in (1, 4): m.put(lp(unit(fs("drop", .085, .2), .01), 3000), .05, -17)
        save(f"land_{k + 1}", m, -25, q=2, top=7000)


def pushes():
    """L'élan : l'élastique se détend (45 ms après la pose, le temps que la grenouille se tasse) et l'air s'ouvre."""
    for k, n in enumerate((EB3, G3, F3, BB3 - 0, EB3, G3)):
        m = Mix(.52); e = fs("elastic", 0, .5); e = bend(tune(e, n - 48), [-5, 0, 1.5, 2.5, 3]); e = lp(hp(unit(e), 110), [1500, 1300, 1700, 1200, 1800, 1400][k])
        m.put(shape(e, [(0, 0), (.012, 1), (.07, .62), (.20, .16), (.34, 0)]), .045, -1.5)
        w = fs(*[("swish", 0, .45), ("slow_swish", .55, 1.05), ("cloth", .12, .55), ("slow_swish", .85, 1.35), ("swish", .02, .45), ("slow_swish", .35, .85)][k])
        w = lp(hp(unit(w), 260), 3400); m.put(shape(w, [(0, 0), (.06, .5), (.13, 1), (.24, .45), (.40, 0)]), .05, [-7, -8, -7, -9, -8, -8][k])
        save(f"push_{k + 1}", m, -22, q=2, top=6500)


# ------------------------------------------------------------------ les récompenses, sur la gamme de la musique
def notes():
    """Violoncelles pincés et harpe à l'unisson : une matière chaude, qui monte avec la série."""
    for k, n in enumerate((EB4, G4, C5, F5, BB5)):
        m = Mix(1.35); m.put(pizz(n - 12, 1.1, dark=3000), 0, -1); m.put(harp(n, 1.3, dark=4600), .004, -1.5); m.put(harp(n - 12, 1.2, dark=2600), .002, -9); save(f"note_{k + 1}", m.air(.7, .14, 3600), -20, top=7500, ends=(.001, .35))


def chord(m, kinds, at, s, db, rise=.35, fall=.7):
    for table, kind, n, g, pan in kinds: m.put(bow(table, kind, n, s, 0, rise, fall), at, db + g, pan)


def glows():
    """Une belle série : les cordes s'ouvrent sous une petite volée de harpe."""
    for k, (st, hp_) in enumerate((((EB3, BB3, EB4, G4), (G4, BB4, EB5)), ((G3, BB3, EB4, BB4), (BB4, EB5, G5)), ((BB3, EB4, G4, C5), (C5, EB5, G5, C6)))):
        m = Mix(2.1, True); chord(m, [(CELLI, "celli", st[0], 0, -.3), (VIOLE, "viole", st[1], -1, .3), (VIOLE, "viole", st[2], -2, .1), (VIOLIN, "violin", st[3], -4, -.2)], 0, 1.9, -5, .16, 1.1)
        for i, n in enumerate(hp_): m.put(harp(n, 1.5), .02 + .085 * i, -1.5 - .5 * i, -.4 + .35 * i)
        save(f"glow_{k + 1}", m.air(1.0, .2, 4200), -17, top=8500, ends=(.002, .5))


def stars():
    """Cinq étoiles, cinq degrés : la langue claque (fichiers lick), puis l'étoile chante, chaque fois un peu plus riche."""
    for k, seq in enumerate(((BB4, EB5), (C5, F5), (EB5, G5), (F5, BB5), (EB5, G5, BB5, EB6))):
        m = Mix(1.5 if k < 4 else 1.9, True); ch = hp(vs("chimes", "slowAsc1"), 2500); c0 = 3.2 + .55 * k
        for i, n in enumerate(seq): m.put(harp(n, 1.4, dark=6500), .085 + .07 * i, -1 * i, -.25 + .3 * i); m.put(pizz(n - 12, .8), .085 + .07 * i, -9, 0)
        m.put(shape(lp(unit(ch[int(c0 * R):int((c0 + .9) * R)]), 7000), [(0, 0), (.08, 1), (.35, .5), (.9, 0)]), .10, -17 + k, .3)
        save(f"star_{k + 1}", m.air(.9, .18, 5000), -17, top=8500, ends=(.002, .45))
    for k, (a, b, s) in enumerate((("slurp", .045, 0), ("slurp", .06, -3), ("slurp", .05, 3))):
        m = Mix(.22); x = tune(fs(a, b, .2), s); m.put(shape(lp(hp(unit(x), 250), 3600), [(0, 0), (.02, .7), (.08, 1), (.13, 0)]), 0, -5); m.put(lp(unit(onset(tune(fs("tongue", .06, .2), s - 4)), .01), 3000), .085, -5); save(f"lick_{k + 1}", m, -24, q=2, top=6000)


# ------------------------------------------------------------------ la grenouille, de vraies rainettes
def frogs():
    small = [(.33, .66), (1.42, 1.72), (2.28, 2.60), (2.78, 3.02)]
    for k, (src, a, b, st, db) in enumerate([("frog_small", *small[0], -3, [0, 0]), ("frog_small", *small[2], -4, [0, 1]), ("frog_ribbit", .09, .50, 1, [0, 0]), ("frog_deep", .12, .50, 4, [0, 2]), ("frog_small", *small[3], 1, [-2, 3]), ("frog_small", *small[1], 0, [2, -4])]):
        x = bend(tune(fs(src, a, b), st), db); m = Mix(len(x) / R + .12); m.put(bell(lp(hp(unit(x), 170), 4600), 3000, -4, .8)); save(f"frog_{k + 1}", m.air(.25, .10, 3500), -21, q=3, top=6500, ends=(.006, .05))
    # 1-2 contente, 3-4 « croâ » grave, 5 surprise (monte), 6 ouf (descend)


# ------------------------------------------------------------------ les grands moments
def spring():
    """Le nuage-ressort : le coussin s'enfonce, la grande bande élastique lâche, l'air file et la harpe grimpe avec elle."""
    for k in (0, 1):
        m = Mix(1.7, True); m.put(unit(cushion(3 + 2 * k)), 0, -1); b = bend(tune(fs("gymband", 0, .9), 10 + 2 * k), [-6, -1, 2, 5, 8, 10]); m.put(shape(lp(hp(unit(b), 95), 1500), [(0, .4), (.03, 1), (.3, .6), (.6, 0)]), .03, -1)
        t = fs("trampoline", *((1.05, 1.6) if k == 0 else (3.0, 3.55))); m.put(lp(hp(unit(onset(t)), 200), 3000), .02, -11, .2)
        w = bend(fs("slow_swish", .2, 1.7), [0, 5, 10, 12]); m.put(shape(lp(hp(unit(w), 300), 3800), [(0, 0), (.22, 1), (.5, .5), (.9, 0)]), .06, -7, -.2)
        for i, n in enumerate((EB4, G4, BB4, C5, EB5) if k == 0 else (F4, BB4, C5, EB5, F5)): m.put(harp(n, 1.2), .10 + .055 * i, -5.5 + .7 * i, -.5 + .22 * i)
        save(f"spring_{k + 1}", m.air(.7, .14), -16, top=8000, ends=(.002, .4))


def loopable(x, s, cross):
    """Boucle sans couture : la fin se fond dans le début."""
    n, c = int(s * R), int(cross * R); y = x[:n].copy(); t = np.linspace(0, np.pi / 2, c); y[:c] = x[:c] * np.sin(t) + x[n:n + c] * np.cos(t); return y


def steady(x, win=.35):
    """Gomme les à-coups lents d'une prise qu'on va mettre en boucle."""
    n = int(win * R); e = np.sqrt(np.maximum(fftconvolve(np.pad(x ** 2, n, "reflect"), np.hanning(n) / np.hanning(n).sum(), "same")[n:-n], 0)); return x / (e + .15 * e.max())


def rocket():
    m = Mix(1.7, True); m.put(unit(cushion(4)), 0, -3); m.put(fade(lp(unit(tune(vs("drum", "rr1"), 9)[:int(.5 * R)]), 500), .003, .35), .01, -6)
    m.put(shape(lp(hp(unit(tune(fs("fire", 0, 1.8), 7)), 140), 3600), [(0, .5), (.12, 1), (.6, .5), (1.4, 0)]), 0, 0); m.put(shape(lp(hp(unit(fs("burner", 15.4, 17.1)), 90), 3600), [(0, 0), (.05, 1), (.5, .6), (1.6, 0)]), .02, -2, .15)
    for i, n in enumerate((EB3, BB3, EB4, G4)): m.put(pizz(n, .9), .03 + .03 * i, -7, -.3 + .2 * i)
    save("blast", m.air(.6, .12, 2800), -16, top=7000, ends=(.002, .45))
    x = lp(hp(steady(fs("burner", 1.5, 8.0)), 85), 3200); y = lp(hp(steady(tune(fs("breeze", 2, 14), 5)[:len(x)]), 300), 3500); save("rush", loopable(unit(x) + .5 * unit(y), 3.6, .7), -20, q=2, loop=True, hz=32000)
    m = Mix(1.5, True); m.put(shape(lp(hp(unit(tune(fs("burner", 17.0, 19.0), 2)), 90), 2400), [(0, .8), (.1, 1), (.5, .3), (1.3, 0)]), 0, -2); m.put(lp(unit(fs("unfurl", 1.2, 2.2)), 2600), .04, -6, -.2); [m.put(harp(n, 1.2), .08 + .07 * i, -7, .3 - .2 * i) for i, n in enumerate((BB5, G5, EB5))]; save("spent", m.air(.6, .14), -20, top=7000, ends=(.004, .4))
    for k in (0, 1): m = Mix(.42); w = tune(fs("cloth", .13, .42) if k == 0 else fs("swish", 0, .4), 3 - 5 * k); m.put(shape(lp(hp(unit(w), 160), 3000), [(0, 0), (.05, 1), (.3, 0)]), 0, 0); m.put(unit(cushion(1 + k, .25)), .02, -8); save(f"puff_{k + 1}", m, -23, q=2, top=6000)


def clouds():
    m = Mix(.95); f = fs("fizz", 1.2, 2.3); m.put(shape(lp(hp(unit(f), 500), 4800), [(0, 0), (.05, 1), (.3, .5), (.9, 0)]), 0, -3); m.put(shape(bend(lp(hp(unit(fs("slow_swish", .5, 1.5)), 200), 2200), [0, -3, -8]), [(0, 0), (.12, 1), (.6, 0)]), .02, -1); save("melt", m, -24, q=2, top=6500, ends=(.004, .25))
    m = Mix(.95); w = bend(fs("slow_swish", .3, 1.3), [-2, 2, -1]); m.put(shape(lp(hp(unit(w), 180), 2400), [(0, 0), (.25, 1), (.8, 0)]), 0, 0); m.put(shape(unit(fs("creak", .75, 1.6)), [(0, 0), (.1, 1), (.6, 0)]), .05, -16); save("drift", m, -25, q=2, top=5000, ends=(.01, .3))


def station():
    m = Mix(3.0, True); chord(m, [(CELLI, "celli", EB3, 0, -.4), (CELLI, "celli", BB3, -1, -.2), (VIOLE, "viole", G4, -1, .3), (VIOLIN, "violin", BB4, -3, .1), (VIOLIN, "violin", EB5, -6, -.1), (HORN, "horn", EB3 + 0, -4, .2)], .05, 2.8, -5, .22, 1.5)
    for i, n in enumerate((EB4, G4, BB4, C5, EB5, G5, BB5)): m.put(harp(n, 1.8), .04 + .065 * i, -3 + .2 * i, -.6 + .2 * i)
    c = hp(vs("chimes", "slowAsc1")[int(4.0 * R):int(6.4 * R)], 2500); m.put(shape(lp(unit(c), 7000), [(0, 0), (.5, 1), (1.2, .6), (2.3, 0)]), .35, -20, .4); m.put(pizz(EB3 - 0, 1.2), .04, -4); save("station", m.air(1.2, .22, 4600), -15, top=8500, ends=(.002, .9))


def fall():
    x = unit(fs("falling", .45, 4.6)); g = fs("gust", 2.6, 4.9); m = Mix(2.0); m.put(shape(lp(hp(bend(x, [6, 4, 1, -3]), 170), 2400), [(0, 0), (.35, .8), (1.0, 1), (1.9, .4), (2, 0)]), 0, 0); m.put(shape(lp(hp(unit(bend(g, [3, 0, -4])), 250), 2800), [(0, 0), (.5, .8), (1.1, 1), (1.9, 0)]), 0, -3); m.put(shape(unit(lp(fs("cloth", .1, .7), 2500)), [(0, 1), (.6, 0)]), .25, -11); save("fall", m, -21, q=2, top=5500, ends=(.05, .3))


def caught():
    """La montgolfière : la toile la reçoit, l'osier craque, le brûleur souffle deux fois ; et les cordes se détendent (la bémol, puis mi bémol)."""
    m = Mix(3.0, True); m.put(unit(cushion(3, .5)), 0, -2); m.put(lp(unit(fs("unfurl", 1.2, 2.0)), 2400), .0, -5, -.2); m.put(lp(hp(unit(fs("creak", 2.8, 4.1)), 200), 3000), .12, -11, .3)
    for a, b, at, g in ((13.35, 14.0, .22, -4), (14.2, 14.75, .95, -7)): x = lp(hp(unit(fs("burner", a, b)), 90), 2600); m.put(fade(x, .06, .3), at, g, .1)
    chord(m, [(CELLI, "celli", 56, 0, -.3), (VIOLE, "viole", 60, -1, .2), (VIOLE, "viole", EB4, -2, .3)], .10, 1.0, -5, .15, .45); chord(m, [(CELLI, "celli", EB3, 0, -.3), (VIOLE, "viole", BB3, -1, .2), (VIOLE, "viole", EB4, -1, .3), (VIOLIN, "violin", G4, -3, 0)], .80, 2.1, -4, .25, 1.4)
    for i, n in enumerate((BB3, EB4, G4, BB4)): m.put(harp(n, 1.8), .92 + .11 * i, -5, -.4 + .25 * i)
    save("caught", m.air(1.0, .18, 3800), -17, top=7500, ends=(.002, .8))


def moon():
    """La lune : tout s'arrête, le verre chante, les cordes montent très doucement, la harpe et une flûte."""
    L = 6.6; m = Mix(L, True)
    m.put(fade(lp(unit(tune(vs("glass", "1_Ds4_Slow_1"), -.27)[:int(6 * R)]), 5000), .6, 2.2), .1, -13, -.4); m.put(fade(lp(unit(tune(vs("glass", "4_D5_Slow_2"), -4.05)[:int(6 * R)]), 5000), 1.0, 2.2), .5, -14, .4)
    chord(m, [(CELLI, "celli", EB3, 0, -.4), (CELLI, "celli", BB3, -2, -.2)], .15, 5.6, -7, .9, 2.6); chord(m, [(VIOLE, "viole", G4, -1, .3), (VIOLIN, "violin", BB4, -3, .1)], .9, 5.0, -7, 1.0, 2.6); chord(m, [(VIOLIN, "violin", EB5, -3, -.2), (VIOLIN, "violin", G5, -6, .2)], 1.8, 4.4, -7, 1.0, 2.6)
    for i, n in enumerate((EB3, BB3, EB4, G4, BB4, EB5, G5, BB5, EB6)): m.put(harp(n, 2.6), .10 + .17 * i, -2.5 - .25 * i, -.6 + .15 * i)
    for n, at, s in ((BB4, 1.75, .75), (EB5, 2.40, .75), (G5, 3.05, 2.6)): m.put(play(FLUTE, "flute", n, s, 0, 0, .09, .35 if s < 1 else 1.7, 3800), at, -5.5, .1)
    c = hp(vs("chimes", "random"), 2500)[int(3 * R):int(8 * R)]; m.put(shape(lp(unit(c), 6500), [(0, 0), (2, 1), (4.8, 0)]), 1.2, -23, .5); save("moon", m.air(1.8, .28, 4800), -15, top=8500, ends=(.01, 1.6))


def ends_():
    m = Mix(2.8, True); m.put(lp(unit(onset(fs("canopy", .3, .6))), 2600), 0, -3); m.put(lp(unit(onset(fs("unfurl", 1.2, 2.2))), 2200), .05, -5, -.2)      # le parachute s'ouvre, puis une descente tranquille qui se pose
    for i, n in enumerate((BB4, G4, F4, EB4)): m.put(harp(n, 1.7), .35 + .24 * i, -2, .4 - .25 * i)
    chord(m, [(CELLI, "celli", EB3, 0, -.3), (VIOLE, "viole", BB3, -1, .3), (VIOLE, "viole", G4, -4, 0)], .95, 1.8, -5, .3, 1.2); save("chute", m.air(1.0, .18), -18, top=7500, ends=(.002, .7))
    m = Mix(3.4, True)                                                                                                             # nouveau record : le cor s'élance, l'orchestre répond
    for n, at, s in ((BB3, .0, .28), (EB4, .24, .28), (G4, .48, 1.9)): m.put(play(HORN, "horn", n, s, 0, 0, .025, .12 if s < 1 else 1.0, 3400), at, -2, -.1)
    chord(m, [(CELLI, "celli", EB3, 0, -.4), (CELLI, "celli", BB3, -1, -.2), (VIOLE, "viole", EB4, -2, .3), (VIOLIN, "violin", BB4, -2, .1), (VIOLIN, "violin", EB5, -4, -.1)], .46, 2.8, -4, .10, 1.6)
    for i, n in enumerate((EB4, G4, BB4, EB5, G5, BB5, EB6)): m.put(harp(n, 1.8), .50 + .055 * i, -3, -.6 + .2 * i)
    for n, at in ((BB3 - 12 + 0, .0), (EB3, .24), (EB3, .48)): m.put(pizz(max(n, 48), 1.0), at, -5)
    save("record", m.air(1.3, .2, 4600), -15, top=8500, ends=(.002, 1.0))


def airs():
    b = lp(hp(fs("birds", 14, 25.5), 1200), 6500); w = lp(hp(steady(fs("breeze", 14, 25.5), 1.2), 180), 1600); save("meadow", loopable(unit(b, .4) * .8 + unit(w, .4) * .55, 9.5, 1.5), -26, q=1, loop=True, hz=32000)
    x = steady(fs("breeze", 24, 36), 1.2); save("wind", loopable(lp(hp(unit(x, .4), 150), 2200), 9.0, 1.8), -24, q=1, loop=True, hz=32000)
    m = np.zeros(int(11 * R))      # près des étoiles : verre frotté et vibraphone à l'archet, à peine
    for (kind, tag, st), at, g in ((("glass", "1_Ds4_Slow_1", -.27), 0, 1.), (("bowed", "D4", 1.0), 1.5, .7), (("glass", "4_D5_Slow_2", -4.05), 3.5, .8), (("bowed", "A4", 1.0), 5.0, .4), (("glass", "1_Ds4_Slow_1", -.27), 6.5, .9)):
        y = tune(vs(kind, tag), st)[:int(4.4 * R)]; y = fade(unit(lp(y, 4000), .3), 1.5, 2.0); i = int(at * R); n = min(len(y), len(m) - i); m[i:i + n] += y[:n] * g
    c = lp(hp(vs("chimes", "random"), 2500), 6000)[int(3 * R):int(14 * R)]; m += .12 * unit(c, .4)[:len(m)] * np.interp(np.arange(len(m)) / R, [0, 3, 6, 11], [.4, 1, .3, .4]); m = hp(m, 200); save("shimmer", loopable(m, 9.0, 1.9), -26, q=1, loop=True, hz=32000)


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for job in (lands, pushes, notes, glows, stars, frogs, spring, rocket, clouds, station, fall, caught, moon, ends_, airs):
        if not ONLY or job.__name__.strip("_") in ONLY: job()
    print("total", sum(os.path.getsize(os.path.join(OUT, f)) for f in os.listdir(OUT) if f.startswith("sfx_jp_")) // 1024, "KB")
