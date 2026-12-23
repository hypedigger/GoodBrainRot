package com.goodbrainrot.app.ui.popup

import com.goodbrainrot.app.ui.popup.Art.Companion.tint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// ===========================================================================
// Livre 2 — « Le colis du bout de la mer ». L'enfant part en bateau rouge porter un colis ; deux îles, une tempête, un phare, et au
// bout de la mer un petit ours qui attendait une écharpe assez longue pour deux. Histoire et personnages originaux.
// ===========================================================================

private const val SEA1 = 0x4FA9D0
private const val SEA2 = 0x3C8FBF
private const val HULL = 0xE2473F

internal fun sea(far: Int = 0x7CC9E4, near: Int = 0x55AED6): Paper.() -> Unit = { wash(far, near); hatch(0xFFFFFF, 0.12f, 220, tilt = 0f); ripples(60, 0xFFFFFF, 0.55f) }

/** Rangée de vagues qui ondule ; [k] : une roue qui l'emporte. */
internal fun SpreadMaker.waves(z: Float, h: Float, c: Int, n: Float, speed: Float, k: Int = -1, delay: Float = 0f, w: Float = 0.92f, phase: Float = 0f) {
    // deux moitiés, chacune collée à sa page
    stand(0f, z, spine = true, delay = delay) { part(anim = { t -> x = 0.035f * t.wave(speed, z * 9f) + (if (k >= 0) 0.05f * sin(t[k] * 6.283f + z * 5f) else 0f); y = 0.010f * t.wave(speed * 1.3f, z * 7f) + (if (k >= 0) 0.02f * cos(t[k] * 6.283f + z * 5f) else 0f) - 0.012f }) { art { wave(-w, w, h, 0f, c, n, phase) } } }
}

/** Le bateau rouge avec l'enfant à bord ; il tangue. [parcel] : le colis à l'arrière. */
internal fun NodeMaker.redBoat(h: Hero, s: Float, rock: Float = 5f, speed: Float = 1.3f, parcel: Boolean = true, bell: Int = -1, wheelK: Int = -1) {
    part(anim = { c -> rz = c.wave(speed) * rock + (if (wheelK >= 0) sin(c[wheelK] * 6.283f) * 13f else 0f) + c[bell] * 10f; y = 0.012f * c.wave(speed * 1.2f, 1f) + (if (wheelK >= 0) cos(c[wheelK] * 6.283f) * 0.045f else 0f) }) {
        part(0f, 0.0f, 0f, s = s) {
            part(-0.13f, 0.13f, 0.0f) { child(h, 0f, 0f, 0f, 0.48f) }
            art { boat(1f, HULL, 0xFFF3DC) }
            part(0.02f, 0.98f, 0f, anim = { c -> ry = c.wave(3f) * 24f }) { art { cut(Cut.poly(0f, 0f, 0.16f, 0.035f, 0f, 0.07f), 0f, 0xFFC94A, 0xFFE28A, th = 0.008f, back = true) } }
            if (parcel) part(-0.31f, 0.20f, 0.02f, s = 0.5f) { parcelBox() }
        }
        touch(bell, 0f, 0.12f * s, 0.42f * s, 0.2f * s, 0.08f, sound = Snd.BELL, fx = Fx.DROPS)
    }
}
/** Le colis : papier kraft, ruban ; [open] : le couvercle se soulève. */
internal fun NodeMaker.parcelBox(open: Int = -1, inside: (NodeMaker.() -> Unit)? = null) {
    art { box(-0.13f, 0.13f, 0f, 0.17f, -0.10f, 0.10f, 0xB98352, 0xDDAE78); box(-0.022f, 0.022f, 0f, 0.172f, -0.103f, 0.103f, 0x3FA7D6, 0x7CC8E8) }
    if (inside != null) inside()
    part(0f, 0.17f, -0.10f, anim = { c -> rx = -112f * c[open] }) { art { box(-0.138f, 0.138f, 0f, 0.03f, -0.008f, 0.208f, 0xC99562, 0xE8C08C); box(-0.024f, 0.024f, 0f, 0.034f, -0.01f, 0.21f, 0x3FA7D6, 0x8FD4F0)
        for (q in intArrayOf(-1, 1)) at(0f, 0.034f, 0.10f, rz = q * -28f) { puff(Cut.ellipse(q * 0.045f, 0.018f, 0.045f, 0.026f, 18), q * 0.045f, 0.018f, 0f, 0.016f, 0x5AB9E2) } }
        touch(open, 0f, 0.0f, 0.18f, 0.12f, 0.12f, sound = Snd.PAPER, fx = Fx.CONFETTI) }
}
internal fun Art.palm(x: Float, z: Float, h: Float) {
    tube(floatArrayOf(x, 0f, z, x + h * 0.03f, h * 0.3f, z, x + h * 0.10f, h * 0.62f, z, x + h * 0.22f, h * 0.9f, z), h * 0.055f, h * 0.036f, 0x9A6440, 9, 0xC98B5A)
    for (i in 0..5) prism(x + h * (0.005f + 0.032f * i), z, h * 0.056f - i * h * 0.003f, h * 0.05f - i * h * 0.003f, h * (0.07f + i * 0.14f), h * (0.09f + i * 0.14f), 9, 0x7A4A30)
    for (i in 0..7) at(x + h * 0.22f, h * 0.9f, z, ry = i * 45f + 10f) { at(0f, 0f, 0f, rx = 90f) { }
        cut(Cut.curve(0f, -0.02f * h, 0.2f * h, 0.10f * h, 0.46f * h, -0.12f * h, 0.36f * h, -0.10f * h, 0.30f * h, -0.03f * h, 0.22f * h, -0.02f * h, 0.16f * h, 0.02f * h, 0.08f * h, 0f), 0f, if (i % 2 == 0) 0x3F9A55 else 0x5DB45F, if (i % 2 == 0) 0x7CC863 else 0x9BD973, th = 0.008f, back = true) }
    for (i in 0..2) ball(x + h * (0.19f + 0.04f * i), h * 0.86f, z + h * 0.05f * (i % 2 * 2 - 1) + 0.01f, h * 0.045f, h * 0.045f, h * 0.045f, 0x7A4A2A, 0xB07A4A, 7, 12)
}
/** Phare rayé, sans visage ; la lumière tourne à part. */
internal fun Art.lighthouse(h: Float) { val r = h * 0.15f
    for (i in 0..4) prism(0f, 0f, r * (1f - i * 0.085f), r * (1f - (i + 1) * 0.085f), h * 0.15f * i, h * 0.15f * (i + 1), 18, if (i % 2 == 0) 0xE2473F else 0xEDE6DA, if (i % 2 == 0) 0xFF7A66 else 0xFFFFFF, soft = true)
    prism(0f, 0f, r * 0.82f, r * 0.82f, h * 0.75f, h * 0.78f, 18, 0x4A5A8C, 0x6D7FB8); lit(2f) { prism(0f, 0f, r * 0.46f, r * 0.46f, h * 0.78f, h * 0.90f, 14, 0xFFD25A, 0xFFF3B8, soft = true) }
    for (i in 0..7) at(0f, 0f, 0f, ry = i * 45f) { box(-0.003f, 0.003f, h * 0.78f, h * 0.83f, r * 0.74f, r * 0.78f, 0x4A5A8C) }
    prism(0f, 0f, r * 0.68f, 0.003f, h * 0.90f, h * 1.02f, 18, 0xC93A36, 0xFF7A66, soft = true); shiny(1f) { ball(0f, h * 1.03f, 0f, r * 0.1f, r * 0.1f, r * 0.1f, GOLD, 0xFFF0B0, 6, 10) }
    cut(Cut.arch(-r * 0.3f, 0f, r * 0.3f, h * 0.16f), r * 0.97f, 0x6A4636, 0x9A6A4A, th = 0.01f); window(0f, h * 0.44f, r * 0.80f, r * 0.36f, r * 0.5f)
}
internal fun Art.iceberg(x: Float, z: Float, w: Float, h: Float) { cut(Cut.poly(x - w * 0.5f, 0f, x + w * 0.5f, 0f, x + w * 0.42f, h * 0.4f, x + w * 0.2f, h * 0.55f, x + w * 0.08f, h, x - w * 0.12f, h * 0.72f, x - w * 0.28f, h * 0.78f, x - w * 0.42f, h * 0.3f), z, 0x9CCBEA, 0xFFFFFF, th = 0.03f, back = true, bevel = 0.012f)
    cut(Cut.poly(x + w * 0.08f, h * 0.92f, x + w * 0.02f, h * 0.45f, x + w * 0.14f, 0.02f, x + w * 0.38f, 0.02f, x + w * 0.36f, h * 0.36f, x + w * 0.17f, h * 0.52f), z + 0.03f, 0x7FB6DE, 0xD6EDFA, th = 0.006f) }

private fun harbour(h: Hero) = spread(Looks.SEA) {
    val go = tab(); val hut = flap(); val gull = poke(); val box = poke(); val bell = poke()
    paint { sea()(); patch(Cut.roundRect(-1.1f, -0.70f, -0.36f, 0.70f, 0.04f), 0xE8D3A2); hatch(0xC9A86A, 0.3f, 90, -1f, -0.4f); dots(60, 0xFFFFFF, 0.6f, 0.007f, -1f, -0.42f) }
    stand(0f, -0.52f, spine = true) { art { hill(-0.95f, 0.95f, 0.22f, -0.02f, 0x8CC9C0, 4, 1.3f) } }
    waves(-0.36f, 0.10f, SEA2, 3.2f, 1.1f)
    stand(-0.68f, -0.24f, delay = 0.15f) { art { house(0f, 0f, 0.36f, 0.25f, 0.22f, 0x8FC7E8, 0xE8745C, win = false); window(0.10f, 0.15f, 0f, 0.07f, 0.09f) }; part(-0.07f) { door(hut, 0f, 0f, 0f, 0.11f, 0.18f, 0xFFC145) { critter(Kind.CAT, 0f, 0f, 0f, 0.15f) } } }
    // le quai, l'enfant et le colis
    stand(-0.44f, 0.18f, delay = 0.25f) { art { box(-0.36f, 0.16f, 0.07f, 0.09f, -0.10f, 0.12f, 0xB07A4A, 0xDDAE78); for (i in 0..7) box(-0.36f + i * 0.066f, -0.362f + (i + 1) * 0.066f - 0.004f, 0.09f, 0.096f, -0.10f, 0.12f, 0xC98F5C, 0xE6BC88); for (q in 0..2) for (z in 0..1) prism(-0.31f + q * 0.21f, -0.08f + z * 0.18f, 0.018f, 0.018f, 0f, 0.14f, 8, 0x8A5A3A, 0xA87048, soft = true) }
        child(h, -0.17f, 0.096f, 0.02f, 0.38f, wave = true); part(0.05f, 0.096f, 0.03f, anim = { c -> val j = max(0f, c[box]); y += j * 0.08f; rz = c[box] * 8f; sy = 0.9f * (1f + c[box] * 0.12f) }, s = 0.9f) { parcelBox(); touch(box, 0f, 0.09f, 0.15f, 0.13f, 0.1f, sound = Snd.PAPER, fx = Fx.STARS) } }
    // le bateau arrive au quai quand on tire
    stand(0.42f, 0.0f, delay = 0.3f) { part(anim = { c -> x = 0.26f - 0.42f * c[go] }) { part(anim = { c -> rz = c.wave(1.3f) * 4f + c[bell] * 9f; y = 0.01f * c.wave(1.6f) }) { art { boat(0.56f, HULL, 0xFFF3DC, true) }; touch(bell, 0f, 0.2f, 0.22f, 0.26f, 0.04f, sound = Snd.BELL, fx = Fx.DROPS) } } }
    pullTab(go, 0.52f, 0.46f, 0.18f, -1f, 0f, 0xFF7F6B, Snd.WATER)
    waves(0.10f, 0.07f, SEA1, 3.6f, 1.4f, delay = 0.1f, w = 0.0f + 0.02f)
    stand(0.56f, 0.20f, delay = 0.2f) { part(anim = { c -> x = 0.03f * c.wave(1.4f, 2f) }) { art { wave(-0.42f, 0.40f, 0.075f, 0f, SEA1, 3.6f, 0.4f) } } }
    // mouette
    stand(0.40f, -0.40f, delay = 0.5f) { part(0f, 0.62f, 0f, anim = { c -> x = 0.10f * c.wave(0.6f); y += 0.03f * c.wave(1.1f) + max(0f, c[gull]) * 0.1f }) { gull(0.20f); touch(gull, 0f, 0f, 0.14f, 0.1f, sound = Snd.POP, fx = Fx.LEAVES) } }
    clouds(-0.30f, 0.70f, -0.46f, 0.14f, 0.78f, 0.74f, -0.46f, 0.12f)
}
/** Oiseau de mer vu de face, ailes battantes, envergure 2 [s]. */
internal fun NodeMaker.gull(s: Float) { art { dome(0f, 0f, s * 0.2f, s * 0.13f, 0f, s * 0.12f, 0xE6ECF5, 0xFFFFFF, 20) ; shiny(0.8f) { cut(Cut.round(floatArrayOf(-s * 0.05f, 0.02f * s, s * 0.05f, 0.02f * s, 0f, -s * 0.1f), 0.2f), s * 0.11f, 0xFFA63D, th = 0.01f) } }
    for (q in intArrayOf(-1, 1)) part(q * s * 0.14f, 0f, 0f, anim = { c -> rz = q * (12f + 24f * c.wave(4.2f)) }) { art { cut(Cut.ccw(Cut.smooth(floatArrayOf(0f, -s * 0.07f, q * s * 0.4f, s * 0.04f, q * s * 0.85f, s * 0.02f, q * s * 0.45f, s * 0.16f, 0f, s * 0.08f))), 0f, 0xE6ECF5, 0xFFFFFF, th = 0.01f, back = true) } } }

private fun bigWaves(h: Hero) = spread(Looks.SEA) {
    val w = wheel(); val fish = List(3) { poke() }; val bell = poke()
    paint(sea())
    stand(0f, -0.54f, spine = true) { part(0.62f, 0.62f, 0f, anim = { c -> rz = c.time * 5f }) { art { lit(0.7f) { dome(0f, 0f, 0.10f, 0.10f, 0f, 0.03f, 0xFFB84A, 0xFFE28A); for (i in 0..11) at(0f, 0f, 0f, rz = i * 30f) { cut(Cut.round(floatArrayOf(-0.02f, 0.115f, 0.02f, 0.115f, 0f, 0.165f), 0.2f), 0f, 0xFFC94A, th = 0.01f) } } } } }
    waves(-0.42f, 0.20f, 0x4A9FCB, 2.2f, 0.9f, w)
    waves(-0.20f, 0.17f, 0x55B0D8, 2.4f, 1.1f, w, 0.1f, phase = 0.4f)
    stand(0f, -0.08f, spine = true, y = 0.05f, delay = 0.2f) { redBoat(h, 0.66f, wheelK = w, bell = bell) }
    waves(0.06f, 0.14f, 0x4FA9D0, 2.6f, 1.2f, w, 0.15f, phase = 0.7f)
    waves(0.30f, 0.10f, 0x3C8FBF, 3.0f, 1.4f, w, 0.2f, phase = 0.2f)
    for (i in 0..2) stand(floatArrayOf(-0.72f, 0.60f, 0.84f)[i], floatArrayOf(-0.04f, 0.0f, 0.20f)[i], delay = 0.4f + i * 0.15f) { part(anim = { c -> val t = (c.time * 0.22f + i * 0.33f) % 1f; val u = clamp01(t * 2.4f) ; val j = max(0f, c[fish[i]]); val a = sin(u * PIF) * (1f - c.calm); y = -0.04f + a * 0.26f + j * 0.16f; x = (u - 0.5f) * 0.14f; rz = lerp(50f, -56f, u) * a }) {
        art { fish(0.17f, intArrayOf(0xFF8A5C, 0xFFC94A, 0xE87BA8)[i]) }; touch(fish[i], 0f, 0f, 0.12f, 0.12f, 0.02f, sound = Snd.WATER, fx = Fx.DROPS) } }
    wheelOn(w, 0.62f, 0.48f, 0.12f, 0xFFB84A, Snd.WATER)
    clouds(-0.55f, 0.68f, -0.48f, 0.16f, 0.12f, 0.78f, -0.48f, 0.12f)
}

private fun whale(h: Hero) = spread(Looks.SEA) {
    val spout = poke(); val tail = tab(); val bell = poke()
    paint(sea(0x6FC3E0, 0x4AA6D2))
    waves(-0.46f, 0.12f, SEA2, 2.8f, 0.9f)
    // la baleine traverse la reliure : dos, queue, jet d'eau
    stand(0f, -0.20f, spine = true, delay = 0.05f) {
        part(0.10f, 0f, 0f, anim = { c -> y = 0.018f * c.wave(0.8f) + c[spout] * 0.02f; rz = c.wave(0.6f) * 1.5f }) {
            art { val b = Cut.curve(-0.58f, 0.0f, -0.62f, 0.16f, -0.50f, 0.30f, -0.20f, 0.36f, 0.12f, 0.29f, 0.40f, 0.12f, 0.62f, 0.10f, 0.64f, 0.0f, 0.2f, -0.03f, -0.3f, -0.03f)
                puff(b, -0.14f, 0.12f, 0f, 0.16f, 0x3F6FB8, 0x6FA3E0)
                puff(Cut.curve(-0.57f, 0.0f, -0.585f, 0.08f, -0.42f, 0.13f, -0.16f, 0.10f, 0.05f, 0.0f, -0.2f, -0.02f), -0.28f, 0.04f, 0.09f, 0.075f, 0xDCEBFA, 0xFFFFFF)
                for (i in 0..3) cut(Cut.stroke(Cut.line(-0.44f + i * 0.09f, 0.0f, -0.42f + i * 0.09f, 0.05f, -0.40f + i * 0.09f, 0.085f - i * 0.008f), 0.007f), 0.155f - i * 0.004f, 0xB9D2EC, th = 0.006f, bevel = 0.002f)
                shiny(1f) { dome(-0.40f, 0.185f, 0.024f, 0.028f, 0.115f, 0.018f, 0x2A1D2B, n = 16) }; lit(0.6f) { dome(-0.392f, 0.196f, 0.008f, 0.008f, 0.130f, 0.006f, 0xFFFFFF, n = 8) }; dome(-0.34f, 0.14f, 0.032f, 0.02f, 0.125f, 0.012f, 0xF78FA0, n = 14)
                cut(Cut.stroke(Cut.line(-0.585f, 0.10f, -0.50f, 0.115f, -0.42f, 0.135f, -0.37f, 0.165f), 0.010f), 0.135f, 0x2A4A86, th = 0.008f, bevel = 0.003f) }
            part(-0.16f, 0.09f, 0.17f, anim = { c -> rz = -18f + c.wave(1.2f) * 14f }) { art { cut(Cut.curve(0f, 0.02f, 0.05f, -0.05f, 0.16f, -0.12f, 0.17f, -0.05f, 0.09f, 0.04f), 0f, 0x3F6FB8, 0x5F93D6, th = 0.02f, back = true) } }
            part(0.60f, 0.07f, 0.0f, anim = { c -> rz = 26f * c[tail] + c.wave(0.8f, 1f) * 7f }) { art { cut(Cut.curve(-0.03f, -0.04f, 0.10f, 0.06f, 0.14f, 0.18f, 0.04f, 0.30f, 0.16f, 0.28f, 0.21f, 0.20f, 0.30f, 0.26f, 0.38f, 0.22f, 0.26f, 0.13f, 0.16f, -0.01f, 0.06f, -0.05f), 0.02f, 0x3F6FB8, 0x6FA3E0, th = 0.03f, back = true, bevel = 0.012f) } }
            // le jet : papier bleu clair qui se déroule
            part(-0.20f, 0.35f, 0.03f, anim = { c -> val k = 0.72f + 0.28f * (0.5f + 0.5f * sin(c.time * 2.2f)) + max(0f, c[spout]) * 0.7f; sy = k * c.pop(0.35f); sx = (0.85f + 0.15f * k) * c.pop(0.35f) }) { art { for (q in intArrayOf(-1, 1)) for (i in 0..1) cut(Cut.stroke(Cut.line(0f, 0f, q * 0.015f, 0.16f + i * 0.05f, q * (0.07f + i * 0.05f), 0.25f + i * 0.04f, q * (0.15f + i * 0.05f), 0.20f, q * (0.17f + i * 0.06f), 0.13f), 0.035f, 0.022f), i * 0.012f, 0xA9DDF6, 0xF2FCFF, th = 0.012f, back = true); for (i in 0..4) dome(-0.18f + i * 0.09f, 0.08f + (i % 2) * 0.03f, 0.012f, 0.018f, 0.02f, 0.01f, 0xD6F2FF, n = 10) } }
            touch(spout, -0.24f, 0.18f, 0.34f, 0.20f, 0.14f, sound = Snd.WATER, fx = Fx.DROPS)
        }
    }
    pullTab(tail, 0.66f, 0.50f, 0.15f, 0f, -1f, 0x5AB4E0, Snd.WATER)
    waves(0.06f, 0.09f, 0x4FA9D0, 3.0f, 1.2f, delay = 0.15f)
    stand(-0.36f, 0.22f, delay = 0.3f) { redBoat(h, 0.46f, bell = bell) }
    waves(0.36f, 0.07f, SEA2, 3.6f, 1.4f, delay = 0.2f, phase = 0.5f)
    clouds(0.60f, 0.66f, -0.50f, 0.15f, -0.80f, 0.74f, -0.50f, 0.12f)
}

private fun islands(h: Hero) = spread(Looks.SEA) {
    val warm = poke(); val cold = poke(); val bell = poke()
    paint { sea()(); oval(-0.52f, -0.10f, 0.42f, 0.24f, 0x9BE0E4, false); oval(-0.52f, -0.12f, 0.34f, 0.18f, 0xF4DFA6); oval(0.52f, -0.10f, 0.42f, 0.24f, 0xB9E6F6, false); oval(0.52f, -0.12f, 0.36f, 0.19f, 0xF6FBFF) }
    waves(-0.46f, 0.10f, SEA2, 3f, 0.9f)
    stand(-0.52f, -0.10f, delay = 0.1f) { part(anim = { c -> val b = 1f + 0.018f * c.wave(2.4f) + c[warm] * 0.12f; sx = b; sy = b }) { art { ball(0f, 0f, 0f, 0.30f, 0.10f, 0.14f, 0xE9C982, 0xFBE8B4, 6, 22); palm(-0.10f, 0f, 0.50f); palm(0.10f, 0.02f, 0.36f); for (i in 0..1) flower(-0.18f + i * 0.34f, 0.12f, 0.08f, 0.030f, 0xFF7F9A, 0.06f) }
        touch(warm, 0f, 0.24f, 0.30f, 0.34f, 0.05f, sound = Snd.CHIME, fx = Fx.LEAVES, choice = 0) } ; ring(0) }
    stand(0.52f, -0.10f, delay = 0.2f) { part(anim = { c -> val b = 1f + 0.018f * c.wave(2.4f, 1.6f) + c[cold] * 0.12f; sx = b; sy = b }) { art { ball(0f, 0f, 0f, 0.32f, 0.10f, 0.14f, 0xC9E3F4, 0xFFFFFF, 6, 22); iceberg(0.05f, -0.03f, 0.36f, 0.42f); fir(-0.19f, 0.03f, 0.28f, 0x3F8F86, true); fir(0.22f, 0.05f, 0.21f, 0x3F8F86, true) }
        touch(cold, 0f, 0.22f, 0.32f, 0.32f, 0.05f, sound = Snd.CHIME, fx = Fx.SNOW, choice = 1) }; ring(1) }
    waves(0.12f, 0.07f, 0x55B0D8, 3.4f, 1.2f, delay = 0.15f)
    stand(0f, 0.26f, spine = true, back = true, delay = 0.35f) { redBoat(h, 0.50f, bell = bell) }
    waves(0.44f, 0.055f, SEA2, 4f, 1.4f, delay = 0.2f, phase = 0.5f)
    clouds(0f, 0.70f, -0.50f, 0.17f)
}
/** Flèche qui danse au-dessus d'une chose à choisir. */
internal fun NodeMaker.ring(i: Int, y: Float = 0.62f) = part(0f, y, 0.03f, anim = { c -> val q = c.pop(0.9f + i * 0.25f); this.y += 0.018f * c.wave(3.2f, i * 1.6f); sx = q; sy = q }) { art { lit(0.8f) { shiny(0.7f) { cut(Cut.round(floatArrayOf(-0.062f, 0.02f, 0f, -0.06f, 0.062f, 0.02f, 0.022f, 0.02f, 0.022f, 0.075f, -0.022f, 0.075f, -0.022f, 0.02f), 0.16f), 0f, 0xFFB02E, 0xFFE28A, th = 0.02f, back = true) } } } }

private fun warmIsland(h: Hero) = spread(Looks.DAY) {
    val nut = tab(); val crab = poke(); val palm = poke()
    paint { wash(0x7CD3DE, 0x9FE0E2); ripples(24, 0xFFFFFF, 0.7f, -1f, 1f, -0.64f, -0.3f); oval(0f, 0.18f, 1.05f, 0.56f, 0xFFF3CF); oval(0f, 0.20f, 0.98f, 0.52f, 0xF4DFA6); hatch(0xD9B36A, 0.28f, 160, -0.8f, 0.8f, -0.1f, 0.6f); dots(90, 0xFFFFFF, 0.7f, 0.006f, -0.8f, 0.8f, -0.1f, 0.6f) }
    waves(-0.50f, 0.13f, SEA1, 3f, 0.9f)
    stand(0f, -0.22f, spine = true) { part(-0.12f, 0f, 0f, anim = { c -> rz = c.wave(0.8f) * 1.4f + c[palm] * 5f }) { art { palm(0f, 0f, 0.74f); bush(-0.14f, 0.05f, 0.08f, LEAFY); bush(0.11f, 0.06f, 0.06f, 0x5DAE6B) }; touch(palm, 0.08f, 0.45f, 0.14f, 0.36f, sound = Snd.LEAF, fx = Fx.LEAVES) } }
    // le hamac et le chat qui dort
    stand(-0.44f, 0.08f, delay = 0.25f) { part(anim = { c -> rz = c.wave(1f) * 2.4f }) { art { prism(-0.26f, 0f, 0.018f, 0.014f, 0f, 0.32f, 8, 0x8A5A3A); prism(0.26f, 0f, 0.018f, 0.014f, 0f, 0.32f, 8, 0x8A5A3A) }
        part(0f, 0.02f, 0f) { critter(Kind.CAT, 0f, 0.07f, 0.0f, 0.36f, asleep = true) }; art { cut(Cut.curve(-0.26f, 0.29f, -0.14f, 0.13f, 0f, 0.08f, 0.14f, 0.13f, 0.26f, 0.29f, 0.17f, 0.21f, 0f, 0.185f, -0.17f, 0.21f), 0.09f, 0xE2607A, 0xFFB3C4, th = 0.02f, back = true); for (i in -2..2) cut(Cut.stroke(Cut.line(i * 0.06f - 0.006f, 0.095f + i * i * 0.012f, i * 0.062f, 0.185f + i * i * 0.007f), 0.012f), 0.112f, 0xFFF3DC, th = 0.004f) } } }
    // la noix de coco tombe, roule, s'ouvre
    stand(0.40f, -0.02f, delay = 0.3f) { part(anim = { c -> val u = c[nut]; x = -0.10f + 0.22f * u; y = 0.055f + 0.10f * abs(sin(u * 9.4f)) * (1f - u); rz = -300f * u }) { art { ball(0f, 0f, 0f, 0.055f, 0.055f, 0.055f, 0x7A4A2A, 0xB07A4A, 9, 16); for (i in 0..2) dome(cos(i * 2.1f) * 0.018f, sin(i * 2.1f) * 0.018f, 0.009f, 0.009f, 0.051f, 0.004f, 0x4A2A1A, n = 8) } } }
    pullTab(nut, 0.34f, 0.44f, 0.17f, 1f, 0f, 0xFFC145, Snd.WOOD)
    stand(0.70f, 0.10f, delay = 0.35f) { child(h, 0f, 0f, 0f, 0.44f, ry = -20f) }
    stand(-0.76f, 0.36f, delay = 0.45f) { crab(crab, 0.30f) }
    stand(0.72f, -0.24f, delay = 0.2f) { art { palm(0f, 0f, 0.46f); rock(-0.16f, 0.03f, 0.075f, 0xB9A7A0) } }
    clouds(0.40f, 0.76f, -0.48f, 0.15f, -0.66f, 0.72f, -0.48f, 0.13f)
}
private const val LEAFY = 0x7CC35A
/** Petit crabe : marche de côté, pinces en l'air. */
internal fun NodeMaker.crab(k: Int, s: Float) = part(anim = { c -> x = 0.06f * c.wave(0.9f); y = max(0f, c[k]) * 0.08f }, s = s) {
    touch(k, 0f, 0.2f, 0.42f, 0.32f, 0.1f, sound = Snd.POP, fx = Fx.HEARTS)
    for (q in intArrayOf(-1, 1)) { part(q * 0.24f, 0.22f, 0.02f, anim = { c -> rz = q * (-18f + 14f * c.wave(2.6f, q.toFloat()) - 30f * max(0f, c[k])) }) { art { dome(q * 0.07f, 0.06f, 0.05f, 0.06f, 0f, 0.03f, 0xE2583E); puff(Cut.ccw(Cut.smooth(floatArrayOf(q * 0.05f, 0.10f, q * 0.02f, 0.20f, q * 0.09f, 0.28f, q * 0.09f, 0.19f, q * 0.17f, 0.25f, q * 0.17f, 0.13f))), q * 0.10f, 0.15f, 0f, 0.05f, 0xF0745A, 0xFF9A80) } }
        art { for (i in 0..2) cut(Cut.stroke(Cut.line(q * 0.17f, 0.14f, q * (0.28f + i * 0.02f), 0.13f - i * 0.03f, q * (0.32f + i * 0.02f), 0.0f), 0.032f, 0.016f), 0.02f - i * 0.02f, 0xD9503A, th = 0.02f, back = true) } }
    art { dome(0f, 0.17f, 0.25f, 0.145f, 0f, 0.11f, 0xF0745A, 0xFF9A80); for (q in intArrayOf(-1, 1)) { cut(Cut.stroke(Cut.line(q * 0.08f, 0.26f, q * 0.09f, 0.36f), 0.026f), 0.05f, 0xE2583E, th = 0.02f); dome(q * 0.09f, 0.38f, 0.05f, 0.055f, 0.05f, 0.03f, 0xFFFFFF, n = 16); shiny(1f) { dome(q * 0.085f, 0.38f, 0.026f, 0.032f, 0.075f, 0.014f, 0x2A1D2B, n = 14) }; dome(q * 0.14f, 0.15f, 0.03f, 0.02f, 0.085f, 0.012f, 0xFF8FA0, n = 12) }
        cut(Cut.stroke(Cut.line(-0.05f, 0.17f, 0f, 0.145f, 0.05f, 0.17f), 0.014f), 0.108f, 0x7A2A20, th = 0.006f, bevel = 0.002f) } }

private fun coldIsland(h: Hero) = spread(Looks.SEA) {
    val hat = tab(); val igloo = flap(); val man = poke(); ambient = Fx.SNOW
    paint { wash(0x9CCDEA, 0xBFE2F2); oval(0f, 0.16f, 1.05f, 0.60f, 0xD3EAF7); oval(0f, 0.18f, 0.98f, 0.55f, 0xF7FBFF); hatch(0x9CC4E4, 0.30f, 170, -0.85f, 0.85f, -0.2f, 0.6f); dots(120, 0xFFFFFF, 0.9f, 0.008f) }
    stand(0f, -0.52f, spine = true) { art { iceberg(-0.62f, -0.02f, 0.52f, 0.46f); iceberg(0.60f, -0.02f, 0.60f, 0.54f); iceberg(-0.10f, -0.04f, 0.42f, 0.30f) } }
    stand(-0.60f, -0.16f, delay = 0.15f) { art { ball(0f, 0f, -0.05f, 0.25f, 0.25f, 0.18f, 0xB9D9F0, 0xFFFFFF, 9, 26); for (r in 0..2) for (i in 0..5) { val a = (i + (r % 2) * 0.5f - 2.5f) * 0.42f; val e = 0.18f + r * 0.4f; at(sin(a) * cos(e) * 0.25f, sin(e) * 0.25f, -0.05f + cos(a) * cos(e) * 0.18f, ry = a * 57f, rx = -e * 50f) { cut(Cut.roundRect(-0.043f, -0.036f, 0.043f, 0.036f, 0.010f), -0.004f, 0xD6EAF8, 0xFFFFFF, th = 0.008f) } } }
        part(0f, 0f, 0.13f) { door(igloo, 0f, 0f, 0f, 0.15f, 0.17f, 0x6FA3D8) { critter(Kind.PENGUIN, 0f, 0f, 0f, 0.16f) } } }
    // le bonhomme de neige du pingouin : la languette lui pose son chapeau
    stand(0.10f, -0.04f, delay = 0.25f) { part(anim = { c -> rz = c[man] * 7f }) { art { ball(0f, 0.10f, 0f, 0.135f, 0.125f, 0.12f, 0xCFE4F5, 0xFFFFFF, 12, 24); ball(0f, 0.27f, 0f, 0.10f, 0.095f, 0.09f, 0xDCEBF8, 0xFFFFFF, 12, 24); ball(0f, 0.41f, 0f, 0.078f, 0.075f, 0.07f, 0xE6F1FA, 0xFFFFFF, 12, 22); for (i in 0..2) shiny(0.8f) { dome(0f, 0.22f + i * 0.045f, 0.011f, 0.011f, 0.082f, 0.012f, 0x3B4A8C, n = 10) }
            cut(Cut.curve(-0.09f, 0.33f, 0f, 0.31f, 0.09f, 0.33f, 0.085f, 0.365f, 0f, 0.345f, -0.085f, 0.365f), 0.055f, 0xE2473F, 0xFF7A66, th = 0.03f); for (q in intArrayOf(-1, 1)) tube(floatArrayOf(q * 0.09f, 0.28f, 0f, q * 0.17f, 0.34f, 0.01f, q * 0.22f, 0.40f, 0.0f), 0.009f, 0.006f, 0x8A5A3A) }; touch(man, 0f, 0.24f, 0.15f, 0.26f, 0.1f, sound = Snd.SOFT, fx = Fx.SNOW)
        part(0f, 0.47f, 0f, anim = { c -> y += 0.24f * (1f - c[hat]); rz = -24f * (1f - c[hat]) - 6f; x = 0.10f * (1f - c[hat]) }) { art { prism(0f, 0f, 0.085f, 0.085f, 0f, 0.012f, 18, 0x4A5A9C, 0x6D7FC4); prism(0f, 0f, 0.056f, 0.062f, 0.012f, 0.095f, 18, 0x4A5A9C, 0x7F90D4, soft = true); prism(0f, 0f, 0.060f, 0.061f, 0.014f, 0.032f, 18, 0xFFC94A, soft = true) } } } }
    pullTab(hat, 0.30f, 0.46f, 0.15f, -1f, 0f, 0x6FA3E8)
    stand(0.40f, 0.02f, delay = 0.35f) { critter(Kind.PENGUIN, 0f, 0f, 0f, 0.40f, scarf = 0xFFC145, wave = true) }
    stand(0.76f, 0.16f, delay = 0.4f) { child(h, 0f, 0f, 0f, 0.44f, ry = -20f) }
    stand(-0.34f, -0.30f, delay = 0.3f) { art { fir(0f, 0f, 0.40f, 0x3F8F86, true) } }; stand(-0.90f, 0.10f, delay = 0.4f) { art { fir(0f, 0f, 0.30f, 0x3F8F86, true) } }
}

private fun storm(h: Hero) = spread(Looks.STORM) {
    val light = wheel(); val cloud = poke(); val bell = poke(); ambient = Fx.DROPS
    paint { wash(0x4F7C96, 0x3F6C8C); hatch(0xFFFFFF, 0.10f, 200, tilt = 0f); ripples(60, 0xDCEAF2, 0.5f) }
    waves(-0.46f, 0.18f, 0x3F6F92, 2.4f, 1.6f)
    // le gros nuage gronde
    stand(0f, -0.38f, spine = true) { part(-0.40f, 0.56f, 0f, anim = { c -> x += 0.02f * c.wave(0.7f); val k = 1f + 0.10f * c[cloud]; sx = k; sy = k }) { art { cloudCut(0.05f, 0.0f, -0.05f, 0.40f, 0.20f, 0x8292AE, 3); cloudCut(-0.06f, -0.03f, 0.02f, 0.32f, 0.15f, 0x9CABC4, 5); cloudCut(0.14f, -0.05f, 0.06f, 0.20f, 0.10f, 0xB4C1D6, 7) }; touch(cloud, 0f, 0.05f, 0.40f, 0.17f, 0.08f, sound = Snd.SOFT, fx = Fx.DROPS) }
        // (des fils de pluie en papier)
        for (i in 0..8) part(-0.70f + i * 0.075f, 0.52f, 0f, anim = { c -> rz = 6f * c.wave(1.8f, i * 0.8f) - 6f }) { art { for (d in 0..3) dome(0f, -0.08f - d * 0.09f - (i % 2) * 0.04f, 0.008f, 0.020f, 0f, 0.008f, 0xBFE0F4, n = 10); cut(Cut.stroke(Cut.line(0f, 0f, 0f, -0.40f), 0.0025f), -0.002f, 0xDCEAF2, th = 0.002f, bevel = 0f) } } }
    waves(-0.20f, 0.16f, 0x4A7FA4, 2.5f, 1.8f, delay = 0.1f, phase = 0.4f)
    // le phare et son rayon
    stand(0.64f, -0.16f, delay = 0.15f) { art { rock(-0.10f, 0.02f, 0.17f, 0x6D7A92); rock(0.12f, 0.0f, 0.15f, 0x5F6C86); at(0f, 0.07f, 0f) { lighthouse(0.62f) } }
        part(0f, 0.07f + 0.62f * 0.84f, 0f, anim = { c -> ry = c[light] * 360f + c.time * 16f }) { art { for (q in intArrayOf(0, 1)) at(0f, 0f, 0f, ry = q * 180f) { at(0f, 0f, 0f, rx = -90f) { lit(1.5f) { cut(Cut.poly(0.05f, -0.014f, 0.46f, -0.095f, 0.46f, 0.095f, 0.05f, 0.014f), 0f, 0xFFE9A8, 0xFFF6CF, th = 0.004f, back = true, bevel = 0f) } } } } } }
    wheelOn(light, 0.76f, 0.44f, 0.12f, 0xFFC94A, Snd.CHIME)
    stand(0f, 0.02f, spine = true, y = 0.05f, delay = 0.2f) { part(-0.24f, 0f, 0f) { redBoat(h, 0.60f, 11f, 2f, bell = bell) } }
    waves(0.14f, 0.13f, 0x3F739A, 2.7f, 2f, delay = 0.15f, phase = 0.7f); waves(0.36f, 0.09f, 0x35658C, 3.2f, 2.2f, delay = 0.2f)
}.withLamp(0.64f, 0.60f, 0.0f, 1.1f)

private fun homeHarbour(h: Hero) = spread(Looks.SUNSET) {
    val lid = flap(); val scarf = tab(); val hut = flap(); val moon = poke()
    paint { wash(0xE9A690, 0xE8C294); oval(-0.1f, 0.24f, 1.02f, 0.56f, 0xF3D7A2); oval(-0.1f, 0.26f, 0.96f, 0.52f, 0xE9C78E); hatch(0xB98A58, 0.25f, 180, -0.9f, 0.8f, 0f, 0.6f); ripples(20, 0xFFF1D6, 0.7f, -1f, 1f, -0.64f, -0.34f); way(0xF9E6BE, 0.18f, 0.12f, -0.55f, -0.12f, -0.38f, 0.10f, -0.08f, 0.24f) }
    stand(0f, -0.54f, spine = true) { part(0.30f, 0.16f, 0f, anim = { c -> val k = 1f + 0.02f * c.wave(1f) + c[moon] * 0.1f; sx = k; sy = k }) { art { lit(0.9f) { dome(0f, 0f, 0.17f, 0.17f, 0f, 0.02f, 0xFF7F5A, 0xFFD27A, 34) } }; touch(moon, 0f, 0.03f, 0.18f, 0.16f, sound = Snd.CHIME, fx = Fx.STARS) } }
    waves(-0.42f, 0.13f, 0x8A72B8, 2.8f, 0.8f)
    stand(-0.60f, -0.16f, delay = 0.15f) { art { house(0f, 0f, 0.44f, 0.28f, 0.26f, 0xF6E2C0, 0x5F8FD0, win = false); window(0.12f, 0.17f, 0f, 0.08f, 0.10f); window(-0.15f, 0.17f, 0f, 0.06f, 0.09f); fence(-0.36f, -0.24f, 0.05f, 0.11f); fence(0.24f, 0.36f, 0.05f, 0.11f) }; part(0f) { door(hut, 0f, 0f, 0f, 0.12f, 0.20f, 0xE2607A) } }
    stand(0.68f, -0.14f, delay = 0.2f) { part(anim = { c -> rz = c.wave(0.9f) * 2.4f }) { art { boat(0.50f, HULL, 0xFFF3DC) } } }
    // l'ours et l'enfant, une seule écharpe qui s'étire de l'un à l'autre
    stand(0f, 0.14f, spine = true, back = true, delay = 0.25f) {
        critter(Kind.BEAR, -0.24f, 0f, 0f, 0.50f, scarf = 0xE2473F); child(h, 0.24f, 0f, 0f, 0.47f)
        part(0f, 0.235f, 0.075f, anim = { c -> val u = max(0.06f, c[scarf]); sx = u; sy = 0.4f + 0.6f * u; y += 0.004f * c.wave(1.6f) }) { art { cut(Cut.stroke(Cut.line(-0.22f, 0.02f, -0.11f, -0.035f, 0f, -0.05f, 0.11f, -0.035f, 0.22f, 0.02f), 0.052f), 0f, 0xD93A36, 0xFF7A66, th = 0.018f, back = true); for (i in -3..3) cut(Cut.roundRect(i * 0.06f - 0.009f, -0.075f + i * i * 0.006f, i * 0.06f + 0.009f, -0.022f + i * i * 0.006f, 0.004f), 0.018f, 0xFFF3DC, th = 0.004f) } }
        part(0f, 0f, 0.10f, s = 0.85f) { parcelBox(lid) { part(0f, 0.09f, 0f, anim = { c -> y += 0.09f * c[lid] }) { art { for (i in 0..2) puff(Cut.ellipse(-0.05f + i * 0.05f, 0f, 0.05f, 0.035f, 18), -0.05f + i * 0.05f, 0f, -0.02f + i * 0.015f, 0.04f, 0xD93A36, 0xFF7A66) } } } }
    }
    pullTab(scarf, -0.10f, 0.52f, 0.20f, 1f, 0f, 0xE2607A, Snd.PAPER)
    stand(0.52f, 0.28f, delay = 0.4f) { art { reeds(0f, 0f, 0f, 0.16f, 0.16f, 0x9AAE5A, 6, 3); rock(0.16f, 0f, 0.05f, 0xB9A7A0) } }
    clouds(-0.62f, 0.78f, -0.50f, 0.15f, 0.70f, 0.66f, -0.50f, 0.13f, c = 0xFFE2D2)
}.withLamp(-0.60f, 0.20f, 0.12f, 0.7f)

internal val seaBook = BookDef("sea", 0x2F8FA8, 0x9BE0F0, 0x4FA9D0, listOf(listOf(::harbour), listOf(::bigWaves), listOf(::whale), listOf(::islands), listOf(::warmIsland, ::coldIsland), listOf(::storm), listOf(::homeHarbour)),
    PopSnap.Shot(0.42f, 0.58f, turn = -16f, px = 640) { art { at(0f, -0.10f, -0.16f) { wave(-0.7f, 0.7f, 0.20f, 0f, 0x3C8FBF, 2.4f, 0.3f) } }; part(0f, 0.02f) { art { boat(0.95f, HULL, 0xFFF3DC, true) } }; art { at(0f, -0.10f, 0.14f) { wave(-0.7f, 0.7f, 0.18f, 0f, 0x4FA9D0, 2.6f) }; at(0f, -0.14f, 0.26f) { wave(-0.7f, 0.7f, 0.16f, 0f, 0x6CC0E0, 2.9f, 0.5f) } } })
