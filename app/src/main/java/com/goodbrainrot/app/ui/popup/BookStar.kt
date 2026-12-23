package com.goodbrainrot.app.ui.popup

import com.goodbrainrot.app.ui.popup.Art.Companion.tint
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// ===========================================================================
// Livre 3 — « L'étoile du jardin ». Une toute petite étoile tombe dans le jardin ; l'enfant lui fait un nid puis la ramène chez elle,
// en ballon ou sur les épaules de ses amis. L'étoile n'a pas de visage : elle respire et brille. Histoire et personnages originaux.
// ===========================================================================

private const val PINE = 0x3F7F78
private const val GRASS1 = 0x3F6E74
private const val GRASS2 = 0x35586E

private fun nightGrass(): Paper.() -> Unit = { wash(GRASS2, GRASS1); hatch(0x8FD0B0, 0.13f, 380); grass(110, 0x2A5058); flowers(34, intArrayOf(0xB79BF0, 0xFFFFFF, 0xFFD94F, 0xFF9FB8), -0.95f, 0.95f, 0.0f, 0.62f) }

/** Ciel en papier : étoiles suspendues, qui tournent un peu avec la roue. */
private fun SpreadMaker.stars(k: Int = -1, n: Int = 14, seed: Float = 0f, z: Float = -0.54f, y: Float = 0.55f, spread: Float = 0.13f) =
    stand(0f, z, spine = true) { part(0f, y, 0f, anim = { c -> rz = (if (k >= 0) c[k] * 140f else 0f) + c.time * 0.8f }) { art { for (i in 0 until n) { val a = seed + i * 2.4f; val r = 0.24f + (i % 5) * spread; starCut(cos(a) * r, sin(a) * r * 0.62f, 0f, 0.015f + (i % 3) * 0.009f, glow = 0.8f) } } } }

/** La petite étoile : elle palpite ; un halo de papier fin derrière elle. */
internal fun NodeMaker.littleStar(r: Float, k: Int, warm: Float = 1f) {
    part(0f, 0f, -0.012f, anim = { c -> rz = c.time * 14f; val q = 1f + 0.06f * c.wave(1.8f) + 0.25f * max(0f, c[k]); sx = q; sy = q }) { art { lit(0.55f * warm) { for (i in 0..9) at(0f, 0f, 0f, rz = i * 36f) { cut(Cut.round(floatArrayOf(-r * 0.10f, r * 1.12f, r * 0.10f, r * 1.12f, 0f, r * (if (i % 2 == 0) 1.7f else 1.45f)), 0.25f), 0f, 0xFFD98A, 0xFFF1C2, th = 0.004f, back = true) } } } }
    part(anim = { c -> val q = 1f + 0.04f * c.wave(1.8f) + 0.16f * c[k]; sx = q; sy = q; rz = 5f * c.wave(0.9f) + c[k] * 24f }) { art { starCut(0f, 0f, 0f, r, 0xFFC94A, 1.15f * warm) }; touch(k, 0f, 0f, r * 1.4f, r * 1.4f, 0.04f, sound = Snd.CHIME, fx = Fx.STARS) }
}

private fun plink(h: Hero) = spread(Looks.NIGHT) {
    val s = poke(); val fall = tab(1f); val hut = flap(); val sky = wheel()
    paint { nightGrass()(); oval(0f, 0.16f, 0.22f, 0.12f, 0x6E8F7E, false); oval(0f, 0.16f, 0.13f, 0.07f, 0xE9D28A, false); way(0xB9A98E, 0.13f, 0.10f, -0.56f, -0.10f, -0.42f, 0.14f, -0.20f, 0.60f) }
    stars(sky)
    stand(0f, -0.48f, spine = true) { art { hill(-0.95f, 0.95f, 0.30f, 0f, 0x4F6FA0, 6, 1.2f); hill(-0.95f, 0.95f, 0.18f, 0.03f, 0x4A8088, 11, 1.7f) } }
    stand(-0.58f, -0.18f, delay = 0.15f) { art { house(0f, 0f, 0.46f, 0.30f, 0.26f, 0xE9D9C4, 0xC9573F, win = false); window(0.13f, 0.19f, 0f, 0.09f, 0.11f); window(-0.16f, 0.19f, 0f, 0.07f, 0.10f) }; door(hut, 0f, 0f, 0f, 0.12f, 0.21f, 0x4FA9B8) { critter(Kind.CAT, 0f, 0f, 0f, 0.16f) } }
    // l'étoile descend le long de sa traînée ; la languette la refait tomber
    stand(0f, 0.12f, spine = true, delay = 0.35f) { part(anim = { c -> val u = c[fall] * smooth(0.5f, 1.8f, c.age); x = lerp(0.34f, 0f, u); y = lerp(0.86f, 0.085f, u) + 0.05f * max(0f, sin((c.age - 1.8f) * 7f)) * smooth(2.7f, 1.8f, c.age) * (if (c.age > 1.8f) 1f else 0f); rz = lerp(-160f, -10f, u) }) { littleStar(0.085f, s) } }
    pullTab(fall, 0.20f, 0.50f, 0.16f, -1f, 0f, 0xFFC94A, Snd.CHIME)
    wheelOn(sky, 0.76f, 0.42f, 0.115f, 0x8E86E8, Snd.CHIME)
    stand(0.40f, 0.10f, delay = 0.35f) { child(h, 0f, 0f, 0f, 0.42f, ry = -24f, pyjama = true) }
    stand(0.76f, -0.20f, delay = 0.2f) { art { tree(0f, 0f, 0.52f, 0x4F9A78); bush(-0.16f, 0.05f, 0.07f, 0x3F8A78) } }
    stand(-0.80f, 0.20f, delay = 0.4f) { art { fence(-0.12f, 0.14f, 0f, 0.12f, 0xD8DCF0) } }
}.withLamp(0.02f, 0.14f, 0.24f, 1.2f)

private fun nest(h: Hero) = spread(Looks.NIGHT) {
    val s = poke(); val leaves = tab(); val hog = poke(); ambient = Fx.STARS
    paint { nightGrass()(); oval(0f, 0.06f, 0.44f, 0.27f, 0x5E8A78, false); leafRing() }
    stars(-1, 10, 1f)
    stand(0f, -0.44f, spine = true) { art { for (i in 0..6) fir(-0.84f + i * 0.28f, -0.04f + (i % 2) * 0.06f, 0.42f + (i * 3 % 4) * 0.07f, if (i % 2 == 0) PINE else 0x4B8F84) } }
    // le nid de feuilles ; la languette les relève autour de l'étoile
    stand(0f, 0.02f, spine = true, delay = 0.15f) {
        art { ball(0f, 0.02f, 0f, 0.24f, 0.06f, 0.18f, 0x7A5A3A, 0xA87C50, 5, 22) }
        for (i in 0..10) { val a = i * 32.7f; part(0f, 0.045f, 0f, ry = a) { part(0f, 0f, 0.13f, anim = { c -> rx = lerp(74f, 28f, c[leaves]) + 3f * c.wave(1.1f, i * 0.9f) }) { art { cut(Cut.curve(0f, 0f, 0.07f, 0.06f, 0.06f, 0.15f, 0f, 0.23f, -0.06f, 0.15f, -0.07f, 0.06f), 0f, intArrayOf(0xE8935A, 0xD9704F, 0xE9B75A)[i % 3], intArrayOf(0xFFC48A, 0xF79A72, 0xFFDD8E)[i % 3], th = 0.006f, back = true); cut(Cut.stroke(Cut.line(0f, 0.02f, 0f, 0.20f), 0.007f), 0.007f, 0xB9603F, th = 0.003f, bevel = 0f) } } } }
        part(0f, 0.19f, 0.01f, anim = { c -> y += 0.012f * c.wave(1.4f) }) { littleStar(0.12f, s) }
    }
    pullTab(leaves, 0.12f, 0.50f, 0.17f, 1f, 0f, 0xE8935A, Snd.LEAF)
    stand(-0.50f, 0.12f, delay = 0.3f) { child(h, 0f, 0f, 0f, 0.46f, ry = 24f, pyjama = true) }
    stand(0.52f, 0.14f, delay = 0.35f) { critter(Kind.HEDGEHOG, 0f, 0f, 0f, 0.34f, hog, ry = -18f) }
    stand(0.80f, -0.06f, delay = 0.4f) { art { mushroom(0f, 0f, 0.20f, 0xE2607A); mushroom(-0.11f, 0.05f, 0.12f, 0xF0A05A) } }; stand(-0.84f, -0.06f, delay = 0.4f) { art { bush(0f, 0f, 0.11f, 0x3F8A78); flower(0.10f, 0.10f, 0.06f, 0.032f, 0xB79BF0, 0.10f) } }
}.withLamp(0f, 0.26f, 0.16f, 1.5f)
private fun Paper.leafRing() { for (i in 0..19) { val a = i * 0.93f; val r = 0.30f + (i % 4) * 0.05f; oval(cos(a) * r, 0.06f + sin(a) * r * 0.6f, 0.035f, 0.020f, intArrayOf(0xE8935A, 0xD9704F, 0xE9B75A)[i % 3], false) } }

/** Montgolfière : fuseaux de papier de couleur, nacelle tressée ; la petite étoile sert de flamme. */
internal fun NodeMaker.balloon(s: Float, flame: Int, inside: NodeMaker.() -> Unit) = part(s = s) {
    art { val cs = intArrayOf(0xFF7F5A, 0xFFE3A0, 0xF25F7A, 0xFFE3A0); val n = 16; val prof = floatArrayOf(0.09f, 0.42f, 0.20f, 0.52f, 0.31f, 0.66f, 0.355f, 0.82f, 0.32f, 0.99f, 0.21f, 1.12f, 0.06f, 1.185f)
        for (i in 0 until n) at(0f, 0f, 0f, ry = i * 360f / n) { for (j in 0 until prof.size / 2 - 1) { val r0 = prof[j * 2]; val y0 = prof[j * 2 + 1]; val r1 = prof[j * 2 + 2]; val y1 = prof[j * 2 + 3]; gore(r0, y0, r1, y1, 180f / n, cs[i % 4]) } }
        dome(0f, 1.18f, 0.05f, 0.03f, 0f, 0.05f, 0xE2607A, n = 14)
        for (q in 0..3) { val x = if (q % 2 == 0) -0.10f else 0.10f; val z = if (q < 2) -0.08f else 0.08f; tube(floatArrayOf(x, 0.15f, z, x * 0.95f, 0.30f, z * 0.95f, x * 0.85f, 0.45f, z * 0.85f), 0.006f, 0.006f, 0x8A5A3A) } }
    part(0f, 0.36f, 0f) { littleStar(0.06f, flame) }
    inside()
    art { box(-0.13f, 0.13f, -0.02f, 0.14f, 0.075f, 0.10f, 0xA8703F, 0xD9A066); box(-0.13f, 0.13f, -0.02f, 0.14f, -0.10f, -0.075f, 0x8E5A34); box(-0.13f, -0.105f, -0.02f, 0.14f, -0.1f, 0.1f, 0x9A6438); box(0.105f, 0.13f, -0.02f, 0.14f, -0.1f, 0.1f, 0x9A6438); box(-0.13f, 0.13f, -0.03f, -0.01f, -0.1f, 0.1f, 0x8E5A34)
        for (r in 0..3) for (i in 0..5) box(-0.12f + i * 0.041f + (r % 2) * 0.01f, -0.09f + i * 0.041f + (r % 2) * 0.01f, 0.0f + r * 0.032f, 0.020f + r * 0.032f, 0.10f, 0.106f, 0xC98B52, 0xE9B87E); box(-0.14f, 0.14f, 0.13f, 0.155f, 0.068f, 0.108f, 0xC9573F, 0xF08A64) }
}
/** Un morceau de fuseau : panneau incliné entre deux rayons. */
private fun Art.gore(r0: Float, y0: Float, r1: Float, y1: Float, half: Float, c: Int) { val t = kotlin.math.tan(half / 57.2958f) * 1.02f; val dr = r1 - r0; val dy = y1 - y0; val len = kotlin.math.sqrt(dr * dr + dy * dy); val a = Math.toDegrees(kotlin.math.atan2(dr.toDouble(), dy.toDouble())).toFloat()
    at(0f, y0, r0 * cos(half / 57.2958f), rx = a) { cut(Cut.poly(-r0 * t, 0f, r0 * t, 0f, r1 * t, len, -r1 * t, len), 0f, tint(c, 0x6A2A4A, 0.10f), tint(c, 0xFFFFFF, 0.12f), th = 0.004f, back = true, bevel = 0f) } }

private fun howHigh(h: Hero) = spread(Looks.NIGHT) {
    val a = poke(); val b = poke(); val s = poke(); val moon = poke()
    paint(nightGrass()); stars(-1, 16, 2f)
    stand(0f, -0.50f, spine = true) { part(0f, 0.70f, 0f, anim = { c -> rz = -14f + c.wave(0.6f) * 3f + c[moon] * 20f }) { art { moonCut(0f, 0f, 0f, 0.10f) }; touch(moon, 0f, 0f, 0.12f, 0.12f, sound = Snd.CHIME, fx = Fx.STARS) }; art { hill(-0.95f, 0.95f, 0.16f, 0.02f, 0x4A8088, 9, 1.6f) } }
    stand(-0.52f, -0.10f, delay = 0.15f) { part(anim = { c -> y = 0.03f + 0.014f * c.wave(1.2f) + c[a] * 0.04f; val q = 1f + 0.05f * c[a]; sx = q; sy = q }) { balloon(0.54f, newPoke()) { }; touch(a, 0f, 0.36f, 0.24f, 0.36f, 0.12f, sound = Snd.CHIME, fx = Fx.STARS, choice = 0) }; ring(0, 0.85f) }
    stand(0.54f, -0.06f, delay = 0.25f) { part(anim = { c -> val q = 1f + 0.05f * c[b]; sx = q; sy = q }) { critter(Kind.FOX, -0.19f, 0f, 0.0f, 0.38f); critter(Kind.BEAR, 0f, 0f, -0.05f, 0.54f, scarf = 0xE2473F); critter(Kind.RABBIT, 0.20f, 0f, 0.02f, 0.36f, wave = true); touch(b, 0f, 0.27f, 0.30f, 0.28f, 0.10f, sound = Snd.CHIME, fx = Fx.HEARTS, choice = 1) }; ring(1, 0.68f) }
    stand(0f, 0.22f, spine = true, back = true, delay = 0.35f) { child(h, 0f, 0f, 0f, 0.42f, pyjama = true) { part(0f, 0.05f, 0.03f) { littleStar(0.07f, s) } } }
}.withLamp(0f, 0.24f, 0.36f, 1.0f)

private fun balloonUp(h: Hero) = spread(Looks.NIGHT) {
    val up = wheel(); val s = poke(); val hut = poke()
    paint { wash(0x4A62A0, 0x3F5A8E); hatch(0xFFFFFF, 0.10f, 220); patch(Cut.cloud(-0.62f, 0.38f, 0.30f, 0.15f, 5, 2), 0x8C9AD8); patch(Cut.cloud(0.60f, 0.44f, 0.30f, 0.14f, 5, 5), 0x7F8ED0); oval(0f, -0.10f, 0.42f, 0.24f, 0x4F8A7E); way(0xB9A98E, 0.05f, 0.03f, -0.3f, -0.02f, 0f, -0.12f, 0.3f, -0.14f) }
    stars(-1, 16, 0.7f)
    stand(0f, -0.10f, spine = true, delay = 0.2f) { part(0.18f, 0f, 0.06f, s = 0.36f) { art { house(0f, 0f, 0.30f, 0.2f, 0.2f, 0xE9D9C4, 0xC9573F) }; touch(hut, 0f, 0.15f, 0.2f, 0.2f, 0.1f, sound = Snd.WOOD, fx = Fx.HEARTS) }; art { fir(-0.26f, 0.05f, 0.13f, PINE); fir(-0.20f, 0.09f, 0.10f, 0x4B8F84); fir(0.32f, 0.02f, 0.12f, PINE) } }
    stand(0f, -0.02f, spine = true, delay = 0.1f) { part(-0.05f, 0f, 0f, anim = { c -> val u = sin(c[up] * 3.1416f); y = 0.10f + 0.10f * smooth(0.6f, 3f, c.age) + 0.10f * u * u + 0.012f * c.wave(1.1f); rz = c.wave(0.8f) * 2.6f }) { balloon(0.66f, s) { child(h, 0f, 0f, 0.02f, 0.38f, wave = true, pyjama = true) } } }
    wheelOn(up, 0.62f, 0.42f, 0.12f, 0xFF8A5C)
    clouds(-0.64f, 0.34f, -0.06f, 0.22f, 0.70f, 0.48f, -0.24f, 0.18f, -0.72f, 0.72f, -0.40f, 0.14f, c = 0xC9D2F8)
    stand(0.42f, -0.02f, delay = 0.5f) { val o = newPoke(); part(0f, 0.72f, 0f, anim = { c -> x = c.wave(0.5f) * 0.05f; y += 0.02f * c.wave(1.2f) }) { gull(0.15f); touch(o, 0f, 0f, 0.1f, 0.08f, fx = Fx.STARS) } }
}.withLamp(-0.05f, 0.44f, 0.14f, 1.3f)

private fun ladderOfFriends(h: Hero) = spread(Looks.NIGHT) {
    val lean = wheel(); val s = poke()
    paint(nightGrass()); stars(-1, 14, 1.7f)
    stand(0f, -0.46f, spine = true) { art { hill(-0.95f, 0.95f, 0.22f, 0f, 0x4A8088, 9, 1.4f) } }
    // la tour : ours, renard, lapin, enfant ; elle oscille avec la roue, chaque étage un peu plus
    stand(0f, -0.04f, spine = true, delay = 0.1f) { val sway: Node.(Ctx) -> Unit = { c -> rz = 5f * sin(c[lean] * 6.283f) + 1.1f * c.wave(1.1f) }
        part(anim = sway) { critter(Kind.BEAR, 0f, 0f, 0f, 0.52f, scarf = 0xE2473F); part(0f, 0.405f, 0f, anim = { c -> y = 0.405f * c.pop(0.4f); sway(c) }) { critter(Kind.FOX, 0f, 0f, 0f, 0.36f); part(0f, 0.262f, 0f, anim = { c -> y = 0.262f * c.pop(0.7f); sway(c) }) { critter(Kind.RABBIT, 0f, 0f, 0f, 0.27f); part(0f, 0.172f, 0.0f, anim = { c -> y = 0.172f * c.pop(1f); sway(c) }) { child(h, 0f, 0f, 0f, 0.30f, wave = true, pyjama = true); part(0.13f, 0.27f, 0.02f) { littleStar(0.05f, s) } } } } } }
    wheelOn(lean, 0.60f, 0.42f, 0.12f, 0xFFB84A)
    clouds(-0.46f, 0.78f, -0.16f, 0.22f, 0.50f, 0.84f, -0.20f, 0.20f, c = 0xC9D2F8)
    stand(-0.66f, 0.06f, delay = 0.3f) { critter(Kind.HEDGEHOG, 0f, 0f, 0f, 0.30f) }; stand(0.62f, -0.10f, delay = 0.3f) { critter(Kind.OWL, 0f, 0f, 0f, 0.32f, wave = true) }
    stand(-0.82f, -0.22f, delay = 0.2f) { art { tree(0f, 0f, 0.44f, 0x4F9A78) } }; stand(0.86f, -0.26f, delay = 0.2f) { art { fir(0f, 0f, 0.46f, PINE) } }
}.withLamp(0.10f, 0.80f, 0.14f, 1.1f)

private fun sheepSleep(h: Hero) = spread(Looks.SPACE) {
    val tip = tab(); val s = poke(); val moon = poke()
    paint { wash(0xB3B9F0, 0xD9D2FA); for (i in 0..15) patch(Cut.cloud(-0.95f + (i % 5) * 0.47f, -0.5f + (i / 5) * 0.44f, 0.30f, 0.16f, 5, i + 1), if (i % 2 == 0) 0xE9E6FF else 0xCDCBF6) }
    stars(-1, 18, 0.2f)
    stand(0f, -0.48f, spine = true) { part(0.52f, 0.62f, 0f, anim = { c -> rz = -14f + c.wave(0.6f) * 3f + c[moon] * 20f }) { art { moonCut(0f, 0f, 0f, 0.14f) }; touch(moon, 0f, 0f, 0.16f, 0.16f, sound = Snd.CHIME, fx = Fx.STARS) } ; art { cloudCut(-0.30f, 0.10f, 0f, 0.56f, 0.22f, 0xBDBBF2, 3); cloudCut(0.34f, 0.08f, 0.02f, 0.52f, 0.20f, 0xCFCDF8, 6) } }
    for ((i, p) in listOf(floatArrayOf(-0.62f, -0.18f, 0.40f), floatArrayOf(-0.20f, -0.24f, 0.36f), floatArrayOf(0.34f, -0.20f, 0.40f), floatArrayOf(0.74f, -0.10f, 0.34f), floatArrayOf(0.60f, 0.22f, 0.38f)).withIndex())
        stand(p[0], p[1], delay = 0.12f * i) { art { cloudCut(0f, 0.03f, 0.10f, 0.42f * p[2] / 0.4f, 0.13f, 0xFFFFFF, i + 3) }; critter(Kind.SHEEP, 0f, 0.05f, 0f, p[2], asleep = true, sound = Snd.SOFT) }
    // l'enfant avance sur la pointe des pieds le long de la languette
    stand(-0.44f, 0.24f, delay = 0.35f) { part(anim = { c -> x = -0.24f + 0.36f * c[tip]; y = 0.02f + 0.022f * kotlin.math.abs(sin(c[tip] * 15.7f)); rz = 3f * sin(c[tip] * 15.7f) }) { child(h, 0f, 0f, 0f, 0.44f, ry = 22f, pyjama = true) { part(0f, 0.05f, 0.03f) { littleStar(0.06f, s) } } } }
    pullTab(tip, -0.52f, 0.52f, 0.26f, 1f, 0f, 0x9F92F0, Snd.SOFT)
}

private fun silverLadder(h: Hero) = spread(Looks.SPACE) {
    val climb = tab(); val s = poke(); val moon = poke(); val bird = poke()
    paint { wash(0x4A4494, 0x5A52A8); for (i in 0..8) patch(Cut.cloud(-0.9f + (i % 3) * 0.9f, -0.2f + (i / 3) * 0.36f, 0.36f, 0.17f, 5, i + 1), if (i % 2 == 0) 0xC9C6F8 else 0xA9A6EA); dots(70, 0xFFF3C0, 0.8f, 0.007f, -1f, 1f, -0.62f, -0.2f) }
    stars(-1, 20, 1.1f, y = 0.60f)
    stand(0f, -0.16f, spine = true) {
        part(-0.04f, 0.775f, -0.02f, anim = { c -> rz = -16f + c.wave(0.6f) * 2f + c[moon] * 12f }) { art { moonCut(0f, 0f, 0f, 0.18f) }; touch(moon, 0f, 0f, 0.2f, 0.18f, sound = Snd.CHIME, fx = Fx.STARS) }
        // l'échelle d'argent pend et se balance un peu
        part(0.05f, 0.70f, 0.05f, anim = { c -> rz = c.wave(0.8f) * 2f; sy = c.pop(0.3f) }) { art { shiny(1f) { for (q in intArrayOf(-1, 1)) tube(floatArrayOf(q * 0.06f, 0f, 0f, q * 0.062f, -0.34f, 0f, q * 0.065f, -0.69f, 0f), 0.009f, 0.009f, 0xAEB9DC, 8, 0xF2F6FF); for (i in 0..8) box(-0.062f, 0.062f, -0.055f - i * 0.075f, -0.040f - i * 0.075f, -0.008f, 0.008f, 0xBFC9E8, 0xFFFFFF) } }
            part(0f, -0.70f, 0.045f, anim = { c -> val u = c[climb]; y = -0.70f + 0.36f * u; x = 0.010f * sin(u * 18.8f); rz = 4f * sin(u * 18.8f) }) { child(h, 0f, 0f, 0f, 0.40f, wave = true, pyjama = true); part(-0.15f, 0.20f, 0.03f) { littleStar(0.055f, s) } } }
    }
    pullTab(climb, 0.46f, 0.50f, 0.20f, 0f, -1f, 0xC9D2F8, Snd.CHIME)
    stand(-0.56f, 0.02f, delay = 0.3f) { art { cloudCut(0f, 0.04f, 0.04f, 0.46f, 0.20f, 0xE6E4FF, 4) }; critter(Kind.SHEEP, 0.02f, 0.06f, 0f, 0.34f, bird, asleep = true, sound = Snd.SOFT) }
    stand(0.58f, -0.06f, delay = 0.35f) { art { cloudCut(0f, 0.05f, 0f, 0.44f, 0.20f, 0xD6D4FC, 7); cloudCut(0.12f, 0.02f, 0.06f, 0.30f, 0.13f, 0xF4F2FF, 9) } }
    stand(0f, 0.30f, spine = true, back = true, delay = 0.4f) { art { cloudCut(-0.30f, 0.0f, 0f, 0.40f, 0.11f, 0xF4F2FF, 5); cloudCut(0.34f, 0.0f, 0.02f, 0.36f, 0.10f, 0xE6E4FF, 8) } }
}.withLamp(0f, 0.74f, 0.16f, 0.9f)

private fun backHome(h: Hero) = spread(Looks.NIGHT) {
    val s = poke(); val sky = wheel(); val hut = flap(true); val cat = poke(); ambient = Fx.STARS
    paint { nightGrass()(); way(0xB9A98E, 0.20f, 0.12f, 0f, 0.66f, 0.03f, 0.30f, 0f, -0.06f) }
    stars(sky, 18, 0.4f)
    // l'étoile à sa place, juste au-dessus du toit, plus brillante que les autres
    stand(0f, -0.14f, spine = true) {
        art { house(0f, 0f, 0.62f, 0.34f, 0.30f, 0xE9D9C4, 0xC9573F, win = false); window(-0.19f, 0.20f, 0f, 0.11f, 0.14f); window(0.19f, 0.20f, 0f, 0.11f, 0.14f) }
        door(hut, 0f, 0f, 0f, 0.15f, 0.25f, 0x4FA9B8)
        part(0f, 0.77f, 0.02f, anim = { c -> val q = c.pop(0.6f); sx = q; sy = q; y += 0.008f * c.wave(1f) }) { littleStar(0.125f, s, 1.3f) } }
    wheelOn(sky, 0.76f, 0.42f, 0.115f, 0x8E86E8, Snd.CHIME)
    stand(0.24f, 0.18f, delay = 0.35f) { child(h, 0f, 0f, 0f, 0.44f, ry = -8f, wave = true, pyjama = true) }
    stand(-0.24f, 0.22f, delay = 0.4f) { critter(Kind.CAT, 0f, 0f, 0f, 0.30f, cat) }; stand(-0.50f, 0.16f, delay = 0.45f) { critter(Kind.HEDGEHOG, 0f, 0f, 0f, 0.30f) }
    stand(-0.72f, -0.18f, delay = 0.2f) { art { tree(0f, 0f, 0.54f, 0x4F9A78); fence(-0.14f, 0.16f, 0.12f, 0.12f, 0xD8DCF0) } }; stand(0.72f, -0.20f, delay = 0.25f) { art { tree(0f, 0f, 0.46f, 0x3F8A78); bush(-0.14f, 0.07f, 0.08f, 0x4F9A78) } }
}.withLamp(0f, 0.80f, 0.16f, 1.2f)

internal val starBook = BookDef("star", 0x5B4BA8, 0x2A2C6C, 0x6A5FC0, listOf(listOf(::plink), listOf(::nest), listOf(::howHigh), listOf(::balloonUp, ::ladderOfFriends), listOf(::sheepSleep), listOf(::silverLadder), listOf(::backHome)),
    PopSnap.Shot(0.44f, 0.56f, turn = -8f, px = 640) { part(0f, 0.46f, 0f) { littleStar(0.27f, -1) }; art { for (i in 0..6) at(0f, 0.02f, 0f, ry = i * 51f) { at(0f, 0f, 0.10f, rx = 40f) { cut(Cut.curve(0f, 0f, 0.09f, 0.08f, 0.08f, 0.18f, 0f, 0.28f, -0.08f, 0.18f, -0.09f, 0.08f), 0f, intArrayOf(0xE8935A, 0xD9704F, 0xE9B75A)[i % 3], intArrayOf(0xFFC48A, 0xF79A72, 0xFFDD8E)[i % 3], th = 0.01f, back = true) } } } })
