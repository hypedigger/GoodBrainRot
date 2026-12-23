package com.goodbrainrot.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import com.goodbrainrot.app.ui.fx.Celebration
import com.goodbrainrot.app.ui.fx.Party

// =====================================================================================================================
// Vroum — ÉCRANS DE FIN (course, contre-la-montre, arcade sans fin, étape de coupe, bilan de coupe, duel à deux).
// Une mise en scène de grand prix, réglée à la seconde :
//   0,0 s  un DRAPEAU À DAMIER géant balaie l'écran et dévoile la scène ;
//   0,55 s la PLACE (ou le temps, ou le titre) tombe et s'écrase, l'écran tremble, une onde de choc part ;
//   0,8 s  les étoiles sont FRAPPÉES comme des médailles, puis un reflet passe dessus de temps en temps ;
//          au centre : le PODIUM (course à positions), la MÉDAILLE (contre-la-montre) ou le bolide sur un PLATEAU
//          TOURNANT de salon auto ;
//   1,2 s  le COMPTE : distance, takedowns, pièces, missions, puis le score qui défile et claque ;
//          championnat : les BARRES de points de chaque bolide se remplissent ;
//   ~3 s   nouveau record ou victoire : tampon doré, feux d'artifice, rayons. Défaite : pas de moquerie, juste un mot
//          gentil, et le bouton Rejouer qui bat doucement.
// Toute l'animation lit une horloge (MutableFloatState) dans les phases de dessin : pas de recomposition à chaque
// image, et aucune allocation dans les boucles de dessin (chemins mémorisés, pinceaux créés une fois par taille).
// =====================================================================================================================

private val END_NIGHT = Color(0xFF120C2E)
private val END_SHADOW = Shadow(Color(0xAA000000), Offset(0f, 5f), 12f)
private val END_SHADOW_S = Shadow(Color(0x99000000), Offset(0f, 3f), 6f)
private val PARTY = arrayOf(V_PINK, V_CYAN, V_GOLD, V_GREEN, V_ORANGE, Color.White)
private val BAR_ME = Brush.horizontalGradient(listOf(V_PINK, V_ORANGE))
private val BAR_TOP = arrayOf(Color(0xFFFFC94D), Color(0xFFDDE4F0), Color(0xFFFFA566))
private val BAR_OTHER = Color(0xFF8E7BFF)
private val TT_BLUE = Color(0xFF8FD3FF)
private val END_DATE_RX = Regex("""\d{1,2}[/.\-]\d{1,2}[/.\-]\d{2,4}""")

/** instants de la mise en scène (secondes depuis l'ouverture de l'écran) */
private const val WIPE_DUR = 0.85f
private const val SLAM_AT = 0.55f
private const val STARS_AT = 0.85f
private const val TALLY_AT = 1.25f

// ---- petits outils de temps ------------------------------------------------------------------------------------

/** Horloge de l'écran : secondes écoulées, avancée à chaque image (lue seulement dans les phases de dessin). */
@Composable
private fun rememberEndClock(): MutableFloatState {
    val c = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { now -> if (last != 0L) c.floatValue += ((now - last) / 1e9f).coerceAtMost(0.05f); last = now }
    }
    return c
}

private fun eOut(k: Float): Float { val x = 1f - k.coerceIn(0f, 1f); return 1f - x * x * x }
private fun eBack(k: Float): Float { val x = k.coerceIn(0f, 1f) - 1f; return 1f + 2.6f * x * x * x + 1.6f * x * x }
/** Nombre pseudo-aléatoire 0..1, stable, propre à ([i], [salt]). */
private fun eh(i: Int, salt: Int): Float {
    var h = i * 374761393 + salt * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFF) / 65535f
}

/** Échelle d'un objet qui TOMBE et s'écrase : invisible avant [at], énorme puis 1, avec un petit rebond d'écrasement. */
private fun slam(t: Float, at: Float, from: Float = 3f, dur: Float = 0.26f): Float {
    val k = (t - at) / dur
    if (k <= 0f) return 0f
    if (k < 1f) return from + (1f - from) * k * k
    val q = ((t - at - dur) / 0.35f).coerceAtMost(1f)
    return 1f - 0.12f * sin(q * 3.1416f) * (1f - q)
}

/** Secousse d'écran après un impact à [at] (amplitude en px). */
private fun shake(t: Float, at: Float, amp: Float): Float {
    val q = (t - at) / 0.42f
    return if (q in 0f..1f) sin(q * 46f) * (1f - q) * (1f - q) * amp else 0f
}

/** Nombre qui défile de [from] à [to] entre [at] et [at]+[dur] ; ne recompose que quand l'entier affiché change. */
@Composable
private fun CountText(clock: MutableFloatState, at: Float, dur: Float, from: Int, to: Int, pattern: String?, color: Color, sizeSp: Float,
                      modifier: Modifier = Modifier, italic: Boolean = true, shadow: Shadow? = END_SHADOW_S) {
    val v by remember(from, to, at, dur) { derivedStateOf { from + ((to - from) * eOut((clock.floatValue - at) / dur)).roundToInt() } }
    Text(if (pattern != null) pattern.format(v) else "$v", color = color, fontWeight = FontWeight.Black, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = sizeSp.sp, lineHeight = (sizeSp * 1.1f).sp, maxLines = 1, softWrap = false, modifier = modifier, style = TextStyle(fontFamily = VROUM_FONT, shadow = shadow))
}

/** Contenu sur une ligne qui RÉTRÉCIT (échelle) s'il est plus large que la place disponible : rien n'est coupé. */
@Composable
private fun ShrinkToFit(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { ms, c ->
        val p = ms.first().measure(c.copy(minWidth = 0, maxWidth = Constraints.Infinity))
        val s = if (c.hasBoundedWidth && p.width > c.maxWidth) c.maxWidth.toFloat() / p.width else 1f
        val w = if (c.hasBoundedWidth) c.maxWidth else p.width; val h = (p.height * s).roundToInt()
        layout(w, h) { p.placeWithLayer((w - p.width) / 2, (h - p.height) / 2) { scaleX = s; scaleY = s } }
    }
}

// ---- effets plein écran ------------------------------------------------------------------------------------------

/** Fond : l'illustration du circuit assombrie, deux projecteurs de stade qui balaient le ciel, vignette. */
@Composable
private fun EndBackdrop(art: ImageBitmap?, clock: MutableFloatState, glow: Color) {
    Box(Modifier.bleed().fillMaxSize().background(END_NIGHT)) {
        ArtImage(art, Modifier.fillMaxSize().alpha(0.55f))
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val shade = Brush.verticalGradient(listOf(END_NIGHT.copy(alpha = 0.82f), END_NIGHT.copy(alpha = 0.45f), END_NIGHT.copy(alpha = 0.94f)))
            val vig = Brush.radialGradient(listOf(glow.copy(alpha = 0.30f), Color.Transparent), Offset(size.width / 2f, size.height * 0.40f), size.maxDimension * 0.62f)
            val beam = Path()
            onDrawBehind {
                val t = clock.floatValue
                drawRect(shade)
                drawRect(vig)
                // projecteurs : deux faisceaux qui partent du bas et se croisent lentement
                val w = size.width; val h = size.height
                for (s in 0..1) {
                    val ox = if (s == 0) w * 0.08f else w * 0.92f
                    val a = (if (s == 0) -0.35f else 0.35f) + sin(t * 0.55f + s * 2.4f) * 0.42f
                    val len = h * 1.25f; val half = 0.075f
                    beam.rewind(); beam.moveTo(ox, h)
                    beam.lineTo(ox + sin(a - half) * len, h - cos(a - half) * len); beam.lineTo(ox + sin(a + half) * len, h - cos(a + half) * len); beam.close()
                    drawPath(beam, Color.White.copy(alpha = 0.055f), blendMode = BlendMode.Plus)
                }
            }
        })
    }
}

/**
 * Le DRAPEAU À DAMIER : une grande étoffe tenue par sa hampe traverse l'écran de gauche à droite en ondulant ;
 * derrière elle la scène apparaît, devant elle l'écran est encore noir.
 */
@Composable
private fun EndFlagWipe(clock: MutableFloatState, modifier: Modifier = Modifier) {
    val done by remember { derivedStateOf { clock.floatValue > WIPE_DUR + 0.05f } }
    if (done) return
    Spacer(modifier.fillMaxSize().drawBehind {
        val t = clock.floatValue
        val w = size.width; val h = size.height
        val p = (t / WIPE_DUR).coerceIn(0f, 1f); val e = p * p * (3f - 2f * p)
        val bw = w * 0.78f
        val xr = -0.02f * w + e * (w + bw + 0.1f * w)           // bord avant (la hampe)
        if (xr < w) drawRect(END_NIGHT, Offset(xr.coerceAtLeast(0f), 0f), Size(w - xr.coerceAtLeast(0f), h))
        val c = size.maxDimension / 15f
        val cols = (bw / c).toInt() + 1; val rows = (h / c).toInt() + 3
        for (j in 0 until cols) {
            val x = xr - (j + 1) * c
            if (x > w || x + c < 0f) continue
            val ph = t * 15f + j * 0.95f
            val dy = sin(ph) * c * 0.22f * (j / cols.toFloat() + 0.25f)
            val shade = 0.74f + 0.26f * cos(ph)
            val fade = (1f - j / cols.toFloat() * 0.35f)
            for (r in -1 until rows) {
                val y = r * c + dy
                val white = (r + j) % 2 == 0
                val col = if (white) Color(shade, shade, shade, fade) else Color(0.08f * shade, 0.07f * shade, 0.12f * shade, fade)
                drawRect(col, Offset(x, y), Size(c + 0.6f, c + 0.6f))
            }
        }
        // la hampe chromée
        drawRect(Color(0xFFB8C2D6), Offset(xr, 0f), Size(c * 0.22f, h))
        drawRect(Color.White, Offset(xr + c * 0.05f, 0f), Size(c * 0.06f, h))
    })
}

/** Pluie de confettis (à partir de [from] s) ; [count] papiers. */
@Composable
private fun EndConfetti(clock: MutableFloatState, from: Float, count: Int, palette: Array<Color> = PARTY) {
    Spacer(Modifier.fillMaxSize().drawBehind {
        val t = clock.floatValue - from
        if (t <= 0f) return@drawBehind
        val w = size.width; val h = size.height; val u = size.minDimension / 100f
        for (i in 0 until count) {
            val speed = 0.16f + 0.16f * eh(i, 3)
            val y = ((eh(i, 5) * -1.1f + t * speed) % 1.25f) * h
            if (y < -2f * u) continue
            val x = (eh(i, 7) + 0.035f * sin(t * (1.6f + eh(i, 9)) + i)) * w
            val ww = (1.7f + 1.2f * eh(i, 11)) * u
            val hh = ww * 0.6f * (0.2f + 0.8f * abs(cos(t * (4f + 3f * eh(i, 13)) + i)))
            rotate(t * (120f + 200f * eh(i, 15)) + i * 37f, Offset(x, y)) {
                drawRect(palette[i % palette.size], Offset(x - ww / 2f, y - hh / 2f), Size(ww, hh))
            }
        }
    })
}

/** FEUX D'ARTIFICE : des fusées montent, éclatent en gerbes colorées qui retombent ; à partir de [from], pendant [len] s. */
@Composable
private fun EndFireworks(clock: MutableFloatState, from: Float, len: Float = 7f, rockets: Int = 6) {
    Spacer(Modifier.fillMaxSize().drawBehind {
        val t = clock.floatValue - from
        if (t <= 0f || t > len + 2f) return@drawBehind
        val w = size.width; val h = size.height; val u = size.minDimension / 100f
        val period = 2.1f
        for (i in 0 until rockets) {
            val local = t - i * (period / rockets) * 1.3f
            if (local <= 0f) continue
            val n = (local / period).toInt(); if (n * period + i * 0.3f > len) continue
            val q = local - n * period
            val seed = i * 31 + n * 7
            val bx = w * (0.12f + 0.76f * eh(seed, 1)); val by = h * (0.10f + 0.30f * eh(seed, 2))
            val col = PARTY[(i + n) % 5]
            val rise = 0.55f
            if (q < rise) {
                // la fusée : une tête claire et sa traînée
                val k = eOut(q / rise); val y = h + (by - h) * k; val x = bx + sin(q * 9f) * u * 0.6f
                drawLine(col.copy(alpha = 0.5f), Offset(x, y), Offset(x, y + 7f * u), 0.7f * u, StrokeCap.Round)
                drawCircle(Color.White, 0.75f * u, Offset(x, y))
            } else {
                val b = (q - rise) / 1.35f
                if (b >= 1f) continue
                val a = (1f - b); val r = (14f + 10f * eh(seed, 3)) * u * eOut(b * 1.6f)
                if (b < 0.12f) drawCircle(Color.White.copy(alpha = 0.6f * (1f - b / 0.12f)), (5f + 30f * b) * u, Offset(bx, by), blendMode = BlendMode.Plus)
                val sparks = 26
                for (s in 0 until sparks) {
                    val ang = s * (6.2832f / sparks) + eh(seed, 4) * 3f
                    val rr = r * (0.82f + 0.18f * eh(s, seed))
                    val sx = bx + cos(ang) * rr; val sy = by + sin(ang) * rr + b * b * 10f * u
                    val tail = 2.6f * u * (1f - b)
                    drawLine((if (s % 3 == 0) Color.White else col).copy(alpha = a), Offset(sx - cos(ang) * tail, sy - sin(ang) * tail - 0.6f * u), Offset(sx, sy), 0.55f * u * (0.6f + a), StrokeCap.Round)
                }
            }
        }
    })
}

/** Rayons qui tournent derrière un objet (gloire du vainqueur). */
private fun DrawScope.drawRays(path: Path, c: Offset, radius: Float, t: Float, col: Color, alpha: Float, n: Int = 14) {
    if (alpha <= 0f) return
    rotate(t * 16f, c) {
        for (i in 0 until n) {
            val a = i * (6.2832f / n); val half = if (i % 2 == 0) 0.10f else 0.055f
            path.rewind(); path.moveTo(c.x, c.y)
            path.lineTo(c.x + cos(a - half) * radius, c.y + sin(a - half) * radius); path.lineTo(c.x + cos(a + half) * radius, c.y + sin(a + half) * radius); path.close()
            drawPath(path, col.copy(alpha = 0.22f * alpha), blendMode = BlendMode.Plus)
        }
    }
}

/** Onde de choc d'un impact à [at] : deux anneaux qui s'élargissent. */
private fun DrawScope.drawShock(c: Offset, t: Float, at: Float, r0: Float, col: Color) {
    val q = (t - at) / 0.55f
    if (q !in 0f..1f) return
    drawCircle(col.copy(alpha = 0.75f * (1f - q)), r0 * (0.6f + 1.6f * eOut(q)), c, style = Stroke(r0 * 0.09f * (1f - q) + 1f))
    val q2 = ((t - at - 0.08f) / 0.55f); if (q2 in 0f..1f) drawCircle(Color.White.copy(alpha = 0.5f * (1f - q2)), r0 * (0.4f + 1.1f * eOut(q2)), c, style = Stroke(r0 * 0.05f * (1f - q2) + 1f))
}

// ---- titre, étoiles ----------------------------------------------------------------------------------------------

/**
 * Le TITRE qui tombe : « 1er » (ordinal), un temps, ou une phrase ; [rays] = gloire dorée derrière.
 * [sub] = petite phrase gentille dessous (elle glisse après l'impact).
 */
@Composable
private fun EndHeadline(clock: MutableFloatState, main: String, suffix: String?, color: Color, sizeSp: Float, sub: String?, rays: Boolean, modifier: Modifier, at: Float = SLAM_AT) {
    val path = remember { Path() }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.fillMaxWidth().weight(1f).drawBehind {
            val t = clock.floatValue; val c = Offset(size.width / 2f, size.height / 2f)
            if (rays) drawRays(path, c, size.height * 1.9f, t, Color(0xFFFFE08A), ((t - at - 0.2f) / 0.6f).coerceIn(0f, 1f))
            drawShock(c, t, at + 0.26f, size.height * 0.75f, color)
        }, contentAlignment = Alignment.Center) {
            Box(Modifier.graphicsLayer { val s = slam(clock.floatValue, at); scaleX = s; scaleY = s; alpha = if (s > 0f) 1f else 0f; rotationZ = -3f * (1f - min(1f, (clock.floatValue - at) / 0.3f)).coerceAtLeast(0f) }) {
                if (suffix != null) Row(verticalAlignment = Alignment.Bottom) {
                    Text(main, color = color, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = sizeSp.sp, lineHeight = (sizeSp * 1.08f).sp, maxLines = 1,
                        style = TextStyle(fontFamily = VROUM_FONT, shadow = END_SHADOW))
                    Text(suffix, color = color, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = (sizeSp * 0.44f).sp, maxLines = 1,
                        modifier = Modifier.padding(bottom = (sizeSp * 0.2f).dp), style = TextStyle(fontFamily = VROUM_FONT, shadow = END_SHADOW))
                } else FitText(main, sizeSp, color = color, weight = FontWeight.Black, italic = true, shadow = END_SHADOW)
            }
        }
        if (sub != null) Box(Modifier.fillMaxWidth(0.92f).graphicsLayer { val k = eOut((clock.floatValue - at - 0.35f) / 0.35f); alpha = k; translationY = (1f - k) * 14f * density },
            contentAlignment = Alignment.Center) {
            FitText(sub, 19f, color = Color.White, weight = FontWeight.Black, italic = true, shadow = END_SHADOW_S)
        }
    }
}

/**
 * Trois étoiles FRAPPÉES comme des médailles : chacune tombe, s'écrase avec un éclair et une gerbe d'éclats ; ensuite
 * un reflet les traverse de temps en temps. Les étoiles non gagnées restent en creux (jamais grisées « en échec »).
 */
@Composable
private fun StruckStars(stars: Int, clock: MutableFloatState, at: Float, modifier: Modifier) {
    val path = remember { Path() }
    Spacer(modifier.drawWithCache {
        val gold = Brush.verticalGradient(listOf(Color(0xFFFFF6B8), Color(0xFFFFCB3D), Color(0xFFF59B00)), 0f, size.height)
        onDrawBehind {
            val t = clock.floatValue; val h = size.height
            for (i in 0 until 3) {
                val r = h * (if (i == 1) 0.48f else 0.38f)
                val c = Offset(size.width / 2f + (i - 1) * h * 1.05f, if (i == 1) h * 0.50f else h * 0.58f)
                val sAt = at + i * 0.24f
                val on = i < stars
                val sc = if (on) slam(t, sAt, 2.4f, 0.22f) else ((t - at + 0.1f) / 0.3f).coerceIn(0f, 1f)
                if (sc <= 0f) continue
                path.rewind()
                for (k in 0 until 10) {
                    val a = -1.5708f + k * 0.62832f; val rr = r * sc * (if (k % 2 == 0) 1f else 0.48f)
                    if (k == 0) path.moveTo(c.x + cos(a) * rr, c.y + sin(a) * rr) else path.lineTo(c.x + cos(a) * rr, c.y + sin(a) * rr)
                }
                path.close()
                if (!on) {
                    drawPath(path, Color(0x55120C2E)); drawPath(path, Color.White.copy(alpha = 0.35f), style = Stroke(r * 0.09f, join = StrokeJoin.Round))
                    continue
                }
                drawPath(path, Color(0x66000000), style = Stroke(r * 0.32f, join = StrokeJoin.Round))
                drawPath(path, Color(0xFF8A4B00), style = Stroke(r * 0.24f, join = StrokeJoin.Round))
                drawPath(path, gold)
                // reflet qui traverse l'étoile toutes les 3 s (décalé d'une étoile à l'autre)
                val ph = ((t - at) * 0.33f + i * 0.12f) % 1f
                if (t > sAt + 0.3f && ph < 0.35f) clipPath(path) {
                    val bx = c.x - r * 1.4f + ph / 0.35f * r * 2.8f
                    rotate(25f, c) { drawRect(Color.White.copy(alpha = 0.55f), Offset(bx, c.y - r * 1.5f), Size(r * 0.32f, r * 3f)) }
                }
                // impact : éclair et éclats
                val q = (t - sAt - 0.22f) / 0.35f
                if (q in 0f..1f) {
                    drawCircle(Color.White.copy(alpha = 0.7f * (1f - q)), r * (0.9f + 0.9f * q), c, style = Stroke(r * 0.12f * (1f - q) + 1f))
                    for (k in 0 until 8) {
                        val a = k * 0.7854f + 0.39f; val r0 = r * (1.1f + 0.9f * q); val r1 = r0 + r * 0.4f * (1f - q)
                        drawLine((if (k % 2 == 0) Color.White else V_GOLD).copy(alpha = 1f - q), Offset(c.x + cos(a) * r0, c.y + sin(a) * r0), Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), r * 0.11f, StrokeCap.Round)
                    }
                }
            }
        }
    })
}

// ---- pièces maîtresses : plateau tournant, médaille --------------------------------------------------------------

/**
 * Le bolide sur un PLATEAU TOURNANT de salon auto : plateau rayé qui tourne, lampes du bord qui chassent, projecteur,
 * le bolide tombe dessus et rebondit. [mood] 2 = fête (or), 1 = content (blanc), 0 = gentil (bleu doux).
 */
@Composable
private fun Turntable(img: ImageBitmap?, filter: ColorFilter?, clock: MutableFloatState, at: Float, mood: Int, modifier: Modifier) {
    val light = if (mood == 2) Color(0xFFFFD86B) else if (mood == 1) Color.White else TT_BLUE
    Spacer(modifier.drawWithCache {
        val w = size.width; val h = size.height
        val rx = min(w * 0.44f, h * 0.66f); val ry = rx * 0.24f
        val cx = w / 2f; val cy = h - ry * 1.55f
        val beam = Path().apply { moveTo(cx - rx * 0.12f, -h * 0.2f); lineTo(cx + rx * 0.12f, -h * 0.2f); lineTo(cx + rx * 1.02f, cy); lineTo(cx - rx * 1.02f, cy); close() }
        val core = Path().apply { moveTo(cx - rx * 0.05f, -h * 0.2f); lineTo(cx + rx * 0.05f, -h * 0.2f); lineTo(cx + rx * 0.55f, cy); lineTo(cx - rx * 0.55f, cy); close() }
        val top = Brush.verticalGradient(listOf(Color(0xFF4A3C92), Color(0xFF261C5A)), cy - ry, cy + ry)
        val halo = Brush.radialGradient(listOf(light.copy(alpha = 0.35f), light.copy(alpha = 0f)), Offset(cx, cy), rx * 1.35f)
        onDrawBehind {
            val t = clock.floatValue
            val on = ((t - at + 0.3f) / 0.4f).coerceIn(0f, 1f)
            drawPath(beam, light.copy(alpha = 0.09f * on), blendMode = BlendMode.Plus)
            drawPath(core, light.copy(alpha = 0.10f * on), blendMode = BlendMode.Plus)
            withTransform({ scale(1f, ry / rx, Offset(cx, cy)) }) { drawCircle(halo, rx * 1.35f, Offset(cx, cy), alpha = on) }
            // socle : tranche sombre puis plateau
            drawOval(Color(0xFF0D0820), Offset(cx - rx, cy - ry + ry * 0.55f), Size(rx * 2f, ry * 2f))
            drawRect(Color(0xFF0D0820), Offset(cx - rx, cy), Size(rx * 2f, ry * 0.55f))
            drawOval(top, Offset(cx - rx, cy - ry), Size(rx * 2f, ry * 2f))
            // rayures qui tournent (le plateau tourne lentement)
            val a0 = t * 0.85f
            for (i in 0 until 14) {
                val a = a0 + i * 0.4488f; val ca = cos(a); val sa = sin(a)
                drawLine(Color.White.copy(alpha = if (sa > 0f) 0.16f else 0.07f), Offset(cx + ca * rx * 0.28f, cy + sa * ry * 0.28f), Offset(cx + ca * rx * 0.93f, cy + sa * ry * 0.93f), rx * 0.03f, StrokeCap.Round)
            }
            drawOval(light.copy(alpha = 0.55f), Offset(cx - rx, cy - ry), Size(rx * 2f, ry * 2f), style = Stroke(rx * 0.018f))
            // lampes du bord qui chassent
            for (i in 0 until 22) {
                val a = i * 0.2856f; val sa = sin(a)
                val ph = ((i + t * 11f) % 22f) / 22f
                val bright = if (ph < 0.18f) 1f else 0.25f
                drawCircle(light.copy(alpha = bright * (if (sa > 0f) 1f else 0.5f) * on), rx * (if (sa > 0f) 0.022f else 0.015f), Offset(cx + cos(a) * rx * 1.0f, cy + sa * ry * 1.0f + ry * 0.28f))
            }
            if (img == null) return@onDrawBehind
            // le bolide : il tombe sur le plateau, s'écrase un peu, puis « tourne » (léger aplatissement) et sautille
            val k = ((t - at) / 0.32f).coerceIn(0f, 1f)
            if (k <= 0f) return@onDrawBehind
            val maxW = rx * 1.25f; val maxH = h * 0.66f
            val sc = min(maxW / img.width, maxH / img.height)
            val dw = img.width * sc; val dh = img.height * sc
            var lift = (1f - k * k) * h * 0.5f
            var sx = 1f; var sy = 1f
            val since = t - at - 0.32f
            if (since >= 0f) {
                val q = (since / 0.3f).coerceIn(0f, 1f); val sq = if (q < 1f) sin(q * 3.1416f) * (1f - q) else 0f
                sy = 1f - 0.22f * sq; sx = 1f + 0.14f * sq
                sx *= 0.93f + 0.07f * cos(t * 1.25f)
                if (since > 0.4f) lift = abs(sin((since - 0.4f) * (if (mood == 2) 5.2f else 3.2f))) * h * (if (mood == 2) 0.05f else 0.018f)
            }
            val baseY = cy + ry * 0.15f
            val air = (lift / (h * 0.1f)).coerceIn(0f, 1f)
            drawOval(Color.Black.copy(alpha = 0.45f * (1f - 0.6f * air)), Offset(cx - dw * 0.42f, baseY - ry * 0.22f), Size(dw * 0.84f, ry * 0.44f))
            withTransform({ translate(cx, baseY - lift); scale(sx, sy, Offset.Zero) }) {
                drawImage(img, dstOffset = IntOffset((-dw / 2f).toInt(), (-dh).toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()), alpha = (k * 2.5f).coerceAtMost(1f), colorFilter = filter)
            }
        }
    })
}

/**
 * La MÉDAILLE du contre-la-montre : elle descend au bout de son ruban, se fait FRAPPER (éclair, éclats), puis se balance ;
 * un reflet passe sur sa face. [medal] 1 bronze, 2 argent, 3 or.
 */
@Composable
private fun MedalShow(medal: Int, clock: MutableFloatState, at: Float, modifier: Modifier) {
    val base = MEDAL_COLORS[(medal - 1).coerceIn(0, 2)]
    val hi = lerp(base, Color.White, 0.5f); val lo = lerp(base, Color.Black, 0.32f); val deep = lerp(base, Color.Black, 0.55f)
    val path = remember { Path() }
    Spacer(modifier.drawWithCache {
        val w = size.width; val h = size.height
        val r = min(w * 0.30f, h * 0.30f)
        val face = Brush.linearGradient(listOf(hi, base, lo), Offset(-r, -r), Offset(r, r))
        val star = Path().apply { for (k in 0 until 10) { val a = -1.5708f + k * 0.62832f; val rr = r * (if (k % 2 == 0) 0.50f else 0.22f)
            if (k == 0) moveTo(cos(a) * rr, sin(a) * rr) else lineTo(cos(a) * rr, sin(a) * rr) }; close() }
        onDrawBehind {
            val t = clock.floatValue
            val k = ((t - at) / 0.5f).coerceIn(0f, 1f)
            if (k <= 0f) return@onDrawBehind
            val restY = h * 0.60f
            val cy = -r * 2f + (restY + r * 2f) * eBack(k)
            val swing = if (k >= 1f) sin((t - at - 0.5f) * 1.9f) * 4f * (0.4f + 0.6f * ((t - at) / 4f).coerceAtMost(1f)) else 0f
            rotate(swing, Offset(w / 2f, 0f)) {
                // le ruban (bleu, blanc, rouge) qui part du haut de l'écran
                val top = cy - r * 0.92f
                for (s in 0..1) {
                    val sg = if (s == 0) -1f else 1f
                    path.rewind(); path.moveTo(w / 2f + sg * r * 1.05f, 0f); path.lineTo(w / 2f + sg * r * 0.45f, 0f); path.lineTo(w / 2f + sg * r * 0.02f, top); path.lineTo(w / 2f + sg * r * 0.52f, top + r * 0.12f); path.close()
                    drawPath(path, if (s == 0) Color(0xFF2E6BD6) else Color(0xFFE0383F))
                    drawPath(path, Color.Black.copy(alpha = 0.18f), style = Stroke(r * 0.02f))
                }
                drawLine(Color.White.copy(alpha = 0.85f), Offset(w / 2f - r * 0.75f, 0f), Offset(w / 2f - r * 0.24f, top), r * 0.08f)
                drawLine(Color.White.copy(alpha = 0.85f), Offset(w / 2f + r * 0.75f, 0f), Offset(w / 2f + r * 0.24f, top), r * 0.08f)
                withTransform({ translate(w / 2f, cy) }) {
                    drawCircle(Color.Black.copy(alpha = 0.35f), r * 1.04f, Offset(r * 0.05f, r * 0.08f))
                    drawCircle(deep, r * 1.02f, Offset.Zero)
                    drawCircle(lo, r, Offset.Zero)
                    for (i in 0 until 28) { val a = i * 0.2244f; drawCircle(hi.copy(alpha = 0.7f), r * 0.035f, Offset(cos(a) * r * 0.91f, sin(a) * r * 0.91f)) }
                    drawCircle(face, r * 0.80f, Offset.Zero)
                    drawCircle(hi, r * 0.80f, Offset.Zero, style = Stroke(r * 0.04f))
                    // l'étoile en relief au centre
                    withTransform({ translate(r * 0.02f, r * 0.04f) }) { drawPath(star, deep.copy(alpha = 0.55f)) }
                    drawPath(star, hi); drawPath(star, lo, style = Stroke(r * 0.03f, join = StrokeJoin.Round))
                    // reflet : une bande claire qui traverse la face (cordes calculées, rien n'est alloué)
                    val ph = ((t - at - 0.6f) * 0.38f) % 1f
                    if (t > at + 0.6f && ph < 0.4f) rotate(-28f, Offset.Zero) {
                        val bx = -r * 0.8f + ph / 0.4f * r * 1.6f
                        for (j in 0..4) { val x = bx + j * r * 0.04f; val hc = r * 0.78f; val half = if (abs(x) < hc) sqrt(hc * hc - x * x) else 0f
                            if (half > 0f) drawLine(Color.White.copy(alpha = 0.32f), Offset(x, -half), Offset(x, half), r * 0.045f) }
                    }
                }
            }
            // la frappe : éclair et étincelles au moment où elle se pose
            val q = (t - at - 0.42f) / 0.45f
            if (q in 0f..1f) {
                val c = Offset(w / 2f, restY)
                drawCircle(Color.White.copy(alpha = 0.55f * (1f - q)), r * (1.1f + 1.0f * q), c, style = Stroke(r * 0.16f * (1f - q) + 1f))
                for (s in 0 until 12) { val a = s * 0.5236f; val r0 = r * (1.15f + 0.8f * q); val r1 = r0 + r * 0.35f * (1f - q)
                    drawLine((if (s % 2 == 0) Color.White else hi).copy(alpha = 1f - q), Offset(c.x + cos(a) * r0, c.y + sin(a) * r0), Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), r * 0.06f, StrokeCap.Round) }
            }
        }
    })
}

// ---- compte, barres de championnat, boutons --------------------------------------------------------------------

/** Une pastille du compte (icône + valeur qui défile) ; elle saute à son tour. */
@Composable
private fun TallyChip(icon: VIc, clock: MutableFloatState, at: Float, value: Int, pattern: String?, tint: Color = Color.White) {
    Row(Modifier.graphicsLayer { val s = slam(clock.floatValue, at, 1.8f, 0.18f); scaleX = s; scaleY = s; alpha = if (s > 0f) 1f else 0f }
        .clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)).padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        VIcon(icon, 18.dp, tint)
        Spacer(Modifier.width(5.dp))
        CountText(clock, at + 0.1f, 0.5f, 0, value, pattern, Color.White, 16f)
    }
}

/**
 * Le PANNEAU DES STANDS : damier en haut, pastilles du compte, puis le SCORE qui défile et claque ; nouveau record =
 * tampon en biais ; sinon le record actuel (avec sa date, les anciennes entrées sans date n'affichent que le score).
 */
@Composable
private fun TallyBoard(clock: MutableFloatState, score: Int, dist: Int, takedowns: Int, coins: Int, missions: Int, boss: Boolean, record: Boolean, stamp: Boolean,
                       best: Int, bestDate: String?, missionTheme: Int, fresh: List<Int>, compact: Boolean, modifier: Modifier) {
    val distPattern = stringResource(R.string.vroum_distance).replace("%1\$d", "%d")
    val chipsAt = TALLY_AT
    var n = 0
    val scoreAt = chipsAt + 0.25f * (2 + (if (takedowns > 0) 1 else 0) + (if (missions > 0) 1 else 0) + (if (boss) 1 else 0)) + 0.1f
    val slamAt = scoreAt + 0.85f
    Column(modifier.clip(RoundedCornerShape(24.dp)).drawBehind {
        // ardoise sombre + liseré de damier en haut
        drawRect(Color(0xE61A1238))
        val c = 7.dp.toPx(); var x = 0f; var i = 0
        while (x < size.width) { for (r in 0..1) drawRect(if ((i + r) % 2 == 0) Color.White.copy(alpha = 0.85f) else Color(0xFF1B1B1B), Offset(x, r * c), Size(c, c)); x += c; i++ }
        // halo doré autour du score quand c'est un record
        if (record) { val k = ((clock.floatValue - slamAt) / 0.4f).coerceIn(0f, 1f); drawRoundRect(V_GOLD.copy(alpha = k * (0.55f + 0.3f * sin(clock.floatValue * 5f))), Offset.Zero, size, CornerRadius(24.dp.toPx()), style = Stroke(3.dp.toPx())) }
    }.padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = if (compact) 8.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ShrinkToFit(Modifier.fillMaxWidth()) { Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            TallyChip(VIc.FLAG, clock, chipsAt + 0.25f * n++, dist, distPattern)
            if (takedowns > 0) TallyChip(VIc.BOLT, clock, chipsAt + 0.25f * n++, takedowns, null)
            TallyChip(VIc.COIN, clock, chipsAt + 0.25f * n++, coins, "+%d", V_GOLD)
            if (missions > 0) TallyChip(VIc.CHECK, clock, chipsAt + 0.25f * n++, missions, "×%d")
            if (boss) TallyChip(VIc.TROPHY, clock, chipsAt + 0.25f * n++, 80, "+%d", V_GOLD)
        } }
        if (missionTheme >= 0) MissionList(missionTheme, Modifier.padding(top = 6.dp), fresh = fresh, t = 99f)
        // le score, et à sa droite le tampon « nouveau record » qui s'abat en biais
        ShrinkToFit(Modifier.fillMaxWidth().padding(top = if (compact) 2.dp else 6.dp)) { Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.graphicsLayer { val s = if (clock.floatValue < slamAt) (if (clock.floatValue > scoreAt) 1f else 0f) else slam(clock.floatValue, slamAt, 1.35f, 0.14f); scaleX = s; scaleY = s }) {
                CountText(clock, scoreAt, 0.85f, 0, score, null, if (record) V_GOLD else Color.White, if (compact) 36f else 46f, shadow = END_SHADOW)
            }
            if (stamp) Box(Modifier.padding(start = 10.dp).graphicsLayer {
                val s = slam(clock.floatValue, slamAt + 0.35f, 2.6f, 0.2f); scaleX = s; scaleY = s; alpha = if (s > 0f) 1f else 0f; rotationZ = -9f
                transformOrigin = TransformOrigin(0.5f, 0.5f) }
                .clip(RoundedCornerShape(10.dp)).background(BAR_ME).border(2.dp, Color.White, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text(stringResource(R.string.new_high_score), color = Color.White, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 13.sp, maxLines = 1,
                    style = TextStyle(fontFamily = VROUM_FONT))
            }
        } }
        if (!record && best > 0) Row(Modifier.graphicsLayer { alpha = ((clock.floatValue - slamAt) / 0.4f).coerceIn(0f, 1f) }, verticalAlignment = Alignment.CenterVertically) {
            VIcon(VIc.TROPHY, 15.dp, V_GOLD)
            Text(" " + stringResource(R.string.vroum_best) + "  $best" + (if (bestDate != null) "  ·  $bestDate" else ""), color = Color.White.copy(alpha = 0.75f), fontWeight = FontWeight.Bold,
                fontSize = 13.sp, maxLines = 1, style = TextStyle(fontFamily = VROUM_FONT))
        }
    }
}

/**
 * CHAMPIONNAT : une barre par bolide, qui se remplit de son total d'avant la course jusqu'au nouveau ([VStandRow.gain]) ;
 * la ligne du joueur est rose-orangé, le podium en or / argent / bronze ; le rival porte son étiquette.
 */
@Composable
private fun PointsBars(spr: VSprites, rows: List<VStandRow>, clock: MutableFloatState, at: Float, rowH: Dp, modifier: Modifier) {
    val maxPts = remember(rows) { (rows.maxOfOrNull { it.total } ?: 1).coerceAtLeast(1) }
    val look = Settings.vroumLook.value
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xE61A1238)).border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
        .padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { i, r ->
            val rowAt = at + i * 0.07f
            val fillAt = at + 0.5f
            Row(Modifier.fillMaxWidth().height(rowH).graphicsLayer { val k = eOut((clock.floatValue - rowAt) / 0.3f); alpha = k; translationX = (1f - k) * 50f * density },
                verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", color = if (r.me) V_PINK else if (i < 3) BAR_TOP[i] else Color.White.copy(alpha = 0.6f), fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic,
                    fontSize = (rowH.value * 0.72f).sp, maxLines = 1, modifier = Modifier.width(18.dp), style = TextStyle(fontFamily = VROUM_FONT))
                spr.vehicles.getOrNull(r.veh)?.let { val p = remember(it) { BitmapPainter(it) }
                    Image(p, null, Modifier.padding(end = 5.dp).fillMaxHeight().width(rowH * 1.25f), contentScale = ContentScale.Fit,
                        colorFilter = if (r.me) paintFilter(vroumPaintOf(r.veh, look)) else null) }
                val from = (r.total - r.gain).coerceAtLeast(0)
                Box(Modifier.weight(1f).fillMaxHeight().padding(vertical = (rowH.value * 0.16f).dp).drawBehind {
                    val k = eOut((clock.floatValue - fillAt - i * 0.05f) / 1.0f)
                    val frac = (from + (r.total - from) * k) / maxPts.toFloat()
                    val rad = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(Color(0x33FFFFFF), Offset.Zero, size, rad)
                    val fw = (size.width * frac).coerceAtLeast(size.height)
                    if (r.me) drawRoundRect(BAR_ME, Offset.Zero, Size(fw, size.height), rad)
                    else drawRoundRect(if (i < 3) BAR_TOP[i] else BAR_OTHER, Offset.Zero, Size(fw, size.height), rad, alpha = 0.9f)
                    drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(size.height * 0.3f, size.height * 0.12f), Size((fw - size.height * 0.6f).coerceAtLeast(0f), size.height * 0.28f), rad)
                    // éclair au bout de la barre quand les points de la course arrivent
                    if (r.gain > 0 && k in 0.02f..0.98f) drawCircle(Color.White.copy(alpha = 0.6f), size.height * 0.7f, Offset(fw, size.height / 2f), blendMode = BlendMode.Plus)
                    if (r.me) drawRoundRect(Color.White, Offset.Zero, Size(fw, size.height), rad, style = Stroke(1.5.dp.toPx()))
                }, contentAlignment = Alignment.CenterEnd) {
                    if (r.rival) Box(Modifier.padding(end = 4.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFFD63A3A)).padding(horizontal = 4.dp)) {
                        Text(stringResource(R.string.vroum_rival), color = Color.White, fontWeight = FontWeight.Black, fontSize = 8.sp, lineHeight = 9.sp, maxLines = 1, style = TextStyle(fontFamily = VROUM_FONT))
                    }
                }
                if (r.gain > 0) Text("+${r.gain}", color = if (r.me) V_GOLD else V_GREEN, fontWeight = FontWeight.Black, fontSize = (rowH.value * 0.55f).sp, maxLines = 1,
                    modifier = Modifier.padding(start = 4.dp).graphicsLayer { alpha = ((clock.floatValue - fillAt - 0.9f) / 0.3f).coerceIn(0f, 1f) }, style = TextStyle(fontFamily = VROUM_FONT))
                CountText(clock, fillAt + i * 0.05f, 1.0f, from, r.total, null, if (r.me) Color.White else Color.White.copy(alpha = 0.9f), rowH.value * 0.66f,
                    Modifier.padding(start = 5.dp).width((rowH.value * 1.5f).dp), shadow = null)
            }
        }
    }
}

/** Bouton secondaire « verre » (icône + texte sur une ligne), qui s'enfonce à l'appui. */
@Composable
private fun EndGlass(label: String, icon: VIc, modifier: Modifier, height: Dp = 54.dp, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    Row(modifier.height(height).graphicsLayer { val k = if (pressed) 0.94f else 1f; scaleX = k; scaleY = k }.clip(shape).background(Color(0x40FFFFFF)).border(2.dp, Color(0x99FFFFFF), shape)
        .pointerInput(Unit) { detectTapGestures(onPress = { pressed = true; val ok = tryAwaitRelease(); pressed = false; if (ok) onClick() }) }
        .padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        VIcon(icon, 20.dp)
        Spacer(Modifier.width(7.dp))
        Box(Modifier.weight(1f, fill = false)) { FitText(label, 18f, weight = FontWeight.Black) }
    }
}

/** Les boutons : un gros bouton principal (qui bat doucement après une défaite), puis les secondaires côte à côte. */
@Composable
private fun EndButtons(clock: MutableFloatState, primary: String, primaryTop: Color, primaryBottom: Color, trail: VIc?, pulse: Boolean, onPrimary: () -> Unit,
                       compact: Boolean, modifier: Modifier, secondary: (@Composable (Modifier) -> Unit)? = null) {
    Column(modifier.graphicsLayer { val k = eOut((clock.floatValue - 0.65f) / 0.4f); alpha = k; translationY = (1f - k) * 60f * density }) {
        ChunkyButton(primary, primaryTop, primaryBottom, Modifier.fillMaxWidth().graphicsLayer {
            if (pulse) { val p = 1f + 0.035f * sin(clock.floatValue * 4.4f).coerceAtLeast(0f); scaleX = p; scaleY = p } },
            height = if (compact) 56.dp else 70.dp, fontSize = if (compact) 23.sp else 28.sp, trail = trail, onClick = onPrimary)
        if (secondary != null) { Spacer(Modifier.height(if (compact) 6.dp else 9.dp)); secondary(Modifier.fillMaxWidth()) }
    }
}

// =====================================================================================================================
// FIN DE COURSE (toutes les parties solo)
// =====================================================================================================================

@Composable
internal fun VroumRaceEnd(spr: VSprites, vehicle: Int, cleared: Boolean, score: Int, dist: Int, record: Boolean, endless: Boolean, diff: Int, timeUp: Boolean, takedowns: Int,
                          gameKey: String, bg: ImageBitmap?, onReplay: () -> Unit, onOther: () -> Unit, onVehicle: () -> Unit, cupLine: String? = null, nextLabel: String? = null,
                          place: Int = 0, results: List<VResult> = emptyList(), standings: List<VStandRow>? = null,
                          coins: Int = 0, wallet: Int = 0, rankUp: Int = -1, themeIdx: Int = 0, fresh: List<Int> = emptyList(),
                          medal: Int = -1, timeText: String? = null, bossBeaten: Boolean = false) {
    val clock = rememberEndClock()
    val stars = if (medal >= 0) medal else vroumStarCount(endless, cleared, score, dist, diff, place)
    // niveau de fête : 2 = grande (record, victoire, or, champion battu), 1 = contente, 0 = gentille (défaite)
    val level = if (record || place == 1 || medal == 3 || bossBeaten) 2 else if (cleared || stars > 0 || place > 0) 1 else 0
    val podium = place > 0 && results.size >= 3
    val look = Settings.vroumLook.value
    val me = spr.fronts.getOrNull(vehicle)
    val filter = remember(vehicle, look) { paintFilter(vroumPaintOf(vehicle, look)) }
    val best = remember(gameKey, record) { HighScores.top(gameKey).firstOrNull() }
    val bestDate = best?.name?.takeIf { END_DATE_RX.matches(it) }
    val podiumOffset = 0.45f
    val fireAt = if (podium && place == 1) PODIUM_WIN_AT + podiumOffset else if (standings == null) 3.1f else 2.0f

    // ---- sons de la mise en scène (aux instants clés, rien à chaque image)
    LaunchedEffect(Unit) {
        delay((SLAM_AT * 1000).toLong() + 240)
        if (level == 2) SoundEngine.playBoom() else SoundEngine.playVvTick(0.7f)
        delay(300)
        for (i in 0 until stars) { SoundEngine.playVvTick(1.2f + 0.25f * i); delay(240) }
        if (medal > 0) SoundEngine.playVvSuccess()
        delay(((TALLY_AT + 1.2f) * 1000).toLong() - 1400)
        SoundEngine.playVvCoin()
        if (level == 2) { delay(700); SoundEngine.playVvFanfare(); if (record) { SoundEngine.playVvYahoo(); Celebration.burst(Party.BIG) } }
    }

    // titre
    val lang = vroumLang()
    val head: @Composable (Modifier, Float) -> Unit = { m, sp ->
        when {
            timeText != null -> EndHeadline(clock, timeText, null, if (stars > 0) MEDAL_COLORS[stars - 1] else Color.White, sp,
                stringResource(if (medal > 0) R.string.vroum_end_lap else R.string.vroum_end_close), level == 2, m)
            place > 0 -> { val (num, suf) = vroumOrdinal(place, lang)
                EndHeadline(clock, num, suf, placeColor(place), sp * 1.25f,
                    stringResource(when { place == 1 -> R.string.vroum_end_victory; place <= 3 -> R.string.vroum_end_podium; else -> R.string.vroum_end_finished }), level == 2, m) }
            record -> EndHeadline(clock, stringResource(R.string.new_high_score), null, V_GOLD, sp * 0.62f,
                stringResource(if (cleared) R.string.vroum_stage_clear else if (timeUp) R.string.gz_time_up else R.string.vroum_out_of_fuel), true, m)
            else -> EndHeadline(clock, stringResource(if (cleared) R.string.vroum_stage_clear else if (timeUp) R.string.gz_time_up else R.string.vroum_out_of_fuel), null, Color.White, sp * 0.5f,
                stringResource(if (cleared || stars > 0) R.string.vroum_end_great else R.string.vroum_end_close), false, m)
        }
    }
    val showpiece: @Composable (Modifier) -> Unit = { m ->
        when {
            podium -> Podium(spr, results, { clock.floatValue - podiumOffset }, m)
            timeText != null && medal > 0 -> MedalShow(medal, clock, STARS_AT, m)
            else -> Turntable(me, filter, clock, 0.75f, level, m)
        }
    }
    val board: @Composable (Modifier, Boolean, Boolean) -> Unit = { m, compact, land ->
        if (standings != null) PointsBars(spr, standings, clock, TALLY_AT, if (compact) 17.dp else 21.dp, m)
        else TallyBoard(clock, score, dist, takedowns, coins, fresh.size, bossBeaten, record, stamp = record && (place > 0 || timeText != null), best = best?.score ?: 0, bestDate = bestDate,
            missionTheme = if (place > 0 && !land) themeIdx else -1, fresh = fresh, compact = compact, modifier = m)
    }
    val buttons: @Composable (Modifier, Boolean) -> Unit = { m, compact ->
        if (nextLabel != null) EndButtons(clock, nextLabel, V_PINK, V_ORANGE, VIc.RIGHT, false, onReplay, compact, m)
        else EndButtons(clock, stringResource(R.string.replay), V_GREEN, V_TEAL, VIc.REPLAY, level == 0 || place >= 4, onReplay, compact, m) { sm ->
            Row(sm, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EndGlass(stringResource(R.string.vroum_route), VIc.MAP, Modifier.weight(1f), if (compact) 46.dp else 54.dp, onOther)
                EndGlass(stringResource(R.string.vroum_vehicle), VIc.WHEEL, Modifier.weight(1f), if (compact) 46.dp else 54.dp, onVehicle)
            }
        }
    }
    // pièces (elles roulent dans le porte-monnaie) et nouveau rang de pilote
    val wallet0 = wallet - coins
    val purse: @Composable (Modifier) -> Unit = { m ->
        Column(m, horizontalAlignment = Alignment.End) {
            val shown by remember { derivedStateOf { wallet0 + (coins * eOut((clock.floatValue - TALLY_AT - 0.6f) / 1.0f)).roundToInt() } }
            if (coins > 0 || wallet > 0) CoinChip(shown)
            if (rankUp >= 0) Row(Modifier.padding(top = 4.dp).graphicsLayer { val s = slam(clock.floatValue, 2.4f, 2f, 0.2f); scaleX = s; scaleY = s; alpha = if (s > 0f) 1f else 0f }
                .clip(RoundedCornerShape(12.dp)).background(VROUM_RANK_COLORS[rankUp]).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                VIcon(VIc.STAR, 13.dp, Color.White)
                Text(" " + stringResource(VROUM_RANK_NAMES[rankUp]), color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp, maxLines = 1, style = TextStyle(fontFamily = VROUM_FONT))
            }
        }
    }
    val cupChip: @Composable () -> Unit = {
        if (cupLine != null) Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xAA000000)).padding(horizontal = 12.dp, vertical = 4.dp)) {
            FitText(cupLine, 14f, color = V_GOLD, weight = FontWeight.Black, italic = true)
        }
    }

    Box(Modifier.fillMaxSize()) {
        EndBackdrop(bg ?: spr.village, clock, if (level == 2) V_GOLD else if (level == 1) V_PINK else TT_BLUE)
        if (level >= 1 && !(podium && place == 1)) EndConfetti(clock, 0.9f, if (level == 2) 80 else 46)
        if (level == 2) EndFireworks(clock, fireAt)
        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { val t = clock.floatValue; translationX = shake(t, SLAM_AT + 0.26f, (if (level == 2) 9f else 5f) * density); translationY = shake(t + 0.05f, SLAM_AT + 0.26f, 4f * density) }) {
            val land = maxWidth > maxHeight
            if (land) Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1.1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    head(Modifier.fillMaxWidth().height(96.dp), 50f)
                    StruckStars(stars, clock, STARS_AT, Modifier.fillMaxWidth().height(38.dp))
                    cupChip()
                    showpiece(Modifier.fillMaxWidth().weight(1f))
                }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    purse(Modifier.fillMaxWidth())
                    Spacer(Modifier.weight(1f))
                    board(Modifier.fillMaxWidth(), true, true)
                    Spacer(Modifier.height(8.dp))
                    buttons(Modifier.fillMaxWidth(), true)
                }
            } else Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                purse(Modifier.fillMaxWidth().height(if (rankUp >= 0) 56.dp else 34.dp))
                head(Modifier.fillMaxWidth().height(if (podium) 104.dp else 116.dp), 56f)
                StruckStars(stars, clock, STARS_AT, Modifier.fillMaxWidth().height(44.dp))
                cupChip()
                showpiece(Modifier.fillMaxWidth().weight(1f))
                board(Modifier.fillMaxWidth(), standings != null || place > 0, false)
                Spacer(Modifier.height(10.dp))
                buttons(Modifier.fillMaxWidth(), false)
            }
        }
        EndFlagWipe(clock)
    }
}

// =====================================================================================================================
// BILAN DE COUPE : le trophée descend dans la lumière, les barres de points du championnat se remplissent, puis le rang
// final tombe ; victoire = rayons, feux d'artifice et confettis. Le coffre surprise s'ouvre APRÈS la cérémonie.
// =====================================================================================================================

@Composable
internal fun VroumCupEnd(spr: VSprites, cupIdx: Int, stars: IntArray, scores: IntArray, rows: List<VStandRow>, onAgain: () -> Unit, onOther: () -> Unit,
                         chest: VChest? = null, onChestOpen: () -> Unit = {}) {
    val cup = CUPS[cupIdx]
    val clock = rememberEndClock()
    var chestDone by remember { mutableStateOf(chest == null) }
    val chestTime by remember { derivedStateOf { clock.floatValue > 4.4f } }
    val rank = rows.indexOfFirst { it.me } + 1
    val global = if (rank > 0) cupRankStars(rank) else cupGlobalStars(stars.sum())
    val level = if (rank == 1 || (rank <= 0 && global >= 3)) 2 else if (rank in 2..3 || global >= 2) 1 else 0
    val barsAt = 1.2f
    val rankAt = 2.75f
    val lang = vroumLang()
    val path = remember { Path() }
    val trophy = spr.cups.getOrNull(cupIdx)?.let { remember(it) { BitmapPainter(it) } }

    LaunchedEffect(Unit) {
        delay(1700); SoundEngine.playVvTick(1.3f)
        delay(((rankAt + 0.26f) * 1000).toLong() - 1700)
        if (level == 2) { SoundEngine.playBoom(); SoundEngine.playVvFanfare() } else SoundEngine.playVvSuccess()
        for (i in 0 until global) { delay(240); SoundEngine.playVvTick(1.2f + 0.25f * i) }
    }

    val trophyBox: @Composable (Modifier) -> Unit = { m ->
        Box(m.drawBehind {
            val t = clock.floatValue; val c = Offset(size.width / 2f, size.height * 0.52f)
            val on = ((t - 0.5f) / 0.8f).coerceIn(0f, 1f)
            drawRays(path, c, size.maxDimension * 0.9f, t, if (level == 2) Color(0xFFFFE08A) else cup.color, on * (if (level == 2) 1f else 0.55f))
            drawCircle(cup.color.copy(alpha = 0.22f * on), size.minDimension * 0.42f, c, blendMode = BlendMode.Plus)
            drawShock(c, t, rankAt + 0.26f, size.minDimension * 0.5f, if (level == 2) V_GOLD else Color.White)
        }, contentAlignment = Alignment.Center) {
            if (trophy != null) Image(trophy, null, Modifier.fillMaxHeight(0.92f).graphicsLayer {
                val t = clock.floatValue; val k = eBack((t - 0.45f) / 0.75f)
                translationY = -(1f - k) * size.height * 1.6f + sin(t * 2.2f) * 4f * density * k
                val pop = if (t > rankAt + 0.26f) 1f + 0.08f * sin(((t - rankAt - 0.26f) / 0.4f).coerceAtMost(1f) * 3.1416f) else 1f
                scaleX = pop; scaleY = pop; rotationZ = sin(t * 1.4f) * 2f * k
            }, contentScale = ContentScale.Fit)
        }
    }
    val rankLine: @Composable (Modifier, Float) -> Unit = { m, sp ->
        if (rank > 0) {
            val (num, suf) = vroumOrdinal(rank, lang)
            Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.graphicsLayer { val s = slam(clock.floatValue, rankAt); scaleX = s; scaleY = s; alpha = if (s > 0f) 1f else 0f }, verticalAlignment = Alignment.Bottom) {
                    Text(num, color = placeColor(rank), fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = sp.sp, lineHeight = (sp * 1.05f).sp, maxLines = 1, style = TextStyle(fontFamily = VROUM_FONT, shadow = END_SHADOW))
                    Text(suf, color = placeColor(rank), fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = (sp * 0.45f).sp, maxLines = 1, modifier = Modifier.padding(bottom = (sp * 0.18f).dp), style = TextStyle(fontFamily = VROUM_FONT, shadow = END_SHADOW))
                    Text("  " + stringResource(R.string.vroum_pts, rows[rank - 1].total), color = Color.White, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = (sp * 0.4f).sp, maxLines = 1,
                        modifier = Modifier.padding(bottom = (sp * 0.2f).dp), style = TextStyle(fontFamily = VROUM_FONT, shadow = END_SHADOW_S))
                }
                Box(Modifier.fillMaxWidth(0.95f).graphicsLayer { val k = eOut((clock.floatValue - rankAt - 0.4f) / 0.35f); alpha = k; translationY = (1f - k) * 12f * density }, contentAlignment = Alignment.Center) {
                    FitText(stringResource(when { rank == 1 -> R.string.vroum_end_victory; rank <= 3 -> R.string.vroum_end_podium; else -> R.string.vroum_end_cup_done }), (sp * 0.42f).coerceAtMost(20f),
                        color = if (rank == 1) V_GOLD else Color.White, weight = FontWeight.Black, italic = true, shadow = END_SHADOW_S)
                }
            }
        } else Box(m, contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.vroum_cup_total) + "  ", color = Color.White, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = (sp * 0.4f).sp, style = TextStyle(fontFamily = VROUM_FONT))
                CountText(clock, rankAt, 0.8f, 0, scores.sum(), null, V_GOLD, sp * 0.6f)
            }
        }
    }
    val buttons: @Composable (Modifier, Boolean) -> Unit = { m, compact ->
        EndButtons(clock, stringResource(R.string.vroum_cup_again), V_GREEN, V_TEAL, VIc.REPLAY, level == 0, onAgain, compact, m) { sm ->
            EndGlass(stringResource(R.string.vroum_cup_other), VIc.TROPHY, sm, if (compact) 46.dp else 54.dp, onOther)
        }
    }

    Box(Modifier.fillMaxSize()) {
        EndBackdrop(spr.cards.getOrNull(cupThemeIdx(cup, 3)), clock, cup.color)
        if (level >= 1) EndConfetti(clock, rankAt + 0.2f, if (level == 2) 90 else 50)
        if (level == 2) EndFireworks(clock, rankAt + 0.3f)
        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { translationX = shake(clock.floatValue, rankAt + 0.26f, (if (level == 2) 9f else 5f) * density) }) {
            val land = maxWidth > maxHeight
            if (land) Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    FitText(stringResource(cup.nameRes).uppercase(), 21f, weight = FontWeight.Black, italic = true, shadow = END_SHADOW)
                    trophyBox(Modifier.fillMaxWidth().weight(1f))
                    rankLine(Modifier.fillMaxWidth(), 36f)
                    StruckStars(global, clock, rankAt + 0.5f, Modifier.fillMaxWidth().height(30.dp))
                }
                Column(Modifier.weight(1.05f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    if (rows.isNotEmpty()) PointsBars(spr, rows, clock, barsAt, 15.dp, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    buttons(Modifier.fillMaxWidth(), true)
                }
            } else Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                FitText(stringResource(cup.nameRes).uppercase(), 30f, weight = FontWeight.Black, italic = true, shadow = END_SHADOW)
                trophyBox(Modifier.fillMaxWidth().weight(1f))
                rankLine(Modifier.fillMaxWidth(), 54f)
                StruckStars(global, clock, rankAt + 0.5f, Modifier.fillMaxWidth().height(46.dp))
                if (rows.isNotEmpty()) PointsBars(spr, rows, clock, barsAt, 21.dp, Modifier.fillMaxWidth().padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                buttons(Modifier.fillMaxWidth(), false)
            }
        }
        EndFlagWipe(clock)
        // le coffre surprise arrive une fois la cérémonie jouée
        if (!chestDone && chest != null && chestTime) ChestOverlay(spr, chest, onOpen = onChestOpen, onDone = { chestDone = true })
    }
}

// =====================================================================================================================
// DUEL À DEUX : le drapeau passe, le trophée tombe dans les rayons de la couleur du gagnant, confettis à ses couleurs.
// =====================================================================================================================

@Composable
internal fun VroumDuelEnd(winner: Int, onReplay: () -> Unit, onRoute: () -> Unit) {
    val clock = rememberEndClock()
    val col = if (winner == 1) V_CYAN else V_PINK
    val palette = remember(winner) { arrayOf(col, Color.White, V_GOLD, lerp(col, Color.White, 0.5f)) }
    val path = remember { Path() }
    LaunchedEffect(Unit) { delay((SLAM_AT * 1000).toLong() + 240); SoundEngine.playVvFanfare() }
    Box(Modifier.fillMaxSize()) {
        EndConfetti(clock, 0.8f, 40, palette)
        Column(Modifier.align(Alignment.Center).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(112.dp).drawBehind {
                val t = clock.floatValue; val c = Offset(size.width / 2f, size.height / 2f)
                drawRays(path, c, size.width * 1.3f, t, col, ((t - SLAM_AT) / 0.5f).coerceIn(0f, 1f), 12)
                drawShock(c, t, SLAM_AT + 0.26f, size.width * 0.45f, col)
            }, contentAlignment = Alignment.Center) {
                Box(Modifier.graphicsLayer { val s = slam(clock.floatValue, SLAM_AT, 2.6f); scaleX = s; scaleY = s; alpha = if (s > 0f) 1f else 0f; rotationZ = sin(clock.floatValue * 2f) * 4f }) {
                    VIcon(VIc.TROPHY, 84.dp)
                }
            }
            Box(Modifier.width(320.dp).graphicsLayer { val s = slam(clock.floatValue, SLAM_AT + 0.2f, 2f); scaleX = s; scaleY = s; alpha = if (s > 0f) 1f else 0f }, contentAlignment = Alignment.Center) {
                FitText(stringResource(R.string.vroum_duel_wins, winner), 32f, color = col, weight = FontWeight.Black, italic = true, shadow = END_SHADOW)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.width(320.dp).graphicsLayer { val k = eOut((clock.floatValue - 0.65f) / 0.4f); alpha = k; translationY = (1f - k) * 40f * density },
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                ChunkyButton(stringResource(R.string.replay), V_GREEN, V_TEAL, Modifier.weight(1.3f), height = 58.dp, fontSize = 22.sp, trail = VIc.REPLAY, onClick = onReplay)
                EndGlass(stringResource(R.string.vroum_route), VIc.MAP, Modifier.weight(1f).padding(bottom = 7.dp), 56.dp, onRoute)
            }
        }
        EndFlagWipe(clock)
    }
}
