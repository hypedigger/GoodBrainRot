package com.goodbrainrot.app.ui.popup

import com.goodbrainrot.app.ui.popup.Art.Companion.tint
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// L'histoire du soir : sept doubles pages montées selon le héros, le lieu et l'objet choisis. La maison, le chemin où l'on trouve
// l'objet, le lieu, celui qui n'arrive pas à dormir, l'objet qui l'aide, tout se tait, et le lit. La lumière baisse de page en page.
// ===========================================================================

/** Celui qui n'arrive pas à dormir, dans chaque lieu. */
internal val TalePlace.sleeper get() = when (this) { TalePlace.FOREST -> Kind.HEDGEHOG; TalePlace.SHORE -> Kind.DUCK; TalePlace.MOUNTAIN -> Kind.MARMOT; TalePlace.CLOUDS -> Kind.SHEEP }
private val TaleHero.kind get() = when (this) { TaleHero.BEAR -> Kind.BEAR; TaleHero.FOX -> Kind.FOX; TaleHero.RABBIT -> Kind.RABBIT; TaleHero.MOUSE -> Kind.MOUSE; TaleHero.CHILD -> null }
private val TaleHero.color get() = when (this) { TaleHero.CHILD -> 0x6FA3E8; TaleHero.BEAR -> 0xE8935A; TaleHero.FOX -> 0x5FB3A8; TaleHero.RABBIT -> 0x7CC38A; TaleHero.MOUSE -> 0xE58FA8 }

/** Le héros choisi, à sa taille ; il porte l'objet si [thing] est donné. */
internal fun NodeMaker.taleHero(h: TaleHero, me: Hero, s: Float, ry: Float = 0f, asleep: Boolean = false, thing: TaleThing? = null) {
    val hold: (NodeMaker.() -> Unit)? = if (thing == null) null else ({ part(0f, -0.03f, 0.05f) { taleThing(thing, 0.40f / s * 0.75f) } })
    val k = h.kind; if (k == null) child(me, 0f, 0f, 0f, s, ry = ry, asleep = asleep, pyjama = true, hold = hold) else critter(k, 0f, 0f, 0f, s, ry = ry, asleep = asleep, sound = Snd.SOFT, scarf = if (asleep) 0 else h.color, hold = hold)
}

/** L'objet de l'histoire, haut d'environ 0,3 fois [s], posé sur y = 0. */
internal fun NodeMaker.taleThing(t: TaleThing, s: Float, open: Int = -1) = part(s = s) { when (t) {
    TaleThing.LANTERN -> part(anim = { c -> val q = 1f + 0.02f * c.wave(1.7f); sx = q; sy = q }) { art { lanternArt(1.15f) } }
    TaleThing.BLANKET -> art { for (i in 0..2) { cut(Cut.roundRect(-0.16f, 0.055f * i, 0.16f, 0.055f * (i + 1), 0.026f), 0.05f - i * 0.004f, intArrayOf(0x8C86E0, 0xA59CF0, 0xBDB4FA)[i], intArrayOf(0xA59CF0, 0xBDB4FA, 0xDCD6FF)[i], th = 0.10f, back = true, bevel = 0.016f) }
        for (i in 0..3) cut(Cut.star(-0.12f + i * 0.08f, 0.138f, 0.018f), 0.054f, 0xFFE9A8, th = 0.004f, bevel = 0.001f) }
    TaleThing.MUSICBOX -> { art { box(-0.13f, 0.13f, 0f, 0.11f, -0.08f, 0.08f, 0xB4583F, 0xE28A62); box(-0.115f, 0.115f, 0.11f, 0.114f, -0.065f, 0.065f, 0xF6D9A0); for (i in 0..2) cut(Cut.star(-0.075f + i * 0.075f, 0.055f, 0.024f), 0.082f, 0xFFD65C, th = 0.006f)
            shiny(1f) { tube(floatArrayOf(0.13f, 0.055f, 0f, 0.165f, 0.055f, 0f, 0.165f, 0.09f, 0f), 0.008f, 0.008f, GOLD, 6, 0xFFF0B0); ball(0.165f, 0.10f, 0f, 0.016f, 0.016f, 0.016f, 0xE2607A, 0xFFB3C4, 6, 10) } }
        part(0f, 0.11f, 0f, anim = { c -> ry = c.time * 50f * (1f - 0.8f * c.calm) }) { art { shiny(1f) { prism(0f, 0f, 0.05f, 0.05f, 0.003f, 0.012f, 18, 0xD9A94A, 0xFFE9A8); cut(Cut.stroke(Cut.line(0f, 0.01f, 0.006f, 0.05f), 0.01f), 0f, 0xE7E0FF, th = 0.008f, back = true); lit(0.5f) { cut(Cut.star(0.004f, 0.082f, 0.04f), 0f, 0xE9E3FF, 0xFFFFFF, th = 0.012f, back = true) } } } }
        part(0f, 0.112f, -0.08f, rx = -68f, anim = { c -> rx = -68f + 2f * c.wave(1f) }) { art { box(-0.133f, 0.133f, 0f, 0.022f, 0f, 0.16f, 0xB4583F, 0xE28A62) } } }
    TaleThing.FEATHER -> part(0f, 0.15f, 0f, anim = { c -> rz = -24f + 10f * c.wave(0.9f); y += 0.015f * c.wave(1.3f) }) { art { lit(0.35f) { cut(Cut.curve(-0.015f, -0.13f, 0.055f, -0.07f, 0.075f, 0.03f, 0.05f, 0.13f, 0.0f, 0.19f, -0.05f, 0.12f, -0.07f, 0.02f, -0.05f, -0.07f), 0f, 0xDCE4FA, 0xFFFFFF, th = 0.012f, back = true, bevel = 0.006f) }
        cut(Cut.stroke(Cut.line(0f, -0.19f, 0.003f, -0.05f, 0f, 0.15f), 0.012f, 0.005f), 0.010f, 0xA9B4DC, th = 0.005f); for (i in 0..4) for (q in intArrayOf(-1, 1)) cut(Cut.stroke(Cut.line(0f, -0.07f + i * 0.045f, q * 0.05f, -0.035f + i * 0.045f), 0.0045f), 0.009f, 0xBCC6E8, th = 0.002f, bevel = 0f) } }
} }

// ---------------------------------------------------------------------------- la chambre

/** Le lit vu du pied : tête de lit, oreiller, celui qui dort, et l'édredon qui monte et descend avec son souffle. */
private fun NodeMaker.bed(c: Int, who: (NodeMaker.() -> Unit)?) {
    art { cut(Cut.curve(-0.25f, 0.02f, -0.25f, 0.36f, -0.17f, 0.45f, 0f, 0.48f, 0.17f, 0.45f, 0.25f, 0.36f, 0.25f, 0.02f), -0.15f, 0x9A6440, 0xD9A066, th = 0.03f, bevel = 0.012f); cut(Cut.star(0f, 0.41f, 0.032f), -0.147f, 0xFFD98A, th = 0.008f); box(-0.23f, 0.23f, 0.03f, 0.11f, -0.17f, 0.16f, 0x9A6440, 0xC98B5A)
        puff(Cut.roundRect(-0.17f, 0.13f, 0.17f, 0.34f, 0.07f), 0f, 0.23f, -0.12f, 0.05f, 0xE6E4F6, 0xFFFFFF) }
    if (who != null) part(0f, 0.0f, -0.07f, rx = -7f) { who() }
    part(0f, 0.10f, 0f, anim = { t -> sy = 1f + 0.022f * sin(t.time * 1.3f); sx = 1f + 0.006f * sin(t.time * 1.3f) }) { art { puff(Cut.curve(-0.24f, -0.03f, 0f, -0.045f, 0.24f, -0.03f, 0.245f, 0.09f, 0.20f, 0.165f, 0f, 0.185f, -0.20f, 0.165f, -0.245f, 0.09f), 0f, 0.05f, 0.05f, 0.085f, c, tint(c, 0xFFFFFF, 0.28f))
        for (i in 0..8) cut(Cut.star(-0.15f + (i % 3) * 0.15f + (i / 3 % 2) * 0.03f, 0.0f + (i / 3) * 0.05f, 0.017f), 0.112f - (i / 3) * 0.004f - (if (i % 3 == 1) 0f else 0.012f), 0xFFF0C4, th = 0.004f, bevel = 0f); puff(Cut.curve(-0.215f, 0.135f, 0f, 0.158f, 0.215f, 0.135f, 0.205f, 0.185f, 0f, 0.208f, -0.205f, 0.185f), 0f, 0.17f, 0.075f, 0.05f, 0xE9E6F8, 0xFFFFFF) } }
    art { cut(Cut.curve(-0.25f, 0f, -0.25f, 0.13f, -0.15f, 0.165f, 0f, 0.175f, 0.15f, 0.165f, 0.25f, 0.13f, 0.25f, 0f), 0.17f, 0x9A6440, 0xD9A066, th = 0.03f, bevel = 0.012f) }
}

/** Mur de la chambre avec sa fenêtre ; [night] : la lune et les étoiles ; [far] : l'objet, tout petit, au loin. */
private fun NodeMaker.roomWall(h: TaleHero, night: Boolean, far: TaleThing?) {
    val c = tint(h.color, 0xE9DCCB, 0.62f)
    art { cut(Cut.curve(-0.88f, 0f, -0.88f, 0.50f, -0.62f, 0.66f, 0f, 0.74f, 0.62f, 0.66f, 0.88f, 0.50f, 0.88f, 0f), -0.03f, tint(c, 0x5A4A8A, 0.18f), tint(c, 0xFFFFFF, 0.15f), th = 0.03f, bevel = 0.012f)
        for (i in 0..10) cut(Cut.star(-0.75f + i * 0.15f, 0.42f + 0.10f * (i % 2) + 0.03f * (i % 3), 0.013f), -0.029f, tint(c, 0xFFFFFF, 0.5f), th = 0.003f, bevel = 0f); box(-0.88f, 0.88f, 0f, 0.035f, -0.03f, -0.015f, 0xB98352, 0xDDAE78) }
    part(-0.30f, 0.38f, 0f) { art { val sky = if (night) 0x26306E else 0xF0956E
            lit(if (night) 0.35f else 0.7f) { cut(Cut.ellipse(0f, 0f, 0.185f, 0.185f, 36), -0.024f, sky, if (night) 0x4450A0 else 0x8F78C4, th = 0.004f, bevel = 0f) }
            cut(Cut.curve(-0.17f, -0.07f, -0.08f, -0.02f, 0.02f, -0.06f, 0.10f, -0.03f, 0.175f, -0.06f, 0.12f, -0.14f, 0f, -0.183f, -0.12f, -0.14f), -0.018f, if (night) 0x2E4A6E else 0x8A6AA0, if (night) 0x3F6A86 else 0xB98AB0, th = 0.004f)
            if (night) { moonCut(0.07f, 0.07f, -0.016f, 0.048f); for (i in 0..5) starCut(-0.13f + (i * 47 % 26) * 0.01f, 0.02f + (i * 31 % 12) * 0.011f, -0.017f, 0.010f) } else starCut(-0.07f, 0.09f, -0.016f, 0.022f)
            // le cadre rond et ses croisillons
            cut(Cut.stroke(FloatArray(66) { val a = (it / 2) * 2f * PIF / 32f; if (it % 2 == 0) cos(a) * 0.195f else sin(a) * 0.195f }, 0.032f), 0.0f, 0xEFE3CF, 0xFFFFFF, th = 0.02f, bevel = 0.008f); box(-0.008f, 0.008f, -0.18f, 0.18f, -0.012f, 0.0f, 0xEFE3CF, 0xFFFFFF); box(-0.18f, 0.18f, -0.008f, 0.008f, -0.012f, 0.0f, 0xEFE3CF, 0xFFFFFF)
            box(-0.21f, 0.21f, -0.225f, -0.20f, -0.01f, 0.05f, 0xD9C0A0, 0xF6E4C8) }
        if (far != null) part(-0.075f, -0.075f, -0.010f) { taleThing(far, 0.20f) }
        for (q in intArrayOf(-1, 1)) part(q * 0.235f, 0.22f, 0.02f, anim = { t -> rz = q * (3f + 2f * t.wave(0.8f, q.toFloat())) }) { art { puff(Cut.curve(-0.055f, 0f, 0.055f, 0f, 0.05f, -0.2f, 0.065f, -0.43f, -0.065f, -0.43f, -0.05f, -0.2f), 0f, -0.2f, 0f, 0.03f, h.color, tint(h.color, 0xFFFFFF, 0.3f)) } } }
}
private fun roomFloor(h: TaleHero): Paper.() -> Unit = { wash(0xC98F66, 0xB87B55); for (i in 0..9) stroke(0x7A4A30, 0.28f, 0.005f, -1f, -0.6f + i * 0.13f, 1f, -0.6f + i * 0.13f); hatch(0xFFE2B8, 0.12f, 260, tilt = 0f); oval(-0.05f, 0.20f, 0.50f, 0.28f, tint(h.color, 0xFFFFFF, 0.2f)); oval(-0.05f, 0.20f, 0.42f, 0.23f, tint(h.color, 0xFFFFFF, 0.5f), false); oval(-0.05f, 0.20f, 0.24f, 0.13f, tint(h.color, 0xFFFFFF, 0.25f), false) }

/** Ce que faisait le héros avant de sortir. */
private fun NodeMaker.pastime(h: TaleHero) = when (h) {
    TaleHero.CHILD -> {}
    TaleHero.BEAR -> { art { smallTable(); prism(0f, 0f, 0.05f, 0.085f, 0.16f, 0.205f, 18, 0x4FA9B8, 0x8FD4DC, soft = true); prism(0f, 0f, 0.075f, 0.075f, 0.196f, 0.2f, 18, 0xF2A24A); tube(floatArrayOf(0.03f, 0.2f, 0f, 0.09f, 0.25f, 0.02f, 0.12f, 0.28f, 0.02f), 0.007f, 0.009f, 0xC98B5A) }; steam(0f, 0.22f) }
    TaleHero.FOX -> art { smallTable(); cut(Cut.roundRect(-0.09f, 0.175f, 0.03f, 0.205f, 0.012f), 0.03f, 0xE2607A, 0xFFB3C4, th = 0.05f, back = true); cut(Cut.roundRect(0.02f, 0.182f, 0.12f, 0.198f, 0.007f), 0.02f, 0xE2607A, 0xFFB3C4, th = 0.02f, back = true); for (i in 0..6) box(-0.085f + i * 0.016f, -0.079f + i * 0.016f, 0.16f, 0.178f, -0.01f, 0.03f, 0xFFF3DC) }
    TaleHero.RABBIT -> art { prism(0f, 0f, 0.07f, 0.06f, 0f, 0.12f, 16, 0x5FA8D8, 0x9FD4F2, soft = true); tube(floatArrayOf(0.05f, 0.03f, 0f, 0.13f, 0.10f, 0f, 0.17f, 0.15f, 0f), 0.014f, 0.010f, 0x5FA8D8); prism(0.175f, 0f, 0.012f, 0.03f, 0.15f, 0.17f, 12, 0x5FA8D8, 0x9FD4F2); tube(floatArrayOf(-0.05f, 0.11f, 0f, -0.12f, 0.12f, 0f, -0.12f, 0.05f, 0f, -0.06f, 0.03f, 0f), 0.009f, 0.009f, 0x4A8FC0)
        for (i in 0..2) at(-0.17f - i * 0.045f, 0.0f, 0.06f, rz = -8f + i * 9f) { cut(Cut.curve(-0.02f, 0.09f, 0f, -0.01f, 0.02f, 0.09f, 0f, 0.105f), 0f, 0xF0803A, 0xFFB06A, th = 0.02f, back = true); for (q in -1..1) at(0f, 0.10f, 0f, rz = q * 20f) { cut(Cut.curve(-0.007f, 0f, 0.007f, 0f, 0f, 0.055f), 0.004f, 0x5DAE5B, th = 0.005f, back = true) } } }
    TaleHero.MOUSE -> { art { smallTable(); prism(0f, 0f, 0.042f, 0.048f, 0.16f, 0.24f, 18, 0xE58FA8, 0xFFC4D2, soft = true); prism(0f, 0f, 0.042f, 0.042f, 0.231f, 0.236f, 16, 0xFFF9EC); tube(floatArrayOf(0.045f, 0.22f, 0f, 0.085f, 0.215f, 0f, 0.08f, 0.18f, 0f, 0.044f, 0.175f, 0f), 0.008f, 0.008f, 0xE58FA8) }; steam(0f, 0.26f) }
}
private fun Art.smallTable() { prism(0f, 0f, 0.15f, 0.15f, 0.14f, 0.16f, 22, 0xB4764A, 0xDDA26C, soft = true); prism(0f, 0f, 0.022f, 0.022f, 0.02f, 0.14f, 10, 0x8E5A38); prism(0f, 0f, 0.09f, 0.03f, 0f, 0.025f, 16, 0x8E5A38, 0xB4764A) }
private fun NodeMaker.steam(x: Float, y: Float) { for (i in 0..1) part(x - 0.02f + i * 0.045f, y, 0f, anim = { c -> this.x += 0.008f * c.wave(1.2f, i * 2f); sy = 0.8f + 0.2f * c.wave(0.9f, i * 1.7f) }) { art { cut(Cut.stroke(Cut.line(0f, 0f, 0.014f, 0.03f, -0.01f, 0.065f, 0.008f, 0.10f), 0.011f, 0.004f), 0f, 0xF6F2FF, 0xFFFFFF, th = 0.004f, back = true) } } }

private fun room(h: TaleHero, me: Hero) = spread(Looks.SUNSET) {
    paint(roomFloor(h)); val lamp = poke()
    stand(0f, -0.40f, spine = true) { roomWall(h, false, null) }
    stand(0.46f, -0.06f, delay = 0.2f) { bed(h.color, null) }
    stand(-0.12f, 0.16f, delay = 0.3f) { taleHero(h, me, 0.46f, 10f) }
    stand(-0.58f, 0.10f, delay = 0.35f) { if (h == TaleHero.CHILD) art { for (i in 0..2) box(-0.12f + i * 0.012f, 0.12f - i * 0.018f, i * 0.035f, (i + 1) * 0.035f, -0.08f, 0.08f, intArrayOf(0xE2607A, 0x5FB3A8, 0xF2B441)[i], intArrayOf(0xFF9FB0, 0x9FE0D4, 0xFFE09A)[i]) } else pastime(h) }
    stand(0.84f, 0.06f, delay = 0.4f) { bedsideLamp(lamp) }
}.withLamp(0.84f, 0.30f, 0.12f, 1.1f)
private fun NodeMaker.bedsideLamp(k: Int) { art { smallTable() }; part(0f, 0.16f, 0f, anim = { c -> rz = c[k] * 9f }) { art { prism(0f, 0f, 0.035f, 0.02f, 0f, 0.02f, 14, 0xD9A94A, 0xFFE9A8); prism(0f, 0f, 0.009f, 0.009f, 0.02f, 0.08f, 8, 0xD9A94A); lit(0.9f) { prism(0f, 0f, 0.075f, 0.045f, 0.075f, 0.16f, 18, 0xFFC97A, 0xFFF0C4, soft = true) } }; touch(k, 0f, 0.09f, 0.09f, 0.11f, 0.07f, sound = Snd.SOFT, fx = Fx.STARS) } }

/** Rentré. Les animaux s'endorment ; l'enfant, lui, est debout chez lui : l'heure du coucher appartient aux parents. */
private fun backHome(h: TaleHero, t: TaleThing, me: Hero) = spread(Looks.NIGHT) {
    paint(roomFloor(h)); val lamp = poke()
    stand(0f, -0.40f, spine = true) { roomWall(h, true, t) }
    stand(0.40f, 0.0f, delay = 0.2f) { part(s = 1.22f) { bed(h.color, if (h == TaleHero.CHILD) null else ({ taleHero(h, me, 0.46f, asleep = true) })) } }
    stand(-0.24f, 0.10f, delay = 0.35f) { part(s = 1.1f) { bedsideLamp(lamp) } }
    if (h == TaleHero.CHILD) stand(-0.62f, 0.14f, delay = 0.3f) { taleHero(h, me, 0.50f, 16f) } else stand(-0.66f, 0.12f, delay = 0.3f) { art { for (q in intArrayOf(-1, 1)) dome(q * 0.05f, 0.03f, 0.042f, 0.032f, 0f, 0.06f, h.color, tint(h.color, 0xFFFFFF, 0.3f)) } }
}.withLamp(-0.24f, 0.32f, 0.20f, 1.0f)

// ---------------------------------------------------------------------------- le chemin

private fun path(h: TaleHero, t: TaleThing, me: Hero) = spread(Looks.DUSK) {
    val k = poke(); val tree = poke()
    paint { wash(0x5E7F9E, 0x4F7F86); hatch(0xC9E8C0, 0.13f, 360); grass(100, 0x35606A); way(0xDCC29A, 0.20f, 0.08f, -0.30f, 0.66f, -0.18f, 0.30f, 0.10f, 0.08f, 0.02f, -0.20f, 0.22f, -0.60f); flowers(40, intArrayOf(0xF7B7D0, 0xFFFFFF, 0xFFE28A), -0.95f, 0.95f, -0.05f, 0.62f) }
    stand(0f, -0.50f, spine = true) { part(0.42f, 0.62f, -0.02f, anim = { c -> rz = -14f + 2f * c.wave(0.5f) }) { art { moonCut(0f, 0f, 0f, 0.085f) } }; art { hill(-0.95f, 0.95f, 0.42f, -0.03f, 0x7C74B4, 7, 1.0f); hill(-0.95f, 0.95f, 0.27f, 0.02f, 0x5F86A4, 4, 1.4f) } }
    // la maison du héros, derrière lui
    stand(-0.66f, -0.26f, delay = 0.15f) { art { house(0f, 0f, 0.32f, 0.21f, 0.18f, 0xF0DEC4, h.color) } }
    stand(-0.28f, 0.14f, delay = 0.25f) { taleHero(h, me, 0.46f, 18f) }
    val glow = t == TaleThing.LANTERN || t == TaleThing.FEATHER
    when (t) {
        TaleThing.LANTERN -> stand(0.26f, 0.14f, delay = 0.4f) { taleThing(t, 0.80f); touch(k, 0f, 0.12f, 0.13f, 0.16f, 0.06f, sound = Snd.CHIME, fx = Fx.STARS) }
        TaleThing.BLANKET -> stand(0.40f, 0.02f, delay = 0.3f) { art { tree(0.14f, -0.05f, 0.66f, 0x4F9A88); tube(floatArrayOf(0.13f, 0.17f, -0.03f, 0f, 0.25f, 0.02f, -0.18f, 0.27f, 0.04f), 0.020f, 0.012f, 0x8A5A3A) }
            part(-0.06f, 0.275f, 0.05f, anim = { c -> rz = 3f * c.wave(1f) + c[k] * 10f }) { art { puff(Cut.curve(-0.105f, 0f, 0f, 0.02f, 0.105f, 0f, 0.115f, -0.11f, 0.09f, -0.20f, 0f, -0.19f, -0.09f, -0.205f, -0.115f, -0.11f), 0f, -0.09f, 0f, 0.035f, 0x9A92EC, 0xCFC8FF); for (i in 0..5) cut(Cut.star(-0.06f + (i % 3) * 0.06f, -0.06f - (i / 3) * 0.07f, 0.016f), 0.030f, 0xFFF0C4, th = 0.004f, bevel = 0f) }; touch(k, 0f, -0.09f, 0.13f, 0.14f, 0.04f, sound = Snd.SOFT, fx = Fx.STARS) } }
        TaleThing.MUSICBOX -> stand(0.28f, 0.12f, delay = 0.4f) { taleThing(t, 0.80f); part(0.20f, 0f, -0.02f, anim = { c -> rz = 2.5f * c.wave(0.9f) }) { art { tube(floatArrayOf(0f, 0f, 0f, 0.01f, 0.2f, 0f, -0.05f, 0.34f, 0.02f), 0.012f, 0.008f, 0x4F9A68); at(-0.06f, 0.34f, 0.02f, rx = -28f) { cut(Cut.curve(0.09f, 0.02f, 0.03f, 0.10f, -0.12f, 0.10f, -0.27f, 0.0f, -0.12f, -0.09f, 0.03f, -0.08f), 0f, 0x4F9A68, 0x8FD08A, th = 0.012f, back = true); cut(Cut.stroke(Cut.line(0.08f, 0.01f, -0.10f, 0.01f, -0.24f, 0f), 0.009f, 0.004f), 0.012f, 0xBFE8A8, th = 0.004f) } } }; touch(k, 0f, 0.10f, 0.15f, 0.14f, 0.08f, sound = Snd.CHIME, fx = Fx.STARS) }
        TaleThing.FEATHER -> stand(0.10f, 0.10f, delay = 0.4f) { part(anim = { c -> val u = smooth(0.8f, 7f, c.age); y = lerp(0.62f, 0.30f, u) + 0.02f * c.wave(1.1f); x = 0.11f * sin(c.age * 1.1f) * (1f - u) - 0.02f; rz = 22f * cos(c.age * 1.1f) * (1f - u) }) { taleThing(t, 0.72f); touch(k, 0f, 0.15f, 0.12f, 0.18f, 0.04f, sound = Snd.SOFT, fx = Fx.STARS) } }
    }
    if (t != TaleThing.BLANKET) stand(0.70f, -0.16f, delay = 0.2f) { part(anim = { c -> rz = c.wave(0.8f) + c[tree] * 5f }) { art { tree(0f, 0f, 0.56f, 0x4F9A88) }; touch(tree, 0f, 0.36f, 0.2f, 0.2f, 0.08f, sound = Snd.LEAF, fx = Fx.LEAVES) } }
    stand(0.74f, 0.30f, delay = 0.45f) { art { bush(0f, 0f, 0.09f, 0x4A8A88); flower(-0.12f, 0.12f, 0.02f, 0.034f, 0xF7B7D0, 0.12f); flower(0.13f, 0.09f, 0.03f, 0.03f, 0xFFFFFF, 0.09f) } }
    if (glow) ambient = Fx.STARS
}.let { if (t == TaleThing.LANTERN) it.withLamp(0.26f, 0.20f, 0.28f, 1.3f) else it.withLamp(-0.66f, 0.14f, -0.05f, 0.9f) }

// ---------------------------------------------------------------------------- les quatre lieux

private fun Paper.placeFloor(p: TalePlace, wide: Boolean) { when (p) {
    TalePlace.FOREST -> { wash(0x3F6E74, 0x36626A); hatch(0x8FD0B0, 0.14f, 380); grass(90, 0x274A54); if (wide) way(0xB9A98E, 0.18f, 0.07f, -0.7f, 0.66f, -0.45f, 0.30f, 0.05f, 0.10f, 0.1f, -0.20f, -0.1f, -0.6f) else oval(0f, 0.12f, 0.62f, 0.34f, 0x5C8F72, false); dots(60, 0xC9E8A8, 0.5f, 0.008f) }
    TalePlace.SHORE -> { wash(0x3F7FA8, 0x4A8FB0); ripples(26, 0xDCEBFA, 0.6f, -1f, 1f, -0.64f, -0.05f); patch(Cut.curve(-1.1f, 0.02f, -0.5f, 0.06f, 0f, 0.0f, 0.5f, 0.06f, 1.1f, 0.0f, 1.1f, 0.75f, -1.1f, 0.75f), 0xD8C6A6); hatch(0x9A845F, 0.25f, 120, -1f, 1f, 0.12f, 0.6f); dots(70, 0xFFFFFF, 0.5f, 0.006f, -1f, 1f, 0.12f, 0.6f) }
    TalePlace.MOUNTAIN -> { wash(0x93AEDC, 0xB4C9EC); hatch(0xFFFFFF, 0.3f, 300); hatch(0x6F8CC4, 0.18f, 140); dots(110, 0xFFFFFF, 0.85f, 0.008f); if (wide) for (i in 0..7) oval(-0.72f + i * 0.13f + 0.02f * (i % 2), 0.52f - i * 0.06f + 0.03f * (i % 2), 0.020f, 0.012f, 0x7F9ACC, false) }
    TalePlace.CLOUDS -> { wash(0x7F84C8, 0x9A9EDC); for (i in 0..15) patch(Cut.cloud(-0.95f + (i % 5) * 0.47f, -0.5f + (i / 5) * 0.44f, 0.30f, 0.16f, 5, i + 1), if (i % 2 == 0) 0xD6D6FA else 0xB4B6EC) }
} }

/** Le fond d'un lieu. [flip] : vu de l'autre côté ; [hush] : la lune passe derrière un nuage, tout dort. */
private fun SpreadMaker.backdrop(p: TalePlace, flip: Boolean, hush: Boolean) { val q = if (flip) -1f else 1f; val moon = poke()
    stand(0f, -0.54f, spine = true) {
        part(-0.44f * q, 0.70f, -0.01f, anim = { c -> rz = -14f + 2f * c.wave(0.5f) + c[moon] * 16f }) { art { moonCut(0f, 0f, 0f, 0.10f, glow = if (hush) 0.55f else 0.85f) }; touch(moon, 0f, 0f, 0.13f, 0.13f, sound = Snd.CHIME, fx = Fx.STARS) }
        if (hush) part(-0.44f * q, 0.66f, 0.02f, anim = { c -> x = -0.44f * q + 0.22f * q * (1f - smooth(1f, 9f, c.age)) }) { art { cloudCut(0f, 0f, 0f, 0.25f, 0.12f, 0x7F88BC, 4) } }
        art { for (i in 0..13) { val a = 0.4f + i * 2.4f; val r = 0.22f + (i % 5) * 0.14f; val x = cos(a) * r; val y = 0.62f + sin(a) * r * 0.36f; if (kotlin.math.abs(x + 0.44f * q) > 0.16f) starCut(x, y, -0.01f, 0.012f + (i % 3) * 0.006f, glow = if (hush) 0.4f else 0.8f) } } }
    when (p) {
        TalePlace.FOREST -> { stand(0f, -0.42f, spine = true) { art { for (i in 0..7) fir(-0.86f + i * 0.245f, -0.04f + (i % 2) * 0.07f, 0.44f + (i * 3 % 4) * 0.07f, if (i % 2 == 0) 0x3A6F72 else 0x467F80) } }
            for (i in 0..1) { val k = poke(); stand((if (i == 0) -0.74f else 0.76f), -0.14f, delay = 0.15f) { part(anim = { c -> rz = 0.9f * c.wave(0.7f, i * 2f) + c[k] * 4f }) { art { tree(0f, 0f, 0.62f + 0.06f * i, 0x4A8A7A) }; touch(k, 0f, 0.4f, 0.2f, 0.24f, 0.08f, sound = Snd.LEAF, fx = Fx.LEAVES) } } }
            stand(-0.52f * q, 0.34f, delay = 0.4f) { art { mushroom(0f, 0f, 0.16f, 0xD9607A); mushroom(0.10f, 0.04f, 0.10f, 0xE8935A); mushroom(-0.09f, 0.03f, 0.08f, 0xE8935A) } } }
        TalePlace.SHORE -> { waves(-0.42f, 0.11f, 0x35689A, 2.4f, 0.5f); waves(-0.24f, 0.085f, 0x427FB0, 2.8f, 0.6f, delay = 0.1f, phase = 0.4f)
            stand(0.48f * q, -0.32f, delay = 0.2f) { part(anim = { c -> rz = 3f * c.wave(0.7f); y = 0.008f * c.wave(0.8f) }) { art { boat(0.40f, 0xC9573F, 0xF6E9D2) } } }; stand(0.80f * q, -0.36f, delay = 0.25f) { part(anim = { c -> rz = 3f * c.wave(0.7f, 1f) }) { art { boat(0.30f, 0x4F86B8, 0xF6E9D2) } } }
            waves(-0.08f, 0.06f, 0x5093C0, 3.2f, 0.7f, delay = 0.15f, phase = 0.7f); stand(-0.80f * q, 0.14f, delay = 0.3f) { art { reeds(0f, 0f, 0f, 0.22f, 0.36f, 0x5F9A78, 9, 2); rock(0.10f, 0.04f, 0.055f, 0x8A8FA8) } } }
        TalePlace.MOUNTAIN -> { stand(0f, -0.44f, spine = true) { art { mountain(-0.52f, 0.76f, 0.58f, -0.04f, 0x6F83C0); mountain(0.50f, 0.80f, 0.66f, -0.05f, 0x6377B8); mountain(0f, 0.62f, 0.42f, 0.02f, 0x8A9CD4) } }
            stand(-0.76f, -0.12f, delay = 0.15f) { art { fir(0f, 0f, 0.50f, 0x3F7F88, true); fir(0.17f, 0.05f, 0.34f, 0x4B8F94, true) } }; stand(0.78f, -0.12f, delay = 0.2f) { art { fir(0f, 0f, 0.54f, 0x3F7F88, true); fir(-0.17f, 0.05f, 0.32f, 0x4B8F94, true) } }; ambient = Fx.SNOW }
        TalePlace.CLOUDS -> { stand(0f, -0.40f, spine = true) { part(anim = { c -> x = 0.02f * c.wave(0.4f) }) { art { cloudCut(-0.42f, 0.14f, 0f, 0.62f, 0.30f, 0x8F93D6, 3); cloudCut(0.40f, 0.12f, -0.02f, 0.66f, 0.28f, 0x9DA1E0, 6); cloudCut(0f, 0.07f, 0.03f, 0.56f, 0.20f, 0xB9BCF0, 5) } } }
            for (i in 0..1) { val k = poke(); stand((if (i == 0) -0.72f else 0.74f), -0.08f, delay = 0.15f) { part(anim = { c -> x = 0.015f * c.wave(0.5f, i * 2f); val g = 1f + 0.08f * c[k]; sx = g; sy = g }) { art { cloudCut(0f, 0.08f, 0f, 0.44f, 0.26f, 0xCDCFF8, 4 + i); cloudCut(0.05f, 0.03f, 0.06f, 0.36f, 0.16f, 0xE6E7FF, 7 + i) }; touch(k, 0f, 0.1f, 0.22f, 0.14f, 0.05f, sound = Snd.SOFT, fx = Fx.DROPS) } } } }
    } }

private fun arrive(h: TaleHero, p: TalePlace, t: TaleThing, me: Hero) = spread(Looks.NIGHT) {
    paint { placeFloor(p, true) }; backdrop(p, false, false)
    stand(0f, 0.16f, spine = true, back = true, delay = 0.3f) { taleHero(h, me, 0.48f, 12f, thing = t) }
}.withLamp(0f, 0.30f, 0.40f, if (t == TaleThing.LANTERN) 1.3f else 0.7f)

/** Là où dort l'habitant du lieu : pied du chêne, roseaux, terrier, petit nuage. */
private fun NodeMaker.nook(p: TalePlace) = art { when (p) {
    TalePlace.FOREST -> { prism(0f, -0.10f, 0.20f, 0.13f, 0f, 0.50f, 14, 0x6A4636, 0x9A6A4A); ball(0f, 0.66f, -0.12f, 0.36f, 0.22f, 0.20f, 0x3A6F68, 0x5F9F84, 8, 18, 0.14f, 9); cut(Cut.arch(-0.10f, 0f, 0.10f, 0.22f), 0.09f, 0x3A2636, 0x4F3646, th = 0.01f); for (q in intArrayOf(-1, 1)) tube(floatArrayOf(q * 0.10f, 0.10f, -0.02f, q * 0.20f, 0.03f, 0.03f, q * 0.30f, 0.0f, 0.06f), 0.04f, 0.014f, 0x7A5240) }
    TalePlace.SHORE -> { reeds(-0.20f, 0f, -0.04f, 0.20f, 0.44f, 0x5F9A78, 9, 3); reeds(0.20f, 0f, -0.04f, 0.20f, 0.40f, 0x6DA884, 9, 8); reeds(0f, 0f, -0.12f, 0.40f, 0.50f, 0x4F8A70, 12, 5); ball(0f, 0.02f, 0.02f, 0.22f, 0.045f, 0.14f, 0x9A7A4A, 0xD0AE74, 5, 20) }
    TalePlace.MOUNTAIN -> { ball(0f, 0f, -0.12f, 0.36f, 0.34f, 0.20f, 0xA9C0E8, 0xFFFFFF, 9, 24); at(0f, 0f, 0.08f, rx = -14f) { cut(Cut.arch(-0.17f, 0f, 0.17f, 0.30f), 0f, 0x4A3A5A, 0x6A5678, th = 0.01f); cut(Cut.stroke(Cut.line(-0.18f, 0f, -0.175f, 0.16f, -0.10f, 0.28f, 0f, 0.315f, 0.10f, 0.28f, 0.175f, 0.16f, 0.18f, 0f), 0.045f), 0.012f, 0xC9D9F4, 0xFFFFFF, th = 0.03f, bevel = 0.01f) } }
    TalePlace.CLOUDS -> { cloudCut(0f, 0.05f, 0.02f, 0.56f, 0.20f, 0xE6E7FF, 5); cloudCut(0.03f, 0.01f, 0.10f, 0.46f, 0.12f, 0xFFFFFF, 8) }
} }

private fun trouble(h: TaleHero, p: TalePlace, t: TaleThing, me: Hero) = spread(Looks.NIGHT) {
    paint { placeFloor(p, false) }; backdrop(p, true, false)
    val up = if (p == TalePlace.CLOUDS) 0.10f else if (p == TalePlace.SHORE) 0.035f else 0f
    stand(0.30f, 0.0f, delay = 0.2f) { nook(p); part(0f, up, if (p == TalePlace.CLOUDS) 0.06f else 0.15f, anim = { c -> rz = 2.5f * c.wave(0.7f) }) { critter(p.sleeper, 0f, 0f, 0f, 0.38f, sound = Snd.SOFT) } }
    stand(-0.30f, 0.20f, delay = 0.35f) { taleHero(h, me, 0.46f, 24f, thing = t) }
}.withLamp(-0.22f, 0.26f, 0.42f, if (t == TaleThing.LANTERN) 1.3f else 0.7f)

private fun help(h: TaleHero, p: TalePlace, t: TaleThing, me: Hero) = spread(Looks.NIGHT) {
    paint { placeFloor(p, false) }; backdrop(p, true, false); val k = poke()
    val up = if (p == TalePlace.CLOUDS) 0.10f else if (p == TalePlace.SHORE) 0.035f else 0f
    stand(0.30f, 0.0f, delay = 0.2f) { nook(p)
        part(0f, up, if (p == TalePlace.CLOUDS) 0.06f else 0.15f) { val s = 0.38f
            if (t == TaleThing.BLANKET) art { puff(Cut.curve(-0.15f, 0.0f, -0.165f, 0.22f, -0.12f, 0.37f, 0f, 0.42f, 0.12f, 0.37f, 0.165f, 0.22f, 0.15f, 0f), 0f, 0.2f, -0.035f, 0.02f, 0x7F78D4, 0xA59CF0) }
            critter(p.sleeper, 0f, 0f, 0f, s, asleep = true, sound = Snd.SOFT)
            if (t == TaleThing.BLANKET) part(0f, 0f, 0.0f, anim = { c -> sy = 1f + 0.02f * sin(c.time * 1.2f) }) { art { puff(Cut.curve(-0.16f, 0f, -0.165f, 0.16f, -0.12f, 0.225f, 0f, 0.20f, 0.12f, 0.225f, 0.165f, 0.16f, 0.16f, 0f), 0f, 0.09f, 0.035f, 0.07f, 0x9A92EC, 0xCFC8FF); for (i in 0..4) cut(Cut.star(-0.09f + i * 0.045f, 0.07f + (i % 2) * 0.05f, 0.015f), 0.098f - 0.008f * kotlin.math.abs(i - 2), 0xFFF0C4, th = 0.004f, bevel = 0f) } }
            if (t == TaleThing.FEATHER) part(0.02f, 0.36f, 0.06f, anim = { c -> val u = smooth(1f, 6f, c.age); x = lerp(0.16f, 0.0f, u) + 0.03f * c.wave(0.7f); y = lerp(0.42f, 0.33f, u) }) { taleThing(t, 0.55f) } } }
    if (t == TaleThing.LANTERN || t == TaleThing.MUSICBOX) stand(0.02f, 0.26f, delay = 0.3f, spine = true, back = true) { taleThing(t, 0.62f); touch(k, 0f, 0.10f, 0.12f, 0.13f, 0.06f, sound = Snd.CHIME, fx = Fx.STARS) }
    stand(-0.40f, 0.18f, delay = 0.35f) { taleHero(h, me, 0.46f, 20f) }
}.withLamp(if (t == TaleThing.LANTERN || t == TaleThing.MUSICBOX) 0.02f else 0.28f, 0.22f, 0.42f, if (t == TaleThing.LANTERN) 1.5f else 0.8f)

private fun hush(h: TaleHero, p: TalePlace, me: Hero) = spread(Looks.NIGHT) {
    paint { placeFloor(p, true) }; backdrop(p, false, true)
    // le héros s'en va doucement ; derrière lui, tout dort
    stand(-0.36f, 0.24f, delay = 0.3f) { part(anim = { c -> val u = smooth(1f, 16f, c.age); x = 0.10f - 0.16f * u; rz = 1.6f * sin(c.age * 2.6f) * (1f - u); y = 0.006f * kotlin.math.abs(sin(c.age * 2.6f)) * (1f - u) }) { taleHero(h, me, 0.44f, -22f) } }
    stand(0.42f, 0.06f, delay = 0.25f) { part(s = 0.72f) { nook(p); part(0f, if (p == TalePlace.CLOUDS) 0.10f else if (p == TalePlace.SHORE) 0.035f else 0f, if (p == TalePlace.CLOUDS) 0.06f else 0.15f) { critter(p.sleeper, 0f, 0f, 0f, 0.38f, asleep = true, sound = Snd.SOFT) } } }
}

/** Double page [page] (0..6) de l'histoire du soir. */
internal fun taleScene(page: Int, h: TaleHero, p: TalePlace, t: TaleThing, me: Hero): Spread = when (page) { 0 -> room(h, me); 1 -> path(h, t, me); 2 -> arrive(h, p, t, me); 3 -> trouble(h, p, t, me); 4 -> help(h, p, t, me); 5 -> hush(h, p, me); else -> backHome(h, t, me) }
