"""Build the instruments of the concert game (app/src/main/assets/concert) from open sample libraries.

Every source is CC0 (see SOURCES; the licence file of each repository is downloaded next to its samples and checked).
Only the files listed here are fetched, from the official GitHub repositories, into .tmp/dl_samples.

Each recording is then tuned (resampled by its measured error in cents), trimmed to a few milliseconds before its attack,
matched in loudness with its neighbours (ITU-R BS.1770 weighting), cleaned with a gentle EQ and written as Ogg Vorbis:

    concert/<instrument>/<midi note>_<velocity layer>_<round robin>.ogg     concert/drums/<name>_<layer>_<round robin>.ogg

    python scripts/build_concert_samples.py            # fetch what is missing, then build
"""
import concurrent.futures as cf
import json
import re
import subprocess
import urllib.parse
import urllib.request
from fractions import Fraction
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy import signal

ROOT = Path(__file__).resolve().parent.parent
DL = ROOT / ".tmp/dl_samples"
WAV = ROOT / ".tmp/concert_wav"
OUT = ROOT / "app/src/main/assets/concert"
SR = 44100
LICENCE = r"^(LICENSE|license|LICENSE\.txt)$"

SOURCES = {
    "sgossner/VCSL": [r"Steinway B/.*JHPiano_NoSus_Close_[A-G]#?[3-6]_vl[234]", r"/Xylophone/.*Xylo_(Medium|Hard)", r"/Vibraphone/.*Vibes_soft.*_v2",
                      r"Idiophones/Glockenspiel/glock_medium", r"/Claps/SoloClap"],
    "dsmolken.double-bass": [r"^pizz/pizz_(eb1|g1|bb1|d2|f2|a2|c3)_[pmf][a-d]"],
    "karoryfer.shinyguitar": [r"Samples/acoustic/(e2|gb2|a2|c3|eb3|gb3|a3|c4|eb4|gb4|a4|c5|eb5)_vl[23]_rr[12]"],
    "freepats/spanish-classical-guitar": [r"^samples/"],
    "freepats/ukulele1": [r"^samples/"],
    "freepats/button-accordion-HN": [r"HN [A-G]#?[3-5]\.flac"],
    "sgossner/VSCO-2-CE": [r"Woodwinds/Clarinet/susLong/.*_(D3|F3|A#3|D4|F4|A#4|D5|D2|F2|A#2)_v[12]"],
    "karoryfer.swirly-drums": [r"^Samples/snare_main/snare_hit_vl(2|4|6|8)_rr\d_top", r"^Samples/snare_stir/stir_dl[23]_rr",
                               r"^Samples/marching_kick/marching_kick_vl(4|8)_rr", r"^Samples/ride/ride_vl(3|8)_", r"^Samples/crash/crash_vl(3|9)_",
                               r"^Samples/hat_foot/hh_foot_vl(3|6)_", r"^Samples/hat_tight/hh_tight_vl(4|10)_"],
    "virtuosity_drums": [r"^Samples/perc/mid/(shaker|sleighbells|tambourine)/", r"^Samples/perc/mid/claves/.*v1_rr[1-4]", r"^Samples/perc/mid/triangle/.*v1_rr[1-4]"],
    "body_percussion": [r"/(handclap|snap)_"],
}
NOTE = {"c": 0, "d": 2, "e": 4, "f": 5, "g": 7, "a": 9, "b": 11}


def midi(name: str) -> int:
    m = re.match(r"([A-Ga-g])([#b]?)(-?\d)", name)
    return (int(m[3]) + 1) * 12 + NOTE[m[1].lower()] + {"#": 1, "b": -1, "": 0}[m[2]]


def fetch() -> None:
    jobs = []
    for repo, patterns in SOURCES.items():
        full = repo if "/" in repo else f"sfzinstruments/{repo}"
        listing = DL / f"{full.replace('/', '_')}.json"
        if not listing.exists():
            DL.mkdir(parents=True, exist_ok=True)
            with urllib.request.urlopen(f"https://api.github.com/repos/{full}/git/trees/HEAD?recursive=1", timeout=60) as r:
                listing.write_bytes(r.read())
        folder = DL / full.split("/")[1]
        folder.mkdir(parents=True, exist_ok=True)
        for f in json.loads(listing.read_text("utf8"))["tree"]:
            if f["type"] == "blob" and any(re.search(p, f["path"]) for p in [*patterns, LICENCE]):
                dst = folder / f["path"].split("/")[-1]
                if not dst.exists() or dst.stat().st_size != f["size"]:
                    jobs.append((f"https://raw.githubusercontent.com/{full}/HEAD/{urllib.parse.quote(f['path'])}", dst))

    def get(job):
        with urllib.request.urlopen(job[0], timeout=120) as r:
            job[1].write_bytes(r.read())
    with cf.ThreadPoolExecutor(12) as ex:
        list(ex.map(get, jobs))
    for repo in SOURCES:
        texts = [p.read_text("utf8", "replace") for p in (DL / repo.split("/")[-1]).glob("*") if re.match(LICENCE, p.name)]
        assert texts and all("CC0 1.0" in t for t in texts), f"licence of {repo}"


# ------------------------------------------------------------------------------------------------- tools
def db(x: float) -> float:
    return 10 ** (x / 20)


def shelf(x, f, gain_db, high=True, q=0.707):
    a = 10 ** (gain_db / 40); w = 2 * np.pi * f / SR; al = np.sin(w) / (2 * q); c = np.cos(w) * (1 if high else -1); r = 2 * np.sqrt(a) * al
    b = np.array([a * ((a + 1) + (a - 1) * c + r), -2 * a * ((a - 1) + (a + 1) * c) * (1 if high else -1), a * ((a + 1) + (a - 1) * c - r)])
    d = np.array([(a + 1) - (a - 1) * c + r, 2 * ((a - 1) - (a + 1) * c) * (1 if high else -1), (a + 1) - (a - 1) * c - r])
    return signal.lfilter(b / d[0], d / d[0], x, axis=0)


def bell(x, f, gain_db, q=1.0):
    a = 10 ** (gain_db / 40); w = 2 * np.pi * f / SR; al = np.sin(w) / (2 * q)
    b = np.array([1 + al * a, -2 * np.cos(w), 1 - al * a]); d = np.array([1 + al / a, -2 * np.cos(w), 1 - al / a])
    return signal.lfilter(b / d[0], d / d[0], x, axis=0)


def highpass(x, f):
    return signal.sosfilt(signal.butter(2, f, "high", fs=SR, output="sos"), x, axis=0)


def loudness(x, start=0.0, dur=0.3) -> float:
    """K-weighted level (dB) of the beginning of a sound."""
    k = highpass(shelf(x, 1682, 4.0), 38)[int(start * SR):int((start + dur) * SR)]
    return 10 * np.log10((k ** 2).mean(0).sum() / x.shape[1] + 1e-12)


def cents(x, note: int, a=0.06, b=0.9) -> float:
    """How far (in cents) the sound is from its note: the best harmonic comb around it."""
    m = x.mean(1); s = m[int(a * SR):int(b * SR)]
    if len(s) < SR * 0.15: s = m
    n = 1 << 20; spec = np.abs(np.fft.rfft(s * np.hanning(len(s)), n)); c = np.arange(-70, 71, 1.0); score = np.zeros(len(c))
    for h, w in ((1, 1.0), (2, 0.7), (3, 0.4)):
        i = (440 * 2 ** ((note - 69) / 12) * h * 2 ** (c / 1200) * n / SR).astype(int)
        if i[-1] < len(spec): score += w * spec[i] / spec[i].max() * (spec[i].max() / spec.max()) ** 0.5
    return float(c[np.argmax(score)])


def read(path: Path):
    x, sr = sf.read(path, always_2d=True)
    if sr != SR:
        g = Fraction(SR, sr); x = signal.resample_poly(x, g.numerator, g.denominator, axis=0)
    return x


def retune(x, c: float):
    """Plays the sound slower or faster by [c] cents."""
    if abs(c) < 0.5: return x
    g = Fraction(2 ** (c / 1200)).limit_denominator(3000)
    return signal.resample_poly(x, g.numerator, g.denominator, axis=0, padtype="line")


def mono(x):
    """The louder microphone rather than a sum: two distant microphones cancel each other."""
    return x[:, [int(np.argmax((x ** 2).sum(0)))]]


def narrow(x, side: float):
    m = x.mean(1); s = (x[:, 0] - x[:, 1]) / 2 * side
    return np.stack([m + s, m - s], 1)


def cut(x, length: float, fade: float, threshold=0.1, pre=0.003, lead_in=0.002):
    a = np.abs(x).max(1); on = int(np.argmax(a > a.max() * threshold)); i = max(0, on - int(pre * SR))
    y = x[i:i + int(length * SR)].copy()
    lead = min(on - i, int(lead_in * SR))
    if lead > 1: y[:lead] *= np.linspace(0, 1, lead)[:, None]
    # nothing is kept below -62 dB: only noise is left there
    env = np.sqrt(signal.lfilter([0.002], [1, -0.998], (y ** 2).mean(1))); alive = np.flatnonzero(env > env.max() * db(-62))
    if len(alive): y = y[:min(len(y), alive[-1] + int(fade * SR))]
    n = min(len(y) // 2, int(fade * SR)); y[len(y) - n:] *= (np.cos(np.linspace(0, np.pi, n)) * 0.5 + 0.5)[:, None]
    return y


def save(name: str, x, quality: float) -> None:
    peak = np.abs(x).max()
    if peak > 0.94: print(f"  {name}: peak {20 * np.log10(peak):+.1f} dB lowered"); x = x * 0.94 / peak
    w = WAV / f"{name}.wav"; o = OUT / f"{name}.ogg"
    w.parent.mkdir(parents=True, exist_ok=True); o.parent.mkdir(parents=True, exist_ok=True)
    sf.write(w, x, SR, subtype="FLOAT")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(w), "-map_metadata", "-1", "-fflags", "+bitexact", "-flags", "+bitexact",
                    "-c:a", "libvorbis", "-q:a", str(quality), str(o)], check=True)


LEVEL = -24.0


def tonal(inst, files, note_of, layer_of, rr_of, length, eq, quality=5.0, fade=0.5, octave=0, side=None, start=0.0, dur=0.3, threshold=0.1, pre=0.003, notes=None, tune=True, level=LEVEL):
    def one(f):
        n = midi(note_of(f.name)) + 12 * octave
        if notes and n not in notes: return None
        x = read(f)
        x = narrow(x, side) if side is not None and x.shape[1] > 1 else mono(x)
        x = cut(x, 9.0, 0.1, threshold)
        c = cents(x, n) if tune is True else tune(f.name) if tune else 0.0
        x = eq(cut(retune(x, c), length, fade, threshold, pre, pre * 0.7))
        x = x * db(level - loudness(x, start, dur))
        save(f"{inst}/{n}_{layer_of(f.name)}_{rr_of(f.name)}", x, quality)
        return n, c
    with cf.ThreadPoolExecutor(8) as ex:
        r = [t for t in ex.map(one, files) if t]
    print(f"{inst}: {len(r)} files, notes {sorted({n for n, _ in r})}, corrected by {min(c for _, c in r):+.0f}..{max(c for _, c in r):+.0f} cents")


def grab(p, n): return lambda s: re.search(p, s)[n]


def build() -> None:
    d = lambda repo, g: sorted((DL / repo).glob(g))
    one = lambda s: 1
    tonal("piano", d("VCSL", "JHPiano*"),
          grab(r"Close_([A-G]#?\d)", 1), lambda s: int(re.search(r"_vl(\d)", s)[1]) - 1, one, 3.8,
          lambda x: shelf(bell(highpass(x, 70), 320, -2.5, 0.8), 3800, 4.5), side=0.55, fade=0.9, notes=range(48, 77))
    # soft notes with medium mallets, strong ones with hard mallets: the wood speaks
    tonal("xylophone", [f for f in d("VCSL", "Xylo_*") if re.search(r"Medium_.*_pp|_ff", f.name)], grab(r"(?:Medium|Hard)_([A-G]#?\d)", 1),
          lambda s: 1 if "_pp_" in s else 2 if "Medium" in s else 3, one, 2.0, lambda x: shelf(highpass(x, 160), 2500, 3.0), side=0.6, fade=0.3, octave=1, dur=0.15, notes=range(70, 90))
    tonal("vibes", [f for f in d("VCSL", "Vibes_soft*") if midi(re.search(r"soft_([A-G]#?\d)", f.name)[1]) >= 48], grab(r"soft_([A-G]#?\d)", 1), one, one, 3.6,
          lambda x: shelf(highpass(x, 120), 2500, 3.0), side=0.8, fade=1.0, octave=1, notes=range(70, 87))
    tonal("glock", d("VCSL", "glock_medium*"), grab(r"medium_([A-G]#?\d)", 1), one, one, 2.4, lambda x: highpass(x, 300), side=0.6, fade=0.6, octave=1, quality=4, notes=range(79, 97))
    tonal("bass", [f for f in d("dsmolken.double-bass", "pizz_*") if re.search(r"_[mf][abc]\.", f.name)], grab(r"pizz_([a-g]b?\d)", 1),
          lambda s: 1 if re.search(r"_m", s) else 2, lambda s: "abc".index(s[-5]) + 1, 2.6,
          lambda x: bell(bell(highpass(x, 32), 240, -2.5, 0.9), 800, 3.5, 0.7), fade=0.5, notes=range(30, 47))
    tonal("archtop", d("karoryfer.shinyguitar", "*_vl[23]_rr[12]_1.wav"), grab(r"^([a-g]b?\d)", 1), lambda s: int(s.split("_vl")[1][0]) - 1,
          lambda s: int(s.split("_rr")[1][0]), 2.6, lambda x: shelf(bell(highpass(x, 85), 230, -3.0, 0.8), 3500, 4.0), fade=0.5, notes=range(40, 68))
    tonal("nylon", [f for f in d("spanish-classical-guitar", "*.flac") if re.match(r"[A-G]#?\d\.", f.name) and 40 <= midi(f.name) <= 77],
          grab(r"^([A-G]#?\d)", 1), one, one, 3.4, lambda x: shelf(bell(highpass(x, 70), 220, -2.5, 0.8), 3000, 4.0), fade=0.7, notes=[n for n in range(40, 65) if n not in (54, 61, 63)])
    tonal("ukulele", [f for f in d("ukulele1", "*.flac") if re.match(r"[A-G]#?\d\.", f.name)], grab(r"^([A-G]#?\d)", 1), one, one, 2.4,
          lambda x: bell(x, 450, -1.5, 0.8), fade=0.5, notes=range(60, 77))
    # the accordion has two reeds per note, about 22 cents apart on purpose: this is the middle of the two, measured, which
    # is brought 4 cents above the note (in cents above the pitch of each file)
    reeds = {54: 10, 55: 23, 57: 18, 59: 17, 60: 16, 62: 23, 64: 17, 66: 15, 67: 18, 69: 16, 71: 17, 72: 20}
    tonal("accordion", d("button-accordion-HN", "Button Accordion HN *[0-9].flac"), grab(r"HN ([A-G]#?\d)", 1), one, one, 2.0,
          lambda x: shelf(highpass(x, 130), 3500, -3.0), octave=-1, side=0.7, fade=0.18, start=0.2, dur=0.6, threshold=0.2, pre=0.02, notes=reeds,
          tune=lambda s: reeds[midi(s.split()[3]) - 12] - 4)
    tonal("clarinet", [f for f in d("VSCO-2-CE", "DCClar_susLong*") if "F#5" not in f.name], grab(r"susLong_([A-G]#?\d)", 1),
          lambda s: int(re.search(r"_v(\d)", s)[1]), one, 4.6, lambda x: shelf(highpass(x, 120), 2500, 3.0), octave=1, fade=0.8, start=0.25, dur=0.9, threshold=0.2, pre=0.03, notes=range(52, 78))
    drums(d)


def drums(d) -> None:
    def put(name, layer, files, length, eq=lambda x: x, fade=0.15, side=None, dur=0.12, level=LEVEL, quality=4.0):
        for i, f in enumerate(files):
            x = read(f) if isinstance(f, Path) else f
            x = narrow(x, side) if side is not None else mono(x)
            x = eq(cut(x, length, fade)); x = x * db(level - loudness(x, 0, dur))
            save(f"drums/{name}_{layer}_{i + 1}", x, quality)
        print(f"drums/{name} layer {layer}: {len(files)}")
    s = "karoryfer.swirly-drums"; v = "virtuosity_drums"
    for l, k in enumerate((4, 8), 1):
        beater = d(s, f"marching_kick_vl{k}_*_beater.wav"); reso = d(s, f"marching_kick_vl{k}_*_reso.wav")
        put("kick", l, [read(a) * 0.8 + read(b)[:len(read(a))] for a, b in list(zip(beater, reso))[:3]], 0.7, lambda x: bell(highpass(x, 38), 300, -3, 0.8), level=-22)
    for l, k in enumerate((2, 4, 6, 8), 1): put("snare", l, d(s, f"snare_hit_vl{k}_*"), 0.45, lambda x: shelf(highpass(x, 130), 5000, 3))
    for l, k in enumerate((3, 6), 1): put("hatfoot", l, d(s, f"hh_foot_vl{k}_*")[:3], 0.35, lambda x: highpass(x, 350))
    for l, k in enumerate((4, 10), 1): put("hat", l, d(s, f"hh_tight_vl{k}_*")[:3], 0.35, lambda x: highpass(x, 400))
    put("crash", 1, d(s, "crash_vl3_*")[:2], 2.6, lambda x: highpass(x, 250), fade=1.2); put("crash", 2, d(s, "crash_vl9_*")[:2], 3.2, lambda x: highpass(x, 220), fade=1.4)
    # brushes turning on the snare head: one circle at a time, cut where the hand is slowest
    strokes = []
    for f in d(s, "stir_dl[23]_rr*.wav"):
        x = mono(read(f)); e = signal.sosfiltfilt(signal.butter(2, 4.5, fs=SR, output="sos"), np.abs(highpass(x, 400)[:, 0]))
        low, _ = signal.find_peaks(-e, distance=int(0.25 * SR))
        for a, b in zip(low, low[1:]):
            if 0.3 < (b - a) / SR < 0.8: strokes.append((e[a:b].max() / max(e[a], e[b], 1e-9), x[a:b]))
    strokes.sort(key=lambda t: -t[0]); print("brush circles found:", len(strokes))
    for i, (_, x) in enumerate(strokes[:6]):
        n = int(0.09 * SR); x = highpass(x, 250).copy(); x[:n] *= np.linspace(0, 1, n)[:, None] ** 1.5; x[-n:] *= np.linspace(1, 0, n)[:, None]
        save(f"drums/stir_1_{i + 1}", x * db(LEVEL - loudness(x, 0, len(x) / SR)), 4)
    put("shaker", 1, d(v, "LShaker_Shake1U*")[:4], 0.32, lambda x: highpass(x, 900), side=0.6, dur=0.1); put("shaker", 2, d(v, "LShaker_Shake1D*")[:4], 0.32, lambda x: highpass(x, 900), side=0.6, dur=0.1)
    put("tambourine", 1, d(v, "Tamb1_Shake*")[:5], 0.45, lambda x: highpass(x, 900), side=0.6)
    put("sleigh", 1, d(v, "Sleighbells*")[:5], 0.8, lambda x: shelf(highpass(x, 1200), 9000, -3), side=0.7, fade=0.4)
    put("triangle", 1, d(v, "Triangle1_Hit_v1*")[:2], 2.4, lambda x: highpass(x, 1000), side=0.7, fade=1.0)
    put("stick", 1, d(v, "Claves1_Hit_v1*")[:3], 0.25, lambda x: shelf(highpass(x, 500), 5000, -2), side=0.5)
    put("snap", 1, d("body_percussion", "snap_l*")[:3] + d("body_percussion", "snap_r*")[:3], 0.3, lambda x: highpass(x, 500), side=0.5)
    put("knock", 1, d("ukulele1", "body-tap.flac"), 0.3)
    # the audience: many real hands, never quite together
    rnd = np.random.default_rng(7)
    hands = [cut(mono(highpass(read(f), 250)), 0.28, 0.12) for f in d("body_percussion", "handclap_*") + d("VCSL", "SoloClap*")]
    hands = [h * db(-20 - loudness(h, 0, 0.05)) for h in hands]

    def clap(buf, t, person):
        h = retune(hands[rnd.integers(len(hands))], person["pitch"] + rnd.normal(0, 40))[:, 0] * person["gain"] * db(rnd.normal(0, 1.5))
        h = signal.lfilter([1 - person["dull"]], [1, -person["dull"]], h); i = int(t * SR); h = h[:max(0, len(buf) - i)]
        for c, g in ((0, np.cos(person["pan"])), (1, np.sin(person["pan"]))): buf[i:i + len(h), c] += h * g

    def people(n):
        return [dict(pitch=rnd.uniform(-350, 350), gain=db(-rnd.uniform(0, 12)), dull=rnd.uniform(0.05, 0.6), pan=rnd.uniform(0.05, 0.95) * np.pi / 2) for _ in range(n)]

    def hall(x, seconds, wet):
        n = int(seconds * SR); t = np.arange(n) / SR
        ir = rnd.normal(size=(n, 2)) * np.exp(-6.9 * t / seconds)[:, None] * np.minimum(1, t / 0.015)[:, None]
        ir = signal.sosfilt(signal.butter(1, [250, 5200], "band", fs=SR, output="sos"), ir, axis=0); ir /= np.sqrt((ir ** 2).sum(0))
        return x + wet * np.stack([signal.fftconvolve(x[:, c], ir[:, c])[:len(x)] for c in (0, 1)], 1)
    for k in range(4):
        b = np.zeros((int(0.5 * SR), 2))
        for p in people(9): clap(b, 0.004 + abs(rnd.normal(0, 0.011)), p)
        b = cut(b, 0.45, 0.2, 0.05); save(f"drums/claps_1_{k + 1}", b * db(LEVEL - loudness(b, 0, 0.12)), 4)
    b = np.zeros((int(7.5 * SR), 2))
    for p in people(46):
        t = abs(rnd.normal(0, 0.35)); stop = 3.4 + abs(rnd.normal(0, 1.5)); gap = rnd.uniform(0.2, 0.32)
        while t < min(stop, 7.1):
            clap(b, t, p); t += gap * (1 + rnd.normal(0, 0.07)) * (1 + 0.35 * max(0, t - stop + 1.2))
    b = hall(b, 1.3, 0.5); n = int(1.8 * SR); b[-n:] *= np.linspace(1, 0, n)[:, None] ** 1.5
    save("drums/applause_1_1", b * db(-22 - loudness(b, 0.3, 2.5)), 4)


if __name__ == "__main__":
    fetch(); build()
    total = [f.stat().st_size for f in OUT.rglob("*.ogg")]
    print(len(total), "files,", round(sum(total) / 1e6, 2), "MB")
