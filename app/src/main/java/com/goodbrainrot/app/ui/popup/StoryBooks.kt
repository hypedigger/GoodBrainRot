package com.goodbrainrot.app.ui.popup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.res.ResourcesCompat
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.ui.popup.Art.Companion.tint
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ===========================================================================
// Les trois livres animés : leurs pages (une page peut avoir deux versions, selon le choix de l'enfant) et leurs couvertures.
// ===========================================================================

/** [pages] : chaque double page, en une ou deux versions. La page qui précède celle à deux versions porte le choix. */
internal class BookDef(val id: String, val cloth: Int, val sky: Int, val sky2: Int, val pages: List<List<(Hero) -> Spread>>, val picture: PopSnap.Shot) {
    /** Page (à partir de 0) où l'enfant choisit. */
    val choiceAt = pages.indexOfFirst { it.size > 1 } - 1
}

internal object StoryBooks {
    val all: List<BookDef> by lazy { listOf(castleBook, seaBook, starBook) }

    // ---- le héros de l'enfant
    fun hero(): Hero = Hero.decode(ChildData.text("story_hero")) ?: Hero()
    fun keepHero(h: Hero) = ChildData.put("story_hero" to h.encode())
    /** Livres déjà lus jusqu'au bout. */
    fun read(): Set<String> = ChildData.set("story_read")
    fun markRead(id: String) = ChildData.put("story_read" to (read() + id).joinToString("|"))

    // ---- couvertures
    private val covers = ConcurrentHashMap<String, Bitmap>()
    const val COVER_W = 800; const val COVER_H = 1000
    suspend fun cover(ctx: Context, b: BookDef, title: String): Bitmap {
        val key = "${b.id}/$title"; covers[key]?.let { return it }
        val pic = PopSnap.get("cover_${b.id}") { b.picture }?.asAndroidBitmap()
        return withContext(Dispatchers.Default) { drawCover(ctx, b, title, pic) }.also { if (pic != null) covers[key] = it }
    }
    private fun argb(c: Int, a: Int = 255) = (a shl 24) or c
    private fun drawCover(ctx: Context, b: BookDef, title: String, pic: Bitmap?): Bitmap {
        val w = COVER_W.toFloat(); val h = COVER_H.toFloat(); val out = Bitmap.createBitmap(COVER_W, COVER_H, Bitmap.Config.ARGB_8888); val c = Canvas(out)
        cloth(c, b.cloth, w, h)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // fenêtre découpée dans la couverture, son ombre à l'intérieur
        val box = RectF(w * 0.10f, h * 0.27f, w * 0.90f, h * 0.90f); val r = w * 0.09f
        val win = Path().apply { addRoundRect(box, r, r, Path.Direction.CW) }
        p.color = argb(0xFFF3D6); c.drawRoundRect(RectF(box).apply { inset(-w * 0.022f, -w * 0.022f) }, r * 1.2f, r * 1.2f, p)
        c.save(); c.clipPath(win)
        p.shader = LinearGradient(0f, box.top, 0f, box.bottom, argb(b.sky), argb(b.sky2), Shader.TileMode.CLAMP); c.drawRect(box, p); p.shader = null
        if (pic != null) c.drawBitmap(pic, null, RectF(box.centerX() - box.width() * 0.58f, box.bottom - box.width() * 1.12f, box.centerX() + box.width() * 0.58f, box.bottom + box.width() * 0.04f), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.05f; p.color = 0x66301C40; p.maskFilter = BlurMaskFilter(w * 0.022f, BlurMaskFilter.Blur.NORMAL); c.drawPath(win, p); p.maskFilter = null; p.style = Paint.Style.FILL
        c.restore()
        // titre
        val face = ResourcesCompat.getFont(ctx, R.font.rubik_black); val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; color = argb(0xFFF6E0) }
        var size = h * 0.092f; var lay: StaticLayout
        while (true) { tp.textSize = size; lay = StaticLayout.Builder.obtain(title, 0, title.length, tp, (w * 0.84f).toInt()).setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 0.92f).setIncludePad(false).setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED).setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build()
            val wide = title.split(' ', '\u00a0').maxOf { tp.measureText(it) }
            if ((lay.height <= h * 0.20f && wide <= w * 0.84f) || size < h * 0.03f) break; size *= 0.95f }
        c.save(); c.translate(w * 0.08f, h * 0.135f - lay.height / 2f)
        tp.color = 0x55200C30; c.save(); c.translate(0f, h * 0.007f); lay.draw(c); c.restore(); tp.color = argb(0xFFF6E0); lay.draw(c); c.restore()
        return out
    }
    fun back(b: BookDef): Bitmap { val out = Bitmap.createBitmap(COVER_W / 2, COVER_H / 2, Bitmap.Config.ARGB_8888); val c = Canvas(out); cloth(c, b.cloth, out.width.toFloat(), out.height.toFloat())
        val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = argb(0xFFCB57); val s = Cut.star(out.width / 2f, -out.height / 2f, out.width * 0.13f); c.drawPath(Path().apply { moveTo(s[0], -s[1]); for (i in 1 until s.size / 2) lineTo(s[i * 2], -s[i * 2 + 1]); close() }, p); return out }
    private fun cloth(c: Canvas, col: Int, w: Float, h: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        p.shader = LinearGradient(0f, 0f, w * 0.3f, h, argb(tint(col, 0xFFFFFF, 0.14f)), argb(tint(col, 0x1A1040, 0.10f)), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p); p.shader = null
        // surpiqûre
        p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.007f; p.color = argb(tint(col, 0xFFF0C0, 0.65f)); p.strokeCap = Paint.Cap.ROUND; p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(w * 0.026f, w * 0.022f), 0f)
        val m = w * 0.035f; c.drawRoundRect(RectF(m, m, w - m, h - m), w * 0.05f, w * 0.05f, p)
    }
}
