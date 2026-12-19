# -*- coding: utf-8 -*-
"""
Photos du quiz « Devine la fleur » (assets/flowers/), depuis Wikimedia Commons.

Chaque fleur a UNE photo choisie à la main parmi les images de qualité de Commons (Featured / Quality images
d'abord) : une seule fleur (ou la grappe typique : lilas, glycine, muguet, lavande…), nette, bien éclairée,
dans sa couleur la plus courante, sans texte ni montage. Licences libres uniquement (CC0, domaine public,
CC BY, CC BY-SA).

Le script retélécharge chaque fichier, le recadre (boîte en fractions de l'image d'origine, centrée sur la
fleur, proche du carré comme les cases du quiz), le réduit à 560 px de grand côté (JPEG q85) et affiche les
lignes de crédits à coller dans CREDITS-ASSETS.md.

Usage (depuis la racine du dépôt) :
    python scripts/fetch_flowers.py              # toutes les fleurs
    python scripts/fetch_flowers.py rose tulip   # seulement celles-ci
"""
import io
import re
import sys
import time
import urllib.parse
from pathlib import Path

import requests
from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app" / "src" / "main" / "assets" / "flowers"
API = "https://commons.wikimedia.org/w/api.php"
UA = {"User-Agent": "GoodBrainRotFlowers/1.0 (app educative; +https://github.com/hypedigger/GoodBrainRot)"}
SIZE = 560          # grand côté de l'image finale (px)
WORK = 1600         # largeur de la vignette Commons téléchargée avant recadrage

# clé (= content/flowers.json) -> (fichier Commons, recadrage (gauche, haut, droite, bas) en fractions)
FLOWERS = {
    "rose": ("File:Efremov - 2025 - Red Rose, Streletsky Descent1.jpg", (0.12, 0.02, 0.84, 0.87)),
    "tulip": ("File:Tulip lily-flowered cv. 107.JPG", (0.1, 0.05, 0.98, 0.71)),
    "sunflower": ("File:Sonnenblume Helianthus 1.JPG", (0.0, 0.0, 1.0, 1.0)),
    "oxeye_daisy": ("File:Leucanthemum vulgare qtl1.jpg", (0.0, 0.0, 1.0, 1.0)),
    "poppy": ("File:Dülmen, Fröbelstraße, Mohn am Feldrand -- 2021 -- 9174.jpg", (0.14, 0.12, 0.74, 0.92)),
    "dandelion": ("File:Taraxacum Porto Covo January 2022-2.jpg", (0.0, 0.0, 1.0, 1.0)),
    "lavender": ("File:Lavande off FR 2012.jpg", (0.3, 0.0, 0.97, 1.0)),
    "lily_of_the_valley": ("File:Lelietje-van-dalen of meiklokje (Convallaria majalis). 14-05-2021 (actm.) 01.jpg", (0.0, 0.09, 1.0, 0.82)),
    "daffodil": ("File:Fleur de narcisse jaune (Narcissus pseudonarcissus).jpg", (0.18, 0.02, 0.82, 0.97)),
    "daisy": ("File:Bellis in May.jpg", (0.1, 0.0, 0.8, 1.0)),
    "orchid": ("File:Orchidaceae flowers - magenta colour.jpg", (0.2, 0.0, 0.93, 1.0)),
    "lily": ("File:Lilium candidum 1.jpg", (0.2, 0.0, 0.95, 1.0)),
    "cornflower": ("File:Bayreuth 2012 - Centaurea cyanus 06.jpg", (0.05, 0.0, 0.86, 1.0)),
    "hydrangea": ("File:Hydrangea Macrophylla A74078720240106.jpg", (0.25, 0.05, 0.735, 0.75)),
    "pansy": ("File:Великий Новгород. Великая улица, анютины глазки 02.jpg", (0.1, 0.0, 0.88, 1.0)),
    "iris": ("File:Schwertlilie -- 2025 -- 7598.jpg", (0.0, 0.05, 1.0, 0.717)),
    "geranium": ("File:Pelargonium-Sitia-Crete-1.jpg", (0.12, 0.0, 0.79, 1.0)),
    "violet": ("File:Viola odorata 20210226.jpg", (0.185, 0.05, 0.875, 0.97)),
    "peony": ("File:Pörtschach Winklern 10.-Oktober-Straße 67 Paeonia lactiflora 24052014 2075.jpg", (0.05, 0.0, 0.71, 1.0)),
    "mimosa": ("File:Mimosa Colombe d'Or Saint Paul de Vence.JPG", (0.1, 0.0, 0.85, 1.0)),
    "lilac": ("File:Сирень в Южно-Приморском парке 26.jpg", (0.0, 0.0, 0.75, 1.0)),
    "chrysanthemum": ("File:Chrysanthemum × morifolium Dompierre 1.jpg", (0.02, 0.0, 0.686, 1.0)),
    "forget_me_not": ("File:Myosotis scorpioides Stappitzer See 01.jpg", (0.29, 0.1, 0.815, 0.8)),
    "hyacinth": ("File:Hyacinthus orientalis et apis melifera.jpg", (0.22, 0.0, 0.734, 0.75)),
    "dahlia": ("File:Dahlia x hortensis, jardín botánico de Tallinn, Estonia, 2012-08-13, DD 01.JPG", (0.0, 0.0, 1.0, 1.0)),
    "buttercup": ("File:Ranunculus repens 06.jpg", (0.0, 0.1, 1.0, 0.85)),
    "snowdrop": ("File:Galanthus nivalis close-up aka.jpg", (0.15, 0.0, 1.0, 0.85)),
    "crocus": ("File:20230312 Crocus vernus 02.jpg", (0.0, 0.0, 1.0, 1.0)),
    "primrose": ("File:Primevère Polyanthus (2).jpg", (0.0, 0.0, 0.62, 1.0)),
    "wisteria": ("File:Wisteria sinensis, Christchurch Botanic Gardens, Canterbury, New Zealand 22.jpg", (0.0, 0.1, 1.0, 0.759)),
    "carnation": ("File:Dianthus caryophyllus in China (1).jpg", (0.15, 0.0, 0.82, 1.0)),
    "nasturtium": ("File:Tropaeolum majus 2005 G1.jpg", (0.0, 0.0, 1.0, 1.0)),
    "water_lily": ("File:Nymphaea sp. or hybrid.jpg", (0.06, 0.0, 0.81, 1.0)),
    "cyclamen": ("File:Cyclamen persicum - Rakefet 2009.jpg", (0.0, 0.18, 1.0, 0.93)),
    "hibiscus": ("File:Hibiscus rosa-sinensis 22.jpg", (0.08, 0.0, 0.83, 1.0)),
    "magnolia": ("File:Magnoliali.jpg", (0.0, 0.05, 1.0, 0.945)),
    "camellia": ("File:Camellia japonica NBG.jpg", (0.12, 0.0, 0.783, 1.0)),
    "gerbera": ("File:Gerbera Daisy -- Gerbera Garvinea 'Sweet Glow'.jpg", (0.0, 0.1, 0.8, 1.0)),
    "edelweiss": ("File:Edelweiss Elsighorn 2.jpg", (0.0, 0.0, 1.0, 1.0)),
    "thistle": ("File:Mooie bloeiwijze van een Speerdistel (Cirsium vulgare) 01.jpg", (0.0, 0.1, 1.0, 0.848)),
    "heather": ("File:Calluna vulgaris RF.jpg", (0.06, 0.0, 0.81, 1.0)),
    "fuchsia": ("File:Fuchsia 'Multa'.JPG", (0.0, 0.08, 1.0, 0.83)),
    "lupin": ("File:Lupinus polyphyllus UA 2026 G4.jpg", (0.0, 0.03, 1.0, 0.697)),
    "snapdragon": ("File:Muflier FR 2012.jpg", (0.1, 0.0, 0.767, 1.0)),
    "foxglove": ("File:Digitalis Purpurea R02.jpg", (0.0, 0.1, 1.0, 0.728)),
    "amaryllis": ("File:Amaryllis -- Hippeastrum 'Kolibri'.jpg", (0.0, 0.0, 1.0, 1.0)),
    "rhododendron": ("File:Rhododendron ponticum actm 04.jpg", (0.0, 0.0, 1.0, 1.0)),
    "marigold": ("File:Ringelblume (Calendula officinalis) Blüte focus stack-20220623-RM-174041.jpg", (0.11, 0.0, 0.882, 1.0)),
    "bellflower": ("File:Campanula persicifolia kz06.jpg", (0.1, 0.0, 0.85, 1.0)),
    "begonia": ("File:蜆肉秋海棠 Begonia cucullata -香港動植物公園 Hong Kong Botanical Garden- (37962942065).jpg", (0.1, 0.0, 0.848, 1.0)),
}


def info(title):
    p = {"action": "query", "format": "json", "titles": title, "prop": "imageinfo",
         "iiprop": "url|size|extmetadata", "iiurlwidth": WORK}
    for _ in range(6):
        r = requests.get(API, params=p, headers=UA, timeout=60)
        if r.status_code == 200 and "error" not in r.json():
            page = next(iter(r.json()["query"]["pages"].values()))
            return page["imageinfo"][0]
        time.sleep(10)
    raise RuntimeError(f"API indisponible pour {title}")


def clean(html):
    t = re.sub(r"<[^>]+>", "", html or "")
    return " ".join(t.split()) or "unknown"


def fetch(key, title, box):
    ii = info(title)
    url = ii.get("thumburl") or ii["url"]
    for _ in range(4):
        r = requests.get(url, headers=UA, timeout=120)
        if r.status_code == 200:
            break
        time.sleep(10)
    r.raise_for_status()
    im = ImageOps.exif_transpose(Image.open(io.BytesIO(r.content))).convert("RGB")
    w, h = im.size
    l, t, rr, b = box
    im = im.crop((round(l * w), round(t * h), round(rr * w), round(b * h)))
    k = SIZE / max(im.size)
    if k < 1:
        im = im.resize((round(im.width * k), round(im.height * k)), Image.LANCZOS)
    OUT.mkdir(parents=True, exist_ok=True)
    im.save(OUT / f"{key}.jpg", quality=85, optimize=True)
    md = ii.get("extmetadata", {})
    lic = md.get("LicenseShortName", {}).get("value", "").strip()
    lic_url = md.get("LicenseUrl", {}).get("value", "").strip()
    lic_cell = f"[{lic}]({lic_url})" if lic_url else lic
    page = "https://commons.wikimedia.org/wiki/" + urllib.parse.quote(title.replace(" ", "_"), safe=":/(),_-.")
    return f"| `{key}.jpg` | [{title}]({page}) | {clean(md.get('Artist', {}).get('value'))} | {lic_cell} |"


def main():
    keys = sys.argv[1:] or list(FLOWERS)
    rows = []
    for key in keys:
        title, box = FLOWERS[key]
        rows.append(fetch(key, title, box))
        print(rows[-1], flush=True)
        time.sleep(0.5)


if __name__ == "__main__":
    main()
