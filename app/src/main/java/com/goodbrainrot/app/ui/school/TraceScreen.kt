package com.goodbrainrot.app.ui.school

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.Alphabets
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.COUNT_SUBJECTS
import com.goodbrainrot.app.ui.CoinInk
import com.goodbrainrot.app.ui.CountStage
import com.goodbrainrot.app.ui.QuizDisplay
import com.goodbrainrot.app.ui.QuizFont
import com.goodbrainrot.app.ui.QuizGold
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizItem
import com.goodbrainrot.app.ui.QuizScenery
import com.goodbrainrot.app.ui.QuizSpeaker
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.QuizTileContent
import com.goodbrainrot.app.ui.goldCoin
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.CutPaper
import com.goodbrainrot.app.ui.QuizPaper
import com.goodbrainrot.app.ui.quizStar
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ===========================================================================
// « Trace ! » : un tableau des lettres et des chiffres, puis la feuille où on les trace (TracePaper). Ce qui a déjà été
// tracé reste allumé dans le tableau. Une lettre finie danse, dit son nom, et montre un mot où on l'entend.
// ===========================================================================

/** Ce que l'enfant a déjà tracé : « A », « a », « 7 »… */
internal object Traced {
    private const val KEY = "trace_done"
    fun all(): Set<String> = ChildData.set(KEY)
    fun add(glyph: String) = ChildData.put(KEY to all() + glyph)
}

internal fun alphabet(): List<String> = Alphabets.forLanguage(Tts.currentLocale().language)
private fun small(letter: String) = letter.lowercase()

/** L'autocollant d'une lettre : sa capitale et sa petite, comme on vient de les tracer. */
internal fun tracedItem(letter: String): QuizItem = QuizItem("t$letter", letter, QuizDisplay.Drawn { m ->
    val name = if (letter[0].isDigit()) letter else letter + small(letter)
    Canvas(m.semantics { contentDescription = name }) {
        if (letter[0].isDigit()) Glyphs.of(letter)?.let { flatGlyph(it, Rect(Offset.Zero, size), true) }
        else {
            Glyphs.of(letter)?.let { flatGlyph(it, Rect(0f, size.height * 0.10f, size.width * 0.56f, size.height * 0.82f), true, margin = 8f) }
            Glyphs.of(small(letter))?.let { flatGlyph(it, Rect(size.width * 0.50f, size.height * 0.24f, size.width, size.height * 1.0f), true, margin = 8f) }
        }
    }
})

@Composable
internal fun TraceScreen(onBack: () -> Unit) {
    val letters = remember { alphabet() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val pages = remember(letters) { listOf(letters, letters.map { small(it) }, (0..9).map { "$it" }) }
    DisposableEffect(Unit) { SoundEngine.warmJingles(); onDispose { Tts.stop() } }
    val leave = { Tts.stop(); open = null }
    // (la page rouverte peut dater d'un autre alphabet, si la langue vient de changer)
    val now = open?.takeIf { it in pages[tab] }
    BackHandler(enabled = now != null) { leave() }

    QuizScenery(if (tab == 2) QuizType.NUMBER else QuizType.LETTER) {
        if (now == null) Board(pages, tab, { tab = it }, { open = it }, onBack)
        else {
            val page = pages[tab]
            key(now) {
                Tracing(now, onBack = { leave() }, onNext = { open = page[(page.indexOf(now) + 1) % page.size] },
                    onCase = if (tab == 2) null else ({ val i = page.indexOf(now); tab = 1 - tab; open = pages[tab][i] }))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Le tableau
// ---------------------------------------------------------------------------

@Composable
private fun Board(pages: List<List<String>>, tab: Int, onTab: (Int) -> Unit, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val done = remember { Traced.all() }
    Column(Modifier.fillMaxSize().padding(start = 6.dp, end = 14.dp, top = 4.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BackButton(onBack = onBack)
            Row(Modifier.weight(1f).widthIn(max = 460.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pages.forEachIndexed { i, p ->
                    val on = i == tab
                    val name = if (i == 2) "123" else p.take(3).joinToString("")
                    Box(
                        Modifier.weight(1f).height(48.dp).menuGlass(16.dp).then(if (on) Modifier.background(QuizGold) else Modifier)
                            .clickable(role = Role.Tab) { onTab(i) },
                        contentAlignment = Alignment.Center
                    ) { QuizText(name, maxSp = 22f, modifier = Modifier.padding(horizontal = 6.dp)) }
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(start = 8.dp, top = 10.dp), contentAlignment = Alignment.Center) {
            val page = pages[tab]
            val gap = if (page.size > 12) 7.dp else 12.dp
            val (cols, w, h) = remember(page.size, maxWidth, maxHeight) { bestGrid(page.size, maxWidth.value - 2 * EDGE.value, maxHeight.value - 2 * EDGE.value, gap.value, 0.92f, 150f, 3) }
            key(tab) {
                // une fois posé, le tableau est gardé comme une image : il ne coûte plus rien pendant que le décor bouge
                Column(Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.padding(EDGE), verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
                    page.chunked(cols).forEachIndexed { r, row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            row.forEachIndexed { c, g -> Cell(g, r * cols + c, g in done, Modifier.size(w.dp, h.dp)) { onOpen(g) } }
                        }
                    }
                }
            }
        }
    }
}

/** La place des coins penchés et des ombres autour du tableau. */
private val EDGE = 5.dp

/** Papier découpé à l'ombre nette, bien moins coûteuse qu'une ombre floue : tout l'alphabet est affiché à la fois. */
@Composable
private fun Modifier.flatPaper(seed: Int, radius: Dp): Modifier {
    val shape = remember(seed, radius) { CutPaper(seed, radius) }
    return drawWithCache {
        val o = shape.createOutline(size, layoutDirection, this); val d = 1.dp.toPx()
        onDrawBehind {
            translate(0f, 2.6f * d) { drawOutline(o, Color(0x1F3C2814)) }
            translate(0f, 1.2f * d) { drawOutline(o, Color(0x263C2814)) }
            drawOutline(o, QuizPaper)
        }
    }
}

@Composable
private fun Cell(g: String, index: Int, done: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.90f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "cell")
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(14L * index); appear.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 320f)) }
    val glyph = remember(g) { Glyphs.of(g) } ?: return
    Box(
        modifier.graphicsLayer { val s = press * (0.5f + 0.5f * appear.value); scaleX = s; scaleY = s; alpha = appear.value.coerceIn(0f, 1f); rotationZ = if (index % 2 == 0) -1.2f else 1.2f }
            .clickable(interaction, null, role = Role.Button, onClick = onClick).semantics { contentDescription = g }
            .flatPaper(index * 5 + 2, 15.dp).padding(4.dp).clip(RoundedCornerShape(11.dp)).background(if (done) ChoiceTints[index % ChoiceTints.size] else Color.Transparent)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            flatGlyph(glyph, Rect(Offset.Zero, size), done, margin = 14f)
            if (done) quizStar(Offset(size.width * 0.87f, size.height * 0.13f), size.minDimension * 0.12f, true)
        }
    }
}

// ---------------------------------------------------------------------------
// Tracer une lettre
// ---------------------------------------------------------------------------

@Composable
private fun Tracing(text: String, onBack: () -> Unit, onNext: () -> Unit, onCase: (() -> Unit)?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val glyph = remember { Glyphs.of(text) } ?: run { LaunchedEffect(Unit) { onNext() }; return }
    val digit = text[0].isDigit()
    // qui sortira de la lettre : un être au hasard parmi ceux de cette lettre, prêt avant que le doigt ait fini
    var living by remember { mutableStateOf<Living?>(null) }
    val lang = Tts.currentLocale().language
    var word by remember { mutableStateOf(if (digit) null else LetterWords.forLetter(context, lang, text.uppercase()).randomOrNull()) }
    var turn by remember { mutableIntStateOf(0) }
    LaunchedEffect(turn) {
        if (digit) return@LaunchedEffect
        val all = Alive.of(lang, text.uppercase()) { LetterWords.item(context, it)?.spoken }
        val next = (all.filter { it.key != living?.being?.key }.ifEmpty { all }).randomOrNull() ?: return@LaunchedEffect
        LetterWords.item(context, next.key)?.let { w -> Contours.load(context, next, w) }?.let { living = it; word = it.word }
    }
    val subject = remember { COUNT_SUBJECTS.random() }
    val tracer = remember(turn) { Tracer(glyph) }
    var finished by remember(turn) { mutableStateOf(false) }
    var shown by remember(turn) { mutableStateOf(false) }       // le mot, ou les objets à compter, sont là
    var counted by remember(turn) { mutableIntStateOf(0) }
    var pulse by remember { mutableIntStateOf(0) }
    var gain by remember { mutableIntStateOf(0) }
    var sticker by remember { mutableStateOf<QuizItem?>(null) }
    val settle = remember(turn) { Animatable(0f) }
    val party = remember { arrayOfNulls<Job>(1) }
    val beside = word != null || digit && text != "0"

    DisposableEffect(Unit) { onDispose { Alive.hush() } }
    fun sayAll() {
        party[0]?.cancel(); pulse++
        party[0] = scope.launch {
            Tts.speakIn(text, Tts.Voice.CARD)
            word?.let { w -> if (finished) { awaitVoice(500, 1800); delay(120); Tts.speak(w.spoken) } }
        }
    }
    LaunchedEffect(turn) { delay(450); if (!finished) { pulse++; Tts.speakIn(text, Tts.Voice.CARD) } }

    fun done() {
        finished = true
        val before = Traced.all(); val first = text !in before
        Traced.add(text)
        val age = Profiles.current().age
        gain = Rewards.answer(age, firstTry = first, newItem = first)
        Settings.addCoins(gain); Profiles.addXp(if (first) 5 else 1)
        // une lettre sait s'écrire en grand ET en petit : elle gagne son autocollant
        val other = if (text == text.lowercase()) text.uppercase() else text.lowercase()
        sticker = if (first && (digit || other in before)) tracedItem(text.uppercase()) else null
        Haptics.success(context); SoundEngine.playMagic()
        party[0]?.cancel()
        party[0] = scope.launch {
            val guest = living
            delay(300); pulse++; Tts.speakIn(text, Tts.Voice.CARD)
            delay((DANCE_S * 1000).toLong() - 300)
            if (guest != null) {
                SoundEngine.playSweep(420.0, 1300.0, 700, 0.22f)
                delay((MORPH_S * 1000).toLong())
                Tts.speak(guest.word.spoken); awaitVoice((HELLO_S * 1000).toLong(), (HELLO_S * 1000).toLong())
                Alive.voice(context, guest.being)
                delay(((guest.being.gait.seconds + BACK_S) * 1000).toLong())
            } else awaitVoice(400, 1500)
            if (!beside) return@launch
            launch { settle.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
            delay(260); shown = true
            delay(380)
            val w = word
            if (w != null) { Alive.hush(); Tts.speak(w.spoken) }
            else for (k in 1..text.toInt()) { counted = k; Tts.speak("$k"); awaitVoice(380, 1200) }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight
        val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(54.dp, 104.dp)
        val sheet: @Composable (Modifier) -> Unit = { m ->
            BoxWithConstraints(m) {
                TracePaper(tracer, living, { settle.value }, Modifier.fillMaxSize(), onDone = ::done)
                val wide = maxWidth > maxHeight
                if (shown) Box(
                    Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter).padding(12.dp)
                        .then(if (wide) Modifier.fillMaxHeight().width(maxWidth * 0.50f) else Modifier.fillMaxWidth().height(maxHeight * 0.50f)),
                    contentAlignment = Alignment.Center
                ) {
                    val w = word
                    if (w != null) WordCard(w, text, Modifier.fillMaxSize()) { sayAll() }
                    else CountStage(subject, text.toInt(), emptyMap(), counted, Modifier.fillMaxSize()) { counted = it + 1; Tts.speak("${it + 1}") }
                }
                if (finished) GainPill(gain, sticker, Modifier.align(Alignment.TopStart).padding(12.dp))
            }
        }
        val case: @Composable () -> Unit = { if (onCase != null) CaseChip(text, unit / 72.dp, onCase) }
        val again = stringResource(R.string.trace_again); val next = stringResource(R.string.trace_next)
        val restart = { party[0]?.cancel(); Tts.stop(); Alive.hush(); gain = 0; sticker = null; turn++; Unit }
        if (land) Row(Modifier.fillMaxSize().padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.width(unit * 1.9f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                BackButton(onBack = onBack, modifier = Modifier.align(Alignment.Start))
                QuizSpeaker(unit, pulse) { sayAll() }
                case()
                PaperButton(again, "", false, Modifier.width(unit * 1.3f).height(unit * 0.72f), { againArrow(it) }, onClick = restart)
            }
            sheet(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.width(unit * 2.1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                NextButton(next, finished, Modifier.fillMaxWidth().height(unit * 1.05f), onNext)
            }
        } else Column(Modifier.fillMaxSize().padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BackButton(onBack = onBack)
                case()
                QuizSpeaker(unit * 0.78f, pulse) { sayAll() }
            }
            sheet(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 8.dp).widthIn(max = 900.dp).fillMaxWidth())
            Row(Modifier.padding(horizontal = 14.dp).widthIn(max = 560.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PaperButton(again, "", false, Modifier.weight(0.34f).height(unit * 0.84f), { againArrow(it) }, onClick = restart)
                NextButton(next, finished, Modifier.weight(0.66f).height(unit * 0.94f), onNext)
            }
        }
    }
}

/** « Suivant » : en papier blanc tant qu'on trace (on peut passer une lettre), vert et bondissant quand elle est finie. */
@Composable
private fun NextButton(label: String, ready: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(ready) { if (ready) { delay(1500); pop.animateTo(1.12f, tween(160)); pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 300f)) } }
    PaperButton(label, label, ready, modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }, { nextArrow(it) }, iconAfter = true, onClick = onClick)
}

/** « A a » : passe de la capitale à la petite lettre ; celle qu'on trace est sur fond doré. */
@Composable
private fun CaseChip(text: String, scale: Float, onClick: () -> Unit) {
    val upper = text.uppercase(); val isUpper = text == upper
    val name = stringResource(R.string.trace_case)
    val k = scale.coerceIn(1f, 1.5f)
    Row(Modifier.height(48.dp * k).menuGlass(16.dp).clickable(role = Role.Button, onClickLabel = name, onClick = onClick).semantics { contentDescription = name }.padding(4.dp)) {
        for (g in listOf(upper, small(upper))) Canvas(Modifier.size(44.dp * k, 40.dp * k).clip(RoundedCornerShape(12.dp)).background(if ((g == upper) == isUpper) QuizGold else Color.Transparent)) {
            Glyphs.of(g)?.let { gl -> flatGlyph(gl, Rect(Offset.Zero, size), done = true, margin = 18f) }
        }
    }
}

/** La photo d'un mot où l'on entend la lettre, et le mot écrit : la lettre y est en couleur. */
@Composable
private fun WordCard(word: QuizItem, text: String, modifier: Modifier, onHear: () -> Unit) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 260f)) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val room = maxWidth
        val side = minOf(maxHeight - 40.dp, room, 330.dp).coerceAtLeast(60.dp)
        Column(
            Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = -2f + 8f * (1f - pop.value) }
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onHear),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.size(side).quizPaper(3, 26.dp, lift = 8.dp).padding(7.dp).clip(RoundedCornerShape(20.dp)).background(Color.White)) { QuizTileContent(word, Modifier.fillMaxSize()) }
            val written = if (text == text.uppercase()) word.spoken else word.spoken.lowercase()
            SpelledWord(written, LetterWords.indexIn(word.spoken, text.uppercase()), minOf(side * 1.25f, room), 40.dp, Modifier.offset(y = (-8).dp))
        }
    }
}

/** Un mot sur son étiquette, la lettre [mark] en couleur ; toujours sur une ligne, à la taille qui tient. */
@Composable
internal fun SpelledWord(word: String, mark: Int, width: Dp, height: Dp, modifier: Modifier = Modifier) {
    val sp = with(LocalDensity.current) { minOf(height * 0.62f, width / (word.length * 0.66f + 1.2f)).toSp() }
    Box(modifier.height(height).background(QuizInk, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Text(
            buildAnnotatedString { word.forEachIndexed { i, c -> if (i == mark) withStyle(SpanStyle(color = QuizGold, fontWeight = FontWeight.Black)) { append(c) } else append(c) } },
            fontSize = sp, lineHeight = sp * 1.1f, fontFamily = QuizFont, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false
        )
    }
}

/** Les pièces gagnées, et l'autocollant s'il y en a un. */
@Composable
private fun GainPill(gain: Int, sticker: QuizItem?, modifier: Modifier) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(900); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
    Row(modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.height(38.dp).quizPaper(23, 14.dp, color = Color(0xFFFFF3C9), lift = 4.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(Modifier.size(20.dp)) { goldCoin(center, size.width * 0.48f) }
            QuizText("+$gain", maxSp = 18f, color = CoinInk)
        }
        if (sticker != null) {
            val name = stringResource(R.string.album_new_stickers)
            Box(Modifier.size(56.dp).graphicsLayer { rotationZ = 7f }.semantics { contentDescription = name }.quizPaper(8, 13.dp, color = Color(0xFFFFE3EC), lift = 5.dp).padding(4.dp)) { QuizTileContent(sticker, Modifier.fillMaxSize()) }
        }
    }
}
