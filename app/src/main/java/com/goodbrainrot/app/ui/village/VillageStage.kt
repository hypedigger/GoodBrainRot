package com.goodbrainrot.app.ui.village

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Ce que l'on regarde : la partie, et le tour qui se rejoue. */
internal class Table(val sim: VillageSim) {
    var show = still(); private set
    var began = -99f; private set
    /** Combien de sons du tour sont déjà partis. */
    var heard = 0
    private fun still() = VillageShow(sim.side, List(sim.size) { sim.at(it) }, List(sim.size) { sim.dog(it) }, emptyList())
    /** Vrai si une tête de cerbère ouvre la gueule à l'instant [t]. */
    fun murmur(t: Float): Boolean {
        for (i in 0 until sim.size) if (sim.at(i) == Piece.DOG) for (h in 0..2) if (DogMind.show(sim.dog(i), h, Face.YAWN, t) in 0.05f..0.9f && DogMind.show(sim.dog(i), h, Face.YAWN, t + 0.03f) > DogMind.show(sim.dog(i), h, Face.YAWN, t)) return true
        return false
    }
    fun play(cell: Int, now: Float): List<Ev> { val cells = List(sim.size) { sim.at(it) }; val ids = List(sim.size) { sim.dog(it) }; val e = sim.play(cell); if (e.isNotEmpty()) { show = VillageShow(sim.side, cells, ids, e); began = now; heard = 0 }; return e }
    /** Saute à la fin du tour. */
    fun settle() { show = still(); began = -99f; heard = 0 }
}

/** Une fusion qui vient d'avoir lieu : sa bouffée de poussière et ses points. */
internal class Pop(val at: Float, val cell: Int, val points: Int)

/** Dessine le plateau. Rien de Compose ici : un canevas, le temps, et ce que l'enfant vise. [wide] × [high] : l'écran ; [horizon] : le haut du plateau pendant la partie, où commence le champ du décor. */
internal class VillageStage(private val art: VillageArt, private val back: Bitmap, private val plots: Bitmap, val ground: Ground, val wide: Float, val high: Float, private val horizon: Float, private val face: Typeface?) {
    private val soft = Paint(Paint.FILTER_BITMAP_FLAG); private val ink = Paint(Paint.ANTI_ALIAS_FLAG); private val rect = RectF(); private val path = Path(); private val round = CornerPathEffect(ground.cell(ground.side / 2f) * 0.13f)
    private val side = ground.side
    private fun high(row: Float): Float { val r = min(row, side - 1f); return ground.y(0f, r + 0.5f) - ground.y(0f, r - 0.5f) }

    private fun tile(c: Canvas, cell: Int, fill: Int, line: Int) {
        val q = ground.corners(cell, 0.06f); path.reset(); ink.pathEffect = round; path.moveTo(q[0], q[1]); path.lineTo(q[2], q[3]); path.lineTo(q[4], q[5]); path.lineTo(q[6], q[7]); path.close()
        if (fill != 0) { ink.style = Paint.Style.FILL; ink.color = fill; c.drawPath(path, ink) }
        ink.style = Paint.Style.STROKE; ink.strokeWidth = ground.cell(side / 2f) * 0.032f; ink.strokeJoin = Paint.Join.ROUND; ink.color = line; c.drawPath(path, ink); ink.style = Paint.Style.FILL; ink.pathEffect = null
    }
    private fun rgb(c: Int, a: Float) = ((a.coerceIn(0f, 1f) * 255f).toInt() shl 24) or c

    /** [aim] : la case visée (sous le doigt, ou montrée), −1 sinon ; [held] : la pièce en main y flotte. */
    fun draw(c: Canvas, table: Table, t: Float, aim: Int, held: Boolean, pops: List<Pop>, live: Boolean) {
        val sim = table.sim; val (k, y0) = art.place.fit(wide > high, back.width.toFloat(), back.height.toFloat(), wide, high, horizon); val bw = back.width * k
        rect.set((wide - bw) / 2f, y0, (wide + bw) / 2f, y0 + back.height * k); c.drawBitmap(back, null, rect, soft); c.drawBitmap(plots, ground.left - ground.pad, ground.y0 - ground.pad, null)
        val fits = live && aim >= 0 && sim.fits(aim); val near = if (fits && held) sim.preview(aim) else emptyList()
        if (live && sim.hand == Piece.BONE) for (i in 0 until sim.size) if (sim.fits(i)) { val a = 0.55f + 0.35f * sin(t * 4f); tile(c, i, rgb(0xF2A62E, 0.10f + 0.28f * a), rgb(0xD97B0E, a)) }
        if (live && aim >= 0) if (fits) tile(c, aim, 0x70F7B63C, 0xE6D97B0E.toInt()) else tile(c, aim, 0x40401808, 0x80401808.toInt())
        val things = table.show.frame(t - table.began)
        fun foot(n: Thing) = ground.y(n.col, n.row) + art[n.piece].foot * high(n.row)
        for (p in pops) dust(c, p, t - p.at, false)
        for (n in things) { val cw = ground.cell(n.row); art.shadow(c, n.piece, ground.x(n.col, n.row), foot(n), cw, n.wide, n.tall, n.lift, n.alpha) }
        for (n in things) {
            val cw = ground.cell(n.row); val x = ground.x(n.col, n.row); val y = foot(n) - n.lift * cw; var dx = 0f; var dy = 0f; var lean = 0f
            if (n.cell in near) { val pull = 0.10f + 0.03f * sin(t * 9f); val ax = ground.x((aim % side).toFloat(), (aim / side).toFloat()) - ground.x(n.col, n.row); val ay = ground.y((aim % side).toFloat(), (aim / side).toFloat()) - ground.y(n.col, n.row); dx = ax * pull; dy = ay * pull; lean = (ax / cw).coerceIn(-1f, 1f) * 0.05f }
            // ce qui se dresse devant la case visée devient transparent
            val veil = if (live && aim >= 0 && n.cell == aim + side && n.piece in TALL) 0.38f else 1f
            art.draw(c, n.piece, x + dx, y + dy, cw, t, n.wide, n.tall, n.alpha * veil, n.id, n.rage, lean, n.dir)
        }
        // une case libre derrière une haute tour garde son contour
        if (live) for (i in 0 until sim.size - side) if (i != aim && sim.at(i) == Piece.NONE && sim.at(i + side) in TALL) tile(c, i, 0, 0x99C58A34.toInt())
        if (fits && held) { val r = (aim / side).toFloat(); val co = (aim % side).toFloat(); val cw = ground.cell(r); val p = sim.hand; art.draw(c, p, ground.x(co, r), ground.y(co, r) + art[p].foot * high(r) - (0.20f + 0.03f * sin(t * 6f)) * cw, cw, t, alpha = 0.88f, id = 1) }
        for (p in pops) { dust(c, p, t - p.at, true); points(c, p, t - p.at) }
    }

    /** La poussière chassée du sol, derrière puis devant ([near]) ce qui vient de naître, et quelques brins qui volent. */
    private fun dust(c: Canvas, p: Pop, q: Float, near: Boolean) {
        if (q < 0f || q > 0.8f) return; val r = (p.cell / side).toFloat(); val co = (p.cell % side).toFloat(); val x = ground.x(co, r); val y = ground.y(co, r) + 0.30f * high(r); val cw = ground.cell(r); val k = q / 0.8f; val e = 1f - (1f - k) * (1f - k) * (1f - k)
        for (i in 0 until 16) { val a = i * 0.3927f + 0.17f * sin(i * 5.1f + p.cell); val down = sin(a) > 0.05f; if (down != near) continue; val v = 0.5f + 0.5f * sin(i * 2.7f + p.cell * 1.3f); val far = cw * (0.34f + (0.26f + 0.16f * v) * e); art.puff(c, x + far * cos(a), y + 0.42f * far * sin(a) - cw * 0.10f * e * v, cw * (0.10f + 0.10f * v) * (0.7f + 0.8f * e), (0.34f + 0.18f * v) * (1f - k) * (1f - k)) }
        if (near) for (i in 0 until 9) { val a = -0.35f - i * 0.305f; val v = 0.5f + 0.5f * sin(i * 3.9f + p.cell); val far = cw * (0.25f + 0.65f * e); val px = x + far * cos(a); val py = y - cw * 0.2f + far * sin(a) * (0.5f + 0.5f * v) + cw * 0.75f * k * k; val turn = a + k * (5f + 3f * v); val l = cw * (0.035f + 0.02f * v); ink.style = Paint.Style.STROKE; ink.strokeWidth = cw * 0.020f; ink.color = rgb(art.place.blades[if (i % 3 == 0) 0 else 1], min(1f, (1f - k) * 2f)); path.reset(); path.moveTo(px - l * cos(turn), py - l * sin(turn)); path.lineTo(px + l * cos(turn), py + l * sin(turn)); c.drawPath(path, ink) }
        ink.style = Paint.Style.FILL
    }

    private fun points(c: Canvas, p: Pop, q: Float) {
        if (q < 0f || q > 1.1f) return; val r = (p.cell / side).toFloat(); val co = (p.cell % side).toFloat(); val x = ground.x(co, r); val y = ground.y(co, r); val cw = ground.cell(r); ink.style = Paint.Style.FILL
        val a = min(1f, min(q / 0.1f, (1.1f - q) / 0.3f)); val ty = y - cw * (0.75f + 0.45f * VillageShow.ease(q / 0.9f)); ink.textSize = cw * 0.34f; ink.typeface = face; ink.textAlign = Paint.Align.CENTER
        ink.color = rgb(0x1E160C, 0.6f * a); c.drawText("+${p.points}", x, ty + cw * 0.035f, ink); ink.color = rgb(0xFFF6DC, a); c.drawText("+${p.points}", x, ty, ink)
    }
    private companion object { val TALL = setOf(Piece.CASTLE, Piece.PALACE, Piece.GUARDIAN) }
}
