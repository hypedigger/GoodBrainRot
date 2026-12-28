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
    val auto: Boolean,
    /** Au bout de combien de mètres le dinosaure rattrape gentiment les plus petits : la partie a une fin ; 0 : jamais. */
    val goal: Float = 0f
) {
    fun speed(s: Float) = v0 + (v1 - v0) * (1f - exp(-max(0f, s) / ramp))
    /** 0 au départ, 1 à pleine difficulté. */
    fun heat(s: Float) = (1f - exp(-max(0f, s - calm) / (ramp * 1.2f)))
    fun rest(s: Float) = rest0 + (rest1 - rest0) * heat(s)
    companion object {
        val ALL = listOf(
            RunMode(0, 5.6f, 8.0f, 450f, 3.0f, 2.3f, 34f, 1e9f, 0, true, 780f),
            RunMode(1, 8.0f, 14.0f, 600f, 2.1f, 1.25f, 30f, 420f, 2, false),
            RunMode(2, 10.4f, 18.0f, 650f, 1.5f, 0.92f, 26f, 0f, 2, false)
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
    /** Un wagonnet qui vient à la rencontre, un bloc qui tombe de la voûte : ils sont à leur place quand le héros y arrive. */
    var rolls = false; var falls = false
    /** Mis en miettes. */
    val broken get() = hit >= 0f && gap == 0f
    val low get() = lanes.all { it == Bar.LOW } && gap == 0f
    val high get() = lanes.all { it == Bar.HIGH }
}
/** Ce qu'on ramasse : l'aimant attire les pépites, le casque encaisse un choc, l'or les fait compter double, le gland fait monter sur la tête du dinosaure. */
internal enum class Power(val secs: Float) { MAGNET(10f), HELMET(26f), GOLD(10f), RIDE(9f) }
internal class Gift(val at: Float, val lane: Float, val power: Power) { var got = -1f }
internal class Nugget(val at: Float, val lane: Float, val y: Float) { var got = -1f; var dx = 0f; var dy = 0f }

internal class RunCourse(val seed: Int, val mode: RunMode, private val show: Boolean = false) {
    val pieces = ArrayList<Piece>(); val ranks = ArrayList<Rank>(); val nuggets = ArrayList<Nugget>(); val gifts = ArrayList<Gift>()
    /** Jusqu'où le parcours est écrit. */
    var end = 0f; private set
    private var salt = 0; private var turnNow = 0; private var lastTurn = 1; private var nextRank = mode.calm; private var scenic = 0; private var lastKind = -1; private var nextGift = 45f; private val bag = ArrayList<Power>()
    private fun r(): Float { var h = seed * 374761393 + (salt++) * 668265263; h = (h xor (h ushr 13)) * 1274126177; h = h xor (h ushr 16); return (h and 0xFFFFF) / 1048576f }
    private fun r(a: Float, b: Float) = a + (b - a) * r()

    fun pieceAt(s: Float): Piece { var i = pieces.size - 1; while (i > 0 && pieces[i].at > s) i--; return pieces[i] }
    fun gapAt(s: Float, air: Float = 0f): Rank? { for (k in ranks) if (k.gap > 0f && s > k.at - air && s < k.end + air) return k; return null }

    /** Écrit la suite jusqu'à [to]. */
    fun grow(to: Float) { while (end < to) chapter() }
    /** Oublie ce qui est loin derrière. */
    fun forget(s: Float) { while (pieces.size > 2 && pieces[1].at < s - 60f) pieces.removeAt(0); ranks.removeAll { it.end < s - 40f }; nuggets.removeAll { it.at < s - 25f }; gifts.removeAll { it.at < s - 25f } }

    private fun add(p: Place, len: Float, bend: Float, side: Int) { pieces += Piece(p, end, len, bend, side, (r() * 1e6f).toInt()); end += len }
    /** Un chapitre : un grand lieu, une galerie, un virage. Deux virages de suite ne vont jamais du même côté : le chemin ne se recoupe pas. */
    private fun chapter() {
        val from = end; val far = (mode.speed(from) / 8f).coerceIn(1f, 1.5f); val side = if (scenic == 0) 1 else if (r() < 0.5f) 1 else -1
        when (scenic++ % 3) {
            0 -> { add(Place.LEDGE, 44f, 0.10f * side, side); add(Place.LEDGE, r(42f, 54f) * far, 0.70f * side, side) }
            1 -> { add(Place.VIADUCT, r(62f, 78f) * far, r(-0.6f, 0.6f), side) }
            else -> { add(Place.LEDGE, r(50f, 62f) * far, r(-0.35f, 0.5f) * side, side); add(Place.VIADUCT, r(36f, 46f), -0.3f * side, side) }
        }
        add(Place.GALLERY, r(14f, 19f), 0f, side)
        val t = if (turnNow != 0) -turnNow else if (r() < 0.75f) -lastTurn else lastTurn
        turnNow += t; lastTurn = t; add(Place.TURN, TURN_LEN, t * (PI / 2.0).toFloat(), side); add(Place.GALLERY, r(10f, 14f), 0f, side)
        fill(from, end)
    }

    // ------------------------------------------------------------------ obstacles et pépites
    private fun fill(from: Float, to: Float) {
        while (nextRank < to - 6f) {
            val s = nextRank; val v = mode.speed(s); val turn = pieces.firstOrNull { it.place == Place.TURN && s > it.at - v * (if (mode.id == 2) 0.9f else 1.2f) - 3f && s < it.end + v * 0.8f + 3f }
            if (turn != null) { nextRank = turn.end + v * 0.8f + 3.2f; continue }
            val k = rank(s, v); ranks += k; trail(k, v); gift(k, v); nextRank = k.end + v * mode.rest(s) * r(0.92f, 1.25f)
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
            3 -> { val l = IntArray(3); l[(r() * 3f).toInt().coerceIn(0, 2)] = Bar.FULL; Rank(s, l, 0f, sd).also { if (heat > 0.12f) { it.rolls = l[1] == Bar.FULL && sd % 5 < 3; it.falls = l[1] != Bar.FULL && sd % 5 < 2 } } }
            else -> { val l = intArrayOf(Bar.FULL, Bar.FULL, Bar.FULL); l[(r() * 3f).toInt().coerceIn(0, 2)] = if (heat > 0.5f && r() < 0.4f) Bar.LOW else Bar.FREE; Rank(s, l, 0f, sd) }
        }
    }
    /** Un pouvoir, de loin en loin, dans l'élan d'un rang ; le gland seulement là où le dinosaure a la place de courir. */
    private fun gift(k: Rank, v: Float) {
        val at = k.end + v * 0.45f; if (at < nextGift || pieceAt(at).place.let { it == Place.TURN || it == Place.GALLERY }) return
        val open = nextGift > 46f && room(at, v); if (!open && nextGift > 46f && Power.RIDE in bag && at < nextGift + 60f) return; if (bag.isEmpty() || (!open && bag.all { it == Power.RIDE })) { bag += listOf(Power.MAGNET, Power.HELMET, Power.GOLD, Power.RIDE); for (i in bag.size - 1 downTo 1) { val j = (r() * (i + 1)).toInt().coerceIn(0, i); val t = bag[i]; bag[i] = bag[j]; bag[j] = t } }
        val i = if (open && Power.RIDE in bag) bag.indexOf(Power.RIDE) else bag.indexOfFirst { it != Power.RIDE }; if (i < 0) return
        val free = (0..2).filter { k.lanes[it] != Bar.FULL }; gifts += Gift(at, free[(r() * free.size).toInt().coerceAtMost(free.size - 1)] - 1f, bag.removeAt(i)); nextGift = at + (if (mode.id == 0) r(70f, 95f) else r(85f, 120f))
    }
    /** Le dinosaure a-t-il la place de courir ici, et la caméra derrière lui ? */
    private fun room(at: Float, v: Float) = clear(at) - at > v * 5.5f && at > 16f && clear(at - 13f) == clear(at)
    /** Jusqu'où la grotte reste haute et large. */
    fun clear(s: Float): Float { var i = pieces.indexOfFirst { s < it.end }; if (i < 0) return s; while (i < pieces.size && (pieces[i].place == Place.LEDGE || pieces[i].place == Place.VIADUCT)) i++; return if (i < pieces.size) pieces[i].at else end }
    /** Les pépites montrent le geste : elles sautent, passent dessous ou contournent. */
    private fun trail(k: Rank, v: Float) {
        val free = (0..2).filter { k.lanes[it] != Bar.FULL }; val l = (if (free.size == 3) free[(r() * 3f).toInt().coerceIn(0, 2)] else free.minBy { abs(it - 1) + r() * 0.5f }) - 1f; val what = k.lanes[(l + 1f).toInt()]
        val mid = k.at + k.gap / 2f; val half = v * AIR / 2f
        if (what == Bar.LOW) for (i in -2..2) { val t = i / 2f * 0.80f; nuggets += Nugget(mid + t * half, l, 0.55f + JUMP * (1f - t * t)) }
        else for (i in -2..(if (what == Bar.HIGH) 0 else 2)) nuggets += Nugget(mid + i * 2.3f, l, if (what == Bar.HIGH && i > -1) 0.34f else 0.55f)
        if (r() < 0.5f) { val a = k.end + v * 0.9f; for (i in 0..3) nuggets += Nugget(a + i * 2.3f, if (r() < 0.02f) 0f else l, 0.55f) }
    }

    companion object { const val TURN_LEN = 13.4f
        /** Durée et hauteur d'un saut, durée d'une glissade. */
        const val AIR = 0.68f; const val JUMP = 1.35f; const val SLIDE = 0.70f
        const val LANE = 1.36f }
}
