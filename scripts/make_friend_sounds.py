# -*- coding: utf-8 -*-
"""
The animal friend at home: every sound of the game, cut from real recordings (Freesound and Wikimedia Commons,
CC0 or CC BY; the only synthesis is the dragon's tiny sparkle).

    python scripts/make_friend_sounds.py                  -> every ogg, the listening reels, sources.md and credits.md
    python scripts/make_friend_sounds.py --only pup_bark  -> only the sounds whose name starts that way
    python scripts/make_friend_sounds.py --no-docs        -> ogg files only

Work folder (git-ignored): .tmp/sons_amis  (src/ downloads, ogg/ results, listen/ mp3 reels with their time codes).
A missing source is downloaded again from the address given in SOURCES. For Freesound sounds this is the public
high-quality preview linked on the page of the sound; the licence was read on that page (see SOURCES).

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
import urllib.error
import urllib.request
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy import signal
from scipy.ndimage import maximum_filter1d, uniform_filter1d

SR = 44100
WORK = Path(__file__).resolve().parent.parent / ".tmp" / "sons_amis"
CREDIT_SECTION = "brain"      # an existing section of the credits page of the app

# id -> (author, title, licence, page, address of the audio)
SOURCES = {
    "32043": ("ERH", "horse snort 2.wav", "CC BY 4.0",
        "https://freesound.org/people/ERH/sounds/32043/",
        "https://cdn.freesound.org/previews/32/32043_215874-hq.ogg"),
    "56552": ("ERH", "fr0608bg Grey Parrot 2.wav", "CC BY 4.0",
        "https://freesound.org/people/ERH/sounds/56552/",
        "https://cdn.freesound.org/previews/56/56552_215874-hq.ogg"),
    "57181": ("Erdie", "camel.flac", "CC BY 4.0",
        "https://freesound.org/people/Erdie/sounds/57181/",
        "https://cdn.freesound.org/previews/57/57181_118241-hq.ogg"),
    "57278": ("_earthbound_", "RAH_Flapping_Fabric_1.flac", "CC0",
        "https://freesound.org/people/_earthbound_/sounds/57278/",
        "https://cdn.freesound.org/previews/57/57278_271153-hq.ogg"),
    "63618": ("Benboncan", "Cow Close.wav", "CC BY 4.0",
        "https://freesound.org/people/Benboncan/sounds/63618/",
        "https://cdn.freesound.org/previews/63/63618_634166-hq.ogg"),
    "69422": ("Benboncan", "Calf And Cow.wav", "CC BY 4.0",
        "https://freesound.org/people/Benboncan/sounds/69422/",
        "https://cdn.freesound.org/previews/69/69422_634166-hq.ogg"),
    "115534": ("Puniho", "Dog Drinking Water.wav", "CC BY 3.0",
        "https://freesound.org/people/Puniho/sounds/115534/",
        "https://cdn.freesound.org/previews/115/115534_1956076-hq.ogg"),
    "119883": ("cmusounddesign", "BC dropping egg shells.wav", "CC BY 4.0",
        "https://freesound.org/people/cmusounddesign/sounds/119883/",
        "https://cdn.freesound.org/previews/119/119883_1059930-hq.ogg"),
    "126037": ("mhtaylor67", "Dog Huffing", "CC0",
        "https://freesound.org/people/mhtaylor67/sounds/126037/",
        "https://cdn.freesound.org/previews/126/126037_2258946-hq.ogg"),
    "135462": ("JoelAudio", "LETTUCE_SNAP_CRUNCH_LONG_002.wav", "CC BY 4.0",
        "https://freesound.org/people/JoelAudio/sounds/135462/",
        "https://cdn.freesound.org/previews/135/135462_1206321-hq.ogg"),
    "155115": ("J.Zazvurek", "Ferret", "CC BY 4.0",
        "https://freesound.org/people/J.Zazvurek/sounds/155115/",
        "https://cdn.freesound.org/previews/155/155115_199526-hq.ogg"),
    "178021": ("LampEight", "Soapy Hands", "CC0",
        "https://freesound.org/people/LampEight/sounds/178021/",
        "https://cdn.freesound.org/previews/178/178021_706234-hq.ogg"),
    "179671": ("AlucardsBride", "girly giggle.mp3", "CC0",
        "https://freesound.org/people/AlucardsBride/sounds/179671/",
        "https://cdn.freesound.org/previews/179/179671_3223507-hq.ogg"),
    "181922": ("CapsLok", "Crunchy Bites.wav", "CC0",
        "https://freesound.org/people/CapsLok/sounds/181922/",
        "https://cdn.freesound.org/previews/181/181922_850742-hq.ogg"),
    "182854": ("pitchtwit", "Mozza the cat (purring close mic.)", "CC0",
        "https://freesound.org/people/pitchtwit/sounds/182854/",
        "https://cdn.freesound.org/previews/182/182854_2128625-hq.ogg"),
    "189677": ("sangtao", "hair brush", "CC0",
        "https://freesound.org/people/sangtao/sounds/189677/",
        "https://cdn.freesound.org/previews/189/189677_3491884-hq.ogg"),
    "196251": ("lolamadeus", "Kitten Meowing.wav", "CC0",
        "https://freesound.org/people/lolamadeus/sounds/196251/",
        "https://cdn.freesound.org/previews/196/196251_544580-hq.ogg"),
    "196255": ("lolamadeus", "Snoring Cat.wav", "CC0",
        "https://freesound.org/people/lolamadeus/sounds/196255/",
        "https://cdn.freesound.org/previews/196/196255_544580-hq.ogg"),
    "200333": ("jsbarrett", "Baby goat bleating", "CC0",
        "https://freesound.org/people/jsbarrett/sounds/200333/",
        "https://cdn.freesound.org/previews/200/200333_3159560-hq.ogg"),
    "200336": ("jsbarrett", "Cat trilling", "CC0",
        "https://freesound.org/people/jsbarrett/sounds/200336/",
        "https://cdn.freesound.org/previews/200/200336_3159560-hq.ogg"),
    "208030": ("Mewsel", "Chihuahua Barks", "CC0",
        "https://freesound.org/people/Mewsel/sounds/208030/",
        "https://cdn.freesound.org/previews/208/208030_2027013-hq.ogg"),
    "208032": ("Mewsel", "Chihuahuas Fight/Growl", "CC0",
        "https://freesound.org/people/Mewsel/sounds/208032/",
        "https://cdn.freesound.org/previews/208/208032_2027013-hq.ogg"),
    "210278": ("Soundscape_Leuphana", "20131210_Shoe sliding on timber floor_ZoomH2nXY.wav", "CC0",
        "https://freesound.org/people/Soundscape_Leuphana/sounds/210278/",
        "https://cdn.freesound.org/previews/210/210278_3844637-hq.ogg"),
    "216614": ("patrick1337", "dogdrinking.wav", "CC BY 3.0",
        "https://freesound.org/people/patrick1337/sounds/216614/",
        "https://cdn.freesound.org/previews/216/216614_4033238-hq.ogg"),
    "221496": ("AGFX", "Dog Retreiver fast panting play grunt 15.wav", "CC0",
        "https://freesound.org/people/AGFX/sounds/221496/",
        "https://cdn.freesound.org/previews/221/221496_50975-hq.ogg"),
    "221761": ("Motion_S", "Otters Squeaking.wav", "CC BY 4.0",
        "https://freesound.org/people/Motion_S/sounds/221761/",
        "https://cdn.freesound.org/previews/221/221761_3299593-hq.ogg"),
    "223743": ("PerMagnusLindborg", "poppykitten_purring.aiff", "CC0",
        "https://freesound.org/people/PerMagnusLindborg/sounds/223743/",
        "https://cdn.freesound.org/previews/223/223743_4157407-hq.ogg"),
    "233171": ("JarredGibb", "Pig - Grunt 3 - 96kHz.wav", "CC0",
        "https://freesound.org/people/JarredGibb/sounds/233171/",
        "https://cdn.freesound.org/previews/233/233171_4056007-hq.ogg"),
    "233173": ("JarredGibb", "Pig - Grunt 5 (deep) - 96kHz.wav", "CC0",
        "https://freesound.org/people/JarredGibb/sounds/233173/",
        "https://cdn.freesound.org/previews/233/233173_4056007-hq.ogg"),
    "234237": ("ProductionNow", "Eating Juicy Meat.wav", "CC0",
        "https://freesound.org/people/ProductionNow/sounds/234237/",
        "https://cdn.freesound.org/previews/234/234237_3646900-hq.ogg"),
    "243567": ("sonictechtonic", "Airy Whoosh (Left to Right).wav", "CC BY 3.0",
        "https://freesound.org/people/sonictechtonic/sounds/243567/",
        "https://cdn.freesound.org/previews/243/243567_4382307-hq.ogg"),
    "244736": ("Reitanna", "egg crack5.wav", "CC0",
        "https://freesound.org/people/Reitanna/sounds/244736/",
        "https://cdn.freesound.org/previews/244/244736_950925-hq.ogg"),
    "244976": ("ani_music", "Wing Flap (Flag Flapping) 4a", "CC0",
        "https://freesound.org/people/ani_music/sounds/244976/",
        "https://cdn.freesound.org/previews/244/244976_3008343-hq.ogg"),
    "249320": ("blukotek", "eating an apple.wav", "CC0",
        "https://freesound.org/people/blukotek/sounds/249320/",
        "https://cdn.freesound.org/previews/249/249320_4451798-hq.ogg"),
    "250133": ("FngerSounds", "Egg cracking.wav", "CC0",
        "https://freesound.org/people/FngerSounds/sounds/250133/",
        "https://cdn.freesound.org/previews/250/250133_4149794-hq.ogg"),
    "259499": ("Spring_Tide", "TWO_tones_Water_Drops_clean.wav", "CC0",
        "https://freesound.org/people/Spring_Tide/sounds/259499/",
        "https://cdn.freesound.org/previews/259/259499_1561344-hq.ogg"),
    "260808": ("iccleste", "Dog walking on laminate.wav", "CC0",
        "https://freesound.org/people/iccleste/sounds/260808/",
        "https://cdn.freesound.org/previews/260/260808_4858376-hq.ogg"),
    "262308": ("steffcaffrey", "Cat Happy Purr/Twit3.wav", "CC0",
        "https://freesound.org/people/steffcaffrey/sounds/262308/",
        "https://cdn.freesound.org/previews/262/262308_1844073-hq.ogg"),
    "263115": ("lauramellis", "Tiger Roar", "CC0",
        "https://freesound.org/people/lauramellis/sounds/263115/",
        "https://cdn.freesound.org/previews/263/263115_672090-hq.ogg"),
    "275388": ("metaepitome", "Horse Breathing.wav", "CC0",
        "https://freesound.org/people/metaepitome/sounds/275388/",
        "https://cdn.freesound.org/previews/275/275388_1053041-hq.ogg"),
    "322449": ("GoodListener", "Horse Nicker 2.wav", "CC BY 4.0",
        "https://freesound.org/people/GoodListener/sounds/322449/",
        "https://cdn.freesound.org/previews/322/322449_5033007-hq.ogg"),
    "331449": ("ralph.whitehead", "Dog Sniffing (Near Distance)", "CC0",
        "https://freesound.org/people/ralph.whitehead/sounds/331449/",
        "https://cdn.freesound.org/previews/331/331449_1971023-hq.ogg"),
    "333349": ("cabled_mess", "Splashing water bathroom", "CC0",
        "https://freesound.org/people/cabled_mess/sounds/333349/",
        "https://cdn.freesound.org/previews/333/333349_5450487-hq.ogg"),
    "333350": ("cabled_mess", "Splashing water bathroom", "CC0",
        "https://freesound.org/people/cabled_mess/sounds/333350/",
        "https://cdn.freesound.org/previews/333/333350_5450487-hq.ogg"),
    "333351": ("cabled_mess", "Splash bathroom", "CC0",
        "https://freesound.org/people/cabled_mess/sounds/333351/",
        "https://cdn.freesound.org/previews/333/333351_5450487-hq.ogg"),
    "335760": ("j1987", "wet_rubber_footsteps.wav", "CC0",
        "https://freesound.org/people/j1987/sounds/335760/",
        "https://cdn.freesound.org/previews/335/335760_367313-hq.ogg"),
    "336615": ("Anthousai", "egg - shell crunch - wide - dried 04.wav", "CC0",
        "https://freesound.org/people/Anthousai/sounds/336615/",
        "https://cdn.freesound.org/previews/336/336615_5923045-hq.ogg"),
    "338106": ("SpliceSound", "Footsteps, barefoot on wet tile.wav", "CC0",
        "https://freesound.org/people/SpliceSound/sounds/338106/",
        "https://cdn.freesound.org/previews/338/338106_1480854-hq.ogg"),
    "346692": ("deleted_user_2104797", "Body fall_04.wav", "CC0",
        "https://freesound.org/people/deleted_user_2104797/sounds/346692/",
        "https://cdn.freesound.org/previews/346/346692_2104797-hq.ogg"),
    "347258": ("jeremywen", "tiger roards at zoo - edit.wav", "CC BY 4.0",
        "https://freesound.org/people/jeremywen/sounds/347258/",
        "https://cdn.freesound.org/previews/347/347258_661365-hq.ogg"),
    "349265": ("deleted_user_2104797", "Clatter wood_02.wav", "CC0",
        "https://freesound.org/people/deleted_user_2104797/sounds/349265/",
        "https://cdn.freesound.org/previews/349/349265_2104797-hq.ogg"),
    "349268": ("deleted_user_2104797", "Clatter wood_07.wav", "CC0",
        "https://freesound.org/people/deleted_user_2104797/sounds/349268/",
        "https://cdn.freesound.org/previews/349/349268_2104797-hq.ogg"),
    "349272": ("deleted_user_2104797", "Clatter wood_09.wav", "CC0",
        "https://freesound.org/people/deleted_user_2104797/sounds/349272/",
        "https://cdn.freesound.org/previews/349/349272_2104797-hq.ogg"),
    "353107": ("ritaclare", "Sniffing Dog.wav", "CC0",
        "https://freesound.org/people/ritaclare/sounds/353107/",
        "https://cdn.freesound.org/previews/353/353107_6379101-hq.ogg"),
    "353293": ("J.Zazvurek", "Scratching beard cheek with hand", "CC BY 4.0",
        "https://freesound.org/people/J.Zazvurek/sounds/353293/",
        "https://cdn.freesound.org/previews/353/353293_199526-hq.ogg"),
    "362405": ("domBanks", "Dragon Wing Flap.wav", "CC0",
        "https://freesound.org/people/domBanks/sounds/362405/",
        "https://cdn.freesound.org/previews/362/362405_6621312-hq.ogg"),
    "363541": ("SkyRaeVoicing", "Clear Gasp of a little girl", "CC BY 3.0",
        "https://freesound.org/people/SkyRaeVoicing/sounds/363541/",
        "https://cdn.freesound.org/previews/363/363541_6695178-hq.ogg"),
    "382258": ("GJOS", "Cracks & Crunches -of Celery.wav", "CC0",
        "https://freesound.org/people/GJOS/sounds/382258/",
        "https://cdn.freesound.org/previews/382/382258_790236-hq.ogg"),
    "382649": ("bbrocer", "Splashes In A Bathtub.wav", "CC0",
        "https://freesound.org/people/bbrocer/sounds/382649/",
        "https://cdn.freesound.org/previews/382/382649_4297074-hq.ogg"),
    "392307": ("dobroide", "20170507_horse.snort.wav", "CC BY 4.0",
        "https://freesound.org/people/dobroide/sounds/392307/",
        "https://cdn.freesound.org/previews/392/392307_8043-hq.ogg"),
    "397236": ("black_trillium", "Horse Snort.wav", "CC0",
        "https://freesound.org/people/black_trillium/sounds/397236/",
        "https://cdn.freesound.org/previews/397/397236_4889106-hq.ogg"),
    "405114": ("monte32", "WoodType_1_Footstep_Sneakers.wav", "CC0",
        "https://freesound.org/people/monte32/sounds/405114/",
        "https://cdn.freesound.org/previews/405/405114_5337613-hq.ogg"),
    "406665": ("tlcolbe", "Head dunk into bathtub_big water splash.wav", "CC0",
        "https://freesound.org/people/tlcolbe/sounds/406665/",
        "https://cdn.freesound.org/previews/406/406665_6660506-hq.ogg"),
    "406668": ("tlcolbe", "Head dunk into bathtub_medium water splash.wav", "CC0",
        "https://freesound.org/people/tlcolbe/sounds/406668/",
        "https://cdn.freesound.org/previews/406/406668_6660506-hq.ogg"),
    "416642": ("FunWithSound", "Baby Gibberish 22.wav", "CC0",
        "https://freesound.org/people/FunWithSound/sounds/416642/",
        "https://cdn.freesound.org/previews/416/416642_6456158-hq.ogg"),
    "416659": ("FunWithSound", "Baby Gibberish - Ooh.wav", "CC0",
        "https://freesound.org/people/FunWithSound/sounds/416659/",
        "https://cdn.freesound.org/previews/416/416659_6456158-hq.ogg"),
    "416667": ("FunWithSound", "Baby Gibberish 32 (Excited).wav", "CC0",
        "https://freesound.org/people/FunWithSound/sounds/416667/",
        "https://cdn.freesound.org/previews/416/416667_6456158-hq.ogg"),
    "418158": ("14FPanskaZummer_Jakub", "Cats sneezing.wav", "CC0",
        "https://freesound.org/people/14FPanskaZummer_Jakub/sounds/418158/",
        "https://cdn.freesound.org/previews/418/418158_8165240-hq.ogg"),
    "429498": ("Cabelin_Brabo", "Quebrando um Ovo // Cracking an Egg (Studio)", "CC0",
        "https://freesound.org/people/Cabelin_Brabo/sounds/429498/",
        "https://cdn.freesound.org/previews/429/429498_8682680-hq.ogg"),
    "435368": ("giddster", "Dog shaking himself dry", "CC0",
        "https://freesound.org/people/giddster/sounds/435368/",
        "https://cdn.freesound.org/previews/435/435368_1738686-hq.ogg"),
    "440697": ("barkenov", "Kitten miaowing.wav", "CC0",
        "https://freesound.org/people/barkenov/sounds/440697/",
        "https://cdn.freesound.org/previews/440/440697_2414299-hq.ogg"),
    "443042": ("AmberdeMeillon", "Dog_Ear_Flap_Edited.wav", "CC0",
        "https://freesound.org/people/AmberdeMeillon/sounds/443042/",
        "https://cdn.freesound.org/previews/443/443042_8282799-hq.ogg"),
    "445642": ("tilano408", "17-puff.wav", "CC0",
        "https://freesound.org/people/tilano408/sounds/445642/",
        "https://cdn.freesound.org/previews/445/445642_9112347-hq.ogg"),
    "447792": ("Emerare", "LEAF-CRUNCH-MEDIUM.WAV", "CC BY 4.0",
        "https://freesound.org/people/Emerare/sounds/447792/",
        "https://cdn.freesound.org/previews/447/447792_6166553-hq.ogg"),
    "447793": ("Emerare", "LEAF-CRUNCH-FAST.WAV", "CC BY 4.0",
        "https://freesound.org/people/Emerare/sounds/447793/",
        "https://cdn.freesound.org/previews/447/447793_6166553-hq.ogg"),
    "447796": ("Emerare", "LEAF-CRUNCHES.WAV", "CC BY 4.0",
        "https://freesound.org/people/Emerare/sounds/447796/",
        "https://cdn.freesound.org/previews/447/447796_6166553-hq.ogg"),
    "449443": ("jhamelatejome", "Pillow hit impact", "CC0",
        "https://freesound.org/people/jhamelatejome/sounds/449443/",
        "https://cdn.freesound.org/previews/449/449443_6944491-hq.ogg"),
    "452567": ("kyles", "box cardboard open part flaps.wav", "CC0",
        "https://freesound.org/people/kyles/sounds/452567/",
        "https://cdn.freesound.org/previews/452/452567_612689-hq.ogg"),
    "463033": ("iamaviolin", "Penguin Calls & Noises", "CC BY 4.0",
        "https://freesound.org/people/iamaviolin/sounds/463033/",
        "https://cdn.freesound.org/previews/463/463033_6470379-hq.ogg"),
    "465449": ("ittou", "Cardboard Box Rustle", "CC0",
        "https://freesound.org/people/ittou/sounds/465449/",
        "https://cdn.freesound.org/previews/465/465449_4596196-hq.ogg"),
    "465450": ("ittou", "foley_Cardboard Box Hit.wav", "CC0",
        "https://freesound.org/people/ittou/sounds/465450/",
        "https://cdn.freesound.org/previews/465/465450_4596196-hq.ogg"),
    "476731": ("ecfike", "Kitten Playing, Growling", "CC0",
        "https://freesound.org/people/ecfike/sounds/476731/",
        "https://cdn.freesound.org/previews/476/476731_2337290-hq.ogg"),
    "490164": ("jinxycat49", "fangsie yawn.wav", "CC0",
        "https://freesound.org/people/jinxycat49/sounds/490164/",
        "https://cdn.freesound.org/previews/490/490164_10200180-hq.ogg"),
    "493236": ("Hashdemboii", "Ball Bouncing on a wooden floor OG.wav", "CC0",
        "https://freesound.org/people/Hashdemboii/sounds/493236/",
        "https://cdn.freesound.org/previews/493/493236_9616132-hq.ogg"),
    "494791": ("brandondelehoy", "Jacket/Cloth Rustle 1", "CC0",
        "https://freesound.org/people/brandondelehoy/sounds/494791/",
        "https://cdn.freesound.org/previews/494/494791_4682121-hq.ogg"),
    "494795": ("brandondelehoy", "Jacket/Cloth Rustle 5", "CC0",
        "https://freesound.org/people/brandondelehoy/sounds/494795/",
        "https://cdn.freesound.org/previews/494/494795_4682121-hq.ogg"),
    "509548": ("hinchinbrook", "Small Dog Snoring", "CC0",
        "https://freesound.org/people/hinchinbrook/sounds/509548/",
        "https://cdn.freesound.org/previews/509/509548_9847211-hq.ogg"),
    "531013": ("Noted451", "Socks on wood footsteps.wav", "CC0",
        "https://freesound.org/people/Noted451/sounds/531013/",
        "https://cdn.freesound.org/previews/531/531013_9818404-hq.ogg"),
    "537892": ("belanhud", "Balloon Air Escape Long Squeaks 3.mp3", "CC0",
        "https://freesound.org/people/belanhud/sounds/537892/",
        "https://cdn.freesound.org/previews/537/537892_11979494-hq.ogg"),
    "541145": ("wjoojoo", "leafs_rustling_20201025_01.wav", "CC0",
        "https://freesound.org/people/wjoojoo/sounds/541145/",
        "https://cdn.freesound.org/previews/541/541145_93137-hq.ogg"),
    "541543": ("sidequesting", "hitting wood box from inside.wav", "CC0",
        "https://freesound.org/people/sidequesting/sounds/541543/",
        "https://cdn.freesound.org/previews/541/541543_10247258-hq.ogg"),
    "548465": ("Dienamyte", "small dog sneezing.wav", "CC0",
        "https://freesound.org/people/Dienamyte/sounds/548465/",
        "https://cdn.freesound.org/previews/548/548465_12285214-hq.ogg"),
    "555307": ("Nox_Sound", "Foley_Cloth_Movement_Jacket_96khz.wav", "CC0",
        "https://freesound.org/people/Nox_Sound/sounds/555307/",
        "https://cdn.freesound.org/previews/555/555307_9250976-hq.ogg"),
    "559961": ("atrempe1", "Dog Shaking Off Water.wav", "CC0",
        "https://freesound.org/people/atrempe1/sounds/559961/",
        "https://cdn.freesound.org/previews/559/559961_12505067-hq.ogg"),
    "561795": ("bogenseeberg", "chin bristles beard scratching sound", "CC BY 3.0",
        "https://freesound.org/people/bogenseeberg/sounds/561795/",
        "https://cdn.freesound.org/previews/561/561795_7495013-hq.ogg"),
    "572954": ("DrinkingWindGames", "Chicks", "CC BY 4.0",
        "https://freesound.org/people/DrinkingWindGames/sounds/572954/",
        "https://cdn.freesound.org/previews/572/572954_7965922-hq.ogg"),
    "580214": ("Trashcan_Studios", "004 - Dog Shaking.wav", "CC BY 4.0",
        "https://freesound.org/people/Trashcan_Studios/sounds/580214/",
        "https://cdn.freesound.org/previews/580/580214_12973965-hq.ogg"),
    "593948": ("mincedbeats", "Cushion Impacts.wav", "CC0",
        "https://freesound.org/people/mincedbeats/sounds/593948/",
        "https://cdn.freesound.org/previews/593/593948_723858-hq.ogg"),
    "628994": ("KaleidacousticsAudio", "Marbles_Bouncing on wooden floor 1.wav", "CC0",
        "https://freesound.org/people/KaleidacousticsAudio/sounds/628994/",
        "https://cdn.freesound.org/previews/628/628994_13875907-hq.ogg"),
    "632413": ("JKata", "DogShakesHimselfWater.wav", "CC0",
        "https://freesound.org/people/JKata/sounds/632413/",
        "https://cdn.freesound.org/previews/632/632413_966329-hq.ogg"),
    "640743": ("iainmccurdy", "Dog Sounds", "CC BY 4.0",
        "https://freesound.org/people/iainmccurdy/sounds/640743/",
        "https://cdn.freesound.org/previews/640/640743_3655844-hq.ogg"),
    "641391": ("WhiteFire43", "Sliding on Wood 01.m4a", "CC0",
        "https://freesound.org/people/WhiteFire43/sounds/641391/",
        "https://cdn.freesound.org/previews/641/641391_14113815-hq.ogg"),
    "643876": ("sushiman2000", "Smoke Poof", "CC0",
        "https://freesound.org/people/sushiman2000/sounds/643876/",
        "https://cdn.freesound.org/previews/643/643876_13903797-hq.ogg"),
    "648210": ("Sapereaudio", "humming girl.wav", "CC0",
        "https://freesound.org/people/Sapereaudio/sounds/648210/",
        "https://cdn.freesound.org/previews/648/648210_8017110-hq.ogg"),
    "whale_s001": ("Stimpert A, Peavey L, Friedlaender A, Nowacek D", "Humpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga", "CC BY 2.5",
        "https://commons.wikimedia.org/wiki/File%3AHumpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga",
        "https://upload.wikimedia.org/wikipedia/commons/1/12/Humpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga"),
}

VOICE, ACTION, SOFT = -12.5, -16.5, -22.5      # loudest 100 ms, K-weighted, dB


def c(sid, a, b, rate=1.0, **k):
    return dict(k, sid=sid, a=a, b=b, rate=rate)


# name, level, [take, take ...] ; a take is one layer or a list of layers
SOUNDS = [
    # ------------------------------------------------------------------ puppy
    ("pup_bark", VOICE, [c("208030", .25, .98), c("208030", 3.34, 3.8), c("208030", 2.55, 3.25), c("208030", 1.21, 2.0)]),
    ("pup_yip", VOICE, [c("208030", 11.12, 11.62), c("208030", 17.72, 18.55)]),
    ("pup_whine", VOICE - 2, [c("640743", 37.78, 38.62, hp=250, fo=.08), c("640743", 39.05, 40.2, hp=250, fo=.08)]),
    ("pup_pant", VOICE - 5, [c("221496", 10.18, 11.72, hp=220, nr=10, fo=.08), c("221496", 14.6, 16.1, hp=220, nr=10, fo=.08)]),
    ("pup_yawn", VOICE - 2, [[c("490164", 0, .86, .95, hp=130, lp=4500, nr=14, notch=(2740, 3692), fi=.03, fo=.05), c("490164", 1.3, 1.6, .95, hp=130, lp=4500, nr=14, notch=(2740, 3692), g=-4, at=.9, fi=.02, fo=.1)]]),
    ("pup_growl", VOICE - 3, [c("208032", .17, 1.36, 1.1, hp=90, fo=.12)]),
    # ------------------------------------------------------------------ cat
    ("cat_meow", VOICE, [c("196251", .36, 1.06, hp=420, nr=12, fo=.05), c("196251", 1.46, 2.1, hp=420, nr=12, fo=.05),
                         c("196251", 4.74, 5.5, hp=380, nr=12, fo=.05), c("196251", 7.13, 7.74, hp=420, nr=12, fo=.05)]),
    ("cat_trill", VOICE - 1, [c("200336", 3.4, 4.2, 1.08, hp=280, nr=14, fo=.06), c("200336", 7.66, 8.42, 1.08, hp=280, nr=14, fo=.06)]),
    ("cat_purr", SOFT, [c("182854", 5.35, 8.75, hp=70, nr=8, loop=.35), c("223743", 5.0, 8.4, hp=90, nr=12, loop=.35)]),
    # ------------------------------------------------------------------ penguin
    ("pen_call", VOICE - 1, [c("463033", 2.78, 4.25, 1.45, hp=330, nr=16, fo=.06), c("463033", 4.28, 5.46, 1.45, hp=330, nr=16, fo=.06),
                             c("463033", 5.72, 6.72, 1.45, hp=330, nr=16, fo=.06)]),
    ("pen_chirp", VOICE - 2, [c("572954", 17.32, 17.78, hp=1500, nr=12), c("572954", 20.72, 21.62, hp=1500, nr=12)]),
    # ------------------------------------------------------------------ tiger cub
    ("tig_chuff", VOICE - 2, [[c("32043", 1.13, 1.88, hp=90, lp=3000, fo=.12), c("262308", 0, .8, .62, lp=1200, g=-12, at=.03, nr=12)],
                              [c("392307", .94, 1.5, hp=90, lp=3200, nr=10, fo=.1)],
                              [c("397236", 1.91, 2.38, .85, hp=90, lp=2800, nr=10, fo=.1)]]),
    ("tig_roar", VOICE, [c("476731", 6.35, 7.4, .86, hp=110, lp=6000, nr=10, swell=True, fo=.18), c("347258", 2.5, 3.85, 1.7, hp=170, nr=14, fo=.12)]),
    ("tig_moan", VOICE - 2, [c("263115", .98, 2.2, 1.35, hp=110, nr=12, fi=.03, fo=.15)]),
    ("tig_yawn", VOICE - 2, [[c("263115", .98, 2.2, 1.12, hp=110, nr=12, fi=.12, fo=.3), c("275388", 3.2, 3.85, .9, hp=350, lp=5000, g=-9, at=.45, fi=.12, fo=.25)]]),
    # ------------------------------------------------------------------ triceratops (calf, cow, camel, pig, horse)
    ("tri_voice", VOICE, [[c("69422", 4.18, 5.25, .95, hp=80, fo=.12), c("233171", .22, 1.0, .9, hp=80, g=-10, at=.06, fo=.15)],
                          [c("233173", .74, 1.62, .86, hp=80, fo=.12), c("63618", 1.1, 2.3, 1.3, hp=90, g=-6, at=.04, fo=.2)],
                          [c("57181", .55, 1.75, 1.12, hp=90, nr=8, fo=.15)],
                          [c("69422", 14.95, 16.0, 1.15, hp=80, fo=.12), c("397236", 1.93, 2.36, 1.05, hp=120, g=-10, at=.68, nr=10, fo=.1)]]),
    ("tri_happy", VOICE, [[c("69422", 1.56, 2.46, 1.5, hp=100, fo=.12), c("233171", .22, .95, 1.35, hp=100, lp=5000, g=-8, at=.45, fi=.05, fo=.1)],
                          [c("322449", 1.72, 2.55, 1.2, hp=110, nr=8, fo=.1), c("69422", 8.52, 9.6, 1.6, hp=100, g=-7, at=.05, fo=.1)]]),
    ("tri_yawn", VOICE - 2, [[c("57181", 2.5, 3.62, .95, hp=90, nr=8, fi=.08, fo=.2), c("275388", 3.2, 3.85, .85, hp=300, lp=4500, g=-10, at=.5, fi=.1, fo=.25)]]),
    # ------------------------------------------------------------------ diplodocus (humpback whale, cow)
    ("dip_voice", VOICE, [c("whale_s001", 24.5, 26.2, 1.0, hp=230, nr=16, fi=.06, fo=.25), c("whale_s001", 42.4, 43.75, .77, hp=280, nr=18, fi=.03, fo=.25),
                          c("whale_s001", 44.0, 45.5, .85, hp=280, nr=18, fi=.03, fo=.25), c("63618", 17.25, 19.08, 1.08, hp=100, nr=8, fi=.08, fo=.25)]),
    ("dip_happy", VOICE, [c("whale_s001", 38.8, 39.95, 1.0, hp=330, nr=18, fo=.15), c("whale_s001", 40.15, 41.55, 1.2, hp=330, nr=18, fo=.12)]),
    ("dip_yawn", VOICE - 2, [[c("whale_s001", 12.65, 14.75, 1.2, hp=230, nr=18, fi=.15, fo=.4), c("275388", 3.2, 3.85, .75, hp=250, lp=3500, g=-10, at=.95, fi=.15, fo=.35)]]),
    # ------------------------------------------------------------------ baby dragon (grey parrot, kid goat, otter, ferret, kitten)
    ("dra_voice", VOICE, [[c("56552", 10.72, 11.48, .85, hp=200, nr=10, fo=.08), c("476731", 6.4, 7.1, .95, hp=220, g=-14, nr=10, fo=.15)],
                          [c("56552", 6.665, 7.28, .8, hp=200, nr=10, fo=.08), c("476731", 2.3, 3.0, 1.0, hp=220, g=-14, nr=10, fo=.15)],
                          [c("200333", 4.76, 5.52, .85, hp=200, nr=10, fo=.1)],
                          [c("221761", 16.4, 16.85, .6, hp=250, nr=14, fo=.08)]]),
    ("dra_happy", VOICE, [c("155115", .18, 1.05, 1.3, hp=300, nr=12, fo=.08), [c("155115", 13.95, 14.95, 1.3, hp=300, nr=12, fo=.08), c("56552", 4.06, 4.34, 1.0, hp=250, nr=10, g=-3, at=.72, fo=.06)]]),
    ("dra_puff", ACTION, [[c("548465", .48, .88, 1.15, hp=200, nr=10, fo=.08), c("643876", .4, .78, 1.1, hp=250, lp=6000, g=-6, at=.1, fo=.2)],
                          [c("418158", 2.38, 2.88, 1.0, hp=200, nr=12, fo=.08), c("445642", .48, 1.08, 1.0, hp=250, g=-7, at=.12, nr=10, fo=.25)],
                          [c("445642", .48, 1.08, 1.12, hp=220, nr=10, fo=.2), c("643876", .4, .78, .9, hp=200, lp=5000, g=-5, at=.02, fo=.2)]]),
    ("dra_flap", ACTION, [c("362405", 1.28, 1.56, hp=80, fo=.06), c("362405", 4.215, 4.47, hp=80, fo=.06), c("57278", 8.03, 8.32, hp=80, nr=8, fo=.06), c("244976", 0, .32, hp=80, fo=.08)]),
    ("dra_yawn", VOICE - 2, [[c("440697", 4.32, 5.42, .85, hp=250, nr=12, fi=.05, fo=.2), c("445642", .48, 1.08, .8, hp=300, g=-11, at=.6, nr=10, fi=.05, fo=.25)]]),
    # ------------------------------------------------------------------ banana
    ("ban_giggle", VOICE, [c("179671", .05, 1.0, 1.1, hp=300, nr=12, fo=.06), c("179671", 6.18, 6.95, 1.1, hp=300, nr=12, fo=.06), c("179671", 8.48, 9.48, 1.1, hp=300, nr=12, fo=.06)]),
    ("ban_oh", VOICE, [c("416659", .07, .52, 1.0, hp=200, nr=8, fo=.06), c("363541", .06, .58, 1.12, hp=200, nr=8, fo=.06)]),
    ("ban_hey", VOICE, [c("416642", 4.5, 5.24, 1.0, hp=200, nr=10, fo=.06), c("416667", .92, 1.74, 1.05, hp=230, nr=8, fo=.08)]),
    ("ban_squeak", ACTION, [c("537892", 8.48, 8.92, hp=200, fo=.04), c("537892", 9.08, 9.72, 1.15, hp=200, fo=.04), c("537892", .18, .68, .9, hp=200, fo=.04)]),
    ("ban_hum", VOICE - 4, [c("648210", 2.1, 4.0, 1.25, hp=200, nr=12, fi=.03, fo=.12), c("648210", 6.4, 8.25, 1.25, hp=200, nr=12, fi=.03, fo=.12)]),
    # ------------------------------------------------------------------ steps
    ("all_steppaw", SOFT, [[c("260808", a, a + .13, hp=150, fo=.05), c("593948", t, t + .12, hp=70, lp=900, g=-7, fo=.07)]
                           for a, t in ((.40, .15), (1.66, 1.39), (5.61, 2.68), (5.90, 3.73), (6.59, 5.93))]),
    ("all_stepbig", SOFT, [c("531013", a, a + .22, .86, hp=65, nr=8, fo=.1) for a in (1.05, 1.53, 2.05, 4.9, 5.82)]),
    ("all_stepwet", SOFT, [[c("335760", a, b, hp=80, fo=.05), c("338106", w, w + .16, hp=1200, nr=8, g=-7, at=.028, fo=.09)]
                           for a, b, w in ((.12, .3, 1.63), (1.42, 1.62, 2.52), (2.78, 2.95, 4.37), (3.5, 3.68, 5.55))]),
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
    ("all_shakewater", ACTION, [c("632413", 4.62, 5.8, hp=150, nr=10, fi=.03, fo=.25), c("559961", .85, 2.0, hp=130, nr=8, fi=.03, fo=.25)]),
    ("all_foam", ACTION, [c("178021", 9.27, 10.15, hp=150, fi=.03, fo=.1), c("178021", 20.75, 21.9, hp=150, fi=.03, fo=.1)]),
    # ------------------------------------------------------------------ fur and leaves
    ("all_leaves", ACTION, [c("541145", 4.55, 5.3, hp=200, nr=6, fo=.3), c("447793", 12.2, 12.72, hp=200, nr=10, fo=.12), c("447792", 4.58, 5.2, hp=250, nr=10, fo=.15),
                            c("541145", 14.86, 15.6, hp=200, nr=6, fo=.35), c("447796", 1.42, 2.1, hp=350, nr=10, fo=.15)]),
    ("all_scratch", ACTION - 2, [c("561795", 6.04, 6.84, hp=300, nr=10, fo=.05), c("561795", 6.84, 7.52, hp=300, nr=10, fo=.05), c("561795", 4.7, 5.32, hp=400, nr=10, fo=.05)]),
    ("all_shakefur", ACTION, [c("443042", .34, .92, hp=90, nr=10, fo=.1), c("580214", 0, .95, hp=90, fo=.15), c("435368", .18, 1.0, hp=110, nr=8, fo=.15)]),
    ("all_stroke", SOFT, [c("353293", a, a + .44, .85, hp=260, lp=5200, nr=6, fi=.012, fo=.12) for a in (5.62, 8.95, 12.78, 14.32)]),
    ("all_brush", SOFT + 3, [c("189677", .62, 1.2, hp=350, nr=8, fi=.012, fo=.15), c("189677", 3.38, 3.98, hp=350, nr=8, fi=.012, fo=.15)]),
    # ------------------------------------------------------------------ toys and moves
    ("all_bounce", ACTION, [c("493236", .87, 1.15, hp=70, fo=.05), c("493236", 4.53, 4.75, hp=70, fo=.05), c("493236", 7.34, 7.72, hp=70, fo=.05), c("493236", 14.86, 15.29, hp=70, fo=.05)]),
    ("all_pebble", ACTION - 2, [c("628994", .42, .84, .92, hp=180, fo=.15), c("628994", 2.17, 2.62, .92, hp=180, fo=.15), c("628994", 4.4, 4.84, .92, hp=180, fo=.15)]),
    ("all_yarn", SOFT, [[c("593948", 5.93, 6.2, hp=80, lp=1800, fo=.12), c("494795", .2, .5, 1.1, hp=300, lp=4000, g=-8, fo=.12)],
                        [c("593948", 4.7, 4.95, 1.1, hp=80, lp=1800, fo=.12), c("555307", 3.4, 3.8, 1.1, hp=300, lp=4000, g=-7, fo=.12)]]),
    ("all_throw", ACTION - 2, [c("243567", .42, .70, .6, hp=90, fo=.05), c("243567", 4.05, 4.36, .7, hp=90, fo=.06), c("243567", 5.42, 5.80, .85, hp=90, fo=.06)]),
    ("all_slide", ACTION, [c("641391", 4.44, 5.45, hp=130, nr=12, fi=.02, fo=.3), [c("555307", 14.25, 15.25, hp=150, lp=6000, fi=.02, fo=.45), c("210278", 3.05, 3.45, .5, hp=200, lp=3000, nr=10, g=-9, fi=.03, fo=.45)]]),
    ("all_thump", ACTION, [c("593948", 7.04, 7.4, hp=65, fo=.12), c("346692", .465, .9, hp=65, fo=.15), c("449443", 9.39, 9.72, hp=65, nr=10, fo=.12)]),
    ("all_hop", ACTION - 3, [c("494795", .18, .6, hp=90, fo=.12), c("555307", 1.72, 2.4, 1.15, hp=90, fo=.2), c("494791", .13, .65, 1.1, hp=90, fo=.2)]),
    # ------------------------------------------------------------------ egg, box, crate
    ("all_eggknock", ACTION, [c("429498", .12, .3, hp=120, nr=10, fo=.08), c("429498", .5, .68, hp=120, nr=10, fo=.08), c("119883", 1.735, 1.92, hp=120, nr=8, fo=.08)]),
    ("all_eggcrack", ACTION, [c("250133", 1.0, 1.64, hp=110, nr=10, fo=.08), c("244736", .1, .72, hp=300, fo=.08),
                              [c("429498", 2.42, 2.75, hp=120, nr=10, fo=.1), c("336615", .03, .72, hp=120, g=-4, at=.08, fo=.1)]]),
    ("all_boxknock", ACTION, [c("465450", 6.865, 7.5, hp=70, nr=8, fo=.12), c("465450", 9.43, 10.08, hp=70, nr=8, fo=.12), c("465450", 1.14, 1.85, hp=70, nr=8, fo=.12)]),
    ("all_boxopen", ACTION, [c("452567", .45, 1.65, hp=90, fi=.01, fo=.2), c("452567", 3.02, 4.2, hp=90, fi=.01, fo=.2)]),
    ("all_boxrustle", ACTION - 2, [c("465449", 2.14, 2.74, hp=90, fo=.1), c("465449", 5.93, 6.98, hp=90, fo=.12), c("465449", 8.38, 9.27, hp=90, fo=.12)]),
    ("all_crateknock", ACTION, [c("541543", .49, 1.1, 1.08, hp=80, fo=.12), c("541543", 1.795, 2.3, 1.08, hp=80, fo=.12), c("541543", 9.86, 10.65, 1.08, hp=80, fo=.12)]),
    ("all_crateopen", ACTION, [c("349268", .29, 1.1, hp=80, fo=.2), [c("349265", .35, 1.05, hp=80, fo=.2), c("349272", .32, 1.0, 1.06, hp=90, g=-5, at=.34, fo=.2)]]),
    # ------------------------------------------------------------------ rest
    ("all_snore", SOFT, [c("509548", 11.35, 12.7, hp=110, nr=12, fi=.012, fo=.12), c("196255", 7.6, 8.72, .92, hp=110, nr=6, fi=.012, fo=.15)]),
    ("all_sniff", ACTION - 3, [c("331449", .23, .72, hp=300, nr=12, fo=.04), c("331449", 1.99, 2.55, hp=200, nr=10, fo=.05), c("126037", .84, 1.42, hp=250, nr=12, fo=.04), c("353107", 1.53, 2.08, hp=160, nr=6, fo=.05)]),
    ("all_sparkle", SOFT, ["sparkle:1", "sparkle:2"]),
]


# ----------------------------------------------------------------------------- sources
_mem = {}


def fetch(sid):
    """Path of a source, downloaded once into src/<id>/."""
    dst = WORK / "src" / sid / (sid + ".ogg")
    if not dst.exists():
        dst.parent.mkdir(parents=True, exist_ok=True)
        for k in range(5):
            try:
                req = urllib.request.Request(SOURCES[sid][4], headers={"User-Agent": "Mozilla/5.0"})
                dst.write_bytes(urllib.request.urlopen(req, timeout=60).read())
                break
            except urllib.error.HTTPError as e:
                if e.code != 429 or k == 4:
                    raise
                time.sleep(20 * (k + 1))
        time.sleep(1.2)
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
    out = ["## Friend at home sounds (Freesound, CC0)", "", "<!-- app: group=sounds section=SECTION dir=raw changes=layered license=CC0 -->", "",
           "Cut, cleaned and layered by `scripts/make_friend_sounds.py` (sound names without the `sfx_` prefix and the take number).", "",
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
    for d in ("src", "ogg", "listen"):
        (WORK / d).mkdir(parents=True, exist_ok=True)
    for name, target, takes in SOUNDS:
        if name.startswith(a.only):
            make(name, target, takes)
    if not a.no_docs:
        reels()
        documents()


if __name__ == "__main__":
    main()
