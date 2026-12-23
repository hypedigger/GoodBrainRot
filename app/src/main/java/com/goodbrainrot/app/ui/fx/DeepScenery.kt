package com.goodbrainrot.app.ui.fx

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import com.goodbrainrot.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Ce qui est près et ce qui est loin dans un décor au crayon. [land] : hauteur (fraction de l'image) où commencent les
 * collines et leurs arbres, tout près de nous en bas ; [top] : des fanions suspendus devant le ciel, jusqu'à cette hauteur ;
 * [clouds] : x, y, demi-largeur, demi-hauteur de chaque nuage (fractions), à mi-chemin entre le ciel et les collines.
 */
private class Depth(val land: Float, val top: Float, vararg val clouds: Float) {
    fun at(u: Float, v: Float): Float {
        // les collines : un cran devant le ciel dès leur bord, puis de plus en plus près
        val rise = smooth((v - land + 0.09f) / 0.10f)
        var d = rise * (0.52f + 0.48f * ((v - land) / (1f - land)).coerceIn(0f, 1f))
        if (top > 0f) d = max(d, 0.85f * (1f - smooth((v - top) / 0.05f)))
        for (i in clouds.indices step 4) {
            val x = (u - clouds[i]) / clouds[i + 2]; val y = (v - clouds[i + 1]) / clouds[i + 3]
            d = max(d, 0.36f * (1f - smooth((sqrt(x * x + y * y) - 0.95f) / 0.65f)))
        }
        return d
    }
    private fun smooth(t: Float): Float { val s = t.coerceIn(0f, 1f); return s * s * (3f - 2f * s) }
}

private fun depthOf(@DrawableRes image: Int): Depth = when (image) {
    R.drawable.menu_home_p -> Depth(0.75f, 0f, 0.16f, 0.16f, 0.19f, 0.06f, 0.11f, 0.465f, 0.18f, 0.06f, 0.88f, 0.435f, 0.17f, 0.06f)
    R.drawable.menu_home_l -> Depth(0.66f, 0f, 0.21f, 0.655f, 0.09f, 0.12f, 0.78f, 0.655f, 0.10f, 0.12f, 0.87f, 0.21f, 0.09f, 0.12f)
    R.drawable.menu_music_p -> Depth(0.81f, 0f, 0.15f, 0.57f, 0.18f, 0.05f, 0.85f, 0.50f, 0.18f, 0.06f, 0.12f, 0.725f, 0.14f, 0.035f, 0.87f, 0.69f, 0.16f, 0.04f)
    R.drawable.menu_music_l -> Depth(0.68f, 0f, 0.125f, 0.35f, 0.085f, 0.11f, 0.85f, 0.24f, 0.09f, 0.11f, 0.30f, 0.52f, 0.065f, 0.08f, 0.72f, 0.60f, 0.065f, 0.07f)
    R.drawable.menu_recog_p -> Depth(0.57f, 0f, 0.88f, 0.245f, 0.19f, 0.065f, 0.15f, 0.43f, 0.18f, 0.065f)
    R.drawable.menu_recog_l -> Depth(0.42f, 0f, 0.225f, 0.20f, 0.095f, 0.12f, 0.765f, 0.20f, 0.095f, 0.12f)
    R.drawable.menu_devine_p -> Depth(0.76f, 0.13f, 0.17f, 0.27f, 0.18f, 0.05f, 0.90f, 0.20f, 0.17f, 0.05f)
    R.drawable.menu_devine_l -> Depth(0.60f, 0.22f, 0.10f, 0.42f, 0.08f, 0.10f, 0.875f, 0.41f, 0.085f, 0.10f)
    R.drawable.menu_listen_p -> Depth(0.72f, 0f, 0.90f, 0.21f, 0.17f, 0.055f, 0.09f, 0.485f, 0.16f, 0.05f, 0.88f, 0.56f, 0.17f, 0.05f)
    R.drawable.menu_listen_l -> Depth(0.62f, 0f, 0.175f, 0.25f, 0.09f, 0.11f, 0.805f, 0.24f, 0.10f, 0.11f, 0.57f, 0.445f, 0.055f, 0.07f)
    R.drawable.menu_games_p -> Depth(0.75f, 0f, 0.88f, 0.20f, 0.18f, 0.05f, 0.12f, 0.295f, 0.18f, 0.05f, 0.90f, 0.635f, 0.17f, 0.045f)
    R.drawable.menu_games_l -> Depth(0.71f, 0f, 0.27f, 0.33f, 0.08f, 0.09f, 0.785f, 0.24f, 0.085f, 0.10f)
    R.drawable.menu_create_p -> Depth(0.69f, 0f, 0.88f, 0.22f, 0.18f, 0.06f, 0.12f, 0.465f, 0.17f, 0.06f)
    R.drawable.menu_create_l -> Depth(0.55f, 0f, 0.155f, 0.25f, 0.095f, 0.13f, 0.83f, 0.235f, 0.10f, 0.13f)
    else -> Depth(0.75f, 0f)
}

/** Le décor posé sur une grille souple : chaque nœud glisse selon sa distance, le dessin s'étire sans se déchirer. */
private class DeepPicture(private val image: Bitmap, depth: Depth) {
    private val tall = image.height > image.width
    private val nx = if (tall) 24 else 44
    private val ny = if (tall) 44 else 24
    private val near = FloatArray((nx + 1) * (ny + 1)) { depth.at((it % (nx + 1)) / nx.toFloat(), (it / (nx + 1)) / ny.toFloat()) }
    private val at = FloatArray(near.size * 2)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    /** [far] : course des lointains (px). Cadrage : l'écran est rempli, les collines du bas restent visibles. */
    fun draw(c: android.graphics.Canvas, w: Float, h: Float, far: Float, tx: Float, ty: Float, alpha: Float = 1f, rise: Float = 1f) {
        paint.alpha = (alpha * 255f).toInt()
        val s = max((w + 2f * far) / image.width, (h + 2f * far) / image.height)
        val iw = image.width * s; val ih = image.height * s
        val left = (w - iw) / 2f; val top = -far + (h + 2f * far - ih) * 0.85f
        var i = 0
        for (j in 0..ny) for (k in 0..nx) {
            val d = near[i]; val go = far * (1f - 1.85f * d)          // le ciel suit l'inclinaison, les collines vont à l'opposé
            at[2 * i] = left + iw * k / nx + tx * go; at[2 * i + 1] = top + ih * j / ny + ty * go * 0.8f
            if (rise != 1f) {      // le décor se déploie : collines et arbres montent, nuages et fanions descendent
                val y = at[2 * i + 1] + (1f - rise) * d * (if (j > ny * 0.42f) 0.2f else -0.12f) * h
                at[2 * i + 1] = if (j == ny) max(y, h) else if (j == 0) min(y, 0f) else y      // (le rebond ne découvre jamais un bord)
            }
            i++
        }
        c.drawBitmapMesh(image, nx, ny, at, 0, null, 0, paint)
    }
}

private fun nightly(id: Int) = id == R.drawable.menu_games_p || id == R.drawable.menu_games_l

/** Depuis l'accueil, au calme : repeint d'avance les décors des autres menus, un par un, pour qu'ils s'ouvrent à la bonne saison. */
@Composable
internal fun WarmSeasons(ids: List<Int>) {
    val ctx = LocalContext.current.applicationContext; val res = LocalContext.current.resources
    val season = Seasons.look.value.season
    LaunchedEffect(ids, season) {
        if (season == null || season == Season.SUMMER) return@LaunchedEffect
        delay(900)
        withContext(Dispatchers.Default) {
            for (id in ids) if (!SeasonPaint.kept(ctx, id, season)) try {
                val src = ImageBitmap.imageResource(res, id).asAndroidBitmap()
                SeasonPaint.paint(id, src, season, depthOf(id).land, nightly(id), quiet = true)?.let { SeasonPaint.keep(ctx, id, season, it) }
            } catch (_: OutOfMemoryError) { return@withContext }
        }
    }
}

/** Le décor d'un menu, en relief quand on penche le téléphone. */
@Composable
internal fun DeepScenery(@DrawableRes id: Int, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext; val res = LocalContext.current.resources
    // (lu seulement s'il se voit : le plus souvent, le décor de la saison est déjà prêt)
    val image = remember(id) { lazy { ImageBitmap.imageResource(res, id).asAndroidBitmap() } }
    val picture = remember(id) { lazy { DeepPicture(image.value, depthOf(id)) } }
    // aux couleurs de la saison : repeint à côté, puis fondu par-dessus le dessin d'origine
    val season = Seasons.look.value.season
    var painted by remember(id, season) { mutableStateOf(season?.let { SeasonPaint.ready(ctx, id, it) }?.let { DeepPicture(it, depthOf(id)) }) }
    val shown = remember(id, season) { Animatable(if (painted != null) 1f else 0f) }
    LaunchedEffect(id, season) {
        if (season != null && painted == null) SeasonPaint.paint(id, image.value, season, depthOf(id).land, nightly(id))?.let {
            painted = DeepPicture(it, depthOf(id)); shown.animateTo(1f, tween(320))
            withContext(Dispatchers.IO) { SeasonPaint.keep(ctx, id, season, it) }
        }
    }
    // on vient de changer d'écran : le décor se dresse, comme dans un livre animé
    val rise = remember(id) { Animatable(if (PaperFold.justTurned()) 0f else 1f) }
    LaunchedEffect(id) { if (rise.value < 1f) rise.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 170f)) }
    UseTilt()
    Spacer(modifier.fillMaxSize().drawBehind {
        val far = if (Tilt.able) 16f * density * (min(size.width, size.height) / density / 400f).coerceIn(0.9f, 1.7f) else 0f
        val over = painted; val k = if (over == null) 0f else shown.value
        drawIntoCanvas {
            if (k < 1f) picture.value.draw(it.nativeCanvas, size.width, size.height, far, Tilt.x.floatValue, Tilt.y.floatValue, 1f, rise.value)
            if (k > 0f) over?.draw(it.nativeCanvas, size.width, size.height, far, Tilt.x.floatValue, Tilt.y.floatValue, k, rise.value)
        }
    })
}

/** Reflet irisé qui traverse un autocollant pendant qu'on penche le téléphone ; rien au repos. [seed] : chacun son instant. */
internal fun Modifier.hologram(seed: Int): Modifier = drawWithContent {
    drawContent()
    val tx = Tilt.x.floatValue; val ty = Tilt.y.floatValue
    val lit = min(1f, (abs(tx) + abs(ty)) * 1.6f)
    if (lit < 0.03f) return@drawWithContent
    val w = size.width
    val at = w * (0.5f + 0.9f * tx + 0.6f * ty + ((seed * 37) % 11 - 5) * 0.035f)
    val from = Offset(at - w * 0.75f, 0f); val to = Offset(at + w * 0.75f, w * 0.6f)
    // l'arc-en-ciel teinte le papier blanc, un trait de lumière passe en son milieu
    drawRect(
        Brush.linearGradient(
            0f to Color.White, 0.16f to Color(0xFFFFB3D6), 0.32f to Color(0xFFFFE08A), 0.46f to Color(0xFFC9F7B0),
            0.62f to Color(0xFF9FEBF5), 0.80f to Color(0xFFC3B4FF), 1f to Color.White, start = from, end = to
        ),
        alpha = 0.85f * lit, blendMode = BlendMode.Multiply
    )
    drawRect(
        Brush.linearGradient(0.40f to Color(0x00FFFFFF), 0.485f to Color(0xD9FFFFFF), 0.57f to Color(0x00FFFFFF), start = from, end = to),
        alpha = lit
    )
}
