package com.goodbrainrot.app.ui.popup

import com.goodbrainrot.app.ui.popup.Art.Companion.tint
import java.util.Random
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// ===========================================================================
// Le livre animé — les décors en papier : arbres, maisons, tours, bateaux, nuages… et les commandes (languette, roue).
// ===========================================================================

internal val WHITE = 0xFFF9EE
internal val GOLD = 0xFFC94A
internal val WINDOW = 0xFFE08A

// ---------------------------------------------------------------- végétation
/** Arbre rond en papier de soie. */
internal fun Art.tree(x: Float, z: Float, h: Float, c: Int, trunk: Int = 0x9A6440) {
    prism(x, z, h * 0.062f, h * 0.045f, 0f, h * 0.5f, 7, tint(trunk, 0, 0.12f), trunk)
    ball(x, h * 0.62f, z, h * 0.27f, h * 0.27f, h * 0.24f, tint(c, 0x17304A, 0.25f), tint(c, 0xFFF6B0, 0.22f), 10, 22, 0.10f, 7)
    ball(x - h * 0.17f, h * 0.48f, z + h * 0.05f, h * 0.17f, h * 0.16f, h * 0.15f, tint(c, 0x17304A, 0.22f), tint(c, 0xFFF6B0, 0.12f), 8, 18, 0.09f, 6)
    ball(x + h * 0.18f, h * 0.51f, z + h * 0.04f, h * 0.16f, h * 0.15f, h * 0.15f, tint(c, 0x17304A, 0.2f), tint(c, 0xFFF6B0, 0.16f), 8, 18, 0.09f, 6)
}
/** Sapin : cônes empilés, à facettes. */
internal fun Art.fir(x: Float, z: Float, h: Float, c: Int, snow: Boolean = false) {
    prism(x, z, h * 0.05f, h * 0.045f, 0f, h * 0.2f, 6, 0x7D4F35)
    for (i in 0..2) { val y0 = h * (0.14f + i * 0.24f); val r = h * (0.27f - i * 0.065f)
        prism(x, z, r, 0.001f, y0, y0 + h * 0.40f, 9, tint(c, 0x10283C, 0.28f), tint(c, 0xF4FFC0, if (snow) 0f else 0.14f), rot = i * 0.33f, cap = false)
        if (snow) prism(x, z, r * 0.62f, 0.001f, y0 + h * 0.155f, y0 + h * 0.415f, 9, 0xDDE9F7, 0xFFFFFF, rot = i * 0.33f, cap = false) }
}
internal fun Art.bush(x: Float, z: Float, r: Float, c: Int) {
    ball(x, r * 0.62f, z, r, r * 0.8f, r * 0.75f, tint(c, 0x17304A, 0.25f), tint(c, 0xFFF6B0, 0.2f), 8, 18, 0.10f, 6)
    ball(x + r * 0.8f, r * 0.42f, z + r * 0.15f, r * 0.62f, r * 0.55f, r * 0.55f, tint(c, 0x17304A, 0.22f), tint(c, 0xFFF6B0, 0.12f), 7, 16, 0.10f, 5)
}
internal fun Art.flower(x: Float, y: Float, z: Float, r: Float, c: Int, stem: Float = 0f) {
    if (stem > 0f) { cut(Cut.stroke(Cut.line(x, y - stem, x + r * 0.2f, y - stem / 2, x, y), r * 0.28f), z - 0.01f, 0x4F9A4B, th = 0.007f)
        cut(Cut.curve(x, y - stem * 0.7f, x + r * 1.1f, y - stem * 0.45f, x + r * 0.35f, y - stem * 0.42f), z - 0.006f, 0x5DAE55, th = 0.006f) }
    for (i in 0..5) { val a = i * 1.0472f; dome(x + cos(a) * r * 0.62f, y + sin(a) * r * 0.62f, r * 0.42f, r * 0.42f, z, r * 0.24f, c, tint(c, 0xFFFFFF, 0.25f), 12) }
    dome(x, y, r * 0.38f, r * 0.38f, z + r * 0.12f, r * 0.25f, 0xFFD24A, n = 12)
}
internal fun Art.mushroom(x: Float, z: Float, h: Float, c: Int) {
    prism(x, z, h * 0.17f, h * 0.13f, 0f, h * 0.6f, 9, 0xEFE0C8, 0xFFF7E6, soft = true)
    ball(x, h * 0.62f, z, h * 0.42f, h * 0.36f, h * 0.40f, tint(c, 0, 0.15f), tint(c, 0xFFFFFF, 0.1f), 10, 20)
    for (i in 0..5) { val a = i * 1.05f + 0.3f; val e = 0.35f + (i % 2) * 0.5f
        ball(x + sin(a) * cos(e) * h * 0.40f, h * 0.62f + sin(e) * h * 0.34f, z + cos(a) * cos(e) * h * 0.38f, h * 0.06f, h * 0.05f, h * 0.05f, WHITE, WHITE, 5, 9) }
}
/** Brins d'herbe découpés, en bandeau. */
internal fun Art.reeds(x: Float, y: Float, z: Float, w: Float, h: Float, c: Int, n: Int = 9, seed: Int = 1) {
    val r = Random(seed * 13L + 1)
    for (i in 0 until n) { val a = x - w / 2 + w * (i + 0.5f) / n; val k = h * (0.6f + 0.4f * r.nextFloat()); val l = (r.nextFloat() - 0.5f) * 0.4f * h
        cut(Cut.poly(a - h * 0.06f, y, a + h * 0.06f, y, a + l * 0.5f + h * 0.03f, y + k * 0.6f, a + l, y + k, a + l * 0.5f - h * 0.035f, y + k * 0.6f), z + (i % 3) * 0.008f, tint(c, 0x17304A, 0.2f), tint(c, 0xFFF6B0, 0.2f), th = 0.006f, bevel = 0.002f) }
}
internal fun Art.rock(x: Float, z: Float, r: Float, c: Int) { ball(x, r * 0.4f, z, r, r * 0.62f, r * 0.8f, tint(c, 0x20304A, 0.3f), tint(c, 0xFFFFFF, 0.2f), 5, 8) }

// ---------------------------------------------------------------- reliefs du fond
/** Colline découpée, avec un liseré plus clair. */
internal fun Art.hill(x0: Float, x1: Float, h: Float, z: Float, c: Int, seed: Int = 1, bumps: Float = 1.6f, base: Float = 0f) {
    val r = Random(seed * 97L); val p = r.nextFloat() * 6f; val w = x1 - x0
    fun top(x: Float): Float { val u = (x - x0) / w; return base + h * (0.55f + 0.28f * sin(u * bumps * 6.283f + p) + 0.17f * sin(u * bumps * 11f + p * 2f)) * smooth(0f, 0.22f, u) * smooth(1f, 0.78f, u) + 0.02f }
    cut(Cut.ground(x0, x1, base, 44, ::top), z, tint(c, 0x17304A, 0.14f), tint(c, 0xFFF6C0, 0.22f), th = 0.014f, back = true)
}
internal fun Art.mountain(x: Float, w: Float, h: Float, z: Float, c: Int, snow: Boolean = true) {
    cut(Cut.round(floatArrayOf(x - w / 2, 0f, x + w / 2, 0f, x + w * 0.2f, h * 0.62f, x + w * 0.03f, h, x - w * 0.16f, h * 0.66f), 0.1f), z, tint(c, 0x20204A, 0.2f), tint(c, 0xFFFFFF, 0.15f), th = 0.016f, back = true)
    if (snow) cut(Cut.round(floatArrayOf(x - w * 0.17f, h * 0.64f, x - w * 0.09f, h * 0.70f, x - w * 0.03f, h * 0.62f, x + w * 0.05f, h * 0.69f, x + w * 0.11f, h * 0.61f, x + w * 0.21f, h * 0.60f, x + w * 0.03f, h * 1.005f), 0.14f), z + 0.014f, 0xE2ECFA, 0xFFFFFF, th = 0.012f)
}
internal fun Art.cloudCut(x: Float, y: Float, z: Float, w: Float, h: Float, c: Int = 0xFFFFFF, seed: Int = 1) {
    puff(Cut.cloud(x, y, w, h, 5, seed), x, y + h * 0.35f, z, 0.045f, tint(c, 0x7F93C8, 0.22f), c)
}
/** Vague : bandeau ondulé, écume blanche. */
internal fun Art.wave(x0: Float, x1: Float, h: Float, z: Float, c: Int, n: Float, ph: Float = 0f) {
    fun top(x: Float): Float { val u = (x - x0) * n + ph; val s = u - kotlin.math.floor(u); return h * (0.55f + 0.45f * (if (s < 0.62f) smooth(0f, 0.62f, s) else 1f - smooth(0.62f, 1f, s))) }
    val m = (kotlin.math.abs(x1 - x0) * n * 14).toInt().coerceIn(24, 110)
    cut(Cut.ground(x0, x1, 0f, m) { top(it) + 0.016f }, z - 0.006f, WHITE, 0xFFFFFF, th = 0.012f, back = true)
    cut(Cut.ground(x0, x1, 0f, m, ::top), z + 0.006f, tint(c, 0x10204A, 0.22f), tint(c, 0xFFFFFF, 0.12f), th = 0.012f)
}

// ---------------------------------------------------------------- constructions
/** Fenêtre éclairée sur une face (dans le repère de la face). */
internal fun Art.window(x: Float, y: Float, z: Float, w: Float, h: Float, frame: Int = WHITE, glow: Float = 1f) {
    cut(Cut.arch(x - w * 0.66f, y - h * 0.58f, x + w * 0.66f, y + h * 0.62f), z, frame, th = 0.008f, bevel = 0.003f)
    lit(glow) { cut(Cut.arch(x - w / 2, y - h / 2, x + w / 2, y + h / 2), z + 0.006f, WINDOW, 0xFFF0B8, th = 0.004f, bevel = 0.001f) }
    cut(Cut.poly(x - w * 0.05f, y - h / 2, x + w * 0.05f, y - h / 2, x + w * 0.05f, y + h * 0.5f, x - w * 0.05f, y + h * 0.5f), z + 0.009f, frame, th = 0.004f, bevel = 0.001f)
    cut(Cut.poly(x - w / 2, y - h * 0.05f, x + w / 2, y - h * 0.05f, x + w / 2, y + h * 0.05f, x - w / 2, y + h * 0.05f), z + 0.009f, frame, th = 0.004f, bevel = 0.001f)
}
/** Tour à pans, créneaux, toit pointu et fanion ; [win] : hauteurs des fenêtres. */
internal fun Art.tower(x: Float, z: Float, r: Float, h: Float, wall: Int, roof: Int, roofH: Float = r * 2.6f, win: FloatArray = floatArrayOf(), n: Int = 10, y: Float = 0f) {
    val shade = tint(wall, 0x2A2A6A, 0.22f)
    prism(x, z, r, r * 0.93f, y, y + h, n, shade, wall)
    prism(x, z, r * 0.96f, r * 1.2f, y + h, y + h + r * 0.32f, n, wall, tint(wall, 0xFFFFFF, 0.3f))
    prism(x, z, r * 1.2f, r * 1.2f, y + h + r * 0.32f, y + h + r * 0.52f, n, tint(wall, 0xFFFFFF, 0.3f))
    if (roofH > 0f) { val y0 = y + h + r * 0.5f
        prism(x, z, r * 1.42f, r * 0.62f, y0, y0 + roofH * 0.42f, n, tint(roof, 0x1A1A50, 0.25f), roof, cap = false)
        prism(x, z, r * 0.62f, 0.002f, y0 + roofH * 0.42f, y0 + roofH, n, roof, tint(roof, 0xFFFFFF, 0.25f), cap = false)
        shiny(1f) { ball(x, y0 + roofH + r * 0.08f, z, r * 0.15f, r * 0.15f, r * 0.15f, 0xE79A1C, 0xFFE28A, 6, 10) } }
    else for (i in 0 until n) if (i % 2 == 0) at(x, y + h + r * 0.52f, z, ry = (i + 1f) * 360f / n) { box(-r * 0.24f, r * 0.24f, 0f, r * 0.3f, r * 0.92f, r * 1.13f, wall, tint(wall, 0xFFFFFF, 0.3f)) }
    for (q in win) for (a in intArrayOf(0, -2, 2)) at(x, y + q, z, ry = a * 360f / n) { window(0f, 0f, r * 0.955f, r * 0.36f, r * 0.62f) }
}
/** Mur crénelé entre deux points (x, face vers l'avant). */
internal fun Art.wall(x0: Float, x1: Float, h: Float, z: Float, d: Float, c: Int) {
    box(x0, x1, 0f, h, z - d, z, tint(c, 0x2A2A6A, 0.22f), c); val n = max(2, ((x1 - x0) / 0.055f).toInt())
    for (i in 0 until n) if (i % 2 == 0) box(lerp(x0, x1, i / n.toFloat()), lerp(x0, x1, (i + 1f) / n), h, h + 0.035f, z - d, z, c, tint(c, 0xFFFFFF, 0.3f))
    // quelques pierres en relief
    val r = Random((x0 * 100).toLong() + 3)
    for (i in 0 until (n * 1.5f).toInt()) { val x = lerp(x0 + 0.03f, x1 - 0.05f, r.nextFloat()); val y = lerp(0.03f, h - 0.03f, r.nextFloat()); cut(Cut.roundRect(x, y, x + 0.036f, y + 0.017f, 0.006f), z, tint(c, if (r.nextBoolean()) 0xFFFFFF else 0x3A3A80, 0.16f), th = 0.004f, bevel = 0.002f) }
}
/** Maison ; la porte est à part (volet). */
internal fun Art.house(x: Float, z: Float, w: Float, h: Float, d: Float, wall: Int, roof: Int, win: Boolean = true, chimney: Boolean = true) {
    box(x - w / 2, x + w / 2, 0f, h, z - d, z, tint(wall, 0x6A3A4A, 0.18f), wall)
    // pignons
    cut(Cut.poly(x - w / 2, h - 0.004f, x + w / 2, h - 0.004f, x + w / 2, h + 0.004f, x - w / 2, h + 0.004f), z, tint(wall, 0, 0.2f), th = 0.01f)
    roof(x - w / 2, x + w / 2, h, h + d * 0.62f, z - d, z, 0.03f, roof, tint(roof, 0xFFFFFF, 0.2f))
    for (s in intArrayOf(-1, 1)) at(x + s * (w / 2 - 0.006f), h, z - d / 2, ry = 90f) { cut(Cut.poly(-d / 2, 0f, d / 2, 0f, 0f, d * 0.6f), -0.006f, wall, th = 0.012f) }
    // tuiles
    val k = d * 0.62f / (d / 2f); val l = kotlin.math.sqrt(1f + k * k)
    for (r in 0..3) for (i in 0..(w / 0.05f).toInt()) { val u = (r + 0.4f) / 4.4f; val px = x - w / 2 + (i + (r % 2) * 0.5f) * 0.05f
        if (px < x + w / 2 + 0.01f) at(px, h + d * 0.62f * u, z - d / 2f * u, rx = -kotlin.math.atan(1f / k) * 57.3f) { cut(Cut.curve(-0.022f, 0.03f, -0.022f, 0f, 0f, -0.012f, 0.022f, 0f, 0.022f, 0.03f), 0.014f / l + 0.004f, tint(roof, if ((i + r) % 3 == 0) 0xFFFFFF else 0, 0.12f), th = 0.006f, bevel = 0.002f) } }
    if (chimney) box(x + w * 0.22f, x + w * 0.36f, h + d * 0.2f, h + d * 0.85f, z - d * 0.62f, z - d * 0.38f, 0xC9705A, 0xE59A7C)
    if (win) { window(x + w * 0.27f, h * 0.52f, z, w * 0.17f, h * 0.36f); if (w > 0.4f) window(x - w * 0.27f, h * 0.52f, z, w * 0.17f, h * 0.36f) }
}
/** Porte à rabat : charnière à gauche, s'ouvre avec [k]. */
internal fun NodeMaker.door(k: Int, x: Float, y: Float, z: Float, w: Float, h: Float, c: Int, inside: Int = 0x5A3A5E, sound: Int = Snd.WOOD, choice: Int = -1, behind: (NodeMaker.() -> Unit)? = null) {
    art { cut(Cut.arch(x - w * 0.6f, y, x + w * 0.6f, y + h * 1.08f), z, tint(c, 0xFFFFFF, 0.55f), th = 0.008f); lit(0.5f) { cut(Cut.arch(x - w / 2, y, x + w / 2, y + h), z + 0.005f, inside, tint(inside, GOLD, 0.35f), th = 0.004f, bevel = 0.001f) } }
    if (behind != null) part(x, y, z + 0.012f) { behind() }
    part(x - w / 2, y, z + 0.014f, anim = { ctx -> ry = -122f * ctx[k] }) {
        art { cut(Cut.arch(0f, 0f, w, h), 0f, tint(c, 0, 0.12f), c, th = 0.012f, back = true)
            for (i in 1..2) cut(Cut.poly(w * i / 3f - 0.002f, h * 0.04f, w * i / 3f + 0.002f, h * 0.04f, w * i / 3f + 0.002f, h * 0.9f, w * i / 3f - 0.002f, h * 0.9f), 0.011f, tint(c, 0, 0.3f), th = 0.002f, bevel = 0f)
            shiny(1f) { dome(w * 0.83f, h * 0.42f, w * 0.07f, w * 0.07f, 0.012f, 0.012f, GOLD, 0xFFF0B0, 10) } }
        touch(k, w / 2, h / 2, w * 0.7f, h * 0.6f, sound = sound, choice = choice)
    }
}
/** Bateau de papier : coque, cabine, voile ; [flag] couleur du fanion. */
internal fun Art.boat(s: Float, hull: Int, sail: Int, cabin: Boolean = false) {
    fun p(vararg q: Float) = Cut.round(FloatArray(q.size) { q[it] * s }, 0.12f)
    cut(p(-0.42f, 0.24f, -0.30f, 0f, 0.30f, 0f, 0.46f, 0.28f), -0.06f * s, tint(hull, 0, 0.3f), th = 0.02f, back = true)
    cut(p(-0.42f, 0.22f, -0.30f, 0f, 0.30f, 0f, 0.46f, 0.26f), 0.06f * s, tint(hull, 0x1A1030, 0.18f), hull, th = 0.022f, back = true)
    cut(p(-0.435f, 0.20f, -0.425f, 0.16f, 0.41f, 0.18f, 0.465f, 0.255f), 0.06f * s + 0.02f, WHITE, th = 0.008f)
    box(-0.33f * s, 0.34f * s, 0.12f * s, 0.15f * s, -0.05f * s, 0.07f * s, 0xC98B55, 0xE4B07A)
    prism(0.02f * s, 0f, 0.014f * s, 0.011f * s, 0.12f * s, 0.98f * s, 7, 0x8A5A3A, 0xB07B50)
    if (cabin) { box(-0.30f * s, -0.06f * s, 0.15f * s, 0.34f * s, -0.05f * s, 0.06f * s, 0xF3E3C9, WHITE); box(-0.33f * s, -0.03f * s, 0.34f * s, 0.375f * s, -0.065f * s, 0.075f * s, hull); for (i in 0..1) lit(1f) { dome((-0.24f + i * 0.12f) * s, 0.25f * s, 0.035f * s, 0.035f * s, 0.06f * s, 0.008f, WINDOW, 0xFFF0B8, 14) } }
    cut(Cut.curve(0.05f * s, 0.26f * s, 0.24f * s, 0.24f * s, 0.42f * s, 0.32f * s, 0.27f * s, 0.62f * s, 0.05f * s, 0.92f * s), 0.01f, tint(sail, 0x3A3060, 0.12f), sail, th = 0.012f, back = true)
    if (!cabin) cut(Cut.curve(-0.01f * s, 0.26f * s, -0.2f * s, 0.25f * s, -0.32f * s, 0.32f * s, -0.18f * s, 0.55f * s, -0.01f * s, 0.80f * s), 0.01f, tint(sail, 0x3A3060, 0.16f), tint(sail, 0xFFFFFF, 0.3f), th = 0.012f, back = true)
}
internal fun Art.starCut(x: Float, y: Float, z: Float, r: Float, c: Int = GOLD, glow: Float = 1f) = lit(glow) { shiny(0.6f) { puff(Cut.star(x, y, r, 5, 0.52f), x, y, z, r * 0.28f, tint(c, 0xF08A1C, 0.25f), tint(c, 0xFFFFFF, 0.25f)) } }
internal fun Art.moonCut(x: Float, y: Float, z: Float, r: Float, c: Int = 0xFFE9A8, glow: Float = 0.85f) = lit(glow) {
    val n = 22; val p = FloatArray((n * 2) * 2)
    for (i in 0 until n) { val a = 0.75f + (2f * PIF - 1.5f) * i / (n - 1f); p[i * 2] = x + r * cos(a); p[i * 2 + 1] = y + r * sin(a) }
    for (i in 0 until n) { val t = i / (n - 1f); val a = -0.95f - (2f * PIF - 1.9f) * t; val q = r * 0.80f; p[(n + i) * 2] = x + r * 0.38f + q * cos(a); p[(n + i) * 2 + 1] = y + q * sin(a) }
    cut(p, z, tint(c, 0xF0A840, 0.25f), c, th = 0.03f, back = true, bevel = 0.014f)
}
internal fun Art.fence(x0: Float, x1: Float, z: Float, h: Float, c: Int = WHITE) {
    val n = ((x1 - x0) / (h * 0.42f)).toInt().coerceAtLeast(2)
    for (y in floatArrayOf(0.28f, 0.66f)) cut(Cut.poly(x0, h * y, x1, h * y, x1, h * (y + 0.1f), x0, h * (y + 0.1f)), z - 0.008f, tint(c, 0x7A5A50, 0.2f), th = 0.008f)
    for (i in 0..n) { val x = lerp(x0, x1, i / n.toFloat()); val w = h * 0.10f; cut(Cut.poly(x - w, 0f, x + w, 0f, x + w, h * 0.82f, x, h, x - w, h * 0.82f), z, tint(c, 0x7A5A50, 0.12f), c, th = 0.010f, back = true) }
}
internal fun Art.lanternArt(s: Float, c: Int = 0xD9553F) {
    cut(Cut.stroke(Cut.line(-0.05f * s, 0.20f * s, 0f, 0.29f * s, 0.05f * s, 0.20f * s), 0.012f * s), 0f, 0x7A4A35, th = 0.01f)
    prism(0f, 0f, 0.085f * s, 0.055f * s, 0.17f * s, 0.21f * s, 8, tint(c, 0, 0.1f), c); prism(0f, 0f, 0.09f * s, 0.09f * s, -0.02f * s, 0.01f * s, 8, tint(c, 0, 0.2f), c)
    lit(1.6f) { prism(0f, 0f, 0.072f * s, 0.072f * s, 0.01f * s, 0.17f * s, 8, 0xFFC45A, 0xFFE9A8) }
    for (i in 0..3) at(0f, 0f, 0f, ry = i * 90f + 45f) { box(-0.006f * s, 0.006f * s, 0.01f * s, 0.17f * s, 0.066f * s, 0.078f * s, c) }
}

// ---------------------------------------------------------------- commandes
/** Languette à tirer posée au bord de la page : flèche dessinée, sort de [len] vers ([dx], [dz] vers l'enfant). */
internal fun SpreadMaker.pullTab(k: Int, x: Float, z: Float, len: Float, dx: Float, dz: Float, c: Int = 0xFF7F6B, sound: Int = Snd.PAPER) = lay(x, z) {
    val a = kotlin.math.atan2(-dz, dx) * 57.29578f
    part(0f, 0f, 0f, anim = { t -> this.x = dx * len * t[k]; y = -dz * len * t[k]; this.z = 0.004f + 0.003f * (0.5f + 0.5f * sin(t.time * 2.4f)) * (1f - t[k]) }) {
        part(0f, 0f, 0f, rz = a) { art {
            cut(Cut.roundRect(-len - 0.10f, -0.036f, 0.055f, 0.036f, 0.016f), -0.004f, tint(c, 0xFFFFFF, 0.62f), th = 0.006f)
            cut(Cut.ellipse(0.055f, 0f, 0.072f, 0.072f), 0f, tint(c, 0, 0.06f), c, th = 0.014f)
            cut(Cut.round(floatArrayOf(0.026f, -0.034f, 0.026f, 0.034f, 0.096f, 0f), 0.2f), 0.014f, WHITE, th = 0.006f)
        } }
        touch(k, dx * 0.055f, -dz * 0.055f, 0.12f, 0.12f, 0.01f, dx = dx * len, dy = -dz * len, sound = sound, fx = Fx.NONE)
    }
}
/** Roue dentée à tourner du doigt, posée sur la page. */
internal fun SpreadMaker.wheelOn(k: Int, x: Float, z: Float, r: Float, c: Int = 0xFFB84A, sound: Int = Snd.WOOD, face: Art.() -> Unit = { }) = lay(x, z) {
    part(0f, 0f, 0.004f, anim = { t -> rz = -t[k] * 360f }) {
        art {
            val n = 14; val p = FloatArray(n * 8); for (i in 0 until n * 4) { val q = if (i % 4 < 2) r else r * 0.86f; val b = (i + (if (i % 4 == 0) 0.25f else if (i % 4 == 1) -0.25f else 0f)) * 2f * PIF / (n * 4); p[i * 2] = q * cos(b); p[i * 2 + 1] = q * sin(b) }
            cut(Cut.round(p, 0.2f, 2), 0f, c, tint(c, 0xFFFFFF, 0.2f), th = 0.02f)
            dome(0f, 0f, r * 0.66f, r * 0.66f, 0.018f, 0.012f, tint(c, 0xFFFFFF, 0.55f)); face()
            for (i in 0..2) { val b = i * 2.0944f; dome(cos(b) * r * 0.44f, sin(b) * r * 0.44f, r * 0.12f, r * 0.12f, 0.026f, 0.014f, tint(c, 0x7A3A10, 0.35f), n = 14) }
            shiny(1f) { dome(0f, 0f, r * 0.13f, r * 0.13f, 0.028f, 0.016f, 0xC98B2A, 0xFFE9A0, 14) }
        }
    }
    touch(k, 0f, 0f, r * 1.25f, r * 1.25f, 0.02f, sound = sound, fx = Fx.NONE)
}
