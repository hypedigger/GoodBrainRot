package com.goodbrainrot.app.ui.puffer

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Ce que la mer raconte à l'interface. */
internal sealed interface PufferEvent {
    object Swell : PufferEvent
    object Shrink : PufferEvent
    class Eat(val x: Float, val y: Float, val row: Int) : PufferEvent
    class Feast(val x: Float, val y: Float) : PufferEvent
    /** Trop gonflé pour avaler : la lueur glisse sur son ventre. */
    class Slip(val x: Float, val y: Float) : PufferEvent
    class Boing(val x: Float, val y: Float) : PufferEvent
    class Pearl(val x: Float, val y: Float) : PufferEvent
    class Ouch(val left: Int) : PufferEvent
    object Over : PufferEvent
}

/** Selon l'âge : cœurs, vitesse au départ et au plus fort, ouverture des passages. */
internal class PufferRules(val hearts: Int, val slow: Float, val fast: Float, val gap: Float, val rockHurts: Boolean) {
    companion object {
        val SMALL = PufferRules(5, 2.1f, 2.9f, 4.9f, false)
        val MIDDLE = PufferRules(3, 2.6f, 4.4f, 4.1f, true)
        val BIG = PufferRules(3, 3.0f, 5.8f, 3.6f, true)
    }
}

internal class Glow(val x: Float, val y: Float, val row: Int, val pearl: Boolean = false) { var eaten = false; var slipped = false }
internal class Urchin(var x: Float, var y: Float, val r: Float, val sway: Float) { val y0 = y; var vx = 0f; var vy = 0f; var hit = false; var turn = 0f }
/** Deux rochers face à face, l'un pend, l'autre monte ; on passe entre [low] et [high]. */
internal class Pass(val x: Float, val low: Float, val high: Float, val look: Int) { var touched = false }

/**
 * Le poisson-lune : appuyer le gonfle, il monte et les oursins rebondissent sur lui ; lâcher le dégonfle, il coule, se
 * faufile et peut manger le plancton. Calcul pur, au pas fixe. La mer fait 10 de haut ; le poisson garde sa place et la mer
 * défile.
 */
internal class PufferWorld(val rules: PufferRules, seed: Long) {
    private val rnd = java.util.Random(seed)
    val events = ArrayDeque<PufferEvent>()
    val glows = ArrayList<Glow>(); val urchins = ArrayList<Urchin>(); val passes = ArrayList<Pass>()
    var hold = false
    /** Chemin parcouru : l'abscisse du poisson. */
    var x = 0f; private set
    var y = 5f; private set
    var vy = 0f; private set
    /** 0 dégonflé, 1 tout rond. */
    var size = 0f; private set
    var speed = rules.slow; private set
    var score = 0; private set
    var hearts = rules.hearts; private set
    var over = false; private set
    /** Secondes encore à l'abri après un choc. */
    var safe = 0f; private set
    var time = 0f; private set
    val r get() = SLIM + (ROUND - SLIM) * size
    private var acc = 0f; private var built = 9f; private var row = 0; private val eaten = HashMap<Int, Int>(); private val rows = HashMap<Int, Int>(); private var metres = 0; private var was = false; private var last = 5f

    init { grow() }

    fun step(dt: Float) { acc += min(dt, 0.05f); while (acc >= H) { acc -= H; sub() } }

    private fun sub() {
        time += H
        if (hold != was && !over) { was = hold; events.add(if (hold) PufferEvent.Swell else PufferEvent.Shrink) }
        size += ((if (hold && !over) 1f else 0f) - size) * (1f - exp(-(if (hold) 11f else 9f) * H))
        val want = if (over) -1.6f else SINK + (RISE - SINK) * size
        vy += (want - vy) * (1f - exp(-5.2f * H)); y += vy * H
        val lo = FLOOR + r; val hi = CEIL - r
        if (y < lo) { y = lo; vy = max(0f, vy) }; if (y > hi) { y = hi; vy = min(0f, vy) }
        for (u in urchins) { u.turn += H * (if (u.hit) 9f else 0.5f); if (u.hit) { u.x += (u.vx + speed) * H; u.y += u.vy * H; u.vy -= 3f * H } else u.y = u.y0 + 0.45f * sin(time * u.sway + u.x0()) }
        if (over) return
        speed = min(rules.fast, rules.slow + (rules.fast - rules.slow) * x / 260f); x += speed * H
        safe = max(0f, safe - H)
        val m = x.toInt(); if (m > metres) { score += m - metres; metres = m }
        touch(); if (x + 26f > built) grow(); drop()
    }
    private fun Urchin.x0() = y0 * 3.1f

    private fun touch() {
        for (g in glows) if (!g.eaten) {
            val d = hypot(g.x - x, g.y - y)
            if (size < 0.45f) { if (d < r + 0.42f) { g.eaten = true
                if (g.pearl) { score += 100; events.add(PufferEvent.Pearl(g.x, g.y)) } else { score += 10; val n = (eaten[g.row] ?: 0) + 1; eaten[g.row] = n; events.add(PufferEvent.Eat(g.x, g.y, n)); if (n == rows[g.row]) { score += 50; events.add(PufferEvent.Feast(g.x, g.y)) } } } }
            else if (!g.slipped && d < r + 0.1f) { g.slipped = true; events.add(PufferEvent.Slip(g.x, g.y)) }
        }
        for (u in urchins) if (!u.hit) {
            val d = hypot(u.x - x, u.y - y); if (d > r + u.r * 0.86f) continue
            if (size > 0.5f) { u.hit = true; val nx = (u.x - x) / d; val ny = (u.y - y) / d; u.vx = 5f + 3f * abs(nx); u.vy = 5.5f * ny + 1.5f; score += 30; events.add(PufferEvent.Boing(u.x, u.y)) }
            else if (safe <= 0f) { u.hit = true; u.vx = 2.5f; u.vy = if (u.y > y) 4f else -3f; hurt() }
        }
        for (p in passes) {
            if (abs(p.x - x) > HALF + r) continue
            // les bords des rochers sont ronds : on glisse dessus plutôt que de s'y cogner de face
            val e = 1f - (abs(p.x - x) / (HALF + r)).coerceIn(0f, 1f); val top = p.high + 1.2f * (1f - min(1f, e * 2.2f)); val low = p.low - 1.2f * (1f - min(1f, e * 2.2f))
            val hitTop = y + r > top; val hitLow = y - r < low; if (!hitTop && !hitLow) continue
            if (hitTop) { y = max(low + r, top - r); vy = min(vy, -2.4f) } else { y = min(top - r, low + r); vy = max(vy, 2.4f) }
            if (!p.touched) { p.touched = true; if (rules.rockHurts && safe <= 0f) hurt() else events.add(PufferEvent.Boing(x, y)) }
        }
    }
    private fun hurt() { hearts--; safe = 1.8f; events.add(PufferEvent.Ouch(hearts)); if (hearts <= 0) { over = true; events.add(PufferEvent.Over) } }

    /** La suite de la mer : un passage étroit, puis un banc de lueurs, puis des oursins ; jamais deux difficultés au même endroit. */
    private fun grow() {
        while (built < x + 34f) {
            val hard = min(1f, built / 260f)
            when (rnd.nextInt(if (built < 16f) 1 else 5)) {
                0, 1 -> { // un banc qui ondule, qu'on suit en appuyant par petits coups
                    val n = 6 + rnd.nextInt(5); val y0 = near(2.4f); val a = 0.5f + 1.1f * rnd.nextFloat(); val f = 0.55f + 0.35f * rnd.nextFloat(); row++; rows[row] = n
                    for (k in 0 until n) glows.add(Glow(built + k * 0.95f, (y0 + a * sin(k * f)).coerceIn(1.4f, 8.6f), row)); last = glows.last().y; built += n * 0.95f + 3f }
                2 -> { // un passage : il faut être mince
                    val gap = rules.gap - 0.5f * hard; val c = near(1.8f).coerceIn(FLOOR + 1.0f + gap / 2f, CEIL - 1.0f - gap / 2f); passes.add(Pass(built + 2.4f, c - gap / 2f, c + gap / 2f, rnd.nextInt(3)))
                    row++; rows[row] = 3; for (k in 0..2) glows.add(Glow(built + 1.5f + k * 0.9f, c, row)); last = c; built += 7.2f + 1.5f * (1f - hard) }
                3 -> { // des oursins en travers : gonfle-toi
                    val n = 1 + rnd.nextInt(if (hard > 0.4f) 3 else 2); val c = near(1.6f); for (k in 0 until n) urchins.add(Urchin(built + 2.5f + k * 1.9f, (c + (k - (n - 1) / 2f) * 1.3f).coerceIn(1.6f, 8.4f), 0.52f, 1.1f + 0.5f * rnd.nextFloat())); last = c; built += 6.5f + n * 1.9f }
                else -> { // une perle tout en haut ou tout en bas
                    val up = rnd.nextBoolean(); glows.add(Glow(built + 2.6f, if (up) 8.4f else 1.3f, 0, pearl = true)); last = if (up) 7.4f else 2.4f; built += 5.6f }
            }
        }
    }
    /** Une hauteur qu'on peut atteindre depuis la précédente. */
    private fun near(d: Float) = (last + (rnd.nextFloat() * 2f - 1f) * d).coerceIn(2.2f, 7.8f)
    private fun drop() { glows.removeAll { it.x < x - 12f }; urchins.removeAll { it.x < x - 12f || it.y < -4f || it.x > x + 40f && it.hit }; passes.removeAll { it.x < x - 14f } }

    companion object {
        const val H = 1f / 120f
        const val SLIM = 0.46f; const val ROUND = 1.02f
        const val FLOOR = 0.7f; const val CEIL = 9.7f
        const val SINK = -3.7f; const val RISE = 4.1f
        /** Demi-largeur des rochers. */
        const val HALF = 0.95f
    }
}
