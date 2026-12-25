package com.goodbrainrot.app.ui.hunt

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.goodbrainrot.app.R
import kotlin.math.max
import kotlin.math.min

/**
 * La maison dessinée : une chambre et une cuisine côte à côte, pour jouer sans caméra. Le rond se promène sur l'image et lit ses
 * couleurs comme il lirait celles de la caméra ; les objets se découpent de la même façon.
 */
internal class HuntRoom private constructor(val pic: Bitmap, private val low: Photo) {
    val w: Int get() = pic.width; val h: Int get() = pic.height

    /** Lit la couleur autour de ([x], [y]), dans un rayon de [r] points de l'image. */
    fun look(x: Float, y: Float, r: Float, by: Watcher) {
        val p = Photo(min(low.w, 210), low.h); val x0 = (x / K - p.w / 2f).toInt().coerceIn(0, low.w - p.w)
        for (j in 0 until p.h) System.arraycopy(low.px, j * low.w + x0, p.px, j * p.w, p.w)
        by.look(p, x / K - x0, y / K, r / K)
    }
    /** L'image nette autour du rond, pour le découpage : la photo, puis le rond dedans. */
    fun close(x: Float, y: Float): Triple<Photo, Float, Float> {
        val s = 520; val x0 = (x - s / 2).toInt().coerceIn(0, w - s); val y0 = (y - s / 2).toInt().coerceIn(0, h - s)
        val p = Photo(s, s); pic.getPixels(p.px, 0, s, x0, y0, s, s); return Triple(p, x - x0, y - y0)
    }

    companion object {
        private const val K = 6; private const val DOOR = 60
        fun load(r: Resources): HuntRoom? = try {
            val o = BitmapFactory.Options().apply { inScaled = false }
            val a = BitmapFactory.decodeResource(r, R.drawable.hunt_play, o); val b = BitmapFactory.decodeResource(r, R.drawable.hunt_kitchen, o)
            val h = min(a.height, b.height); val s = Bitmap.createBitmap(a.width + DOOR + b.width, h, Bitmap.Config.ARGB_8888); val c = Canvas(s)
            c.drawBitmap(a, 0f, 0f, null); c.drawBitmap(b, (a.width + DOOR).toFloat(), 0f, null); a.recycle(); b.recycle()
            // le montant de porte entre les deux pièces, et son ombre
            val x = s.width / 2f - DOOR / 2f; val q = Paint(Paint.ANTI_ALIAS_FLAG)
            q.shader = LinearGradient(x, 0f, x + DOOR, 0f, intArrayOf(0xFFE2C49A.toInt(), 0xFFF2DDBB.toInt(), 0xFFEBD0A6.toInt(), 0xFFCFAE80.toInt()), floatArrayOf(0f, 0.25f, 0.7f, 1f), Shader.TileMode.CLAMP); c.drawRect(x, 0f, x + DOOR, h.toFloat(), q)
            q.shader = LinearGradient(x + DOOR, 0f, x + DOOR + 34f, 0f, 0x33402A14, 0x00402A14, Shader.TileMode.CLAMP); c.drawRect(x + DOOR, 0f, x + DOOR + 34f, h.toFloat(), q)
            q.shader = null; q.color = 0x40806040; c.drawRect(x + 9f, 0f, x + 11f, h.toFloat(), q); c.drawRect(x + DOOR - 11f, 0f, x + DOOR - 9f, h.toFloat(), q)
            HuntRoom(s, small(s))
        } catch (_: Throwable) { null }
        private fun small(s: Bitmap): Photo {
            val p = Photo(s.width / K, s.height / K); val row = IntArray(s.width * K)
            for (j in 0 until p.h) { s.getPixels(row, 0, s.width, 0, j * K, s.width, K)
                for (i in 0 until p.w) { var r = 0; var g = 0; var b = 0; for (v in 0 until K) for (u in 0 until K) { val c = row[v * s.width + i * K + u]; r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255 }
                    val n = K * K; p.px[j * p.w + i] = (255 shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n) } }
            return p
        }
    }
}

/** Où regarde l'écran dans la maison dessinée : le rond se déplace, l'image suit pour le garder près du milieu. */
internal class RoomPan(private val w: Float, private val h: Float) {
    // le rond, en points de l'image ; il part du mur nu, entre deux étagères : rien ne s'attrape tout seul
    var x = START_X; var y = START_Y
    var left = 0f; private set; var top = 0f; private set     // le coin de l'écran
    var scale = 1f; private set
    private var vw = 1f; private var vh = 1f; private var over = 0f; private var under = 0f
    /** Le rond file vers un autre endroit : il n'attrape rien au passage. */
    var moving = false; private set
    private var px = x; private var py = y; private var still = 0f
    private var goX = Float.NaN; private var goY = 0f
    /** L'écran, et ce que la demande ([head]) et les gouttes ([foot]) y cachent : l'image peut glisser d'autant, tout reste visible. */
    fun size(sw: Float, sh: Float, head: Float = 0f, foot: Float = 0f) { if (sw < 1f || sh < 1f) return; scale = max(sh / h, sw / 1080f); vw = sw / scale; vh = sh / scale; over = head / scale; under = foot / scale; aim(1f) }
    /** Le doigt a glissé de ([dx], [dy]) points d'écran. */
    fun drag(dx: Float, dy: Float) { goX = Float.NaN; put(x + dx / scale, y + dy / scale) }
    fun tap(sx: Float, sy: Float) { goX = left + sx / scale; goY = top + sy / scale }
    private fun put(a: Float, b: Float) { x = a.coerceIn(EDGE, w - EDGE); y = b.coerceIn(EDGE, h - EDGE) }
    private fun aim(k: Float) { left += (((x - vw / 2f).coerceIn(0f, max(0f, w - vw))) - left) * k; top += (((y - (over + vh - under) / 2f).coerceIn(-over, max(-over, h - vh + under))) - top) * k }
    fun step(dt: Float) {
        if (!goX.isNaN()) { val k = 1f - kotlin.math.exp(-dt * 9f); put(x + (goX - x) * k, y + (goY - y) * k); if (kotlin.math.hypot(goX - x, goY - y) < 2f || x <= EDGE || x >= w - EDGE || y <= EDGE || y >= h - EDGE) goX = Float.NaN }
        aim(1f - kotlin.math.exp(-dt * 3.2f))
        // (un doigt rapide ne sème pas l'image : le rond ne sort jamais de l'écran)
        val mx = vw * 0.12f; val my = vh * 0.12f
        left = left.coerceIn(x - vw + mx, x - mx).coerceIn(0f, max(0f, w - vw)); top = top.coerceIn(y - vh + my, y - my).coerceIn(-over, max(-over, h - vh + under))
        if (dt > 0f) { val v = kotlin.math.hypot(x - px, y - py) / dt; px = x; py = y; still = if (v > 90f) 0f else still + dt; moving = !goX.isNaN() || still < 0.12f }
    }
    /** Le rond, à l'écran. */
    val sx: Float get() = (x - left) * scale; val sy: Float get() = (y - top) * scale
    private companion object { const val EDGE = 40f; const val START_X = 640f; const val START_Y = 372f }
}
