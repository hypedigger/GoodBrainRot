# -*- coding: utf-8 -*-
"""
GoodBrainRot — manifeste de mise à jour incrémentielle d'un APK (lu par l'appli :updater).

Écrit à côté de l'APK (ou dans --out, avec une copie de l'APK) :
  <nom>.json          en-tête léger : version, paquet, certificat, taille et SHA-256 de l'APK, nouveautés
  <nom>.segments.gz   la carte de l'APK : la liste ordonnée de segments qui couvre chacun de ses octets

Carte (JSON compressé) : {"format":1, "cut":262144, "segments":[...], "small":"..."}
  [longueur, "empreinte"]  un morceau du contenu d'une entrée zip (coupée tous les `cut` octets depuis son début) ;
                           empreinte = 12 premiers octets du SHA-256, en base64. L'Updater le reprend dans l'appli
                           installée s'il l'a déjà, où qu'il soit, sinon il le télécharge.
  [longueur]               la suite des octets de `small` (base64 de zlib) : en-têtes zip, alignement, bloc de
                           signature, table des matières. Ils changent à chaque version et sont éparpillés dans
                           l'APK : les joindre ici évite des milliers de petites requêtes.
L'APK reconstruit est identique à l'octet près ; l'Updater vérifie le SHA-256 complet avant d'installer.

Usage : python scripts/make_update_manifest.py <apk> [--out DOSSIER] [--name GoodBrainRot] [--notes CHANGELOG.md]
"""
import argparse, base64, gzip, hashlib, json, os, re, shutil, struct, subprocess, sys, zlib

FORMAT = 1
CUT = 256 * 1024
SMALL = 64          # contenu trop petit pour mériter une empreinte
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


# --- lecture de l'APK -------------------------------------------------------------------------------------------------

def central_directory(apk):
    """(début de la table, [(position de l'en-tête local, taille compressée, nom)]) triés par position."""
    eocd = apk.rfind(b"PK\x05\x06", max(0, len(apk) - 65557))
    if eocd < 0:
        raise ValueError("not a zip file")
    count, _, start = struct.unpack_from("<HII", apk, eocd + 10)
    entries, p = [], start
    for _ in range(count):
        if apk[p:p + 4] != b"PK\x01\x02":
            raise ValueError("bad central directory")
        csize, = struct.unpack_from("<I", apk, p + 20)
        n, m, k = struct.unpack_from("<HHH", apk, p + 28)
        lho, = struct.unpack_from("<I", apk, p + 42)
        entries.append((lho, csize, apk[p + 46:p + 46 + n].decode("utf-8")))
        p += 46 + n + m + k
    return start, sorted(entries)


def signing_certificate(apk):
    """SHA-256 (hexa) du certificat du premier signataire (schémas v3.1, v3 ou v2)."""
    start, _ = central_directory(apk)
    if apk[start - 16:start] != b"APK Sig Block 42":
        return None
    size, = struct.unpack_from("<Q", apk, start - 24)
    p, end, blocks = start - size, start - 24, {}
    while p < end:
        n, kind = struct.unpack_from("<QI", apk, p)
        blocks[kind] = apk[p + 12:p + 8 + n]
        p += 8 + n

    def chunk(b, at=0):
        n, = struct.unpack_from("<I", b, at)
        return b[at + 4:at + 4 + n], at + 4 + n

    for kind in (0x1B93AD61, 0xF05368C0, 0x7109871A):
        if kind in blocks:
            signed, _ = chunk(chunk(chunk(blocks[kind])[0])[0])     # signataires > 1er signataire > données signées
            _, after_digests = chunk(signed)
            certs, _ = chunk(signed, after_digests)
            return hashlib.sha256(chunk(certs)[0]).hexdigest()
    return None


def segments(apk, cut=CUT):
    """Découpe l'APK : liste [longueur, empreinte] ou [longueur], et octets joints des segments sans empreinte."""
    start, entries = central_directory(apk)
    out, small, done = [], bytearray(), 0

    def join(upto):
        nonlocal done
        if upto > done:
            small.extend(apk[done:upto])
            if out and len(out[-1]) == 1:
                out[-1][0] += upto - done
            else:
                out.append([upto - done])
            done = upto

    for lho, csize, name in entries:
        n, m = struct.unpack_from("<HH", apk, lho + 26)
        data = lho + 30 + n + m
        if lho < done or data + csize > start:
            raise ValueError("overlapping zip entries: " + name)
        if csize <= SMALL:
            continue
        join(data)
        while done < data + csize:
            n = min(cut, data + csize - done)
            out.append([n, short_hash(apk[done:done + n])])
            done += n
    join(len(apk))
    return out, bytes(small)


def short_hash(b):
    return base64.b64encode(hashlib.sha256(b).digest()[:12]).decode()


# --- informations de version ------------------------------------------------------------------------------------------

def sdk_dir():
    for env in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(env):
            return os.environ[env]
    props = os.path.join(ROOT, "local.properties")
    if os.path.exists(props):
        m = re.search(r"^sdk\.dir=(.*)$", open(props, encoding="utf-8").read(), re.M)
        if m:
            return m.group(1).strip().replace("\\:", ":").replace("\\\\", "\\")
    sys.exit("Android SDK not found (ANDROID_HOME or local.properties)")


def badging(path):
    """(paquet, versionCode, versionName, minSdk) lus dans l'APK lui-même."""
    tools = os.path.join(sdk_dir(), "build-tools")
    exe = "aapt2.exe" if os.name == "nt" else "aapt2"
    found = [os.path.join(tools, v, exe) for v in os.listdir(tools) if os.path.exists(os.path.join(tools, v, exe))]
    if not found:
        sys.exit("aapt2 not found in the SDK build-tools")
    best = max(found, key=lambda p: [int(x) for x in re.findall(r"\d+", os.path.basename(os.path.dirname(p)))])
    txt = subprocess.run([best, "dump", "badging", path], capture_output=True, check=True).stdout.decode("utf-8", "replace")
    m = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'", txt)
    sdk = re.search(r"(?:minSdkVersion|sdkVersion):'(\d+)'", txt)
    return m.group(1), int(m.group(2)), m.group(3), int(sdk.group(1)) if sdk else 1


def release_notes(path, version, limit=1800):
    """La première entrée du CHANGELOG (sans son titre). Avertit si elle ne parle pas de cette version."""
    parts = re.split(r"^## +", open(path, encoding="utf-8").read(), flags=re.M)
    if len(parts) < 2:
        return ""
    title, _, body = parts[1].partition("\n")
    if version not in title:
        print(f"WARNING: the top CHANGELOG entry is « {title.strip()} », the APK is {version}", file=sys.stderr)
    kept, total = [], 0
    for line in body.strip().splitlines():
        if total + len(line) > limit and kept:
            break
        kept.append(line.rstrip())
        total += len(line)
    return "\n".join(kept)


# --- écriture ---------------------------------------------------------------------------------------------------------

def write_atomic(path, data):
    with open(path + ".tmp", "wb") as f:
        f.write(data)
    os.replace(path + ".tmp", path)


def make(apk_path, out_dir=None, name=None, notes_path=None, notes=None, notes_in=None):
    """notes : texte des nouveautés (sinon tiré de notes_path) ; notes_in : traductions {code de langue: texte}.
    Écrit les deux fichiers (et copie l'APK si out_dir est donné). Renvoie l'en-tête."""
    apk = open(apk_path, "rb").read()
    package, code, version, min_sdk = badging(apk_path)
    name = name or os.path.splitext(os.path.basename(apk_path))[0]
    folder = out_dir or os.path.dirname(os.path.abspath(apk_path))
    os.makedirs(folder, exist_ok=True)

    segs, small = segments(apk)
    assert sum(s[0] for s in segs) == len(apk)
    carte = json.dumps({"format": FORMAT, "cut": CUT, "segments": segs,
                        "small": base64.b64encode(zlib.compress(small, 9)).decode()}, separators=(",", ":"))
    packed = gzip.compress(carte.encode(), 9, mtime=0)
    head = {
        "format": FORMAT,
        "package": package, "versionCode": code, "versionName": version, "minSdk": min_sdk,
        "certSha256": signing_certificate(apk),
        "apk": {"file": name + ".apk", "size": len(apk), "sha256": hashlib.sha256(apk).hexdigest()},
        "segments": {"file": name + ".segments.gz", "size": len(packed), "sha256": hashlib.sha256(packed).hexdigest()},
        "notes": notes if notes is not None else release_notes(notes_path, version) if notes_path else "",
    }
    if notes_in:
        head["notesIn"] = notes_in
    # l'en-tête en dernier : tant qu'il n'est pas remplacé, l'Updater voit encore l'ancienne version
    if out_dir:
        shutil.copyfile(apk_path, os.path.join(folder, name + ".apk.tmp"))
        os.replace(os.path.join(folder, name + ".apk.tmp"), os.path.join(folder, name + ".apk"))
    write_atomic(os.path.join(folder, name + ".segments.gz"), packed)
    write_atomic(os.path.join(folder, name + ".json"), json.dumps(head, ensure_ascii=False, indent=1).encode("utf-8"))
    return head


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    ap = argparse.ArgumentParser(description="Incremental update manifest for an APK")
    ap.add_argument("apk")
    ap.add_argument("--out", help="folder to publish to (the APK is copied there); default: next to the APK")
    ap.add_argument("--name", help="base name of the published files; default: the APK's own name")
    ap.add_argument("--notes", help="CHANGELOG whose top entry becomes the release notes")
    a = ap.parse_args()
    h = make(a.apk, a.out, a.name, a.notes)
    print(f"{h['package']} {h['versionName']} ({h['versionCode']}) : APK {h['apk']['size'] / 1e6:.1f} MB, "
          f"map {h['segments']['size'] / 1e3:.0f} kB, cert {(h['certSha256'] or 'UNSIGNED')[:16]}")
