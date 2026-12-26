# -*- coding: utf-8 -*-
"""
The animal friend at home: every sound of the game, cut from real recordings (the FSD50K dataset and
Wikimedia Commons, CC0 or CC BY; the only synthesis is the dragon's tiny sparkle).

    python scripts/make_friend_sounds.py                  -> every ogg, the listening reels, sources.md and credits.md
    python scripts/make_friend_sounds.py --only pup_bark  -> only the sounds whose name starts that way
    python scripts/make_friend_sounds.py --no-docs        -> ogg files only

Work folder (git-ignored): .tmp/sons_amis  (sources/ downloads, ogg/ results, listen/ mp3 reels with their time codes).
A missing source is downloaded again: FSD50K clips (recordings of freesound.org users, named by their Freesound id)
come from the copy of the dataset on Hugging Face; author, title and licence are those of the dataset's metadata.

A recipe (SOUNDS) is a list of takes, a take is a list of layers. A layer is a cut of one source:
    c("id", start, end, rate=1, hp=0, lp=0, nr=0, g=0, at=0, fi=.003, fo=.03, notch=(), loop=0, swell=False)
rate  < 1 slower and lower, > 1 faster and higher (plain resampling: keeps the grain of a real throat)
hp/lp filters in Hz      nr  noise reduction in dB (profile = the quiet moments of the source)
notch steady whistles to remove, Hz       loop  length of the crossfade of a seamless loop, s
g     level of the layer in dB, every layer being first brought to the same level       at  start of the layer in s
Mastering: trimmed start, fades, one loudness per family (K-weighted, loudest 100 ms), true peak under -1.5 dBFS.
Needs numpy, scipy, soundfile and ffmpeg in the PATH.
"""
import argparse
import subprocess
import tempfile
import time
import urllib.request
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy import signal
from scipy.ndimage import maximum_filter1d, uniform_filter1d

SR = 44100
WORK = Path(__file__).resolve().parent.parent / ".tmp" / "sons_amis"
FSD50K = "https://huggingface.co/datasets/Fhrozen/FSD50k/resolve/main/clips/%s/%s.wav"
CREDIT_SECTION = "brain"      # an existing section of the credits page of the app

# FSD50K id -> (author, title, licence, half of the dataset)      other -> (author, title, licence, page, address of the audio)
SOURCES = {
    "14186": ("adcbicycle", "38.wav", "CC0", "dev"),
    "32043": ("ERH", "horse snort 2.wav", "CC BY 3.0", "dev"),
    "33393": ("digifishmusic", "Australian-WoodDuck1.wav", "CC BY 3.0", "dev"),
    "33395": ("digifishmusic", "Australian-WoodDuck3.wav", "CC BY 3.0", "dev"),
    "34592": ("dobroide", "20070506.rubber.duckies.02.wav", "CC BY 3.0", "dev"),
    "34597": ("dobroide", "20070506.rubber.duckies.07.wav", "CC BY 3.0", "dev"),
    "56552": ("ERH", "fr0608bg Grey Parrot 2.wav", "CC BY 3.0", "dev"),
    "57181": ("Erdie", "camel.flac", "CC BY 3.0", "eval"),
    "57791": ("reinsamba", "1192_cow_close.wav", "CC BY 3.0", "dev"),
    "60155": ("morgantj", "child_murmuring_a_tune.mp3", "CC BY 3.0", "eval"),
    "62591": ("bsumusictech", "Arch Leaf.wav", "CC0", "eval"),
    "63618": ("Benboncan", "Cow Close.wav", "CC BY 3.0", "dev"),
    "88499": ("shakaharu", "ball tap catch basketball.wav", "CC0", "dev"),
    "97381": ("soundbytez", "jaguar.wav", "CC BY 3.0", "dev"),
    "115534": ("Puniho", "Dog Drinking Water.wav", "CC BY 3.0", "eval"),
    "121891": ("StephenSaldanha", "DOGFX_BICHONFRISE_CRY 02.wav", "CC BY 3.0", "dev"),
    "126037": ("mhtaylor67", "Dog Huffing", "CC0", "eval"),
    "133282": ("animationIsaac", "thump (on carpet)", "CC0", "dev"),
    "135462": ("JoelAudio", "LETTUCE_SNAP_CRUNCH_LONG_002.wav", "CC BY 3.0", "eval"),
    "140219": ("shall555", "sh_Man_Running_Footsteps_On_Carpet.wav", "CC BY 3.0", "dev"),
    "148796": ("SpliceSound", "Footsteps, Solid Wood, Female Socks, Jumping.wav", "CC0", "dev"),
    "155309": ("Jace", "Dog Double Bark", "CC0", "dev"),
    "177138": ("francisjanderson", "Bounce-SeaglassOnWood.WAV", "CC BY 3.0", "dev"),
    "178021": ("LampEight", "Soapy Hands", "CC0", "dev"),
    "179671": ("AlucardsBride", "girly giggle.mp3", "CC0", "eval"),
    "181355": ("lolux", "washing_hands_+_shake_dry.wav", "CC0", "dev"),
    "181922": ("CapsLok", "Crunchy Bites.wav", "CC0", "eval"),
    "182854": ("pitchtwit", "Mozza the cat (purring close mic.)", "CC0", "eval"),
    "189678": ("sangtao", "foot slipping in the bathtub", "CC0", "eval"),
    "196251": ("lolamadeus", "Kitten Meowing.wav", "CC0", "eval"),
    "196255": ("lolamadeus", "Snoring Cat.wav", "CC0", "eval"),
    "200333": ("jsbarrett", "Baby goat bleating", "CC0", "dev"),
    "200336": ("jsbarrett", "Cat trilling", "CC0", "dev"),
    "208031": ("Mewsel", "Chihuahua Whines", "CC0", "dev"),
    "208032": ("Mewsel", "Chihuahuas Fight/Growl", "CC0", "dev"),
    "215473": ("JoeNovice", "CardboardBoxes_03.wav", "CC0", "dev"),
    "215476": ("JoeNovice", "CardboardBoxes_05.wav", "CC0", "dev"),
    "216614": ("patrick1337", "dogdrinking.wav", "CC BY 3.0", "dev"),
    "220901": ("rhostik", "Dog Panting and Barking.mp3", "CC0", "dev"),
    "221496": ("AGFX", "Dog Retreiver fast panting play grunt 15.wav", "CC0", "dev"),
    "223743": ("soundatADM", "poppykitten_purring.aiff", "CC0", "dev"),
    "223978": ("roman_cgr", "Lion lament", "CC0", "eval"),
    "233127": ("JarredGibb", "Cow - Moo 4 - 96kHz.wav", "CC0", "dev"),
    "233171": ("JarredGibb", "Pig - Grunt 3 - 96kHz.wav", "CC0", "dev"),
    "233173": ("JarredGibb", "Pig - Grunt 5 (deep) - 96kHz.wav", "CC0", "dev"),
    "234237": ("ProductionNow", "Eating Juicy Meat.wav", "CC0", "eval"),
    "235514": ("ceberation", "Footsteps on leaves.wav", "CC BY 3.0", "eval"),
    "243567": ("sonictechtonic", "Airy Whoosh (Left to Right).wav", "CC BY 3.0", "eval"),
    "243574": ("noctaro", "dog steps around in water", "CC BY 3.0", "dev"),
    "244736": ("Reitanna", "egg crack5.wav", "CC0", "dev"),
    "244976": ("ani_music", "Wing Flap (Flag Flapping) 4a", "CC0", "eval"),
    "244977": ("ani_music", "Wing Flap (Flag Flapping) 3a", "CC0", "eval"),
    "244978": ("ani_music", "Wing Flap (Flag Flapping) 2a", "CC0", "eval"),
    "244979": ("ani_music", "Wing Flap (Flag Flapping) 1a", "CC0", "eval"),
    "249320": ("blukotek", "eating an apple.wav", "CC0", "eval"),
    "249911": ("hintringer", "footsteps in a water puddle", "CC0", "dev"),
    "250133": ("FngerSounds", "Egg cracking.wav", "CC0", "dev"),
    "252226": ("Reitanna", "long yawn.wav", "CC0", "dev"),
    "259499": ("Spring_Tide", "TWO_tones_Water_Drops_clean.wav", "CC0", "dev"),
    "260808": ("iccleste", "Dog walking on laminate.wav", "CC0", "eval"),
    "262308": ("steffcaffrey", "Cat Happy Purr/Twit3.wav", "CC0", "dev"),
    "264470": ("aglinder", "Footsteps Undergrowth 01", "CC0", "eval"),
    "270586": ("michorvath", "Small Dog Barking", "CC0", "dev"),
    "275388": ("metaepitome", "Horse Breathing.wav", "CC0", "dev"),
    "322449": ("GoodListener", "Horse Nicker 2.wav", "CC BY 3.0", "dev"),
    "331449": ("ralphwhitehead", "Dog Sniffing (Near Distance)", "CC0", "dev"),
    "333349": ("cabled_mess", "Splashing water bathroom", "CC0", "dev"),
    "333350": ("cabled_mess", "Splashing water bathroom", "CC0", "dev"),
    "333351": ("cabled_mess", "Splash bathroom", "CC0", "dev"),
    "334214": ("Sethroph", "Cardboard Box with Tape", "CC0", "dev"),
    "335760": ("j1987", "wet_rubber_footsteps.wav", "CC0", "dev"),
    "336615": ("Anthousai", "egg - shell crunch - wide - dried 04.wav", "CC0", "dev"),
    "336623": ("Anthousai", "shell crunch - wide 03.wav", "CC0", "dev"),
    "346692": ("Adam_N", "Body fall_04.wav", "CC0", "dev"),
    "346693": ("Adam_N", "Body fall_03.wav", "CC0", "dev"),
    "346695": ("Adam_N", "Body fall_01.wav", "CC0", "dev"),
    "347258": ("jeremywen", "tiger roards at zoo - edit.wav", "CC BY 3.0", "dev"),
    "349265": ("Adam_N", "Clatter wood_02.wav", "CC0", "dev"),
    "349268": ("Adam_N", "Clatter wood_07.wav", "CC0", "dev"),
    "349272": ("Adam_N", "Clatter wood_09.wav", "CC0", "dev"),
    "351876": ("apolloaiello", "Small dog.wav", "CC0", "dev"),
    "353107": ("ritaclare", "Sniffing Dog.wav", "CC0", "dev"),
    "353293": ("J.Zazvurek", "Scratching beard cheek with hand", "CC BY 3.0", "dev"),
    "361544": ("josepharaoh99", "Small Dog Barking", "CC0", "eval"),
    "363541": ("SkyRaeVoicing", "Clear Gasp of a little girl", "CC BY 3.0", "dev"),
    "364734": ("newagesoup", "handle-tear-cardboard-box.wav", "CC0", "dev"),
    "365517": ("Caitlin_100", "Pet squeak toy.mp3", "CC0", "dev"),
    "382258": ("GJOS", "Cracks & Crunches -of Celery.wav", "CC0", "eval"),
    "382649": ("bbrocer", "Splashes In A Bathtub.wav", "CC0", "dev"),
    "390583": ("jos1964", "pasostapete2.wav", "CC0", "dev"),
    "392307": ("dobroide", "20170507_horse.snort.wav", "CC BY 3.0", "dev"),
    "397236": ("black_trillium", "Horse Snort.wav", "CC0", "dev"),
    "398944": ("carroll27", "151920_carroll27_exhale_mono.aif", "CC0", "dev"),
    "399663": ("SoundsForHim", "Knock on door #1.MP3", "CC0", "dev"),
    "399664": ("SoundsForHim", "Knock on door #3.MP3", "CC0", "dev"),
    "401825": ("jochen1988", "CatPurr.wav", "CC0", "dev"),
    "405114": ("monte32", "WoodType_1_Footstep_Sneakers.wav", "CC0", "dev"),
    "406643": ("tlcolbe", "Blowing Out Candle_harsh.wav", "CC0", "dev"),
    "406645": ("tlcolbe", "Blowing Out Candle_bigger breath.wav", "CC0", "dev"),
    "406648": ("tlcolbe", "Blowing Out Candle_more airy.wav", "CC0", "dev"),
    "406665": ("tlcolbe", "Head dunk into bathtub_big water splash.wav", "CC0", "dev"),
    "406668": ("tlcolbe", "Head dunk into bathtub_medium water splash.wav", "CC0", "dev"),
    "415107": ("steffcaffrey", "catwhirr.wav", "CC0", "dev"),
    "416642": ("FunWithSound", "Baby Gibberish 22.wav", "CC0", "dev"),
    "416659": ("FunWithSound", "Baby Gibberish - Ooh.wav", "CC0", "dev"),
    "416667": ("FunWithSound", "Baby Gibberish 32 (Excited).wav", "CC0", "dev"),
    "418158": ("14FPanskaZummer_Jakub", "Cats sneezing.wav", "CC0", "dev"),
    "420061": ("14FPanskaPavlik_Filip", "sand paper.wav", "CC0", "dev"),
    "422419": ("BehanSean", "Jump end.wav", "CC0", "dev"),
    "429498": ("Cabelin_Brabo", "Quebrando um Ovo // Cracking an Egg (Studio)", "CC0", "eval"),
    "430675": ("juanj105", "46. Exhalaciones.wav", "CC0", "dev"),
    "whale_s001": ("Stimpert A, Peavey L, Friedlaender A, Nowacek D", "Humpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga", "CC BY 2.5",
        "https://commons.wikimedia.org/wiki/File%3AHumpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga",
        "https://upload.wikimedia.org/wikipedia/commons/1/12/Humpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga"),
}

VOICE, ACTION, SOFT = -12.5, -16.5, -22.5      # loudest 100 ms, K-weighted, dB


def c(sid, a, b, rate=1.0, **k):
    return dict(k, sid=sid, a=a, b=b, rate=rate)


def shake(n, step, rate):
    """A coat shaken dry: n short flaps of real cloth, one every step seconds, swelling then dying away."""
    return [c("24497%d" % (6 + k * 3 % 4), .02, .15, rate * (1.15 + .1 * (k % 2)), hp=110, g=-7 * abs(2 * k / (n - 1) - .7), at=k * step, fo=.07) for k in range(n)]


# name, level, [take, take ...] ; a take is one layer or a list of layers
SOUNDS = [
    # ------------------------------------------------------------------ puppy
    ("pup_bark", VOICE, [c("361544", .24, .8, 1.25, hp=150, nr=8, fo=.08), c("351876", 1.58, 2.2, 1.12, hp=150, nr=8, fo=.1), c("270586", 1.87, 2.5, 1.3, hp=150, nr=8, fo=.1), c("155309", .07, .86, 1.15, hp=150, fo=.1)]),
    ("pup_yip", VOICE, [c("208031", 3.08, 3.42, hp=250, nr=8, fo=.06), c("208031", 11.62, 12.02, 1.1, hp=250, nr=8, fo=.06)]),
    ("pup_whine", VOICE - 2, [c("121891", .78, 1.36, hp=250, nr=10, fo=.08), c("208031", 14.1, 15.45, hp=250, nr=10, fo=.1)]),
    ("pup_pant", VOICE - 5, [c("221496", 10.18, 11.72, hp=220, nr=10, fo=.08), c("221496", 14.6, 16.1, hp=220, nr=10, fo=.08)]),
    ("pup_yawn", VOICE - 2, [[c("220901", 10.36, 11.16, 1.1, hp=250, lp=6000, nr=14, fi=.05, fo=.15), c("398944", .3, 1.1, 1.15, hp=300, nr=10, g=-12, at=.5, fi=.08, fo=.25)]]),
    ("pup_growl", VOICE - 3, [c("208032", .17, 1.36, 1.1, hp=90, fo=.12)]),
    # ------------------------------------------------------------------ cat
    ("cat_meow", VOICE, [c("196251", .36, 1.06, hp=420, nr=12, fo=.05), c("196251", 1.46, 2.1, hp=420, nr=12, fo=.05),
                         c("196251", 4.74, 5.5, hp=380, nr=12, fo=.05), c("196251", 7.13, 7.74, hp=420, nr=12, fo=.05)]),
    ("cat_trill", VOICE - 1, [c("200336", 3.4, 4.2, 1.08, hp=280, nr=14, fo=.06), c("200336", 7.66, 8.42, 1.08, hp=280, nr=14, fo=.06)]),
    ("cat_purr", SOFT, [c("182854", 5.35, 8.75, hp=70, nr=8, loop=.35), c("223743", 5.0, 8.4, hp=90, nr=12, loop=.35)]),
    # ------------------------------------------------------------------ penguin
    ("pen_call", VOICE - 1, [c("33393", .49, 1.27, hp=180, nr=16, fi=.02, fo=.08), c("33395", 8.44, 9.32, hp=180, nr=16, fi=.02, fo=.08),
                             c("33393", .49, 1.27, .86, hp=160, nr=16, fi=.02, fo=.08)]),
    ("pen_chirp", VOICE - 2, [c("34592", .03, .52, hp=600, nr=8, fo=.12), c("34597", .24, .92, hp=600, nr=8, fo=.1)]),
    # ------------------------------------------------------------------ tiger cub
    ("tig_chuff", VOICE - 2, [[c("32043", 1.13, 1.88, hp=90, lp=3000, fo=.12), c("262308", 0, .8, .62, lp=1200, g=-12, at=.03, nr=12)],
                              [c("392307", .94, 1.5, hp=90, lp=3200, nr=10, fo=.1)],
                              [c("397236", 1.91, 2.38, .85, hp=90, lp=2800, nr=10, fo=.1)]]),
    ("tig_roar", VOICE, [c("223978", 6.98, 8.75, 1.35, hp=110, lp=7000, nr=8, swell=True, fo=.2), c("347258", 2.5, 3.85, 1.7, hp=170, nr=14, fo=.12)]),
    ("tig_moan", VOICE - 2, [c("97381", 4.25, 5.2, 1.3, hp=110, lp=4500, nr=14, fi=.03, fo=.15)]),
    ("tig_yawn", VOICE - 2, [[c("223978", 0, 1.08, 1.05, hp=130, nr=8, fi=.12, fo=.3), c("275388", 3.2, 3.85, .9, hp=350, lp=5000, g=-9, at=.45, fi=.12, fo=.25)]]),
    # ------------------------------------------------------------------ triceratops (calf, cow, camel, pig, horse)
    ("tri_voice", VOICE, [[c("57791", .98, 2.28, 1.3, hp=90, nr=8, fi=.03, fo=.12), c("233171", .22, 1.0, .9, hp=80, g=-10, at=.06, fo=.15)],
                          [c("233173", .74, 1.62, .86, hp=80, fo=.12), c("63618", 1.1, 2.3, 1.3, hp=90, g=-6, at=.04, fo=.2)],
                          [c("57181", .55, 1.75, 1.12, hp=90, nr=8, fo=.15)],
                          [c("233127", .7, 2.12, 1.45, hp=90, nr=8, fi=.03, fo=.12), c("397236", 1.93, 2.36, 1.05, hp=120, g=-10, at=.68, nr=10, fo=.1)]]),
    ("tri_happy", VOICE, [[c("57791", 1.05, 2.28, 1.65, hp=110, nr=8, fi=.02, fo=.12), c("233171", .22, .95, 1.35, hp=100, lp=5000, g=-8, at=.45, fi=.05, fo=.1)],
                          [c("322449", 1.72, 2.55, 1.2, hp=110, nr=8, fo=.1), c("63618", 1.1, 2.45, 1.75, hp=110, g=-7, at=.05, fo=.1)]]),
    ("tri_yawn", VOICE - 2, [[c("57181", 2.5, 3.62, .95, hp=90, nr=8, fi=.08, fo=.2), c("275388", 3.2, 3.85, .85, hp=300, lp=4500, g=-10, at=.5, fi=.1, fo=.25)]]),
    # ------------------------------------------------------------------ diplodocus (humpback whale, cow)
    ("dip_voice", VOICE, [c("whale_s001", 24.5, 26.2, 1.0, hp=230, nr=16, fi=.06, fo=.25), c("whale_s001", 42.4, 43.75, .77, hp=280, nr=18, fi=.03, fo=.25),
                          c("whale_s001", 44.0, 45.5, .85, hp=280, nr=18, fi=.03, fo=.25), c("63618", 17.25, 19.08, 1.08, hp=100, nr=8, fi=.08, fo=.25)]),
    ("dip_happy", VOICE, [c("whale_s001", 38.8, 39.95, 1.0, hp=330, nr=18, fo=.15), c("whale_s001", 40.15, 41.55, 1.2, hp=330, nr=18, fo=.12)]),
    ("dip_yawn", VOICE - 2, [[c("whale_s001", 12.65, 14.75, 1.2, hp=230, nr=18, fi=.15, fo=.4), c("275388", 3.2, 3.85, .75, hp=250, lp=3500, g=-10, at=.95, fi=.15, fo=.35)]]),
    # ------------------------------------------------------------------ baby dragon (grey parrot, kid goat, otter, ferret, kitten)
    ("dra_voice", VOICE, [[c("56552", 10.72, 11.48, .85, hp=200, nr=10, fo=.08), c("223978", 13.7, 14.45, hp=220, g=-14, nr=10, fo=.15)],
                          [c("56552", 6.665, 7.28, .8, hp=200, nr=10, fo=.08), c("223978", 10.5, 11.25, hp=220, g=-14, nr=10, fo=.15)],
                          [c("200333", 4.76, 5.52, .85, hp=200, nr=10, fo=.1)],
                          [c("56552", .13, .62, .72, hp=250, nr=12, fo=.1)]]),
    ("dra_happy", VOICE, [c("200333", 1.33, 2.12, 1.2, hp=300, nr=12, fo=.08), [c("415107", .1, .8, 1.25, hp=250, nr=8, fi=.02, fo=.1), c("56552", 4.06, 4.34, 1.0, hp=250, nr=10, g=-3, at=.56, fo=.06)]]),
    ("dra_puff", ACTION, [[c("430675", .07, .62, 1.1, hp=200, nr=10, fo=.2), c("406645", 2.77, 3.12, 1.1, hp=250, lp=6000, g=-6, nr=12, at=.1, fo=.15)],
                          [c("418158", 2.38, 2.88, 1.0, hp=200, nr=12, fo=.08), c("406643", 1.13, 1.45, hp=250, g=-7, at=.12, nr=12, fo=.15)],
                          [c("398944", .24, 1.15, 1.3, hp=220, nr=10, fi=.02, fo=.25), c("406648", 2.21, 2.55, .9, hp=200, lp=5000, g=-5, at=.02, nr=12, fo=.15)]]),
    ("dra_flap", ACTION, [c("244977", 0, .3, hp=80, fo=.08), c("244978", 0, .32, hp=80, fo=.08), c("244979", .02, .36, hp=80, fo=.08), c("244976", 0, .32, hp=80, fo=.08)]),
    ("dra_yawn", VOICE - 2, [[c("252226", .03, 2.05, 1.5, hp=250, lp=7000, fi=.05, fo=.25), c("398944", .3, 1.1, .9, hp=300, nr=10, g=-11, at=.7, fi=.08, fo=.25)]]),
    # ------------------------------------------------------------------ banana
    ("ban_giggle", VOICE, [c("179671", .05, 1.0, 1.1, hp=300, nr=12, fo=.06), c("179671", 6.18, 6.95, 1.1, hp=300, nr=12, fo=.06), c("179671", 8.48, 9.48, 1.1, hp=300, nr=12, fo=.06)]),
    ("ban_oh", VOICE, [c("416659", .07, .52, 1.0, hp=200, nr=8, fo=.06), c("363541", .06, .58, 1.12, hp=200, nr=8, fo=.06)]),
    ("ban_hey", VOICE, [c("416642", 4.5, 5.24, 1.0, hp=200, nr=10, fo=.06), c("416667", .92, 1.74, 1.05, hp=230, nr=8, fo=.08)]),
    ("ban_squeak", ACTION, [c("365517", 1.72, 2.13, hp=200, nr=8, fo=.04), c("365517", .3, .63, 1.12, hp=200, nr=8, fo=.04), c("365517", 3.32, 3.7, .9, hp=350, nr=8, fo=.04)]),
    ("ban_hum", VOICE - 4, [c("60155", 1.97, 2.92, hp=230, lp=5000, nr=16, fi=.04, fo=.1), c("60155", 3.3, 4.45, hp=230, lp=5000, nr=16, fi=.04, fo=.1)]),
    # ------------------------------------------------------------------ steps
    ("all_steppaw", SOFT, [[c("260808", a, a + .13, hp=150, fo=.05), c(k, t, t + .12, hp=70, lp=900, g=-7, fo=.07)]
                           for a, k, t in ((.40, "346695", .59), (1.66, "148796", .62), (5.61, "346693", .84), (5.90, "148796", 2.42), (6.59, "133282", .07))]),
    ("all_stepbig", SOFT, [[c("140219", a, a + .24, .8, hp=65, nr=8, fo=.1), c("346695", .59, .85, .8, hp=60, lp=700, g=-4, fo=.12)] for a in (.95, 1.67, 2.29, 9.26, 9.64)]),
    ("all_stepwet", SOFT, [[c("335760", a, b, hp=80, fo=.05), c("249911", w, w + .16, hp=1200, nr=8, g=-7, at=.028, fo=.09)]
                           for a, b, w in ((.12, .3, 1.38), (1.42, 1.62, 3.85), (2.78, 2.95, 5.22), (3.5, 3.68, 6.52))]),
    ("all_stepshoe", SOFT, [c("405114", a, a + .22, 1.08, hp=80, fo=.1) for a in (.05, .98, 2.36, 3.48)]),
    # ------------------------------------------------------------------ meals
    ("all_crunch", ACTION, [c("181922", 9.93, 10.4, hp=100, fo=.05), c("181922", 1.9, 2.56, hp=100, fo=.05), c("181922", 8.82, 9.26, hp=100, fo=.05), c("181922", 3.1, 3.52, hp=100, fo=.05)]),
    ("all_chewmeat", ACTION, [c("234237", 2.3, 3.15, hp=130, lp=7000, fi=.01, fo=.1), c("234237", 13.35, 14.15, hp=130, lp=7000, fi=.01, fo=.1), c("249320", 10.8, 11.65, hp=130, lp=7000, nr=8, fi=.01, fo=.1)]),
    ("all_chewleaf", ACTION, [c("382258", 12.94, 13.42, hp=130, fo=.05), c("135462", .95, 1.8, hp=130, fo=.1), c("382258", 9.8, 10.35, hp=130, fo=.05), c("382258", 15.17, 15.75, hp=130, fo=.05)]),
    ("all_lap", ACTION, [c("216614", .45, 1.6, hp=180, nr=8, fo=.06), c("115534", 3.23, 4.32, hp=180, nr=8, fo=.06)]),
    # ------------------------------------------------------------------ bath
    ("all_splash", ACTION, [c("333351", 0, .66, hp=100, fo=.1), c("406668", .58, 1.2, hp=100, fo=.2), c("333350", 5.1, 5.78, hp=130, nr=8, fo=.1), c("333349", .8, 1.42, hp=120, nr=8, fo=.15)]),
    ("all_splashbig", ACTION, [c("382649", 7.73, 8.92, hp=80, nr=6, fo=.25), [c("406665", .54, 1.35, .92, hp=70, fo=.25), c("382649", 4.1, 5.15, hp=100, g=-4, at=.03, nr=6, fo=.25)]]),
    ("all_drip", ACTION - 2, [c("259499", .02, .29, hp=300, nr=16, fo=.1), c("259499", 1.55, 1.75, hp=300, nr=16, fo=.08)]),
    ("all_shakewater", ACTION, [c("181355", 3.84, 4.9, hp=600, nr=12, fi=.03, fo=.25), c("243574", 11.5, 12.75, hp=200, nr=8, fi=.03, fo=.25)]),
    ("all_foam", ACTION, [c("178021", 9.27, 10.15, hp=150, fi=.03, fo=.1), c("178021", 20.75, 21.9, hp=150, fi=.03, fo=.1)]),
    # ------------------------------------------------------------------ fur and leaves
    ("all_leaves", ACTION, [c("62591", 14.2, 14.95, hp=200, nr=6, fo=.3), c("235514", 3.7, 4.4, hp=200, nr=6, fo=.12), c("264470", .12, .68, hp=200, nr=8, fo=.15),
                            c("62591", 16.55, 17.35, hp=200, nr=6, fo=.35), c("235514", 4.48, 5.2, hp=250, nr=6, fo=.15)]),
    ("all_scratch", ACTION - 2, [c("420061", 9.95, 10.72, hp=300, lp=5000, fo=.05), c("420061", 10.72, 11.42, hp=300, lp=5000, fo=.05), c("420061", 9.2, 9.96, 1.2, hp=400, lp=5000, fo=.05)]),
    ("all_shakefur", ACTION, [shake(8, .074, 1.0), shake(10, .068, 1.18), shake(9, .08, .88)]),
    ("all_stroke", SOFT, [c("353293", a, a + .44, .85, hp=260, lp=5200, nr=6, fi=.012, fo=.12) for a in (5.62, 8.95, 12.78, 14.32)]),
    ("all_brush", SOFT + 3, [c("353293", 9.93, 10.42, hp=350, nr=10, fi=.012, fo=.12), c("353293", 13.14, 13.6, hp=350, nr=10, fi=.012, fo=.12)]),
    # ------------------------------------------------------------------ toys and moves
    ("all_bounce", ACTION, [c("88499", a, a + .32, 1.12, hp=70, nr=8, fo=.08) for a in (10.78, 14.89, 16.05, 17.32)]),
    ("all_pebble", ACTION - 2, [c("177138", 1.57, 2.1, .85, hp=180, fo=.12), c("177138", 4.69, 5.22, .85, hp=180, fo=.12), c("177138", 8.12, 8.52, .85, hp=180, fo=.12)]),
    ("all_yarn", SOFT, [[c("390583", .13, .42, hp=80, lp=1800, fo=.12), c("14186", 1.9, 2.3, 1.1, hp=300, lp=4000, g=-8, fo=.12)],
                        [c("346695", .58, .85, 1.1, hp=80, lp=1800, fo=.12), c("14186", 3.75, 4.2, 1.1, hp=300, lp=4000, g=-7, fo=.12)]]),
    ("all_throw", ACTION - 2, [c("243567", .42, .70, .6, hp=90, fo=.05), c("243567", 4.05, 4.36, .7, hp=90, fo=.06), c("243567", 5.42, 5.80, .85, hp=90, fo=.06)]),
    ("all_slide", ACTION, [c("189678", .1, 1.62, 1.25, hp=130, nr=10, fi=.03, fo=.3), c("14186", 3.6, 4.78, hp=150, lp=6000, fi=.03, fo=.4)]),
    ("all_thump", ACTION, [c("133282", .07, .6, hp=65, fo=.15), c("346692", .465, .9, hp=65, fo=.15), c("422419", .13, .62, hp=65, fo=.15)]),
    ("all_hop", ACTION - 3, [c("148796", 3.55, 3.95, hp=80, nr=8, fo=.12), c("148796", 4.56, 5.0, hp=80, nr=8, fo=.12), c("148796", 6.05, 6.48, hp=80, nr=8, fo=.12)]),
    # ------------------------------------------------------------------ egg, box, crate
    ("all_eggknock", ACTION, [c("429498", .12, .3, hp=120, nr=10, fo=.08), c("429498", .5, .68, hp=120, nr=10, fo=.08), c("336623", 1.11, 1.29, hp=120, nr=8, fo=.08)]),
    ("all_eggcrack", ACTION, [c("250133", 1.0, 1.64, hp=110, nr=10, fo=.08), c("244736", .1, .72, hp=300, fo=.08),
                              [c("429498", 2.42, 2.75, hp=120, nr=10, fo=.1), c("336615", .03, .72, hp=120, g=-4, at=.08, fo=.1)]]),
    ("all_boxknock", ACTION, [c("215473", .03, .6, hp=70, nr=8, fo=.15), c("215473", .92, 1.45, hp=70, nr=8, fo=.15), c("215473", 4.52, 5.1, hp=70, nr=8, fo=.15)]),
    ("all_boxopen", ACTION, [c("334214", 1.6, 2.78, hp=90, nr=6, fi=.01, fo=.2), c("334214", 3.39, 4.59, hp=90, nr=6, fi=.01, fo=.2)]),
    ("all_boxrustle", ACTION - 2, [c("215476", 3.0, 3.72, hp=90, nr=6, fo=.1), c("364734", .9, 2.12, hp=90, fo=.15), c("364734", .03, .74, hp=90, fo=.12)]),
    ("all_crateknock", ACTION, [c("399663", .8, 1.4, 1.08, hp=80, fo=.12), c("399663", 1.4, 2.05, 1.08, hp=80, fo=.15), c("399664", 2.31, 2.95, 1.08, hp=80, fo=.12)]),
    ("all_crateopen", ACTION, [c("349268", .29, 1.1, hp=80, fo=.2), [c("349265", .35, 1.05, hp=80, fo=.2), c("349272", .32, 1.0, 1.06, hp=90, g=-5, at=.34, fo=.2)]]),
    # ------------------------------------------------------------------ rest
    ("all_snore", SOFT, [[c("398944", .2, 1.5, .95, hp=110, lp=4000, nr=8, fi=.15, fo=.35), c("401825", 7.75, 8.55, .8, hp=80, lp=1500, g=-6, at=.1, nr=8, fi=.2, fo=.35)], c("196255", 7.6, 8.72, .92, hp=110, nr=6, fi=.012, fo=.15)]),
    ("all_sniff", ACTION - 3, [c("331449", .23, .72, hp=300, nr=12, fo=.04), c("331449", 1.99, 2.55, hp=200, nr=10, fo=.05), c("126037", .84, 1.42, hp=250, nr=12, fo=.04), c("353107", 1.53, 2.08, hp=160, nr=6, fo=.05)]),
    ("all_sparkle", SOFT, ["sparkle:1", "sparkle:2"]),
]


# ----------------------------------------------------------------------------- sources
_mem = {}


def fetch(sid):
    """Path of a source, downloaded once into sources/<id>/."""
    src = SOURCES[sid]
    url = src[4] if len(src) == 5 else FSD50K % (src[3], sid)
    dst = WORK / "sources" / sid / (sid + url[url.rindex("."):])
    if not dst.exists():
        dst.parent.mkdir(parents=True, exist_ok=True)
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
        dst.write_bytes(urllib.request.urlopen(req, timeout=90).read())
        time.sleep(.5)
    return dst


def load(sid):
    if sid not in _mem:
        x, sr = sf.read(str(fetch(sid)), always_2d=True)
        m = x.mean(axis=1)
        best = x[:, np.argmax((x ** 2).sum(axis=0))]
        if (m ** 2).sum() < .5 * (best ** 2).sum():      # channels out of phase: keep the louder one
            m = best
        if sr != SR:
            m = signal.resample_poly(m, SR, sr)
        _mem[sid] = m - m.mean()
    return _mem[sid]


# ----------------------------------------------------------------------------- measures
def kweight(x):
    x = signal.lfilter([1.53512485958697, -2.69169618940638, 1.19839281085285], [1, -1.69065929318241, .73248077421585], x)
    return signal.lfilter([1, -2, 1], [1, -1.99004745483398, .99007225036621], x)


def level(x, w=.1):
    """Loudest K-weighted RMS over w seconds, in dB."""
    n = int(w * SR)
    s = np.cumsum(np.pad(kweight(x), n) ** 2)
    return 10 * np.log10((s[n:] - s[:-n]).max() / n + 1e-12)


def true_peak(x):
    return 20 * np.log10(np.abs(signal.resample_poly(x, 4, 1)).max() + 1e-9)


def envelope(x, ms):
    n = max(1, int(ms * SR / 1000))
    return np.sqrt(uniform_filter1d(x * x, n) + 1e-14)


# ----------------------------------------------------------------------------- treatments
def highpass(x, hz):
    return signal.sosfiltfilt(signal.butter(3, hz, "high", fs=SR, output="sos"), x)


def lowpass(x, hz):
    return signal.sosfiltfilt(signal.butter(2, hz, "low", fs=SR, output="sos"), x)


_noise = {}
NF, HOP = 1024, 256


def noise_profile(sid):
    """Mean spectrum of the quiet moments of a source (digital silence left out)."""
    if sid not in _noise:
        mag = np.abs(signal.stft(load(sid), SR, nperseg=NF, noverlap=NF - HOP)[2])
        e = 10 * np.log10((mag ** 2).sum(axis=0) + 1e-14)
        ok = e > e.max() - 85
        quiet = ok & (e <= np.percentile(e[ok], 12))
        _noise[sid] = np.sqrt((mag[:, quiet] ** 2).mean(axis=1))[:, None]
    return _noise[sid]


def denoise(x, sid, db):
    """Gentle spectral reduction, at most db, smoothed in time and frequency (no musical noise)."""
    z = signal.stft(x, SR, nperseg=NF, noverlap=NF - HOP)[2]
    snr = uniform_filter1d(uniform_filter1d(np.abs(z) ** 2, 5, axis=1), 3, axis=0) / (noise_profile(sid) ** 2 + 1e-14)
    g = np.maximum(1 - 2.5 / np.maximum(snr, 1e-6), 0) ** .5
    g = np.maximum(g, 10 ** (-db / 20))
    y = signal.istft(z * g, SR, nperseg=NF, noverlap=NF - HOP)[1]
    return np.pad(y, (0, max(0, len(x) - len(y))))[:len(x)]


def fade(x, fi, fo):
    x = x.copy()
    a, b = min(len(x) // 2, max(1, int(fi * SR))), min(len(x) // 2, max(1, int(fo * SR)))
    x[:a] *= np.sin(np.linspace(0, np.pi / 2, a)) ** 2
    x[-b:] *= np.cos(np.linspace(0, np.pi / 2, b)) ** 2
    return x


def layer(c):
    """One cut of one source, filtered, resampled, at the reference level plus its own gain."""
    x, rate, pad = load(c["sid"]), c["rate"], int(.25 * SR)
    i, j = int(c["a"] * SR), min(int(c["b"] * SR), len(x))
    y = np.pad(x, (pad, pad))[i:j + 2 * pad]
    if c.get("nr"):
        y = denoise(y, c["sid"], c["nr"])
    if c.get("hp"):
        y = highpass(y, c["hp"])
    if c.get("lp"):
        y = lowpass(y, c["lp"])
    for f in c.get("notch", ()):                        # a steady whistle of the recorder
        y = signal.filtfilt(*signal.iirnotch(f, 18, SR), y)
    y = y[pad:-pad]
    if rate != 1:
        y = signal.resample_poly(y, 100, int(round(rate * 100)))
    if c.get("loop"):                                   # seamless loop: the tail is faded into the head
        n = int(c["loop"] * SR)
        t = np.linspace(0, np.pi / 2, n)
        y = np.concatenate([y[-n:] * np.cos(t) + y[:n] * np.sin(t), y[n:-n]])
        y = np.roll(y, -int(np.argmin(envelope(y, 6))))  # starts between two pulses of the purr
    else:
        y = fade(y, c.get("fi", .003), c.get("fo", .03))
    if c.get("swell"):                                  # a small effort growing, then falling
        y = y * np.interp(np.linspace(0, 1, len(y)), [0, .12, .55, 1], [.35, .7, 1, .6])
    return y * 10 ** ((c.get("g", 0) - 20 - level(y)) / 20)


def sparkle(n):
    """The only synthetic sound: a pinch of tiny soft bells falling around the dragon's puff."""
    rng = np.random.default_rng(40 + n)
    out = np.zeros(int(.95 * SR))
    notes = [2093, 2637, 3136, 3951, 4186, 5274] if n == 1 else [2349, 2960, 3520, 4699, 5588, 3951]
    for k, f in enumerate(notes if n == 1 else notes[::-1]):
        t = np.arange(int(.5 * SR)) / SR
        f *= 1 + rng.uniform(-.004, .004)
        b = np.sin(2 * np.pi * f * t) * np.exp(-t / .11) + .3 * np.sin(2 * np.pi * f * 2.01 * t) * np.exp(-t / .045)
        b *= np.minimum(1, t / .004) * rng.uniform(.5, 1)
        i = int((.004 if k == 0 else .068 * k + rng.uniform(-.015, .015)) * SR)
        m = min(len(b), len(out) - i)
        out[i:i + m] += b[:m]
    air = signal.sosfilt(signal.butter(2, [5000, 10000], "band", fs=SR, output="sos"), rng.standard_normal(len(out)))
    return fade(out + .05 * air * np.exp(-np.arange(len(out)) / SR / .2), .002, .25)


def limiter(x, ceiling):
    """Look-ahead limiter on the oversampled peak."""
    n = int(.003 * SR)
    p = np.abs(signal.resample_poly(x, 4, 1))[:4 * len(x)].reshape(-1, 4).max(axis=1)
    g = np.minimum(1, 10 ** (ceiling / 20) / np.maximum(maximum_filter1d(p, 2 * n + 1), 1e-9))
    return x * uniform_filter1d(g, n)


def master(take, target, ceiling=-2.2):
    if isinstance(take, str):
        y, loop = sparkle(int(take.split(":")[1])), False
    else:
        layers = take if isinstance(take, list) else [take]
        loop, parts = any(c.get("loop") for c in layers), [(int(c.get("at", 0) * SR), layer(c)) for c in layers]
        y = np.zeros(max(i + len(p) for i, p in parts))
        for i, p in parts:
            y[i:i + len(p)] += p
    if not loop:
        y = highpass(np.pad(y, (0, 200)), 62)
        e = envelope(y, 3)
        on = np.flatnonzero(e > e.max() * 10 ** (-22 / 20))
        end = np.flatnonzero(e > e.max() * 10 ** (-54 / 20))[-1]
        y = fade(y[max(0, on[0] - int(.008 * SR)):end + int(.01 * SR)], .006, .02)
    else:
        y = fade(y, .002, .002)
    # short knocks are not crushed to reach the loudness of long sounds: the limiter never takes more than 7 dB
    gain = min(target - level(y), ceiling + 7 - true_peak(y))
    return limiter(y * 10 ** (gain / 20), ceiling)


def encode(y, dst, *opts):
    with tempfile.TemporaryDirectory() as d:
        w = Path(d) / "a.wav"
        sf.write(str(w), y, SR, subtype="FLOAT")
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(w), "-map_metadata", "-1", "-ac", "1", "-ar", str(SR), *opts, str(dst)], check=True)


def make(name, target, takes):
    for n, take in enumerate(takes, 1):
        dst = WORK / "ogg" / ("sfx_fr_%s_%d.ogg" % (name, n))
        for ceiling in (-2.2, -2.9, -3.6):              # Vorbis can move the peaks: checked on the decoded file
            encode(master(take, target, ceiling), dst, "-c:a", "libvorbis", "-q:a", "4", "-fflags", "+bitexact", "-flags:a", "+bitexact")
            y = sf.read(str(dst))[0]
            if true_peak(y) <= -1.55:
                break
        print("%-28s %5.2f s  level %6.1f  peak %5.1f" % (dst.name, len(y) / SR, level(y), true_peak(y)), flush=True)


# ----------------------------------------------------------------------------- documents
GROUPS = ["pup", "cat", "pen", "tig", "tri", "dip", "dra", "ban", "all"]


def reels():
    """One mp3 per animal (0.45 s between two sounds) with the time code of every sound."""
    for g in GROUPS:
        parts, lines, t = [], [], 0.0
        for name, _, takes in SOUNDS:
            if not name.startswith(g + "_"):
                continue
            for n in range(1, len(takes) + 1):
                f = "sfx_fr_%s_%d.ogg" % (name, n)
                y = sf.read(str(WORK / "ogg" / f))[0]
                lines.append("%02d:%05.2f  %s" % (int(t // 60), t % 60, f))
                parts += [y, np.zeros(int(.45 * SR))]
                t += len(y) / SR + int(.45 * SR) / SR
        out = "shared" if g == "all" else g
        encode(np.concatenate(parts), WORK / "listen" / (out + ".mp3"), "-c:a", "libmp3lame", "-q:a", "2")
        (WORK / "listen" / (out + ".txt")).write_text("\n".join(lines) + "\n", encoding="utf-8")


def cuts(take):
    return [] if isinstance(take, str) else take if isinstance(take, list) else [take]


def describe(c):
    s = "%.2f-%.2f s" % (c["a"], c["b"])
    if c["rate"] != 1:
        s += ", speed x%g" % c["rate"]
    if c.get("hp"):
        s += ", high-pass %d Hz" % c["hp"]
    if c.get("lp"):
        s += ", low-pass %d Hz" % c["lp"]
    if c.get("nr"):
        s += ", noise reduction %d dB" % c["nr"]
    return s + (", seamless loop" if c.get("loop") else "")


def documents():
    esc = lambda s: s.replace("|", "\\|")
    page = lambda i: "https://freesound.org/s/%s/" % i if i.isdigit() else SOURCES[i][3]
    out = ["# Sources of the friend sounds", "", "All files: mono 44.1 kHz Vorbis, trimmed, faded, high-passed, brought to one level per family.", "",
           "| File | Source | Author | Licence | What was done |", "|---|---|---|---|---|"]
    used = {}
    for name, _, takes in SOUNDS:
        for n, take in enumerate(takes, 1):
            f = "sfx_fr_%s_%d.ogg" % (name, n)
            if not cuts(take):
                out.append("| `%s` | original synthesis (this script) | — | repository licence | tiny bells |" % f)
            for c in cuts(take):
                author, title, lic = SOURCES[c["sid"]][:3]
                out.append("| `%s` | [%s](%s) | %s | %s | %s |" % (f, esc(title), page(c["sid"]), esc(author), lic, describe(c)))
                used.setdefault(c["sid"], {}).setdefault(name, []).append(n)
    (WORK / "sources.md").write_text("\n".join(out) + "\n", encoding="utf-8")
    nb = {name: len(t) for name, _, t in SOUNDS}
    out = ["## Friend at home sounds (FSD50K, CC0)", "", "<!-- app: group=sounds section=SECTION dir=raw changes=layered license=CC0 -->", "",
           "Cut, cleaned and layered by `scripts/make_friend_sounds.py` (sound names without the `sfx_` prefix and the take number).",
           "The recordings come from the FSD50K dataset (Fonseca et al.), which names each one by its Freesound id.", "",
           "| Freesound | Author | Title | Used for |", "|---|---|---|---|"]
    order = sorted(used, key=lambda s: (not s.isdigit(), int(s) if s.isdigit() else 0))
    for s in order:
        author, title, lic = SOURCES[s][:3]
        if lic == "CC0":
            out.append("| [%s](https://freesound.org/s/%s/) | %s | %s | %s |" % (s, s, esc(author), esc(title), ", ".join("`fr_%s`" % n for n in used[s])))
    out += ["", "## Friend at home sounds (CC BY and original)", "", "<!-- app: group=sounds section=SECTION dir=raw changes=layered -->", "",
            "Cut, cleaned and layered by the same script.", "", "| Local file | Source | Author | License |", "|---|---|---|---|"]
    for s in order:
        author, title, lic = SOURCES[s][:3]
        if lic != "CC0":
            files = ["`sfx_fr_%s_%s.ogg`" % (n, "*" if len(k) == nb[n] else str(i)) for n, k in used[s].items() for i in (sorted(set(k)) if len(k) != nb[n] else [0])]
            out += ["| %s | [%s](%s) | %s | %s |" % (f, esc(title), page(s), esc(author), lic) for f in files]
    out.append("| `sfx_fr_all_sparkle_*.ogg` | original synthesis, `scripts/make_friend_sounds.py` | — | repository licence |")
    (WORK / "credits.md").write_text("\n".join(out).replace("section=SECTION", "section=" + CREDIT_SECTION) + "\n", encoding="utf-8")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", default="")
    ap.add_argument("--no-docs", action="store_true")
    a = ap.parse_args()
    for d in ("sources", "ogg", "listen"):
        (WORK / d).mkdir(parents=True, exist_ok=True)
    for name, target, takes in SOUNDS:
        if name.startswith(a.only):
            make(name, target, takes)
    if not a.no_docs:
        reels()
        documents()


if __name__ == "__main__":
    main()
