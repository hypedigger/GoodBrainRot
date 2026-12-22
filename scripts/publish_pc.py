# -*- coding: utf-8 -*-
"""
GoodBrainRot — prépare une version de test pour la source « PC » de l'appli Updater.

Compile :app et :updater en « light » (clé de debug : s'installe par-dessus l'appli debug sans perdre les scores) et
range l'APK, sa carte et son manifeste dans build/update/pc/, que le serveur local expose sous /update/.

Usage : python scripts/publish_pc.py [--no-build]
"""
import os, subprocess, sys
from make_update_manifest import ROOT, make

OUT = os.path.join(ROOT, "build", "update", "pc")


def gradle(*tasks):
    wrapper = os.path.join(ROOT, "gradlew.bat" if os.name == "nt" else "gradlew")
    subprocess.run([wrapper, *tasks, "--console=plain", "-q"], cwd=ROOT, check=True)


def apk(module, variant):
    return os.path.join(ROOT, module, "build", "outputs", "apk", variant, f"{module}-{variant}.apk")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    if "--no-build" not in sys.argv:
        gradle(":app:assembleLight", ":updater:assembleLight")
    up = make(apk("updater", "light"), OUT, "GoodBrainRot-Updater")
    app = make(apk("app", "light"), OUT, "GoodBrainRot", os.path.join(ROOT, "CHANGELOG.md"))
    print(f"GoodBrainRot {app['versionName']} ({app['apk']['size'] / 1e6:.1f} MB), "
          f"Updater {up['versionName']} ({up['apk']['size'] / 1e3:.0f} kB) -> {OUT}")
