# -*- coding: utf-8 -*-
"""Équilibre les samples des pads (assets/kits/<kit>/*.wav) : chaque son est ramené à une crête cible
selon sa famille (grosse caisse et caisse claire devant, cymbales en retrait), au lieu de niveaux au hasard
(le charleston était 12 dB sous le reste). Originaux copiés une fois dans .tmp/audio_orig/kits/.
ffmpeg : variable d'environnement FFMPEG, sinon « ffmpeg » dans le PATH.   python scripts/normalize_kits.py
"""
import os, re, shutil, subprocess

FF = os.environ.get("FFMPEG", "ffmpeg")
ROOT, BACKUP = "app/src/main/assets/kits", ".tmp/audio_orig/kits"
PEAK = {"hat": -6.0, "openhat": -6.0, "crash": -6.0, "ride": -6.0,
        "cowbell": -4.0, "rim": -4.0, "blip": -4.0, "zap": -4.0, "laser": -4.0, "sweep": -4.0}
DEFAULT = -1.5  # kick, 808, snare, clap, tom, bass, stab, perc


def run(args):
    return subprocess.run([FF, "-hide_banner", "-nostdin"] + args, capture_output=True, text=True,
                          timeout=60, encoding="utf-8", errors="replace").stderr


for dp, _, fs in os.walk(ROOT):
    for f in sorted(fs):
        if not f.lower().endswith(".wav"):
            continue
        dst = os.path.join(dp, f)
        bak = os.path.join(BACKUP, os.path.relpath(dst, ROOT))
        if not os.path.exists(bak):
            os.makedirs(os.path.dirname(bak), exist_ok=True)
            shutil.copy2(dst, bak)
        peak = float(re.search(r"max_volume: ([-\d.]+) dB", run(["-i", bak, "-af", "volumedetect", "-f", "null", "-"])).group(1))
        gain = PEAK.get(os.path.splitext(f)[0], DEFAULT) - peak
        tmp = dst + ".tmp.wav"
        run(["-y", "-i", bak, "-af", f"volume={gain:.2f}dB", "-c:a", "pcm_s16le", tmp])
        if os.path.exists(tmp) and os.path.getsize(tmp) > 200:
            os.replace(tmp, dst)
            print(f"{os.path.relpath(dst, ROOT):22s} crête {peak:6.1f} dB  gain {gain:+5.1f} dB")
