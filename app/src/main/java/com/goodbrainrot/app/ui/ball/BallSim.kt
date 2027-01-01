package com.goodbrainrot.app.ui.ball

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// La boule qui ramasse tout — les règles et la physique (calcul pur, sans Android : BallSimTest y joue tout seul).
//
// La boule roule vers le doigt. Ce qui est à sa taille se colle, ce qui est trop grand la fait rebondir doucement et
// tremblote comme de la gelée : on ne perd jamais rien. Un élastique discret ([pace]) aide celui qui traîne et retient celui
// qui fonce, pour qu'une partie dure d'une à trois minutes pour tout le monde.
// ===========================================================================

internal class BallObjects(cap: Int) {
    var n = 0
    val kind = IntArray(cap); val tint = IntArray(cap); val state = ByteArray(cap)
    val x = FloatArray(cap); val y = FloatArray(cap); val z = FloatArray(cap); val yaw = FloatArray(cap); val scale = FloatArray(cap)
    /** Gelée : étirement en hauteur et sa vitesse ; saut en cours (s, <= 0 : au sol). */
    val wob = FloatArray(cap); val wobV = FloatArray(cap); val hop = FloatArray(cap)
    /** Ronde (voitures, train) : rayon du cercle, vitesse signée, angle ; 0 = immobile. */
    val lapR = FloatArray(cap); val lapV = FloatArray(cap); val lapA = FloatArray(cap); val lapS = FloatArray(cap)
    // collé : direction depuis le centre, hauteur du pied par rapport à la surface, orientation, et le trajet du collage
    val dx = FloatArray(cap); val dy = FloatArray(cap); val dz = FloatArray(cap); val off = FloatArray(cap)
    val q = FloatArray(cap * 4); val sx = FloatArray(cap); val sy = FloatArray(cap); val sz = FloatArray(cap); val sq = FloatArray(cap * 4); val t = FloatArray(cap)
    val next = IntArray(cap)

    fun add(k: BallKind, px: Float, pz: Float, ang: Float, s: Float, tintRgb: Int, py: Float = 0f): Int {
        if (n >= kind.size) return -1
        val i = n++; kind[i] = k.index; x[i] = px; y[i] = py; z[i] = pz; yaw[i] = ang; scale[i] = s; tint[i] = tintRgb; state[i] = if (k.deco) DECO else WORLD
        return i
    }
    companion object { const val WORLD: Byte = 0; const val STUCK: Byte = 1; const val GONE: Byte = 2; const val DECO: Byte = 3 }
}

/** Ce que la partie raconte à l'écran (sons, voix, affichage). */
internal class BallEvent(val type: Int, val kind: Int = -1, val n: Int = 0, val v: Float = 0f) {
    companion object { const val PICK = 0; const val BUMP = 1; const val STEP = 2; const val QUEST = 3; const val QUEST_PICK = 4; const val QUEST_DONE = 5; const val BEACON = 6; const val FINISH = 7
        /** Une trouvaille ([n] : son rang, [v] : les points gagnés) ; un cran de plus à la chaîne ([n]) ; les dix dernières secondes ; une seconde de moins ([n] : ce qu'il reste) ; le monument, en course. */
        const val RARE = 8; const val COMBO = 9; const val LAST = 10; const val TICK = 11; const val CROWN = 12
        /** « Le trou gourmand » : un rival avalé ([n] : son rang). */
        const val RIVAL = 13 }
}

internal class BallSim(val town: BallTown, private val questMax: Int = 5, seed: Int = 7, val race: Boolean = false) {
    companion object {
        const val START_R = 0.16f
        /** Durée visée d'une partie (s) : la courbe de taille que suit l'élastique. */
        const val PACE_T = 105f
        /** Durée de l'aimant (s). */
        const val RUSH = 6f
        const val CELL = 4f; const val GRID = 40
        const val STICK_T = 0.34f
        private const val CLEAR = 1e9f
        fun speed(r: Float) = 0.75f + 3.7f * r.pow(0.80f)
    }
    val o = town.objects()
    val score = ToyScore(race); private var crowned = false
    private val rnd = Random(seed)
    var x = town.startX; var z = town.startZ; var y = START_R; var vx = 0f; var vz = 0f
    /** Taille vraie (elle décide de ce qui se colle) et taille affichée, qui la suit en souplesse. */
    var r = START_R; var rv = START_R; private var rvV = 0f
    /** Orientation de la boule (x, y, z, w). */
    val q = floatArrayOf(0f, 0f, 0f, 1f)
    var yaw = town.startYaw; var squash = 0f; private var squashV = 0f
    var time = 0f; var stuck = 0; private var lift = 0f
    var done = false; private var doneIn = -1f
    /** Commande : droite / haut de l'écran, longueur 0..1. */
    @Volatile var inX = 0f; @Volatile var inY = 0f
    /** Rayon de la boule qu'il faut pour chaque étape de l'échelle (voir [BallTown.steps]) ; [step] = la prochaine. */
    var step = 0
    // défi à compter
    /** L'aimant : quelques secondes où tout colle plus facilement et où la boule file. Il récompense une collecte finie. */
    var rush = 0f; private set
    var quest = -1; var questN = 0; var questHave = 0; var questsDone = 0; private var questWait = 5f
    /** L'objet final est à portée : on le signale par une colonne de lumière. */
    var beacon = false; private var beaconT = 0f
    var finalIndex = -1
    /** Objet à aller chercher quand l'enfant hésite (-1 : rien à montrer). */
    var hint = -1; private var hintT = 0f; private var lastPick = 0f
    val found = LinkedHashMap<Int, Int>()
    var biggest = -1
    private val events = ArrayDeque<BallEvent>()
    private val head = IntArray(GRID * GRID) { -1 }
    private val movers = ArrayList<Int>()
    private val recent = IntArray(48) { -1 }; private var recentAt = 0
    private val tq = FloatArray(4); private val tv = FloatArray(3)

    init {
        for (i in 0 until o.n) {
            if (o.state[i] != BallObjects.WORLD) continue
            if (BallKinds.ALL[o.kind[i]].id == town.finalKind) finalIndex = i
            if (o.lapR[i] > 0f) movers.add(i) else { val c = cell(o.x[i], o.z[i]); o.next[i] = head[c]; head[c] = i }
        }
    }

    private fun cx(v: Float) = ((v / CELL) + GRID / 2f).toInt().coerceIn(0, GRID - 1)
    private fun cell(px: Float, pz: Float) = cx(pz) * GRID + cx(px)
    private fun emit(e: BallEvent) { synchronized(events) { if (events.size < 200) events.addLast(e) } }
    fun poll(): BallEvent? = synchronized(events) { events.removeFirstOrNull() }

    /** L'élastique : gain de taille par rapport au rythme prévu. */
    private fun pace(): Float {
        val want = ln(START_R) + ln(town.endR / START_R) * min(1f, time / PACE_T)
        // (en course, il aide moins : on y gagne à être habile)
        return if (race) exp(((want - ln(r)) * 1.0f).coerceIn(-0.35f, 1.0f)) else exp(((want - ln(r)) * 1.5f).coerceIn(-0.8f, 1.1f))
    }

    fun need(i: Int) = BallKinds.ALL[o.kind[i]].need * o.scale[i]
    fun size(i: Int) = BallKinds.ALL[o.kind[i]].size * o.scale[i]

    /** Rien ne colle depuis longtemps (coincé, égaré) : la boule devient de plus en plus collante, tout finit par venir. */
    private fun grip() = r * (if (rush > 0f) 1.4f else 1f) * (1f + (0.05f * (time - lastPick - 7f)).coerceIn(0f, 0.6f))

    fun step(dt: Float) {
        time += dt; rush = max(0f, rush - dt); if (race) clock(dt)
        // ---- la boule suit le doigt
        val m = min(1f, sqrt(inX * inX + inY * inY)); val f = speed(rv) * (if (rush > 0f) 1.3f else 1f)
        val fx = sin(yaw); val fz = -cos(yaw); val sx = cos(yaw); val sz = sin(yaw)
        val wx = (sx * inX + fx * inY) * f; val wz = (sz * inX + fz * inY) * f
        val k = 1f - exp(-dt * (if (m > 0.02f) 4.2f else 1.7f))
        vx += (wx - vx) * k; vz += (wz - vz) * k
        val back = max(0f, -inY - 0.25f)
        yaw += (inX * 1.15f + (if (inX >= 0f) 1f else -1f) * back * 1.1f) * m * dt
        val sp = sqrt(vx * vx + vz * vz)
        val n = max(1, (sp * dt / (0.4f * r)).toInt() + 1); val h = dt / n
        for (s in 0 until n) { x += vx * h; z += vz * h; edge(); collide() }
        roll(vx * dt, vz * dt)
        // ---- elle grossit en souplesse, et s'écrase un peu quand quelque chose de gros se colle
        rvV += ((r - rv) * 60f - rvV * 11f) * dt; rv += rvV * dt
        squashV += (-squash * 190f - squashV * 13f) * dt; squash += squashV * dt
        ride(dt)
        life(dt)
        quests(dt)
        while (step < town.steps.size && r >= BallKinds.ALL[town.steps[step]].need) { emit(BallEvent(BallEvent.STEP, town.steps[step])); cheer(town.steps[step]); step++ }
        if (!beacon && !crowned && finalIndex >= 0 && r >= need(finalIndex)) { beacon = true; beaconT = 0f; emit(BallEvent(BallEvent.BEACON, o.kind[finalIndex])); o.hop[finalIndex] = 1f }
        if (beacon && doneIn < 0f) { beaconT += dt; if (beaconT > 40f && !race) doneIn = 0.2f }     // (la boule est énorme : la fête arrive quand même)
        if (doneIn >= 0f && !done) { doneIn -= dt; if (doneIn <= 0f) { done = true; emit(BallEvent(BallEvent.FINISH)) } }
        if (time - lastPick > 4.5f && sp > 0.05f || time - lastPick > 9f) point(dt) else hint = -1
    }

    /** La course : le temps file, les dernières secondes tout colle. */
    private fun clock(dt: Float) {
        val was = score.left; val calm = !score.last; if (score.tick(dt, inX != 0f || inY != 0f, time) && doneIn < 0f) doneIn = 0f
        if (score.last) { if (calm) emit(BallEvent(BallEvent.LAST)); rush = max(rush, score.left + 0.1f); if (was.toInt() != score.left.toInt()) emit(BallEvent(BallEvent.TICK, n = was.toInt())) }
    }

    private fun edge() {
        val d = sqrt(x * x + z * z); val lim = town.radius - r * 0.6f
        if (d > lim) { val nx = x / d; val nz = z / d; x = nx * lim; z = nz * lim; val vn = vx * nx + vz * nz; if (vn > 0f) { vx -= vn * nx * 1.3f; vz -= vn * nz * 1.3f } }
    }

    private fun roll(mx: Float, mz: Float) {
        val d = sqrt(mx * mx + mz * mz); if (d < 1e-6f) return
        val a = d / rv * 0.5f; val s = sin(a) / d
        mul(mz * s, 0f, -mx * s, cos(a), q[0], q[1], q[2], q[3], q)
        val l = 1f / sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]); for (i in 0..3) q[i] *= l
    }

    /** Les gros objets collés soulèvent la boule quand ils passent dessous : elle dandine. */
    private fun ride(dt: Float) {
        var top = 0f
        for (i in recent) {
            if (i < 0) continue
            val s = size(i); if (s < 0.22f * rv) continue
            rot(q, o.dx[i], o.dy[i], o.dz[i], tv)
            if (tv[1] < -0.72f) { val e = -tv[1] * (rv + s * 0.75f) - rv; if (e > top) top = e }
        }
        val goal = min(top, rv * 0.22f); lift += (goal - lift) * (1f - exp(-dt * 13f)); y = rv + lift
    }

    private fun collide() {
        for (j in movers.indices) if (o.state[movers[j]] == BallObjects.WORLD) touch(movers[j])
        val reach = r * 1.05f + 4.2f
        val x0 = cx(x - reach); val x1 = cx(x + reach); val z0 = cx(z - reach); val z1 = cx(z + reach)
        for (gz in z0..z1) for (gx in x0..x1) {
            var prev = -1; var i = head[gz * GRID + gx]
            while (i >= 0) {
                val nx = o.next[i]
                if (o.state[i] == BallObjects.WORLD) touch(i)
                if (o.state[i] != BallObjects.WORLD) { if (prev < 0) head[gz * GRID + gx] = nx else o.next[prev] = nx } else prev = i
                i = nx
            }
        }
        for (j in 0 until shoved) { val i = shoves[j]; val c = cell(o.x[i], o.z[i]); if (c != shoveCell[j] && o.state[i] == BallObjects.WORLD) { unlink(i, shoveCell[j]); o.next[i] = head[c]; head[c] = i } }
        shoved = 0
    }
    private val shoves = IntArray(24); private val shoveCell = IntArray(24); private var shoved = 0
    private fun shove(i: Int, mx: Float, mz: Float) {
        if (shoved >= shoves.size || (0 until shoved).any { shoves[it] == i }) return
        shoves[shoved] = i; shoveCell[shoved] = cell(o.x[i], o.z[i]); shoved++
        o.x[i] += mx; o.z[i] += mz
    }
    private fun unlink(i: Int, c: Int) { var p = -1; var e = head[c]; while (e >= 0) { if (e == i) { if (p < 0) head[c] = o.next[i] else o.next[p] = o.next[i]; return }; p = e; e = o.next[e] } }

    private fun touch(i: Int) {
        val k = BallKinds.ALL[o.kind[i]]; val s = o.scale[i]
        var px = x - o.x[i]; var pz = z - o.z[i]; val far = r * 1.1f + k.reach * s
        if (px * px + pz * pz > far * far) return
        val want = grip() >= k.need * s
        // point le plus proche sur le pied de l'objet (rond, ou rectangle tourné pour les maisons)
        var gx: Float; var gz: Float; var rad = 0f
        if (k.boxy) {
            val c = cos(o.yaw[i]); val e = sin(o.yaw[i]); val lx = px * c - pz * e; val lz = px * e + pz * c
            val qx = lx - lx.coerceIn(-k.hx * s * 0.93f, k.hx * s * 0.93f); val qz = lz - lz.coerceIn(-k.hz * s * 0.93f, k.hz * s * 0.93f)
            gx = qx * c + qz * e; gz = -qx * e + qz * c
            if (gx * gx + gz * gz < 1e-8f) { gx = px * 1e-3f; gz = pz * 1e-3f }
        } else { gx = px; gz = pz; rad = k.foot * s }
        val d = sqrt(gx * gx + gz * gz); val gap = max(0f, d - rad); val dy = max(0f, r - k.h * s)
        val hit = if (want) r * 1.08f else r
        if (gap * gap + dy * dy > hit * hit) return
        if (want) { stick(i, k); return }
        // trop grand : on glisse le long, l'objet tremblote
        val push = sqrt(max(0f, r * r - dy * dy)) + rad - d
        if (push <= 0f) return
        if (d > 1e-6f) { px = gx / d; pz = gz / d } else { px = 1f; pz = 0f }
        // presque à la bonne taille : il recule sous la poussée (on ne reste jamais coincé entre deux objets)
        val give = if (k.boxy || o.lapR[i] > 0f) 0f else ((1.9f * r - k.need * s) / (0.8f * r)).coerceIn(0f, 0.8f)
        if (give > 0f) shove(i, -px * push * give, -pz * push * give)
        x += px * push * (1f - give); z += pz * push * (1f - give)
        val vn = vx * px + vz * pz
        if (vn < 0f) {
            val hard = -vn / speed(r); vx -= vn * px * 1.35f; vz -= vn * pz * 1.35f
            if (hard > 0.35f && abs(o.wobV[i]) < 0.6f) { o.wobV[i] = -min(1.6f, hard * 1.5f) * min(1f, r / (size(i) * 0.4f) + 0.35f); emit(BallEvent(BallEvent.BUMP, k.index, 0, hard)) }
        }
    }

    private fun stick(i: Int, k: BallKind) {
        val s = o.scale[i]; val sz = k.size * s
        o.state[i] = BallObjects.STUCK; o.t[i] = 0f; o.hop[i] = 0f
        val c = conj(q)
        // d'où il part, dans le repère de la boule
        rot(c, o.x[i] - x, o.y[i] - y, o.z[i] - z, tv); o.sx[i] = tv[0]; o.sy[i] = tv[1]; o.sz[i] = tv[2]
        mul(c[0], c[1], c[2], c[3], 0f, sin(o.yaw[i] / 2f), 0f, cos(o.yaw[i] / 2f), tq); for (j in 0..3) o.sq[i * 4 + j] = tq[j]
        // où il va : là où il a touché, debout sur la boule (ou couché s'il est long)
        var hx = o.x[i] - x; var hy = o.y[i] + min(k.h * s * 0.5f, r) - y; var hz = o.z[i] - z
        val hl = 1f / sqrt(hx * hx + hy * hy + hz * hz).coerceAtLeast(1e-5f); hx *= hl; hy *= hl; hz *= hl
        rot(c, hx, hy, hz, tv); var ax = tv[0]; var ay = tv[1]; var az = tv[2]
        // une petite place libre plutôt que l'un dans l'autre
        for (e in recent) if (e >= 0) {
            val wantD = (sz + size(e)) * 0.62f / max(r, 0.01f); val ex = ax - o.dx[e]; val ey = ay - o.dy[e]; val ez = az - o.dz[e]; val el = sqrt(ex * ex + ey * ey + ez * ez)
            if (el < wantD && el > 1e-4f) { val p = min(0.35f, (wantD - el)) * 0.6f / el; ax += ex * p; ay += ey * p; az += ez * p }
        }
        val al = 1f / sqrt(ax * ax + ay * ay + az * az); ax *= al; ay *= al; az *= al
        o.dx[i] = ax; o.dy[i] = ay; o.dz[i] = az
        val spin = rnd.nextFloat() * TWO_PI
        if (k.lie) {
            upTo(ax, ay, az, tq); val a = floatArrayOf(tq[0], tq[1], tq[2], tq[3]); mul(a[0], a[1], a[2], a[3], 0f, sin(spin / 2f), 0f, cos(spin / 2f), a)
            mul(a[0], a[1], a[2], a[3], 0.7071f, 0f, 0f, 0.7071f, tq)                       // (couché : son axe devient tangent)
            o.off[i] = k.hz * s * 0.55f
            // centré sur le point de contact : on recule de la moitié de sa longueur
            rot(tq, 0f, -k.h * s * 0.5f, 0f, tv); val b = r + o.off[i]; val nx = ax * b + tv[0]; val ny = ay * b + tv[1]; val nz = az * b + tv[2]; val nl = sqrt(nx * nx + ny * ny + nz * nz)
            o.dx[i] = nx / nl; o.dy[i] = ny / nl; o.dz[i] = nz / nl; o.off[i] = nl - r
        } else {
            upTo(ax, ay, az, tq); val a = floatArrayOf(tq[0], tq[1], tq[2], tq[3]); mul(a[0], a[1], a[2], a[3], 0f, sin(spin / 2f), 0f, cos(spin / 2f), tq)
            val fr = min(0.8f * r, max(k.hx, k.hz) * s * 0.72f)
            o.off[i] = sqrt(r * r - fr * fr) - r - 0.05f * sz
        }
        for (j in 0..3) o.q[i * 4 + j] = tq[j]
        if (sz > 0.18f * r) { recent[recentAt] = i; recentAt = (recentAt + 1) % recent.size }
        // la taille : un objet juste à la bonne taille compte bien plus qu'une miette
        r *= 1f + (town.gain * (sz / r).pow(1.5f) * pace()).coerceAtMost(0.10f)
        r = min(r, town.endR * 1.25f)
        squashV -= min(2.4f, sz / r * 2.6f)
        stuck++; lastPick = time; found[k.index] = (found[k.index] ?: 0) + 1
        if (biggest < 0 || k.need * s > need(biggest)) biggest = i
        val slot = town.rares.indexOf(i); val times = score.times; val gain = score.pick(k.need * s, sz / r, slot, i == finalIndex).toFloat()
        if (slot >= 0) emit(BallEvent(BallEvent.RARE, k.index, slot, gain)); if (score.times > times) { emit(BallEvent(BallEvent.COMBO, n = score.times)); if (score.times == ToyScore.TOP) rush = max(rush, RUSH) }
        if (o.kind[i] == quest) {
            questHave++; emit(BallEvent(BallEvent.QUEST_PICK, k.index, questHave, sz / r))
            if (questHave >= questN) { questsDone++; score.bonus(ToyScore.QUEST); emit(BallEvent(BallEvent.QUEST_DONE, k.index, questN)); quest = -1; questWait = RUSH + 5f; rush = RUSH }
        } else if (sz > 0.07f * r) emit(BallEvent(BallEvent.PICK, k.index, found[k.index]!!, sz / r))
        if (i == finalIndex) { if (race) { crowned = true; beacon = false; emit(BallEvent(BallEvent.CROWN, k.index, v = gain)) } else doneIn = 1.5f }
    }

    /** Tous ceux qui viennent de passer « à la bonne taille » sautent de joie. */
    private fun cheer(kind: Int) { for (i in 0 until o.n) if (o.state[i] == BallObjects.WORLD && o.kind[i] == kind) o.hop[i] = 1f + rnd.nextFloat() * 0.25f }

    private fun life(dt: Float) {
        for (i in 0 until o.n) {
            val st = o.state[i]
            if (st == BallObjects.STUCK) { if (o.t[i] < 1f) o.t[i] = min(1f, o.t[i] + dt / STICK_T); continue }
            if (st != BallObjects.WORLD) continue
            if (o.wob[i] != 0f || o.wobV[i] != 0f) {
                o.wobV[i] += (-o.wob[i] * 260f - o.wobV[i] * 7f) * dt; o.wob[i] += o.wobV[i] * dt
                if (abs(o.wob[i]) < 1e-3f && abs(o.wobV[i]) < 1e-2f) { o.wob[i] = 0f; o.wobV[i] = 0f }
            }
            if (o.hop[i] > 0f) o.hop[i] -= dt * 1.7f
            val k = BallKinds.ALL[o.kind[i]]
            if (k.hop) {
                val ex = x - o.x[i]; val ez = z - o.z[i]; val d2 = ex * ex + ez * ez; val sees = 6f * r + 6f * k.size
                if (d2 < sees * sees) {
                    // l'animal regarde la boule arriver
                    var a = atan2(ex, ez) - o.yaw[i]; while (a > PI_F) a -= TWO_PI; while (a < -PI_F) a += TWO_PI
                    o.yaw[i] += a * (1f - exp(-dt * 3f))
                    if (o.hop[i] <= 0f && rnd.nextFloat() < dt * 0.5f) o.hop[i] = 1f
                } else if (o.hop[i] <= 0f && rnd.nextFloat() < dt * 0.06f) { o.hop[i] = 1f; o.yaw[i] += (rnd.nextFloat() - 0.5f) * 1.5f }
            }
        }
        for (i in movers) {
            if (o.state[i] != BallObjects.WORLD) continue
            val rr = o.lapR[i]; val dir = if (o.lapV[i] > 0f) 1f else -1f
            // elle attend poliment quand la boule est devant
            val tx = -sin(o.lapA[i]) * dir; val tz = cos(o.lapA[i]) * dir; val ex = x - o.x[i]; val ez = z - o.z[i]; val ahead = ex * tx + ez * tz; val side = abs(ex * tz - ez * tx)
            var stop = ahead > -0.5f && ahead < 4.5f + r * 1.5f && side < 1.4f + r
            for (j in movers) if (j != i && o.state[j] == BallObjects.WORLD && o.lapR[j] == rr) { var a = (o.lapA[j] - o.lapA[i]) * dir; while (a < 0f) a += TWO_PI; while (a > TWO_PI) a -= TWO_PI; if (a * rr < 6.8f) stop = true }
            o.lapS[i] += ((if (stop) 0f else abs(o.lapV[i])) - o.lapS[i]) * (1f - exp(-dt * 3f))
            o.lapA[i] += dir * o.lapS[i] * dt / rr
            o.x[i] = cos(o.lapA[i]) * rr; o.z[i] = sin(o.lapA[i]) * rr; o.yaw[i] = atan2(-sin(o.lapA[i]) * dir, cos(o.lapA[i]) * dir)
        }
    }

    private fun quests(dt: Float) {
        if (quest >= 0) { if (BallKinds.ALL[quest].size < 0.09f * r) { quest = -1; questWait = 1f }; return }     // (devenu trop petit : un autre viendra)
        if (beacon || race) return
        questWait -= dt; if (questWait > 0f) return
        // ce qui est à la bonne taille, assez nombreux, pas trop loin
        val cnt = IntArray(BallKinds.ALL.size); val lim = 24f * r + 3f
        for (i in 0 until o.n) if (o.state[i] == BallObjects.WORLD) { val s = size(i); if (s > 0.2f * r && need(i) <= r) { val ex = o.x[i] - x; val ez = o.z[i] - z; if (ex * ex + ez * ez < lim * lim) cnt[o.kind[i]]++ } }
        var best = -1; var score = 0f
        for (k in cnt.indices) if (cnt[k] >= 4 && BallKinds.ALL[k].word.isNotEmpty()) { val s = min(cnt[k], 9) * (0.6f + rnd.nextFloat()) * (if (found.containsKey(k)) 0.8f else 1.3f); if (s > score) { score = s; best = k } }
        if (best < 0) { questWait = 1.5f; return }
        quest = best; questHave = 0; questN = min(questMax, if (cnt[best] >= 7) 5 else 3); if (questMax > 5 && cnt[best] >= 12) questN = questMax
        emit(BallEvent(BallEvent.QUEST, best, questN))
    }

    /** Ce que montre la main : on n'en change que s'il est ramassé, ou caché par un mur (et alors sans hésiter sans fin). */
    private fun point(dt: Float) {
        hintT -= dt
        if (hint < 0 || o.state[hint] != BallObjects.WORLD) { hint = nearestWanted(); hintT = 2.5f; return }
        findWalls(grip()); if (run(hint, 0.55f) == CLEAR) return
        val n = nearestWanted(); if (n >= 0 && (hintT <= 0f || run(n, 0.97f) == CLEAR)) { hint = n; hintT = 2.5f }
    }
    /** Ce qui arrête la boule (maison, chapiteau, camion) : trop grand pour coller ou pour reculer. [g] : ce qu'elle sait ramasser (voir [grip]). */
    private val walls = IntArray(o.n); private var nWalls = 0
    private fun findWalls(g: Float) {
        nWalls = 0
        for (i in 0 until o.n) if (o.state[i] == BallObjects.WORLD) { val nd = need(i); if (nd > g && (BallKinds.ALL[o.kind[i]].boxy || o.lapR[i] > 0f || nd >= 1.6f * r)) walls[nWalls++] = i }
    }
    /**
     * Distance que la boule peut rouler tout droit vers l'objet [t] avant un mur (voir [findWalls]) ; [CLEAR] : rien ne la
     * gêne. Un tout-petit pousse vers ce que montre la main sans contourner : derrière une maison, il resterait contre le mur.
     * [room] : largeur libre demandée, en rayons de boule ; toute la boule pour choisir un objet, moins pour garder celui
     * qu'on montre déjà (sinon la main hésiterait sans fin entre deux objets).
     */
    private fun run(t: Int, room: Float): Float {
        val dx = o.x[t] - x; val dz = o.z[t] - z; val d = sqrt(dx * dx + dz * dz)
        val len = d - r - BallKinds.ALL[o.kind[t]].foot * o.scale[t]; if (len <= 0f) return CLEAR      // (on le touche déjà)
        val ux = dx / d; val uz = dz / d; var best = CLEAR
        for (w in 0 until nWalls) {
            val i = walls[w]; if (i == t) continue
            val k = BallKinds.ALL[o.kind[i]]; val s = o.scale[i]
            val low = max(0f, r - k.h * s); val wide = room * sqrt(max(0f, r * r - low * low)); if (wide <= 0f) continue
            val px = x - o.x[i]; val pz = z - o.z[i]; val far = k.reach * s + r
            val near = (-(px * ux + pz * uz)).coerceIn(0f, len); val nx = px + ux * near; val nz = pz + uz * near
            if (nx * nx + nz * nz > far * far) continue
            if (!k.boxy) { best = min(best, disc(px, pz, ux, uz, len, k.foot * s + wide)); continue }
            // dans le repère de la maison, son pied élargi de [wide] : deux rectangles, et un rond à chaque coin
            val c = cos(o.yaw[i]); val e = sin(o.yaw[i]); val lx = px * c - pz * e; val lz = px * e + pz * c; val vx = ux * c - uz * e; val vz = ux * e + uz * c
            val hx = k.hx * s * 0.93f; val hz = k.hz * s * 0.93f
            best = min(best, min(rect(lx, lz, vx, vz, len, hx + wide, hz), rect(lx, lz, vx, vz, len, hx, hz + wide)))
            for (j in 0..3) best = min(best, disc(lx - (if (j and 1 == 0) hx else -hx), lz - (if (j < 2) hz else -hz), vx, vz, len, wide))
        }
        return best
    }
    /** Où le trajet parti de (px, pz) vers (ux, uz), long de [len], entre dans le rectangle centré de demi-côtés [hx], [hz]. */
    private fun rect(px: Float, pz: Float, ux: Float, uz: Float, len: Float, hx: Float, hz: Float): Float {
        var a = 0f; var b = len
        if (abs(ux) < 1e-6f) { if (abs(px) > hx) return CLEAR } else { val i = (-hx - px) / ux; val j = (hx - px) / ux; a = max(a, min(i, j)); b = min(b, max(i, j)) }
        if (abs(uz) < 1e-6f) { if (abs(pz) > hz) return CLEAR } else { val i = (-hz - pz) / uz; val j = (hz - pz) / uz; a = max(a, min(i, j)); b = min(b, max(i, j)) }
        return if (a < b) a else CLEAR
    }
    /** Pareil pour un rond de rayon [e] ; le bord ne compte que si l'on s'en approche. */
    private fun disc(px: Float, pz: Float, ux: Float, uz: Float, len: Float, e: Float): Float {
        val b = -(px * ux + pz * uz); val h = e * e - (px * px + pz * pz - b * b); if (b <= 0f || h <= 0f) return CLEAR
        val a = max(0f, b - sqrt(h)); return if (a < len) a else CLEAR
    }

    /**
     * Le meilleur objet à montrer : assez gros pour compter, le plus près possible parmi ceux qu'on atteint tout droit. Si des
     * murs les cachent tous (une ruelle), celui vers lequel on roule le plus loin : il mène dehors.
     */
    fun nearestWanted(): Int {
        if (beacon) return finalIndex
        var best = -1; var bd = 1e9f; var out = -1; var od = -1f; val g = grip(); findWalls(g)
        for (i in 0 until o.n) if (o.state[i] == BallObjects.WORLD) {
            val s = size(i); if (need(i) > g || s < 0.22f * r) continue
            val ex = o.x[i] - x; val ez = o.z[i] - z; val d = sqrt(ex * ex + ez * ez) / (0.4f + s / r) * (if (o.kind[i] == quest) 0.45f else 1f)
            if (d >= bd) continue
            val a = run(i, 0.97f); if (a == CLEAR) { bd = d; best = i } else if (a > od) { od = a; out = i }
        }
        return if (best >= 0) best else out
    }

    // ------------------------------------------------------------------ petits outils de rotation (quaternions x, y, z, w)
    private val cq = FloatArray(4)
    private fun conj(a: FloatArray): FloatArray { cq[0] = -a[0]; cq[1] = -a[1]; cq[2] = -a[2]; cq[3] = a[3]; return cq }
}

internal fun mul(ax: Float, ay: Float, az: Float, aw: Float, bx: Float, by: Float, bz: Float, bw: Float, out: FloatArray, at: Int = 0) {
    out[at] = aw * bx + ax * bw + ay * bz - az * by; out[at + 1] = aw * by - ax * bz + ay * bw + az * bx
    out[at + 2] = aw * bz + ax * by - ay * bx + az * bw; out[at + 3] = aw * bw - ax * bx - ay * by - az * bz
}
internal fun rot(q: FloatArray, x: Float, y: Float, z: Float, out: FloatArray) {
    val tx = 2f * (q[1] * z - q[2] * y); val ty = 2f * (q[2] * x - q[0] * z); val tz = 2f * (q[0] * y - q[1] * x)
    out[0] = x + q[3] * tx + q[1] * tz - q[2] * ty; out[1] = y + q[3] * ty + q[2] * tx - q[0] * tz; out[2] = z + q[3] * tz + q[0] * ty - q[1] * tx
}
/** Rotation qui amène le haut (0, 1, 0) sur la direction unitaire donnée. */
internal fun upTo(x: Float, y: Float, z: Float, out: FloatArray) {
    if (y < -0.9999f) { out[0] = 1f; out[1] = 0f; out[2] = 0f; out[3] = 0f; return }
    val s = sqrt((1f + y) * 2f); out[0] = z / s; out[1] = 0f; out[2] = -x / s; out[3] = s / 2f
}
