package com.goodbrainrot.app.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ---------------------------------------------------------------------------------------------
// Dessin de la guitare. Tout est tracé (aucune image) dans le repère de l'instrument : x = v
// (travers des cordes), y = u (le long du manche). Les tracés et pinceaux sont fabriqués une fois
// par taille / style dans [ensure] ; les calques animés n'allouent rien.
// ---------------------------------------------------------------------------------------------

private val FRET_MARKS = intArrayOf(3, 5, 7, 9, 15, 17, 19)
private const val DOUBLE_MARK = 12
private const val WAVE_SEG = 10

private fun dark(c: Color, k: Float): Color = lerp(c, Color.Black, k)
private fun light(c: Color, k: Float): Color = lerp(c, Color.White, k)

internal class GuitarSkin {
    private lateinit var g: GuitarGeom
    private lateinit var look: GuitarLook
    private var stamp = -1
    private var typeId = ""
    private var dp = 1f
    private var rs = 0x1234567

    // tracés
    private val body = Path()
    private val guard = Path()
    private val guardBlob = Path()
    private val board = Path()
    private val neckWood = Path()
    private val head = Path()
    private val tmp = Path()
    private val tmp2 = Path()
    private val strPath = Array(GUITAR_MAX_STRINGS) { Path() }
    private val vibPath = Path()
    private val envPath = Path()
    private val boltPath = Path()
    private val starPath = Path()
    private val petalPath = Path()
    private val star5 = Path()

    // mesures
    private var uTop = 0f          // haut de la caisse
    private var uSH = 0f           // rosace
    private var rSH = 0f
    private var acoustic = false
    private val poleU = FloatArray(4 * GUITAR_MAX_STRINGS) { -1f }
    private var poleRows = 0

    // pinceaux
    private var bgBrush: Brush = Brush.verticalGradient(listOf(Color.Black, Color.Black))
    private var spot: Brush = bgBrush
    private var vignette: Brush = bgBrush
    private var topBrush: Brush = bgBrush
    private var boardBrush: Brush = bgBrush
    private var boardEdge: Brush = bgBrush
    private var headBrush: Brush = bgBrush
    private var pearl: Brush = bgBrush
    private var sheen: Brush = bgBrush
    private var holeBrush: Brush = bgBrush
    private var holeGlow: Brush = bgBrush
    private var softDot: Brush = bgBrush
    private var hotDot: Brush = bgBrush
    private var cellGlow: Brush = bgBrush
    private val beadBrush = arrayOfNulls<Brush>(6)
    private val tints = arrayOfNulls<ColorFilter>(6)
    private var accentTint: ColorFilter = ColorFilter.tint(Color.White)
    private var smokeTint: ColorFilter = accentTint
    private val pastel = arrayOf(Color(0xFFFF9BCB), Color(0xFFFFE27A), Color(0xFF9BE8FF), Color(0xFFB9F5C8), Color(0xFFD2B6FF), Color(0xFFFFFFFF))
    private val petals = arrayOf(Color(0xFFFF7FA8), Color(0xFFFFB3C7), Color(0xFFFFE27A), Color(0xFFFFFFFF))

    // traits (préparés : un Stroke créé pendant le dessin serait une allocation par image)
    private val sBase = arrayOfNulls<Stroke>(GUITAR_MAX_STRINGS)
    private val sMid = arrayOfNulls<Stroke>(GUITAR_MAX_STRINGS)
    private val sHi = arrayOfNulls<Stroke>(GUITAR_MAX_STRINGS)
    private val sWind = arrayOfNulls<Stroke>(GUITAR_MAX_STRINGS)
    private val sShadow = arrayOfNulls<Stroke>(GUITAR_MAX_STRINGS)
    private val sFlash = arrayOfNulls<Stroke>(GUITAR_MAX_STRINGS)
    private var boltGlow = Stroke(1f)
    private var boltCore = Stroke(1f)
    private val ringThin = Stroke(0.07f)
    private val ringThick = Stroke(0.16f)

    // peinture psychédélique : une petite image recalculée à chaque image, étirée sur la caisse
    private var swirl: Bitmap? = null
    private var swirlImg: ImageBitmap? = null
    private var swirlPx = IntArray(0)
    private var swW = 0
    private var swH = 0
    private val sinLut = FloatArray(1024) { sin(it / 1024f * 6.2831855f) }
    private val swirlPal = IntArray(256)
    private var psyche = false

    private fun rnd(): Float {
        rs = rs * 1664525 + 1013904223
        return ((rs ushr 8) and 0xFFFF) / 65535f
    }

    private inline fun DrawScope.inst(block: DrawScope.() -> Unit) {
        if (g.land) translate(0f, g.w) { rotate(-90f, Offset.Zero) { block() } } else block()
    }

    fun ensure(geom: GuitarGeom, cw: Float, ch: Float, n: Int, frets: Int, density: Float, look: GuitarLook, typeId: String) {
        geom.set(cw, ch, n, frets, density, look)
        if (stamp == geom.stamp && this.typeId == typeId) return
        stamp = geom.stamp
        this.typeId = typeId
        this.look = look
        g = geom
        dp = density
        psyche = typeId == "psyche"
        acoustic = look.body == GB_ACOUSTIC || look.body == GB_UKE
        build()
    }

    // -----------------------------------------------------------------------------------------
    // Préparation
    // -----------------------------------------------------------------------------------------

    private fun build() {
        val w = g.w
        val l = g.l
        val cx = g.cx
        val hw = w / 2f
        val b = g.shapeLen
        val z = g.bodyLen
        val uJ = g.uJoint
        val nh = g.wJoint / 2f
        val bottom = l + 80f * dp

        // --- caisse ---
        body.reset()
        when (look.body) {
            GB_ACOUSTIC -> {
                uTop = uJ - 0.44f * b
                body.moveTo(cx - nh * 0.5f, uTop)
                body.cubicTo(cx - nh - 0.10f * w, uTop - 0.02f * b, cx - hw * 1.00f, uTop + 0.10f * b, cx - hw * 1.10f, uTop + 0.62f * b)
                body.lineTo(cx - hw * 1.25f, bottom); body.lineTo(cx + hw * 1.25f, bottom)
                body.lineTo(cx + hw * 1.10f, uTop + 0.62f * b)
                body.cubicTo(cx + hw * 1.00f, uTop + 0.10f * b, cx + nh + 0.10f * w, uTop - 0.02f * b, cx + nh * 0.5f, uTop)
                body.close()
            }
            GB_UKE -> {
                uTop = uJ - 0.50f * b
                body.moveTo(cx - nh * 0.5f, uTop)
                body.cubicTo(cx - nh - 0.02f * w, uTop, cx - hw * 0.97f, uTop + 0.04f * b, cx - hw * 0.96f, uTop + 0.34f * b)
                body.cubicTo(cx - hw * 0.95f, uTop + 0.54f * b, cx - hw * 0.80f, uTop + 0.58f * b, cx - hw * 0.80f, uTop + 0.72f * b)
                body.cubicTo(cx - hw * 0.80f, uTop + 0.90f * b, cx - hw * 1.12f, uTop + 0.96f * b, cx - hw * 1.18f, uTop + 1.40f * b)
                body.lineTo(cx - hw * 1.25f, bottom); body.lineTo(cx + hw * 1.25f, bottom)
                body.lineTo(cx + hw * 1.18f, uTop + 1.40f * b)
                body.cubicTo(cx + hw * 1.12f, uTop + 0.96f * b, cx + hw * 0.80f, uTop + 0.90f * b, cx + hw * 0.80f, uTop + 0.72f * b)
                body.cubicTo(cx + hw * 0.80f, uTop + 0.58f * b, cx + hw * 0.95f, uTop + 0.54f * b, cx + hw * 0.96f, uTop + 0.34f * b)
                body.cubicTo(cx + hw * 0.97f, uTop + 0.04f * b, cx + nh + 0.02f * w, uTop, cx + nh * 0.5f, uTop)
                body.close()
            }
            GB_STRAT, GB_BASS -> {
                val lt = if (look.body == GB_BASS) 0.64f else 0.46f   // hauteur de la grande corne
                val rt = if (look.body == GB_BASS) 0.26f else 0.28f
                uTop = uJ - (lt + 0.05f) * b
                body.moveTo(cx - nh, uJ + 0.03f * b)
                body.cubicTo(cx - nh - 0.012f * w, uJ - 0.12f * b, cx - nh - 0.012f * w, uJ - lt * 0.62f * b, cx - hw * 0.82f, uJ - lt * 0.96f * b)
                body.cubicTo(cx - hw * 0.89f, uJ - (lt + 0.06f) * b, cx - hw * 1.00f, uJ - (lt + 0.02f) * b, cx - hw * 1.04f, uJ - lt * 0.66f * b)
                body.cubicTo(cx - hw * 1.10f, uJ - 0.10f * b, cx - hw * 1.20f, uJ + 0.10f * b, cx - hw * 1.25f, uJ + 0.50f * b)
                body.lineTo(cx - hw * 1.30f, bottom); body.lineTo(cx + hw * 1.30f, bottom)
                body.lineTo(cx + hw * 1.25f, uJ + 0.50f * b)
                body.cubicTo(cx + hw * 1.20f, uJ + 0.15f * b, cx + hw * 1.08f, uJ - 0.02f * b, cx + hw * 1.01f, uJ - rt * 0.60f * b)
                body.cubicTo(cx + hw * 0.98f, uJ - (rt + 0.03f) * b, cx + hw * 0.87f, uJ - (rt + 0.05f) * b, cx + hw * 0.81f, uJ - rt * 0.94f * b)
                body.cubicTo(cx + nh + 0.012f * w, uJ - rt * 0.66f * b, cx + nh + 0.012f * w, uJ - 0.08f * b, cx + nh, uJ + 0.03f * b)
                body.close()
            }
            GB_TELE -> {
                uTop = uJ - 0.40f * b
                body.moveTo(cx - nh, uJ + 0.03f * b)
                body.lineTo(cx - nh, uJ - 0.18f * b)
                body.cubicTo(cx - nh - 0.02f * w, uJ - 0.33f * b, cx - hw * 1.00f, uJ - 0.33f * b, cx - hw * 1.08f, uJ - 0.04f * b)
                body.cubicTo(cx - hw * 1.14f, uJ + 0.28f * b, cx - hw * 1.20f, uJ + 0.40f * b, cx - hw * 1.25f, uJ + 0.60f * b)
                body.lineTo(cx - hw * 1.30f, bottom); body.lineTo(cx + hw * 1.30f, bottom)
                body.lineTo(cx + hw * 1.25f, uJ + 0.50f * b)
                body.cubicTo(cx + hw * 1.20f, uJ + 0.15f * b, cx + hw * 1.10f, uJ - 0.04f * b, cx + hw * 1.01f, uJ - 0.18f * b)
                body.cubicTo(cx + hw * 0.97f, uJ - 0.33f * b, cx + hw * 0.85f, uJ - 0.36f * b, cx + hw * 0.80f, uJ - 0.26f * b)
                body.cubicTo(cx + nh + 0.014f * w, uJ - 0.16f * b, cx + nh + 0.006f * w, uJ - 0.05f * b, cx + nh, uJ + 0.03f * b)
                body.close()
            }
            GB_LP -> {
                uTop = uJ - 0.56f * b
                body.moveTo(cx - nh, uJ + 0.03f * b)
                body.lineTo(cx - nh, uJ - 0.26f * b)
                body.cubicTo(cx - nh - 0.02f * w, uJ - 0.42f * b, cx - hw * 1.00f, uJ - 0.42f * b, cx - hw * 1.08f, uJ - 0.10f * b)
                body.cubicTo(cx - hw * 1.14f, uJ + 0.24f * b, cx - hw * 1.20f, uJ + 0.40f * b, cx - hw * 1.25f, uJ + 0.60f * b)
                body.lineTo(cx - hw * 1.30f, bottom); body.lineTo(cx + hw * 1.30f, bottom)
                body.lineTo(cx + hw * 1.25f, uJ + 0.50f * b)
                body.cubicTo(cx + hw * 1.20f, uJ + 0.20f * b, cx + hw * 1.10f, uJ - 0.16f * b, cx + hw * 0.97f, uJ - 0.52f * b)
                body.quadraticBezierTo(cx + hw * 0.83f, uJ - 0.30f * b, cx + nh + 0.014f * w, uJ - 0.14f * b)
                body.quadraticBezierTo(cx + nh, uJ - 0.04f * b, cx + nh, uJ + 0.03f * b)
                body.close()
            }
            else -> { // pointes
                uTop = uJ - 0.70f * b
                body.moveTo(cx - nh, uJ + 0.03f * b)
                body.lineTo(cx - nh - 0.014f * w, uJ - 0.20f * b)
                body.lineTo(cx - hw * 0.965f, uJ - 0.68f * b)
                body.lineTo(cx - hw * 1.07f, uJ - 0.18f * b)
                body.lineTo(cx - hw * 1.30f, uJ + 0.30f * b)
                body.lineTo(cx - hw * 1.30f, bottom); body.lineTo(cx + hw * 1.30f, bottom)
                body.lineTo(cx + hw * 1.30f, uJ + 0.36f * b)
                body.lineTo(cx + hw * 1.05f, uJ - 0.04f * b)
                body.lineTo(cx + hw * 0.93f, uJ - 0.44f * b)
                body.lineTo(cx + nh + 0.014f * w, uJ - 0.12f * b)
                body.lineTo(cx + nh, uJ + 0.03f * b)
                body.close()
            }
        }

        // --- plaque ---
        guard.reset()
        guardBlob.reset()
        if (look.guard.alpha > 0f) {
            when (look.body) {
                GB_STRAT, GB_BASS -> {
                    val e = if (look.body == GB_BASS) 0.74f else 1.5f
                    val end = uJ + e * z
                    guardBlob.moveTo(cx - nh - 0.03f * w, uJ - 0.10f * z)
                    guardBlob.cubicTo(cx - nh - 0.06f * w, uJ + 0.04f * z, cx - hw * 0.74f, uJ + 0.20f * z, cx - hw * 0.78f, uJ + 0.50f * z)
                    guardBlob.cubicTo(cx - hw * 0.82f, uJ + (0.50f + (e - 0.50f) * 0.7f) * z, cx - hw * 0.58f, end, cx - hw * 0.38f, end)
                    guardBlob.lineTo(cx + hw * 1.30f, end)
                    guardBlob.lineTo(cx + hw * 1.30f, uJ - 0.50f * b)
                    guardBlob.lineTo(cx + nh, uJ - 0.50f * b)
                    guardBlob.lineTo(cx + nh, uJ - 0.02f * z)
                    guardBlob.lineTo(cx - nh, uJ - 0.02f * z)
                    guardBlob.close()
                }
                GB_TELE -> {
                    guardBlob.moveTo(cx - nh * 1.0f, uJ - 0.02f * z)
                    guardBlob.cubicTo(cx - hw * 0.98f, uJ + 0.02f * z, cx - hw * 0.94f, uJ + 0.42f * z, cx - hw * 0.50f, uJ + 0.50f * z)
                    guardBlob.lineTo(cx + hw * 0.46f, uJ + 0.50f * z)
                    guardBlob.cubicTo(cx + hw * 0.70f, uJ + 0.46f * z, cx + hw * 0.62f, uJ + 0.26f * z, cx + hw * 1.30f, uJ + 0.20f * z)
                    guardBlob.lineTo(cx + hw * 1.30f, uJ - 0.40f * b)
                    guardBlob.lineTo(cx + nh, uJ - 0.40f * b)
                    guardBlob.lineTo(cx + nh, uJ - 0.02f * z)
                    guardBlob.close()
                }
                GB_ACOUSTIC -> { /* goutte en écaille : tracée plus bas, une fois la rosace placée */ }
            }
        }

        // --- rosace ---
        uSH = uJ + 0.36f * z
        rSH = min(g.wJoint * (if (look.body == GB_UKE) 0.24f else 0.29f), z * (if (look.body == GB_UKE) 0.25f else 0.27f))
        if (look.body == GB_ACOUSTIC && look.guard.alpha > 0f) {
            tmp.reset(); tmp.addOval(Rect(Offset(cx + rSH * 1.20f, uSH + rSH * 0.62f), rSH * 1.32f))
            tmp2.reset(); tmp2.addOval(Rect(Offset(cx, uSH), rSH * 1.40f))
            guardBlob.op(tmp, tmp2, PathOperation.Difference)
        }
        if (look.guard.alpha > 0f) {
            // la plaque s'arrête un peu avant le bord de la caisse
            guard.op(guardBlob, body, PathOperation.Intersect)
        }

        // --- manche ---
        val uA = g.uNut
        val uB = g.uFbEnd
        board.reset()
        board.moveTo(cx - g.neckHalf(uA), uA); board.lineTo(cx + g.neckHalf(uA), uA)
        board.lineTo(cx + g.neckHalf(uB), uB); board.lineTo(cx - g.neckHalf(uB), uB); board.close()
        val nw = 2.6f * dp
        neckWood.reset()
        neckWood.moveTo(cx - g.neckHalf(uA) - nw, uA - g.nutT); neckWood.lineTo(cx + g.neckHalf(uA) + nw, uA - g.nutT)
        neckWood.lineTo(cx + g.neckHalf(uB) + nw, uB + nw); neckWood.lineTo(cx - g.neckHalf(uB) - nw, uB + nw); neckWood.close()

        // --- tête ---
        // la tête est entière : son bout (top) s'arrête juste avant le bord de l'écran, au lieu de filer hors champ
        val top = g.headEnd
        val hl = g.uNut - g.nutT - top
        val u0 = g.uNut - g.nutT
        val hh = min(g.wNut / 2f + 0.075f * w, hw - 22f * dp)
        head.reset()
        if (look.body == GB_V) {
            // bout taillé en biseau, comme une flèche
            head.moveTo(cx - g.wNut / 2f - nw, u0)
            head.lineTo(cx - hh * 1.02f, u0 - 0.34f * hl)
            head.lineTo(cx - hh * 1.10f, top)
            head.lineTo(cx + hh * 0.96f, top + 0.13f * hl)
            head.lineTo(cx + hh * 0.92f, u0 - 0.30f * hl)
            head.lineTo(cx + g.wNut / 2f + nw, u0)
        } else {
            // bout bombé aux coins arrondis
            val sx = hh * 1.03f
            val rc = min(10f * dp, hh * 0.30f)
            val drop = min(0.08f * hl, 7f * dp)
            head.moveTo(cx - g.wNut / 2f - nw, u0)
            head.cubicTo(cx - g.wNut / 2f - nw, u0 - 0.26f * hl, cx - hh, u0 - 0.22f * hl, cx - hh, u0 - 0.56f * hl)
            head.lineTo(cx - sx, top + drop + rc)
            head.quadraticBezierTo(cx - sx, top + drop, cx - sx + rc, top + drop - rc * 0.25f)
            head.cubicTo(cx - hh * 0.45f, top, cx - hh * 0.2f, top, cx, top)
            head.cubicTo(cx + hh * 0.2f, top, cx + hh * 0.45f, top, cx + sx - rc, top + drop - rc * 0.25f)
            head.quadraticBezierTo(cx + sx, top + drop, cx + sx, top + drop + rc)
            head.lineTo(cx + hh, u0 - 0.56f * hl)
            head.cubicTo(cx + hh, u0 - 0.22f * hl, cx + g.wNut / 2f + nw, u0 - 0.26f * hl, cx + g.wNut / 2f + nw, u0)
        }
        head.close()

        // --- micros : positions des plots (pour les allumer quand la corde vibre) ---
        poleU.fill(-1f)
        poleRows = 0
        when (look.pickups) {
            GP_SINGLE3 -> { poleRows = 3; for (i in 0 until g.n) { poleU[i] = uJ + 0.20f * z; poleU[6 + i] = uJ + 0.40f * z; poleU[12 + i] = uJ + 0.60f * z } }
            GP_TELE -> { poleRows = 1; for (i in 0 until g.n) poleU[i] = uJ + 0.64f * z }
            GP_HUM -> { poleRows = 2; for (i in 0 until g.n) { poleU[i] = uJ + 0.165f * z; poleU[6 + i] = uJ + 0.545f * z } }
            GP_PBASS -> { poleRows = 1; for (i in 0 until g.n) poleU[i] = uJ + (if (i < (g.n + 1) / 2) 0.36f else 0.50f) * z }
        }

        // --- pinceaux ---
        val barTop = dark(look.bg1, 0.25f)
        bgBrush = Brush.verticalGradient(0f to barTop, 0.14f to look.bg1, 1f to look.bg2, startY = 0f, endY = g.ch)
        spot = Brush.radialGradient(
            0f to look.glow.copy(alpha = 0.26f), 0.5f to look.glow.copy(alpha = 0.09f), 1f to look.glow.copy(alpha = 0f),
            center = Offset(g.cw * 0.5f, g.ch * 0.40f), radius = max(g.cw, g.ch) * 0.62f
        )
        vignette = Brush.radialGradient(
            0f to Color.Transparent, 0.62f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f),
            center = Offset(g.cw * 0.5f, g.ch * 0.5f), radius = sqrt(g.cw * g.cw + g.ch * g.ch) * 0.56f
        )
        val burst = look.body == GB_ACOUSTIC || look.body == GB_LP || look.body == GB_BASS || look.body == GB_UKE
        topBrush = if (burst) Brush.radialGradient(
            0f to look.top1, 0.42f to look.top1, 0.68f to look.top2, 0.93f to look.top3, 1f to dark(look.top3, 0.3f),
            center = Offset(cx, uJ + 0.50f * z), radius = w * 1.02f
        ) else Brush.radialGradient(
            0f to look.top1, 0.55f to look.top2, 1f to look.top3,
            center = Offset(cx - hw * 0.2f, uJ + 0.30f * z), radius = w * 1.15f
        )
        val bd = look.board
        boardBrush = Brush.horizontalGradient(
            0f to dark(bd, 0.38f), 0.12f to dark(bd, 0.08f), 0.42f to light(bd, if (look.boardLight) 0.14f else 0.07f),
            0.60f to bd, 0.88f to dark(bd, 0.12f), 1f to dark(bd, 0.42f),
            startX = cx - g.wJoint / 2f, endX = cx + g.wJoint / 2f
        )
        boardEdge = Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.30f), 0.05f to Color.Transparent, 0.93f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.22f),
            startY = uA, endY = uB
        )
        headBrush = if (psyche) Brush.linearGradient(
            0f to look.top1, 0.5f to look.top2, 1f to look.top3, start = Offset(cx - hh, top), end = Offset(cx + hh, u0)
        ) else Brush.verticalGradient(0f to dark(look.head, 0.25f), 0.6f to look.head, 1f to light(look.head, 0.10f), startY = top, endY = u0)
        pearl = Brush.linearGradient(
            0f to Color(0xFFF6F1E6), 0.18f to Color(0xFFD9E9F2), 0.36f to Color(0xFFFBF7EE), 0.55f to Color(0xFFF2D9E4),
            0.72f to Color(0xFFFFFDF6), 0.88f to Color(0xFFD6EDE2), 1f to Color(0xFFF6F1E6),
            start = Offset(cx - 34f * dp, 0f), end = Offset(cx + 34f * dp, 46f * dp), tileMode = TileMode.Mirror
        )
        val bw = w * 0.42f
        sheen = Brush.horizontalGradient(
            0f to Color.White.copy(alpha = 0f), 0.42f to Color.White.copy(alpha = 0.10f), 0.5f to Color.White.copy(alpha = 0.24f),
            0.58f to Color.White.copy(alpha = 0.10f), 1f to Color.White.copy(alpha = 0f), startX = 0f, endX = bw
        )
        holeBrush = Brush.radialGradient(
            0f to Color(0xFF241208), 0.7f to Color(0xFF120805), 1f to Color(0xFF050302), center = Offset(cx + rSH * 0.25f * -g.lv, uSH - rSH * 0.2f), radius = rSH * 1.2f
        )
        holeGlow = Brush.radialGradient(
            0f to light(look.accent, 0.5f).copy(alpha = 0.95f), 0.5f to look.accent.copy(alpha = 0.55f), 1f to look.accent.copy(alpha = 0f),
            center = Offset(cx, uSH), radius = rSH * 1.1f
        )
        softDot = Brush.radialGradient(0f to Color.White, 0.35f to Color.White.copy(alpha = 0.55f), 1f to Color.White.copy(alpha = 0f), center = Offset.Zero, radius = 1f)
        hotDot = Brush.radialGradient(0f to Color.White, 0.2f to Color.White.copy(alpha = 0.9f), 1f to Color.White.copy(alpha = 0f), center = Offset.Zero, radius = 1f)
        cellGlow = Brush.radialGradient(0f to Color.White.copy(alpha = 0.75f), 0.45f to Color.White.copy(alpha = 0.32f), 1f to Color.White.copy(alpha = 0f), center = Offset.Zero, radius = 1f)
        for (i in 0 until 6) {
            val c = GuitarStringColors[i]
            beadBrush[i] = Brush.radialGradient(
                0f to light(c, 0.80f), 0.30f to light(c, 0.25f), 0.75f to c, 1f to dark(c, 0.30f),
                center = Offset(0.30f * g.lv, -0.34f), radius = 1.25f
            )
            tints[i] = ColorFilter.tint(c)
        }
        accentTint = ColorFilter.tint(look.accent)
        smokeTint = ColorFilter.tint(lerp(look.accent, Color.White, 0.25f))

        for (i in 0 until GUITAR_MAX_STRINGS) {
            val t = g.thick[i]
            sBase[i] = Stroke(t, cap = StrokeCap.Round, join = StrokeJoin.Round)
            sMid[i] = Stroke(t * 0.62f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            sHi[i] = Stroke(max(t * 0.24f, 0.9f * dp), cap = StrokeCap.Round, join = StrokeJoin.Round)
            sWind[i] = Stroke(t, pathEffect = PathEffect.dashPathEffect(floatArrayOf(max(0.8f * dp, 0.24f * t), max(0.8f * dp, 0.24f * t)), 0f))
            sShadow[i] = Stroke(t + 1.2f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
            sFlash[i] = Stroke(t + 4.5f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        boltGlow = Stroke(7f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
        boltCore = Stroke(2.2f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // étoile à quatre branches, pétale, étoile à cinq branches (unité : rayon 1)
        starPath.reset()
        starPath.moveTo(0f, -1f); starPath.quadraticBezierTo(0.14f, -0.14f, 1f, 0f)
        starPath.quadraticBezierTo(0.14f, 0.14f, 0f, 1f); starPath.quadraticBezierTo(-0.14f, 0.14f, -1f, 0f)
        starPath.quadraticBezierTo(-0.14f, -0.14f, 0f, -1f); starPath.close()
        petalPath.reset()
        petalPath.moveTo(0f, -1f); petalPath.cubicTo(0.85f, -0.55f, 0.70f, 0.75f, 0f, 1f)
        petalPath.cubicTo(-0.70f, 0.75f, -0.85f, -0.55f, 0f, -1f); petalPath.close()
        star5.reset()
        for (k in 0 until 10) {
            val a = -1.5708f + k * 0.62832f
            val r = if (k % 2 == 0) 1f else 0.46f
            if (k == 0) star5.moveTo(cos(a) * r, sin(a) * r) else star5.lineTo(cos(a) * r, sin(a) * r)
        }
        star5.close()

        if (psyche) {
            val bh = l - uTop
            swW = 72
            swH = (72f * bh / w).toInt().coerceIn(24, 128)
            if (swirl == null || swirl!!.width != swW || swirl!!.height != swH) {
                val bmp = Bitmap.createBitmap(swW, swH, Bitmap.Config.ARGB_8888)
                swirl = bmp
                swirlImg = bmp.asImageBitmap()
                swirlPx = IntArray(swW * swH)
            }
            // palette : bandes de peinture vives qui se fondent, deux tours d'arc-en-ciel
            val hsv = FloatArray(3)
            for (i in 0 until 256) {
                val f = i / 256f
                hsv[0] = (f * 720f) % 360f
                hsv[1] = 0.62f + 0.30f * sin(f * 25.13f)
                hsv[2] = 0.93f + 0.07f * sin(f * 50.27f + 1f)
                swirlPal[i] = android.graphics.Color.HSVToColor(hsv)
            }
        }
    }

    // -----------------------------------------------------------------------------------------
    // Calque 1 : décor et caisse
    // -----------------------------------------------------------------------------------------

    fun DrawScope.drawUnder() {
        drawRect(bgBrush, size = size)
        drawRect(spot, size = size)
        // grains de lumière flous dans le fond de scène
        rs = 0x7E57 + typeId.hashCode()
        for (k in 0 until 16) {
            val x = rnd() * g.cw
            val y = rnd() * g.ch
            val r = (10f + rnd() * 34f) * dp
            translate(x, y) { scale(r, Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = 0.05f + rnd() * 0.07f, colorFilter = accentTint) } }
        }
        drawRect(vignette, size = size)
        inst {
            softShadow(body, 9f * dp, 0.55f)
            drawPath(body, topBrush)
            clipPath(body) { paintTop() }
            if (acoustic) rosette()
        }
    }

    /** Ombre douce d'une forme : la forme décalée, élargie par des traits de plus en plus larges. */
    private fun DrawScope.softShadow(p: Path, k: Float, alpha: Float) {
        translate(g.shV * k * 0.7f, g.shU * k * 0.7f) {
            drawPath(p, Color.Black, alpha = alpha * 0.55f)
            for (j in 1..5) drawPath(p, Color.Black, alpha = alpha * 0.11f, style = Stroke(k * 0.55f * j, join = StrokeJoin.Round))
        }
    }

    /** Veinage, flammes, paillettes, usure : la matière de la table. */
    private fun DrawScope.paintTop() {
        val w = g.w
        val l = g.l
        val cx = g.cx
        rs = 0xC0FFEE + typeId.hashCode()
        when (look.body) {
            GB_ACOUSTIC -> {
                // épicéa : fil serré et droit
                var v = -4f * dp
                while (v < w + 4f * dp) {
                    drawLine(Color(0xFF5A2A10), Offset(v, uTop - 10f * dp), Offset(v + (rnd() - 0.5f) * 5f * dp, l), strokeWidth = (0.7f + rnd() * 0.9f) * dp, alpha = 0.05f + rnd() * 0.10f)
                    v += (2.4f + rnd() * 2.6f) * dp
                }
                edgeBurst(look.top3, 78f, 0.085f)
            }
            GB_UKE -> {
                // koa : fil ondé et moirures en travers
                wavyGrain(Color(0xFF4A1F08), 46, 9f, 0.10f, 0.22f)
                var u = uTop
                while (u < l) {
                    tmp.reset(); tmp.moveTo(-10f, u)
                    var v = 0f
                    val ph = rnd() * 6f
                    while (v <= w + 20f * dp) { tmp.lineTo(v, u + sin(v / (26f * dp) + ph) * 5f * dp); v += 12f * dp }
                    drawPath(tmp, if (rnd() < 0.5f) Color(0xFFFFE2A8) else Color(0xFF3A1606), alpha = 0.07f + rnd() * 0.07f, style = Stroke((5f + rnd() * 7f) * dp))
                    u += (9f + rnd() * 9f) * dp
                }
                edgeBurst(look.top3, 54f, 0.07f)
            }
            GB_TELE -> {
                // frêne : grandes veines en cathédrale, et le vernis usé par endroits
                wavyGrain(Color(0xFF7A4A12), 30, 16f, 0.12f, 0.26f)
                for (k in 0 until 7) {
                    val x = if (k % 2 == 0) rnd() * w * 0.18f else w - rnd() * w * 0.18f
                    val y = uTop + rnd() * (l - uTop)
                    val r = (14f + rnd() * 26f) * dp
                    translate(x, y) { scale(r, r * (1.4f + rnd()), Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = 0.34f, colorFilter = ColorFilter.tint(Color(0xFFF7E3B0))) } }
                }
                edgeBurst(look.top3, 46f, 0.06f)
            }
            GB_LP -> {
                // érable flammé, les deux moitiés en miroir
                var u = uTop
                while (u < l) {
                    val ph = rnd() * 6f
                    val amp = (3f + rnd() * 5f) * dp
                    val c = if (rnd() < 0.5f) Color(0xFFFFE9A8) else Color(0xFF2A0606)
                    val a = 0.06f + rnd() * 0.10f
                    val sw = (3f + rnd() * 6f) * dp
                    tmp.reset()
                    var v = -cx
                    var first = true
                    while (v <= cx + 12f * dp) {
                        val yy = u + sin(abs(v) / (22f * dp) + ph) * amp + abs(v) * 0.05f
                        if (first) { tmp.moveTo(cx + v, yy); first = false } else tmp.lineTo(cx + v, yy)
                        v += 10f * dp
                    }
                    drawPath(tmp, c, alpha = a, style = Stroke(sw))
                    u += (6f + rnd() * 7f) * dp
                }
                edgeBurst(look.top3, 86f, 0.085f)
            }
            GB_BASS -> {
                // peinture métallisée : une pluie de paillettes
                for (k in 0 until 900) {
                    val x = rnd() * w
                    val y = uTop + rnd() * (l - uTop)
                    drawCircle(if (rnd() < 0.3f) Color(0xFFBFD4FF) else Color.White, (0.5f + rnd() * 0.9f) * dp, Offset(x, y), alpha = 0.12f + rnd() * 0.50f)
                }
                edgeBurst(look.top3, 70f, 0.08f)
            }
            GB_V -> {
                // noir laqué : un reflet d'acier très discret
                for (k in 0 until 5) {
                    val v = rnd() * w
                    drawLine(Color(0xFF8E9AB8), Offset(v, uTop), Offset(v + w * 0.3f, l), strokeWidth = (20f + rnd() * 50f) * dp, alpha = 0.035f)
                }
            }
            else -> {
                if (psyche) {
                    // au cas où la peinture animée tarderait : des volutes fixes
                    for (k in 0 until 9) {
                        val x = rnd() * w
                        val y = uTop + rnd() * (l - uTop)
                        translate(x, y) { scale((60f + rnd() * 90f) * dp, Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = 0.55f, colorFilter = tints[k % 6]) } }
                    }
                } else edgeBurst(look.top3, 40f, 0.05f)
            }
        }
    }

    /** Assombrit la table le long du contour (le bord d'un vernis « sunburst »). */
    private fun DrawScope.edgeBurst(c: Color, widthDp: Float, alpha: Float) {
        for (j in 1..8) drawPath(body, c, alpha = alpha, style = Stroke(widthDp * dp * j / 8f * 2f, join = StrokeJoin.Round))
    }

    private fun DrawScope.wavyGrain(c: Color, count: Int, ampDp: Float, a0: Float, a1: Float) {
        val w = g.w
        val l = g.l
        for (k in 0 until count) {
            val v0 = rnd() * w
            val ph = rnd() * 6f
            val amp = (2f + rnd() * ampDp) * dp
            val per = (70f + rnd() * 120f) * dp
            tmp.reset(); tmp.moveTo(v0 + sin(ph) * amp, uTop - 10f * dp)
            var u = uTop
            while (u <= l + 20f * dp) { tmp.lineTo(v0 + sin((u - uTop) / per + ph) * amp, u); u += 14f * dp }
            drawPath(tmp, c, alpha = a0 + rnd() * (a1 - a0), style = Stroke((0.8f + rnd() * 1.8f) * dp))
        }
    }

    private fun DrawScope.rosette() {
        val c = Offset(g.cx, uSH)
        val uke = look.body == GB_UKE
        // filets concentriques autour de la bouche
        drawCircle(Color(0xFF1A0C06), rSH * 1.36f, c, alpha = 0.75f, style = Stroke(1.2f * dp))
        if (uke) {
            drawCircle(Color(0xFF2A1408), rSH * 1.22f, c, style = Stroke(rSH * 0.16f))
            drawCircle(Brush.sweepGradient(listOf(Color(0xFF7FE8D8), Color(0xFFC9A6FF), Color(0xFFFFD1E6), Color(0xFF9BE8FF), Color(0xFF7FE8D8)), c), rSH * 1.22f, c, style = Stroke(rSH * 0.10f))
        } else {
            drawCircle(Color(0xFF2A1408), rSH * 1.23f, c, style = Stroke(rSH * 0.17f))
            drawCircle(Color(0xFFF3E6C8), rSH * 1.23f, c, style = Stroke(rSH * 0.115f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.2f * dp, 3.2f * dp), 0f)))
            drawCircle(Color(0xFFC9772A), rSH * 1.23f, c, alpha = 0.9f, style = Stroke(rSH * 0.035f))
            drawCircle(Color(0xFFF3E6C8), rSH * 1.33f, c, alpha = 0.8f, style = Stroke(0.9f * dp))
        }
        drawCircle(Color(0xFF1A0C06), rSH * 1.10f, c, alpha = 0.8f, style = Stroke(1.4f * dp))
        drawCircle(Color(0xFFF3E6C8), rSH * 1.065f, c, alpha = 0.7f, style = Stroke(0.9f * dp))
    }

    // -----------------------------------------------------------------------------------------
    // Calque 2 : peinture animée, bouche de la caisse, reflet qui passe
    // -----------------------------------------------------------------------------------------

    fun DrawScope.drawMid(fx: GuitarFx) {
        inst {
            val cyc = (fx.time % GUITAR_SHEEN_EVERY) / GUITAR_SHEEN_S
            if (psyche || cyc < 1f) clipPath(body) {
                if (psyche) {
                    updateSwirl(fx.time)
                    val img = swirlImg
                    if (img != null) drawImage(
                        img, IntOffset.Zero, IntSize(swW, swH),
                        IntOffset(0, uTop.toInt() - 1), IntSize(g.w.toInt() + 1, (g.l - uTop).toInt() + 2),
                        filterQuality = FilterQuality.Low
                    )
                }
                // un reflet traverse le vernis de temps en temps
                if (cyc < 1f) {
                    val bw = g.w * 0.42f
                    val e = cyc * cyc * (3f - 2f * cyc)
                    translate(-bw * 1.6f + (g.w + bw * 2.4f) * e, 0f) {
                        rotate(22f, Offset(0f, g.uJoint)) {
                            drawRect(sheen, Offset(0f, uTop - g.l), Size(bw, g.l * 3f))
                        }
                    }
                }
            }
            if (acoustic) {
                val c = Offset(g.cx, uSH)
                drawCircle(holeBrush, rSH, c)
                // l'intérieur de la caisse s'éclaire quand ça sonne
                val e = min(1f, fx.energy)
                if (e > 0.01f) drawCircle(holeGlow, rSH, c, alpha = e * 0.85f)
                drawCircle(Color.Black, rSH, c, alpha = 0.55f, style = Stroke(2.2f * dp))
            }
        }
    }

    private fun updateSwirl(time: Float) {
        val bmp = swirl ?: return
        val px = swirlPx
        val t1 = (time * 60f).toInt()
        val t2 = (time * 41f).toInt()
        val t3 = (time * 23f).toInt()
        val shift = (time * 26f).toInt()
        var k = 0
        for (y in 0 until swH) {
            val sy = sinLut[(y * 19 + t2) and 1023]
            for (x in 0 until swW) {
                // domaine déformé : les bandes de couleur s'enroulent au lieu de défiler droit
                val wx = x * 14 + (sy * 150f).toInt()
                val a = sinLut[(wx + t1) and 1023]
                val wy = y * 11 + (a * 170f).toInt()
                val b = sinLut[(wy - t3) and 1023]
                val c = sinLut[((x + y) * 7 + (b * 120f).toInt() + t2) and 1023]
                val v = ((a + b + c) * 42f).toInt() + shift
                px[k++] = swirlPal[v and 255]
            }
        }
        bmp.setPixels(px, 0, swW, 0, 0, swW, swH)
    }

    // -----------------------------------------------------------------------------------------
    // Calque 3 : bord de caisse, plaque, accastillage, manche, tête
    // -----------------------------------------------------------------------------------------

    fun DrawScope.drawOver() {
        inst {
            bodyEdge()
            if (look.guard.alpha > 0f) pickguard()
            hardware()
            headstock()
            neck()
            posts()
        }
    }

    private fun DrawScope.bodyEdge() {
        clipPath(body) {
            // reflet large et fixe du vernis
            rotate(-24f, Offset(g.cx, g.uJoint)) {
                drawRect(
                    Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color.White.copy(alpha = if (look.body == GB_V) 0.10f else 0.13f), 1f to Color.Transparent, startX = g.cx - g.w * 0.75f, endX = g.cx - g.w * 0.25f),
                    Offset(g.cx - g.w * 0.75f, uTop - g.l), Size(g.w * 0.5f, g.l * 3f)
                )
            }
            when {
                look.body == GB_V -> {
                    // chanfrein d'acier et liseré rouge
                    drawPath(body, look.binding, style = Stroke(27f * dp, join = StrokeJoin.Miter))
                    drawPath(body, Color(0xFF30333C), style = Stroke(22f * dp, join = StrokeJoin.Miter))
                    drawPath(body, Color(0xFF6C7280), alpha = 0.55f, style = Stroke(9f * dp, join = StrokeJoin.Miter))
                    drawPath(body, Color.White, alpha = 0.55f, style = Stroke(2.2f * dp, join = StrokeJoin.Miter))
                }
                look.binding.alpha > 0f -> {
                    drawPath(body, Color.Black, alpha = 0.30f, style = Stroke(24f * dp))
                    drawPath(body, Color(0xFF1A0D07), alpha = 0.85f, style = Stroke(11.5f * dp))
                    drawPath(body, look.binding, style = Stroke(7f * dp))
                    if (look.body == GB_UKE) drawPath(body, Color(0xFF4A2410), alpha = 0.75f, style = Stroke(7f * dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * dp, 4f * dp), 0f)))
                    drawPath(body, Color.White, alpha = 0.5f, style = Stroke(1.6f * dp))
                }
                else -> {
                    // arrondi du bord : il s'assombrit, puis accroche un filet de lumière
                    drawPath(body, Color.Black, alpha = 0.20f, style = Stroke(26f * dp))
                    drawPath(body, Color.Black, alpha = 0.22f, style = Stroke(11f * dp))
                    drawPath(body, Color.White, alpha = 0.60f, style = Stroke(2.6f * dp))
                }
            }
        }
    }

    private fun DrawScope.pickguard() {
        val tortoise = look.guard.red > 0.25f && look.guard.green < 0.2f
        val blackG = look.guard.red < 0.2f
        // l'ombre de la plaque sur la table
        clipPath(body) { translate(g.shV * 2.2f * dp, g.shU * 2.2f * dp) { drawPath(guard, Color.Black, alpha = 0.32f) } }
        drawPath(guard, look.guard)
        clipPath(guard) {
            rs = 0xBEEF
            if (tortoise) {
                // écaille : taches ambrées dans un brun profond
                for (k in 0 until 70) {
                    val x = rnd() * g.w
                    val y = uTop + rnd() * (g.l - uTop)
                    val r = (5f + rnd() * 15f) * dp
                    translate(x, y) { scale(r, r * (0.6f + rnd() * 0.9f), Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = 0.5f + rnd() * 0.35f, colorFilter = ColorFilter.tint(if (rnd() < 0.5f) Color(0xFFE08A2C) else Color(0xFFB04A14))) } }
                }
            } else if (!blackG) {
                // nacre : de grands nuages pastel à peine visibles
                for (k in 0 until 26) {
                    val x = rnd() * g.w
                    val y = uTop + rnd() * (g.l - uTop)
                    val r = (24f + rnd() * 44f) * dp
                    translate(x, y) { scale(r, r * (0.5f + rnd()), Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = 0.20f, colorFilter = ColorFilter.tint(pastel[k % 5])) } }
                }
            }
            rotate(-24f, Offset(g.cx, g.uJoint)) {
                drawRect(
                    Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color.White.copy(alpha = if (blackG || tortoise) 0.16f else 0.30f), 1f to Color.Transparent, startX = g.cx - g.w * 0.2f, endX = g.cx + g.w * 0.25f),
                    Offset(g.cx - g.w * 0.2f, uTop - g.l), Size(g.w * 0.45f, g.l * 3f)
                )
            }
            // chant de la plaque : trois plis
            drawPath(guard, if (blackG) Color(0xFFE8E8EC) else Color(0xFF1A1A1E), alpha = 0.85f, style = Stroke(5.6f * dp))
            drawPath(guard, if (blackG) Color(0xFF17171A) else light(look.guard, 0.5f), style = Stroke(2.6f * dp))
        }
        if (look.body != GB_ACOUSTIC) {
            // la table reprend ses droits tout autour de la plaque
            clipPath(body) {
                drawPath(body, topBrush, style = Stroke(24f * dp))
                drawPath(body, Color.Black, alpha = 0.20f, style = Stroke(24f * dp))
                drawPath(body, Color.Black, alpha = 0.22f, style = Stroke(11f * dp))
                drawPath(body, Color.White, alpha = 0.60f, style = Stroke(2.6f * dp))
            }
        }
    }

    /** Dégradé « métal poli » le long de u, entre [u0] et [u1]. */
    private fun metal(base: Color, u0: Float, u1: Float): Brush = Brush.verticalGradient(
        0f to light(base, 0.85f), 0.22f to light(base, 0.25f), 0.48f to dark(base, 0.38f),
        0.60f to light(base, 0.45f), 0.84f to dark(base, 0.10f), 1f to dark(base, 0.50f),
        startY = u0, endY = u1
    )

    private fun DrawScope.plate(v0: Float, u0: Float, v1: Float, u1: Float, r: Float, brush: Brush, shadow: Float = 3f) {
        val tl = Offset(v0, u0)
        val sz = Size(v1 - v0, u1 - u0)
        val cr = CornerRadius(r, r)
        drawRoundRect(Color.Black, Offset(v0 + g.shV * shadow * dp, u0 + g.shU * shadow * dp), sz, cr, alpha = 0.40f)
        drawRoundRect(brush, tl, sz, cr)
        drawRoundRect(Color.White, tl, sz, cr, alpha = 0.35f, style = Stroke(1f * dp))
    }

    private fun DrawScope.screw(v: Float, u: Float, r: Float, base: Color) {
        drawCircle(Color.Black, r * 1.15f, Offset(v + g.shV * 0.8f * dp, u + g.shU * 0.8f * dp), alpha = 0.45f)
        drawCircle(Brush.radialGradient(0f to light(base, 0.9f), 0.6f to base, 1f to dark(base, 0.5f), center = Offset(v + r * 0.3f * g.lv, u - r * 0.3f), radius = r * 1.3f), r, Offset(v, u))
        drawLine(Color.Black, Offset(v - r * 0.6f, u - r * 0.35f), Offset(v + r * 0.6f, u + r * 0.35f), strokeWidth = max(0.8f * dp, r * 0.22f), alpha = 0.55f)
    }

    // emplacement libre à droite des cordes, calculé par rightSlot()
    private var slotV = 0f
    private var slotR = 0f

    /**
     * Place un bouton à droite des cordes : jamais coupé par le bord de l'écran ni posé sur un
     * micro ou le chevalet (couché, la caisse est étroite) ; rétréci s'il le faut, omis s'il
     * n'y a vraiment pas la place.
     */
    private fun rightSlot(v0: Float, u: Float, r: Float): Boolean {
        val inner = max(g.stringV(g.n - 1, u), g.stringV(g.n - 1, g.uEnd)) + 24f * dp
        val outer = g.w - 6f * dp
        val rr = min(r, (outer - inner) / 2f)
        if (rr < 9f * dp) return false
        slotR = rr
        slotV = v0.coerceIn(inner + rr, outer - rr)
        return true
    }

    private fun DrawScope.knob(v0: Float, u: Float, r0: Float, base: Color, hat: Boolean) {
        if (!rightSlot(v0, u, r0)) return
        val v = slotV
        val r = slotR
        val c = Offset(v, u)
        drawCircle(Color.Black, r * 1.06f, Offset(v + g.shV * 3.5f * dp, u + g.shU * 3.5f * dp), alpha = 0.42f)
        // jupe crantée
        drawCircle(Brush.radialGradient(0f to base, 0.7f to dark(base, 0.25f), 1f to dark(base, 0.60f), center = c, radius = r), r, c)
        for (k in 0 until 28) {
            val a = k * 6.2832f / 28f
            drawLine(Color.Black, Offset(v + cos(a) * r * 0.80f, u + sin(a) * r * 0.80f), Offset(v + cos(a) * r, u + sin(a) * r), strokeWidth = 1.1f * dp, alpha = 0.30f)
        }
        // dessus bombé
        val rr = r * (if (hat) 0.62f else 0.74f)
        drawCircle(Brush.radialGradient(0f to light(base, 0.85f), 0.45f to light(base, 0.20f), 1f to dark(base, 0.30f), center = Offset(v + rr * 0.35f * g.lv, u - rr * 0.35f), radius = rr * 1.5f), rr, c)
        drawCircle(Color.White, rr, c, alpha = 0.35f, style = Stroke(1f * dp))
        val a = -2.2f
        drawLine(if (base.red + base.green + base.blue > 1.6f) Color(0xFF2A2A2E) else Color.White, Offset(v + cos(a) * rr * 0.25f, u + sin(a) * rr * 0.25f), Offset(v + cos(a) * rr * 0.92f, u + sin(a) * rr * 0.92f), strokeWidth = 2f * dp, cap = StrokeCap.Round, alpha = 0.9f)
    }

    private fun DrawScope.singleCoil(u: Float, hp: Float, cover: Color, poles: Boolean) {
        val v0 = g.stringV(0, u) - 13f * dp
        val v1 = g.stringV(g.n - 1, u) + 13f * dp
        val tl = Offset(v0, u - hp / 2f)
        val sz = Size(v1 - v0, hp)
        val cr = CornerRadius(hp / 2f, hp / 2f)
        drawRoundRect(Color.Black, Offset(v0 + g.shV * 2.5f * dp, u - hp / 2f + g.shU * 2.5f * dp), sz, cr, alpha = 0.42f)
        drawRoundRect(Brush.verticalGradient(0f to light(cover, 0.35f), 0.25f to cover, 0.8f to dark(cover, 0.10f), 1f to dark(cover, 0.30f), startY = u - hp / 2f, endY = u + hp / 2f), tl, sz, cr)
        drawRoundRect(Color.White, tl, sz, cr, alpha = 0.40f, style = Stroke(1f * dp))
        drawRoundRect(Color.Black, tl, sz, cr, alpha = 0.18f, style = Stroke(0.6f * dp))
        if (poles) for (i in 0 until g.n) screwless(g.stringV(i, u), u, min(3.4f * dp, hp * 0.20f))
    }

    /** Plot de micro : petit cylindre d'acier. */
    private fun DrawScope.screwless(v: Float, u: Float, r: Float) {
        drawCircle(Color.Black, r * 1.25f, Offset(v, u), alpha = 0.35f)
        drawCircle(Brush.radialGradient(0f to Color.White, 0.5f to Color(0xFFB9C0CC), 1f to Color(0xFF5A606C), center = Offset(v + r * 0.3f * g.lv, u - r * 0.3f), radius = r * 1.3f), r, Offset(v, u))
    }

    private fun DrawScope.humbucker(u: Float, hh: Float, ring: Color, cover: Color, chrome: Boolean) {
        val v0 = g.stringV(0, u) - 14f * dp
        val v1 = g.stringV(g.n - 1, u) + 14f * dp
        val rw = 5f * dp
        plate(v0 - rw, u - hh / 2f - rw, v1 + rw, u + hh / 2f + rw, 5f * dp, Brush.verticalGradient(0f to light(ring, 0.25f), 1f to dark(ring, 0.25f), startY = u - hh / 2f - rw, endY = u + hh / 2f + rw))
        val tl = Offset(v0, u - hh / 2f)
        val sz = Size(v1 - v0, hh)
        val cr = CornerRadius(4f * dp, 4f * dp)
        if (chrome) {
            drawRoundRect(metal(cover, u - hh / 2f, u + hh / 2f), tl, sz, cr)
            drawRoundRect(Color.White, tl, sz, cr, alpha = 0.6f, style = Stroke(1f * dp))
            for (i in 0 until g.n) screw(g.stringV(i, u), u - hh * 0.25f, min(3.2f * dp, hh * 0.11f), Color(0xFFC9CED8))
        } else {
            drawRoundRect(Brush.verticalGradient(0f to light(cover, 0.16f), 0.5f to cover, 1f to dark(cover, 0.4f), startY = u - hh / 2f, endY = u + hh / 2f), tl, sz, cr)
            drawRoundRect(Color(0xFF8C93A1), tl, sz, cr, alpha = 0.6f, style = Stroke(1f * dp))
            // deux barres d'aimant
            drawLine(Color(0xFF2E3038), Offset(v0 + 8f * dp, u - hh * 0.24f), Offset(v1 - 8f * dp, u - hh * 0.24f), strokeWidth = hh * 0.16f, cap = StrokeCap.Round)
            drawLine(Color(0xFF2E3038), Offset(v0 + 8f * dp, u + hh * 0.24f), Offset(v1 - 8f * dp, u + hh * 0.24f), strokeWidth = hh * 0.16f, cap = StrokeCap.Round)
            drawLine(Color.White, Offset(v0 + 10f * dp, u - hh * 0.29f), Offset(v1 - 10f * dp, u - hh * 0.29f), strokeWidth = 1f * dp, alpha = 0.22f)
        }
    }

    private fun DrawScope.saddles(u: Float, len: Float, base: Color) {
        val sp = if (g.n > 1) g.sBr[1] - g.sBr[0] else 30f * dp
        val sw = min(sp * 0.66f, 17f * dp)
        for (i in 0 until g.n) {
            val v = g.stringV(i, u)
            plate(v - sw / 2f, u - 3f * dp, v + sw / 2f, u + len, 2.5f * dp, Brush.horizontalGradient(0f to dark(base, 0.35f), 0.3f to light(base, 0.7f), 0.6f to base, 1f to dark(base, 0.45f), startX = v - sw / 2f, endX = v + sw / 2f), 1.5f)
            screw(v, u + len * 0.72f, min(2.6f * dp, sw * 0.2f), light(base, 0.2f))
        }
    }

    private fun DrawScope.hardware() {
        val b = g.bodyLen
        val uJ = g.uJoint
        val hw = g.w / 2f
        val cx = g.cx
        val n = g.n
        val hard = look.hardware
        val kr = min(min(0.058f * g.w, 24f * dp), b * 0.17f)
        val vL = g.sBr[0]
        val vR = g.sBr[n - 1]
        when (look.pickups) {
            GP_SINGLE3 -> {
                val hp = (0.105f * b).coerceIn(15f * dp, 25f * dp)
                singleCoil(uJ + 0.20f * b, hp, look.pickupColor, true)
                singleCoil(uJ + 0.40f * b, hp, look.pickupColor, true)
                singleCoil(uJ + 0.60f * b, hp, look.pickupColor, true)
                knob(cx + hw * 0.83f, uJ + 0.46f * b, kr, look.knob, false)
                knob(cx + hw * 0.78f, uJ + 0.83f * b, kr, look.knob, false)
                // sélecteur
                drawLine(Color(0xFF2A2A2E), Offset(cx - hw * 0.86f, uJ + 0.60f * b), Offset(cx - hw * 0.80f, uJ + 0.78f * b), strokeWidth = 5f * dp, cap = StrokeCap.Round, alpha = 0.8f)
                drawCircle(Brush.radialGradient(0f to Color.White, 1f to Color(0xFFCFC8BC), center = Offset(cx - hw * 0.845f, uJ + 0.655f * b), radius = 7f * dp), 6.5f * dp, Offset(cx - hw * 0.84f, uJ + 0.66f * b))
                plate(vL - 17f * dp, g.uBridge - 0.035f * b, vR + 17f * dp, g.uEnd + 7f * dp, 4f * dp, metal(hard, g.uBridge - 0.035f * b, g.uEnd + 7f * dp))
                saddles(g.uBridge, g.uEnd - g.uBridge - 2f * dp, hard)
            }
            GP_TELE -> {
                // micro manche chromé, micro chevalet dans sa plaque
                val hp = (0.10f * b).coerceIn(15f * dp, 24f * dp)
                val u1 = uJ + 0.20f * b
                val v0 = g.stringV(0, u1) - 12f * dp
                val v1 = g.stringV(n - 1, u1) + 12f * dp
                plate(v0, u1 - hp / 2f, v1, u1 + hp / 2f, hp / 2f, metal(hard, u1 - hp / 2f, u1 + hp / 2f))
                screw(v0 - 6f * dp, u1, 2.6f * dp, hard); screw(v1 + 6f * dp, u1, 2.6f * dp, hard)
                plate(vL - 20f * dp, uJ + 0.54f * b, vR + 20f * dp, g.uEnd + 9f * dp, 5f * dp, metal(hard, uJ + 0.54f * b, g.uEnd + 9f * dp))
                singleCoil(uJ + 0.64f * b, hp, look.pickupColor, true)
                saddles(g.uBridge, g.uEnd - g.uBridge - 2f * dp, Color(0xFFD9B36A))
                // plaque de contrôle
                if (rightSlot(cx + hw * 0.80f, g.uBridge, kr * 0.86f)) {
                    val pv = slotV
                    val pr = slotR * 0.93f
                    plate(pv - pr, uJ + 0.34f * b, pv + pr, g.l + 30f * dp, pr, Brush.horizontalGradient(0f to dark(hard, 0.3f), 0.35f to light(hard, 0.7f), 0.7f to hard, 1f to dark(hard, 0.4f), startX = pv - pr, endX = pv + pr))
                    knob(pv, uJ + 0.56f * b, kr * 0.86f, look.knob, false)
                    knob(pv, uJ + 0.88f * b, kr * 0.86f, look.knob, false)
                }
            }
            GP_HUM -> {
                val hh = (0.17f * b).coerceIn(26f * dp, 42f * dp)
                val chrome = look.body == GB_LP
                val ring = if (chrome) Color(0xFFF1E3C0) else Color(0xFF1B1B20)
                humbucker(uJ + 0.165f * b, hh, ring, look.pickupColor, chrome)
                humbucker(uJ + 0.545f * b, hh, ring, look.pickupColor, chrome)
                if (chrome) {
                    // chevalet et cordier
                    plate(vL - 15f * dp, g.uBridge - 5f * dp, vR + 15f * dp, g.uBridge + 6f * dp, 5f * dp, metal(hard, g.uBridge - 5f * dp, g.uBridge + 6f * dp))
                    for (i in 0 until n) drawLine(Color.Black, Offset(g.sBr[i], g.uBridge - 4f * dp), Offset(g.sBr[i], g.uBridge + 5f * dp), strokeWidth = 5f * dp, alpha = 0.25f)
                    plate(vL - 13f * dp, g.uEnd - 2f * dp, vR + 13f * dp, g.uEnd + 12f * dp, 7f * dp, metal(hard, g.uEnd - 2f * dp, g.uEnd + 12f * dp))
                    screw(vL - 24f * dp, g.uBridge, 4f * dp, hard); screw(vR + 24f * dp, g.uBridge, 4f * dp, hard)
                    knob(cx + hw * 0.84f, uJ + 0.46f * b, kr, look.knob, true)
                    knob(cx + hw * 0.78f, uJ + 0.83f * b, kr, look.knob, true)
                    // sélecteur sur l'épaule
                    val sv = cx - hw * 0.86f
                    val su = uJ + 0.10f * b
                    // rondelle crème, écrou chromé, levier fin et embout crème
                    drawCircle(Color.Black, 13f * dp, Offset(sv + g.shV * 2f * dp, su + g.shU * 2f * dp), alpha = 0.35f)
                    drawCircle(Brush.radialGradient(0f to Color(0xFFFBF1DA), 1f to Color(0xFFD9C79E), center = Offset(sv - 3f * dp * g.lv, su - 3f * dp), radius = 15f * dp), 12.5f * dp, Offset(sv, su))
                    drawCircle(Color(0xFF8A7650), 9.5f * dp, Offset(sv, su), alpha = 0.45f, style = Stroke(0.8f * dp))
                    drawCircle(metal(hard, su - 5f * dp, su + 5f * dp), 5f * dp, Offset(sv, su))
                    val tv = sv + 4f * dp
                    val tu = su + 13f * dp
                    drawLine(Color.Black, Offset(sv + g.shV * 2f * dp, su + g.shU * 2f * dp), Offset(tv + g.shV * 3f * dp, tu + g.shU * 3f * dp), strokeWidth = 2.6f * dp, cap = StrokeCap.Round, alpha = 0.35f)
                    drawLine(Color(0xFFC9CED8), Offset(sv, su), Offset(tv, tu), strokeWidth = 2.4f * dp, cap = StrokeCap.Round)
                    drawCircle(Color.Black, 4.8f * dp, Offset(tv + g.shV * 2f * dp, tu + g.shU * 2f * dp), alpha = 0.4f)
                    drawCircle(Brush.radialGradient(0f to Color.White, 0.6f to Color(0xFFF3E6C4), 1f to Color(0xFFB9A57A), center = Offset(tv - 1.5f * dp * g.lv, tu - 1.5f * dp), radius = 6f * dp), 4.6f * dp, Offset(tv, tu))
                } else {
                    // vibrato à blocage : plaque noire, pontets, molettes
                    plate(vL - 18f * dp, g.uBridge - 0.04f * b, vR + 18f * dp, g.uEnd + 12f * dp, 3f * dp, metal(hard, g.uBridge - 0.04f * b, g.uEnd + 12f * dp))
                    saddles(g.uBridge, g.uEnd - g.uBridge - 2f * dp, Color(0xFF5A5E6A))
                    for (i in 0 until n) screwless(g.stringV(i, g.uEnd + 6f * dp), g.uEnd + 6f * dp, 3.4f * dp)
                    knob(cx + hw * 0.82f, uJ + 0.62f * b, kr, look.knob, false)
                    // voyant
                    val lv = cx - hw * 0.84f
                    val lu = uJ + 0.50f * b
                    drawCircle(Brush.radialGradient(0f to Color(0xFFFF6A6A).copy(alpha = 0.7f), 1f to Color(0x00FF2A2A), center = Offset(lv, lu), radius = 13f * dp), 13f * dp, Offset(lv, lu))
                    drawCircle(Color(0xFFFF3B3B), 3.6f * dp, Offset(lv, lu))
                    drawCircle(Color.White, 1.2f * dp, Offset(lv - 1f * dp, lu - 1f * dp), alpha = 0.8f)
                }
            }
            GP_PBASS -> {
                val hp = (0.115f * b).coerceIn(18f * dp, 27f * dp)
                val nl = (n + 1) / 2
                val uA = uJ + 0.36f * b
                val uB2 = uJ + 0.50f * b
                halfCoil(0, nl - 1, uA, hp)
                if (n > nl) halfCoil(nl, n - 1, uB2, hp)
                plate(vL - 20f * dp, g.uBridge - 0.04f * b, vR + 20f * dp, g.uEnd + 12f * dp, 4f * dp, metal(hard, g.uBridge - 0.04f * b, g.uEnd + 12f * dp))
                saddles(g.uBridge, g.uEnd - g.uBridge, hard)
                if (rightSlot(cx + hw * 0.80f, g.uBridge, kr * 0.86f)) {
                    val pv = slotV
                    val pr = slotR * 0.93f
                    plate(pv - pr, uJ + 0.36f * b, pv + pr, g.l + 30f * dp, pr, Brush.horizontalGradient(0f to dark(hard, 0.3f), 0.35f to light(hard, 0.7f), 0.7f to hard, 1f to dark(hard, 0.4f), startX = pv - pr, endX = pv + pr))
                    knob(pv, uJ + 0.56f * b, kr * 0.86f, look.knob, false)
                    knob(pv, uJ + 0.88f * b, kr * 0.86f, look.knob, false)
                }
            }
            else -> {
                // chevalet de bois, sillet d'os, chevilles
                val hb = max(15f * dp, 0.105f * b)
                val v0 = vL - 30f * dp
                val v1 = vR + 30f * dp
                val u0 = g.uBridge - hb * 0.30f
                val wood = Color(0xFF3A2116)
                val cr = CornerRadius(hb * 0.5f, hb * 0.5f)
                drawRoundRect(Color.Black, Offset(v0 + g.shV * 3.5f * dp, u0 + g.shU * 3.5f * dp), Size(v1 - v0, hb), cr, alpha = 0.45f)
                drawRoundRect(Brush.verticalGradient(0f to light(wood, 0.28f), 0.2f to wood, 1f to dark(wood, 0.45f), startY = u0, endY = u0 + hb), Offset(v0, u0), Size(v1 - v0, hb), cr)
                drawRoundRect(Color.White, Offset(v0, u0), Size(v1 - v0, hb), cr, alpha = 0.22f, style = Stroke(1f * dp))
                drawLine(Color.Black, Offset(vL - 9f * dp, g.uBridge + 1.2f * dp), Offset(vR + 9f * dp, g.uBridge + 1.2f * dp), strokeWidth = 4.4f * dp, cap = StrokeCap.Round, alpha = 0.5f)
                drawLine(Color(0xFFFFF8E8), Offset(vL - 9f * dp, g.uBridge), Offset(vR + 9f * dp, g.uBridge), strokeWidth = 3.6f * dp, cap = StrokeCap.Round)
                for (i in 0 until n) {
                    val v = g.stringV(i, g.uEnd)
                    val u = min(g.uEnd, u0 + hb * 0.74f)
                    drawCircle(Color.Black, 4.2f * dp, Offset(v + g.shV * 1f * dp, u + g.shU * 1f * dp), alpha = 0.5f)
                    drawCircle(Brush.radialGradient(0f to Color.White, 1f to Color(0xFFD9CDB4), center = Offset(v + 1f * dp * g.lv, u - 1f * dp), radius = 4.4f * dp), 3.6f * dp, Offset(v, u))
                    drawCircle(Color(0xFF2A1A10), 1.1f * dp, Offset(v, u))
                }
            }
        }
    }

    private fun DrawScope.halfCoil(i0: Int, i1: Int, u: Float, hp: Float) {
        val v0 = g.stringV(i0, u) - 13f * dp
        val v1 = g.stringV(i1, u) + 13f * dp
        val c = look.pickupColor
        plate(v0, u - hp / 2f, v1, u + hp / 2f, 5f * dp, Brush.verticalGradient(0f to light(c, 0.22f), 0.4f to c, 1f to dark(c, 0.5f), startY = u - hp / 2f, endY = u + hp / 2f), 2.5f)
        for (i in i0..i1) {
            val v = g.stringV(i, u)
            screwless(v - 5.5f * dp, u, min(3.2f * dp, hp * 0.16f))
            screwless(v + 5.5f * dp, u, min(3.2f * dp, hp * 0.16f))
        }
    }

    private fun DrawScope.neck() {
        val cx = g.cx
        val uA = g.uNut
        val uB = g.uFbEnd
        clipRect(-g.w, uA + 2f * dp, g.w * 2f, g.l * 2f) { softShadow(neckWood, 6f * dp, 0.50f) }
        // le bois du manche dépasse à peine de la touche
        val wood = when {
            look.boardLight -> dark(look.board, 0.10f)
            look.body == GB_V -> Color(0xFF0E0E12)
            look.body == GB_UKE -> Color(0xFF8A4E1E)
            else -> Color(0xFF7A4526)
        }
        drawPath(neckWood, wood)
        drawPath(board, boardBrush)
        clipPath(board) {
            rs = 0xF00D + typeId.hashCode()
            // fil du bois
            val grain = if (look.boardLight) Color(0xFF8A5A1E) else Color(0xFF000000)
            for (k in 0 until 44) {
                val v0 = cx - g.wJoint / 2f + rnd() * g.wJoint
                val ph = rnd() * 6f
                val per = (90f + rnd() * 200f) * dp
                val amp = (1f + rnd() * 3f) * dp
                tmp.reset(); tmp.moveTo(v0, uA)
                var u = uA
                while (u <= uB + 20f * dp) { tmp.lineTo(v0 + sin((u - uA) / per + ph) * amp, u); u += 18f * dp }
                drawPath(tmp, grain, alpha = (if (look.boardLight) 0.07f else 0.13f) + rnd() * 0.10f, style = Stroke((0.6f + rnd() * 1.2f) * dp))
            }
            if (psyche) {
                // touche laquée : un voile irisé
                drawRect(Brush.verticalGradient(listOf(Color(0x33FF5FD0), Color(0x227A5CFF), Color(0x332CD6C8), Color(0x22FFE45C)), startY = uA, endY = uB), Offset(0f, uA), Size(g.w, uB - uA))
            }
            drawRect(boardEdge, Offset(0f, uA), Size(g.w, uB - uA))
        }
        // filets de bord du manche
        if (look.binding.alpha > 0f && look.body != GB_V && look.body != GB_UKE) {
            drawLine(look.binding, Offset(cx - g.neckHalf(uA) + 1.1f * dp, uA), Offset(cx - g.neckHalf(uB) + 1.1f * dp, uB), strokeWidth = 2.4f * dp)
            drawLine(look.binding, Offset(cx + g.neckHalf(uA) - 1.1f * dp, uA), Offset(cx + g.neckHalf(uB) - 1.1f * dp, uB), strokeWidth = 2.4f * dp)
        }
        inlays()
        // frettes : barrettes de métal, avec leur ombre et leur arête brillante
        val fw = (if (look.body == GB_V || look.body == GB_BASS) 3.8f else 3.2f) * dp
        for (r in 1..g.frets) {
            val u = g.fretU(r)
            val hv = g.neckHalf(u) - 0.8f * dp
            drawLine(Color.Black, Offset(cx - hv, u + fw * 0.75f), Offset(cx + hv, u + fw * 0.75f), strokeWidth = fw * 1.15f, alpha = if (look.boardLight) 0.28f else 0.50f)
            drawLine(Color(0xFF8A9099), Offset(cx - hv, u), Offset(cx + hv, u), strokeWidth = fw, cap = StrokeCap.Round)
            drawLine(Color(0xFFD9DDE4), Offset(cx - hv, u - fw * 0.10f), Offset(cx + hv, u - fw * 0.10f), strokeWidth = fw * 0.62f, cap = StrokeCap.Round)
            drawLine(Color.White, Offset(cx - hv + fw, u - fw * 0.26f), Offset(cx + hv - fw, u - fw * 0.26f), strokeWidth = fw * 0.26f, cap = StrokeCap.Round, alpha = 0.95f)
        }
        // sillet
        val nt = g.nutT
        val hn = g.neckHalf(uA)
        drawRect(Color.Black, Offset(cx - hn, uA - nt + 2f * dp), Size(hn * 2f, nt + 2.5f * dp), alpha = 0.45f)
        drawRoundRect(
            Brush.verticalGradient(0f to Color(0xFFFFFFFF), 0.3f to Color(0xFFFBF3DF), 0.8f to Color(0xFFE6D8B8), 1f to Color(0xFFB8A888), startY = uA - nt, endY = uA),
            Offset(cx - hn, uA - nt), Size(hn * 2f, nt), CornerRadius(2f * dp, 2f * dp)
        )
        for (i in 0 until g.n) drawLine(Color(0xFF4A3A28), Offset(g.sNut[i], uA - nt), Offset(g.sNut[i], uA), strokeWidth = g.thick[i] + 1.2f * dp, alpha = 0.55f)
    }

    private fun DrawScope.inlays() {
        val cx = g.cx
        val unspecified = look.inlayColor == Color.Unspecified
        for (r in 0 until g.frets) {
            var mark = r == DOUBLE_MARK
            for (m in FRET_MARKS) if (m == r) mark = true
            if (!mark) continue
            val u = g.fretU(r) + g.fretH / 2f
            val hv = g.neckHalf(u)
            val double = r == DOUBLE_MARK
            val rad = min(g.fretH * 0.24f, 9.5f * dp)
            val psyC = GuitarStringColors[(r / 2) % 6]
            when (look.inlay) {
                GI_BLOCK -> {
                    val bh = min(g.fretH * 0.56f, 26f * dp)
                    val bw = hv * (if (double) 1.5f else 1.2f)
                    tmp.reset()
                    tmp.moveTo(cx - bw / 2f, u - bh / 2f); tmp.lineTo(cx + bw / 2f, u - bh / 2f)
                    tmp.lineTo(cx + bw / 2f + 3f * dp, u + bh / 2f); tmp.lineTo(cx - bw / 2f - 3f * dp, u + bh / 2f); tmp.close()
                    drawPath(tmp, Color.Black, alpha = 0.5f, style = Stroke(2.4f * dp))
                    drawPath(tmp, pearl)
                    clipPath(tmp) {
                        // nacre : un bord sombre qui la creuse dans la touche, et un filet de lumière
                        drawPath(tmp, Color(0xFF6A5A48), alpha = 0.30f, style = Stroke(5f * dp))
                        drawLine(Color.White, Offset(cx - bw / 2f, u - bh / 2f + 1.6f * dp), Offset(cx + bw / 2f, u - bh / 2f + 1.6f * dp), strokeWidth = 1.4f * dp, alpha = 0.8f)
                    }
                }
                GI_FIN -> {
                    val bh = min(g.fretH * 0.62f, 28f * dp)
                    val bw = hv * 1.05f
                    tmp.reset()
                    tmp.moveTo(cx - bw / 2f, u + bh / 2f); tmp.lineTo(cx + bw / 2f, u + bh / 2f); tmp.lineTo(cx + bw / 2f, u - bh / 2f); tmp.close()
                    drawPath(tmp, Brush.linearGradient(listOf(Color(0xFFF4F7FB), Color(0xFF9BA6B8)), Offset(cx - bw / 2f, u - bh / 2f), Offset(cx + bw / 2f, u + bh / 2f)))
                    if (double) {
                        tmp.reset()
                        tmp.moveTo(cx - bw / 2f, u - bh / 2f); tmp.lineTo(cx - bw / 2f, u + bh * 0.05f); tmp.lineTo(cx + bw * 0.1f, u - bh / 2f); tmp.close()
                        drawPath(tmp, Color(0xFFE0252E))
                    }
                }
                GI_STAR -> {
                    val rr = min(g.fretH * 0.34f, 13f * dp)
                    if (double) { star(cx - hv * 0.46f, u, rr, look.inlayColor); star(cx + hv * 0.46f, u, rr, look.inlayColor) }
                    else star(cx, u, rr, look.inlayColor)
                }
                GI_DIAMOND -> {
                    val rr = min(g.fretH * 0.30f, 11f * dp)
                    if (double) { diamond(cx - hv * 0.46f, u, rr); diamond(cx + hv * 0.46f, u, rr) }
                    else diamond(cx, u, rr)
                }
                else -> {
                    val c = if (psyche) psyC else look.inlayColor
                    if (double) { dot(cx - hv * 0.46f, u, rad, unspecified && !psyche, c); dot(cx + hv * 0.46f, u, rad, unspecified && !psyche, c) }
                    else dot(cx, u, rad, unspecified && !psyche, c)
                }
            }
        }
    }

    private fun DrawScope.dot(v: Float, u: Float, r: Float, nacre: Boolean, c: Color) {
        drawCircle(Color.Black, r + 0.8f * dp, Offset(v, u), alpha = 0.35f)
        if (nacre) drawCircle(pearl, r, Offset(v, u))
        else drawCircle(Brush.radialGradient(0f to light(c, 0.45f), 1f to c, center = Offset(v - r * 0.3f, u - r * 0.3f), radius = r * 1.4f), r, Offset(v, u))
    }

    private fun DrawScope.diamond(v: Float, u: Float, r: Float) {
        tmp.reset()
        tmp.moveTo(v, u - r); tmp.lineTo(v + r * 0.72f, u); tmp.lineTo(v, u + r); tmp.lineTo(v - r * 0.72f, u); tmp.close()
        drawPath(tmp, Color.Black, alpha = 0.35f, style = Stroke(1.6f * dp))
        drawPath(tmp, pearl)
    }

    private fun DrawScope.star(v: Float, u: Float, r: Float, c: Color) {
        translate(v, u) {
            scale(r, Offset.Zero) {
                drawPath(star5, dark(c, 0.35f), alpha = 0.5f, style = Stroke(0.22f, join = StrokeJoin.Round))
                drawPath(star5, c)
            }
            drawCircle(Color.White, r * 0.16f, Offset(-r * 0.22f, -r * 0.22f), alpha = 0.7f)
        }
    }

    private fun DrawScope.headstock() {
        val cx = g.cx
        val n = g.n
        val u0 = g.uNut - g.nutT
        val hh = min(g.wNut / 2f + 0.075f * g.w, g.w / 2f - 22f * dp)
        val hard = look.hardware
        val pearlBtn = look.body == GB_ACOUSTIC || look.body == GB_UKE
        // boutons des mécaniques : ils dépassent de chaque côté, sous la tête
        val nl = (n + 1) / 2
        for (i in 0 until n) {
            val left = i < nl
            val u = g.postU[i]
            val edge = if (left) cx - hh * 1.01f else cx + hh * 1.01f
            val dir = if (left) -1f else 1f
            drawLine(Color.Black, Offset(g.postV[i], u + 1.5f * dp), Offset(edge + dir * 8f * dp, u + 1.5f * dp), strokeWidth = 4.2f * dp, alpha = 0.4f)
            drawLine(metalFlat(hard), Offset(g.postV[i], u), Offset(edge + dir * 8f * dp, u), strokeWidth = 3.4f * dp)
            val bw = 14f * dp
            val bh = min(17f * dp, (g.headLen - g.nutT) * 0.22f)
            val v0 = if (left) edge - 6f * dp - bw else edge + 6f * dp
            val base = if (pearlBtn) Color(0xFFF4ECD8) else hard
            drawRoundRect(Color.Black, Offset(v0 + g.shV * 2f * dp, u - bh / 2f + g.shU * 2f * dp), Size(bw, bh), CornerRadius(6f * dp, 6f * dp), alpha = 0.45f)
            drawRoundRect(if (pearlBtn) Brush.verticalGradient(0f to Color.White, 0.5f to base, 1f to dark(base, 0.3f), startY = u - bh / 2f, endY = u + bh / 2f) else metal(base, u - bh / 2f, u + bh / 2f), Offset(v0, u - bh / 2f), Size(bw, bh), CornerRadius(6f * dp, 6f * dp))
            drawRoundRect(Color.White, Offset(v0, u - bh / 2f), Size(bw, bh), CornerRadius(6f * dp, 6f * dp), alpha = 0.4f, style = Stroke(0.9f * dp))
        }
        softShadow(head, 6f * dp, 0.5f)
        drawPath(head, headBrush)
        clipPath(head) {
            if (psyche) {
                rs = 0xA11CE
                for (k in 0 until 8) translate(rnd() * g.w, rnd() * g.uNut) { scale((22f + rnd() * 30f) * dp, Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = 0.5f, colorFilter = tints[k % 6]) } }
            } else if (look.boardLight || look.body == GB_UKE) {
                rs = 0xD00D
                for (k in 0 until 14) {
                    val v0 = cx - hh + rnd() * hh * 2f
                    drawLine(Color(0xFF7A4A12), Offset(v0, -30f * dp), Offset(v0 + (rnd() - 0.5f) * 10f * dp, u0), strokeWidth = (0.7f + rnd()) * dp, alpha = 0.08f + rnd() * 0.10f)
                }
            }
            // reflet du vernis et arête
            rotate(-24f, Offset(cx, u0)) {
                drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.16f), 1f to Color.Transparent, startX = cx - hh * 0.7f, endX = cx + hh * 0.2f), Offset(cx - hh * 0.7f, -g.l), Size(hh * 0.9f, g.l * 2f))
            }
            if (look.binding.alpha > 0f && look.body != GB_UKE) {
                drawPath(head, Color.Black, alpha = 0.4f, style = Stroke(9f * dp))
                drawPath(head, look.binding, style = Stroke(5f * dp))
            } else {
                drawPath(head, Color.Black, alpha = 0.25f, style = Stroke(10f * dp))
                drawPath(head, Color.White, alpha = 0.40f, style = Stroke(2.2f * dp))
            }
        }
    }

    /** Axes des mécaniques (par-dessus tout le reste de la tête). */
    private fun DrawScope.posts() {
        val hard = look.hardware
        for (i in 0 until g.n) {
            val c = Offset(g.postV[i], g.postU[i])
            val r = 5.2f * dp
            drawCircle(Color.Black, r * 1.75f, Offset(c.x + g.shV * 1.6f * dp, c.y + g.shU * 1.6f * dp), alpha = 0.40f)
            drawCircle(Brush.radialGradient(0f to light(hard, 0.7f), 0.7f to hard, 1f to dark(hard, 0.5f), center = c, radius = r * 1.7f), r * 1.6f, c)
            drawCircle(Color.Black, r * 1.6f, c, alpha = 0.3f, style = Stroke(0.8f * dp))
            drawCircle(Brush.radialGradient(0f to Color.White, 0.5f to light(hard, 0.3f), 1f to dark(hard, 0.45f), center = Offset(c.x + r * 0.3f * g.lv, c.y - r * 0.3f), radius = r * 1.3f), r, c)
        }
    }

    private fun metalFlat(base: Color): Color = light(base, 0.15f)

    // -----------------------------------------------------------------------------------------
    // Calque 4 : cordes, lumières, effets
    // -----------------------------------------------------------------------------------------

    fun DrawScope.drawLive(fx: GuitarFx) {
        inst {
            val n = g.n
            val sp = if (n > 1) g.sBr[1] - g.sBr[0] else 40f * dp

            // 1. cases tenues : la case s'allume sous la corde
            for (s in 0 until GUITAR_MAX_FINGERS) {
                val a = fx.fAlpha[s]
                if (a <= 0f) continue
                val col = fx.fCol[s]
                if (fx.fZone[s] >= g.frets) {
                    // sur la caisse : halo du médiator
                    translate(fx.fV[s], fx.fU[s]) { scale(30f * dp, Offset.Zero) { drawCircle(cellGlow, 1f, Offset.Zero, alpha = a * 0.55f, colorFilter = accentTint, blendMode = BlendMode.Plus) } }
                    continue
                }
                val uc = g.fretU(fx.fZone[s]) + g.fretH / 2f
                translate(g.stringV(col, uc), uc) {
                    scale(sp * 0.92f, g.fretH * 0.80f, Offset.Zero) { drawCircle(cellGlow, 1f, Offset.Zero, alpha = a * 0.85f, colorFilter = tints[col % 6], blendMode = BlendMode.Plus) }
                }
            }

            // 2. cordes
            for (i in 0 until n) strings(fx, i)

            // 3. plots des micros : ils s'allument avec la corde
            if (poleRows > 0) for (i in 0 until n) {
                val e = fx.amp[i] / g.ampMax[i]
                if (e < 0.04f) continue
                for (k in 0 until poleRows) {
                    val u = poleU[k * 6 + i]
                    if (u < 0f) continue
                    translate(g.stringV(i, u), u) { scale(10f * dp, Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = min(1f, e) * 0.75f, colorFilter = tints[i % 6], blendMode = BlendMode.Plus) } }
                }
            }

            // 4. pastilles des doigts, posées sur la corde
            for (s in 0 until GUITAR_MAX_FINGERS) {
                val a = fx.fAlpha[s]
                if (a <= 0f || fx.fZone[s] >= g.frets) continue
                val col = fx.fCol[s]
                val uc = g.fretU(fx.fZone[s]) + g.fretH / 2f
                val rb = min(min(g.fretH * 0.36f, sp * 0.34f), 16f * dp) * fx.fPop[s]
                val v = g.stringV(col, uc)
                drawCircle(Color.Black, rb * 1.05f, Offset(v + g.shV * 2.5f * dp, uc + g.shU * 2.5f * dp), alpha = 0.40f * a)
                translate(v, uc) {
                    scale(rb, Offset.Zero) {
                        drawCircle(beadBrush[col % 6]!!, 1f, Offset.Zero, alpha = a)
                        drawCircle(Color.White, 1f, Offset.Zero, alpha = 0.55f * a, style = ringThin)
                        drawCircle(Color.White, 0.20f, Offset(0.34f * g.lv, -0.38f), alpha = 0.85f * a)
                    }
                }
            }

            // 5. traînée du médiator
            for (s in 0 until GUITAR_MAX_FINGERS) {
                val base = s * GUITAR_TRAIL
                var k = fx.trHead[s]
                for (j in 0 until GUITAR_TRAIL - 1) {
                    val a = base + k
                    val pk = (k + GUITAR_TRAIL - 1) % GUITAR_TRAIL
                    val p = base + pk
                    val t = fx.trAge[a] / GUITAR_TRAIL_S
                    if (t >= 1f || fx.trBreak[a] || fx.trAge[p] >= GUITAR_TRAIL_S) break
                    val f = 1f - t
                    drawLine(look.accent, Offset(fx.trV[a], fx.trU[a]), Offset(fx.trV[p], fx.trU[p]), strokeWidth = (4f + 20f * f) * dp, cap = StrokeCap.Round, alpha = 0.30f * f, blendMode = BlendMode.Plus)
                    drawLine(Color.White, Offset(fx.trV[a], fx.trU[a]), Offset(fx.trV[p], fx.trU[p]), strokeWidth = (1.5f + 6f * f) * dp, cap = StrokeCap.Round, alpha = 0.75f * f)
                    k = pk
                }
            }

            // 6. ondes
            for (i in 0 until GUITAR_RINGS) {
                if (!fx.rOn[i] || fx.rAge[i] <= 0f) continue
                val t = fx.rAge[i] / fx.rLife[i]
                val e = 1f - (1f - t) * (1f - t)
                val c = if (fx.rCol[i] >= 6) Color.White else GuitarStringColors[fx.rCol[i]]
                translate(fx.rV[i], fx.rU[i]) {
                    scale(fx.rSize[i] * (0.15f + 0.85f * e), Offset.Zero) {
                        drawCircle(c, 1f, Offset.Zero, alpha = (1f - t) * (if (fx.rThick[i]) 0.50f else 0.55f), style = if (fx.rThick[i]) ringThick else ringThin, blendMode = BlendMode.Plus)
                    }
                }
            }

            // 7. éclairs le long des cordes
            if (fx.fxKind == GF_BOLTS) for (i in 0 until n) {
                val age = fx.bAge[i]
                if (age >= GUITAR_BOLT_S) continue
                bolt(fx, i, 1f - age / GUITAR_BOLT_S)
            }

            // 8. particules
            for (i in 0 until GUITAR_PARTS) {
                val kind = fx.pKind[i]
                if (kind < 0) continue
                val t = fx.pAge[i] / fx.pLife[i]
                val sz = fx.pSize[i]
                when (kind) {
                    0 -> {
                        val a = (if (t < 0.15f) t / 0.15f else 1f - (t - 0.15f) / 0.85f) * (0.65f + 0.35f * sin(fx.time * 9f + i))
                        translate(fx.pV[i], fx.pU[i]) {
                            scale(sz * 2.4f, Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = a * 0.6f, colorFilter = accentTint, blendMode = BlendMode.Plus) }
                            drawCircle(Color.White, sz * 0.32f, Offset.Zero, alpha = a)
                        }
                    }
                    1 -> {
                        val a = if (t < 0.1f) t / 0.1f else 1f - (t - 0.1f) / 0.9f
                        val c = if (fx.fxKind == GF_RIPPLES) GuitarStringColors[fx.pCol[i] % 6] else pastel[fx.pCol[i] % 6]
                        translate(fx.pV[i], fx.pU[i]) {
                            scale(sz * 1.7f, Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = a * 0.22f, colorFilter = accentTint, blendMode = BlendMode.Plus) }
                            rotate(fx.pRot[i], Offset.Zero) { scale(sz * (0.6f + 0.4f * sin(t * 3.1416f)), Offset.Zero) { drawPath(starPath, c, alpha = a) } }
                        }
                    }
                    2 -> {
                        val a = (if (t < 0.2f) t / 0.2f else 1f - (t - 0.2f) / 0.8f) * 0.30f
                        translate(fx.pV[i], fx.pU[i]) { scale(sz * (1f + 2.2f * t), Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = a, colorFilter = smokeTint, blendMode = BlendMode.Plus) } }
                    }
                    3 -> {
                        val a = 1f - t * t
                        val hot = if (fx.fxKind == GF_SPARKS) lerp(Color(0xFFFFF3C0), Color(0xFFFF5A1E), t) else lerp(Color.White, look.accent, t)
                        translate(fx.pV[i], fx.pU[i]) { scale(sz * 3.2f, Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = a * 0.5f, colorFilter = if (fx.fxKind == GF_SPARKS) tints[1] else accentTint, blendMode = BlendMode.Plus) } }
                        drawLine(hot, Offset(fx.pV[i], fx.pU[i]), Offset(fx.pV[i] - fx.pVv[i] * 0.028f, fx.pU[i] - fx.pVu[i] * 0.028f), strokeWidth = sz, cap = StrokeCap.Round, alpha = a)
                    }
                    else -> {
                        val a = if (t < 0.1f) t / 0.1f else 1f - (t - 0.1f) / 0.9f
                        translate(fx.pV[i], fx.pU[i]) {
                            rotate(fx.pRot[i], Offset.Zero) {
                                scale(sz * 0.62f * (0.55f + 0.45f * abs(cos(fx.pRot[i] * 0.03f))), sz, Offset.Zero) {
                                    drawPath(petalPath, petals[fx.pCol[i] % 4], alpha = a)
                                    drawLine(Color.White, Offset(0f, -0.7f), Offset(0f, 0.6f), strokeWidth = 0.08f, alpha = a * 0.5f)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // -----------------------------------------------------------------------------------------
    // Cordes
    // -----------------------------------------------------------------------------------------

    private fun stringEndU(): Float = if (acoustic) min(g.uEnd, g.uBridge + max(15f * dp, 0.105f * g.bodyLen) * 0.44f) else g.uEnd

    /** Calque des cordes au repos : toutes celles qui ne vibrent pas ([mask] : un bit par corde qui vibre). */
    fun DrawScope.drawStrings(mask: Int) {
        inst { for (i in 0 until g.n) if (mask and (1 shl i) == 0) restString(i) }
    }

    /** Une corde immobile, avec tout son détail (filage, reflet, ombre) : dessinée dans une texture. */
    private fun DrawScope.restString(i: Int) {
        val t = g.thick[i]
        val eU = stringEndU()
        val p = strPath[i]
        p.rewind()
        p.moveTo(g.postV[i], g.postU[i])
        p.lineTo(g.sNut[i], g.uNut - g.nutT * 0.5f)
        p.lineTo(g.sNut[i], g.uNut)
        p.lineTo(g.sBr[i], g.uBridge)
        p.lineTo(g.stringV(i, eU), eU)
        val base = if (g.wound[i]) look.wound else look.plain
        translate(g.shV * (2.2f * dp + t * 0.35f), g.shU * (2.2f * dp + t * 0.35f)) { drawPath(p, Color.Black, alpha = 0.36f, style = sShadow[i]!!) }
        if (look.nylon) {
            drawPath(p, Color(0xFF8A8F99), alpha = 0.55f, style = sBase[i]!!)
            drawPath(p, base, alpha = 0.82f, style = sMid[i]!!)
        } else {
            drawPath(p, dark(base, 0.55f), style = sBase[i]!!)
            drawPath(p, base, style = sMid[i]!!)
            if (g.wound[i]) drawPath(p, Color.Black, alpha = 0.20f, style = sWind[i]!!)
        }
        translate(g.lv * t * 0.17f, 0f) { drawPath(p, Color.White, alpha = if (g.wound[i]) 0.62f else 0.90f, style = sHi[i]!!) }
    }

    /**
     * Une corde qui vibre, du sillet au chevalet : à pleine force sous la case tenue, plus doucement au-dessus,
     * avec le flou de son enveloppe. Tracée en segments (pas de tracé à remplir).
     */
    private fun DrawScope.strings(fx: GuitarFx, i: Int) {
        val t = g.thick[i]
        val a = fx.amp[i]
        if (a <= 0f) return
        val nodeU = fx.nodeU[i].coerceIn(g.uNut, g.uBridge - 1f)
        val d = fx.sway(i)
        shapeWave(i, nodeU)
        // flou de la vibration : l'enveloppe du ventre
        envPath.rewind()
        envPath.moveTo(waveV[0], waveU[0])
        for (k in 1 until waveN) envPath.lineTo(waveV[k] + 1.1f * a * waveK[k], waveU[k])
        for (k in waveN - 2 downTo 1) envPath.lineTo(waveV[k] - 1.1f * a * waveK[k], waveU[k])
        envPath.close()
        val e = min(1f, a / g.ampMax[i])
        drawPath(envPath, if (look.nylon) Color.White else look.plain, alpha = 0.10f + 0.20f * e)
        val base = if (g.wound[i]) look.wound else look.plain
        val so = 2.2f * dp + t * 0.35f
        stringPass(i, d, g.shV * so, g.shU * so, Color.Black, 0.36f, t + 1.2f * dp)
        val fl = fx.flash[i]
        if (fl > 0.02f) wavePass(d, 0f, 0f, GuitarStringColors[i % 6], fl * 0.55f, t + 4.5f * dp, BlendMode.Plus)
        if (look.nylon) {
            stringPass(i, d, 0f, 0f, Color(0xFF8A8F99), 0.55f, t)
            stringPass(i, d, 0f, 0f, base, 0.82f, t * 0.62f)
        } else {
            stringPass(i, d, 0f, 0f, dark(base, 0.55f), 1f, t)
            stringPass(i, d, 0f, 0f, base, 1f, t * 0.62f)
        }
        stringPass(i, d, g.lv * t * 0.17f, 0f, Color.White, if (g.wound[i]) 0.62f else 0.90f, max(t * 0.24f, 0.9f * dp))
    }

    private val waveSin = FloatArray(WAVE_SEG + 1) { sin(it * 3.1415927f / WAVE_SEG) }

    // corde en cours de tracé : ses points du sillet au chevalet, et la part du mouvement que chacun reçoit
    private val waveU = FloatArray(2 * WAVE_SEG + 1)
    private val waveV = FloatArray(2 * WAVE_SEG + 1)
    private val waveK = FloatArray(2 * WAVE_SEG + 1)
    private var waveN = 0

    /**
     * Forme de la vibration : un grand ventre entre la case tenue ([nodeU]) et le chevalet, un plus petit entre le
     * sillet et la case. La case elle-même bouge un peu, pour que la corde vive d'un seul tenant.
     */
    private fun shapeWave(i: Int, nodeU: Float) {
        val above = nodeU - g.uNut
        // tout en haut du manche il ne reste qu'un petit bout de corde : son ventre rapetisse avec lui
        val part = min(1f, above / (0.30f * (g.uBridge - g.uNut)))
        val node = 0.26f * part
        var n = 0
        fun point(u: Float, k: Float) { waveU[n] = u; waveV[n] = g.stringV(i, u); waveK[n] = k; n++ }
        if (above > 1f) for (k in 0 until WAVE_SEG) {
            val x = k.toFloat() / WAVE_SEG
            point(g.uNut + above * x, node * x + 0.34f * part * waveSin[k])
        }
        for (k in 0..WAVE_SEG) {
            val x = k.toFloat() / WAVE_SEG
            point(nodeU + (g.uBridge - nodeU) * x, node * (1f - x) + (1f - node * 0.5f) * waveSin[k])
        }
        waveN = n
    }

    /** La corde entière, en une couleur : les deux bouts immobiles (tête, cordier) et la partie qui vibre. */
    private fun DrawScope.stringPass(i: Int, d: Float, ov: Float, ou: Float, c: Color, alpha: Float, width: Float) {
        val eU = stringEndU()
        val cap = capFor(alpha)
        drawLine(c, Offset(g.postV[i] + ov, g.postU[i] + ou), Offset(g.sNut[i] + ov, g.uNut - g.nutT * 0.5f + ou), strokeWidth = width, cap = cap, alpha = alpha)
        drawLine(c, Offset(g.sNut[i] + ov, g.uNut - g.nutT * 0.5f + ou), Offset(waveV[0] + ov, waveU[0] + ou), strokeWidth = width, cap = cap, alpha = alpha)
        drawLine(c, Offset(g.sBr[i] + ov, g.uBridge + ou), Offset(g.stringV(i, eU) + ov, eU + ou), strokeWidth = width, cap = cap, alpha = alpha)
        wavePass(d, ov, ou, c, alpha, width, BlendMode.SrcOver)
    }

    private fun DrawScope.wavePass(d: Float, ov: Float, ou: Float, c: Color, alpha: Float, width: Float, blend: BlendMode) {
        val cap = capFor(alpha)
        for (k in 1 until waveN) {
            drawLine(c, Offset(waveV[k - 1] + d * waveK[k - 1] + ov, waveU[k - 1] + ou), Offset(waveV[k] + d * waveK[k] + ov, waveU[k] + ou),
                strokeWidth = width, cap = cap, alpha = alpha, blendMode = blend)
        }
    }

    /** Une couleur translucide à bouts ronds marquerait chaque jonction d'un point plus foncé. */
    private fun capFor(alpha: Float) = if (alpha < 1f) StrokeCap.Butt else StrokeCap.Round

    private var boltSeed = 1

    private fun DrawScope.bolt(fx: GuitarFx, i: Int, k: Float) {
        boltSeed = boltSeed * 1103515245 + 12345 + i
        var s = boltSeed
        val u0 = fx.nodeU[i].coerceIn(g.uNut, g.uBridge)
        val u1 = g.uBridge
        val step = 20f * dp
        boltPath.rewind()
        boltPath.moveTo(g.stringV(i, u0), u0)
        var u = u0 + step
        while (u < u1) {
            s = s * 1664525 + 1013904223
            val j = (((s ushr 8) and 0xFFFF) / 65535f - 0.5f) * 20f * dp * k
            boltPath.lineTo(g.stringV(i, u) + j + fx.sway(i) * sin((u - u0) / (u1 - u0) * 3.1416f), u)
            u += step
        }
        boltPath.lineTo(g.sBr[i], u1)
        drawPath(boltPath, look.accent, alpha = 0.55f * k, style = boltGlow, blendMode = BlendMode.Plus)
        drawPath(boltPath, Color.White, alpha = 0.95f * k, style = boltCore)
    }
}
