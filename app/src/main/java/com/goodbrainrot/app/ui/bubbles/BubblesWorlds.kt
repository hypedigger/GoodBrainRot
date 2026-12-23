package com.goodbrainrot.app.ui.bubbles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.clickableNoRipple
import com.goodbrainrot.app.ui.goldCoin
import kotlinx.coroutines.launch

// ===========================================================================
// « Les bulles » — les mondes : lesquels existent, comment ils s'ouvrent, et la rangée de bulles qui les propose.
// Les trois décors de toujours sont ouverts à tous. Les autres s'ouvrent avec les pièces de l'enfant, ou s'offrent
// tout seuls quand son album a assez d'autocollants ; une fois ouvert, un monde le reste.
// ===========================================================================

/** [key] est enregistré : ne jamais le changer. [scene] : décor (BubblesWorld.scene). */
internal class BubbleWorldDef(val key: String, val scene: Int, val nameRes: Int, val price: Int = 0, val stickers: Int = 0) {
    fun open(owned: Set<String>): Boolean = price == 0 || key in owned
}

internal val BUBBLE_WORLDS = listOf(
    BubbleWorldDef("lagoon", 0, R.string.bubbles_world_lagoon),
    BubbleWorldDef("sunset", 1, R.string.bubbles_world_sunset),
    BubbleWorldDef("polar", 2, R.string.bubbles_world_polar),
    BubbleWorldDef("candy", 3, R.string.bubbles_world_candy, price = 300, stickers = 20),
    BubbleWorldDef("space", 4, R.string.bubbles_world_space, price = 500, stickers = 40)
)

/** Les mondes que l'album vient d'offrir : assez d'autocollants, et pas encore ouverts. */
internal fun worldsGivenByAlbum(owned: Set<String>, stickers: Int): List<BubbleWorldDef> =
    BUBBLE_WORLDS.filter { !it.open(owned) && stickers >= it.stickers }

/** Décor de chaque niveau : celui du monde choisi, ou, sans choix, un monde par niveau comme depuis toujours. */
internal fun sceneFor(world: BubbleWorldDef?, level: Int): Int = world?.scene ?: level.coerceIn(0, 2)

/** Couleurs de secours d'un décor (haut, bas), quand OpenGL n'est pas disponible. */
internal val SceneColors = listOf(
    listOf(Color(0xFF6FE0D8), Color(0xFF0A5C9C)),
    listOf(Color(0xFF4A4A9C), Color(0xFFFF9A6B)),
    listOf(Color(0xFF07122E), Color(0xFF1F7A6A)),
    listOf(Color(0xFF8FC4FF), Color(0xFFFF8FB8)),
    listOf(Color(0xFF0B0826), Color(0xFF7A3AA8))
)

/**
 * La rangée des mondes : une bulle par monde, qui montre son vrai décor (dessiné par OpenGL juste derrière). La première
 * laisse un monde à chaque niveau.
 */
@Composable
internal fun WorldPicker(
    chosen: BubbleWorldDef?, owned: Set<String>, glFailed: Boolean, modifier: Modifier = Modifier, maxBubble: Dp = 72.dp,
    onBubble: (Int, LayoutCoordinates) -> Unit, onChoose: (BubbleWorldDef?) -> Unit
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        val cell = Modifier.weight(1f, fill = false).widthIn(max = maxBubble).aspectRatio(1f)
        WorldBubble(stringResource(R.string.bubbles_world_each), chosen == null, true, cell.drawBehind { mixedWorlds() }) { onChoose(null) }
        BUBBLE_WORLDS.forEachIndexed { i, w ->
            WorldBubble(
                stringResource(w.nameRes), chosen === w, w.open(owned),
                cell.onGloballyPositioned { onBubble(i, it) }
                    .then(if (glFailed) Modifier.clip(CircleShape).background(Brush.verticalGradient(SceneColors[w.scene])) else Modifier)
            ) { onChoose(w) }
        }
    }
}

/** Trois mondes en parts égales : « un par niveau ». */
private fun DrawScope.mixedWorlds() {
    val r = size.minDimension / 2f
    for (i in 0 until 3) drawArc(
        Brush.verticalGradient(SceneColors[i]), -90f + 120f * i, 120f, true, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r)
    )
    for (i in 0 until 3) {
        val a = Math.toRadians(-90.0 + 120.0 * i)
        drawLine(Color.White.copy(alpha = 0.75f), center, Offset(center.x + r * kotlin.math.cos(a).toFloat(), center.y + r * kotlin.math.sin(a).toFloat()), r * 0.06f)
    }
}

@Composable
private fun WorldBubble(label: String, selected: Boolean, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val on by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 400f), label = "world")
    Box(
        modifier
            .semantics { contentDescription = label; role = Role.Button; this.selected = selected }
            .clickableNoRipple {
                scope.launch { press.snapTo(0.84f); press.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                onClick()
            }
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { scaleX = press.value; scaleY = press.value }) {
            val r = size.minDimension / 2f
            if (!open) drawCircle(Color(0x8A0A0F2E), r)
            // le film de la bulle : liseré, reflet en croissant, contre-reflet
            drawCircle(Brush.radialGradient(0.70f to Color.Transparent, 1f to Color.White.copy(alpha = 0.34f), center = center, radius = r), r)
            drawArc(Color.White.copy(alpha = 0.90f), 196f, 58f, false, Offset(center.x - r * 0.76f, center.y - r * 0.76f), Size(r * 1.52f, r * 1.52f),
                style = Stroke(r * 0.10f, cap = StrokeCap.Round))
            drawArc(Color.White.copy(alpha = 0.40f), 25f, 38f, false, Offset(center.x - r * 0.80f, center.y - r * 0.80f), Size(r * 1.6f, r * 1.6f),
                style = Stroke(r * 0.06f, cap = StrokeCap.Round))
            val e = on.coerceIn(0f, 1.2f)
            drawCircle(Color.White.copy(alpha = 0.55f), r * 0.98f, style = Stroke(r * 0.045f))
            if (e > 0.02f) drawCircle(Gold, r * (0.93f + 0.05f * e), alpha = e.coerceAtMost(1f), style = Stroke(r * 0.13f * e))
            if (!open) padlock(center, r * 0.42f)
        }
    }
}

/** Cadenas doré, dessiné. */
internal fun DrawScope.padlock(c: Offset, r: Float) {
    drawArc(Color(0xFFF2F6FF), 180f, 180f, false, Offset(c.x - r * 0.52f, c.y - r * 1.02f), Size(r * 1.04f, r * 1.10f), style = Stroke(r * 0.26f, cap = StrokeCap.Round))
    drawRoundRect(Color(0xFF8A4B00), Offset(c.x - r * 0.90f, c.y - r * 0.34f), Size(r * 1.80f, r * 1.34f), CornerRadius(r * 0.34f, r * 0.34f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE48A), Color(0xFFFFB62B)), startY = c.y - r * 0.3f, endY = c.y + r), Offset(c.x - r * 0.80f, c.y - r * 0.25f), Size(r * 1.60f, r * 1.15f), CornerRadius(r * 0.28f, r * 0.28f))
    drawCircle(Color(0xFF8A4B00), r * 0.20f, Offset(c.x, c.y + r * 0.20f))
    drawLine(Color(0xFF8A4B00), Offset(c.x, c.y + r * 0.22f), Offset(c.x, c.y + r * 0.56f), r * 0.18f, StrokeCap.Round)
}

/**
 * Le monde regardé n'est pas encore ouvert : son nom, ce que l'album en est, et le bouton doré (prix, ou ce qu'il y a déjà
 * dans la bourse, qui le remplit peu à peu). [nudge] change quand l'enfant essaie d'y jouer : la barre se dandine.
 */
@Composable
internal fun UnlockBar(world: BubbleWorldDef, coins: Int, stickers: Int, nudge: Int, modifier: Modifier = Modifier, onBuy: () -> Unit) {
    val shake = remember { Animatable(0f) }
    LaunchedEffect(nudge) { if (nudge > 0) { shake.snapTo(1f); shake.animateTo(0f, tween(480)) } }
    val name = stringResource(world.nameRes)
    val enough = coins >= world.price
    val cta = stringResource(R.string.vroum_unlock, world.price)
    val missing = stringResource(R.string.vroum_missing, world.price - coins)
    Row(
        modifier.graphicsLayer { translationX = kotlin.math.sin(shake.value * 25f) * shake.value * 9.dp.toPx() }
            .height(54.dp).glass(RoundedCornerShape(27.dp)).padding(start = 16.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f, fill = false)) {
            QuizText(name, maxSp = 17f, minSp = 9f, color = Color.White, align = TextAlign.Start)
            // l'autre chemin : l'album d'autocollants
            QuizText(stringResource(R.string.bubbles_world_stickers, stickers.coerceAtMost(world.stickers), world.stickers), maxSp = 12f, minSp = 8f,
                color = Color.White.copy(alpha = 0.85f), align = TextAlign.Start)
        }
        val pill = RoundedCornerShape(22.dp)
        val fill = (coins / world.price.toFloat()).coerceIn(0f, 1f)
        Row(
            Modifier.fillMaxHeight().clip(pill)
                .drawBehind {
                    drawRect(if (enough) Brush.verticalGradient(listOf(Color(0xFFFFEC9E), Color(0xFFFFB92B))) else Brush.verticalGradient(listOf(Color(0xFF4A5680), Color(0xFF333E66))))
                    if (!enough) drawRect(Brush.verticalGradient(listOf(Color(0xFFE8B84A), Color(0xFFB97A1C))), size = Size(size.width * fill, size.height))
                }
                .border(1.5.dp, Color.White.copy(alpha = 0.75f), pill)
                .semantics { contentDescription = if (enough) "$name. $cta" else "$name. $missing"; role = Role.Button }
                .clickableNoRipple(onBuy).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Canvas(Modifier.size(24.dp)) { goldCoin(center, size.width * 0.48f) }
            QuizText(if (enough) "${world.price}" else "$coins / ${world.price}", maxSp = 19f, minSp = 10f, color = if (enough) Color(0xFF5A3200) else Color.White)
        }
    }
}
