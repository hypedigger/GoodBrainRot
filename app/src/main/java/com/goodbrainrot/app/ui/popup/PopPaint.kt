package com.goodbrainrot.app.ui.popup

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import java.util.Random
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// Le livre animé — le fond imprimé des pages : papiers collés (avec leur petite ombre) et crayon gras.
// ===========================================================================

/** Image d'une page, envoyée au GPU à la première utilisation puis libérée quand la page s'éloigne. */
internal class PageTex(val bmp: Bitmap) { @JvmField var id = 0; @JvmField var gen = -1 }

/** Dessin en unités de page : x de -1 (bord gauche) à 1, z de -PAGE_Z (fond) à PAGE_Z (vers l'enfant). */
internal class Paper(private val c: Canvas, seed: Int) {
    private val rnd = Random(seed * 31L + 7)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { style = Paint.Style.FILL }
    private val soft = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(0.012f, BlurMaskFilter.Blur.NORMAL) }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private fun argb(c: Int, a: Float = 1f) = ((a * 255f).toInt() shl 24) or c
    fun path(p: FloatArray) = Path().apply { moveTo(p[0], p[1]); for (i in 1 until p.size / 2) lineTo(p[i * 2], p[i * 2 + 1]); close() }

    /** Fond de la double page, du plus loin au plus près. */
    fun wash(far: Int, near: Int) {
        fill.shader = LinearGradient(0f, -PAGE_Z, 0f, PAGE_Z, argb(far), argb(near), Shader.TileMode.CLAMP)
        c.drawRect(-1.1f, -PAGE_Z - 0.1f, 1.1f, PAGE_Z + 0.1f, fill); fill.shader = null
    }
    /** Traits de crayon gras dans une zone. */
    fun hatch(color: Int, a: Float, n: Int = 260, x0: Float = -1f, x1: Float = 1f, z0: Float = -PAGE_Z, z1: Float = PAGE_Z, len: Float = 0.11f, tilt: Float = -0.35f) {
        for (i in 0 until n) {
            val x = lerp(x0, x1, rnd.nextFloat()); val z = lerp(z0, z1, rnd.nextFloat()); val l = len * (0.5f + rnd.nextFloat()); val t = tilt + (rnd.nextFloat() - 0.5f) * 0.3f
            line.color = argb(color, a * (0.4f + 0.6f * rnd.nextFloat())); line.strokeWidth = 0.006f + 0.006f * rnd.nextFloat()
            c.drawLine(x - cos(t) * l / 2f, z - sin(t) * l / 2f, x + cos(t) * l / 2f, z + sin(t) * l / 2f, line)
        }
    }
    /** Papier découpé collé sur la page. */
    fun patch(p: FloatArray, color: Int, edge: Boolean = true) {
        val q = path(p)
        if (edge) { soft.color = 0x4A1E1408; c.save(); c.translate(0.006f, 0.010f); c.drawPath(q, soft); c.restore() }
        fill.color = argb(color); c.drawPath(q, fill)
        if (edge) { line.color = argb(0xFFFFFF, 0.55f); line.strokeWidth = 0.005f; c.drawPath(q, line) }
    }
    fun oval(x: Float, z: Float, rx: Float, rz: Float, color: Int, edge: Boolean = true) = patch(Cut.ellipse(x, z, rx, rz, 40), color, edge)
    /** Chemin : ruban le long de points x, z. */
    fun way(color: Int, w0: Float, w1: Float, vararg p: Float) { patch(Cut.stroke(Cut.line(*p), w0, w1), color)
        // petits cailloux le long du chemin
        val l = Cut.line(*p)
        for (i in 0 until l.size / 2 step 2) { fill.color = argb(0xFFFFFF, 0.28f); val r = 0.007f + rnd.nextFloat() * 0.007f; val d = (rnd.nextFloat() - 0.5f) * w0 * 0.6f; c.drawOval(l[i * 2] + d - r * 1.4f, l[i * 2 + 1] - r, l[i * 2] + d + r * 1.4f, l[i * 2 + 1] + r, fill) }
    }
    fun stroke(color: Int, a: Float, w: Float, vararg p: Float) { val l = Cut.line(*p); line.color = argb(color, a); line.strokeWidth = w
        c.drawPath(Path().apply { moveTo(l[0], l[1]); for (i in 1 until l.size / 2) lineTo(l[i * 2], l[i * 2 + 1]) }, line) }
    /** Semis de fleurs, de points, d'étoiles, de cailloux. */
    fun flowers(n: Int, colors: IntArray, x0: Float, x1: Float, z0: Float, z1: Float, r: Float = 0.014f) {
        for (i in 0 until n) {
            val x = lerp(x0, x1, rnd.nextFloat()); val z = lerp(z0, z1, rnd.nextFloat()); val col = colors[rnd.nextInt(colors.size)]; val a0 = rnd.nextFloat() * 6f; val k = r * (0.8f + rnd.nextFloat() * 0.5f)
            fill.color = 0x33000000; c.drawCircle(x + 0.004f, z + 0.006f, k * 1.7f, fill)
            fill.color = argb(col); for (q in 0..4) { val a = a0 + q * 1.2566f; c.drawCircle(x + cos(a) * k, z + sin(a) * k, k * 0.78f, fill) }
            fill.color = argb(0xFFD84A); c.drawCircle(x, z, k * 0.6f, fill)
        }
    }
    fun dots(n: Int, color: Int, a: Float, r: Float, x0: Float = -1f, x1: Float = 1f, z0: Float = -PAGE_Z, z1: Float = PAGE_Z) {
        for (i in 0 until n) { fill.color = argb(color, a * (0.5f + 0.5f * rnd.nextFloat())); c.drawCircle(lerp(x0, x1, rnd.nextFloat()), lerp(z0, z1, rnd.nextFloat()), r * (0.5f + rnd.nextFloat()), fill) }
    }
    fun stars(n: Int, color: Int, r: Float) {
        for (i in 0 until n) { fill.color = argb(color, 0.5f + 0.5f * rnd.nextFloat()); c.drawPath(path(Cut.star(-1f + 2f * rnd.nextFloat(), -PAGE_Z + 2 * PAGE_Z * rnd.nextFloat(), r * (0.5f + rnd.nextFloat()), 5, 0.45f, rnd.nextFloat())), fill) }
    }
    /** Brins d'herbe au crayon. */
    fun grass(n: Int, color: Int, x0: Float = -1f, x1: Float = 1f, z0: Float = -PAGE_Z, z1: Float = PAGE_Z) {
        for (i in 0 until n) { val x = lerp(x0, x1, rnd.nextFloat()); val z = lerp(z0, z1, rnd.nextFloat()); line.color = argb(color, 0.55f); line.strokeWidth = 0.006f
            for (q in -1..1) c.drawLine(x + q * 0.006f, z, x + q * 0.016f, z - 0.03f - 0.012f * rnd.nextFloat(), line) }
    }
    /** Vaguelettes. */
    fun ripples(n: Int, color: Int, a: Float, x0: Float = -1f, x1: Float = 1f, z0: Float = -PAGE_Z, z1: Float = PAGE_Z) {
        for (i in 0 until n) { val x = lerp(x0, x1, rnd.nextFloat()); val z = lerp(z0, z1, rnd.nextFloat()); val w = 0.05f + rnd.nextFloat() * 0.06f
            stroke(color, a, 0.007f, x - w, z, x - w / 2, z - 0.012f, x, z, x + w / 2, z - 0.012f, x + w, z) }
    }

    companion object {
        private const val PX = 820
        /** Peint les deux pages d'une double page. */
        fun render(seed: Int, paint: Paper.() -> Unit): Array<PageTex> = Array(2) { side ->
            val b = Bitmap.createBitmap(PX, (PX * PAGE_Z * 2f).toInt(), Bitmap.Config.ARGB_8888); val c = Canvas(b)
            c.scale(PX.toFloat(), PX.toFloat()); c.translate(if (side == 0) 1f else 0f, PAGE_Z)
            Paper(c, seed).paint(); PageTex(b)
        }
        fun card(w: Int, h: Int, draw: (Canvas) -> Unit): PageTex { val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); draw(Canvas(b)); return PageTex(b) }
    }
}
