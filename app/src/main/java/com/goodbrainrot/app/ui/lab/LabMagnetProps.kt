package com.goodbrainrot.app.ui.lab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Les objets de l'expérience des aimants. Le grand axe d'une pièce est y, sa face à plat regarde z ; son milieu est à l'origine. */
internal object MagnetProps {
    private fun lz(f: Shaper.() -> Unit) = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { shape(f) }
    const val ARCH = 0.62f; const val HOOK = 0.85f
    private const val IRON = 0xD2D2D4; private const val DARK = 0x8C8882

    /** Une barre à section rectangulaire arrondie, pliée en U dans le plan de face, de l'avancée [from] à [to] (0 : un pôle, 1 : l'autre). */
    private fun Shaper.bow(from: Float, to: Float, w: Float, d: Float, r: Float, steps0: Int, ends: Boolean) {
        val steps = cut(steps0, min(steps0, 6), 0.6f)
        val leg = ARCH; val arc = Magnet.GAP * PI.toFloat(); val total = 2 * leg + arc; val cx = w / 2 - r; val cz = d / 2 - r; val nq = 6; val ring = ArrayList<Float>()
        for (c in 0..3) for (k in 0..nq) { val a = (c + k / nq.toFloat()) * PI.toFloat() / 2; val sx = if (c == 0 || c == 3) 1f else -1f; val sz = if (c < 2) 1f else -1f; ring.add(sx * cx + cs(a) * r); ring.add(sz * cz + sn(a) * r) }; ring.add(ring[0]); ring.add(ring[1]); val nu = ring.size / 2 - 1
        val run = FloatArray(nu + 1); for (k in 1..nu) run[k] = run[k - 1] + kotlin.math.hypot(ring[2 * k] - ring[2 * k - 2], ring[2 * k + 1] - ring[2 * k - 1])
        fun at(s: Float, a: Float, z: Float, o: FloatArray) { val l = s * total; if (l < leg) { o[0] = -Magnet.GAP - a; o[1] = l } else if (l > leg + arc) { o[0] = Magnet.GAP + a; o[1] = total - l } else { val t = (l - leg) / Magnet.GAP; o[0] = -cs(t) * (Magnet.GAP + a); o[1] = leg + sn(t) * (Magnet.GAP + a) }; o[2] = z }
        sheet(nu, steps, close = false) { u, v, o -> val k = floor(u * nu + 0.5f).toInt(); val s = mixf(from, to, v); at(s, ring[2 * k], ring[2 * k + 1], o); o[3] = run[k]; o[4] = s * total }
        if (ends) for (e in 0..1) { val s = if (e == 0) from else to; val o = FloatArray(5); at(s, 0f, 0f, o); val c = point(o[0], o[1], o[2], 0f, 0f); val b = here; for (k in 0..nu) { at(s, ring[2 * k], ring[2 * k + 1], o); point(o[0], o[1], o[2], ring[2 * k], ring[2 * k + 1]) }; for (k in 0 until nu) if (e == 0) tri(c, b + k + 1, b + k) else tri(c, b + k, b + k + 1) }
        done()
    }
    val horseshoe by lz {
        crease = 0.5f; val t = 0.20f / (2 * ARCH + Magnet.GAP * PI.toFloat())
        look(0xE2E3E6, Mat.STEEL, 0.36f, 0.78f, bump = 0.24f, tile = 1.6f); bow(0f, t, 0.262f, 0.272f, 0.022f, 3, true); bow(1f - t, 1f, 0.262f, 0.272f, 0.022f, 3, true)
        look(0xB3161B, Mat.DUST, 0.50f, bump = 0.12f, tile = 0.8f); paint = { _, _, z -> blend(0xA9161B, 0x8C1016, ss(0.10f, 0.125f, abs(z)) * 0.5f) }
        ao = { x, y, _ -> 0.62f + 0.38f * ss(0f, 0.12f, kotlin.math.hypot(x, max(0f, y - ARCH)) - 0.24f + (if (y < ARCH) 0.1f else 0f)) }; bow(t - 0.004f, 1f - t + 0.004f, 0.280f, 0.290f, 0.045f, 64, true); ao = null; paint = null
    }
    val clip by lz {
        look(0xE4E6EA, Mat.STEEL, 0.26f, 0.84f, bump = 0.10f, tile = 2f); val p = ArrayList<Float>(); fun add(x: Float, y: Float) { p.add(x); p.add(y); p.add(0.006f * sn(y * 9f + x * 20f)) }
        fun turn(cx: Float, cy: Float, r: Float, a0: Float, a1: Float) { for (k in 0..6) { val a = mixf(a0, a1, k / 6f); add(cx + cs(a) * r, cy + sn(a) * r) } }; val h = PI.toFloat()
        add(0.045f, 0.10f); add(0.045f, -0.03f); turn(0f, -0.15f, 0.045f, 0f, -h); add(-0.045f, 0.03f); turn(0.020f, 0.215f, 0.065f, h, 0f); add(0.085f, 0f); turn(0f, -0.215f, 0.085f, 0f, -h); add(-0.085f, -0.05f); add(-0.085f, 0.13f)
        tube(p.toFloatArray(), 10, 190) { 0.0155f }
    }
    val key by lz {
        look(DARK, Mat.STEEL, 0.42f, 0.84f, bump = 0.5f, tile = 1.6f); lathe(0f, -0.42f, 0.030f, -0.418f, 0.038f, -0.405f, 0.038f, 0.02f, 0.052f, 0.03f, 0.060f, 0.045f, 0.052f, 0.06f, 0.040f, 0.07f, 0.040f, 0.085f, 0.055f, 0.095f, 0.060f, 0.108f, 0.050f, 0.12f, 0.034f, 0.13f, 0f, 0.15f, seg = 24)
        val o = ArrayList<Float>(); for (k in 0 until 24) { val a = k * TAU / 24; val r = 0.118f + 0.024f * cs(3 * a - PI.toFloat() * 0.5f * 3 + PI.toFloat()); o.add(cs(a) * r * 1.12f); o.add(0.275f + sn(a) * r); o.add(0f) }; tube(o.toFloatArray(), 14, 96, loop = true) { 0.030f }
        keep { move(0.10f, -0.345f, 0f); box(0.17f, 0.075f, 0.045f, 0.010f) }; keep { move(0.075f, -0.235f, 0f); box(0.12f, 0.060f, 0.045f, 0.010f) }; keep { move(0.155f, -0.315f, 0f); box(0.055f, 0.055f, 0.044f, 0.010f) }
    }
    val nail by lz { look(IRON, Mat.STEEL, 0.34f, 0.82f, bump = 0.35f, tile = 1.8f); lathe(0f, -0.40f, 0.014f, -0.396f, 0.026f, -0.382f, 0.036f, -0.32f, 0.038f, -0.28f, 0.038f, 0.325f, 0.046f, 0.338f, 0.118f, 0.345f, 0.130f, 0.356f, 0.126f, 0.372f, 0.095f, 0.398f, 0.05f, 0.412f, 0f, 0.416f, seg = 32) }
    val nut by lz {
        look(0xD8D4C8, Mat.STEEL, 0.34f, 0.80f, bump = 0.24f, tile = 1.8f); crease = 0.86f; val p = floatArrayOf(0.092f, -0.050f, 0.105f, -0.065f, 0.168f, -0.065f, 0.182f, -0.052f, 0.182f, 0.052f, 0.168f, 0.065f, 0.105f, 0.065f, 0.092f, 0.050f, 0.092f, -0.050f); val n = p.size / 2 - 1
        sheet(96, n) { u, v, o -> val k = (v * n + 0.5f).toInt(); val a = u * TAU; val s = ((a / TAU * 6f) % 1f - 0.5f) * TAU / 6; val r = p[2 * k]; val f = if (r > 0.12f) 0.866f / cs(s) * (if (r > 0.175f) 1f else min(1f, 0.985f / 0.866f * cs(s))) * 1.10f else 1f; o[0] = cs(a) * r * f; o[1] = sn(a) * r * f; o[2] = p[2 * k + 1]; o[3] = u * 1.1f; o[4] = v * 0.4f }
    }
    val top by lz {
        look(0xC9935A, Mat.WOOD, 0.46f, bump = 0.35f, tile = 0.9f); paint = { x, y, z -> val r = kotlin.math.hypot(x, z); if (y > 0.036f && y < 0.075f && r > 0.18f) 0xB5342A else if (y > 0.088f && r in 0.135f..0.175f && y < 0.14f) 0x2F6E86 else if (y > 0.32f) 0xB5342A else 0xD2A066 }
        lathe(0f, -0.245f, 0.014f, -0.240f, 0.024f, -0.220f, 0.032f, -0.19f, 0.075f, -0.13f, 0.150f, -0.045f, 0.205f, 0.015f, 0.226f, 0.036f, 0.234f, 0.055f, 0.226f, 0.075f, 0.205f, 0.090f, 0.176f, 0.100f, 0.174f, 0.101f, 0.135f, 0.112f, 0.133f, 0.113f, 0.070f, 0.130f, 0.038f, 0.150f, 0.028f, 0.19f, 0.028f, 0.27f, 0.034f, 0.305f, 0.044f, 0.322f, 0.045f, 0.338f, 0.034f, 0.352f, 0f, 0.358f, seg = 72)
    }
    val cap by lz {
        look(0x2B66A3, Mat.DUST, 0.52f, bump = 0.16f, tile = 1.2f); ao = { x, y, z -> if (kotlin.math.hypot(x, z) < 0.19f && y < 0.055f) 0.35f else 1f }; val ribs = { a: Float, y: Float -> if (y in -0.066f..0.050f) 1f + 0.030f * ss(-0.35f, 0.35f, cs(a * 44)) else 1f }
        lathe(0f, 0.045f, 0.165f, 0.045f, 0.180f, 0.03f, 0.185f, -0.078f, 0.196f, -0.080f, 0.202f, -0.070f, 0.200f, -0.060f, 0.196f, 0.045f, 0.200f, 0.058f, 0.190f, 0.074f, 0.172f, 0.080f, 0.150f, 0.080f, 0.143f, 0.074f, 0.125f, 0.073f, 0f, 0.073f, seg = 264, least = 176, wob = ribs)
    }
    val foil by lz { crease = 0.90f; look(0xEEF0F4, Mat.STEEL, 0.17f, 0.88f, bump = 0.10f, tile = 2f); ball(0.21f, 0.195f, 0.205f, 40) { x, y, z -> val a = abs(noise(x * 2.0f + 5f, y * 2.2f + z * 1.7f, 3)); val b = abs(noise(z * 3.1f + x * 1.3f, y * 3.4f - x * 1.6f, 4)); val c = abs(noise(x * 5.6f - z * 2f, y * 5.9f + z * 4.8f, 5)); 0.84f + 0.17f * a + 0.15f * b + 0.055f * c } }
    val marble by lz { look(0xFFFFFF, Mat.DUST, 0.05f, bump = 0f); ball(0.20f, 0.20f, 0.20f, 40) }
    /** La spirale de couleur au cœur de la bille. */
    val swirl by lz { crease = -1f; look(0xFFFFFF, Mat.DUST, 0.5f, bump = 0f); paint = { x, y, _ -> if (y > 0f) blend(0x1E8E8A, 0xF3EFE2, ss(0.02f, 0.05f, abs(x))) else blend(0xE07A1E, 0xF3EFE2, ss(0.02f, 0.05f, abs(x))) }
        for (s in 0..1) sheet(6, 26) { u, v, o -> val y = (v - 0.5f) * 0.26f; val a = v * 4.2f + s * PI.toFloat() / 2; val r = (u - 0.5f) * 0.19f * (1f - (2 * v - 1) * (2 * v - 1)); o[0] = cs(a) * r; o[1] = y; o[2] = sn(a) * r; o[3] = u; o[4] = v } }

    const val TRAY_H = 0.13f
    private fun Shaper.tray(w: Float, d: Float) {
        look(0xB98350, Mat.WOOD, 0.5f, bump = 0.45f, tile = 0.8f); val t = 0.085f; for (s in intArrayOf(-1, 1)) { keep { move(0f, TRAY_H / 2, s * (d / 2 + t / 2)); box(w + 2 * t, TRAY_H, t, 0.018f) }; keep { move(s * (w / 2 + t / 2), TRAY_H / 2, 0f); box(t, TRAY_H - 0.003f, d, 0.016f) } }
        look(0xEFEAE0, Mat.FIBRE, 0.9f, bump = 0.25f, tile = 0.8f); ao = { x, _, z -> 0.72f + 0.28f * ss(0f, 0.12f, min(w / 2 - abs(x), d / 2 - abs(z))) }; keep { move(0f, 0.02f, 0f); box(w, 0.03f, d, 0.004f, fine = 6) }; ao = null
    }
    const val TALL_W = 3.50f; const val TALL_D = 1.62f; const val LOW_W = 2.10f; const val LOW_D = 1.40f
    val trayTall by lz { tray(TALL_W, TALL_D) }; val trayLow by lz { tray(LOW_W, LOW_D) }
    val paneTall by lz { look(0xFFFFFF, Mat.DUST, 0.05f, bump = 0f); box(TALL_W, 0.012f, TALL_D, 0.004f) }; val paneLow by lz { look(0xFFFFFF, Mat.DUST, 0.05f, bump = 0f); box(LOW_W, 0.012f, LOW_D, 0.004f) }

    /** Hauteur du crochet : plus haut quand l'écran est debout, une chaîne de trombones y pend sans toucher le bois. */
    fun hookY(tall: Boolean) = if (tall) 2.24f else 1.80f
    const val ARM = 0.80f
    /** Le portant : un pied en bois tourné et un crochet de laiton qui passe sous l'arche. Le crochet est au-dessus de l'origine. */
    private fun Shaper.stand(h: Float) {
        keep { move(0f, 0f, -ARM); look(0x8A5A36, Mat.WOOD, 0.42f, bump = 0.5f, tile = 0.7f); lathe(0.44f, 0f, 0.46f, 0.02f, 0.46f, 0.06f, 0.44f, 0.085f, 0.36f, 0.10f, 0.20f, 0.13f, 0.10f, 0.17f, 0.075f, 0.24f, 0.066f, 0.5f, 0.060f, 1.2f, 0.060f, h - 0.20f, 0.085f, h - 0.16f, 0.085f, h - 0.11f, 0.060f, h - 0.07f, 0.060f, h + 0.07f, 0.075f, h + 0.10f, 0.070f, h + 0.15f, 0.04f, h + 0.19f, 0f, h + 0.20f, seg = 40) }
        look(0xB08A46, Mat.STEEL, 0.30f, 0.85f, bump = 0.3f, tile = 1.6f); tube(floatArrayOf(0f, h + 0.02f, -ARM, 0f, h + 0.05f, -0.5f, 0f, h - 0.03f, -0.10f, 0f, h - 0.045f, 0.10f, 0f, h - 0.01f, 0.24f, 0f, h + 0.09f, 0.29f), 14, 50) { 0.032f }
    }
    val standTall by lz { stand(hookY(true)) }; val standLow by lz { stand(hookY(false)) }
    fun warm() { horseshoe; clip; key; nail; nut; top; cap; foil; marble; swirl; standTall; standLow; trayTall; trayLow; paneTall; paneLow }
}
