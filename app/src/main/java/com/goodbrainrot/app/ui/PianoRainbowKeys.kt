package com.goodbrainrot.app.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ---------------------------------------------------------------------------------------------
// Clavier arc-en-ciel : touches « bonbon de verre » posées dans un écrin sombre.
//
// Le clavier au repos est dessiné une fois dans une texture ; par-dessus, un canevas ne redessine que
// les touches actives. L'état des touches vit dans des tableaux ([RainbowKeysFx]) que le toucher
// modifie directement : pas de recomposition, et rien n'est alloué pendant qu'on joue (pinceaux,
// tracés et ombre floue sont fabriqués une fois par taille de clavier dans [RainbowSkin]).
// ---------------------------------------------------------------------------------------------

/** Doigts suivis à la fois. */
internal const val RAINBOW_MAX_FINGERS = 10
private const val MAX_RIPPLES = 24
private const val MAX_SPARKS = 80

private const val RIPPLE_S = 0.62f        // durée d'une onde
private const val RIPPLE_ECHO_S = 0.12f   // retard de la seconde onde
private const val SHADOW_ALPHA = 0.72f
private const val GLOW_HOLD = 0.80f       // lumière d'une touche tenue
private const val GLOW_STRIKE = 1.35f     // éclat à la frappe (au-delà de 1 : cœur plus blanc)

/** Grille des touches, commune au dessin et au toucher. */
internal class RainbowLayout {
    var cols = 1; private set
    var rows = 1; private set
    var pad = 0f; private set
    var gapX = 0f; private set
    var gapY = 0f; private set
    var kw = 1f; private set
    var kh = 1f; private set

    fun set(w: Float, h: Float, cols: Int, rows: Int, density: Float) {
        this.cols = cols.coerceAtLeast(1)
        this.rows = rows.coerceAtLeast(1)
        pad = 7f * density
        gapX = (if (this.cols > 10) 4f else 5f) * density
        gapY = 9f * density
        kw = ((w - pad * 2f - gapX * (this.cols - 1)) / this.cols).coerceAtLeast(1f)
        kh = ((h - pad * 2f - gapY * (this.rows - 1)) / this.rows).coerceAtLeast(1f)
    }

    fun left(col: Int) = pad + col * (kw + gapX)
    fun top(row: Int) = pad + row * (kh + gapY)

    /** Touche sous le point : les interstices appartiennent à la touche la plus proche (aucune zone morte). */
    fun keyAt(x: Float, y: Float): Int {
        val c = ((x - pad + gapX / 2f) / (kw + gapX)).toInt().coerceIn(0, cols - 1)
        val r = ((y - pad + gapY / 2f) / (kh + gapY)).toInt().coerceIn(0, rows - 1)
        return r * cols + c
    }
}

/**
 * Vie des touches : enfoncement (ressort), lumière intérieure, ondes et étincelles.
 * Tout est en tableaux de taille fixe ; les positions sont en pixels du canevas du clavier.
 */
internal class RainbowKeysFx {
    var count = 0; private set
    var depth = FloatArray(0); private set   // 0 = au repos, 1 = au fond ; dépasse un peu des deux côtés (rebond)
    var glow = FloatArray(0); private set    // lumière intérieure
    var touchX = FloatArray(0); private set  // dernier point de contact de la touche
    var touchY = FloatArray(0); private set
    private var vel = FloatArray(0)
    private var held = IntArray(0)           // nombre de doigts sur la touche

    val ripKey = IntArray(MAX_RIPPLES) { -1 }
    val ripX = FloatArray(MAX_RIPPLES)
    val ripY = FloatArray(MAX_RIPPLES)
    val ripAge = FloatArray(MAX_RIPPLES)

    val spKey = IntArray(MAX_SPARKS) { -1 }
    val spX = FloatArray(MAX_SPARKS)
    val spY = FloatArray(MAX_SPARKS)
    val spAge = FloatArray(MAX_SPARKS)
    val spLife = FloatArray(MAX_SPARKS)
    val spSize = FloatArray(MAX_SPARKS)
    val spRot = FloatArray(MAX_SPARKS)
    val spWhite = BooleanArray(MAX_SPARKS)
    private val spVx = FloatArray(MAX_SPARKS)
    private val spVy = FloatArray(MAX_SPARKS)
    private val spSpin = FloatArray(MAX_SPARKS)

    /** Lu par le canevas : chaque changement redessine le clavier (sans recomposer). */
    var tick by mutableIntStateOf(0)
    /** Vrai tant qu'il reste quelque chose à animer : l'horloge ne tourne que là. */
    var alive by mutableStateOf(false)
    var time = 0f; private set
    var density = 1f
    private var seed = 0x2545F491

    fun resize(n: Int) {
        if (n == count) return
        count = n
        depth = FloatArray(n); vel = FloatArray(n); glow = FloatArray(n); held = IntArray(n)
        touchX = FloatArray(n); touchY = FloatArray(n)
        ripKey.fill(-1); spKey.fill(-1)
    }

    private fun rnd(): Float {
        seed = seed * 1664525 + 1013904223
        return ((seed ushr 8) and 0xFFFF) / 65535f
    }

    /** Un doigt arrive sur la touche [key] ([slide] : en glissant depuis une autre). */
    fun down(key: Int, x: Float, y: Float, slide: Boolean) {
        if (key !in 0 until count) return
        held[key]++
        touchX[key] = x; touchY[key] = y
        // la touche part tout de suite : l'image dessinée avec le toucher la montre déjà enfoncée
        if (depth[key] < 0.42f) depth[key] = 0.42f
        if (vel[key] < 9f) vel[key] = 9f
        glow[key] = GLOW_STRIKE
        addRipple(key, x, y)
        val n = if (slide) 3 else 6
        for (k in 0 until n) addSpark(key, x, y)
        alive = true
        tick++
    }

    fun move(key: Int, x: Float, y: Float) {
        if (key !in 0 until count) return
        touchX[key] = x; touchY[key] = y
    }

    fun up(key: Int) {
        if (key !in 0 until count) return
        if (held[key] > 0) held[key]--
        alive = true
    }

    fun releaseAll() {
        held.fill(0)
        if (count > 0) alive = true
    }

    private fun addRipple(key: Int, x: Float, y: Float) {
        var slot = 0
        var oldest = -1f
        for (i in 0 until MAX_RIPPLES) {
            if (ripKey[i] < 0) { slot = i; break }
            if (ripAge[i] > oldest) { oldest = ripAge[i]; slot = i }
        }
        ripKey[slot] = key; ripX[slot] = x; ripY[slot] = y; ripAge[slot] = 0f
    }

    private fun addSpark(key: Int, x: Float, y: Float) {
        var slot = 0
        var oldest = -1f
        for (i in 0 until MAX_SPARKS) {
            if (spKey[i] < 0) { slot = i; break }
            val a = spAge[i] / spLife[i]
            if (a > oldest) { oldest = a; slot = i }
        }
        val d = density
        spKey[slot] = key
        spX[slot] = x + (rnd() - 0.5f) * 26f * d
        spY[slot] = y - rnd() * 10f * d
        spVx[slot] = (rnd() - 0.5f) * 150f * d
        spVy[slot] = -(150f + rnd() * 230f) * d   // elles montent du doigt
        spAge[slot] = 0f
        spLife[slot] = 0.45f + rnd() * 0.40f
        spSize[slot] = (4.5f + rnd() * 5.5f) * d
        spRot[slot] = rnd() * 90f
        spSpin[slot] = (rnd() - 0.5f) * 240f
        spWhite[slot] = rnd() < 0.45f
    }

    /** Avance d'une image. */
    fun step(dt: Float) {
        time += dt
        var busy = false
        val toHold = 1f - exp(-10f * dt)
        val fade = exp(-6.5f * dt)
        for (i in 0 until count) {
            val isHeld = held[i] > 0
            var d = depth[i]
            var v = vel[i]
            if (isHeld || d != 0f || v != 0f) {
                // descente : ressort raide, presque sans rebond (réponse franche) ;
                // remontée : ressort souple qui dépasse le repos puis se pose
                val target = if (isHeld) 1f else 0f
                val k = if (isHeld) 2600f else 640f
                val c = if (isHeld) 2f * 0.62f * 50.99f else 2f * 0.33f * 25.3f
                var left = dt
                while (left > 0f) {
                    val h = if (left < 0.004f) left else 0.004f
                    v += (k * (target - d) - c * v) * h
                    d += v * h
                    left -= h
                }
                if (!isHeld && abs(d) < 0.003f && abs(v) < 0.03f) { d = 0f; v = 0f }
                depth[i] = d; vel[i] = v
                busy = true
            }
            val g = glow[i]
            if (isHeld) {
                glow[i] = g + (GLOW_HOLD - g) * toHold
                busy = true
            } else if (g > 0f) {
                val ng = g * fade
                glow[i] = if (ng < 0.012f) 0f else ng
                busy = true
            }
        }
        for (i in 0 until MAX_RIPPLES) {
            if (ripKey[i] < 0) continue
            ripAge[i] += dt
            if (ripAge[i] > RIPPLE_S + RIPPLE_ECHO_S) ripKey[i] = -1 else busy = true
        }
        val drag = exp(-2.4f * dt)
        for (i in 0 until MAX_SPARKS) {
            if (spKey[i] < 0) continue
            spAge[i] += dt
            if (spAge[i] >= spLife[i]) { spKey[i] = -1; continue }
            spVx[i] *= drag; spVy[i] *= drag
            spX[i] += spVx[i] * dt
            spY[i] += spVy[i] * dt
            spRot[i] += spSpin[i] * dt
            busy = true
        }
        if (!busy) alive = false
    }
}

/** Le clavier arc-en-ciel : [rows] rangées de [cols] touches, animées par [fx]. */
@Composable
internal fun RainbowKeyboard(fx: RainbowKeysFx, rows: Int, cols: Int, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val skin = remember { RainbowSkin() }
    fx.density = density
    // l'horloge ne tourne que s'il y a quelque chose à animer ; clavier au repos = aucun redessin
    LaunchedEffect(fx, fx.alive) {
        if (!fx.alive) return@LaunchedEffect
        var last = 0L
        val onFrame: (Long) -> Unit = { now ->
            val dt = if (last == 0L) 1f / 60f else ((now - last) / 1e9f).coerceIn(0.001f, 0.034f)
            last = now
            fx.step(dt)
            fx.tick++
        }
        while (fx.alive) withFrameNanos(onFrame)
    }
    Box(modifier) {
        // Clavier au repos : dessiné une fois dans une texture, puis simplement recollé à chaque image.
        Canvas(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            skin.ensure(size.width, size.height, cols, rows, density)
            with(skin) { drawResting() }
        }
        // Par-dessus : seulement les touches qui bougent ou brillent, et leurs effets.
        Canvas(Modifier.matchParentSize()) {
            fx.tick // lecture : redessine à chaque image animée
            skin.ensure(size.width, size.height, cols, rows, density)
            with(skin) { drawLive(fx) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Rendu
// ---------------------------------------------------------------------------------------------

private val hsvTmp = FloatArray(3)

/** Teinte plus profonde (plus sombre ET plus saturée : un noir mélangé donnerait une couleur boueuse). */
private fun deepen(c: Color, amount: Float): Color {
    android.graphics.Color.colorToHSV(c.toArgb(), hsvTmp)
    hsvTmp[1] = min(1f, hsvTmp[1] * (1f + amount * 0.55f))
    hsvTmp[2] = hsvTmp[2] * (1f - amount)
    return Color(android.graphics.Color.HSVToColor(hsvTmp))
}

private fun easeOut(x: Float): Float { val k = 1f - x.coerceIn(0f, 1f); return 1f - k * k * k }

/** Pinceaux d'une touche (coordonnées locales à la touche). */
private class KeyPaint(
    val skirt: Brush,      // tranche
    val bevel: Brush,      // chanfrein : clair en haut, sombre en bas
    val face: Brush,       // dessus
    val pool: Brush,       // lumière qui ressort au bas de la touche (matière translucide)
    val lit: Color,        // voile de la touche allumée
    val core: Brush,       // cœur lumineux sous le doigt
    val halo: Brush,       // lueur qui déborde sur les voisines
    val glowTint: ColorFilter,
    val spark: Color
)

private class RainbowSkin {
    val lay = RainbowLayout()
    private var w = 0f
    private var h = 0f
    private var density = 0f
    private var keys: Array<KeyPaint> = emptyArray()

    // géométrie d'une touche (toutes ont la même taille)
    private var lip = 0f
    private var capH = 0f
    private var sinkMax = 0f
    private var bv = 0f
    private var corner = CornerRadius.Zero
    private var capSize = Size.Zero
    private var faceTL = Offset.Zero
    private var faceSize = Size.Zero
    private var faceCorner = CornerRadius.Zero
    private val facePath = Path()
    private val sheenPath = Path()
    private val trayPath = Path()
    private val starPath = Path()
    private var streakTL = Offset.Zero
    private var streakSize = Size.Zero
    private var streakCorner = CornerRadius.Zero
    private var coreR = 0f
    private var haloR = 0f
    private var ringR = 1f
    private var rimStroke = Stroke(1f)

    private var sideShade: Brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    private var sheenBrush: Brush = sideShade
    private var streakBrush: Brush = sideShade
    private var rimBrush: Brush = sideShade
    private var ringBrush: Brush = sideShade
    private var sparkGlow: Brush = sideShade
    private var trayRim: Brush = sideShade
    private var trayBed: Brush = sideShade
    private var trayCorner = CornerRadius.Zero
    private var bedTL = Offset.Zero
    private var bedSize = Size.Zero
    private var bedCorner = CornerRadius.Zero

    private var shadow: ImageBitmap? = null
    private var shadowM = 0f
    private var shadowDrop = 0f
    private var glowTL = Offset.Zero
    private var glowSx = 1f
    private var glowSy = 1f
    private val blackTint = ColorFilter.tint(Color.Black)

    fun ensure(w: Float, h: Float, cols: Int, rows: Int, density: Float) {
        if (w == this.w && h == this.h && cols == lay.cols && rows == lay.rows && density == this.density && keys.size == cols * rows) return
        this.w = w; this.h = h; this.density = density
        lay.set(w, h, cols, rows, density)
        val dp = density
        val kw = lay.kw
        val kh = lay.kh

        lip = min(min(9f * dp, kh * 0.11f), kw * 0.30f)
        capH = kh - lip
        sinkMax = lip * 0.82f
        val radius = min(min(kw * 0.30f, capH * 0.30f), 20f * dp)
        corner = CornerRadius(radius, radius)
        capSize = Size(kw, capH)
        bv = (kw * 0.07f).coerceIn(2.5f * dp, 5.5f * dp)
        faceTL = Offset(bv, bv)
        faceSize = Size(kw - bv * 2f, capH - bv * 2f)
        val fr = max(radius - bv, 1.5f * dp)
        faceCorner = CornerRadius(fr, fr)
        facePath.reset()
        facePath.addRoundRect(RoundRect(Rect(faceTL, faceSize), faceCorner))

        // reflet : épouse le haut du dessus, descend plus bas côté lumière (gauche) et s'éteint en dégradé
        val gi = max(kw * 0.045f, 1.5f * dp)
        val gl = bv + gi
        val gr = kw - bv - gi
        val gt = bv + gi
        val gcr = max(fr - gi, 1f * dp)
        val gh1 = min(kw * 1.25f, capH * 0.46f)
        val gh2 = gh1 * 0.52f
        sheenPath.reset()
        sheenPath.moveTo(gl, gt + gcr)
        sheenPath.quadraticBezierTo(gl, gt, gl + gcr, gt)
        sheenPath.lineTo(gr - gcr, gt)
        sheenPath.quadraticBezierTo(gr, gt, gr, gt + gcr)
        sheenPath.lineTo(gr, gt + gh2)
        sheenPath.cubicTo(gr - (gr - gl) * 0.35f, gt + gh2 * 1.02f, gl + (gr - gl) * 0.30f, gt + gh1 * 0.72f, gl, gt + gh1)
        sheenPath.close()
        sheenBrush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.44f), 0.30f to Color.White.copy(alpha = 0.22f), 0.55f to Color.White.copy(alpha = 0.10f), 1f to Color.White.copy(alpha = 0f),
            startY = gt, endY = gt + gh1
        )
        // éclat net : un trait de lumière sur l'épaule gauche, vif en haut et qui s'efface en descendant
        val sw = (kw * 0.07f).coerceIn(2f * dp, 6.5f * dp)
        val sl = min(kw * 1.05f, capH * 0.30f)
        streakTL = Offset(gl + max(kw * 0.06f, 1.5f * dp), gt + gcr * 0.70f)
        streakSize = Size(sw, sl)
        streakCorner = CornerRadius(sw / 2f, sw / 2f)
        streakBrush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.86f), 0.35f to Color.White.copy(alpha = 0.50f), 1f to Color.White.copy(alpha = 0f),
            startY = streakTL.y, endY = streakTL.y + sl
        )

        // côtés : la lumière vient d'en haut à gauche → arête gauche éclairée, flanc droit dans l'ombre
        sideShade = Brush.horizontalGradient(
            0f to Color.White.copy(alpha = 0.20f), 0.10f to Color.White.copy(alpha = 0f),
            0.60f to Color.Black.copy(alpha = 0f), 1f to Color.Black.copy(alpha = 0.20f),
            startX = 0f, endX = kw
        )
        rimStroke = Stroke(1.3f * dp)
        rimBrush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.62f), 0.10f to Color.White.copy(alpha = 0.14f), 0.5f to Color.White.copy(alpha = 0f),
            0.9f to Color.Black.copy(alpha = 0f), 1f to Color.Black.copy(alpha = 0.16f),
            startY = bv, endY = capH - bv
        )

        coreR = max(kw * 1.15f, 54f * dp)
        haloR = max(kw * 2.1f, 96f * dp)
        ringR = kw
        ringBrush = Brush.radialGradient(
            0f to Color.White.copy(alpha = 0f), 0.78f to Color.White.copy(alpha = 0f),
            0.92f to Color.White, 1f to Color.White.copy(alpha = 0f),
            center = Offset.Zero, radius = ringR
        )
        sparkGlow = Brush.radialGradient(
            0f to Color.White.copy(alpha = 0.55f), 1f to Color.White.copy(alpha = 0f),
            center = Offset.Zero, radius = 1f * dp * 10f
        )
        starPath.reset()
        starPath.moveTo(0f, -1f); starPath.quadraticBezierTo(0.12f, -0.12f, 1f, 0f)
        starPath.quadraticBezierTo(0.12f, 0.12f, 0f, 1f); starPath.quadraticBezierTo(-0.12f, 0.12f, -1f, 0f)
        starPath.quadraticBezierTo(-0.12f, -0.12f, 0f, -1f); starPath.close()

        // écrin : un bord fin puis le fond, plus sombre en haut (paroi dans l'ombre)
        val tr = 20f * dp
        trayCorner = CornerRadius(tr, tr)
        trayPath.reset()
        trayPath.addRoundRect(RoundRect(Rect(0f, 0f, w, h), trayCorner))
        trayRim = Brush.verticalGradient(listOf(Color(0xFF1F1830), Color(0xFF5A4A7A)), startY = 0f, endY = h)
        val bi = 2f * dp
        bedTL = Offset(bi, bi)
        bedSize = Size(w - bi * 2f, h - bi * 2f)
        bedCorner = CornerRadius(tr - bi, tr - bi)
        trayBed = Brush.verticalGradient(
            0f to Color(0xFF211A36), (16f * dp / h).coerceAtMost(0.2f) to Color(0xFF32284E), 1f to Color(0xFF41345F),
            startY = 0f, endY = h
        )

        // ombre floue d'une touche : sert d'ombre portée (noire) et de lueur (teintée)
        val blur = 7f * dp
        val m = ceil(blur * 2.2f).toInt()
        shadowM = m.toFloat()
        shadowDrop = 5f * dp
        val bmp = Bitmap.createBitmap(ceil(kw).toInt() + m * 2, ceil(kh).toInt() + m * 2, Bitmap.Config.ALPHA_8)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        }
        android.graphics.Canvas(bmp).drawRoundRect(shadowM, shadowM, shadowM + kw, shadowM + kh, radius, radius, paint)
        shadow = bmp.asImageBitmap()
        glowTL = Offset(-bmp.width / 2f, -bmp.height / 2f)
        glowSx = (kw + 14f * dp) / kw
        glowSy = (kh + 14f * dp) / kh

        val total = cols * rows
        keys = Array(total) { i -> keyPaint(rainbowColor(i, total), rainbowNoteColor(i), kw, kh) }
    }

    /** [c] : teinte de la touche ; [note] : couleur vive de sa note, celle de sa lumière quelle que soit l'octave. */
    private fun keyPaint(c: Color, note: Color, kw: Float, kh: Float): KeyPaint {
        val v = lerp(c, note, 0.75f)
        val bevelIn = (bv * 1.4f / capH).coerceAtMost(0.2f)
        return KeyPaint(
            skirt = Brush.verticalGradient(
                0f to deepen(c, 0.30f), 0.82f to deepen(c, 0.50f), 1f to deepen(c, 0.40f),
                startY = kh - lip * 2.2f, endY = kh
            ),
            bevel = Brush.verticalGradient(
                0f to lerp(c, Color.White, 0.55f), bevelIn to lerp(c, Color.White, 0.20f),
                0.5f to c, 1f - bevelIn to deepen(c, 0.12f), 1f to deepen(c, 0.30f),
                startY = 0f, endY = capH
            ),
            face = Brush.verticalGradient(
                0f to lerp(c, Color.White, 0.13f), 0.14f to c, 0.60f to c,
                0.88f to deepen(c, 0.08f), 1f to deepen(c, 0.03f),
                startY = bv, endY = capH - bv
            ),
            pool = Brush.radialGradient(
                0f to lerp(c, Color.White, 0.48f).copy(alpha = 0.60f), 1f to lerp(c, Color.White, 0.30f).copy(alpha = 0f),
                center = Offset(kw * 0.56f, capH - bv - kw * 0.22f), radius = kw * 0.92f
            ),
            lit = lerp(v, Color.White, 0.36f),
            core = Brush.radialGradient(
                0f to lerp(v, Color.White, 0.92f).copy(alpha = 0.88f), 0.15f to lerp(v, Color.White, 0.66f).copy(alpha = 0.78f),
                0.50f to lerp(v, Color.White, 0.34f).copy(alpha = 0.40f), 1f to lerp(v, Color.White, 0.30f).copy(alpha = 0f),
                center = Offset.Zero, radius = coreR
            ),
            halo = Brush.radialGradient(
                0f to v.copy(alpha = 0.36f), 0.5f to v.copy(alpha = 0.13f), 1f to v.copy(alpha = 0f),
                center = Offset.Zero, radius = haloR
            ),
            glowTint = ColorFilter.tint(lerp(v, Color.White, 0.08f)),
            spark = lerp(v, Color.White, 0.55f)
        )
    }

    /** Tout le clavier au repos : écrin, ombres, touches. */
    fun DrawScope.drawResting() {
        val sprite = shadow ?: return
        val cols = lay.cols
        drawRoundRect(trayRim, size = size, cornerRadius = trayCorner)
        drawRoundRect(trayBed, bedTL, bedSize, bedCorner)
        // ombres portées : elles se rejoignent dans les interstices (occlusion entre les touches)
        clipPath(trayPath) {
            for (i in keys.indices) {
                drawImage(sprite, Offset(lay.left(i % cols) - shadowM, lay.top(i / cols) - shadowM + shadowDrop), alpha = SHADOW_ALPHA, colorFilter = blackTint)
            }
        }
        for (i in keys.indices) drawKey(null, i, lay.left(i % cols), lay.top(i / cols))
    }

    /** Les touches en mouvement ou allumées, redessinées par-dessus le clavier au repos. */
    fun DrawScope.drawLive(fx: RainbowKeysFx) {
        val sprite = shadow ?: return
        val cols = lay.cols
        val n = min(fx.count, keys.size)
        val kw = lay.kw
        val kh = lay.kh
        var lit = false
        // 1. sous chaque touche active, on repeint le fond de l'écrin (la touche au repos est dans la texture)
        for (i in 0 until n) {
            val g = fx.glow[i]
            if (g > 0.01f) lit = true
            if (g <= 0.01f && fx.depth[i] == 0f) continue
            val ox = lay.left(i % cols)
            val oy = lay.top(i / cols)
            clipRect(ox, oy, ox + kw, oy + kh) {
                drawRoundRect(trayRim, size = size, cornerRadius = trayCorner)
                drawRoundRect(trayBed, bedTL, bedSize, bedCorner)
                drawImage(sprite, Offset(ox - shadowM, oy - shadowM + shadowDrop), alpha = SHADOW_ALPHA, colorFilter = blackTint)
            }
        }
        // 2. lueur des touches allumées : elle coule dans l'écrin, tout autour de la touche
        if (lit) clipPath(trayPath) {
            for (i in 0 until n) {
                val g = fx.glow[i]
                if (g <= 0.01f) continue
                translate(lay.left(i % cols) + kw / 2f, lay.top(i / cols) + kh / 2f) {
                    scale(glowSx, glowSy, Offset.Zero) {
                        drawImage(sprite, glowTL, alpha = min(1f, g), colorFilter = keys[i].glowTint, blendMode = BlendMode.Plus)
                    }
                }
            }
        }
        // 3. touches
        for (i in 0 until n) {
            if (fx.glow[i] <= 0.01f && fx.depth[i] == 0f) continue
            drawKey(fx, i, lay.left(i % cols), lay.top(i / cols))
        }
        // 4. la lumière déborde sur les voisines, autour du doigt
        if (lit) clipPath(trayPath) {
            for (i in 0 until n) {
                val g = fx.glow[i]
                if (g <= 0.01f) continue
                translate(fx.touchX[i], fx.touchY[i]) {
                    drawCircle(keys[i].halo, haloR, Offset.Zero, alpha = min(1f, g) * 0.85f, blendMode = BlendMode.Plus)
                }
            }
        }
        // 5. étincelles
        for (s in 0 until MAX_SPARKS) {
            val key = fx.spKey[s]
            if (key < 0 || key >= n) continue
            val t = fx.spAge[s] / fx.spLife[s]
            val a = if (t < 0.12f) t / 0.12f else 1f - (t - 0.12f) / 0.88f
            val sz = fx.spSize[s] * (0.55f + 0.45f * sin(t * 3.1416f))
            translate(fx.spX[s], fx.spY[s]) {
                drawCircle(sparkGlow, 10f * density, Offset.Zero, alpha = a * 0.7f)
                rotate(fx.spRot[s], Offset.Zero) {
                    scale(sz, sz, Offset.Zero) {
                        drawPath(starPath, if (fx.spWhite[s]) Color.White else keys[key].spark, alpha = a)
                    }
                }
            }
        }
    }

    /** Une touche ; [fx] nul = au repos. */
    private fun DrawScope.drawKey(fx: RainbowKeysFx?, i: Int, ox: Float, oy: Float) {
        val k = keys[i]
        val kw = lay.kw
        val d = if (fx != null) fx.depth[i] else 0f
        val g = if (fx != null) fx.glow[i] else 0f
        val sink = sinkMax * d
        translate(ox, oy) {
            // tranche : reste en place, le dessus s'y enfonce
            drawRoundRect(k.skirt, Offset(0f, lip), capSize, corner)
            translate(0f, sink) {
                // la matière s'écrase un peu sous le doigt, et s'étire au rebond
                scale(1f + 0.030f * d, 1f - 0.009f * d, Offset(kw / 2f, capH / 2f)) {
                    drawRoundRect(k.bevel, Offset.Zero, capSize, corner)
                    drawRoundRect(sideShade, Offset.Zero, capSize, corner)
                    drawRoundRect(k.face, faceTL, faceSize, faceCorner)
                    drawRoundRect(k.pool, faceTL, faceSize, faceCorner)
                    drawPath(sheenPath, sheenBrush)
                    drawRoundRect(streakBrush, streakTL, streakSize, streakCorner)
                    drawRoundRect(rimBrush, faceTL, faceSize, faceCorner, style = rimStroke)
                    if (fx != null && g > 0.01f) {
                        val a = min(1f, g)
                        // allumée de l'intérieur : la couleur vive de la note — pas un voile blanc
                        drawRoundRect(k.lit, faceTL, faceSize, faceCorner, alpha = a * 0.40f)
                        clipPath(facePath) {
                            val lx = (fx.touchX[i] - ox).coerceIn(0f, kw)
                            val ly = (fx.touchY[i] - oy - sink).coerceIn(0f, capH)
                            translate(lx, ly) {
                                val pulse = 1f + 0.05f * sin(fx.time * 7f)
                                scale(pulse * (0.85f + 0.15f * a), Offset.Zero) {
                                    drawCircle(k.core, coreR, Offset.Zero, alpha = min(1f, g * 0.95f))
                                }
                            }
                            for (r in 0 until MAX_RIPPLES) {
                                if (fx.ripKey[r] != i) continue
                                drawRipple(fx.ripX[r] - ox, fx.ripY[r] - oy - sink, fx.ripAge[r], 0.85f)
                                drawRipple(fx.ripX[r] - ox, fx.ripY[r] - oy - sink, fx.ripAge[r] - RIPPLE_ECHO_S, 0.45f)
                            }
                        }
                    }
                }
            }
        }
    }

    /** Onde qui part du doigt et court le long de la touche. */
    private fun DrawScope.drawRipple(x: Float, y: Float, age: Float, strength: Float) {
        if (age <= 0f || age >= RIPPLE_S) return
        val t = age / RIPPLE_S
        val s = 0.30f + easeOut(t) * 2.6f
        val fade = 1f - t
        translate(x, y) {
            scale(s, Offset.Zero) {
                drawCircle(ringBrush, ringR, Offset.Zero, alpha = strength * fade * sqrt(fade))
            }
        }
    }
}
