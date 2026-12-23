package com.goodbrainrot.app.ui.little

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.goodbrainrot.app.ui.fitGrid
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Les paires : sur les cordes à linge, chaque chaussette attend sa jumelle à côté d'une pince vide. On la prend dans le
 * tas, on l'accroche ; la corde ploie, les deux chaussettes se balancent et un cœur s'envole.
 */
internal class PairsGame(private val looks: List<SockLook>, rnd: Random) : LittleGame() {
    private class Line(val y: Float, val x0: Float, val x1: Float, val pegs: ArrayList<Peg> = ArrayList())
    /** [bounce] : la corde qui ploie à cet endroit. */
    private class Peg(var x: Float = 0f, var y: Float = 0f) { val bounce = Bounce(k = 210f, c = 5.5f); val glow = Bounce() }

    /** La chaussette déjà accrochée de chaque paire (dessinée comme une chose posée). */
    private val hung = looks.mapIndexed { i, _ -> Toy(100 + i, "hung$i").apply { placed = true; pivot = -0.5f; swing = 5f; homeRot = 0f } }
    private val pegsA = looks.map { Peg() }
    private val pegsB = looks.map { Peg() }
    private var lines = emptyList<Line>()
    private var mat: Mat? = null
    private var sockH = 0f
    /** La paire [i] a sa jumelle à droite, une fois sur deux à gauche. */
    private val swapped = looks.map { rnd.nextInt(3) == 0 }
    private var placeOf = looks.map { Path() }

    init { looks.indices.shuffled(rnd).forEach { i -> toys.add(Toy(i, "sock$i").apply { swing = 14f }) } }

    override fun arrange() {
        val b = area.box; val n = looks.size
        val ropes = if (area.land) Rect(b.left, b.top, b.left + b.width * 0.63f, b.bottom) else Rect(b.left, b.top, b.right, b.top + b.height * (if (n > 4) 0.62f else 0.64f))
        val heap = if (area.land) Rect(ropes.right + 14f * dp, b.top + b.height * 0.06f, b.right, b.bottom) else Rect(b.left, ropes.bottom + 12f * dp, b.right, b.bottom)
        val inner = Rect(ropes.left + 16f * dp, ropes.top, ropes.right - 16f * dp, ropes.bottom)
        // une paire et sa pince : un peu plus large que deux chaussettes, un peu plus haute à cause de la corde
        val f = fitGrid(n, inner.width, inner.height, 8f * dp, 1.42f, 330f * dp, 1)
        sockH = minOf(f.h * 0.80f, f.w * 0.46f / SOCK_ASPECT)
        val rows = (n + f.cols - 1) / f.cols
        val rowH = minOf(inner.height / rows, f.h * 1.16f)
        val top = inner.top + (inner.height - rowH * rows) / 2f
        lines = List(rows) { r -> Line(top + rowH * r + rowH * 0.10f, ropes.left + 8f * dp, ropes.right - 8f * dp) }
        looks.forEachIndexed { i, look ->
            val line = lines[i / f.cols]
            val inRow = minOf(f.cols, n - i / f.cols * f.cols); val cell = inner.width / inRow
            val cx = inner.left + cell * (i % f.cols + 0.5f)
            // les deux tiges se font face, les pointes vers l'extérieur
            val gap = sockH * SOCK_ASPECT * 0.56f; val side = if (swapped[i]) 1 else -1
            pegsA[i].x = cx + side * gap; pegsB[i].x = cx - side * gap
            for (p in listOf(pegsA[i], pegsB[i])) { p.y = ropeAt(line, p.x); line.pegs.add(p) }
            hung[i].sprite = sockSprite(look, sockH, mirror = side < 0, dp = dp)
            hung[i].homeX = pegsA[i].x; hung[i].homeY = pegsA[i].y + sockH * 0.5f; hung[i].jump(); hung[i].scale = 1f
            placeOf = placeOf.toMutableList().also { it[i] = sockPath(look.kind, sockH * SOCK_ASPECT, sockH) }
        }
        lines.forEach { l -> l.pegs.sortBy { it.x } }
        for (t in toys) {
            t.sprite = sockSprite(looks[t.id], sockH, mirror = swapped[t.id], dp = dp)
            if (t.placed) { t.homeX = pegsB[t.id].x; t.homeY = pegsB[t.id].y + sockH * 0.5f }
        }
        mat = Mat(heap, dp)
        val pad = 12f * dp
        tray(Rect(heap.left + pad, heap.top + pad, heap.right - pad, heap.bottom - pad), toys, sockH * SOCK_ASPECT, sockH)
    }

    /** Hauteur de la corde au repos : elle pend un peu au milieu. */
    private fun ropeAt(l: Line, x: Float): Float { val u = (x - l.x0) / (l.x1 - l.x0); return l.y + 4f * u * (1f - u) * 11f * dp }

    override fun step(dt: Float) {
        for (i in looks.indices) {
            val a = pegsA[i]; val b = pegsB[i]
            a.bounce.step(dt); b.bounce.step(dt)
            // le linge suit la corde qui ploie
            hung[i].homeY = a.y + a.bounce.v * dp + sockH * 0.5f; hung[i].homeRot = sin(table.time * 1.1f + i) * 1.6f
            hung[i].step(dt, dp, table.time, 0f)
            hung[i].y = hung[i].homeY
            toys.firstOrNull { it.id == i && it.placed && it.flight == null }?.let { it.homeY = b.y + b.bounce.v * dp + sockH * 0.5f; it.y = it.homeY; it.homeRot = sin(table.time * 1.1f + i + 0.6f) * 1.6f }
            val over = toys.any { it.held && placeUnder(it) == i }
            b.glow.step(dt, if (over) 1f else 0f)
        }
    }

    override fun DrawScope.back(time: Float) {
        mat?.apply { draw(dp) }
        if (lines.isEmpty()) return
        for (x in listOf(lines[0].x0, lines[0].x1)) pole(x, lines[0].y - 16f * dp, area.h + 20f * dp, dp)
        for (l in lines) {
            val pts = ArrayList<Offset>().apply {
                add(Offset(l.x0, l.y)); for (p in l.pegs) add(Offset(p.x, p.y + p.bounce.v * dp)); add(Offset(l.x1, l.y))
            }
            val rope = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (k in 1 until pts.size) { val a = pts[k - 1]; val b = pts[k]; val m = (b.x - a.x) * 0.4f; cubicTo(a.x + m, a.y + 1f * dp, b.x - m, b.y + 1f * dp, b.x, b.y) }
            }
            drawPath(rope, WoodDark, style = Stroke(4.6f * dp, cap = StrokeCap.Round)); drawPath(rope, androidx.compose.ui.graphics.Color(0xFFFFF3D6), style = Stroke(2.6f * dp, cap = StrokeCap.Round))
        }
        for (i in looks.indices) {
            if (toys.none { it.id == i && it.placed && it.flight == null }) {
                val p = pegsB[i]; val w = sockH * SOCK_ASPECT
                translate(p.x - w / 2f, p.y + p.bounce.v * dp) { scale(if (swapped[i]) -1f else 1f, 1f, Offset(w / 2f, sockH / 2f)) { waiting(placeOf[i], dp, p.glow.v.coerceIn(0f, 1f)) } }
            }
            toy(hung[i], dp)
        }
    }

    override fun DrawScope.front(time: Float) { for (p in pegsA + pegsB) clothesPeg(Offset(p.x, p.y + p.bounce.v * dp), dp, (sockH / (150f * dp)).coerceIn(0.8f, 1.5f)) }

    override fun placeUnder(t: Toy): Int = looks.indices.filter { i -> toys.none { it.id == i && it.placed } }
        .map { it to hypot(t.x - pegsB[it].x, (t.y - (pegsB[it].y + sockH * 0.5f)) * 0.8f) }
        .minByOrNull { it.second }?.takeIf { it.second < sockH * 0.62f }?.first ?: -1

    override fun fits(t: Toy, place: Int) = t.id == place

    override fun land(t: Toy, place: Int) {
        val p = pegsB[place]
        t.flight = Flight(t.x, t.y, p.x, p.y + sockH * 0.5f, 0.16f, 8f * dp, scaleTo = 1f) {
            t.pivot = -0.5f; t.swing = 5f; t.homeScale = 1f; t.homeRot = 0f; t.homeX = p.x; t.homeY = p.y + sockH * 0.5f; t.x = p.x
            val away = if (swapped[place]) -1f else 1f
            t.spin(away * 210f); hung[place].spin(-away * 150f); t.squash.kick(-3.4f)
            tug(p, 420f); table.knock(); table.ding()
            table.burst(p.x, p.y + sockH * 0.45f); table.hearts((p.x + pegsA[place].x) / 2f, p.y + sockH * 0.4f)
        }.also { it.scaleFrom = t.scale }
        t.placed = true
    }

    /** Un poids sur la corde : elle ploie là, et un peu à côté. */
    private fun tug(p: Peg, force: Float) {
        val line = lines.firstOrNull { p in it.pegs } ?: return
        for (q in line.pegs) q.bounce.kick(force * (1f - abs(q.x - p.x) / (line.x1 - line.x0)).coerceAtLeast(0f).let { it * it })
    }

    override fun refuse(t: Toy, place: Int) {
        tug(pegsB[place], 150f); hung[place].spin(150f)
        t.spin(-260f); table.rubber(0.7f)
    }

    override fun goal(t: Toy) = Offset(pegsB[t.id].x, pegsB[t.id].y + sockH * 0.5f)

    override fun poke(x: Float, y: Float): Boolean {
        val t = (hung + toys.filter { it.placed }).firstOrNull { hypot(it.x - x, it.y - y) < sockH * 0.5f } ?: return false
        t.spin(if (x < t.x) 260f else -260f); lines.flatMap { it.pegs }.minByOrNull { abs(it.x - t.x) + abs(it.y - t.y + sockH * 0.5f) }?.let { tug(it, 180f) }
        return true
    }

    override fun partyStarts() { for (i in looks.indices) table.later(0.09f * i) { tug(pegsA[i], -420f); hung[i].spin(230f); toys.firstOrNull { it.id == i }?.spin(-230f) } }
}
