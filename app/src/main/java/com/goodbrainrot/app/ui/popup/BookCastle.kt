package com.goodbrainrot.app.ui.popup

import com.goodbrainrot.app.ui.popup.Art.Companion.tint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

// ===========================================================================
// Livre 1 — « Le château sans clé ». L'enfant trouve un château dont la porte est fermée ; la taupe et la grenouille savent où
// chercher ; en haut de la tour ou au fond de la cave, à lui de choisir. Histoire et personnages originaux.
// ===========================================================================

private const val WALL = 0x9FB4F2
private const val ROOF = 0x4B6FE0
private const val LEAF = 0x7CC35A
private const val LEAF2 = 0x5DAE6B

/** Petits nuages qui se déplient au-dessus du fond. */
internal fun SpreadMaker.clouds(vararg at: Float, c: Int = 0xFFFFFF) { for (i in 0 until at.size / 4) { val k = poke(); val x = at[i * 4]; val y = at[i * 4 + 1]
    stand(x, at[i * 4 + 2], delay = 0.5f + i * 0.2f) { art { prism(0f, 0f, 0.0045f, 0.0045f, 0f, y, 5, 0xE9EEF6) }
        part(0f, y, 0f, anim = { t -> this.x = t.wave(0.5f, x * 5f) * 0.015f; rz = t[k] * 12f; sx = t.pop(0.15f + i * 0.12f); sy = sx }) { art { cloudCut(0f, 0f, 0f, at[i * 4 + 3], at[i * 4 + 3] * 0.55f, c, i + 2) }; touch(k, 0f, 0.03f, at[i * 4 + 3], at[i * 4 + 3] * 0.7f, 0.03f, sound = Snd.SOFT, fx = Fx.DROPS) } } } }

/** Le château, monté sur la reliure ; [open] : volet de la grande porte ; [bell] : touche des tours. */
internal fun NodeMaker.castle(bell: Int, door: Int, wall: Int = WALL, roof: Int = ROOF, behind: (NodeMaker.() -> Unit)? = null) {
    val pale = tint(wall, 0xFFD6F4, 0.45f)
    art {
        tower(0.02f, -0.20f, 0.085f, 0.60f, pale, roof, win = floatArrayOf(0.44f, 0.30f), n = 12)
        tower(-0.16f, -0.15f, 0.06f, 0.43f, tint(wall, 0xD9C2FF, 0.5f), tint(roof, 0x7A4FE0, 0.4f), win = floatArrayOf(0.33f))
        tower(0.19f, -0.14f, 0.055f, 0.38f, pale, tint(roof, 0x3FB8E8, 0.4f), win = floatArrayOf(0.29f))
        tower(-0.36f, -0.04f, 0.078f, 0.28f, wall, roof, win = floatArrayOf(0.18f)); tower(0.38f, -0.04f, 0.078f, 0.28f, wall, roof, win = floatArrayOf(0.18f))
        box(-0.30f, 0.30f, 0f, 0.27f, -0.24f, -0.10f, tint(wall, 0x2A2A6A, 0.25f), pale)
        for (i in 0..7) if (i % 2 == 0) box(-0.30f + i * 0.0806f, -0.30f + (i + 1) * 0.0806f, 0.27f, 0.305f, -0.115f, -0.10f, pale, tint(pale, 0xFFFFFF, 0.4f))
        window(-0.17f, 0.20f, -0.10f, 0.05f, 0.075f); window(0.17f, 0.20f, -0.10f, 0.05f, 0.075f)
        wall(-0.33f, -0.115f, 0.165f, 0.0f, 0.035f, wall); wall(0.115f, 0.33f, 0.165f, 0.0f, 0.035f, wall)
        // corps de garde
        box(-0.115f, 0.115f, 0f, 0.235f, -0.07f, 0.03f, tint(wall, 0x2A2A6A, 0.15f), tint(wall, 0xFFFFFF, 0.12f))
        cut(Cut.arch(-0.125f, 0f, 0.125f, 0.30f), 0.03f, tint(wall, 0x2A2A6A, 0.05f), tint(wall, 0xFFFFFF, 0.25f), th = 0.02f)
        lit(1f) { dome(0f, 0.245f, 0.03f, 0.03f, 0.048f, 0.012f, WINDOW, 0xFFF3C0, 20) }
        tower(-0.125f, 0.02f, 0.042f, 0.25f, tint(wall, 0xFFFFFF, 0.15f), roof, win = floatArrayOf(0.17f), n = 8); tower(0.125f, 0.02f, 0.042f, 0.25f, tint(wall, 0xFFFFFF, 0.15f), roof, win = floatArrayOf(0.17f), n = 8)
    }
    part(0f, 0f, 0.05f) { door(door, 0f, 0f, 0f, 0.125f, 0.185f, 0xB4764A, sound = Snd.WOOD, behind = behind) }
    // fanions
    for ((i, f) in listOf(floatArrayOf(0.02f, 0.90f, -0.20f), floatArrayOf(-0.36f, 0.54f, -0.04f), floatArrayOf(0.38f, 0.54f, -0.04f)).withIndex())
        part(f[0], f[1], f[2], anim = { c -> ry = c.wave(2.6f, i * 2f) * 28f + c[bell] * 50f }) { art { prism(0f, 0f, 0.003f, 0.003f, -0.02f, 0.075f, 5, 0x8A5A3A); cut(Cut.poly(0f, 0.03f, 0.075f, 0.05f, 0f, 0.073f), 0f, 0xFF6F61, 0xFFA07A, th = 0.004f, back = true) } }
    touch(bell, 0.02f, 0.62f, 0.1f, 0.26f, -0.12f, sound = Snd.BELL, fx = Fx.CONFETTI)
}

internal fun meadow(far: Int = 0xA9D98A, near: Int = 0x86C46A): Paper.() -> Unit = { wash(far, near); hatch(0x4E9A4B, 0.16f, 420); hatch(0xF4F7B0, 0.22f, 200); grass(120, 0x4C9148) }

private fun hill(h: Hero) = spread(Looks.DAY) {
    val mill = wheel(); val sheep = tab(); val bell = poke()
    paint { meadow()(); way(0xF1DDA8, 0.17f, 0.05f, -0.62f, 0.62f, -0.40f, 0.30f, -0.05f, 0.18f, 0.12f, -0.12f, 0.02f, -0.40f, 0.10f, -0.62f); oval(0.62f, 0.36f, 0.24f, 0.13f, 0x9AD6EE); ripples(6, 0xFFFFFF, 0.7f, 0.46f, 0.76f, 0.29f, 0.43f)
        flowers(46, intArrayOf(0xFF8FA8, 0xFFFFFF, 0xFFD94F, 0xB79BF0), -0.95f, 0.95f, -0.1f, 0.6f) }
    stand(0f, -0.50f, spine = true) { art { hill(-0.95f, 0.95f, 0.44f, -0.03f, 0x8FD0B4, 3, 1.1f); hill(-0.85f, 0.9f, 0.31f, 0.02f, 0xA9DB7C, 8, 1.4f) }
        // le château au loin
        part(0.10f, 0.24f, -0.01f, s = 0.36f) { art { tower(0f, 0f, 0.09f, 0.5f, 0xB9C8F6, ROOF, win = floatArrayOf(0.35f)); tower(-0.2f, 0f, 0.075f, 0.34f, 0xC9D3FA, ROOF); tower(0.2f, 0f, 0.075f, 0.34f, 0xC9D3FA, ROOF); wall(-0.16f, 0.16f, 0.2f, 0.05f, 0.05f, 0xB9C8F6) }; touch(bell, 0f, 0.4f, 0.3f, 0.45f, sound = Snd.BELL, fx = Fx.STARS) } }
    // le moulin, ses ailes tournent avec la roue
    stand(0.60f, -0.22f, delay = 0.2f) {
        art { prism(0f, 0f, 0.125f, 0.082f, 0f, 0.40f, 10, 0xE8D2B0, 0xFFF4DC); prism(0f, 0f, 0.105f, 0.002f, 0.40f, 0.55f, 10, 0xC9573F, 0xF08A64, cap = false); window(0f, 0.27f, 0.095f, 0.045f, 0.065f); cut(Cut.arch(-0.04f, 0f, 0.04f, 0.12f), 0.118f, 0x9A5A3A, 0xC07A50, th = 0.012f) }
        part(0f, 0.41f, 0.125f, anim = { c -> rz = -c[mill] * 360f - c.time * 14f }) { art { for (q in 0..3) at(0f, 0f, 0f, rz = q * 90f) { cut(Cut.poly(-0.006f, 0f, 0.006f, 0f, 0.006f, 0.29f, -0.006f, 0.29f), 0f, 0x8A5A3A, th = 0.01f); cut(Cut.roundRect(0.008f, 0.07f, 0.075f, 0.285f, 0.012f), 0.002f, 0xFFF3DC, 0xFFFFFF, th = 0.008f); for (r in 0..3) cut(Cut.poly(0.008f, 0.10f + r * 0.05f, 0.075f, 0.10f + r * 0.05f, 0.075f, 0.106f + r * 0.05f, 0.008f, 0.106f + r * 0.05f), 0.009f, 0xE58F72, th = 0.003f, bevel = 0f) }
            shiny(1f) { dome(0f, 0f, 0.022f, 0.022f, 0.01f, 0.014f, GOLD, 0xFFF0B0, 14) } } } }
    wheelOn(mill, 0.80f, 0.12f, 0.115f)
    stand(-0.72f, -0.20f, delay = 0.35f) { art { tree(0f, 0f, 0.48f, LEAF); bush(0.19f, 0.06f, 0.075f, LEAF2) } }
    stand(0.30f, -0.30f, delay = 0.5f) { art { tree(0f, 0f, 0.30f, LEAF2) } }
    // la languette fait sortir le mouton du buisson
    stand(-0.80f, 0.20f, delay = 0.3f, back = true) { part(0f, 0f, -0.05f, anim = { c -> x = 0.02f + 0.19f * c[sheep]; y = 0.03f * abs(sin(c[sheep] * 9.4f)) }) { critter(Kind.SHEEP, 0f, 0f, 0f, 0.27f) }; art { bush(0f, 0.05f, 0.13f, LEAF) } }
    pullTab(sheep, -0.80f, 0.42f, 0.15f, 1f, 0f)
    stand(-0.28f, 0.16f, delay = 0.45f) { child(h, 0f, 0f, 0f, 0.42f, wave = true) }
    clouds(-0.45f, 0.72f, -0.42f, 0.15f, 0.42f, 0.80f, -0.46f, 0.12f)
}

private fun gate(h: Hero) = spread(Looks.DAY) {
    val bell = poke(); val door = poke(); val bird = tab()
    paint { meadow(0xB4DE94, 0x8CCB70)(); way(0xF6E4B4, 0.30f, 0.16f, 0f, 0.70f, 0.03f, 0.35f, 0f, 0.02f); flowers(40, intArrayOf(0xFF8FA8, 0xFFFFFF, 0xFFD94F), -0.95f, -0.2f, 0.0f, 0.6f); flowers(40, intArrayOf(0xFF8FA8, 0xFFFFFF, 0xB79BF0), 0.2f, 0.95f, 0.0f, 0.6f) }
    stand(0f, -0.12f, spine = true) {
        castle(bell, -1)
        // la porte résiste : elle tremble quand on frappe
        part(0f, 0f, 0.064f, anim = { c -> rz = c[door] * 1.5f; x = c[door] * 0.006f }) { art { shiny(1f) { dome(0f, 0.085f, 0.022f, 0.026f, 0.012f, 0.012f, GOLD, 0xFFF0B0, 16) }; cut(Cut.poly(-0.004f, 0.078f, 0.004f, 0.078f, 0.003f, 0.094f, -0.003f, 0.094f), 0.022f, 0x4A2F2A, th = 0.003f, bevel = 0f) }; touch(door, 0f, 0.09f, 0.08f, 0.1f, sound = Snd.WOOD, fx = Fx.NONE) }
    }
    stand(-0.74f, -0.28f, delay = 0.25f) { art { tree(0f, 0f, 0.44f, LEAF2); tree(0.22f, -0.08f, 0.33f, LEAF) } }
    stand(0.76f, -0.28f, delay = 0.3f) { art { tree(0f, 0f, 0.46f, LEAF); tree(-0.20f, -0.08f, 0.32f, LEAF2) } }
    stand(-0.62f, 0.10f, delay = 0.45f) { art { bush(0f, 0f, 0.08f, LEAF); bush(0.17f, 0.03f, 0.055f, LEAF2) } }
    stand(0.56f, 0.10f, delay = 0.45f) { art { bush(0f, 0f, 0.085f, LEAF2) } }
    stand(0.30f, 0.30f, delay = 0.5f) { child(h, 0f, 0f, 0f, 0.38f, ry = -14f) }
    // le canard passe sur la douve quand on tire
    stand(-0.50f, 0.34f, delay = 0.4f) { part(anim = { c -> x = -0.16f + 0.40f * c[bird]; y = 0.02f + abs(sin(c[bird] * 12f)) * 0.03f }) { critter(Kind.DUCK, 0f, 0f, 0f, 0.25f, sound = Snd.BUBBLE) } }
    pullTab(bird, -0.55f, 0.52f, 0.17f, 1f, 0f, 0x5AB4E0)
    clouds(-0.62f, 0.76f, -0.40f, 0.15f, 0.66f, 0.70f, -0.42f, 0.13f)
}

private fun garden(h: Hero) = spread(Looks.GARDEN) {
    val up = tab(); val can = poke(); val fl = List(3) { poke() }; val hut = flap()
    paint { meadow(0xB9DE8E, 0x93C968)(); for (r in 0..2) { patch(Cut.roundRect(0.18f, -0.02f + r * 0.19f, 0.92f, 0.10f + r * 0.19f, 0.05f), 0xA9714A); hatch(0x6E4128, 0.35f, 60, 0.2f, 0.9f, r * 0.19f, 0.08f + r * 0.19f, 0.07f, 0f) }; flowers(30, intArrayOf(0xFFFFFF, 0xFFD94F), -0.95f, -0.05f, 0.05f, 0.6f) }
    stand(0f, -0.48f, spine = true) { art { hill(-0.92f, 0.92f, 0.30f, -0.02f, 0x9AD48A, 12, 1.2f) }
        part(0f, 0f, 0.05f) { art { fence(-0.86f, 0.86f, 0f, 0.17f) } } }
    stand(-0.60f, -0.28f, delay = 0.2f) { art { house(0f, 0f, 0.42f, 0.24f, 0.24f, 0xFFF0D2, 0xE8745C, win = true) }; part(-0.0f, 0f, 0.0f) { door(hut, 0f, 0f, 0f, 0.09f, 0.17f, 0x5FB0C9) } }
    // carottes et choux
    for (r in 0..1) for (i in 0..2) { val k = if (r == 0) fl[i] else -1; stand(0.32f + i * 0.23f, 0.05f + r * 0.19f, delay = 0.35f + i * 0.1f) { part(anim = { c -> y = max(0f, if (k >= 0) c[k] else 0f) * 0.10f; rz = c.wave(1.5f, i * 2f) * 4f }) {
        art { if ((i + r) % 2 == 0) { ball(0f, 0.045f, 0f, 0.06f, 0.055f, 0.055f, 0x7CBF5A, 0xCDEB9A, 8, 16, 0.12f, 6) } else { ball(0f, 0.03f, 0f, 0.035f, 0.05f, 0.032f, 0xF08A32, 0xFFAF5A, 7, 12); for (q in -1..1) cut(Cut.curve(q * 0.012f, 0.06f, q * 0.05f + 0.012f, 0.11f, q * 0.055f, 0.16f, q * 0.05f - 0.015f, 0.11f), q * 0.006f, 0x5DAE55, 0x9BD36B, th = 0.005f) } }
        if (k >= 0) touch(k, 0f, 0.07f, 0.07f, 0.09f, sound = Snd.LEAF, fx = Fx.LEAVES) } } }
    // la taupe sort de son trou quand on tire
    stand(-0.24f, 0.22f, delay = 0.35f) { part(0f, 0f, -0.02f, anim = { c -> y = -0.13f + 0.17f * c[up]; sy = 0.4f + 0.6f * c[up]; sx = 1f }) { critter(Kind.MOLE, 0f, 0f, 0f, 0.40f, scarf = 0xFFC145) }
        art { ball(0f, 0.0f, 0.05f, 0.19f, 0.085f, 0.075f, 0x7E5034, 0xB67C52, 7, 20, 0.08f, 9) } }
    pullTab(up, -0.24f, 0.46f, 0.12f, -1f, 0f, 0xB48CF0)
    stand(0.14f, 0.44f, delay = 0.5f) { child(h, 0f, 0f, 0f, 0.38f, ry = -18f) }
    stand(0.62f, -0.24f, delay = 0.3f) { art { tree(0.12f, 0f, 0.42f, LEAF) } ; part(-0.14f, 0f, 0.06f, anim = { c -> rz = c[can] * -30f }) { art { shiny(0.6f) { prism(0f, 0f, 0.05f, 0.043f, 0f, 0.085f, 14, 0x3F9AC9, 0x7CC8E8, soft = true) }; tube(floatArrayOf(0.04f, 0.02f, 0f, 0.08f, 0.06f, 0f, 0.105f, 0.10f, 0f), 0.011f, 0.009f, 0x5AB4E0); tube(floatArrayOf(-0.045f, 0.075f, 0f, -0.095f, 0.07f, 0f, -0.09f, 0.03f, 0f, -0.045f, 0.02f, 0f), 0.007f, 0.007f, 0x3F9AC9) }; touch(can, 0f, 0.05f, 0.1f, 0.08f, sound = Snd.WATER, fx = Fx.DROPS) } }
    clouds(0.20f, 0.66f, -0.44f, 0.13f)
}

private fun pond(h: Hero) = spread(Looks.GARDEN) {
    val spin = wheel(); val fish = tab(); val reed = poke()
    paint { meadow(0xA9D98A, 0x8CCB70)(); oval(0f, 0.04f, 0.80f, 0.46f, 0xE9DDA8); oval(0f, 0.04f, 0.74f, 0.41f, 0x6EC3E0); oval(-0.05f, 0f, 0.55f, 0.27f, 0x86D2EA, false); ripples(26, 0xFFFFFF, 0.7f, -0.6f, 0.6f, -0.22f, 0.32f); flowers(22, intArrayOf(0xFFFFFF, 0xFFD94F), -0.95f, 0.95f, 0.50f, 0.62f) }
    stand(0f, -0.50f, spine = true) { art { hill(-0.95f, 0.95f, 0.34f, -0.03f, 0x8FD0B4, 21, 1.1f); hill(-0.92f, 0.92f, 0.22f, 0.02f, 0xA9DB7C, 14, 1.6f) } }
    // la grenouille danse sur son nénuphar : la roue la fait tourner
    stand(-0.30f, -0.02f, delay = 0.15f) { part(anim = { c -> ry = c[spin] * 360f; y = 0.006f * c.wave(1.2f) }) {
        art { prism(0f, 0f, 0.17f, 0.18f, 0f, 0.016f, 22, 0x4B9E55, 0x7CC863); for (i in 0..5) at(0f, 0.017f, 0f, ry = i * 60f) { box(-0.002f, 0.002f, 0f, 0.002f, 0f, 0.16f, 0x5BAE58) } }
        critter(Kind.FROG, 0f, 0.016f, 0f, 0.36f, sound = Snd.BUBBLE)
        part(0.12f, 0.016f, 0.09f) { art { for (i in 0..7) at(0f, 0f, 0f, ry = i * 45f, rx = 0f) { at(0f, 0.004f, 0f, rx = -42f) { cut(Cut.curve(-0.016f, 0f, 0f, -0.004f, 0.016f, 0f, 0.012f, 0.045f, 0f, 0.062f, -0.012f, 0.045f), 0f, 0xF59AB8, 0xFFE3EC, th = 0.004f, back = true) } }; ball(0f, 0.022f, 0f, 0.013f, 0.013f, 0.013f, GOLD, 0xFFF0B0, 6, 10) } }
    } }
    wheelOn(spin, -0.80f, 0.42f, 0.115f, 0x7FD27A)
    // trois poissons sautent hors de l'eau quand on tire
    stand(0.30f, 0.06f, delay = 0.3f) { for (i in 0..2) part(-0.17f + i * 0.17f, 0f, 0.02f * i, anim = { c -> val u = clamp01(c[fish] * 1.7f - i * 0.35f); val b = c.wave(1.6f, i * 1.4f); y = -0.03f + sin(u * PIF) * 0.26f + 0.012f * b; rz = lerp(38f, -52f, u) * smooth(0f, 0.15f, u) + 6f * b; x += (u - 0.5f) * 0.08f }) {
        art { fish(0.17f, intArrayOf(0xFF8A5C, 0xFFC94A, 0xE87BA8)[i]) } } }
    pullTab(fish, 0.44f, 0.52f, 0.17f, 1f, 0f, 0x5AB4E0, Snd.WATER)
    stand(-0.80f, -0.10f, delay = 0.35f) { part(anim = { c -> rz = c.wave(1.1f) * 1.6f + c[reed] * 8f }) { art { reeds(0f, 0f, 0f, 0.24f, 0.40f, 0x6DB45A, 9, 4); for (i in 0..2) { cut(Cut.stroke(Cut.line(-0.07f + i * 0.07f, 0f, -0.06f + i * 0.07f, 0.34f + i * 0.04f), 0.008f), 0.02f, 0x6DA04E, th = 0.006f); dome(-0.06f + i * 0.07f, 0.36f + i * 0.04f, 0.015f, 0.05f, 0.02f, 0.015f, 0x8A5A3A, n = 12) } }; touch(reed, 0f, 0.2f, 0.13f, 0.22f, sound = Snd.LEAF, fx = Fx.LEAVES) } }
    stand(0.80f, -0.16f, delay = 0.3f) { art { tree(0f, 0f, 0.46f, LEAF2); reeds(-0.16f, 0f, 0.05f, 0.14f, 0.2f, 0x7CC35A, 5, 9) } }
    stand(0.76f, 0.20f, delay = 0.45f) { child(h, 0f, 0f, 0f, 0.40f, ry = -16f) }
    clouds(0.34f, 0.60f, -0.44f, 0.13f)
}

/** Poisson de côté, tourné vers la droite, longueur [s]. */
internal fun Art.fish(s: Float, c: Int) { puff(Cut.curve(-0.34f * s, 0f, -0.1f * s, 0.24f * s, 0.28f * s, 0.2f * s, 0.5f * s, 0f, 0.28f * s, -0.2f * s, -0.1f * s, -0.22f * s), 0.06f * s, 0f, 0f, 0.11f * s, c, tint(c, 0xFFFFFF, 0.35f))
    cut(Cut.round(floatArrayOf(-0.26f * s, 0f, -0.6f * s, 0.24f * s, -0.5f * s, 0f, -0.6f * s, -0.24f * s), 0.2f), 0f, tint(c, 0, 0.1f), tint(c, 0xFFFFFF, 0.2f), th = 0.012f, back = true)
    cut(Cut.round(floatArrayOf(-0.1f * s, 0.16f * s, 0.2f * s, 0.16f * s, 0f, 0.36f * s), 0.2f), -0.004f, tint(c, 0, 0.1f), th = 0.01f, back = true); shiny(1f) { dome(0.29f * s, 0.05f * s, 0.045f * s, 0.05f * s, 0.085f * s, 0.02f * s, 0x2A1D2B, n = 12) } }

private fun twoDoors(h: Hero) = spread(Looks.SUNSET) {
    val up = flap(); val down = flap(); val lamp = List(2) { poke() }
    paint { wash(0xC9B1DA, 0xE3B49C); for (r in 0..4) for (i in 0..7) patch(Cut.roundRect(-1.0f + i * 0.26f + (r % 2) * 0.13f - 0.13f, -0.62f + r * 0.26f, -0.77f + i * 0.26f + (r % 2) * 0.13f - 0.13f, -0.39f + r * 0.26f, 0.03f), if ((i + r) % 3 == 0) 0xD9A6B4 else 0xCFA0C2); hatch(0xFFFFFF, 0.10f, 200) }
    stand(0f, -0.22f, spine = true) {
        art { wall(-0.90f, 0.90f, 0.50f, -0.02f, 0.06f, 0xA99AE0); tower(0f, 0f, 0.075f, 0.52f, 0xBDB0EE, 0x6A4FC0, win = floatArrayOf(0.36f)) }
        // en haut : trois marches et une flèche en étoile ; en bas : quelques marches qui plongent
        part(-0.45f, 0f, 0.0f) { art { for (i in 0..2) box(-0.16f + i * 0.012f, 0.16f - i * 0.012f, i * 0.035f, (i + 1) * 0.035f, 0f, 0.12f - i * 0.035f, 0xCDBEF2, 0xE9E0FF) }
            door(up, 0f, 0.105f, 0.0f, 0.19f, 0.27f, 0xF28A5C, 0x6E5BC0, choice = 0) { art { for (i in 0..5) cut(Cut.poly(-0.08f + i * 0.012f, 0.02f + i * 0.034f, 0.08f - i * 0.004f, 0.02f + i * 0.034f, 0.08f - i * 0.004f, 0.05f + i * 0.034f, -0.08f + i * 0.012f, 0.05f + i * 0.034f), i * -0.0001f, if (i % 2 == 0) 0xFFD98A else 0xF2B866, th = 0.002f, bevel = 0f) } }
            part(0f, 0.445f, 0.01f, anim = { c -> y += 0.012f * c.wave(2.4f); sx = 1f + 0.08f * c.wave(2.4f); sy = sx }) { art { lit(0.9f) { shiny(0.6f) { cut(Cut.round(floatArrayOf(-0.055f, -0.01f, 0.055f, -0.01f, 0f, 0.06f), 0.2f), 0f, 0xFFC94A, 0xFFF0B0, th = 0.016f); cut(Cut.roundRect(-0.018f, -0.05f, 0.018f, 0f, 0.006f), 0f, 0xFFC94A, th = 0.016f) } } } } }
        part(0.45f, 0f, 0.0f) { door(down, 0f, 0.0f, 0.0f, 0.21f, 0.27f, 0x4FB2C6, 0x3A3468, choice = 1) { art { for (i in 0..5) cut(Cut.poly(-0.085f + i * 0.007f, 0.155f - i * 0.026f, 0.085f - i * 0.007f, 0.155f - i * 0.026f, 0.085f - i * 0.007f, 0.18f - i * 0.026f, -0.085f + i * 0.007f, 0.18f - i * 0.026f), i * 0.0003f, if (i % 2 == 0) 0x8E9CE0 else 0x6D79C4, th = 0.002f, bevel = 0f) } }
            part(0f, 0.375f, 0.01f, anim = { c -> y += 0.012f * c.wave(2.4f, 2f); sx = 1f + 0.08f * c.wave(2.4f, 2f); sy = sx }) { art { lit(0.9f) { shiny(0.6f) { cut(Cut.round(floatArrayOf(-0.055f, 0.01f, 0f, -0.06f, 0.055f, 0.01f), 0.2f), 0f, 0x9FE8F4, th = 0.016f); cut(Cut.roundRect(-0.018f, 0f, 0.018f, 0.05f, 0.006f), 0f, 0xC9F6FA, th = 0.016f) } } } } }
        // deux lanternes au mur
        for (i in 0..1) part(-0.20f + i * 0.40f, 0.25f, 0.02f, anim = { c -> rz = c.wave(1.3f, i * 2f) * 4f + c[lamp[i]] * 26f }) { art { at(0f, -0.13f, 0.03f) { lanternArt(0.5f) } }; touch(lamp[i], 0f, -0.08f, 0.06f, 0.1f, 0.04f, sound = Snd.CHIME, fx = Fx.STARS) }
    }
    stand(0f, 0.22f, spine = true, back = true, delay = 0.3f) { child(h, 0f, 0f, 0f, 0.40f) }
    stand(-0.84f, 0.12f, delay = 0.3f) { art { at(0f, 0f, 0f) { prism(0f, 0f, 0.07f, 0.09f, 0f, 0.12f, 12, 0xC9705A, 0xE89478, soft = true) }; bush(-0.02f, 0f, 0.0f + 0.075f, LEAF2); flower(-0.03f, 0.2f, 0.03f, 0.035f, 0xFF8FA8, 0.08f); flower(0.05f, 0.18f, 0.04f, 0.03f, 0xFFFFFF, 0.06f) } }
    stand(0.84f, 0.12f, delay = 0.35f) { art { prism(0f, 0f, 0.07f, 0.09f, 0f, 0.12f, 12, 0x5A8FC9, 0x8FBCE8, soft = true); bush(-0.02f, 0f, 0.075f, LEAF); flower(0.0f, 0.2f, 0.03f, 0.035f, 0xFFC94A, 0.08f) } }
}

/** Grande clé dorée, anneau en haut, longueur [s]. */
internal fun Art.keyArt(s: Float) = shiny(1f) {
    val p = FloatArray(40) { val a = (it / 2) * 2f * PIF / 19f; if (it % 2 == 0) 0.17f * s * kotlin.math.cos(a) else 0.72f * s + 0.17f * s * sin(a) }
    cut(Cut.stroke(p, 0.085f * s), 0f, 0xEFA62A, 0xFFE28A, th = 0.045f * s, back = true); cut(Cut.roundRect(-0.045f * s, 0f, 0.045f * s, 0.56f * s, 0.02f * s), 0f, 0xE79A1C, 0xFFD25A, th = 0.045f * s, back = true)
    cut(Cut.roundRect(0.03f * s, 0.02f * s, 0.20f * s, 0.10f * s, 0.02f * s), 0f, 0xE79A1C, 0xFFD25A, th = 0.045f * s, back = true); cut(Cut.roundRect(0.03f * s, 0.17f * s, 0.16f * s, 0.25f * s, 0.02f * s), 0f, 0xE79A1C, 0xFFD25A, th = 0.045f * s, back = true)
}

private fun towerTop(h: Hero) = spread(Looks.SUNSET) {
    val rock = wheel(); val key = tab(); val flag = poke()
    paint { wash(0xF2B28C, 0xE58FA0); hatch(0xFFFFFF, 0.14f, 240); for (i in 0..8) patch(Cut.cloud(-0.9f + i * 0.23f, -0.30f + (i % 3) * 0.32f, 0.16f, 0.08f, 5, i + 1), if (i % 2 == 0) 0xFFD9C4 else 0xFFE9D8) }
    stand(0f, -0.46f, spine = true) { art { hill(-0.95f, 0.95f, 0.20f, -0.03f, 0xB79AD0, 5, 1.4f); hill(-0.9f, 0.9f, 0.12f, 0.02f, 0xD3A3C4, 8, 1.9f) }
        part(-0.62f, 0.52f, 0f) { art { lit(1.1f) { dome(0f, 0f, 0.10f, 0.10f, 0f, 0.03f, 0xFF9A4A, 0xFFE08A) } } } }
    // la plate-forme de la tour, le nid qui se balance au bout de sa clé
    stand(0f, -0.06f, spine = true) {
        art { prism(0f, 0f, 0.36f, 0.40f, 0f, 0.13f, 16, 0x9F95E6, 0xC9C0FA); prism(0f, 0f, 0.42f, 0.42f, 0.13f, 0.17f, 16, 0xDCD5FF)
            for (i in 0..15) if (i % 2 == 0 && i !in intArrayOf(0, 16)) at(0f, 0.17f, 0f, ry = i * 22.5f + 11f) { box(-0.055f, 0.055f, 0f, 0.075f, 0.355f, 0.40f, 0xB9AFF4, 0xEAE5FF) } }
        part(0.0f, 0.17f, -0.02f) {
            part(-0.10f, 0.02f, 0f, anim = { c -> rz = sin(c[rock] * 12.6f) * 13f + c.wave(1.1f) * 3f; x += rz * -0.0012f }) {
                art { ball(0f, 0.045f, 0f, 0.17f, 0.085f, 0.15f, 0x9A6B42, 0xD9A866, 7, 22, 0.12f, 11); ball(0f, 0.10f, 0f, 0.13f, 0.03f, 0.11f, 0x7A5030, 0x8E6038, 5, 18); for (i in 0..8) at(0f, 0.06f, 0f, ry = i * 41f) { cut(Cut.stroke(Cut.line(-0.07f, 0.01f, 0.02f, 0.03f, 0.09f, 0.0f + (i % 3) * 0.012f), 0.009f), 0.155f, if (i % 2 == 0) 0xE9C58A else 0x7E5534, th = 0.006f) } }
                critter(Kind.OWL, 0f, 0.07f, 0f, 0.36f); for (i in 0..1) critter(Kind.OWL, -0.115f + i * 0.23f, 0.085f, 0.055f, 0.17f)
            }
            part(0.16f, 0.0f, 0.10f, anim = { c -> x += 0.05f * c[key]; y = 0.01f + 0.14f * c[key]; rz = lerp(58f, 0f, c[key]) + sin(c[rock] * 12.6f) * 7f * (1f - c[key]) }) { art { keyArt(0.25f) } }
        }
        part(0.33f, 0.17f, -0.12f, anim = { c -> ry = c.wave(2.4f) * 20f + c[flag] * 60f }) { art { prism(0f, 0f, 0.008f, 0.007f, 0f, 0.44f, 6, 0x8A5A3A); cut(Cut.curve(0.01f, 0.30f, 0.12f, 0.32f, 0.22f, 0.29f, 0.19f, 0.355f, 0.22f, 0.42f, 0.12f, 0.44f, 0.01f, 0.42f), 0f, 0xFF6F61, 0xFFA07A, th = 0.006f, back = true) }; touch(flag, 0.1f, 0.36f, 0.13f, 0.1f, sound = Snd.LEAF, fx = Fx.CONFETTI) }
    }
    stand(0.58f, 0.18f, delay = 0.35f) { art { for (i in 0..3) box(-0.17f + i * 0.02f, 0.17f - i * 0.02f, i * 0.035f, (i + 1) * 0.035f, -0.12f, 0.06f - i * 0.04f, 0xAFA5EE, 0xDCD5FF) }; child(h, 0f, 0.14f, -0.06f, 0.40f, ry = -20f, wave = true) }
    wheelOn(rock, -0.62f, 0.34f, 0.12f, 0xFFB84A); pullTab(key, 0.16f, 0.50f, 0.13f, 1f, 0f, 0xB48CF0, Snd.CHIME)
    clouds(-0.72f, 0.30f, -0.30f, 0.15f, 0.74f, 0.62f, -0.40f, 0.13f, 0.30f, 0.86f, -0.44f, 0.11f, c = 0xFFF1E6)
}

private fun cellar(h: Hero) = spread(Looks.DUSK) {
    val cut = tab(); val barrel = List(2) { poke() }; val lamp = poke()
    paint { wash(0x6E6AA6, 0x8E7FB0); for (r in 0..4) for (i in 0..8) patch(Cut.roundRect(-1.05f + i * 0.24f + (r % 2) * 0.1f, -0.62f + r * 0.26f, -0.84f + i * 0.24f + (r % 2) * 0.1f, -0.39f + r * 0.26f, 0.05f), if ((i * 3 + r) % 4 == 0) 0x8A83BE else 0x7A74B0); oval(0f, 0.12f, 0.46f, 0.28f, 0xD98A74); oval(0f, 0.12f, 0.38f, 0.22f, 0xEBB08E) }
    stand(0f, -0.40f, spine = true) { art {
        wall(-0.92f, 0.92f, 0.52f, -0.05f, 0.05f, 0x7F79C0)
        for (q in -1..1) { cut(Cut.arch(q * 0.56f - 0.24f, 0f, q * 0.56f + 0.24f, 0.46f), -0.04f, 0xA8A0E0, 0xC6BEF4, th = 0.014f); cut(Cut.arch(q * 0.56f - 0.20f, 0f, q * 0.56f + 0.20f, 0.42f), -0.025f, 0x4A4486, 0x635CA6, th = 0.008f) } }
        // les fromages sur leurs planches
        for (q in intArrayOf(-1, 1)) part(q * 0.56f, 0f, 0.02f) { art { for (r in 0..1) { box(-0.18f, 0.18f, 0.12f + r * 0.14f, 0.135f + r * 0.14f, -0.03f, 0.05f, 0x9A6440, 0xC58A58); for (i in 0..2) at(-0.11f + i * 0.11f, 0.135f + r * 0.14f, 0.01f) { prism(0f, 0f, 0.046f, 0.046f, 0f, 0.05f + 0.012f * ((i + r) % 2), 14, if ((i + r) % 2 == 0) 0xF2B441 else 0xE8735C, if ((i + r) % 2 == 0) 0xFFDD7A else 0xFFA48C, soft = true) } } } } }
    // la table, la souris et le grand fromage ; tirer la languette coupe une part
    stand(0f, -0.04f, spine = true, delay = 0.1f) {
        art { box(-0.27f, 0.27f, 0.15f, 0.18f, -0.12f, 0.12f, 0xB4764A, 0xDDA26C); for (q in intArrayOf(-1, 1)) for (z in intArrayOf(-1, 1)) box(q * 0.22f - 0.018f, q * 0.22f + 0.018f, 0f, 0.15f, z * 0.09f - 0.018f, z * 0.09f + 0.018f, 0x8E5A38); at(0f, 0.18f, 0.02f) { prism(-0.02f, 0f, 0.13f, 0.13f, 0f, 0.012f, 22, 0xFFF6E8); prism(-0.05f, 0f, 0.095f, 0.095f, 0.012f, 0.085f, 24, 0xEFA62A, 0xFFDB6E, soft = true); shiny(0f) { for (i in 0..5) at(-0.05f, 0.05f, 0f, ry = -60f + i * 26f) { dome(0f, (i % 3 - 1) * 0.018f, 0.012f, 0.011f, 0.094f, 0.003f, 0xD98A1C, n = 10) } } } }
        part(0.05f, 0.192f, 0.05f, anim = { c -> x += 0.12f * c[cut]; ry = -18f * c[cut] }) { art { for (y in 0..0) at(0f, 0f, 0f, rx = 0f) { cut(Cut.round(floatArrayOf(-0.055f, 0f, 0.05f, 0f, 0.05f, 0.072f, -0.055f, 0.072f), 0.08f), -0.02f, 0xF7C04A, 0xFFE28A, th = 0.05f, back = true) }; for (i in 0..2) dome(-0.03f + i * 0.03f, 0.022f + (i % 2) * 0.026f, 0.009f, 0.009f, 0.03f, 0.003f, 0xD98A1C, n = 10) } }
        critter(Kind.MOUSE, -0.03f, 0.18f, -0.09f, 0.36f, scarf = 0xFF7F6B)
        part(0.075f, 0.24f, 0.07f, anim = { c -> val u = c[cut]; y += 0.09f * sin(u * PIF * 3f) * (1f - u) + 0.05f * u; rz = 180f - 24f * u }) { art { keyArt(0.20f) } }
    }
    pullTab(cut, 0.10f, 0.50f, 0.16f, 1f, 0f, 0xFFC145, Snd.WOOD)
    for (i in 0..1) stand(-0.78f + i * 0.20f, 0.04f - i * 0.04f, delay = 0.35f + i * 0.1f) { part(anim = { c -> rz = c[barrel[i]] * 7f }) { art { val r = 0.095f; prism(0f, 0f, r * 0.86f, r, 0f, 0.09f, 12, 0x8E5A38, 0xB4764A); prism(0f, 0f, r, r * 0.86f, 0.09f, 0.18f, 12, 0xB4764A, 0xC98B5A); for (y in floatArrayOf(0.035f, 0.135f)) prism(0f, 0f, r * 0.965f, r * 0.965f, y, y + 0.014f, 12, 0x6D79A8) }; touch(barrel[i], 0f, 0.1f, 0.1f, 0.11f, 0.08f, sound = Snd.WOOD, fx = Fx.NONE) } }
    stand(0.62f, 0.10f, delay = 0.35f) { child(h, 0f, 0f, 0f, 0.42f, ry = -22f) { part(0.12f, 0.02f, 0.02f, anim = { c -> rz = c.wave(1.2f) * 5f + c[lamp] * 24f }) { art { at(0f, -0.24f, 0f) { lanternArt(0.9f) } }; touch(lamp, 0f, -0.12f, 0.12f, 0.16f, 0.05f, sound = Snd.CHIME, fx = Fx.STARS) } } }
}.withLamp(0.60f, 0.24f, 0.24f, 1.5f)

private fun hall(h: Hero) = spread(Looks.DAY) {
    val doorL = flap(true); val cake = wheel(); val lamp = poke()
    paint { wash(0xF3D9B2, 0xEFC59A); for (i in -5..5) for (r in 0..3) patch(floatArrayOf(i * 0.2f, -0.64f + r * 0.32f, i * 0.2f + 0.1f, -0.48f + r * 0.32f, i * 0.2f, -0.32f + r * 0.32f, i * 0.2f - 0.1f, -0.48f + r * 0.32f), 0xF9E8CC, false); patch(Cut.roundRect(-0.20f, -0.62f, 0.20f, 0.64f, 0.02f), 0xE2607A); patch(Cut.roundRect(-0.165f, -0.62f, 0.165f, 0.64f, 0.02f), 0xF07F92, false) }
    stand(0f, -0.44f, spine = true) { art {
        wall(-0.90f, 0.90f, 0.56f, -0.03f, 0.05f, 0xF0C9A6)
        for (q in intArrayOf(-2, -1, 1, 2)) { window(q * 0.27f + (if (q > 0) 0.05f else -0.05f), 0.34f, -0.028f, 0.12f, 0.22f, glow = 0.6f); at(q * 0.40f, 0f, 0f) { prism(0f, 0f, 0.028f, 0.026f, 0f, 0.56f, 10, 0xE9E0FF, 0xFFFFFF, soft = true); prism(0f, 0f, 0.045f, 0.04f, 0f, 0.03f, 10, 0xC9C0F0); prism(0f, 0f, 0.028f, 0.05f, 0.53f, 0.565f, 10, 0xDCD5FF) } }
        cut(Cut.arch(-0.17f, 0f, 0.17f, 0.42f), -0.02f, 0xC98B6A, 0xE2AA84, th = 0.02f) }
        part(0f, 0f, 0.004f) { door(doorL, 0f, 0f, 0f, 0.26f, 0.36f, 0xB4764A, 0x9FD4EE) }
        // guirlande
        part(0f, 0.60f, 0.05f, anim = { c -> y += 0.006f * c.wave(1.3f) }) { art { for (i in 0..12) { val u = i / 12f; val x = lerp(-0.84f, 0.84f, u); val y = -0.10f * sin(u * PIF * 2f).let { it * it }; cut(Cut.round(floatArrayOf(x - 0.045f, y, x + 0.045f, y, x, y - 0.09f), 0.12f), 0f, intArrayOf(0xFF6F8E, 0xFFC94A, 0x6CC6F0, 0x7FD27A, 0xB48CF0)[i % 5], th = 0.005f, back = true) } } } }
    // le grand gâteau tourne avec sa roue
    stand(0f, -0.05f, spine = true, delay = 0.15f) { art { prism(0f, 0f, 0.22f, 0.22f, 0f, 0.13f, 26, 0xFFF1DE, 0xFFFFFF); prism(0f, 0f, 0.24f, 0.24f, 0.13f, 0.145f, 26, 0xFFFFFF) }
        part(0f, 0.145f, 0f, anim = { c -> ry = c[cake] * 360f + c.time * 4f }) { art { for (k in 0..2) { val r = 0.165f - k * 0.045f; val y = k * 0.075f; prism(0f, 0f, r, r, y, y + 0.065f, 24, intArrayOf(0xF58BA6, 0xFFE3A0, 0x9BD8E8)[k], intArrayOf(0xFFB3C4, 0xFFF3CF, 0xC9F0F6)[k], soft = true)
                for (i in 0 until 12 - k * 2) at(0f, y + 0.062f, 0f, ry = i * 360f / (12 - k * 2)) { dome(0f, 0f, 0.020f, 0.024f, r - 0.006f, 0.012f, 0xFFFFFF, n = 12) } }
            for (i in 0..5) at(0f, 0.215f, 0f, ry = i * 60f) { prism(0f, 0.045f, 0.006f, 0.006f, 0f, 0.05f, 6, 0xFF7F9A, 0xFFFFFF); lit(2.2f) { ball(0f, 0.062f, 0.045f, 0.007f, 0.012f, 0.007f, 0xFFB03A, 0xFFF3B0, 5, 8) } }; shiny(1f) { ball(0f, 0.235f, 0f, 0.022f, 0.022f, 0.022f, 0xD9344A, 0xFF6F7E, 8, 12) } } } }
    wheelOn(cake, 0.30f, 0.44f, 0.11f, 0xFF9FB5)
    stand(-0.42f, 0.02f, delay = 0.25f) { critter(Kind.OWL, 0f, 0f, 0f, 0.36f) }; stand(0.42f, 0.02f, delay = 0.3f) { critter(Kind.MOLE, 0f, 0f, 0f, 0.36f, scarf = 0xFFC145, wave = true) }
    stand(-0.66f, 0.16f, delay = 0.35f) { critter(Kind.FROG, 0f, 0f, 0f, 0.36f, sound = Snd.BUBBLE, wave = true) }; stand(0.66f, 0.16f, delay = 0.4f) { critter(Kind.MOUSE, 0f, 0f, 0f, 0.34f, scarf = 0xFF7F6B) }
    stand(-0.24f, 0.34f, delay = 0.45f) { child(h, 0f, 0f, 0f, 0.42f, ry = 14f, wave = true) }
    stand(0.86f, 0.0f, delay = 0.3f) { critter(Kind.SHEEP, 0f, 0f, 0f, 0.30f) }
}

private fun castleNight(h: Hero) = spread(Looks.NIGHT) {
    val bell = poke(); val door = flap(true); val sky = wheel(); val moon = poke()
    ambient = Fx.STARS
    paint { wash(0x3E5A8E, 0x3F6E74); hatch(0x8FD0B0, 0.12f, 360); way(0xC9B28E, 0.30f, 0.16f, 0f, 0.70f, 0.03f, 0.35f, 0f, 0.02f); grass(90, 0x2E5A5E); flowers(40, intArrayOf(0xB79BF0, 0xFFFFFF, 0xFFD94F), -0.95f, 0.95f, 0.12f, 0.6f) }
    stand(0f, -0.52f, spine = true, y = 0f) { part(0f, 0.52f, 0f, anim = { c -> rz = c[sky] * 120f + c.time * 1.2f }) { art { for (i in 0..15) { val a = i * 2.4f; val r = 0.36f + (i % 4) * 0.13f; starCut(kotlin.math.cos(a) * r, sin(a) * r, 0f, 0.020f + (i % 3) * 0.008f) } } }
        part(-0.66f, 0.80f, 0.03f, anim = { c -> rz = -14f + c[moon] * 24f + c.wave(0.6f) * 3f }) { art { moonCut(0f, 0f, 0f, 0.115f) }; touch(moon, 0f, 0f, 0.14f, 0.14f, sound = Snd.CHIME, fx = Fx.STARS) } }
    stand(0f, -0.14f, spine = true) { castle(bell, door, 0x8A97E6, 0x5A4FC0) }
    wheelOn(sky, -0.78f, 0.40f, 0.115f, 0x8E86E8, Snd.CHIME)
    stand(0.30f, 0.24f, delay = 0.35f) { child(h, 0f, 0f, 0f, 0.40f, ry = -10f) { part(0f, -0.10f, 0.05f, rz = -30f) { art { keyArt(0.34f) } } } }
    stand(-0.30f, 0.20f, delay = 0.4f) { critter(Kind.OWL, 0f, 0f, 0f, 0.32f) }; stand(-0.52f, 0.22f, delay = 0.45f) { critter(Kind.MOLE, 0f, 0f, 0f, 0.32f, scarf = 0xFFC145) }
    stand(0.56f, 0.20f, delay = 0.5f) { critter(Kind.FROG, 0f, 0f, 0f, 0.32f, sound = Snd.BUBBLE) }; stand(0.76f, 0.16f, delay = 0.55f) { critter(Kind.MOUSE, 0f, 0f, 0f, 0.30f, scarf = 0xFF7F6B) }
    stand(-0.80f, -0.20f, delay = 0.25f) { art { tree(0f, 0f, 0.42f, 0x4F9A78) } }; stand(0.82f, -0.22f, delay = 0.3f) { art { tree(0f, 0f, 0.44f, 0x4F9A78) } }
}.withLamp(0f, 0.22f, 0.10f, 1.1f)

internal val castleBook = BookDef("castle", 0x5566C8, 0x9FD4EE, 0xF6DDB4, listOf(listOf(::hill), listOf(::gate), listOf(::garden), listOf(::pond), listOf(::twoDoors), listOf(::towerTop, ::cellar), listOf(::hall), listOf(::castleNight)),
    PopSnap.Shot(0.42f, 0.60f, turn = -12f, px = 640) { castle(-1, -1) })
