package com.goodbrainrot.app.ui.shmup

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Effets de Crimson Sky : boulettes (pixel art) et explosions (dégradés lumineux).
 *
 * Tout est « cuit » une seule fois dans de petites images, puis dessiné par simples copies
 * d'image. Rien n'est recalculé pendant le jeu : des centaines de boulettes restent fluides.
 */
internal object ShmupFx {
    private const val FX = 128          // côté des images d'explosion
    private const val PX = 24           // côté d'un sprite de boulette, en « gros pixels »
    private const val PX_OUT = 10.6f    // rayon du contour dans le sprite

    /** Sprites de boulettes déjà dessinés, par (couleur, forme, image d'animation). */
    private val pixelSprites = android.util.LongSparseArray<ImageBitmap>()

    private fun radial(side: Int, radius: Float, colors: IntArray, stops: FloatArray): ImageBitmap {
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = side / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = RadialGradient(c, c, radius, colors, stops, Shader.TileMode.CLAMP)
        android.graphics.Canvas(bmp).drawCircle(c, c, radius, paint)
        return bmp.asImageBitmap()
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val r = ((a shr 16 and 255) + ((b shr 16 and 255) - (a shr 16 and 255)) * t).toInt()
        val g = ((a shr 8 and 255) + ((b shr 8 and 255) - (a shr 8 and 255)) * t).toInt()
        val bl = ((a and 255) + ((b and 255) - (a and 255)) * t).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    /**
     * Boulette en PIXEL ART, dessinée point par point sur une grille de [PX]×[PX] sans aucun lissage :
     * contour presque noir, anneau sombre, corps saturé, couronne claire, cœur blanc. Cinq teintes par
     * couleur, comme une palette de borne d'arcade. [shape] = 0 : orbe (avec un halo tramé d'un pixel) ;
     * 1..16 : aiguille en amande pointant dans l'une des 16 directions. [frame] 0/1 : le cœur palpite.
     */
    private fun pixelSprite(color: Color, shape: Int, frame: Int): ImageBitmap {
        val rgb = color.toArgb() and 0x00FFFFFF
        val key = (rgb.toLong() shl 8) or (shape.toLong() shl 1) or frame.toLong()
        pixelSprites.get(key)?.let { return it }
        val ink = 0xFF0A0618.toInt()
        val base = rgb or (0xFF shl 24)
        val cOut = mix(base, ink, 0.78f)
        val cDark = mix(base, ink, 0.38f)
        val cLite = mix(base, 0xFFFFFFFF.toInt(), 0.55f)
        val cCore = 0xFFFFFFFF.toInt()
        val px = IntArray(PX * PX)
        val c = (PX - 1) / 2f
        if (shape == 0) {
            val core = if (frame == 0) 4.3f else 5.3f
            val lite = if (frame == 0) 6.3f else 6.9f
            for (y in 0 until PX) for (x in 0 until PX) {
                val d = hypot(x - c, y - c)
                px[y * PX + x] = when {
                    d <= core -> cCore
                    d <= lite -> cLite
                    d <= 8.4f -> base
                    d <= 9.5f -> cDark
                    d <= PX_OUT -> cOut
                    d <= 11.7f && (x + y + frame) % 2 == 0 -> rgb or (110 shl 24)   // halo tramé
                    else -> 0
                }
            }
        } else {
            val ang = (shape - 1) * (PI.toFloat() / 8f)
            val ca = cos(ang)
            val sa = sin(ang)
            val len = 10.6f
            val wid = 5.2f
            for (y in 0 until PX) for (x in 0 until PX) {
                val dx = x - c
                val dy = y - c
                val u = dx * ca + dy * sa        // le long de la course
                val v = -dx * sa + dy * ca
                px[y * PX + x] = when {
                    almond(u, v, len - 5.6f, wid - 3.6f + frame * 0.5f, 1.2f) -> cCore
                    almond(u, v, len - 3.6f, wid - 2.5f, 0.8f) -> cLite
                    almond(u, v, len - 2.0f, wid - 1.3f, 0.3f) -> base
                    almond(u, v, len - 1.0f, wid - 0.4f, 0f) -> cDark
                    almond(u, v, len, wid + 0.7f, 0f) -> cOut
                    else -> 0
                }
            }
        }
        val img = Bitmap.createBitmap(px, PX, PX, Bitmap.Config.ARGB_8888).asImageBitmap()
        pixelSprites.put(key, img)
        return img
    }

    /** Amande de demi-longueur [l] et demi-largeur [w], décalée de [shift] vers l'avant. */
    private fun almond(u: Float, v: Float, l: Float, w: Float, shift: Float): Boolean {
        val t = (u - shift) / l
        if (t <= -1f || t >= 1f) return false
        return abs(v) <= w * (1f - t * t).pow(0.75f)
    }

    /** Copie le sprite en gros pixels nets : chaque point du sprite fait [cell] pixels d'écran, un nombre entier. */
    private fun DrawScope.drawPixelSprite(img: ImageBitmap, x: Float, y: Float, cell: Int) {
        val side = PX * cell
        drawImage(
            image = img,
            srcOffset = IntOffset.Zero, srcSize = IntSize(PX, PX),
            dstOffset = IntOffset((x - side / 2f).roundToInt(), (y - side / 2f).roundToInt()),
            dstSize = IntSize(side, side),
            filterQuality = FilterQuality.None
        )
    }

    private fun cellFor(r: Float): Int = (r * 1.22f / PX_OUT).roundToInt().coerceAtLeast(2)

    // Corps de la flamme, en mélange NORMAL : il garde ses orangés même sur un décor clair
    // (en additif, tout virait au blanc-jaune sur l'herbe).
    private val fire: ImageBitmap by lazy {
        radial(
            FX, FX / 2f,
            intArrayOf(0xFFFFE890.toInt(), 0xFFFFB42E.toInt(), 0xE6FF6A18.toInt(), 0x9CC8280C.toInt(), 0x326A1208, 0x006A1208),
            floatArrayOf(0f, 0.16f, 0.42f, 0.68f, 0.88f, 1f)
        )
    }
    // Cœur incandescent, en additif, petit : c'est lui qui « éclaire »
    private val core: ImageBitmap by lazy {
        radial(FX, FX / 2f, intArrayOf(0xC8FFFFFF.toInt(), 0x46FFE08A, 0x00FFE08A), floatArrayOf(0f, 0.40f, 1f))
    }
    private val smoke: ImageBitmap by lazy {
        radial(FX, FX / 2f, intArrayOf(0x96302428.toInt(), 0x5A302428, 0x1E302428, 0x00302428), floatArrayOf(0f, 0.40f, 0.74f, 1f))
    }
    private val flash: ImageBitmap by lazy {
        radial(FX, FX / 2f, intArrayOf(0xF0FFFFFF.toInt(), 0x78FFF4D0, 0x00FFF0C0), floatArrayOf(0f, 0.35f, 1f))
    }
    private val ring: ImageBitmap by lazy {
        radial(
            FX, FX / 2f,
            intArrayOf(0x00FFD27A, 0x00FFD27A, 0x46FFD27A, 0xD2FFFFFF.toInt(), 0x32FFB060, 0x00FFB060),
            floatArrayOf(0f, 0.78f, 0.88f, 0.92f, 0.96f, 1f)
        )
    }

    private fun DrawScope.stamp(img: ImageBitmap, x: Float, y: Float, halfW: Float, halfH: Float, alpha: Float, additive: Boolean) {
        if (alpha <= 0.004f || halfW < 0.5f || halfH < 0.5f) return
        drawImage(
            image = img,
            srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
            dstOffset = IntOffset((x - halfW).toInt(), (y - halfH).toInt()),
            dstSize = IntSize((halfW * 2f).toInt().coerceAtLeast(1), (halfH * 2f).toInt().coerceAtLeast(1)),
            alpha = alpha.coerceIn(0f, 1f),
            blendMode = if (additive) BlendMode.Plus else BlendMode.SrcOver,
            filterQuality = FilterQuality.Low
        )
    }

    /** Tir du joueur : petite orbe en pixel art. */
    fun DrawScope.drawOrbShot(x: Float, y: Float, r: Float, color: Color, t: Float) {
        drawPixelSprite(pixelSprite(color, 0, (t * 14f).toInt() and 1), x, y, cellFor(r))
    }

    /**
     * Boulette ennemie de rayon de collision [r], en pixel art : orbe dont le cœur palpite ; une boulette
     * rapide devient une aiguille pointée dans le sens de sa course ([vx], [vy] en px/s, [screenH] =
     * hauteur de l'écran).
     */
    fun DrawScope.drawOrbBullet(x: Float, y: Float, r: Float, color: Color, vx: Float, vy: Float, t: Float, screenH: Float) {
        val frame = (t * 14f).toInt() and 1
        val speed = hypot(vx, vy) / screenH.coerceAtLeast(1f)             // en écrans par seconde
        val shape = if (speed <= 0.30f) 0 else {
            val step = (atan2(vy, vx) / (PI.toFloat() / 8f)).roundToInt()
            1 + ((step % 16) + 16) % 16
        }
        drawPixelSprite(pixelSprite(color, shape, frame), x, y, cellFor(if (shape == 0) r else r * 1.25f))
    }

    /**
     * Explosion en couches : éclair blanc, bouffées de feu qui gonflent puis virent à la fumée, onde de
     * choc, étincelles en traits. [size] = rayon de base. [delay] retarde le départ (explosions en chaîne).
     */
    class Boom(
        val x: Float, val y: Float, val size: Float, val dur: Float, delay: Float = 0f,
        puffs: Int = 7, sparks: Int = 9,
        heart: Float = 1f,     // taille de la bouffée centrale (plus petite sur les très grosses explosions,
        spread: Float = 0.5f   // dont les bouffées s'étalent davantage : un nuage de feu, pas un disque)
    ) {
        var age = -delay
        val pAng = FloatArray(puffs) { Random.nextFloat() * 6.2832f }
        val pDist = FloatArray(puffs) { if (it == 0) 0f else 0.18f + Random.nextFloat() * spread }
        val pDelay = FloatArray(puffs) { if (it == 0) 0f else Random.nextFloat() * 0.28f }
        val pScale = FloatArray(puffs) { if (it == 0) heart else 0.45f + Random.nextFloat() * 0.45f * heart }
        val sAng = FloatArray(sparks) { Random.nextFloat() * 6.2832f }
        val sLen = FloatArray(sparks) { 0.6f + Random.nextFloat() * 0.8f }
    }

    fun DrawScope.drawBoom(b: Boom) {
        if (b.age < 0f) return
        val p = (b.age / b.dur).coerceIn(0f, 1f)
        val n = b.pAng.size
        // 1) fumée (dessous, mélange normal)
        for (i in 0 until n) {
            val q = ((p - b.pDelay[i]) / (1f - b.pDelay[i])).coerceIn(0f, 1f)
            if (q <= 0.22f) continue
            val e = 1f - (1f - q) * (1f - q) * (1f - q)
            val d = b.pDist[i] * b.size * e
            val rad = b.size * b.pScale[i] * (0.34f + 0.80f * e) * 1.18f
            stamp(smoke, b.x + cos(b.pAng[i]) * d, b.y + sin(b.pAng[i]) * d - b.size * 0.22f * q, rad, rad,
                sin(PI.toFloat() * q) * 0.62f, additive = false)
        }
        // 2) flammes : chaque bouffée gonfle vite puis s'éteint ; un petit cœur additif l'illumine
        for (i in 0 until n) {
            val q = ((p - b.pDelay[i]) / (1f - b.pDelay[i])).coerceIn(0f, 1f)
            if (q <= 0f || q >= 1f) continue
            val e = 1f - (1f - q) * (1f - q) * (1f - q)
            val d = b.pDist[i] * b.size * e
            val rad = b.size * b.pScale[i] * (0.34f + 0.80f * e)
            val px = b.x + cos(b.pAng[i]) * d
            val py = b.y + sin(b.pAng[i]) * d
            stamp(fire, px, py, rad, rad, (1f - q) * (0.45f + 0.55f * (1f - q)), additive = false)
            stamp(core, px, py, rad * 0.45f, rad * 0.45f, (1f - q) * (1f - q) * 0.75f, additive = true)
        }
        // 3) éclair initial, bref et contenu
        if (p < 0.16f) {
            val k = p / 0.16f
            val rad = b.size * (0.55f + 0.85f * k)
            stamp(flash, b.x, b.y, rad, rad, (1f - k) * 0.85f, additive = true)
        }
        // 4) onde de choc
        val e = 1f - (1f - p) * (1f - p)
        val rr = b.size * (0.45f + 1.85f * e)
        stamp(ring, b.x, b.y, rr, rr, (1f - p) * (1f - p) * 0.8f, additive = true)
        // 5) étincelles : traits brillants qui fusent et raccourcissent
        val sa = (1f - p) * (1f - p)
        if (sa > 0.02f) {
            val col = lerp(Color.White, Color(0xFFFF9A3D), p.coerceIn(0f, 1f)).copy(alpha = sa)
            val w = (b.size * 0.04f).coerceIn(1.5f, 5.5f)
            for (j in b.sAng.indices) {
                val head = b.size * (0.35f + 2.0f * e) * b.sLen[j]
                val tail = (head - b.size * 0.55f * (1f - p)).coerceAtLeast(0f)
                val cx = cos(b.sAng[j]); val sy = sin(b.sAng[j])
                drawLine(col, Offset(b.x + cx * tail, b.y + sy * tail), Offset(b.x + cx * head, b.y + sy * head),
                    strokeWidth = w, cap = StrokeCap.Round, blendMode = BlendMode.Plus)
            }
        }
    }

    /** Anneau d'onde de choc coloré, lumineux (trait vif + lueur large), sans disque plein. */
    fun DrawScope.drawShockRing(x: Float, y: Float, radius: Float, width: Float, color: Color, alpha: Float) {
        if (alpha <= 0.01f) return
        val c = Offset(x, y)
        drawCircle(color.copy(alpha = alpha * 0.28f), radius, c, style = Stroke(width * 3.2f), blendMode = BlendMode.Plus)
        drawCircle(lerp(color, Color.White, 0.45f).copy(alpha = alpha * 0.9f), radius, c, style = Stroke(width), blendMode = BlendMode.Plus)
    }

    /** Braise : point lumineux à halo pour les couleurs vives, simple éclat mat pour les débris sombres. */
    fun DrawScope.drawEmber(x: Float, y: Float, size: Float, color: Color, life: Float, u: Float) {
        val c = Offset(x, y)
        val bright = color.red * 0.3f + color.green * 0.59f + color.blue * 0.11f
        when {
            bright <= 0.32f || color.alpha <= 0.6f -> drawCircle(color.copy(alpha = color.alpha * life), size * 0.6f, c)
            // grosse particule de feu : une flamme en mélange normal (des dizaines superposées en additif
            // blanchissaient tout l'écran pendant la chute d'un boss)
            // (taille bornée : certaines gerbes annoncent des particules de la moitié de l'écran)
            size > u * 1.8f -> (size.coerceAtMost(u * 7f) * 0.8f).let { stamp(fire, x, y, it, it, life * 0.8f, additive = false) }
            else -> {
                drawCircle(color.copy(alpha = life * 0.22f), size * 1.3f, c, blendMode = BlendMode.Plus)
                drawCircle(lerp(color, Color.White, 0.35f).copy(alpha = life), size * 0.5f, c)
            }
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Ambiance des écrans de fin. Tout est une fonction PÉRIODIQUE du temps [t] (en secondes) : rien ne
    // s'accumule, rien ne reste figé, et l'effet reprend exactement là où il en était après une pause.
    // ------------------------------------------------------------------------------------------------

    private fun frac(x: Float): Float = x - kotlin.math.floor(x)

    /** Nombre pseudo-aléatoire stable dans [0, 1[ pour une graine donnée. */
    private fun hash(seed: Float): Float = frac(sin(seed * 12.9898f) * 43758.547f)

    /**
     * Foyer d'incendie posé sur une illustration : la lueur du feu palpite, la fumée monte vers la gauche en
     * gonflant puis se dissipe, quelques braises s'envolent. ([fx], [fy]) = le foyer à l'écran, [u] = unité
     * (1/100 de la largeur de l'image affichée).
     */
    fun DrawScope.drawWreckFire(t: Float, fx: Float, fy: Float, u: Float) {
        // fumée (dessous, mélange normal)
        for (i in 0 until 6) {
            val q = frac(t / 5.4f + i / 6f)
            val e = 1f - (1f - q) * (1f - q)
            val x = fx - u * (3f + 24f * e) + sin(i * 2.4f + t * 0.7f) * u * 1.6f
            val y = fy - u * (4f + 30f * e)
            val rad = u * (4.5f + 12f * e)
            stamp(smoke, x, y, rad, rad, sin(PI.toFloat() * q) * 0.50f, additive = false)
        }
        // lueur du feu : deux fréquences mêlées, pour un vacillement sans régularité visible
        val pulse = 0.62f + 0.22f * sin(t * 9.1f) + 0.16f * sin(t * 14.7f + 1.3f)
        stamp(core, fx, fy, u * (10f + 3f * pulse), u * (10f + 3f * pulse), 0.50f * pulse, additive = true)
        stamp(fire, fx + u * 0.4f * sin(t * 6.3f), fy - u * 1.2f, u * (3.4f + 1.2f * pulse), u * (4.8f + 2.2f * pulse),
            0.42f + 0.30f * pulse, additive = false)
        // braises : elles montent en zigzaguant et s'éteignent
        for (i in 0 until 9) {
            val a = hash(i * 1.37f + 2f)
            val b = hash(i * 3.11f + 7f)
            val q = frac(t / (2.4f + 1.8f * a) + b)
            val x = fx + u * (b - 0.5f) * 5f - u * (16f * q + 2.2f * sin(q * 7f + i))
            val y = fy - u * (4f + 30f * q)
            val life = (1f - q) * (q * 9f).coerceAtMost(1f)
            val c = Offset(x, y)
            val halo = u * 1.7f
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8A2E).copy(alpha = life * 0.60f), Color.Transparent), c, halo),
                halo, c, blendMode = BlendMode.Plus)
            drawCircle(Color(0xFFFFE9B0).copy(alpha = life), u * (0.24f + 0.14f * a), c)
        }
    }

    /** Pluie fine, légèrement en biais, sur tout l'écran : chaque trait retombe sans fin, à sa propre vitesse. */
    fun DrawScope.drawRain(t: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        val w = size.width
        val h = size.height
        val stroke = 1.1f * density
        for (i in 0 until 44) {
            val a = hash(i * 1.71f + 1f)
            val b = hash(i * 4.07f + 5f)
            val turn = t * (0.80f + 0.65f * a) + b * 9f       // nombre de traversées de l'écran
            val q = frac(turn)
            val len = h * (0.030f + 0.045f * b)
            val y = -len + q * (h + len)
            // chaque traversée retombe à un autre endroit
            val x = hash(i * 7.3f + kotlin.math.floor(turn) * 3.9f) * w * 1.15f - 0.10f * y
            drawLine(
                Color(0xFFD6E4FF).copy(alpha = alpha * (0.08f + 0.16f * b)),
                Offset(x, y), Offset(x - len * 0.10f, y + len), strokeWidth = stroke, cap = StrokeCap.Round
            )
        }
    }

    /** Poussières en suspension dans la lumière : points pâles qui montent lentement et s'effacent. */
    fun DrawScope.drawMotes(t: Float, color: Color) {
        val w = size.width
        val h = size.height
        for (i in 0 until 16) {
            val a = hash(i * 1.37f + 3f)
            val b = hash(i * 2.91f + 4f)
            val c = hash(i * 5.13f + 9f)
            val q = frac(t / (9f + 8f * b) + a)
            val p = Offset(w * (c + 0.03f * sin(t * 0.5f + i)), h * (1.04f - 1.08f * q))
            val r = (1.0f + 1.8f * b) * density
            val life = sin(PI.toFloat() * q) * (0.20f + 0.30f * a)
            // (dégradé jusqu'à la transparence : un point de lumière flou, sans bord)
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = life), Color.Transparent), p, r * 2.6f), r * 2.6f, p,
                blendMode = BlendMode.Plus)
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Écrans de résultat (récap de stage, tableau des scores, fin du jeu). Même règle : tout est une
    // fonction périodique de [t], dessinée sans rien créer à chaque image (motifs et tracés gardés ici).
    // ------------------------------------------------------------------------------------------------

    private val FW_COLORS = arrayOf(
        Color(0xFFFFE94A), Color(0xFFFF5DA2), Color(0xFF6CE8FF), Color(0xFFFF8A3D), Color(0xFF6BFF8F), Color(0xFFFFFFFF)
    )
    private val CONFETTI = arrayOf(
        Color(0xFFFFD43A), Color(0xFFFF5A7A), Color(0xFF6CE8FF), Color(0xFFFFFFFF), Color(0xFFFF9A1A), Color(0xFFB46BFF)
    )

    /** Lueur ronde et douce (additive). [warm] : cœur de flamme orangé plutôt que blanc. */
    fun DrawScope.drawGlow(x: Float, y: Float, r: Float, alpha: Float, warm: Boolean = false) {
        if (warm) stamp(fire, x, y, r, r, alpha, additive = false) else stamp(core, x, y, r, r, alpha, additive = true)
    }

    private var scanBrush: androidx.compose.ui.graphics.ShaderBrush? = null
    private var scanStep = 0

    /**
     * Balayage d'écran cathodique : une ligne sombre toutes les trois lignes (motif cuit une fois puis répété
     * en tuile), et une bande pâle qui descend lentement.
     */
    fun DrawScope.drawScanlines(t: Float, alpha: Float) {
        if (alpha <= 0.004f) return
        val step = (3f * density).roundToInt().coerceAtLeast(3)
        if (scanBrush == null || scanStep != step) {
            val bmp = Bitmap.createBitmap(1, step, Bitmap.Config.ARGB_8888)
            for (y in 0 until step) bmp.setPixel(0, y, if (y < (step + 1) / 3) 0xFF000000.toInt() else 0)
            scanBrush = androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(
                bmp.asImageBitmap(), androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated))
            scanStep = step
        }
        drawRect(scanBrush!!, alpha = alpha.coerceIn(0f, 1f))
        val y = frac(t / 7f) * size.height * 1.4f - size.height * 0.2f
        stamp(core, size.width / 2f, y, size.width, size.height * 0.07f, alpha * 0.22f, additive = true)
    }

    /**
     * Feux d'artifice sans fin entre les hauteurs [top] et [bottom] : chaque fusée monte, éclate en deux
     * couronnes qui retombent en s'éteignant, puis repart ailleurs avec une autre couleur. [pixel] > 0 :
     * étincelles carrées calées sur une grille (décors en pixel art) ; sinon traits lumineux.
     */
    fun DrawScope.drawFireworks(t: Float, count: Int, top: Float, bottom: Float, gain: Float, pixel: Float = 0f) {
        if (gain <= 0.01f) return
        val w = size.width
        val unit = size.minDimension
        for (i in 0 until count) {
            val period = 2.3f + 1.5f * hash(i * 3.7f + 1f)
            val turn = t / period + hash(i * 9.1f + 2f)
            val k = kotlin.math.floor(turn)
            val q = turn - k
            val cx = w * (0.10f + 0.80f * hash(i * 5.3f + k * 7.7f))
            val cy = top + (bottom - top) * hash(i * 2.9f + k * 4.3f)
            val col = FW_COLORS[(hash(i * 1.3f + k * 2.1f) * FW_COLORS.size).toInt().coerceIn(0, FW_COLORS.size - 1)]
            val rad = unit * (0.13f + 0.11f * hash(i + k * 1.7f))
            if (q < 0.15f) {
                // la fusée monte : un trait qui raccourcit
                val p = q / 0.15f
                val y = cy + rad * 2.4f * (1f - p) * (1f - p)
                if (pixel > 0f) {
                    for (s in 0..3) drawRect(col.copy(alpha = gain * (1f - s * 0.24f)),
                        Offset(kotlin.math.floor(cx / pixel) * pixel, kotlin.math.floor((y + s * pixel * 1.4f) / pixel) * pixel), androidx.compose.ui.geometry.Size(pixel, pixel))
                } else drawLine(col.copy(alpha = gain * 0.9f), Offset(cx, y), Offset(cx, y + rad * 0.45f * (1f - p) + 2f),
                    strokeWidth = 1.6f * density, cap = StrokeCap.Round, blendMode = BlendMode.Plus)
                continue
            }
            val p = (q - 0.15f) / 0.85f
            val e = 1f - (1f - p) * (1f - p) * (1f - p)
            val fade = (1f - p) * (1f - p)
            val drop = rad * 0.42f * p * p
            stamp(core, cx, cy, rad * (0.5f + 0.9f * e), rad * (0.5f + 0.9f * e), fade * 0.55f * gain, additive = true)
            if (p < 0.12f) stamp(flash, cx, cy, rad * 0.7f, rad * 0.7f, (1f - p / 0.12f) * 0.9f * gain, additive = true)
            val rot = hash(i * 0.7f + k) * 6.2832f
            val n = 16
            for (j in 0 until n) {
                val a = rot + j * 6.2832f / n
                val ca = cos(a)
                val sa = sin(a)
                // scintillement : chaque étincelle clignote à son rythme en fin de course
                val tw = if (p > 0.45f) 0.55f + 0.45f * sin(t * 23f + j * 1.9f + i) else 1f
                for (ringI in 0..1) {
                    val rr = rad * e * (if (ringI == 0) 1f else 0.56f)
                    val x = cx + ca * rr
                    val y = cy + sa * rr + drop
                    val c = (if (ringI == 0) col else lerp(col, Color.White, 0.6f)).copy(alpha = (fade * tw * gain).coerceIn(0f, 1f))
                    if (pixel > 0f) {
                        val sz = if (ringI == 0 && p < 0.5f) pixel * 2f else pixel
                        drawRect(c, Offset(kotlin.math.floor(x / pixel) * pixel, kotlin.math.floor(y / pixel) * pixel), androidx.compose.ui.geometry.Size(sz, sz))
                    } else {
                        val tail = rad * 0.20f * (1f - p)
                        drawLine(c, Offset(x - ca * tail, y - sa * tail), Offset(x, y), strokeWidth = (if (ringI == 0) 3.2f else 2.2f) * density,
                            cap = StrokeCap.Round, blendMode = BlendMode.Plus)
                    }
                }
            }
        }
    }

    private val rayPath = androidx.compose.ui.graphics.Path()
    private var rayBrush: Brush? = null
    private var rayKey = 0L

    /**
     * Rayons de soleil qui tournent lentement autour de ([cx], [cy]) et s'éteignent vers [radius] : des
     * coins de lumière additive, un sur deux plus pâle.
     */
    fun DrawScope.drawSunRays(t: Float, cx: Float, cy: Float, radius: Float, color: Color, alpha: Float, count: Int = 12, speed: Float = 4f) {
        if (alpha <= 0.01f || radius <= 1f) return
        val key = (cx.toInt().toLong() shl 42) xor (cy.toInt().toLong() shl 21) xor radius.toInt().toLong() xor (color.toArgb().toLong() shl 8)
        if (rayBrush == null || rayKey != key) {
            rayBrush = Brush.radialGradient(0f to color, 0.35f to color.copy(alpha = 0.55f), 1f to Color.Transparent, center = Offset(cx, cy), radius = radius)
            rayKey = key
        }
        val c = Offset(cx, cy)
        val half = PI.toFloat() / count * 0.46f
        rotate(t * speed, pivot = c) {
            for (i in 0 until count) {
                val a = i * 6.2832f / count
                rayPath.rewind()
                rayPath.moveTo(cx, cy)
                rayPath.lineTo(cx + cos(a - half) * radius, cy + sin(a - half) * radius)
                rayPath.lineTo(cx + cos(a + half) * radius, cy + sin(a + half) * radius)
                rayPath.close()
                drawPath(rayPath, rayBrush!!, alpha = (alpha * (if (i % 2 == 0) 1f else 0.55f)).coerceIn(0f, 1f), blendMode = BlendMode.Plus)
            }
        }
    }

    /** Pluie de confettis : chacun tombe en se dandinant et en tournant sur lui-même, sans fin. */
    fun DrawScope.drawConfetti(t: Float, alpha: Float, count: Int = 46) {
        if (alpha <= 0.01f) return
        val w = size.width
        val h = size.height
        val unit = 3.2f * density
        for (i in 0 until count) {
            val a = hash(i * 1.91f + 3f)
            val b = hash(i * 4.33f + 8f)
            val c = hash(i * 6.17f + 5f)
            val q = frac(t / (3.4f + 3.2f * a) + b)
            val x = w * (c * 1.1f - 0.05f) + sin(t * (1.1f + a) + i) * w * 0.035f
            val y = -h * 0.06f + q * h * 1.12f
            val flip = cos(t * (4f + 5f * b) + i * 1.3f)
            val col = CONFETTI[i % CONFETTI.size]
            val sw = unit * (1.2f + 1.3f * a)
            val sh = unit * (0.7f + 0.8f * b) * abs(flip).coerceAtLeast(0.12f)
            rotate(t * (60f + 90f * c) + i * 40f, pivot = Offset(x, y)) {
                drawRect((if (flip < 0f) lerp(col, Color.Black, 0.28f) else col).copy(alpha = alpha.coerceIn(0f, 1f)),
                    Offset(x - sw / 2f, y - sh / 2f), androidx.compose.ui.geometry.Size(sw, sh))
            }
        }
    }

    /** Braises dorées qui montent sur tout l'écran (fond du tableau des scores). */
    fun DrawScope.drawRisingSparks(t: Float, color: Color, alpha: Float, count: Int = 26) {
        if (alpha <= 0.01f) return
        val w = size.width
        val h = size.height
        for (i in 0 until count) {
            val a = hash(i * 1.37f + 11f)
            val b = hash(i * 2.91f + 13f)
            val c = hash(i * 5.13f + 17f)
            val q = frac(t / (4.5f + 5f * b) + a)
            val x = w * c + sin(t * 0.9f + i * 2.1f) * w * 0.03f
            val y = h * (1.05f - 1.15f * q)
            val life = sin(PI.toFloat() * q) * (0.35f + 0.65f * a) * alpha
            val r = (1.1f + 1.7f * b) * density
            stamp(core, x, y, r * 3.2f, r * 3.2f, life * 0.55f, additive = true)
            drawCircle(color.copy(alpha = life.coerceIn(0f, 1f)), r * 0.7f, Offset(x, y))
        }
    }

    /**
     * Onde de choc d'un tampon qui vient de frapper : [k] va de 1 (impact) à 0. Anneau qui s'élargit,
     * éclair, et éclats en étoile autour de ([x], [y]).
     */
    fun DrawScope.drawStampBurst(x: Float, y: Float, r: Float, color: Color, k: Float) {
        if (k <= 0.004f) return
        val p = 1f - k
        val e = 1f - (1f - p) * (1f - p)
        stamp(flash, x, y, r * (0.9f + 1.4f * e), r * (0.9f + 1.4f * e), k * k * 0.9f, additive = true)
        drawShockRing(x, y, r * (0.8f + 1.9f * e), r * 0.07f * k + 1f, color, k)
        for (j in 0 until 12) {
            val a = j * 6.2832f / 12f + 0.26f
            val head = r * (0.9f + 2.1f * e) * (if (j % 2 == 0) 1f else 0.72f)
            val tail = head - r * 0.5f * k
            drawLine(lerp(color, Color.White, 0.5f).copy(alpha = k), Offset(x + cos(a) * tail, y + sin(a) * tail),
                Offset(x + cos(a) * head, y + sin(a) * head), strokeWidth = r * 0.05f + 1f, cap = StrokeCap.Round, blendMode = BlendMode.Plus)
        }
    }
}
