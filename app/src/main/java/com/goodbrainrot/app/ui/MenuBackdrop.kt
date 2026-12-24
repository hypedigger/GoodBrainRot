package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.LocalDensity
import android.util.Log
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.MenuSfx
import com.goodbrainrot.app.ui.fx.DeepScenery
import com.goodbrainrot.app.ui.fx.SeasonField
import com.goodbrainrot.app.ui.fx.Seasons
import com.goodbrainrot.app.ui.fx.Tilt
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
 * une image par orientation, la famille de petits objets animés qui y flottent et sa palette de sons ([sfx], voir MenuSfx).
 */
enum class MenuTheme(val portrait: Int, val landscape: Int, internal val kind: Int, internal val sfx: String) {
    HOME(R.drawable.menu_home_p, R.drawable.menu_home_l, K_BALLOON, "home"),
    MUSIC(R.drawable.menu_music_p, R.drawable.menu_music_l, K_NOTE, "music"),
    RECOGNIZE(R.drawable.menu_recog_p, R.drawable.menu_recog_l, K_BUTTERFLY, "recog"),
    DEVINE(R.drawable.menu_devine_p, R.drawable.menu_devine_l, K_BLOCK, "devine"),
    LISTEN(R.drawable.menu_listen_p, R.drawable.menu_listen_l, K_BIRD, "listen"),
    GAMES(R.drawable.menu_games_p, R.drawable.menu_games_l, K_STAR, "games"),
    CREATE(R.drawable.menu_create_p, R.drawable.menu_create_l, K_CRAYON, "create")
}

fun menuThemeFor(hubRoute: String): MenuTheme = when (hubRoute) {
    Routes.HUB_MUSIC, Routes.LEARN -> MenuTheme.MUSIC
    Routes.HUB_GUESS -> MenuTheme.RECOGNIZE
    Routes.HUB_DEVINE, Routes.HUB_LITTLE, Routes.HUB_LETTERS, Routes.HUB_MATHS -> MenuTheme.DEVINE
    Routes.HUB_LISTEN -> MenuTheme.LISTEN
    Routes.HUB_GAMES -> MenuTheme.GAMES
    Routes.HUB_CREATE -> MenuTheme.CREATE
    else -> MenuTheme.HOME
}

/**
 * Fond d'un menu : le décor du thème, puis ses petits objets animés, puis le [content] par-dessus.
 * Toucher un objet (dans un endroit libre de l'écran) le fait réagir : le ballon éclate, les autres
 * sursautent en tournant, avec une gerbe d'étincelles. Tapé 20 fois de suite, un objet se charge (il gonfle,
 * tremble, chauffe à blanc, ses tapes montent dans l'aigu) puis explose en une gerbe d'éclats à son image,
 * avec éclair, onde de choc, ralenti et secousse — et souffle ses voisins ; il réapparaît deux secondes après.
 */
@Composable
fun MenuBackdrop(theme: MenuTheme, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val dp = LocalDensity.current.density
    val field = remember(theme) { FloatField(theme.kind, theme.sfx) }
    // la saison et les petites fêtes, d'après la date du téléphone (voir Seasons)
    val look = Seasons.look.value
    val birthday = com.goodbrainrot.app.ui.party.rememberPartyDay()      // ce jour-là, ses fanions remplacent les guirlandes de la saison
    val season = remember(theme, look, birthday) { if (look.plain || birthday) null else SeasonField(look, theme.ordinal, Seasons.today().toEpochDay()) }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(field, season) {
        var last = 0L
        while (true) withFrameNanos { t ->
            val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceIn(0f, 0.05f)
            last = t
            field.step(dt); season?.step(dt)
            tick = t
        }
    }
    BoxWithConstraints(
        modifier = modifier
            .bleed()          // le décor va jusqu'aux bords du téléphone
            .fillMaxSize()
            .clipToBounds()
            // (les tuiles et les boutons consomment leur appui : seuls les touchers « dans le décor » arrivent ici)
            .pointerInput(field, season) { detectTapGestures(onTap = { if (season?.tap(it.x, it.y) == true) { MenuSfx.tap(theme.sfx); Haptics.tap(0f) } else field.tap(it.x, it.y) }) }
    ) {
        // secousse de l'écran quand un objet explose : le décor et les objets bougent, pas les tuiles du menu
        val shake = Modifier.fillMaxSize().graphicsLayer {
            tick   // (relu à chaque image)
            translationX = field.shakeX; translationY = field.shakeY
            val zoom = if (field.shakeX != 0f || field.shakeY != 0f) 1.02f else 1f   // (pas de bord vide qui dépasse)
            scaleX = zoom; scaleY = zoom
        }
        DeepScenery(if (maxWidth > maxHeight) theme.landscape else theme.portrait, shake)   // (en relief quand on penche le téléphone)
        if (theme == MenuTheme.HOME) { val wide = maxWidth > maxHeight; com.goodbrainrot.app.ui.fx.WarmSeasons(remember(wide) { MenuTheme.entries.map { if (wide) it.landscape else it.portrait } }) }
        Canvas(shake) {
            tick   // (lu ici : seule la phase de dessin est rejouée à chaque image, pas la composition)
            field.layout(size.width, size.height, dp)
            season?.let { it.layout(size.width, size.height, dp); it.draw(this, Tilt.x.floatValue, Tilt.y.floatValue) }
            field.tilt(Tilt.x.floatValue, Tilt.y.floatValue)
            field.draw(this)
        }
        com.goodbrainrot.app.ui.party.PartyDecor()
        Box(Modifier.fillMaxSize().unbleed(), content = content)
    }
    DarkEdges(theme == MenuTheme.GAMES)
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

private fun easeOut(t: Float): Float { val u = 1f - t.coerceIn(0f, 1f); return 1f - u * u * u }
private fun easeOutBack(t: Float): Float { val u = t - 1f; return 1f + 2.7f * u * u * u + 1.7f * u * u }

private class FloatField(private val kind: Int, private val sfx: String) {
    private val n = if (kind == K_BIRD) 6 else if (kind == K_BALLOON) 8 else 9
    private val x = FloatArray(n); private val y = FloatArray(n)
    private val vx = FloatArray(n); private val vy = FloatArray(n)
    private val rad = FloatArray(n)         // rayon à l'écran (px)
    private val depth = FloatArray(n)       // 0 = loin (petit, pâle, lent) … 1 = près
    private val phase = FloatArray(n)
    private val spin = FloatArray(n); private val spinV = FloatArray(n)
    private val col = IntArray(n)
    private val pop = FloatArray(n) { -1f } // temps écoulé depuis le toucher (-1 : au repos)
    // --- charge et explosion (20 tapes sur le même objet)
    private val hits = IntArray(n)                  // tapes reçues (se vident doucement si on s'arrête)
    private val idle = FloatArray(n)                // temps depuis la dernière tape
    private val sq = FloatArray(n); private val sqv = FloatArray(n)   // ressort de gonflement (rebond élastique)
    private val burst = FloatArray(n) { NONE }      // gonflement final avant l'explosion (négatif = en attente, réaction en chaîne)
    private val gone = FloatArray(n) { -1f }        // temps depuis l'explosion (-1 : l'objet est là)
    private val born = FloatArray(n) { -1f }        // temps depuis la réapparition (-1 : rien)
    private val kx = FloatArray(n); private val ky = FloatArray(n)   // poussée du souffle d'une explosion voisine
    private var w = 0f; private var h = 0f; private var dp = 1f
    private val rnd = java.util.Random(4242L + kind * 31L)
    private val quad = Path()
    private val m = Matrix()
    // positions des objets dans le journal (tests automatisés) : adb shell setprop log.tag.MenuFloat DEBUG
    private val dbg = Log.isLoggable("MenuFloat", Log.DEBUG)
    private var dbgT = 0f

    // étincelles
    private val pn = 112
    private val px = FloatArray(pn); private val py = FloatArray(pn)
    private val pvx = FloatArray(pn); private val pvy = FloatArray(pn)
    private val plife = FloatArray(pn); private val pcol = IntArray(pn)
    private var pnext = 0

    // éclats de l'explosion (confettis, mini-notes, plumes, cubes, étoiles, gouttes…)
    private val dn = 220
    private val dx = FloatArray(dn); private val dy = FloatArray(dn)
    private val dvx = FloatArray(dn); private val dvy = FloatArray(dn)
    private val drot = FloatArray(dn); private val dvrot = FloatArray(dn)
    private val dflip = FloatArray(dn); private val dvflip = FloatArray(dn)
    private val dlife = FloatArray(dn); private val dsize = FloatArray(dn)
    private val dcol = IntArray(dn); private val dshape = IntArray(dn)
    private val dbig = BooleanArray(dn)
    private var dnext = 0

    // souffles (éclair + onde de choc + rayons), jusqu'à 4 en même temps pour les réactions en chaîne
    private val bn = 4
    private val bx = FloatArray(bn); private val by = FloatArray(bn); private val bt = FloatArray(bn) { -1f }
    private val br = FloatArray(bn); private val bcol = IntArray(bn)
    private var bnext = 0
    private var ringStrokes: Array<Stroke> = emptyArray()

    // secousse de l'écran et ralenti des premières images
    private var shakeT = 0f; private var shakeAmp = 0f; private var clock = 0f
    var shakeX = 0f; private set
    var shakeY = 0f; private set
    private var slowT = 0f

    private fun r(a: Float, b: Float) = a + rnd.nextFloat() * (b - a)
    private fun sign() = if (rnd.nextBoolean()) 1f else -1f

    fun layout(wPx: Float, hPx: Float, density: Float) {
        if (wPx == w && hPx == h) return
        val first = w == 0f
        val ow = w; val oh = h
        w = wPx; h = hPx; dp = density
        if (ringStrokes.isEmpty()) ringStrokes = Array(8) { Stroke(width = (10f - it * 1.15f) * density) }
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
        hits[i] = 0; idle[i] = 0f; sq[i] = 0f; sqv[i] = 0f; burst[i] = NONE; kx[i] = 0f; ky[i] = 0f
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
        if (anywhere) {
            // (réapparition après une explosion : bien dans l'écran, pas collé aux bords)
            x[i] = r(w * 0.08f, w * 0.92f); y[i] = if (kind == K_BIRD) r(h * 0.06f, h * 0.6f) else r(h * 0.05f, h * 0.95f); return
        }
        when (kind) {
            K_BALLOON, K_NOTE -> { x[i] = r(0f, w); y[i] = h + mg + r(0f, h * 0.25f) }
            K_STAR, K_CRAYON -> { x[i] = r(0f, w); y[i] = -mg - r(0f, h * 0.2f) }
            K_BIRD -> { x[i] = if (vx[i] > 0f) -mg else w + mg; y[i] = r(h * 0.06f, h * 0.6f) }
            else -> { x[i] = r(0f, w); y[i] = r(0f, h) }
        }
    }

    private fun margin(i: Int) = rad[i] * (if (kind == K_BALLOON) 3.6f else 1.7f)

    /** Charge de l'objet [i] : 0 au repos, monte de la 8e à la 19e tape jusqu'à 1 (il va exploser). */
    private fun charge(i: Int) = ((hits[i] - MenuSfx.CHARGE_FROM + 1).toFloat() / (TAPS - MenuSfx.CHARGE_FROM)).coerceIn(0f, 1f)

    fun step(realDt: Float) {
        if (w == 0f || realDt <= 0f) return
        // ralenti juste après une explosion : on voit la gerbe se former, puis tout repart
        val dt = if (slowT > 0f) { slowT -= realDt; realDt * 0.28f } else realDt
        clock += realDt
        if (shakeT > 0f) {
            shakeT -= realDt
            val a = shakeAmp * (shakeT / SHAKE_T).coerceIn(0f, 1f)
            shakeX = sin(clock * 83f) * a; shakeY = cos(clock * 67f) * a * 0.7f
        } else { shakeX = 0f; shakeY = 0f }
        for (i in 0 until n) {
            phase[i] += dt
            if (gone[i] >= 0f) {
                gone[i] += dt
                if (gone[i] > RESPAWN_T) { gone[i] = -1f; spawn(i, true); born[i] = 0f; sparkle(i, 8, 60f, 160f) }
                continue
            }
            if (born[i] >= 0f) { born[i] += dt; if (born[i] > APPEAR_T) born[i] = -1f }
            // ressort du gonflement (semi-implicite : stable même à 20 images/s)
            sqv[i] += (-210f * sq[i] - 11f * sqv[i]) * dt
            sq[i] = (sq[i] + sqv[i] * dt).coerceIn(-0.3f, 0.9f)
            if (burst[i] != NONE) {
                burst[i] += dt
                if (burst[i] >= BURST_T) explode(i)
                continue   // figé pendant le gonflement final
            }
            if (hits[i] > 0) {
                idle[i] += dt
                if (idle[i] > 2.2f) { hits[i]--; idle[i] = 1.9f }   // on s'arrête : la charge redescend doucement
            }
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
            // un objet qu'on tape ralentit pour qu'un enfant puisse le suivre du doigt
            val mv = 1f / (1f + hits[i] * 0.6f)
            x[i] += (vx[i] * mv + kx[i]) * dt; y[i] += (vy[i] * mv + ky[i]) * dt
            val kd = (1f - 3.2f * dt).coerceAtLeast(0f); kx[i] *= kd; ky[i] *= kd
            val mg = margin(i)
            when (kind) {
                K_BALLOON, K_NOTE -> if (y[i] < -mg) spawn(i, false)
                K_STAR, K_CRAYON -> if (y[i] > h + mg) spawn(i, false)
                K_BIRD -> if (x[i] < -mg * 1.5f || x[i] > w + mg * 1.5f) spawn(i, false)
                else -> { if (y[i] < -mg) y[i] = h + mg else if (y[i] > h + mg) y[i] = -mg }
            }
            if (kind != K_BIRD) { if (x[i] < -mg) x[i] = w + mg else if (x[i] > w + mg) x[i] = -mg }
        }
        if (dbg) { dbgT += realDt; if (dbgT > 0.5f) { dbgT = 0f; dumpPositions() } }
        for (j in 0 until pn) if (plife[j] > 0f) {
            plife[j] -= dt * 1.5f
            pvy[j] += 420f * dp * dt
            px[j] += pvx[j] * dt; py[j] += pvy[j] * dt
        }
        val floor = h - 10f * dp
        for (j in 0 until dn) if (dlife[j] > 0f) {
            dlife[j] -= dt
            val light = dshape[j] == D_FEATHER || dshape[j] == D_WING
            val drag = if (light) 2.8f else 1.15f
            val dk = (1f - drag * dt).coerceAtLeast(0f)
            dvx[j] *= dk; dvy[j] *= dk
            dvy[j] += (if (light) 150f else 760f) * dp * dt
            // les plumes et les ailes se balancent en tombant
            val sway = if (light) sin(dlife[j] * 6f + j) * 55f * dp else 0f
            dx[j] += (dvx[j] + sway) * dt; dy[j] += dvy[j] * dt
            drot[j] += dvrot[j] * dt; dflip[j] += dvflip[j] * dt
            if (dbig[j] && dy[j] > floor && dvy[j] > 0f) {   // les gros morceaux rebondissent sur le bas de l'écran
                dy[j] = floor; dvy[j] *= -0.48f; dvx[j] *= 0.8f; dvrot[j] *= 0.7f
            }
        }
        for (b in 0 until bn) if (bt[b] >= 0f) { bt[b] += dt; if (bt[b] > BLAST_T) bt[b] = -1f }
    }

    private fun dumpPositions() {
        val sb = StringBuilder("size ").append(w.toInt()).append('x').append(h.toInt())
        for (i in 0 until n) sb.append(" | ").append(i).append(':').append(x[i].toInt()).append(',').append(y[i].toInt())
            .append(',').append(rad[i].toInt()).append(',').append(vx[i].toInt()).append(',').append(vy[i].toInt())
            .append(',').append(hits[i]).append(',').append(if (gone[i] >= 0f) 1 else 0)
        Log.d("MenuFloat", sb.toString())
    }

    // relief : l'objet le plus proche glisse le plus, à l'opposé des lointains (le dessin et le toucher en tiennent compte)
    private var tiltX = 0f; private var tiltY = 0f
    fun tilt(x: Float, y: Float) { tiltX = -x * dp; tiltY = -y * dp }
    private fun leanX(i: Int) = tiltX * (3f + 17f * depth[i])
    private fun leanY(i: Int) = tiltY * (2f + 12f * depth[i])

    private fun cyOf(i: Int) = if (kind == K_BIRD) y[i] + sin(phase[i] * 1.6f) * 6f * dp else y[i]

    /** Gerbe d'étincelles autour de l'objet [i]. */
    private fun sparkle(i: Int, count: Int, vMin: Float, vMax: Float) {
        val c = if (kind == K_STAR) -1 else col[i]
        val cy = cyOf(i)
        for (k in 0 until count) {
            val j = pnext; pnext = (pnext + 1) % pn
            val a = r(0f, 6.28f); val v = r(vMin, vMax) * dp
            px[j] = x[i] + leanX(i); py[j] = cy + leanY(i); pvx[j] = cos(a) * v; pvy[j] = sin(a) * v - 90f * dp
            plife[j] = r(0.7f, 1f); pcol[j] = if (k % 3 == 0) -2 else c
        }
    }

    /** Toucher en ([tx], [ty]) : l'objet le plus proche du doigt (le plus en avant d'abord) réagit. */
    fun tap(tx: Float, ty: Float) {
        for (i in n - 1 downTo 0) {
            if (gone[i] >= 0f || burst[i] != NONE) continue
            if (kind == K_BALLOON && pop[i] >= 0f) continue
            val cy = cyOf(i)
            val rr = rad[i] * grow(i) * 1.05f + 16f * dp
            val ddx = tx - x[i] - leanX(i); val ddy = ty - cy - leanY(i)
            if (ddx * ddx + ddy * ddy > rr * rr) continue
            pop[i] = 0f
            if (kind == K_BALLOON) {   // le ballon, lui, éclate dès la première tape
                sparkle(i, 10, 70f, 210f)
                MenuSfx.tap(sfx); Haptics.tap(0f)
                return
            }
            hits[i]++; idle[i] = 0f
            val q = charge(i)
            sqv[i] += 5.5f + 5f * q          // il gonfle un peu plus à chaque tape
            sparkle(i, 8 + (8 * q).toInt(), 70f, 210f + 160f * q)
            if (hits[i] >= TAPS) {
                burst[i] = 0f                 // gonflement final, puis BOUM
                sqv[i] += 9f
                Haptics.tap(1f)
            } else {
                MenuSfx.tap(sfx, hits[i]); Haptics.tap(q)
            }
            return
        }
    }

    /** L'objet [i] explose : éclair, onde de choc, gerbe d'éclats à son image, souffle sur les voisins. */
    private fun explode(i: Int) {
        val ex = x[i] + leanX(i); val ey = cyOf(i) + leanY(i)
        val rr = rad[i] * grow(i)
        gone[i] = 0f; burst[i] = NONE; hits[i] = 0; sq[i] = 0f; sqv[i] = 0f
        // souffle
        val b = bnext; bnext = (bnext + 1) % bn
        bx[b] = ex; by[b] = ey; bt[b] = 0f; br[b] = rr; bcol[b] = col[i]
        shakeT = SHAKE_T; shakeAmp = 5f * dp; slowT = 0.14f
        // éclats : la forme du thème, des confettis, et quelques gros morceaux qui rebondissent
        val theme = when (kind) {
            K_NOTE -> D_NOTE; K_BUTTERFLY -> D_WING; K_BLOCK -> D_CUBE; K_BIRD -> D_FEATHER
            K_STAR -> D_STAR; K_CRAYON -> D_CRAYON; else -> D_CONFETTI
        }
        for (k in 0 until 96) {
            val j = dnext; dnext = (dnext + 1) % dn
            val big = k < 7
            val shape = when {
                big -> theme
                k < 56 -> if (kind == K_CRAYON && k % 2 == 0) D_DROP else theme
                k < 84 -> D_CONFETTI
                else -> D_SPARK
            }
            val a = r(0f, 6.28f)
            val v = (if (big) r(260f, 520f) else r(180f, 880f)) * dp
            dx[j] = ex + cos(a) * rr * 0.4f; dy[j] = ey + sin(a) * rr * 0.4f
            dvx[j] = cos(a) * v; dvy[j] = sin(a) * v - r(120f, 380f) * dp   // un peu vers le haut : la gerbe retombe en pluie
            drot[j] = r(0f, 360f); dvrot[j] = sign() * r(90f, 540f)
            dflip[j] = r(0f, 6.28f); dvflip[j] = sign() * r(5f, 13f)
            dlife[j] = if (big) r(2.0f, 2.6f) else r(1.1f, 2.1f)
            dbig[j] = big
            val base = when (shape) { D_FEATHER, D_WING -> 20f; D_CONFETTI -> 12f; D_SPARK -> 11f; D_DROP -> 10f; else -> 16f }
            dsize[j] = base * dp * (if (big) 2.1f else r(0.7f, 1.25f)) * (0.75f + 0.5f * depth[i])
            dshape[j] = shape
            dcol[j] = when {
                kind == K_STAR && shape != D_CONFETTI -> if (k % 4 == 0) C_WHITE else C_GOLD
                k % 3 == 0 -> col[i]                     // la couleur de l'objet domine
                k % 7 == 0 -> C_WHITE
                else -> rnd.nextInt(TINTS.size) + (if (rnd.nextBoolean()) TINTS.size else 0)   // teinte vive ou pastel
            }
        }
        for (k in 0 until 26) {   // étincelles rapides
            val j = pnext; pnext = (pnext + 1) % pn
            val a = r(0f, 6.28f); val v = r(250f, 760f) * dp
            px[j] = ex; py[j] = ey; pvx[j] = cos(a) * v; pvy[j] = sin(a) * v - 150f * dp
            plife[j] = r(0.8f, 1f); pcol[j] = if (k % 2 == 0) -2 else if (kind == K_STAR) -1 else col[i]
        }
        // les voisins sont soufflés : ils tournoient, s'éloignent et se chargent (réaction en chaîne possible !)
        val reach = 175f * dp
        for (j in 0 until n) {
            if (j == i || gone[j] >= 0f || burst[j] != NONE) continue
            val ox = x[j] - ex; val oy = cyOf(j) - ey
            val d = kotlin.math.sqrt(ox * ox + oy * oy)
            if (d > reach || d < 1f) continue
            val f = 1f - d / reach
            kx[j] += ox / d * 560f * dp * f; ky[j] += oy / d * 560f * dp * f
            pop[j] = 0f; sqv[j] += 7f * f; idle[j] = 0f
            hits[j] += (2 + 5 * f).toInt()
            if (hits[j] >= TAPS) burst[j] = -0.16f   // explose à son tour, juste après
        }
        MenuSfx.boom(sfx)
        Haptics.boom()
    }

    fun draw(s: DrawScope) {
        if (w == 0f) return
        // halo des objets chargés (derrière)
        for (i in 0 until n) {
            if (gone[i] >= 0f) continue
            val q = if (burst[i] != NONE) 1f else charge(i)
            if (q <= 0f) continue
            val rr = rad[i] * grow(i) * (1.55f + 0.18f * sin(phase[i] * (9f + 12f * q)))
            val a = 0.25f + 0.5f * q
            s.withTransform({ translate(x[i] + jitterX(i) + leanX(i), cyOf(i) + jitterY(i) + leanY(i)); scale(rr / 100f, rr / 100f, Offset.Zero) }) {
                drawCircle(GLOW, 100f, Offset.Zero, alpha = a)
            }
        }
        for (i in 0 until n) {
            if (gone[i] >= 0f) continue
            val jx = jitterX(i) + leanX(i); val jy = jitterY(i) + leanY(i)
            s.withTransform({ translate(jx, jy) }) {
                when (kind) {
                    K_BALLOON -> balloon(i)
                    K_NOTE -> spun(i, MenuShapes.note, null, TINTS[col[i]])
                    K_STAR -> spun(i, MenuShapes.star, MenuShapes.starInner, GOLD_TINT)
                    K_BUTTERFLY -> butterfly(i)
                    K_BIRD -> bird(i)
                    K_BLOCK -> block(i)
                    else -> crayon(i)
                }
                // chauffé à blanc : l'objet blanchit en clignotant, puis devient tout blanc juste avant d'exploser
                val q = charge(i)
                val hot = if (burst[i] != NONE) 0.55f + 0.45f * (burst[i] / BURST_T).coerceIn(0f, 1f)
                          else if (q > 0.35f) (q - 0.35f) * 0.7f * (0.55f + 0.45f * sin(phase[i] * 26f)) else 0f
                if (hot > 0f) {
                    val rr = rad[i] * grow(i) * 1.1f
                    withTransform({ translate(x[i], cyOf(i)); scale(rr / 100f, rr / 100f, Offset.Zero) }) {
                        drawCircle(GLOW, 100f, Offset.Zero, alpha = hot)
                    }
                }
                // petites étoiles qui tournent autour de l'objet chargé, de plus en plus vite
                if (q > 0f && burst[i] == NONE) {
                    val orb = rad[i] * grow(i) * 1.45f
                    for (k in 0 until 3) {
                        val a = phase[i] * (2.5f + 7f * q) + k * 2.094f
                        val sk = (3.2f + 3f * q) * dp / 100f
                        withTransform({ translate(x[i] + cos(a) * orb, cyOf(i) + sin(a) * orb * 0.8f); scale(sk, sk, Offset.Zero) }) {
                            drawPath(MenuShapes.spark, if (k == 0) Color.White else GOLD_TINT.light, alpha = 0.5f + 0.5f * q)
                        }
                    }
                }
            }
        }
        // souffles : éclair, rayons, deux ondes de choc
        for (b in 0 until bn) {
            val t = bt[b]
            if (t < 0f) continue
            if (t < FLASH_T) {
                val p = t / FLASH_T
                val rr = br[b] * (2.4f + 4.5f * easeOut(p))
                s.withTransform({ translate(bx[b], by[b]); scale(rr / 100f, rr / 100f, Offset.Zero) }) {
                    drawCircle(GLOW, 100f, Offset.Zero, alpha = (1f - p) * (1f - p))
                }
                val r1 = br[b] * (0.8f + 3.5f * easeOut(p)); val r2 = br[b] * (1.6f + 6.5f * easeOut(p))
                for (k in 0 until 10) {
                    val a = k * 0.6283f + b
                    val c = cos(a); val sn = sin(a)
                    s.drawLine(Color.White, Offset(bx[b] + c * r1, by[b] + sn * r1), Offset(bx[b] + c * r2, by[b] + sn * r2),
                        strokeWidth = (7f * (1f - p) + 1f) * dp, cap = StrokeCap.Round, alpha = 0.85f * (1f - p))
                }
            }
            for (ring in 0..1) {
                val tr = t - ring * 0.07f
                if (tr < 0f || tr > RING_T) continue
                val p = tr / RING_T
                val rr = br[b] * (1f + (if (ring == 0) 9f else 6.5f) * easeOut(p))
                val st = ringStrokes[(p * ringStrokes.size).toInt().coerceIn(0, ringStrokes.size - 1)]
                s.drawCircle(if (ring == 0) Color.White else TINTS[bcol[b]].light, rr, Offset(bx[b], by[b]),
                    alpha = 0.85f * (1f - p), style = st)
            }
        }
        // éclats
        for (j in 0 until dn) {
            val life = dlife[j]
            if (life <= 0f) continue
            val a = min(1f, life / 0.45f)
            val c = DEBRIS_COLS[dcol[j]]
            val k = dsize[j] / 100f
            val flip = cos(dflip[j])
            val sh = dshape[j]
            s.withTransform({
                translate(dx[j], dy[j]); rotate(drot[j], Offset.Zero)
                // confettis, ailes et plumes tournent sur eux-mêmes en 3D (la largeur passe par zéro)
                val fx = if (sh == D_CONFETTI || sh == D_WING || sh == D_FEATHER) (if (abs(flip) < 0.08f) 0.08f else flip) else 1f
                scale(k * fx, k, Offset.Zero)
            }) {
                when (sh) {
                    D_CONFETTI -> drawRect(c, Offset(-62f, -32f), Size(124f, 64f), alpha = a)
                    D_SPARK -> drawPath(MenuShapes.spark, c, alpha = a)
                    D_NOTE -> drawPath(MenuShapes.note, c, alpha = a)
                    D_WING -> { drawPath(MenuShapes.wing, c, alpha = a); drawCircle(Color.White, 15f, Offset(58f, -54f), alpha = a * 0.8f) }
                    D_FEATHER -> {
                        drawOval(c, Offset(-100f, -30f), Size(200f, 60f), alpha = a)
                        drawLine(Color.White, Offset(-96f, 0f), Offset(90f, 0f), 7f, StrokeCap.Round, alpha = a * 0.7f)
                    }
                    D_CUBE -> {
                        drawRoundRect(c, Offset(-72f, -72f), Size(144f, 144f), CornerRadius(24f, 24f), alpha = a)
                        withTransform({ scale(64f, 64f, Offset.Zero) }) { drawPath(MenuShapes.symbols[j % 6], Color.White, alpha = a * 0.9f) }
                    }
                    D_STAR -> drawPath(MenuShapes.star, c, alpha = a)
                    D_DROP -> { drawCircle(c, 80f, Offset.Zero, alpha = a); drawCircle(Color.White, 22f, Offset(-28f, -30f), alpha = a * 0.6f) }
                    else -> {   // bout de crayon
                        drawRoundRect(c, Offset(-110f, -26f), Size(180f, 52f), CornerRadius(6f, 6f), alpha = a)
                        drawPath(MenuShapes.crayonTip, c, alpha = a)
                        drawRect(Color.Black, Offset(-60f, -26f), Size(80f, 52f), alpha = a * 0.14f)
                    }
                }
            }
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

    /**
     * Échelle de l'objet : ressort du sursaut (il rebondit à chaque tape), gonflement de la charge,
     * gonflement final avant l'explosion, et « pop » élastique quand il réapparaît.
     */
    private fun grow(i: Int): Float {
        var g = 1f + sq[i] + 0.4f * charge(i)
        if (burst[i] != NONE && burst[i] > 0f) g *= 1f + 0.45f * easeOut(burst[i] / BURST_T)
        if (born[i] >= 0f) g *= easeOutBack((born[i] / APPEAR_T).coerceIn(0f, 1f))
        return g
    }
    private fun pulse(i: Int) = grow(i)

    /** Tremblement de l'objet chargé (de plus en plus fort), très fort pendant le gonflement final. */
    private fun jitterX(i: Int): Float {
        val q = if (burst[i] != NONE) 1.6f else charge(i)
        return if (q <= 0f) 0f else sin(phase[i] * 53f + i) * (1f + 4.5f * q) * q * dp
    }
    private fun jitterY(i: Int): Float {
        val q = if (burst[i] != NONE) 1.6f else charge(i)
        return if (q <= 0f) 0f else cos(phase[i] * 47f + i * 2f) * (1f + 4.5f * q) * q * dp
    }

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
        const val TAPS = 20             // tapes sur le même objet pour le faire exploser
        const val NONE = -9f            // (burst) pas d'explosion en préparation
        const val BURST_T = 0.11f       // gonflement final avant l'explosion
        const val RESPAWN_T = 2.2f      // l'objet réapparaît après…
        const val APPEAR_T = 0.5f       // …en surgissant avec un rebond
        const val SHAKE_T = 0.35f       // secousse de l'écran
        const val FLASH_T = 0.32f       // éclair et rayons
        const val RING_T = 0.6f         // ondes de choc
        const val BLAST_T = 0.75f
        // formes des éclats
        const val D_CONFETTI = 0; const val D_SPARK = 1; const val D_NOTE = 2; const val D_WING = 3; const val D_FEATHER = 4
        const val D_CUBE = 5; const val D_STAR = 6; const val D_DROP = 7; const val D_CRAYON = 8
        // couleurs des éclats : 6 teintes vives, 6 pastel, or, blanc
        val DEBRIS_COLS = Array(14) { k ->
            when {
                k < 6 -> TINTS[k].base
                k < 12 -> TINTS[k - 6].light
                k == 12 -> GOLD_TINT.base
                else -> Color.White
            }
        }
        const val C_GOLD = 12; const val C_WHITE = 13
        /** Halo lumineux (rayon 100, centré) : blanc au cœur, jaune chaud, transparent au bord. */
        val GLOW = Brush.radialGradient(
            0f to Color.White, 0.3f to Color(0xF2FFF6C8), 0.65f to Color(0x80FFD878), 1f to Color(0x00FFC24A),
            center = Offset.Zero, radius = 100f
        )
        const val H = 62f               // demi-côté d'un cube
        val E = FloatArray(9)
        val STRING = Stroke(width = 5f, cap = StrokeCap.Round)
        val WING_EDGE = Stroke(width = 6f)
        val BEAK = Color(0xFFFF9A3C)
    }
}
