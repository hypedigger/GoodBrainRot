package com.goodbrainrot.app.ui.broom

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.nio.ByteBuffer

/** Le pouvoir d'une arche, du plus simple au meilleur ; [secs] : ce qu'il dure ; [rgb] : la couleur de son arche. */
internal enum class Spell(val secs: Float, val rgb: Int) { MAGNET(13f, 0x7DB2FF), GIANT(8f, 0x86E59A), TURBO(5.5f, 0xFFA048) }

/** Les signes des pouvoirs, reconnus d'un coup d'œil : l'aimant, le petit chapeau devenu grand, les flèches de la vitesse. */
internal object PowerSigns {
    const val CELL = 192

    /** Le signe de [s], dans un carré de demi-côté [r] autour de ([x], [y]). */
    fun draw(c: Canvas, s: Spell, x: Float, y: Float, r: Float, p: Paint) {
        val style = p.style; val width = p.strokeWidth; val cap = p.strokeCap; val join = p.strokeJoin; p.strokeJoin = Paint.Join.ROUND
        when (s) {
            Spell.TURBO -> { p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.27f; p.strokeCap = Paint.Cap.ROUND; for (i in 0..1) { val a = x + r * (-0.52f + 0.60f * i); c.drawPath(Path().apply { moveTo(a, y - r * 0.56f); lineTo(a + r * 0.46f, y); lineTo(a, y + r * 0.56f) }, p) } }
            Spell.MAGNET -> { p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.33f; p.strokeCap = Paint.Cap.BUTT; val h = r * 0.43f; val m = y + r * 0.16f
                c.drawPath(Path().apply { moveTo(x - h, y - r * 0.22f); lineTo(x - h, m); arcTo(RectF(x - h, m - h, x + h, m + h), 180f, -180f); lineTo(x + h, y - r * 0.22f) }, p); for (g in intArrayOf(-1, 1)) c.drawLine(x + g * h, y - r * 0.33f, x + g * h, y - r * 0.68f, p) }
            Spell.GIANT -> { p.style = Paint.Style.FILL; hat(c, x + r * 0.20f, y + r * 0.62f, r * 0.62f, p); hat(c, x - r * 0.62f, y + r * 0.62f, r * 0.24f, p) }
        }
        p.style = style; p.strokeWidth = width; p.strokeCap = cap; p.strokeJoin = join
    }

    /** Un chapeau pointu, la pointe un peu couchée ; [x], [y] : le milieu du bord ; [r] : demi-largeur du bord. */
    private fun hat(c: Canvas, x: Float, y: Float, r: Float, p: Paint) {
        c.drawOval(RectF(x - r, y - r * 0.26f, x + r, y + r * 0.20f), p)
        c.drawPath(Path().apply { moveTo(x - r * 0.62f, y - r * 0.24f); quadTo(x - r * 0.26f, y - r * 1.05f, x - r * 0.06f, y - r * 1.72f); quadTo(x + r * 0.06f, y - r * 2.06f, x + r * 0.52f, y - r * 1.80f); quadTo(x + r * 0.30f, y - r * 1.62f, x + r * 0.36f, y - r * 1.30f); quadTo(x + r * 0.44f, y - r * 0.72f, x + r * 0.62f, y - r * 0.24f); close() }, p)
    }

    /** Les trois signes côte à côte pour les arches : le trait dans le rouge, son halo dans le vert (RVBA). */
    fun sheet(): ByteBuffer {
        val k = Spell.entries.size; val w = CELL * k; val b = Bitmap.createBitmap(w, CELL, Bitmap.Config.ARGB_8888); val g = Bitmap.createBitmap(w, CELL, Bitmap.Config.ARGB_8888); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
        for (pass in 0..1) { val c = Canvas(if (pass == 0) b else g); p.maskFilter = if (pass == 0) null else BlurMaskFilter(CELL * 0.09f, BlurMaskFilter.Blur.NORMAL); for (s in Spell.entries) draw(c, s, CELL * (s.ordinal + 0.5f), CELL * 0.5f, CELL * 0.44f, p) }
        val n = w * CELL; val x = IntArray(n); val y = IntArray(n); b.getPixels(x, 0, w, 0, 0, w, CELL); g.getPixels(y, 0, w, 0, 0, w, CELL); b.recycle(); g.recycle()
        val o = ByteBuffer.allocateDirect(n * 4); for (i in 0 until n) { o.put((x[i] ushr 24).toByte()); o.put((y[i] ushr 24).toByte()); o.put(0); o.put(-1) }; o.position(0); return o
    }
}
