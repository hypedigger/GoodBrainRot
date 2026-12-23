package com.goodbrainrot.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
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
import com.goodbrainrot.app.ui.garden.TopiaryScene
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — interface du mode TOPIAIRE : HUD entièrement dessiné, de la même famille
// que celui de la Tranche et du Rush (chrono à cadran, score qui avale des comètes, série à
// feuilles), compteur de pousses à couper, jauge de l'arrosoir, flèche qui invite à tourner
// la plante, bandeaux « 98 %  Parfait ! » et « Tout fleuri ! ». Un seul Canvas, sans émoji.
// ===========================================================================

private val TP_FONT = FontFamily(Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black))
private val TP_GOLD = Color(0xFFFFC94D)
private val TP_PILL = Color(0xB3261F3A); private val TP_EDGE = Color(0x66FFFFFF)
private val TP_INK = Color(0xFF2B2440)
private val TP_ORANGE = Color(0xFFFF9A3C)

private class TpSpring(var x: Float, private val k: Float, private val d: Float) {
    var v = 0f; var t = x
    fun step(dt: Float) { v += (k * (t - x) - d * v) * dt; x += v * dt }
}

private class TpUi(typeface: Typeface) {
    val frame = mutableIntStateOf(0)
    val cN = 32
    val cT = FloatArray(cN) { -1f }; val cDur = FloatArray(cN); val cx0 = FloatArray(cN); val cy0 = FloatArray(cN); val cx1 = FloatArray(cN); val cy1 = FloatArray(cN)
    val cPts = IntArray(cN); val cCol = IntArray(cN)
    var inFlight = 0
    val wN = 12
    val wAge = FloatArray(wN) { -1f }; val wX = FloatArray(wN); val wY = FloatArray(wN); val wCol = IntArray(wN); val wSize = FloatArray(wN)
    val wText = arrayOfNulls<String>(wN); val wTilt = FloatArray(wN)
    // bandeau central : plante finie (« 98 %  Parfait ! » + prime) ou « Tout fleuri ! »
    var bAge = -1f; var bText = ""; var bSub = ""; var bCol = 0
    var nAge = -1f
    var shown = 0f; var lastScore = 0; var shownInt = 0; var scoreText = "0"
    val scoreBump = TpSpring(0f, 300f, 14f); val comboPop = TpSpring(0f, 320f, 13f); val hurt = TpSpring(0f, 260f, 18f); val leftPop = TpSpring(0f, 320f, 14f)
    val water = TpSpring(0f, 160f, 20f)
    var lastMult = 1; var multText = "x1"
    var timeText = "1:00"; var lastSecs = -1
    var lastLeft = -1; var leftText = "0"; var lastDone = -1; var doneText = "0"
    var endT = -1f
    var burstN = 0; var burstSum = 0; var burstX = 0f; var burstY = 0f
    var rotSeen = 0f
    var veil = 1f; var veilBrush: Brush? = null; var veilH = 0f
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textAlign = Paint.Align.CENTER }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textAlign = Paint.Align.CENTER; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; color = 0xFF2B2440.toInt() }
    val pth = Path()
    var scoreCx = 0f; var scoreCy = 0f; var unit = 1f
    private var strokeDp = 0f
    var edgeS = Stroke(width = 1f); var glowS = Stroke(width = 1f); var faceS = Stroke(width = 1f); var arrowS = Stroke(width = 1f); var arrowInk = Stroke(width = 1f)
    fun strokes(dp: Float) {
        if (strokeDp == dp) return
        strokeDp = dp; edgeS = Stroke(width = 1.2f * dp); glowS = Stroke(width = 3f * dp); faceS = Stroke(width = 2.2f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
        arrowS = Stroke(width = 5f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round); arrowInk = Stroke(width = 9f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }

    fun word(text: String, x: Float, y: Float, col: Int, size: Float) {
        var k = 0; var oldest = -1f
        for (i in 0 until wN) { if (wAge[i] < 0f) { k = i; oldest = 99f; break }; if (wAge[i] > oldest) { oldest = wAge[i]; k = i } }
        var yy = y
        for (i in 0 until wN) if (i != k && wAge[i] in 0f..0.6f && abs(wX[i] - x) < 0.9f * unit && abs(wY[i] - yy) < 0.10f * unit) yy -= 0.12f * unit
        wAge[k] = 0f; wText[k] = text; wX[k] = x; wY[k] = yy; wCol[k] = col; wSize[k] = size; wTilt[k] = (Random.nextFloat() - 0.5f) * 10f
    }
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

private fun tpElastic(t: Float): Float = if (t <= 0f) 0f else if (t >= 1f) 1f else 1f - exp(-6f * t) * cos(t * 11f)

/** Couche de la Topiaire posée sur la vue 3D : HUD, points, bandeaux. Ne capte aucun toucher. */
@Composable
internal fun TopiaryOverlay(g: GardenGame) {
    val ctx = LocalContext.current
    val ui = remember(g) { TpUi(ResourcesCompat.getFont(ctx, R.font.rubik_black) ?: Typeface.DEFAULT_BOLD) }
    val sPerfect = stringResource(R.string.gz_bush_done); val sGreat = stringResource(R.string.gz_great); val sGood = stringResource(R.string.gz_good)
    val sBloom = stringResource(R.string.gz_bloom); val sNuke = stringResource(R.string.gz_nuke); val sTitle = stringResource(R.string.gz_mode_zen)
    val sTimeUp = stringResource(R.string.gz_time_up); val sWater = stringResource(R.string.gz_water_hint)
    // la consigne de rotation commence par un émoji dans les traductions : la flèche est dessinée, on garde le texte
    val sRotate = remember(ctx) { ctx.getString(R.string.gz_rotate_hint).filter { it.isLetterOrDigit() || it.isWhitespace() || it in ".,!?'’-:;" }.trim() }
    LaunchedEffect(ui) {
        var last = 0L
        while (true) withFrameNanos { now ->
            val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
            last = now
            val dp = ctx.resources.displayMetrics.density
            ui.burstN = 0; ui.burstSum = 0; ui.burstX = 0f; ui.burstY = 0f
            while (true) {
                val e = g.zenUi.poll() ?: break
                val type = e[0]; val x = e[1]; val y = e[2]; val v = e[3].toInt(); val extra = e[4]
                val ok = x >= 0f
                when (type) {
                    TopiaryScene.UI_PTS -> if (ok) {
                        // au-delà de quatre coupes dans la même image (tronçonneuse nucléaire) : un seul total, posé au milieu
                        ui.burstN++
                        if (ui.burstN <= 4) {
                            val m = extra.toInt()
                            ui.word("+$v", x, y, if (m >= 2) 0xFFFFD23F.toInt() else 0xFFFFFFFF.toInt(), (if (m >= 2) 25f else 22f) * dp)
                            ui.comets(x, y, v, 0xFFFFA64D.toInt())
                        } else {
                            ui.burstSum += v; ui.burstX += x; ui.burstY += y
                            ui.comets(x, y, v, 0xFFFFA64D.toInt())
                        }
                    }
                    TopiaryScene.UI_BAD -> { if (ok) ui.word("-$v", x, y, 0xFFFF6B5E.toInt(), 26f * dp); ui.hurt.v += 9f }
                    TopiaryScene.UI_DONE -> {
                        val bonus = extra.toInt()
                        ui.bAge = 0f; ui.bText = "$v %  " + (if (v >= 95) sPerfect else if (v >= 80) sGreat else sGood); ui.bSub = "+$bonus"
                        ui.bCol = if (v >= 95) 0xFFFFD23F.toInt() else if (v >= 80) 0xFFB8F04A.toInt() else 0xFFFFFFFF.toInt()
                        ui.comets(ui.unit, ui.unit * 1.3f, bonus, 0xFFFFD23F.toInt())
                    }
                    TopiaryScene.UI_BLOOM -> {
                        ui.bAge = 0f; ui.bText = sBloom; ui.bSub = "+$v"; ui.bCol = 0xFFFF9EC8.toInt()
                        ui.comets(ui.unit, ui.unit * 1.3f, v, 0xFFFF9EC8.toInt())
                    }
                    TopiaryScene.UI_TCHAK -> if (ok) ui.word("TCHAK !", x, y, 0xFFFFB347.toInt(), 34f * dp)
                    TopiaryScene.UI_NUKE -> ui.nAge = 0f
                    TopiaryScene.UI_END -> {
                        ui.endT = 0f; ui.bAge = -1f; ui.nAge = -1f
                        for (i in 0 until ui.wN) if (ui.wAge[i] >= 0f) ui.wAge[i] = max(ui.wAge[i], 0.75f)
                    }
                }
            }
            if (ui.burstN > 4) {
                val k = (ui.burstN - 4).toFloat()
                ui.word("+${ui.burstSum}", ui.burstX / k, ui.burstY / k, 0xFFFFD23F.toInt(), 34f * dp)
            }
            val m = g.mult
            if (m != ui.lastMult) { if (m > ui.lastMult) ui.comboPop.v += 7f else ui.comboPop.v -= 4f; ui.lastMult = m; ui.multText = "x$m" }
            val left = g.outsideLeft.coerceAtLeast(0)
            if (left != ui.lastLeft) { if (ui.lastLeft >= 0 && left < ui.lastLeft) ui.leftPop.v += 6f; ui.lastLeft = left; ui.leftText = left.toString() }
            if (g.bushesDone != ui.lastDone) { ui.lastDone = g.bushesDone; ui.doneText = g.bushesDone.toString() }
            if (ui.endT >= 0f) ui.endT += dt
            if (g.topiary?.ready == true) ui.veil = max(0f, ui.veil - dt / 0.45f)
            if (ui.bAge >= 0f) { ui.bAge += dt; if (ui.bAge > 1.9f) ui.bAge = -1f }
            if (ui.nAge >= 0f) { ui.nAge += dt; if (ui.nAge > 1.6f) ui.nAge = -1f }
            if (g.manualRotT > 0f) ui.rotSeen = min(1f, ui.rotSeen + dt * 3f)
            ui.water.t = if (g.waterPhase >= 0f && !g.over) 1f else 0f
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
            ui.scoreBump.step(dt); ui.comboPop.step(dt); ui.hurt.step(dt); ui.leftPop.step(dt); ui.water.step(dt)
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

            // ---- voile de chargement : ciel de printemps, gravier clair, petite lame qui tourne
            if (ui.veil > 0f) {
                if (ui.veilBrush == null || ui.veilH != h) {
                    ui.veilBrush = Brush.verticalGradient(0f to Color(0xFF6FA8E8), 0.36f to Color(0xFFCFE6F7), 0.40f to Color(0xFFF1EDE2), 0.44f to Color(0xFFE9E3D4), 1f to Color(0xFFD8D0BC))
                    ui.veilH = h
                }
                drawRect(ui.veilBrush!!, alpha = ui.veil)
                val a0 = (System.nanoTime() % 1_500_000_000L) / 1_500_000_000f * 360f
                drawArc(Color.White, a0, 250f, false, Offset(w / 2f - 22f * dp, h * 0.45f - 22f * dp), Size(44f * dp, 44f * dp), alpha = ui.veil * 0.9f, style = ui.faceS)
                drawArc(TP_INK, a0, 250f, false, Offset(w / 2f - 22f * dp, h * 0.45f - 22f * dp), Size(44f * dp, 44f * dp), alpha = ui.veil * 0.25f, style = ui.edgeS)
            }

            drawTopiaryHud(ui, g, w, h, dp, sWater, sRotate)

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
                // ---- points posés à l'endroit de la coupe
                val bandOn = ui.bAge >= 0f || ui.nAge >= 0f
                val bandTop = h * 0.20f - 52f * dp
                val bandBot = h * 0.26f + 64f * dp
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
                    val pop = tpElastic(age / 0.26f)
                    val a = ((1.0f - age) / 0.25f).coerceIn(0f, 1f)
                    nc.save(); nc.translate(x, y); nc.scale(pop, pop); nc.rotate(ui.wTilt[i] * 0.5f - 3f)
                    ui.stroke.textSize = ts; ui.stroke.strokeWidth = ts * 0.24f; ui.stroke.alpha = (a * 255).toInt()
                    ui.fill.color = ui.wCol[i]; ui.fill.alpha = (a * 255).toInt()
                    nc.drawText(label, 0f, ts * 0.07f, ui.stroke); nc.drawText(label, 0f, 0f, ui.stroke); nc.drawText(label, 0f, 0f, ui.fill)
                    nc.restore()
                }
                // ---- bandeau : plante finie (précision + prime) ou « Tout fleuri ! »
                if (ui.bAge >= 0f) {
                    val age = ui.bAge
                    var ts = 40f * dp
                    ui.fill.textSize = ts
                    val tw = ui.fill.measureText(ui.bText)
                    if (tw > w - 36f * dp) ts *= (w - 36f * dp) / tw
                    val pop = tpElastic(age / 0.40f)
                    val a = ((1.9f - age) / 0.3f).coerceIn(0f, 1f)
                    val rise = if (age > 1.5f) (age - 1.5f) * 90f * dp else 0f
                    val by0 = if (ui.nAge >= 0f) max(h * 0.26f, h * 0.16f + 62f * dp) else h * 0.26f
                    nc.save(); nc.translate(w / 2f, by0 - rise); nc.scale(pop, pop); nc.rotate(-4f + sin(age * 14f) * 2f * (1f - min(1f, age)))
                    tpBigText(ui, nc, ui.bText, ts, ui.bCol, a)
                    nc.restore()
                    val pop2 = tpElastic((age - 0.18f) / 0.35f)
                    if (pop2 > 0f) {
                        nc.save(); nc.translate(w / 2f, by0 + 48f * dp - rise); nc.scale(pop2, pop2); nc.rotate(3f)
                        tpBigText(ui, nc, ui.bSub, 32f * dp, 0xFFFFFFFF.toInt(), a)
                        nc.restore()
                    }
                }
                if (ui.nAge >= 0f) {
                    val age = ui.nAge
                    var ts = 46f * dp
                    ui.fill.textSize = ts
                    val tw = ui.fill.measureText(sNuke)
                    if (tw > w - 36f * dp) ts *= (w - 36f * dp) / tw
                    val pop = tpElastic(age / 0.35f)
                    val a = ((1.6f - age) / 0.3f).coerceIn(0f, 1f)
                    nc.save(); nc.translate(w / 2f + sin(age * 60f) * 4f * dp * (1f - min(1f, age * 2f)), h * 0.16f); nc.scale(pop, pop); nc.rotate(3f)
                    tpBigText(ui, nc, sNuke, ts, 0xFF9CFF6B.toInt(), a)
                    nc.restore()
                }
                // ---- titre d'ouverture
                val el = g.elapsed
                if (!g.over && el < 1.7f && (g.topiary?.ready == true)) {
                    var ts = 54f * dp
                    ui.fill.textSize = ts
                    val tw = ui.fill.measureText(sTitle)
                    if (tw > w - 48f * dp) ts *= (w - 48f * dp) / tw
                    val pop = tpElastic(el / 0.5f)
                    val a = ((1.7f - el) / 0.35f).coerceIn(0f, 1f)
                    nc.save(); nc.translate(w / 2f, h * 0.26f - max(0f, el - 1.25f) * 120f * dp); nc.scale(pop, pop); nc.rotate(-5f)
                    tpBigText(ui, nc, sTitle, ts, 0xFFB8F04A.toInt(), a)
                    nc.restore()
                }
                // ---- fin de partie
                if (ui.endT >= 0f) {
                    var ts = 40f * dp
                    ui.fill.textSize = ts
                    val tw = ui.fill.measureText(sTimeUp)
                    if (tw > w - 40f * dp) ts *= (w - 40f * dp) / tw
                    val pop = tpElastic(ui.endT / 0.45f)
                    nc.save(); nc.translate(w / 2f, h * 0.30f); nc.scale(pop, pop); nc.rotate(-3f)
                    tpBigText(ui, nc, sTimeUp, ts, 0xFFFFD23F.toInt(), 1f)
                    nc.restore()
                }
            }
        }
        // ---- consigne du début (texte long : il passe à la ligne tout seul)
        val hintStyle = TextStyle(fontFamily = TP_FONT, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, color = Color.White,
            shadow = Shadow(Color(0xE0201A30), Offset(0f, 2f), 8f))
        Text(stringResource(R.string.gz_target_hint), style = hintStyle, modifier = Modifier.align(Alignment.TopCenter).padding(top = 66.dp, start = 20.dp, end = 20.dp)
            .graphicsLayer { @Suppress("UNUSED_VARIABLE") val f = ui.frame.intValue; val e = g.elapsed
                alpha = if (g.over || g.topiary?.ready != true || ui.bAge >= 0f || ui.nAge >= 0f) 0f else min(((e - 1.8f) / 0.4f).coerceIn(0f, 1f), ((6.3f - e) / 0.5f).coerceIn(0f, 1f)) }
            .background(Color(0xB8201A30), RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 8.dp))
    }
}

/** Gros texte Rubik cerné d'encre, avec une ombre portée (centré sur l'origine). */
private fun tpBigText(ui: TpUi, nc: android.graphics.Canvas, label: String, ts: Float, col: Int, a: Float) {
    ui.stroke.textSize = ts; ui.stroke.strokeWidth = ts * 0.26f; ui.stroke.alpha = 255
    ui.fill.textSize = ts
    // fondu : tout le mot d'un bloc (sinon les contours superposés transparaissent et le texte paraît flou)
    val fading = a < 0.995f
    if (fading) { val hw = ui.fill.measureText(label) / 2f + ts * 0.4f; nc.saveLayerAlpha(-hw, -ts * 1.3f, hw, ts * 0.6f, (a.coerceIn(0f, 1f) * 255).toInt()) }
    nc.drawText(label, 0f, ts * 0.14f, ui.stroke)
    nc.drawText(label, 0f, ts * 0.06f, ui.stroke); nc.drawText(label, 0f, 0f, ui.stroke)
    ui.fill.color = col; ui.fill.alpha = 255
    nc.drawText(label, 0f, 0f, ui.fill)
    ui.fill.color = 0xFFFFFFFF.toInt(); ui.fill.alpha = 70
    nc.save(); nc.clipRect(-2000f, -ts, 2000f, -ts * 0.42f); nc.drawText(label, 0f, 0f, ui.fill); nc.restore()
    if (fading) nc.restore()
}

private fun DrawScope.tpPill(ui: TpUi, x: Float, y: Float, w: Float, h: Float, dp: Float, glow: Color = Color.Transparent, glowA: Float = 0f) {
    val r = CornerRadius(h / 2f, h / 2f)
    drawRoundRect(Color(0x33000000), Offset(x, y + 2.5f * dp), Size(w, h), r)
    drawRoundRect(TP_PILL, Offset(x, y), Size(w, h), r)
    drawRoundRect(Color(0x1FFFFFFF), Offset(x + 3f * dp, y + 2f * dp), Size(w - 6f * dp, h * 0.42f), CornerRadius(h * 0.3f, h * 0.3f))
    drawRoundRect(TP_EDGE, Offset(x, y), Size(w, h), r, style = ui.edgeS)
    if (glowA > 0.01f) drawRoundRect(glow, Offset(x, y), Size(w, h), r, style = ui.glowS, alpha = glowA.coerceIn(0f, 1f))
}

/** Feuille dessinée (centre, taille [s]), pointe en haut à droite. */
private fun DrawScope.tpLeaf(ui: TpUi, lx: Float, ly: Float, s: Float, fillC: Color, vein: Color) {
    ui.pth.rewind(); ui.pth.moveTo(lx - 0.45f * s, ly + 0.55f * s); ui.pth.cubicTo(lx - 0.65f * s, ly - 0.3f * s, lx, ly - 0.75f * s, lx + 0.55f * s, ly - 0.6f * s)
    ui.pth.cubicTo(lx + 0.65f * s, ly + 0.1f * s, lx + 0.1f * s, ly + 0.6f * s, lx - 0.45f * s, ly + 0.55f * s); ui.pth.close()
    drawPath(ui.pth, fillC)
    drawLine(vein, Offset(lx - 0.3f * s, ly + 0.4f * s), Offset(lx + 0.35f * s, ly - 0.4f * s), strokeWidth = 0.11f * s, cap = StrokeCap.Round)
}

private fun DrawScope.drawTopiaryHud(ui: TpUi, g: GardenGame, w: Float, h: Float, dp: Float, sWater: String, sRotate: String) {
    // ================= chrono (à droite du bouton retour)
    val secs = ui.lastSecs.coerceAtLeast(0)
    val hurry = secs <= 10 && !g.over
    val beat = if (hurry) 0.5f + 0.5f * sin(g.elapsed * 12f) else 0f
    val tx = 62f * dp; val ty = 12f * dp; val th = 38f * dp; val tw = 104f * dp
    tpPill(ui, tx, ty, tw, th, dp, Color(0xFFFF5A4D), beat * 0.9f)
    val ccx = tx + 21f * dp; val ccy = ty + th / 2f + 1.5f * dp; val cr = 10.5f * dp
    drawRoundRect(Color.White, Offset(ccx - 2.6f * dp, ccy - cr - 5f * dp), Size(5.2f * dp, 5f * dp), CornerRadius(1.5f * dp, 1.5f * dp))
    drawCircle(Color.White, cr, Offset(ccx, ccy))
    drawCircle(if (hurry) Color(0xFFFF5A4D) else Color(0xFF3FA45B), cr - 2.4f * dp, Offset(ccx, ccy))
    drawArc(Color(0x66FFFFFF), -90f, 360f * (g.timeLeft / g.DURATION).coerceIn(0f, 1f), true, Offset(ccx - cr + 2.4f * dp, ccy - cr + 2.4f * dp), Size((cr - 2.4f * dp) * 2f, (cr - 2.4f * dp) * 2f))
    val ha = (g.timeLeft % 60f) / 60f * 2f * PI.toFloat()
    drawLine(Color.White, Offset(ccx, ccy), Offset(ccx + sin(ha) * (cr - 4.2f * dp), ccy - cos(ha) * (cr - 4.2f * dp)), strokeWidth = 2.2f * dp, cap = StrokeCap.Round)
    drawCircle(Color.White, 1.6f * dp, Offset(ccx, ccy))

    // ================= flèche « tourne la plante » (bas de l'écran, tant qu'on ne l'a pas fait)
    val el = g.elapsed
    val rotA = (if (g.over || g.topiary?.ready != true) 0f else min(((el - 2.2f) / 0.5f).coerceIn(0f, 1f), ((11f - el) / 0.6f).coerceIn(0f, 1f))) * (1f - ui.rotSeen) * (if (g.waterPhase >= 0f) 0f else 1f - ui.water.x.coerceIn(0f, 1f))
    if (rotA > 0.01f) {
        val low = if (w > h) 58f * dp else 0f   // paysage : entre les deux pastilles du bas, sous la plante
        val cx = w / 2f + sin(el * 2.6f) * 16f * dp; val cy = h - 104f * dp + low
        val aw = min(w * 0.30f, 130f * dp); val sag = 12f * dp
        ui.pth.rewind(); ui.pth.moveTo(cx - aw, cy - sag); ui.pth.quadraticBezierTo(cx, cy + sag * 1.6f, cx + aw, cy - sag)
        for (side in -1..1 step 2) {
            val ex = cx + side * aw; val ey = cy - sag
            ui.pth.moveTo(ex - side * 15f * dp, ey - 5f * dp); ui.pth.lineTo(ex, ey); ui.pth.lineTo(ex - side * 6f * dp, ey + 15f * dp)
        }
        drawPath(ui.pth, TP_INK, alpha = rotA * 0.85f, style = ui.arrowInk)
        drawPath(ui.pth, Color.White, alpha = rotA, style = ui.arrowS)
    }

    drawIntoCanvas { c ->
        val nc = c.nativeCanvas
        ui.fill.textSize = 20f * dp; ui.fill.alpha = 255; ui.fill.color = if (hurry) 0xFFFF8A80.toInt() else 0xFFFFFFFF.toInt()
        nc.drawText(ui.timeText, tx + 66f * dp, ty + th / 2f + 7f * dp, ui.fill)

        if (rotA > 0.01f) {
            var ts = 15f * dp
            ui.fill.textSize = ts
            val twd = ui.fill.measureText(sRotate)
            if (twd > w - 32f * dp) ts *= (w - 32f * dp) / twd
            ui.fill.textSize = ts; ui.stroke.textSize = ts; ui.stroke.strokeWidth = ts * 0.28f
            ui.stroke.alpha = (rotA * 230).toInt(); ui.fill.color = 0xFFFFFFFF.toInt(); ui.fill.alpha = (rotA * 255).toInt()
            val ry = h - 132f * dp + (if (w > h) 58f * dp else 0f)
            nc.drawText(sRotate, w / 2f, ry, ui.stroke); nc.drawText(sRotate, w / 2f, ry, ui.fill)
        }

        // ================= score (en haut à droite)
        ui.fill.textSize = 25f * dp; ui.fill.alpha = 255
        val sw = max(ui.fill.measureText(ui.scoreText), 22f * dp)
        val cw = sw + 58f * dp; val ch = 44f * dp
        val bump = 1f + ui.scoreBump.x.coerceIn(-0.4f, 1.5f) * 0.10f
        val hx = sin(g.elapsed * 60f) * ui.hurt.x.coerceIn(-1f, 1f) * 5f * dp
        nc.save(); nc.translate(w - 12f * dp - cw / 2f + hx, 11f * dp + ch / 2f); nc.scale(bump, bump)
        tpPill(ui, -cw / 2f, -ch / 2f, cw, ch, dp, if (ui.hurt.x > 0.05f) Color(0xFFFF5A4D) else TP_GOLD, max(abs(ui.hurt.x), ui.scoreBump.x * 0.5f))
        // icône : feuille morte orangée (ce qu'on coupe)
        val ix = -cw / 2f + 23f * dp
        drawCircle(Color(0x40000000), 13f * dp, Offset(ix, 2f * dp))
        tpLeaf(ui, ix, 0f, 15f * dp, TP_ORANGE, Color(0xFFFFE0A8))
        ui.stroke.textSize = 25f * dp; ui.stroke.strokeWidth = 4.5f * dp; ui.stroke.alpha = 255
        ui.fill.color = if (ui.hurt.x > 0.15f) 0xFFFF8A80.toInt() else 0xFFFFD23F.toInt()
        val tcx = -cw / 2f + 42f * dp + sw / 2f
        nc.drawText(ui.scoreText, tcx, 9f * dp, ui.stroke); nc.drawText(ui.scoreText, tcx, 9f * dp, ui.fill)
        nc.restore()

        // ================= pousses à couper + plantes finies (en bas à gauche)
        val lh = 46f * dp; val ly = h - 20f * dp - lh
        ui.fill.textSize = 24f * dp
        val lwT = max(ui.fill.measureText(ui.leftText), 16f * dp)
        ui.fill.textSize = 19f * dp
        val dwT = max(ui.fill.measureText(ui.doneText), 11f * dp)
        val lw = 46f * dp + lwT + 50f * dp + dwT + 16f * dp
        val lp = 1f + ui.leftPop.x.coerceIn(-0.5f, 1.5f) * 0.12f
        nc.save(); nc.translate(12f * dp + lw / 2f, ly + lh / 2f); nc.scale(lp, lp); nc.translate(-lw / 2f, -lh / 2f)
        tpPill(ui, 0f, 0f, lw, lh, dp, TP_ORANGE, ui.leftPop.x.coerceIn(0f, 1f) * 0.8f)
        // brindille : tige et deux feuilles orange
        val bx0 = 15f * dp; val by0 = lh / 2f + 11f * dp
        drawLine(Color(0xFF2B2440), Offset(bx0, by0), Offset(bx0 + 17f * dp, by0 - 21f * dp), strokeWidth = 5.4f * dp, cap = StrokeCap.Round)
        drawLine(Color(0xFFB98A62), Offset(bx0, by0), Offset(bx0 + 17f * dp, by0 - 21f * dp), strokeWidth = 3f * dp, cap = StrokeCap.Round)
        tpLeaf(ui, bx0 + 20f * dp, by0 - 20f * dp, 10f * dp, TP_ORANGE, Color(0xFFFFE0A8))
        tpLeaf(ui, bx0 + 3f * dp, by0 - 13f * dp, 7.5f * dp, Color(0xFFFFB85C), Color(0xFFFFE9C4))
        ui.fill.textSize = 24f * dp; ui.stroke.textSize = 24f * dp; ui.stroke.strokeWidth = 4.5f * dp; ui.stroke.alpha = 255
        ui.fill.color = 0xFFFF9A3C.toInt(); ui.fill.alpha = 255
        val ltx = 44f * dp + lwT / 2f
        nc.drawText(ui.leftText, ltx, lh / 2f + 8.5f * dp, ui.stroke); nc.drawText(ui.leftText, ltx, lh / 2f + 8.5f * dp, ui.fill)
        // séparateur, puis petite boule taillée en pot + nombre de plantes finies
        val sx = 44f * dp + lwT + 10f * dp
        drawLine(Color(0x66FFFFFF), Offset(sx, lh * 0.24f), Offset(sx, lh * 0.76f), strokeWidth = 1.2f * dp)
        val px0 = sx + 20f * dp; val pcy = lh / 2f
        ui.pth.rewind(); ui.pth.moveTo(px0 - 6.5f * dp, pcy + 6f * dp); ui.pth.lineTo(px0 + 6.5f * dp, pcy + 6f * dp); ui.pth.lineTo(px0 + 4.8f * dp, pcy + 13f * dp); ui.pth.lineTo(px0 - 4.8f * dp, pcy + 13f * dp); ui.pth.close()
        drawPath(ui.pth, Color(0xFF5E8FD8))
        drawLine(Color(0xFFB98A62), Offset(px0, pcy + 6f * dp), Offset(px0, pcy), strokeWidth = 2.4f * dp)
        drawCircle(Color(0xFF3FA45B), 9f * dp, Offset(px0, pcy - 4f * dp))
        drawCircle(Color(0xFF8FDC6A), 3.4f * dp, Offset(px0 - 3f * dp, pcy - 7f * dp))
        ui.fill.textSize = 19f * dp; ui.fill.color = 0xFFFFFFFF.toInt()
        nc.drawText(ui.doneText, px0 + 16f * dp + dwT / 2f, lh / 2f + 7f * dp, ui.fill)
        nc.restore()

        // ================= série (en bas à droite) : multiplicateur, 5 feuilles jusqu'au suivant, mèche de temps
        val pw = 136f * dp; val ph = 46f * dp
        val px = w - 12f * dp - pw; val py = h - 20f * dp - ph
        val pop = 1f + ui.comboPop.x.coerceIn(-0.5f, 1.5f) * 0.14f
        val active = g.combo > 0
        nc.save(); nc.translate(px + pw / 2f, py + ph / 2f); nc.scale(pop, pop); nc.translate(-pw / 2f, -ph / 2f)
        tpPill(ui, 0f, 0f, pw, ph, dp, TP_GOLD, if (g.mult > 1) 0.35f + 0.25f * sin(g.elapsed * 6f) else 0f)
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
        val k = if (active) (g.comboTimer / 3f).coerceIn(0f, 1f) else 0f
        if (k > 0f) drawRoundRect(if (k < 0.3f) Color(0xFFFF8A65) else TP_GOLD, Offset(bx, by), Size(max(5f * dp, bw * k), 5f * dp), CornerRadius(2.5f * dp, 2.5f * dp))
        nc.restore()

        // ================= arrosoir : consigne et jauge (au-dessus des pastilles du bas)
        val wk = ui.water.x.coerceIn(0f, 1.2f)
        if (wk > 0.02f) {
            var ts = 17f * dp
            ui.fill.textSize = ts
            var twd = ui.fill.measureText(sWater)
            val maxW = w - 24f * dp - 62f * dp
            if (twd > maxW) { ts *= maxW / twd; twd = maxW }
            val bwd = twd + 62f * dp; val bh = 50f * dp
            nc.save(); nc.translate(w / 2f, h - (if (w > h) 46f else 150f) * dp); nc.scale(wk.coerceAtMost(1.08f), wk.coerceAtMost(1.08f)); nc.translate(-bwd / 2f, -bh / 2f)
            val full = (g.waterT / g.WATER_NEED).coerceIn(0f, 1f)
            tpPill(ui, 0f, 0f, bwd, bh, dp, Color(0xFF7FD4FF), 0.35f + 0.3f * sin(g.elapsed * 7f) + full * 0.4f)
            // goutte dessinée
            val gx = 25f * dp; val gy = bh / 2f - 3f * dp
            ui.pth.rewind(); ui.pth.moveTo(gx, gy - 12f * dp); ui.pth.cubicTo(gx + 3f * dp, gy - 5f * dp, gx + 10f * dp, gy + 1f * dp, gx + 10f * dp, gy + 6f * dp)
            ui.pth.cubicTo(gx + 10f * dp, gy + 13f * dp, gx - 10f * dp, gy + 13f * dp, gx - 10f * dp, gy + 6f * dp); ui.pth.cubicTo(gx - 10f * dp, gy + 1f * dp, gx - 3f * dp, gy - 5f * dp, gx, gy - 12f * dp); ui.pth.close()
            drawPath(ui.pth, Color(0xFF58B8FF)); drawPath(ui.pth, TP_INK, style = ui.faceS)
            drawCircle(Color.White, 2.6f * dp, Offset(gx - 3.6f * dp, gy + 3f * dp), alpha = 0.85f)
            ui.fill.textSize = ts; ui.fill.color = 0xFFFFFFFF.toInt(); ui.fill.alpha = 255
            nc.drawText(sWater, 46f * dp + twd / 2f, bh / 2f + 1f * dp, ui.fill)
            // jauge
            val jx = 46f * dp; val jw = twd; val jy = bh - 13f * dp
            drawRoundRect(Color(0x40FFFFFF), Offset(jx, jy), Size(jw, 6f * dp), CornerRadius(3f * dp, 3f * dp))
            if (full > 0.01f) drawRoundRect(Color(0xFF7FD4FF), Offset(jx, jy), Size(max(6f * dp, jw * full), 6f * dp), CornerRadius(3f * dp, 3f * dp))
            nc.restore()
        }
    }
}
