package com.goodbrainrot.app.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.ui.garden.GMode
import com.goodbrainrot.app.ui.garden.GardenGame
import com.goodbrainrot.app.ui.garden.TOOLS
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import com.goodbrainrot.app.ui.fx.Celebration
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyKeep

// =====================================================================================================================
// Jardinier Zen — ÉCRAN DE FIN. Le jardin 3D de la partie continue de vivre derrière (cerisiers de la Topiaire, jardin
// d'automne de la Tranche, haie d'été du Rush) ; par-dessus, une scène dessinée propre à chaque mode :
//   · Topiaire : le concours — les plantes taillées alignées sur un banc, chacune reçoit sa note ;
//   · Tranche  : le panier — les morceaux coupés tombent dedans pendant que le score grimpe ;
//   · Rush     : le jardinier du jeu (le même personnage 3D) fête le score à côté de sa pancarte en bois.
// Puis les pièces filent dans la bourse, l'outil suivant est proposé, les trois meilleurs scores sont sur des
// étiquettes de jardin. Tout est calé sur une horloge [clock] (secondes depuis l'ouverture) lue au moment du dessin :
// pas de recomposition par image, pas d'allocation par image.
// =====================================================================================================================

private val GR_FONT = FontFamily(Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black))
private val GR_INK = Color(0xFF2B2440)
private val GR_GOLD = Color(0xFFFFC94D)
private val GR_GLASS = Color(0xE0261F3A)
private val GR_EDGE = Color(0x66FFFFFF)
private const val INK = 0xFF2B2440.toInt()

// instants de la mise en scène (secondes)
private const val T_COUNT = 0.45f        // le score commence à grimper
private const val COUNT_DUR = 1.25f
private const val T_SLAM = T_COUNT + COUNT_DUR
private const val T_COINS = T_SLAM + 0.30f
private const val COINS_DUR = 0.95f

/** Habillage d'un mode : couleur du titre, accent, voile posé sur le jardin, couleurs de ce qui tombe du ciel. */
private class GrLook(val title: Int, val accent: Color, val accentDark: Color, val veilTop: Color, val veilBottom: Color, val fall: IntArray, val petals: Boolean)

private val LOOK_ZEN = GrLook(0xFFB8F36B.toInt(), Color(0xFFFF8FB8), Color(0xFFD9578A), Color(0x262A1838), Color(0xA62A1838),
    intArrayOf(0xFFFFC2D9.toInt(), 0xFFFFE3EE.toInt(), 0xFFFF9FC4.toInt(), 0xFFFFFFFF.toInt()), true)
private val LOOK_SLICE = GrLook(0xFFFFC94D.toInt(), Color(0xFFFF9A3C), Color(0xFFD96A1B), Color(0x1F301A22), Color(0x99301A22),
    intArrayOf(0xFFFF8A3C.toInt(), 0xFFFFC94D.toInt(), 0xFFE5533B.toInt(), 0xFFF2B84B.toInt()), false)
private val LOOK_RUSH = GrLook(0xFFFFE066.toInt(), Color(0xFF7BDB5A), Color(0xFF3E9E3A), Color(0x26142A1C), Color(0xA6142A1C),
    intArrayOf(0xFF8BE05A.toInt(), 0xFFC6F06B.toInt(), 0xFF4DB84A.toInt(), 0xFFFFE066.toInt()), false)

private fun grHash(i: Int, salt: Int): Float {
    var h = i * 374761393 + salt * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFF) / 65535f
}
private fun grElastic(t: Float): Float = if (t <= 0f) 0f else if (t >= 1f) 1f else 1f - exp(-6f * t) * cos(t * 11f)
private fun grEase(t: Float): Float { val k = t.coerceIn(0f, 1f); return 1f - (1f - k) * (1f - k) * (1f - k) }

/** Écrit [v] en chiffres dans [buf] (avec un « + » devant si [plus]) ; renvoie le nombre de caractères. */
private fun grDigits(buf: CharArray, v: Int, plus: Boolean = false, percent: Boolean = false): Int {
    var n = 0
    if (plus) buf[n++] = '+'
    val x = if (v < 0) 0 else v
    var div = 1
    while (x / div >= 10) div *= 10
    while (div > 0) { buf[n++] = '0' + (x / div) % 10; div /= 10 }
    if (percent) { buf[n++] = ' '; buf[n++] = '%' }
    return n
}

/** Pinceaux et tampons de la scène (créés une fois). */
private class GrStage(tf: Typeface) {
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textAlign = Paint.Align.CENTER; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; color = INK }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textAlign = Paint.Align.CENTER }
    val path = Path(); val path2 = Path()
    val leaf = Path().apply { moveTo(-1f, 0f); quadraticBezierTo(0f, -0.78f, 1f, 0f); quadraticBezierTo(0f, 0.78f, -1f, 0f); close() }
    val petal = Path().apply { moveTo(-1f, 0f); cubicTo(-0.6f, -0.9f, 0.7f, -0.8f, 1f, -0.12f); lineTo(0.78f, 0f); lineTo(1f, 0.12f); cubicTo(0.7f, 0.8f, -0.6f, 0.9f, -1f, 0f); close() }
    val buf = CharArray(16)
    var veil: Brush? = null; var veilH = 0f
    var wood: Brush? = null; var woodY = 0f
    var wicker: Brush? = null; var wickerY = 0f
}

/** Gros texte Rubik cerné d'encre (centré en x, ligne de base en y) : même trait que les bandeaux du jeu. */
private fun grText(st: GrStage, nc: android.graphics.Canvas, buf: CharArray, n: Int, x: Float, y: Float, ts: Float, col: Int, a: Float = 1f, thick: Float = 0.24f) {
    st.stroke.textSize = ts; st.stroke.strokeWidth = ts * thick; st.stroke.alpha = (a * 255).toInt()
    st.fill.textSize = ts
    nc.drawText(buf, 0, n, x, y + ts * 0.10f, st.stroke); nc.drawText(buf, 0, n, x, y, st.stroke)
    st.fill.color = col; st.fill.alpha = (a * 255).toInt()
    nc.drawText(buf, 0, n, x, y, st.fill)
    st.fill.color = 0xFFFFFFFF.toInt(); st.fill.alpha = (a * 76).toInt()
    nc.save(); nc.clipRect(x - 4000f, y - ts, x + 4000f, y - ts * 0.42f); nc.drawText(buf, 0, n, x, y, st.fill); nc.restore()
}
private fun grText(st: GrStage, nc: android.graphics.Canvas, s: String, x: Float, y: Float, ts: Float, col: Int, a: Float = 1f, thick: Float = 0.24f) {
    st.stroke.textSize = ts; st.stroke.strokeWidth = ts * thick; st.stroke.alpha = (a * 255).toInt()
    st.fill.textSize = ts
    nc.drawText(s, x, y + ts * 0.10f, st.stroke); nc.drawText(s, x, y, st.stroke)
    st.fill.color = col; st.fill.alpha = (a * 255).toInt()
    nc.drawText(s, x, y, st.fill)
    st.fill.color = 0xFFFFFFFF.toInt(); st.fill.alpha = (a * 76).toInt()
    nc.save(); nc.clipRect(x - 4000f, y - ts, x + 4000f, y - ts * 0.42f); nc.drawText(s, x, y, st.fill); nc.restore()
}

// ---------------------------------------------------------------------------------------------------------------------

@Composable
internal fun GardenResult(g: GardenGame?, mode: GMode, score: Int, earned: Int, dailyBonus: Boolean, record: Boolean, gameKey: String,
                          onReplay: () -> Unit, onBack: () -> Unit, onWorkshop: () -> Unit) {
    val ctx = LocalContext.current
    val st = remember { GrStage(ResourcesCompat.getFont(ctx, R.font.rubik_black) ?: Typeface.DEFAULT_BOLD) }
    val look = when (mode) { GMode.ZEN -> LOOK_ZEN; GMode.SLICE -> LOOK_SLICE; else -> LOOK_RUSH }
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { var t0 = 0L; while (true) withFrameNanos { now -> if (t0 == 0L) t0 = now; clock.floatValue = (now - t0) / 1_000_000_000f } }
    // Rush : le jardinier de la scène 3D laisse la place à celui de l'écran de fin (sinon on le verrait deux fois)
    DisposableEffect(g) { g?.resultOn = true; onDispose { } }
    // sons de la mise en scène : tic-tic du score qui grimpe, fanfare du record, pièces qui tombent dans la bourse
    LaunchedEffect(Unit) {
        delay((T_COUNT * 1000).toLong())
        if (score > 0) for (i in 0 until 12) { Sfx.play("gz_tick", 0.28f, 0.9f + i * 0.05f); delay(100) } else delay(1200)
        if (record) { SoundEngine.playNewHighScore(); Celebration.burst(Party.BIG) }
        delay(360)
        if (earned > 0) for (i in 0 until min(earned, 7)) { Sfx.play("gz_coin", 0.42f, 1f + i * 0.04f); delay(120) }
    }
    val noLives = g != null && mode == GMode.SLICE && g.lives <= 0 && !g.easy
    val title = stringResource(if (noLives) R.string.gz_no_lives else R.string.gz_time_up)
    val recordText = stringResource(R.string.new_high_score)
    val stat = if (g != null && mode == GMode.ZEN) stringResource(R.string.gz_bushes) + " ${g.bushesDone}  ·  " + stringResource(R.string.gz_precision) + " ${g.avgPrecision} %" else null
    val fontScale = LocalDensity.current.fontScale

    Box(Modifier.fillMaxSize()) {
        // voile sur le jardin + ce qui tombe du ciel (pétales, feuilles) ; record : rayons et pluie d'or
        Canvas(Modifier.bleed().fillMaxSize().clipToBounds()) {
            val t = clock.floatValue
            if (st.veil == null || st.veilH != size.height) { st.veilH = size.height; st.veil = Brush.verticalGradient(0f to look.veilTop, 0.20f to look.veilTop, 0.46f to look.veilBottom, 1f to look.veilBottom, startY = 0f, endY = size.height) }
            drawRect(st.veil!!, alpha = (t / 0.45f).coerceIn(0f, 1f))
            drawFalling(st, look, t, if (score <= 0) 0 else if (record) 46 else 18, record)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight && maxHeight < 500.dp
            val stage: @Composable (Modifier) -> Unit = { m -> GrStageView(st, look, mode, g, clock, title, recordText, stat, score, record, m) }
            val reward: @Composable () -> Unit = { RewardRow(st, clock, earned, dailyBonus) }
            val shop: @Composable () -> Unit = { ShopCard(st, onWorkshop, compact = wide) }
            val scores: @Composable () -> Unit = { BestScores(st, clock, look, gameKey, score) }
            val buttons: @Composable () -> Unit = {
                GrButton(stringResource(R.string.replay), Color(0xFF5FD068), Color(0xFF2E9E4F), Color(0xFF1F7038), 58.dp, 22f, 0, clock, pulse = true, onClick = onReplay)
                Spacer(Modifier.height(9.dp))
                GrButton(stringResource(R.string.back), Color(0x40FFFFFF), Color(0x26FFFFFF), Color(0x33000000), 46.dp, 17f, 1, clock, pulse = false, onClick = onBack)
            }
            if (wide) Row(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                stage(Modifier.weight(1.05f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                    Column(Modifier.fillMaxWidth().grRise(clock, 0.15f).grGlass(26.dp).padding(horizontal = 14.dp, vertical = 9.dp)) {
                        reward(); Spacer(Modifier.height(7.dp)); shop()
                    }
                }
                Column(Modifier.weight(0.95f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                    Column(Modifier.fillMaxWidth().grRise(clock, 0.25f).grGlass(26.dp).padding(horizontal = 14.dp, vertical = 10.dp)) {
                        scores(); Spacer(Modifier.height(12.dp)); buttons()
                    }
                }
            } else {
                // petit écran ou grande police : la scène garde une hauteur fixe et tout défile, plutôt que d'être écrasée
                val roomy = maxHeight >= 640.dp * fontScale.coerceAtLeast(1f)
                Column(if (roomy) Modifier.fillMaxSize() else Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    stage(if (roomy) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().height(250.dp))
                    Column(Modifier.fillMaxWidth().grRise(clock, 0.10f).grGlass(30.dp, bottomFlat = true).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
                        reward(); Spacer(Modifier.height(10.dp)); shop(); Spacer(Modifier.height(10.dp)); scores(); Spacer(Modifier.height(12.dp)); buttons()
                    }
                }
            }
        }
    }
}

/** Panneau « verre prune » du jeu (même matière que les pastilles du chrono et du score). */
private fun Modifier.grGlass(radius: Dp, bottomFlat: Boolean = false): Modifier {
    val shape = if (bottomFlat) RoundedCornerShape(topStart = radius, topEnd = radius) else RoundedCornerShape(radius)
    return this.clip(shape).background(GR_GLASS).border(1.5.dp, GR_EDGE, shape)
}

/** Entrée d'un bloc : il monte et apparaît à partir de l'instant [at]. */
private fun Modifier.grRise(clock: MutableFloatState, at: Float): Modifier = this.graphicsLayer {
    val k = grEase((clock.floatValue - at) / 0.45f)
    translationY = (1f - k) * 70f * density; alpha = k
}

// --------------------------------------------------------------------------------------------------------------------- ciel

/** Pétales (Topiaire) ou feuilles qui tombent sur tout l'écran ; [gold] : des éclats dorés s'y mêlent (record). */
private fun DrawScope.drawFalling(st: GrStage, look: GrLook, t: Float, n: Int, gold: Boolean) {
    if (n <= 0) return
    val dp = density
    val shape = if (look.petals) st.petal else st.leaf
    val a = (t / 0.8f).coerceIn(0f, 1f)
    for (i in 0 until n) {
        val h1 = grHash(i, 3); val h2 = grHash(i, 7); val h3 = grHash(i, 11)
        val y = ((t * (0.07f + 0.09f * h2) + h1) % 1.12f - 0.06f) * size.height
        val x = (h3 + 0.05f * sin(t * (0.9f + h1) + i)) * size.width
        val s = (5f + 5f * h2) * dp
        val isGold = gold && i % 3 == 0
        val col = if (isGold) GR_GOLD else Color(look.fall[i % look.fall.size])
        withTransform({ translate(x, y); rotate(t * (50f + 110f * h3) * (if (i % 2 == 0) 1f else -1f) + i * 47f, Offset.Zero); scale(s, s * (0.30f + 0.70f * abs(cos(t * (1.6f + 2f * h1) + i))), Offset.Zero) }) {
            drawPath(shape, col.copy(alpha = a * 0.92f))
        }
    }
}

// --------------------------------------------------------------------------------------------------------------------- scène

@Composable
private fun GrStageView(st: GrStage, look: GrLook, mode: GMode, g: GardenGame?, clock: MutableFloatState, title: String, recordText: String, stat: String?,
                        score: Int, record: Boolean, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val w = maxWidth; val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val t = clock.floatValue
            val dp = density
            val W = size.width; val H = size.height
            // ---- titre (même lettrage que les bandeaux du jeu), légèrement penché
            val tsT = run { st.fill.textSize = 100f; min(31f * dp, W * 0.86f * 100f / st.fill.measureText(title).coerceAtLeast(1f)) }
            val tyT = 14f * dp + tsT
            val kT = grElastic((t - 0.10f) / 0.6f)
            if (kT > 0f) drawIntoCanvas { c ->
                val nc = c.nativeCanvas
                nc.save(); nc.translate(W / 2f, tyT - tsT * 0.35f); nc.rotate(-3f); nc.scale(kT, kT)
                grText(st, nc, title, 0f, tsT * 0.35f, tsT, look.title)
                nc.restore()
            }
            // ---- scène du mode (le score y est intégré)
            val shown = (score * grEase((t - T_COUNT) / COUNT_DUR)).toInt()
            val tau = t - T_SLAM
            val slam = if (tau > 0f) 1f + 0.32f * exp(-8f * tau) * cos(13f * tau) else 1f
            val top = tyT + 14f * dp
            when (mode) {
                GMode.ZEN -> drawZenJury(st, g, t, top, shown, slam, stat, record)
                GMode.SLICE -> drawSliceBasket(st, t, top, score, shown, slam, record)
                else -> drawRushSign(st, t, top, shown, slam, record)
            }
            // ---- ruban du record, qui tombe sur la scène une fois le compte fini
            if (record && tau > 0.05f) {
                val k = grElastic((tau - 0.05f) / 0.55f)
                val ts = run { st.fill.textSize = 100f; min(17f * dp, W * 0.66f * 100f / st.fill.measureText(recordText).coerceAtLeast(1f)) }
                val rw = run { st.fill.textSize = ts; st.fill.measureText(recordText) } + 34f * dp
                val rh = ts * 1.75f; val cy = top + rh * 0.62f
                withTransform({ translate(W / 2f, cy); rotate(-2.5f + sin(t * 2.2f) * 1.2f, Offset.Zero); scale(k, k, Offset.Zero) }) {
                    val x0 = -rw / 2f; val nt = 11f * dp
                    st.path.rewind()
                    st.path.moveTo(x0 - nt, -rh / 2f); st.path.lineTo(-x0 + nt, -rh / 2f); st.path.lineTo(-x0, 0f); st.path.lineTo(-x0 + nt, rh / 2f)
                    st.path.lineTo(x0 - nt, rh / 2f); st.path.lineTo(x0, 0f); st.path.close()
                    drawPath(st.path, GR_INK, style = Stroke(5f * dp, join = StrokeJoin.Round))
                    drawPath(st.path, Color(0xFFFF4F8B))
                    drawRect(Color(0x40FFFFFF), Offset(x0, -rh / 2f), Size(rw, rh * 0.42f))
                    // reflet qui traverse le ruban
                    val ph = ((t * 0.55f) % 1f) * 1.6f - 0.3f
                    clipPath(st.path) { drawRect(Color(0x59FFFFFF), Offset(x0 + rw * ph, -rh / 2f), Size(14f * dp, rh)) }
                    drawIntoCanvas { c ->
                        st.fill.textSize = ts; st.fill.color = 0xFFFFFFFF.toInt(); st.fill.alpha = 255
                        st.stroke.textSize = ts; st.stroke.strokeWidth = ts * 0.20f; st.stroke.alpha = 150
                        c.nativeCanvas.drawText(recordText, 0f, ts * 0.36f, st.stroke); c.nativeCanvas.drawText(recordText, 0f, ts * 0.36f, st.fill)
                    }
                }
            }
        }
        // Rush : le jardinier du jeu, en grand, à gauche de sa pancarte (il saute de joie, ou boude si le score est nul)
        if (mode == GMode.RUSH && g != null) {
            val gw = min(min(h.value * 0.74f, 205f) * 0.8267f, w.value * 0.46f); val gh = gw / 0.8267f
            RushResultGardener(g, Modifier.align(Alignment.BottomStart).offset(x = (w.value * 0.24f - gw / 2f).coerceAtLeast(-6f).dp, y = (-5).dp).size(gw.dp, gh.dp)
                .graphicsLayer { val k = grElastic((clock.floatValue - 0.15f) / 0.7f); scaleX = 0.5f + 0.5f * k; scaleY = 0.5f + 0.5f * k; alpha = (k * 3f).coerceIn(0f, 1f); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) })
        }
        if (mode == GMode.RUSH) Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(26.dp)) { drawGrassBand(st, clock.floatValue) }
    }
}

/** Rayons tournants derrière le score d'un record. */
private fun DrawScope.drawRays(st: GrStage, cx: Float, cy: Float, r: Float, t: Float, a: Float) {
    if (a <= 0f) return
    st.path2.rewind()
    for (i in 0 until 12) {
        val ang = i * 0.5236f + t * 0.35f; val half = if (i % 2 == 0) 0.11f else 0.07f
        st.path2.moveTo(cx, cy); st.path2.lineTo(cx + cos(ang - half) * r, cy + sin(ang - half) * r); st.path2.lineTo(cx + cos(ang + half) * r, cy + sin(ang + half) * r); st.path2.close()
    }
    drawPath(st.path2, Color(0xFFFFE9A0).copy(alpha = 0.30f * a), blendMode = BlendMode.Plus)
    drawCircle(Color(0xFFFFF3C4).copy(alpha = 0.22f * a), r * 0.42f, Offset(cx, cy), blendMode = BlendMode.Plus)
}

/** Gerbe d'éclats dorés qui part du score au moment où le compte s'arrête (record : plus fournie). */
private fun DrawScope.drawBurst(cx: Float, cy: Float, tau: Float, n: Int, reach: Float) {
    if (tau <= 0f || tau > 0.9f) return
    val p = tau / 0.9f
    for (i in 0 until n) {
        val ang = i * 6.2832f / n + grHash(i, 5) * 0.5f; val d = reach * (0.35f + 0.65f * grHash(i, 9)) * (1f - (1f - p) * (1f - p))
        val r = density * (2.2f + 2.6f * grHash(i, 13)) * (1f - p)
        drawCircle((if (i % 2 == 0) GR_GOLD else Color.White).copy(alpha = 1f - p), r, Offset(cx + cos(ang) * d, cy + sin(ang) * d + reach * 0.35f * p * p))
    }
}

/** Le score, en très gros chiffres dorés (cernés d'encre), centré en ([cx], [cy]) ; il rétrécit pour tenir dans [maxW]. */
private fun DrawScope.drawScore(st: GrStage, shown: Int, cx: Float, cy: Float, tsMax: Float, maxW: Float, slam: Float) {
    val n = grDigits(st.buf, shown)
    st.fill.textSize = tsMax
    val ts = min(tsMax, tsMax * maxW / st.fill.measureText(st.buf, 0, n).coerceAtLeast(1f))
    drawIntoCanvas { c ->
        val nc = c.nativeCanvas
        nc.save(); nc.translate(cx, cy); nc.scale(slam, slam)
        grText(st, nc, st.buf, n, 0f, ts * 0.36f, ts, 0xFFFFC94D.toInt(), 1f, 0.17f)
        nc.restore()
    }
}

// ---------------------------------------------------------------------------------------------------- Rush : la pancarte

private fun DrawScope.drawRushSign(st: GrStage, t: Float, top: Float, shown: Int, slam: Float, record: Boolean) {
    val dp = density; val W = size.width; val H = size.height
    val bw = min(W * 0.48f, 200f * dp); val bh = bw * 0.54f
    val cx = W * 0.73f; val foot = H - 4f * dp
    val cy = (top + (H - top) * 0.46f).coerceAtMost(foot - bh * 0.5f - 34f * dp)
    val tau = t - 0.30f
    if (tau <= 0f) return
    val k = grElastic(tau / 0.7f)
    val swing = 13f * exp(-3.2f * tau) * cos(8f * tau)
    if (record) drawRays(st, cx, cy, bw * 1.15f, t, ((t - T_SLAM) / 0.4f).coerceIn(0f, 1f))
    // ombre au pied du piquet
    drawOval(Color(0x4D000000), Offset(cx - 26f * dp, foot - 5f * dp), Size(52f * dp, 10f * dp), alpha = k.coerceIn(0f, 1f))
    withTransform({ translate(cx, foot); rotate(swing, Offset.Zero); scale(1f, k, Offset.Zero) }) {
        val py = cy - foot                                               // centre de la planche, repère du pied
        // piquet
        drawRoundRect(GR_INK, Offset(-9f * dp, py), Size(18f * dp, -py), CornerRadius(4f * dp, 4f * dp))
        drawRoundRect(Color(0xFF9B6A3C), Offset(-6f * dp, py), Size(12f * dp, -py - 3f * dp), CornerRadius(3f * dp, 3f * dp))
        drawRect(Color(0x33FFFFFF), Offset(-6f * dp, py), Size(4f * dp, -py - 3f * dp))
        // planche : contour d'encre, bois, veines, liseré clair, quatre clous
        val x0 = -bw / 2f; val y0 = py - bh / 2f; val r = CornerRadius(12f * dp, 12f * dp)
        drawRoundRect(Color(0x40000000), Offset(x0 - 3f * dp, y0 + 3f * dp), Size(bw + 6f * dp, bh + 6f * dp), r)
        drawRoundRect(GR_INK, Offset(x0 - 3.5f * dp, y0 - 3.5f * dp), Size(bw + 7f * dp, bh + 7f * dp), CornerRadius(15f * dp, 15f * dp))
        drawRoundRect(Color(0xFFD9A05B), Offset(x0, y0), Size(bw, bh), r)
        drawRoundRect(Color(0xFFC08748), Offset(x0, y0 + bh * 0.52f), Size(bw, bh * 0.48f), r)
        drawRect(Color(0xFFD9A05B), Offset(x0, y0 + bh * 0.40f), Size(bw, bh * 0.20f))
        for (i in 0 until 3) {
            val yy = y0 + bh * (0.24f + 0.26f * i)
            drawLine(Color(0x33743F12), Offset(x0 + bw * (0.08f + 0.05f * i), yy), Offset(x0 + bw * (0.52f + 0.14f * i), yy + 2f * dp), 1.6f * dp, StrokeCap.Round)
            drawLine(Color(0x26743F12), Offset(x0 + bw * (0.62f + 0.05f * i), yy + 3f * dp), Offset(x0 + bw * 0.93f, yy + 1f * dp), 1.4f * dp, StrokeCap.Round)
        }
        drawRoundRect(Color(0x59FFFFFF), Offset(x0 + 5f * dp, y0 + 4f * dp), Size(bw - 10f * dp, 3f * dp), CornerRadius(2f * dp, 2f * dp))
        for (sx in intArrayOf(-1, 1)) for (sy in intArrayOf(-1, 1)) {
            val nx = sx * (bw / 2f - 10f * dp); val ny = py + sy * (bh / 2f - 10f * dp)
            drawCircle(GR_INK, 3.4f * dp, Offset(nx, ny)); drawCircle(Color(0xFFE9E3D6), 2.1f * dp, Offset(nx - 0.4f * dp, ny - 0.4f * dp))
        }
        drawScore(st, shown, 0f, py + 1f * dp, bh * 0.60f, bw * 0.78f, slam)
    }
    drawBurst(cx, cy, t - T_SLAM, if (record) 26 else 12, bw * (if (record) 0.95f else 0.6f))
}

/** Bande d'herbe au pied de la scène du Rush, dessinée DEVANT le jardinier et le piquet : ils sont plantés dedans. */
private fun DrawScope.drawGrassBand(st: GrStage, t: Float) {
    val dp = density; val W = size.width; val H = size.height
    drawRect(Color(0xFF3E9E3A), Offset(0f, H - 7f * dp), Size(W, 7f * dp))
    for (layer in 0 until 3) {
        val n = 30 + layer * 9
        val col = if (layer == 0) Color(0xFF2F8A36) else if (layer == 1) Color(0xFF55BD48) else Color(0xFF93E05C)
        for (i in 0 until n) {
            val gx = W * (i + 0.5f) / n + (grHash(i + layer * 100, 21) - 0.5f) * 10f * dp
            val gh = (H - 4f * dp) * (1f - 0.24f * layer) * (0.50f + 0.50f * grHash(i + layer * 100, 23))
            val lean = (grHash(i + layer * 100, 29) - 0.5f) * 9f * dp + sin(t * 1.5f + i * 0.7f + layer) * 1.6f * dp
            val hw = (3.4f - 0.5f * layer) * dp
            st.path.rewind(); st.path.moveTo(gx - hw, H); st.path.quadraticBezierTo(gx - hw * 0.4f + lean * 0.4f, H - gh * 0.6f, gx + lean, H - gh)
            st.path.quadraticBezierTo(gx + hw * 0.6f + lean * 0.5f, H - gh * 0.5f, gx + hw, H); st.path.close()
            drawPath(st.path, col)
        }
    }
}

// ------------------------------------------------------------------------------------------------- Tranche : le panier

private val FRUIT_JUICE = intArrayOf(0xFFFF5A6E.toInt(), 0xFFFFA62B.toInt(), 0xFFF4F1B0.toInt(), 0xFF9BD44A.toInt(), 0xFFFFE85A.toInt())

/** Un morceau de fruit coupé, de rayon [r] : 0 pastèque, 1 orange, 2 pomme, 3 kiwi, 4 citron. */
private fun DrawScope.drawFruit(kind: Int, x: Float, y: Float, r: Float, rot: Float) {
    val o = r * 0.14f
    withTransform({ translate(x, y); rotate(rot, Offset.Zero) }) {
        when (kind) {
            0 -> {  // quartier de pastèque (demi-disque)
                drawArc(GR_INK, 0f, 180f, true, Offset(-r - o, -r - o), Size((r + o) * 2f, (r + o) * 2f))
                drawRect(GR_INK, Offset(-r - o, -o), Size((r + o) * 2f, o))
                drawArc(Color(0xFF2F9E44), 0f, 180f, true, Offset(-r, -r), Size(r * 2f, r * 2f))
                drawArc(Color(0xFFD8F5A2), 0f, 180f, true, Offset(-r * 0.86f, -r * 0.86f), Size(r * 1.72f, r * 1.72f))
                drawArc(Color(0xFFFF5A6E), 0f, 180f, true, Offset(-r * 0.76f, -r * 0.76f), Size(r * 1.52f, r * 1.52f))
                for (i in -1..1) drawOval(GR_INK, Offset(i * r * 0.36f - r * 0.05f, r * (0.20f + 0.14f * (1 - abs(i)))), Size(r * 0.10f, r * 0.16f))
                drawRect(Color(0x33FFFFFF), Offset(-r * 0.70f, 0f), Size(r * 1.40f, r * 0.10f))
            }
            1, 4 -> {  // rondelle d'agrume
                val rind = if (kind == 1) Color(0xFFFF9A1F) else Color(0xFFFFD83D); val pulp = if (kind == 1) Color(0xFFFFB84D) else Color(0xFFFFEE7A)
                drawCircle(GR_INK, r + o, Offset.Zero); drawCircle(rind, r, Offset.Zero); drawCircle(Color(0xFFFFF6DC), r * 0.84f, Offset.Zero); drawCircle(pulp, r * 0.74f, Offset.Zero)
                for (i in 0 until 4) { val a = i * 0.7854f; drawLine(Color(0xFFFFF6DC), Offset(-cos(a) * r * 0.74f, -sin(a) * r * 0.74f), Offset(cos(a) * r * 0.74f, sin(a) * r * 0.74f), r * 0.07f) }
                drawCircle(Color(0xFFFFF6DC), r * 0.10f, Offset.Zero)
            }
            2 -> {  // demi-pomme
                drawCircle(GR_INK, r + o, Offset.Zero); drawCircle(Color(0xFFE5433B), r, Offset.Zero); drawCircle(Color(0xFFFFF5DA), r * 0.84f, Offset.Zero)
                drawOval(Color(0xFFF3E3B4), Offset(-r * 0.30f, -r * 0.42f), Size(r * 0.60f, r * 0.84f))
                drawOval(Color(0xFF5B3A1E), Offset(-r * 0.17f, -r * 0.14f), Size(r * 0.12f, r * 0.24f)); drawOval(Color(0xFF5B3A1E), Offset(r * 0.05f, -r * 0.14f), Size(r * 0.12f, r * 0.24f))
            }
            else -> {  // rondelle de kiwi
                drawCircle(GR_INK, r + o, Offset.Zero); drawCircle(Color(0xFF8A6B3B), r, Offset.Zero); drawCircle(Color(0xFF9BD44A), r * 0.88f, Offset.Zero); drawCircle(Color(0xFFC8EC7A), r * 0.58f, Offset.Zero)
                drawCircle(Color(0xFFFFF9E0), r * 0.26f, Offset.Zero)
                for (i in 0 until 9) { val a = i * 0.6981f; drawCircle(GR_INK, r * 0.055f, Offset(cos(a) * r * 0.42f, sin(a) * r * 0.42f)) }
            }
        }
    }
}

private fun DrawScope.drawSliceBasket(st: GrStage, t: Float, top: Float, score: Int, shown: Int, slam: Float, record: Boolean) {
    val dp = density; val W = size.width; val H = size.height
    val bw = min(min(W * 0.44f, 168f * dp), (H - top) * 0.74f); val bh = bw * 0.50f
    val cx = W / 2f; val bottom = H - 8f * dp; val rimY = bottom - bh
    val handleTop = rimY - bw * 0.30f
    val scoreCy = top + (handleTop - top) * 0.46f
    val pieces = if (score <= 0) 0 else (score / 30).coerceIn(5, 18)
    val span = COUNT_DUR - 0.05f
    // le dernier morceau tombé fait rebondir le panier
    var bump = 0f
    for (i in 0 until pieces) { val d = t - (T_COUNT + 0.40f + span * i / pieces); if (d > 0f && d < 0.5f) bump = maxOf(bump, exp(-9f * d) * sin(d * 26f)) }
    if (record) drawRays(st, cx, scoreCy, min(W, H) * 0.62f, t, ((t - T_SLAM) / 0.4f).coerceIn(0f, 1f))
    val inK = grElastic((t - 0.20f) / 0.6f)
    if (inK <= 0f) return
    drawOval(Color(0x4D000000), Offset(cx - bw * 0.55f, bottom - 6f * dp), Size(bw * 1.10f, 14f * dp), alpha = inK.coerceIn(0f, 1f))
    // ---- arrière du panier : anse et intérieur sombre
    withTransform({ translate(cx, bottom); scale(inK * (1f + 0.05f * bump), inK * (1f - 0.07f * bump), Offset.Zero) }) {
        drawArc(GR_INK, 180f, 180f, false, Offset(-bw * 0.40f, -bh - bw * 0.30f), Size(bw * 0.80f, bw * 0.60f), style = Stroke(13f * dp, cap = StrokeCap.Round))
        drawArc(Color(0xFFB9793F), 180f, 180f, false, Offset(-bw * 0.40f, -bh - bw * 0.30f), Size(bw * 0.80f, bw * 0.60f), style = Stroke(7.5f * dp, cap = StrokeCap.Round))
        drawArc(Color(0x66FFFFFF), 200f, 60f, false, Offset(-bw * 0.40f, -bh - bw * 0.30f), Size(bw * 0.80f, bw * 0.60f), style = Stroke(2f * dp, cap = StrokeCap.Round))
        drawOval(GR_INK, Offset(-bw / 2f - 3f * dp, -bh - 13f * dp), Size(bw + 6f * dp, 26f * dp))
        drawOval(Color(0xFF7A4A22), Offset(-bw / 2f, -bh - 10f * dp), Size(bw, 20f * dp))
    }
    // ---- les morceaux : ils tombent du ciel l'un après l'autre et s'entassent au-dessus du bord
    for (i in 0 until pieces) {
        val t0 = T_COUNT + span * i / pieces
        val d = t - t0
        if (d <= 0f) continue
        val h1 = grHash(i, 31); val h2 = grHash(i, 37)
        val r = (13f + 5f * h2) * dp
        val restX = cx + (h1 - 0.5f) * bw * 0.66f
        val restY = rimY - 2f * dp - (i % 4) * 5.5f * dp - (i / 6) * 3f * dp + bump * 3f * dp
        val k = (d / 0.40f).coerceIn(0f, 1f)
        val x = restX + (h2 - 0.5f) * W * 0.30f * (1f - k)
        val y = if (k < 1f) restY - (1f - k * k) * (restY + 40f * dp) else restY
        val settle = if (k >= 1f) exp(-7f * (d - 0.40f)) * sin((d - 0.40f) * 22f) * 5f else 0f
        drawFruit(i % 5, x, y, r, h1 * 360f + (1f - k) * 240f * (if (i % 2 == 0) 1f else -1f) + settle)
        // éclaboussure à l'arrivée
        val q = (d - 0.40f) / 0.35f
        if (q > 0f && q < 1f) for (j in 0 until 6) {
            val ang = -3.1416f * (0.12f + 0.76f * j / 5f)
            drawCircle(Color(FRUIT_JUICE[i % 5]).copy(alpha = 1f - q), (3.4f - 2f * q) * dp, Offset(restX + cos(ang) * (10f + 26f * q) * dp, rimY + sin(ang) * (8f + 30f * q) * dp + 30f * dp * q * q))
        }
    }
    // ---- le score, par-dessus les morceaux qui tombent
    drawScore(st, shown, cx, scoreCy, min((handleTop - top) * 0.74f, 66f * dp), W * 0.84f, slam)
    drawBurst(cx, scoreCy, t - T_SLAM, if (record) 26 else 12, W * (if (record) 0.40f else 0.26f))
    // ---- avant du panier : osier tressé, bord épais
    withTransform({ translate(cx, bottom); scale(inK * (1f + 0.05f * bump), inK * (1f - 0.07f * bump), Offset.Zero) }) {
        st.path.rewind()
        st.path.moveTo(-bw / 2f, -bh); st.path.lineTo(bw / 2f, -bh)
        st.path.cubicTo(bw * 0.50f, -bh * 0.30f, bw * 0.44f, 0f, bw * 0.30f, 0f); st.path.lineTo(-bw * 0.30f, 0f)
        st.path.cubicTo(-bw * 0.44f, 0f, -bw * 0.50f, -bh * 0.30f, -bw / 2f, -bh); st.path.close()
        drawPath(st.path, GR_INK, style = Stroke(6f * dp, join = StrokeJoin.Round))
        drawPath(st.path, Color(0xFFE0A85C))
        clipPath(st.path) {
            // tressage : les brins passent dessus puis dessous (damier clair / sombre, chaque brin bombé)
            val rows = 5; val cols = 11; val rh = bh / rows; val cw = bw / cols
            for (rI in 0 until rows) for (c in 0 until cols) {
                val xx = -bw / 2f + c * cw; val yy = -bh + rI * rh
                val over = (rI + c) % 2 == 0
                drawRoundRect(if (over) Color(0xFFEBB96C) else Color(0xFFCB8F4C), Offset(xx + 0.7f * dp, yy + 1.1f * dp), Size(cw - 1.4f * dp, rh - 2.2f * dp), CornerRadius(rh * 0.24f, rh * 0.24f))
                if (over) drawRoundRect(Color(0x59FFFFFF), Offset(xx + 2.4f * dp, yy + 2.6f * dp), Size(cw - 4.8f * dp, rh * 0.22f), CornerRadius(rh * 0.11f, rh * 0.11f))
                else drawRoundRect(Color(0x338A5522), Offset(xx + 0.8f * dp, yy + rh * 0.55f), Size(cw - 1.6f * dp, rh * 0.36f), CornerRadius(rh * 0.18f, rh * 0.18f))
            }
            // le panier est rond : ses flancs s'assombrissent
            drawRect(Color(0x338A5522), Offset(bw * 0.30f, -bh), Size(bw * 0.20f, bh)); drawRect(Color(0x1F8A5522), Offset(-bw / 2f, -bh), Size(bw * 0.12f, bh))
        }
        drawRoundRect(GR_INK, Offset(-bw / 2f - 8f * dp, -bh - 8f * dp), Size(bw + 16f * dp, 17f * dp), CornerRadius(8.5f * dp, 8.5f * dp))
        drawRoundRect(Color(0xFFF0C27A), Offset(-bw / 2f - 5f * dp, -bh - 5f * dp), Size(bw + 10f * dp, 11f * dp), CornerRadius(5.5f * dp, 5.5f * dp))
        drawRoundRect(Color(0x66FFFFFF), Offset(-bw / 2f - 1f * dp, -bh - 3.4f * dp), Size(bw * 0.55f, 2.6f * dp), CornerRadius(1.3f * dp, 1.3f * dp))
    }
}

// ---------------------------------------------------------------------------------------------- Topiaire : le concours

private val MEDAL = intArrayOf(0xFFFFC938.toInt(), 0xFFCBD5E4.toInt(), 0xFFEE9656.toInt())

/** Trace dans [p] la silhouette taillée de la forme [kind] (0 boule, 1 cube, 2 cône, 3 lapin, 4 étoile, 5 cœur, 6 canard),
 *  posée sur son tronc au point (0, 0), à l'échelle [s]. */
private fun topiaryShape(p: Path, kind: Int, s: Float) {
    p.rewind()
    when (kind) {
        0 -> p.addOval(androidx.compose.ui.geometry.Rect(-0.82f * s, -2.14f * s, 0.82f * s, -0.50f * s))
        1 -> p.addRoundRect(androidx.compose.ui.geometry.RoundRect(-0.74f * s, -2.02f * s, 0.74f * s, -0.54f * s, CornerRadius(0.16f * s, 0.16f * s)))
        2 -> { p.moveTo(0f, -2.36f * s); p.quadraticBezierTo(0.30f * s, -1.60f * s, 0.84f * s, -0.52f * s); p.quadraticBezierTo(0f, -0.34f * s, -0.84f * s, -0.52f * s); p.quadraticBezierTo(-0.30f * s, -1.60f * s, 0f, -2.36f * s); p.close() }
        3 -> {
            p.addOval(androidx.compose.ui.geometry.Rect(-0.66f * s, -1.50f * s, 0.66f * s, -0.30f * s))
            p.addOval(androidx.compose.ui.geometry.Rect(-0.42f * s, -2.06f * s, 0.42f * s, -1.22f * s))
            p.addOval(androidx.compose.ui.geometry.Rect(-0.40f * s, -2.70f * s, -0.12f * s, -1.80f * s)); p.addOval(androidx.compose.ui.geometry.Rect(0.12f * s, -2.70f * s, 0.40f * s, -1.80f * s))
            p.addOval(androidx.compose.ui.geometry.Rect(0.52f * s, -0.86f * s, 0.90f * s, -0.48f * s))
        }
        4 -> {
            for (i in 0 until 10) {
                val a = -1.5708f + i * 0.62832f; val r = (if (i % 2 == 0) 0.98f else 0.48f) * s
                if (i == 0) p.moveTo(cos(a) * r, -1.50f * s + sin(a) * r) else p.lineTo(cos(a) * r, -1.50f * s + sin(a) * r)
            }
            p.close()
        }
        5 -> { p.moveTo(0f, -0.48f * s); p.cubicTo(-1.36f * s, -1.30f * s, -0.86f * s, -2.50f * s, 0f, -1.80f * s); p.cubicTo(0.86f * s, -2.50f * s, 1.36f * s, -1.30f * s, 0f, -0.48f * s); p.close() }
        else -> {
            p.addOval(androidx.compose.ui.geometry.Rect(-0.80f * s, -1.40f * s, 0.62f * s, -0.36f * s))
            p.addOval(androidx.compose.ui.geometry.Rect(0.14f * s, -2.14f * s, 0.86f * s, -1.42f * s))
            p.moveTo(0.78f * s, -1.90f * s); p.lineTo(1.18f * s, -1.72f * s); p.lineTo(0.78f * s, -1.58f * s); p.close()
            p.moveTo(-0.70f * s, -1.10f * s); p.lineTo(-1.10f * s, -1.62f * s); p.lineTo(-0.40f * s, -1.30f * s); p.close()
        }
    }
}

/** Une plante taillée dans son pot bleu, pied du tronc en ([cx], [by]) ; [k] = apparition (0..1, élastique). */
private fun DrawScope.drawTopiary(st: GrStage, kind: Int, cx: Float, by: Float, s: Float, k: Float, sway: Float) {
    if (k <= 0f) return
    val dp = density
    // pot (bol émaillé bleu, comme celui du jeu)
    st.path2.rewind(); st.path2.moveTo(cx - 0.56f * s, by - 0.08f * s); st.path2.lineTo(cx + 0.56f * s, by - 0.08f * s)
    st.path2.quadraticBezierTo(cx + 0.50f * s, by + 0.50f * s, cx + 0.26f * s, by + 0.50f * s); st.path2.lineTo(cx - 0.26f * s, by + 0.50f * s)
    st.path2.quadraticBezierTo(cx - 0.50f * s, by + 0.50f * s, cx - 0.56f * s, by - 0.08f * s); st.path2.close()
    drawPath(st.path2, GR_INK, style = Stroke(3.2f * dp, join = StrokeJoin.Round))
    drawPath(st.path2, Color(0xFF3E7FD6))
    clipPath(st.path2) { drawRect(Color(0x40FFFFFF), Offset(cx - 0.56f * s, by - 0.1f * s), Size(0.30f * s, 0.7f * s)); drawRect(Color(0x33000000), Offset(cx - 0.6f * s, by + 0.30f * s), Size(1.2f * s, 0.3f * s)) }
    drawRoundRect(GR_INK, Offset(cx - 0.66f * s - 1.4f * dp, by - 0.20f * s - 1.4f * dp), Size(1.32f * s + 2.8f * dp, 0.22f * s + 2.8f * dp), CornerRadius(0.11f * s, 0.11f * s))
    drawRoundRect(Color(0xFF6FA6F0), Offset(cx - 0.66f * s, by - 0.20f * s), Size(1.32f * s, 0.22f * s), CornerRadius(0.10f * s, 0.10f * s))
    // tronc + feuillage (il jaillit du pot)
    withTransform({ translate(cx, by - 0.18f * s); rotate(sway, Offset.Zero); scale(k, k, Offset.Zero) }) {
        drawRoundRect(GR_INK, Offset(-0.13f * s, -0.80f * s), Size(0.26f * s, 0.84f * s), CornerRadius(0.06f * s, 0.06f * s))
        drawRoundRect(Color(0xFF8A5A2E), Offset(-0.07f * s, -0.80f * s), Size(0.14f * s, 0.80f * s))
        topiaryShape(st.path, kind, s)
        drawPath(st.path, GR_INK, style = Stroke(3.6f * dp, join = StrokeJoin.Round))
        drawPath(st.path, Color(0xFF4DB84A))
        drawPath(st.path, Color(0xFF4DB84A), style = Stroke(1.2f * dp, join = StrokeJoin.Round))
        clipPath(st.path) {
            drawCircle(Color(0xFF7FD95C), 0.86f * s, Offset(-0.42f * s, -1.90f * s))
            drawCircle(Color(0xFFB4EE7A), 0.36f * s, Offset(-0.46f * s, -1.98f * s))
            drawCircle(Color(0xFF2F8F3A), 0.78f * s, Offset(0.62f * s, -0.46f * s))
            // feuillage : petites touches claires et sombres
            for (i in 0 until 14) {
                val fx = (grHash(i + kind * 17, 41) - 0.5f) * 1.9f * s; val fy = -0.4f * s - grHash(i + kind * 17, 43) * 2.2f * s
                drawCircle(if (i % 2 == 0) Color(0x40C8F58A) else Color(0x33236B2D), (0.10f + 0.08f * grHash(i, 47)) * s, Offset(fx, fy))
            }
            // trois petites fleurs blanches
            for (i in 0 until 3) {
                val fx = (grHash(i + kind * 5, 51) - 0.5f) * 0.9f * s; val fy = -0.75f * s - grHash(i + kind * 5, 53) * 1.0f * s
                for (j in 0 until 5) { val a = j * 1.2566f; drawCircle(Color.White, 0.062f * s, Offset(fx + cos(a) * 0.075f * s, fy + sin(a) * 0.075f * s)) }
                drawCircle(Color(0xFFFFD84D), 0.045f * s, Offset(fx, fy))
            }
        }
    }
}

private fun DrawScope.drawZenJury(st: GrStage, g: GardenGame?, t: Float, top: Float, shown: Int, slam: Float, stat: String?, record: Boolean) {
    val dp = density; val W = size.width; val H = size.height
    val total = g?.plantPrecisions?.size ?: 0
    val maxPots = (W / (62f * dp)).toInt().coerceIn(3, 5)
    val n = min(total, maxPots)
    val shownPots = if (n == 0) 1 else n
    // (peu de plantes : elles sont plus grandes)
    val slot = min(W * 0.92f / shownPots, 112f * dp)
    val benchY = H - 36f * dp
    val s = min(slot * 0.36f, (benchY - top) * 0.20f)
    val plantsTop = benchY - 3.0f * s
    // ---- score (et rayons du record) dans le haut de la scène
    val room = plantsTop - top
    val scoreTs = min(room * (if (stat != null) 0.52f else 0.62f), 64f * dp)
    val scoreCy = top + room * (if (stat != null) 0.36f else 0.46f)
    if (record) drawRays(st, W / 2f, scoreCy, min(W, H) * 0.62f, t, ((t - T_SLAM) / 0.4f).coerceIn(0f, 1f))
    drawScore(st, shown, W / 2f, scoreCy, scoreTs, W * 0.84f, slam)
    drawBurst(W / 2f, scoreCy, t - T_SLAM, if (record) 26 else 12, W * (if (record) 0.40f else 0.26f))
    if (stat != null) {
        val a = ((t - 0.5f) / 0.4f).coerceIn(0f, 1f)
        val ts = run { st.fill.textSize = 100f; min(14.5f * dp, W * 0.90f * 100f / st.fill.measureText(stat).coerceAtLeast(1f)) }
        if (a > 0f) drawIntoCanvas { c -> grText(st, c.nativeCanvas, stat, W / 2f, scoreCy + scoreTs * 0.50f + ts * 1.35f, ts, 0xFFFFFFFF.toInt(), a, 0.30f) }
    }
    // ---- le banc du concours
    val kb = grEase((t - 0.15f) / 0.4f)
    val bwid = min(W * 0.96f, maxOf(slot * shownPots + 26f * dp, W * 0.62f)); val bx = (W - bwid) / 2f
    withTransform({ translate(0f, (1f - kb) * 60f * dp) }) {
        for (side in intArrayOf(0, 1)) { val lx = bx + (if (side == 0) 16f * dp else bwid - 30f * dp)
            drawRoundRect(GR_INK, Offset(lx - 2.5f * dp, benchY + 6f * dp), Size(19f * dp, 34f * dp), CornerRadius(4f * dp, 4f * dp))
            drawRect(Color(0xFF9B6A3C), Offset(lx, benchY + 8f * dp), Size(14f * dp, 30f * dp)) }
        drawRoundRect(Color(0x40000000), Offset(bx, benchY + 3f * dp), Size(bwid, 14f * dp), CornerRadius(6f * dp, 6f * dp))
        drawRoundRect(GR_INK, Offset(bx - 3f * dp, benchY - 3f * dp), Size(bwid + 6f * dp, 17f * dp), CornerRadius(7f * dp, 7f * dp))
        drawRoundRect(Color(0xFFD9A05B), Offset(bx, benchY), Size(bwid, 11f * dp), CornerRadius(5f * dp, 5f * dp))
        drawRoundRect(Color(0xFFC08748), Offset(bx, benchY + 6f * dp), Size(bwid, 5f * dp), CornerRadius(2.5f * dp, 2.5f * dp))
        drawRoundRect(Color(0x59FFFFFF), Offset(bx + 5f * dp, benchY + 1.6f * dp), Size(bwid - 10f * dp, 2.2f * dp), CornerRadius(1.1f * dp, 1.1f * dp))
    }
    // ---- les plantes, l'une après l'autre, puis leur note (carte du jury : or, argent, bronze)
    val x0 = W / 2f - slot * (shownPots - 1) / 2f
    for (i in 0 until shownPots) {
        val kind: Int; val prec: Int
        if (n == 0) { kind = g?.shapeKind ?: 0; prec = g?.avgPrecision ?: 0 }
        else { val e = g!!.plantPrecisions[total - n + i]; kind = e.first; prec = e.second }
        val at = 0.50f + i * 0.24f
        val cx = x0 + i * slot; val by = benchY - 0.50f * s - 1f * dp
        val k = grElastic((t - at) / 0.55f)
        // petit nuage de feuilles à l'apparition
        val q = (t - at) / 0.5f
        if (q > 0f && q < 1f) for (j in 0 until 7) {
            val ang = j * 0.8976f; val d = s * (0.6f + 1.3f * q)
            withTransform({ translate(cx + cos(ang) * d, by - 1.3f * s + sin(ang) * d); rotate(j * 51f + q * 200f, Offset.Zero); scale(4.5f * dp * (1f - q), 3f * dp * (1f - q), Offset.Zero) }) { drawPath(st.leaf, Color(0xFF8BE05A)) }
        }
        drawTopiary(st, kind % 7, cx, by, s, k, sin(t * 1.7f + i * 1.3f) * 1.6f)
        // carte de note, accrochée au banc
        val kc = grElastic((t - at - 0.28f) / 0.5f)
        if (kc > 0f) {
            val m = if (n == 0) -1 else if (prec >= 95) 0 else if (prec >= 80) 1 else 2
            val cw = min(slot * 0.84f, 52f * dp); val ch = 20f * dp; val cyC = benchY + 13f * dp
            withTransform({ translate(cx, cyC); rotate(sin(t * 2.1f + i) * 2.5f, Offset.Zero); scale(1f, kc, Offset.Zero) }) {
                drawRoundRect(GR_INK, Offset(-cw / 2f - 2.2f * dp, -2.2f * dp), Size(cw + 4.4f * dp, ch + 4.4f * dp), CornerRadius(7f * dp, 7f * dp))
                drawRoundRect(if (m < 0) Color(0xFFF4EFE2) else Color(MEDAL[m]), Offset(-cw / 2f, 0f), Size(cw, ch), CornerRadius(5f * dp, 5f * dp))
                drawRoundRect(Color(0x66FFFFFF), Offset(-cw / 2f + 2f * dp, 1.6f * dp), Size(cw - 4f * dp, ch * 0.36f), CornerRadius(3f * dp, 3f * dp))
                val nd = grDigits(st.buf, prec, percent = true)
                val ts = run { st.fill.textSize = 12.5f * dp; min(12.5f * dp, 12.5f * dp * (cw - 6f * dp) / st.fill.measureText(st.buf, 0, nd).coerceAtLeast(1f)) }
                drawIntoCanvas { c -> st.fill.textSize = ts; st.fill.color = INK; st.fill.alpha = 255; c.nativeCanvas.drawText(st.buf, 0, nd, 0f, ch / 2f + ts * 0.36f, st.fill) }
            }
            // éclat sur une médaille d'or
            if (m == 0) { val ph = ((t * 0.8f + i * 0.37f) % 1f); val gk = sin(ph * 3.1416f)
                drawCircle(Color.White.copy(alpha = 0.9f * gk), 2.6f * dp * gk, Offset(cx + cw * 0.36f, cyC + 3f * dp)) }
        }
    }
}

// --------------------------------------------------------------------------------------------------------------------- panneau

/** Pièce d'or dessinée (plus d'émoji) : tranche sombre, listel, reflet en biais. */
private fun DrawScope.drawCoin(cx: Float, cy: Float, r: Float, a: Float = 1f) {
    drawCircle(GR_INK.copy(alpha = a), r * 1.16f, Offset(cx, cy))
    drawCircle(Color(0xFFD9860B).copy(alpha = a), r, Offset(cx, cy))
    drawCircle(Color(0xFFFFCB3D).copy(alpha = a), r * 0.90f, Offset(cx, cy - r * 0.08f))
    drawCircle(Color(0xFFE79A12).copy(alpha = a), r * 0.62f, Offset(cx, cy - r * 0.08f), style = Stroke(r * 0.13f))
    drawLine(Color(0xFFFFF6C9).copy(alpha = a), Offset(cx - r * 0.52f, cy - r * 0.20f), Offset(cx - r * 0.10f, cy - r * 0.66f), r * 0.20f, StrokeCap.Round)
}

/** Texte sur UNE ligne, jamais coupé : la taille part de [maxSp] et rétrécit tant que le texte déborde. */
@Composable
private fun GrFit(text: String, maxSp: Float, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Black, align: TextAlign = TextAlign.Start) {
    var sp by remember(text, maxSp) { mutableStateOf(maxSp) }
    var fits by remember(text, maxSp) { mutableStateOf(false) }
    Text(text, color = color, fontWeight = weight, fontSize = sp.sp, maxLines = 1, softWrap = false, textAlign = align, style = TextStyle(fontFamily = GR_FONT),
        modifier = modifier.alpha(if (fits) 1f else 0f),
        onTextLayout = { if (it.hasVisualOverflow && sp > maxSp * 0.5f) sp *= 0.93f else fits = true })
}

/** Les pièces gagnées : elles s'envolent une à une vers la bourse, dont le total grimpe. */
@Composable
private fun RewardRow(st: GrStage, clock: MutableFloatState, earned: Int, dailyBonus: Boolean) {
    val coins by Settings.coins
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // panneau étroit (paysage) : la bourse passe sous le gain au lieu de l'écraser
        val narrow = maxWidth < 262.dp
        Box(Modifier.fillMaxWidth().height(if (narrow) 76.dp else 44.dp)) {
            Row(Modifier.fillMaxWidth().height(if (narrow) 40.dp else 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 34.dp).graphicsLayer {
                    val k = grElastic((clock.floatValue - T_SLAM - 0.05f) / 0.5f); scaleX = k; scaleY = k; alpha = k.coerceIn(0f, 1f)
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }) {
                    GrFit(stringResource(R.string.gz_earned, earned), 21f, Color.White)
                    if (dailyBonus) GrFit(stringResource(R.string.gz_daily_bonus), 13f, GR_GOLD, weight = FontWeight.Bold)
                }
                if (!narrow) Spacer(Modifier.width(112.dp))
            }
            Canvas(Modifier.fillMaxSize()) {
                val t = clock.floatValue; val dp = density
                val rowCy = (if (narrow) 20f else 22f) * dp
                val k0 = grElastic((t - T_SLAM - 0.05f) / 0.5f)
                if (k0 > 0f) drawCoin(15f * dp, rowCy, 11f * dp * k0.coerceAtMost(1.15f))
                // bourse (à droite, ou centrée dessous)
                val pw = 104f * dp; val ph = (if (narrow) 32f else 36f) * dp
                val px = if (narrow) (size.width - pw) / 2f else size.width - pw; val py = if (narrow) 42f * dp else rowCy - ph / 2f
                val fly = ((t - T_COINS) / COINS_DUR).coerceIn(0f, 1f)
                val hit = if (t > T_COINS && t < T_COINS + COINS_DUR + 0.3f) abs(sin((t - T_COINS) * 26f)) * 0.06f else 0f
                withTransform({ scale(1f + hit, 1f + hit, Offset(px + pw / 2f, py + ph / 2f)) }) {
                    drawRoundRect(Color(0x59000000), Offset(px, py), Size(pw, ph), CornerRadius(ph / 2f, ph / 2f))
                    drawRoundRect(GR_GOLD.copy(alpha = (0.55f + 4.5f * hit).coerceAtMost(1f)), Offset(px, py), Size(pw, ph), CornerRadius(ph / 2f, ph / 2f), style = Stroke(1.8f * dp))
                    drawCoin(px + 19f * dp, py + ph / 2f, 10f * dp)
                    val n = grDigits(st.buf, coins - (earned * (1f - fly)).toInt())
                    drawIntoCanvas { c ->
                        st.fill.textSize = 100f
                        val ts = min(19f * dp, 100f * (pw - 46f * dp) / st.fill.measureText(st.buf, 0, n).coerceAtLeast(1f))
                        st.fill.textSize = ts; st.fill.color = 0xFFFFC94D.toInt(); st.fill.alpha = 255
                        c.nativeCanvas.drawText(st.buf, 0, n, px + 33f * dp + (pw - 44f * dp) / 2f, py + ph / 2f + ts * 0.36f, st.fill)
                    }
                }
                // pièces en vol : une cloche du gain vers la bourse
                if (earned > 0 && t > T_COINS && t < T_COINS + COINS_DUR + 0.1f) for (i in 0 until 8) {
                    val q = ((t - T_COINS - i * 0.09f) / 0.42f)
                    if (q <= 0f || q >= 1f) continue
                    val e = q * q * (3f - 2f * q)
                    val x = 15f * dp + (px + 19f * dp - 15f * dp) * e
                    val y = rowCy + (py + ph / 2f - rowCy) * e - sin(q * 3.1416f) * (16f + 6f * (i % 3)) * dp
                    drawCoin(x, y, 7.5f * dp)
                }
            }
        }
    }
}

/** Après une partie : si un outil de la filière suivante est abordable, on le propose directement (+ raccourci atelier). */
@Composable
private fun ShopCard(st: GrStage, onWorkshop: () -> Unit, compact: Boolean = false) {
    val coins by Settings.coins
    val manual by Settings.gardenManualTier
    val electric by Settings.gardenElectricTier
    val candidates = listOfNotNull(TOOLS.firstOrNull { !it.electric && it.tier == manual + 1 }, TOOLS.firstOrNull { it.electric && it.tier == electric + 1 })
    val offer = candidates.filter { it.cost <= coins }.minByOrNull { it.cost } ?: candidates.minByOrNull { it.cost }
    val shape = RoundedCornerShape(20.dp)
    val chipH = if (compact) 40.dp else 44.dp
    Column(Modifier.fillMaxWidth().clip(shape).background(Color(0x1FFFFFFF)).border(1.dp, Color(0x33FFFFFF), shape).padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 10.dp)) {
        if (offer != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // médaillon de l'outil : illustration de l'Atelier ; à défaut ciseaux (manuel) ou éclair (électrique), dessinés
                val tc = Color(offer.r, offer.g, offer.b)
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val art = remember(offer.id) { GardenToolArt.get(ctx, offer.id) }
                Canvas(Modifier.size(if (compact) 40.dp else 46.dp)) {
                    val r = size.minDimension / 2f; val c = Offset(r, r); val dp = density
                    drawCircle(GR_INK, r); drawCircle(if (art != null) Color(0xFFFFF6E2) else tc, r - 2.6f * dp, c)
                    if (art == null) drawArc(Color(0x59FFFFFF), 200f, 120f, false, Offset(r * 0.30f, r * 0.30f), Size(r * 1.40f, r * 1.40f), style = Stroke(2.2f * dp, cap = StrokeCap.Round))
                    if (art != null) {
                        val d = (r * 1.66f).toInt(); val o = (r - d / 2f).toInt()
                        drawImage(art, dstOffset = androidx.compose.ui.unit.IntOffset(o, o), dstSize = androidx.compose.ui.unit.IntSize(d, d), filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
                    } else if (offer.electric) {
                        st.path.rewind(); st.path.moveTo(r * 1.12f, r * 0.36f); st.path.lineTo(r * 0.62f, r * 1.08f); st.path.lineTo(r * 0.96f, r * 1.08f)
                        st.path.lineTo(r * 0.84f, r * 1.66f); st.path.lineTo(r * 1.40f, r * 0.88f); st.path.lineTo(r * 1.04f, r * 0.88f); st.path.close()
                        drawPath(st.path, GR_INK, style = Stroke(3.4f * dp, join = StrokeJoin.Round)); drawPath(st.path, Color.White)
                    } else for (pass in 0..1) {
                        val col = if (pass == 0) GR_INK else Color.White; val wd = if (pass == 0) 6.4f * dp else 3.2f * dp
                        drawLine(col, Offset(r * 0.78f, r * 1.10f), Offset(r * 1.50f, r * 0.52f), wd, StrokeCap.Round)
                        drawLine(col, Offset(r * 0.78f, r * 0.90f), Offset(r * 1.50f, r * 1.48f), wd, StrokeCap.Round)
                        drawCircle(col, r * 0.20f, Offset(r * 0.58f, r * 0.70f), style = Stroke(wd * 0.9f)); drawCircle(col, r * 0.20f, Offset(r * 0.58f, r * 1.30f), style = Stroke(wd * 0.9f))
                    }
                }
                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                    GrFit(stringResource(R.string.gz_new_tool), 12.5f, Color.White.copy(alpha = 0.78f), weight = FontWeight.Bold)
                    GrFit(stringResource(offer.nameRes), 18f, Color.White)
                }
            }
            val can = coins >= offer.cost
            val buy: @Composable (Modifier) -> Unit = { m ->
                GrChip(stringResource(R.string.gz_buy), if (can) Color(0xFFFFC94D) else Color(0xFF8E8A99), if (can) Color(0xFFF08A12) else Color(0xFF6F6B7C), m, price = offer.cost, enabled = can, height = chipH) {
                    if (Settings.buyGardenTool(offer.id, offer.electric, offer.tier, offer.cost)) Sfx.play("gz_buy")
                }
            }
            // carte étroite (paysage) : l'un sous l'autre, sinon « Acheter » et son prix ne tiennent pas
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = if (compact) 7.dp else 9.dp)) {
                if (maxWidth < 250.dp) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    buy(Modifier.fillMaxWidth()); GrChip(stringResource(R.string.gz_workshop), Color(0xFFA9805F), Color(0xFF6E4B33), Modifier.fillMaxWidth(), height = chipH, onClick = onWorkshop)
                } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    buy(Modifier.weight(1.35f)); GrChip(stringResource(R.string.gz_workshop), Color(0xFFA9805F), Color(0xFF6E4B33), Modifier.weight(1f), onClick = onWorkshop)
                }
            }
        } else GrChip(stringResource(R.string.gz_workshop), Color(0xFFA9805F), Color(0xFF6E4B33), Modifier.fillMaxWidth(), onClick = onWorkshop)
    }
}

/** Bouton secondaire du panneau (Acheter, Atelier) : dégradé, lèvre sombre en bas, libellé qui rétrécit si besoin. */
@Composable
private fun GrChip(label: String, top: Color, bottom: Color, modifier: Modifier = Modifier, price: Int = -1, enabled: Boolean = true, height: Dp = 44.dp, onClick: () -> Unit) {
    var down by remember { mutableStateOf(0L) }
    val brush = remember(top, bottom) { Brush.verticalGradient(listOf(top, bottom)) }
    Row(modifier.height(height).partyKeep().graphicsLayer { val k = if (down != 0L) 0.95f else 1f; scaleX = k; scaleY = k }
        .drawBehind {
            val r = CornerRadius(size.height / 2f, size.height / 2f); val dp = density
            drawRoundRect(Color(0x66000000), Offset(0f, 3f * dp), Size(size.width, size.height - 1f * dp), r)
            drawRoundRect(brush, Offset.Zero, Size(size.width, size.height - 3f * dp), r)
            drawRoundRect(Color(0x4DFFFFFF), Offset(6f * dp, 3f * dp), Size(size.width - 12f * dp, (size.height - 3f * dp) * 0.38f), CornerRadius(size.height / 3f, size.height / 3f))
        }
        .clickableNoRipple { if (enabled) { down = System.nanoTime(); onClick() } }.padding(start = 12.dp, end = 12.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        GrFit(label, 16.5f, Color.White, Modifier.weight(1f, fill = false))
        if (price >= 0) {
            Canvas(Modifier.padding(start = 7.dp).size(19.dp)) { drawCoin(size.width / 2f, size.height / 2f, size.width * 0.42f) }
            Text(" $price", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.5.sp, maxLines = 1, softWrap = false, style = TextStyle(fontFamily = GR_FONT))
        }
    }
    LaunchedEffect(down) { if (down != 0L) { delay(130); down = 0L } }
}

private val DATE_RX = Regex("""\d{1,2}[/.\-]\d{1,2}[/.\-]\d{2,4}""")

/** Les trois meilleurs scores, sur des étiquettes de jardin (or, argent, bronze) ; celle de la partie qu'on vient de jouer brille. */
@Composable
private fun BestScores(st: GrStage, clock: MutableFloatState, look: GrLook, gameKey: String, score: Int) {
    @Suppress("UNUSED_VARIABLE") val v = HighScores.version.value
    val top = remember(gameKey, v) { HighScores.top(gameKey).take(3) }
    val today = remember { HighScores.today() }
    val mine = remember(top, score) { if (score <= 0) -1 else top.indexOfLast { it.score == score && it.name == today } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.5.dp).background(Color(0x33FFFFFF)))
        GrFit(stringResource(R.string.high_scores), 12.5f, Color.White.copy(alpha = 0.80f), Modifier.padding(horizontal = 10.dp).weight(3f, fill = false), weight = FontWeight.Bold, align = TextAlign.Center)
        Box(Modifier.weight(1f).height(1.5.dp).background(Color(0x33FFFFFF)))
    }
    Row(Modifier.fillMaxWidth().padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 0 until 3) {
            val e = top.getOrNull(i)
            val metal = Color(MEDAL[i])
            val shape = RoundedCornerShape(14.dp)
            Column(Modifier.weight(1f).height(62.dp)
                .graphicsLayer { val k = grElastic((clock.floatValue - 0.55f - i * 0.12f) / 0.5f); scaleX = k; scaleY = k; alpha = (k * 2f).coerceIn(0f, 1f)
                    if (i == mine) { val p = 1f + 0.035f * sin(clock.floatValue * 5f); scaleX *= p; scaleY *= p } }
                .clip(shape).background(if (e == null) Color(0x14FFFFFF) else Color(0xFFFFF7E6))
                .border(if (i == mine) 2.5.dp else 1.5.dp, if (i == mine) look.accent else if (e == null) Color(0x33FFFFFF) else GR_INK, shape),
                horizontalAlignment = Alignment.CenterHorizontally) {
                // bandeau du rang, à la couleur de la médaille
                Box(Modifier.fillMaxWidth().height(19.dp).background(if (e == null) Color(0x1FFFFFFF) else metal), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = if (e == null) Color.White.copy(alpha = 0.5f) else GR_INK, fontWeight = FontWeight.Black, fontSize = 13.sp, lineHeight = 14.sp, style = TextStyle(fontFamily = GR_FONT))
                }
                if (e != null) {
                    GrFit("${e.score}", 19f, GR_INK, Modifier.padding(horizontal = 4.dp), align = TextAlign.Center)
                    // (anciennes entrées : un nom saisi à la main au lieu d'une date — on n'affiche que le score)
                    if (DATE_RX.matches(e.name)) GrFit(e.name, 10.5f, GR_INK.copy(alpha = 0.62f), Modifier.padding(horizontal = 4.dp), weight = FontWeight.Bold, align = TextAlign.Center)
                } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Box(Modifier.size(width = 16.dp, height = 3.dp).clip(CircleShape).background(Color(0x4DFFFFFF))) }
            }
        }
    }
}

/** Gros bouton du bas : [icon] 0 = rejouer (flèche qui tourne), 1 = retour (chevron). */
@Composable
private fun GrButton(label: String, top: Color, bottom: Color, lip: Color, height: Dp, sp: Float, icon: Int, clock: MutableFloatState, pulse: Boolean, onClick: () -> Unit) {
    var down by remember { mutableStateOf(0L) }
    val brush = remember(top, bottom) { Brush.verticalGradient(listOf(top, bottom)) }
    val path = remember { Path() }
    Row(Modifier.fillMaxWidth().height(height).partyKeep()
        .graphicsLayer { val k = (if (down != 0L) 0.95f else 1f) * (if (pulse) 1f + 0.022f * sin(clock.floatValue * 4.2f) else 1f); scaleX = k; scaleY = k }
        .drawBehind {
            val dp = density; val r = CornerRadius(size.height / 2f, size.height / 2f); val l = if (pulse) 5f * dp else 0f
            if (pulse) { drawRoundRect(Color(0x66000000), Offset(0f, 4f * dp), Size(size.width, size.height), r); drawRoundRect(lip, Offset(0f, l), Size(size.width, size.height - l), r) }
            drawRoundRect(brush, Offset.Zero, Size(size.width, size.height - l), r)
            if (pulse) drawRoundRect(Color(0x4DFFFFFF), Offset(8f * dp, 4f * dp), Size(size.width - 16f * dp, (size.height - l) * 0.36f), CornerRadius(size.height / 3f, size.height / 3f))
            else drawRoundRect(Color(0x99FFFFFF), Offset(0.75f * dp, 0.75f * dp), Size(size.width - 1.5f * dp, size.height - 1.5f * dp), r, style = Stroke(1.5f * dp))
        }
        .clickableNoRipple { down = System.nanoTime(); onClick() }.padding(start = 18.dp, end = 18.dp, bottom = if (pulse) 5.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Canvas(Modifier.size((sp * 1.15f).dp)) {
            val r = size.minDimension / 2f; val c = Offset(r, r); val wd = r * 0.30f
            if (icon == 0) {
                withTransform({ rotate(if (pulse) sin(clock.floatValue * 2.1f) * 14f else 0f, c) }) {
                    drawArc(Color.White, -50f, 290f, false, Offset(r * 0.24f, r * 0.24f), Size(r * 1.52f, r * 1.52f), style = Stroke(wd, cap = StrokeCap.Round))
                    path.rewind(); path.moveTo(r * 1.30f, r * 0.06f); path.lineTo(r * 1.86f, r * 0.50f); path.lineTo(r * 1.16f, r * 0.74f); path.close()
                    drawPath(path, Color.White); drawPath(path, Color.White, style = Stroke(wd * 0.5f, join = StrokeJoin.Round))
                }
            } else {
                drawLine(Color.White, Offset(r * 1.30f, r * 0.42f), Offset(r * 0.66f, r), wd, StrokeCap.Round)
                drawLine(Color.White, Offset(r * 0.66f, r), Offset(r * 1.30f, r * 1.58f), wd, StrokeCap.Round)
            }
        }
        Spacer(Modifier.width(9.dp))
        GrFit(label, sp, Color.White, Modifier.weight(1f, fill = false))
    }
    LaunchedEffect(down) { if (down != 0L) { delay(130); down = 0L } }
}
