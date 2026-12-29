package com.goodbrainrot.app.ui.dragon

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Ceux que l'on rencontre en vol : le dragon rival, qui file devant et qu'on dépasse, puis la grande créature de la fin.
// Règles seulement, sans image ni son. Personne n'est blessé : on double le premier, on apaise la seconde en rallumant ses lanternes.
// ===========================================================================

/** Une grande créature posée dans un pays : sa sorte, où elle se tient sur le chemin, le niveau de ses pieds, sa taille (mètres par unité du modèle). */
internal class Foe(val kind: Int, val t: Float, val y: Float, val scale: Float, val coat: Int = kind) { companion object { const val TORTOISE = 0; const val SERPENT = 1; const val OWL = 2; const val REACH = 330f } }

/** Le tour que fait le dragon autour d'elle : une ligne lisse, échantillonnée tous les [STEP] mètres. */
internal class Ring(plan: WingPlan, land: Land, val foe: Foe, pts: Array<FloatArray>, val from: Float) {
    companion object { const val STEP = 2f }
    /** Où elle regarde : cap du chemin à cet endroit. */
    val cx = plan.px(foe.t); val turn = atan2(plan.px(foe.t + 60f) - plan.px(foe.t - 60f), 120f)
    val n: Int; val x: FloatArray; val y: FloatArray; val t: FloatArray; val psi: FloatArray; val length: Float
    init {
        val c = cos(turn); val s = sin(turn); val q = ArrayList<FloatArray>(); for (d in floatArrayOf(-60f, -30f, 0f)) q += floatArrayOf(plan.px(from + d), plan.py(from + d), from + d)
        for (p in pts) q += floatArrayOf(cx + p[0] * c + p[2] * s, foe.y + p[1], foe.t - p[0] * s + p[2] * c); q += q.last().let { a -> val b = q[q.size - 2]; floatArrayOf(2 * a[0] - b[0], 2 * a[1] - b[1], 2 * a[2] - b[2]) }
        // courbe passant par les points, puis pas égaux
        val fine = ArrayList<FloatArray>(); for (i in 2 until q.size - 2) for (k in 0 until 40) { val u = k / 40f; fine += FloatArray(3) { j -> val a = q[i - 1][j]; val b = q[i][j]; val d = q[i + 1][j]; val e = q[i + 2][j]; 0.5f * (2 * b + (d - a) * u + (2 * a - 5 * b + 4 * d - e) * u * u + (3 * b - a - 3 * d + e) * u * u * u) } }
        fine += q[q.size - 2]; val out = ArrayList<FloatArray>(); out += fine[0]; var acc = 0f
        for (i in 1 until fine.size) { val a = fine[i - 1]; val b = fine[i]; val l = sqrt((b[0] - a[0]) * (b[0] - a[0]) + (b[2] - a[2]) * (b[2] - a[2])).coerceAtLeast(1e-4f); var d = STEP - acc; while (d <= l) { val u = d / l; out += FloatArray(3) { a[it] + (b[it] - a[it]) * u }; d += STEP }; acc = l - (d - STEP) }
        n = out.size; x = FloatArray(n) { out[it][0] }; y = FloatArray(n) { out[it][1] }; t = FloatArray(n) { out[it][2] }; length = (n - 1) * STEP
        fun soft(a: FloatArray, w: Int, times: Int) { repeat(times) { val o = a.copyOf(); for (i in 1 until n - 1) { val k = min(w, min(i, n - 1 - i)); var sum = 0f; for (j in -k..k) sum += o[i + j]; a[i] = sum / (2 * k + 1) } } }
        soft(x, 5, 3); soft(t, 5, 3); soft(y, 8, 2); psi = FloatArray(n); heads()
        // toujours au-dessus du sol, sur toute la largeur du couloir
        repeat(3) { for (i in 0 until n) { val rx = cos(psi[i]); val rt = -sin(psi[i]); var g = plan.water; for (o in -1..1) g = max(g, land.at(x[i] + rx * o * 9f, t[i] + rt * o * 9f)); y[i] = max(y[i], g + 15f) }; soft(y, 9, 2) }
    }
    private fun heads() { var last = 0f; for (i in 0 until n) { val a = max(0, i - 1); val b = min(n - 1, i + 1); var h = atan2(x[b] - x[a], t[b] - t[a]); while (h - last > PI.toFloat()) h -= TAU_F; while (h - last < -PI.toFloat()) h += TAU_F; psi[i] = h; last = h } }
    private fun read(a: FloatArray, s: Float): Float { val f = (s / STEP).coerceIn(0f, n - 1.001f); val i = f.toInt(); return mix(a[i], a[i + 1], f - i) }
    /** De combien on tourne dans les soixante mètres qui mènent à [s] (radians), et sur l'anneau même. */
    fun bend(s: Float): Float { var v = 0f; var u = max(0f, s - 60f); while (u < s + 8f) { v += abs(psi(u + 4f) - psi(u)); u += 4f }; return v }
    fun x(s: Float) = read(x, s); fun y(s: Float) = read(y, s); fun t(s: Float) = read(t, s); fun psi(s: Float) = read(psi, s)
}

/** Une pierre qu'un pas de géant fait sauter du sol : elle culmine quand le dragon arrive à [at]. */
internal class Stone(val at: Float, val ox: Float, val oy: Float, val size: Float, val leg: Int) { var u = 0f; var hit = false; var seen = false; var x = 0f; var y = 0f; var t = 0f; var spin = chance((at * 7f + ox * 3f).toInt(), 5) * 6f }
/** Un pas : la patte se lève, frappe le sol à [at] - [Duel.FLY] secondes. */
internal class Stomp(val at: Float, val leg: Int) { var lift = 0f; var struck = false }

/** La dernière minute : la créature s'éveille, on tourne autour d'elle, on rallume ses lanternes d'un souffle ; toutes allumées, elle s'apaise. */
internal class Duel(private val s: WingSim, val foe: Foe, val ring: Ring) {
    companion object { const val FLY = 2.5f; const val HALF = 11f; const val LIFT = 8f; const val POINTS = 15; const val GRAND = 60 }
    val from = ring.from; val end = from + ring.length
    /** Les lanternes, dans l'ordre du tour. Leur place exacte suit le corps : la scène la remet à jour. */
    val lamps: List<Target> = Giants.rest(foe.kind).mapIndexed { i, p -> val w = place(p); Target(Target.LAMP, w[2], w[0], w[1], 3f, i) }
    val stones = ArrayList<Stone>(); val stomps = ArrayList<Stomp>(); var lit = 0; private set
    /** 0 : endormie ; monte pendant l'éveil. */
    var rise = 0f; private set
    var awake = false; private set
    var calm = false; private set
    var calmT = 0f; private set
    var dodged = 0; private set
    /** Souffle tiède devant la gueule : 0 à 1. */
    var breath = 0f; private set
    /** Le point du tour le plus proche d'une place, à partir de [a]. */
    private fun closest(p: FloatArray, a: Float): Float { var best = a; var bd = 1e9f; var u = a; while (u < min(ring.length, a + 330f)) { val dx = ring.x(u) - p[0]; val dt = ring.t(u) - p[2]; val d = dx * dx + dt * dt; if (d < bd) { bd = d; best = u }; u += 4f }; return best }
    private val feet: FloatArray = FloatArray(4).also { o -> var u = 60f; for ((i, k) in Giants.steps(foe.kind).withIndex()) { u = closest(place(Giants.foot(k)), u); o[i] = u } }
    val puffAt = from + closest(place(floatArrayOf(0f, 0f, 6f, -9f)), feet[3])
    /** Un point du modèle au repos, posé dans le monde (x, y, t) ; elle fait face à l'enfant qui arrive. */
    private fun place(p: FloatArray): FloatArray { val a = ring.turn; val rx = -p[1] * foe.scale; val rt = p[3] * foe.scale; return floatArrayOf(ring.cx + rx * cos(a) + rt * sin(a), foe.y + p[2] * foe.scale + LAMP_H, foe.t - rx * sin(a) + rt * cos(a)) }
    init {
        val r = s.seedOf; val hard = s.band
        for ((i, k) in Giants.steps(foe.kind).withIndex()) { if (hard == 0 && i % 2 == 1) continue; val at = from + feet[i]; stomps += Stomp(at, k); val m = if (hard == 2) 4 else if (hard == 1) 3 else 2; val line = s.course.lx(at)
            for (j in 0 until m) { val side = if ((i + j) % 2 == 0) 1f else -1f; val far = if (hard == 0) 13f + 3f * j else if (j == 0) 4.5f + 2f * chance(i, r) else 7f + 4f * chance(i * 9 + j, r); val q = line + side * far; stones += Stone(at + (j - 1) * 7f, if (abs(q) > HALF + 6f) line - side * far else q, (chance(i * 7 + j, r + 1) - 0.45f) * 9f, 1.7f + 1.3f * chance(i * 5 + j, r + 2), k) } }
        stones.sortBy { it.at }
    }
    fun step(dt: Float) {
        val d = sqrt((s.x - ring.cx) * (s.x - ring.cx) + (s.t - foe.t) * (s.t - foe.t)); if (!awake && d < 440f) { awake = true; s.tell(WingEvent.GIANT) }
        if (awake) rise = min(1f, rise + dt / 6.5f); if (calm) calmT += dt; for (l in lamps) if (l.done) l.age += dt; seek -= dt; if (seek < 0f || next?.done == true) { seek = 0.25f; next = if (calm) null else find() }
        val rate = 1f / (s.base * FLY)
        for (q in stomps) { val u = 1f + (s.r - q.at) * rate; q.lift = if (u < -0.55f || q.struck) max(0f, q.lift - dt * 6f) else step01(-0.55f, -0.12f, u) * (1f - step01(-0.05f, 0f, u)); if (!q.struck && u >= 0f && s.r < q.at) { q.struck = true; s.tell(WingEvent.STOMP) } }
        for (q in stones) { q.u = 1f + (s.r - q.at) * rate; if (q.u < -0.1f || q.u > 2.2f) continue; s.route(q.at, q.ox, q.oy, p); q.x = p[0]; q.t = p[2]; val g = max(s.land.at(q.x, q.t), s.plan.water) - 3f; q.y = if (foe.kind == Foe.OWL) p[1] + 9f * (1f - q.u) else g + (p[1] - g) * (1f - (1f - q.u) * (1f - q.u)); q.spin += dt * 1.1f
            if (!q.hit && !q.seen && s.r > q.at - 3f) { val ex = q.x - s.x; val ey = q.y - s.y; val et = q.t - s.t; val e = sqrt(ex * ex + ey * ey + et * et); if (e < q.size + 1.5f && s.band > 0) { q.hit = true; s.knock(if (q.ox > s.ox) -1f else 1f) } else if (s.r > q.at + 3f) { q.seen = true; if (e < 12f && s.band > 0) { dodged++; s.earn(5); s.tell(WingEvent.DODGE) } } } }
        val b = (s.r - puffAt) / s.base; breath = if (calm) 0f else step01(-1.6f, -0.2f, b) * (1f - step01(1.6f, 2.4f, b))
    }
    private val p = FloatArray(3)
    /** La lanterne à portée de souffle, devant ou sur le côté. */
    fun aim(): Target? { var best: Target? = null; var bv = 0f; if (rise < 0.8f) return null; for (l in lamps) { if (l.done) continue; val v = bears(l); if (v > bv) { bv = v; best = l } }; return best }
    /** La prochaine lanterne à rallumer : celle que l'on vise, sinon la première dont le tour s'approche. */
    var next: Target? = null; private set
    private var seek = 0f
    private fun find(): Target? { aim()?.let { return it }; var u = s.r - from; val stop = min(ring.length, u + 460f); while (u < stop) { for (l in lamps) if (!l.done) { val dx = l.x - ring.x(u); val dt = l.t - ring.t(u); val dy = l.y - ring.y(u); if (dx * dx + dt * dt + dy * dy < 62f * 62f && dx * sin(ring.psi(u)) + dt * cos(ring.psi(u)) > 0f) return l }; u += 8f }; return null }
    private fun bears(l: Target): Float { val ex = l.x - s.x; val ey = l.y - s.y; val et = l.t - s.t; val d = sqrt(ex * ex + ey * ey + et * et); val far = if (s.band == 0) 85f else if (s.band == 1) 76f else 70f; if (d > far) return 0f; val h = s.heading(s.r); val f = (ex * sin(h) + et * cos(h)) / d; val need = if (s.band == 0) -0.05f else if (s.band == 1) 0.12f else 0.16f; return if (f < need) 0f else 1f + (far - d) / far + f * 0.4f }
    /** Le feu souffle : la lanterne visée chauffe, puis s'allume. */
    fun warm(l: Target, dt: Float) { l.heat += dt; if (l.heat < (if (s.band == 2) 0.30f else 0.18f) + sqrt((l.x - s.x) * (l.x - s.x) + (l.t - s.t) * (l.t - s.t)) / 95f) return; l.done = true; lit++; s.earn(if (s.active) POINTS else POINTS / 3); s.tell(WingEvent.LAMP, lit.toFloat() / lamps.size); if (lit == lamps.size) { calm = true; s.earn(GRAND); s.tell(WingEvent.SOOTHED) } }
}

/** Ce que chaque créature porte et comment on la contourne. */
internal object Giants {
    val FILES = arrayOf("tortoise.bin", "serpent.bin", "owl.bin")
    /** Où sont les lanternes : os, x, y, z du modèle au repos. */
    fun lamps(kind: Int): Array<FloatArray> = when (kind) { Foe.SERPENT -> SERPENT; Foe.OWL -> OWL; else -> TORTOISE }
    /** Les mêmes, à leur place au repos : le serpent est modelé tout droit, c'est son tracé qui les place. */
    fun rest(kind: Int): Array<FloatArray> = if (kind != Foe.SERPENT) lamps(kind) else Coil().let { c -> c.shape(0f, 1f, FloatArray(4), 0f); Array(SERPENT.size) { i -> val o = FloatArray(3); c.at((SERPENT[i][0] - 2f) * Coil.GAP, o); f(0, o[0], o[1] + 1f, o[2]) } }
    /** Serpent : sur le dos de ses deux grandes arches. Harfang : sur huit rochers suspendus autour de lui (os -1). */
    private val SERPENT = arrayOf(f(19, 0f, 1f, 18.7f), f(21, 0f, 1f, 20.9f), f(23, 0f, 1f, 23.1f), f(31, 0f, 1f, 31.9f), f(33, 0f, 1f, 34.1f), f(35, 0f, 1f, 36.3f))
    private val OWL = Array(8) { i -> val a = floatArrayOf(-42f, -76f, -112f, -147f, 147f, 112f, 76f, 42f)[i] * PI.toFloat() / 180f; f(-1, sin(a) * 5.7f, 3.8f + 0.4f * (i % 3 - 1), -cos(a) * 5.7f) }
    // (la tortue regarde l'enfant : sa gauche, x < 0, est à droite de l'écran)
    private val TORTOISE = arrayOf(f(0, -3.42f, 4.85f, -2.0f), f(0, -3.82f, 4.75f, -.14f), f(0, -3.22f, 4.85f, 2.45f), f(0, 0f, 4.72f, 4.68f), f(0, 3.22f, 4.85f, 2.45f), f(0, 3.82f, 4.75f, -.14f), f(0, 3.42f, 4.85f, -2.0f), f(0, -1.25f, 9.0f, .35f))
    private fun f(b: Int, x: Float, y: Float, z: Float) = floatArrayOf(b.toFloat(), x, y, z)
    /** Les pas, dans l'ordre où l'on passe devant chaque patte (0 et 1 : côté droit du modèle, 2 et 3 : gauche ; pair : avant) ; place du pied au repos. */
    private val RIGHT = intArrayOf(2, 3, 1, 0); private val LEFT = intArrayOf(0, 1, 3, 2)
    fun steps(kind: Int) = if (kind == Foe.SERPENT) LEFT else RIGHT
    fun foot(leg: Int) = floatArrayOf(0f, if (leg < 2) 3.2f else -3.2f, 0f, if (leg % 2 == 0) -3.5f else 3.5f)
    /** Le tour : écart à droite, hauteur au-dessus des pieds, distance après elle. */
    fun way(kind: Int): Array<FloatArray> = when (kind) {
        // le serpent se contourne par l'autre côté ; le harfang plane : on finit par passer sous son ventre
        Foe.SERPENT -> arrayOf(w(-26f, 38f, -205f), w(-54f, 34f, -115f), w(-61f, 32f, -45f), w(-60f, 34f, 30f), w(-42f, 37f, 88f), w(0f, 40f, 110f), w(42f, 37f, 88f), w(60f, 33f, 30f), w(61f, 34f, -45f), w(48f, 41f, -110f), w(50f, 45f, -128f), w(9f, 56f, -160f), w(-32f, 70f, -130f), w(-42f, 84f, -70f), w(-38f, 88f, -10f), w(-22f, 80f, 45f))
        Foe.OWL -> arrayOf(w(26f, 40f, -205f), w(54f, 36f, -115f), w(62f, 34f, -45f), w(61f, 36f, 30f), w(42f, 40f, 88f), w(0f, 43f, 110f), w(-42f, 40f, 88f), w(-61f, 36f, 30f), w(-62f, 35f, -45f), w(-50f, 38f, -110f), w(-50f, 38f, -128f), w(-9f, 35f, -160f), w(28f, 30f, -132f), w(20f, 25f, -72f), w(5f, 24f, -8f), w(0f, 30f, 45f))
        else -> arrayOf(w(26f, 42f, -205f), w(54f, 38f, -115f), w(61f, 36f, -45f), w(60f, 38f, 30f), w(42f, 42f, 88f), w(0f, 45f, 110f), w(-42f, 42f, 88f), w(-60f, 37f, 30f), w(-61f, 38f, -45f), w(-48f, 44f, -110f), w(-50f, 46f, -128f), w(-9f, 56f, -160f), w(32f, 68f, -130f), w(40f, 82f, -70f), w(35f, 88f, -10f), w(20f, 84f, 45f)) }
    private fun w(x: Float, y: Float, t: Float) = floatArrayOf(x, y, t)
}

/** Le corps du serpent de mer : une ligne qui sort de l'eau, dresse la tête, puis plonge et ressort en arches autour d'elle-même. Tout est en unités du modèle. */
internal class Coil {
    companion object { const val GAP = 1.1f; private const val N = 24; private const val SUB = 14; private const val M = (N - 1) * SUB + 1; private val DEG = PI.toFloat() / 180f
        private val NECK = floatArrayOf(0f, 51f, -21f, 0f, 51f, -8f, 0f, 35f, 5f, 2f, 12f, 5f, 12f, -13f, -2f, 24f, -15f, -17f); private val ARCH = floatArrayOf(78f, 180f, 282f); private val ALONG = floatArrayOf(-88f, -48f, 0f, 48f, 88f); const val R = 37f }
    private val p = FloatArray(N * 3); private val q = FloatArray(M * 3); private val l = FloatArray(M); private var n = 0
    private fun put(x: Float, y: Float, z: Float) { p[n++] = x / 8f; p[n++] = y / 8f; p[n++] = z / 8f }
    private fun low(a: Float, y: Float) = put(R * sin(a * DEG), y, -R * cos(a * DEG))
    /** [up] : 0 sous l'eau, 1 dressé ; [lift] : ce que chaque coup soulève (0 : première arche, 1 et 3 : deuxième, 2 : la queue). */
    fun shape(clock: Float, up: Float, lift: FloatArray, sway: Float) {
        n = 0; val d = -84f * (1f - up); for (i in 0 until 6) { val k = step01(4f, 0f, i.toFloat()); put(NECK[i * 3] + (3.2f * sin(clock * 0.42f - i * 0.5f) + sway) * k, NECK[i * 3 + 1] + 1.6f * sin(clock * 0.6f - i * 0.4f) * k + d, NECK[i * 3 + 2] + 1.6f * sin(clock * 0.33f) * k) }
        for (i in 0..2) { val big = when (i) { 0 -> lift[0]; 1 -> max(lift[1], lift[3]); else -> lift[2] }; for (e in ALONG) { val h = cos(e * DEG); low(ARCH[i] + 36f * sin(e * DEG), -9f + (27f + 7f * big + 1.5f * sin(clock * 0.5f + i * 1.9f)) * h * (if (i < 2) 1f else 0.9f) + d) }; low(ARCH[i] + (if (i < 2) 51f else 54f), -17f + d) }
        var o = 0; for (i in 0 until N - 1) for (k in 0 until SUB) { val u = k / SUB.toFloat(); for (j in 0..2) { val b = p[i * 3 + j]; val c = p[i * 3 + 3 + j]; val a = if (i > 0) p[i * 3 - 3 + j] else 2 * b - c; val e = if (i < N - 2) p[i * 3 + 6 + j] else 2 * c - b; q[o++] = 0.5f * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - e) * u * u + (3 * b - a - 3 * c + e) * u * u * u) } }
        for (j in 0..2) q[o++] = p[(N - 1) * 3 + j]; l[0] = 0f; for (i in 1 until M) { val a = q[i * 3] - q[i * 3 - 3]; val b = q[i * 3 + 1] - q[i * 3 - 2]; val c = q[i * 3 + 2] - q[i * 3 - 1]; l[i] = l[i - 1] + sqrt(a * a + b * b + c * c) }
    }
    /** La place à [s] unités de la tête. */
    fun at(s: Float, o: FloatArray) { var a = 0; var b = M - 1; while (b - a > 1) { val m = (a + b) / 2; if (l[m] <= s) a = m else b = m }; val u = ((s - l[a]) / max(1e-5f, l[b] - l[a])).coerceIn(0f, 1f); for (j in 0..2) o[j] = mix(q[a * 3 + j], q[b * 3 + j], u) }
}

/** L'autre dragon. Il file devant, prend des anneaux et des cerfs-volants, se laisse doubler quand l'enfant vole bien, puis revient. */
internal class Rival(private val s: WingSim, val look: Int) {
    enum class Mood { WAIT, AHEAD, BEHIND, COMING, AWAY }
    var mood = Mood.WAIT; private set
    var r = 0f; private set
    var ox = 7f; private set
    var oy = 3f; private set
    var vx = 0f; private set
    var vy = 0f; private set
    var speed = s.base; private set
    /** Combien de fois l'enfant l'a doublé ; temps depuis le dernier dépassement, dans un sens ou l'autre. */
    var passes = 0; private set
    var since = 9f; private set
    var fire = 0f; private set
    var prey: Target? = null; private set
    private var tired = 0f; private var left = 0f; private var push = 0f; private var side = 1f; private val stop = s.stopAt - 25f
    val gap: Float get() = r - s.r
    /** L'enfant est devant. */
    val beaten: Boolean get() = mood == Mood.BEHIND || (mood == Mood.AWAY && won)
    var won = false; private set
    private val lead = when (s.band) { 0 -> 15f; 1 -> 21f; else -> 24f }; private val take = when (s.band) { 0 -> 0f; 1 -> 0.34f; else -> 0.55f }

    fun step(dt: Float) {
        since += dt; push = max(0f, push - dt); fire = max(0f, fire - dt * 1.6f)
        if (s.r > stop && mood != Mood.AWAY) { won = mood == Mood.BEHIND || mood == Mood.COMING; if (mood == Mood.WAIT) won = false; mood = Mood.AWAY; if (won) { s.earn(40); s.tell(WingEvent.RACE) }; return }
        // il a eu son compte : il se laisse dépasser, bien à l'écart
        val back = s.burn.let { it != null && (it.kind == Burn.SOOT && it.time > 2.3f || it.kind == Burn.CLASH && it.won && it.time > 0.8f) }
        when (mood) {
            Mood.AWAY -> return
            Mood.WAIT -> { r = s.r - 30f; if (s.time > 7.5f) { mood = Mood.COMING; side = if (s.ox > 0f) -1f else 1f }; return }
            Mood.COMING -> { speed = approach(speed, s.speed + 13f, 2.5f, dt); if (gap > 3f) { mood = Mood.AHEAD; tired = 0f; since = 0f; s.tell(WingEvent.PASSED) } }
            Mood.AHEAD -> { // il garde son avance, mais se fatigue : les petits finissent toujours par le doubler
                tired += dt * (if (s.band == 0) 0.75f else if (s.band == 1) 0.30f else 0.24f); val want = lead - tired; val b = s.burn; if (b != null && b.kind == Burn.TRAIL) tired = 0f; val still = b != null && (b.clashing || b.kind == Burn.SOOT || b.kind == Burn.CLASH) && !back
                // touché par le feu : il se laisse dépasser, tient tête, ou file
                speed = if (back) approach(speed, s.speed - 13f, 2.6f, dt) else if (still) approach(speed, s.speed + ((17f - gap) * 1.4f).coerceIn(-10f, 10f), 4f, dt) else if (b != null && b.kind == Burn.TRAIL) approach(speed, s.speed + (if (b.time < 0.45f) 4f else ((86f - gap) * 0.9f).coerceIn(0f, 32f)), 3.4f, dt) else if (b != null && b.ripe && since < 6f && gap < 16f) approach(speed, s.speed + ((19f - gap) * 0.9f).coerceIn(0f, 9f), 4f, dt) /* il se montre, bien devant : à portée de feu même quand l'enfant file */ else approach(speed, s.base + ((want - gap) * 0.35f).coerceIn(if (gap > 40f) -10f else -5f, 7f) + (if (push > 0f) 6f else 0f), 2.2f, dt)
                if (gap < -3f) { mood = Mood.BEHIND; passes++; since = 0f; left = if (back) 5f else (if (s.band == 2) 6f else 8.5f) + 3f * chance(passes, s.seedOf); s.earn(15); s.surge(1.3f); s.tell(WingEvent.OVERTAKE) } }
            Mood.BEHIND -> { left -= dt; speed = approach(speed, s.speed + ((-27f - gap) * 0.5f).coerceIn(-9f, 9f), 2.5f, dt); if (left < 0f && s.r < stop - 220f) { mood = Mood.COMING; side = if (s.ox > 0f) -1f else 1f } }
        }
        r += speed * dt; val w = s.plan.half(r) * 0.95f; val h = s.plan.lift(r); var tx = s.course.lx(r + 8f); var ty = s.course.ly(r + 8f) + 1.5f
        val hot = s.burn?.kind ?: Burn.NONE; if (mood == Mood.AHEAD && hot != Burn.NONE) { val b = s.burn!!; if (hot == Burn.TRAIL) { if (r < b.flares.last().t + 10f) { tx = b.wayX(r + 7f); ty = b.wayY(r + 7f) } } else { tx = mix(tx, s.ox + side * (if (hot == Burn.CLASH) 9f else 7f), 0.9f); ty = mix(ty, s.oy + (if (hot == Burn.CLASH) 6.5f else 5f), 0.9f) - (if (hot == Burn.SOOT) 1.5f * sin(s.time * 7f) else 0f) } } else if (mood == Mood.AHEAD) { val o = s.hoops.firstOrNull { it.state == 0 && !it.hard && it.t > r && it.t < r + 55f }; if (o != null) { tx = o.x; ty = o.y } else { tx += 5f * sin(s.time * 0.8f); ty += 2f * sin(s.time * 1.1f) } }
        // jamais dans l'enfant : à côté, un peu au-dessus
        // (derrière, il reste de côté : la caméra est là, juste derrière l'enfant)
        val near = if (gap < 0f) 1f - step01(30f, 42f, -gap) else 1f - step01(if (back) 14f else 7f, if (back) 27f else 15f, gap); if (near > 0f) { if (mood == Mood.AHEAD || mood == Mood.BEHIND) side = if (ox >= s.ox) 1f else -1f; if (abs(s.ox + side * 11f) > w + 5f) side = -side; tx = mix(tx, s.ox + side * 11.5f, near); ty = mix(ty, s.oy + 3f, near) }
        vx = approach(vx, ((tx - ox) * 2.2f).coerceIn(-15f, 15f), 4f, dt); vy = approach(vy, ((ty - oy) * 2f).coerceIn(-9f, 9f), 4f, dt); ox = (ox + vx * dt).coerceIn(-w - 6f, w + 6f); oy = (oy + vy * dt).coerceIn(-h - 2f, h + 5f)
        val lo = s.land.at(s.plan.px(r) + ox, r) + 5f - s.plan.py(r); if (oy < lo) { oy = lo; vy = max(vy, 0f) }
        prey = null; if (mood == Mood.AHEAD && hot == Burn.NONE) steal(dt)
    }
    /** La queue lui cuit : un bond. */
    fun hop() { vy = 9f }
    private fun steal(dt: Float) {
        for (o in s.hoops) { if (o.t > r + 1f || o.state != 0 || o.hard || o.t < r - 3f) continue; push = 1.0f; if (chance(o.t.toInt(), s.seedOf + 3) < take && o.t > s.r + 6f) { o.state = 2; since = min(since, 5f) } }
        prey = null; if (take > 0f) for (q in s.targets) { if (q.way == null || q.done || q === s.aim || q.t < r + 5f || q.t > r + 34f || chance(q.way!!.t0.toInt(), s.seedOf + 9) > take * 0.55f) continue; prey = q; fire = 1f; q.heat += dt; if (q.heat > 0.55f) { s.lost(q); prey = null }; break }
    }
}
