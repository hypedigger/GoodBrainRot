package com.goodbrainrot.app.ui.dragon

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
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
// « Ailes de braise » — ce qui se pose sur l'image. Papier et verre dépoli, comme partout ; les images rondes sont des photos du jeu.
// ===========================================================================
private val Ember = Color(0xFFE8702A)
private val Gold = Color(0xFFE2A83C)
private val Gray = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.12f) })

// ------------------------------------------------------------------ choix du pays
@Composable
internal fun WingMap(level: Int, look: Int, photos: WingPhotos, easy: Boolean?, onEasy: (Boolean) -> Unit, onChoose: (Int) -> Unit, onLook: (Int) -> Unit, onPlay: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val short = minOf(maxWidth, maxHeight); val big = short >= 560.dp; val title = stringResource(R.string.activity_dragon); val total = remember { WingBook.total() }
        val disc = if (land) (maxHeight * 0.225f).coerceIn(64.dp, 132.dp) else (maxHeight * 0.112f).coerceIn(66.dp, 128.dp)
        val side = if (land) (disc * 0.60f).coerceIn(44.dp, 74.dp) else (disc * 0.62f).coerceAtLeast(46.dp); val chip = if (big) 100.dp else 78.dp
        if (land) PaperTitle(title, Modifier.align(Alignment.TopStart).padding(start = 62.dp, top = 2.dp).width(minOf(maxWidth * 0.46f, maxWidth - 62.dp - side * 5 - 44.dp - chip - 14.dp)).height(if (big) 104.dp else 60.dp))
        else PaperTitle(title, Modifier.align(Alignment.TopCenter).padding(horizontal = 62.dp).padding(top = 6.dp).fillMaxWidth().height(if (big) 116.dp else 76.dp))
        if (land) Box(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = chip)) { Looks(look, total, photos, side, onLook) }
        // les étoiles gagnées
        Row(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 12.dp).menuGlass(18.dp).padding(horizontal = 10.dp, vertical = 5.dp).clearAndSetSemantics { contentDescription = "$total / ${WingBook.LEVELS * 3}" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Canvas(Modifier.size(if (big) 26.dp else 19.dp)) { quizStar(center, size.minDimension * 0.44f, true) }; Text("$total", fontSize = if (big) 23.sp else 17.sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = QuizInk, maxLines = 1)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().drawBehind { drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x8C0E1A26)), 0f, size.height), Offset(-size.width, 0f), Size(size.width * 3f, size.height * 2f)) }.padding(top = 18.dp, bottom = if (land) 8.dp else 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (land) 5.dp else 11.dp)) {
            if (land) Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) { NamePlate(level, big, Modifier.padding(start = 16.dp)); Path(level, disc, photos, onChoose, true) }
                Column(Modifier.padding(bottom = disc * 0.20f).width(if (big) 340.dp else 272.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (easy != null) FireMode(easy, big, Modifier.fillMaxWidth().height(if (big) 74.dp else 54.dp), onEasy)
                    PlayButton(Modifier.fillMaxWidth().height(if (big) 88.dp else 60.dp), onPlay)
                }
            } else {
                Looks(look, total, photos, side, onLook)
                NamePlate(level, big, Modifier.padding(horizontal = 18.dp).fillMaxWidth())
                Path(level, disc, photos, onChoose)
                if (easy != null) FireMode(easy, big, Modifier.padding(horizontal = 18.dp).widthIn(max = 560.dp).fillMaxWidth().height(if (big) 74.dp else 54.dp), onEasy)
                PlayButton(Modifier.fillMaxWidth(if (big) 0.5f else 0.7f).height(if (big) 96.dp else 70.dp), onPlay)
            }
        }
    }
}

/** Le feu à volonté, ou à recharger : deux touches côte à côte. */
@Composable
private fun FireMode(easy: Boolean, big: Boolean, modifier: Modifier, onEasy: (Boolean) -> Unit) {
    val context = LocalContext.current
    Row(modifier.menuGlass(if (big) 28.dp else 22.dp).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (m in listOf(true, false)) {
            val on = m == easy; val k by animateFloatAsState(if (on) 1f else 0f, tween(180), label = "mode"); val name = stringResource(if (m) R.string.wing_easy else R.string.wing_normal); val note = stringResource(if (m) R.string.wing_easy_note else R.string.wing_normal_note)
            Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(if (big) 24.dp else 18.dp)).background(Color(0xFFFFFBEC).copy(alpha = k)).clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) { if (!on) { Haptics.tap(context); SoundEngine.playVvUiToggle(); onEasy(m) } }.semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }.padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Canvas(Modifier.size(if (big) 40.dp else 28.dp)) { val r = size.minDimension / 2f; if (!m) { drawCircle(Color(0x33304050), r * 0.88f, style = Stroke(r * 0.20f)); drawArc(Ember, -90f, 250f, false, Offset(center.x - r * 0.88f, center.y - r * 0.88f), Size(r * 1.76f, r * 1.76f), style = Stroke(r * 0.20f, cap = StrokeCap.Round)) }; flame(Offset(center.x, center.y + r * (if (m) 0.90f else 0.52f)), r * (if (m) 1.80f else 1.10f), 0f) }
                Column(Modifier.weight(1f)) { QuizText(name, maxSp = if (big) 22f else 15f, minSp = 10f, align = TextAlign.Start); QuizText(note, maxSp = if (big) 14f else 10.5f, maxLines = 2, minSp = 8f, weight = FontWeight.Bold, align = TextAlign.Start) }
            }
        }
    }
}

@Composable
private fun NamePlate(level: Int, big: Boolean, modifier: Modifier) {
    val pop = remember(level) { Animatable(0.9f) }; LaunchedEffect(level) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 380f)) }
    Box(modifier, contentAlignment = Alignment.Center) { Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }.quizPaper(17 + level, 20.dp, color = Color(0xF7FFFDF6), lift = 4.dp).padding(horizontal = 18.dp, vertical = 5.dp)) { QuizText(stringResource(WING_NAMES[level]), maxSp = if (big) 36f else 24f, minSp = 12f, maxLines = 1) } }
}

/** Le chemin des huit pays : des photos rondes reliées par une ligne d'or. */
@Composable
private fun Path(level: Int, disc: Dp, photos: WingPhotos, onChoose: (Int) -> Unit, soft: Boolean = false) {
    val list = rememberLazyListState(); val context = LocalContext.current; val opened = remember { BooleanArray(WingBook.LEVELS) { WingBook.open(it) } }; val stars = remember { IntArray(WingBook.LEVELS) { WingBook.stars(it) } }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth; val cell = disc * 1.34f; val all = cell * WingBook.LEVELS; val side = if (all < wide) (wide - all) / 2 else 14.dp
        LaunchedEffect(level) { val px = context.resources.displayMetrics.density; if (all > wide) list.animateScrollToItem(level, -((wide - cell).value * px / 2f).toInt()) }
        LazyRow(if (soft && all > wide) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); val f = 26.dp.toPx() / size.width; drawRect(Brush.horizontalGradient(0f to Color.Transparent, f * 0.5f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn) } else Modifier, state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = side)) {
            itemsIndexed(WING_NAMES.toList()) { i, name ->
                val on = i == level; val open = opened[i]; val k by animateFloatAsState(if (on) 1.12f else 0.90f, spring(dampingRatio = 0.5f, stiffness = 340f), label = "disc"); val shake = remember { Animatable(0f) }; var hits by remember { mutableStateOf(0) }
                LaunchedEffect(hits) { if (hits > 0) { shake.snapTo(1f); shake.animateTo(0f, tween(380)) } }
                val label = stringResource(name)
                Column(Modifier.width(cell), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(disc * 1.16f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) { val y = center.y; val n = 5; for (j in 0 until n) { val x = size.width * (j + 0.5f) / n; if ((i == 0 && x < center.x) || (i == WingBook.LEVELS - 1 && x > center.x)) continue; drawCircle(Color(0x55000000), 3.6.dp.toPx(), Offset(x, y + 1.dp.toPx())); drawCircle(if (open) Color(0xFFFFD98A) else Color(0xB3FFFFFF), 2.8.dp.toPx(), Offset(x, y)) } }
                        Box(Modifier.size(disc).graphicsLayer { scaleX = k; scaleY = k; rotationZ = sin(shake.value * 18f) * 7f * shake.value }.shadow(6.dp, CircleShape).clip(CircleShape).background(Color(0xFF6F8396)).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = label) { Haptics.tap(context); if (open) { SoundEngine.playUi(); onChoose(i) } else { hits++; SoundEngine.playVvUiLocked() } }.semantics { contentDescription = label }) {
                            photos.get("l$i")?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = if (open) null else Gray, alpha = if (open) 1f else 0.62f) }
                            Canvas(Modifier.fillMaxSize()) { drawCircle(if (on) Color(0xFFFFC65A) else Color(0xFFFFFDF6), size.minDimension / 2f - 2.dp.toPx(), style = Stroke((if (on) 5.dp else 3.5.dp).toPx())); if (!open) lock(center, size.minDimension * 0.17f) }
                        }
                    }
                    Canvas(Modifier.width(disc * 0.84f).height(disc * 0.26f)) { if (open) for (j in 0..2) quizStar(Offset(size.width * (0.18f + 0.32f * j), size.height * 0.5f), size.height * 0.40f, stars[i] > j) }
                }
            }
        }
    }
}

private fun DrawScope.lock(c: Offset, r: Float) { val w = Color.White; drawArc(w, 180f, 180f, false, Offset(c.x - r * 0.62f, c.y - r * 1.25f), Size(r * 1.24f, r * 1.5f), style = Stroke(r * 0.30f, cap = StrokeCap.Round)); drawRoundRect(w, Offset(c.x - r, c.y - r * 0.45f), Size(r * 2f, r * 1.6f), CornerRadius(r * 0.35f)); drawCircle(Color(0xFF55687A), r * 0.24f, Offset(c.x, c.y + r * 0.32f)) }

/** Les cinq dragons : le sien est cerclé d'or ; ceux qui manquent disent combien d'étoiles il faut. */
@Composable
private fun Looks(look: Int, total: Int, photos: WingPhotos, side: Dp, onLook: (Int) -> Unit) {
    val context = LocalContext.current; val label = stringResource(R.string.wing_dragons)
    Row(Modifier.menuGlass(22.dp).padding(horizontal = 8.dp, vertical = 6.dp).semantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in WingBook.LOOKS.indices) { val need = WingBook.LOOKS[i]; val open = total >= need; val on = i == look
            Box(Modifier.size(side).clip(CircleShape).background(Color(0xFF93A7B8)).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { Haptics.tap(context); if (open) { SoundEngine.playVvUiSelect(); onLook(i) } else SoundEngine.playVvUiLocked() }.border(if (on) 4.dp else 2.dp, if (on) Gold else Color(0xFFFFFDF6), CircleShape), contentAlignment = Alignment.Center) {
                photos.get("k$i")?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = if (open) null else Gray, alpha = if (open) 1f else 0.40f) }
                if (!open) Column(horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.size(side * 0.34f)) { quizStar(center, size.minDimension * 0.44f, true) }; Text("$need", fontSize = (side.value * 0.29f).sp, lineHeight = (side.value * 0.31f).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = Color.White) }
            } }
    }
}

@Composable
private fun PlayButton(modifier: Modifier, onPlay: () -> Unit) {
    val context = LocalContext.current; val touch = remember { MutableInteractionSource() }; val pressed by touch.collectIsPressedAsState(); val press by animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "play"); val t = clock(); val label = stringResource(R.string.wing_fly)
    BoxWithConstraints(modifier.graphicsLayer { val s = press * (1f + 0.018f * sin(t.floatValue * 3.2f)); scaleX = s; scaleY = s }.shadow(7.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50)).background(Brush.verticalGradient(listOf(Color(0xFFF3924A), Color(0xFFD65A20)))).border(2.dp, Color(0x99FFE3BF), RoundedCornerShape(50)).clickable(touch, null, role = Role.Button) { Haptics.tap(context); SoundEngine.playVvUiConfirm(); onPlay() }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
        val h = maxHeight
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) { Canvas(Modifier.size(h * 0.42f)) { wing(Color.White) }; QuizText(label, maxSp = h.value * 0.42f, minSp = 12f, color = Color.White) }
    }
}
/** Une aile de dragon, en silhouette. */
private fun DrawScope.wing(c: Color) { val w = size.width; val h = size.height; val p = Path().apply { moveTo(0f, h * 0.98f); quadraticBezierTo(w * 0.02f, h * 0.30f, w * 0.40f, h * 0.02f); quadraticBezierTo(w * 0.85f, h * 0.10f, w, h * 0.50f); quadraticBezierTo(w * 0.86f, h * 0.44f, w * 0.76f, h * 0.70f); quadraticBezierTo(w * 0.62f, h * 0.56f, w * 0.50f, h * 0.82f); quadraticBezierTo(w * 0.34f, h * 0.68f, 0f, h * 0.98f); close() }; drawPath(p, c); drawLine(Color(0x55B0441A), Offset(w * 0.40f, h * 0.06f), Offset(w * 0.50f, h * 0.78f), w * 0.035f); drawLine(Color(0x55B0441A), Offset(w * 0.40f, h * 0.06f), Offset(w * 0.76f, h * 0.66f), w * 0.035f) }

@Composable
private fun clock(): androidx.compose.runtime.MutableFloatState { val t = remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { val a = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - a) / 1e9f } }; return t }

// ------------------------------------------------------------------ pendant le vol
@Composable
internal fun WingHudLayer(hud: WingHud, band: Int, onFire: (Boolean) -> Unit) {
    val shown by animateFloatAsState(if (hud.over) 0f else 1f, tween(350), label = "hud")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val u = (minOf(maxWidth, maxHeight) / 384.dp).coerceIn(0.86f, 1.6f)
        if (shown > 0.01f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown }) {
            Meter(hud, u, Modifier.align(Alignment.TopCenter).padding(start = 62.dp, end = 12.dp, top = 9.dp).widthIn(max = 380.dp * u).fillMaxWidth().height(40.dp * u))
            Lanterns(hud, u, Modifier.align(Alignment.TopCenter).padding(start = 50.dp, top = 9.dp + 46.dp * u))
            // autour de la créature, sous la rangée de lanternes ; couché, dans le coin libre en bas à gauche : elle reste entière
            HowTo(hud, u, if (hud.how !in 3..4) Modifier.align(Alignment.TopCenter).padding(top = 9.dp + 54.dp * u, start = 20.dp, end = 20.dp).widthIn(max = 420.dp * u) else if (land) Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 16.dp).widthIn(max = minOf(300.dp * u, this@BoxWithConstraints.maxWidth * 0.30f)) else Modifier.align(Alignment.TopCenter).padding(top = 9.dp + 86.dp * u, start = 20.dp, end = 20.dp).widthIn(max = 380.dp * u))
        }
        if (band > 0 && (!hud.over || hud.perched)) FireButton(hud, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = if (land) 16.dp else 34.dp).size((if (land) 82.dp else 92.dp) * u), onFire)
        else if (hud.perched) FireButton(hud, Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp).size(118.dp * u), onFire)
    }
    if (hud.hand == 1 && hud.free && !hud.over) Hand()
}

/** Les points du vol : la barre se remplit vers la première, la deuxième et la troisième étoile. */
@Composable
private fun Lanterns(hud: WingHud, u: Float, modifier: Modifier) {
    val on by animateFloatAsState(if (hud.lamps > 0) 1f else 0f, tween(500), label = "lamps"); var shown by remember { mutableIntStateOf(8) }; if (hud.lamps > 0) shown = hud.lamps; if (on < 0.01f) return; val t = clock()
    Row(modifier.graphicsLayer { alpha = on; translationY = (on - 1f) * 24.dp.toPx() }.menuGlass(16.dp).padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp * u)) {
        for (i in 0 until shown) { val k by animateFloatAsState(if (i < hud.lit) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 300f), label = "lamp"); Canvas(Modifier.size(22.dp * u)) { drawCircle(Color(0x33304050), size.minDimension * 0.30f); if (i == hud.lit) drawCircle(Ember.copy(alpha = 0.65f + 0.35f * sin(t.floatValue * 6f)), size.minDimension * (0.36f + 0.05f * sin(t.floatValue * 6f)), style = Stroke(size.minDimension * 0.11f)); if (k > 0.02f) flame(Offset(center.x, size.height * (0.5f + 0.42f * k)), size.height * 0.95f * k, 0f) } }
    }
}
@Composable
private fun Meter(hud: WingHud, u: Float, modifier: Modifier) {
    val k by animateFloatAsState((hud.orbs / hud.all.toFloat()).coerceIn(0f, 1f), tween(260), label = "orbs")
    Row(modifier.menuGlass(20.dp).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Canvas(Modifier.size(22.dp * u)) { pearl(center, size.minDimension * 0.42f) }
        Text("${hud.orbs}", Modifier.widthIn(min = 44.dp * u), fontSize = (24f * u).sp, lineHeight = (27f * u).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = QuizInk, maxLines = 1)
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val h = 9.dp.toPx() * u; val y = center.y; val w = size.width - 12.dp.toPx(); drawRoundRect(Color(0x26304050), Offset(0f, y - h / 2f), Size(w, h), CornerRadius(h / 2f)); val f = (k / 0.86f).coerceIn(0f, 1f); if (f > 0.01f) drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFF2B24A), Color(0xFFE8702A)), 0f, w), Offset(0f, y - h / 2f), Size(maxOf(h, w * f), h), CornerRadius(h / 2f))
            for ((i, q) in floatArrayOf(0.12f, 0.52f, 0.80f).withIndex()) { val on = i == 0 || k >= q; quizStar(Offset(w * q / 0.86f, y), 9.5.dp.toPx() * u * (if (on) 1.1f else 1f), on) }
        }
    }
}
/** Le signe de la grande créature apaisée. */
private fun DrawScope.creature(kind: Int, c: Offset, r: Float) = when (kind) { Foe.SERPENT -> serpent(c, r); Foe.OWL -> owl(c, r); else -> turtle(c, r) }
private val FINS = arrayOf(floatArrayOf(-0.92f, -0.02f, -0.86f, -0.44f, -0.62f, -0.16f), floatArrayOf(-0.60f, -0.17f, -0.36f, -0.44f, -0.32f, -0.06f), floatArrayOf(-0.03f, -0.52f, -0.30f, -0.40f, 0.02f, -0.24f), floatArrayOf(0.04f, -0.22f, -0.18f, -0.02f, 0.22f, 0.06f))
/** Un long corps qui ondule, la tête dressée, des bois, une crête. */
private fun DrawScope.serpent(c: Offset, r: Float) {
    val ink = Color(0xFF2B7470); val x = { v: Float -> c.x + r * v }; val y = { v: Float -> c.y + r * v }
    drawPath(Path().apply { moveTo(x(-1.05f), y(0.70f)); cubicTo(x(-0.85f), y(-0.15f), x(-0.45f), y(-0.10f), x(-0.28f), y(0.38f)); cubicTo(x(-0.10f), y(0.92f), x(0.52f), y(0.95f), x(0.50f), y(0.30f)); cubicTo(x(0.48f), y(-0.12f), x(0.02f), y(-0.15f), x(0.14f), y(-0.62f)) }, ink, style = Stroke(r * 0.34f, cap = StrokeCap.Round))
    drawOval(ink, Offset(x(-0.06f), y(-0.94f)), Size(r * 0.96f, r * 0.48f)); val round = StrokeCap.Round; drawLine(ink, Offset(x(0.20f), y(-0.80f)), Offset(x(-0.34f), y(-1.12f)), r * 0.12f, round); drawLine(ink, Offset(x(-0.02f), y(-0.94f)), Offset(x(0.02f), y(-1.22f)), r * 0.10f, round)
    for (q in FINS) drawPath(Path().apply { moveTo(x(q[0]), y(q[1])); lineTo(x(q[2]), y(q[3])); lineTo(x(q[4]), y(q[5])); close() }, Color(0xFFC8623A))
    drawCircle(Color(0xFFFFF6DE), r * 0.08f, Offset(x(0.50f), y(-0.76f)))
}
/** Une tête ronde, deux aigrettes, deux grands yeux. */
private fun DrawScope.owl(c: Offset, r: Float) {
    val ink = Color(0xFF4A5A86); val x = { v: Float -> c.x + r * v }; val y = { v: Float -> c.y + r * v }
    drawPath(Path().apply { moveTo(x(-0.95f), y(-1.02f)); cubicTo(x(-0.55f), y(-0.86f), x(-0.30f), y(-0.72f), x(0f), y(-0.72f)); cubicTo(x(0.30f), y(-0.72f), x(0.55f), y(-0.86f), x(0.95f), y(-1.02f)); cubicTo(x(0.86f), y(-0.50f), x(1.02f), y(-0.20f), x(0.92f), y(0.22f)); cubicTo(x(0.80f), y(0.75f), x(0.40f), y(0.98f), x(0f), y(0.98f)); cubicTo(x(-0.40f), y(0.98f), x(-0.80f), y(0.75f), x(-0.92f), y(0.22f)); cubicTo(x(-1.02f), y(-0.20f), x(-0.86f), y(-0.50f), x(-0.95f), y(-1.02f)); close() }, ink)
    for (k in floatArrayOf(-0.42f, 0.42f)) { drawCircle(Color(0xFFFFF6DE), r * 0.37f, Offset(x(k), y(-0.08f))); drawCircle(Color(0xFFE9A62A), r * 0.27f, Offset(x(k), y(-0.08f))); drawCircle(Color(0xFF2A2436), r * 0.14f, Offset(x(k * 0.92f), y(-0.08f))) }
    drawPath(Path().apply { moveTo(x(-0.15f), y(0.18f)); lineTo(x(0.15f), y(0.18f)); lineTo(x(0f), y(0.56f)); close() }, Color(0xFFFFF6DE))
}
/** Une carapace et sa montagne. */
private fun DrawScope.turtle(c: Offset, r: Float) {
    val ink = Color(0xFF4F7D46); drawPath(Path().apply { moveTo(c.x - r, c.y + r * 0.35f); cubicTo(c.x - r * 0.9f, c.y - r * 0.35f, c.x - r * 0.45f, c.y - r * 0.45f, c.x - r * 0.28f, c.y - r * 0.5f); lineTo(c.x + r * 0.05f, c.y - r); lineTo(c.x + r * 0.36f, c.y - r * 0.45f); cubicTo(c.x + r * 0.7f, c.y - r * 0.35f, c.x + r * 0.95f, c.y, c.x + r, c.y + r * 0.35f); close() }, ink)
    drawOval(ink, Offset(c.x + r * 0.86f, c.y - r * 0.02f), Size(r * 0.46f, r * 0.36f)); for (k in floatArrayOf(-0.66f, 0.40f)) drawRoundRect(ink, Offset(c.x + r * k, c.y + r * 0.30f), Size(r * 0.32f, r * 0.40f), CornerRadius(r * 0.12f))
}
private fun DrawScope.pearl(c: Offset, r: Float) { drawCircle(Color(0xFFE2912E), r * 1.12f, c); drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3CF), Color(0xFFFFCF6E), Color(0xFFEF9E36)), Offset(c.x - r * 0.3f, c.y - r * 0.35f), r * 1.4f), r, c) }

@Composable
private fun HowTo(hud: WingHud, u: Float, modifier: Modifier) {
    if (hud.how == 0 || !hud.free) return; val text = stringResource(when (hud.how) { 1 -> R.string.wing_how; 2 -> R.string.wing_fire; 3 -> R.string.wing_lamps; 4 -> R.string.wing_lamps_easy; 5 -> R.string.wing_gauge; else -> R.string.wing_super }); val spoken = hud.how < 3
    Box(modifier.quizPaper(13, 18.dp, color = Color(0xF5FFFDF6), lift = 4.dp).then(if (spoken) Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { Tts.speak(text) } else Modifier).padding(horizontal = 14.dp, vertical = 7.dp)) { QuizText(text, maxSp = 17f * u, minSp = 11f, maxLines = 3, weight = FontWeight.Bold) }
}

@Composable
private fun FireButton(hud: WingHud, modifier: Modifier, onFire: (Boolean) -> Unit) {
    val t = clock(); val fire by rememberUpdatedState(onFire); var down by remember { mutableStateOf(false) }; val press by animateFloatAsState(if (down) 0.90f else 1f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "fire"); val label = stringResource(R.string.wing_flame); val dry = hud.gauge && hud.dry && hud.sup <= 0f; val sup by animateFloatAsState(if (hud.sup > 0f) 1f else 0f, tween(260), label = "sup"); val call = (hud.aim && !dry) || hud.perched; val lit by animateFloatAsState(if (call) 1f else 0f, tween(220), label = "lit")
    Box(modifier.graphicsLayer { val s = press * (1f + lit * 0.06f * sin(t.floatValue * 8f)); scaleX = s; scaleY = s }.semantics { contentDescription = label }.pointerInput(Unit) { awaitEachGesture { val c = awaitFirstDown(); c.consume(); down = true; fire(true); do { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed }); down = false; fire(false) } }) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f; if (lit > 0.01f) drawCircle(Brush.radialGradient(listOf(Color(0xB3FFB04A), Color(0x00FFB04A)), center, r * 1.35f), r * 1.35f, alpha = lit * (1f - sup)); if (sup > 0.01f) drawCircle(Brush.radialGradient(listOf(Color(0xCC8A2BFF), Color(0x008A2BFF)), center, r * 1.5f), r * 1.5f, alpha = sup * (0.80f + 0.20f * sin(t.floatValue * 9f)))
            drawCircle(Color(0x40101C28), r * 0.94f, Offset(center.x, center.y + r * 0.05f)); drawCircle(Brush.verticalGradient(listOf(Color(0xE6FFFFFF), Color(0xC4FFFFFF))), r * 0.90f); drawCircle(if (lit > 0.5f) Ember else Color(0xF2FFFFFF), r * 0.90f, style = Stroke(r * 0.07f))
            // la réserve : un anneau qui se vide et remonte ; violet, c'est la super flamme
            val left = if (hud.sup > 0f) hud.sup else hud.fuel; if (hud.gauge || hud.sup > 0f) { val w = r * 0.17f; val q = r * 0.88f; val box = Offset(center.x - q, center.y - q); val sz = Size(q * 2f, q * 2f); drawCircle(Color(0xFF4A5562), q, style = Stroke(w + r * 0.05f)); if (left > 0.01f) drawArc(if (hud.sup > 0f) Color(0xFF9A3BFF) else if (dry || left < 0.25f) Color(0xFFD8402A) else Color(0xFFFFA332), -90f, 360f * left, false, box, sz, style = Stroke(w, cap = StrokeCap.Round)) }
            if (dry) flame(Offset(center.x, center.y + r * 0.40f), r * 0.80f, 0f, GREY) else flame(Offset(center.x, center.y + r * 0.50f), r * (if (hud.gauge || hud.sup > 0f) 1.02f else 1.16f) * (1f + 0.12f * sup), t.floatValue, if (hud.sup > 0f) VIOLET else FLAME)
        }
    }
}
private val FLAME = longArrayOf(0xFFE2571E, 0xFFF79A2E, 0xFFFFE08A); private val VIOLET = longArrayOf(0xFF6A14D8, 0xFFB645FF, 0xFFFBE6FF); private val GREY = longArrayOf(0xFF8A929C, 0xFFA9B0B9, 0xFFCBD0D6)
private fun DrawScope.flame(b: Offset, h: Float, t: Float, c: LongArray = FLAME) { fun tongue(k: Float, c: Color, s: Float) { val w = h * 0.36f * k; val hh = h * k; val sway = sin(t * 5f + s) * h * 0.035f; val p = Path().apply { moveTo(b.x, b.y); cubicTo(b.x - w * 1.35f, b.y - hh * 0.05f, b.x - w * 1.10f, b.y - hh * 0.52f, b.x - w * 0.30f + sway, b.y - hh * 0.70f); quadraticBezierTo(b.x - w * 0.10f, b.y - hh * 0.56f, b.x - w * 0.08f, b.y - hh * 0.52f); quadraticBezierTo(b.x + w * 0.10f, b.y - hh * 0.80f, b.x + w * 0.02f + sway * 1.5f, b.y - hh); cubicTo(b.x + w * 0.95f, b.y - hh * 0.72f, b.x + w * 1.45f, b.y - hh * 0.08f, b.x, b.y); close() }; drawPath(p, c) }; tongue(1f, Color(c[0]), 0f); tongue(0.70f, Color(c[1]), 1f); tongue(0.40f, Color(c[2]), 2f) }

/** Une main montre les deux gestes : rester posé, puis glisser. */
@Composable
private fun Hand() {
    val t = clock(); Canvas(Modifier.fillMaxSize()) {
        val u = size.minDimension; val k = (t.floatValue % 3.2f) / 3.2f; val hold = ((k - 0.08f) / 0.30f).coerceIn(0f, 1f); val s = ((k - 0.42f) / 0.46f).coerceIn(0f, 1f); val a = (if (k < 0.08f) k / 0.08f else if (k > 0.92f) (1f - k) / 0.08f else 1f).coerceIn(0f, 1f); val x = size.width * 0.5f + sin(s * 6.283f) * u * 0.20f; val p = Offset(x, size.height * 0.70f)
        drawLine(Color.White.copy(alpha = 0.35f * a), Offset(size.width * 0.5f - u * 0.20f, p.y), Offset(size.width * 0.5f + u * 0.20f, p.y), u * 0.018f, StrokeCap.Round); for (j in 0..1) { val q = (hold * 1.4f - j * 0.3f).coerceIn(0f, 1f); if (q > 0f && q < 1f) drawCircle(Color.White.copy(alpha = 0.7f * (1f - q) * a), u * (0.04f + 0.10f * q), p, style = Stroke(u * 0.010f)) }
        drawCircle(Color.White.copy(alpha = 0.35f * a), u * 0.05f, p); finger(p, u * 0.15f, a)
    }
}

// ------------------------------------------------------------------ l'arrivée
@Composable
internal fun WingEnd(r: WingResult, photos: WingPhotos, sound: WingSound, onReplay: () -> Unit, onNext: () -> Unit, onMap: () -> Unit, onOpenReward: (String) -> Unit) {
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - r.earned, now) } }; val party = remember(r) { RewardParty(r.earned, goal, emptyList(), if (r.stars == 3 || r.newLook >= 0) Party.BIG else Party.MEDIUM) }; RunRewardParty(party, 2300L); val title = stringResource(WING_NAMES[r.level])
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(56.dp, 104.dp); val rise = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(300); rise.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 200f)) }
        val card: @Composable (Modifier) -> Unit = { m ->
            Column(m.graphicsLayer { translationY = (1f - rise.value) * size.height * 0.6f; alpha = rise.value.coerceIn(0f, 1f) }, verticalArrangement = Arrangement.spacedBy(if (land) 7.dp else 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Score(r, photos, sound, unit)
                RewardStrip(party, modifier = Modifier.fillMaxWidth(), height = (unit * 0.82f).coerceIn(50.dp, 80.dp), onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album()) })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    EndButton(stringResource(R.string.replay), primary = false, sign = EndIcon.REPLAY, appearAt = 1300L, modifier = Modifier.weight(0.46f).height(unit * 0.84f), onClick = onReplay)
                    if (r.level + 1 < WingBook.LEVELS) EndButton(stringResource(R.string.wing_next), primary = true, sign = EndIcon.NEXT, appearAt = 1150L, modifier = Modifier.weight(0.54f).height(unit * 0.92f), onClick = onNext)
                    else EndButton(stringResource(R.string.wing_map), primary = true, sign = EndIcon.BACK, appearAt = 1150L, modifier = Modifier.weight(0.54f).height(unit * 0.92f), onClick = onMap)
                }
            }
        }
        if (land) {
            val wide = minOf(maxWidth * 0.50f, 580.dp); Spacer(Modifier.align(Alignment.BottomStart).width(maxWidth - wide - 22.dp).height(maxHeight - unit * 0.95f - 8.dp).partyStage())
            PaperTitle(title, Modifier.align(Alignment.TopStart).padding(start = 60.dp, top = 4.dp).width(maxWidth * 0.42f).height(unit * 0.95f)); card(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, top = 6.dp, bottom = 6.dp).width(wide))
        } else Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 50.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { PaperTitle(title, Modifier.fillMaxWidth().height(unit * 1.05f)); Spacer(Modifier.weight(1f).fillMaxWidth().partyStage()); card(Modifier.widthIn(max = 640.dp).fillMaxWidth()) }
    }
}

@Composable
private fun Score(r: WingResult, photos: WingPhotos, sound: WingSound, unit: Dp) {
    val k = unit / 72.dp; val pop = remember { List(3) { Animatable(0f) } }
    LaunchedEffect(Unit) { delay(650); for (i in 0..2) { if (i < r.stars) sound.star(i); pop[i].animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f)) } }
    Column(Modifier.fillMaxWidth().quizPaper(33, 26.dp, color = Color(0xF7FFFDF6), lift = 6.dp).padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) { for (i in 0..2) Canvas(Modifier.size(unit * (if (i == 1) 0.92f else 0.76f)).graphicsLayer { val s = if (i < r.stars) pop[i].value else 0.86f; scaleX = s; scaleY = s }) { quizStar(center, size.minDimension * 0.44f, i < r.stars) } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Canvas(Modifier.size(22.dp * k)) { pearl(center, size.minDimension * 0.42f) }; Text("${r.score}", fontSize = (32f * k).sp, lineHeight = (35f * k).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = QuizInk, maxLines = 1) }
            if (r.hasLights) Medal(r.lights, unit * 0.52f) { flame(Offset(center.x, center.y + size.height * 0.27f), size.height * 0.56f, 0f) }
            if (r.hasCalm) Medal(r.calm, unit * 0.52f) { creature(r.foe, center, size.minDimension * 0.27f) }
            if (r.hasRings) Medal(r.rings, unit * 0.52f) { drawCircle(Color(0xFF3F9FD8), size.minDimension * 0.21f, style = Stroke(size.minDimension * 0.09f)) }
        }
        QuizText(stringResource(R.string.best, r.best), maxSp = 15f * k, color = if (r.record) Ember else Color(0xFF7A7488), modifier = Modifier.fillMaxWidth())
        if (r.newLook > 0) Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFF0C8)).padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { photos.get("k${r.newLook}")?.let { Image(it, null, Modifier.size(unit * 0.62f).clip(CircleShape).border(3.dp, Gold, CircleShape), contentScale = ContentScale.Crop) }; QuizText(stringResource(R.string.wing_new_dragon), maxSp = 18f * k, modifier = Modifier.weight(1f, fill = false)) }
    }
}
/** Médaille de bronze doré : tous les feux allumés, tous les anneaux bleus passés. */
@Composable
private fun Medal(on: Boolean, side: Dp, sign: DrawScope.() -> Unit) { Canvas(Modifier.size(side).graphicsLayer { alpha = if (on) 1f else 0.28f }) { val r = size.minDimension / 2f; drawCircle(Color(0xFFB9772C), r); drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFE2A0), Color(0xFFE7AE4C))), r * 0.90f); drawCircle(Color(0xFFFFF6DE), r * 0.70f); sign() } }
