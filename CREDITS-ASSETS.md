# Asset credits

The images bundled in `app/src/main/assets/animals`, `dinos`, `vehicles` and `babies`
were downloaded by `scripts/fetch_content.ps1` from **Wikimedia Commons**: each one is the
500 px thumbnail of the lead image of the corresponding English Wikipedia article.
They are used under their individual licenses (mostly Creative Commons BY / BY-SA or public
domain); author and license for each file are listed below, as reported by the Wikimedia
Commons API. Click the source link for the full file description page.

Attribution resolved from the current article lead images on 2026-10-07. If an article image
was replaced on Wikipedia after the asset was downloaded, the credited file may differ from
the bundled one; such cases, when detected, are listed under "Unresolved".

The `.webp` files marked "(cropped, resized)" were hand-picked later on Wikimedia Commons (December 2026) to
replace collages, misleading or unclear pictures and GFDL-only photos: one animal per picture, cropped around the
subject, resized and re-encoded as WebP. Adaptations of CC BY-SA photos stay under the same CC BY-SA license.

The in-app credits screen (Options > Credits) is generated from this file at **every build** by
`buildSrc/src/main/java/CreditsTask.java`: nothing to run by hand. The `<!-- app: ... -->` comments tell it which group a
table belongs to and what was changed in the files (`changes=`). The build fails on a line it cannot read, on a bundled
photo, sound or font without a credit line, and on a credit line whose file is gone.

## Animals (229 images)

<!-- app: group=animals dir=animals changes=resized -->

| Local file | Source | Author | License |
|---|---|---|---|
| `aardvark.jpg` | [File:Orycteropus afer 175359469.jpg](https://commons.wikimedia.org/wiki/File:Orycteropus_afer_175359469.jpg) | Kelly Abram | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) |
| `albatross.jpg` | [File:Short tailed Albatross1.jpg](https://commons.wikimedia.org/wiki/File:Short_tailed_Albatross1.jpg) | Jlfutari at English Wikipedia | [CC BY 2.5](https://creativecommons.org/licenses/by/2.5) |
| `alpaca.jpg` | [File:Alpaca in Higashiyama Zoo - 1.jpg](https://commons.wikimedia.org/wiki/File:Alpaca_in_Higashiyama_Zoo_-_1.jpg) | KKPCW | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `anaconda.jpg` | [File:Eunectes murinus2.jpg](https://commons.wikimedia.org/wiki/File:Eunectes_murinus2.jpg) | LA Dawson | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) |
| `ant.jpg` | [File:Red Ant - March 2025.jpg](https://commons.wikimedia.org/wiki/File:Red_Ant_-_March_2025.jpg) | Samantha Henneke from Seagrove, North Carolina, USA | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `anteater.webp` | [File:037 Giant anteater in Encontro das Águas State Park Photo by Giles Laurent.jpg](https://commons.wikimedia.org/wiki/File:037_Giant_anteater_in_Encontro_das_%C3%81guas_State_Park_Photo_by_Giles_Laurent.jpg) | Giles Laurent | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `antelope.jpg` | [File:Blackbuck male female.jpg](https://commons.wikimedia.org/wiki/File:Blackbuck_male_female.jpg) | Mr Raja Purohit | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) |
| `aphid.jpg` | [File:Aphids September 2008-1.jpg](https://commons.wikimedia.org/wiki/File:Aphids_September_2008-1.jpg) | Alvesgaspar | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `armadillo.jpg` | [File:Nine-banded Armadillo.jpg](https://commons.wikimedia.org/wiki/File:Nine-banded_Armadillo.jpg) | http://www.birdphotos.com | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |
| `axolotl.webp` | [File:Ambystoma mexicanum (6337858006).jpg](https://commons.wikimedia.org/wiki/File:Ambystoma_mexicanum_(6337858006).jpg) | Ruben Undheim from Trondheim, Norway | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) (cropped, resized) |
| `baboon.webp` | [File:Papión de Anubis (Papio anubis), parque nacional de Tarangire, Tanzania, 2024-05-24, DD 111.jpg](https://commons.wikimedia.org/wiki/File:Papi%C3%B3n_de_Anubis_(Papio_anubis),_parque_nacional_de_Tarangire,_Tanzania,_2024-05-24,_DD_111.jpg) | Diego Delso | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `badger.jpg` | [File:European badger (Meles meles taxus) Drenthe.jpg](https://commons.wikimedia.org/wiki/File:European_badger_(Meles_meles_taxus)_Drenthe.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `bat.jpg` | [File:Big-eared-townsend-fledermaus.jpg](https://commons.wikimedia.org/wiki/File:Big-eared-townsend-fledermaus.jpg) | PD-USGov, exact author unknown | Public domain |
| `bear.jpg` | [File:2010-kodiak-bear-1.jpg](https://commons.wikimedia.org/wiki/File:2010-kodiak-bear-1.jpg) | Yathin S Krishnappa | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `beaver.jpg` | [File:American Beaver.jpg](https://commons.wikimedia.org/wiki/File:American_Beaver.jpg) | Steve from Washington, DC, USA | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `bee.webp` | [File:Apis mellifera, France.jpg](https://commons.wikimedia.org/wiki/File:Apis_mellifera,_France.jpg) | Clément Bardot | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `beetle.webp` | [File:Oryctes nasicornis male 2012 G1.jpg](https://commons.wikimedia.org/wiki/File:Oryctes_nasicornis_male_2012_G1.jpg) | George Chernilevsky | Public domain (cropped, resized) |
| `beluga_whale.jpg` | [File:Oceanogràfic 29102004.jpg](https://commons.wikimedia.org/wiki/File:Oceanogr%C3%A0fic_29102004.jpg) | Javier Yaya Tur / CIUDAD DE LAS ARTES Y LAS CIENCIAS from Valencia, España | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `bird.png` | [File:Cardinalis sinuatus.jpg](https://commons.wikimedia.org/wiki/File:Cardinalis_sinuatus.jpg) | www.naturespicsonline.com | Copyrighted free use |
| `bison.jpg` | [File:American bison k5680-1.jpg](https://commons.wikimedia.org/wiki/File:American_bison_k5680-1.jpg) | Jack Dykinga | Public domain |
| `boa_genus.jpg` | [File:Boa constrictor (2).jpg](https://commons.wikimedia.org/wiki/File:Boa_constrictor_(2).jpg) | Tod Baker from Tianjin, China | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `boar.jpg` | [File:Wildschwein, Nähe Pulverstampftor (cropped).jpg](https://commons.wikimedia.org/wiki/File:Wildschwein,_N%C3%A4he_Pulverstampftor_(cropped).jpg) | Valentin Panzirsch | [CC BY-SA 3.0 at](https://creativecommons.org/licenses/by-sa/3.0/at/deed.en) |
| `bobcat.jpg` | [File:Bobcat at Columbus Zoo Boo.jpg](https://commons.wikimedia.org/wiki/File:Bobcat_at_Columbus_Zoo_Boo.jpg) | Becker1999 (Paul and Cathy) | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `buffalo.jpg` | [File:African buffalo (Syncerus caffer caffer) male with cattle egret.jpg](https://commons.wikimedia.org/wiki/File:African_buffalo_(Syncerus_caffer_caffer)_male_with_cattle_egret.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `bullfrog.jpg` | [File:North-American-bullfrog1.jpg](https://commons.wikimedia.org/wiki/File:North-American-bullfrog1.jpg) | Carl D. Howe | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) |
| `bushbaby.jpg` | [File:Brown Greater Galago.jpg](https://commons.wikimedia.org/wiki/File:Brown_Greater_Galago.jpg) | Jacobmacmillan | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `butterfly.jpg` | [File:Fesoj - Papilio machaon (by).jpg](https://commons.wikimedia.org/wiki/File:Fesoj_-_Papilio_machaon_(by).jpg) | fesoj | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `camel.jpg` | [File:07. Camel Profile, near Silverton, NSW, 07.07.2007.jpg](https://commons.wikimedia.org/wiki/File:07._Camel_Profile,_near_Silverton,_NSW,_07.07.2007.jpg) | Jjron | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `capybara.jpg` | [File:Capybaracropped.jpg](https://commons.wikimedia.org/wiki/File:Capybaracropped.jpg) | Giles Laurent | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `caracal.jpg` | [File:Caracal on the road, early morning in Kgalagadi (36173878220) (cropped).jpg](https://commons.wikimedia.org/wiki/File:Caracal_on_the_road,_early_morning_in_Kgalagadi_(36173878220)_(cropped).jpg) | Derek Keats | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `carp.webp` | [File:27016 Sant'Alessio con Vialone PV, Italy - panoramio (8).jpg](https://commons.wikimedia.org/wiki/File:27016_Sant%27Alessio_con_Vialone_PV,_Italy_-_panoramio_(8).jpg) | Fabio Poggi | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) (cropped, resized) |
| `cassowary.webp` | [File:Cassowary at Coquette Point, Queensland, 2025, 09.jpg](https://commons.wikimedia.org/wiki/File:Cassowary_at_Coquette_Point,_Queensland,_2025,_09.jpg) | Chris Olszewski | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `cat.jpg` | [File:Cat August 2010-4.jpg](https://commons.wikimedia.org/wiki/File:Cat_August_2010-4.jpg) | Alvesgaspar | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `caterpillar.jpg` | [File:Chenille de Grand porte queue (macaon).jpg](https://commons.wikimedia.org/wiki/File:Chenille_de_Grand_porte_queue_(macaon).jpg) | Didier Descouens | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `catfish.webp` | [File:Silurus glanis 01.jpg](https://commons.wikimedia.org/wiki/File:Silurus_glanis_01.jpg) | Dieter Florian | [CC BY-SA 3.0 de](https://creativecommons.org/licenses/by-sa/3.0/de/deed.en) (cropped, resized) |
| `centipede.webp` | [File:Scolopendra cingulata 190081000.jpg](https://commons.wikimedia.org/wiki/File:Scolopendra_cingulata_190081000.jpg) | mourad-harzallah | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) (cropped, resized) |
| `chameleon.jpg` | [File:Panther Chameleon 738367 (cropped).jpg](https://commons.wikimedia.org/wiki/File:Panther_Chameleon_738367_(cropped).jpg) | Rod Waddington | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `chamois.jpg` | [File:064 Wild Chamois Parc régional Chasseral Photo by Giles Laurent.jpg](https://commons.wikimedia.org/wiki/File:064_Wild_Chamois_Parc_r%C3%A9gional_Chasseral_Photo_by_Giles_Laurent.jpg) | Giles Laurent | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `cheetah.jpg` | [File:Male cheetah facing left in South Africa.jpg](https://commons.wikimedia.org/wiki/File:Male_cheetah_facing_left_in_South_Africa.jpg) | AfricanConservation | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `chimpanzee.jpg` | [File:015 Chimpanzee at Kibale forest National Park Photo by Giles Laurent.jpg](https://commons.wikimedia.org/wiki/File:015_Chimpanzee_at_Kibale_forest_National_Park_Photo_by_Giles_Laurent.jpg) | Giles Laurent | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `chinchilla.jpg` | [File:Chinchilla lanigera (Wroclaw zoo)-2.JPG](https://commons.wikimedia.org/wiki/File:Chinchilla_lanigera_(Wroclaw_zoo)-2.JPG) | Guérin Nicolas ( messages ) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `chipmunk.jpg` | [File:Chipmunk with stuffed cheeks in Prospect Park (05980).jpg](https://commons.wikimedia.org/wiki/File:Chipmunk_with_stuffed_cheeks_in_Prospect_Park_(05980).jpg) | Rhododendrites | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `clouded_leopard.jpg` | [File:Neofelis nebulosa, Clouded leopard.jpg](https://commons.wikimedia.org/wiki/File:Neofelis_nebulosa,_Clouded_leopard.jpg) | Rushenb | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `clownfish.jpg` | [File:Amphiprion ocellaris (Clown anemonefish) by Nick Hobgood.jpg](https://commons.wikimedia.org/wiki/File:Amphiprion_ocellaris_(Clown_anemonefish)_by_Nick_Hobgood.jpg) | Nick Hobgood | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `cobra.jpg` | [File:Indiancobra.jpg](https://commons.wikimedia.org/wiki/File:Indiancobra.jpg) | Kamalnv | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |
| `cockatoo.jpg` | [File:Cacatua galerita Tas 2.jpg](https://commons.wikimedia.org/wiki/File:Cacatua_galerita_Tas_2.jpg) | JJ Harrison ( https://www.jjharrison.com.au/ ) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `cockroach.webp` | [File:Periplaneta americana - American cockroach (25859665686) (cropped).jpg](https://commons.wikimedia.org/wiki/File:Periplaneta_americana_-_American_cockroach_(25859665686)_(cropped).jpg) | Insects Unlocked | [CC0](http://creativecommons.org/publicdomain/zero/1.0/deed.en) (cropped, resized) |
| `cougar.jpg` | [File:Mountain Lion in Glacier National Park.jpg](https://commons.wikimedia.org/wiki/File:Mountain_Lion_in_Glacier_National_Park.jpg) | National Park Service | Public domain |
| `cow.jpg` | [File:Cow (Fleckvieh breed) Oeschinensee Slaunger 2009-07-07.jpg](https://commons.wikimedia.org/wiki/File:Cow_(Fleckvieh_breed)_Oeschinensee_Slaunger_2009-07-07.jpg) | Kim Hansen | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `coyote.jpg` | [File:2009-Coyote-Yosemite.jpg](https://commons.wikimedia.org/wiki/File:2009-Coyote-Yosemite.jpg) | Yathin S Krishnappa | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `crab.jpg` | [File:Cancer pagurus.jpg](https://commons.wikimedia.org/wiki/File:Cancer_pagurus.jpg) | Hans Hillewaert | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `crane_bird.jpg` | [File:Antigone canadensis 353731480 (cropped).jpg](https://commons.wikimedia.org/wiki/File:Antigone_canadensis_353731480_(cropped).jpg) | Zygy | [CC0](http://creativecommons.org/publicdomain/zero/1.0/deed.en) |
| `cricket_insect.webp` | [File:Grilo en Bastavales, Galiza. 30 maio 2009 12.jpg](https://commons.wikimedia.org/wiki/File:Grilo_en_Bastavales,_Galiza._30_maio_2009_12.jpg) | Lmbuga | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `crocodile.jpg` | [File:Nile crocodile head.jpg](https://commons.wikimedia.org/wiki/File:Nile_crocodile_head.jpg) | Leigh Bedford | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `crow.jpg` | [File:Corvus corone -near Canford Cliffs, Poole, England-8.jpg](https://commons.wikimedia.org/wiki/File:Corvus_corone_-near_Canford_Cliffs,_Poole,_England-8.jpg) | Ian Kirk from Broadstone, Dorset, UK | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `deer.webp` | [File:Tambach Wildpark Hirsch-20240901-RM-163236.jpg](https://commons.wikimedia.org/wiki/File:Tambach_Wildpark_Hirsch-20240901-RM-163236.jpg) | Reinhold Möller Ermell | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `dingo.jpg` | [File:Dingo (Canis lupus dingo) Kakadu 2.jpg](https://commons.wikimedia.org/wiki/File:Dingo_(Canis_lupus_dingo)_Kakadu_2.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `dog.webp` | [File:Dülmen, Hausdülmen, Golden Retriever -- 2022 -- 6055.jpg](https://commons.wikimedia.org/wiki/File:D%C3%BClmen,_Hausd%C3%BClmen,_Golden_Retriever_--_2022_--_6055.jpg) | Dietmar Rabich | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `dolphin.webp` | [File:Bottle-nose dolphin close up - DPLA - 4392ff29985f981365e3013c2873b9fe.jpg](https://commons.wikimedia.org/wiki/File:Bottle-nose_dolphin_close_up_-_DPLA_-_4392ff29985f981365e3013c2873b9fe.jpg) | Garst, Warren, 1922-2016, photographer | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `donkey.jpg` | [File:Donkey in Clovelly, North Devon, England.jpg](https://commons.wikimedia.org/wiki/File:Donkey_in_Clovelly,_North_Devon,_England.jpg) | Adrian Pingstone | Public domain |
| `dragonfly.jpg` | [File:Red grasshawk (Neurothemis fluctuans) male Phuket 2.jpg](https://commons.wikimedia.org/wiki/File:Red_grasshawk_(Neurothemis_fluctuans)_male_Phuket_2.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `duck.webp` | [File:Anas platyrhynchos (Male) in Locarno 6.jpg](https://commons.wikimedia.org/wiki/File:Anas_platyrhynchos_(Male)_in_Locarno_6.jpg) | Commonists | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `eagle.webp` | [File:Bald Eagle Portrait.jpg](https://commons.wikimedia.org/wiki/File:Bald_Eagle_Portrait.jpg) | Saffron Blaze | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `earwig.webp` | [File:European Earwig - Flickr - treegrow.jpg](https://commons.wikimedia.org/wiki/File:European_Earwig_-_Flickr_-_treegrow.jpg) | Katja Schulz from Washington, D. C., USA | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) (cropped, resized) |
| `echidna.jpg` | [File:Short-beaked echidna in ANBG.jpg](https://commons.wikimedia.org/wiki/File:Short-beaked_echidna_in_ANBG.jpg) | Gunjan Pandey | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `eel.jpg` | [File:New Zealand longfin eel (Anguilla dieffenbachii) Piha.jpg](https://commons.wikimedia.org/wiki/File:New_Zealand_longfin_eel_(Anguilla_dieffenbachii)_Piha.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `elephant.webp` | [File:African elephant (Loxodonta africana) 2.jpg](https://commons.wikimedia.org/wiki/File:African_elephant_(Loxodonta_africana)_2.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `elk.jpg` | [File:Jasper.Wapiti-Hirsch.P1033401.jpg](https://commons.wikimedia.org/wiki/File:Jasper.Wapiti-Hirsch.P1033401.jpg) | Membeth | [CC0](http://creativecommons.org/publicdomain/zero/1.0/deed.en) |
| `emu.jpg` | [File:Emu 1 - Tidbinbilla.jpg](https://commons.wikimedia.org/wiki/File:Emu_1_-_Tidbinbilla.jpg) | JJ Harrison ( https://www.jjharrison.com.au/ ) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `falcon.jpg` | [File:Eurasian hobby (Falco subbuteo) by Shantanu Kuveskar.jpg](https://commons.wikimedia.org/wiki/File:Eurasian_hobby_(Falco_subbuteo)_by_Shantanu_Kuveskar.jpg) | Shantanu Kuveskar | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `ferret.png` | [File:Ferret 2008.png](https://commons.wikimedia.org/wiki/File:Ferret_2008.png) | Alfredo Gutiérrez | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `firefly.jpg` | [File:Photuris lucicrescens.jpg](https://commons.wikimedia.org/wiki/File:Photuris_lucicrescens.jpg) | Bruce Marlin | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) |
| `flamingo.jpg` | [File:Flamingos Laguna Colorada.jpg](https://commons.wikimedia.org/wiki/File:Flamingos_Laguna_Colorada.jpg) | Valdiney Pimenta | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `flea.webp` | [File:Ctenocephalides felis ZSM.jpg](https://commons.wikimedia.org/wiki/File:Ctenocephalides_felis_ZSM.jpg) | Katja ZSM | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `fly.webp` | [File:Musca domestica September 2007-1.jpg](https://commons.wikimedia.org/wiki/File:Musca_domestica_September_2007-1.jpg) | Alvesgaspar | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `fox.jpg` | [File:Vulpes vulpes ssp fulvus.jpg](https://commons.wikimedia.org/wiki/File:Vulpes_vulpes_ssp_fulvus.jpg) | Joanne Redwood | [CC0](http://creativecommons.org/publicdomain/zero/1.0/deed.en) |
| `frog.webp` | [File:Marsh frog (Pelophylax ridibundus).jpg](https://commons.wikimedia.org/wiki/File:Marsh_frog_(Pelophylax_ridibundus).jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `gazelle.jpg` | [File:Chinkara - Shreeram M V - Bikaner.jpg](https://commons.wikimedia.org/wiki/File:Chinkara_-_Shreeram_M_V_-_Bikaner.jpg) | Mvshreeram | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `gecko.jpg` | [File:Phelsuma l. laticauda.jpg](https://commons.wikimedia.org/wiki/File:Phelsuma_l._laticauda.jpg) | Jurriaan Schulman | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `gerbil.jpg` | [File:Meriones unguiculatus (wild).jpg](https://commons.wikimedia.org/wiki/File:Meriones_unguiculatus_(wild).jpg) | Alastair Rae from London, United Kingdom | Public domain |
| `gibbon.jpg` | [File:Hylobates lar - Kaeng Krachan WB.jpg](https://commons.wikimedia.org/wiki/File:Hylobates_lar_-_Kaeng_Krachan_WB.jpg) | JJ Harrison | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |
| `gila_monster.webp` | [File:Gila-Krustenechse in Arizona.jpg](https://commons.wikimedia.org/wiki/File:Gila-Krustenechse_in_Arizona.jpg) | MonsterDoc | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `giraffe.webp` | [File:Giraffa camelopardalis rothschildi qtl2.jpg](https://commons.wikimedia.org/wiki/File:Giraffa_camelopardalis_rothschildi_qtl2.jpg) | Quartl | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `goat.jpg` | [File:Hausziege 04.jpg](https://commons.wikimedia.org/wiki/File:Hausziege_04.jpg) | Kuebi = Armin Kübelbeck | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `goldcrest.jpg` | [File:Goldcrest 1.jpg](https://commons.wikimedia.org/wiki/File:Goldcrest_1.jpg) | Francis C. Franklin | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `goldfish.jpg` | [File:Gold fish1.jpg](https://commons.wikimedia.org/wiki/File:Gold_fish1.jpg) | לינה אבוגוש | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `goose.jpg` | [File:Anser anser 1 (Piotr Kuczynski) (cropped).jpg](https://commons.wikimedia.org/wiki/File:Anser_anser_1_(Piotr_Kuczynski)_(cropped).jpg) | Piotr Kuczynski | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `gorilla.jpg` | [File:Gorille des plaines de l'ouest à l'Espace Zoologique.jpg](https://commons.wikimedia.org/wiki/File:Gorille_des_plaines_de_l'ouest_%C3%A0_l'Espace_Zoologique.jpg) | Thurundir | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `grasshopper.jpg` | [File:American Bird Grasshopper.jpg](https://commons.wikimedia.org/wiki/File:American_Bird_Grasshopper.jpg) | http://www.birdphotos.com | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |
| `guinea_pig.jpg` | [File:George the amazing guinea pig.jpg](https://commons.wikimedia.org/wiki/File:George_the_amazing_guinea_pig.jpg) | Plath81 (photographed by their father) | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `hamster.webp` | [File:Golden hamster front 1.jpg](https://commons.wikimedia.org/wiki/File:Golden_hamster_front_1.jpg) | Adamjennison111 at English Wikipedia | [CC BY 2.5](https://creativecommons.org/licenses/by/2.5) (cropped, resized) |
| `hare.jpg` | [File:Scrub Hare (Lepus saxatilis) close-up (30544290256) (2).jpg](https://commons.wikimedia.org/wiki/File:Scrub_Hare_(Lepus_saxatilis)_close-up_(30544290256)_(2).jpg) | Bernard DUPONT from FRANCE | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `hawk.jpg` | [File:Northern Goshawk ad M2.jpg](https://commons.wikimedia.org/wiki/File:Northern_Goshawk_ad_M2.jpg) | Norbert Kenntner, Berlin | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `hedgehog.jpg` | [File:Igel.JPG](https://commons.wikimedia.org/wiki/File:Igel.JPG) | Gibe | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `hen.jpg` | [File:Male and female chicken sitting together.jpg](https://commons.wikimedia.org/wiki/File:Male_and_female_chicken_sitting_together.jpg) (cropped) | Andrei Niemimäki from Turku, Finland | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `heron.webp` | [File:Ardea cinerea qtl3.jpg](https://commons.wikimedia.org/wiki/File:Ardea_cinerea_qtl3.jpg) | Quartl | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `hippopotamus.jpg` | [File:Portrait Hippopotamus in the water.jpg](https://commons.wikimedia.org/wiki/File:Portrait_Hippopotamus_in_the_water.jpg) | Muhammad Mahdi Karim | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `hornet.webp` | [File:Vespa crabro - Île-d'Arz - 2023-08-16 - INPN obs 855069 - 20230816 212941.jpg](https://commons.wikimedia.org/wiki/File:Vespa_crabro_-_%C3%8Ele-d%27Arz_-_2023-08-16_-_INPN_obs_855069_-_20230816_212941.jpg) | Pierebean | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `horse.webp` | [File:A cheval en estivage près de l'Ar du Tsan DSC 0785 (51407425426).jpg](https://commons.wikimedia.org/wiki/File:A_cheval_en_estivage_pr%C3%A8s_de_l%27Ar_du_Tsan_DSC_0785_(51407425426).jpg) | Pierre-Marie Epiney | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) (cropped, resized) |
| `hummingbird.webp` | [File:Garden emerald (Chlorostilbon assimilis) male in flight.jpg](https://commons.wikimedia.org/wiki/File:Garden_emerald_(Chlorostilbon_assimilis)_male_in_flight.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `hyena.webp` | [File:Sitting Spotted Hyena Luangwa Jul23 A7C 06239.jpg](https://commons.wikimedia.org/wiki/File:Sitting_Spotted_Hyena_Luangwa_Jul23_A7C_06239.jpg) | Timothy A. Gonsalves | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `ibex.webp` | [File:Alpensteinbock Capra ibex-0801.jpg](https://commons.wikimedia.org/wiki/File:Alpensteinbock_Capra_ibex-0801.jpg) | Isiwal | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `iguana.jpg` | [File:Green Iguana In Florida.jpg](https://commons.wikimedia.org/wiki/File:Green_Iguana_In_Florida.jpg) | Ajoshi54 | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `jackal.webp` | [File:135 Black-backed jackal hunting for food at Cape cross Photo by Giles Laurent.jpg](https://commons.wikimedia.org/wiki/File:135_Black-backed_jackal_hunting_for_food_at_Cape_cross_Photo_by_Giles_Laurent.jpg) | Giles Laurent | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `jaguar.jpg` | [File:Standing jaguar.jpg](https://commons.wikimedia.org/wiki/File:Standing_jaguar.jpg) | USFWS | Public domain |
| `jellyfish.jpg` | [File:Jelly cc11.jpg](https://commons.wikimedia.org/wiki/File:Jelly_cc11.jpg) | Dan90266 | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `kangaroo.jpg` | [File:Forester kangaroo (Macropus giganteus tasmaniensis) juvenile hopping Esk Valley.jpg](https://commons.wikimedia.org/wiki/File:Forester_kangaroo_(Macropus_giganteus_tasmaniensis)_juvenile_hopping_Esk_Valley.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `kingfisher.jpg` | [File:Alcedo azurea - Julatten.jpg](https://commons.wikimedia.org/wiki/File:Alcedo_azurea_-_Julatten.jpg) | JJ Harrison ( https://www.jjharrison.com.au/ ) | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |
| `kiwi_bird.jpg` | [File:TeTuatahianui.jpg](https://commons.wikimedia.org/wiki/File:TeTuatahianui.jpg) | Maungatautari Ecological Island Trust | Public domain |
| `koala.jpg` | [File:Koala climbing tree.jpg](https://commons.wikimedia.org/wiki/File:Koala_climbing_tree.jpg) | Diliff | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `komodo_dragon.webp` | [File:Varanus komodoensis, Komodo Island, Indonesia, 20250822 1319 2756.jpg](https://commons.wikimedia.org/wiki/File:Varanus_komodoensis,_Komodo_Island,_Indonesia,_20250822_1319_2756.jpg) | Jakub Hałun | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) (cropped, resized) |
| `ladybird.jpg` | [File:Coccinella-septempunctata-15-fws.jpg](https://commons.wikimedia.org/wiki/File:Coccinella-septempunctata-15-fws.jpg) | Francisco Welter-Schultes | [CC0](http://creativecommons.org/publicdomain/zero/1.0/deed.en) |
| `lemming.jpg` | [File:Tunturisopuli Lemmus Lemmus.jpg](https://commons.wikimedia.org/wiki/File:Tunturisopuli_Lemmus_Lemmus.jpg) | Argus fin | Public domain |
| `lemur.webp` | [File:Erfurt - Thüringer Zoopark - Lemur catta.jpg](https://commons.wikimedia.org/wiki/File:Erfurt_-_Th%C3%BCringer_Zoopark_-_Lemur_catta.jpg) | H. Zell | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `leopard.jpg` | [File:African leopard male (cropped).jpg](https://commons.wikimedia.org/wiki/File:African_leopard_male_(cropped).jpg) | Sumeet Moghe | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `lion.jpg` | [File:020 The lion king Snyggve in the Serengeti National Park Photo by Giles Laurent.jpg](https://commons.wikimedia.org/wiki/File:020_The_lion_king_Snyggve_in_the_Serengeti_National_Park_Photo_by_Giles_Laurent.jpg) | Giles Laurent | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `lizard.webp` | [File:Lacerta agilis male 2014 G2.jpg](https://commons.wikimedia.org/wiki/File:Lacerta_agilis_male_2014_G2.jpg) | George Chernilevsky | Public domain (cropped, resized) |
| `llama.webp` | [File:Llama on Machu Picchu.jpg](https://commons.wikimedia.org/wiki/File:Llama_on_Machu_Picchu.jpg) | Alexandre Buisse ( Nattfodd ) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `lobster.jpg` | [File:KreeftbijDenOsse.jpg](https://commons.wikimedia.org/wiki/File:KreeftbijDenOsse.jpg) | Bart Braun | Public domain |
| `lynx.webp` | [File:Lynx lurking in grass.jpg](https://commons.wikimedia.org/wiki/File:Lynx_lurking_in_grass.jpg) | Dawidovsky | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) (cropped, resized) |
| `macaw.webp` | [File:Arara canindé - Ara ararauna.jpg](https://commons.wikimedia.org/wiki/File:Arara_canind%C3%A9_-_Ara_ararauna.jpg) | Renato Augusto Martins | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `magpie.jpg` | [File:Pica pica - Compans Caffarelli - 2012-03-16.jpg](https://commons.wikimedia.org/wiki/File:Pica_pica_-_Compans_Caffarelli_-_2012-03-16.jpg) | Pierre-Selim | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `manatee.jpg` | [File:Underwater photography on endangered mammal manatee.jpg](https://commons.wikimedia.org/wiki/File:Underwater_photography_on_endangered_mammal_manatee.jpg) | Ramos Keith, U.S. Fish and Wildlife Service | Public domain |
| `mandrill.jpg` | [File:Mandrill Albert September 2015 Zoo Berlin (2).jpg](https://commons.wikimedia.org/wiki/File:Mandrill_Albert_September_2015_Zoo_Berlin_(2).jpg) | Katma0601 | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `manta_ray.jpg` | [File:Dharavandhoo Thila - Manata Black Pearl.JPG](https://commons.wikimedia.org/wiki/File:Dharavandhoo_Thila_-_Manata_Black_Pearl.JPG) | Shiyam ElkCloner | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `marmoset.webp` | [File:Callithrix (Callithrix) jacchus1.jpg](https://commons.wikimedia.org/wiki/File:Callithrix_(Callithrix)_jacchus1.jpg) | Evaldo Resende | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `meerkat.jpg` | [File:Meerkat (Suricata suricatta) Tswalu.jpg](https://commons.wikimedia.org/wiki/File:Meerkat_(Suricata_suricatta)_Tswalu.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `mole_animal.webp` | [File:Mol 3.jpg](https://commons.wikimedia.org/wiki/File:Mol_3.jpg) | Dieder Plu | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `mongoose.webp` | [File:Mungos mungo qtl1.jpg](https://commons.wikimedia.org/wiki/File:Mungos_mungo_qtl1.jpg) | Quartl | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `monkey.jpg` | [File:BrownSpiderMonkey (edit2).jpg](https://commons.wikimedia.org/wiki/File:BrownSpiderMonkey_(edit2).jpg) | http://www.birdphotos.com, edit by Fir0002 | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `moose.jpg` | [File:Alaska moose.jpg](https://commons.wikimedia.org/wiki/File:Alaska_moose.jpg) | Paxson Woelber | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `mosquito.webp` | [File:Culex pipiens.jpg](https://commons.wikimedia.org/wiki/File:Culex_pipiens.jpg) | Jedesto | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `moth.jpg` | [File:Autographa gamma en Trachelospermum jasminoides - 02.jpg](https://commons.wikimedia.org/wiki/File:Autographa_gamma_en_Trachelospermum_jasminoides_-_02.jpg) | Carlos Delgado | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `mouse.jpg` | [File:Mouse white background.jpg](https://commons.wikimedia.org/wiki/File:Mouse_white_background.jpg) | Unknown author Unknown author (original) / Ilmari Karonen (editing) | Public domain |
| `mule.jpg` | [File:Momo 260905.jpg](https://commons.wikimedia.org/wiki/File:Momo_260905.jpg) | Iván Salvía (assumed by Wikimedia Commons) | Public domain |
| `narwhal.webp` | [File:Нарвал в российской Арктике.jpg](https://commons.wikimedia.org/wiki/File:%D0%9D%D0%B0%D1%80%D0%B2%D0%B0%D0%BB_%D0%B2_%D1%80%D0%BE%D1%81%D1%81%D0%B8%D0%B9%D1%81%D0%BA%D0%BE%D0%B9_%D0%90%D1%80%D0%BA%D1%82%D0%B8%D0%BA%D0%B5.jpg) | пресс-служба ПАО "Газпром нефть" | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `newt.webp` | [File:Bergmolch Alpenmolch Ichthyosaura alpestris.jpg](https://commons.wikimedia.org/wiki/File:Bergmolch_Alpenmolch_Ichthyosaura_alpestris.jpg) | Holger Krisp | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) (cropped, resized) |
| `nightingale.jpg` | [File:Luscinia megarhynchos - Common nightingale - Nachtegaal (cropped).jpg](https://commons.wikimedia.org/wiki/File:Luscinia_megarhynchos_-_Common_nightingale_-_Nachtegaal_(cropped).jpg) | Warrieboy | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `ocelot.jpg` | [File:016 Ocelot in Encontro das Águas State Park Photo by Giles Laurent.jpg](https://commons.wikimedia.org/wiki/File:016_Ocelot_in_Encontro_das_%C3%81guas_State_Park_Photo_by_Giles_Laurent.jpg) | Giles Laurent | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `octopus.jpg` | [File:Octopus2.jpg](https://commons.wikimedia.org/wiki/File:Octopus2.jpg) | albert kok | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `okapi.jpg` | [File:Saint-Aignan (Loir-et-Cher). Okapi.jpg](https://commons.wikimedia.org/wiki/File:Saint-Aignan_(Loir-et-Cher)._Okapi.jpg) | Daniel Jolivet | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `opossum.webp` | [File:Didelphis virginiana westerncanada20072.jpg](https://commons.wikimedia.org/wiki/File:Didelphis_virginiana_westerncanada20072.jpg) | Drcyrus | [CC BY-SA 2.1 au](https://creativecommons.org/licenses/by-sa/2.1/au/deed.en) (cropped, resized) |
| `orangutan.jpg` | [File:Orang Utan, Semenggok Forest Reserve, Sarawak, Borneo, Malaysia.JPG](https://commons.wikimedia.org/wiki/File:Orang_Utan,_Semenggok_Forest_Reserve,_Sarawak,_Borneo,_Malaysia.JPG) | Eleifert | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `orca.jpg` | [File:Killerwhales jumping.jpg](https://commons.wikimedia.org/wiki/File:Killerwhales_jumping.jpg) | Robert Pittman | Public domain |
| `ostrich.webp` | [File:Avestruz de cuello azul (Struthio camelus australis), cabo de Buena Esparanza, Sudáfrica, 2018-07-23, DD 87.jpg](https://commons.wikimedia.org/wiki/File:Avestruz_de_cuello_azul_(Struthio_camelus_australis),_cabo_de_Buena_Esparanza,_Sud%C3%A1frica,_2018-07-23,_DD_87.jpg) | Diego Delso | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `otter.jpg` | [File:Fischotter, Lutra Lutra.JPG](https://commons.wikimedia.org/wiki/File:Fischotter,_Lutra_Lutra.JPG) | Bernard Landgraf | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `owl.jpg` | [File:Bubo bubo sibiricus - 01.JPG](https://commons.wikimedia.org/wiki/File:Bubo_bubo_sibiricus_-_01.JPG) | Carlos Delgado | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `panda.jpg` | [File:Grosser Panda.JPG](https://commons.wikimedia.org/wiki/File:Grosser_Panda.JPG) | J. Patrick Fischer | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `pangolin.webp` | [File:Manis javanica 544775179.jpg](https://commons.wikimedia.org/wiki/File:Manis_javanica_544775179.jpg) | Ian Dugdale | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) (cropped, resized) |
| `panther.webp` | [File:Black Panther.JPG](https://commons.wikimedia.org/wiki/File:Black_Panther.JPG) | Rute Martins of Leoa's Photography ( www.leoa.co.za ) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `parrot.jpg` | [File:Rainbow lorikeet (Trichoglossus moluccanus moluccanus) Sydney.jpg](https://commons.wikimedia.org/wiki/File:Rainbow_lorikeet_(Trichoglossus_moluccanus_moluccanus)_Sydney.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `peacock.jpg` | [File:Peacock Plumage.jpg](https://commons.wikimedia.org/wiki/File:Peacock_Plumage.jpg) | Jatin Sindhu | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `pelican.jpg` | [File:Pelikan Walvis Bay.jpg](https://commons.wikimedia.org/wiki/File:Pelikan_Walvis_Bay.jpg) | Rui Ornelas from Lisboa, Portugal | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `penguin.jpg` | [File:Aptenodytes forsteri -Snow Hill Island, Antarctica -adults and juvenile-8.jpg](https://commons.wikimedia.org/wiki/File:Aptenodytes_forsteri_-Snow_Hill_Island,_Antarctica_-adults_and_juvenile-8.jpg) | Ian Duffy from UK | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `pig.webp` | [File:PigExtensive2.jpg](https://commons.wikimedia.org/wiki/File:PigExtensive2.jpg) | Audrius Meskauskas | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) (cropped, resized) |
| `pigeon.webp` | [File:Rock Dove (Columba livia), Raikot, Diamer, Gilgit-Baltistan, Pakistan (53928392228).jpg](https://commons.wikimedia.org/wiki/File:Rock_Dove_(Columba_livia),_Raikot,_Diamer,_Gilgit-Baltistan,_Pakistan_(53928392228).jpg) | Birds of Gilgit-Baltistan from Aliabad, Hunza, Pakistan | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) (cropped, resized) |
| `platypus.webp` | [File:Duck-billed platypus (Ornithorhynchus anatinus) surfacing Scottsdale.jpg](https://commons.wikimedia.org/wiki/File:Duck-billed_platypus_(Ornithorhynchus_anatinus)_surfacing_Scottsdale.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `polar_bear.jpg` | [File:Polar Bear - Alaska (cropped).jpg](https://commons.wikimedia.org/wiki/File:Polar_Bear_-_Alaska_(cropped).jpg) | Alan Wilson | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `porcupine.webp` | [File:JezozwierzIndyjski.jpg](https://commons.wikimedia.org/wiki/File:JezozwierzIndyjski.jpg) | Krzysztof Kozlowski | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `praying_mantis.jpg` | [File:Mantis (European).jpg](https://commons.wikimedia.org/wiki/File:Mantis_(European).jpg) | Mihai C. Popa | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `pronghorn.jpg` | [File:Antilocapra americana.jpg](https://commons.wikimedia.org/wiki/File:Antilocapra_americana.jpg) | www.naturespicsonline.com | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `pufferfish.webp` | [File:CIMG3008 White Spotted Puffer at Ros Mo (2695317182).jpg](https://commons.wikimedia.org/wiki/File:CIMG3008_White_Spotted_Puffer_at_Ros_Mo_(2695317182).jpg) | Tim Sheerman-Chase | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) (cropped, resized) |
| `puffin.jpg` | [File:Papageitaucher Fratercula arctica.jpg](https://commons.wikimedia.org/wiki/File:Papageitaucher_Fratercula_arctica.jpg) | Richard Bartz | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `python_genus.webp` | [File:Python Royal.JPG](https://commons.wikimedia.org/wiki/File:Python_Royal.JPG) | Clément Bardot | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `rabbit.jpg` | [File:Oryctolagus cuniculus Rcdo.jpg](https://commons.wikimedia.org/wiki/File:Oryctolagus_cuniculus_Rcdo.jpg) | JM Ligero Loarte | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |
| `raccoon.jpg` | [File:Raccoon in Central Park (35264).jpg](https://commons.wikimedia.org/wiki/File:Raccoon_in_Central_Park_(35264).jpg) | Rhododendrites | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `rat.jpg` | [File:Brown Rat (Rattus norvegicus).jpg](https://commons.wikimedia.org/wiki/File:Brown_Rat_(Rattus_norvegicus).jpg) | Dunpharlain | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `rattlesnake.jpg` | [File:Crotalus cerastes mesquite springs CA-2.jpg](https://commons.wikimedia.org/wiki/File:Crotalus_cerastes_mesquite_springs_CA-2.jpg) | derivative work: Victorrocha ( talk · contribs ) Crotalus_cerastes_mesquite_springs_CA.JPG : Tigerhawkvok ( talk · contribs ) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `raven.jpg` | [File:3782 Common Raven in flight.jpg](https://commons.wikimedia.org/wiki/File:3782_Common_Raven_in_flight.jpg) | Copetersen www.copetersen.com | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `reindeer.jpg` | [File:Reinbukken på frisk grønt beite. - panoramio.jpg](https://commons.wikimedia.org/wiki/File:Reinbukken_p%C3%A5_frisk_gr%C3%B8nt_beite._-_panoramio.jpg) | Are G Nilsen | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `rhinoceros.webp` | [File:081 White rhinoceros (male) in the Kalahari Desert of Namibia Photo by Giles Laurent.jpg](https://commons.wikimedia.org/wiki/File:081_White_rhinoceros_(male)_in_the_Kalahari_Desert_of_Namibia_Photo_by_Giles_Laurent.jpg) | Giles Laurent | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `robin.jpg` | [File:Erithacus rubecula with cocked head.jpg](https://commons.wikimedia.org/wiki/File:Erithacus_rubecula_with_cocked_head.jpg) | Francis C. Franklin | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `rooster.webp` | [File:Barred rooster lifting one foot near Faial da Terra - 2026-05-27 - A6701474.jpg](https://commons.wikimedia.org/wiki/File:Barred_rooster_lifting_one_foot_near_Faial_da_Terra_-_2026-05-27_-_A6701474.jpg) | Norbert Nagel | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `salamander.jpg` | [File:SpottedSalamander.jpg](https://commons.wikimedia.org/wiki/File:SpottedSalamander.jpg) | Camazine at English Wikipedia ) (Scott Camazine web.mac.com/camazine) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `salmon.jpg` | [File:Salmo salar.jpg](https://commons.wikimedia.org/wiki/File:Salmo_salar.jpg) | Knepp, Timothy | Public domain |
| `scorpion.jpg` | [File:Scorpion Photograph By Shantanu Kuveskar.jpg](https://commons.wikimedia.org/wiki/File:Scorpion_Photograph_By_Shantanu_Kuveskar.jpg) | Shantanu Kuveskar | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `sea_lion.webp` | [File:California sea lion in La Jolla (70568).jpg](https://commons.wikimedia.org/wiki/File:California_sea_lion_in_La_Jolla_(70568).jpg) | Rhododendrites | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `seagull.jpg` | [File:Herring Gull (Larus argentatus), Brighton, England.JPG](https://commons.wikimedia.org/wiki/File:Herring_Gull_(Larus_argentatus),_Brighton,_England.JPG) | Beata May | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `seahorse.jpg` | [File:Hippocampus hippocampus (on Ascophyllum nodosum).jpg](https://commons.wikimedia.org/wiki/File:Hippocampus_hippocampus_(on_Ascophyllum_nodosum).jpg) | Hans Hillewaert | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `seal.webp` | [File:Common seal (Phoca vitulina).jpg](https://commons.wikimedia.org/wiki/File:Common_seal_(Phoca_vitulina).jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `serval.png` | [File:Servalcropped.png](https://commons.wikimedia.org/wiki/File:Servalcropped.png) | Diego Delso | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `shark.jpg` | [File:Corl0207 (28225976491).jpg](https://commons.wikimedia.org/wiki/File:Corl0207_(28225976491).jpg) | NOAA Photo Library | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `sheep.webp` | [File:DSC 0137sheep and wool 2017 batch 2.jpg](https://commons.wikimedia.org/wiki/File:DSC_0137sheep_and_wool_2017_batch_2.jpg) | lwolfartist | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) (cropped, resized) |
| `shrew.webp` | [File:Crocidura-russula-05-fws.jpg](https://commons.wikimedia.org/wiki/File:Crocidura-russula-05-fws.jpg) | Francisco Welter-Schultes | [CC0](http://creativecommons.org/publicdomain/zero/1.0/deed.en) (cropped, resized) |
| `shrimp.webp` | [File:Cleaner shrimp - Monterey Bay Aquarium - DSC07218.JPG](https://commons.wikimedia.org/wiki/File:Cleaner_shrimp_-_Monterey_Bay_Aquarium_-_DSC07218.JPG) | Daderot | [CC0](http://creativecommons.org/publicdomain/zero/1.0/deed.en) (cropped, resized) |
| `skunk.webp` | [File:Skunk about to spray.jpg](https://commons.wikimedia.org/wiki/File:Skunk_about_to_spray.jpg) | Wallace Keck | Public domain (cropped, resized) |
| `sloth.jpg` | [File:Bicho-preguiça 3.jpg](https://commons.wikimedia.org/wiki/File:Bicho-pregui%C3%A7a_3.jpg) | Daniella Maraschiello | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `slug.webp` | [File:Arion rufus, Tallinn Botanic Garden.jpg](https://commons.wikimedia.org/wiki/File:Arion_rufus,_Tallinn_Botanic_Garden.jpg) | Shuvaev | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) (cropped, resized) |
| `snail.jpg` | [File:Snail.jpg](https://commons.wikimedia.org/wiki/File:Snail.jpg) | Geierunited | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `snake.jpg` | [File:Trimeresurus sabahi fucatus, Banded pit viper - Takua Pa District, Phang-nga Province (46710893582).jpg](https://commons.wikimedia.org/wiki/File:Trimeresurus_sabahi_fucatus,_Banded_pit_viper_-_Takua_Pa_District,_Phang-nga_Province_(46710893582).jpg) | Rushenb | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `snow_leopard.jpg` | [File:Irbis4.JPG](https://commons.wikimedia.org/wiki/File:Irbis4.JPG) | Irbis1983 | Public domain |
| `sparrow.jpg` | [File:House sparrow male in Prospect Park (53532).jpg](https://commons.wikimedia.org/wiki/File:House_sparrow_male_in_Prospect_Park_(53532).jpg) | Rhododendrites | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `spider.webp` | [File:Araneus diadematus, Livorno 1.JPG](https://commons.wikimedia.org/wiki/File:Araneus_diadematus,_Livorno_1.JPG) | Lucarelli | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `squid.jpg` | [File:Sepioteuthis sepioidea (Caribbean Reef Squid).jpg](https://commons.wikimedia.org/wiki/File:Sepioteuthis_sepioidea_(Caribbean_Reef_Squid).jpg) | Nhobgood Nick Hobgood | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `squirrel.webp` | [File:Red squirrel (21813).jpg](https://commons.wikimedia.org/wiki/File:Red_squirrel_(21813).jpg) | Rhododendrites | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `starfish.webp` | [File:Estrella de mar (Hacelia attenuata), Cabo de Palos, España, 2022-07-15, DD 25.jpg](https://commons.wikimedia.org/wiki/File:Estrella_de_mar_(Hacelia_attenuata),_Cabo_de_Palos,_Espa%C3%B1a,_2022-07-15,_DD_25.jpg) | Diego Delso | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `stingray.jpg` | [File:SStringray.jpg](https://commons.wikimedia.org/wiki/File:SStringray.jpg) | Wrtiii3644 at English Wikipedia | Public domain |
| `stoat.jpg` | [File:Røyskatt (Mustela erminea erminea), Lista, Norway.jpg](https://commons.wikimedia.org/wiki/File:R%C3%B8yskatt_(Mustela_erminea_erminea),_Lista,_Norway.jpg) | Marton Berntsen , crop by User:MPF | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `stork.jpg` | [File:Ringed white stork.jpg](https://commons.wikimedia.org/wiki/File:Ringed_white_stork.jpg) | Soloneying | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `swan.jpg` | [File:Mute Swan Emsworth2.JPG](https://commons.wikimedia.org/wiki/File:Mute_Swan_Emsworth2.JPG) | Geni | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `tapir.webp` | [File:Tapirus indicus 114713925.jpg](https://commons.wikimedia.org/wiki/File:Tapirus_indicus_114713925.jpg) | Jan Ebr | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) (cropped, resized) |
| `tarantula.jpg` | [File:Brachypelma vagans p1.jpg](https://commons.wikimedia.org/wiki/File:Brachypelma_vagans_p1.jpg) | Carlos Valenzuela Montuy | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `tarsier.jpg` | [File:Philippine tarsier (Carlito syrichta fraterculus) Bohol 2.jpg](https://commons.wikimedia.org/wiki/File:Philippine_tarsier_(Carlito_syrichta_fraterculus)_Bohol_2.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `tasmanian_devil.jpg` | [File:Sarcophilus harrisii taranna.jpg](https://commons.wikimedia.org/wiki/File:Sarcophilus_harrisii_taranna.jpg) | JJ Harrison ( https://www.jjharrison.com.au/ ) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `termite.jpg` | [File:Coptotermes formosanus shiraki USGov k8204-7.jpg](https://commons.wikimedia.org/wiki/File:Coptotermes_formosanus_shiraki_USGov_k8204-7.jpg) | Photo by Scott Bauer. | Public domain |
| `tick.webp` | [File:Gemeiner Holzbock - Ixodes ricinus - 3327.jpg](https://commons.wikimedia.org/wiki/File:Gemeiner_Holzbock_-_Ixodes_ricinus_-_3327.jpg) | Amada44 | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `tiger.jpg` | [File:Bengal tiger (Panthera tigris tigris) female 3 crop.jpg](https://commons.wikimedia.org/wiki/File:Bengal_tiger_(Panthera_tigris_tigris)_female_3_crop.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `toad.webp` | [File:Bufo bufo 03-clean.jpg](https://commons.wikimedia.org/wiki/File:Bufo_bufo_03-clean.jpg) | Kuebi = Armin Kübelbeck | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `tortoise.jpg` | [File:A. gigantea Aldabra Giant Tortoise.jpg](https://commons.wikimedia.org/wiki/File:A._gigantea_Aldabra_Giant_Tortoise.jpg) | Childzy at en.wikipedia | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `toucan.webp` | [File:006 Toco toucan in Encontro das Águas State Park Photo by Giles Laurent.jpg](https://commons.wikimedia.org/wiki/File:006_Toco_toucan_in_Encontro_das_%C3%81guas_State_Park_Photo_by_Giles_Laurent.jpg) | Giles Laurent | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `tree_frog.jpg` | [File:Laubfrosch cropped.jpg](https://commons.wikimedia.org/wiki/File:Laubfrosch_cropped.jpg) | Christoph Leeb | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `tuna.webp` | [File:Atlantic Bluefin Tuna.jpg](https://commons.wikimedia.org/wiki/File:Atlantic_Bluefin_Tuna.jpg) | Jean Ogden Just Chaos Photography | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) (cropped, resized) |
| `turkey_bird.jpg` | [File:Male wild turkey (Meleagris gallopavo) strutting.jpg](https://commons.wikimedia.org/wiki/File:Male_wild_turkey_(Meleagris_gallopavo)_strutting.jpg) | Frank Schulenburg | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `turtle.webp` | [File:Tortuga verde (Chelonia mydas), San Pedro, Belice, 2025-12-17, DD 195.jpg](https://commons.wikimedia.org/wiki/File:Tortuga_verde_(Chelonia_mydas),_San_Pedro,_Belice,_2025-12-17,_DD_195.jpg) | Diego Delso | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `vole.jpg` | [File:Bank vole.jpg](https://commons.wikimedia.org/wiki/File:Bank_vole.jpg) | Original by Soebe , edited by Fashionslide | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `vulture.jpg` | [File:Gyps rueppellii -Nairobi National Park, Kenya-8-4c.jpg](https://commons.wikimedia.org/wiki/File:Gyps_rueppellii_-Nairobi_National_Park,_Kenya-8-4c.jpg) | Gyps_rueppellii_-Nairobi_National_Park,_Kenya-8.jpg : Jorge Láscar from Bogotá, Colombia derivative work: Snowmanradio ( talk ) | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `wallaby.jpg` | [File:Red necked wallaby444.jpg](https://commons.wikimedia.org/wiki/File:Red_necked_wallaby444.jpg) | User:benjamint444 | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `walrus.jpg` | [File:Walrus in the Russian Arctic National Park, Novaya Zemlya 2015-2.jpg](https://commons.wikimedia.org/wiki/File:Walrus_in_the_Russian_Arctic_National_Park,_Novaya_Zemlya_2015-2.jpg) | Nixette | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `warthog.jpg` | [File:Southern warthog (Phacochoerus africanus sundevallii) male.jpg](https://commons.wikimedia.org/wiki/File:Southern_warthog_(Phacochoerus_africanus_sundevallii)_male.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `wasp.jpg` | [File:Vespula germanica Richard Bartz.jpg](https://commons.wikimedia.org/wiki/File:Vespula_germanica_Richard_Bartz.jpg) | Richard Bartz , Munich aka Makro Freak | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) |
| `weasel.jpg` | [File:Mustela nivalis -British Wildlife Centre-4.jpg](https://commons.wikimedia.org/wiki/File:Mustela_nivalis_-British_Wildlife_Centre-4.jpg) | Keven Law | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `whale.webp` | [File:Humpback whale (Megaptera novaeangliae) calf Moorea.jpg](https://commons.wikimedia.org/wiki/File:Humpback_whale_(Megaptera_novaeangliae)_calf_Moorea.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `wildebeest.webp` | [File:Blue wildebeest (Connochaetes taurinus taurinus) male Namibia.jpg](https://commons.wikimedia.org/wiki/File:Blue_wildebeest_(Connochaetes_taurinus_taurinus)_male_Namibia.jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `wolf.jpg` | [File:Eurasian wolf 2.jpg](https://commons.wikimedia.org/wiki/File:Eurasian_wolf_2.jpg) | User:Mas3cf | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `wombat.jpg` | [File:Vombatus ursinus -Maria Island National Park.jpg](https://commons.wikimedia.org/wiki/File:Vombatus_ursinus_-Maria_Island_National_Park.jpg) | JJ Harrison | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `woodpecker.jpg` | [File:PileatedWoodpeckerFeedingonTree, crop.jpg](https://commons.wikimedia.org/wiki/File:PileatedWoodpeckerFeedingonTree,_crop.jpg) | Joshlaymon | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `worm.jpg` | [File:Regenwurm1.jpg](https://commons.wikimedia.org/wiki/File:Regenwurm1.jpg) | Michael Linnenbach | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `yak.jpg` | [File:Sarlyk Yak2.jpg](https://commons.wikimedia.org/wiki/File:Sarlyk_Yak2.jpg) | Alexandr frolov | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `zebra.webp` | [File:Burchell's zebra (Equus quagga burchellii).jpg](https://commons.wikimedia.org/wiki/File:Burchell%27s_zebra_(Equus_quagga_burchellii).jpg) | Charles J. Sharp | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |

## Dinosaurs (14 images)

<!-- app: group=dinos dir=dinos changes=cropped -->

Modern life restorations (paleoart), white margins trimmed.

| Local file | Source | Author | License |
|---|---|---|---|
| `allosaurus.jpg` | [File:Allosaurus Life Reconstruction.jpg](https://commons.wikimedia.org/wiki/File:Allosaurus_Life_Reconstruction.jpg) | Fred Wierum | CC BY 3.0 |
| `ankylosaurus.jpg` | [File:Ankylosaurus magniventris reconstruction nomargin.png](https://commons.wikimedia.org/wiki/File:Ankylosaurus_magniventris_reconstruction_nomargin.png) | Emily Willoughby (https://emilywilloughby.com), modified version | CC BY-SA 3.0 |
| `brachiosaurus.jpg` | [File:Brachiosaurus NT new.jpg](https://commons.wikimedia.org/wiki/File:Brachiosaurus_NT_new.jpg) | Nobu Tamura | CC BY-SA 4.0 |
| `brontosaurus.jpg` | [File:Brontosaurus NT small.jpg](https://commons.wikimedia.org/wiki/File:Brontosaurus_NT_small.jpg) | Nobu Tamura email: http://spinops.blogspot.com/ | CC BY-SA 4.0 |
| `compsognathus.jpg` | [File:Compsognathus Conty.png](https://commons.wikimedia.org/wiki/File:Compsognathus_Conty.png) | Conty | CC BY-SA 4.0 |
| `diplodocus.jpg` | [File:Diplodocus BW.jpg](https://commons.wikimedia.org/wiki/File:Diplodocus_BW.jpg) | Nobu Tamura (http://spinops.blogspot.com) | CC BY 3.0 |
| `iguanodon.jpg` | [File:Iguanodon paleoart 2025.png](https://commons.wikimedia.org/wiki/File:Iguanodon_paleoart_2025.png) | Sauroarchive | CC BY 4.0 |
| `pachycephalosaurus.jpg` | [File:Pachycephalosaurus Reconstruction transparent.png](https://commons.wikimedia.org/wiki/File:Pachycephalosaurus_Reconstruction_transparent.png) | Fred Wierum | CC BY-SA 4.0 |
| `parasaurolophus.jpg` | [File:Life reconstruction of Parasaurolophus walkeri.png](https://commons.wikimedia.org/wiki/File:Life_reconstruction_of_Parasaurolophus_walkeri.png) | Connor Ashbridge | CC BY-SA 4.0 |
| `spinosaurus.jpg` | [File:Spinosaurus aegyptiacus transparent.tif](https://commons.wikimedia.org/wiki/File:Spinosaurus_aegyptiacus_transparent.tif) | Stegotyranno | CC BY-SA 4.0 |
| `stegosaurus.jpg` | [File:Stegosaurus stenops Life Reconstruction.png](https://commons.wikimedia.org/wiki/File:Stegosaurus_stenops_Life_Reconstruction.png) | Fred Wierum | CC BY-SA 4.0 |
| `trex.jpg` | [File:Rjpalmer tyrannosaurusrex (white background)-mirror.jpg](https://commons.wikimedia.org/wiki/File:Rjpalmer_tyrannosaurusrex_(white_background)-mirror.jpg) | RJPalmerArt | CC BY-SA 4.0 |
| `triceratops.jpg` | [File:Triceratops4 NT small.jpg](https://commons.wikimedia.org/wiki/File:Triceratops4_NT_small.jpg) | Nobu Tamura email: http://spinops.blogspot.com/ http://paleoexhibit. | CC BY-SA 4.0 |
| `velociraptor.jpg` | [File:Fred Wierum Velociraptor.png](https://commons.wikimedia.org/wiki/File:Fred_Wierum_Velociraptor.png) | Fred Wierum | CC BY-SA 4.0 |

## Vehicles (18 images)

<!-- app: group=vehicles dir=vehicles changes=resized -->

| Local file | Source | Author | License |
|---|---|---|---|
| `ambulance.jpg` | [File:Ambulance in France 03.jpg](https://commons.wikimedia.org/wiki/File%3AAmbulance_in_France_03.jpg) | Dickelbers | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `bike.jpg` | [File:Left side of Flying Pigeon.jpg](https://commons.wikimedia.org/wiki/File:Left_side_of_Flying_Pigeon.jpg) | 齐健 from Peking, People's Republic of China | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `boat.jpg` | [File:Motorboat at Kankaria lake.JPG](https://commons.wikimedia.org/wiki/File:Motorboat_at_Kankaria_lake.JPG) | Kondicherry | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `bus.jpg` | [File:Iveco Urbanway 12 Hyb RATP.2.jpg](https://commons.wikimedia.org/wiki/File%3AIveco_Urbanway_12_Hyb_RATP.2.jpg) | Lodaï | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `car.jpg` | [File:Renault Clio R.S. Line (V) – f 17102021.jpg](https://commons.wikimedia.org/wiki/File%3ARenault_Clio_R.S._Line_%28V%29_%E2%80%93_f_17102021.jpg) | © M 93 | [CC BY-SA 3.0 de](https://creativecommons.org/licenses/by-sa/3.0/de/deed.en) |
| `car__2.jpg` | [File:2020 Peugeot 208 GT Line PureTech 1.2 Front.jpg](https://commons.wikimedia.org/wiki/File%3A2020_Peugeot_208_GT_Line_PureTech_1.2_Front.jpg) | Vauxford | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `crane_vehicle.jpg` | [File:20100225-Liebherr LTM 1200-5.jpg](https://commons.wikimedia.org/wiki/File:20100225-Liebherr_LTM_1200-5.jpg) | © 2010 K. Krallis, SV1XV | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `excavator.jpg` | [File:Excavator Postiguet Beach 2.jpg](https://commons.wikimedia.org/wiki/File:Excavator_Postiguet_Beach_2.jpg) | kallerna | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `fire_truck.jpg` | [File:Fourgon Pompe Tonne.JPG](https://commons.wikimedia.org/wiki/File%3AFourgon_Pompe_Tonne.JPG) | Arnaud Lambert | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `helicopter.jpg` | [File:F-ZBPH - Eurocopter EC145 - Sécurité Civile.jpg](https://commons.wikimedia.org/wiki/File%3AF-ZBPH_-_Eurocopter_EC145_-_S%C3%A9curit%C3%A9_Civile.jpg) | Jorge Martyukov | CC0 (cropped, resized) |
| `motorcycle.jpg` | [File:2023 Honda CBR650R Standard.jpg](https://commons.wikimedia.org/wiki/File%3A2023_Honda_CBR650R_Standard.jpg) | Chanokchon | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `plane.webp` | [File:A380 F-WWEA LEGT 2.jpg](https://commons.wikimedia.org/wiki/File:A380_F-WWEA_LEGT_2.jpg) | Keta | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) (cropped, resized) |
| `police.jpg` | [File:Citroen C8 French Police.jpg](https://commons.wikimedia.org/wiki/File%3ACitroen_C8_French_Police.jpg) | crash71100 | CC0 (cropped, resized) |
| `rocket.jpg` | [File:James Webb Space Telescope Launch (NHQ202112250015).jpg](https://commons.wikimedia.org/wiki/File%3AJames_Webb_Space_Telescope_Launch_%28NHQ202112250015%29.jpg) | Bill Ingalls / NASA | Public domain (cropped, resized) |
| `ship.jpg` | [File:Containerterminal Altenwerder (Hamburg-Altenwerder).Iris Bolten.4.phb.ajb.jpg](https://commons.wikimedia.org/wiki/File:Containerterminal_Altenwerder_(Hamburg-Altenwerder).Iris_Bolten.4.phb.ajb.jpg) | Ajepbah | [CC BY-SA 3.0 de](https://creativecommons.org/licenses/by-sa/3.0/de/deed.en) |
| `submarine.jpg` | [File:US Navy 040730-N-1234E-002 PCU Virginia (SSN 774) returns to the General Dynamics Electric Boat shipyard.jpg](https://commons.wikimedia.org/wiki/File:US_Navy_040730-N-1234E-002_PCU_Virginia_(SSN_774)_returns_to_the_General_Dynamics_Electric_Boat_shipyard.jpg) | U.S. Navy photo by General Dynamics Electric Boat | Public domain |
| `tractor.jpg` | [File:Claas Arion 650 Traktor.jpg](https://commons.wikimedia.org/wiki/File%3AClaas_Arion_650_Traktor.jpg) | JoachimKohler-HB | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `train.jpg` | [File:2025-03-13 TGV Duplex (257), Rennes.jpg](https://commons.wikimedia.org/wiki/File%3A2025-03-13_TGV_Duplex_%28257%29%2C_Rennes.jpg) | RAIL P (RAIL.PHOTOGRAPHY) | CC0 (cropped, resized) |
| `truck.jpg` | [File:Renault T High 520 DTi13 Sattelzug.jpg](https://commons.wikimedia.org/wiki/File%3ARenault_T_High_520_DTi13_Sattelzug.jpg) | JoachimKohler-HB | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |

## Baby animals (12 images)

<!-- app: group=animals dir=babies changes=resized -->

| Local file | Source | Author | License |
|---|---|---|---|
| `bear.webp` | [File:Brown bear cub head.jpg](https://commons.wikimedia.org/wiki/File:Brown_bear_cub_head.jpg) | Steve Hillebrand, U.S. Fish and Wildlife Service | Public domain (cropped, resized) |
| `cat.jpg` | [File:Juvenile Ragdoll.jpg](https://commons.wikimedia.org/wiki/File:Juvenile_Ragdoll.jpg) | Leijurv | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `cow.webp` | [File:Cow calf 2.JPG](https://commons.wikimedia.org/wiki/File:Cow_calf_2.JPG) | Mayer Bruno | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) (cropped, resized) |
| `dog.jpg` | [File:Golde33443.jpg](https://commons.wikimedia.org/wiki/File:Golde33443.jpg) | Golden Trvs Gol twister | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `duck.webp` | [File:20250718 mallard duckling wethersfield cove PD200083.jpg](https://commons.wikimedia.org/wiki/File:20250718_mallard_duckling_wethersfield_cove_PD200083.jpg) | Paul Danese | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `elephant.webp` | [File:African forest elephant calf at Dzanga Bai.jpg](https://commons.wikimedia.org/wiki/File:African_forest_elephant_calf_at_Dzanga_Bai.jpg) | JosepMGracia | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `frog.jpg` | [File:RanaTemporariaLarva2.jpg](https://commons.wikimedia.org/wiki/File:RanaTemporariaLarva2.jpg) | Viridiflavus | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `goat.webp` | [File:Baby Goat Holding Some Straw.jpg](https://commons.wikimedia.org/wiki/File:Baby_Goat_Holding_Some_Straw.jpg) | Eric Kilby | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) (cropped, resized) |
| `hen.webp` | [File:Pekin hen with seven chicks, March 2021 08.jpg](https://commons.wikimedia.org/wiki/File:Pekin_hen_with_seven_chicks,_March_2021_08.jpg) | Calistemon | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `horse.jpg` | [File:Standingarabianfoalone.jpg](https://commons.wikimedia.org/wiki/File:Standingarabianfoalone.jpg) | Ealdgyth | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `pig.webp` | [File:Contre-jour photograph of a standing piglet at sunset with colorful sky in Don Det Laos.jpg](https://commons.wikimedia.org/wiki/File:Contre-jour_photograph_of_a_standing_piglet_at_sunset_with_colorful_sky_in_Don_Det_Laos.jpg) | Basile Morin | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) (cropped, resized) |
| `sheep.webp` | [File:Dunedin lamb spring 2008.jpg](https://commons.wikimedia.org/wiki/File:Dunedin_lamb_spring_2008.jpg) | Benchill | Public domain (cropped, resized) |

## Flowers (50 images)

<!-- app: group=flowers dir=flowers changes=cropped -->

Downloaded by `scripts/fetch_flowers.py`: one photo per flower, hand-picked on Wikimedia Commons (Featured and
Quality images first), cropped around the flower and resized to 560 px.

| Local file | Source | Author | License |
|---|---|---|---|
| `amaryllis.jpg` | [File:Amaryllis -- Hippeastrum 'Kolibri'.jpg](https://commons.wikimedia.org/wiki/File:Amaryllis_--_Hippeastrum_%27Kolibri%27.jpg) | Jim Evans | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `begonia.jpg` | [File:蜆肉秋海棠 Begonia cucullata -香港動植物公園 Hong Kong Botanical Garden- (37962942065).jpg](https://commons.wikimedia.org/wiki/File:%E8%9C%86%E8%82%89%E7%A7%8B%E6%B5%B7%E6%A3%A0_Begonia_cucullata_-%E9%A6%99%E6%B8%AF%E5%8B%95%E6%A4%8D%E7%89%A9%E5%85%AC%E5%9C%92_Hong_Kong_Botanical_Garden-_(37962942065).jpg) | 阿橋 HQ | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `bellflower.jpg` | [File:Campanula persicifolia kz06.jpg](https://commons.wikimedia.org/wiki/File:Campanula_persicifolia_kz06.jpg) | Krzysztof Ziarnek, Kenraiz | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `buttercup.jpg` | [File:Ranunculus repens 06.jpg](https://commons.wikimedia.org/wiki/File:Ranunculus_repens_06.jpg) | Արարատ Թրվանց | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `camellia.jpg` | [File:Camellia japonica NBG.jpg](https://commons.wikimedia.org/wiki/File:Camellia_japonica_NBG.jpg) | PumpkinSky | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `carnation.jpg` | [File:Dianthus caryophyllus in China (1).jpg](https://commons.wikimedia.org/wiki/File:Dianthus_caryophyllus_in_China_(1).jpg) | Dinkun Chen | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `chrysanthemum.jpg` | [File:Chrysanthemum × morifolium Dompierre 1.jpg](https://commons.wikimedia.org/wiki/File:Chrysanthemum_%C3%97_morifolium_Dompierre_1.jpg) | Jebulon | [CC0](http://creativecommons.org/publicdomain/zero/1.0/deed.en) |
| `cornflower.jpg` | [File:Bayreuth 2012 - Centaurea cyanus 06.jpg](https://commons.wikimedia.org/wiki/File:Bayreuth_2012_-_Centaurea_cyanus_06.jpg) | El Grafo | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `crocus.jpg` | [File:20230312 Crocus vernus 02.jpg](https://commons.wikimedia.org/wiki/File:20230312_Crocus_vernus_02.jpg) | Flocci Nivis | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) |
| `cyclamen.jpg` | [File:Cyclamen persicum - Rakefet 2009.jpg](https://commons.wikimedia.org/wiki/File:Cyclamen_persicum_-_Rakefet_2009.jpg) | MathKnight and Zachi Evenor | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `daffodil.jpg` | [File:Fleur de narcisse jaune (Narcissus pseudonarcissus).jpg](https://commons.wikimedia.org/wiki/File:Fleur_de_narcisse_jaune_(Narcissus_pseudonarcissus).jpg) | JackyM59 | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `dahlia.jpg` | [File:Dahlia x hortensis, jardín botánico de Tallinn, Estonia, 2012-08-13, DD 01.JPG](https://commons.wikimedia.org/wiki/File:Dahlia_x_hortensis,_jard%C3%ADn_bot%C3%A1nico_de_Tallinn,_Estonia,_2012-08-13,_DD_01.JPG) | Diego Delso | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `daisy.jpg` | [File:Bellis in May.jpg](https://commons.wikimedia.org/wiki/File:Bellis_in_May.jpg) | Ввласенко | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `dandelion.jpg` | [File:Taraxacum Porto Covo January 2022-2.jpg](https://commons.wikimedia.org/wiki/File:Taraxacum_Porto_Covo_January_2022-2.jpg) | Alvesgaspar | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `edelweiss.jpg` | [File:Edelweiss Elsighorn 2.jpg](https://commons.wikimedia.org/wiki/File:Edelweiss_Elsighorn_2.jpg) | Chme82 | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `forget_me_not.jpg` | [File:Myosotis scorpioides Stappitzer See 01.jpg](https://commons.wikimedia.org/wiki/File:Myosotis_scorpioides_Stappitzer_See_01.jpg) | Uoaei1 | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `foxglove.jpg` | [File:Digitalis Purpurea R02.jpg](https://commons.wikimedia.org/wiki/File:Digitalis_Purpurea_R02.jpg) | Marc Ryckaert | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |
| `fuchsia.jpg` | [File:Fuchsia 'Multa'.JPG](https://commons.wikimedia.org/wiki/File:Fuchsia_%27Multa%27.JPG) | Dominicus Johannes Bergsma | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `geranium.jpg` | [File:Pelargonium-Sitia-Crete-1.jpg](https://commons.wikimedia.org/wiki/File:Pelargonium-Sitia-Crete-1.jpg) | Petro Stelte | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `gerbera.jpg` | [File:Gerbera Daisy -- Gerbera Garvinea 'Sweet Glow'.jpg](https://commons.wikimedia.org/wiki/File:Gerbera_Daisy_--_Gerbera_Garvinea_%27Sweet_Glow%27.jpg) | Jim Evans | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `heather.jpg` | [File:Calluna vulgaris RF.jpg](https://commons.wikimedia.org/wiki/File:Calluna_vulgaris_RF.jpg) | Robert Flogaus-Faust | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) |
| `hibiscus.jpg` | [File:Hibiscus rosa-sinensis 22.jpg](https://commons.wikimedia.org/wiki/File:Hibiscus_rosa-sinensis_22.jpg) | Vengolis | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `hyacinth.jpg` | [File:Hyacinthus orientalis et apis melifera.jpg](https://commons.wikimedia.org/wiki/File:Hyacinthus_orientalis_et_apis_melifera.jpg) | Dinkum | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `hydrangea.jpg` | [File:Hydrangea Macrophylla A74078720240106.jpg](https://commons.wikimedia.org/wiki/File:Hydrangea_Macrophylla_A74078720240106.jpg) | Rjcastillo | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `iris.jpg` | [File:Schwertlilie -- 2025 -- 7598.jpg](https://commons.wikimedia.org/wiki/File:Schwertlilie_--_2025_--_7598.jpg) | Dietmar Rabich | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `lavender.jpg` | [File:Lavande off FR 2012.jpg](https://commons.wikimedia.org/wiki/File:Lavande_off_FR_2012.jpg) | JLPC | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `lilac.jpg` | [File:Сирень в Южно-Приморском парке 26.jpg](https://commons.wikimedia.org/wiki/File:%D0%A1%D0%B8%D1%80%D0%B5%D0%BD%D1%8C_%D0%B2_%D0%AE%D0%B6%D0%BD%D0%BE-%D0%9F%D1%80%D0%B8%D0%BC%D0%BE%D1%80%D1%81%D0%BA%D0%BE%D0%BC_%D0%BF%D0%B0%D1%80%D0%BA%D0%B5_26.jpg) | Екатерина Борисова | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `lily.jpg` | [File:Lilium candidum 1.jpg](https://commons.wikimedia.org/wiki/File:Lilium_candidum_1.jpg) | Stan Shebs | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `lily_of_the_valley.jpg` | [File:Lelietje-van-dalen of meiklokje (Convallaria majalis). 14-05-2021 (actm.) 01.jpg](https://commons.wikimedia.org/wiki/File:Lelietje-van-dalen_of_meiklokje_(Convallaria_majalis)._14-05-2021_(actm.)_01.jpg) | Agnes Monkelbaan | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `lupin.jpg` | [File:Lupinus polyphyllus UA 2026 G4.jpg](https://commons.wikimedia.org/wiki/File:Lupinus_polyphyllus_UA_2026_G4.jpg) | George Chernilevsky | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) |
| `magnolia.jpg` | [File:Magnoliali.jpg](https://commons.wikimedia.org/wiki/File:Magnoliali.jpg) | Jebulon | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `marigold.jpg` | [File:Ringelblume (Calendula officinalis) Blüte focus stack-20220623-RM-174041.jpg](https://commons.wikimedia.org/wiki/File:Ringelblume_(Calendula_officinalis)_Bl%C3%BCte_focus_stack-20220623-RM-174041.jpg) | Ermell | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `mimosa.jpg` | [File:Mimosa Colombe d'Or Saint Paul de Vence.JPG](https://commons.wikimedia.org/wiki/File:Mimosa_Colombe_d%27Or_Saint_Paul_de_Vence.JPG) | Jebulon | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `nasturtium.jpg` | [File:Tropaeolum majus 2005 G1.jpg](https://commons.wikimedia.org/wiki/File:Tropaeolum_majus_2005_G1.jpg) | George Chernilevsky | Public domain |
| `orchid.jpg` | [File:Orchidaceae flowers - magenta colour.jpg](https://commons.wikimedia.org/wiki/File:Orchidaceae_flowers_-_magenta_colour.jpg) | Mister rf | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `oxeye_daisy.jpg` | [File:Leucanthemum vulgare qtl1.jpg](https://commons.wikimedia.org/wiki/File:Leucanthemum_vulgare_qtl1.jpg) | Quartl | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `pansy.jpg` | [File:Великий Новгород. Великая улица, анютины глазки 02.jpg](https://commons.wikimedia.org/wiki/File:%D0%92%D0%B5%D0%BB%D0%B8%D0%BA%D0%B8%D0%B9_%D0%9D%D0%BE%D0%B2%D0%B3%D0%BE%D1%80%D0%BE%D0%B4._%D0%92%D0%B5%D0%BB%D0%B8%D0%BA%D0%B0%D1%8F_%D1%83%D0%BB%D0%B8%D1%86%D0%B0,_%D0%B0%D0%BD%D1%8E%D1%82%D0%B8%D0%BD%D1%8B_%D0%B3%D0%BB%D0%B0%D0%B7%D0%BA%D0%B8_02.jpg) | Екатерина Борисова | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `peony.jpg` | [File:Pörtschach Winklern 10.-Oktober-Straße 67 Paeonia lactiflora 24052014 2075.jpg](https://commons.wikimedia.org/wiki/File:P%C3%B6rtschach_Winklern_10.-Oktober-Stra%C3%9Fe_67_Paeonia_lactiflora_24052014_2075.jpg) | Johann Jaritz | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `poppy.jpg` | [File:Dülmen, Fröbelstraße, Mohn am Feldrand -- 2021 -- 9174.jpg](https://commons.wikimedia.org/wiki/File:D%C3%BClmen,_Fr%C3%B6belstra%C3%9Fe,_Mohn_am_Feldrand_--_2021_--_9174.jpg) | Dietmar Rabich | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `primrose.jpg` | [File:Primevère Polyanthus (2).jpg](https://commons.wikimedia.org/wiki/File:Primev%C3%A8re_Polyanthus_(2).jpg) | PIERRE ANDRE LECLERCQ | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `rhododendron.jpg` | [File:Rhododendron ponticum actm 04.jpg](https://commons.wikimedia.org/wiki/File:Rhododendron_ponticum_actm_04.jpg) | Agnes Monkelbaan | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `rose.jpg` | [File:Efremov - 2025 - Red Rose, Streletsky Descent1.jpg](https://commons.wikimedia.org/wiki/File:Efremov_-_2025_-_Red_Rose,_Streletsky_Descent1.jpg) | Юрий Д.К. | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) |
| `snapdragon.jpg` | [File:Muflier FR 2012.jpg](https://commons.wikimedia.org/wiki/File:Muflier_FR_2012.jpg) | JLPC | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `snowdrop.jpg` | [File:Galanthus nivalis close-up aka.jpg](https://commons.wikimedia.org/wiki/File:Galanthus_nivalis_close-up_aka.jpg) | André Karwath aka Aka | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) |
| `sunflower.jpg` | [File:Sonnenblume Helianthus 1.JPG](https://commons.wikimedia.org/wiki/File:Sonnenblume_Helianthus_1.JPG) | böhringer friedrich | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) |
| `thistle.jpg` | [File:Mooie bloeiwijze van een Speerdistel (Cirsium vulgare) 01.jpg](https://commons.wikimedia.org/wiki/File:Mooie_bloeiwijze_van_een_Speerdistel_(Cirsium_vulgare)_01.jpg) | Dominicus Johannes Bergsma | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `tulip.jpg` | [File:Tulip lily-flowered cv. 107.JPG](https://commons.wikimedia.org/wiki/File:Tulip_lily-flowered_cv._107.JPG) | Kor!An (Андрей Корзун) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `violet.jpg` | [File:Viola odorata 20210226.jpg](https://commons.wikimedia.org/wiki/File:Viola_odorata_20210226.jpg) | Uoaei1 | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `water_lily.jpg` | [File:Nymphaea sp. or hybrid.jpg](https://commons.wikimedia.org/wiki/File:Nymphaea_sp._or_hybrid.jpg) | EvaK | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) |
| `wisteria.jpg` | [File:Wisteria sinensis, Christchurch Botanic Gardens, Canterbury, New Zealand 22.jpg](https://commons.wikimedia.org/wiki/File:Wisteria_sinensis,_Christchurch_Botanic_Gardens,_Canterbury,_New_Zealand_22.jpg) | Michal Klajban | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |

## Trees (50 images)

<!-- app: group=trees dir=trees changes=cropped -->

Downloaded by `scripts/fetch_trees.py`: one photo per tree, hand-picked on Wikimedia Commons (the whole tree when
its shape is what people know, otherwise the branch with its fruit, cones or blossom), cropped to a square and resized
to 560 px.

| Local file | Source | Author | License |
|---|---|---|---|
| `acacia.jpg` | [File:Acacia (Vachellia tortilis), parque nacional Serengueti, Tanzania, 2024-05-26, DD 26.jpg](https://commons.wikimedia.org/wiki/File:Acacia_(Vachellia_tortilis),_parque_nacional_Serengueti,_Tanzania,_2024-05-26,_DD_26.jpg) | Diego Delso | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `almond_tree.jpg` | [File:Ripe almond along Glenwood Avenue, September 2023-6908.jpg](https://commons.wikimedia.org/wiki/File:Ripe_almond_along_Glenwood_Avenue,_September_2023-6908.jpg) | Frank Schulenburg | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `apple_tree.jpg` | [File:Zomer zijden hemdje appel. Oud appelras. Locatie De Kruidhof.JPG](https://commons.wikimedia.org/wiki/File:Zomer_zijden_hemdje_appel._Oud_appelras._Locatie_De_Kruidhof.JPG) | Dominicus Johannes Bergsma | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `apricot_tree.jpg` | [File:Apricot fruits on tree, Niğde 2017-08-05 01-1.jpg](https://commons.wikimedia.org/wiki/File:Apricot_fruits_on_tree,_Ni%C4%9Fde_2017-08-05_01-1.jpg) | Zeynel Cebeci | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `avocado_tree.jpg` | [File:Kol-i010-.jpg](https://commons.wikimedia.org/wiki/File:Kol-i010-.jpg) | Wojciech Kocot | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `banana_tree.jpg` | [File:At Tenerife 2022 227.jpg](https://commons.wikimedia.org/wiki/File:At_Tenerife_2022_227.jpg) | Photograph by Mike Peel (www.mikepeel.net). | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `baobab.jpg` | [File:Adansonia grandidieri04.jpg](https://commons.wikimedia.org/wiki/File:Adansonia_grandidieri04.jpg) | Bernard Gagnon | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `birch.jpg` | [File:Dülmen, Hausdülmen, Bäume -- 2022 -- 9636.jpg](https://commons.wikimedia.org/wiki/File:D%C3%BClmen,_Hausd%C3%BClmen,_B%C3%A4ume_--_2022_--_9636.jpg) | Dietmar Rabich | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `cacao_tree.jpg` | [File:Cabosse de cacao à São Tomé (12).jpg](https://commons.wikimedia.org/wiki/File:Cabosse_de_cacao_%C3%A0_S%C3%A3o_Tom%C3%A9_(12).jpg) | Ji-Elle | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `cedar.jpg` | [File:Cedrus libani @ Arboretum de la Vallée-aux-Loups.jpg](https://commons.wikimedia.org/wiki/File:Cedrus_libani_%40_Arboretum_de_la_Vall%C3%A9e-aux-Loups.jpg) | Rémih | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `cherry_tree.jpg` | [File:Benimarfull, cireres a l'arbre.jpg](https://commons.wikimedia.org/wiki/File:Benimarfull,_cireres_a_l%27arbre.jpg) | Joanbanjo | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `chestnut_tree.jpg` | [File:Frucht der Edelkastanie.jpg](https://commons.wikimedia.org/wiki/File:Frucht_der_Edelkastanie.jpg) | Benjamin Gimmel, BenHur | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `coconut_palm.jpg` | [File:A gift to Badagry People.jpg](https://commons.wikimedia.org/wiki/File:A_gift_to_Badagry_People.jpg) | Lotadegbemijowa | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `coffee_tree.jpg` | [File:Café Plantage in Armenia 37.jpg](https://commons.wikimedia.org/wiki/File:Caf%C3%A9_Plantage_in_Armenia_37.jpg) | Burkhard Mücke | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `cypress.jpg` | [File:Cupressus grove at Tuscany field.jpg](https://commons.wikimedia.org/wiki/File:Cupressus_grove_at_Tuscany_field.jpg) | Tom Ek | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `fig_tree.jpg` | [File:2017-08-03 Fruit on a Fig-tree, Pinhal, Albufeira (1).JPG](https://commons.wikimedia.org/wiki/File:2017-08-03_Fruit_on_a_Fig-tree,_Pinhal,_Albufeira_(1).JPG) | Kolforn | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `fir.jpg` | [File:Abies alba Silesian Beskids.jpg](https://commons.wikimedia.org/wiki/File:Abies_alba_Silesian_Beskids.jpg) | Crusier | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `ginkgo.jpg` | [File:BE gingko fruit.JPG](https://commons.wikimedia.org/wiki/File:BE_gingko_fruit.JPG) | Warburg1866 | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `hazel.jpg` | [File:Hazelnoten aan een hazelaar 19-08-2026 (d.j.b.) 02.jpg](https://commons.wikimedia.org/wiki/File:Hazelnoten_aan_een_hazelaar_19-08-2026_(d.j.b.)_02.jpg) | Dominicus Johannes Bergsma. | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `holly.jpg` | [File:Fruits of holly (Ilex aquifolium). Locatie, Jonkersvallei.jpg](https://commons.wikimedia.org/wiki/File:Fruits_of_holly_(Ilex_aquifolium)._Locatie,_Jonkersvallei.jpg) | Dominicus Johannes Bergsma | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `horse_chestnut.jpg` | [File:Gebarsten bolster van een paardenkastanje (Aesculus) 20-09-2020 (d.j.b.) 03.jpg](https://commons.wikimedia.org/wiki/File:Gebarsten_bolster_van_een_paardenkastanje_(Aesculus)_20-09-2020_(d.j.b.)_03.jpg) | Dominicus Johannes Bergsma | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `japanese_cherry.jpg` | [File:Cherry blossoms against the sky (alt crop), Virginia Lynn Cooper memorial tree, Charlton Town Common 2026-05-02.jpg](https://commons.wikimedia.org/wiki/File:Cherry_blossoms_against_the_sky_(alt_crop),_Virginia_Lynn_Cooper_memorial_tree,_Charlton_Town_Common_2026-05-02.jpg) | Peter Cooper Jr. | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `japanese_maple.jpg` | [File:Japanese maple leaves.jpg](https://commons.wikimedia.org/wiki/File:Japanese_maple_leaves.jpg) | Thegreenj | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) |
| `larch.jpg` | [File:Ruches et mélèzes, Zinal, Valais.jpg](https://commons.wikimedia.org/wiki/File:Ruches_et_m%C3%A9l%C3%A8zes,_Zinal,_Valais.jpg) | Christian David | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `lemon_tree.jpg` | [File:Lemon April 2015-2.jpg](https://commons.wikimedia.org/wiki/File:Lemon_April_2015-2.jpg) | Alvesgaspar | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `linden.jpg` | [File:Blüten der Sommerlinde.JPG](https://commons.wikimedia.org/wiki/File:Bl%C3%BCten_der_Sommerlinde.JPG) | 3268zauber | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `mango_tree.jpg` | [File:Manga Tommy Atkins.jpg](https://commons.wikimedia.org/wiki/File:Manga_Tommy_Atkins.jpg) | Mateusbotanica2020 | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `maple.jpg` | [File:Acer platanoides in autumn colors.JPG](https://commons.wikimedia.org/wiki/File:Acer_platanoides_in_autumn_colors.JPG) | Włodzimierz Wysocki | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `monkey_puzzle.jpg` | [File:Araucaria araucana kz23.jpg](https://commons.wikimedia.org/wiki/File:Araucaria_araucana_kz23.jpg) | Krzysztof Ziarnek, Kenraiz | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) |
| `oak.jpg` | [File:Quercus robur 3 RF.jpg](https://commons.wikimedia.org/wiki/File:Quercus_robur_3_RF.jpg) | Robert Flogaus-Faust | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) |
| `olive_tree.jpg` | [File:Air Olive 1.JPG](https://commons.wikimedia.org/wiki/File:Air_Olive_1.JPG) | Ввласенко | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `orange_tree.jpg` | [File:2022-03-28 08 15 14 Oranges on a tree along West Evelyn Avenue in Sunnyvale, Santa Clara County, California.jpg](https://commons.wikimedia.org/wiki/File:2022-03-28_08_15_14_Oranges_on_a_tree_along_West_Evelyn_Avenue_in_Sunnyvale,_Santa_Clara_County,_California.jpg) | Famartin | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `palm_tree.jpg` | [File:Fénix (Phoenix canariensis) - Flickr - Alejandro Bayer.jpg](https://commons.wikimedia.org/wiki/File:F%C3%A9nix_(Phoenix_canariensis)_-_Flickr_-_Alejandro_Bayer.jpg) | Alejandro Bayer Tamayo from Armenia, Colombia | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `papaya_tree.jpg` | [File:2016 Singapur, Ogrody botaniczne (167).jpg](https://commons.wikimedia.org/wiki/File:2016_Singapur,_Ogrody_botaniczne_(167).jpg) | Marcin Konsek | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `peach_tree.jpg` | [File:Peaches.jpg](https://commons.wikimedia.org/wiki/File:Peaches.jpg) | Unuplusunu | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `pear_tree.jpg` | [File:Pear in tree 0465.jpg](https://commons.wikimedia.org/wiki/File:Pear_in_tree_0465.jpg) | Ronincmc | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `persimmon_tree.jpg` | [File:2023-11-19 11 50 19 Asian persimmon branches laden with fruit along Seven Oaks Lane in the Mountainview section of Ewing Township, Mercer County, New Jersey.jpg](https://commons.wikimedia.org/wiki/File:2023-11-19_11_50_19_Asian_persimmon_branches_laden_with_fruit_along_Seven_Oaks_Lane_in_the_Mountainview_section_of_Ewing_Township,_Mercer_County,_New_Jersey.jpg) | Famartin | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `pine.jpg` | [File:Cône mature de pin d'alep (Pinus halepensis).JPG](https://commons.wikimedia.org/wiki/File:C%C3%B4ne_mature_de_pin_d%27alep_(Pinus_halepensis).JPG) | Jean-Pierre bazard Jpbazard | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `plane_tree.jpg` | [File:Bark of Platanus x hispanica (1).jpg](https://commons.wikimedia.org/wiki/File:Bark_of_Platanus_x_hispanica_(1).jpg) | Krzysztof Golik | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `plum_tree.jpg` | [File:22.8.20 1 Lcovice to Malenice 26 (50256481232).jpg](https://commons.wikimedia.org/wiki/File:22.8.20_1_Lcovice_to_Malenice_26_(50256481232).jpg) | Donald Judge | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) |
| `pomegranate_tree.jpg` | [File:Схолари, гранат.jpg](https://commons.wikimedia.org/wiki/File:%D0%A1%D1%85%D0%BE%D0%BB%D0%B0%D1%80%D0%B8,_%D0%B3%D1%80%D0%B0%D0%BD%D0%B0%D1%82.jpg) | Nikolai Bulykin | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `poplar.jpg` | [File:Populus nigra f. italica 50D 5207.jpg](https://commons.wikimedia.org/wiki/File:Populus_nigra_f._italica_50D_5207.jpg) | SAplants | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `quince_tree.jpg` | [File:Cydonia oblonga 'Portugal' 5Dsr 2396.jpg](https://commons.wikimedia.org/wiki/File:Cydonia_oblonga_%27Portugal%27_5Dsr_2396.jpg) | SAplants | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `rowan.jpg` | [File:Efremov - 2026 - Rowan berries on Red Square11.jpg](https://commons.wikimedia.org/wiki/File:Efremov_-_2026_-_Rowan_berries_on_Red_Square11.jpg) | Юрий Д.К. | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) |
| `sequoia.jpg` | [File:Yosemite National Park (CA, USA), Mariposa Grove of Giant Sequoias -- 2022 -- 2766-8.jpg](https://commons.wikimedia.org/wiki/File:Yosemite_National_Park_(CA,_USA),_Mariposa_Grove_of_Giant_Sequoias_--_2022_--_2766-8.jpg) | Dietmar Rabich | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `strawberry_tree.jpg` | [File:Arbutus unedo 20241115b.jpg](https://commons.wikimedia.org/wiki/File:Arbutus_unedo_20241115b.jpg) | Luis Fernández García | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `tangerine_tree.jpg` | [File:Mandarinier Gortyne.jpg](https://commons.wikimedia.org/wiki/File:Mandarinier_Gortyne.jpg) | Jebulon | [CC0](http://creativecommons.org/publicdomain/zero/1.0/deed.en) |
| `umbrella_pine.jpg` | [File:Pinus pinea on Palatine Hill.jpg](https://commons.wikimedia.org/wiki/File:Pinus_pinea_on_Palatine_Hill.jpg) | Livioandronico2013 | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `walnut_tree.jpg` | [File:Juglans regia Echte Walnussfrucht 3.jpg](https://commons.wikimedia.org/wiki/File:Juglans_regia_Echte_Walnussfrucht_3.jpg) | Böhringer Friedrich | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) |
| `weeping_willow.jpg` | [File:Cornjum, Martenastate, (tuin) 03.jpg](https://commons.wikimedia.org/wiki/File:Cornjum,_Martenastate,_(tuin)_03.jpg) | Dominicus Johannes Bergsma | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |

## Unresolved

All bundled images were resolved.

## Friend at home sounds (FSD50K, CC0)

<!-- app: group=sounds section=brain dir=raw changes=layered license=CC0 -->

Cut, cleaned and layered by `scripts/make_friend_sounds.py` (sound names without the `sfx_` prefix and the take number).
The recordings come from the FSD50K dataset (Fonseca et al.), which names each one by its Freesound id.

| Freesound | Author | Title | Used for |
|---|---|---|---|
| [14186](https://freesound.org/s/14186/) | adcbicycle | 38.wav | `fr_all_yarn`, `fr_all_slide` |
| [62591](https://freesound.org/s/62591/) | bsumusictech | Arch Leaf.wav | `fr_all_leaves` |
| [88499](https://freesound.org/s/88499/) | shakaharu | ball tap catch basketball.wav | `fr_all_bounce` |
| [126037](https://freesound.org/s/126037/) | mhtaylor67 | Dog Huffing | `fr_all_sniff` |
| [133282](https://freesound.org/s/133282/) | animationIsaac | thump (on carpet) | `fr_all_steppaw`, `fr_all_thump` |
| [148796](https://freesound.org/s/148796/) | SpliceSound | Footsteps, Solid Wood, Female Socks, Jumping.wav | `fr_all_steppaw`, `fr_all_hop` |
| [155309](https://freesound.org/s/155309/) | Jace | Dog Double Bark | `fr_pup_bark` |
| [178021](https://freesound.org/s/178021/) | LampEight | Soapy Hands | `fr_all_foam` |
| [179671](https://freesound.org/s/179671/) | AlucardsBride | girly giggle.mp3 | `fr_ban_giggle` |
| [181355](https://freesound.org/s/181355/) | lolux | washing_hands_+_shake_dry.wav | `fr_all_shakewater` |
| [181922](https://freesound.org/s/181922/) | CapsLok | Crunchy Bites.wav | `fr_all_crunch` |
| [182854](https://freesound.org/s/182854/) | pitchtwit | Mozza the cat (purring close mic.) | `fr_cat_purr` |
| [189678](https://freesound.org/s/189678/) | sangtao | foot slipping in the bathtub | `fr_all_slide` |
| [196251](https://freesound.org/s/196251/) | lolamadeus | Kitten Meowing.wav | `fr_cat_meow` |
| [196255](https://freesound.org/s/196255/) | lolamadeus | Snoring Cat.wav | `fr_all_snore` |
| [200333](https://freesound.org/s/200333/) | jsbarrett | Baby goat bleating | `fr_dra_voice`, `fr_dra_happy` |
| [200336](https://freesound.org/s/200336/) | jsbarrett | Cat trilling | `fr_cat_trill` |
| [208031](https://freesound.org/s/208031/) | Mewsel | Chihuahua Whines | `fr_pup_yip`, `fr_pup_whine` |
| [208032](https://freesound.org/s/208032/) | Mewsel | Chihuahuas Fight/Growl | `fr_pup_growl` |
| [215473](https://freesound.org/s/215473/) | JoeNovice | CardboardBoxes_03.wav | `fr_all_boxknock` |
| [215476](https://freesound.org/s/215476/) | JoeNovice | CardboardBoxes_05.wav | `fr_all_boxrustle` |
| [220901](https://freesound.org/s/220901/) | rhostik | Dog Panting and Barking.mp3 | `fr_pup_yawn` |
| [221496](https://freesound.org/s/221496/) | AGFX | Dog Retreiver fast panting play grunt 15.wav | `fr_pup_pant` |
| [223743](https://freesound.org/s/223743/) | soundatADM | poppykitten_purring.aiff | `fr_cat_purr` |
| [223978](https://freesound.org/s/223978/) | roman_cgr | Lion lament | `fr_tig_roar`, `fr_tig_yawn`, `fr_dra_voice` |
| [233127](https://freesound.org/s/233127/) | JarredGibb | Cow - Moo 4 - 96kHz.wav | `fr_tri_voice` |
| [233171](https://freesound.org/s/233171/) | JarredGibb | Pig - Grunt 3 - 96kHz.wav | `fr_tri_voice`, `fr_tri_happy` |
| [233173](https://freesound.org/s/233173/) | JarredGibb | Pig - Grunt 5 (deep) - 96kHz.wav | `fr_tri_voice` |
| [234237](https://freesound.org/s/234237/) | ProductionNow | Eating Juicy Meat.wav | `fr_all_chewmeat` |
| [244736](https://freesound.org/s/244736/) | Reitanna | egg crack5.wav | `fr_all_eggcrack` |
| [244976](https://freesound.org/s/244976/) | ani_music | Wing Flap (Flag Flapping) 4a | `fr_dra_flap`, `fr_all_shakefur` |
| [244977](https://freesound.org/s/244977/) | ani_music | Wing Flap (Flag Flapping) 3a | `fr_dra_flap`, `fr_all_shakefur` |
| [244978](https://freesound.org/s/244978/) | ani_music | Wing Flap (Flag Flapping) 2a | `fr_dra_flap`, `fr_all_shakefur` |
| [244979](https://freesound.org/s/244979/) | ani_music | Wing Flap (Flag Flapping) 1a | `fr_dra_flap`, `fr_all_shakefur` |
| [249320](https://freesound.org/s/249320/) | blukotek | eating an apple.wav | `fr_all_chewmeat` |
| [249911](https://freesound.org/s/249911/) | hintringer | footsteps in a water puddle | `fr_all_stepwet` |
| [250133](https://freesound.org/s/250133/) | FngerSounds | Egg cracking.wav | `fr_all_eggcrack` |
| [252226](https://freesound.org/s/252226/) | Reitanna | long yawn.wav | `fr_dra_yawn` |
| [259499](https://freesound.org/s/259499/) | Spring_Tide | TWO_tones_Water_Drops_clean.wav | `fr_all_drip` |
| [260808](https://freesound.org/s/260808/) | iccleste | Dog walking on laminate.wav | `fr_all_steppaw` |
| [262308](https://freesound.org/s/262308/) | steffcaffrey | Cat Happy Purr/Twit3.wav | `fr_tig_chuff` |
| [264470](https://freesound.org/s/264470/) | aglinder | Footsteps Undergrowth 01 | `fr_all_leaves` |
| [270586](https://freesound.org/s/270586/) | michorvath | Small Dog Barking | `fr_pup_bark` |
| [275388](https://freesound.org/s/275388/) | metaepitome | Horse Breathing.wav | `fr_tig_yawn`, `fr_tri_yawn`, `fr_dip_yawn` |
| [331449](https://freesound.org/s/331449/) | ralphwhitehead | Dog Sniffing (Near Distance) | `fr_all_sniff` |
| [333349](https://freesound.org/s/333349/) | cabled_mess | Splashing water bathroom | `fr_all_splash` |
| [333350](https://freesound.org/s/333350/) | cabled_mess | Splashing water bathroom | `fr_all_splash` |
| [333351](https://freesound.org/s/333351/) | cabled_mess | Splash bathroom | `fr_all_splash` |
| [334214](https://freesound.org/s/334214/) | Sethroph | Cardboard Box with Tape | `fr_all_boxopen` |
| [335760](https://freesound.org/s/335760/) | j1987 | wet_rubber_footsteps.wav | `fr_all_stepwet` |
| [336615](https://freesound.org/s/336615/) | Anthousai | egg - shell crunch - wide - dried 04.wav | `fr_all_eggcrack` |
| [336623](https://freesound.org/s/336623/) | Anthousai | shell crunch - wide 03.wav | `fr_all_eggknock` |
| [346692](https://freesound.org/s/346692/) | Adam_N | Body fall_04.wav | `fr_all_thump` |
| [346693](https://freesound.org/s/346693/) | Adam_N | Body fall_03.wav | `fr_all_steppaw` |
| [346695](https://freesound.org/s/346695/) | Adam_N | Body fall_01.wav | `fr_all_steppaw`, `fr_all_stepbig`, `fr_all_yarn` |
| [349265](https://freesound.org/s/349265/) | Adam_N | Clatter wood_02.wav | `fr_all_crateopen` |
| [349268](https://freesound.org/s/349268/) | Adam_N | Clatter wood_07.wav | `fr_all_crateopen` |
| [349272](https://freesound.org/s/349272/) | Adam_N | Clatter wood_09.wav | `fr_all_crateopen` |
| [351876](https://freesound.org/s/351876/) | apolloaiello | Small dog.wav | `fr_pup_bark` |
| [353107](https://freesound.org/s/353107/) | ritaclare | Sniffing Dog.wav | `fr_all_sniff` |
| [361544](https://freesound.org/s/361544/) | josepharaoh99 | Small Dog Barking | `fr_pup_bark` |
| [364734](https://freesound.org/s/364734/) | newagesoup | handle-tear-cardboard-box.wav | `fr_all_boxrustle` |
| [365517](https://freesound.org/s/365517/) | Caitlin_100 | Pet squeak toy.mp3 | `fr_ban_squeak` |
| [382258](https://freesound.org/s/382258/) | GJOS | Cracks & Crunches -of Celery.wav | `fr_all_chewleaf` |
| [382649](https://freesound.org/s/382649/) | bbrocer | Splashes In A Bathtub.wav | `fr_all_splashbig` |
| [390583](https://freesound.org/s/390583/) | jos1964 | pasostapete2.wav | `fr_all_yarn` |
| [397236](https://freesound.org/s/397236/) | black_trillium | Horse Snort.wav | `fr_tig_chuff`, `fr_tri_voice` |
| [398944](https://freesound.org/s/398944/) | carroll27 | 151920_carroll27_exhale_mono.aif | `fr_pup_yawn`, `fr_dra_puff`, `fr_dra_yawn`, `fr_all_snore` |
| [399663](https://freesound.org/s/399663/) | SoundsForHim | Knock on door #1.MP3 | `fr_all_crateknock` |
| [399664](https://freesound.org/s/399664/) | SoundsForHim | Knock on door #3.MP3 | `fr_all_crateknock` |
| [401825](https://freesound.org/s/401825/) | jochen1988 | CatPurr.wav | `fr_all_snore` |
| [405114](https://freesound.org/s/405114/) | monte32 | WoodType_1_Footstep_Sneakers.wav | `fr_all_stepshoe` |
| [406643](https://freesound.org/s/406643/) | tlcolbe | Blowing Out Candle_harsh.wav | `fr_dra_puff` |
| [406645](https://freesound.org/s/406645/) | tlcolbe | Blowing Out Candle_bigger breath.wav | `fr_dra_puff` |
| [406648](https://freesound.org/s/406648/) | tlcolbe | Blowing Out Candle_more airy.wav | `fr_dra_puff` |
| [406665](https://freesound.org/s/406665/) | tlcolbe | Head dunk into bathtub_big water splash.wav | `fr_all_splashbig` |
| [406668](https://freesound.org/s/406668/) | tlcolbe | Head dunk into bathtub_medium water splash.wav | `fr_all_splash` |
| [415107](https://freesound.org/s/415107/) | steffcaffrey | catwhirr.wav | `fr_dra_happy` |
| [416642](https://freesound.org/s/416642/) | FunWithSound | Baby Gibberish 22.wav | `fr_ban_hey` |
| [416659](https://freesound.org/s/416659/) | FunWithSound | Baby Gibberish - Ooh.wav | `fr_ban_oh` |
| [416667](https://freesound.org/s/416667/) | FunWithSound | Baby Gibberish 32 (Excited).wav | `fr_ban_hey` |
| [418158](https://freesound.org/s/418158/) | 14FPanskaZummer_Jakub | Cats sneezing.wav | `fr_dra_puff` |
| [420061](https://freesound.org/s/420061/) | 14FPanskaPavlik_Filip | sand paper.wav | `fr_all_scratch` |
| [422419](https://freesound.org/s/422419/) | BehanSean | Jump end.wav | `fr_all_thump` |
| [429498](https://freesound.org/s/429498/) | Cabelin_Brabo | Quebrando um Ovo // Cracking an Egg (Studio) | `fr_all_eggknock`, `fr_all_eggcrack` |
| [430675](https://freesound.org/s/430675/) | juanj105 | 46. Exhalaciones.wav | `fr_dra_puff` |

## Friend at home sounds (CC BY and original)

<!-- app: group=sounds section=brain dir=raw changes=layered -->

Cut, cleaned and layered by the same script.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_fr_tig_chuff_1.ogg` | [horse snort 2.wav](https://freesound.org/s/32043/) | ERH | CC BY 3.0 |
| `sfx_fr_pen_call_1.ogg` | [Australian-WoodDuck1.wav](https://freesound.org/s/33393/) | digifishmusic | CC BY 3.0 |
| `sfx_fr_pen_call_3.ogg` | [Australian-WoodDuck1.wav](https://freesound.org/s/33393/) | digifishmusic | CC BY 3.0 |
| `sfx_fr_pen_call_2.ogg` | [Australian-WoodDuck3.wav](https://freesound.org/s/33395/) | digifishmusic | CC BY 3.0 |
| `sfx_fr_pen_chirp_1.ogg` | [20070506.rubber.duckies.02.wav](https://freesound.org/s/34592/) | dobroide | CC BY 3.0 |
| `sfx_fr_pen_chirp_2.ogg` | [20070506.rubber.duckies.07.wav](https://freesound.org/s/34597/) | dobroide | CC BY 3.0 |
| `sfx_fr_dra_voice_1.ogg` | [fr0608bg Grey Parrot 2.wav](https://freesound.org/s/56552/) | ERH | CC BY 3.0 |
| `sfx_fr_dra_voice_2.ogg` | [fr0608bg Grey Parrot 2.wav](https://freesound.org/s/56552/) | ERH | CC BY 3.0 |
| `sfx_fr_dra_voice_4.ogg` | [fr0608bg Grey Parrot 2.wav](https://freesound.org/s/56552/) | ERH | CC BY 3.0 |
| `sfx_fr_dra_happy_2.ogg` | [fr0608bg Grey Parrot 2.wav](https://freesound.org/s/56552/) | ERH | CC BY 3.0 |
| `sfx_fr_tri_voice_3.ogg` | [camel.flac](https://freesound.org/s/57181/) | Erdie | CC BY 3.0 |
| `sfx_fr_tri_yawn_*.ogg` | [camel.flac](https://freesound.org/s/57181/) | Erdie | CC BY 3.0 |
| `sfx_fr_tri_voice_1.ogg` | [1192_cow_close.wav](https://freesound.org/s/57791/) | reinsamba | CC BY 3.0 |
| `sfx_fr_tri_happy_1.ogg` | [1192_cow_close.wav](https://freesound.org/s/57791/) | reinsamba | CC BY 3.0 |
| `sfx_fr_ban_hum_*.ogg` | [child_murmuring_a_tune.mp3](https://freesound.org/s/60155/) | morgantj | CC BY 3.0 |
| `sfx_fr_tri_voice_2.ogg` | [Cow Close.wav](https://freesound.org/s/63618/) | Benboncan | CC BY 3.0 |
| `sfx_fr_tri_happy_2.ogg` | [Cow Close.wav](https://freesound.org/s/63618/) | Benboncan | CC BY 3.0 |
| `sfx_fr_dip_voice_4.ogg` | [Cow Close.wav](https://freesound.org/s/63618/) | Benboncan | CC BY 3.0 |
| `sfx_fr_tig_moan_*.ogg` | [jaguar.wav](https://freesound.org/s/97381/) | soundbytez | CC BY 3.0 |
| `sfx_fr_all_lap_2.ogg` | [Dog Drinking Water.wav](https://freesound.org/s/115534/) | Puniho | CC BY 3.0 |
| `sfx_fr_pup_whine_1.ogg` | [DOGFX_BICHONFRISE_CRY 02.wav](https://freesound.org/s/121891/) | StephenSaldanha | CC BY 3.0 |
| `sfx_fr_all_chewleaf_2.ogg` | [LETTUCE_SNAP_CRUNCH_LONG_002.wav](https://freesound.org/s/135462/) | JoelAudio | CC BY 3.0 |
| `sfx_fr_all_stepbig_*.ogg` | [sh_Man_Running_Footsteps_On_Carpet.wav](https://freesound.org/s/140219/) | shall555 | CC BY 3.0 |
| `sfx_fr_all_pebble_*.ogg` | [Bounce-SeaglassOnWood.WAV](https://freesound.org/s/177138/) | francisjanderson | CC BY 3.0 |
| `sfx_fr_all_lap_1.ogg` | [dogdrinking.wav](https://freesound.org/s/216614/) | patrick1337 | CC BY 3.0 |
| `sfx_fr_all_leaves_2.ogg` | [Footsteps on leaves.wav](https://freesound.org/s/235514/) | ceberation | CC BY 3.0 |
| `sfx_fr_all_leaves_5.ogg` | [Footsteps on leaves.wav](https://freesound.org/s/235514/) | ceberation | CC BY 3.0 |
| `sfx_fr_all_throw_*.ogg` | [Airy Whoosh (Left to Right).wav](https://freesound.org/s/243567/) | sonictechtonic | CC BY 3.0 |
| `sfx_fr_all_shakewater_2.ogg` | [dog steps around in water](https://freesound.org/s/243574/) | noctaro | CC BY 3.0 |
| `sfx_fr_tri_happy_2.ogg` | [Horse Nicker 2.wav](https://freesound.org/s/322449/) | GoodListener | CC BY 3.0 |
| `sfx_fr_tig_roar_2.ogg` | [tiger roards at zoo - edit.wav](https://freesound.org/s/347258/) | jeremywen | CC BY 3.0 |
| `sfx_fr_all_stroke_*.ogg` | [Scratching beard cheek with hand](https://freesound.org/s/353293/) | J.Zazvurek | CC BY 3.0 |
| `sfx_fr_all_brush_*.ogg` | [Scratching beard cheek with hand](https://freesound.org/s/353293/) | J.Zazvurek | CC BY 3.0 |
| `sfx_fr_ban_oh_2.ogg` | [Clear Gasp of a little girl](https://freesound.org/s/363541/) | SkyRaeVoicing | CC BY 3.0 |
| `sfx_fr_tig_chuff_2.ogg` | [20170507_horse.snort.wav](https://freesound.org/s/392307/) | dobroide | CC BY 3.0 |
| `sfx_fr_dip_voice_1.ogg` | [Humpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga](https://commons.wikimedia.org/wiki/File%3AHumpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga) | Stimpert A, Peavey L, Friedlaender A, Nowacek D | CC BY 2.5 |
| `sfx_fr_dip_voice_2.ogg` | [Humpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga](https://commons.wikimedia.org/wiki/File%3AHumpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga) | Stimpert A, Peavey L, Friedlaender A, Nowacek D | CC BY 2.5 |
| `sfx_fr_dip_voice_3.ogg` | [Humpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga](https://commons.wikimedia.org/wiki/File%3AHumpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga) | Stimpert A, Peavey L, Friedlaender A, Nowacek D | CC BY 2.5 |
| `sfx_fr_dip_happy_*.ogg` | [Humpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga](https://commons.wikimedia.org/wiki/File%3AHumpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga) | Stimpert A, Peavey L, Friedlaender A, Nowacek D | CC BY 2.5 |
| `sfx_fr_dip_yawn_*.ogg` | [Humpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga](https://commons.wikimedia.org/wiki/File%3AHumpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga) | Stimpert A, Peavey L, Friedlaender A, Nowacek D | CC BY 2.5 |
| `sfx_fr_all_sparkle_*.ogg` | original synthesis, `scripts/make_friend_sounds.py` | — | repository licence |

## Animated game sprites (Crimson Sky)

<!-- app: group=sprites dir=drawable changes=edited -->

Third-party sprites of the space shooter, converted to WebP (the boss images were also cleaned up), and the menu icon of
"A dinosaur at home", rendered from the app's own 3D model. `enemy_a` and
`enemy_b` are pixel-identical to `ship_0000.png` and `ship_0008.png` of the Kenney pack. All the other sprites and
illustrations of the app are listed under "AI-generated content". The two `ic_story_*` icons are drawn by a script of this
repository, without AI.

| Local file | Source | Author | License |
|---|---|---|---|
| `dino_home_icon.webp` | [Render of the app's own 3D triceratops](https://github.com/hypedigger/GoodBrainRot) | HypeDigger | [MIT](https://opensource.org/license/mit) |
| `dino_pick_*.webp` (8) | [Renders of the app's own 3D animals](https://github.com/hypedigger/GoodBrainRot) | HypeDigger | [MIT](https://opensource.org/license/mit) |
| `enemy_a.webp`, `enemy_b.webp` | [Pixel Shmup](https://kenney.nl/assets/pixel-shmup) | Kenney | CC0 |
| `ic_story_popup.webp`, `ic_story_evening.webp` (menu icons of the story corner) | Original drawing (`scripts/make_story_icons.py`) | — | repository licence |

## The little laboratory

<!-- app: group=sprites dir=lab changes=none -->

The bench, the volcano, the glassware and every other object are modelled, and their textures painted, by code of this
repository: no downloaded model, photo or texture.

| Local file | Source | Author | License |
|---|---|---|---|
| `*.jpg` | Original (`scripts/make_lab_textures.py`) | — | repository licence |

## Ember Wings (dragon flight game)

<!-- app: group=sprites dir=dragon changes=none -->

The world, the dragon, its rider and the whales are sculpted and painted by scripts of this repository: no downloaded model,
no photo, no AI. The pictures of the menu are renders of the game itself.

| Local file | Source | Author | License |
|---|---|---|---|
| `*.jpg` | Original (`scripts/make_dragon_textures.py`, renders of the game) | — | repository licence |
| `*.bin` | Original (`scripts/make_dragon_model.py`, `scripts/make_dragon_riders.py`) | — | repository licence |

## AI-generated content

<!-- app: group=ai changes=none -->

Everything below was generated on the author's own computer; no online service. The voices were designed from a text
description (Qwen3-TTS VoiceDesign), then used as the reference of the spoken clips: they imitate no real person.

| Local file | Source | Author | License |
|---|---|---|---|
| `voice/**` (all the spoken words, 5 languages) | [Qwen3-TTS 12Hz 1.7B (VoiceDesign and Base)](https://huggingface.co/Qwen/Qwen3-TTS-12Hz-1.7B-Base) | Qwen team | Model: Apache 2.0 |
| `cs_*.ogg`, `vv_*.ogg`, `dg_m_*.ogg`, `gz_lofi.ogg` (music of the games), `sfx_sig_ball.ogg`, `sfx_sig_hole.ogg` (fanfares) | [MusicGen large](https://huggingface.co/facebook/musicgen-large) | Meta | Model weights: CC BY-NC 4.0 |
| `jobs/*.jpg` (the 52 pictures of the jobs quiz) | [Z-Image Turbo](https://huggingface.co/Tongyi-MAI/Z-Image-Turbo) | Tongyi-MAI | Model: Apache 2.0 |
| `hunt_play.webp`, `hunt_kitchen.webp`, `ic_*.webp`, `quiz_*.webp`, `let_*.webp`, `num_*.webp`, `menu_*.webp`, `games_island.webp`, `stars_bg_*.webp`, `gz_*.webp`, `vr_*.webp`, `vf_*.webp`, `vv_*.webp`, `cs_*.webp`, `ship_*.webp`, `boss_s*.webp`, `miniboss_s.webp` (icons, letters, menus, scenery, vehicles, ships and bosses of the games; `ic_jelly.webp` and `ic_house.webp` are not among them: they are pictures of the game itself, drawn by our own 3D code) | [Z-Image Turbo](https://huggingface.co/Tongyi-MAI/Z-Image-Turbo) | Tongyi-MAI | Model: Apache 2.0 |
| `vl_fire_film.webp` (Cerberus Village: the burning dog brought to life from its own picture) | [Wan 2.2](https://huggingface.co/Wan-AI/Wan2.2-I2V-A14B) | Wan-AI | Model: Apache 2.0 |
| `vl_*.webp` (Cerberus Village: grounds, buildings, plants, the three-headed dog and what it becomes; cut out and retouched by scripts) | [Z-Image Turbo](https://huggingface.co/Tongyi-MAI/Z-Image-Turbo) | Tongyi-MAI | Model: Apache 2.0 |
| `school_*.webp` (menu icons of the letters and numbers activities, assembled by a script of this repository from the stickers above and shapes drawn by the script) | [Z-Image Turbo](https://huggingface.co/Tongyi-MAI/Z-Image-Turbo) | Tongyi-MAI | Model: Apache 2.0 |
| `pg_*.webp` (ball game: the three places, standing and lying, and the lanterns, gems and pearls; the launchers and the baskets are drawn by a script of this repository) | [Z-Image Turbo](https://huggingface.co/Tongyi-MAI/Z-Image-Turbo) | Tongyi-MAI | Model: Apache 2.0 |
| `drawn_*.webp` (animals of the letters that come alive, drawn entirely by a script of this repository) | — | — | repository licence |

## Pictures computed for the app

<!-- app: group=ai changes=none -->

The treasure chest, the coin and the star of the reward celebration: modelled with distance functions and rendered by
`scripts/make_celebration_art.py` (no model, no AI, nothing downloaded).

| Local file | Source | Author | License |
|---|---|---|---|
| `fx_*.webp` | Original rendering (`scripts/make_celebration_art.py`) | — | repository licence |
| `logo_*.webp`, `title_lantern*.webp` (titles of the games, in each language) | Original rendering (`scripts/make_title_logos.py`) | — | repository licence |
| `logo_dino.webp` and its glow (five languages) | Original, lettering drawn with Z-Image Turbo, cut out by `scripts/make_steel_title.py` | — | repository licence |
| `po_mine*.webp`, `po_boat*.webp`, `po_boa*.webp` (launch screens of the mine, the boat and the boa) | Original, drawn with Z-Image Turbo, retouched and cut out for the animation | — | repository licence |
| `logo_boa.webp` (five languages) | Original, lettering drawn with Z-Image Turbo | — | repository licence |

## Fonts

<!-- app: group=fonts dir=font changes=none -->

All under the SIL Open Font License 1.1 (full text in `licenses/OFL-1.1.txt`, shipped in the app). Rubik is reduced to
the Latin and Cyrillic alphabets, as static instances.

| Local file | Source | Author | License |
|---|---|---|---|
| `rubik_black.ttf`, `rubik_black_italic.ttf`, `rubik_bold.ttf`, `rubik_medium.ttf` | [Rubik](https://github.com/googlefonts/rubik) | Copyright 2015 The Rubik Project Authors | [OFL 1.1](https://scripts.sil.org/OFL) |
| `ecole_medium.ttf` | [Rubik](https://github.com/googlefonts/rubik), modified: school letter shapes for *a* and *l* (`scripts/make_school_font.py`) | Copyright 2015 The Rubik Project Authors | [OFL 1.1](https://scripts.sil.org/OFL) |
| `creepster.ttf` | [Creepster](https://fonts.google.com/specimen/Creepster) | Copyright (c) 2011, Font Diner, Inc, with Reserved Font Names "Creepster" | [OFL 1.1](https://scripts.sil.org/OFL) |
| `title_stone.ttf` | [Seymour One](https://fonts.google.com/specimen/Seymour+One), reduced to the characters used | Copyright 2011 The Seymour One Project Authors | [OFL 1.1](https://scripts.sil.org/OFL) |
| `title_metal.ttf` | [Russo One](https://fonts.google.com/specimen/Russo+One), reduced to the characters used | Copyright (c) 2011-2012, Jovanny Lemonad, with Reserved Font Name "Russo" | [OFL 1.1](https://scripts.sil.org/OFL) |
| `title_ice.ttf` | [Rubik](https://github.com/googlefonts/rubik), modified: every curve hewn into flat cuts (`scripts/make_ice_font.py`); also the shape of the ice numbers of the yeti game | Copyright 2015 The Rubik Project Authors | [OFL 1.1](https://scripts.sil.org/OFL) |
| `title_gold.ttf` | [Cinzel](https://fonts.google.com/specimen/Cinzel), and [Cormorant Garamond](https://fonts.google.com/specimen/Cormorant+Garamond) in Russian (`font-ru`), one weight each, reduced to the characters used | Copyright 2020 The Cinzel Project Authors; Copyright 2015 The Cormorant Project Authors | [OFL 1.1](https://scripts.sil.org/OFL) |

## Instrument samples ("realistic sound" option)

<!-- app: group=sounds section=instruments dir=instruments changes=reencoded -->

Downloaded by `scripts/fetch_instruments.ps1` (byte-identical to the files of the repository, then re-encoded to Ogg
Vorbis). That repository releases its samples under CC BY 3.0 and names where each one comes from in its
`sample-source-info.txt`: piano and xylophone VSCO 2 Community Edition, bass and electric guitar Karoryfer, acoustic
guitar University of Iowa, nylon guitar Freesound (Quartertone). An earlier version of this file credited the piano to
Salamander Grand Piano (Alexander Holm); nothing in the source repository supports it.

| Local file | Source | Author | License |
|---|---|---|---|
| `instruments/piano/*.ogg`, `instruments/xylophone/*.ogg` | [tonejs-instruments](https://github.com/nbrosowsky/tonejs-instruments) (piano, xylophone) | Nicholaus P. Brosowsky; recordings: Versilian Studios (VSCO 2 Community Edition) | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |
| `instruments/bass/*.ogg`, `instruments/electric/*.ogg` | [tonejs-instruments](https://github.com/nbrosowsky/tonejs-instruments) (electric bass, electric guitar) | Nicholaus P. Brosowsky; recordings: Karoryfer | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |
| `instruments/acoustic/*.ogg` | [tonejs-instruments](https://github.com/nbrosowsky/tonejs-instruments) (acoustic guitar) | Nicholaus P. Brosowsky; recordings: University of Iowa | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |
| `instruments/nylon/*.ogg` | [tonejs-instruments](https://github.com/nbrosowsky/tonejs-instruments) (nylon guitar) | Nicholaus P. Brosowsky; recordings: Quartertone (Freesound) | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |

### Concert band (`assets/concert/`)

Real recordings, several strengths and takes per note, prepared by `scripts/build_concert_samples.py` (trimmed, tuned,
levelled, equalised, encoded as Vorbis). The same recordings play the music of the yeti throw (`res/raw/vv_m_yeti.ogg`,
`scripts/make_yeti_music.py`). Each source repository carries its own CC0 1.0 licence file, which the script checks.

<!-- app: group=sounds section=instruments dir=concert changes=audio -->

| Local file | Source | Author | License |
|---|---|---|---|
| `concert/piano/*.ogg`, `concert/xylophone/*.ogg`, `concert/vibes/*.ogg`, `concert/glock/*.ogg` | [VCSL](https://github.com/sgossner/VCSL) (grand piano, xylophone, vibraphone, glockenspiel) | Versilian Studios | CC0 1.0 |
| `concert/clarinet/*.ogg` | [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE) (clarinet) | Versilian Studios | CC0 1.0 |
| `concert/bass/*.ogg` | [D. Smolken's double bass](https://github.com/sfzinstruments/dsmolken.double-bass) (plucked) | D. Smolken | CC0 1.0 |
| `concert/archtop/*.ogg` | [Shinyguitar](https://github.com/sfzinstruments/karoryfer.shinyguitar) (archtop guitar) | Karoryfer | CC0 1.0 |
| `concert/nylon/*.ogg` | [Spanish Classical Guitar](https://github.com/freepats/spanish-classical-guitar) | FreePats project | CC0 1.0 |
| `concert/ukulele/*.ogg`, `concert/drums/knock_*.ogg` | [Ukulele](https://github.com/freepats/ukulele1) | Mateusz Dąbrowski, FreePats project | CC0 1.0 |
| `concert/accordion/*.ogg` | [Button Accordion HN](https://github.com/freepats/button-accordion-HN) | Jeff Stauffer, michael02022, FreePats project | CC0 1.0 |
| `concert/drums/kick_*.ogg`, `concert/drums/snare_*.ogg`, `concert/drums/hatfoot_*.ogg`, `concert/drums/hat_*.ogg`, `concert/drums/crash_*.ogg`, `concert/drums/stir_*.ogg` | [Swirly Drums](https://github.com/sfzinstruments/karoryfer.swirly-drums) (drums played with brushes) | Karoryfer | CC0 1.0 |
| `concert/drums/shaker_*.ogg`, `concert/drums/tambourine_*.ogg`, `concert/drums/sleigh_*.ogg`, `concert/drums/triangle_*.ogg`, `concert/drums/stick_*.ogg` | [Virtuosity Drums](https://github.com/sfzinstruments/virtuosity_drums) (small percussion) | Versilian Studios, Karoryfer | CC0 1.0 |
| `concert/drums/snap_*.ogg` | [Body Percussion](https://github.com/sfzinstruments/body_percussion) | sfzinstruments | CC0 1.0 |
| `concert/drums/claps_*.ogg`, `concert/drums/applause_*.ogg` | [Body Percussion](https://github.com/sfzinstruments/body_percussion) and [VCSL](https://github.com/sgossner/VCSL) (single hand claps, layered into an audience) | sfzinstruments, Versilian Studios | CC0 1.0 |

## Recordings mixed into the music

<!-- app: group=music dir=raw changes=mixed -->

The music itself is generated (see "AI-generated content"); these real recordings are mixed into two tracks. The Vroum
opening soundtrack (`scripts/make_vroum_intro_audio.py`: pass-by and revving excerpts, pitch-shifted copies) is shared
as a whole under CC BY-SA 3.0.

| Local file | Source | Author | License |
|---|---|---|---|
| `gz_lofi.ogg` (garden birds) | [Birds singing in garden.ogg](https://commons.wikimedia.org/wiki/File:Birds_singing_in_garden.ogg) | ezwa | Public domain |
| `gz_lofi.ogg` (breeze) | [Breeze birds and geese.ogg](https://commons.wikimedia.org/wiki/File:Breeze_birds_and_geese.ogg) | ezwa | Public domain |
| `vv_intro.ogg` (racing car) | [Red Bull-Renault RB5 (2009).ogg](https://commons.wikimedia.org/wiki/File%3ARed_Bull-Renault_RB5_%282009%29.ogg) | Edvvc | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |
| `vv_intro.ogg` (engine revs) | [Ferrari 488 Spider with Fi Exhaust system - engine and exhaust sound](https://commons.wikimedia.org/wiki/File%3AFerrari_488_Spider_with_Fi_Exhaust_system_-_engine_and_exhaust_sound_%28YouTube_52YexV8ube4%29.opus) | FiExhaust | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) |

## Crimson Sky and Vroum sound effects

<!-- app: group=sounds section=arcade dir=raw changes=none -->

The Kenney and rubberduck files are byte-identical to the ones of the packs named here. The synthesized ones come from
`scripts/make_vroum_sfx.py`, `scripts/make_shmup_alarms.py` and earlier versions of these generators.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_shoot.ogg` | [Sci-Fi Sounds](https://kenney.nl/assets/sci-fi-sounds) (`laserSmall_001.ogg`) | Kenney | CC0 |
| `sfx_hit.ogg` | [Sci-Fi Sounds](https://kenney.nl/assets/sci-fi-sounds) (`impactMetal_002.ogg`) | Kenney | CC0 |
| `sfx_explosion.ogg` | [Sci-Fi Sounds](https://kenney.nl/assets/sci-fi-sounds) (`explosionCrunch_003.ogg`) | Kenney | CC0 |
| `sfx_explosion2.ogg` | [Sci-Fi Sounds](https://kenney.nl/assets/sci-fi-sounds) (`explosionCrunch_001.ogg`) | Kenney | CC0 |
| `sfx_explosion_big.ogg` | [Sci-Fi Sounds](https://kenney.nl/assets/sci-fi-sounds) (`lowFrequency_explosion_000.ogg`) | Kenney | CC0 |
| `sfx_debris.ogg` | [Sci-Fi Sounds](https://kenney.nl/assets/sci-fi-sounds) (`explosionCrunch_004.ogg`) | Kenney | CC0 |
| `sfx_rumble.ogg`, `sfx_bomb.ogg` | [Sci-Fi Sounds](https://kenney.nl/assets/sci-fi-sounds) (`lowFrequency_explosion_001.ogg`) | Kenney | CC0 |
| `sfx_sp_liftoff.ogg` (space trip take-off) | [Historical sounds, STS-131 launch](https://www.nasa.gov/historical-sounds/) | NASA | Public domain |
| `sfx_powerup.ogg` | [Sci-Fi Sounds](https://kenney.nl/assets/sci-fi-sounds) (`forceField_000.ogg`) | Kenney | CC0 |
| `sfx_vv_lane.ogg` | [Interface Sounds](https://kenney.nl/assets/interface-sounds) (`click_002.ogg`) | Kenney | CC0 |
| `sfx_vv_gameover.ogg` | [Music Jingles](https://kenney.nl/assets/music-jingles) (`jingles_STEEL13.ogg`) | Kenney | CC0 |
| `sfx_vv_victory.ogg` | [Music Jingles](https://kenney.nl/assets/music-jingles) (`jingles_STEEL07.ogg`) | Kenney | CC0 |
| `sfx_vv_bear.ogg` | [80 CC0 creature SFX](https://opengameart.org/content/80-cc0-creature-sfx) (`monster_05.ogg`) | rubberduck | CC0 |
| `sfx_vv_pick1.ogg`, `sfx_vv_pick2.ogg`, `sfx_vv_pick3.ogg`, `sfx_vv_coin2.ogg`, `sfx_vv_star.ogg`, `sfx_vv_shot.ogg`, `sfx_vv_fanfare2.ogg`, `sfx_vv_beep.ogg` | Original synthesis | — | repository licence |
| `sfx_vv_tick.ogg`, `sfx_vv_count.ogg`, `sfx_vv_go.ogg`, `sfx_vv_jump.ogg`, `sfx_vv_land.ogg`, `sfx_vv_bump.ogg`, `sfx_vv_horn.ogg`, `sfx_vv_crush.ogg`, `sfx_vv_thud.ogg`, `sfx_vv_boom.ogg`, `sfx_vv_turbo.ogg`, `sfx_vv_splash.ogg`, `sfx_vv_success.ogg`, `sfx_vv_fuel.ogg`, `sfx_vv_fanfare.ogg`, `sfx_vv_yahoo.ogg`, `sfx_vv_roar.ogg`, `sfx_vv_accel.ogg`, `sfx_vv_stall.ogg`, `sfx_vv_engine.ogg` | Original synthesis (`scripts/make_vroum_sfx.py`) | — | repository licence |
| `sfx_sh_danger.ogg`, `sfx_sh_warning.ogg` | Original synthesis (`scripts/make_shmup_alarms.py`) | — | repository licence |
| `sfx_bv_*.ogg` (Flying Broom) | Original synthesis (`scripts/make_broom_sounds.py`) | — | repository licence |
| `sfx_eq_*.ogg` (Funny Mysteries: garden bell, carrot flute, soap bubble; “Au clair de la lune” is a traditional tune, the waltz was written for the game) | Original synthesis (`scripts/make_sleuth_sounds.py`) | — | repository licence |
| `sfx_end_run.ogg` (end of a game: guitar) | [Spanish Classical Guitar](https://github.com/freepats/spanish-classical-guitar) | FreePats project | CC0 1.0 |
| `sfx_end_run.ogg` (ukulele) | [Ukulele](https://github.com/freepats/ukulele1) | Mateusz Dąbrowski, FreePats project | CC0 1.0 |
| `sfx_end_run.ogg` (double bass) | [D. Smolken's double bass](https://github.com/sfzinstruments/dsmolken.double-bass) | D. Smolken | CC0 1.0 |
| `sfx_end_run.ogg` (vibraphone, glockenspiel) | [VCSL](https://github.com/sgossner/VCSL) | Versilian Studios | CC0 1.0 |
| `sfx_end_run.ogg` (drum) | [Swirly Drums](https://github.com/sfzinstruments/karoryfer.swirly-drums) (drums played with brushes) | Karoryfer | CC0 1.0 |
| `sfx_end_run.ogg` (claves) | [Virtuosity Drums](https://github.com/sfzinstruments/virtuosity_drums) (small percussion) | Versilian Studios, Karoryfer | CC0 1.0 |
| `sfx_pg_*.ogg` (ball game: vibraphone, glockenspiel) | [VCSL](https://github.com/sgossner/VCSL) | Versilian Studios | CC0 1.0 |
| `sfx_pg_lanterns_*.ogg` (ukulele) | [Ukulele](https://github.com/freepats/ukulele1) | Mateusz Dąbrowski, FreePats project | CC0 1.0 |
| `sfx_pg_reef_*.ogg` (archtop guitar) | [Shinyguitar](https://github.com/sfzinstruments/karoryfer.shinyguitar) | Karoryfer | CC0 1.0 |
| `sfx_pg_*_end.ogg` (guitar) | [Spanish Classical Guitar](https://github.com/freepats/spanish-classical-guitar) | FreePats project | CC0 1.0 |
| `sfx_pg_*_end.ogg` (double bass) | [D. Smolken's double bass](https://github.com/sfzinstruments/dsmolken.double-bass) | D. Smolken | CC0 1.0 |
| `sfx_pg_*_shot.ogg`, `sfx_pg_*_end.ogg` (drum) | [Swirly Drums](https://github.com/sfzinstruments/karoryfer.swirly-drums) (drums played with brushes) | Karoryfer | CC0 1.0 |
| `sfx_pg_*_shot.ogg` (claves) | [Virtuosity Drums](https://github.com/sfzinstruments/virtuosity_drums) (small percussion) | Versilian Studios, Karoryfer | CC0 1.0 |
| `sfx_sig_ok.ogg`, `sfx_sig_magic.ogg` (success and magic: xylophone, vibraphone, glockenspiel) | [VCSL](https://github.com/sgossner/VCSL) | Versilian Studios | CC0 1.0 |
| `sfx_sig_ok.ogg` (finger snap) | [Body Percussion](https://github.com/sfzinstruments/body_percussion) | sfzinstruments | CC0 1.0 |
| `sfx_sig_ok.ogg` (double bass) | [D. Smolken's double bass](https://github.com/sfzinstruments/dsmolken.double-bass) | D. Smolken | CC0 1.0 |
| `sfx_vi_gape.ogg` (Cerberus Village: growl) | [Chihuahuas Fight/Growl](https://freesound.org/s/208032/) | Mewsel | CC0 |
| `sfx_vi_fire.ogg` (howl; the flame is an original synthesis) | [Wolf howls.ogg](https://commons.wikimedia.org/wiki/File%3AWolf_howls.ogg) | U.S. Fish and Wildlife Service | Public domain |
| `sfx_vi_peak.ogg` (mountain of fire: roar) | [dragonroar.wav](https://freesound.org/s/185069/) | juryduty | CC0 |
| `sfx_vi_peak.ogg` (roar) | [Lion lament](https://freesound.org/s/223978/) | roman_cgr | CC0 |
| `sfx_vi_peak.ogg` (boom) | [7.wav](https://freesound.org/s/13959/) | adcbicycle | CC0 |
| `sfx_vi_peak.ogg` (boom) | [Concrete block hitting the ground.flac](https://freesound.org/s/93959/) | CGEffex | CC BY 3.0 |
| `sfx_vi_peak.ogg` (boom) | [leafpilehit.wav](https://freesound.org/s/106130/) | j1987 | CC0 |
| `sfx_vi_peak.ogg` (boom) | [Heavy Impacts](https://freesound.org/s/232358/) | RICHERlandTV | CC BY 3.0 |
| `sfx_vi_peak.ogg` (boom) | [Torch_Swinging_ medium speed 1.wav](https://freesound.org/s/426207/) | kev_durr | CC BY 3.0 |
| `sfx_vi_peak.ogg` (roar) | [SRSFX_LargeBeast_LongGrunts.wav](https://freesound.org/s/186673/) | StephenSaldanha | CC BY 3.0 |
| `sfx_vi_peak.ogg` (roar) | [tiger roards at zoo - edit.wav](https://freesound.org/s/347258/) | jeremywen | CC BY 3.0 |
| `sfx_mi_way.ogg` (the gallery's door opens) | [Impact Sounds](https://kenney.nl/assets/impact-sounds) and a guitar of the concert band above (`scripts/make_mine_door_sounds.py`) | Kenney, FreePats project | CC0 |
| `sfx_mi_way.ogg` (gravel) | [Running_Slip_on_Gravel.wav](https://freesound.org/s/138343/) | Tdude9000 | CC BY 3.0 |
| `sfx_mi_*.ogg` (miner's gallery) | Original synthesis (`scripts/make_mine_sounds.py`) | — | repository licence |
| `sfx_mb_roll_*.ogg` (Marble Machine: a marble rolling on wood, metal and glass) | Original synthesis (`scripts/make_marble_roll.py`) | — | repository licence |

## Vroum engine loop

<!-- app: group=sounds section=arcade dir=raw changes=audio -->

A steady 1.6 s full-throttle excerpt, cross-faded into a loop.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_vv_boostloop.ogg` | [Ferrari Scuderia Spider 16M.ogg](https://commons.wikimedia.org/wiki/File%3AFerrari_Scuderia_Spider_16M.ogg) | Edvvc | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) |

## Garden synthesized sounds

<!-- app: group=sounds section=garden dir=raw changes=none -->

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_gz_bamboo*.ogg`, `sfx_gz_buy.ogg`, `sfx_gz_chew*.ogg`, `sfx_gz_coin.ogg`, `sfx_gz_combo*.ogg`, `sfx_gz_dead*.ogg`, `sfx_gz_done*.ogg`, `sfx_gz_error*.ogg`, `sfx_gz_gold*.ogg`, `sfx_gz_launch*.ogg`, `sfx_gz_miss*.ogg`, `sfx_gz_nest*.ogg`, `sfx_gz_newbush*.ogg`, `sfx_gz_slowmo*.ogg`, `sfx_gz_splat*.ogg`, `sfx_gz_sting*.ogg`, `sfx_gz_tick.ogg`, `sfx_gz_timeup*.ogg`, `sfx_gz_watered*.ogg` | Original synthesis (`scripts/make_garden_sfx.py`) | — | repository licence |
| `sfx_gt_saber_loop.ogg` (lightsaber hum) | Original synthesis (`scripts/make_garden_tool_sfx.py`) | — | repository licence |
| `sfx_gt_flame_ignite.ogg`, `sfx_gt_flame_swing.ogg`, `sfx_gt_flame_cut.ogg` | Original synthesis (filtered fire noise, crystal arpeggio, shimmer) | — | repository licence |

## Jumping frog sounds (Freesound, VCSL, VSCO 2 CE — CC0)

<!-- app: group=sounds section=arcade dir=raw changes=layered license=CC0 -->

`sfx_jp_*.ogg`, made by `scripts/make_jump_sounds.py`: real recordings, layered, tuned to the music of the game and mastered.
Everything below is CC0 1.0.

| Freesound | Author | Title | Used for |
|---|---|---|---|
| [VCSL](https://github.com/sgossner/VCSL) | Versilian Studios | Concert Harp, Mark Trees, Wine Glasses, Vibraphone (bowed), Frame Drum | harp notes, stars and shimmer (`jp_note_*`, `jp_star_*`, `jp_shimmer`) |
| [VSCO 2 CE](https://github.com/sgossner/VSCO-2-CE) | Versilian Studios | Cello, Viola and Violin Sections, F Horn, Flute | strings, horn and flute (`jp_glow_*`, `jp_station`, `jp_moon`, `jp_record`) |
| [243763](https://freesound.org/s/243763/) | NickPeeters | gas vuur dakwerken gasbrander luchtballon.wav | rocket (`jp_blast`, `jp_rush`, `jp_spent`), balloon burner (`jp_caught`) |
| [251938](https://freesound.org/s/251938/) | BinaryMonkFlint | frog.mp3 | frog (`jp_frog_*`) |
| [260555](https://freesound.org/s/260555/) | LookIMadeAThing | Basic Fire Whoosh 2 | rocket ignition (`jp_blast`) |
| [326543](https://freesound.org/s/326543/) | sqeeeek | WetFootsteps.wav | wet feet (`jp_land_*`) |
| [382634](https://freesound.org/s/382634/) | kaydinhamby | Soda Fizzing.wav | melting cloud (`jp_melt`) |
| [388035](https://freesound.org/s/388035/) | saturdaysoundguy | Loud Pillow Hit 2.wav | cloud landings (`jp_land_*`) |
| [391945](https://freesound.org/s/391945/) | ssierra1202 | cloth flap | clouds rushing by (`jp_puff_*`), fall (`jp_fall`) |
| [393056](https://freesound.org/s/393056/) | sbaneat | Paracaídas.wav | parachute (`jp_chute`), breath of the jump (`jp_push_*`) |
| [495118](https://freesound.org/s/495118/) | nebulasnails | Wet Splat 1.mp3 | wet feet (`jp_land_*`) |
| [496188](https://freesound.org/s/496188/) | JonasTisell | Whoosh (Clothing Drag) | breath of the jump (`jp_push_*`) |
| [536759](https://freesound.org/s/536759/) | egomassive | Frog.ogg | frog (`jp_frog_*`) |
| [582114](https://freesound.org/s/582114/) | ImadeThisAcc | Pillow Impact [WAV] | cloud landings (`jp_land_*`) |
| [593480](https://freesound.org/s/593480/) | Scottrex05 | Jumping on a trampoline.wav | spring cloud (`jp_spring_*`) |
| [624169](https://freesound.org/s/624169/) | wwstudioswastaken | wet_footsteps_outside_05.flac | wet feet (`jp_land_*`) |
| [637534](https://freesound.org/s/637534/) | kyles | flap flag throw unfurl dramatically, or laundry sheet or blanket.flac | balloon canvas (`jp_caught`), breath of the jump (`jp_push_*`) |
| [640869](https://freesound.org/s/640869/) | CaptainYulef | pillow punch | cloud landings (`jp_land_*`), rocket (`jp_blast`, `jp_rush`, `jp_spent`) |
| [640870](https://freesound.org/s/640870/) | CaptainYulef | pillow punch 2 | cloud landings (`jp_land_*`), spring cloud (`jp_spring_*`) |
| [664929](https://freesound.org/s/664929/) | vestibule-door | rope leathery creaking.wav | basket creak (`jp_caught`) |
| [689246](https://freesound.org/s/689246/) | datsinoil | Rubber Band Thud.wav | spring cloud (`jp_spring_*`) |
| [691911](https://freesound.org/s/691911/) | hollandm | Tongue click 2 | tongue (`jp_lick_*`) |
| [697217](https://freesound.org/s/697217/) | dhallcomposer | Looping Gentle Wind Ambience on an Open Desert Plain.wav | wind (`jp_wind`) |
| [708182](https://freesound.org/s/708182/) | mudflea2 | Elastic band c note | elastic push (`jp_push_*`) |
| [726317](https://freesound.org/s/726317/) | ZIP.Creates | wind 6 | fall (`jp_fall`) |
| [728541](https://freesound.org/s/728541/) | trinitrotoluenedev | Pillow Flump | cloud landings (`jp_land_*`), rescue (`jp_caught`) |
| [728585](https://freesound.org/s/728585/) | needleballista | fast slurp | tongue (`jp_lick_*`) |
| [792927](https://freesound.org/s/792927/) | qubodup | Fine Water Drop | droplets (`jp_land_*`) |
| [802737](https://freesound.org/s/802737/) | clif_creates | Small Frog Croaks | frog (`jp_frog_*`) |
| [842984](https://freesound.org/s/842984/) | Huglex | FallingWhoosh3 | fall (`jp_fall`), breath of the jump (`jp_push_*`), drifting clouds (`jp_drift`) |
| [855953](https://freesound.org/s/855953/) | Nordliecht | 03 - Birds_stereo | meadow birds (`jp_meadow`) |
| [872227](https://freesound.org/s/872227/) | KoimeMatsuchiya | Soft Impact - Pillow Hit | cloud landings (`jp_land_*`) |

## Garden tool sounds (Freesound, CC0)

<!-- app: group=sounds section=garden dir=raw changes=layered license=CC0 -->

`res/raw/sfx_gt_*.ogg`, `sfx_gz_swish*`, `sfx_gz_tchak*` and `sfx_gz_nuke*`: cut, layered and processed by
`scripts/make_garden_tool_sfx.py`.

| Freesound | Author | Title | Used for |
|---|---|---|---|
| [154445](https://freesound.org/s/154445/) | lucaslara | Nail Clippers_1-2.aif | nail clipper (`gt_clip`) |
| [189676](https://freesound.org/s/189676/) | sangtao | cutting nail | nail clipper (`gt_clip`) |
| [788314](https://freesound.org/s/788314/) | RealSquink | Scissors - Kitchen | kitchen scissors (`gt_scis`) |
| [789033](https://freesound.org/s/789033/) | Sadiquecat | Pruning shears Opening and closing Multi-take | pruning shears (`gt_secat`, mini pruner `gt_mini_cut`) |
| [527489](https://freesound.org/s/527489/) | LucasDuff | Teeth Snapping.mp3 | shark shears bite (`gt_shark`) |
| [842171](https://freesound.org/s/842171/) | AardsReal | Basic Metal Clang Free | shark shears / titan axe metal ring (`gt_shark`, `gz_tchak`) |
| [753925](https://freesound.org/s/753925/) | xkeril | Axe chopping wood | titan axe (`gt_axe`, `gz_tchak`) |
| [767326](https://freesound.org/s/767326/) | Hano_van_Dalen | WOODImpt_Large Axe Chopping Small Log_HvD_OwSFX | titan axe TCHAK (`gz_tchak`) |
| [706978](https://freesound.org/s/706978/) | JesterWhoo | Chopping a tree trunk with an Axe. OWI.wav | titan axe (`gt_axe`) |
| [59992](https://freesound.org/s/59992/) | qubodup | Swosh Sword Swing | blade whooshes (`gz_swish`, `gt_axe_swing`, `gt_saber_swing`) |
| [367182](https://freesound.org/s/367182/) | GaussTheWizard | swing.mp3 | blade whooshes (`gz_swish`, `gt_axe_swing`, `gt_saber_swing`) |
| [658323](https://freesound.org/s/658323/) | Tom_Kaszuba | Electric Beard Trimmer. | mustache trimmer motor (`gt_mous_*`) |
| [383446](https://freesound.org/s/383446/) | deleted_user_7146007 | Cordless Drill Drilling Wood | battery mini pruner motor (`gt_mini_*`) |
| [537754](https://freesound.org/s/537754/) | Tim_Verberne | Hedge Trimmer 01.wav | hedge shears and shark shears (`gt_shears`, `gt_shark`) |
| [654598](https://freesound.org/s/654598/) | frenkfurth | Hedge Trimmers 001 | hedge trimmer motor loop (`gt_hedge_loop`) |
| [202767](https://freesound.org/s/202767/) | alimcl24 | Hedgetrimmer.aiff | hedge trimmer cutting (`gt_hedge_cut`) |
| [431741](https://freesound.org/s/431741/) | Stefan021 | Chainsaw - Start Cut and Idle.wav | chainsaw loop (`gt_saw_loop`, `gt_nuke_loop`) |
| [402752](https://freesound.org/s/402752/) | Philadelphus | chainsaw_revving.flac | chainsaw revs (`gt_saw_rev`, `gt_nuke_rev`, `gz_nuke`) |
| [185579](https://freesound.org/s/185579/) | lonemonk | Chainsaw Cutting.wav | chainsaw cutting (`gt_saw_cut`, `gt_nuke_cut`) |
| [592573](https://freesound.org/s/592573/) | magnuswaker | Laser Charge Up (Stronger) | nuclear chainsaw charge (`gt_nuke_rev`, `gz_nuke`) |
| [189630](https://freesound.org/s/189630/) | elliott.klein | Spark | lightsaber ignition spark (`gt_saber_on`) |
| [396470](https://freesound.org/s/396470/) | kev_durr | Electric Sparks.wav | sparks / zaps (`gt_saber_cut`, `gt_nuke_cut`, `gz_nuke`) |
| [452570](https://freesound.org/s/452570/) | kyles | branch breaking forest twig snap crunch.wav | twig snaps (`gt_leaf`) |
| [452109](https://freesound.org/s/452109/) | kyles | branch break snap crunch nice.wav | twig snaps (`gt_leaf`, `gt_secat`) |
| [251464](https://freesound.org/s/251464/) | martian | twig snap classic.wav | twig snaps (`gt_leaf`) |
| [327894](https://freesound.org/s/327894/) | Kreastricon62 | Bush Cut.wav | foliage rustle (`gt_leaf`) |
| [538152](https://freesound.org/s/538152/) | Fupicat | Game Rustle Leaves | foliage rustle (`gt_leaf`) |

## Vroum menu sounds (Freesound / Kenney, CC0 + original synthesis)

<!-- app: group=sounds section=arcade dir=raw changes=layered -->

Menu sounds of the racing game (`res/raw/sfx_vv_ui_*.ogg`), never played during a race. All third-party sources
are CC0 (public domain dedication; credited anyway); trimmed, layered with short synthesized taps and a small
synthetic room, loudness-matched (-20 LUFS), mono Ogg Vorbis.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_vv_ui_start.ogg` (title screen) | Original synthesis (FM glints, sub thumps, filtered noise, detuned saw chord) | — | repository licence |
| `sfx_vv_ui_select.ogg` (pawl click) | [Single_Ratchet-05.wav](https://freesound.org/people/CallFlan/sounds/495238/) | CallFlan | CC0 |
| `sfx_vv_ui_select.ogg` (steel glint) | [Impact Sounds](https://kenney.nl/assets/impact-sounds) (`impactMetal_light_001.ogg`) | Kenney | CC0 |
| `sfx_vv_ui_toggle.ogg` (switch) | [LIGHT SWITCH 018](https://freesound.org/people/leonelmail/sounds/508071/) | leonelmail | CC0 |
| `sfx_vv_ui_toggle.ogg` (latch) | [Box Latch.wav](https://freesound.org/people/Motion_S/sounds/177851/) | Motion_S | CC0 |
| `sfx_vv_ui_confirm.ogg` (gear lever) | [Column Gear Select Up (mono).wav](https://freesound.org/people/E-Audio/sounds/118243/) | E-Audio | CC0 |
| `sfx_vv_ui_confirm.ogg` (clack) | [Clack.wav](https://freesound.org/people/RutgerMuller/sounds/51133/) | RutgerMuller | CC0 |
| `sfx_vv_ui_confirm.ogg` (metal ring) | [Impact Sounds](https://kenney.nl/assets/impact-sounds) (`impactMetal_light_000.ogg`) | Kenney | CC0 |
| `sfx_vv_ui_back.ogg` (ratchet) | [Single_Ratchet-05.wav](https://freesound.org/people/CallFlan/sounds/495238/) | CallFlan | CC0 |
| `sfx_vv_ui_back.ogg` (air puff) | [Wosch!-Luftzisch-1.mp3](https://freesound.org/people/meisterleise/sounds/547449/) | meisterleise | CC0 |
| `sfx_vv_ui_locked.ogg` (latch clack) | [manhole click clack.wav](https://freesound.org/people/rabbydaw/sounds/504877/) | rabbydaw | CC0 |

## Flags (196 countries)

<!-- app: group=flags json=flags.json changes=resized -->

Images: `assets/flags/<iso>.webp`, rendered from the flag SVGs of Wikimedia Commons ("Flag of …"): public domain,
except Oman (Omani Open Government Licence 1.0). Country list, ISO codes and names in the 5 languages: Wikidata (CC0),
some names shortened for children. The source page of each flag is stored in `assets/content/flags.json`.

## BrainRot easter egg sounds (Freesound / OpenGameArt, CC0)

<!-- app: group=sounds section=brain dir=raw changes=layered -->

Home-screen easter egg: squeezing the brain logo, the zombie transformation and the zombie-brain farts.
All sources are CC0 (public domain dedication; credited anyway). Trimmed, faded, loudness-matched,
mono Ogg Vorbis in `res/raw/`.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_br_squeeze.ogg` (squeak) | [squeak toy sounds](https://opengameart.org/content/squeak-toy-sounds) | bart | CC0 |
| `sfx_br_squeeze.ogg` (squish) | [Cartoon Splat](https://freesound.org/people/Breviceps/sounds/445117/) | Breviceps | CC0 |
| `sfx_br_zombify.ogg` (pop) | [S24-24 Comedy cartoon cork pop.wav](https://freesound.org/people/craigsmith/sounds/676000/) | craigsmith | CC0 |
| `sfx_br_zombify.ogg` (sparkles) | [Magic Wand Glitter](https://freesound.org/people/qubodup/sounds/211624/) | qubodup | CC0 |
| `sfx_br_zombify.ogg` (slide whistle) | [SLIDE WHISTLE - 1](https://freesound.org/people/SamuelGremaud/sounds/517633/) | SamuelGremaud | CC0 |
| `sfx_br_zombify.ogg` (voice) | [brains! brains?](https://freesound.org/people/chestnutjam/sounds/399292/) | chestnutjam | CC0 |
| `sfx_br_fart01.ogg`, final toot of `sfx_br_zombify.ogg` | [Fart 3](https://freesound.org/people/Breviceps/sounds/446000/) | Breviceps | CC0 |
| `sfx_br_fart02.ogg`, `sfx_br_fart03.ogg`, `sfx_br_fart11.ogg` | [Farts, loud and flabby x7](https://freesound.org/people/peridactyloptrix/sounds/202528/) | peridactyloptrix | CC0 |
| `sfx_br_fart04.ogg` | [Trumpet Fart](https://freesound.org/people/DSISStudios/sounds/640803/) | DSISStudios | CC0 |
| `sfx_br_fart05.ogg` | [Chair Fart](https://freesound.org/people/Ezcah/sounds/266450/) | Ezcah | CC0 |
| `sfx_br_fart06.ogg` | [Raspberry.aif](https://freesound.org/people/oldedgar/sounds/97979/) | oldedgar | CC0 |
| `sfx_br_fart07.ogg`, `sfx_br_fart_super.ogg` | [WAV Fart Vegan 086](https://freesound.org/people/frenkfurth/sounds/777448/) | frenkfurth | CC0 |
| `sfx_br_fart08.ogg` | [fart_echo.wav](https://freesound.org/people/MokkaCicc/sounds/83093/) | MokkaCicc | CC0 |
| `sfx_br_fart09.ogg` | [Funny Fart Sound Effect](https://freesound.org/people/ManDaKi/sounds/883840/) | ManDaKi | CC0 |
| `sfx_br_fart10.ogg` | [Fart.mp3](https://freesound.org/people/TeddyFerguson/sounds/610067/) | TeddyFerguson | CC0 |
| `sfx_br_fart12.ogg` | [Farts Fake 001.](https://freesound.org/people/frenkfurth/sounds/654573/) | frenkfurth | CC0 |

## Turbo Glisse (boat game) sounds (Freesound / OpenGameArt / Kenney, CC0)

<!-- app: group=sounds section=boat dir=raw changes=layered -->

Sound effects of the boat race (`res/raw/sfx_bt_*.ogg`). All sources are CC0 (public domain dedication;
credited anyway). Mono, trimmed, faded, loudness-matched Ogg Vorbis; the engine and bow-wave loops were
cross-faded into seamless loops; some effects are layered from two sources.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_bt_engine.ogg` (outboard engine loop) | [outboard motor boat idle or slow rattly3 quieter.flac](https://freesound.org/people/kyles/sounds/637742/) | kyles | CC0 |
| `sfx_bt_spray.ogg` (bow-wave loop) | [Sailing boat, bow wave (close perspective)](https://freesound.org/people/Pfannkuchn/sounds/360631/) | Pfannkuchn | CC0 |
| `sfx_bt_splash.ogg` (landing) | [Big Water Splash](https://freesound.org/people/qubodup/sounds/442773/) | qubodup | CC0 |
| `sfx_bt_hop.ogg` (water) | [Skippy Fish water sound collection](https://opengameart.org/content/skippy-fish-water-sound-collection) (`water.ogg`) | jcpmcdonald | CC0 |
| `sfx_bt_hop.ogg` (whoosh) | [Whoosh](https://freesound.org/people/qubodup/sounds/60013/) | qubodup | CC0 |
| `sfx_bt_turbo.ogg` | [Air Whoosh](https://opengameart.org/content/air-whoosh) (`whoosh2_0.wav`) | pyranostudios | CC0 |
| `sfx_bt_bump.ogg` (thump) | [Impact Sounds](https://kenney.nl/assets/impact-sounds) (`impactSoft_heavy_000.ogg`) | Kenney | CC0 |
| `sfx_bt_bump.ogg` (plop) | [100 CC0 SFX](https://opengameart.org/content/100-cc0-sfx) (`plop_01.ogg`) | rubberduck | CC0 |
| `sfx_bt_levelup.ogg` (first note) | [Music Jingles](https://kenney.nl/assets/music-jingles) (`jingles_STEEL16.ogg`) | Kenney | CC0 |
| `sfx_bt_lap.ogg` | [Music Jingles](https://kenney.nl/assets/music-jingles) (`jingles_STEEL10.ogg`) | Kenney | CC0 |
| `sfx_bt_best.ogg` | [Congrats](https://freesound.org/people/Fupicat/sounds/607207/) | Fupicat | CC0 |
| `sfx_bt_starfish.ogg` | [Coin Collect](https://freesound.org/people/Qvantor/sounds/878612/) | Qvantor | CC0 |
| `sfx_bt_bubble.ogg` (pop) | [Pop sounds](https://opengameart.org/content/pop-sounds) (`pop5.ogg`) | cogitollc | CC0 |
| `sfx_bt_bubble.ogg` (glass) | [Interface Sounds](https://kenney.nl/assets/interface-sounds) (`glass_002.ogg`) | Kenney | CC0 |
| `sfx_bt_start.ogg` (race start) | [airhorn-short.wav](https://freesound.org/people/guitarguy1985/sounds/68999/) | guitarguy1985 | CC0 |

## Slingshot game sounds (Freesound recordings via FSD50K, VSCO 2)

<!-- app: group=sounds section=arcade dir=raw changes=layered -->

Sound effects of Badaboum Pastèque (`res/raw/sfx_sl_*.ogg`), made by `scripts/make_sling_sounds.py`: real recordings
trimmed, pitched, layered, limited and loudness-matched, mono Ogg Vorbis. The clips come from the FSD50K dataset
(Eduardo Fonseca et al., Universitat Pompeu Fabra), which redistributes them each under its own licence; only
CC0 and CC BY 3.0 clips are used.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_sl_pull*.ogg`, `sfx_sl_taut*.ogg` | [Balloon_Creak_Long_Twist_2.wav](https://freesound.org/s/234178/) | Terhen | CC BY 3.0 |
| `sfx_sl_pull*.ogg` | [Balloon_Creak_Long_Twist_5.wav](https://freesound.org/s/234204/) | Terhen | CC BY 3.0 |
| `sfx_sl_rub*.ogg` | [Balloon_Creak_Short_Twist_Multiple_4.wav](https://freesound.org/s/234195/) | Terhen | CC BY 3.0 |
| `sfx_sl_pop*.ogg` | [Balloon_Burst_Pop_2.wav](https://freesound.org/s/234172/) | Terhen | CC BY 3.0 |
| `sfx_sl_taut*.ogg` | [Effect-LeatherSqueak-001.wav](https://freesound.org/s/145034/) | D W | CC BY 3.0 |
| `sfx_sl_slack*.ogg`, `sfx_sl_throw*.ogg`, `sfx_sl_punch*.ogg` | [Slap 10](https://freesound.org/s/387753/) | Jagadamba | CC BY 3.0 |
| `sfx_sl_air*.ogg`, `sfx_sl_turn*.ogg` | [Torch_Swinging Quickly 1.wav](https://freesound.org/s/426206/) | kev_durr | CC BY 3.0 |
| `sfx_sl_throw*.ogg`, `sfx_sl_swoosh*.ogg` | [Torch_Swinging_ medium speed 1.wav](https://freesound.org/s/426207/) | kev_durr | CC BY 3.0 |
| `sfx_sl_air*.ogg` | [Fire Torch_Whoosh 2(medium speed).wav](https://freesound.org/s/426209/) | kev_durr | CC BY 3.0 |
| `sfx_sl_whirl*.ogg`, `sfx_sl_turn*.ogg` | [windwand2.aiff](https://freesound.org/s/336014/) | S. Dedalus | CC BY 3.0 |
| `sfx_sl_punch*.ogg`, `sfx_sl_beam*.ogg`, `sfx_sl_shatter*.ogg`, `sfx_sl_rumble*.ogg`, `sfx_sl_grass*.ogg`, `sfx_sl_space*.ogg`, `sfx_sl_bomb*.ogg` | [Concrete block hitting the ground.flac](https://freesound.org/s/93959/) | CGEffex | CC BY 3.0 |
| `sfx_sl_punch*.ogg`, `sfx_sl_thump*.ogg`, `sfx_sl_juice*.ogg`, `sfx_sl_jelly*.ogg`, `sfx_sl_ice*.ogg`, `sfx_sl_softfall*.ogg`, `sfx_sl_grass*.ogg` | [Heavy Impacts](https://freesound.org/s/232358/) | RICHERlandTV | CC BY 3.0 |
| `sfx_sl_juice*.ogg`, `sfx_sl_grapes*.ogg`, `sfx_sl_bomb*.ogg` | [Impacts_Splatter_Pineapple_001.wav](https://freesound.org/s/204026/) | duckduckpony | CC BY 3.0 |
| `sfx_sl_juice*.ogg`, `sfx_sl_jelly*.ogg`, `sfx_sl_grapes*.ogg` | [squish.wav](https://freesound.org/s/88511/) | GagaMan | CC BY 3.0 |
| `sfx_sl_juice*.ogg`, `sfx_sl_jelly*.ogg`, `sfx_sl_grapes*.ogg`, `sfx_sl_bomb*.ogg` | [walk-mud01.wav](https://freesound.org/s/85604/) | JanKoehl | CC BY 3.0 |
| `sfx_sl_wood*.ogg`, `sfx_sl_beam*.ogg`, `sfx_sl_rumble*.ogg`, `sfx_sl_settle*.ogg`, `sfx_sl_grass*.ogg`, `sfx_sl_space*.ogg`, `sfx_sl_drill*.ogg`, `sfx_sl_bounce*.ogg`, `sfx_sl_tap*.ogg` | [Chopping Wood 01](https://freesound.org/s/258040/) | Jagadamba | CC BY 3.0 |
| `sfx_sl_wood*.ogg`, `sfx_sl_beam*.ogg`, `sfx_sl_settle*.ogg`, `sfx_sl_tap*.ogg` | [Axe Chopping.wav](https://freesound.org/s/320376/) | yadronoff | CC BY 3.0 |
| `sfx_sl_rumble*.ogg` | [Falling logs 01](https://freesound.org/s/258042/) | Jagadamba | CC BY 3.0 |
| `sfx_sl_wood*.ogg`, `sfx_sl_beam*.ogg`, `sfx_sl_rumble*.ogg`, `sfx_sl_bounce*.ogg` | [sfx-creaks-1.wav](https://freesound.org/s/158199/) | davilca | CC BY 3.0 |
| `sfx_sl_split*.ogg`, `sfx_sl_bomb*.ogg`, `sfx_sl_drill*.ogg` | [Crunching, Wooden Fence, A.wav](https://freesound.org/s/352207/) | InspectorJ | CC BY 3.0 |
| `sfx_sl_ice*.ogg`, `sfx_sl_shatter*.ogg`, `sfx_sl_icesettle*.ogg` | [Chipping Large Ice Block 2.wav](https://freesound.org/s/426204/) | kev_durr | CC BY 3.0 |
| `sfx_sl_ice*.ogg`, `sfx_sl_shatter*.ogg`, `sfx_sl_icesettle*.ogg` | [Chipping large Ice Block 1.wav](https://freesound.org/s/426205/) | kev_durr | CC BY 3.0 |
| `sfx_sl_ice*.ogg`, `sfx_sl_settle*.ogg` | [Digging, Ice, Hammer, C.wav](https://freesound.org/s/420876/) | InspectorJ | CC BY 3.0 |
| `sfx_sl_ice*.ogg`, `sfx_sl_settle*.ogg` | [Digging, Ice, Hammer, B.wav](https://freesound.org/s/420877/) | InspectorJ | CC BY 3.0 |
| `sfx_sl_ice*.ogg`, `sfx_sl_settle*.ogg` | [Digging, Ice, Hammer, A.wav](https://freesound.org/s/420878/) | InspectorJ | CC BY 3.0 |
| `sfx_sl_shatter*.ogg` | [amy breaking ice.flac](https://freesound.org/s/28658/) | Corsica_S | CC BY 3.0 |
| `sfx_sl_icelean*.ogg` | [Crack and Stress.wav](https://freesound.org/s/70112/) | JustinBW | CC BY 3.0 |
| `sfx_sl_pop*.ogg` | [Balloon Pop](https://freesound.org/s/222373/) | qubodup | CC BY 3.0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_sl_dust*.ogg`, `sfx_sl_sand*.ogg` | [Running_Slip_on_Gravel.wav](https://freesound.org/s/138343/) | Tdude9000 | CC BY 3.0 |
| `sfx_sl_snow*.ogg` | [Snow step 3](https://freesound.org/s/419447/) | Mativve | CC BY 3.0 |
| `sfx_sl_snow*.ogg` | [snow_9.wav](https://freesound.org/s/269856/) | iujhu | CC BY 3.0 |
| `sfx_sl_drill*.ogg` | [Electric drill 1](https://freesound.org/s/387694/) | Jagadamba | CC BY 3.0 |
| `sfx_sl_amb*.ogg` | [Woods NL 01 160603_0902.wav](https://freesound.org/s/346933/) | klankbeeld | CC BY 3.0 |
| `sfx_sl_amb*.ogg` | [surf close 01 Dishoek NL 170510_1137.wav](https://freesound.org/s/392078/) | klankbeeld | CC BY 3.0 |
| `sfx_sl_pull*.ogg` | [Rubber squeeze 8.wav](https://freesound.org/s/330247/) | Adam_N | CC0 |
| `sfx_sl_pull*.ogg`, `sfx_sl_slack*.ogg` | [Leather.wav](https://freesound.org/s/127555/) | romulofs | CC0 |
| `sfx_sl_throw*.ogg` | [Standup_Bass_Stop_Bartok_E1.wav](https://freesound.org/s/383664/) | pjcohen | CC0 |
| `sfx_sl_slack*.ogg`, `sfx_sl_throw*.ogg` | [Standup_Bass_Stop_Bartok_D2.wav](https://freesound.org/s/383645/) | pjcohen | CC0 |
| `sfx_sl_throw*.ogg` | [Standup_Bass_Stop_Bartok_C#2.wav](https://freesound.org/s/383635/) | pjcohen | CC0 |
| `sfx_sl_throw*.ogg` | [Whip Crack Swish](https://freesound.org/s/394099/) | deleted_user_6479820 | CC0 |
| `sfx_sl_throw*.ogg` | [Arrow Loose and Flyby](https://freesound.org/s/394180/) | saturdaysoundguy | CC0 |
| `sfx_sl_throw*.ogg`, `sfx_sl_punch*.ogg`, `sfx_sl_pop*.ogg`, `sfx_sl_bomb*.ogg` | [big thud2.wav](https://freesound.org/s/332668/) | Reitanna | CC0 |
| `sfx_sl_thump*.ogg`, `sfx_sl_softfall*.ogg` | [Body fall_03.wav](https://freesound.org/s/346693/) | Adam_N | CC0 |
| `sfx_sl_thump*.ogg` | [Body fall_02.wav](https://freesound.org/s/346694/) | Adam_N | CC0 |
| `sfx_sl_punch*.ogg` | [PUNCH-BOXING-01.wav](https://freesound.org/s/348244/) | newagesoup | CC0 |
| `sfx_sl_juice*.ogg` | [splat2.ogg](https://freesound.org/s/361030/) | gprosser | CC0 |
| `sfx_sl_jelly*.ogg`, `sfx_sl_softfall*.ogg`, `sfx_sl_grapes*.ogg` | [Soapy Hands](https://freesound.org/s/178021/) | LampEight | CC0 |
| `sfx_sl_split*.ogg` | [Wood - Chopping 4](https://freesound.org/s/386222/) | ldezem | CC0 |
| `sfx_sl_split*.ogg`, `sfx_sl_grapes*.ogg`, `sfx_sl_drill*.ogg` | [Crack of branch 3.wav](https://freesound.org/s/164472/) | Adam_N | CC0 |
| `sfx_sl_lean*.ogg` | [floorboards creaking](https://freesound.org/s/248258/) | stondi | CC0 |
| `sfx_sl_lean*.ogg` | [CHAIR,_WOODEN_SQUEAKS2.wav](https://freesound.org/s/159645/) | rightpurdy | CC0 |
| `sfx_sl_ice*.ogg`, `sfx_sl_icefall*.ogg` | [water - ice - cooler - dropping a chunk of ice into cooler 01.wav](https://freesound.org/s/406073/) | Anthousai | CC0 |
| `sfx_sl_ice*.ogg`, `sfx_sl_icefall*.ogg`, `sfx_sl_settle*.ogg` | [water - ice - cooler - dropping a chunk of ice into cooler 08.wav](https://freesound.org/s/406074/) | Anthousai | CC0 |
| `sfx_sl_ice*.ogg`, `sfx_sl_icefall*.ogg` | [water - ice - cooler - dropping a chunk of ice into cooler 06.wav](https://freesound.org/s/406076/) | Anthousai | CC0 |
| `sfx_sl_icefall*.ogg` | [footsteps - ice 03.wav](https://freesound.org/s/405632/) | Anthousai | CC0 |
| `sfx_sl_icefall*.ogg` | [footsteps - ice 02.wav](https://freesound.org/s/405633/) | Anthousai | CC0 |
| `sfx_sl_ice*.ogg`, `sfx_sl_shatter*.ogg`, `sfx_sl_icesettle*.ogg` | [Ice cracking](https://freesound.org/s/342546/) | timbreknight | CC0 |
| `sfx_sl_pop*.ogg` | [Balloon-Burst-02-edit.wav](https://freesound.org/s/82110/) | Gniffelbaf | CC0 |
| `sfx_sl_pop*.ogg` | [Balloon-Burst-04-edit.wav](https://freesound.org/s/82114/) | Gniffelbaf | CC0 |
| `sfx_sl_pop*.ogg` | [Balloon_Pop.wav](https://freesound.org/s/403570/) | LamaMakesMusic | CC0 |
| `sfx_sl_jelly*.ogg`, `sfx_sl_rub*.ogg`, `sfx_sl_grapes*.ogg`, `sfx_sl_bounce*.ogg` | [7.wav](https://freesound.org/s/13959/) | adcbicycle | CC0 |
| `sfx_sl_dust*.ogg`, `sfx_sl_bomb*.ogg` | [Explosion and Rubble/Debris](https://freesound.org/s/132929/) | CkSned | CC0 |
| `sfx_sl_amb*.ogg` | [Soft Wind Blowing.mp3](https://freesound.org/s/180328/) | Aeonemi | CC0 |
| `sfx_sl_win.ogg`, `sfx_sl_swell.ogg` | [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE) (horns, strings, contrabass, harp, timpani) | Versilian Studios | CC0 |

## Rolling ball game sounds (Kenney CC0 + app instruments)

<!-- app: group=sounds section=arcade dir=raw changes=none -->

`sfx_rl_*.ogg` are built by `scripts/make_ball_sounds.py`: a real material noise laid on a note played by the app's own
sampled instruments (xylophone, nylon guitar, piano, see "Instrument samples"), plus original synthesis.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_rl_*.ogg` (impacts and footsteps) | [Impact Sounds](https://kenney.nl/assets/impact-sounds) | Kenney | CC0 |
| `sfx_rl_*.ogg` (glass) | [Interface Sounds](https://kenney.nl/assets/interface-sounds) | Kenney | CC0 |

## Yeti throw and Jelly animals sounds (Freesound recordings via FSD50K, VSCO 2, VCSL)

<!-- app: group=sounds section=arcade dir=raw changes=layered -->

Sound effects of the yeti throw (`res/raw/sfx_yt_*.ogg`) and of the jelly animals (`res/raw/sfx_gm_*.ogg`), made by
`scripts/make_yeti_jelly_sounds.py`: real recordings trimmed, pitched, layered, limited and loudness-matched, mono Ogg Vorbis.
The clips come from the FSD50K dataset (Eduardo Fonseca et al., Universitat Pompeu Fabra), which redistributes them each under
its own licence; only CC0 and CC BY 3.0 clips are used.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_gm_burst*.ogg`, `sfx_gm_land*.ogg` | [Step 12.wav](https://freesound.org/s/32638/) | carrigsound | CC0 |
| `sfx_gm_boom*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_grab*.ogg`, `sfx_gm_land*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_tick*.ogg` | [PloppyMix_2.wav](https://freesound.org/s/53764/) | digifishmusic | CC BY 3.0 |
| `sfx_yt_hit*.ogg`, `sfx_yt_perfect*.ogg` | [Rubber Metal Wood Impact Collision Bang](https://freesound.org/s/54850/) | qubodup | CC0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_yt_bounce*.ogg`, `sfx_yt_drift*.ogg`, `sfx_yt_hit*.ogg`, `sfx_yt_perfect*.ogg`, `sfx_yt_plop*.ogg`, `sfx_yt_roll*.ogg`, `sfx_ar_snowroll.ogg` | [snowball to door.wav](https://freesound.org/s/65925/) | juskiddink | CC BY 3.0 |
| `sfx_gm_balloon*.ogg` | [Balloon-Burst-02-edit.wav](https://freesound.org/s/82110/) | Gniffelbaf | CC0 |
| `sfx_yt_drum*.ogg`, `sfx_yt_spring*.ogg` | [snapping ruler vibration.aif](https://freesound.org/s/82801/) | payattention | CC0 |
| `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_grab*.ogg`, `sfx_gm_honey*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_tick*.ogg` | [walk-mud01.wav](https://freesound.org/s/85604/) | JanKoehl | CC BY 3.0 |
| `sfx_gm_burst*.ogg`, `sfx_gm_poke*.ogg` | [squish.wav](https://freesound.org/s/88511/) | GagaMan | CC BY 3.0 |
| `sfx_gm_swap*.ogg` | [Squelch_4.wav](https://freesound.org/s/148972/) | Adam_N | CC0 |
| `sfx_gm_swap*.ogg` | [Soapy Hands](https://freesound.org/s/178021/) | LampEight | CC0 |
| `sfx_yt_air*.ogg` | [Soft Wind Blowing.mp3](https://freesound.org/s/180328/) | Aeonemi | CC0 |
| `sfx_gm_thaw*.ogg` | [Ice in glass 5.wav](https://freesound.org/s/211160/) | S. Dedalus | CC BY 3.0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_yt_bounce*.ogg`, `sfx_yt_drift*.ogg`, `sfx_yt_hit*.ogg`, `sfx_yt_perfect*.ogg`, `sfx_yt_roll*.ogg`, `sfx_ar_snowroll.ogg` | [Snow Footsteps Foley 1222014.flac](https://freesound.org/s/215137/) | THEWULFMAN | CC BY 3.0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_yt_glide*.ogg`, `sfx_yt_roll*.ogg`, `sfx_ar_snowroll.ogg` | [Walk Snow](https://freesound.org/s/231852/) | alegemaate | CC0 |
| `sfx_gm_balloon*.ogg` | [Balloon_Burst_Pop_2.wav](https://freesound.org/s/234172/) | Terhen | CC BY 3.0 |
| `sfx_gm_refuse*.ogg` | [Balloon_Creak_Short_Twist_Multiple_4.wav](https://freesound.org/s/234195/) | Terhen | CC BY 3.0 |
| `sfx_yt_joy*.ogg`, `sfx_ar_yeti_3.ogg` | [Creature10.wav](https://freesound.org/s/235373/) | jessepash | CC BY 3.0 |
| `sfx_yt_joy*.ogg`, `sfx_ar_yeti_3.ogg` | [Creature3.wav](https://freesound.org/s/235377/) | jessepash | CC BY 3.0 |
| `sfx_yt_spring*.ogg` | [Door handle spring](https://freesound.org/s/257050/) | Jagadamba | CC BY 3.0 |
| `sfx_yt_spring*.ogg` | [Door handle spring](https://freesound.org/s/257052/) | Jagadamba | CC BY 3.0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_yt_bounce*.ogg`, `sfx_yt_drift*.ogg`, `sfx_yt_hit*.ogg`, `sfx_yt_perfect*.ogg`, `sfx_yt_roll*.ogg`, `sfx_ar_snowroll.ogg` | [Walking on Snow](https://freesound.org/s/262699/) | mamos2 | CC0 |
| `sfx_gm_ice*.ogg` | [Ice 1](https://freesound.org/s/263905/) | JarredGibb | CC0 |
| `sfx_gm_honey*.ogg`, `sfx_gm_swap*.ogg` | [Soapy SQUELCH.wav](https://freesound.org/s/265109/) | nickrave | CC BY 3.0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_yt_bounce*.ogg`, `sfx_yt_drift*.ogg`, `sfx_yt_drum*.ogg`, `sfx_yt_hit*.ogg`, `sfx_yt_roll*.ogg`, `sfx_yt_spring*.ogg`, `sfx_yt_stop*.ogg`, `sfx_ar_snowroll.ogg` | [snow_5.wav](https://freesound.org/s/269847/) | iujhu | CC BY 3.0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_yt_bounce*.ogg`, `sfx_yt_drift*.ogg`, `sfx_yt_drum*.ogg`, `sfx_yt_hit*.ogg`, `sfx_yt_perfect*.ogg`, `sfx_yt_plop*.ogg`, `sfx_yt_roll*.ogg`, `sfx_yt_spring*.ogg`, `sfx_yt_stop*.ogg`, `sfx_ar_snowroll.ogg` | [snow_24.wav](https://freesound.org/s/269860/) | iujhu | CC BY 3.0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_yt_bounce*.ogg`, `sfx_yt_drift*.ogg`, `sfx_yt_drum*.ogg`, `sfx_yt_hit*.ogg`, `sfx_yt_plop*.ogg`, `sfx_yt_roll*.ogg`, `sfx_yt_spring*.ogg`, `sfx_yt_stop*.ogg`, `sfx_ar_snowroll.ogg` | [snow_22.wav](https://freesound.org/s/269864/) | iujhu | CC BY 3.0 |
| `sfx_gm_balloon*.ogg`, `sfx_yt_stop*.ogg` | [Pop Balloon 3.wav](https://freesound.org/s/324529/) | Adam_N | CC0 |
| `sfx_gm_grab*.ogg` | [Rubber squeeze 8.wav](https://freesound.org/s/330247/) | Adam_N | CC0 |
| `sfx_yt_rush*.ogg` | [Winter, Windy (Looped)](https://freesound.org/s/333900/) | TheDweebMan | CC BY 3.0 |
| `sfx_gm_burst*.ogg`, `sfx_gm_grab*.ogg`, `sfx_gm_honey*.ogg`, `sfx_gm_land*.ogg`, `sfx_gm_tick*.ogg` | [wet_rubber_footsteps.wav](https://freesound.org/s/335760/) | j1987 | CC0 |
| `sfx_yt_rush*.ogg` | [windwand2.aiff](https://freesound.org/s/336014/) | S. Dedalus | CC BY 3.0 |
| `sfx_gm_dash*.ogg`, `sfx_gm_shuffle*.ogg` | [blub_short_12.wav](https://freesound.org/s/337467/) | eardeer | CC BY 3.0 |
| `sfx_gm_balloon*.ogg`, `sfx_gm_bloom*.ogg`, `sfx_gm_boom*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_grab*.ogg`, `sfx_gm_ice*.ogg`, `sfx_gm_medal*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_shuffle*.ogg` | [blub_short_16.wav](https://freesound.org/s/337471/) | eardeer | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_boom*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_land*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_refuse*.ogg`, `sfx_gm_shuffle*.ogg`, `sfx_gm_swap*.ogg` | [blub_short_13.wav](https://freesound.org/s/337474/) | eardeer | CC BY 3.0 |
| `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_refuse*.ogg`, `sfx_gm_shuffle*.ogg` | [blub_short_18.wav](https://freesound.org/s/337475/) | eardeer | CC BY 3.0 |
| `sfx_gm_balloon*.ogg`, `sfx_gm_bloom*.ogg`, `sfx_gm_boom*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_grab*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_shuffle*.ogg`, `sfx_gm_tick*.ogg` | [blub_short_17.wav](https://freesound.org/s/337476/) | eardeer | CC BY 3.0 |
| `sfx_gm_honey*.ogg` | [suck_out_6.wav](https://freesound.org/s/337484/) | eardeer | CC BY 3.0 |
| `sfx_gm_star*.ogg` | [blubbels_soft_long_2.wav](https://freesound.org/s/337487/) | eardeer | CC BY 3.0 |
| `sfx_gm_honey*.ogg` | [suck_out_3.wav](https://freesound.org/s/337495/) | eardeer | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_boom*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_honey*.ogg`, `sfx_gm_land*.ogg`, `sfx_gm_locked*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_shuffle*.ogg`, `sfx_gm_swap*.ogg` | [blub_short_21.wav](https://freesound.org/s/337498/) | eardeer | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_boom*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_land*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_shuffle*.ogg`, `sfx_gm_swap*.ogg` | [blub_short_20.wav](https://freesound.org/s/337499/) | eardeer | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_boom*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_egg*.ogg`, `sfx_gm_grab*.ogg`, `sfx_gm_ice*.ogg`, `sfx_gm_medal*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_shuffle*.ogg`, `sfx_gm_tick*.ogg` | [blub_short_2.wav](https://freesound.org/s/337500/) | eardeer | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_boom*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_honey*.ogg`, `sfx_gm_land*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_shuffle*.ogg`, `sfx_gm_swap*.ogg` | [blub_short_19.wav](https://freesound.org/s/337501/) | eardeer | CC BY 3.0 |
| `sfx_gm_balloon*.ogg`, `sfx_gm_bloom*.ogg`, `sfx_gm_boom*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_shuffle*.ogg`, `sfx_gm_swap*.ogg`, `sfx_gm_thaw*.ogg` | [blub_short_4.wav](https://freesound.org/s/337503/) | eardeer | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_boom*.ogg`, `sfx_gm_born*.ogg`, `sfx_gm_bornstar*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_goal*.ogg`, `sfx_gm_ice*.ogg`, `sfx_gm_medal*.ogg`, `sfx_gm_node*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_shuffle*.ogg` | [blub_short_3.wav](https://freesound.org/s/337504/) | eardeer | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_boom*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_honey*.ogg`, `sfx_gm_land*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_shuffle*.ogg`, `sfx_gm_swap*.ogg`, `sfx_gm_thaw*.ogg`, `sfx_gm_tick*.ogg` | [blub_short_7.wav](https://freesound.org/s/337506/) | eardeer | CC BY 3.0 |
| `sfx_gm_shuffle*.ogg` | [suck_in_9.wav](https://freesound.org/s/337508/) | eardeer | CC BY 3.0 |
| `sfx_gm_born*.ogg` | [suck_in_3.wav](https://freesound.org/s/337513/) | eardeer | CC BY 3.0 |
| `sfx_gm_egg*.ogg` | [BabyBirdChirp_Single_Mono_bip.wav](https://freesound.org/s/340861/) | passAirmangrace | CC BY 3.0 |
| `sfx_gm_boom*.ogg` | [splat2.ogg](https://freesound.org/s/361030/) | gprosser | CC0 |
| `sfx_gm_thaw*.ogg`, `sfx_yt_perfect*.ogg` | [Ice Cubes Drop Glass 04.wav](https://freesound.org/s/380273/) | Glitchedtones | CC0 |
| `sfx_yt_stop*.ogg` | [Wood - Chopping 4](https://freesound.org/s/386222/) | ldezem | CC0 |
| `sfx_gm_balloon*.ogg`, `sfx_gm_egg*.ogg`, `sfx_yt_stop*.ogg` | [paper - crumple 02.wav](https://freesound.org/s/398897/) | Anthousai | CC0 |
| `sfx_yt_heave*.ogg`, `sfx_yt_oops*.ogg`, `sfx_ar_yeti_1.ogg`, `sfx_ar_yeti_2.ogg` | [Male grunts and groans](https://freesound.org/s/404327/) | pfranzen | CC BY 3.0 |
| `sfx_gm_ice*.ogg`, `sfx_yt_glide*.ogg` | [footsteps - ice 03.wav](https://freesound.org/s/405632/) | Anthousai | CC0 |
| `sfx_gm_thaw*.ogg`, `sfx_yt_perfect*.ogg` | [water - ice - cooler - dropping a chunk of ice into cooler 01.wav](https://freesound.org/s/406073/) | Anthousai | CC0 |
| `sfx_gm_thaw*.ogg`, `sfx_yt_perfect*.ogg` | [water - ice - cooler - dropping a chunk of ice into cooler 08.wav](https://freesound.org/s/406074/) | Anthousai | CC0 |
| `sfx_gm_thaw*.ogg`, `sfx_yt_perfect*.ogg` | [water - ice - cooler - dropping a chunk of ice into cooler 06.wav](https://freesound.org/s/406076/) | Anthousai | CC0 |
| `sfx_yt_hit*.ogg` | [hit - wooden 04.wav](https://freesound.org/s/406270/) | Anthousai | CC0 |
| `sfx_yt_hit*.ogg` | [hit - wooden 01.wav](https://freesound.org/s/406273/) | Anthousai | CC0 |
| `sfx_yt_hit*.ogg`, `sfx_yt_perfect*.ogg` | [hit - wooden 06.wav](https://freesound.org/s/406276/) | Anthousai | CC0 |
| `sfx_yt_hit*.ogg`, `sfx_yt_perfect*.ogg` | [hit - wooden 09.wav](https://freesound.org/s/406278/) | Anthousai | CC0 |
| `sfx_yt_puff*.ogg`, `sfx_ar_snowpuff_*.ogg` | [Blowing Out Candle_harsh.wav](https://freesound.org/s/406643/) | tlcolbe | CC0 |
| `sfx_yt_puff*.ogg`, `sfx_ar_snowpuff_*.ogg` | [Blowing Out Candle_bigger breath.wav](https://freesound.org/s/406645/) | tlcolbe | CC0 |
| `sfx_yt_stop*.ogg` | [7. Aleteo 2.wav](https://freesound.org/s/409643/) | las98 | CC0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_born*.ogg`, `sfx_gm_bornstar*.ogg`, `sfx_gm_medal*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_star*.ogg` | [Celesta_D6.wav](https://freesound.org/s/410629/) | pjcohen | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_born*.ogg`, `sfx_gm_bornstar*.ogg`, `sfx_gm_calm*.ogg`, `sfx_gm_egg*.ogg`, `sfx_gm_goal*.ogg`, `sfx_gm_medal*.ogg`, `sfx_gm_node*.ogg`, `sfx_gm_note*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_star*.ogg` | [Celesta_E5.wav](https://freesound.org/s/410632/) | pjcohen | CC BY 3.0 |
| `sfx_gm_note*.ogg` | [Celesta_E6.wav](https://freesound.org/s/410637/) | pjcohen | CC BY 3.0 |
| `sfx_gm_note*.ogg`, `sfx_gm_party*.ogg` | [Celesta_C5.wav](https://freesound.org/s/410640/) | pjcohen | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_bornstar*.ogg`, `sfx_gm_note*.ogg`, `sfx_gm_star*.ogg` | [Celesta_C6.wav](https://freesound.org/s/410643/) | pjcohen | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_note*.ogg` | [Celesta_D#4.wav](https://freesound.org/s/410648/) | pjcohen | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_born*.ogg`, `sfx_gm_bornstar*.ogg`, `sfx_gm_calm*.ogg`, `sfx_gm_egg*.ogg`, `sfx_gm_goal*.ogg`, `sfx_gm_medal*.ogg`, `sfx_gm_note*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_star*.ogg` | [Celesta_G5.wav](https://freesound.org/s/410649/) | pjcohen | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_bornstar*.ogg`, `sfx_gm_medal*.ogg`, `sfx_gm_note*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_star*.ogg` | [Celesta_G6.wav](https://freesound.org/s/410651/) | pjcohen | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_note*.ogg` | [Celesta_G4.wav](https://freesound.org/s/410653/) | pjcohen | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_born*.ogg`, `sfx_gm_bornstar*.ogg`, `sfx_gm_calm*.ogg`, `sfx_gm_goal*.ogg`, `sfx_gm_medal*.ogg`, `sfx_gm_node*.ogg`, `sfx_gm_note*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_star*.ogg` | [Celesta_A#5.wav](https://freesound.org/s/410658/) | pjcohen | CC BY 3.0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_egg*.ogg`, `sfx_gm_goal*.ogg`, `sfx_gm_medal*.ogg`, `sfx_gm_party*.ogg` | [Celesta_A#4.wav](https://freesound.org/s/410676/) | pjcohen | CC BY 3.0 |
| `sfx_yt_glide*.ogg` | [Running, Ice, A.wav](https://freesound.org/s/416967/) | InspectorJ | CC BY 3.0 |
| `sfx_gm_ice*.ogg` | [Digging, Ice, Hammer, C.wav](https://freesound.org/s/420876/) | InspectorJ | CC BY 3.0 |
| `sfx_gm_ice*.ogg` | [Digging, Ice, Hammer, A.wav](https://freesound.org/s/420878/) | InspectorJ | CC BY 3.0 |
| `sfx_gm_dash*.ogg` | [Swinging staff whoosh (low) 02.wav](https://freesound.org/s/422496/) | Nightflame | CC BY 3.0 |
| `sfx_gm_dash*.ogg`, `sfx_yt_swing*.ogg` | [Swinging staff whoosh (low) 08.wav](https://freesound.org/s/422498/) | Nightflame | CC BY 3.0 |
| `sfx_yt_swing*.ogg` | [Swinging staff whoosh (strong) 06.wav](https://freesound.org/s/422511/) | Nightflame | CC BY 3.0 |
| `sfx_yt_swing*.ogg` | [Swinging staff whoosh (strong) 10.wav](https://freesound.org/s/422512/) | Nightflame | CC BY 3.0 |
| `sfx_yt_swing*.ogg` | [Swinging staff whoosh (strong) 04.wav](https://freesound.org/s/422513/) | Nightflame | CC BY 3.0 |
| `sfx_gm_thaw*.ogg` | [Chipping Large Ice Block 2.wav](https://freesound.org/s/426204/) | kev_durr | CC BY 3.0 |
| `sfx_gm_ice*.ogg` | [Chipping large Ice Block 1.wav](https://freesound.org/s/426205/) | kev_durr | CC BY 3.0 |
| `sfx_yt_puff*.ogg`, `sfx_ar_snowpuff_*.ogg` | [Torch_Swinging Quickly 1.wav](https://freesound.org/s/426206/) | kev_durr | CC BY 3.0 |
| `sfx_gm_boom*.ogg`, `sfx_gm_shuffle*.ogg`, `sfx_yt_puff*.ogg`, `sfx_ar_snowpuff_*.ogg` | [Torch_Swinging_ medium speed 1.wav](https://freesound.org/s/426207/) | kev_durr | CC BY 3.0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_gm_balloon*.ogg`, `sfx_gm_bloom*.ogg`, `sfx_gm_boom*.ogg`, `sfx_gm_born*.ogg`, `sfx_gm_bornstar*.ogg`, `sfx_gm_burst*.ogg`, `sfx_gm_calm*.ogg`, `sfx_gm_dash*.ogg`, `sfx_gm_egg*.ogg`, `sfx_gm_goal*.ogg`, `sfx_gm_honey*.ogg`, `sfx_gm_ice*.ogg`, `sfx_gm_land*.ogg`, `sfx_gm_locked*.ogg`, `sfx_gm_medal*.ogg`, `sfx_gm_node*.ogg`, `sfx_gm_note*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_poke*.ogg`, `sfx_gm_refuse*.ogg`, `sfx_gm_star*.ogg`, `sfx_gm_swap*.ogg`, `sfx_gm_thaw*.ogg`, `sfx_yt_bounce*.ogg`, `sfx_yt_drift*.ogg`, `sfx_yt_drum*.ogg`, `sfx_yt_end*.ogg`, `sfx_yt_hit*.ogg`, `sfx_yt_perfect*.ogg`, `sfx_yt_plop*.ogg`, `sfx_yt_post*.ogg`, `sfx_yt_record*.ogg`, `sfx_yt_spring*.ogg`, `sfx_yt_star*.ogg`, `sfx_yt_start*.ogg`, `sfx_yt_stop*.ogg` | [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE) (marimba, glockenspiel, drums, sleigh bells, bell tree, timpani, strings, horn) | Versilian Studios | CC0 |
| `sfx_gm_bloom*.ogg`, `sfx_gm_bornstar*.ogg`, `sfx_gm_calm*.ogg`, `sfx_gm_goal*.ogg`, `sfx_gm_medal*.ogg`, `sfx_gm_party*.ogg`, `sfx_gm_star*.ogg`, `sfx_yt_end*.ogg`, `sfx_yt_post*.ogg`, `sfx_yt_record*.ogg`, `sfx_yt_star*.ogg`, `sfx_yt_stop*.ogg` | [VCSL](https://github.com/sgossner/VCSL) (concert harp) | Versilian Studios | CC0 |

## Body trip sounds (OpenGameArt / Wikimedia Commons, CC0)

<!-- app: group=sounds section=body dir=raw changes=layered -->

Touch sounds of the trip through the body (`res/raw/sfx_bd_*.ogg`), built by `scripts/make_body_sounds.py`. All sources are
CC0 (public domain dedication; credited anyway): cut, layered, filtered, loudness-matched, mono Ogg Vorbis. The vibraphone and
bell tree notes come from the menu sounds below (VCSL, CC0).

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_bd_bite*.ogg` | [Apple bite](https://opengameart.org/content/apple-bite) (`apple_bite_0.ogg`) | AntumDeluge | CC0 |
| `sfx_bd_bite*.ogg`, `sfx_bd_munch*.ogg`, `sfx_bd_chew*.ogg` | [7 Eating Crunches](https://opengameart.org/content/7-eating-crunches) | StarNinjas | CC0 |
| `sfx_bd_bite*.ogg`, `sfx_bd_munch*.ogg`, `sfx_bd_chew*.ogg` | [Crunch sounds (cucumber)](https://opengameart.org/content/crunch-sounds-cucumber) | cogitollc | CC0 |
| `sfx_bd_*.ogg` (wet chewing, bubbles, drops, flowing water) | [40 CC0 water / splash / slime SFX](https://opengameart.org/content/40-cc0-water-splash-slime-sfx) | rubberduck | CC0 |
| `sfx_bd_gulp*.ogg` | [202 More Sound Effects](https://opengameart.org/content/202-more-sound-effects) (`Drink_02..04.wav`) | OwlishMedia | CC0 |
| `sfx_bd_gulp*.ogg` | [Liquid, Bottle, Drink Set](https://opengameart.org/content/liquid-bottle-drink-set) (`swallow-01.flac`) | qubodup | CC0 |
| `sfx_bd_gulp*.ogg`, `sfx_bd_belly*.ogg` | [Bubble Sound Effects](https://opengameart.org/content/bubble-sound-effects) (`bubbles-single1..3.wav`) | BMacZero | CC0 |
| `sfx_bd_belly*.ogg` | [Skippy Fish water sound collection](https://opengameart.org/content/skippy-fish-water-sound-collection) (`bubbles.wav`) | jcpmcdonald | CC0 |
| `sfx_bd_cell*.ogg` | [3 Pop Sounds](https://opengameart.org/content/3-pop-sounds) | wubitog | CC0 |
| `sfx_bd_lub*.ogg`, `sfx_bd_dub*.ogg` | [Human heart rate](https://commons.wikimedia.org/wiki/File:Human_heart_rate.flac) | Wilfredor | CC0 |
| `sfx_bd_in*.ogg`, `sfx_bd_out*.ogg` | [Ghost breath](https://opengameart.org/content/ghost-breath) (a real breath, slowed down) | qubodup | CC0 |
| `sfx_bd_in*.ogg` | [Balloon sounds](https://opengameart.org/content/balloon-sounds) (`balloon_inflate.flac`) | AntumDeluge, from d.n.audio.uk | CC0 |

## Menu floating objects sounds (CC0 + original synthesis)

<!-- app: group=sounds section=menus dir=raw changes=layered -->

Tap sounds of the little objects floating in the menus (`res/raw/sfx_mn_*.ogg`, built by `scripts/make_menu_sfx.py`):
one palette per menu theme. All third-party sources are CC0 (public domain dedication; credited anyway); trimmed,
lightly reverberated (synthetic impulse response), loudness-matched, mono Ogg Vorbis.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_mn_home_1..3.ogg` (balloons) | [mouth pop.wav](https://freesound.org/people/Reitanna/sounds/323741/), [mouth pop5.wav](https://freesound.org/people/Reitanna/sounds/323743/), [mouth pop6.wav](https://freesound.org/people/Reitanna/sounds/323742/) | Reitanna | CC0 |
| `sfx_mn_home_4.ogg` (balloons) | [Mouth pop](https://freesound.org/people/fleurescence/sounds/573153/) | fleurescence | CC0 |
| `sfx_mn_music_1..7.ogg` (notes) | Vibraphone, soft mallets — [VCSL](https://github.com/sgossner/VCSL) | Versilian Studios | CC0 |
| `sfx_mn_recog_*.ogg` (butterflies) | Bell Tree, individual hits — [VCSL](https://github.com/sgossner/VCSL); wing flutter synthesized | Versilian Studios | CC0 |
| `sfx_mn_devine_*.ogg` (blocks) | Woodblock + Xylophone, soft mallets — [VCSL](https://github.com/sgossner/VCSL) | Versilian Studios | CC0 |
| `sfx_mn_listen_1..2.ogg` (birds) | [Super Cute Bird Tweets - Short Chirp SFX](https://freesound.org/people/LilMati/sounds/714572/) | LilMati | CC0 |
| `sfx_mn_listen_3..4.ogg` (birds) | [CanaryArtie-2.wav](https://freesound.org/people/ReadeOnly/sounds/85402/) | ReadeOnly | CC0 |
| `sfx_mn_games_*.ogg` (stars) | Original synthesis (soft 8-bit twinkle) | — | repository licence |
| `sfx_mn_create_*.ogg` (crayons) | `drop_002/003/004.ogg` from [Kenney Interface Sounds](https://kenney.nl/assets/interface-sounds) | Kenney | CC0 |
| `sfx_mn_boom_*.ogg` (explosion, all themes) | [Balloon Pop / Christmas cracker / Confetti Cannon](https://freesound.org/people/Breviceps/sounds/458398/) + synthesized low "whoomp", layered with the theme's own sounds above | Breviceps | CC0 |
| `sfx_mn_boom_home.ogg`, `sfx_mn_boom_games.ogg` (glitter) | Glockenspiel, soft — [VCSL](https://github.com/sgossner/VCSL) | Versilian Studios | CC0 |

## Vehicle sounds (Wikimedia Commons)

<!-- app: group=sounds section=vehicles dir=vehicle_sounds changes=audio -->

Hand-picked recordings, trimmed to the clearest ~3.5 s, normalized, mono Ogg Vorbis.

| Local file | Source | Author | License |
|---|---|---|---|
| `vehicle_sounds/car/0.ogg` | [WWS VolkswagenBeetle8211engine.ogg](https://commons.wikimedia.org/wiki/File%3AWWS_VolkswagenBeetle8211engine.ogg) | Work With Sounds / Technical Museum of Slovenia | CC BY 4.0 |
| `vehicle_sounds/car/1.ogg` | [WWS CarPrinzNSU1200C8211horn.ogg](https://commons.wikimedia.org/wiki/File%3AWWS_CarPrinzNSU1200C8211horn.ogg) | Work With Sounds / Technical Museum of Slovenia | CC BY 4.0 |
| `vehicle_sounds/fire_truck/0.ogg` | [WWS FiretruckFordF600-19588211sirens.ogg](https://commons.wikimedia.org/wiki/File%3AWWS_FiretruckFordF600-19588211sirens.ogg) | Work With Sounds / Torsten Nilsson | CC BY 4.0 |
| `vehicle_sounds/fire_truck/1.ogg` | [WWS Firetruck.ogg](https://commons.wikimedia.org/wiki/File%3AWWS_Firetruck.ogg) | Work With Sounds / Werstas | CC BY 4.0 |
| `vehicle_sounds/police/0.ogg` | [WWS Policecarsiren.ogg](https://commons.wikimedia.org/wiki/File%3AWWS_Policecarsiren.ogg) | Work With Sounds / Konrad Gutkowski | CC BY 4.0 |
| `vehicle_sounds/police/1.ogg` | [American police siren i.ogg](https://commons.wikimedia.org/wiki/File%3AAmerican_police_siren_i.ogg) | lezer | Public domain |
| `vehicle_sounds/ambulance/0.ogg` | [Het voorbijrijden van twee ambulances met sirenes - SoundCloud - Beeld en Geluid.ogg](https://commons.wikimedia.org/wiki/File%3AHet_voorbijrijden_van_twee_ambulances_met_sirenes_-_SoundCloud_-_Beeld_en_Geluid.ogg) | Beeld en Geluid | CC BY-SA 3.0 |
| `vehicle_sounds/train/0.ogg` | [Sound of American Train Horn Nathan Airchime P5.ogg](https://commons.wikimedia.org/wiki/File%3ASound_of_American_Train_Horn_Nathan_Airchime_P5.ogg) | WeenyBeany | CC BY 4.0 |
| `vehicle_sounds/train/1.ogg` | [Sound of American Train Horn Nathan Airchime K5LA.ogg](https://commons.wikimedia.org/wiki/File%3ASound_of_American_Train_Horn_Nathan_Airchime_K5LA.ogg) | WeenyBeany | CC BY 4.0 |
| `vehicle_sounds/plane/0.ogg` | [Jet airliner overhead.ogg](https://commons.wikimedia.org/wiki/File%3AJet_airliner_overhead.ogg) | Jud McCranie | CC BY-SA 4.0 |
| `vehicle_sounds/helicopter/0.ogg` | [Helicopter over a lake.ogg](https://commons.wikimedia.org/wiki/File%3AHelicopter_over_a_lake.ogg) | ezwa | Public domain |
| `vehicle_sounds/helicopter/1.ogg` | [Chinook helicopter flying over Greenwich in London.ogg](https://commons.wikimedia.org/wiki/File%3AChinook_helicopter_flying_over_Greenwich_in_London.ogg) | JoBrodie | CC0 |
| `vehicle_sounds/bike/0.ogg` | [Bicycle-bell.wav](https://commons.wikimedia.org/wiki/File%3ABicycle-bell.wav) | Xampi8 | CC BY 3.0 |
| `vehicle_sounds/bike/1.ogg` | [Ding Dong Bicycle Bell A.ogg](https://commons.wikimedia.org/wiki/File%3ADing_Dong_Bicycle_Bell_A.ogg) | TeWeBs | CC BY-SA 4.0 |
| `vehicle_sounds/bus/0.ogg` | [WWS CityBusMANSG220engine.ogg](https://commons.wikimedia.org/wiki/File%3AWWS_CityBusMANSG220engine.ogg) | Work With Sounds / Technical Museum of Slovenia | CC BY 4.0 |
| `vehicle_sounds/bus/1.ogg` | [WWS CityBusMANSG220horn.ogg](https://commons.wikimedia.org/wiki/File%3AWWS_CityBusMANSG220horn.ogg) | Work With Sounds / Technical Museum of Slovenia | CC BY 4.0 |
| `vehicle_sounds/tractor/0.ogg` | [WWS TractorUrsusC342engine.ogg](https://commons.wikimedia.org/wiki/File%3AWWS_TractorUrsusC342engine.ogg) | Work With Sounds / Museum of Municipal Engineering | CC BY 4.0 |
| `vehicle_sounds/tractor/1.ogg` | [WWS TractorLanzBuldogHL12engineinoperation.ogg](https://commons.wikimedia.org/wiki/File%3AWWS_TractorLanzBuldogHL12engineinoperation.ogg) | Work With Sounds / Museum of Municipal Engineering | CC BY 4.0 |
| `vehicle_sounds/boat/0.ogg` | [Cruise ship Albatros ship horn.ogg](https://commons.wikimedia.org/wiki/File%3ACruise_ship_Albatros_ship_horn.ogg) | Tvabutzku1234 | CC0 |
| `vehicle_sounds/boat/1.ogg` | [WWS ShipSodekshipssiren.ogg](https://commons.wikimedia.org/wiki/File%3AWWS_ShipSodekshipssiren.ogg) | Work With Sounds / Museum of Municipal Engineering | CC BY 4.0 |
| `vehicle_sounds/motorcycle/0.ogg` | [Motorbike 2.ogg](https://commons.wikimedia.org/wiki/File%3AMotorbike_2.ogg) | ezwa | Public domain |
| `vehicle_sounds/motorcycle/1.ogg` | [Jawa250 motorbike exhaust sound.ogg](https://commons.wikimedia.org/wiki/File%3AJawa250_motorbike_exhaust_sound.ogg) | Віктор Ходєєв /Viktor Khodyeyev | Public domain |
| `vehicle_sounds/rocket/0.ogg` | [Discovery STS-131 — Sound of Launch.mp3](https://commons.wikimedia.org/wiki/File%3ADiscovery_STS-131_%E2%80%94_Sound_of_Launch.mp3) | NASA | Public domain |
| `vehicle_sounds/rocket/1.ogg` | [Artemis II Live Launch Coverage - Pad Camera Site 4 (KSC-20260401-AU-LMM01-0001-Artemis II Live Launch Coverage Pad Camera Site 4).wav](https://commons.wikimedia.org/wiki/File%3AArtemis_II_Live_Launch_Coverage_-_Pad_Camera_Site_4_%28KSC-20260401-AU-LMM01-0001-Artemis_II_Live_Launch_Coverage_Pad_Camera_Site_4%29.wav) | NASA Kennedy Space Center | Public domain |

## Animal sounds (Wikimedia Commons)

<!-- app: group=sounds section=cries dir=sounds changes=audio -->

Trimmed to the clearest ~3 s, normalized and re-encoded (mono Ogg Vorbis). Dog, elephant and pig: the files first
committed are byte-identical (SHA-1) to the Wikimedia Commons originals named here.

| Local file | Source | Author | License |
|---|---|---|---|
| `sounds/bear.ogg` | [Polar bear sound effect.wav](https://commons.wikimedia.org/wiki/File%3APolar_bear_sound_effect.wav) | Zagzav12 | CC0 |
| `sounds/bee.ogg` | [Bee buzzing sound (animal noises).opus](https://commons.wikimedia.org/wiki/File%3ABee_buzzing_sound_%28animal_noises%29.opus) | Free Sounds Library User Spanac | CC BY 3.0 |
| `sounds/bird.ogg` | [Turdus merula male song at dawn(20s).ogg](https://commons.wikimedia.org/wiki/File%3ATurdus_merula_male_song_at_dawn%2820s%29.ogg) | FoeNyx | CC BY-SA 3.0 |
| `sounds/bison.ogg` | [Buffalo and bison sound effect.wav](https://commons.wikimedia.org/wiki/File:Buffalo_and_bison_sound_effect.wav) | Zagzav12 | CC0 |
| `sounds/cat.ogg` | [Meow.ogg](https://commons.wikimedia.org/wiki/File%3AMeow.ogg) | Dcrosby (English Wikipedia) | CC BY-SA 3.0 |
| `sounds/chimpanzee.ogg` | [Pant-hoot call made by a male chimpanzee.ogg](https://commons.wikimedia.org/wiki/File:Pant-hoot_call_made_by_a_male_chimpanzee.ogg) | Pawel Fedurek et al. | CC BY 4.0 |
| `sounds/crane_bird.ogg` | [Grus grus.ogg](https://commons.wikimedia.org/wiki/File:Grus_grus.ogg) | Волков Владислав Петрович | CC0 |
| `sounds/cricket_insect.ogg` | [Cricket Gryllus bimaculatus Chirps.oga](https://commons.wikimedia.org/wiki/File%3ACricket_Gryllus_bimaculatus_Chirps.oga) | Rickjpelleg | CC BY-SA 4.0 |
| `sounds/crow.ogg` | [Corvus corone - Carrion Crow XC511982.mp3](https://commons.wikimedia.org/wiki/File%3ACorvus_corone_-_Carrion_Crow_XC511982.mp3) | Marie-Lan Taÿ Pamart | CC BY-SA 4.0 |
| `sounds/dog.ogg` | [Barking of a dog 2.ogg](https://commons.wikimedia.org/wiki/File:Barking_of_a_dog_2.ogg) | Amada44 | CC BY-SA 3.0 |
| `sounds/donkey.ogg` | [157763 felix-blume a-donkey-is-braying-in-his-enclosure-in-south-of-france.wav](https://commons.wikimedia.org/wiki/File%3A157763_felix-blume_a-donkey-is-braying-in-his-enclosure-in-south-of-france.wav) | felix-blume | CC0 |
| `sounds/duck.ogg` | [Anas platyrhynchos - Mallard XC62258.mp3](https://commons.wikimedia.org/wiki/File%3AAnas_platyrhynchos_-_Mallard_XC62258.mp3) | Jonathon Jongsma | CC BY-SA 3.0 |
| `sounds/eagle.ogg` | [Crested Serpent Eagle from Dhoni.ogg](https://commons.wikimedia.org/wiki/File:Crested_Serpent_Eagle_from_Dhoni.ogg) | Raghu.kuttan | Public domain |
| `sounds/elephant.ogg` | [Elephant voice - trumpeting.ogg](https://commons.wikimedia.org/wiki/File:Elephant_voice_-_trumpeting.ogg) | தகவலுழவன் | CC0 |
| `sounds/falcon.ogg` | [New Zealand falcon song-12.mp3](https://commons.wikimedia.org/wiki/File:New_Zealand_falcon_song-12.mp3) | Department of Conservation | CC BY 4.0 |
| `sounds/frog.ogg` | [Single Frog Croak.oga](https://commons.wikimedia.org/wiki/File%3ASingle_Frog_Croak.oga) | MichaeltheFox8621 | CC BY-SA 4.0 |
| `sounds/goose.ogg` | [Anser albifrons - Greater White-fronted Goose - XC96532.ogg](https://commons.wikimedia.org/wiki/File%3AAnser_albifrons_-_Greater_White-fronted_Goose_-_XC96532.ogg) | Jonathon Jongsma | CC BY-SA 3.0 |
| `sounds/guinea_pig.ogg` | [Guinea Pig Feeding Wheek.ogg](https://commons.wikimedia.org/wiki/File:Guinea_Pig_Feeding_Wheek.ogg) | Wikimedia Commons uploader | Public domain |
| `sounds/hippopotamus.ogg` | [Hippopotamus sound effect.wav](https://commons.wikimedia.org/wiki/File:Hippopotamus_sound_effect.wav) | Zagzav12 | CC0 |
| `sounds/hyena.ogg` | [Giggling call of a spotted hyena (Crocuta crocuta) - 1472-6785-10-9-S4.oga](https://commons.wikimedia.org/wiki/File:Giggling_call_of_a_spotted_hyena_%28Crocuta_crocuta%29_-_1472-6785-10-9-S4.oga) and parts S6 to S8 | Mathevon N, Koralek A, Weldele M, Glickman S, Theunissen F | CC BY 2.0 |
| `sounds/lion.ogg` | [Lion sound effect.wav](https://commons.wikimedia.org/wiki/File%3ALion_sound_effect.wav) | Zagzav12 | CC0 |
| `sounds/magpie.ogg` | [Pica pica-2015.6.11-part 10.flac](https://commons.wikimedia.org/wiki/File:Pica_pica-2015.6.11-part_10.flac) | Spyros Papanastasiou | CC0 |
| `sounds/monkey.ogg` | [Mantled Howler Monkey (Alouatta palliata) (W ALOUATTA PALLIATA R1 C2).ogg](https://commons.wikimedia.org/wiki/File%3AMantled_Howler_Monkey_%28Alouatta_palliata%29_%28W_ALOUATTA_PALLIATA_R1_C2%29.ogg) | Richard Ranft / The British Library Board | CC BY 4.0 |
| `sounds/orca.ogg` | [Killer whale.ogg](https://commons.wikimedia.org/wiki/File:Killer_whale.ogg) | not stated (public domain) | Public domain |
| `sounds/owl.ogg` | [Strix aluco - Tawny Owl XC500920.mp3](https://commons.wikimedia.org/wiki/File%3AStrix_aluco_-_Tawny_Owl_XC500920.mp3) | Alvaro Ortiz Troncoso | CC BY-SA 4.0 |
| `sounds/parrot.ogg` | [Talking Parrot (Psittacula krameri).ogg](https://commons.wikimedia.org/wiki/File:Talking_Parrot_%28Psittacula_krameri%29.ogg) | Amada44 | CC BY 3.0 |
| `sounds/peacock.ogg` | [Pavo cristatus (call).ogg](https://commons.wikimedia.org/wiki/File%3APavo_cristatus_%28call%29.ogg) | Ke4roh | Public domain |
| `sounds/penguin.ogg` | [Little Penguin (Eudyptula minor).ogg](https://commons.wikimedia.org/wiki/File:Little_Penguin_%28Eudyptula_minor%29.ogg) | Benchill | CC BY 3.0 |
| `sounds/pig.ogg` | [Pig grunt - Erdie.ogg](https://commons.wikimedia.org/wiki/File:Pig_grunt_-_Erdie.ogg) | erdie | CC BY 3.0 |
| `sounds/pigeon.ogg` | [Columba livia - Rock Dove XC541143.mp3](https://commons.wikimedia.org/wiki/File%3AColumba_livia_-_Rock_Dove_XC541143.mp3) | Marie-Lan Taÿ Pamart | CC BY-SA 4.0 |
| `sounds/raccoon.ogg` | [Baby Raccoon Chatter 2.flac](https://commons.wikimedia.org/wiki/File:Baby_Raccoon_Chatter_2.flac) | jnargus | CC BY 3.0 |
| `sounds/rattlesnake.ogg` | [Rattlesnake.ogg](https://commons.wikimedia.org/wiki/File:Rattlesnake.ogg) | U.S. Fish and Wildlife Service | Public domain |
| `sounds/seagull.ogg` | [Larus argentatus - European Herring Gull XC436943.mp3](https://commons.wikimedia.org/wiki/File%3ALarus_argentatus_-_European_Herring_Gull_XC436943.mp3) | Joost van Bruggen | CC BY-SA 4.0 |
| `sounds/snake.ogg` | [Rattlesnake.ogg](https://commons.wikimedia.org/wiki/File%3ARattlesnake.ogg) | U.S. Fish and Wildlife Service | Public domain |
| `sounds/swan.ogg` | [Black Swan call (Cygnus atratus).ogg](https://commons.wikimedia.org/wiki/File:Black_Swan_call_%28Cygnus_atratus%29.ogg) | Marc Anderson | CC BY 4.0 |
| `sounds/tiger.ogg` | [439280 schots angry-tiger.wav](https://commons.wikimedia.org/wiki/File:439280_schots_angry-tiger.wav) | schots | CC0 |
| `sounds/toad.ogg` | [Erdkröte Paarungsruf.OGG](https://commons.wikimedia.org/wiki/File:Erdkr%C3%B6te_Paarungsruf.OGG) | Rabe19 | Public domain |
| `sounds/turkey_bird.ogg` | [Gobbler.ogg](https://commons.wikimedia.org/wiki/File%3AGobbler.ogg) | bod | Public domain |
| `sounds/walrus.ogg` | [Walrus sound effect.wav](https://commons.wikimedia.org/wiki/File:Walrus_sound_effect.wav) | Zagzav12 | CC0 |
| `sounds/whale.ogg` | [Humpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga](https://commons.wikimedia.org/wiki/File%3AHumpback-Whale-Song-and-Foraging-Behavior-on-an-Antarctic-Feeding-Ground-pone.0051214.s001.oga) | Stimpert A, Peavey L, Friedlaender A, Nowacek D | CC BY 2.5 |
| `sounds/wolf.ogg` | [Wolf howls.ogg](https://commons.wikimedia.org/wiki/File%3AWolf_howls.ogg) | U.S. Fish and Wildlife Service | Public domain |

## Animal sounds (Freesound)

<!-- app: group=sounds section=cries dir=sounds changes=audio -->

Trimmed, cleaned of silence, normalized and re-encoded (mono Ogg Vorbis).

| Local file | Source | Author | License |
|---|---|---|---|
| `sounds/cow.ogg` | [Cow mooing in south of France (Limousin)](https://freesound.org/s/163727/) | felix.blume | CC0 |
| `sounds/goat.ogg` | [Single Goat Bleating 2x](https://freesound.org/s/581240/) | Kinoton | CC0 |
| `sounds/hen.ogg` | [Chicken](https://freesound.org/s/435882/) | dersuperanton | CC BY 4.0 |
| `sounds/horse.ogg` | [Horse Whinny, Close, A.wav](https://freesound.org/s/419231/) | InspectorJ | CC BY 4.0 |
| `sounds/rooster.ogg` | [Rooster - Cocorico](https://freesound.org/s/784317/) | Vrymaa | CC0 |
| `sounds/sheep.ogg` | [Ewe baa](https://freesound.org/s/677221/) | satoristudios3 | CC0 |

## BrainRot's house (cat, dog, claw machine, garage, pinball)

<!-- app: group=sounds section=house dir=raw changes=audio -->

Real recordings from [Freesound](https://freesound.org/) (via [FSD50K](https://zenodo.org/record/4060432), each clip kept
under its own licence) and [Impact Sounds](https://kenney.nl/assets/impact-sounds) by Kenney (CC0), picked and listened to
one by one with the app's owner before being added; `sfx_hs_cat_meow.ogg` / `sfx_hs_dog_bark.ogg` reuse the app's existing
cat and dog recordings (see "Animal sounds", above). The garage motor and the claw's motor are the app's own power-tool loop
(`sfx_gt_mini_loop.ogg`, see "Garden tool sounds"), slowed down. Rendered by `scripts/make_house_sounds.py`.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_hs_cat_hello.ogg` | [catwhirr.wav](https://freesound.org/s/415107/) | steffcaffrey | CC0 |
| `sfx_hs_cat_hello_2.ogg` | [Cat Happy Purr/Twit3.wav](https://freesound.org/s/262308/) | steffcaffrey | CC0 |
| `sfx_hs_cat_purr.ogg` | [CatPurr.wav](https://freesound.org/s/401825/) | jochen1988 | CC0 |
| `sfx_hs_cat_purr_2.ogg` | [Mozza the cat (purring close mic.)](https://freesound.org/s/182854/) | pitchtwit | CC0 |
| `sfx_hs_cat_purr_3.ogg` | [Echo Purring.m4a](https://freesound.org/s/427081/) | SelsRoyalNavy | CC0 |
| `sfx_hs_dog_pant.ogg`, `sfx_hs_dog_pant_2.ogg` | [Dog Retreiver fast panting play grunt 15.wav](https://freesound.org/s/221496/) | AGFX | CC0 |
| `sfx_hs_dog_sniff.ogg` | [Dog Sniffing (Near Distance)](https://freesound.org/s/331449/) | ralphwhitehead | CC0 |
| `sfx_hs_pin_plunger.ogg` | [Door handle spring](https://freesound.org/s/257052/) | Jagadamba | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) |
| `sfx_hs_pin_bell_2.ogg` | [Bell Ding](https://freesound.org/s/411749/) | Natty23 | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) |
| `sfx_hs_cat_meow.ogg`, `sfx_hs_cat_meow_small.ogg` | [Meow.ogg](https://commons.wikimedia.org/wiki/File%3AMeow.ogg) | Dcrosby (English Wikipedia) | CC BY-SA 3.0 |
| `sfx_hs_dog_bark.ogg`, `sfx_hs_dog_bark_2.ogg` | [Barking of a dog 2.ogg](https://commons.wikimedia.org/wiki/File:Barking_of_a_dog_2.ogg) | Amada44 | CC BY-SA 3.0 |
| `sfx_hs_claw_motor.ogg` | [Cordless Drill Drilling Wood](https://freesound.org/s/383446/), slowed | deleted_user_7146007 | CC0 |
| `sfx_hs_garage_door.ogg` | [Cordless Drill Drilling Wood](https://freesound.org/s/383446/), slowed, with [Impact Sounds](https://kenney.nl/assets/impact-sounds) | deleted_user_7146007, Kenney | CC0 |
| `sfx_hs_claw_grab.ogg`, `sfx_hs_claw_drop.ogg`, `sfx_hs_pin_flipper.ogg`, `sfx_hs_pin_bumper.ogg`, `sfx_hs_pin_target.ogg`, `sfx_hs_pin_bell.ogg`, `sfx_hs_pin_ball_out.ogg` | [Impact Sounds](https://kenney.nl/assets/impact-sounds) | Kenney | CC0 |

## MPC kits (hip-hop / electro)

`app/src/main/assets/kits/<kit>/<pad>.ogg`, built by `scripts/build_mpc_kits.py` (trim, fades, transposition,
loudness balance, OGG Vorbis). Every source is **CC0 / public domain**, so the processed samples are
redistributed in this repository; attribution below is given as a courtesy. Freesound sounds are used through
their HQ previews and the script re-checks each sound's licence before downloading it. Sonic Pi samples:
github.com/sonic-pi-net/sonic-pi (`etc/samples`, CC0). VCSL: Versilian Community Sample Library,
github.com/sgossner/VCSL (CC0). Synthesized sounds are original work under the repository licence.
Hip-hop kit in C minor, electro kit in A minor: every pitched pad fits the kit's key.

### Hip-hop

<!-- app: group=sounds section=pads dir=kits/hiphop changes=audio license=CC0 -->

| Pad | Source | Note |
|---|---|---|
| `kick` | Freesound [#509597 “Boom Bap Kick 1”](https://freesound.org/s/509597/) by tripjazz |  |
| `snare` | Freesound [#509601 “Boom Bap Snare”](https://freesound.org/s/509601/) by tripjazz |  |
| `clap` | Freesound [#561113 “Clap-13.wav”](https://freesound.org/s/561113/) by Sorinious_Genious |  |
| `hat` | Freesound [#45664 “Zildjian A Custom Hi-Hat Cymbals Closed Hit.WAV”](https://freesound.org/s/45664/) by pjcohen |  |
| `kick2` | Freesound [#131336 “kick HipHop 1.wav”](https://freesound.org/s/131336/) by nahmandub |  |
| `rim` | Freesound [#132418 “Rimshot (sweet)”](https://freesound.org/s/132418/) by Sajmund |  |
| `openhat` | Freesound [#104230 “HHAT Paiste 302+ 14'' semi open FF.wav”](https://freesound.org/s/104230/) by minorr |  |
| `shaker` | Freesound [#792505 “Big Maraca OS 1”](https://freesound.org/s/792505/) by Sadiquecat |  |
| `808_c` | Synthesized by `scripts/build_mpc_kits.py` (original) | 808 bass, C2 |
| `808_eb` | Synthesized by `scripts/build_mpc_kits.py` (original) | 808 bass, E♭2 |
| `808_f` | Synthesized by `scripts/build_mpc_kits.py` (original) | 808 bass, F2 |
| `808_g` | Synthesized by `scripts/build_mpc_kits.py` (original) | 808 bass, G2 |
| `piano_cm` | Piano chord built from VCSL “Grand Piano, Steinway B” samples (C3, D4, G♯4, A♯4) | C minor 7, notes retuned by ±1 semitone |
| `piano_ab` | Piano chord built from VCSL “Grand Piano, Steinway B” samples (G♯2, C4, D4, G♯4) | A♭ major 7 |
| `horn` | Freesound [#350433 “Horn Stabs Entrance”](https://freesound.org/s/350433/) by bevibeldesign | 3rd stab, transposed +2 semitones (C) |
| `crash` | Sonic Pi sample `drum_splash_hard` (from Freesound [#100060](https://freesound.org/s/100060/) by menegass) |  |
| `scratch` | Freesound [#71853 “record_scratch.wav”](https://freesound.org/s/71853/) by ludvique |  |
| `scratch2` | Freesound [#208759 “Babyscratch.wav”](https://freesound.org/s/208759/) by NobodyYouKnowOf |  |
| `vinylstop` | Freesound [#881747 “Vinyl Stop Short”](https://freesound.org/s/881747/) by Qvantor |  |
| `orchhit` | Freesound [#570804 “orchestra hit 2.wav”](https://freesound.org/s/570804/) by soundslikewillem | transposed +3 semitones (C) |
| `yeah` | Freesound [#457917 “funny kids 7 yeah”](https://freesound.org/s/457917/) by phantastonia |  |
| `hey` | Freesound [#57204 “Men Shouting Hey.wav”](https://freesound.org/s/57204/) by Jace |  |
| `snap` | Freesound [#158615 “finger_snap1.wav”](https://freesound.org/s/158615/) by Lumineve |  |
| `airhorn` | Freesound [#581334 “Air Horn Hype.wav”](https://freesound.org/s/581334/) by zar.265 |  |

### Electro

<!-- app: group=sounds section=pads dir=kits/electro changes=audio license=CC0 -->

| Pad | Source | Note |
|---|---|---|
| `kick` | Freesound [#145775 “909 kICK.WAV”](https://freesound.org/s/145775/) by ZeSoundResearchInc. |  |
| `clap` | Freesound [#239906 “Fat clap”](https://freesound.org/s/239906/) by deleted_user_2906614 |  |
| `snare` | Freesound [#172122 “Pendulum__SNARE.wav”](https://freesound.org/s/172122/) by n1ghthawk |  |
| `hat` | Sonic Pi sample `hat_gem` (from Freesound [#273186](https://freesound.org/s/273186/) by IanStarGem) |  |
| `kick2` | Sonic Pi sample `bd_tek` (from Freesound [#171104](https://freesound.org/s/171104/) by DWSD) |  |
| `openhat` | Freesound [#414971 “Classic_TR_909_HatOpen_JdXi_5”](https://freesound.org/s/414971/) by GRD-music- |  |
| `ride` | Sonic Pi sample `ride_tri` (from Freesound [#425449](https://freesound.org/s/425449/) by trivialAccapella) |  |
| `crash` | Freesound [#743638 “Normalized 909 Crash Cymbal”](https://freesound.org/s/743638/) by 3nderium |  |
| `bass_a` | Synthesized by `scripts/build_mpc_kits.py` (original) | pluck bass, A1 |
| `bass_c` | Synthesized by `scripts/build_mpc_kits.py` (original) | pluck bass, C2 |
| `bass_f` | Synthesized by `scripts/build_mpc_kits.py` (original) | pluck bass, F2 |
| `bass_g` | Synthesized by `scripts/build_mpc_kits.py` (original) | pluck bass, G2 |
| `chord_am` | Synthesized by `scripts/build_mpc_kits.py` (original) | supersaw stab, A minor |
| `chord_f` | Synthesized by `scripts/build_mpc_kits.py` (original) | supersaw stab, F major |
| `chord_c` | Synthesized by `scripts/build_mpc_kits.py` (original) | supersaw stab, C major |
| `chord_g` | Synthesized by `scripts/build_mpc_kits.py` (original) | supersaw stab, G major |
| `laser` | Freesound [#361471 “Laser Gun.wav”](https://freesound.org/s/361471/) by zazz.sound.design |  |
| `zap` | Synthesized by `scripts/build_mpc_kits.py` (original) | FM zap |
| `riser` | Freesound [#685256 “Riser sound effect short.wav”](https://freesound.org/s/685256/) by syntheffects |  |
| `boom` | Sonic Pi sample `perc_impact1` (from Freesound [#415578](https://freesound.org/s/415578/) by hullum) |  |
| `robot` | Freesound [#131006 “robot_letsrock-by-shot846.wav”](https://freesound.org/s/131006/) by Shot846 |  |
| `hey` | Freesound [#639864 “Female Voc txt_ Hey 2.wav”](https://freesound.org/s/639864/) by owstu |  |
| `blip` | Sonic Pi sample `elec_ping` (from Freesound [#13119](https://freesound.org/s/13119/) by looppool) |  |
| `cowbell` | Freesound [#519303 “TR08_CowBell01.WAV”](https://freesound.org/s/519303/) by Karman_Lyne |  |

## Face models (magic mirror)

Three small models that find a face and read its expression, run on the device by LiteRT. They are the unmodified files packed in
`face_landmarker.task` (float16, version 1), downloaded from Google's official MediaPipe model storage
(`storage.googleapis.com/mediapipe-models/face_landmarker/`), SHA-256 of the package `64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff`.

<!-- app: group=ai dir=face changes=none -->

| Local file | Source | Author | License |
|---|---|---|---|
| `detector.tflite` | [MediaPipe Face Landmarker, BlazeFace short-range detector](https://huggingface.co/litert-community/MediaPipe-FaceLandmarker) | The MediaPipe Authors (Google) | [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `landmarks.tflite` | [MediaPipe Face Landmarker, face mesh](https://huggingface.co/litert-community/MediaPipe-FaceLandmarker) | The MediaPipe Authors (Google) | [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `expressions.tflite` | [MediaPipe Face Landmarker, blendshapes](https://huggingface.co/litert-community/MediaPipe-FaceLandmarker) | The MediaPipe Authors (Google) | [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0) |

## Secret trail sounds (Kenney CC0, Freesound recordings, original synthesis)

<!-- app: group=sounds section=brain dir=raw changes=layered -->

Sound effects of the secret trail (`res/raw/sfx_tr_*.ogg`), made by `scripts/make_trail_sounds.py`: recordings trimmed,
pitched and layered, some of them already in the app (`sfx_rl_snow_*`, `sfx_rl_paper_1`, `sfx_mb_roll_wood`, see their own
sections), plus original synthesis.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_tr_winch.ogg`, `sfx_tr_books.ogg`, `sfx_tr_chest.ogg`, `sfx_tr_dig.ogg` | [Impact Sounds](https://kenney.nl/assets/impact-sounds) | Kenney | CC0 |
| `sfx_tr_door.ogg` | [opening squeaky wooden door.wav](https://freesound.org/s/216881/) | CastIronCarousel | CC0 |
| `sfx_tr_drawer.ogg` | [RBH_Household_drawer 01.wav](https://freesound.org/s/1008/) | RHumphries | CC BY 3.0 |
| `sfx_tr_pad.ogg` | [Interface Sounds](https://kenney.nl/assets/interface-sounds) | Kenney | CC0 |
| `sfx_tr_ink.ogg`, `sfx_tr_bell.ogg`, `sfx_tr_word.ogg`, `sfx_tr_yarn.ogg` | Original synthesis (`scripts/make_trail_sounds.py`) | — | repository licence |

## Marble machine sounds (Freesound recordings via FSD50K, VSCO 2)

<!-- app: group=sounds section=arcade dir=raw changes=layered -->

Sound effects of the marble machine (`res/raw/sfx_ma_*.ogg`), made by `scripts/make_marble_sounds.py`: real recordings trimmed, pitched, layered, limited and
loudness-matched, mono Ogg Vorbis. The clips come from the FSD50K dataset (Eduardo Fonseca et al., Universitat Pompeu
Fabra), which redistributes them each under its own licence; only CC0 and CC BY 3.0 clips are used.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_ma_spring_*.ogg`, `sfx_ma_peg_*.ogg`, `sfx_ma_hop_*.ogg` | [7.wav](https://freesound.org/s/13959/) | adcbicycle | CC0 |
| `sfx_ma_roll_wood.ogg`, `sfx_ma_roll_table.ogg`, `sfx_ma_roll_metal.ogg`, `sfx_ma_roll_glass.ogg`, `sfx_ma_lift.ogg` | [toycarwheels.wav](https://freesound.org/s/16031/) | hookhead | CC0 |
| `sfx_ma_roll_wood.ogg`, `sfx_ma_roll_table.ogg`, `sfx_ma_roll_metal.ogg`, `sfx_ma_roll_glass.ogg`, `sfx_ma_lift.ogg` | [ridged coin.flac](https://freesound.org/s/31295/) | Corsica_S | CC BY 3.0 |
| `sfx_ma_metal_*.ogg`, `sfx_ma_loop.ogg`, `sfx_ma_roll_wood.ogg`, `sfx_ma_roll_table.ogg`, `sfx_ma_roll_metal.ogg`, `sfx_ma_roll_glass.ogg`, `sfx_ma_lift.ogg` | [pot1.wav](https://freesound.org/s/33931/) | Necrosensual | CC0 |
| `sfx_ma_metal_*.ogg`, `sfx_ma_roll_wood.ogg`, `sfx_ma_roll_table.ogg`, `sfx_ma_roll_metal.ogg`, `sfx_ma_roll_glass.ogg`, `sfx_ma_lift.ogg` | [pot2.wav](https://freesound.org/s/33932/) | Necrosensual | CC0 |
| `sfx_ma_metal_*.ogg` | [bowl 01.wav](https://freesound.org/s/81736/) | Kyster | CC BY 3.0 |
| `sfx_ma_metal_*.ogg` | [gpt03.aif](https://freesound.org/s/88853/) | lsprice | CC BY 3.0 |
| `sfx_ma_metal_*.ogg`, `sfx_ma_bucket_*.ogg` | [gpt05.aif](https://freesound.org/s/88855/) | lsprice | CC BY 3.0 |
| `sfx_ma_metal_*.ogg` | [gpt07.aif](https://freesound.org/s/88857/) | lsprice | CC BY 3.0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_joint_*.ogg`, `sfx_ma_metal_*.ogg`, `sfx_ma_bucket_*.ogg`, `sfx_ma_clink_*.ogg`, `sfx_ma_tube_*.ogg`, `sfx_ma_pile_*.ogg`, `sfx_ma_spring_*.ogg`, `sfx_ma_peg_*.ogg`, `sfx_ma_mill_*.ogg`, `sfx_ma_latch_*.ogg`, `sfx_ma_bar_1a.ogg`, `sfx_ma_bell_3b.ogg`, `sfx_ma_bell_4a.ogg`, `sfx_ma_bar_4b.ogg`, `sfx_ma_bell_4b.ogg` | [md02.aif](https://freesound.org/s/89805/) | lsprice | CC BY 3.0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_table_*.ogg`, `sfx_ma_joint_*.ogg`, `sfx_ma_metal_*.ogg`, `sfx_ma_bucket_*.ogg`, `sfx_ma_hole_*.ogg`, `sfx_ma_bowl_*.ogg`, `sfx_ma_clink_*.ogg`, `sfx_ma_tube_*.ogg`, `sfx_ma_pile_*.ogg`, `sfx_ma_spring_*.ogg`, `sfx_ma_mill_*.ogg`, `sfx_ma_latch_*.ogg`, `sfx_ma_bell_1a.ogg`, `sfx_ma_bar_1b.ogg`, `sfx_ma_bar_2a.ogg` | [md06.aif](https://freesound.org/s/89809/) | lsprice | CC BY 3.0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_table_*.ogg`, `sfx_ma_joint_*.ogg`, `sfx_ma_metal_*.ogg`, `sfx_ma_bucket_*.ogg`, `sfx_ma_hole_*.ogg`, `sfx_ma_bowl_*.ogg`, `sfx_ma_clink_*.ogg`, `sfx_ma_tube_*.ogg`, `sfx_ma_pile_*.ogg`, `sfx_ma_spring_*.ogg`, `sfx_ma_peg_*.ogg`, `sfx_ma_mill_*.ogg`, `sfx_ma_latch_*.ogg`, `sfx_ma_bell_1b.ogg`, `sfx_ma_bell_2a.ogg`, `sfx_ma_bar_2b.ogg`, `sfx_ma_bar_3a.ogg` | [md08.aif](https://freesound.org/s/89811/) | lsprice | CC BY 3.0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_table_*.ogg`, `sfx_ma_joint_*.ogg`, `sfx_ma_metal_*.ogg`, `sfx_ma_bucket_*.ogg`, `sfx_ma_bowl_*.ogg`, `sfx_ma_clink_*.ogg`, `sfx_ma_pile_*.ogg`, `sfx_ma_peg_*.ogg`, `sfx_ma_bell_2b.ogg`, `sfx_ma_bell_3a.ogg`, `sfx_ma_bar_3b.ogg`, `sfx_ma_bar_4a.ogg` | [md09.aif](https://freesound.org/s/89812/) | lsprice | CC BY 3.0 |
| `sfx_ma_pile_*.ogg`, `sfx_ma_roll_wood.ogg`, `sfx_ma_roll_table.ogg`, `sfx_ma_roll_metal.ogg`, `sfx_ma_roll_glass.ogg`, `sfx_ma_lift.ogg` | [mhs06.aif](https://freesound.org/s/89834/) | lsprice | CC BY 3.0 |
| `sfx_ma_bucket_*.ogg`, `sfx_ma_bowl_*.ogg`, `sfx_ma_tube_*.ogg` | [pt01.aif](https://freesound.org/s/89859/) | lsprice | CC BY 3.0 |
| `sfx_ma_hole_*.ogg`, `sfx_ma_tube_*.ogg`, `sfx_ma_roll_wood.ogg`, `sfx_ma_roll_table.ogg`, `sfx_ma_roll_metal.ogg`, `sfx_ma_roll_glass.ogg`, `sfx_ma_lift.ogg` | [pt02.aif](https://freesound.org/s/89860/) | lsprice | CC BY 3.0 |
| `sfx_ma_bucket_*.ogg`, `sfx_ma_hole_*.ogg`, `sfx_ma_bowl_*.ogg`, `sfx_ma_tube_*.ogg`, `sfx_ma_pile_*.ogg`, `sfx_ma_roll_wood.ogg`, `sfx_ma_roll_table.ogg`, `sfx_ma_roll_metal.ogg`, `sfx_ma_roll_glass.ogg`, `sfx_ma_lift.ogg` | [pt08.aif](https://freesound.org/s/89866/) | lsprice | CC BY 3.0 |
| `sfx_ma_metal_*.ogg` | [Pan impact 9.wav](https://freesound.org/s/164581/) | Adam_N | CC0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_snap_*.ogg` | [ticktock_block.wav](https://freesound.org/s/188892/) | plingativator | CC BY 3.0 |
| `sfx_ma_loop.ogg` | [Roul03.aiff](https://freesound.org/s/191172/) | cahen | CC BY 3.0 |
| `sfx_ma_roll_wood.ogg`, `sfx_ma_roll_table.ogg`, `sfx_ma_roll_metal.ogg`, `sfx_ma_roll_glass.ogg`, `sfx_ma_lift.ogg` | [Roulement01.aiff](https://freesound.org/s/191175/) | cahen | CC BY 3.0 |
| `sfx_ma_join_*.ogg`, `sfx_ma_turn_*.ogg`, `sfx_ma_gone.ogg`, `sfx_ma_good.ogg`, `sfx_ma_win.ogg` | [swoosh31.wav](https://freesound.org/s/269298/) | kwahmah_02 | CC BY 3.0 |
| `sfx_ma_hop_*.ogg` | [swoosh35.wav](https://freesound.org/s/269302/) | kwahmah_02 | CC BY 3.0 |
| `sfx_ma_pick_*.ogg` | [swoosh16.wav](https://freesound.org/s/269316/) | kwahmah_02 | CC BY 3.0 |
| `sfx_ma_latch_*.ogg` | [music box - wind up 01.wav](https://freesound.org/s/336608/) | Anthousai | CC0 |
| `sfx_ma_clink_*.ogg` | [Chink_04.wav](https://freesound.org/s/346696/) | Adam_N | CC0 |
| `sfx_ma_clink_*.ogg` | [Chink_03.wav](https://freesound.org/s/346697/) | Adam_N | CC0 |
| `sfx_ma_clink_*.ogg` | [Chink_01.wav](https://freesound.org/s/346699/) | Adam_N | CC0 |
| `sfx_ma_domino_end.ogg`, `sfx_ma_saw_*.ogg`, `sfx_ma_latch_*.ogg`, `sfx_ma_join_*.ogg`, `sfx_ma_turn_*.ogg`, `sfx_ma_gone.ogg`, `sfx_ma_good.ogg`, `sfx_ma_win.ogg` | [Clatter wood_08.wav](https://freesound.org/s/349267/) | Adam_N | CC0 |
| `sfx_ma_spring_*.ogg` | [Standup_Bass_Stop_Bartok_C#2.wav](https://freesound.org/s/383635/) | pjcohen | CC0 |
| `sfx_ma_spring_*.ogg` | [Standup_Bass_Stop_Bartok_D2.wav](https://freesound.org/s/383645/) | pjcohen | CC0 |
| `sfx_ma_spring_*.ogg` | [Standup_Bass_Stop_Bartok_E1.wav](https://freesound.org/s/383664/) | pjcohen | CC0 |
| `sfx_ma_spring_*.ogg` | [Slap 10](https://freesound.org/s/387753/) | Jagadamba | CC BY 3.0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_joint_*.ogg`, `sfx_ma_hole_*.ogg`, `sfx_ma_clink_*.ogg`, `sfx_ma_peg_*.ogg`, `sfx_ma_domino_*.ogg`, `sfx_ma_mill_*.ogg`, `sfx_ma_lift.ogg`, `sfx_ma_pick_*.ogg`, `sfx_ma_turn_*.ogg` | [hit - wooden 04.wav](https://freesound.org/s/406270/) | Anthousai | CC0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_joint_*.ogg`, `sfx_ma_hole_*.ogg`, `sfx_ma_clink_*.ogg`, `sfx_ma_peg_*.ogg`, `sfx_ma_domino_*.ogg`, `sfx_ma_mill_*.ogg`, `sfx_ma_latch_*.ogg`, `sfx_ma_wake.ogg`, `sfx_ma_lift.ogg`, `sfx_ma_pick_*.ogg`, `sfx_ma_turn_*.ogg`, `sfx_ma_undo.ogg` | [hit - wooden 03.wav](https://freesound.org/s/406271/) | Anthousai | CC0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_clink_*.ogg`, `sfx_ma_peg_*.ogg`, `sfx_ma_flap_*.ogg`, `sfx_ma_mill_*.ogg`, `sfx_ma_latch_*.ogg`, `sfx_ma_lift.ogg`, `sfx_ma_drop_*.ogg`, `sfx_ma_pick_*.ogg`, `sfx_ma_join_*.ogg` | [hit - wooden 02.wav](https://freesound.org/s/406272/) | Anthousai | CC0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_joint_*.ogg`, `sfx_ma_clink_*.ogg`, `sfx_ma_domino_*.ogg`, `sfx_ma_flap_*.ogg`, `sfx_ma_latch_*.ogg`, `sfx_ma_roll_wood.ogg`, `sfx_ma_roll_table.ogg`, `sfx_ma_roll_metal.ogg`, `sfx_ma_roll_glass.ogg`, `sfx_ma_lift.ogg`, `sfx_ma_snap_*.ogg`, `sfx_ma_drop_*.ogg`, `sfx_ma_join_*.ogg` | [hit - wooden 01.wav](https://freesound.org/s/406273/) | Anthousai | CC0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_table_*.ogg`, `sfx_ma_bucket_*.ogg`, `sfx_ma_clink_*.ogg`, `sfx_ma_domino_*.ogg`, `sfx_ma_flap_*.ogg`, `sfx_ma_roll_wood.ogg`, `sfx_ma_roll_table.ogg`, `sfx_ma_roll_metal.ogg`, `sfx_ma_roll_glass.ogg`, `sfx_ma_lift.ogg`, `sfx_ma_snap_*.ogg`, `sfx_ma_drop_*.ogg`, `sfx_ma_join_*.ogg`, `sfx_ma_undo.ogg` | [hit - wooden 08.wav](https://freesound.org/s/406274/) | Anthousai | CC0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_joint_*.ogg`, `sfx_ma_domino_*.ogg`, `sfx_ma_lift.ogg`, `sfx_ma_snap_*.ogg`, `sfx_ma_join_*.ogg`, `sfx_ma_ui.ogg` | [hit - wooden 07.wav](https://freesound.org/s/406275/) | Anthousai | CC0 |
| `sfx_ma_domino_*.ogg`, `sfx_ma_lift.ogg` | [hit - wooden 06.wav](https://freesound.org/s/406276/) | Anthousai | CC0 |
| `sfx_ma_table_*.ogg`, `sfx_ma_bucket_*.ogg`, `sfx_ma_saw_*.ogg` | [hit - wooden 05.wav](https://freesound.org/s/406277/) | Anthousai | CC0 |
| `sfx_ma_table_*.ogg`, `sfx_ma_bucket_*.ogg`, `sfx_ma_domino_end.ogg`, `sfx_ma_saw_*.ogg`, `sfx_ma_latch_*.ogg` | [hit - wooden 09.wav](https://freesound.org/s/406278/) | Anthousai | CC0 |
| `sfx_ma_flap_*.ogg` | [hit - wooden spoon - dropped onto counter 04.wav](https://freesound.org/s/406285/) | Anthousai | CC0 |
| `sfx_ma_lift.ogg` | [clock ticking fast](https://freesound.org/s/416619/) | davidqr | CC0 |
| `sfx_ma_bucket_*.ogg`, `sfx_ma_bowl_*.ogg`, `sfx_ma_clink_*.ogg` | [Glass Tap](https://freesound.org/s/427389/) | zembacraftworks | CC0 |
| `sfx_ma_wood_*.ogg`, `sfx_ma_table_*.ogg`, `sfx_ma_roll_wood.ogg`, `sfx_ma_roll_table.ogg`, `sfx_ma_roll_metal.ogg`, `sfx_ma_roll_glass.ogg`, `sfx_ma_lift.ogg`, `sfx_ma_drop_*.ogg`, `sfx_ma_join_*.ogg` | [Tap on Wooden Table](https://freesound.org/s/427393/) | zembacraftworks | CC0 |
| `sfx_ma_domino_*.ogg`, `sfx_ma_saw_*.ogg`, `sfx_ma_mill_*.ogg`, `sfx_ma_loop.ogg`, `sfx_ma_wake.ogg`, `sfx_ma_bar_1a.ogg`, `sfx_ma_bell_1a.ogg`, `sfx_ma_bar_1b.ogg`, `sfx_ma_bell_1b.ogg`, `sfx_ma_bar_2a.ogg`, `sfx_ma_bell_2a.ogg`, `sfx_ma_bar_2b.ogg`, `sfx_ma_bell_2b.ogg`, `sfx_ma_bar_3a.ogg`, `sfx_ma_bell_3a.ogg`, `sfx_ma_bar_3b.ogg`, `sfx_ma_bell_3b.ogg`, `sfx_ma_bar_4a.ogg`, `sfx_ma_bell_4a.ogg`, `sfx_ma_bar_4b.ogg`, `sfx_ma_bell_4b.ogg`, `sfx_ma_join_*.ogg`, `sfx_ma_turn_*.ogg`, `sfx_ma_gone.ogg`, `sfx_ma_ui.ogg`, `sfx_ma_good.ogg`, `sfx_ma_win.ogg` | [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE) | Versilian Studios | CC0 |

## Friends' arena sounds (Freesound recordings via FSD50K, VSCO 2)

<!-- app: group=sounds section=arcade dir=raw changes=layered -->

Sound effects of the friends' arena (`res/raw/sfx_ar_*.ogg`), made by `scripts/make_arena_sounds.py`: real recordings trimmed, pitched, layered, limited and
loudness-matched, mono Ogg Vorbis. The clips come from the FSD50K dataset (Eduardo Fonseca et al., Universitat Pompeu
Fabra), which redistributes them each under its own licence; only CC0 and CC BY 3.0 clips are used.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_ar_hit_*.ogg`, `sfx_ar_bounce_*.ogg`, `sfx_ar_boom_*.ogg`, `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [7.wav](https://freesound.org/s/13959/) | adcbicycle | CC0 |
| `sfx_ar_amb_day.ogg`, `sfx_ar_amb_dusk.ogg` | [20070408.vineyard.night.wav](https://freesound.org/s/33794/) | dobroide | CC BY 3.0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [pot2.wav](https://freesound.org/s/33932/) | Necrosensual | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [squish.wav](https://freesound.org/s/88511/) | GagaMan | CC BY 3.0 |
| `sfx_ar_thud_*.ogg`, `sfx_ar_boom_*.ogg`, `sfx_ar_slab_*.ogg` | [Concrete block hitting the ground.flac](https://freesound.org/s/93959/) | CGEffex | CC BY 3.0 |
| `sfx_ar_light_*.ogg`, `sfx_ar_heavy_*.ogg`, `sfx_ar_hop_*.ogg`, `sfx_ar_land_*.ogg`, `sfx_ar_thud_*.ogg`, `sfx_ar_roll_*.ogg`, `sfx_ar_bush_*.ogg`, `sfx_ar_hit_*.ogg`, `sfx_ar_miss_*.ogg`, `sfx_ar_bounce_*.ogg`, `sfx_ar_boom_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_pick_*.ogg` | [leafpilehit.wav](https://freesound.org/s/106130/) | j1987 | CC0 |
| `sfx_ar_flop_*.ogg` | [Dog Sniffing.wav](https://freesound.org/s/118965/) | esperri | CC0 |
| `sfx_ar_amb_day.ogg`, `sfx_ar_amb_dusk.ogg` | [Tree Rustle 3.aif](https://freesound.org/s/129427/) | le_abbaye_Noirlac | CC BY 3.0 |
| `sfx_ar_thud_*.ogg` | [Running_Slip_on_Gravel.wav](https://freesound.org/s/138343/) | Tdude9000 | CC BY 3.0 |
| `sfx_ar_drop_*.ogg` | [ratSqueak.wav](https://freesound.org/s/143125/) | Zabuhailo | CC0 |
| `sfx_ar_astro_*.ogg` | [Animal - Dog, Retriever (Teen)](https://freesound.org/s/146343/) | colinpoh | CC0 |
| `sfx_ar_bush_*.ogg` | [Crack of branch 3.wav](https://freesound.org/s/164472/) | Adam_N | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Pan impact 9.wav](https://freesound.org/s/164581/) | Adam_N | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Soapy Hands](https://freesound.org/s/178021/) | LampEight | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Roul03.aiff](https://freesound.org/s/191172/) | cahen | CC BY 3.0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_bigroll.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Roulement01.aiff](https://freesound.org/s/191175/) | cahen | CC BY 3.0 |
| `sfx_ar_cloud_*.ogg` | [Baby goat bleating](https://freesound.org/s/200333/) | jsbarrett | CC0 |
| `sfx_ar_prance_*.ogg` | [Kitty Meow](https://freesound.org/s/203121/) | Npeo | CC BY 3.0 |
| `sfx_ar_sneeze_*.ogg` | [Girly sneeze](https://freesound.org/s/221593/) | ahjteam | CC0 |
| `sfx_ar_land_*.ogg`, `sfx_ar_thud_*.ogg`, `sfx_ar_roll_*.ogg`, `sfx_ar_bush_*.ogg`, `sfx_ar_hit_*.ogg`, `sfx_ar_bounce_*.ogg`, `sfx_ar_boom_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_bigroll.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hug.ogg` | [Heavy Impacts](https://freesound.org/s/232358/) | RICHERlandTV | CC BY 3.0 |
| `sfx_ar_sprout_*.ogg` | [Pig - Snort 5 - 96kHz.wav](https://freesound.org/s/233162/) | JarredGibb | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Balloon_Creak_Long_Twist_2.wav](https://freesound.org/s/234178/) | Terhen | CC BY 3.0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_bigroll.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Balloon_Creak_Long_Twist_7.wav](https://freesound.org/s/234202/) | Terhen | CC BY 3.0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Balloon_Creak_Long_Twist_5.wav](https://freesound.org/s/234204/) | Terhen | CC BY 3.0 |
| `sfx_ar_clap.ogg`, `sfx_vv_applause.ogg` | [EndApplause3.wav](https://freesound.org/s/242223/) | ehohnke | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [floorboards creaking](https://freesound.org/s/248258/) | stondi | CC0 |
| `sfx_ar_miss_*.ogg` | [swoosh29.wav](https://freesound.org/s/269285/) | kwahmah_02 | CC BY 3.0 |
| `sfx_ar_hop_*.ogg` | [swoosh23.wav](https://freesound.org/s/269293/) | kwahmah_02 | CC BY 3.0 |
| `sfx_ar_hop_*.ogg`, `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [swoosh31.wav](https://freesound.org/s/269298/) | kwahmah_02 | CC BY 3.0 |
| `sfx_ar_hop_*.ogg` | [swoosh35.wav](https://freesound.org/s/269302/) | kwahmah_02 | CC BY 3.0 |
| `sfx_ar_miss_*.ogg` | [swoosh34.wav](https://freesound.org/s/269303/) | kwahmah_02 | CC BY 3.0 |
| `sfx_ar_swing_*.ogg`, `sfx_ar_fall_*.ogg` | [swoosh05.wav](https://freesound.org/s/269307/) | kwahmah_02 | CC BY 3.0 |
| `sfx_ar_hop_*.ogg` | [swoosh16.wav](https://freesound.org/s/269316/) | kwahmah_02 | CC BY 3.0 |
| `sfx_ar_miss_*.ogg`, `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [swoosh40.wav](https://freesound.org/s/269325/) | kwahmah_02 | CC BY 3.0 |
| `sfx_ar_thud_*.ogg` | [big thud2.wav](https://freesound.org/s/332668/) | Reitanna | CC0 |
| `sfx_ar_prance_*.ogg` | [Cat single meow 2](https://freesound.org/s/334434/) | ebcrosby | CC BY 3.0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Power_Hose_Gen_Turn_On.wav](https://freesound.org/s/340717/) | mickyman5000 | CC0 |
| `sfx_ar_land_*.ogg`, `sfx_ar_thud_*.ogg`, `sfx_ar_bush_*.ogg`, `sfx_ar_hit_*.ogg`, `sfx_ar_bounce_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_bigroll.ogg` | [Body fall_03.wav](https://freesound.org/s/346693/) | Adam_N | CC0 |
| `sfx_ar_hit_*.ogg` | [Body fall_02.wav](https://freesound.org/s/346694/) | Adam_N | CC0 |
| `sfx_ar_slab_*.ogg` | [Clatter wood_08.wav](https://freesound.org/s/349267/) | Adam_N | CC0 |
| `sfx_ar_windup_*.ogg`, `sfx_ar_swing_*.ogg`, `sfx_ar_miss_*.ogg`, `sfx_ar_spin_*.ogg` | [SWITCH SWISH(FS).mp3](https://freesound.org/s/351416/) | tubbers | CC0 |
| `sfx_ar_clack_*.ogg` | [Crunching, Wooden Fence, A.wav](https://freesound.org/s/352207/) | InspectorJ | CC BY 3.0 |
| `sfx_ar_heavy_*.ogg`, `sfx_ar_flop_*.ogg`, `sfx_ar_plates_*.ogg` | [Rabbit Thump on Soil](https://freesound.org/s/386007/) | kessir | CC0 |
| `sfx_ar_bush_*.ogg`, `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [rustling_leaves.wav](https://freesound.org/s/386667/) | laurenmg95 | CC BY 3.0 |
| `sfx_ar_plates_*.ogg` | [Slap 10](https://freesound.org/s/387753/) | Jagadamba | CC BY 3.0 |
| `sfx_ar_fall_*.ogg` | [Arrow Loose and Flyby](https://freesound.org/s/394180/) | saturdaysoundguy | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_inhale.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [inhale](https://freesound.org/s/394732/) | inseedee | CC0 |
| `sfx_ar_woah_*.ogg` | [kids_WOAH.wav](https://freesound.org/s/397317/) | DesignDean | CC0 |
| `sfx_ar_prance_*.ogg` | [OTIS MEOW.aif](https://freesound.org/s/397661/) | blimp66 | CC BY 3.0 |
| `sfx_ar_cyclo_*.ogg` | [owl.wav](https://freesound.org/s/398734/) | Anthousai | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [CRACKLE_07.wav](https://freesound.org/s/399213/) | Mattix | CC BY 3.0 |
| `sfx_ar_light_*.ogg`, `sfx_ar_heavy_*.ogg`, `sfx_ar_hop_*.ogg`, `sfx_ar_land_*.ogg`, `sfx_ar_roll_*.ogg`, `sfx_ar_bigroll.ogg` | [Footstep_Dirt.wav](https://freesound.org/s/403164/) | FallujahQc | CC BY 3.0 |
| `sfx_ar_crest_*.ogg` | [The Indian palm squirrel or three-striped palm squirrel (Funambulus palmarum) (2).mp3](https://freesound.org/s/403889/) | arundasstp | CC BY 3.0 |
| `sfx_ar_block_*.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_pick_*.ogg` | [hit - wooden 04.wav](https://freesound.org/s/406270/) | Anthousai | CC0 |
| `sfx_ar_plates_*.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_pick_*.ogg` | [hit - wooden 03.wav](https://freesound.org/s/406271/) | Anthousai | CC0 |
| `sfx_ar_block_*.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_pick_*.ogg` | [hit - wooden 02.wav](https://freesound.org/s/406272/) | Anthousai | CC0 |
| `sfx_ar_plates_*.ogg`, `sfx_ar_clack_*.ogg` | [hit - wooden 01.wav](https://freesound.org/s/406273/) | Anthousai | CC0 |
| `sfx_ar_block_*.ogg`, `sfx_ar_clack_*.ogg` | [hit - wooden 08.wav](https://freesound.org/s/406274/) | Anthousai | CC0 |
| `sfx_ar_plates_*.ogg`, `sfx_ar_clack_*.ogg` | [hit - wooden 07.wav](https://freesound.org/s/406275/) | Anthousai | CC0 |
| `sfx_ar_bump_*.ogg` | [hit - wooden spoon - dropped onto counter 04.wav](https://freesound.org/s/406285/) | Anthousai | CC0 |
| `sfx_ar_poof_*.ogg` | [Blowing Out Candle_harsh.wav](https://freesound.org/s/406643/) | tlcolbe | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Blowing Out Candle_bigger breath.wav](https://freesound.org/s/406645/) | tlcolbe | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [RAPHEL_Gabriel_2017_2018_bulleLacGrotte.wav](https://freesound.org/s/410792/) | univ_lyon3 | CC0 |
| `sfx_ar_heavy_*.ogg`, `sfx_ar_light_*.ogg`, `sfx_ar_land_*.ogg`, `sfx_ar_hop_*.ogg`, `sfx_ar_thud_*.ogg`, `sfx_ar_roll_*.ogg`, `sfx_ar_bush_*.ogg`, `sfx_ar_windup_*.ogg`, `sfx_ar_hit_*.ogg`, `sfx_ar_miss_*.ogg`, `sfx_ar_bounce_*.ogg`, `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg`, `sfx_ar_pick_*.ogg` | [Crumpling Leaves](https://freesound.org/s/411070/) | Hjkloom11 | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Spray bottle.m4a](https://freesound.org/s/415540/) | TheScarlettWitch89 | CC BY 3.0 |
| `sfx_ar_giggle_*.ogg`, `sfx_ar_clap.ogg` | [Laugh Group of Children.wav](https://freesound.org/s/416703/) | FunWithSound | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_bigroll.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [BEARGrowl_03.wav](https://freesound.org/s/416859/) | tberger2168 | CC BY 3.0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_bigroll.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [BEARGrowl_02.wav](https://freesound.org/s/416860/) | tberger2168 | CC BY 3.0 |
| `sfx_ar_tuft_*.ogg` | [BEARGrowl_01.wav](https://freesound.org/s/416861/) | tberger2168 | CC BY 3.0 |
| `sfx_ar_tuft_*.ogg` | [BEARGrowl_05.wav](https://freesound.org/s/416862/) | tberger2168 | CC BY 3.0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Toy car passing by.wav](https://freesound.org/s/420403/) | domestophonics | CC0 |
| `sfx_ar_hoop_*.ogg` | [Swinging staff whoosh (low) 08.wav](https://freesound.org/s/422498/) | Nightflame | CC BY 3.0 |
| `sfx_ar_hoop_*.ogg` | [Swinging staff whoosh (strong) 06.wav](https://freesound.org/s/422511/) | Nightflame | CC BY 3.0 |
| `sfx_ar_hoop_*.ogg` | [Swinging staff whoosh (strong) 10.wav](https://freesound.org/s/422512/) | Nightflame | CC BY 3.0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_bigroll.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Torch_Swinging Quickly 1.wav](https://freesound.org/s/426206/) | kev_durr | CC BY 3.0 |
| `sfx_ar_swing_*.ogg`, `sfx_ar_boom_*.ogg`, `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Torch_Swinging_ medium speed 1.wav](https://freesound.org/s/426207/) | kev_durr | CC BY 3.0 |
| `sfx_ar_amb_day.ogg`, `sfx_ar_amb_dusk.ogg` | [Forest Birds singing](https://freesound.org/s/427085/) | Maxyspb | CC0 |
| `sfx_ar_snore_*.ogg` | [Male Snore 2.wav](https://freesound.org/s/432996/) | mattyharm | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg` | [Cork pop.wav](https://freesound.org/s/434143/) | mfearnley | CC0 |
| `sfx_ar_ready.ogg`, `sfx_ar_cast_*.ogg`, `sfx_ar_perfect.ogg`, `sfx_ar_spin_*.ogg`, `sfx_ar_pop_*.ogg`, `sfx_ar_block_*.ogg`, `sfx_ar_slab_*.ogg`, `sfx_ar_fall_*.ogg`, `sfx_ar_rainbow.ogg`, `sfx_ar_slide.ogg`, `sfx_ar_hoop_*.ogg`, `sfx_ar_clack_*.ogg`, `sfx_ar_poof_*.ogg`, `sfx_ar_shout.ogg`, `sfx_ar_grow.ogg`, `sfx_ar_shrink.ogg`, `sfx_ar_honk.ogg`, `sfx_ar_motor.ogg`, `sfx_ar_bump_*.ogg`, `sfx_ar_dino.ogg`, `sfx_ar_lick.ogg`, `sfx_ar_flower.ogg`, `sfx_ar_dance_*.ogg`, `sfx_ar_squash.ogg`, `sfx_ar_unsquash.ogg`, `sfx_ar_helmet.ogg`, `sfx_ar_hose.ogg`, `sfx_ar_hug.ogg`, `sfx_ar_lull_*.ogg`, `sfx_ar_call.ogg`, `sfx_ar_go.ogg`, `sfx_ar_pick_*.ogg`, `sfx_ar_win.ogg`, `sfx_ar_bravo.ogg`, `sfx_ar_gift.ogg` | [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE) | Versilian Studios | CC0 |

## Cubidou sounds (Freesound recordings via FSD50K, VSCO 2)

<!-- app: group=sounds section=arcade dir=raw changes=layered -->

Sound effects of Cubidou, the cube island (`res/raw/sfx_cu_*.ogg`), made by `scripts/make_cube_sounds.py`: real recordings trimmed, pitched, layered, limited and
loudness-matched, mono Ogg Vorbis. The clips come from the FSD50K dataset (Eduardo Fonseca et al., Universitat Pompeu
Fabra), which redistributes them each under its own licence; only CC0 and CC BY 3.0 clips are used.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_dr_orb_*.ogg`, `sfx_cu_glass_*.ogg` | [gt11.aif](https://freesound.org/s/88910/) | lsprice | CC BY 3.0 |
| `sfx_cu_tile_*.ogg` | [pt01.aif](https://freesound.org/s/89859/) | lsprice | CC BY 3.0 |
| `sfx_cu_tile_*.ogg` | [pt02.aif](https://freesound.org/s/89860/) | lsprice | CC BY 3.0 |
| `sfx_cu_tile_*.ogg` | [pt08.aif](https://freesound.org/s/89866/) | lsprice | CC BY 3.0 |
| `sfx_cu_stone_*.ogg`, `sfx_cu_tile_*.ogg` | [Concrete block hitting the ground.flac](https://freesound.org/s/93959/) | CGEffex | CC BY 3.0 |
| `sfx_cu_earth_*.ogg`, `sfx_cu_tree_*.ogg`, `sfx_cu_flower_*.ogg`, `sfx_cu_grass_*.ogg`, `sfx_cu_land_*.ogg` | [leafpilehit.wav](https://freesound.org/s/106130/) | j1987 | CC0 |
| `sfx_cu_block_*.ogg`, `sfx_cu_plank_*.ogg`, `sfx_cu_nope_*.ogg` | [Knock_3b.wav](https://freesound.org/s/144946/) | Adam_N | CC0 |
| `sfx_cu_flower_*.ogg`, `sfx_cu_water_*.ogg`, `sfx_cu_splash_*.ogg`, `sfx_cu_off_*.ogg`, `sfx_cu_undo.ogg`, `sfx_cu_redo.ogg`, `sfx_cu_hop_*.ogg` | [Water drop](https://freesound.org/s/156907/) | Elfman-Rox | CC0 |
| `sfx_cu_water_*.ogg`, `sfx_cu_splash_*.ogg` | [Water splash 2.wav](https://freesound.org/s/164593/) | Adam_N | CC0 |
| `sfx_cu_water_*.ogg`, `sfx_cu_splash_*.ogg` | [Water splash 6.wav](https://freesound.org/s/164595/) | Adam_N | CC0 |
| `sfx_dr_orb_*.ogg`, `sfx_cu_glass_*.ogg`, `sfx_cu_lamp_*.ogg` | [glass jar_tap_knuckle.wav](https://freesound.org/s/235496/) | ekfink | CC0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_cu_stone_*.ogg`, `sfx_cu_sand_*.ogg`, `sfx_cu_beach_*.ogg` | [Walking On The Beach 02.aif](https://freesound.org/s/245676/) | TicAshfield | CC0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_cu_stone_*.ogg`, `sfx_cu_sand_*.ogg`, `sfx_cu_beach_*.ogg` | [Walking On The Beach 01.aif](https://freesound.org/s/245686/) | TicAshfield | CC0 |
| `sfx_cu_hop_*.ogg` | [swoosh31.wav](https://freesound.org/s/269298/) | kwahmah_02 | CC BY 3.0 |
| `sfx_cu_hop_*.ogg` | [swoosh35.wav](https://freesound.org/s/269302/) | kwahmah_02 | CC BY 3.0 |
| `sfx_cu_off_*.ogg` | [swoosh16.wav](https://freesound.org/s/269316/) | kwahmah_02 | CC BY 3.0 |
| `sfx_cu_snow_*.ogg`, `sfx_cu_crisp_*.ogg` | [snow_9.wav](https://freesound.org/s/269856/) | iujhu | CC BY 3.0 |
| `sfx_cu_open_*.ogg`, `sfx_cu_close_*.ogg` | [music box - wind up 01.wav](https://freesound.org/s/336608/) | Anthousai | CC0 |
| `sfx_cu_earth_*.ogg`, `sfx_cu_land_*.ogg` | [Rabbit Thump on Soil](https://freesound.org/s/386007/) | kessir | CC0 |
| `sfx_cu_splash_*.ogg` | [Water splash & drops 2](https://freesound.org/s/386440/) | giddster | CC0 |
| `sfx_cu_tree_*.ogg` | [RustlingLeaves01.wav](https://freesound.org/s/390849/) | nickyg11p | CC0 |
| `sfx_cu_water_*.ogg`, `sfx_cu_splash_*.ogg`, `sfx_cu_stream.ogg` | [water_forest_stream_03_l.wav](https://freesound.org/s/403048/) | teadrinker | CC0 |
| `sfx_yb_*.ogg`, `sfx_ym_*.ogg`, `sfx_cu_earth_*.ogg`, `sfx_cu_sand_*.ogg`, `sfx_cu_snow_*.ogg`, `sfx_cu_tree_*.ogg`, `sfx_cu_flower_*.ogg`, `sfx_cu_grass_*.ogg`, `sfx_cu_hard_*.ogg`, `sfx_cu_beach_*.ogg`, `sfx_cu_crisp_*.ogg`, `sfx_cu_land_*.ogg`, `sfx_cu_hop_*.ogg` | [Footstep_Dirt.wav](https://freesound.org/s/403164/) | FallujahQc | CC BY 3.0 |
| `sfx_cu_block_*.ogg`, `sfx_cu_plank_*.ogg`, `sfx_cu_lamp_*.ogg`, `sfx_cu_tree_*.ogg`, `sfx_cu_open_*.ogg`, `sfx_cu_wooden_*.ogg` | [hit - wooden 04.wav](https://freesound.org/s/406270/) | Anthousai | CC0 |
| `sfx_cu_block_*.ogg`, `sfx_cu_plank_*.ogg`, `sfx_cu_lamp_*.ogg`, `sfx_cu_tree_*.ogg`, `sfx_cu_undo.ogg`, `sfx_cu_redo.ogg`, `sfx_cu_open_*.ogg`, `sfx_cu_wooden_*.ogg` | [hit - wooden 03.wav](https://freesound.org/s/406271/) | Anthousai | CC0 |
| `sfx_cu_block_*.ogg`, `sfx_cu_plank_*.ogg`, `sfx_cu_tree_*.ogg`, `sfx_cu_off_*.ogg`, `sfx_cu_wooden_*.ogg` | [hit - wooden 02.wav](https://freesound.org/s/406272/) | Anthousai | CC0 |
| `sfx_cu_block_*.ogg`, `sfx_cu_plank_*.ogg`, `sfx_cu_tree_*.ogg`, `sfx_cu_off_*.ogg`, `sfx_cu_wooden_*.ogg` | [hit - wooden 01.wav](https://freesound.org/s/406273/) | Anthousai | CC0 |
| `sfx_cu_block_*.ogg`, `sfx_cu_plank_*.ogg`, `sfx_cu_off_*.ogg`, `sfx_cu_undo.ogg`, `sfx_cu_redo.ogg` | [hit - wooden 08.wav](https://freesound.org/s/406274/) | Anthousai | CC0 |
| `sfx_cu_block_*.ogg`, `sfx_cu_plank_*.ogg`, `sfx_cu_off_*.ogg`, `sfx_cu_ui.ogg` | [hit - wooden 07.wav](https://freesound.org/s/406275/) | Anthousai | CC0 |
| `sfx_cu_plank_*.ogg` | [hit - wooden 06.wav](https://freesound.org/s/406276/) | Anthousai | CC0 |
| `sfx_cu_earth_*.ogg`, `sfx_cu_tree_*.ogg`, `sfx_cu_flower_*.ogg`, `sfx_cu_grass_*.ogg`, `sfx_cu_land_*.ogg` | [Crumpling Leaves](https://freesound.org/s/411070/) | Hjkloom11 | CC0 |
| `sfx_cu_stream.ogg` | [creek.MP3](https://freesound.org/s/412748/) | imagiatv | CC0 |
| `sfx_cu_open_*.ogg` | [Drawer Open and Close](https://freesound.org/s/413284/) | Timmeh515 | CC0 |
| `sfx_cu_snow_*.ogg`, `sfx_cu_crisp_*.ogg` | [Snow step 3](https://freesound.org/s/419447/) | Mativve | CC BY 3.0 |
| `sfx_cu_stone_*.ogg`, `sfx_cu_tile_*.ogg`, `sfx_cu_hard_*.ogg` | [Footsteps_Stone_2.wav](https://freesound.org/s/422756/) | KieranKeegan | CC0 |
| `sfx_cu_note_1a.ogg`, `sfx_cu_note_1b.ogg`, `sfx_cu_note_2a.ogg`, `sfx_cu_note_2b.ogg`, `sfx_cu_note_3a.ogg`, `sfx_cu_note_3b.ogg`, `sfx_cu_note_4a.ogg`, `sfx_cu_note_4b.ogg`, `sfx_cu_good.ogg`, `sfx_cu_win.ogg`, `sfx_cu_night.ogg`, `sfx_cu_day.ogg` | [Forest Birds singing](https://freesound.org/s/427085/) | Maxyspb | CC0 |
| `sfx_cu_close_*.ogg` | [CABINET CLOSE.wav](https://freesound.org/s/427297/) | tmrobin1 | CC0 |
| `sfx_dr_orb_*.ogg`, `sfx_cu_block_*.ogg`, `sfx_cu_plank_*.ogg`, `sfx_cu_stone_*.ogg`, `sfx_cu_tile_*.ogg`, `sfx_cu_glass_*.ogg`, `sfx_cu_nope_*.ogg`, `sfx_cu_open_*.ogg`, `sfx_cu_close_*.ogg`, `sfx_cu_wooden_*.ogg` | [Tap on Wooden Table](https://freesound.org/s/427393/) | zembacraftworks | CC0 |
| `sfx_cu_note_1a.ogg`, `sfx_cu_note_1b.ogg`, `sfx_cu_note_2a.ogg`, `sfx_cu_note_2b.ogg`, `sfx_cu_note_3a.ogg`, `sfx_cu_note_3b.ogg`, `sfx_cu_note_4a.ogg`, `sfx_cu_note_4b.ogg`, `sfx_cu_good.ogg`, `sfx_cu_win.ogg`, `sfx_cu_night.ogg`, `sfx_cu_day.ogg` | [Single cricket up close](https://freesound.org/s/428679/) | ClaudeDebussy | CC0 |
| `sfx_cu_lamp_*.ogg`, `sfx_cu_ui.ogg`, `sfx_cu_note_1a.ogg`, `sfx_cu_note_1b.ogg`, `sfx_cu_note_2a.ogg`, `sfx_cu_note_2b.ogg`, `sfx_cu_note_3a.ogg`, `sfx_cu_note_3b.ogg`, `sfx_cu_note_4a.ogg`, `sfx_cu_note_4b.ogg`, `sfx_cu_good.ogg`, `sfx_cu_win.ogg`, `sfx_cu_night.ogg`, `sfx_cu_day.ogg` | [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE) | Versilian Studios | CC0 |

## Sun vs Moon sounds (Freesound recordings via FSD50K, VSCO 2)

<!-- app: group=sounds section=arcade dir=raw changes=layered -->

Sound effects of Sun vs Moon (`res/raw/sfx_du_*.ogg`), made by `scripts/make_duel_sounds.py`: real recordings trimmed, pitched, layered, limited and
loudness-matched, mono Ogg Vorbis. The clips come from the FSD50K dataset (Eduardo Fonseca et al., Universitat Pompeu
Fabra), which redistributes them each under its own licence; only CC0 and CC BY 3.0 clips are used.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_du_hit_*.ogg` | [7.wav](https://freesound.org/s/13959/) | adcbicycle | CC0 |
| `sfx_du_nope_*.ogg`, `sfx_du_both_*.ogg`, `sfx_du_hit_*.ogg` | [Kick-FeltBeater-Hard3.wav](https://freesound.org/s/56435/) | Surfjira | CC BY 3.0 |
| `sfx_du_nope_*.ogg`, `sfx_du_both_*.ogg`, `sfx_du_hit_*.ogg`, `sfx_du_win.ogg` | [Kick-FeltBeater-Medium.wav](https://freesound.org/s/56436/) | Surfjira | CC BY 3.0 |
| `sfx_du_both_*.ogg`, `sfx_du_hit_*.ogg`, `sfx_du_confetti_*.ogg` | [leafpilehit.wav](https://freesound.org/s/106130/) | j1987 | CC0 |
| `sfx_du_pop_*.ogg`, `sfx_du_away_*.ogg`, `sfx_du_card_ok_*.ogg`, `sfx_du_confetti_*.ogg` | [Water drop](https://freesound.org/s/156907/) | Elfman-Rox | CC0 |
| `sfx_du_pop_*.ogg`, `sfx_du_blow_*.ogg` | [Bubble bursting, popping](https://freesound.org/s/168861/) | ianslattery | CC0 |
| `sfx_du_moon_wave_*.ogg` | [swoosh29.wav](https://freesound.org/s/269285/) | kwahmah_02 | CC BY 3.0 |
| `sfx_du_moon_wave_*.ogg` | [swoosh23.wav](https://freesound.org/s/269293/) | kwahmah_02 | CC BY 3.0 |
| `sfx_du_count_*.ogg`, `sfx_du_go.ogg`, `sfx_du_golden.ogg`, `sfx_du_hint.ogg`, `sfx_du_ready.ogg`, `sfx_du_unready.ogg`, `sfx_du_confetti_*.ogg`, `sfx_du_win.ogg` | [swoosh31.wav](https://freesound.org/s/269298/) | kwahmah_02 | CC BY 3.0 |
| `sfx_du_moon_wave_*.ogg` | [swoosh34.wav](https://freesound.org/s/269303/) | kwahmah_02 | CC BY 3.0 |
| `sfx_du_sun_wave_*.ogg` | [swoosh05.wav](https://freesound.org/s/269307/) | kwahmah_02 | CC BY 3.0 |
| `sfx_du_card_*.ogg` | [swoosh16.wav](https://freesound.org/s/269316/) | kwahmah_02 | CC BY 3.0 |
| `sfx_du_hit_*.ogg`, `sfx_du_confetti_*.ogg` | [Body fall_03.wav](https://freesound.org/s/346693/) | Adam_N | CC0 |
| `sfx_du_hit_*.ogg`, `sfx_du_confetti_*.ogg` | [Body fall_02.wav](https://freesound.org/s/346694/) | Adam_N | CC0 |
| `sfx_du_pop_*.ogg` | [Water splash & drops 2](https://freesound.org/s/386440/) | giddster | CC0 |
| `sfx_du_confetti_*.ogg` | [Paper Crumble.wav](https://freesound.org/s/405320/) | tberger2168 | CC0 |
| `sfx_du_card_*.ogg`, `sfx_du_card_ok_*.ogg`, `sfx_du_count_*.ogg` | [hit - wooden 04.wav](https://freesound.org/s/406270/) | Anthousai | CC0 |
| `sfx_du_card_*.ogg`, `sfx_du_card_ok_*.ogg`, `sfx_du_count_*.ogg`, `sfx_du_ready.ogg` | [hit - wooden 03.wav](https://freesound.org/s/406271/) | Anthousai | CC0 |
| `sfx_du_card_*.ogg`, `sfx_du_card_ok_*.ogg`, `sfx_du_go.ogg`, `sfx_du_unready.ogg` | [hit - wooden 02.wav](https://freesound.org/s/406272/) | Anthousai | CC0 |
| `sfx_du_card_*.ogg` | [hit - wooden 01.wav](https://freesound.org/s/406273/) | Anthousai | CC0 |
| `sfx_du_pick_*.ogg` | [hit - wooden 07.wav](https://freesound.org/s/406275/) | Anthousai | CC0 |
| `sfx_du_pick_*.ogg` | [hit - wooden 06.wav](https://freesound.org/s/406276/) | Anthousai | CC0 |
| `sfx_du_blow_*.ogg` | [Blowing Out Candle_softer.wav](https://freesound.org/s/406646/) | tlcolbe | CC0 |
| `sfx_du_both_*.ogg`, `sfx_du_hit_*.ogg`, `sfx_du_confetti_*.ogg` | [Crumpling Leaves](https://freesound.org/s/411070/) | Hjkloom11 | CC0 |
| `sfx_du_sun_wave_*.ogg` | [Torch_Swinging_ medium speed 1.wav](https://freesound.org/s/426207/) | kev_durr | CC BY 3.0 |
| `sfx_du_sun_wave_*.ogg` | [Fire Torch_Whoosh 2(medium speed).wav](https://freesound.org/s/426209/) | kev_durr | CC BY 3.0 |
| `sfx_du_confetti_*.ogg` | [Paper](https://freesound.org/s/426224/) | derjuli | CC0 |
| `sfx_du_nope_*.ogg` | [Tap on Wooden Table](https://freesound.org/s/427393/) | zembacraftworks | CC0 |
| `sfx_du_confetti_*.ogg` | [Cork pop.wav](https://freesound.org/s/434143/) | mfearnley | CC0 |
| `sfx_du_nope_*.ogg`, `sfx_du_sun_*.ogg`, `sfx_du_moon_*.ogg`, `sfx_du_star_*.ogg`, `sfx_du_both_*.ogg`, `sfx_du_moon_wave_*.ogg`, `sfx_du_count_*.ogg`, `sfx_du_go.ogg`, `sfx_du_golden.ogg`, `sfx_du_hint.ogg`, `sfx_du_pick_*.ogg`, `sfx_du_ready.ogg`, `sfx_du_unready.ogg`, `sfx_du_confetti_*.ogg`, `sfx_du_win.ogg` | [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE) | Versilian Studios | CC0 |

## Living museum (animals, landscapes, skins)

Made for this app on the developer's own computer: reference pictures and landscapes by Z-Image Turbo, turned into volumes by
TRELLIS.2, then rigged, retouched and animated by this repository's own code. The sizes and facts are checked in museums' and zoos' own pages.

<!-- app: group=ai dir=museum changes=none -->

| Local file | Source | Author | License |
|---|---|---|---|
| `*.mus`, `*_c.webp`, `*_n.webp` (the animals) | [TRELLIS.2](https://huggingface.co/microsoft/TRELLIS.2-4B) | Microsoft | Model: MIT |
| `p_*.webp`, `g_*.webp`, `s_*.webp`, `c_*.webp` (landscapes, grounds, skins and trees) | [Z-Image Turbo](https://huggingface.co/Tongyi-MAI/Z-Image-Turbo) | Tongyi-MAI | Model: Apache 2.0 |

## Mine run sounds (FSD50K, CC0)

<!-- app: group=sounds section=run dir=raw changes=layered license=CC0 -->

Cut, slowed and layered by `scripts/make_run_sounds.py` (sound names without the `sfx_` prefix and the take number).
The recordings come from the FSD50K dataset (Fonseca et al.), which names each one by its Freesound id.

| Freesound | Author | Title | Used for |
|---|---|---|---|
| [14060](https://freesound.org/s/14060/) | adcbicycle | 7.wav | `rn_clang` |
| [132929](https://freesound.org/s/132929/) | CkSned | Explosion and Rubble/Debris | `rn_step`, `rn_smash` |
| [164472](https://freesound.org/s/164472/) | Adam_N | Crack of branch 3.wav | `rn_smash` |
| [185069](https://freesound.org/s/185069/) | juryduty | dragonroar.wav | `rn_roar` |
| [223978](https://freesound.org/s/223978/) | roman_cgr | Lion lament | `rn_roar` |
| [261336](https://freesound.org/s/261336/) | Stereo Surgeon | Slowmo Voice Growl.wav | `rn_growl` |
| [332668](https://freesound.org/s/332668/) | Reitanna | big thud2.wav | `rn_step`, `rn_clang`, `rn_smash` |
| [361030](https://freesound.org/s/361030/) | gprosser | splat2.ogg | `rn_lick` |
| [386113](https://freesound.org/s/386113/) | ldezem | Anvil - Lokomo 125 kg - Hammer on 3mm steel 1 time short | `rn_clang` |
| [400702](https://freesound.org/s/400702/) | ohmypro | HORSE BLOWS FARM AMBIANCE.wav | `rn_snort` |

## Mine run sounds (FSD50K, CC BY)

<!-- app: group=sounds section=run dir=raw changes=layered -->

Cut, slowed and layered by `scripts/make_run_sounds.py` (sound names without the `sfx_` prefix and the take number).
The recordings come from the FSD50K dataset (Fonseca et al.), which names each one by its Freesound id.

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_rn_lick*.ogg` | [squish.wav](https://freesound.org/s/88511/) | GagaMan | CC BY 3.0 |
| `sfx_rn_roar*.ogg` | [SRSFX_LargeBeast_LongGrunts.wav](https://freesound.org/s/186673/) | StephenSaldanha | CC BY 3.0 |
| `sfx_rn_lick*.ogg` | [Impacts_Splatter_Pineapple_001.wav](https://freesound.org/s/204026/) | duckduckpony | CC BY 3.0 |
| `sfx_rn_roar*.ogg` | [tiger roards at zoo - edit.wav](https://freesound.org/s/347258/) | jeremywen | CC BY 3.0 |
| `sfx_rn_smash*.ogg` | [Crunching, Wooden Fence, A.wav](https://freesound.org/s/352207/) | InspectorJ | CC BY 3.0 |
| `sfx_rn_step*.ogg` | [PasosGrandes_Sound_FX.wav](https://freesound.org/s/389295/) | ThemaggotR | CC BY 3.0 |
| `sfx_rn_growl*.ogg` | [BEARGrowl_03.wav](https://freesound.org/s/416859/) | tberger2168 | CC BY 3.0 |
| `sfx_rn_step*.ogg` | [heavy impact 1.wav](https://freesound.org/s/429169/) | aropson | CC BY 3.0 |

## Boa game sounds (FSD50K, CC0)

<!-- app: group=sounds section=boa dir=raw changes=layered license=CC0 -->

Cut and layered by `scripts/make_boa_sounds.py` (sound names without the `sfx_` prefix).
The recordings come from the FSD50K dataset (Fonseca et al.), which names each one by its Freesound id.

| Freesound | Author | Title | Used for |
|---|---|---|---|
| [418853](https://freesound.org/s/418853/) | Wizage | clean wet gulps.wav | `bo_gulp` |
| [432686](https://freesound.org/s/432686/) | Vortichez | Boots gravel wind | `bo_glide` |

## Boa game sounds (FSD50K, CC BY)

<!-- app: group=sounds section=boa dir=raw changes=layered -->

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_bo_tongue.ogg` | [Tss Hiss](https://freesound.org/s/176157/) | retropttam | CC BY 3.0 |

## Word game sounds (Freesound, CC0)

<!-- app: group=sounds section=words dir=raw changes=layered license=CC0 -->

Bites, taps, flames and ice in `sfx_wo_*.ogg`, cut and mixed with our own notes:

| Freesound | Author | Title | Used for |
|---|---|---|---|
| [119116](https://freesound.org/s/119116/) | domrodrig | Water; sizzling_1-2.aif | `wo_ice` |
| [206155](https://freesound.org/s/206155/) | ahill86 | IceFromFreezer44.wav | `wo_ice` |
| [218460](https://freesound.org/s/218460/) | thomasjaunism | Wood block hit | `wo_land` |
| [256799](https://freesound.org/s/256799/) | HunteR4708 | Match Ignition 8 | `wo_ember` |
| [398448](https://freesound.org/s/398448/) | brachern | Match Ignite (No Strike) | `wo_ember`, `wo_burn` |
| [400374](https://freesound.org/s/400374/) | sabbyt2 | gulp.wav | `wo_long`, `wo_chew` |
| [426897](https://freesound.org/s/426897/) | joe_anderson22 | Belchy Burp 1.aif | `wo_huge` |
| [521010](https://freesound.org/s/521010/) | Sheyvan | Impact: Wood - Hitting Blocks | `wo_land` |
| [535012](https://freesound.org/s/535012/) | ursenfuns | Crunchy Bite | `wo_huge`, `wo_burn` |
| [588401](https://freesound.org/s/588401/) | FunWithSound | Campfire Close Crackling Sticks.mp3 | `wo_ember`, `wo_burn` |
| [618147](https://freesound.org/s/618147/) | AddictPunk | Tummy Rumble.wav | `wo_over` |
| [676457](https://freesound.org/s/676457/) | NearTheAtmoshphere | Wooden Blocks | `wo_touch` |
| [690478](https://freesound.org/s/690478/) | MutilatorBCB | Bite and chew pork rind | `wo_burn` |
| [699846](https://freesound.org/s/699846/) | 8bitmyketison | Biting a Chip.wav | `wo_long`, `wo_huge` |
| [718593](https://freesound.org/s/718593/) | JoMungus | Crispy bite | `wo_short`, `wo_long` |
| [745030](https://freesound.org/s/745030/) | poenia | Domino_sfx_putOnBoard | `wo_touch`, `wo_land` |
| [807393](https://freesound.org/s/807393/) | Vrymaa | Food - Eating a fruit | `wo_chew` |
| [855116](https://freesound.org/s/855116/) | Oldome | Ice, break, crack, squeak, close-up, small, sheet | `wo_ice` |

## Word game sounds (our own notes)

<!-- app: group=sounds section=words dir=raw changes=layered -->

| Local file | Source | Author | License |
|---|---|---|---|
| `sfx_wo_danger.ogg`, `sfx_wo_level.ogg` | Notes of the instruments already in the app (`scripts/make_words_sounds.py`) | — | repository licence |

## Word books of the letter game (`assets/words/`)

<!-- app: group=words dir=words changes=edited -->

Built by `scripts/build_word_lists.py`: words of 3 to 12 letters, accents folded onto the plain letter, no proper nouns nor
abbreviations, unsuitable words removed. No official tournament list was used. Each file stays under the licence of its source.

| Local file | Source | Author | License |
|---|---|---|---|
| `en.words` | [ENABLE](https://github.com/dolph/dictionary) | Alan Beale, M. Cooper and contributors | Public domain |
| `fr.words` | [Lexique Grammalecte 7.7](https://grammalecte.net/) | Olivier R. and the Dicollecte contributors | [MPL 2.0](https://www.mozilla.org/en-US/MPL/2.0/) |
| `it.words` | [Morph-it! 0.4.8](https://docs.sslmit.unibo.it/doku.php?id=resources:morph-it) | Marco Baroni, Eros Zanchetta | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) |
| `es.words` | [RLA-ES](https://github.com/LibreOffice/dictionaries/tree/master/es) | RLA-ES project | [MPL 1.1](https://www.mozilla.org/en-US/MPL/1.1/) |
| `ru.words` | [Russian dictionary for Hunspell](https://github.com/LibreOffice/dictionaries/tree/master/ru_RU) | Alexander I. Lebedev | [BSD style](https://github.com/LibreOffice/dictionaries/tree/master/ru_RU) |
| `en.known` `fr.known` `it.known` `es.known` `ru.known` | [FrequencyWords 2018](https://github.com/hermitdave/FrequencyWords) | Hermit Dave, from OpenSubtitles | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) |
| `wishes.txt` | Our own list | — | repository licence |

`*.known`: common words and letter frequencies, separate files, adapted. RLA-ES is used under the MPL 1.1, chosen among GPL 3, LGPL 3
and MPL 1.1. The Russian dictionary is a modified version, Copyright (c) 1997-2008, Alexander I. Lebedev, notice in `licenses/words-ru.txt`.
