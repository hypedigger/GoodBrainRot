package com.goodbrainrot.app.ui.words

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.Quality
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotEgl
import com.goodbrainrot.app.ui.mascot.MascotGl
import com.goodbrainrot.app.ui.mascot.MascotMeshes
import com.goodbrainrot.app.ui.mascot.Thrift
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.FutureTask
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

internal class WordsGlView(ctx: Context, val renderer: WordsRenderer) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(2); setEGLConfigChooser(MascotEgl { }); setPreserveEGLContextOnPause(true); setRenderer(renderer); renderMode = RENDERMODE_CONTINUOUSLY
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh); if (w <= 0 || h <= 0) return
        // une très grande tablette n'a pas besoin de tous ses points
        val k = min(1f, sqrt(Quality.pixels(3_400_000f) / (w.toFloat() * h))); holder.setFixedSize(max(1, (w * k).toInt()), max(1, (h * k).toInt()))
    }
}

/** Les images du jeu, décodées à part pendant que l'écran s'ouvre, et les lettres de la langue, dessinées ici. */
internal class WordsArt(private val ctx: Context, letters: CharArray, qu: Boolean) {
    val names: List<String> = letters.map { if (qu && it == 'q') "Qu" else it.uppercaseChar().toString() } + (1..9).map { "$it" }
    class Pics(val pieces: Bitmap, val tray: Bitmap, val tall: Bitmap, val wide: Bitmap, val glyphs: Bitmap)
    private fun task() = FutureTask { Pics(read(R.drawable.words_pieces, light), read(R.drawable.words_tray, false), read(R.drawable.words_bakery_tall, false), read(R.drawable.words_bakery_wide, false), glyphs()) }.also { Thread(it, "words-art").start() }
    private val light = Quality.light
    private var next: FutureTask<Pics>? = task()
    /** À chaque nouveau contexte 3D ; les images sont rendues une fois envoyées. */
    fun take(): Pics { val t = next ?: task(); next = null; return t.get() }

    private fun read(id: Int, half: Boolean): Bitmap = BitmapFactory.decodeResource(ctx.resources, id, BitmapFactory.Options().apply { inScaled = false; inPremultiplied = false; if (half) inSampleSize = 2 })
    private fun glyphs(): Bitmap {
        val b = Bitmap.createBitmap(SHEET_W, SHEET_H, Bitmap.Config.ALPHA_8); val c = Canvas(b)
        val face = try { ResourcesCompat.getFont(ctx, R.font.rubik_black) } catch (_: Resources.NotFoundException) { null } ?: Typeface.DEFAULT_BOLD
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textAlign = Paint.Align.CENTER; textSize = CELL * EM }
        val r = android.graphics.Rect(); p.getTextBounds("H", 0, 1, r); val middle = r.exactCenterY()
        for ((i, s) in names.withIndex()) {
            p.textScaleX = 1f; val w = p.measureText(s); if (w > CELL * 0.86f) p.textScaleX = CELL * 0.86f / w
            c.drawText(s, (i % COLS + 0.5f) * CELL, (i / COLS + 0.5f) * CELL - middle, p)
        }
        return b
    }
    companion object { const val SHEET_W = 2048; const val SHEET_H = 1024; const val COLS = 11; const val CELL = SHEET_W / COLS.toFloat(); /** Taille des lettres dans leur case, et taille de la case en rayons de biscuit. */ const val EM = 0.78f; const val SPAN = 1.08f / EM }
}

/** Assemble les morceaux du plateau dans un seul tampon. */
internal class WordsPaint {
    var v = FloatArray(SIZE * 6 * 900); private set
    var n = 0; private set
    fun clear() { n = 0 }
    private fun put(x: Float, y: Float, s: Float, t: Float, r: Float, g: Float, b: Float, a: Float, mode: Float, aux: Float) {
        if (n + SIZE > v.size) v = v.copyOf(v.size * 2)
        v[n++] = x; v[n++] = y; v[n++] = s; v[n++] = t; v[n++] = r; v[n++] = g; v[n++] = b; v[n++] = a; v[n++] = mode; v[n++] = aux
    }
    var r = 1f; var g = 1f; var b = 1f; var a = 1f
    fun color(r: Float, g: Float, b: Float, a: Float) { this.r = r; this.g = g; this.b = b; this.a = a }
    fun plain(a: Float = 1f) = color(1f, 1f, 1f, a)

    /** Un rectangle tourné, centré en ([x], [y]), demi-côtés [hw] et [hh] ; la texture va de (s0, t0) en haut à gauche à (s1, t1) en bas à droite. */
    fun quad(x: Float, y: Float, hw: Float, hh: Float, rot: Float, s0: Float, t0: Float, s1: Float, t1: Float, mode: Float, aux: Float = 0f) {
        val c = cos(rot); val s = sin(rot); val ax = hw * c; val ay = hw * s; val bx = -hh * s; val by = hh * c
        val x0 = x - ax + bx; val y0 = y - ay + by; val x1 = x + ax + bx; val y1 = y + ay + by; val x2 = x + ax - bx; val y2 = y + ay - by; val x3 = x - ax - bx; val y3 = y - ay - by
        put(x0, y0, s0, t0, r, g, b, a, mode, aux); put(x3, y3, s0, t1, r, g, b, a, mode, aux); put(x2, y2, s1, t1, r, g, b, a, mode, aux)
        put(x0, y0, s0, t0, r, g, b, a, mode, aux); put(x2, y2, s1, t1, r, g, b, a, mode, aux); put(x1, y1, s1, t0, r, g, b, a, mode, aux)
    }
    /** Le morceau numéro [i] de la planche ; [sx], [sy] : sa taille (1 : la vraie). */
    fun piece(i: Int, x: Float, y: Float, sx: Float, sy: Float, rot: Float, mode: Float = 0f, aux: Float = 0f) { val s = i % 4 / 4f; val t = i / 4 / 4f; quad(x, y, 1.25f * sx, 1.25f * sy, rot, s + E, t + E, s + 0.25f - E, t + 0.25f - E, mode, aux) }
    /** Un quart d'une case (miettes, éclats, givre). */
    fun bit(i: Int, q: Int, x: Float, y: Float, size: Float, rot: Float) { val s = i % 4 / 4f + (q % 2) / 8f; val t = i / 4 / 4f + (q / 2) / 8f; quad(x, y, size, size, rot, s + E, t + E, s + 0.125f - E, t + 0.125f - E, 0f) }
    fun glyph(i: Int, x: Float, y: Float, size: Float, sx: Float, sy: Float, rot: Float, mode: Float, aux: Float = 0f) {
        val s = i % WordsArt.COLS * CS; val t = i / WordsArt.COLS * CT; val h = WordsArt.SPAN / 2 * size; quad(x, y, h * sx, h * sy, rot, s, t, s + CS, t + CT, mode, aux)
    }
    fun soft(x: Float, y: Float, rx: Float, ry: Float, power: Float = 1.6f, rot: Float = 0f) = quad(x, y, rx, ry, rot, -1f, -1f, 1f, 1f, 3f, power)
    fun flame(x: Float, y: Float, w: Float, h: Float, seed: Float) = quad(x, y + h / 2, w / 2, h / 2, 0f, -1f, 1f, 1f, 0f, 4f, seed)

    /** Un éclat de biscuit et ce qu'il porte de la lettre : un triangle coupé en deux, au bord irrégulier. */
    fun shard(s: Shard, piece: Int, glyph: Int, ember: Boolean) {
        val step = 2f * PI.toFloat() / WordsStage.PARTS; val a0 = s.part * step + WordsStage.CUT[s.part]; val a1 = (s.part + 1) * step + WordsStage.CUT[(s.part + 1) % WordsStage.PARTS]; val am = (a0 + a1) / 2; val jag = 0.10f * (if (s.part % 2 == 0) 1 else -1)
        val px = floatArrayOf(0f, cos(a0) * 0.5f - sin(a0) * jag, cos(a0) * 1.12f, cos(am) * 1.16f, cos(a1) * 1.12f, cos(a1) * 0.5f + sin(a1) * jag); val py = floatArrayOf(0f, sin(a0) * 0.5f + cos(a0) * jag, sin(a0) * 1.12f, sin(am) * 1.16f, sin(a1) * 1.12f, sin(a1) * 0.5f - cos(a1) * jag)
        val mx = cos(am) * 0.55f; val my = sin(am) * 0.55f; val c = cos(s.rot) * s.size; val q = sin(s.rot) * s.size
        fun at(i: Int, mode: Int) {
            val x = px[i]; val y = py[i]; val wx = s.x + (x - mx * 0.6f) * c - (y - my * 0.6f) * q; val wy = s.y + (x - mx * 0.6f) * q + (y - my * 0.6f) * c
            if (mode == 0) put(wx, wy, piece % 4 / 4f + (0.5f + x / 2.5f) / 4f, piece / 4 / 4f + (0.5f - y / 2.5f) / 4f, r, g, b, a, 0f, 0f)
            else { val u = (0.5f + x / WordsArt.SPAN).coerceIn(0f, 1f); val v = (0.5f - y / WordsArt.SPAN).coerceIn(0f, 1f); put(wx, wy, (glyph % WordsArt.COLS + u) * CS, (glyph / WordsArt.COLS + v) * CT, r, g, b, a, if (ember) 2f else 1f, 0f) }
        }
        for (mode in 0..(if (glyph >= 0) 1 else 0)) for (i in 1..4) { at(0, mode); at(i, mode); at(i + 1, mode) }
    }
    companion object { const val SIZE = 10; private const val E = 0.0015f; private const val CS = WordsArt.CELL / WordsArt.SHEET_W; private const val CT = WordsArt.CELL / WordsArt.SHEET_H }
}

internal class WordsRenderer(private val stage: WordsStage, private val art: WordsArt, private val hero: Mascot) : GLSurfaceView.Renderer {
    /** Où va chaque chose ; donné par l'écran, en pixels de la vue. */
    @Volatile var layout: WordsLayout? = null
    /** Au menu et à la fin, pas de plaque : BrainRot seul, à cette place. */
    @Volatile var alone: Zone? = null
    /** L'heure qu'il est au fournil : le matin est doré, le soir plus chaud. */
    @Volatile var hour = 0f
    @Volatile var failed = false; private set
    /** La première vraie image est à l'écran. */
    @Volatile var shown = false; private set

    private class Prog(val id: Int) { private val at = HashMap<String, Int>(); fun u(n: String) = at.getOrPut(n) { glGetUniformLocation(id, n) } }
    private var back: Prog? = null; private var tray: Prog? = null; private var board: Prog? = null; private val tex = IntArray(5); private var pics: WordsArt.Pics? = null
    private val gl = MascotGl(); private val vp = FloatArray(16); private val paint = WordsPaint(); private val quad = floats(16); private var buf = floats(WordsPaint.SIZE * 6 * 900); private var vbo = 0
    private var w = 1; private var h = 1; private var last = 0L; private var light = 0f

    override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) {
        try {
            val p = art.take(); glGenTextures(5, tex, 0)
            for ((i, b) in listOf(p.pieces, p.tray, p.tall, p.wide, p.glyphs).withIndex()) {
                glBindTexture(GL_TEXTURE_2D, tex[i]); val mips = i == 0 || i == 4
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, if (mips) GL_LINEAR_MIPMAP_LINEAR else GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
                GLUtils.texImage2D(GL_TEXTURE_2D, 0, b, 0); if (mips) glGenerateMipmap(GL_TEXTURE_2D); b.recycle()
            }
            back = link(WordsShaders.PIC_VS, WordsShaders.BACK_FS, "aP", "aT"); tray = link(WordsShaders.PIC_VS, WordsShaders.TRAY_FS, "aP", "aT"); board = link(WordsShaders.VS, WordsShaders.FS, "aP", "aT", "aC", "aM")
            val id = IntArray(1); glGenBuffers(1, id, 0); vbo = id[0]; gl.create(); last = 0L; if (gl.failed) failed = true
        } catch (e: Exception) { failed = true; Log.w("WordsGl", "create", e) }
    }
    private fun link(vs: String, fs: String, vararg names: String): Prog {
        val p = glCreateProgram(); val st = IntArray(1)
        for ((t, src) in listOf(GL_VERTEX_SHADER to vs, GL_FRAGMENT_SHADER to fs)) { val s = glCreateShader(t); glShaderSource(s, src.trim()); glCompileShader(s); glGetShaderiv(s, GL_COMPILE_STATUS, st, 0); check(st[0] != 0) { glGetShaderInfoLog(s) }; glAttachShader(p, s) }
        for ((i, n) in names.withIndex()) glBindAttribLocation(p, i, n); glLinkProgram(p); glGetProgramiv(p, GL_LINK_STATUS, st, 0); check(st[0] != 0) { glGetProgramInfoLog(p) }; return Prog(p)
    }
    override fun onSurfaceChanged(g: GL10?, width: Int, height: Int) { w = max(1, width); h = max(1, height); glViewport(0, 0, w, h) }

    override fun onDrawFrame(g: GL10?) {
        val now = FramePacer.glTime(); val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now
        glClearColor(0.10f, 0.05f, 0.03f, 1f); glDepthMask(true); glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        val l = layout; if (l == null || failed) return
        val zx = w / l.w; val zy = h / l.h                     // (la surface peut avoir moins de points que l'écran)
        light += (hour - light) * min(1f, dt * 0.8f)
        synchronized(stage) {
            stage.step(dt)
            glDisable(GL_DEPTH_TEST); glDisable(GL_CULL_FACE); glEnable(GL_BLEND); glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
            val glow = stage.warm * stage.warm + 0.018f * sin(stage.time * 3.1f) + 0.014f * sin(stage.time * 7.3f) + 0.03f; val tr = 1f + 0.03f * light; val tg = 1f - 0.07f * light; val tb = 1f - 0.20f * light
            val a = if (l.wide) 1728f / 800f else 800f / 1728f; val s = l.w / l.h; val cu = if (s > a) 0.5f else 0.5f * s / a; val cv = if (s > a) 0.5f * a / s else 0.5f
            picture(back!!, tex[if (l.wide) 3 else 2], -1f, 1f, 1f, -1f, 0.5f - cu, 0.5f - cv, 0.5f + cu, 0.5f + cv, tr, tg, tb, glow)
            val only = alone; if (only != null) { brain(l, only, dt, zx, zy); if (stage.bits.isNotEmpty() && dressed()) shown = true; return }
            val jolt = stage.shake * stage.shake * sin(stage.time * 61f) * 0.10f; val dx = jolt * l.k
            fun nx(px: Float) = px / l.w * 2f - 1f
            fun ny(py: Float) = 1f - py / l.h * 2f
            // la plaque pose une ombre sur le mur
            view(l, dx); paint.clear(); paint.color(0.05f, 0.02f, 0.01f, 0.62f); paint.soft(0.15f, WordsLayout.MID - 0.45f, 6.7f, 9.0f, 0.55f); flush(l, dx)
            picture(tray!!, tex[1], nx(l.tray.x + dx), ny(l.tray.y), nx(l.tray.right + dx), ny(l.tray.bottom), 0f, 0f, 1f, 1f, tr, 0.5f + tg / 2, 0.45f + tb * 0.55f, stage.warm * 0.5f)
            glEnable(GL_SCISSOR_TEST); val x0 = l.sx(-WordsLayout.INNER_SIDE) * zx; val y0 = l.sy(WordsLayout.INNER_LOW) * zy; glScissor(x0.toInt(), (h - y0).toInt(), (2 * WordsLayout.INNER_SIDE * l.k * zx).toInt(), ((WordsLayout.INNER_TOP - WordsLayout.INNER_LOW) * l.k * zy).toInt())
            paint.clear(); under(); flush(l, dx); glDisable(GL_SCISSOR_TEST)
            brain(l, l.hero, dt, zx, zy)
            glDisable(GL_DEPTH_TEST); glDepthMask(false); paint.clear(); over(); flush(l, dx); glDepthMask(true)
        }
        if (!shown && stage.bits.isNotEmpty() && dressed()) shown = true
    }

    // ------------------------------------------------------------------ le plateau
    private fun under() {
        val p = paint
        for (c in 0 until WordBoard.COLS) { val k = stage.ice[c]; if (k <= 0.01f) continue
            val low = WordsLayout.iceLow(); val tall = WordsLayout.iceHigh(c) - low; val hh = tall * k; val fat = 1f + (1f - k) * 0.16f; val x = WordsLayout.cx(c)
            p.color(0.20f, 0.14f, 0.12f, 0.34f * k); p.soft(x + 0.14f, low + hh / 2 - 0.10f, 1.0f, hh * 0.72f + 0.2f, 0.9f)
            p.plain(min(1f, k * 1.8f)); val art = if (c % 2 == 1) 10 else 11; val own = if (c % 2 == 1) 1.54f else 0.68f; p.piece(art, x, low + hh / 2, fat, hh / own, 0f) }
        // un mot montré, un mot choisi : la lueur passe sous les biscuits voisins
        val n = stage.path.size; val sh = stage.no * sin(stage.time * 55f) * 0.09f
        for (b in stage.bits) if (b.state == Bit.State.REST && b.hintAt in 0f..1.5f) { val e = sin(b.hintAt / 1.5f * PI.toFloat()); p.color(1f, 0.78f, 0.36f, 0.75f * e); p.soft(b.x, b.y, 1.45f, 1.40f, 0.8f) }
        for (b in stage.bits) if (b.state != Bit.State.FLY && b.lift <= 0.01f) biscuit(b, 0f)
        if (n > 0) {
            val hot = if (stage.right) 1f else 0.42f; val beat = 0.94f + 0.06f * sin(stage.time * 6f)
            for (b in stage.path) { p.color(1f, 0.50f, 0.12f, 0.55f * hot * b.lift * beat); p.soft(b.x + sh, b.y, 1.75f, 1.70f, 1.1f) }
            for (b in stage.path) { p.color(1f, if (stage.right) 0.98f else 0.90f, if (stage.right) 0.90f else 0.80f, b.lift * (0.62f + 0.38f * hot)); p.piece(9, b.x + sh, b.y + 0.03f, 1.02f, 1.02f, b.rot) }
        }
        for (b in stage.bits) if (b.state != Bit.State.FLY && b.lift > 0.01f) biscuit(b, if (b.picked) sh else 0f)
        p.plain(if (stage.right) 1f else 0.8f)
        for (i in 1 until n) { val a = stage.path[i - 1]; val b = stage.path[i]; p.piece(14, (a.x + b.x) / 2 + sh, (a.y + b.y) / 2, 0.30f, 0.30f, kotlin.math.atan2(b.y - a.y, b.x - a.x)) }
        for (b in stage.bits) if (b.heat > 0.02f && b.state == Bit.State.REST) flames(b)
        dust(false)
    }
    /** Un biscuit posé : son ombre, sa pâte, sa braise, sa lettre et ses points. */
    private fun biscuit(b: Bit, push: Float) {
        val p = paint; val up = b.lift; val sx = b.size * (1f - b.squash * 0.55f) * (1f + 0.055f * up); val sy = b.size * (1f + b.squash) * (1f + 0.055f * up); val x = b.x + push; val y = b.y + 0.05f * up + b.squash * 0.45f
        p.color(0.22f, 0.10f, 0.06f, 0.62f); p.soft(b.x + push + 0.17f + 0.10f * up, b.y - 0.17f - 0.10f * up, 1.10f, 1.06f, 0.62f)
        if (b.state == Bit.State.BURN && b.t > 0f) { p.plain(); p.piece(sheet(b), x, y, sx, sy, b.rot, 5f, b.t / WordsStage.BURN); return }
        p.plain(); if (b.heat < 0.99f) p.piece(sheet(b), x, y, sx, sy, b.rot)
        if (b.heat > 0.01f) { val g = 0.95f + 0.10f * sin(stage.time * 4f + b.id); p.color(g, g, g, b.heat); p.piece(8, x, y, sx, sy, b.rot) }
        if (b.flavour == Flavour.RAINBOW) return
        val c = cos(b.rot); val s = sin(b.rot); val dx = 0.40f * sx; val dy = -0.456f * sy; val pts = art.names.size - 9 + points[b.letter] - 1
        if (b.heat < 0.99f) { p.plain(1f - b.heat); p.glyph(b.letter, x, y, 1f, sx, sy, b.rot, 1f); p.glyph(pts, x + dx * c - dy * s, y + dx * s + dy * c, 0.25f, sx, sy, b.rot, 1f) }
        if (b.heat > 0.01f) { p.plain(b.heat); p.glyph(b.letter, x, y, 1f, sx, sy, b.rot, 2f, b.id % 7f); p.glyph(pts, x + dx * c - dy * s, y + dx * s + dy * c, 0.25f, sx, sy, b.rot, 2f, b.id % 7f) }
    }
    /** Ce que vaut chaque lettre ; donné par l'écran avec le dictionnaire. */
    @Volatile var points = IntArray(64) { 1 }
    private fun sheet(b: Bit) = sheet(b.flavour, b.look)
    private fun sheet(f: Flavour, look: Int) = when (f) { Flavour.PLAIN -> look; Flavour.EMBER -> 8; Flavour.HONEY -> 4; Flavour.MINT -> 5; Flavour.POP -> 6; Flavour.RAINBOW -> 7 }
    private fun flames(b: Bit) {
        val p = paint; val q = b.id % 13 / 13f; p.color(1f, 0.34f, 0.07f, 0.34f * b.heat * (0.9f + 0.1f * sin(stage.time * 6f + b.id))); p.soft(b.x, b.y, 2.1f, 2.0f, 1.8f)
        p.plain(b.heat); val y = b.y + 0.66f; p.flame(b.x - 0.42f, y, 0.42f, 0.62f, q + 1f); p.flame(b.x + 0.02f, y + 0.06f, 0.52f, 0.86f, q + 2f); p.flame(b.x + 0.44f, y, 0.40f, 0.56f, q + 3f)
    }

    // ------------------------------------------------------------------ devant BrainRot : ce qu'il avale, ce qui se casse
    private fun over() {
        val p = paint
        for (b in stage.bits) if (b.state == Bit.State.FLY && b.t > -10f) biscuit(b, 0f)
        for (s in stage.shards) { p.plain(min(1f, s.life * 3f)); p.shard(s, sheet(s.flavour, s.look), if (s.flavour == Flavour.RAINBOW) -1 else s.letter, s.flavour == Flavour.EMBER) }
        dust(true)
    }
    private fun dust(front: Boolean) {
        val p = paint; val d = stage.dust
        for (i in 0 until d.size) { val k = d.kind[i]; if (k < 0) continue; val f = d.life[i] / d.span[i]
            when (k) {
                Dust.CRUMB, Dust.CHIP, Dust.SNOW -> if (front) { p.plain(min(1f, f * 4f)); p.bit(if (k == Dust.CRUMB) 12 else if (k == Dust.CHIP) 13 else 15, d.look[i], d.x[i], d.y[i], d.r[i] * 1.7f, d.rot[i]) }
                Dust.SPARK -> if (!front) { p.color(1f, 0.62f, 0.20f, min(1f, f * 2f)); p.soft(d.x[i], d.y[i], d.r[i] * 1.5f, d.r[i] * 1.5f, 1.2f); p.color(1f, 0.35f, 0.08f, 0.30f * f); p.soft(d.x[i], d.y[i], d.r[i] * 5f, d.r[i] * 5f, 2f) }
                Dust.STEAM -> if (!front) { p.color(0.96f, 0.97f, 1f, 0.26f * min(1f, f * 1.6f) * min(1f, (1f - f) * 6f)); p.soft(d.x[i], d.y[i], d.r[i], d.r[i], 1.6f) }
                Dust.GLINT -> if (front) { p.color(1f, 0.86f, 0.48f, min(1f, f * 2f) * (0.6f + 0.4f * sin(d.rot[i] * 2f))); p.soft(d.x[i], d.y[i], d.r[i] * 1.6f, d.r[i] * 1.6f, 1.3f); p.color(1f, 0.72f, 0.25f, 0.28f * f); p.soft(d.x[i], d.y[i], d.r[i] * 5f, d.r[i] * 5f, 2f) }
                Dust.MOTE -> if (front) { p.color(1f, 0.92f, 0.76f, 0.34f * min(1f, f * 5f) * min(1f, (1f - f) * 5f)); p.soft(d.x[i], d.y[i], d.r[i] * 1.6f, d.r[i] * 1.6f, 1.2f) }
            }
        }
    }

    // ------------------------------------------------------------------ BrainRot
    /** Sa toque est prête : on ne le montre pas tête nue (sauf si elle tarde vraiment). */
    private fun dressed() = stage.clock > 3.0 || MascotMeshes.get(MascotDraw.COSTUME + hero.costume.name) != null
    private fun brain(l: WordsLayout, at: Zone, dt: Float, zx: Float, zy: Float) {
        val fine = at.h * zy > 460f && Thrift.fine; if (!gl.ready(hero, fine)) return
        hero.update(dt); val big = 1f + stage.girth
        // la vue est plus grande que lui : place pour les sauts, les bras levés et la toque
        val vh = at.h * VIEW * big; val vw = vh * 1.10f; val feet = at.bottom; val x = at.cx - vw / 2; val y = feet - vh * (1f - FLOOR); val fov = 0.40f; val d = TALL / 2f / tan(fov / 2f); val mid = TALL / 2f - FLOOR * TALL
        MascotDraw.camera(vp, fov, vw / vh, 0f, mid + d * 0.09f, d, 0f, mid, 0f)
        glViewport((x * zx).toInt(), (h - (y + vh) * zy).toInt(), (vw * zx).toInt(), (vh * zy).toInt())
        gl.draw(hero, vp, 0f, mid + d * 0.09f, d, TALL / (vh * zy) * 1.25f, fine, 0xFFD2A0, 0.20f)
        glViewport(0, 0, w, h)
        val my = feet - vh * ((MOUTH + hero.air) / TALL); stage.mouthX = l.bx(at.cx); stage.mouthY = l.by(my)
    }

    // ------------------------------------------------------------------ envoyer le dessin
    private fun picture(p: Prog, t: Int, x0: Float, y0: Float, x1: Float, y1: Float, s0: Float, t0: Float, s1: Float, t1: Float, r: Float, g: Float, b: Float, glow: Float) {
        quad.clear(); for (f in floatArrayOf(x0, y0, s0, t0, x0, y1, s0, t1, x1, y0, s1, t0, x1, y1, s1, t1)) quad.put(f); glUseProgram(p.id); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, t); glUniform1i(p.u("uPic"), 0); glUniform3f(p.u("uTint"), r, g, b); glUniform1f(p.u("uGlow"), glow)
        glBindBuffer(GL_ARRAY_BUFFER, 0); quad.position(0); glVertexAttribPointer(0, 2, GL_FLOAT, false, 16, quad); quad.position(2); glVertexAttribPointer(1, 2, GL_FLOAT, false, 16, quad); glEnableVertexAttribArray(0); glEnableVertexAttribArray(1); glDrawArrays(GL_TRIANGLE_STRIP, 0, 4); glDisableVertexAttribArray(0); glDisableVertexAttribArray(1)
    }
    private fun view(l: WordsLayout, dx: Float) { val p = board!!; glUseProgram(p.id); val kx = 2f * l.k / l.w; val ky = 2f * l.k / l.h; glUniform4f(p.u("uView"), kx, ky, (l.tray.cx + dx) / l.w * 2f - 1f, 1f - l.tray.cy / l.h * 2f - WordsLayout.MID * ky) }
    private fun flush(l: WordsLayout, dx: Float) {
        val n = paint.n; if (n == 0) return; view(l, dx); val p = board!!
        if (buf.capacity() < n) buf = floats(paint.v.size); buf.clear(); buf.put(paint.v, 0, n); buf.position(0)
        glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D, tex[4]); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, tex[0]); glUniform1i(p.u("uPieces"), 0); glUniform1i(p.u("uGlyphs"), 1); glUniform1f(p.u("uTime"), stage.time % 512f); glUniform2f(p.u("uStep"), 3.2f / WordsArt.SHEET_W, 3.2f / WordsArt.SHEET_H)
        glBindBuffer(GL_ARRAY_BUFFER, vbo); glBufferData(GL_ARRAY_BUFFER, n * 4, buf, GL_STREAM_DRAW); val st = WordsPaint.SIZE * 4
        glVertexAttribPointer(0, 2, GL_FLOAT, false, st, 0); glVertexAttribPointer(1, 2, GL_FLOAT, false, st, 8); glVertexAttribPointer(2, 4, GL_FLOAT, false, st, 16); glVertexAttribPointer(3, 2, GL_FLOAT, false, st, 32); for (i in 0..3) glEnableVertexAttribArray(i)
        glDrawArrays(GL_TRIANGLES, 0, n / WordsPaint.SIZE); for (i in 0..3) glDisableVertexAttribArray(i); glBindBuffer(GL_ARRAY_BUFFER, 0)
    }
    private companion object {
        fun floats(n: Int): java.nio.FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        /** La scène vue autour de BrainRot : sa hauteur en unités de la mascotte (il en fait 2,2, 2,8 avec sa toque), la place sous ses pieds, sa bouche. */
        const val TALL = 3.90f; const val FLOOR = 0.045f; const val VIEW = 1.38f; const val MOUTH = 0.80f
    }
}
