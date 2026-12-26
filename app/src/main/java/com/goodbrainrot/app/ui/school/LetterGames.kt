package com.goodbrainrot.app.ui.school

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.ui.QuizItem
import com.goodbrainrot.app.ui.QuizTileContent
import com.goodbrainrot.app.ui.quizPaper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ===========================================================================
// « Premier son » : une photo, un mot dit, et la lettre par laquelle il commence.
// « Premiers mots » : une photo, et ses lettres dans le désordre à poser dans les cases.
// ===========================================================================

private const val QUESTIONS = 8

/** Tirage qui préfère ce que l'enfant sait le moins bien, sans répéter ([used]). */
private fun <T> pick(all: List<T>, used: List<String>, cat: String, id: (T) -> String): T {
    val left = all.filter { id(it) !in used }.ifEmpty { all.filter { id(it) != used.lastOrNull() } }.ifEmpty { all }
    val weights = left.map { (Stats.MAX_BOX + 1 - Stats.box(cat, id(it))).coerceAtLeast(1) }
    var r = (0 until weights.sum()).random()
    for (i in left.indices) { r -= weights[i]; if (r < 0) return left[i] }
    return left.last()
}

/** Une photo sur papier, un peu de travers ; [party] : elle saute de joie. */
@Composable
internal fun PhotoCard(item: QuizItem, party: Boolean, modifier: Modifier, onTap: () -> Unit, label: (@Composable (Dp) -> Unit)? = null) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val high = minOf(maxHeight, 420.dp); val wide = minOf(maxWidth, high * 1.2f)
        val appear = remember(item) { Animatable(0.7f) }
        val hop = remember(item) { Animatable(0f) }
        LaunchedEffect(item) { appear.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f)) }
        LaunchedEffect(party) { if (party) repeat(2) { hop.animateTo(1f, tween(150)); hop.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 420f)) } }
        Box(
            Modifier.size(wide, high).padding(4.dp)
                .graphicsLayer { val s = appear.value * (1f + 0.05f * hop.value); scaleX = s; scaleY = s; rotationZ = -1.6f + 3f * hop.value; translationY = -size.height * 0.05f * hop.value }
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Image, onClick = onTap)
        ) {
            Box(Modifier.fillMaxSize().quizPaper(3, 28.dp, lift = 7.dp).padding(8.dp).clip(RoundedCornerShape(21.dp)).background(Color.White)) { key(item) { QuizTileContent(item, Modifier.fillMaxSize()) } }
            if (label != null) Box(Modifier.align(Alignment.BottomCenter).offset(y = 4.dp)) { label(wide) }
        }
    }
}

/** Une lettre dessinée comme on la trace, en arc-en-ciel. */
@Composable
internal fun GlyphView(g: String, modifier: Modifier, done: Boolean = true, margin: Float = 14f) {
    val glyph = remember(g) { Glyphs.of(g) } ?: return
    Canvas(modifier.semantics { contentDescription = g }) { flatGlyph(glyph, Rect(Offset.Zero, size), done, margin = margin) }
}

// ---------------------------------------------------------------------------
// Premier son
// ---------------------------------------------------------------------------

/** Les lettres qu'on entend au début d'un mot de l'appli. */
internal fun heardLetters(context: android.content.Context): List<String> = Tts.currentLocale().language.let { lang ->
    alphabet().filter { LetterWords.heard(lang, it) && LetterWords.forLetter(context, lang, it, atStart = true).isNotEmpty() }
}

private class SoundRound(val letter: String, val word: QuizItem, val choices: List<String>)

@Composable
internal fun FirstSoundScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val lang = remember { Tts.currentLocale().language }
    val letters = remember { heardLetters(context) }
    val n = if (Profiles.current().age == AgeBand.AGE_7_PLUS) 6 else 4
    val s = rememberSeries(QUESTIONS, "first_sound", n)
    val used = remember(s.serial) { ArrayList<String>() }
    val round = remember(s.round) {
        val letter = pick(letters, used, "first_sound") { "s$it" }.also { used.add("s$it") }
        val others = letters.shuffled().fold(emptyList<String>()) { got, l -> if (got.size < n - 1 && l != letter && !LetterWords.sameSound(lang, l, letter)) got + l else got }
        SoundRound(letter, LetterWords.forLetter(context, lang, letter, atStart = true).random(), (others + letter).shuffled())
    }
    s.say = { Tts.speak(round.word.spoken) }
    SeriesScreen(
        s, QuizType.LETTER, QuizType.IMG_MIXED, PAGE_WORDS, stringResource(R.string.sound_question), onBack, onOpenReward, stageShare = 1.05f,
        stage = { m ->
            PhotoCard(round.word, s.solved, m, onTap = { if (s.open) s.ask() }) { w ->
                if (s.solved) SpelledWord(round.word.spoken, 0, w, 44.dp)
            }
        }
    ) { m ->
        Choices(s, round.choices, { it }, round.letter, m, minCols = 2, onTap = { l ->
            if (l == round.letter) s.right("s$l", round.word) { Tts.speak(l); awaitVoice(500, 1600); delay(100); Tts.speak(round.word.spoken); awaitVoice(500, 2400) }
            else s.wrong("s${round.letter}", l, l)
        }) { l -> GlyphView(l, Modifier.fillMaxSize(0.92f)) }
    }
}

// ---------------------------------------------------------------------------
// Premiers mots
// ---------------------------------------------------------------------------

internal object Spelled {
    private const val KEY = "words_done"
    fun all(): Set<String> = ChildData.set(KEY)
    fun add(word: String) = ChildData.put(KEY to all() + word)
}

/** [model] : la lettre attendue se devine en pâle dans sa case (tant que le mot n'a jamais été écrit, avant 7 ans). */
private class WordRound(val word: QuizItem, val letters: List<String>, val tiles: List<String>, val model: Boolean)

@Composable
internal fun FirstWordsScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = remember { Tts.currentLocale().language }
    val words = remember { LetterWords.toSpell(context, lang) }
    val big = Profiles.current().age == AgeBand.AGE_7_PLUS
    val s = rememberSeries(QUESTIONS, "words", 4)
    val used = remember(s.serial) { ArrayList<String>() }
    val round = remember(s.round) {
        // on commence par les mots courts ; la suite s'ouvre à mesure que l'enfant en sait
        val open = (if (big) 14 else 8) + Spelled.all().count { d -> words.any { it.id == d } }
        val word = pick(words.take(open.coerceAtMost(words.size)), used, "words") { it.id }.also { used.add(it.id) }
        val letters = word.spoken.map { LetterWords.base(it).toString() }
        val extra = if (big) alphabet().filter { it !in letters }.shuffled().take(2) else emptyList()
        var tiles = (letters + extra).shuffled()
        repeat(5) { if (tiles.take(letters.size) == letters) tiles = tiles.shuffled() }   // jamais déjà dans l'ordre
        WordRound(word, letters, tiles, model = !big && word.id !in Spelled.all())
    }
    val placed = remember(s.round) { mutableStateListOf<Int>() }      // cases remplies : quelle étiquette, dans l'ordre
    var shaken by remember(s.round) { mutableStateOf(-1 to 0) }
    var helped by remember(s.round) { mutableIntStateOf(-1) }          // case montrée après une erreur
    s.say = { Tts.speak(round.word.spoken) }

    fun tap(i: Int) {
        if (!s.open || i in placed) return
        val at = placed.size
        if (round.tiles[i] == round.letters[at]) {
            placed.add(i)
            Haptics.tap(context)
            SoundEngine.playXylo(523.25 * Math.pow(1.122462, 2.0 * at), 420, 0.35f)
            Tts.speak(round.tiles[i])
            if (placed.size == round.letters.size) {
                val word = round.word; val first = word.id !in Spelled.all()
                Spelled.add(word.id)
                s.right(word.id, word, sticker = if (first) word else null, cry = word.beast) {
                    // le nom a été annoncé au début : on laisse l'animal finir son cri, sans le redire
                    var left = 2000L
                    while (left > 0 && com.goodbrainrot.app.data.AnimalSoundPlayer.isPlaying) { delay(40); left -= 40 }
                    com.goodbrainrot.app.data.AnimalSoundPlayer.stop()
                }
            }
        } else {
            // pas la bonne : elle fait « non », dit son nom, et la case montre ce qu'elle attend
            shaken = i to shaken.second + 1; helped = at
            if ("w" !in s.tried) { Stats.recordAnswer("words", round.word.id, false); s.tried.add("w") }
            Haptics.tap(context); scope.launch { Tts.speak(round.tiles[i]) }
        }
    }

    SeriesScreen(
        s, QuizType.LETTER, QuizType.IMG_MIXED, PAGE_WORDS, stringResource(R.string.words_question), onBack, onOpenReward, stageShare = 0.95f, side = 0.36f,
        stage = { m -> PhotoCard(round.word, s.solved, m, onTap = { if (s.open) s.ask() }) }
    ) { m ->
        BoxWithConstraints(m, contentAlignment = Alignment.Center) {
            val n = round.letters.size
            val gap = 8.dp
            val big = maxWidth > 520.dp && maxHeight > 420.dp       // tablette
            val slot = minOf((maxWidth - gap * (n - 1)) / n, maxHeight * 0.38f, if (big) 150.dp else 104.dp)
            val (cols, w) = bestGrid(round.tiles.size, maxWidth.value, (maxHeight - slot - 22.dp).value, 10f, 1f, if (big) 160f else 112f, 2)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
                Row(Modifier.onGloballyPositioned { s.target = it.boundsInRoot() }, horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (k in 0 until n) key(s.round, k) { Slot(round.letters[k], k < placed.size, k == placed.size, round.model || helped == k, s.solved, k, Modifier.size(slot)) }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    round.tiles.indices.chunked(cols).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (i in row) key(s.round, i) { LetterTile(round.tiles[i], i, i in placed, if (shaken.first == i) shaken.second else 0, Modifier.size(w.dp)) { tap(i) } }
                        }
                    }
                }
            }
        }
    }
}

/** Une case du mot : vide (la prochaine est éclairée), avec le modèle en pâle, ou remplie. */
@Composable
private fun Slot(letter: String, filled: Boolean, next: Boolean, model: Boolean, party: Boolean, index: Int, modifier: Modifier) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(filled) { if (filled) { pop.snapTo(0.3f); pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f)) } }
    val hop = remember { Animatable(0f) }
    LaunchedEffect(party) { if (party) { delay(90L * index); hop.animateTo(1f, tween(140)); hop.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 380f)) } }
    Box(
        modifier.graphicsLayer { translationY = -size.height * 0.22f * hop.value }
            .background(if (next) Color(0xFFFFE89A) else Color(0xB3FFFFFF), RoundedCornerShape(18.dp)).padding(4.dp)
            .background(if (filled) ChoiceTints[index % ChoiceTints.size] else Color(0xE6FFFDF6), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (filled) GlyphView(letter, Modifier.fillMaxSize(0.94f).graphicsLayer { scaleX = pop.value; scaleY = pop.value })
        else if (model) GlyphView(letter, Modifier.fillMaxSize(0.94f).graphicsLayer { alpha = if (next) 0.9f else 0.5f }, done = false)
    }
}

@Composable
private fun LetterTile(letter: String, index: Int, gone: Boolean, shake: Int, modifier: Modifier, onTap: () -> Unit) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(200L + 50L * index); appear.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 320f)) }
    val away = remember { Animatable(1f) }
    LaunchedEffect(gone) { if (gone) away.animateTo(0f, tween(180)) }
    val tilt = remember { Animatable(0f) }
    LaunchedEffect(shake) { if (shake > 0) for (a in listOf(9f, -7f, 4f, 0f)) tilt.animateTo(a, tween(85)) }
    Box(
        modifier.graphicsLayer { val k = appear.value * away.value; scaleX = k; scaleY = k; alpha = k.coerceIn(0f, 1f); rotationZ = tilt.value + (if (index % 2 == 0) -2f else 2f) }
            .clickable(remember { MutableInteractionSource() }, null, enabled = !gone, role = Role.Button, onClick = onTap)
            .quizPaper(index * 7 + 3, 18.dp).padding(4.dp).clip(RoundedCornerShape(14.dp)).background(ChoiceTints[index % ChoiceTints.size]),
        contentAlignment = Alignment.Center
    ) { GlyphView(letter, Modifier.fillMaxSize(0.94f)) }
}
