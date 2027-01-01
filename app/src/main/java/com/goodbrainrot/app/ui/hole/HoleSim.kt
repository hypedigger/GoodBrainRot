package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.ui.ball.BallEvent
import com.goodbrainrot.app.ui.ball.BallObjects
import com.goodbrainrot.app.ui.ball.PI_F
import com.goodbrainrot.app.ui.ball.TWO_PI
import com.goodbrainrot.app.ui.ball.ToyScore
import com.goodbrainrot.app.ui.ball.mul
import com.goodbrainrot.app.ui.ball.rot
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// « Le trou gourmand » — les règles et la physique (calcul pur, sans Android : HoleSimTest y joue tout seul).
//
// Le trou suit le doigt. Un objet qui y tient perd l'appui de son pied au-dessus du vide : il penche, glisse sur le bord et
// tombe en tournant (deux boîtes, le pied et le reste, contre le sol, le bord et la paroi). Un objet trop grand tangue et
// reste là. Le trou grandit d'un coup, par paliers : on ne perd jamais rien, il n'y a pas de temps limite.
// ===========================================================================
internal class HoleSim(val town: HoleTown, private val questMax: Int = 5, seed: Int = 7, val race: Boolean = false, foes: AgeRules.Rivals? = null, demo: Boolean = false) {
    companion object {
        /** Durée visée d'une partie (s) : l'élastique y ramène celui qui traîne et celui qui fonce. */
        const val PACE_T = 100f
        const val CELL = 4f; const val GRID = 32
        private const val GAIN = 0.135f
        /** Durée de la fringale (s). */
        const val RUSH = 6f
        const val REST: Byte = 0; const val LOOSE: Byte = 1; const val EATEN: Byte = 2
        /** Profondeur du trou, en rayons : plus bas, tout est noir. */
        const val DEEP = 2.4f
        fun speed(r: Float) = 0.45f + 3.1f * r.pow(0.86f)
        fun gravity(r: Float) = 12f * r.pow(0.68f)
        private const val SUB = 1f / 120f
        private const val RIM = 16
        /** Au bout de combien de temps un monument renversé se remet debout (s) : d'ordinaire il tombe en moins de six. */
        const val RESCUE = 12f
    }
    val o = town.objects()
    val score = ToyScore(race)
    private val rnd = Random(seed)
    private val n = o.n
    /** Orientation (x, y, z, w) et mouvement de ce qui a bougé ; [mode] : posé, libre ou avalé. */
    val q = FloatArray(n * 4); val mode = ByteArray(n)
    private val vx = FloatArray(n); private val vy = FloatArray(n); private val vz = FloatArray(n); private val wx = FloatArray(n); private val wy = FloatArray(n); private val wz = FloatArray(n)
    private val calm = FloatArray(n); private val jam = FloatArray(n)
    /** Le tangage de ce qui est trop grand : inclinaison (radians) vers x et vers z, et sa vitesse. */
    val leanX = FloatArray(n); val leanZ = FloatArray(n); private val leanU = FloatArray(n); private val leanW = FloatArray(n); private val leanBy = arrayOfNulls<Rival>(n)
    /** Là où tout reviendra à la fin. */
    val homeX = o.x.copyOf(n); val homeZ = o.z.copyOf(n); val homeYaw = o.yaw.copyOf(n)
    /** Dans quel ordre tout a été avalé. */
    val order = ArrayList<Int>()

    var x = town.startX; var z = town.startZ; var hvx = 0f; var hvz = 0f
    /** Rayon du palier, et rayon montré, qui le rejoint en souplesse. */
    var r = town.radii[0]; var rv = r; private var rvV = 0f
    /** Palier atteint (0..7) et chemin vers le suivant (0..1). */
    var level = 0; var fill = 0f
    /** Le trou avale : une petite bosse du bord. */
    var gulp = 0f; private var gulpV = 0f
    var time = 0f; var eaten = 0
    var done = false; private var doneIn = -1f
    /** Commande : droite / haut de l'écran, longueur 0..1. */
    @Volatile var inX = 0f; @Volatile var inY = 0f
    /** La fringale : quelques secondes où le trou s'élargit et file. Elle récompense une collecte finie. */
    var rush = 0f; private set
    private var wide = 1f
    var quest = -1; var questN = 0; var questHave = 0; var questsDone = 0; private var questWait = 3f
    /** Le monument est à la taille du trou. */
    var beacon = false; private var beaconT = 0f
    var finalIndex = -1
    var hint = -1; private var hintT = 0f; private var lastBite = 0f; private var lastBump = -9f
    /** Les petits trous rivaux (aucun pendant la démonstration). */
    val rivals: HoleRivals?
    /** Le monument est tombé, ou le temps est écoulé : plus rien ne se joue. */
    val ending get() = doneIn >= 0f
    val found = LinkedHashMap<Int, Int>()
    var biggest = -1
    private val events = ArrayDeque<BallEvent>()
    private val head = IntArray(GRID * GRID) { -1 }
    private val movers = ArrayList<Int>()
    /** Ce qui bouge en ce moment. */
    private val live = ArrayList<Int>(); private val leaning = ArrayList<Int>()

    init {
        for (i in 0 until n) {
            q[i * 4 + 1] = sin(o.yaw[i] / 2f); q[i * 4 + 3] = cos(o.yaw[i] / 2f)
            if (o.state[i] != BallObjects.WORLD) continue
            if (o.kind[i] == town.steps.last() && (finalIndex < 0 || o.scale[i] > o.scale[finalIndex])) finalIndex = i
            if (o.lapR[i] > 0f) movers.add(i) else link(i)
        }
        if (demo) { level = 4; r = town.radii[4]; rv = r; x = town.showX; z = town.showZ }
        rivals = foes?.let { HoleRivals(this, it, seed * 31 + 5, demo) }
    }
    private fun cx(v: Float) = ((v / CELL) + GRID / 2f).toInt().coerceIn(0, GRID - 1)
    private fun link(i: Int) { val c = cx(o.z[i]) * GRID + cx(o.x[i]); o.next[i] = head[c]; head[c] = i }
    private fun emit(t: Int, k: Int = -1, c: Int = 0, v: Float = 0f) { synchronized(events) { if (events.size < 200) events.addLast(BallEvent(t, k, c, v)) } }
    fun poll(): BallEvent? = synchronized(events) { events.removeFirstOrNull() }

    fun fit(i: Int) = HoleKinds.shapes[o.kind[i]].fit * o.scale[i]
    fun size(i: Int) = HoleKinds.ALL[o.kind[i]].size * o.scale[i]
    fun world(i: Int) = o.state[i] == BallObjects.WORLD && mode[i] != EATEN
    /** Le milieu du corps [i], vu de dessus : c'est là qu'il faut aller le chercher quand il est renversé (son pied peut être à dix mètres). */
    fun midX(i: Int) = o.x[i] + 0.8f * HoleKinds.shapes[o.kind[i]].h * o.scale[i] * (q[i * 4] * q[i * 4 + 1] - q[i * 4 + 3] * q[i * 4 + 2])
    fun midZ(i: Int) = o.z[i] + 0.8f * HoleKinds.shapes[o.kind[i]].h * o.scale[i] * (q[i * 4 + 1] * q[i * 4 + 2] + q[i * 4 + 3] * q[i * 4])

    /** L'élastique : ce que vaut une bouchée selon l'avance ou le retard. */
    private fun pace(): Float { val want = town.steps.size * min(1f, time / PACE_T); return if (race) exp(((want - level - fill) * 0.55f).coerceIn(-0.45f, 0.75f)) else exp(((want - level - fill) * 0.8f).coerceIn(-0.9f, 1.0f)) }

    fun step(dt: Float) {
        time += dt; if (race) clock(dt)
        rush = max(0f, rush - dt); val w = if (level < town.steps.size - 1) 1f + 0.42f * min(1f, rush / 0.5f) else 1f; if (w != wide) { r *= w / wide; wide = w }
        drive(dt)
        rvV += ((r - rv) * 90f - rvV * 12f) * dt; rv += rvV * dt
        gulpV += (-gulp * 160f - gulpV * 14f) * dt; gulp += gulpV * dt
        near()
        laps(dt); life(dt)
        var left = dt; while (left > 1e-5f) { val h = min(left, SUB); bodies(h); left -= h }
        rivals?.step(dt); sway(dt)
        quests(dt)
        if (time - lastBite > 9f && level < town.steps.size) fill += dt * 0.025f
        if (fill >= 1f && level < town.steps.size) grow()
        if (beacon && doneIn < 0f) { beaconT += dt; rescue(dt) }
        if (doneIn >= 0f && !done) { doneIn -= dt; if (doneIn <= 0f) { done = true; emit(BallEvent.FINISH) } }
        val moving = hvx * hvx + hvz * hvz > 0.01f * r * r
        if (time - lastBite > 4.5f && moving || time - lastBite > 8f || beacon && doneIn < 0f) point(dt) else hint = -1
    }

    /** La course : le temps file, et le trou s'élargit pour les dernières secondes. */
    private fun clock(dt: Float) {
        val was = score.left; val calm = !score.last; if (score.tick(dt, inX != 0f || inY != 0f, time) && doneIn < 0f) doneIn = 0f
        if (score.last) { if (calm) emit(BallEvent.LAST); rush = max(rush, score.left + 0.1f); if (was.toInt() != score.left.toInt()) emit(BallEvent.TICK, c = was.toInt()) }
    }

    private fun grow() {
        val k = town.steps[level]; level++; fill = 0f; r = town.radii[level] * wide; emit(BallEvent.STEP, k)
        for (i in 0 until n) if (world(i) && o.kind[i] == k) o.hop[i] = 1f + rnd.nextFloat() * 0.25f
        if (level == town.steps.size) { beacon = true; beaconT = 0f; emit(BallEvent.BEACON, k) }
    }

    private var lyingT = 0f
    /** Combien de fois le monument, renversé trop longtemps, s'est remis debout (lu par les essais). */
    var stoodUp = 0; private set
    /** Filet de sécurité : un monument renversé que le trou n'avale pas se remet debout à sa place, où l'on sait qu'il est à portée. */
    private fun rescue(dt: Float) {
        val i = finalIndex; if (i < 0 || !world(i)) return
        if (1f - 2f * (q[i * 4] * q[i * 4] + q[i * 4 + 2] * q[i * 4 + 2]) > 0.9f) { lyingT = 0f; return }
        lyingT += dt; if (lyingT < RESCUE) return
        lyingT = 0f; stoodUp++; live.remove(i); leaning.remove(i); unlink(i)
        o.x[i] = homeX[i]; o.y[i] = 0f; o.z[i] = homeZ[i]; o.yaw[i] = homeYaw[i]; q[i * 4] = 0f; q[i * 4 + 1] = sin(homeYaw[i] / 2f); q[i * 4 + 2] = 0f; q[i * 4 + 3] = cos(homeYaw[i] / 2f)
        leanX[i] = 0f; leanZ[i] = 0f; leanU[i] = 0f; leanW[i] = 0f; jam[i] = 0f; calm[i] = 0f; mode[i] = REST; o.hop[i] = 1.2f; link(i)
    }
    /** Retire l'objet [i] de la grille, où qu'il y soit rangé. */
    private fun unlink(i: Int) {
        for (c in head.indices) { var prev = -1; var j = head[c]; while (j >= 0) { val nx = o.next[j]; if (j == i) { if (prev < 0) head[c] = nx else o.next[prev] = nx; return }; prev = j; j = nx } }
    }

    private fun drive(dt: Float) {
        val f = speed(rv) * (if (rush > 0f) 1.35f else 1f); var ax = inX * f; var az = -inY * f; val m = sqrt(inX * inX + inY * inY)
        // le monument appelle le trou, de plus en plus fort : la fête arrive toujours
        if (beacon && !race && finalIndex >= 0 && mode[finalIndex] != EATEN) {
            val dx = midX(finalIndex) - x; val dz = midZ(finalIndex) - z; val d = sqrt(dx * dx + dz * dz); val k = ((beaconT - 14f) / 10f).coerceIn(0f, 1f) * min(1f, d / r) * f * 0.9f
            if (d > 1e-3f) { ax = ax * (1f - 0.8f * ((beaconT - 20f) / 10f).coerceIn(0f, 1f)) + dx / d * k; az = az * (1f - 0.8f * ((beaconT - 20f) / 10f).coerceIn(0f, 1f)) + dz / d * k }
        }
        val k = 1f - exp(-dt * (if (m > 0.02f) 7f else 5f)); hvx += (ax - hvx) * k; hvz += (az - hvz) * k
        val px = x; val pz = z; x += hvx * dt; z += hvz * dt
        val p = town.keep(x, z, r); x = p[0]; z = p[1]
        val gx = x - px; val gz = z - pz; if (dt > 0f) { hvx = gx / dt; hvz = gz / dt }
        for (i in live) if (mode[i] == EATEN) { o.x[i] += gx; o.z[i] += gz }        // (ce qui est dedans voyage avec le trou)
    }

    // ------------------------------------------------------------------ qui est au bord ?
    /** Distance du centre du trou au pied de l'objet [i] (0 : dessous). */
    fun footGap(i: Int, x: Float = this.x, z: Float = this.z): Float {
        val s = o.scale[i]; val b = HoleKinds.shapes[o.kind[i]].box[0]; val c = cos(o.yaw[i]); val e = sin(o.yaw[i]); val px = x - o.x[i]; val pz = z - o.z[i]
        val lx = px * c - pz * e - b[0] * s; val lz = px * e + pz * c - b[2] * s; val qx = max(0f, abs(lx) - b[3] * s); val qz = max(0f, abs(lz) - b[5] * s); return sqrt(qx * qx + qz * qz)
    }
    private fun near() = sweep(x, z, rv, ::look)
    /** Montre à [look] tout ce qui est près d'un trou ; ce qu'il prend quitte la grille. */
    inline fun sweep(x: Float, z: Float, r: Float, look: (Int) -> Boolean) {
        for (j in movers.size - 1 downTo 0) if (look(movers[j])) movers.removeAt(j)
        val reach = r + 7f; val x0 = cx(x - reach); val x1 = cx(x + reach); val z0 = cx(z - reach); val z1 = cx(z + reach)
        for (gz in z0..z1) for (gx in x0..x1) {
            var prev = -1; var i = head[gz * GRID + gx]
            while (i >= 0) { val nx = o.next[i]; if (look(i)) { if (prev < 0) head[gz * GRID + gx] = nx else o.next[prev] = nx } else prev = i; i = nx }
        }
    }
    /** Le bord passe-t-il sous l'objet [i] ? Vrai s'il quitte le sol (il est alors libre). */
    private fun look(i: Int): Boolean {
        if (o.state[i] != BallObjects.WORLD) return false
        val far = rv + HoleKinds.ALL[o.kind[i]].reach * o.scale[i]; val dx = o.x[i] - x; val dz = o.z[i] - z; if (dx * dx + dz * dz > far * far) return false
        val flat = abs(q[i * 4]) + abs(q[i * 4 + 2]) > 0.05f
        if (!flat && footGap(i) >= rv) return false
        if (r >= fit(i) * 0.999f) {
            mode[i] = LOOSE; calm[i] = 0f; jam[i] = 0f; live.add(i); vx[i] = 0f; vy[i] = 0f; vz[i] = 0f; wx[i] = 0f; wy[i] = 0f; wz[i] = 0f
            if (!flat) { val a = o.yaw[i] / 2f; q[i * 4] = 0f; q[i * 4 + 1] = sin(a); q[i * 4 + 2] = 0f; q[i * 4 + 3] = cos(a) }
            if (o.lapR[i] > 0f) { vx[i] = sin(o.yaw[i]) * o.lapS[i]; vz[i] = cos(o.yaw[i]) * o.lapS[i]; o.lapR[i] = 0f }
            return true
        }
        if (o.lapR[i] <= 0f && !leaning.contains(i)) {
            leaning.add(i); leanBy[i] = null
            if (time - lastBump > 0.55f && fit(i) < 3.2f * r) { lastBump = time; emit(BallEvent.BUMP, o.kind[i], 0, r / fit(i)) }
        } else if (o.lapR[i] > 0f && abs(o.wobV[i]) < 0.2f) o.wobV[i] = -0.7f
        return false
    }

    /** Trop grand pour le rival [v] : il penche vers lui. */
    fun tease(i: Int, v: Rival) { if (o.lapR[i] <= 0f && !leaning.contains(i)) { leaning.add(i); leanBy[i] = v } }
    /** L'objet [i], pris par un rival, tombe sous la pesanteur [g] (0 : il tient encore au bord). */
    fun drop(i: Int, g: Float, dt: Float) { vy[i] = if (g == 0f) 0f else vy[i] - g * dt; o.y[i] += vy[i] * dt }

    /** Le rival [v] est avalé : tout ce qu'il avait volé revient à l'enfant, et une partie jaillit de son trou jusque dans le sien. */
    fun gobble(v: Rival) {
        for (i in v.belly) { order.add(i); eaten++; found[o.kind[i]] = (found[o.kind[i]] ?: 0) + 1; if (biggest < 0 || fit(i) > fit(biggest)) biggest = i; score.pick(fit(i) * 1.1f, 0f, -1, false) }
        if (level < town.steps.size) fill += ((0.16f + 0.012f * v.belly.size) * pace()).coerceAtMost(0.45f)
        lastBite = time; gulpV += 2.6f; val g = gravity(rv)
        for (i in v.belly.sortedByDescending { size(it) }.take(12)) {
            val a = rnd.nextFloat() * TWO_PI; val t = 2.4f * sqrt(rv / g) * (0.85f + 0.6f * rnd.nextFloat()); o.state[i] = BallObjects.WORLD; mode[i] = EATEN; jam[i] = 0f
            o.x[i] = v.x + cos(a) * 0.35f * v.rv; o.z[i] = v.z + sin(a) * 0.35f * v.rv; o.y[i] = 0.05f * rv; vx[i] = (x - o.x[i]) / t; vz[i] = (z - o.z[i]) / t; vy[i] = g * t / 2f; wx[i] = (rnd.nextFloat() - 0.5f) * 9f; wy[i] = (rnd.nextFloat() - 0.5f) * 5f; wz[i] = (rnd.nextFloat() - 0.5f) * 9f; live.add(i)
        }
        emit(BallEvent.RIVAL, c = v.slot)
    }

    /** Trop grand : il penche vers le vide et se rattrape, comme sur un ressort. */
    private fun sway(dt: Float) {
        for (j in leaning.size - 1 downTo 0) {
            val i = leaning[j]; if (mode[i] != REST) { leaning.removeAt(j); continue }
            val v = leanBy[i]; val x = v?.x ?: x; val z = v?.z ?: z; val r = v?.r ?: r; val rv = v?.open ?: rv      // (le trou vers lequel il penche)
            val gap = footGap(i, x, z); val f = fit(i); val over = if (rv > 0f) ((rv - gap) / (0.6f * rv)).coerceIn(0f, 1f) else 0f; val dx = x - o.x[i]; val dz = z - o.z[i]; val d = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-3f)
            val a = over * 0.13f * min(1f, r / f * 1.15f) * min(1f, d / (0.4f * f)) * (1f + 0.35f * sin(time * 9f + i))
            val tx = dx / d * a; val tz = dz / d * a; val k = 70f / max(0.5f, sqrt(f)); val c = 3.2f
            leanU[i] += ((tx - leanX[i]) * k - leanU[i] * c) * dt; leanW[i] += ((tz - leanZ[i]) * k - leanW[i] * c) * dt; leanX[i] += leanU[i] * dt; leanZ[i] += leanW[i] * dt
            if (over <= 0f && abs(leanX[i]) + abs(leanZ[i]) < 2e-3f && abs(leanU[i]) + abs(leanW[i]) < 1e-2f) { leanX[i] = 0f; leanZ[i] = 0f; leanU[i] = 0f; leanW[i] = 0f; leaning.removeAt(j) }
        }
    }

    // ------------------------------------------------------------------ les corps
    private val c = FloatArray(3); private val t = FloatArray(3); private val qi = FloatArray(4); private val inv = FloatArray(3); private val u = FloatArray(3)
    // contacts d'un corps : bras (3), normale (3), profondeur, vitesse voulue, impulsion
    private val ct = FloatArray(80 * 9); private var nc = 0
    private fun contact(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, deep: Float, hole: Boolean) {
        if (nc >= 80) return
        val k = nc++ * 9; ct[k] = px - c[0]; ct[k + 1] = py - c[1]; ct[k + 2] = pz - c[2]; ct[k + 3] = nx; ct[k + 4] = ny; ct[k + 5] = nz
        ct[k + 6] = min(max(0f, deep - 0.004f * rv) * 0.18f / SUB, 2.2f * sqrt(gravity(rv) * rv)); ct[k + 7] = if (hole) max(0f, hvx * nx + hvz * nz) else 0f; ct[k + 8] = 0f
    }
    /** Applique au corps [i] une impulsion [j] suivant (nx, ny, nz), au bras (ax, ay, az). */
    private fun push(i: Int, ax: Float, ay: Float, az: Float, nx: Float, ny: Float, nz: Float, j: Float) {
        vx[i] += nx * j; vy[i] += ny * j; vz[i] += nz * j; spin(ay * nz - az * ny, az * nx - ax * nz, ax * ny - ay * nx); wx[i] += u[0] * j; wy[i] += u[1] * j; wz[i] += u[2] * j
    }
    /** u = I⁻¹ · v, dans le repère du monde. */
    private fun spin(a: Float, b: Float, d: Float) { rot(qi, a, b, d, u); val p = u[0] * inv[0]; val e = u[1] * inv[1]; val f = u[2] * inv[2]; qi[0] = -qi[0]; qi[1] = -qi[1]; qi[2] = -qi[2]; rot(qi, p, e, f, u); qi[0] = -qi[0]; qi[1] = -qi[1]; qi[2] = -qi[2] }

    private fun bodies(h: Float) {
        val g = gravity(rv)
        apart(h)
        for (j in live.size - 1 downTo 0) { val i = live[j]; if (body(i, h, g)) live.removeAt(j) }
    }
    /** Ceux qui tombent ensemble s'écartent un peu, plutôt que de se traverser. */
    private fun apart(h: Float) {
        val m = min(live.size, 40)
        for (a in 0 until m) for (b in a + 1 until m) {
            val i = live[a]; val k = live[b]; val si = size(i); val sk = size(k); val rr = 0.75f * (si + sk); val dx = o.x[i] - o.x[k]; val dz = o.z[i] - o.z[k]; if (dx * dx + dz * dz > rr * rr) continue
            val dy = o.y[i] - o.y[k]; val d2 = dx * dx + dy * dy + dz * dz; if (d2 > rr * rr || d2 < 1e-8f) continue
            val d = sqrt(d2); val p = (rr - d) / rr * 9f * sqrt(gravity(rv) * rv) * h / d; val wi = sk / (si + sk); val wk = si / (si + sk)
            vx[i] += dx * p * wi; vy[i] += dy * p * wi * 0.4f; vz[i] += dz * p * wi; vx[k] -= dx * p * wk; vy[k] -= dy * p * wk * 0.4f; vz[k] -= dz * p * wk
        }
    }

    /** Un pas du corps [i] ; vrai quand il n'y a plus à s'en occuper. */
    private fun body(i: Int, h: Float, g: Float): Boolean {
        val s = o.scale[i]; val sh = HoleKinds.shapes[o.kind[i]]; val kind = HoleKinds.ALL[o.kind[i]]; val q4 = i * 4; val high = sh.h * s; val ch = high * 0.40f; val eatenNow = mode[i] == EATEN
        for (k in 0..3) qi[k] = q[q4 + k]
        rot(qi, 0f, ch, 0f, t); c[0] = o.x[i] + t[0]; c[1] = o.y[i] + t[1]; c[2] = o.z[i] + t[2]
        qi[0] = -qi[0]; qi[1] = -qi[1]; qi[2] = -qi[2]          // (l'inverse : du monde vers l'objet)
        val a = kind.hx * s; val b = high / 2f; val e = kind.hz * s; val low = 0.10f * (a * a + b * b + e * e)
        inv[0] = 1f / max(low, (b * b + e * e) / 3f); inv[1] = 1f / max(low, (a * a + e * e) / 3f); inv[2] = 1f / max(low, (a * a + b * b) / 3f)
        val dx = x - c[0]; val dz = z - c[2]; val d = sqrt(dx * dx + dz * dz)
        vy[i] -= g * h
        // au-dessus du vide, il glisse vers le milieu
        if (d < rv + 0.3f * size(i) && d > 1e-4f) { val k = (if (eatenNow) 0.25f else 0.40f) * g * h * min(1f, d / (0.4f * rv)); vx[i] += dx / d * k; vz[i] += dz / d * k
            if (!eatenNow) { val lean = 1.5f * g / max(high, 1.4f * size(i)) * h * min(1f, d / (0.5f * rv)); wx[i] += dz / d * lean; wz[i] -= dx / d * lean } }
        nc = 0
        // coincé au bord : il se fait de plus en plus petit pour la physique, et finit toujours par passer
        val stuck = 0.2f * (jam[i] - 1f).coerceIn(0f, 1f); val slim = 0.96f - 0.55f * jam[i].coerceIn(0f, 1f) - stuck
        // (couché en travers comme un pont, c'est sa longueur qui le retient : elle raccourcit aussi)
        val up = 1f - 2f * (q[q4] * q[q4] + q[q4 + 2] * q[q4 + 2]); val short = 1f - 0.6f * jam[i].coerceIn(0f, 1f) * (1f - up * up) - stuck
        if (size(i) > 0.10f * rv || !eatenNow) for ((bi, bx) in sh.box.withIndex()) {
            val hx = bx[3] * s * slim; val hy = bx[4] * s * short; val hz = bx[5] * s * slim; val my = (bx[1] * s - ch) * short
            // ses coins, contre le sol et contre la paroi
            for (k in 0..7) {
                if (bi == 1 && k and 2 == 0) continue
                rot2(bx[0] * s + (if (k and 1 == 0) -hx else hx), my + (if (k and 2 == 0) -hy else hy), bx[2] * s + (if (k and 4 == 0) -hz else hz))
                val py = c[1] + t[1]; if (py >= 0f) continue
                val px = c[0] + t[0]; val pz = c[2] + t[2]; val ex = px - x; val ez = pz - z; val rr = sqrt(ex * ex + ez * ez); val out = rr - rv; if (out <= 0f) continue
                if (-py < out * 1.2f + 0.02f * rv && !eatenNow) contact(px, py, pz, 0f, 1f, 0f, -py, false) else contact(px, py, pz, -ex / rr, 0f, -ez / rr, out, true)
            }
            // le bord, contre ses faces
            if (c[1] - kind.reach * s < 0f && c[1] + kind.reach * s > 0f) for (k in 0..RIM) {
                val an = if (k == RIM) atan2(-dz, -dx) else k * TWO_PI / RIM; val px = x + cos(an) * rv; val pz = z + sin(an) * rv
                rot(qi, px - c[0], -c[1], pz - c[2], t); val lx = t[0] - bx[0] * s; val ly = t[1] - my; val lz = t[2] - bx[2] * s
                val gx = hx - abs(lx); val gy = hy - abs(ly); val gz = hz - abs(lz); if (gx <= 0f || gy <= 0f || gz <= 0f) continue
                // la face la moins enfoncée, si elle renvoie l'objet vers le haut ou vers le vide
                val m = if (gy < gx && gy < gz) 1 else if (gx < gz) 0 else 2; val sg = if ((if (m == 0) lx else if (m == 1) ly else lz) > 0f) -1f else 1f
                rot2(if (m == 0) sg else 0f, if (m == 1) sg else 0f, if (m == 2) sg else 0f); val nx = t[0]; val ny = t[1]; val nz = t[2]
                if (ny < 0.15f && nx * -cos(an) + nz * -sin(an) < 0.2f) continue
                contact(px, 0f, pz, nx, ny, nz, min(gx, min(gy, gz)), ny < 0.5f)
            }
        }
        for (it in 0 until 5) for (k in 0 until nc) {
            val p = k * 9; val ax = ct[p]; val ay = ct[p + 1]; val az = ct[p + 2]; val nx = ct[p + 3]; val ny = ct[p + 4]; val nz = ct[p + 5]
            var ux = vx[i] + wy[i] * az - wz[i] * ay; var uy = vy[i] + wz[i] * ax - wx[i] * az; var uz = vz[i] + wx[i] * ay - wy[i] * ax
            spin(ay * nz - az * ny, az * nx - ax * nz, ax * ny - ay * nx)
            val m = 1f + (u[1] * az - u[2] * ay) * nx + (u[2] * ax - u[0] * az) * ny + (u[0] * ay - u[1] * ax) * nz
            val was = ct[p + 8]; val now = max(0f, was + (ct[p + 6] + ct[p + 7] - (ux * nx + uy * ny + uz * nz)) / m); ct[p + 8] = now; push(i, ax, ay, az, nx, ny, nz, now - was)
            // frottement
            ux = vx[i] + wy[i] * az - wz[i] * ay; uy = vy[i] + wz[i] * ax - wx[i] * az; uz = vz[i] + wx[i] * ay - wy[i] * ax; val vn = ux * nx + uy * ny + uz * nz; ux -= vn * nx; uy -= vn * ny; uz -= vn * nz
            val l = sqrt(ux * ux + uy * uy + uz * uz); if (l > 1e-5f && now > 0f) { val fr = min(l / (m * 1.6f), 0.30f * now); push(i, ax, ay, az, -ux / l, -uy / l, -uz / l, fr) }
        }
        val damp = exp(-h * (if (nc > 0) 1.6f else 0.25f)); wx[i] *= damp; wy[i] *= damp; wz[i] *= damp; val vm = 5f * sqrt(g * max(rv, 0.3f)); val wm = 11f
        val sp = sqrt(vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i]); if (sp > vm) { val k = vm / sp; vx[i] *= k; vy[i] *= k; vz[i] *= k }
        val sw = sqrt(wx[i] * wx[i] + wy[i] * wy[i] + wz[i] * wz[i]); if (sw > wm) { val k = wm / sw; wx[i] *= k; wy[i] *= k; wz[i] *= k }
        c[0] += vx[i] * h; c[1] += vy[i] * h; c[2] += vz[i] * h
        if (!eatenNow && stuck > 0f) { val m = 6f * stuck * h; c[0] += dx * m; c[2] += dz * m }      // (et il glisse vers le milieu)
        // roulé là où le trou ne va pas : il revient en glissant (un déplacement, pas une poussée : le frottement l'annulerait)
        if (!eatenNow) { val p = town.keep(c[0], c[2], r); val ex = p[0] - c[0]; val ez = p[1] - c[2]; val e2 = sqrt(ex * ex + ez * ez); val far = e2 - 0.4f * rv; if (far > 0f) { val m = 0.5f * speed(rv) * min(1f, far / rv + 0.05f) * h / e2; c[0] += ex * m; c[2] += ez * m } }
        mul(wx[i] * h / 2f, wy[i] * h / 2f, wz[i] * h / 2f, 1f, q[q4], q[q4 + 1], q[q4 + 2], q[q4 + 3], q, q4)
        val l = 1f / sqrt(q[q4] * q[q4] + q[q4 + 1] * q[q4 + 1] + q[q4 + 2] * q[q4 + 2] + q[q4 + 3] * q[q4 + 3]); for (k in 0..3) { q[q4 + k] *= l; qi[k] = q[q4 + k] }
        rot(qi, 0f, ch, 0f, t); o.x[i] = c[0] - t[0]; o.y[i] = c[1] - t[1]; o.z[i] = c[2] - t[2]
        // avalé : son milieu est passé sous le bord
        val gone = d < rv
        if (!eatenNow && c[1] < -0.12f * rv - 0.10f * high && gone) swallow(i)
        if (eatenNow) { if (d > rv * 0.98f && c[1] < 0f) { val k = (d - rv * 0.98f) / d; o.x[i] += dx * k; o.z[i] += dz * k }; if (nc > 0) jam[i] += h * 0.8f; if (c[1] + 0.62f * high < -DEEP * rv) { o.state[i] = BallObjects.GONE; return true }; return false }
        // (renversé juste à côté, le bord le repousserait sans fin : il se coince aussi, plus lentement)
        val lying = up < 0.6f && d < 1.6f * rv
        if ((gone || lying) && r >= fit(i) * 0.999f && sp < 0.6f * sqrt(g * rv)) jam[i] += h * (if (gone) 0.9f else 0.45f) else jam[i] = max(0f, jam[i] - h)
        // de nouveau tranquille, loin du bord : il se repose, debout ou couché
        if (sp < 0.05f * sqrt(g * rv) + 0.02f && sw < 0.12f && d > rv + 0.2f * sh.wide * s) calm[i] += h else calm[i] = 0f
        if (calm[i] > 0.25f || c[1] < -DEEP * 2f * rv) {
            mode[i] = REST; o.y[i] = max(o.y[i], 0f).let { if (it < 0.03f * size(i)) 0f else it }; if (abs(q[q4]) + abs(q[q4 + 2]) < 0.05f) { o.yaw[i] = 2f * atan2(q[q4 + 1], q[q4 + 3]); q[q4] = 0f; q[q4 + 2] = 0f; val k = 1f / sqrt(q[q4 + 1] * q[q4 + 1] + q[q4 + 3] * q[q4 + 3]); q[q4 + 1] *= k; q[q4 + 3] *= k }
            link(i); return true
        }
        return false
    }
    /** t = rotation de l'objet appliquée à (a, b, d) ; [qi] est son inverse. */
    private fun rot2(a: Float, b: Float, d: Float) { qi[0] = -qi[0]; qi[1] = -qi[1]; qi[2] = -qi[2]; rot(qi, a, b, d, t); qi[0] = -qi[0]; qi[1] = -qi[1]; qi[2] = -qi[2] }

    private fun swallow(i: Int) {
        mode[i] = EATEN; jam[i] = 0f; order.add(i); val k = o.kind[i]; val sz = size(i); val rel = sz / r
        // il tournoie en tombant, les petits plus que les grands
        val w = 3.2f * (1f - 0.75f * min(1f, rel)); wx[i] += (rnd.nextFloat() - 0.5f) * 2f * w; wy[i] += (rnd.nextFloat() - 0.5f) * w; wz[i] += (rnd.nextFloat() - 0.5f) * 2f * w
        eaten++; lastBite = time; found[k] = (found[k] ?: 0) + 1; gulpV += min(2.6f, 0.4f + rel * 2.6f)
        if (level < town.steps.size) fill += (GAIN * rel.pow(1.3f) * pace()).coerceAtMost(0.30f)
        if (biggest < 0 || fit(i) > fit(biggest)) biggest = i
        val slot = town.rares.indexOf(i); val times = score.times; val gain = score.pick(fit(i) * 1.1f, rel, slot, i == finalIndex).toFloat()
        if (slot >= 0) emit(BallEvent.RARE, k, slot, gain); if (score.times > times) { emit(BallEvent.COMBO, c = score.times); if (score.times == ToyScore.TOP) rush = max(rush, RUSH) }
        if (k == quest) {
            questHave++; emit(BallEvent.QUEST_PICK, k, questHave, rel)
            if (questHave >= questN) { questsDone++; score.bonus(ToyScore.QUEST); emit(BallEvent.QUEST_DONE, k, questN); quest = -1; questWait = RUSH + 2.5f; rush = RUSH }
        } else if (rel > 0.05f) emit(BallEvent.PICK, k, found[k]!!, rel)
        if (i == finalIndex) { hint = -1; if (race) { beacon = false; emit(BallEvent.CROWN, k, 0, gain) } else doneIn = 1.1f }
    }

    // ------------------------------------------------------------------ la vie de la ville
    private fun life(dt: Float) {
        for (i in 0 until n) {
            if (o.state[i] != BallObjects.WORLD) continue
            if (o.wob[i] != 0f || o.wobV[i] != 0f) { o.wobV[i] += (-o.wob[i] * 260f - o.wobV[i] * 7f) * dt; o.wob[i] += o.wobV[i] * dt; if (abs(o.wob[i]) < 1e-3f && abs(o.wobV[i]) < 1e-2f) { o.wob[i] = 0f; o.wobV[i] = 0f } }
            if (o.hop[i] > 0f) o.hop[i] -= dt * 1.7f
            if (mode[i] != REST || !HoleKinds.ALL[o.kind[i]].hop || abs(q[i * 4]) + abs(q[i * 4 + 2]) > 0.05f) continue
            val ex = x - o.x[i]; val ez = z - o.z[i]; val d2 = ex * ex + ez * ez; val sees = 5f * r + 5f * HoleKinds.ALL[o.kind[i]].size
            if (d2 < sees * sees) {     // l'animal regarde le trou arriver
                var a = atan2(ex, ez) - o.yaw[i]; while (a > PI_F) a -= TWO_PI; while (a < -PI_F) a += TWO_PI
                o.yaw[i] += a * (1f - exp(-dt * 3f)); if (o.hop[i] <= 0f && rnd.nextFloat() < dt * 0.5f) o.hop[i] = 1f
            } else if (o.hop[i] <= 0f && rnd.nextFloat() < dt * 0.06f) { o.hop[i] = 1f; o.yaw[i] += (rnd.nextFloat() - 0.5f) * 1.5f }
        }
    }
    private fun laps(dt: Float) {
        for (i in movers) {
            val rr = o.lapR[i]; val dir = if (o.lapV[i] > 0f) 1f else -1f; var stop = false
            for (j in movers) if (j != i && o.lapR[j] == rr) { var a = (o.lapA[j] - o.lapA[i]) * dir; while (a < 0f) a += TWO_PI; while (a > TWO_PI) a -= TWO_PI; if (a * rr < 6.8f) stop = true }
            o.lapS[i] += ((if (stop) 0f else abs(o.lapV[i])) - o.lapS[i]) * (1f - exp(-dt * 3f)); o.lapA[i] += dir * o.lapS[i] * dt / rr
            o.x[i] = town.lapX + cos(o.lapA[i]) * rr; o.z[i] = town.lapZ + sin(o.lapA[i]) * rr; o.yaw[i] = atan2(-sin(o.lapA[i]) * dir, cos(o.lapA[i]) * dir)
        }
    }

    private fun quests(dt: Float) {
        if (quest >= 0) { if (HoleKinds.ALL[quest].size < 0.10f * r) { quest = -1; questWait = 1f }; return }
        if (beacon || race) return
        questWait -= dt; if (questWait > 0f) return
        val cnt = IntArray(HoleKinds.ALL.size); val lim = 10f * r + 2f
        for (i in 0 until n) if (world(i)) { val s = size(i); if (s > 0.22f * r && fit(i) <= r) { val ex = o.x[i] - x; val ez = o.z[i] - z; if (ex * ex + ez * ez < lim * lim) cnt[o.kind[i]]++ } }
        var best = -1; var score = 0f
        for (k in cnt.indices) if (cnt[k] >= 4 && HoleKinds.ALL[k].word.isNotEmpty()) { val s = min(cnt[k], 9) * (0.6f + rnd.nextFloat()) * (if (found.containsKey(k)) 0.8f else 1.3f); if (s > score) { score = s; best = k } }
        if (best < 0) { questWait = 1.5f; return }
        quest = best; questHave = 0; questN = min(questMax, if (cnt[best] >= 7) 5 else 3); if (questMax > 5 && cnt[best] >= 12) questN = questMax
        emit(BallEvent.QUEST, best, questN)
    }

    private fun point(dt: Float) { hintT -= dt; if (hint < 0 || !world(hint) || hintT <= 0f) { hint = nearest(); hintT = 2.5f } }
    /** Le meilleur objet à montrer : à la taille du trou, assez gros pour compter, le plus près possible. */
    fun nearest(): Int {
        if (beacon) return if (finalIndex >= 0 && world(finalIndex)) finalIndex else -1
        var best = -1; var bd = 1e9f
        for (i in 0 until n) if (world(i)) {
            val s = size(i); if (fit(i) > r || s < 0.2f * r) continue
            val ex = midX(i) - x; val ez = midZ(i) - z; val d = sqrt(ex * ex + ez * ez) / (0.4f + s / r) * (if (o.kind[i] == quest) 0.45f else 1f); if (d < bd) { bd = d; best = i }
        }
        return best
    }
}
