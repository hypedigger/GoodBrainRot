# -*- coding: utf-8 -*-
"""
L'arène des copains — sa banque de sons (sfx_ar_*.ogg), tirée de VRAIS enregistrements libres : pas dans la terre et les
feuilles, branches qu'on agite, corps qui roulent dans un tas de feuilles, vrais cris d'animaux (un par compagnon), ballons,
tuyau d'arrosage, petite assemblée d'enfants, forêt et grillons ; et quelques vrais instruments (harpe, marimba, cor, basson)
en do majeur, comme la musique du match. Tout reste doux : on se chatouille avec des fougères. ArenaMix.kt dit quand et à
quel niveau.

    python scripts/make_arena_sounds.py --out DOSSIER       -> écrit les .ogg dans DOSSIER (à écouter d'abord)
    python scripts/make_arena_sounds.py --only voices,feet  -> seulement ces familles

Prises : FSD50K (extraits de Freesound, seulement CC0 et CC BY) et VSCO 2 Community Edition (CC0), téléchargées une fois dans
--cache (défaut : .tmp/arena_src, ignoré par git). Auteurs et licences : SOURCES et CREDITS-ASSETS.md.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import sound_bank as sb                                                                  # noqa: E402
from sound_bank import SR, body, even, norm, put                                         # noqa: E402
from make_sling_sounds import bell, bp, cloud, cut, dec, hit, hp, lp, mix, n_, rate, rng, sat, seamless, snap, src, tail   # noqa: E402

# numéro Freesound -> (partie de FSD50K, licence, auteur, titre)
SOURCES = {
    "13959": ("dev", "CC0", 'adcbicycle', '7.wav'),
    "33794": ("dev", "CC BY", 'dobroide', '20070408.vineyard.night.wav'),
    "33932": ("dev", "CC0", 'Necrosensual', 'pot2.wav'),
    "88511": ("dev", "CC BY", 'GagaMan', 'squish.wav'),
    "93959": ("dev", "CC BY", 'CGEffex', 'Concrete block hitting the ground.flac'),
    "106130": ("dev", "CC0", 'j1987', 'leafpilehit.wav'),
    "118965": ("dev", "CC0", 'esperri', 'Dog Sniffing.wav'),
    "129427": ("dev", "CC BY", 'le_abbaye_Noirlac', 'Tree Rustle 3.aif'),
    "138343": ("dev", "CC BY", 'Tdude9000', 'Running_Slip_on_Gravel.wav'),
    "143125": ("dev", "CC0", 'Zabuhailo', 'ratSqueak.wav'),
    "146343": ("dev", "CC0", 'colinpoh', 'Animal - Dog, Retriever (Teen)'),
    "164472": ("dev", "CC0", 'Adam_N', 'Crack of branch 3.wav'),
    "164581": ("dev", "CC0", 'Adam_N', 'Pan impact 9.wav'),
    "178021": ("dev", "CC0", 'LampEight', 'Soapy Hands'),
    "191172": ("dev", "CC BY", 'cahen', 'Roul03.aiff'),
    "191175": ("dev", "CC BY", 'cahen', 'Roulement01.aiff'),
    "200333": ("dev", "CC0", 'jsbarrett', 'Baby goat bleating'),
    "203121": ("dev", "CC BY", 'Npeo', 'Kitty Meow'),
    "221593": ("dev", "CC0", 'ahjteam', 'Girly sneeze'),
    "232358": ("dev", "CC BY", 'RICHERlandTV', 'Heavy Impacts'),
    "233162": ("dev", "CC0", 'JarredGibb', 'Pig - Snort 5 - 96kHz.wav'),
    "234178": ("dev", "CC BY", 'Terhen', 'Balloon_Creak_Long_Twist_2.wav'),
    "234202": ("dev", "CC BY", 'Terhen', 'Balloon_Creak_Long_Twist_7.wav'),
    "234204": ("dev", "CC BY", 'Terhen', 'Balloon_Creak_Long_Twist_5.wav'),
    "242223": ("dev", "CC0", 'ehohnke', 'EndApplause3.wav'),
    "248258": ("eval", "CC0", 'stondi', 'floorboards creaking'),
    "269285": ("dev", "CC BY", 'kwahmah_02', 'swoosh29.wav'),
    "269293": ("dev", "CC BY", 'kwahmah_02', 'swoosh23.wav'),
    "269298": ("dev", "CC BY", 'kwahmah_02', 'swoosh31.wav'),
    "269302": ("dev", "CC BY", 'kwahmah_02', 'swoosh35.wav'),
    "269303": ("dev", "CC BY", 'kwahmah_02', 'swoosh34.wav'),
    "269307": ("dev", "CC BY", 'kwahmah_02', 'swoosh05.wav'),
    "269316": ("dev", "CC BY", 'kwahmah_02', 'swoosh16.wav'),
    "269325": ("dev", "CC BY", 'kwahmah_02', 'swoosh40.wav'),
    "332668": ("dev", "CC0", 'Reitanna', 'big thud2.wav'),
    "334434": ("dev", "CC BY", 'ebcrosby', 'Cat single meow 2'),
    "340717": ("dev", "CC0", 'mickyman5000', 'Power_Hose_Gen_Turn_On.wav'),
    "346693": ("dev", "CC0", 'Adam_N', 'Body fall_03.wav'),
    "346694": ("dev", "CC0", 'Adam_N', 'Body fall_02.wav'),
    "349267": ("dev", "CC0", 'Adam_N', 'Clatter wood_08.wav'),
    "351416": ("dev", "CC0", 'tubbers', 'SWITCH SWISH(FS).mp3'),
    "352207": ("dev", "CC BY", 'InspectorJ', 'Crunching, Wooden Fence, A.wav'),
    "386007": ("dev", "CC0", 'kessir', 'Rabbit Thump on Soil'),
    "386667": ("dev", "CC BY", 'laurenmg95', 'rustling_leaves.wav'),
    "387753": ("dev", "CC BY", 'Jagadamba', 'Slap 10'),
    "394180": ("eval", "CC0", 'saturdaysoundguy', 'Arrow Loose and Flyby'),
    "394732": ("dev", "CC0", 'inseedee', 'inhale'),
    "397317": ("dev", "CC0", 'DesignDean', 'kids_WOAH.wav'),
    "397661": ("dev", "CC BY", 'blimp66', 'OTIS MEOW.aif'),
    "398734": ("dev", "CC0", 'Anthousai', 'owl.wav'),
    "399213": ("dev", "CC BY", 'Mattix', 'CRACKLE_07.wav'),
    "403164": ("dev", "CC BY", 'FallujahQc', 'Footstep_Dirt.wav'),
    "403889": ("eval", "CC BY", 'arundasstp', 'The Indian palm squirrel or three-striped palm squirrel (Funambulus palmarum) (2).mp3'),
    "406270": ("dev", "CC0", 'Anthousai', 'hit - wooden 04.wav'),
    "406271": ("dev", "CC0", 'Anthousai', 'hit - wooden 03.wav'),
    "406272": ("dev", "CC0", 'Anthousai', 'hit - wooden 02.wav'),
    "406273": ("dev", "CC0", 'Anthousai', 'hit - wooden 01.wav'),
    "406274": ("dev", "CC0", 'Anthousai', 'hit - wooden 08.wav'),
    "406275": ("dev", "CC0", 'Anthousai', 'hit - wooden 07.wav'),
    "406276": ("dev", "CC0", 'Anthousai', 'hit - wooden 06.wav'),
    "406285": ("dev", "CC0", 'Anthousai', 'hit - wooden spoon - dropped onto counter 04.wav'),
    "406643": ("dev", "CC0", 'tlcolbe', 'Blowing Out Candle_harsh.wav'),
    "406645": ("dev", "CC0", 'tlcolbe', 'Blowing Out Candle_bigger breath.wav'),
    "410792": ("dev", "CC0", 'univ_lyon3', 'RAPHEL_Gabriel_2017_2018_bulleLacGrotte.wav'),
    "411070": ("dev", "CC0", 'Hjkloom11', 'Crumpling Leaves'),
    "415540": ("dev", "CC BY", 'TheScarlettWitch89', 'Spray bottle.m4a'),
    "416703": ("dev", "CC0", 'FunWithSound', 'Laugh Group of Children.wav'),
    "416859": ("dev", "CC BY", 'tberger2168', 'BEARGrowl_03.wav'),
    "416860": ("dev", "CC BY", 'tberger2168', 'BEARGrowl_02.wav'),
    "416861": ("dev", "CC BY", 'tberger2168', 'BEARGrowl_01.wav'),
    "416862": ("dev", "CC BY", 'tberger2168', 'BEARGrowl_05.wav'),
    "420403": ("dev", "CC0", 'domestophonics', 'Toy car passing by.wav'),
    "422498": ("dev", "CC BY", 'Nightflame', 'Swinging staff whoosh (low) 08.wav'),
    "422511": ("dev", "CC BY", 'Nightflame', 'Swinging staff whoosh (strong) 06.wav'),
    "422512": ("dev", "CC BY", 'Nightflame', 'Swinging staff whoosh (strong) 10.wav'),
    "426206": ("dev", "CC BY", 'kev_durr', 'Torch_Swinging Quickly 1.wav'),
    "426207": ("dev", "CC BY", 'kev_durr', 'Torch_Swinging_ medium speed 1.wav'),
    "427085": ("dev", "CC0", 'Maxyspb', 'Forest Birds singing'),
    "432996": ("dev", "CC0", 'mattyharm', 'Male Snore 2.wav'),
    "434143": ("dev", "CC0", 'mfearnley', 'Cork pop.wav'),
}
# orchestre (VSCO 2 CE, CC0) : nom court -> (fichier, note réelle en demi-tons MIDI)
M, H, B = "Percussion/Marimba/Marimba_hit_Outrigger_%s_loud_01.wav", "Strings/Harp/KSHarp_%s.wav", "Woodwinds/Bassoon/stac/PSBassoon_%s_v2_rr%d.wav"
ORCH = {
    "mb_c5": (M % "C4", 72.04), "mb_g5": (M % "G4", 78.98), "mb_b5": (M % "B4", 83.0), "mb_f4": (M % "F3", 64.99),
    "hp_c3": (H % "C3_mf", 47.99), "hp_g3": (H % "G3_mf", 54.89), "hp_f4": (H % "F4_mf", 64.99), "hp_c5": (H % "C5_mf", 71.89), "hp_e5": (H % "E5_mf", 75.89),
    "hp_g5": (H % "G5_mf", 78.95), "hp_b5": (H % "B5_mf", 82.92), "hp_d6": (H % "D6_mf", 85.93), "hp_a6": (H % "A6_mf", 92.81),
    "bs_c4": (B % ("C2", 1), 60.0), "bs_c4b": (B % ("C2", 2), 60.0), "bs_e4": (B % ("E2", 1), 52.0), "bs_c5": (B % ("C3", 1), 60.0), "bs_a": (B % ("A2", 1), 57.0),
    "gl_g6": ("Percussion/Glock/glock_medium_G5.wav", 91.12), "gl_c7": ("Percussion/Glock/glock_medium_C6.wav", 96.15), "gl_c6": ("Percussion/Glock/glock_medium_C5.wav", 84.12),
    "horn_g": ("Brass/F Horn/stac/MOHorn_stac_A2_v3_rr1.wav", 56.84), "horn_e": ("Brass/F Horn/stac/MOHorn_stac_F2_v3_rr1.wav", 53.09), "horn_c": ("Brass/F Horn/sus/MOHorn_sus_C3_v3_1.wav", 59.99),
    "horn_gs": ("Brass/F Horn/sus/MOHorn_sus_A2_v3_1.wav", 56.95),
    "conga": ("Percussion/Conga-HitN_v2_rr1_Sum.wav", 0), "conga2": ("Percussion/Conga-HitN_v2_rr2_Sum.wav", 0), "tumba": ("Percussion/Tumba-HitN_v3_rr1_Sum.wav", 0), "quinto": ("Percussion/Quinto-HitN_v3_rr1_Sum.wav", 0),
    "log": ("Percussion/LogDrumLo_MedM_v2_rr1_Sum.wav", 0), "logh": ("Percussion/LogDrumHi_MedM_v2_rr1_Sum.wav", 0), "claves": ("Percussion/Claves1_Hit_v2_rr1_Sum.wav", 0),
    "drum": ("Percussion/BDrumNewhit_v3_rr1_Sum.wav", 0), "tamb": ("Percussion/Tamb1-Shake_v1_rr1_Sum.wav", 0), "tree": ("Percussion/BellTree_Stroke1_v1_Sum.wav", 0),
}
WOOD = ["406270", "406271", "406272", "406273", "406274", "406275", "406276"]
DIRT = [.41, .94, 1.43, 1.96, 2.40, 2.90, 3.35]                                          # pas dans la terre (403164)
CRUSH = [.35, .95, 1.50, 1.95, 2.64, 3.02]                                               # feuilles froissées (411070)
SWISH = [(1.45, .55), (2.55, .55), (3.65, .50), (5.0, .55), (6.05, .50), (7.15, .50)]    # une branche feuillue qui fend l'air (351416)


def tone(k, midi, sec, tau=None, cutoff=None, att=.0005):
    x = src(k)
    x = cut(rate(x[max(0, int(np.argmax(np.abs(x) > .1)) - 60):], 2 ** ((midi - sb.sl.ORCH[k][1]) / 12)), 0, sec, att, sec * .5)
    x = dec(x, tau) if tau else x
    return lp(x, cutoff) if cutoff else x


def out(x, rt=.32, wet=.07, seed=1, tone_=2600):
    """L'air de la clairière derrière un son : court, feutré par les feuilles."""
    return tail(x, rt, wet, tone_, .018, seed, None, 250)


def earth(i, r=1., tau=.05):
    """Un appui sur la terre battue : le vrai pas, son grave remonté là où un téléphone le rend."""
    return dec(rate(hit("403164", DIRT[i % 7], .3), r), tau, .006)


def leaf(i, sec=.16, r=1.):
    return bp(cut("411070", CRUSH[i % 6], sec, .012, sec * .7), 700, 7500) if i % 2 else bp(cut("106130", .38 + .05 * (i % 4), sec, .012, sec * .7), 700, 8000)


def plush(i, r=1., tau=.07):
    """Un gros coussin : la chute d'un corps mou, sans claquement."""
    k, t = [("232358", 1.23), ("232358", 2.15), ("346693", .89), ("232358", 3.73), ("346694", .57), ("232358", 4.63)][i % 6]
    return dec(rate(hit(k, t, .5), r), tau, .015)


def swish(i, r=1.7):
    t, d = SWISH[i % 6]
    return rate(cut("351416", t, d, .12, .22), r)


# ------------------------------------------------------------------------------------- les pattes et le sol
def feet():
    for i in range(5):                                                                  # les légers : le bout des pattes
        put(f"light_{i + 1}", mix(.14, (bp(earth(i, 1.5, .022), 200, 5000), 0, 1.), (leaf(i, .10), .002, .30)), -26, top=5500, low=150, fade=.05)
        y = mix(.24, (earth(i + 1, .95, .05), 0, 1.), (dec(rate(hit("386007", [.66, 3.89][i % 2], .25), .8), .04), 0, .6), (leaf(i + 1, .16), .004, .28))
        put(f"heavy_{i + 1}", bell(sat(y, 1.4), 210, 3, .8), -23, top=4500, low=95, fade=.08)
    for i in range(4):                                                                  # l'élan : les feuilles s'envolent, l'air passe
        y = mix(.32, (earth(i + 2, 1.25, .03), 0, .7), (leaf(i, .2), 0, .45), (cut(["269302", "269316", "269298", "269293"][i], .01, .28, .02, .18), .015, .55))
        put(f"hop_{i + 1}", y, -20, top=6500, low=130, fade=.1)
        y = mix(.40, (plush(i, 1.15, .05), 0, .9), (earth(i, .95, .05), 0, .7), (leaf(i + 1, .26), .004, .42))
        put(f"land_{i + 1}", out(bell(sat(y, 1.6), 230, 3, .8), seed=i), -17.5, top=5500, low=95, fade=.12)
    for i in range(3):                                                                  # tombé du ciel, géant qui tape du pied : la terre répond
        y = mix(.8, (dec(rate(hit("93959", [1.11, 2.65, 4.88][i], .7), 1.55), .11, .02), 0, .8), (plush(i + 1, .85, .13), 0, 1.), (dec(rate(hit("332668", .04, .45), 1.0), .10), 0, .8), (leaf(i, .4), .01, .35), (rate(cut("138343", .5, .45, .03, .35), .8), .04, .14))
        put(f"thud_{i + 1}", out(bell(bell(sat(y, 2.6), 170, 2, .8), 460, 5, .8), .5, .09, 10 + i, 1600), -12.5, top=5000, low=92, fade=.2)
    for i in range(2):                                                                  # roulade dans les feuilles
        g = [earth(j, 1.1, .04) for j in range(4)]
        y = mix(.75, (cut("411070", [1.45, 2.60][i], .6, .06, .35), 0, .30), (cut("106130", .22, .55, .08, .3), .02, .5), *[(g[j], t, .7 - .1 * j) for j, t in enumerate((.02, .19, .34, .50))], (plush(i, 1.1, .05), .52, .7))
        put(f"roll_{i + 1}", bell(sat(bp(y, 90, 6500), 1.5), 300, 3), -18, top=6000, low=95, fade=.15)
        y = mix(.95, (plush(i + 2, .9, .1), 0, .8), (cut("106130", .22, .8, .01, .4), .0, .95), (cut("411070", [2.62, 1.48][i], .7, .02, .5), .03, .40), (rate(hit("164472", .16, .2), .9), .02, .20), (cut("386667", 3.1, .8, .05, .6), .1, .3))
        put(f"bush_{i + 1}", out(sat(y, 1.4), .4, .08, 20 + i), -14.5, top=7000, low=100, fade=.3)


# ------------------------------------------------------------------------------------- les chatouilles
def blows():
    for i in range(3):                                                                  # l'élan : la fougère frémit
        y = mix(.42, (rate(cut("411070", CRUSH[i + 1], .34, .16, .12), .9), 0, .5), (swish(i + 1, 1.35), .02, .4))
        put(f"windup_{i + 1}", bp(y, 250, 6000), -25, top=6000, low=200, fade=.12)
    for i in range(4):                                                                  # elle fend l'air : souffle plein, feuilles, un peu de grave
        a = swish(i, [1.75, 1.9, 1.65, 1.8][i])
        b = rate(cut("426207", [1.05, 3.45, 4.68, 6.05][i], .5, .08, .25), 1.25)
        y = mix(.42, (a, 0, 1.), (bell(b, 230, 3), 0, .7), (cut("269307", .02, .3, .05, .2), .02, .3))
        put(f"swing_{i + 1}", y, -17.5, top=6500, low=100, fade=.12)
    for i in range(5):                                                                  # et la touche : un paquet de feuilles contre une peluche
        y = mix(.46, (plush(i, 1.1 + .05 * i, .07), 0, 1.), (dec(rate(hit("13959", .02, .3), .8 + .05 * i), .06), 0, .35), (dec(cut("106130", .36 + .05 * i, .3, .002, .2), .08), 0, .75), (dec(cut("411070", CRUSH[i], .3, .002, .2), .06), .004, .5))
        put(f"hit_{i + 1}", out(bell(bell(sat(y, 2.2), 240, 2, .8), 650, 4, .8), .3, .08, 30 + i), -14, top=6000, low=95, fade=.14)
    for i in range(3):                                                                  # esquivé : l'air passe juste dessous
        y = mix(.5, (rate(cut(["269325", "269303", "269285"][i], [.45, .02, .24][i], .42, .06, .25), .9), 0, .8), (swish(i + 2, 1.5), .02, .5), (leaf(i, .25), .16, .25))
        put(f"miss_{i + 1}", y, -18, top=6500, low=130, fade=.15)
    for i in range(3):                                                                  # projeté, il rebondit : gros coussin gonflé
        a = dec(rate(hit("13959", .02, .42), .72 + .05 * i), .12, .01)
        y = mix(.6, (lp(a, 2200), 0, .8), (plush(i, 1., .10), 0, .9), (leaf(i, .3), .005, .3))
        put(f"bounce_{i + 1}", out(bell(sat(y, 1.9), 300, 3.5, .8), .35, .08, 40 + i), -14, top=5000, low=95, fade=.15)
    for i in range(2):                                                                  # le grand choc doux d'un pouvoir
        y = mix(.9, (plush(i, .8, .15), 0, 1.), (dec(rate(hit("93959", [2.65, 4.88][i], .6), 1.6), .10), 0, .6), (dec(rate(hit("13959", .02, .42), .62), .15), 0, .6), (dec(cut("106130", .34, .6, .002, .5), .2), 0, .55), (rate(cut("426207", 2.38, .6, .02, .4), 1.), .01, .4))
        put(f"boom_{i + 1}", out(bell(bell(sat(y, 2.8), 180, 2, .8), 560, 5, .8), .5, .10, 46 + i, 2000), -11.5, top=5500, low=92, fade=.25)


# ------------------------------------------------------------------------------------- la voix de chacun : un vrai animal
def voices():
    def put3(name, takes, lufs=-18.5, top=7500, low=140):
        for i, (parts, sec) in enumerate(takes):
            y = mix(sec, *[(rate(cut(k, t, d, .012, min(.12, d * .4)), r), at, g) for k, t, d, r, at, g in parts])
            y = bell(hp(sat(y, 2.6), 170), 620, 7, .7) if name == "tuft" else y              # (un ours tient sous 200 Hz : ses harmoniques le font entendre)
            y = hp(y, 900, 4) if name == "drop" else y                                   # (sans les frottements de la main qui tenait la bête)
            put(f"{name}_{i + 1}", out(y, .3, .07, 50 + i), lufs, top=top, low=low, fade=.08)
    # ours : un grognement content, bouche fermée ; lapin : il renifle et tape du pied ; hérisson : petits groins pressés
    put3("tuft", [([("416862", .45, .60, 1.55, 0, 1.)], .5), ([("416861", 1.15, .60, 1.45, 0, 1.)], .5), ([("416862", .35, .55, 1.4, 0, .8), ("416861", 1.20, .95, 1.6, .34, 1.)], 1.0)], low=110, top=5000)
    put3("flop", [([("118965", .84, .14, 1.9, 0, .8), ("118965", 1.08, .12, 2., .10, .6)], .26), ([("386007", .64, .12, 1.25, 0, .8), ("386007", 3.87, .12, 1.3, .12, .9)], .3),
                  ([("118965", .56, .12, 1.9, 0, .5), ("118965", .84, .14, 1.9, .10, .7), ("118965", 1.08, .12, 2.05, .20, .7), ("386007", .64, .14, 1.2, .36, .9), ("386007", 3.87, .14, 1.25, .50, 1.)], .7)], low=200)
    put3("sprout", [([("233162", .22, .26, 1.7, 0, 1.)], .22), ([("233162", .22, .16, 1.85, 0, .8), ("233162", .28, .18, 2.0, .11, 1.)], .28), ([("233162", .22, .2, 1.8, 0, .7), ("233162", .26, .2, 2.0, .13, .8), ("233162", .22, .26, 1.65, .28, 1.)], .5)])
    # hibou ; castor : ses dents sur le bois, sa queue plate ; écureuil ; agneau
    put3("cyclo", [([("398734", 2.36, .42, 1.12, 0, 1.)], .45), ([("398734", 1.12, .16, 1.2, 0, .8), ("398734", 1.42, .46, 1.16, .20, 1.)], .65), ([("398734", 1.12, .16, 1.1, 0, .7), ("398734", 1.42, .46, 1.1, .22, 1.), ("398734", 3.05, .4, 1.06, .68, .8)], 1.1)], low=220, top=4500)
    g = [(["406271", "406273", "406275"][j % 3], .0, .05, 1.5 + .05 * j, .062 * j, .7 + .1 * (j % 2)) for j in range(7)]
    put3("plates", [(g[:4], .3), ([("387753", .04, .14, .62, 0, 1.), ("386007", .64, .14, .9, 0, .8)], .24), (g + [("387753", .04, .14, .62, .50, 1.), ("386007", .64, .14, .9, .50, .9)], .74)], low=160, top=6000)
    put3("crest", [([("403889", .40, .16, .72, 0, 1.)], .24), ([("403889", 2.16, .14, .78, 0, .9), ("403889", 2.75, .14, .74, .15, 1.)], .36), ([("403889", 2.16, .12, .8, 0, .8), ("403889", 2.75, .12, .76, .13, .9), ("403889", 3.46, .12, .82, .26, .9), ("403889", 5.24, .16, .72, .40, 1.)], .62)], top=8000, low=300)
    put3("cloud", [([("200333", 3.30, .40, .95, 0, 1.)], .45), ([("200333", 4.90, .55, .98, 0, 1.)], .58), ([("200333", 1.42, .62, .92, 0, 1.)], .72)], top=6500, low=220)
    # chat ; loutre : petits piaillements ; renard : jappements courts
    put3("prance", [([("334434", .12, .42, 1.18, 0, 1.)], .38), ([("397661", .20, .40, 1.05, 0, 1.)], .40), ([("203121", .19, 1.0, 1.12, 0, 1.)], .92)], top=6500, low=250)
    put3("drop", [([("143125", 6.88, .22, .62, 0, 1.)], .38), ([("143125", 7.40, .22, .66, 0, .9), ("143125", 7.90, .22, .6, .24, 1.)], .62), ([("143125", 6.36, .2, .7, 0, .8), ("143125", 6.88, .2, .64, .20, .9), ("143125", 7.90, .24, .58, .42, 1.)], .85)], top=6500, low=250)
    put3("astro", [([("146343", .40, .22, 1.55, 0, 1.)], .2), ([("146343", 1.80, .24, 1.6, 0, .9), ("146343", 2.32, .24, 1.7, .19, 1.)], .38), ([("146343", .40, .2, 1.65, 0, .8), ("146343", 1.80, .22, 1.75, .18, .9), ("146343", 2.32, .28, 1.5, .37, 1.)], .62)], top=6500, low=220)


# ------------------------------------------------------------------------------------- la petite assemblée et l'air du lieu
def crowd():
    far = lambda x: tail(bp(x, 250, 2800), .8, .22, 2400, .03, 60, .5, 300)              # (derrière les fougères : jamais au premier plan)
    for i, t in enumerate((1.1, 3.0)):
        put(f"giggle_{i + 1}", far(cut("416703", t, 1.5, .15, .7)), -24, top=3000, low=220, fade=.5)
    for i, t in enumerate((.42, 2.58)):
        put(f"woah_{i + 1}", far(rate(cut("397317", t, 1.35, .06, .6), 1.04)), -23, top=3000, low=220, fade=.4)
    c = cut("242223", 5.6, 3.2, .12, 1.8, False)
    put("clap", tail(bp(c, 250, 4200), .7, .15, 3000, .025, 62, .5, 300) + mix(len(tail(c, .7, 0, 3000, .025, 62, .5)) / SR, (bp(cut("416703", 1.1, 2.6, .3, 1.4, False), 300, 2600), .25, .35)), -20, top=4500, low=200, fade=1.)

    def bed(x, sec, lo, hi):
        return seamless(bp(x[:n_(sec + 1.2)], lo, hi), 1.2)
    a = even(bp(src("427085")[n_(2.):n_(12.)], 1800, 6500), .8, 1.)                      # oiseaux de sous-bois, tous au même plan, et le vent dans les feuilles
    w = even(bp(src("129427")[n_(1.):n_(11.)], 220, 4500), .5, 1.)
    put("amb_day", bed(.75 * norm(a) + .8 * norm(lp(w, 2600)), 8.4, 200, 6000), -32, top=6000, low=180, loop=True, q=1, sr=32000)
    a = even(bp(src("33794")[n_(6.):n_(16.)], 2500, 7000), .8, 1.)                       # le soir : les grillons, au loin
    put("amb_dusk", bed(.55 * norm(a) + .9 * norm(lp(w, 1500)), 8.4, 180, 6000), -33, top=6000, low=150, loop=True, q=1, sr=32000)


# ------------------------------------------------------------------------------------- les pouvoirs
def powers():
    y = mix(.9, (tone("hp_g5", 79, .7, .25), 0, .7), (tone("hp_b5", 84, .8, .3), .10, .8), (tone("gl_c6", 84, .5, .15, 3500), .10, .12))
    put("ready", out(y), -19, top=7000, low=200, fade=.3)
    for i in range(2):                                                                  # lancé : une rafale de feuilles qui monte, la harpe dessous
        p = [60, 64, 67, 72, 76, 79][i:]
        y = mix(1.1, (bell(rate(cut("426207", [2.2, 4.6][i], .9, .25, .4), 1.1), 260, 3), 0, .7), (cut("386667", [3.0, 1.2][i], .9, .2, .5), 0, .35), (cut("411070", [2.55, 1.45][i], .6, .1, .3), .1, .22),
                *[(tone(["hp_f4", "hp_f4", "hp_f4", "hp_c5", "hp_e5", "hp_g5"][i:][j], m, .7, .25), .05 + .045 * j, .45) for j, m in enumerate(p)])
        put(f"cast_{i + 1}", out(y, .4, .08), -17, top=6500, low=110, fade=.35)
    y = mix(1.1, *[(tone(["gl_c6", "gl_c6", "gl_g6", "gl_c7"][j], m, .8, .25, 5000), .05 * j, .35) for j, m in enumerate((84, 88, 91, 96))], (tone("hp_c5", 72, .9, .35), 0, .5), (tone("hp_g5", 79, .9, .35), .05, .5))
    put("perfect", out(y, .5, .1), -18, top=8000, low=200, fade=.4)
    for i in range(2):                                                                  # la tornade : un grand tour d'air plein de feuilles
        y = mix(.8, (bell(rate(cut("426206", [.85, 3.15][i], .75, .2, .3), 1.05), 220, 3), 0, 1.), (swish(i + 3, 1.05), .02, .8), (cut("411070", [1.48, 2.62][i], .6, .15, .3), .04, .3))
        put(f"spin_{i + 1}", y, -15, top=6500, low=95, fade=.25)
    for i in range(3):                                                                  # lettres, chiffres : des blocs de bois
        m = [72, 76, 79][i]
        y = mix(.55, (dec(rate(hit("434143", [.69, 3.48, 8.90][i], .25), 1.5 + .15 * i), .05), 0, .8), (tone("mb_c5" if i < 2 else "mb_g5", m, .5, .15), .004, .75))
        put(f"pop_{i + 1}", out(y), -17, top=6500, low=150, fade=.15)
        y = mix(.36, (dec(rate(hit(WOOD[2 * i], .002, .3), .85 + .06 * i), .05), 0, .8), (dec(rate(hit("logh", .002, .3), 1.05 + .1 * i), .06), 0, .5), (plush(i, 1.15, .05), 0, .7), (leaf(i, .15), .003, .25))
        put(f"block_{i + 1}", out(bell(sat(y, 1.8), 420, 3, .8)), -14.5, top=6500, low=100, fade=.1)
        y = mix(.6, (dec(rate(hit("349267", .50, .5), .85 + .07 * i), .08), 0, .7), (dec(rate(hit("93959", [1.11, 4.88, 6.25][i], .5), 1.7), .08), 0, .8), (plush(i + 1, .95, .09), 0, .8), (leaf(i, .3), .006, .4))
        put(f"slab_{i + 1}", out(bell(bell(sat(y, 2.2), 200, 2, .8), 500, 3.5, .8), .4, .08), -13, top=6000, low=92, fade=.15)
        y = rate(cut("394180", .08, .55, .15, .3), .62 + .07 * i)[:n_(.42)]
        put(f"fall_{i + 1}", mix(.45, (bp(y, 250, 4500), 0, .5), (cut("269307", .0, .4, .15, .15), 0, .35), (rate(cut("426206", .85, .42, .2, .12), 1.2), 0, .5)), -21, top=5000, low=130, fade=.1)
    n = [60, 62, 64, 67, 69, 72, 74, 76, 79, 81, 84, 86, 88, 91]                         # l'arc-en-ciel : une vraie harpe qui monte
    k = ["hp_f4"] * 5 + ["hp_c5"] * 2 + ["hp_e5"] + ["hp_g5"] * 2 + ["hp_b5"] + ["hp_d6"] * 2 + ["hp_a6"]
    y = mix(1.9, *[(tone(k[j], m, 1.0, .4), .042 * j, .55 - .01 * j) for j, m in enumerate(n)])
    put("rainbow", out(y, .7, .12, 3), -18, top=7500, low=150, fade=.6)
    y = mix(.95, (rate(cut("191172", .1, 1.0, .25, .3), 1.05), 0, .30), (rate(cut("426207", 4.6, .9, .3, .25), 1.15), 0, .8), (cut("269325", .4, .45, .1, .2), .35, .4))
    put("slide", bell(y, 280, 3), -18, top=5500, low=110, fade=.25)
    for i in range(3):                                                                  # cerceaux d'osier : ils tournent, puis serrent
        y = mix(.42, (cut(["422498", "422511", "422512"][i], .0, .32, .03, .18), 0, .8), (dec(rate(hit(WOOD[i], .002, .1), 1.6), .012), .02, .3), (rate(cut("248258", .80 + .3 * i, .25, .05, .15), 1.1), .04, .16))
        put(f"hoop_{i + 1}", y, -20, top=6000, low=140, fade=.12)
        y = mix(.32, (dec(rate(hit("claves", .003, .2), .55 + .05 * i), .03), 0, .45), (dec(rate(hit(WOOD[i + 3], .002, .2), 1.1), .03), 0, .7), (dec(rate(hit("352207", [.40, 1.88, .60][i], .2), 1.1), .03), .01, .25), (plush(i, 1.2, .045), 0, .5))
        put(f"clack_{i + 1}", out(sat(y, 1.4)), -16.5, top=6500, low=110, fade=.08)
    for i in range(2):                                                                  # un copain de plus, dans un nuage de graines : pouf
        y = mix(.5, (rate(cut("406643", 1.14, .42, .02, .3), 1.1), 0, .8), (dec(rate(hit("434143", [2.10, 11.88][i], .25), 1.1), .06), 0, .7), (leaf(i, .3), .01, .4), (plush(i, 1.2, .05), 0, .5))
        put(f"poof_{i + 1}", out(y), -17, top=6000, low=110, fade=.15)
    put("inhale", bp(rate(cut("394732", .30, 1.1, .25, .25), 1.15), 300, 6000), -22, top=6000, low=250, fade=.15)
    g, w = rate(cut("416860", .9, 1.5, .03, .6), 1.75), rate(cut("426206", .85, .9, .05, .6), .9)                     # le grand cri : un « rrraah » de lionceau et la rafale qu'il pousse
    y = mix(1.1, (bell(sat(g, 2.2), 700, 5, .8), 0, .9), (w, .0, .9), (cut("386667", 3.2, 1.0, .03, .6), .02, .45), (cut("411070", 2.62, .6, .03, .4), .05, .3))
    put("shout", out(sat(y, 1.4), .7, .12, 5, 2200), -13.5, top=6000, low=110, fade=.35)
    e = rate(cut("234202", 1.0, .75, .1, .2), .75)                                       # géant : il se gonfle comme un ballon, puis se dégonfle
    y = mix(.95, (bell(lp(e, 3500), 500, 4), .0, .55), (bp(rate(cut("394732", .30, 1.0, .1, .3), .9), 250, 4000), 0, .5), *[(tone("bs_e4", m, .3, .12, 1800), .05 + .10 * j, .30) for j, m in enumerate((48, 52, 55, 60, 64))])
    put("grow", y, -17, top=4500, low=110, fade=.2)
    z = cut("234202", 3.6, .7, .02, .4)
    y = mix(.75, (bp(rate(cut("406645", 1.1, 1.1, .03, .7), 1.4), 300, 6000), 0, .75), (lp(rate(z, .9), 3000), .0, .25), (rate(cut("269298", .30, .35, .05, .2), .8), .05, .3))
    put("shrink", y, -19, top=5500, low=150, fade=.3)
    put("honk", out(mix(.62, (tone("bs_c4", 55, .20, .16, 3500), 0, .9), (tone("bs_c4b", 55, .34, .22, 3500), .22, 1.), (tone("bs_a", 59, .20, .16, 3000), 0, .5), (tone("bs_a", 59, .34, .22, 3000), .22, .55))), -16, top=4500, low=110, fade=.15)   # la petite auto : poire à deux notes
    c = src("420403")
    i0 = int(np.argmax(np.sqrt(lp(c ** 2, 4).clip(0)))) / SR
    y = mix(.85, (rate(cut("420403", max(0, i0 - .45), .95, .25, .2), 1.2), 0, .9), (rate(cut("191172", .1, .9, .3, .2), 1.), 0, .4), *[(dec(rate(hit("log", .002, .1), 1.2 + .05 * j), .02), .02 + .06 * j * (1 - .02 * j), .16) for j in range(11)])
    put("motor", bell(bp(y, 120, 4500), 320, 3), -17, top=4500, low=110, fade=.15)
    for i in range(2):                                                                  # pare-chocs en caoutchouc
        y = mix(.6, (dec(rate(hit("13959", .02, .42), .68 + .1 * i), .13), 0, 1.), (plush(i, .9, .11), 0, .8), (dec(rate(hit("406285", .07, .3), .8), .05), 0, .3), (leaf(i, .3), .01, .3))
        put(f"bump_{i + 1}", out(bell(sat(y, 2.2), 320, 3, .8), .4, .08), -12.5, top=5000, low=92, fade=.18)
    g = rate(cut("416859", .9, 1.4, .06, .5), 1.35)                                      # le dino : il appelle, puis il lèche
    y = mix(1.05, (bell(sat(g, 1.8), 600, 4), 0, .75), (tone("bs_e4", 47, .5, .25, 1400), .02, .5), (tone("bs_a", 54, .5, .25, 1400), .30, .5))
    put("dino", out(y, .6, .1, 7, 1800), -16, top=4500, low=100, fade=.3)
    y = mix(.75, (rate(cut("178021", 7.68, .35, .03, .15), .62), 0, .8), (rate(cut("178021", 9.58, .3, .03, .15), .75), .24, .6), (rate(hit("88511", 1.46, .3), .75), .40, .5))
    put("lick", bell(lp(y, 5000), 480, 3), -16.5, top=5000, low=130, fade=.15)
    y = mix(.75, (rate(cut("386667", 1.2, .6, .1, .3), .9), 0, .5), (rate(cut("248258", 1.95, .4, .06, .2), 1.25), .02, .3), (tone("mb_c5", 67, .4, .1), .06, .4), (tone("mb_c5", 72, .4, .1), .18, .45), (tone("mb_c5", 76, .4, .12), .30, .5), (rate(hit("434143", 5.45, .2), 1.2), .42, .4))
    put("flower", out(y), -18.5, top=6000, low=140, fade=.2)                             # la fleur pousse et s'ouvre
    for i, r in enumerate((1.12, 1.25, 1.02)):                                          # le pollen fait éternuer : un vrai atchoum
        put(f"sneeze_{i + 1}", out(rate(cut("221593", .50, .62, .01, .2), r)), -17, top=6000, low=180, fade=.12)
    for i, m in enumerate((72, 76, 79, 81, 79, 84)):                                    # la danse : marimba, tambour, hochet
        y = mix(.5, (tone(["mb_c5", "mb_c5", "mb_g5", "mb_g5", "mb_g5", "mb_b5"][i], m, .45, .16), 0, .75), (tone("mb_f4", m - 12, .4, .12), 0, .5), (dec(rate(hit(["conga", "quinto", "conga2"][i % 3], .003, .3), 1.05), .08), 0, .6), (cut("tamb", .02, .14, .01, .08), .13, .16))
        put(f"dance_{i + 1}", out(y), -16.5, top=6500, low=110, fade=.12)
    g = rate(cut("191175", 1.8, 2.0, .05, .5), .72)[:n_(1.9)]                            # la grosse boule roule sur la terre
    kn = cloud(1.9, [earth(j, .85, .06) for j in range(6)] + [plush(j, 1.1, .05) for j in range(3)], 12, 70, .8, 1.15, .4, False)
    e = np.interp(np.arange(n_(1.9)) / SR, [0, .15, .75, 1.3, 1.9], [0, .7, 1., .8, 0])
    put("bigroll", bell(sat(mix(1.9, (lp(norm(g[:n_(1.9)]) * e[:len(g)], 1400), 0, 2.2), (norm(kn) * e, 0, 5.)), 1.6), 260, 3), -15.5, top=3000, low=92, fade=.25)
    y = mix(.55, (rate(hit("88511", 3.0, .4), .72), 0, .7), (dec(rate(hit("13959", .02, .42), .65), .12), 0, .8), (lp(rate(cut("234204", 3.3, .3, .02, .15), .7), 2500), .05, .35))
    put("squash", out(bell(sat(y, 1.8), 380, 3)), -14.5, top=5000, low=95, fade=.15)
    y = mix(.42, (dec(rate(hit("434143", 3.48, .3), 1.15), .08), 0, .9), (dec(rate(hit("13959", .02, .3), 1.35), .06), .01, .6))
    put("unsquash", out(y), -16.5, top=5000, low=110, fade=.12)
    y = mix(.4, (dec(rate(hit("33932", .02, .4), .95), .07), 0, .5), (dec(rate(hit("164581", .12, .3), .8), .05), 0, .5), (plush(0, 1.2, .04), 0, .4))
    put("helmet", out(y), -18, top=5500, low=130, fade=.12)
    h, f = even(src("340717")[n_(1.66):n_(2.56)], 12), even(cut("415540", 2.78, .28, .004, .004), 12)       # la lance à mousse : le jet, l'air, les bulles
    h = seamless(np.tile(h, 3), .1)[:n_(1.45)]
    bub = cloud(1.45, [bp(hit("410792", t, .12), 300, 5000) for t in (.29, .71, .98, 1.10, 1.34)], 20, 71, .8, 1.4, .3, False)
    y = mix(1.6, (norm(bp(h, 250, 5000)) * np.interp(np.arange(len(h)) / SR, [0, .08, 1.2, 1.45], [.2, 1, 1, 0]), 0, 3.), (norm(bub), .05, 1.6), (norm(bp(np.tile(f, 6)[:n_(1.4)], 1500, 7000)), 0, .35))
    put("hose", y, -18, top=6000, low=140, fade=.25)
    y = mix(.62, (plush(3, 1.0, .09), 0, .8), (rate(cut("399213", .02, .4, .03, .25), .9), 0, .4), (lp(rate(cut("234178", 2.6, .3, .04, .2), .55), 1800), .05, .22), (tone("hp_e5", 76, .5, .2), .08, .35), (tone("hp_g5", 79, .5, .2), .16, .35))
    put("hug", out(y), -17, top=5500, low=110, fade=.2)
    for i, (k1, m) in enumerate((("hp_g5", 79), ("hp_e5", 76), ("hp_e5", 74), ("hp_c5", 72))):       # la berceuse : harpe et boîte à musique
        y = mix(1.2, (tone(k1, m, 1.1, .4), 0, .7), (tone("gl_c6", m + 12, .9, .22, 4500), 0, .22), (tone("hp_c3", [48, 43, 43, 48][i], 1.1, .5), 0, .5 if i % 2 == 0 else 0))
        put(f"lull_{i + 1}", out(y, .6, .12), -20, top=6000, low=120, fade=.5)
    put("snore_1", out(rate(cut("432996", .42, 1.15, .15, .4), 1.35)), -23, top=3500, low=130, fade=.25)
    put("snore_2", out(rate(cut("432996", 2.45, 1.0, .25, .5), 1.25)), -26, top=4000, low=200, fade=.3)
    y = mix(.8, *[(tone(["horn_g", "horn_g", "horn_gs"][j], m, d, None, 3500, .004), t, g) for j, (t, m, d, g) in enumerate(((0, 55, .16, .7), (.16, 55, .16, .7), (.32, 60, .46, 1.)))], (tone("horn_e", 52, .16, None, 3000, .004), 0, .4), (tone("horn_e", 52, .16, None, 3000, .004), .16, .4), (tone("horn_c", 64, .46, None, 3500, .004), .32, .55))
    put("call", out(y, .9, .16, 8), -17, top=5000, low=110, fade=.3)                     # le début : un vrai cor des bois, court
    y = mix(.9, (tone("horn_c", 67, .5, None, 3500, .004), 0, .7), (tone("horn_gs", 60, .5, None, 3500, .004), 0, .7), (dec(rate(hit("tumba", .003, .4), 1.1), .12), 0, .7), (dec(rate(hit("drum", .003, .5), 1.6), .1), 0, .6))
    put("go", out(y, .8, .14, 9), -15.5, top=5000, low=95, fade=.3)


# ------------------------------------------------------------------------------------- autour du match
def around():
    for i in range(3):                                                                  # choisir : un petit bout de bois et une feuille
        y = mix(.16, (dec(rate(hit(WOOD[i], .002, .14), 1.2 + .1 * i), .018), 0, .9), (dec(rate(hit("logh", .002, .12), 1.4 + .15 * i), .025), 0, .4), (leaf(i, .1), .004, .2))
        put(f"pick_{i + 1}", y, -20, top=6000, low=150, fade=.05)
    # gagné : le cor des bois, la harpe et le marimba, en do majeur ; perdu : les mêmes, doux et chaleureux ; cadeau : la harpe seule
    y = mix(2.9, *[(tone(k, m, d, None, 3500, .004), t, g) for k, m, d, t, g in (("horn_g", 55, .16, 0, .6), ("horn_g", 60, .16, .16, .7), ("horn_g", 64, .16, .32, .75), ("horn_gs", 67, .9, .50, .8), ("horn_c", 60, .9, .50, .6), ("horn_gs", 64, .9, .50, .55))],
            *[(tone(k, m, 1.8, .7), .50 + .045 * j, .5) for j, (k, m) in enumerate((("hp_c3", 48), ("hp_f4", 64), ("hp_c5", 72), ("hp_e5", 76), ("hp_g5", 79), ("hp_b5", 84), ("hp_d6", 88)))],
            *[(tone("mb_c5", m, .7, .2), t, .4) for t, m in ((0, 67), (.16, 72), (.32, 76), (.50, 79), (.50, 72))], (dec(rate(hit("tumba", .003, .5), 1.05), .16), .50, .7), (dec(rate(hit("drum", .003, .5), 1.6), .12), .50, .6))
    put("win", out(y, 1.1, .16, 11, 3500), -15.5, top=7500, low=95, fade=.8, q=5)
    y = mix(2.3, *[(tone(k, m, 1.7, .6), t, .55) for t, k, m in ((0, "hp_c5", 67), (.17, "hp_c5", 72), (.34, "hp_e5", 76), (.55, "hp_g3", 55), (.55, "hp_f4", 64), (.55, "hp_c5", 72), (.60, "hp_g5", 79))], (tone("horn_gs", 60, .9, None, 2500, .02), .55, .35), (tone("horn_gs", 64, .9, None, 2500, .02), .55, .3))
    put("bravo", out(y, .9, .14, 12, 3000), -18, top=6500, low=110, fade=.6)
    y = mix(1.9, *[(tone(k, m, 1.3, .5), .075 * j, .5) for j, (k, m) in enumerate((("hp_c5", 72), ("hp_e5", 76), ("hp_g5", 79), ("hp_b5", 84), ("hp_d6", 88), ("hp_a6", 91)))], *[(tone("gl_c6", m, .8, .2, 4500), t, .14) for t, m in ((.225, 84), (.375, 91))])
    put("gift", out(y, .8, .12, 13, 3500), -17.5, top=8000, low=150, fade=.5)


FAM = dict(feet=feet, blows=blows, voices=voices, crowd=crowd, powers=powers, around=around)
if __name__ == "__main__":
    sb.run("ar", FAM, SOURCES, ORCH, "arena_src")
