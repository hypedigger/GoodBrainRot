package com.goodbrainrot.app.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.garden.GardenGame
import com.goodbrainrot.app.ui.garden.SliceScene
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — interface du mode TRANCHE : HUD entièrement dessiné (chrono à cadran,
// score qui avale des comètes de jus, cœurs qui se brisent, série à feuilles et mèche),
// points qui surgissent à l'endroit de la coupe, bandeaux de combo et de fin.
// Même famille visuelle que le Rush ; un seul Canvas, aucune allocation par image.
// ===========================================================================

private val SL_FONT = FontFamily(Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black))
private val SL_GOLD = Color(0xFFFFC94D)
private val SL_PILL = Color(0xB3261F3A); private val SL_EDGE = Color(0x66FFFFFF)
private val SL_HEART = Color(0xFFFF4D5E); private val SL_HEART_SH = Color(0xFFC22340); private val SL_HEART_LT = Color(0xFFFFA3AE)

/** Ressort amorti (même principe que celui du Rush). */
private class SlSpring(var x: Float, private val k: Float, private val d: Float) {
    var v = 0f; var t = x
    fun step(dt: Float) { v += (k * (t - x) - d * v) * dt; x += v * dt }
}

/** Couleur de la chair de chaque fruit (comètes et points) : pomme, orange, citron, poire, pastèque, fraise. */
private val SL_JUICE = intArrayOf(0xFFFFF1C9.toInt(), 0xFFFFA62B.toInt(), 0xFFFFF06A.toInt(), 0xFFF4F1B0.toInt(), 0xFFFF5A6E.toInt(), 0xFFFF6B7A.toInt())

private class SlUi(typeface: Typeface) {
    val frame = mutableIntStateOf(0)
    // comètes : chaque coupe envoie ses points vers le score
    val cN = 32
    val cT = FloatArray(cN) { -1f }; val cDur = FloatArray(cN); val cx0 = FloatArray(cN); val cy0 = FloatArray(cN); val cx1 = FloatArray(cN); val cy1 = FloatArray(cN)
    val cPts = IntArray(cN); val cCol = IntArray(cN)
    var inFlight = 0
    // mots posés à l'endroit de la coupe (« +45 ×3 », « -25 », « TCHAK ! »)
    val wN = 10
    val wAge = FloatArray(wN) { -1f }; val wX = FloatArray(wN); val wY = FloatArray(wN); val wCol = IntArray(wN); val wSize = FloatArray(wN)
    val wText = arrayOfNulls<String>(wN); val wTilt = FloatArray(wN)
    // bandeau central (combo, nucléaire)
    var bAge = -1f; var bText = ""; var bCol = 0; var bSize = 40f
    // bandeau du laser nucléaire (à part : le combo qu'il déclenche aussitôt ne doit pas l'effacer)
    var nAge = -1f
    // cœurs (Classique) : l'éclat du cœur perdu
    var shownLives = 3; var breakT = -1f; var breakIdx = 0
    var shown = 0f; var lastScore = 0; var shownInt = 0; var scoreText = "0"
    val scoreBump = SlSpring(0f, 300f, 14f); val comboPop = SlSpring(0f, 320f, 13f); val hurt = SlSpring(0f, 260f, 18f); val lifeHurt = SlSpring(0f, 260f, 16f)
    var lastMult = 1; var multText = "x1"
    var timeText = "1:00"; var lastSecs = -1
    var endT = -1f; var endNoLives = false
    var veil = 1f; var veilBrush: Brush? = null; var veilH = 0f
    var vignette: Brush? = null; var vigW = 0f; var vigH = 0f
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textAlign = Paint.Align.CENTER }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textAlign = Paint.Align.CENTER; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; color = 0xFF2B2440.toInt() }
    val pth = Path()
    var scoreCx = 0f; var scoreCy = 0f; var unit = 1f
    private var strokeDp = 0f
    var edgeS = Stroke(width = 1f); var glowS = Stroke(width = 1f); var faceS = Stroke(width = 1f)
    fun strokes(dp: Float) {
        if (strokeDp == dp) return
        strokeDp = dp; edgeS = Stroke(width = 1.2f * dp); glowS = Stroke(width = 3f * dp); faceS = Stroke(width = 2.2f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }

    fun word(text: String, x: Float, y: Float, col: Int, size: Float) {
        var k = 0; var oldest = -1f
        for (i in 0 until wN) { if (wAge[i] < 0f) { k = i; oldest = 99f; break }; if (wAge[i] > oldest) { oldest = wAge[i]; k = i } }
        // deux mots presque au même endroit : le nouveau se pose au-dessus
        var yy = y
        for (i in 0 until wN) if (i != k && wAge[i] in 0f..0.6f && abs(wX[i] - x) < 0.9f * unit && abs(wY[i] - yy) < 0.10f * unit) yy -= 0.12f * unit
        wAge[k] = 0f; wText[k] = text; wX[k] = x; wY[k] = yy; wCol[k] = col; wSize[k] = size; wTilt[k] = (Random.nextFloat() - 0.5f) * 10f
    }
    fun banner(text: String, col: Int, size: Float) { bAge = 0f; bText = text; bCol = col; bSize = size }
    fun comets(x: Float, y: Float, pts: Int, col: Int) {
        if (pts <= 0) return
        val n = (2 + pts / 30).coerceIn(2, 6)
        var left = pts
        for (j in 0 until n) {
            var k = -1
            for (i in 0 until cN) if (cT[i] <= -1f) { k = i; break }
            if (k < 0) break
            val share = if (j == n - 1) left else pts / n
            left -= share
            cT[k] = -0.001f - j * 0.04f
            cDur[k] = 0.40f + Random.nextFloat() * 0.16f
            cx0[k] = x; cy0[k] = y
            cx1[k] = x + (Random.nextFloat() - 0.5f) * 0.9f * unit; cy1[k] = min(y, scoreCy) + (Random.nextFloat() * 0.5f + 0.1f) * abs(y - scoreCy)
            cPts[k] = share; cCol[k] = col; inFlight += share
        }
    }
}

private fun slElastic(t: Float): Float = if (t <= 0f) 0f else if (t >= 1f) 1f else 1f - exp(-6f * t) * cos(t * 11f)

/** Couche de la Tranche posée sur la vue 3D : HUD, points, bandeaux. Ne capte aucun toucher. */
@Composable
internal fun SliceOverlay(g: GardenGame) {
    val ctx = LocalContext.current
    val ui = remember(g) { SlUi(ResourcesCompat.getFont(ctx, R.font.rubik_black) ?: Typeface.DEFAULT_BOLD) }
    val sTriple = stringResource(R.string.gz_triple); val sQuad = stringResource(R.string.gz_quadruple); val sMega = stringResource(R.string.gz_mega)
    val sNuke = stringResource(R.string.gz_nuke); val sTitle = stringResource(R.string.gz_mode_slice); val sEasy = stringResource(R.string.gz_slice_easy)
    val sTimeUp = stringResource(R.string.gz_time_up); val sNoLives = stringResource(R.string.gz_no_lives)
    LaunchedEffect(ui) {
        var last = 0L
        while (true) withFrameNanos { now ->
            val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
            last = now
            val dp = ctx.resources.displayMetrics.density
            while (true) {
                val e = g.sliceUi.poll() ?: break
                val type = e[0]; val x = e[1]; val y = e[2]; val v = e[3].toInt(); val extra = e[4]
                val ok = x >= 0f
                when (type) {
                    SliceScene.UI_PTS -> if (ok) {
                        val n = extra.toInt()
                        ui.word(if (n >= 2) "+$v ×$n" else "+$v", x, y, if (n >= 2) 0xFFB8F04A.toInt() else 0xFFFFFFFF.toInt(), (if (n >= 2) 25f else 22f) * dp)
                        ui.comets(x, y, v, 0xFFC7F06A.toInt())
                    }
                    SliceScene.UI_FRUIT -> if (ok) {
                        val c = SL_JUICE[extra.toInt().coerceIn(0, SL_JUICE.size - 1)]
                        ui.word("+$v", x, y, c, 24f * dp); ui.comets(x, y, v, c)
                    }
                    SliceScene.UI_BEE_OK, SliceScene.UI_NEST_OK -> if (ok) { ui.word("+$v", x, y, 0xFFFFD23F.toInt(), 25f * dp); ui.comets(x, y, v, 0xFFFFD23F.toInt()) }
                    SliceScene.UI_NEST_BAD -> { if (ok) ui.word("-25", x, y, 0xFFFF6B5E.toInt(), 28f * dp); ui.hurt.v += 9f }
                    SliceScene.UI_STING -> { ui.lifeHurt.v += 10f }
                    SliceScene.UI_COMBO -> {
                        val n = v
                        ui.banner(when (n) { 3 -> sTriple; 4 -> sQuad; else -> "$sMega x$n" }, if (n >= 5) 0xFFFF8AD8.toInt() else 0xFFFFD23F.toInt(), (if (n >= 5) 40f else 44f) * dp)
                        ui.comboPop.v += 8f
                    }
                    SliceScene.UI_TCHAK -> if (ok) ui.word("TCHAK !", x, y, 0xFFFFB347.toInt(), 34f * dp)
                    SliceScene.UI_NUKE -> ui.nAge = 0f
                    SliceScene.UI_END -> {
                        // le bandeau de fin prend toute la place : combo, laser et points en cours s'effacent
                        ui.endT = 0f; ui.endNoLives = v == 1; ui.bAge = -1f; ui.nAge = -1f
                        for (i in 0 until ui.wN) if (ui.wAge[i] >= 0f) ui.wAge[i] = max(ui.wAge[i], 0.75f)
                    }
                }
            }
            val m = g.mult
            if (m != ui.lastMult) { if (m > ui.lastMult) ui.comboPop.v += 7f else ui.comboPop.v -= 4f; ui.lastMult = m; ui.multText = "x$m" }
            if (g.lives < ui.shownLives) { ui.breakIdx = g.lives.coerceAtLeast(0); ui.breakT = 0f; ui.shownLives = g.lives }
            if (ui.breakT >= 0f) { ui.breakT += dt; if (ui.breakT > 1.1f) ui.breakT = -1f }
            if (ui.endT >= 0f) ui.endT += dt
            // voile de chargement : le temps que le jardin 3D soit calculé (~1-2 s), puis il s'efface
            if (g.slice?.ready == true) ui.veil = max(0f, ui.veil - dt / 0.45f)
            if (ui.bAge >= 0f) { ui.bAge += dt; if (ui.bAge > 1.5f) ui.bAge = -1f }
            if (ui.nAge >= 0f) { ui.nAge += dt; if (ui.nAge > 1.6f) ui.nAge = -1f }
            for (i in 0 until ui.wN) if (ui.wAge[i] >= 0f) { ui.wAge[i] += dt; if (ui.wAge[i] > 1.0f) ui.wAge[i] = -1f }
            for (i in 0 until ui.cN) {
                if (ui.cT[i] <= -1f) continue
                if (ui.cT[i] < 0f) { ui.cT[i] = min(0f, ui.cT[i] + dt); continue }
                ui.cT[i] += dt / ui.cDur[i]
                if (ui.cT[i] >= 1f) { ui.cT[i] = -1f; ui.inFlight -= ui.cPts[i]; ui.scoreBump.v += 5f }
            }
            if (g.score < ui.lastScore) ui.shown = min(ui.shown, g.score.toFloat())
            ui.lastScore = g.score
            val target = if (ui.endT >= 0f) g.score.toFloat() else (g.score - ui.inFlight).coerceAtLeast(0).toFloat()
            ui.shown += (target - ui.shown) * min(1f, dt * 16f)
            if (abs(target - ui.shown) < 0.6f) ui.shown = target
            val si = ui.shown.roundToInt()
            if (si != ui.shownInt) { ui.shownInt = si; ui.scoreText = si.toString() }
            val secs = kotlin.math.ceil(g.timeLeft.toDouble()).toInt().coerceAtLeast(0)
            if (secs != ui.lastSecs) { ui.lastSecs = secs; ui.timeText = "%d:%02d".format(secs / 60, secs % 60) }
            ui.scoreBump.step(dt); ui.comboPop.step(dt); ui.hurt.step(dt); ui.lifeHurt.step(dt)
            ui.frame.intValue++
        }
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE") val f = ui.frame.intValue
            val w = size.width; val h = size.height
            val dp = density
            ui.unit = min(w, h) * 0.5f
            ui.scoreCx = w - 70f * dp; ui.scoreCy = 33f * dp
            ui.strokes(dp)

            // ---- voile de chargement : ciel de fin d'après-midi, soleil bas, petite lame qui tourne
            if (ui.veil > 0f) {
                if (ui.veilBrush == null || ui.veilH != h) {
                    ui.veilBrush = Brush.verticalGradient(0f to Color(0xFF8E86B0), 0.45f to Color(0xFFF4B9A8), 0.62f to Color(0xFFF7DDA0), 0.63f to Color(0xFF9DBB6A), 1f to Color(0xFF6E9A45))
                    ui.veilH = h
                }
                drawRect(ui.veilBrush!!, alpha = ui.veil)
                drawCircle(Color(0xFFFFF3D0), min(w, h) * 0.09f, Offset(w * 0.3f, h * 0.6f), alpha = ui.veil * 0.85f)
                val a0 = (System.nanoTime() % 1_500_000_000L) / 1_500_000_000f * 360f
                drawArc(Color.White, a0, 250f, false, Offset(w / 2f - 22f * dp, h * 0.45f - 22f * dp), Size(44f * dp, 44f * dp), alpha = ui.veil * 0.9f, style = ui.faceS)
            }

            // ---- voile rouge sur les bords après une piqûre ou un nid
            val fl = g.flash
            if (fl > 0.01f) {
                if (ui.vignette == null || ui.vigW != w || ui.vigH != h) {
                    ui.vignette = Brush.radialGradient(0f to Color.Transparent, 0.62f to Color.Transparent, 1f to Color(0xFFFF2D3A), center = Offset(w / 2f, h / 2f), radius = sqrt(w * w + h * h) / 2f)
                    ui.vigW = w; ui.vigH = h
                }
                drawRect(ui.vignette!!, alpha = (fl * 0.75f).coerceIn(0f, 1f))
            }

            drawSliceHud(ui, g, w, h, dp, sEasy)

            // ---- comètes vers le score
            for (i in 0 until ui.cN) {
                val t = ui.cT[i]
                if (t < 0f) continue
                val col = Color(ui.cCol[i])
                for (k in 3 downTo 0) {
                    val tt = (t - k * 0.06f).coerceIn(0f, 1f)
                    val e = tt * tt * (3f - 2f * tt); val u = 1f - e
                    val x = u * u * ui.cx0[i] + 2f * u * e * ui.cx1[i] + e * e * ui.scoreCx
                    val y = u * u * ui.cy0[i] + 2f * u * e * ui.cy1[i] + e * e * ui.scoreCy
                    val r = (7f - k * 1.4f) * dp
                    if (k == 0) { drawCircle(Color.White, r * 1.9f, Offset(x, y), alpha = 0.3f); drawCircle(col, r, Offset(x, y)); drawCircle(Color.White, r * 0.45f, Offset(x - r * 0.2f, y - r * 0.25f)) }
                    else drawCircle(col, r, Offset(x, y), alpha = 0.55f - k * 0.13f)
                }
            }

            drawIntoCanvas { c ->
                val nc = c.nativeCanvas
                // ---- points posés à l'endroit de la coupe : ils jaillissent, montent et s'effacent.
                // Zone occupée par les bandeaux (combo à 30 %, nucléaire à 20 %) : les points qui y
                // tomberaient passent juste en dessous, pour ne jamais être recouverts.
                val bandOn = ui.bAge >= 0f || ui.nAge >= 0f
                val bandTop = (if (ui.nAge >= 0f) h * 0.20f - 52f * dp else h * 0.30f - 50f * dp)
                val bandBot = if (ui.bAge >= 0f) h * 0.30f + 30f * dp else h * 0.20f + 26f * dp
                for (i in 0 until ui.wN) {
                    val age = ui.wAge[i]
                    if (age < 0f) continue
                    val label = ui.wText[i] ?: continue
                    val ts = ui.wSize[i]
                    ui.fill.textSize = ts
                    val half = ui.fill.measureText(label) / 2f + 8f * dp
                    val x = if (half * 2f < w) ui.wX[i].coerceIn(half, w - half) else w / 2f
                    var y = (ui.wY[i] - 30f * dp - age * 52f * dp).coerceIn(104f * dp, h - 90f * dp)
                    if (bandOn && y > bandTop && y < bandBot + ts) y = bandBot + ts
                    val pop = slElastic(age / 0.26f)
                    val a = ((1.0f - age) / 0.25f).coerceIn(0f, 1f)
                    nc.save(); nc.translate(x, y); nc.scale(pop, pop); nc.rotate(ui.wTilt[i] * 0.5f - 3f)
                    ui.stroke.textSize = ts; ui.stroke.strokeWidth = ts * 0.24f; ui.stroke.alpha = (a * 255).toInt()
                    ui.fill.color = ui.wCol[i]; ui.fill.alpha = (a * 255).toInt()
                    nc.drawText(label, 0f, ts * 0.07f, ui.stroke); nc.drawText(label, 0f, 0f, ui.stroke); nc.drawText(label, 0f, 0f, ui.fill)
                    nc.restore()
                }
                // ---- bandeau central : combo ou laser nucléaire (rebondit, vibre, s'envole)
                if (ui.bAge >= 0f) {
                    val age = ui.bAge
                    var ts = ui.bSize
                    ui.fill.textSize = ts
                    val tw = ui.fill.measureText(ui.bText)
                    if (tw > w - 36f * dp) ts *= (w - 36f * dp) / tw
                    val pop = slElastic(age / 0.40f)
                    val a = ((1.5f - age) / 0.3f).coerceIn(0f, 1f)
                    val rise = if (age > 1.1f) (age - 1.1f) * 90f * dp else 0f
                    nc.save(); nc.translate(w / 2f, h * 0.30f - rise); nc.scale(pop, pop); nc.rotate(-4f + sin(age * 14f) * 2f * (1f - min(1f, age)))
                    drawBigText(ui, nc, ui.bText, ts, ui.bCol, a)
                    nc.restore()
                }
                // ---- « NUCLÉAIRE ! » au-dessus du bandeau de combo
                if (ui.nAge >= 0f) {
                    val age = ui.nAge
                    var ts = 46f * dp
                    ui.fill.textSize = ts
                    val tw = ui.fill.measureText(sNuke)
                    if (tw > w - 36f * dp) ts *= (w - 36f * dp) / tw
                    val pop = slElastic(age / 0.35f)
                    val a = ((1.6f - age) / 0.3f).coerceIn(0f, 1f)
                    nc.save(); nc.translate(w / 2f + sin(age * 60f) * 4f * dp * (1f - min(1f, age * 2f)), h * 0.20f); nc.scale(pop, pop); nc.rotate(3f)
                    drawBigText(ui, nc, sNuke, ts, 0xFF9CFF6B.toInt(), a)
                    nc.restore()
                }
                // ---- titre d'ouverture « Tranche ! »
                val el = g.elapsed
                if (!g.over && el < 1.7f && (g.slice?.ready == true)) {
                    var ts = 54f * dp
                    ui.fill.textSize = ts
                    val tw = ui.fill.measureText(sTitle)
                    if (tw > w - 48f * dp) ts *= (w - 48f * dp) / tw
                    val pop = slElastic(el / 0.5f)
                    val a = ((1.7f - el) / 0.35f).coerceIn(0f, 1f)
                    nc.save(); nc.translate(w / 2f, h * 0.30f - max(0f, el - 1.25f) * 120f * dp); nc.scale(pop, pop); nc.rotate(-5f)
                    drawBigText(ui, nc, sTitle, ts, 0xFFB8F04A.toInt(), a)
                    nc.restore()
                }
                // ---- fin de partie : « Temps écoulé ! » ou « Piqué 3 fois ! »
                if (ui.endT >= 0f) {
                    val label = if (ui.endNoLives) sNoLives else sTimeUp
                    var ts = 40f * dp
                    ui.fill.textSize = ts
                    val tw = ui.fill.measureText(label)
                    if (tw > w - 40f * dp) ts *= (w - 40f * dp) / tw
                    val pop = slElastic(ui.endT / 0.45f)
                    nc.save(); nc.translate(w / 2f, h * 0.36f); nc.scale(pop, pop); nc.rotate(-3f)
                    drawBigText(ui, nc, label, ts, if (ui.endNoLives) 0xFFFF7A6B.toInt() else 0xFFFFD23F.toInt(), 1f)
                    nc.restore()
                }
            }
        }
        // ---- consignes du début (texte long : il passe à la ligne tout seul)
        val hintStyle = TextStyle(fontFamily = SL_FONT, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, color = Color.White,
            shadow = Shadow(Color(0xD0201A30), Offset(0f, 2f), 8f))
        Text(stringResource(R.string.gz_swipe_hint), style = hintStyle, modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 78.dp, start = 28.dp, end = 28.dp)
            .graphicsLayer { @Suppress("UNUSED_VARIABLE") val f = ui.frame.intValue; val e = g.elapsed
                alpha = if (g.over || g.slice?.ready != true) 0f else min(((e - 0.9f) / 0.4f).coerceIn(0f, 1f), ((4.8f - e) / 0.5f).coerceIn(0f, 1f)) })
        // Classique seulement : en Facile, abeilles et nids rapportent des points
        if (!g.easy) Text(stringResource(R.string.gz_bees_hint), style = hintStyle.copy(color = Color(0xFFFFE28A)), modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 78.dp, start = 28.dp, end = 28.dp)
            .graphicsLayer { @Suppress("UNUSED_VARIABLE") val f = ui.frame.intValue; val e = g.elapsed; alpha = if (g.over) 0f else min(((e - 5.2f) / 0.4f).coerceIn(0f, 1f), ((8.6f - e) / 0.5f).coerceIn(0f, 1f)) })
    }
}

/** Gros texte Rubik cerné d'encre, avec une ombre portée (centré sur l'origine). */
private fun drawBigText(ui: SlUi, nc: android.graphics.Canvas, label: String, ts: Float, col: Int, a: Float) {
    ui.stroke.textSize = ts; ui.stroke.strokeWidth = ts * 0.26f; ui.stroke.alpha = (a * 255).toInt()
    ui.fill.textSize = ts
    ui.fill.color = 0xFF2B2440.toInt(); ui.fill.alpha = (a * 110).toInt()
    nc.drawText(label, 0f, ts * 0.14f, ui.stroke)
    nc.drawText(label, 0f, ts * 0.06f, ui.stroke); nc.drawText(label, 0f, 0f, ui.stroke)
    ui.fill.color = col; ui.fill.alpha = (a * 255).toInt()
    nc.drawText(label, 0f, 0f, ui.fill)
    // reflet clair sur le haut des lettres
    ui.fill.color = 0xFFFFFFFF.toInt(); ui.fill.alpha = (a * 70).toInt()
    nc.save(); nc.clipRect(-2000f, -ts, 2000f, -ts * 0.42f); nc.drawText(label, 0f, 0f, ui.fill); nc.restore()
}

private fun DrawScope.slPill(ui: SlUi, x: Float, y: Float, w: Float, h: Float, dp: Float, glow: Color = Color.Transparent, glowA: Float = 0f) {
    val r = CornerRadius(h / 2f, h / 2f)
    drawRoundRect(Color(0x33000000), Offset(x, y + 2.5f * dp), Size(w, h), r)
    drawRoundRect(SL_PILL, Offset(x, y), Size(w, h), r)
    drawRoundRect(Color(0x1FFFFFFF), Offset(x + 3f * dp, y + 2f * dp), Size(w - 6f * dp, h * 0.42f), CornerRadius(h * 0.3f, h * 0.3f))
    drawRoundRect(SL_EDGE, Offset(x, y), Size(w, h), r, style = ui.edgeS)
    if (glowA > 0.01f) drawRoundRect(glow, Offset(x, y), Size(w, h), r, style = ui.glowS, alpha = glowA.coerceIn(0f, 1f))
}

/** Cœur dessiné (centre, demi-largeur [s]) ; [half] -1 moitié gauche, 1 moitié droite, 0 entier. */
private fun DrawScope.slHeart(ui: SlUi, cx: Float, cy: Float, s: Float, fillC: Color, alpha: Float, half: Int = 0) {
    ui.pth.rewind()
    if (half <= 0) {
        ui.pth.moveTo(cx, cy + 0.95f * s); ui.pth.cubicTo(cx - 0.55f * s, cy + 0.5f * s, cx - 1.05f * s, cy + 0.1f * s, cx - 1.0f * s, cy - 0.35f * s)
        ui.pth.cubicTo(cx - 0.95f * s, cy - 0.95f * s, cx - 0.2f * s, cy - 1.05f * s, cx, cy - 0.5f * s)
        if (half < 0) { ui.pth.lineTo(cx + 0.12f * s, cy - 0.1f * s); ui.pth.lineTo(cx - 0.1f * s, cy + 0.25f * s); ui.pth.lineTo(cx + 0.05f * s, cy + 0.6f * s); ui.pth.close() }
    }
    if (half == 0) {
        // cœur entier : on poursuit le même contour (haut du milieu → lobe droit → pointe), sans fêlure
        ui.pth.cubicTo(cx + 0.2f * s, cy - 1.05f * s, cx + 0.95f * s, cy - 0.95f * s, cx + 1.0f * s, cy - 0.35f * s)
        ui.pth.cubicTo(cx + 1.05f * s, cy + 0.1f * s, cx + 0.55f * s, cy + 0.5f * s, cx, cy + 0.95f * s)
        ui.pth.close()
    } else if (half > 0) {
        // moitié droite : fêlure du haut vers la pointe, puis lobe droit parcouru à l'envers
        ui.pth.moveTo(cx, cy - 0.5f * s); ui.pth.lineTo(cx + 0.12f * s, cy - 0.1f * s); ui.pth.lineTo(cx - 0.1f * s, cy + 0.25f * s); ui.pth.lineTo(cx + 0.05f * s, cy + 0.6f * s); ui.pth.lineTo(cx, cy + 0.95f * s)
        ui.pth.cubicTo(cx + 0.55f * s, cy + 0.5f * s, cx + 1.05f * s, cy + 0.1f * s, cx + 1.0f * s, cy - 0.35f * s)
        ui.pth.cubicTo(cx + 0.95f * s, cy - 0.95f * s, cx + 0.2f * s, cy - 1.05f * s, cx, cy - 0.5f * s)
        ui.pth.close()
    }
    drawPath(ui.pth, fillC, alpha = alpha)
    drawPath(ui.pth, Color(0xFF2B2440), alpha = alpha * 0.9f, style = ui.faceS)
}

private fun DrawScope.drawSliceHud(ui: SlUi, g: GardenGame, w: Float, h: Float, dp: Float, sEasy: String) {
    // ================= chrono (à droite du bouton retour) : cadran dessiné, aiguille qui tourne
    val secs = ui.lastSecs.coerceAtLeast(0)
    val hurry = secs <= 10 && !g.over
    val beat = if (hurry) 0.5f + 0.5f * sin(g.elapsed * 12f) else 0f
    val tx = 62f * dp; val ty = 12f * dp; val th = 38f * dp; val tw = 104f * dp
    slPill(ui, tx, ty, tw, th, dp, Color(0xFFFF5A4D), beat * 0.9f)
    val ccx = tx + 21f * dp; val ccy = ty + th / 2f + 1.5f * dp; val cr = 10.5f * dp
    drawRoundRect(Color.White, Offset(ccx - 2.6f * dp, ccy - cr - 5f * dp), Size(5.2f * dp, 5f * dp), CornerRadius(1.5f * dp, 1.5f * dp))
    drawCircle(Color.White, cr, Offset(ccx, ccy))
    drawCircle(if (hurry) Color(0xFFFF5A4D) else Color(0xFF3FA45B), cr - 2.4f * dp, Offset(ccx, ccy))
    drawArc(Color(0x66FFFFFF), -90f, 360f * (g.timeLeft / g.DURATION).coerceIn(0f, 1f), true, Offset(ccx - cr + 2.4f * dp, ccy - cr + 2.4f * dp), Size((cr - 2.4f * dp) * 2f, (cr - 2.4f * dp) * 2f))
    val ha = (g.timeLeft % 60f) / 60f * 2f * PI.toFloat()
    drawLine(Color.White, Offset(ccx, ccy), Offset(ccx + sin(ha) * (cr - 4.2f * dp), ccy - cos(ha) * (cr - 4.2f * dp)), strokeWidth = 2.2f * dp, cap = StrokeCap.Round)
    drawCircle(Color.White, 1.6f * dp, Offset(ccx, ccy))

    // ================= vies (Classique) ou pastille « Facile » (en bas à gauche)
    val lh = 46f * dp; val ly = h - 20f * dp - lh
    if (!g.easy) {
        val lw = 124f * dp
        val shk = sin(g.elapsed * 70f) * ui.lifeHurt.x.coerceIn(-1f, 1f) * 6f * dp
        slPill(ui, 12f * dp + shk, ly, lw, lh, dp, Color(0xFFFF5A4D), abs(ui.lifeHurt.x).coerceAtMost(1f))
        for (i in 0 until 3) {
            val hx = 12f * dp + shk + 26f * dp + i * 36f * dp; val hy = ly + lh / 2f + 1f * dp
            val alive = i < g.lives
            if (alive) {
                // le dernier cœur bat quand il ne reste qu'une vie
                val pulse = if (g.lives == 1 && !g.over) 1f + 0.12f * abs(sin(g.elapsed * 5f)) else 1f
                val s = 12f * dp * pulse
                slHeart(ui, hx, hy, s, SL_HEART, 1f)
                drawCircle(SL_HEART_LT, s * 0.22f, Offset(hx - s * 0.48f, hy - s * 0.42f))
                drawLine(SL_HEART_SH, Offset(hx + s * 0.25f, hy + s * 0.55f), Offset(hx + s * 0.62f, hy + s * 0.12f), strokeWidth = 2f * dp, cap = StrokeCap.Round, alpha = 0.7f)
            } else if (ui.breakT >= 0f && i == ui.breakIdx) {
                // le cœur perdu se brise en deux moitiés qui tombent
                val t = ui.breakT
                val pop = if (t < 0.12f) 1f + t / 0.12f * 0.35f else 1.35f
                val s = 12f * dp * pop
                if (t < 0.12f) slHeart(ui, hx, hy, s, SL_HEART, 1f)
                else {
                    val u = t - 0.12f
                    val a = (1f - u / 0.95f).coerceIn(0f, 1f)
                    for (side in -1..1 step 2) withTransform({ translate(side * u * 26f * dp, u * u * 120f * dp - u * 30f * dp); rotate(side * u * 120f, Offset(hx, hy)) }) {
                        slHeart(ui, hx, hy, s, SL_HEART, a, half = side)
                    }
                }
                slHeart(ui, hx, hy, 12f * dp, Color(0x33FFFFFF), 1f)
            } else slHeart(ui, hx, hy, 12f * dp, Color(0x33FFFFFF), 1f)
        }
    } else {
        ui.fill.textSize = 19f * dp
        val tw2 = ui.fill.measureText(sEasy)
        val lw = tw2 + 62f * dp
        slPill(ui, 12f * dp, ly, lw, lh, dp)
        // visage souriant dessiné
        val fx = 12f * dp + 25f * dp; val fy = ly + lh / 2f
        drawCircle(Color(0xFFB8F04A), 13f * dp, Offset(fx, fy))
        drawCircle(Color(0xFF2B2440), 13f * dp, Offset(fx, fy), style = ui.faceS)
        drawCircle(Color(0xFF2B2440), 1.9f * dp, Offset(fx - 4.5f * dp, fy - 3f * dp)); drawCircle(Color(0xFF2B2440), 1.9f * dp, Offset(fx + 4.5f * dp, fy - 3f * dp))
        drawArc(Color(0xFF2B2440), 20f, 140f, false, Offset(fx - 6.5f * dp, fy - 5f * dp), Size(13f * dp, 12f * dp), style = ui.faceS)
        drawIntoCanvas { c ->
            ui.fill.color = 0xFFFFFFFF.toInt(); ui.fill.alpha = 255
            c.nativeCanvas.drawText(sEasy, 12f * dp + 46f * dp + tw2 / 2f, fy + 7f * dp, ui.fill)
        }
    }

    drawIntoCanvas { c ->
        val nc = c.nativeCanvas
        ui.fill.textSize = 20f * dp; ui.fill.alpha = 255; ui.fill.color = if (hurry) 0xFFFF8A80.toInt() else 0xFFFFFFFF.toInt()
        nc.drawText(ui.timeText, tx + 66f * dp, ty + th / 2f + 7f * dp, ui.fill)

        // ================= score (en haut à droite) : gonfle à chaque comète, rougit sur une pénalité
        ui.fill.textSize = 25f * dp
        val sw = max(ui.fill.measureText(ui.scoreText), 22f * dp)
        val cw = sw + 58f * dp; val ch = 44f * dp
        val bump = 1f + ui.scoreBump.x.coerceIn(-0.4f, 1.5f) * 0.10f
        val hx = sin(g.elapsed * 60f) * ui.hurt.x.coerceIn(-1f, 1f) * 5f * dp
        nc.save(); nc.translate(w - 12f * dp - cw / 2f + hx, 11f * dp + ch / 2f); nc.scale(bump, bump)
        slPill(ui, -cw / 2f, -ch / 2f, cw, ch, dp, if (ui.hurt.x > 0.05f) Color(0xFFFF5A4D) else SL_GOLD, max(abs(ui.hurt.x), ui.scoreBump.x * 0.5f))
        // icône : quartier de fruit (écorce, chair, pépins)
        val ix = -cw / 2f + 23f * dp
        drawCircle(Color(0x40000000), 13f * dp, Offset(ix, 2f * dp))
        drawArc(Color(0xFF3FA45B), 180f, 180f, true, Offset(ix - 14f * dp, -10f * dp), Size(28f * dp, 28f * dp))
        drawArc(Color(0xFFFFF4D6), 180f, 180f, true, Offset(ix - 11.5f * dp, -7.5f * dp), Size(23f * dp, 23f * dp))
        drawArc(Color(0xFFFF5A6E), 180f, 180f, true, Offset(ix - 10f * dp, -6f * dp), Size(20f * dp, 20f * dp))
        for (k in 0 until 3) drawOval(Color(0xFF2B2440), Offset(ix - 6f * dp + k * 5f * dp, -1f * dp - (if (k == 1) 2.5f else 0f) * dp), Size(2.2f * dp, 3.2f * dp))
        ui.stroke.textSize = 25f * dp; ui.stroke.strokeWidth = 4.5f * dp; ui.stroke.alpha = 255
        ui.fill.color = if (ui.hurt.x > 0.15f) 0xFFFF8A80.toInt() else 0xFFFFD23F.toInt()
        val tcx = -cw / 2f + 42f * dp + sw / 2f
        nc.drawText(ui.scoreText, tcx, 9f * dp, ui.stroke); nc.drawText(ui.scoreText, tcx, 9f * dp, ui.fill)
        nc.restore()

        // ================= série (en bas à droite) : multiplicateur, 5 feuilles jusqu'au suivant, mèche de temps
        val pw = 136f * dp; val ph = 46f * dp
        val px = w - 12f * dp - pw; val py = h - 20f * dp - ph
        val pop = 1f + ui.comboPop.x.coerceIn(-0.5f, 1.5f) * 0.14f
        val active = g.combo > 0
        nc.save(); nc.translate(px + pw / 2f, py + ph / 2f); nc.scale(pop, pop); nc.translate(-pw / 2f, -ph / 2f)
        slPill(ui, 0f, 0f, pw, ph, dp, SL_GOLD, if (g.mult > 1) 0.35f + 0.25f * sin(g.elapsed * 6f) else 0f)
        ui.fill.textSize = 24f * dp; ui.stroke.textSize = 24f * dp; ui.stroke.strokeWidth = 4.5f * dp
        ui.fill.color = if (g.mult > 1) 0xFFFFD23F.toInt() else if (active) 0xFFFFFFFF.toInt() else 0x99FFFFFF.toInt()
        nc.drawText(ui.multText, 30f * dp, ph / 2f + 8.5f * dp, ui.stroke); nc.drawText(ui.multText, 30f * dp, ph / 2f + 8.5f * dp, ui.fill)
        val filled = if (g.mult >= 6) 5 else g.combo % 5
        for (i in 0 until 5) {
            val lx = 62f * dp + i * 14f * dp; val lyy = ph / 2f - 5f * dp
            val on = i < filled
            ui.pth.rewind(); ui.pth.moveTo(lx - 4.5f * dp, lyy + 5.5f * dp); ui.pth.cubicTo(lx - 6.5f * dp, lyy - 3f * dp, lx, lyy - 7.5f * dp, lx + 5.5f * dp, lyy - 6f * dp)
            ui.pth.cubicTo(lx + 6.5f * dp, lyy + 1f * dp, lx + 1f * dp, lyy + 6f * dp, lx - 4.5f * dp, lyy + 5.5f * dp); ui.pth.close()
            drawPath(ui.pth, if (on) Color(0xFFA6E04A) else Color(0x40FFFFFF))
            if (on) drawLine(Color(0xFFF0FFC8), Offset(lx - 3f * dp, lyy + 4f * dp), Offset(lx + 3.5f * dp, lyy - 4f * dp), strokeWidth = 1.1f * dp, cap = StrokeCap.Round)
        }
        val bx = 56f * dp; val bw = 68f * dp; val by = ph / 2f + 8f * dp
        drawRoundRect(Color(0x40FFFFFF), Offset(bx, by), Size(bw, 5f * dp), CornerRadius(2.5f * dp, 2.5f * dp))
        val k = if (active) (g.comboTimer / 2.2f).coerceIn(0f, 1f) else 0f
        if (k > 0f) drawRoundRect(if (k < 0.3f) Color(0xFFFF8A65) else SL_GOLD, Offset(bx, by), Size(max(5f * dp, bw * k), 5f * dp), CornerRadius(2.5f * dp, 2.5f * dp))
        nc.restore()
    }
}
