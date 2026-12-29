package com.goodbrainrot.app.ui.dragon

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Le feu de l'enfant sur le dragon rival : trois farces qui reviennent l'une après l'autre. La suie : tout noir, il tousse, culbute et laisse
// tomber des perles. Le duel de flammes : il se retourne et souffle aussi ; tenir le feu le repousse. La queue en feu : il file en laissant
// des cerceaux de flammes à suivre. Personne n'a mal, et rien ne se perd. Règles seulement, sans image ni son.
// ===========================================================================

/** Un cerceau de flammes laissé par la queue du rival ; [state] : 0 pas encore allumé, 1 en feu, 2 traversé. */
internal class Flare(val t: Float, val x: Float, val y: Float, val r: Float) { var state = 0; var age = 0f }

internal class Burn(private val s: WingSim, private val rival: Rival) {
    companion object { const val NONE = -1; const val SOOT = 0; const val CLASH = 1; const val TRAIL = 2; const val TURN = 0.7f; const val SLOTS = 7
        /** Ce qu'il faut de chemin libre, en mètres, pour que chaque farce finisse avant la grande créature. */
        private val ROOM = floatArrayOf(200f, 280f, 290f) }
    /** L'ordre : la suie d'abord, la plus facile à comprendre. Les petits n'ont rien à tenir : ni duel de flammes. */
    val order = if (s.band == 0) intArrayOf(SOOT, TRAIL) else intArrayOf(SOOT, CLASH, TRAIL)
    var kind = NONE; private set
    /** Depuis le début de la farce en cours ; combien ont commencé. */
    var time = 0f; private set
    var count = 0; private set
    /** Le rival, tel que le souffle le vise. */
    val mark = Target(Target.RIVAL, 0f, 0f, 0f, 4f, -1)
    /** Noir de suie, de 0 à 1 ; combien de fois il a toussé. */
    var soot = 0f; private set
    var coughs = 0; private set
    /** Où les deux flammes se rencontrent : 0 chez nous, 1 chez lui. */
    var meet = 0.5f; private set
    var won = false; private set
    /** Combien de duels se sont finis en petite fumée. */
    var fizzles = 0; private set
    /** Le feu au bout de sa queue, de 0 à 1. */
    var tail = 0f; private set
    val flares = ArrayList<Flare>(); var taken = 0; private set
    /** Ce qu'il laisse tomber : un aimant, un piment, un coffre, toujours les mêmes, qui resservent. */
    val gifts = listOf(Prize.MAGNET, Prize.BLAZE, Prize.CHEST).map { Prize(-900f, 0f, 0f, it, -1).also { q -> q.state = 2 } }
    private val end = s.stopAt - 70f; private var rest = 1f; private var cough = 0f; private val rain = ArrayList<Orb>(); private val o = FloatArray(3); private var r0 = 0f; private var span = 1f; private var amp = 0f
    private val next: Int get() = order[count % order.size]
    val clashing: Boolean get() = kind == CLASH && !won
    /** Une farce est prête : il n'y manque que la distance. */
    val ripe: Boolean get() = kind == NONE && rest <= 0f && s.r + ROOM[next] < end
    /** Le feu l'atteindrait-il ? Alors on le montre. L'éventail est très large : il n'y a pas à viser. */
    val open: Boolean get() = ripe && rival.mood == Rival.Mood.AHEAD && rival.since > 1f && near()
    private fun near(): Boolean { val d = mark.t - s.t; return rival.gap > 10f && d < 52f && abs(mark.x - s.x) < 14f + d * 0.8f && abs(mark.y - s.y) < 14f + d * 0.6f }

    /** L'enfant souffle. */
    fun warm(dt: Float) { if (!open) return; mark.heat += if (s.blaze > 0f) dt * 2f else dt; if (mark.heat > 0.14f + (mark.t - s.t) / 95f) light() }
    private fun light() {
        kind = next; count++; time = 0f; mark.heat = 0f; won = false; s.earn(if (s.active) 10 else 3)
        when (kind) { SOOT -> { cough = 1.25f; shower(16, 30f); give(gifts[0], 58f, 1f, 0.45f); give(gifts[1], 96f, -1f, 0.8f); s.tell(WingEvent.SOOTY) }; CLASH -> { meet = 0.5f; s.tell(WingEvent.CLASH) }; else -> { lay(); rival.hop(); s.tell(WingEvent.SINGED) } }
    }
    private fun over(pause: Float) { kind = NONE; rest = pause; mark.heat = 0f }
    /** La grande créature approche : tout s'arrête là, sans laisser de trace. */
    private fun quit() { if (kind != NONE) over(99f); for (f in flares) if (f.state == 0) f.state = 2; for (g in gifts) if (g.state == 0 && g.t > s.stopAt - 30f) g.state = 2 }

    fun step(t0: Float, dt: Float) {
        s.route(rival.r, rival.ox, rival.oy + 0.4f, o); mark.x = o[0]; mark.y = o[1]; mark.t = o[2]; rest = max(0f, rest - dt); time += dt
        if (s.fire < 0.3f) mark.heat = max(0f, mark.heat - dt * 0.5f)
        for (q in rain) q.drop = max(0f, q.drop - dt); rain.removeAll { it.drop <= 0f }; for (g in gifts) { g.drop = max(0f, g.drop - dt); if (g.state == 0 && g.t < s.r - 12f) g.state = 2 }
        if (s.r > end || rival.mood == Rival.Mood.AWAY) quit()
        val black = kind == SOOT || (soot > 0f && rival.mood == Rival.Mood.BEHIND && rival.gap > -22f); soot = if (black) min(1f, soot + dt * 7f) else max(0f, soot - dt * (if (rival.mood == Rival.Mood.BEHIND) 9f else 1.2f))
        if (black && soot > 0.9f) { cough -= dt; if (cough < 0f && rival.gap > -13f) { cough = 0.8f; coughs++; s.tell(WingEvent.COUGH) } }
        when (kind) {
            SOOT -> if (rival.mood != Rival.Mood.AHEAD || time > 8f) over(6f)
            CLASH -> if (won) { if (rival.mood != Rival.Mood.AHEAD || time > 6f) over(6f) } else { val go = (s.fireHeld || s.blaze > 0f) && s.fire > 0.4f
                if (time > TURN) meet += dt * (if (go) (if (s.band == 2) 0.21f else 0.27f) * (1f + 0.7f * sin(time * 6f)) else if (s.band == 2) -0.40f else -0.30f)
                if (meet >= 1f) { meet = 1f; won = true; time = 0f; give(gifts[2], 62f, 0f, 0.5f); shower(6, 34f); s.earn(10); s.surge(1.6f); s.tell(WingEvent.GAVE) } else if (meet <= 0f) { meet = 0f; fizzles++; over(6f); s.tell(WingEvent.FIZZ) } }
            TRAIL -> { val last = flares.last().t; if (s.r > last + 4f || time > 16f) { if (taken == flares.size) { s.earn(15); s.tell(WingEvent.TRAIL) }; over(6f) } }
        }
        tail = if (kind == TRAIL && rival.r < flares.last().t + 12f) min(1f, tail + dt * 5f) else max(0f, tail - dt * 1.4f)
        for ((i, f) in flares.withIndex()) { if (f.state > 0) f.age += dt
            if (f.state == 0 && kind == TRAIL && rival.r > f.t) { f.state = 1; f.age = 0f; if (i > 0) { val a = flares[i - 1]; for (j in 1..2) { val q = mix(a.t, f.t, j / 3f); pearl(q, wayX(q), wayY(q), 0.35f) } } }
            if (f.state == 1 && f.t in t0..s.r) { val dx = f.x - s.ox; val dy = f.y - s.oy; if (dx * dx + dy * dy < f.r * f.r * 1.2f) { f.state = 2; f.age = 0f; taken++; s.earn(if (s.active) 4 else 1); s.surge(1.5f); s.tell(WingEvent.HOOP, 0f, taken) } } }
    }

    // ------------------------------------------------------------------ ce qu'il laisse tomber
    private fun floor(q: Float, x: Float) = max(s.land.at(s.plan.px(q) + x, q) + 5f, s.plan.water + 4f) - s.plan.py(q)
    /** Une perle qui part de lui et tombe à sa place ; elle ne compte pas dans ce que vaut un vol. */
    private fun pearl(q: Float, x: Float, y: Float, fall: Float) { if (q > end + 30f) return; val b = max(y, floor(q, x)); if (!s.course.free(q, x, b)) return; val p = Orb(q, x, b, true); p.drop = fall; p.fall = fall; p.sx = mark.x; p.sy = mark.y; p.st = mark.t; rain += p; val at = s.orbs.indexOfFirst { it.t > q }; s.orbs.add(if (at < 0) s.orbs.size else at, p) }
    private fun shower(n: Int, from: Float) { for (i in 0 until n) { val q = s.r + from + i * 5.4f; val a = i * 0.95f; pearl(q, s.course.lx(q) + 4.6f * sin(a) + 2f * (chance(i, s.seedOf + count) - 0.5f), s.course.ly(q) + 2.8f * sin(a * 0.7f + 1f), 0.45f + i * 0.045f) } }
    /** Un objet tout près de la ligne, à droite ou à gauche. */
    private fun give(g: Prize, far: Float, side: Float, fall: Float) { var q = s.r + far; /* pas contre un trésor du bord */ while (s.prizes.any { it.state == 0 && abs(it.t - q) < 24f }) q += 8f; if (q > end + 30f) return; val l = s.course.lx(q); val w = s.plan.half(q) * 0.9f; for (e in floatArrayOf(5.5f, 3f, 0f, -4f)) { val x = (l + side * e).coerceIn(-w, w); val y = max(s.course.ly(q) + 0.5f, floor(q, x) + 1f); if (!s.course.free(q, x, y, 1f) && e > -4f) continue; g.t = q; g.x = x; g.y = y; g.state = 0; g.age = 0f; g.drop = fall; g.fall = fall; g.sx = mark.x; g.sy = mark.y; g.st = mark.t; return } }

    // ------------------------------------------------------------------ les cerceaux de flammes
    private fun bow(q: Float) = sin(sat((q - r0) / span) * 2f * PI.toFloat())
    fun wayX(q: Float): Float { val w = s.plan.half(q) * 0.92f; return (s.course.lx(q) + amp * bow(q)).coerceIn(-w, w) }
    fun wayY(q: Float): Float = max(s.course.ly(q) + abs(amp) * 0.35f * bow(q + span * 0.25f) * step01(0f, 0.12f, (q - r0) / span) * step01(1f, 0.88f, (q - r0) / span), floor(q, wayX(q)) + 3f)
    /** Le dragon de l'enfant penche de lui-même vers la traînée, comme il suit les perles. */
    fun leads(q: Float) = kind == TRAIL && q > r0 && q < r0 + span
    /** Le prochain cerceau à portée. */
    val goal: Flare? get() = if (kind != TRAIL) null else flares.firstOrNull { it.state < 2 && it.t > s.r + 1f && it.t < s.r + 40f }
    /** Une courbe d'un côté puis de l'autre, là où rien ne gêne ; à défaut, la ligne elle-même. */
    private fun lay() {
        flares.clear(); taken = 0; val n = if (s.band == 0) 6 else SLOTS; val gap = if (s.band == 0) 20f else 21f; r0 = rival.r + 22f; span = gap * n; val wide = if (s.band == 0) 5f else if (s.band == 1) 6.5f else 7.5f; val g = if (chance(count, s.seedOf + 17) < 0.5f) 1f else -1f
        var best = 0f; var most = -1
        for (k in floatArrayOf(1f, -1f, 0.6f, -0.6f, 0.3f, 0f, 9f)) { // (au dernier tour, on garde la meilleure)
            amp = if (k == 9f) best else wide * k * g; flares.clear(); var bad = 0; var u = r0 - 14f; while (u < r0 + span + 14f) { val x = wayX(u); /* ni pilier ni courant d'air qui emporte loin des cerceaux */ if (!s.course.free(u, x, wayY(u), 1f) || s.drafts.any { abs(it.t - u) < it.r && abs(it.x - x) < it.r + 2f }) bad++; u += 4f }
            for (i in 0 until n) { val q = r0 + (i + 0.5f) * gap; val x = wayX(q); val y = wayY(q); if (!s.course.free(q, x, y, 2f) || s.hoops.any { abs(it.t - q) < 8f } || s.prizes.any { abs(it.t - q) < 9f && abs(it.x - x) < 9f } || s.land.solids.near(s.plan.px(q) + x, s.plan.py(q) + y, q, 4.5f)) continue; flares += Flare(q, x, y, if (s.band == 0) 7f else if (s.band == 1) 6f else 5.2f) }
            val v = flares.size - 2 * bad; if (bad == 0 && flares.size >= n - 1) return; if (v > most || k == 1f) { most = v; best = amp } }
        if (flares.isEmpty()) { val q = r0 + span * 0.5f; flares += Flare(q, wayX(q), wayY(q), 6f) }
    }
}
