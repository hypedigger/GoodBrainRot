package com.goodbrainrot.app.ui.mine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Ce qu'un bloc cache. */
internal object Hide { const val NONE = 0; const val CHEST = 1; const val FOSSIL = 2; const val BONE = 3 }
/** Les sortes de blocs : solidité (secondes de travail avec le premier outil) et points. */
internal enum class Rock(val hp: Float, val points: Int) { STONE(0.80f, 10), HARD(1.70f, 25), VEIN(1.00f, 40), ORE(1.15f, 60) }

/** Un bloc posé dans le plan : case, étage, sorte, ce qu'il cache ([what] : lequel). */
internal class Spot(val i: Int, val j: Int, val level: Int, val rock: Rock) { var hide = Hide.NONE; var what = 0 }

// ===========================================================================
// « Mine de rien » — le plan d'une galerie, tiré au sort mais toujours possible à finir : une salle d'un seul tenant, des rails d'un
// mur à l'autre où aucun bloc ne se pose, une entrée au sud, une sortie bouchée au nord. Calcul pur, sans Android.
// ===========================================================================
internal class MinePlan(val depth: Int, seed: Int, bones: IntArray = IntArray(0), fossils: IntArray = IntArray(0)) {
    companion object {
        const val C = 1.26f; const val SHAPES = 6
        /** Hauteur d'un étage de blocs. */
        const val STEP = 1.06f
    }
    val shape = if (depth == 0) 0 else 1 + Math.floorMod(depth - 1 + seed / 7, SHAPES - 1)
    val w = if (depth == 0) 10 else 11 + Math.floorMod(seed, 2); val h = if (depth == 0) 10 else 11 + Math.floorMod(seed / 3, 2)
    val open = BooleanArray(w * h); private val free = BooleanArray(w * h); private val solid = BooleanArray(w * h)
    fun x(i: Int) = (i - (w - 1) / 2f) * C; fun z(j: Int) = (j - (h - 1) / 2f) * C
    fun col(x: Float) = Math.round(x / C + (w - 1) / 2f); fun row(z: Float) = Math.round(z / C + (h - 1) / 2f)
    fun inside(i: Int, j: Int) = i in 0 until w && j in 0 until h && open[j * w + i]

    /** Case de la sortie (la première case de roche au nord de la salle) et point de départ. */
    val exitI: Int; val exitJ: Int; val startI: Int; val startJ: Int
    val startX get() = x(startI); val startZ get() = z(startJ)
    /** Les rails : un point tous les [RAIL_STEP], de l'ouest à l'est. */
    val rail: FloatArray; val railStep = 0.12f; val railLen: Float
    /** Les deux trémies, au nord des rails, contre les murs de l'ouest et de l'est. */
    val hopX = FloatArray(2); val hopZ = FloatArray(2)
    val spots = ArrayList<Spot>()

    init {
        val r = Random(seed * 31 + depth * 7919 + 5); val cx = (w - 1) / 2f; val cz = (h - 1) / 2f; val flip = r.nextBoolean(); val p0 = r.nextFloat() * 6.28f
        for (j in 1 until h - 1) for (i in 1 until w - 1) {
            var u = (i - cx) / (cx - 0.6f); val v = (j - cz) / (cz - 0.6f); if (flip) u = -u; val wob = 0.10f * sin(u * 4.1f + p0) + 0.10f * sin(v * 3.7f + p0 * 1.7f)
            fun disc(a: Float, b: Float, ra: Float, rb: Float) = ((u - a) / ra).let { it * it } + ((v - b) / rb).let { it * it } < 1f + wob
            open[j * w + i] = when (shape) {
                0 -> disc(0f, 0f, 1.12f, 1.12f)
                1 -> disc(-0.42f, 0.42f, 0.74f, 0.72f) || disc(0.42f, -0.42f, 0.74f, 0.72f)                 // deux salles
                2 -> disc(0f, 0f, 1.15f, 1.15f) && !disc(-1.05f, -0.70f, 0.62f, 0.60f)                     // un coude
                3 -> abs(u) < 0.46f + wob * 0.5f || abs(v) < 0.48f + wob * 0.5f                             // une croix
                4 -> abs(u - 0.38f * sin(v * 3.0f)) < 0.66f + wob * 0.4f                                    // un serpent
                else -> disc(0f, -0.35f, 1.15f, 0.72f) || disc(0f, 0.45f, 0.62f, 0.70f)                    // un champignon
            }
        }
        // les rails traversent la salle, un peu en travers ; leurs cases restent libres
        val ja = cz + (0.10f + 0.16f * r.nextFloat()) * h * 0.5f; val jb = cz - (0.08f + 0.16f * r.nextFloat()) * h * 0.5f; val bend = (r.nextFloat() - 0.5f) * 0.9f; val sw = if (r.nextBoolean()) 1f else -1f
        fun railJ(i: Float): Float { val t = i / (w - 1f); val s = t * t * (3f - 2f * t); return cz + (ja + (jb - ja) * s - cz) * sw + bend * sin(t * 3.14f) }
        // (d'un bout à l'autre de ce qui est ouvert le long de leur trajet)
        var a = w; var b = -1; for (i in 1 until w - 1) if (open[Math.round(railJ(i.toFloat())).coerceIn(1, h - 2) * w + i]) { a = min(a, i); b = max(b, i) }
        if (b - a < 5) { a = 1; b = w - 2 }
        for (i in a..b) { val e = railJ(i.toFloat()); for (j in 1 until h - 1) if (abs(j - e) < 0.98f) { open[j * w + i] = true; free[j * w + i] = abs(j - e) < 0.80f } }
        val pts = ArrayList<Float>(); var lx = 0f; var lz = 0f; var acc = 0f; val n = 800; val fa = a - 0.34f; val fb = b + 0.34f; var len = 0f
        for (k in 0..n) { val i = fa + (fb - fa) * k / n; val px = (i - cx) * C; val pz = (railJ(i.coerceIn(a - 0.3f, b + 0.3f)) - cz) * C; if (k == 0) { pts.add(px); pts.add(pz) } else { val d = sqrt((px - lx) * (px - lx) + (pz - lz) * (pz - lz)); acc += d; if (acc >= railStep) { acc -= railStep; pts.add(px); pts.add(pz); len += railStep } }; lx = px; lz = pz }
        rail = pts.toFloatArray(); railLen = len
        val p = FloatArray(4); for (e in 0..1) { railAt(if (e == 0) 0.62f else railLen - 0.62f, p); hopX[e] = p[0] + p[3] * 1.14f; hopZ[e] = p[1] - p[2] * 1.14f; for (j in 1 until h - 1) for (i in 1 until w - 1) if (open[j * w + i] && sqrt((x(i) - hopX[e]) * (x(i) - hopX[e]) + (z(j) - hopZ[e]) * (z(j) - hopZ[e])) < 1.30f) free[j * w + i] = true }
        // départ au sud, au plus près du milieu ; sortie au nord
        var sj = h - 2; var si = -1; while (si < 0 && sj > 0) { si = (1 until w - 1).filter { open[sj * w + it] }.minByOrNull { abs(it - cx) + 0.01f * it } ?: -1; if (si < 0) sj-- }
        startI = si; startJ = sj
        connect()
        // ce que les trémies couperaient du reste redevient de la roche : on peut aller partout
        for (e in 0..1) for (j in 0 until h) for (i in 0 until w) if (sqrt((x(i) - hopX[e]) * (x(i) - hopX[e]) + (z(j) - hopZ[e]) * (z(j) - hopZ[e])) < 1.02f && !(i == startI && j == startJ)) solid[j * w + i] = true
        val ok = reach(startI, startJ, true); for (k in open.indices) if (open[k] && !ok[k] && !solid[k]) { open[k] = false; free[k] = false }
        var ej = 1; var ei = -1; while (ei < 0) { ei = (1 until w - 1).filter { ok[ej * w + it] }.minByOrNull { abs(it - cx) + 0.01f * it } ?: -1; if (ei < 0) ej++ }
        exitI = ei; exitJ = ej - 1
        for (j in startJ - 1..startJ) for (i in startI - 1..startI + 1) if (inside(i, j)) free[j * w + i] = true
        // les blocs
        for (j in 0 until h) for (i in 0 until w) {
            if (!open[j * w + i] || free[j * w + i] || solid[j * w + i]) continue
            if (r.nextFloat() < 0.07f) continue
            val north = 1f - j / (h - 1f); val tall = r.nextFloat() < 0.10f + 0.42f * north && !(i == exitI && j == exitJ + 1)
            for (l in 0..(if (tall) 1 else 0)) { val q = r.nextFloat(); val hard = min(0.30f, 0.05f + 0.05f * depth); spots.add(Spot(i, j, l, if (q < hard) Rock.HARD else if (q < hard + 0.17f) Rock.VEIN else if (q < hard + 0.25f) Rock.ORE else Rock.STONE)) }
        }
        // les trésors : jamais dans les tout premiers blocs, jamais deux au même endroit
        val far = spots.filter { abs(it.i - startI) + abs(it.j - startJ) > 2 }.ifEmpty { spots }.shuffled(r).toMutableList()
        fun hide(k: Int, what: Int) { val s = far.removeFirstOrNull() ?: return; s.hide = k; s.what = what }
        for (o in bones) hide(Hide.BONE, o); for (o in fossils) hide(Hide.FOSSIL, o); for (k in 0 until if (depth == 0) 1 else 2) hide(Hide.CHEST, k)
    }

    /** Relie au départ tout ce qui serait resté à part : la salle est d'un seul tenant. */
    private fun connect() {
        while (true) {
            val seen = reach(startI, startJ); var best = -1; var bd = 99
            for (k in open.indices) if (open[k] && !seen[k]) for (q in open.indices) if (seen[q]) { val d = abs(k % w - q % w) + abs(k / w - q / w); if (d < bd) { bd = d; best = k * open.size + q } }
            if (best < 0) return
            var i = best / open.size % w; var j = best / open.size / w; val i1 = best % open.size % w; val j1 = best % open.size / w
            while (i != i1 || j != j1) { open[j * w + i] = true; if (i != i1) i += if (i1 > i) 1 else -1 else j += if (j1 > j) 1 else -1 }
        }
    }
    /** Une case où le mineur peut se tenir (ouverte, et pas sous une trémie). */
    fun walkable(i: Int, j: Int) = inside(i, j) && !solid[j * w + i]
    fun reach(i0: Int, j0: Int, walk: Boolean = false): BooleanArray {
        val seen = BooleanArray(w * h); val q = ArrayDeque<Int>(); seen[j0 * w + i0] = true; q.add(j0 * w + i0)
        while (q.isNotEmpty()) { val k = q.removeFirst(); val i = k % w; val j = k / w; for (d in 0..3) { val a = i + (if (d == 0) 1 else if (d == 1) -1 else 0); val b = j + (if (d == 2) 1 else if (d == 3) -1 else 0); if (inside(a, b) && !seen[b * w + a] && !(walk && solid[b * w + a])) { seen[b * w + a] = true; q.add(b * w + a) } } }
        return seen
    }
    fun isRail(i: Int, j: Int) = free[j * w + i]

    /** Point des rails à la distance [s] de leur début : x, z et direction. */
    fun railAt(s: Float, o: FloatArray) {
        val u = (s / railStep).coerceIn(0f, rail.size / 2 - 2.001f); val i = u.toInt(); val f = u - i; val x0 = rail[2 * i]; val z0 = rail[2 * i + 1]; val x1 = rail[2 * i + 2]; val z1 = rail[2 * i + 3]
        o[0] = x0 + (x1 - x0) * f; o[1] = z0 + (z1 - z0) * f; val a = max(0, i - 4); val b = min(rail.size / 2 - 1, i + 5); val dx = rail[2 * b] - rail[2 * a]; val dz = rail[2 * b + 1] - rail[2 * a + 1]; val l = 1f / sqrt(dx * dx + dz * dz); o[2] = dx * l; o[3] = dz * l
    }
}
