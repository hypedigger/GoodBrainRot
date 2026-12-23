package com.goodbrainrot.app.ui.fx

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// ===========================================================================
// La saison dans les menus : ce qui tombe du ciel (flocons, feuilles, pétales,
// graines de pissenlit), ce qui pousse au bas du décor (sapins, champignons,
// tulipes, tournesols, citrouilles, œufs cachés) et réagit au doigt, la neige
// posée sur les boutons, la guirlande et les feux d'artifice de fin d'année.
// Unités des dessins : un objet tient dans un rayon de 100, le pied à y = 0.
// ===========================================================================

private const val DEG = PI.toFloat() / 180f

private object SeasonShapes {
    private fun polar(n: Int, r: (Float) -> Float) = Path().apply {
        for (k in 0..n) { val a = k * 2f * PI.toFloat() / n; val d = r(a); val x = d * sin(a); val y = -d * cos(a); if (k == 0) moveTo(x, y) else lineTo(x, y) }
        close()
    }
    /** Érable : cinq pointes, celle du haut la plus longue. */
    val maple = polar(120) { a ->
        var m = 34f
        for (t in 0 until 5) {
            val at = floatArrayOf(0f, 62f, 128f, 232f, 298f)[t] * DEG; val l = floatArrayOf(100f, 90f, 62f, 62f, 90f)[t]
            var d = abs(a - at); if (d > PI.toFloat()) d = 2f * PI.toFloat() - d
            m = maxOf(m, l * (1f - d / 0.62f) + 26f * (d / 0.62f).coerceAtMost(1f))
        }
        m
    }
    /** Chêne : bords ondulés. */
    val oak = polar(90) { a -> val s = abs(sin(a)); (100f - 48f * s) * (1f + 0.13f * cos(a * 9f)) }
    /** Hêtre : une simple amande. */
    val beech = Path().apply { moveTo(0f, -100f); cubicTo(62f, -52f, 58f, 44f, 0f, 96f); cubicTo(-58f, 44f, -62f, -52f, 0f, -100f); close() }
    val leaves = arrayOf(maple, oak, beech)
    val petal = Path().apply { moveTo(0f, 92f); cubicTo(-78f, 30f, -70f, -78f, -14f, -88f); quadraticTo(0f, -62f, 14f, -88f); cubicTo(70f, -78f, 78f, 30f, 0f, 92f); close() }
    val flake = Path().apply {
        for (k in 0 until 6) {
            val a = k * 60f * DEG; val c = cos(a); val s = sin(a)
            moveTo(0f, 0f); lineTo(100f * c, 100f * s)
            for (side in -1..1 step 2) { val b = a + side * 48f * DEG; moveTo(58f * c, 58f * s); lineTo(58f * c + 32f * cos(b), 58f * s + 32f * sin(b)) }
        }
    }
    val seed = Path().apply { for (k in -4..4) { val a = (-90f + k * 21f) * DEG; moveTo(0f, 0f); lineTo(70f * cos(a), 70f * sin(a)) }; moveTo(0f, 0f); lineTo(0f, 84f) }
    val egg = Path().apply { moveTo(0f, -118f); cubicTo(46f, -118f, 46f + 14f, -58f, 46f + 14f, -44f); cubicTo(60f, -12f, 34f, 0f, 0f, 0f); cubicTo(-34f, 0f, -60f, -12f, -60f, -44f); cubicTo(-60f, -58f, -46f, -118f, 0f, -118f); close() }
    /** Coquille cassée en dents de scie : moitié haute, moitié basse. */
    val eggTop = Path().apply { moveTo(-70f, -130f); lineTo(70f, -130f); lineTo(70f, -56f); var x = 70f; var k = 0; while (x > -70f) { x -= 20f; lineTo(x, if (k % 2 == 0) -72f else -54f); k++ }; close() }
    val eggLow = Path().apply { moveTo(-70f, 10f); lineTo(70f, 10f); lineTo(70f, -56f); var x = 70f; var k = 0; while (x > -70f) { x -= 20f; lineTo(x, if (k % 2 == 0) -72f else -54f); k++ }; close() }
    fun tier(top: Float, low: Float, half: Float) = Path().apply { moveTo(0f, top); cubicTo(half * 0.3f, top + (low - top) * 0.5f, half * 0.75f, low - 14f, half, low - 4f); quadraticTo(half * 0.5f, low + 13f, 0f, low + 7f); quadraticTo(-half * 0.5f, low + 13f, -half, low - 4f); cubicTo(-half * 0.75f, low - 14f, -half * 0.3f, top + (low - top) * 0.5f, 0f, top); close() }
    val fir = arrayOf(tier(-120f, -18f, 84f), tier(-164f, -72f, 66f), tier(-206f, -122f, 46f))
    /** Neige posée sur chaque étage du sapin. */
    val firSnow = arrayOf(snowOn(-120f, 48f), snowOn(-164f, 38f), snowOn(-206f, 30f))
    private fun snowOn(top: Float, half: Float) = Path().apply {
        moveTo(0f, top - 5f); cubicTo(half * 0.35f, top + half * 0.7f, half * 0.8f, top + half * 1.05f, half, top + half * 1.32f)
        quadraticTo(half * 0.66f, top + half * 1.58f, half * 0.42f, top + half * 1.2f); quadraticTo(half * 0.16f, top + half * 1.6f, -half * 0.12f, top + half * 1.18f)
        quadraticTo(-half * 0.46f, top + half * 1.62f, -half * 0.64f, top + half * 1.24f); quadraticTo(-half * 0.86f, top + half * 1.5f, -half, top + half * 1.32f)
        cubicTo(-half * 0.8f, top + half * 1.05f, -half * 0.35f, top + half * 0.7f, 0f, top - 5f); close()
    }
    val cap = Path().apply { moveTo(-78f, -62f); cubicTo(-74f, -142f, 74f, -142f, 78f, -62f); quadraticTo(0f, -40f, -78f, -62f); close() }
    val stem = Path().apply { moveTo(-24f, -62f); quadraticTo(-18f, -30f, -30f, 0f); quadraticTo(0f, 8f, 30f, 0f); quadraticTo(18f, -30f, 24f, -62f); close() }
    val tulip = Path().apply { moveTo(-44f, -176f); quadraticTo(-22f, -158f, 0f, -186f); quadraticTo(22f, -158f, 44f, -176f); cubicTo(54f, -120f, 34f, -92f, 0f, -92f); cubicTo(-34f, -92f, -54f, -120f, -44f, -176f); close() }
    val blade = Path().apply { moveTo(0f, 0f); cubicTo(18f, -40f, 46f, -58f, 60f, -92f); cubicTo(62f, -46f, 40f, -10f, 0f, 0f); close() }
    val ray = Path().apply { moveTo(0f, -30f); cubicTo(24f, -48f, 18f, -80f, 0f, -92f); cubicTo(-18f, -80f, -24f, -48f, 0f, -30f); close() }
    val grass = Path().apply { for (k in -3..3) { val x = k * 16f; moveTo(x - 8f, 6f); quadraticTo(x - 3f, -20f, x + k * 5f, -40f + abs(k) * 5f); quadraticTo(x + 5f, -18f, x + 8f, 6f); close() } }
    val thin = Stroke(width = 9f, cap = StrokeCap.Round); val hair = Stroke(width = 5f, cap = StrokeCap.Round); val edge = Stroke(width = 6f, join = StrokeJoin.Round)
}

private val LEAF = arrayOf(Color(0xFFE8763A), Color(0xFFF2A73B), Color(0xFFD9503A), Color(0xFFF6C94E), Color(0xFFB9552E))
private val LEAF_VEIN = Color(0x66703018)
private val PETALS = arrayOf(Color(0xFFFFC1D8), Color(0xFFFFDCE8), Color(0xFFFFA9C8))
private val BULBS = arrayOf(Color(0xFFFF6B6B), Color(0xFFFFD23F), Color(0xFF5ED38A), Color(0xFF58B4FF), Color(0xFFFF8AD0))
private val GLOW_W = Brush.radialGradient(0f to Color.White, 0.35f to Color(0xCCFFFFFF), 1f to Color(0x00FFFFFF), center = Offset.Zero, radius = 100f)
private val WARM = Brush.radialGradient(0f to Color(0xFFFFF3B0), 0.4f to Color(0xB3FFD05A), 1f to Color(0x00FFB030), center = Offset.Zero, radius = 100f)

/** Couleur bien visible d'un halo : le même dégradé pour chaque ampoule, préparé une fois. */
private val BULB_GLOW = Array(BULBS.size) { k -> Brush.radialGradient(0f to BULBS[k].copy(alpha = 0.75f), 1f to BULBS[k].copy(alpha = 0f), center = Offset.Zero, radius = 100f) }
private val LOBE = Brush.radialGradient(0f to Color(0xFFFFB45C), 0.55f to Color(0xFFF58A2C), 1f to Color(0xFFD9641C), center = Offset(-14f, -74f), radius = 92f)
private val EGG_COL = arrayOf(Color(0xFFFF8FB6), Color(0xFF6FC8F5), Color(0xFFFFCF4A), Color(0xFF8BDB7E), Color(0xFFB99BFF))
private val EGG_LIGHT = Brush.radialGradient(0f to Color(0x99FFFFFF), 0.5f to Color(0x1AFFFFFF), 1f to Color(0x33502060), center = Offset(-20f, -82f), radius = 118f)
private val FIR_A = Brush.verticalGradient(listOf(Color(0xFF5DB08A), Color(0xFF2F7D63)), startY = -206f, endY = 0f)
private val CAP_RED = Brush.radialGradient(0f to Color(0xFFFF8A78), 0.55f to Color(0xFFE94F43), 1f to Color(0xFFBF3230), center = Offset(-22f, -108f), radius = 120f)
private val SUN_HEART = Brush.radialGradient(0f to Color(0xFFA56A3A), 1f to Color(0xFF6B3E22), center = Offset(-8f, -8f), radius = 44f)
private val SNOW_LOW = Color(0xFFD3E4F7)

private const val P_PUMPKIN = 0; private const val P_EGG = 1; private const val P_FIR = 2; private const val P_MUSHROOM = 3; private const val P_TULIP = 4; private const val P_SUNFLOWER = 5

/** La saison d'un menu. [place] change la cachette d'un écran à l'autre, [day] d'un jour à l'autre. */
internal class SeasonField(private val look: Look, place: Int, day: Long) {
    private val rnd = java.util.Random(place * 7919L + day * 31L + 5L)
    private fun r(a: Float, b: Float) = a + rnd.nextFloat() * (b - a)
    private var w = 0f; private var h = 0f; private var dp = 1f; private var clock = 0f

    // ---- ce qui tombe
    private val n = when (look.season) { Season.WINTER -> 52; Season.AUTUMN -> 17; Season.SPRING -> 24; Season.SUMMER -> 9; null -> 0 }
    private val x = FloatArray(n) { rnd.nextFloat() }; private val y = FloatArray(n) { rnd.nextFloat() }     // fractions de l'écran
    private val depth = FloatArray(n) { (it + 0.5f) / n }
    private val ph = FloatArray(n) { r(0f, 6.28f) }; private val sp = FloatArray(n) { r(0.75f, 1.25f) }; private val kind = IntArray(n) { rnd.nextInt(60) }

    // ---- ce qui pousse au bas du décor
    private val props: IntArray = when {
        look.party == Feast.EGGS -> intArrayOf(P_EGG, P_EGG, P_EGG, P_EGG)
        look.party == Feast.PUMPKINS -> if (look.season == Season.AUTUMN) intArrayOf(P_PUMPKIN, P_MUSHROOM, P_PUMPKIN, P_PUMPKIN) else intArrayOf(P_PUMPKIN, P_PUMPKIN, P_PUMPKIN)
        look.season == Season.WINTER -> intArrayOf(P_FIR, P_FIR, P_FIR, P_FIR)
        look.lights -> intArrayOf(P_FIR, P_FIR, P_FIR)
        look.season == Season.AUTUMN -> intArrayOf(P_MUSHROOM, P_MUSHROOM, P_MUSHROOM)
        look.season == Season.SPRING -> intArrayOf(P_TULIP, P_TULIP, P_TULIP, P_TULIP, P_TULIP)
        look.season == Season.SUMMER -> intArrayOf(P_SUNFLOWER, P_SUNFLOWER, P_SUNFLOWER)
        else -> IntArray(0)
    }
    private val pn = props.size
    private val at = FloatArray(pn) { ((it + 0.5f) / pn + r(-0.24f, 0.24f) / pn).coerceIn(0.05f, 0.95f) }
    private val up = FloatArray(pn) { r(0f, 1f) }; private val big = FloatArray(pn) { r(0.82f, 1.18f) }; private val hue = IntArray(pn) { rnd.nextInt(5) }
    private val touched = FloatArray(pn) { 99f }

    // ---- étincelles d'un objet touché, et fusées
    private val sn = 90
    private val sx = FloatArray(sn); private val sy = FloatArray(sn); private val svx = FloatArray(sn); private val svy = FloatArray(sn); private val sl = FloatArray(sn); private val sc = IntArray(sn); private var next = 0
    private var rocket = 1.2f

    private var drift = Path(); private var driftBack = Path(); private var driftFill: Brush = Brush.verticalGradient(listOf(Color.White, SNOW_LOW))
    private val litter = FloatArray(14 * 4) { rnd.nextFloat() }

    fun layout(wPx: Float, hPx: Float, density: Float) {
        if (wPx == w && hPx == h) return
        w = wPx; h = hPx; dp = density
        if (look.snowy) {
            drift = hills(24f, 0.0052f, 0f); driftBack = hills(38f, 0.0037f, 2.1f)
            driftFill = Brush.verticalGradient(listOf(Color.White, SNOW_LOW), startY = h - 34f * dp, endY = h)
        }
    }
    private fun hills(high: Float, f: Float, p: Float) = Path().apply {
        moveTo(0f, h); var i = 0f
        while (i <= w + 8f * dp) { val q = i / dp; lineTo(i, h - dp * high * (0.62f + 0.24f * sin(q * f * 3.1f + p) + 0.14f * sin(q * f * 7.3f + p * 2f))); i += 8f * dp }
        lineTo(w, h); close()
    }

    /** Taille d'un objet au sol (px pour 100 unités), selon l'écran. */
    private fun unit(i: Int) = 26f * dp * big[i] * (min(w, h) / dp / 400f).coerceIn(0.85f, 1.6f) * (when (props[i]) { P_FIR -> 0.74f; P_TULIP -> 0.56f; P_SUNFLOWER -> 0.62f; P_EGG -> 0.62f; else -> 1f }) / 100f * 1.5f
    private fun footX(i: Int) = at[i] * w
    private fun footY(i: Int) = h - dp * (7f + 15f * up[i])

    fun step(dt: Float) {
        if (w == 0f || dt <= 0f) return
        clock += dt
        val wind = 9f * sin(clock * 0.31f) + 5f * sin(clock * 0.83f)
        val ws = 1f / (w / dp); val hs = 1f / (h / dp)
        for (i in 0 until n) {
            val d = 0.45f + 0.55f * depth[i]; val t = clock * sp[i] + ph[i]
            when (look.season) {
                Season.WINTER -> { y[i] += (20f + 26f * d) * sp[i] * d * hs * dt; x[i] += (wind * d + 9f * sin(t * 0.9f)) * ws * dt }
                Season.AUTUMN -> { y[i] += (17f + 12f * abs(cos(t * 1.1f))) * d * sp[i] * hs * dt; x[i] += (wind * 1.3f * d + 34f * sin(t * 1.1f) * d) * ws * dt }
                Season.SPRING -> { y[i] += (13f + 8f * abs(cos(t * 1.3f))) * d * sp[i] * hs * dt; x[i] += (12f + wind * 1.4f * d + 18f * sin(t * 1.3f)) * ws * dt }
                else -> { y[i] += (-7f * sp[i] + 7f * sin(t * 0.7f)) * d * hs * dt; x[i] += (10f + wind * 1.5f) * d * ws * dt }
            }
            if (y[i] > 1.06f) { y[i] = -0.06f; x[i] = rnd.nextFloat() } else if (y[i] < -0.08f) { y[i] = 1.05f; x[i] = rnd.nextFloat() }
            if (x[i] > 1.06f) x[i] = -0.05f else if (x[i] < -0.06f) x[i] = 1.05f
        }
        for (i in 0 until pn) {
            val was = touched[i]; touched[i] = was + dt
            if (props[i] == P_EGG && was < CRACK && touched[i] >= CRACK) puff(footX(i), footY(i) - 70f * unit(i), 26, 330f, -3)
        }
        for (j in 0 until sn) if (sl[j] > 0f) {
            sl[j] -= dt * (if (sc[j] >= 100) 0.75f else 1.2f)
            val dr = (1f - (if (sc[j] >= 100) 1.7f else 0.6f) * dt).coerceAtLeast(0f); svx[j] *= dr; svy[j] = svy[j] * dr + (if (sc[j] >= 100) 60f else 420f) * dp * dt
            sx[j] += svx[j] * dt; sy[j] += svy[j] * dt
        }
        if (look.party == Feast.NEW_YEAR) {
            rocket -= dt
            if (rocket <= 0f) {
                rocket = r(1.3f, 2.6f)
                val cx = r(0.1f, 0.9f) * w; val cy = r(0.06f, 0.5f) * h; val c = 100 + rnd.nextInt(BULBS.size)
                for (k in 0 until 30) { val a = k * 12f * DEG + r(-0.06f, 0.06f); val v = (if (k % 2 == 0) r(120f, 145f) else r(62f, 80f)) * dp; spark(cx, cy, cos(a) * v, sin(a) * v, c) }
            }
        }
    }
    private fun spark(px: Float, py: Float, vx: Float, vy: Float, c: Int) { val j = next; next = (next + 1) % sn; sx[j] = px; sy[j] = py; svx[j] = vx; svy[j] = vy; sl[j] = r(0.75f, 1f); sc[j] = c }
    private fun puff(px: Float, py: Float, count: Int, v: Float, c: Int) { for (k in 0 until count) { val a = r(-2.9f, -0.24f); val s = r(0.35f, 1f) * v * dp; spark(px, py, cos(a) * s, sin(a) * s, if (c == -3) rnd.nextInt(BULBS.size) else c) } }

    /** Un objet du décor touché ? Il réagit ; vrai si c'était pour lui. */
    fun tap(tx: Float, ty: Float): Boolean {
        for (i in pn - 1 downTo 0) {
            val u = unit(i); val tall = when (props[i]) { P_FIR -> 206f; P_TULIP, P_SUNFLOWER -> 180f; else -> 120f } * u
            val reach = maxOf(24f * dp, 66f * u)
            if (abs(tx - footX(i)) > reach || ty < footY(i) - maxOf(tall, 40f * dp) - 6f * dp || ty > h) continue
            if (touched[i] < (if (props[i] == P_EGG) 3.2f else 0.7f)) return true
            touched[i] = 0f
            when (props[i]) {
                P_FIR -> puff(footX(i), footY(i) - 130f * u, 14, 150f, -2)
                P_TULIP -> puff(footX(i), footY(i) - 140f * u, 9, 170f, 4)
                P_SUNFLOWER, P_PUMPKIN -> puff(footX(i), footY(i) - 100f * u, 9, 190f, 1)
                P_MUSHROOM -> puff(footX(i), footY(i) - 100f * u, 9, 170f, -2)
            }
            return true
        }
        return false
    }

    /** [tx], [ty] : inclinaison du téléphone ; le bas du décor est tout près de nous. */
    fun draw(s: DrawScope, tx: Float, ty: Float) {
        if (w == 0f) return
        val lean = -tx * 15f * dp
        if (look.lights) s.garland(-tx * 9f * dp)
        for (j in 0 until sn) if (sl[j] > 0f && sc[j] >= 100) s.fire(j)
        for (i in 0 until n) if (depth[i] < 0.6f) s.fall(i, tx, ty)
        s.withTransform({ translate(lean, -ty * 6f * dp) }) {
            if (look.snowy) withTransform({ scale(1.06f, 1f, Offset(w / 2f, h)) }) { drawPath(driftBack, Color(0xFFE6F0FB)) }
            if (look.season == Season.AUTUMN) litter()
            for (i in 0 until pn) prop(i)
            if (look.snowy) withTransform({ scale(1.06f, 1f, Offset(w / 2f, h)) }) { drawPath(drift, driftFill) }
        }
        for (i in 0 until n) if (depth[i] >= 0.6f) s.fall(i, tx, ty)
        for (j in 0 until sn) if (sl[j] > 0f && sc[j] < 100) {
            val k = 5.5f * dp * sl[j] / 100f
            s.withTransform({ translate(sx[j] + lean, sy[j]); scale(k, k, Offset.Zero) }) { drawCircle(if (sc[j] < 0) Color.White else BULBS[sc[j]], 100f, Offset.Zero, alpha = min(1f, sl[j] * 1.8f)) }
        }
    }

    private fun DrawScope.fall(i: Int, tx: Float, ty: Float) {
        val d = depth[i]; val t = clock * sp[i] + ph[i]
        val cx = x[i] * w - tx * dp * (3f + 17f * d); val cy = y[i] * h - ty * dp * (2f + 12f * d)
        when (look.season) {
            Season.WINTER -> {
                val crystal = kind[i] % 5 == 0 && d > 0.35f
                val k = dp * (if (crystal) 3.5f + 4.5f * d else 1.7f + 3.4f * d) / 100f
                withTransform({ translate(cx, cy); if (crystal) rotate(t * 24f, Offset.Zero); scale(k, k, Offset.Zero) }) {
                    if (crystal) { drawPath(SeasonShapes.flake, Color(0xFF9DBFE6), alpha = 0.55f, style = Stroke(26f, cap = StrokeCap.Round)); drawPath(SeasonShapes.flake, Color.White, style = Stroke(15f, cap = StrokeCap.Round)) }
                    else { drawCircle(Color(0xFF9DBFE6), 122f, Offset(8f, 14f), alpha = 0.22f); drawCircle(GLOW_W, 100f, Offset.Zero); drawCircle(Color.White, 74f, Offset.Zero, alpha = 0.92f) }
                }
            }
            Season.AUTUMN -> {
                val k = dp * (8f + 9f * d) / 100f; val flip = cos(t * 1.7f)
                withTransform({ translate(cx, cy); rotate(38f * sin(t * 1.1f) + kind[i] * 6f, Offset.Zero); scale(k * (if (abs(flip) < 0.18f) 0.18f else flip), k, Offset.Zero) }) { leaf(kind[i], 0.72f + 0.28f * d) }
            }
            Season.SPRING -> {
                val k = dp * (4.5f + 5f * d) / 100f; val flip = cos(t * 2.1f)
                withTransform({ translate(cx, cy); rotate(t * 40f, Offset.Zero); scale(k * (if (abs(flip) < 0.2f) 0.2f else flip), k, Offset.Zero) }) {
                    drawPath(SeasonShapes.petal, Color(0xFFDB6C97), alpha = 0.35f, style = SeasonShapes.edge); drawPath(SeasonShapes.petal, PETALS[kind[i] % 3], alpha = 0.75f + 0.25f * d)
                }
            }
            else -> {
                val k = dp * (9f + 8f * d) / 100f
                withTransform({ translate(cx, cy); rotate(14f * sin(t * 0.8f), Offset.Zero); scale(k, k, Offset.Zero) }) {
                    drawPath(SeasonShapes.seed, Color.White, alpha = 0.6f + 0.35f * d, style = SeasonShapes.hair); drawOval(Color(0xFF9A7448), Offset(-7f, 74f), Size(14f, 34f), alpha = 0.9f)
                }
            }
        }
    }

    private fun DrawScope.leaf(kind: Int, a: Float) {
        val c = LEAF[kind % LEAF.size]
        drawPath(SeasonShapes.leaves[kind % 3], c, alpha = a)
        drawLine(LEAF_VEIN, Offset(0f, -72f), Offset(0f, 122f), 8f, StrokeCap.Round, alpha = a)
        for (side in -1..1 step 2) { drawLine(LEAF_VEIN, Offset(0f, 10f), Offset(side * 36f, -30f), 6f, StrokeCap.Round, alpha = a); drawLine(LEAF_VEIN, Offset(0f, 46f), Offset(side * 26f, 18f), 5f, StrokeCap.Round, alpha = a) }
    }

    /** Feuilles déjà tombées, au bas de l'écran. */
    private fun DrawScope.litter() {
        for (k in 0 until 14) {
            val o = k * 4; val u = dp * (9f + 7f * litter[o + 1]) / 100f
            withTransform({ translate((k + litter[o]) / 14f * w, h - dp * (3f + 11f * litter[o + 2])); rotate(litter[o + 3] * 360f, Offset.Zero); scale(u, u * 0.72f, Offset.Zero) }) { leaf((litter[o] * 59f).toInt(), 1f) }
        }
    }

    private fun DrawScope.prop(i: Int) {
        val d = touched[i]; val u = unit(i)
        val jolt = if (d < 1.6f) sin(d * 19f) * exp(-4.2f * d) else 0f
        val sway = (if (props[i] == P_TULIP || props[i] == P_SUNFLOWER) 3.5f * sin(clock * 1.1f + i * 1.9f) else 0f) + 13f * jolt * (if (props[i] == P_FIR) 0.6f else 1f)
        val hop = if (props[i] != P_FIR && props[i] != P_TULIP && props[i] != P_SUNFLOWER && d < 0.42f) 26f * dp * 4f * (d / 0.42f) * (1f - d / 0.42f) else 0f
        withTransform({ translate(footX(i), footY(i)) }) { drawOval(Color(0xFF2A3A20), Offset(-66f * u, -10f * u), Size(132f * u, 24f * u), alpha = 0.16f) }
        withTransform({ translate(footX(i), footY(i) - hop); rotate(sway, Offset.Zero); scale(u * (1f + 0.16f * jolt), u * (1f - 0.16f * jolt), Offset.Zero) }) {
            when (props[i]) {
                P_PUMPKIN -> pumpkin(d)
                P_EGG -> egg(i, d)
                P_FIR -> fir(i)
                P_MUSHROOM -> mushroom()
                P_TULIP -> tulip(i)
                else -> sunflower(d)
            }
        }
        if (props[i] == P_EGG) withTransform({ translate(footX(i), footY(i) + 2f * dp); scale(u * 1.25f, u * 1.25f, Offset.Zero) }) {   // cachés dans l'herbe
            drawPath(SeasonShapes.grass, if (look.season == Season.AUTUMN) Color(0xFFE0A24A) else Color(0xFF7CC25A))
        }
    }

    private fun DrawScope.pumpkin(d: Float) {
        for (side in intArrayOf(-2, 2, -1, 1, 0)) {
            val cx = side * 25f; val rw = 34f - abs(side) * 3f; val hh = 100f - abs(side) * 7f
            withTransform({ translate(cx, 0f) }) { drawOval(LOBE, Offset(-rw, -hh), Size(2f * rw, hh)); drawOval(Color(0xFFB04E14), Offset(-rw, -hh), Size(2f * rw, hh), alpha = 0.45f, style = Stroke(4f)) }
        }
        drawPath(PUMP_STEM, Color(0xFF6C8F3C)); drawOval(Color.White, Offset(-34f, -86f), Size(16f, 30f), alpha = 0.5f)
        // touchée, elle s'éclaire de l'intérieur comme une lanterne
        val g = if (d < 2.6f) min(1f, d * 6f) * (1f - ((d - 1.6f)).coerceIn(0f, 1f)) else 0f
        if (g > 0f) withTransform({ translate(0f, -50f); scale(1.7f, 1.4f, Offset.Zero) }) { drawCircle(WARM, 100f, Offset.Zero, alpha = g * 0.9f) }
    }

    private fun DrawScope.egg(i: Int, d: Float) {
        val open = if (d < CRACK || d > 3.4f) 0f else min(1f, (d - CRACK) / 0.18f) * (1f - ((d - 2.9f) / 0.5f).coerceIn(0f, 1f))
        val shake = if (d < CRACK) 7f * sin(d * 60f) else 0f
        withTransform({ rotate(shake, Offset.Zero) }) {
            if (open <= 0f) shell(i)
            else {
                withTransform({ translate(0f, -58f); scale(1.1f, 1.1f, Offset.Zero) }) { drawCircle(WARM, 100f, Offset.Zero, alpha = open) }
                clipPath(SeasonShapes.eggLow) { shell(i) }
                withTransform({ translate(26f * open, -64f * open); rotate(32f * open, Offset(0f, -60f)) }) { clipPath(SeasonShapes.eggTop) { shell(i) } }
            }
        }
    }
    private fun DrawScope.shell(i: Int) {
        val c = EGG_COL[hue[i]]; val c2 = EGG_COL[(hue[i] + 2) % 5]
        clipPath(SeasonShapes.egg) {
            drawRect(c, Offset(-70f, -130f), Size(140f, 140f))
            if (i % 2 == 0) { drawRect(Color.White, Offset(-70f, -84f), Size(140f, 9f)); drawRect(c2, Offset(-70f, -70f), Size(140f, 24f)); drawRect(Color.White, Offset(-70f, -41f), Size(140f, 9f)); for (k in -2..2) drawCircle(Color.White, 6f, Offset(k * 25f, -58f)) }
            else for (k in 0 until 9) drawCircle(if (k % 2 == 0) Color.White else c2, 10f, Offset((k % 3 - 1) * 36f + (k / 3 % 2) * 14f, -100f + (k / 3) * 38f))
            drawRect(EGG_LIGHT, Offset(-70f, -130f), Size(140f, 140f))
        }
        drawPath(SeasonShapes.egg, Color(0xFF6A4A6A), alpha = 0.28f, style = Stroke(5f))
    }

    private fun DrawScope.fir(i: Int) {
        drawRoundRect(Color(0xFF8A5A3C), Offset(-13f, -26f), Size(26f, 34f), CornerRadius(6f, 6f))
        for (k in 0..2) {
            drawPath(SeasonShapes.fir[k], FIR_A); drawPath(SeasonShapes.fir[k], Color(0xFF1E5A48), alpha = 0.4f, style = SeasonShapes.edge)
            if (look.snowy) drawPath(SeasonShapes.firSnow[k], Color.White)
        }
        if (look.lights) for (k in FIR_BULB.indices step 2) {
            val c = (k / 2 + i) % BULBS.size; val a = 0.45f + 0.55f * (0.5f + 0.5f * sin(clock * 2.6f + k * 1.7f))
            withTransform({ translate(FIR_BULB[k], FIR_BULB[k + 1]); scale(0.24f, 0.24f, Offset.Zero) }) { drawCircle(BULB_GLOW[c], 100f, Offset.Zero, alpha = a) }
            drawCircle(BULBS[c], 7.5f, Offset(FIR_BULB[k], FIR_BULB[k + 1])); drawCircle(Color.White, 2.6f, Offset(FIR_BULB[k] - 2f, FIR_BULB[k + 1] - 2f), alpha = 0.9f)
        }
    }

    private fun DrawScope.mushroom() {
        drawPath(SeasonShapes.stem, Color(0xFFFFF2DC)); drawPath(SeasonShapes.stem, Color(0xFFB98F68), alpha = 0.45f, style = SeasonShapes.edge)
        drawPath(SeasonShapes.cap, CAP_RED); drawPath(SeasonShapes.cap, Color(0xFF8E2422), alpha = 0.4f, style = SeasonShapes.edge)
        drawCircle(Color.White, 12f, Offset(-32f, -88f)); drawCircle(Color.White, 15f, Offset(8f, -100f)); drawCircle(Color.White, 9f, Offset(46f, -80f)); drawCircle(Color.White, 7f, Offset(-8f, -70f))
    }

    private fun DrawScope.tulip(i: Int) {
        val c = EGG_COL[if (hue[i] == 3) 0 else hue[i]]
        drawLine(Color(0xFF5FA84A), Offset(0f, 0f), Offset(0f, -100f), 11f, StrokeCap.Round)
        drawPath(SeasonShapes.blade, Color(0xFF74BE58)); withTransform({ scale(-1f, 0.86f, Offset.Zero) }) { drawPath(SeasonShapes.blade, Color(0xFF62AE4C)) }
        drawPath(SeasonShapes.tulip, c); drawPath(SeasonShapes.tulip, Color(0xFF7A2F55), alpha = 0.3f, style = SeasonShapes.edge)
        drawOval(Color.White, Offset(-26f, -154f), Size(16f, 40f), alpha = 0.45f)
    }

    private fun DrawScope.sunflower(d: Float) {
        drawLine(Color(0xFF5FA84A), Offset(0f, 0f), Offset(0f, -130f), 12f, StrokeCap.Round)
        drawPath(SeasonShapes.blade, Color(0xFF74BE58)); withTransform({ scale(-0.9f, 0.8f, Offset.Zero) }) { drawPath(SeasonShapes.blade, Color(0xFF62AE4C)) }
        val turn = if (d < 1.4f) { val k = 1f - (1f - d / 1.4f).pow(3); 360f * k } else 0f
        withTransform({ translate(0f, -140f); rotate(turn, Offset.Zero); scale(0.86f, 0.86f, Offset.Zero) }) {
            for (k in 0 until 14) rotate(k * 360f / 14f, Offset.Zero) { drawPath(SeasonShapes.ray, if (k % 2 == 0) Color(0xFFFFCB38) else Color(0xFFFFB321)) }
            drawCircle(SUN_HEART, 37f, Offset.Zero)
            for (k in 0 until 9) drawCircle(Color(0xFFD79A5C), 3.4f, Offset(23f * cos(k * 40f * DEG), 23f * sin(k * 40f * DEG)))
        }
    }

    /** Guirlande lumineuse en travers du haut de l'écran. */
    private fun DrawScope.garland(lean: Float) {
        val span = 168f * dp; val count = (w / span + 0.99f).toInt().coerceAtLeast(2); val step = w / count
        wire.reset(); wire.moveTo(lean - 6f * dp, 0f)
        for (c in 0 until count) wire.quadraticTo((c + 0.5f) * step + lean, 62f * dp, (c + 1) * step + lean, 4f * dp)
        drawPath(wire, Color(0xFF4F7A5E), style = Stroke(2.2f * dp, cap = StrokeCap.Round))
        for (c in 0 until count) for (k in 0 until 5) {
            val u = (k + 0.5f) / 5f; val bx = (c + u) * step + lean; val by = 2f * u * (1f - u) * 62f * dp + 4f * dp * u * u + 5f * dp
            val id = c * 5 + k; val col = id % BULBS.size
            val a = 0.35f + 0.65f * (0.5f + 0.5f * sin(clock * 2.2f + id * 2.1f))
            withTransform({ translate(bx, by + 4f * dp); scale(0.17f * dp, 0.17f * dp, Offset.Zero) }) { drawCircle(BULB_GLOW[col], 100f, Offset.Zero, alpha = a) }
            drawRoundRect(Color(0xFF3F6350), Offset(bx - 2.2f * dp, by - 4f * dp), Size(4.4f * dp, 5f * dp), CornerRadius(1.4f * dp, 1.4f * dp))
            drawOval(BULBS[col], Offset(bx - 4.2f * dp, by), Size(8.4f * dp, 11.5f * dp)); drawOval(Color.White, Offset(bx - 2.4f * dp, by + 2f * dp), Size(2.4f * dp, 4f * dp), alpha = 0.5f + 0.4f * a)
        }
    }
    private val wire = Path()

    private fun DrawScope.fire(j: Int) {
        val a = min(1f, sl[j] * 1.5f); val c = BULBS[sc[j] - 100]
        drawLine(c, Offset(sx[j], sy[j]), Offset(sx[j] - svx[j] * 0.11f, sy[j] - svy[j] * 0.11f), 3.4f * dp * sl[j], StrokeCap.Round, alpha = a * 0.85f)
        drawCircle(Color.White, 2.3f * dp * sl[j], Offset(sx[j], sy[j]), alpha = a)
    }

    private companion object {
        const val CRACK = 0.62f
        val PUMP_STEM = Path().apply { moveTo(-11f, -92f); quadraticTo(-6f, -116f, -20f, -130f); lineTo(2f, -136f); quadraticTo(12f, -114f, 13f, -92f); close() }
        val FIR_BULB = floatArrayOf(-58f, -30f, -24f, -18f, 14f, -22f, 50f, -32f, -40f, -82f, -4f, -74f, 32f, -84f, -20f, -132f, 14f, -130f, 0f, -176f)
    }
}

/** Ce que la saison pose sur un bouton du menu : un bonnet de neige, deux feuilles, ou une fleur. [seed] : chacun le sien. */
internal fun Modifier.seasonTop(look: Look, seed: Int): Modifier = if (look.season == null || look.season == Season.SUMMER) this else drawWithCache {
    val w = size.width; val h = size.height; val u = min(w, h) / 100f
    val rnd = java.util.Random(seed * 53L + 11L)
    /** Bord haut de la découpe (super-ellipse) à la fraction [q] de la largeur. */
    fun rim(q: Float): Float { val s = abs(2f * q - 1f).coerceAtMost(1f); return h * 0.5f * (1f - (1f - s.pow(2.7f)).coerceAtLeast(0f).pow(1f / 2.7f)) + 1.5f * u }
    if (look.snowy) {
        val from = 0.07f; val to = 0.93f; val steps = 26
        val snow = Path(); val shade = Path()
        val p = rnd.nextFloat() * 6f
        fun top(q: Float): Float { val e = ((q - from) * (to - q) / 0.185f).coerceIn(0f, 1f).pow(0.4f); return rim(q) - u * e * (5.2f + 1.6f * sin(q * 9f + p)) }
        fun low(q: Float, more: Float): Float { val e = ((q - from) * (to - q) / 0.185f).coerceIn(0f, 1f).pow(0.4f); return rim(q) + u * e * (5.5f + more + 4.2f * abs(sin(q * 11f + p)) + 1.6f * sin(q * 23f + p)) }
        for ((path, more) in listOf(shade to 2.2f, snow to 0f)) {
            for (k in 0..steps) { val q = from + (to - from) * k / steps; if (k == 0) path.moveTo(q * w, top(q)) else path.lineTo(q * w, top(q)) }
            for (k in steps downTo 0) { val q = from + (to - from) * k / steps; path.lineTo(q * w, low(q, more)) }
            path.close()
        }
        val fill = Brush.verticalGradient(listOf(Color.White, Color(0xFFEAF3FD)), startY = -4f * u, endY = 22f * u)
        onDrawWithContent { drawContent(); drawPath(shade, Color(0xFF6C8FBE), alpha = 0.28f); drawPath(snow, fill) }
    } else {
        val q = if (seed % 2 == 0) 0.2f + 0.1f * rnd.nextFloat() else 0.72f + 0.1f * rnd.nextFloat()
        val turn = rnd.nextFloat() * 50f - 25f; val kind = rnd.nextInt(30)
        onDrawWithContent {
            drawContent()
            if (look.season == Season.AUTUMN) for (k in 0..1) {
                val at = q + (k * 0.12f - 0.05f)
                withTransform({ translate(at * w, rim(at) + 1f * u); rotate(turn + 70f * k - 60f, Offset.Zero); scale(u * (0.115f - 0.025f * k), u * (0.115f - 0.025f * k), Offset.Zero) }) {
                    drawPath(SeasonShapes.leaves[(kind + k) % 3], Color(0xFF5A2A10), alpha = 0.18f, style = Stroke(16f)); drawPath(SeasonShapes.leaves[(kind + k) % 3], LEAF[(kind + 2 * k) % LEAF.size])
                    drawLine(LEAF_VEIN, Offset(0f, -70f), Offset(0f, 118f), 8f, StrokeCap.Round)
                }
            } else for (k in 0..1) {
                val at = q + (k * 0.13f - 0.05f); val c = if ((kind + k) % 2 == 0) Color(0xFFFFB4D0) else Color.White
                withTransform({ translate(at * w, rim(at) + 1.5f * u); rotate(turn, Offset.Zero); scale(u * (0.085f - 0.02f * k), u * (0.085f - 0.02f * k), Offset.Zero) }) {
                    for (m in 0 until 5) rotate(m * 72f, Offset.Zero) { drawOval(Color(0xFFC95C8A), Offset(-31f, -104f), Size(62f, 80f), alpha = 0.3f); drawOval(c, Offset(-27f, -99f), Size(54f, 72f)) }
                    drawCircle(Color(0xFFFFD23F), 27f, Offset.Zero)
                }
            }
        }
    }
}
