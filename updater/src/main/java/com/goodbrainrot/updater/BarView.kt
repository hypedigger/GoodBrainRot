package com.goodbrainrot.updater

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/** Barre arrondie (progression, comparaison des tailles). */
class BarView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    var color = 0xFFE8A0C0.toInt()
        set(v) { field = v; invalidate() }
    var fraction = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h / 2
        paint.color = 0xFFF3EBF7.toInt()
        canvas.drawRoundRect(0f, 0f, w, h, r, r, paint)
        if (fraction <= 0f) return
        clip.rewind()
        clip.addRoundRect(0f, 0f, w, h, r, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        // au moins une pastille ronde : une très petite mise à jour reste visible
        val end = maxOf(w * fraction, h)
        paint.color = color
        canvas.drawRoundRect(0f, 0f, end, h, r, r, paint)
        paint.color = 0x55FFFFFF
        if (end > h * 1.5f) canvas.drawRoundRect(r * 0.8f, h * 0.2f, end - r * 0.8f, h * 0.38f, h, h, paint)
        canvas.restore()
    }
}
