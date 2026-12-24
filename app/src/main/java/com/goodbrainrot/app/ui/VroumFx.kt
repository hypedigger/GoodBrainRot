package com.goodbrainrot.app.ui

import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.goodbrainrot.app.R
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Vroum — habillage « jeu d'arcade » : police Rubik (OFL), messages en pastilles (contour épais, dégradé) rangés dans un
// bandeau sous le HUD, hors de la route, petit éclat d'impact derrière les takedowns, et zone de score qui encaisse les gros gains (comètes dorées
// qui filent vers le compteur, compteur qui roule et qui gonfle). Les « +N » flottants ne sont plus affichés.
// ===========================================================================

/** Police de tout l'écran Vroum (menus, compteurs, messages). */
internal val VROUM_FONT = FontFamily(
    Font(R.font.rubik_medium, FontWeight.Normal), Font(R.font.rubik_medium, FontWeight.Medium),
    Font(R.font.rubik_bold, FontWeight.SemiBold), Font(R.font.rubik_bold, FontWeight.Bold),
    Font(R.font.rubik_black, FontWeight.ExtraBold), Font(R.font.rubik_black, FontWeight.Black),
    Font(R.font.rubik_black_italic, FontWeight.Bold, FontStyle.Italic), Font(R.font.rubik_black_italic, FontWeight.Black, FontStyle.Italic),
)

private const val INK = 0xFF24103C.toInt()          // contour : violet nuit
private const val GAIN_BIG = 60                     // à partir de ce gain, des comètes partent vers le score

/** Bandeau des messages en pixels : centre horizontal [cx], haut [top] (juste sous le HUD), largeur maximale [maxW]. */
internal class VCalloutLane(val cx: Float, val top: Float, val maxW: Float)

internal class VroumFx(ctx: Context) {
    private val face: Typeface = ResourcesCompat.getFont(ctx, R.font.rubik_black_italic) ?: Typeface.DEFAULT_BOLD
    private val stroke = Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER; typeface = face; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; color = INK }
    private val fill = Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER; typeface = face; style = Paint.Style.FILL }
    private val shape = Paint().apply { isAntiAlias = true }
    /** dégradé des pastilles d'impact (hauteur 1, mis à l'échelle à l'emploi) */
    private val HOT = LinearGradient(0f, 0f, 0f, 1f, intArrayOf(0xFFFFB03A.toInt(), 0xFFFF7A1F.toInt(), 0xFFEF4A22.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    private val pick = arrayOfNulls<VText>(2)
    private val mtx = Matrix()
    // dégradés verticaux (clair en haut → couleur en bas), un par couleur de message, de hauteur 1 puis mis à l'échelle
    private val gradKeys = IntArray(12); private val grads = arrayOfNulls<LinearGradient>(12); private var gradN = 0

    // ---- score : valeur affichée (elle roule vers la vraie), « coup de poing » et lueur de la carte, comètes en vol
    var shown = 0f; private set
    var punch = 0f; private set
    var glow = 0f; private set
    private var target = 0f
    private var lastScore = 0
    private var lastNs = 0L
    private val cx = FloatArray(16); private val cy = FloatArray(16); private val ct = FloatArray(16); private val camt = FloatArray(16); private val cbend = FloatArray(16)
    private var seed = 1
    init { ct.fill(-1f) }      // −1 = case libre

    fun reset(score: Int = 0) { shown = score.toFloat(); target = shown; lastScore = score; punch = 0f; glow = 0f; ct.fill(-1f); lastNs = 0L }

    private fun gradFor(argb: Int): LinearGradient {
        for (i in 0 until gradN) if (gradKeys[i] == argb) return grads[i]!!
        val r = (argb shr 16) and 255; val g = (argb shr 8) and 255; val b = argb and 255
        fun mix(c: Int, k: Float) = (c + (255 - c) * k).toInt()
        val top = (0xFF shl 24) or (mix(r, 0.72f) shl 16) or (mix(g, 0.72f) shl 8) or mix(b, 0.72f)
        val bot = (0xFF shl 24) or ((r * 0.92f).toInt() shl 16) or ((g * 0.80f).toInt() shl 8) or (b * 0.80f).toInt()
        val sh = LinearGradient(0f, 0f, 0f, 1f, intArrayOf(top, argb or (0xFF shl 24), bot), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        if (gradN < gradKeys.size) { gradKeys[gradN] = argb; grads[gradN] = sh; gradN++ }
        return sh
    }

    /** À appeler une fois par image depuis le Canvas du jeu. [scoreAt] = centre de la carte de score (null : pas de comètes) ;
     *  [lane] = bandeau où poser les messages (null : aucun message). */
    fun draw(scope: DrawScope, g: VroumGame, scoreAt: Offset?, lane: VCalloutLane?) = with(scope) {
        val now = FramePacer.playTime()
        val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0f, 0.05f)
        lastNs = now
        val u = size.height / 100f
        val snap = g.textSnap

        // ---- gains de score : petits = le compteur avance ; gros = des comètes partent de l'action vers le compteur
        val d = g.score - lastScore
        if (d < 0) reset(g.score)
        else if (d > 0) {
            lastScore = g.score
            if (d >= GAIN_BIG && scoreAt != null) {
                var sx = size.width / 2f; var sy = size.height * 0.60f
                // (elles partent du bandeau des messages : elles ne traversent jamais la route)
                if (lane != null) { sx = lane.cx; sy = lane.top + 18f * density }
                else for (i in snap.indices.reversed()) { val t = snap[i]; if (t.gain > 0 && t.sx > -500f) { sx = t.sx; sy = t.sy; break } }
                val n = (2 + d / 90).coerceAtMost(7)
                var left = n
                for (i in ct.indices) {
                    if (left == 0) break
                    if (ct[i] >= 0f) continue
                    seed = seed * 1103515245 + 12345
                    val rnd = ((seed ushr 8) and 1023) / 1023f
                    cx[i] = sx + (rnd - 0.5f) * u * 9f; cy[i] = sy + (rnd - 0.5f) * u * 5f
                    ct[i] = 0.0001f - (n - left) * 0.045f                // départs échelonnés (valeur négative = attente)
                    if (ct[i] < 0f) ct[i] = -1f - (n - left) * 0.045f      // (codée sous −1 pour la distinguer d'une case libre)
                    camt[i] = d.toFloat() / n; cbend[i] = (rnd - 0.5f) * 2f
                    left--
                }
                if (left > 0) target += d.toFloat() * left / n       // plus de place : le reste est compté tout de suite
            } else { target += d; punch = max(punch, 0.22f) }
        }
        // comètes en vol
        if (scoreAt != null) for (i in ct.indices) {
            val t0 = ct[i]
            if (t0 == -1f) continue
            if (t0 < -1f) { ct[i] = if (t0 + dt >= -1f) 0.0001f else t0 + dt; continue }      // en attente de départ
            val t = t0 + dt / 0.42f
            if (t >= 1f) { ct[i] = -1f; target += camt[i]; punch = min(1f, punch + 0.55f); glow = 1f; continue }
            ct[i] = t
            val e = t * t * (3f - 2f * t)
            val mx = (cx[i] + scoreAt.x) / 2f + cbend[i] * u * 14f; val my = min(cy[i], scoreAt.y) - u * 6f
            for (k in 0 until 5) {                                        // tête + traînée
                val tt = (e - k * 0.05f).coerceAtLeast(0f); val it = 1f - tt
                val x = it * it * cx[i] + 2f * it * tt * mx + tt * tt * scoreAt.x
                val y = it * it * cy[i] + 2f * it * tt * my + tt * tt * scoreAt.y
                drawCircle(if (k == 0) Color.White else V_GOLD, u * (1.25f - k * 0.2f), Offset(x, y), alpha = 1f - k * 0.18f)
            }
        }
        // le compteur roule vers la vraie valeur, le coup de poing retombe
        val gap = target - shown
        shown = if (gap < 1.5f) target else shown + gap * min(1f, dt * 9f)
        punch = max(0f, punch - dt * 2.6f); glow = max(0f, glow - dt * 1.8f)
        // ---- BANDEAU DES MESSAGES (takedown, rebond, aspiration, frôlé, annonces…) : de petites pastilles posées dans le
        //      ciel, sous le HUD, au-dessus de l'horizon — JAMAIS sur la route où arrivent les dangers. UN SEUL à la fois
        //      (le plus récent), un même message ne s'empile pas (son compteur « ×n » monte
        //      sur place), une alerte passe toujours devant. Danger imminent ([VroumGame.threat]) : les récompenses pâlissent
        //      et rapetissent ; une pastille qui recouvre un danger à l'écran ([VroumGame.hazardBoxes]) devient presque invisible.
        if (snap.isEmpty() || lane == null) return@with
        // choix : une alerte d'abord, puis une annonce (embranchement, 500 m…), puis les messages du plus frais au plus ancien (âge = durée de vie max − vie restante :
        // un compteur « TAKEDOWN ×3 » relancé redevient le plus frais), sans doublon d'un même message
        var n = 0
        while (n < 1) {
            var best: VText? = null; var bestKey = Float.MAX_VALUE
            for (t in snap) {
                if (t.gain > 0 || t.life <= 0f || (n == 1 && (t === pick[0] || t.text.substringBefore(" ×") == pick[0]!!.text.substringBefore(" ×")))) continue
                val key = (VText.maxLife(t.kind) - t.life) + (if (t.kind == VText.WARNING) -100f else if (t.kind == VText.ANNOUNCE) -50f else 0f)
                if (key < bestKey) { bestKey = key; best = t }
            }
            if (best == null) break
            pick[n++] = best
        }
        val dp = density
        val bottom = if (g.horizonSy > 0f) g.horizonSy - 6f * dp else size.height * 0.40f
        val hz = g.hazardBoxes
        val threat = g.threat
        var y = lane.top
        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            for (slot in 0 until n) {
                val t = pick[slot]!!
                val impact = t.style == 1
                val warn = t.kind == VText.WARNING
                val calm = t.kind == VText.FEEDBACK || t.kind == VText.OUCH
                var ts = dp * (if (impact) 29f else if (calm) 24f else 26f)
                fill.textSize = ts
                var hw = fill.measureText(t.text) / 2f
                val padH = ts * 0.55f; val padV = ts * 0.22f
                if (hw * 2f + padH * 2f > lane.maxW) { val k = lane.maxW / (hw * 2f + padH * 2f); ts *= k; fill.textSize = ts; hw *= k }
                val pillH = ts * 1.08f + padV * 2f
                val base = y + padV + ts * 0.86f                              // ligne de base du texte
                val cy = y + pillH / 2f
                var a = (t.life / 0.2f).coerceIn(0f, 1f)
                var sc = 1f + 0.22f * t.pop * t.pop
                if (calm) { a *= 1f - 0.65f * threat; sc *= 1f - 0.15f * threat; if (threat > 0.3f) sc = min(sc, 1f) }
                val x0 = lane.cx - hw - padH; val x1 = lane.cx + hw + padH
                if (!warn) {
                    // une pastille qui recouvre un danger à l'écran s'efface presque entièrement
                    var k = 0
                    val m = 6f * dp
                    while (k + 3 < hz.size) {
                        if (x0 < hz[k + 2] + m && x1 > hz[k] - m && y < hz[k + 3] + m && y + pillH > hz[k + 1] - m) { a *= 0.22f; break }
                        k += 4
                    }
                }
                y += pillH + 5f * dp
                if (a < 0.02f) continue
                val alpha = (a * 255).toInt()
                nc.save()
                if (impact) nc.rotate(-4f, lane.cx, cy)
                nc.scale(sc, sc, lane.cx, cy)
                if (impact && t.pop > 0.02f) {                             // il claque : une couronne de traits qui s'ouvre et disparaît
                    val o = 1f - t.pop; val rx = hw + padH; val ry = pillH * 0.5f
                    shape.style = Paint.Style.STROKE; shape.strokeCap = Paint.Cap.ROUND; shape.strokeWidth = 4f * dp * (0.4f + 0.6f * t.pop)
                    shape.color = 0xFFFFD45E.toInt(); shape.alpha = (alpha * min(1f, t.pop * 1.6f)).toInt()
                    for (q in 0 until 16) { val ang = (q + 0.5f) * 6.2832f / 16f; val k0 = 1.10f + 0.28f * o; val r0 = 6f * dp + 14f * dp * o; val r1 = r0 + (if (q % 2 == 0) 15f else 9f) * dp * (0.35f + 0.65f * t.pop)
                        val ex = lane.cx + cos(ang) * rx * k0; val ey = cy + sin(ang) * ry * k0
                        nc.drawLine(ex + cos(ang) * r0, ey + sin(ang) * r0, ex + cos(ang) * r1, ey + sin(ang) * r1, shape) }
                    shape.strokeCap = Paint.Cap.BUTT
                }
                // un gros coup : pastille orange pleine, écrite en blanc ; une alerte : pastille rouge ; une annonce : pastille
                // nuit ; les petites réussites : le mot seul, cerné, sans fond (le ciel reste visible)
                val col = (if (impact || warn) Color.White else t.color).toArgb()
                val yb = y - 5f * dp; val ya = yb - pillH
                if (impact || !calm) {
                    shape.style = Paint.Style.FILL
                    if (impact) { mtx.reset(); mtx.setScale(1f, pillH); mtx.postTranslate(0f, ya); HOT.setLocalMatrix(mtx); shape.shader = HOT; shape.alpha = alpha }
                    else { shape.color = if (warn) 0xFFD32F2F.toInt() else INK; shape.alpha = (alpha * (if (warn) 0.94f else 0.78f)).toInt() }
                    nc.drawRoundRect(x0, ya, x1, yb, pillH / 2f, pillH / 2f, shape); shape.shader = null
                    shape.style = Paint.Style.STROKE; shape.strokeWidth = 2.5f * dp; shape.color = if (impact || warn) 0xFFFFFFFF.toInt() else col; shape.alpha = (alpha * 0.9f).toInt()
                    nc.drawRoundRect(x0, ya, x1, yb, pillH / 2f, pillH / 2f, shape)
                }
                stroke.textSize = ts; stroke.strokeWidth = ts * (if (calm && !impact) 0.26f else 0.16f); stroke.alpha = alpha
                nc.drawText(t.text, lane.cx, base, stroke)
                val sh = gradFor(col)
                mtx.reset(); mtx.setScale(1f, ts * 0.86f); mtx.postTranslate(0f, base - ts * 0.80f); sh.setLocalMatrix(mtx)
                fill.shader = sh; fill.alpha = alpha
                nc.drawText(t.text, lane.cx, base, fill)
                fill.shader = null
                nc.restore()
            }
        }
    }
}
