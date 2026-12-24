package com.goodbrainrot.app.ui.broom

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Ce que gagne la bonne arche. */
internal enum class Spell(val secs: Float) { LIGHT(14f), BUBBLE(22f), GIANT(8f), MAGNET(13f) }

/**
 * Le vol. Un doigt : posé, le balai monte ; levé, il redescend, avec du poids. Un choc ne finit jamais la partie d'un coup : le
 * balai tangue, perd des étoiles, un bouclier de lumière le protège un moment. Sans étoile, un choc l'arrête (jamais en mode doux).
 * Du calcul pur : pas d'image, pas de son, tout passe par [heard].
 */
internal class BroomFlight(val course: BroomCourse) {
    enum class Ev { STAR, BUMP, SAVED, SMASH, RIGHT, WRONG, ASK, PLACE, SURPRISE, RECORD, OVER, HOME }
    val mode = course.mode; var x = 0f; var y = 4.6f; var vy = 0f; var pitch = 0f; var hold = false; var time = 0f; var stars = mode.stars; var got = 0; var best = 0f
    /** Bouclier de lumière après un choc, tangage qui s'amortit, sort en cours et son reste. */
    var shield = 0f; var wobble = 0f; var spell: Spell? = null; var left = 0f; var size = 1f; var over = false; var home = false; var carried = 0f; var right = 0; var bumps = 0
    var heard: (Ev, Float, Float) -> Unit = { _, _, _ -> }
    private var place = 0; private var asked = -1; private var spells = course.seed and 3; private var surprised = -1; private var beaten = false; private var sound = 0
    /** Vitesse d'avance, plus lente juste après un choc. */
    val speed get() = mode.speed(x) * (1f - 0.35f * min(1f, wobble)) * (if (over || home) ending else 1f)
    private var ending = 1f
    /** Milieu du corps, au-dessus de la selle. */
    val mid get() = y + 0.52f * size

    fun step(dt: Float) { var r = min(dt, 0.1f); while (r > 1e-5f) { val h = min(r, 1f / 90f); tick(h); r -= h } }
    private fun tick(h: Float) {
        time += h; course.grow(x + 80f); if (over || home) { ending = max(0f, ending - h * 0.45f) }
        x += speed * h; shield = max(0f, shield - h); wobble = max(0f, wobble - h * 0.9f); val pl = kotlin.math.floor(x / mode.seg).toInt(); if (pl != place) { place = pl; heard(Ev.PLACE, x, y) }
        val s0 = course.surpriseAt(x); if (x >= s0 - 6f && surprised != pl) { surprised = pl; heard(Ev.SURPRISE, s0, y) }
        // la bulle du grand chaudron porte le balai
        val lifted = pl % 5 == 2 && x > s0 + 2f && x < s0 + course.surpriseLong - 1f; carried += ((if (lifted) 1f else 0f) - carried) * min(1f, h * 5f)
        val up = hold && !over; val a = (if (up) mode.lift else if (over) -mode.fall * 0.5f else -mode.fall) - vy * mode.drag; vy += a * h
        if (home || lifted) { vy += ((course.path(x + 1.2f) - mid) * 9f - vy * 5f - (a - 0f)) * h }
        else if (mode.help > 0f && !over) { val ahead = course.obst.firstOrNull { it.x > x - 0.6f }; if (ahead != null && ahead.x - x < speed * 1.6f) { val e = course.path(ahead.x) - mid; val free = mode.gap(x) - 1.0f; if (abs(e) > free) vy += (e - free * (if (e > 0f) 1f else -1f)).coerceIn(-2f, 2f) * 6.5f * mode.help * h } }
        y += vy * h; val lo = 0.95f; val hi = BroomCourse.TOP - 1.0f; if (y < lo) { y = lo; if (vy < 0f) vy *= -0.15f }; if (y > hi) { y = hi; if (vy > 0f) vy *= -0.15f }
        val want = atan2(vy, speed + 2.5f) * 0.85f + 0.22f * sn(time * 13f) * wobble; pitch += (want - pitch) * min(1f, h * 11f)
        if (left > 0f) { left -= h; if (left <= 0f) spell = null }; size += ((if (spell == Spell.GIANT) 1.55f else 1f) - size) * min(1f, h * 5f)
        gather(h); question(); if (!over && !home) bump()
        if (!beaten && best > 5f && x > best) { beaten = true; heard(Ev.RECORD, x, y) }
        if (mode.gentle && !home && x > mode.seg * 5f - 9f) { home = true; heard(Ev.HOME, x, y) }
    }
    private fun gather(h: Float) { val pull = if (spell == Spell.MAGNET) 4.6f else if (mode.gentle) 1.7f else 1.15f; for (s in course.stars) { if (s.got) continue; val px = s.x + s.dx - x - 0.2f; if (px > 6f) break; val py = s.y + s.dy - mid; val d = sqrt(px * px + py * py); if (d < pull) { val k = min(1f, h * (4f + 9f * (1f - d / pull))); s.dx -= px * k; s.dy -= py * k }; if (d < 0.72f * size) { s.got = true; stars++; got++; heard(Ev.STAR, x, mid) } } }
    private fun question() {
        val q = course.arches.firstOrNull { it.x > x - 1f && it.chosen == -2 } ?: return
        if (q.n > asked && q.x - x < speed * ASK) { asked = q.n; heard(Ev.ASK, q.x, y) }
        if (x >= q.x) { q.chosen = -1; for (i in q.ys.indices) if (abs(mid - q.ys[i]) < q.r + 0.15f) q.chosen = i
            if (q.chosen >= 0 && q.good >= 0) if (q.chosen == q.good) { right++; val s = Spell.entries[spells++ and 3]; spell = s; left = s.secs; heard(Ev.RIGHT, x, q.ys[q.chosen]) } else heard(Ev.WRONG, x, q.ys[q.chosen]) }
    }
    /** Trois boules : le corps, la tête, l'avant du balai ; un peu plus petites que ce qu'on voit. */
    private fun touches(o: Obst): Boolean { val tip = o.tipAt(time); for (i in 0..2) { val cx = x + BODY[i * 3] * size; val cy = y + BODY[i * 3 + 1] * size; val r = BODY[i * 3 + 2] * size; val dx = max(0f, abs(cx - o.x) - BroomCourse.WIDE); val dy = if (o.low) max(0f, cy - tip) else max(0f, tip - cy); if (dx * dx + dy * dy < r * r) return true }; return false }
    private fun bump() {
        for (o in course.obst) { if (o.x > x + 4f) break; if (o.hitAt >= 0f || o.leanAt >= 0f || o.x < x - 3f || !touches(o)) continue
            if (size > 1.2f) { o.hitAt = time; heard(Ev.SMASH, o.x, mid); continue }
            if (shield > 0f) continue
            if (spell == Spell.BUBBLE) { spell = null; left = 0f; shield = SHIELD; away(o); heard(Ev.SAVED, x, mid); return }
            bumps++; wobble = 1f; shield = SHIELD; away(o); val lost = min(stars, max(5, stars / 2)); if (stars == 0 && !mode.gentle) { over = true; heard(Ev.OVER, x, mid) } else { stars -= lost; lastLost = lost; heard(Ev.BUMP, x, mid) }; return }
    }
    var lastLost = 0; private set
    private fun away(o: Obst) { o.leanAt = time; vy = if (o.low) max(vy, 2.6f) else min(vy, -2.6f) }
    companion object { const val SHIELD = 2.6f
        /** La question est dite [ASK] secondes avant les arches, qui apparaissent ensuite, [SEEN] secondes avant (doux, puis les autres). */
        const val ASK = 4.9f; fun seen(gentle: Boolean) = if (gentle) 3.3f else 2.5f
        private val BODY = floatArrayOf(-0.05f, 0.25f, 0.36f, 0.10f, 0.92f, 0.24f, 0.85f, 0.08f, 0.13f) }
}
