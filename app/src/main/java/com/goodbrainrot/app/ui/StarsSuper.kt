package com.goodbrainrot.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Pluie d'étoiles — la SUPER ÉTOILE : la grande sœur arc-en-ciel des autres, même forme dodue, même cire,
// même contour ([CrayonKit.rainbowStar]). Elle se balance, fait un tour sur elle-même de temps en temps,
// devant des rayons de craie qui tournent, et traîne une queue de comète et deux anneaux d'étincelles qui
// passent derrière puis devant elle.
// Au toucher : elle se contracte, s'emballe et blanchit (le reste du ciel ralentit), puis vole en éclats —
// une gerbe de petites étoiles et de copeaux de cire de toutes les couleurs part en tournoyant, une onde arc-en-ciel balaie l'écran et fait éclater les
// autres étoiles sur son passage, une pluie d'étincelles retombe, et dix-huit petites étoiles filent une à
// une vers le score.
// Tout est dessiné dans le Canvas, sans allocation par image.
// ===========================================================================

/** Horloge commune (secondes) : l'étoile en vol et son éclatement tournent au même rythme, sans à-coup au toucher. */
internal object SuperStarClock {
    private val t0 = FramePacer.playTime()
    fun now(): Float = ((FramePacer.playTime() - t0) / 1_000_000L) / 1000f
}

/**
 * Lien entre le terrain et la super étoile : où sont les étoiles en vol (remplis par chaque emplacement), le ralenti
 * du ciel pendant l'élan.
 */
internal class StarField(val n: Int) {
    val cx = FloatArray(n); val cy = FloatArray(n); val size = FloatArray(n)
    val variant = IntArray(n); val live = BooleanArray(n)
    /** Vitesse de chute des étoiles (1 = normale). */
    var timeScale = 1f
}

/** Pinceaux, dégradés et tracés de la super étoile, créés une fois. */
internal class SuperStarGfx {
    val ang = FloatArray(3)
    private val pic = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    /** Pose une image centrée, large de [w], tournée de [deg], aplatie en largeur par [flip] (tour sur elle-même). */
    fun sprite(c: Canvas, img: ImageBitmap?, x: Float, y: Float, w: Float, deg: Float, flip: Float, alpha: Float) {
        if (img == null || w <= 1f || alpha <= 0.004f) return
        val k = w / img.width
        pic.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.scale(flip, 1f); c.rotate(deg); c.scale(k, k)
        c.drawBitmap(img.asAndroidBitmap(), -img.width / 2f, -img.height / 2f, pic); c.restore()
    }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = 0xFFFFFFFF.toInt() }
    private val add = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val solid = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    // bandes de l'onde, de l'extérieur vers l'intérieur
    private val bands = intArrayOf(0xFFFF5C8D.toInt(), 0xFFFF9A3D.toInt(), 0xFFFFE04A.toInt(), 0xFF5DEB9A.toInt(), 0xFF4FD4FF.toInt(), 0xFFB07CFF.toInt())
    private val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0x00100630, 0x00100630, 0xFF100630.toInt()), floatArrayOf(0f, 0.16f, 1f), Shader.TileMode.CLAMP)
    }
    val glowWhite: Shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xFFFFFFFF.toInt(), 0x80FFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.38f, 1f), Shader.TileMode.CLAMP)
    val glowWarm: Shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xFFFFF6C8.toInt(), 0x70FFD86A, 0x00FFC84A), floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)
    val glowPink: Shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xFFFFC8F0.toInt(), 0x66FF8AD8, 0x00C97CFF), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
    /** Étincelle à quatre branches, rayon 1. */
    private val sparkPath = Path().apply {
        for (k in 0 until 8) {
            val a = k * PI / 4; val rr = if (k % 2 == 0) 1f else 0.17f
            val x = (rr * cos(a)).toFloat(); val y = (rr * sin(a)).toFloat()
            if (k == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    /** Rayon de lumière : pointe en (1, 0), base de largeur 2 à l'origine. */
    private val rayPath = Path().apply { moveTo(0f, -1f); lineTo(1f, 0f); lineTo(0f, 1f); close() }
    /** Petite étoile dodue à cinq branches, rayon 1. */
    private val miniPath = Path().apply {
        for (k in 0 until 10) {
            val a = -PI / 2 + k * PI / 5; val rr = if (k % 2 == 0) 1f else 0.52f
            val x = (rr * cos(a)).toFloat(); val y = (rr * sin(a)).toFloat()
            if (k == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    /** Halo rond en lumière ajoutée. */
    fun glow(c: Canvas, x: Float, y: Float, r: Float, shader: Shader, alpha: Float) {
        if (r <= 0.5f || alpha <= 0.004f) return
        add.shader = shader; add.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.scale(r, r); c.drawCircle(0f, 0f, 1f, add); c.restore()
    }
    /** Étincelle à quatre branches ([additive] = lumière ajoutée). */
    fun spark(c: Canvas, x: Float, y: Float, r: Float, deg: Float, color: Int, alpha: Float, additive: Boolean) {
        if (r <= 0.6f || alpha <= 0.004f) return
        val p = if (additive) add else solid
        p.shader = null; p.color = color; p.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.rotate(deg); c.scale(r, r); c.drawPath(sparkPath, p); c.restore()
    }
    /** Rayon de lumière partant de (x, y), d'angle [deg], long de [len], large de [wid] à la base. */
    fun ray(c: Canvas, x: Float, y: Float, deg: Float, len: Float, wid: Float, shader: Shader, alpha: Float) {
        if (len <= 1f || alpha <= 0.004f) return
        add.shader = shader; add.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.rotate(deg); c.scale(len, wid); c.drawPath(rayPath, add); c.restore()
    }
    /** Onde de choc : anneau arc-en-ciel de rayon [r], d'épaisseur totale [w] (six bandes concentriques). */
    fun rainbowRing(c: Canvas, x: Float, y: Float, r: Float, w: Float, alpha: Float) {
        if (r <= 1f || alpha <= 0.004f) return
        val bw = w / bands.size
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        ring.strokeWidth = bw * 1.06f
        for (i in bands.indices) {
            val rr = r - (i - 2.5f) * bw
            if (rr <= bw) continue
            ring.color = bands[i]; ring.alpha = a
            c.drawCircle(x, y, rr, ring)
        }
    }
    fun whiteRing(c: Canvas, x: Float, y: Float, r: Float, w: Float, alpha: Float) {
        if (r <= 1f || alpha <= 0.004f) return
        edge.strokeWidth = w; edge.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.drawCircle(x, y, r, edge)
    }
    /** Pénombre autour du point (x, y) : le regard se pose sur l'étoile. */
    fun vignette(c: Canvas, x: Float, y: Float, r: Float, alpha: Float) {
        if (alpha <= 0.004f) return
        vig.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.scale(r, r); c.drawCircle(0f, 0f, 1f, vig); c.restore()
    }
    fun flash(c: Canvas, w: Float, h: Float, alpha: Float) {
        if (alpha <= 0.004f) return
        solid.shader = null; solid.color = 0xFFFFFFFF.toInt(); solid.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.drawRect(0f, 0f, w, h, solid)
    }
    /** Petite étoile d'or (celles qui filent vers le score). */
    fun mini(c: Canvas, x: Float, y: Float, r: Float, deg: Float, alpha: Float) {
        if (r <= 0.6f || alpha <= 0.004f) return
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.rotate(deg); c.scale(r, r)
        solid.shader = null
        solid.color = STAR_INK; solid.alpha = a; c.save(); c.scale(1.28f, 1.28f); c.drawPath(miniPath, solid); c.restore()
        solid.color = 0xFFFFD23F.toInt(); solid.alpha = a; c.drawPath(miniPath, solid)
        solid.color = 0xFFFFF6C0.toInt(); solid.alpha = a; c.save(); c.translate(-0.10f, -0.14f); c.scale(0.50f, 0.50f); c.drawPath(miniPath, solid); c.restore()
        c.restore()
    }
}

/** Balancement de l'étoile en vol à l'instant [t] : elle penche, se redresse, et fait un tour complet de temps en temps. */
private fun superStarAngles(t: Float, out: FloatArray) {
    val cyc = t / 3.4f; val ph = (cyc - floor(cyc)) * 3.4f
    val flip = if (ph < 0.95f) { val u = ph / 0.95f; (u * u * (3f - 2f * u)) * (2f * PI.toFloat()) } else 0f
    out[0] = 0.62f * sin(t * 1.9f) + flip; out[1] = 0.30f * sin(t * 1.35f + 1f); out[2] = 0.20f * sin(t * 1.05f + 0.4f)
}

/** Rayon de l'étoile, en fraction de la taille de son emplacement. */
private const val STAR_R = 0.44f
/** Largeur de l'image [StarArt.superStar], en rayons de l'étoile. */
internal const val SUPER_W = 2.2f

private fun easeOut3(x: Float): Float { val k = 1f - x.coerceIn(0f, 1f); return 1f - k * k * k }
private fun smooth(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }

/** Deux anneaux d'étincelles autour de l'étoile ; [front] = la moitié qui passe devant elle. */
private fun drawOrbits(c: Canvas, g: SuperStarGfx, cx: Float, cy: Float, size: Float, t: Float, front: Boolean, k: Float) {
    for (j in 0..1) {
        val tilt = if (j == 0) -0.50f else 0.62f
        val dir = if (j == 0) 1f else -1f
        val ct = cos(tilt); val st = sin(tilt)
        for (i in 0 until 3) {
            for (m in 3 downTo 0) {
                val th = (t * 2.5f + j * 1.3f) * dir + i * 2.0944f - m * 0.15f * dir
                val z = sin(th)
                if ((z >= 0f) != front) continue
                val ax = cos(th) * size * 0.62f; val ay = z * size * 0.62f * 0.30f
                val x = cx + ax * ct - ay * st; val y = cy + ax * st + ay * ct
                val r = size * 0.058f * (1f + 0.35f * z) * (1f - m * 0.22f) * k
                if (m == 0) {
                    g.glow(c, x, y, r * 1.8f, g.glowWhite, 0.30f * k)
                    g.spark(c, x, y, r, t * 140f * dir, if (j == 0) 0xFFFFF3B0.toInt() else 0xFFC8F4FF.toInt(), 1f, false)
                } else g.glow(c, x, y, r * 1.3f, if (j == 0) g.glowWarm else g.glowWhite, 0.30f - m * 0.07f)
            }
        }
    }
}

/** L'étoile en vol : traîne de comète, rayons de craie, halo, anneaux d'étincelles, l'étoile elle-même, éclats sur ses pointes. */
internal fun drawSuperStarIdle(c: Canvas, g: SuperStarGfx, art: StarArt, cx: Float, cy: Float, size: Float, t: Float, age: Float, dp: Float) {
    // elle arrive en gonflant, avec un petit rebond
    val a = (age / 0.55f).coerceIn(0f, 1f)
    val appear = if (a >= 1f) 1f else 1f - exp(-6f * a) * cos(a * 10f)
    val beat = 1f + 0.035f * sin(t * 4.2f)
    val r = size * STAR_R * appear * beat
    // traîne : elle tombe, la queue reste au-dessus d'elle
    g.ray(c, cx, cy, -90f, size * 2.1f, size * 0.34f, g.glowPink, 0.42f * appear)
    g.ray(c, cx, cy, -90f, size * 1.55f, size * 0.15f, g.glowWhite, 0.36f * appear)
    for (k in 0 until 9) {
        val f = t * 0.85f + k / 9f; val ph = f - floor(f)
        val x = cx + sin(k * 2.4f + ph * 3.2f) * size * 0.20f * (1f - ph * 0.6f); val y = cy - size * (0.30f + 1.55f * ph)
        val tw = 0.55f + 0.45f * sin(t * 13f + k * 1.7f)
        g.spark(c, x, y, size * 0.075f * (1f - ph) * tw * appear, k * 40f + t * 60f, if (k % 3 == 0) 0xFFFFE08A.toInt() else if (k % 3 == 1) 0xFFFFFFFF.toInt() else 0xFFFFB8EC.toInt(), 1f - ph, true)
    }
    // rayons de craie qui tournent lentement derrière elle (ceux de l'écran de fin)
    g.sprite(c, art.rays, cx, cy, size * (1.95f + 0.08f * sin(t * 2.6f)) * appear, t * 20f, 1f, 0.85f)
    // (lueur mesurée : l'étoile de cire reste le dessin, sa lumière ne l'efface pas)
    g.glow(c, cx, cy, size * (0.92f + 0.05f * sin(t * 4.2f)) * appear, g.glowPink, 0.34f)
    g.glow(c, cx, cy, size * 0.62f * appear, g.glowWarm, 0.40f)
    drawOrbits(c, g, cx, cy, size, t, false, appear)
    superStarAngles(t, g.ang)
    val flip = cos(g.ang[0]); val roll = g.ang[2]
    g.sprite(c, art.superStar[((t * 5f).toInt()) and 1] ?: art.superStar[0], cx, cy, r * SUPER_W, roll * 57.3f, if (abs(flip) < 0.06f) 0.06f else flip, 1f)
    // éclats de lumière sur les pointes, à tour de rôle
    for (i in 0 until 5) {
        var tw = max(0f, sin(t * 3.3f + i * 1.9f)); tw *= tw; tw *= tw; tw *= tw
        if (tw > 0.02f) {
            val an = roll + i * 1.2566f - 1.5708f
            val px = cx + cos(an) * r * flip; val py = cy + sin(an) * r
            g.glow(c, px, py, size * 0.14f * tw, g.glowWhite, 0.8f * tw)
            g.spark(c, px, py, size * 0.18f * tw, t * 30f, 0xFFFFFFFF.toInt(), tw, true)
        }
    }
    drawOrbits(c, g, cx, cy, size, t, true, appear)
}

/**
 * L'éclatement de la super étoile, du toucher jusqu'à la dernière étincelle. Tout est tiré au sort une fois, au
 * toucher ; le dessin ne fait ensuite que lire ces tableaux.
 */
internal class SuperStarBurst {
    companion object {
        const val T_ANT = 0.33f          // élan avant l'explosion (calé sur la montée du jingle)
        const val DUR = 2.50f
        const val N_DUST = 96
        const val N_COMET = 18           // une petite étoile par point de bonus
        const val N_RAY = 12
        const val N_BIT = 44
        private const val WAVE_S = 0.85f
        private val DUST_COL = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFE98A.toInt(), 0xFFFFB0E0.toInt(), 0xFF9BEAFF.toInt(), 0xFFB9FFCB.toInt(), 0xFFD9C2FF.toInt())
        // gamme qui monte pour les étoiles qui arrivent au score
        private val NOTES = doubleArrayOf(1046.5, 1174.66, 1318.51, 1567.98, 1760.0, 2093.0, 2349.32, 2637.02, 3135.96)
    }

    var token by mutableIntStateOf(0); private set
    var active by mutableStateOf(false); private set
    /** Secondes de JEU écoulées depuis le toucher (rien n'avance en pause). */
    private var t = 0f
    private var lastNs = 0L
    var ox = 0f; private set
    var oy = 0f; private set
    var size = 1f; private set
    private var tapT = 0f
    // orientation de l'étoile au toucher (lacet ramené entre -π et π) : elle revient de face pendant l'élan
    private var yaw0 = 0f; private var roll0 = 0f
    private val ang = FloatArray(3)
    private var exploded = false
    // copeaux et petites étoiles : direction, vitesse (tailles d'étoile par seconde), rotation, taille, durée
    private val shA = FloatArray(N_BIT); private val shV = FloatArray(N_BIT); private val shW = FloatArray(N_BIT)
    private val shS = FloatArray(N_BIT); private val shLife = FloatArray(N_BIT)
    // poussière d'étoiles
    private val duA = FloatArray(N_DUST); private val duV = FloatArray(N_DUST); private val duL = FloatArray(N_DUST); private val duS = FloatArray(N_DUST)
    private val duP = FloatArray(N_DUST); private val duC = IntArray(N_DUST)
    // étoiles du score : écart de départ, bosse de la trajectoire, arrivée
    private val coA = FloatArray(N_COMET); private val coD = FloatArray(N_COMET); private val coB = FloatArray(N_COMET); private val coDone = BooleanArray(N_COMET)
    private val rayA = FloatArray(N_RAY); private val rayL = FloatArray(N_RAY)
    /** Points de bonus pas encore versés au score. */
    private var pending = 0
    private var comets = false
    private var arrived = 0
    private var chipPulse = 0f
    private var maxR = 1f
    private val popAt = FloatArray(16)

    /** Le joueur vient de toucher la super étoile en ([center]), de taille [sizePx]. [bonus] points seront versés. */
    fun start(center: Offset, sizePx: Float, bonus: Int, controller: ArcadeController) {
        flush(controller)
        ox = center.x; oy = center.y; size = sizePx
        t = 0f; lastNs = 0L; tapT = SuperStarClock.now()
        superStarAngles(tapT, ang)
        val tau = 2f * PI.toFloat()
        yaw0 = ang[0] - tau * floor(ang[0] / tau + 0.5f); roll0 = ang[2]
        exploded = false; arrived = 0; chipPulse = 0f
        pending = bonus
        for (i in 0 until N_COMET) coDone[i] = false
        for (i in popAt.indices) popAt[i] = -1f
        val rnd = Random(System.nanoTime())
        for (i in 0 until N_DUST) {
            duA[i] = rnd.nextFloat() * 6.2832f; duV[i] = 0.7f + 3.6f * sqrt(rnd.nextFloat()); duL[i] = 1.0f + 1.1f * rnd.nextFloat()
            duS[i] = 0.028f + 0.05f * rnd.nextFloat(); duP[i] = rnd.nextFloat() * 6.28f; duC[i] = DUST_COL[rnd.nextInt(DUST_COL.size)]
        }
        for (i in 0 until N_COMET) { coA[i] = i * 6.2832f / N_COMET + (rnd.nextFloat() - 0.5f) * 0.25f; coD[i] = 0.55f + 0.55f * rnd.nextFloat(); coB[i] = (rnd.nextFloat() - 0.5f) * 1.1f }
        for (i in 0 until N_RAY) { rayA[i] = i * 30f + (rnd.nextFloat() - 0.5f) * 14f; rayL[i] = 0.7f + 0.3f * rnd.nextFloat() }
        for (i in 0 until N_BIT) {
            shA[i] = i * 6.2832f / N_BIT + (rnd.nextFloat() - 0.5f) * 0.4f; shV[i] = 1.6f + 3.2f * rnd.nextFloat()
            shW[i] = (3f + 7f * rnd.nextFloat()) * (if (rnd.nextBoolean()) 1f else -1f)
            shS[i] = 0.15f + 0.11f * rnd.nextFloat(); shLife[i] = 0.95f + 0.75f * rnd.nextFloat()
        }
        active = true
        token++
    }

    /** Arrête tout de suite (nouvelle partie) ; le bonus restant est versé. */
    fun cancel(controller: ArcadeController) { flush(controller); active = false }

    /** Verse d'un coup le bonus encore en route (fin de partie imminente, animation interrompue). */
    fun flush(controller: ArcadeController) {
        if (pending > 0) { controller.addPoints(pending); pending = 0 }
    }

    /** Position de l'étoile du score n° [i] à [s] secondes de l'explosion ; renvoie l'avancement de son vol (≥ 1 = arrivée). */
    private fun cometAt(i: Int, s: Float, ax: Float, ay: Float, out: FloatArray): Float {
        val p0x = ox + cos(coA[i]) * size * coD[i] * easeOut3(s / 0.30f); val p0y = oy + sin(coA[i]) * size * coD[i] * easeOut3(s / 0.30f) + sin(s * 6f + i) * size * 0.02f
        val dep = 0.34f + i * 0.045f
        val u = (s - dep) / 0.55f
        if (u <= 0f) { out[0] = p0x; out[1] = p0y; return u }
        val e = u.coerceAtMost(1f); val k = e * e * (0.6f + 0.4f * e)                 // elle démarre doucement puis file
        val dx = ax - p0x; val dy = ay - p0y
        val qx = p0x + dx * 0.45f - dy * coB[i] * 0.45f; val qy = p0y + dy * 0.45f + dx * coB[i] * 0.45f
        val w = 1f - k
        out[0] = w * w * p0x + 2f * w * k * qx + k * k * ax; out[1] = w * w * p0y + 2f * w * k * qy + k * k * ay
        return u
    }
    private val cp = FloatArray(2)

    /**
     * Avance d'une image : ralenti du ciel, explosion, étoiles soufflées par l'onde, points versés à l'arrivée de chaque
     * petite étoile. [anchor] = position du score dans ce calque (non spécifiée = pas de score affiché).
     */
    fun step(nowNs: Long, context: Context, controller: ArcadeController, field: StarField, anchor: Offset, w: Float, h: Float, onSweep: (Int) -> Unit) {
        if (!active) return
        val dt = if (lastNs == 0L) 0f else ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastNs = nowNs
        if (controller.phase != ArcadePhase.PLAYING) { flush(controller); field.timeScale = 1f; active = false; return }
        if (controller.paused || w <= 0f) return
        t += dt
        // la partie se termine : tout ce qui est encore en route est versé avant le décompte final
        if (controller.timeLeftMs < 260L) flush(controller)
        // le ciel ralentit pendant l'élan, puis reprend sa vitesse
        field.timeScale = if (t < T_ANT) 1f - 0.88f * smooth(t / 0.10f) else 0.12f + 0.88f * smooth((t - T_ANT) / 0.55f)
        if (!exploded && t >= T_ANT) {
            exploded = true
            Haptics.success(context)
            maxR = max(max(dist(0f, 0f), dist(w, 0f)), max(dist(0f, h), dist(w, h)))
            comets = controller.scored && anchor.isSpecified && controller.timeLeftMs > 2600L
            if (!comets) flush(controller)
            // chaque étoile en vol éclatera quand l'onde passera sur elle
            for (i in 0 until min(field.n, popAt.size)) {
                popAt[i] = -1f
                if (!field.live[i]) continue
                val x = field.cx[i]; val y = field.cy[i]; val half = field.size[i] / 2f
                if (x < -half || x > w + half || y < -half || y > h + half) continue
                val d = (dist(x, y) - size * 0.3f).coerceAtLeast(0f) / maxR
                // rayon de l'onde = maxR · easeOut3(s / WAVE_S) : on inverse pour trouver l'instant du passage
                val k = 1f - Math.cbrt((1f - d.coerceAtMost(0.999f)).toDouble()).toFloat()
                popAt[i] = T_ANT + k * WAVE_S
            }
        }
        if (exploded) {
            for (i in 0 until min(field.n, popAt.size)) if (popAt[i] >= 0f && t >= popAt[i]) { popAt[i] = -1f; onSweep(i) }
            val s = t - T_ANT
            if (comets) {
                var landed = false
                for (i in 0 until N_COMET) {
                    if (coDone[i]) continue
                    if (cometAt(i, s, anchor.x, anchor.y, cp) >= 1f) {
                        coDone[i] = true; chipPulse = 1f; landed = true; arrived++
                        if (pending > 0) { pending--; controller.addPoints(1) }
                    }
                }
                // un tintement par arrivée, de plus en plus aigu (le score « se compte »)
                if (landed) SoundEngine.playXylo(NOTES[(arrived - 1) % NOTES.size], 110, 0.26f)
            }
        }
        chipPulse = max(0f, chipPulse - dt * 5f)
        if (t >= DUR) { flush(controller); field.timeScale = 1f; active = false }
    }

    private fun dist(x: Float, y: Float): Float { val dx = x - ox; val dy = y - oy; return sqrt(dx * dx + dy * dy) }
    fun draw(c: Canvas, g: SuperStarGfx, art: StarArt, w: Float, h: Float, anchor: Offset, dp: Float) {
        if (!active) return
        val t = this.t
        val diag = sqrt(w * w + h * h)
        if (t < T_ANT || !exploded) {
            // ---------------- 1) l'élan : elle se contracte, s'emballe, chauffe à blanc ; le ciel s'assombrit autour d'elle
            val u = (t / T_ANT).coerceIn(0f, 1f)
            g.vignette(c, ox, oy, diag, 0.42f * smooth(u * 1.6f))
            val sc = if (u < 0.35f) 1f - 0.20f * easeOut3(u / 0.35f) else 0.80f + 0.56f * ((u - 0.35f) / 0.65f) * ((u - 0.35f) / 0.65f)
            val jx = sin(t * 190f) * size * 0.022f * u; val jy = cos(t * 163f) * size * 0.022f * u
            val cx = ox + jx; val cy = oy + jy
            g.sprite(c, art.rays, cx, cy, size * (1.95f + 2.2f * u * u), tapT * 20f + u * 50f, 1f, 0.85f)
            g.glow(c, cx, cy, size * (1.0f + 0.8f * u), g.glowPink, 0.34f + 0.5f * u)
            g.glow(c, cx, cy, size * (0.62f + 0.57f * u * u), g.glowWhite, 0.30f + 0.60f * u)
            // elle se remet de face, puis s'emballe comme une toupie en chauffant à blanc
            val k0 = 1f - smooth(u * 2.2f)
            val deg = roll0 * k0 * 57.3f + 432f * u * u * u; val flip = cos(yaw0 * k0); val sw = size * STAR_R * sc * SUPER_W
            g.sprite(c, art.superStar[0], cx, cy, sw, deg, if (abs(flip) < 0.06f) 0.06f else flip, 1f)
            g.sprite(c, art.superWhite, cx, cy, sw, deg, if (abs(flip) < 0.06f) 0.06f else flip, 0.85f * u * u * u)
            // la lumière fuse tout autour
            for (k in 0 until 10) g.ray(c, cx, cy, k * 36f + 18f - u * 90f, size * (0.3f + 1.9f * u * u), size * 0.022f, g.glowWhite, u)
            g.glow(c, cx, cy, size * 0.5f * u * u, g.glowWhite, u)
            return
        }
        val s = t - T_ANT
        // ---------------- 2) l'explosion
        g.vignette(c, ox, oy, diag, 0.42f * (1f - smooth(s / 0.6f)))
        // rayons qui jaillissent
        if (s < 0.6f) {
            val reach = min(w, h) * (0.25f + 0.85f * easeOut3(s / 0.35f))
            for (k in 0 until N_RAY) g.ray(c, ox, oy, rayA[k] + s * 30f, reach * rayL[k], size * (0.09f + 0.05f * (k % 3)), if (k % 2 == 0) g.glowWarm else g.glowWhite, 0.60f * (1f - s / 0.6f))
        }
        // ondes de choc : l'arc-en-ciel qui balaie l'écran, doublé d'un fin anneau blanc
        val u1 = s / WAVE_S
        if (u1 < 1f) {
            val r1 = maxR * easeOut3(u1) + size * 0.3f
            val a1 = (1f - u1); val al = a1 * sqrt(a1)
            val rw = size * (0.30f * (1f - u1) + 0.07f)
            g.rainbowRing(c, ox, oy, r1, rw, al)
            g.whiteRing(c, ox, oy, r1 + rw * 0.5f + size * 0.012f, size * 0.024f, al)
        }
        val u2 = (s - 0.13f) / 0.95f
        if (u2 > 0f && u2 < 1f) g.whiteRing(c, ox, oy, maxR * 0.8f * easeOut3(u2) + size * 0.2f, size * 0.04f * (1f - u2) + dp, 0.55f * (1f - u2))
        // cœur de lumière
        if (s < 0.5f) {
            val kc = 1f - s / 0.5f
            g.glow(c, ox, oy, size * (0.8f + 1.7f * easeOut3(s / 0.42f)), g.glowWarm, 0.80f * kc * kc)
            g.glow(c, ox, oy, size * (0.6f + 0.9f * easeOut3(s / 0.25f)), g.glowWhite, (1f - s / 0.26f).coerceAtLeast(0f))
        }
        // ---------------- 3) la retombée : poussière d'étoiles
        for (i in 0 until N_DUST) {
            val life = duL[i]
            if (s >= life) continue
            val kd = (1f - exp(-3.0f * s)) / 3.0f
            val d = duV[i] * size * kd
            val x = ox + cos(duA[i]) * d; val y = oy + sin(duA[i]) * d + size * 0.55f * s * s
            val f = 1f - s / life
            val tw = 0.45f + 0.55f * abs(sin(s * 11f + duP[i]))
            val r = size * duS[i] * tw * (0.4f + 0.6f * f) * min(1f, 0.30f + s * 2.4f)      // (fines au départ : pas de paquet blanc)
            val a = f * min(1f, 0.25f + s * 2.5f)
            if (i % 3 == 0) g.glow(c, x, y, r * 1.5f, g.glowWhite, a)
            else g.spark(c, x, y, r * 1.6f, duP[i] * 57f + s * 90f, duC[i], a, true)
        }
        // les petites étoiles de toutes les couleurs et les copeaux de cire : frein de l'air, puis chute lente
        for (i in 0 until N_BIT) {
            val life = shLife[i]
            if (s >= life) continue
            val kd = (1f - exp(-2.6f * s)) / 2.6f
            val d = size * (0.25f + shV[i] * kd); val u = s / life
            val x = ox + cos(shA[i]) * d; val y = oy + sin(shA[i]) * d - size * 0.9f * kd + size * 1.3f * s * s
            val a = min(1f, (life - s) / 0.28f)
            // une sur deux : une petite sœur (jamais d'or : celles-là filent vers le score) ; l'autre : un copeau qui voltige
            if (i % 2 == 0) g.sprite(c, art.big[1 + (i / 2) % 5][0], x, y, size * shS[i] * 1.25f * (1f - 0.35f * u), shW[i] * s * 57.3f, 1f, a)
            else {
                val f = cos(s * shW[i] * 1.6f + i)
                g.sprite(c, art.papers[(i / 2) % 4], x, y, size * shS[i] * 1.2f, i * 47f + shW[i] * s * 40f, if (abs(f) < 0.15f) 0.15f else f, a)
            }
        }
        // étoiles du score : elles jaillissent, hésitent, puis filent une à une vers le compteur
        if (comets) {
            for (i in 0 until N_COMET) {
                if (coDone[i]) continue
                for (m in 3 downTo 0) {
                    val u = cometAt(i, s - m * 0.028f, anchor.x, anchor.y, cp)
                    val born = easeOut3((s - 0.06f) / 0.24f)
                    val r = size * 0.085f * born * (1f - 0.30f * u.coerceIn(0f, 1f))
                    if (m == 0) {
                        g.glow(c, cp[0], cp[1], r * 2.3f, g.glowWarm, 0.5f * born)
                        g.mini(c, cp[0], cp[1], r, s * 320f + i * 40f, 1f)
                    } else if (u > 0f) g.glow(c, cp[0], cp[1], r * (1.9f - m * 0.3f), g.glowWarm, 0.45f - m * 0.11f)
                }
            }
            if (chipPulse > 0.01f) {
                g.glow(c, anchor.x, anchor.y, size * (0.22f + 0.22f * chipPulse), g.glowWarm, 0.85f * chipPulse)
                g.spark(c, anchor.x, anchor.y, size * 0.30f * chipPulse, s * 200f, 0xFFFFFFFF.toInt(), chipPulse, true)
            }
        }
        if (!comets) {
            // pas de score à l'écran (niveau bébé, ou fin de partie toute proche) : les petites étoiles s'envolent et s'effacent
            val fade = 1f - smooth((s - 0.75f) / 0.65f)
            if (fade > 0.01f) {
                val e = easeOut3(s / 0.30f); val up = max(0f, s - 0.30f)
                val r = size * 0.085f * easeOut3((s - 0.06f) / 0.24f)
                for (i in 0 until N_COMET) {
                    val x = ox + cos(coA[i]) * size * coD[i] * (e + 0.25f * up); val y = oy + sin(coA[i]) * size * coD[i] * (e + 0.25f * up) - size * 0.9f * up * up
                    g.glow(c, x, y, r * 2.3f, g.glowWarm, 0.5f * fade)
                    g.mini(c, x, y, r, s * 320f + i * 40f, fade)
                }
            }
        }
        // éclair blanc, très bref
        if (s < 0.18f) { val k = 1f - s / 0.18f; g.flash(c, w, h, 0.50f * k * k) }
    }
}

/**
 * Calque de l'éclatement, posé sur tout le terrain. [onSweep] est appelé quand l'onde atteint l'étoile d'un emplacement.
 */
@Composable
internal fun SuperStarBurstLayer(burst: SuperStarBurst, art: StarArt, controller: ArcadeController, field: StarField, onSweep: (Int) -> Unit) {
    val context = LocalContext.current
    val gfx = remember { SuperStarGfx() }
    val frame = remember { mutableIntStateOf(0) }
    var layerPos by remember { mutableStateOf(Offset.Zero) }
    var layerW by remember { mutableStateOf(0f) }
    var layerH by remember { mutableStateOf(0f) }
    val sweep by androidx.compose.runtime.rememberUpdatedState(onSweep)
    LaunchedEffect(burst.token) {
        if (burst.token == 0) return@LaunchedEffect
        val mine = burst.token
        try {
            val onStar: (Int) -> Unit = { sweep(it) }
            while (burst.active) withFrameNanos { now ->
                val a = controller.scoreAnchor
                burst.step(now, context, controller, field, if (a.isSpecified) a - layerPos else Offset.Unspecified, layerW, layerH, onStar)
                frame.intValue++
            }
        } finally {
            // (calque retiré en cours de route : le ciel reprend sa vitesse, le bonus restant est versé —
            // sauf si une autre super étoile vient d'être touchée : son bonus à elle est encore en route)
            if (burst.token == mine) {
                field.timeScale = 1f
                burst.flush(controller)
            }
        }
    }
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize().onGloballyPositioned { layerPos = it.positionInRoot(); layerW = it.size.width.toFloat(); layerH = it.size.height.toFloat() }) {
        @Suppress("UNUSED_VARIABLE") val f = frame.intValue
        if (!burst.active) return@Canvas
        val a = controller.scoreAnchor
        drawIntoCanvas { burst.draw(it.nativeCanvas, gfx, art, size.width, size.height, if (a.isSpecified) a - layerPos else Offset.Unspecified, density) }
    }
}
