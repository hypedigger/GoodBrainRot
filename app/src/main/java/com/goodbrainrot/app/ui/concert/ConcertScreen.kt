package com.goodbrainrot.app.ui.concert

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyKeep
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.LearnInstrument
import com.goodbrainrot.app.ui.LearnSong
import com.goodbrainrot.app.ui.LessonKeyboard
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.StopInstrumentSoundsOnLeave
import com.goodbrainrot.app.ui.XyloFx
import com.goodbrainrot.app.ui.XyloLessonInstrument
import com.goodbrainrot.app.ui.albumPageOf
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.forest.forestPainting
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.pianoWhiteRange
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.rainbowNoteColor
import com.goodbrainrot.app.ui.shopGoals
import com.goodbrainrot.app.ui.unbleed
import com.goodbrainrot.app.ui.toy.ToyView
import com.goodbrainrot.app.ui.whiteIndex
import com.goodbrainrot.app.ui.whiteIndexToMidi
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private enum class Act { LOADING, OPENING, PLAY, BOW, END }

/** Attente avant que la touche suivante ne brille, selon l'âge ; tout de suite après une fausse note. */
private fun patience(age: AgeBand): Long = when (age) { AgeBand.AGE_3_4 -> 350L; AgeBand.UNSET, AgeBand.AGE_5_6 -> 1600L; AgeBand.AGE_7_PLUS -> 2600L }

/**
 * Un morceau appris, joué en concert : la scène en haut, les touches de l'enfant en bas. L'orchestre suit l'enfant et
 * l'attend toujours ([ConcertClock]) ; une fausse note fait un petit bruit de bois, rien de plus.
 */
@Composable
fun ConcertScreen(inst: LearnInstrument, song: LearnSong, onBack: () -> Unit, onOtherSong: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val xylo = inst == LearnInstrument.XYLOPHONE
    val whites = remember(song) { if (xylo) whiteIndex(60)..whiteIndex(72) else pianoWhiteRange(song) }
    var run by remember { mutableIntStateOf(0) }
    var act by remember { mutableStateOf(Act.LOADING) }
    var audio by remember { mutableStateOf<ConcertAudio?>(null) }
    var at by remember { mutableIntStateOf(0) }            // prochaine note à jouer
    var misses by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    var earned by remember { mutableIntStateOf(0) }
    val score = remember(song) { ConcertScore(song, xylo) }
    val age = remember { Profiles.current().age }
    val scene = remember(run) { ConcertScene(whites, xylo, score.colour) { n -> forestPainting(context, n) } }
    DisposableEffect(scene) { onDispose { scene.close() } }
    val glView = remember(scene) { ToyView(context, scene) }
    var glFailed by remember { mutableStateOf(false) }
    val xfx = remember { XyloFx().apply { real = false; lesson = true } }

    StopInstrumentSoundsOnLeave()
    KeepFullFrameRate()
    DarkEdges()

    // ---- la vue 3D et le son suivent le cycle de vie : rien ne tourne en arrière-plan, le concert reprend où il en était
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, glView, audio) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) { glView.onPause(); audio?.paused = true }
            if (e == Lifecycle.Event.ON_RESUME) { glView.onResume(); audio?.paused = false }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    DisposableEffect(glView) { onDispose { glView.onPause() } }
    DisposableEffect(audio) { val a = audio; onDispose { a?.stop() } }

    // ---- le déroulé : on charge, le rideau s'ouvre, le groupe joue l'introduction, l'enfant joue, on salue
    LaunchedEffect(run) {
        act = Act.LOADING; at = 0; misses = 0; hint = false; earned = 0; glFailed = false
        val a = ConcertAudio.load(context, inst, song); audio = a
        var waited = 0
        // (le rideau attend les musiciens : ils se fabriquent un par un)
        while (!scene.failed && (scene.frames < 4 || !scene.everybody) && waited < 14000) { delay(30); waited += 30 }
        if (scene.failed) glFailed = true
        a.start()          // (la scène est construite : plus rien ne dispute le processeur au son)
        scene.pulse = a.band.pulse; scene.next = score.notes[0]
        delay(250); act = Act.OPENING; scene.open = true
        delay(1500); a.band.begin()
        delay((a.band.introSeconds * 1000).toLong() - 120); act = Act.PLAY
        while (!a.band.pulse.ended) { delay(60); if (scene.failed) glFailed = true }
        act = Act.BOW
        val n = Rewards.concert(song.level); Settings.addCoins(n)      // (gagné dès la dernière note : partir pendant le salut ne fait rien perdre)
        while (!a.band.pulse.finished) delay(60)
        delay(3200)
        earned = n
        act = Act.END
    }
    // la touche attendue brille : tout de suite pour un petit, sinon s'il cherche, ou après une fausse note
    LaunchedEffect(at, misses, act) {
        hint = false
        if (act != Act.PLAY || at >= score.notes.size) return@LaunchedEffect
        if (misses == 0) {
            val beats = if (at == 0) 0f else score.at[at] - score.at[at - 1]
            delay(max(patience(age), (beats / (audio?.band?.tempo ?: 1.5) * 1000).toLong() + patience(age) / 2))
        }
        hint = true
    }
    if (com.goodbrainrot.app.BuildConfig.DEBUG) LaunchedEffect(act, at) { android.util.Log.d("GbrConcert", "act=$act at=$at next=${score.notes.getOrNull(at)}") }

    fun press(midi: Int): Boolean {
        val a = audio ?: return false
        if (act != Act.PLAY || at >= score.notes.size) return false
        if (midi == score.notes[at]) {
            a.band.right(midi); scene.played(midi); Haptics.tap(context)
            at++; misses = 0; scene.next = score.notes.getOrElse(at) { -1 }
        } else { a.band.wrong(); scene.missed(); misses++ }
        return true
    }

    val stage: @Composable (Modifier) -> Unit = { m ->
        Box(m.clipToBounds()) {
            // debout : juste au-dessus des touches, là où l'enfant regarde, sans cacher un musicien
            if (glFailed) FlatStage(audio?.band?.pulse) else androidx.compose.runtime.key(glView) { AndroidView(factory = { glView.also { it.onResume() } }, modifier = Modifier.fillMaxSize()) }
            if (act == Act.PLAY && at == 0 && !landscape) Turn(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), 26f)
        }
    }
    // les touches restent à l'écart des boutons du téléphone : un doigt trop bas ne doit pas quitter le concert
    val hands: @Composable (Modifier) -> Unit = { m ->
        Box(m.background(Brush.verticalGradient(listOf(Color(0xFF3A2358), Color(0xFF1F1438))))) {
            // le bord de scène : un liseré doré
            Box(Modifier.fillMaxWidth().height(4.dp).background(Brush.verticalGradient(listOf(Color(0xFFFFD978), Color(0xFFC98A2B)))))
            Box(Modifier.unbleed(top = false).fillMaxSize()) { if (act == Act.END) ConcertEnd(song, inst, earned, onAgain = { audio?.stop(); audio = null; run++ }, onOther = onOtherSong, onOpenReward = onOpenReward)
            else {
                val h = if (hint && act == Act.PLAY) score.notes.getOrElse(at) { -1 } else -1
                val dim by androidx.compose.animation.core.animateFloatAsState(if (act == Act.PLAY) 1f else 0.45f, tween(350), label = "dim")
                val inner = Modifier.fillMaxSize().padding(top = 6.dp).alpha(dim)
                if (xylo) XyloLessonInstrument(xfx, false, h, onPress = { press(it) }, modifier = inner)
                else LessonKeyboard(whites = whites, demoLit = emptySet(), hint = h, onPress = { press(it) }, modifier = inner)
            } }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.bleed().fillMaxSize().background(Color(0xFF120B24))) {
            stage(Modifier.fillMaxWidth().weight(if (landscape) 0.57f else 0.60f))
            hands(Modifier.fillMaxWidth().weight(if (landscape) 0.43f else 0.40f))
        }
        Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack = { audio?.stop(); onBack() })
            val done = if (act == Act.BOW || act == Act.END) score.notes.size else at
            // couché, le titre tient sur le rideau de droite, sur deux lignes au besoin : le chat garde ses oreilles
            if (landscape) Spacer(Modifier.weight(1f))
            if (landscape) Column(Modifier.widthIn(max = (LocalConfiguration.current.screenWidthDp * 0.125f).coerceIn(80f, 150f).dp).heightIn(min = 40.dp).menuGlass(14.dp).padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                QuizText(stringResource(song.titleRes), maxSp = 13f, minSp = 9f, maxLines = 2); Progress(score, done, room = 74f)
            }
            else Row(
                Modifier.weight(1f, fill = false).widthIn(max = 460.dp).height(40.dp).menuGlass(14.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuizText(stringResource(song.titleRes), maxSp = 17f, modifier = Modifier.weight(1f, fill = false))
                Progress(score, done)
            }
        }
        // couché : au-dessus du lapin, dans le ciel
        if (act == Act.PLAY && at == 0 && landscape) Turn(Modifier.align(Alignment.TopCenter).padding(top = 4.dp), 18f)
        if (act == Act.LOADING) Box(Modifier.fillMaxSize().padding(bottom = 60.dp), contentAlignment = Alignment.Center) { Waiting() }
    }
}

/** Une ampoule par phrase : elle s'emplit à mesure qu'on la joue. */
@Composable
private fun Progress(score: ConcertScore, at: Int, room: Float = 200f) {
    val n = score.phrases
    val ends = remember(score) { IntArray(n) { p -> score.notes.indices.last { score.phraseOf(it) == p } + 1 } }
    val gap = min(13f, room / n)
    Canvas(Modifier.size(width = (gap * n).dp, height = 14.dp)) {
        val r = (gap * 0.385f).dp.toPx(); val step = size.width / n
        for (p in 0 until n) {
            val s = if (p == 0) 0 else ends[p - 1]; val k = ((at - s).toFloat() / (ends[p] - s)).coerceIn(0f, 1f); val c = Offset(step * (p + 0.5f), size.height / 2f)
            drawCircle(Color(0x33402A5C), r, c)
            if (k > 0f) { if (k >= 1f) drawCircle(Color(0x55FFC93D), r * 1.35f, c); drawCircle(Color(0xFFF2A51E), r * k, c); drawCircle(Color(0xCCFFFFFF), r * 0.28f * k, c + Offset(-r * 0.3f, -r * 0.3f)) }
        }
    }
}

/** « À toi ! » : le concert attend la première note. */
@Composable
private fun Turn(modifier: Modifier, sp: Float) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 320f)) }
    Box(modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) }.quizPaper(12, 20.dp).padding(horizontal = 22.dp, vertical = 8.dp)) {
        QuizText(stringResource(R.string.learn_phase_turn), maxSp = sp, color = Color(0xFFD23E78))
    }
}

/** Trois ampoules qui s'allument l'une après l'autre, le temps d'accorder les instruments. */
@Composable
private fun Waiting() {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { t = (it - t0) / 1e9f } }
    Canvas(Modifier.size(96.dp, 32.dp)) { for (k in 0..2) { val g = max(0f, sin(t * 4.2f - k * 0.9f)); val c = Offset(size.width * (k + 0.5f) / 3f, size.height / 2f); drawCircle(Color(0xFFFFC93D).copy(alpha = 0.25f * g), 14.dp.toPx(), c); drawCircle(Color(0xFFFFE6A8).copy(alpha = 0.35f + 0.65f * g), 7.dp.toPx(), c) } }
}

/** Le concert est fini : les pièces, et l'envie de recommencer. La scène reste visible : les musiciens font la fête. */
@Composable
private fun ConcertEnd(song: LearnSong, inst: LearnInstrument, earned: Int, onAgain: () -> Unit, onOther: () -> Unit, onOpenReward: (String) -> Unit) {
    val party = remember { RewardParty(earned, Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - earned, now) }, emptyList(), Party.MEDIUM) }
    RunRewardParty(party, 500L)
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 260f)) }
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = pop.value.coerceIn(0f, 1f); translationY = (1f - pop.value) * 60.dp.toPx() }.padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        val tight = maxHeight < 215.dp; val low = tight && maxWidth > 480.dp      // [low] : couché, tout tient sur deux rangées
        val big = LocalConfiguration.current.smallestScreenWidthDp >= 600 && maxHeight > 260.dp
        val key = if (big) 78.dp else if (low) 48.dp else if (tight) 52.dp else 62.dp; val keySp = if (big) 28f else 21f
        val strip: @Composable (Modifier) -> Unit = { m ->
            RewardStrip(party, modifier = m, height = if (big) 74.dp else if (tight) 54.dp else 62.dp, onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album(albumPageOf(inst))) })
        }
        Column(Modifier.widthIn(max = if (low) 760.dp else if (big) 640.dp else 460.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (tight) 8.dp else 14.dp)) {
            val title = stringResource(R.string.concert_bravo)
            if (low) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    QuizText(title, maxSp = 24f, color = Color(0xFFFFE7A6), modifier = Modifier.weight(1f)); strip(Modifier.weight(1.9f))
                }
            } else { QuizText(title, maxSp = if (big) 40f else if (tight) 26f else 30f, color = Color(0xFFFFE7A6)); strip(Modifier.fillMaxWidth()) }
            Row(Modifier.fillMaxWidth().partyKeep(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton(stringResource(R.string.replay), Color(0xFF43A047), key, keySp, onAgain)
                BigButton(stringResource(R.string.concert_other), Color(0xFF4C7BE0), key, keySp, onOther)
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION") song
}

@Composable
private fun RowScope.BigButton(text: String, color: Color, height: androidx.compose.ui.unit.Dp, sp: Float, onClick: () -> Unit) {
    Box(
        Modifier.weight(1f).height(height).clip(RoundedCornerShape(50)).background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(color, Color.White, 0.16f), color)))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) { QuizText(text, maxSp = sp, minSp = 9f, color = Color.White, maxLines = 2) }
}

/** Secours, si le téléphone refuse la 3D : une scène de papier et ses projecteurs, au rythme du groupe. */
@Composable
private fun FlatStage(pulse: BandPulse?) {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { t = it / 1e9f } }
    Canvas(Modifier.fillMaxSize()) {
        val b = pulse?.beat ?: t; val k = 0.5f + 0.5f * sin(b * 2f * PI.toFloat())
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1C1440), Color(0xFF4A2F86))))
        for (i in 0 until 4) {
            val x = size.width * (0.14f + 0.24f * i); val sway = sin(b * 0.8f + i) * size.width * 0.10f; val c = rainbowNoteColor(i * 2)
            val p = Path().apply { moveTo(x, -20f); lineTo(size.width * 0.5f + (x - size.width * 0.5f) * 0.8f + sway - size.width * 0.13f, size.height * 0.86f); lineTo(size.width * 0.5f + (x - size.width * 0.5f) * 0.8f + sway + size.width * 0.13f, size.height * 0.86f); close() }
            drawPath(p, Brush.verticalGradient(listOf(c.copy(alpha = 0.55f), c.copy(alpha = 0.05f))))
        }
        drawOval(Color(0xFFC98A55), Offset(size.width * 0.04f, size.height * 0.72f), Size(size.width * 0.92f, size.height * 0.26f))
        drawOval(Color(0x33FFFFFF), Offset(size.width * 0.25f, size.height * 0.76f), Size(size.width * 0.5f, size.height * 0.12f))
        for (i in 0 until 9) drawRoundRect(rainbowNoteColor(i).copy(alpha = 0.9f), Offset(size.width * (0.12f + 0.085f * i), size.height * (0.70f - 0.25f * (0.35f + 0.65f * k * ((i * 7 % 5) / 4f)))), Size(size.width * 0.055f, size.height * 0.25f), CornerRadius(12f))
    }
}
