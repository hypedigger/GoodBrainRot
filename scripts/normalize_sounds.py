# -*- coding: utf-8 -*-
"""Met tous les enregistrements au même niveau sonore et adoucit les coupes.

    python scripts/normalize_sounds.py <dossier d'assets> [...]      (ex. sounds vehicle_sounds)

Pour chaque fichier : silence de tête retiré, gain vers une sonie commune (-16 LUFS),
limiteur à -1 dB, fondu d'entrée court et fondu de sortie (plus de coupe nette).
Les originaux sont copiés une fois dans .tmp/audio_orig/ ; relancer repart toujours d'eux.
ffmpeg : variable d'environnement FFMPEG, sinon « ffmpeg » dans le PATH.
"""
import os, re, shutil, subprocess, sys

FF = os.environ.get("FFMPEG", "ffmpeg")
ROOT = "app/src/main/assets"
BACKUP = ".tmp/audio_orig"
TARGET = -16.0      # LUFS
CEIL = -1.0         # dB crête après limiteur
MAX_LIMITING = 12.0  # dB d'écrêtage doux tolérés (cris très pointus : ours, poule)


def run(args):
    r = subprocess.run([FF, "-hide_banner", "-nostdin"] + args, capture_output=True, text=True,
                       timeout=120, encoding="utf-8", errors="replace")
    return r.stderr


def measure(path, pre=""):
    af = (pre + "," if pre else "") + "ebur128=peak=true"
    e = run(["-i", path, "-af", af, "-f", "null", "-"])
    tail = e[e.rfind("Summary:"):] if "Summary:" in e else ""
    i = re.search(r"I:\s+([-\d.]+) LUFS", tail)
    p = re.search(r"Peak:\s+([-\d.]+) dBFS", tail)
    e2 = run(["-i", path, "-af", (pre + "," if pre else "") + "volumedetect", "-f", "null", "-"])
    mean = float(re.search(r"mean_volume: ([-\d.]+) dB", e2).group(1))
    peak = float(re.search(r"max_volume: ([-\d.]+) dB", e2).group(1))
    lufs = float(i.group(1)) if i and float(i.group(1)) > -60 else mean - 1.0  # clip trop court : repli RMS
    dur = float(re.search(r"time=(\d+):(\d+):([\d.]+)", e2[e2.rfind("time="):]).group(3)) if "time=" in e2 else 0
    return lufs, peak, dur


def process(src, dst):
    trim = "silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.02"
    lufs, peak, dur = measure(src, trim)
    gain = min(TARGET - lufs, (CEIL - peak) + MAX_LIMITING, 24.0)
    fade = 0.30 if dur >= 1.5 else max(0.05, dur * 0.12)
    af = (f"{trim},volume={gain:.2f}dB,alimiter=limit={10 ** (CEIL / 20):.3f}:attack=3:release=60:level=false,"
          f"afade=t=in:d=0.008,afade=t=out:st={max(0.0, dur - fade):.3f}:d={fade:.3f}")
    tmp = dst + ".tmp.ogg"
    run(["-y", "-i", src, "-af", af, "-c:a", "libvorbis", "-q:a", "5", "-ar", "44100", tmp])
    if not os.path.exists(tmp) or os.path.getsize(tmp) < 1500:
        raise RuntimeError("encodage raté : " + src)
    os.replace(tmp, dst)
    l2, p2, d2 = measure(dst)
    return lufs, gain, l2, p2, d2


for folder in sys.argv[1:]:
    base = os.path.join(ROOT, folder)
    out = []
    for dp, _, fs in os.walk(base):
        for f in sorted(fs):
            if not f.lower().endswith(".ogg"):
                continue
            dst = os.path.join(dp, f)
            bak = os.path.join(BACKUP, os.path.relpath(dst, ROOT))
            if not os.path.exists(bak):
                os.makedirs(os.path.dirname(bak), exist_ok=True)
                shutil.copy2(dst, bak)
            lufs, gain, l2, p2, d2 = process(bak, dst)
            out.append(l2)
            print(f"{os.path.relpath(dst, base):32s} {lufs:6.1f} LUFS  gain {gain:+5.1f} dB -> {l2:6.1f} LUFS  crête {p2:5.1f} dB  {d2:4.2f}s")
    if out:
        print(f"== {folder}: {len(out)} fichiers, de {min(out):.1f} à {max(out):.1f} LUFS (écart {max(out) - min(out):.1f} dB)")
