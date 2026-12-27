package com.goodbrainrot.app.ui.lab

import kotlin.math.PI

/**
 * La pièce autour de l'établi : boiseries, étagères de bocaux et de livres, lampes, une fenêtre bleue du soir. Elle est filmée une
 * seule fois, en cube, depuis l'établi : fond flou derrière les expériences, reflets dans les verres, lumière des creux.
 */
internal open class LabRoom(workshop: Boolean = true) {
    val things = ArrayList<Thing>(); val lampP = FloatArray(24); val lampC = FloatArray(24); val fill = floatArrayOf(0.13f, 0.14f, 0.19f)
    /** Largeur du flou du fond ; force de la lumière ambiante. */
    open val blur = 0.021f; open val lift = 1.3f
    /** Teinte des creux : la pièce est chaude, mais l'ombre doit rester fraîche. */
    open val cool = floatArrayOf(0.62f, 0.98f, 1.75f)
    private var nl = 0
    protected fun lamp(x: Float, y: Float, z: Float, soft: Float, r: Float, g: Float, b: Float) { val o = nl++ * 4; lampP[o] = x; lampP[o + 1] = y; lampP[o + 2] = z; lampP[o + 3] = soft; lampC[o] = r; lampC[o + 1] = g; lampC[o + 2] = b }
    protected fun add(m: Mesh, glow: Int = 0, k: Float = 0f) { things.add(Thing().also { t -> t.mesh = m; M4.set(t.m, 0f, 0f, 0f); t.tint.fill(1f); for (c in 0..2) t.glow[c] = (((glow shr (16 - 8 * c)) and 255) / 255f).let { it * it }; t.glow[3] = k }) }

    init { if (workshop) workshop() }
    private fun workshop() {
        lamp(-3.4f, 4.6f, -5.2f, 0.045f, 1.75f, 1.05f, 0.55f); lamp(4.2f, 4.2f, -5.4f, 0.045f, 1.5f, 0.90f, 0.48f); lamp(0f, 7.5f, 3f, 0.020f, 0.9f, 0.62f, 0.42f); lamp(10.2f, 4.5f, -1.5f, 0.018f, 0.45f, 0.72f, 1.25f); lamp(-9f, 5f, 6f, 0.016f, 0.55f, 0.75f, 1.10f); lamp(0.6f, 0.6f, -5.6f, 0.14f, 0.7f, 0.38f, 0.18f)
        // murs : lambris sombre en bas, enduit chaud en haut, plancher, plafond à poutres
        add(shape {
            look(0x5A3A26, Mat.WOOD, 0.6f, tile = 0.22f); for (k in -9..9) keep { move(k * 1.3f, -3f, -7.6f); box(1.26f, 9f, 0.2f, 0.05f, 1) }
            for (s in intArrayOf(-1, 1)) for (k in -7..9) keep { move(s * 11f, -3f, k * 1.3f); box(0.2f, 9f, 1.26f, 0.05f, 1) }
            look(0x8C6A4C, Mat.CLAY, 0.9f, tile = 0.2f); keep { move(0f, 7f, -7.7f); box(24f, 11.5f, 0.2f, 0.01f, 1) }; for (s in intArrayOf(-1, 1)) keep { move(s * 11.1f, 7f, 0f); box(0.2f, 11.5f, 26f, 0.01f, 1) }; look(0x7C6250, Mat.CLAY, 0.9f, tile = 0.2f); keep { move(0f, 3f, 11f); box(24f, 22f, 0.2f, 0.01f, 1) }
            look(0x4A3122, Mat.WOOD, 0.5f, tile = 0.15f); keep { move(0f, -8f, 0f); box(24f, 0.2f, 26f, 0.01f, 1) }; look(0x6B5140, Mat.CLAY, 0.9f, tile = 0.2f); keep { move(0f, 11.5f, 0f); box(24f, 0.2f, 26f, 0.01f, 1) }
            look(0x3C2618, Mat.WOOD, 0.6f, tile = 0.2f); for (k in -2..2) keep { move(k * 4.4f, 11f, 0f); box(0.8f, 0.9f, 26f, 0.05f, 1) }
        })
        shelves(); lights(); window(10.8f, 3.2f, -1.5f, -1); window(-10.8f, 3.6f, 5.5f, 1); front()
    }
    private fun shelves() {
        val glow = Shaper(); add(shape {
            for ((si, y) in floatArrayOf(-3.6f, -1.55f, 0.55f, 2.70f, 4.9f).withIndex()) {
                look(0x6E472B, Mat.WOOD, 0.55f, tile = 0.3f); keep { move(0f, y - 0.09f, -6.75f); box(17f, 0.16f, 1.6f, 0.03f, 1) }
                var x = -8.2f; var i = si * 100
                while (x < 8.2f) { i++; val z = -6.75f + 0.25f * (rnd(i, 1) - 0.5f); val kind = rnd(i, 2)
                    if (kind < 0.42f) { val n = 3 + (rnd(i, 3) * 5).toInt(); for (q in 0 until n) { val w = 0.16f + 0.16f * rnd(i * 31 + q, 4); val hh = 0.95f + 0.55f * rnd(i * 31 + q, 5); look(binding[(rnd(i * 31 + q, 6) * 8).toInt()], Mat.FIBRE, 0.7f, tile = 0.5f); keep { move(x + w / 2, y + hh / 2, z + 0.05f); if (q == n - 1 && kind < 0.2f) rotZ(0.16f); box(w * 0.94f, hh, 1.0f, 0.03f, 1); look(0xD8B464, Mat.STEEL, 0.4f, 0.6f, tile = 0.5f); for (b in 0..1) keep { move(0f, (b - 0.5f) * hh * 0.55f, 0f); box(w * 0.96f, 0.04f, 1.01f, 0.01f, 1) } }; x += w }; x += 0.35f }
                    else if (kind < 0.86f) { val r = 0.24f + 0.20f * rnd(i, 7); val hh = 0.75f + 0.75f * rnd(i, 8); val c = glassy[(rnd(i, 9) * 8).toInt()]; val fl = 0.35f + 0.4f * rnd(i, 10); val nk = r * (0.35f + 0.3f * rnd(i, 11))
                        val s: Shaper = if (rnd(i, 12) < 0.45f) glow else this; s.look(c, Mat.DUST, 0.12f, tile = 0.6f); s.keep { s.move(x + r, y, z + 0.2f); s.lathe(0f, 0f, r * 0.95f, 0f, r, 0.06f, r, hh * fl, r * 0.8f, hh * (fl + 0.16f), 0f, hh * (fl + 0.17f), seg = 20) }; look(0xA9B7AE, Mat.DUST, 0.08f, tile = 0.6f); keep { move(x + r, y, z + 0.2f); lathe(r * 0.8f, hh * (fl + 0.16f), nk, hh * 0.86f, nk, hh, nk * 1.25f, hh, nk * 1.25f, hh + 0.05f, seg = 20) }; look(0x9C7448, Mat.CLAY, 0.9f); keep { move(x + r, y + hh, z + 0.2f); lathe(0f, 0f, nk * 0.95f, 0f, nk * 1.1f, 0.2f, 0f, 0.21f, seg = 16) }; x += 2 * r + 0.18f }
                    else { look(0xC08A3E, Mat.STEEL, 0.30f, 1f, tile = 0.5f); keep { move(x + 0.45f, y, z); lathe(0f, 0f, 0.36f, 0f, 0.36f, 0.08f, 0.07f, 0.14f, 0.05f, 0.55f, 0.08f, 0.6f, 0f, 0.62f, seg = 20); move(0f, 0.95f, 0f); if (rnd(i, 13) < 0.5f) { ball(0.36f, 0.36f, 0.36f, 18) } else { rotZ(0.6f); lathe(0f, -0.4f, 0.12f, -0.4f, 0.12f, 0.1f, 0.17f, 0.12f, 0.17f, 0.45f, 0f, 0.46f, seg = 18) } }; x += 1.05f }
                    x += 0.12f + 0.25f * rnd(i, 14) }
            }
            look(0x5A3823, Mat.WOOD, 0.55f, tile = 0.3f); for (k in -2..2) keep { move(k * 4.2f, 0.5f, -6.8f); box(0.22f, 9.5f, 1.65f, 0.04f, 1) }
        }); add(glow.build(), 0xFFE8D0, 0.16f)
    }
    private fun lights() {
        // une guirlande de petites ampoules, deux lampes de laiton
        add(shape { look(0x2A2320, Mat.DUST, 0.6f); for (g in 0..1) { val p = FloatArray(27); for (k in 0..8) { p[k * 3] = -9f + k * 2.25f; p[k * 3 + 1] = GAR[g] - 0.85f * (if (k % 2 == 0) 0f else 1f); p[k * 3 + 2] = -5.75f }; tube(p, 5, 60) { 0.018f } }
            look(0xB98236, Mat.STEEL, 0.3f, 1f); for (l in 0..1) keep { move(if (l == 0) -3.4f else 4.2f, 4.9f, -5.2f); lathe(0f, 0.7f, 0.10f, 0.68f, 0.18f, 0.5f, 0.62f, 0.12f, 0.74f, -0.12f, 0.70f, -0.12f, 0.58f, 0.10f, 0.14f, 0.46f, seg = 28); tube(floatArrayOf(0f, 0.7f, 0f, 0f, 3f, 0f, 0f, 6.5f, 0f), 6, 6) { 0.03f } } })
        add(shape { look(0xFFFFFF, Mat.DUST, 0.5f); for (g in 0..1) for (k in 0..30) { val u = k / 30f * 8f; rgb = blend(0x6A5A40, 0xFFFFFF, rnd(k + g * 40, 3) * 1.2f); val f = u - u.toInt(); val a = if (u.toInt() % 2 == 0) f else 1 - f; keep { move(-9f + u * 2.25f, GAR[g] - 0.85f * ss(0f, 1f, a) - 0.08f, -5.75f); ball(0.055f, 0.075f, 0.055f, 8) } } }, 0xFFA24C, 7f)
        add(shape { look(0xFFFFFF, Mat.DUST, 0.5f); for (l in 0..1) keep { move(if (l == 0) -3.4f else 4.2f, 4.88f, -5.2f); ball(0.24f, 0.24f, 0.24f, 14) } }, 0xFFD39A, 9f)
    }
    private val GAR get() = floatArrayOf(4.6f, 1.75f)
    private fun window(x: Float, y: Float, z: Float, s: Int) {
        add(shape { look(0xFFFFFF, Mat.DUST, 0.5f); paint = { _, yy, _ -> blend(0xF0B58A, 0x5E86C8, ss(-1.6f, 1.4f, yy)) }; keep { move(x, y, z); rotY(-s * PI.toFloat() / 2 * -1f); sheet(6, 10) { u, v, o -> o[0] = (u - 0.5f) * 3.6f; o[1] = (v - 0.5f) * 5.2f; o[2] = 0f; o[3] = u; o[4] = v } } }, 0xDDE8FF, 2.1f)
        add(shape { look(0x5A3B26, Mat.WOOD, 0.5f, tile = 0.3f); keep { move(x + s * 0.12f, y, z); for (k in -1..1) keep { move(0f, 0f, k * 1.8f); box(0.22f, 5.5f, if (k == 0) 0.14f else 0.26f, 0.03f, 1) }; for (k in -2..2) keep { move(0f, k * 1.3f, 0f); box(0.22f, if (kotlin.math.abs(k) == 2) 0.28f else 0.12f, 3.9f, 0.03f, 1) } } })
    }
    /** Derrière l'enfant : on ne la voit que dans les reflets. Une grande baie claire et une lampe. */
    private fun front() {
        add(shape { look(0xFFFFFF, Mat.DUST, 0.5f); for (i in 0..1) for (j in 0..1) keep { move(-6.6f + i * 1.75f, 4.2f + j * 2.1f, 10.7f); rotY(PI.toFloat()); box(1.6f, 1.95f, 0.05f, 0.01f, 1) } }, 0xCFE0FF, 3.2f)
        add(shape { look(0xFFFFFF, Mat.DUST, 0.5f); keep { move(-4.4f, 9.6f, 4.2f); lathe(0f, -0.1f, 1.0f, 0f, 1.0f, 0.05f, 0f, 0.1f, seg = 28) } }, 0xFFD7A6, 10f)
    }
    companion object {
        const val EYE = 1.2f
        private val glassy = intArrayOf(0x8E4E32, 0x3C6258, 0xA58550, 0x4B607C, 0x6B5058, 0x74804F, 0x8A483C, 0x5C8080)
        private val binding = intArrayOf(0x6E3229, 0x2F4753, 0x7E6334, 0x44553C, 0x54363F, 0x86522F, 0x343C52, 0x94815F)
    }
}
