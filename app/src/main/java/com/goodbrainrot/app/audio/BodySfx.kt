package com.goodbrainrot.app.audio

import com.goodbrainrot.app.R
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

/** Les nouveaux sons du « Voyage dans le corps » : prêts, mais muets tant qu'ils n'ont pas été écoutés et acceptés. */
const val BODY_SOUNDS_NEW = false

/**
 * Le souffle suit la poitrine : [set] reçoit à chaque image un volume tiré du mouvement des poumons. L'air qui entre et l'air qui
 * sort sont deux sons ; l'un s'éteint quand le mouvement s'inverse, puis l'autre commence : jamais les deux ensemble.
 */
class BreathVoice(private val start: (inward: Boolean) -> Int, private val set: (id: Int, volume: Float) -> Unit, private val stop: (Int) -> Unit) {
    private var id = 0; private var inward = false
    /** [air] : -1 (sort au plus vite) .. 1 (entre au plus vite) ; 0 : silence. */
    fun follow(air: Float) {
        val quiet = abs(air) < 0.04f; val way = air > 0f
        if (id != 0 && (quiet || way != inward)) hush()
        if (quiet) return
        if (id == 0) { inward = way; id = start(way) }
        if (id != 0) set(id, min(1f, abs(air)))
    }
    fun hush() { if (id != 0) { set(id, 0f); stop(id) }; id = 0 }
}

/**
 * Ce qu'on entend quand on touche le corps, lieu par lieu : de vrais enregistrements libres, montés par scripts/make_body_sounds.py.
 * Plusieurs prises par geste, jamais deux fois de suite la même. Les longs (ventre, gorge, gouttes, sang, idées) n'ont qu'une voix :
 * retoucher relance un autre son au lieu de les empiler. Appelé depuis le fil de l'écran seulement.
 */
object BodySfx {
    const val PREFIX = "bd_"
    class Takes(val name: String, val count: Int) {
        private var last = -1
        fun key(n: Int) = if (n == 0) PREFIX + name else PREFIX + name + "_" + (n + 1)
        fun next(): String { var n = Random.nextInt(if (last < 0) count else count - 1); if (last >= 0 && n >= last) n++; last = n; return key(n) }
    }
    private val BITE = Takes("bite", 3); private val MUNCH = Takes("munch", 4); private val CHEW = Takes("chew", 5); private val CELL = Takes("cell", 5)
    private val GULP = Takes("gulp", 4); private val BELLY = Takes("belly", 4); private val DROPS = Takes("drops", 3); private val FLOW = Takes("flow", 3); private val IDEA = Takes("idea", 3)
    private val LUB = Takes("lub", 4); private val DUB = Takes("dub", 4); private val IN = Takes("in", 3); private val OUT = Takes("out", 3); private val GO = Takes("go", 2); private val LAND = Takes("land", 2)
    val ALL = listOf(BITE, MUNCH, CHEW, CELL, GULP, BELLY, DROPS, FLOW, IDEA, LUB, DUB, IN, OUT, GO, LAND)

    private var voice = 0
    private fun near() = 0.97f + 0.06f * Random.nextFloat()
    private fun one(t: Takes, volume: Float = 1f, rate: Float = near(), priority: Int = 1) = Sfx.playEx(t.next(), volume, rate, priority)
    private fun alone(t: Takes, volume: Float = 1f) { quiet(); voice = one(t, volume, priority = 2) }
    private fun quiet() { if (voice != 0) { Sfx.setStreamVolume(voice, 0f); Sfx.stopStream(voice) }; voice = 0 }

    /** Ce que fait la dent à la [n]-ième bouchée : la pomme entière craque, les morceaux croquent, puis ça mâche. */
    fun teeth(n: Int): Takes = if (n <= 1) BITE else if (n <= 3) MUNCH else CHEW
    fun bite(n: Int) { one(teeth(n)) }
    fun swallow() = alone(GULP)
    fun rumble() = alone(BELLY)
    fun drops() = alone(DROPS)
    fun surge() = alone(FLOW)
    fun ideas() = alone(IDEA)
    fun cell() { one(CELL) }
    /** « Lub », puis « dub » : [near] = 1 au ras du cœur, 0,62 à l'arrêt, 0 au loin. */
    private fun beat(near: Float) = minOf(1f, 0.25f + 1.05f * near)
    fun lub(near: Float) { one(LUB, beat(near), priority = 2) }
    fun dub(near: Float) { one(DUB, beat(near), priority = 2) }
    fun leave() = alone(GO)
    fun arrive() { one(LAND) }
    val breath = BreathVoice({ inward -> Sfx.playEx((if (inward) IN else OUT).next(), 0f, near(), 2) }, { id, v -> Sfx.setStreamVolume(id, v) }, { Sfx.stopStream(it) })
    /** Plus rien ne traîne : départ, sortie, appli en arrière-plan. */
    fun hush() { quiet(); breath.hush() }

    val FILES: Map<String, Int> = mapOf(
        "bd_bite" to R.raw.sfx_bd_bite, "bd_bite_2" to R.raw.sfx_bd_bite_2, "bd_bite_3" to R.raw.sfx_bd_bite_3,
        "bd_munch" to R.raw.sfx_bd_munch, "bd_munch_2" to R.raw.sfx_bd_munch_2, "bd_munch_3" to R.raw.sfx_bd_munch_3, "bd_munch_4" to R.raw.sfx_bd_munch_4,
        "bd_chew" to R.raw.sfx_bd_chew, "bd_chew_2" to R.raw.sfx_bd_chew_2, "bd_chew_3" to R.raw.sfx_bd_chew_3, "bd_chew_4" to R.raw.sfx_bd_chew_4, "bd_chew_5" to R.raw.sfx_bd_chew_5,
        "bd_gulp" to R.raw.sfx_bd_gulp, "bd_gulp_2" to R.raw.sfx_bd_gulp_2, "bd_gulp_3" to R.raw.sfx_bd_gulp_3, "bd_gulp_4" to R.raw.sfx_bd_gulp_4,
        "bd_belly" to R.raw.sfx_bd_belly, "bd_belly_2" to R.raw.sfx_bd_belly_2, "bd_belly_3" to R.raw.sfx_bd_belly_3, "bd_belly_4" to R.raw.sfx_bd_belly_4,
        "bd_drops" to R.raw.sfx_bd_drops, "bd_drops_2" to R.raw.sfx_bd_drops_2, "bd_drops_3" to R.raw.sfx_bd_drops_3,
        "bd_flow" to R.raw.sfx_bd_flow, "bd_flow_2" to R.raw.sfx_bd_flow_2, "bd_flow_3" to R.raw.sfx_bd_flow_3,
        "bd_cell" to R.raw.sfx_bd_cell, "bd_cell_2" to R.raw.sfx_bd_cell_2, "bd_cell_3" to R.raw.sfx_bd_cell_3, "bd_cell_4" to R.raw.sfx_bd_cell_4, "bd_cell_5" to R.raw.sfx_bd_cell_5,
        "bd_lub" to R.raw.sfx_bd_lub, "bd_lub_2" to R.raw.sfx_bd_lub_2, "bd_lub_3" to R.raw.sfx_bd_lub_3, "bd_lub_4" to R.raw.sfx_bd_lub_4,
        "bd_dub" to R.raw.sfx_bd_dub, "bd_dub_2" to R.raw.sfx_bd_dub_2, "bd_dub_3" to R.raw.sfx_bd_dub_3, "bd_dub_4" to R.raw.sfx_bd_dub_4,
        "bd_in" to R.raw.sfx_bd_in, "bd_in_2" to R.raw.sfx_bd_in_2, "bd_in_3" to R.raw.sfx_bd_in_3,
        "bd_out" to R.raw.sfx_bd_out, "bd_out_2" to R.raw.sfx_bd_out_2, "bd_out_3" to R.raw.sfx_bd_out_3,
        "bd_idea" to R.raw.sfx_bd_idea, "bd_idea_2" to R.raw.sfx_bd_idea_2, "bd_idea_3" to R.raw.sfx_bd_idea_3,
        "bd_go" to R.raw.sfx_bd_go, "bd_go_2" to R.raw.sfx_bd_go_2,
        "bd_land" to R.raw.sfx_bd_land, "bd_land_2" to R.raw.sfx_bd_land_2,
    )
}
