package com.goodbrainrot.app.ui.broom

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.nio.ByteBuffer

/** L'objet au coeur d'une arche, du plus simple au meilleur ; [secs] : ce qu'il dure ; [rgb] : la couleur de son arche. */
internal enum class Spell(val secs: Float, val rgb: Int) {
    /** Une traînée d'étoiles fonce vers le balai. */
    SHOWER(7f, 0xFFC45A),
    /** Encaisse un choc à notre place, puis éclate. */
    BUBBLE(26f, 0x7DD8FF),
    /** Minuscule : les passages deviennent immenses. */
    TINY(9f, 0x86E59A),
    /** On passe au travers de tout. */
    GHOST(6.5f, 0xC3B5FF),
    /** Pulvérise les [BroomFlight.BOLTS] prochains obstacles. */
    WAND(45f, 0xFF9AB8)
}

/** Les signes des objets, reconnus d'un coup d'oeil : les étoiles filantes, la bulle, la fiole, le fantôme, la baguette. */
internal object PowerSigns {
    const val CELL = 192

    /** Le signe de [s], dans un carré de demi-côté [r] autour de ([x], [y]). */
    fun draw(c: Canvas, s: Spell, x: Float, y: Float, r: Float, p: Paint) {
        val style = p.style; val width = p.strokeWidth; val cap = p.strokeCap; val join = p.strokeJoin; p.strokeJoin = Paint.Join.ROUND; p.strokeCap = Paint.Cap.ROUND
        fun fill() { p.style = Paint.Style.FILL }; fun line(w: Float) { p.style = Paint.Style.STROKE; p.strokeWidth = r * w }
        when (s) {
            Spell.SHOWER -> { fill(); star(c, x - r * 0.26f, y + r * 0.22f, r * 0.56f, p); star(c, x + r * 0.42f, y - r * 0.42f, r * 0.34f, p); line(0.11f); for (k in 0..2) { val a = -0.10f + 0.34f * k; c.drawLine(x + r * (0.18f + a * 0.5f), y + r * (-0.04f + a * 0.55f) - r * 0.18f, x + r * (0.62f + a * 0.5f), y + r * (-0.30f + a * 0.55f) - r * 0.04f, p) } }
            Spell.BUBBLE -> { line(0.13f); c.drawCircle(x, y, r * 0.66f, p); line(0.12f); c.drawArc(RectF(x - r * 0.42f, y - r * 0.42f, x + r * 0.42f, y + r * 0.42f), 190f, 62f, false, p); fill(); c.drawCircle(x + r * 0.28f, y + r * 0.30f, r * 0.08f, p) }
            Spell.TINY -> { line(0.13f); c.drawPath(Path().apply { moveTo(x - r * 0.17f, y - r * 0.62f); lineTo(x - r * 0.17f, y - r * 0.20f); cubicTo(x - r * 0.80f, y + r * 0.06f, x - r * 0.62f, y + r * 0.72f, x, y + r * 0.72f); cubicTo(x + r * 0.62f, y + r * 0.72f, x + r * 0.80f, y + r * 0.06f, x + r * 0.17f, y - r * 0.20f); lineTo(x + r * 0.17f, y - r * 0.62f) }, p); c.drawLine(x - r * 0.30f, y - r * 0.66f, x + r * 0.30f, y - r * 0.66f, p)
                fill(); c.drawPath(Path().apply { moveTo(x - r * 0.44f, y + r * 0.24f); quadTo(x - r * 0.18f, y + r * 0.10f, x, y + r * 0.24f); quadTo(x + r * 0.22f, y + r * 0.36f, x + r * 0.44f, y + r * 0.24f); quadTo(x + r * 0.38f, y + r * 0.60f, x, y + r * 0.62f); quadTo(x - r * 0.38f, y + r * 0.60f, x - r * 0.44f, y + r * 0.24f); close() }, p) }
            Spell.GHOST -> { val g = Path().apply { fillType = Path.FillType.EVEN_ODD; moveTo(x - r * 0.54f, y + r * 0.66f); lineTo(x - r * 0.54f, y - r * 0.10f); cubicTo(x - r * 0.54f, y - r * 0.90f, x + r * 0.54f, y - r * 0.90f, x + r * 0.54f, y - r * 0.10f); lineTo(x + r * 0.54f, y + r * 0.66f); quadTo(x + r * 0.36f, y + r * 0.36f, x + r * 0.18f, y + r * 0.62f); quadTo(x, y + r * 0.36f, x - r * 0.18f, y + r * 0.62f); quadTo(x - r * 0.36f, y + r * 0.36f, x - r * 0.54f, y + r * 0.66f); close(); for (k in intArrayOf(-1, 1)) addOval(RectF(x + k * r * 0.21f - r * 0.10f, y - r * 0.26f, x + k * r * 0.21f + r * 0.10f, y + r * 0.02f), Path.Direction.CW) }; fill(); c.drawPath(g, p) }
            Spell.WAND -> { line(0.17f); c.drawLine(x - r * 0.60f, y + r * 0.62f, x + r * 0.06f, y - r * 0.06f, p); fill(); star(c, x + r * 0.32f, y - r * 0.32f, r * 0.46f, p); c.drawCircle(x - r * 0.30f, y - r * 0.34f, r * 0.08f, p); c.drawCircle(x + r * 0.44f, y + r * 0.34f, r * 0.08f, p) }
        }
        p.style = style; p.strokeWidth = width; p.strokeCap = cap; p.strokeJoin = join
    }
    private fun star(c: Canvas, x: Float, y: Float, r: Float, p: Paint) = c.drawPath(Path().apply { for (k in 0..9) { val a = k * 0.62832f - 1.5708f; val d = if (k % 2 == 0) r else r * 0.46f; val px = x + d * kotlin.math.cos(a); val py = y + d * kotlin.math.sin(a); if (k == 0) moveTo(px, py) else lineTo(px, py) }; close() }, p)

    /** Les signes côte à côte pour les arches : le trait dans le rouge, son halo dans le vert (RVBA). */
    fun sheet(): ByteBuffer {
        val k = Spell.entries.size; val w = CELL * k; val b = Bitmap.createBitmap(w, CELL, Bitmap.Config.ARGB_8888); val g = Bitmap.createBitmap(w, CELL, Bitmap.Config.ARGB_8888); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
        for (pass in 0..1) { val c = Canvas(if (pass == 0) b else g); p.maskFilter = if (pass == 0) null else BlurMaskFilter(CELL * 0.09f, BlurMaskFilter.Blur.NORMAL); for (s in Spell.entries) draw(c, s, CELL * (s.ordinal + 0.5f), CELL * 0.5f, CELL * 0.44f, p) }
        val n = w * CELL; val x = IntArray(n); val y = IntArray(n); b.getPixels(x, 0, w, 0, 0, w, CELL); g.getPixels(y, 0, w, 0, 0, w, CELL); b.recycle(); g.recycle()
        val o = ByteBuffer.allocateDirect(n * 4); for (i in 0 until n) { o.put((x[i] ushr 24).toByte()); o.put((y[i] ushr 24).toByte()); o.put(0); o.put(-1) }; o.position(0); return o
    }
}
