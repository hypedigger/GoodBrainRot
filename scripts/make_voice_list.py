# -*- coding: utf-8 -*-
"""
Liste exhaustive de tout ce que l'appli peut prononcer, dans ses 5 langues.

L'appli ne dit que des textes connus à l'avance (noms d'animaux, de véhicules, de dinosaures, de fleurs, de pays,
de métiers, couleurs, formes, lettres, chiffres, consignes « Combien de… ? », « … cherche sa maman »,
acclamations de la course). Ce script les retrouve dans les ressources (res/values*/strings.xml), dans les
catalogues JSON (assets/content/*.json) et dans les listes Kotlin, exactement tels que l'appli les passe à
`Tts.speak`, et écrit `scripts/voice_utterances.json`, lu ensuite par `make_voice_clips.py`.

Chaque entrée : langue, voix (« soft » pour toute l'appli ; pour les acclamations de la course, « arcade »),
type (name, prompt, letter, digit, cheer), le texte exact (`text`), ce qu'on fait lire au moteur vocal (`say` :
un chiffre « 7 » se lit « sept », une lettre « B » se lit « bé »). Le nom du fichier son se déduit du texte
(`key_of`), il n'est donc pas écrit dans la liste.

Cette clé est la même que celle calculée par l'appli (audio/Tts.kt) : MD5 du texte normalisé (NFC, espaces
de toutes sortes ramenés à une espace, sans espaces aux bouts, en minuscules), 16 premiers caractères
hexadécimaux.

Usage (depuis la racine du dépôt) :
    python scripts/make_voice_list.py            # écrit scripts/voice_utterances.json
    python scripts/make_voice_list.py --check    # vérifie seulement que le fichier est à jour
"""
import argparse
import hashlib
import json
import re
import sys
import unicodedata
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
ASSETS = ROOT / "app" / "src" / "main" / "assets"
SRC = ROOT / "app" / "src" / "main" / "java" / "com" / "goodbrainrot" / "app"
OUT = ROOT / "scripts" / "voice_utterances.json"

LANGS = ["en", "fr", "it", "es", "ru"]
CHEER_VOICE = {}                               # acclamations de la course : présentateur calme (« arcade ») partout, accent natif (4.58)
SPACES = "\t\n\r \u00a0\u2009\u202f"          # mêmes caractères que Tts.normalize côté appli


def normalize(text):
    """Forme canonique d'un texte prononcé (doit rester identique à Tts.normalize)."""
    t = unicodedata.normalize("NFC", text)
    out, blank = [], False
    for ch in t:
        if ch in SPACES:
            blank = True
            continue
        if blank and out:
            out.append(" ")
        blank = False
        out.append(ch)
    return "".join(out)


def key_of(text):
    """Clé du fichier : insensible à la casse (« Oie » et « oie » se disent pareil)."""
    return hashlib.md5(normalize(text).lower().encode("utf-8")).hexdigest()[:16]


# ----------------------------------------------------------------------------------------------------------
# Ressources Android
# ----------------------------------------------------------------------------------------------------------

def _unescape(raw):
    """Texte d'une <string> tel que getString le renvoie (échappements et espaces d'Android)."""
    s = raw or ""
    s = " ".join(s.split())                       # Android réduit les blancs hors guillemets
    if len(s) >= 2 and s[0] == '"' and s[-1] == '"':
        s = s[1:-1]
    out, i = [], 0
    while i < len(s):
        c = s[i]
        if c == "\\" and i + 1 < len(s):
            n = s[i + 1]
            if n == "n":
                out.append("\n"); i += 2; continue
            if n == "t":
                out.append("\t"); i += 2; continue
            if n == "u" and i + 5 < len(s) + 0 and re.fullmatch(r"[0-9a-fA-F]{4}", s[i + 2:i + 6] or ""):
                out.append(chr(int(s[i + 2:i + 6], 16))); i += 6; continue
            out.append(n); i += 2; continue
        out.append(c); i += 1
    return "".join(out)


def load_strings():
    """{langue: {nom: texte}} avec repli sur values/ (anglais), comme le fait Android."""
    base = {}
    per = {}
    for lang in LANGS:
        folder = RES / ("values" if lang == "en" else f"values-{lang}")
        d = {}
        for f in sorted(folder.glob("*.xml")):
            for el in ET.parse(f).getroot().iter("string"):
                d[el.get("name")] = _unescape("".join(el.itertext()))
        per[lang] = d
        if lang == "en":
            base = d
    return {lang: {**base, **per[lang]} for lang in LANGS}


def load_array(name):
    """{langue: [textes]} d'un <string-array>."""
    out = {}
    for lang in LANGS:
        folder = RES / ("values" if lang == "en" else f"values-{lang}")
        for f in sorted(folder.glob("*.xml")):
            for el in ET.parse(f).getroot().iter("string-array"):
                if el.get("name") == name:
                    out[lang] = [_unescape("".join(i.itertext())) for i in el.iter("item")]
    assert set(out) == set(LANGS) and len({len(v) for v in out.values()}) == 1, name
    return out


def fmt(template, arg):
    """getString(res, arg) pour un gabarit à un seul argument."""
    return template.replace("%1$s", arg).replace("%s", arg)


# ----------------------------------------------------------------------------------------------------------
# Catalogues Kotlin
# ----------------------------------------------------------------------------------------------------------

def kotlin_block(path, marker):
    """Texte entre la parenthèse ouvrante qui suit [marker] et sa parenthèse fermante."""
    src = path.read_text(encoding="utf-8")
    at = src.index(marker)
    start = src.index("(", at)
    depth, i = 0, start
    while True:
        c = src[i]
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                return src[start:i + 1]
        i += 1


def res_names(block, prefix=""):
    return [m for m in re.findall(r"R\.string\.(\w+)", block) if m.startswith(prefix)]


def alphabets():
    block = kotlin_block(SRC / "data" / "Animals.kt", "fun forLanguage")
    src = (SRC / "data" / "Animals.kt").read_text(encoding="utf-8")
    body = src[src.index("fun forLanguage"):]
    body = body[:body.index("\n    }") + 1]
    table = {}
    default = None
    for lang, letters in re.findall(r'"(\w\w)"\s*->\s*"([^"]+)"', body):
        table[lang] = list(letters)
    m = re.search(r'else\s*->\s*"([^"]+)"', body)
    default = list(m.group(1))
    assert block and default, "alphabet introuvable"
    return {lang: table.get(lang, default) for lang in LANGS}


# ----------------------------------------------------------------------------------------------------------
# Prononciation : ce qu'on donne à lire au moteur vocal pour les chiffres et les lettres
# ----------------------------------------------------------------------------------------------------------

DIGITS = {
    "en": ["zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"],
    "fr": ["zéro", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf", "dix"],
    "it": ["zero", "uno", "due", "tre", "quattro", "cinque", "sei", "sette", "otto", "nove", "dieci"],
    "es": ["cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez"],
    "ru": ["ноль", "один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять", "десять"],
}

# De 11 à 23 : « Les Gommimaux » compte les animaux alignés jusqu'au but.
TEENS = {
    "en": ["eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty",
           "twenty-one", "twenty-two", "twenty-three",
           "twenty-four", "twenty-five", "twenty-six", "twenty-seven", "twenty-eight", "twenty-nine", "thirty", "thirty-one", "thirty-two"],
    "fr": ["onze", "douze", "treize", "quatorze", "quinze", "seize", "dix-sept", "dix-huit", "dix-neuf", "vingt",
           "vingt et un", "vingt-deux", "vingt-trois",
           "vingt-quatre", "vingt-cinq", "vingt-six", "vingt-sept", "vingt-huit", "vingt-neuf", "trente", "trente et un", "trente-deux"],
    "it": ["undici", "dodici", "tredici", "quattordici", "quindici", "sedici", "diciassette", "diciotto", "diciannove", "venti",
           "ventuno", "ventidue", "ventitré",
           "ventiquattro", "venticinque", "ventisei", "ventisette", "ventotto", "ventinove", "trenta", "trentuno", "trentadue"],
    "es": ["once", "doce", "trece", "catorce", "quince", "dieciséis", "diecisiete", "dieciocho", "diecinueve", "veinte",
           "veintiuno", "veintidós", "veintitrés",
           "veinticuatro", "veinticinco", "veintiséis", "veintisiete", "veintiocho", "veintinueve", "treinta", "treinta y uno", "treinta y dos"],
    "ru": ["одиннадцать", "двенадцать", "тринадцать", "четырнадцать", "пятнадцать", "шестнадцать", "семнадцать", "восемнадцать",
           "девятнадцать", "двадцать", "двадцать один", "двадцать два", "двадцать три",
           "двадцать четыре", "двадцать пять", "двадцать шесть", "двадцать семь", "двадцать восемь", "двадцать девять", "тридцать", "тридцать один", "тридцать два"],
}


def number_word(lang, n):
    """Un nombre de 0 à 100 en toutes lettres (« Les nombres » compte jusqu'à cent)."""
    if n <= 10:
        return DIGITS[lang][n]
    if n == 100:
        return {"en": "one hundred", "fr": "cent", "it": "cento", "es": "cien", "ru": "сто"}[lang]
    t, u = divmod(n, 10)
    unit = DIGITS[lang][u]
    if n < 20:
        return {
            "en": "eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen",
            "fr": "onze douze treize quatorze quinze seize dix-sept dix-huit dix-neuf",
            "it": "undici dodici tredici quattordici quindici sedici diciassette diciotto diciannove",
            "es": "once doce trece catorce quince dieciséis diecisiete dieciocho diecinueve",
            "ru": "одиннадцать двенадцать тринадцать четырнадцать пятнадцать шестнадцать семнадцать восемнадцать девятнадцать",
        }[lang].split()[u - 1]
    if lang == "fr":
        if t in (7, 9):                                        # soixante et onze, quatre-vingt-onze
            return ("soixante" if t == 7 else "quatre-vingt") + (" et " if n == 71 else "-") + (number_word("fr", 10 + u))
        if t == 8:
            return "quatre-vingts" if u == 0 else "quatre-vingt-" + unit
    ten = {
        "en": "twenty thirty forty fifty sixty seventy eighty ninety",
        "fr": "vingt trente quarante cinquante soixante",
        "it": "venti trenta quaranta cinquanta sessanta settanta ottanta novanta",
        "es": "veinte treinta cuarenta cincuenta sesenta setenta ochenta noventa",
        "ru": "двадцать тридцать сорок пятьдесят шестьдесят семьдесят восемьдесят девяносто",
    }[lang].split()[t - 2]
    if u == 0:
        return ten
    if lang == "en":
        return f"{ten}-{unit}"
    if lang == "fr":
        return f"{ten} et un" if u == 1 else f"{ten}-{unit}"
    if lang == "it":
        return (ten[:-1] if u in (1, 8) else ten) + ("tré" if u == 3 else unit)
    if lang == "es":
        return "veinti" + {2: "dós", 3: "trés", 6: "séis"}.get(u, unit) if t == 2 else f"{ten} y {unit}"
    return f"{ten} {unit}"


# Nom de chaque lettre, écrit comme il se prononce dans la langue (un « B. » isolé est trop ambigu pour le moteur).
# Une lettre, un chiffre ou une couleur dits tout seuls sonnent faux : le quiz les dit dans une petite phrase,
# la question (« ask ») et la réponse (« card »). Tts.speakIn les retrouve par le mot seul.
CARRIERS = {
    "en": {"letter": ("Find the letter {}!", "Here is the letter {}!"), "digit": ("Find the number {}!", "Here is the number {}!"),
           "color": ("Find the colour {}!", "Look, this is the colour {}!")},
    "fr": {"letter": ("Trouve la lettre {} !", "Voilà la lettre {} !"), "digit": ("Trouve le chiffre {} !", "Voilà le chiffre {} !"),
           "color": ("Trouve la couleur {} !", "Regarde, c'est la couleur {} !")},
    "it": {"letter": ("Trova la lettera {}!", "Ecco la lettera {}!"), "digit": ("Trova il numero {}!", "Ecco il numero {}!"),
           "color": ("Trova il colore {}!", "Guarda, è il colore {}!")},
    "es": {"letter": ("¡Busca la letra {}!", "¡Esta es la letra {}!"), "digit": ("¡Busca el número {}!", "¡Este es el número {}!"),
           "color": ("¡Busca el color {}!", "¡Mira, es el color {}!")},
    "ru": {"letter": ("Найди букву {}!", "Вот буква {}!"), "digit": ("Найди цифру {}!", "Вот цифра {}!"),
           "color": ("Найди {} цвет!", "Смотри, это {} цвет!")},
}

LETTERS = {
    "en": dict(zip("ABCDEFGHIJKLMNOPQRSTUVWXYZ", [
        "A", "bee", "see", "dee", "E", "eff", "gee", "aitch", "I", "jay", "kay", "ell", "em", "en", "oh", "pee",
        "cue", "are", "ess", "tee", "you", "vee", "double you", "ex", "why", "zee"])),
    "fr": dict(zip("ABCDEFGHIJKLMNOPQRSTUVWXYZ", [
        "a", "bé", "cé", "dé", "eu", "èf", "gé", "ache", "i", "ji", "ka", "èl", "èm", "èn", "o", "pé",
        "ku", "èr", "èss", "té", "u", "vé", "double vé", "ix", "i grec", "zèd"])),
    "it": dict(zip("ABCDEFGHILMNOPQRSTUVZ", [
        "a", "bi", "ci", "di", "e", "effe", "gi", "acca", "i", "elle", "emme", "enne", "o", "pi",
        "cu", "erre", "esse", "ti", "u", "vu", "zeta"])),
    "es": dict(zip("ABCDEFGHIJKLMNÑOPQRSTUVWXYZ", [
        "a", "be", "ce", "de", "e", "efe", "ge", "hache", "i", "jota", "ka", "ele", "eme", "ene", "eñe", "o", "pe",
        "cu", "erre", "ese", "te", "u", "uve", "uve doble", "equis", "i griega", "zeta"])),
    "ru": dict(zip("АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЫЭЮЯ", [
        "а", "бэ", "вэ", "гэ", "дэ", "е", "ё", "жэ", "зэ", "и", "и краткое", "ка", "эль", "эм", "эн", "о", "пэ",
        "эр", "эс", "тэ", "у", "эф", "ха", "цэ", "че", "ша", "ща", "ы", "э", "ю", "я"])),
}


# Abréviations affichées telles quelles sur les tuiles mais dites en clair (ou épelées comme on les dit).
SAY_OVERRIDES = {
    ("en", "Central African Rep."): "Central African Republic.",
    ("en", "DR Congo"): "D. R. Congo.",
    ("fr", "RD Congo"): "République démocratique du Congo.",
    ("it", "RD del Congo"): "Repubblica Democratica del Congo.",
    ("it", "Rep. Dominicana"): "Repubblica Dominicana.",
    ("es", "RD del Congo"): "República Democrática del Congo.",
    ("es", "Rep. Dominicana"): "República Dominicana.",
    ("ru", "ДР Конго"): "Демократическая Республика Конго.",
    ("ru", "США"): "Сэ-Шэ-А.",
    ("ru", "ЦАР"): "Центральноафриканская Республика.",
    ("ru", "ЮАР"): "Юар.",
}


def with_stop(text):
    """Ponctuation finale pour une intonation posée (« Lion » → « Lion. »)."""
    t = normalize(text)
    return t if t and t[-1] in ".!?…" else t + "."


# ----------------------------------------------------------------------------------------------------------
# Inventaire
# ----------------------------------------------------------------------------------------------------------

def build():
    strings = load_strings()
    quiz = SRC / "ui" / "QuizModel.kt"
    extras = SRC / "ui" / "QuizExtras.kt"
    name_res = []
    name_res += res_names(kotlin_block(SRC / "data" / "Animals.kt", "val ALL"), "animal_")        # imagier + quiz animaux
    name_res += res_names(kotlin_block(SRC / "data" / "Vehicles.kt", "val ALL"), "vehicle_")      # imagier véhicules
    name_res += res_names(kotlin_block(quiz, "val QUIZ_COLOR_ITEMS"), "color_")
    name_res += res_names(kotlin_block(quiz, "val QUIZ_SHAPE_ITEMS"), "shape_")
    name_res += res_names(kotlin_block(extras, "val JOBS"), "job_")
    name_res += res_names(kotlin_block(extras, "val EAR_INSTRUMENTS"))                   # dits une fois trouvés
    name_res += res_names(kotlin_block(extras, "val FLAGS"), "flag_")                             # repli si flags.json manque
    count_res = res_names(kotlin_block(quiz, "val COUNT_SUBJECTS"), "count_")
    baby_res = res_names(kotlin_block(quiz, "val BABY_NAME_RES"), "baby_")
    cheer_res = sorted(set(res_names((SRC / "ui" / "VroumScreen.kt").read_text(encoding="utf-8"), "vroum_cheer")))
    assert len(count_res) >= 20 and len(baby_res) >= 10 and len(cheer_res) == 3, (len(count_res), len(baby_res), cheer_res)

    content = {}
    for cat in ("animals", "vehicles", "dinos", "flowers", "trees"):
        content[cat] = json.loads((ASSETS / "content" / f"{cat}.json").read_text(encoding="utf-8"))
    flags = json.loads((ASSETS / "content" / "flags.json").read_text(encoding="utf-8"))
    letters = alphabets()

    # « Les nombres » : les consignes dites (celles du premier bloc de strings_maths.xml) et les heures
    maths_res = res_names((SRC / "ui" / "school" / "MathScreens.kt").read_text(encoding="utf-8"), "maths_")
    maths_shown = {"maths_set_clock", "maths_is_less", "maths_is_more", "maths_is_same", "maths_time_full", "maths_time", "maths_ready", "maths_pay_button"}
    maths_res = sorted(set(maths_res) - maths_shown)
    assert len(maths_res) == 12, maths_res
    times = load_array("maths_times")

    entries = {}

    def add(lang, voice, kind, text, say=None, source=""):
        text = normalize(text)
        if not text:
            return
        k = (lang, voice, key_of(text))
        if k in entries:                                       # même texte (à la casse près) : un seul fichier
            assert entries[k]["kind"] == kind, f"même clé pour deux types : {lang} {text!r}"
            entries[k]["sources"].append(source)
            return
        if say is None:
            say = SAY_OVERRIDES.get((lang, text), with_stop(text))
        entries[k] = {"lang": lang, "voice": voice, "kind": kind, "text": text, "say": say, "sources": [source]}

    stories = json.loads((ROOT / "scripts" / "story_voice_lines.json").read_text(encoding="utf-8"))
    sleuth = json.loads((ROOT / "scripts" / "sleuth_voice_lines.json").read_text(encoding="utf-8"))
    for lang in LANGS:
        s = strings[lang]
        for r in name_res:
            add(lang, "soft", "name", s[r], source=r)
        for cat, items in content.items():
            for it in items:                                   # même règle que ContentItem.displayName
                names = it.get("names") or {}
                if lang in names:
                    name = names[lang]
                elif "en" in names:
                    name = names["en"]
                elif it.get("nameKey") and it["nameKey"] in s:
                    name = s[it["nameKey"]]
                else:
                    name = it["key"]
                add(lang, "soft", "name", name, source=f"{cat}:{it['key']}")
        for fl in flags:                                       # même règle que loadFlagPool
            n = fl["names"]
            name = n.get(lang, "")
            if not name.strip():
                name = n.get("en", "")
            add(lang, "soft", "name", name, source=f"flag:{fl['code']}")
        for r in count_res:
            add(lang, "soft", "prompt", s[r], source=r)
        add(lang, "soft", "prompt", s["find_mama"], source="find_mama")
        for r in baby_res:
            add(lang, "soft", "prompt", fmt(s["find_mama_named"], s[r]), source=f"find_mama_named:{r}")
        for r in sorted(k for k in s if k.startswith("little_say_")):       # « Petites mains » : consignes, tailles
            add(lang, "soft", "prompt", s[r], source=r)
        for r in ("little_size_small", "little_size_medium", "little_size_big", "little_name_unicorn"):
            add(lang, "soft", "name", s[r], source=r)
        add(lang, "soft", "name", s["baby_duck"][0].upper() + s["baby_duck"][1:], source="little:duckling")
        for r in sorted(k for k in s if k.startswith("jelly_say_")) + ["jelly_tap_power"]:   # « Les Gommimaux » : buts
            add(lang, "soft", "prompt", s[r], source=r)
        for n, word in enumerate(TEENS[lang], 11):
            add(lang, "soft", "digit", str(n), say=word.capitalize() + ".", source="count")
        for r in sorted(k for k in s if k.startswith(("ball_w_", "hole_w_"))):   # « Roulacolle », « Le trou gourmand » : le nom de chaque objet ramassé
            add(lang, "soft", "name", s[r], source=r)
        for r in ("wing_how", "wing_fire", "wing_cage", "wing_free", "wing_beacon"):   # « Le vol du dragon » : les consignes
            add(lang, "soft", "prompt", s[r], source=r)
        for r in ("marble_help_build", "marble_help_puzzle", "marble_help_notes", "marble_retry"):   # « La machine à billes » : les consignes
            add(lang, "soft", "prompt", s[r], source=r)
        for r in sorted(k for k in s if k.startswith("marble_p_")):      # le nom de chaque pièce
            add(lang, "soft", "name", s[r], source=r)
        for r in sorted(k for k in s if k.startswith("mu_") and k not in ("mu_call", "mu_size", "mu_everyone")):   # « Le musée vivant » : chaque animal, sa taille, un secret par partie touchée
            add(lang, "soft", "name" if r.count("_") == 1 or r == "mu_polar_bear" else "prompt", s[r], source=r)
        add(lang, "soft", "prompt", s["parrot_say_turn"], source="parrot_say_turn")     # le perroquet : « À toi ! »
        for r in sorted(k for k in s if k.startswith("house_w_")):       # la maison de BrainRot : le nom de chaque meuble
            add(lang, "soft", "name", s[r], source=r)
        # « Les Copains Boing » : les mots du match, et chaque pouvoir gagné ou renforcé
        for r in ("arena_hop", "arena_go", "arena_won", "arena_lost", "arena_grown"):
            add(lang, "soft", "prompt", s[r], source=r)
        for r in sorted(k for k in s if k.startswith("arena_p_")):
            for t in ("arena_new_power", "arena_stronger"):
                add(lang, "soft", "prompt", f"{s[t]} {s[r]}", say=with_stop(f"{s[t]} {s[r]}"), source=f"{t}:{r}")
        for r in ("duel_intro", "duel_odd", "duel_sun_wins", "duel_moon_wins"):   # « Soleil contre Lune »
            add(lang, "soft", "prompt", s[r], source=r)
        # « La boîte à matières » : les matières, les expériences proposées et leur explication
        shown = {"matter_undo", "matter_empty", "matter_no_gl"}
        for r in sorted(k for k in s if k.startswith(("matter_", "wonder_", "fact_")) and k not in shown):
            add(lang, "soft", "prompt" if r.startswith(("wonder_", "fact_")) or r == "matter_empty_how" else "name", s[r], source=r)
        for r in sorted(k for k in s if k.startswith(("cube_m_", "cube_plan_"))):   # « Cubidou » : matières et plans
            add(lang, "soft", "name", s[r], source=r)
        for r in sorted(k for k in s if k.startswith("mascot_say_")):   # BrainRot, la mascotte (res/values*/mascot.xml)
            add(lang, "papa" if r.startswith("mascot_say_party_") and lang != "fr" else "soft", "prompt", s[r], say=normalize(s[r]), source=r)
        for r in sorted(k for k in s if k.startswith("space_say_")):        # « Le voyage dans l'espace » : un secret par astre
            add(lang, "soft", "prompt", s[r], source=r)
        for r in sorted(k for k in s if k.startswith("lab_say_")):          # « Le petit laboratoire » : consignes, découvertes, « pour de vrai »
            add(lang, "soft", "prompt", s[r], source=r)
        trail = {w.lower() for w, f in re.findall(r"([A-Z]+)\(\"([^\"]+)\"\)", (SRC / "ui" / "trail" / "TrailPlan.kt").read_text(encoding="utf-8").split("enum class Word", 1)[1].split(";", 1)[0]) if lang in f.split()}
        for r in sorted(k for k in s if k.startswith("trail_say_") and (not k.startswith("trail_say_word_") or k[15:] in trail)):   # « La piste secrète » ; un mot n'est tiré que dans les langues où il est court
            add(lang, "soft", "prompt", s[r], source=r)
        for r in ("sun", "mercury", "venus", "earth", "moon", "mars", "jupiter", "saturn", "uranus", "neptune"):
            add(lang, "soft", "name", s["space_" + r], source="space_" + r)
        for r in ["dino_watch"] + sorted(k for k in s if re.fullmatch(r"dino_[a-z]+_\d+", k)):   # « Un dinosaure à la maison » : les secrets
            add(lang, "soft", "prompt", s[r], source=r)
        for r in ("dino_tri", "dino_dip", "dino_pup", "dino_cat", "dino_pen", "dino_tig", "dino_dra", "dino_ban"):
            add(lang, "soft", "name", s[r], source=r)
        for r in sorted(k for k in s if k.startswith(("hunt_say_", "hunt_name_"))):   # « Le chasseur de couleurs » : les demandes, les nuances
            add(lang, "soft", "prompt" if r.startswith("hunt_say_") else "name", s[r], source=r)
        for r in sorted(k for k in s if k.startswith("body_say_")):         # « Le voyage dans le corps » : ce que fait chaque organe
            add(lang, "soft", "prompt", s[r], source=r)
        for r in ("mouth", "throat", "stomach", "intestine", "blood", "heart", "lungs", "brain"):
            add(lang, "soft", "name", s["body_" + r], source="body_" + r)
        for d in range(11):                                    # 10 : quiz « Compte ! »
            add(lang, "soft", "digit", str(d), say=DIGITS[lang][d].capitalize() + ".", source="digit")
        for d in range(11, 101):                               # « Les nombres » : compter loin, comparer, payer
            add(lang, "soft", "digit", str(d), say=number_word(lang, d).capitalize() + ".", source="number")
        colours = res_names(kotlin_block(quiz, "val QUIZ_COLOR_ITEMS"), "color_")
        for voice, k in (("ask", 0), ("card", 1)):             # quiz : le mot dans sa petite phrase
            for letter in letters[lang]:
                add(lang, voice, "prompt", letter, say=CARRIERS[lang]["letter"][k].format(letter if lang == "fr" else LETTERS[lang][letter]), source="quiz_letter")
            for d in range(10):
                add(lang, voice, "prompt", str(d), say=CARRIERS[lang]["digit"][k].format(DIGITS[lang][d]), source="quiz_digit")
            for r in colours:
                add(lang, voice, "prompt", s[r], say=CARRIERS[lang]["color"][k].format(s[r].lower()), source="quiz_" + r)
        for r in maths_res:
            add(lang, "soft", "prompt", s[r], source=r)
        for i, t in enumerate(times[lang]):                    # l'heure : pile, et quart, et demie, moins le quart
            add(lang, "soft", "prompt", t, say=t[0].upper() + t[1:] + ".", source=f"maths_times:{i}")
        for letter in letters[lang]:
            spoken = LETTERS[lang][letter]
            add(lang, "soft", "letter", letter, say=spoken[0].upper() + spoken[1:] + ".", source="letter")
        for r in cheer_res:
            add(lang, CHEER_VOICE.get(lang, "arcade"), "cheer", s[r], say=normalize(s[r]), source=r)
        for line in stories[lang]:                              # livres animés et histoire du soir (make_story_voice_list.py) ; en dernier :
            known = entries.get((lang, "soft", key_of(line)))   # un mot déjà dit ailleurs garde son genre
            add(lang, "soft", known["kind"] if known else "prompt", line, source="story")
        if lang == "fr":                                        # « Drôles d'enquêtes » : phrases, mots et syllabes (SleuthVoiceTest)
            for part, kind in (("lines", "prompt"), ("words", "name"), ("syllables", "name")):
                for line in sleuth[part]:
                    known = entries.get((lang, "soft", key_of(line)))
                    add(lang, "soft", known["kind"] if known else kind, line, source="sleuth")

    out = sorted(entries.values(), key=lambda e: (e["lang"], e["voice"], e["kind"], e["text"]))
    # deux voix pour un même texte dans une langue : l'appli ne saurait pas laquelle jouer sans qu'on le lui dise
    seen = {}
    for e in out:
        if e["voice"] in ("ask", "card"):                      # demandées par leur nom (Tts.speakIn), jamais au hasard
            continue
        k = (e["lang"], key_of(e["text"]))
        assert k not in seen or seen[k] == e["voice"], f"même texte dans deux voix : {e['lang']} {e['text']!r}"
        seen[k] = e["voice"]
    # deux textes différents ne doivent jamais partager une clé
    by_key = {}
    for e in out:
        k = (e["lang"], e["voice"], key_of(e["text"]))
        assert k not in by_key, f"collision de clé : {e['text']!r} / {by_key[k]!r}"
        by_key[k] = e["text"]
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--check", action="store_true", help="échoue si voice_utterances.json n'est pas à jour")
    args = ap.parse_args()
    out = build()
    text = json.dumps(out, ensure_ascii=False, indent=1) + "\n"
    if args.check:
        if not OUT.exists() or OUT.read_text(encoding="utf-8") != text:
            print("voice_utterances.json n'est pas à jour : relancer scripts/make_voice_list.py")
            sys.exit(1)
        print("voice_utterances.json est à jour")
    else:
        OUT.write_text(text, encoding="utf-8", newline="\n")
    for lang in LANGS:
        row = [e for e in out if e["lang"] == lang]
        kinds = {}
        for e in row:
            kinds[e["kind"]] = kinds.get(e["kind"], 0) + 1
        print(lang, len(row), kinds)
    print("total", len(out))


if __name__ == "__main__":
    main()
