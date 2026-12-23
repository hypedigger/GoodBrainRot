package com.goodbrainrot.app.ui.sling

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BigStars
import com.goodbrainrot.app.ui.CoinInk
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.EndIcon
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyStage
import com.goodbrainrot.app.ui.shopGoals
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import kotlinx.coroutines.delay

// ===========================================================================
// Le lance-pastèque — choix de la tour (quatre décors, huit cartes de papier, la 3D du décor derrière) et écran de fin.
// ===========================================================================

private val WorldPaper = listOf(Color(0xFFE3F6C9), Color(0xFFFFEBC2), Color(0xFFDCEBFF), Color(0xFFFFDCE6))

/** [onRoom] : place laissée à l'image 3D (centre en demi-écrans, puis part de la largeur et de la hauteur). */
@Composable
internal fun SlingMenu(world: Int, onWorld: (Int) -> Unit, onRoom: (Float, Float, Float, Float) -> Unit, onPick: (Tower) -> Unit) {
    @Suppress("UNUSED_EXPRESSION") HighScores.version.value
    val stars = SlingRecords.all()
    val towers = Towers.of(world)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val wide = maxWidth
        val big = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.85f, 1.6f)
        SideEffect { if (land) onRoom(-0.55f, -0.14f, 0.38f, 0.60f) else onRoom(0f, 0.43f, 0.9f, 0.30f) }
        val title: @Composable (Modifier) -> Unit = { m -> Box(m.menuGlass(16.dp).padding(horizontal = 16.dp, vertical = 6.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(R.string.activity_sling), 24f * big, maxLines = if (land) 2 else 1, minSp = 9f) } }
        val total: @Composable () -> Unit = {
            Row(Modifier.menuGlass(16.dp).heightIn(min = 40.dp).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Canvas(Modifier.size(22.dp * big)) { quizStar(center, size.minDimension * 0.44f, true) }; QuizText("${stars.values.sum()}", 19f * big, minSp = 12f)
            }
        }
        if (land) Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(0.40f).fillMaxHeight().padding(start = 62.dp, top = 9.dp, end = 8.dp)) { title(Modifier) }
            Column(Modifier.weight(0.60f).fillMaxHeight().padding(top = 8.dp, bottom = 10.dp, end = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { WorldTabs(world, Modifier.weight(1f), 58.dp * big, onWorld); total() }
                Cards(towers, stars, 4, Modifier.weight(1f).fillMaxWidth(), onPick)
            }
        } else Column(Modifier.fillMaxSize().padding(bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 60.dp, end = 10.dp, top = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.weight(1f)) { title(Modifier) }; total() }
            Box(Modifier.weight(0.40f))
            WorldTabs(world, Modifier.padding(horizontal = 14.dp).widthIn(max = 640.dp).fillMaxWidth().align(Alignment.CenterHorizontally), 64.dp * big, onWorld)
            Cards(towers, stars, if (wide / 4 > 84.dp) 4 else 3, Modifier.weight(0.52f).padding(horizontal = 14.dp).padding(top = 10.dp).widthIn(max = 720.dp).fillMaxWidth().align(Alignment.CenterHorizontally), onPick)
        }
    }
}

@Composable
private fun WorldTabs(world: Int, modifier: Modifier, height: Dp, onWorld: (Int) -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        for (w in 0 until Worlds.COUNT) {
            val name = stringResource(WORLD_NAMES[w]); val on = w == world
            val s by animateFloatAsState(if (on) 1f else 0.90f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "tab")
            Column(
                Modifier.weight(1f).height(height).graphicsLayer { scaleX = s; scaleY = s; alpha = if (on) 1f else 0.86f }
                    .quizPaper(w * 7 + 3, 18.dp, color = if (on) WorldPaper[w] else Color(0xFFF6F2EA), lift = if (on) 6.dp else 2.dp)
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onWorld(w) }.semantics { selected = on; contentDescription = name }.padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Canvas(Modifier.weight(1f).fillMaxWidth()) { worldIcon(w) }
                QuizText(name, height.value * 0.21f, minSp = 7f, weight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().clearAndSetSemantics { })
            }
        }
    }
}

@Composable
private fun Cards(towers: List<Tower>, stars: Map<String, Int>, cols: Int, modifier: Modifier, onPick: (Tower) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        towers.chunked(cols).forEachIndexed { r, row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                row.forEachIndexed { c, t -> TowerCard(t, r * cols + c, stars[t.id] ?: 0, Modifier.weight(1f).fillMaxHeight()) { onPick(t) } }
                repeat(cols - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun TowerCard(t: Tower, i: Int, stars: Int, modifier: Modifier, onClick: () -> Unit) {
    val pop = remember(t) { Animatable(0f) }
    LaunchedEffect(t) { delay(40L * i); pop.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 380f)) }
    val inter = remember { MutableInteractionSource() }; val pressed by inter.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.90f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "card")
    val word = towerWord(t)
    val name = when (t.learn) { Learn.DIGIT -> stringResource(R.string.sling_number, t.say); Learn.LETTER -> stringResource(R.string.sling_letter, word ?: t.say); Learn.SHAPE -> word ?: ""; Learn.COUNT -> stringResource(R.string.sling_tower, t.blocks.size) }
    Column(
        modifier.graphicsLayer { val s = pop.value * press; scaleX = s; scaleY = s; alpha = pop.value.coerceIn(0f, 1f); rotationZ = if (i % 2 == 0) -0.8f else 0.8f }
            .quizPaper(i * 5 + t.world, 18.dp, lift = 5.dp).clickable(inter, null, role = Role.Button, onClick = onClick).clearAndSetSemantics { contentDescription = "$name, $stars / 3"; role = Role.Button; onClick { onClick(); true } }
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(Modifier.fillMaxWidth().weight(0.83f)) { towerIcon(t) }
        Canvas(Modifier.padding(top = 2.dp).fillMaxWidth().weight(0.17f)) { for (k in 0 until 3) quizStar(Offset(center.x + (k - 1) * size.height * 1.12f, center.y), size.height * 0.42f, k < stars) }
    }
}

// ------------------------------------------------------------------ la fin d'une tour
/** Le résultat d'une tour, rangé une seule fois au moment de la victoire. */
internal class SlingWin(val stars: Int, val coins: Int, val throws: Int, val bestThrow: Int, val record: Boolean) {
    companion object {
        fun of(t: Tower, throws: Int, bestThrow: Int): SlingWin {
            val s = SlingRecords.stars(throws, t.blocks.size)
            val (before, record) = SlingRecords.save(t.id, s, bestThrow)
            val coins = Rewards.tower(s, before); Settings.addCoins(coins)
            return SlingWin(s, coins, throws, bestThrow, record)
        }
    }
}

@Composable
internal fun SlingEnd(win: SlingWin, land: Boolean, onMenu: () -> Unit, onReplay: () -> Unit, onNext: () -> Unit, onReward: (String) -> Unit, onRoom: (Float, Float, Float, Float) -> Unit) {
    val titles = listOf(stringResource(R.string.vroum_cheer1), stringResource(R.string.vroum_cheer2), stringResource(R.string.vroum_cheer3))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val low = land && maxHeight < 420.dp     // téléphone couché : tout se resserre, les boutons gardent leur marge en bas
        val unit = if (low) (maxHeight * 0.135f).coerceIn(42.dp, 54.dp) else (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(54.dp, 104.dp)
        SideEffect { if (low) onRoom(-0.58f, 0f, 0.38f, 0.76f) else if (land) onRoom(-0.50f, 0f, 0.42f, 0.76f) else onRoom(0f, 0.46f, 0.9f, 0.34f) }
        var landed by remember { mutableIntStateOf(0) }
        LaunchedEffect(win) { delay(500); for (k in 1..win.stars) { landed = k; com.goodbrainrot.app.audio.SoundEngine.playXylo(listOf(1046.5, 1318.5, 1568.0)[k - 1], 700, 0.7f); delay(420) } }
        val goal = remember(win) { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - win.coins, now) } }
        val party = remember(win) { RewardParty(win.coins, goal, emptyList(), when (win.stars) { 3 -> Party.BIG; 2 -> Party.MEDIUM; else -> Party.SMALL }) }
        RunRewardParty(party, 900L + 420L * win.stars)
        // (le coffre se pose là où l'on voit le tas de cubes)
        Box((if (land) Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(if (low) 0.40f else 0.46f) else Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(0.46f)).partyStage())
        val panel: @Composable (Modifier) -> Unit = { m ->
            Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 9.dp)) {
                PaperTitle(titles[win.stars - 1], Modifier.fillMaxWidth().height(unit * 0.92f))
                BigStars(win.stars, landed, Modifier.fillMaxWidth().height(unit * 1.35f))
                Row(Modifier.quizPaper(13, 18.dp).padding(horizontal = 16.dp, vertical = if (low) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Canvas(Modifier.size(24.dp)) { blockIcon() }
                    Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally) {
                        QuizText(stringResource(R.string.sling_best, win.bestThrow), 18f, minSp = 10f, weight = FontWeight.Bold)
                        if (win.record) QuizText(stringResource(R.string.sling_record), 16f, minSp = 10f, color = CoinInk)
                    }
                }
                RewardStrip(party, modifier = Modifier.widthIn(max = if (goal != null) 520.dp else 420.dp).fillMaxWidth(), height = (unit * 0.80f).coerceIn(50.dp, 78.dp), onGoal = { onReward(it.route) }, onAlbum = { onReward(Routes.album()) })
                Row(Modifier.widthIn(max = 520.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                    EndButton(stringResource(R.string.replay), primary = false, sign = EndIcon.REPLAY, appearAt = 1500L, modifier = Modifier.weight(0.44f).height((unit * 0.78f).coerceAtLeast(42.dp)), onClick = onReplay)
                    EndButton(stringResource(R.string.sling_next), primary = true, sign = EndIcon.NEXT, appearAt = 1350L, modifier = Modifier.weight(0.56f).height((unit * 0.86f).coerceAtLeast(45.dp)), onClick = onNext)
                }
            }
        }
        if (land) panel(Modifier.align(Alignment.CenterEnd).fillMaxWidth(if (low) 0.60f else 0.54f).padding(end = 14.dp)) else panel(Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp).padding(bottom = 16.dp).widthIn(max = 640.dp))
    }
}
