# -*- coding: utf-8 -*-
"""
« Dino aux trousses » (sfx_rn_*.ogg) : ses sons, tirés de VRAIS enregistrements libres.

Le dinosaure est un empilement de fauves ralentis (tigre, lion, un grondement de grosse bête) ; ses pas, une chute lourde et
des gravats ; la léchouille, de l'ananas écrasé et de l'éponge ; les obstacles, une palissade qu'on brise pour de bon.
RunSounds.kt dit quand et à quel niveau ils sont joués.

    python scripts/make_run_sounds.py --out DOSSIER        -> écrit les .ogg dans DOSSIER (à écouter d'abord)
    python scripts/make_run_sounds.py                      -> écrit dans app/src/main/res/raw ; l'appli ne garde qu'une prise de chaque,
                                                              choisie à l'oreille : roar_1, growl_1, snort, step_1, lick_1, clang, smash_3
    python scripts/make_run_sounds.py --only roar,step     -> seulement ces familles

Prises : FSD50K (extraits de Freesound, chacun sous sa licence ; ici seulement CC0 et CC BY), téléchargées une fois dans --cache.
Auteurs et licences : SOURCES et CREDITS-ASSETS.md. Dépendances : numpy, scipy, soundfile, ffmpeg (PATH).
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import sound_bank as sb   # noqa: E402

sl = sb.sl
cut, hit, rate, dec, mix, bp, lp, hp, tail, sat = sl.cut, sl.hit, sl.rate, sl.dec, sl.mix, sl.bp, sl.lp, sl.hp, sl.tail, sl.sat

SOURCES = {
    "185069": ("dev", "CC0", "juryduty", "dragonroar.wav"),
    "186673": ("dev", "CC BY", "StephenSaldanha", "SRSFX_LargeBeast_LongGrunts.wav"),
    "223978": ("eval", "CC0", "roman_cgr", "Lion lament"),
    "347258": ("dev", "CC BY", "jeremywen", "tiger roards at zoo - edit.wav"),
    "261336": ("dev", "CC0", "Stereo Surgeon", "Slowmo Voice Growl.wav"),
    "416859": ("dev", "CC BY", "tberger2168", "BEARGrowl_03.wav"),
    "400702": ("dev", "CC0", "ohmypro", "HORSE BLOWS FARM AMBIANCE.wav"),
    "389295": ("dev", "CC BY", "ThemaggotR", "PasosGrandes_Sound_FX.wav"),
    "332668": ("dev", "CC0", "Reitanna", "big thud2.wav"),
    "429169": ("dev", "CC BY", "aropson", "heavy impact 1.wav"),
    "132929": ("dev", "CC0", "CkSned", "Explosion and Rubble/Debris"),
    "204026": ("dev", "CC BY", "duckduckpony", "Impacts_Splatter_Pineapple_001.wav"),
    "361030": ("dev", "CC0", "gprosser", "splat2.ogg"),
    "88511": ("dev", "CC BY", "GagaMan", "squish.wav"),
    "14060": ("dev", "CC0", "adcbicycle", "7.wav"),
    "386113": ("dev", "CC0", "ldezem", "Anvil - Lokomo 125 kg - Hammer on 3mm steel 1 time short"),
    "352207": ("dev", "CC BY", "InspectorJ", "Crunching, Wooden Fence, A.wav"),
    "352182": ("dev", "CC BY", "InspectorJ", "Snapping, Wooden Fence, H.wav"),
    "352197": ("dev", "CC BY", "InspectorJ", "Snapping, Wooden Fence, K.wav"),
    "164472": ("dev", "CC0", "Adam_N", "Crack of branch 3.wav"),
}


def put(name, x, lufs, top, low, fade):
    sb.put(name, x, lufs, top=top, low=low, fade=fade)


def unit(x):
    return x / (np.abs(x).max() + 1e-9)


def rasp(x, k, g, hi=2600):
    """Du râpeux entre 350 Hz et [hi] : ce qu'un petit haut-parleur laisse passer d'une grosse voix."""
    return unit(hp(x, 110)) + g * unit(bp(sat(x, k), 350, hi))


def swell(x, a, r):
    """Une entrée en [a] s et une sortie en [r] s, arrondies."""
    n, i, o = len(x), sl.n_(a), sl.n_(r)
    e = np.ones(n)
    e[:i] = np.sin(np.linspace(0, np.pi / 2, i)) ** 2
    e[-o:] *= np.cos(np.linspace(0, np.pi / 2, o)) ** 2
    return x * e


def roars():
    # un tigre et un lion ralentis pour la taille, un souffle rauque dessous ; jamais plus de deux secondes
    for i, (t, r, l, lr, d) in enumerate([(2.45, .66, 4.35, .74, 7.25), (.38, .62, 11.3, .70, 3.95)]):
        a = unit(rate(cut("347258", t, 1.35, .03, .35), r))
        b = unit(rate(cut("223978", l, 1.5, .08, .4), lr))
        c = unit(rate(cut("185069", d, 1.7, .10, .5), .84))
        g = unit(rate(cut("186673", 1.0 + 2 * i, 1.5, .10, .5), .80))
        y = mix(2.0, (lp(a, 6000), 0, 1.0), (lp(b, 3500), .03, .75), (bp(c, 90, 2600), .06, .55), (lp(g, 900), .02, .45))
        put(f"roar_{i + 1}", tail(swell(rasp(sat(y, 1.5), 5, 1.15), .03, .5), .9, .22, 2600, .03, 40 + i), -17, 6500, 80, .35)


def growls():
    # le grondement qu'on entend quand il est juste derrière
    for i, (t, r) in enumerate([(1.0, .84), (1.35, .76)]):
        a = unit(rate(cut("416859", t, 1.0, .10, .35), r))
        b = unit(rate(cut("261336", .30 + .12 * i, .95, .10, .3), .86))
        y = mix(1.25, (lp(a, 2600), 0, 1.0), (bp(b, 90, 1800), .04, .7))
        put(f"growl_{i + 1}", tail(swell(rasp(y, 5, .95, 1900), .10, .35), .5, .14, 1800, .02, 50 + i), -21, 3600, 80, .25)


def snorts():
    # il souffle par les naseaux
    a = unit(rate(cut("400702", 6.35, .55, .04, .25), .66))
    put("snort", tail(swell(bp(a, 110, 4200), .04, .3), .3, .10, 2200, .01, 60), -22, 5000, 90, .2)


def steps():
    # deux tonnes qui se posent : le poids, puis les cailloux que ça réveille
    for i, (t, r, d) in enumerate([(.10, 1.0, 3.1), (.55, .94, 3.6), (1.25, 1.05, 4.2)]):
        low = unit(rate(hit("389295", t, .32, fo=.15), r))
        body = unit(dec(rate(hit("332668", .03, .45), .72 + .05 * i), .10))
        grit = unit(cut("132929", d, .45, .02, .3))
        knock = unit(dec(rate(hit("429169", .01, .25), .8), .05))
        y = mix(.62, (low, 0, .55), (body, 0, 1.0), (bp(knock, 200, 2200), .002, .95), (bp(sat(body, 5), 260, 1300), .001, .45), (bp(grit, 500, 4200), .03, .22))
        put(f"step_{i + 1}", tail(sat(y, 1.3), .35, .10, 1600, .01, 70 + i), -21, 4200, 90, .15)


def licks():
    # la grande léchouille : longue, mouillée, qui remonte, et le petit bruit de ventouse au bout
    for i, (t, u) in enumerate([(1.47, .10), (3.05, .10)]):
        wet = unit(rate(cut("88511", t, .55, .03, .2), .74 + .06 * i))
        juice = unit(rate(cut("204026", [1.65, 3.85][i], .5, .02, .25), .80))
        n = len(wet)
        rise = np.interp(np.cumsum(np.linspace(.82, 1.30, n)), np.arange(n), wet, right=0)                    # (le ton monte avec la langue)
        pop = unit(rate(hit("361030", .0, .22, fo=.1), 1.25))
        y = mix(.85, (lp(rise, 5200), 0, 1.0), (bp(juice, 250, 4800), .05, .5), (lp(pop, 3800), .48, .55))
        put(f"lick_{i + 1}", tail(swell(y, .03, .12), .22, .08, 2600, .008, 80 + i), -19, 6000, 110, .1)


def clang():
    # le casque prend le coup : une tôle mate, pas une cloche
    a = unit(dec(rate(hit("386113", .0, .6, fo=.2), .92), .11))
    b = unit(rate(hit("14060", .0, .35, fo=.15), .74))
    c = unit(dec(rate(hit("332668", .03, .3), 1.3), .05))
    put("clang", tail(mix(.6, (lp(a, 6500), 0, 1.0), (bp(b, 400, 6000), .015, .5), (c, 0, .7)), .3, .10, 3000, .01, 90), -18.5, 7000, 120, .2)


def smashes():
    # le bois éclate pour de bon : le choc, la planche qui cède, les morceaux qui retombent
    for i, (k, t, d) in enumerate([("352182", .88, 1.9), ("352197", 1.85, 2.4), ("352207", 1.55, 2.9)]):
        plank = unit(cut(k, t, .50, .004, .25))
        crack = unit(hit("164472", .05, .30, fo=.12))
        thud = unit(dec(rate(hit("332668", .03, .4), .95), .07))
        bits = unit(cut("132929", d, .8, .03, .5))
        y = mix(1.0, (plank, 0, 1.0), (rate(crack, .85 + .1 * i), .004, .6), (thud, 0, .9), (bp(bits, 350, 5000), .08, .28))
        put(f"smash_{i + 1}", tail(sat(y, 1.3), .4, .12, 3000, .012, 100 + i), -17.5, 7500, 100, .3)


FAM = dict(roar=roars, growl=growls, snort=snorts, step=steps, lick=licks, clang=clang, smash=smashes)

if __name__ == "__main__":
    sb.run("rn", FAM, SOURCES, {}, "run_src")
