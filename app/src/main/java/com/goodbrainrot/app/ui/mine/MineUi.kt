package com.goodbrainrot.app.ui.mine

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.EndIcon
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QuizFont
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
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// « Mine de rien » — ce qui se pose sur l'image : le titre, le choix de la galerie, le score, la fin. Mêmes papiers et même verre dépoli
// que les autres jeux.
// ===========================================================================
/** Ce que l'écran montre pendant la partie. */
internal class MineHud {
    var score by mutableIntStateOf(0); var times by mutableIntStateOf(1); var hand by mutableStateOf(false); var bang by mutableIntStateOf(0); var touched = 0L
    /** La porte est ouverte : un repère la montre si elle est hors de l'image. */
    var door by mutableStateOf(false)
    fun reset() { score = 0; times = 1; hand = false; door = false }
}
private fun rgb(c: Int) = Color(0xFF000000.toInt() or c)

/** Un cristal à facettes, de la couleur de la galerie. */
internal fun DrawScope.crystal(c: Color, at: Offset, r: Float) {
    fun shard(x: Float, y: Float, w: Float, h: Float, lean: Float) {
        val b = Offset(at.x + x * r, at.y + y * r); val t = Offset(b.x + lean * r, b.y - h * r); val l = Offset(b.x - w * r + lean * r * 0.6f, b.y - h * r * 0.66f); val q = Offset(b.x + w * r + lean * r * 0.6f, b.y - h * r * 0.70f); val bl = Offset(b.x - w * r * 0.82f, b.y); val br = Offset(b.x + w * r * 0.82f, b.y); val m = Offset(b.x - w * r * 0.12f + lean * r * 0.6f, b.y - h * r * 0.58f); val mb = Offset(b.x - w * r * 0.08f, b.y + r * 0.04f)
        fun face(k: Color, p: List<Offset>) = drawPath(Path().apply { moveTo(p[0].x, p[0].y); for (i in 1 until p.size) lineTo(p[i].x, p[i].y); close() }, k)
        face(lerp(c, Color.White, 0.25f), listOf(bl, l, m, mb)); face(lerp(c, Color.Black, 0.22f), listOf(mb, m, q, br)); face(lerp(c, Color.White, 0.62f), listOf(l, t, m)); face(lerp(c, Color.White, 0.12f), listOf(t, q, m))
    }
    shard(-0.42f, 0.80f, 0.23f, 1.05f, -0.22f); shard(0.44f, 0.80f, 0.21f, 0.92f, 0.24f); shard(0f, 0.86f, 0.30f, 1.72f, 0.03f)
}

// ------------------------------------------------------------------ le départ
@Composable
internal fun MineMenu(deepest: Int, picked: Int, onPick: (Int) -> Unit, onPlay: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) >= 560.dp; val u = (minOf(maxWidth, maxHeight) / 384.dp).coerceIn(0.84f, 1.6f)
        val title = stringResource(R.string.activity_mine)
        if (land) PaperTitle(title, Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 6.dp).width(minOf(maxWidth * 0.42f, 440.dp * u)).height(if (big) 112.dp else 72.dp))
        else PaperTitle(title, Modifier.align(Alignment.TopCenter).padding(horizontal = 62.dp).padding(top = 6.dp).fillMaxWidth().height(if (big) 116.dp else 76.dp))
        val stops = remember(deepest) { val n = MineLook.ALL.size; if (deepest < n) (0..deepest).toList() else (0 until n - 1).toList() + deepest }
        Column((if (land) Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 14.dp).width(minOf(maxWidth * 0.42f, 440.dp * u)) else Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 18.dp).widthIn(max = 560.dp).fillMaxWidth()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(11.dp * u)) {
            val best = remember(HighScores.version.value) { HighScores.best(HighScores.Games.MINE) }
            if (best > 0) Row(Modifier.menuGlass(18.dp).padding(horizontal = 14.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Canvas(Modifier.size(19.dp * u)) { quizStar(center, size.minDimension * 0.44f, true) }; QuizText(stringResource(R.string.ball_best, best), maxSp = 18f * u, weight = FontWeight.Bold) }
            if (stops.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp * u, Alignment.CenterHorizontally)) { for (d in stops) Stop(d, d == picked, Modifier.weight(1f, fill = false).widthIn(max = 66.dp * u).fillMaxWidth().height(70.dp * u)) { onPick(d) } }
            EndButton(stringResource(R.string.island_play), primary = true, appearAt = 250L, modifier = Modifier.fillMaxWidth(if (land) 1f else 0.86f).height(74.dp * u), sign = EndIcon.NEXT, onClick = onPlay)
        }
    }
}
/** Une galerie déjà ouverte : son cristal et son numéro. */
@Composable
private fun Stop(d: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current; val look = MineLook.of(d); val touch = remember { MutableInteractionSource() }; val pressed by touch.collectIsPressedAsState(); val label = stringResource(R.string.mine_gallery, d + 1)
    val s by animateFloatAsState(if (pressed) 0.90f else if (on) 1f else 0.86f, spring(dampingRatio = 0.45f, stiffness = 420f), label = "stop")
    Column(modifier.graphicsLayer { scaleX = s; scaleY = s }.quizPaper(51 + d * 5, 18.dp, color = if (on) Color(0xFFFFF3C9) else lerp(rgb(look.rock), Color.White, 0.45f), lift = if (on) 6.dp else 3.dp).semantics { contentDescription = label; selected = on }.clickable(touch, null, role = Role.Button) { Haptics.tap(context); SoundEngine.playUi(); onClick() }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.weight(1f).fillMaxWidth()) { crystal(rgb(look.vein), Offset(center.x, center.y), min(size.width, size.height) * 0.52f) }
        QuizText("${d + 1}", maxSp = 19f, minSp = 11f)
    }
}

// ------------------------------------------------------------------ pendant la partie
private val HEAT = listOf(Color(0xFFFFFFFF), Color(0xFFFFD84A), Color(0xFFFFAE2E), Color(0xFFFF7F2A), Color(0xFFFF4E3A))
@Composable
internal fun MineHudLayer(hud: MineHud) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val u = (minOf(maxWidth, maxHeight) / 384.dp).coerceIn(0.86f, 1.6f)
        val count: @Composable () -> Unit = {
            Row(Modifier.menuGlass(20.dp).padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Canvas(Modifier.size(24.dp * u)) { crystal(Color(0xFFFF7A3C), center, size.minDimension * 0.54f) }
                // le compte monte vite, jamais d'un coup
                val shown = remember { mutableIntStateOf(0) }; LaunchedEffect(hud.score) { if (hud.score < shown.intValue) shown.intValue = hud.score; while (shown.intValue < hud.score) { withFrameNanos { }; shown.intValue = min(hud.score, shown.intValue + 1 + (hud.score - shown.intValue) / 7) } }
                Text("${shown.intValue}", fontSize = (26f * u).sp, lineHeight = (30f * u).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = QuizInk, maxLines = 1)
            }
        }
        val times: @Composable () -> Unit = {
            // la suite de casses : deux fois, trois fois… jusqu'à cinq fois les points
            val pop = remember { Animatable(1f) }; LaunchedEffect(hud.times) { if (hud.times > 1) { pop.snapTo(1.7f); pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 380f)) } }
            if (hud.times > 1) Text("×${hud.times}", fontSize = (30f * u).sp, lineHeight = (34f * u).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = HEAT[(hud.times - 1).coerceIn(0, 4)], maxLines = 1, style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC1A0E06), Offset(0f, 3f), 10f)), modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = -6f })
        }
        // debout, la porte est en haut au milieu : le compte se range à droite pour ne pas la cacher
        if (maxWidth > maxHeight) Row(Modifier.align(Alignment.TopCenter).padding(top = 10.dp, start = 62.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { count(); times() }
        else Column(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 12.dp), horizontalAlignment = Alignment.End) { count(); times() }
    }
}
/** Une main montre le geste : le doigt part du mineur et va se poser sur un bloc. */
@Composable
internal fun MineHand(from: () -> Offset, to: () -> Offset) {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - t0) / 1e9f } }
    Canvas(Modifier.fillMaxSize()) {
        val k = (t.floatValue % 2.4f) / 2.4f; val e = FastOutSlowInEasing.transform((k / 0.55f).coerceIn(0f, 1f)); val a = (if (k > 0.85f) (1f - k) / 0.15f else (k / 0.1f)).coerceIn(0f, 1f); val u = size.minDimension
        val p0 = from(); val p1 = to().let { Offset(it.x.coerceIn(u * 0.08f, size.width - u * 0.08f), it.y.coerceIn(u * 0.30f, size.height - u * 0.16f)) }; val p = Offset(p0.x + (p1.x - p0.x) * e, p0.y + (p1.y - p0.y) * e)
        drawLine(Color.White.copy(alpha = 0.45f * a), p0, p, u * 0.024f, StrokeCap.Round); drawCircle(Color.White.copy(alpha = 0.35f * a), u * (0.055f + 0.012f * sin(t.floatValue * 9f)), p); finger(p, u * 0.15f, a)
    }
}

/** Au bord de l'écran, vers la porte ouverte qu'on ne voit pas : une lueur de lanterne et un chevron qui pousse doucement dans sa direction. */
@Composable
internal fun MineDoorSign(door: () -> Offset) {
    val t = remember { mutableFloatStateOf(0f) }; val shown = remember { floatArrayOf(0f, 0f) }; val o = remember { FloatArray(3) }; val safe = WindowInsets.safeDrawing; val density = LocalDensity.current; val dir = LocalLayoutDirection.current
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - t0) / 1e9f } }
    Canvas(Modifier.fillMaxSize()) {
        val now = t.floatValue; val u = (size.minDimension / 384.dp.toPx()).coerceIn(0.86f, 1.6f) * 1.dp.toPx(); val r = 23f * u; val m = r + 12f * u; val d = door()
        // (sous le score, à l'écart des barres du téléphone)
        val out = MineDoor.edge(d.x, d.y, size.width, size.height, safe.getLeft(density, dir) + m, safe.getTop(density) + m + 52f * u, size.width - safe.getRight(density, dir) - m, size.height - safe.getBottom(density) - m, o)
        val dt = (now - shown[1]).coerceIn(0f, 0.1f); shown[1] = now; shown[0] = (shown[0] + (if (out && now > 0.5f) dt else -dt) / 0.25f).coerceIn(0f, 1f); val a = shown[0]; if (a <= 0f) return@Canvas
        drawSign(Offset(o[0], o[1]), o[2], r, a, now)   // (sorti du bord, il s'efface là où il était)
    }
}
private fun DrawScope.drawSign(at: Offset, angle: Float, r: Float, a: Float, t: Float) {
    val push = 0.5f + 0.5f * sin(t * 4.2f); val dx = kotlin.math.cos(angle); val dy = sin(angle); val c = Offset(at.x + dx * r * 0.14f * push, at.y + dy * r * 0.14f * push)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB04A).copy(alpha = (0.42f + 0.16f * push) * a), Color.Transparent), c, r * 2.1f), r * 2.1f, c)
    drawCircle(Color(0xFF2A1B10).copy(alpha = 0.78f * a), r, c); drawCircle(Color(0xFFFFC878).copy(alpha = 0.85f * a), r, c, style = Stroke(r * 0.075f))
    val nx = -dy; val k = r * 0.40f; val f = Offset(c.x + dx * k * 0.95f, c.y + dy * k * 0.95f); val p = Path().apply { moveTo(c.x - dx * k * 0.35f + nx * k, c.y - dy * k * 0.35f + dx * k); lineTo(f.x, f.y); lineTo(c.x - dx * k * 0.35f - nx * k, c.y - dy * k * 0.35f - dx * k) }
    drawPath(p, Color(0xFFFFE2AE).copy(alpha = a), style = Stroke(r * 0.23f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// ------------------------------------------------------------------ la fin
@Composable
internal fun MineEnd(r: MineResult, onReplay: () -> Unit, onMenu: () -> Unit, onOpenReward: (String) -> Unit) {
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - r.earned, now) } }
    val party = remember(r) { RewardParty(r.earned, goal, emptyList(), if (r.record) Party.BIG else Party.MEDIUM) }
    RunRewardParty(party, 1500L)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(56.dp, 104.dp); val title = stringResource(R.string.end_well_done)
        val rise = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(300); rise.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 200f)) }
        val card: @Composable (Modifier) -> Unit = { m ->
            Column(m.graphicsLayer { translationY = (1f - rise.value) * size.height * 0.6f; alpha = rise.value.coerceIn(0f, 1f) }, verticalArrangement = Arrangement.spacedBy(if (land) 8.dp else 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Score(r, unit)
                RewardStrip(party, modifier = Modifier.fillMaxWidth(), height = (unit * 0.82f).coerceIn(50.dp, 80.dp), onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album()) })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    EndButton(stringResource(R.string.mine_galleries), primary = false, appearAt = 900L, modifier = Modifier.weight(0.46f).height(unit * 0.84f), onClick = onMenu)
                    EndButton(stringResource(R.string.replay), primary = true, appearAt = 700L, modifier = Modifier.weight(0.54f).height(unit * 0.92f), onClick = onReplay)
                }
            }
        }
        if (land) {
            val wide = minOf(maxWidth * 0.50f, 580.dp)
            Spacer(Modifier.align(Alignment.BottomStart).width(maxWidth - wide - 22.dp).height(maxHeight - unit * 0.95f - 8.dp).partyStage())
            PaperTitle(title, Modifier.align(Alignment.TopStart).padding(start = 60.dp, top = 4.dp).width(maxWidth * 0.40f).height(unit * 0.95f))
            card(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, top = 6.dp, bottom = 6.dp).width(wide))
        } else Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 50.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PaperTitle(title, Modifier.fillMaxWidth().height(unit * 1.05f)); Spacer(Modifier.weight(1f).fillMaxWidth().partyStage()); card(Modifier.widthIn(max = 640.dp).fillMaxWidth())
        }
    }
}
/** Le score, en grand, et le record. */
@Composable
private fun Score(r: MineResult, unit: Dp) {
    val k = unit / 72.dp; val shown = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { delay(500); val t0 = withFrameNanos { it }; var last = 0; while (shown.floatValue < 1f) { withFrameNanos { shown.floatValue = ((it - t0) / 0.9e9f).coerceIn(0f, 1f) }; val n = (shown.floatValue * 9).toInt(); if (n != last) { last = n; SoundEngine.playTick() } } }
    Column(Modifier.fillMaxWidth().quizPaper(33, 26.dp, color = Color(0xF7FFFDF6), lift = 6.dp).padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Canvas(Modifier.size(40.dp * k)) { crystal(Color(0xFFFF7A3C), center, size.minDimension * 0.54f) }
            Text("${(r.score * shown.floatValue).toInt()}", fontSize = (46f * k).sp, lineHeight = (52f * k).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = QuizInk, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Canvas(Modifier.size(19.dp * k)) { quizStar(center, size.minDimension * 0.44f, true) }
            QuizText(if (r.record) stringResource(R.string.ball_new_best) else stringResource(R.string.ball_best, r.best), maxSp = 19f * k, weight = FontWeight.Bold, color = if (r.record) Color(0xFFC05A00) else QuizInk)
        }
    }
}

/** Pendant que la salle se prépare : la même vue, floue et chaude ; [seen] (1 à 0) la laisse place à la vraie, nette. */
@Composable
internal fun MineOpening(seen: Float) = BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = seen }.background(Color(0xFF1A110A))) {
    // (le cadrage suit celui de la caméra : la hauteur commande en paysage, la largeur debout)
    Image(painterResource(if (maxWidth > maxHeight) R.drawable.mine_open_wide else R.drawable.mine_open_tall), null, Modifier.fillMaxSize(), alignment = BiasAlignment(-0.30f, -0.34f), contentScale = ContentScale.Crop)
}
