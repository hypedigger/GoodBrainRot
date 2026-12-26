package com.goodbrainrot.app.ui.pinball

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Ce que la table raconte à l'interface et à la mise en scène. */
internal sealed interface PinEvent {
    class Flip(val side: Int) : PinEvent
    class Launch(val power: Float) : PinEvent
    class Knock(val speed: Float) : PinEvent
    class Bumper(val id: Int, val x: Float, val y: Float) : PinEvent
    class Sling(val id: Int) : PinEvent
    class Target(val id: Int, val lit: Int) : PinEvent
    object Open : PinEvent
    object Bowl : PinEvent
    class Lane(val id: Int) : PinEvent
    class Multiplier(val x: Int) : PinEvent
    object Swallow : PinEvent
    class Pearl(val n: Int) : PinEvent
    class Jackpot(val points: Int) : PinEvent
    class Behind(val n: Int) : PinEvent
    object Wake : PinEvent
    class Rescue(val id: Int) : PinEvent
    /** Bille perdue trop tôt : elle est rendue. */
    object Saved : PinEvent
    class Lost(val left: Int) : PinEvent
    object Over : PinEvent
}

/** Selon l'âge : la pente, l'écart entre les batteurs, les secondes pendant lesquelles une bille perdue est rendue. */
internal class PinRules(val gravity: Float = 13f, val gap: Float = 1.32f, val saver: Float = 9f, val balls: Int = 3, val rescues: Int = 1) {
    companion object {
        val SMALL = PinRules(gravity = 9.5f, gap = 1.02f, saver = 22f, balls = 3, rescues = 3)
        val MIDDLE = PinRules(gravity = 11.5f, gap = 1.18f, saver = 13f, balls = 3, rescues = 2)
        val BIG = PinRules()
    }
}

internal class PinBall(var x: Float, var y: Float) {
    var vx = 0f; var vy = 0f
    /** Rotation autour de l'axe debout, donnée par les frottements contre les bords (radians par seconde). */
    var spin = 0f
    /** Orientation, quaternion w x y z dans le repère de la table (z vers l'œil) : elle roule vraiment. */
    val q = floatArrayOf(1f, 0f, 0f, 0f)
    var inLane = true; var played = false; var pearl = false
    /** Au-dessus de zéro : dans la coupe, encore tant de secondes. */
    var held = 0f; var still = 0f; var gone = false
    val speed get() = hypot(vx, vy)
}

/** Un batteur : angle au repos, angle levé, vitesse. [side] -1 à gauche, 1 à droite. */
internal class Flipper(val side: Int, val x: Float, val y: Float) {
    var up = false
    /** 0 au repos, 1 levé. */
    var k = 0f; var speed = 0f
    fun angle(k: Float): Float { val a = REST + (LIFT - REST) * k; return if (side < 0) a else PI.toFloat() - a }
    val a get() = angle(k)
    /** Vitesse de rotation, dans le sens des angles. */
    val omega get() = speed * (LIFT - REST) * (if (side < 0) 1f else -1f)
    fun step(h: Float) {
        // il répond au premier pas de calcul : plein élan en un centième de seconde
        speed = if (up) min(RISE, max(speed, 0f) + RISE * 110f * h) else max(-FALL, min(speed, 0f) - FALL * 60f * h)
        k += speed * h
        if (k >= 1f) { k = 1f; speed = 0f } else if (k <= 0f) { k = 0f; speed = 0f }
    }
    companion object {
        const val LEN = 1.78f; const val BASE = 0.29f; const val TIP = 0.19f
        const val REST = -0.42f; const val LIFT = 0.50f
        const val RISE = 14.5f; const val FALL = 11f
    }
}

/**
 * La table et ses billes : du calcul pur, au pas fixe de 1/600 s, sans rien d'Android. Une bille d'acier ne bouge jamais de
 * plus de 0,06 par pas quand elle en mesure 0,6 : elle ne traverse donc ni un bord, ni un batteur qui se lève.
 */
internal class PinWorld(val table: PinTable, val rules: PinRules, seed: Long = 1L) {
    private val rnd = java.util.Random(seed)
    val events = ArrayDeque<PinEvent>()
    val balls = ArrayList<PinBall>()
    val flippers: List<Flipper>
    init {
        // l'écart demandé entre les deux bouts fixe la place des axes ; les rails y mènent toujours
        val dx = PinTable.reach(rules.gap)
        flippers = listOf(Flipper(-1, table.center - dx, table.pivotY), Flipper(1, table.center + dx, table.pivotY))
    }
    var score = 0; private set
    var left = rules.balls; private set
    var over = false; private set
    var multiplier = 1; private set
    val lit = BooleanArray(table.targets.size)
    val lanes = BooleanArray(table.lanes.size)
    val rescues = IntArray(table.outs.size)
    var open = false; private set
    var behind = 0; private set
    /** Secondes encore éveillé. */
    var awake = 0f; private set
    /** Secondes pendant lesquelles une bille perdue est encore rendue. */
    var saver = 0f; private set
    /** Le ressort, de 0 à 1 ; [pulling] : le doigt le tire. */
    var pull = 0f; private set
    var pulling = false
    var time = 0f; private set
    private var acc = 0f; private var toServe = 0f; private var pearls = 0; private var pearlAt = 0f
    private var released = false; /** La bille en jeu a déjà été rendue une fois. */ private var given = false; private val near = BooleanArray(table.lanes.size + 1)
    private val cool = FloatArray(table.bars.size)

    val multiball get() = balls.count { !it.gone } + pearls > 1
    /** La bille attend au bas du couloir. */
    val waiting get() = balls.any { it.inLane && !it.gone && it.y < PinTable.LANE_Y + 0.25f && abs(it.vy) < 1f }

    init { serve() }

    private fun serve() { balls.add(PinBall(PinTable.LANE_X, PinTable.LANE_Y)); java.util.Arrays.fill(rescues, rules.rescues); pull = 0f; pulling = false; released = false }
    private fun gain(p: Int) { score += p * multiplier }

    /** Le doigt sur un côté de l'écran. */
    fun flip(side: Int, on: Boolean) {
        val f = flippers[if (side < 0) 0 else 1]
        if (on && !f.up && !over) events.add(PinEvent.Flip(side))
        f.up = on && !over
    }
    /** Le doigt lâche le ressort. */
    fun release() { if (pulling) { pulling = false; released = true } }

    fun step(dt: Float) {
        acc += min(dt, 0.05f)
        while (acc >= H) { acc -= H; sub() }
    }

    private fun sub() {
        time += H
        for (f in flippers) f.step(H)
        for (i in cool.indices) if (cool[i] > 0f) cool[i] -= H
        if (awake > 0f) awake = max(0f, awake - H)
        if (over) return
        // le lancement : plus on tire, plus elle part fort ; même un toucher très court suffit à faire le tour
        if (pulling && waiting) pull = min(1f, pull + H * 1.5f)
        if (released) { released = false
            if (waiting) { val b = balls.first { it.inLane && !it.gone }; val need = sqrt(2f * rules.gravity * (PinTable.TOP - PinTable.LANE_Y)); b.vy = need * (1.06f + 0.30f * pull) + rnd.nextFloat() * 0.5f; events.add(PinEvent.Launch(pull)); if (!given) saver = max(saver, rules.saver) }
            pull = 0f }
        if (toServe > 0f) { toServe -= H; if (toServe <= 0f) serve() }
        if (pearls > 0) { pearlAt -= H; if (pearlAt <= 0f) spit() }
        if (saver > 0f && balls.any { !it.inLane && it.held <= 0f }) saver -= H
        for (b in balls) if (!b.gone) move(b)
        for (i in balls.indices) for (j in i + 1 until balls.size) meet(balls[i], balls[j])
        if (balls.any { it.gone }) { balls.removeAll { it.gone }; if (balls.isEmpty() && pearls == 0 && toServe <= 0f) lost() }
    }

    private fun lost() {
        if (saver > 0f) { saver = 0f; given = true; events.add(PinEvent.Saved); toServe = 0.7f; return }
        left--; given = false; multiplier = 1; java.util.Arrays.fill(lanes, false)
        events.add(PinEvent.Lost(left)); if (left <= 0) { over = true; events.add(PinEvent.Over); for (f in flippers) f.up = false } else toServe = 1.0f
    }

    private fun move(b: PinBall) {
        if (b.held > 0f) { b.held -= H; b.vx = 0f; b.vy = 0f; return }
        b.vy -= rules.gravity * H
        val drag = exp(-DRAG * H); b.vx *= drag; b.vy *= drag; b.spin *= exp(-0.9f * H)
        // l'effet : une bille qui tourne sur elle-même dévie un peu
        val c = b.spin * MAGNUS * H; val ox = b.vx; b.vx -= b.vy * c; b.vy += ox * c
        val v = b.speed; if (v > TOP_SPEED) { b.vx *= TOP_SPEED / v; b.vy *= TOP_SPEED / v }
        b.x += b.vx * H; b.y += b.vy * H; roll(b)
        for (i in table.bars.indices) bar(b, table.bars[i], i)
        for (a in table.arches) arch(b, a)
        for (f in flippers) flipper(b, f)
        if (b.inLane && b.x < PinTable.LANE - 0.3f && b.y > PinTable.LANE_TOP) b.inLane = false
        senses(b)
        if (b.y < -0.6f) { b.gone = true; return }
        // jamais une bille coincée : au bout de quelques secondes immobile, la table lui donne un petit coup
        val resting = b.inLane && b.y < PinTable.LANE_Y + 0.4f || flippers.any { it.up }
        if (b.speed < 0.5f && !resting) { b.still += H; if (b.still > 2.5f) { b.still = 0f; b.vx += (rnd.nextFloat() - 0.5f) * 9f; b.vy += 7f; events.add(PinEvent.Knock(6f)) } } else b.still = 0f
    }

    /** Roule sans glisser sur le plateau, et tourne sur elle-même avec [PinBall.spin]. */
    private fun roll(b: PinBall) {
        val wx = -b.vy / R; val wy = b.vx / R; val wz = b.spin; val q = b.q; val h = H / 2f
        val w = q[0]; val x = q[1]; val y = q[2]; val z = q[3]
        q[0] = w + h * (-wx * x - wy * y - wz * z); q[1] = x + h * (wx * w + wy * z - wz * y); q[2] = y + h * (wy * w + wz * x - wx * z); q[3] = z + h * (wz * w + wx * y - wy * x)
        val l = 1f / sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]); for (i in 0..3) q[i] *= l
    }

    /**
     * Un choc contre une surface de normale (nx, ny) qui avance à (sx, sy) : rebond [e], puis frottement, qui échange
     * vitesse et rotation comme sur une vraie bille pleine. Renvoie la vitesse d'approche.
     */
    private fun hit(b: PinBall, nx: Float, ny: Float, e: Float, mu: Float, sx: Float = 0f, sy: Float = 0f): Float {
        val rx = b.vx - sx; val ry = b.vy - sy; val vn = rx * nx + ry * ny
        if (vn >= 0f) return 0f
        val bounce = e * ((-vn - 0.5f) / 1.5f).coerceIn(0f, 1f); val jn = -(1f + bounce) * vn
        val tx = -ny; val ty = nx; val slip = rx * tx + ry * ty - b.spin * R
        val jt = (-slip * 2f / 7f).coerceIn(-mu * jn, mu * jn)
        b.vx += nx * jn + tx * jt; b.vy += ny * jn + ty * jt; b.spin -= jt * 2.5f / R
        return -vn
    }

    private fun bar(b: PinBall, s: Bar, i: Int) {
        if (s.role == Role.GATE && b.inLane) return
        val ex = s.x2 - s.x1; val ey = s.y2 - s.y1; val l2 = ex * ex + ey * ey
        val t = if (l2 == 0f) 0f else (((b.x - s.x1) * ex + (b.y - s.y1) * ey) / l2).coerceIn(0f, 1f)
        var nx = b.x - s.x1 - ex * t; var ny = b.y - s.y1 - ey * t; val d = hypot(nx, ny); val gap = d - s.r - R
        if (gap >= 0f) return
        if (s.role == Role.BOWL && open) { if (d < s.r * 0.72f) swallow(b, s); return }
        if (d < 1e-5f) { nx = 0f; ny = 1f } else { nx /= d; ny /= d }
        b.x -= nx * gap; b.y -= ny * gap
        when (s.role) {
            Role.BUMPER -> { val v = hit(b, nx, ny, 0.5f, 0.1f); kick(b, nx, ny, 14.5f); if (cool[i] <= 0f || v > 1f) { cool[i] = 0.08f; gain(100); events.add(PinEvent.Bumper(s.id, b.x, b.y)) } }
            Role.SLING -> { val v = hit(b, nx, ny, 0.55f, 0.2f); if (v > 2.2f && t in 0.08f..0.92f && cool[i] <= 0f) { cool[i] = 0.12f; kick(b, nx, ny, 12.5f); gain(20); events.add(PinEvent.Sling(s.id)) } }
            Role.TARGET -> { val v = hit(b, nx, ny, 0.45f, 0.15f); if (v > 0.8f && cool[i] <= 0f) { cool[i] = 0.25f; target(s.id) } }
            Role.BOWL -> { val v = hit(b, nx, ny, 0.62f, 0.12f); if (v > 1.5f && cool[i] <= 0f) { cool[i] = 0.2f; gain(50); events.add(PinEvent.Bowl) } }
            else -> { val v = hit(b, nx, ny, when (s.role) { Role.RAIL -> 0.28f; Role.POST -> 0.6f; Role.SLEEPER -> 0.35f; else -> 0.45f }, 0.12f); if (v > 2.5f) events.add(PinEvent.Knock(v)) }
        }
    }
    /** La vitesse le long de la normale devient au moins [v]. */
    private fun kick(b: PinBall, nx: Float, ny: Float, v: Float) { val n = b.vx * nx + b.vy * ny; if (n < v) { b.vx += nx * (v - n); b.vy += ny * (v - n) } }

    private fun arch(b: PinBall, a: Arch) {
        if (b.y < a.y) return
        val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); if (d <= a.r - R) return
        val nx = -dx / d; val ny = -dy / d; val g = d - (a.r - R); b.x += nx * g; b.y += ny * g
        val v = hit(b, nx, ny, 0.30f, 0.03f); if (v > 4f) events.add(PinEvent.Knock(v * 0.6f))
    }

    private fun flipper(b: PinBall, f: Flipper) {
        val a = f.a; val ux = cos(a); val uy = sin(a); val px = b.x - f.x; val py = b.y - f.y
        if (px * px + py * py > REACH2) return
        val t = (px * ux + py * uy).coerceIn(0f, Flipper.LEN); val r = Flipper.BASE + (Flipper.TIP - Flipper.BASE) * t / Flipper.LEN
        var nx = px - ux * t; var ny = py - uy * t; val d = hypot(nx, ny); val gap = d - r - R
        if (gap >= 0f) return
        if (d < 1e-5f) { nx = 0f; ny = 1f } else { nx /= d; ny /= d }
        b.x -= nx * gap; b.y -= ny * gap
        // la vitesse du batteur à l'endroit touché : le bout frappe plus fort et plus en travers que la base, c'est ainsi qu'on vise
        val w = f.omega; val cx = ux * t + nx * r; val cy = uy * t + ny * r
        // la face est un peu bombée quand il se lève : la base renvoie vers son côté, le bout en travers, sans zone où tout part pareil
        if (f.up && f.speed > 0f) { val q = f.side * BOW * (t / Flipper.LEN - 0.5f); val c = cos(q); val s = sin(q); val x = nx * c - ny * s; ny = nx * s + ny * c; nx = x }
        val v = hit(b, nx, ny, 0.42f, 0.25f, -w * cy, w * cx)
        if (v > 0.5f) { b.played = true; if (v > 3f && abs(w) < 0.1f) events.add(PinEvent.Knock(v * 0.5f)) }
    }

    private fun meet(a: PinBall, b: PinBall) {
        if (a.gone || b.gone || a.held > 0f || b.held > 0f) return
        val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); if (d >= 2f * R || d < 1e-5f) return
        val nx = dx / d; val ny = dy / d; val g = (2f * R - d) / 2f
        a.x -= nx * g; a.y -= ny * g; b.x += nx * g; b.y += ny * g
        val v = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny; if (v >= 0f) return
        val j = -v * (1f + 0.92f) / 2f; a.vx -= nx * j; a.vy -= ny * j; b.vx += nx * j; b.vy += ny * j
        if (-v > 1.5f) events.add(PinEvent.Knock(-v))
    }

    private fun target(id: Int) {
        gain(if (lit[id]) 100 else 500); val fresh = !lit[id]; lit[id] = true
        events.add(PinEvent.Target(id, lit.count { it }))
        if (fresh && lit.all { it } && !open && pearls == 0) { open = true; gain(5000); events.add(PinEvent.Open) }
    }

    private fun swallow(b: PinBall, s: Bar) {
        if (b.held > 0f) return
        b.gone = true; open = false; java.util.Arrays.fill(lit, false)
        val more = multiball && balls.count { !it.gone } > 0
        gain(10000); events.add(PinEvent.Swallow); if (more) events.add(PinEvent.Jackpot(10000 * multiplier))
        pearls = table.pearls; pearlAt = 1.1f
    }
    /** La coupe rend ses billes une à une, vers le haut, chacune de son côté. */
    private fun spit() {
        val s = table.bowl; pearls--; pearlAt = 0.45f
        val a = PI.toFloat() * (0.5f + (pearls - (table.pearls - 1) / 2f) * 0.22f + (rnd.nextFloat() - 0.5f) * 0.05f); val d = s.r + R + 0.05f
        balls.add(PinBall(s.x1 + d * cos(a), s.y1 + d * sin(a)).apply { inLane = false; pearl = pearls > 0; vx = 11f * cos(a); vy = 11f * sin(a) })
        saver = max(saver, rules.saver * 0.9f); events.add(PinEvent.Pearl(table.pearls - pearls))
    }

    private fun senses(b: PinBall) {
        for ((k, l) in table.lanes.withIndex()) if (!lanes[k] && b.vy < 0f && hypot(b.x - l.x, b.y - l.y) < l.r) {
            lanes[k] = true; gain(200); events.add(PinEvent.Lane(k))
            if (lanes.all { it }) { java.util.Arrays.fill(lanes, false); if (multiplier < 5) multiplier++; gain(1000); events.add(PinEvent.Multiplier(multiplier)) }
        }
        // le passage derrière le dormeur ne compte que si l'enfant y a envoyé la bille lui-même, une fois par coup de batteur
        val s = table.behind
        if (b.played && awake <= 0f && hypot(b.x - s.x, b.y - s.y) < s.r) { b.played = false; behind++; gain(1000); events.add(PinEvent.Behind(behind))
            if (behind >= table.wakes) { behind = 0; awake = 9f; gain(25000); saver = max(saver, rules.saver); events.add(PinEvent.Wake) } }
        for ((k, o) in table.outs.withIndex()) if (rescues[k] > 0 && b.vy < 0f && b.y < o.y && b.y > o.y - 1.6f && abs(b.x - o.x) < o.r) { rescues[k]--; b.vy = sqrt(2f * rules.gravity * 6.5f); b.vx = 0f; events.add(PinEvent.Rescue(k)) }
    }

    companion object {
        /** Rayon de la bille. */
        const val R = 0.30f
        const val H = 1f / 600f
        const val TOP_SPEED = 33f
        /** Bombé des batteurs qui se lèvent, d'un bout à l'autre, en radians. */
        private const val BOW = 0.40f
        private const val DRAG = 0.10f; private const val MAGNUS = 0.010f
        private const val REACH2 = (Flipper.LEN + Flipper.BASE + R) * (Flipper.LEN + Flipper.BASE + R)
    }
}
