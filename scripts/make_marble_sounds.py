# -*- coding: utf-8 -*-
"""
La machine à billes — sa banque de sons (sfx_ma_*.ogg), tirée de VRAIS enregistrements libres : billes de verre qui tombent les
unes sur les autres, pièces qui tournent dans un grand entonnoir, plats en verre, casseroles, blocs de bois, lames accordées.
Chaque choc est un empilement : le clic du verre, le corps de la matière touchée, un peu d'espace. MarbleMix.kt décide quand et
à quel niveau.

    python scripts/make_marble_sounds.py --out DOSSIER      -> écrit les .ogg dans DOSSIER (à écouter d'abord)
    python scripts/make_marble_sounds.py --only wood,loops  -> seulement ces familles

Prises : FSD50K (extraits de Freesound, seulement CC0 et CC BY) et VSCO 2 Community Edition (CC0), téléchargées une fois dans
--cache (défaut : .tmp/marble_src, ignoré par git). Auteurs et licences : SOURCES et CREDITS-ASSETS.md.
"""
import sys
from pathlib import Path

import numpy as np
from scipy import signal

sys.path.insert(0, str(Path(__file__).resolve().parent))
import sound_bank as sb                                                                  # noqa: E402
from sound_bank import SR, body, even, norm, put                                         # noqa: E402
from make_sling_sounds import bell, bp, cloud, cut, dec, hit, hp, lp, mix, n_, rate, rng, sat, seamless, snap, src, tail   # noqa: E402

# numéro Freesound -> (partie de FSD50K, licence, auteur, titre)
SOURCES = {
    "13959": ("dev", "CC0", 'adcbicycle', '7.wav'),
    "16031": ("dev", "CC0", 'hookhead', 'toycarwheels.wav'),
    "31295": ("dev", "CC BY", 'Corsica_S', 'ridged coin.flac'),
    "33931": ("dev", "CC0", 'Necrosensual', 'pot1.wav'),
    "33932": ("dev", "CC0", 'Necrosensual', 'pot2.wav'),
    "81736": ("dev", "CC BY", 'Kyster', 'bowl 01.wav'),
    "88853": ("dev", "CC BY", 'lsprice', 'gpt03.aif'),
    "88855": ("dev", "CC BY", 'lsprice', 'gpt05.aif'),
    "88857": ("dev", "CC BY", 'lsprice', 'gpt07.aif'),
    "89805": ("dev", "CC BY", 'lsprice', 'md02.aif'),
    "89809": ("dev", "CC BY", 'lsprice', 'md06.aif'),
    "89811": ("dev", "CC BY", 'lsprice', 'md08.aif'),
    "89812": ("dev", "CC BY", 'lsprice', 'md09.aif'),
    "89834": ("dev", "CC BY", 'lsprice', 'mhs06.aif'),
    "89859": ("dev", "CC BY", 'lsprice', 'pt01.aif'),
    "89860": ("dev", "CC BY", 'lsprice', 'pt02.aif'),
    "89866": ("dev", "CC BY", 'lsprice', 'pt08.aif'),
    "164581": ("dev", "CC0", 'Adam_N', 'Pan impact 9.wav'),
    "188892": ("dev", "CC BY", 'plingativator', 'ticktock_block.wav'),
    "191172": ("dev", "CC BY", 'cahen', 'Roul03.aiff'),
    "191175": ("dev", "CC BY", 'cahen', 'Roulement01.aiff'),
    "269298": ("dev", "CC BY", 'kwahmah_02', 'swoosh31.wav'),
    "269302": ("dev", "CC BY", 'kwahmah_02', 'swoosh35.wav'),
    "269316": ("dev", "CC BY", 'kwahmah_02', 'swoosh16.wav'),
    "336608": ("dev", "CC0", 'Anthousai', 'music box - wind up 01.wav'),
    "346696": ("dev", "CC0", 'Adam_N', 'Chink_04.wav'),
    "346697": ("dev", "CC0", 'Adam_N', 'Chink_03.wav'),
    "346699": ("dev", "CC0", 'Adam_N', 'Chink_01.wav'),
    "349267": ("dev", "CC0", 'Adam_N', 'Clatter wood_08.wav'),
    "383635": ("dev", "CC0", 'pjcohen', 'Standup_Bass_Stop_Bartok_C#2.wav'),
    "383645": ("dev", "CC0", 'pjcohen', 'Standup_Bass_Stop_Bartok_D2.wav'),
    "383664": ("dev", "CC0", 'pjcohen', 'Standup_Bass_Stop_Bartok_E1.wav'),
    "387753": ("dev", "CC BY", 'Jagadamba', 'Slap 10'),
    "406270": ("dev", "CC0", 'Anthousai', 'hit - wooden 04.wav'),
    "406271": ("dev", "CC0", 'Anthousai', 'hit - wooden 03.wav'),
    "406272": ("dev", "CC0", 'Anthousai', 'hit - wooden 02.wav'),
    "406273": ("dev", "CC0", 'Anthousai', 'hit - wooden 01.wav'),
    "406274": ("dev", "CC0", 'Anthousai', 'hit - wooden 08.wav'),
    "406275": ("dev", "CC0", 'Anthousai', 'hit - wooden 07.wav'),
    "406276": ("dev", "CC0", 'Anthousai', 'hit - wooden 06.wav'),
    "406277": ("dev", "CC0", 'Anthousai', 'hit - wooden 05.wav'),
    "406278": ("dev", "CC0", 'Anthousai', 'hit - wooden 09.wav'),
    "406285": ("dev", "CC0", 'Anthousai', 'hit - wooden spoon - dropped onto counter 04.wav'),
    "416619": ("dev", "CC0", 'davidqr', 'clock ticking fast'),
    "427389": ("dev", "CC0", 'zembacraftworks', 'Glass Tap'),
    "427393": ("dev", "CC0", 'zembacraftworks', 'Tap on Wooden Table'),
}
# orchestre (VSCO 2 CE, CC0) : nom court -> (fichier, note réelle en demi-tons MIDI)
G, M = "Percussion/Glock/glock_medium_%s.wav", "Percussion/Marimba/Marimba_hit_Outrigger_%s_loud_01.wav"
ORCH = {
    "gl_g5": (G % "G4", 79.08), "gl_c6": (G % "C5", 84.12), "gl_g6": (G % "G5", 91.12), "gl_c7": (G % "C6", 96.15), "gl_g7": (G % "G6", 103.16), "gl_c8": (G % "C7", 108.24),
    "mb_c5": (M % "C4", 72.04), "mb_g5": (M % "G4", 78.98), "mb_b5": (M % "B4", 83.0), "mb_f6": (M % "F5", 88.98),
    "hp_g3": ("Strings/Harp/KSHarp_G3_mf.wav", 54.89), "hp_c5": ("Strings/Harp/KSHarp_C5_mf.wav", 71.89), "hp_e5": ("Strings/Harp/KSHarp_E5_mf.wav", 75.89), "hp_g5": ("Strings/Harp/KSHarp_G5_mf.wav", 78.95),
    "hp_c3": ("Strings/Harp/KSHarp_C3_mf.wav", 47.99), "hp_f4": ("Strings/Harp/KSHarp_F4_mf.wav", 64.99), "hp_b5": ("Strings/Harp/KSHarp_B5_mf.wav", 82.92), "hp_d6": ("Strings/Harp/KSHarp_D6_mf.wav", 85.93),
    "log": ("Percussion/LogDrumHi_MedM_v2_rr1_Sum.wav", 0), "claves": ("Percussion/Claves1_Hit_v2_rr1_Sum.wav", 0), "claves2": ("Percussion/Claves1_Hit_v2_rr2_Sum.wav", 0),
    "tri": ("Percussion/Triangle6-Hit_v2_rr1_Sum.wav", 0), "tree": ("Percussion/BellTree_Stroke1_v1_Sum.wav", 0),
}
# billes de verre qui tombent sur d'autres (89805…) : le clic de toutes les frappes
CLICK = [("89805", .01), ("89809", .01), ("89811", .01), ("89812", .01), ("89805", .04)]
WOOD = ["406270", "406271", "406272", "406273", "406274", "406275", "406276"]


def click(i, r=1., tau=.012):
    k, t = CLICK[i % 5]
    return dec(rate(hit(k, t, .16), r), tau)


def tone(k, midi, sec, tau=None, cutoff=None):
    """Une note d'un vrai instrument, posée juste."""
    x = src(k)
    x = cut(rate(x[max(0, int(np.argmax(np.abs(x) > .1)) - 60):], 2 ** ((midi - sb.sl.ORCH[k][1]) / 12)), 0, sec, .0005, sec * .5)
    x = dec(x, tau) if tau else x
    return lp(x, cutoff) if cutoff else x


# ------------------------------------------------------------------------------------- la bille contre chaque matière
def wood():
    for i in range(6):                                                                  # verre sur bois : le clic, puis la planche qui répond
        a = dec(rate(hit(WOOD[i], .002, .32), 1.02 + .05 * (i % 3)), .062, .010)
        b = dec(rate(hit("188892", [.0, .29][i % 2], .2), .78 + .04 * i), .022)
        y = mix(.30, (click(i, .82), 0, .34), (bp(a, 140, 6000), .0006, 1.), (b, .001, .20), (dec(rate(hit("427393", .18, .3), 1.35 + .06 * i), .035), .0006, .42))
        put(f"wood_{i + 1}", tail(bell(sat(y, 1.5), 420, 4, .8), .16, .10, 2600, seed=i), -17, top=8000, low=110, fade=.05)
    for i in range(3):                                                                  # la grande table : plus large, plus sourd
        a = dec(rate(hit("427393", .18, .5), 1.02 + .08 * i), .075, .01)
        b = dec(rate(hit(["406277", "406278", "406274"][i], .002, .35), .84), .05)
        y = mix(.42, (click(i + 1, .75), 0, .22), (a, 0, .9), (b, .001, .7))
        put(f"table_{i + 1}", tail(bell(sat(y, 1.4), 230, 3, .8), .16, .07, 1800, seed=10 + i), -16, top=6000, low=95, fade=.08)
    for i in range(4):                                                                  # d'une planche à l'autre : un tout petit joint
        a = dec(rate(hit(WOOD[(i * 2 + 1) % 7], .002, .12), 1.32 + .06 * i), .013)
        put(f"joint_{i + 1}", mix(.09, (bp(a, 260, 5200), 0, 1.), (click(i, .7, .005), 0, .14)), -24, top=5600, low=200, fade=.03)


def metal():
    for i in range(4):                                                                  # une lame, une pièce de laiton : fin, vite éteint
        a = dec(rate(hit(["164581", "33931", "164581", "33932"][i], [.12, .02, .12, .02][i], .4), [1.25, 1.5, 1.4, 1.35][i]), .055, .004)
        b = dec(rate(hit(["88853", "88855", "88857", "88853"][i], [.09, .01, .01, .09][i], .25), .8), .03)
        y = mix(.34, (click(i, .9), 0, .4), (bp(a, 250, 7500), .0005, 1.), (b, .001, .45), (dec(rate(hit("81736", .40, .4, thr=.4), 1.7 + .1 * i), .04), 0, .45))
        put(f"metal_{i + 1}", tail(sat(y, 1.3), .16, .09, 4000, seed=20 + i), -17.5, top=8200, low=180, fade=.08)
    for i in range(4):                                                                  # elle tombe dans le seau de verre à fond de bois : le fond, la paroi qui sonne, deux petits rebonds
        g = dec(rate(hit(["427389", "89866", "427389", "89859"][i], [.05, .0, .05, .02][i], .6, back=.05, ahead=.6), [.80, .62, .86, .66][i]), .11, .006)
        f = dec(rate(hit(["406277", "406278", "406274", "406277"][i], .002, .4), [.92, .88, .96, 1.0][i]), .06)
        r = dec(rate(hit("88855", .01, .3), .74 + .04 * i), .05)                       # le cercle de laiton
        y = mix(.72, (click(i, .8), 0, .35), (f, .0004, .95), (bell(bp(g, 260, 7000), 800, 3), .0008, .85), (r, .001, .14))
        for t, k in ((.105 + .012 * i, .36), (.175 + .017 * i, .17)):
            y += mix(.72, (click(i + 2, .95), t, .4 * k), (dec(rate(f, 1.12), .03), t, k), (dec(rate(g, 1.08), .05), t, .8 * k))
        put(f"bucket_{i + 1}", tail(sat(y, 1.4), .2, .08, 3200, seed=30 + i), -15, top=8000, low=110, fade=.15)
    for i in range(2):                                                                  # le trou de l'entonnoir : le verre résonne et la bille passe
        a = dec(rate(hit(["89860", "89866"][i], [.24, .0][i], .6), [.56, .54][i]), .12)
        put(f"hole_{i + 1}", tail(mix(.55, (click(i + 1, .7), 0, .35), (bp(a, 220, 4000), 0, 1.), (dec(rate(hit(WOOD[i], .002, .2), .8), .03), .01, .45)), .15, .06, seed=36 + i), -18, top=7000, low=150, fade=.15)
    for i in range(3):                                                                  # le bord de l'entonnoir, la paroi du seau : du verre soufflé, plus gros que le tube
        a = dec(rate(hit(["89859", "427389", "89866"][i], [.02, .05, .0][i], .6, back=.05, ahead=.6), [.62, .84, .60][i]), .085, .004)
        put(f"bowl_{i + 1}", tail(mix(.45, (click(i + 1, .85), 0, .4), (bell(bp(a, 260, 7000), 750, 3), 0, 1.)), .16, .08, 3500, seed=70 + i, low=350), -18, top=7800, low=200, fade=.1)


def glass():
    for i in range(5):                                                                  # deux billes qui se cognent
        k = ["346696", "346697", "346699", "346696", "427389"][i]
        a = dec(rate(hit(k, .05, .3, back=.05, ahead=.6), [1.0, 1.05, .96, 1.12, 1.02][i]), .030, .003)
        y = mix(.24, (click(i, .92, .02), 0, .8), (bp(a, 500, 9000), 0, .8), (dec(rate(hit(WOOD[i], .002, .1), 1.5), .012), 0, .25))
        put(f"clink_{i + 1}", tail(y, .09, .05, 5000, seed=40 + i, low=600), -18.5, top=8800, low=250, fade=.05)
    for i in range(3):                                                                  # elle entre dans le tube : un petit son creux de verre
        a = dec(rate(hit(["89866", "89860", "89859"][i], [.0, .24, .02][i], .5), [.78, .72, .80][i]), .07, .004)
        put(f"tube_{i + 1}", tail(mix(.4, (click(i, .85), 0, .35), (bell(bp(a, 300, 7000), 900, 3), 0, 1.)), .14, .08, 3500, seed=46 + i, low=400), -19, top=7500, low=220, fade=.1)
    for i in range(4):                                                                  # elle se pose sur les billes déjà au fond du seau
        g = [cut("89834", t, .07, .001, .04) for t in (.55, .83, .93, 1.4, 2.2)]
        y = mix(.42, (click(i, .8, .03), 0, 1.), (dec(rate(hit("89866", .0, .4), .74), .05), .001, .55), (rate(g[i], .9), .07, .28), (rate(g[i + 1], .95), .13 + .01 * i, .16), (dec(click(i + 1), .02), .10, .35))
        put(f"pile_{i + 1}", tail(y, .12, .06, 4500, seed=50 + i, low=400), -18, top=8500, low=200, fade=.1)


def rubber():
    for i in range(3):                                                                  # le tremplin : peau tendue, élastique grave, ressort discret
        a = dec(rate(hit("13959", .02, .42), .92 + .06 * i), .11, .01)
        s = dec(rate(hit(["383664", "383635", "383645"][i], .02, .6), [1.9, 1.75, 1.8][i]), .07)
        n = len(s)
        s = np.interp(np.cumsum(1 + .5 * (1 - np.exp(-np.arange(n) / SR / .09))) - 1, np.arange(n), s, right=0)   # (la corde se retend : la note monte)
        y = mix(.52, (click(i, .7), 0, .15), (lp(a, 2600), 0, 1.), (lp(s, 2200), .004, .75), (dec(hit("387753", .05, .1), .02), 0, .15))
        put(f"spring_{i + 1}", tail(bell(sat(y, 1.7), 240, 3, .8), .14, .07, 1800, seed=60 + i), -14.5, top=5200, low=95, fade=.12)
    for i in range(3):                                                                  # les plots : une petite balle de caoutchouc
        a = dec(rate(hit("13959", .02, .2), 1.5 + .13 * i), .035)
        put(f"peg_{i + 1}", bell(mix(.2, (click(i + 2, .75), 0, .3), (lp(a, 3600), 0, 1.), (dec(rate(hit(WOOD[i], .002, .1), 1.2), .015), 0, .4)), 500, 3), -18.5, top=6000, low=140, fade=.05)


def machine():
    for i in range(6):                                                                  # dominos : des tuiles de bois dur
        a = dec(rate(hit(WOOD[[3, 0, 5, 1, 6, 4][i]], .002, .16), 1.42 + .035 * i), .020, .002)
        c = dec(rate(hit(["claves", "claves2"][i % 2], .003, .12), .62), .012)
        put(f"domino_{i + 1}", tail(mix(.14, (bp(a, 300, 8000), 0, 1.), (bp(c, 300, 7000), 0, .28)), .08, .06, 3000, seed=70 + i), -18, top=8000, low=180, fade=.04)
    y = mix(.42, (dec(rate(hit("349267", .50, .4), 1.1), .06), 0, 1.), (dec(rate(hit("406278", .002, .3), .95), .05), .002, .7))
    put("domino_end", tail(sat(y, 1.3), .14, .07, 2200, seed=78), -17, top=6500, low=110, fade=.1)
    for i in range(3):                                                                  # aiguillage, bascule, moulin : des pièces de bois qui viennent en butée
        a, b = hit("406285", [.07, .18, .07][i], .18), hit(WOOD[i + 2], .002, .2)
        put(f"flap_{i + 1}", mix(.2, (dec(rate(a, 1.1), .02), 0, .6), (dec(rate(b, 1.05 + .07 * i), .022), .012, .8)), -20, top=6500, low=150, fade=.05)
        a = dec(rate(hit(["349267", "406277", "406278"][i], [.93, .002, .002][i], .4), [.92, .82, .80][i]), .06)
        put(f"saw_{i + 1}", tail(bell(sat(mix(.4, (a, 0, 1.), (dec(rate(hit("log", .002, .4), .9 + .06 * i), .05), 0, .45)), 1.3), 260, 2.5), .12, .06, 1800, seed=80 + i), -17, top=5500, low=100, fade=.08)
        a = dec(rate(hit(WOOD[i], .002, .2), 1.05), .028)
        put(f"mill_{i + 1}", mix(.2, (click(i, .8), 0, .3), (a, 0, 1.), (dec(rate(hit("log", .002, .2), 1.5 + .1 * i), .03), .001, .5)), -19, top=6000, low=140, fade=.05)
    for i in range(3):                                                                  # la porte du départ : un loquet, puis la bille qui s'en va
        y = mix(.26, (dec(rate(hit("336608", [.17, 2.64, 3.77][i], .1), .8), .010), 0, .35), (dec(rate(hit(WOOD[i + 1], .002, .2), 1.2), .022), .010, .9), (click(i, .8), .045, .3))
        put(f"latch_{i + 1}", y, -18.5, top=7000, low=150, fade=.06)
    for i in range(2):                                                                  # coincée, elle saute gentiment
        put(f"hop_{i + 1}", mix(.3, (dec(rate(hit("13959", .02, .25), 1.25 + .1 * i), .05), 0, .8), (cut("269302", .02, .22, .02, .12), .01, .35)), -20, top=5000, low=120, fade=.08)
    w = cut("191172", .15, .85, .30, .35)                                                # le looping réussi : l'air et la bille qui filent, puis un tout petit éclat d'acier
    w = body(even(w, 8), "33931", .02, .3, .6)
    put("loop", mix(.95, (bp(w, 220, 5200) * 1., 0, .8), (tone("gl_g6", 91, .5, .10), .34, .16), (tone("gl_c7", 96, .6, .13), .42, .16)), -19, top=7000, low=200, fade=.2)
    put("wake", mix(.7, (dec(rate(hit(WOOD[1], .002, .2), 1.2), .02), 0, .5), (tone("gl_g6", 91, .6, .14, 3500), .02, .5), (tone("gl_c7", 96, .6, .16, 3500), .09, .45)), -20.5, top=9000, low=200, fade=.2)


# ------------------------------------------------------------------------------------- ce qui roule
def loops():
    r = rng(5)
    rol = even(bp(src("191175")[n_(1.75):n_(4.1)], 120, 7000), 7)                       # un vrai jouet qui roule sur un parquet
    ticks = [cut("89834", t, .035, .0008, .02) for t in (.55, .73, .83, .93, 1.22, 1.47, 1.9, 2.31, 2.8, 3.3)]
    grain = cloud(2.3, ticks, 46, 6, .6, 1.0, .3)                                       # les petits chocs du verre dans la rainure
    y = norm(body(rol, "406274", .002, .3, .8, .05)) + .55 * norm(body(grain[:len(rol)] if len(grain) >= len(rol) else np.pad(grain, (0, len(rol) - len(grain))), "406273", .002, .2, .7, .025))
    turn = 1 + .16 * np.sin(2 * np.pi * np.arange(len(y)) / SR * round(7 * len(y) / SR) / (len(y) / SR)) * (1 + .3 * r.standard_normal())
    put("roll_wood", bell(seamless(even(y, 10, .5) * turn, .35), 380, 3, .7), -20, top=5200, low=130, loop=True, q=3)
    y = norm(body(rol, "427393", .18, .4, .9, .08)) + .25 * norm(rol)
    put("roll_table", bell(seamless(lp(even(y, 8, .5), 2600), .35), 230, 4, .7), -21, top=3000, low=100, loop=True, q=3)
    c = even(bp(cut("31295", 4.6, 3.3, .001, .001), 160, 9000), 9)                      # une vraie pièce lancée dans un grand entonnoir
    y = norm(body(c, "33931", .02, .5, .45, .10)) + .35 * norm(body(rol[:len(c)] if len(rol) >= len(c) else np.pad(rol, (0, len(c) - len(rol)), "wrap"), "33932", .02, .4, .9, .07))
    put("roll_metal", seamless(lp(even(y, 9, .4), 6000), .5), -21, top=6200, low=150, loop=True, q=3)
    g = even(bp(src("16031"), 250, 9000), 9)                                            # dans le tube : creux, clair, sans sifflement
    y = norm(body(g, "89860", .24, .5, .85, .035)) + .5 * norm(body(cloud(len(g) / SR, ticks, 34, 8, .7, 1.1, .3)[:len(g)], "89866", .0, .25, .6, .03))
    put("roll_glass", bell(seamless(lp(even(y, 9, .5), 6500), .4), 900, 3, .8), -21.5, top=6500, low=260, loop=True, q=3)
    # la vis qui monte la bille : des crans de bois réguliers et la bille qui frotte (huit crans par boucle)
    sec, y = 1.28, np.zeros(n_(1.28))
    for j in range(8):
        a = mix(.15, (dec(rate(hit("416619", [.08, .28, .48, .67][j % 4], .12), .86), .016), 0, .9), (dec(rate(hit(WOOD[j % 7], .002, .12), 1.1), .016), .003, .6))
        i = n_(j * sec / 8 + .01)
        np.add.at(y, (i + np.arange(len(a))) % len(y), a * [1., .8, .92, .75][j % 4])
    ro = norm(bp(np.tile(seamless(rol, .4), 2)[:len(y) + n_(.2)], 200, 2600), .04)
    put("lift", bell(y + seamless(ro, .2)[:len(y)], 420, 2), -22, top=4800, low=150, loop=True, q=3)


# ------------------------------------------------------------------------------------- les notes (do majeur, comme les couleurs)
def notes():
    """Lames : métal clair porté par un résonateur de bois. Cloches : métal seul, une octave plus haut, plus longues.
    Quatre hauteurs (do, mi, sol, do), deux prises ; MarbleMix place les autres notes en variant un peu la vitesse."""
    zone = [72, 76, 79, 84]
    for i, m in enumerate(zone):
        for j in range(2):
            g, k = ["gl_g5", "gl_c6"][j], ["mb_c5", "mb_c5", "mb_g5", "mb_b5"][i]
            y = mix(1.25, (click(i + j, .8), 0, .07), (tone(g, m, 1.2, .30, 3000), 0, .70), (tone(k, m, 1.0, .20, 4000), 0, .72), (tone(["gl_c7", "gl_g6"][j], m + 24, .4, .03), 0, .06))
            put(f"bar_{i + 1}{'ab'[j]}", tail(y, .30, .08, 3500, seed=90 + 4 * j + i, low=300), -17, top=8500, low=180, fade=.35)
            y = mix(1.7, (click(i + j + 1, .9), 0, .05), (tone(["gl_g6", "gl_c6"][j] if i < 2 else ["gl_g6", "gl_g7"][j], m + 12, 1.6, .55, 3200), 0, .95), (tone(["gl_g6", "gl_g7"][j], m + 12, .4, .04), 0, .10), (tone("gl_g5", m, 1.0, .20, 2500), 0, .14))
            put(f"bell_{i + 1}{'ab'[j]}", tail(y, .45, .10, 5000, seed=100 + 4 * j + i, low=500), -18, top=9500, low=250, fade=.5)


# ------------------------------------------------------------------------------------- construire
def build():
    for i in range(3):
        a = dec(rate(hit(WOOD[i], .002, .16), 1.25 + .06 * i), .02)                     # une pièce de bois quitte le panneau
        put(f"pick_{i + 1}", mix(.2, (cut("269316", .0, .16, .01, .1), 0, .22), (a, .004, .9)), -20, top=6500, low=150, fade=.05)
        a = dec(rate(hit("188892", [.0, .29, .0][i], .14), .95 + .06 * i), .014)         # le cran de la grille
        put(f"snap_{i + 1}", mix(.12, (a, 0, .7), (dec(rate(hit(WOOD[i + 3], .002, .1), 1.5), .01), 0, .7)), -23, top=6500, low=200, fade=.03)
        a = dec(rate(hit("427393", .18, .35), 1.15 + .07 * i), .05)
        b = dec(rate(hit(WOOD[i + 2], .002, .3), .95), .035)
        put(f"drop_{i + 1}", tail(bell(sat(mix(.34, (a, 0, .7), (b, 0, .9)), 1.4), 260, 2.5), .1, .05, 1800, seed=120 + i), -17, top=6000, low=100, fade=.08)
    for i in range(2):                                                                  # emboîtée : deux bois qui se serrent, et la bille répond déjà
        a, b = dec(rate(hit(WOOD[i + 2], .002, .3), .95), .03), dec(rate(hit(WOOD[i + 4], .002, .2), 1.3), .02)
        y = mix(.7, (dec(rate(hit("427393", .18, .35), 1.2), .045), 0, .6), (a, 0, .8), (b, .055, .75), (tone("mb_c5", 72 + 7 * i, .6, .12), .055, .30), (tone("gl_c6", 84 + 7 * i, .6, .12), .055, .13))
        put(f"join_{i + 1}", tail(sat(y, 1.2), .12, .06, 2600, seed=124 + i), -17, top=7000, low=110, fade=.2)
        a = cut("349267", [.90, .48][i], .3, .002, .15)
        put(f"turn_{i + 1}", mix(.26, (dec(rate(hit(WOOD[i], .002, .2), 1.1), .02), 0, .7), (dec(rate(a, 1.25), .035), .05, .7)), -19, top=6000, low=130, fade=.07)
    y = mix(.55, (cut("269298", .02, .3, .03, .15), 0, .35), (dec(rate(hit("349267", .50, .4), 1.05), .07), .12, .8), (dec(rate(hit("349267", .93, .3), 1.15), .05), .22, .4))
    put("gone", y, -19, top=5500, low=120, fade=.12)                                    # rendue à la boîte de bois
    put("undo", mix(.16, (dec(rate(hit(WOOD[4], .002, .15), 1.35), .018), 0, .8), (dec(rate(hit(WOOD[1], .002, .15), 1.1), .018), .05, .6)), -21, top=5500, low=150, fade=.05)
    put("ui", mix(.12, (dec(rate(hit(WOOD[5], .002, .12), 1.25), .018), 0, 1.), (dec(rate(hit("log", .002, .12), 1.6), .015), 0, .3)), -21, top=5500, low=150, fade=.04)
    # la course est finie : harpe et lames ; un défi réussi : la même couleur, plus ample
    h = [(0, "hp_c5", 72), (.09, "hp_e5", 76), (.18, "hp_g5", 79), (.27, "hp_b5", 84)]
    y = mix(1.9, *[(tone(k, m, 1.4, .5), t, .5) for t, k, m in h], *[(tone("gl_g6", m + 12, 1.0, .25), t, .13) for t, _, m in h])
    put("good", tail(y, .7, .12, 4000, seed=130, low=300), -18, top=8000, low=120, fade=.5)
    h = [(0, "hp_g3", 55, .8), (0, "hp_c5", 67, .5), (.12, "hp_c5", 72, .6), (.24, "hp_e5", 76, .6), (.36, "hp_g5", 79, .6), (.52, "hp_c3", 48, .9), (.52, "hp_g3", 55, .6), (.52, "hp_f4", 64, .6), (.52, "hp_c5", 72, .6), (.56, "hp_e5", 76, .5), (.60, "hp_g5", 79, .5), (.64, "hp_b5", 84, .5), (.68, "hp_d6", 88, .4)]
    y = mix(3.0, *[(tone(k, m, 2.3, .8), t, g) for t, k, m, g in h], *[(tone("mb_c5", m, .8, .2), t, .28) for t, m in ((0, 67), (.12, 72), (.24, 76), (.36, 79), (.52, 72))],
            *[(tone("gl_c7", m, 1.6, .4), t, .12) for t, m in ((.52, 84), (.60, 91), (.68, 96))], (cut("tree", .02, 1.8, .02, 1.2), .50, .10))
    put("win", tail(y, 1.1, .16, 4500, seed=131, low=250), -16, top=8500, low=95, fade=.8, q=5)


FAM = dict(wood=wood, metal=metal, glass=glass, rubber=rubber, machine=machine, loops=loops, notes=notes, build=build)
if __name__ == "__main__":
    sb.run("ma", FAM, SOURCES, ORCH, "marble_src")
