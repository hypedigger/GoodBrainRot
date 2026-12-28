package com.goodbrainrot.app.ui.dragon

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Le pays sous les ailes : un relief calculé une fois (une carte fine autour du chemin, une carte large jusqu'à l'horizon), avec
// son ombre portée et ses creux ; puis ce qui y pousse et ce qui y coule. Le monde avance vers -z ; ici, t = -z.
// ===========================================================================
internal class Land(val plan: WingPlan) {
    companion object {
        /** Carte fine : une hauteur tous les 4 m. */
        const val CELL = 4f; const val NX = 384; const val NT = 1152; const val X0 = -768f; const val T0 = -320f
        /** Carte large : tous les 32 m ; ses points tombent sur ceux de la carte fine. */
        const val FAR = 32f; const val FX = 384; const val FT = 336; const val FX0 = -6144f; const val FT0 = -2048f
        const val PX0 = -8192f; const val PT0 = -8192f
        const val TILE = 64f; const val TX = 24; const val TT = 72
        /** Nombre de flottants par arbre : x, y, z, taille, lacet, sorte, teinte, penchant. */
        const val TREE = 8
        private fun direct(n: Int): ByteBuffer = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())

        /** Partage [n] lignes entre les cœurs. */
        fun rows(n: Int, f: (Int) -> Unit) {
            val c = min(6, max(2, Runtime.getRuntime().availableProcessors() - 1)); val next = java.util.concurrent.atomic.AtomicInteger(); var err: Throwable? = null
            val th = (0 until c).map { Thread({ try { while (true) { val a = next.getAndAdd(8); if (a >= n) break; for (j in a until min(n, a + 8)) f(j) } } catch (e: Throwable) { err = e } }, "wing-land-$it").apply { priority = Thread.NORM_PRIORITY - 1; start() } }
            th.forEach { it.join() }; err?.let { throw it }
        }
    }

    val h = FloatArray(NX * NT); val far = FloatArray(FX * FT)
    val hBuf: FloatBuffer; val farBuf: FloatBuffer
    /** Pente (x, z), creux, part de soleil. */
    val nBuf: ByteBuffer = direct(NX * NT * 4); val farN: ByteBuffer = direct(FX * FT * 4)
    /** Les arbres : tous les sapins, puis tous les feuillus, chaque fois rangés par carré de 64 m ; [first] : début de chaque carré, par sorte. Des carrés voisins se suivent : ils partent en un seul dessin. */
    var trees = FloatArray(0); private set
    private val halves = IntArray(TX * TT)
    /** Où commencent les arbres à feuilles du carré [id]. */
    /** Les ouvrages, les cascades, les feux. */
    val set = WingSet(); val course = Course(plan, this)
    /** Ce qui est bâti ou planté, tel qu'on le voit. */
    val solids: Solids
    /** Le tour de la grande créature, calculé une fois le relief posé. */
    val ring: Ring? by lazy { plan.foe?.let { Ring(plan, this, it, Giants.way(it.kind), it.t - Foe.REACH) } }
    // hauteurs extrêmes par carré de 128 m, puis de plus en plus grand
    private val pyr = ArrayList<FloatArray>(); private val pyrW = ArrayList<Int>()
    var loY = 0f; private set
    var hiY = 0f; private set
    /** Range dans [loY] et [hiY] les hauteurs extrêmes d'un carré aligné ; rend 1e9 hors du pays. */
    fun lowest(x: Float, t: Float, size: Float): Float {
        var l = 0; var s = 128f; while (s < size - 1f && l < pyr.size - 1) { s *= 2f; l++ }
        val i = floor((x - PX0) / s).toInt(); val j = floor((t - PT0) / s).toInt(); val w = pyrW[l]; val a = pyr[l]; if (i < 0 || j < 0 || i >= w || (j * w + i) * 2 >= a.size) return 1e9f
        loY = a[(j * w + i) * 2]; hiY = a[(j * w + i) * 2 + 1]; return loY
    }
    private fun bounds() {
        var w = 128; var n = 128; var a = FloatArray(w * n * 2); for (k in 0 until w * n) { a[k * 2] = 1e9f; a[k * 2 + 1] = -1e9f }
        for (j in 0 until n) for (i in 0 until w) { val x = PX0 + i * 128f; val t = PT0 + j * 128f; val o = (j * w + i) * 2
            if (x + 128f < FX0 || x > FX0 + FX * FAR || t + 128f < FT0 || t > FT0 + FT * FAR) continue
            for (q in 0..4) for (r in 0..4) { val y = wide(x + r * 32f, t + q * 32f); a[o] = min(a[o], y - 14f); a[o + 1] = max(a[o + 1], y + 14f) }
            if (x >= X0 && x + 128f <= X0 + NX * CELL && t >= T0 && t + 128f <= T0 + NT * CELL) for (q in 0..32) for (r in 0..32) { val y = h[min(NT - 1, ((t - T0) / CELL).toInt() + q) * NX + min(NX - 1, ((x - X0) / CELL).toInt() + r)]; a[o] = min(a[o], y - 1f); a[o + 1] = max(a[o + 1], y + 1f) } }
        pyr += a; pyrW += w
        while (w > 2) { val b = FloatArray(w * n / 2); for (j in 0 until n / 2) for (i in 0 until w / 2) { var lo = 1e9f; var hi = -1e9f; for (q in 0..1) for (r in 0..1) { val o = ((j * 2 + q) * w + i * 2 + r) * 2; lo = min(lo, a[o]); hi = max(hi, a[o + 1]) }; b[(j * (w / 2) + i) * 2] = lo; b[(j * (w / 2) + i) * 2 + 1] = hi }; w /= 2; n /= 2; a = b; pyr += a; pyrW += w }
    }
    val first = Array(2) { IntArray(TX * TT + 1) }; val tileLo = FloatArray(TX * TT); val tileHi = FloatArray(TX * TT)

    init {
        rows(NT) { j -> val t = T0 + j * CELL; for (i in 0 until NX) h[j * NX + i] = plan.ground(X0 + i * CELL, t) }
        rows(FT) { j -> val t = FT0 + j * FAR; for (i in 0 until FX) far[j * FX + i] = plan.ground(FX0 + i * FAR, t) }
        // au bord de la carte fine, le relief rejoint exactement la carte large
        for (j in 0 until NT) for (i in 0 until NX) { val e = min(min(i, NX - 1 - i), min(j, NT - 1 - j)); if (e < 8) { val o = j * NX + i; h[o] = mix(wide(X0 + i * CELL, T0 + j * CELL), h[o], e / 8f) } }
        light(); bounds()
        // à côté de la hauteur : la part de forêt, que le sol lointain reprend quand les arbres ne se dessinent plus
        val a = FloatArray(NX * NT * 2); val b = FloatArray(FX * FT * 2)
        rows(NT) { j -> val sl = FloatArray(2); for (i in 0 until NX) { val o = j * NX + i; val x = X0 + i * CELL; val t = T0 + j * CELL; a[o * 2] = h[o]; if (plan.grove.perTile > 0) { slope(x, t, sl); a[o * 2 + 1] = plan.wood(x, t, h[o], 1f / sqrt(1f + sl[0] * sl[0] + sl[1] * sl[1])) } } }
        rows(FT) { j -> for (i in 0 until FX) { val o = j * FX + i; b[o * 2] = far[o]; if (plan.grove.perTile > 0) { val gx = (far[o + (if (i < FX - 1) 1 else 0)] - far[o - (if (i > 0) 1 else 0)]) / 64f; val gt = (far[o + (if (j < FT - 1) FX else 0)] - far[o - (if (j > 0) FX else 0)]) / 64f; b[o * 2 + 1] = plan.wood(FX0 + i * FAR, FT0 + j * FAR, far[o], 1f / sqrt(1f + gx * gx + gt * gt)) } } }
        hBuf = direct(a.size * 4).asFloatBuffer(); hBuf.put(a).position(0); farBuf = direct(b.size * 4).asFloatBuffer(); farBuf.put(b).position(0)
        plant(); set.land = this; plan.furnish(this, set); clearFalls(); plan.script(course, set); solids = Solids(this)
    }

    /** Hauteur du sol, lissée. */
    fun at(x: Float, t: Float): Float {
        val u = (x - X0) / CELL; val v = (t - T0) / CELL
        if (u < 0f || v < 0f || u >= NX - 1.01f || v >= NT - 1.01f) return wide(x, t)
        val i = u.toInt(); val j = v.toInt(); val a = u - i; val b = v - j; val o = j * NX + i
        return (h[o] * (1f - a) + h[o + 1] * a) * (1f - b) + (h[o + NX] * (1f - a) + h[o + NX + 1] * a) * b
    }
    fun wide(x: Float, t: Float): Float {
        val u = ((x - FX0) / FAR).coerceIn(0f, FX - 1.01f); val v = ((t - FT0) / FAR).coerceIn(0f, FT - 1.01f); val i = u.toInt(); val j = v.toInt(); val a = u - i; val b = v - j; val o = j * FX + i
        return (far[o] * (1f - a) + far[o + 1] * a) * (1f - b) + (far[o + FX] * (1f - a) + far[o + FX + 1] * a) * b
    }
    /** Pente du sol : (dh/dx, dh/dt). */
    fun slope(x: Float, t: Float, o: FloatArray) { o[0] = (at(x + 3f, t) - at(x - 3f, t)) / 6f; o[1] = (at(x, t + 3f) - at(x, t - 3f)) / 6f }
    /** Part de soleil au sol (0 à 1). */
    fun sunny(x: Float, t: Float): Float { val i = ((x - X0) / CELL).toInt(); val j = ((t - T0) / CELL).toInt(); return if (i !in 0 until NX || j !in 0 until NT) 1f else (nBuf.get((j * NX + i) * 4 + 3).toInt() and 255) / 255f }

    private fun light() {
        val s = plan.mood.sun; val hz = sqrt(s[0] * s[0] + s[2] * s[2]).coerceAtLeast(1e-3f); val dx = s[0] / hz; val dt = -s[2] / hz; val up = s[1] / hz
        val b1 = blur(h, NX, NT, 4); val b2 = blur(h, NX, NT, 14)
        rows(NT) { j -> for (i in 0 until NX) {
            val o = j * NX + i; val y = h[o]
            val gx = (h[o + (if (i < NX - 1) 1 else 0)] - h[o - (if (i > 0) 1 else 0)]) / (2f * CELL); val gt = (h[o + (if (j < NT - 1) NX else 0)] - h[o - (if (j > 0) NX else 0)]) / (2f * CELL)
            // l'ombre des montagnes : on remonte vers le soleil
            var vis = 1f; var d = 7f; var k = 0
            while (k < 26 && vis > 0f) { val g = at(X0 + i * CELL + dx * d, T0 + j * CELL + dt * d) - (y + 1.5f + up * d); vis = min(vis, 0.5f - g / (2f + d * 0.09f)); d *= 1.21f; d += 2f; k++ }
            val ao = sat(1f - max(0f, b1[o] - y) * 0.055f - max(0f, b2[o] - y) * 0.016f)
            put(nBuf, o, gx, gt, ao, sat(vis))
        } }
        val c1 = blur(far, FX, FT, 2)
        rows(FT) { j -> for (i in 0 until FX) {
            val o = j * FX + i; val y = far[o]
            val gx = (far[o + (if (i < FX - 1) 1 else 0)] - far[o - (if (i > 0) 1 else 0)]) / (2f * FAR); val gt = (far[o + (if (j < FT - 1) FX else 0)] - far[o - (if (j > 0) FX else 0)]) / (2f * FAR)
            var vis = 1f; var d = 40f; var k = 0
            while (k < 14 && vis > 0f) { val g = wide(FX0 + i * FAR + dx * d, FT0 + j * FAR + dt * d) - (y + 6f + up * d); vis = min(vis, 0.5f - g / (10f + d * 0.10f)); d *= 1.3f; k++ }
            put(farN, o, gx, gt, sat(1f - max(0f, c1[o] - y) * 0.010f), sat(vis))
        } }
    }
    /** La pente est rangée comme une normale (x, z du monde). */
    private fun put(b: ByteBuffer, o: Int, gx: Float, gt: Float, ao: Float, vis: Float) {
        val l = 1f / sqrt(1f + gx * gx + gt * gt); val p = o * 4
        b.put(p, ((-gx * l * 0.5f + 0.5f) * 255f + 0.5f).toInt().toByte()); b.put(p + 1, ((gt * l * 0.5f + 0.5f) * 255f + 0.5f).toInt().toByte()); b.put(p + 2, (ao * 255f + 0.5f).toInt().toByte()); b.put(p + 3, (vis * 255f + 0.5f).toInt().toByte())
    }
    private fun blur(a: FloatArray, w: Int, n: Int, r: Int): FloatArray {
        val m = FloatArray(a.size); val o = FloatArray(a.size); val k = 1f / (2 * r + 1)
        rows(n) { j -> var s = 0f; val b = j * w; for (i in -r..r) s += a[b + i.coerceIn(0, w - 1)]; for (i in 0 until w) { m[b + i] = s * k; s += a[b + min(w - 1, i + r + 1)] - a[b + max(0, i - r)] } }
        rows((w + 7) / 8) { q -> for (i in q * 8 until min(w, q * 8 + 8)) { var s = 0f; for (j in -r..r) s += m[j.coerceIn(0, n - 1) * w + i]; for (j in 0 until n) { o[j * w + i] = s * k; s += m[min(n - 1, j + r + 1) * w + i] - m[max(0, j - r) * w + i] } } }
        return o
    }

    /** Fait pousser la forêt : un tirage par case, gardé si le sol s'y prête. */
    /** Pas d'arbre dans une cascade. */
    private fun clearFalls() {
        val wet = HashSet<Int>(); val f = set.falls
        fun cell(x: Float, z: Float): Int = ((x + 4000f) / 6f).toInt() * 4096 + ((z + 8000f) / 6f).toInt()
        for (i in 0 until set.nFall) for (a in -1..1) for (b in -1..1) wet += cell(f[i * 6] + a * 5f, f[i * 6 + 2] + b * 5f)
        if (wet.isNotEmpty()) for (i in 0 until trees.size / TREE) if (cell(trees[i * TREE], trees[i * TREE + 2]) in wet) trees[i * TREE + 3] = 0f
    }
    private fun plant() {
        val lists = arrayOfNulls<FloatArray>(TX * TT); val g = plan.grove
        rows(TT) { b -> val sl = FloatArray(2); for (a in 0 until TX) {
            val out = FloatArray(g.perTile * TREE); var n = 0; val id = b * TX + a; val side = kotlin.math.ceil(sqrt(g.perTile.toFloat())).toInt().coerceAtLeast(1); val c = TILE / side
            var lo = 1e9f; var hi = -1e9f
            if (g.perTile > 0) for (q in 0 until side * side) {
                if (n >= g.perTile) break
                val x = X0 + a * TILE + (q % side + 0.5f + (chance2(id, q, 1) - 0.5f) * 0.9f) * c; val t = T0 + b * TILE + (q / side + 0.5f + (chance2(id, q, 2) - 0.5f) * 0.9f) * c
                val y = at(x, t); slope(x, t, sl); val steep = 1f / sqrt(1f + sl[0] * sl[0] + sl[1] * sl[1])
                val w = plan.wood(x, t, y, steep); if (chance2(id, q, 3) >= w) continue
                val o = n * TREE; val big = chance2(id, q, 4); val s = (g.small + (g.tall - g.small) * big * big) * (0.62f + 0.38f * w)
                out[o] = x; out[o + 1] = y - 0.4f - (1f - steep) * 2.2f; out[o + 2] = -t; out[o + 3] = s; out[o + 4] = chance2(id, q, 5) * TAU_F; out[o + 5] = if (chance2(id, q, 6) < plan.leafy(x, t, y)) 1f else 0f; out[o + 6] = chance2(id, q, 7); out[o + 7] = chance2(id, q, 8)
                lo = min(lo, y); hi = max(hi, y + s * 14f); n++
            }
            tileLo[id] = lo; tileHi[id] = hi
            // (les deux sortes à la suite : un tracé pour chacune)
            val r = FloatArray(n * TREE); var w = 0; for (k in 0..1) { for (i in 0 until n) if (out[i * TREE + 5] == k.toFloat()) { System.arraycopy(out, i * TREE, r, w, TREE); w += TREE }; if (k == 0) halves[id] = w / TREE }
            lists[id] = r
        } }
        for ((i, e) in plan.groves().withIndex()) { val a = ((e[0] - X0) / TILE).toInt(); val b = ((e[2] - T0) / TILE).toInt(); if (a !in 0 until TX || b !in 0 until TT) continue; val id = b * TX + a; val l = lists[id]!!; val one = floatArrayOf(e[0], e[1], -e[2], e[3], chance(i, 41) * TAU_F, e[4], chance(i, 42), chance(i, 43)); if (e[4] < 0.5f) { lists[id] = one + l; halves[id]++ } else lists[id] = l + one; tileLo[id] = min(tileLo[id], e[1]); tileHi[id] = max(tileHi[id], e[1] + e[3] * 14f) }
        var s = 0; for (k in 0..1) { for (i in lists.indices) { first[k][i] = s; s += if (k == 0) halves[i] else lists[i]!!.size / TREE - halves[i] }; first[k][TX * TT] = s }
        trees = FloatArray(s * TREE); for (i in lists.indices) { val l = lists[i]!!; val h = halves[i] * TREE; System.arraycopy(l, 0, trees, first[0][i] * TREE, h); System.arraycopy(l, h, trees, first[1][i] * TREE, l.size - h) }
    }
}

/** Ce qui pousse : arbres par carré de 64 m au plus, tailles (1 : un arbre de 12 m environ). */
internal class Grove(val perTile: Int, val small: Float, val tall: Float)

/** Une couleur écrite comme sur une palette, rendue en lumière linéaire. */
internal fun lin(c: Int, k: Float = 1f): FloatArray = FloatArray(3) { val v = ((c shr (16 - 8 * it)) and 255) / 255f; v * v * (0.7f + 0.3f * v) * k }

/** La lumière et l'air d'un niveau. */
internal class WingMood(
    yaw: Float, pitch: Float,
    val sunC: FloatArray, val skyC: FloatArray, val gndC: FloatArray,
    val zenith: FloatArray, val horizon: FloatArray, val glow: FloatArray,
    /** Air : densité, décroissance avec la hauteur, hauteur de base, force du halo autour du soleil. */
    val air: FloatArray,
    /** Nuages du ciel : quantité, douceur ; mer de nuages : hauteur, épaisseur, quantité. */
    val clouds: FloatArray, val sea: FloatArray,
    var expo: Float, var night: Float = 0f, var aurora: Float = 0f, var stars: Float = 0f,
    /** Étalonnage : saturation, contraste, chaleur des lumières, fraîcheur des ombres. */
    val grade: FloatArray = floatArrayOf(1.08f, 1.06f, 0.03f, 0.03f)
) {
    /** Direction du soleil (ou de la lune) ; lacet 0 : droit devant. */
    val sun = floatArrayOf(sin(yaw) * cos(pitch), sin(pitch), -cos(yaw) * cos(pitch))
}

/** Les couleurs du sol. */
internal class Soil(val grass0: FloatArray, val grass1: FloatArray, val rock0: FloatArray, val rock1: FloatArray, val snow: FloatArray, val shore: FloatArray, val leaf0: FloatArray, val leaf1: FloatArray, val snowLine: Float, val snowSoft: Float, val water0: FloatArray, val water1: FloatArray, val lava: Float = 0f)

/** Un niveau : son chemin, son relief, sa lumière, ses couleurs. Le chemin est une fonction de t (le dragon avance toujours). */
internal abstract class WingPlan(val id: String, val seed: Int, val length: Float) {
    val noise = WingNoise(seed)
    abstract val mood: WingMood; abstract val soil: Soil; open val grove = Grove(0, 1f, 1f)
    /** Hauteur de l'eau (ou de la lave) ; très bas : pas d'eau. */
    open val water = -1000f
    /** Chemin : écart à gauche ou à droite, et hauteur de vol. */
    abstract fun px(t: Float): Float
    abstract fun py(t: Float): Float
    abstract fun ground(x: Float, t: Float): Float
    /** Chance qu'un arbre pousse ici (0 à 1) ; [flat] : 1 à plat, 0 à la verticale. */
    open fun wood(x: Float, t: Float, y: Float, flat: Float): Float = 0f
    /** Part des arbres à feuilles. */
    open fun leafy(x: Float, t: Float, y: Float): Float = 0.3f
    /** Pose les ouvrages, les cascades, tout ce qui n'est pas le sol. */
    open fun furnish(land: Land, set: WingSet) {}
    /** Arbres posés exprès (branches des géants, îles) : x, y, t, taille, 0 sapin ou 1 feuillu. */
    open fun groves(): List<FloatArray> = emptyList()
    /** Ce qu'il y a à allumer, à libérer, à éviter ; et où sont les questions. */
    open fun script(c: Course, set: WingSet) {}
    /** Demi-largeur et demi-hauteur du couloir où l'on vole. */
    open fun half(t: Float) = 21f
    open fun lift(t: Float) = 9f
    /** Rafale de côté (m/s). */
    open fun gust(t: Float) = 0f
    /** Le menu : tronçon survolé lentement (début, fin), angle de la caméra autour du dragon (0 : derrière, pi : devant), et son balancement. */
    open val post = floatArrayOf(200f, 640f, 2.95f, 0.30f)
    /** La grande créature de la fin, s'il y en a une ici. */
    open val foe: Foe? = null
    /** 1 tout près de la grande créature, 0 au loin : la place qu'on lui fait. */
    protected fun room(t: Float, near: Float = 110f, far: Float = 260f): Float { val f = foe ?: return 0f; return 1f - step01(near, far, abs(t - f.t)) }
    /** Distance à la créature, au sol. */
    protected fun away(x: Float, t: Float): Float { val f = foe ?: return 1e9f; val a = x - px(f.t); val b = t - f.t; return sqrt(a * a + b * b) }
    /** Dessus du perchoir. */
    open fun perchY() = py(length) - 6f
    /** Portes de lumière au lieu d'arches de pierre (rien dessous pour les porter). */
    open val airy = false
    /** Ce qui flotte dans l'air : voir [WingAir]. */
    open val drift = 0
}
