# -*- coding: utf-8 -*-
"""
GoodBrainRot — prépare (et, seulement avec --publish, publie) une Release GitHub pour l'appli Updater.

Sans option, c'est un essai à blanc : compile les variantes « public », fabrique les manifestes, vérifie tout et liste
les fichiers qui seraient envoyés, dans build/update/release/. Rien ne sort du PC.

Vérifications, chacune bloquante : signature valide au nom de CN=hypedigger et identique pour les deux APK ; aucun son
non redistribuable, ni sous son nom ni sous un autre ; GoodBrainRot toujours sans accès au réseau ; pas d'APK de debug.

Usage : python scripts/publish_release.py                                  essai à blanc
        python scripts/publish_release.py --publish --notes NOTES.md       crée la Release vX.YY (notes en anglais)
        --notes-in it=NOTES.it.md : nouveautés dans une autre langue, montrées par l'Updater (français : CHANGELOG)
        --no-build : reprend les APK déjà compilés
"""
import argparse, os, re, shutil, subprocess, sys, zipfile, zlib
from make_update_manifest import ROOT, make, release_notes, sdk_dir
from publish_pc import apk, gradle

OUT = os.path.join(ROOT, "build", "update", "release")
OWNER = "CN=hypedigger"
ACCOUNT = "hypedigger"
APP_PERMISSIONS = {"android.permission.VIBRATE"}       # GoodBrainRot est hors ligne : toute autre permission bloque
FORBIDDEN = [f"assets/sounds/{n}.ogg" for n in ("cow", "goat", "hen", "horse", "sheep", "rooster")]
NAMES = [f"{n}.{e}" for n in ("GoodBrainRot", "GoodBrainRot-Updater") for e in ("apk", "json", "segments.gz")]


def fail(message):
    sys.exit("STOP: " + message)


def tool(*parts):
    tools = os.path.join(sdk_dir(), "build-tools")
    for v in sorted(os.listdir(tools), key=lambda n: [int(x) for x in re.findall(r"\d+", n)], reverse=True):
        p = os.path.join(tools, v, *parts)
        if os.path.exists(p):
            return p
    fail(f"{parts[-1]} not found in the Android SDK")


def output(*cmd):
    r = subprocess.run(cmd, capture_output=True)
    if r.returncode:
        fail(f"{os.path.basename(cmd[0])} failed:\n" + (r.stdout + r.stderr).decode("utf-8", "replace"))
    return r.stdout.decode("utf-8", "replace")


def certificate(path):
    """Empreinte du certificat, après vérification de la signature et du nom."""
    java = os.path.join(os.environ["JAVA_HOME"], "bin", "java") if os.environ.get("JAVA_HOME") else shutil.which("java")
    if not java:
        fail("Java not found (JAVA_HOME)")
    txt = output(java, "-jar", tool("lib", "apksigner.jar"), "verify", "--print-certs", path)
    names = re.findall(r"certificate DN: (.*)", txt)
    digests = re.findall(r"certificate SHA-256 digest: ([0-9a-f]{64})", txt)
    if len(set(digests)) != 1 or any(OWNER not in [x.strip() for x in n.split(",")] for n in names):
        fail(f"{os.path.basename(path)} is not signed by {OWNER} alone: {names}")
    return digests[0]


def check_app(path):
    with zipfile.ZipFile(path) as z:
        inside = {i.filename: i.CRC for i in z.infolist()}
    named = [n for n in FORBIDDEN if n in inside]
    if named:
        fail("non-redistributable sounds in the APK: " + ", ".join(named))
    crcs = {}
    for n in FORBIDDEN:
        local = os.path.join(ROOT, "app", "src", "main", *n.split("/"))
        if os.path.exists(local):
            crcs[zlib.crc32(open(local, "rb").read())] = n
    copies = [f"{n} = {crcs[c]}" for n, c in inside.items() if c in crcs]
    if copies:
        fail("non-redistributable sounds under another name: " + ", ".join(copies))
    used = set(re.findall(r"uses-permission: name='([^']+)'", output(tool(aapt()), "dump", "permissions", path)))
    used = {p for p in used if not p.startswith("com.goodbrainrot.app.")}      # permission interne d'AndroidX
    if used - APP_PERMISSIONS:
        fail("unexpected permissions in GoodBrainRot: " + ", ".join(sorted(used - APP_PERMISSIONS)))


def aapt():
    return "aapt2.exe" if os.name == "nt" else "aapt2"


def main():
    ap = argparse.ArgumentParser(description="Prepare a GitHub release (dry run unless --publish)")
    ap.add_argument("--no-build", action="store_true", help="use the APKs already built")
    ap.add_argument("--publish", action="store_true", help="really create the GitHub release")
    ap.add_argument("--notes", help="release notes in English (Markdown file), required with --publish")
    ap.add_argument("--notes-in", action="append", default=[], metavar="LANG=FILE", help="release notes in another language, for the Updater")
    a = ap.parse_args()
    if a.publish and not (a.notes and os.path.exists(a.notes)):
        fail("--publish needs --notes <English release notes file>")
    git = lambda *x: output("git", "-C", ROOT, *x).strip()
    commit = git("rev-parse", "HEAD")
    if a.publish:       # avant la longue compilation
        if git("status", "--porcelain"):
            fail("uncommitted changes")
        if not git("branch", "-r", "--contains", commit):
            fail("the current commit is not pushed")
        token = output("gh", "auth", "token", "--user", ACCOUNT).strip()

    if not a.no_build:
        gradle(":app:assemblePublic", ":updater:assemblePublic")
    app, updater = apk("app", "public"), apk("updater", "public")
    certs = {certificate(app), certificate(updater)}
    if len(certs) != 1:
        fail("the two APKs are not signed with the same key")
    check_app(app)
    for p in (app, updater):
        if "application-debuggable" in output(tool(aapt()), "dump", "badging", p):
            fail(os.path.basename(p) + " is debuggable")

    shutil.rmtree(OUT, ignore_errors=True)
    make(updater, OUT, "GoodBrainRot-Updater")
    read = lambda p: open(p, encoding="utf-8").read().strip()
    version = re.search(r'versionName = "([^"]+)"', read(os.path.join(ROOT, "app", "build.gradle.kts"))).group(1)
    translated = {"fr": release_notes(os.path.join(ROOT, "CHANGELOG.md"), version)}
    translated.update((lang, read(p)) for lang, _, p in (x.partition("=") for x in a.notes_in))
    head = make(app, OUT, "GoodBrainRot", notes=read(a.notes) if a.notes else "", notes_in=translated)
    if {head["certSha256"]} != certs:
        fail("the manifest and apksigner disagree on the certificate")

    tag = "v" + head["versionName"]
    files = [os.path.join(OUT, n) for n in NAMES]
    print(f"Release {tag} (versionCode {head['versionCode']}), signed by {OWNER}, certificate {head['certSha256'][:16]}…")
    print("Checks passed: signature, no forbidden sound, no network permission, not debuggable")
    for f in files:
        print(f"  {os.path.getsize(f) / 1e6:9.3f} MB  {os.path.relpath(f, ROOT)}")

    if not a.publish:
        print("\nDry run: nothing was uploaded. Publish with --publish --notes <file>.")
        return
    subprocess.run(["gh", "release", "create", tag, *files, "--target", commit, "--title", f"GoodBrainRot {head['versionName']}",
                    "--notes-file", a.notes], cwd=ROOT, check=True, env=dict(os.environ, GH_TOKEN=token))


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    main()
