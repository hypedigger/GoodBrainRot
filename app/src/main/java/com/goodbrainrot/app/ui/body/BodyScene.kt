package com.goodbrainrot.app.ui.body

import android.opengl.GLES20
import android.opengl.Matrix
import com.goodbrainrot.app.audio.BODY_SOUNDS_NEW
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Le voyage en images : un seul long couloir vivant ([BodyShaders]) que le sous-marin descend derrière sa bouchée de pomme.
 * L'enfant conduit du doigt, touche ce qu'il veut ; chaque lieu répond à sa façon ([act]).
 */
internal class BodyScene : ToyScene("Body") {
    private val todo = ConcurrentLinkedQueue<() -> Unit>()

    // ---- ce que l'écran lit
    @Volatile var stop = Place.MOUTH; private set
    @Volatile var going: Place? = null; private set
    @Volatile var landed = 0; private set
    /** Distance parcourue (pour le petit plan du corps). */
    @Volatile var s = Place.MOUTH.s; private set
    /** Comptes de choses qui s'entendent : battements forts, bouchées croquées, étincelles. */
    @Volatile var beats = 0; private set
    @Volatile var chews = 0; private set
    @Volatile var lubs = 0; private set
    @Volatile var dubs = 0; private set
    /** Bouchées croquées depuis la pomme entière. */
    @Volatile var mouthful = 0; private set
    /** L'air des poumons après un toucher : il entre (> 0) ou il sort (< 0), et à quel point. */
    @Volatile var air = 0f; private set
    @Volatile var hidden = true; private set
    /** Globules : x, y (fractions de l'écran), rayon (en largeurs), pour le doigt. Puis le sujet du lieu. */
    val marks = FloatArray(CELLS * 3); val subject = FloatArray(2)

    // ---- ce que l'écran demande
    fun go(to: Place) = todo.add { depart(to) }
    fun hurry() = todo.add { if (going != null) quick = 2.4f }
    /** L'enfant a touché le lieu : il montre ce qu'il fait. */
    fun act() = todo.add { if (going == null) { act = 0f; if (stop == Place.MOUTH) bite(); if (BODY_SOUNDS_NEW && stop == Place.HEART) wake() } }
    fun poke(k: Int) = todo.add { laugh[k] = 1f }
    @Volatile var held = false
    fun drag(dx: Float, dy: Float) = todo.add { aimX = (aimX + dx * 2.4f).coerceIn(-1f, 1f); aimY = (aimY - dy * 2.4f).coerceIn(-1f, 1f) }
    @Volatile var offX = 0f; @Volatile var offY = 0.1f
    fun startAt(p: Place) { stop = p; s = p.s; turn = 1f; if (p != Place.MOUTH) chewed = 3 }

    // ---- état
    private var u = 0f; private var quick = 1f; private var from = 0f; private var act = 99f
    private var aimX = 0f; private var aimY = 0f; private var x = 0f; private var y = 0f; private var turn = 1f; private var roll = 0f; private var speed = 0f; private var spin = 0f
    private var beatT = 0f; private var beatN = -1; private var breathT = 0f; private var flow = 0f; private var jaw = 0f; private var jawT = 9f; private var chewed = 0; private var mix = 0f
    private val laugh = FloatArray(CELLS)
    private var pulse = 0f; private var breath = 0f; private var spark = 0f; private var wave = 0f; private var churn = 0f

    private fun depart(to: Place) {
        if (going != null || to == stop) return
        if (stop == Place.MOUTH) chewed = 3
        going = to; from = s; u = 0f; quick = 1f; act = 99f; aimX = 0f; aimY = 0f
    }
    private fun bite() { if (jawT > 0.42f) { jawT = 0f; if (chewed < 3) chewed++; mouthful++; chews++ } }
    /** Le cœur touché bat tout de suite : au repos il est immobile, passer au battement suivant ne se voit pas. */
    private fun wake() { if (frac(beatT) > 0.58f) beatT = floor(beatT) + 1f }

    // ---- maillages
    private lateinit var sub: SMesh; private lateinit var screw: SMesh; private lateinit var dome: SMesh; private lateinit var apple: Array<SMesh>; private lateinit var mush: Array<SMesh>; private lateinit var brain: SMesh; private var ideas = FloatArray(0); private lateinit var up1: SMesh; private lateinit var low1: SMesh
    private lateinit var tongue: SMesh; private lateinit var drop: SMesh; private lateinit var cell: SMesh; private lateinit var eyes: SMesh; private lateinit var smile: SMesh; private lateinit var heart: SMesh; private lateinit var pipe: SMesh; private lateinit var leaf: SMesh; private lateinit var ball: SMesh
    private lateinit var bunny: ToyAnimal
    override fun build() {
        sub = BodyToys.sub(); screw = BodyToys.screw(); dome = BodyToys.dome(); apple = Array(3) { BodyToys.bite(it + 1) }; up1 = BodyToys.teeth(true); low1 = BodyToys.teeth(false); tongue = BodyToys.tongue(); drop = BodyToys.drop()
        cell = BodyToys.cell(); eyes = BodyToys.cellEyes(); smile = BodyToys.cellSmile(); heart = BodyToys.heart(); pipe = BodyToys.pipe(); leaf = BodyToys.leaf(); ball = BodyToys.ball(); mush = Array(2) { BodyToys.mush(it + 1) }; brain = BodyToys.brain(); ideas = BodyToys.thoughts(THREADS, KNOTS); bunny = ToyAnimal(AnimalLook(0xF6DDBB, 0xFFF6E8, Ears.LONG, shirt = 0xFFC23D))
    }
    override val sources get() = listOf(BodyShaders.WALL_VS to BodyShaders.WALL_FS)

    // ---- repères le long du chemin
    private val f = FloatArray(12); private val m = FloatArray(16); private val n = FloatArray(16); private val pt = FloatArray(3); private val zone = FloatArray(9)
    /** Repère du chemin en [at], décalé de ([dx], [dy]) : +x à droite, +y en haut, +z vers l'arrière (vers nous). */
    private fun place(at: Float, dx: Float, dy: Float, out: FloatArray, size: Float = 1f) {
        BodyTrip.frame(at, f)
        for (k in 0..2) { out[k] = f[9 + k] * size; out[4 + k] = f[6 + k] * size; out[8 + k] = -f[3 + k] * size; out[12 + k] = f[k] + f[9 + k] * dx + f[6 + k] * dy }
        out[3] = 0f; out[7] = 0f; out[11] = 0f; out[15] = 1f
    }
    /** Le sous-marin dans [subM] : à ([dx], [dy]) du chemin, puis ramené vers l'œil de [near] (il garde la même place à l'écran). */
    private fun park(back: Float, dx: Float, dy: Float, size: Float, near: Float) {
        place(s, 0f, 0f, subM, size * near); BodyTrip.frame(s, f)
        // à l'arrêt, la place se compte depuis le centre de l'image et non depuis le chemin : le regard peut être tourné vers l'organe
        val cx = look[0] - camP[0]; val cy = look[1] - camP[1]; val cz = look[2] - camP[2]; val l = back / sqrt(cx * cx + cy * cy + cz * cz).coerceAtLeast(1e-3f)
        for (k in 0..2) { val road = f[k]; val gaze = camP[k] + (if (k == 0) cx else if (k == 1) cy else cz) * l; val c = road + (gaze - road) * turn; val p = c + f[9 + k] * dx + f[6 + k] * dy; subM[12 + k] = camP[k] + (p - camP[k]) * near }
    }
    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    private fun frac(x: Float) = x - floor(x)
    private val subM = FloatArray(16); private val lamp = FloatArray(3); private val shade = FloatArray(3); private val camP = FloatArray(3); private val look = FloatArray(3); private val organ = FloatArray(3); private var aimed = Place.MOUTH; private var parkX = 0f; private var parkY = 0f
    private val pose = Pose(); private val seat = FloatArray(16)
    private var tanW = 0.2f; private var tanH = 0.4f

    override fun frame(dt: Float) {
        while (true) (todo.poll() ?: break)()
        tanH = tan(23f * PI.toFloat() / 180f); tanW = tanH * viewW / max(1, viewH); val tall = tanH > tanW
        // ---- temps
        act += dt; val g = going; val before = s
        if (g != null) { u = min(1f, u + dt * quick / BodyTrip.seconds(from, g.s)); s = BodyTrip.ride(from, g.s, u) }
        speed += ((s - before) / max(dt, 1e-3f) - speed) * min(1f, dt * 5f)
        val excited = if (stop == Place.HEART && g == null) max(0f, 1f - act / 5f) else 0f
        val wasT = beatT; beatT += dt * (0.95f + 0.9f * excited); if (BodyTrip.struck(wasT, beatT, BodyTrip.LUB)) lubs++; if (BodyTrip.struck(wasT, beatT, BodyTrip.DUB)) dubs++; val bn = floor(beatT).toInt(); if (bn != beatN) { beatN = bn; beats++ }
        pulse = BodyTrip.beat(beatT); val deepB = if (stop == Place.LUNGS && g == null) max(0f, 1f - act / 4.5f) else 0f
        breathT += dt * (1.25f + 0.5f * deepB); breath = (0.5f + 0.5f * sin(breathT)) * (0.65f + 0.6f * deepB); air = cos(breathT) * min(1f, 1.6f * deepB)
        spark += ((if (stop == Place.BRAIN && g == null && act < 3.4f) 1f else 0f) - spark) * min(1f, dt * 4f)
        churn += ((if (stop == Place.STOMACH && g == null && act < 3.5f) 1f else 0f) - churn) * min(1f, dt * 3f); mix += dt * (0.7f + 2.6f * churn)
        flow += dt * (0.9f + 3.4f * pulse)
        // la vague de l'œsophage : elle passe au repos, elle pousse la bouchée en route
        wave = if (g == null && stop == Place.THROAT) s + 1f + 21f * frac(clock * 0.24f + (if (act < 3f) act * 0.25f else 0f)) else s + 12f
        jawT += dt; jaw = if (jawT < 0.42f) sin(jawT / 0.42f * PI.toFloat()) else 0f
        for (k in 0 until CELLS) laugh[k] = max(0f, laugh[k] - dt / 1.6f)

        // ---- caméra, derrière et un peu au-dessus
        val back = if (tall) 9.4f else 7.2f; val cs = s - back; val cr = BodyTrip.radius(cs)
        val lx = x - parkX; val ly = y - parkY; place(cs, lx * 0.35f, min(0.9f, 0.26f * cr) + ly * 0.35f, m); for (k in 0..2) camP[k] = m[12 + k]
        BodyTrip.frame(s + 4f, f); look[0] = f[0] + f[9] * lx * 0.3f; look[1] = f[1] + f[7] * ly * 0.3f; look[2] = f[2]
        // à l'arrêt, l'organe est au milieu : le regard glisse vers lui, à la même distance pour ne pas faire de saut
        if (g == null) aimed = stop else if (u > 0.5f) aimed = g
        when (aimed) { Place.MOUTH -> place(Place.MOUTH.s + 1.4f, 0f, 0f, m); Place.HEART -> place(BodyTrip.HEART_S, 1.35f, -1.7f, m); Place.BRAIN -> place(BodyTrip.BRAIN_S, 0f, -0.2f, m); else -> place(aimed.s + 8f, 0f, 0f, m) }; for (k in 0..2) organ[k] = m[12 + k]
        val gaze = turn * turn * (3f - 2f * turn); if (gaze > 0.001f) { var a = 0f; var b = 0f; for (k in 0..2) { a += (look[k] - camP[k]).pow(2); b += (m[12 + k] - camP[k]).pow(2) }; val r = sqrt(a / b.coerceAtLeast(1e-4f)); for (k in 0..2) look[k] += (camP[k] + (m[12 + k] - camP[k]) * r - look[k]) * gaze }
        camera(camP[0], camP[1], camP[2], look[0], look[1], look[2], 46f, 0.25f, 130f, -offY, -offX)

        // ---- le sous-marin
        val rest = if (g == null) 1f else 1f - smooth(0f, 0.14f, u) * (1f - smooth(0.86f, 1f, u)); turn += (rest - turn) * min(1f, dt * 4f)
        val room = max(0.25f, BodyTrip.radius(s) - 1.5f) * 0.55f; val hw = tanW * back; val hh = tanH * back
        val near = 1f - 0.56f * turn; val wide = room + (hw - room).coerceAtLeast(0f) * turn; val high = room + (hh - room).coerceAtLeast(0f) * turn; val restX = if (tall) -0.60f * hw else -0.62f * hw; val restY = if (tall) -0.66f * hh else -0.34f * hh
        val tx = restX * turn + aimX * min(wide, hw * 0.55f); val ty = restY * turn + aimY * min(high, hh * 0.4f)
        parkX = restX * turn; parkY = restY * turn; val ox = x; val k3 = min(1f, dt * 3.2f); x += (tx - x) * k3; y += (ty - y) * k3
        if (!held && g != null) { val e = exp(-dt * 0.8f); aimX *= e; aimY *= e }
        roll += ((x - ox) / max(dt, 1e-3f) * -9f - roll) * min(1f, dt * 4f)
        val size = (0.82f - (if (tall) 0.34f else 0.20f) * turn) * (1f - 0.30f * BodyTrip.bell(s, 174f, 187f, 2f)); val bob = 0.10f * sin(clock * 1.7f)
        // [near] : la même image, plus près de l'œil ; ainsi il reste loin des parois, même dans l'œsophage
        park(back, x, y + bob * turn, size, near)
        Matrix.rotateM(subM, 0, -128f * turn - 1.6f * roll * (1f - turn), 0f, 1f, 0f); Matrix.rotateM(subM, 0, roll.coerceIn(-28f, 28f) + 3f * sin(clock * 1.1f), 0f, 0f, 1f); Matrix.rotateM(subM, 0, 4f * sin(clock * 1.3f), 1f, 0f, 0f)
        put(sub, subM, 0.3f)
        spin += dt * (220f + 210f * abs(speed)); System.arraycopy(subM, 0, m, 0, 16); Matrix.translateM(m, 0, 0f, 0f, 1.33f); Matrix.rotateM(m, 0, spin % 360f, 0f, 0f, 1f); put(screw, m, 0.4f)
        System.arraycopy(subM, 0, m, 0, 16); Matrix.translateM(m, 0, 0f, 0.64f, -0.32f); put(dome, m, 0f, casts = false).also { it.kind = 4f; it.tint[3] = 0.05f }
        val p = pose; System.arraycopy(subM, 0, seat, 0, 16); Matrix.translateM(seat, 0, 0f, 0.17f, -0.30f); Matrix.rotateM(seat, 0, 180f, 0f, 1f, 0f)
        p.base = seat; p.size = 0.60f; p.legs = false; p.happy = act < 1.6f; p.blink = if (clock % 3.9f < 0.13f) 0.1f else 1f; p.sing = 0f; p.headYaw = 18f * sin(clock * 0.7f) * turn + 26f * turn; p.headPitch = -4f; p.headRoll = 5f * sin(clock * 1.2f); p.earSwing = 6f * sin(clock * 1.4f) + min(24f, 2.4f * abs(speed))
        p.solve(bunny); val w = sin(clock * 11f); val hi = if (act < 1.6f) 1f else 0f
        p.point(p.body, -0.24f, 0.50f, 0.36f, p.lh); p.point(p.body, 0.24f + 0.12f * hi, 0.50f + (0.36f + 0.05f * w) * hi, 0.36f - 0.10f * hi, p.rh); p.draw(this, bunny)

        val at = subM; place(s, x * (1f - 0.7f * turn), y * (1f - 0.7f * turn), m); lamp[0] = m[12]; lamp[1] = m[13] + 0.3f; lamp[2] = m[14] - 3.2f; for (k in 0..2) shade[k] = at[12 + k]
        lights(); if (turn < 0.5f) shadowBox(at[12], at[13], at[14], 3.6f) else shadowBox(organ[0], organ[1], organ[2], if (aimed == Place.HEART) 7f else 4.6f) // garé, c'est l'organe qui porte les ombres
        mouth(); food(tall); chest(); mind(); cells(tall); air()
        // le sujet du lieu, pour le cercle « touche-moi »
        when (stop) { Place.HEART -> place(BodyTrip.HEART_S, 1.35f, -3.4f, m); Place.BRAIN -> place(BodyTrip.BRAIN_S, 0f, 0f, m); Place.MOUTH -> place(s + 1.4f, 0f, 0f, m); else -> place(s + 8f, 0f, 0f, m) }; if (!project(vp, m[12], m[13], m[14], subject)) { subject[0] = 0.5f; subject[1] = 0.5f }
        if (g != null && u >= 1f) { stop = g; going = null; act = 99f; aimX = 0f; aimY = 0f; if (g == Place.MOUTH) { chewed = 0; mouthful = 0 }; landed++ }
    }

    private fun lights() {
        val l = light; BodyTrip.zones(s + 6f, zone); var t = 0f; val hi = FloatArray(3); val lo = FloatArray(3)
        for (i in 0..8) { t += zone[i]; for (k in 0..2) { hi[k] += zone[i] * HI[i * 3 + k]; lo[k] += zone[i] * LO[i * 3 + k] } }
        for (k in 0..2) { hi[k] /= t; lo[k] /= t; val d = lo[k] + (hi[k] - lo[k]) * 0.72f; l.fog[k] = d * d * 1.5f + 0.05f; l.sky[k] = 0.34f + 0.42f * hi[k]; l.ground[k] = 0.10f + 0.40f * hi[k] * hi[k]; l.rim[k] = 0.20f + 0.75f * hi[k] }
        l.set(l.keyDir, -0.42f, 0.70f, 0.62f); l.set(l.keyCol, 2.25f, 2.05f, 1.90f); l.fogStart = 9f; l.fogK = 0.045f - 0.02f * zone[5] / t - 0.025f * zone[8] / t; l.expo = 0.62f
        l.grade[0] = 0.8f; l.grade[1] = 0.22f; l.grade[2] = 1.06f; l.focusNear = 4.2f - 2.4f * turn; l.blurNear = 0.42f; l.focusFar = 26f; l.blurFar = 0.05f; l.balls.fill(0f)
    }

    // ---- la bouche : dents, langue, luette
    private fun mouth() {
        if (s > 34f) return
        val open = 3.15f + 0.05f * sin(clock * 1.2f) - 1.35f * jaw
        place(6f, 0f, open, m); put(up1, m, 0.35f); place(6f, 0f, -open, m); put(low1, m, 0.35f)
        place(12.5f, 0f, -3.5f + 0.12f * sin(clock * 0.9f) + 0.5f * jaw, m); Matrix.rotateM(m, 0, 5f + 2f * sin(clock * 0.9f), 1f, 0f, 0f); put(tongue, m, 0.7f)
        place(16.5f, 0f, 3.1f, m); Matrix.rotateM(m, 0, 8f * sin(clock * 2.1f) + 14f * jaw, 1f, 0f, 0.4f); put(drop, m, 0.7f)
    }

    // ---- la bouchée de pomme : un gros morceau, des petits, puis des gouttes d'or
    private fun food(tall: Boolean) {
        val soft = smooth(47f, 55f, s)
        val r = BodyTrip.radius(s + 7f)
        if (s < 86f) { // les morceaux
            val count = if (soft > 0.01f) 18 else intArrayOf(1, 3, 6, 10)[chewed]; val big = floatArrayOf(1.50f, 1.02f, 0.78f, 0.62f)[chewed] * (1f - smooth(66f, 80f, s)); if (big < 0.02f) return
            val inMouth = 1f - smooth(5f, 12f, s); val belly = smooth(46f, 56f, s)
            for (k in 0 until count) {
                val a = k * 2.399f + mix * 0.55f * belly + clock * 0.25f * (1f - inMouth); val q = if (count == 1) 0f else sqrt((k + 0.5f) / count)
                val spread = (0.95f + 0.25f * chewed) * inMouth + (1f - inMouth) * (0.75f + (min(r - 1.6f, if (tall) 2.5f else 4.2f) - 0.75f).coerceAtLeast(0f) * belly)
                val ds = 1.4f * inMouth + (1f - inMouth) * (7f + (frac(k * 0.618f) - 0.5f) * (7f - 2f * belly) + (if (belly > 0f) sin(mix * 0.7f + k) * belly else 0f))
                val sx = cos(a) * q * spread; val sy = sin(a) * q * spread * (if (inMouth > 0.5f) 0.62f else 1f) + 0.10f * sin(clock * 1.5f + k)
                val sz = big * (0.85f + 0.3f * frac(k * 0.37f)); place(s + ds, sx * (1f - 0.5f * jaw), sy, m)
                // dans l'estomac, chaque bouchée fond en petites noix de compote, toutes molles
                if (soft > 0.01f) { val c = k % 6; val j = k / 6; val a2 = c * 2.399f + mix * 0.40f; val q2 = sqrt((c + 0.5f) / 6f) * spread; val b2 = j * 2.1f + c + mix * 0.9f; val e = floatArrayOf(0.44f, 0.36f, 0.30f)[j] * (0.85f + 0.4f * frac(c * 0.37f)) * soft; val o = if (j == 0) 0f else 0.40f
                    place(s + 7f + (frac(c * 0.618f) - 0.5f) * 4f + 0.12f * j, cos(a2) * q2 + o * cos(b2), sin(a2) * q2 + o * 0.7f * sin(b2) + 0.10f * sin(clock * 1.3f + c), n); val w = 0.10f + 0.16f * churn; val z = sin(mix * 3.1f + k * 1.7f); Matrix.rotateM(n, 0, 24f * sin(mix * 0.8f + k), 0.2f, 0.3f, 1f); Matrix.scaleM(n, 0, e * (1.15f + w * z), e * (0.95f - w * z), e); put(mush[k % 2], n, 0.8f, casts = false) }
                val whole = sz * (1f - soft); if (whole < 0.03f || k >= 10) continue; Matrix.scaleM(m, 0, whole, whole, whole)
                Matrix.rotateM(m, 0, (if (count == 1) 22f * sin(clock * 0.6f) - 8f else 46f * (frac(k * 0.618f) * 2f - 1f) + 12f * sin(clock * 0.8f + k)) + clock * 14f * (1f - inMouth), 0.3f, 1f, 0.25f); Matrix.rotateM(m, 0, if (count == 1) -30f else -22f + 30f * (k % 3 - 1), 1f, 0f, 0.15f)
                put(apple[k % 3], m, 0.30f)
            }
        }
        // les gouttes d'or : le meilleur de la pomme
        val gut = BodyTrip.bell(s, 72f, 122f, 6f); val head = smooth(250f, 260f, s) * (1f - smooth(266f, 272f, s)); val busy = if (g0(Place.INTESTINE)) max(0f, 1f - act / 3.5f) else 0f
        for (k in 0 until 22) {
            val h1 = frac(k * 0.618f); val h2 = frac(k * 0.414f); val t = frac(clock * 0.16f + mix * 0.10f * busy + h1); val a = k * 2.399f; var ds = 1.5f + 16f * h2
            if (gut > 0.01f || head > 0.01f) { val z = max(gut, head); val rr = BodyTrip.radius(s + ds) - 0.35f; val d = 0.35f + (rr - 0.35f) * t.pow(1.6f); val e = min(1f, t * 6f) * (1f - smooth(0.93f, 1f, t)); drop(s + ds, cos(a) * d, sin(a) * d, 0.17f * z * e * (1f + 0.4f * busy)); if (t > 0.90f) star(s + ds, cos(a) * rr, sin(a) * rr, (t - 0.90f) * 10f, z) }
            if (k < 7) { val z = smooth(118f, 126f, s) * (1f - BodyTrip.bell(s, 146f, 178f, 4f)) * (1f - head) * (1f - smooth(262f, 270f, s)); if (z > 0.01f) { ds = 2f + 13f * h2; val d = 0.35f * BodyTrip.radius(s + ds); drop(s + ds + sin(clock + k), cos(a + clock * 0.2f) * d, sin(a + clock * 0.2f) * d, 0.16f * z) } }
        }
    }
    private fun g0(p: Place) = stop == p && going == null
    private fun drop(at: Float, dx: Float, dy: Float, r: Float) { if (r < 0.01f) return; place(at, dx, dy, m, r); put(ball, m, 0.6f, casts = false).also { it.tint[0] = 1f; it.tint[1] = 0.80f; it.tint[2] = 0.25f; it.glow = 0.22f }; if (lit < LIT) { val o = lit++ * 5; glows[o] = m[12]; glows[o + 1] = m[13]; glows[o + 2] = m[14]; glows[o + 3] = r * 3.4f; glows[o + 4] = 0f } }
    private fun star(at: Float, dx: Float, dy: Float, t: Float, z: Float) { if (lit >= LIT) return; place(at, dx, dy, m); val o = lit++ * 5; glows[o] = m[12]; glows[o + 1] = m[13]; glows[o + 2] = m[14]; glows[o + 3] = 0.9f * sin(t * PI.toFloat()) * z; glows[o + 4] = 1f }
    private val glows = FloatArray(LIT * 5); private var lit = 0

    // ---- la poitrine et le cœur, puis la porte qui s'ouvre à chaque battement
    private fun chest() {
        if (s > 128f && s < 184f) {
            place(BodyTrip.HEART_S, 0f, 0f, m); System.arraycopy(m, 0, n, 0, 16); put(pipe, n, 0.4f).also { it.twoSided = true }
            Matrix.translateM(m, 0, 1.3f, -3.6f, -1.2f); val q = 1f - 0.085f * pulse; Matrix.scaleM(m, 0, 1.12f * q, 1.12f * (1f - 0.05f * pulse), 1.12f * q); put(heart, m, 0.5f)
        }
        if (s > 168f && s < 212f) { val open = max(pulse, smooth(16f, 7f, BodyTrip.VALVE - s)); val r = 4.0f
            for (k in 0..2) { place(BodyTrip.VALVE, 0f, 0f, m); Matrix.rotateM(m, 0, k * 120f + 60f, 0f, 0f, 1f); Matrix.translateM(m, 0, 0f, r, 0f); Matrix.rotateM(m, 0, -12f - 66f * open, 1f, 0f, 0f); Matrix.scaleM(m, 0, 2.55f, 2.05f, 2f); put(leaf, m, 0.8f).also { it.twoSided = true } } }
    }

    // ---- la tête : le cerveau entier, ses deux moitiés roses ; les idées courent sur ses plis
    private fun mind() {
        if (s < 236f) return
        place(BodyTrip.BRAIN_S, 0f, 0.35f + 0.10f * sin(clock * 0.9f), n); Matrix.rotateM(n, 0, 15f * sin(clock * 0.42f), 0f, 1f, 0f); Matrix.rotateM(n, 0, 20f + 3f * sin(clock * 0.6f), 1f, 0f, 0f)
        val k0 = (if (tanH > tanW) 2.15f else 2.75f) * (1f + 0.012f * sin(clock * 1.6f) + 0.03f * spark * sin(clock * 7f)); Matrix.scaleM(n, 0, k0, k0, k0); put(brain, n, 0.6f).also { it.glow = 0.04f + 0.10f * spark * (0.6f + 0.4f * sin(clock * 6f)) }
        for (t in 0 until THREADS) for (q in 0 until (if (spark > 0.05f) 5 else 1)) {
            val u = frac(clock * (0.16f + 0.26f * spark) + t * 0.381f + q * 0.2f) * (KNOTS - 1); val i = u.toInt().coerceAtMost(KNOTS - 2); val e = u - i; val a = (t * KNOTS + i) * 3; val fade = sin(u / (KNOTS - 1) * PI.toFloat())
            for (k in 0..2) seat[k] = ideas[a + k] + (ideas[a + 3 + k] - ideas[a + k]) * e; seat[3] = 1f; Matrix.multiplyMV(seat, 4, n, 0, seat, 0)
            spot(seat[4], seat[5], seat[6], (0.30f + 0.12f * spark) * fade, false); if (spark > 0.05f) spot(seat[4], seat[5], seat[6], 0.75f * spark * fade * (0.5f + 0.5f * sin(clock * 11f + t * 2f + q * 3f)), true)
        }
    }
    private fun spot(px: Float, py: Float, pz: Float, r: Float, star: Boolean) { if (lit >= LIT || r < 0.02f) return; val o = lit++ * 5; glows[o] = px; glows[o + 1] = py; glows[o + 2] = pz; glows[o + 3] = r; glows[o + 4] = if (star) 1f else 0f }

    // ---- les globules rigolos
    private fun cells(tall: Boolean) {
        val span = 38f
        for (k in 0 until CELLS) {
            val g = k * span / CELLS * 1.0f + flow; val ds = g - floor((g + 6f) / span) * span; val at = s + ds - 0f; val i = k * 3; marks[i + 2] = 0f
            // de vrais tours de couloir : la place dépend du tour, pour ne pas revoir deux fois le même
            val turnN = floor((g + 6f) / span); val h = frac(sin(k * 12.9898f + turnN * 4.1f) * 43758.547f)
            val z = max(BodyTrip.bell(at, 124f, 151f, 1.5f), BodyTrip.bell(at, 186f, 271f, 2.5f)) * smooth(-3.6f, -1.8f, ds) * (1f - smooth(span - 12f, span - 7f, ds)); if (z < 0.02f) continue
            val a = k * 2.399f + 0.25f * sin(clock * 0.5f + k); val r = BodyTrip.radius(at) - 0.9f; var d = r * (0.50f + 0.42f * h); if (ds < 3f) d = max(d, min(r, 2.0f))
            val sc = (0.50f + 0.24f * h) * z; val l = laugh[k]; val hop = sin(l * PI.toFloat())
            val px = cos(a) * d; var py = sin(a) * d + 0.14f * sin(clock * 1.9f + k * 1.7f); py += 0.35f * hop
            place(at, px, py, m, sc * (1f + 0.18f * hop))
            // la face vers nous, en se dandinant
            val yaw = Math.toDegrees(kotlin.math.atan2((camP[0] - m[12]).toDouble(), (camP[2] - m[14]).toDouble())).toFloat(); Matrix.rotateM(m, 0, yaw * 0.8f + 22f * sin(clock * 0.8f + k) + 360f * smooth(0f, 1f, 1f - l) * (if (l > 0f) 1f else 0f), 0f, 1f, 0f); Matrix.rotateM(m, 0, 16f * sin(clock * 1.1f + k * 2.3f), 0f, 0f, 1f)
            val fr = BodyTrip.fresh(at); put(cell, m, 0.55f, casts = false).also { it.tint[0] = 0.76f + 0.24f * fr; it.tint[1] = 0.62f + 0.38f * fr; it.tint[2] = 0.95f }
            System.arraycopy(m, 0, n, 0, 16); Matrix.translateM(n, 0, 0f, 0.14f, 0f); val bl = if ((clock + k * 0.7f) % 3.4f < 0.12f) 0.12f else 1f; Matrix.scaleM(n, 0, 1f + 0.12f * hop, bl * (1f + 0.12f * hop), 1f); put(eyes, n, 0f, casts = false)
            System.arraycopy(m, 0, n, 0, 16); Matrix.translateM(n, 0, 0f, -0.21f, 0.24f); Matrix.scaleM(n, 0, 0.92f + 0.35f * hop, 0.80f + 0.55f * hop, 1f); put(smile, n, 0f, casts = false)
            if (ds > -5f && project(vp, m[12], m[13], m[14], pt)) { val dist = sqrt((m[12] - camP[0]).pow(2) + (m[13] - camP[1]).pow(2) + (m[14] - camP[2]).pow(2)); marks[i] = pt[0]; marks[i + 1] = pt[1]; marks[i + 2] = sc / dist / tanW * 0.5f }
        }
    }

    // ---- les poumons : des bulles d'air bleu passent des alvéoles au sang ; et le sillage du sous-marin
    private fun air() {
        val z = BodyTrip.bell(s, 208f, 240f, 6f)
        if (z > 0.01f) for (k in 0 until 18) { val t = frac(clock * 0.15f + k * 0.618f); val ds = 1f + 17f * frac(k * 0.414f); val a = k * 2.399f + 0.7f; val r = BodyTrip.radius(s + ds); val d = r * (0.94f - 0.55f * t); bubble(s + ds, cos(a) * d, sin(a) * d + 0.1f * sin(clock * 2f + k), (0.14f + 0.13f * frac(k * 0.73f)) * z * min(1f, t * 7f) * (1f - smooth(0.9f, 1f, t)), 0.55f, 0.85f) }
        val v = min(1f, abs(speed) / 4f); for (k in 0 until 7) { val t = frac(clock * 0.7f + k / 7f); wake(0.35f * sin(k * 2.4f + clock), 0.2f * cos(k * 1.7f) + 1.1f * t, 1.4f + 3.2f * t * v, (0.05f + 0.05f * frac(k * 0.37f)) * sin(t * PI.toFloat()) * (0.35f + 0.65f * v), 0.9f, 0.95f) }
    }
    private fun wake(dx: Float, dy: Float, dz: Float, r: Float, red: Float, green: Float) { if (r < 0.005f) return; System.arraycopy(subM, 0, m, 0, 16); Matrix.translateM(m, 0, dx, dy, dz); Matrix.scaleM(m, 0, r, r, r); put(ball, m, 0f, casts = false).also { it.kind = 4f; it.tint[0] = red; it.tint[1] = green; it.tint[2] = 1f; it.tint[3] = 0.22f } }
    private fun bubble(at: Float, dx: Float, dy: Float, r: Float, red: Float, green: Float) { if (r < 0.01f) return; place(at, dx, dy, m, r); put(ball, m, 0f, casts = false).also { it.kind = 4f; it.tint[0] = red; it.tint[1] = green; it.tint[2] = 1f; it.tint[3] = 0.22f } }

    // ---- les parois
    private var vb = 0; private var ib = 0; private var nIdx = 0; private var wallGen = -1
    private fun grid() {
        if (wallGen == gen) return; wallGen = gen; val ids = IntArray(2); GLES20.glGenBuffers(2, ids, 0); vb = ids[0]; ib = ids[1]
        val v = ByteBuffer.allocateDirect((NS + 1) * (NT + 1) * 8).order(ByteOrder.nativeOrder()).asFloatBuffer(); for (i in 0..NS) for (j in 0..NT) { v.put(i / NS.toFloat()); v.put(j / NT.toFloat()) }; v.position(0)
        nIdx = NS * NT * 6; val q = ByteBuffer.allocateDirect(nIdx * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        for (i in 0 until NS) for (j in 0 until NT) { val a = i * (NT + 1) + j; val b = a + NT + 1; q.put(a.toShort()); q.put((a + 1).toShort()); q.put((b + 1).toShort()); q.put(a.toShort()); q.put((b + 1).toShort()); q.put(b.toShort()) }; q.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vb); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, (NS + 1) * (NT + 1) * 8, v, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ib); GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, nIdx * 2, q, GLES20.GL_STATIC_DRAW); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }
    override fun backdrop() {
        grid(); val p: ToyProg = extra[0]; p.use()
        GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, vp, 0); GLES20.glUniform2f(p.u("uSpan"), s - (if (tanH > tanW) 9.4f else 7.2f) - 1f, 78f)
        GLES20.glUniform1f(p.u("uTime"), clock); GLES20.glUniform4f(p.u("uPulse"), pulse, wave, breath, churn);
        GLES20.glUniform3fv(p.u("uHi"), 9, HI, 0); GLES20.glUniform3fv(p.u("uLo"), 9, LO, 0); GLES20.glUniform3f(p.u("uEye"), camP[0], camP[1], camP[2]); GLES20.glUniform3fv(p.u("uLamp"), 1, lamp, 0); GLES20.glUniform3fv(p.u("uShade"), 1, shade, 0); GLES20.glUniform1f(p.u("uExpo"), light.expo)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true); for (i in 1..4) GLES20.glDisableVertexAttribArray(i); GLES20.glEnableVertexAttribArray(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vb); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ib)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, nIdx, GLES20.GL_UNSIGNED_SHORT, 0); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0); hidden = false
    }

    override fun glow() {
        for (k in 0 until lit) { val o = k * 5; val star = glows[o + 4] > 0.5f; if (glows[o + 3] > 0.01f) sprite(glows[o], glows[o + 1], glows[o + 2], glows[o + 3], 1f, 0.80f, 0.32f, if (star) 0.9f else 0.42f, if (star) 3f else 2f, if (star) clock * 2f else 0f) }; lit = 0
        // le phare, au bout du nez
        val c = 1.13f; val lx = subM[12] - subM[8] * c - subM[4] * 0.1f; val ly = subM[13] - subM[9] * c - subM[5] * 0.1f; val lz = subM[14] - subM[10] * c - subM[6] * 0.1f; val k = sqrt(subM[0] * subM[0] + subM[1] * subM[1] + subM[2] * subM[2]); sprite(lx, ly, lz, 0.67f * k, 1f, 0.92f, 0.62f, 0.55f, 2f)
        drawFx()
    }

    init { load() }

    private companion object {
        const val CELLS = 26; const val LIT = 180; const val NS = 210; const val NT = 190; const val THREADS = 10; const val KNOTS = 24
        /** Couleurs des lieux (crête, creux), telles qu'à l'écran. */
        val HI = floatArrayOf(1f, 0.36f, 0.46f, 1f, 0.30f, 0.42f, 1f, 0.44f, 0.22f, 1f, 0.42f, 0.58f, 1f, 0.15f, 0.24f, 0.74f, 0.50f, 0.80f, 1f, 0.17f, 0.32f, 0.60f, 0.60f, 1f, 0.44f, 0.46f, 0.92f)
        val LO = floatArrayOf(0.72f, 0.10f, 0.22f, 0.66f, 0.05f, 0.20f, 0.80f, 0.14f, 0.05f, 0.58f, 0.09f, 0.40f, 0.62f, 0.02f, 0.12f, 0.34f, 0.12f, 0.46f, 0.52f, 0.02f, 0.18f, 0.30f, 0.18f, 0.66f, 0.15f, 0.13f, 0.50f)
    }
}
