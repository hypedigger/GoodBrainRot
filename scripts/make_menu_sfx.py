# -*- coding: utf-8 -*-
"""
GoodBrainRot — fabrique les sons des petits objets qui flottent dans les menus (voir audio/MenuSfx.kt) :
  app/src/main/res/raw/sfx_mn_<thème>_<n>.ogg

Une palette par thème de menu, accordée à ses objets :
  accueil (ballons)  : pop de bouche + souffle d'air          — Freesound CC0 (Reitanna, fleurescence)
  musique (notes)    : vibraphone doux, pentatonique de do    — VCSL CC0
  reconnais (papillons) : trille de clochettes + ailes        — VCSL CC0 (Bell Tree) + bruit filtré maison
  devine (cubes)     : toc de wood-block + note de xylophone  — VCSL CC0
  écoute (oiseaux)   : gazouillis                             — Freesound CC0 (LilMati, ReadeOnly)
  jeux (étoiles)     : scintillement « 8 bits » adouci        — synthèse maison
  créer (crayons)    : « bloup » de goutte de peinture        — Kenney Interface Sounds CC0
et, pour chaque thème, l'explosion d'un objet tapé 20 fois (sfx_mn_boom_<thème>.ogg) : « pouf » grave synthétisé +
canon à confettis (Freesound CC0, Breviceps) + la signature du thème (arpège de vibraphone, cascade de clochettes,
dégringolade de cubes, nuée de gazouillis, arpège 8 bits, pluie de gouttes, paillettes de glockenspiel VCSL).
Le détail son par son est dans CREDITS-ASSETS.md (section « Menu floating objects »).

Traitement : coupe au début de l'attaque, fondus, petite réverbération synthétique (IR maison), passe-haut 70 Hz,
volume égalisé sur la sonie K-pondérée maximale en fenêtre de 100 ms (plus juste que la « momentanée » pour des
sons brefs), limiteur à -1,5 dBFS, OGG Vorbis mono 44,1 kHz.

Prérequis : Python 3 + numpy, scipy ; ffmpeg dans le PATH.
Kenney Interface Sounds (kenney.nl/assets/interface-sounds, CC0) n'a pas d'URL de téléchargement stable :
copier drop_002.ogg, drop_003.ogg et drop_004.ogg du pack dans .tmp/menu_sfx_src/ avant de lancer.
Usage : python scripts/make_menu_sfx.py
"""
import os, sys, subprocess, urllib.request, urllib.parse
import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, sosfilt, resample, fftconvolve, lfilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, ".tmp", "menu_sfx_src")
OUT = os.path.join(ROOT, ".tmp", "menu_sfx_render")
RAW = os.path.join(ROOT, "app", "src", "main", "res", "raw")
SR = 48000
RNG = np.random.default_rng(7)
UA = {"User-Agent": "Mozilla/5.0 (GoodBrainRot sound builder)"}
os.makedirs(SRC, exist_ok=True); os.makedirs(OUT, exist_ok=True)

# ---------------------------------------------------------------------------------------------
# Sources (toutes CC0)
# ---------------------------------------------------------------------------------------------
VCSL = "https://raw.githubusercontent.com/sgossner/VCSL/master/"
VCSL_FILES = [
    "Idiophones/Struck Idiophones/Vibraphone/Soft Mallets/Vibes_soft_{}_v2_rr1_Main.wav".format(n) for n in ("D4", "F4", "A4", "C5", "E5")
] + [
    "Idiophones/Struck Idiophones/Bell Tree/Individual/BellTree_Hit_{}_rr1_Mid.wav".format(n) for n in ("C5", "D5", "E5", "F#5", "G#5", "A#5")
] + [
    "Idiophones/Struck Idiophones/Woodblock/wood_click_pp_rr{}.wav".format(r) for r in (1, 2, 3)
] + [
    "Idiophones/Struck Idiophones/Xylophone/Soft Mallets/Xylo_Soft_{}_pp_01_far.wav".format(n) for n in ("G4", "C5", "G5", "C6")
] + [
    "Idiophones/Struck Idiophones/Glockenspiel/glock_soft_{}.wav".format(n) for n in ("C6_01", "G5_01", "C7_03", "G6_01")
]
# Freesound : aperçus HQ de sons CC0 (licence vérifiée sur la page de chaque son)
FREESOUND = {
    "pop_323741": "https://cdn.freesound.org/previews/323/323741_950925-hq.mp3",     # Reitanna — mouth pop.wav
    "pop_323743": "https://cdn.freesound.org/previews/323/323743_950925-hq.mp3",     # Reitanna — mouth pop5.wav
    "pop_323742": "https://cdn.freesound.org/previews/323/323742_950925-hq.mp3",     # Reitanna — mouth pop6.wav
    "pop_573153": "https://cdn.freesound.org/previews/573/573153_12947664-hq.mp3",   # fleurescence — Mouth pop
    "bird_714572": "https://cdn.freesound.org/previews/714/714572_6142149-hq.mp3",   # LilMati — Super Cute Bird Tweets
    "bird_85402": "https://cdn.freesound.org/previews/85/85402_545448-hq.mp3",       # ReadeOnly — CanaryArtie-2.wav
    "pop_458398": "https://cdn.freesound.org/previews/458/458398_9159316-hq.mp3",    # Breviceps — Balloon Pop / Confetti Cannon
}
KENNEY = ["drop_002.ogg", "drop_003.ogg", "drop_004.ogg"]

def fetch():
    for p in VCSL_FILES:
        f = os.path.join(SRC, p.split("/")[-1])
        if not os.path.exists(f):
            print("VCSL", p.split("/")[-1]); urllib.request.urlretrieve(VCSL + urllib.parse.quote(p), f)
    for k, u in FREESOUND.items():
        f = os.path.join(SRC, k + ".mp3")
        if not os.path.exists(f):
            print("Freesound", k)
            with urllib.request.urlopen(urllib.request.Request(u, headers=UA)) as r, open(f, "wb") as o: o.write(r.read())
    miss = [k for k in KENNEY if not os.path.exists(os.path.join(SRC, k))]
    if miss: sys.exit("Kenney Interface Sounds manquant dans .tmp/menu_sfx_src/ : " + ", ".join(miss))
fetch()
V = F = K = SRC + os.sep

# ---------------------------------------------------------------------------------------------
# Sonie (ITU-R BS.1770, filtre K à 48 kHz)
# ---------------------------------------------------------------------------------------------
def kweight(x):
    b1 = [1.53512485958697, -2.69169618940638, 1.19839281085285]; a1 = [1, -1.69065929318241, 0.73248077421585]
    b2 = [1.0, -2.0, 1.0]; a2 = [1, -1.99004745483398, 0.99007225036621]
    return lfilter(b2, a2, lfilter(b1, a1, x))

def max_short(x, win=0.1):
    """Sonie K-pondérée maximale sur fenêtre glissante de 100 ms (LUFS)."""
    y = kweight(np.concatenate([x, np.zeros(int(win * SR))]))
    w = int(win * SR); hop = int(0.005 * SR)
    c = np.concatenate([[0], np.cumsum(y ** 2)])
    return -0.691 + 10 * np.log10(max((c[i + w] - c[i]) / w for i in range(0, max(1, len(y) - w), hop)) + 1e-12)

def load(f, a=0.0, b=None):
    tmp = os.path.join(OUT, os.path.basename(f) + ".48k.wav")
    if not os.path.exists(tmp):
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", f, "-ac", "1", "-ar", str(SR), "-c:a", "pcm_f32le", tmp], check=True)
    x = wavfile.read(tmp)[1].astype(np.float64)
    x = x[int(a * SR):(int(b * SR) if b else None)]
    return x / (np.abs(x).max() + 1e-12)

def filt(x, f, kind, order=2):
    return sosfilt(butter(order, f, kind, fs=SR, output="sos"), x)

def start(x, rel_db=-40):
    """Coupe le silence de tête (garde 3 ms avant l'attaque)."""
    thr = np.abs(x).max() * 10 ** (rel_db / 20)
    i = int(np.argmax(np.abs(x) > thr))
    return x[max(0, i - int(0.003 * SR)):]

def shape(x, dur, fin=0.002, fout=None, curve=2.0):
    """Coupe à [dur] s, fondu d'entrée bref et fondu de sortie en courbe (pas de clic)."""
    x = x[:int(dur * SR)].copy()
    n1 = max(1, int(fin * SR)); x[:n1] *= np.linspace(0, 1, n1)
    n2 = int((fout if fout else dur * 0.45) * SR); n2 = min(n2, len(x))
    x[-n2:] *= np.linspace(1, 0, n2) ** curve
    return x

def semis(x, s):
    """Transpose de [s] demi-tons (rééchantillonnage : hauteur et durée, comme un vrai instrument accordé)."""
    if s == 0: return x
    r = 2 ** (s / 12)
    return resample(x, max(8, int(len(x) / r)))

def mix(parts, total=None):
    """parts = [(signal, t_sec, gain)]"""
    n = max(int(t * SR) + len(s) for s, t, g in parts)
    if total: n = max(n, int(total * SR))
    y = np.zeros(n)
    for s, t, g in parts:
        i = int(t * SR); y[i:i + len(s)] += s * g
    return y

_IR = None
def reverb(x, wet=0.18, tail=0.6):
    """Petite salle douce : IR de bruit à décroissance exponentielle, filtrée (aucune source externe)."""
    global _IR
    if _IR is None:
        n = int(tail * SR); t = np.arange(n) / SR
        ir = RNG.standard_normal(n) * np.exp(-t / 0.13)
        ir = filt(filt(ir, 5500, "low"), 300, "high")
        ir[:int(0.012 * SR)] = 0      # pré-délai
        _IR = ir / np.sqrt(np.sum(ir ** 2))
    y = fftconvolve(np.concatenate([x, np.zeros(len(_IR))]), _IR)[:len(x) + len(_IR)]
    dry = np.concatenate([x, np.zeros(len(_IR))])
    out = dry + wet * y * (np.abs(dry).max() / (np.abs(y).max() + 1e-12))
    # coupe la queue inaudible
    env = np.abs(out); thr = env.max() * 10 ** (-44 / 20)
    last = len(out) - int(np.argmax(env[::-1] > thr))
    return shape(out[:last + int(0.02 * SR)], (last + int(0.02 * SR)) / SR, fout=min(0.15, last / SR * 0.4))

def noise(dur, lo, hi):
    return filt(filt(RNG.standard_normal(int(dur * SR)), hi, "low", 4), lo, "high", 2)

def env_exp(n, tau):
    return np.exp(-np.arange(n) / SR / tau)

def export(x, name, target):
    x = x - np.mean(x)
    x = filt(x, 70, "high")                       # rien sous 70 Hz : inaudible sur téléphone, mange la marge
    x = x * 10 ** ((target - max_short(x)) / 20)
    tmp = os.path.join(OUT, "_pre.wav"); wavfile.write(tmp, SR, x.astype(np.float32))
    dst = os.path.join(RAW, "sfx_" + name + ".ogg")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", tmp, "-af", "alimiter=limit=0.84:attack=1:release=40:level=disabled",
                    "-ar", "44100", "-ac", "1", "-c:a", "libvorbis", "-q:a", "4", dst], check=True)
    print(f"{os.path.basename(dst):28s} {len(x)/SR:5.2f} s", flush=True)

TAP = -19.0      # cible de sonie (max momentanée, LUFS) des tapes : douces, sous les sons de jeu
BOOM = -13.0     # explosion : plus présente, mais pas agressive
sounds = {}

# ---------------------------------------------------------------- ACCUEIL : ballons (pop caoutchouc + souffle d'air)
def air(dur=0.07, gain=1.0):
    n = noise(dur, 900, 4200); return n * env_exp(len(n), dur / 4) * gain
pops = [("pop_323741", 0.0, None), ("pop_323743", 0.0, None), ("pop_323742", 0.0, None), ("pop_573153", 0.0, 0.2)]
home = []
for i, (p, a, b) in enumerate(pops):
    x = start(load(F + p + ".mp3", a, b), -30)
    x = filt(x, 6500, "low") ; x = filt(x, 180, "high")
    x = shape(x, min(0.16, len(x) / SR), fout=0.06)
    y = mix([(x, 0.0, 1.0), (air(), 0.006, 0.10)])
    home.append(reverb(y, 0.10))
for i, y in enumerate(home): sounds[f"mn_home_{i+1}"] = (y, TAP)

# ---------------------------------------------------------------- MUSIQUE : vibraphone doux, gamme pentatonique de do
# 7 notes : ré4 mi4 sol4 la4 do5 ré5 mi5 (mi4, sol4, ré5 = notes voisines transposées d'un ton)
vib = lambda n: start(load(V + f"Vibes_soft_{n}_v2_rr1_Main.wav"), -40)[:int(1.2 * SR)]
notes = [("D4", 0), ("D4", 2), ("F4", 2), ("A4", 0), ("C5", 0), ("C5", 2), ("E5", 0)]
music = []
for n, s in notes:
    x = shape(semis(vib(n), s), 0.75, fout=0.5, curve=1.6)
    music.append(reverb(x, 0.16))
for i, y in enumerate(music): sounds[f"mn_music_{i+1}"] = (y, TAP)

# ---------------------------------------------------------------- RECONNAIS : papillons (trille de clochettes + battement d'ailes)
bells = {n: start(load(V + f"BellTree_Hit_{n}_rr1_Mid.wav"), -40) for n in ["C5", "D5", "E5", "F#5", "G#5", "A#5"]}
order = ["C5", "D5", "E5", "F#5", "G#5", "A#5"]
def flutter(dur=0.16, rate=24.0):
    n = noise(dur, 1500, 6000); t = np.arange(len(n)) / SR
    am = (0.5 + 0.5 * np.sin(2 * np.pi * rate * t)) ** 3
    return n * am * np.sin(np.pi * t / dur) ** 1.5
figs = [["C5", "E5", "G#5"], ["D5", "F#5", "A#5"], ["E5", "G#5", "A#5"], ["C5", "D5", "F#5"]]
recog = []
for k, f in enumerate(figs):
    parts = [(flutter(), 0.0, 0.10)]
    for j, n in enumerate(f):
        parts.append((shape(bells[n], 0.5, fout=0.35), 0.03 + j * 0.055, 1.0 - 0.2 * j))
    recog.append(reverb(filt(mix(parts), 9000, "low", 2), 0.22))
for i, y in enumerate(recog): sounds[f"mn_recog_{i+1}"] = (y, TAP)

# ---------------------------------------------------------------- DEVINE : cubes en bois (toc de wood-block + note de xylophone doux)
wood = [start(load(V + f"wood_click_pp_rr{r}.wav"), -40) for r in (1, 2, 3)]
xylo = {n: start(load(V + f"Xylo_Soft_{n}_pp_01_far.wav"), -40) for n in ["G4", "C5", "G5", "C6"]}
devine = []
for k, n in enumerate(["G4", "C5", "G5", "C6"]):
    w = shape(semis(wood[k % 3], [3, 0, 5, 2][k]), 0.12, fout=0.08)
    x = shape(xylo[n], 0.5, fout=0.35)
    devine.append(reverb(mix([(w, 0.0, 0.55), (x, 0.004, 1.0)]), 0.12))
for i, y in enumerate(devine): sounds[f"mn_devine_{i+1}"] = (y, TAP)

# ---------------------------------------------------------------- ÉCOUTE : petits oiseaux (gazouillis)
tw = load(F + "bird_714572.mp3")
def tweet(i):   # i-ème « tweet » du fichier LilMati (6 tweets réguliers à partir de 0,54 s)
    seg = segs_tw[i]; return shape(tw[int(seg[0] * SR):int(seg[1] * SR)], seg[1] - seg[0], fout=0.03)
# repère les 6 tweets
e = np.abs(tw); hop = 240; nfr = len(e) // hop
fr = e[:nfr * hop].reshape(nfr, hop).max(1) > 0.05
segs_tw = []; i = 0
while i < nfr:
    if fr[i]:
        j = i
        while j < nfr and fr[j]: j += 1
        segs_tw.append(((i - 1) * hop / SR, (j + 2) * hop / SR)); i = j
    else: i += 1
print("tweets", [(round(a, 3), round(b, 3)) for a, b in segs_tw])
can = load(F + "bird_85402.mp3")
c1 = shape(start(can[int(4.30 * SR):int(4.52 * SR)], -35), 0.2, fout=0.05)
c2 = shape(start(can[int(4.74 * SR):int(5.05 * SR)], -35), 0.28, fout=0.08)
c1 = filt(c1, 1800, "high"); c2 = filt(c2, 1800, "high")
listen = [
    reverb(tweet(0), 0.05),
    reverb(mix([(tweet(1), 0.0, 1.0), (semis(tweet(2), 2), 0.115, 0.8)]), 0.05),
    reverb(c1, 0.06),
    reverb(c2, 0.06),
]
for i, y in enumerate(listen): sounds[f"mn_listen_{i+1}"] = (y, TAP)

# ---------------------------------------------------------------- JEUX : étoiles (scintillement « 8 bits » adouci)
def chip(freq, dur, duty=0.25, tau=0.08):
    n = int(dur * SR); t = np.arange(n) / SR
    ph = (freq * t) % 1.0
    sq = np.where(ph < duty, 1.0, -1.0)
    sq = filt(sq, 4200, "low", 2)                 # arêtes arrondies : rétro mais pas criard
    tri = 2 * np.abs(2 * ph - 1) - 1               # un peu de triangle pour le corps
    x = (0.55 * sq + 0.45 * tri) * env_exp(n, tau)
    x[:int(0.002 * SR)] *= np.linspace(0, 1, int(0.002 * SR))
    return x
def hz(m): return 440 * 2 ** ((m - 69) / 12)
pairs = [(83, 88), (88, 92), (80, 85), (85, 90)]          # si5→mi6, mi6→sol#6, sol#5→do#6, do#6→fa#6
games = []
for a, b in pairs:
    y = mix([(chip(hz(a), 0.06, tau=0.05), 0.0, 0.8), (chip(hz(b), 0.32, tau=0.09), 0.055, 1.0),
             (chip(hz(b) * 2, 0.2, duty=0.5, tau=0.05), 0.055, 0.12)])
    # écho ping-pong discret (mono : simple retard)
    y = mix([(y, 0, 1.0), (y, 0.11, 0.22)])
    games.append(reverb(shape(filt(y, 5500, "low", 4), len(y) / SR, fout=0.08), 0.10))
for i, y in enumerate(games): sounds[f"mn_games_{i+1}"] = (y, TAP)

# ---------------------------------------------------------------- CRÉER : crayons (« bloup » de goutte de peinture)
create = []
for k, (f, s) in enumerate([("drop_002", 0), ("drop_003", 2), ("drop_004", 0), ("drop_002", 5)]):
    x = start(load(K + f + ".ogg"), -40)
    x = shape(semis(filt(x, 5000, "low"), s), min(0.28, len(x) / SR), fin=0.006, fout=0.08)
    create.append(reverb(x, 0.14))
for i, y in enumerate(create): sounds[f"mn_create_{i+1}"] = (y, TAP)

# ================================================================= EXPLOSIONS (20e tape)
def whoomp(dur=0.45):
    """Souffle grave arrondi : sinus qui plonge + bruit filtré (le « boum » doux, jamais effrayant)."""
    n = int(dur * SR); t = np.arange(n) / SR
    f = 55 + 190 * np.exp(-t / 0.06)
    s = np.sin(2 * np.pi * np.cumsum(f) / SR) * env_exp(n, 0.11)
    nz = filt(RNG.standard_normal(n), 900, "low", 4) * env_exp(n, 0.07)
    x = 0.8 * s + 0.5 * nz / (np.abs(nz).max() + 1e-9)
    x[:int(0.003 * SR)] *= np.linspace(0, 1, int(0.003 * SR))
    return x
confetti = shape(filt(start(load(F + "pop_458398.mp3"), -30), 7000, "low"), 0.33, fout=0.2)
def core():
    return [(whoomp(), 0.0, 0.9), (confetti, 0.0, 0.55)]
def glitter(t0, n=10, span=0.7, gain=0.35, notes=("C6", "G5", "C7", "G6")):
    gl = {m: start(load(V + f"glock_soft_{m}_0{'3' if m == 'C7' else '1'}.wav"), -40) for m in notes}
    parts = []
    for i in range(n):
        m = notes[RNG.integers(len(notes))]
        parts.append((shape(gl[m], 0.5, fout=0.4), t0 + span * (i / n) ** 1.3, gain * (1 - 0.6 * i / n)))
    return parts
booms = {}
# accueil : pop principal + 3 petits pops qui s'éparpillent + paillettes
booms["home"] = core() + [(home[0], 0.0, 1.0), (semis(home[1], 4), 0.09, 0.5), (semis(home[2], 7), 0.16, 0.4), (semis(home[3], 2), 0.24, 0.35)] + glitter(0.1)
# musique : arpège montant de vibraphone (les 7 notes) qui finit sur un accord
booms["music"] = core() + [(music[i], 0.03 + 0.045 * i, 0.75) for i in range(7)] + [(music[0], 0.36, 0.5), (music[3], 0.36, 0.5), (music[6], 0.36, 0.5)]
# papillons : cascade de clochettes + nuée d'ailes
booms["recog"] = core() + [(shape(bells[order[i % 6]], 0.6, fout=0.45), 0.02 + 0.038 * i, 0.9 - 0.05 * i) for i in range(12)] + \
                 [(flutter(0.5, 28.0), 0.0, 0.12)]
# cubes : dégringolade de blocs de bois qui rebondissent (intervalles de plus en plus courts)
tumble = []; t = 0.04; gap = 0.13
for i in range(9):
    tumble.append((semis(devine[i % 4], [0, 3, -2, 5, 1, 7, 2, 9, 4][i]), t, 0.9 - 0.06 * i)); t += gap; gap *= 0.78
booms["devine"] = core() + tumble
# oiseaux : envol — nuée de gazouillis à des hauteurs différentes + battements d'ailes
flock = [(semis(tweet(i % 6), [0, 4, 7, 2, 9, 5, 12, 3][i]), 0.03 + 0.06 * i + 0.02 * (i % 2), 0.75 - 0.05 * i) for i in range(8)]
booms["listen"] = core() + flock + [(flutter(0.45, 16.0), 0.0, 0.18)]
# étoiles : arpège « power-up » 8 bits montant + paillettes
arp = [72, 76, 79, 84, 88, 91, 96]
booms["games"] = core() + [(chip(hz(m), 0.18, tau=0.07), 0.02 + 0.042 * i, 0.55) for i, m in enumerate(arp)] + \
                 [(chip(hz(96), 0.5, tau=0.16), 0.32, 0.5)] + glitter(0.3, 8, 0.5, 0.25)
# crayons : pluie de gouttes de peinture
booms["create"] = core() + [(semis(create[i % 4], [0, 5, 3, 8, 1, 10, 6, 12][i]), 0.03 + 0.065 * i, 0.8 - 0.05 * i) for i in range(8)]
for k, parts in booms.items():
    y = reverb(mix(parts), 0.2)
    sounds[f"mn_boom_{k}"] = (shape(y, min(len(y) / SR, 1.8), fout=0.3), BOOM)


for name, (x, tgt) in sounds.items(): export(x, name, tgt)
