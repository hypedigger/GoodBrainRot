package com.goodbrainrot.app.ui.shmup

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.res.ResourcesCompat
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
//  « GET READY » de Crimson Sky : lettres 3D extrudées, remplies de FEU animé.
//  - lettres = contours de la police du jeu (Rubik Black Italic), extrudées vers le bas (30 couches), contour sombre,
//    biseau (reflet chaud en haut à gauche, ombre en bas à droite), liseré de feu sur l'arête arrière ;
//  - feu À L'INTÉRIEUR des lettres : shader AGSL (bruit fractal déformé qui monte) sur Android 13+, sinon dégradé
//    animé + langues de feu additives ;
//  - braises qui s'envolent du haut des lettres, voile de chaleur au-dessus (AGSL), entrée « slam » (zoom + choc,
//    étincelles, onde, flash, secousse), reflet qui balaie les lettres, sortie qui « brûle » (zoom + embrasement).
//  Tout ce qui est coûteux (chemins, extrusion, biseau, flou) est construit UNE fois par taille ; aucune allocation
//  par image (pools de braises/étincelles, Paint/Matrix réutilisés).
// ===========================================================================

/** Instant du choc (s) : fin du zoom d'entrée. */
private const val GR_SLAM = 0.28f
/** Durée de la sortie (s), qui se termine pile à la fin de l'intro. */
private const val GR_EXIT = 0.32f

/** Horloge + secousse/flash, partagés avec l'écran d'intro (secousse de toute la carte, flash plein écran). */
internal class GetReadyClock(val totalS: Float) {
    /** Temps de l'animation (s) : ne démarre qu'une fois les lettres construites ET les shaders chauffés (sinon le
     *  premier rendu, plus long, mangeait le zoom d'entrée). */
    val t = mutableFloatStateOf(0f)
    /** Temps écoulé depuis l'affichage de l'écran (s) : cale la SORTIE sur la fin réelle de l'intro. */
    val tAbs = mutableFloatStateOf(0f)
    @Volatile var ready = false
    var started = false
    /** Décalage de secousse (px, fraction de [amp]) à l'instant courant. */
    fun shakeX(amp: Float): Float { val k = shakeK(); return if (k <= 0f) 0f else amp * k * sin(t.floatValue * 91f) }
    fun shakeY(amp: Float): Float { val k = shakeK(); return if (k <= 0f) 0f else amp * k * cos(t.floatValue * 73f + 1.3f) }
    private fun shakeK(): Float { if (!started) return 0f; val d = t.floatValue - GR_SLAM; return if (d < 0f || d > 0.5f) 0f else exp(-d * 7f) }
    /** Opacité du flash plein écran au choc (bref : on doit voir les lettres arriver). */
    fun flash(): Float { if (!started) return 0f; val d = t.floatValue - GR_SLAM; return if (d < 0f) 0f else 0.42f * exp(-d * 15f) }
}

@Composable
internal fun rememberGetReadyClock(totalS: Float): GetReadyClock {
    val c = remember(totalS) { GetReadyClock(totalS) }
    LaunchedEffect(c) {
        var start = -1L
        var animStart = -1L
        var slammed = false
        while (true) {
            withFrameNanos { now ->
                if (start < 0L) start = now
                c.tAbs.floatValue = (now - start) / 1e9f
                if (animStart < 0L && c.ready) animStart = now
                if (animStart >= 0L) c.t.floatValue = (now - animStart) / 1e9f
            }
            if (animStart >= 0L && !c.started) { c.started = true; SoundEngine.playWhoosh() }
            if (!slammed && c.started && c.t.floatValue >= GR_SLAM) { slammed = true; SoundEngine.playExplosion(true) }
        }
    }
    return c
}

// --- Shader AGSL : feu qui monte dans les lettres --------------------------------------------------------------
private const val FIRE_AGSL = """
uniform float uTime;
uniform float uScale;
uniform float4 uLines;   // haut/bas de la ligne 1, haut/bas de la ligne 2
uniform float uSplit;
uniform float uHeat;
float hash(float2 p) { p = fract(p * float2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float noise(float2 p) {
    float2 i = floor(p); float2 f = fract(p); float2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), u.x), mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x), u.y);
}
float fbm(float2 p) {
    float v = 0.0; float a = 0.5;
    for (int i = 0; i < 5; i++) { v += a * noise(p); p = p * 2.03 + float2(17.1, 9.2); a *= 0.5; }
    return v;
}
half4 main(float2 fc) {
    float top = fc.y < uSplit ? uLines.x : uLines.z;
    float bot = fc.y < uSplit ? uLines.y : uLines.w;
    float v = clamp((fc.y - top) / (bot - top), 0.0, 1.0);
    float2 p = fc / uScale * 2.6;
    float t = uTime;
    float2 q = float2(fbm(p + float2(0.0, t * 1.7)), fbm(p + float2(5.2, t * 1.25)));
    float n = fbm(p * float2(1.0, 0.55) + q * 1.6 + float2(0.0, t * 2.6));
    float f = v * 1.05 + (n - 0.5) * 1.35 + uHeat * 0.55 + 0.04;
    float3 c0 = float3(0.36, 0.03, 0.02);
    float3 c1 = float3(0.88, 0.12, 0.03);
    float3 c2 = float3(1.0, 0.46, 0.06);
    float3 c3 = float3(1.0, 0.80, 0.24);
    float3 c4 = float3(1.0, 0.97, 0.82);
    float3 col = mix(c0, c1, smoothstep(0.0, 0.32, f));
    col = mix(col, c2, smoothstep(0.28, 0.58, f));
    col = mix(col, c3, smoothstep(0.55, 0.84, f));
    col = mix(col, c4, smoothstep(0.86, 1.12, f));
    return half4(col, 1.0);
}
"""

// --- Shader AGSL : voile de chaleur (volutes translucides qui montent au-dessus des lettres) -------------------
private const val HAZE_AGSL = """
uniform float uTime;
uniform float uScale;
uniform float4 uBox;     // gauche, haut, droite, bas de la zone
uniform float uAmt;
float hash(float2 p) { p = fract(p * float2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float noise(float2 p) {
    float2 i = floor(p); float2 f = fract(p); float2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), u.x), mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x), u.y);
}
half4 main(float2 fc) {
    float2 p = fc / uScale;
    float h = clamp((uBox.w - fc.y) / (uBox.w - uBox.y), 0.0, 1.0);    // 0 en bas (lettres) -> 1 en haut
    float sx = clamp(min(fc.x - uBox.x, uBox.z - fc.x) / (uScale * 1.2), 0.0, 1.0);
    float w = noise(float2(p.x * 3.0 + sin(p.y * 4.0 + uTime * 3.0) * 0.6, p.y * 1.4 + uTime * 1.6));
    float s = smoothstep(0.55, 0.95, w) * (1.0 - h) * (1.0 - h) * sx;
    float a = s * uAmt;
    return half4(half3(1.0, 0.55, 0.18) * a, a);
}
"""

/** Une braise (pool fixe). */
private class GrEmber { var x = 0f; var y = 0f; var vx = 0f; var vy = 0f; var life = 0f; var max = 1f; var size = 1f; var seed = 0f }
/** Une étincelle du choc (pool fixe). */
private class GrSpark { var x = 0f; var y = 0f; var vx = 0f; var vy = 0f; var life = 0f; var max = 1f }

/** Tout ce qui dépend de la taille : chemins, bitmaps pré-rendus, shaders, pools. Construit une seule fois. */
private class GetReadyArt(ctx: android.content.Context, val w: Int, val h: Int) {
    val face = android.graphics.Path()
    val ts: Float
    val top1: Float; val bot1: Float; val top2: Float; val bot2: Float; val split: Float
    val bounds = RectF()
    val back: Bitmap      // ombre portée + halo + extrusion + contour
    val front: Bitmap     // biseau (reflet + ombre internes)
    val fire: Shader?     // AGSL (Android 13+)
    val haze: Shader?
    val spawnX: FloatArray; val spawnY: FloatArray; val nSpawn: Int
    val embers = Array(110) { GrEmber() }
    val sparks = Array(56) { GrSpark() }
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val pAdd = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)   // voile sombre derrière : les lettres ressortent même sur un fond rouge
    val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val glintMatrix = Matrix()
    val fbGrad1: LinearGradient; val fbGrad2: LinearGradient   // repli < Android 13 : dégradé de feu par ligne
    var lastT = -1f
    var emberAcc = 0f
    var sparksFired = false
    var exitBurst = false

    init {
        val tf = ResourcesCompat.getFont(ctx, R.font.rubik_black_italic)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = 100f; textAlign = Paint.Align.LEFT }
        // taille : « READY » occupe ~84 % de la largeur ; deux lignes empilées (comme l'ancien sprite)
        val wReady = tp.measureText("READY")
        ts = min(w * 0.84f / wReady * 100f, h * 0.36f)
        tp.textSize = ts
        val fm = tp.fontMetrics
        val capH = -fm.ascent * 0.72f                         // hauteur des capitales (Rubik : ~0,7 em)
        val gap = ts * 0.20f
        val depth = ts * 0.21f
        val blockH = capH * 2f + gap + depth
        val y0 = (h - blockH) / 2f + capH                     // ligne de base 1
        val y1 = y0 + gap + capH                              // ligne de base 2
        val l1 = android.graphics.Path(); val l2 = android.graphics.Path()
        val wGet = tp.measureText("GET"); val wRdy = tp.measureText("READY")
        tp.getTextPath("GET", 0, 3, (w - wGet) / 2f, y0, l1)
        tp.getTextPath("READY", 0, 5, (w - wRdy) / 2f, y1, l2)
        face.addPath(l1); face.addPath(l2)
        val b1 = RectF(); val b2 = RectF()
        l1.computeBounds(b1, true); l2.computeBounds(b2, true)
        face.computeBounds(bounds, true)
        top1 = b1.top; bot1 = b1.bottom; top2 = b2.top; bot2 = b2.bottom; split = (b1.bottom + b2.top) / 2f

        // ---- couche arrière ----
        back = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(back)
        val q = Paint(Paint.ANTI_ALIAS_FLAG)
        val ex = depth * 0.22f; val ey = depth
        // ombre portée floue
        q.color = 0xAA000000.toInt(); q.maskFilter = BlurMaskFilter(ts * 0.10f, BlurMaskFilter.Blur.NORMAL)
        c.save(); c.translate(ex * 1.6f, ey * 1.5f); c.drawPath(face, q); c.restore()
        // halo de feu derrière les lettres
        q.color = 0x99FF4A12.toInt(); q.maskFilter = BlurMaskFilter(ts * 0.22f, BlurMaskFilter.Blur.NORMAL)
        c.drawPath(face, q)
        q.maskFilter = null
        // extrusion : 30 couches, de l'arrière (presque noir) vers l'avant (cramoisi), légère lumière de flanc
        val n = 30
        for (i in n downTo 1) {
            val k = i.toFloat() / n                           // 1 = arrière, 0 = avant
            q.color = lerpArgb(0xFFC2340E.toInt(), 0xFF1A0202.toInt(), k)
            c.save(); c.translate(ex * k, ey * k); c.drawPath(face, q); c.restore()
        }
        // liseré de feu sur l'arête arrière (la lueur des flammes éclaire le bas des lettres)
        q.style = Paint.Style.STROKE; q.strokeWidth = ts * 0.022f; q.color = 0xCCFF6A1E.toInt()
        q.maskFilter = BlurMaskFilter(ts * 0.012f, BlurMaskFilter.Blur.NORMAL)
        c.save(); c.translate(ex, ey); c.drawPath(face, q); c.restore()
        q.maskFilter = null
        // contour sombre de la face (détache la face de l'extrusion)
        q.strokeWidth = ts * 0.05f; q.color = 0xFF240000.toInt(); q.strokeJoin = Paint.Join.ROUND
        c.drawPath(face, q)
        q.style = Paint.Style.FILL

        // ---- couche avant : biseau ----
        front = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val f = android.graphics.Canvas(front)
        val bev = ts * 0.035f
        val inv = android.graphics.Path()
        f.save(); f.clipPath(face)
        // reflet chaud : bande le long des arêtes haut-gauche
        inv.set(face); inv.offset(bev, bev); inv.fillType = android.graphics.Path.FillType.INVERSE_WINDING
        q.color = 0xEEFFF1B8.toInt(); q.maskFilter = BlurMaskFilter(bev * 0.45f, BlurMaskFilter.Blur.NORMAL)
        f.drawPath(inv, q)
        // ombre : bande le long des arêtes bas-droite
        inv.set(face); inv.offset(-bev, -bev); inv.fillType = android.graphics.Path.FillType.INVERSE_WINDING
        q.color = 0xB0480000.toInt()
        f.drawPath(inv, q)
        q.maskFilter = null
        f.restore()
        // fin liseré clair sur tout le contour (arête vive)
        q.style = Paint.Style.STROKE; q.strokeWidth = ts * 0.008f; q.color = 0x88FFE6A0.toInt()
        f.drawPath(face, q)
        q.style = Paint.Style.FILL

        // ---- shaders ----
        if (Build.VERSION.SDK_INT >= 33) {
            fire = android.graphics.RuntimeShader(FIRE_AGSL).apply {
                setFloatUniform("uScale", ts)
                setFloatUniform("uLines", top1, bot1, top2, bot2)
                setFloatUniform("uSplit", split)
            }
            haze = android.graphics.RuntimeShader(HAZE_AGSL).apply {
                setFloatUniform("uScale", ts)
                setFloatUniform("uBox", bounds.left - ts * 0.3f, bounds.top - ts * 1.3f, bounds.right + ts * 0.3f, top1 + capH * 0.35f)
            }
        } else { fire = null; haze = null }
        val fcol = intArrayOf(0xFFFFF4C0.toInt(), 0xFFFFC23A.toInt(), 0xFFFF6A12.toInt(), 0xFFC0180A.toInt())
        val fpos = floatArrayOf(0f, 0.28f, 0.62f, 1f)
        fbGrad1 = LinearGradient(0f, bot1, 0f, top1, fcol, fpos, Shader.TileMode.CLAMP)
        fbGrad2 = LinearGradient(0f, bot2, 0f, top2, fcol, fpos, Shader.TileMode.CLAMP)
        shadePaint.shader = RadialGradient(bounds.centerX(), bounds.centerY(), max(bounds.width(), bounds.height()) * 0.68f,
            intArrayOf(0x8C000000.toInt(), 0x59000000, 0x00000000), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        glowPaint.shader = RadialGradient(bounds.centerX(), bounds.centerY(), max(bounds.width(), bounds.height()) * 0.62f,
            intArrayOf(0x88FF5A1A.toInt(), 0x33FF2A0A, 0x00000000), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        glintPaint.shader = LinearGradient(-ts * 0.5f, 0f, ts * 0.5f, 0f,
            intArrayOf(0x00FFFFFF, 0xAAFFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)

        // ---- points de départ des braises : intérieur des lettres, près de leur bord SUPÉRIEUR ----
        val reg = Region(); reg.setPath(face, Region(0, 0, w, h))
        val sx = FloatArray(220); val sy = FloatArray(220); var ns = 0
        val rnd = Random(7)
        var tries = 0
        val probe = ts * 0.10f
        while (ns < sx.size && tries < 12000) {
            tries++
            val x = bounds.left + rnd.nextFloat() * bounds.width()
            val y = bounds.top + rnd.nextFloat() * bounds.height()
            if (reg.contains(x.toInt(), y.toInt()) && !reg.contains(x.toInt(), (y - probe).toInt())) { sx[ns] = x; sy[ns] = y; ns++ }
        }
        spawnX = sx; spawnY = sy; nSpawn = ns
    }

}

private fun lerpArgb(a: Int, b: Int, t: Float): Int {
    fun ch(s: Int) = ((a shr s and 0xFF) + ((b shr s and 0xFF) - (a shr s and 0xFF)) * t).toInt().coerceIn(0, 255)
    return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

private fun easeInCubic(x: Float) = x * x * x

/**
 * « GET READY » en 3D, rempli de feu. [clock] donne le temps (s) depuis l'apparition ; la sortie se termine à
 * [GetReadyClock.totalS]. Texte arcade en anglais (comme « STAGE 1 »), identique dans toutes les langues.
 */
@Composable
internal fun ShmupGetReadyFire(clock: GetReadyClock, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    // Construction (chemins, extrusion, flous : ~0,2 s) HORS du fil d'interface : l'écran d'intro s'affiche sans
    // à-coup ; l'animation (horloge) ne démarre qu'une fois les lettres prêtes.
    // (IO et non Default : les flux audio du jeu occupent en continu les fils de Default, la construction y attendait)
    val art = remember { mutableStateOf<GetReadyArt?>(null) }
    val size = remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(size.value) {
        val s = size.value
        if (s.width > 0 && s.height > 0 && (art.value?.let { it.w != s.width || it.h != s.height } != false)) {
            art.value = withContext(Dispatchers.IO) { GetReadyArt(ctx, s.width, s.height) }
        }
    }
    androidx.compose.foundation.layout.Spacer(
        modifier.fillMaxWidth().aspectRatio(1.45f)
            .onSizeChanged { size.value = it }
            .drawBehind {
                val a = art.value ?: return@drawBehind
                drawIntoCanvas { cv -> drawGetReady(cv.nativeCanvas, a, clock) }
            }
    )
}

/**
 * Pré-compilation des shaders de feu (le GPU les compile au premier usage : ~0,3 s de gel). Posé, invisible, sur
 * l'écran de choix du mode : quand le « GET READY » arrive, son zoom d'entrée est fluide dès la première image.
 */
@Composable
internal fun ShmupFireShaderWarmup() {
    if (Build.VERSION.SDK_INT < 33) return
    val st = remember {
        val fire = android.graphics.RuntimeShader(FIRE_AGSL).apply {
            setFloatUniform("uTime", 0f); setFloatUniform("uScale", 100f); setFloatUniform("uLines", 0f, 1f, 2f, 3f)
            setFloatUniform("uSplit", 1.5f); setFloatUniform("uHeat", 0f)
        }
        val haze = android.graphics.RuntimeShader(HAZE_AGSL).apply {
            setFloatUniform("uTime", 0f); setFloatUniform("uScale", 100f); setFloatUniform("uBox", 0f, 0f, 1f, 1f); setFloatUniform("uAmt", 0f)
        }
        Triple(fire, haze, Paint().apply { alpha = 1 })
    }
    androidx.compose.foundation.layout.Spacer(Modifier.size(1.dp).drawBehind {
        drawIntoCanvas { cv ->
            st.third.shader = st.first; cv.nativeCanvas.drawRect(0f, 0f, 1f, 1f, st.third)
            st.third.shader = st.second; cv.nativeCanvas.drawRect(0f, 0f, 1f, 1f, st.third)
        }
    })
}

private fun drawGetReady(c: android.graphics.Canvas, a: GetReadyArt, clock: GetReadyClock) {
    val tAbs = clock.tAbs.floatValue
    if (!clock.ready) {
        // 1re image : on « chauffe » les deux shaders (compilés au premier usage par le GPU) sur un pixel quasi
        // transparent, PUIS l'animation démarre : le zoom d'entrée n'est plus avalé par ce premier rendu plus long.
        if (Build.VERSION.SDK_INT >= 33) {
            a.p.alpha = 1
            a.fire?.let { (it as android.graphics.RuntimeShader).setFloatUniform("uTime", 0f); (it as android.graphics.RuntimeShader).setFloatUniform("uHeat", 0f); a.p.shader = it; c.drawRect(0f, 0f, 1f, 1f, a.p) }
            a.haze?.let { (it as android.graphics.RuntimeShader).setFloatUniform("uTime", 0f); (it as android.graphics.RuntimeShader).setFloatUniform("uAmt", 0f); a.p.shader = it; c.drawRect(0f, 0f, 1f, 1f, a.p) }
            a.p.shader = null; a.p.alpha = 255
        }
        clock.ready = true
        return
    }
    val t = clock.t.floatValue
    val dt = if (a.lastT < 0f) 0f else (t - a.lastT).coerceIn(0f, 0.05f)
    a.lastT = t
    val cx = a.bounds.centerX(); val cy = a.bounds.centerY()
    // la sortie est calée sur le temps RÉEL de l'intro (elle doit finir quand le jeu commence) ; exitStart est
    // ramené dans le temps de l'animation
    val exitStart = t + (clock.totalS - GR_EXIT - tAbs)
    // --- échelle / opacité : zoom d'entrée (slam), rebond, sortie qui « brûle » ---
    val scale: Float; val alpha: Float; var heat = 0f
    when {
        t < GR_SLAM && t < exitStart -> { val k = t / GR_SLAM; scale = 2.7f - 1.7f * easeInCubic(k); alpha = min(1f, k * 2.2f) }
        t < exitStart -> {
            val d = t - GR_SLAM
            scale = 1f + 0.075f * exp(-d * 6.5f) * cos(d * 26f) * -1f + 0.012f * sin(t * 3.1f)
            alpha = 1f
            heat = 0.10f * exp(-d * 3f)                                   // embrasement au choc
        }
        else -> { val k = ((t - exitStart) / GR_EXIT).coerceIn(0f, 1f); scale = 1f + 0.28f * k * k; alpha = 1f - k * k; heat = 0.25f + 0.6f * k }
    }
    if (alpha <= 0.005f) return
    val a255 = (alpha * 255f).toInt().coerceIn(0, 255)

    // --- voile sombre + halo de fond pulsant ---
    a.shadePaint.alpha = a255
    c.save(); c.scale(1f, 0.62f, cx, cy)
    c.drawCircle(cx, cy, max(a.bounds.width(), a.bounds.height()) * 0.68f * scale, a.shadePaint)
    c.restore()
    a.glowPaint.alpha = ((0.75f + 0.25f * sin(t * 13f) * sin(t * 7.3f)) * a255).toInt().coerceIn(0, 255)
    c.drawCircle(cx, cy, max(a.bounds.width(), a.bounds.height()) * 0.62f * scale, a.glowPaint)

    c.save()
    c.scale(scale, scale, cx, cy)
    // --- lettres : arrière (ombre, halo, extrusion, contour), face en feu, biseau ---
    a.p.alpha = a255; a.p.shader = null
    c.drawBitmap(a.back, 0f, 0f, a.p)
    // calque seulement pendant les fondus (entrée/sortie) : à pleine opacité on dessine directement
    val sl = if (a255 < 255) c.saveLayerAlpha(a.bounds.left - 4f, a.bounds.top - 4f, a.bounds.right + 4f, a.bounds.bottom + 4f, a255)
             else c.save()
    val fire = a.fire
    if (fire != null && Build.VERSION.SDK_INT >= 33) {
        val rs = fire as android.graphics.RuntimeShader
        rs.setFloatUniform("uTime", t)
        rs.setFloatUniform("uHeat", heat)
        a.p.alpha = 255; a.p.shader = rs
        c.drawPath(a.face, a.p)
        a.p.shader = null
    } else {
        // repli : dégradé de feu par ligne + langues de feu additives qui montent
        c.save(); c.clipPath(a.face)
        a.p.alpha = 255
        a.p.shader = a.fbGrad1; c.drawRect(a.bounds.left, a.top1, a.bounds.right, a.split, a.p)
        a.p.shader = a.fbGrad2; c.drawRect(a.bounds.left, a.split, a.bounds.right, a.bot2, a.p)
        a.p.shader = null
        val lineH = a.bot1 - a.top1
        for (i in 0 until 26) {
            val fx = a.bounds.left + ((i * 0.618034f) % 1f) * a.bounds.width()
            val ph = ((t * (0.9f + (i % 5) * 0.12f) + i * 0.37f) % 1f)
            val base = if (i % 2 == 0) a.bot1 else a.bot2
            val fy = base - ph * lineH * 1.1f
            val r = a.ts * (0.16f - 0.10f * ph)
            a.pAdd.color = if (ph < 0.4f) 0x66FFE38A else 0x55FF7A20
            c.drawOval(fx - r * 0.6f, fy - r * 1.3f, fx + r * 0.6f, fy + r * 0.6f, a.pAdd)
        }
        c.restore()
    }
    a.p.alpha = 255
    c.drawBitmap(a.front, 0f, 0f, a.p)
    // reflet qui balaie les lettres après le choc
    val gk = (t - GR_SLAM - 0.18f) / 0.55f
    if (gk in 0f..1f) {
        c.save(); c.clipPath(a.face)
        a.glintMatrix.setRotate(-22f)
        a.glintMatrix.postTranslate(a.bounds.left - a.ts + gk * (a.bounds.width() + a.ts * 2f), 0f)
        a.glintPaint.shader.setLocalMatrix(a.glintMatrix)
        c.drawRect(a.bounds, a.glintPaint)
        c.restore()
    }
    c.restoreToCount(sl)
    c.restore()

    // --- voile de chaleur au-dessus des lettres ---
    val haze = a.haze
    if (haze != null && Build.VERSION.SDK_INT >= 33 && t > GR_SLAM) {
        val rs = haze as android.graphics.RuntimeShader
        rs.setFloatUniform("uTime", t)
        rs.setFloatUniform("uAmt", 0.32f * alpha * min(1f, (t - GR_SLAM) * 3f))
        a.p.shader = rs; a.p.alpha = 255
        c.drawRect(a.bounds.left - a.ts * 0.3f, a.bounds.top - a.ts * 1.3f, a.bounds.right + a.ts * 0.3f, a.top1 + a.ts * 0.25f, a.p)
        a.p.shader = null
    }

    // --- étincelles du choc ---
    if (!a.sparksFired && t >= GR_SLAM) {
        a.sparksFired = true
        for (s in a.sparks) {
            val ang = Random.nextFloat() * 2f * PI.toFloat()
            val sp = a.ts * (3.5f + Random.nextFloat() * 9f)
            s.x = cx + cos(ang) * a.bounds.width() * 0.25f; s.y = cy + sin(ang) * a.bounds.height() * 0.2f
            s.vx = cos(ang) * sp; s.vy = sin(ang) * sp * 0.7f - a.ts * 2f
            s.max = 0.35f + Random.nextFloat() * 0.45f; s.life = s.max
        }
    }
    a.pAdd.strokeCap = Paint.Cap.ROUND
    for (s in a.sparks) {
        if (s.life <= 0f) continue
        s.life -= dt
        s.vy += a.ts * 9f * dt
        s.vx *= (1f - 2.2f * dt); s.vy *= (1f - 2.2f * dt)
        s.x += s.vx * dt; s.y += s.vy * dt
        val k = (s.life / s.max).coerceIn(0f, 1f)
        a.pAdd.style = Paint.Style.STROKE; a.pAdd.strokeWidth = a.ts * 0.028f * (0.4f + k)
        a.pAdd.color = if (k > 0.5f) 0xFFFFF0B0.toInt() else 0xFFFF9A30.toInt()
        a.pAdd.alpha = (k * 255f).toInt()
        c.drawLine(s.x, s.y, s.x - s.vx * 0.035f, s.y - s.vy * 0.035f, a.pAdd)
    }
    a.pAdd.style = Paint.Style.FILL
    // onde de choc
    val wk = (t - GR_SLAM) / 0.42f
    if (wk in 0f..1f) {
        a.pAdd.style = Paint.Style.STROKE; a.pAdd.strokeWidth = a.ts * 0.09f * (1f - wk)
        a.pAdd.color = 0xFFFFB050.toInt(); a.pAdd.alpha = ((1f - wk) * 200f).toInt()
        val rx = a.bounds.width() * (0.45f + 0.55f * wk); val ry = a.bounds.height() * (0.45f + 0.75f * wk)
        c.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, a.pAdd)
        a.pAdd.style = Paint.Style.FILL
    }

    // --- braises qui s'envolent du haut des lettres ---
    if (t >= GR_SLAM && a.nSpawn > 0) {
        val rate = if (t >= exitStart) 260f else 70f
        if (t >= exitStart && !a.exitBurst) { a.exitBurst = true; a.emberAcc += 40f }
        a.emberAcc += rate * dt
        while (a.emberAcc >= 1f) {
            a.emberAcc -= 1f
            val e = a.embers.firstOrNull { it.life <= 0f } ?: break
            val i = Random.nextInt(a.nSpawn)
            e.x = cx + (a.spawnX[i] - cx) * scale; e.y = cy + (a.spawnY[i] - cy) * scale
            e.vx = (Random.nextFloat() - 0.5f) * a.ts * 0.9f
            e.vy = -a.ts * (0.9f + Random.nextFloat() * 1.6f)
            e.max = 0.7f + Random.nextFloat() * 0.9f; e.life = e.max
            e.size = a.ts * (0.018f + Random.nextFloat() * 0.028f)
            e.seed = Random.nextFloat() * 6.28f
        }
        if (a.emberAcc > 1f) a.emberAcc = 0f
    }
    for (e in a.embers) {
        if (e.life <= 0f) continue
        e.life -= dt
        e.vx += sin(t * 5f + e.seed) * a.ts * 1.6f * dt              // tourbillons de l'air chaud
        e.vy -= a.ts * 0.6f * dt
        e.x += e.vx * dt; e.y += e.vy * dt
        val k = (e.life / e.max).coerceIn(0f, 1f)
        val fl = 0.7f + 0.3f * sin(t * 31f + e.seed * 5f)
        a.pAdd.color = 0xFFFF5A14.toInt(); a.pAdd.alpha = (k * 70f * fl).toInt()
        c.drawCircle(e.x, e.y, e.size * 2.0f, a.pAdd)
        a.pAdd.color = if (k > 0.55f) 0xFFFFF2B8.toInt() else 0xFFFFA43A.toInt(); a.pAdd.alpha = (k * 255f * fl).toInt()
        c.drawCircle(e.x, e.y, e.size * (0.6f + 0.4f * k), a.pAdd)
    }
}
