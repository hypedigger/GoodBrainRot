# -*- coding: utf-8 -*-
"""
Cubidou — sa banque de sons (sfx_cu_*.ogg), tirée de VRAIS enregistrements libres : blocs de bois, pas sur la pierre, poteries,
terre, sable et neige, feuillages, bocaux de verre, cailloux dans l'eau, ruisseau de forêt ; harpe, marimba et glockenspiel
pour les notes. On pose des centaines de cubes : tout est court, l'attaque est arrondie, l'aigu adouci, et chaque matière a
plusieurs prises. CubeMix.kt dit quand et à quel niveau.

    python scripts/make_cube_sounds.py --out DOSSIER        -> écrit les .ogg dans DOSSIER (à écouter d'abord)
    python scripts/make_cube_sounds.py --only block,water   -> seulement ces familles

Prises : FSD50K (extraits de Freesound, seulement CC0 et CC BY) et VSCO 2 Community Edition (CC0), téléchargées une fois dans
--cache (défaut : .tmp/cube_src, ignoré par git). Auteurs et licences : SOURCES et CREDITS-ASSETS.md.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import sound_bank as sb                                                                  # noqa: E402
from sound_bank import SR, even, norm, put                                               # noqa: E402
from make_sling_sounds import bell, bp, cut, dec, hit, lp, mix, n_, rate, sat, seamless, src, tail   # noqa: E402

# numéro Freesound -> (partie de FSD50K, licence, auteur, titre)
SOURCES = {
    "88910": ("dev", "CC BY", 'lsprice', 'gt11.aif'),
    "89859": ("dev", "CC BY", 'lsprice', 'pt01.aif'),
    "89860": ("dev", "CC BY", 'lsprice', 'pt02.aif'),
    "89866": ("dev", "CC BY", 'lsprice', 'pt08.aif'),
    "93959": ("dev", "CC BY", 'CGEffex', 'Concrete block hitting the ground.flac'),
    "106130": ("dev", "CC0", 'j1987', 'leafpilehit.wav'),
    "144946": ("dev", "CC0", 'Adam_N', 'Knock_3b.wav'),
    "156907": ("eval", "CC0", 'Elfman-Rox', 'Water drop'),
    "164593": ("dev", "CC0", 'Adam_N', 'Water splash 2.wav'),
    "164595": ("dev", "CC0", 'Adam_N', 'Water splash 6.wav'),
    "235496": ("dev", "CC0", 'ekfink', 'glass jar_tap_knuckle.wav'),
    "245676": ("dev", "CC0", 'TicAshfield', 'Walking On The Beach 02.aif'),
    "245686": ("dev", "CC0", 'TicAshfield', 'Walking On The Beach 01.aif'),
    "269298": ("dev", "CC BY", 'kwahmah_02', 'swoosh31.wav'),
    "269302": ("dev", "CC BY", 'kwahmah_02', 'swoosh35.wav'),
    "269316": ("dev", "CC BY", 'kwahmah_02', 'swoosh16.wav'),
    "269856": ("dev", "CC BY", 'iujhu', 'snow_9.wav'),
    "336608": ("dev", "CC0", 'Anthousai', 'music box - wind up 01.wav'),
    "386007": ("dev", "CC0", 'kessir', 'Rabbit Thump on Soil'),
    "386440": ("dev", "CC0", 'giddster', 'Water splash & drops 2'),
    "390849": ("dev", "CC0", 'nickyg11p', 'RustlingLeaves01.wav'),
    "403048": ("dev", "CC0", 'teadrinker', 'water_forest_stream_03_l.wav'),
    "403164": ("dev", "CC BY", 'FallujahQc', 'Footstep_Dirt.wav'),
    "406270": ("dev", "CC0", 'Anthousai', 'hit - wooden 04.wav'),
    "406271": ("dev", "CC0", 'Anthousai', 'hit - wooden 03.wav'),
    "406272": ("dev", "CC0", 'Anthousai', 'hit - wooden 02.wav'),
    "406273": ("dev", "CC0", 'Anthousai', 'hit - wooden 01.wav'),
    "406274": ("dev", "CC0", 'Anthousai', 'hit - wooden 08.wav'),
    "406275": ("dev", "CC0", 'Anthousai', 'hit - wooden 07.wav'),
    "406276": ("dev", "CC0", 'Anthousai', 'hit - wooden 06.wav'),
    "411070": ("dev", "CC0", 'Hjkloom11', 'Crumpling Leaves'),
    "412748": ("dev", "CC0", 'imagiatv', 'creek.MP3'),
    "413284": ("dev", "CC0", 'Timmeh515', 'Drawer Open and Close'),
    "419447": ("dev", "CC BY", 'Mativve', 'Snow step 3'),
    "422756": ("dev", "CC0", 'KieranKeegan', 'Footsteps_Stone_2.wav'),
    "427085": ("dev", "CC0", 'Maxyspb', 'Forest Birds singing'),
    "427297": ("dev", "CC0", 'tmrobin1', 'CABINET CLOSE.wav'),
    "427393": ("dev", "CC0", 'zembacraftworks', 'Tap on Wooden Table'),
    "428679": ("dev", "CC0", 'ClaudeDebussy', 'Single cricket up close'),
}
# orchestre (VSCO 2 CE, CC0) : nom court -> (fichier, note réelle en demi-tons MIDI)
G, M, H = "Percussion/Glock/glock_medium_%s.wav", "Percussion/Marimba/Marimba_hit_Outrigger_%s_loud_01.wav", "Strings/Harp/KSHarp_%s_mf.wav"
ORCH = {
    "gl_g5": (G % "G4", 79.08), "gl_c6": (G % "C5", 84.12), "gl_g6": (G % "G5", 91.12), "gl_c7": (G % "C6", 96.15), "gl_g7": (G % "G6", 103.16),
    "mb_c5": (M % "C4", 72.04), "mb_g5": (M % "G4", 78.98), "mb_b5": (M % "B4", 83.0), "mb_f6": (M % "F5", 88.98),
    "hp_c3": (H % "C3", 47.99), "hp_g3": (H % "G3", 54.89), "hp_f4": (H % "F4", 64.99), "hp_c5": (H % "C5", 71.89), "hp_e5": (H % "E5", 75.89), "hp_g5": (H % "G5", 78.95),
    "hp_b5": (H % "B5", 82.92), "hp_d6": (H % "D6", 85.93), "hp_a6": (H % "A6", 92.81), "log": ("Percussion/LogDrumHi_MedM_v2_rr1_Sum.wav", 0),
}
WOOD = ["406270", "406271", "406272", "406273", "406274", "406275", "406276"]
KNOCK = [.23, .40, .59]                                                                  # trois coups sur du bois massif (144946)
STONE = [.04, .53]                                                                       # deux pas sur la pierre (422756)
DIRT = [.41, .94, 1.43, 1.96, 2.40, 2.90, 3.35]                                          # des pas dans la terre (403164)
CRUSH = [.35, .95, 1.50, 1.95, 2.64, 3.02]                                               # des feuilles froissées (411070)
SHORE = [("245676", 4.51), ("245676", 5.41), ("245686", 7.83), ("245686", 4.41), ("245676", 5.12)]   # des pas sur une plage
PLOP = [2.04, 3.14, 1.10, 4.12, .16]                                                     # des gouttes rondes (156907)


def soft(x, ms=4.):
    """Attaque arrondie : le son garde son poids, pas son claquement."""
    m = n_(ms / 1000)
    x = x.copy()
    x[:m] *= np.sin(np.linspace(.12, np.pi / 2, m)) ** 1.3
    return x


def wood(i, r=1., tau=.03):
    return dec(rate(hit(WOOD[i % 7], .002, .25), r), tau, .003)


def knock(i, r=1., tau=.045):
    return dec(rate(hit("144946", KNOCK[i % 3], .3), r), tau, .005)


def table(i, r=1., tau=.06):
    """Le plateau de bois qui répond sous le choc : tout le corps du « toc » (427393)."""
    return dec(rate(hit("427393", .18, .32), r * [1., 1.05, .96, 1.02][i % 4]), tau, .006)


def slab(i, r=1., tau=.04):
    """Un bloc qui se pose sur du dur, sans éclat (93959)."""
    return dec(rate(hit("93959", [1.11, 2.65, 4.88][i % 3], .4), r), tau, .006)


def earth(i, r=1., tau=.04):
    return dec(rate(hit("403164", DIRT[i % 7], .3), r), tau, .006)


def leaf(i, sec=.16):
    return bp(cut("411070", CRUSH[i % 6], sec, .014, sec * .7), 600, 6000) if i % 2 else bp(cut("106130", .38 + .05 * (i % 4), sec, .014, sec * .7), 600, 6500)


def sand(i, sec=.18, r=1.):
    k, t = SHORE[i % 5]
    return rate(bp(hit(k, t, sec, fo=sec * .75), 350, 6000), r)


def snow(i, sec=.2):
    return bp(hit(["419447", "269856", "419447", "269856"][i % 4], [.16, .02, .28, .24][i % 4], sec, fo=sec * .7), 350, 5200)


def plop(i, r=1.):
    return rate(hit("156907", PLOP[i % 5], .28, fo=.16), r)


def tone(k, midi, sec, tau=None, cutoff=None, att=.0015):
    """Une note d'un vrai instrument, posée juste, au maillet doux."""
    x = src(k)
    x = cut(rate(x[max(0, int(np.argmax(np.abs(x) > .1)) - 60):], 2 ** ((midi - sb.sl.ORCH[k][1]) / 12)), 0, sec, att, sec * .5)
    x = dec(x, tau) if tau else x
    return lp(x, cutoff) if cutoff else x


def room(x, seed, wet=.06, rt=.12):
    return tail(x, rt, wet, 2600, seed=seed, low=300)


# ------------------------------------------------------------------------------------- poser : chaque matière
def block():
    for i in range(6):                                                                  # le cube laqué : un jouet de bois peint qui se pose sur un autre
        y = mix(.30, (wood(i, [.92, .98, .90, 1.0, .95, .88][i], .030), 0, .60), (bp(knock(i, [1.5, 1.62, 1.44, 1.55, 1.68, 1.5][i], .040), 180, 3000), .001, .45), (table(i, [1.62, 1.75, 1.55, 1.70, 1.82, 1.58][i], .048), .001, .85))
        put(f"block_{i + 1}", room(soft(bell(sat(y, 1.3), 420, 3, .8)), i), -19, top=4800, low=120, fade=.06)
    for i in range(4):                                                                  # la planche : plus longue, le bois brut répond
        y = mix(.36, (wood(i + 1, [.72, .76, .70, .74][i], .050), 0, .8), (knock(i, [1.12, 1.18, 1.08, 1.22][i], .060), .001, .4), (table(i, [1.18, 1.25, 1.12, 1.30][i], .070), .001, .9), (wood(i + 4, 1.05, .018), .030, .14))
        put(f"plank_{i + 1}", room(soft(bell(sat(y, 1.3), 330, 3, .8)), 10 + i), -18.5, top=4600, low=110, fade=.08)
    for i in range(4):                                                                  # la pierre : le pas sur la dalle, dense et mat
        s = dec(rate(hit("422756", STONE[i % 2], .3), [1.02, .96, 1.10, 1.06][i]), .045, .006)
        y = mix(.32, (s, 0, .7), (bp(slab(i, 1.8 + .12 * i, .05), 160, 3200), 0, .8), (lp(table(i, 1.0, .04), 700), 0, .3), (sand(i, .07, 1.3), .012, .14))
        put(f"stone_{i + 1}", room(soft(bell(sat(y, 1.4), 260, 3, .8), 2), 20 + i), -18, top=4600, low=105, fade=.07)
    for i in range(4):                                                                  # brique et tuile : la terre cuite
        a = dec(rate(hit(["89866", "89860", "89859", "89866"][i], [.0, .24, .02, .0][i], .5), [.60, .56, .62, .66][i]), .040, .003)
        s = dec(rate(hit("422756", STONE[i % 2], .3), [1.25, 1.32, 1.2, 1.4][i]), .030, .004)
        y = mix(.30, (bp(a, 220, 4200), 0, .62), (s, 0, .55), (bp(slab(i + 1, 2.4 + .1 * i, .035), 220, 3600), 0, .55), (lp(table(i, 1.45, .035), 1500), 0, .4))
        put(f"tile_{i + 1}", room(soft(sat(y, 1.3)), 30 + i), -18.5, top=4800, low=130, fade=.07)
    for i in range(3):                                                                  # le cube de verre : un bocal qu'on pose, jamais un tintement aigu
        a = dec(rate(hit("235496", [1.44, 1.65, 1.84][i], .165, fo=.09), [.92, 1.0, .86][i]), .085, .004)
        b = dec(rate(hit("88910", .09, .3), [.55, .62, .58][i]), .09)
        y = mix(.45, (bp(a, 260, 5000), 0, .9), (bp(b, 400, 4500), 0, .45), (table(i, 1.7, .03), 0, .35))
        put(f"glass_{i + 1}", room(soft(y), 40 + i, .08, .18), -20, top=5200, low=180, fade=.14)
    for i in range(2):                                                                  # la lampe : le pied de bois, le globe, et la lumière qui monte
        m = [76, 79][i]
        y = mix(.9, (wood(i, .95, .03), 0, .55), (bp(dec(rate(hit("235496", [1.44, 1.65][i], .16, fo=.09), 1.05), .06), 300, 4000), .012, .40), (tone("hp_e5", m, .8, .25, 2600, .02), .05, .42), (tone("gl_c6", m + 12, .7, .18, 3500, .02), .08, .13))
        put(f"lamp_{i + 1}", room(soft(y), 45 + i, .10, .3), -20, top=5200, low=150, fade=.3)


def ground():
    for i in range(4):                                                                  # une motte de terre et son herbe
        y = mix(.30, (earth(i, 1.12, .045), 0, 1.), (dec(rate(hit("386007", [.66, 3.89][i % 2], .25), .95), .04), 0, .45), (leaf(i, .20), .004, .26))
        put(f"earth_{i + 1}", soft(bell(sat(y, 1.4), 230, 3, .8), 3), -18.5, top=4600, low=100, fade=.10)
    for i in range(3):                                                                  # le sable qui se tasse
        y = mix(.34, (earth(i + 2, 1.05, .04), 0, .65), (sand(i, .26, .92), 0, .85), (sand(i + 2, .16, 1.1), .07, .30))
        put(f"sand_{i + 1}", soft(bell(sat(y, 1.2), 240, 3, .8), 4), -19.5, top=5000, low=110, fade=.14)
        y = mix(.36, (earth(i + 3, .98, .045), 0, .55), (snow(i, .22), .002, .90), (snow(i + 1, .16), .08, .35))   # la neige qui crisse sous la paume
        put(f"snow_{i + 1}", soft(bell(sat(y, 1.2), 300, 3, .8), 4), -19.5, top=5000, low=110, fade=.14)
    for i in range(4):                                                                  # un arbre qu'on plante : le tronc, puis les feuilles
        y = mix(.52, (wood(i, .70, .035), 0, .42), (earth(i + 1, 1.0, .045), 0, .75), (bp(cut("390849", [3.55, 4.79, 6.36, 4.79][i] - .05, .42, .05, .28), 400, 5500), .02, .42), (lp(leaf(i, .34), 4200), .03, .42))
        put(f"tree_{i + 1}", soft(sat(y, 1.2), 3), -19.5, top=5200, low=110, fade=.18)
    for i in range(3):                                                                  # une fleur : presque rien, frais et rond
        y = mix(.32, (leaf(i + 1, .16), 0, .40), (bp(plop(i, .92 + .06 * i), 250, 3000), .006, .55), (earth(i, 1.5, .02), 0, .35))
        put(f"flower_{i + 1}", soft(y, 3), -21, top=5000, low=180, fade=.1)


def water():
    for i in range(3):                                                                  # une case d'eau : un caillou rond dans un bassin
        a = rate(cut(["164595", "164593", "164595"][i], [.96, .12, .96][i], .62, .004, .35), [1.0, .94, 1.12][i])
        y = mix(.66, (lp(a, 4200), 0, 1.), (plop(i, .85), .01, .35), (plop(i + 2, 1.12), .15, .16))
        put(f"water_{i + 1}", soft(y, 3), -19.5, top=4600, low=140, fade=.25)
    for i in range(3):                                                                  # il entre dans l'eau, il nage
        a = bp(cut("386440", [.60, 2.02, 5.52][i], .55, .03, .35), 250, 4800)
        y = mix(.62, (a, 0, .8), (rate(cut(["164593", "164595", "164593"][i], [.12, .96, .59][i], .5, .004, .3), .82), .02, .75), (plop(i, .7), .05, .25))
        put(f"splash_{i + 1}", soft(y, 5), -19.5, top=4800, low=130, fade=.25)
    a = even(bp(src("403048")[n_(.3):n_(6.6)], 260, 5200), 5, .5)                       # le ruisseau de l'île : proche, clair, sans une goutte qui revient en refrain
    b = even(bp(src("412748")[n_(12.):n_(18.3)], 220, 3800), 5, .5)
    put("stream", bell(seamless(norm(a) * .8 + norm(b), .8), 700, 2.5, .8), -24, top=4600, low=200, loop=True, q=2)


# ------------------------------------------------------------------------------------- enlever, revenir, refuser
def hand():
    for i in range(4):                                                                  # le cube se décolle : un petit « pop » de bois creux
        p = bp(plop(i, [1.02, 1.10, .96, 1.06][i]), 200, 3200)
        y = mix(.24, (p, .004, .80), (wood(i + 2, 1.25, .014), 0, .45), (cut("269316", .0, .16, .02, .11), .01, .10))
        put(f"off_{i + 1}", soft(y, 3), -20.5, top=4800, low=160, fade=.07)
    for i in range(3):                                                                  # rien ne se pose là : un coup feutré, sans reproche
        y = mix(.22, (lp(table(i, .86 + .05 * i, .045), 800), 0, 1.), (lp(knock(i, .8, .03), 900), 0, .3))
        put(f"nope_{i + 1}", soft(y, 4), -22.5, top=2400, low=110, fade=.06)
    put("undo", soft(mix(.22, (wood(4, 1.25, .016), 0, .7), (wood(1, 1.02, .018), .055, .6), (plop(1, .9), .055, .25)), 3), -22, top=4500, low=150, fade=.06)
    put("redo", soft(mix(.22, (wood(1, 1.02, .016), 0, .6), (wood(4, 1.25, .018), .055, .7), (plop(1, 1.1), .055, .25)), 3), -22, top=4500, low=150, fade=.06)
    put("ui", soft(mix(.12, (wood(5, 1.15, .018), 0, .9), (dec(rate(hit("log", .002, .12), 1.5), .015), 0, .3)), 3), -22, top=4500, low=150, fade=.04)
    for i in range(2):                                                                  # la petite porte de bois : le loquet, le battant, le butoir
        slide = bp(cut("413284", [1.15, 4.30][i], .24, .05, .14), 220, 3200)
        a = mix(.42, (dec(rate(hit("336608", [.17, 3.77][i], .1), .62), .012), 0, .22), (wood(i, 1.1, .02), .004, .55), (slide, .03, .30), (table(i, 1.3, .035), .20, .45))
        put(f"open_{i + 1}", room(soft(a, 3), 60 + i), -20, top=4600, low=130, fade=.1)
        b = mix(.42, (slide[::-1].copy(), 0, .26), (dec(rate(hit("427297", 1.82, .3), 1.15), .05), .13, .55), (table(i + 1, 1.05, .06), .13, .85), (dec(rate(hit("336608", [2.64, .41][i], .1), .6), .012), .155, .18))
        put(f"close_{i + 1}", room(soft(a * 0 + b[:len(a)], 3), 64 + i), -19, top=4400, low=110, fade=.1)


# ------------------------------------------------------------------------------------- la promenade
def feet():
    for i in range(4):                                                                  # de petits pieds déguisés
        put(f"grass_{i + 1}", soft(mix(.17, (earth(i, 1.45, .022), 0, .9), (leaf(i + 1, .13), .003, .42)), 3), -24, top=4800, low=150, fade=.06)
        put(f"wooden_{i + 1}", soft(mix(.15, (table(i, 1.75 + .08 * i, .026), 0, .9), (wood(i, 1.15, .012), 0, .25)), 3), -24, top=3800, low=140, fade=.05)
        put(f"hard_{i + 1}", soft(mix(.15, (dec(rate(hit("422756", STONE[i % 2], .2), [1.35, 1.42, 1.5, 1.28][i]), .020), 0, 1.), (earth(i, 1.6, .015), 0, .4)), 3), -24, top=4200, low=150, fade=.05)
    for i in range(3):
        put(f"beach_{i + 1}", soft(mix(.19, (sand(i, .15, 1.05), 0, .9), (earth(i, 1.4, .02), 0, .4)), 4), -24.5, top=4800, low=160, fade=.08)
        put(f"crisp_{i + 1}", soft(mix(.20, (snow(i, .15), 0, .9), (earth(i + 1, 1.3, .02), 0, .35)), 4), -24.5, top=4800, low=160, fade=.08)
        put(f"land_{i + 1}", soft(bell(sat(mix(.26, (earth(i + 2, 1.05, .045), 0, .9), (dec(rate(hit("386007", [.66, 3.89, .66][i], .25), .85), .045), 0, .6), (leaf(i, .16), .004, .20)), 1.4), 230, 3, .8), 3), -20.5, top=4000, low=100, fade=.09)
    for i in range(2):                                                                  # l'élan : l'étoffe du costume et un petit souffle
        put(f"hop_{i + 1}", soft(mix(.26, (bp(cut(["269302", "269298"][i], .02, .22, .05, .14), 250, 3800), 0, .45), (earth(i, 1.5, .015), 0, .45), (plop(i + 1, .85), .02, .22)), 3), -23, top=4200, low=150, fade=.1)


# ------------------------------------------------------------------------------------- les notes
def notes():
    """Une lame de bois au maillet doux, une corde de harpe dessous : quatre hauteurs (do, sol, ré, la), deux prises.
    CubeMix place les autres notes de la gamme de cinq sons en variant un peu la vitesse."""
    for i, m in enumerate((72, 79, 86, 93)):
        for j in range(2):
            k = [["mb_c5", "mb_g5"], ["mb_g5", "mb_c5"], ["mb_b5", "mb_f6"], ["mb_f6", "mb_b5"]][i][j]
            h = ["hp_c5", "hp_g5", "hp_d6", "hp_a6"][i]
            y = mix(.62, (tone(k, m, .55, .13, 3200, .004), 0, .85), (tone(h, m, .6, .16, 2800, .004), 0, .30), (tone("gl_c6", m, .4, .06, 3500, .003), 0, .05))
            put(f"note_{i + 1}{'ab'[j]}", room(y, 70 + 4 * j + i, .08, .25), -20, top=5200, low=200, fade=.25)
    # le plan est réussi : quatre notes qui montent, sans éclat (il va ressortir souvent)
    h = [(0, "hp_c5", 72), (.10, "hp_e5", 76), (.20, "hp_g5", 79), (.30, "hp_b5", 84)]
    y = mix(1.6, *[(tone(k, m, 1.2, .40, 3200), t, .5) for t, k, m in h], *[(tone("mb_c5", m, .5, .12, 2500), t, .30) for t, _, m in h], (tone("gl_g6", 91, .9, .22, 5000), .40, .10))
    put("good", tail(y, .6, .11, 3500, seed=80, low=300), -19, top=6500, low=120, fade=.5)
    # la fête : la même couleur, plus ample, posée sur une basse de harpe
    h = [(0, "hp_c3", 48, .8), (0, "hp_g3", 55, .5), (0, "hp_c5", 72, .5), (.13, "hp_e5", 76, .5), (.26, "hp_g5", 79, .5), (.42, "hp_f4", 65, .5), (.42, "hp_c3", 53, .7), (.42, "hp_d6", 81, .5), (.62, "hp_g3", 55, .7), (.62, "hp_g5", 79, .45),
         (.86, "hp_c3", 48, .9), (.86, "hp_g3", 55, .6), (.86, "hp_f4", 64, .55), (.86, "hp_c5", 72, .55), (.90, "hp_e5", 76, .5), (.94, "hp_g5", 79, .5), (.98, "hp_b5", 84, .5), (1.02, "hp_d6", 88, .4)]
    y = mix(3.0, *[(tone(k, m, 2.0, .7, 4500), t, g) for t, k, m, g in h], *[(tone(["mb_c5", "mb_g5"][m > 76], m, .7, .16, 3500), t, .32) for t, m in ((0, 72), (.13, 76), (.26, 79), (.42, 81), (.62, 79), (.74, 76), (.86, 72), (.86, 79))],
            *[(tone("gl_g6", m, 1.3, .32, 6000), t, .10) for t, m in ((.86, 84), (.94, 88), (1.02, 91))])
    put("win", tail(y, .9, .13, 3800, seed=81, low=250), -17, top=7000, low=95, fade=.7)
    # le jour s'en va : deux cordes qui descendent et un grillon ; il revient : elles remontent, un oiseau répond
    c = bp(cut("428679", .4, 1.3, .35, .6), 1800, 5600)
    y = mix(2.0, (tone("hp_g5", 79, 1.2, .40, 2400, .01), 0, .55), (tone("hp_e5", 74, 1.4, .50, 2200, .01), .18, .5), (tone("hp_f4", 67, 1.6, .60, 2000, .01), .36, .5), (c, .55, .07))
    put("night", tail(y, .8, .14, 3000, seed=82, low=300), -21, top=5600, low=150, fade=.6)
    b = bp(cut("427085", 3.0, 1.1, .25, .5), 1800, 6000)
    y = mix(1.9, (tone("hp_f4", 67, 1.2, .40, 2600, .01), 0, .5), (tone("hp_c5", 72, 1.3, .45, 2800, .01), .16, .5), (tone("hp_e5", 76, 1.5, .55, 3200, .01), .32, .55), (b, .50, .09))
    put("day", tail(y, .8, .13, 3500, seed=83, low=300), -21, top=6000, low=150, fade=.6)


FAM = dict(block=block, ground=ground, water=water, hand=hand, feet=feet, notes=notes)
if __name__ == "__main__":
    sb.run("cu", FAM, SOURCES, ORCH, "cube_src")
