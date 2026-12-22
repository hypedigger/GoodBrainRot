package com.goodbrainrot.app.ui

import android.graphics.Bitmap
import android.graphics.DiscretePathEffect
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.goodbrainrot.app.R
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// « Pluie d'étoiles » — l'atelier au crayon gras, commun à tous les écrans du jeu (menu, partie, fin) :
// les couleurs de cire, la fabrique d'images ([CrayonKit]), la famille d'étoiles et l'observatoire ([StarArt]).
//
// Un dessin = un aplat, des hachures de cire claires et foncées, le grain du papier et un contour bleu nuit
// tremblé. Tout est préparé une seule fois, hors du fil d'affichage, dans des images ; l'animation ne fait
// ensuite que les poser, les tourner et les agrandir : rien n'est alloué par image.
// ===========================================================================

internal const val STAR_INK = 0xFF23205C.toInt()          // bleu nuit des contours
internal val StarInk = Color(0xFF23205C)
internal val StarCream = Color(0xFFFFF6DC)

internal val StarFont = FontFamily(
    Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black)
)

/** Couleurs d'un dessin au crayon : fond, hachures claires, hachures foncées. */
internal class Wax(val base: Int, val light: Int, val dark: Int)

internal val WaxGold = Wax(0xFFFFD84A.toInt(), 0xFFFFF3A6.toInt(), 0xFFFFB32E.toInt())
internal val WaxSleepy = Wax(0xFFA9C6FF.toInt(), 0xFFD9E7FF.toInt(), 0xFF7FA2EE.toInt())
internal val WaxCream = Wax(0xFFFFF6DC.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFE2A8.toInt())
internal val WaxLilac = Wax(0xFFEDE4FF.toInt(), 0xFFFFFFFF.toInt(), 0xFFCDBBFA.toInt())
internal val WaxCrown = Wax(0xFFFF7396.toInt(), 0xFFFFB0C6.toInt(), 0xFFF04E7C.toInt())
internal val WaxGarland = arrayOf(
    WaxGold,
    Wax(0xFFFF9EC4.toInt(), 0xFFFFD0E3.toInt(), 0xFFF3709F.toInt()),
    Wax(0xFF8FD3FF.toInt(), 0xFFCDEBFF.toInt(), 0xFF5AAEF0.toInt()),
    Wax(0xFF9CEBB4.toInt(), 0xFFD3F8DE.toInt(), 0xFF5FCB86.toInt()),
    Wax(0xFFCBA9FF.toInt(), 0xFFE6D7FF.toInt(), 0xFFA47BF2.toInt())
)

/** Cire pêche : la sixième couleur des étoiles qui tombent. */
internal val WaxPeach = Wax(0xFFFFBC82.toInt(), 0xFFFFDDB8.toInt(), 0xFFFF9150.toInt())
private val WaxCap = Wax(0xFF8F78F0.toInt(), 0xFFBBAAFF.toInt(), 0xFF6E50DC.toInt())
private val WaxNight = Wax(0xFF2E47C4.toInt(), 0xFF5470E6.toInt(), 0xFF2034A0.toInt())
private val WaxHillFar = Wax(0xFF4FA3A8.toInt(), 0xFF7CC6C4.toInt(), 0xFF3A8794.toInt())
private val WaxHill = Wax(0xFF7FD3A8.toInt(), 0xFFB7EDC4.toInt(), 0xFF4FB593.toInt())
private val WaxDome = Wax(0xFFF3EEFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFC6BAF2.toInt())
private val WaxWall = Wax(0xFFFFE6BC.toInt(), 0xFFFFF7E2.toInt(), 0xFFF6C587.toInt())
private val WaxWindow = Wax(0xFFFFE05A.toInt(), 0xFFFFF7B8.toInt(), 0xFFFFC23C.toInt())
private val WaxDoor = Wax(0xFF7C62DE.toInt(), 0xFFA18CF2.toInt(), 0xFF5F45C2.toInt())
private val WaxTube = Wax(0xFF62BEF7.toInt(), 0xFFA9E0FF.toInt(), 0xFF3896DE.toInt())

/** Arc-en-ciel de la super étoile, de l'extérieur vers le cœur. */
private val WaxRainbow = arrayOf(
    Wax(0xFFFF6F97.toInt(), 0xFFFFA9C2.toInt(), 0xFFF04C7C.toInt()), Wax(0xFFFFA04D.toInt(), 0xFFFFC98F.toInt(), 0xFFFF7F2A.toInt()),
    WaxGold, Wax(0xFF74E0A0.toInt(), 0xFFB6F5CB.toInt(), 0xFF3FC47B.toInt()), Wax(0xFF66C8FF.toInt(), 0xFFB0E4FF.toInt(), 0xFF35A2EE.toInt())
)

/** Nombre de variantes d'un même dessin : on les alterne, le trait « vibre » comme un dessin animé fait main. */
internal const val STAR_BOIL = 3

// ---------------------------------------------------------------------------
// Atelier : fabrique les images au crayon
// ---------------------------------------------------------------------------

internal class CrayonKit(private val dens: Float, private val face: Typeface?) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val box = RectF()

    /** Remplit [path] à la cire : aplat, hachures serrées en biais, grain du papier, puis contour tremblé. */
    fun wax(c: android.graphics.Canvas, path: android.graphics.Path, w: Wax, seed: Int, outline: Float = 3.2f, shade: Boolean = true, wobble: Float = 0f) {
        val rnd = java.util.Random(seed * 7919L + 17L)
        path.computeBounds(box, true)
        val bl = box.left; val bt = box.top; val bw = box.width(); val bh = box.height()
        c.save(); c.clipPath(path)
        c.drawColor(w.base)
        line.pathEffect = null
        val ang = -0.62f + (rnd.nextFloat() - 0.5f) * 0.24f
        val dx = cos(ang); val dy = sin(ang)
        val diag = bw + bh
        val cx = bl + bw / 2f; val cy = bt + bh / 2f
        var s = -diag * 0.5f
        while (s < diag * 0.5f) {
            // le haut gauche prend la lumière : plus de hachures claires là, plus de foncées en bas à droite
            val lightSide = shade && s < 0f
            line.color = if (rnd.nextFloat() < (if (lightSide) 0.72f else 0.30f)) w.light else w.dark
            line.alpha = 55 + rnd.nextInt(95)
            line.strokeWidth = (1.8f + 3.0f * rnd.nextFloat()) * dens
            val ox = cx - dy * s; val oy = cy + dx * s
            val a0 = -diag * 0.5f * (0.55f + 0.45f * rnd.nextFloat()); val a1 = diag * 0.5f * (0.55f + 0.45f * rnd.nextFloat())
            val wob = (rnd.nextFloat() - 0.5f) * 5f * dens
            c.drawLine(ox + dx * a0, oy + dy * a0 + wob, ox + dx * a1, oy + dy * a1 - wob, line)
            s += 3.4f * dens * (0.5f + rnd.nextFloat())
        }
        // grain : le papier qui reste visible sous la cire
        fill.style = Paint.Style.FILL; fill.shader = null; fill.xfermode = null
        fill.color = 0xFFFFFFFF.toInt()
        val grains = (bw * bh / (70f * dens * dens)).toInt().coerceAtMost(1600)
        for (i in 0 until grains) {
            fill.alpha = 16 + rnd.nextInt(34)
            c.drawCircle(bl + rnd.nextFloat() * bw, bt + rnd.nextFloat() * bh, (0.45f + 0.8f * rnd.nextFloat()) * dens, fill)
        }
        c.restore()
        if (outline > 0f) stroke(c, path, STAR_INK, outline, seed, 255, wobble)
    }

    /** Trait de crayon : un passage appuyé, un second plus fin qui déborde un peu. [wobble] : force du tremblé (0 = selon la taille). */
    fun stroke(c: android.graphics.Canvas, path: android.graphics.Path, color: Int, width: Float, seed: Int, alpha: Int = 255, wobble: Float = 0f) {
        val k = (seed % STAR_BOIL + STAR_BOIL) % STAR_BOIL
        // petit dessin : le tremblé rapetisse avec lui (sinon un rond devient une patate)
        path.computeBounds(box, true)
        val f = if (wobble > 0f) wobble else (max(box.width(), box.height()) / (46f * dens)).coerceIn(0.16f, 1f)
        line.color = color; line.alpha = alpha
        line.strokeWidth = width * dens
        line.pathEffect = DiscretePathEffect((6.5f + 1.7f * k) * dens * f, (0.9f + 0.25f * k) * dens * f)
        c.drawPath(path, line)
        line.alpha = alpha * 150 / 255
        line.strokeWidth = width * 0.42f * dens
        line.pathEffect = DiscretePathEffect((10f + 2.3f * k) * dens * f, (1.9f + 0.3f * k) * dens * f)
        c.drawPath(path, line)
        line.pathEffect = null
    }

    /** Texte découpé dans la cire. Réduit la taille si le texte dépasse [maxW]. */
    fun text(text: String, px: Float, maxW: Float, w: Wax, seed: Int, outline: Float = 3.4f): ImageBitmap {
        fill.typeface = face; fill.letterSpacing = 0.03f
        var size = px
        fill.textSize = size
        var tw = fill.measureText(text)
        val pad = (outline + 5f) * dens
        if (tw + 2f * pad > maxW && tw > 0f) { size *= (maxW - 2f * pad) / tw; fill.textSize = size; tw = fill.measureText(text) }
        val ol = min(outline, size / dens * 0.085f).coerceAtLeast(1.8f)
        val fm = fill.fontMetrics
        val bw = ceil(tw + 2f * pad).toInt().coerceAtLeast(2)
        val bh = ceil(fm.descent - fm.ascent + 2f * pad).toInt().coerceAtLeast(2)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Path()
        fill.getTextPath(text, 0, text.length, pad, pad - fm.ascent, p)
        // ombre portée au crayon bleu nuit
        fill.style = Paint.Style.FILL; fill.color = STAR_INK; fill.alpha = 150
        c.save(); c.translate(0f, size * 0.07f); c.drawPath(p, fill)
        line.color = STAR_INK; line.alpha = 150; line.strokeWidth = ol * dens; line.pathEffect = null; c.drawPath(p, line)
        c.restore()
        // petites lettres : contour plus fin et moins tremblé, elles restent lisibles
        wax(c, p, w, seed, ol, wobble = (size / (44f * dens)).coerceIn(0.25f, 1f))
        return bmp.asImageBitmap()
    }

    /** Étoile dodue aux pointes arrondies, centrée en (cx, cy), première pointe vers le haut. */
    fun starPath(cx: Float, cy: Float, r: Float, inner: Float = 0.56f, round: Float = 0.34f): android.graphics.Path {
        val px = FloatArray(10); val py = FloatArray(10)
        for (k in 0 until 10) {
            val a = -PI / 2 + k * PI / 5
            val rr = if (k % 2 == 0) r else r * inner
            px[k] = cx + (cos(a) * rr).toFloat(); py[k] = cy + (sin(a) * rr).toFloat()
        }
        val p = android.graphics.Path()
        for (k in 0 until 10) {
            val a = (k + 9) % 10; val b = (k + 1) % 10
            // les pointes sont plus arrondies que les creux
            val f = if (k % 2 == 0) round else round * 0.55f
            val x0 = px[k] + (px[a] - px[k]) * f; val y0 = py[k] + (py[a] - py[k]) * f
            val x1 = px[k] + (px[b] - px[k]) * f; val y1 = py[k] + (py[b] - py[k]) * f
            if (k == 0) p.moveTo(x0, y0) else p.lineTo(x0, y0)
            p.quadTo(px[k], py[k], x1, y1)
        }
        p.close()
        return p
    }

    /**
     * Grande étoile du score dans une image carrée de côté 2,6 r (marge pour la couronne).
     * [mood] : 0 = étoile simple, 1 = endormie sous son bonnet de nuit (zéro point), 2 = couronnée (record).
     */
    fun bigStar(r: Float, w: Wax, mood: Int, seed: Int): ImageBitmap {
        val side = ceil(r * 2.6f).toInt()
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val cx = side / 2f; val cy = side / 2f
        val p = starPath(cx, cy, r)
        // ombre douce sous l'étoile
        fill.style = Paint.Style.FILL; fill.color = STAR_INK; fill.alpha = 95
        c.save(); c.translate(0f, r * 0.07f); c.drawPath(p, fill); c.restore()
        wax(c, p, w, seed, 4.2f)
        // reflet : trait de craie blanche en haut à gauche
        val shine = android.graphics.Path()
        shine.moveTo(cx - r * 0.44f, cy - r * 0.13f); shine.quadTo(cx - r * 0.30f, cy - r * 0.33f, cx - r * 0.13f, cy - r * 0.40f)
        stroke(c, shine, 0xFFFFFFFF.toInt(), 5.5f, seed + 1, 200)
        if (mood == 1) {
            // bonnet de nuit posé sur la pointe du haut : elle dort (aucun visage sur les objets du jeu)
            c.save(); c.rotate(-10f, cx, cy - r); c.translate(cx - r * 0.02f, cy - r * 0.74f)
            val cw = r * 0.34f; val ch = r * 0.32f
            val k = android.graphics.Path()
            k.moveTo(-cw, 0f); k.quadTo(-cw * 0.72f, -ch * 1.35f, cw * 0.30f, -ch * 1.36f)
            k.quadTo(cw * 1.45f, -ch * 1.34f, cw * 1.86f, -ch * 0.10f)
            k.quadTo(cw * 1.30f, -ch * 0.62f, cw, 0f); k.close()
            wax(c, k, WaxCap, seed + 3, 3.4f)
            val band = android.graphics.Path()
            band.addRoundRect(-cw * 1.18f, -ch * 0.20f, cw * 1.18f, ch * 0.24f, ch * 0.22f, ch * 0.22f, android.graphics.Path.Direction.CW)
            wax(c, band, WaxCream, seed + 4, 3.2f)
            val pom = android.graphics.Path(); pom.addCircle(cw * 1.88f, ch * 0.06f, r * 0.085f, android.graphics.Path.Direction.CW)
            wax(c, pom, WaxCream, seed + 5, 3.0f)
            c.restore()
        }
        if (mood == 2) {
            // couronne posée de travers sur la pointe du haut
            c.save(); c.rotate(-13f, cx, cy - r); c.translate(cx - r * 0.06f, cy - r * 0.86f)
            crownAt(c, r, seed + 3, 3.4f)
            c.restore()
        }
        return bmp.asImageBitmap()
    }

    /** Couronne de cire rose, base centrée sur l'origine, à l'échelle d'une étoile de rayon [r]. */
    private fun crownAt(c: android.graphics.Canvas, r: Float, seed: Int, outline: Float) {
        val cw = r * 0.33f; val ch = r * 0.34f
        val k = android.graphics.Path()
        k.moveTo(-cw, 0f); k.lineTo(-cw * 1.12f, -ch); k.lineTo(-cw * 0.50f, -ch * 0.48f); k.lineTo(0f, -ch * 1.18f)
        k.lineTo(cw * 0.50f, -ch * 0.48f); k.lineTo(cw * 1.12f, -ch); k.lineTo(cw, 0f); k.close()
        wax(c, k, WaxCrown, seed, outline)
        fill.color = 0xFFFFF6DC.toInt(); fill.alpha = 255
        c.drawCircle(-cw * 1.12f, -ch, r * 0.045f, fill); c.drawCircle(0f, -ch * 1.18f, r * 0.05f, fill); c.drawCircle(cw * 1.12f, -ch, r * 0.045f, fill)
        line.color = STAR_INK; line.alpha = 255; line.strokeWidth = outline * 0.6f * dens
        c.drawCircle(-cw * 1.12f, -ch, r * 0.045f, line); c.drawCircle(0f, -ch * 1.18f, r * 0.05f, line); c.drawCircle(cw * 1.12f, -ch, r * 0.045f, line)
    }

    /** Petite couronne seule (record) dans une image large de [side]. */
    fun crown(side: Int, seed: Int): ImageBitmap = image(side, (side * 0.72f).toInt()) { c ->
        c.translate(side / 2f, side * 0.62f)
        crownAt(c, side * 1.10f, seed, 2.6f)
    }

    /** Étoile de la guirlande (image carrée de côté [side]) ; [empty] : simple contour en pointillés, place à prendre ; [shine] : reflet de craie. */
    fun smallStar(side: Int, w: Wax, seed: Int, empty: Boolean, outline: Float = 3.0f, shine: Boolean = false): ImageBitmap {
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val r = side * 0.455f
        val p = starPath(side / 2f, side * 0.52f, r)
        if (empty) {
            fill.style = Paint.Style.FILL; fill.color = 0xFFFFFFFF.toInt(); fill.alpha = 38
            c.drawPath(p, fill)
            line.color = 0xFFFFFFFF.toInt(); line.alpha = 190; line.strokeWidth = 2.4f * dens
            line.pathEffect = android.graphics.DashPathEffect(floatArrayOf(7f * dens, 6f * dens), 0f)
            c.drawPath(p, line); line.pathEffect = null
        } else {
            fill.style = Paint.Style.FILL; fill.color = STAR_INK; fill.alpha = 90
            c.save(); c.translate(0f, side * 0.03f); c.drawPath(p, fill); c.restore()
            wax(c, p, w, seed, outline)
            if (shine) {
                // reflet : le même trait de craie que sur la grande étoile du score
                val cx = side / 2f; val cy = side * 0.52f
                val sh = android.graphics.Path()
                sh.moveTo(cx - r * 0.46f, cy - r * 0.13f); sh.quadTo(cx - r * 0.32f, cy - r * 0.33f, cx - r * 0.15f, cy - r * 0.42f)
                stroke(c, sh, 0xFFFFFFFF.toInt(), outline * 1.25f, seed + 1, 215)
            }
        }
        return bmp.asImageBitmap()
    }

    /** Fond d'un bouton : galet de cire au contour tremblé. */
    fun pill(wPx: Int, hPx: Int, w: Wax, seed: Int): ImageBitmap {
        val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val m = 5f * dens
        val p = android.graphics.Path()
        val rr = (hPx - 2f * m - 4f * dens) / 2f
        p.addRoundRect(m, m, wPx - m, hPx - m - 4f * dens, rr, rr, android.graphics.Path.Direction.CW)
        fill.style = Paint.Style.FILL; fill.color = STAR_INK; fill.alpha = 150
        c.save(); c.translate(0f, 4f * dens); c.drawPath(p, fill); c.restore()
        wax(c, p, w, seed, 3.6f)
        // reflet de craie sous le bord du haut
        val s = android.graphics.Path()
        s.moveTo(m + rr * 0.9f, m + 7f * dens); s.lineTo(wPx - m - rr * 0.9f, m + 7f * dens)
        stroke(c, s, 0xFFFFFFFF.toInt(), 3.2f, seed + 5, 170)
        return bmp.asImageBitmap()
    }

    /** Rayons de fête derrière l'étoile du record (image carrée, fondue vers les bords). */
    fun rays(side: Int, seed: Int): ImageBitmap {
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val cx = side / 2f; val r = side / 2f
        val n = 12
        for (i in 0 until n) {
            val a0 = (i - 0.27f) / n * 2f * PI.toFloat(); val a1 = (i + 0.27f) / n * 2f * PI.toFloat()
            val p = android.graphics.Path()
            p.moveTo(cx, cx); p.lineTo(cx + cos(a0) * r, cx + sin(a0) * r); p.lineTo(cx + cos(a1) * r, cx + sin(a1) * r); p.close()
            wax(c, p, if (i % 2 == 0) WaxGold else WaxCream, seed + i, 0f, shade = false)
        }
        // fondu radial : pleins près de l'étoile, transparents au bord
        fill.style = Paint.Style.FILL; fill.alpha = 255
        fill.shader = RadialGradient(cx, cx, r, intArrayOf(0x8CFFFFFF.toInt(), 0x4DFFFFFF, 0x00FFFFFF), floatArrayOf(0.28f, 0.60f, 1f), Shader.TileMode.CLAMP)
        fill.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        c.drawRect(0f, 0f, side.toFloat(), side.toFloat(), fill)
        fill.shader = null; fill.xfermode = null
        return bmp.asImageBitmap()
    }

    // ---- menu, bandeau, particules, observatoire

    private inline fun image(w: Int, h: Int, draw: (android.graphics.Canvas) -> Unit): ImageBitmap {
        val bmp = Bitmap.createBitmap(max(2, w), max(2, h), Bitmap.Config.ARGB_8888)
        draw(android.graphics.Canvas(bmp))
        return bmp.asImageBitmap()
    }

    private fun circle(x: Float, y: Float, r: Float) = android.graphics.Path().apply { addCircle(x, y, r, android.graphics.Path.Direction.CW) }
    private fun roundRect(l: Float, t: Float, r: Float, b: Float, k: Float) =
        android.graphics.Path().apply { addRoundRect(l, t, r, b, k, k, android.graphics.Path.Direction.CW) }

    /**
     * Titre du menu en cire. [two] : sur deux lignes, coupé à l'espace le plus proche du milieu. Le contour suit la
     * taille des lettres : un long titre reste lisible.
     */
    fun title(text: String, px: Float, maxW: Float, w: Wax, seed: Int, two: Boolean): ImageBitmap {
        fun line(s: String, size: Float, sd: Int) = text(s, size, maxW, w, sd, (size / dens * 0.075f).coerceIn(2.0f, 3.8f))
        val cut = text.indices.filter { text[it] == ' ' }.minByOrNull { kotlin.math.abs(it - text.length / 2) }
        if (!two || cut == null) return line(text, fitText(arrayOf(text), px, maxW * 0.93f), seed)
        val a = text.substring(0, cut); val b = text.substring(cut + 1)
        val size = fitText(arrayOf(a, b), px, maxW * 0.93f)
        val la = line(a, size, seed); val lb = line(b, size, seed + STAR_BOIL)
        val step = (size * 0.95f).toInt()
        return image(max(la.width, lb.width), step + lb.height) { c ->
            c.drawBitmap(la.asAndroidBitmap(), (c.width - la.width) / 2f, 0f, null)
            c.drawBitmap(lb.asAndroidBitmap(), (c.width - lb.width) / 2f, step.toFloat(), null)
        }
    }

    /** Taille (≤ [px]) à laquelle le plus long des [texts] tient dans [maxW]. */
    fun fitText(texts: Array<String>, px: Float, maxW: Float): Float {
        fill.typeface = face; fill.letterSpacing = 0f; fill.textSize = px
        var m = 1f
        for (t in texts) m = max(m, fill.measureText(t))
        return if (m > maxW) px * maxW / m else px
    }

    /** Nom sur un galet de cire à sa mesure, haut de [hPx] : encre bleu nuit sur couleur claire. */
    fun label(text: String, px: Float, hPx: Float, w: Wax, seed: Int): ImageBitmap {
        fill.typeface = face; fill.letterSpacing = 0f; fill.textSize = px
        val tw = fill.measureText(text)
        val img = pill(ceil(tw + 34f * dens).toInt(), hPx.toInt(), w, seed)
        val c = android.graphics.Canvas(img.asAndroidBitmap())
        fill.typeface = face; fill.letterSpacing = 0f; fill.textSize = px
        fill.style = Paint.Style.FILL; fill.shader = null; fill.color = STAR_INK; fill.alpha = 255
        c.drawText(text, (img.width - tw) / 2f, hPx / 2f - 2f * dens - (fill.ascent() + fill.descent()) / 2f, fill)
        return img
    }

    /** Galet rond (bouton) de côté [side], avec son ombre et un reflet. */
    fun disc(side: Int, w: Wax, seed: Int): ImageBitmap = image(side, side) { c ->
        val r = side / 2f - 5f * dens; val cx = side / 2f; val cy = side / 2f - 1.5f * dens
        fill.style = Paint.Style.FILL; fill.shader = null; fill.color = STAR_INK; fill.alpha = 150
        c.drawCircle(cx, cy + 3.5f * dens, r, fill)
        wax(c, circle(cx, cy, r), w, seed, 3.4f)
        val a = android.graphics.Path(); a.addArc(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f, 200f, 60f)
        stroke(c, a, 0xFFFFFFFF.toInt(), 2.8f, seed + 5, 190)
    }

    /** Le ciel vu dans une lunette : nuit de cire, points d'étoiles, deux collines et un tout petit observatoire. */
    fun lensSky(side: Int, seed: Int): ImageBitmap = image(side, side) { c ->
        val r = side / 2f; val rnd = java.util.Random(seed * 31L + 5L)
        c.save(); c.clipPath(circle(r, r, r * 0.95f))
        wax(c, circle(r, r, r), WaxNight, seed, 0f, shade = false)
        fill.style = Paint.Style.FILL; fill.shader = null
        for (i in 0 until 16) {
            fill.color = 0xFFFFF6DC.toInt(); fill.alpha = 110 + rnd.nextInt(120)
            c.drawCircle(r * (0.2f + 1.6f * rnd.nextFloat()), r * (0.15f + 1.15f * rnd.nextFloat()), (0.8f + 1.1f * rnd.nextFloat()) * dens, fill)
        }
        val far = android.graphics.Path()
        far.moveTo(-2f, r * 1.66f); far.quadTo(r * 0.55f, r * 1.36f, r * 1.3f, r * 1.72f); far.lineTo(r * 1.3f, r * 2f); far.lineTo(-2f, r * 2f); far.close()
        wax(c, far, WaxHillFar, seed + 1, 2.4f)
        val near = android.graphics.Path()
        near.moveTo(r * 0.35f, r * 2.02f); near.quadTo(r * 1.25f, r * 1.34f, r * 2.05f, r * 1.66f); near.lineTo(r * 2.05f, r * 2.05f); near.close()
        // le petit observatoire se pose derrière la crête
        val ox = r * 1.33f; val oy = r * 1.55f; val dr = r * 0.15f
        val w = roundRect(ox - dr * 0.86f, oy - dr, ox + dr * 0.86f, oy + dr * 0.6f, dr * 0.1f); wax(c, w, WaxWall, seed + 2, 1.9f)
        val d = android.graphics.Path(); d.addArc(ox - dr, oy - dr * 1.95f, ox + dr, oy + dr * 0.05f, 180f, 180f); d.close(); wax(c, d, WaxDome, seed + 3, 1.9f)
        wax(c, near, WaxHill, seed + 4, 2.4f)
        c.restore()
    }

    /** L'anneau de la lunette (laiton de cire coloré [w]) et le reflet sur le verre ; le centre est vide. */
    fun lensRing(side: Int, w: Wax, seed: Int): ImageBitmap = image(side, side) { c ->
        val cx = side / 2f; val cy = side / 2f; val m = 4f * dens
        val ro = cx - m; val ri = ro * 0.875f
        fun band(o: Float, i: Float) = android.graphics.Path().apply {
            addCircle(cx, cy, o, android.graphics.Path.Direction.CW); addCircle(cx, cy, i, android.graphics.Path.Direction.CW)
            fillType = android.graphics.Path.FillType.EVEN_ODD
        }
        // ombre du bord sur le verre, puis l'anneau
        fill.style = Paint.Style.FILL; fill.shader = null; fill.color = STAR_INK; fill.alpha = 70
        c.save(); c.clipPath(circle(cx, cy, ro)); c.translate(0f, ro * 0.035f); c.drawPath(band(ro * 1.1f, ri * 0.985f), fill); c.restore()
        fill.alpha = 150; c.save(); c.translate(0f, 3f * dens); c.drawPath(band(ro, ro * 0.95f), fill); c.restore()
        wax(c, band(ro, ri), w, seed, 3.2f)
        val a = android.graphics.Path(); val rm = (ro + ri) / 2f
        a.addArc(cx - rm, cy - rm, cx + rm, cy + rm, 205f, 48f); stroke(c, a, 0xFFFFFFFF.toInt(), 3f, seed + 5, 200)
        val g = android.graphics.Path(); val rg = ri * 0.84f
        g.addArc(cx - rg, cy - rg, cx + rg, cy + rg, 196f, 44f); stroke(c, g, 0xFFFFFFFF.toInt(), 3.4f, seed + 6, 120)
    }

    /** Petite forme d'éclat (cœur, goutte, bille de gelée, étincelle, confetti…) au contour bleu nuit. */
    fun bit(kind: Int, side: Int, w: Wax, seed: Int): ImageBitmap = image(side, side) { c ->
        val s = side.toFloat(); val h = s / 2f; val r = s * 0.40f
        val p = android.graphics.Path()
        when (kind) {
            BIT_HEART -> {
                p.moveTo(h, h + r * 0.95f); p.cubicTo(h - r * 1.7f, h - r * 0.10f, h - r * 0.80f, h - r * 1.45f, h, h - r * 0.42f)
                p.cubicTo(h + r * 0.80f, h - r * 1.45f, h + r * 1.7f, h - r * 0.10f, h, h + r * 0.95f)
            }
            BIT_DROP -> {
                p.moveTo(h, h - r); p.cubicTo(h + r * 0.35f, h - r * 0.45f, h + r * 0.80f, h - r * 0.05f, h + r * 0.70f, h + r * 0.42f)
                p.cubicTo(h + r * 0.55f, h + r * 1.10f, h - r * 0.55f, h + r * 1.10f, h - r * 0.70f, h + r * 0.42f)
                p.cubicTo(h - r * 0.80f, h - r * 0.05f, h - r * 0.35f, h - r * 0.45f, h, h - r)
            }
            BIT_BLOB -> p.addOval(h - r * 0.92f, h - r * 0.84f, h + r * 0.92f, h + r * 0.84f, android.graphics.Path.Direction.CW)
            BIT_SPARK -> for (k in 0 until 8) {
                val a = k * PI / 4 - PI / 2; val rr = if (k % 2 == 0) r * 1.12f else r * 0.40f
                val x = h + (cos(a) * rr).toFloat(); val y = h + (sin(a) * rr).toFloat()
                if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            else -> p.addRoundRect(h - r, h - r * 0.46f, h + r, h + r * 0.46f, r * 0.2f, r * 0.2f, android.graphics.Path.Direction.CW)
        }
        p.close()
        wax(c, p, w, seed, 2.0f)
        if (kind == BIT_HEART || kind == BIT_DROP || kind == BIT_BLOB) {
            fill.style = Paint.Style.FILL; fill.shader = null; fill.color = 0xFFFFFFFF.toInt(); fill.alpha = 215
            c.drawCircle(h - r * 0.36f, h - r * (if (kind == BIT_DROP) -0.18f else 0.34f), r * 0.17f, fill)
        }
    }

    /** La super étoile : la forme des autres, en arc-en-ciel d'étoiles emboîtées. Son rayon = [side] / [SUPER_W]. */
    fun rainbowStar(side: Int, seed: Int): ImageBitmap = image(side, side) { c ->
        val h = side / 2f; val r = side / SUPER_W; val p = starPath(h, h, r)
        fill.style = Paint.Style.FILL; fill.shader = null; fill.color = STAR_INK; fill.alpha = 95
        c.save(); c.translate(0f, r * 0.06f); c.drawPath(p, fill); c.restore()
        c.save(); c.clipPath(p)
        for (i in WaxRainbow.indices) wax(c, starPath(h, h, r * (1f - 0.165f * i)), WaxRainbow[i], seed + i, 0f)
        c.restore()
        stroke(c, p, STAR_INK, 4.2f, seed)
        val sh = android.graphics.Path()
        sh.moveTo(h - r * 0.45f, h - r * 0.14f); sh.quadTo(h - r * 0.31f, h - r * 0.34f, h - r * 0.13f, h - r * 0.42f)
        stroke(c, sh, 0xFFFFFFFF.toInt(), 5.2f, seed + 1, 225)
    }
    fun whiteStar(side: Int): ImageBitmap = image(side, side) { c ->
        fill.style = Paint.Style.FILL; fill.shader = null; fill.color = 0xFFFFFFFF.toInt(); fill.alpha = 255
        c.drawPath(starPath(side / 2f, side / 2f, side / SUPER_W), fill)
    }

    /** Cercle de craie blanche au trait irrégulier (onde du toucher). */
    fun chalkRing(side: Int, seed: Int): ImageBitmap = image(side, side) { c ->
        stroke(c, circle(side / 2f, side / 2f, side / 2f - 5f * dens), 0xFFFFFFFF.toInt(), 4.2f, seed)
    }

    /** Halo doux, sans contour (éclair du toucher, lueurs). */
    fun glow(side: Int, color: Int): ImageBitmap = image(side, side) { c ->
        val r = side / 2f
        fill.style = Paint.Style.FILL; fill.alpha = 255
        fill.shader = RadialGradient(r, r, r, intArrayOf(color, (color and 0xFFFFFF) or (0x78 shl 24), color and 0xFFFFFF), floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(r, r, r, fill); fill.shader = null
    }

    /**
     * L'observatoire de la colline (image large de [w], haute de [OBS_RATIO] × [w]) : tour ronde, fenêtre allumée, porte,
     * coupole nervurée, touffes d'herbe au pied. La lunette et sa fente sont une image à part ([obsScope]) qui pivote.
     */
    fun obsBase(w: Int, seed: Int): ImageBitmap = image(w, (w * OBS_RATIO).toInt()) { c ->
        val u = w.toFloat(); val cx = u / 2f; val dr = u * OBS_DOME_R; val dy = u * OBS_DOME_Y; val bot = u * (OBS_RATIO - 0.05f)
        val o = 3.2f
        val wall = android.graphics.Path()
        wall.moveTo(cx - dr * 0.84f, dy); wall.lineTo(cx + dr * 0.84f, dy); wall.lineTo(cx + dr * 0.96f, bot); wall.lineTo(cx - dr * 0.96f, bot); wall.close()
        wax(c, wall, WaxWall, seed, o)
        // porte voûtée et fenêtres allumées
        val dw = dr * 0.23f; val dh = (bot - dy) * 0.66f
        val door = android.graphics.Path(); door.moveTo(cx - dw, bot); door.lineTo(cx - dw, bot - dh + dw); door.arcTo(cx - dw, bot - dh, cx + dw, bot - dh + 2f * dw, 180f, 180f, false); door.lineTo(cx + dw, bot); door.close()
        wax(c, door, WaxDoor, seed + 1, o * 0.85f)
        val wy = dy + (bot - dy) * 0.50f
        wax(c, circle(cx - dr * 0.57f, wy, dr * 0.145f), WaxWindow, seed + 2, o * 0.8f); wax(c, circle(cx + dr * 0.57f, wy, dr * 0.145f), WaxWindow, seed + 3, o * 0.8f)
        // coupole et ses nervures
        val dome = android.graphics.Path(); dome.addArc(cx - dr, dy - dr, cx + dr, dy + dr, 180f, 180f); dome.close()
        wax(c, dome, WaxDome, seed + 4, o)
        val rib = android.graphics.Path()
        rib.addArc(cx - dr * 0.55f, dy - dr, cx + dr * 0.55f, dy + dr, 180f, 180f)
        c.save(); c.clipPath(dome); stroke(c, rib, 0xFF9A8AD8.toInt(), 1.8f, seed + 5, 220); c.restore()
        // balcon rose entre la tour et la coupole
        wax(c, roundRect(cx - dr * 1.10f, dy - dr * 0.10f, cx + dr * 1.10f, dy + dr * 0.10f, dr * 0.10f), WaxCrown, seed + 6, o)
        // herbe : la colline remonte un peu sur le pied
        val grass = android.graphics.Path(); val n = 9; val x0 = cx - dr * 1.12f; val st = dr * 2.24f / n
        grass.moveTo(x0, u * OBS_RATIO)
        for (i in 0 until n) { grass.lineTo(x0 + st * i, bot + u * 0.02f); grass.quadTo(x0 + st * (i + 0.3f), bot - u * 0.045f * (1f + (i % 3) * 0.4f), x0 + st * (i + 1), bot + u * 0.02f) }
        grass.lineTo(x0 + dr * 2.24f, u * OBS_RATIO); grass.close()
        wax(c, grass, WaxHill, seed + 7, 0f)
    }

    /** La fente de la coupole et la lunette qui en sort, pointées vers le haut ; pivot = milieu du bas de l'image. */
    fun obsScope(obsW: Int, seed: Int): ImageBitmap {
        val dr = obsW * OBS_DOME_R
        val w = (dr * 0.80f).toInt(); val h = (dr * OBS_SCOPE_LEN).toInt()
        return image(w, h) { c ->
            val cx = w / 2f; val o = 2.8f
            fun y(k: Float) = h - dr * k
            // fente sombre de la coupole
            fill.style = Paint.Style.FILL; fill.shader = null; fill.color = 0xFF35307C.toInt(); fill.alpha = 255
            val slit = roundRect(cx - dr * 0.20f, y(0.93f), cx + dr * 0.20f, y(0.16f), dr * 0.12f)
            c.drawPath(slit, fill); stroke(c, slit, STAR_INK, 2.2f, seed)
            wax(c, roundRect(cx - dr * 0.12f, y(1.30f), cx + dr * 0.12f, y(0.28f), dr * 0.05f), WaxTube, seed + 1, o)
            wax(c, roundRect(cx - dr * 0.145f, y(0.86f), cx + dr * 0.145f, y(0.74f), dr * 0.04f), WaxGold, seed + 2, o * 0.85f)
            wax(c, roundRect(cx - dr * 0.19f, y(1.56f), cx + dr * 0.19f, y(1.24f), dr * 0.07f), WaxGold, seed + 3, o)
        }
    }
}

internal const val BIT_HEART = 0
internal const val BIT_DROP = 1
internal const val BIT_BLOB = 2
internal const val BIT_SPARK = 3
internal const val BIT_PAPER = 4

/** Observatoire : hauteur / largeur de l'image, rayon et hauteur du centre de la coupole, longueur de la lunette (en rayons). */
internal const val OBS_RATIO = 0.90f
internal const val OBS_DOME_R = 0.40f
internal const val OBS_DOME_Y = 0.46f
internal const val OBS_SCOPE_LEN = 1.66f

/** Familles d'étoiles : une seule forme, une seule façon de colorier, six couleurs ; chacune éclate à sa façon. */
internal enum class StarKind(val color: Color, val wax: Wax) {
    GOLD(Color(0xFFFFD23F), WaxGold), PINK(Color(0xFFFF7EB6), WaxGarland[1]), BLUE(Color(0xFF5EC8FF), WaxGarland[2]),
    GREEN(Color(0xFF45E0AE), WaxGarland[3]), LILAC(Color(0xFFB77CFF), WaxGarland[4]), PEACH(Color(0xFFFFAE78), WaxPeach);

    companion object {
        val all = entries.toTypedArray()
        // un tiers d'étoiles d'or, le reste partagé entre les autres couleurs
        private val DEAL = arrayOf(GOLD, PINK, BLUE, GOLD, GREEN, LILAC, GOLD, PEACH, PINK, BLUE, GOLD, LILAC, GREEN)
        /** Couleur de l'étoile tirée au sort ([variant] de 0 à 99) dans l'emplacement [slot]. */
        fun of(variant: Int, slot: Int): StarKind = DEAL[(variant * 3 + slot) % DEAL.size]
    }
}

/**
 * Les images communes à tout le jeu (étoiles, éclats, observatoire, bandeau). Elles arrivent peu à peu :
 * [stage] monte de 1 à chaque lot prêt (1 : étoiles et bandeau ; 2 : éclats).
 */
internal class StarArt(private val dens: Float) {
    /** Étoiles qui tombent : [couleur][variante du trait], et leurs petites sœurs (icônes, confettis, aperçus). */
    val big = Array(StarKind.all.size) { arrayOfNulls<ImageBitmap>(2) }
    val mini = arrayOfNulls<ImageBitmap>(StarKind.all.size)
    val digits = arrayOfNulls<ImageBitmap>(10)
    /** Éclats : par famille, l'image principale et une version claire. */
    val bits = Array(StarKind.all.size) { arrayOfNulls<ImageBitmap>(2) }
    val papers = arrayOfNulls<ImageBitmap>(4)
    /** La super étoile (deux variantes du trait), sa silhouette blanche et les rayons qui tournent derrière elle. */
    val superStar = arrayOfNulls<ImageBitmap>(2)
    @Volatile var superWhite: ImageBitmap? = null
    @Volatile var rays: ImageBitmap? = null
    @Volatile var ring: ImageBitmap? = null
    @Volatile var glow: ImageBitmap? = null
    @Volatile var crown: ImageBitmap? = null
    @Volatile var chipTime: ImageBitmap? = null
    @Volatile var chipUrgent: ImageBitmap? = null
    @Volatile var chipStars: ImageBitmap? = null
    @Volatile var chipScore: ImageBitmap? = null
    var stage by mutableIntStateOf(0)
    /** Petites étoiles pour l'écran de fin (la première est d'or). */
    val minis: List<ImageBitmap> get() = mini.filterNotNull()

    fun bake(kit: CrayonKit) {
        if (stage >= 2) return
        fun px(dp: Float) = ceil(dp * dens).toInt()
        val chipH = px(HUD_H)
        for (k in StarKind.all) mini[k.ordinal] = kit.smallStar(px(34f), k.wax, 310 + k.ordinal, false, 1.7f, true)
        for (k in StarKind.all) big[k.ordinal][0] = kit.smallStar(px(118f), k.wax, 330 + k.ordinal * 3, false, 3.2f, true)
        chipTime = kit.pill(px(HUD_TIME_W), chipH, WaxLilac, 351); chipStars = kit.pill(px(HUD_STARS_W), chipH, WaxLilac, 353)
        chipScore = kit.pill(px(HUD_SCORE_W), chipH, WaxGold, 354)
        crown = kit.crown(px(48f), 356)
        glow = kit.glow(px(96f), 0xFFFFF3C4.toInt())
        for (d in 0 until 10) digits[d] = kit.text(d.toString(), 30f * dens, 4000f, WaxCream, 360 + d * 3, 3.0f)
        val sup = px(184f)
        superStar[0] = kit.rainbowStar(sup, 401); superWhite = kit.whiteStar(sup)
        stage = 1
        for (k in StarKind.all) big[k.ordinal][1] = kit.smallStar(px(118f), k.wax, 331 + k.ordinal * 3, false, 3.2f, true)
        chipUrgent = kit.pill(px(HUD_TIME_W), chipH, WaxGarland[1], 352)
        superStar[1] = kit.rainbowStar(sup, 402); rays = kit.rays(px(180f), 405)
        ring = kit.chalkRing(px(130f), 371)
        val b = px(34f)
        bits[0][0] = kit.bit(BIT_SPARK, b, WaxGold, 381); bits[0][1] = kit.bit(BIT_SPARK, b, WaxCream, 382)
        bits[1][0] = kit.bit(BIT_HEART, b, WaxCrown, 383); bits[1][1] = kit.bit(BIT_HEART, b, WaxGarland[1], 384)
        bits[2][0] = kit.bit(BIT_DROP, b, WaxGarland[2], 385); bits[2][1] = kit.bit(BIT_DROP, b, WaxLilac, 386)
        bits[3][0] = kit.bit(BIT_BLOB, b, WaxGarland[3], 387); bits[3][1] = kit.bit(BIT_BLOB, b, WaxCream, 388)
        bits[4][0] = kit.smallStar(b, WaxGarland[4], 389, false, 2f); bits[4][1] = kit.smallStar(b, WaxCream, 390, false, 2f)
        bits[5][0] = kit.bit(BIT_PAPER, b, WaxPeach, 391); bits[5][1] = kit.bit(BIT_PAPER, b, WaxCream, 392)
        papers[0] = bits[5][0]; papers[1] = kit.bit(BIT_PAPER, b, WaxGarland[1], 393); papers[2] = kit.bit(BIT_PAPER, b, WaxGold, 394); papers[3] = kit.bit(BIT_PAPER, b, WaxGarland[2], 395)
        stage = 2
    }
}

/** Bandeau de jeu : hauteur et largeurs fixes des galets (dp) — tout tient sur 360 dp à côté du bouton retour. */
internal const val HUD_H = 52f
internal const val HUD_TIME_W = 108f
internal const val HUD_STARS_W = 86f
internal const val HUD_SCORE_W = 88f


// ---------------------------------------------------------------------------
// Aides de dessin
// ---------------------------------------------------------------------------

internal fun starBackOut(x: Float): Float { val u = x.coerceIn(0f, 1f) - 1f; return 1f + 2.70158f * u * u * u + 1.70158f * u * u }
internal fun starSmooth(x: Float): Float { val u = x.coerceIn(0f, 1f); return u * u * (3f - 2f * u) }

/** Pose une image centrée en (cx, cy), large de [w] px, tournée de [rot] degrés. */
internal fun DrawScope.crayonSprite(img: ImageBitmap, cx: Float, cy: Float, w: Float, rot: Float = 0f, alpha: Float = 1f) {
    if (w <= 0.5f || alpha <= 0.003f) return
    val k = w / img.width
    withTransform({
        translate(cx, cy)
        if (rot != 0f) rotate(rot, Offset.Zero)
        scale(k, k, Offset.Zero)
        translate(-img.width / 2f, -img.height / 2f)
    }) { drawImage(img, alpha = alpha.coerceIn(0f, 1f)) }
}

/** Petit scintillement à quatre branches (deux traits croisés). */
internal fun DrawScope.crayonTwinkle(x: Float, y: Float, r: Float, color: Color, alpha: Float) {
    if (alpha <= 0.01f || r <= 0.3f) return
    val c = color.copy(alpha = alpha.coerceIn(0f, 1f))
    drawLine(c, Offset(x - r, y), Offset(x + r, y), r * 0.34f, StrokeCap.Round)
    drawLine(c, Offset(x, y - r), Offset(x, y + r), r * 0.34f, StrokeCap.Round)
}

/** Nombre écrit avec les chiffres au crayon, centré en (cx, cy), haut de [hgt] px, large d'au plus [maxW]. */
internal fun DrawScope.crayonNumber(digits: Array<ImageBitmap?>, value: Int, cx: Float, cy: Float, hgt: Float, maxW: Float, alpha: Float = 1f) {
    var v = max(0, value)
    var count = 1; var p = 10
    while (v >= p && count < 6) { count++; p *= 10 }
    val overlap = 0.14f                                   // les chiffres se chevauchent un peu : leurs contours se touchent
    var total = 0f
    var q = v
    val zero = digits[0] ?: return
    for (i in 0 until count) { val d = q % 10; q /= 10; total += (digits[d] ?: zero).width * (1f - overlap) }
    total += zero.width * overlap
    var k = hgt / zero.height
    if (total * k > maxW) k = maxW / total
    var x = cx + total * k / 2f
    q = v
    for (i in 0 until count) {
        val d = q % 10; q /= 10
        val img = digits[d] ?: zero
        val dw = img.width * k
        crayonSprite(img, x - dw / 2f, cy, dw, 0f, alpha)
        x -= dw * (1f - overlap)
    }
}

