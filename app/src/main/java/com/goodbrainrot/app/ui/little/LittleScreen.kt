package com.goodbrainrot.app.ui.little

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.data.animalsWithSound
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyStage
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.PaperRain
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QUIZ_COLOR_ITEMS
import com.goodbrainrot.app.ui.QUIZ_SHAPE_ITEMS
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizItem
import com.goodbrainrot.app.ui.QuizScenery
import com.goodbrainrot.app.ui.QuizSpeaker
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.QuizTileContent
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.shopGoals
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

// ===========================================================================
// Un petit jeu des « Petites mains » du début à la fin : quelques manches, puis l'écran des récompenses.
// ===========================================================================

/** Décor : le jardin pour le linge, le coffre à jouets, le village, la table à crayons. */
private fun sceneOf(kind: LittleKind) = when (kind) {
    LittleKind.PAIRS -> QuizType.IMG_FLOWER
    LittleKind.BASKETS -> QuizType.IMG_MIXED
    LittleKind.SIZES -> QuizType.SHAPE
    LittleKind.PUZZLE -> QuizType.LETTER
}

/** Nombre de pièces choisi à la main (0 : selon l'âge). */
private const val PIECES_KEY = "little_pieces"
internal fun seenKey(kind: LittleKind) = "little_seen_${kind.key}"

private class Turn(val game: LittleGame, val promptRes: Int)

private fun makeTurn(context: Context, kind: LittleKind, round: Int, pieces: Int, photo: Pair<String, String>, names: Map<String, String>, whole: () -> Unit): Turn {
    val rnd = Random(System.nanoTime()); val age = Profiles.current().age
    return when (kind) {
        LittleKind.PAIRS -> Turn(PairsGame(pairsRound(age, round, rnd), rnd), R.string.little_say_pairs)
        LittleKind.BASKETS -> {
            val r = sortRound(age, round, rnd)
            // on dit ce qui vient d'être reconnu : la couleur, le nom de la chose, ou la forme
            fun say(t: SortToy): String = when (r.by) {
                SortBy.COLOR -> QUIZ_COLOR_ITEMS.first { it.first == r.baskets[t.basket] }.second.let(context::getString)
                SortBy.SHAPE -> QUIZ_SHAPE_ITEMS.first { it.first.name == t.art }.second.let(context::getString)
                SortBy.FAMILY -> when (t.art) {
                    "ic_drum" -> context.getString(R.string.inst_drums); "ic_guitar" -> context.getString(R.string.activity_guitar)
                    "ic_piano" -> context.getString(R.string.activity_piano); "ic_xylophone" -> context.getString(R.string.activity_xylophone)
                    else -> names[if (t.art == "ic_motorboat") "boat" else t.art.removePrefix("ic_")] ?: ""
                }
            }
            Turn(BasketsGame(r, ::say), when (r.by) { SortBy.COLOR -> R.string.little_say_colors; SortBy.FAMILY -> R.string.little_say_family; SortBy.SHAPE -> R.string.little_say_shapes })
        }
        LittleKind.SIZES -> {
            val r = sizeRound(age, round, rnd)
            val words = if (r.sizes.size == 3) listOf(R.string.little_size_small, R.string.little_size_medium, R.string.little_size_big).map(context::getString) else emptyList()
            if (r.tower) Turn(TowerGame(r), R.string.little_say_tower) else Turn(CushionsGame(r, words), R.string.little_say_cushions)
        }
        LittleKind.PUZZLE -> {
            val n = if (pieces in PIECES) pieces else puzzlePieces(age, round)
            Turn(PuzzleGame(photo, n, when (littleStep(age)) { 0 -> 1f; 1 -> 0.55f; else -> 0.25f }, rnd, whole), R.string.little_say_puzzle)
        }
    }
}

@Composable
internal fun LittleScreen(kind: LittleKind, onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val names = remember { littleNames(context) }
    var session by remember { mutableIntStateOf(0) }
    var round by remember { mutableIntStateOf(0) }
    var earned by remember { mutableIntStateOf(0) }
    var over by remember { mutableStateOf(false) }
    var pieces by remember { mutableIntStateOf(ChildData.int(PIECES_KEY, 0)) }
    var fresh by remember { mutableStateOf<List<QuizItem>>(emptyList()) }     // autocollants gagnés
    var asked by remember { mutableIntStateOf(0) }
    val firstEver = remember { !ChildData.flag(seenKey(kind)) }
    val photos = remember(session) { puzzlePhotos(ChildData.set(PUZZLES_KEY), kind.rounds, Random(System.nanoTime())) }
    val withCry = remember { animalsWithSound(context) }

    fun hush() { Tts.stop(); AnimalSoundPlayer.stop() }
    fun hear(key: String) {
        hush()
        val animal = Animals.ALL.firstOrNull { it.key == key && it.key in withCry }
        if (animal != null) AnimalSoundPlayer.play(context, animal, sayNameAfter = true) else names[key]?.let { Tts.speak(it) }
    }
    val turn = remember(session, round, pieces) { photos[round % photos.size].let { p -> makeTurn(context, kind, round, pieces, p, names) { hear(p.second) } } }

    DisposableEffect(Unit) {
        Sfx.prefer("mn_", "gz_coin", "vv_thud"); SoundEngine.warmJingles()
        onDispose { hush() }
    }
    fun ask() { asked++; Tts.speak(context.getString(turn.promptRes)) }
    // la consigne est dite au début, puis seulement quand elle change
    val lastPrompt = remember(session) { intArrayOf(0) }
    LaunchedEffect(turn, over) {
        if (over || lastPrompt[0] == turn.promptRes) return@LaunchedEffect
        delay(500); lastPrompt[0] = turn.promptRes; ask()
    }

    fun roundDone() {
        val last = round >= kind.rounds - 1
        val coins = Rewards.little(Profiles.current().age, kind.rounds, last)
        Settings.addCoins(coins); earned += coins
        if (kind == LittleKind.PUZZLE) {
            val key = photos[round % photos.size].second; val had = ChildData.set(PUZZLES_KEY)
            if (key !in had) { ChildData.put(PUZZLES_KEY to had + key); fresh = fresh + puzzleItem(key, names) }
        }
        if (!last) { round++; return }
        ChildData.put(seenKey(kind) to true)
        if (kind != LittleKind.PUZZLE) {
            val had = ChildData.set(FRIENDS_KEY)
            nextFriend(had)?.let { ChildData.put(FRIENDS_KEY to had + it); fresh = listOf(friendItem(context, it, names)) }
        }
        over = true
    }

    QuizScenery(sceneOf(kind)) {
        if (over) {
            val shown = when {
                kind == LittleKind.PUZZLE -> photos.map { puzzleItem(it.second, names) }
                fresh.isNotEmpty() -> fresh
                else -> remember(session) { LITTLE_FRIENDS.shuffled().take(3).map { friendItem(context, it, names) } }
            }
            LittleEnd(kind, shown, fresh, earned, onHear = { hear(it.id) }, onBack = onBack, onOpenReward = onOpenReward) {
                hush(); fresh = emptyList(); earned = 0; round = 0; session++; over = false
            }
            return@QuizScenery
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val land = maxWidth > maxHeight
            key(turn) {
                // une manche chasse l'autre en fondu
                val appear = remember { Animatable(0f) }
                LaunchedEffect(Unit) { appear.animateTo(1f, tween(280)) }
                LittleTable(
                    turn.game, firstEver && round == 0, Modifier.fillMaxSize().graphicsLayer { alpha = appear.value },
                    boxOf = { w, h, dp -> if (w > h) Rect(68f * dp, 10f * dp, w - 12f * dp, h - 12f * dp) else Rect(12f * dp, 66f * dp, w - 12f * dp, h - 16f * dp) },
                    onDone = ::roundDone
                )
            }
            val speaker: @Composable () -> Unit = { QuizSpeaker(46.dp, asked, Modifier.padding(6.dp)) { ask() } }
            val chip: @Composable () -> Unit = {
                if (kind == LittleKind.PUZZLE) {
                    val now = if (pieces in PIECES) pieces else puzzlePieces(Profiles.current().age, round)
                    PiecesChip(now) {
                        if (turn.game.toys.all { it.placed }) return@PiecesChip      // puzzle fini : on laisse la fête aller au bout
                        val all = PIECES.keys.toList(); pieces = all[(all.indexOf(now) + 1) % all.size]; ChildData.put(PIECES_KEY to pieces)
                    }
                }
            }
            if (land) Column(Modifier.width(62.dp).fillMaxHeight().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BackButton(onBack = onBack)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Steps(round, kind.rounds, upright = true) }
                chip(); speaker()
            } else Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack = onBack)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Steps(round, kind.rounds, upright = false) }
                chip(); speaker()
            }
        }
    }
}

/** Où l'on en est : une étoile par manche faite, un point pour celles qui restent. */
@Composable
private fun Steps(done: Int, total: Int, upright: Boolean) {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(done) { if (done > 0) { pop.snapTo(2f); pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 260f)) } }
    val long = 30.dp * total; val desc = "${done + 1}/$total"
    Canvas((if (upright) Modifier.size(34.dp, long) else Modifier.size(long, 34.dp)).menuGlass(17.dp).clearAndSetSemantics { contentDescription = desc }) {
        val step = 30.dp.toPx()
        for (i in 0 until total) {
            val c = if (upright) Offset(center.x, step * (i + 0.5f)) else Offset(step * (i + 0.5f), center.y)
            if (i < done) quizStar(c, 10.5.dp.toPx() * (if (i == done - 1) pop.value else 1f), true)
            else { drawCircle(Color.White, 6.5.dp.toPx(), c); drawCircle(if (i == done) Color(0xFF3E8DEB) else Color(0xFFCFC6DD), (if (i == done) 5f else 4f).dp.toPx(), c) }
        }
    }
}

/** Nombre de pièces du puzzle, dessiné en petits carreaux ; un toucher passe au suivant. */
@Composable
private fun PiecesChip(n: Int, onClick: () -> Unit) {
    val label = stringResource(R.string.little_pieces_cd, n); val (cols, rows) = PIECES.getValue(n)
    Row(
        Modifier.padding(4.dp).height(46.dp).widthIn(min = 46.dp).menuGlass(14.dp)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        Canvas(Modifier.size(30.dp)) {
            val g = 2.dp.toPx(); val s = (size.width - g * 3) / 4f
            val x0 = center.x - (cols * s + (cols - 1) * g) / 2f; val y0 = center.y - (rows * s + (rows - 1) * g) / 2f
            for (r in 0 until rows) for (c in 0 until cols) drawRoundRect(WOOL[(r * 2 + c) % WOOLS], Offset(x0 + c * (s + g), y0 + r * (s + g)), Size(s, s), CornerRadius(s * 0.25f))
        }
    }
}

// ---------------------------------------------------------------------------
// La fin
// ---------------------------------------------------------------------------

/** Ce qu'on vient de gagner, en grand, à toucher pour l'entendre ; les pièces ; rejouer. */
@Composable
private fun LittleEnd(
    kind: LittleKind, shown: List<QuizItem>, fresh: List<QuizItem>, earned: Int, onHear: (QuizItem) -> Unit,
    onBack: () -> Unit, onOpenReward: (String) -> Unit, onReplay: () -> Unit
) {
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - earned, now) } }
    LaunchedEffect(Unit) { delay(350); SoundEngine.playFanfare() }
    val party = remember { RewardParty(earned, goal, fresh, Party.MEDIUM) }
    RunRewardParty(party, 1100L)
    val page = if (kind == LittleKind.PUZZLE) PUZZLES_PAGE else FRIENDS_PAGE
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight
        val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(56.dp, 112.dp)
        PaperRain(Modifier.fillMaxSize())
        val title: @Composable (Modifier) -> Unit = { PaperTitle(stringResource(R.string.little_end_title), it) }
        val rewards: @Composable (Modifier) -> Unit = { m ->
            // bande étroite : une seule vignette, pour que le texte garde sa place
            RewardStrip(party, modifier = m, height = (unit * 0.88f).coerceIn(52.dp, 84.dp), most = if ((if (land) maxWidth * 0.54f else maxWidth) < 460.dp) 1 else Int.MAX_VALUE, onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album(page)) })
        }
        val buttons: @Composable (Modifier) -> Unit = { m ->
            Row(m, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                EndButton(stringResource(R.string.back), primary = false, appearAt = 1300L, modifier = Modifier.weight(0.40f).height(unit * 0.86f), onClick = onBack)
                EndButton(stringResource(R.string.replay), primary = true, appearAt = 1150L, modifier = Modifier.weight(0.60f).height(unit * 0.94f), onClick = onReplay)
            }
        }
        if (land) Row(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Prints(shown, Modifier.weight(0.46f).fillMaxHeight().padding(start = 46.dp).partyStage(), onHear)
            Column(Modifier.weight(0.54f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                title(Modifier.widthIn(max = 620.dp).fillMaxWidth().height(unit * 1.2f)); rewards(Modifier.widthIn(max = 620.dp).fillMaxWidth()); buttons(Modifier.widthIn(max = 560.dp).fillMaxWidth())
            }
        } else Column(
            Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(top = 52.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            title(Modifier.fillMaxWidth().height(unit * 1.2f))
            Prints(shown, Modifier.weight(1f).fillMaxWidth().partyStage(), onHear)
            rewards(Modifier.widthIn(max = 700.dp).fillMaxWidth()); buttons(Modifier.widthIn(max = 560.dp).fillMaxWidth())
        }
        BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
    }
}

/** Un grand autocollant, ou les photos reconstituées, comme des tirages posés de travers. */
@Composable
private fun Prints(items: List<QuizItem>, modifier: Modifier, onHear: (QuizItem) -> Unit) = BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
    val single = items.size == 1
    // trois tirages : deux en haut, un dessous (ou l'inverse), qui se chevauchent à peine
    val side: Dp = if (single) minOf(maxWidth * 0.86f, maxHeight * 0.86f, 420.dp) else minOf(maxWidth * 0.47f, maxHeight * 0.47f, 330.dp)
    items.take(3).forEachIndexed { i, item ->
        val dx = if (single) 0.dp else listOf(-0.52f, 0.52f, 0f)[i].let { side * it }
        val dy = if (single) 0.dp else listOf(-0.49f, -0.45f, 0.50f)[i].let { side * it }
        Print(item, i, side, Modifier.graphicsLayer { translationX = dx.toPx(); translationY = dy.toPx() }) { onHear(item) }
    }
}

@Composable
private fun Print(item: QuizItem, index: Int, side: Dp, modifier: Modifier, onHear: () -> Unit) {
    val scope = rememberCoroutineScope()
    val appear = remember { Animatable(0f) }; val hop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(300L + 220L * index); appear.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 220f)) }
    Column(
        modifier.graphicsLayer {
            val s = appear.value * (1f + 0.08f * hop.value); scaleX = s; scaleY = s; alpha = appear.value.coerceIn(0f, 1f)
            rotationZ = listOf(-4f, 5f, -2f)[index % 3] + hop.value * 9f + (1f - appear.value) * 40f
        }.size(side).quizPaper(index * 7 + 4, side * 0.12f, lift = 8.dp)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                scope.launch { hop.animateTo(1f, tween(110)); hop.animateTo(0f, spring(dampingRatio = 0.3f, stiffness = 380f)) }; onHear()
            }.semantics { contentDescription = item.spoken }.padding(side * 0.055f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(side * 0.08f)), contentAlignment = Alignment.Center) { QuizTileContent(item, Modifier.fillMaxSize()) }
        QuizText(item.spoken, maxSp = (side.value * 0.095f).coerceIn(11f, 26f), minSp = 8f, color = QuizInk, modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
    }
}
