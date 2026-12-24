package com.goodbrainrot.app.ui.film

import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.clay
import com.goodbrainrot.app.ui.clay.glow
import com.goodbrainrot.app.ui.clay.palette
import com.goodbrainrot.app.ui.mascot.MascotGeo.ell
import com.goodbrainrot.app.ui.mascot.MascotGeo.len2
import com.goodbrainrot.app.ui.mascot.MascotGeo.smooth
import com.goodbrainrot.app.ui.mascot.MascotMesh
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Les jouets du film d'ouverture : la fusée, et ce qui n'existe que dans une autre 3D de l'appli (l'île, la route, l'arène, le livre). */
internal object FilmToys {
    private const val TAU = 2f * PI.toFloat()
    private val SIDES = intArrayOf(-1, 1)

    // ------------------------------------------------------------------------------- la fusée (le nez vers +z)
    /** Où la mascotte est assise. */
    const val SEAT_Y = 0.20f; const val SEAT_Z = -0.12f
    val ROCKET = Toy("f_rocket") { clay(0.044f) {
        form(0, 0f, 0f, 0f, 0.68f, 0.68f, 1.55f) { x, y, z -> max(ell(x, y, z, 0.66f, 0.66f, 1.52f), -1.16f - z) }
        form(1, 0f, 0f, 1.1f, 0.62f, 0.62f, 0.50f) { x, y, z -> max(ell(x, y, z + 1.1f, 0.675f, 0.675f, 1.545f), -0.16f - z) }
        ring(2, 0f, 0f, 0.92f, 0.520f, 0.066f, flat = false)
        ring(2, 0f, 0f, -0.86f, 0.540f, 0.066f, flat = false)
        // l'habitacle et son bourrelet
        ball(3, 0f, 0.60f, SEAT_Z, 0.52f, cut = true); ring(2, 0f, 0.50f, SEAT_Z, 0.50f, 0.105f)
        // les ailerons
        for (s in SIDES) { rod(1, s * 0.46f, -0.02f, -0.50f, s * 1.00f, -0.10f, -1.30f, 0.095f, 0.080f, blend = 0.05f); rod(1, s * 0.40f, -0.02f, -1.02f, s * 1.00f, -0.10f, -1.32f, 0.095f, 0.080f, blend = 0.05f); ball(1, s * 0.66f, -0.05f, -1.00f, 0.24f, 0.085f, 0.24f, blend = 0.06f) }
        rod(1, 0f, 0.42f, -0.80f, 0f, 0.98f, -1.34f, 0.090f, 0.080f, blend = 0.05f); rod(1, 0f, 0.36f, -1.08f, 0f, 0.98f, -1.36f, 0.090f, 0.080f, blend = 0.05f); ball(1, 0f, 0.62f, -1.10f, 0.085f, 0.22f, 0.20f, blend = 0.06f)
        disc(4, 0f, 0f, -1.22f, 0.36f, 0.13f, 0.03f); ring(4, 0f, 0f, -1.34f, 0.33f, 0.070f, flat = false); disc(3, 0f, 0f, -1.40f, 0.25f, 0.07f, 0.01f, cut = true)
        for (s in SIDES) { ball(2, s * 0.555f, 0.02f, 0.46f, 0.09f, 0.185f, 0.185f); ball(5, s * 0.600f, 0.02f, 0.46f, 0.075f, 0.130f, 0.130f) }
    } }
    val ROCKET_PAL = palette(0xFFF4E4 to 1.4f, 0xF2473F to 1.6f, 0xFFFFFF to 1.3f, 0x5A3550 to 0.4f, 0xFFC23A to 1.5f, 0x55B8FF to 1.9f)
    /** Une goutte de feu, la pointe vers -z ; deux l'une dans l'autre. */
    val FLAME = Toy("f_flame") { clay(0.045f) { rod(0, 0f, 0f, -0.14f, 0f, 0f, -0.46f, 0.27f, 0.235f); rod(0, 0f, 0f, -0.46f, 0f, 0.03f, -0.82f, 0.235f, 0.10f, blend = 0.10f); rod(0, 0f, 0.03f, -0.82f, 0f, 0f, -1.12f, 0.10f, 0.02f, blend = 0.08f) } }
    val FLAME_OUT = palette(0xFF7A1F to glow(1f)); val FLAME_IN = palette(0xFFE46A to glow(1f))

    // ------------------------------------------------------------------------------- ce qu'on revoit partout
    val CLOUD = Toy("f_cloud") { clay(0.105f) {
        ball(0, 0f, 0.10f, 0f, 0.78f, 0.62f, 0.60f, blend = 0.10f); ball(0, -0.82f, -0.08f, 0.05f, 0.56f, 0.44f, 0.46f, blend = 0.16f); ball(0, 0.80f, -0.05f, -0.02f, 0.62f, 0.50f, 0.50f, blend = 0.16f)
        ball(0, 0.32f, 0.36f, 0.08f, 0.50f, 0.42f, 0.44f, blend = 0.12f); ball(0, -0.36f, 0.26f, 0.10f, 0.46f, 0.40f, 0.42f, blend = 0.12f); ball(0, 1.32f, -0.20f, 0f, 0.34f, 0.27f, 0.30f, blend = 0.14f); ball(0, -1.32f, -0.22f, 0f, 0.32f, 0.25f, 0.28f, blend = 0.14f)
    } }
    val CLOUD_PAL = palette(0xFFFFFF to 0.35f); val CLOUD_PINK = palette(0xFFDDE6 to 0.35f)
    /** Une planète pêche, son anneau. */
    val PLANET = Toy("f_planet") { clay(0.07f) { ball(0, 0f, 0f, 0f, 0.80f); for (k in 0 until 7) { val a = k * 2.4f; val h = -0.7f + 0.23f * k; val r = sqrt(1f - h * h); ball(1, 0.80f * r * cos(a), 0.80f * h, 0.80f * r * sin(a), 0.20f, 0.20f, 0.20f, cut = true) }; ring(2, 0f, 0f, 0f, 1.22f, 0.065f, roll = 0.35f) } }
    val PLANET_PAL = palette(0xFFC2A0 to 0.9f, 0xF39A86 to 0.5f, 0xFFF0D8 to 1.2f); val PLANET_PAL2 = palette(0xD9B8F5 to 0.9f, 0xB48FE0 to 0.5f, 0xFFE3F0 to 1.2f)

    // ------------------------------------------------------------------------------- le jardin
    /** Une surface tracée point par point ; [f] écrit la place (0 à 2), la lumière qui y arrive (3) et la matière (4). */
    inline fun surface(nu: Int, nv: Int, f: (Float, Float, FloatArray) -> Unit): MascotMesh {
        val w = nu + 1; val h = nv + 1; val v = FloatArray(w * h * 8); val o = FloatArray(5); val a = FloatArray(3); val b = FloatArray(3); val e = 0.002f
        for (j in 0 until h) for (i in 0 until w) {
            val u = i / nu.toFloat(); val t = j / nv.toFloat(); val q = (j * w + i) * 8
            f(min(1f, u + e), t, o); for (k in 0..2) a[k] = o[k]; f(max(0f, u - e), t, o); for (k in 0..2) a[k] -= o[k]
            f(u, min(1f, t + e), o); for (k in 0..2) b[k] = o[k]; f(u, max(0f, t - e), o); for (k in 0..2) b[k] -= o[k]
            f(u, t, o); for (k in 0..2) v[q + k] = o[k]
            val nx = a[1] * b[2] - a[2] * b[1]; val ny = a[2] * b[0] - a[0] * b[2]; val nz = a[0] * b[1] - a[1] * b[0]; val l = sqrt(nx * nx + ny * ny + nz * nz)
            if (l < 1e-9f) v[q + 4] = 1f else { v[q + 3] = nx / l; v[q + 4] = ny / l; v[q + 5] = nz / l }; v[q + 6] = o[3]; v[q + 7] = o[4]
        }
        val ix = ShortArray(nu * nv * 6); var n = 0
        for (j in 0 until nv) for (i in 0 until nu) { val p = j * w + i; for (c in intArrayOf(p, p + 1, p + w + 1, p, p + w + 1, p + w)) ix[n++] = c.toShort() }
        return MascotMesh(v, ix)
    }
    /** Mélange des matières [a] et [b], de 0 à 1. */
    fun blend(a: Int, b: Int, k: Float): Float = a + b * 8f + 64f * (k.coerceIn(0f, 1f) * 32f + 0.5f).toInt().coerceAtMost(32)

    fun lawn(x: Float, z: Float): Float = 0.9f * smooth((-z - 4f) / 9f) + 0.55f * sin(x * 0.42f + 0.6f) * smooth((-z - 2.5f) / 6f) + 0.10f * sin(x * 0.9f) * cos(z * 0.7f) * smooth((abs(x) + abs(z) - 2.5f) / 4f)
    val LAWN = Toy("f_lawn") { surface(64, 78) { u, t, o -> val x = (u - 0.5f) * 40f; val z = 22f - t * 45f; o[0] = x; o[1] = lawn(x, z); o[2] = z; o[3] = 1f; o[4] = blend(0, 1, 0.5f + 0.5f * sin((x * 0.8f + z * 0.35f) * 1.6f)) } }
    val LAWN_PAL = palette(0x8AD46C to 0.10f, 0x74C75E to 0.10f)
    val FLOWER = Toy("f_flower") { clay(0.030f) {
        rod(2, 0f, 0f, 0f, 0.02f, 0.62f, 0f, 0.035f, 0.030f); ball(2, 0.13f, 0.22f, 0.02f, 0.13f, 0.045f, 0.07f, roll = 0.5f, blend = 0.02f); ball(2, -0.12f, 0.32f, 0f, 0.12f, 0.042f, 0.065f, roll = -0.5f, blend = 0.02f)
        for (k in 0 until 6) { val a = k * TAU / 6; ball(0, 0.02f + 0.185f * cos(a), 0.70f + 0.185f * sin(a), 0.03f, 0.125f, 0.125f, 0.055f, blend = 0.02f) }; ball(1, 0.02f, 0.70f, 0.07f, 0.115f, 0.115f, 0.075f)
    } }
    val FLOWER_PALS = listOf(0xFF6F91, 0xFFFFFF, 0xFFB03A, 0xB58CFF, 0xFF5A5A).map { palette(it to 0.7f, (if (it == 0xFFB03A) 0xA5532B else 0xFFCB3D) to 0.7f, 0x46A650 to 0.35f) }
    /** Un lapin taillé dans un buisson, comme ceux du Jardinier Zen. */
    val HEDGE = Toy("f_hedge") { clay(0.085f) {
        box(1, 0f, 0.28f, 0f, 0.95f, 0.28f, 0.80f, 0.10f); box(2, 0f, 0.58f, 0f, 1.02f, 0.09f, 0.87f, 0.06f)
        fun leaf(x: Float, y: Float, z: Float, a: Float, b: Float = a, c: Float = a, roll: Float = 0f) = form(0, x, y, z, a * 1.12f, b * 1.12f, c * 1.12f, roll = roll, blend = 0.10f) { p, q, r -> ell(p, q, r, a, b, c) + 0.022f * sin(p * 17f) * sin(q * 17f + 1f) * sin(r * 17f + 2f) }
        leaf(0f, 1.28f, 0f, 0.78f, 0.80f, 0.68f); leaf(0f, 2.36f, 0.10f, 0.62f, 0.58f, 0.56f); for (s in SIDES) { leaf(s * 0.27f, 3.18f, 0f, 0.19f, 0.56f, 0.15f, roll = -s * 0.16f); leaf(s * 0.48f, 0.80f, 0.52f, 0.28f, 0.22f, 0.36f); leaf(s * 0.60f, 1.45f, 0.44f, 0.20f, 0.34f, 0.20f, roll = s * 0.4f) }
        for (s in SIDES) ball(3, s * 0.21f, 2.46f, 0.60f, 0.075f); ball(4, 0f, 2.28f, 0.68f, 0.085f, 0.06f, 0.05f)
    } }
    val HEDGE_PAL = palette(0x4FB257 to 0.25f, 0xE98A5E to 0.6f, 0xF7A87E to 0.6f, 0x2E2438 to 1.6f, 0xFF8FA8 to 1f)
    val MUSHROOM = Toy("f_mushroom") { clay(0.032f) { cyl(1, 0f, 0.20f, 0f, 0.15f, 0.20f, 0.05f, top = 0.12f); form(0, 0f, 0.42f, 0f, 0.42f, 0.32f, 0.42f) { x, y, z -> max(ell(x, y, z, 0.40f, 0.30f, 0.40f), -0.03f - y) }
        for (k in 0 until 6) { val a = k * TAU / 5; val r = if (k == 5) 0f else 0.27f; val y = if (k == 5) 0.72f else 0.63f; ball(1, r * cos(a), y, r * sin(a), 0.075f, 0.045f, 0.075f) } } }
    val MUSHROOM_PAL = palette(0xF2524A to 1.4f, 0xFFF6E6 to 0.6f)
    /** Une aile de papillon ; l'autre est la même, retournée. */
    val WING = Toy("f_wing") { clay(0.022f) { ball(0, 0.20f, 0f, -0.10f, 0.20f, 0.020f, 0.17f); ball(0, 0.15f, 0f, 0.14f, 0.15f, 0.020f, 0.13f, blend = 0.03f); ball(1, 0.22f, 0.010f, -0.10f, 0.09f, 0.020f, 0.08f); rod(2, 0f, 0f, -0.20f, 0f, 0f, 0.20f, 0.030f) } }
    val WING_PALS = listOf(palette(0xFFB43C to 0.6f, 0xFFF0B8 to 0.6f, 0x4A3550 to 0.4f), palette(0x6FB8FF to 0.6f, 0xE2F3FF to 0.6f, 0x4A3550 to 0.4f), palette(0xFF86B4 to 0.6f, 0xFFE3EE to 0.6f, 0x4A3550 to 0.4f))

    // ------------------------------------------------------------------------------- l'île
    /** Le relief de l'île, à [r] du milieu dans la direction [a]. */
    fun shore(a: Float) = 5.6f + 0.55f * sin(a * 2f + 0.6f) + 0.35f * sin(a * 3f + 2f) + 0.16f * sin(a * 7f)
    fun isle(x: Float, z: Float): Float {
        val r = len2(x, z); val a = atan2(z, x); val e = shore(a) - r
        val beach = 0.55f * smooth((e + 0.7f) / 2.0f) - 0.25f; val m = len2(x + 0.9f, z + 2.3f); val h = 3.1f * exp(-m * m / 1.7f) + 0.55f * exp(-((x - 2.7f) * (x - 2.7f) + (z + 1.4f) * (z + 1.4f)) / 2.2f)
        return beach + h * (1f + 0.05f * sin(a * 9f)) * smooth(e / 1.5f)
    }
    val ISLE = Toy("f_isle") { surface(96, 40) { u, t, o -> val a = u * TAU; val r = (shore(a) + 0.75f) * t; val x = r * cos(a); val z = r * sin(a); val y = isle(x, z); val e = shore(a) - r
        o[0] = x; o[1] = y; o[2] = z; o[3] = 1f
        o[4] = if (y > 1.95f) blend(2, 3, smooth((y - 2.05f - 0.16f * sin(a * 11f)) / 0.14f)) else if (y > 1.0f) blend(1, 2, smooth((y - 1.15f) / 0.5f)) else blend(0, 1, smooth((e - 1.05f - 0.12f * sin(a * 9f)) / 0.14f)) } }
    val ISLE_PAL = palette(0xFFE3AE to 0.2f, 0x86CF68 to 0.12f, 0xB59A86 to 0.2f, 0xFFFFFF to 0.5f)
    /** La mer, jusqu'à l'horizon : de l'eau claire près du bord, et des vagues qui accrochent la lumière. */
    val SEA = Toy("f_sea") { surface(120, 70) { u, t, o -> val a = u * TAU; val r = 0.4f + 70f * t * t * t; val x = r * cos(a); val z = r * sin(a); o[0] = x; o[2] = z
        o[1] = 0.035f * sin(x * 1.9f + 0.8f * sin(z * 0.9f)) * sin(z * 1.7f + 0.6f * sin(x * 1.1f)); o[3] = 1f; o[4] = if (r < 9f) blend(0, 1, smooth((r - 5.6f) / 3.2f)) else blend(1, 2, smooth((r - 9f) / 40f)) } }
    val SEA_PAL = palette(0x9BEBE0 to 0.7f, 0x3EC3D2 to 1.1f, 0x5FCFE0 to 0.6f)
    val FOAM = Toy("f_foam") { surface(150, 4) { u, t, o -> val a = u * TAU; val r = shore(a) + 0.02f + (0.20f + 0.05f * sin(a * 23f)) * t; o[0] = r * cos(a); o[1] = 0.045f + 0.03f * sin(t * 3.14f); o[2] = r * sin(a); o[3] = 1f; o[4] = 0f } }
    val FOAM_PAL = palette(0xFFFFFF to 0.5f)
    val HUT = Toy("f_hut") { clay(0.042f) { box(0, 0f, 0.36f, 0f, 0.42f, 0.38f, 0.36f, 0.05f); form(1, 0f, 0.98f, 0f, 0.62f, 0.34f, 0.52f) { x, y, z -> val a = (abs(x) * 0.60f + (y + 0.30f) * 0.56f - 0.336f) / 0.82f; max(max(a, -0.30f - y), abs(z) - 0.46f) - 0.03f }
        box(2, 0f, 0.26f, 0.36f, 0.12f, 0.24f, 0.03f, 0.03f); box(3, -0.26f, 0.44f, 0.36f, 0.075f, 0.08f, 0.02f, 0.015f); box(3, 0.26f, 0.44f, 0.36f, 0.075f, 0.08f, 0.02f, 0.015f); box(0, 0.26f, 1.12f, -0.10f, 0.08f, 0.24f, 0.08f, 0.02f) } }
    val HUT_PALS = listOf(palette(0xFFF3DF to 0.5f, 0xF26A5C to 0.8f, 0xA9683E to 0.4f, 0x8AD4FF to 1.4f), palette(0xFFE7F0 to 0.5f, 0x5AA9F0 to 0.8f, 0xA9683E to 0.4f, 0xFFE28A to glow(0.6f)), palette(0xEFFBEF to 0.5f, 0xFFB23E to 0.8f, 0xA9683E to 0.4f, 0x8AD4FF to 1.4f))
    val LIGHTHOUSE = Toy("f_lighthouse") { clay(0.050f) { for (k in 0 until 5) cyl(k % 2, 0f, 0.26f + 0.46f * k, 0f, 0.46f - 0.052f * k, 0.235f, 0.02f, top = 0.41f - 0.052f * k); cyl(2, 0f, 2.42f, 0f, 0.36f, 0.05f, 0.03f); cyl(3, 0f, 2.64f, 0f, 0.19f, 0.20f, 0.03f); cyl(0, 0f, 2.98f, 0f, 0.31f, 0.15f, 0.04f, top = 0.03f); ball(2, 0f, 3.15f, 0f, 0.06f) } }
    val LIGHTHOUSE_PAL = palette(0xF2524A to 1.1f, 0xFFFFFF to 0.9f, 0x4F5B7A to 0.8f, 0xFFE99A to glow(1f))
    val PALM = Toy("f_palm") { clay(0.050f) { rod(1, 0f, 0f, 0f, 0.14f, 0.62f, 0f, 0.105f, 0.085f, blend = 0.03f); rod(1, 0.14f, 0.62f, 0f, 0.38f, 1.24f, 0f, 0.085f, 0.070f, blend = 0.03f)
        for (k in 0 until 7) { val a = k * TAU / 7; val c = cos(a); val s = sin(a); rod(0, 0.40f, 1.27f, 0f, 0.40f + 0.36f * c, 1.42f, 0.36f * s, 0.050f, 0.090f, blend = 0.03f); rod(0, 0.40f + 0.36f * c, 1.42f, 0.36f * s, 0.40f + 0.78f * c, 1.08f, 0.78f * s, 0.090f, 0.030f, blend = 0.03f) }
        for (k in 0..2) ball(2, 0.40f + 0.12f * cos(k * 2.1f), 1.18f, 0.12f * sin(k * 2.1f), 0.085f) } }
    val PALM_PAL = palette(0x4DBB5A to 0.4f, 0xC58E58 to 0.3f, 0x8A5A38 to 0.6f)
    val BOAT = Toy("f_boat") { clay(0.045f) { form(0, 0f, 0.16f, 0f, 0.42f, 0.26f, 0.86f) { x, y, z -> max(ell(x, y - 0.18f, z, 0.40f, 0.46f, 0.84f), max(y - 0.10f, -0.24f - y)) - 0.02f }; box(2, 0f, 0.26f, 0f, 0.36f, 0.035f, 0.66f, 0.03f); rod(3, 0f, 0.2f, 0.05f, 0f, 1.75f, 0.05f, 0.035f)
        form(1, 0.02f, 1.02f, -0.32f, 0.06f, 0.66f, 0.36f) { x, y, z -> val e = max(-z - 0.30f + (y + 0.60f) * 0.50f, max(z - 0.30f, abs(y) - 0.60f)) * 0.85f; max(e, abs(x) - 0.018f) - 0.016f }; box(0, 0f, 1.72f, 0.20f, 0.018f, 0.09f, 0.14f, 0.015f) } }
    val BOAT_PAL = palette(0xF2524A to 1.2f, 0xFFFFFF to 0.5f, 0xE0AE72 to 0.4f, 0x9A6A44 to 0.3f)
    /** Une montgolfière à côtes. */
    val AIRSHIP = Toy("f_airship") { clay(0.070f) {
        form(0, 0f, 0.55f, 0f, 1.00f, 1.15f, 1.00f) { x, y, z -> val t = ((y + 1.05f) / 2.05f).coerceIn(0f, 1f); val r = 0.96f * sqrt(max(0f, t)) * sqrt(max(0f, 1f - t * t * t)) * 1.06f + 0.10f * (1f - t); val a = atan2(z, x); max((len2(x, z) - r * (1f + 0.022f * abs(cos(a * 4f)))) * 0.62f, abs(y) - 1.06f) }
        form(1, 0f, 0.55f, 0f, 1.02f, 1.15f, 1.02f) { x, y, z -> val t = ((y + 1.05f) / 2.05f).coerceIn(0f, 1f); val r = 0.975f * sqrt(max(0f, t)) * sqrt(max(0f, 1f - t * t * t)) * 1.06f + 0.10f * (1f - t); val a = atan2(z, x); max(max((len2(x, z) - r * (1f + 0.022f * abs(cos(a * 4f)))) * 0.62f, abs(y) - 1.06f), 0.35f * r * -cos(a * 4f) * 0.4f) }
        box(2, 0f, -1.02f, 0f, 0.20f, 0.15f, 0.20f, 0.05f); for (s in SIDES) for (c in SIDES) rod(3, s * 0.16f, -0.92f, c * 0.16f, s * 0.24f, -0.50f, c * 0.24f, 0.018f) } }
    val AIRSHIP_PAL = palette(0xFF6F8E to 1.1f, 0xFFF3E0 to 0.9f, 0xC58A50 to 0.4f, 0x8A5A38 to 0.3f)

    // ------------------------------------------------------------------------------- la route arc-en-ciel
    private val WAY = floatArrayOf(0f, 0f, 8f, 0f, 0f, 0f, 1.6f, 0.4f, -9f, 5.0f, 1.8f, -18f, 3.4f, 1.2f, -28f, -3.2f, 0.4f, -36f, -6.2f, 1.6f, -46f, -2.0f, 3.6f, -56f, 5.0f, 4.2f, -66f, 9.0f, 3.0f, -78f)
    const val WAY_LAST = 9
    /** La route : l'axe à [s] (0 à [WAY_LAST]), écrit dans [o]. */
    fun way(s: Float, o: FloatArray) {
        val i = s.toInt().coerceIn(0, WAY_LAST - 1); val t = s - i
        for (k in 0..2) { fun p(j: Int): Float { val n = WAY.size / 3; return if (j < 0) 2 * WAY[k] - WAY[3 + k] else if (j >= n) 2 * WAY[(n - 1) * 3 + k] - WAY[(n - 2) * 3 + k] else WAY[j * 3 + k] }
            val a = p(i - 1); val b = p(i); val c = p(i + 1); val d = p(i + 2); o[k] = b + 0.5f * t * ((c - a) + t * ((2 * a - 5 * b + 4 * c - d) + t * (3 * (b - c) + d - a))) }
    }
    /** Penchant de la route dans ses virages, et sa direction : [o] reçoit la droite (0 à 2) et le haut (3 à 5). */
    fun frame(s: Float, o: FloatArray) {
        val a = FloatArray(3); val b = FloatArray(3); val c = FloatArray(3); val e = 0.10f; way(max(0f, s - e), a); way(s.coerceIn(0f, WAY_LAST.toFloat()), c); way(min(WAY_LAST.toFloat(), s + e), b)
        var dx = b[0] - a[0]; var dy = b[1] - a[1]; var dz = b[2] - a[2]; var l = sqrt(dx * dx + dy * dy + dz * dz); dx /= l; dy /= l; dz /= l
        val turn = ((b[0] - c[0]) * (c[2] - a[2]) - (b[2] - c[2]) * (c[0] - a[0])) / (l * l); val roll = (turn * 6f).coerceIn(-0.45f, 0.45f)
        var rx = -dz; var rz = dx; l = sqrt(rx * rx + rz * rz); rx /= l; rz /= l; val ux = -rz * dy; val uy = rz * dx - rx * dz; val uz = rx * dy; val co = cos(roll); val si = sin(roll); val f = if (uy < 0f) -1f else 1f
        o[0] = rx * co + ux * f * si; o[1] = uy * f * si; o[2] = rz * co + uz * f * si; o[3] = ux * f * co - rx * si; o[4] = uy * f * co; o[5] = uz * f * co - rz * si
    }
    const val WAY_HALF = 2.5f
    /** Sept rubans, deux bourrelets blancs : un profil plat, arrondi sur les bords, tiré le long de l'axe. */
    val ROAD = Toy("f_road") {
        val c = FloatArray(3); val q = FloatArray(6); val n = 7
        val px = ArrayList<Float>(); val py = ArrayList<Float>(); val pm = ArrayList<Int>()
        fun pt(x: Float, y: Float, m: Int) { px.add(x); py.add(y); pm.add(m) }
        for (k in 0..8) { val a = PI.toFloat() * (1.35f - 1.35f * k / 8f); pt(-WAY_HALF - 0.12f + 0.24f * cos(a) , 0.10f + 0.24f * sin(a), 7) }
        for (k in 0 until n) { pt(-WAY_HALF + 2 * WAY_HALF * k / n, 0.05f, k); pt(-WAY_HALF + 2 * WAY_HALF * (k + 1) / n, 0.05f, k) }
        for (k in 0..8) { val a = PI.toFloat() * (1f - 1.35f * k / 8f); pt(WAY_HALF + 0.12f + 0.24f * cos(a), 0.10f + 0.24f * sin(a), 7) }
        pt(WAY_HALF, -0.18f, 7); pt(-WAY_HALF, -0.18f, 7); val m = px.size; val seg = 230
        val v = FloatArray((seg + 1) * m * 8); val ix = ShortArray(seg * (m - 1) * 6); var z = 0
        for (i in 0..seg) { val s = WAY_LAST * i / seg.toFloat(); way(s, c); frame(s, q)
            for (j in 0 until m) { val x = px[j]; val y = py[j]; val o = (i * m + j) * 8; val a = max(0, j - 1).let { if (pm[it] != pm[j]) j else it }; val b = min(m - 1, j + 1).let { if (pm[it] != pm[j]) j else it }; val ex = px[b] - px[a]; val ey = py[b] - py[a]; val l = max(1e-6f, len2(ex, ey)); val nx = -ey / l; val ny = ex / l
                for (k in 0..2) { v[o + k] = c[k] + q[k] * x + q[3 + k] * y; v[o + 3 + k] = q[k] * nx + q[3 + k] * ny }; v[o + 6] = 1f; v[o + 7] = pm[j] * 9f } }
        for (i in 0 until seg) for (j in 0 until m - 1) { val p = i * m + j; for (c0 in intArrayOf(p, p + 1, p + m + 1, p, p + m + 1, p + m)) ix[z++] = c0.toShort() }
        MascotMesh(v, ix)
    }
    val ROAD_PAL = palette(0xFF5A6E to 0.9f, 0xFF9A3E to 0.9f, 0xFFD83E to 0.9f, 0x5ED37A to 0.9f, 0x45B4FF to 0.9f, 0x7C7BFF to 0.9f, 0xC274F2 to 0.9f, 0xFFFFFF to 1.2f)
    /** Un petit bolide tout rond, sans visage ; le lapin est assis dedans. */
    val KART = Toy("f_kart") { clay(0.050f) {
        box(0, 0f, 0.36f, 0f, 0.46f, 0.17f, 0.95f, 0.13f); ball(0, 0f, 0.42f, 0.78f, 0.44f, 0.22f, 0.42f, blend = 0.10f); box(1, 0f, 0.36f, 0.05f, 0.62f, 0.09f, 0.42f, 0.08f, blend = 0.04f); ball(3, 0f, 0.62f, -0.12f, 0.34f, 0.24f, 0.40f, cut = true)
        box(1, 0f, 0.92f, -1.02f, 0.62f, 0.05f, 0.18f, 0.05f); for (s in SIDES) rod(2, s * 0.36f, 0.48f, -0.86f, s * 0.36f, 0.90f, -1.02f, 0.045f); box(2, 0f, 0.24f, 1.08f, 0.58f, 0.06f, 0.10f, 0.05f); for (s in SIDES) ball(4, s * 0.26f, 0.46f, 1.10f, 0.10f); for (s in SIDES) disc(5, s * 0.22f, 0.36f, -1.00f, 0.09f, 0.12f, 0.02f)
    } }
    val KART_PALS = listOf(palette(0x35C6C0 to 1.4f, 0xFFD23F to 1.2f, 0x3E4664 to 0.8f, 0x4A3A55 to 0.4f, 0xFFF3B8 to 1.6f, 0xB8C0D4 to 1.6f), palette(0xFF8A3D to 1.4f, 0xFFFFFF to 1.2f, 0x3E4664 to 0.8f, 0x4A3A55 to 0.4f, 0xFFF3B8 to 1.6f, 0xB8C0D4 to 1.6f))
    val WHEEL = Toy("f_wheel") { clay(0.040f) { cyl(0, 0f, 0f, 0f, 0.31f, 0.155f, 0.09f); cyl(1, 0f, 0f, 0f, 0.17f, 0.175f, 0.03f); for (k in 0 until 10) { val a = k * TAU / 10; box(0, 0.30f * cos(a), 0f, 0.30f * sin(a), 0.04f, 0.13f, 0.04f, 0.02f, blend = 0.02f) } } }
    val WHEEL_PAL = palette(0x3A3450 to 0.5f, 0xFFD23F to 1.2f)
    /** Une peluche : lapin ou ourson, selon ses oreilles. */
    private fun plush(ears: Int, h: Float) = clay(h) {
        ball(0, 0f, 0.44f, 0f, 0.40f, 0.44f, 0.36f, blend = 0.06f); ball(1, 0f, 0.42f, 0.14f, 0.27f, 0.32f, 0.25f, blend = 0.02f); ball(0, 0f, 1.05f, 0.03f, 0.43f, 0.38f, 0.38f, blend = 0.06f)
        for (s in SIDES) {
            if (ears == 0) { ball(0, s * 0.17f, 1.66f, -0.02f, 0.105f, 0.36f, 0.085f, roll = -s * 0.14f, blend = 0.05f); ball(1, s * 0.17f, 1.66f, 0.055f, 0.058f, 0.27f, 0.040f, roll = -s * 0.14f) } else { ball(0, s * 0.33f, 1.38f, 0f, 0.15f, 0.15f, 0.09f, blend = 0.03f); ball(1, s * 0.33f, 1.38f, 0.07f, 0.085f, 0.085f, 0.05f) }
            ball(0, s * 0.40f, 0.62f, 0.10f, 0.13f, 0.24f, 0.13f, roll = s * 0.9f, blend = 0.05f); ball(0, s * 0.20f, 0.08f, 0.10f, 0.16f, 0.13f, 0.20f, blend = 0.05f)
            ball(2, s * 0.155f, 1.09f, 0.375f, 0.052f, 0.066f, 0.045f); ball(3, s * 0.27f, 0.96f, 0.31f, 0.075f, 0.05f, 0.05f)
        }
        ball(1, 0f, 0.96f, 0.34f, 0.145f, 0.10f, 0.10f, blend = 0.02f); ball(2, 0f, 1.005f, 0.435f, 0.050f, 0.034f, 0.032f)
    }
    val RABBIT = Toy("f_rabbit") { plush(0, 0.046f) }
    val BEAR = Toy("f_bear") { plush(1, 0.046f) }
    /** La même, vue de loin : la foule. */
    val FAN = Toy("f_fan") { plush(1, 0.090f) }
    val FAN2 = Toy("f_fan2") { plush(0, 0.090f) }
    val PLUSH_PALS = listOf(0xFFFFFF, 0xFF9A5A, 0x6FD0A0, 0xFFD24D, 0xFF8FB4, 0x7FB8FF, 0xBB95F5).map { palette(it to 0.25f, (if (it == 0xFFFFFF) 0xFFC9D8 else 0xFFF3E2) to 0.25f, 0x2E2438 to 1.6f, 0xFF8FA0 to 0.3f) }
    /** Un grand cerceau d'étoiles au-dessus de la route. */
    val HOOP = Toy("f_hoop") { clay(0.105f) { ring(0, 0f, 0f, 0f, 3.35f, 0.17f, flat = false); for (k in 0 until 14) { val a = k * TAU / 14; ball(1 + k % 3, 3.35f * cos(a), 3.35f * sin(a), 0f, 0.30f) } } }
    val HOOP_PAL = palette(0xFFFFFF to 1.2f, 0xFFD23F to glow(0.55f), 0xFF7FB0 to glow(0.45f), 0x6FD3FF to glow(0.45f))
    /** Une île qui flotte, son arbre rond. */
    val ISLET = Toy("f_islet") { clay(0.11f) { cyl(1, 0f, -0.55f, 0f, 0.25f, 0.62f, 0.12f, top = 1.15f); cyl(0, 0f, 0.12f, 0f, 1.32f, 0.17f, 0.13f, blend = 0.05f); rod(2, 0.35f, 0.2f, 0f, 0.35f, 0.9f, 0f, 0.12f); ball(0, 0.35f, 1.30f, 0f, 0.62f, blend = 0.03f); ball(0, -0.55f, 0.36f, 0.35f, 0.32f, blend = 0.06f); for (k in 0..3) ball(3, 0.35f + 0.5f * cos(k * 1.7f), 1.35f + 0.25f * sin(k * 2.3f), 0.42f, 0.13f) } }
    val ISLET_PAL = palette(0x7FD37A to 0.3f, 0xB78CC9 to 0.3f, 0x9A6A44 to 0.3f, 0xFF7E96 to 0.9f)

    // ------------------------------------------------------------------------------- l'arène
    val RINGSIDE = Toy("f_ringside") { clay(0.125f) { cyl(0, 0f, 0.20f, 0f, 3.9f, 0.20f, 0.06f); ring(1, 0f, 0.44f, 0f, 3.9f, 0.30f, blend = 0.04f); ring(2, 0f, 0.42f, 0f, 2.3f, 0.07f, blend = 0.05f) } }
    val RINGSIDE_PAL = palette(0xFFD65A to 0.7f, 0xFF7FA6 to 1.3f, 0xFFF4D8 to 0.8f)
    /** Trois gradins en demi-cercle et le mur derrière, d'un seul tenant. */
    val STANDS = Toy("f_stands") {
        val r = floatArrayOf(5.0f, 5.0f, 5.18f, 6.45f, 6.45f, 6.45f, 6.63f, 7.9f, 7.9f, 7.9f, 8.08f, 9.5f, 9.5f, 9.5f, 9.5f, 9.78f); val y = floatArrayOf(0f, 0.72f, 0.90f, 0.90f, 0.90f, 1.72f, 1.90f, 1.90f, 1.90f, 2.72f, 2.90f, 2.90f, 2.90f, 8.0f, 8.0f, 8.3f); val m = intArrayOf(0, 0, 0, 1, 2, 2, 2, 1, 3, 3, 3, 1, 4, 4, 5, 5)
        val n = 88; val w = r.size; val v = FloatArray((n + 1) * w * 8); val ix = ShortArray(n * (w - 1) * 6); var q = 0
        for (i in 0..n) { val a = PI.toFloat() * (0.80f + 1.40f * i / n); val c = cos(a); val s = sin(a)
            for (j in 0 until w) { val o = (i * w + j) * 8; val b = min(w - 1, j + 1).let { if (r[it] == r[j] && y[it] == y[j]) j else it }; val e = if (b == j) max(0, j - 1) else j; val er = r[b] - r[e]; val ey = y[b] - y[e]; val l = max(1e-6f, len2(er, ey))
                v[o] = r[j] * c; v[o + 1] = y[j]; v[o + 2] = r[j] * s; v[o + 3] = -ey / l * c; v[o + 4] = er / l; v[o + 5] = -ey / l * s; v[o + 6] = if (j in listOf(3, 7, 11)) 0.35f else 1f; v[o + 7] = m[j] * 9f } }
        for (i in 0 until n) for (j in 0 until w - 1) { if (r[j] == r[j + 1] && y[j] == y[j + 1]) continue; val p = i * w + j; for (c0 in intArrayOf(p, p + 1, p + w + 1, p, p + w + 1, p + w)) ix[q++] = c0.toShort() }
        MascotMesh(v, ix.copyOf(q))
    }
    val STANDS_PAL = palette(0xFFB3C8 to 0.6f, 0xFFF1E4 to 0.3f, 0xA9DDF5 to 0.6f, 0xC9B2F2 to 0.6f, 0xFFE9C9 to 0.2f, 0xFFFFFF to 0.8f)
    /** Une fenêtre en arche, posée sur le mur. */
    val ARCHWAY = Toy("f_archway") { clay(0.085f) { form(1, 0f, 1.0f, 0f, 0.80f, 1.35f, 0.14f) { x, y, z -> val a = if (y > 0.40f) len2(x, y - 0.40f) - 0.72f else max(abs(x) - 0.72f, -1.15f - y); max(a, abs(z) - 0.09f) }
        form(0, 0f, 1.0f, 0.06f, 0.62f, 1.18f, 0.14f) { x, y, z -> val a = if (y > 0.40f) len2(x, y - 0.40f) - 0.54f else max(abs(x) - 0.54f, -0.98f - y); max(a, abs(z) - 0.09f) } } }
    val ARCHWAY_PALS = listOf(palette(0xB79BF0 to 0.6f, 0xFFFFFF to 0.6f), palette(0x9FDCF7 to 0.8f, 0xFFFFFF to 0.6f))
    /** Une massue en mousse, comme celles de l'arène. */
    val CLUB = Toy("f_club") { clay(0.040f) { rod(1, 0f, 0f, 0f, 0f, 0.42f, 0f, 0.055f); rod(0, 0f, 0.46f, 0f, 0f, 1.06f, 0f, 0.15f, 0.19f, blend = 0.02f); ring(2, 0f, 0.62f, 0f, 0.165f, 0.035f); ring(2, 0f, 0.92f, 0f, 0.185f, 0.035f) } }
    val CLUB_PAL = palette(0x4FB0FF to 1.1f, 0xFFF3E0 to 0.8f, 0xFFFFFF to 1f)

    // ------------------------------------------------------------------------------- le livre animé
    /** Hauteur d'une page à [x] du pli. */
    fun page(x: Float): Float { val a = abs(x); return 0.30f + 0.20f * sin(min(1f, a / 1.5f) * 1.57f) - 0.10f * smooth((a - 1.4f) / 3f) - 0.36f * exp(-a * 3.2f) }
    val BOOK = Toy("f_book") { surface(120, 72) { u, t, o -> val x = (u - 0.5f) * 8.4f; val z = (t - 0.5f) * -5.6f; o[0] = x; o[1] = page(x); o[2] = z; o[3] = 0.45f + 0.55f * smooth(abs(x) / 0.7f)
        val e = 0.5f + 0.25f * sin(x * 1.1f) + 0.12f * sin(x * 2.7f + 1f); val path = abs(x - 0.5f * sin(z * 1.4f)) - 0.34f - 0.05f * z; o[4] = if (z < -2.55f || z > 2.55f || abs(x) > 3.95f) blend(0, 0, 0f) else if (path < 0f && z > -0.6f) blend(2, 2, 0f) else blend(1, 3, e) } }
    val BOOK_PAL = palette(0xFFFBF0 to 0.15f, 0xA8DB84 to 0.10f, 0xF8E3B4 to 0.10f, 0x8CCB74 to 0.10f)
    val COVER = Toy("f_cover") { clay(0.10f) { box(0, 0f, 0.02f, 0f, 4.45f, 0.10f, 3.02f, 0.08f); for (s in SIDES) box(1, s * 2.12f, 0.20f, 0f, 2.05f, 0.13f, 2.76f, 0.05f) } }
    val COVER_PAL = palette(0x5B7BE0 to 0.7f, 0xF4EAD2 to 0.2f)
    /** Une découpe de papier, son liseré blanc : [f] donne la distance au bord. */
    private fun cut(w: Float, h: Float, grid: Float, mats: (Float, Float) -> Int, f: (Float, Float) -> Float): MascotMesh = clay(grid) {
        form(0, 0f, h / 2f, 0f, w + 0.10f, h / 2f + 0.12f, 0.05f) { x, y, z -> max(f(x, y + h / 2f) - 0.06f, abs(z) - 0.035f) }
        for (m in 1..5) form(m, 0f, h / 2f, 0.03f, w + 0.05f, h / 2f + 0.08f, 0.04f) { x, y, z -> val e = f(x, y + h / 2f); if (mats(x, y + h / 2f) != m) max(0.02f, e) else max(e, abs(z) - 0.024f) }
    }
    private fun rect(x: Float, y: Float, x0: Float, x1: Float, y0: Float, y1: Float) = max(max(x0 - x, x - x1), max(y0 - y, y - y1))
    private fun tri(x: Float, y: Float, cx: Float, y0: Float, half: Float, h: Float) = max((abs(x - cx) * h + (y - y0) * half - half * h) / len2(h, half), y0 - y)
    val CASTLE = Toy("f_castle") { cut(2.1f, 3.9f, 0.052f, { x, y ->
        val a = abs(x); if (rect(a, y, 1.10f, 2.02f, 2.10f, 3.4f) < 0f || tri(x, y, 0f, 2.75f, 0.72f, 1.1f) < 0.02f) 2
        else if ((a < 0.42f && y < 0.62f) || len2(x, y - 0.62f) < 0.42f) 3 else if (len2(a - 1.56f, y - 1.45f) < 0.19f || len2(x, y - 2.12f) < 0.21f) 4 else if (y < 1.62f && a < 1.12f && y > 1.42f) 5 else 1
    }) { x, y -> val a = abs(x)
        var d = rect(a, y, 1.18f, 1.94f, 0f, 2.12f); d = min(d, tri(a, y, 1.56f, 2.10f, 0.54f, 1.0f)); d = min(d, rect(a, y, -1f, 1.3f, 0f, 1.45f)); val q = (a + 0.16f) % 0.46f; d = min(d, max(max(abs(q - 0.23f) - 0.13f, y - 1.68f), max(1.3f - y, a - 1.15f)))
        d = min(d, rect(a, y, -1f, 0.52f, 0f, 2.76f)); d = min(d, tri(x, y, 0f, 2.74f, 0.70f, 1.08f)); d } }
    val CASTLE_PAL = palette(0xFFFFFF to 0.25f, 0x9CC4F5 to 0.25f, 0x5B7BE0 to 0.4f, 0x8A5A44 to 0.3f, 0xFFE08A to glow(0.6f), 0x7FA9E6 to 0.3f)
    val HILLS = Toy("f_hills") { cut(3.7f, 2.5f, 0.070f, { x, y -> if (y > 1.55f + 0.10f * sin(x * 9f)) 2 else if (y < 0.75f + 0.22f * sin(x * 1.7f + 0.5f)) 3 else 1 }) { x, y ->
        val a = y - (0.55f + 1.75f * exp(-(x + 1.7f) * (x + 1.7f) / 0.9f) + 1.25f * exp(-(x - 2.0f) * (x - 2.0f) / 0.8f)); max(max(a * 0.62f, -y), abs(x) - 3.6f) } }
    val HILLS_PAL = palette(0xFFFFFF to 0.25f, 0x9DB6E8 to 0.2f, 0xFFFFFF to 0.3f, 0x74C06C to 0.2f)
    val GROVE = Toy("f_grove") { cut(1.15f, 1.75f, 0.048f, { x, y -> if (y < 0.55f && min(abs(x + 0.45f), abs(x - 0.55f)) < 0.13f) 2 else if (x > 0.08f) 3 else 1 }) { x, y ->
        var d = min(rect(x, y, -0.55f, -0.35f, 0f, 0.8f), rect(x, y, 0.45f, 0.65f, 0f, 0.6f)); d = min(d, len2(x + 0.45f, y - 1.12f) - 0.52f); d = min(d, len2(x + 0.72f, y - 0.86f) - 0.32f); d = min(d, len2(x - 0.55f, y - 0.88f) - 0.42f); d } }
    val GROVE_PAL = palette(0xFFFFFF to 0.25f, 0x5DBB62 to 0.2f, 0xA9744A to 0.2f, 0x8AD06A to 0.2f)
    val SUN = Toy("f_sun") { cut(0.80f, 1.6f, 0.048f, { x, y -> if (len2(x, y - 0.8f) < 0.44f) 2 else 1 }) { x, y -> val a = atan2(y - 0.8f, x); (len2(x, y - 0.8f) - 0.62f - 0.11f * cos(a * 11f)) * 0.75f } }
    val SUN_PAL = palette(0xFFFFFF to 0.25f, 0xFFB23E to 0.3f, 0xFFD95A to 0.4f)

    // ------------------------------------------------------------------------------- l'appareil d'où elle sort
    /** Un téléphone (ou une tablette) debout, à la forme de l'écran où passe le film ; son écran est un trou. */
    fun phone(w: Float, h: Float) = Toy("f_phone_${(w * 100).toInt()}_${(h * 100).toInt()}") { clay(0.060f) {
        fun rr(x: Float, y: Float, a: Float, b: Float, r: Float): Float { val p = abs(x) - a + r; val q = abs(y) - b + r; return len2(max(p, 0f), max(q, 0f)) + min(max(p, q), 0f) - r }
        val a = w / 2f; val b = h / 2f
        form(0, 0f, 0f, 0f, a + 0.50f, b + 0.50f, 0.32f) { x, y, z -> val d = max(rr(x, y, a + 0.42f, b + 0.42f, 0.84f), -rr(x, y, a + 0.06f, b + 0.06f, 0.50f)); val e = abs(z) - 0.20f; min(max(d, e), 0f) + len2(max(d, 0f), max(e, 0f)) - 0.06f }
        form(1, 0f, 0f, 0.13f, a + 0.30f, b + 0.30f, 0.20f) { x, y, z -> val d = max(rr(x, y, a + 0.20f, b + 0.20f, 0.62f), -rr(x, y, a + 0.03f, b + 0.03f, 0.47f)); val e = abs(z) - 0.12f; min(max(d, e), 0f) + len2(max(d, 0f), max(e, 0f)) - 0.05f }
        box(2, a + 0.50f, b * 0.35f, 0f, 0.05f, 0.42f, 0.09f, 0.04f); box(2, a + 0.50f, b * 0.35f - 0.75f, 0f, 0.05f, 0.22f, 0.09f, 0.04f)
    } }
    val PHONE_PAL = palette(0xFF8FA6 to 1.5f, 0x3A2B45 to 1.6f, 0xFFD9A0 to 1.4f)
}
