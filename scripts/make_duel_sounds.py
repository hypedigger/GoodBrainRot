# -*- coding: utf-8 -*-
"""
Soleil contre Lune — sa banque de sons (sfx_du_*.ogg), tirée de VRAIS enregistrements libres : gouttes rondes et bulles, souffle
d'une torche, coussin et caisse au maillet de feutre, papier froissé, blocs de bois ; et deux familles d'instruments, une par
camp : marimba et harpe grave pour le soleil, glockenspiel et harpe aiguë pour la lune. Tout le monde les entend cent fois :
attaques arrondies, sons courts, plusieurs prises, jamais de reproche. DuelMix.kt dit quand et à quel niveau.

    python scripts/make_duel_sounds.py --out DOSSIER        -> écrit les .ogg dans DOSSIER (à écouter d'abord)
    python scripts/make_duel_sounds.py --only pop,wave      -> seulement ces familles

Prises : FSD50K (extraits de Freesound, seulement CC0 et CC BY) et VSCO 2 Community Edition (CC0), téléchargées une fois dans
--cache (défaut : .tmp/duel_src, ignoré par git). Auteurs et licences : SOURCES et CREDITS-ASSETS.md.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import sound_bank as sb                                                                  # noqa: E402
from sound_bank import SR, put                                                           # noqa: E402
from make_cube_sounds import leaf, plop, soft, table, tone, wood                         # noqa: E402
from make_sling_sounds import bell, bp, cut, dec, hit, lp, mix, n_, rate, sat, tail      # noqa: E402

# numéro Freesound -> (partie de FSD50K, licence, auteur, titre)
SOURCES = {
    "13959": ("dev", "CC0", 'adcbicycle', '7.wav'),
    "56435": ("dev", "CC BY", 'Surfjira', 'Kick-FeltBeater-Hard3.wav'),
    "56436": ("dev", "CC BY", 'Surfjira', 'Kick-FeltBeater-Medium.wav'),
    "106130": ("dev", "CC0", 'j1987', 'leafpilehit.wav'),
    "156907": ("eval", "CC0", 'Elfman-Rox', 'Water drop'),
    "168861": ("dev", "CC0", 'ianslattery', 'Bubble bursting, popping'),
    "269285": ("dev", "CC BY", 'kwahmah_02', 'swoosh29.wav'),
    "269293": ("dev", "CC BY", 'kwahmah_02', 'swoosh23.wav'),
    "269298": ("dev", "CC BY", 'kwahmah_02', 'swoosh31.wav'),
    "269303": ("dev", "CC BY", 'kwahmah_02', 'swoosh34.wav'),
    "269307": ("dev", "CC BY", 'kwahmah_02', 'swoosh05.wav'),
    "269316": ("dev", "CC BY", 'kwahmah_02', 'swoosh16.wav'),
    "346693": ("dev", "CC0", 'Adam_N', 'Body fall_03.wav'),
    "346694": ("dev", "CC0", 'Adam_N', 'Body fall_02.wav'),
    "386440": ("dev", "CC0", 'giddster', 'Water splash & drops 2'),
    "405320": ("dev", "CC0", 'tberger2168', 'Paper Crumble.wav'),
    "406270": ("dev", "CC0", 'Anthousai', 'hit - wooden 04.wav'),
    "406271": ("dev", "CC0", 'Anthousai', 'hit - wooden 03.wav'),
    "406272": ("dev", "CC0", 'Anthousai', 'hit - wooden 02.wav'),
    "406273": ("dev", "CC0", 'Anthousai', 'hit - wooden 01.wav'),
    "406274": ("dev", "CC0", 'Anthousai', 'hit - wooden 08.wav'),
    "406275": ("dev", "CC0", 'Anthousai', 'hit - wooden 07.wav'),
    "406276": ("dev", "CC0", 'Anthousai', 'hit - wooden 06.wav'),
    "406646": ("dev", "CC0", 'tlcolbe', 'Blowing Out Candle_softer.wav'),
    "411070": ("dev", "CC0", 'Hjkloom11', 'Crumpling Leaves'),
    "426207": ("dev", "CC BY", 'kev_durr', 'Torch_Swinging_ medium speed 1.wav'),
    "426209": ("dev", "CC BY", 'kev_durr', 'Fire Torch_Whoosh 2(medium speed).wav'),
    "426224": ("dev", "CC0", 'derjuli', 'Paper'),
    "427393": ("dev", "CC0", 'zembacraftworks', 'Tap on Wooden Table'),
    "434143": ("dev", "CC0", 'mfearnley', 'Cork pop.wav'),
}
# orchestre (VSCO 2 CE, CC0) : nom court -> (fichier, note réelle en demi-tons MIDI)
G, M, H = "Percussion/Glock/glock_medium_%s.wav", "Percussion/Marimba/Marimba_hit_Outrigger_%s_loud_01.wav", "Strings/Harp/KSHarp_%s_mf.wav"
ORCH = {
    "gl_c6": (G % "C5", 84.12), "gl_g6": (G % "G5", 91.12), "gl_c7": (G % "C6", 96.15), "gl_g7": (G % "G6", 103.16),
    "mb_f4": (M % "F3", 64.99), "mb_c5": (M % "C4", 72.04), "mb_g5": (M % "G4", 78.98), "mb_b5": (M % "B4", 83.0),
    "hp_c3": (H % "C3", 47.99), "hp_g3": (H % "G3", 54.89), "hp_f4": (H % "F4", 64.99), "hp_c5": (H % "C5", 71.89), "hp_e5": (H % "E5", 75.89), "hp_g5": (H % "G5", 78.95),
    "hp_b5": (H % "B5", 82.92), "hp_d6": (H % "D6", 85.93), "hp_a6": (H % "A6", 92.81), "log": ("Percussion/LogDrumHi_MedM_v2_rr1_Sum.wav", 0),
    "horn_g": ("Brass/F Horn/stac/MOHorn_stac_A2_v3_rr1.wav", 56.84), "horn_e": ("Brass/F Horn/stac/MOHorn_stac_F2_v3_rr1.wav", 53.09), "horn_c": ("Brass/F Horn/sus/MOHorn_sus_C3_v3_1.wav", 59.99),
    "conga": ("Percussion/Conga-HitN_v2_rr1_Sum.wav", 0), "tree": ("Percussion/BellTree_Stroke1_v1_Sum.wav", 0),
}
BORROWED = ["106130", "156907", "406270", "406271", "406272", "406273", "406274", "406275", "406276", "411070", "427393"]   # les prises de wood, table, plop, leaf (make_cube_sounds)
BUBBLE = [.26, 1.38, 2.54, 4.12, 5.54, 7.29, 8.56, 9.62]                                 # des bulles qui éclatent dans une petite pièce (168861)


def harp(m):
    return min(("hp_c3", "hp_g3", "hp_f4", "hp_c5", "hp_e5", "hp_g5", "hp_b5", "hp_d6", "hp_a6"), key=lambda k: abs(ORCH[k][1] - m))


def bar(m):
    return min(("mb_f4", "mb_c5", "mb_g5", "mb_b5"), key=lambda k: abs(ORCH[k][1] - m))


def glock(m):
    return min(("gl_c6", "gl_g6", "gl_c7", "gl_g7"), key=lambda k: abs(ORCH[k][1] - m))


def sun(m, sec=.8, tau=.18):
    """La voix du soleil : une lame de bois chaude, une corde dessous."""
    return mix(sec, (tone(bar(m), m, sec, tau, 3000, .004), 0, .85), (tone(harp(m), m, sec, tau * 1.6, 2600, .005), 0, .45), (tone(harp(m - 12), m - 12, sec, tau * 1.5, 1800, .005), 0, .25))


def moon(m, sec=.9, tau=.24):
    """La voix de la lune : une lame de métal feutrée, une corde aiguë."""
    return mix(sec, (tone(glock(m), m, sec, tau, 4200, .005), 0, .42), (tone(harp(m), m, sec, tau * 1.4, 3400, .006), 0, .62), (tone(bar(m - 12), m - 12, sec, .08, 2000, .005), 0, .20))


def felt(i, r=1., tau=.05):
    """Un maillet de feutre sur une grosse caisse, un coussin : du poids, pas de claquement."""
    return dec(rate(hit(["56436", "56435"][i % 2], .02, .5), r), tau, .008)


def cushion(i, r=1., tau=.06):
    k, t = [("346694", .57), ("346693", .89), ("346694", .48)][i % 3]
    return dec(rate(hit(k, t, .5), r), tau, .012)


# ------------------------------------------------------------------------------------- les bulles et les cartes
def pop():
    for i in range(5):                                                                  # la grosse bulle brillante éclate : ronde, un peu d'eau autour
        b = bp(rate(hit("168861", BUBBLE[i], .3, fo=.2), [1.0, .92, 1.08, .96, 1.04][i]), 260, 5000)
        y = mix(.30, (plop(i, [.86, .94, .80, .90, .98][i]), 0, .80), (b, .001, .55), (bp(dec(b, .03), 1100, 5000), 0, .9), (bp(cut("386440", [.62, 2.04, 5.55, 7.27, 8.12][i], .18, .004, .13), 900, 5200), .004, .38))
        put(f"pop_{i + 1}", tail(soft(bell(y, 520, 2.5, .8), 3), .16, .06, 2800, seed=i, low=300), -18, top=5600, low=150, fade=.10)
    for i in range(2):                                                                  # elles gonflent, l'une après l'autre (sous la voix : presque rien)
        y = mix(.72, *[(bp(rate(hit("168861", BUBBLE[(i * 3 + j) % 8], .16, fo=.11), [.78, .86, .92, 1.0, 1.08][j]), 250, 3500), .03 + .055 * j, .55 - .05 * j) for j in range(5)], (bp(cut("406646", .30, .5, .16, .25), 300, 2600), 0, .16))
        put(f"blow_{i + 1}", soft(y, 6), -26, top=3800, low=200, fade=.12)
        y = mix(.40, *[(bp(cut("269316", .0, .16, .03, .10), 400, 4000), .055 * j, .30) for j in range(3)], *[(lp(wood(i + j, 1.1 + .05 * j, .010), 2600), .02 + .055 * j, .35) for j in range(3)])
        put(f"card_{i + 1}", soft(y, 5), -26, top=4200, low=200, fade=.08)              # les cartes se posent
        y = mix(.40, *[(bp(plop(i + j, 1.15 + .10 * j), 300, 3500), .032 * j, .5 - .08 * j) for j in range(4)])
        put(f"away_{i + 1}", soft(y, 4), -25, top=4000, low=220, fade=.08)              # celles qui restent s'en vont
    for i in range(3):                                                                  # pas celle-là : deux petits coups de feutre, sans reproche
        y = mix(.34, (lp(tone("mb_f4", 64, .25, .05, 900, .006), 1000), 0, .75), (felt(i, 1.7, .03), 0, .35), (lp(tone("mb_f4", 60, .3, .06, 900, .006), 1000), .10, .75), (lp(table(i, 1.0, .03), 800), .10, .30))
        put(f"nope_{i + 1}", soft(y, 5), -21.5, top=2200, low=120, fade=.08)
    for i in range(3):                                                                  # la bonne carte : le doigt sur la feutrine et le carton
        y = mix(.20, (wood(i, 1.0 + .06 * i, .02), 0, .55), (lp(plop(i, .95 + .05 * i), 3000), 0, .7))
        put(f"card_ok_{i + 1}", soft(y, 3), -19.5, top=4500, low=150, fade=.07)


# ------------------------------------------------------------------------------------- trouvé : chacun sa voix, et elle monte
def voices():
    for i, m in enumerate((67, 72, 76)):                                                # deux notes, la seconde plus haute ; DuelMix monte encore d'une série à l'autre
        y = mix(.95, (sun(m, .5, .10), 0, .55), (sun(m + [5, 4, 3][i], .85, .20), .075, .95))
        put(f"sun_{i + 1}", tail(soft(y, 5), .3, .08, 2800, seed=20 + i, low=250), -18.5, top=5200, low=130, fade=.35)
        y = mix(1.05, (moon(m + 12, .5, .12), 0, .55), (moon(m + 12 + [5, 4, 3][i], .95, .28), .075, .95))
        put(f"moon_{i + 1}", tail(soft(y, 5), .45, .10, 3800, seed=24 + i, low=400), -19, top=6500, low=220, fade=.45)
    for i, m in enumerate((72, 76, 79, 84, 88)):                                        # l'étoile gagnée : une corde et un point de lumière, plus haut à chaque étoile
        y = mix(.95, (tone(harp(m), m, .8, .24, 3600, .004), 0, .75), (tone(glock(m + 12), m + 12, .8, .16, 5200, .004), .01, .20), (tone(bar(m), m, .4, .07, 2500, .004), 0, .30))
        put(f"star_{i + 1}", tail(soft(y, 4), .35, .09, 3800, seed=30 + i, low=350), -20, top=6800, low=180, fade=.4)
    for i in range(2):                                                                  # ensemble : les deux voix sur le même accord
        y = mix(1.2, (sun(72, .9, .22), 0, .7), (moon(84, 1.0, .28), .01, .55), (sun(76, .9, .22), .05, .6), (moon(91, 1.0, .28), .06, .45), (felt(i, 1.3, .06), 0, .5), (leaf(i, .3), .01, .06))
        put(f"both_{i + 1}", tail(soft(y, 4), .45, .10, 3500, seed=36 + i, low=300), -17.5, top=6500, low=120, fade=.45)


# ------------------------------------------------------------------------------------- la vague
def wave():
    for i in range(3):                                                                  # elle part : un souffle chaud qui enfle pendant les deux dixièmes du trajet
        a = rate(cut("426209", [.35, .95, 1.55][i], .55, .16, .30), 1.25)
        b = rate(cut("426207", [1.05, 3.45, 4.68][i], .5, .14, .26), 1.3)
        y = mix(.48, (bp(b, 180, 3200), 0, .8), (bp(a, 250, 3800), 0, .5), (cut("269307", .02, .32, .12, .18), .02, .22))
        put(f"sun_wave_{i + 1}", soft(y, 8), -19, top=4600, low=140, fade=.18)
        c = rate(cut(["269293", "269303", "269285"][i], .02, .42, .12, .24), .95)
        y = mix(.70, (bp(c, 350, 5200), 0, .75), (bp(b, 220, 2600), 0, .40), (bp(cut("tree", .02, .6, .08, .4), 1500, 6500), .02, .07))
        put(f"moon_wave_{i + 1}", soft(y, 8), -19.5, top=5600, low=180, fade=.25)
        # elle arrive : un gros coussin de feutrine qui s'enfonce, et l'herbe qui se couche
        y = mix(.62, (felt(i, [1.55, 1.65, 1.48][i], .09), 0, .85), (cushion(i, [1.5, 1.4, 1.6][i], .09), 0, 1.), (bp(dec(rate(hit("13959", .02, .35), 1.0 + .06 * i), .07), 280, 1600), 0, .85), (bp(cut("106130", .34 + .05 * i, .5, .006, .38), 500, 4500), .008, .34), (leaf(i, .4), .05, .14))
        put(f"hit_{i + 1}", tail(soft(bell(bell(sat(y, 1.9), 170, -3, .8), 520, 5, .8), 4), .3, .07, 1800, seed=40 + i), -15.5, top=4200, low=95, fade=.18)


# ------------------------------------------------------------------------------------- la partie
def match():
    for i in range(2):                                                                  # trois, deux, un : un bloc de bois et une lame ; puis l'octave
        y = mix(.55, (wood(i, 1.0, .022), 0, .5), (tone("mb_g5", 72, .5, .11, 2600, .003), 0, .85), (tone("hp_c5", 72, .5, .16, 2400, .004), 0, .30))
        put(f"count_{i + 1}", tail(soft(y, 3), .2, .07, 2600, seed=50 + i, low=250), -19, top=4800, low=150, fade=.2)
    y = mix(1.2, (wood(2, .95, .03), 0, .5), *[(sun(m, 1.0, .24), .012 * j, .5) for j, m in enumerate((72, 76, 79))], (moon(84, 1.0, .3), .03, .5), (cut("269298", .02, .3, .08, .18), 0, .14))
    put("go", tail(soft(y, 3), .4, .10, 3400, seed=52, low=250), -17.5, top=6200, low=130, fade=.45)
    h = [(j * .062, m) for j, m in enumerate((67, 72, 74, 76, 79, 84, 86, 88))]          # la dernière manche décide : une harpe qui monte
    y = mix(1.7, *[(tone(harp(m), m, 1.1, .35, 3600, .004), t, .45 + .03 * j) for j, (t, m) in enumerate(h)], (cut("tree", .02, 1.2, .3, .7), .30, .06), (tone("gl_g6", 91, 1.0, .3, 5200, .004), .50, .14))
    put("golden", tail(soft(y, 4), .7, .12, 3600, seed=53, low=300), -19, top=6500, low=140, fade=.5)
    y = mix(1.1, (tone("hp_g5", 79, .8, .28, 2800, .012), 0, .5), (tone("hp_d6", 86, .9, .32, 3000, .012), .13, .45), (tone("gl_g6", 91, .8, .25, 3800, .012), .26, .12))
    put("hint", tail(soft(y, 8), .5, .12, 3200, seed=54, low=350), -23, top=5200, low=220, fade=.4)
    for i in range(2):                                                                  # l'âge, et « prêt »
        put(f"pick_{i + 1}", soft(mix(.14, (wood(5 + i, 1.1, .018), 0, .8), (dec(rate(hit("log", .002, .12), 1.4), .02), 0, .35)), 3), -21, top=4500, low=150, fade=.05)
    y = mix(.75, (wood(1, 1.0, .02), 0, .4), (sun(72, .5, .10), 0, .5), (sun(79, .7, .17), .085, .75))
    put("ready", tail(soft(y, 3), .25, .08, 2800, seed=56, low=250), -19.5, top=5200, low=150, fade=.3)
    y = mix(.5, (wood(2, .95, .02), 0, .4), (sun(72, .3, .08), 0, .4), (sun(67, .45, .11), .085, .55))
    put("unready", tail(soft(y, 3), .2, .07, 2400, seed=57, low=250), -21.5, top=4200, low=150, fade=.2)
    for i in range(3):                                                                  # les confettis : un petit pouf de carton, du papier qui retombe
        p = bp(rate(hit("434143", [.69, 3.48, 8.90][i], .3), 1.5 + .1 * i), 320, 3200)
        f = bp(cut(["405320", "426224", "405320"][i], [.55, .12, 1.10][i], .8, .05, .55), 900, 6000)
        y = mix(1.0, (p, 0, .8), (bp(cushion(i, 1.9, .04), 250, 2000), 0, .5), (plop(i, .7), 0, .3), (f, .04, .30), (leaf(i, .4), .03, .18))
        put(f"confetti_{i + 1}", tail(soft(y, 3), .25, .07, 3000, seed=58 + i, low=300), -20, top=5800, low=130, fade=.35)
    # la fin, pour les deux : le soleil et la lune se répondent, puis jouent ensemble
    s = [(0, 60, .5), (0, 67, .5), (0, 72, .6), (.30, 76, .6), (.62, 77, .5), (.62, 81, .6), (1.24, 72, .6), (1.24, 76, .6), (1.24, 79, .6)]
    m = [(.15, 79, .45), (.45, 84, .5), (.77, 84, .45), (.92, 89, .45), (1.07, 86, .45), (1.27, 84, .5), (1.33, 88, .45), (1.39, 91, .45), (1.47, 96, .4)]
    b = [(0, "hp_c3", 48, .9), (.62, "hp_c3", 53, .8), (.93, "hp_g3", 55, .8), (1.24, "hp_c3", 48, 1.), (1.24, "hp_g3", 55, .6)]
    w = [(1.24, "horn_c", 60, .26), (1.24, "horn_e", 64, .22), (1.24, "horn_g", 67, .22)]
    y = mix(3.4, *[(sun(n, 1.3, .30), t, g) for t, n, g in s], *[(moon(n, 1.4, .36), t, g) for t, n, g in m], *[(tone(k, n, 1.8, .7, 3200), t, g) for t, k, n, g in b],
            *[(tone(k, n, .9, .30, 1700, .02), t, g) for t, k, n, g in w], (felt(0, 1.4, .10), 1.24, .45), (cut("tree", .02, 1.5, .1, 1.0), 1.30, .05))
    put("win", tail(soft(y, 4), .9, .13, 3600, seed=62, low=250), -16.5, top=6800, low=95, fade=.7, q=5)


FAM = dict(pop=pop, voices=voices, wave=wave, match=match)
if __name__ == "__main__":
    sb.run("du", FAM, SOURCES, ORCH, "duel_src")
