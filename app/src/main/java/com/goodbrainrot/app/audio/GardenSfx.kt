package com.goodbrainrot.app.audio

import android.os.SystemClock
import kotlin.random.Random

/**
 * Bruitages du Jardinier Zen : gestes, récompenses et moments de la partie synthétisés par scripts/make_garden_sfx.py ;
 * outils (coupes, moteurs, élans, hache et laser ultimes) tirés d'enregistrements réels par scripts/make_garden_tool_sfx.py.
 *
 * Chaque son existe en plusieurs VARIANTES (fichiers « clé », « clé_2 », « clé_3 »…) : une [Bank] en tire une au
 * hasard, jamais deux fois la même de suite, avec une légère variation de hauteur par-dessus. Une lame entendue deux
 * cents fois dans une partie ne doit pas être un seul fichier rejoué.
 *
 * Garde-fous pour le SoundPool (20 flux) :
 *  - [Bank.minGapMs] : plusieurs évènements identiques dans le même instant (laser qui tranche tout l'écran, outil
 *    électrique) ne lancent pas dix flux d'un coup — le deuxième joue moins fort, les suivants sont ignorés ;
 *  - priorité : gestes et lancers (0) < coupes (1) < récompenses et erreurs (2) < fins de partie, outils ultimes et
 *    moteur en boucle (3). Quand les flux manquent, ce sont les sons les moins importants qui sont coupés.
 *
 * Toujours appelé depuis la boucle d'évènements de l'écran (un seul fil) : pas de synchronisation.
 */
object GardenSfx {
    class Bank(base: String, count: Int, private val priority: Int = 1, private val minGapMs: Long = 0L) {
        private val keys = Array(count) { if (it == 0) base else base + "_" + (it + 1) }
        private var last = -1
        private var lastAt = 0L
        private var stacked = 0

        /** Joue une variante ; hauteur tirée entre [rateLo] et [rateHi]. Renvoie false si rien n'a été joué. */
        fun play(volume: Float = 1f, rateLo: Float = 1f, rateHi: Float = rateLo): Boolean {
            var vol = volume
            if (minGapMs > 0L) {
                val now = SystemClock.uptimeMillis()
                if (now - lastAt < minGapMs) {
                    if (stacked >= 1) return false
                    stacked++; vol *= 0.65f
                } else { stacked = 0; lastAt = now }
            }
            var i = 0
            if (keys.size > 1) {
                i = Random.nextInt(if (last < 0) keys.size else keys.size - 1)
                if (last >= 0 && i >= last) i++          // jamais la même variante deux fois de suite
            }
            last = i
            val rate = if (rateHi > rateLo) rateLo + Random.nextFloat() * (rateHi - rateLo) else rateLo
            return Sfx.playEx(keys[i], vol, rate, priority) != 0
        }
    }

    // Tranche : gestes et coupes
    val SWISH = Bank("gz_swish", 5, priority = 0, minGapMs = 90L)
    val LAUNCH = Bank("gz_launch", 4, priority = 0, minGapMs = 60L)
    val SPLAT = Bank("gz_splat", 5, minGapMs = 30L)
    val BAMBOO = Bank("gz_bamboo", 4, minGapMs = 30L)
    // branche trop épaisse
    val CHEW = Bank("gz_chew", 4, priority = 0, minGapMs = 70L)
    // récompenses
    val SLOWMO = Bank("gz_slowmo", 2, priority = 2)
    val GOLD = Bank("gz_gold", 3, priority = 2, minGapMs = 60L)
    val TCHAK = Bank("gz_tchak", 3, priority = 3)
    val NUKE = Bank("gz_nuke", 2, priority = 3)
    // erreurs (gentilles) : « oh-oh » de bois, piqûre, nid, pousse fanée
    val UHOH = Bank("gz_error", 3, priority = 2, minGapMs = 120L)
    val STING = Bank("gz_sting", 3, priority = 3, minGapMs = 120L)
    val NEST = Bank("gz_nest", 3, priority = 2, minGapMs = 120L)
    val MISS = Bank("gz_miss", 3, minGapMs = 150L)
    // moments de la partie
    val NEWBUSH = Bank("gz_newbush", 2)
    val DONE = Bank("gz_done", 3, priority = 2)
    val WATERED = Bank("gz_watered", 2, priority = 2)
    val TIMEUP = Bank("gz_timeup", 2, priority = 3)
    val DEAD = Bank("gz_dead", 2, priority = 3)

    private val COMBO = arrayOf("gz_combo3", "gz_combo4", "gz_combo5", "gz_combo6", "gz_combo7", "gz_combo8")

    /** Récompense du combo d'un seul geste : la montée s'allonge et grimpe avec le nombre de coupes (3 à 8 et plus). */
    fun combo(hits: Int) { Sfx.playEx(COMBO[hits.coerceIn(3, 8) - 3], 0.95f, 1f, 3) }

    // ------------------------------------------------------------------------------------------------ outils
    // Enregistrements réels (Freesound CC0) retravaillés par scripts/make_garden_tool_sfx.py : un jeu de sons par outil
    // de l'atelier, plus une couche commune « brindille + feuilles » posée sous chaque coupe.

    /** Couche commune de chaque coupe : la brindille casse, les feuilles froissent. */
    val LEAF = Bank("gt_leaf", 5, priority = 0, minGapMs = 45L)

    /**
     * Sons d'un outil.
     *  - [cut] : la coupe (variantes), jouée à chaque pousse tranchée ; [leafVol] = part de la couche [LEAF] dessous.
     *  - outils électriques : [loop] = moteur en boucle tant que le doigt est posé, à [loopVol] ; sa hauteur monte avec la
     *    vitesse du geste ([speedPitch]) et bouge quand la lame mord ([loadPitch] < 0 : le moteur peine un instant).
     *  - [start] : accent au moment où le doigt se pose (allumage du sabre, coup d'accélérateur de la tronçonneuse).
     *  - [swing] : élan d'un geste rapide (hache, sabre), une fois par élan.
     */
    class ToolSound(
        val cut: Bank, val cutVol: Float, val leafVol: Float,
        val loop: String? = null, val loopVol: Float = 0.5f, val speedPitch: Float = 0f, val loadPitch: Float = 0f,
        val start: Bank? = null, val startVol: Float = 0.8f,
        val swing: Bank? = null, val swingVol: Float = 0.7f,
    )

    private val TOOL_SOUNDS: Map<Int, ToolSound> = mapOf(
        // filière manuelle
        0 to ToolSound(Bank("gt_clip", 4, minGapMs = 30L), 0.80f, 0.30f),                    // coupe-ongles : « clic »
        1 to ToolSound(Bank("gt_scis", 4, minGapMs = 30L), 0.85f, 0.40f),                    // ciseaux de cuisine : « snip »
        2 to ToolSound(Bank("gt_secat", 4, minGapMs = 30L), 0.90f, 0.50f),                   // sécateur : « schlick »
        3 to ToolSound(Bank("gt_shears", 4, minGapMs = 30L), 0.95f, 0.55f),                  // cisaille à haie : « chop-chop »
        4 to ToolSound(Bank("gt_shark", 4, minGapMs = 35L), 0.95f, 0.50f),                   // requin-cisaille : mâchoire de métal
        5 to ToolSound(Bank("gt_axe", 4, minGapMs = 35L), 1.00f, 0.55f,                      // hache du titan : élan + « tchok »
            swing = Bank("gt_axe_swing", 3, priority = 0), swingVol = 0.75f),
        // Épée de feu : « torche magique », synthèse originale choisie à l'écoute — la flamme s'ALLUME quand on prend
        // l'épée en main (atelier) et au début de chaque partie ([start], sans moteur), souffle de feu à chaque élan,
        // coupe qui grésille. Un seul fichier par son : la hauteur tirée à chaque lecture (±4 à 8 %) évite la répétition.
        6 to ToolSound(Bank("gt_flame_cut", 1, minGapMs = 40L), 0.80f, 0.40f,
            start = Bank("gt_flame_ignite", 1, priority = 2), startVol = 0.80f,
            swing = Bank("gt_flame_swing", 1, priority = 1, minGapMs = 90L), swingVol = 0.70f),
        // filière électrique
        10 to ToolSound(Bank("gt_mous_cut", 3, minGapMs = 40L), 0.70f, 0.30f,                // tondeuse à moustache
            loop = "gt_mous_loop", loopVol = 0.42f, speedPitch = 0.05f, loadPitch = -0.03f),
        11 to ToolSound(Bank("gt_mini_cut", 3, minGapMs = 40L), 0.80f, 0.45f,                // mini-sécateur à pile
            loop = "gt_mini_loop", loopVol = 0.42f, speedPitch = 0.06f, loadPitch = -0.05f),
        12 to ToolSound(Bank("gt_hedge_cut", 3, minGapMs = 40L), 0.80f, 0.55f,               // taille-haie
            loop = "gt_hedge_loop", loopVol = 0.48f, speedPitch = 0.07f, loadPitch = -0.04f),
        13 to ToolSound(Bank("gt_saber_cut", 3, minGapMs = 45L), 0.85f, 0.30f,               // sabre laser de jardin
            loop = "gt_saber_loop", loopVol = 0.45f, speedPitch = 0.10f,
            start = Bank("gt_saber_on", 2, priority = 2), startVol = 0.75f,
            swing = Bank("gt_saber_swing", 4, priority = 1), swingVol = 0.65f),
        14 to ToolSound(Bank("gt_saw_cut", 3, minGapMs = 45L), 0.85f, 0.50f,                 // tronçonneuse
            loop = "gt_saw_loop", loopVol = 0.50f, speedPitch = 0.10f, loadPitch = -0.07f,
            start = Bank("gt_saw_rev", 2, priority = 2), startVol = 0.70f),
        15 to ToolSound(Bank("gt_nuke_cut", 3, minGapMs = 45L), 0.90f, 0.40f,                // tronçonneuse NUCLÉAIRE
            loop = "gt_nuke_loop", loopVol = 0.50f, speedPitch = 0.12f, loadPitch = -0.06f,
            start = Bank("gt_nuke_rev", 2, priority = 2), startVol = 0.75f),
    )

    fun forTool(id: Int): ToolSound = TOOL_SOUNDS[id] ?: TOOL_SOUNDS.getValue(0)

    /** Une pousse tranchée : le son de l'outil et, dessous, la brindille et les feuilles. */
    fun cut(t: ToolSound, gain: Float = 1f) {
        t.cut.play(t.cutVol * gain, 0.95f, 1.06f)
        LEAF.play(t.leafVol * gain, 0.9f, 1.12f)
    }

    /** Atelier : on entend l'outil qu'on vient de prendre en main. */
    fun preview(id: Int) {
        val t = forTool(id)
        // outil qui s'allume sans moteur (Épée de feu) : le prendre en main, c'est l'allumer — l'allumage seul le dit
        if (t.loop == null && t.start != null) { t.start.play(t.startVol, 0.97f, 1.03f); return }
        t.start?.play(t.startVol)
        cut(t, 0.8f)
    }

    /** Début d'une partie (Rush, Topiaire, Tranche), une fois le jardin prêt : l'outil sans moteur qui s'allume le fait ici
     *  (les outils à moteur, eux, démarrent quand le doigt se pose). */
    fun roundStart(t: ToolSound) { if (t.loop == null) t.start?.play(t.startVol, 0.96f, 1.04f) }

    /** Moteur d'un outil électrique, en boucle (prioritaire : une rafale de coupes ne doit pas l'éteindre). */
    fun startMotor(t: ToolSound): Int = t.loop?.let { Sfx.playEx(it, t.loopVol * 0.85f, 1f, 3, loop = true) } ?: 0

    /** Le moteur suit le geste : [speed] = vitesse du doigt (largeurs d'écran par seconde), [load] = lame qui mord (1 → 0). */
    fun driveMotor(t: ToolSound, stream: Int, speed: Float, load: Float) {
        val s = (speed / 3f).coerceIn(0f, 1f)
        Sfx.setStreamRate(stream, 1f + t.speedPitch * s + t.loadPitch * load)
        Sfx.setStreamVolume(stream, t.loopVol * (0.85f + 0.15f * s + 0.1f * load))
    }
}
