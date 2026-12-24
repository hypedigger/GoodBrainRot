package com.goodbrainrot.app.ui

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyKeep
import com.goodbrainrot.app.ui.fx.partyStage
import com.goodbrainrot.app.ui.mascot.CheerMascot
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotLines
import com.goodbrainrot.app.ui.theme.InkColor
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlin.math.min

/**
 * Leçon : l'instrument, et la mélodie apprise phrase chantée par phrase chantée (« Au clair de la lune » /
 * « mon ami Pierrot »…, voir les « | » de [LearnSong]).
 *  - l'appli joue (et allume) la première phrase, puis attend que l'enfant la rejoue ;
 *  - réussi : elle ne joue que la phrase suivante, et l'enfant rejoue tout depuis le début, jusqu'au morceau
 *    entier ; les phrases déjà entendues se réécoutent en touchant leurs points ;
 *  - une fausse note : petit son doux, et on attend simplement la bonne note. Rien n'est effacé : l'enfant continue
 *    là où il en était, et peut réécouter toute l'étape sans perdre sa place. Toucher une phrase la
 *    rejoue et fait reprendre la saisie au début de cette phrase. Après deux fausses notes
 *    de suite, la bonne touche brille doucement jusqu'à ce qu'il la trouve.
 * Pendant que l'appli joue, les touches de l'enfant sont ignorées ; aucune limite de temps pour répondre.
 */
private enum class LessonPhase { LOADING, LISTEN, TURN, GOOD, OOPS, DONE }

/** Délais de la leçon (ms). */
private const val LESSON_LEAD_MS = 650L          // avant que l'appli ne joue
private const val LESSON_NOTE_MIN_MS = 360L      // note la plus brève dans une démonstration
private const val LESSON_NOTE_MAX_MS = 950L      // note la plus longue (on n'attend pas une ronde entière)
private const val LESSON_LIT_MS = 420L           // une note reste allumée au plus ce temps
private const val LESSON_GOOD_MS = 1500L         // « Bravo ! » avant l'étape suivante

/** Fausses notes de suite avant que la bonne touche ne brille. */
private const val HINT_AFTER = 2

private const val EV_SUCCESS = 1
private const val EV_MISTAKE = 0
private const val EV_REPLAY = 2

@Composable
fun LearnLessonScreen(inst: LearnInstrument, song: LearnSong, onBack: () -> Unit, onOpenReward: (String) -> Unit, onStage: () -> Unit) {
    val context = LocalContext.current
    val n = song.size
    var phase by remember { mutableStateOf(LessonPhase.LOADING) }
    var stepLen by remember { mutableIntStateOf(song.phraseEnds[0]) }   // notes à jouer : jusqu'à la fin de la phrase en cours
    var played by remember { mutableIntStateOf(0) }       // notes justes de l'essai en cours (ou jouées par l'appli)
    var run by remember { mutableIntStateOf(0) }
    var resumeAt by remember { mutableIntStateOf(0) }     // note où reprendre après une réécoute
    var misses by remember { mutableIntStateOf(0) }       // fausses notes de suite sur la même note
    // pièces : chaque phrase apprise entre tout de suite dans la bourse ; le total s'affiche à la fin
    val age = remember { Profiles.current().age }
    var earned by remember { mutableIntStateOf(0) }
    var paidLen by remember { mutableIntStateOf(0) }      // étape déjà payée (une étape ne se paie qu'une fois)
    var newSong by remember { mutableStateOf(false) }
    fun pay(n: Int) { Settings.addCoins(n); earned += n }
    val scope = rememberCoroutineScope()
    var previewJob by remember { mutableStateOf<Job?>(null) }
    var previewNote by remember { mutableIntStateOf(-1) }   // note rejouée quand l'enfant touche un groupe de points
    val events = remember { Channel<Int>(Channel.CONFLATED) }
    // en arrière-plan, la leçon s'arrête ; au retour, l'appli rejoue l'étape en cours
    var active by remember { mutableStateOf(true) }
    var back by remember { mutableIntStateOf(0) }         // retours : sans image en arrière-plan, l'aller-retour d'[active] passerait inaperçu
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) { active = false; previewJob?.cancel() }
            if (e == Lifecycle.Event.ON_START && !active) { active = true; back++ }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    StopInstrumentSoundsOnLeave()

    // --- l'instrument : visuel des notes jouées par l'appli ---
    val xfx = remember { XyloFx() }
    val real = false   // les leçons utilisent toujours le xylophone en couleurs (lames-repères faciles à suivre)
    xfx.real = real
    xfx.lesson = true
    var demoLit by remember { mutableStateOf(emptySet<Int>()) }   // piano : touches allumées par l'appli
    val whites = remember(song) { pianoWhiteRange(song) }

    fun showNote(midi: Int) {
        if (inst == LearnInstrument.XYLOPHONE) {
            val b = xyloBar(midi)
            val lay = xfx.lay
            if (lay.cw > 0f && b in 0 until XY_BARS) {
                val u = lay.left[b] + lay.bw / 2f
                xfx.strike(b, lay.toX(u, lay.cy), lay.toY(u, lay.cy), slide = false, finger = 0)
            }
        } else {
            demoLit = demoLit + midi
        }
    }
    fun hideNote(midi: Int) {
        if (inst == LearnInstrument.XYLOPHONE) xfx.release(xyloBar(midi)) else demoLit = demoLit - midi
    }

    /** L'appli joue les notes [from] à [count] (exclu), en les allumant ; les points d'avant restent pleins. */
    suspend fun demo(count: Int, from: Int = 0) {
        played = from
        for (i in from until count) {
            val gap = (song.noteMs(i) * 11 / 10).coerceIn(LESSON_NOTE_MIN_MS, LESSON_NOTE_MAX_MS)
            val lit = min(LESSON_LIT_MS, gap * 8 / 10)
            val m = song.notes[i]
            LearnSound.play(inst, m)
            showNote(m)
            played = i + 1
            delay(lit)
            hideNote(m)
            delay(gap - lit)
        }
    }

    LaunchedEffect(run, active, back) {
        if (!active || phase == LessonPhase.DONE) return@LaunchedEffect
        if (phase == LessonPhase.LOADING) LearnSound.prepare(context, inst)
        demoLit = emptySet()
        var needDemo = true
        var demoFrom = 0      // après une étape réussie, l'appli ne joue que la nouvelle phrase
        // retour d'arrière-plan en plein essai : l'enfant garde sa place
        if (phase == LessonPhase.TURN || phase == LessonPhase.OOPS) resumeAt = played
        // retour d'arrière-plan pendant les bravos : l'étape est réussie, on enchaîne (sans la redemander ni la repayer)
        if (phase == LessonPhase.GOOD) { needDemo = false; events.trySend(EV_SUCCESS) }
        while (true) {
            if (needDemo) {
                while (events.tryReceive().isSuccess) { /* vide les touches d'avant */ }
                phase = LessonPhase.LISTEN
                delay(LESSON_LEAD_MS)
                demo(stepLen, demoFrom)
                demoFrom = 0
                played = resumeAt; resumeAt = 0
                phase = LessonPhase.TURN
            }
            needDemo = true
            when (events.receive()) {
                EV_SUCCESS -> {
                    if (paidLen != stepLen) { paidLen = stepLen; pay(Rewards.phrase(age)) }
                    if (stepLen >= n) {
                        newSong = "${inst.key}:${song.id}" !in Settings.learnedSongs()
                        pay(Rewards.song(song.level, first = newSong))
                        phase = LessonPhase.DONE
                        Settings.markLearned(inst.key, song.id)
                        Haptics.success(context)
                        delay(350)
                        SoundEngine.playFanfare()
                        return@LaunchedEffect
                    }
                    phase = LessonPhase.GOOD
                    Haptics.success(context)
                    delay(300)
                    SoundEngine.playVictory()
                    delay(LESSON_GOOD_MS)
                    demoFrom = stepLen
                    stepLen = song.phraseEnds[song.phraseOf(stepLen)]
                }
                EV_MISTAKE -> {
                    // pas de réécoute automatique : on attend la bonne note (ou qu'il demande à réécouter)
                    delay(260)
                    SoundEngine.playError()
                    needDemo = false
                }
                else -> { /* réécouter : on rejoue la même étape */ }
            }
        }
    }

    // version de développement : l'état de la leçon dans le journal (robots de test sur émulateur)
    if (com.goodbrainrot.app.BuildConfig.DEBUG) {
        LaunchedEffect(phase, stepLen) { android.util.Log.d("GbrLearn", "phase=$phase step=$stepLen") }
    }

    /** Une touche de l'enfant ; vrai si elle compte (sinon l'instrument reste muet). */
    fun press(midi: Int): Boolean {
        if (previewJob?.isActive == true) return false
        if (phase != LessonPhase.TURN && phase != LessonPhase.OOPS) return false
        LearnSound.play(inst, midi)
        Haptics.tap(context)
        if (midi == song.notes[played]) {
            played++
            misses = 0
            phase = LessonPhase.TURN
            if (played >= stepLen) {
                phase = LessonPhase.GOOD
                events.trySend(EV_SUCCESS)
            }
        } else {
            misses++
            phase = LessonPhase.OOPS     // rien n'est effacé : on attend la bonne note
            events.trySend(EV_MISTAKE)
        }
        return true
    }

    fun replay() {
        if (phase != LessonPhase.TURN && phase != LessonPhase.OOPS) return
        previewJob?.cancel()
        resumeAt = played            // après l'écoute, il reprend là où il en était
        phase = LessonPhase.LISTEN
        events.trySend(EV_REPLAY)
    }

    /** L'enfant touche une phrase déjà entendue : l'appli rejoue ces notes, son et lumière, puis il reprend au début
     *  de cette phrase (les points d'avant restent pleins, ceux d'après se vident). */
    fun previewGroup(g: Int) {
        if (phase != LessonPhase.TURN && phase != LessonPhase.OOPS) return
        val from = song.phraseStart(g)
        if (from >= stepLen) return
        val to = song.phraseEnds[g]
        previewJob?.cancel()
        played = from; misses = 0
        phase = LessonPhase.TURN
        previewJob = scope.launch {
            var cur = -1
            try {
                for (i in from until to) {
                    val gap = (song.noteMs(i) * 11 / 10).coerceIn(LESSON_NOTE_MIN_MS, LESSON_NOTE_MAX_MS)
                    val lit = min(LESSON_LIT_MS, gap * 8 / 10)
                    val m = song.notes[i]
                    previewNote = i
                    LearnSound.play(inst, m)
                    showNote(m); cur = m
                    delay(lit)
                    hideNote(m); cur = -1
                    delay(if (i < to - 1) gap - lit else 120L)
                }
            } finally {
                if (cur >= 0) hideNote(cur)
                previewNote = -1
            }
        }
    }

    fun restart() {
        stepLen = song.phraseEnds[0]; played = 0; resumeAt = 0; misses = 0; earned = 0; paidLen = 0
        phase = LessonPhase.LISTEN
        run++
    }

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    DarkEdges(inst == LearnInstrument.XYLOPHONE)
    Box(modifier = Modifier.fillMaxSize()) {
        if (inst == LearnInstrument.XYLOPHONE) XyloBackdrop(xfx, real, Modifier.bleed().fillMaxSize().clipToBounds())
        else PaperScenery(MenuTheme.MUSIC) {}
        Column(modifier = Modifier.fillMaxSize()) {
            val status: @Composable (Modifier) -> Unit = { m ->
                LessonStatus(phase, song, stepLen, played, previewNote, m, phraseCoins = Rewards.phrase(age), onGroup = { previewGroup(it) }, onReplayAll = { replay() })
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BackButton(onBack = { SoundEngine.stopAll(); onBack() })
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .then(if (landscape) Modifier.widthIn(max = 280.dp) else Modifier.weight(1f))
                        .heightIn(min = 40.dp)
                        .menuGlass(14.dp)
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(song.titleRes), fontSize = 18.sp, lineHeight = 20.sp,
                        fontWeight = FontWeight.ExtraBold, color = InkColor, maxLines = 2, textAlign = TextAlign.Center
                    )
                }
                if (landscape) status(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 6.dp))
                val replayLabel = stringResource(R.string.learn_replay)
                GlassButton(
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .alpha(if (phase == LessonPhase.TURN || phase == LessonPhase.OOPS) 1f else 0.45f)
                        .semantics { contentDescription = replayLabel },
                    onClick = { replay() }
                ) { ReplayIcon(InkColor.copy(alpha = 0.9f), Modifier.size(24.dp)) }
            }
            val pianoPortrait = !landscape && inst == LearnInstrument.PIANO
            if (pianoPortrait) {
                // piano debout : la consigne occupe le haut, le clavier (≈ 62 %) est posé en bas, face à l'enfant
                Box(modifier = Modifier.fillMaxWidth().weight(0.38f), contentAlignment = Alignment.Center) {
                    LessonStatus(phase, song, stepLen, played, previewNote, Modifier.fillMaxWidth().padding(horizontal = 18.dp), big = true, phraseCoins = Rewards.phrase(age), onGroup = { previewGroup(it) }, onReplayAll = { replay() })
                }
            } else if (!landscape) {
                status(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 6.dp))
            }

            Box(modifier = if (pianoPortrait) Modifier.fillMaxWidth().weight(0.62f) else Modifier.fillMaxSize()) {
                val loading = phase == LessonPhase.LOADING
                // coup de pouce : la note attendue, seulement après deux erreurs et quand c'est à l'enfant
                val hint = if (misses >= HINT_AFTER && phase == LessonPhase.OOPS && previewNote < 0) song.notes[played] else -1
                if (inst == LearnInstrument.XYLOPHONE) {
                    XyloLessonInstrument(xfx, real, hint, onPress = { press(it) }, modifier = Modifier.fillMaxSize().alpha(if (loading) 0.4f else 1f))
                } else {
                    LessonKeyboard(
                        whites = whites, demoLit = demoLit, hint = hint, onPress = { press(it) },
                        modifier = Modifier.fillMaxSize().alpha(if (loading) 0.4f else 1f)
                    )
                }
                if (loading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            }
        }
        if (phase == LessonPhase.DONE) {
            LessonEndOverlay(inst, song, earned, newSong, onRestart = { restart() }, onBack = onBack, onOpenReward = onOpenReward, onStage = onStage)
        }
    }
}

/**
 * Où en est l'enfant : la consigne (Écoute… / À toi ! / Bravo ! / Oups !) et un point par note du morceau,
 * par phrase chantée. Les points de l'étape en cours sont blancs et se remplissent à chaque note juste (ou jouée
 * par l'appli) ; ceux des étapes suivantes restent pâles. Chaque groupe déjà entendu est entouré et se touche :
 * il rejoue ses notes (le point de la note jouée s'illumine). Après une erreur, un bouton « Tout réécouter ».
 */
@Composable
private fun LessonStatus(
    phase: LessonPhase, song: LearnSong, stepLen: Int, played: Int, previewNote: Int, modifier: Modifier, big: Boolean = false, phraseCoins: Int,
    onGroup: (Int) -> Unit, onReplayAll: () -> Unit
) {
    val text = when (phase) {
        LessonPhase.LOADING, LessonPhase.LISTEN -> stringResource(R.string.learn_phase_listen)
        LessonPhase.TURN -> stringResource(R.string.learn_phase_turn)
        LessonPhase.GOOD, LessonPhase.DONE -> stringResource(R.string.learn_phase_good)
        LessonPhase.OOPS -> stringResource(R.string.learn_phase_oops)
    }
    val accent = when (phase) {
        LessonPhase.TURN -> Color(0xFFE2659A)
        LessonPhase.GOOD, LessonPhase.DONE -> LearnDoneGreen
        LessonPhase.OOPS -> Color(0xFFF08C1A)
        else -> Color(0xFF6C7BD9)
    }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(phase) {
        if (phase == LessonPhase.TURN || phase == LessonPhase.GOOD || phase == LessonPhase.OOPS) {
            pop.snapTo(0.86f)
            pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 420f))
        }
    }
    val n = song.size
    val canTap = phase == LessonPhase.TURN || phase == LessonPhase.OOPS
    val tapGroups = if (canTap) song.phraseOf(stepLen - 1) + 1 else 0
    val maxCellDp = if (big) 24 else 16
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.menuGlass(if (big) 22.dp else 16.dp).padding(horizontal = 12.dp, vertical = if (big) 14.dp else 6.dp)
    ) {
        // ligne de consigne de hauteur fixe : le bouton « Tout réécouter » s'y glisse après une erreur, sans rien décaler
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().height(if (big) 48.dp else 36.dp)
        ) {
            Text(
                text = text, fontSize = if (big) 30.sp else 19.sp, lineHeight = if (big) 33.sp else 21.sp, fontWeight = FontWeight.ExtraBold, color = lerp(accent, InkColor, 0.25f),
                maxLines = 1, textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            )
            // une phrase de plus : ses pièces, juste à côté du « Bravo ! »
            if (phase == LessonPhase.GOOD) Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(start = 12.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            ) {
                Canvas(Modifier.size(if (big) 28.dp else 21.dp)) { goldCoin(center, size.width * 0.48f) }
                Text("+$phraseCoins", color = CoinInk, fontWeight = FontWeight.ExtraBold, fontSize = if (big) 24.sp else 17.sp, maxLines = 1)
            }
            if (phase == LessonPhase.OOPS) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFFF08C1A))
                        .clickable { onReplayAll() }
                        .fillMaxHeight()
                        .padding(horizontal = 14.dp)
                ) {
                    ReplayIcon(Color.White, Modifier.size(if (big) 24.dp else 19.dp))
                    Text(
                        text = stringResource(R.string.learn_replay_all), color = Color.White, fontWeight = FontWeight.ExtraBold,
                        fontSize = if (big) 19.sp else 15.sp, maxLines = 1, modifier = Modifier.padding(start = 7.dp)
                    )
                }
            }
        }
        val filled = if (phase == LessonPhase.GOOD || phase == LessonPhase.DONE) stepLen else played
        val previewGroupIdx = if (previewNote >= 0) song.phraseOf(previewNote) else -1
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(if (big) 46.dp else 34.dp)
                .pointerInput(tapGroups, n) {
                    if (tapGroups == 0) return@pointerInput
                    detectTapGestures { pos ->
                        val g = dotGeo(size.width.toFloat(), song, maxCellDp.dp.toPx())
                        for (k in 0 until tapGroups) {
                            val (l, r) = g.groupSpan(k)
                            val pad = g.cell * 0.35f
                            if (pos.x >= l - pad && pos.x <= r + pad) { onGroup(k); break }
                        }
                    }
                }
        ) {
            val g = dotGeo(size.width, song, maxCellDp.dp.toPx())
            val r = min(g.cell * 0.36f, 9.dp.toPx())
            val cy = size.height / 2f
            // les groupes déjà entendus : une pastille encadrée, plus vive quand elle rejoue
            for (k in 0 until tapGroups) {
                val (l, rr) = g.groupSpan(k)
                val on = k == previewGroupIdx
                val h = r * 2f + g.cell * 0.5f
                val tl = Offset(l, cy - h / 2f)
                val sz = Size(rr - l, h)
                if (on) drawRoundRect(accent.copy(alpha = 0.22f), tl - Offset(3.dp.toPx(), 3.dp.toPx()), Size(sz.width + 6.dp.toPx(), sz.height + 6.dp.toPx()), CornerRadius(h))
                drawRoundRect(accent.copy(alpha = if (on) 0.30f else 0.13f), tl, sz, CornerRadius(h / 2f))
                drawRoundRect(accent.copy(alpha = if (on) 0.95f else 0.55f), tl, sz, CornerRadius(h / 2f), style = Stroke((if (on) 2f else 1.3f).dp.toPx()))
            }
            for (i in 0 until n) {
                val c = Offset(g.x(i), cy)
                when {
                    i == previewNote -> {
                        drawCircle(Color(0xFFFFE27A).copy(alpha = 0.55f), r * 2.0f, c)
                        drawCircle(Color(0xFFFFD84D), r * 1.25f, c)
                        drawCircle(accent, r * 1.25f, c, style = Stroke(1.6.dp.toPx()))
                    }
                    i < filled -> drawCircle(accent, r, c)
                    i < stepLen -> {
                        drawCircle(Color.White, r, c)
                        drawCircle(accent.copy(alpha = 0.8f), r - 0.7.dp.toPx(), c, style = Stroke(1.4.dp.toPx()))
                    }
                    else -> drawCircle(InkColor.copy(alpha = 0.18f), r * 0.72f, c)
                }
            }
        }
    }
}

/** Battement lent (0..1) de la touche à trouver. */
@Composable
private fun hintPulse(): androidx.compose.runtime.State<Float> =
    androidx.compose.animation.core.rememberInfiniteTransition(label = "hint").animateFloat(
        initialValue = 0.25f, targetValue = 1f, label = "hint",
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(650), androidx.compose.animation.core.RepeatMode.Reverse
        )
    )

/** Lueur dorée de la touche à trouver : voile clair et liseré qui respirent. */
private fun DrawScope.drawHint(at: Offset, size: Size, corner: Float, k: Float) {
    drawRoundRect(Color(0xFFFFE27A).copy(alpha = 0.18f + 0.42f * k), at, size, CornerRadius(corner))
    drawRoundRect(Color.White.copy(alpha = 0.55f + 0.45f * k), at, size, CornerRadius(corner), style = Stroke((3f + 3f * k).dp.toPx()))
}

/** Position des points : un petit écart entre les phrases ; le tout centré. */
private class DotGeo(val cell: Float, val start: Float, val song: LearnSong) {
    fun x(i: Int): Float = start + i * cell + song.phraseOf(i) * cell * 0.7f
    /** Bords gauche/droit de la pastille de la phrase [k]. */
    fun groupSpan(k: Int): Pair<Float, Float> {
        val ext = cell * 0.62f
        return Pair(x(song.phraseStart(k)) - ext, x(song.phraseEnds[k] - 1) + ext)
    }
}

private fun dotGeo(width: Float, song: LearnSong, maxCell: Float): DotGeo {
    val units = song.size + (song.phraseEnds.size - 1) * 0.7f
    val cell = min(width / units, maxCell)
    return DotGeo(cell, (width - cell * units) / 2f + cell / 2f, song)
}

/** Le xylophone de la leçon : mêmes lames et mêmes effets que l'écran libre, une note par toucher (pas de glissando). */
@Composable
internal fun XyloLessonInstrument(fx: XyloFx, real: Boolean, hint: Int, onPress: (Int) -> Boolean, modifier: Modifier) {
    Box(
        modifier = modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                val down = HashMap<Long, Int>()
                while (true) {
                    val event = awaitPointerEvent()
                    fx.layout(size.width.toFloat(), size.height.toFloat(), density)
                    for (c in event.changes) {
                        val id = c.id.value
                        if (c.pressed && !c.previousPressed) {
                            val b = fx.lay.barAt(c.position.x, c.position.y)
                            if (onPress(whiteIndexToMidi(whiteIndex(60) + b))) {
                                fx.strike(b, c.position.x, c.position.y, slide = false, finger = 0)
                                down[id] = b
                            }
                        } else if (!c.pressed) {
                            down.remove(id)?.let { fx.release(it) }
                        }
                    }
                }
            }
        }
    ) {
        XyloInstrument(fx, real, Modifier.fillMaxSize())
        if (hint >= 0) {
            val pulse = hintPulse()
            Canvas(Modifier.fillMaxSize()) {
                val b = xyloBar(hint); val lay = fx.lay
                if (lay.cw > 0f && b in 0 until XY_BARS) {
                    val u0 = lay.left[b]; val u1 = u0 + lay.bw; val v0 = lay.top[b]; val v1 = v0 + lay.len[b]
                    val x0 = min(lay.toX(u0, v0), lay.toX(u1, v1)); val x1 = maxOf(lay.toX(u0, v0), lay.toX(u1, v1))
                    val y0 = min(lay.toY(u0, v0), lay.toY(u1, v1)); val y1 = maxOf(lay.toY(u0, v0), lay.toY(u1, v1))
                    drawHint(Offset(x0, y0), Size(x1 - x0, y1 - y0), 18.dp.toPx(), pulse.value)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Clavier de la leçon : un vrai clavier (blanches et noires) limité aux touches utiles du morceau
// ---------------------------------------------------------------------------------------------

private const val KB_BLACK_H = 0.60f
private const val KB_BLACK_W = 0.58f

private class KbGeom(val left: Float, val top: Float, val width: Float, val height: Float, val count: Int) {
    val wkw get() = width / count
}

private fun kbGeom(w: Float, h: Float, count: Int, density: Float, landscape: Boolean): KbGeom {
    if (!landscape) {
        // debout : le clavier remplit toute sa zone (le bas de l'écran), touches aussi larges que possible
        val side = 6f * density
        val top = 8f * density
        return KbGeom(side, top, w - side * 2f, h - top - 14f * density, count)
    }
    val pad = 12f * density
    val kw = w - pad * 2f
    val kh = min(h - pad * 2f, kw / count * 4.6f)   // hauteur d'une blanche ≈ 4,6 × sa largeur
    return KbGeom(pad, (h - kh) / 2f, kw, kh, count)
}

private fun blackAfterWhite(w: Int): Boolean = (w % 7).let { it == 0 || it == 1 || it == 3 || it == 4 || it == 5 }

/** Touche sous le point (note MIDI), noires d'abord. */
private fun kbKeyAt(g: KbGeom, whites: IntRange, x: Float, y: Float): Int {
    val wkw = g.wkw
    val lx = x - g.left
    if (y - g.top < g.height * KB_BLACK_H) {
        val bw = wkw * KB_BLACK_W
        for (j in 0 until g.count - 1) {
            val w = whites.first + j
            if (!blackAfterWhite(w)) continue
            val cx = (j + 1) * wkw
            if (lx >= cx - bw / 2f && lx <= cx + bw / 2f) return whiteIndexToMidi(w) + 1
        }
    }
    val j = (lx / wkw).toInt().coerceIn(0, g.count - 1)
    return whiteIndexToMidi(whites.first + j)
}

@Composable
internal fun LessonKeyboard(whites: IntRange, demoLit: Set<Int>, hint: Int, onPress: (Int) -> Boolean, modifier: Modifier) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var held by remember { mutableStateOf(emptyMap<Long, Int>()) }
    val pulse = if (hint >= 0) hintPulse() else null
    val count = whites.last - whites.first + 1
    Canvas(
        modifier = modifier.pointerInput(whites, landscape) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val g = kbGeom(size.width.toFloat(), size.height.toFloat(), count, density, landscape)
                    for (c in event.changes) {
                        val id = c.id.value
                        if (c.pressed && !c.previousPressed) {
                            val m = kbKeyAt(g, whites, c.position.x, c.position.y)
                            if (onPress(m)) held = held + (id to m)
                        } else if (!c.pressed && held.containsKey(id)) {
                            held = held - id
                        }
                    }
                }
            }
        }
    ) {
        val g = kbGeom(size.width, size.height, count, density, landscape)
        val lit = demoLit + held.values
        val wkw = g.wkw
        val gap = 1.4.dp.toPx()
        val felt = 4.dp.toPx()
        val r = min(wkw * 0.14f, 8.dp.toPx())
        // écrin sombre, comme le clavier classique
        drawRoundRect(Color(0xFF2A2230), Offset(g.left - 6.dp.toPx(), g.top - 6.dp.toPx()),
            Size(g.width + 12.dp.toPx(), g.height + 12.dp.toPx()), CornerRadius(14.dp.toPx()))
        for (j in 0 until count) {
            val w = whites.first + j
            val midi = whiteIndexToMidi(w)
            val on = midi in lit
            val note = rainbowNoteColor(w)
            val top = if (on) lerp(Color.White, note, 0.45f) else Color.White
            val bottom = if (on) lerp(Color.White, note, 0.75f) else Color(0xFFEDE9E1)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(top, bottom), startY = g.top, endY = g.top + g.height),
                topLeft = Offset(g.left + j * wkw + gap, g.top + felt), size = Size(wkw - gap * 2f, g.height - felt),
                cornerRadius = CornerRadius(r, r)
            )
            // repère des do (framboise pour le do du milieu), comme sur le piano de l'appli
            if (w % 7 == 0) {
                drawCircle(
                    color = if (midi == 60) rainbowNoteColor(0) else Color(0x55000000),
                    radius = min(wkw * 0.11f, 6.dp.toPx()),
                    center = Offset(g.left + j * wkw + wkw / 2f, g.top + g.height - min(wkw * 0.34f, 20.dp.toPx()))
                )
            }
        }
        if (hint >= 0 && whiteIndex(hint) >= 0) {
            val j = whiteIndex(hint) - whites.first
            // sous les touches noires : la lueur ne garde que la partie visible de la touche blanche
            drawHint(Offset(g.left + j * wkw + gap, g.top + felt), Size(wkw - gap * 2f, g.height - felt), r, pulse?.value ?: 0f)
        }
        drawRect(Color(0xFFB23A48), Offset(g.left, g.top), Size(g.width, felt))
        val bw = wkw * KB_BLACK_W
        val bh = g.height * KB_BLACK_H
        for (j in 0 until count - 1) {
            val w = whites.first + j
            if (!blackAfterWhite(w)) continue
            val midi = whiteIndexToMidi(w) + 1
            drawLessonBlackKey(g.left + (j + 1) * wkw - bw / 2f, g.top, bw, bh, midi in lit)
            if (midi == hint) drawHint(Offset(g.left + (j + 1) * wkw - bw / 2f, g.top), Size(bw, bh), r, pulse?.value ?: 0f)
        }
    }
}

private fun DrawScope.drawLessonBlackKey(left: Float, top: Float, w: Float, height: Float, on: Boolean) {
    val r = min(w * 0.22f, 5.dp.toPx())
    val h = if (on) height * 0.985f else height
    drawRoundRect(Color(0x55000000), Offset(left - 1.dp.toPx(), top), Size(w + 2.dp.toPx(), h + 2.dp.toPx()), CornerRadius(r, r))
    drawRoundRect(
        brush = Brush.verticalGradient(
            if (on) listOf(Color(0xFFF08AB8), Color(0xFFC2457E)) else listOf(Color(0xFF3A3540), Color(0xFF121014)),
            startY = top, endY = top + h
        ),
        topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(r, r)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = if (on) 0.25f else 0.20f),
        topLeft = Offset(left + w * 0.16f, top + h * 0.05f), size = Size(w * 0.68f, h * 0.62f),
        cornerRadius = CornerRadius(r * 0.7f, r * 0.7f)
    )
}

// ---------------------------------------------------------------------------------------------
// Fin de la leçon
// ---------------------------------------------------------------------------------------------

/**
 * Morceau joué en entier : étoiles, carte du morceau, gros bouton Rejouer, le tout sur un panneau qui masque
 * l'instrument. Les confettis (dessinés, jamais d'emoji) tombent DERRIÈRE le panneau : aucun texte n'est couvert.
 */
@Composable
private fun LessonEndOverlay(
    inst: LearnInstrument, song: LearnSong, earned: Int, newSong: Boolean, onRestart: () -> Unit, onBack: () -> Unit, onOpenReward: (String) -> Unit, onStage: () -> Unit
) {
    val title = stringResource(song.titleRes)
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - earned, now) } }
    val party = remember { RewardParty(earned, goal, if (newSong) listOf(songSticker(song)) else emptyList(), Party.BIG) }
    RunRewardParty(party, 450L)
    // le coffre s'ouvre à la place des étoiles et du titre, qui bondissent quand il s'en va
    val scale = remember { Animatable(0f) }
    // « Jouer sur scène » : l'orchestre s'accorde pendant que l'enfant regarde ses étoiles
    val app = LocalContext.current
    if (CONCERT_OPEN) LaunchedEffect(Unit) { com.goodbrainrot.app.ui.concert.ConcertAudio.warm(app, listOf(inst to song)) }
    LaunchedEffect(party.done) {
        if (party.done) scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB3000000))
            .clickableNoRipple { },
        contentAlignment = Alignment.Center
    ) {
        val small = maxHeight < 440.dp
        val room = maxHeight
        LessonConfetti(Modifier.fillMaxSize())
        val card: @Composable (Modifier) -> Unit = { m -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = m
                .clip(RoundedCornerShape(30.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF453A6E), Color(0xFF2B2348))))
                .padding(horizontal = 18.dp, vertical = if (small) 10.dp else 18.dp)
        ) {
            Column(Modifier.fillMaxWidth().partyStage(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale.value; scaleY = scale.value
                    rotationZ = (1f - scale.value) * -20f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                }
            ) {
                for (k in 0 until 3) {
                    ShapeView(
                        kind = ShapeKind.STAR, color = Color(0xFFFFC93D), backgroundColor = Color.Transparent,
                        modifier = Modifier.size(if (small) (if (k == 1) 44.dp else 36.dp) else (if (k == 1) 96.dp else 76.dp))
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(top = if (small) 6.dp else 18.dp)
                    .fillMaxWidth()
                    .graphicsLayer { val k = 0.7f + 0.3f * scale.value; scaleX = k; scaleY = k; alpha = scale.value.coerceIn(0f, 1f) }
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White)
                    .padding(horizontal = 18.dp, vertical = if (small) 5.dp else 12.dp)
            ) {
                Text(
                    text = title, fontSize = 24.sp, lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold,
                    color = InkColor, textAlign = TextAlign.Center, maxLines = 2
                )
                Text(
                    text = stringResource(R.string.learn_done), fontSize = 16.sp, lineHeight = 19.sp,
                    fontWeight = FontWeight.Bold, color = InkColor.copy(alpha = 0.7f), textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            }
            RewardStrip(
                party,
                modifier = Modifier.padding(top = if (small) 7.dp else 16.dp).fillMaxWidth(), height = if (small) 52.dp else 64.dp,
                onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album(albumPageOf(inst))) }
            )
            // le morceau su se joue sur scène, avec l'orchestre ; ou bien on refait la leçon
            Row(modifier = Modifier.padding(top = if (small) 7.dp else 16.dp).fillMaxWidth().partyKeep(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (stage in if (CONCERT_OPEN) listOf(true, false) else listOf(false)) Box(
                    modifier = Modifier
                        .weight(if (stage) 1.35f else 1f)
                        .height(if (small) 48.dp else 64.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .background(if (stage) Color(0xFFE4506A) else LearnDoneGreen)
                        .clickable { if (stage) onStage() else onRestart() }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    QuizText(stringResource(if (stage) R.string.concert_play else R.string.replay), maxSp = 22f, minSp = 9f, maxLines = 2, color = Color.White)
                }
            }
        } }
        // la mascotte, debout sur le bord du panneau ; à sa gauche quand la hauteur manque
        val mascot: @Composable (Dp) -> Unit = { s -> CheerMascot(s, Mascot.Act.CHEER, MascotLines.SONG, at = 500L, sayAt = 1900L) }
        if (maxWidth > maxHeight) Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            mascot(if (small) 128.dp else 190.dp)
            card(Modifier.widthIn(max = 460.dp).weight(1f, fill = false).fillMaxWidth())
        } else Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            mascot(if (room < 700.dp) 104.dp else 148.dp)
            card(Modifier.widthIn(max = 460.dp).fillMaxWidth())
        }
        BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
    }
}

private val ConfettiColors = longArrayOf(0xFFFF5A7A, 0xFFFFC93D, 0xFF4FC3F7, 0xFF7ED957, 0xFFB388FF, 0xFFFF9F43, 0xFFFFFFFF)
private const val CONFETTI_N = 90

/** Pluie de confettis dessinés (rectangles qui tournoient, ronds, losanges), en trois vagues, puis plus rien. */
@Composable
private fun LessonConfetti(modifier: Modifier) {
    var t by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        val t0 = androidx.compose.runtime.withFrameNanos { it }
        while (t < 6.5f) {
            androidx.compose.runtime.withFrameNanos { t = (it - t0) / 1e9f }
        }
    }
    val parts = remember {
        val r = java.util.Random(7)
        Array(CONFETTI_N) { i ->
            floatArrayOf(
                r.nextFloat(),                       // 0 x de départ (fraction de largeur)
                (i % 3) * 0.75f + r.nextFloat() * 0.9f, // 1 départ (s) : trois vagues
                2.4f + r.nextFloat() * 1.6f,         // 2 durée de chute (s)
                r.nextFloat() * 6.28f,               // 3 phase du balancement
                0.8f + r.nextFloat() * 1.4f,         // 4 fréquence du balancement
                r.nextInt(ConfettiColors.size).toFloat(), // 5 couleur
                r.nextInt(3).toFloat(),              // 6 forme
                5f + r.nextFloat() * 4f,             // 7 taille (dp)
                (r.nextFloat() - 0.5f) * 14f,        // 8 vitesse de rotation
            )
        }
    }
    Canvas(modifier) {
        val d = density
        for (p in parts) {
            val age = t - p[1]
            if (age < 0f || age > p[2]) continue
            val k = age / p[2]
            val x = p[0] * size.width + kotlin.math.sin(p[3] + age * p[4] * 3f) * 22f * d
            val y = -20f * d + k * (size.height + 40f * d)
            val a = if (k > 0.85f) (1f - k) / 0.15f else 1f
            val col = Color(ConfettiColors[p[5].toInt()])
            val sz = p[7] * d
            val rot = p[3] * 57f + age * p[8] * 57f
            rotate(rot, Offset(x, y)) {
                when (p[6].toInt()) {
                    0 -> {
                        val flip = kotlin.math.abs(kotlin.math.cos(age * p[8] * 0.7f)).coerceAtLeast(0.2f)
                        drawRect(col, Offset(x - sz * 0.5f, y - sz * flip), Size(sz, sz * 2f * flip), alpha = a)
                    }
                    1 -> drawCircle(col, sz * 0.6f, Offset(x, y), alpha = a)
                    else -> {
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(x, y - sz); lineTo(x + sz * 0.7f, y); lineTo(x, y + sz); lineTo(x - sz * 0.7f, y); close()
                        }
                        drawPath(path, col, alpha = a)
                    }
                }
            }
        }
    }
}
