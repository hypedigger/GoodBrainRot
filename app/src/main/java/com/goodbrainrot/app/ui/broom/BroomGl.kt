package com.goodbrainrot.app.ui.broom

import android.opengl.GLES30
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « Balai volant » — le moteur d'image, sans rien d'Android que les appels OpenGL ES 3.0 (il tourne aussi sur un banc, sur PC).
//
// Une image : 1) la carte d'ombre, autour du balai ; 2) la scène anticrénelée : un seul tracé par sorte d'objet quel que soit le
// nombre d'exemplaires, la cape, le fond, puis les rais de lumière et les lueurs ; 3) flou de profondeur, halo, étalonnage.
// La scène ([Shot]) est remplie par le metteur en scène ([BroomStage]). Aucune allocation par image.
// ===========================================================================

/** La lumière et l'air d'un lieu. Tout se fond d'un lieu au suivant ([mix]). Couleurs en lumière linéaire. */
internal class Mood(vararg v: Float) {
    val a = FloatArray(N).also { v.copyInto(it) }
    fun mix(o: Mood, t: Float, out: Mood): Mood { for (i in 0 until N) out.a[i] = a[i] + (o.a[i] - a[i]) * t; return out }
    companion object {
        /** Direction et couleur de la lumière à ombres, ambiance du ciel et du sol, air bas et haut, début, densité, brume au sol et sa hauteur, lune (direction, force, couleur), liseré, fenêtres (part, écart, hauteur), étoiles, taille de la lune, lumière du héros. */
        const val KEY = 0; const val KEYC = 3; const val SKY = 6; const val GND = 9; const val FOGA = 12; const val FOGB = 15; const val FOGP = 18; const val MOON = 22; const val MOONC = 26; const val RIM = 29; const val WIN = 32; const val STARS = 35; const val HERO = 37; const val N = 40
    }
}

/** Ce qu'il faut dessiner, et d'où on le regarde. */
internal class Shot {
    val eye = floatArrayOf(-4f, 5f, 11f); val look = floatArrayOf(3f, 4.6f, 0f); var fov = 40f; var roll = 0f; var time = 0f
    var focus = 11f; var free = 3f; var far = 0.05f; var near = 0.16f; var fade = 0f; var fadeRgb = 0x0B1026
    val mood = Mood(); val shAt = floatArrayOf(0f, 4.5f, 0f); var shR = 11f
    /** Lanterne du balai (place, portée) et sa couleur ; chapeau plié ; crins au vent ; éclat posé sur le héros. */
    val glowAt = floatArrayOf(0f, 0f, 0f, 1f); val glowC = FloatArray(3); val hat = FloatArray(4); val tail = FloatArray(4); val pose = FloatArray(4); val flash = FloatArray(4); var ghost = 1f

    /** Exemplaires : place et taille, rotation, teinte, étirement, décalage, lueur. */
    val inst = FloatArray(MAX * INST); val kind = IntArray(MAX); var ni = 0
    fun put(k: Kind, x: Float, y: Float, z: Float, s: Float, qx: Float, qy: Float, qz: Float, qw: Float, tint: Int = 0xFFFFFF, stretch: Float = 1f, phase: Float = 0f, glow: Float = 0f, fade: Float = 1f) {
        if (ni >= MAX || s <= 0f || fade <= 0f) return; val o = ni * INST; kind[ni++] = k.index; inst[o] = x; inst[o + 1] = y; inst[o + 2] = z; inst[o + 3] = s; inst[o + 4] = qx; inst[o + 5] = qy; inst[o + 6] = qz; inst[o + 7] = qw
        inst[o + 8] = Float.fromBits(((tint shr 16) and 255) or (tint and 0xFF00) or ((tint and 255) shl 16) or ((fade.coerceIn(0f, 1f) * 126f).toInt() shl 24)); inst[o + 9] = stretch; inst[o + 10] = phase; inst[o + 11] = glow
    }
    fun put(k: Kind, x: Float, y: Float, z: Float, s: Float = 1f, yaw: Float = 0f, tint: Int = 0xFFFFFF, stretch: Float = 1f, phase: Float = 0f, glow: Float = 0f) = put(k, x, y, z, s, 0f, sn(yaw / 2f), 0f, cs(yaw / 2f), tint, stretch, phase, glow)

    /** Lumières : place, portée, couleur. */
    val lamp = FloatArray(LAMPS * 7); var nl = 0
    fun light(x: Float, y: Float, z: Float, r: Float, cr: Float, cg: Float, cb: Float) { if (nl >= LAMPS) return; val o = nl++ * 7; lamp[o] = x; lamp[o + 1] = y; lamp[o + 2] = z; lamp[o + 3] = r; lamp[o + 4] = cr; lamp[o + 5] = cg; lamp[o + 6] = cb }

    /** Rais : départ et demi-largeur, arrivée et demi-largeur, couleur et force. */
    val beam = FloatArray(BEAMS * 12); var nb = 0
    fun beam(x0: Float, y0: Float, z0: Float, w0: Float, x1: Float, y1: Float, z1: Float, w1: Float, rgb: Int, a: Float) { if (nb >= BEAMS || a <= 0.004f) return; val o = nb++ * 12; beam[o] = x0; beam[o + 1] = y0; beam[o + 2] = z0; beam[o + 3] = w0; beam[o + 4] = x1; beam[o + 5] = y1; beam[o + 6] = z1; beam[o + 7] = w1; for (k in 0..2) beam[o + 8 + k] = ((rgb shr (16 - 8 * k)) and 255) / 255f; beam[o + 11] = a }

    /** Vignettes : place, taille, couleur, force, sorte, angle, largeur, hasard. */
    val fx = FloatArray(FX * 12); var nf = 0
    fun spark(kind: Int, x: Float, y: Float, z: Float, s: Float, rgb: Int, a: Float, angle: Float = 0f, wide: Float = 1f, seed: Float = 0f) { if (nf >= FX || a <= 0.003f) return; val o = nf++ * 12; fx[o] = x; fx[o + 1] = y; fx[o + 2] = z; fx[o + 3] = s; for (k in 0..2) fx[o + 4 + k] = ((rgb shr (16 - 8 * k)) and 255) / 255f; fx[o + 7] = a; fx[o + 8] = kind.toFloat(); fx[o + 9] = angle; fx[o + 10] = wide; fx[o + 11] = seed }

    /** La cape, déjà maillée : position, normale, trame. */
    var cape: Cape? = null
    /** Le décor recule : à partir de quelle profondeur, combien, et son flou. */
    var backZ = -2.0f; var back = 1f; var backBlur = 0.32f
    fun clear() { ni = 0; nl = 0; nb = 0; nf = 0 }

    companion object { const val INST = 12; const val MAX = 2600; const val LAMPS = 160; const val BEAMS = 40; const val FX = 900
        const val HALO = 0; const val FLAME = 1; const val SPARK = 2; const val DOT = 3; const val SMOKE = 4; const val RING = 5; const val BUBBLE = 6; const val SIGN = 7 }
}

/** Une sorte d'objet. [bend] : façon de bouger (voir les shaders) ; [cast] : il porte une ombre ; [hero] : il fait partie du héros ; [thin] : des feuilles sans épaisseur, vues des deux côtés. */
internal class Kind(val id: String, val bend: Int = 0, val cast: Boolean = true, val hero: Boolean = false, val farAt: Float = 16f, private val farQ: Float = 0.55f, val thin: Boolean = false, private val make: Loom.() -> Unit) {
    var index = -1; @Volatile var near: BMesh? = null; @Volatile var far: BMesh? = null
    fun build() { if (near != null) return; near = Loom().apply(make).build(); far = if (farAt > 900f) near else Loom(farQ).apply(make).build() }
}

internal class BroomEngine(private val say: (String) -> Unit = {}) {
    private class Prog(val id: Int) {
        private val loc = HashMap<String, Int>()
        operator fun get(n: String): Int = loc.getOrPut(n) { GLES30.glGetUniformLocation(id, n) }
        fun use() = GLES30.glUseProgram(id)
        fun f1(n: String, a: Float) = GLES30.glUniform1f(this[n], a)
        fun f2(n: String, a: Float, b: Float) = GLES30.glUniform2f(this[n], a, b)
        fun f3(n: String, a: Float, b: Float, c: Float) = GLES30.glUniform3f(this[n], a, b, c)
        fun f3(n: String, a: FloatArray, o: Int) = GLES30.glUniform3f(this[n], a[o], a[o + 1], a[o + 2])
        fun f4(n: String, a: Float, b: Float, c: Float, d: Float) = GLES30.glUniform4f(this[n], a, b, c, d)
        fun f4(n: String, a: FloatArray, o: Int = 0) = GLES30.glUniform4f(this[n], a[o], a[o + 1], a[o + 2], a[o + 3])
        fun m4(n: String, a: FloatArray) = GLES30.glUniformMatrix4fv(this[n], 1, false, a, 0)
        fun i1(n: String, a: Int) = GLES30.glUniform1i(this[n], a)
    }
    private class Gpu(val vao: Int, val vbo: Int, val ibo: Int, val count: Int)

    var tier = 2; private set
    private var viewW = 1; private var viewH = 1; private var fbW = 1; private var fbH = 1; private var ready = false; private val todo = ArrayDeque<() -> Unit>()
    private lateinit var pSolid: Prog; private lateinit var pCape: Prog; private lateinit var pShadow: Prog; private lateinit var pCapeSh: Prog; private lateinit var pBeam: Prog; private lateinit var pFx: Prog; private lateinit var pSky: Prog; private lateinit var pDown: Prog; private lateinit var pBokeh: Prog; private lateinit var pGlow: Prog; private lateinit var pFinal: Prog
    private val gpu = HashMap<BMesh, Gpu>(); private var tex = 0; private var texLamp = 0; private var texSign = 0; private var quadVao = 0; private var instVbo = 0; private var fxVbo = 0; private var fxVao = 0; private var beamVbo = 0; private var beamVao = 0; private var capeVao = 0; private var capeVbo = 0; private var capeIbo = 0; private var capeN = 0
    private var fboMs = 0; private var rbC = 0; private var rbD = 0; private var fboScene = 0; private var texScene = 0; private var rbD1 = 0; private val fboS = IntArray(4); private val texS = IntArray(4); private var fboSh = 0; private var texSh = 0; private var shSize = 1024
    private val vp = FloatArray(16); private val pr = FloatArray(16); private val vi = FloatArray(16); private val sh = FloatArray(16); private val shV = FloatArray(16); private val shP = FloatArray(16); private val v4 = FloatArray(8); private val fwd = FloatArray(3); private val planes = FloatArray(24)
    private fun floats(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val instBuf = floats(Shot.MAX * Shot.INST * 2); private val fxBuf = floats(Shot.FX * 12); private val beamBuf = floats(Shot.BEAMS * 12); private val lampBuf = floats(BroomShaders.CELLS * BroomShaders.PER * 8); private val lampA = FloatArray(BroomShaders.CELLS * BroomShaders.PER * 8); private val lampW = FloatArray(BroomShaders.CELLS * BroomShaders.PER)
    private val sorted = FloatArray(Shot.MAX * Shot.INST * 2); private var cnt = IntArray(0); private var start = IntArray(0); private var fill = IntArray(0); private val slot = IntArray(Shot.MAX); private val sslot = IntArray(Shot.MAX)
    val loaded get() = ready
    /** Triangles de la dernière image, pour les mesures. */
    var tris = 0; private set

    // ------------------------------------------------------------------ création
    fun create(t: Int) {
        tier = t; ready = false; full = false; bornNs = System.nanoTime(); gpu.clear(); todo.clear(); fboScene = 0; fboMs = 0; fboSh = 0; tex = 0; capeVao = 0; val n = Props.ALL.size; cnt = IntArray(n * 4); start = IntArray(n * 4); fill = IntArray(n * 4)
        val q = floats(8).also { it.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0) }; val quad = buffer(GLES30.GL_ARRAY_BUFFER, q, 32); fxVbo = buffer(GLES30.GL_ARRAY_BUFFER, null, Shot.FX * 48); beamVbo = buffer(GLES30.GL_ARRAY_BUFFER, null, Shot.BEAMS * 48); instVbo = buffer(GLES30.GL_ARRAY_BUFFER, null, 64)
        fun quads(vbo: Int): Int { val a = vao(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); if (vbo != 0) { GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo); for (i in 0..2) { GLES30.glEnableVertexAttribArray(i + 1); GLES30.glVertexAttribPointer(i + 1, 4, GLES30.GL_FLOAT, false, 48, i * 16); GLES30.glVertexAttribDivisor(i + 1, 1) } }; GLES30.glBindVertexArray(0); return a }
        quadVao = quads(0); fxVao = quads(fxVbo); beamVao = quads(beamVbo)
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); texLamp = id[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texLamp); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA32F, BroomShaders.CELLS, BroomShaders.PER * 2, 0, GLES30.GL_RGBA, GLES30.GL_FLOAT, null); params(GLES30.GL_NEAREST); texSign = texture(4, 4)
        val s = BroomShaders; todo += { pSky = link(s.QUAD_VS, s.skyFs()) }; todo += { pShadow = link(s.shadowVs(), s.shadowFs()) }; todo += { pCapeSh = link(s.capeShadowVs(), s.shadowFs()) }; todo += { pBeam = link(s.beamVs(), s.beamFs()) }; todo += { pFx = link(s.fxVs(), s.fxFs()) }; todo += { pDown = link(s.QUAD_VS, s.downFs()) }; todo += { pBokeh = link(s.QUAD_VS, s.bokehFs()) }; todo += { pGlow = link(s.QUAD_VS, s.glowFs()) }; todo += lit(tier)
    }
    private fun params(f: Int) { for ((a, b) in arrayOf(GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_MAG_FILTER to f, GLES30.GL_TEXTURE_MIN_FILTER to f)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, a, b) }
    private fun lit(t: Int): List<() -> Unit> { val k = intArrayOf(2, 3, 4, 4)[t]; return listOf({ pSolid = link(BroomShaders.solidVs(), BroomShaders.solidFs(t >= 1, t >= 1, k, false)) }, { pCape = link(BroomShaders.capeVs(), BroomShaders.solidFs(t >= 1, true, k, true)) }, { pFinal = link(BroomShaders.QUAD_VS, BroomShaders.finalFs(MSAA[t] == 0, t >= 1)) }) }
    /** Un petit pas de chargement ; vrai tant qu'il en reste. */
    fun load(budget: Long = 9_000_000L): Boolean {
        if (ready) return false; val t0 = System.nanoTime()
        while (todo.isNotEmpty()) { todo.removeFirst()(); if (System.nanoTime() - t0 > budget) return true }
        if (tex == 0) { val l = BroomTextures.layers ?: return true; tex = textures(l); return true }
        while (System.nanoTime() - t0 < budget) { val m = waiting() ?: break; up(m) }
        if (!Props.begun || waiting() != null) return true
        ready = true; say("engine ready in ${(System.nanoTime() - bornNs) / 1_000_000} ms, tier $tier, ${GLES30.glGetString(GLES30.GL_RENDERER)}"); return false
    }
    /** La suite des lieux arrive pendant le vol, un modèle par image ; vrai tant qu'il en manque. */
    fun trickle(): Boolean { if (full) return false; val m = waiting(); if (m != null) up(m) else if (Props.warm) { full = true; say("all models after ${(System.nanoTime() - bornNs) / 1_000_000} ms") }; return !full }
    private var full = false; private var bornNs = 0L
    /** Un modèle calculé qui n'est pas encore sur la carte graphique. */
    private fun waiting(): BMesh? { for (k in Props.ALL) { val a = k.near ?: continue; if (a !in gpu) return a; val b = k.far ?: continue; if (b !in gpu) return b }; return null }
    fun quality(t: Int) { if (t == tier) return; val old = listOf(pSolid, pCape, pFinal); tier = t; for (f in lit(t)) f(); for (p in old) GLES30.glDeleteProgram(p.id); targets() }
    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s); val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("shader: ${GLES30.glGetShaderInfoLog(s)}\n" + src.lines().mapIndexed { i, l -> "${i + 1}: ${l.take(110)}" }.joinToString("\n").take(3400)); return s
    }
    private fun link(vs: String, fs: String): Prog { val p = GLES30.glCreateProgram(); val a = compile(GLES30.GL_VERTEX_SHADER, vs); val b = compile(GLES30.GL_FRAGMENT_SHADER, fs); GLES30.glAttachShader(p, a); GLES30.glAttachShader(p, b); GLES30.glLinkProgram(p); val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("link: " + GLES30.glGetProgramInfoLog(p)); GLES30.glDeleteShader(a); GLES30.glDeleteShader(b); return Prog(p) }
    private fun buffer(t: Int, d: java.nio.Buffer?, bytes: Int): Int { val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); GLES30.glBindBuffer(t, id[0]); GLES30.glBufferData(t, bytes, d, if (d == null) GLES30.GL_DYNAMIC_DRAW else GLES30.GL_STATIC_DRAW); return id[0] }
    private fun vao(): Int { val id = IntArray(1); GLES30.glGenVertexArrays(1, id, 0); GLES30.glBindVertexArray(id[0]); return id[0] }
    private fun up(m: BMesh): Gpu = gpu.getOrPut(m) {
        m.v.position(0); m.ix.position(0); val a = vao(); val v = buffer(GLES30.GL_ARRAY_BUFFER, m.v, m.nv * BMesh.STRIDE); val i = buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.ix, m.ni * 4)
        for (k in 0..8) GLES30.glEnableVertexAttribArray(k); for (k in 5..8) GLES30.glVertexAttribDivisor(k, 1); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, 32, 12); GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, 32, 16); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, true, 32, 24); GLES30.glVertexAttribPointer(4, 4, GLES30.GL_UNSIGNED_BYTE, true, 32, 28)
        GLES30.glBindVertexArray(0); Gpu(a, v, i, m.ni)
    }
    private fun textures(l: Array<ByteBuffer>): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, id[0]); GLES30.glTexStorage3D(GLES30.GL_TEXTURE_2D_ARRAY, 10, GLES30.GL_RGBA8, BroomTextures.T, BroomTextures.T, l.size)
        for (k in l.indices) { l[k].position(0); GLES30.glTexSubImage3D(GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, k, BroomTextures.T, BroomTextures.T, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, l[k]) }
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        val ext = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: ""; if (tier >= 1 && ext.contains("texture_filter_anisotropic")) GLES30.glTexParameterf(GLES30.GL_TEXTURE_2D_ARRAY, 0x84FE, 4f); return id[0]
    }
    private fun texture(w: Int, h: Int): Int { val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0]); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null); params(GLES30.GL_LINEAR); return id[0] }
    private fun target(t: Int): Int { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, id[0]); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, t, 0); return id[0] }
    private fun rbo(fmt: Int, w: Int, h: Int, samples: Int): Int { val id = IntArray(1); GLES30.glGenRenderbuffers(1, id, 0); GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, id[0]); if (samples > 0) GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, fmt, w, h) else GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, fmt, w, h); return id[0] }
    private fun check(w: String) { val s = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER); if (s != GLES30.GL_FRAMEBUFFER_COMPLETE) throw RuntimeException("$w: 0x${Integer.toHexString(s)}") }

    /** Les signes des arches : trois cases côte à côte, le trait dans le rouge, son halo dans le vert (RVBA, première ligne en haut). */
    fun signs(d: ByteBuffer, w: Int, h: Int) { d.position(0); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texSign); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, d) }
    fun resize(w: Int, h: Int) { viewW = max(1, w); viewH = max(1, h); targets() }
    private fun targets() {
        if (fboScene != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fboScene), 0); GLES30.glDeleteTextures(1, intArrayOf(texScene), 0); GLES30.glDeleteRenderbuffers(1, intArrayOf(rbD1), 0); GLES30.glDeleteFramebuffers(4, fboS, 0); GLES30.glDeleteTextures(4, texS, 0); GLES30.glDeleteFramebuffers(1, intArrayOf(fboSh), 0); GLES30.glDeleteTextures(1, intArrayOf(texSh), 0); if (fboMs != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fboMs), 0); GLES30.glDeleteRenderbuffers(2, intArrayOf(rbC, rbD), 0); fboMs = 0 } }
        val k = min(SCALE[tier], sqrt(MOST[tier] / (viewW.toFloat() * viewH))); fbW = max(32, (viewW * k).toInt()); fbH = max(32, (viewH * k).toInt())
        texScene = texture(fbW, fbH); fboScene = target(texScene); rbD1 = rbo(GLES30.GL_DEPTH_COMPONENT24, fbW, fbH, 0); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbD1); check("scene")
        if (MSAA[tier] > 0) { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); fboMs = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboMs); rbC = rbo(GLES30.GL_RGBA8, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, rbC); rbD = rbo(GLES30.GL_DEPTH_COMPONENT24, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbD); check("msaa") }
        for (i in 0..3) { val d = if (i < 2) 2 else 8; texS[i] = texture(max(8, fbW / d), max(8, fbH / d)); fboS[i] = target(texS[i]) }
        shSize = SHADOW[tier]; val id = IntArray(1); GLES30.glGenTextures(1, id, 0); texSh = id[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texSh); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, shSize, shSize, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null); params(GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
        GLES30.glGenFramebuffers(1, id, 0); fboSh = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboSh); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, texSh, 0); GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); check("shadow"); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    // ------------------------------------------------------------------ une image
    fun lens(f: Shot, asp: Float, out: FloatArray = vp) {
        val e = f.eye; val l = f.look; Matrix.setLookAtM(vi, 0, e[0], e[1], e[2], l[0], l[1], l[2], sn(f.roll), cs(f.roll), 0f); Matrix.perspectiveM(pr, 0, f.fov, asp, NEAR, 130f); Matrix.multiplyMM(out, 0, pr, 0, vi, 0)
        for (i in 0..2) for (j in 0..3) { planes[i * 8 + j] = out[j * 4 + 3] + out[j * 4 + i]; planes[i * 8 + 4 + j] = out[j * 4 + 3] - out[j * 4 + i] }
        for (i in 0..5) { val n = 1f / sqrt(planes[i * 4] * planes[i * 4] + planes[i * 4 + 1] * planes[i * 4 + 1] + planes[i * 4 + 2] * planes[i * 4 + 2]); for (j in 0..3) planes[i * 4 + j] *= n }
        val dx = l[0] - e[0]; val dy = l[1] - e[1]; val dz = l[2] - e[2]; val n = sqrt(dx * dx + dy * dy + dz * dz); fwd[0] = dx / n; fwd[1] = dy / n; fwd[2] = dz / n
    }
    private fun seen(x: Float, y: Float, z: Float, r: Float): Boolean { for (i in 0..5) if (planes[i * 4] * x + planes[i * 4 + 1] * y + planes[i * 4 + 2] * z + planes[i * 4 + 3] < -r) return false; return true }

    fun draw(f: Shot) {
        tris = 0; lens(f, viewW / viewH.toFloat()); sun(f); gather(f); lamps(f); f.cape?.let { cape(it) }
        shadows(f); scene(f, if (fboMs != 0) fboMs else fboScene, fbW, fbH)
        if (fboMs != 0) { GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboMs); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fboScene); GLES30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST); GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT), 0) }
        post(f)
    }

    /** Range les exemplaires : quatre paquets par sorte — vus de près, vus de loin, puis ceux qui portent une ombre. */
    private fun gather(f: Shot) {
        cnt.fill(0); val r = f.shR * 1.05f; val a = f.mood.a
        for (i in 0 until f.ni) {
            val o = i * Shot.INST; val k = Props.ALL[f.kind[i]]; val m = k.near; slot[i] = -1; sslot[i] = -1; if (m == null || m !in gpu || k.far == null) continue; val x = f.inst[o]; val y = f.inst[o + 1]; val z = f.inst[o + 2]; val s = f.inst[o + 3] * max(1f, f.inst[o + 9]); val rr = m.reach * s
            val dx = x - f.eye[0]; val dy = y - f.eye[1]; val dz = z - f.eye[2]; val d = sqrt(dx * dx + dy * dy + dz * dz)
            if (seen(x, y, z, rr)) { val l = if (k.hero || k.far === m || d - rr * 0.5f < k.farAt * NEAR_K[tier]) 0 else 1; slot[i] = k.index * 4 + l; cnt[slot[i]]++ }
            if (k.cast) { val ex = x - f.shAt[0]; val ey = y - f.shAt[1]; val ez = z - f.shAt[2]; val t = ex * a[0] + ey * a[1] + ez * a[2]; val q = ex * ex + ey * ey + ez * ez - t * t; val b = r + rr; if (q < b * b && t > -r * 2.2f && t < 24f) { sslot[i] = k.index * 4 + 2; cnt[sslot[i]]++ } }
        }
        var n = 0; for (b in cnt.indices) { start[b] = n; fill[b] = n; n += cnt[b] }
        for (i in 0 until f.ni) { if (slot[i] >= 0) System.arraycopy(f.inst, i * Shot.INST, sorted, fill[slot[i]]++ * Shot.INST, Shot.INST); if (sslot[i] >= 0) System.arraycopy(f.inst, i * Shot.INST, sorted, fill[sslot[i]]++ * Shot.INST, Shot.INST) }
        instBuf.position(0); instBuf.put(sorted, 0, n * Shot.INST).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, max(1, n) * Shot.INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
    }
    private fun draw(m: BMesh, first: Int, n: Int) {
        val g = gpu[m] ?: return; GLES30.glBindVertexArray(g.vao); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); val o = first * Shot.INST * 4; val s = Shot.INST * 4
        GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, s, o); GLES30.glVertexAttribPointer(6, 4, GLES30.GL_FLOAT, false, s, o + 16); GLES30.glVertexAttribPointer(7, 4, GLES30.GL_UNSIGNED_BYTE, true, s, o + 32); GLES30.glVertexAttribPointer(8, 3, GLES30.GL_FLOAT, false, s, o + 36)
        GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_INT, 0, n); tris += g.count / 3 * n
    }

    /** La table des bougies : pour chaque tranche du vol, les quatre qui y comptent le plus. */
    private fun lamps(f: Shot) {
        val c = BroomShaders.CELLS; val per = BroomShaders.PER; val w = BroomShaders.CELL; lampA.fill(0f); lampW.fill(0f); val c0 = floor((f.eye[0] - 22f) / w).toInt()
        for (i in 0 until f.nl) {
            val o = i * 7; val x = f.lamp[o]; val r = f.lamp[o + 3]; val e = f.lamp[o + 4] + f.lamp[o + 5] + f.lamp[o + 6]; val a = floor((x - r) / w).toInt(); val b = floor((x + r) / w).toInt()
            for (k in max(a, c0)..min(b, c0 + c - 1)) {
                val q = Math.floorMod(k, c); val dx = max(0f, abs(x - (k + 0.5f) * w) - w * 0.5f); val g = e * (1f - dx / r).let { it * it }; if (g <= 0f) continue; var p = per; while (p > 0 && lampW[q * per + p - 1] < g) p--
                if (p == per) continue
                for (j in per - 1 downTo p + 1) { lampW[q * per + j] = lampW[q * per + j - 1]; for (h in 0..1) System.arraycopy(lampA, (((j - 1) * 2 + h) * c + q) * 4, lampA, ((j * 2 + h) * c + q) * 4, 4) }
                lampW[q * per + p] = g; val t = ((p * 2) * c + q) * 4; lampA[t] = x; lampA[t + 1] = f.lamp[o + 1]; lampA[t + 2] = f.lamp[o + 2]; lampA[t + 3] = r; val u = ((p * 2 + 1) * c + q) * 4; for (h in 0..2) lampA[u + h] = f.lamp[o + 4 + h]
            }
        }
        lampBuf.position(0); lampBuf.put(lampA).position(0); GLES30.glActiveTexture(GLES30.GL_TEXTURE2); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texLamp); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, c, per * 2, GLES30.GL_RGBA, GLES30.GL_FLOAT, lampBuf); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }
    private fun cape(c: Cape) {
        if (capeVao == 0) { capeVao = vao(); capeVbo = buffer(GLES30.GL_ARRAY_BUFFER, null, c.verts.capacity() * 4); c.index.position(0); capeIbo = buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, c.index, c.index.capacity()); capeN = c.index.capacity() / 4; for (k in 0..2) GLES30.glEnableVertexAttribArray(k); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 32, 12); GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, 32, 24); GLES30.glBindVertexArray(0) }
        c.verts.position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, capeVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, c.verts.capacity() * 4, c.verts, GLES30.GL_STREAM_DRAW)
    }

    private fun sun(f: Shot) {
        val r = f.shR; val k = f.mood.a; val l = sqrt(k[0] * k[0] + k[1] * k[1] + k[2] * k[2]); for (i in 0..2) k[i] /= l
        // l'ombre avance par pas entiers de sa carte : elle ne grouille pas (la direction est constante dans un lieu)
        Matrix.setLookAtM(shV, 0, k[0] * 24f, k[1] * 24f, k[2] * 24f, 0f, 0f, 0f, 0f, 1f, 0f); v4[0] = f.shAt[0]; v4[1] = f.shAt[1]; v4[2] = f.shAt[2]; v4[3] = 1f; Matrix.multiplyMV(v4, 4, shV, 0, v4, 0); val px = 2f * r / shSize; val cx = Math.round(v4[4] / px) * px; val cy = Math.round(v4[5] / px) * px; val cz = -v4[6]
        Matrix.orthoM(shP, 0, cx - r, cx + r, cy - r, cy + r, cz - 24f, cz + 26f); Matrix.multiplyMM(sh, 0, shP, 0, shV, 0)
    }
    private fun moving(p: Prog, f: Shot, k: Kind) { p.i1("uKind", k.bend); if (k.bend == 5) p.f4("uBend", f.tail) else if (k.bend == 6) p.f4("uBend", f.hat) else if (k.bend == 7) p.f4("uBend", f.pose) }
    private fun shadows(f: Shot) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboSh); GLES30.glViewport(0, 0, shSize, shSize); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.8f, 3f)
        val p = pShadow; p.use(); p.m4("uVp", sh); p.f1("uTime", f.time); for (k in Props.ALL) { val n = cnt[k.index * 4 + 2]; if (n > 0) { moving(p, f, k); draw(k.far!!, start[k.index * 4 + 2], n) } }
        if (f.cape != null && f.ghost > 0f) { pCapeSh.use(); pCapeSh.m4("uVp", sh); GLES30.glBindVertexArray(capeVao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, capeN, GLES30.GL_UNSIGNED_INT, 0) }
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
    }
    private fun air(p: Prog, f: Shot) { val a = f.mood.a; p.use(); p.m4("uVp", vp); p.f3("uEye", f.eye, 0); p.f3("uFogA", a, Mood.FOGA); p.f3("uFogB", a, Mood.FOGB); p.f4("uFogP", a, Mood.FOGP); val m = Mood.MOON; val l = sqrt(a[m] * a[m] + a[m + 1] * a[m + 1] + a[m + 2] * a[m + 2]); p.f4("uMoon", a[m] / l, a[m + 1] / l, a[m + 2] / l, a[m + 3]); p.f3("uMoonC", a, Mood.MOONC); p.f4("uFocus", fwd[0], fwd[1], fwd[2], f.focus); p.f3("uCoc", f.free, f.far, f.near); p.f1("uTime", f.time); p.i1("uTex", 0) }
    private fun common(p: Prog, f: Shot) {
        val a = f.mood.a; air(p, f); p.i1("uShT", 1); p.i1("uLamp", 2); p.m4("uSh", sh); p.f3("uShP", 1f / shSize, 2.6f * f.shR / shSize, 0f); p.f3("uKey", a, Mood.KEY); p.f3("uKeyC", a, Mood.KEYC); p.f3("uSkyC", a, Mood.SKY); p.f3("uGndC", a, Mood.GND); p.f4("uRim", a[Mood.RIM], a[Mood.RIM + 1], a[Mood.RIM + 2], 0f); p.f4("uWin", 7f, a[Mood.WIN + 1], a[Mood.WIN + 2], a[Mood.WIN]); p.f4("uGlowAt", f.glowAt); p.f3("uGlowC", f.glowC, 0); p.f3("uHeroC", a, Mood.HERO); p.f4("uHeroL", 0f, 0f, 1f, 0f); p.f4("uFlash", 0f, 0f, 0f, 0f); p.f4("uBack", f.backZ, f.back, f.backBlur, 0f)
    }
    private fun scene(f: Shot, fbo: Int, w: Int, h: Int) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, w, h); GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texSh); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, tex)
        val p = pSolid; common(p, f)
        // le héros d'abord, puis le proche : ce qu'ils cachent n'est pas calculé
        for (pass in 0..2) { if (pass == 1) { p.f4("uHeroL", 0f, 0f, 1f, 0f); p.f4("uFlash", 0f, 0f, 0f, 0f) } else if (pass == 0) { p.f4("uHeroL", -0.30f, 0.62f, 0.72f, 1f); p.f4("uFlash", f.flash) }
            for (k in Props.ALL) { if (k.hero != (pass == 0)) continue; val b = k.index * 4 + (if (pass == 2) 1 else 0); val n = cnt[b]; if (n > 0) { moving(p, f, k); if (k.thin) GLES30.glDisable(GLES30.GL_CULL_FACE); draw(if (pass == 2) k.far!! else k.near!!, start[b], n); if (k.thin) GLES30.glEnable(GLES30.GL_CULL_FACE) } }
            if (pass == 0 && f.cape != null && f.ghost > 0f) { common(pCape, f); pCape.f4("uHeroL", -0.30f, 0.62f, 0.72f, 1f); pCape.f4("uFlash", f.flash); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glBindVertexArray(capeVao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, capeN, GLES30.GL_UNSIGNED_INT, 0); tris += capeN / 3; GLES30.glEnable(GLES30.GL_CULL_FACE); p.use() } }
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        // le fond, derrière tout
        val s = pSky; air(s, f); val tv = tan(f.fov * PIF / 360f); s.f3("uFw", fwd, 0); s.f3("uRt", vi[0], vi[4], vi[8]); s.f3("uUp", vi[1], vi[5], vi[9]); s.f2("uTan", tv * viewW / viewH, tv); s.f2("uStars", f.mood.a[Mood.STARS], f.mood.a[Mood.STARS + 1]); GLES30.glDepthRangef(1f, 1f); GLES30.glDepthMask(false); GLES30.glBindVertexArray(quadVao); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); GLES30.glDepthRangef(0f, 1f)
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE)
        if (f.nb > 0) { val b = pBeam; air(b, f); beamBuf.position(0); beamBuf.put(f.beam, 0, f.nb * 12).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, beamVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, f.nb * 48, beamBuf, GLES30.GL_STREAM_DRAW); GLES30.glBindVertexArray(beamVao); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, f.nb) }
        if (f.nf > 0) { val q = pFx; air(q, f); q.i1("uSign", 3); GLES30.glActiveTexture(GLES30.GL_TEXTURE3); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texSign); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); q.f3("uRt", vi[0], vi[4], vi[8]); q.f3("uUp", vi[1], vi[5], vi[9]); fxBuf.position(0); fxBuf.put(f.fx, 0, f.nf * 12).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, f.nf * 48, fxBuf, GLES30.GL_STREAM_DRAW); GLES30.glBindVertexArray(fxVao); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, f.nf) }
        GLES30.glBindVertexArray(0); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun pass(p: Prog, fbo: Int, w: Int, h: Int, t: Int) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, w, h); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t); p.i1("uT", 0); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) }
    private fun post(f: Shot) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glBindVertexArray(quadVao); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); val hw = max(8, fbW / 2); val hh = max(8, fbH / 2); val gw = max(8, fbW / 8); val gh = max(8, fbH / 8)
        pDown.use(); pDown.f2("uPx", 1f / fbW, 1f / fbH); pass(pDown, fboS[0], hw, hh, texScene)
        if (tier >= 1) { pBokeh.use(); pBokeh.f2("uPx", 1f / hw, 1f / hh); pBokeh.f1("uR", min(hw, hh) * 0.026f); pass(pBokeh, fboS[1], hw, hh, texS[0]) }
        pGlow.use(); pGlow.f1("uCut", 0.72f); pGlow.f2("uD", 1.5f / gw, 0f); pass(pGlow, fboS[2], gw, gh, texS[0]); pGlow.f1("uCut", 0f); pGlow.f2("uD", 0f, 1.5f / gh); pass(pGlow, fboS[3], gw, gh, texS[2])
        val p = pFinal; p.use(); p.i1("uB", 1); p.i1("uG", 2); p.f2("uPx", 1f / fbW, 1f / fbH); p.f1("uAsp", viewW / viewH.toFloat()); p.f1("uTime", f.time); val c = f.fadeRgb; p.f4("uFade", (c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f, f.fade)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[1]); GLES30.glActiveTexture(GLES30.GL_TEXTURE2); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[3]); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); pass(p, 0, viewW, viewH, texScene); GLES30.glBindVertexArray(0)
    }

    companion object {
        const val NEAR = 0.6f
        private val SCALE = floatArrayOf(0.55f, 0.68f, 0.85f, 1f); private val MSAA = intArrayOf(0, 0, 4, 4); private val SHADOW = intArrayOf(768, 1024, 1536, 2048); private val MOST = floatArrayOf(0.7e6f, 1.1e6f, 1.8e6f, 2.8e6f); private val NEAR_K = floatArrayOf(0.55f, 0.8f, 1f, 1.4f)
    }
}
