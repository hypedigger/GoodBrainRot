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
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// La course — le dinosaure : un grand prédateur à deux pattes, dix mètres du museau à la queue. Le corps et la tête sont modelés
// (la tête deux fois plus finement) ; dents, griffes et cornes sont des cônes courbes. Vingt-quatre os, et huit de plus pour la langue.
// Il regarde vers les z positifs, les pieds à zéro ; le dos passe à trois mètres et demi, le crâne à près de cinq.
// ===========================================================================
internal object RunDino {
    // les os, le parent toujours avant l'enfant
    const val HIPS = 0; const val CHEST = 1; const val NECK = 2; const val NAPE = 3; const val HEAD = 4; const val JAW = 5; const val TONGUE = 6; const val TAIL = 7; const val THIGH_L = 10; const val SHIN_L = 11; const val FOOT_L = 12; const val TOE_L = 13; const val THIGH_R = 14; const val TOE_R = 17; const val ARM_L = 18; const val HAND_L = 19; const val ARM_R = 20; const val LID_L = 22; const val LID_R = 23; const val N = 24
    /** La langue : neuf os en file, le premier est [TONGUE], les autres suivent [N]. Au repos elle est droite, de [TZ] à [TZ] + 1, à la hauteur [TY]. */
    const val LINKS = 9; const val TY = 3.76f; const val TZ = 3.0f; fun link(k: Int) = if (k == 0) TONGUE else N + k - 1
    val PARENT = intArrayOf(-1, 0, 1, 2, 3, 4, 5, 0, 7, 8, 0, 10, 11, 12, 0, 14, 15, 16, 1, 18, 1, 20, 4, 4)
    /** L'œil : petit, enfoncé sous l'arcade, tourné vers l'avant comme chez les chasseurs. */
    const val EX = 0.385f; const val EY = 4.47f; const val EZ = 3.20f; const val ER = 0.122f; const val EYAW = 0.52f
    private const val LX = 0.62f; private const val AX = 0.76f
    val PIVOT = floatArrayOf(0f, 2.75f, -0.50f, 0f, 2.80f, 0.20f, 0f, 3.05f, 1.25f, 0f, 3.60f, 1.80f, 0f, 4.05f, 2.25f, 0f, 3.90f, 2.62f, 0f, 3.72f, 3.05f, 0f, 2.80f, -1.30f, 0f, 2.72f, -2.65f, 0f, 2.58f, -4.0f,
        LX, 2.62f, -0.45f, 0.74f, 1.72f, 0.30f, AX, 0.92f, -0.46f, AX, 0.18f, 0.02f, -LX, 2.62f, -0.45f, -0.74f, 1.72f, 0.30f, -AX, 0.92f, -0.46f, -AX, 0.18f, 0.02f,
        0.60f, 2.50f, 1.42f, 0.76f, 2.10f, 1.52f, -0.60f, 2.50f, 1.42f, -0.76f, 2.10f, 1.52f, EX, EY, EZ, -EX, EY, EZ)

    private val HIDE = Look.of(0x5A5642, 0.08f); private val PAW = Look.of(0x494637, 0.08f); private val MOUTH = Look.of(0x4A2420, 0.42f); private val PIT = Look.of(0x17130E, 0.09f)
    private const val TOOTH = 0xA89A78; private const val CLAW = 0x2B241C; private const val HORN = 0x3E3524

    /** Le corps, la queue, les pattes et l'encolure. */
    private fun body() = Sculpt(0.05f, 0.14f).apply {
        egg(0f, 2.78f, -0.55f, 0.74f, 0.92f, 1.10f, HIDE, 0.3f, HIPS, ax = 6f); egg(0f, 2.72f, 0.70f, 0.84f, 0.90f, 1.25f, HIDE, 0.50f, CHEST, ax = -12f); egg(0f, 2.98f, 1.22f, 0.70f, 0.74f, 0.72f, HIDE, 0.40f, CHEST)
        limb(0f, 2.80f, -1.15f, 0f, 2.72f, -2.65f, 0.68f, 0.44f, HIDE, 0.45f, TAIL); limb(0f, 2.72f, -2.65f, 0f, 2.58f, -4.0f, 0.44f, 0.24f, HIDE, 0.22f, TAIL + 1); limb(0f, 2.58f, -4.0f, 0f, 2.62f, -5.5f, 0.24f, 0.05f, HIDE, 0.16f, TAIL + 2)
        // l'encolure en S, épaisse comme un tronc, et ses deux tendons
        limb(0f, 3.02f, 1.25f, 0f, 3.60f, 1.80f, 0.74f, 0.63f, HIDE, 0.42f, NECK); limb(0f, 3.60f, 1.80f, 0f, 4.02f, 2.16f, 0.63f, 0.56f, HIDE, 0.36f, NAPE); limb(0f, 2.62f, 1.72f, 0f, 3.50f, 2.30f, 0.42f, 0.34f, HIDE, 0.30f, NECK)
        for (s in intArrayOf(-1, 1)) { limb(s * 0.44f, 3.02f, 1.32f, s * 0.40f, 3.98f, 2.10f, 0.30f, 0.24f, HIDE, 0.16f, NECK)
            val t = if (s > 0) THIGH_L else THIGH_R; val a = if (s > 0) ARM_L else ARM_R
            // la cuisse, énorme ; le mollet haut ; le long pied dressé ; trois doigts et l'ergot
            egg(s * 0.68f, 2.28f, -0.22f, 0.47f, 0.98f, 0.80f, HIDE, 0.20f, t, ax = 30f); limb(s * 0.70f, 1.95f, 0.05f, s * 0.74f, 1.70f, 0.28f, 0.44f, 0.31f, HIDE, 0.16f, t)
            limb(s * 0.74f, 1.70f, 0.24f, s * 0.75f, 1.30f, -0.12f, 0.36f, 0.34f, HIDE, 0.12f, t + 1); limb(s * 0.75f, 1.30f, -0.14f, s * AX, 0.92f, -0.46f, 0.31f, 0.19f, HIDE, 0.12f, t + 1)
            limb(s * AX, 0.92f, -0.46f, s * AX, 0.24f, 0.0f, 0.20f, 0.23f, PAW, 0.10f, t + 2)
            for (k in -1..1) { limb(s * AX, 0.20f, 0.02f, s * AX + k * 0.24f, 0.17f, 0.46f - 0.06f * abs(k), 0.18f, 0.135f, PAW, 0.07f, t + 3); limb(s * AX + k * 0.24f, 0.17f, 0.46f - 0.06f * abs(k), s * AX + k * 0.31f, 0.12f, 0.76f - 0.09f * abs(k), 0.135f, 0.10f, PAW, 0.04f, t + 3) }
            limb(s * AX, 0.34f, -0.06f, s * 0.60f, 0.22f, -0.26f, 0.09f, 0.06f, PAW, 0.05f, t + 2)
            // de petits bras secs
            limb(s * 0.56f, 2.52f, 1.42f, s * 0.76f, 2.10f, 1.52f, 0.20f, 0.115f, HIDE, 0.16f, a); limb(s * 0.76f, 2.10f, 1.52f, s * 0.66f, 2.02f, 1.92f, 0.105f, 0.085f, HIDE, 0.05f, a + 1); for (k in 0..1) limb(s * 0.66f, 2.02f, 1.92f, s * (0.60f + 0.13f * k), 1.92f, 2.10f, 0.055f, 0.04f, PAW, 0.04f, a + 1) }
    }
    /** La tête : un coffre d'os long et massif, des muscles de mâchoire, une arcade lourde, la gueule entrouverte. */
    private fun head() = Sculpt(0.02f, 0.035f).apply {
        limb(0f, 3.70f, 1.92f, 0f, 3.92f, 2.13f, 0.47f, 0.50f, HIDE, 0.2f, NAPE); limb(0f, 3.98f, 2.20f, 0f, 4.14f, 2.38f, 0.52f, 0.53f, HIDE, 0.3f, HEAD); egg(0f, 4.30f, 2.62f, 0.54f, 0.48f, 0.66f, HIDE, 0.22f, HEAD)
        limb(0f, 4.50f, 2.90f, 0f, 4.32f, 4.28f, 0.24f, 0.20f, HIDE, 0.16f, HEAD); egg(0f, 4.52f, 2.88f, 0.42f, 0.25f, 0.50f, HIDE, 0.12f, HEAD, ax = 8f); egg(0f, 4.18f, 4.46f, 0.24f, 0.245f, 0.28f, HIDE, 0.16f, HEAD); egg(0f, 4.44f, 3.72f, 0.17f, 0.17f, 0.42f, HIDE, 0.12f, HEAD, ax = 8f)
        for (s in intArrayOf(-1, 1)) {
            limb(s * 0.27f, 4.17f, 2.95f, s * 0.13f, 4.10f, 4.36f, 0.25f, 0.19f, HIDE, 0.12f, HEAD)
            egg(s * 0.40f, 4.02f, 2.66f, 0.24f, 0.50f, 0.42f, HIDE, 0.12f, HEAD, ax = -18f); limb(s * 0.50f, 4.27f, 2.84f, s * 0.42f, 4.27f, 3.30f, 0.13f, 0.10f, HIDE, 0.05f, HEAD); limb(s * 0.42f, 4.27f, 3.30f, s * 0.29f, 4.24f, 3.75f, 0.10f, 0.07f, HIDE, 0.06f, HEAD)
            // l'arcade : une poutre d'os qui descend vers le nez et jette l'œil dans l'ombre
            limb(s * 0.40f, 4.60f, 2.62f, s * 0.42f, 4.635f, 3.16f, 0.13f, 0.140f, HIDE, 0.09f, HEAD); limb(s * 0.42f, 4.635f, 3.16f, s * 0.24f, 4.49f, 3.60f, 0.140f, 0.10f, HIDE, 0.07f, HEAD)
            limb(s * 0.51f, 4.64f, 3.02f, s * 0.53f, 4.26f, 3.00f, 0.085f, 0.09f, HIDE, 0.05f, HEAD); limb(s * 0.12f, 4.58f, 3.30f, s * 0.13f, 4.44f, 4.10f, 0.07f, 0.055f, HIDE, 0.05f, HEAD)
            limb(s * 0.40f, 3.88f, 2.62f, s * 0.13f, 3.63f, 4.12f, 0.22f, 0.13f, HIDE, 0.10f, JAW) }
        limb(0f, 3.70f, 2.80f, 0f, 3.58f, 4.05f, 0.26f, 0.15f, HIDE, 0.12f, JAW); egg(0f, 3.64f, 4.22f, 0.19f, 0.145f, 0.22f, HIDE, 0.10f, JAW)
        // la gueule
        carve(0f, 3.885f, 4.05f, 0.80f, 0.10f, 1.02f, 0.045f, MOUTH); carve(0f, 3.88f, 3.72f, 0.235f, 0.17f, 0.86f, 0.06f, MOUTH)
        for (s in intArrayOf(-1, 1)) { carve(s * 0.49f, 4.455f, 3.27f, 0.155f, 0.095f, 0.17f, 0.04f, PIT); carve(s * 0.42f, 4.42f, 3.74f, 0.22f, 0.13f, 0.44f, 0.10f); carve(s * 0.20f, 4.29f, 4.60f, 0.075f, 0.045f, 0.085f, 0.03f, PIT); carve(s * 0.60f, 4.42f, 2.78f, 0.12f, 0.15f, 0.12f, 0.12f) }
    }
    private const val TR = 40; private const val TS = 20
    /** Un point de la langue au repos : large et plate, un sillon au milieu, les bords un peu relevés, le bout rond. */
    private fun flesh(u: Float, a: Float, o: FloatArray) {
        val e = if (u > 0.80f) sqrt(max(0f, 1f - ((u - 0.80f) / 0.20f).let { it * it })) else 1f; val w = lerp(0.140f, 0.200f, step01(0.1f, 0.75f, u)) * e; val h = lerp(0.105f, 0.085f, step01(0f, 0.8f, u)) * sqrt(e); val c = cs(a); val s = sn(a)
        o[0] = w * c; o[1] = TY + h * s * (1f - 0.42f * max(0f, s) * exp(-c * c * 22f)) + 0.028f * c * c * e; o[2] = TZ + u
    }

    /** Un cône courbe : base, pointe, flèche de la courbure, rayon, os. */
    private class Spike(val a: FloatArray, val b: FloatArray, val c: FloatArray, val r: Float, val rgb: Int, val bone: Int, val flat: Float)
    private fun spikes(): List<Spike> { val o = ArrayList<Spike>(); fun h(i: Int, s: Int) = Haze.hash(i, s, 5)
        fun add(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r: Float, rgb: Int, bone: Int, cx: Float = 0f, cy: Float = 0f, cz: Float = 0f, flat: Float = 1f) { o += Spike(floatArrayOf(ax, ay, az), floatArrayOf(bx, by, bz), floatArrayOf(cx, cy, cz), r, rgb, bone, flat) }
        for (s in intArrayOf(-1, 1)) { val sd = if (s > 0) 0 else 40
            // les dents : inégales, un peu de travers, l'une ou l'autre manque
            for (i in 0..8) { if (i == (if (s > 0) 3 else 5)) continue; val t = i / 8f; val big = (if (i == 7 || i == 5 || i == 2) 0.21f else 0.11f) * (0.62f + 0.70f * h(i, sd)) * (if (i == 7 && s < 0) 0.68f else 1f) * (0.55f + 0.5f * t); val x = s * lerp(0.40f, 0.225f, t); val z = lerp(3.06f, 4.42f, t) + 0.03f * (h(i, sd + 3) - 0.5f); add(x, 4.02f, z, x + s * 0.03f, 4.00f - big, z - 0.05f + 0.05f * (h(i, sd + 5) - 0.5f), 0.036f + 0.075f * big, TOOTH, HEAD, cz = 0.03f) }
            for (i in 0..1) { val x = s * (0.07f + 0.115f * i); val z = 4.68f - 0.07f * i; add(x, 4.03f, z - 0.03f, x + s * 0.02f * i, 3.90f - 0.13f * h(i, sd + 9), z - 0.02f + 0.03f * h(i, sd + 7), 0.040f, TOOTH, HEAD, cz = 0.02f) }
            for (i in 0..7) { if (i == (if (s > 0) 5 else 2)) continue; val t = i / 7f; val big = (if (i == 6 || i == 3) 0.20f else 0.10f) * (0.75f + 0.5f * h(i, sd + 11)); val x = s * lerp(0.35f, 0.165f, t); val z = lerp(3.12f, 4.28f, t); add(x, 3.74f, z, x + s * 0.02f, 3.79f + big, z - 0.03f, 0.034f + 0.07f * big, TOOTH, JAW, cz = 0.03f) }
            add(s * 0.07f, 3.70f, 4.40f, s * 0.075f, 3.87f, 4.40f, 0.036f, TOOTH, JAW)
            // les griffes
            val f = if (s > 0) TOE_L else TOE_R; for (k in -1..1) { val x = s * AX + k * 0.31f; val z = 0.78f - 0.09f * abs(k); add(x, 0.13f, z, x + k * 0.05f, 0.02f, z + 0.30f, 0.085f, CLAW, f, cy = 0.07f) }; add(s * 0.60f, 0.22f, -0.27f, s * 0.55f, 0.06f, -0.38f, 0.05f, CLAW, f - 1)
            val a = (if (s > 0) ARM_L else ARM_R) + 1; for (k in 0..1) add(s * (0.60f + 0.13f * k), 1.93f, 2.10f, s * (0.58f + 0.15f * k), 1.72f, 2.20f, 0.045f, CLAW, a, cz = 0.05f)
            // les cornes de l'arcade et les écailles dressées du nez
            add(s * 0.44f, 4.69f, 2.96f, s * 0.54f, 4.86f, 2.70f, 0.085f, HORN, HEAD, cz = -0.02f); add(s * 0.44f, 4.62f, 2.70f, s * 0.55f, 4.74f, 2.46f, 0.07f, HORN, HEAD); add(s * 0.41f, 4.72f, 3.16f, s * 0.46f, 4.83f, 3.02f, 0.05f, HORN, HEAD)
            for (i in 0..3) add(s * (0.12f + 0.01f * i), 4.60f - 0.052f * i, 3.46f + 0.20f * i, s * 0.13f, 4.71f - 0.056f * i, 3.38f + 0.20f * i, 0.05f, HORN, HEAD)
            for (i in 0..4) add(s * (0.55f - 0.02f * i), 3.98f - 0.10f * i, 2.40f + 0.05f * i, s * (0.68f - 0.02f * i), 3.96f - 0.12f * i, 2.28f + 0.05f * i, 0.05f, HORN, if (i < 3) HEAD else JAW)
        }
        // la crête du dos : deux rangs d'écailles osseuses, du crâne à la queue
        val ridge = floatArrayOf(4.80f, 2.45f, 4.60f, 2.02f, 4.28f, 1.62f, 3.98f, 1.24f, 3.78f, 0.78f, 3.70f, 0.30f, 3.70f, -0.18f, 3.68f, -0.68f, 3.60f, -1.12f, 3.44f, -1.60f, 3.31f, -2.06f, 3.19f, -2.52f, 3.06f, -3.0f, 2.93f, -3.46f, 2.82f, -3.92f, 2.75f, -4.36f); val rb = intArrayOf(HEAD, NAPE, NECK, NECK, CHEST, CHEST, HIPS, HIPS, TAIL, TAIL, TAIL, TAIL + 1, TAIL + 1, TAIL + 1, TAIL + 2, TAIL + 2)
        for (i in 0..15) for (s in intArrayOf(-1, 1)) { val q = 1f - 0.55f * abs(i - 5) / 11f; val y = ridge[i * 2] - 0.10f; val z = ridge[i * 2 + 1] + 0.10f * s; val x = s * 0.13f * q; add(x, y, z, x * 1.6f, y + 0.27f * q, z - 0.17f * q, 0.17f * q, HORN, rb[i], flat = 0.42f) }
        return o }

    @Volatile var near: BMesh? = null; private set
    @Volatile var far: BMesh? = null; private set
    private class Part(val s: Sculpt, val r: Nets.Raw)
    @Synchronized fun build() {
        if (near != null) return; val out = arrayOfNulls<Part>(2); val th = Thread({ val s = head(); out[1] = Part(s, Nets.mesh(s, s.lo, s.hi, 0.047f, 0.30f)) }, "run-dino-head").apply { start() }
        val s = body(); out[0] = Part(s, Nets.mesh(s, s.lo, s.hi, 0.105f, 0.55f)); th.join(); val m = mesh(out.map { it!! }); far = m; near = m
    }

    private const val SEG = 7; private const val RINGS = 4
    private fun mesh(parts: List<Part>): BMesh {
        val sp = spikes(); val o = FloatArray(16); val total = parts.sumOf { it.r.n }; val per = SEG * RINGS + 1; val eyes = 2 * (25 * 17) + 2 * (25 * 11); val nv = total + sp.size * per + eyes + (TR + 1) * (TS + 1); val b = ByteBuffer.allocateDirect(nv * 32).order(ByteOrder.nativeOrder())
        val ni = parts.sumOf { it.r.ix.size } + sp.size * (SEG * (RINGS - 1) * 6 + SEG * 3) + 2 * (16 * 24 * 6) + 2 * (10 * 24 * 6) + TR * TS * 6; val ix = IntArray(ni); var n = 0
        fun s8(a: Float) { b.put((a.coerceIn(-1f, 1f) * 127f).toInt().toByte()) }; fun u8(a: Float) { b.put((a.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()) }
        fun one(bone: Int) { b.put(bone.toByte()).put(0).put(0).put(0); u8(1f); u8(0f); u8(0f); u8(0f) }
        var first = 0
        for (part in parts) { val s = part.s; val r = part.r
            for (i in 0 until r.n) { val x = r.pos[i * 3]; val y = r.pos[i * 3 + 1]; val z = r.pos[i * 3 + 2]; s.skin(x, y, z, o, r.near[i]); val nx = r.nrm[i * 3]; val ny = r.nrm[i * 3 + 1]; val nz = r.nrm[i * 3 + 2]; var cr = o[0]; var cg = o[1]; var cb = o[2]; var plate = 0f
                val kind = if (o[3] > 0.52f) 5 else if (o[3] > 0.25f) 4 else 0
                if (kind == 0) { // le dos sombre, la gorge et le ventre clairs, des barres irrégulières sur les flancs
                    val m1 = Haze.fbm(x * 1.7f + 4f, y * 1.7f, z * 1.7f, 4); val m2 = Haze.fbm(x * 0.6f + 9f, y * 0.8f + 3f, z * 0.6f, 3); val up = ny * 0.62f + 0.38f * step01(-0.9f, 0.9f, y - lerp(2.75f, 4.15f, step01(1.2f, 2.6f, z)) + 0.1f) * 2f - 0.38f; val dark = step01(-0.18f, 0.48f, up + (m1 - 0.5f) * 0.9f); val pale = step01(-0.42f, -0.92f, up + (m1 - 0.5f) * 0.55f)
                    val bar = step01(0.50f, 0.64f, 0.5f + 0.5f * sn(z * 5.2f + (m2 - 0.5f) * 9f) * step01(0.30f, 0.60f, m1 + 0.15f)) * (1f - pale) * step01(1.0f, 1.8f, y) * 0.48f; val pit = step01(0.45f, 0.18f, cr + cg)
                    cr = lerp(cr, 0.275f, dark); cg = lerp(cg, 0.265f, dark); cb = lerp(cb, 0.195f, dark); cr = lerp(cr, 0.150f, bar); cg = lerp(cg, 0.140f, bar); cb = lerp(cb, 0.105f, bar); cr = lerp(cr, 0.66f, pale); cg = lerp(cg, 0.57f, pale); cb = lerp(cb, 0.41f, pale); val rust = step01(0.52f, 0.74f, m2) * 0.13f * (1f - dark); cr = lerp(cr, 0.46f, rust); cg = lerp(cg, 0.31f, rust); cb = lerp(cb, 0.17f, rust)
                    if (pit > 0f) { cr = lerp(cr, 0.05f, pit); cg = lerp(cg, 0.04f, pit); cb = lerp(cb, 0.03f, pit) }; plate = max(dark, 0.25f) * (1f - pale) }
                b.putFloat(x).putFloat(y).putFloat(z); s8(nx); s8(ny); s8(nz); s8(plate); u8(cr); u8(cg); u8(cb); u8(r.ao[i]); for (j in 0..3) b.put(o[8 + j].toInt().toByte()); val w = max(1e-4f, o[12] + o[13] + o[14]); for (j in 0..2) u8(o[12 + j] / w); u8(0f); s8(nx); s8(ny); s8(nz); b.put(kind.toByte()) }
            for (e in r.ix) ix[n++] = first + e; first += r.n }
        // dents, griffes, cornes
        for (q in sp) { val dx = q.b[0] - q.a[0]; val dy = q.b[1] - q.a[1]; val dz = q.b[2] - q.a[2]; val l = sqrt(dx * dx + dy * dy + dz * dz); val ax = dx / l; val ay = dy / l; val az = dz / l
            // un repère autour de l'axe : u de côté, v vers l'avant
            var ux = ay * 0f - az * 0f; var uy = 0f; var uz = 0f; if (abs(ax) < 0.8f) { uy = az; uz = -ay; ux = 0f } else { ux = -az; uz = ax }; val ul = sqrt(ux * ux + uy * uy + uz * uz); ux /= ul; uy /= ul; uz /= ul; val vx = ay * uz - az * uy; val vy = az * ux - ax * uz; val vz = ax * uy - ay * ux
            val cr = ((q.rgb shr 16) and 255) / 255f; val cg = ((q.rgb shr 8) and 255) / 255f; val cb = (q.rgb and 255) / 255f
            for (j in 0..RINGS) { val t = j / RINGS.toFloat(); val bow = 4f * t * (1f - t); val r = q.r * (1f - t * t * 0.55f - t * 0.45f); val px = q.a[0] + dx * t + q.c[0] * bow; val py = q.a[1] + dy * t + q.c[1] * bow; val pz = q.a[2] + dz * t + q.c[2] * bow; val k = if (q.rgb == TOOTH) lerp(0.62f, 1.05f, t) else lerp(0.75f, 1.25f, t); val sl = q.r / l
                for (i in 0 until (if (j == RINGS) 1 else SEG)) { val a = i / SEG.toFloat() * 2f * PIF; val c = cs(a); val s = sn(a) * q.flat; val rx = ux * c + vx * s; val ry = uy * c + vy * s; val rz = uz * c + vz * s; var nx = ux * c * q.flat + vx * sn(a) + ax * sl; var ny = uy * c * q.flat + vy * sn(a) + ay * sl; var nz = uz * c * q.flat + vz * sn(a) + az * sl; if (j == RINGS) { nx = ax; ny = ay; nz = az }; val nl = sqrt(nx * nx + ny * ny + nz * nz)
                    b.putFloat(px + rx * r).putFloat(py + ry * r).putFloat(pz + rz * r); s8(nx / nl); s8(ny / nl); s8(nz / nl); s8(0f); u8(cr * k); u8(cg * k); u8(cb * k); u8(lerp(0.55f, 1f, t)); one(q.bone); s8(nx / nl); s8(ny / nl); s8(nz / nl); b.put(6) } }
            for (j in 0 until RINGS) for (i in 0 until SEG) { val p0 = first + j * SEG + i; val p1 = first + j * SEG + (i + 1) % SEG; if (j < RINGS - 1) { ix[n++] = p0; ix[n++] = p1; ix[n++] = p0 + SEG; ix[n++] = p1; ix[n++] = p1 + SEG; ix[n++] = p0 + SEG } else { ix[n++] = p0; ix[n++] = p1; ix[n++] = first + RINGS * SEG } }
            first += per }
        // la langue : un ruban charnu, chaque anneau partagé entre deux os voisins
        val f0 = FloatArray(3); val f1 = FloatArray(3); val f2 = FloatArray(3)
        for (j in 0..TR) { val t = j / TR.toFloat(); val u = if (t < 0.6f) t / 0.6f * 0.8f else 0.8f + 0.2f * sn((t - 0.6f) / 0.4f * PIF / 2f); for (i in 0..TS) { val a = i / TS.toFloat() * 2f * PIF; val v = min(u, 0.9985f); flesh(v, a, f0); flesh(v, a + 0.02f, f1); flesh(min(1f, v + 0.001f), a, f2)
            val ax = f1[0] - f0[0]; val ay = f1[1] - f0[1]; val az = f1[2] - f0[2]; val bx = f2[0] - f0[0]; val by = f2[1] - f0[1]; val bz = f2[2] - f0[2]; var nx = ay * bz - az * by; var ny = az * bx - ax * bz; var nz = ax * by - ay * bx; val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-9f); nx /= l; ny /= l; nz /= l; if (nx * cs(a) + ny * sn(a) + nz * 0.2f < 0f) { nx = -nx; ny = -ny; nz = -nz }; if (j == TR) { nx = 0f; ny = 0f; nz = 1f }
            flesh(u, a, f0); b.putFloat(f0[0]).putFloat(f0[1]).putFloat(f0[2]); s8(nx); s8(ny); s8(nz); s8(0f); val m = 0.86f + 0.14f * cs(a) * cs(a); u8(0.520f * m); u8(0.335f * m); u8(0.345f * m); u8(lerp(0.45f, 1f, step01(0.15f, 0.5f, u)))
            val k = min(LINKS - 2, (u * (LINKS - 1)).toInt()); val w = u * (LINKS - 1) - k; b.put(link(k).toByte()).put(link(k + 1).toByte()).put(0).put(0); u8(1f - w); u8(w); u8(0f); u8(0f); s8(nx); s8(ny); s8(nz); b.put(7) } }
        for (j in 0 until TR) for (i in 0 until TS) { val p = first + j * (TS + 1) + i; ix[n++] = p; ix[n++] = p + 1; ix[n++] = p + TS + 1; ix[n++] = p + 1; ix[n++] = p + TS + 2; ix[n++] = p + TS + 1 }; first += (TR + 1) * (TS + 1)
        // les yeux : la couleur dit où l'on est sur le globe, l'axe z sort de la tête
        for (s0 in intArrayOf(1, -1)) { val c = cs(s0 * EYAW); val q0 = sn(s0 * EYAW)
            for (j in 0..16) for (i in 0..24) { val a = i / 24f * 2f * PIF; val t = j / 16f * PIF; val qx = sn(t) * cs(a); val qy = sn(t) * sn(a); val qz = cs(t); val nx = qx * c + qz * q0; val nz = -qx * q0 + qz * c; b.putFloat(s0 * EX + nx * ER).putFloat(EY + qy * ER).putFloat(EZ + nz * ER); s8(nx); s8(qy); s8(nz); s8(0f); u8(qx * 0.5f + 0.5f); u8(qy * 0.5f + 0.5f); u8(qz * 0.5f + 0.5f); u8(1f); one(HEAD); s8(nx); s8(qy); s8(nz); b.put(3) }
            for (j in 0 until 16) for (i in 0 until 24) { val p = first + j * 25 + i; ix[n++] = p; ix[n++] = p + 25; ix[n++] = p + 1; ix[n++] = p + 1; ix[n++] = p + 25; ix[n++] = p + 26 }; first += 25 * 17 }
        // les paupières : une calotte inclinée vers le nez, qui coupe le haut de l'œil
        for (s0 in intArrayOf(1, -1)) { val c = cs(s0 * EYAW); val q0 = sn(s0 * EYAW); val tc = cs(s0 * TILT); val ts = sn(s0 * TILT)
            for (j in 0..10) for (i in 0..24) { val a = i / 24f * 2f * PIF; val t = j / 10f * PIF * 0.52f; val e0 = sn(t) * cs(a); val e1 = cs(t); val qz = -sn(t) * sn(a); val qx = e0 * tc - e1 * ts; val qy = e0 * ts + e1 * tc; val nx = qx * c + qz * q0; val nz = -qx * q0 + qz * c; val rr = ER * 1.06f; b.putFloat(s0 * EX + nx * rr).putFloat(EY + qy * rr).putFloat(EZ + nz * rr); s8(nx); s8(qy); s8(nz); s8(0.3f); u8(0.20f); u8(0.18f); u8(0.125f); u8(0.6f); one(if (s0 > 0) LID_L else LID_R); s8(nx); s8(qy); s8(nz); b.put(0) }
            for (j in 0 until 10) for (i in 0 until 24) { val p = first + j * 25 + i; ix[n++] = p; ix[n++] = p + 25; ix[n++] = p + 1; ix[n++] = p + 1; ix[n++] = p + 25; ix[n++] = p + 26 }; first += 25 * 11 }
        val d = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()); d.asIntBuffer().put(ix, 0, n); b.position(0); return BMesh(b, d, nv, n, parts[0].s.lo, parts[0].s.hi)
    }
    /** De combien la paupière penche vers le nez : l'air sévère. */
    const val TILT = 0.36f
    /** Les naseaux, d'où sort la vapeur ; le poitrail, qu'éclairent les lanternes. */
    val NOSTRIL = floatArrayOf(0.21f, 4.30f, 4.70f); val BREAST = floatArrayOf(0f, 2.55f, 2.6f)
}

/** Ses gestes : une charge lourde sur deux pattes, le cou tendu, la gueule qui s'ouvre avant de mordre. Écrit les os dans le monde. */
private const val STEPS = 60
internal class DinoPose {
    val world = FloatArray(RunShaders.BONES * 16); private val m = FloatArray(16); private val rot = FloatArray(RunDino.N * 3); private val p = FloatArray(3)
    var phase = 0f; var pace = 1f; var time = 0f
    var x = 0f; var y = 0f; var z = 0f
    /** Où il va (radians, 0 : vers les z négatifs) et de combien il se penche. */
    var yaw = 0f; var lean = 0f; var scale = 1f
    /** Ce qu'il fixe, dans le monde ; sa gueule (0 entrouverte, 1 grande ouverte) ; ses paupières ; de combien il baisse la tête et tend le cou. */
    val at = floatArrayOf(0f, 1f, 0f); var maw = 0f; var lids = 0f; var low = 0.5f; var reach = 0f
    /** Il se retourne franchement vers sa proie : 1, les deux yeux droit sur elle. */
    var stare = 0f
    /** Sa langue : de combien elle sort (0 à 1), et par où elle passe une fois dehors : quatre points du monde, et vers où regarde son dessus à chacun. */
    var tongue = 0f; val way = FloatArray(12); val face = FloatArray(12)
    private var trim = 0f; private var hy = 0f; private var hx = 0f; private var blinkAt = 2f; private var blink = 0f; private var sink = 0f; private var jaw = 0f
    /** Vrai l'instant où un pied touche terre : 1 à gauche, -1 à droite. */
    var step = 0; private set
    /** Où regarde chaque œil sur son globe : gauche x, y, puis droit x, y. */
    val gaze = FloatArray(4)

    private fun r(b: Int, ax: Float, ay: Float = 0f, az: Float = 0f) { rot[b * 3] = ax; rot[b * 3 + 1] = ay; rot[b * 3 + 2] = az }
    fun update(dt: Float, stride: Float) {
        time += dt; val old = phase; phase += stride; step = 0; val a = Math.floorMod(((old + 0.9f) / PIF).toInt(), 2); val b = Math.floorMod(((phase + 0.9f) / PIF).toInt(), 2); if (a != b) step = if (b == 0) 1 else -1
        val s = sn(phase); val c = cs(phase); val k = pace.coerceIn(0f, 1.2f); val breath = sn(time * 1.6f)
        // le tronc : il s'écrase à chaque appui et bascule d'une hanche à l'autre
        val tip = 0.02f + 0.07f * low + 0.035f * k * sn(2f * phase); r(RunDino.HIPS, tip, 0.09f * k * s, 0.05f * k * c); r(RunDino.CHEST, 0.02f + 0.03f * k * sn(2f * phase + 0.8f) + 0.012f * breath, -0.13f * k * s + hy * 0.10f * stare, -0.04f * k * c)
        for (q in 0..1) { val t = if (q == 0) RunDino.THIGH_L else RunDino.THIGH_R; val ph = phase + q * PIF; val f = sn(ph); val lift = max(0f, cs(ph)); val th = 0.02f - (0.58f * f + 0.20f * lift) * k; val sh = (0.92f * lift * lift + 0.16f * max(0f, -f)) * k; val ft = (0.34f * f * (1f - lift) - 0.62f * lift * lift - 0.10f) * k; r(t, th); r(t + 1, sh); r(t + 2, ft)
            // les doigts restent à plat tant que le pied porte, puis se replient
            r(t + 3, lerp(-(tip + th + sh + ft), 0.75f, lift * lift * k.coerceAtMost(1f)))
            val a1 = if (q == 0) RunDino.ARM_L else RunDino.ARM_R; r(a1, 0.10f - 0.14f * k * sn(ph + 2.6f) - 0.25f * jaw, 0f, 0f); r(a1 + 1, -0.15f + 0.10f * sn(time * 2.3f + q)) }
        // la queue contrebalance la tête
        for (i in 0..2) r(RunDino.TAIL + i, -tip * 0.5f + (0.035f * sn(2f * phase - 0.8f * i)) * k + 0.015f, -0.14f * k * sn(phase - 0.7f * i) - hy * 0.10f + 0.05f * sn(time * 1.1f - i), 0f)
        // le regard part de la base du cou ; le cou et la tête se partagent le chemin, les yeux finissent
        val ang = PIF - yaw; val dx = at[0] - x; val dz = at[2] - z; val lx = (cs(ang) * dx - sn(ang) * dz) / scale; val lz = (sn(ang) * dx + cs(ang) * dz) / scale - 1.9f; val dy = (at[1] - y) / scale - 4.1f + 0.7f * low; val fl = sqrt(lx * lx + lz * lz); val turn = 2.2f + 0.50f * stare
        val wy = atan2(lx, lz).let { if (abs(it) > 2.7f) turn * (if (hy < 0f) -1f else 1f) else it }.coerceIn(-turn, turn); val wx = (-atan2(dy, max(1.2f, fl))).coerceIn(-0.45f, 0.75f); val e = 1f - exp(-dt * 5f); hy += (wy - hy) * e; hx += (wx - hx) * e; jaw += (maw - jaw) * (1f - exp(-dt * (if (maw < jaw) 26f else 11f)))
        val drop = 0.42f * low + 0.30f * reach; val sway = 0.05f * k * sn(2f * phase + 0.4f); r(RunDino.NECK, drop - sway, hy * 0.30f, 0f); r(RunDino.NAPE, drop * 0.55f - 0.10f * jaw, hy * 0.33f, 0f); r(RunDino.HEAD, trim - drop * 1.55f - tip + sway * 0.7f - 0.16f * jaw + 0.015f * breath, hy * 0.36f, -hy * 0.10f + 0.03f * sn(time * 0.9f))
        r(RunDino.JAW, -0.11f + 0.035f * breath + 0.02f * k * sn(2f * phase + 1f) + 0.62f * jaw)
        blinkAt -= dt; if (blinkAt < 0f) { blink += dt / 0.16f; if (blink >= 1f) { blink = 0f; blinkAt = 3f + 4f * Haze.hash((time * 60f).toInt(), 1, 2) } }; val cl = max(lids, if (blink > 0f) sn(blink * PIF) else 0f); val lid = RunFear.frown + (1.03f - RunFear.frown) * cl; r(RunDino.LID_L, lid); r(RunDino.LID_R, lid)
        build(); look(); tongue()
        // la tête tournée, les inclinaisons du cou ne s'ajoutent plus : on mesure où pointe le museau et on le ramène vers sa proie
        val h = RunDino.HEAD * 16; val up = (world[h + 9] / scale).coerceIn(-1f, 1f); trim = (trim + (up + sn(hx.coerceIn(-0.12f, 0.6f)) - 0.35f * jaw) * (1f - exp(-dt * 7f))).coerceIn(-0.9f, 1.2f)
    }
    /** Chaque œil vise le même point : l'écart entre les deux pupilles est calculé ; un rien vers l'extérieur, car le museau cache le coin de l'œil et le ferait loucher. */
    private fun look() {
        val h = RunDino.HEAD * 16; for (q in 0..1) { val s0 = if (q == 0) 1f else -1f; spot(RunDino.HEAD, s0 * RunDino.EX, RunDino.EY, RunDino.EZ, p); val vx = at[0] - p[0]; val vy = at[1] - p[1]; val vz = at[2] - p[2]; val lx = world[h] * vx + world[h + 1] * vy + world[h + 2] * vz; val ly = world[h + 4] * vx + world[h + 5] * vy + world[h + 6] * vz; val lz = world[h + 8] * vx + world[h + 9] * vy + world[h + 10] * vz
            val c = cs(s0 * RunDino.EYAW); val sn0 = sn(s0 * RunDino.EYAW); var ox = lx * c - lz * sn0; val oz = lx * sn0 + lz * c; var oy = ly; val n = sqrt(ox * ox + oy * oy + oz * oz).coerceAtLeast(1e-4f); ox /= n; oy /= n; if (oz < 0f) { val u = sqrt(ox * ox + oy * oy).coerceAtLeast(1e-4f); ox /= u; oy /= u }
            ox += s0 * 0.17f; val r = sqrt(ox * ox + oy * oy); val lim = 0.60f; if (r > lim) { ox *= lim / r; oy *= lim / r }; gaze[q * 2] = ox; gaze[q * 2 + 1] = oy } }
    private fun build() {
        // d'abord à hauteur nulle, puis posé sur le pied le plus bas : il ne flotte jamais
        for (pass in 0..1) {
            for (i in 0 until RunDino.N) { val q = RunDino.PARENT[i]; val o = RunDino.PIVOT; MascotDraw.id(m); if (q < 0) { MascotDraw.translate(m, x, y - sink * scale, z); MascotDraw.rotY(m, PIF - yaw); MascotDraw.rotZ(m, lean); MascotDraw.scale(m, scale) } else System.arraycopy(world, q * 16, m, 0, 16)
                MascotDraw.translate(m, o[i * 3], o[i * 3 + 1], o[i * 3 + 2]); if (rot[i * 3 + 1] != 0f) MascotDraw.rotY(m, rot[i * 3 + 1])
                if (i == RunDino.LID_L || i == RunDino.LID_R) { val a = if (i == RunDino.LID_L) RunDino.EYAW else -RunDino.EYAW; MascotDraw.rotY(m, a); MascotDraw.rotX(m, rot[i * 3]); MascotDraw.rotY(m, -a) } else MascotDraw.rotX(m, rot[i * 3])
                if (rot[i * 3 + 2] != 0f) MascotDraw.rotZ(m, rot[i * 3 + 2]); MascotDraw.translate(m, -o[i * 3], -o[i * 3 + 1], -o[i * 3 + 2]); System.arraycopy(m, 0, world, i * 16, 16) }
            if (pass == 0) { var l = 9f; for (f in intArrayOf(RunDino.TOE_L, RunDino.TOE_R)) { val s = if (f == RunDino.TOE_L) 1f else -1f; for (e in 0..1) { spot(f, s * 0.76f, 0.02f, if (e == 0) 0.75f else -0.12f, p); l = min(l, (p[1] - y) / scale) } }; val was = sink; sink = was + l; if (abs(l) < 1e-4f) return }
        }
    }
    private val key = FloatArray(7 * 3); private val top = FloatArray(7 * 3); private val run = FloatArray(STEPS + 1); private val c0 = FloatArray(3); private val c1 = FloatArray(3); private val t0 = FloatArray(3); private val side = FloatArray(3); private val e0 = FloatArray(3); private val e1 = FloatArray(3)
    /** La courbe que suit la langue : trois points dans la gueule, quatre dehors ; [a] : les points, ou leurs dessus. */
    private fun along(a: FloatArray, u: Float, o: FloatArray) { val f = u.coerceIn(0f, 1f) * 6f; val i = min(5, f.toInt()); val w = f - i; for (c in 0..2) { val p1 = a[i * 3 + c]; val p2 = a[i * 3 + 3 + c]; val p0 = if (i > 0) a[i * 3 - 3 + c] else 2f * p1 - p2; val p3 = if (i < 5) a[i * 3 + 6 + c] else 2f * p2 - p1; o[c] = 0.5f * (2f * p1 + (p2 - p0) * w + (2f * p0 - 5f * p1 + 4f * p2 - p3) * w * w + (3f * p1 - p0 - 3f * p2 + p3) * w * w * w) } }
    /** Du fond de la gueule, par-dessus les dents de devant, puis là où [way] la mène : elle garde sa longueur le long de la courbe et ne traverse rien. */
    private fun tongue() {
        val out = tongue; spot(RunDino.JAW, 0f, RunDino.TY, RunDino.TZ, c0); spot(RunDino.JAW, 0f, RunDino.TY + 1f, RunDino.TZ, c1); val ux = (c1[0] - c0[0]) / scale; val uy = (c1[1] - c0[1]) / scale; val uz = (c1[2] - c0[2]) / scale
        for (i in 0..2) { spot(RunDino.JAW, 0f, RunDino.TY + (if (i == 1) 0.05f + 0.07f * out else if (i == 2) 0.03f + 0.21f * out else 0f), if (i == 0) RunDino.TZ else if (i == 1) 3.70f else 4.42f, c1); for (c in 0..2) key[i * 3 + c] = c1[c]; top[i * 3] = ux; top[i * 3 + 1] = uy; top[i * 3 + 2] = uz }
        if (out > 0.001f) for (c in 0..11) { key[9 + c] = way[c]; top[9 + c] = face[c] } else for (i in 3..6) for (c in 0..2) { key[i * 3 + c] = key[6 + c] + (key[6 + c] - key[3 + c]) * 0.3f * (i - 2); top[i * 3 + c] = top[c] }
        along(key, 0f, c0); for (i in 1..STEPS) { along(key, i / STEPS.toFloat(), c1); run[i] = run[i - 1] + sqrt((c1[0] - c0[0]) * (c1[0] - c0[0]) + (c1[1] - c0[1]) * (c1[1] - c0[1]) + (c1[2] - c0[2]) * (c1[2] - c0[2])); for (c in 0..2) c0[c] = c1[c] }
        val rest = 1.12f * scale; val len = lerp(min(rest, run[STEPS]), run[STEPS], out); val h = RunDino.HEAD * 16; for (c in 0..2) side[c] = world[h + c] / scale
        for (k in 0 until RunDino.LINKS) { val d = len * k / (RunDino.LINKS - 1); var i = 0; while (i < STEPS - 1 && run[i + 1] < d) i++; val u = (i + (d - run[i]) / max(1e-5f, run[i + 1] - run[i])) / STEPS
            along(key, u, c0); along(key, u - 0.02f, e0); along(key, u + 0.02f, e1); var l = 0f; for (c in 0..2) { t0[c] = e1[c] - e0[c]; l += t0[c] * t0[c] }; l = sqrt(l).coerceAtLeast(1e-6f); for (c in 0..2) t0[c] /= l; along(top, u, c1)
            // le côté est perpendiculaire à la marche et au dessus voulu ; il ne se retourne jamais d'un os au suivant
            var sx = c1[1] * t0[2] - c1[2] * t0[1]; var sy = c1[2] * t0[0] - c1[0] * t0[2]; var sz = c1[0] * t0[1] - c1[1] * t0[0]; l = sqrt(sx * sx + sy * sy + sz * sz); if (l < 0.05f) { sx = side[0]; sy = side[1]; sz = side[2] } else { sx /= l; sy /= l; sz /= l }; side[0] = sx; side[1] = sy; side[2] = sz
            val nx = t0[1] * sz - t0[2] * sy; val ny = t0[2] * sx - t0[0] * sz; val nz = t0[0] * sy - t0[1] * sx; val w = scale * lerp(1f, 1.25f, out * step01(0.35f, 0.7f, u)); val o = RunDino.link(k) * 16; val z = RunDino.TZ + k / (RunDino.LINKS - 1f)
            world[o] = sx * w; world[o + 1] = sy * w; world[o + 2] = sz * w; world[o + 3] = 0f; world[o + 4] = nx * w; world[o + 5] = ny * w; world[o + 6] = nz * w; world[o + 7] = 0f; world[o + 8] = t0[0] * len; world[o + 9] = t0[1] * len; world[o + 10] = t0[2] * len; world[o + 11] = 0f
            for (c in 0..2) world[o + 12 + c] = c0[c] - world[o + 4 + c] * RunDino.TY - world[o + 8 + c] * z; world[o + 15] = 1f }
    }
    /** Un point de la peau au repos, porté par l'os [b], dans le monde. */
    fun spot(b: Int, px: Float, py: Float, pz: Float, o: FloatArray) { val k = b * 16; for (i in 0..2) o[i] = world[k + i] * px + world[k + 4 + i] * py + world[k + 8 + i] * pz + world[k + 12 + i] }
}
