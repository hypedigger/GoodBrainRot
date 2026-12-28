package com.goodbrainrot.app.ui.cubes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.EndIcon
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.ball.finger
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyStage
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.shopGoals
import com.goodbrainrot.app.ui.turnIcon
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// « Cubidou » — ce qui se pose sur l'image. Les matières de la boîte sont les vrais cubes du jeu, photographiés par le
// moteur 3D ; les plans se dessinent en perspective, cube par cube.
// ===========================================================================

private val CARD = listOf(Color(0xFFE3F6C9), Color(0xFFFFEDB8), Color(0xFFDDEBFF), Color(0xFFFFDDE8))

/** Voile sur tout l'écran, même derrière les barres du système. */
private fun Modifier.veil(c: Color) = drawBehind { drawRect(c, Offset(-size.width, -size.height), size * 3f) }

/** Bouton qui s'enfonce sous le doigt. */
@Composable
private fun Press(label: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    val context = LocalContext.current; val touch = remember { MutableInteractionSource() }; val pressed by touch.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.90f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "press")
    Box(modifier.graphicsLayer { scaleX = s; scaleY = s }.semantics { contentDescription = label }.clickable(touch, null, enabled = enabled, role = Role.Button) { Haptics.tap(context); onClick() }, contentAlignment = Alignment.Center) { content() }
}

// ------------------------------------------------------------------ choix de l'île
@Composable
internal fun CubeMenu(photos: Map<Int, ImageBitmap>, plans: List<CubePlan>, onPlay: (Int) -> Unit, onPlans: () -> Unit, onRestart: (Int) -> Unit) {
    var ask by remember { mutableIntStateOf(-1) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) >= 560.dp; val title = stringResource(R.string.activity_cubes)
        if (land) PaperTitle(title, Modifier.align(Alignment.TopStart).padding(start = 62.dp, top = 2.dp).width(maxWidth * 0.40f).height(if (big) 104.dp else 58.dp))
        else PaperTitle(title, Modifier.align(Alignment.TopCenter).padding(horizontal = 62.dp).padding(top = 6.dp).fillMaxWidth().height(if (big) 116.dp else 76.dp))
        val gap = 12.dp; val cardH = (maxHeight * 0.205f).coerceIn(118.dp, 250.dp)
        val card: @Composable (Int, Modifier) -> Unit = { i, m -> if (i < 3) WorldCard(i, photos[i], big, m, { onPlay(i) }) { ask = i } else PlansCard(plans, big, m, onPlans) }
        if (land) Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp, vertical = 10.dp).widthIn(max = 1000.dp).fillMaxWidth().height((maxHeight * 0.46f).coerceIn(140.dp, 250.dp)), horizontalArrangement = Arrangement.spacedBy(gap)) { for (i in 0..3) card(i, Modifier.weight(1f).fillMaxHeight()) }
        else Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp, vertical = 14.dp).widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) { for (r in 0..1) Row(Modifier.fillMaxWidth().height(cardH), horizontalArrangement = Arrangement.spacedBy(gap)) { for (c in 0..1) card(r * 2 + c, Modifier.weight(1f).fillMaxHeight()) } }
        if (ask >= 0) Confirm(photos[ask], onNo = { ask = -1 }) { val i = ask; ask = -1; onRestart(i) }
    }
}

@Composable
private fun popIn(i: Int): Float { val pop = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(100L + 80L * i); pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }; return pop.value }

@Composable
private fun WorldCard(i: Int, photo: ImageBitmap?, big: Boolean, modifier: Modifier, onClick: () -> Unit, onRestart: () -> Unit) {
    val name = stringResource(LAND_NAMES[i]); val pop = popIn(i)
    Box(modifier.graphicsLayer { scaleX = 0.6f + 0.4f * pop; scaleY = scaleX; alpha = pop.coerceIn(0f, 1f) }) {
        Press(name, { CubeSound.ui(); onClick() }, Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().quizPaper(51 + i * 5, 24.dp, color = CARD[i], lift = 6.dp).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Brush.verticalGradient(listOf(Color(0xFF8CCBF7), Color(0xFFD9F1FD))))) { if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                QuizText(name, maxSp = if (big) 26f else 17f, minSp = 9f, modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
            }
        }
        // recommencer cette île (seulement si l'enfant y a construit)
        if (remember(photo) { CubeStore.code(i) != null }) Press(stringResource(R.string.cube_restart), { CubeSound.ui(); onRestart() }, Modifier.align(Alignment.TopEnd).padding(3.dp).size(if (big) 54.dp else 46.dp)) { Canvas(Modifier.size(if (big) 40.dp else 32.dp).menuGlass(20.dp).padding(6.dp)) { againIcon(QuizInk) } }
    }
}
private fun DrawScope.againIcon(c: Color) { val r = size.minDimension * 0.36f; val w = size.minDimension * 0.14f; drawArc(c, -50f, 285f, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round)); val a = Math.toRadians(-50.0); val p = Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat()); val s = size.minDimension * 0.20f; drawPath(Path().apply { moveTo(p.x - s * 1.05f, p.y - s * 0.75f); lineTo(p.x + s * 0.75f, p.y - s * 0.95f); lineTo(p.x + s * 0.45f, p.y + s * 0.85f); close() }, c); }

@Composable
private fun PlansCard(plans: List<CubePlan>, big: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = stringResource(R.string.cube_plans); val pop = popIn(3); val done = remember { CubeStore.plans }; val face = remember { plans.firstOrNull { it.id !in done && it.kind == PlanKind.BUILD } ?: plans.last { it.kind == PlanKind.BUILD } }
    Press(name, onClick, modifier.graphicsLayer { scaleX = 0.6f + 0.4f * pop; scaleY = scaleX; alpha = pop.coerceIn(0f, 1f) }) {
        Column(Modifier.fillMaxSize().quizPaper(71, 24.dp, color = CARD[3], lift = 6.dp).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(17.dp)).background(Color(0xFF4F8FE0))) { blueprint(); isoCubes(face, 0.74f) }
                // combien de plans déjà faits : sur l'image, pour laisser au titre toute sa place
                if (done.isNotEmpty()) Row(Modifier.align(Alignment.TopEnd).padding(5.dp).background(Color(0xE6FFFDF6), RoundedCornerShape(12.dp)).padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) { Canvas(Modifier.size(if (big) 20.dp else 14.dp)) { quizStar(center, size.minDimension * 0.46f, true) }; QuizText(" ${plans.count { it.id in done }}/${plans.size}", maxSp = if (big) 19f else 13f) }
            }
            QuizText(name, maxSp = if (big) 26f else 17f, minSp = 9f, modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
        }
    }
}

@Composable
private fun Confirm(photo: ImageBitmap?, onNo: () -> Unit, onYes: () -> Unit) {
    Box(Modifier.fillMaxSize().veil(Color(0x66203050)).clickable(remember { MutableInteractionSource() }, null) { onNo() }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(20.dp).widthIn(max = 380.dp).quizPaper(83, 26.dp, lift = 9.dp).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (photo != null) Image(photo, null, Modifier.height(88.dp).width(118.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
            QuizText(stringResource(R.string.cube_restart_ask), maxSp = 20f, maxLines = 3)
            Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EndButton(stringResource(R.string.cube_keep), primary = true, appearAt = 0L, modifier = Modifier.weight(0.47f).fillMaxHeight(), sign = EndIcon.BACK, onClick = onNo)
                EndButton(stringResource(R.string.cube_restart), primary = false, appearAt = 60L, modifier = Modifier.weight(0.53f).fillMaxHeight(), sign = EndIcon.REPLAY, onClick = onYes)
            }
        }
    }
}

// ------------------------------------------------------------------ dessins en perspective
/** Papier de plan : bleu, quadrillé. */
private fun DrawScope.blueprint() { val s = size.minDimension / 7f; var x = s / 2f; while (x < size.width) { drawLine(Color.White.copy(alpha = 0.13f), Offset(x, 0f), Offset(x, size.height), 1.2f); x += s }; var y = s / 2f; while (y < size.height) { drawLine(Color.White.copy(alpha = 0.13f), Offset(0f, y), Offset(size.width, y), 1.2f); y += s } }
private fun tone(k: Cube) = Color(0xFF000000.toInt() or (if (k.plain) k.tint else when (k) { Cube.STONE -> 0xC4CBDA; Cube.WOOD -> 0xDDA05E; Cube.ROOF -> 0xF0593F; Cube.SAND -> 0xFFDF9A; Cube.DOOR -> 0xC9793C; else -> 0xFFFFFF }))

/** Le modèle, vu de trois quarts ; [k] : part de la place occupée. [lit] : ce qui est déjà fait (le reste est pâle), ou null. */
internal fun DrawScope.isoCubes(p: CubePlan, k: Float, lit: Set<Int>? = null) {
    val cells = p.all.keys.sortedWith(compareBy({ CubeWorld.y(it) }, { CubeWorld.x(it) + CubeWorld.z(it) })); val ax = 0.866f; val ay = 0.40f
    // (à l'écran : x va vers la droite et le bas, z vers la gauche et le bas)
    fun px(x: Float, z: Float) = (x - z) * ax
    fun py(x: Float, y: Float, z: Float) = (x + z) * ay - y * 0.94f
    var x0 = 1e9f; var x1 = -1e9f; var y0 = 1e9f; var y1 = -1e9f
    for (i in cells) { val x = CubeWorld.x(i).toFloat(); val y = CubeWorld.y(i).toFloat(); val z = CubeWorld.z(i).toFloat(); x0 = min(x0, px(x, z + 1)); x1 = max(x1, px(x + 1, z)); y0 = min(y0, py(x, y + 1, z)); y1 = max(y1, py(x + 1, y, z + 1)) }
    val s = min(size.width * k / (x1 - x0), size.height * k / (y1 - y0)); val ox = center.x - (x0 + x1) / 2f * s; val oy = center.y - (y0 + y1) / 2f * s
    fun pt(x: Float, y: Float, z: Float) = Offset(ox + px(x, z) * s, oy + py(x, y, z) * s)
    val ink = Color(0xFF3D3550); val line = Stroke(max(1.5f, s * 0.055f), join = StrokeJoin.Round)
    for (i in cells) {
        val x = CubeWorld.x(i).toFloat(); val y = CubeWorld.y(i).toFloat(); val z = CubeWorld.z(i).toFloat(); val on = lit == null || i in lit; val c = tone(p.all[i]!!).let { if (on) it else lerp(it, Color.White, 0.55f) }
        fun face(a: Offset, b: Offset, d: Offset, e: Offset, col: Color) { val f = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(d.x, d.y); lineTo(e.x, e.y); close() }; drawPath(f, col); drawPath(f, ink.copy(alpha = if (on) 0.75f else 0.35f), style = line) }
        face(pt(x, y + 1, z), pt(x + 1, y + 1, z), pt(x + 1, y + 1, z + 1), pt(x, y + 1, z + 1), lerp(c, Color.White, 0.30f)); face(pt(x, y + 1, z + 1), pt(x + 1, y + 1, z + 1), pt(x + 1, y, z + 1), pt(x, y, z + 1), c); face(pt(x + 1, y + 1, z), pt(x + 1, y + 1, z + 1), pt(x + 1, y, z + 1), pt(x + 1, y, z), lerp(c, ink, 0.22f))
        val a = pt(x + 0.18f, y + 1, z + 0.30f); val b = pt(x + 0.18f, y + 1, z + 0.62f); drawLine(Color.White.copy(alpha = 0.8f), a, b, s * 0.07f, StrokeCap.Round)
    }
}

/** La liste des plans : une feuille bleue par modèle, une étoile sur ceux qu'on a faits. */
@Composable
internal fun CubePlanList(plans: List<CubePlan>, onPick: (CubePlan) -> Unit) {
    val done = remember { CubeStore.plans }
    BoxWithConstraints(Modifier.fillMaxSize().veil(Color(0x3D2C5E96))) {
        val land = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) >= 560.dp; val side = if (big) 190.dp else 116.dp
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            PaperTitle(stringResource(R.string.cube_plans), Modifier.padding(start = 62.dp, end = 62.dp, top = 4.dp).fillMaxWidth().height(if (big) 100.dp else if (land) 54.dp else 72.dp))
            LazyVerticalGrid(GridCells.Adaptive(side), Modifier.widthIn(max = 980.dp).fillMaxWidth().weight(1f), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(plans, key = { it.id }) { p ->
                    val name = stringResource(p.title)
                    Press(name, { onPick(p) }, Modifier.fillMaxWidth().height(side * 1.16f)) {
                        Column(Modifier.fillMaxSize().quizPaper(plans.indexOf(p) * 3 + 5, 22.dp, lift = 5.dp).padding(7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Color(0xFF4F8FE0))) { blueprint(); isoCubes(p, 0.72f) }
                                if (p.kind == PlanKind.COUNT) QuizText("?", maxSp = if (big) 40f else 26f, color = Color(0xFFFFE07A), modifier = Modifier.align(Alignment.TopStart).padding(start = 9.dp, top = 2.dp))
                                if (p.id in done) Canvas(Modifier.align(Alignment.TopEnd).padding(4.dp).size(if (big) 44.dp else 30.dp)) { quizStar(center, size.minDimension * 0.46f, true) }
                            }
                            QuizText(name, maxSp = if (big) 22f else 15f, minSp = 9f, maxLines = 2, modifier = Modifier.fillMaxWidth().height(if (big) 34.dp else 24.dp))
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ construire
/** Rond de verre ou de couleur, avec un dessin dedans. */
@Composable
private fun RoundKey(label: String, side: Dp, onClick: () -> Unit, enabled: Boolean = true, top: Color = Color(0xFFFFFFFF), low: Color = Color(0xFFE6ECF8), draw: DrawScope.() -> Unit) {
    Press(label, onClick, Modifier.size(side), enabled) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = if (enabled) 1f else 0.42f }.shadow(if (enabled) 5.dp else 0.dp, CircleShape, clip = false).background(Brush.verticalGradient(listOf(top, low)), CircleShape)) {
            drawCircle(Color.White.copy(alpha = 0.85f), size.minDimension / 2f - 1.2.dp.toPx(), style = Stroke(2.4.dp.toPx())); draw()
        }
    }
}
private fun DrawScope.sun() { val r = size.minDimension * 0.17f; for (i in 0..7) { val a = i * 0.785f; drawLine(Color(0xFFF59A1B), Offset(center.x + cos(a) * r * 1.5f, center.y + sin(a) * r * 1.5f), Offset(center.x + cos(a) * r * 2.05f, center.y + sin(a) * r * 2.05f), r * 0.42f, StrokeCap.Round) }; drawCircle(Color(0xFFFFC52E), r * 1.08f); drawCircle(Color(0xFFF59A1B), r * 1.08f, style = Stroke(r * 0.18f)) }
private fun DrawScope.moon() { val r = size.minDimension * 0.27f; val a = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }; val b = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center + Offset(r * 0.55f, -r * 0.35f), r * 0.86f)) }; val m = Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, a, b); drawPath(m, Color(0xFFFFE28A)); drawCircle(Color.White, r * 0.12f, center + Offset(r * 0.55f, -r * 0.45f)); drawCircle(Color.White, r * 0.08f, center + Offset(r * 0.95f, r * 0.15f)) }
/** Un cube qu'on enlève : le cube, et un grand moins. */
private fun DrawScope.minusCube(on: Boolean) {
    val s = size.minDimension; val c = center + Offset(-s * 0.05f, s * 0.02f); val r = s * 0.24f; val ink = Color(0xFF8E1F33); fun p(a: Float, b: Float) = Offset(c.x + a * r, c.y + b * r)
    fun f(col: Color, q: List<Offset>) { val h = Path().apply { moveTo(q[0].x, q[0].y); for (i in 1 until q.size) lineTo(q[i].x, q[i].y); close() }; drawPath(h, col); drawPath(h, ink, style = Stroke(s * 0.028f, join = StrokeJoin.Round)) }
    f(Color(0xFFFFE9A8), listOf(p(0f, -1.05f), p(0.95f, -0.58f), p(0f, -0.10f), p(-0.95f, -0.58f))); f(Color(0xFFFFCB2B), listOf(p(-0.95f, -0.58f), p(0f, -0.10f), p(0f, 1f), p(-0.95f, 0.5f))); f(Color(0xFFEFA91C), listOf(p(0.95f, -0.58f), p(0f, -0.10f), p(0f, 1f), p(0.95f, 0.5f)))
    val m = center + Offset(s * 0.17f, s * 0.19f); drawCircle(Color.White, s * 0.155f, m); drawCircle(if (on) Color(0xFFE22B45) else Color(0xFFF2434F), s * 0.130f, m); drawLine(Color.White, m - Offset(s * 0.065f, 0f), m + Offset(s * 0.065f, 0f), s * 0.045f, StrokeCap.Round)
}
private fun DrawScope.waterIcon() {
    val w = size.minDimension; val o = Offset((size.width - w) / 2f, (size.height - w) / 2f); val d = Path().apply { moveTo(o.x + w * 0.5f, o.y + w * 0.09f); cubicTo(o.x + w * 0.62f, o.y + w * 0.32f, o.x + w * 0.80f, o.y + w * 0.44f, o.x + w * 0.80f, o.y + w * 0.62f); cubicTo(o.x + w * 0.80f, o.y + w * 0.80f, o.x + w * 0.66f, o.y + w * 0.92f, o.x + w * 0.5f, o.y + w * 0.92f); cubicTo(o.x + w * 0.34f, o.y + w * 0.92f, o.x + w * 0.20f, o.y + w * 0.80f, o.x + w * 0.20f, o.y + w * 0.62f); cubicTo(o.x + w * 0.20f, o.y + w * 0.44f, o.x + w * 0.38f, o.y + w * 0.32f, o.x + w * 0.5f, o.y + w * 0.09f); close() }
    drawPath(d, Brush.verticalGradient(listOf(Color(0xFF8FE3FF), Color(0xFF2E9BEF)), o.y, o.y + w)); drawPath(d, Color(0xFF1E6FC0), style = Stroke(w * 0.03f)); drawArc(Color.White.copy(alpha = 0.9f), 120f, 70f, false, Offset(o.x + w * 0.30f, o.y + w * 0.42f), Size(w * 0.40f, w * 0.40f), style = Stroke(w * 0.06f, cap = StrokeCap.Round))
}

/** Une case de la boîte de matières. */
@Composable
private fun ToolKey(k: Cube, on: Boolean, side: Dp, icons: Map<Int, ImageBitmap>, onPick: () -> Unit) {
    val s by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 420f), label = "tool")
    Press(stringResource(cubeName(k)), onPick, Modifier.size(side)) {
        Canvas(Modifier.fillMaxSize().padding(1.5.dp)) { if (s > 0.01f) { val c = CornerRadius(size.minDimension * 0.28f); drawRoundRect(Color.White, cornerRadius = c, alpha = s.coerceIn(0f, 1f)); drawRoundRect(Color(0xFFFFA62B), cornerRadius = c, alpha = s.coerceIn(0f, 1f), style = Stroke(size.minDimension * 0.075f)) } }
        val m = Modifier.size(side).padding(side * 0.07f).graphicsLayer { val q = 0.94f + 0.10f * s; scaleX = q; scaleY = q; translationY = -s * size.height * 0.03f }
        if (k == Cube.WATER) Canvas(m.padding(side * 0.08f)) { waterIcon() } else icons[k.code]?.let { Image(it, null, m) }
    }
}

/** La boîte : [cols] cases de large. */
@Composable
private fun ToolBox(tools: List<Cube>, hud: CubeHud, side: Dp, cols: Int, icons: Map<Int, ImageBitmap>, modifier: Modifier, onPick: (Cube) -> Unit) {
    Column(modifier.menuGlass(24.dp).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) { for (row in tools.chunked(cols)) Row { for (k in row) ToolKey(k, !hud.taking && hud.tool == k, side, icons) { onPick(k) } } }
}

@Composable
internal fun CubePlayLayer(hud: CubeHud, stage: CubeStage, kit: List<Cube>, icons: Map<Int, ImageBitmap>, onPick: (Cube) -> Unit, onTake: (Boolean) -> Unit, onWalk: (Boolean) -> Unit, onNight: (Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val few = kit.size <= 7; val u = (minOf(maxWidth, maxHeight) / 384.dp).coerceIn(0.84f, 1.55f); val key = 54.dp * u; val bigKey = 78.dp * u
        // la boîte : en bas quand l'écran est debout, à droite quand il est couché
        val cols = if (land) (if (few) 1 else if (kit.size <= 14) 2 else 3) else if (few) 6 else 7; val rows = (kit.size + cols - 1) / cols
        val side = if (land) minOf((maxHeight - 28.dp) / rows, if (few) 74.dp * u else 60.dp * u) else minOf((maxWidth - 28.dp) / cols, if (few) 74.dp * u else 62.dp * u)
        val boxW = side * cols + 12.dp; val boxH = side * rows + 12.dp; val away by animateFloatAsState(if (hud.walking) 1f else 0f, tween(280), label = "box")
        val padB = if (land || hud.walking) 0f else (boxH + 14.dp) / maxHeight; val padR = if (!land || hud.walking) 0f else (boxW + 12.dp) / maxWidth
        LaunchedEffect(padB, padR) { stage.post { stage.padBottom = padB * 0.86f; stage.padRight = padR * 0.8f } }
        if (away < 0.99f) ToolBox(kit, hud, side, cols, icons, Modifier.align(if (land) Alignment.CenterEnd else Alignment.BottomCenter).padding(8.dp).graphicsLayer { if (land) translationX = away * size.width * 1.2f else translationY = away * size.height * 1.2f; alpha = 1f - away }, onPick)
        // enlever, à gauche ; se promener, à droite : chacun son pouce
        val lift = if (land) 10.dp else boxH + 18.dp; val inset = if (land) boxW + 20.dp else 12.dp
        if (!hud.walking) {
            val on = hud.taking; val glow by animateFloatAsState(if (on) 1.10f else 1f, spring(dampingRatio = 0.4f, stiffness = 400f), label = "take")
            Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = lift).graphicsLayer { scaleX = glow; scaleY = glow }) { RoundKey(stringResource(R.string.cube_take), bigKey, { onTake(!on) }, top = if (on) Color(0xFFFF8A94) else Color(0xFFFFFFFF), low = if (on) Color(0xFFE22B45) else Color(0xFFFFD3D8)) { minusCube(on) } }
            Box(Modifier.align(Alignment.BottomEnd).padding(end = inset, bottom = lift)) { WalkKey(bigKey, icons[CubeRenderer.HERO], stringResource(R.string.cube_walk)) { onWalk(true) } }
        } else Box(Modifier.align(Alignment.BottomEnd).padding(12.dp)) { val cube = icons[Cube.RED.code] ?: icons.values.firstOrNull(); WalkKey(bigKey, cube, stringResource(R.string.cube_build)) { onWalk(false) } }
        Row(Modifier.align(Alignment.TopEnd).padding(end = if (land && !hud.walking) inset else 10.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (!hud.walking) Turns(hud, stage, key)
            RoundKey(stringResource(if (hud.night) R.string.cube_day else R.string.cube_night), key, { onNight(!hud.night) }, top = if (hud.night) Color(0xFFFFFFFF) else Color(0xFF5B66C9), low = if (hud.night) Color(0xFFD8ECFF) else Color(0xFF2E3584)) { if (hud.night) sun() else moon() }
        }
        if (hud.hand && !hud.walking) Tapping(Modifier.fillMaxSize().padding(bottom = if (land) 0.dp else boxH, end = if (land) boxW else 0.dp))
    }
}
/** Au-dessus de la porte qu'on vient de poser ou de toucher : un bouton qui la tourne d'un quart de tour. Dans tout l'écran, comme la 3D. */
@Composable
internal fun DoorKnob(stage: CubeStage) {
    var at by remember { mutableStateOf<CubeStage.Knob?>(null) }; var on by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { val k = stage.turning; if (k != null && (at == null || k.x != at!!.x || k.y != at!!.y)) at = k; on = k != null } }
    val show by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 420f), label = "knob")
    if (!on && show < 0.02f) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val u = (minOf(maxWidth, maxHeight) / 384.dp).coerceIn(0.84f, 1.55f); val side = 58.dp * u
        Box(Modifier.offset {
            val k = at; val s = side.roundToPx(); val x = (k?.x ?: 0f) - s / 2f; val y = (k?.y ?: 0f) - s * 1.12f
            androidx.compose.ui.unit.IntOffset(x.coerceIn(8f, maxOf(8f, constraints.maxWidth * (1f - stage.padRight) - s - 8f)).toInt(), y.coerceIn(s * 1.1f, maxOf(s * 1.1f, constraints.maxHeight * (1f - stage.padBottom) - s)).toInt())
        }.graphicsLayer { scaleX = show; scaleY = show; alpha = show.coerceIn(0f, 1f) }) {
            RoundKey(stringResource(R.string.cube_turn_door), side, { stage.post { stage.turnDoor() } }, on, top = Color(0xFFFFE58A), low = Color(0xFFFFB62E)) { doorTurn() }
        }
    }
}
/** Une porte, et la flèche qui en fait le tour. */
private fun DrawScope.doorTurn() {
    val s = size.minDimension; val ink = Color(0xFF7A3E12); val w = s * 0.20f; val h = s * 0.32f; val o = Offset(center.x - w / 2f, center.y - h * 0.62f); val r = CornerRadius(w * 0.45f, w * 0.45f)
    drawRoundRect(Color(0xFFC9793C), o, Size(w, h), r); drawRoundRect(ink, o, Size(w, h), r, style = Stroke(s * 0.032f)); drawCircle(Color(0xFFFFE28A), s * 0.022f, o + Offset(w * 0.74f, h * 0.58f))
    val rx = s * 0.33f; val ry = s * 0.17f; val c = Offset(center.x, center.y + s * 0.10f); drawArc(ink, 325f, 250f, false, Offset(c.x - rx, c.y - ry), Size(2 * rx, 2 * ry), style = Stroke(s * 0.058f, cap = StrokeCap.Round))
    val a = Math.toRadians(215.0); val p = Offset(c.x + rx * cos(a).toFloat(), c.y + ry * sin(a).toFloat()); val t = Path().apply { moveTo(p.x + s * 0.095f, p.y - s * 0.075f); lineTo(p.x - s * 0.055f, p.y - s * 0.055f); lineTo(p.x + s * 0.035f, p.y + s * 0.085f); close() }; drawPath(t, ink); drawPath(t, ink, style = Stroke(s * 0.02f, join = StrokeJoin.Round))
}
@Composable
private fun Turns(hud: CubeHud, stage: CubeStage, key: Dp) {
    RoundKey(stringResource(R.string.draw_undo), key, { stage.post { stage.undo() } }, hud.canUndo) { inside(0.52f) { turnIcon(true, QuizInk) } }
    RoundKey(stringResource(R.string.draw_redo), key, { stage.post { stage.redo() } }, hud.canRedo) { inside(0.52f) { turnIcon(false, QuizInk) } }
}
private inline fun DrawScope.inside(k: Float, crossinline body: DrawScope.() -> Unit) { val p = size.minDimension * (1f - k) / 2f; drawContext.transform.inset(p, p, p, p); body(); drawContext.transform.inset(-p, -p, -p, -p) }

@Composable
private fun WalkKey(side: Dp, icon: ImageBitmap?, label: String, onClick: () -> Unit) {
    Press(label, onClick, Modifier.size(side)) { Box(Modifier.fillMaxSize().shadow(6.dp, CircleShape, clip = false).background(Brush.verticalGradient(listOf(Color(0xFF9BE86B), Color(0xFF3DB45A))), CircleShape), contentAlignment = Alignment.Center) { Canvas(Modifier.fillMaxSize()) { drawCircle(Color.White.copy(alpha = 0.9f), size.minDimension / 2f - 1.5.dp.toPx(), style = Stroke(3.dp.toPx())) }; if (icon != null) Image(icon, null, Modifier.fillMaxSize(0.80f)) } }
}

/** Une main tape au milieu de l'île, la toute première fois. */
@Composable
private fun Tapping(modifier: Modifier) {
    val t = remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - t0) / 1e9f } }
    Canvas(modifier) {
        val k = (t.floatValue % 1.5f) / 1.5f; val u = size.minDimension; val down = if (k < 0.35f) k / 0.35f else if (k < 0.5f) 1f else 1f - (k - 0.5f) / 0.5f; val p = Offset(center.x, center.y + u * 0.05f); val a = min(1f, t.floatValue * 1.5f)
        if (k > 0.33f) { val r = (k - 0.33f) / 0.67f; drawCircle(Color.White.copy(alpha = 0.8f * (1f - r) * a), u * (0.04f + 0.13f * r), p, style = Stroke(u * 0.014f)) }
        finger(p + Offset(u * 0.03f * (1f - down), u * 0.10f * (1f - down)), u * 0.16f, a)
    }
}

// ------------------------------------------------------------------ refaire un plan
@Composable
internal fun CubePlanLayer(hud: CubeHud, stage: CubeStage, p: CubePlan, icons: Map<Int, ImageBitmap>, onPick: (Cube) -> Unit, onTake: (Boolean) -> Unit, onAnswer: (Int, Int) -> Unit) {
    val context = LocalContext.current; val count = p.kind == PlanKind.COUNT
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val u = (minOf(maxWidth, maxHeight) / 384.dp).coerceIn(0.84f, 1.6f); val key = 54.dp * u; val side = 74.dp * u; val say = stringResource(if (count) R.string.maths_how_many else p.title)
        val padB = if (land) 0f else (side + 30.dp) / maxHeight; val padR = if (land) (side + 24.dp) / maxWidth else 0f; LaunchedEffect(padB, padR) { stage.post { stage.padBottom = padB; stage.padRight = padR } }
        // le modèle à refaire, toujours sous les yeux
        val cardW = (if (land) maxWidth * 0.25f else maxWidth * 0.42f).coerceIn(120.dp, 270.dp)
        Column(Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 58.dp).width(cardW), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Press(say, { Tts.speak(say) }, Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().quizPaper(37, 20.dp, lift = 5.dp).padding(7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!count) Canvas(Modifier.fillMaxWidth().height(cardW * 0.70f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF4F8FE0))) { blueprint(); isoCubes(p, 0.78f) }
                    QuizText(say, maxSp = 18f * u, minSp = 9f, maxLines = 2, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
                    if (!count) Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) { val per = if (p.size > 10) 0.5f else 1f; for (i in 0 until p.size) Canvas(Modifier.size(((cardW - 30.dp) / p.size).coerceAtMost(13.dp * u))) { val on = i < hud.filled; drawCircle(if (on) Color(0xFF35B56A) else Color(0xFFDCD5E6), size.minDimension * 0.42f * max(per, 0.9f)) } }
                }
            }
        }
        if (hud.number > 0) Number(hud, Modifier.align(if (land) Alignment.TopCenter else Alignment.TopEnd).padding(end = 16.dp, top = if (land) 6.dp else 64.dp), 92.dp * u)
        if (!hud.won) {
            if (count) {
                val box: @Composable () -> Unit = { for ((i, n) in p.answers.withIndex()) Press("$n", { onAnswer(i, n) }, Modifier.size(side * 1.06f), !hud.counting) { Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (hud.counting && hud.wrong != i) 0.5f else 1f }.quizPaper(i * 7 + 12, 22.dp, color = if (hud.wrong == i) Color(0xFFFFE3B8) else Color(0xFFFFFDF6), lift = 6.dp), contentAlignment = Alignment.Center) { QuizText("$n", maxSp = 40f * u) } } }
                if (land) Column(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { box() } else Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) { box() }
            } else {
                ToolBox(p.tools, hud, side, if (land) 1 else p.tools.size, icons, Modifier.align(if (land) Alignment.CenterEnd else Alignment.BottomCenter).padding(10.dp), onPick)
                Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 14.dp)) { RoundKey(stringResource(R.string.cube_take), 66.dp * u, { onTake(!hud.taking) }, top = if (hud.taking) Color(0xFFFF8A94) else Color.White, low = if (hud.taking) Color(0xFFE22B45) else Color(0xFFFFD3D8)) { minusCube(hud.taking) } }
                Row(Modifier.align(Alignment.TopEnd).padding(end = 10.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) { Turns(hud, stage, key) }
                if (hud.hand) Tapping(Modifier.fillMaxSize().padding(bottom = if (land) 0.dp else side, end = if (land) side else 0.dp))
            }
        }
    }
    LaunchedEffect(p) { if (count) { delay(700); Tts.speak(context.getString(R.string.maths_how_many)) } }
}

@Composable
private fun Number(hud: CubeHud, modifier: Modifier, side: Dp) {
    val pop = remember { Animatable(1f) }; LaunchedEffect(hud.tick) { pop.snapTo(0.55f); pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 480f)) }
    Box(modifier.size(side).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.shadow(6.dp, CircleShape, clip = false).background(Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFB02E))), CircleShape), contentAlignment = Alignment.Center) { QuizText("${hud.number}", maxSp = side.value * 0.52f) }
}

// ------------------------------------------------------------------ la fin d'un plan
@Composable
internal fun CubeEnd(p: CubePlan, earned: Int, onPlans: () -> Unit, onNext: () -> Unit, onOpenReward: (String) -> Unit) {
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - earned, now) } }; val party = remember(p) { RewardParty(earned, goal, emptyList(), Party.MEDIUM) }; RunRewardParty(party, 700L)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(56.dp, 104.dp); val title = stringResource(R.string.cube_done)
        val rise = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(150); rise.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 200f)) }
        val card: @Composable (Modifier) -> Unit = { m ->
            Column(m.graphicsLayer { translationY = (1f - rise.value) * size.height * 0.6f; alpha = rise.value.coerceIn(0f, 1f) }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RewardStrip(party, modifier = Modifier.fillMaxWidth(), height = (unit * 0.82f).coerceIn(50.dp, 80.dp), onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album()) })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    EndButton(stringResource(R.string.cube_plans), primary = false, appearAt = 700L, modifier = Modifier.weight(0.48f).height(unit * 0.84f), onClick = onPlans)
                    EndButton(stringResource(R.string.cube_next), primary = true, appearAt = 550L, modifier = Modifier.weight(0.52f).height(unit * 0.92f), sign = EndIcon.NEXT, onClick = onNext)
                }
            }
        }
        if (land) { val wide = minOf(maxWidth * 0.46f, 560.dp); PaperTitle(title, Modifier.align(Alignment.TopCenter).width(maxWidth * 0.5f).height(unit)); Spacer(Modifier.align(Alignment.CenterStart).width(maxWidth - wide - 30.dp).height(maxHeight * 0.6f).partyStage()); card(Modifier.align(Alignment.BottomEnd).padding(14.dp).width(wide)) }
        else Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 50.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) { PaperTitle(title, Modifier.fillMaxWidth().height(unit * 1.05f)); Spacer(Modifier.weight(1f).fillMaxWidth().partyStage()); card(Modifier.widthIn(max = 640.dp).fillMaxWidth()) }
    }
}
