# -*- coding: utf-8 -*-
"""Bande-son du GÉNÉRIQUE de Vroum Vrouuuuuuum (res/raw/vv_intro.ogg), montée hors-ligne au temps près.

Le générique (ui/VroumCine.kt, objet VCine) cale ses plans sur la position de lecture de cette piste : les instants
ci-dessous DOIVENT rester alignés sur VCine (passages, ralenti, atterrissage, boost, logo).

Couches :
- musique : la piste « boost » du jeu (vv_boost.ogg, MusicGen DnB) prise de sorte que sa reprise après le silence tombe
  sur le premier passage du peloton ; lecture RALENTIE (effet bande, coupe-haut) pendant le ralenti du saut ;
  coupée net sur le logo, avec une queue de réverbération ;
- vrais moteurs : passage d'une F1 (Red Bull RB5, Wikimedia Commons, Edvvc, CC BY-SA 3.0) pour les bolides qui frôlent
  la caméra, montées en régime d'une Ferrari 488 (Commons, FiExhaust, CC BY 3.0) pour le dérapage et le final ;
- bruitages du jeu (res/raw/sfx_vv_*) : turbo, boom, atterrissage, saut, applaudissements ;
- souffles de coupe / passages (bruit filtré) et crissement de pneus (bruit + partiels modulés), discrets dans le mix.

Usage : python scripts/make_vroum_intro_audio.py   (sources moteur : .tmp/gen/engine/, voir .tmp/gen/fetch_engine_roar.py)
"""
import io, os, subprocess, sys
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RAW = os.path.join(ROOT, "app", "src", "main", "res", "raw")
ENG = os.environ.get("VROUM_ENGINE_DIR", os.path.join(ROOT, ".tmp", "gen", "engine"))
SR = 44100
DUR = 16.6

# --- montage (secondes) : identique à VCine ---
PASS = [1.6, 1.74, 1.9, 2.02, 2.2, 2.36, 2.58]
PASS_LAT = [-2.35, 2.15, -4.7, 4.6, -2.0, 2.3, -4.4]
CUTS = [3.0, 5.0, 7.4, 9.25, 10.1, 11.6, 13.0]
HERO_PASS = 3.48          # plan 2 : le bolide du joueur frôle la caméra
DRIFT = (5.45, 6.9)       # plan 3 : glisse
TAKEOFF = 7.95
SLOW = (7.95, 9.25)       # ralenti (temps du monde x0,12)
LAND = 9.646
BOOST = 10.35
SLAM = 13.55
END = 15.0
MUSIC_DROP_IN_FILE = 3.575    # reprise de vv_boost après son silence


def load(path, sr=SR, ch=1):
    import soundfile as sf
    w = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-ac", str(ch), "-ar", str(sr), "-f", "wav", "-"], capture_output=True, check=True).stdout
    x, _ = sf.read(io.BytesIO(w), dtype="float32")
    return x


def bp(x, lo, hi): return sosfilt(butter(2, [lo, hi], "band", fs=SR, output="sos"), x)
def lp(x, f): return sosfilt(butter(2, f, "low", fs=SR, output="sos"), x)
def hp(x, f): return sosfilt(butter(2, f, "high", fs=SR, output="sos"), x)


class Mix:
    def __init__(self): self.L = np.zeros(int(DUR * SR)); self.R = np.zeros(int(DUR * SR))
    def add(self, x, t, gain=1.0, pan=0.0):
        i = int(t * SR)
        if i < 0: x = x[-i:]; i = 0
        n = min(len(x), len(self.L) - i)
        if n <= 0: return
        gl = gain * np.sqrt(0.5 * (1 - pan)); gr = gain * np.sqrt(0.5 * (1 + pan))
        self.L[i:i + n] += x[:n] * gl; self.R[i:i + n] += x[:n] * gr


def env(n, a, r, peak=None):
    """enveloppe attaque [a] s, relâche [r] s, sur n échantillons (pic en [peak] s si donné)"""
    t = np.arange(n) / SR
    p = peak if peak is not None else a
    e = np.where(t < p, (t / max(p, 1e-4)) ** 2, np.exp(-(t - p) / max(r, 1e-4)))
    return e


def resample_rate(x, rate):
    """lecture à vitesse variable : rate = tableau (1 = normal) par échantillon de sortie"""
    pos = np.cumsum(rate)
    pos = pos[pos < len(x) - 1]
    i = pos.astype(int); f = pos - i
    return x[i] * (1 - f) + x[i + 1] * f


def whoosh(dur, f0, f1, seed):
    rng = np.random.default_rng(seed)
    n = int(dur * SR); x = rng.standard_normal(n)
    out = np.zeros(n); hop = 512
    for k in range(0, n, hop):
        q = k / n; fc = f0 * (f1 / f0) ** q
        seg = x[max(0, k - 2048):k + hop]
        y = bp(seg, max(60, fc * 0.6), min(SR / 2 - 100, fc * 1.6))
        out[k:k + hop] = y[-min(hop, n - k):]
    return out


def screech(dur, seed):
    rng = np.random.default_rng(seed)
    n = int(dur * SR); t = np.arange(n) / SR
    wob = lp(rng.standard_normal(n), 6) * 25
    f = 1180 * (1 + 0.05 * wob / (np.abs(wob).max() + 1e-9))
    ph = 2 * np.pi * np.cumsum(f) / SR
    tone = 0.6 * np.sin(ph) + 0.3 * np.sin(2.02 * ph) + 0.15 * np.sin(3.01 * ph)
    noise = bp(rng.standard_normal(n), 900, 3800) * 0.8
    am = 0.75 + 0.25 * lp(rng.standard_normal(n), 14) / 0.05
    return (tone * 0.5 + noise) * np.clip(am, 0.3, 1.2)


def reverb_ir(dur=2.2, seed=3):
    rng = np.random.default_rng(seed)
    n = int(dur * SR); t = np.arange(n) / SR
    ir = rng.standard_normal(n) * np.exp(-t / 0.55)
    return lp(ir, 5000) * 0.06


def main():
    mix = Mix()
    # ---------------- musique
    m = load(os.path.join(RAW, "vv_boost.ogg"))
    off = MUSIC_DROP_IN_FILE - PASS[0]
    n = int(DUR * SR); t = np.arange(n) / SR
    rate = np.ones(n)
    s0, s1 = SLOW
    k = np.clip((t - s0) / 0.18, 0, 1); rate = np.where((t > s0) & (t < s1), 1 - 0.55 * k * k * (3 - 2 * k), rate)
    k2 = np.clip((t - (s1 - 0.25)) / 0.4, 0, 1); rate = np.where(t >= s1 - 0.25, np.minimum(1.0, 0.45 + 0.55 * k2 * k2 * (3 - 2 * k2)), rate)
    rate[t < s0] = 1.0
    mus = resample_rate(m[int(off * SR):], rate)
    mus = np.pad(mus, (0, max(0, n - len(mus))))[:n]
    # filtre : lointain avant le premier passage, étouffé pendant le ralenti
    dark = lp(mus, 520); dark2 = lp(mus, 330)
    w_open = np.clip((t - (PASS[0] - 0.05)) / 0.06, 0, 1)
    w_slow = np.clip(np.minimum((t - s0) / 0.15, (LAND - 0.02 - t) / 0.05), 0, 1)
    mus = dark * (1 - w_open) + mus * w_open
    mus = mus * (1 - w_slow) + dark2 * w_slow * 1.15
    g = np.clip(t / 0.8, 0, 1) * (0.55 + 0.45 * w_open)
    g = np.where(t >= SLAM, np.clip(1 - (t - SLAM) / 0.04, 0, 1), g)
    mus = mus * g
    mix.add(mus, 0.0, 0.95)
    # queue de réverbération de la musique coupée net
    tail_src = mus[int((SLAM - 0.25) * SR):int((SLAM + 0.05) * SR)]
    mix.add(fftconvolve(tail_src, reverb_ir(2.0)), SLAM - 0.25, 0.9)

    # ---------------- passage F1 réel (approche -> pic sur le premier passage), copies pour les suivants
    rb5 = load(os.path.join(ENG, "rb5_raw.ogg"))
    peak = 13.6
    seg = rb5[int((peak - 1.6) * SR):int((peak + 2.6) * SR)].copy()
    seg /= np.abs(seg).max() + 1e-9
    seg *= np.clip(np.arange(len(seg)) / (0.35 * SR), 0, 1)
    mix.add(seg, PASS[0] - 1.6, 0.85, 0.0)
    for i, (tp, lat) in enumerate(zip(PASS[1:], PASS_LAT[1:])):
        r = 0.92 + 0.07 * ((i * 37) % 5)
        cp = resample_rate(seg[int(1.0 * SR):], np.full(int(3.2 * SR / r), r))
        cp *= np.clip(np.arange(len(cp)) / (0.25 * SR), 0, 1)
        mix.add(cp, tp - 0.6 / r, 0.45, -0.65 if lat < 0 else 0.65)
    for i, (tp, lat) in enumerate(zip(PASS, PASS_LAT)):
        w = whoosh(0.7, 300, 2400, i) * env(int(0.7 * SR), 0, 0.18, peak=0.42)
        mix.add(w / (np.abs(w).max() + 1e-9), tp - 0.42, 0.5 if i == 0 else 0.3, -0.7 if lat < 0 else 0.7)

    # ---------------- Ferrari : régime tenu (plan 2), montée (dérapage, final)
    f488 = load(os.path.join(ENG, "f488_raw.opus"))
    f488 /= np.abs(f488[int(18 * SR):int(36 * SR)]).max() + 1e-9
    def rev(a, dur): return f488[int(a * SR):int((a + dur) * SR)].copy()
    roar = rev(19.0, 2.4); roar *= env(len(roar), 0, 0.6, peak=0.25) ** 0.3
    mix.add(hp(roar, 60), CUTS[0] - 0.05, 0.38, 0.1)
    hw = whoosh(0.8, 400, 3000, 11) * env(int(0.8 * SR), 0, 0.15, peak=0.48)
    mix.add(hw / (np.abs(hw).max() + 1e-9), HERO_PASS - 0.48, 0.55, 0.5)
    hp_cp = resample_rate(seg[int(1.1 * SR):], np.full(int(2.6 * SR), 1.08))
    mix.add(hp_cp * np.clip(np.arange(len(hp_cp)) / (0.2 * SR), 0, 1), HERO_PASS - 0.5, 0.55, 0.35)
    d0, d1 = DRIFT
    dr = rev(26.0, d1 - d0 + 1.0); dr *= env(len(dr), 0, 0.5, peak=(d1 - d0) * 0.6) ** 0.4
    mix.add(dr, d0 - 0.3, 0.45, -0.1)
    sq = screech(d1 - d0 + 0.3, 5) * env(int((d1 - d0 + 0.3) * SR), 0, 0.25, peak=0.35) ** 0.5
    mix.add(sq / (np.abs(sq).max() + 1e-9), d0, 0.16, 0.25)

    # ---------------- tremplin : ressort, sub-boom grave au ralenti, montée de souffle, impact
    jump = load(os.path.join(RAW, "sfx_vv_jump.ogg")); boom = load(os.path.join(RAW, "sfx_vv_boom.ogg"))
    land = load(os.path.join(RAW, "sfx_vv_land.ogg")); turbo = load(os.path.join(RAW, "sfx_vv_turbo.ogg"))
    mix.add(resample_rate(jump, np.full(int(len(jump) * 1.25), 0.8)), TAKEOFF - 0.02, 0.6)
    mix.add(resample_rate(boom, np.full(int(len(boom) * 2.1), 0.48)), TAKEOFF + 0.02, 0.75)
    rise = whoosh(LAND - 8.85, 180, 3500, 21) * np.linspace(0, 1, int((LAND - 8.85) * SR)) ** 2
    mix.add(rise / (np.abs(rise).max() + 1e-9), 8.85, 0.42)
    mix.add(boom, LAND - 0.01, 0.9); mix.add(land, LAND, 0.8)

    # ---------------- boost : turbo + rugissement qui monte
    mix.add(turbo, BOOST - 0.04, 0.9)
    bl = rev(30.0, 1.5); bl = resample_rate(bl, np.linspace(1.0, 1.25, int(1.4 * SR)))
    bl *= env(len(bl), 0, 0.4, peak=0.3) ** 0.5
    mix.add(bl, BOOST, 0.55)
    for c in CUTS:
        w = whoosh(0.45, 2500, 500, int(c * 10)) * env(int(0.45 * SR), 0, 0.12, peak=0.28)
        mix.add(w / (np.abs(w).max() + 1e-9), c - 0.28, 0.16)

    # ---------------- grue : public ; final : le bolide arrive plein gaz, BOOM du logo
    app = load(os.path.join(RAW, "sfx_vv_applause.ogg"))
    mix.add(app * np.clip(np.arange(len(app)) / (0.6 * SR), 0, 1), 12.1, 0.42)
    fin = rev(22.0, SLAM - 13.0 + 0.2); fin *= np.linspace(0.3, 1.0, len(fin)) ** 1.5
    mix.add(fin, 13.0, 0.5)
    hit = boom * 1.0
    mix.add(hit, SLAM - 0.005, 0.62)
    mix.add(fftconvolve(boom[:int(0.4 * SR)], reverb_ir(2.4, 9)), SLAM, 0.5)
    mix.add(resample_rate(boom, np.full(int(len(boom) * 1.6), 0.62)), SLAM, 0.4)
    mix.add(app * np.clip(np.arange(len(app)) / (0.3 * SR), 0, 1), SLAM + 0.15, 0.3)

    # ---------------- maîtrise : volume aligné sur la musique des menus, limiteur doux, fondu final
    out = np.stack([mix.L, mix.R], 1)
    ref = load(os.path.join(RAW, "vv_synth.ogg"))
    target = np.sqrt(np.mean(ref ** 2))
    body = out[int(1.7 * SR):int(13.4 * SR)]
    out *= target * 1.15 / (np.sqrt(np.mean(body ** 2)) + 1e-9)
    out = np.tanh(out * 1.6) / 1.6 * 1.05
    fade = np.clip((DUR - np.arange(len(out)) / SR) / 0.8, 0, 1)
    out *= fade[:, None]
    out = np.clip(out, -0.98, 0.98)
    import soundfile as sf
    tmp = os.path.join(ROOT, ".tmp", "vv_intro_mix.wav"); os.makedirs(os.path.dirname(tmp), exist_ok=True)
    sf.write(tmp, out.astype(np.float32), SR)
    dst = os.path.join(RAW, "vv_intro.ogg")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", tmp, "-c:a", "libvorbis", "-q:a", "5", dst], check=True)
    print("ok", dst, os.path.getsize(dst), "bytes")


if __name__ == "__main__":
    main()
