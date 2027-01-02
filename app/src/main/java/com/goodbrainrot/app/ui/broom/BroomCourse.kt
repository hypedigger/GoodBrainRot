package com.goodbrainrot.app.ui.broom

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

// ===========================================================================
// « Balai volant » — le parcours. Du calcul pur, vérifié par des tests : un chemin sûr est tracé d'abord, les obstacles se
// posent autour, et le balai a toujours le temps de le suivre.
//
// x : distance ; y : hauteur, de 0 (sol) à [TOP]. Cinq lieux se suivent sans coupure, puis recommencent, plus vite ; le premier
// change à chaque vol.
// ===========================================================================

/** Une façon de jouer. [beat] : secondes entre deux passages ; [gap] : demi-hauteur du passage ; [help] : le balai se redresse vers le bon chemin ;
 * [shut] : part des passages fermés en haut et en bas ; [calm] : part d'un lieu laissée à sa surprise, sans obstacle ;
 * [lives] : les cœurs du départ, un de moins à chaque choc (0 : pas de cœurs, jamais arrêté) ; [stars] : les étoiles du départ. */
internal class BroomMode(
    val id: Int, val gentle: Boolean, val v0: Float, val v1: Float, val growth: Float, val lift: Float, val fall: Float, val drag: Float,
    val gap0: Float, val gap1: Float, val beat0: Float, val beat1: Float, val seg: Float, val lanes: Int, val help: Float, val moving: Float, val stars: Int, val lives: Int, val shut: Float = 0.35f, val calm: Float = 0.22f
) {
    /** Vitesse d'avance à la distance [x] : elle monte vite au début, puis de moins en moins. */
    fun speed(x: Float) = v1 - (v1 - v0) * exp(-max(0f, x) / growth)
    fun hard(x: Float) = 1f - exp(-max(0f, x) / growth)
    fun gap(x: Float) = lerp(gap0, gap1, hard(x)); fun beat(x: Float) = lerp(beat0, beat1, hard(x))
    /** Vitesses limites en montée et en descente. */
    val up get() = lift / drag; val down get() = fall / drag

    companion object {
        /** Doux, normal, corsé. */
        val ALL = listOf(
            BroomMode(0, true, 4.0f, 4.6f, 400f, 9.5f, 6.0f, 2.6f, 2.55f, 2.35f, 3.0f, 2.8f, 101.2f, 2, 1f, 0f, 0, 0),
            BroomMode(1, false, 5.0f, 8.2f, 520f, 14f, 10.5f, 2.2f, 2.10f, 1.55f, 2.3f, 1.65f, 138f, 2, 0.25f, 0.5f, 0, 3),
            BroomMode(2, false, 8.1f, 11.4f, 480f, 21f, 17f, 2.2f, 1.42f, 1.20f, 1.06f, 0.90f, 230f, 3, 0f, 0.35f, 0, 1, 1f, 0.12f)
        )
    }
}

/** Ce qui barre la route. [low] : il vient d'en bas. [tip] : hauteur extrême de sa pointe ; il s'en éloigne de [sway] au plus. */
internal class Obst(val x: Float, val low: Boolean, val tip: Float, val sort: Int, val sway: Float, val rate: Float, val phase: Float, val seed: Int, val shape: FloatArray = Shapes.PLAIN) {
    /** Heurté par le balai géant : il s'envole. */
    var hitAt = -1f
    /** Heurté par le balai ordinaire : il se penche vers le fond, puis revient. */
    var leanAt = -1f
    fun tipAt(t: Float): Float { val k = if (sway == 0f) 0f else sway * (0.5f - 0.5f * cs(t * rate + phase)); return if (low) tip - k else tip + k }
}
/**
 * La place que tient chaque obstacle : par paires, à quelle distance de sa pointe commence une tranche, et sa demi-largeur. Relevé sur
 * les modèles, un dixième en dedans : ce qui se voit se heurte, et rien d'autre. Même ordre que les modèles de [Sets].
 */
internal object Shapes {
    val PLAIN = floatArrayOf(0f, 0.55f)
    private val PILE = floatArrayOf(0f, 0.62f); private val SPIRAL = floatArrayOf(0f, 0.18f, 0.30f, 0.55f, 0.80f, 0.80f); private val POST = floatArrayOf(0f, 0.34f); private val BARRELS = floatArrayOf(0f, 0.54f)
    private val FLASK = floatArrayOf(0f, 0.22f, 1.05f, 0.42f, 1.30f, 0.64f); private val SHROOM = floatArrayOf(0f, 0.74f, 0.25f, 0.85f, 0.80f, 0.30f); private val SPIRE = floatArrayOf(0f, 0.18f, 0.25f, 0.58f, 1.50f, 0.84f)
    private val CHANDELIER = floatArrayOf(0f, 0.74f, 0.25f, 0.90f, 0.75f, 0.52f, 1.50f, 0.20f); private val BUNDLE = floatArrayOf(0f, 0.48f, 1.0f, 0.38f); private val BELL = floatArrayOf(0f, 0.70f, 0.50f, 0.50f, 1.40f, 0.20f); private val CAGE = floatArrayOf(0f, 0.10f, 0.25f, 0.38f, 1.25f, 0.46f, 1.80f, 0.20f)
    private val PANS = floatArrayOf(0f, 0.58f, 1.80f, 0.20f); private val HERBS = floatArrayOf(0f, 0.48f, 1.50f, 0.25f); private val PIPE = floatArrayOf(0f, 0.30f); private val VINE = floatArrayOf(0f, 0.18f, 0.25f, 0.38f); private val ROOT = floatArrayOf(0f, 0.10f, 0.50f, 0.32f, 1.25f, 0.46f)
    private val ISLET = floatArrayOf(0f, 0.15f, 0.50f, 0.42f, 0.80f, 0.70f, 1.25f, 0.95f, 2.75f, 0.50f); private val LAMPIONS = floatArrayOf(0f, 0.38f)
    private val LOW = arrayOf(arrayOf(PILE, PILE, PILE), arrayOf(SPIRAL, POST, SPIRAL), arrayOf(BARRELS, FLASK, FLASK), arrayOf(SHROOM, SHROOM, SHROOM), arrayOf(SPIRE, SPIRE, SPIRE))
    private val HIGH = arrayOf(arrayOf(CHANDELIER, BUNDLE, BUNDLE), arrayOf(BELL, CAGE, CAGE), arrayOf(PANS, HERBS, PIPE), arrayOf(VINE, ROOT, VINE), arrayOf(ISLET, LAMPIONS, LAMPIONS))
    /** Lequel des trois modèles d'un lieu. */
    fun pick(seed: Int) = (rnd(seed, 7) * 2.999f).toInt()
    fun of(place: Int, low: Boolean, seed: Int) = (if (low) LOW else HIGH)[place][pick(seed)]
}
internal class Star(val x: Float, val y: Float) { var got = false; var dx = 0f; var dy = 0f }
/** Une arche de pouvoir. [best] : la meilleure du groupe, la plus petite et la plus loin du chemin ; elle bouge de [sway] au plus. */
internal class Gate(val spell: Spell, val y: Float, val r: Float, val sway: Float, val rate: Float, val best: Boolean) { fun yAt(t: Float) = y + sway * sn(t * rate) }
/** Un groupe d'arches : une seule se prend. [chosen] : laquelle, -1 aucune, -2 pas encore passé. */
internal class Arches(val x: Float, val gates: List<Gate>, val n: Int) { var chosen = -2 }

internal class BroomCourse(val seed: Int, val mode: BroomMode) {
    val obst = ArrayList<Obst>(); val stars = ArrayList<Star>(); val arches = ArrayList<Arches>()
    private val kx = ArrayList<Float>(); private val ky = ArrayList<Float>(); private var cx = 6f; private var n = 0; private var row = 0
    init { knot(-20f, 4.6f); knot(6f, 4.6f) }
    private fun knot(x: Float, y: Float) { kx += x; ky += y }
    private fun r(s: Int) = rnd(n * 7 + seed * 131 + 17, s)

    /** Le lieu (0..4) de la [n]-ième étape, puis celui de la distance [x], et la part parcourue de ce lieu. */
    fun placeOf(n: Int) = Math.floorMod(max(0, n) + seed, 5)
    fun place(x: Float) = placeOf(kotlin.math.floor(x / mode.seg).toInt())
    fun part(x: Float) = (x / mode.seg) - kotlin.math.floor(x / mode.seg)
    /** Où commence la surprise du lieu qui contient [x], et sa longueur. */
    fun surpriseAt(x: Float) = kotlin.math.floor(x / mode.seg) * mode.seg + mode.seg * 0.70f
    val surpriseLong = mode.seg * mode.calm

    /** Hauteur du chemin sûr : plate devant chaque passage, douce entre deux. */
    fun path(x: Float): Float { var i = kx.size - 1; while (i > 0 && kx[i] > x) i--; if (i >= kx.size - 1) return ky[i]; val a = kx[i] + FLAT; val b = kx[i + 1] - FLAT; return if (b <= a) lerp(ky[i], ky[i + 1], ((x - kx[i]) / (kx[i + 1] - kx[i])).coerceIn(0f, 1f)) else lerp(ky[i], ky[i + 1], step01(a, b, x)) }

    /** Trace le parcours jusqu'à [x] au moins. */
    fun grow(x: Float) { while (cx < x) next() }
    private fun next() {
        val v = mode.speed(cx); val x = cx + v * mode.beat(cx); val s0 = kotlin.math.floor(x / mode.seg) * mode.seg; val t = x - s0; n++
        // le seuil d'un lieu, les arches et la surprise : la voie est libre
        val a0 = mode.seg * 0.30f; val aN = a0 + v * (if (mode.gentle) 4.8f else 4.2f); val f0 = mode.seg * 0.70f; val f1 = f0 + surpriseLong
        if (t < GATE || t > mode.seg - GATE * 0.6f) { val e = s0 + (if (t < GATE) 0f else mode.seg) + GATE; knot(e - GATE * 0.5f, 4.6f); trail(cx, e - 1f, 5); cx = e; return }
        if (t in a0..aN) { val x1 = s0 + aN; val ax = x1 - v * 0.9f; arches += Arches(ax, gates(laid), laid++); knot(cx + v * 0.8f, 4.6f); knot(x1, 4.6f); cx = x1; return }
        if (t in f0..f1) { val x1 = s0 + f1; val k = 5; for (i in 0..k) knot(cx + v * 0.8f + (x1 - 0.8f - cx - v * 0.8f) * i / k, 4.6f + (if (i == 0 || i == k) 0f else if (i % 2 == 0) 1.1f else -1.1f)); trail(cx + v * 0.8f, x1 - 1.5f, 14); cx = x1; return }
        // le passage : sa hauteur ne s'éloigne de la précédente que de ce que le balai sait faire
        val last = ky.last(); val x0 = kx.last(); val h = mode.gap(x); val time = max(0.1f, (x - x0 - 2f * FLAT) / v); val reach = min(mode.up, mode.down) * 0.45f * max(0f, time - (if (mode.id == 2) 0.28f else 0.20f)); val lo = h + 0.75f; val hi = TOP - h - 0.75f
        var c = lo + (hi - lo) * r(1); if (abs(c - last) < 0.9f) c = if (c < 4.6f) last + 1.6f else last - 1.6f; c = c.coerceIn(last - reach, last + reach).coerceIn(lo, hi); knot(x, c)
        // un peu d'air au début, puis de plus en plus souvent un passage fermé des deux côtés
        val both = r(2) < mode.shut + 0.45f * mode.hard(x); val fromLow = if (both) true else c > 4.6f == (r(3) < 0.85f); row++
        fun add(low: Boolean, s: Int) { val sway = if (r(s) < 0.45f * mode.moving) 0.5f + 0.9f * r(s + 1) else 0f; obst += Obst(x, low, if (low) c - h else c + h, (r(s + 2) * 2f).toInt(), sway, 1.0f + 0.9f * r(s + 3), 6.28f * r(s + 4), n * 2 + (if (low) 1 else 0), Shapes.of(place(x), low, n * 2 + (if (low) 1 else 0))) }
        if (both || fromLow) add(true, 10); if (both || !fromLow) add(false, 20)
        if (mode.gentle || r(5) < 0.72f) trail(x0 + FLAT, x + 0.4f, if (mode.gentle) 5 else 4); cx = x
    }
    private var laid = 0
    /** Les arches du groupe [k] : la plus simple près du chemin, la meilleure au bout du monde, en haut ou en bas. */
    private fun gates(k: Int): List<Gate> {
        val side = if (rnd(seed * 31 + k, 91) < 0.5f) 1f else -1f
        if (mode.lanes > 2) { val t = TRIOS[Math.floorMod(k + seed, TRIOS.size)]; return listOf(Gate(t[0], 4.6f, 1.15f, 0f, 0f, false), Gate(t[1], 4.6f - side * 2.7f, 1.0f, 0f, 0f, false), Gate(t[2], 4.6f + side * 2.75f, 0.80f, 0.5f, 2.0f, true)) }
        val pair = PAIRS[Math.floorMod(k + seed, PAIRS.size)]; val easy = pair.first; val top = pair.second
        return if (mode.gentle) listOf(Gate(easy, 4.6f - side * 1.5f, 1.65f, 0f, 0f, false), Gate(top, 4.6f + side * 2.4f, 1.25f, 0f, 0f, true)) else listOf(Gate(easy, 4.6f - side * 1.5f, 1.45f, 0f, 0f, false), Gate(top, 4.6f + side * 2.65f, 1.0f, 0.4f, 1.6f, true))
    }
    private fun trail(a: Float, b: Float, k: Int) { if (b - a < 1.5f) return; val m = min(k, ((b - a) / 0.95f).toInt()); val d = if (k > 9) (b - a) / m else 0.95f; val s = if (k > 9) a else (a + b) / 2f - d * (m - 1) / 2f; for (i in 0 until m) { val x = s + i * d; stars += Star(x, path(x)) } }
    /** Oublie ce qui est loin derrière. */
    fun forget(x: Float) { obst.removeAll { it.x < x - 24f }; stars.removeAll { it.x < x - 14f }; arches.removeAll { it.x < x - 24f }; while (kx.size > 3 && kx[2] < x - 24f) { kx.removeAt(0); ky.removeAt(0) } }

    companion object { private val PAIRS = listOf(Spell.SHOWER to Spell.GHOST, Spell.BUBBLE to Spell.WAND, Spell.SHOWER to Spell.TINY, Spell.BUBBLE to Spell.GHOST, Spell.TINY to Spell.WAND)
        private val TRIOS = listOf(listOf(Spell.SHOWER, Spell.BUBBLE, Spell.GHOST), listOf(Spell.BUBBLE, Spell.TINY, Spell.WAND), listOf(Spell.SHOWER, Spell.TINY, Spell.GHOST), listOf(Spell.SHOWER, Spell.BUBBLE, Spell.WAND)); const val TOP = 9.2f; const val GATE = 13f; const val FLAT = 0.9f }
}
