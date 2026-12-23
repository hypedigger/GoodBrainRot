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

internal val castleBook = BookDef("castle", 0x5566C8, 0x9FD4EE, 0xF6DDB4, listOf(listOf(::hill), listOf(::gate), listOf(::garden)), PopSnap.Shot(0.40f, 0.56f, turn = -12f, px = 640) { castle(-1, -1) })
internal val seaBook get() = castleBook
internal val starBook get() = castleBook
