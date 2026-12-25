# -*- coding: utf-8 -*-
"""
Voix de l'appli : fabrique un petit fichier son par texte prononcé (assets/voice/<langue>/).

L'appli ne dit que des textes connus à l'avance (scripts/voice_utterances.json, produit par
make_voice_list.py). Au lieu de la synthèse vocale du téléphone, on les fait dire une fois pour toutes par
un moteur neuronal qui clone une voix de référence (Qwen3-TTS 12Hz 1.7B Base, licence Apache-2.0), on
contrôle chaque prise, on la met au niveau et on l'encode pour Android. Tout se passe sur la machine locale,
sans réseau ; ni le modèle ni les références ni les prises brutes ne sont dans le dépôt.

Étapes (reprenables : ce qui est déjà fait est sauté) :
    generate   une ou plusieurs prises par texte, tant que les contrôles ne passent pas
    reroll     reprend les prises dont la durée s'écarte trop de la tendance de leur langue
    encode     mise au niveau (LUFS, mesuré par ffmpeg ebur128) puis Ogg Vorbis mono dans assets/voice/,
               et assets/voice/<langue>/index.txt (liste des fichiers, lue par audio/Tts.kt)
    report     statistiques et liste des prises encore douteuses (dossier de travail)
    listen     fichiers d'écoute par langue (les cas difficiles d'abord) + liste de ce qui est dit

Contrôles d'une prise (personne n'écoute 3 000 fichiers) : durée plausible pour la longueur du texte, pas de
long silence au milieu, pas de saturation, pas de prise vide ; chaque texte est dit au moins DEUX fois avec des
tirages différents, et deux prises doivent concorder en durée et en contenu (écart entre leurs MFCC alignés) :
un moteur qui bafouille ne bafouille pas deux fois pareil. Faute de reconnaissance vocale hors ligne, une
prononciation fausse mais répétée à l'identique ne serait pas détectée.
Les acclamations (voix « arcade » et « gospel ») : plusieurs candidates, on garde la plus énergique dans la bonne durée.

Dépendances : numpy, soundfile, torch, qwen-tts (pour generate/reroll), ffmpeg dans le PATH.

Usage (depuis la racine du dépôt, avec le Python de l'environnement où qwen-tts est installé) :
    python scripts/make_voice_clips.py generate --model CHEMIN_DU_MODELE \\
        --ref soft=REFS/soft.wav --ref arcade=REFS/arcade.wav
    python scripts/make_voice_clips.py reroll   --model … --ref …
    python scripts/make_voice_clips.py encode
    python scripts/make_voice_clips.py report
    python scripts/make_voice_clips.py listen --out DOSSIER

    --model   dossier local du modèle (ou variable GBR_TTS_MODEL) ; charger par chemin local, pas par nom :
              avec le nom, le tokenizer tente un appel réseau qui échoue hors ligne
    --ref     voix=fichier.wav ; le texte exact de la référence est lu dans fichier.txt, à côté
              (voix=fichier.wav,xvec : ne garder que le timbre, pour une référence trop courte ; essayé pour
              la voix gospel, 1,8 s : même ressemblance de timbre que le clonage direct mais voix bien plus grave
              et posée, donc le clonage direct a été retenu)
    --work    dossier de travail ignoré par git (défaut : donnees_locales/voice)
    --langs   sous-ensemble de langues (défaut : toutes) ; --voices idem ; --limit N pour un essai
    --missing seulement les textes sans clip dans l'appli : à utiliser pour tout ajout, sinon tout est redit
"""
import argparse
import json
import math
import os
import re
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np
import soundfile as sf

ROOT = Path(__file__).resolve().parent.parent
LIST = ROOT / "scripts" / "voice_utterances.json"
ASSETS = ROOT / "app" / "src" / "main" / "assets" / "voice"

SR = 24000                        # fréquence de sortie du moteur
TARGET_LUFS = -16.0               # même zone que les cris d'animaux (chien -16,0, lion -16,2)
CEILING = 10 ** (-1.0 / 20.0)     # plafond de crête, -1 dBFS
VORBIS_Q = "2"
LANG_NAMES = {"en": "English", "fr": "French", "it": "Italian", "es": "Spanish", "ru": "Russian"}
PREFIX = {"soft": "s", "arcade": "a", "gospel": "g", "papa": "p", "ask": "q", "card": "k"}     # assets/voice/<langue>/<préfixe>_<clé>.ogg (même convention dans Tts.kt)
GENTLE = {"soft", "ask", "card", "papa"}     # voix posées : consensus entre deux prises (les autres sont des acclamations)
BATCH = 32
CHUNK = 192                       # textes par tranche (une tranche finit toutes ses prises avant la suivante)
TOKENS_PER_S = 12.5               # le codec du moteur : 12,5 trames par seconde


# ----------------------------------------------------------------------------------------------------------
# Mesures sur une prise
# ----------------------------------------------------------------------------------------------------------

def letters_of(say):
    return sum(1 for ch in say if ch.isalnum())


def bounds(item):
    """Durée plausible (s) de la prise une fois les silences coupés, d'après le nombre de lettres à dire."""
    n = letters_of(item["say"])
    if item["kind"] == "cheer":
        return 0.45, 1.9
    return 0.16 + n / 30.0, 0.75 + n / 7.5


def envelope(x, win=0.010):
    n = max(1, int(SR * win))
    k = len(x) // n
    if k == 0:
        return np.zeros(1, dtype=np.float32), n
    return np.sqrt((x[:k * n].reshape(k, n) ** 2).mean(axis=1) + 1e-12), n


def trim(x):
    """Coupe les silences de début et de fin, avec de courts fondus. Renvoie (prise, plus long silence interne)."""
    x = np.asarray(x, dtype=np.float32).reshape(-1)
    env, n = envelope(x)
    peak = float(env.max())
    if peak < 1e-4:
        return np.zeros(0, dtype=np.float32), 0.0
    thr = max(peak * 10 ** (-38 / 20.0), 0.0015)
    on = np.where(env > thr)[0]
    a = max(0, on[0] * n - int(0.025 * SR))
    b = min(len(x), (on[-1] + 1) * n + int(0.090 * SR))
    y = x[a:b].copy()
    fi, fo = int(0.008 * SR), int(0.040 * SR)
    if len(y) > fi + fo:
        y[:fi] *= np.linspace(0.0, 1.0, fi, dtype=np.float32)
        y[-fo:] *= np.linspace(1.0, 0.0, fo, dtype=np.float32)
    quiet = (env[on[0]:on[-1] + 1] <= thr).astype(np.int8)       # plus long silence entre le début et la fin
    longest = run = 0
    for q in quiet:
        run = run + 1 if q else 0
        longest = max(longest, run)
    return y, longest * n / SR


def check(item, take):
    """Renvoie (ok, mesures) pour une prise brute."""
    y, gap = trim(take)
    dur = len(y) / SR
    lo, hi = bounds(item)
    peak = float(np.max(np.abs(y))) if len(y) else 0.0
    rms = float(np.sqrt((y ** 2).mean())) if len(y) else 0.0
    loud = np.sort(np.abs(y))[int(0.5 * len(y)):] if len(y) else np.zeros(1)      # énergie de la moitié la plus forte
    max_gap = 0.70 if item["kind"] == "prompt" else 0.45
    why = []
    if dur < lo:
        why.append("trop courte")
    if dur > hi:
        why.append("trop longue")
    if gap > max_gap:
        why.append("silence au milieu")
    if peak < 0.03:
        why.append("vide")
    if peak > 0.999:
        why.append("saturée")
    return not why, {"dur": round(dur, 3), "gap": round(gap, 3), "peak": round(peak, 3), "rms": round(rms, 4),
                     "rms_raw": round(float(np.sqrt((loud ** 2).mean())), 4), "why": why}, y


# ----------------------------------------------------------------------------------------------------------
# État (reprise) et fichiers
# ----------------------------------------------------------------------------------------------------------

class Work:
    def __init__(self, folder):
        self.dir = Path(folder)
        (self.dir / "raw").mkdir(parents=True, exist_ok=True)
        self.state_path = self.dir / "state.json"
        self.state = json.loads(self.state_path.read_text(encoding="utf-8")) if self.state_path.exists() else {}

    @staticmethod
    def ident(item):
        return f"{item['lang']}/{PREFIX[item['voice']]}_{item['key']}"

    def raw(self, item):
        p = self.dir / "raw" / (self.ident(item) + ".wav")
        p.parent.mkdir(parents=True, exist_ok=True)
        return p

    def done(self, item):
        st = self.state.get(self.ident(item))
        return bool(st) and st.get("say") == item["say"] and st.get("dur", 0) > 0 and self.raw(item).exists()

    def save(self):
        tmp = self.state_path.with_suffix(".tmp")
        tmp.write_text(json.dumps(self.state, ensure_ascii=False, indent=0), encoding="utf-8")
        os.replace(tmp, self.state_path)


def read_list():
    """La liste des textes, chacun avec la clé de son fichier (même calcul que l'appli)."""
    sys.path.insert(0, str(Path(__file__).resolve().parent))
    from make_voice_list import key_of
    items = json.loads(LIST.read_text(encoding="utf-8"))
    for e in items:
        e["key"] = key_of(e["text"])
    return items


def load_items(args):
    items = read_list()
    if args.missing:
        items = [e for e in items if not (ASSETS / (Work.ident(e) + ".ogg")).exists()]
    if args.langs:
        items = [e for e in items if e["lang"] in args.langs]
    if args.voices:
        items = [e for e in items if e["voice"] in args.voices]
    if args.only:
        pat = re.compile(args.only)
        items = [e for e in items if pat.search(e["text"])]
    if args.limit:
        keep, count = [], {}
        for e in items:
            k = (e["lang"], e["voice"], e["kind"])
            count[k] = count.get(k, 0) + 1
            if count[k] <= args.limit:
                keep.append(e)
        items = keep
    return items


# ----------------------------------------------------------------------------------------------------------
# Génération
# ----------------------------------------------------------------------------------------------------------

class Engine:
    """Le moteur vocal. On passe par les mêmes étapes que `generate_voice_clone` de qwen-tts, à une différence
    près : au décodage, la bibliothèque rejoue TOUTE la référence devant chaque prise (10 s de son pour un mot
    d'une seconde, d'où des minutes par lot et une mémoire vidéo qui déborde). Quelques secondes de référence
    suffisent comme élan : le résultat est le même à l'oreille (corrélation 0,98 à 0,996 avec le décodage complet)."""

    CONTEXT = 50          # trames de référence rejouées devant la prise (4 s)
    DECODE_BATCH = 8

    def __init__(self, args):
        import torch
        from qwen_tts import Qwen3TTSModel
        self.torch = torch
        model = args.model or os.environ.get("GBR_TTS_MODEL")
        if not model:
            sys.exit("--model (ou GBR_TTS_MODEL) : dossier local du modèle Qwen3-TTS 12Hz 1.7B Base")
        self.tts = Qwen3TTSModel.from_pretrained(model, device_map="cuda:0", dtype=torch.bfloat16)
        self.prompts, self.ref_emb = {}, {}
        for spec in args.ref or []:
            self.add_ref(*spec.split("=", 1))

    def add_ref(self, voice, path):
        """Enregistre une voix de référence (« fichier.wav,xvec » : timbre seul, sans rejouer la référence)."""
        xvec = path.endswith(",xvec")
        path = path[:-5] if xvec else path
        wav, sr = sf.read(path, dtype="float32")
        if wav.ndim > 1:
            wav = wav.mean(axis=1)
        assert sr == SR, f"référence à {SR} Hz attendue : {path}"
        text = Path(path).with_suffix(".txt").read_text(encoding="utf-8").strip()
        self.prompts[voice] = self.tts.create_voice_clone_prompt(
            ref_audio=(wav, sr), ref_text=None if xvec else text, x_vector_only_mode=xvec)
        self.ref_emb[voice] = self.embed(wav)

    def embed(self, wav):
        """Empreinte du timbre (encodeur de locuteur du moteur), normée."""
        with self.torch.no_grad():
            e = self.tts.model.extract_speaker_embedding(audio=np.asarray(wav, dtype=np.float32), sr=SR)
        e = e.float().flatten()
        return (e / (e.norm() + 1e-9)).cpu().numpy()

    def similarity(self, voice, wav):
        """Ressemblance de timbre (cosinus, 1 = identique) entre une prise et la référence de sa voix."""
        if len(wav) < SR // 5:
            return 0.0
        return round(float(np.dot(self.embed(wav), self.ref_emb[voice])), 3)

    def say(self, items, seed):
        """Une prise par texte (même langue, même voix)."""
        torch, tts = self.torch, self.tts
        voice, lang = items[0]["voice"], items[0]["lang"]
        if voice not in self.prompts:
            sys.exit(f"--ref {voice}=… manquant")
        n = len(items)
        prompt = self.prompts[voice] * n
        cond = tts._prompt_items_to_voice_clone_prompt(prompt)
        ids = tts._tokenize_texts([tts._build_assistant_text(e["say"]) for e in items])
        ref_ids = [tts._tokenize_texts([tts._build_ref_text(it.ref_text)])[0] if it.ref_text else None for it in prompt]
        longest = max(bounds(e)[1] for e in items)
        kw = tts._merge_generate_kwargs(max_new_tokens=int(math.ceil(TOKENS_PER_S * (longest + 0.4))))
        torch.manual_seed(seed)
        with torch.no_grad():
            codes, _ = tts.model.generate(input_ids=ids, ref_ids=ref_ids, voice_clone_prompt=cond,
                                          languages=[LANG_NAMES[lang]] * n, non_streaming_mode=True, **kw)
            ref_code = cond.get("ref_code", None)
            out = []
            for i in range(0, n, self.DECODE_BATCH):
                dec, lead = [], []
                for j, c in enumerate(codes[i:i + self.DECODE_BATCH]):
                    rc = ref_code[i + j] if ref_code is not None else None
                    k = 0 if rc is None else min(self.CONTEXT, int(rc.shape[0]))
                    dec.append(c if k == 0 else torch.cat([rc[-k:].to(c.device), c], dim=0))
                    lead.append(k)
                wavs, sr = tts.model.speech_tokenizer.decode([{"audio_codes": c} for c in dec])
                assert sr == SR, sr
                for c, w, k in zip(dec, wavs, lead):
                    w = np.asarray(w, dtype=np.float32).reshape(-1)
                    out.append(w[int(k / max(int(c.shape[0]), 1) * len(w)):])
        return out


def mfcc_distance(a, b):
    """Écart entre deux prises du même texte : distance moyenne le long du meilleur alignement (DTW) de leurs
    MFCC normalisés. Deux prises qui disent la même chose sont proches ; un mot de travers les éloigne."""
    try:
        import librosa
    except ImportError:
        return None
    feats = []
    for x in (a, b):
        if len(x) < 2048:
            return None
        m = librosa.feature.mfcc(y=x.astype(np.float32), sr=SR, n_mfcc=13, n_fft=1024, hop_length=240)[1:]
        m = (m - m.mean(axis=1, keepdims=True)) / (m.std(axis=1, keepdims=True) + 1e-6)
        feats.append(m)
    cost, path = librosa.sequence.dtw(X=feats[0], Y=feats[1], metric="euclidean")
    return round(float(cost[-1, -1]) / len(path), 3)


def batches(items):
    groups = {}
    for e in items:
        groups.setdefault((e["lang"], e["voice"]), []).append(e)
    for (_, _), group in sorted(groups.items()):
        group.sort(key=lambda e: letters_of(e["say"]))
        for i in range(0, len(group), BATCH):
            yield group[i:i + BATCH]


def agree(d1, d2):
    return abs(d1 - d2) <= max(0.22, 0.28 * min(d1, d2))


ACCEPT = 2.6      # écart MFCC toléré entre deux prises du même texte (textes différents : 2,7 à 4,4)
RELAXED = 3.0     # après quatre prises valides sans paire assez proche


def pick_soft(ident, takes, audio, cache):
    """Consensus : parmi les prises valides, la paire la plus proche (durées concordantes, écart MFCC faible) ;
    on garde celle des deux qui ressemble le plus à toutes les autres. Renvoie (prise, écart de la paire) ;
    la prise est None tant qu'aucune paire n'est assez proche."""
    ok = [t for t in takes if t["ok"]]
    if len(ok) < 2:
        return None, None

    def dist(a, b):
        k = (ident, min(a["n"], b["n"]), max(a["n"], b["n"]))
        if k not in cache:
            d = mfcc_distance(audio[(ident, a["n"])], audio[(ident, b["n"])])
            cache[k] = 0.0 if d is None else d          # sans librosa : seules les durées comptent
        return cache[k]

    best = None
    for i in range(len(ok)):
        for j in range(i + 1, len(ok)):
            d = dist(ok[i], ok[j])
            if agree(ok[i]["dur"], ok[j]["dur"]) and (best is None or d < best[0]):
                best = (d, ok[i], ok[j])
    if best is None:
        return None, None
    d, a, b = best
    if d > (ACCEPT if len(ok) < 4 else RELAXED):
        return None, d
    med = float(np.median([t["dur"] for t in ok]))

    def apart(t):
        others = [dist(t, o) for o in ok if o is not t and o is not a and o is not b]
        return (float(np.mean(others)) if others else 0.0, abs(t["dur"] - med))

    return min((a, b), key=apart), d


def pick_cheer(item, takes, need):
    """Acclamations : une fois assez de candidates réunies, parmi les prises valides dont le timbre reste proche
    de la référence (à 0,06 de la meilleure), la plus énergique."""
    ok = [t for t in takes if t["ok"] and 0.55 <= t["dur"] <= 1.7]
    if len(takes) < need or not ok:
        return None
    top = max(t.get("sim", 0.0) for t in ok)
    return max((t for t in ok if t.get("sim", 0.0) >= top - 0.06), key=lambda t: t["rms_raw"])


def generate(args, items=None, force=False):
    work = Work(args.work)
    todo = [e for e in (items if items is not None else load_items(args)) if force or not work.done(e)]
    print(f"{len(todo)} textes à dire", flush=True)
    if not todo:
        return
    engine = Engine(args)
    t0 = time.time()
    # par tranches : chaque tranche va au bout de ses prises avant la suivante, pour qu'un arrêt ne perde presque rien
    groups = {}
    for e in todo:
        groups.setdefault((e["lang"], e["voice"]), []).append(e)
    chunks = []
    for _, group in sorted(groups.items()):
        group.sort(key=lambda e: letters_of(e["say"]))
        chunks += [group[i:i + CHUNK] for i in range(0, len(group), CHUNK)]
    seed = args.seed
    for ci, chunk in enumerate(chunks):
        print(f"tranche {ci + 1}/{len(chunks)} : {chunk[0]['lang']} {chunk[0]['voice']} ({len(chunk)} textes) · {time.time() - t0:.0f} s",
              flush=True)
        seed = generate_chunk(args, work, engine, chunk, seed + 1)
    print(f"terminé en {time.time() - t0:.0f} s", flush=True)


def generate_chunk(args, work, engine, todo, seed):
    """Prises successives d'une tranche de textes jusqu'au consensus ; renvoie le dernier tirage utilisé."""
    takes = {work.ident(e): [] for e in todo}      # prises de cette tranche (en mémoire)
    audio, cache = {}, {}
    t0 = time.time()
    for rnd in range(args.rounds):
        pending = [e for e in todo if work.ident(e) in takes]
        if not pending:
            break
        for group in batches(pending):
            seed += 1
            try:
                wavs = engine.say(group, seed)
            except RuntimeError as ex:                     # mémoire vidéo : on retente plus petit au tour suivant
                print("  échec du lot :", str(ex)[:120], flush=True)
                engine.torch.cuda.empty_cache()
                continue
            fresh = []
            for e, w in zip(group, wavs):
                ident = work.ident(e)
                ok, m, y = check(e, w)
                m.update(ok=ok, seed=seed, n=len(takes[ident]))
                takes[ident].append(m)
                audio[(ident, m["n"])] = y
                fresh.append((e, m, y))
                dist = None
                if e["voice"] in GENTLE:
                    best, dist = pick_soft(ident, takes[ident], audio, cache)
                else:
                    m["sim"] = engine.similarity(e["voice"], y) if ok else 0.0
                    best = pick_cheer(e, takes[ident], args.cheer_takes)
                if best is not None:
                    sf.write(work.raw(e), audio[(ident, best["n"])], SR, subtype="PCM_16")
                    work.state[ident] = {"say": e["say"], "text": e["text"], "kind": e["kind"], "takes": len(takes[ident]),
                                         "dur": best["dur"], "rms": best["rms"], "peak": best["peak"], "gap": best["gap"],
                                         "seed": best["seed"], "dist": dist, "sim": best.get("sim"),
                                         "rms_raw": best["rms_raw"], "doubt": ""}
                    for k in [k for k in audio if k[0] == ident]:
                        del audio[k]
                    del takes[ident]
            # repère : l'écart entre deux prises de textes DIFFÉRENTS (voisins dans le lot), pour situer le seuil
            base = work.state.setdefault("_baseline", {}).setdefault(f"{group[0]['lang']}/{group[0]['voice']}", [])
            for (e1, m1, y1), (e2, m2, y2) in zip(fresh[::2], fresh[1::2]):
                if len(base) < 400 and m1["ok"] and m2["ok"] and agree(m1["dur"], m2["dur"]):
                    d = mfcc_distance(y1, y2)
                    if d is not None:
                        base.append(d)
            work.save()
        print(f"  tour {rnd + 1} : reste {len(takes)} · {time.time() - t0:.0f} s", flush=True)
    # ce qui n'a jamais fait consensus : on garde la meilleure prise disponible et on le signale
    for e in todo:
        ident = work.ident(e)
        if ident not in takes:
            continue
        tk = takes[ident]
        ok = [t for t in tk if t["ok"]]
        pool = ok or [t for t in tk if t["dur"] > 0]
        if not pool:
            work.state[ident] = {"say": e["say"], "text": e["text"], "kind": e["kind"], "takes": len(tk), "dur": 0,
                                 "doubt": "aucune prise"}
            continue
        best, dist, doubt = None, None, ""
        if e["voice"] in GENTLE and len(ok) >= 2:
            pairs = [(cache.get((ident, min(a["n"], b["n"]), max(a["n"], b["n"])), 9.0), a, b)
                     for i, a in enumerate(ok) for b in ok[i + 1:]]
            dist, a, b = min(pairs, key=lambda p: p[0])
            best = a
            doubt = f"prises peu concordantes (écart {dist})"
        if best is None:
            lo, hi = bounds(e)
            mid = 0.5 * (lo + hi) if not ok else float(np.median([t["dur"] for t in ok]))
            best = min(pool, key=lambda t: abs(t["dur"] - mid))
            doubt = "une seule prise valide" if ok else "contrôles : " + ", ".join(best["why"])
        sf.write(work.raw(e), audio[(ident, best["n"])], SR, subtype="PCM_16")
        work.state[ident] = {"say": e["say"], "text": e["text"], "kind": e["kind"], "takes": len(tk), "dur": best["dur"],
                             "rms": best["rms"], "peak": best["peak"], "gap": best["gap"], "seed": best["seed"],
                             "dist": dist, "doubt": doubt}
    work.save()
    return seed


# ----------------------------------------------------------------------------------------------------------
# Écarts à la tendance : une prise bien plus longue ou plus courte que ses voisines de même longueur
# ----------------------------------------------------------------------------------------------------------

def trend(work, items):
    """Par (langue, voix) : droite durée = a + b × lettres (médianes robustes) et écart type des résidus relatifs."""
    out = {}
    groups = {}
    for e in items:
        st = work.state.get(work.ident(e))
        if st and st.get("dur", 0) > 0:
            groups.setdefault((e["lang"], e["voice"]), []).append((letters_of(e["say"]), st["dur"]))
    for k, pts in groups.items():
        if len(pts) < 30:
            continue
        n = np.array([p[0] for p in pts], dtype=np.float64)
        d = np.array([p[1] for p in pts], dtype=np.float64)
        b, a = np.polyfit(n, d, 1)
        for _ in range(3):                                   # réajustement sans les points aberrants
            r = d / (a + b * n)
            keep = np.abs(np.log(r)) < 0.35
            if keep.sum() < 20:
                break
            b, a = np.polyfit(n[keep], d[keep], 1)
        out[k] = (float(a), float(b))
    return out


def outliers(work, items, ratio):
    tr = trend(work, items)
    bad = []
    for e in items:
        st = work.state.get(work.ident(e))
        k = (e["lang"], e["voice"])
        if not st or k not in tr or st.get("dur", 0) <= 0:
            continue
        a, b = tr[k]
        expect = a + b * letters_of(e["say"])
        r = st["dur"] / max(expect, 0.05)
        st["ratio"] = round(r, 2)
        if r > ratio or r < 1.0 / ratio:
            bad.append(e)
    return bad


def reroll(args):
    work = Work(args.work)
    items = load_items(args)
    bad = [e for e in outliers(work, items, args.ratio) if e["voice"] in GENTLE]
    bad += [e for e in items if work.state.get(work.ident(e), {}).get("doubt") and e not in bad]
    print(f"{len(bad)} prises à reprendre (écart à la tendance > ×{args.ratio} ou douteuses)", flush=True)
    work.save()
    if not bad:
        return
    before = {work.ident(e): dict(work.state.get(work.ident(e), {})) for e in bad}
    args.seed += 1000 * (1 + int(time.time()) % 50)
    generate(args, items=bad, force=True)
    work = Work(args.work)
    tr = trend(work, items)
    for e in bad:                                            # si la reprise retombe au même endroit, la durée est la bonne
        ident = work.ident(e)
        st, old = work.state.get(ident, {}), before[ident]
        if st.get("dur", 0) > 0 and old.get("dur", 0) > 0 and agree(st["dur"], old["dur"]) and not st.get("doubt"):
            st["confirmed"] = True
    work.save()


# ----------------------------------------------------------------------------------------------------------
# Niveau et encodage
# ----------------------------------------------------------------------------------------------------------

def lufs_of(x, tmp):
    """Niveau intégré (LUFS) mesuré par ffmpeg ebur128 ; la prise est répétée pour dépasser la fenêtre de mesure."""
    reps = max(1, int(math.ceil(3.2 * SR / max(len(x), 1))))
    sf.write(tmp, np.tile(x, reps), SR, subtype="PCM_16")
    err = subprocess.run(["ffmpeg", "-hide_banner", "-nostats", "-i", str(tmp), "-af", "ebur128", "-f", "null", "-"],
                         capture_output=True, text=True, encoding="utf-8", errors="replace").stderr
    m = re.findall(r"I:\s+(-?[\d.]+) LUFS", err)
    return float(m[-1]) if m else None


def soft_limit(x):
    """Écrête en douceur ce qui dépasse le plafond (rare sur de la voix à ce niveau)."""
    knee = 0.8 * CEILING
    a = np.abs(x)
    over = a > knee
    if not over.any():
        return x
    y = x.copy()
    y[over] = np.sign(x[over]) * (knee + (CEILING - knee) * np.tanh((a[over] - knee) / (CEILING - knee)))
    return y


def encode_one(job):
    item, raw, out, tmpdir = job
    x, sr = sf.read(raw, dtype="float32")
    tmp = tmpdir / (out.stem + f"_{item['lang']}.wav")
    cur = lufs_of(x, tmp)
    if cur is None or cur < -60:
        return item, None, "niveau non mesurable"
    y = soft_limit(x * 10 ** ((TARGET_LUFS - cur) / 20.0))
    pad_a, pad_b = np.zeros(int(0.020 * SR), dtype=np.float32), np.zeros(int(0.060 * SR), dtype=np.float32)
    sf.write(tmp, np.concatenate([pad_a, y, pad_b]), SR, subtype="PCM_16")
    out.parent.mkdir(parents=True, exist_ok=True)
    r = subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", str(tmp), "-ac", "1", "-c:a", "libvorbis",
                        "-q:a", VORBIS_Q, "-map_metadata", "-1", "-bitexact", str(out)], capture_output=True, text=True)
    try:
        tmp.unlink()
    except OSError:
        pass
    if r.returncode != 0 or not out.exists():
        return item, None, "encodage : " + r.stderr[-120:]
    return item, round(cur, 1), ""


def write_index():
    """assets/voice/<langue>/index.txt : les fichiers présents (sans extension), un par ligne, triés. L'appli le lit
    une fois au lieu de lister le dossier des assets ; pour une même clé, le préfixe dit quelle voix (s_, a_, g_, p_)."""
    for folder in sorted(p for p in ASSETS.glob("*") if p.is_dir()):
        names = sorted(f.stem for f in folder.glob("*.ogg"))
        (folder / "index.txt").write_text("".join(n + "\n" for n in names), encoding="utf-8", newline="\n")


def encode(args):
    work = Work(args.work)
    items = load_items(args)
    tmpdir = work.dir / "tmp"
    tmpdir.mkdir(exist_ok=True)
    jobs, missing = [], []
    for e in items:
        ident = work.ident(e)
        out = ASSETS / (ident + ".ogg")
        st = work.state.get(ident)
        if not st or not work.raw(e).exists():
            missing.append(e)
            continue
        if out.exists() and st.get("encoded") == st.get("seed") and not args.force:
            continue
        jobs.append((e, work.raw(e), out, tmpdir))
    print(f"{len(jobs)} fichiers à encoder, {len(missing)} textes sans prise", flush=True)
    with ThreadPoolExecutor(max_workers=args.jobs) as pool:
        for i, (e, cur, err) in enumerate(pool.map(encode_one, jobs)):
            st = work.state[work.ident(e)]
            if err:
                print("  ", e["lang"], e["text"], err, flush=True)
                st["doubt"] = (st.get("doubt") or "") + " " + err
            else:
                st["lufs_in"] = cur
                st["encoded"] = st.get("seed")
            if i % 400 == 399:
                work.save()
                print(f"  {i + 1}/{len(jobs)}", flush=True)
    work.save()
    # ménage : un fichier d'assets sans texte correspondant n'a plus lieu d'être
    if not (args.langs or args.voices or args.only or args.limit or args.missing):
        wanted = {work.ident(e) + ".ogg" for e in items}
        for f in ASSETS.glob("*/*.ogg"):
            if f"{f.parent.name}/{f.name}" not in wanted:
                f.unlink()
                print("  retiré :", f.parent.name, f.name)
    write_index()
    total = sum(f.stat().st_size for f in ASSETS.glob("*/*.ogg"))
    print(f"assets/voice : {len(list(ASSETS.glob('*/*.ogg')))} fichiers, {total / 1e6:.1f} Mo", flush=True)


# ----------------------------------------------------------------------------------------------------------
# Rapport et écoute
# ----------------------------------------------------------------------------------------------------------

def report(args):
    work = Work(args.work)
    items = load_items(args)
    bad = {work.ident(e) for e in outliers(work, items, args.ratio)}
    lines, stats = [], {}
    for e in items:
        ident = work.ident(e)
        st = work.state.get(ident)
        s = stats.setdefault((e["lang"], e["voice"]), {"n": 0, "done": 0, "takes": 0, "first": 0, "doubt": 0, "dur": 0.0})
        s["n"] += 1
        if not st or st.get("dur", 0) <= 0:
            lines.append(f"{e['lang']}\t{e['voice']}\t{e['text']}\tPAS DE PRISE")
            s["doubt"] += 1
            continue
        s["done"] += 1
        s["takes"] += st["takes"]
        s["dur"] += st["dur"]
        need = 2 if e["voice"] in GENTLE else args.cheer_takes
        s["first"] += 1 if st["takes"] <= need else 0
        why = st.get("doubt") or ""
        if ident in bad and not st.get("confirmed"):
            why = (why + " ; " if why else "") + f"durée ×{st.get('ratio')} de la tendance"
        if why:
            s["doubt"] += 1
            lines.append(f"{e['lang']}\t{e['voice']}\t{e['text']}\t{st['dur']} s\t{st['takes']} prises\t{why}")
    out = ["langue\tvoix\ttextes\tfaits\tprises\tdu premier coup\tdouteux\tdurée totale (s)"]
    for (lang, voice), s in sorted(stats.items()):
        out.append(f"{lang}\t{voice}\t{s['n']}\t{s['done']}\t{s['takes']}\t{s['first']}\t{s['doubt']}\t{s['dur']:.0f}")
    out += ["", "Prises douteuses :"] + (lines or ["(aucune)"])
    text = "\n".join(out) + "\n"
    (work.dir / "report.tsv").write_text(text, encoding="utf-8")
    print(text)


def listen(args):
    """Par langue : ~40 extraits enchaînés, les cas difficiles d'abord (lettres, chiffres, mots les plus courts, puis
    les consignes les plus longues), lus depuis les fichiers encodés ; et les acclamations à part."""
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    items = read_list()
    gap = np.zeros(int(0.4 * SR), dtype=np.float32)
    for lang in LANG_NAMES:
        row = [e for e in items if e["lang"] == lang]
        soft = [e for e in row if e["voice"] in GENTLE]
        letters = [e for e in soft if e["kind"] == "letter"]
        digits = sorted((e for e in soft if e["kind"] == "digit"), key=lambda e: e["text"])
        names = sorted((e for e in soft if e["kind"] == "name"), key=lambda e: (len(e["text"]), e["text"]))
        prompts = sorted((e for e in soft if e["kind"] == "prompt"), key=lambda e: -len(e["text"]))
        hard = letters + digits
        rest = max(6, 40 - len(hard))
        picks = hard + names[:rest // 2 + 2] + names[-2:] + prompts[:rest // 2]
        files = [(f"{lang}_voix_douce", picks)]
        for voice in sorted({e["voice"] for e in row} - {"soft"}):
            files.append((f"{lang}_vroum_{voice}", [e for e in row if e["voice"] == voice]))
        for name, sel in files:
            parts, said = [], []
            for e in sel:
                f = ASSETS / lang / f"{PREFIX[e['voice']]}_{e['key']}.ogg"
                if not f.exists():
                    said.append(f"(manquant) {e['text']}")
                    continue
                tmp = out / "_t.wav"
                subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", str(f), "-ar", str(SR), "-ac", "1",
                                str(tmp)], check=True)
                x, _ = sf.read(tmp, dtype="float32")
                parts += [x, gap]
                said.append(e["text"] if e["say"].rstrip(".") .lower() == e["text"].lower() else f"{e['text']}  (dit : {e['say']})")
            if not parts:
                continue
            wav = out / f"{name}.wav"
            sf.write(wav, np.concatenate(parts), SR, subtype="PCM_16")
            subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", str(wav), "-c:a", "libvorbis", "-q:a", "5",
                            str(out / f"{name}.ogg")], check=True)
            wav.unlink()
            (out / f"{name}.txt").write_text("\n".join(f"{i + 1}. {t}" for i, t in enumerate(said)) + "\n", encoding="utf-8")
            print(name, len(said), "extraits")
        t = out / "_t.wav"
        if t.exists():
            t.unlink()


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("stage", choices=["generate", "reroll", "encode", "report", "listen"])
    ap.add_argument("--model")
    ap.add_argument("--ref", action="append", help="voix=fichier.wav (texte dans fichier.txt)")
    ap.add_argument("--work", default=str(ROOT / "donnees_locales" / "voice"))
    ap.add_argument("--langs", nargs="*")
    ap.add_argument("--voices", nargs="*")
    ap.add_argument("--only", help="expression régulière sur le texte")
    ap.add_argument("--missing", action="store_true", help="seulement les textes qui n'ont pas encore de clip dans l'appli")
    ap.add_argument("--limit", type=int, default=0, help="N textes par (langue, voix, type) : pour un essai")
    ap.add_argument("--rounds", type=int, default=8, help="tours de prises au maximum")
    ap.add_argument("--cheer-takes", type=int, default=8, help="candidates par acclamation")
    ap.add_argument("--seed", type=int, default=3)
    ap.add_argument("--ratio", type=float, default=1.6, help="écart toléré à la durée attendue (reroll, report)")
    ap.add_argument("--jobs", type=int, default=6)
    ap.add_argument("--force", action="store_true")
    ap.add_argument("--out", default=str(ROOT / ".tmp" / "ecoute"))
    args = ap.parse_args()
    {"generate": generate, "reroll": reroll, "encode": encode, "report": report, "listen": listen}[args.stage](args)


if __name__ == "__main__":
    main()
