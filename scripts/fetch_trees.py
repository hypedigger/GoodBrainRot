# -*- coding: utf-8 -*-
"""
Photos du quiz « Devine l'arbre » (assets/trees/), depuis Wikimedia Commons.

Chaque arbre a UNE photo choisie à la main : l'arbre entier quand c'est sa silhouette que l'on connaît (sapin,
saule pleureur, baobab…), sinon la branche avec ses fruits, ses fleurs ou ses cônes (cerisier, olivier,
châtaignier…). Nette, bien éclairée, sans étiquette, personne, montage ni texte. L'espèce est vérifiée dans la
description et les catégories de Commons, pas seulement dans le nom du fichier. Licences libres uniquement
(CC0, domaine public, CC BY, CC BY-SA).

Le script retélécharge chaque fichier, le recadre (boîte en fractions de l'image d'origine, proche du carré comme
les cases du quiz), le réduit à 560 px de grand côté (JPEG q85) et affiche les lignes de crédits à coller dans
CREDITS-ASSETS.md.

Usage (depuis la racine du dépôt) :
    python scripts/fetch_trees.py              # tous les arbres
    python scripts/fetch_trees.py fir oak      # seulement ceux-ci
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
OUT = ROOT / "app" / "src" / "main" / "assets" / "trees"
API = "https://commons.wikimedia.org/w/api.php"
UA = {"User-Agent": "educational-app-image-fetcher/1.0 (python-requests)"}
SIZE = 560          # grand côté de l'image finale (px)
WORK = 1600         # largeur de la vignette Commons téléchargée avant recadrage

# clé (= content/trees.json) -> (fichier Commons, recadrage (gauche, haut, droite, bas) en fractions)
TREES = {
    "fir": ("File:Abies alba Silesian Beskids.jpg", (0, 0.045, 1, 0.712)),
    "apple_tree": ("File:Zomer zijden hemdje appel. Oud appelras. Locatie De Kruidhof.JPG", (0.08, 0, 0.83, 1)),
    "cherry_tree": ("File:Benimarfull, cireres a l'arbre.jpg", (0.2, 0, 0.928, 1)),
    "palm_tree": ("File:Fénix (Phoenix canariensis) - Flickr - Alejandro Bayer.jpg", (0, 0.05, 1, 0.717)),
    "oak": ("File:Quercus robur 3 RF.jpg", (0, 0.2, 1, 0.95)),
    "orange_tree": ("File:2022-03-28 08 15 14 Oranges on a tree along West Evelyn Avenue in Sunnyvale, Santa Clara County, California.jpg", (0.22, 0, 0.97, 1)),
    "lemon_tree": ("File:Lemon April 2015-2.jpg", (0, 0.15, 1, 0.893)),
    "banana_tree": ("File:At Tenerife 2022 227.jpg", (0, 0.1, 1, 0.767)),
    "pine": ("File:Cône mature de pin d'alep (Pinus halepensis).JPG", (0.29, 0, 0.957, 1)),
    "olive_tree": ("File:Air Olive 1.JPG", (0.3, 0, 0.999, 1)),
    "pear_tree": ("File:Pear in tree 0465.jpg", (0.2, 0, 0.869, 1)),
    "chestnut_tree": ("File:Frucht der Edelkastanie.jpg", (0.2, 0, 0.95, 1)),
    "birch": ("File:Dülmen, Hausdülmen, Bäume -- 2022 -- 9636.jpg", (0, 0.1, 1, 0.9)),
    "weeping_willow": ("File:Cornjum, Martenastate, (tuin) 03.jpg", (0.31, 0.14, 0.99, 0.74)),
    "coconut_palm": ("File:A gift to Badagry People.jpg", (0.04, 0, 0.95, 0.683)),
    "horse_chestnut": ("File:Gebarsten bolster van een paardenkastanje (Aesculus) 20-09-2020 (d.j.b.) 03.jpg", (0.12, 0, 0.787, 1)),
    "hazel": ("File:Hazelnoten aan een hazelaar 19-08-2026 (d.j.b.) 02.jpg", (0.08, 0, 0.984, 1)),
    "maple": ("File:Acer platanoides in autumn colors.JPG", (0, 0.05, 1, 0.774)),
    "walnut_tree": ("File:Juglans regia Echte Walnussfrucht 3.jpg", (0.12, 0, 0.812, 1)),
    "plum_tree": ("File:22.8.20 1 Lcovice to Malenice 26 (50256481232).jpg", (0.2, 0, 0.867, 1)),
    "fig_tree": ("File:2017-08-03 Fruit on a Fig-tree, Pinhal, Albufeira (1).JPG", (0.2, 0, 0.95, 1)),
    "peach_tree": ("File:Peaches.jpg", (0.22, 0, 0.887, 1)),
    "apricot_tree": ("File:Apricot fruits on tree, Niğde 2017-08-05 01-1.jpg", (0.08, 0, 0.818, 1)),
    "holly": ("File:Fruits of holly (Ilex aquifolium). Locatie, Jonkersvallei.jpg", (0.13, 0, 0.813, 1)),
    "plane_tree": ("File:Bark of Platanus x hispanica (1).jpg", (0, 0.2, 1, 0.924)),
    "poplar": ("File:Populus nigra f. italica 50D 5207.jpg", (0, 0.04, 1, 0.707)),
    "cypress": ("File:Cupressus grove at Tuscany field.jpg", (0.4, 0.06, 0.825, 0.815)),
    "japanese_cherry": ("File:Cherry blossoms against the sky (alt crop), Virginia Lynn Cooper memorial tree, Charlton Town Common 2026-05-02.jpg", (0.05, 0, 0.85, 1)),
    "baobab": ("File:Adansonia grandidieri04.jpg", (0, 0.15, 1, 0.9)),
    "umbrella_pine": ("File:Pinus pinea on Palatine Hill.jpg", (0.06, 0, 0.952, 1)),
    "cacao_tree": ("File:Cabosse de cacao à São Tomé (12).jpg", (0, 0.2, 1, 0.867)),
    "tangerine_tree": ("File:Mandarinier Gortyne.jpg", (0, 0.1, 1, 0.965)),
    "cedar": ("File:Cedrus libani @ Arboretum de la Vallée-aux-Loups.jpg", (0.06, 0, 0.81, 1)),
    "avocado_tree": ("File:Kol-i010-.jpg", (0.24, 0, 0.907, 1)),
    "mango_tree": ("File:Manga Tommy Atkins.jpg", (0.33, 0, 0.997, 1)),
    "linden": ("File:Blüten der Sommerlinde.JPG", (0.14, 0, 0.89, 1)),
    "sequoia": ("File:Yosemite National Park (CA, USA), Mariposa Grove of Giant Sequoias -- 2022 -- 2766-8.jpg", (0.17, 0, 0.837, 1)),
    "acacia": ("File:Acacia (Vachellia tortilis), parque nacional Serengueti, Tanzania, 2024-05-26, DD 26.jpg", (0.13, 0, 0.797, 1)),
    "japanese_maple": ("File:Japanese maple leaves.jpg", (0.17, 0, 0.775, 1)),
    "almond_tree": ("File:Ripe almond along Glenwood Avenue, September 2023-6908.jpg", (0.13, 0, 0.903, 1)),
    "pomegranate_tree": ("File:Схолари, гранат.jpg", (0, 0, 1, 1)),
    "coffee_tree": ("File:Café Plantage in Armenia 37.jpg", (0.36, 0, 0.923, 1)),
    "ginkgo": ("File:BE gingko fruit.JPG", (0.18, 0, 0.93, 1)),
    "larch": ("File:Ruches et mélèzes, Zinal, Valais.jpg", (0.49, 0.03, 0.98, 0.814)),
    "rowan": ("File:Efremov - 2026 - Rowan berries on Red Square11.jpg", (0.03, 0, 0.8, 1)),
    "quince_tree": ("File:Cydonia oblonga 'Portugal' 5Dsr 2396.jpg", (0, 0.04, 1, 0.707)),
    "papaya_tree": ("File:2016 Singapur, Ogrody botaniczne (167).jpg", (0, 0.16, 1, 0.827)),
    "persimmon_tree": ("File:2023-11-19 11 50 19 Asian persimmon branches laden with fruit along Seven Oaks Lane in the Mountainview section of Ewing Township, Mercer County, New Jersey.jpg", (0.25, 0, 1, 1)),
    "strawberry_tree": ("File:Arbutus unedo 20241115b.jpg", (0.17, 0, 0.92, 1)),
    "monkey_puzzle": ("File:Araucaria araucana kz23.jpg", (0, 0.03, 1, 0.712)),
}

# champ « auteur » encombré d'un texte de licence sur Commons : le nom seul
AUTHORS = {"fig_tree": "Kolforn"}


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
    return f"| `{key}.jpg` | [{title}]({page}) | {AUTHORS.get(key) or clean(md.get('Artist', {}).get('value'))} | {lic_cell} |"


def main():
    keys = sys.argv[1:] or list(TREES)
    rows = []
    for key in keys:
        title, box = TREES[key]
        rows.append(fetch(key, title, box))
        print(rows[-1], flush=True)
        time.sleep(0.5)


if __name__ == "__main__":
    main()
