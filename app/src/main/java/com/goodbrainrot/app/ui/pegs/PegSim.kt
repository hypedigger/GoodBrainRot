package com.goodbrainrot.app.ui.pegs

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Le jeu des perles : on vise, on lâche, la bille rebondit de perle en perle et les allume. Le plateau mesure [Field.w] sur [Field.h],
 * l'origine en haut à gauche, y vers le bas. Tout est déterministe, sans Android : les essais jouent des milliers de tirs.
 */
/** Le plateau : haut quand le téléphone est debout, large quand il est couché. */
internal class Field(val w: Float, val h: Float, val bounce: Float, val speed: Float) { val wide get() = w > h }
internal val TALL = Field(10f, 14f, 0.74f, 9.2f)
internal val WIDE = Field(18.6f, 9.8f, 0.82f, 14f)
internal const val PEG = 0.27f
internal const val BALL = 0.20f

/** Ordinaire, à allumer pour gagner, qui ouvre un pouvoir, ou qui double les points du tir. */
internal enum class Kind { PLAIN, GOAL, POWER, GOLD }

/** Une perle. [half] > 0 : une barre, de demi-longueur [half], inclinée de [turn] radians. Elle peut tourner autour d'un centre ([orbit]). */
internal class Peg(var x: Float, var y: Float, val half: Float = 0f, var turn: Float = 0f, val orbit: Orbit? = null) {
    var kind = Kind.PLAIN; var lit = false; var gone = false
    /** Quand elle s'est allumée, et à quel rang dans le tir ; pour l'image. */
    var at = -9f; var rank = 0
    /** Quand elle a quitté le plateau. Pendant la fête, elle s'envole au lieu de disparaître. */
    var off = -9f; var ang = orbit?.start ?: 0f
}
internal class Orbit(val x: Float, val y: Float, val rx: Float, val ry: Float, val speed: Float, val start: Float)

internal enum class Hit { PEG, GOAL, POWER, GOLD, WALL, BASKET, LOST, SHOT, CLEARED, SPLIT, LAST }
internal class Event(val hit: Hit, val x: Float, val y: Float, val rank: Int, val force: Float)

internal class Ball(var x: Float, var y: Float, var vx: Float, var vy: Float) { var out = false; var age = 0f; var px = x; var py = y; var calm = 0f; var turn = 0f }

/** Ce qu'une partie demande : combien de perles à allumer, combien de billes ([balls] < 0 : autant qu'on veut), et jusqu'où la visée se voit. */
internal class Rules(val goals: Int, val balls: Int, val aim: Float, val basket: Float)

internal class PegSim(val pegs: List<Peg>, val rules: Rules, seed: Int, val field: Field = TALL) {
    private val w = field.w; private val h = field.h
    val muzzleX = w / 2f
    /** La largeur du panier : un peu plus sur un plateau large, où il a plus de chemin à faire. */
    val basket = rules.basket * (if (field.wide) 1.3f else 1f)
    private var seed = seed * 7919 + 17
    private fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 16) and 0x7FFF) / 32768f }
    val balls = ArrayList<Ball>(); val events = ArrayList<Event>()
    var left = rules.balls; private set
    var score = 0; private set
    /** Les points du tir en cours, comptés quand la bille est partie. */
    var purse = 0; private set
    var rank = 0; private set
    var t = 0f; private set
    /** Direction du lanceur : 0 tout droit vers le bas, négatif à gauche. */
    var aim = 0f; set(v) { field = v.coerceIn(-AIM_MAX, AIM_MAX) }
    /** La perle-pouvoir touchée offre une deuxième bille au tir suivant. */
    var twin = false; private set
    /** La fête : l'instant où la dernière perle s'est allumée, et d'où part la lumière. */
    var feast = -1f; private set
    private var feastX = 0f; private var feastY = 0f
    /** La fête est finie : tout le monde s'est envolé. */
    val feastOver get() = feast >= 0f && t - feast > FEAST
    private var doubled = false; private var carry = 0f; private var shotGoals = 0; private var shots = 0
    val goals = min(rules.goals, pegs.size * 9 / 20)
    val goalsLeft get() = pegs.count { it.kind == Kind.GOAL && !it.lit && !it.gone }
    val flying get() = balls.any { !it.out }
    val won get() = goalsLeft == 0
    val lost get() = !won && !flying && left == 0
    val basketX get() = w / 2f + (w / 2f - basket / 2f - 0.15f) * sin(t * (if (field.wide) 0.6f else 0.85f))

    init {
        // les perles à allumer sont réparties partout, jamais toutes du même côté
        val order = pegs.indices.sortedBy { pegs[it].x }; val n = goals
        for (k in 0 until n) { val a = k * order.size / n; val b = (k + 1) * order.size / n; pegs[order[a + (rnd() * (b - a)).toInt().coerceAtMost(b - a - 1)]].kind = Kind.GOAL }
        val rest = pegs.filter { it.kind == Kind.PLAIN }.toMutableList()
        repeat(min(2, rest.size / 8)) { rest.removeAt((rnd() * rest.size).toInt().coerceAtMost(rest.size - 1)).kind = Kind.POWER }
        regild()
    }
    /** À chaque tir, une autre perle est en or. */
    private fun regild() { for (p in pegs) if (p.kind == Kind.GOLD) p.kind = Kind.PLAIN; val l = pegs.filter { it.kind == Kind.PLAIN && !it.gone }; if (l.isNotEmpty()) l[(rnd() * l.size).toInt().coerceAtMost(l.size - 1)].kind = Kind.GOLD }

    fun shoot(): Boolean {
        if (flying || won || left == 0) return false
        if (left > 0) left--; shots++; rank = 0; purse = 0; doubled = false; shotGoals = 0; balls.clear(); balls += launch(aim); if (twin) { balls += launch(aim + if (aim > 0f) -0.16f else 0.16f); twin = false; emit(Hit.SPLIT, muzzleX, MUZZLE_Y, 0f) }
        emit(Hit.SHOT, muzzleX, MUZZLE_Y, 1f); return true
    }
    private fun launch(a: Float): Ball { val s = sin(a); val c = cos(a); return Ball(muzzleX + s * 0.8f, MUZZLE_Y + c * 0.8f, s * field.speed, c * field.speed) }

    /** Le début de la trajectoire, pour la visée : des points, jusqu'à [Rules.aim] de longueur ou au premier rebond. */
    fun path(out: FloatArray): Int {
        val b = launch(aim); var n = 0; var run = 0f; var next = 0f
        while (n + 1 < out.size && run < rules.aim) { b.vy += G * DT; b.x += b.vx * DT; b.y += b.vy * DT; run += hypot(b.vx, b.vy) * DT; if (b.x < BALL || b.x > w - BALL) break
            if (run >= next) { out[n++] = b.x; out[n++] = b.y; next += 0.34f }
            if (pegs.any { !it.gone && reach(it, b.x, b.y) < BALL }) break }
        return n / 2
    }

    fun advance(dt: Float): Float { carry += min(dt, 0.1f); while (carry >= DT) { carry -= DT; tick() }; return carry / DT }
    fun tick() {
        t += DT
        for (p in pegs) p.orbit?.let { o -> p.ang = o.start + t * o.speed; p.x = o.x + o.rx * cos(p.ang); p.y = o.y + o.ry * sin(p.ang) }
        if (feast >= 0f) glow()
        if (!flying) return
        for (b in balls) if (!b.out) step(b)
        if (balls.size == 2 && balls.none { it.out }) bump(balls[0], balls[1])
        if (!flying) settle()
    }
    private fun step(b: Ball) {
        b.age += DT; b.vy += G * DT; b.px = b.x; b.py = b.y; b.x += b.vx * DT; b.y += b.vy * DT; b.turn += b.vx * DT / BALL
        if (b.x < BALL) { b.x = BALL; if (b.vx < 0f) { if (b.vx < -1f) emit(Hit.WALL, 0f, b.y, -b.vx); b.vx = -b.vx * 0.82f } }
        if (b.x > w - BALL) { b.x = w - BALL; if (b.vx > 0f) { if (b.vx > 1f) emit(Hit.WALL, w, b.y, b.vx); b.vx = -b.vx * 0.82f } }
        if (b.y < BALL) { b.y = BALL; b.vy = abs(b.vy) * 0.8f }
        for (p in pegs) if (!p.gone) touch(b, p)
        // jamais coincée : au bout d'un moment sans avancer, ce qui la retient s'en va
        if (hypot(b.vx, b.vy) < 0.9f) b.calm += DT else b.calm = max(0f, b.calm - DT * 0.5f)
        if (b.calm > 0.55f || b.age > 14f) { val near = pegs.filter { !it.gone }.minByOrNull { reach(it, b.x, b.y) }; if (near != null && reach(near, b.x, b.y) < BALL + 0.25f) { light(near, 0f); near.gone = true }; b.vx += (rnd() - 0.5f) * 1.5f; b.calm = 0f }
        if (b.y > h - 0.55f && b.py <= h - 0.55f && abs(b.x - basketX) < basket / 2f) { b.out = true; if (left >= 0) left++; purse += 500; emit(Hit.BASKET, b.x, h - 0.55f, 1f); return }
        if (b.y > h + 0.6f) { b.out = true; emit(Hit.LOST, b.x, h, 1f) }
    }
    /** Distance du point au bord de la perle. */
    private fun reach(p: Peg, x: Float, y: Float): Float { if (p.half == 0f) return hypot(x - p.x, y - p.y) - PEG; val c = cos(p.turn); val s = sin(p.turn); val u = ((x - p.x) * c + (y - p.y) * s).coerceIn(-p.half, p.half); return hypot(x - p.x - u * c, y - p.y - u * s) - BAR }
    private fun touch(b: Ball, p: Peg) {
        var cx = p.x; var cy = p.y; var r = PEG
        if (p.half > 0f) { val c = cos(p.turn); val s = sin(p.turn); val u = ((b.x - p.x) * c + (b.y - p.y) * s).coerceIn(-p.half, p.half); cx += u * c; cy += u * s; r = BAR }
        val dx = b.x - cx; val dy = b.y - cy; val d2 = dx * dx + dy * dy; val m = r + BALL; if (d2 >= m * m) return
        val d = sqrt(max(d2, 1e-8f)); val nx = if (d < 1e-3f) 0f else dx / d; val ny = if (d < 1e-3f) -1f else dy / d; b.x = cx + nx * m; b.y = cy + ny * m; val v = b.vx * nx + b.vy * ny
        if (v < 0f) { b.vx -= nx * v * (1f + field.bounce); b.vy -= ny * v * (1f + field.bounce) }; if (!p.lit) light(p, -v)
    }
    private fun bump(a: Ball, b: Ball) { val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); if (d >= 2f * BALL || d < 1e-4f) return; val nx = dx / d; val ny = dy / d; val p = (2f * BALL - d) / 2f; a.x -= nx * p; a.y -= ny * p; b.x += nx * p; b.y += ny * p; val v = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny; if (v < 0f) { a.vx += nx * v * 0.9f; a.vy += ny * v * 0.9f; b.vx -= nx * v * 0.9f; b.vy -= ny * v * 0.9f } }
    /** La lumière s'étend depuis la dernière perle : à son passage toutes les perles de la partie sont là, allumées, même celles déjà parties ; puis elles s'envolent. */
    private fun glow() {
        val r = (t - feast - 0.25f) * 6.5f
        for (p in pegs) {
            val near = hypot(p.x - feastX, p.y - feastY) < r
            if (p.gone) { if (p.off <= feast && near) { p.gone = false; p.off = -9f; p.at = t; if (++woken % 3 == 0) { rank++; emit(Hit.PEG, p.x, p.y, 2f) } } }
            else if (!p.lit) { if (near) light(p, 2f) }
            else if (t - max(p.at, feast) > 0.9f) { p.gone = true; p.off = t }
        }
    }
    private var woken = 0
    private fun light(p: Peg, force: Float) {
        if (p.lit) return; p.lit = true; p.at = t; p.rank = ++rank; val k = when (p.kind) { Kind.GOAL -> { shotGoals++; 100 }; Kind.GOLD -> { doubled = true; 50 }; Kind.POWER -> { twin = true; 30 }; Kind.PLAIN -> 10 }; val points = k * (1 + (goals - goalsLeft) / 5); if (feast >= 0f && !flying) score += points else purse += points
        emit(when (p.kind) { Kind.GOAL -> Hit.GOAL; Kind.GOLD -> Hit.GOLD; Kind.POWER -> Hit.POWER; Kind.PLAIN -> Hit.PEG }, p.x, p.y, force); if (p.kind == Kind.GOAL && won) { feast = t; feastX = p.x; feastY = p.y; emit(Hit.LAST, p.x, p.y, force) }
    }
    /** Pour les petits, après une dizaine de billes : la lumière gagne les dernières perles voisines de celles qu'on vient de toucher. */
    private fun catchOn() { val now = pegs.filter { it.lit && !it.gone }; for (p in pegs) if (p.kind == Kind.GOAL && !p.lit && !p.gone && now.any { hypot(it.x - p.x, it.y - p.y) < 1.2f + 0.12f * (shots - 10) }) light(p, 0f); if (shots > 16) pegs.firstOrNull { it.kind == Kind.GOAL && !it.lit && !it.gone }?.let { light(it, 0f) } }
    /** La bille est partie : les perles allumées s'en vont, les points tombent. */
    private fun settle() { var n = 0; if (rules.balls < 0 && shots > 10) catchOn(); for (p in pegs) if (p.lit && !p.gone && feast < 0f) { p.gone = true; p.off = t; n++ }; if (doubled) purse *= 2; if (won && left > 0) purse += left * 1000; score += purse; regild(); emit(Hit.CLEARED, 0f, 0f, n.toFloat()) }
    private fun emit(h: Hit, x: Float, y: Float, f: Float) { if (events.size < 200) events += Event(h, x, y, rank, f) }

    companion object {
        const val FEAST = 5.2f
        const val DT = 1f / 240f; const val G = 9.5f; const val BAR = 0.13f
        const val MUZZLE_Y = 0.55f; const val AIM_MAX = 1.45f
        /** Ce que la partie demande selon l'âge : les petits ont autant de billes qu'ils veulent. */
        fun rules(tier: Int) = when (tier.coerceIn(0, 3)) { 0 -> Rules(8, -1, 9f, 3.0f); 1 -> Rules(13, 12, 7f, 2.6f); 2 -> Rules(18, 10, 5f, 2.2f); else -> Rules(24, 10, 3.4f, 1.9f) }
        /** Couché, la bille traverse moins de rangées : moins de perles à allumer, deux billes de plus, et l'on vise plus loin. */
        fun rules(tier: Int, field: Field) = rules(tier).let { if (!field.wide) it else Rules(when (tier) { 0 -> 5; 1 -> 9; 2 -> 11; else -> 14 }, if (it.balls < 0) it.balls else it.balls + 2, it.aim * 1.5f, it.basket) }
    }
}

/** Les plateaux : des courbes et des figures, symétriques ou non, toutes jouables. */
internal object Boards {
    private class Maker(f: Field) {
        private val w = f.w; private val low = f.h - (if (f.wide) 1.6f else 1.9f); private val high = if (f.wide) 2.0f else 2.4f
        val l = ArrayList<Peg>()
        private fun free(x: Float, y: Float) = x in 0.55f..(w - 0.55f) && y in high..low && l.none { it.half == 0f && it.orbit == null && hypot(it.x - x, it.y - y) < 2f * PEG + 0.10f }
        fun dot(x: Float, y: Float) { if (free(x, y)) l += Peg(x, y) }
        fun arc(cx: Float, cy: Float, r: Float, a0: Float, a1: Float, n: Int) { for (i in 0 until n) { val a = rad(a0 + (a1 - a0) * (if (n == 1) 0f else i / (n - 1f))); dot(cx + r * cos(a), cy + r * sin(a)) } }
        fun ring(cx: Float, cy: Float, r: Float, n: Int, from: Float = -90f) { for (i in 0 until n) { val a = rad(from + 360f * i / n); dot(cx + r * cos(a), cy + r * sin(a)) } }
        /** Une fleur de [petals] pétales, la première en haut, ses perles à égale distance le long du contour. */
        fun flower(cx: Float, cy: Float, r: Float, amp: Float, petals: Int, n: Int) {
            val m = 720; val px = FloatArray(m + 1); val py = FloatArray(m + 1); val run = FloatArray(m + 1)
            for (i in 0..m) { val a = 2f * PI.toFloat() * i / m; val q = r + amp * cos(petals * a); px[i] = cx + q * sin(a); py[i] = cy - q * cos(a); if (i > 0) run[i] = run[i - 1] + hypot(px[i] - px[i - 1], py[i] - py[i - 1]) }
            var k = 0; for (i in 0 until n) { while (run[k] < run[m] * i / n) k++; dot(px[k], py[k]) }
        }
        fun wave(y: Float, amp: Float, turns: Float, n: Int, phase: Float = 0f) { for (i in 0 until n) { val k = i / (n - 1f); dot(0.8f + k * (w - 1.6f), y + amp * sin(2f * PI.toFloat() * turns * k + phase)) } }
        fun orbit(cx: Float, cy: Float, r: Float, n: Int, speed: Float, ry: Float = r) { for (i in 0 until n) { val a = 2f * PI.toFloat() * i / n; l += Peg(cx + r * cos(a), cy + ry * sin(a), orbit = Orbit(cx, cy, r, ry, speed, a)) } }
        fun bar(x: Float, y: Float, half: Float, deg: Float) { l += Peg(x, y, half, rad(deg)) }
        fun heart(cx: Float, cy: Float, k: Float, n: Int) { for (i in 0 until n) { val a = 2f * PI.toFloat() * i / n; val s = sin(a); dot(cx + k * 16f * s * s * s, cy - k * (13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a))) } }
        private fun rad(d: Float) = d * PI.toFloat() / 180f
    }
    private fun make(b: Maker.() -> Unit): () -> List<Peg> = { Maker(TALL).apply(b).l }
    private fun wide(b: Maker.() -> Unit): () -> List<Peg> = { Maker(WIDE).apply(b).l }
    private val ALL = listOf(
        // trois vagues
        make { wave(4.4f, 0.55f, 1f, 13); wave(6.6f, 0.55f, 1f, 13, PI.toFloat()); wave(8.8f, 0.55f, 1f, 13); wave(11f, 0.4f, 1.5f, 11) },
        // la grande fleur
        make { flower(5f, 7.0f, 2.95f, 0.75f, 6, 30); ring(5f, 7.0f, 1.45f, 6); dot(5f, 7.0f); arc(5f, 3.4f, 4f, 20f, 50f, 3); arc(5f, 3.4f, 4f, 130f, 160f, 3); wave(11.7f, 0.2f, 1f, 11) },
        // deux arches et leur pont
        make { arc(2.7f, 7f, 1.9f, 180f, 360f, 9); arc(7.3f, 7f, 1.9f, 180f, 360f, 9); arc(2.7f, 7f, 1.05f, 180f, 360f, 5); arc(7.3f, 7f, 1.05f, 180f, 360f, 5); wave(9.2f, 0.25f, 2f, 13); wave(11f, 0.25f, 2f, 12, 1.6f); dot(5f, 3.6f); dot(4.3f, 4.1f); dot(5.7f, 4.1f) },
        // les deux manèges
        make { orbit(2.9f, 6.2f, 1.45f, 7, 0.55f); orbit(7.1f, 6.2f, 1.45f, 7, -0.55f); dot(2.9f, 6.2f); dot(7.1f, 6.2f); wave(9.6f, 0.45f, 1.5f, 13); wave(11.3f, 0.35f, 1.5f, 12, 2f); arc(5f, 1.2f, 2.4f, 50f, 130f, 6) },
        // le cœur
        make { for (i in 0 until 24) { val a = 2f * PI.toFloat() * i / 24; val s = sin(a); dot(5f + 0.235f * 16f * s * s * s, 6.8f - 0.235f * (13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a))) }; for (i in 0 until 12) { val a = 2f * PI.toFloat() * i / 12; val s = sin(a); dot(5f + 0.115f * 16f * s * s * s, 6.6f - 0.115f * (13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a))) }; dot(1f, 10.6f); dot(2f, 11.2f); dot(3f, 11.6f); dot(7f, 11.6f); dot(8f, 11.2f); dot(9f, 10.6f) },
        // la spirale
        make { for (i in 0 until 34) { val a = 0.62f * sqrt(i * 7.2f); val r = 0.33f * a + 0.25f; dot(5f + r * cos(a * 1.75f) * 1.12f, 7.3f + r * sin(a * 1.75f) * 1.12f) }; arc(5f, 7.3f, 4.35f, 200f, 250f, 5); arc(5f, 7.3f, 4.35f, -70f, -20f, 5); wave(11.7f, 0.15f, 1f, 10) },
        // les toits : des barres en pente, des perles dessous
        make { for (k in 0..2) { val y = 4.6f + k * 2.5f; val o = if (k % 2 == 0) 0f else 1.25f; for (i in 0..3) { val x = 1.25f + o + i * 2.5f; if (x > 9.1f) continue; bar(x - 0.42f, y, 0.46f, -32f); bar(x + 0.42f, y, 0.46f, 32f); dot(x, y + 0.75f); dot(x - 0.62f, y + 1.05f); dot(x + 0.62f, y + 1.05f) } } },
        // les planètes : une grande, son anneau qui tourne, deux petites
        make { ring(5f, 6.9f, 1.15f, 9); ring(5f, 6.9f, 0.45f, 3); orbit(5f, 6.9f, 3.1f, 8, 0.38f, 1.9f); ring(1.5f, 10.7f, 0.68f, 6); ring(8.5f, 10.7f, 0.68f, 6); dot(1.5f, 10.7f); dot(8.5f, 10.7f); ring(1.6f, 3.6f, 0.62f, 5); ring(8.4f, 3.6f, 0.62f, 5); arc(5f, 9.2f, 2.6f, 50f, 130f, 7) })
    /** Les mêmes figures, redessinées pour un écran couché. */
    private val LARGE = listOf(
        wide { wave(3.1f, 0.35f, 2f, 20); wave(4.6f, 0.45f, 2f, 20, PI.toFloat()); wave(6.3f, 0.45f, 2f, 20); wave(7.7f, 0.22f, 3f, 14) },
        wide { for (x in floatArrayOf(4f, 9.3f, 14.6f)) { ring(x, 4.4f, 0.75f, 5); arc(x, 4.9f, 1.85f, 5f, 175f, 9) }; for (x in floatArrayOf(1.3f, 6.65f, 11.95f, 17.3f)) { dot(x, 2.9f); dot(x, 7.0f) } },
        wide { for (i in 0..3) { val x = 2.9f + i * 4.27f; arc(x, 5.1f, 1.6f, 180f, 360f, 8); arc(x, 5.1f, 0.85f, 180f, 360f, 4) }; wave(6.7f, 0.25f, 4f, 20) },
        wide { orbit(4f, 4.6f, 1.5f, 7, 0.55f); orbit(9.3f, 4.6f, 1.5f, 7, -0.55f); orbit(14.6f, 4.6f, 1.5f, 7, 0.55f); for (x in floatArrayOf(4f, 9.3f, 14.6f)) dot(x, 4.6f); for (x in floatArrayOf(1.3f, 6.65f, 11.95f, 17.3f)) { dot(x, 3.2f); dot(x, 5.5f) }; wave(7.4f, 0.3f, 3f, 20) },
        wide { heart(9.3f, 4.6f, 0.17f, 20); heart(9.3f, 4.5f, 0.08f, 9); heart(3.6f, 4.6f, 0.125f, 13); heart(15f, 4.6f, 0.125f, 13); wave(7.8f, 0.12f, 3f, 16) },
        wide { for (side in floatArrayOf(-1f, 1f)) for (i in 0 until 20) { val a = 0.62f * sqrt(i * 7.2f); val r = 0.36f * a + 0.2f; dot(9.3f + side * (4.5f + r * cos(a * 1.75f)), 4.9f + r * 0.92f * sin(a * 1.75f)) }; dot(9.3f, 3.0f); dot(9.3f, 4.4f); dot(9.3f, 5.8f); dot(9.3f, 7.2f) },
        wide { for (k in 0..1) { val y = 3.2f + k * 2.5f; val o = if (k == 0) 0f else 1.3f; for (i in 0..6) { val x = 1.5f + o + i * 2.6f; if (x > 17.5f) continue; bar(x - 0.42f, y, 0.46f, -32f); bar(x + 0.42f, y, 0.46f, 32f); dot(x, y + 0.75f); dot(x - 0.62f, y + 1.05f); dot(x + 0.62f, y + 1.05f) } } },
        wide { ring(9.3f, 4.7f, 1.05f, 7); orbit(9.3f, 4.7f, 3.6f, 10, 0.38f, 1.75f); for (x in floatArrayOf(2.6f, 16f)) for (y in floatArrayOf(3.3f, 6.6f)) { ring(x, y, 0.72f, 5) }; arc(9.3f, 3.5f, 4.4f, 55f, 125f, 9) })
    val count get() = ALL.size
    fun pegs(i: Int, field: Field = TALL): List<Peg> = (if (field.wide) LARGE else ALL).let { it[i.mod(it.size)]() }
    fun game(i: Int, tier: Int, seed: Int = i, field: Field = TALL) = PegSim(pegs(i, field), PegSim.rules(tier, field), seed + 31 * tier, field)
}
