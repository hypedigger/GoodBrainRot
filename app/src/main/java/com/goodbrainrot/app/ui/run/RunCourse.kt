package com.goodbrainrot.app.ui.run

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

// ===========================================================================
// La course — le parcours, tiré d'un numéro : des lieux qui s'enchaînent, des virages, et ce qui barre la route. Du calcul pur,
// sans image. Règle d'or : à chaque rang il y a un passage, et le temps de le voir puis de faire le geste.
// ===========================================================================

/** L'allure d'une partie. Les distances sont en mètres, les durées en secondes. */
internal class RunMode(
    val id: Int, val v0: Float, val v1: Float,
    /** Mètres pour prendre les deux tiers de l'élan. */
    val ramp: Float,
    /** Temps entre deux rangs, au départ et à pleine vitesse. */
    val rest0: Float, val rest1: Float,
    /** Premier rang. */
    val calm: Float,
    /** Virages pris tout seuls jusque-là. */
    val autoTurn: Float,
    /** Chocs rapprochés avant d'être attrapé ; 0 : jamais attrapé. */
    val lives: Int,
    /** Sauts et glissades se font tout seuls. */
    val auto: Boolean
) {
    fun speed(s: Float) = v0 + (v1 - v0) * (1f - exp(-max(0f, s) / ramp))
    /** 0 au départ, 1 à pleine difficulté. */
    fun heat(s: Float) = (1f - exp(-max(0f, s - calm) / (ramp * 1.2f)))
    fun rest(s: Float) = rest0 + (rest1 - rest0) * heat(s)
    companion object {
        val ALL = listOf(
            RunMode(0, 4.6f, 6.6f, 500f, 3.2f, 2.5f, 34f, 1e9f, 0, true),
            RunMode(1, 6.4f, 11.5f, 700f, 2.3f, 1.35f, 30f, 420f, 2, false),
            RunMode(2, 8.6f, 15.5f, 750f, 1.6f, 0.95f, 26f, 0f, 2, false)
        )
    }
}

/** Un lieu : corniche au bord du lac, viaduc, galerie étayée, virage serré. */
internal enum class Place { LEDGE, VIADUCT, GALLERY, TURN }
/** Un bout de chemin. [bend] : de combien il tourne en tout (radians, positif à droite) ; [side] : de quel côté est le lac. */
internal class Piece(val place: Place, val at: Float, val len: Float, val bend: Float, val side: Int, val seed: Int) {
    val end get() = at + len
    /** Virage pris : 0 pas encore, 1 du bon geste, 2 tout seul, -1 manqué. */
    var taken = 0
}

/** Ce qui barre une voie : à sauter, à passer dessous, à contourner. */
internal object Bar { const val FREE = 0; const val LOW = 1; const val HIGH = 2; const val FULL = 3 }
/** Un rang d'obstacles. [lanes] : gauche, milieu, droite. [gap] : longueur du trou, s'il s'agit d'un trou. */
internal class Rank(val at: Float, val lanes: IntArray, val gap: Float, val seed: Int) {
    val end get() = at + gap
    var passed = false; var hit = -1f
    val low get() = lanes.all { it == Bar.LOW } && gap == 0f
    val high get() = lanes.all { it == Bar.HIGH }
}
internal class Nugget(val at: Float, val lane: Float, val y: Float) { var got = -1f; var dx = 0f; var dy = 0f }

internal class RunCourse(val seed: Int, val mode: RunMode, private val show: Boolean = false) {
    val pieces = ArrayList<Piece>(); val ranks = ArrayList<Rank>(); val nuggets = ArrayList<Nugget>()
    /** Jusqu'où le parcours est écrit. */
    var end = 0f; private set
    private var salt = 0; private var turnNow = 0; private var lastTurn = 1; private var nextRank = mode.calm; private var scenic = 0; private var lastKind = -1
    private fun r(): Float { var h = seed * 374761393 + (salt++) * 668265263; h = (h xor (h ushr 13)) * 1274126177; h = h xor (h ushr 16); return (h and 0xFFFFF) / 1048576f }
    private fun r(a: Float, b: Float) = a + (b - a) * r()

    fun pieceAt(s: Float): Piece { var i = pieces.size - 1; while (i > 0 && pieces[i].at > s) i--; return pieces[i] }
    fun gapAt(s: Float, air: Float = 0f): Rank? { for (k in ranks) if (k.gap > 0f && s > k.at - air && s < k.end + air) return k; return null }

    /** Écrit la suite jusqu'à [to]. */
    fun grow(to: Float) { while (end < to) chapter() }
    /** Oublie ce qui est loin derrière. */
    fun forget(s: Float) { while (pieces.size > 2 && pieces[1].at < s - 60f) pieces.removeAt(0); ranks.removeAll { it.end < s - 40f }; nuggets.removeAll { it.at < s - 25f } }

    private fun add(p: Place, len: Float, bend: Float, side: Int) { pieces += Piece(p, end, len, bend, side, (r() * 1e6f).toInt()); end += len }
    /** Un chapitre : un grand lieu, une galerie, un virage. Deux virages de suite ne vont jamais du même côté : le chemin ne se recoupe pas. */
    private fun chapter() {
        val from = end; val side = if (scenic == 0) 1 else if (r() < 0.5f) 1 else -1
        when (scenic++ % 3) {
            0 -> { add(Place.LEDGE, 34f, 0.10f * side, side); add(Place.LEDGE, r(30f, 40f), 0.62f * side, side) }
            1 -> { add(Place.VIADUCT, r(44f, 60f), r(-0.5f, 0.5f), side) }
            else -> { add(Place.LEDGE, r(36f, 50f), r(-0.35f, 0.5f) * side, side); add(Place.VIADUCT, r(24f, 34f), -0.3f * side, side) }
        }
        add(Place.GALLERY, r(16f, 24f), 0f, side)
        val t = if (turnNow != 0) -turnNow else if (r() < 0.75f) -lastTurn else lastTurn
        turnNow += t; lastTurn = t; add(Place.TURN, TURN_LEN, t * (PI / 2.0).toFloat(), side); add(Place.GALLERY, r(12f, 18f), 0f, side)
        fill(from, end)
    }

    // ------------------------------------------------------------------ obstacles et pépites
    private fun fill(from: Float, to: Float) {
        while (nextRank < to - 6f) {
            val s = nextRank; val v = mode.speed(s); val turn = pieces.firstOrNull { it.place == Place.TURN && s > it.at - v * (if (mode.id == 2) 0.9f else 1.2f) - 3f && s < it.end + v * 0.8f + 3f }
            if (turn != null) { nextRank = turn.end + v * 0.8f + 3.2f; continue }
            val k = rank(s, v); ranks += k; trail(k, v); nextRank = k.end + v * mode.rest(s) * r(0.92f, 1.25f)
        }
    }
    private fun rank(s: Float, v: Float): Rank {
        val heat = mode.heat(s); val sd = (r() * 1e6f).toInt(); val dry = pieceAt(s).place
        // jamais deux fois de suite la même chose ; les premiers rangs montrent un geste à la fois
        var k: Int; do { val q = r(); k = if (q < 0.27f) 0 else if (q < 0.54f) 1 else if (q < 0.76f) 2 else if (q < 0.90f) 3 else 4 } while (k == lastKind || (k == 4 && heat < 0.15f) || (k == 2 && s < mode.calm + 20f)); if (ranks.isEmpty()) k = if (show) 1 else 0; lastKind = k
        return when (k) {
            0 -> Rank(s, intArrayOf(Bar.LOW, Bar.LOW, Bar.LOW), 0f, sd)
            1 -> Rank(s, intArrayOf(Bar.HIGH, Bar.HIGH, Bar.HIGH), 0f, sd)
            2 -> Rank(s, intArrayOf(Bar.LOW, Bar.LOW, Bar.LOW), min(v * 0.30f, 1.4f + 2.0f * heat + (if (dry == Place.VIADUCT) 0.4f else 0f)), sd)
            3 -> { val l = IntArray(3); l[(r() * 3f).toInt().coerceIn(0, 2)] = Bar.FULL; Rank(s, l, 0f, sd) }
            else -> { val l = intArrayOf(Bar.FULL, Bar.FULL, Bar.FULL); l[(r() * 3f).toInt().coerceIn(0, 2)] = if (heat > 0.5f && r() < 0.4f) Bar.LOW else Bar.FREE; Rank(s, l, 0f, sd) }
        }
    }
    /** Les pépites montrent le geste : elles sautent, passent dessous ou contournent. */
    private fun trail(k: Rank, v: Float) {
        val free = (0..2).filter { k.lanes[it] != Bar.FULL }; val l = (if (free.size == 3) free[(r() * 3f).toInt().coerceIn(0, 2)] else free.minBy { abs(it - 1) + r() * 0.5f }) - 1f; val what = k.lanes[(l + 1f).toInt()]
        val mid = k.at + k.gap / 2f; val half = v * AIR / 2f
        if (what == Bar.LOW) for (i in -3..3) { val t = i / 3f * 0.82f; nuggets += Nugget(mid + t * half, l, 0.55f + JUMP * (1f - t * t)) }
        else for (i in -4..(if (what == Bar.HIGH) 0 else 3)) nuggets += Nugget(mid + i * 1.35f, l, if (what == Bar.HIGH && i > -2) 0.34f else 0.55f)
        if (r() < 0.5f) { val a = k.end + v * 0.9f; for (i in 0..4) nuggets += Nugget(a + i * 1.4f, if (r() < 0.02f) 0f else l, 0.55f) }
    }

    companion object { const val TURN_LEN = 13.4f
        /** Durée et hauteur d'un saut, durée d'une glissade. */
        const val AIR = 0.68f; const val JUMP = 1.35f; const val SLIDE = 0.70f
        const val LANE = 1.36f }
}
