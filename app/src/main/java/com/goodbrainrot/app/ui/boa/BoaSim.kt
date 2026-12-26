package com.goodbrainrot.app.ui.boa

import com.goodbrainrot.app.ui.broom.PIF
import com.goodbrainrot.app.ui.broom.cs
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.broom.step01
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Trois allures, d'après l'âge. [curve] : rayon du virage le plus serré. [ends] : se mordre finit la partie. */
internal class BoaMode(val speed: Float, val rise: Float, val most: Float, val curve: Float, val guard: Float, val ends: Boolean, val chain: Float) {
    companion object {
        val BABY = BoaMode(3.1f, 0.010f, 3.8f, 1.15f, 1f, false, 9f); val CHILD = BoaMode(4.0f, 0.020f, 5.6f, 1.20f, 0.65f, true, 6.5f); val EXPERT = BoaMode(5.0f, 0.030f, 7.2f, 1.25f, 0.25f, true, 5f)
        val ALL = listOf(BABY, CHILD, EXPERT)
    }
}

/** Un fruit posé, ou en train d'être gobé ([gulp] de 0 à 1). */
internal class Fruit(val x: Float, val z: Float, val turn: Float, val size: Float) { var age = 0f; var gulp = -1f }
/** Une bosse qui descend le long du corps : à [s] de la tête. */
internal class Bump(var s: Float, val size: Float) { var age = 0f }

/**
 * La partie. Le doigt donne une direction ; la tête y va par de grandes courbes ; le corps suit exactement son chemin. Du calcul pur,
 * à pas fixe : ni image ni son, tout passe par [heard].
 */
internal class BoaSim(val garden: Garden, val mode: BoaMode, seed: Int) {
    enum class Ev { BITE, GULP, FART, BONK, HOP, KNOT, CHAIN_LOST, NEW_FRUIT }
    private val rnd = java.util.Random(seed.toLong())
    val path = BoaPath(); var x = 0f; var z = 0f
    /** Cap (0 : vers la droite, un quart de tour : vers l'enfant), et vitesse de virage. */
    var head = 0f; var spin = 0f; var speed = mode.speed; var time = 0f
    var len = 0f; private set
    var want = 0f; private set
    /** Direction demandée par le doigt ; [led] : il en demande une. */
    var aim = 0f; var led = false
    val fruits = ArrayList<Fruit>(); val bumps = ArrayList<Bump>()
    var score = 0; var eaten = 0; var mult = 1; var chain = 0f
    /** Sonné après un choc ; noué : la partie s'arrête là. */
    var dizzy = 0f; var knot = -1f; val over get() = knot >= 0f
    /** Bond : ce qu'il en reste à faire, en distance ; [air] : hauteur de la tête. */
    var hop = 0f; private var hopAll = 1f; var hopHigh = 0f; var air = 0f; private set
    /** Envie de mordre : de 0 à 1 quand un fruit est juste devant. */
    var hungry = 0f; private set
    var heard: (Ev, Float, Float) -> Unit = { _, _, _ -> }
    private val arcs = ArrayList<FloatArray>(); private var calm = 0f; private var wave = 0f; private var asleep = 1.2f; private var away = 0f; private val wn = FloatArray(2)

    init { x = -1.5f; z = 1.2f; head = 0.15f; aim = head; want = START; len = START; path.lay(x, z, cs(head), sn(head), START) { s -> 1.15f * sn(s * 0.62f) * step01(0.6f, 3.2f, s) }; repeat(FRUITS) { plant() } }

    /** Rayon du corps à [s] de la tête, sans les bosses. */
    fun radius(s: Float): Float { val t = (len - s).coerceAtLeast(0f); return THICK * (0.90f + 0.10f * step01(1.2f, 3.6f, s)) * tail(t) }
    private fun tail(t: Float): Float { val k = (t / min(5.2f, len * 0.55f)).coerceIn(0f, 1f); return sqrt(k) * (0.55f + 0.45f * k) * 0.97f + 0.03f }
    fun swell(s: Float): Float { var a = 0f; for (b in bumps) { val d = (s - b.s) / 0.62f; if (abs(d) < 3f) a += b.size * exp(-d * d) }; return a * step01(0.75f, 1.8f, s) }
    /** Hauteur du corps à la distance [q] du chemin : il enjambe son propre dos tant que celui-ci est dessous. */
    fun lift(q: Float): Float { var a = 0f; for (c in arcs) { val d = abs(q - c[0]); if (d < c[1]) { val u = 0.5f + 0.5f * cs(PIF * d / c[1]); a = max(a, c[2] * c[3] * u) } }; return a }

    fun step(dt: Float) { var r = min(dt, 0.1f); while (r > 1e-5f) { val h = min(r, 1f / 120f); tick(h); r -= h } }

    private fun tick(h: Float) {
        time += h; for (f in fruits) f.age += h
        if (over) { knot += h; air *= exp(-h * 6f); return }
        asleep = max(0f, asleep - h); dizzy = max(0f, dizzy - h); calm = max(0f, calm - h)
        if (chain > 0f) { chain -= h; if (chain <= 0f) { chain = 0f; if (mult > 1) { mult = 1; heard(Ev.CHAIN_LOST, x, z) } } }
        // ---- le cap : vers le doigt, avec du poids ; un soupçon d'ondulation quand il file droit
        val go = min(mode.most, mode.speed + mode.rise * eaten) * (if (dizzy > 0f) 0.12f + 0.88f * step01(DIZZY * 0.6f, 0f, dizzy) else 1f) * (1f - 0.8f * step01(0.4f, 1.2f, asleep)); speed += (go - speed) * (1f - exp(-h * 7f))
        val top = speed / mode.curve; var turn = 0f; if (led || dizzy > 0f) turn = (wrap((if (dizzy > 0f) away else aim) - head) * 5.5f).coerceIn(-top, top)
        turn = guard(turn, top); spin += (turn - spin) * (1f - exp(-h * 11f)); head = wrap(head + spin * h); wave += speed * h * 1.15f
        val lazy = 0.17f * cs(wave) * (1f - min(1f, abs(spin) / 1.6f)); val a = head + lazy; val d = speed * h; var nx = x + cs(a) * d; var nz = z + sn(a) * d
        // ---- les choses dures
        for (l in garden.lumps) { val dx = nx - l.x; val dz = nz - l.z; val q = hypot(dx, dz); val m = l.r + NOSE; if (q < m) { val ux = dx / q; val uz = dz / q; hit(ux, uz); nx = l.x + ux * m; nz = l.z + uz * m } }
        if (garden.bridgeAt(nx, nz) < NOSE) { val e = 0.05f; val gx = garden.bridgeAt(nx + e, nz) - garden.bridgeAt(nx - e, nz); val gz = garden.bridgeAt(nx, nz + e) - garden.bridgeAt(nx, nz - e); val l = max(1e-5f, hypot(gx, gz)); hit(gx / l, gz / l); val p = NOSE - garden.bridgeAt(nx, nz); nx += gx / l * p; nz += gz / l * p }
        val e = garden.wallAt(nx, nz, wn); if (e < NOSE + 0.15f) { hit(wn[0], wn[1]); nx += wn[0] * (NOSE + 0.15f - e); nz += wn[1] * (NOSE + 0.15f - e) }
        val done = hypot(nx - x, nz - z); path.go(nx, nz, done); x = nx; z = nz
        // ---- grandir, digérer
        len += (want - len) * (1f - exp(-h * 1.6f)); var i = 0
        while (i < bumps.size) { val b = bumps[i]; b.age += h; b.s += h * (3.2f + 0.10f * len + 1.2f * b.age); if (b.s > len - 0.35f) { bumps.removeAt(i); val q = path.far - len; heard(Ev.FART, path.x(q), path.z(q)) } else i++ }
        eat(h); arcs(h); self()
    }

    /** Un peu d'aide : à l'approche d'une chose dure, la tête s'en écarte d'elle-même. */
    private fun guard(turn: Float, top: Float): Float {
        if (mode.guard <= 0f) return turn; val c = cs(head); val s = sn(head); var push = 0f
        fun look(px: Float, pz: Float, r: Float) { val f = px * c + pz * s; val side = -px * s + pz * c; val m = r + NOSE + 0.12f; if (f > 0f && f < m + 1.5f && abs(side) < m) { val near = 1f - max(0f, f - m) / 1.5f; push += (if (side > 0f) -1f else 1f) * near * (1f - 0.55f * abs(side) / m) } }
        for (l in garden.lumps) look(l.x - x, l.z - z, l.r)
        // son propre dos : la tête s'en détourne au dernier moment, sinon ce serait trop facile de se mordre
        if (mode.ends && air < 0.5f) { var k = 2.6f; var fm = 9f; var sm = 0f; while (k < len - 0.5f) { val q = path.far - k; val px = path.x(q) - x; val pz = path.z(q) - z; val f = px * c + pz * s; val sd = -px * s + pz * c; val m = radius(k) + 0.75f; if (f > 0f && f < m + 1.1f && abs(sd) < m && f < fm) { fm = f; sm = sd / m }; k += 0.22f }; if (fm < 9f) push += (if (sm > 0f) -1f else 1f) * (1f - max(0f, fm - 1.1f) / 1.1f).coerceIn(0f, 1f) * (1f - 0.4f * abs(sm)) }
        // le mur : on tourne du côté où l'on va déjà, ou du côté demandé quand on lui fait face
        val d = garden.wallAt(x, z, wn) - NOSE; val f = -(wn[0] * c + wn[1] * s); if (f > 0f && d < 1.9f) { val side = c * wn[1] - s * wn[0]; val sg = if (f > 0.80f && led && abs(turn) > 0.4f) (if (turn > 0f) 1f else -1f) else if (side >= 0f) 1f else -1f; push += sg * f * (1f - d / 1.9f) * 1.5f }
        return if (push == 0f) turn else (turn + push.coerceIn(-1f, 1f) * top * 1.5f * mode.guard).coerceIn(-top, top)
    }

    /** Un choc contre une surface de normale ([ux], [uz]) : de biais on glisse le long, de face on rebondit, sonné un instant. */
    private fun hit(ux: Float, uz: Float) {
        val c = cs(head); val s = sn(head); val f = -(c * ux + s * uz); if (f <= 0f) return; val tx0 = c + f * ux; val tz0 = s + f * uz; val l = hypot(tx0, tz0); val sg = if (-s * ux + c * uz >= 0f) 1f else -1f
        if (f > 0.62f && calm <= 0f && asleep <= 0f) { calm = 1.4f; dizzy = DIZZY; spin = 0f; speed *= 0.05f; away = atan2(uz * 0.55f + (if (l > 0.15f) tz0 / l else ux * sg) * 0.8f, ux * 0.55f + (if (l > 0.15f) tx0 / l else -uz * sg) * 0.8f); heard(Ev.BONK, x, z) }
        else if (l > 1e-3f) { val to = atan2(tz0, tx0); head = wrap(head + wrap(to - head) * 0.10f) }
    }

    private fun eat(h: Float) {
        var near = 9f; var got: Fruit? = null
        for (f in fruits) { if (f.gulp >= 0f) { f.gulp += h * 4.5f; continue }; val dx = f.x - x; val dz = f.z - z; val d = hypot(dx, dz); val front = (dx * cs(head) + dz * sn(head)) / max(0.01f, d); if (front > 0.1f && air < 0.4f) near = min(near, d - 0.5f * front); if (d < REACH && air < 0.5f) got = f }
        hungry += ((if (dizzy <= 0f) step01(2.6f, 1.1f, near) else 0f) - hungry) * (1f - exp(-h * 14f))
        got?.let { f -> f.gulp = 0f; eaten++; mult = if (chain > 0f) min(MOST, mult + 1) else 1; chain = mode.chain; score += 10 * mult; heard(Ev.BITE, f.x, f.z) }
        var i = 0; while (i < fruits.size) { val f = fruits[i]; if (f.gulp >= 1f) { fruits.removeAt(i); bumps.add(Bump(0.2f, 0.34f * f.size)); want += GROW * f.size; heard(Ev.GULP, x, z); plant() } else i++ }
    }

    /** Un nouveau fruit, loin du corps et des rochers, à portée de regard. */
    private fun plant() {
        var bx = 0f; var bz = 0f; var best = -9f
        for (k in 0 until 40) {
            val a = rnd.nextFloat() * 2f * PIF; val r = 3.2f + 7.5f * rnd.nextFloat(); val px = (x + cs(a) * r).coerceIn(garden.x0 + 1.4f, garden.x1 - 1.4f); val pz = (z + sn(a) * r * 0.8f).coerceIn(garden.z0 + 1.6f, garden.z1 - 1.3f)
            if (!garden.free(px, pz, 1.25f) || garden.hidden(px, pz)) continue; var m = 6f; for (f in fruits) m = min(m, hypot(f.x - px, f.z - pz)); m = min(m, bodyTo(px, pz) * 1.4f); m = min(m, hypot(px - x, pz - z)); if (m > best) { best = m; bx = px; bz = pz }; if (m > 3.4f) break
        }
        if (best < -1f) return; fruits.add(Fruit(bx, bz, rnd.nextFloat() * 6.28f, 0.92f + 0.2f * rnd.nextFloat())); heard(Ev.NEW_FRUIT, bx, bz)
    }
    /** Distance du point au corps. */
    fun bodyTo(px: Float, pz: Float, from: Float = 0f): Float { var m = 99f; var s = from; while (s < len) { val q = path.far - s; m = min(m, hypot(path.x(q) - px, path.z(q) - pz)); s += 0.3f }; return m }

    /** Un bond par-dessus tout ce qui est au sol, sur [d] unités de chemin. */
    fun leap(d: Float = 6f, high: Float = 1.9f) { if (over || air > 0.3f) return; arcs.add(floatArrayOf(path.far + d * 0.5f, d * 0.5f, high, 1f, 0f)); heard(Ev.HOP, x, z) }
    /** Les arches du corps : chacune tient tant que le dos est dessous, puis retombe doucement. */
    private fun arcs(h: Float) {
        var i = 0; while (i < arcs.size) { val c = arcs[i]; val under = c[4] > 0f && path.far - c[4] < len; if (!under && path.far - c[0] > c[1] * 0.4f) c[3] = max(0f, c[3] - h * 2.6f); if (c[3] <= 0f || path.far - c[0] > len + 4f) arcs.removeAt(i) else i++ }
        air = lift(path.far)
    }

    /** La tête rencontre le corps. Les petits passent par-dessus ; pour les autres, c'est le nœud. */
    private fun self() {
        if (asleep > 0f) return; val c = cs(head); val s = sn(head); var k = 2.4f
        if (!mode.ends) {
            // le corps est-il juste devant ? alors une arche commence ici et passe au-dessus
            val fx = x + c * 1.25f; val fz = z + s * 1.25f; if (arcs.any { it[4] > 0f && path.far < it[0] + it[1] * 0.6f }) return
            while (k < len - 0.4f) { val q = path.far - k; if (hypot(path.x(q) - fx, path.z(q) - fz) < radius(k) + 0.25f) { arcs.add(floatArrayOf(path.far + 1.45f, 2.6f, 1.12f, 1f, q)); heard(Ev.HOP, x, z); return }; k += 0.2f }
            return
        }
        if (air > 0.55f) return; val nx = x + c * 0.35f; val nz = z + s * 0.35f
        while (k < len - 0.5f) { val q = path.far - k; if (lift(q) < 0.6f && hypot(path.x(q) - nx, path.z(q) - nz) < radius(k) + 0.24f) { knot = 0f; heard(Ev.KNOT, nx, nz); return }; k += 0.16f }
    }

    /** Joue tout seul : va au fruit le plus proche en contournant son corps. Pour l'accueil, les essais et les photos. */
    fun pilot() {
        if (dizzy > 0f || over) return; var f: Fruit? = null; var m = 99f; for (q in fruits) if (q.gulp < 0f) { val d = hypot(q.x - x, q.z - z) + 1.6f * abs(wrap(atan2(q.z - z, q.x - x) - head)); if (d < m) { m = d; f = q } }
        val to = f?.let { atan2(it.z - z, it.x - x) } ?: head; var best = to; var bc = 1e9f
        for (i in -8..8) { val a = to + i * 0.34f; var c = abs(i) * 0.34f + 0.35f * abs(wrap(a - head)); var px = x; var pz = z; var h = head; for (k in 1..12) { h += (wrap(a - h)).coerceIn(-0.35f, 0.35f); px += cs(h) * 0.42f; pz += sn(h) * 0.42f; val o = 13 - k; if (!garden.free(px, pz, 0.75f)) c += o * 0.9f; if (k > 1 && bodyTo(px, pz, 2.4f + k * 0.42f) < 1.05f) c += o * 1.5f }; if (c < bc) { bc = c; best = a } }
        aim = best; led = true
    }

    companion object {
        const val START = 9f; const val THICK = 0.5f; const val NOSE = 0.62f; const val REACH = 0.95f; const val GROW = 0.85f; const val FRUITS = 4; const val DIZZY = 0.85f; const val MOST = 9
        fun wrap(a: Float): Float { var b = a % (2f * PIF); if (b > PIF) b -= 2f * PIF; if (b < -PIF) b += 2f * PIF; return b }
    }
}
