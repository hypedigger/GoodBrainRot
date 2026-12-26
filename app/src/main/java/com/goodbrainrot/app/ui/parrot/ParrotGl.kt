package com.goodbrainrot.app.ui.parrot

import android.content.Context
import android.opengl.GLES20
import android.util.Log
import com.goodbrainrot.app.audio.FunPlayer
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotFinger
import com.goodbrainrot.app.ui.mascot.MascotGl
import com.goodbrainrot.app.ui.mascot.MascotMeshes
import com.goodbrainrot.app.ui.mascot.MascotVoice
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** Ce que l'écran demande à la scène ; la scène n'y touche pas. */
internal class ParrotStage {
    /** Sa bouche : la phrase répétée si elle en dit une, sinon tout ce que dit l'appli. */
    private class Lips : Mascot.Voice {
        private val o = FloatArray(2)
        override fun say(text: String) = false
        override fun read(m: Mascot.Mouth): Boolean {
            val on = FunPlayer.read(o); m.open = o[0]; m.wide = o[1]
            return on || (!FunPlayer.playing && MascotVoice.read(m))
        }
    }
    val mascot = Mascot().also { it.voice = Lips() }

    /** Force entendue par le micro, 0..1 ; négative : micro fermé. */
    @Volatile var ear: () -> Float = { -1f }
    /** La parole est à elle (elle parle, ou va parler) ; sinon, micro ouvert, elle est à l'enfant. */
    @Volatile var hers: () -> Boolean = { false }
    /** L'enfant est en train de parler. */
    @Volatile var hearing: () -> Boolean = { false }
    /** La part de la vue laissée libre par les boutons : gauche, haut, droite, bas (0..1). */
    @Volatile var free = floatArrayOf(0f, 0f, 1f, 1f)
    @Volatile var left0 = 0f; @Volatile var top0 = 0f

    companion object {
        /** Hauteur de scène visible dans la place libre, de proportions [aspect] ; largeur utile et hauteur utile y tiennent. */
        fun tall(aspect: Float) = max(TALL, WIDE / aspect)
        const val TALL = 3.62f; const val WIDE = 4.30f
        /** Où sont les pieds, en part de la place libre depuis le bas ; un peu plus haut quand il y a de la place. */
        fun floor(tall: Float) = 0.085f + 0.10f * ((tall - TALL) / tall).coerceIn(0f, 0.5f)
        const val BODY_X = 0.36f
    }
}

/** Le petit studio de BrainRot : le mur aux ondes sonores, le micro, les enceintes, et la mascotte en perroquet qui répète. */
internal class ParrotGlView(ctx: Context, private val stage: ParrotStage) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(2); setEGLConfigChooser(Smooth()); setPreserveEGLContextOnPause(true)
        setRenderer(Scene()); renderMode = RENDERMODE_CONTINUOUSLY
        keepScreenOn = true                      // (on y parle sans toucher l'écran)
    }

    private inner class Scene : Renderer {
        private val gl = MascotGl()
        private val vp = FloatArray(16); private val m = FloatArray(16); private val own = FloatArray(16)
        private var w = 1; private var h = 1; private var last = 0L; private var time = 0f
        private var ex = 0f; private var ey = 0f; private var ez = 1f; private var tall = 4f; private var seen: FloatArray? = null
        private var wall = 0; private var bars = 0; private val buf = IntArray(2)
        private val amp = FloatArray(BARS); private val wave = FloatArray(HISTORY); private var tick = 0f
        private var loud = 0f; private var micIn = 0f; private var boxIn = 0f; private var glow = 0f
        /** À qui le tour, de 0 à 1 : l'enfant (le micro est venu à lui), elle (la lumière est sur elle). */
        private var yours = 0f; private var hers = 0f; private var gone = 0f; private var level = 0f; private var ring = 0f
        private val phones = ParrotProps.phones(); private val mic = ParrotProps.mic()

        override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) {
            gl.create(); last = 0L; if (stage.mascot.disguise == null) stage.mascot.disguise = ParrotProps.suit(phones)
            try { wall = link(WALL_V, WALL_F); bars = link(BAR_V, BAR_F) } catch (e: Exception) { Log.w("Parrot", "shader", e); wall = 0; bars = 0 }
            GLES20.glGenBuffers(2, buf, 0)
            put(buf[0], floatArrayOf(-1f, -1f, 0f, 1f, -1f, 0f, -1f, 1f, 0f, 1f, 1f, 0f))
            val v = FloatArray(BARS * 18); var o = 0
            for (i in 0 until BARS) for (q in intArrayOf(0, 1, 2, 2, 1, 3)) { v[o++] = if (q and 1 == 0) -1f else 1f; v[o++] = if (q < 2) -1f else 1f; v[o++] = i.toFloat() }
            put(buf[1], v)
        }
        private fun put(id: Int, a: FloatArray) {
            val b = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()); b.asFloatBuffer().put(a)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, a.size * 4, b, GLES20.GL_STATIC_DRAW); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }
        override fun onSurfaceChanged(g: GL10?, width: Int, height: Int) { w = max(1, width); h = max(1, height); GLES20.glViewport(0, 0, w, h); seen = null }

        /** La caméra cadre la place libre ; le décor, lui, remplit toute la vue. */
        private fun aim() {
            val f = stage.free; if (f === seen) return
            seen = f
            val sx = (f[2] - f[0]).coerceAtLeast(0.1f); val sy = (f[3] - f[1]).coerceAtLeast(0.1f)
            val aspect = sx * w / (sy * h); tall = ParrotStage.tall(aspect)
            val fov = 0.40f; val d = tall / 2f / tan(fov / 2f); val mid = tall / 2f - ParrotStage.floor(tall) * tall
            ex = 0f; ey = mid + d * 0.10f; ez = d
            MascotDraw.camera(vp, fov, aspect, ex, ey, ez, 0f, mid, 0f)
            val cx = f[0] + f[2] - 1f; val cy = 1f - f[1] - f[3]
            for (c in 0..3) { val k = vp[c * 4 + 3]; vp[c * 4] = vp[c * 4] * sx + cx * k; vp[c * 4 + 1] = vp[c * 4 + 1] * sy + cy * k }
        }

        private fun place(x: Float, z: Float, turn: Float, k: Float) { MascotDraw.id(m); MascotDraw.translate(m, x, 0f, z); MascotDraw.rotY(m, turn); MascotDraw.scale(m, k) }

        override fun onDrawFrame(g: GL10?) {
            val now = FramePacer.glTime(); val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now; time += dt
            aim(); live(dt)
            GLES20.glDepthMask(true); GLES20.glClearColor(0.25f, 0.17f, 0.38f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            backdrop()
            if (!gl.ready(stage.mascot, true)) return
            // chaque objet arrive dès qu'il est sculpté, en grandissant
            for (n in ParrotProps.ALL) MascotMeshes.get(n)
            micIn += ((if (MascotMeshes.get(ParrotProps.MIC) != null) 1f else 0f) - micIn) * (1f - exp(-dt * 9f)); boxIn += ((if (MascotMeshes.get(ParrotProps.SPEAKER) != null) 1f else 0f) - boxIn) * (1f - exp(-dt * 9f))
            val px = tall / ((stage.free[3] - stage.free[1]) * h) * 1.25f; val body = ParrotStage.BODY_X
            // ---- les ombres des objets, avant tout le reste
            // le micro va et vient : devant l'enfant quand c'est à lui, à côté d'elle quand c'est à elle
            val s0 = gone * gone * (3f - 2f * gone); val mx = MIC_X + (YOU_X - MIC_X) * s0; val mz = MIC_Z + (YOU_Z - MIC_Z) * s0; val hop = 0.34f * sin(gone * PI)
            gl.shadow(mx + 0.06f, mz + 0.03f, 0.72f * micIn, 0.52f * micIn, 0.46f * micIn * (1f - hop), vp)
            for (s in SIDES) gl.shadow(s * BOX_X, BOX_Z + 0.02f, 0.72f * boxIn, 0.55f * boxIn, 0.42f * boxIn, vp)
            // ---- les enceintes vibrent avec la voix
            for (s in SIDES) { place(s * BOX_X, BOX_Z, -s * 0.30f, boxIn * (1f + 0.035f * loud * sin(time * 55f))); gl.prop(ParrotProps.SPEAKER, m, ParrotProps.SPEAKER_COLORS, vp, ex, ey, ez) }
            // ---- la mascotte
            System.arraycopy(vp, 0, own, 0, 16); MascotDraw.translate(own, body, 0f, 0f); gl.draw(stage.mascot, own, ex - body, ey, ez, px, h > 700)
            MascotDraw.id(m); MascotDraw.translate(m, mx, hop, mz); MascotDraw.rotY(m, 0.55f - 0.50f * s0 + 0.02f * sin(time * 0.9f)); MascotDraw.rotX(m, 0.13f * s0)
            MascotDraw.scale(m, micIn * (1f + 0.10f * s0 + (0.012f * sin(time * 3.2f) + 0.05f * level) * yours)); gl.prop(ParrotProps.MIC, m, mic, vp, ex, ey, ez)
        }

        /** Fait avancer tout ce qui bouge. */
        private fun live(dt: Float) {
            val c = stage.mascot; val ear = stage.ear(); val talks = FunPlayer.playing
            // ---- écouter, regarder
            c.listen(if (ear < 0f || talks) -1f else if (stage.hearing()) max(0.25f, ear) else ear * 0.35f)
            if (MascotFinger.recent()) {
                val f = stage.free; val k = (f[3] - f[1]) * height / tall; val fx = stage.left0 + ((f[0] + f[2]) / 2f) * width + ParrotStage.BODY_X * k
                val fy = stage.top0 + f[3] * height - (ParrotStage.floor(tall) * tall + 1.45f) * k
                c.look((MascotFinger.x - fx) / (2.2f * k), (fy - MascotFinger.y) / (2.2f * k))
            } else if (stage.hearing()) c.look(-0.35f, 0f)
            c.update(dt)
            // ---- à qui le tour : la lumière et le micro passent de l'un à l'autre
            val you = ear >= 0f && !stage.hers(); val ease = 1f - exp(-dt * 7f)
            yours += ((if (you) 1f else 0f) - yours) * ease; hers += ((if (stage.hers()) 1f else 0f) - hers) * ease
            gone = (gone + (if (you) dt else -dt) / 0.55f).coerceIn(0f, 1f)
            level += ((if (you) max(0f, ear) else 0f) - level) * (1f - exp(-dt * (if (ear > level) 22f else 7f))); ring = (ring + dt * (0.42f + 0.5f * level)) % 1f
            // ---- le son qu'on voit : la voix de l'enfant, puis la sienne
            val mouth = c.cur[Mascot.M_OPEN]
            val now = if (talks) mouth.coerceIn(0f, 1f) else max(0f, ear)
            loud += ((if (talks) now else 0f) - loud) * (1f - exp(-dt * 14f))
            tick += dt; while (tick > STEP) { tick -= STEP; System.arraycopy(wave, 0, wave, 1, HISTORY - 1); wave[0] = now }
            wave[0] = max(wave[0], now)
            for (i in 0 until BARS) {
                val away = abs(i - BARS / 2) * 1.15f; val a = away.toInt(); val b = away - a
                val x = (wave[min(a, HISTORY - 1)] * (1f - b) + wave[min(a + 1, HISTORY - 1)] * b) * (0.55f + 0.45f * abs(sin(i * 2.4f + 0.6f)))
                val idle = 0.05f + 0.035f * sin(time * 1.6f + i * 0.55f)
                amp[i] += (idle + x - amp[i]) * (1f - exp(-dt * 24f))
            }
            // ---- les lampes : vertes quand le micro écoute, roses quand elle répète, éteintes sans micro
            glow += ((if (talks) 1f else if (ear >= 0f) 0.45f + 0.55f * ear else 0f) - glow) * (1f - exp(-dt * 12f))
            lamp(phones, talks); lamp(mic, talks)
        }
        private fun lamp(p: FloatArray, talks: Boolean) {
            val g = glow.coerceIn(0f, 1f)
            val r = if (talks) 1f else 0.30f; val v = if (talks) 0.40f else 1f; val b = if (talks) 0.66f else 0.70f
            p[8] = 0.22f + (r - 0.22f) * g; p[9] = 0.20f + (v - 0.20f) * g; p[10] = 0.28f + (b - 0.28f) * g; p[11] = if (g > 0.12f) -1f else 0.8f
        }

        private fun backdrop() {
            GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(false); GLES20.glDisable(GLES20.GL_BLEND)
            if (wall != 0) {
                GLES20.glUseProgram(wall); bind(buf[0])
                // la ligne d'horizon et le pied de la mascotte, projetés
                val hy = project(0f, 0f, -3.4f); val fy = project(ParrotStage.BODY_X, 0f, 0f); val fx = px0
                GLES20.glUniform4f(u(wall, "uAt"), fx, fy, hy, (project(0f, 1f, 0f) - project(0f, 0f, 0f)))
                GLES20.glUniform4f(u(wall, "uLook"), w.toFloat() / h, time, loud, ring)
                val k = project(0f, 1f, 0f) - project(0f, 0f, 0f); val s0 = gone * gone * (3f - 2f * gone)
                val my = project(MIC_X + (YOU_X - MIC_X) * s0, 1.55f + 0.34f * sin(gone * PI), MIC_Z + (YOU_Z - MIC_Z) * s0)
                GLES20.glUniform4f(u(wall, "uTurn"), yours, hers, level, 0f); GLES20.glUniform2f(u(wall, "uMic"), (px0 - fx) * w / h / k, (my - fy) / k)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            }
            GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            if (bars != 0) {
                GLES20.glUseProgram(bars); bind(buf[1])
                GLES20.glUniformMatrix4fv(u(bars, "uVP"), 1, false, vp, 0); GLES20.glUniform1fv(u(bars, "uAmp"), BARS, amp, 0)
                for (flip in 1 downTo 0) { GLES20.glUniform1f(u(bars, "uFlip"), flip.toFloat()); GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, BARS * 6) }
            }
            GLES20.glDisableVertexAttribArray(0); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true)
        }
        private var px0 = 0f
        /** Hauteur (-1..1) d'un point à l'écran ; sa gauche-droite dans [px0]. */
        private fun project(x: Float, y: Float, z: Float): Float { val q = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]; px0 = (vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / q; return (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / q }
        private fun bind(id: Int) { GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id); GLES20.glEnableVertexAttribArray(0); GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 12, 0) }
        private val places = HashMap<String, Int>()
        private fun u(p: Int, n: String): Int { val k = if (p == wall) n else "b$n"; return places[k] ?: GLES20.glGetUniformLocation(p, n).also { places[k] = it } }

        private fun link(vs: String, fs: String): Int {
            places.clear()
            val p = GLES20.glCreateProgram(); val st = IntArray(1)
            for ((t, src) in listOf(GLES20.GL_VERTEX_SHADER to vs, GLES20.GL_FRAGMENT_SHADER to fs)) {
                val s = GLES20.glCreateShader(t); GLES20.glShaderSource(s, src.trim()); GLES20.glCompileShader(s); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, st, 0)
                if (st[0] == 0) throw IllegalStateException(GLES20.glGetShaderInfoLog(s)); GLES20.glAttachShader(p, s)
            }
            GLES20.glBindAttribLocation(p, 0, "aP"); GLES20.glLinkProgram(p); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, st, 0)
            if (st[0] == 0) throw IllegalStateException(GLES20.glGetProgramInfoLog(p))
            return p
        }
    }

    /** Bords lissés si l'appareil le permet. */
    internal class Smooth : EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, d: EGLDisplay): EGLConfig {
            val n = IntArray(1); val out = arrayOfNulls<EGLConfig>(1)
            for (samples in intArrayOf(4, 2, 0)) for (depth in intArrayOf(24, 16)) {
                val a = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, depth, EGL10.EGL_RENDERABLE_TYPE, 4,
                    EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL10.EGL_SAMPLES, samples, EGL10.EGL_NONE)
                if (egl.eglChooseConfig(d, a, out, 1, n) && n[0] > 0) out[0]?.let { return it }
            }
            throw IllegalArgumentException("no EGL config")
        }
    }

    private companion object {
        const val BARS = 31; const val HISTORY = 22; const val STEP = 0.045f
        const val MIC_X = -1.34f; const val MIC_Z = 0.62f; /** Où le micro s'avance pour l'enfant : tout devant. */
        const val YOU_X = -1.04f; const val YOU_Z = 1.45f; const val PI = 3.14159265f
        const val BOX_X = 1.68f; const val BOX_Z = -1.25f
        val SIDES = floatArrayOf(-1f, 1f)

        const val WALL_V = """
attribute vec3 aP; varying vec2 vQ;
void main() { vQ = aP.xy; gl_Position = vec4(aP.xy, 0.0, 1.0); }
"""
        /** Le mur du studio, flou et chaud, et le sol laqué. */
        const val WALL_F = """
precision highp float;
varying vec2 vQ;
uniform vec4 uAt;      // pieds x, y ; horizon ; une unite de scene
uniform vec4 uLook;    // largeur / hauteur, temps, voix, cercles
uniform vec4 uTurn;    // a l'enfant, a elle, force de sa voix
uniform vec2 uMic;     // la tete du micro
// un cone de lumiere qui tombe sur x
float beam(vec2 p, float x) { float w = 0.55 + 0.16 * max(5.5 - p.y, 0.0) * 0.6; return (1.0 - smoothstep(w * 0.35, w, abs(p.x - x))) * smoothstep(-1.2, 0.4, p.y); }
float spot(vec2 p, vec2 c, float r, float soft) { return 1.0 - smoothstep(r - soft, r + soft, length(p - c)); }
void main() {
  vec2 p = vec2((vQ.x - uAt.x) * uLook.x, vQ.y - uAt.y) / uAt.w;      // en unites de scene, les pieds a l'origine
  float hz = (uAt.z - uAt.y) / uAt.w;
  float up = p.y - hz;
  vec3 wall = mix(vec3(0.47, 0.27, 0.56), vec3(0.17, 0.12, 0.33), smoothstep(0.0, 5.2, up));
  wall += vec3(0.42, 0.17, 0.30) * exp(-dot(p - vec2(0.0, 1.5), p - vec2(0.0, 1.5)) * 0.17) * (0.85 + 0.25 * uLook.z);
  wall += vec3(0.05, 0.09, 0.26) * exp(-pow(length(p - vec2(-3.0, 3.2)), 2.0) * 0.20) + vec3(0.24, 0.08, 0.16) * exp(-pow(length(p - vec2(3.0, 2.9)), 2.0) * 0.24);
  // des lampes au loin, hors du point : elles flottent a peine
  float t = uLook.y * 0.25;
  wall += vec3(0.95, 0.62, 0.72) * 0.17 * spot(p, vec2(-1.75 + 0.05 * sin(t), 3.75), 0.34, 0.05);
  wall += vec3(0.62, 0.60, 1.00) * 0.16 * spot(p, vec2(1.55 + 0.05 * sin(t * 1.3), 4.25), 0.46, 0.06);
  wall += vec3(1.00, 0.82, 0.55) * 0.18 * spot(p, vec2(2.65, 3.05 + 0.05 * sin(t * 0.8)), 0.22, 0.04);
  wall += vec3(0.55, 0.85, 1.00) * 0.13 * spot(p, vec2(-3.05, 2.45 + 0.04 * sin(t * 1.1)), 0.27, 0.05);
  wall += vec3(1.00, 0.60, 0.80) * 0.11 * spot(p, vec2(0.15, 5.05), 0.30, 0.05);
  wall += vec3(1.00, 0.75, 0.55) * 0.12 * spot(p, vec2(-0.75, 6.2), 0.42, 0.06);
  float down = max(-up, 0.0);                                         // (sinon les exponentielles explosent au-dessus de l'horizon)
  vec3 floor_ = mix(vec3(0.80, 0.47, 0.63), vec3(0.58, 0.31, 0.55), smoothstep(0.0, 2.6, down));
  floor_ = mix(floor_, vec3(0.42, 0.24, 0.50), smoothstep(2.4, 6.0, down));
  vec2 q = p * vec2(0.42, 1.25); floor_ += vec3(0.20, 0.13, 0.12) * exp(-dot(q, q));
  floor_ += vec3(0.16, 0.09, 0.10) * exp(-down * 5.0);
  vec3 c = mix(floor_, wall, smoothstep(-0.05, 0.05, up));
  // a qui le tour : la piece s'assombrit, la lumiere tombe sur le micro (vert) ou sur elle (rose)
  c *= 1.0 - 0.46 * uTurn.x - 0.20 * uTurn.y;
  c += vec3(1.00, 0.62, 0.78) * 0.34 * uTurn.y * beam(p, 0.0) * (0.8 + 0.4 * uLook.z);
  c += vec3(0.30, 1.00, 0.62) * 0.20 * uTurn.x * beam(p, uMic.x);
  float r = length(p - uMic); float grow = 1.1 + 1.9 * uTurn.z;
  c += vec3(0.22, 1.00, 0.56) * uTurn.x * (0.42 + 0.5 * uTurn.z) * exp(-r * r * 0.85);
  for (int i = 0; i < 3; i++) {
    float q = fract(uLook.w + float(i) / 3.0); float a = abs(r - 0.50 - q * grow);
    c += vec3(0.45, 1.00, 0.70) * uTurn.x * (1.0 - smoothstep(0.02, 0.075, a)) * (1.0 - q) * (0.30 + 0.70 * uTurn.z);
  }
  c *= 1.0 - 0.10 * dot(vQ, vQ);
  float grain = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
  gl_FragColor = vec4(c + grain * 0.010, 1.0);
}
"""
        const val BAR_V = """
precision highp float;
attribute vec3 aP; uniform mat4 uVP; uniform float uAmp[31]; uniform float uFlip;
varying vec2 vQ; varying float vH; varying float vI; varying float vA;
void main() {
  float a = uAmp[int(aP.z + 0.5)]; float h = 0.10 + a * 0.98; float m = 0.20;
  vQ = vec2(aP.x * (0.088 + m), aP.y * (h + m)); vH = h; vI = aP.z; vA = a;
  float y = 1.48 + vQ.y; if (uFlip > 0.5) y = -y * 0.80;
  gl_Position = uVP * vec4((aP.z - 15.0) * 0.305 + vQ.x, y, -2.3, 1.0);
}
"""
        /** Une barre : une gélule de verre coloré, éclairée de l'intérieur ; son reflet dans le sol. */
        const val BAR_F = """
precision highp float;
varying vec2 vQ; varying float vH; varying float vI; varying float vA; uniform float uFlip;
vec3 rainbow(float t) {
  vec3 a = vec3(0.25, 0.80, 1.00); vec3 b = vec3(0.35, 0.95, 0.62); vec3 c = vec3(1.00, 0.84, 0.30); vec3 d = vec3(1.00, 0.45, 0.42); vec3 e = vec3(0.98, 0.42, 0.85); vec3 f = vec3(0.60, 0.45, 1.00);
  t *= 5.0;
  if (t < 1.0) return mix(a, b, t); if (t < 2.0) return mix(b, c, t - 1.0); if (t < 3.0) return mix(c, d, t - 2.0); if (t < 4.0) return mix(d, e, t - 3.0); return mix(e, f, t - 4.0);
}
void main() {
  float r = 0.088; vec2 q = vec2(vQ.x, max(abs(vQ.y) - (vH - r), 0.0)); float d = length(q) - r;
  vec3 col = rainbow(vI / 30.0);
  float in_ = 1.0 - smoothstep(-0.010, 0.010, d);
  float across = vQ.x / r;
  vec3 c = col * (0.72 + 0.40 * (1.0 - across * across)); c += vec3(0.55) * exp(-pow((across + 0.42) * 3.6, 2.0)) * smoothstep(0.0, 0.10, vH - abs(vQ.y) - 0.03); c = mix(c, c * 0.72, smoothstep(0.35, 1.0, across));
  float halo = exp(-max(d, 0.0) * 15.0) * (0.16 + 0.50 * clamp(vA, 0.0, 1.0)) * (1.0 - smoothstep(0.12, 0.19, d));
  float a = in_ * 0.92; vec3 o = c * a + col * halo * (1.0 - in_);
  float k = uFlip > 0.5 ? 0.20 : 1.0;
  gl_FragColor = vec4(o * k, a * k);
}
"""
    }
}

