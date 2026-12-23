package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.data.shows
import com.goodbrainrot.app.ui.garden.TOOLS
import com.goodbrainrot.app.ui.fx.Celebration
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.PartyArt
import com.goodbrainrot.app.ui.fx.Show
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// La bourse de l'enfant : son dessin, sa pastille (accueil, trophées, album), et la bande des récompenses à la fin
// d'un quiz ou d'une leçon. Les montants sont dans data/Rewards.kt.
// ===========================================================================

internal val CoinInk = Color(0xFF9A5A00)
private val PurseEdge = Color(0xFF6B3A1E)

/** Pièce d'or, une étoile frappée au milieu. */
internal fun DrawScope.goldCoin(c: Offset, r: Float, alpha: Float = 1f) {
    drawCircle(Color(0xFFB97300), r, c, alpha)
    drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFE88F), Color(0xFFFFB92B)), startY = c.y - r, endY = c.y + r), r * 0.88f, c, alpha)
    drawCircle(Color(0xFFE09A12), r * 0.68f, c, alpha, style = Stroke(r * 0.09f))
    drawPath(goldStar(c, r * 0.44f), Color(0xFFD98200), alpha)
    drawArc(Color.White, 200f, 70f, false, Offset(c.x - r * 0.74f, c.y - r * 0.74f), Size(r * 1.48f, r * 1.48f), alpha * 0.8f, style = Stroke(r * 0.11f, cap = StrokeCap.Round))
}

/** Bourse de cuir fermée d'un cordon, au crayon, centrée en [c], large d'environ [w]. */
internal fun DrawScope.drawPurse(c: Offset, w: Float) {
    fun p(x: Float, y: Float) = Offset(c.x + x * w, c.y + y * w)
    fun Path.to(x: Float, y: Float) = p(x, y).let { lineTo(it.x, it.y) }
    fun Path.curve(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) {
        val a = p(x1, y1); val b = p(x2, y2); val e = p(x, y); cubicTo(a.x, a.y, b.x, b.y, e.x, e.y)
    }
    // le col froncé, au-dessus du cordon
    val neck = Path().apply {
        p(-0.13f, -0.20f).let { moveTo(it.x, it.y) }
        curve(-0.20f, -0.30f, -0.27f, -0.38f, -0.25f, -0.45f); curve(-0.17f, -0.41f, -0.13f, -0.50f, -0.06f, -0.43f)
        curve(0f, -0.52f, 0.07f, -0.50f, 0.10f, -0.42f); curve(0.16f, -0.47f, 0.22f, -0.44f, 0.26f, -0.43f)
        curve(0.25f, -0.35f, 0.19f, -0.28f, 0.13f, -0.20f); close()
    }
    val body = Path().apply {
        p(-0.13f, -0.20f).let { moveTo(it.x, it.y) }
        curve(-0.36f, -0.08f, -0.50f, 0.14f, -0.45f, 0.30f); curve(-0.41f, 0.46f, -0.20f, 0.47f, 0f, 0.47f)
        curve(0.20f, 0.47f, 0.41f, 0.46f, 0.45f, 0.30f); curve(0.50f, 0.14f, 0.36f, -0.08f, 0.13f, -0.20f); close()
    }
    val edge = Stroke(w * 0.055f, join = StrokeJoin.Round, cap = StrokeCap.Round)
    drawPath(neck, Color(0xFFD98348)); drawPath(neck, PurseEdge, style = edge)
    drawPath(body, Brush.verticalGradient(listOf(Color(0xFFF0A766), Color(0xFFCF7440)), startY = c.y - w * 0.2f, endY = c.y + w * 0.47f))
    // hachures du crayon
    clipPath(body) {
        for (k in 0 until 7) {
            val x = -0.62f + k * 0.17f
            drawLine(Color(0x2B5A2408), p(x, 0.50f), p(x + 0.34f, -0.18f), w * 0.022f, StrokeCap.Round)
        }
        drawArc(Color(0x66FFE3C2), 160f, 70f, false, p(-0.38f, -0.10f), Size(w * 0.5f, w * 0.5f), style = Stroke(w * 0.05f, cap = StrokeCap.Round))
    }
    drawPath(body, PurseEdge, style = edge)
    goldCoin(p(0f, 0.16f), w * 0.185f)
    // le cordon et ses deux bouts
    drawLine(Color(0xFFFFD24D), p(-0.15f, -0.20f), p(0.15f, -0.20f), w * 0.085f, StrokeCap.Round)
    for (s in listOf(-1f, 1f)) {
        val end = Path().apply { p(0.10f * s, -0.19f).let { moveTo(it.x, it.y) }; curve(0.22f * s, -0.20f, 0.27f * s, -0.12f, 0.24f * s, -0.04f) }
        drawPath(end, Color(0xFFFFD24D), style = Stroke(w * 0.05f, cap = StrokeCap.Round))
        drawCircle(Color(0xFFFFB31F), w * 0.045f, p(0.24f * s, -0.02f))
    }
}

/** La bourse et son contenu, à toucher pour ouvrir l'album. */
@Composable
internal fun PurseChip(modifier: Modifier = Modifier, height: Dp = 48.dp, onClick: (() -> Unit)?) {
    val coins by Settings.coins
    val label = stringResource(R.string.purse_cd, coins)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.90f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "purse")
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .graphicsLayer { scaleX = press; scaleY = press }
            .then(if (onClick == null) Modifier else Modifier.clickable(interaction, null, role = Role.Button, onClick = onClick))
            .clearAndSetSemantics { contentDescription = label }
            .height(height).quizPaper(17, 16.dp, color = Color(0xFFFFF3C9), lift = 3.dp).padding(start = 7.dp, end = 11.dp)
    ) {
        Canvas(Modifier.size(height * 0.74f)) { drawPurse(center.copy(y = center.y + size.width * 0.02f), size.width * 0.98f) }
        QuizText("$coins", maxSp = height.value * 0.40f, color = CoinInk, modifier = Modifier.widthIn(max = 74.dp))
    }
}

// ---------------------------------------------------------------------------
// Ce que les pièces peuvent offrir
// ---------------------------------------------------------------------------

/** Un bolide ou un outil à acheter : son image, son nom, et l'écran où on l'achète. */
internal class Goal(id: String, price: Int, val nameRes: Int, val art: String, val route: String) : Rewards.Item(id, price)

/** Les achats possibles de l'enfant actif, dans les jeux qui lui sont montrés : bolides pas encore à lui, prochain outil de chaque filière. */
internal fun shopGoals(): List<Goal> {
    val child = Profiles.current()
    val out = ArrayList<Goal>()
    if (child.shows(Routes.VROUM)) for ((i, v) in VEHICLES.withIndex()) if (!vroumOwnsVehicle(i, Settings.vroumOwned.value))
        out.add(Goal("v_${v.key}", VROUM_VEHICLE_PRICE[v.key] ?: 0, v.nameRes, "vf_${v.key}", Routes.garage(v.key)))
    if (child.shows(Routes.GARDEN)) for (t in TOOLS) if (t.tier == 1 + (if (t.electric) Settings.gardenElectricTier else Settings.gardenManualTier).intValue)
        out.add(Goal("t_${t.id}", t.cost, t.nameRes, "gz_tool_${t.id}", Routes.workshop(t.id)))
    return out
}

// ---------------------------------------------------------------------------
// La bande des récompenses
// ---------------------------------------------------------------------------

/** Le gain d'une fin de quiz ou de leçon, et où en est sa fête (gardé quand on tourne le téléphone). */
internal class RewardParty(val earned: Int, val goal: Goal?, val stickers: List<QuizItem>, size: Party) {
    val size = size.plus(goal != null || stickers.isNotEmpty())
    var show by mutableStateOf<Show?>(null)
    /** Part des pièces déjà dans la bourse. */
    val landed: Float get() = show?.landed?.floatValue ?: 0f
    /** Tout est arrivé : le reste de l'écran peut prendre sa place. */
    val done: Boolean get() = landed >= 1f
}

/**
 * Lance la fête de [party] au bout de [startAt] ms (voir ui/fx) : le coffre s'ouvre, les pièces vont dans la bourse de
 * [RewardStrip]. Un toucher avant qu'elle commence n'y change rien ; pendant, il l'écourte.
 */
@Composable
internal fun RunRewardParty(party: RewardParty, startAt: Long) {
    val context = LocalContext.current
    LaunchedEffect(party) {
        if (party.show != null) return@LaunchedEffect
        launch { PartyArt.load(context.applicationContext, chest = true) }
        delay(startAt)
        val show = Celebration.chest(party.size, party.stickers)
        party.show = show
        // le tintement des pièces qui arrivent, de plus en plus aigu
        var rung = 0
        snapshotFlow { show.landed.floatValue }.collect { q ->
            if (q >= 1f && rung == 0) { Sfx.play("gz_coin", 0.5f, 1.1f); rung = 4 }
            else if (rung < 4 && q > rung * 0.25f + 0.02f) { Sfx.play("gz_coin", 0.5f, 0.95f + rung * 0.09f); rung++ }
        }
    }
    DisposableEffect(party) { onDispose { party.show?.let { Celebration.finish(it) } } }
}

/**
 * Fin d'un quiz ou d'une leçon : les pièces gagnées arrivent dans la bourse, dont le total monte. À côté, s'il y a
 * lieu, ce qui vient de devenir possible ou les nouveaux autocollants ; un toucher y mène.
 */
@Composable
internal fun RewardStrip(party: RewardParty, modifier: Modifier = Modifier, height: Dp = 62.dp, most: Int = Int.MAX_VALUE, onGoal: (Goal) -> Unit, onAlbum: () -> Unit) {
    val earned = party.earned; val goal = party.goal; val stickers = party.stickers.take(most)
    val total by Settings.coins
    val label = "+$earned. " + stringResource(R.string.purse_cd, total)
    DisposableEffect(Unit) { onDispose { Celebration.purse = null; Celebration.card = null } }
    BoxWithConstraints(modifier.height(height)) { Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val alone = goal == null && stickers.isEmpty()
        CoinsCard(earned, total, party.landed, label, narrow = !alone && this@BoxWithConstraints.maxWidth < 420.dp, onAlbum)
        if (goal != null) GoalCard(goal, party.done, tight = this@BoxWithConstraints.maxWidth < 350.dp) { onGoal(goal) }
        else if (stickers.isNotEmpty()) StickersCard(stickers, party.done, onAlbum)
    } }
}

@Composable
private fun RowScope.CoinsCard(earned: Int, total: Int, landed: Float, label: String, narrow: Boolean, onClick: () -> Unit) {
    val shown = (total - (earned * (1f - landed)).toInt()).coerceAtLeast(0)
    // la bourse sursaute à chaque pièce qui tombe dedans
    val hop = remember { Animatable(0f) }
    LaunchedEffect(landed) { if (landed > 0f) { hop.snapTo(1f); hop.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 700f)) } }
    Row(
        Modifier.weight(1f).fillMaxHeight().quizPaper(23, 20.dp, color = Color(0xFFFFF3C9), lift = 4.dp)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label }
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Canvas(Modifier.size(20.dp)) { goldCoin(center, size.width * 0.48f) }
            QuizText("+$earned", maxSp = 21f, color = CoinInk)
        }
        val purse: @Composable (Dp) -> Unit = { side ->
            Canvas(
                Modifier.size(side).onGloballyPositioned { Celebration.purse = it.positionInRoot() + Offset(it.size.width * 0.5f, it.size.height * 0.3f) }
                    .graphicsLayer { scaleX = 1f + 0.13f * hop.value; scaleY = 1f - 0.10f * hop.value }
            ) { drawPurse(center.copy(y = center.y + size.width * 0.02f), size.width * 0.96f) }
        }
        // carte étroite (une autre carte à côté) : le total passe sous la bourse, tout reste lisible
        if (narrow) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            purse(30.dp)
            QuizText("$shown", maxSp = 14f, color = CoinInk, modifier = Modifier.widthIn(max = 58.dp))
        } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            purse(44.dp)
            QuizText("$shown", maxSp = 21f, color = CoinInk, modifier = Modifier.widthIn(max = 70.dp))
        }
    }
}

/** Carte qui bondit en place quand la fête l'a apportée ([on]). */
@Composable
private fun RowScope.PopCard(on: Boolean, seed: Int, color: Color, label: String, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(on) { if (on) pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "pop")
    Row(
        Modifier.weight(1.12f).fillMaxHeight()
            .onGloballyPositioned { Celebration.card = it.positionInRoot() + Offset(it.size.width * 0.5f, it.size.height * 0.5f) }
            .graphicsLayer { val s = pop.value * press; scaleX = s; scaleY = s; alpha = pop.value.coerceIn(0f, 1f) }
            .quizPaper(seed, 20.dp, color = color, lift = 5.dp)
            .clickable(interaction, null, role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(start = 6.dp, end = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), content = content
    )
}

@Composable
private fun RowScope.GoalCard(goal: Goal, on: Boolean, tight: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val res = remember(goal.id) { context.resources.getIdentifier(goal.art, "drawable", context.packageName) }
    val name = stringResource(goal.nameRes)
    PopCard(on, 31, Color(0xFFD9F6DF), name, onClick) {
        if (res != 0) Image(painterResource(res), null, Modifier.fillMaxHeight().padding(vertical = 5.dp).size(if (tight) 32.dp else 50.dp), contentScale = ContentScale.Fit)
        Column(Modifier.weight(1f)) {
            // (petit écran : sur deux lignes s'il le faut, plutôt que coupé)
            QuizText(stringResource(R.string.goal_title), maxSp = if (tight) 12f else 16f, minSp = 7f, maxLines = if (tight) 2 else 1, color = Color(0xFF1E7A3C), modifier = Modifier.fillMaxWidth())
            QuizText(name, maxSp = if (tight) 11f else 14f, minSp = 7f, maxLines = if (tight) 2 else 1, weight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
        }
        if (!tight) Canvas(Modifier.size(12.dp)) {
            drawPath(Path().apply { moveTo(size.width * 0.25f, size.height * 0.08f); lineTo(size.width * 0.75f, size.height * 0.5f); lineTo(size.width * 0.25f, size.height * 0.92f) },
                Color(0xFF1E7A3C), style = Stroke(size.width * 0.22f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun RowScope.StickersCard(stickers: List<QuizItem>, on: Boolean, onClick: () -> Unit) {
    val title = stringResource(R.string.album_new_stickers)
    PopCard(on, 37, Color(0xFFFFE3EC), title, onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy((-14).dp), verticalAlignment = Alignment.CenterVertically) {
            stickers.take(3).forEachIndexed { i, s ->
                Box(Modifier.size(42.dp).graphicsLayer { rotationZ = (i - 1) * 8f }.quizPaper(i * 5 + 2, 10.dp, lift = 2.dp).padding(4.dp)) { QuizTileContent(s, Modifier.fillMaxSize()) }
            }
        }
        QuizText(title, maxSp = 15f, minSp = 7f, maxLines = 2, modifier = Modifier.weight(1f))
    }
}
