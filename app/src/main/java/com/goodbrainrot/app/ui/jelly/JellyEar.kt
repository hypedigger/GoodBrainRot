package com.goodbrainrot.app.ui.jelly

import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Sfx
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/** Les sons propres aux Gommimaux (scripts/make_yeti_jelly_sounds.py). Faux tant qu'ils n'ont pas été écoutés et acceptés : le jeu garde les anciens. */
internal const val JELLY_SOUNDS_NEW = false

/**
 * Quel son pour quel événement, sans Android (vérifié par JellyEarTest). Les cris et les voix n'en font pas partie : [JellySound] les garde.
 * Le temps est en secondes. Une vague de gelées qui éclatent, c'est un premier « pop » franc avec sa note, puis des échos de plus en plus
 * discrets ; chaque cascade fait monter la note d'un degré dans la gamme de la musique, puis des accords s'ouvrent.
 */
internal class JellyEar(private val rnd: Random = Random.Default, private val out: (key: String, volume: Float, rate: Float, priority: Int) -> Unit) {
    private val last = HashMap<String, Int>()
    private var popped = -9f; private var wave = 0; private var combo = 0; private var landed = -9f; private var ticked = -9f; private var iced = -9f

    private fun near(by: Float = 0.03f) = 1f - by + 2f * by * rnd.nextFloat()
    /** Une prise parmi [n], jamais deux fois de suite la même. */
    private fun take(family: String, n: Int): String { var k = 1 + rnd.nextInt(n); if (k == last[family]) k = k % n + 1; last[family] = k; return "${family}_$k" }
    private fun one(family: String, n: Int, volume: Float, priority: Int = 1) = out(take(family, n), volume, near(), priority)
    /** Le degré [d] de la gamme : la note enregistrée la plus proche, à peine transposée. */
    private fun note(d: Int, volume: Float) { val half = degree(d); val k = ROOTS.indices.minByOrNull { abs(ROOTS[it] - half) }!!; out("note_${k + 1}", volume, 2f.pow((half - ROOTS[k]) / 12f), 1) }

    fun hear(e: JEvent, now: Float) {
        when (e.type) {
            JEvent.GRAB -> one("grab", 3, 1.00f)
            JEvent.SWAP -> one("swap", 3, 0.85f)
            JEvent.REFUSE -> one("refuse", 2, 1.00f)
            JEvent.BURST -> burst(max(1, e.a), now)
            JEvent.COMBO -> out("bloom_${(e.a - 1).coerceIn(1, 4)}", 0.70f, 1f, 3)
            JEvent.BORN -> out(if (e.a == JPower.STAR) "bornstar" else "born", 0.80f, 1f, 2)
            JEvent.BLAST -> when (e.a) { JPower.PUFF -> out("boom", 0.95f, near(), 3); JPower.STAR -> out("star", 0.90f, 1f, 3); else -> one("dash", 2, 0.90f, 2) }
            JEvent.ICE -> { val soft = if (now - iced < TOGETHER) 0.55f else 1f; iced = now; if (e.a == 0) one("thaw", 2, 0.85f * soft, 2) else one("ice", 3, 0.75f * soft) }
            JEvent.HONEY -> one("honey", 3, 0.70f)
            JEvent.BALLOON -> one("balloon", 3, 0.85f, 2)
            JEvent.EGG -> out("egg", 0.85f, 1f, 2)
            // le but qui se remplit monte la gamme jusqu'à la note d'avant l'accord final
            JEvent.GOAL_TICK -> if (now - ticked > 0.05f) { ticked = now; one("tick", 3, 0.80f); note(3 + (e.a * 6 / (e.b + 1)).coerceIn(0, 6), 0.26f) }
            JEvent.GOAL_DONE -> out("goal", 0.85f, 1f, 3)
            JEvent.PARTY -> out("party", 0.95f, 1f, 3)
            JEvent.SHUFFLE -> out("shuffle", 0.80f, 1f, 2)
            JEvent.POKE -> one("poke", 3, 0.75f)
            JEvent.NODE -> out("node", 0.85f, 1f, 2)
            JEvent.LOCKED -> out("locked", 0.75f, 1f, 1)
            JEvent.LAND -> if (now - landed > 0.06f) { landed = now; one("land", 5, 0.32f + 0.12f * rnd.nextFloat()) }
        }
    }

    private fun burst(c: Int, now: Float) {
        if (now - popped < 0.045f) return
        if (c != combo || now - popped > WAVE) { wave = 0; combo = c }
        popped = now
        // plus la cascade est longue, plus la gelée est petite et vive
        out(take("burst", 6), max(0.30f, 0.90f * 0.74f.pow(wave)), (0.96f + 0.025f * min(c, 8) + 0.03f * min(wave, 5)) * near(0.025f), if (wave == 0) 2 else 1)
        if (wave == 0) note(climb(c), min(0.80f, 0.56f + 0.04f * c)) else if (wave == 2) note(climb(c) + 2, 0.32f)
        wave++
    }

    companion object {
        /** Mi bémol, fa, sol, si bémol, do : la musique du jeu est en mi bémol majeur. Demi-tons des cinq notes enregistrées, au-dessus de mi bémol 4. */
        private val SCALE = intArrayOf(0, 2, 4, 7, 9); private val ROOTS = intArrayOf(0, 4, 9, 14, 19)
        fun degree(d: Int): Int { val k = d.coerceIn(0, 11); return SCALE[k % 5] + 12 * (k / 5) }
        /** Un degré par cascade, puis la note danse en haut sans rester bloquée. */
        fun climb(c: Int): Int = if (c <= 8) max(0, c - 1) else 7 - intArrayOf(1, 2, 0)[(c - 9) % 3]
        /** Au-delà de ce silence (secondes), une nouvelle vague commence. */
        const val WAVE = 0.45f; const val TOGETHER = 0.05f
    }
}

/** La sortie réelle : les échantillons « gm_ » de [Sfx]. */
internal object JellySfx {
    const val PREFIX = "gm_"
    /** Dans l'ordre où l'on en a besoin : la carte, le premier échange, puis les grands moments. */
    val KEYS: Map<String, Int> get() = linkedMapOf(
        "gm_node" to R.raw.sfx_gm_node, "gm_grab_1" to R.raw.sfx_gm_grab_1, "gm_swap_1" to R.raw.sfx_gm_swap_1, "gm_burst_1" to R.raw.sfx_gm_burst_1, "gm_burst_2" to R.raw.sfx_gm_burst_2, "gm_note_1" to R.raw.sfx_gm_note_1,
        "gm_land_1" to R.raw.sfx_gm_land_1, "gm_land_2" to R.raw.sfx_gm_land_2, "gm_land_3" to R.raw.sfx_gm_land_3, "gm_land_4" to R.raw.sfx_gm_land_4, "gm_land_5" to R.raw.sfx_gm_land_5, "gm_locked" to R.raw.sfx_gm_locked,
        "gm_grab_2" to R.raw.sfx_gm_grab_2, "gm_grab_3" to R.raw.sfx_gm_grab_3, "gm_swap_2" to R.raw.sfx_gm_swap_2, "gm_swap_3" to R.raw.sfx_gm_swap_3, "gm_refuse_1" to R.raw.sfx_gm_refuse_1, "gm_refuse_2" to R.raw.sfx_gm_refuse_2,
        "gm_burst_3" to R.raw.sfx_gm_burst_3, "gm_burst_4" to R.raw.sfx_gm_burst_4, "gm_burst_5" to R.raw.sfx_gm_burst_5, "gm_burst_6" to R.raw.sfx_gm_burst_6, "gm_note_2" to R.raw.sfx_gm_note_2, "gm_note_3" to R.raw.sfx_gm_note_3,
        "gm_tick_1" to R.raw.sfx_gm_tick_1, "gm_tick_2" to R.raw.sfx_gm_tick_2, "gm_tick_3" to R.raw.sfx_gm_tick_3, "gm_note_4" to R.raw.sfx_gm_note_4, "gm_note_5" to R.raw.sfx_gm_note_5, "gm_bloom_1" to R.raw.sfx_gm_bloom_1,
        "gm_born" to R.raw.sfx_gm_born, "gm_dash_1" to R.raw.sfx_gm_dash_1, "gm_dash_2" to R.raw.sfx_gm_dash_2, "gm_boom" to R.raw.sfx_gm_boom, "gm_poke_1" to R.raw.sfx_gm_poke_1, "gm_poke_2" to R.raw.sfx_gm_poke_2,
        "gm_poke_3" to R.raw.sfx_gm_poke_3, "gm_bloom_2" to R.raw.sfx_gm_bloom_2, "gm_bloom_3" to R.raw.sfx_gm_bloom_3, "gm_bloom_4" to R.raw.sfx_gm_bloom_4, "gm_bornstar" to R.raw.sfx_gm_bornstar, "gm_star" to R.raw.sfx_gm_star,
        "gm_ice_1" to R.raw.sfx_gm_ice_1, "gm_ice_2" to R.raw.sfx_gm_ice_2, "gm_ice_3" to R.raw.sfx_gm_ice_3, "gm_thaw_1" to R.raw.sfx_gm_thaw_1, "gm_thaw_2" to R.raw.sfx_gm_thaw_2, "gm_honey_1" to R.raw.sfx_gm_honey_1,
        "gm_honey_2" to R.raw.sfx_gm_honey_2, "gm_honey_3" to R.raw.sfx_gm_honey_3, "gm_balloon_1" to R.raw.sfx_gm_balloon_1, "gm_balloon_2" to R.raw.sfx_gm_balloon_2, "gm_balloon_3" to R.raw.sfx_gm_balloon_3, "gm_egg" to R.raw.sfx_gm_egg,
        "gm_goal" to R.raw.sfx_gm_goal, "gm_party" to R.raw.sfx_gm_party, "gm_medal_1" to R.raw.sfx_gm_medal_1, "gm_medal_2" to R.raw.sfx_gm_medal_2, "gm_medal_3" to R.raw.sfx_gm_medal_3, "gm_shuffle" to R.raw.sfx_gm_shuffle, "gm_calm" to R.raw.sfx_gm_calm
    )
    /** Ce que [Sfx] doit charger : rien tant que les nouveaux sons ne servent pas. */
    fun entries(): Array<Pair<String, Int>> = if (JELLY_SOUNDS_NEW) KEYS.toList().toTypedArray() else emptyArray()

    /** Une partie entière, musique et cris compris, tient à −16 LUFS et ne sature jamais. */
    private const val LEVEL = 0.56f
    fun play(key: String, volume: Float, rate: Float = 1f, priority: Int = 1) { Sfx.playEx(PREFIX + key, volume * LEVEL, rate, priority) }
    /** L'étoile [k] du bilan se pose. */
    fun medal(k: Int) = play("medal_${k.coerceIn(1, 3)}", 0.90f, 1f, 3)
    fun calm() = play("calm", 0.85f, 1f, 3)
}
