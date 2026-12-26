# -*- coding: utf-8 -*-
"""
Maison de BrainRot — la garage, la pince, et la voix des animaux (sfx_hs_*.ogg) : de VRAIS enregistrements libres
(FSD50K, CC0 et CC BY ; Kenney, CC0), choisis et écoutés avec le propriétaire avant d'être intégrés.

    python scripts/make_house_sounds.py            -> écrit dans app/src/main/res/raw

Prises : FSD50K (extraits de Freesound, chacun sous sa licence ; ici seulement CC0 et CC BY), « Sci-Fi Sounds »/
« Impact Sounds » de Kenney (CC0) et des boucles déjà présentes dans l'appli. Auteurs et licences : SOURCES ci-dessous
et CREDITS-ASSETS.md. Les prises validées (.tmp/sons/*.mp3, ignoré par git) sont transcodées telles quelles : le son
n'est pas retravaillé, seulement remis au format de l'appli. Dépendance : ffmpeg (PATH).

Fichier -> clip(s) FSD50K ou source (numéro Freesound -> auteur, licence, titre) :
    hs_cat_meow, hs_cat_meow_small        -- assets/sounds/cat.ogg (Wikimedia, voir la section des cris d'animaux),
                                             hauteur changée pour la seconde
    hs_cat_hello, hs_cat_hello_2          -- 415107, 262308 (steffcaffrey, CC0)
    hs_cat_purr, hs_cat_purr_2, hs_cat_purr_3 -- 401825 (jochen1988, CC0), 182854 (pitchtwit, CC0),
                                             427081 (SelsRoyalNavy, CC0)
    hs_dog_bark, hs_dog_bark_2            -- assets/sounds/dog.ogg (Wikimedia, coupé en deux)
    hs_dog_pant, hs_dog_pant_2            -- 221496 (AGFX, CC0)
    hs_dog_sniff                         -- 331449 (ralphwhitehead, CC0)
    hs_claw_motor                        -- sfx_gt_mini_loop.ogg de l'appli (une vraie visseuse), ralenti
    hs_claw_grab, hs_claw_drop            -- Impact Sounds, Kenney (CC0)
    hs_garage_door                       -- sfx_gt_mini_loop.ogg ralenti (le moteur) + Impact Sounds, Kenney (CC0, les lames)
    hs_pin_plunger                       -- 257052 (Jagadamba, CC BY)
    hs_pin_flipper, hs_pin_bumper, hs_pin_target -- Impact Sounds, Kenney (CC0)
    hs_pin_bell                          -- Impact Sounds, Kenney (CC0), hauteur changée
    hs_pin_bell_2                        -- 411749 (Natty23, CC BY)
    hs_pin_ball_out                      -- Impact Sounds, Kenney (CC0)
"""
import argparse
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SONS = ROOT / ".tmp" / "sons"
OUT = ROOT / "app" / "src" / "main" / "res" / "raw"

NAMES = {
    "pet_cat_meow.mp3": "sfx_hs_cat_meow.ogg",
    "pet_cat_meow_small.mp3": "sfx_hs_cat_meow_small.ogg",
    "pet_cat_hello_a.mp3": "sfx_hs_cat_hello.ogg",
    "pet_cat_hello_b.mp3": "sfx_hs_cat_hello_2.ogg",
    "pet_cat_purr_a.mp3": "sfx_hs_cat_purr.ogg",
    "pet_cat_purr_b.mp3": "sfx_hs_cat_purr_2.ogg",
    "pet_cat_purr_c.mp3": "sfx_hs_cat_purr_3.ogg",
    "pet_dog_bark_one.mp3": "sfx_hs_dog_bark.ogg",
    "pet_dog_bark_two.mp3": "sfx_hs_dog_bark_2.ogg",
    "pet_dog_pant_a.mp3": "sfx_hs_dog_pant.ogg",
    "pet_dog_pant_b.mp3": "sfx_hs_dog_pant_2.ogg",
    "pet_dog_sniff.mp3": "sfx_hs_dog_sniff.ogg",
    "house_claw_motor.mp3": "sfx_hs_claw_motor.ogg",
    "house_claw_grab.mp3": "sfx_hs_claw_grab.ogg",
    "house_claw_drop.mp3": "sfx_hs_claw_drop.ogg",
    "house_garage_door.mp3": "sfx_hs_garage_door.ogg",
    "pinball_plunger.mp3": "sfx_hs_pin_plunger.ogg",
    "pinball_flipper.mp3": "sfx_hs_pin_flipper.ogg",
    "pinball_bumper.mp3": "sfx_hs_pin_bumper.ogg",
    "pinball_target.mp3": "sfx_hs_pin_target.ogg",
    "pinball_bell.mp3": "sfx_hs_pin_bell.ogg",
    "pinball_bell_two.mp3": "sfx_hs_pin_bell_2.ogg",
    "pinball_ball_out.mp3": "sfx_hs_pin_ball_out.ogg",
}

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", default=str(SONS), help="où sont les prises validées (.mp3)")
    ap.add_argument("--only", default="", help="préfixes séparés par des virgules (cat,claw,pin...)")
    args = ap.parse_args()
    only = [p for p in args.only.split(",") if p]
    src_dir = Path(args.src)
    missing = [n for n in NAMES if not (src_dir / n).is_file()]
    if missing: sys.exit("prises manquantes : " + ", ".join(missing))
    done = 0
    for src, dst in NAMES.items():
        if only and not any(dst.replace("sfx_hs_", "").startswith(p) for p in only): continue
        out = OUT / dst
        r = subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", str(src_dir / src),
                            "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "5", str(out)])
        if r.returncode: sys.exit(f"échec : {src}")
        done += 1
    print(f"{done} sons écrits dans {OUT}")

if __name__ == "__main__":
    main()
