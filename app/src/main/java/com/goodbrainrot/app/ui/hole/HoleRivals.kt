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
    /** Son quartier : là où il commence et grandit, loin de l'enfant. */
    var homeX = 0f; var homeZ = 0f
    /** Le trou qui reste ouvert : avalé, il se referme aussitôt. */
    val open: Float get() = if (out) rv * (1f - since / CLOSE).coerceAtLeast(0f) else rv
    companion object { const val CLOSE = 0.22f; /** Ses pierres s'arrachent une à une et tournent jusque dans le trou de l'enfant, pendant ce temps (s). */ const val TEAR = 1.05f }
}

// ===========================================================================
// « Le trou gourmand » — les petits trous rivaux. Chacun commence dans son quartier, loin de l'enfant et des autres, là où il y
// a de quoi grandir ; il vole ce qui est à sa taille, puis vient rôder près de l'enfant quand celui-ci approche de sa taille. Ils ne lui font jamais rien : trop petit pour les avaler, il les pousse devant lui. Dès qu'il est
// plus gros, il les avale, et tout ce qu'ils avaient volé lui revient. Le monument, les trouvailles et ce qu'il faut pour finir la
// collecte en cours ne se volent pas : les rivaux les contournent.
// ===========================================================================
internal class HoleRivals(private val sim: HoleSim, private val rules: AgeRules.Rivals, seed: Int, private val demo: Boolean = false) {
    companion object {
        /** L'enfant avale un rival quand il est plus gros que lui d'autant ; en dessous de [KEEP], il ne peut plus. */
        const val PREY = 1.12f; const val KEEP = 1.04f
        /** Écart gardé entre deux trous, en somme de leurs rayons : leurs bords ne se touchent pas. */
        const val APART = 1.24f
        /** Au départ : au moins si loin de l'enfant, et si loin d'un autre rival. */
        const val AWAY = 19f; const val SPREAD = 15f; /** Et pas plus loin que cela : on finit par le rencontrer. */ const val FAR = 38f
        /** Derrière le menu : de quel côté de l'enfant se tient chacun. */
        private val SIDES = floatArrayOf(0.35f, 2.65f, -1.75f)
        /** Son quartier, tant qu'il ne cherche pas l'enfant. */
        const val QUARTER = 11f
    }
    private val rnd = Random(seed); private val o = sim.o; private val town = sim.town
    private val moveX = FloatArray(o.n); private val moveZ = FloatArray(o.n); private val age = FloatArray(o.n)
    val all = List(rules.levels.size) { k -> Rival(k, 0.80f * town.radii[rules.levels[k]]) }

    init { for (v in all) if (demo) show(v) else place(v) }
    /** Derrière le menu, quand on joue tout seul : ils ne sont pas là. */
    @Volatile var away = false
    private var gone = false
    /** Combien de rivaux restent à avaler. */
    val left: Int get() = all.count { !it.out }

    /** Derrière le menu : tout près du trou, déjà grands, et personne n'avale personne. */
    private fun show(v: Rival) {
        v.r = (0.66f - 0.09f * v.slot) * sim.r; v.rv = v.r; val a = SIDES[v.slot % 3]; val d = 2.1f * sim.r; val p = town.keep(sim.x + cos(a) * d, sim.z + sin(a) * d, v.rv); v.x = p[0]; v.z = p[1]; v.goalX = v.x; v.goalZ = v.z; v.homeX = v.x; v.homeZ = v.z
    }

    /** Ce qu'un petit trou de rayon [r] trouve à manger autour de ([x], [z]) : tout de suite, et après quelques bouchées. */
    fun food(x: Float, z: Float, r: Float): Float {
        var now = 0; var soon = 0; val more = town.radii[2]
        for (i in 0 until o.n) { if (o.state[i] != BallObjects.WORLD || o.lapR[i] > 0f) continue; val f = sim.fit(i); if (f > more) continue; val d = dist(sim.homeX[i] - x, sim.homeZ[i] - z); if (d > 12f || refuse(i)) continue; if (f <= r && d < 9f) now++ else soon++ }
        return min(now, 16) + 0.5f * min(soon, 16)
    }

    /** Au départ : loin de l'enfant et des autres, sous rien de grand, et là où il y a le plus à manger. */
    private fun place(v: Rival) {
        v.r = town.radii[0] * rules.start; v.rv = v.r; var best = -1f; var far = 1f
        while (best < 0f && far > 0.3f) {
            // (les jardins semés pour eux d'abord, puis partout ailleurs)
            for (k in 0 until 400) {
                val a = rnd.nextFloat() * TWO_PI; val n = town.nests.getOrNull(k % 4).takeIf { k < 160 }; val d = if (n != null) 1.4f * rnd.nextFloat() else town.radius * sqrt(rnd.nextFloat()); val x = (n?.get(0) ?: 0f) + cos(a) * d; val z = (n?.get(1) ?: 0f) + sin(a) * d
                val off = dist(x - town.startX, z - town.startZ); if (off < AWAY * far || off > FAR / far || all.any { it.slot < v.slot && dist(x - it.x, z - it.z) < SPREAD * far } || !inside(x, z, 2f * v.rv)) continue
                var room = 3f; for (i in 0 until o.n) if (o.state[i] == BallObjects.WORLD && (sim.fit(i) > v.r || refuse(i))) { room = min(room, sim.footGap(i, x, z) - v.rv); if (room < 0.3f) break }
                if (room < 0.3f) continue; val k1 = food(x, z, v.r); if (k1 > best) { best = k1; v.x = x; v.z = z }
            }
            far *= 0.85f
        }
        if (best < 0f) { val p = town.keep(-town.startX, -town.startZ, v.rv); v.x = p[0]; v.z = p[1]; free(v, sim.x, sim.z, 9f, 2.4f) }
        v.homeX = v.x; v.homeZ = v.z; v.goalX = v.x; v.goalZ = v.z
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
        if (away) { gone = true; return }
        if (gone) { gone = false; for (v in all) show(v) }
        for (v in all) {
            if (v.out) { v.since += dt; continue }
            v.rv += (v.r - v.rv) * (1f - exp(-dt * 6f)); val big = min(sim.r, sim.rv); v.prey = !demo && big > v.r * (if (v.prey) KEEP else PREY)
            // il grandit avec l'enfant jusqu'à sa taille finale : les rivaux se laissent avaler l'un après l'autre, pas tous d'un coup
            if (v.belly.isNotEmpty() && !demo) v.r += max(0f, top(v) - v.r) * (1f - exp(-dt * rules.grow))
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
        if (demo) {
            // derrière le menu, ils l'accompagnent, chacun de son côté, et avalent ce qu'ils trouvent au passage
            val a = SIDES[v.slot % 3] + 0.3f * sin(sim.time * 0.7f + v.slot * 2f); val q = sim.rv * (2.1f + 0.25f * sin(sim.time * 0.9f + v.slot)); val ex = sim.x + cos(a) * q - v.x; val ez = sim.z + sin(a) * q - v.z; val e = dist(ex, ez).coerceAtLeast(1e-3f); val f = 1.1f * HoleSim.speed(sim.rv) * min(1f, e / sim.rv); ax = ex / e * f; az = ez / e * f
        } else if (v.prey && d < 5f * sim.rv + v.rv) {
            // il s'éloigne en zigzag, toujours bien moins vite que l'enfant
            val f = rules.flee * HoleSim.speed(sim.rv); v.edge -= dt; val w = if (v.edge > 0f) (if (v.slot == 1) -2f else 2f) else 0.5f * sin(sim.time * 5f + v.slot * 2f); ax = (dx - dz * w) / d * f; az = (dz + dx * w) / d * f; v.goalT = 0f
        } else {
            if (v.goalT <= 0f || dist(v.goalX - v.x, v.goalZ - v.z) < 0.25f * v.rv) choose(v)
            val ex = v.goalX - v.x; val ez = v.goalZ - v.z; val e = dist(ex, ez).coerceAtLeast(1e-3f); val f = rules.pace * HoleSim.speed(v.rv) * (if (v.full > 0f) 0.45f else 1f) * min(1f, e / (0.4f * v.rv)); ax = ex / e * f; az = ez / e * f
        }
        val k = 1f - exp(-dt * 5f); v.vx += (ax - v.vx) * k; v.vz += (az - v.vz) * k; val nx = v.x + v.vx * dt; val nz = v.z + v.vz * dt; val p = town.keep(nx, nz, v.rv); if (abs(p[0] - nx) + abs(p[1] - nz) > 1e-5f) v.edge = 1.5f; v.x = p[0]; v.z = p[1]
    }

    /** Tant que l'enfant est loin de pouvoir l'avaler, il reste dans son quartier ; ensuite, il vient rôder près de lui. */
    fun settled(v: Rival) = sim.level < max(1, rules.levels[v.slot] - 1)
    /** Le prochain objet à voler, à sa taille : dans son quartier d'abord, puis là où l'enfant peut le voir faire. */
    private fun choose(v: Rival) {
        val own = settled(v); val mx = if (own) v.homeX else sim.x; val mz = if (own) v.homeZ else sim.z
        var best = 1e9f; v.goalT = 2f + 1.5f * rnd.nextFloat(); val near = if (own) 0f else 3.5f * sim.rv; val far = if (own) QUARTER else 7f * sim.rv + 1f; val a = rnd.nextFloat() * TWO_PI
        v.goalX = mx + cos(a) * (near + far) / 2f; v.goalZ = mz + sin(a) * (near + far) / 2f
        // (il n'a pas avancé depuis son dernier choix, retenu par un obstacle : il part ailleurs)
        val held = dist(v.x - v.lastX, v.z - v.lastZ) < 0.3f * v.rv; v.lastX = v.x; v.lastZ = v.z; if (held) { val d = 2f + 3f * rnd.nextFloat(); v.goalX = v.x + cos(a) * d; v.goalZ = v.z + sin(a) * d; v.goalT = 1.1f; return }
        for (i in 0 until o.n) {
            if (!sim.world(i) || sim.mode[i] != HoleSim.REST || o.lapR[i] > 0f) continue; val s = sim.size(i); if (s < 0.22f * v.r || sim.fit(i) > v.r) continue
            val d = dist(o.x[i] - v.x, o.z[i] - v.z); val c = dist(o.x[i] - mx, o.z[i] - mz); val k = (d + 0.5f * v.r) / (0.4f + s / v.r) * (0.7f + 0.6f * rnd.nextFloat()) * (if (c < near) 3f - 2f * c / near else 1f) + max(0f, c - far) * 1.5f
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
        val rel = sim.size(i) / v.r; if (!demo) v.r += max(0f, top(v) - v.r) * min(0.20f, 0.03f + 0.20f * rel); v.full = 0.25f + 0.5f * min(1f, rel)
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
