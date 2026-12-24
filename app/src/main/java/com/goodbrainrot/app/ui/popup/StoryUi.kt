package com.goodbrainrot.app.ui.popup

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.QuizFont
import com.goodbrainrot.app.ui.clickableNoRipple
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import kotlin.math.sin

// ===========================================================================
// Pièces d'interface communes aux livres et à l'histoire du soir.
// ===========================================================================

/**
 * Place du conteur. La mascotte de l'appli (faite à part) pourra venir ici : il suffit de donner à [view] ce qui la dessine.
 * Elle se tient au bord de la bande de texte et ses lèvres suivent la voix, puisque les histoires passent par Tts.
 * Tant que [view] est nul, rien n'est affiché et aucune place n'est prise.
 */
internal object StoryNarrator { var view: (@Composable (size: Dp, asleep: Boolean) -> Unit)? = null }

internal val StoryInk = Color(0xFF3B2A4A)

/** La vue 3D du livre, arrêtée et relancée avec l'écran. */
@Composable internal fun PopStage(book: PopBook, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current; val den = LocalDensity.current.density
    val view = remember(book) { book.density = den; PopView(ctx, book) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(view, owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause() else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o); view.onPause() }
    }
    AndroidView({ view }, modifier)
}

/** Les textes des histoires ; null le temps, à la toute première ouverture, qu'ils soient lus en tâche de fond. */
@Composable internal fun rememberStoryWords(): StoryWords? { val ctx = LocalContext.current
    val words by produceState(StoryWords.ready()) { if (value == null) value = withContext(Dispatchers.IO) { StoryWords.get(ctx) } }
    return words }

/** Appelle [step] à chaque image, avec le temps écoulé. */
@Composable internal fun EachFrame(step: (Float) -> Unit) { val f by rememberUpdatedState(step)
    LaunchedEffect(Unit) { var last = 0L; while (true) withFrameNanos { t -> val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceIn(0f, 0.1f); last = t; f(dt) } } }

/** Bande de papier où s'écrit la page ; le mot prononcé s'éclaire. La taille du texte s'ajuste à la place. */
@Composable internal fun WordCard(lines: List<String>, line: Int, word: Int, modifier: Modifier = Modifier, maxSp: Float = 25f, night: Float = 0f, onClick: (() -> Unit)? = null) {
    // le soir ([night] > 0) : papier nuit et encre claire dès le début, qui baissent ensemble (jamais de gris sur gris)
    val eve = night > 0f; fun mix(a: Long, b: Long) = androidx.compose.ui.graphics.lerp(Color(a), Color(b), night)
    val paper = if (eve) mix(0xFF3D3672, 0xFF1F1B3E) else Color(0xFFFFFDF6); val ink = if (eve) mix(0xFFFFF4DE, 0xFFC4B9E2) else StoryInk; val gold = if (eve) mix(0xFF7558BE, 0xFF4B4088) else Color(0xFFFFD65C)
    val text = lines.joinToString("\n"); val clocks = remember(text) { lines.map { WordClock(it) } }
    BoxWithConstraints(modifier.quizPaper(41, 22.dp, color = paper, lift = (6 * (1f - night)).dp).then(if (onClick != null) Modifier.clickableNoRipple(onClick) else Modifier).padding(horizontal = 16.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        val m = rememberTextMeasurer(); val den = LocalDensity.current
        val w = constraints.maxWidth; val h = constraints.maxHeight
        fun style(sp: Float) = TextStyle(fontFamily = QuizFont, fontWeight = FontWeight.Bold, fontSize = sp.sp, lineHeight = (sp * 1.24f).sp, textAlign = TextAlign.Center, lineBreak = androidx.compose.ui.text.style.LineBreak.Heading)
        val sp = remember(text, w, h, den) { var s = maxSp
            while (s > 11f) { val l = m.measure(text, style(s), constraints = Constraints(maxWidth = w)); val broken = (0 until l.lineCount - 1).any { val e = l.getLineEnd(it); e in 1 until text.length && text[e - 1].isLetterOrDigit() && text[e].isLetterOrDigit() }
                if (l.size.height <= h && !l.didOverflowWidth && !broken) break; s *= 0.95f }; s }
        var lay by remember(text, sp) { mutableStateOf<TextLayoutResult?>(null) }
        // l'éclairage passe d'un mot au suivant
        val target = remember(line, word, lay) { val l = lay; val c = clocks.getOrNull(line); if (l == null || c == null || word < 0 || word >= c.count) null else { val at = (0 until line).sumOf { lines[it].length + 1 }; val a = at + c.starts[word]; val b = at + c.ends[word] - 1
            if (b >= l.layoutInput.text.length) null else { val r1 = l.getBoundingBox(a); val r2 = l.getBoundingBox(b); if (r1.top == r2.top) androidx.compose.ui.geometry.Rect(minOf(r1.left, r2.left), r1.top, maxOf(r1.right, r2.right), r1.bottom) else r1 } } }
        val pop by animateFloatAsState(if (target != null) 1f else 0f, spring(0.7f, 500f), label = "lit")
        var kept by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }; if (target != null) kept = target
        val x = kept.left; val y = kept.top; val ww = kept.width
        Text(text, style = style(sp), color = ink, onTextLayout = { lay = it }, modifier = Modifier.drawBehind {
            if (pop > 0.02f && kept.width > 0f) { val px = 5.dp.toPx(); val hh = kept.height; drawRoundRect(gold.copy(alpha = pop.coerceIn(0f, 1f)), Offset(x - px, y + hh * 0.02f), Size(ww + px * 2, hh * 0.96f), CornerRadius(hh * 0.3f)) }
        })
    }
}

/** Bouton rond en verre, avec un dessin ; [beat] : il respire pour attirer l'œil. */
@Composable internal fun RoundGlass(label: String, size: Dp, modifier: Modifier = Modifier, enabled: Boolean = true, beat: Boolean = false, color: Color? = null, onClick: () -> Unit, draw: DrawScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) 0.88f else 1f, spring(0.42f, 520f), label = "press"); val a by animateFloatAsState(if (enabled) 1f else 0f, label = "seen")
    var t by remember { mutableStateOf(0f) }; if (beat) EachFrame { t += it } else t = 0f
    Box(modifier.size(size).graphicsLayer { val b = 1f + 0.09f * (0.5f - 0.5f * kotlin.math.cos(t * 4.2f)); scaleX = s * b; scaleY = s * b; alpha = a }
        .then(if (color == null) Modifier.menuGlass(size / 2) else Modifier.shadow(6.dp, androidx.compose.foundation.shape.CircleShape).background(color, androidx.compose.foundation.shape.CircleShape))
        .then(if (enabled) Modifier.clickable(src, null, role = Role.Button, onClick = onClick) else Modifier).semantics { contentDescription = label }) { Canvas(Modifier.fillMaxSize()) { draw() } }
}
internal fun DrawScope.arrowIcon(right: Boolean, c: Color = StoryInk) { val w = size.width; val d = if (right) 1f else -1f
    drawPath(Path().apply { moveTo(w * (0.5f - 0.09f * d), w * 0.30f); lineTo(w * (0.5f + 0.12f * d), w * 0.5f); lineTo(w * (0.5f - 0.09f * d), w * 0.70f) }, c, style = Stroke(w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
/** Volet d'attente : le fond du livre avant que ses pages soient prêtes. */
@Composable internal fun Curtain(shown: Boolean, color: Color) { val a by animateFloatAsState(if (shown) 1f else 0f, androidx.compose.animation.core.tween(420), label = "curtain"); if (a > 0.004f) Box(Modifier.fillMaxSize().background(color.copy(alpha = a))) }
