package com.goodbrainrot.app.ui.marble

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// « La machine à billes » — les pièces.
//
// Le jeu se passe sur un grand panneau de bois accroché au mur : x va vers la droite, y vers le haut, z vers l'enfant. Les
// billes courent dans le plan z = 0 ; seuls le virage, la spirale, le looping, l'entonnoir et la vis en sortent. Chaque pièce
// est décrite dans son repère : le raccord d'entrée est en (0, 0) et la bille y arrive vers la droite. Partout, un raccord
// descend d'un quart : deux pièces mises bout à bout ne font jamais de marche. Les positions sont des huitièmes d'unité.
// Aucun calcul d'ici ne dépend de l'appareil : la même machine donne toujours la même course.
// ===========================================================================

/** Rayon d'une bille. */
internal const val BR = 0.24f
/** Pente commune de tous les raccords. */
internal const val SLOPE = 0.25f
/** Distance du panneau derrière les rails. */
internal const val WALL_Z = -1.45f
internal const val PIF = 3.14159265f
internal fun sn(a: Float) = StrictMath.sin(a.toDouble()).toFloat()
internal fun cs(a: Float) = StrictMath.cos(a.toDouble()).toFloat()
internal fun at2(y: Float, x: Float) = StrictMath.atan2(y.toDouble(), x.toDouble()).toFloat()
internal fun ez(t: Float): Float { val c = t.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }
internal fun mixf(a: Float, b: Float, t: Float) = a + (b - a) * t

internal enum class Part(val code: Char, val group: Int, val stage: Int) {
    START('s', 0, 0), RAIL('r', 0, 0), LONG('l', 0, 0), RAMP('d', 0, 0), TURN('u', 0, 0), JUMP('j', 0, 1), LOOP('o', 1, 1), SPIRAL('z', 1, 0), TUBE('t', 1, 0), FUNNEL('v', 1, 0),
    SPLIT('y', 1, 2), LIFT('h', 1, 1), SEESAW('w', 2, 1), MILL('m', 2, 0), TRAMP('p', 2, 0), PEG('q', 2, 1), DOMINO('n', 2, 1), GATE('g', 2, 2), BELL('b', 3, 0), BAR('x', 3, 1), CHIMES('c', 3, 0), BUCKET('k', 0, 0);

    /** Ce qu'on règle avec le second bouton : le nombre de billes, la note, la hauteur. */
    val dials: Int get() = when (this) { START -> 3; BELL, BAR -> 8; LIFT -> 3; CHIMES -> 3; else -> 1 }
    /** Sens possibles : vers la droite, vers la gauche ; le trampoline a aussi une position à plat. */
    val turns: Int get() = when (this) { FUNNEL, SPLIT, MILL, PEG, BELL, BUCKET -> 1; TRAMP -> 3; else -> 2 }
    val rail: Boolean get() = this == RAIL || this == LONG || this == RAMP || this == JUMP || this == DOMINO || this == GATE || this == CHIMES || this == START

    companion object { private val by = entries.associateBy { it.code }; fun of(c: Char) = by[c] }
}

/** Matières, pour les sons et les rebonds. */
internal enum class Stuff(val bounce: Float) { WOOD(0.32f), METAL(0.72f), GLASS(0.34f), RUBBER(0.80f), TABLE(0.30f) }

/** Un raccord : [dir] = +1 vers la droite, -1 vers la gauche, 0 vers le bas ; [out] : la bille en sort. */
internal class Port(val x: Float, val y: Float, val dir: Int, val out: Boolean)

/** Une suite de segments contre lesquels une bille roule ou rebondit (repère de la pièce). */
internal class Chain(val xs: FloatArray, val ys: FloatArray, val stuff: Stuff, val note: Int = -1)

/** Un chemin dans l'espace : la surface où la bille s'appuie, son dessus, et le trajet du centre de la bille, régulièrement échantillonné. */
internal class Rail3(raw: List<FloatArray>) {
    val n: Int; val p: FloatArray; val up: FloatArray; val c: FloatArray; val t: FloatArray; val step: Float; val length: Float
    init {
        val m = raw.size; val acc = FloatArray(m)
        // le dessus est toujours d'équerre avec la marche : deux rails bout à bout se touchent sur toute leur tranche
        for (i in 0 until m) { val a = raw[max(0, i - 1)]; val b = raw[min(m - 1, i + 1)]; val c0 = raw[i]; val dx = b[0] - a[0]; val dy = b[1] - a[1]; val dz = b[2] - a[2]; val l = max(1e-6f, sqrt(dx * dx + dy * dy + dz * dz)); val d = (c0[3] * dx + c0[4] * dy + c0[5] * dz) / l; val u = sqrt(c0[3] * c0[3] + c0[4] * c0[4] + c0[5] * c0[5]); if (abs(d) < 0.7f * u) { c0[3] -= d * dx / l; c0[4] -= d * dy / l; c0[5] -= d * dz / l } }
        // aux raccords, la tranche a toujours la même inclinaison
        for (e in 0..1) { val a = raw[if (e == 0) 0 else m - 2]; val b = raw[if (e == 0) 1 else m - 1]; val c0 = raw[if (e == 0) 0 else m - 1]; val dx = b[0] - a[0]; val k = if (abs(dx) < 1e-6f) 9f else (b[1] - a[1]) / abs(dx); if (k < -0.17f && k > -0.34f && abs(b[2] - a[2]) < 0.1f * abs(dx)) { c0[3] = if (dx > 0f) 0.24254f else -0.24254f; c0[4] = 0.97014f; c0[5] = 0f } }
        val q = Array(m) { i -> val a = raw[i]; val l = sqrt(a[3] * a[3] + a[4] * a[4] + a[5] * a[5]); floatArrayOf(a[0] + a[3] / l * BR, a[1] + a[4] / l * BR, a[2] + a[5] / l * BR) }
        for (i in 1 until m) acc[i] = acc[i - 1] + dist(q[i], q[i - 1]); length = acc[m - 1]
        n = max(2, (length / 0.06f).toInt() + 1); step = length / (n - 1); p = FloatArray(n * 3); up = FloatArray(n * 3); c = FloatArray(n * 3); t = FloatArray(n * 3); var j = 0
        for (i in 0 until n) {
            val s = min(i * step, length); while (j < m - 2 && acc[j + 1] < s) j++; val f = ((s - acc[j]) / max(1e-6f, acc[j + 1] - acc[j])).coerceIn(0f, 1f)
            var ux = mixf(raw[j][3], raw[j + 1][3], f); var uy = mixf(raw[j][4], raw[j + 1][4], f); var uz = mixf(raw[j][5], raw[j + 1][5], f); val l = sqrt(ux * ux + uy * uy + uz * uz); ux /= l; uy /= l; uz /= l
            for (k in 0..2) { p[i * 3 + k] = mixf(raw[j][k], raw[j + 1][k], f); c[i * 3 + k] = mixf(q[j][k], q[j + 1][k], f) }; up[i * 3] = ux; up[i * 3 + 1] = uy; up[i * 3 + 2] = uz
        }
        for (i in 0 until n) { val a = max(0, i - 1); val b = min(n - 1, i + 1); var l = 0f; for (k in 0..2) { t[i * 3 + k] = c[b * 3 + k] - c[a * 3 + k]; l += t[i * 3 + k] * t[i * 3 + k] }; l = sqrt(l); for (k in 0..2) t[i * 3 + k] /= l }
    }
    /** Valeur d'un tableau du chemin à la distance [s]. */
    fun at(a: FloatArray, s: Float, k: Int): Float { val f = (s / step).coerceIn(0f, n - 1f); val i = min(n - 2, f.toInt()); return mixf(a[i * 3 + k], a[i * 3 + 3 + k], f - i) }
    private fun dist(a: FloatArray, b: FloatArray): Float { val x = a[0] - b[0]; val y = a[1] - b[1]; val z = a[2] - b[2]; return sqrt(x * x + y * y + z * z) }
}

/** Ce qu'une sorte de pièce sait d'elle-même, avant qu'on la pose. */
internal class Blueprint(
    val part: Part, val dial: Int, val ports: List<Port>, val chains: List<Chain> = emptyList(), val guides: List<Rail3> = emptyList(),
    /** Place occupée : (x, y, rayon) à la suite. */
    val body: FloatArray,
    /** Surface suivie par le dessin du rail (pièces posées dans le plan). */
    val line: Rail3? = null,
    /** Looping : début et fin du cercle le long du guide, centre et rayon du trajet. */
    val ring: FloatArray? = null,
    /** Vis : partie du guide où la bille est montée. */
    val climb: FloatArray? = null
) {
    val x0: Float; val x1: Float; val y0: Float; val y1: Float
    init {
        var a = 9e9f; var b = -9e9f; var c = 9e9f; var d = -9e9f
        for (i in body.indices step 3) { a = min(a, body[i] - body[i + 2]); b = max(b, body[i] + body[i + 2]); c = min(c, body[i + 1] - body[i + 2]); d = max(d, body[i + 1] + body[i + 2]) }
        x0 = a; x1 = b; y0 = c; y1 = d
    }
}

internal object Blueprints {
    const val LOOP_R = 1.0f; const val TWIST = 0.85f; const val FUNNEL_R = 1.2f; const val SAW = 1.5f; const val MILL_R = 0.80f; const val BUCKET_W = 0.8f; const val BUCKET_H = 1.3f
    const val DOMINOS = 9; const val DOM_GAP = 0.42f; const val DOM_H = 0.85f; const val DOM_T = 0.11f; const val DOM_X = 0.32f
    val LIFTS = intArrayOf(4, 7, 10); val COUNTS = intArrayOf(1, 3, 5)
    private val made = HashMap<Int, Blueprint>()
    @Synchronized fun of(p: Part, dial: Int = 0): Blueprint { if (p == Part.CHIMES && dial >= TUNE) return made.getOrPut(dial * 32 + 31) { make(p, dial) }; val d = if (p == Part.LIFT || p == Part.CHIMES || p == Part.BAR || p == Part.START) dial.coerceIn(0, p.dials - 1) else 0; return made.getOrPut(p.ordinal * 16 + d) { make(p, d) } }

    /** y d'une courbe qui part de (0, y0) avec la pente [s0] et arrive en (w, y1) avec la pente [s1]. */
    private fun herm(x: Float, w: Float, y0: Float, s0: Float, y1: Float, s1: Float): Float { val t = x / w; val t2 = t * t; val t3 = t2 * t; return (2 * t3 - 3 * t2 + 1) * y0 + (t3 - 2 * t2 + t) * s0 * w + (-2 * t3 + 3 * t2) * y1 + (t3 - t2) * s1 * w }
    /** Chemin du plan : le dessus est la perpendiculaire à gauche de la marche. */
    private fun flat(xy: List<Pair<Float, Float>>): Rail3 {
        val m = xy.size
        return Rail3(List(m) { i -> val a = xy[max(0, i - 1)]; val b = xy[min(m - 1, i + 1)]; val dx = b.first - a.first; val dy = b.second - a.second; val l = hypot(dx, dy); floatArrayOf(xy[i].first, xy[i].second, 0f, -dy / l, dx / l, 0f) })
    }
    private fun curve(n: Int, w: Float, f: (Float) -> Float) = List(n + 1) { val x = w * it / n; x to f(x) }
    private fun chain(r: Rail3, stuff: Stuff, every: Int = 1): Chain { val k = (0 until r.n step every).toMutableList(); if (k.last() != r.n - 1) k += r.n - 1; return Chain(FloatArray(k.size) { r.p[k[it] * 3] }, FloatArray(k.size) { r.p[k[it] * 3 + 1] }, stuff) }
    private fun line(vararg a: Float, stuff: Stuff = Stuff.WOOD, note: Int = -1) = Chain(FloatArray(a.size / 2) { a[it * 2] }, FloatArray(a.size / 2) { a[it * 2 + 1] }, stuff, note)
    /** Place prise par un rail : le passage de la bille, sauf tout près des raccords. */
    private fun lane(r: Rail3, ports: List<Port>, more: FloatArray = FloatArray(0)): FloatArray {
        val o = ArrayList<Float>(); var i = 0
        while (i < r.n) { val x = r.p[i * 3] + r.up[i * 3] * BR; val y = r.p[i * 3 + 1] + r.up[i * 3 + 1] * BR; if (ports.none { hypot(x - it.x, y - it.y - BR) < 0.42f }) { o += x; o += y; o += 0.31f }; i += 3 }
        for (v in more) o += v; return o.toFloatArray()
    }
    /** Un rectangle plein de points. */
    private fun box(x0: Float, y0: Float, x1: Float, y1: Float): FloatArray {
        val r = 0.3f; val o = ArrayList<Float>(); val nx = max(1, ((x1 - x0 - 2 * r) / 0.35f).toInt() + 1); val ny = max(1, ((y1 - y0 - 2 * r) / 0.35f).toInt() + 1)
        for (i in 0..nx) for (j in 0..ny) if (i == 0 || j == 0 || i == nx || j == ny || (i + j) % 2 == 0) { o += mixf(x0 + r, x1 - r, i / nx.toFloat()); o += mixf(y0 + r, y1 - r, j / ny.toFloat()); o += r }
        return o.toFloatArray()
    }
    private fun ends(w: Float, drop: Float) = listOf(Port(0f, 0f, 1, false), Port(w, -drop, 1, true))
    private fun plain(p: Part, dial: Int, xy: List<Pair<Float, Float>>, ports: List<Port>, stuff: Stuff = Stuff.WOOD): Blueprint { val r = flat(xy); return Blueprint(p, dial, ports, listOf(chain(r, stuff, if (r.length < 0.1f + hypot(xy.last().first - xy[0].first, xy.last().second - xy[0].second)) r.n else 1)), body = lane(r, ports), line = r) }

    private fun make(p: Part, dial: Int): Blueprint = when (p) {
        // le raccord de sortie est l'origine : la réserve de billes est derrière
        Part.START -> { val r = flat(curve(20, 1.75f) { (1.75f - it) * SLOPE }.map { it.first - 1.75f to it.second }); val o = listOf(Port(0f, 0f, 1, true)); Blueprint(p, dial, o, listOf(chain(r, Stuff.WOOD, r.n), line(-1.72f, 0.4f, -1.72f, 1.2f)), body = lane(r, o, box(-1.75f, 0.3f, -0.75f, 0.75f + 0.5f * COUNTS[dial])), line = r) }
        Part.RAIL -> plain(p, dial, curve(12, 2f) { -it * SLOPE }, ends(2f, 0.5f))
        Part.LONG -> plain(p, dial, curve(24, 4f) { -it * SLOPE }, ends(4f, 1f))
        Part.RAMP -> plain(p, dial, curve(40, 2f) { herm(it, 2f, 0f, -SLOPE, -2f, -SLOPE) }, ends(2f, 2f))
        Part.JUMP -> plain(p, dial, curve(24, 1.25f) { herm(it, 1.25f, 0f, -SLOPE, -0.5f, 0f) } + curve(24, 1.25f) { herm(it, 1.25f, -0.5f, 0f, 0.1f, 0.9f) }.drop(1).map { it.first + 1.25f to it.second }, listOf(Port(0f, 0f, 1, false)))
        Part.GATE -> plain(p, dial, curve(8, 1.5f) { -it * SLOPE }, ends(1.5f, 0.375f))
        Part.DOMINO -> { val e = ends(4f, 1f); val r = flat(curve(24, 4f) { -it * SLOPE }); Blueprint(p, dial, e, listOf(chain(r, Stuff.WOOD, r.n)), body = lane(r, e, FloatArray(12) { val i = it / 3; when (it % 3) { 0 -> 0.6f + i * 0.95f; 1 -> 0.62f - (0.6f + i * 0.95f) * SLOPE; else -> 0.3f } }), line = r) }
        Part.CHIMES -> {
            // cinq lames en escalier : chacune sonne quand la bille y tombe
            val w = 0.6f; val e = ends(3f, 1.5f); val notes = tune(dial); val r = flat(curve(24, 3f) { -it * 0.5f }); var y = 0f
            val c = List(5) { i -> val a = i * w; val top = y; y -= w * SLOPE; val l = line(a, top, a + w - 0.03f, y + 0.0075f, stuff = Stuff.METAL, note = notes[i]); y -= 0.15f; l }
            Blueprint(p, dial, e, c, body = lane(r, e), line = r)
        }
        Part.TURN -> { val cx = 1.4f; val ports = listOf(Port(0f, 0f, 1, false), Port(0f, -1.5f, -1, true)); val r = twist(cx, 1, 1.5f); Blueprint(p, dial, ports, hut(cx, -1.75f), listOf(r), box(cx - 0.95f, -1.75f, cx + 1.15f, 0.55f), r) }
        Part.SPIRAL -> { val cx = 1.5f; val ports = ends(3f, 3f); val r = twist(cx, 4, 3f); Blueprint(p, dial, ports, hut(cx, -3.1f), listOf(r), box(cx - 1.15f, -3.1f, cx + 1.15f, 0.55f), r) }
        Part.LOOP -> {
            val raw = ArrayList<FloatArray>(); val yb = -0.5f; val cy = yb + LOOP_R; val side = 0.36f
            fun put(a: FloatArray, b: FloatArray, z: Float) { val dx = b[0] - a[0]; val dy = b[1] - a[1]; val l = hypot(dx, dy); raw += floatArrayOf((a[0] + b[0]) / 2f, (a[1] + b[1]) / 2f, z, -dy / l, dx / l, 0f) }
            for (i in 0..24) { val x = 2f * i / 24; val h = 0.01f; put(floatArrayOf(x - h, herm(x - h, 2f, 0f, -SLOPE, yb, 0f)), floatArrayOf(x + h, herm(x + h, 2f, 0f, -SLOPE, yb, 0f)), -side * ez(x / 1.7f)) }
            val turn0 = raw.size - 1
            for (i in 1..72) { val a = 2f * PIF * i / 72; raw += floatArrayOf(2f + LOOP_R * sn(a), cy - LOOP_R * cs(a), -side + 2f * side * i / 72, -sn(a), cs(a), 0f) }
            val turn1 = raw.size - 1
            for (i in 1..24) { val x = 2f * i / 24; val h = 0.01f; put(floatArrayOf(2f + x - h, herm(x - h, 2f, yb, 0f, -1f, -SLOPE)), floatArrayOf(2f + x + h, herm(x + h, 2f, yb, 0f, -1f, -SLOPE)), side * (1f - ez((x - 0.3f) / 1.7f))) }
            val r = Rail3(raw); val s0 = Rail3(raw.subList(0, turn0 + 1)).length; val s1 = r.length - Rail3(raw.subList(turn1, raw.size)).length
            val out = LOOP_R + 0.14f; val ring = Chain(FloatArray(17) { 2f + out * sn(PIF * (0.62f + 0.76f * it / 16)) }, FloatArray(17) { cy - out * cs(PIF * (0.62f + 0.76f * it / 16)) }, Stuff.METAL)
            val e = ends(4f, 1f); val body = ArrayList<Float>(); for (i in 0 until 14) { val a = 2f * PIF * i / 14; body += 2f + (LOOP_R - 0.1f) * sn(a); body += cy - (LOOP_R - 0.1f) * cs(a); body += 0.31f }; body += 2f; body += cy; body += 0.6f
            for (x in floatArrayOf(0.6f, 0.95f, 3.05f, 3.4f)) { body += x; body += -x * SLOPE + BR; body += 0.31f }
            Blueprint(p, dial, e, listOf(ring), listOf(r), body.toFloatArray(), r, floatArrayOf(s0, s1, 2f, cy, LOOP_R - BR))
        }
        Part.TUBE -> { val xy = ArrayList<Pair<Float, Float>>(); bez(xy, 0f, 0f, 0.75f, -0.19f, 1f, -0.55f, 1f, -1.25f); for (i in 1..12) xy += 1f to -1.25f - 1.5f * i / 12; bez(xy, 1f, -2.75f, 1f, -3.45f, 1.25f, -3.81f, 2f, -4f); val r = flat(xy); val e = ends(2f, 4f)
            Blueprint(p, dial, e, listOf(line(0.35f, 0.62f, 1.15f, 0.2f, 1.62f, -0.9f, 1.62f, -2.9f, stuff = Stuff.GLASS), line(0.78f, -0.9f, 0.78f, -3.2f, stuff = Stuff.GLASS)), listOf(r), lane(r, e), r) }
        Part.SPLIT -> {
            val ports = listOf(Port(0f, 0f, 0, false), Port(1f, -1.5f, 1, true), Port(-1f, -1.5f, -1, true))
            fun way(m: Float): Rail3 { val xy = ArrayList<Pair<Float, Float>>(); bez(xy, -BR, 0f, -BR, -0.75f, 0f, -1.25f, 1f, -1.5f); val r = List(xy.size) { i -> val a = xy[max(0, i - 1)]; val b = xy[min(xy.size - 1, i + 1)]; val dx = b.first - a.first; val dy = b.second - a.second; val l = hypot(dx, dy); floatArrayOf(xy[i].first * m, xy[i].second, 0f, -dy / l * m, dx / l, 0f) }; return Rail3(r) }
            Blueprint(p, dial, ports, listOf(line(-0.62f, 0.4f, -0.5f, 0f, -0.55f, -0.7f, -1f, -0.95f), line(0.62f, 0.4f, 0.5f, 0f, 0.55f, -0.7f, 1f, -0.95f)), listOf(way(1f), way(-1f)), box(-0.8f, -1.65f, 0.8f, 0.4f))
        }
        Part.LIFT -> {
            val h = LIFTS[dial].toFloat(); val ax = 0.95f; val raw = ArrayList<FloatArray>(); val top = h + 0.5f
            for (i in 0..12) { val x = ax * i / 12; raw += floatArrayOf(x, -x * SLOPE, 0f, 0f, 1f, 0f) }; for (i in 1..60) raw += floatArrayOf(ax, -ax * SLOPE + (top + ax * SLOPE) * i / 60, 0f, 0f, 1f, 0f)
            for (i in 1..14) { val x = ax * (1f - i / 14f); raw += floatArrayOf(x, herm(ax - x, ax, top, 0f, h, -SLOPE), 0f, 0f, 1f, 0f) }
            val r = Rail3(raw); val a = Rail3(raw.subList(0, 13)).length; val b = a + top + ax * SLOPE
            Blueprint(p, dial, listOf(Port(0f, 0f, 1, false), Port(0f, h, -1, true)), listOf(line(0.3f, 0.7f, 0.3f, h - 0.35f), line(1.6f, -0.5f, 1.6f, top + 0.8f, 0.5f, top + 1.1f)), listOf(r), box(0.35f, -0.6f, 1.6f, top + 0.8f), climb = floatArrayOf(a, b))
        }
        Part.FUNNEL -> { val w = FUNNEL_R * 2f; Blueprint(p, dial, listOf(Port(0f, 0f, 1, false), Port(w, 0f, -1, false), Port(FUNNEL_R, -2f, 0, true)), listOf(line(0f, 0f, 0.35f, -0.7f, 0.86f, -1.3f, 0.92f, -2f, stuff = Stuff.METAL), line(w, 0f, w - 0.35f, -0.7f, w - 0.86f, -1.3f, w - 0.92f, -2f, stuff = Stuff.METAL)), body = box(0.45f, -0.85f, w - 0.45f, 0.4f) + box(0.75f, -2f, w - 0.75f, -0.8f)) }
        Part.SEESAW -> { val a = SAW_REST; val x = SAW * cs(a); val y = SAW * sn(a); val f = SAW_LOW; Blueprint(p, dial, listOf(Port(0f, 0f, 1, false), Port(x + SAW * cs(f), y + SAW * sn(f), 1, true)), body = floatArrayOf(0.6f, 0.4f, 0.31f, 1.1f, 0.4f, 0.31f, x, 0.45f, 0.31f, x + 0.5f, 0.3f, 0.31f, x + 1f, 0.2f, 0.31f, x, -0.35f, 0.3f, x + 0.9f, -0.35f, 0.3f)) }
        Part.MILL -> Blueprint(p, dial, emptyList(), body = floatArrayOf(0f, 0f, 0.45f, 0.4f, 0.3f, 0.2f, -0.4f, 0.3f, 0.2f))
        Part.TRAMP -> Blueprint(p, dial, emptyList(), listOf(line(-0.8f, 0f, 0.8f, 0f, stuff = Stuff.RUBBER), line(-0.8f, 0f, -0.7f, -0.4f, 0.7f, -0.4f, 0.8f, 0f)), body = floatArrayOf(-0.5f, 0f, 0.35f, 0f, 0f, 0.35f, 0.5f, 0f, 0.35f))
        Part.PEG -> Blueprint(p, dial, emptyList(), listOf(Chain(FloatArray(11) { 0.17f * sn(2f * PIF * it / 10) }, FloatArray(11) { 0.17f * cs(2f * PIF * it / 10) }, Stuff.RUBBER)), body = floatArrayOf(0f, 0f, 0.2f))
        Part.BELL -> Blueprint(p, dial, emptyList(), body = floatArrayOf(0f, 0.05f, 0.24f))
        Part.BAR -> { val a = -0.16f; val hw = 0.95f - dial * 0.045f; Blueprint(p, dial, emptyList(), listOf(line(-hw * cs(a), -hw * sn(a), hw * cs(a), hw * sn(a), stuff = Stuff.METAL, note = dial)), body = floatArrayOf(-0.6f, 0.12f, 0.3f, 0f, 0f, 0.3f, 0.6f, -0.12f, 0.3f)) }
        Part.BUCKET -> { val w = BUCKET_W; val h = BUCKET_H; Blueprint(p, dial, listOf(Port(0f, 0f, 0, false), Port(-w, 0f, 1, false), Port(w, 0f, -1, false)), listOf(line(-w, 0f, -w + 0.12f, -h, w - 0.12f, -h, w, 0f, stuff = Stuff.METAL)), body = box(-w, -h, w, 0.1f)) }
    }
    /** Angles du plateau de la balançoire : au repos (il monte un peu), et basculé. */
    const val SAW_REST = 0.07f; const val SAW_LOW = -0.30f
    /** Les cinq lames de l'escalier : montant, descendant, en éventail (do majeur pentatonique, 0 = do). */
    val NOTES = arrayOf(intArrayOf(0, 1, 2, 4, 5), intArrayOf(7, 5, 4, 2, 0), intArrayOf(0, 2, 4, 2, 7))

    /** Un escalier peut aussi porter son propre air : cinq chiffres après le 1 (9 : lame muette). */
    const val TUNE = 100000
    fun tune(dial: Int): IntArray = if (dial >= TUNE) IntArray(5) { i -> "$dial"[i + 1].code - 48 } else NOTES[dial.coerceIn(0, 2)]

    private fun bez(o: ArrayList<Pair<Float, Float>>, x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        for (i in (if (o.isEmpty()) 0 else 1)..28) { val t = i / 28f; val u = 1 - t; o += (u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3) to (u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y3) }
    }
    /** Le toit et les côtés d'une tour : une bille tombée dessus glisse dehors. */
    private fun hut(cx: Float, bottom: Float) = listOf(line(cx - 0.55f, 0.35f, cx, 0.62f, cx + 1.2f, 0.15f, cx + 1.2f, bottom), line(cx - 1.2f, -0.55f, cx - 1.2f, bottom))
    /** Rail qui part vers le mur, tourne de [half] demi-tours autour d'un axe vertical, et revient dans le plan. */
    /** Un S fait de deux arcs égaux : le virage le plus doux possible, le flanc intérieur ne se plie pas. */
    private fun bend(t: Float) = if (t < 0.5f) 2f * t * t else 1f - 2f * (1f - t) * (1f - t)
    private fun twist(cx: Float, half: Int, drop: Float): Rail3 {
        val pts = ArrayList<FloatArray>(); val r = TWIST
        for (i in 0..20) { val t = i / 20f; pts += floatArrayOf(cx * t, 0f, -r * bend(t), 0f) }
        val n = 36 * half; for (i in 1..n) { val a = PIF * half * i / n; pts += floatArrayOf(cx + r * sn(a), 0f, -r * cs(a), 1f) }
        val back = half % 2 == 1
        for (i in 1..20) { val t = i / 20f; pts += if (back) floatArrayOf(cx * (1f - t), 0f, r * (1f - bend(t)), 0f) else floatArrayOf(cx * (1f + t), 0f, -r * (1f - bend(t)), 0f) }
        val acc = FloatArray(pts.size); for (i in 1 until pts.size) acc[i] = acc[i - 1] + hypot(pts[i][0] - pts[i - 1][0], pts[i][2] - pts[i - 1][2]); val len = acc.last()
        // le rail penche vers l'intérieur du virage
        return Rail3(List(pts.size) { i ->
            val q = pts[i]; var lean = 0f; for (k in -6..6) lean += pts[(i + k).coerceIn(0, pts.size - 1)][3] / 13f
            var dx = cx - q[0]; var dz = -q[2]; val l = max(0.2f, hypot(dx, dz)); dx /= l; dz /= l; floatArrayOf(q[0], -drop * acc[i] / len, q[2], dx * 0.30f * lean, 1f, dz * 0.30f * lean)
        })
    }
}

/** Une pièce posée : position en huitièmes d'unité, sens, réglage. [fixed] : elle appartient au défi, on ne la touche pas. */
internal class Piece(val part: Part, var x8: Int, var y8: Int, var turn: Int = 0, var dial: Int = 0, val fixed: Boolean = false) {
    val x get() = x8 / 8f; val y get() = y8 / 8f
    /** +1 : vers la droite ; -1 : en miroir. */
    val m: Float get() = if (part != Part.TRAMP && turn == 1) -1f else 1f
    /** Inclinaison du trampoline. */
    val tilt: Float get() = if (part == Part.TRAMP) (if (turn == 1) 0.33f else if (turn == 2) -0.33f else 0f) else 0f
    val plan: Blueprint get() = Blueprints.of(part, dial)
    fun wx(lx: Float) = x + m * lx
    fun wy(ly: Float) = y + ly
    fun copy(x8: Int = this.x8, y8: Int = this.y8, turn: Int = this.turn, dial: Int = this.dial, fixed: Boolean = this.fixed) = Piece(part, x8, y8, turn, dial, fixed)
    fun same(o: Piece) = part == o.part && x8 == o.x8 && y8 == o.y8 && turn == o.turn && dial == o.dial
    override fun toString() = "${part.code}$x8,$y8,$turn,$dial"
    companion object {
        fun parse(s: String, fixed: Boolean = false): Piece? { val p = Part.of(s.firstOrNull() ?: return null) ?: return null; val a = s.substring(1).split(','); if (a.size < 2) return null; return Piece(p, a[0].toIntOrNull() ?: return null, a[1].toIntOrNull() ?: return null, (a.getOrNull(2)?.toIntOrNull() ?: 0).coerceIn(0, p.turns - 1), (a.getOrNull(3)?.toIntOrNull() ?: 0).let { d -> if (p == Part.CHIMES && d in Blueprints.TUNE until 2 * Blueprints.TUNE) d else d.coerceIn(0, p.dials - 1) }, fixed) }
    }
}
/** Hauteur d'une note sur la gamme (0 = do, 7 = do aigu), d'après la hauteur sur le panneau. */
internal fun noteAt(y: Float, h: Float): Int = intArrayOf(0, 1, 2, 4, 5, 7)[((y / h) * 6f).toInt().coerceIn(0, 5)]
internal fun near(a: Float, b: Float, e: Float) = abs(a - b) <= e
