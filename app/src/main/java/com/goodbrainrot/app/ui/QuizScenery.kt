package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.goodbrainrot.app.ui.fx.DeepScenery
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// Habillage des quiz : un décor au crayon par thème, le papier découpé des cartes et des cases,
// l'en-tête (étoiles de la série, score, révision) et la carte de la question avec son haut-parleur.
// ===========================================================================

internal val QuizInk = Color(0xFF3D3550)          // encre des étiquettes du menu
internal val QuizPaper = Color(0xFFFFFDF6)
internal val QuizGold = Color(0xFFFFC93D)
internal val QuizFont = FontFamily(
    Font(R.font.rubik_medium, FontWeight.Medium), Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black)
)

/**
 * Le décor de chaque quiz, au crayon gras comme ceux des menus : (portrait, paysage). Il évoque le thème sans jamais
 * montrer une réponse possible (aucun animal dans la savane, aucune voiture sur la route).
 */
private fun quizDecor(type: QuizType): Pair<Int, Int> = when (type) {
    QuizType.ANIMAL, QuizType.IMG_ANIMAL -> R.drawable.quiz_bg_animals_p to R.drawable.quiz_bg_animals_l
    QuizType.IMG_VEHICLE -> R.drawable.quiz_bg_vehicles_p to R.drawable.quiz_bg_vehicles_l
    QuizType.IMG_DINO -> R.drawable.quiz_bg_dinos_p to R.drawable.quiz_bg_dinos_l
    QuizType.IMG_FLOWER -> R.drawable.quiz_bg_flowers_p to R.drawable.quiz_bg_flowers_l
    QuizType.IMG_TREE -> R.drawable.quiz_bg_trees_p to R.drawable.quiz_bg_trees_l
    QuizType.IMG_MIXED -> R.drawable.quiz_bg_mixed_p to R.drawable.quiz_bg_mixed_l
    QuizType.MAMA -> R.drawable.quiz_bg_mama_p to R.drawable.quiz_bg_mama_l
    QuizType.FLAG -> R.drawable.quiz_bg_flags_p to R.drawable.quiz_bg_flags_l
    QuizType.JOB -> R.drawable.quiz_bg_jobs_p to R.drawable.quiz_bg_jobs_l
    QuizType.INSTRUMENT -> R.drawable.quiz_bg_music_p to R.drawable.quiz_bg_music_l
    QuizType.LETTER -> R.drawable.quiz_bg_letters_p to R.drawable.quiz_bg_letters_l
    QuizType.NUMBER -> R.drawable.quiz_bg_numbers_p to R.drawable.quiz_bg_numbers_l
    QuizType.COUNT -> R.drawable.quiz_bg_count_p to R.drawable.quiz_bg_count_l
    QuizType.COLOR -> R.drawable.quiz_bg_colors_p to R.drawable.quiz_bg_colors_l
    QuizType.SHAPE -> R.drawable.quiz_bg_shapes_p to R.drawable.quiz_bg_shapes_l
    QuizType.SOUND -> MenuTheme.LISTEN.portrait to MenuTheme.LISTEN.landscape      // les cris : la ferme
}

/** Décor fixe, un peu éclairci : on reconnaît le thème, mais ce sont les réponses qui attirent l'œil. */
@Composable
internal fun QuizScenery(type: QuizType, content: @Composable BoxScope.() -> Unit) {
    val (portrait, landscape) = quizDecor(type)
    PaperScenery(portrait, landscape, false, content)
}

/** Le décor d'un menu, pour les écrans de la même famille (album, trophées) ; [deep] : en relief quand on penche le téléphone. */
@Composable
internal fun PaperScenery(theme: MenuTheme, deep: Boolean = false, content: @Composable BoxScope.() -> Unit) = PaperScenery(theme.portrait, theme.landscape, deep, content)

@Composable
private fun PaperScenery(portrait: Int, landscape: Int, deep: Boolean, content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(Modifier.bleed().fillMaxSize().clipToBounds()) {
        val picture = if (maxWidth > maxHeight) landscape else portrait
        if (deep) DeepScenery(picture) else Image(
            painter = painterResource(picture),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = BiasAlignment(0f, 0.7f),   // les collines du bas restent visibles
            modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x4DFFFFFF), 0.7f to Color(0x33FFFFFF), 1f to Color(0x0DFFFFFF))))
        com.goodbrainrot.app.ui.party.PartyDecor()
        Box(Modifier.fillMaxSize().unbleed(), content = content)
    }
}

/**
 * Papier découpé aux ciseaux : un rectangle aux coins ronds dont les bords ondulent à peine (chaque carte a sa
 * découpe, tirée de [seed]), dans la famille des boutons du menu.
 */
internal class CutPaper(private val seed: Int, private val radius: Dp, private val wave: Dp = 1.6.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }.coerceAtMost(minOf(size.width, size.height) / 2f)
        val a = with(density) { wave.toPx() }
        val rnd = java.util.Random(seed * 97L + 13L)
        val p1 = rnd.nextFloat() * 6.283f; val p2 = rnd.nextFloat() * 6.283f
        val per = 2f * (size.width + size.height)
        val step = with(density) { 9.dp.toPx() }
        val pts = ArrayList<Offset>()
        // le bord rentre de 0 à 2a : la découpe ne dépasse jamais de sa boîte
        fun add(x: Float, y: Float, nx: Float, ny: Float) {
            val s = pts.size * step / per * 6.283f
            val inset = a * (1f + 0.6f * sin(5f * s + p1) + 0.4f * sin(11f * s + p2))
            pts.add(Offset(x - nx * inset, y - ny * inset))
        }
        fun line(x0: Float, y0: Float, x1: Float, y1: Float, nx: Float, ny: Float) {
            val len = kotlin.math.abs(x1 - x0) + kotlin.math.abs(y1 - y0)
            val n = (len / step).toInt().coerceAtLeast(1)
            for (i in 0 until n) add(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n, nx, ny)
        }
        fun corner(cx: Float, cy: Float, from: Float) {
            val n = (r * 1.57f / step).toInt().coerceAtLeast(3)
            for (i in 0 until n) {
                val t = from + (PI.toFloat() / 2f) * i / n
                add(cx + r * cos(t), cy + r * sin(t), cos(t), sin(t))
            }
        }
        val w = size.width; val h = size.height; val q = PI.toFloat() / 2f
        line(r, 0f, w - r, 0f, 0f, -1f); corner(w - r, r, -q)
        line(w, r, w, h - r, 1f, 0f); corner(w - r, h - r, 0f)
        line(w - r, h, r, h, 0f, 1f); corner(r, h - r, q)
        line(0f, h - r, 0f, r, -1f, 0f); corner(r, r, 2f * q)
        val n = pts.size
        val path = Path()
        fun mid(i: Int): Offset = (pts[(i + n) % n] + pts[(i + 1) % n]) / 2f
        mid(-1).let { path.moveTo(it.x, it.y) }
        for (i in 0 until n) { val m = mid(i); path.quadraticTo(pts[i].x, pts[i].y, m.x, m.y) }
        path.close()
        return Outline.Generic(path)
    }
}

/** Feuille de papier posée sur le décor : ombre douce et découpe à la main. */
@Composable
internal fun Modifier.quizPaper(seed: Int, radius: Dp, color: Color = QuizPaper, lift: Dp = 5.dp): Modifier {
    val shape = remember(seed, radius) { CutPaper(seed, radius) }
    return this.shadow(lift, shape, clip = false, ambientColor = Color(0x553C2814), spotColor = Color(0x663C2814)).background(color, shape)
}

// ---------------------------------------------------------------------------
// Petits dessins (étoile, flèche de révision, haut-parleur)
// ---------------------------------------------------------------------------

private val StarFill = listOf(Color(0xFFFFE98A), Color(0xFFFFB81F))
private val StarEdge = Color(0xFFD98200)

/** Étoile dodue centrée en [c] ; [filled] = gagnée, sinon simple place à prendre. */
internal fun DrawScope.quizStar(c: Offset, r: Float, filled: Boolean, alpha: Float = 1f) {
    val path = goldStar(c, r)
    if (filled) {
        drawPath(path, StarEdge, alpha = alpha, style = Stroke(width = r * 0.24f, join = StrokeJoin.Round))
        drawPath(path, Brush.verticalGradient(StarFill, startY = c.y - r, endY = c.y + r), alpha = alpha)
        drawCircle(Color.White, r * 0.11f, Offset(c.x - r * 0.24f, c.y - r * 0.22f), alpha = 0.85f * alpha)
    } else {
        drawPath(path, Color(0xFF8F84A8), alpha = 0.55f * alpha, style = Stroke(width = r * 0.24f, join = StrokeJoin.Round))
        drawPath(path, Color.White, alpha = 0.9f * alpha)
    }
}

/** Deux flèches qui tournent en rond : « on revoit ». */
internal fun DrawScope.reviewIcon(color: Color) {
    val r = size.minDimension * 0.34f; val sw = size.minDimension * 0.13f
    for (k in 0..1) {
        val a0 = 200f + 180f * k
        drawArc(color, a0, 125f, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(sw, cap = StrokeCap.Round))
        val e = (a0 + 143f) * PI.toFloat() / 180f
        val tip = Offset(center.x + r * cos(e), center.y + r * sin(e))
        val t = Offset(-sin(e), cos(e)); val n = Offset(cos(e), sin(e)); val l = sw * 1.35f
        drawPath(Path().apply {
            val p = tip + t * l * 0.7f; val a = tip - t * l * 0.7f + n * l; val b = tip - t * l * 0.7f - n * l
            moveTo(p.x, p.y); lineTo(a.x, a.y); lineTo(b.x, b.y); close()
        }, color)
    }
}

/**
 * Bouton « réécouter la question », le même dans tous les quiz : un haut-parleur dessiné, dont les ondes partent
 * quand la question est posée ([pulse] augmente à chaque fois).
 */
@Composable
internal fun QuizSpeaker(size: Dp, pulse: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.replay_sound)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.90f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "speaker")
    val wave = remember { Animatable(1f) }
    LaunchedEffect(pulse) {
        if (pulse > 0) repeat(2) { wave.snapTo(0f); wave.animateTo(1f, tween(620, easing = LinearEasing)) }
    }
    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer { scaleX = press; scaleY = press }
            .shadow(4.dp, CircleShape, clip = false, ambientColor = Color(0x553C2814), spotColor = Color(0x663C2814))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }
    ) {
        val w = this.size.width
        drawCircle(Color.White)
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF86C5FF), Color(0xFF3E8DEB))), radius = w * 0.455f)
        drawArc(Color.White.copy(alpha = 0.45f), 200f, 95f, false, Offset(w * 0.10f, w * 0.10f), Size(w * 0.8f, w * 0.8f), style = Stroke(w * 0.035f, cap = StrokeCap.Round))
        val body = Path().apply {
            moveTo(w * 0.24f, w * 0.43f); lineTo(w * 0.35f, w * 0.43f); lineTo(w * 0.50f, w * 0.30f)
            lineTo(w * 0.50f, w * 0.70f); lineTo(w * 0.35f, w * 0.57f); lineTo(w * 0.24f, w * 0.57f); close()
        }
        drawPath(body, Color.White)
        drawPath(body, Color.White, style = Stroke(w * 0.05f, join = StrokeJoin.Round))
        val f = wave.value
        for (i in 0..1) {
            val r = 0.12f + 0.11f * i
            // au repos : les deux ondes ; pendant la question, elles s'allument l'une après l'autre
            val a = if (f >= 1f) 1f else (0.25f + 0.75f * sin(((f * 1.5f - 0.28f * i).coerceIn(0f, 1f)) * PI.toFloat()))
            drawArc(
                Color.White.copy(alpha = a), -42f, 84f, false,
                Offset(w * (0.53f - r), w * (0.5f - r)), Size(w * r * 2f, w * r * 2f), style = Stroke(w * 0.055f, cap = StrokeCap.Round)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Textes
// ---------------------------------------------------------------------------

/**
 * Texte jamais coupé, sur [maxLines] lignes au plus : la taille part de [maxSp] et rétrécit tant que le texte
 * déborde ou qu'un mot serait cassé en deux (« Объединённые Арабские Эмираты »…).
 */
@Composable
internal fun QuizText(
    text: String, maxSp: Float, modifier: Modifier = Modifier, maxLines: Int = 1, minSp: Float = 10f,
    weight: FontWeight = FontWeight.Black, color: Color = QuizInk, align: TextAlign = TextAlign.Center
) {
    // un score qui défile garde sa taille tant qu'il a autant de chiffres : la chercher à chaque fois le faisait clignoter
    val shape = numberShape(text)
    var fontSp by remember(shape, maxSp, maxLines) { mutableStateOf(maxSp) }
    var fits by remember(shape, maxSp, maxLines) { mutableStateOf(false) }
    // une page ou une liste qui défile recycle ses éléments : le texte recyclé n'est pas remesuré et resterait invisible,
    // on le refait donc à neuf en même temps que [fits]
    val fresh = remember { Any() }
    key(fresh) { Text(
        text = text, fontSize = fontSp.sp, lineHeight = (fontSp * 1.12f).sp, fontWeight = weight, fontFamily = QuizFont,
        color = color, textAlign = align, maxLines = maxLines, softWrap = maxLines > 1,
        // invisible le temps de trouver la bonne taille (une ou deux passes de mise en page)
        modifier = modifier.alpha(if (fits) 1f else 0f),
        onTextLayout = { layout ->
            val broken = (0 until layout.lineCount - 1).any { l ->
                val e = layout.getLineEnd(l)
                e in 1 until text.length && text[e - 1].isLetterOrDigit() && text[e].isLetterOrDigit()
            }
            if ((layout.hasVisualOverflow || broken) && fontSp > minSp) fontSp = (fontSp * 0.92f).coerceAtLeast(minSp) else fits = true
        }
    ) }
}

/** Le texte, tous ses chiffres confondus : « 128 m » et « 947 m » tiennent à la même taille, à un cheveu près. */
internal fun numberShape(text: String): String = if (text.none { it in '1'..'9' }) text else String(CharArray(text.length) { if (text[it] in '1'..'9') '0' else text[it] })

// ---------------------------------------------------------------------------
// En-tête : étoiles de la série, score, révision
// ---------------------------------------------------------------------------

/** Ce que devient chaque question de la série : pas encore posée, trouvée du premier coup, ou trouvée après un essai. */
internal const val TRAIL_TODO = 0
internal const val TRAIL_FIRST = 1
internal const val TRAIL_LATER = 2
/** Trouvée pendant la lumière dorée : un éclair à la place de l'étoile. */
internal const val TRAIL_FAST = 3

/** Une étoile par question : dorée (du premier coup), pâle (trouvée ensuite), ou un point pour celles qui restent. */
@Composable
internal fun QuizTrail(results: List<Int>, current: Int, modifier: Modifier = Modifier) {
    val beat by rememberInfiniteTransition(label = "trail").animateFloat(
        0.86f, 1.12f, infiniteRepeatable(tween(760), RepeatMode.Reverse), label = "beat"
    )
    val pop = remember { Animatable(1f) }
    val done = results.count { it != TRAIL_TODO }
    LaunchedEffect(done) { if (done > 0) { pop.snapTo(1.9f); pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 300f)) } }
    val desc = "${(current + 1).coerceAtMost(results.size)}/${results.size}"
    Canvas(modifier.semantics { contentDescription = desc }) {
        val n = results.size.coerceAtLeast(1)
        val step = minOf(size.width / n, size.height * 1.35f)
        val r = minOf(step * 0.40f, size.height * 0.42f)
        val x0 = center.x - step * (n - 1) / 2f
        for (i in 0 until n) {
            val c = Offset(x0 + i * step, center.y)
            when {
                results[i] == TRAIL_FIRST -> scale(if (i == done - 1) pop.value else 1f, c) { quizStar(c, r, true) }
                results[i] == TRAIL_FAST -> scale(if (i == done - 1) pop.value else 1f, c) { drawBolt(c, r * 1.12f) }
                results[i] == TRAIL_LATER -> scale(if (i == done - 1) pop.value else 1f, c) { quizStar(c, r * 0.92f, false) }
                i == current -> {
                    drawCircle(Color.White, r * 0.80f * beat, c)
                    drawCircle(Color(0xFF3E8DEB), r * 0.56f * beat, c)
                }
                else -> {
                    drawCircle(Color.White, r * 0.52f, c, alpha = 0.9f)
                    drawCircle(Color(0xFF8F84A8), r * 0.52f, c, alpha = 0.5f, style = Stroke(r * 0.16f))
                }
            }
        }
    }
}

/** Le score : une étoile dessinée et le nombre de points, sur une pastille de verre. */
@Composable
internal fun QuizScorePill(score: Int, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.menuGlass(14.dp).heightIn(min = 40.dp).padding(horizontal = 12.dp)
    ) {
        Canvas(Modifier.size(22.dp)) { quizStar(center, size.minDimension * 0.44f, true) }
        Text("$score", fontSize = 20.sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = QuizInk, maxLines = 1, softWrap = false)
    }
}

/** Bouton « Révision » : revoir seulement ce qui est encore fragile. Allumé ([on]) pendant une série de révision. */
@Composable
internal fun QuizReviewChip(on: Boolean, count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.quiz_review)
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .menuGlass(14.dp)
            .then(if (on) Modifier.background(QuizGold) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 40.dp).padding(horizontal = 12.dp)
    ) {
        Canvas(Modifier.size(20.dp)) { reviewIcon(QuizInk) }
        QuizText(if (on) label else "$label ($count)", maxSp = 15f, weight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------------------
// La carte de la question
// ---------------------------------------------------------------------------

/**
 * La question : haut-parleur et texte sur une feuille de papier. [byEar] : la question est un son, le haut-parleur
 * est alors le gros objet de la carte et le texte une légende. [tall] : carte étroite et haute (écran couché), le
 * haut-parleur au-dessus du mot. [cue] : ce qu'il faut VOIR quand le son est coupé.
 */
@Composable
internal fun QuizQuestionCard(
    text: String, byEar: Boolean, pulse: Int, unit: Dp, stacked: Boolean, modifier: Modifier = Modifier, tall: Boolean = false,
    cue: (@Composable (Modifier) -> Unit)? = null, onSpeak: () -> Unit
) {
    if (tall || byEar && stacked) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(unit * 0.10f),
            modifier = modifier.quizPaper(5, 30.dp).padding(horizontal = if (tall) 12.dp else 18.dp, vertical = unit * 0.16f)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tall) 8.dp else 16.dp)) {
                val big = if (tall) unit * 1.05f else unit * 1.25f
                QuizSpeaker(big, pulse, onClick = onSpeak)
                cue?.invoke(Modifier.size(big))
            }
            QuizText(text, maxSp = if (tall) 20f else 22f, maxLines = 2, weight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier.quizPaper(5, 30.dp).padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            QuizSpeaker(unit * 0.86f, pulse, onClick = onSpeak)
            cue?.invoke(Modifier.size(unit * 0.86f))
            Box(Modifier.weight(1f).height(unit * 0.9f), contentAlignment = Alignment.Center) {
                QuizText(text, maxSp = if (byEar) 24f else 34f, maxLines = 2)
            }
        }
    }
}
