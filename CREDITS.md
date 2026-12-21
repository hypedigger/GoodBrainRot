# Crédits et licences

## Outillage (100 % open source / gratuit)
- **Kotlin** — Apache 2.0 (JetBrains)
- **Jetpack Compose / AndroidX** — Apache 2.0 (Google)
- **Gradle** 8.10.2 — Apache 2.0
- **Android Gradle Plugin** 8.7.3 — Apache 2.0
- **Eclipse Temurin JDK 17** — GPLv2 + Classpath Exception (Adoptium)
- **Android Studio** — gratuit, basé sur IntelliJ Community (Apache 2.0)
- **Qwen3-TTS** (Qwen3-TTS-12Hz-1.7B-Base, équipe Qwen) — Apache 2.0 : voix de l'application générées en local (`scripts/make_voice_clips.py`) ; seuls les clips audio (`app/src/main/assets/voice/`) sont inclus, pas le modèle

## Contenus de l'application
- **Logo et icône** : vector drawable original créé pour ce projet (cerveau
  cartoon pastel). Le cerveau zombie de l'easter egg est aussi un vector original.
- **Police « Creepster »** (mode zombie « BrainRot ») : Google Fonts, licence
  SIL Open Font License 1.1 — `app/src/main/res/font/creepster.ttf`.
- **Police « Rubik »** (jeu Vroum) : © 2015 The Rubik Project Authors, Google Fonts, licence
  SIL Open Font License 1.1 — `app/src/main/res/font/rubik_*.ttf` (instances statiques réduites
  au latin et au cyrillique).
- **Sons du piano, victoire, erreur** : synthétisés programmatiquement par
  l'application (`SoundEngine`), aucun fichier audio tiers.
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
- **Voix** : synthèse vocale Android (moteur TTS de l'appareil).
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
**`CREDITS-ASSETS.md`**. Si vous distribuez un APK construit depuis ce dépôt,
reportez cette attribution de manière visible (écran de crédits ou notice).

## Sons non inclus dans le dépôt
Quelques cris d'animaux (vache, chèvre, poule, cheval, mouton, coq) du
build personnel proviennent de [LaSonothèque](https://lasonotheque.org/)
(libres d'utilisation, mais leur redistribution en l'état n'est pas permise) :
ils ne sont **pas** dans ce dépôt. L'app se rabat sur la synthèse vocale quand
un cri manque ; vous pouvez placer vos propres sons dans
`app/src/main/assets/sounds/`.
