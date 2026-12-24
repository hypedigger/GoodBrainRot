package com.goodbrainrot.app.ui.ball

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// La boule qui ramasse tout — le catalogue : tout ce qui se colle, de la bille à la tour.
// Un objet = un modelage (voir Clay), un mot à dire, une taille. Le devant regarde vers +z, le pied est en y = 0.
// Pas de visage sur les objets ni les véhicules ; seuls les animaux ont des yeux.
// ===========================================================================

/**
 * [word] : mot dit quand l'objet se colle, « a: / v: / f: / s: » = clip déjà enregistré (animal, véhicule, fleur, forme ou
 * instrument), « w: » = texte du jeu. [need] : rayon de la boule à partir duquel il se colle (0 = d'après sa taille).
 * [lie] : objet long, il se couche sur la boule. [tints] : couleurs tirées au sort. [deco] : décor, jamais ramassé.
 * [boxy] : son pied est un rectangle (maison), pas un rond. [hop] : il sautille (animal).
 */
internal class BallKind(
    val id: String, val word: String, val need0: Float = 0f, val lie: Boolean = false, val tints: IntArray = WHITE, val deco: Boolean = false,
    val boxy: Boolean = false, val hop: Boolean = false, val glow: Int = 0, val glowR: Float = 0f, val glowY: Float = 0f, val make: Clay.() -> Unit
) {
    var index = 0
    /** Dimensions tirées du maillage (voir [BallKinds.meshes]). */
    var hx = 0f; var hz = 0f; var h = 0f; var foot = 0f; var size = 0f; var need = 0f; var reach = 0f
    lateinit var near: BallMesh
    lateinit var far: BallMesh
    /** Pour ce qui est minuscule à l'écran, et pour toutes les ombres. */
    lateinit var mini: BallMesh

    /** Le modelage à la finesse [q], fondu de plus en plus fort (grilles de [cells] cases, 0 = tel quel) jusqu'à tenir en [limit] triangles. */
    private fun light(q: Float, limit: Int, vararg cells: Int): Clay {
        val full = Clay(q).also { it.make() }; var c = full
        for (n in cells) { c = if (n == 0) full else full.melt(n, 0.95f / n); if (c.ni <= 3 * limit) break }
        return c
    }

    fun build() {
        near = Clay(1f).also { it.make() }.bake(); far = light(0.5f, 1300, 0, 20, 14).bake(); mini = light(0.34f, 520, 11, 8, 6).bake()
        hx = max(-near.lo[0], near.hi[0]); hz = max(-near.lo[2], near.hi[2]); h = near.hi[1]
        foot = min(hx, hz) * 0.55f + max(hx, hz) * 0.35f
        val dx = 2f * hx; val dz = 2f * hz
        size = max(0.5f * Math.cbrt((dx * dz * h).toDouble()).toFloat(), 0.24f * max(h, max(dx, dz)))
        need = if (need0 > 0f) need0 else size * 1.12f
        reach = sqrt(hx * hx + hz * hz + h * h)
    }
}

private val WHITE = intArrayOf(0xFFFFFF)
private val CANDY = intArrayOf(0xFF4D5E, 0xFFB01F, 0x2FB8FF, 0x41CF6B, 0xA66BFF, 0xFF7AB8)
private val CARS = intArrayOf(0xF23D3D, 0xFFA21F, 0x2F9BFF, 0x3CC46A, 0xFFD52E, 0xFF7FB2, 0x8E6BFF, 0x25C7C0)
private val WALLS = intArrayOf(0xFFE2B0, 0xFFC7B0, 0xBFE6D8, 0xF9D3E0, 0xCFE0FF, 0xFFF0C4)

private const val INK = 0x26222E
private const val RUBBER = 0x33303B
private const val GLASS = 0x274C74
private const val CREAM = 0xFFF6E3
private const val WOODY = 0xC98549
private const val STEEL = 0xC9D3DE

private fun Clay.eye(x: Float, y: Float, z: Float, s: Float) {
    c(INK).mat(0.95f, 1f); ball(x, y, z, s, lat = 7, lon = 10)
    c(0xFFFFFF).mat(0.6f); ball(x + s * 0.32f, y + s * 0.42f, z + s * 0.68f, s * 0.34f, lat = 5, lon = 6)
}
private fun Clay.eyes(x: Float, y: Float, z: Float, s: Float) { eye(x, y, z, s); eye(-x, y, z, s) }
/** Roue : pneu dodu, enjoliveur clair. */
private fun Clay.wheel(x: Float, y: Float, z: Float, rad: Float, w: Float, hub: Int = 0xF4F1EA) = at(x, y, z, rz = -90f) {
    c(RUBBER).mat(0.35f, 0.2f); pot(0f, -w, rad * 0.8f, -w, rad, -w * 0.55f, rad, w * 0.55f, rad * 0.8f, w, 0f, w, seg = 18)
    c(hub).mat(0.8f, 0.8f); pot(rad * 0.56f, w * 0.98f, rad * 0.5f, w * 1.18f, rad * 0.2f, w * 1.3f, 0f, w * 1.3f, seg = 12)
    pot(0f, -w * 1.2f, rad * 0.5f, -w * 1.15f, rad * 0.56f, -w * 0.98f, seg = 10)
}
private fun Clay.wheels(x: Float, z0: Float, z1: Float, rad: Float, w: Float, hub: Int = 0xF4F1EA) { for (z in floatArrayOf(z0, z1)) { wheel(x, rad, z, rad, w, hub); at(0f, 0f, 0f, ry = 180f) { wheel(x, rad, -z, rad, w, hub) } } }
private fun Clay.lamp(x: Float, y: Float, z: Float, s: Float, col: Int, k: Float = 0.75f) { for (sx in floatArrayOf(x, -x)) { c(col).mat(0.9f, 1f).lit(k); ball(sx, y, z, s, s, s * 0.5f, lat = 6, lon = 10) } }

/** Voiture de dessin animé : caisse dodue, habitacle vitré, toit et montants. */
private fun Clay.toyCar(roof: Boolean = true, trim: Int = 0xF4F1EA, body: Clay.() -> Unit = { ct() }) {
    body(); mat(0.9f, 1f)
    box(0f, 0.72f, 0f, 0.98f, 0.36f, 2.05f, 0.32f, 0.95f, 0.96f)
    box(0f, 0.86f, 1.15f, 0.84f, 0.24f, 0.82f, 0.22f, 0.9f, 0.9f)
    c(GLASS).mat(1f, 1f); box(0f, 1.34f, -0.28f, 0.82f, 0.36f, 1.12f, 0.18f, 0.84f, 0.72f)
    if (roof) {
        body(); mat(0.9f, 1f); box(0f, 1.72f, -0.28f, 0.74f, 0.09f, 0.86f, 0.09f)
        for (s in intArrayOf(-1, 1)) { rod(s * 0.82f, 1.02f, 0.78f, s * 0.68f, 1.68f, 0.46f, 0.055f); rod(s * 0.82f, 1.02f, -1.36f, s * 0.68f, 1.68f, -1.02f, 0.07f); rod(s * 0.84f, 1.0f, -0.3f, s * 0.71f, 1.68f, -0.3f, 0.055f) }
    }
    c(trim).mat(0.8f, 0.7f); box(0f, 0.52f, 2.02f, 0.86f, 0.1f, 0.12f, 0.09f); box(0f, 0.52f, -2.02f, 0.86f, 0.1f, 0.12f, 0.09f)
    c(INK).mat(0.5f); box(0f, 0.77f, 2.0f, 0.36f, 0.08f, 0.06f, 0.05f)
    lamp(0.62f, 0.82f, 1.98f, 0.17f, 0xFFF3C4); lamp(0.68f, 0.82f, -1.98f, 0.13f, 0xFF4A3D, 0.35f)
    wheels(0.88f, 1.25f, -1.25f, 0.42f, 0.17f)
}

/** Corps à quatre pattes ; renvoie rien, tout est posé autour de l'origine. */
private fun Clay.legs(x: Float, z0: Float, z1: Float, h: Float, rad: Float, leg: Int, hoof: Int) {
    for (sx in floatArrayOf(x, -x)) for (z in floatArrayOf(z0, z1)) { c(leg).mat(0.35f, 0.2f); rod(sx, h, z, sx, rad, z, rad * 1.1f, rad, 9); c(hoof).mat(0.5f); log(sx, 0f, z, rad * 1.18f, rad * 1.2f, seg = 10) }
}

private fun Clay.crown(col: Int, dark: Float, vararg p: Float) {     // houppier : boules (x, y, z, rayon)
    for (i in p.indices step 4) { c(col, dark + (1f - dark) * (0.6f + 0.4f * ((i / 4) % 3) / 2f)).mat(0.32f, 0.25f); ball(p[i], p[i + 1], p[i + 2], p[i + 3], p[i + 3] * 0.92f, p[i + 3], 9, 14) }
}

/** Fenêtre à petits carreaux posée sur un mur qui regarde vers +z. */
internal fun Clay.window(x: Float, y: Float, z: Float, w: Float, h: Float, frame: Int = CREAM, warm: Float = 0.10f, sill: Boolean = true) {
    c(frame).mat(0.5f); box(x, y, z, w + 0.1f, h + 0.1f, 0.07f, 0.05f)
    c(if (warm > 0.3f) 0xFFD37A else 0x7FC4EE).mat(1f, 1f).lit(warm); box(x, y, z + 0.03f, w, h, 0.06f, 0.03f)
    c(frame).mat(0.5f); box(x, y, z + 0.08f, 0.035f, h, 0.03f, 0.02f); box(x, y, z + 0.08f, w, 0.035f, 0.03f, 0.02f)
    if (sill) { c(WOODY).mat(0.4f); box(x, y - h - 0.16f, z + 0.16f, w + 0.16f, 0.09f, 0.2f, 0.05f); for (k in -2..2) { c(if (k % 2 == 0) 0xFF5F7E else 0xFFD13B).mat(0.4f); ball(x + k * w * 0.42f, y - h + 0.02f, z + 0.2f, 0.12f, lat = 5, lon = 8) } }
}
internal fun Clay.door(x: Float, z: Float, w: Float, h: Float, col: Int) {
    c(CREAM).mat(0.5f); box(x, h, z, w + 0.12f, h + 0.1f, 0.08f, 0.06f)
    c(col).mat(0.75f, 0.6f); box(x, h, z + 0.05f, w, h, 0.08f, 0.06f)
    c(0xFFD75A).mat(1f, 1f); ball(x + w * 0.62f, h, z + 0.16f, 0.07f, lat = 5, lon = 8)
    c(0xD9C7B2).mat(0.3f); box(x, 0.08f, z + 0.3f, w + 0.2f, 0.09f, 0.3f, 0.05f)
}
private fun Clay.awning(y: Float, z: Float, w: Float, a: Int, bb: Int) {           // store rayé qui descend vers +z
    val n = 8
    for (i in 0 until n) at(-w + (i + 0.5f) * 2f * w / n, y, z, rx = 24f) {
        c(if (i % 2 == 0) a else bb).mat(0.45f); box(0f, 0f, 0.62f, w / n, 0.05f, 0.62f, 0.04f); ball(0f, -0.04f, 1.22f, w / n, 0.16f, 0.07f, 6, 10)
    }
}
internal fun Clay.chimney(x: Float, y: Float, z: Float) { c(0xD9785F).mat(0.3f); box(x, y, z, 0.3f, 0.62f, 0.3f, 0.06f); c(CREAM); box(x, y + 0.62f, z, 0.37f, 0.09f, 0.37f, 0.05f) }

/** Maison à toit pointu (les murs prennent la couleur de l'exemplaire). */
private fun Clay.house(w: Float, hh: Float, d: Float, roof: Int, doorC: Int, warm: Float, snow: Boolean = false, shop: Boolean = false) {
    ct().mat(0.32f, 0.2f); box(0f, hh, 0f, w, hh, d, 0.16f)
    ct(0.86f); box(0f, 0.25f, 0f, w + 0.08f, 0.25f, d + 0.08f, 0.08f)
    at(0f, 2f * hh, 0f) { ct().mat(0.32f, 0.2f); gable(-0.05f, w, w * 0.98f, d - 0.02f, 0.05f) }
    // toit : deux pans épais qui débordent
    val slope = 44.5f; val len = w * 0.79f
    for (s in intArrayOf(-1, 1)) at(s * w * 0.55f, 2f * hh + w * 0.47f, 0f, rz = -s * slope) {
        c(roof).mat(0.55f, 0.45f); box(0f, 0.10f, 0f, len, 0.13f, d + 0.4f, 0.1f)
        for (k in -2..2) { c(roof, 0.9f); box(k * len * 0.4f, 0.24f, 0f, 0.05f, 0.03f, d + 0.36f, 0.03f) }
        if (snow) { c(0xF7FBFF).mat(0.45f, 0.4f); box(-s * 0.1f, 0.32f, 0f, len * 0.92f, 0.16f, d + 0.3f, 0.15f) }
    }
    c(if (snow) 0xF7FBFF else roof, 1.05f).mat(0.5f); rod(0f, 2f * hh + w * 1.12f, -d - 0.36f, 0f, 2f * hh + w * 1.12f, d + 0.36f, if (snow) 0.26f else 0.17f)
    chimney(w * 0.5f, 2f * hh + w * 0.95f, -d * 0.35f)
    if (snow) { c(0xF7FBFF).mat(0.4f); ball(w * 0.5f, 2f * hh + w * 0.95f + 0.74f, -d * 0.35f, 0.38f, 0.16f, 0.38f, 6, 10) }
    if (shop) {
        c(0x8FD0F2).mat(1f, 1f).lit(warm); box(-w * 0.3f, 1.15f, d, w * 0.5f, 0.75f, 0.07f, 0.05f)
        c(CREAM).mat(0.5f); box(-w * 0.3f, 0.32f, d + 0.05f, w * 0.56f, 0.12f, 0.12f, 0.05f)
        door(w * 0.58f, d, 0.5f, 1.0f, doorC); awning(2.45f, d, w * 0.94f, 0xF5473F, 0xFFFFFF)
        window(-w * 0.42f, 2f * hh - 0.95f, d, 0.46f, 0.55f, warm = warm); window(w * 0.42f, 2f * hh - 0.95f, d, 0.46f, 0.55f, warm = warm)
    } else {
        door(0f, d, 0.55f, 1.05f, doorC); window(-w * 0.62f, 1.55f, d, 0.4f, 0.5f, warm = warm); window(w * 0.62f, 1.55f, d, 0.4f, 0.5f, warm = warm)
        if (hh > 2f) { window(-w * 0.45f, 2f * hh - 0.9f, d, 0.42f, 0.5f, warm = warm); window(w * 0.45f, 2f * hh - 0.9f, d, 0.42f, 0.5f, warm = warm) }
    }
    at(0f, 2f * hh + w * 0.36f, d) { c(CREAM).mat(0.5f); cut(discPath(16, 0.42f), 0.07f, 0.04f); at(0f, 0f, 0.05f) { c(0x7FC4EE).mat(1f, 1f).lit(warm); cut(discPath(14, 0.3f), 0.06f, 0.02f) } }
    for (s in intArrayOf(-1, 1)) at(s * w, 0f, 0f, ry = s * 90f) { window(-d * 0.45f, hh * 1.05f, 0f, 0.42f, 0.55f, warm = warm, sill = false); window(d * 0.45f, hh * 1.05f, 0f, 0.42f, 0.55f, warm = warm, sill = false) }
    at(0f, 0f, -d, ry = 180f) { window(-w * 0.45f, hh * 1.05f, 0f, 0.42f, 0.55f, warm = warm, sill = false); window(w * 0.45f, hh * 1.05f, 0f, 0.42f, 0.55f, warm = warm, sill = false) }
}
internal fun Clay.fir(snow: Boolean) {
    c(0x9A6238).mat(0.25f); log(0f, 0f, 0f, 0.26f, 0.9f, 0.2f, seg = 10)
    for (i in 0..3) {
        val y = 0.7f + i * 0.86f; val rad = 1.42f - i * 0.31f
        c(0x2E9E6B, 0.86f + 0.07f * i).mat(0.3f, 0.2f); pot(0f, y + 0.1f, rad * 0.9f, y, rad, y + 0.12f, rad * 0.52f, y + 0.72f, 0.1f, y + 1.28f, 0f, y + 1.32f, seg = 16)
        if (snow) { c(0xF9FCFF).mat(0.45f, 0.4f); pot(rad * 0.86f, y + 0.31f, rad * 0.55f, y + 0.79f, 0.12f, y + 1.33f, 0f, y + 1.38f, seg = 16) }
    }
}
private fun Clay.person(top: Int, legsC: Int, hat: Clay.() -> Unit) {              // petit bonhomme de bois, sans visage
    c(legsC).mat(0.6f); log(0f, 0f, 0f, 0.26f, 0.42f, 0.24f); c(top).mat(0.7f, 0.6f); pot(0f, 0.38f, 0.27f, 0.4f, 0.32f, 0.6f, 0.2f, 1.0f, 0f, 1.06f, seg = 14)
    for (s in intArrayOf(-1, 1)) { c(top); rod(s * 0.24f, 0.88f, 0f, s * 0.42f, 0.58f, 0.1f, 0.085f); c(0xFFD9B8); ball(s * 0.43f, 0.52f, 0.12f, 0.09f, lat = 6, lon = 8) }
    c(0xFFD9B8).mat(0.6f, 0.5f); ball(0f, 1.24f, 0f, 0.27f); hat()
}
private fun Clay.balloonBunch(cols: IntArray) {
    for (i in cols.indices) { val a = i * 2.4f; val rr = 0.34f * sqrt(i.toFloat()); val x = cos(a) * rr; val z = sin(a) * rr; val y = 2.1f - rr * 0.35f + 0.1f * (i % 2)
        c(0xFFFFFF).mat(0.3f); rod(0f, 0.12f, 0f, x * 0.95f, y - 0.36f, z * 0.95f, 0.012f, seg = 5); c(cols[i]).mat(1f, 1f); ball(x, y, z, 0.29f, 0.35f, 0.29f, 9, 14); pot(0f, y - 0.42f, 0.06f, y - 0.42f, 0.02f, y - 0.34f, seg = 7, x = x, z = z) }
    c(0xFF5F7E).mat(0.8f); log(0f, 0f, 0f, 0.2f, 0.18f)
}

/** Un catalogue d'objets : celui de Roulacolle ([BallKinds]), ou celui d'un jeu qui y ajoute les siens. */
internal interface KindBook { val ALL: List<BallKind>; operator fun get(id: String): BallKind }

internal object BallKinds : KindBook {
    // ------------------------------------------------------------------ minuscule
    private val TINY = listOf(
        BallKind("marble", "w:marble", tints = CANDY) { ct().mat(1f, 1f); ball(0f, 0.075f, 0f, 0.075f); c(0xFFFFFF).mat(1f, 1f); ring(0f, 0.075f, 0f, 0.0725f, 0.006f, 0.014f, 16, 5) },
        BallKind("button", "w:button", tints = CANDY) {
            ct().mat(0.9f, 0.9f); pot(0f, 0f, 0.09f, 0f, 0.105f, 0.012f, 0.105f, 0.03f, 0.09f, 0.042f, 0.075f, 0.03f, 0f, 0.03f, seg = 18)
            c(INK).mat(0.2f); for (k in 0..3) { val a = k * 1.571f + 0.785f; log(cos(a) * 0.028f, 0.026f, sin(a) * 0.028f, 0.011f, 0.006f, seg = 8) }
        },
        BallKind("candy", "w:candy", tints = CANDY) {
            ct().mat(1f, 1f); ball(0f, 0.075f, 0f, 0.095f, 0.075f, 0.075f)
            for (s in intArrayOf(-1, 1)) at(s * 0.085f, 0.075f, 0f, rz = -s * 90f) { ct(0.92f).mat(0.8f, 0.8f); pot(0.012f, 0f, 0.07f, 0.075f, 0.06f, 0.08f, 0f, 0.03f, seg = 9) }
            c(0xFFFFFF).mat(0.9f); for (k in -1..1) at(k * 0.038f, 0.075f, 0f, rz = 90f) { ring(0f, 0f, 0f, if (k == 0) 0.074f else 0.069f, 0.005f, 0.01f, 14, 5) }
        },
        BallKind("ladybug", "a:ladybird", hop = true) {
            c(0xE8362E).mat(0.95f, 1f); ball(0f, 0.035f, 0f, 0.085f, 0.075f, 0.1f, 8, 14, 0.42f); c(INK).mat(0.8f); ball(0f, 0.045f, 0.085f, 0.05f, 0.045f, 0.04f, 7, 10)
            box(0f, 0.09f, -0.01f, 0.006f, 0.024f, 0.09f, 0.005f); for (s in intArrayOf(-1, 1)) { ball(s * 0.045f, 0.088f, 0.03f, 0.02f, 0.012f, 0.02f, 5, 8); ball(s * 0.05f, 0.08f, -0.035f, 0.022f, 0.012f, 0.022f, 5, 8) }
            eyes(0.024f, 0.062f, 0.115f, 0.013f)
        },
        BallKind("die", "w:die") {
            c(0xFFFDF6).mat(0.9f, 0.8f); box(0f, 0.08f, 0f, 0.08f, 0.08f, 0.08f, 0.02f); c(0xE23B4E).mat(0.6f); ball(0f, 0.157f, 0f, 0.022f, 0.008f, 0.022f, 5, 9)
            c(INK); for (s in intArrayOf(-1, 1)) { ball(s * 0.035f, 0.08f + s * 0.035f, 0.077f, 0.014f, 0.014f, 0.007f, 5, 8); ball(0.077f, 0.08f + s * 0.035f, s * 0.035f, 0.007f, 0.014f, 0.014f, 5, 8); ball(-0.077f, 0.08f + s * 0.035f, -s * 0.035f, 0.007f, 0.014f, 0.014f, 5, 8) }
            ball(-0.077f, 0.08f, 0f, 0.007f, 0.014f, 0.014f, 5, 8)
        },
        BallKind("eraser", "w:eraser") { c(0xFF8FA5).mat(0.35f, 0.2f); box(0.04f, 0.045f, 0f, 0.1f, 0.045f, 0.055f, 0.02f); c(0x3F7DE0).mat(0.5f); box(-0.05f, 0.046f, 0f, 0.07f, 0.049f, 0.059f, 0.012f); c(0xFFFFFF); box(-0.05f, 0.046f, 0f, 0.022f, 0.051f, 0.061f, 0.01f) },
        BallKind("star", "s:shape_star", tints = intArrayOf(0xFFC921, 0xFFE05A, 0xFFB01F), glow = 0xFFC94A, glowR = 0.3f) { ct().mat(1f, 1f); at(0f, 0.045f, 0f, rx = -90f) { cut(FloatArray(20) { starPath()[it] * 0.12f }, 0.045f, 0.02f) } }
    )
    // ------------------------------------------------------------------ petit
    private val SMALL = listOf(
        BallKind("pencil", "w:pencil", lie = true, tints = CANDY) {
            at(0f, 0.045f, 0f, rx = 90f) {
                ct().mat(0.9f, 0.8f); pot(0f, -0.3f, 0.045f, -0.3f, 0.045f, 0.2f, seg = 6, crease = 0.9f); c(0xF3CFA0).mat(0.2f); pot(0.045f, 0.2f, 0.018f, 0.29f, seg = 6, crease = 0.9f); ct(0.8f); pot(0.018f, 0.29f, 0f, 0.33f, seg = 6)
                c(STEEL).mat(1f, 1f); pot(0.047f, -0.34f, 0.047f, -0.28f, seg = 12); c(0xFF8FA5).mat(0.3f); pot(0f, -0.4f, 0.03f, -0.395f, 0.043f, -0.38f, 0.043f, -0.34f, seg = 12)
            }
        },
        BallKind("cherry", "w:cherry") {
            for (s in intArrayOf(-1, 1)) { c(0xE0203A).mat(1f, 1f); ball(s * 0.085f, 0.085f, s * 0.02f, 0.085f); c(0x4E9B3A).mat(0.4f); worm(floatArrayOf(s * 0.085f, 0.165f, s * 0.02f, s * 0.06f, 0.24f, 0f, 0f, 0.32f, 0f), 0.009f, seg = 6) }
            c(0x5DBB45).mat(0.5f); at(0.05f, 0.33f, 0f, rz = -20f) { ball(0.03f, 0f, 0f, 0.07f, 0.014f, 0.035f, 6, 10) }
        },
        BallKind("strawberry", "w:strawberry") {
            c(0xF0344A).mat(0.9f, 0.9f); pot(0f, 0f, 0.035f, 0.012f, 0.085f, 0.09f, 0.115f, 0.18f, 0.095f, 0.235f, 0f, 0.255f, seg = 14)
            c(0xFFE07A).mat(0.6f); for (i in 0 until 14) { val a = i * 2.4f; val t = 0.05f + 0.011f * i; val rr = 0.05f + min(t, 0.17f) * 0.38f; ball(cos(a) * rr, t, sin(a) * rr, 0.009f, 0.013f, 0.009f, 4, 6) }
            c(0x55B944).mat(0.5f); for (i in 0..4) at(0f, 0.25f, 0f, ry = i * 72f) { ball(0.055f, 0f, 0f, 0.06f, 0.012f, 0.026f, 5, 8) }; rod(0f, 0.25f, 0f, 0.01f, 0.31f, 0f, 0.012f)
        },
        BallKind("apple", "w:apple", tints = intArrayOf(0xF03A3A, 0x86CE3E, 0xFFC02E)) {
            ct().mat(1f, 1f); pot(0f, 0.02f, 0.05f, 0f, 0.13f, 0.05f, 0.165f, 0.16f, 0.14f, 0.27f, 0.07f, 0.305f, 0f, 0.27f, seg = 16)
            c(0x7A4B2A).mat(0.3f); rod(0f, 0.27f, 0f, 0.02f, 0.37f, 0f, 0.011f); c(0x5DBB45).mat(0.6f); at(0.02f, 0.34f, 0f, rz = 25f) { ball(0.055f, 0f, 0f, 0.06f, 0.012f, 0.032f, 6, 9) }
        },
        BallKind("block", "w:block", tints = CANDY) {
            ct().mat(0.8f, 0.7f); box(0f, 0.17f, 0f, 0.17f, 0.17f, 0.17f, 0.035f); c(CREAM).mat(0.6f)
            for (k in 0..3) at(0f, 0.17f, 0f, ry = k * 90f) { at(0f, 0f, 0.168f) { val p = when (k) { 0 -> starPath(); 1 -> heartPath(); 2 -> discPath(); else -> floatArrayOf(-0.9f, -0.75f, 0.9f, -0.75f, 0f, 0.9f) }; cut(FloatArray(p.size) { p[it] * 0.095f }, 0.014f, 0.006f) } }
        },
        BallKind("duckling", "a:duck", hop = true) {
            c(0xFFD21F).mat(0.95f, 1f); ball(0f, 0.12f, -0.01f, 0.15f, 0.12f, 0.19f); at(0f, 0.16f, -0.17f, rx = 35f) { ball(0f, 0f, 0f, 0.07f, 0.05f, 0.09f, 6, 10) }; ball(0f, 0.31f, 0.1f, 0.115f)
            for (s in intArrayOf(-1, 1)) ball(s * 0.14f, 0.15f, -0.03f, 0.035f, 0.07f, 0.1f, 6, 10); c(0xFF8A1F).mat(0.8f); ball(0f, 0.29f, 0.215f, 0.06f, 0.025f, 0.06f, 6, 10); eyes(0.055f, 0.345f, 0.19f, 0.02f)
        },
        BallKind("snail", "a:snail", hop = true) {
            c(0xE9B98A).mat(0.6f, 0.5f); worm(floatArrayOf(0f, 0.035f, -0.2f, 0f, 0.045f, 0f, 0f, 0.06f, 0.14f, 0f, 0.13f, 0.2f), 0.035f, 0.055f)
            for (s in intArrayOf(-1, 1)) { rod(s * 0.03f, 0.15f, 0.21f, s * 0.05f, 0.24f, 0.23f, 0.012f); eye(s * 0.05f, 0.25f, 0.23f, 0.02f) }
            c(0xFF7F6A).mat(0.95f, 1f); at(0f, 0.16f, -0.03f, rz = 90f) { ball(0f, 0f, 0f, 0.13f, 0.075f, 0.13f); c(0xFFD9A8); ring(0f, 0.045f, 0f, 0.085f, 0.014f, 0.02f, 16, 6); ring(0f, 0.068f, 0f, 0.035f, 0.012f, 0.016f, 12, 5); ring(0f, -0.045f, 0f, 0.085f, 0.014f, 0.02f, 16, 6) }
        },
        BallKind("mushroom", "w:mushroom") {
            c(0xFFF2DC).mat(0.4f); log(0f, 0f, 0f, 0.075f, 0.18f, 0.06f, seg = 12); c(0xF0443C).mat(0.95f, 1f); pot(0.05f, 0.16f, 0.16f, 0.145f, 0.18f, 0.17f, 0.15f, 0.25f, 0.08f, 0.305f, 0f, 0.32f, seg = 18)
            c(0xFFFFFF).mat(0.6f); for (i in 0..5) { val a = i * 1.9f; val k = if (i % 2 == 0) 0.135f else 0.08f; ball(cos(a) * k, if (i % 2 == 0) 0.265f else 0.305f, sin(a) * k, 0.028f, 0.014f, 0.028f, 5, 8) }
        },
        BallKind("butterfly", "a:butterfly", tints = CANDY, hop = true) {
            c(INK).mat(0.6f); rod(0f, 0.1f, -0.1f, 0f, 0.13f, 0.12f, 0.022f, 0.028f); for (s in intArrayOf(-1, 1)) {
                worm(floatArrayOf(s * 0.01f, 0.14f, 0.13f, s * 0.04f, 0.2f, 0.18f, s * 0.07f, 0.22f, 0.2f), 0.006f, 0.009f, 5)
                at(s * 0.02f, 0.13f, 0f, rz = s * 28f) { ct().mat(0.7f); ball(s * 0.12f, 0f, 0.05f, 0.12f, 0.012f, 0.1f, 6, 12); ct(0.85f); ball(s * 0.09f, 0f, -0.09f, 0.09f, 0.012f, 0.075f, 6, 12); c(0xFFFFFF); ball(s * 0.14f, 0.006f, 0.06f, 0.045f, 0.012f, 0.04f, 5, 9) } }
        },
        BallKind("heart", "s:shape_heart", tints = intArrayOf(0xFF4569, 0xFF7AB8, 0xFF5E3D)) { ct().mat(1f, 1f); at(0f, 0.17f, 0f) { val p = heartPath(); cut(FloatArray(p.size) { p[it] * 0.18f }, 0.075f, 0.045f) } },
        BallKind("mouse", "a:mouse", hop = true) {
            c(0xB9BCCB).mat(0.35f, 0.2f); ball(0f, 0.1f, -0.03f, 0.105f, 0.095f, 0.15f); ball(0f, 0.15f, 0.12f, 0.085f, 0.08f, 0.09f); c(0xFF9FB2).mat(0.6f); ball(0f, 0.14f, 0.21f, 0.02f, lat = 5, lon = 8)
            worm(floatArrayOf(0f, 0.07f, -0.16f, 0.06f, 0.05f, -0.24f, 0f, 0.07f, -0.33f), 0.014f, 0.007f, 6); for (s in intArrayOf(-1, 1)) { c(0xB9BCCB); ball(s * 0.075f, 0.23f, 0.09f, 0.055f, 0.055f, 0.018f, 6, 12); c(0xFFB6C4); ball(s * 0.075f, 0.23f, 0.1f, 0.038f, 0.038f, 0.014f, 5, 10) }; eyes(0.04f, 0.175f, 0.185f, 0.016f)
        },
        BallKind("cup", "w:cup", tints = CANDY) {
            ct().mat(1f, 1f); pot(0f, 0f, 0.12f, 0f, 0.14f, 0.03f, 0.165f, 0.3f, 0.15f, 0.31f, 0.14f, 0.29f, 0.125f, 0.22f, seg = 18); c(0x7A4630).mat(1f, 1f); pot(0.13f, 0.24f, 0f, 0.24f, seg = 16)
            ct(); at(0.15f, 0.16f, 0f) { arc(0f, 0f, 0f, 0.08f, -80f, 80f, 0.022f) }; c(0xFFFFFF).mat(0.7f); for (i in 0..5) { val a = i * 1.047f; ball(cos(a) * 0.152f, 0.14f, sin(a) * 0.152f, 0.022f, lat = 5, lon = 7) }
        },
        BallKind("icecream", "w:icecream", tints = intArrayOf(0xFF9CC0, 0xB9E6C2, 0xFFE3A0, 0xA9744E)) {
            c(0xE7A955).mat(0.4f); at(0f, 0f, 0f) { pot(0f, 0f, 0.13f, 0.34f, 0.12f, 0.36f, 0f, 0.36f, seg = 12) }; for (i in 0..5) at(0f, 0f, 0f, ry = i * 60f) { c(0xC98838); rod(0.012f, 0.03f, 0f, 0.13f, 0.34f, 0.03f, 0.007f, seg = 5) }
            ct().mat(0.85f, 0.8f); ball(0f, 0.44f, 0f, 0.155f, 0.14f, 0.155f); ct(0.93f); ring(0f, 0.365f, 0f, 0.125f, 0.035f, 0.03f, 18, 7); c(0xE0203A).mat(1f, 1f); ball(0f, 0.6f, 0f, 0.045f, lat = 7, lon = 10)
        },
        BallKind("snowflake", "w:snowflake", tints = intArrayOf(0xCDEBFF, 0xFFFFFF, 0xA9D8FF)) {
            ct().mat(1f, 1f); at(0f, 0.17f, 0f) { for (k in 0..5) at(0f, 0f, 0f, rz = k * 60f) { rod(0f, 0f, 0f, 0f, 0.16f, 0f, 0.02f, 0.015f, 6); rod(0f, 0.09f, 0f, 0.05f, 0.14f, 0f, 0.013f, seg = 5); rod(0f, 0.09f, 0f, -0.05f, 0.14f, 0f, 0.013f, seg = 5) } }
        },
        BallKind("bauble", "w:bauble", tints = CANDY) { ct().mat(1f, 1f); ball(0f, 0.13f, 0f, 0.13f); c(0xFFFFFF).mat(1f, 1f); ring(0f, 0.13f, 0f, 0.127f, 0.007f, 0.016f, 20, 5); c(0xFFD35A).mat(1f, 1f); log(0f, 0.245f, 0f, 0.04f, 0.045f, seg = 10); at(0f, 0.31f, 0f) { arc(0f, 0f, 0f, 0.028f, 0f, 360f, 0.007f, 12, 5) } },
        BallKind("popcorn", "w:popcorn") {
            for (i in 0..3) at(0f, 0f, 0f, ry = i * 90f) { for (k in -2..2) { c(if ((k + 2) % 2 == 0) 0xF0413F else 0xFFFFFF).mat(0.5f); box(k * 0.056f, 0.17f, 0.115f, 0.028f, 0.17f, 0.02f, 0.008f, 1.15f, 1f, 0.025f) } }
            c(0xE8E0D2); box(0f, 0.16f, 0f, 0.115f, 0.15f, 0.115f, 0.01f, 1.15f, 1.15f); for (i in 0..15) { val a = i * 2.4f; val k = 0.036f * sqrt(i.toFloat()); c(if (i % 3 == 0) 0xFFE39A else 0xFFF8E4).mat(0.4f); ball(cos(a) * k, 0.4f - k * 0.5f, sin(a) * k, 0.05f, lat = 5, lon = 8) }
        }
    )
    // ------------------------------------------------------------------ moyen
    private val MEDIUM = listOf(
        BallKind("football", "w:ball", tints = CANDY) { ct().mat(1f, 1f); ball(0f, 0.3f, 0f, 0.3f, lat = 12, lon = 18); c(0xFFFFFF).mat(0.95f, 1f); for (k in 0..2) at(0f, 0.3f, 0f, ry = k * 60f, rx = 90f) { ring(0f, 0f, 0f, 0.292f, 0.014f, 0.045f, 24, 6) } },
        BallKind("book", "w:book", tints = CANDY) { ct().mat(0.7f, 0.6f); box(0f, 0.02f, 0f, 0.3f, 0.02f, 0.4f, 0.015f); box(0f, 0.16f, 0f, 0.3f, 0.02f, 0.4f, 0.015f); box(-0.29f, 0.09f, 0f, 0.025f, 0.09f, 0.4f, 0.02f); c(0xFFF8E6).mat(0.2f); box(0.0f, 0.09f, 0f, 0.27f, 0.055f, 0.37f, 0.008f); c(0xFFE07A).mat(0.9f); at(0.03f, 0.182f, 0f, rx = -90f) { val p = starPath(); cut(FloatArray(20) { p[it] * 0.15f }, 0.012f, 0.005f) } },
        BallKind("tulip", "f:tulip", tints = intArrayOf(0xFF4D6A, 0xFFB01F, 0xFF8FC2, 0xA66BFF)) {
            c(0x4FAE46).mat(0.45f); rod(0f, 0f, 0f, 0f, 0.6f, 0f, 0.026f); for (s in intArrayOf(-1, 1)) at(0f, 0.04f, 0f, rz = -s * 24f, ry = 20f) { ball(0f, 0.2f, 0f, 0.05f, 0.21f, 0.016f, 7, 9) }
            ct().mat(0.75f, 0.6f); for (k in 0..5) at(0f, 0.6f, 0f, ry = k * 60f) { at(0.052f, 0.12f, 0f, rz = -8f) { ball(0f, 0f, 0f, 0.05f, 0.14f, 0.075f, 7, 9) } }
        },
        BallKind("daisy", "f:daisy") { c(0x4FAE46).mat(0.45f); rod(0f, 0f, 0f, 0f, 0.42f, 0f, 0.02f); at(0f, 0.44f, 0.01f, rx = 40f) { c(0xFFFFFF).mat(0.5f); for (k in 0..8) at(0f, 0f, 0f, ry = k * 40f) { ball(0.13f, 0f, 0f, 0.075f, 0.014f, 0.038f, 5, 8) }; c(0xFFC21F).mat(0.6f); ball(0f, 0.012f, 0f, 0.07f, 0.04f, 0.07f, 6, 12) } },
        BallKind("sunflower", "f:sunflower") { c(0x4FAE46).mat(0.45f); rod(0f, 0f, 0f, 0f, 1.15f, 0f, 0.04f); for (s in intArrayOf(-1, 1)) at(0f, 0.4f, 0f, rz = -s * 55f) { ball(0f, 0.2f, 0f, 0.1f, 0.2f, 0.02f, 6, 9) }; at(0f, 1.2f, 0.05f, rx = 70f) { c(0xFFC21F).mat(0.6f); for (k in 0..12) at(0f, 0f, 0f, ry = k * 27.7f) { ball(0.27f, 0f, 0f, 0.13f, 0.02f, 0.06f, 5, 8) }; c(0x7A4A25).mat(0.4f); ball(0f, 0.02f, 0f, 0.19f, 0.06f, 0.19f, 7, 14) } },
        BallKind("hen", "a:hen", hop = true) {
            c(0xFFFFFF).mat(0.4f, 0.3f); ball(0f, 0.3f, -0.02f, 0.2f, 0.19f, 0.25f); ball(0f, 0.5f, 0.17f, 0.115f, 0.15f, 0.115f); at(0f, 0.42f, -0.24f, rx = -40f) { ball(0f, 0f, 0f, 0.09f, 0.15f, 0.06f, 7, 10) }
            for (s in intArrayOf(-1, 1)) { c(0xF1EDE4); ball(s * 0.19f, 0.32f, -0.03f, 0.04f, 0.1f, 0.15f, 6, 10); c(0xFF9A1F).mat(0.6f); rod(s * 0.08f, 0.14f, 0f, s * 0.08f, 0.02f, 0f, 0.02f, seg = 6); box(s * 0.08f, 0.015f, 0.04f, 0.045f, 0.015f, 0.07f, 0.012f) }
            c(0xF03A3A).mat(0.8f); for (k in -1..1) ball(0f, 0.66f - 0.02f * k * k, 0.17f + k * 0.055f, 0.022f, 0.045f, 0.035f, 5, 8); ball(0f, 0.4f, 0.28f, 0.025f, 0.045f, 0.02f, 5, 8); c(0xFFB01F).mat(0.8f); at(0f, 0.5f, 0.27f, rx = 90f) { pot(0.04f, 0f, 0f, 0.09f, seg = 8) }; eyes(0.06f, 0.55f, 0.255f, 0.02f)
        },
        BallKind("cat", "a:cat", tints = intArrayOf(0xFF9E45, 0x8C8FA3, 0x4A4555, 0xFFE8CF), hop = true) {
            ct().mat(0.35f, 0.2f); ball(0f, 0.26f, -0.05f, 0.19f, 0.2f, 0.25f); ball(0f, 0.5f, 0.17f, 0.18f, 0.165f, 0.16f); for (s in intArrayOf(-1, 1)) { at(s * 0.11f, 0.61f, 0.16f, rz = -s * 14f) { pot(0.065f, 0f, 0.035f, 0.07f, 0f, 0.13f, seg = 8) }; for (z in floatArrayOf(-0.17f, 0.12f)) rod(s * 0.1f, 0.2f, z, s * 0.1f, 0.045f, z, 0.05f) }
            worm(floatArrayOf(0f, 0.25f, -0.28f, 0f, 0.3f, -0.42f, 0.03f, 0.48f, -0.46f, 0.08f, 0.6f, -0.4f), 0.035f, 0.03f); c(0xFFFFFF).mat(0.35f); ball(0f, 0.45f, 0.3f, 0.075f, 0.05f, 0.04f, 6, 10); c(0xFF8FA5).mat(0.8f); ball(0f, 0.475f, 0.335f, 0.02f, 0.014f, 0.014f, 5, 7); eyes(0.075f, 0.53f, 0.31f, 0.026f)
        },
        BallKind("rabbit", "a:rabbit", tints = intArrayOf(0xFFFFFF, 0xD9B38C, 0xC7CAD8), hop = true) {
            ct().mat(0.3f, 0.2f); ball(0f, 0.2f, -0.04f, 0.17f, 0.18f, 0.22f); ball(0f, 0.41f, 0.13f, 0.14f, 0.135f, 0.14f); ball(0f, 0.2f, -0.26f, 0.065f, lat = 6, lon = 9); for (s in intArrayOf(-1, 1)) { at(s * 0.06f, 0.5f, 0.1f, rz = -s * 10f, rx = -8f) { ct().mat(0.3f, 0.2f); ball(0f, 0.15f, 0f, 0.045f, 0.17f, 0.03f, 8, 10); c(0xFFB6C4); ball(0f, 0.15f, 0.018f, 0.026f, 0.13f, 0.02f, 7, 8) }; ct(); ball(s * 0.1f, 0.05f, 0.1f, 0.05f, 0.045f, 0.09f, 6, 9) }
            c(0xFF8FA5).mat(0.8f); ball(0f, 0.41f, 0.268f, 0.02f, 0.015f, 0.014f, 5, 7); eyes(0.07f, 0.45f, 0.235f, 0.024f)
        },
        BallKind("hedgehog", "a:hedgehog", hop = true) { c(0xE9C49B).mat(0.4f); ball(0f, 0.15f, 0.1f, 0.14f, 0.13f, 0.17f); c(INK).mat(0.9f); ball(0f, 0.16f, 0.285f, 0.028f, lat = 6, lon = 8); c(0x8A6147).mat(0.25f, 0.1f); ball(0f, 0.17f, -0.05f, 0.18f, 0.17f, 0.2f); for (i in 0..41) { val t = 0.35f + 0.62f * i / 41f; val a = i * 2.4f; val y = -cos(t * PI_F); val rr = sin(t * PI_F); val zz = sin(a) * rr; if (zz > 0.72f) continue; val nx = cos(a) * rr; c(0x6E4C38, 1f + 0.25f * (i % 2)); rod(nx * 0.165f, 0.17f + y * 0.155f, -0.05f + zz * 0.185f, nx * 0.25f, 0.17f + y * 0.24f, -0.07f + zz * 0.26f, 0.024f, 0.004f, 5) }; eyes(0.055f, 0.2f, 0.225f, 0.02f) },
        BallKind("flowerpot", "w:flowerpot", tints = CANDY) { c(0xDE7A4B).mat(0.45f); pot(0f, 0f, 0.16f, 0f, 0.21f, 0.26f, 0.25f, 0.26f, 0.25f, 0.34f, 0.21f, 0.35f, 0.2f, 0.31f, seg = 16); c(0x6B4530).mat(0.1f); pot(0.2f, 0.31f, 0f, 0.33f, seg = 12); c(0x55B944).mat(0.4f); for (i in 0..4) { val a = i * 1.257f; ball(cos(a) * 0.14f, 0.42f, sin(a) * 0.14f, 0.12f, lat = 6, lon = 9) }; ball(0f, 0.5f, 0f, 0.15f, lat = 7, lon = 10); ct().mat(0.7f); for (i in 0..7) { val a = i * 2.4f; val k = 0.07f * sqrt(i.toFloat()); ball(cos(a) * k, 0.65f - k * 0.7f, sin(a) * k, 0.06f, lat = 6, lon = 9) } },
        BallKind("watermelon", "w:watermelon") { for (i in 0..11) { c(if (i % 2 == 0) 0x2E9148 else 0x8FD45E).mat(0.95f, 1f); val a0 = i * 30f; at(0f, 0.28f, 0f, ry = a0) { val n = 7; for (k in 0 until n) { val p0 = k * PI_F / n; val p1 = (k + 1) * PI_F / n; val x0 = -cos(p0) * 0.36f; val x1 = -cos(p1) * 0.36f; val r0 = sin(p0) * 0.28f; val r1 = sin(p1) * 0.28f; for (s in 0..1) { val w0 = -0.262f + s * 0.262f; val w1 = w0 + 0.262f
            val a = vtx(r0 * sin(w0), x0, r0 * cos(w0), sin(w0) * sin(p0), -cos(p0) * 0.78f, cos(w0) * sin(p0)); val b = vtx(r0 * sin(w1), x0, r0 * cos(w1), sin(w1) * sin(p0), -cos(p0) * 0.78f, cos(w1) * sin(p0)); val d = vtx(r1 * sin(w1), x1, r1 * cos(w1), sin(w1) * sin(p1), -cos(p1) * 0.78f, cos(w1) * sin(p1)); val e = vtx(r1 * sin(w0), x1, r1 * cos(w0), sin(w0) * sin(p1), -cos(p1) * 0.78f, cos(w0) * sin(p1)); tri(a, b, d); tri(a, d, e) } } } } },
        BallKind("cone", "w:cone") { c(0xFF7A1F).mat(0.7f, 0.6f); box(0f, 0.04f, 0f, 0.32f, 0.04f, 0.32f, 0.03f); pot(0.24f, 0.07f, 0.17f, 0.3f, seg = 16); c(0xFFFFFF).mat(0.7f); pot(0.17f, 0.3f, 0.115f, 0.5f, seg = 16); c(0xFF7A1F); pot(0.115f, 0.5f, 0.055f, 0.7f, 0.04f, 0.72f, 0f, 0.72f, seg = 16) },
        BallKind("xylophone", "s:activity_xylophone") { c(WOODY).mat(0.5f); for (s in intArrayOf(-1, 1)) at(0f, 0.05f, s * 0.13f, ry = s * 8f) { box(0f, 0f, 0f, 0.5f, 0.05f, 0.035f, 0.02f) }; for (i in 0..6) { c(CANDY[(i * 5 + (i / 6)) % 6], 1f).mat(1f, 0.9f); box(-0.42f + i * 0.14f, 0.13f, 0f, 0.055f, 0.022f, 0.3f - i * 0.026f, 0.015f) } },
        BallKind("guitar", "s:activity_guitar", lie = true) { at(0f, 0.07f, 0f, rx = -90f) { c(0xE8963A).mat(1f, 1f); at(0f, -0.32f, 0f) { cut(discPath(20, 0.27f, 0.25f), 0.07f, 0.025f) }; at(0f, 0.02f, 0f) { cut(discPath(18, 0.2f, 0.19f), 0.068f, 0.025f) }; c(0x3A241A).mat(0.4f); at(0f, -0.08f, 0.066f) { cut(discPath(14, 0.085f), 0.008f, 0.002f) }; c(0x6B3F26).mat(0.6f); box(0f, 0.45f, 0.065f, 0.045f, 0.38f, 0.022f, 0.015f); box(0f, 0.88f, 0.06f, 0.07f, 0.09f, 0.025f, 0.015f); box(0f, -0.38f, 0.08f, 0.1f, 0.02f, 0.015f, 0.008f); c(0xFFFFFF).mat(1f); for (k in -1..1) rod(k * 0.022f, -0.38f, 0.098f, k * 0.018f, 0.86f, 0.092f, 0.004f, seg = 5) } },
        BallKind("drum", "s:inst_drums", tints = CANDY) { ct().mat(0.95f, 0.9f); pot(0f, 0.03f, 0.36f, 0.03f, 0.36f, 0.43f, seg = 20); c(0xFFF8E6).mat(0.5f); pot(0.35f, 0.44f, 0.3f, 0.47f, 0f, 0.475f, seg = 20); c(0xFFD35A).mat(1f, 1f); ring(0f, 0.05f, 0f, 0.36f, 0.03f, n = 22); ring(0f, 0.43f, 0f, 0.36f, 0.03f, n = 22); c(0xFFFFFF).mat(0.6f); for (i in 0..11) { val a = i * TWO_PI / 12; val t = if (i % 2 == 0) 0.08f else 0.4f; rod(cos(a) * 0.365f, t, sin(a) * 0.365f, cos(a + TWO_PI / 12) * 0.365f, 0.48f - t, sin(a + TWO_PI / 12) * 0.365f, 0.011f, seg = 5); if (i == 3) { c(WOODY); rod(-0.2f, 0.5f, 0.1f, 0.3f, 0.52f, -0.22f, 0.02f); ball(-0.2f, 0.5f, 0.1f, 0.04f, lat = 6, lon = 8); c(0xFFFFFF) } } },
        BallKind("penguin", "a:penguin", hop = true) { c(0x2C3350).mat(0.7f, 0.6f); pot(0f, 0.03f, 0.19f, 0.04f, 0.24f, 0.2f, 0.2f, 0.45f, 0.17f, 0.6f, 0.11f, 0.72f, 0f, 0.76f, seg = 16); c(0xFFFFFF).mat(0.5f); ball(0f, 0.27f, 0.07f, 0.18f, 0.23f, 0.185f); for (s in intArrayOf(-1, 1)) { ball(s * 0.065f, 0.59f, 0.1f, 0.075f, 0.085f, 0.07f, 7, 10); c(0x2C3350); at(s * 0.21f, 0.42f, 0f, rz = s * 24f) { ball(0f, -0.1f, 0f, 0.035f, 0.17f, 0.08f, 7, 9) }; c(0xFFA21F).mat(0.7f); ball(s * 0.09f, 0.03f, 0.11f, 0.075f, 0.03f, 0.1f, 6, 9); c(0xFFFFFF).mat(0.5f) }; c(0xFFA21F).mat(0.9f); at(0f, 0.55f, 0.16f, rx = 90f) { pot(0.045f, 0f, 0f, 0.1f, seg = 8) }; eyes(0.06f, 0.62f, 0.162f, 0.02f) },
        BallKind("gift", "w:gift", tints = CANDY) { ct().mat(0.7f, 0.6f); box(0f, 0.25f, 0f, 0.3f, 0.25f, 0.3f, 0.03f); ct(0.93f); box(0f, 0.5f, 0f, 0.33f, 0.07f, 0.33f, 0.025f); c(0xFFE07A).mat(1f, 1f); box(0f, 0.29f, 0f, 0.055f, 0.292f, 0.336f, 0.01f); box(0f, 0.29f, 0f, 0.336f, 0.292f, 0.055f, 0.01f); for (s in intArrayOf(-1, 1)) at(0f, 0.6f, 0f, rz = s * 28f) { at(s * 0.13f, 0.03f, 0f) { val p = discPath(12, 0.13f, 0.075f); cut(p, 0.05f, 0.03f) } }; ball(0f, 0.61f, 0f, 0.055f, lat = 6, lon = 9) },
        BallKind("lantern", "w:lantern", tints = intArrayOf(0xFF5A4D, 0xFFB01F, 0xFF7AB8, 0x5CD1FF), glow = 0xFFA64A, glowR = 1.3f, glowY = 0.35f) { ct().mat(0.5f, 0.3f).lit(0.55f); tint = 1f; pot(0.12f, 0.08f, 0.24f, 0.18f, 0.28f, 0.33f, 0.24f, 0.48f, 0.12f, 0.58f, seg = 14); c(0x6B3A28).mat(0.5f); log(0f, 0f, 0f, 0.13f, 0.09f); log(0f, 0.57f, 0f, 0.13f, 0.08f); at(0f, 0.68f, 0f) { arc(0f, 0f, 0f, 0.06f, 0f, 360f, 0.014f, 12, 5) } },
        BallKind("teddy", "a:bear", hop = true) { c(0xC98B55).mat(0.25f, 0.1f); ball(0f, 0.27f, 0f, 0.23f, 0.25f, 0.2f); ball(0f, 0.62f, 0.03f, 0.2f, 0.18f, 0.18f); for (s in intArrayOf(-1, 1)) { ball(s * 0.16f, 0.77f, 0.01f, 0.075f, 0.075f, 0.045f, 7, 10); rod(s * 0.2f, 0.4f, 0.04f, s * 0.31f, 0.24f, 0.14f, 0.07f, 0.08f); rod(s * 0.12f, 0.1f, 0.05f, s * 0.17f, 0.09f, 0.26f, 0.085f, 0.09f); c(0xF1D3A8); ball(s * 0.175f, 0.09f, 0.335f, 0.06f, 0.06f, 0.025f, 6, 10); c(0xC98B55) }; c(0xF1D3A8); ball(0f, 0.27f, 0.09f, 0.15f, 0.17f, 0.13f); ball(0f, 0.57f, 0.17f, 0.085f, 0.07f, 0.07f, 7, 10); c(INK).mat(0.9f); ball(0f, 0.6f, 0.235f, 0.03f, 0.022f, 0.02f, 6, 8); eyes(0.08f, 0.665f, 0.185f, 0.024f); c(0xFF5F7E).mat(0.6f); at(0f, 0.44f, 0.19f) { ball(0f, 0f, 0f, 0.03f, lat = 5, lon = 8); ball(0.07f, 0f, 0f, 0.055f, 0.04f, 0.025f, 5, 8); ball(-0.07f, 0f, 0f, 0.055f, 0.04f, 0.025f, 5, 8) } },
        BallKind("dog", "a:dog", tints = intArrayOf(0xD99A5B, 0xF2E1C8, 0x8A5D42), hop = true) { ct().mat(0.35f, 0.2f); ball(0f, 0.4f, -0.05f, 0.21f, 0.2f, 0.34f); ball(0f, 0.68f, 0.3f, 0.19f, 0.18f, 0.18f); for (s in intArrayOf(-1, 1)) for (z in floatArrayOf(-0.24f, 0.17f)) rod(s * 0.12f, 0.35f, z, s * 0.12f, 0.055f, z, 0.062f); worm(floatArrayOf(0f, 0.48f, -0.35f, 0f, 0.6f, -0.47f, 0f, 0.76f, -0.5f), 0.045f, 0.025f); ct(1f); c(0xFFF6E3); ball(0f, 0.62f, 0.46f, 0.1f, 0.08f, 0.1f, 7, 10); c(INK).mat(0.95f); ball(0f, 0.665f, 0.55f, 0.038f, 0.028f, 0.025f, 6, 8); ct(0.62f).mat(0.35f); for (s in intArrayOf(-1, 1)) at(s * 0.18f, 0.78f, 0.27f, rz = s * 18f) { ball(0f, -0.09f, 0f, 0.045f, 0.13f, 0.08f, 7, 9) }; c(0xF03A3A).mat(0.9f); at(0f, 0.55f, 0.2f, rx = 35f) { ring(0f, 0f, 0f, 0.155f, 0.028f, n = 16, m0 = 6) }; eyes(0.08f, 0.735f, 0.45f, 0.027f) }
    )
    // ------------------------------------------------------------------ grand
    private val LARGE = listOf(
        BallKind("barrel", "w:barrel") { for (i in 0..3) { val y = i * 0.25f; val a = floatArrayOf(0.33f, 0.4f, 0.42f, 0.4f, 0.33f); c(0xC47E43, 1f - 0.05f * (i % 2)).mat(0.45f); pot(a[i], y, a[i + 1], y + 0.25f, seg = 16) }; c(0x9C602F); pot(0.33f, 1f, 0.29f, 1f, 0.29f, 0.95f, 0f, 0.95f, seg = 16); c(0x6C7480).mat(0.95f, 0.9f); ring(0f, 0.2f, 0f, 0.385f, 0.022f, 0.045f, 20, 5); ring(0f, 0.8f, 0f, 0.385f, 0.022f, 0.045f, 20, 5) },
        BallKind("crate", "w:crate") { c(0xDFA561).mat(0.35f); box(0f, 0.4f, 0f, 0.37f, 0.37f, 0.37f, 0.02f); c(0xC4853F); for (k in 0..3) at(0f, 0.4f, 0f, ry = k * 90f) { box(0f, 0.33f, 0.37f, 0.4f, 0.065f, 0.035f, 0.02f); box(0f, -0.33f, 0.37f, 0.4f, 0.065f, 0.035f, 0.02f); at(0f, 0f, 0.37f, rz = 45f) { box(0f, 0f, 0f, 0.42f, 0.055f, 0.022f, 0.015f) } }; for (i in 0..8) { val a = i * 2.4f; val k = 0.09f * sqrt(i.toFloat()); c(if (i % 3 == 0) 0x86CE3E else 0xFF9A1F).mat(0.95f, 1f); ball(cos(a) * k, 0.86f - k * 0.3f, sin(a) * k, 0.12f, lat = 7, lon = 10) } },
        BallKind("sheep", "a:sheep", hop = true) {
            legs(0.2f, 0.28f, -0.3f, 0.4f, 0.062f, 0x57505F, 0x3A3542); c(0xFFFBF2).mat(0.15f, 0.05f)
            for (i in 0..46) { val t = (i + 0.5f) / 47f; val y = 1f - 2f * t; val rr = sqrt(1f - y * y); val a = i * 2.4f; ball(cos(a) * rr * 0.31f, 0.62f + y * 0.27f, -0.03f + sin(a) * rr * 0.44f, 0.12f, lat = 5, lon = 8) }
            c(0x6D6476).mat(0.45f); at(0f, 0.78f, 0.53f, rx = 25f) { ball(0f, 0f, 0f, 0.145f, 0.19f, 0.14f) }; for (s in intArrayOf(-1, 1)) at(s * 0.17f, 0.84f, 0.49f, rz = -s * 65f) { ball(0f, 0.06f, 0f, 0.05f, 0.1f, 0.03f, 6, 9) }
            c(0xFFFBF2).mat(0.15f); for (i in 0..6) { val a = i * 0.9f; ball(cos(a) * 0.09f, 0.97f, 0.47f + sin(a) * 0.07f, 0.075f, lat = 5, lon = 8) }; eyes(0.075f, 0.83f, 0.655f, 0.03f)
        },
        BallKind("pig", "a:pig", hop = true) { legs(0.2f, 0.26f, -0.28f, 0.3f, 0.08f, 0xFF9FB2, 0xC96A80); c(0xFFA9BB).mat(0.7f, 0.6f); ball(0f, 0.5f, -0.05f, 0.36f, 0.34f, 0.48f); ball(0f, 0.62f, 0.4f, 0.26f, 0.25f, 0.22f); c(0xFF8AA3); at(0f, 0.58f, 0.6f, rx = 90f) { log(0f, 0f, 0f, 0.115f, 0.07f) }; c(0xC25A75); for (s in intArrayOf(-1, 1)) { ball(s * 0.04f, 0.58f, 0.67f, 0.02f, 0.03f, 0.012f, 5, 7); c(0xFF8AA3); at(s * 0.17f, 0.82f, 0.38f, rz = -s * 28f, rx = 25f) { pot(0.09f, 0f, 0f, 0.17f, seg = 8) }; c(0xC25A75) }; c(0xFF8AA3); worm(floatArrayOf(0f, 0.55f, -0.5f, 0.07f, 0.62f, -0.57f, 0f, 0.67f, -0.6f, -0.05f, 0.6f, -0.64f), 0.025f, 0.018f, 6); eyes(0.11f, 0.7f, 0.585f, 0.032f) },
        BallKind("goat", "a:goat", hop = true) { legs(0.16f, 0.27f, -0.3f, 0.5f, 0.055f, 0xF4EADB, 0x4A4250); c(0xF7EFE2).mat(0.3f); ball(0f, 0.62f, -0.03f, 0.25f, 0.24f, 0.43f); rod(0f, 0.7f, 0.3f, 0f, 0.95f, 0.45f, 0.13f, 0.11f); ball(0f, 1.0f, 0.5f, 0.13f, 0.14f, 0.19f); c(0xD9C3A2); at(0f, 0.83f, 0.6f) { pot(0f, -0.13f, 0.05f, 0f, 0.04f, 0.05f, 0f, 0.06f, seg = 8) }; for (s in intArrayOf(-1, 1)) { c(0xA7886B).mat(0.6f); worm(floatArrayOf(s * 0.06f, 1.1f, 0.45f, s * 0.1f, 1.27f, 0.38f, s * 0.13f, 1.33f, 0.24f), 0.034f, 0.014f, 7); c(0xEBDDC8).mat(0.3f); at(s * 0.13f, 1.04f, 0.42f, rz = s * 75f) { ball(0f, -0.08f, 0f, 0.035f, 0.1f, 0.055f, 6, 8) } }; at(0f, 0.75f, -0.42f, rx = 40f) { ball(0f, 0f, 0f, 0.05f, 0.1f, 0.05f, 6, 8) }; eyes(0.085f, 1.05f, 0.62f, 0.026f) },
        BallKind("hydrant", "w:hydrant") { c(0xF03A3A).mat(0.95f, 1f); pot(0f, 0f, 0.28f, 0f, 0.28f, 0.1f, 0.2f, 0.12f, 0.2f, 0.66f, 0.26f, 0.68f, 0.26f, 0.75f, 0.2f, 0.82f, 0.1f, 0.94f, 0f, 0.96f, seg = 16); c(0xFFD35A).mat(1f, 1f); log(0f, 0.93f, 0f, 0.06f, 0.09f, seg = 8); for (s in intArrayOf(-1, 1)) at(s * 0.18f, 0.5f, 0f, rz = -s * 90f) { log(0f, 0f, 0f, 0.11f, 0.13f, seg = 12) }; at(0f, 0.45f, 0.17f, rx = 90f) { log(0f, 0f, 0f, 0.13f, 0.13f, seg = 12) } },
        BallKind("bicycle", "v:bike", tints = CANDY) { for (z in floatArrayOf(-0.62f, 0.62f)) at(0f, 0.4f, z, rz = 90f) { c(RUBBER).mat(0.4f); ring(0f, 0f, 0f, 0.37f, 0.04f, n = 24, m0 = 7); c(STEEL).mat(0.9f); for (k in 0..3) at(0f, 0f, 0f, ry = k * 45f) { rod(-0.36f, 0f, 0f, 0.36f, 0f, 0f, 0.009f, seg = 5) }; ball(0f, 0f, 0f, 0.05f, lat = 6, lon = 8) }; ct().mat(0.95f, 1f); val a = 0.04f; rod(0f, 0.4f, -0.62f, 0f, 0.42f, -0.05f, a); rod(0f, 0.42f, -0.05f, 0f, 0.9f, 0.42f, a); rod(0f, 0.86f, -0.2f, 0f, 0.86f, 0.42f, a); rod(0f, 0.42f, -0.05f, 0f, 0.96f, -0.24f, a); rod(0f, 0.4f, -0.62f, 0f, 0.86f, -0.2f, a * 0.8f); rod(0f, 0.4f, 0.62f, 0f, 1.02f, 0.4f, a); c(INK).mat(0.5f); ball(0f, 1.0f, -0.26f, 0.1f, 0.045f, 0.17f, 7, 10); rod(-0.28f, 1.06f, 0.33f, 0.28f, 1.06f, 0.33f, 0.03f); c(0xE8C08A).mat(0.4f); box(0f, 0.92f, 0.66f, 0.17f, 0.12f, 0.13f, 0.03f, 1.15f, 1.15f) },
        BallKind("mailbox", "w:mailbox") { c(0xFFC61F).mat(0.95f, 1f); box(0f, 0.72f, 0f, 0.36f, 0.42f, 0.28f, 0.07f); at(0f, 1.12f, 0f, rx = 90f) { pot(0f, -0.28f, 0.34f, -0.28f, 0.36f, -0.25f, 0.36f, 0.25f, 0.34f, 0.28f, 0f, 0.28f, seg = 20) }; c(0x4A5160).mat(0.5f); box(0f, 0.16f, 0f, 0.26f, 0.16f, 0.2f, 0.03f); c(INK).mat(0.3f); box(0f, 1.05f, 0.275f, 0.24f, 0.035f, 0.02f, 0.012f); c(0xFFFFFF).mat(0.6f); box(0f, 0.72f, 0.28f, 0.2f, 0.13f, 0.015f, 0.01f); c(0x3F7DE0); at(0f, 0.74f, 0.292f) { cut(floatArrayOf(-0.17f, 0.09f, 0f, -0.02f, 0.17f, 0.09f), 0.006f, 0.001f) } },
        BallKind("bench", "w:bench") { c(0x54606E).mat(0.8f, 0.6f); for (s in intArrayOf(-1, 1)) { rod(s * 0.8f, 0.05f, 0.26f, s * 0.8f, 0.5f, 0.24f, 0.045f); worm(floatArrayOf(s * 0.8f, 0.05f, -0.28f, s * 0.8f, 0.5f, -0.24f, s * 0.8f, 1.0f, -0.36f), 0.045f); rod(s * 0.8f, 0.48f, -0.24f, s * 0.8f, 0.48f, 0.26f, 0.045f) }; c(0xE39A4E).mat(0.6f, 0.5f); for (k in 0..3) box(0f, 0.55f, -0.18f + k * 0.145f, 1.0f, 0.035f, 0.06f, 0.025f); for (k in 0..2) box(0f, 0.7f + k * 0.14f, -0.29f - k * 0.025f, 1.0f, 0.055f, 0.03f, 0.022f) },
        BallKind("motorbike", "v:motorcycle", tints = CARS) { for (z in floatArrayOf(-0.68f, 0.7f)) { at(0f, 0f, z) { wheel(0f, 0.36f, 0f, 0.36f, 0.12f) } }; ct().mat(1f, 1f); ball(0f, 0.86f, 0.18f, 0.2f, 0.19f, 0.36f); ball(0f, 0.72f, -0.62f, 0.15f, 0.12f, 0.34f); ball(0f, 0.72f, 0.72f, 0.12f, 0.08f, 0.3f, 7, 10); c(0x4A4555).mat(0.4f); ball(0f, 0.86f, -0.3f, 0.17f, 0.08f, 0.38f); c(STEEL).mat(1f, 1f); box(0f, 0.48f, 0.02f, 0.17f, 0.17f, 0.26f, 0.05f); rod(0.18f, 0.32f, 0.1f, 0.2f, 0.36f, -0.85f, 0.05f, 0.065f); for (s in intArrayOf(-1, 1)) rod(s * 0.1f, 0.36f, 0.7f, s * 0.1f, 1.05f, 0.42f, 0.035f); c(INK); rod(-0.36f, 1.12f, 0.34f, 0.36f, 1.12f, 0.34f, 0.035f); c(0xFFF3C4).mat(1f, 1f).lit(0.8f); ball(0f, 0.97f, 0.58f, 0.12f, 0.12f, 0.08f, 7, 10) },
        BallKind("cow", "a:cow", hop = true) { legs(0.26f, 0.42f, -0.46f, 0.6f, 0.1f, 0xFFFFFF, 0x4A4250); c(0xFFFDF8).mat(0.45f, 0.3f); ball(0f, 0.85f, -0.05f, 0.42f, 0.38f, 0.7f); c(0x3E3846); ball(0.16f, 0.98f, 0.12f, 0.3f, 0.27f, 0.25f); ball(-0.2f, 0.92f, -0.42f, 0.25f, 0.26f, 0.24f); c(0xFFFDF8); ball(0f, 1.2f, 0.66f, 0.21f, 0.23f, 0.21f); c(0x3E3846); ball(0.11f, 1.28f, 0.69f, 0.13f, 0.14f, 0.14f, 7, 10); c(0xFFB3BF).mat(0.6f); ball(0f, 1.07f, 0.83f, 0.17f, 0.12f, 0.12f); ball(0f, 0.5f, -0.3f, 0.18f, 0.1f, 0.16f, 7, 10); for (s in intArrayOf(-1, 1)) { c(0xF3E3C4).mat(0.8f); worm(floatArrayOf(s * 0.12f, 1.4f, 0.62f, s * 0.22f, 1.48f, 0.62f, s * 0.24f, 1.6f, 0.64f), 0.04f, 0.018f, 7); c(0x3E3846).mat(0.4f); at(s * 0.24f, 1.3f, 0.6f, rz = -s * 80f) { ball(0f, 0.06f, 0f, 0.055f, 0.12f, 0.035f, 6, 8) }; c(0xC97A8A); ball(s * 0.06f, 1.09f, 0.935f, 0.025f, 0.02f, 0.015f, 5, 7) }; c(0xFFFDF8); worm(floatArrayOf(0f, 1.0f, -0.72f, 0.03f, 0.8f, -0.84f, 0f, 0.55f, -0.84f), 0.03f, 0.024f, 6); c(0x3E3846); ball(0f, 0.5f, -0.84f, 0.06f, 0.09f, 0.06f, 6, 8); eyes(0.115f, 1.27f, 0.83f, 0.035f); c(0xFFD35A).mat(1f, 1f); ball(0f, 0.86f, 0.62f, 0.08f, lat = 7, lon = 10) },
        BallKind("horse", "a:horse", tints = intArrayOf(0xB9713F, 0xE8C79B, 0x7A5A4A), hop = true) { legs(0.2f, 0.42f, -0.46f, 0.75f, 0.085f, 0xA9683B, 0x3A3542); ct().mat(0.55f, 0.4f); ball(0f, 1.0f, -0.05f, 0.33f, 0.32f, 0.66f); rod(0f, 1.12f, 0.45f, 0f, 1.6f, 0.72f, 0.21f, 0.16f, 12); at(0f, 1.68f, 0.86f, rx = 32f) { ball(0f, 0f, 0f, 0.145f, 0.15f, 0.29f) }; for (s in intArrayOf(-1, 1)) at(s * 0.08f, 1.82f, 0.7f) { pot(0.05f, 0f, 0f, 0.15f, seg = 7) }; c(0x4A342B).mat(0.3f); for (i in 0..6) ball(0f, 1.84f - i * 0.11f, 0.64f - i * 0.075f, 0.055f, 0.1f, 0.09f, 6, 8); worm(floatArrayOf(0f, 1.15f, -0.68f, 0f, 1.05f, -0.88f, 0f, 0.6f, -0.93f), 0.08f, 0.05f, 8); c(0xE2445C).mat(0.6f); ball(0f, 1.27f, -0.02f, 0.26f, 0.09f, 0.26f, 7, 12); eyes(0.12f, 1.75f, 0.88f, 0.032f) },
        BallKind("reindeer", "a:reindeer", hop = true) { legs(0.18f, 0.36f, -0.4f, 0.68f, 0.07f, 0x8E5E3E, 0x3A3542); c(0xA9724A).mat(0.4f); ball(0f, 0.86f, -0.03f, 0.29f, 0.28f, 0.56f); rod(0f, 0.95f, 0.4f, 0f, 1.35f, 0.6f, 0.16f, 0.13f, 10); ball(0f, 1.45f, 0.72f, 0.15f, 0.15f, 0.23f); c(0xFFF3E0); ball(0f, 1.05f, 0.5f, 0.17f, 0.2f, 0.14f, 7, 10); ball(0f, 0.95f, -0.58f, 0.08f, lat = 6, lon = 8); c(0xF03A3A).mat(1f, 1f).lit(0.3f); ball(0f, 1.44f, 0.95f, 0.062f, lat = 7, lon = 10); c(0xE4C79E).mat(0.5f); for (s in intArrayOf(-1, 1)) { worm(floatArrayOf(s * 0.07f, 1.57f, 0.64f, s * 0.2f, 1.78f, 0.58f, s * 0.22f, 2.05f, 0.62f), 0.033f, 0.018f, 7); rod(s * 0.18f, 1.74f, 0.59f, s * 0.36f, 1.88f, 0.66f, 0.025f, 0.014f, 6); rod(s * 0.2f, 1.88f, 0.59f, s * 0.08f, 2.02f, 0.64f, 0.022f, 0.012f, 6) }; eyes(0.105f, 1.51f, 0.86f, 0.03f); c(0xE2445C).mat(0.6f); at(0f, 1.12f, 0.47f, rx = 30f) { ring(0f, 0f, 0f, 0.17f, 0.04f, n = 16, m0 = 6) } },
        BallKind("snowman", "w:snowman") { c(0xFBFDFF).mat(0.35f, 0.3f); ball(0f, 0.42f, 0f, 0.5f, 0.45f, 0.5f, 10, 16); ball(0f, 1.05f, 0f, 0.36f, 0.34f, 0.36f); ball(0f, 1.52f, 0f, 0.26f); c(INK).mat(0.6f); ball(0.09f, 1.6f, 0.23f, 0.032f, lat = 5, lon = 7); ball(-0.09f, 1.6f, 0.23f, 0.032f, lat = 5, lon = 7); for (k in 0..1) ball(0f, 0.95f + k * 0.18f, 0.35f, 0.035f, lat = 5, lon = 7); c(0xFF8A1F).mat(0.7f); at(0f, 1.52f, 0.24f, rx = 90f) { pot(0.05f, 0f, 0f, 0.27f, seg = 9) }; c(0xE2445C).mat(0.5f); ring(0f, 1.31f, 0f, 0.24f, 0.07f, n = 18, m0 = 7); rod(0.12f, 1.28f, 0.24f, 0.16f, 1.0f, 0.34f, 0.055f); c(0x3A3F5C).mat(0.6f); log(0f, 1.7f, 0f, 0.29f, 0.05f); log(0f, 1.73f, 0f, 0.19f, 0.28f); c(0x8A5D42).mat(0.2f); for (s in intArrayOf(-1, 1)) { rod(s * 0.32f, 1.12f, 0f, s * 0.75f, 1.38f, 0.05f, 0.028f, 0.018f, 6) } },
        BallKind("sled", "w:sled", tints = CANDY) { ct().mat(0.95f, 1f); box(0f, 0.32f, 0f, 0.36f, 0.045f, 0.75f, 0.03f); c(0xD9A15C).mat(0.5f); for (s in intArrayOf(-1, 1)) { worm(floatArrayOf(s * 0.3f, 0.05f, -0.8f, s * 0.3f, 0.04f, 0.6f, s * 0.3f, 0.14f, 0.88f, s * 0.3f, 0.36f, 0.92f), 0.045f); for (z in floatArrayOf(-0.45f, 0.35f)) rod(s * 0.3f, 0.05f, z, s * 0.3f, 0.3f, z, 0.035f) }; c(CREAM); for (k in -1..1) box(k * 0.2f, 0.375f, 0f, 0.05f, 0.012f, 0.7f, 0.01f) },
        BallKind("bush", "w:bush", tints = intArrayOf(0x5CBF4E, 0x46AD5A, 0x7CCB45)) { ct().mat(0.3f, 0.2f); ball(0f, 0.42f, 0f, 0.55f, 0.48f, 0.52f, 9, 14); ct(0.93f); ball(0.45f, 0.32f, 0.1f, 0.38f, 0.34f, 0.38f); ball(-0.45f, 0.33f, -0.05f, 0.4f, 0.36f, 0.4f); ct(1.0f); ball(0.12f, 0.5f, 0.35f, 0.32f, 0.3f, 0.3f); c(0xFF8FC2).mat(0.6f); for (i in 0..8) { val a = i * 2.4f; ball(cos(a) * 0.5f, 0.45f + 0.28f * sin(i * 1.7f), sin(a) * 0.46f, 0.055f, lat = 5, lon = 7) } },
        BallKind("lamp", "w:lamppost", lie = true, glow = 0xFFD27A, glowR = 4.6f, glowY = 3.35f, need0 = 0.95f) { c(0x3E4E66).mat(0.85f, 0.7f); pot(0f, 0f, 0.24f, 0f, 0.24f, 0.1f, 0.14f, 0.2f, 0.09f, 0.5f, 0.065f, 0.6f, 0.06f, 2.9f, 0.12f, 2.95f, 0.18f, 3.05f, 0f, 3.05f, seg = 12); c(0xFFF0C0).mat(1f, 1f).lit(0.85f); pot(0.15f, 3.05f, 0.24f, 3.5f, seg = 10); c(0x3E4E66).mat(0.85f, 0.7f); pot(0.3f, 3.5f, 0.3f, 3.55f, 0.1f, 3.76f, 0.05f, 3.86f, 0f, 3.9f, seg = 10); for (k in 0..3) at(0f, 0f, 0f, ry = k * 90f) { rod(0.16f, 3.05f, 0f, 0.25f, 3.5f, 0f, 0.018f, seg = 5) } },
        BallKind("piano", "s:activity_piano") { c(0x3B2F4A).mat(1f, 1f); at(0f, 0.72f, 0f, rx = -90f) { cut(floatArrayOf(-0.75f, -0.6f, 0.75f, -0.6f, 0.75f, 0.1f, 0.55f, 0.35f, 0.3f, 0.5f, 0.1f, 0.85f, -0.3f, 1.0f, -0.7f, 0.9f), 0.13f, 0.03f) }; at(-0.72f, 0.86f, -0.1f, rz = 48f) { at(0f, 0f, 0f, rx = -90f) { cut(floatArrayOf(0f, -0.4f, 1.25f, -0.4f, 1.2f, 0.1f, 0.8f, 0.5f, 0.35f, 0.95f, 0.02f, 0.85f), 0.02f, 0.01f) } }; c(0xFFFFFF).mat(0.9f); box(0f, 0.74f, 0.66f, 0.68f, 0.035f, 0.13f, 0.01f); c(INK); for (k in 0..11) if (k % 7 != 2 && k % 7 != 6) box(-0.6f + k * 0.109f, 0.79f, 0.62f, 0.025f, 0.025f, 0.08f, 0.008f); c(0x3B2F4A).mat(1f, 1f); for (p in arrayOf(-0.6f to 0.45f, 0.6f to 0.45f, -0.35f to -0.7f)) rod(p.first, 0.03f, p.second, p.first, 0.62f, p.second, 0.05f, 0.07f) },
        BallKind("balloons", "w:balloons", need0 = 0.62f) { balloonBunch(intArrayOf(0xFF4D5E, 0xFFD52E, 0x2FB8FF, 0x41CF6B, 0xFF7AB8, 0xA66BFF, 0xFF9A1F)) },
        BallKind("firefighter", "s:job_firefighter") { person(0xE8402F, 0x2B3350) { c(0xFFC61F).mat(0.95f, 1f); ball(0f, 1.33f, 0f, 0.29f, 0.24f, 0.31f, 8, 14, 0.5f); pot(0.38f, 1.32f, 0.39f, 1.34f, 0.27f, 1.38f, seg = 16) } },
        BallKind("clown", "s:job_clown") { person(0xFFD52E, 0x3F7DE0) { for (s in intArrayOf(-1, 1)) { c(0xFF6A2F).mat(0.2f); ball(s * 0.25f, 1.32f, -0.03f, 0.15f, lat = 6, lon = 9) }; c(0xF03A3A).mat(1f, 1f); ball(0f, 1.24f, 0.29f, 0.065f, lat = 6, lon = 9); c(0x41CF6B).mat(0.7f); pot(0.17f, 1.45f, 0f, 1.85f, seg = 12); c(0xFFFFFF); ball(0f, 1.86f, 0f, 0.055f, lat = 6, lon = 8); for (k in 0..2) { c(0xF03A3A); ball(0f, 0.6f + k * 0.14f, 0.3f - k * 0.035f, 0.045f, lat = 5, lon = 8) } } }
    )
    // ------------------------------------------------------------------ très grand
    private val HUGE = listOf(
        BallKind("car", "v:car", tints = CARS) { toyCar() },
        BallKind("police", "v:police") { toyCar(body = { c(0xF7F9FC) }); c(0x2F5FC4).mat(0.9f, 1f); box(0f, 0.72f, 0f, 1.0f, 0.14f, 1.0f, 0.06f); c(0x2F8BFF).mat(1f, 1f).lit(0.6f); box(0.24f, 1.9f, -0.28f, 0.2f, 0.1f, 0.13f, 0.06f); c(0xFF4A3D).lit(0.6f); box(-0.24f, 1.9f, -0.28f, 0.2f, 0.1f, 0.13f, 0.06f) },
        BallKind("ambulance", "v:ambulance") { c(0xFCFDFF).mat(0.9f, 1f); box(0f, 1.4f, -0.45f, 1.02f, 0.98f, 1.7f, 0.2f); box(0f, 0.95f, 1.55f, 0.98f, 0.55f, 0.75f, 0.26f, 0.95f, 0.9f); c(GLASS).mat(1f, 1f); box(0f, 1.72f, 1.2f, 0.86f, 0.42f, 0.4f, 0.14f, 0.92f, 0.5f, -0.12f); c(0xF03A3A).mat(0.9f); box(0f, 1.05f, -0.45f, 1.035f, 0.12f, 1.68f, 0.03f); for (s in intArrayOf(-1, 1)) { box(s * 1.02f, 1.72f, -0.6f, 0.02f, 0.36f, 0.11f, 0.01f); box(s * 1.02f, 1.72f, -0.6f, 0.02f, 0.11f, 0.36f, 0.01f) }; c(0x2F8BFF).mat(1f, 1f).lit(0.7f); box(0f, 2.46f, 0.7f, 0.55f, 0.1f, 0.16f, 0.07f); lamp(0.66f, 0.95f, 2.28f, 0.16f, 0xFFF3C4); wheels(0.92f, 1.4f, -1.3f, 0.45f, 0.18f) },
        BallKind("bus", "v:bus", tints = intArrayOf(0xFFB81F, 0xF2493D, 0x35A7E8)) { ct().mat(0.9f, 1f); box(0f, 1.5f, 0f, 1.15f, 1.12f, 3.1f, 0.32f); c(GLASS).mat(1f, 1f); box(0f, 1.92f, 0f, 1.17f, 0.38f, 2.72f, 0.05f); box(0f, 1.78f, 0.3f, 0.98f, 0.55f, 2.84f, 0.06f); ct().mat(0.9f, 1f); for (k in -3..3) box(0f, 1.92f, k * 0.82f, 1.18f, 0.4f, 0.07f, 0.02f); c(0xFFFFFF).mat(0.8f); box(0f, 1.18f, 0f, 1.165f, 0.07f, 3.02f, 0.03f); box(0f, 2.62f, 0f, 0.8f, 0.07f, 2.4f, 0.05f); lamp(0.78f, 0.85f, 3.08f, 0.18f, 0xFFF3C4); lamp(0.82f, 0.85f, -3.08f, 0.14f, 0xFF4A3D, 0.35f); wheels(1.02f, 1.9f, -1.9f, 0.5f, 0.2f) },
        BallKind("firetruck", "v:fire_truck") { c(0xEF2F2B).mat(0.95f, 1f); box(0f, 1.3f, -0.6f, 1.1f, 0.85f, 2.3f, 0.18f); box(0f, 1.35f, 2.05f, 1.08f, 0.95f, 0.85f, 0.26f); c(GLASS).mat(1f, 1f); box(0f, 1.72f, 2.2f, 1.1f, 0.36f, 0.6f, 0.06f); box(0f, 1.72f, 2.45f, 0.92f, 0.38f, 0.48f, 0.06f); c(0xFFFFFF).mat(0.8f); box(0f, 0.82f, 0f, 1.12f, 0.1f, 2.86f, 0.04f); c(0xD9DEE6).mat(1f, 0.9f); for (s in intArrayOf(-1, 1)) { rod(s * 0.32f, 2.45f, -2.7f, s * 0.32f, 2.62f, 2.2f, 0.06f); box(s * 1.11f, 1.45f, -0.6f, 0.02f, 0.35f, 1.7f, 0.01f) }; for (k in 0..8) rod(-0.32f, 2.46f + k * 0.019f, -2.5f + k * 0.55f, 0.32f, 2.46f + k * 0.019f, -2.5f + k * 0.55f, 0.04f, seg = 6); c(0x2F8BFF).mat(1f, 1f).lit(0.7f); for (s in intArrayOf(-1, 1)) box(s * 0.55f, 2.4f, 2.1f, 0.2f, 0.12f, 0.16f, 0.07f); lamp(0.76f, 0.95f, 2.9f, 0.18f, 0xFFF3C4); wheels(0.98f, 1.95f, -1.7f, 0.52f, 0.2f) },
        BallKind("truck", "v:truck", tints = CARS) { ct().mat(0.95f, 1f); box(0f, 1.25f, 1.75f, 1.0f, 0.88f, 0.78f, 0.28f); c(GLASS).mat(1f, 1f); box(0f, 1.62f, 1.9f, 1.02f, 0.34f, 0.5f, 0.05f); box(0f, 1.62f, 2.12f, 0.85f, 0.36f, 0.45f, 0.05f); ct().mat(0.85f, 0.9f); box(0f, 1.72f, -0.75f, 1.12f, 1.18f, 1.68f, 0.22f); c(0xFFF8EA).mat(0.6f, 0.5f); for (z in floatArrayOf(-2.02f, 0.52f)) box(0f, 1.72f, z, 1.15f, 1.21f, 0.13f, 0.06f); for (s in intArrayOf(-1, 1)) at(s * 1.12f, 1.75f, -0.75f, ry = s * 90f) { val p = starPath(); cut(FloatArray(20) { p[it] * 0.62f }, 0.03f, 0.015f) }; c(0x4A5160).mat(0.5f); box(0f, 0.5f, 0f, 0.8f, 0.12f, 2.3f, 0.05f); lamp(0.7f, 0.82f, 2.5f, 0.16f, 0xFFF3C4); wheels(0.92f, 1.7f, -1.4f, 0.48f, 0.19f) },
        BallKind("tractor", "v:tractor") { c(0x3FB54A).mat(0.95f, 1f); box(0f, 1.1f, 0.85f, 0.48f, 0.42f, 0.95f, 0.18f); box(0f, 0.95f, -0.45f, 0.62f, 0.3f, 0.6f, 0.12f); c(GLASS).mat(1f, 1f); box(0f, 1.7f, -0.4f, 0.55f, 0.48f, 0.52f, 0.08f); c(0x3FB54A).mat(0.95f, 1f); box(0f, 2.24f, -0.4f, 0.68f, 0.09f, 0.68f, 0.08f); for (sx in intArrayOf(-1, 1)) for (z in floatArrayOf(-0.9f, 0.1f)) rod(sx * 0.55f, 1.2f, z, sx * 0.55f, 2.2f, z, 0.045f); c(0x4A5160).mat(0.7f); rod(0.25f, 1.4f, 1.2f, 0.25f, 2.1f, 1.2f, 0.06f); c(INK); box(0f, 1.1f, 1.79f, 0.3f, 0.26f, 0.03f, 0.02f); lamp(0.34f, 1.4f, 1.78f, 0.1f, 0xFFF3C4); for (s in intArrayOf(-1, 1)) at(0f, 0f, 0f, ry = if (s < 0) 180f else 0f) { wheel(0.85f, 0.85f, -0.6f * s, 0.85f, 0.24f, 0xFFD13B); wheel(0.62f, 0.45f, 1.25f * s, 0.45f, 0.17f, 0xFFD13B) } },
        BallKind("tree", "w:tree") { c(0x9A6238).mat(0.25f); pot(0f, 0f, 0.42f, 0f, 0.28f, 0.35f, 0.24f, 1.5f, 0.3f, 1.9f, 0f, 1.9f, seg = 12); crown(0x5CC24A, 0.82f, 0f, 2.9f, 0f, 1.35f, 0.85f, 2.35f, 0.3f, 0.85f, -0.85f, 2.4f, 0.25f, 0.9f, 0.1f, 2.35f, -0.85f, 0.9f, 0.15f, 2.5f, 0.9f, 0.85f, 0.35f, 3.7f, -0.1f, 0.9f); c(0xF0443C).mat(1f, 1f); for (i in 0..8) { val a = i * 2.4f; val y = 2.4f + 0.18f * i; val k = 1.5f - 0.09f * i; ball(cos(a) * k * 0.92f, y, sin(a) * k * 0.92f, 0.15f, lat = 6, lon = 9) } },
        BallKind("roundtree", "w:tree", tints = intArrayOf(0x6CCB52, 0x3FB36B, 0xA6D13F, 0xFFA7C8)) { c(0x9A6238).mat(0.25f); pot(0f, 0f, 0.32f, 0f, 0.2f, 0.3f, 0.17f, 1.7f, 0f, 1.7f, seg = 10); ct().mat(0.32f, 0.25f); ball(0f, 2.75f, 0f, 1.25f, 1.38f, 1.25f, 12, 18); ct(0.94f); ball(0.55f, 2.2f, 0.4f, 0.75f); ball(-0.6f, 2.35f, -0.3f, 0.75f) },
        BallKind("fir", "w:firtree") { fir(true) },
        BallKind("stand", "w:stand", tints = CANDY) { c(0xE0A565).mat(0.45f); box(0f, 0.5f, 0f, 1.3f, 0.48f, 0.6f, 0.05f); for (sx in intArrayOf(-1, 1)) for (z in floatArrayOf(-0.65f, 0.75f)) { c(0xFFFFFF).mat(0.7f); rod(sx * 1.25f, 0f, z, sx * 1.25f, if (z < 0) 2.5f else 2.2f, z, 0.05f) }; for (i in 0..7) at(-1.225f + i * 0.35f, 2.42f, 0.05f, rx = 13f) { if (i % 2 == 0) ct() else c(0xFFFFFF); mat(0.5f); box(0f, 0f, 0f, 0.175f, 0.05f, 0.92f, 0.03f); ball(0f, -0.06f, 0.9f, 0.17f, 0.17f, 0.05f, 6, 10) }; for (i in 0..14) { c(intArrayOf(0xFF9A1F, 0xF03A3A, 0x86CE3E, 0xFFD52E, 0xA66BFF)[i / 3]).mat(0.95f, 1f); ball(-1.05f + (i / 3) * 0.52f + (i % 3 - 1) * 0.15f, 1.06f + 0.05f * (i % 2), 0.1f + 0.14f * (i % 2), 0.13f, lat = 6, lon = 9) } },
        BallKind("boat", "v:boat", tints = CANDY) { ct().mat(0.95f, 1f); at(0f, 0f, 0f) { val n = 9; for (i in 0 until n) { val z = -1.7f + i * 0.44f; val w = 0.78f * sqrt((1f - ((z + 0.5f) / 2.4f).let { it * it }).coerceAtLeast(0.02f)); box(0f, 0.42f, z, w, 0.4f, 0.26f, 0.12f, 1.12f, 1f) } }; c(0xFFFFFF).mat(0.8f); box(0f, 0.86f, -0.35f, 0.72f, 0.05f, 1.35f, 0.04f); c(WOODY).mat(0.4f); rod(0f, 0.8f, 0.2f, 0f, 3.6f, 0.2f, 0.06f, 0.045f); c(0xFFFFFF).mat(0.4f); at(0f, 2.1f, -0.55f, ry = 90f) { cut(floatArrayOf(-0.66f, -1.05f, 0.95f, -1.05f, -0.66f, 1.35f), 0.05f, 0.03f) }; ct(); at(0f, 2.0f, 0.85f, ry = 90f) { cut(floatArrayOf(-0.75f, -0.85f, 0.5f, -0.85f, 0.5f, 1.1f), 0.04f, 0.02f) }; c(0xF03A3A).mat(0.6f); at(0f, 3.62f, 0f, ry = 90f) { cut(floatArrayOf(-0.2f, -0.12f, 0.24f, 0.02f, -0.2f, 0.16f), 0.02f, 0.01f) } },
        BallKind("helicopter", "v:helicopter", tints = CARS) { ct().mat(0.95f, 1f); ball(0f, 1.25f, 0.2f, 0.85f, 0.82f, 1.2f, 11, 18); rod(0f, 1.4f, -0.7f, 0f, 1.75f, -2.6f, 0.3f, 0.13f, 12); at(0f, 2.05f, -2.65f, rx = -18f) { box(0f, 0f, 0f, 0.05f, 0.42f, 0.24f, 0.04f) }; c(GLASS).mat(1f, 1f); ball(0f, 1.4f, 0.55f, 0.76f, 0.66f, 0.98f, 10, 16); c(0x4A5160).mat(0.7f); rod(0f, 2.0f, 0.1f, 0f, 2.42f, 0.1f, 0.09f); c(0xF4F1EA).mat(0.8f); for (k in 0..3) at(0f, 2.42f, 0.1f, ry = 22f + k * 90f) { box(1.15f, 0f, 0f, 1.1f, 0.03f, 0.13f, 0.025f) }; ball(0f, 2.44f, 0.1f, 0.18f, 0.1f, 0.18f, 7, 10); c(0x4A5160); for (s in intArrayOf(-1, 1)) { worm(floatArrayOf(s * 0.7f, 0.09f, -0.9f, s * 0.7f, 0.08f, 1.1f, s * 0.7f, 0.22f, 1.35f), 0.07f); rod(s * 0.7f, 0.1f, -0.3f, s * 0.42f, 0.7f, -0.2f, 0.05f); rod(s * 0.7f, 0.1f, 0.7f, s * 0.42f, 0.7f, 0.6f, 0.05f) } },
        BallKind("rocket", "v:rocket") { c(0xFBFCFF).mat(0.95f, 1f); pot(0f, 0.7f, 0.5f, 0.7f, 0.72f, 1.6f, 0.75f, 2.4f, 0.62f, 3.3f, 0.42f, 3.9f, seg = 20); c(0xF03A3A).mat(0.95f, 1f); pot(0.42f, 3.9f, 0.22f, 4.4f, 0f, 4.75f, seg = 18); pot(0.735f, 1.7f, 0.77f, 1.7f, 0.785f, 1.95f, 0.75f, 1.95f, seg = 20); for (k in 0..2) at(0f, 0f, 0f, ry = k * 120f) { at(0.85f, 0.95f, 0f) { cut(floatArrayOf(-0.32f, 0.85f, -0.3f, -0.3f, 0.12f, -0.95f, 0.42f, -0.95f, 0.36f, -0.1f), 0.08f, 0.04f) } }; c(0x4A5160).mat(0.7f); pot(0.5f, 0.32f, 0.38f, 0.72f, seg = 14); at(0f, 2.65f, 0.66f, rx = -6f) { c(0xFFD35A).mat(1f, 1f); cut(discPath(18, 0.32f), 0.08f, 0.03f); at(0f, 0f, 0.05f) { c(0x5FC8FF).mat(1f, 1f); cut(discPath(16, 0.23f), 0.07f, 0.02f) } } },
        BallKind("train", "v:train") { c(0x2E8C57).mat(0.95f, 1f); at(0f, 1.3f, 0.5f, rx = 90f) { pot(0f, -1.0f, 0.66f, -1.0f, 0.68f, -0.95f, 0.68f, 1.25f, 0.62f, 1.32f, 0f, 1.34f, seg = 20) }; c(0xF03A3A).mat(0.95f, 1f); box(0f, 0.62f, 0f, 0.85f, 0.16f, 2.1f, 0.06f); box(0f, 1.62f, -1.3f, 0.88f, 1.0f, 0.75f, 0.12f); c(0x3A3F5C).mat(0.8f); box(0f, 2.72f, -1.3f, 1.02f, 0.1f, 0.92f, 0.08f); pot(0.18f, 1.9f, 0.18f, 2.5f, 0.34f, 2.75f, 0.34f, 2.85f, 0.24f, 2.86f, 0f, 2.7f, seg = 14, z = 1.25f); c(0xFFD35A).mat(1f, 1f); ball(0f, 1.98f, 0.35f, 0.24f, 0.26f, 0.24f); for (z in floatArrayOf(-0.2f, 0.9f)) at(0f, 1.3f, z, rx = 90f) { ring(0f, 0f, 0f, 0.685f, 0.03f, 0.05f, 22, 5) }; c(0x9FE0FF).mat(1f, 1f); box(0f, 2.0f, -1.3f, 0.9f, 0.3f, 0.42f, 0.05f); lamp(0.0f, 1.35f, 1.86f, 0.17f, 0xFFF3C4); for (z in floatArrayOf(-1.35f, -0.35f, 0.55f, 1.4f)) for (s in intArrayOf(0, 1)) at(0f, 0f, 0f, ry = s * 180f) { wheel(0.76f, 0.42f, if (s == 0) z else -z, 0.42f, 0.11f, 0xFFD35A) } },
        BallKind("tent", "w:tent", tints = CANDY, need0 = 2.3f) { for (i in 0..11) at(0f, 0f, 0f, ry = i * 30f) { if (i % 2 == 0) ct() else c(0xFFF8EA); mat(0.45f); val t = 0.268f; val p = arrayOf(floatArrayOf(1.75f, 0f), floatArrayOf(1.8f, 1.5f), floatArrayOf(0.12f, 3.0f)); for (k in 0..1) { val a = p[k]; val b = p[k + 1]; val dy = b[1] - a[1]; val dr = b[0] - a[0]; val e = vtx(-a[0] * t, a[1], a[0], 0f, -dr, dy); val f = vtx(a[0] * t, a[1], a[0], 0f, -dr, dy); val g0 = vtx(b[0] * t, b[1], b[0], 0f, -dr, dy); val h0 = vtx(-b[0] * t, b[1], b[0], 0f, -dr, dy); tri(e, f, g0); tri(e, g0, h0) }; ball(0f, 1.48f, 1.8f, 0.46f, 0.2f, 0.06f, 6, 10) }; c(0x4A3A5C).mat(0.3f); at(0f, 0.62f, 1.74f) { cut(discPath(14, 0.42f, 0.62f), 0.05f, 0.02f) }; c(0xFFD35A).mat(1f, 1f); ball(0f, 3.1f, 0f, 0.16f); rod(0f, 3.1f, 0f, 0f, 3.7f, 0f, 0.03f); c(0xF03A3A); at(0.25f, 3.6f, 0f) { cut(floatArrayOf(-0.24f, -0.14f, 0.26f, 0f, -0.24f, 0.14f), 0.02f, 0.01f) } },
        BallKind("fountain", "w:fountain", need0 = 2.5f) { c(0xD8CFC4).mat(0.45f); pot(0f, 0f, 2.1f, 0f, 2.1f, 0.12f, 1.95f, 0.16f, 1.95f, 0.6f, 2.1f, 0.66f, 2.1f, 0.78f, 1.75f, 0.78f, 1.72f, 0.55f, seg = 28); pot(0.3f, 0.5f, 0.24f, 1.5f, 0.9f, 1.72f, 0.95f, 1.85f, 0.8f, 1.85f, 0.78f, 1.76f, seg = 20); pot(0.15f, 1.7f, 0.12f, 2.4f, 0.4f, 2.52f, 0.42f, 2.6f, 0f, 2.56f, seg = 16); c(0x4FC6F0).mat(1f, 1f).lit(0.1f); pot(1.74f, 0.62f, 0f, 0.62f, seg = 24); pot(0.79f, 1.8f, 0f, 1.8f, seg = 18); for (i in 0..9) at(0f, 0f, 0f, ry = i * 36f) { c(0xBFEFFF).mat(1f, 1f).lit(0.15f); worm(floatArrayOf(0.32f, 2.6f, 0f, 0.62f, 2.72f, 0f, 0.86f, 2.3f, 0f, 0.95f, 1.8f, 0f), 0.05f, 0.035f, 6); if (i % 2 == 0) worm(floatArrayOf(0.9f, 1.85f, 0f, 1.2f, 1.95f, 0f, 1.42f, 1.4f, 0f, 1.5f, 0.62f, 0f), 0.05f, 0.04f, 6) } },
        BallKind("carousel", "w:carousel", need0 = 3.4f, glow = 0xFFC07A, glowR = 7f, glowY = 2.6f) { c(0xF2475F).mat(0.8f, 0.7f); log(0f, 0f, 0f, 2.9f, 0.42f, seg = 28); c(0xFFF3DC); log(0f, 0.4f, 0f, 2.7f, 0.08f, seg = 28); c(0xFFD35A).mat(1f, 1f); log(0f, 0.4f, 0f, 0.6f, 3.1f, seg = 14); for (i in 0..11) at(0f, 0f, 0f, ry = i * 30f) { c(if (i % 2 == 0) 0xF2475F else 0xFFF8EA).mat(0.6f); val t = 0.268f; val e = vtx(-3f * t, 3.45f, 3f, 0f, 3f, 1.7f); val f = vtx(3f * t, 3.45f, 3f, 0f, 3f, 1.7f); val g0 = vtx(0f, 5.1f, 0f, 0f, 3f, 1.7f); tri(e, f, g0); ball(0f, 3.4f, 3f, 0.78f, 0.3f, 0.08f, 6, 10); c(0xFFF0C0).mat(1f, 1f).lit(0.9f); ball(0f, 3.3f, 3.08f, 0.1f, lat = 5, lon = 8) }; c(0xF2475F); box(0f, 3.4f, 0f, 1.9f, 0.06f, 1.9f, 0.05f); c(0xFFD35A).mat(1f, 1f); ball(0f, 5.2f, 0f, 0.25f); for (i in 0..5) at(0f, 0f, 0f, ry = i * 60f) { at(1.95f, 1.15f + 0.3f * (i % 2), 0f) { c(0xFFD35A).mat(1f, 1f); rod(0f, -0.7f, 0f, 0f, 2.1f, 0f, 0.045f); c(CANDY[i]).mat(0.9f, 0.9f); ball(0f, 0.15f, 0f, 0.22f, 0.22f, 0.45f); rod(0f, 0.25f, 0.3f, 0f, 0.65f, 0.48f, 0.13f, 0.1f); ball(0f, 0.72f, 0.6f, 0.1f, 0.11f, 0.2f, 7, 10); for (sx in intArrayOf(-1, 1)) for (z in floatArrayOf(-0.28f, 0.26f)) rod(sx * 0.12f, 0.05f, z, sx * 0.12f, -0.32f, z * 1.5f, 0.055f, seg = 6) } } }
    )
    // ------------------------------------------------------------------ immense
    private val GIANT = listOf(
        BallKind("house", "w:house", tints = WALLS, boxy = true) { house(2.6f, 1.75f, 2.5f, 0xE8604A, 0x3E8FC4, 0.12f) },
        BallKind("bighouse", "w:house", tints = WALLS, boxy = true) { house(2.9f, 2.5f, 2.7f, 0x4C86C6, 0xE2574C, 0.12f) },
        BallKind("shop", "w:shop", tints = WALLS, boxy = true) { house(3.0f, 2.35f, 2.4f, 0xEB6F8C, 0x46A56A, 0.15f, shop = true) },
        BallKind("chalet", "w:house", tints = intArrayOf(0xC98549, 0xD99A5B, 0xB5703C, 0xE2B07A), boxy = true, glow = 0xFFB45A, glowR = 5.5f, glowY = 1.5f) { house(2.7f, 1.7f, 2.5f, 0x9C4A3C, 0x3E8F6A, 0.85f, snow = true) },
        BallKind("windmill", "w:windmill", need0 = 5.2f) { c(0xFFF3DF).mat(0.35f); pot(0f, 0f, 2.2f, 0f, 2.1f, 0.4f, 1.4f, 6.2f, 0f, 6.2f, seg = 18); c(0xE8604A).mat(0.55f); pot(1.7f, 6.1f, 1.72f, 6.3f, 1.2f, 7.3f, 0f, 8.1f, seg = 18); at(0f, 0f, 2.05f, rx = -7f) { door(0f, 0f, 0.6f, 1.05f, 0x3E8FC4) }; at(0f, 3.6f, 1.72f, rx = -7f) { window(0f, 0f, 0f, 0.42f, 0.5f) }; at(0f, 6.3f, 1.95f) { c(WOODY).mat(0.4f); at(0f, 0f, -0.6f, rx = 90f) { log(0f, 0f, 0f, 0.28f, 0.9f) }; for (k in 0..3) at(0f, 0f, 0.15f, rz = 20f + k * 90f) { c(WOODY); rod(0f, 0f, 0f, 0f, 3.9f, 0f, 0.09f); c(0xFFFFFF).mat(0.4f); box(0.42f, 2.35f, 0f, 0.38f, 1.5f, 0.04f, 0.03f); c(0xF2A65A); for (j in 0..3) box(0.42f, 1.15f + j * 0.8f, 0.05f, 0.4f, 0.04f, 0.02f, 0.01f) } } },
        BallKind("church", "w:church", boxy = true, need0 = 5.2f, glow = 0xFFB45A, glowR = 6f, glowY = 2f) { house(2.6f, 2.1f, 3.6f, 0x5B6FA8, 0x8A4A3C, 0.85f, snow = true); at(0f, 0f, 3.6f) { c(0xF3E8D8).mat(0.35f); box(0f, 4.0f, 0f, 1.25f, 4.0f, 1.25f, 0.12f); door(0f, 1.25f, 0.6f, 1.15f, 0x8A4A3C); window(0f, 4.3f, 1.25f, 0.4f, 0.75f, warm = 0.85f, sill = false); at(0f, 6.6f, 1.25f) { c(0xFFD35A).mat(1f, 1f); cut(discPath(18, 0.62f), 0.08f, 0.03f); at(0f, 0f, 0.06f) { c(0xFFFFFF).mat(0.7f); cut(discPath(18, 0.5f), 0.06f, 0.02f); c(INK); box(0f, 0.17f, 0.07f, 0.035f, 0.19f, 0.02f, 0.01f); box(0.12f, 0f, 0.07f, 0.14f, 0.035f, 0.02f, 0.01f) } }; c(0x5B6FA8).mat(0.5f); at(0f, 7.95f, 0f, ry = 45f) { pot(2.0f, 0f, 1.95f, 0.15f, 0f, 3.6f, seg = 4, crease = 0.9f) }; c(0xF7FBFF).mat(0.45f); at(0f, 9.2f, 0f, ry = 45f) { pot(1.45f, 0f, 0f, 2.55f, seg = 4, crease = 0.9f) }; c(0xFFD35A).mat(1f, 1f); ball(0f, 11.7f, 0f, 0.2f) } },
        BallKind("bigtop", "w:circus", need0 = 5.6f, glow = 0xFFB07A, glowR = 9f, glowY = 2.5f) { for (i in 0..15) at(0f, 0f, 0f, ry = i * 22.5f) { val t = 0.199f; val p = arrayOf(floatArrayOf(5.2f, 0f), floatArrayOf(5.35f, 2.9f), floatArrayOf(3.1f, 4.6f), floatArrayOf(1.3f, 6.2f), floatArrayOf(0.25f, 7.9f)); for (k in 0..3) { c(if (i % 2 == 0) 0xF0413F else 0xFFF6E6).mat(0.45f).lit(0.10f); val a = p[k]; val b = p[k + 1]; val dy = b[1] - a[1]; val dr = b[0] - a[0]; val e = vtx(-a[0] * t, a[1], a[0], 0f, -dr, dy); val f = vtx(a[0] * t, a[1], a[0], 0f, -dr, dy); val g0 = vtx(b[0] * t, b[1], b[0], 0f, -dr, dy); val h0 = vtx(-b[0] * t, b[1], b[0], 0f, -dr, dy); tri(e, f, g0); tri(e, g0, h0) }; c(if (i % 2 == 0) 0xFFD35A else 0x3F9BE8).mat(0.6f); ball(0f, 2.85f, 5.35f, 1.0f, 0.42f, 0.1f, 6, 10); c(0xFFF0C0).mat(1f, 1f).lit(0.95f); ball(0.0f, 2.4f, 5.45f, 0.14f, lat = 5, lon = 8) }; c(0x4A2A44).mat(0.3f); at(0f, 1.35f, 5.18f) { cut(discPath(16, 1.0f, 1.35f), 0.12f, 0.04f) }; c(0xFFD35A).mat(1f, 1f); ball(0f, 8.05f, 0f, 0.34f); rod(0f, 8f, 0f, 0f, 9.4f, 0f, 0.07f); c(0x3F9BE8).mat(0.6f); at(0.6f, 9.1f, 0f) { cut(floatArrayOf(-0.58f, -0.35f, 0.65f, 0f, -0.58f, 0.35f), 0.05f, 0.02f) } },
        BallKind("tower", "w:tower", boxy = true, need0 = 7.6f) {
            c(0xE9D7BC).mat(0.35f); box(0f, 0.5f, 0f, 3.1f, 0.5f, 3.1f, 0.15f); c(0xF7E5C6); box(0f, 5.6f, 0f, 2.5f, 4.9f, 2.5f, 0.2f); c(0xE58F62).mat(0.35f); for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) for (k in 0..8) box(sx * 2.42f, 1.4f + k * 1.05f, sz * 2.42f, if (k % 2 == 0) 0.42f else 0.3f, 0.42f, if (k % 2 == 0) 0.3f else 0.42f, 0.08f)
            c(0xE9D7BC); box(0f, 10.6f, 0f, 2.95f, 0.28f, 2.95f, 0.12f); c(0x62B34F).mat(0.4f); box(0f, 12.4f, 0f, 2.35f, 1.65f, 2.35f, 0.2f); c(0xE9D7BC); box(0f, 14.2f, 0f, 2.8f, 0.25f, 2.8f, 0.12f)
            for (k in 0..3) at(0f, 0f, 0f, ry = k * 90f) { at(0f, 12.4f, 2.38f) { c(0xFFD35A).mat(1f, 1f); cut(discPath(24, 1.32f), 0.13f, 0.05f); at(0f, 0f, 0.1f) { c(0xFFFDF4).mat(0.8f, 0.7f).lit(0.12f); cut(discPath(24, 1.1f), 0.09f, 0.02f); c(INK).mat(0.7f); box(0f, 0.4f, 0.11f, 0.08f, 0.46f, 0.03f, 0.02f); box(0.28f, 0f, 0.11f, 0.32f, 0.08f, 0.03f, 0.02f); for (h in 0..11) { val a = h * PI_F / 6f; ball(sin(a) * 0.93f, cos(a) * 0.93f, 0.1f, 0.06f, lat = 4, lon = 7) } } }
                window(0f, 7.6f, 2.5f, 0.6f, 0.95f); window(0f, 4.6f, 2.5f, 0.6f, 0.95f); if (k == 0) door(0f, 2.5f, 0.85f, 1.35f, 0x3E8FC4) else window(0f, 2.0f, 2.5f, 0.6f, 0.7f) }
            c(0x3AA0B8).mat(0.6f, 0.5f); at(0f, 14.4f, 0f, ry = 45f) { pot(4.1f, 0f, 3.95f, 0.25f, 2.0f, 3.2f, 0.12f, 6.6f, 0f, 6.7f, seg = 4, crease = 0.93f) }; c(0xFFD35A).mat(1f, 1f); ball(0f, 21.1f, 0f, 0.36f); rod(0f, 21f, 0f, 0f, 22.4f, 0f, 0.07f); c(0xF0413F).mat(0.6f); at(0.62f, 22.1f, 0f) { cut(floatArrayOf(-0.6f, -0.34f, 0.65f, 0f, -0.6f, 0.34f), 0.05f, 0.02f) }
        },
        BallKind("bigfir", "w:firtree", need0 = 7.4f, glow = 0xFFD07A, glowR = 9f, glowY = 3f) {
            c(0x8A5734).mat(0.25f); log(0f, 0f, 0f, 0.9f, 2.4f, 0.8f); for (i in 0..5) { val y = 1.9f + i * 2.15f; val rad = 5.0f - i * 0.75f; c(0x27915F, 0.84f + 0.05f * i).mat(0.35f, 0.2f); pot(0f, y + 0.3f, rad * 0.9f, y, rad, y + 0.3f, rad * 0.55f, y + 1.9f, 0.3f, y + 3.4f, 0f, y + 3.5f, seg = 22); c(0xF9FCFF).mat(0.45f, 0.4f); pot(rad * 0.88f, y + 0.72f, rad * 0.57f, y + 2.0f, rad * 0.4f, y + 2.6f, seg = 22)
                val n = 12 - i; for (k in 0 until n) { val a = k * TWO_PI / n + i * 0.4f; c(CANDY[(k + i) % 6]).mat(1f, 1f).lit(if (k % 2 == 0) 0.45f else 0f); ball(cos(a) * rad, y + 0.02f, sin(a) * rad, 0.3f, lat = 7, lon = 10); val e = a + 0.26f; c(0xFFF0C0).mat(1f, 1f).lit(1f); ball(cos(e) * rad * 0.82f, y + 0.95f, sin(e) * rad * 0.82f, 0.12f, lat = 5, lon = 7) } }
            c(0xFFD21F).mat(1f, 1f).lit(0.6f); at(0f, 17.0f, 0f) { val p = starPath(); cut(FloatArray(20) { p[it] * 1.35f }, 0.36f, 0.16f) }
        },
        BallKind("wheel", "w:bigwheel", need0 = 7.6f, glow = 0xFF9AD0, glowR = 9f, glowY = 3f) {
            c(0x5B6FE0).mat(0.9f, 0.8f); box(0f, 0.25f, 0f, 3.4f, 0.25f, 1.9f, 0.12f); for (s in intArrayOf(-1, 1)) for (x in intArrayOf(-1, 1)) rod(x * 2.9f, 0.3f, s * 1.45f, 0f, 9.2f, s * 1.0f, 0.24f, 0.2f)
            at(0f, 9.2f, 0f) { c(0xFFD35A).mat(1f, 1f); at(0f, 0f, 0f, rx = 90f) { log(0f, -1.25f, 0f, 0.6f, 2.5f) }; for (s in intArrayOf(-1, 1)) { c(0xFF6FA8).mat(0.9f, 0.9f); at(0f, 0f, s * 0.75f, rx = 90f) { ring(0f, 0f, 0f, 7.2f, 0.16f, n = 40, m0 = 6); ring(0f, 0f, 0f, 4.2f, 0.1f, n = 30, m0 = 5) }; c(0xF4F1EA).mat(0.8f); for (k in 0..11) at(0f, 0f, s * 0.75f, rz = k * 30f) { rod(0f, 0.5f, 0f, 0f, 7.1f, 0f, 0.08f, seg = 5) } }
                for (k in 0..23) { val a = k * TWO_PI / 24; c(if (k % 2 == 0) 0xFFF0C0 else 0x9BE8FF).mat(1f, 1f).lit(1f); for (s in intArrayOf(-1, 1)) ball(cos(a) * 7.2f, sin(a) * 7.2f, s * 0.95f, 0.17f, lat = 5, lon = 7) }
                for (k in 0..11) { val a = k * TWO_PI / 12 + 0.13f; at(cos(a) * 7.2f, sin(a) * 7.2f, 0f) { c(CANDY[k % 6]).mat(0.95f, 1f); pot(0f, -1.75f, 0.5f, -1.72f, 0.72f, -1.35f, 0.76f, -0.95f, seg = 14); c(CANDY[(k + 2) % 6]); pot(0.8f, -0.35f, 0.7f, -0.15f, 0f, 0.12f, seg = 14); c(0xFFFFFF).mat(0.7f); for (j in 0..3) { val e = j * 1.571f; rod(cos(e) * 0.68f, -1.0f, sin(e) * 0.68f, cos(e) * 0.68f, -0.3f, sin(e) * 0.68f, 0.05f, seg = 5) } } } }
        }
    )
    // ------------------------------------------------------------------ décor
    private val DECO = listOf(
        BallKind("grass", "", deco = true, tints = intArrayOf(0x7ACB4E, 0x5DB748, 0x93D65A)) { ct().mat(0.3f, 0.1f); for (i in 0..6) { val a = i * 2.4f; val k = 0.02f * i; at(cos(a) * k * 0.7f, 0f, sin(a) * k * 0.7f, ry = i * 77f, rx = 16f + 3f * i) { pot(0.014f, 0f, 0.012f, 0.09f, 0f, 0.17f + 0.01f * (i % 3), seg = 4) } } },
        BallKind("cloud", "", deco = true) { c(0xFFFFFF).mat(0.05f, 0f); ball(0f, 0.6f, 0f, 1.1f, 0.85f, 0.9f, 10, 16); ball(1.0f, 0.4f, 0.1f, 0.8f, 0.6f, 0.7f, 9, 14); ball(-1.0f, 0.45f, 0f, 0.85f, 0.65f, 0.7f, 9, 14); ball(1.75f, 0.25f, 0f, 0.45f, 0.35f, 0.45f, 8, 12); ball(-1.8f, 0.25f, 0.1f, 0.5f, 0.38f, 0.45f, 8, 12); ball(0.4f, 1.1f, -0.1f, 0.7f, 0.6f, 0.6f, 9, 14) },
        BallKind("hilltree", "", deco = true, tints = intArrayOf(0x6CCB52, 0x3FB36B, 0x8FD05A)) { c(0x9A6238).mat(0.25f); log(0f, 0f, 0f, 0.4f, 2f, 0.3f, seg = 8); ct().mat(0.3f, 0.2f); ball(0f, 3.4f, 0f, 1.7f, 2.0f, 1.7f, 9, 14) },
        BallKind("hillfir", "", deco = true) { fir(true) },
        BallKind("carrot", "", deco = true) { c(0xFF8A1F).mat(0.8f, 0.7f); at(0f, 0f, 0f, rx = 90f) { pot(0.16f, 0f, 0.15f, 0.1f, 0.03f, 0.95f, 0f, 1f, seg = 14) } },
        BallKind("coal", "", deco = true) { c(INK).mat(0.9f, 0.9f); ball(0f, 0f, 0f, 1f) },
        BallKind("tophat", "", deco = true) { c(0x343A5E).mat(0.7f, 0.6f); log(0f, 0f, 0f, 1.45f, 0.16f, seg = 22); log(0f, 0.1f, 0f, 0.95f, 1.45f, 1.02f, seg = 22); c(0xE2445C).mat(0.7f); pot(0.97f, 0.16f, 0.985f, 0.52f, seg = 22) },
        BallKind("scarf", "", deco = true) { c(0xE2445C).mat(0.4f, 0.2f); ring(0f, 0f, 0f, 1f, 0.2f, 0.17f, 28, 9); for (k in 0..4) { c(if (k % 2 == 0) 0xE2445C else 0xFFFFFF).mat(0.4f, 0.2f); box(0.42f + k * 0.03f, -0.22f - k * 0.2f, 1.02f + 0.02f * k, 0.19f, 0.11f, 0.08f, 0.05f) } },
        BallKind("moonlet", "", deco = true) { c(0xF6EBC8).mat(0.3f, 0.2f); ball(0f, 0f, 0f, 1f, lat = 14, lon = 20); c(0xD9C99C); for (i in 0..8) { val y = -0.8f + i * 0.2f; val a = i * 2.4f; val rr = sqrt(1f - y * y); ball(cos(a) * rr * 0.93f, y * 0.93f, sin(a) * rr * 0.93f, 0.16f + 0.05f * (i % 3), lat = 6, lon = 10) } },
        BallKind("sphere", "", deco = true) { ct().mat(0.6f, 0.4f); ball(0f, 0f, 0f, 1f, lat = 26, lon = 40) }
    )
    override val ALL: List<BallKind> = (TINY + SMALL + MEDIUM + LARGE + HUGE + GIANT + DECO).also { l -> l.forEachIndexed { i, k -> k.index = i } }
    private val byId = ALL.associateBy { it.id }
    override operator fun get(id: String): BallKind = byId.getValue(id)

    @Volatile var ready = false; private set
    /** Modèle tout (une fois par processus, hors du fil principal). */
    @Synchronized fun build() {
        if (ready) return
        val pool = java.util.concurrent.Executors.newFixedThreadPool(3)
        ALL.map { k -> pool.submit { k.build() } }.forEach { it.get() }
        pool.shutdown(); ready = true
    }
}
