package com.goodbrainrot.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.ChildKeys
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards

/**
 * Préférences de l'application, exposées en états Compose pour que les écrans
 * se recomposent quand une option change. Deux familles :
 *  - les réglages de l'APPAREIL (volumes, commandes, options des quiz…), dans les SharedPreferences ;
 *  - ce qui est à l'ENFANT qui joue (pièces, étoiles, achats, derniers choix), dans [ChildData] : relu par
 *    [loadChild] à chaque changement de profil.
 */
object Settings {
    private lateinit var sp: SharedPreferences
    private var initialized = false

    val babyMode = mutableStateOf(false)

    /**
     * Réglages propres à UN clavier du piano (arc-en-ciel ou classique) : chacun garde sa taille
     * et son propre son, et les retrouve quand on revient dessus.
     */
    class PianoKeyboard internal constructor(private val key: String, private val realByDefault: Boolean) {
        val rowsPortrait = mutableIntStateOf(2)
        val keysPortrait = mutableIntStateOf(8)
        val rowsLandscape = mutableIntStateOf(1)
        val keysLandscape = mutableIntStateOf(15)
        /** true = vrai piano enregistré, false = piano jouet synthétisé. */
        val realSound = mutableStateOf(realByDefault)

        fun rows(landscape: Boolean) = if (landscape) rowsLandscape else rowsPortrait
        fun keys(landscape: Boolean) = if (landscape) keysLandscape else keysPortrait

        internal fun load() {
            // première ouverture après la mise à jour : chaque clavier part de l'ancienne taille commune
            rowsPortrait.intValue = sp.getInt("${key}_rows_portrait", sp.getInt("piano_rows_portrait", 2))
            keysPortrait.intValue = sp.getInt("${key}_keys_portrait", sp.getInt("piano_keys_portrait", 8))
            rowsLandscape.intValue = sp.getInt("${key}_rows_landscape", sp.getInt("piano_rows_landscape", 1))
            keysLandscape.intValue = sp.getInt("${key}_keys_landscape", sp.getInt("piano_keys_landscape", 15))
            realSound.value = sp.getBoolean("${key}_real_sound", realByDefault)
        }

        fun setRows(landscape: Boolean, value: Int) {
            rows(landscape).intValue = value
            sp.edit().putInt("${key}_rows_" + (if (landscape) "landscape" else "portrait"), value).apply()
        }

        fun setKeys(landscape: Boolean, value: Int) {
            keys(landscape).intValue = value
            sp.edit().putInt("${key}_keys_" + (if (landscape) "landscape" else "portrait"), value).apply()
        }

        fun setRealSound(value: Boolean) {
            realSound.value = value
            sp.edit().putBoolean("${key}_real_sound", value).apply()
        }
    }

    // Clavier arc-en-ciel : piano jouet par défaut ; clavier classique : vrai piano par défaut
    val pianoRainbowKeyboard = PianoKeyboard("piano_rainbow", realByDefault = false)
    val pianoClassicKeyboard = PianoKeyboard("piano_classic_kb", realByDefault = true)
    fun pianoKeyboard(classic: Boolean): PianoKeyboard = if (classic) pianoClassicKeyboard else pianoRainbowKeyboard
    val sayAnimalName = mutableStateOf(true)
    /** La mascotte parle aussi en mode bébé ; coupé par un parent, elle y reste muette (elle bouge toujours). */
    val mascotTalksToBaby = mutableStateOf(true)
    /** Les décors suivent les saisons ; ils fêtent aussi les petites fêtes de l'année (Espace parents). */
    val seasons = mutableStateOf(true)
    val parties = mutableStateOf(true)
    // Affichage des animaux/contenus : true = photo, false = emoji/dessin
    val useContentPhotos = mutableStateOf(true)
    // Son de la guitare : true = échantillons réalistes (si présents), false = synthèse
    val realisticInstruments = mutableStateOf(true)
    // Xylophone : true = lames en bois et son enregistré, false = lames colorées et son jouet — mémorisé
    val xylophoneReal = mutableStateOf(true)
    // Piano : clavier classique (touches blanches et noires) plutôt qu'arc-en-ciel — mémorisé
    val pianoClassic = mutableStateOf(false)

    // Volumes du shmup Crimson Sky (0..1) : musique / tirs / explosions / objets ramassés
    val musicVolume = mutableFloatStateOf(0.85f)
    val shotVolume = mutableFloatStateOf(0.85f)
    val explosionVolume = mutableFloatStateOf(0.85f)
    val pickupVolume = mutableFloatStateOf(0.55f)
    // Intensité du décor de niveau (0..1) : plus haut = fond plus lumineux/visible
    val bgIntensity = mutableFloatStateOf(0.6f)
    // Taille des mid-boss (1.0 = 100% .. 2.0 = 200%)
    val midBossScale = mutableFloatStateOf(1.0f)
    // Copie SIMPLE (hors Compose) lue par le rendu Canvas du mid-boss : evite toute subtilite de
    // snapshot en DrawScope. Toujours synchronisee avec midBossScale.
    @Volatile @JvmField var midBossScaleLive: Float = 1.0f

    // --- Réglages de gameplay Crimson Sky (menu configuration) ---
    // Vies de départ en mode scoré (1..9)
    val shmupLives = mutableIntStateOf(3)
    // Multiplicateur de la valeur des trésors/pièces (0.5 .. 2.0)
    val shmupTreasureMult = mutableFloatStateOf(1.0f)
    // Fréquence des power-ups semés dans le niveau (0.5 .. 2.0)
    val shmupPowerupFreq = mutableFloatStateOf(1.0f)
    // Pièces lâchées par un destructible (0 .. 2 ; au-delà de 1, parfois deux)
    val shmupCoinDrop = mutableFloatStateOf(0.5f)
    // Fraction du sprite ennemi (surface) qui doit être visible à l'écran avant qu'il soit vulnérable (0..1).
    // 75 % par défaut (demande utilisateur : on doit VOIR le vaisseau avant qu'il explose).
    val enemyEntryVuln = mutableFloatStateOf(0.75f)

    // Vroum Vrouuuuuuum : mode sans fin débloqué une fois le niveau 1 terminé
    val vroumEndlessUnlocked = mutableStateOf(false)
    // Étoiles par circuit : clé "<thème>_<c|a><difficulté>" (c = Course, a = Arcade) -> 0..3, on garde le meilleur
    val vroumStars = mutableStateOf<Map<String, Int>>(emptyMap())
    // Tutoriel Vroum déjà vu (3 bulles à la première partie)
    val vroumTutoSeen = mutableStateOf(false)
    // Vroum : dernier bolide choisi (vedette du générique et de l'écran titre, présélectionné au garage)
    val vroumVehicle = mutableIntStateOf(0)
    // Turbo Glisse : mini-carte du circuit (interrupteur du panneau de réglages de test)
    val boatMinimap = mutableStateOf(true)
    // Turbo Glisse : schéma de commandes (0 = manette : croix + bouton Glisser, défaut ; 1 = virage normal
    // + double tape pour déraper ; 2 = « glisse seule »), vitesse du virage normal (°/s) et délai du double tape (s)
    val boatScheme = mutableIntStateOf(0)
    val boatTurnDeg = mutableFloatStateOf(55f)
    val boatDoubleTap = mutableFloatStateOf(0.30f)
    // Jardinier : meilleure précision Topiaire par forme (0 boule … 6 canard) -> 0..100
    val gardenPrecision = mutableStateOf<Map<Int, Int>>(emptyMap())

    /** La bourse de l'enfant, commune à toute l'appli : quiz et leçons, Vroum, jardin (montants : [Rewards]). */
    val coins = mutableIntStateOf(0)
    /** Meilleur résultat (1 à 3 étoiles) à chaque quiz : nom du [QuizType] -> étoiles. */
    val quizStars = mutableStateOf<Map<String, Int>>(emptyMap())
    // Vroum : cumul des pièces gagnées en course (rang de pilote), achats du garage, apparence choisie
    val vroumCoinsTotal = mutableIntStateOf(0)
    val vroumOwned = mutableStateOf<Set<String>>(emptySet())
    /** Mondes des Bulles ouverts par l'enfant (achetés, ou offerts par son album), et celui qu'il a choisi ("" : un par niveau). */
    val bubbleWorlds = mutableStateOf<Set<String>>(emptySet())
    val bubbleWorld = mutableStateOf("")
    val vroumLook = mutableStateOf<Map<String, String>>(emptyMap())      // "paint_<bolide>" -> peinture, "trail" -> traînée
    val vroumMissions = mutableStateOf<Set<String>>(emptySet())          // missions réussies : "<circuit>_<n>"
    val vroumStickers = mutableStateOf<Set<String>>(emptySet())          // album : "c_<circuit>", "t_<coupe>", "s_<image>"
    // Jardinier Zen : paliers d'outils débloqués (manuel / électrique), outil actif, streak
    val gardenManualTier = mutableIntStateOf(0)      // 0..6 = dernier palier acheté (0 = coupe-ongles, 6 = Épée de feu)
    val gardenElectricTier = mutableIntStateOf(-1)   // -1 = filière pas encore ouverte
    val gardenActiveTool = mutableIntStateOf(0)      // 0..6 manuel, 10..15 électrique
    val gardenStreak = mutableIntStateOf(0)
    val gardenLastDay = mutableStateOf("")           // yyyy-MM-dd de la dernière partie
    val gardenDailyBonusDay = mutableStateOf("")     // jour où le bonus x2 a déjà été pris

    /** Finesse de l'image des jeux en 3D : 0 Mollo, 1 Normal, 2 HD. Vaut pour l'appareil, pas pour un enfant. */
    val imageQuality = mutableIntStateOf(1)

    // Réglages communs à tous les quiz
    // Difficulté auto : le nombre de choix suit le niveau de l'enfant (Profiles.level)
    val quizAutoDifficulty = mutableStateOf(true)
    val quizChoices = mutableIntStateOf(6)
    val quizQuestions = mutableIntStateOf(10)
    val quizPointsCorrect = mutableIntStateOf(5)
    val quizPointsWrong = mutableIntStateOf(1)

    // Jeux d'arcade : durée d'une partie en secondes (10..180)
    val bubblesDuration = mutableIntStateOf(30)
    val starsDuration = mutableIntStateOf(30)

    // Guitare : type (index dans GuitarTypes.ALL) + cordes + frettes (manche)
    val guitarTypeIndex = mutableIntStateOf(0)
    val guitarStrings = mutableIntStateOf(6)
    val guitarFrets = mutableIntStateOf(12)

    // Rappel de soutien (Ko-fi) à afficher sur l'accueil : décidé à chaque lancement par countLaunch()
    val supportPromptDue = mutableStateOf(false)

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        sp = context.applicationContext.getSharedPreferences("goodbrainrot", Context.MODE_PRIVATE)
        babyMode.value = sp.getBoolean("baby_mode", false)
        pianoRainbowKeyboard.load()
        pianoClassicKeyboard.load()
        sayAnimalName.value = sp.getBoolean("say_animal_name", true)
        mascotTalksToBaby.value = sp.getBoolean("mascot_talks_baby", true)
        seasons.value = sp.getBoolean("seasons", true)
        parties.value = sp.getBoolean("parties", true)
        com.goodbrainrot.app.ui.fx.Seasons.refresh()
        useContentPhotos.value = sp.getBoolean("use_content_photos", true)
        realisticInstruments.value = sp.getBoolean("realistic_instruments", true)
        xylophoneReal.value = sp.getBoolean("xylophone_real", realisticInstruments.value)
        pianoClassic.value = sp.getBoolean("piano_classic", false)
        musicVolume.floatValue = sp.getFloat("vol_music", 0.85f)
        shotVolume.floatValue = sp.getFloat("vol_shot", 0.85f)
        explosionVolume.floatValue = sp.getFloat("vol_explosion", 0.85f)
        pickupVolume.floatValue = sp.getFloat("vol_pickup", 0.55f)
        bgIntensity.floatValue = sp.getFloat("bg_intensity", 0.6f)
        midBossScale.floatValue = sp.getFloat("midboss_scale", 1.0f).coerceIn(1f, 2f)
        midBossScaleLive = midBossScale.floatValue
        shmupLives.intValue = sp.getInt("shmup_lives", 3).coerceIn(1, 9)
        shmupTreasureMult.floatValue = sp.getFloat("shmup_treasure_mult", 1.0f).coerceIn(0.5f, 2f)
        shmupPowerupFreq.floatValue = sp.getFloat("shmup_powerup_freq", 1.0f).coerceIn(0.5f, 2f)
        shmupCoinDrop.floatValue = sp.getFloat("shmup_coin_drop", 0.5f).coerceIn(0f, 2f)
        // nouvelle clé : l'ancien réglage (35 % par défaut) est abandonné, tout le monde repart à 75 %
        enemyEntryVuln.floatValue = sp.getFloat("enemy_entry_vuln2", 0.75f)
        applyShmupVolumes()
        boatMinimap.value = sp.getBoolean("boat_minimap", true)
        // (nouvelle clé : l'ancien choix « boat_drift_only » est abandonné, tout le monde passe une fois à la manette)
        boatScheme.intValue = sp.getInt("boat_scheme", 0).coerceIn(0, 2)
        boatTurnDeg.floatValue = sp.getFloat("boat_turn_deg", 55f)
        boatDoubleTap.floatValue = sp.getFloat("boat_double_tap", 0.30f)
        quizAutoDifficulty.value = sp.getBoolean("quiz_auto_difficulty", true)
        quizChoices.intValue = sp.getInt("quiz_choices", 6)
        imageQuality.intValue = sp.getInt("image_quality", 1).coerceIn(0, 2); com.goodbrainrot.app.ui.Quality.choice = imageQuality.intValue
        quizQuestions.intValue = sp.getInt("quiz_questions", 10)
        quizPointsCorrect.intValue = sp.getInt("quiz_points_correct", 5)
        quizPointsWrong.intValue = sp.getInt("quiz_points_wrong", 1)
        bubblesDuration.intValue = sp.getInt("bubbles_duration", 30)
        starsDuration.intValue = sp.getInt("stars_duration", 30)
        guitarTypeIndex.intValue = sp.getInt("guitar_type", 0)
        guitarStrings.intValue = sp.getInt("guitar_strings", 6)
        guitarFrets.intValue = sp.getInt("guitar_frets", 12)
    }

    /** L'enfant actif a changé (ou l'appli démarre) : ses pièces, étoiles, achats et derniers choix. */
    fun loadChild() {
        vroumEndlessUnlocked.value = ChildData.flag("vroum_endless")
        vroumTutoSeen.value = ChildData.flag("vroum_tuto_seen")
        vroumVehicle.intValue = ChildData.int("vroum_vehicle", 0)
        vroumStars.value = ChildData.map("vroum_stars").mapNotNull { (k, v) -> v.toIntOrNull()?.let { k to it } }.toMap()
        // première ouverture de la bourse commune : Vroum et le jardin y versent chacun la leur
        if (ChildData.text("coins") == null) {
            val stars = vroumStars.value.values.sum()
            ChildData.put(
                "coins" to Rewards.openingPurse(ChildData.text("vroum_coins")?.toIntOrNull(), ChildData.text("garden_coins")?.toIntOrNull(), stars),
                "vroum_coins_total" to ChildData.int("vroum_coins_total", Rewards.garageGift(stars)),
                "vroum_coins" to null, "garden_coins" to null
            )
        }
        coins.intValue = ChildData.int("coins", 0)
        quizStars.value = ChildData.map("quiz_stars").mapValues { it.value.toIntOrNull() ?: 0 }
        vroumCoinsTotal.intValue = ChildData.int("vroum_coins_total", 0)
        vroumOwned.value = ChildData.set("vroum_owned")
        vroumMissions.value = ChildData.set("vroum_missions")
        bubbleWorlds.value = ChildData.set("bubbles_worlds")
        bubbleWorld.value = ChildData.text("bubbles_world") ?: ""
        vroumStickers.value = ChildData.set("vroum_stickers")
        vroumLook.value = ChildData.map("vroum_look")
        gardenPrecision.value = ChildData.map("garden_prec")
            .mapNotNull { (k, v) -> k.toIntOrNull()?.let { a -> v.toIntOrNull()?.let { a to it } } }.toMap()
        gardenManualTier.intValue = ChildData.int("garden_manual", 0)
        gardenElectricTier.intValue = ChildData.int("garden_electric", -1)
        gardenActiveTool.intValue = ChildData.int("garden_tool", 0)
        gardenStreak.intValue = ChildData.int("garden_streak", 0)
        gardenLastDay.value = ChildData.text("garden_last_day") ?: ""
        gardenDailyBonusDay.value = ChildData.text("garden_bonus_day") ?: ""
        childVersion.intValue++
    }

    /** Profil supprimé : ses anciennes clés, d'avant [ChildData], s'en vont aussi. */
    fun forgetChild(profileId: String) {
        val e = sp.edit()
        for (k in ChildKeys.FORMER_PER_PROFILE) e.remove("${k}_$profileId")
        e.apply()
    }

    fun setBabyMode(value: Boolean) {
        babyMode.value = value
        sp.edit().putBoolean("baby_mode", value).apply()
    }

    /** Compte un lancement de l'app (pas une rotation ni un changement de langue) et arme le rappel de soutien s'il est dû. */
    fun countLaunch() {
        val count = sp.getInt("usage_count", 0) + 1
        // (le film d'ouverture : seulement pour qui découvre l'appli, jamais après une mise à jour)
        sp.edit().putInt("usage_count", count).apply { if (count == 1) putBoolean("film_due", true) }.apply()
        supportPromptDue.value = shouldShowSupportPrompt(count, sp.getBoolean("support_optout", false))
    }

    /** L'avis de santé (écrans et jeunes enfants) : au premier lancement, puis une fois par mois. Il reste lisible dans l'espace parents. */
    fun healthNoticeDue(): Boolean = System.currentTimeMillis() - sp.getLong("health_notice_at", 0L) !in 0L..30L * 24 * 3600 * 1000
    fun healthNoticeSeen() = sp.edit().putLong("health_notice_at", System.currentTimeMillis()).apply()

    /** Le film d'ouverture : une seule fois, à la première ouverture. Il se revoit dans l'espace parents. */
    fun filmDue(): Boolean = sp.getBoolean("film_due", false)
    fun filmSeen() = sp.edit().putBoolean("film_due", false).apply()
    /** L'autorisation du micro n'est proposée d'elle-même qu'une seule fois par appareil. */
    fun micAsked(): Boolean = sp.getBoolean("mic_asked", false)
    fun setMicAsked() = sp.edit().putBoolean("mic_asked", true).apply()
    /** Pareil pour la caméra (le miroir magique). */
    fun camAsked(): Boolean = sp.getBoolean("cam_asked", false)
    fun setCamAsked() = sp.edit().putBoolean("cam_asked", true).apply()

    /** Ferme le rappel de soutien ; [optOut] = case « Ne plus me le demander » cochée. */
    fun dismissSupportPrompt(optOut: Boolean) {
        supportPromptDue.value = false
        if (optOut) sp.edit().putBoolean("support_optout", true).apply()
    }

    /**
     * Pousse les volumes du shmup vers les moteurs audio.
     * Les SFX suivent une courbe quadratique (v²) : un réglage bas est VRAIMENT faible, pour que
     * la musique reste au-dessus des tirs/explosions/objets même quand ceux-ci sont à 10 %.
     */
    fun applyShmupVolumes() {
        GameMusic.musicVolume = musicVolume.floatValue
        GameMusic.applyVolume()
        SoundEngine.shotVolume = shotVolume.floatValue * shotVolume.floatValue
        SoundEngine.explosionVolume = explosionVolume.floatValue * explosionVolume.floatValue
        SoundEngine.pickupVolume = pickupVolume.floatValue * pickupVolume.floatValue
    }

    fun setMusicVolume(v: Float) {
        musicVolume.floatValue = v; sp.edit().putFloat("vol_music", v).apply(); applyShmupVolumes()
    }
    fun setShotVolume(v: Float) {
        shotVolume.floatValue = v; sp.edit().putFloat("vol_shot", v).apply(); applyShmupVolumes()
    }
    fun setExplosionVolume(v: Float) {
        explosionVolume.floatValue = v; sp.edit().putFloat("vol_explosion", v).apply(); applyShmupVolumes()
    }
    fun setPickupVolume(v: Float) {
        pickupVolume.floatValue = v; sp.edit().putFloat("vol_pickup", v).apply(); applyShmupVolumes()
    }
    fun setBgIntensity(v: Float) {
        bgIntensity.floatValue = v; sp.edit().putFloat("bg_intensity", v).apply()
    }
    fun setMidBossScale(v: Float) {
        midBossScale.floatValue = v; midBossScaleLive = v; sp.edit().putFloat("midboss_scale", v).apply()
    }
    fun setShmupLives(v: Int) {
        shmupLives.intValue = v; sp.edit().putInt("shmup_lives", v).apply()
    }
    fun setShmupTreasureMult(v: Float) {
        shmupTreasureMult.floatValue = v; sp.edit().putFloat("shmup_treasure_mult", v).apply()
    }
    fun setShmupPowerupFreq(v: Float) {
        shmupPowerupFreq.floatValue = v; sp.edit().putFloat("shmup_powerup_freq", v).apply()
    }
    fun setShmupCoinDrop(v: Float) {
        shmupCoinDrop.floatValue = v; sp.edit().putFloat("shmup_coin_drop", v).apply()
    }
    /** Onglet « Jeu » de Crimson Sky : retour aux réglages d'origine (les volumes ne bougent pas). */
    fun resetShmupTuning() {
        setBgIntensity(0.6f); setMidBossScale(1f); setShmupLives(3); setShmupTreasureMult(1f)
        setShmupPowerupFreq(1f); setShmupCoinDrop(0.5f); setEnemyEntryVuln(0.75f)
    }

    fun setEnemyEntryVuln(v: Float) {
        enemyEntryVuln.floatValue = v; sp.edit().putFloat("enemy_entry_vuln2", v).apply()
    }

    fun setPianoClassic(value: Boolean) {
        pianoClassic.value = value
        sp.edit().putBoolean("piano_classic", value).apply()
    }

    fun setXylophoneReal(value: Boolean) {
        xylophoneReal.value = value
        sp.edit().putBoolean("xylophone_real", value).apply()
    }

    fun setSayAnimalName(value: Boolean) {
        sayAnimalName.value = value
        sp.edit().putBoolean("say_animal_name", value).apply()
    }

    fun setSeasons(value: Boolean) {
        seasons.value = value
        sp.edit().putBoolean("seasons", value).apply()
        com.goodbrainrot.app.ui.fx.Seasons.refresh()
    }

    fun setParties(value: Boolean) {
        parties.value = value
        sp.edit().putBoolean("parties", value).apply()
        com.goodbrainrot.app.ui.fx.Seasons.refresh()
    }

    fun setMascotTalksToBaby(value: Boolean) {
        mascotTalksToBaby.value = value
        sp.edit().putBoolean("mascot_talks_baby", value).apply()
    }

    fun setUseContentPhotos(value: Boolean) {
        useContentPhotos.value = value
        sp.edit().putBoolean("use_content_photos", value).apply()
    }

    fun setRealisticInstruments(value: Boolean) {
        realisticInstruments.value = value
        sp.edit().putBoolean("realistic_instruments", value).apply()
    }

    /** Mémorise le meilleur résultat à un quiz (ne régresse jamais). */
    fun setQuizStars(type: QuizType, stars: Int) {
        if (stars <= (quizStars.value[type.name] ?: 0)) return
        quizStars.value = quizStars.value + (type.name to stars)
        ChildData.put("quiz_stars" to quizStars.value)
    }
    fun clearQuizStars() { quizStars.value = emptyMap(); ChildData.put("quiz_stars" to null) }

    /** Mémorise le meilleur nombre d'étoiles pour un circuit (ne régresse jamais). */
    fun setVroumStars(key: String, stars: Int) {
        if (stars <= (vroumStars.value[key] ?: 0)) return
        val m = vroumStars.value.toMutableMap(); m[key] = stars; vroumStars.value = m
        ChildData.put("vroum_stars" to m)
    }
    /** Fantôme du meilleur temps d'une Course : "véhicule;temps;d0:l0,d1:l1,..." (dist en dm, voie, un échantillon / 0,25 s). */
    fun setGardenPrecision(shape: Int, prec: Int) {
        if (prec <= (gardenPrecision.value[shape] ?: 0)) return
        val m = gardenPrecision.value.toMutableMap(); m[shape] = prec; gardenPrecision.value = m
        ChildData.put("garden_prec" to m)
    }

    fun addVroumMission(key: String) { vroumMissions.value = vroumMissions.value + key; ChildData.put("vroum_missions" to vroumMissions.value) }
    fun addVroumSticker(key: String) { vroumStickers.value = vroumStickers.value + key; ChildData.put("vroum_stickers" to vroumStickers.value) }
    /** Des pièces gagnées, où que ce soit dans l'appli. */
    fun addCoins(n: Int) {
        if (n <= 0) return
        coins.intValue += n
        ChildData.put("coins" to coins.intValue)
    }
    /** Dépense [price] pièces et range [bought], ce qu'elles achètent, dans la même écriture ; false, sans rien changer, s'il en manque. */
    fun spendCoins(price: Int, vararg bought: Pair<String, Any?>): Boolean {
        if (coins.intValue < price) return false
        coins.intValue -= price; ChildData.put("coins" to coins.intValue, *bought); return true
    }
    /** Pièces d'une course : dans la bourse, et au compte du rang de pilote. */
    fun addVroumCoins(n: Int) {
        if (n <= 0) return
        coins.intValue += n; vroumCoinsTotal.intValue += n
        ChildData.put("coins" to coins.intValue, "vroum_coins_total" to vroumCoinsTotal.intValue)
    }
    /** Achat du garage : débite le porte-monnaie et mémorise l'objet ; false s'il manque des pièces. */
    fun buyVroum(key: String, price: Int): Boolean {
        if (key in vroumOwned.value) return true
        if (coins.intValue < price) return false
        coins.intValue -= price; vroumOwned.value = vroumOwned.value + key
        ChildData.put("coins" to coins.intValue, "vroum_owned" to vroumOwned.value)
        return true
    }
    /** Achat d'un monde des Bulles ; false s'il manque des pièces. */
    fun buyBubbleWorld(key: String, price: Int): Boolean {
        if (key in bubbleWorlds.value) return true
        if (coins.intValue < price) return false
        coins.intValue -= price; bubbleWorlds.value = bubbleWorlds.value + key
        ChildData.put("coins" to coins.intValue, "bubbles_worlds" to bubbleWorlds.value)
        return true
    }
    /** Un monde offert par l'album d'autocollants : il reste ouvert pour de bon. */
    fun giveBubbleWorld(key: String) { bubbleWorlds.value = bubbleWorlds.value + key; ChildData.put("bubbles_worlds" to bubbleWorlds.value) }
    fun chooseBubbleWorld(key: String) { if (bubbleWorld.value != key) { bubbleWorld.value = key; ChildData.put("bubbles_world" to key) } }
    fun setVroumLook(k: String, v: String) {
        val m = vroumLook.value.toMutableMap(); m[k] = v; vroumLook.value = m
        ChildData.put("vroum_look" to m)
    }
    fun setBoatMinimap(value: Boolean) {
        boatMinimap.value = value
        sp.edit().putBoolean("boat_minimap", value).apply()
    }
    fun setBoatScheme(value: Int) {
        boatScheme.intValue = value
        sp.edit().putInt("boat_scheme", value).apply()
    }    fun setBoatTurnDeg(value: Float) {
        boatTurnDeg.floatValue = value
        sp.edit().putFloat("boat_turn_deg", value).apply()
    }
    fun setBoatDoubleTap(value: Float) {
        boatDoubleTap.floatValue = value
        sp.edit().putFloat("boat_double_tap", value).apply()
    }

    fun setVroumTutoSeen(value: Boolean) {
        vroumTutoSeen.value = value
        ChildData.put("vroum_tuto_seen" to value)
    }

    fun setVroumVehicle(v: Int) { if (vroumVehicle.intValue != v) { vroumVehicle.intValue = v; ChildData.put("vroum_vehicle" to v) } }

    fun vroumGhost(key: String): String? = ChildData.text(ChildKeys.GHOST + key)
    fun setVroumGhost(key: String, v: String) = ChildData.put(ChildKeys.GHOST + key to v)

    /** Achat d'un outil du jardin (palier [tier] de sa filière), aussitôt pris en main ; false s'il manque des pièces. */
    fun buyGardenTool(id: Int, electric: Boolean, tier: Int, price: Int): Boolean {
        if (coins.intValue < price) return false
        coins.intValue -= price; gardenActiveTool.intValue = id
        if (electric) gardenElectricTier.intValue = tier else gardenManualTier.intValue = tier
        ChildData.put("coins" to coins.intValue, (if (electric) "garden_electric" else "garden_manual") to tier, "garden_tool" to id)
        return true
    }
    fun setGardenActiveTool(v: Int) { gardenActiveTool.intValue = v; ChildData.put("garden_tool" to v) }
    fun setGardenStreak(v: Int, day: String) {
        gardenStreak.intValue = v; gardenLastDay.value = day
        ChildData.put("garden_streak" to v, "garden_last_day" to day)
    }
    fun setGardenDailyBonusDay(day: String) { gardenDailyBonusDay.value = day; ChildData.put("garden_bonus_day" to day) }

    fun setVroumEndlessUnlocked(value: Boolean) {
        vroumEndlessUnlocked.value = value
        ChildData.put("vroum_endless" to value)
    }

    fun setQuizAutoDifficulty(value: Boolean) {
        quizAutoDifficulty.value = value
        sp.edit().putBoolean("quiz_auto_difficulty", value).apply()
    }

    fun setImageQuality(value: Int) {
        imageQuality.intValue = value; com.goodbrainrot.app.ui.Quality.choice = value
        sp.edit().putInt("image_quality", value).apply()
    }

    fun setQuizChoices(value: Int) {
        quizChoices.intValue = value
        sp.edit().putInt("quiz_choices", value).apply()
    }

    fun setQuizQuestions(value: Int) {
        quizQuestions.intValue = value
        sp.edit().putInt("quiz_questions", value).apply()
    }

    fun setQuizPointsCorrect(value: Int) {
        quizPointsCorrect.intValue = value
        sp.edit().putInt("quiz_points_correct", value).apply()
    }

    fun setQuizPointsWrong(value: Int) {
        quizPointsWrong.intValue = value
        sp.edit().putInt("quiz_points_wrong", value).apply()
    }

    // Réglages de jeu PAR ENFANT : le dernier choix est gardé. Avant tout choix, la durée réglée autrefois pour tout
    // l'appareil, sinon la valeur de départ de son âge.
    private val childVersion = mutableIntStateOf(0)

    private fun arcadeDuration(key: String, shared: Int): Int {
        childVersion.intValue; Profiles.version.value
        if (!initialized) return shared
        return ChildData.int(key, if (sp.contains(key)) shared else AgeRules.of(Profiles.current().age).arcadeSeconds)
    }
    fun bubblesDurationNow(): Int = arcadeDuration("bubbles_duration", bubblesDuration.intValue)
    fun starsDurationNow(): Int = arcadeDuration("stars_duration", starsDuration.intValue)
    fun chooseBubblesDuration(value: Int) = choose("bubbles_duration", value)
    fun chooseStarsDuration(value: Int) = choose("stars_duration", value)

    /** Difficulté proposée à l'ouverture de Vroum (0 facile, 1 moyen, 2 difficile). */
    fun vroumDifficulty(): Int = ChildData.int("vroum_difficulty", AgeRules.of(Profiles.current().age).vroumDifficulty).coerceIn(0, 2)
    fun chooseVroumDifficulty(value: Int) = choose("vroum_difficulty", value)

    private fun choose(key: String, value: Int) {
        ChildData.put(key to value)
        childVersion.intValue++
    }

    fun setGuitarTypeIndex(value: Int) {
        guitarTypeIndex.intValue = value
        sp.edit().putInt("guitar_type", value).apply()
    }

    /** Bouton [k] de la guitare [type], tel que l'enfant l'a laissé ; [start] s'il n'y a jamais touché. */
    fun guitarKnob(type: String, k: Int, start: Float): Float = sp.getFloat("guitar_knob_${type}_$k", start)
    fun setGuitarKnob(type: String, k: Int, value: Float) = sp.edit().putFloat("guitar_knob_${type}_$k", value).apply()

    fun setGuitarStrings(value: Int) {
        guitarStrings.intValue = value
        sp.edit().putInt("guitar_strings", value).apply()
    }

    fun setGuitarFrets(value: Int) {
        guitarFrets.intValue = value
        sp.edit().putInt("guitar_frets", value).apply()
    }

    // Musique › Apprentissage : morceaux joués jusqu'au bout par l'enfant actif (« xylophone:ode », « piano:elise »…).
    fun learnedSongs(): Set<String> {
        childVersion.intValue
        return ChildData.set(ChildKeys.LEARNED_SONGS)
    }

    fun markLearned(instrument: String, songId: String) {
        val entry = "$instrument:$songId"
        val done = learnedSongs()
        if (entry in done) return
        ChildData.put(ChildKeys.LEARNED_SONGS to done + entry)
        childVersion.intValue++
    }
}

/** Types de quiz gérés par le moteur générique. */
enum class QuizType {
    ANIMAL, NUMBER, LETTER, COLOR, SHAPE, COUNT, SOUND, MAMA,
    // Quiz « devine » à base d'images de contenu
    IMG_ANIMAL, IMG_VEHICLE, IMG_DINO, IMG_FLOWER, IMG_TREE, IMG_MIXED,
    // drapeaux dessinés, métiers (images IA), instruments reconnus à l'oreille
    FLAG, JOB, INSTRUMENT
}
