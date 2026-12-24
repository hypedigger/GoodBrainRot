"""Render concert previews (ogg) with the very code that plays them on stage.

Decodes the bundled samples with ffmpeg, runs ConcertBandTest.render_previews (a simulated child plays, hesitates once
and hits one wrong key) and encodes the result.

    python scripts/render_concert.py piano:ode xylophone:jingle --out .tmp/concert
"""
import argparse
import os
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app/src/main/assets"


def raw(src: Path, dst: Path) -> None:
    if dst.exists():
        return
    dst.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(src), "-t", "5", "-ac", "1", "-ar", "44100", "-f", "s16le", str(dst)], check=True)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("songs", nargs="*", default=["piano:ode", "xylophone:jingle"])
    ap.add_argument("--out", type=Path, default=ROOT / ".tmp/concert")
    ap.add_argument("--gradle", type=str.split, help="command to run instead of the Gradle wrapper")
    a = ap.parse_args()
    pcm = ROOT / ".tmp/concert_pcm"
    for d in ("instruments/piano", "instruments/xylophone", "instruments/bass", "instruments/nylon", "kits/electro", "kits/hiphop"):
        for f in sorted((ASSETS / d).glob("*.ogg")):
            raw(f, pcm / d / (f.stem + ".raw"))
    raw(ROOT / "app/src/main/res/raw/sfx_vv_applause.ogg", pcm / "applause.raw")
    env = dict(os.environ, GBR_CONCERT_PCM=str(pcm), GBR_CONCERT_SONGS=",".join(a.songs))
    gradle = a.gradle or [str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))]
    # --rerun: the environment is not an input Gradle knows about, it would call the task up to date
    subprocess.run([*gradle, ":app:testDebugUnitTest", "--rerun", "--tests", "*ConcertBandTest.render_previews", "-q"], cwd=ROOT, env=env, check=True)
    a.out.mkdir(parents=True, exist_ok=True)
    for s in a.songs:
        name = s.replace(":", "_")
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(pcm / f"{name}.wav"), "-c:a", "libvorbis", "-q:a", "6", str(a.out / f"{name}.ogg")], check=True)
        print(a.out / f"{name}.ogg")


if __name__ == "__main__":
    main()
