package com.goodbrainrot.app.ui.broom

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Le vol. Un doigt : posé, le balai monte ; levé, il redescend, avec du poids. Un choc coûte un cœur :
 * le balai tangue, un bouclier de lumière le protège un court moment. Sans cœur, le vol est fini. En mode doux, pas de cœurs : un choc
 * coûte quelques étoiles et n'arrête jamais.
 * Du calcul pur : pas d'image, pas de son, tout passe par [heard].
 */
internal class BroomFlight(val course: BroomCourse) {
    enum class Ev { STAR, BUMP, GRAZE, SMASH, POP, CROSS, BOLT, ARCHES, POWER, FADE, PLACE, SURPRISE, RECORD, OVER, HOME }
    val mode = course.mode; var x = 0f; var y = 4.6f; var vy = 0f; var pitch = 0f; var hold = false; var time = 0f; var stars = mode.stars; var got = 0; var best = 0f
    /** Bouclier de lumière après un choc, tangage qui s'amortit, sort en cours et son reste. */
    var shield = 0f; var wobble = 0f; var spell: Spell? = null; var left = 0f; var size = 1f; var over = false; var home = false; var carried = 0f; var bumps = 0; var lives = mode.lives; private set
    /** Les éclairs qui restent à la baguette, et le dernier parti : quand, et vers où. */
    var bolts = 0; private set; var boltAt = -9f; private set; var boltX = 0f; private set; var boltY = 0f; private set
    val ghost get() = spell == Spell.GHOST && !over
    private var rain = 0f; private var drops = 0
    var heard: (Ev, Float, Float) -> Unit = { _, _, _ -> }
    private var place = 0; private var asked = -1; private var surprised = -1; private var beaten = false
    /** Vitesse d'avance, plus lente juste après un choc. */
    val speed get() = mode.speed(x) * (1f - 0.35f * min(1f, wobble)) * (if (over || home) ending else 1f)
    private var ending = 1f
    /** Milieu du corps, au-dessus de la selle. */
    val mid get() = y + 0.52f * size

    /** La démonstration : le balai suit le bon chemin tout seul et vise la meilleure arche. */
    fun pilot() { val q = course.arches.firstOrNull { it.chosen == -2 && it.x > x }; val to = if (q != null && q.x - x < speed * 2.6f) q.gates.first { it.best }.yAt(time + 0.25f) else course.path(x + speed * 0.30f + 0.3f); hold = to > mid + vy * 0.20f }

    fun step(dt: Float) { var r = min(dt, 0.1f); while (r > 1e-5f) { val h = min(r, 1f / 90f); tick(h); r -= h } }
    private fun tick(h: Float) {
        time += h; course.grow(x + 80f); if (over || home) { ending = max(0f, ending - h * 0.45f) }
        x += speed * h; shield = max(0f, shield - h); wobble = max(0f, wobble - h * 0.9f); val pl = kotlin.math.floor(x / mode.seg).toInt(); if (pl != place) { place = pl; heard(Ev.PLACE, x, y) }
        val s0 = course.surpriseAt(x); if (x >= s0 - 6f && surprised != pl) { surprised = pl; heard(Ev.SURPRISE, s0, y) }
        // la bulle du grand chaudron porte le balai
        val lifted = course.placeOf(pl) == 2 && x > s0 + 2f && x < s0 + course.surpriseLong - 1f; carried += ((if (lifted) 1f else 0f) - carried) * min(1f, h * 5f)
        val up = hold && !over; val a = (if (up) mode.lift else if (over) -mode.fall * 0.5f else -mode.fall) - vy * mode.drag; vy += a * h
        if (home || lifted) { vy += ((course.path(x + 1.2f) - mid) * 9f - vy * 5f - (a - 0f)) * h }
        else if (mode.help > 0f && !over) { val ahead = course.obst.firstOrNull { it.x > x - 0.6f }; if (ahead != null && ahead.x - x < speed * 1.6f) { val e = course.path(ahead.x) - mid; val free = mode.gap(x) - 1.0f; if (abs(e) > free) vy += (e - free * (if (e > 0f) 1f else -1f)).coerceIn(-2f, 2f) * 6.5f * mode.help * h } }
        y += vy * h; val lo = 0.95f; val hi = BroomCourse.TOP - 1.0f; if (y < lo) { y = lo; if (vy < 0f) vy *= -0.15f }; if (y > hi) { y = hi; if (vy > 0f) vy *= -0.15f }
        val want = atan2(vy, speed + 2.5f) * 0.85f + 0.22f * sn(time * 13f) * wobble; pitch += (want - pitch) * min(1f, h * 11f)
        // le pouvoir s'éteint : la lumière protège encore un instant
        if (left > 0f) { left -= h; if (left <= 0f) end(if (spell == Spell.GHOST || spell == Spell.TINY) 1.6f else 0f) }; size += ((if (spell == Spell.TINY) SMALL else 1f) - size) * min(1f, h * 5f); if (!over && !home) { if (spell == Spell.SHOWER) pour(h); if (spell == Spell.WAND) cast() }
        gather(h); pass(); if (!over && !home) bump()
        if (!beaten && best > 5f && x > best) { beaten = true; heard(Ev.RECORD, x, y) }
        if (mode.gentle && !home && x > mode.seg * 5f - 9f) { home = true; heard(Ev.HOME, x, y) }
    }
    /** L'objet [s] est pris : il remplace celui d'avant. */
    internal fun take(s: Spell) { spell = s; left = s.secs; bolts = if (s == Spell.WAND) BOLTS else 0; rain = 0f }
    /** Le pouvoir s'éteint ; une lumière protège encore [safe] secondes. */
    private fun end(safe: Float) { left = 0f; spell = null; bolts = 0; shield = max(shield, safe); heard(Ev.FADE, x, mid) }
    /** La pluie : des étoiles naissent devant, en rubans, et filent vers le balai. */
    private fun pour(h: Float) { rain += h; while (rain > DROP) { rain -= DROP; val k = drops++; course.stars.add(Star(x + 7.5f, (mid + 1.9f * sn(k * 0.55f) * (if (k % 2 == 0) 1f else -1f)).coerceIn(0.8f, BroomCourse.TOP - 0.6f))) } }
    /** La baguette vise tout ce qui approche et n'est pas déjà tombé ; un éclair, un passage dégagé. */
    private fun cast() { if (time - boltAt < 0.16f) return; val o = course.obst.firstOrNull { it.x > x + 0.8f && it.x < x + speed * 0.75f + 2f && it.hitAt < 0f && it.leanAt < 0f } ?: return; for (a in course.obst) if (abs(a.x - o.x) < 0.1f && a.hitAt < 0f) a.hitAt = time; boltAt = time; boltX = o.x; boltY = o.tipAt(time) + (if (o.low) -0.9f else 0.9f); stars += LOOT; got += LOOT; heard(Ev.BOLT, o.x, boltY); if (--bolts <= 0) end(0.4f) }
    private fun gather(h: Float) { val pull = if (spell == Spell.SHOWER) 7.5f else if (mode.gentle) 1.7f else 1.15f; for (s in course.stars) { if (s.got) continue; val px = s.x + s.dx - x - 0.2f; if (px > 8f) continue; val py = s.y + s.dy - mid; val d = sqrt(px * px + py * py); if (d < pull) { val k = min(1f, h * (4f + 9f * (1f - d / pull))); s.dx -= px * k; s.dy -= py * k }; if (d < 0.72f * size) { s.got = true; stars++; got++; heard(Ev.STAR, x, mid) } } }
    /** Les arches apparaissent, puis on passe dans l'une d'elles, ou à côté : rien n'est perdu. */
    private fun pass() {
        val q = course.arches.firstOrNull { it.x > x - 1f && it.chosen == -2 } ?: return
        if (q.n > asked && q.x - x < speed * seen(mode.gentle)) { asked = q.n; heard(Ev.ARCHES, q.x, y) }
        if (x < q.x) return; val slack = if (mode.gentle) 0.35f else 0.15f; val i = q.gates.indices.filter { abs(mid - q.gates[it].yAt(time)) < q.gates[it].r + slack }.minByOrNull { abs(mid - q.gates[it].yAt(time)) - q.gates[it].r } ?: -1; q.chosen = i
        if (i >= 0 && !over) { val g = q.gates[i]; take(g.spell); heard(Ev.POWER, x, g.yAt(time)) }
    }
    /** Quatre boules (le corps, la tête, l'avant du balai, les jambes), un peu plus petites que ce qu'on voit, contre la forme de l'obstacle. */
    internal fun touches(o: Obst): Boolean {
        val tip = o.tipAt(time); val f = o.shape; val up = if (o.low) -1f else 1f
        for (i in 0 until BODY.size / 3) {
            val cx = abs(x + BODY[i * 3] * size - o.x); val r = BODY[i * 3 + 2] * size; val d = (y + BODY[i * 3 + 1] * size - tip) * up
            for (k in 0 until f.size / 2) { val a = f[k * 2]; val b = if (k * 2 + 2 < f.size) f[k * 2 + 2] else 99f; val dx = max(0f, cx - f[k * 2 + 1]); val dy = max(0f, max(a - d, d - b)); if (dx * dx + dy * dy < r * r) return true }
        }
        return false
    }
    private fun bump() {
        for (o in course.obst) { if (o.x > x + 4f) break; if (o.hitAt >= 0f || o.leanAt >= 0f || o.x < x - 3f || !touches(o)) continue
            // fantôme : on passe au travers, l'obstacle frémit et laisse une brume
            if (ghost) { if (o.x != crossed) { crossed = o.x; heard(Ev.CROSS, o.x, mid) }; continue }
            if (spell == Spell.BUBBLE) { o.hitAt = time; stars += LOOT; got += LOOT; heard(Ev.POP, o.x, mid); end(1.1f); continue }
            // sous le bouclier, l'obstacle s'écarte et s'entend, mais ne coûte rien : on ne passe jamais au travers
            if (shield > 0f) { away(o); heard(Ev.GRAZE, o.x, mid); continue }
            bumps++; wobble = 1f; shield = SHIELD; away(o); if (mode.gentle) { lastLost = min(stars, LOST); stars -= lastLost } else lives--; if (lives <= 0 && !mode.gentle) { over = true; heard(Ev.OVER, x, mid) } else heard(Ev.BUMP, x, mid); return }
    }
    var lastLost = 0; private set
    private var crossed = -99f
    private fun away(o: Obst) { o.leanAt = time; vy = if (o.low) max(vy, 2.6f) else min(vy, -2.6f) }
    companion object { const val SHIELD = 1.5f
        /** Les étoiles que rend un obstacle tombé, celles que coûte un choc en mode doux. */
        const val LOOT = 2; const val LOST = 3
        /** Les éclairs d'une baguette, la taille donnée par la potion, le temps entre deux étoiles de la pluie. */
        const val BOLTS = 4; const val SMALL = 0.45f; private const val DROP = 0.13f
        /** Les arches apparaissent tant de secondes avant qu'on les atteigne. */
        fun seen(gentle: Boolean) = if (gentle) 3.4f else 2.9f
        private val BODY = floatArrayOf(-0.05f, 0.25f, 0.36f, 0.10f, 0.92f, 0.24f, 0.85f, 0.08f, 0.13f, 0.12f, -0.16f, 0.13f) }
}
