"""Render concert previews (mp3) with the very code that plays them on stage.

Decodes the bundled samples with ffmpeg, runs ConcertBandTest.render_previews (a simulated child plays) and encodes the
result. The colour of the band (BRUSHES, PICNIC, NIGHT) is optional: each song has its own.

    python scripts/render_concert.py piano:ode xylophone:jingle:PICNIC --out .tmp/concert [--slip] [--stems]
"""
import argparse
import os
import subprocess
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app/src/main/assets/concert"


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("songs", nargs="*", default=["piano:ode", "xylophone:jingle"])
    ap.add_argument("--out", type=Path, default=ROOT / ".tmp/concert")
    ap.add_argument("--slip", action="store_true", help="the child hesitates once and hits one wrong key")
    ap.add_argument("--stems", action="store_true", help="also write each section alone (wav), to measure the balance")
    ap.add_argument("--gradle", type=str.split, help="command to run instead of the Gradle wrapper")
    a = ap.parse_args()
    a.out = a.out.resolve(); wav = a.out / "samples"

    def decode(src: Path) -> None:
        dst = wav / src.relative_to(ASSETS).with_suffix(".wav")
        if not dst.exists() or dst.stat().st_mtime < src.stat().st_mtime:
            dst.parent.mkdir(parents=True, exist_ok=True)
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(src), "-c:a", "pcm_s16le", str(dst)], check=True)
    with ThreadPoolExecutor(8) as ex:
        list(ex.map(decode, ASSETS.rglob("*.ogg")))
    env = dict(os.environ, GBR_CONCERT_WAV=str(wav), GBR_CONCERT_SONGS=",".join(a.songs), GBR_CONCERT_SLIP=str(int(a.slip)), GBR_CONCERT_STEMS=str(int(a.stems)))
    gradle = a.gradle or [str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))]
    # --rerun: the environment is not an input Gradle knows about, it would call the task up to date
    subprocess.run([*gradle, ":app:testDebugUnitTest", "--rerun", "--tests", "*ConcertBandTest.render_previews", "-q"], cwd=ROOT, env=env, check=True)
    for s in a.songs:
        name = s.replace(":", "_").lower()
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(a.out / f"{name}.wav"), "-c:a", "libmp3lame", "-b:a", "192k", str(a.out / f"{name}.mp3")], check=True)
        print(a.out / f"{name}.mp3")


if __name__ == "__main__":
    main()
