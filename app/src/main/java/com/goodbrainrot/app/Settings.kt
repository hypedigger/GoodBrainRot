package com.goodbrainrot.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.Profiles

/**
 * Préférences de l'application, exposées en états Compose pour que les écrans
 * se recomposent quand une option change. Persistance : SharedPreferences.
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

    // Jardinier Zen : pièces, paliers d'outils débloqués (manuel / électrique), outil actif, streak
    val gardenCoins = mutableIntStateOf(0)
    // Vroum : porte-monnaie (pièces gagnées en course), cumul à vie (rang de pilote), achats du garage, apparence choisie
    val vroumCoins = mutableIntStateOf(0)
    val vroumCoinsTotal = mutableIntStateOf(0)
    val vroumOwned = mutableStateOf<Set<String>>(emptySet())
    val vroumLook = mutableStateOf<Map<String, String>>(emptyMap())      // "paint_<bolide>" -> peinture, "trail" -> traînée
    val vroumMissions = mutableStateOf<Set<String>>(emptySet())          // missions réussies : "<circuit>_<n>"
    val vroumStickers = mutableStateOf<Set<String>>(emptySet())          // album : "c_<circuit>", "t_<coupe>", "s_<image>"
    val gardenManualTier = mutableIntStateOf(0)      // 0..6 = dernier palier acheté (0 = coupe-ongles, 6 = Épée de feu)
    val gardenElectricTier = mutableIntStateOf(-1)   // -1 = filière pas encore ouverte
    val gardenActiveTool = mutableIntStateOf(0)      // 0..6 manuel, 10..15 électrique
    val gardenStreak = mutableIntStateOf(0)
    val gardenLastDay = mutableStateOf("")           // yyyy-MM-dd de la dernière partie
    val gardenDailyBonusDay = mutableStateOf("")     // jour où le bonus x2 a déjà été pris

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
        vroumEndlessUnlocked.value = sp.getBoolean("vroum_endless", false)
        vroumTutoSeen.value = sp.getBoolean("vroum_tuto_seen", false)
        vroumVehicle.intValue = sp.getInt("vroum_vehicle", 0)
        boatMinimap.value = sp.getBoolean("boat_minimap", true)
        // (nouvelle clé : l'ancien choix « boat_drift_only » est abandonné, tout le monde passe une fois à la manette)
        boatScheme.intValue = sp.getInt("boat_scheme", 0).coerceIn(0, 2)
        boatTurnDeg.floatValue = sp.getFloat("boat_turn_deg", 55f)
        boatDoubleTap.floatValue = sp.getFloat("boat_double_tap", 0.30f)
        gardenPrecision.value = (sp.getString("garden_prec", "") ?: "").split("|").mapNotNull { e ->
            val p = e.split(":"); if (p.size == 2) p[0].toIntOrNull()?.let { k -> p[1].toIntOrNull()?.let { k to it } } else null
        }.toMap()
        vroumStars.value = (sp.getString("vroum_stars", "") ?: "").split("|").mapNotNull { e ->
            val p = e.split(":"); if (p.size == 2) p[1].toIntOrNull()?.let { p[0] to it } else null
        }.toMap()
        gardenCoins.intValue = sp.getInt("garden_coins", 0)
        // première ouverture du garage : cadeau de bienvenue, plus 20 pièces par étoile déjà gagnée dans Vroum
        if (!sp.contains("vroum_coins")) { val gift = 100 + 20 * vroumStars.value.values.sum(); sp.edit().putInt("vroum_coins", gift).putInt("vroum_coins_total", gift).apply() }
        vroumCoins.intValue = sp.getInt("vroum_coins", 0); vroumCoinsTotal.intValue = sp.getInt("vroum_coins_total", 0)
        vroumOwned.value = (sp.getString("vroum_owned", "") ?: "").split("|").filter { it.isNotEmpty() }.toSet()
        vroumMissions.value = (sp.getString("vroum_missions", "") ?: "").split("|").filter { it.isNotEmpty() }.toSet()
        vroumStickers.value = (sp.getString("vroum_stickers", "") ?: "").split("|").filter { it.isNotEmpty() }.toSet()
        vroumLook.value = (sp.getString("vroum_look", "") ?: "").split("|").mapNotNull { e -> val q = e.split(":"); if (q.size == 2) q[0] to q[1] else null }.toMap()
        gardenManualTier.intValue = sp.getInt("garden_manual", 0)
        gardenElectricTier.intValue = sp.getInt("garden_electric", -1)
        gardenActiveTool.intValue = sp.getInt("garden_tool", 0)
        gardenStreak.intValue = sp.getInt("garden_streak", 0)
        gardenLastDay.value = sp.getString("garden_last_day", "") ?: ""
        gardenDailyBonusDay.value = sp.getString("garden_bonus_day", "") ?: ""
        quizAutoDifficulty.value = sp.getBoolean("quiz_auto_difficulty", true)
        quizChoices.intValue = sp.getInt("quiz_choices", 6)
        quizQuestions.intValue = sp.getInt("quiz_questions", 10)
        quizPointsCorrect.intValue = sp.getInt("quiz_points_correct", 5)
        quizPointsWrong.intValue = sp.getInt("quiz_points_wrong", 1)
        bubblesDuration.intValue = sp.getInt("bubbles_duration", 30)
        starsDuration.intValue = sp.getInt("stars_duration", 30)
        guitarTypeIndex.intValue = sp.getInt("guitar_type", 0)
        guitarStrings.intValue = sp.getInt("guitar_strings", 6)
        guitarFrets.intValue = sp.getInt("guitar_frets", 12)
    }

    fun setBabyMode(value: Boolean) {
        babyMode.value = value
        sp.edit().putBoolean("baby_mode", value).apply()
    }

    /** Compte un lancement de l'app (pas une rotation ni un changement de langue) et arme le rappel de soutien s'il est dû. */
    fun countLaunch() {
        val count = sp.getInt("usage_count", 0) + 1
        sp.edit().putInt("usage_count", count).apply()
        supportPromptDue.value = shouldShowSupportPrompt(count, sp.getBoolean("support_optout", false))
    }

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

    fun setUseContentPhotos(value: Boolean) {
        useContentPhotos.value = value
        sp.edit().putBoolean("use_content_photos", value).apply()
    }

    fun setRealisticInstruments(value: Boolean) {
        realisticInstruments.value = value
        sp.edit().putBoolean("realistic_instruments", value).apply()
    }

    /** Mémorise le meilleur nombre d'étoiles pour un circuit (ne régresse jamais). */
    fun setVroumStars(key: String, stars: Int) {
        if (stars <= (vroumStars.value[key] ?: 0)) return
        val m = vroumStars.value.toMutableMap(); m[key] = stars; vroumStars.value = m
        sp.edit().putString("vroum_stars", m.entries.joinToString("|") { "${it.key}:${it.value}" }).apply()
    }
    /** Fantôme du meilleur temps d'une Course : "véhicule;temps;d0:l0,d1:l1,..." (dist en dm, voie, un échantillon / 0,25 s). */
    fun setGardenPrecision(shape: Int, prec: Int) {
        if (prec <= (gardenPrecision.value[shape] ?: 0)) return
        val m = gardenPrecision.value.toMutableMap(); m[shape] = prec; gardenPrecision.value = m
        sp.edit().putString("garden_prec", m.entries.joinToString("|") { "${it.key}:${it.value}" }).apply()
    }

    fun addVroumMission(key: String) { vroumMissions.value = vroumMissions.value + key; sp.edit().putString("vroum_missions", vroumMissions.value.joinToString("|")).apply() }
    fun addVroumSticker(key: String) { vroumStickers.value = vroumStickers.value + key; sp.edit().putString("vroum_stickers", vroumStickers.value.joinToString("|")).apply() }
    fun addVroumCoins(n: Int) {
        if (n <= 0) return
        vroumCoins.intValue += n; vroumCoinsTotal.intValue += n
        sp.edit().putInt("vroum_coins", vroumCoins.intValue).putInt("vroum_coins_total", vroumCoinsTotal.intValue).apply()
    }
    /** Achat du garage : débite le porte-monnaie et mémorise l'objet ; false s'il manque des pièces. */
    fun buyVroum(key: String, price: Int): Boolean {
        if (key in vroumOwned.value) return true
        if (vroumCoins.intValue < price) return false
        vroumCoins.intValue -= price; vroumOwned.value = vroumOwned.value + key
        sp.edit().putInt("vroum_coins", vroumCoins.intValue).putString("vroum_owned", vroumOwned.value.joinToString("|")).apply()
        return true
    }
    fun setVroumLook(k: String, v: String) {
        val m = vroumLook.value.toMutableMap(); m[k] = v; vroumLook.value = m
        sp.edit().putString("vroum_look", m.entries.joinToString("|") { "${it.key}:${it.value}" }).apply()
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
        sp.edit().putBoolean("vroum_tuto_seen", value).apply()
    }

    fun setVroumVehicle(v: Int) { if (vroumVehicle.intValue != v) { vroumVehicle.intValue = v; sp.edit().putInt("vroum_vehicle", v).apply() } }

    fun vroumGhost(key: String): String? = sp.getString("vroum_ghost_$key", null)
    fun setVroumGhost(key: String, v: String) = sp.edit().putString("vroum_ghost_$key", v).apply()

    fun setGardenCoins(v: Int) { gardenCoins.intValue = v; sp.edit().putInt("garden_coins", v).apply() }
    fun setGardenManualTier(v: Int) { gardenManualTier.intValue = v; sp.edit().putInt("garden_manual", v).apply() }
    fun setGardenElectricTier(v: Int) { gardenElectricTier.intValue = v; sp.edit().putInt("garden_electric", v).apply() }
    fun setGardenActiveTool(v: Int) { gardenActiveTool.intValue = v; sp.edit().putInt("garden_tool", v).apply() }
    fun setGardenStreak(v: Int, day: String) {
        gardenStreak.intValue = v; gardenLastDay.value = day
        sp.edit().putInt("garden_streak", v).putString("garden_last_day", day).apply()
    }
    fun setGardenDailyBonusDay(day: String) { gardenDailyBonusDay.value = day; sp.edit().putString("garden_bonus_day", day).apply() }

    fun setVroumEndlessUnlocked(value: Boolean) {
        vroumEndlessUnlocked.value = value
        sp.edit().putBoolean("vroum_endless", value).apply()
    }

    fun setQuizAutoDifficulty(value: Boolean) {
        quizAutoDifficulty.value = value
        sp.edit().putBoolean("quiz_auto_difficulty", value).apply()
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

    fun setBubblesDuration(value: Int) {
        bubblesDuration.intValue = value
        sp.edit().putInt("bubbles_duration", value).apply()
    }

    fun setStarsDuration(value: Int) {
        starsDuration.intValue = value
        sp.edit().putInt("stars_duration", value).apply()
    }

    // Réglages de jeu PAR PROFIL, dès que l'âge du profil est renseigné : son âge donne la valeur de départ, puis son
    // dernier choix est gardé. Sans âge : le réglage commun à l'appareil (durées), ou « Moyen » à chaque ouverture (Vroum).
    private val ageSettingsVersion = mutableIntStateOf(0)

    private fun arcadeDuration(key: String, shared: Int): Int {
        ageSettingsVersion.intValue; Profiles.version.value
        val p = Profiles.current()
        if (p.age == AgeBand.UNSET || !initialized) return shared
        // (une durée déjà choisie à la main sur l'appareil passe devant celle de l'âge)
        return sp.getInt("${key}_${p.id}", if (sp.contains(key)) shared else AgeRules.of(p.age).arcadeSeconds)
    }
    fun bubblesDurationNow(): Int = arcadeDuration("bubbles_duration", bubblesDuration.intValue)
    fun starsDurationNow(): Int = arcadeDuration("stars_duration", starsDuration.intValue)
    fun chooseBubblesDuration(value: Int) = chooseForProfile("bubbles_duration", value) { setBubblesDuration(value) }
    fun chooseStarsDuration(value: Int) = chooseForProfile("stars_duration", value) { setStarsDuration(value) }

    /** Difficulté proposée à l'ouverture de Vroum (0 facile, 1 moyen, 2 difficile). */
    fun vroumDifficulty(): Int {
        val p = Profiles.current()
        val start = AgeRules.of(p.age).vroumDifficulty
        return if (p.age == AgeBand.UNSET || !initialized) start else sp.getInt("vroum_difficulty_${p.id}", start).coerceIn(0, 2)
    }
    fun chooseVroumDifficulty(value: Int) = chooseForProfile("vroum_difficulty", value) { }

    private fun chooseForProfile(key: String, value: Int, withoutAge: () -> Unit) {
        val p = Profiles.current()
        if (p.age == AgeBand.UNSET) { withoutAge(); return }
        sp.edit().putInt("${key}_${p.id}", value).apply()
        ageSettingsVersion.intValue++
    }

    fun setGuitarTypeIndex(value: Int) {
        guitarTypeIndex.intValue = value
        sp.edit().putInt("guitar_type", value).apply()
    }

    fun setGuitarStrings(value: Int) {
        guitarStrings.intValue = value
        sp.edit().putInt("guitar_strings", value).apply()
    }

    fun setGuitarFrets(value: Int) {
        guitarFrets.intValue = value
        sp.edit().putInt("guitar_frets", value).apply()
    }

    // Musique › Apprentissage : morceaux joués jusqu'au bout, PAR PROFIL (« xylophone:ode », « piano:elise »…).
    private val learnVersion = mutableIntStateOf(0)

    private fun learnKey(): String =
        "learn_done_" + com.goodbrainrot.app.data.Profiles.currentId.value.ifBlank { "default" }

    /** Morceaux appris par le profil actif (se recompose au changement de profil ou après [markLearned]). */
    fun learnedSongs(): Set<String> {
        learnVersion.intValue
        if (!initialized) return emptySet()
        return (sp.getString(learnKey(), "") ?: "").split("|").filter { it.isNotEmpty() }.toSet()
    }

    fun markLearned(instrument: String, songId: String) {
        if (!initialized) return
        val entry = "$instrument:$songId"
        val done = learnedSongs()
        if (entry in done) return
        sp.edit().putString(learnKey(), (done + entry).joinToString("|")).apply()
        learnVersion.intValue++
    }
}

/** Types de quiz gérés par le moteur générique. */
enum class QuizType {
    ANIMAL, NUMBER, LETTER, COLOR, SHAPE, COUNT, SOUND, MAMA,
    // Quiz « devine » à base d'images de contenu
    IMG_ANIMAL, IMG_VEHICLE, IMG_DINO, IMG_FLOWER, IMG_MIXED,
    // drapeaux dessinés, métiers (images IA), instruments reconnus à l'oreille
    FLAG, JOB, INSTRUMENT
}
