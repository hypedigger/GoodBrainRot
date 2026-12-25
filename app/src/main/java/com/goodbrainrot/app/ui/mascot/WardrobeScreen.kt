package com.goodbrainrot.app.ui.mascot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.MenuTheme
import com.goodbrainrot.app.ui.PaperScenery
import com.goodbrainrot.app.ui.PurseChip
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.fitGrid
import com.goodbrainrot.app.ui.goldCoin
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import kotlinx.coroutines.launch

/**
 * La garde-robe : la mascotte en grand, à tourner en bourrique, et ses costumes. Un costume à lui s'essaie d'un doigt ;
 * les autres montrent leur silhouette et leur prix, dans les pièces de tous les jeux.
 */
@Composable
internal fun WardrobeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val profile by Profiles.version; val stats = Stats.version.intValue; val change = Wardrobe.version.intValue
    val worn = remember(profile, stats, change) { Wardrobe.worn }
    val mine = remember(profile, stats, change) { Costume.entries.filter { Wardrobe.owns(it) }.toSet() }
    val fresh = remember(profile, stats, change) { Wardrobe.fresh() }
    val coins by Settings.coins
    var shown by remember(profile) { mutableStateOf(Wardrobe.worn) }
    val m = rememberMascot()
    LaunchedEffect(worn) { m.costume = worn }
    LaunchedEffect(Unit) { MascotThumbs.load(context) }
    MascotMoods(m, talks = false)

    fun pick(c: Costume) {
        shown = c
        if (c in mine) {
            if (c in fresh) Wardrobe.markSeen(listOf(c))
            if (c != worn) { Wardrobe.worn = c; Sfx.play("mn_games_1", 0.7f) }
            m.mood = Mascot.Mood.HAPPY; m.act(Mascot.Act.SHOW_OFF)
            if (c != Costume.NONE) m.say(context, MascotLines.COSTUME)
        } else { SoundEngine.playXylo(784.0, 160, 0.4f); m.act(Mascot.Act.THINK) }
    }

    var nudge by remember { mutableStateOf(0) }
    fun buy(r: CostumeRule) {
        if (Wardrobe.buy(r)) { Haptics.success(context); SoundEngine.playVictory(); m.mood = Mascot.Mood.HAPPY; m.act(Mascot.Act.SHOW_OFF); m.say(context, MascotLines.COSTUME) }
        else { nudge++; SoundEngine.playXylo(392.0, 160, 0.4f); m.act(Mascot.Act.THINK) }
    }

    PaperScenery(MenuTheme.CREATE) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val land = maxWidth > maxHeight
            val low = maxHeight < 500.dp
            val title: @Composable (Modifier) -> Unit = { mod ->
                Box(mod.menuGlass(14.dp).height(40.dp).padding(horizontal = if (land && low) 8.dp else 14.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(if (land && low) R.string.wardrobe_open else R.string.wardrobe_title), maxSp = 19f, minSp = 7f) }
            }
            val stage: @Composable (Modifier) -> Unit = { mod ->
                Box(mod) {
                    Canvas(Modifier.fillMaxSize()) { rug() }
                    MascotSurface(m, Modifier.fillMaxSize(), FRAME)
                    MascotTouch(m, Modifier.fillMaxSize()) { tickled -> if (tickled) m.say(context, MascotLines.TOUCH) }
                }
            }
            val sheet: @Composable (Modifier) -> Unit = { mod ->
                Column(mod.quizPaper(33, 26.dp, color = Color(0xF7FFFDF6), lift = 7.dp).padding(horizontal = 12.dp, vertical = if (low) 8.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CostumeInfo(shown, shown in mine, low, coins, nudge) { buy(it) }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        val n = Costume.entries.size; val gap = 8.dp
                        val fit = remember(maxWidth, maxHeight) { fitGrid(n, maxWidth.value, maxHeight.value, gap.value, 1f, 150f, 3) }
                        Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
                            (listOf(Costume.NONE) + CostumeRules.ALL.map { it.costume }).chunked(fit.cols).forEachIndexed { r, row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    row.forEachIndexed { i, c -> CostumeTile(c, r * fit.cols + i, fit.w.dp, owned = c in mine, worn = c == worn, picked = c == shown, fresh = c in fresh) { pick(c) } }
                                }
                            }
                        }
                    }
                }
            }
            if (land) Row(Modifier.fillMaxSize().padding(end = 12.dp, bottom = 8.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(0.42f).fillMaxHeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) { BackButton(onBack = onBack); title(Modifier.weight(1f, fill = false)); PurseChip(Modifier.padding(start = 8.dp), 40.dp, null) }
                    stage(Modifier.weight(1f).fillMaxWidth())
                }
                sheet(Modifier.weight(0.58f).fillMaxHeight())
            } else Column(Modifier.fillMaxSize().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onBack = onBack)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { title(Modifier) }
                    PurseChip(Modifier.padding(start = 8.dp), 40.dp, null)
                }
                stage(Modifier.weight(0.44f).fillMaxWidth())
                sheet(Modifier.weight(0.56f).widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 12.dp))
            }
        }
    }
}

private val FRAME = MascotFrame(height = 3.45f, width = 3.3f, floor = 0.11f)

/** Le tapis arc-en-ciel sous ses pieds. */
private fun DrawScope.rug() {
    val tall = maxOf(FRAME.height, FRAME.width / (size.width / size.height)); val u = size.height / tall
    val c = Offset(size.width / 2f, size.height * (1f - FRAME.floor))
    val w = 1.55f * u; val k = 0.17f
    drawOval(Color(0x33503A6A), Offset(c.x - w * 1.02f, c.y - w * k + 0.05f * u), Size(w * 2.04f, w * 2f * k + 0.03f * u))
    listOf(0xFFFF9DB5, 0xFFFFC48A, 0xFFFFE58A, 0xFFA9E6A0, 0xFF93D8F0, 0xFFC7A9F2).forEachIndexed { i, col ->
        val r = w * (1f - i * 0.135f); drawOval(Color(col), Offset(c.x - r, c.y - r * k), Size(r * 2f, r * 2f * k))
    }
}

/** Le costume touché : son nom, et le bouton doré qui l'achète (son prix ; la bourse le remplit tant qu'il en manque). */
@Composable
private fun CostumeInfo(c: Costume, owned: Boolean, low: Boolean, coins: Int, nudge: Int, onBuy: (CostumeRule) -> Unit) {
    val rule = CostumeRules.ALL.firstOrNull { it.costume == c }
    val gift = rule != null && rule.price == 0
    val shake = remember { Animatable(0f) }
    LaunchedEffect(nudge) { if (nudge > 0) { shake.snapTo(1f); shake.animateTo(0f, tween(480)) } }
    Row(Modifier.fillMaxWidth().heightIn(min = if (low) 50.dp else 60.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            QuizText(stringResource(rule?.nameRes ?: R.string.costume_none), maxSp = if (low) 18f else 21f, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            val line = if (rule == null) stringResource(R.string.costume_none_how) else if (owned) stringResource(R.string.costume_worn) else if (gift) stringResource(R.string.costume_how_crown)
                else if (coins < rule.price) stringResource(R.string.vroum_missing, rule.price - coins) else null
            if (line != null) QuizText(line, maxSp = 15f, minSp = 9f, maxLines = 2, weight = FontWeight.Medium, color = QuizInk.copy(alpha = 0.8f), align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
        if (rule != null && !owned) {
            // la couronne : combien de costumes il a déjà ; les autres : leur prix
            val have = if (gift) Wardrobe.progress(rule) else coins; val need = if (gift) rule.need else rule.price
            val enough = !gift && have >= need; val shape = RoundedCornerShape(20.dp)
            val name = stringResource(rule.nameRes); val say = if (gift) "$have / $need" else if (enough) stringResource(R.string.vroum_unlock, need) else stringResource(R.string.vroum_missing, need - have)
            Row(
                Modifier.graphicsLayer { translationX = kotlin.math.sin(shake.value * 25f) * shake.value * 9.dp.toPx() }.height(if (low) 44.dp else 54.dp).clip(shape).drawBehind {
                    if (enough) drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE88F), Color(0xFFFFB92B))))
                    else { drawRect(Color(0xFFEDE3D3)); drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE9A6), Color(0xFFFFCF66))), size = Size(size.width * (have / need.toFloat()).coerceIn(0f, 1f), size.height)) }
                }.then(if (gift) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onBuy(rule) })
                    .semantics { contentDescription = "$name. $say" }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (gift) QuizText("$have / $need", maxSp = 20f, minSp = 11f, color = Color(0xFF6B3E00))
                else { Canvas(Modifier.size(if (low) 27.dp else 32.dp)) { goldCoin(center, size.width * 0.48f) }; QuizText("$need", maxSp = if (low) 20f else 24f, minSp = 11f, color = Color(0xFF6B3E00)) }
            }
        }
    }
}

@Composable
private fun CostumeTile(c: Costume, index: Int, side: Dp, owned: Boolean, worn: Boolean, picked: Boolean, fresh: Boolean, onPick: () -> Unit) {
    val scope = rememberCoroutineScope()
    val hop = remember { Animatable(0f) }
    val image = MascotThumbs.images[c]
    val name = stringResource(CostumeRules.ALL.firstOrNull { it.costume == c }?.nameRes ?: R.string.costume_none)
    Box(
        Modifier.size(side)
            .graphicsLayer { val k = 1f + 0.10f * hop.value; scaleX = k; scaleY = k; rotationZ = 5f * hop.value * (if (index % 2 == 0) 1f else -1f) }
            .quizPaper(index * 7 + 3, side * 0.2f, color = if (worn) Color(0xFFFFE08A) else if (picked) Color(0xFFFFDCE7) else if (owned) Color.White else Color(0xFFF0EAF6), lift = if (picked) 5.dp else 2.dp)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                scope.launch { hop.animateTo(1f, tween(110)); hop.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 420f)) }
                onPick()
            }
            .semantics { contentDescription = name; selected = worn },
        contentAlignment = Alignment.Center
    ) {
        if (image != null) Image(image, null, Modifier.fillMaxSize().padding(side * 0.05f), contentScale = ContentScale.Fit, colorFilter = if (owned) null else ColorFilter.tint(Color(0xFFBCAED0)))
        if (worn) Canvas(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(side * 0.30f)) { tick() }
        else if (fresh) Canvas(Modifier.align(Alignment.TopEnd).offset(3.dp, (-3).dp).size(side * 0.22f)) { newDot() }
    }
}

private fun DrawScope.tick() {
    val r = size.minDimension / 2f
    drawCircle(Color.White, r); drawCircle(Color(0xFF3FB673), r * 0.84f)
    drawPath(Path().apply { moveTo(r * 0.60f, r * 1.02f); lineTo(r * 0.90f, r * 1.32f); lineTo(r * 1.42f, r * 0.70f) }, Color.White, style = Stroke(r * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Pastille « nouveau » : un petit éclat. */
internal fun DrawScope.newDot() { val r = size.minDimension / 2f; drawCircle(Color.White, r); drawCircle(Color(0xFFFF4F86), r * 0.78f); drawCircle(Color(0xB3FFFFFF), r * 0.18f, Offset(r * 0.76f, r * 0.72f)) }

/** Un cintre. */
internal fun DrawScope.hanger(color: Color) {
    val w = size.width; val h = size.height; val s = Stroke(w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(Path().apply { moveTo(w * 0.39f, h * 0.27f); cubicTo(w * 0.36f, h * 0.08f, w * 0.64f, h * 0.06f, w * 0.62f, h * 0.25f); cubicTo(w * 0.61f, h * 0.35f, w * 0.50f, h * 0.34f, w * 0.50f, h * 0.46f) }, color, style = s)
    drawPath(Path().apply { moveTo(w * 0.50f, h * 0.46f); lineTo(w * 0.91f, h * 0.74f); quadraticTo(w * 0.97f, h * 0.84f, w * 0.85f, h * 0.84f); lineTo(w * 0.15f, h * 0.84f); quadraticTo(w * 0.03f, h * 0.84f, w * 0.09f, h * 0.74f); close() }, color, style = s)
}
