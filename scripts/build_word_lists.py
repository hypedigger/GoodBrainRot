"""Builds the dictionaries of the letter game in app/src/main/assets/words: for each language, two files under two licences.
  <lang>.words  every accepted word; comes from the dictionary of that language only, and keeps its licence
  <lang>.known  the common words, how common they are, and how often each letter comes; made from FrequencyWords, CC BY-SA 4.0

python scripts/build_word_lists.py <folder with the downloaded sources> [report folder] [languages]

Sources (all redistributable, see CREDITS-ASSETS.md; never an official tournament list):
  en  enable1.txt                       https://raw.githubusercontent.com/dolph/dictionary/master/enable1.txt        public domain
  fr  lexique-grammalecte-fr-v7.7.txt   https://grammalecte.net/dic/lexique-grammalecte-fr-v7.7.zip                  MPL 2.0
  it  morph-it_048.txt                  https://docs.sslmit.unibo.it/doku.php?id=resources:morph-it                  CC BY-SA 2.0
  es  es.aff, es.dic                    https://github.com/LibreOffice/dictionaries/tree/master/es (RLA-ES)          MPL 1.1
  ru  ru_RU.aff, ru_RU.dic              https://github.com/LibreOffice/dictionaries/tree/master/ru_RU (A. Lebedev)   BSD
  *   freq_<lang>.txt                   https://github.com/hermitdave/FrequencyWords (2018, 50k)                      CC BY-SA 4.0

File format (big endian): "GBW1", number of letters n, n x (UTF-16 letter, weight byte, points byte, vowel byte),
number of edges, then one int per edge: letter (5 bits) | last edge of its node (1) | word that ends here (2) | first edge
of the next node (24). Word that ends here: 0 none, 1 accepted, 2 known by most people, 3 known by children (2 and 3 in .known only).
"""
import collections, io, math, os, re, struct, sys, unicodedata

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LATIN = "abcdefghijklmnopqrstuvwxyz"
ALPHABET = {"en": LATIN, "fr": LATIN, "it": LATIN, "es": LATIN + "ñ", "ru": "абвгдежзийклмнопрстуфхцчшщъыьэюя"}
VOWELS = {"en": "aeiouy", "fr": "aeiouy", "it": "aeiou", "es": "aeiou", "ru": "аеиоуыэюя"}
SHORTEST, LONGEST = 3, 12            # nobody links more than twelve tiles on this board
EASY, KNOWN = 2500, 14000            # rank in the list of spoken words


def fold(w, lang):
    """Accents fall onto the plain letter; the Spanish ñ and the Russian й stay letters of their own."""
    w = w.replace("œ", "oe").replace("æ", "ae").replace("ß", "ss").replace("ё", "е")
    keep = {"es": "ñ", "ru": "й"}.get(lang, "")
    return "".join(c if c in keep else "".join(d for d in unicodedata.normalize("NFD", c) if not unicodedata.combining(d)) for c in w)


# ------------------------------------------------------------------ the sources
def english(d):
    return {l.strip() for l in open(f"{d}/enable1.txt", encoding="utf8")}


def french(d):
    out = set()
    for l in open(f"{d}/lex/lexique-grammalecte-fr-v7.7.txt", encoding="utf8"):
        p = l.rstrip("\n").split("\t")
        if len(p) < 11 or l[0] in "#i" and p[0] == "id": continue
        tags = p[4].split()
        if {"npr", "prn", "patr", "titr"} & set(tags) or any(t.startswith(("loc.", "pfx", "sfx", "symb", "err")) for t in tags): continue      # titles: see words_added.txt
        if p[10].startswith("X"): continue               # doubtful forms
        out.add(p[2])
    return out


def italian(d):
    out = set()
    for l in open(f"{d}/morph/current_version/morph-it_048.txt", encoding="latin1"):
        p = l.rstrip("\n").split("\t")
        if len(p) < 3 or p[2].split(":")[0] in ("NPR", "ABL", "PON", "SENT", "SMI", "SYM"): continue
        out.add(p[0])
    return out


def hunspell(aff, dic, enc):
    """All the forms of a Hunspell dictionary whose entry starts with a small letter (no proper nouns, no initials)."""
    rules = {}; cross = {}; banned = set(); special = {}
    for l in open(aff, encoding=enc):
        p = l.split()
        if len(p) == 2 and p[0] in ("FORBIDDENWORD", "NEEDAFFIX", "ONLYINCOMPOUND", "NOSUGGEST"): special[p[0]] = p[1]
        if len(p) < 4 or p[0] not in ("SFX", "PFX"): continue
        if len(p) == 4 and p[2] in "YN" and p[3].isdigit(): cross[p[0], p[1]] = p[2] == "Y"; continue
        add, _, more = p[3].partition("/"); cond = p[4] if len(p) > 4 else "."
        rx = re.compile((cond + "$") if p[0] == "SFX" else ("^" + cond)) if cond != "." else None
        rules.setdefault(p[1], []).append((p[0], "" if p[2] == "0" else p[2], "" if add == "0" else add, rx, more))

    def apply(w, flags, kind):
        for f in flags:
            for k, strip, add, rx, more in rules.get(f, ()):
                if k != kind or rx and not rx.search(w): continue
                if kind == "SFX" and w.endswith(strip): yield f, w[:len(w) - len(strip)] + add, more
                elif kind == "PFX" and w.startswith(strip): yield f, add + w[len(strip):], more
    out = set()
    for l in list(open(dic, encoding=enc))[1:]:
        w, _, flags = l.split()[0].partition("/") if l.split() else ("", "", "")
        if not w or w != w.lower(): continue
        if special.get("FORBIDDENWORD", "\0") in flags: banned.add(w); continue
        if special.get("NEEDAFFIX", "\0") not in flags: out.add(w)
        ends = [(w, True)]
        for f, x, more in apply(w, flags, "SFX"):
            out.add(x); ends.append((x, cross["SFX", f]))
            for _, y, _ in apply(x, more, "SFX"): out.add(y); ends.append((y, True))
        for x, ok in ends:
            for f, y, _ in apply(x, flags, "PFX"):
                if x == w or ok and cross["PFX", f]: out.add(y)
    return out - banned


SOURCES = {"en": english, "fr": french, "it": italian,
           "es": lambda d: hunspell(f"{d}/es.aff", f"{d}/es.dic", "utf8"), "ru": lambda d: hunspell(f"{d}/ru_RU.aff", f"{d}/ru_RU.dic", "utf8")}


# ------------------------------------------------------------------ what a child must not meet
def blocker(lang):
    exact, stems = set(), []
    for l in open(f"{ROOT}/scripts/words_blocked.txt", encoding="utf8"):
        name, _, rest = l.partition(":")
        if name != lang: continue
        for t in rest.split():
            t, _, keep = t.partition("!")
            if "*" in t or "[" in t:
                k = [x for x in keep.split(",") if x]
                stems.append((re.compile(t.replace("*", ".*") + r"\Z"), re.compile("|".join(x.replace("*", ".*") for x in k) + r"\Z") if k else None))
            else: exact.add(t)
    # the stems are tried only on words that share their first two letters: the lists are long
    first = collections.defaultdict(list); free = []
    for s in stems:
        p = s[0].pattern[:2]
        (first[p] if p.isalpha() and "[" not in s[0].pattern[:3] else free).append(s)
    return lambda w: w in exact or any(r.match(w) and not (k and k.match(w)) for r, k in first[w[:2]] + free)


# ------------------------------------------------------------------ the word graph
def graph(words):
    """Smallest graph of the sorted [(word, level)] ; returns the edges, the root first."""
    root = {}
    for w, level in words:
        n = root
        for c in w[:-1]: n = n.setdefault(c, [0, {}])[1]
        n.setdefault(w[-1], [0, {}])[0] = level
    seen = {}; nodes = []

    def key(n):
        k = tuple((c, e[0], key(e[1]) if e[1] else -1) for c, e in sorted(n.items()))
        if k not in seen: seen[k] = len(nodes); nodes.append(k)
        return seen[k]
    top = key(root); at = {}; n = 0
    for i in [top] + [i for i in range(len(nodes)) if i != top]: at[i] = n; n += len(nodes[i])
    return [(c, j == len(nodes[i]) - 1, level, at[to] if to >= 0 else 0)
            for i in [top] + [i for i in range(len(nodes)) if i != top] for j, (c, level, to) in enumerate(nodes[i])]


def added(lang):
    return {w for l in open(f"{ROOT}/scripts/words_added.txt", encoding="utf8") if l.startswith(lang + ":") for w in l.split()[1:]}


def build(lang, src, report):
    abc = ALPHABET[lang]; ok = re.compile(f"[{abc}]{{{SHORTEST},{LONGEST}}}"); bad = blocker(lang); shy = blocker(lang + "-hint")
    raw = SOURCES[lang](src) | added(lang); words = set(); removed = set()
    for w in raw:
        if w != w.lower() and lang != "en": continue
        w = fold(w, lang)
        if not ok.fullmatch(w): continue
        (removed if bad(w) else words).add(w)
    # how well known a word is: its rank among the words spoken in films
    rank = {}
    for l in open(f"{src}/freq_{lang}.txt", encoding="utf8"):
        w = fold(l.split()[0].lower(), lang)
        if w in words and w not in rank: rank[w] = len(rank)
    level = {w: 1 if rank.get(w, 1 << 30) > KNOWN or shy(w) or len(w) > 9 else 3 if rank[w] < EASY and len(w) <= 6 else 2 for w in words}
    import zlib; said = []
    # the letters and their points: in .known, as in the words people know, so that the board is full of them; in .words, as in the dictionary itself
    for ext, some in (("words", dict.fromkeys(words, 1)), ("known", {w: v for w, v in level.items() if v > 1})):
        count = collections.Counter(c for w in some for c in w); total = sum(count.values())
        weight = {c: max(1, round(1000 * count[c] / total / 4)) for c in abc}
        points = {c: min(9, max(1, round(1 + 1.9 * math.log2(max(1.0, 0.05 / max(count[c] / total, 1e-4)))))) for c in abc}
        edges = graph(sorted(some.items())); out = bytearray(b"GBW1" + struct.pack(">i", len(abc)))
        for c in abc: out += struct.pack(">HBBB", ord(c), weight[c], points[c], c in VOWELS[lang])
        out += struct.pack(">i", len(edges))
        for c, last, v, to in edges: out += struct.pack(">I", abc.index(c) << 27 | last << 26 | v << 24 | to)
        d = f"{ROOT}/app/src/main/assets/words"; os.makedirs(d, exist_ok=True); open(f"{d}/{lang}.{ext}", "wb").write(out)
        said.append(f"{ext} {len(some)} words, {len(out) // 1024} KB ({len(zlib.compress(bytes(out), 9)) // 1024} KB in the APK)")
    print(f"{lang}: " + "; ".join(said) + f"; {sum(v == 3 for v in level.values())} easy, {len(removed)} removed")
    if report:
        for name, s in (("words", sorted(words)), ("removed", sorted(removed)), ("easy", sorted((w for w in level if level[w] == 3), key=rank.get)), ("known", sorted((w for w in level if level[w] == 2), key=rank.get))):
            open(f"{report}/{lang}_{name}.txt", "w", encoding="utf8").write("\n".join(s))
        print("  ", " ".join(f"{c}{weight[c]}/{points[c]}" for c in abc))


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf8"); sys.setrecursionlimit(10000); rep = sys.argv[2] if len(sys.argv) > 2 else None
    if rep: os.makedirs(rep, exist_ok=True)
    for lang in sys.argv[3:] or ALPHABET: build(lang, sys.argv[1], rep)
