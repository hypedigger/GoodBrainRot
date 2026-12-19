package com.goodbrainrot.app.audio

import android.os.SystemClock
import kotlin.random.Random

/**
 * Bruitages du Jardinier Zen (synthétisés par scripts/make_garden_sfx.py).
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
    val CHOP = Bank("gz_chop", 5, minGapMs = 30L)
    val SPLAT = Bank("gz_splat", 5, minGapMs = 30L)
    val BAMBOO = Bank("gz_bamboo", 4, minGapMs = 30L)
    // cisaille (Rush, Topiaire), outil électrique, branche trop épaisse
    val SNIP = Bank("gz_snip", 4, minGapMs = 30L)
    val ZAP = Bank("gz_zap", 3, minGapMs = 40L)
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

    /** Moteur d'un outil électrique, en boucle (prioritaire : une rafale de coupes ne doit pas l'éteindre). */
    fun motor(chainsaw: Boolean, rate: Float): Int = Sfx.playEx(if (chainsaw) "gz_chainsaw" else "gz_trimmer", 0.5f, rate, 3, loop = true)
}
