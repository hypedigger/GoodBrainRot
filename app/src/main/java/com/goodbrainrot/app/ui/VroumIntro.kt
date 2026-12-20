package com.goodbrainrot.app.ui

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

// ===========================================================================
// Vroum — habillage du GÉNÉRIQUE (bandes cinéma, fondu, flashs d'impact, vignette, lignes de vitesse, logo qui
// claque) et ÉCRAN TITRE (logo animé, bolide du joueur sur son plateau tournant, « Touche pour jouer »).
// La 3D vit dans VroumCine.kt ; ce calque lit son horloge à chaque image (lectures dans les lambdas de dessin :
// pas de recomposition par image).
// ===========================================================================

/** Place du logo, la même dans le générique et sur l'écran titre (il ne bouge pas au passage de l'un à l'autre). */
@Composable
private fun LogoSlot(landscape: Boolean, content: @Composable (Modifier) -> Unit) {
    // portrait : en haut, sur toute la largeur ; paysage : moitié gauche (le bolide occupe la droite)
    Box(Modifier.fillMaxSize(), contentAlignment = if (landscape) Alignment.CenterStart else Alignment.TopCenter) {
        content(if (landscape) Modifier.padding(start = 28.dp, bottom = 70.dp).fillMaxWidth(0.5f).aspectRatio(2.3f)
                else Modifier.padding(top = 60.dp).fillMaxWidth(0.92f).aspectRatio(2.3f))
    }
}

/** Calque du générique : tape = passer directement à l'écran titre. */
@Composable
internal fun VroumIntroOverlay(view: VroumCineView, onReady: () -> Unit, onSkip: () -> Unit, onDone: () -> Unit) {
    val clock = remember { mutableFloatStateOf(0f) }
    val speed = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(view) {
        // le film (et sa bande-son, sur laquelle il se cale) ne part qu'une fois la 3D prête : rien n'est manqué
        val t0 = System.nanoTime()
        while (!view.renderer.ready && System.nanoTime() - t0 < 6_000_000_000L) withFrameNanos { }
        onReady()
        view.renderer.started = true
        while (true) {
            withFrameNanos { }
            clock.floatValue = view.renderer.time; speed.floatValue = view.renderer.speedFx
            if (view.renderer.ambient) { onDone(); break }
        }
    }
    // le logo est composé un peu avant d'apparaître : ses images sont prêtes au moment où il claque
    val logoSoon by remember { derivedStateOf { clock.floatValue >= VCine.SLAM - 1.5f } }
    val speedPath = remember { Path() }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onPress = { onSkip() }) }) {
        val landscape = maxWidth > maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val t = clock.floatValue; val sp = speed.floatValue
            val w = size.width; val h = size.height
            // lignes de vitesse : pointes claires qui fuient du centre (comme en course)
            if (sp > 0.04f) {
                val cx = w / 2f; val cy = h * 0.46f; val rMax = hypot(w / 2f, h / 2f) * 1.1f
                val nL = (16 + 30 * sp).toInt()
                speedPath.rewind()
                for (i in 0 until nL) {
                    val h1 = ((i * 7919 + 13) % 1000) / 1000f; val h2 = ((i * 104729 + 7) % 1000) / 1000f
                    val ph = (t * (1.7f + 1.9f * h1) + h2) % 1f
                    val ang = (i + h2 * 0.8f) / nL * 6.2832f; val ca = cos(ang); val sa = sin(ang)
                    val r0 = rMax * (0.45f + 0.5f * ph); val len = rMax * (0.08f + 0.18f * sp) * (0.5f + ph); val wd = h / 100f * (0.25f + 0.45f * h1) * (0.6f + ph)
                    val x0 = cx + ca * r0; val y0 = cy + sa * r0; val x1 = cx + ca * (r0 + len); val y1 = cy + sa * (r0 + len)
                    speedPath.moveTo(x0, y0); speedPath.lineTo(x1 - sa * wd, y1 + ca * wd); speedPath.lineTo(x1 + sa * wd, y1 - ca * wd); speedPath.close()
                }
                clipRect { drawPath(speedPath, Color.White.copy(alpha = 0.10f + 0.30f * sp)) }
            }
            // vignette
            drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0x66000000), Color(0xCC000000)), center = Offset(w / 2f, h / 2f), radius = hypot(w, h) * 0.62f))
            // flashs d'impact : atterrissage, boost, logo
            var fl = 0f
            for ((at, k) in listOf(VCine.LAND to 0.55f, VCine.BOOST to 0.7f, VCine.SLAM to 0.95f)) { val d = t - at; if (d >= 0f && d < 0.35f) fl = maxOf(fl, k * (1f - d / 0.35f)) }
            if (fl > 0f) drawRect(Color.White.copy(alpha = fl))
            // bandes cinéma : elles s'ouvrent quand le logo arrive
            val bar = (if (landscape) 0.115f else 0.075f) * h * (1f - VCine.smooth((t - VCine.SLAM - 0.1f) / 0.8f))
            if (bar > 0.5f) { drawRect(Color.Black, size = Size(w, bar)); drawRect(Color.Black, Offset(0f, h - bar), Size(w, bar)) }
            // ouverture au noir
            val fade = 1f - VCine.smooth(t / 0.9f)
            if (fade > 0f) drawRect(Color.Black.copy(alpha = fade))
        }
        if (logoSoon) LogoSlot(landscape) { m -> VroumLogo({ clock.floatValue - VCine.SLAM }, m) }
    }
}

// ---------------------------------------------------------------------------
// LOGO « VROUM / VROUUUUUUUM » : lettres épaisses en italique, extrusion 3D, contour encre, dégradé coucher de soleil,
// traînées de vitesse, reflet qui balaie. Les deux mots sont peints UNE fois dans des images (le gros texte coûte cher
// à redessiner) ; chaque image ne fait plus que les poser, les mettre à l'échelle et y glisser le reflet.
// ---------------------------------------------------------------------------

private class LogoArt(val w: Int, val h: Int, val a: Bitmap, val b: Bitmap, val maskA: Bitmap, val maskB: Bitmap,
                      val ax: Float, val aw: Float, val ay: Float, val asz: Float, val bx: Float, val bw: Float, val by: Float, val bsz: Float)

private fun renderLogo(face: Typeface, w: Int, h: Int): LogoArt {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    val big = h * 0.50f; val small = h * 0.40f
    fill.textSize = big; val wA = fill.measureText("VROUM")
    fill.textSize = small; val wB = fill.measureText("VROUUUUUUUM")
    // « VROUM » en très gros, la 2e ligne plus fine mais sur toute la largeur
    val fitA = minOf(1.25f, w * 0.70f / wA); val fitB = minOf(1f, w * 0.88f / wB)
    val szA = big * fitA; val szB = small * fitB
    val xA = w * 0.5f - wA * fitA * 0.5f - w * 0.04f; val yA = h * 0.56f
    val xB = w * 0.5f - wB * fitB * 0.5f + w * 0.05f; val yB = h * 0.95f
    fun word(text: String, x: Float, y: Float, sz: Float): Pair<Bitmap, Bitmap> {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(bmp)
        // traînées de vitesse à gauche du mot
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; shader = LinearGradient(x - sz * 2.4f, 0f, x, 0f, 0x00FFFFFF, 0xCCFFE7A8.toInt(), Shader.TileMode.CLAMP) }
        for (i in 0 until 4) { val yy = y - sz * (0.16f + 0.17f * i); val len = sz * (1.3f + 0.5f * ((i * 37) % 5) / 4f)
            line.strokeWidth = sz * (0.07f - 0.012f * i); c.drawLine(x - len - sz * 0.15f, yy, x - sz * 0.12f - i * sz * 0.05f, yy, line) }
        // extrusion (profondeur) vers le bas-droite
        val ext = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = sz; color = 0xFF3A1460.toInt() }
        val depth = (sz * 0.085f).toInt().coerceAtLeast(2)
        for (d in depth downTo 1) c.drawText(text, x + d * 0.55f, y + d, ext)
        // lueur douce + contour encre
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = sz; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeWidth = sz * 0.2f; color = 0x33FF7A3D }
        c.drawText(text, x, y, glow)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = sz; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeWidth = sz * 0.11f; color = 0xFF1B0B33.toInt() }
        c.drawText(text, x, y, ink)
        // remplissage : dégradé coucher de soleil (crème -> or -> orange -> rose)
        fill.textSize = sz
        fill.shader = LinearGradient(0f, y - sz * 0.75f, 0f, y + sz * 0.05f, intArrayOf(0xFFFFF8DC.toInt(), 0xFFFFD25A.toInt(), 0xFFFF8A3D.toInt(), 0xFFFF4F8B.toInt()), floatArrayOf(0f, 0.38f, 0.72f, 1f), Shader.TileMode.CLAMP)
        c.drawText(text, x, y, fill)
        // masque des lettres seules (pour le reflet)
        val m = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8); val cm = android.graphics.Canvas(m)
        val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = sz; color = 0xFFFFFFFF.toInt() }
        cm.drawText(text, x, y, mp)
        return bmp to m
    }
    val (a, ma) = word("VROUM", xA, yA, szA)
    val (b, mb) = word("VROUUUUUUUM", xB, yB, szB)
    return LogoArt(w, h, a, b, ma, mb, xA, wA * fitA, yA, szA, xB, wB * fitB, yB, szB)
}

/** [since] = secondes depuis l'arrivée du logo (négatif : pas encore là). Il claque (grossi -> taille, rebond),
 *  la 2e ligne arrive en glissant, puis il respire et un reflet le balaie toutes les 3,2 s. */
@Composable
internal fun VroumLogo(since: () -> Float, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val face = remember { ResourcesCompat.getFont(ctx, R.font.rubik_black_italic) ?: Typeface.DEFAULT_BOLD }
    val holder = remember { arrayOfNulls<LogoArt>(1) }
    val tools = remember {
        object {
            val bmp = Paint(Paint.FILTER_BITMAP_FLAG)
            val shine = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                shader = LinearGradient(0f, 0f, 1f, 0f, intArrayOf(0x00FFFFFF, 0xDDFFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            }
            val m = Matrix()
        }
    }
    Canvas(modifier) {
        val w = size.width.toInt(); val h = size.height.toInt()
        if (w <= 0 || h <= 0) return@Canvas
        var art = holder[0]
        if (art == null || art.w != w || art.h != h) { art = renderLogo(face, w, h); holder[0] = art }
        val s1 = since()
        if (s1 < 0f) return@Canvas
        val k1 = VCine.smooth(s1 / 0.32f)
        val bounce = if (s1 > 0.32f) 1f + 0.06f * exp(-(s1 - 0.32f) * 7f) * sin((s1 - 0.32f) * 26f) else 1f
        val sc = (2.4f - 1.4f * k1) * bounce
        val a1 = VCine.smooth(s1 / 0.12f)
        val s2 = (s1 - 0.1f).coerceAtLeast(0f); val k2 = VCine.smooth(s2 / 0.3f)
        val bob = sin(s1 * 2.1f) * h * 0.012f
        drawIntoCanvas { cv ->
            val c = cv.nativeCanvas
            val p = tools
            c.save()
            c.translate(w / 2f, h / 2f + bob); c.scale(sc, sc); c.translate(-w / 2f, -h / 2f)
            fun word(b: Bitmap, mask: Bitmap, dx: Float, alpha: Float, x: Float, tw: Float, y: Float, sz: Float, phase: Float) {
                if (alpha <= 0.01f) return
                c.save(); c.translate(dx, 0f)
                p.bmp.alpha = (alpha * 255).toInt(); c.drawBitmap(b, 0f, 0f, p.bmp)
                // reflet : une bande oblique blanche qui traverse les lettres
                val cyc = ((s1 + phase) % 3.2f) / 0.9f
                if (cyc in 0f..1f && s1 > 0.5f) {
                    val bx = x - sz + (tw + sz * 2f) * cyc
                    p.m.reset(); p.m.setScale(sz * 0.7f, 1f); p.m.postSkew(-0.5f, 0f); p.m.postTranslate(bx - sz * 0.35f, y)
                    p.shine.shader.setLocalMatrix(p.m); p.shine.alpha = (alpha * 255).toInt()
                    c.drawBitmap(mask, 0f, 0f, p.shine)
                }
                c.restore()
            }
            word(art.a, art.maskA, 0f, a1, art.ax, art.aw, art.ay, art.asz, 0f)
            word(art.b, art.maskB, (1f - k2) * w * 0.9f, a1 * VCine.smooth(s2 / 0.12f), art.bx, art.bw, art.by, art.bsz, 0.25f)
            c.restore()
        }
    }
}

// ---------------------------------------------------------------------------
// ÉCRAN TITRE : la route au crépuscule défile derrière (vue 3D en fond), le logo en haut, le bolide du joueur en grand
// sur un plateau lumineux, une invitation qui pulse. Toucher n'importe où = menu des modes.
// ---------------------------------------------------------------------------

@Composable
internal fun VroumTitleScreen(spr: VSprites, hero: Int, logoSince: Float, onPlay: () -> Unit, onBack: () -> Unit) {
    val look by Settings.vroumLook
    val paint = vroumPaintOf(hero, look)
    val base = spr.paintBase.getOrNull(hero) ?: V_PINK
    val col = paintColor(base, paint)
    val img = spr.fronts.getOrNull(hero) ?: spr.vehicles.getOrNull(hero)
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) { val n = withFrameNanos { it }; clock.floatValue = (n - t0) / 1e9f } }
    val tt = { clock.floatValue }
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 140f)) }
    val filter = remember(paint) { paintFilter(paint) }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { onPlay() }) }) {
        val landscape = maxWidth > maxHeight
        // voile : la 3D reste lisible au milieu, le haut et le bas s'assombrissent pour le logo et l'invitation
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(0f to Color(0xB0120A2A), 0.32f to Color(0x30120A2A), 0.62f to Color(0x40120A2A), 1f to Color(0xE0120A2A)))
            drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0x99000000)), center = Offset(size.width / 2f, size.height * 0.55f), radius = hypot(size.width, size.height) * 0.6f))
            // fondu d'entrée depuis le générique
            val k = (1f - tt() / 0.45f).coerceIn(0f, 1f); if (k > 0f) drawRect(Color.Black.copy(alpha = 0.55f * k))
        }
        LogoSlot(landscape) { m -> VroumLogo({ logoSince + tt() }, m) }
        // le bolide sur son plateau
        val heroBox = if (landscape) Modifier.align(Alignment.CenterEnd).padding(end = maxWidth * 0.04f).offset(y = maxHeight * 0.04f).fillMaxHeight(0.84f).aspectRatio(1.1f)
                      else Modifier.align(Alignment.Center).offset(y = maxHeight * 0.05f).fillMaxWidth(0.86f).aspectRatio(1.0f)
        Box(heroBox.graphicsLayer { val e = enter.value; scaleX = 0.75f + 0.25f * e; scaleY = 0.75f + 0.25f * e; alpha = e.coerceIn(0f, 1f) }) {
            HeroTurntable(img, col, filter, tt)
        }
        // invitation : sous le logo (paysage) ou en bas (portrait) ; le texte rétrécit plutôt que d'être coupé
        Box(if (landscape) Modifier.align(Alignment.BottomStart).padding(start = 28.dp, bottom = 36.dp).fillMaxWidth(0.5f) else Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 52.dp),
            contentAlignment = Alignment.Center) {
            Box(Modifier
                .graphicsLayer { val pulse = 0.5f + 0.5f * sin(tt() * 4.2f); scaleX = 1f + 0.04f * pulse; scaleY = 1f + 0.04f * pulse }
                .clip(RoundedCornerShape(30.dp))
                .drawBehind {
                    val pulse = 0.5f + 0.5f * sin(tt() * 4.2f)
                    drawRect(Brush.horizontalGradient(listOf(Color(0xCC1B0B33), Color(0xE62A1250), Color(0xCC1B0B33))))
                    drawRoundRect(Brush.horizontalGradient(listOf(Color.Transparent, V_GOLD.copy(alpha = 0.5f + 0.5f * pulse), Color.Transparent)),
                        cornerRadius = CornerRadius(30.dp.toPx()), style = Stroke(2.dp.toPx()))
                }
                .padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlayChevrons(tt, flip = true)
                    Box(Modifier.weight(1f, fill = false).padding(horizontal = 10.dp)) {
                        FitText(stringResource(R.string.vroum_tap_to_play).uppercase(), 20f, weight = FontWeight.Black, italic = true, spacing = 1.5f, shadow = Shadow(Color(0x99000000), Offset(0f, 3f), 6f))
                    }
                    PlayChevrons(tt, flip = false)
                }
            }
        }
        BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart))
    }
}

/** Trois chevrons dorés qui s'allument à la suite (encadrent « Touche pour jouer »). */
@Composable
private fun PlayChevrons(t: () -> Float, flip: Boolean) {
    Canvas(Modifier.size(width = 28.dp, height = 18.dp)) {
        for (i in 0..2) {
            val k = ((t() * 2.4f - i * 0.22f) % 1f + 1f) % 1f
            val a = 0.25f + 0.75f * (1f - k)
            val x0 = if (flip) size.width * (0.72f - i * 0.3f) else size.width * (0.1f + i * 0.3f)
            val dir = if (flip) -1f else 1f
            val p = Path().apply { moveTo(x0, size.height * 0.15f); lineTo(x0 + dir * size.width * 0.2f, size.height * 0.5f); lineTo(x0, size.height * 0.85f) }
            drawPath(p, V_GOLD.copy(alpha = a), style = Stroke(size.height * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Le bolide de face sur un plateau tournant lumineux : halo à sa couleur, anneaux en rotation, reflet au sol,
 *  ralenti moteur (vibration), coup de gaz toutes les 4 s, reflet de lumière qui glisse sur la carrosserie. */
@Composable
internal fun HeroTurntable(img: ImageBitmap?, col: Color, filter: ColorFilter?, t: () -> Float) {
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val time = t()
            val w = size.width; val h = size.height
            val c = Offset(w / 2f, h * 0.84f)
            // halo derrière le bolide (lumière de contre-jour à sa couleur)
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.5f), col.copy(alpha = 0.12f), Color.Transparent), center = Offset(w / 2f, h * 0.55f), radius = w * 0.55f), w * 0.55f, Offset(w / 2f, h * 0.55f))
            // plateau : disque elliptique lumineux, anneaux en pointillés qui tournent
            val rx = w * 0.48f; val ry = rx * 0.2f
            drawOval(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.32f), col.copy(alpha = 0.3f), Color.Transparent), center = c, radius = rx), Offset(c.x - rx, c.y - ry), Size(rx * 2f, ry * 2f))
            for (ring in 0..1) {
                val rr = rx * (0.74f + 0.22f * ring); val n = 36
                for (i in 0 until n) {
                    if (i % 3 == 2) continue
                    val a = i * 6.2832f / n + time * (if (ring == 0) 0.6f else -0.4f)
                    val p0 = Offset(c.x + cos(a) * rr, c.y + sin(a) * rr * 0.2f); val p1 = Offset(c.x + cos(a + 0.09f) * rr, c.y + sin(a + 0.09f) * rr * 0.2f)
                    val front = sin(a) > 0f
                    drawLine((if (ring == 0) V_GOLD else Color.White).copy(alpha = if (front) 0.85f else 0.3f), p0, p1, strokeWidth = (if (front) 3.2f else 2f) * density, cap = StrokeCap.Round)
                }
            }
        }
        if (img != null) {
            val painter = remember(img) { BitmapPainter(img) }
            // reflet au sol (retourné, qui s'efface)
            Image(painter, null, contentScale = ContentScale.Fit, colorFilter = filter,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.8f).fillMaxHeight(0.36f).offset(y = 10.dp)
                    .graphicsLayer { scaleY = -1f; alpha = 0.26f; compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent { drawContent(); drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), blendMode = BlendMode.DstIn) })
            // le bolide : ralenti moteur + coup de gaz (il s'écrase sur ses suspensions), reflet qui balaie la carrosserie
            Image(painter, null, contentScale = ContentScale.Fit, colorFilter = filter,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).fillMaxWidth(0.8f).fillMaxHeight(0.74f)
                    .graphicsLayer {
                        val time = t()
                        val rev = ((time % 4f) - 2.6f).let { if (it in 0f..0.5f) sin(it / 0.5f * 3.1416f) else 0f }
                        val jit = sin(time * 52f) * 0.6f + sin(time * 37f) * 0.4f
                        translationY = (jit * 0.5f + rev * 3f) * density
                        scaleX = 1f + 0.03f * rev; scaleY = 1f - 0.04f * rev; transformOrigin = TransformOrigin(0.5f, 1f)
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        val cyc = (t() % 3.6f) / 1.1f
                        if (cyc < 1f) { val bx = -size.width * 0.4f + size.width * 1.8f * cyc
                            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent), start = Offset(bx - size.width * 0.18f, 0f), end = Offset(bx + size.width * 0.18f, size.height * 0.4f)), blendMode = BlendMode.SrcAtop) }
                    })
        }
    }
}
