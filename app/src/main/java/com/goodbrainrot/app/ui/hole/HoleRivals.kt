package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.ui.ball.BallObjects
import com.goodbrainrot.app.ui.ball.TWO_PI
import com.goodbrainrot.app.ui.ball.mul
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Un petit trou rival. [slot] : son rang, donc sa couleur ; [cap] : la taille qu'il ne dépasse jamais. */
internal class Rival(val slot: Int, val cap: Float) {
    var x = 0f; var z = 0f; var vx = 0f; var vz = 0f
    /** Rayon, et rayon montré, qui le rejoint en souplesse. */
    var r = 0f; var rv = 0f
    /** L'enfant est plus gros : on peut l'avaler (son bord tremble, il s'éloigne un peu). */
    var prey = false
    /** Avalé, et depuis combien de temps (s) ; [fromX], [fromZ] : là où il était. */
    var out = false; var since = 0f
    /** Ce qu'il a volé, dans l'ordre ; tout revient à qui l'avale. */
    val belly = ArrayList<Int>()
    /** Ce qui est en train d'y tomber. */
    val drops = ArrayList<Int>()
    var goalX = 0f; var goalZ = 0f; var goalT = 0f; var full = 0f
    /** Là où il a choisi son dernier but. */
    var lastX = 1e4f; var lastZ = 1e4f
    /** Acculé au bord du lieu en s'éloignant, il file le long du bord pendant ce temps (s). */
    var edge = 0f
    /** Le trou qui reste ouvert : avalé, il se referme aussitôt. */
    val open: Float get() = if (out) rv * (1f - since / CLOSE).coerceAtLeast(0f) else rv
    companion object { const val CLOSE = 0.22f; /** Durée du vol de son anneau jusque dans le trou de l'enfant (s). */ const val HOOP = 0.85f }
}

// ===========================================================================
// « Le trou gourmand » — les petits trous rivaux. Ils se promènent près de l'enfant, volent ce qui est à leur taille et
// grandissent un peu. Ils ne lui font jamais rien : trop petit pour les avaler, il les pousse devant lui. Dès qu'il est
// plus gros, il les avale, et tout ce qu'ils avaient volé lui revient. Le monument, les trouvailles et ce qu'il faut pour finir la
// collecte en cours ne se volent pas : les rivaux les contournent.
// ===========================================================================
internal class HoleRivals(private val sim: HoleSim, private val rules: AgeRules.Rivals, seed: Int) {
    companion object {
        /** L'enfant avale un rival quand il est plus gros que lui d'autant ; en dessous de [KEEP], il ne peut plus. */
        const val PREY = 1.12f; const val KEEP = 1.04f
        /** Écart gardé entre deux trous, en somme de leurs rayons : leurs bords ne se touchent pas. */
        const val APART = 1.24f
    }
    private val rnd = Random(seed); private val o = sim.o; private val town = sim.town
    private val moveX = FloatArray(o.n); private val moveZ = FloatArray(o.n); private val age = FloatArray(o.n)
    val all = List(rules.levels.size) { k -> Rival(k, 0.80f * town.radii[rules.levels[k]]) }

    init { for (v in all) place(v) }

    /** Au départ : pas trop près de l'enfant, et sous rien de grand. */
    private fun place(v: Rival) {
        v.r = town.radii[0] * rules.start; v.rv = v.r; var best = -1f
        for (k in 0 until 60) {
            val a = rnd.nextFloat() * TWO_PI; val d = 2.4f + 1.5f * v.slot + 1.6f * rnd.nextFloat(); val x = town.startX + cos(a) * d; val z = town.startZ + sin(a) * d; if (!inside(x, z, v.rv)) continue
            var room = 3f; for (i in 0 until o.n) if (o.state[i] == BallObjects.WORLD && (sim.fit(i) > v.r || refuse(i))) room = min(room, sim.footGap(i, x, z) - v.rv)
            for (w in all) if (w.slot < v.slot) room = min(room, dist(x - w.x, z - w.z) - 2f)
            if (room > best || best < 0f) { best = max(0f, room); v.x = x; v.z = z }; if (room > 0.4f) break
        }
        if (best < 0f) { val p = town.keep(town.startX, town.startZ, v.rv); v.x = p[0]; v.z = p[1]; free(v, sim.x, sim.z, 9f, 2.4f) }
        v.goalX = v.x; v.goalZ = v.z
    }
    private fun dist(a: Float, b: Float) = sqrt(a * a + b * b)
    private fun inside(x: Float, z: Float, r: Float): Boolean { val p = town.keep(x, z, r); return abs(p[0] - x) + abs(p[1] - z) < 1e-3f }

    /** Ce qu'aucun rival ne prend : le monument, les trouvailles, et la collecte en cours quand il n'en reste plus beaucoup. */
    fun refuse(i: Int): Boolean {
        if (i == sim.finalIndex || town.rares.contains(i)) return true
        if (o.kind[i] != sim.quest) return false
        var left = 0; for (j in 0 until o.n) if (o.kind[j] == sim.quest && sim.world(j)) left++
        return left < sim.questN - sim.questHave + 3
    }

    fun step(dt: Float) {
        for (v in all) {
            if (v.out) { v.since += dt; continue }
            v.rv += (v.r - v.rv) * (1f - exp(-dt * 6f)); val big = min(sim.r, sim.rv); v.prey = big > v.r * (if (v.prey) KEEP else PREY)
            // il grandit avec l'enfant jusqu'à sa taille finale : les rivaux se laissent avaler l'un après l'autre, pas tous d'un coup
            if (v.belly.isNotEmpty()) v.r += max(0f, top(v) - v.r) * (1f - exp(-dt * rules.grow))
            val x0 = v.x; val z0 = v.z; think(v, dt); eat(v)
            for (w in all) if (w !== v && !w.out) free(v, w.x, w.z, APART * (v.rv + w.rv), 4f * HoleSim.speed(v.rv) * dt)
            // il ne passe jamais sous l'enfant : trop gros pour être avalé, il recule devant lui
            if (!v.prey) free(v, sim.x, sim.z, APART * (v.rv + sim.rv), 3f * (HoleSim.speed(v.rv) + HoleSim.speed(sim.rv)) * dt)
            fall(v, v.x - x0, v.z - z0, dt)
            if (v.prey && !sim.ending && dist(v.x - sim.x, v.z - sim.z) < 1.02f * sim.rv + 0.6f * v.rv) { v.out = true; v.since = 0f; for (i in v.drops) o.state[i] = BallObjects.GONE; v.drops.clear(); sim.gobble(v) }
        }
    }

    /** Écarte [v] du point ([cx], [cz]) jusqu'à [gap], d'au plus [most] à la fois, en glissant le long du bord du lieu s'il le faut. */
    private fun free(v: Rival, cx: Float, cz: Float, gap: Float, most: Float) {
        val dx = v.x - cx; val dz = v.z - cz; val d = dist(dx, dz); if (d >= gap) return
        val a0 = if (d > 1e-4f) atan2(dz, dx) else v.slot * 2f; val to = min(gap, d + most)
        for (k in 0..78) for (s in 0..1) { val a = a0 + (if (s == 0) k else -k) * 0.04f; val x = cx + cos(a) * to; val z = cz + sin(a) * to; if (inside(x, z, v.rv)) { v.x = x; v.z = z; return } }
    }

    private fun think(v: Rival, dt: Float) {
        v.goalT -= dt; v.full = max(0f, v.full - dt); val dx = v.x - sim.x; val dz = v.z - sim.z; val d = dist(dx, dz).coerceAtLeast(1e-3f); var ax: Float; var az: Float
        if (v.prey && d < 5f * sim.rv + v.rv) {
            // il s'éloigne en zigzag, toujours bien moins vite que l'enfant
            val f = rules.flee * HoleSim.speed(sim.rv); v.edge -= dt; val w = if (v.edge > 0f) (if (v.slot == 1) -2f else 2f) else 0.5f * sin(sim.time * 5f + v.slot * 2f); ax = (dx - dz * w) / d * f; az = (dz + dx * w) / d * f; v.goalT = 0f
        } else {
            if (v.goalT <= 0f || dist(v.goalX - v.x, v.goalZ - v.z) < 0.25f * v.rv) choose(v)
            val ex = v.goalX - v.x; val ez = v.goalZ - v.z; val e = dist(ex, ez).coerceAtLeast(1e-3f); val f = rules.pace * HoleSim.speed(v.rv) * (if (v.full > 0f) 0.45f else 1f) * min(1f, e / (0.4f * v.rv)); ax = ex / e * f; az = ez / e * f
        }
        val k = 1f - exp(-dt * 5f); v.vx += (ax - v.vx) * k; v.vz += (az - v.vz) * k; val nx = v.x + v.vx * dt; val nz = v.z + v.vz * dt; val p = town.keep(nx, nz, v.rv); if (abs(p[0] - nx) + abs(p[1] - nz) > 1e-5f) v.edge = 1.5f; v.x = p[0]; v.z = p[1]
    }

    /** Le prochain objet à voler : à sa taille, pas trop loin, et là où l'enfant peut le voir faire. */
    private fun choose(v: Rival) {
        var best = 1e9f; v.goalT = 2f + 1.5f * rnd.nextFloat(); val near = 3.5f * sim.rv; val far = 7f * sim.rv + 1f; val a = rnd.nextFloat() * TWO_PI
        v.goalX = sim.x + cos(a) * (near + far) / 2f; v.goalZ = sim.z + sin(a) * (near + far) / 2f
        // (il n'a pas avancé depuis son dernier choix, retenu par un obstacle : il part ailleurs)
        val held = dist(v.x - v.lastX, v.z - v.lastZ) < 0.3f * v.rv; v.lastX = v.x; v.lastZ = v.z; if (held) return
        for (i in 0 until o.n) {
            if (!sim.world(i) || sim.mode[i] != HoleSim.REST || o.lapR[i] > 0f) continue; val s = sim.size(i); if (s < 0.22f * v.r || sim.fit(i) > v.r) continue
            val d = dist(o.x[i] - v.x, o.z[i] - v.z); val c = dist(o.x[i] - sim.x, o.z[i] - sim.z); val k = (d + 0.5f * v.r) / (0.4f + s / v.r) * (0.7f + 0.6f * rnd.nextFloat()) * (if (c < near) 3f - 2f * c / near else 1f) + max(0f, c - far) * 1.5f
            if (k < best && !refuse(i)) { best = k; v.goalX = o.x[i]; v.goalZ = o.z[i] }
        }
    }

    /** La taille qui lui est permise : jamais beaucoup plus grand que l'enfant, jamais plus que [Rival.cap]. */
    private fun top(v: Rival) = min(min(v.cap, 1.15f * town.radii[sim.level]), rules.lead * town.radii[min(sim.level + 1, town.radii.size - 1)])

    // ------------------------------------------------------------------ ce qui y tombe
    private fun eat(v: Rival) = sim.sweep(v.x, v.z, v.rv) { look(v, it) }
    private fun look(v: Rival, i: Int): Boolean {
        if (o.state[i] != BallObjects.WORLD || sim.mode[i] != HoleSim.REST) return false
        val far = v.rv * 1.1f + HoleKinds.ALL[o.kind[i]].reach * o.scale[i]; val dx = o.x[i] - v.x; val dz = o.z[i] - v.z; if (dx * dx + dz * dz > far * far) return false
        val q4 = i * 4; val flat = abs(sim.q[q4]) + abs(sim.q[q4 + 2]) > 0.05f; val gap = if (flat) max(0f, dist(sim.midX(i) - v.x, sim.midZ(i) - v.z) - 0.3f * sim.size(i)) else sim.footGap(i, v.x, v.z); if (gap >= v.rv * 1.1f) return false
        if (refuse(i)) { free(v, o.x[i], o.z[i], dist(dx, dz) + 1.1f * v.rv - gap, 2f * HoleSim.speed(v.rv) / 60f); return false }
        if (v.r < sim.fit(i) * 0.999f) { if (gap < v.rv) sim.tease(i, v); return false }
        if (gap >= 0.8f * v.rv) return false
        sim.mode[i] = HoleSim.EATEN; v.belly.add(i); v.drops.add(i); moveX[i] = 0f; moveZ[i] = 0f; age[i] = 0f; o.lapR[i] = 0f; o.hop[i] = 0f
        if (!flat) { val a = o.yaw[i] / 2f; sim.q[q4] = 0f; sim.q[q4 + 1] = sin(a); sim.q[q4 + 2] = 0f; sim.q[q4 + 3] = cos(a) }
        // une bouchée le fait grandir un peu
        val rel = sim.size(i) / v.r; v.r += max(0f, top(v) - v.r) * min(0.20f, 0.03f + 0.20f * rel); v.full = 0.25f + 0.5f * min(1f, rel)
        return true
    }
    /** Il bascule vers le milieu, glisse sur le bord et tombe en tournant (un mouvement simple : personne ne le touche). */
    private fun fall(v: Rival, gx: Float, gz: Float, dt: Float) {
        val g = HoleSim.gravity(v.rv)
        for (j in v.drops.size - 1 downTo 0) {
            val i = v.drops[j]; val q4 = i * 4; val s = sim.size(i); val h = HoleKinds.shapes[o.kind[i]].h * o.scale[i]; age[i] += dt; val inX = o.y[i] < 0f; if (inX) { o.x[i] += gx; o.z[i] += gz }
            val dx = v.x - o.x[i]; val dz = v.z - o.z[i]; val d = dist(dx, dz).coerceAtLeast(1e-4f); val room = max(0.12f * v.rv, v.rv - 0.55f * s); val pull = 1.1f * g * dt * min(1f, d / (0.4f * v.rv)); val damp = exp(-dt * 2.5f)
            moveX[i] = (moveX[i] + dx / d * pull) * damp; moveZ[i] = (moveZ[i] + dz / d * pull) * damp; sim.drop(i, if (inX || d < room || age[i] > 0.7f) g else 0f, dt)
            o.x[i] += moveX[i] * dt; o.z[i] += moveZ[i] * dt
            if (o.y[i] < 0f) { val ex = o.x[i] - v.x; val ez = o.z[i] - v.z; val e = dist(ex, ez); if (e > room) { val k = 1f - exp(-dt * 14f); o.x[i] -= ex / e * (e - room) * k; o.z[i] -= ez / e * (e - room) * k } }
            // il se penche autour de son pied
            val w = 2.4f * sqrt(g / max(h, s)) * min(1f, age[i] * 4f) * dt / 2f * min(1f, 0.3f + d / (0.5f * v.rv)); mul(dz / d * w, 0f, -dx / d * w, 1f, sim.q[q4], sim.q[q4 + 1], sim.q[q4 + 2], sim.q[q4 + 3], sim.q, q4)
            var l = 0f; for (k in 0..3) l += sim.q[q4 + k] * sim.q[q4 + k]; l = 1f / sqrt(l); for (k in 0..3) sim.q[q4 + k] *= l
            if (o.y[i] + max(h, s) < -HoleSim.DEEP * v.rv || age[i] > 4f) { o.state[i] = BallObjects.GONE; v.drops.removeAt(j) }
        }
    }
}
