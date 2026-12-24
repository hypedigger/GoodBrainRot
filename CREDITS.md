# Crédits et licences

## Outillage (100 % open source / gratuit)
- **Kotlin** 2.2.10 — Apache 2.0 (JetBrains)
- **Jetpack Compose / AndroidX** — Apache 2.0 (Google)
- **Gradle** 9.4.1 — Apache 2.0
- **Android Gradle Plugin** 9.2.1 — Apache 2.0
- **Eclipse Temurin JDK 17** — GPLv2 + Classpath Exception (Adoptium)
- **Android Studio** — gratuit, basé sur IntelliJ Community (Apache 2.0)
- **Qwen3-TTS** (Qwen3-TTS-12Hz-1.7B-Base, équipe Qwen) — Apache 2.0 : voix de l'application générées en local (`scripts/make_voice_clips.py`) ; seuls les clips audio (`app/src/main/assets/voice/`) sont inclus, pas le modèle

## Logiciels inclus dans l'application

<!-- app: group=software changes=none -->

Le code de GoodBrainRot est sous licence MIT (`LICENSE`). L'APK contient en plus ces bibliothèques, toutes sous licence
Apache 2.0 (texte dans `licenses/Apache-2.0.txt`, repris dans l'écran « Crédits » de l'application). Le build échoue si
une bibliothèque de l'APK manque à ce tableau.

| Package | Source | Author | License |
|---|---|---|---|
| `androidx.*` | [Jetpack Compose / AndroidX](https://developer.android.com/jetpack/androidx) | The Android Open Source Project | [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `org.jetbrains.kotlin`, `org.jetbrains` | [Kotlin](https://kotlinlang.org/) | JetBrains s.r.o. and Kotlin contributors | [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `org.jetbrains.kotlinx` | [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) | JetBrains s.r.o. and contributors | [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `com.google.guava` | [Guava (ListenableFuture)](https://github.com/google/guava) | The Guava Authors | [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `com.google.ai.edge.litert` | [LiteRT (TensorFlow Lite)](https://github.com/google-ai-edge/LiteRT) | The LiteRT and TensorFlow Authors | [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0) |

## Écran « Crédits » de l'application

Options > Crédits affiche ces attributions. Ses données sont fabriquées à chaque compilation à partir des tableaux de
`CREDITS-ASSETS.md` et de ce fichier (`buildSrc/src/main/java/CreditsTask.java`) : il suffit de tenir les tableaux à jour.

## Contenus de l'application
- **Logo et icône** : vector drawable original créé pour ce projet (cerveau
  cartoon pastel). Le cerveau zombie de l'easter egg est aussi un vector original.
- **Police « Creepster »** (mode zombie « BrainRot ») : Google Fonts, licence
  SIL Open Font License 1.1 — `app/src/main/res/font/creepster.ttf`.
- **Police « Rubik »** (jeu Vroum) : © 2015 The Rubik Project Authors, Google Fonts, licence
  SIL Open Font License 1.1 — `app/src/main/res/font/rubik_*.ttf` (instances statiques réduites
  au latin et au cyrillique).
- **Piano arc-en-ciel, victoire, erreur** : synthétisés programmatiquement par
  l'application (`SoundEngine`). Le son « réaliste » des instruments vient de **tonejs-instruments** (CC BY 3.0).
- **Sons de l'easter egg « BrainRot »** (couinements du cerveau, transformation zombie, prouts) :
  enregistrements libres **CC0** de Freesound et OpenGameArt, découpés et normalisés
  (`res/raw/sfx_br_*.ogg`) — détail fichier par fichier dans `CREDITS-ASSETS.md`.
- **Sons des objets flottants des menus** (ballons, notes, papillons, cubes, oiseaux, étoiles, crayons) :
  et leur explosion après 20 tapes : enregistrements **CC0** (Freesound, VCSL, Kenney) et synthèse maison,
  fabriqués par `scripts/make_menu_sfx.py` (`res/raw/sfx_mn_*.ogg`) — détail dans `CREDITS-ASSETS.md`.
- **Sons des outils du Jardinier Zen** (coupes, moteurs, hache, sabre, tronçonneuses) : enregistrements
  libres **CC0** de Freesound, découpés, superposés et retravaillés par `scripts/make_garden_tool_sfx.py`
  (`res/raw/sfx_gt_*.ogg`) ; bourdonnement du sabre laser et sons de l'Épée de feu (`sfx_gt_flame_*`) = synthèse
  originale — détail dans `CREDITS-ASSETS.md`.
- **Sons des menus de Vroum** (`res/raw/sfx_vv_ui_*.ogg`) : enregistrements libres **CC0** (Freesound, Kenney)
  superposés et retravaillés ; son de l'écran titre = synthèse originale — détail dans `CREDITS-ASSETS.md`.
- **Voix** : phrases enregistrées à l'avance avec **Qwen3-TTS** (Apache 2.0), dans les 5 langues, à partir de voix
  inventées par le modèle (aucune personne réelle imitée) ; `scripts/make_voice_clips.py`. La synthèse vocale Android de
  l'appareil ne sert plus que de secours, pour un texte sans enregistrement.
- **Dessins, icônes, décors, images des métiers** : générés en local avec **Z-Image Turbo** (Apache 2.0). **Musiques** :
  générées en local avec **MusicGen large** (poids du modèle : CC BY-NC 4.0). Exceptions (sprites de Jerom, Emcee
  Flesher / Daniel Cook, Foozle, Kenney ; enregistrements mêlés à la musique) : voir `CREDITS-ASSETS.md`.
- **Emojis** : police emoji système Android (fallback des images d'animaux).

## Contenu « Reconnais » (animaux ~230, dinosaures, véhicules)
- **Noms multilingues** (FR/EN/IT/ES/RU) : libellés **Wikidata** (CC0), relus et corrigés à la main
  (`scripts/curate_animals.py`, `scripts/curate_vehicles_dinos.py`).
- **Images** : photo principale de l'article **Wikipédia** correspondant
  (fichiers Wikimedia Commons, licences libres). Récupérées par
  `scripts/fetch_content.ps1`.
- **Silhouettes de dinosaures** : vector drawables originaux créés pour ce projet
  (repli hors-ligne quand la photo n'est pas téléchargée).
- **Samples MPC** (2 kits de 24 pads) : sons CC0 (Freesound, Sonic Pi, VCSL) et synthèse maison,
  fabriqués par `scripts/build_mpc_kits.py` ; détail pad par pad dans `CREDITS-ASSETS.md`.

## Photos et cris d'animaux (optionnels)
Téléchargés par `scripts/download_assets.ps1` depuis Wikipédia / Wikimedia
Commons (licences libres : CC0, CC-BY, CC-BY-SA selon les fichiers).
Le détail fichier par fichier (source, auteur, licence) est généré dans
**`CREDITS-ASSETS.md`**.

L'attribution fichier par fichier (source Commons, auteur, licence) est dans
**`CREDITS-ASSETS.md`**. Un APK construit depuis ce dépôt affiche cette attribution
dans Options > Crédits.

## Sons non inclus dans le dépôt
Quelques cris d'animaux (vache, chèvre, poule, cheval, mouton, coq) du
build personnel proviennent de [LaSonothèque](https://lasonotheque.org/)
(libres d'utilisation, mais leur redistribution en l'état n'est pas permise) :
ils ne sont **pas** dans ce dépôt. L'app se rabat sur la synthèse vocale quand
un cri manque ; vous pouvez placer vos propres sons dans
`app/src/main/assets/sounds/`.
