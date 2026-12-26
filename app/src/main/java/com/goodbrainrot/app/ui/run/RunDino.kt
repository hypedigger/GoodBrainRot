package com.goodbrainrot.app.ui.run

import com.goodbrainrot.app.ui.broom.BMesh
import com.goodbrainrot.app.ui.broom.PIF
import com.goodbrainrot.app.ui.broom.cs
import com.goodbrainrot.app.ui.broom.lerp
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.broom.step01
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.toybox.Look
import com.goodbrainrot.app.ui.toybox.Nets
import com.goodbrainrot.app.ui.toybox.Sculpt
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// La course — le bébé dinosaure, haut comme une maison. Une seule peau modelée, un duvet couché dans le sens du poil, vingt os.
// Il regarde vers les z positifs, les pieds à zéro, et mesure environ cinq mètres soixante.
// ===========================================================================
internal object RunDino {
    // les os : parent et pivot au repos
    const val HIPS = 0; const val CHEST = 1; const val NECK = 2; const val HEAD = 3; const val JAW = 4; const val TAIL = 5; const val THIGH_L = 8; const val SHIN_L = 9; const val FOOT_L = 10; const val THIGH_R = 11; const val SHIN_R = 12; const val FOOT_R = 13; const val ARM_L = 14; const val HAND_L = 15; const val ARM_R = 16; const val HAND_R = 17; const val LID_L = 18; const val LID_R = 19; const val TONGUE = 20; const val N = 21
    val PARENT = intArrayOf(-1, 0, 1, 2, 3, 0, 5, 6, 0, 8, 9, 0, 11, 12, 1, 14, 1, 16, 3, 3, 4)
    val PIVOT = floatArrayOf(0f, 1.75f, -0.45f, 0f, 2.10f, -0.05f, 0f, 2.95f, 0.45f, 0f, 3.45f, 0.62f, 0f, 3.55f, 0.95f, 0f, 1.75f, -1.15f, 0f, 1.55f, -2.0f, 0f, 1.42f, -2.85f,
        0.70f, 1.72f, -0.40f, 0.86f, 1.02f, 0.22f, 0.86f, 0.46f, -0.36f, -0.70f, 1.72f, -0.40f, -0.86f, 1.02f, 0.22f, -0.86f, 0.46f, -0.36f, 0.72f, 2.62f, 0.58f, 0.98f, 2.12f, 0.95f, -0.72f, 2.62f, 0.58f, -0.98f, 2.12f, 0.95f, EX, EY, EZ, -EX, EY, EZ, 0f, 3.48f, 1.35f)
    private const val EX = 0.71f; private const val EY = 4.44f; private const val EZ = 1.30f; private const val ER = 0.405f
    /** De combien l'œil regarde de côté, au repos. */
    private const val EYAW = 0.62f

    private val GREEN = Look.of(0x7A7A55, 0.08f, fur = 0.95f); private val LIGHT = Look.of(0x969070, 0.08f, fur = 0.55f); private val SNOUT = Look.of(0xA39C78, 0.08f, fur = 0.30f); private val CREAM = Look.of(0xD8C79C, 0.08f, fur = 0.42f); private val PAW = Look.of(0x78765A, 0.10f, fur = 0.50f)
    private val TUFT = Look.of(0xBC6238, 0.08f, fur = 1f); private val HORN = Look.of(0xB5713C, 0.30f); private val CLAW = Look.of(0x54452F, 0.30f); private val MOUTH = Look.of(0x6E1F23, 0.42f); private val LICK = Look.of(0xD4606A, 0.62f); private val NOSE = Look.of(0x3A3A1C, 0.10f); private val ROPE = Look.of(0x6A4326, 0.25f)

    /** [bits] : les griffes, les plaques, la langue et le collier, modelés à part, plus finement. */
    private fun clay(bits: Boolean) = Sculpt(if (bits) 0.02f else 0.055f, if (bits) 0.05f else 0.13f).apply {
        if (!bits) {
        // le corps : un gros ventre, une poitrine, une queue épaisse
        egg(0f, 1.95f, -0.25f, 1.05f, 1.10f, 1.22f, GREEN, 0.3f, HIPS, ax = -12f); egg(0f, 2.52f, 0.28f, 0.86f, 0.92f, 0.86f, GREEN, 0.45f, CHEST)
        limb(0f, 1.80f, -0.95f, 0f, 1.58f, -1.95f, 0.80f, 0.50f, GREEN, 0.45f, TAIL); limb(0f, 1.58f, -1.95f, 0f, 1.45f, -2.85f, 0.50f, 0.29f, GREEN, 0.25f, TAIL + 1); limb(0f, 1.45f, -2.85f, 0f, 1.52f, -3.75f, 0.29f, 0.10f, GREEN, 0.18f, TAIL + 2)
        limb(0f, 2.75f, 0.35f, 0f, 3.62f, 0.62f, 0.62f, 0.56f, GREEN, 0.42f, NECK)
        // la tête : une grosse boule de bébé, un museau court et large, des joues
        egg(0f, 4.42f, 0.62f, 1.12f, 1.02f, 1.12f, GREEN, 0.34f, HEAD); egg(0f, 4.02f, 1.62f, 0.80f, 0.52f, 0.80f, SNOUT, 0.42f, HEAD); egg(0f, 4.16f, 2.02f, 0.58f, 0.40f, 0.46f, SNOUT, 0.30f, HEAD)
        for (s in intArrayOf(-1, 1)) { egg(s * 0.70f, 3.92f, 1.10f, 0.42f, 0.42f, 0.50f, LIGHT, 0.30f, HEAD); egg(s * 0.72f, 4.84f, 1.22f, 0.32f, 0.13f, 0.30f, GREEN, 0.20f, HEAD, az = -s * 8f) }
        // la mâchoire, le sourire ouvert et la langue
        egg(0f, 3.52f, 1.45f, 0.62f, 0.26f, 0.88f, CREAM, 0.16f, JAW, ax = 4f); carve(0f, 3.74f, 1.95f, 0.84f, 0.115f, 0.98f, 0.07f, MOUTH); for (s in intArrayOf(-1, 1)) carve(s * 0.66f, 3.84f, 1.50f, 0.17f, 0.10f, 0.30f, 0.09f, MOUTH)
        for (s in intArrayOf(-1, 1)) carve(s * 0.24f, 4.30f, 2.44f, 0.060f, 0.050f, 0.10f, 0.04f, NOSE)
        // orbites
        for (s in intArrayOf(-1, 1)) carve(s * (EX + 0.05f), EY, EZ + 0.05f, ER * 0.92f, ER * 0.92f, ER * 0.92f, 0.08f, null)
        for (s in intArrayOf(-1, 1)) { val t = if (s > 0) THIGH_L else THIGH_R; val a = if (s > 0) ARM_L else ARM_R
            egg(s * 0.80f, 1.42f, -0.10f, 0.46f, 0.80f, 0.68f, GREEN, 0.26f, t, ax = 24f); limb(s * 0.86f, 1.05f, 0.18f, s * 0.86f, 0.50f, -0.32f, 0.36f, 0.27f, GREEN, 0.20f, t + 1); limb(s * 0.86f, 0.46f, -0.34f, s * 0.88f, 0.24f, 0.16f, 0.27f, 0.25f, PAW, 0.16f, t + 2)
            for (k in -1..1) { limb(s * 0.86f + k * 0.10f, 0.22f, 0.15f, s * 0.86f + k * 0.27f, 0.17f, 0.58f - 0.07f * abs(k), 0.19f, 0.155f, PAW, 0.08f, t + 2) }
            limb(s * 0.66f, 2.62f, 0.52f, s * 0.98f, 2.14f, 0.88f, 0.30f, 0.215f, GREEN, 0.20f, a); limb(s * 0.98f, 2.14f, 0.88f, s * 0.80f, 1.98f, 1.32f, 0.205f, 0.175f, GREEN, 0.10f, a + 1)
            for (k in -1..1) { limb(s * 0.80f + k * 0.05f, 1.97f, 1.34f, s * 0.78f + k * 0.13f, 1.86f, 1.54f, 0.095f, 0.075f, PAW, 0.06f, a + 1) } }
        // la crête
        val crest = floatArrayOf(5.36f, 1.12f, 0.17f, 5.50f, 0.82f, 0.25f, 5.50f, 0.44f, 0.27f, 5.36f, 0.08f, 0.24f, 5.08f, -0.22f, 0.19f); for (i in 0..4) { val s = if (i % 2 == 0) 0.05f else -0.05f; ball(s, crest[i * 3], crest[i * 3 + 1], crest[i * 3 + 2], TUFT, 0.05f, HEAD); ball(-s * 2.6f, crest[i * 3] - 0.03f, crest[i * 3 + 1] - 0.10f, crest[i * 3 + 2] * 0.8f, TUFT, 0.05f, HEAD) }
        // le ventre crème, la gorge
        dab(0f, 2.05f, 0.98f, 0.90f, 1.30f, 0.86f, CREAM, 0.45f, ax = -8f); dab(0f, 3.25f, 1.12f, 0.46f, 0.62f, 0.46f, CREAM, 0.5f)
        } else {
        egg(0f, 3.70f, 1.78f, 0.34f, 0.10f, 0.66f, LICK, 0.04f, TONGUE, ax = 6f); egg(0f, 3.67f, 2.34f, 0.27f, 0.085f, 0.26f, LICK, 0.10f, TONGUE, ax = 22f)
        for (s in intArrayOf(-1, 1)) { val t = if (s > 0) FOOT_L else FOOT_R; val a = if (s > 0) HAND_L else HAND_R; for (k in -1..1) { limb(s * 0.86f + k * 0.28f, 0.19f, 0.62f - 0.07f * abs(k), s * 0.86f + k * 0.34f, 0.07f, 0.90f - 0.08f * abs(k), 0.105f, 0.022f, CLAW, 0.01f, t); limb(s * 0.78f + k * 0.13f, 1.87f, 1.53f, s * 0.77f + k * 0.15f, 1.71f, 1.67f, 0.058f, 0.012f, CLAW, 0.01f, a) } }
        ring(0f, 3.02f, 0.50f, 0.66f, 0.055f, ROPE, k = 0.02f, bone = NECK, ax = 17f)
        val sp = floatArrayOf(3.52f, 0.02f, 0.15f, 3.30f, -0.28f, 0.19f, 3.08f, -0.62f, 0.21f, 2.86f, -0.98f, 0.20f, 2.54f, -1.36f, 0.18f, 2.22f, -1.78f, 0.16f, 2.00f, -2.20f, 0.13f, 1.82f, -2.62f, 0.10f, 1.72f, -3.02f, 0.08f); val b = intArrayOf(NECK, CHEST, CHEST, HIPS, TAIL, TAIL, TAIL + 1, TAIL + 1, TAIL + 2)
        for (i in 0 until 9) { val y = sp[i * 3]; val z = sp[i * 3 + 1]; val r = sp[i * 3 + 2]; limb(0f, y - r * 1.1f, z + r * 0.35f, 0f, y + r * 0.95f, z - r * 0.55f, r, r * 0.20f, HORN, 0.03f, b[i]) }
        }
    }

    @Volatile var near: BMesh? = null; private set
    @Volatile var far: BMesh? = null; private set
    /** Modelé une fois : la peau, puis une plus légère qui porte le duvet. */
    @Synchronized fun build() { if (near != null) return; val d = clay(true); var r: Nets.Raw? = null; val t = Thread({ r = Nets.mesh(d, d.lo, d.hi, 0.040f, 0.12f) }, "run-claws").apply { start() }; val s = clay(false); val b = Nets.mesh(s, s.lo, s.hi, 0.092f, 0.55f); t.join(); far = mesh(s, b, null, null); near = mesh(s, b, d, r) }

    private fun mesh(s0: Sculpt, r0: Nets.Raw, s1: Sculpt?, r1: Nets.Raw?): BMesh {
        val whole = r1 != null; val o = FloatArray(16); val eyes = if (whole) 2 * (25 * 17) + 2 * (25 * 11) else 0; val total = r0.n + (r1?.n ?: 0); val nv = total + eyes; val b = ByteBuffer.allocateDirect(nv * 32).order(ByteOrder.nativeOrder()); val lens = FloatArray(total)
        fun s8(a: Float) { b.put((a.coerceIn(-1f, 1f) * 127f).toInt().toByte()) }; fun u8(a: Float) { b.put((a.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()) }
        for (part in 0..1) { val s = (if (part == 0) s0 else s1) ?: break; val r = (if (part == 0) r0 else r1)!!; val first = if (part == 0) 0 else r0.n; for (i in 0 until r.n) {
            val x = r.pos[i * 3]; val y = r.pos[i * 3 + 1]; val z = r.pos[i * 3 + 2]; s.skin(x, y, z, o, r.near[i]); val nx = r.nrm[i * 3]; val ny = r.nrm[i * 3 + 1]; val nz = r.nrm[i * 3 + 2]; val fur = o[5]
            // près des yeux, le poil est ras
            val de = sqrt((abs(x) - EX).let { it * it } + (y - EY) * (y - EY) + (z - EZ) * (z - EZ)); val len = fur * step01(ER * 1.02f, ER * 1.9f, de); lens[first + i] = len
            // des taches plus sombres, une mousse plus jaune : jamais un aplat
            val m1 = Haze.fbm(x * 1.5f + 4f, y * 1.5f, z * 1.5f, 3); val m2 = Haze.fbm(x * 0.7f + 9f, y * 0.7f + 3f, z * 0.7f, 2); val g = step01(0.10f, 0.35f, o[1] - o[2]) * step01(0f, 0.2f, fur); var k = 1f; var cr = o[0]; var cg = o[1]; var cb = o[2]
            if (fur > 0.05f && cg > cr) { val dark = step01(0.46f, 0.62f, m1) * 0.62f; cr = lerp(cr, 0.31f, dark); cg = lerp(cg, 0.36f, dark); cb = lerp(cb, 0.17f, dark); val y1 = step01(0.45f, 0.75f, m2) * 0.35f; cr = lerp(cr, 0.62f, y1); cg = lerp(cg, 0.60f, y1); cb = lerp(cb, 0.36f, y1) } else k = 0.90f + 0.22f * m1
            b.putFloat(x).putFloat(y).putFloat(z); s8(nx); s8(ny); s8(nz); s8(len); u8(cr * k + 0f * g); u8(cg * k); u8(cb * k); u8(r.ao[i]); for (j in 0..3) b.put(o[8 + j].toInt().toByte()); val w = max(1e-4f, o[12] + o[13] + o[14]); for (j in 0..2) u8(o[12 + j] / w); u8(0f)
            // le poil se couche vers l'arrière et vers le bas
            var dx = x * 0.25f; var dy = -0.75f; var dz = -0.65f; if (y > 3.6f) { dy = -0.35f - 0.3f * step01(4.6f, 3.6f, y); dz = -0.85f }; if (fur > 0.9f) { dy = 0.35f; dz = -0.9f }; val d = dx * nx + dy * ny + dz * nz; dx -= nx * d; dy -= ny * d; dz -= nz * d; s8(dx * 0.6f); s8(dy * 0.6f); s8(dz * 0.6f); b.put((if (o[3] > 0.52f) 5 else if (o[3] > 0.36f) 4 else if (o[3] > 0.19f) 1 else 0).toByte())
        } }
        val extra = ArrayList<Int>()
        if (whole) { var at = total
            for (s0 in intArrayOf(1, -1)) { val yaw = s0 * EYAW; val c = cs(yaw); val sn0 = sn(yaw)
                // le globe : sa couleur dit où l'on est sur lui, l'axe z sort de la tête
                for (j in 0..16) for (i in 0..24) { val a = i / 24f * 2f * PIF; val t = j / 16f * PIF; val qx = sn(t) * cs(a); val qy = sn(t) * sn(a); val qz = cs(t); val nx = qx * c + qz * sn0; val nz = -qx * sn0 + qz * c; b.putFloat(s0 * EX + nx * ER).putFloat(EY + qy * ER).putFloat(EZ + nz * ER); s8(nx); s8(qy); s8(nz); s8(0f); u8(qx * 0.5f + 0.5f); u8(qy * 0.5f + 0.5f); u8(qz * 0.5f + 0.5f); u8(1f); b.put(HEAD.toByte()).put(0).put(0).put(0); u8(1f); u8(0f); u8(0f); u8(0f); s8(0f); s8(0f); s8(0f); b.put(3) }
                for (j in 0 until 16) for (i in 0 until 24) { val p = at + j * 25 + i; extra += p; extra += p + 25; extra += p + 1; extra += p + 1; extra += p + 25; extra += p + 26 }; at += 25 * 17 }
            for (s0 in intArrayOf(1, -1)) { val yaw = s0 * EYAW; val c = cs(yaw); val sn0 = sn(yaw)
                // la paupière : une calotte qui dort derrière l'œil et bascule vers l'avant
                for (j in 0..10) for (i in 0..24) { val a = i / 24f * 2f * PIF; val t = j / 10f * PIF * 0.54f; val qx = sn(t) * cs(a); val q1 = sn(t) * sn(a); val q2 = cs(t); val qy = q2; val qz = -q1; val nx = qx * c + qz * sn0; val nz = -qx * sn0 + qz * c; val rr = ER * 1.045f; b.putFloat(s0 * EX + nx * rr).putFloat(EY + qy * rr).putFloat(EZ + nz * rr); s8(nx); s8(qy); s8(nz); s8(0f); u8(0.46f); u8(0.45f); u8(0.30f); u8(0.8f); b.put((if (s0 > 0) LID_L else LID_R).toByte()).put(0).put(0).put(0); u8(1f); u8(0f); u8(0f); u8(0f); s8(0f); s8(0f); s8(0f); b.put(0) }
                for (j in 0 until 10) for (i in 0 until 24) { val p = at + j * 25 + i; extra += p; extra += p + 25; extra += p + 1; extra += p + 1; extra += p + 25; extra += p + 26 }; at += 25 * 11 } }
        // le duvet laisse de côté ce qui n'a pas de poil : griffes, bouche
        val ix = IntArray(r0.ix.size + (r1?.ix?.size ?: 0) + extra.size); var n = 0; for (t in 0 until r0.ix.size / 3) { val a = r0.ix[t * 3]; val q = r0.ix[t * 3 + 1]; val c = r0.ix[t * 3 + 2]; if (!whole && lens[a] + lens[q] + lens[c] < 0.03f) continue; ix[n++] = a; ix[n++] = q; ix[n++] = c }; if (r1 != null) for (e in r1.ix) ix[n++] = r0.n + e; for (e in extra) ix[n++] = e
        val d = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()); d.asIntBuffer().put(ix, 0, n); b.position(0); return BMesh(b, d, nv, n, s0.lo, s0.hi)
    }
    /** Où pend la lanterne, sous le collier. */
    val HOOK = floatArrayOf(0f, 2.78f, 1.20f)
}

/** Ses gestes : une course lourde sur deux pattes, le regard qui suit, la gueule qui rit. Écrit les os dans le monde. */
internal class DinoPose {
    val world = FloatArray(RunShaders.BONES * 16); private val m = FloatArray(16); private val rot = FloatArray(RunDino.N * 3); private val p = FloatArray(3)
    var phase = 0f; var pace = 1f; var time = 0f
    var x = 0f; var y = 0f; var z = 0f
    /** Où il va (radians, 0 : vers les z négatifs) et de combien il se penche. */
    var yaw = 0f; var lean = 0f; var scale = 1f
    /** Ce qu'il regarde, dans le monde ; son sourire (0 à 1) ; ses paupières (0 ouvertes) ; sa langue. */
    val at = floatArrayOf(0f, 1f, 0f); var grin = 0.4f; var lids = 0f; var tongue = 0f; var bow = 0f
    private var hy = 0f; private var hx = 0f; private var blinkAt = 2f; private var blink = 0f; private var swing = 0f; private var swingV = 0f; private var low = 0f
    /** Balancement de la lanterne du collier. */
    val lantern get() = swing
    /** Vrai l'instant où un pied touche terre : 1 à gauche, -1 à droite. */
    var step = 0; private set
    val gaze = FloatArray(4)

    private fun r(b: Int, ax: Float, ay: Float = 0f, az: Float = 0f) { rot[b * 3] = ax; rot[b * 3 + 1] = ay; rot[b * 3 + 2] = az }
    fun update(dt: Float, stride: Float) {
        time += dt; val old = phase; phase += stride; step = 0; val a = Math.floorMod(((old + 0.9f) / PIF).toInt(), 2); val b = Math.floorMod(((phase + 0.9f) / PIF).toInt(), 2); if (a != b) step = if (b == 0) 1 else -1
        val s = sn(phase); val c = cs(phase); val k = pace.coerceIn(0f, 1.2f); val hop = abs(cs(phase + 0.35f))
        // le corps : il plonge à chaque appui, roule d'une hanche à l'autre
        r(RunDino.HIPS, -0.22f + 0.06f * k + 0.05f * k * sn(2f * phase) + 0.02f * sn(time * 1.7f), 0.10f * k * s, 0.055f * k * c); r(RunDino.CHEST, -0.05f * k + 0.05f * k * sn(2f * phase + 0.8f) + bow * 0.35f, -0.14f * k * s, -0.04f * k * c)
        // les pattes
        for (q in 0..1) { val t = if (q == 0) RunDino.THIGH_L else RunDino.THIGH_R; val ph = phase + q * PIF; val f = sn(ph); val lift = max(0f, cs(ph)); r(t, 0.18f - (0.62f * f + 0.16f * lift) * k); r(t + 1, (0.95f * lift * lift + 0.12f * max(0f, -f)) * k); r(t + 2, (0.30f * f - 0.55f * lift + 0.30f * max(0f, -f)) * k)
            val a1 = if (q == 0) RunDino.ARM_L else RunDino.ARM_R; val sd = if (q == 0) 1f else -1f; r(a1, -0.10f - 0.35f * k * sn(ph + 2.6f) - 0.2f * bow, 0f, sd * (0.06f + 0.10f * hop * k)); r(a1 + 1, -0.25f - 0.30f * k * hop + 0.1f * sn(time * 2.1f + q), 0f, 0f) }
        for (i in 0..2) r(RunDino.TAIL + i, -0.06f + (0.07f * sn(2f * phase - 0.7f * i)) * k - 0.04f * i, -0.13f * k * sn(phase - 0.6f * i) + 0.07f * sn(time * 1.3f - i), 0f)
        // le regard : le cou en prend une part, la tête une autre, les yeux le reste
        val ang = PIF - yaw; val dx = at[0] - x; val dz = at[2] - z; val lx = cs(ang) * dx - sn(ang) * dz; val lz = sn(ang) * dx + cs(ang) * dz; val dy = at[1] - (y + 4.2f * scale); val fl = sqrt(lx * lx + lz * lz); val wy = atan2(lx, max(lz, -0.6f * abs(lx))).coerceIn(-1.45f, 1.45f); val wx = (-atan2(dy, max(0.5f, fl))).coerceIn(-0.5f, 0.95f); val e = 1f - kotlin.math.exp(-dt * 5f); hy += (wy - hy) * e; hx += (wx - hx) * e
        r(RunDino.NECK, 0.10f * k + 0.10f + hx * 0.30f + bow * 0.4f - 0.05f * k * sn(2f * phase + 0.4f), hy * 0.42f, -hy * 0.05f); r(RunDino.HEAD, -0.10f * k + hx * 0.52f - 0.06f * k * sn(2f * phase + 1.3f), hy * 0.52f, 0.05f * sn(time * 0.9f) - hy * 0.10f)
        val open = grin * (0.20f + 0.05f * sn(2f * phase)); r(RunDino.JAW, open - 0.05f); r(RunDino.TONGUE, -0.05f + 0.07f * sn(2f * phase + 2f) * k + 0.2f * tongue)
        blinkAt -= dt; if (blinkAt < 0f) { blink += dt / 0.20f; if (blink >= 1f) { blink = 0f; blinkAt = 1.4f + 3.1f * Haze.hash((time * 60f).toInt(), 1, 2) } }; val cl = max(lids, if (blink > 0f) sn(blink * PIF) else 0f); val lid = -1.30f + 2.37f * cl; r(RunDino.LID_L, lid); r(RunDino.LID_R, lid)
        gaze[0] = ((wy - hy * 0.88f) * 0.9f).coerceIn(-0.55f, 0.55f); gaze[1] = (-(wx - hx * 0.82f) * 0.9f - 0.10f).coerceIn(-0.5f, 0.5f); gaze[3] = 0.53f + 0.02f * sn(time * 0.8f)
        swingV += (-swing * 34f - swingV * 2.2f + k * 5.5f * sn(2f * phase) * 0.8f) * dt; swing = (swing + swingV * dt).coerceIn(-0.7f, 0.7f); build()
    }
    private fun build() {
        // d'abord à hauteur nulle, puis posé sur le pied le plus bas : il ne flotte jamais
        for (pass in 0..1) {
            for (i in 0 until RunDino.N) { val q = RunDino.PARENT[i]; val o = RunDino.PIVOT; MascotDraw.id(m); if (q < 0) { MascotDraw.translate(m, x, y - low * scale, z); MascotDraw.rotY(m, PIF - yaw); MascotDraw.rotZ(m, lean); MascotDraw.scale(m, scale); } else System.arraycopy(world, q * 16, m, 0, 16)
                MascotDraw.translate(m, o[i * 3], o[i * 3 + 1], o[i * 3 + 2]); if (rot[i * 3 + 1] != 0f) MascotDraw.rotY(m, rot[i * 3 + 1])
                if (i == RunDino.LID_L || i == RunDino.LID_R) { val a = if (i == RunDino.LID_L) 0.62f else -0.62f; MascotDraw.rotY(m, a); MascotDraw.rotX(m, rot[i * 3]); MascotDraw.rotY(m, -a) } else MascotDraw.rotX(m, rot[i * 3])
                if (rot[i * 3 + 2] != 0f) MascotDraw.rotZ(m, rot[i * 3 + 2]); MascotDraw.translate(m, -o[i * 3], -o[i * 3 + 1], -o[i * 3 + 2]); System.arraycopy(m, 0, world, i * 16, 16) }
            if (pass == 0) { var l = 9f; for (f in intArrayOf(RunDino.FOOT_L, RunDino.FOOT_R)) { val s = if (f == RunDino.FOOT_L) 1f else -1f; for (e in 0..1) { spot(f, s * 0.86f, 0.0f, if (e == 0) 0.62f else -0.25f, p); l = min(l, (p[1] - y) / scale) } }; val was = low; low = was + l; if (abs(l) < 1e-4f) return }
        }
    }
    /** Un point de la peau au repos, porté par l'os [b], dans le monde. */
    fun spot(b: Int, px: Float, py: Float, pz: Float, o: FloatArray) { val k = b * 16; for (i in 0..2) o[i] = world[k + i] * px + world[k + 4 + i] * py + world[k + 8 + i] * pz + world[k + 12 + i] }
}
