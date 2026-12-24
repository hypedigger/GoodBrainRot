package com.goodbrainrot.app.ui.space

import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.Matrix
import android.util.Log
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.toy.AnimalLook
import com.goodbrainrot.app.ui.toy.Ears
import com.goodbrainrot.app.ui.toy.Pose
import com.goodbrainrot.app.ui.toy.ToyAnimal
import com.goodbrainrot.app.ui.toy.ToyProg
import com.goodbrainrot.app.ui.toy.ToyScene
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Le voyage en images : un seul monde continu, du brin d'herbe à Neptune. Les astres sont calculés point par point
 * ([SpaceShaders]) ; le jardin, la fusée et le lapin sont des jouets posés par-dessus, dans le repère du jardin près du
 * sol, dans celui de la caméra dans l'espace (les nombres à simple précision n'y suffiraient plus).
 */
internal class SpaceScene : ToyScene("Space") {
    private val todo = ConcurrentLinkedQueue<() -> Unit>()

    // ---- ce que l'écran lit (écrit à chaque image)
    @Volatile var stop = Stop.GARDEN; private set
    /** Destination du vol en cours, ou null à l'arrêt. */
    @Volatile var going: Stop? = null; private set
    /** Pour chaque astre : x, y (fractions de l'écran) et rayon (en largeurs d'écran), ou rayon 0 s'il ne se voit pas. */
    val marks = FloatArray(Orb.entries.size * 3)
    /** Terres alignées devant Jupiter, au fur et à mesure (0..11). */
    @Volatile var lined = 0; private set
    @Volatile var landed = 0; private set

    // ---- ce que l'écran demande
    fun go(to: Stop) = todo.add { depart(to) }
    fun hurry() = todo.add { if (going != null) pace = 2.6f }
    fun show(o: Orb) = todo.add { if (going == null) { demo = o; demoT = 0f; wave = 2.4f; lined = 0 } }
    /** Le lapin monte dans la fusée (décompte), sans partir encore. */
    fun board() = todo.add { boarding = true }
    @Volatile var held = false
    fun drag(dx: Float, dy: Float) = todo.add { velYaw = -dx * 3.2; velPitch = dy * 2.6; yaw += velYaw; pitch = (pitch + velPitch).coerceIn(-1.1, 1.1); if (stop == Stop.FAMILY) { pan = (pan + (if (tanH > tanW) dy else -dx) * 0.9).coerceIn(0.0, 1.0); panned = true } }
    /** Décalage du sujet dans l'écran (−1..1), pour laisser la place aux boutons. */
    @Volatile var offX = 0f; @Volatile var offY = 0.1f
    /** Place laissée au lapin et à la fusée : à gauche et à droite du sujet. */
    fun startAt(s: Stop) { stop = s; seat = if (s == Stop.GARDEN) 1f else 0f; if (s == Stop.FAMILY) fam = 1.0 }

    // ---- vol
    private var u = 0.0; private var pace = 1f; private var span = 6f
    private var from: Look? = null; private var fromStop = Stop.GARDEN; private var after: Stop? = null
    private var yaw = 0.0; private var pitch = 0.0; private var velYaw = 0.0; private var velPitch = 0.0
    private var pan = 0.0; private var panned = false; private var since = 0f; private var fam = 0.0
    private var boarding = false
    /** 0 dans la fusée, 1 dehors. */
    private var seat = 1f; private var wave = 0f
    private var demo: Orb? = null; private var demoT = 0f
    private var tanW = 0.2; private var tanH = 0.36
    private lateinit var cam: Look; private var shX = 0f; private var shY = 0f
    private var alt = 0.0; private var near = true
    private val spin = DoubleArray(Orb.entries.size); private val band = DoubleArray(Orb.entries.size); private var boil = 0f

    private fun depart(to: Stop) {
        if (going != null || to == stop) return
        from = cam; fromStop = stop; u = 0.0; pace = 1f; demo = null; boarding = false; lined = 0
        // retour au jardin : on passe d'abord par la Terre, et l'on descend
        val hop = if (to == Stop.GARDEN && stop != Stop.EARTH) Stop.EARTH.also { after = to } else if (stop == Stop.GARDEN && to != Stop.EARTH) Stop.EARTH.also { after = to } else { after = null; to }
        // l'astre présente sa plus belle face à l'arrivée (la tache rouge de Jupiter)
        hop.orb?.let { spin[it.ordinal] = -TURN[it.ordinal] * 6.5 }
        going = hop; span = if (stop == Stop.GARDEN) 11f else if (hop == Stop.GARDEN) 9f else if (hop == Stop.FAMILY || stop == Stop.FAMILY) 8f else 6.5f
        if (after != null && hop == Stop.EARTH && stop != Stop.GARDEN) span = 6f
        if (stop == Stop.GARDEN) puffs.launch()
    }
    private fun arrive(s: Stop) {
        val next = after; stop = s; going = null; from = null; yaw = 0.0; pitch = 0.0; velYaw = 0.0; velPitch = 0.0; since = 0f; pan = 0.0; panned = false
        fam = if (s == Stop.FAMILY) 1.0 else 0.0
        if (next != null) { val p = pace; depart(next); pace = p } else landed++
    }

    // ---- maillages
    private lateinit var lawn: SMesh; private lateinit var scenery: SMesh; private lateinit var rocket: SMesh; private lateinit var dome: SMesh; private lateinit var helmet: SMesh; private lateinit var pack: SMesh
    private lateinit var bunny: ToyAnimal; private lateinit var suit: ToyAnimal
    private var stars = FloatArray(0)
    override fun build() {
        coasts.size
        lawn = SpaceGarden.lawn(); scenery = SpaceGarden.scenery(); rocket = SpaceGarden.rocket(); dome = SpaceGarden.bubble(0.655f, 0.98f, 0.655f); helmet = SpaceGarden.bubble(0.66f, 0.80f, 0.62f); pack = SpaceGarden.pack()
        bunny = ToyAnimal(AnimalLook(0xF6DDBB, 0xFFF6E8, Ears.LONG)); suit = ToyAnimal(AnimalLook(0xF4F7FC, 0xDCE6F4, Ears.SMALL))
        val rnd = java.util.Random(12); val n = 1100; val s = FloatArray(n * 7)
        val pole = V3(0.42, 0.62, 0.66).unit()
        for (i in 0 until n) {
            var d: V3; do { d = V3(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian()).unit(); val b = d.dot(pole) } while (rnd.nextDouble() > 0.45 + 0.55 * exp(-b * b * 12))
            val m = rnd.nextFloat().pow(7f); val o = i * 7; s[o] = d.x.toFloat(); s[o + 1] = d.y.toFloat(); s[o + 2] = d.z.toFloat(); s[o + 3] = 2.1f + 7.5f * m
            val t = rnd.nextFloat(); val k = 0.35f + 0.65f * rnd.nextFloat().pow(1.5f) + m * 0.6f
            s[o + 4] = k * (if (t < 0.3f) 1f else 0.82f); s[o + 5] = k * (if (t < 0.3f) 0.86f else 0.90f); s[o + 6] = k * (if (t < 0.3f) 0.66f else 1f)
        }
        stars = s
        for (o in Orb.entries) { orbit[o.ordinal] = SpaceTrip.frame(o); row[0][o.ordinal] = SpaceTrip.rowFrame(o, false); row[1][o.ordinal] = SpaceTrip.rowFrame(o, true) }
    }
    private val orbit = arrayOfNulls<Array<V3>>(Orb.entries.size); private val row = Array(2) { arrayOfNulls<Array<V3>>(Orb.entries.size) }

    // ---- surfaces, fabriquées pendant que l'enfant est au jardin
    override val sources get() = listOf(SpaceShaders.BAKE_VS to SpaceShaders.BAKE_FS, SpaceShaders.RAY_VS to SpaceShaders.BODY_FS, SpaceShaders.RAY_VS to SpaceShaders.SUN_FS, SpaceShaders.RAY_VS to SpaceShaders.SKY_FS, SpaceShaders.STAR_VS to SpaceShaders.STAR_FS)
    private val maps = java.util.concurrent.atomic.AtomicIntegerArray(10); @Volatile private var mapGen = -1
    /** La carte de la Terre se calcule avec les maillages ([build]) : le fil de rendu ne l'attend jamais. */
    private val coasts by lazy { SpaceMap.soft() }
    override fun bake(progs: Array<ToyProg>): Sequence<Unit> = sequence {
        val t0 = System.nanoTime(); val p = progs[0]; val g = gen; val id = IntArray(1)
        for (i in 0 until 10) maps.set(i, 0); mapGen = g
        val bytes = coasts; val buf = ByteBuffer.allocateDirect(bytes.size); buf.put(bytes).position(0)
        GLES20.glGenTextures(1, id, 0); val mask = id[0]; GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, mask); GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES30.GL_R8, SpaceMap.W, SpaceMap.H, 0, GLES30.GL_RED, GLES20.GL_UNSIGNED_BYTE, buf)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glGenBuffers(1, id, 0); val tri = id[0]; val fb = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer(); fb.put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)).position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, tri); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, 24, fb, GLES20.GL_STATIC_DRAW)
        GLES20.glGenFramebuffers(1, id, 0); val fbo = id[0]
        // d'abord de petites images de tout, pour ne jamais montrer un astre vide ; puis les vraies, dans l'ordre du voyage
        for ((n, one) in (List(10) { it to 32 } + SIZES).withIndex()) {
            val (kind, size) = one
            GLES20.glGenTextures(1, id, 0); val t = id[0]; val levels = 32 - Integer.numberOfLeadingZeros(size)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_CUBE_MAP, t); GLES30.glTexStorage2D(GLES20.GL_TEXTURE_CUBE_MAP, levels, GLES30.GL_RGBA8, size, size)
            // par carreaux : la carte graphique garde du temps pour l'image à l'écran
            for (f in 0 until 6) for (y in 0 until size step TILE) for (x in 0 until size step TILE) {
                yield(Unit)
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo); GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_CUBE_MAP_POSITIVE_X + f, t, 0)
                GLES20.glViewport(0, 0, size, size); GLES20.glDisable(GLES20.GL_BLEND); GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDisable(GLES20.GL_CULL_FACE)
                p.use(); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, mask); GLES20.glUniform1i(p.u("uMask"), 0); GLES20.glUniform1i(p.u("uKind"), kind)
                GLES20.glUniform3fv(p.u("uFaceU"), 1, FACES, f * 9); GLES20.glUniform3fv(p.u("uFaceV"), 1, FACES, f * 9 + 3); GLES20.glUniform3fv(p.u("uFaceN"), 1, FACES, f * 9 + 6)
                for (i in 1..4) GLES20.glDisableVertexAttribArray(i)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, tri); GLES20.glEnableVertexAttribArray(0); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0)
                GLES20.glEnable(GLES20.GL_SCISSOR_TEST); GLES20.glScissor(x, y, TILE, TILE); GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3); GLES20.glDisable(GLES20.GL_SCISSOR_TEST); GLES20.glFinish()
            }
            yield(Unit)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_CUBE_MAP, t); GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_CUBE_MAP)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_CUBE_MAP, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR); GLES20.glTexParameteri(GLES20.GL_TEXTURE_CUBE_MAP, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glFinish(); if (g == gen) maps.set(kind, t)
            if (n == 9) Log.i("Space", "sketches in ${(System.nanoTime() - t0) / 1_000_000} ms")
        }
        Log.i("Space", "surfaces in ${(System.nanoTime() - t0) / 1_000_000} ms")
    }

    // ---- repères : du monde aux jouets
    private val o3 = FloatArray(3)
    private fun toy(p: V3, out: FloatArray) { if (near) { out[0] = p.x.toFloat(); out[1] = p.y.toFloat(); out[2] = p.z.toFloat() } else { val d = p - cam.pos; out[0] = d.dot(cam.r).toFloat(); out[1] = d.dot(cam.u).toFloat(); out[2] = -d.dot(cam.f).toFloat() } }
    private fun toyDir(d: V3, out: FloatArray) { if (near) { out[0] = d.x.toFloat(); out[1] = d.y.toFloat(); out[2] = d.z.toFloat() } else { out[0] = d.dot(cam.r).toFloat(); out[1] = d.dot(cam.u).toFloat(); out[2] = -d.dot(cam.f).toFloat() } }
    /** Un point de l'écran ([x], [y] de −1 à 1), à [z] mètres de l'œil. */
    private fun anchor(x: Double, y: Double, z: Double) = cam.pos + cam.f * z + cam.r * ((x - shX) * tanW * z) + cam.u * ((y - shY) * tanH * z)
    private fun basis(p: V3, x: V3, y: V3, z: V3, s: Double, m: FloatArray) {
        toyDir(x, o3); for (k in 0..2) m[k] = o3[k] * s.toFloat(); m[3] = 0f; toyDir(y, o3); for (k in 0..2) m[4 + k] = o3[k] * s.toFloat(); m[7] = 0f
        toyDir(z, o3); for (k in 0..2) m[8 + k] = o3[k] * s.toFloat(); m[11] = 0f; toy(p, o3); for (k in 0..2) m[12 + k] = o3[k]; m[15] = 1f
    }

    private fun smooth(a: Double, b: Double, x: Double) = SpaceTrip.step(a, b, x)
    private val rocketM = FloatArray(16); private var fire = 0.0
    private val pose = Pose(); private val m = FloatArray(16); private val seatM = FloatArray(16)

    override fun frame(dt: Float) {
        while (true) (todo.poll() ?: break)()
        tanH = tan(20.0 * PI / 180); tanW = tanH * viewW / max(1, viewH)
        // ---- temps
        since += dt; wave = max(0f, wave - dt)
        if (!held) { val k = exp(-dt * 3.2); velYaw *= k; velPitch *= k; yaw += velYaw * 0.35; pitch = (pitch + velPitch * 0.35).coerceIn(-1.1, 1.1); if (stop != Stop.FAMILY) pitch *= exp(-dt * 0.15) } else { velYaw *= exp(-dt * 14.0); velPitch *= exp(-dt * 14.0) }
        if (stop == Stop.FAMILY && going == null && !panned && !held) pan = ((since - 2.2) / 7.0).coerceIn(0.0, 1.0)
        if (going != null) u = min(1.0, u + dt * pace / span)
        demo?.let { demoT += dt; if (it == Orb.JUPITER) lined = min(11, ((demoT - 0.5f) / 0.26f).toInt().coerceAtLeast(0)); if (demoT > lasts(it)) { demo = null; lined = 0 } }
        val show = demo?.let { smooth(0.0, 0.7, demoT.toDouble()) * (1 - smooth(lasts(it) - 0.9, lasts(it).toDouble(), demoT.toDouble())) } ?: 0.0
        for (o in Orb.entries) { val k = if (demo == o) show else 0.0; spin[o.ordinal] += dt * TURN[o.ordinal] * (1 + k * (if (o == Orb.URANUS) 40.0 else 0.0)); band[o.ordinal] += dt * (if (o == Orb.NEPTUNE) 0.05 else 0.032) * (1 + k * 9) }
        boil += dt * (1f + 2.5f * (if (demo == Orb.SUN) show.toFloat() else 0f))

        // ---- caméra (le sujet glisse vers sa place : jamais de saut quand l'écran change d'avis)
        val ease = if (clock < 0.3f) 1f else 1 - exp(-dt * 2.5f); shX += (offX - shX) * ease; shY += (offY - shY) * ease
        val at = going
        if (at == null) {
            val twin = if (demo == Orb.MERCURY && stop == Stop.MERCURY) show else 0.0
            var l = SpaceTrip.look(stop, tanW, tanH, yaw, pitch, 1.0 + 1.95 * twin, pan)
            if (twin > 0) l = Look(l.pos + l.r * (1.14 * SpaceTrip.R * twin), l.f, l.u)
            cam = l
        } else {
            val b = SpaceTrip.look(at, tanW, tanH); val a = from!!
            fun out(s: Stop, l: Look) = if (s == Stop.GARDEN) UP else l.f * -1.0
            fun gap(s: Stop, l: Look) = when (s) { Stop.GARDEN -> 3.5; Stop.FAMILY -> 6.0 * SpaceTrip.R; else -> (l.pos - SpaceTrip.at(s.orb!!, 0.0)).len }
            val g = fromStop == Stop.GARDEN || at == Stop.GARDEN
            cam = SpaceTrip.fly(a, b, u, out(fromStop, a), out(at, b), gap(fromStop, a), gap(at, b), g)
            fam = when { at == Stop.FAMILY -> smooth(0.34, 0.80, u); fromStop == Stop.FAMILY -> 1 - smooth(0.20, 0.66, u); else -> 0.0 }
        }
        val rel = (cam.pos - SpaceTrip.EARTH_AT).len; alt = rel - SpaceTrip.R; near = alt < 2.2 * SpaceTrip.R

        lights(); rocketAndBunny(dt)
        if (near) {
            val e = cam.pos; val f = cam.f
            camera(e.x.toFloat(), e.y.toFloat(), e.z.toFloat(), (e.x + f.x * 10).toFloat(), (e.y + f.y * 10).toFloat(), (e.z + f.z * 10).toFloat(), 40f, 0.4f, (400 + alt * 1.5).toFloat(), -shY, -shX, cam.u.x.toFloat(), cam.u.y.toFloat(), cam.u.z.toFloat())
            if (alt < 2600) { put(lawn, IDENT, 0.35f).kind = 2f; put(scenery, IDENT, 0.35f) }
        } else camera(0f, 0f, 0f, 0f, 0f, -10f, 40f, 0.4f, 400f, -shY, -shX)
        balls(show); places()
        if (going != null && u >= 1.0) arrive(going!!)
    }
    private fun lasts(o: Orb) = when (o) { Orb.JUPITER -> 7f; Orb.MOON -> 7f; Orb.MERCURY -> 6f; else -> 4.5f }

    private fun lights() {
        val l = light; val day = 1 - smooth(120.0, 1100.0, alt); val k = day.toFloat()
        val s = if (alt < 4 * SpaceTrip.R) SpaceTrip.TO_SUN else { val o = (going?.takeIf { u > 0.5 } ?: if (going != null) fromStop else stop).orb; if (fam > 0.5 || o == null) sunRow() else if (o == Orb.SUN) (SpaceTrip.SUN_AT - cam.pos).unit() * 0.55 - cam.f * 0.4 - cam.r * 0.5 + cam.u * 0.5 else SpaceTrip.sunFrom(SpaceTrip.at(o, 0.0)) }
        toyDir(s.unit(), o3); for (i in 0..2) key[i] += (o3[i] - key[i]) * (if (near) 1f else 0.12f)
        l.set(l.keyDir, key[0], key[1], key[2])
        fun mix(a: FloatArray, r0: Float, g0: Float, b0: Float, r1: Float, g1: Float, b1: Float) { a[0] = r1 + (r0 - r1) * k; a[1] = g1 + (g0 - g1) * k; a[2] = b1 + (b0 - b1) * k }
        mix(l.keyCol, 2.15f, 1.95f, 1.62f, 2.7f, 2.55f, 2.3f); mix(l.sky, 0.42f, 0.54f, 0.72f, 0.16f, 0.20f, 0.36f); mix(l.ground, 0.30f, 0.34f, 0.16f, 0.09f, 0.09f, 0.18f); mix(l.rim, 0.20f, 0.22f, 0.24f, 0.45f, 0.58f, 1.0f)
        l.fogK = 0f; l.expo = 0.62f; l.grade[0] = 0.95f; l.grade[1] = 0.10f + 0.20f * (1 - k); l.grade[2] = 1.10f; l.focusFar = 1e6f; l.blurFar = 0f; l.balls.fill(0f)
    }
    private val key = floatArrayOf(0.4f, 0.7f, 0.5f)
    private fun sunRow(): V3 { val tall = tanH > tanW; val v = SpaceTrip.FAMILY_Z; val up = if (tall) SpaceTrip.FAMILY_X else SpaceTrip.FAMILY_Y; val side = if (tall) SpaceTrip.FAMILY_Y else SpaceTrip.FAMILY_X * -1.0; return v * 0.72 + up * 0.42 + side * 0.42 }

    // ---- la fusée et son pilote
    private fun rocketAndBunny(dt: Float) {
        val g = going; val wide = tanW > tanH; val t = clock.toDouble()
        val pad = V3(SpaceGarden.PAD_X.toDouble(), SpaceGarden.PAD_Y.toDouble(), SpaceGarden.PAD_Z.toDouble())
        val home = g == null && stop == Stop.GARDEN
        val fly = anchor(0.0, if (wide) -0.42 else -0.40, 10.5) + cam.r * (0.10 * sin(t * 1.7)) + cam.u * (0.10 * sin(t * 2.3))
        val park = if (wide) anchor(0.80, 0.62, 24.0) else anchor(0.74, 0.42, 36.0) + cam.u * (0.25 * sin(t * 0.9))
        var at: V3; var n: V3; fire = 0.0
        val steer = if (g != null) ((SpaceTrip.look(g, tanW, tanH).pos) - (from!!.pos)).unit() else UP
        val cruise = (steer * 0.75 + cam.u * 0.70 - cam.f * 0.12).unit()
        val parked = (cam.u * 0.85 - cam.r * 0.35 - cam.f * 0.25).unit()
        when {
            home -> { at = pad; n = UP }
            g != null && fromStop == Stop.GARDEN -> { val lift = u * span; val h = 0.55 * lift * lift * (1 + lift * 0.5); val k = smooth(0.05, 0.30, u)
                at = (pad + UP * h).lerp(fly, k); if (lift < 0.8) at = at + V3(0.02 * sin(t * 71), 0.0, 0.02 * sin(t * 83)); val e = smooth(0.86, 1.0, u); at = at.lerp(park, e); n = UP.lerp(cruise, k).lerp(parked, e).unit(); fire = 1 - e }
            g == Stop.GARDEN -> { val b = smooth(0.0, 0.10, u); val k = smooth(0.66, 0.93, u); val q = 1 - smooth(0.60, 1.0, u); val h = 34 * q * q
                at = park.lerp(fly, b).lerp(pad + UP * h, k); n = parked.lerp((UP * 0.9 + cam.u * 0.4).unit(), b).lerp(UP, k).unit(); fire = b * (1 - smooth(0.985, 1.0, u)) * 0.8 }
            g != null -> { val b = smooth(0.0, 0.14, u); val e = smooth(0.84, 1.0, u); at = park.lerp(fly, b * (1 - e)); n = parked.lerp(cruise, b * (1 - e)).unit(); fire = b * (1 - e) }
            else -> { at = park; n = parked }
        }
        // l'avant de la cabine se tourne vers nous
        val toEye = (cam.pos - at).unit(); var z = toEye - n * toEye.dot(n); if (z.len < 0.12) z = cam.u * -1.0 + n * cam.u.dot(n); z = z.unit(); if (home || g != null && near && at.y < 60) { val q = V3(-0.25, 0.0, 1.0).unit(); z = q.lerp(z, smooth(6.0, 60.0, at.y)).let { (it - n * it.dot(n)).unit() } }
        basis(at, n.cross(z), n, z, 1.0, rocketM); put(rocket, rocketM, 0.25f)
        Matrix.translateM(m, 0, rocketM, 0, 0f, 2.06f, 0f); put(dome, m, 0f, casts = false).also { it.kind = 4f; it.tint[3] = 0.05f }

        // lapin : dans la cabine en vol, dehors aux étapes
        val outside = g == null && !boarding && (home || since > 0.25f); val s0 = seat
        seat = (seat + dt * (if (outside) 1.15f else -1.5f)).coerceIn(0f, 1f); if (g != null && u > 0.05) seat = 0f
        val e = seat * seat * (3 - 2 * seat); val p = pose
        Matrix.translateM(seatM, 0, rocketM, 0, 0f, 1.30f, 0.02f)
        p.happy = wave > 0.2f; p.blink = if ((clock % 3.7f) < 0.13f) 0.1f else 1f; p.sing = 0f; p.x = 0f; p.y = 0f; p.z = 0f; p.yaw = 0f; p.hop = 0f; p.lean = 0f; p.squash = 1f; p.legs = true; p.sit = false
        val sway = sin(clock * 1.3f)
        if (seat <= 0f) { p.base = seatM; p.size = 0.62f; p.legs = false; p.roll = 0f; p.headYaw = 14f * sin(clock * 0.8f); p.headPitch = -6f; p.headRoll = 5f * sway; p.earSwing = 6f * sway }
        else {
            // à terre il est debout sur l'herbe ; dans l'espace il flotte, un peu penché, au bout de son élan
            val zb = 7.0; val h = 2 * tanH * zb; val sz = if (home) 1.15 else min(h * (if (wide) (if (stop == Stop.FAMILY) 0.24 else 0.30) else 0.155), 2 * tanW * zb * 0.27) / 1.25
            val spot = if (home) V3(-0.95, 0.05, 1.5) else anchor(if (wide) -0.74 else -0.62, (if (wide) -0.40 else -0.46) + 0.03 * sin(t * 0.8), zb) - cam.u * (0.75 * sz)
            val cabin = at + n * 1.3; val leap = 4 * e * (1 - e); val q = cabin.lerp(spot, e.toDouble()) + (if (home) UP * (1.6 * leap) else cam.u * (0.5 * leap) - cam.f * (1.2 * leap))
            val fz = if (home) V3(0.10, 0.0, 1.0).unit() else (cam.f * -1.0 + cam.r * 0.42).unit(); val fy = if (home) UP else (cam.u - fz * cam.u.dot(fz)).unit(); val turn = (1 - e) * 5.5
            val x0 = fy.cross(fz); val fx = x0 * cos(turn) - fz * sin(turn); val fzz = x0 * sin(turn) + fz * cos(turn)
            basis(q, fx, fy, fzz, 1.0, seatM); p.base = seatM; p.size = (0.62 + (sz - 0.62) * e).toFloat()
            p.roll = if (home) 2f * sway else 7f * sin(clock * 0.7f) - 6f; p.lean = if (home) 0f else 6f * sin(clock * 0.9f + 1f); p.headYaw = if (home) 10f * sway else -16f; p.headPitch = if (home) -4f else -6f; p.headRoll = 5f * sway; p.earSwing = 8f * sin(clock * 1.1f)
            if (home && seat >= 1f) p.squash = 1f + 0.02f * sin(clock * 4f)
            if (s0 < 1f && seat >= 1f && !home) wave = 1.6f
        }
        p.solve(bunny)
        val hi = min(1f, wave * 2f) * (if (seat > 0.6f) 1f else 0f); val w = sin(clock * 11f)
        val inRocket = seat <= 0f; val b = p.body
        fun hand(k: Int, out: FloatArray) { val d = if (k == 0) -1f else 1f
            if (inRocket) p.point(b, d * 0.24f, 0.50f, 0.34f, out) else if (k == 0) p.point(b, -0.44f - 0.03f * sway, 0.44f + 0.05f * sway, 0.14f, out)
            else p.point(b, 0.46f + (0.10f + 0.09f * w) * hi, 0.42f + 0.50f * hi - 0.04f * sway, 0.16f, out) }
        hand(0, p.lh); hand(1, p.rh)
        p.draw(this, bunny, suit = suit)
        put(pack, p.body, 0.3f)
        if (!inRocket && !home || !inRocket && seat < 1f) { System.arraycopy(p.head, 0, m, 0, 16); Matrix.translateM(m, 0, 0f, 0.24f, -0.02f); put(helmet, m, 0f, casts = false).also { it.kind = 4f; it.tint[3] = 0.05f } }
        // ombres : tout le jardin, ou juste les deux amis
        if (near && alt < 900) shadowBox(0f, 1.5f, 0f, 11.5f) else { p.point(p.body, 0f, 0.6f, 0f, o3); if (inRocket) { o3[0] = rocketM[12]; o3[1] = rocketM[13]; o3[2] = rocketM[14] }; shadowBox(o3[0], o3[1], o3[2], 4.2f) }
    }

    // ---- les astres de l'image
    private class Ball { var orb = Orb.SUN; var kind = 0; var at = V3(0.0, 0.0, 0.0); var r = 1.0; var d = 1.0; var spin = 0.0; var twin = false; var sun = V3(0.0, 1.0, 0.0); var heat = 0.0; lateinit var fr: Array<V3> }
    private val pool = Array(28) { Ball() }; private var nBalls = 0; private val order = ArrayList<Ball>()
    private fun ball(o: Orb, at: V3, r: Double, twin: Boolean = false): Ball { val b = pool[nBalls++]; b.orb = o; b.kind = o.kind; b.at = at; b.r = r; b.twin = twin; b.spin = spin[o.ordinal]; b.heat = 0.0; b.d = (at - cam.pos).len; b.sun = if (fam > 0.5) sunRow().unit() else SpaceTrip.sunFrom(at); b.fr = (if (fam > 0.5) row[if (tanH > tanW) 1 else 0] else orbit)[o.ordinal]!!; return b }

    private fun balls(show: Double) {
        nBalls = 0; val tall = tanH > tanW
        for (o in Orb.entries) { val b = ball(o, SpaceTrip.at(o, fam, tall), o.radius * SpaceTrip.R)
            if (o == Orb.MOON && demo == o && going == null) b.sun = b.sun.spin(cam.u, 2 * PI * SpaceTrip.smooth((demoT - 0.5) / 5.6)) // les phases de la Lune
            if (o == Orb.VENUS && demo == o) b.heat = show; if (o == Orb.SUN && demo == o) b.heat = show }
        val here = going ?: stop; val r = SpaceTrip.R
        // Mars a deux petites lunes (agrandies : les vraies seraient invisibles)
        if (here == Stop.MARS || fromStop == Stop.MARS && going != null) { val c = SpaceTrip.at(Orb.MARS, 0.0); val f = orbit[Orb.MARS.ordinal]!!; val whirl = if (demo == Orb.MARS) show else 0.0; moonT += (1 + 7 * whirl) * 0.0055
            for (k in 0..1) { val a = moonT * (if (k == 0) 2.6 else 1.0) + k * 2; val q = if (k == 0) 0.80 else 1.02; val b = ball(Orb.MERCURY, c + (f[0] * cos(a) + f[2] * sin(a)) * (q * r), (if (k == 0) 0.042 else 0.030) * r, true); b.fr = f } }
        if (going == null && demo == Orb.MERCURY && stop == Stop.MERCURY && show > 0) { val b = ball(Orb.EARTH, SpaceTrip.at(Orb.MERCURY, 0.0) + cam.r * ((0.383 + 0.35 + 1.0) * r), r * show, true); b.fr = turned }
        if (going == null && demo == Orb.JUPITER && stop == Stop.JUPITER) { val c = SpaceTrip.at(Orb.JUPITER, 0.0); val v = cam.f * -1.0; val d = (cam.pos - c).len; val z = (Orb.JUPITER.radius + 2) * r; val k0 = (d - z) / d
            for (k in 0 until 11) { val a = SpaceTrip.step(0.0, 0.35, demoT - 0.5 - k * 0.26); if (a <= 0) continue; val pop = a * (1 + 0.35 * sin(a * PI)) * min(1.0, show * 1.4)
                val b = ball(Orb.EARTH, c + v * z + (cam.r * ((k - 5) * 2.02)) * (r * k0), r * k0 * pop.coerceAtLeast(0.01), true); b.fr = turned; b.sun = SpaceTrip.sunFrom(c) } }
        order.clear(); for (i in 0 until nBalls) order.add(pool[i]); order.sortByDescending { it.d }
    }
    private var moonT = 0.0
    /** Une petite Terre qui montre l'Afrique et l'Europe, le nord en haut de l'image. */
    private val turned: Array<V3> get() { val y = (cam.u * 0.94 + cam.r * 0.30).unit(); val s = cam.f * -1.0; val z = (s - y * s.dot(y)).unit().spin(y, -0.3); return arrayOf(y.cross(z), y, z) }

    private val pt = FloatArray(3)
    private fun places() {
        for (o in Orb.entries) { val d = SpaceTrip.at(o, fam, tanH > tanW) - cam.pos; val z = d.dot(cam.f); val i = o.ordinal * 3
            if (z <= 0) { marks[i + 2] = 0f; continue }
            val x = d.dot(cam.r) / z / tanW + shX; val y = d.dot(cam.u) / z / tanH + shY; val q = o.radius * SpaceTrip.R / sqrt(max(1.0, d.dot(d) - (o.radius * SpaceTrip.R).pow(2)))
            marks[i] = (x * 0.5 + 0.5).toFloat(); marks[i + 1] = (0.5 - y * 0.5).toFloat(); marks[i + 2] = (q / tanW * 0.5).toFloat() }
    }

    // ---- dessin du ciel et des astres
    private val f3 = FloatArray(3); private val r3 = FloatArray(3); private val u3 = FloatArray(3); private val m9 = FloatArray(9); private val v4 = FloatArray(4)
    private fun v3(p: ToyProg, n: String, x: Double, y: Double, z: Double) = GLES20.glUniform3f(p.u(n), x.toFloat(), y.toFloat(), z.toFloat())
    private fun rays(p: ToyProg) {
        p.use(); val f = cam.f - cam.u * (shY * tanH) - cam.r * (shX * tanW); val r = cam.r * tanW; val w = cam.u * tanH
        v3(p, "uFwd", f.x, f.y, f.z); v3(p, "uRt", r.x, r.y, r.z); v3(p, "uUpv", w.x, w.y, w.z); GLES20.glUniform1f(p.u("uExpo"), 0.62f); GLES20.glUniform1f(p.u("uPix"), (2 * tanH / bh).toFloat())
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_CUBE_MAP, maps.get(0)); GLES20.glUniform1i(p.u("uNoise"), 0)
    }
    private var starBuf = 0; private var starGen = -1
    override fun backdrop() {
        if (mapGen != gen || maps.get(9) == 0) { hidden = true; return }; hidden = false
        val dark = smooth(80.0, 420.0, alt).toFloat()
        if (dark > 0f) {
            GLES20.glDisable(GLES20.GL_BLEND); rays(extra[3]); GLES20.glUniform1f(extra[3].u("uDim"), dark); GLES20.glColorMask(true, true, true, false); fullTri(); GLES20.glColorMask(true, true, true, true)
            starField(dark)
        }
        GLES20.glEnable(GLES20.GL_BLEND)
        for (b in order) draw(b)
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST); GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_CUBE_MAP, 0); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_CUBE_MAP, 0)
    }
    /** Vrai tant que les surfaces ne sont pas là : l'écran garde son voile. */
    @Volatile var hidden = true; private set

    private val sv = FloatArray(16); private val sm = FloatArray(16)
    private fun starField(dim: Float) {
        if (starGen != gen) { starGen = gen; val id = IntArray(1); GLES20.glGenBuffers(1, id, 0); starBuf = id[0]; val fb = ByteBuffer.allocateDirect(stars.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); fb.put(stars).position(0); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, starBuf); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, stars.size * 4, fb, GLES20.GL_STATIC_DRAW) }
        val c = cam; sv[0] = c.r.x.toFloat(); sv[4] = c.r.y.toFloat(); sv[8] = c.r.z.toFloat(); sv[1] = c.u.x.toFloat(); sv[5] = c.u.y.toFloat(); sv[9] = c.u.z.toFloat(); sv[2] = -c.f.x.toFloat(); sv[6] = -c.f.y.toFloat(); sv[10] = -c.f.z.toFloat(); sv[15] = 1f
        Matrix.multiplyMM(sm, 0, proj, 0, sv, 0)
        val p = extra[4]; p.use(); GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, sm, 0); GLES20.glUniform1f(p.u("uPx"), max(bw, bh) / 1500f); GLES20.glUniform1f(p.u("uTime"), clock); GLES20.glUniform1f(p.u("uDim"), dim * 0.9f)
        for (i in 1..4) GLES20.glDisableVertexAttribArray(i); GLES20.glEnableVertexAttribArray(0); GLES20.glEnableVertexAttribArray(1)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, starBuf); GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, 28, 0); GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, 28, 16)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE, GLES20.GL_ZERO, GLES20.GL_ONE); GLES20.glDrawArrays(GLES20.GL_POINTS, 0, stars.size / 7)
    }

    /** Découpe l'écran au plus juste autour d'une boule de rayon [r] ; faux si elle est hors champ. */
    private fun clip(b: Ball, r: Double): Boolean {
        val d = b.at - cam.pos; val z = d.dot(cam.f); val x = d.dot(cam.r); val y = d.dot(cam.u)
        if (b.d > r * 1.05 && z < -r) return false
        if (z < r * 1.25) { GLES20.glDisable(GLES20.GL_SCISSOR_TEST); return true }
        val k = 1 / (z - r * 0.98 * min(1.0, r / z))
        fun lo(c: Double) = min((c - r) * k, (c - r) / (z + r))
        fun hi(c: Double) = max((c + r) * k, (c + r) / (z + r))
        val x0 = ((lo(x) / tanW + shX) * 0.5 + 0.5) * bw - 3; val x1 = ((hi(x) / tanW + shX) * 0.5 + 0.5) * bw + 3; val y0 = ((lo(y) / tanH + shY) * 0.5 + 0.5) * bh - 3; val y1 = ((hi(y) / tanH + shY) * 0.5 + 0.5) * bh + 3
        val ix = max(0.0, x0).toInt(); val iy = max(0.0, y0).toInt(); val iw = min(bw.toDouble(), x1).toInt() - ix; val ih = min(bh.toDouble(), y1).toInt() - iy
        if (iw <= 0 || ih <= 0) return false
        GLES20.glEnable(GLES20.GL_SCISSOR_TEST); GLES20.glScissor(ix, iy, iw, ih); return true
    }

    private fun draw(b: Ball) {
        // un astre lointain garde au moins la taille d'une étoile brillante
        val pix = 2 * tanH / bh; val r = if (b.twin) b.r else max(b.r, b.d * pix * 1.25)
        if (b.twin && b.r < b.d * pix * 0.3) return
        val sun = b.orb == Orb.SUN && !b.twin; val p = extra[if (sun) 2 else 1]; val o = b.orb
        val wide = if (sun) 9.0 else when (o) { Orb.EARTH -> 1.09; Orb.SATURN -> 2.32; Orb.URANUS -> 2.06; Orb.MERCURY, Orb.MOON -> 1.03; else -> 1.45 }
        if (!clip(b, r * wide)) return
        rays(p); val f = b.fr; for (k in 0..2) { val a = f[k]; m9[k] = a.x.toFloat(); m9[3 + k] = a.y.toFloat(); m9[6 + k] = a.z.toFloat() }
        GLES20.glUniformMatrix3fv(p.u("uObj"), 1, false, m9, 0)
        val rel = cam.pos - b.at; val x = rel.dot(f[0]) / r; val y = rel.dot(f[1]) / r; val z = rel.dot(f[2]) / r; v3(p, "uO", x, y, z)
        val flat = 1 / (1 - (if (b.twin) 0.0 else o.flat)); val h = (b.d - r) / r
        // près du sol, la hauteur seule garde assez de chiffres
        GLES20.glUniform1f(p.u("uC"), (if (flat == 1.0) h * (2 + h) else x * x + z * z + y * y * flat * flat - 1).toFloat())
        if (sun) {
            GLES20.glUniform1f(p.u("uTime"), boil); GLES20.glUniform1f(p.u("uDim"), 1f + 0.26f * b.heat.toFloat())
            val big = smooth(0.004, 0.05, r / b.d); GLES20.glBlendColor(0f, 0f, 0f, (0.75 - 0.52 * big + 0.12 * b.heat).toFloat()); GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_CONSTANT_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA); fullTri(); return
        }
        GLES20.glUniform1f(p.u("uFlat"), flat.toFloat()); v3(p, "uSun", b.sun.dot(f[0]), b.sun.dot(f[1]), b.sun.dot(f[2])); GLES20.glUniform1i(p.u("uKind"), b.kind)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_CUBE_MAP, maps.get(b.kind)); GLES20.glUniform1i(p.u("uMap"), 1)
        val i = o.ordinal; GLES20.glUniform4f(p.u("uSpin"), ((b.spin) % (2 * PI)).toFloat(), ((b.spin + clock * 0.006 + 0.25) % (2 * PI)).toFloat(), (band[i] % 1000.0).toFloat(), b.heat.toFloat())
        GLES20.glUniform4fv(p.u("uAtmo"), 1, AIR, i * 4); GLES20.glUniform1f(p.u("uBump"), BUMP[i])
        when (o) { Orb.SATURN -> GLES20.glUniform4f(p.u("uRing"), 1.2f, 2.28f, 1f, 0f); Orb.URANUS -> GLES20.glUniform4f(p.u("uRing"), 1.6f, 2.03f, 0.55f, 0f); else -> GLES20.glUniform4f(p.u("uRing"), 0f, 0f, 0f, 0f) }
        GLES20.glUniform3f(p.u("uFill"), 0.030f, 0.034f, 0.05f)
        val up = UP; v3(p, "uHome", up.dot(f[0]), up.dot(f[1]), up.dot(f[2])); v3(p, "uEast", f[0].x, f[1].x, f[2].x); v3(p, "uNorth", -f[0].z, -f[1].z, -f[2].z)
        GLES20.glUniform1f(p.u("uR"), SpaceTrip.R.toFloat()); GLES20.glUniform1f(p.u("uAlt"), if (b.twin) 9f else h.toFloat())
        GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE_MINUS_SRC_ALPHA); fullTri()
    }

    // ---- fumée du départ, flammes, nuages traversés, poussières, éclats
    private inner class Puffs {
        val d = FloatArray(70 * 8); var next = 0
        fun add(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, s: Float) { val o = next * 8; next = (next + 1) % 70; d[o] = x; d[o + 1] = y; d[o + 2] = z; d[o + 3] = vx; d[o + 4] = vy; d[o + 5] = vz; d[o + 6] = 1f; d[o + 7] = s }
        fun launch() { for (k in 0 until 40) { val a = k * 2.399f; val v = 1.6f + (k % 5) * 0.55f; add(SpaceGarden.PAD_X + cos(a) * 0.6f, 0.4f, SpaceGarden.PAD_Z + sin(a) * 0.6f, cos(a) * v, 0.25f + (k % 3) * 0.22f, sin(a) * v, 0.55f + (k % 4) * 0.16f) } }
        fun draw(dt: Float) { for (k in 0 until 70) { val o = k * 8; if (d[o + 6] <= 0f) continue; d[o + 6] -= dt / 3.6f; val e = exp(-dt * 0.9f); for (q in 0..2) { d[o + 3 + q] *= e; d[o + q] += d[o + 3 + q] * dt }
            val l = max(0f, d[o + 6]); sprite(d[o], d[o + 1], d[o + 2], d[o + 7] * (1.9f - l), 1f, 0.97f, 0.93f, 0.55f * min(1f, l * 1.6f), 1f) } }
    }
    private val puffs = Puffs(); private var lastClock = 0f
    override fun glow() {
        val dt = (clock - lastClock).coerceIn(0f, 0.05f); lastClock = clock
        if (near && !hidden) clouds()
        if (near && alt < 900) { if (going == Stop.GARDEN && u > 0.93 && u < 0.995 && ((clock * 60).toInt() % 2 == 0)) { val a = clock * 37f; puffs.add(SpaceGarden.PAD_X + cos(a) * 0.7f, 0.35f, SpaceGarden.PAD_Z + sin(a) * 0.7f, cos(a) * 1.8f, 0.3f, sin(a) * 1.8f, 0.6f) }; puffs.draw(dt) }
        if (fire > 0.01) { val f = fire.toFloat()
            for (k in 0 until 16) { val t = k / 15f; val y = -0.12f - t * (2.5f + 0.35f * sin(clock * 31f + k)) * (0.6f + 0.4f * f); val w = 0.05f * sin(clock * 43f + k * 1.7f) * t
                val x = rocketM[0] * w + rocketM[4] * y + rocketM[12]; val yy = rocketM[1] * w + rocketM[5] * y + rocketM[13]; val z = rocketM[2] * w + rocketM[6] * y + rocketM[14]
                sprite(x, yy, z, (0.62f - 0.40f * t) * (0.7f + 0.3f * f), 1f, 0.80f - 0.52f * t, 0.42f - 0.36f * t, (0.80f - 0.55f * t) * f, 2f) } }
        val g = going
        if (g != null && !near) { // poussières d'étoiles qui filent : on sent la vitesse
            val v = smooth(0.10, 0.30, u) * (1 - smooth(0.74, 0.92, u)); if (v > 0.01) { val s = (SpaceTrip.look(g, tanW, tanH).pos - from!!.pos).unit(); toyDir(s, pt); val sx = pt[0]; val sy = pt[1]; val sz = pt[2]
                for (k in 0 until 46) { val a = (frac(k * 0.6180f) - 0.5f) * 40f; val b = (frac(k * 0.4142f) - 0.5f) * 40f; val c = (frac(k * 0.7320f - clock * 0.9f) - 0.5f) * 60f
                    // un repère autour de la direction du vol
                    val hx = if (abs(sy) < 0.9f) 0f else 1f; val hy = 1f - hx; var ax = sy * 0f - sz * hy; var ay = sz * hx; var az = sx * hy - sy * hx; val al = sqrt(ax * ax + ay * ay + az * az); ax /= al; ay /= al; az /= al; val bx = sy * az - sz * ay; val by = sz * ax - sx * az; val bz = sx * ay - sy * ax
                    val x = ax * a + bx * b + sx * c; val y = ay * a + by * b + sy * c; val z = az * a + bz * b + sz * c; if (z > -3f) continue
                    val fade = (1f - abs(c) / 30f) * v.toFloat() * 0.5f; soft.quad(x, y, z, sx * 1.5f, sy * 1.5f, sz * 1.5f, up[0] * 0.03f + right[0] * 0.03f * abs(sy), up[1] * 0.03f + right[1] * 0.03f * abs(sy), up[2] * 0.03f, 0f, 1f, 0f, 0f, 0f, 1f, 1f, 0.75f, 0.85f, 1f, fade, 2f) } } }
        if (g == null && !near) sparks()
        drawFx()
    }
    private fun frac(x: Float) = x - kotlin.math.floor(x)
    /** Un point lointain, ramené devant nous dans la même direction. */
    private fun far(p: V3, s: Double): Float { val d = p - cam.pos; val z = d.dot(cam.f); if (z <= 0) return 0f; val k = 60.0 / z; pt[0] = (d.dot(cam.r) * k).toFloat(); pt[1] = (d.dot(cam.u) * k).toFloat(); pt[2] = -60f; return (s * k).toFloat() }
    private fun sparks() {
        val r = SpaceTrip.R
        if (stop == Stop.EARTH) { // « c'est chez nous » : une lueur au-dessus du jardin
            val on = if (demo == Orb.EARTH) 1f else 0.45f; val b = 0.5f + 0.5f * sin(clock * 3.2f); if (UP.dot(cam.f) < -0.1) { val s = far(UP * 20.0, r * 0.10); sprite(pt[0], pt[1], pt[2] + 1f, s * (0.9f + 0.4f * b), 1f, 0.78f, 0.30f, on, 2f); sprite(pt[0], pt[1], pt[2] + 1f, s * (1.2f + 0.9f * b * on), 1f, 0.95f, 0.75f, on, 3f, clock * 0.4f) } }
        if (demo == Orb.SATURN && stop == Stop.SATURN) { val f = orbit[Orb.SATURN.ordinal]!!; val c = SpaceTrip.at(Orb.SATURN, 0.0)
            for (k in 0 until 60) { val a = k * 2.399 + clock * 0.12; val q = 1.55 + 0.68 * frac(k * 0.618f); val tw = max(0f, sin(clock * 3.1f + k * 1.9f)); val e = min(1f, demoT) * min(1f, 4.5f - demoT); if (tw < 0.05f) continue
                val p = c + (f[0] * cos(a) + f[2] * sin(a)) * (q * 9.45 * r); if ((p - c).dot(cam.f) > 0 && ((p - c) - cam.f * (p - c).dot(cam.f)).len < 9.3 * r) continue
                val s = far(p, r * 9.45 * 0.10); sprite(pt[0], pt[1], pt[2], s * (0.5f + 0.8f * tw), 0.9f, 0.96f, 1f, tw * e, 3f, k.toFloat()) } }
    }
    private fun clouds() {
        if (alt > 1500) return; val e = cam.pos; val fade = (1 - smooth(500.0, 1400.0, alt)).toFloat()
        for (k in 0 until 30) { val a = k * 2.399; val far = k < 18; val rad = if (far) 150.0 + 26.0 * k else 14.0 + 13.0 * (k - 18); val drift = clock * 0.6
            val x = cos(a) * rad + drift; val z = (if (far) -abs(sin(a)) * rad - 60 else sin(a) * rad) + 20; val y = (if (far) 34.0 + (k * 37 % 60) else 95.0 + (k * 53 % 130)); val s = if (far) 13f + (k * 7 % 9) else 11f + (k * 5 % 12)
            for (q in 0 until 5) { val ox = (q - 2) * s * 0.62f; val oy = s * 0.30f * (1f - abs(q - 2) * 0.42f); val px = x + ox; val py = y + oy; val pz = z + (q % 2) * s * 0.3
                val d = sqrt((px - e.x).pow(2) + (py - e.y).pow(2) + (pz - e.z).pow(2)).toFloat(); val al = 0.62f * fade * ((d - 5f) / (s * 1.1f)).coerceIn(0f, 1f); if (al <= 0.01f) continue
                sprite(px.toFloat(), py.toFloat(), pz.toFloat(), s * (1.05f - abs(q - 2) * 0.17f), 1f, 1f, 1f, al, 1f) } }
    }

    init { load() }                                     // en dernier : le fil de construction lit les champs ci-dessus

    private companion object {
        val UP = V3(0.0, 1.0, 0.0)
        const val TILE = 128
        /** Vitesse de rotation de chaque astre, à l'œil (radians par seconde). */
        val TURN = doubleArrayOf(0.0, 0.006, -0.008, 0.0, 0.0, 0.02, 0.045, 0.04, 0.03, 0.03)
        val BUMP = floatArrayOf(0f, 0.030f, 0f, 0.012f, 0.030f, 0.024f, 0f, 0f, 0f, 0f)
        val AIR = floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0.86f, 0.5f, 0.9f, 0.3f, 0.6f, 1f, 1f, 0f, 0f, 0f, 0f, 1f, 0.62f, 0.38f, 0.45f, 1f, 0.85f, 0.62f, 0.5f, 1f, 0.9f, 0.65f, 0.5f, 0.6f, 0.95f, 1f, 0.8f, 0.25f, 0.5f, 1f, 0.9f)
        val SIZES = listOf(0 to 512, 3 to 768, 4 to 512, 1 to 384, 2 to 256, 5 to 512, 6 to 512, 7 to 256, 8 to 128, 9 to 256)
        val FACES = floatArrayOf(0f, 0f, -1f, 0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, -1f, 0f, -1f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, -1f, 0f, -1f, 0f, 1f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 1f, -1f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, -1f)
    }
}
