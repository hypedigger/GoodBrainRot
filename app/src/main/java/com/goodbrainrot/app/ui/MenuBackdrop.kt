package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Familles de petits objets qui flottent dans un menu
private const val K_BALLOON = 0     // ballons qui montent (accueil) : on les éclate en les touchant
private const val K_NOTE = 1        // notes de musique en relief qui tournent sur elles-mêmes
private const val K_BUTTERFLY = 2   // papillons qui battent des ailes
private const val K_BLOCK = 3       // cubes à formes qui culbutent
private const val K_BIRD = 4        // petits oiseaux ronds qui traversent le ciel
private const val K_STAR = 5        // étoiles en relief qui tournent
private const val K_CRAYON = 6      // crayons gras qui tombent en roulant

/**
 * Thème d'un menu : son décor dessiné au crayon gras et au pastel (même main que la Pluie d'étoiles),
 * une image par orientation, et la famille de petits objets animés qui y flottent.
 */
enum class MenuTheme(val portrait: Int, val landscape: Int, internal val kind: Int) {
    HOME(R.drawable.menu_home_p, R.drawable.menu_home_l, K_BALLOON),
    MUSIC(R.drawable.menu_music_p, R.drawable.menu_music_l, K_NOTE),
    RECOGNIZE(R.drawable.menu_recog_p, R.drawable.menu_recog_l, K_BUTTERFLY),
    DEVINE(R.drawable.menu_devine_p, R.drawable.menu_devine_l, K_BLOCK),
    LISTEN(R.drawable.menu_listen_p, R.drawable.menu_listen_l, K_BIRD),
    GAMES(R.drawable.menu_games_p, R.drawable.menu_games_l, K_STAR),
    CREATE(R.drawable.menu_create_p, R.drawable.menu_create_l, K_CRAYON)
}

fun menuThemeFor(hubRoute: String): MenuTheme = when (hubRoute) {
    Routes.HUB_MUSIC -> MenuTheme.MUSIC
    Routes.HUB_GUESS -> MenuTheme.RECOGNIZE
    Routes.HUB_DEVINE -> MenuTheme.DEVINE
    Routes.HUB_LISTEN -> MenuTheme.LISTEN
    Routes.HUB_GAMES -> MenuTheme.GAMES
    Routes.HUB_CREATE -> MenuTheme.CREATE
    else -> MenuTheme.HOME
}

/**
 * Fond d'un menu : le décor du thème, puis ses petits objets animés, puis le [content] par-dessus.
 * Toucher un objet (dans un endroit libre de l'écran) le fait réagir : le ballon éclate, les autres
 * sursautent en tournant, avec une gerbe d'étincelles.
 */
@Composable
fun MenuBackdrop(theme: MenuTheme, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val dp = LocalDensity.current.density
    val field = remember(theme) { FloatField(theme.kind) }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(field) {
        var last = 0L
        while (true) withFrameNanos { t ->
            val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceIn(0f, 0.05f)
            last = t
            field.step(dt)
            tick = t
        }
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()   // (un ballon qui sort par le haut ne doit pas passer sur la barre d'état)
            // (les tuiles et les boutons consomment leur appui : seuls les touchers « dans le décor » arrivent ici)
            .pointerInput(field) { detectTapGestures(onTap = { field.tap(it.x, it.y) }) }
    ) {
        Image(
            painter = painterResource(if (maxWidth > maxHeight) theme.landscape else theme.portrait),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = BiasAlignment(0f, 0.7f),   // les collines du bas restent visibles
            modifier = Modifier.fillMaxSize()
        )
        Canvas(Modifier.fillMaxSize()) {
            tick   // (lu ici : seule la phase de dessin est rejouée à chaque image, pas la composition)
            field.layout(size.width, size.height, dp)
            field.draw(this)
        }
        content()
    }
}

/** Pastille de verre dépoli (même famille que le bouton retour) : garde les textes lisibles sur un décor. */
fun Modifier.menuGlass(radius: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .shadow(4.dp, shape, clip = false, ambientColor = Color(0x22000000), spotColor = Color(0x33000000))
        .clip(shape)
        .background(Brush.verticalGradient(listOf(Color(0xE0FFFFFF), Color(0xBDFFFFFF))))
        .border(1.dp, Color(0xE6FFFFFF), shape)
}

// ------------------------------------------------------------------------------------------------
// Couleurs et formes (unités : un objet tient dans un rayon de 100, mis à l'échelle au dessin)
// ------------------------------------------------------------------------------------------------

private class Tint(val base: Color) {
    val light = lerp(base, Color.White, 0.55f)
    val dark = lerp(base, Color.Black, 0.30f)
    /** Boule éclairée d'en haut à gauche. */
    val sphere = Brush.radialGradient(0f to light, 0.5f to base, 1f to dark, center = Offset(-34f, -40f), radius = 160f)
    /** Face avant d'un objet en relief (plus claire en haut). */
    val face = Brush.verticalGradient(listOf(light, base), startY = -100f, endY = 100f)
    /** Cylindre couché (crayon) : arêtes sombres, reflet au milieu. */
    val cyl = Brush.verticalGradient(0f to dark, 0.28f to base, 0.46f to light, 0.7f to base, 1f to dark, startY = -26f, endY = 26f)
}

private val TINTS = arrayOf(
    Tint(Color(0xFFFF6B8B)), Tint(Color(0xFFFFA24A)), Tint(Color(0xFFFFD23F)),
    Tint(Color(0xFF5ED38A)), Tint(Color(0xFF58B4FF)), Tint(Color(0xFFB486FF))
)
private val GOLD_TINT = Tint(Color(0xFFFFCF3F))
private val INK = Color(0xFF4A3B57)

private object MenuShapes {
    val star = Path().apply {
        for (k in 0 until 10) {
            val r = if (k % 2 == 0) 100f else 46f
            val a = (-90f + k * 36f) * (PI.toFloat() / 180f)
            if (k == 0) moveTo(r * cos(a), r * sin(a)) else lineTo(r * cos(a), r * sin(a))
        }
        close()
    }
    val starInner = Path().apply {
        for (k in 0 until 10) {
            val r = if (k % 2 == 0) 56f else 26f
            val a = (-90f + k * 36f) * (PI.toFloat() / 180f)
            if (k == 0) moveTo(r * cos(a), r * sin(a)) else lineTo(r * cos(a), r * sin(a))
        }
        close()
    }
    val note = Path().apply {
        addOval(Rect(-72f, 28f, 16f, 98f))
        addRect(Rect(0f, -98f, 16f, 64f))
        moveTo(16f, -98f); cubicTo(34f, -62f, 84f, -54f, 72f, -6f); cubicTo(66f, -36f, 38f, -44f, 16f, -50f); close()
    }
    val wing = Path().apply {
        addOval(Rect(6f, -98f, 100f, -4f))
        addOval(Rect(6f, 0f, 76f, 70f))
    }
    val knot = Path().apply { moveTo(0f, 96f); lineTo(-15f, 122f); lineTo(15f, 122f); close() }
    val spark = Path().apply {
        moveTo(0f, -100f); lineTo(18f, -18f); lineTo(100f, 0f); lineTo(18f, 18f)
        lineTo(0f, 100f); lineTo(-18f, 18f); lineTo(-100f, 0f); lineTo(-18f, -18f); close()
    }
    val tail = Path().apply { moveTo(-58f, 0f); lineTo(-124f, -30f); lineTo(-112f, 26f); close() }
    val beak = Path().apply { moveTo(62f, -12f); lineTo(106f, 4f); lineTo(62f, 18f); close() }
    val birdWing = Path().apply { addOval(Rect(-52f, 0f, 26f, 62f)) }
    val crayonTip = Path().apply { moveTo(68f, -26f); lineTo(122f, -6f); lineTo(122f, 6f); lineTo(68f, 26f); close() }

    /** Formes dessinées sur les faces des cubes (carré unité de -1 à 1). */
    val symbols = arrayOf(
        Path().apply { addOval(Rect(-0.56f, -0.56f, 0.56f, 0.56f)) },
        Path().apply { moveTo(0f, -0.6f); lineTo(0.62f, 0.5f); lineTo(-0.62f, 0.5f); close() },
        Path().apply { addRect(Rect(-0.5f, -0.5f, 0.5f, 0.5f)) },
        Path().apply {
            for (k in 0 until 10) {
                val r = if (k % 2 == 0) 0.66f else 0.3f
                val a = (-90f + k * 36f) * (PI.toFloat() / 180f)
                if (k == 0) moveTo(r * cos(a), r * sin(a)) else lineTo(r * cos(a), r * sin(a))
            }
            close()
        },
        Path().apply { addRect(Rect(-0.6f, -0.18f, 0.6f, 0.18f)); addRect(Rect(-0.18f, -0.6f, 0.18f, 0.6f)) },
        Path().apply {
            moveTo(0f, 0.6f); cubicTo(-0.9f, 0.05f, -0.6f, -0.7f, 0f, -0.28f); cubicTo(0.6f, -0.7f, 0.9f, 0.05f, 0f, 0.6f); close()
        }
    )
    val roundJoin = Stroke(width = 12f, join = StrokeJoin.Round)
}

// ------------------------------------------------------------------------------------------------
// Les objets flottants d'un menu : simulation (pas d'allocation par image) et dessin
// ------------------------------------------------------------------------------------------------

private class FloatField(private val kind: Int) {
    private val n = if (kind == K_BIRD) 6 else if (kind == K_BALLOON) 8 else 9
    private val x = FloatArray(n); private val y = FloatArray(n)
    private val vx = FloatArray(n); private val vy = FloatArray(n)
    private val rad = FloatArray(n)         // rayon à l'écran (px)
    private val depth = FloatArray(n)       // 0 = loin (petit, pâle, lent) … 1 = près
    private val phase = FloatArray(n)
    private val spin = FloatArray(n); private val spinV = FloatArray(n)
    private val col = IntArray(n)
    private val pop = FloatArray(n) { -1f } // temps écoulé depuis le toucher (-1 : au repos)
    private var w = 0f; private var h = 0f; private var dp = 1f
    private val rnd = java.util.Random(4242L + kind * 31L)
    private val quad = Path()
    private val m = Matrix()

    // étincelles
    private val pn = 48
    private val px = FloatArray(pn); private val py = FloatArray(pn)
    private val pvx = FloatArray(pn); private val pvy = FloatArray(pn)
    private val plife = FloatArray(pn); private val pcol = IntArray(pn)
    private var pnext = 0

    private fun r(a: Float, b: Float) = a + rnd.nextFloat() * (b - a)
    private fun sign() = if (rnd.nextBoolean()) 1f else -1f

    fun layout(wPx: Float, hPx: Float, density: Float) {
        if (wPx == w && hPx == h) return
        val first = w == 0f
        val ow = w; val oh = h
        w = wPx; h = hPx; dp = density
        if (first) for (i in 0 until n) spawn(i, true)
        else for (i in 0 until n) { x[i] = x[i] / ow * w; y[i] = y[i] / oh * h }
    }

    /** (Re)place l'objet [i] : n'importe où à l'ouverture, sinon juste hors de l'écran, du côté d'où il arrive. */
    private fun spawn(i: Int, anywhere: Boolean) {
        depth[i] = if (n > 1) i / (n - 1f) else 1f
        val k = 0.55f + 0.45f * depth[i]
        val sp = (0.6f + 0.4f * depth[i]) * dp
        col[i] = rnd.nextInt(TINTS.size)
        phase[i] = r(0f, 6.28f); spin[i] = r(0f, 6.28f); pop[i] = -1f
        when (kind) {
            K_BALLOON -> { rad[i] = 37f * dp * k; vx[i] = 0f; vy[i] = -r(15f, 27f) * sp; spinV[i] = 0f }
            K_NOTE -> { rad[i] = 33f * dp * k; vx[i] = sign() * r(4f, 10f) * sp; vy[i] = -r(10f, 20f) * sp; spinV[i] = sign() * r(1.1f, 2.1f) }
            K_STAR -> { rad[i] = 35f * dp * k; vx[i] = sign() * r(2f, 7f) * sp; vy[i] = r(9f, 18f) * sp; spinV[i] = sign() * r(1.0f, 2.0f) }
            K_BUTTERFLY -> { rad[i] = 31f * dp * k; spinV[i] = r(24f, 38f) * sp; spin[i] = r(0f, 6.28f) }   // spin = cap, spinV = vitesse
            K_BIRD -> { rad[i] = 29f * dp * k; vx[i] = sign() * r(28f, 46f) * sp; vy[i] = 0f; spinV[i] = 0f }
            K_BLOCK -> { rad[i] = 33f * dp * k; vx[i] = sign() * r(4f, 10f) * sp; vy[i] = sign() * r(3f, 8f) * sp; spinV[i] = sign() * r(0.5f, 1.0f) }
            else -> { rad[i] = 47f * dp * k; vx[i] = sign() * r(3f, 8f) * sp; vy[i] = r(9f, 17f) * sp; spinV[i] = sign() * r(0.3f, 0.7f) }
        }
        val mg = margin(i)
        if (anywhere) { x[i] = r(0f, w); y[i] = if (kind == K_BIRD) r(h * 0.06f, h * 0.6f) else r(0f, h); return }
        when (kind) {
            K_BALLOON, K_NOTE -> { x[i] = r(0f, w); y[i] = h + mg + r(0f, h * 0.25f) }
            K_STAR, K_CRAYON -> { x[i] = r(0f, w); y[i] = -mg - r(0f, h * 0.2f) }
            K_BIRD -> { x[i] = if (vx[i] > 0f) -mg else w + mg; y[i] = r(h * 0.06f, h * 0.6f) }
            else -> { x[i] = r(0f, w); y[i] = r(0f, h) }
        }
    }

    private fun margin(i: Int) = rad[i] * (if (kind == K_BALLOON) 3.6f else 1.7f)

    fun step(dt: Float) {
        if (w == 0f || dt <= 0f) return
        for (i in 0 until n) {
            phase[i] += dt
            if (pop[i] >= 0f) {
                pop[i] += dt
                if (kind == K_BALLOON) { if (pop[i] > 0.12f) spawn(i, false) }
                else if (pop[i] > POP_T) pop[i] = -1f
            }
            val boost = if (pop[i] >= 0f && kind != K_BALLOON) 13f * (1f - pop[i] / POP_T) else 0f
            if (kind == K_BUTTERFLY) {
                // cap qui serpente doucement ; le vol reste plutôt horizontal
                spin[i] += sin(phase[i] * 0.9f + i * 1.7f) * 0.9f * dt
                vx[i] = cos(spin[i]) * spinV[i]; vy[i] = sin(spin[i]) * spinV[i] * 0.6f
            } else spin[i] += (spinV[i] + (if (spinV[i] < 0f) -boost else boost)) * dt
            x[i] += vx[i] * dt; y[i] += vy[i] * dt
            val mg = margin(i)
            when (kind) {
                K_BALLOON, K_NOTE -> if (y[i] < -mg) spawn(i, false)
                K_STAR, K_CRAYON -> if (y[i] > h + mg) spawn(i, false)
                K_BIRD -> if (x[i] < -mg * 1.5f || x[i] > w + mg * 1.5f) spawn(i, false)
                else -> { if (y[i] < -mg) y[i] = h + mg else if (y[i] > h + mg) y[i] = -mg }
            }
            if (kind != K_BIRD) { if (x[i] < -mg) x[i] = w + mg else if (x[i] > w + mg) x[i] = -mg }
        }
        for (j in 0 until pn) if (plife[j] > 0f) {
            plife[j] -= dt * 1.5f
            pvy[j] += 420f * dp * dt
            px[j] += pvx[j] * dt; py[j] += pvy[j] * dt
        }
    }

    /** Toucher en ([tx], [ty]) : l'objet le plus proche du doigt (le plus en avant d'abord) réagit. */
    fun tap(tx: Float, ty: Float) {
        for (i in n - 1 downTo 0) {
            if (pop[i] >= 0f) continue
            val cy = if (kind == K_BIRD) y[i] + sin(phase[i] * 1.6f) * 6f * dp else y[i]
            val rr = rad[i] * 1.05f + 16f * dp
            val dx = tx - x[i]; val dy = ty - cy
            if (dx * dx + dy * dy > rr * rr) continue
            pop[i] = 0f
            val c = if (kind == K_STAR) -1 else col[i]
            for (k in 0 until 10) {
                val j = pnext; pnext = (pnext + 1) % pn
                val a = r(0f, 6.28f); val v = r(70f, 210f) * dp
                px[j] = x[i]; py[j] = cy; pvx[j] = cos(a) * v; pvy[j] = sin(a) * v - 90f * dp
                plife[j] = r(0.7f, 1f); pcol[j] = if (k % 3 == 0) -2 else c
            }
            if (kind == K_BALLOON) SoundEngine.playPop() else SoundEngine.playZenPop()
            return
        }
    }

    fun draw(s: DrawScope) {
        if (w == 0f) return
        for (i in 0 until n) when (kind) {
            K_BALLOON -> s.balloon(i)
            K_NOTE -> s.spun(i, MenuShapes.note, null, TINTS[col[i]])
            K_STAR -> s.spun(i, MenuShapes.star, MenuShapes.starInner, GOLD_TINT)
            K_BUTTERFLY -> s.butterfly(i)
            K_BIRD -> s.bird(i)
            K_BLOCK -> s.block(i)
            else -> s.crayon(i)
        }
        for (j in 0 until pn) if (plife[j] > 0f) {
            val c = when (pcol[j]) { -2 -> Color.White; -1 -> GOLD_TINT.light; else -> TINTS[pcol[j]].light }
            val k = 7f * dp * plife[j] / 100f
            s.withTransform({ translate(px[j], py[j]); scale(k, k, Offset.Zero) }) {
                drawPath(MenuShapes.spark, c, alpha = min(1f, plife[j] * 1.6f))
            }
        }
    }

    private fun alphaOf(i: Int) = 0.6f + 0.4f * depth[i]
    /** Sursaut quand on touche l'objet : il gonfle puis revient. */
    private fun pulse(i: Int) = if (pop[i] >= 0f) 1f + 0.38f * sin(PI.toFloat() * min(1f, pop[i] / POP_T)) else 1f

    private fun DrawScope.balloon(i: Int) {
        val t = TINTS[col[i]]
        val p = pop[i]
        val k = rad[i] / 100f * (if (p >= 0f) 1f + p / 0.12f * 0.35f else 1f)
        val a = alphaOf(i) * (if (p >= 0f) 1f - p / 0.12f else 1f)
        val sway = sin(phase[i] * 0.9f)
        withTransform({ translate(x[i] + sway * 7f * dp, y[i]); rotate(sway * 5f, Offset.Zero); scale(k, k, Offset.Zero) }) {
            quad.reset(); quad.moveTo(0f, 118f)
            quad.cubicTo(-22f * sway, 180f, 26f * sway, 250f, -10f * sway, 330f)
            drawPath(quad, Color.White, alpha = a * 0.85f, style = STRING)
            drawPath(MenuShapes.knot, t.dark, alpha = a)
            drawOval(t.sphere, Offset(-84f, -100f), Size(168f, 200f), alpha = a)
            rotate(-28f, Offset(-36f, -48f)) { drawOval(Color.White, Offset(-52f, -70f), Size(30f, 46f), alpha = a * 0.6f) }
        }
    }

    /**
     * Plaque épaisse qui tourne autour de son axe vertical (note, étoile) : la tranche est empilée du fond
     * vers l'avant, ce qui donne le relief pendant la rotation.
     */
    private fun DrawScope.spun(i: Int, shape: Path, inner: Path?, t: Tint) {
        val c = cos(spin[i]); val sn = sin(spin[i])
        val sx = if (abs(c) < 0.07f) (if (c < 0f) -0.07f else 0.07f) else c
        val near = (if (c >= 0f) 1f else -1f) * sn * 11f     // décalage de la face tournée vers nous
        val k = rad[i] / 100f * pulse(i)
        val a = alphaOf(i)
        val bob = sin(phase[i] * 1.4f) * 4f * dp
        withTransform({ translate(x[i], y[i] + bob); scale(k, k, Offset.Zero) }) {
            for (j in 0 until 5) {
                val off = -near + 2f * near * j / 5f
                withTransform({ translate(off, 0f); scale(sx, 1f, Offset.Zero) }) { drawPath(shape, t.dark, alpha = a) }
            }
            withTransform({ translate(near, 0f); scale(sx, 1f, Offset.Zero) }) {
                drawPath(shape, t.face, alpha = a)
                if (inner != null) drawPath(inner, Color.White, alpha = a * 0.42f)
                // reflet qui s'allume quand la face est bien de face
                drawOval(Color.White, Offset(-34f, -58f), Size(22f, 30f), alpha = a * 0.55f * abs(c))
            }
        }
    }

    private fun DrawScope.butterfly(i: Int) {
        val t = TINTS[col[i]]
        val k = rad[i] / 100f * pulse(i)
        val a = alphaOf(i)
        val flap = 0.5f + 0.5f * sin(phase[i] * (if (pop[i] >= 0f) 26f else 11f))
        val wx = 0.22f + 0.78f * flap
        val deg = atan2(vy[i], vx[i]) * (180f / PI.toFloat()) + 90f
        withTransform({ translate(x[i], y[i]); rotate(deg, Offset.Zero); scale(k, k, Offset.Zero) }) {
            for (side in 0..1) {
                val sxx = if (side == 0) wx else -wx
                withTransform({ scale(sxx, 1f, Offset.Zero) }) {
                    drawPath(MenuShapes.wing, t.face, alpha = a)
                    drawPath(MenuShapes.wing, Color.Black, alpha = a * 0.22f * (1f - flap))   // aile repliée = dans l'ombre
                    drawCircle(Color.White, 15f, Offset(58f, -54f), alpha = a * 0.8f)
                    drawCircle(Color.White, 9f, Offset(44f, 36f), alpha = a * 0.8f)
                    drawPath(MenuShapes.wing, t.dark, alpha = a, style = WING_EDGE)
                }
            }
            drawRoundRect(INK, Offset(-9f, -62f), Size(18f, 118f), CornerRadius(9f, 9f), alpha = a)
            drawCircle(INK, 15f, Offset(0f, -70f), alpha = a)
            drawLine(INK, Offset(-4f, -80f), Offset(-22f, -112f), 5f, StrokeCap.Round, alpha = a)
            drawLine(INK, Offset(4f, -80f), Offset(22f, -112f), 5f, StrokeCap.Round, alpha = a)
        }
    }

    private fun DrawScope.bird(i: Int) {
        val t = TINTS[col[i]]
        val dir = if (vx[i] >= 0f) 1f else -1f
        val k = rad[i] / 100f * pulse(i)
        val a = alphaOf(i)
        val bob = sin(phase[i] * 1.6f) * 6f * dp
        val flap = sin(phase[i] * (if (pop[i] >= 0f) 24f else 9f))
        withTransform({ translate(x[i], y[i] + bob); scale(dir * k, k, Offset.Zero) }) {
            drawPath(MenuShapes.tail, t.dark, alpha = a)
            drawCircle(t.sphere, 70f, Offset.Zero, alpha = a)
            drawOval(Color.White, Offset(-34f, 8f), Size(84f, 56f), alpha = a * 0.5f)                 // ventre clair
            drawPath(MenuShapes.beak, BEAK, alpha = a)
            drawCircle(INK, 10f, Offset(34f, -22f), alpha = a)
            drawCircle(Color.White, 3.6f, Offset(37f, -25f), alpha = a)
            withTransform({ scale(1f, flap, Offset(-10f, 0f)) }) { drawPath(MenuShapes.birdWing, t.dark, alpha = a) }
        }
    }

    /** Vrai cube en 3D (projection parallèle) : ses faces visibles sont éclairées, chacune porte une forme. */
    private fun DrawScope.block(i: Int) {
        val t = TINTS[col[i]]
        val k = rad[i] / 100f * pulse(i)
        val a = alphaOf(i)
        val ax = phase[i] * 0.45f + i; val ay = spin[i]
        val cx = cos(ax); val sx = sin(ax); val cy = cos(ay); val sy = sin(ay)
        // axes du cube après rotation (colonnes de Ry·Rx)
        E[0] = cy; E[1] = 0f; E[2] = -sy
        E[3] = sx * sy; E[4] = cx; E[5] = sx * cy
        E[6] = cx * sy; E[7] = -sx; E[8] = cx * cy
        withTransform({ translate(x[i], y[i]); scale(k, k, Offset.Zero) }) {
            for (f in 0 until 6) {
                val ia = (f / 2) * 3; val ib = ((f / 2 + 1) % 3) * 3; val ic = ((f / 2 + 2) % 3) * 3
                val sg = if (f % 2 == 0) 1f else -1f
                val nz = sg * E[ia + 2]
                if (nz <= 0.02f) continue
                val nx = sg * E[ia]; val ny = sg * E[ia + 1]
                val ox = nx * H; val oy = ny * H
                val ux = E[ib] * H; val uy = E[ib + 1] * H
                val wx = E[ic] * H; val wy = E[ic + 1] * H
                val lit = max(0f, nx * -0.36f + ny * -0.74f + nz * 0.57f)
                val c = lerp(t.dark, t.light, 0.18f + 0.82f * lit)
                quad.reset()
                quad.moveTo(ox - ux - wx, oy - uy - wy); quad.lineTo(ox + ux - wx, oy + uy - wy)
                quad.lineTo(ox + ux + wx, oy + uy + wy); quad.lineTo(ox - ux + wx, oy - uy + wy); quad.close()
                drawPath(quad, c, alpha = a)
                drawPath(quad, c, alpha = a, style = MenuShapes.roundJoin)   // arêtes arrondies
                m.reset()
                m.values[0] = ux; m.values[1] = uy; m.values[4] = wx; m.values[5] = wy; m.values[12] = ox; m.values[13] = oy
                withTransform({ transform(m) }) { drawPath(MenuShapes.symbols[(f + i) % 6], Color.White, alpha = a * 0.9f) }
            }
        }
    }

    private fun DrawScope.crayon(i: Int) {
        val t = TINTS[col[i]]
        val k = rad[i] / 120f * pulse(i)
        val a = alphaOf(i)
        val roll = sin(phase[i] * 1.3f)
        withTransform({ translate(x[i], y[i]); rotate(spin[i] * (180f / PI.toFloat()), Offset.Zero); scale(k, k, Offset.Zero) }) {
            drawOval(t.dark, Offset(-128f, -26f), Size(18f, 52f), alpha = a)
            drawRoundRect(t.cyl, Offset(-120f, -26f), Size(190f, 52f), CornerRadius(5f, 5f), alpha = a)
            drawPath(MenuShapes.crayonTip, t.cyl, alpha = a)
            drawPath(MenuShapes.crayonTip, Color.White, alpha = a * 0.18f)
            drawRect(Color.Black, Offset(-74f, -26f), Size(112f, 52f), alpha = a * 0.14f)             // papier d'emballage
            drawRect(Color.White, Offset(-74f, -26f), Size(6f, 52f), alpha = a * 0.55f)
            drawRect(Color.White, Offset(32f, -26f), Size(6f, 52f), alpha = a * 0.55f)
            drawRoundRect(Color.White, Offset(-114f, roll * 13f - 4f), Size(180f, 8f), CornerRadius(4f, 4f), alpha = a * 0.34f)
        }
    }

    private companion object {
        const val POP_T = 0.7f          // durée du sursaut
        const val H = 62f               // demi-côté d'un cube
        val E = FloatArray(9)
        val STRING = Stroke(width = 5f, cap = StrokeCap.Round)
        val WING_EDGE = Stroke(width = 6f)
        val BEAK = Color(0xFFFF9A3C)
    }
}
