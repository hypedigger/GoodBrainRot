package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ---------------------------------------------------------------------------------------------
// Formes du quiz : petits objets en relief (tranche, dégradé, reflet) qui réagissent au doigt
// ---------------------------------------------------------------------------------------------

/** Couleurs franches des formes du quiz (les DeepRainbow, pensées pour du texte, étaient ternes en aplat). */
val ShapeCandy = listOf(
    Color(0xFFFF4D6D), Color(0xFFFF8A1F), Color(0xFFFFC21A), Color(0xFF2FCB6B),
    Color(0xFF12C2B3), Color(0xFF3D8BFF), Color(0xFF9A5CFF), Color(0xFFFF5CA8)
)

/** Polygone aux angles adoucis : la forme reste reconnaissable (un carré reste un carré), sans arêtes sèches. */
private fun roundedPolygon(pts: List<Offset>, radius: (Int) -> Float): Path {
    val path = Path()
    val n = pts.size
    for (i in 0 until n) {
        val p0 = pts[(i + n - 1) % n]; val p1 = pts[i]; val p2 = pts[(i + 1) % n]
        val v0 = p0 - p1; val v2 = p2 - p1
        val l0 = v0.getDistance(); val l2 = v2.getDistance()
        val r = radius(i)
        val a = p1 + v0 * (min(r, l0 * 0.45f) / l0)
        val b = p1 + v2 * (min(r, l2 * 0.45f) / l2)
        if (i == 0) path.moveTo(a.x, a.y) else path.lineTo(a.x, a.y)
        val c1 = a + (p1 - a) * 0.67f; val c2 = b + (p1 - b) * 0.67f
        path.cubicTo(c1.x, c1.y, c2.x, c2.y, b.x, b.y)
    }
    path.close()
    return path
}

private fun ring(c: Offset, count: Int, radiusAt: (Int) -> Float): List<Offset> = List(count) { k ->
    val a = -PI / 2 + k * 2 * PI / count
    Offset(c.x + radiusAt(k) * cos(a).toFloat(), c.y + radiusAt(k) * sin(a).toFloat())
}

/** Contour de la forme, centré sur [c], dans un carré de côté [w]. */
internal fun shapePath(kind: ShapeKind, c: Offset, w: Float): Path = when (kind) {
    ShapeKind.CIRCLE -> Path().apply { addOval(Rect(c, w * 0.40f)) }
    ShapeKind.SQUARE -> {
        val h = w * 0.35f
        roundedPolygon(listOf(c + Offset(-h, -h), c + Offset(h, -h), c + Offset(h, h), c + Offset(-h, h))) { w * 0.06f }
    }
    ShapeKind.TRIANGLE -> roundedPolygon(
        listOf(c + Offset(0f, -w * 0.40f), c + Offset(w * 0.43f, w * 0.33f), c + Offset(-w * 0.43f, w * 0.33f))
    ) { w * 0.07f }
    ShapeKind.STAR -> roundedPolygon(ring(c, 10) { k -> if (k % 2 == 0) w * 0.44f else w * 0.205f }) { k ->
        if (k % 2 == 0) w * 0.055f else w * 0.03f
    }
    ShapeKind.HEART -> {
        val s = w * 0.98f
        Path().apply {
            moveTo(c.x, c.y + s * 0.38f)
            cubicTo(c.x - s * 0.62f, c.y - s * 0.06f, c.x - s * 0.32f, c.y - s * 0.53f, c.x, c.y - s * 0.16f)
            cubicTo(c.x + s * 0.32f, c.y - s * 0.53f, c.x + s * 0.62f, c.y - s * 0.06f, c.x, c.y + s * 0.38f)
            close()
        }
    }
    ShapeKind.MOON -> {
        val full = Path().apply { addOval(Rect(c + Offset(-w * 0.05f, 0f), w * 0.40f)) }
        val bite = Path().apply { addOval(Rect(c + Offset(w * 0.14f, -w * 0.11f), w * 0.34f)) }
        Path.combine(PathOperation.Difference, full, bite)
    }
    ShapeKind.RECTANGLE -> {
        val hw = w * 0.42f; val hh = w * 0.25f
        roundedPolygon(listOf(c + Offset(-hw, -hh), c + Offset(hw, -hh), c + Offset(hw, hh), c + Offset(-hw, hh))) { w * 0.055f }
    }
    ShapeKind.HEXAGON -> roundedPolygon(ring(c, 6) { w * 0.41f }) { w * 0.05f }
    ShapeKind.OVAL -> Path().apply { addOval(Rect(c.x - w * 0.42f, c.y - w * 0.26f, c.x + w * 0.42f, c.y + w * 0.26f)) }
}

/** Petite étincelle à quatre branches. */
internal fun DrawScope.drawSparkle(center: Offset, r: Float, color: Color) {
    if (r <= 0.5f) return
    val p = Path()
    for (k in 0 until 8) {
        val a = k * PI / 4
        val rr = if (k % 2 == 0) r else r * 0.30f
        val x = center.x + rr * cos(a).toFloat(); val y = center.y + rr * sin(a).toFloat()
        if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, color)
}

/** Remplissage irisé des autocollants (mêmes pastels que les lettres et chiffres : rose, jaune, menthe, ciel, lilas). */
private val StickerIris = listOf(
    Color(0xFFFF9DBD), Color(0xFFFFE17E), Color(0xFFA2EDBE), Color(0xFF8ECDFF), Color(0xFFBB9EFF)
)
/** Contour des autocollants : le violet nuit des lettres et chiffres. */
private val StickerInk = Color(0xFF3A1D5C)

/** Tache de peinture : un rond aux bords doucement ondulés et deux gouttelettes (quiz des couleurs). */
private fun blobPath(c: Offset, w: Float, seed: Int): Path {
    val rnd = Random(seed)
    val ph = rnd.nextFloat() * 6.283f
    val lobes = 6 + seed % 2
    val r0 = w * 0.33f
    val main = Path()
    val n = 72
    for (k in 0..n) {
        val a = k * 2f * PI.toFloat() / n
        val r = r0 * (1f + 0.075f * sin(lobes * a + ph) + 0.03f * sin(3f * a + ph * 1.7f))
        val x = c.x + r * cos(a); val y = c.y + r * sin(a)
        if (k == 0) main.moveTo(x, y) else main.lineTo(x, y)
    }
    main.close()
    // deux gouttelettes détachées, du côté opposé l'une de l'autre
    val a1 = ph + 0.6f; val a2 = ph + 3.6f
    main.addOval(Rect(Offset(c.x + w * 0.43f * cos(a1), c.y + w * 0.43f * sin(a1)), w * 0.055f))
    main.addOval(Rect(Offset(c.x + w * 0.44f * cos(a2), c.y + w * 0.44f * sin(a2)), w * 0.035f))
    return main
}

/**
 * Autocollant « gonflé », dans le style des lettres et chiffres du quiz : liseré blanc, contour violet nuit,
 * remplissage en dégradé, volume (bords plus sombres, centre clair), reflets brillants sur le haut.
 */
private fun DrawScope.drawSticker(path: Path, fill: Brush, w: Float, glint: Float) {
    val b = path.getBounds()
    // ombre très douce sous l'autocollant
    translate(0f, w * 0.018f) {
        drawPath(path, Color(0x163A1D5C), style = Stroke(width = w * 0.15f, join = StrokeJoin.Round))
    }
    // liseré blanc (l'autocollant découpé)
    drawPath(path, Color.White, style = Stroke(width = w * 0.13f, join = StrokeJoin.Round))
    drawPath(path, fill)
    clipPath(path) {
        // volume : bas-droite plus sombre, haut-gauche brillant, centre clair
        val d = w * 0.045f
        val shifted = Path().apply { addPath(path, Offset(-d * 0.8f, -d)) }
        drawPath(Path.combine(PathOperation.Difference, path, shifted), Color(0x2E3A1D5C))
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.38f), Color.Transparent),
                center = Offset(b.center.x - b.width * 0.06f, b.center.y - b.height * 0.10f),
                radius = maxOf(b.width, b.height) * 0.45f
            ),
            radius = maxOf(b.width, b.height) * 0.45f,
            center = Offset(b.center.x - b.width * 0.06f, b.center.y - b.height * 0.10f)
        )
        val inner = Path().apply { addPath(path, Offset(d * 0.55f, d * 0.75f)) }
        drawPath(Path.combine(PathOperation.Difference, path, inner), Color.White.copy(alpha = 0.62f))
        // petit reflet ovale, en haut à gauche
        val hx = b.left + b.width * 0.30f; val hy = b.top + b.height * 0.24f
        rotate(-35f, pivot = Offset(hx, hy)) {
            drawOval(Color.White.copy(alpha = 0.85f), topLeft = Offset(hx - w * 0.055f, hy - w * 0.022f), size = Size(w * 0.11f, w * 0.044f))
        }
        drawCircle(Color.White.copy(alpha = 0.85f), radius = w * 0.016f, center = Offset(hx + w * 0.085f, hy - w * 0.035f))
        // toucher : une bande de lumière traverse l'autocollant
        if (glint < 1f) {
            val bw = b.width * 0.30f
            val x = b.left - bw * 1.6f + (b.width + bw * 3.2f) * glint
            rotate(18f, pivot = Offset(x, b.center.y)) {
                drawRect(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.75f * (1f - glint * glint)), Color.Transparent),
                        startX = x - bw / 2f, endX = x + bw / 2f
                    ),
                    topLeft = Offset(x - bw / 2f, b.top - b.height),
                    size = Size(bw, b.height * 3f)
                )
            }
        }
    }
    // contour violet nuit
    drawPath(path, StickerInk, style = Stroke(width = w * 0.034f, join = StrokeJoin.Round))
}

/**
 * Autocollant animé du quiz : s'enfonce sous le doigt ([pressed]) ; à chaque toucher ([poke] augmente)
 * il rebondit comme de la gelée, un reflet le traverse et quelques étincelles s'en échappent.
 * Tout part de la frappe et va jusqu'au bout : rien ne reste affiché une fois le doigt levé.
 */
@Composable
private fun StickerToy(
    pressed: Boolean, poke: Int, sparkleSeed: Int, sparkleColor: Color, modifier: Modifier,
    build: (c: Offset, w: Float) -> Pair<Path, Brush>
) {
    val sink by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 700f),
        label = "stickerSink"
    )
    val wobble = remember { Animatable(0f) }
    val fx = remember { Animatable(1f) }   // 0 → 1 : reflet qui traverse + étincelles ; 1 = au repos
    LaunchedEffect(poke) {
        if (poke > 0) {
            launch { wobble.snapTo(1f); wobble.animateTo(0f, spring(dampingRatio = 0.26f, stiffness = 240f)) }
            fx.snapTo(0f)
            fx.animateTo(1f, tween(640, easing = LinearOutSlowInEasing))
        }
    }
    Canvas(modifier = modifier) {
        val w = size.minDimension
        val c = center
        val (path, fill) = build(c, w)
        val b = path.getBounds()
        val wob = wobble.value
        val k = 1f - 0.07f * sink.coerceIn(0f, 1.2f)
        scale(k * (1f + 0.09f * wob), k * (1f - 0.10f * wob), pivot = Offset(c.x, b.bottom)) {
            drawSticker(path, fill, w, fx.value)
        }
        // toucher : étincelles qui s'échappent
        val f = fx.value
        if (f < 1f) {
            val rnd = Random(poke * 7919 + sparkleSeed)
            repeat(7) { i ->
                val a = (i / 7f + rnd.nextFloat() * 0.09f) * 2f * PI.toFloat()
                val d = w * (0.38f + (0.18f + 0.10f * rnd.nextFloat()) * f)
                val r = w * (0.045f + 0.035f * rnd.nextFloat()) * (1f - f) * (0.6f + 0.4f * sin(f * 9f + i))
                drawSparkle(
                    Offset(c.x + d * cos(a), c.y + d * sin(a)), abs(r),
                    (if (i % 3 == 0) Color(0xFFFFC93D) else sparkleColor).copy(alpha = (1f - f).coerceIn(0f, 1f))
                )
            }
        }
    }
}

/** Forme du quiz : autocollant irisé (toutes les formes ont le même remplissage : on les reconnaît à leur forme). */
@Composable
fun ShapeToy(kind: ShapeKind, pressed: Boolean, poke: Int, modifier: Modifier = Modifier) {
    StickerToy(pressed, poke, kind.ordinal, Color.White, modifier) { c, w ->
        val path = shapePath(kind, c, w * 0.93f)
        val b = path.getBounds()
        path to Brush.linearGradient(StickerIris, start = Offset(b.right, b.top), end = Offset(b.left, b.bottom))
    }
}

/** Couleur du quiz : tache de peinture brillante de cette couleur, en autocollant. */
@Composable
fun ColorBlobToy(color: Color, seed: Int, pressed: Boolean, poke: Int, modifier: Modifier = Modifier) {
    StickerToy(pressed, poke, seed, lerp(color, Color.White, 0.45f), modifier) { c, w ->
        val path = blobPath(c, w * 0.92f, seed)
        val b = path.getBounds()
        path to Brush.verticalGradient(
            listOf(lerp(color, Color.White, 0.30f), color, lerp(color, Color.Black, 0.10f)),
            startY = b.top, endY = b.bottom
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Bonne réponse : cadre doré + pastille « coché » sur la case, et gerbe de confettis dessinés
// ---------------------------------------------------------------------------------------------

/**
 * Posé sur la case gagnante : halo et cadre dorés parcourus par un éclat, pastille verte dont la coche se trace.
 * N'existe que le temps de la réponse (la case suivante le retire).
 */
@Composable
fun WinFrame(modifier: Modifier = Modifier, corner: Dp = 20.dp) {
    val pop = remember { Animatable(0f) }
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { sweep.animateTo(1f, tween(1250, easing = LinearOutSlowInEasing)) }
        delay(90)
        pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f))
    }
    Canvas(modifier = modifier) {
        val gold = Color(0xFFFFC93D)
        val r = corner.toPx()
        val sw = 5.dp.toPx()
        val a = (sweep.value * 5f).coerceAtMost(1f)
        // halo
        for (i in 1..3) {
            val e = sw * 0.55f * i
            drawRoundRect(
                gold.copy(alpha = 0.20f * a / i),
                topLeft = Offset(-e, -e), size = Size(size.width + 2 * e, size.height + 2 * e),
                cornerRadius = CornerRadius(r + e, r + e), style = Stroke(width = sw * 1.2f)
            )
        }
        // cadre doré, traversé une fois par un éclat blanc
        val span = size.width + size.height
        val gx = -span * 0.4f + span * 1.8f * sweep.value
        drawRoundRect(
            Brush.linearGradient(
                listOf(gold, gold, Color.White, gold, Color(0xFFFFA928)),
                start = Offset(gx - span * 0.35f, 0f), end = Offset(gx + span * 0.35f, span * 0.35f)
            ),
            topLeft = Offset(sw / 2f, sw / 2f), size = Size(size.width - sw, size.height - sw),
            cornerRadius = CornerRadius(r - sw / 2f, r - sw / 2f), style = Stroke(width = sw), alpha = a
        )

        // pastille « coché »
        val pv = pop.value
        if (pv > 0.01f) {
            val br = min(size.width, size.height) * 0.15f
            val bc = Offset(size.width - br * 1.28f, br * 1.28f)
            scale(pv, pv, pivot = bc) {
                drawCircle(Color.Black.copy(alpha = 0.18f), br * 1.12f, bc + Offset(0f, br * 0.14f))
                drawCircle(Color.White, br * 1.14f, bc)
                drawCircle(
                    Brush.verticalGradient(listOf(Color(0xFF54E391), Color(0xFF1FA956)), startY = bc.y - br, endY = bc.y + br),
                    br, bc
                )
                val check = Path().apply {
                    moveTo(bc.x - br * 0.44f, bc.y + br * 0.04f)
                    lineTo(bc.x - br * 0.12f, bc.y + br * 0.36f)
                    lineTo(bc.x + br * 0.48f, bc.y - br * 0.30f)
                }
                val pm = PathMeasure().apply { setPath(check, false) }
                val drawn = Path()
                pm.getSegment(0f, pm.length * ((pv - 0.25f) / 0.6f).coerceIn(0f, 1f), drawn, true)
                drawPath(drawn, Color.White, style = Stroke(width = br * 0.26f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

private class Confetto(
    val dirX: Float, val dirY: Float, val speed: Float, val size: Float, val color: Color, val kind: Int,
    val rot0: Float, val spin: Float, val flip0: Float, val flipSpeed: Float
)

private val ConfettiColors = ShapeCandy + Color.White

internal fun goldStar(c: Offset, r: Float): Path = roundedPolygon(ring(c, 10) { k -> if (k % 2 == 0) r else r * 0.48f }) { k ->
    if (k % 2 == 0) r * 0.14f else r * 0.06f
}

/**
 * Bonne réponse : traits d'éclat et ondes autour de la case [tile], gerbe de confettis de papier (ils tournent,
 * se retournent et retombent), puis trois étoiles dorées filent vers le score ([scoreAt]). Positions en pixels
 * dans la racine de la fenêtre. Dure 1,5 s puis ne dessine plus rien.
 */
@Composable
fun CorrectCelebration(trigger: Int, tile: Rect, scoreAt: Offset, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(1500, easing = LinearEasing))
        }
    }
    val bits = remember(trigger) {
        val rnd = Random(trigger * 31 + 7)
        List(48) {
            // tout autour, avec une préférence vers le haut
            val a = rnd.nextFloat() * 2f * PI.toFloat()
            val dx = cos(a); val dy = sin(a) - 0.35f
            val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.2f)
            Confetto(
                dirX = dx / len, dirY = dy / len,
                speed = 2.2f + rnd.nextFloat() * 3.4f, size = 0.030f + rnd.nextFloat() * 0.034f,
                color = ConfettiColors[rnd.nextInt(ConfettiColors.size)], kind = rnd.nextInt(4),
                rot0 = rnd.nextFloat() * 360f, spin = (rnd.nextFloat() - 0.5f) * 900f,
                flip0 = rnd.nextFloat() * 6.28f, flipSpeed = 6f + rnd.nextFloat() * 9f
            )
        }
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    Canvas(modifier = modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
        val p = progress.value
        if (trigger == 0 || p >= 1f || tile.isEmpty) return@Canvas
        val t = p * 1.5f                                   // secondes écoulées
        val c = tile.center - origin
        val u = min(tile.width, tile.height)
        val gold = Color(0xFFFFC93D)

        // ondes
        for (i in 0..1) {
            val e = ((t - i * 0.14f) / 0.55f).coerceIn(0f, 1f)
            if (e > 0f && e < 1f) {
                val ease = 1f - (1f - e) * (1f - e)
                drawCircle(
                    (if (i == 0) gold else Color.White).copy(alpha = 0.75f * (1f - e)),
                    radius = u * (0.56f + 0.62f * ease), center = c,
                    style = Stroke(width = u * 0.045f * (1f - e) + 1f)
                )
            }
        }
        // traits d'éclat
        val le = (t / 0.42f).coerceIn(0f, 1f)
        if (le < 1f) {
            val ease = 1f - (1f - le) * (1f - le)
            for (k in 0 until 14) {
                val a = (k / 14f) * 2f * PI.toFloat() + 0.2f
                val r1 = u * (0.66f + 0.42f * ease)
                val r2 = r1 + u * (if (k % 2 == 0) 0.20f else 0.11f) * (1f - le * 0.6f)
                drawLine(
                    (if (k % 2 == 0) gold else Color(0xFFFF8A1F)).copy(alpha = 1f - le),
                    Offset(c.x + r1 * cos(a), c.y + r1 * sin(a)), Offset(c.x + r2 * cos(a), c.y + r2 * sin(a)),
                    strokeWidth = u * 0.032f, cap = StrokeCap.Round
                )
            }
        }
        // confettis : freinés par l'air, puis ils retombent en tournant
        val drag = 2.4f
        val travel = (1f - exp(-drag * t)) / drag
        val fade = ((1f - p) / 0.28f).coerceIn(0f, 1f)
        for (bit in bits) {
            val d = u * (0.34f + bit.speed * travel)
            val x = c.x + bit.dirX * d
            val y = c.y + bit.dirY * d + u * 0.95f * t * t
            val s = u * bit.size
            val flip = cos(bit.flip0 + bit.flipSpeed * t)
            val shade = if (flip < 0f) lerp(bit.color, Color.Black, 0.18f) else bit.color   // l'envers est plus sombre
            withTransform({
                translate(x, y)
                rotate(bit.rot0 + bit.spin * t, pivot = Offset.Zero)
                scale(1f, abs(flip).coerceAtLeast(0.14f), pivot = Offset.Zero)
            }) {
                when (bit.kind) {
                    0 -> drawCircle(shade, s * 0.62f, Offset.Zero, alpha = fade)
                    1 -> drawRoundRect(shade, Offset(-s * 1.5f, -s * 0.32f), Size(s * 3f, s * 0.64f), CornerRadius(s * 0.3f, s * 0.3f), alpha = fade)
                    else -> drawRoundRect(shade, Offset(-s, -s * 0.6f), Size(s * 2f, s * 1.2f), CornerRadius(s * 0.2f, s * 0.2f), alpha = fade)
                }
            }
        }
        // trois étoiles filent vers le score
        val target = scoreAt - origin
        if (scoreAt != Offset.Zero) {
            for (i in 0..2) {
                val e = ((t - 0.28f - i * 0.13f) / 0.72f)
                if (e <= 0f) continue
                if (e < 1f) {
                    val k = e * e * (3f - 2f * e)
                    val start = c + Offset((i - 1) * u * 0.24f, -u * 0.18f)
                    val mid = (start + target) / 2f + Offset((i - 1) * u * 0.55f - u * 0.3f, -u * 0.25f)
                    val q = 1f - k
                    val pos = start * (q * q) + mid * (2f * q * k) + target * (k * k)
                    val r = u * 0.15f * (1f - 0.5f * k) * min(1f, e * 6f)
                    rotate(k * 300f + i * 40f, pivot = pos) {
                        val star = goldStar(pos, r)
                        drawPath(star, Color(0xFFE08A00), style = Stroke(width = r * 0.22f, join = StrokeJoin.Round))
                        drawPath(star, Brush.verticalGradient(listOf(Color(0xFFFFE680), Color(0xFFFFB81F)), startY = pos.y - r, endY = pos.y + r))
                    }
                } else {
                    // arrivée : un petit éclat sur le score
                    val h = ((e - 1f) / 0.3f)
                    if (h < 1f) drawCircle(gold.copy(alpha = 0.8f * (1f - h)), radius = u * (0.06f + 0.16f * h), center = target, style = Stroke(width = u * 0.025f * (1f - h) + 1f))
                }
            }
        }
    }
}

/** Forme simple en aplat (étoiles des écrans de fin de l'arcade et des leçons). */
@Composable
fun ShapeView(kind: ShapeKind, color: Color, backgroundColor: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.minDimension
        val c = center
        when (kind) {
            ShapeKind.CIRCLE -> drawCircle(color, w * 0.42f, c)
            ShapeKind.SQUARE -> drawRect(
                color,
                topLeft = Offset(c.x - w * 0.38f, c.y - w * 0.38f),
                size = Size(w * 0.76f, w * 0.76f)
            )
            ShapeKind.TRIANGLE -> {
                val path = Path().apply {
                    moveTo(c.x, c.y - w * 0.42f)
                    lineTo(c.x - w * 0.44f, c.y + w * 0.34f)
                    lineTo(c.x + w * 0.44f, c.y + w * 0.34f)
                    close()
                }
                drawPath(path, color)
            }
            ShapeKind.STAR -> {
                val path = Path()
                for (k in 0 until 10) {
                    val r = if (k % 2 == 0) w * 0.45f else w * 0.19f
                    val angle = -Math.PI / 2 + k * Math.PI / 5
                    val x = c.x + (r * cos(angle)).toFloat()
                    val y = c.y + (r * sin(angle)).toFloat()
                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, color)
            }
            ShapeKind.HEART -> {
                val s = w * 0.85f
                val path = Path().apply {
                    moveTo(c.x, c.y + s * 0.36f)
                    cubicTo(c.x - s * 0.62f, c.y - s * 0.08f, c.x - s * 0.32f, c.y - s * 0.55f, c.x, c.y - s * 0.18f)
                    cubicTo(c.x + s * 0.32f, c.y - s * 0.55f, c.x + s * 0.62f, c.y - s * 0.08f, c.x, c.y + s * 0.36f)
                    close()
                }
                drawPath(path, color)
            }
            ShapeKind.MOON -> {
                drawCircle(color, w * 0.42f, c)
                drawCircle(backgroundColor, w * 0.36f, Offset(c.x + w * 0.2f, c.y - w * 0.12f))
            }
            ShapeKind.RECTANGLE -> drawRect(
                color,
                topLeft = Offset(c.x - w * 0.44f, c.y - w * 0.27f),
                size = Size(w * 0.88f, w * 0.54f)
            )
            ShapeKind.HEXAGON -> {
                val path = Path()
                for (k in 0 until 6) {
                    val angle = -Math.PI / 2 + k * Math.PI / 3
                    val x = c.x + (w * 0.43f * cos(angle)).toFloat()
                    val y = c.y + (w * 0.43f * sin(angle)).toFloat()
                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, color)
            }
            ShapeKind.OVAL -> drawOval(
                color,
                topLeft = Offset(c.x - w * 0.44f, c.y - w * 0.27f),
                size = Size(w * 0.88f, w * 0.54f)
            )
        }
    }
}
