package com.goodbrainrot.app.ui.sleuth

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Tts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** L'alphabet de l'école : un « a » et un « g » simples, un « l » qui ne ressemble pas au « I ». */
internal val SchoolFont = FontFamily(Font(R.font.ecole_medium))

internal val ReadInk = Color(0xFF2B2118); private val ToneA = Color(0xFF1C4274); private val ToneB = Color(0xFFA2391A); private val Silent = Color(0xFF867C6E); private val Lit = Color(0xFFFFD977); private val Said = Color(0xFFFFC46B)

/** Ce qui se prononce d'une syllabe : sans ses lettres muettes, sauf un « e » final, que la voix sait taire. */
internal fun heard(s: Syllable): String { val b = StringBuilder(); s.text.forEachIndexed { i, c -> if (!s.mute[i] || c == 'e') b.append(c) }; return b.toString().lowercase() }

/** La voix qui aide : un mot, syllabe après syllabe puis entier, ou toute la phrase. [onHelp] : la phrase n'a pas été lue tout seul. */
internal class Reader(val words: Lexicon, private val scope: CoroutineScope, private val onHelp: (String) -> Unit) {
    var line by mutableStateOf<String?>(null); private set
    var word by mutableIntStateOf(-1); private set
    var syllable by mutableIntStateOf(-1); private set
    private var job: Job? = null
    /** Seulement nos voix enregistrées ; sans elles, le mot s'éclaire en silence. */
    private fun tell(t: String) = Tts.speakRecorded(t)
    /** Une longue phrase se dit par morceaux, chacun enregistré une seule fois. */
    private suspend fun tellAll(t: String) { var heard = false; for (p in if (Tts.softClip(t) != null) listOf(t) else pieces(t)) if (tell(p)) { heard = true; hush(7000); delay(110) }; if (!heard) delay(900) }
    private suspend fun hush(most: Long) { delay(220); var w = 220L; while (Tts.isSpeaking && w < most) { delay(40); w += 40 } }
    fun word(text: String, at: Int) { val bit = words.read(text).getOrNull(at) ?: return; onHelp(text); start(text) { word = at
        if (words.chant && bit.parts.size > 1) { for ((i, s) in bit.parts.withIndex()) { syllable = i; if (tell(heard(s))) hush(900) else delay(420); delay(60) }; syllable = -1; delay(120) }
        if (tell(bit.text.lowercase())) hush(1600) else delay(700) } }
    fun line(text: String) { onHelp(text); say(text) }
    /** Dit la phrase sans que ce soit une aide (la mise en scène, la fête). */
    fun say(text: String) = start(text) { tellAll(text) }
    private fun start(text: String, block: suspend () -> Unit) { job?.cancel(); line = text; word = -1; syllable = -1; job = scope.launch { try { block() } finally { if (line == text) { line = null; word = -1; syllable = -1 } } } }
    fun stop() { job?.cancel(); line = null; word = -1; syllable = -1; Tts.stop() }
}

private fun dress(text: String, words: Lexicon, colours: Boolean, keys: List<String>, word: Int, syllable: Int, whole: Boolean): AnnotatedString = buildAnnotatedString {
    for ((n, b) in words.read(text).withIndex()) { if (!b.word) { append(b.text); continue }
        val key = keys.any { it.equals(b.text, true) }
        for ((i, s) in b.parts.withIndex()) { val tone = if (!colours) ReadInk else if (i % 2 == 0) ToneA else ToneB; val back = if (n == word && (syllable < 0 || syllable == i)) Said else if (key || whole) Lit else Color.Unspecified
            s.text.forEachIndexed { k, c -> withStyle(SpanStyle(color = if (colours && s.mute[k]) Silent else tone, background = back)) { append(c) } } } }
}

/**
 * Une phrase à lire. Toucher un mot le dit ; [keys] : les mots qui décident, éclairés. La taille part de [maxSp] et ne descend que si la
 * phrase déborde de [maxLines] lignes ou coupe un mot. Deux phrases vont chacune à la ligne.
 */
@Composable
internal fun ReadText(text: String, reader: Reader, colours: Boolean, maxSp: Float, modifier: Modifier = Modifier, minSp: Float = 18f, maxLines: Int = 3, keys: List<String> = emptyList(), align: TextAlign = TextAlign.Center, tappable: Boolean = true) {
    var size by remember(text, maxSp, maxLines) { mutableFloatStateOf(maxSp) }; var lines by remember(text, maxSp, maxLines) { mutableIntStateOf(maxLines) }; var fits by remember(text, maxSp, maxLines) { mutableStateOf(false) }
    val shown = remember(text) { text.replace(". ", ".\n") }; val mine = reader.line == text
    val rich = remember(text, colours, keys, mine, reader.word, reader.syllable) { dress(shown, reader.words, colours, keys, if (mine) reader.word else -1, if (mine) reader.syllable else -1, mine && reader.word < 0) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }; val now by rememberUpdatedState(text)
    val tap = if (tappable) Modifier.pointerInput(Unit) { detectTapGestures { p -> val l = layout ?: return@detectTapGestures; val at = l.getOffsetForPosition(p); var i = 0; val bits = reader.words.read(now); var best = -1; var far = Int.MAX_VALUE
        for ((n, b) in bits.withIndex()) { if (b.word) { val d = if (at in i..(i + b.text.length)) 0 else minOf(kotlin.math.abs(at - i), kotlin.math.abs(at - i - b.text.length)); if (d < far) { far = d; best = n } }; i += b.text.length }
        if (best >= 0) reader.word(now, best) } } else Modifier
    val fresh = remember { Any() }
    key(fresh) { Text(rich, fontSize = size.sp, lineHeight = (size * 1.30f).sp, letterSpacing = 0.02f.sp * size, fontFamily = SchoolFont, textAlign = align, maxLines = lines, modifier = modifier.then(tap).alpha(if (fits) 1f else 0f),
        onTextLayout = { l -> layout = l; val broken = (0 until l.lineCount - 1).any { val e = l.getLineEnd(it); e in 1 until text.length && text[e - 1].isLetter() && text[e].isLetter() }; 
            // jamais un mot de moins : plus petit jusqu'à [minSp], puis une ligne de plus, puis plus petit encore
            // un petit mot tout seul entre deux lignes se lit mal : un peu plus petit, il rejoint les autres
            val lone = size > 24f && l.lineCount >= 3 && (1 until l.lineCount - 1).any { l.layoutInput.text.text.substring(l.getLineStart(it), l.getLineEnd(it)).trim().length <= 3 }
            if (lone) size = (size * 0.94f).coerceAtLeast(24f)
            else if (!l.hasVisualOverflow && !broken) fits = true
            else if (size > minSp) size = (size * 0.94f).coerceAtLeast(minSp)
            else if (!broken && lines < maxLines + 2) lines++
            else if (size > 11f) size *= 0.94f
            else { fits = true; android.util.Log.w("Sleuth", "cut: $text") } }) }
}

/** Le haut-parleur : lit toute la phrase. */
@Composable
internal fun SayButton(size: Dp, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(size).shadow(3.dp, CircleShape).background(Color(0xFF3F7F8A), CircleShape).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * 0.54f)) { val w = this.size.width; drawPath(Path().apply { moveTo(w * 0.06f, w * 0.36f); lineTo(w * 0.24f, w * 0.36f); lineTo(w * 0.50f, w * 0.14f); lineTo(w * 0.50f, w * 0.86f); lineTo(w * 0.24f, w * 0.64f); lineTo(w * 0.06f, w * 0.64f); close() }, Color.White); drawPath(Path().apply { moveTo(w * 0.06f, w * 0.36f); lineTo(w * 0.24f, w * 0.36f); lineTo(w * 0.50f, w * 0.14f); lineTo(w * 0.50f, w * 0.86f); lineTo(w * 0.24f, w * 0.64f); lineTo(w * 0.06f, w * 0.64f); close() }, Color.White, style = Stroke(w * 0.07f, join = StrokeJoin.Round))
            for (k in 0..1) { val r = w * (0.17f + 0.19f * k); drawArc(Color.White, -46f, 92f, false, Offset(w * 0.56f - r, w * 0.5f - r), Size(r * 2f, r * 2f), style = Stroke(w * 0.09f, cap = StrokeCap.Round)) } }
    }
}
