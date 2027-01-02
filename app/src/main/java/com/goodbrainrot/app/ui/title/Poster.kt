package com.goodbrainrot.app.ui.title

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.util.Log
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.mascot.MascotEgl
import kotlinx.coroutines.delay
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// Les affiches : un écran de départ qui est une image vivante, propre à son jeu. Elle est dessinée par la carte graphique
// dans une vue posée devant celle du jeu ; quand elle s'en va, elle devient transparente et le jeu est déjà là, derrière.
// ===========================================================================

/** L'instant à dessiner. [go] : les secondes depuis que l'on a touché l'écran, négatif tant qu'on ne l'a pas fait. */
internal class PosterTime(@JvmField var t: Float = 0f, @JvmField var dt: Float = 0f, @JvmField var go: Float = -1f)

/** Une affiche. [load] prépare les images hors du fil de rendu ; [create] les confie à la carte ; [draw] dessine. */
internal abstract class PosterArt {
    /** Quand le jeu peut commencer derrière, et quand l'affiche a disparu (secondes après le toucher). */
    abstract val reveal: Float
    abstract val gone: Float
    abstract fun load(res: Resources, land: Boolean, title: String)
    abstract fun create(w: Int, h: Int)
    abstract fun draw(p: PosterTime, w: Int, h: Int)
}

/**
 * Pose l'affiche par-dessus le jeu. [go] : on a touché l'écran. [onReveal] : le jeu peut commencer, l'affiche le cache encore ;
 * [onGone] : elle a fini, on peut l'enlever.
 */
@Composable
internal fun PosterLayer(make: () -> PosterArt, title: String, state: PosterState, base: Color, onReveal: () -> Unit, onGone: () -> Unit = {}) {
    val context = LocalContext.current; val land = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    val view = remember(land) { PosterView(context, make(), land, title) }; val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current; val reveal by rememberUpdatedState(onReveal); val gone by rememberUpdatedState(onGone)
    DisposableEffect(owner, view) { val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause() else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }; owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs); view.onPause() } }
    LaunchedEffect(state.go, view) { if (state.go) { view.leave(); while (!view.revealed) delay(8); if (!state.open) { state.open = true; reveal() }; while (!view.finished) delay(8); state.gone = true; gone() } }
    var shown by remember(view) { mutableStateOf(false) }; LaunchedEffect(view) { while (!view.shown) delay(16); shown = true }; val veil by animateFloatAsState(if (shown) 0f else 1f, tween(320), label = "poster")
    androidx.compose.runtime.key(view) { AndroidView(factory = { view }, modifier = Modifier.fillMaxSize()) }; if (veil > 0f) Box(Modifier.fillMaxSize().drawBehind { drawRect(base, alpha = veil) })
}

/** Où l'affiche en est : là, on a touché l'écran, le jeu a commencé derrière, partie. */
internal class PosterState { var go by mutableStateOf(false); var open by mutableStateOf(false); var gone by mutableStateOf(false)
    fun reset() { go = false; open = false; gone = false } }

/**
 * Ce qui s'écrit par-dessus l'affiche : le record, le reste, et l'appel à toucher l'écran. [ready] : le jeu est prêt derrière ;
 * si on touche avant, on part dès qu'il l'est. [side] : la place de l'appel quand l'écran est couché. [cues] : les sons du
 * départ, chacun à sa seconde.
 */
@Composable
internal fun PosterCall(state: PosterState, look: TitleLook, name: String, unit: Float, ready: Boolean, best: String?, icon: DrawScope.() -> Unit, side: Alignment = Alignment.BottomEnd, cues: List<Pair<Float, () -> Unit>> = emptyList(), extra: (@Composable () -> Unit)? = null) = BoxWithConstraints(Modifier.fillMaxSize().semantics { contentDescription = name; heading() }) {
    val land = maxWidth > maxHeight; val wide = maxWidth; val call = stringResource(R.string.title_touch); var asked by remember { mutableStateOf(false) }; val out = state.go; val list by rememberUpdatedState(cues)
    LaunchedEffect(asked, ready) { if (asked && ready) state.go = true }
    LaunchedEffect(out) { if (out) { var t = 0f; for ((at, play) in list) { if (at > t) hold(at - t); t = at; play() } } }
    TouchAnywhere(call, !asked) { asked = true }
    val room: Dp = if (land) minOf(wide * 0.34f, 470.dp) else wide - 36.dp
    Column(Modifier.align(if (land) side else Alignment.BottomCenter).padding(end = if (land && side != Alignment.BottomCenter) 32.dp else 0.dp, bottom = if (land && side == Alignment.CenterEnd) 0.dp else 20.dp).then(if (land) Modifier.width(room) else Modifier), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp * unit)) {
        if (!out) { if (best != null) TitleRecord(look, best, unit, icon = icon); extra?.invoke() }; TouchCall(look, call, unit, asked, room, flat = true) }
}

internal class PosterView(ctx: Context, private val art: PosterArt, land: Boolean, title: String) : PacedGlView(ctx) {
    @Volatile private var loaded = false; @Volatile private var failed = false; @Volatile private var asked = false
    @Volatile var revealed = false; private set
    @Volatile var shown = false; private set
    @Volatile var finished = false; private set
    init {
        setEGLContextClientVersion(3); setEGLConfigChooser(MascotEgl { }); holder.setFormat(PixelFormat.TRANSLUCENT); setZOrderMediaOverlay(true); setPreserveEGLContextOnPause(true)
        Thread({ try { art.load(resources, land, title); loaded = true } catch (e: Throwable) { Log.e(TAG, "load", e); failed = true } }, "poster").start()
        setRenderer(Scene()); renderMode = RENDERMODE_CONTINUOUSLY
    }
    fun leave() { asked = true }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); if (w > 0 && h > 0) { val k = min(1f, sqrt(MAX_PX / (w.toFloat() * h))); holder.setFixedSize((w * k).toInt(), (h * k).toInt()) } }
    private inner class Scene : GLSurfaceView.Renderer {
        private val p = PosterTime(); private var w = 1; private var h = 1; private var made = false; private var last = 0L
        override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) { made = false }
        override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { this.w = max(1, w); this.h = max(1, h); made = false }
        override fun onDrawFrame(gl: GL10?) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, w, h); GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            if (failed) { shown = true; if (asked) { revealed = true; finished = true }; return }; if (!loaded) return
            val now = FramePacer.glTime(); val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now; p.dt = dt; p.t += dt
            if (asked) p.go = if (p.go < 0f) 0f else p.go + dt
            if (p.go >= art.reveal) revealed = true; if (p.go >= art.gone) { finished = true; return }
            try { if (!made) { art.create(w, h); made = true }; art.draw(p, w, h); shown = true } catch (e: Throwable) { Log.e(TAG, "draw", e); failed = true }
        }
    }
    private companion object { const val TAG = "Poster"; const val MAX_PX = 2.6e6f }
}

/** Ce qu'il faut de la carte graphique pour une affiche. */
internal object PosterGl {
    const val NOISE = "float h1(vec2 p){ vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); } float vn(vec2 p){ vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f); return mix(mix(h1(i), h1(i + vec2(1, 0)), f.x), mix(h1(i + vec2(0, 1)), h1(i + vec2(1, 1)), f.x), f.y); } float fbm(vec2 p){ return 0.5 * vn(p) + 0.27 * vn(p * 2.03 + 7.1) + 0.15 * vn(p * 4.1 + 3.7) + 0.08 * vn(p * 8.2 + 1.3); }\n"
    /** Tout l'écran ; uv : 0 en haut à gauche. */
    const val FULL = "#version 300 es\nlayout(location=0) in vec2 a; out vec2 uv; void main(){ uv = vec2(a.x * 0.5 + 0.5, 0.5 - a.y * 0.5); gl_Position = vec4(a, 0.0, 1.0); }"
    fun program(vert: String, frag: String): Int {
        fun one(type: Int, src: String): Int { val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s); val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0); check(ok[0] != 0) { "shader: " + GLES30.glGetShaderInfoLog(s) }; return s }
        val p = GLES30.glCreateProgram(); GLES30.glAttachShader(p, one(GLES30.GL_VERTEX_SHADER, vert)); GLES30.glAttachShader(p, one(GLES30.GL_FRAGMENT_SHADER, frag)); GLES30.glLinkProgram(p); val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); check(ok[0] != 0) { "link: " + GLES30.glGetProgramInfoLog(p) }; return p
    }
    private val QUAD = floats(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
    fun floats(a: FloatArray): FloatBuffer = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }
    fun quad() { GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, QUAD); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) }
    fun texture(b: Bitmap, mip: Boolean = true): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0]); GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, b, 0); if (mip) GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D); filter(mip); return id[0]
    }
    private fun filter(mip: Boolean) { GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, if (mip) GLES30.GL_LINEAR_MIPMAP_LINEAR else GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE) }
    /** Une image où dessiner : (texture, cadre). */
    fun target(w: Int, h: Int): IntArray {
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0]); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null); filter(false)
        val f = IntArray(1); GLES30.glGenFramebuffers(1, f, 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, f[0]); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, t[0], 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); return intArrayOf(t[0], f[0], w, h)
    }
    fun bind(unit: Int, tex: Int) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex) }
    fun i(p: Int, n: String, v: Int) = GLES30.glUniform1i(GLES30.glGetUniformLocation(p, n), v)
    fun f1(p: Int, n: String, v: Float) = GLES30.glUniform1f(GLES30.glGetUniformLocation(p, n), v)
    fun f2(p: Int, n: String, a: Float, b: Float) = GLES30.glUniform2f(GLES30.glGetUniformLocation(p, n), a, b)
    fun f4(p: Int, n: String, v: FloatArray) = GLES30.glUniform4f(GLES30.glGetUniformLocation(p, n), v[0], v[1], v[2], v[3])
    fun image(res: Resources, id: Int): Bitmap = BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false })
    /** Dessin par-dessus ce qui est là, les couleurs déjà multipliées par leur transparence. */
    fun over() { GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA) }
    fun plus() { GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE) }

    /** Le nom du jeu sur une ou deux lignes de même largeur, coupé là où les lignes s'équilibrent. */
    fun lines(name: String): List<String> {
        val n = name.uppercase(); val cuts = n.indices.filter { n[it] == ' ' || n[it] == '-' }; if (cuts.isEmpty()) return listOf(n)
        val c = cuts.minBy { kotlin.math.abs(it - (n.length - it - 1)) }; return listOf(n.substring(0, if (n[c] == '-') c + 1 else c), n.substring(c + 1))
    }
    /** Le titre en blanc sur rien, [w] points de large ; chaque ligne remplit la largeur, sans jamais dépasser [most] fois la plus petite. */
    fun title(res: Resources, font: Int, name: String, w: Int, track: Float = 0f, lean: Float = 0f, most: Float = 1.55f, pad: Float = 0.05f, rows: Int = 2): Bitmap {
        val face = res.getFont(font); val ls = if (rows == 1) listOf(name.uppercase()) else lines(name); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = face; color = -1; letterSpacing = track; textSkewX = -lean }
        val inner = w * (1f - 2f * pad); p.textSize = 100f; val sizes = ls.map { 100f * inner / p.measureText(it) }; val cap = sizes.min() * most; val s = sizes.map { min(it, cap) }
        val r = android.graphics.Rect(); val tall = ls.indices.map { p.textSize = s[it]; p.getTextBounds("H", 0, 1, r); r.height().toFloat() }; val gap = tall.min() * 0.24f; val h = tall.sum() + gap * (ls.size - 1) + 2f * pad * w + tall.last() * 0.1f
        val b = Bitmap.createBitmap(w, h.toInt(), Bitmap.Config.ARGB_8888); val c = Canvas(b); var y = pad * w
        for (i in ls.indices) { p.textSize = s[i]; y += tall[i]; c.drawText(ls[i], (w - p.measureText(ls[i])) / 2f + lean * tall[i] * 0.0f, y, p); y += gap }
        return b
    }
}
