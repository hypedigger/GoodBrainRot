package com.goodbrainrot.app.ui.popup

import com.goodbrainrot.app.ui.popup.Art.Companion.tint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

// ===========================================================================
// Le livre animé — les personnages : papier embouti, bras et tête articulés, yeux qui clignent. Hauteur : environ 1.
// Tous sont dessinés pour l'appli.
// ===========================================================================

/** Le héros qui ressemble à l'enfant : teint, coiffure, couleur des cheveux, lunettes, habit. */
internal class Hero(val skin: Int = 1, val hair: Int = 0, val hairColor: Int = 1, val glasses: Boolean = false, val wear: Int = 0) {
    fun encode() = "$skin,$hair,$hairColor,${if (glasses) 1 else 0},$wear"
    fun with(skin: Int = this.skin, hair: Int = this.hair, hairColor: Int = this.hairColor, glasses: Boolean = this.glasses, wear: Int = this.wear) = Hero(skin, hair, hairColor, glasses, wear)
    companion object {
        val SKINS = intArrayOf(0xFFE0C9, 0xF6C8A2, 0xDDA070, 0xB9764A, 0x8A5232, 0x5E3724)
        val HAIRS = intArrayOf(0xF3CE74, 0xA9643A, 0x5E3A26, 0x2B2230, 0xD9663A, 0xE58FB0)
        val WEARS = intArrayOf(0xFF6F61, 0x3FA7D6, 0xFFC145, 0x6CC08B, 0x9B72CF)
        const val STYLES = 6
        fun decode(s: String?): Hero? {
            val p = s?.split(',')?.map { it.toIntOrNull() ?: return null } ?: return null
            if (p.size != 5) return null
            return Hero(p[0].coerceIn(SKINS.indices), p[1].coerceIn(0, STYLES - 1), p[2].coerceIn(HAIRS.indices), p[3] == 1, p[4].coerceIn(WEARS.indices))
        }
    }
}

internal enum class Kind { BEAR, FOX, RABBIT, MOUSE, MOLE, HEDGEHOG, MARMOT, PENGUIN, OWL, FROG, SQUIRREL, CAT, DUCK, SHEEP }

private class Fur(val body: Int, val light: Int, val dark: Int, val nose: Int = 0x3A2A33)
private fun fur(k: Kind) = when (k) {
    Kind.BEAR -> Fur(0xC98A56, 0xF3D3A6, 0x9C6238)
    Kind.FOX -> Fur(0xF08A3E, 0xFFF1DF, 0xB95A25)
    Kind.RABBIT -> Fur(0xE9DCD3, 0xFFFFFF, 0xC4A99E, 0xE88B9A)
    Kind.MOUSE -> Fur(0xA9AEC2, 0xE9E6F0, 0x7F839C, 0xEE8FA2)
    Kind.MOLE -> Fur(0x6E5A78, 0xB9A5BF, 0x4E3E58, 0xF29AA8)
    Kind.HEDGEHOG -> Fur(0xF1D3AA, 0xFBEBD0, 0x7A5236)
    Kind.MARMOT -> Fur(0xB98B5E, 0xEBD0A3, 0x86603C)
    Kind.PENGUIN -> Fur(0x3E4C78, 0xFFFFFF, 0x2C3760, 0xFFA63D)
    Kind.OWL -> Fur(0xA8715A, 0xF4DDB8, 0x7B4C3D, 0xFFB03A)
    Kind.FROG -> Fur(0x74BE58, 0xDDF2A8, 0x4B8F3D, 0x2F6B33)
    Kind.SQUIRREL -> Fur(0xD9733A, 0xFBE3C2, 0xA54F24)
    Kind.CAT -> Fur(0x8E93A8, 0xF2EFF2, 0x646980, 0xEE8FA2)
    Kind.DUCK -> Fur(0xFFD65A, 0xFFEBA0, 0xE9AE2E, 0xFF9436)
    Kind.SHEEP -> Fur(0xFBF6EC, 0xFFFFFF, 0x6B5560, 0x4A3A44)
}

/** Yeux : blanc bombé, pupille vernie, éclat ; paupière qui descend ([shut] : endormi). */
private fun NodeMaker.eyes(dx: Float, y: Float, z: Float, r: Float, lid: Int, phase: Float, white: Boolean = false, asleep: Boolean = false) {
    val look = phase * 1.7f
    for (s in intArrayOf(-1, 1)) part(s * dx, y, z, anim = { c ->
        val t = (c.time + phase) % 4.1f; val blink = if (t < 0.16f) abs(t - 0.08f) / 0.08f else 1f
        sy = max(0.12f, blink * (1f - 0.88f * (if (asleep) 1f else c.calm)))
    }) {
        art { if (white) shiny(0.3f) { dome(0f, 0f, r * 1.7f, r * 1.85f, -0.004f, 0.012f, 0xFFFFFF) } }
        part(0f, 0f, 0.006f, anim = { c -> x = sin(c.time * 0.7f + look) * r * 0.18f }) { art { shiny(1f) { dome(0f, 0f, r, r * 1.18f, 0f, 0.014f, 0x2A1D2B, n = 18) }; lit(0.6f) { dome(r * 0.32f, r * 0.45f, r * 0.34f, r * 0.34f, 0.011f, 0.005f, 0xFFFFFF, n = 10) } } }
    }
    if (!asleep) return
    art { for (s in intArrayOf(-1, 1)) cut(Cut.stroke(Cut.line(s * dx - r * 1.2f, y - r * 0.1f, s * dx, y - r * 0.7f, s * dx + r * 1.2f, y - r * 0.1f), r * 0.42f), z + 0.012f, tint(lid, 0x2A1D2B, 0.75f), th = 0.004f, bevel = 0.002f) }
}

private fun Art.smile(y: Float, z: Float, w: Float, c: Int = 0x5A3038) = cut(Cut.stroke(Cut.line(-w, y, -w * 0.5f, y - w * 0.42f, 0f, y - w * 0.52f, w * 0.5f, y - w * 0.42f, w, y), w * 0.24f), z, c, th = 0.004f, bevel = 0.002f)
private fun Art.cheeks(dx: Float, y: Float, z: Float, r: Float, c: Int = 0xF78FA0) { for (s in intArrayOf(-1, 1)) dome(s * dx, y, r, r * 0.8f, z, 0.007f, c, n = 14) }

/** Ce que fait le personnage quand on le touche ([k] : son ressort), et sa respiration. */
private fun hop(k: Int, base: Float, phase: Float): Node.(Ctx) -> Unit = { c ->
    val j = c[k]; y = base + max(0f, j) * 0.16f; val b = c.wave(1.9f, phase) * 0.012f
    sy = sx * (1f + b + j * 0.10f); sx *= 1f - j * 0.08f; rz = c.wave(1.1f, phase + 1f) * 1.2f + j * 5f
}

/**
 * Un animal debout. [asleep] : endormi ; [wave] : lève la patte ; [scarf] : couleur d'écharpe ; [cap] : bonnet de nuit ;
 * [poke] : ressort déjà créé, pour qu'un autre morceau de la page réagisse avec lui.
 */
internal fun NodeMaker.critter(kind: Kind, x: Float, y: Float, z: Float, s: Float, poke: Int = newPoke(), ry: Float = 0f, asleep: Boolean = false, wave: Boolean = false, scarf: Int = 0, cap: Int = 0, sound: Int = Snd.POP, delay: Float = -1f, hold: (NodeMaker.() -> Unit)? = null) {
    val f = fur(kind); val phase = x * 7f + z * 3f + s * 11f + kind.ordinal
    val hopping = hop(poke, y, phase)
    part(x, y, z, ry = ry, s = s, anim = { c -> hopping(this, c); if (delay >= 0f) { val q = c.pop(delay); sy *= q; sx *= 0.6f + 0.4f * q } }) {
        touch(poke, 0f, 0.48f, 0.34f, 0.5f, 0.08f, sound = sound, fx = if (asleep) Fx.STARS else Fx.HEARTS)
        // ---- queue, dos
        when (kind) {
            Kind.FOX -> part(0.16f, 0.14f, -0.05f, anim = { c -> rz = c.wave(2.3f, phase) * 8f + c[poke] * 20f }) { art { cut(Cut.curve(0f, -0.06f, 0.2f, -0.05f, 0.34f, 0.12f, 0.32f, 0.34f, 0.2f, 0.42f, 0.14f, 0.24f, 0.02f, 0.10f), 0f, f.body, f.body, 0.02f); cut(Cut.curve(0.34f, 0.2f, 0.32f, 0.34f, 0.2f, 0.42f, 0.17f, 0.3f, 0.24f, 0.28f), 0.018f, f.light, th = 0.008f) } }
            Kind.SQUIRREL -> part(0.12f, 0.1f, -0.06f, anim = { c -> rz = c.wave(1.8f, phase) * 5f + c[poke] * 16f }) { art { cut(Cut.curve(0f, -0.02f, 0.22f, 0f, 0.36f, 0.22f, 0.34f, 0.55f, 0.18f, 0.7f, 0.06f, 0.6f, 0.18f, 0.44f, 0.12f, 0.2f), 0f, f.body, tint(f.body, f.light, 0.5f), 0.025f) } }
            Kind.CAT -> part(0.18f, 0.08f, -0.05f, anim = { c -> rz = c.wave(1.4f, phase) * 10f }) { art { cut(Cut.stroke(Cut.line(0f, 0f, 0.16f, 0.04f, 0.2f, 0.2f, 0.14f, 0.34f, 0.2f, 0.44f), 0.08f, 0.06f), 0f, f.body, f.dark, 0.02f) } }
            Kind.MOUSE -> part(0.14f, 0.06f, -0.05f, anim = { c -> rz = c.wave(1.9f, phase) * 9f }) { art { cut(Cut.stroke(Cut.line(0f, 0f, 0.18f, -0.02f, 0.3f, 0.1f, 0.26f, 0.24f), 0.045f, 0.02f), 0f, 0xEFA9B4, th = 0.012f) } }
            Kind.HEDGEHOG -> art { val n = 15; val p = FloatArray(n * 4 + 4); for (i in 0..n * 2) { val a = -0.35f + (PI.toFloat() + 0.7f) * i / (n * 2f); val r = if (i % 2 == 0) 0.44f else 0.56f; p[i * 2] = kotlin.math.cos(a) * r * 0.88f; p[i * 2 + 1] = 0.47f + sin(a) * r }
                p[n * 4 + 2] = 0f; p[n * 4 + 3] = 0.1f; cut(Cut.round(p, 0.12f, 2), -0.07f, f.dark, 0xA8794F, 0.03f); cut(Cut.move(Cut.round(p, 0.12f, 2), 0f, 0.05f, 0.88f), -0.04f, 0x8E6343, 0xBE8F62, 0.02f) }
            else -> {}
        }
        // ---- pieds, corps
        art {
            val foot = when (kind) { Kind.PENGUIN, Kind.DUCK, Kind.OWL -> f.nose; Kind.SHEEP -> f.dark; else -> tint(f.body, f.dark, 0.35f) }
            for (q in intArrayOf(-1, 1)) dome(q * 0.11f, 0.035f, 0.10f, 0.05f, 0.03f, 0.055f, foot, n = 18)
            if (kind == Kind.SHEEP) puff(Cut.cloud(0f, 0.2f, 0.27f, 0.28f, 7, 3), 0f, 0.3f, 0f, 0.07f, 0xE9E0D2, f.body)
            else dome(0f, 0.27f, if (kind == Kind.PENGUIN || kind == Kind.OWL) 0.25f else 0.21f, 0.25f, 0f, 0.07f, tint(f.body, f.dark, 0.25f), f.body)
            if (kind != Kind.SHEEP) dome(0f, 0.23f, 0.145f, 0.185f, 0.045f, 0.035f, f.light, n = 24)
            if (kind == Kind.OWL) for (r in 0..2) for (q in -1..1) cut(Cut.curve(q * 0.08f - 0.03f, 0.3f - r * 0.07f, q * 0.08f, 0.265f - r * 0.07f, q * 0.08f + 0.03f, 0.3f - r * 0.07f), 0.078f, 0xD9A878, th = 0.004f, bevel = 0.002f)
        }
        // ---- bras
        val arm = when (kind) { Kind.SHEEP -> f.dark; Kind.PENGUIN, Kind.DUCK -> tint(f.body, f.dark, 0.3f); else -> tint(f.body, f.dark, 0.12f) }
        for (q in intArrayOf(-1, 1)) part(q * 0.185f, 0.40f, 0.05f, anim = { c ->
            val up = if (wave && q > 0) 118f + c.wave(6f, phase) * 16f * (1f - c.calm) else if (hold != null) 34f else 16f + c.wave(1.6f, phase + q) * 4f
            rz = q * (up + max(0f, c[poke]) * 70f)
        }) { art { val fat = if (kind == Kind.PENGUIN || kind == Kind.OWL || kind == Kind.DUCK) 0.075f else 0.058f; dome(0f, -0.115f, fat, 0.135f, 0f, 0.05f, arm, n = 20) } }
        if (hold != null) part(0f, 0.27f, 0.12f) { hold() }
        if (scarf != 0) art { cut(Cut.curve(-0.2f, 0.47f, 0f, 0.42f, 0.2f, 0.47f, 0.19f, 0.54f, 0f, 0.49f, -0.19f, 0.54f), 0.07f, scarf, tint(scarf, 0xFFFFFF, 0.25f), 0.025f); cut(Cut.roundRect(0.08f, 0.25f, 0.16f, 0.46f, 0.02f), 0.085f, tint(scarf, 0, 0.1f), scarf, 0.012f) }
        // ---- tête
        part(0f, 0.50f, 0.02f, anim = { c -> rz = c.wave(0.9f, phase * 1.3f) * 3f + c[poke] * -7f - (if (asleep) 9f else 9f * c.calm); rx = (if (asleep) 8f else 8f * c.calm) }) {
            head(kind, f, phase, asleep, poke)
            if (cap != 0) part(0.02f, 0.42f, 0.05f, rz = -12f, anim = { c -> rz += c.wave(1.2f, phase) * 2f }) { art {
                cut(Cut.curve(-0.24f, 0f, 0f, 0.05f, 0.24f, 0f, 0.17f, 0.16f, 0.24f, 0.27f, 0.36f, 0.24f, 0.33f, 0.31f, 0.18f, 0.36f, 0f, 0.27f, -0.16f, 0.16f), 0f, cap, tint(cap, 0xFFFFFF, 0.3f), 0.03f)
                cut(Cut.stroke(Cut.line(-0.25f, 0f, 0f, 0.035f, 0.25f, 0f), 0.075f), 0.022f, 0xFFF6E8, th = 0.022f); dome(0.36f, 0.25f, 0.05f, 0.05f, 0.02f, 0.04f, 0xFFF6E8, n = 14) } }
        }
    }
}

private fun NodeMaker.head(kind: Kind, f: Fur, phase: Float, asleep: Boolean, poke: Int) {
    fun ear(anim: Float, x: Float, y: Float, rz: Float, b: Art.() -> Unit) { for (q in intArrayOf(-1, 1)) part(q * x, y, -0.015f, rz = -q * rz, anim = { c -> this.rz += q * (c.wave(1.3f, phase + q) * anim + c[poke] * 14f) }) { art { b() } } }
    when (kind) {
        Kind.BEAR, Kind.MARMOT -> ear(1.5f, 0.21f, 0.36f, 12f) { dome(0f, 0.02f, 0.085f, 0.085f, 0f, 0.035f, f.body); dome(0f, 0.015f, 0.05f, 0.05f, 0.025f, 0.02f, if (kind == Kind.BEAR) f.light else f.dark) }
        Kind.MOUSE -> ear(2f, 0.22f, 0.36f, 10f) { dome(0f, 0.05f, 0.135f, 0.135f, 0f, 0.035f, f.body); dome(0f, 0.045f, 0.088f, 0.09f, 0.026f, 0.018f, 0xF5B9C3) }
        Kind.FOX, Kind.CAT, Kind.SQUIRREL -> ear(2.5f, 0.17f, 0.36f, 12f) { val h = if (kind == Kind.SQUIRREL) 0.2f else 0.17f
            cut(Cut.round(floatArrayOf(-0.095f, -0.06f, 0.095f, -0.06f, 0.02f, h), 0.2f), 0f, f.body, if (kind == Kind.CAT) f.body else f.dark, 0.028f); cut(Cut.round(floatArrayOf(-0.052f, -0.04f, 0.052f, -0.04f, 0.012f, h * 0.62f), 0.2f), 0.026f, if (kind == Kind.CAT) 0xF5B9C3 else f.light, th = 0.008f) }
        Kind.RABBIT -> ear(4f, 0.10f, 0.42f, 9f) { cut(Cut.curve(-0.055f, -0.05f, 0.055f, -0.05f, 0.08f, 0.16f, 0.03f, 0.36f, -0.03f, 0.36f, -0.08f, 0.16f), 0f, f.body, 0xFFFFFF, 0.03f); cut(Cut.curve(-0.026f, -0.02f, 0.026f, -0.02f, 0.04f, 0.16f, 0.012f, 0.29f, -0.012f, 0.29f, -0.04f, 0.16f), 0.028f, 0xF7B8C2, th = 0.008f) }
        Kind.OWL -> ear(1.5f, 0.17f, 0.38f, 22f) { cut(Cut.round(floatArrayOf(-0.07f, -0.05f, 0.07f, -0.05f, 0.02f, 0.14f), 0.25f), 0f, f.dark, th = 0.028f) }
        Kind.SHEEP -> ear(3f, 0.2f, 0.22f, 100f) { dome(0f, 0.05f, 0.05f, 0.10f, 0f, 0.03f, f.dark, n = 18) }
        else -> {}
    }
    art {
        when (kind) {
            Kind.SHEEP -> { dome(0f, 0.18f, 0.185f, 0.20f, 0.02f, 0.09f, f.dark, tint(f.dark, 0xFFFFFF, 0.15f)); puff(Cut.cloud(0f, 0.32f, 0.2f, 0.13f, 6, 5), 0f, 0.36f, 0.05f, 0.08f, f.body) }
            Kind.HEDGEHOG -> { dome(0f, 0.17f, 0.235f, 0.205f, 0.0f, 0.10f, f.body, f.light) }
            Kind.PENGUIN -> { dome(0f, 0.20f, 0.265f, 0.245f, 0f, 0.10f, f.body); for (q in intArrayOf(-1, 1)) dome(q * 0.085f, 0.18f, 0.125f, 0.15f, 0.055f, 0.045f, f.light) }
            Kind.OWL -> { dome(0f, 0.20f, 0.28f, 0.245f, 0f, 0.09f, f.body); for (q in intArrayOf(-1, 1)) dome(q * 0.115f, 0.215f, 0.135f, 0.14f, 0.055f, 0.03f, f.light) }
            Kind.FROG -> { dome(0f, 0.15f, 0.28f, 0.19f, 0f, 0.10f, f.body, tint(f.body, 0xFFFFFF, 0.15f)); for (q in intArrayOf(-1, 1)) dome(q * 0.15f, 0.31f, 0.095f, 0.095f, 0.01f, 0.07f, f.body) }
            else -> dome(0f, 0.20f, 0.265f, 0.235f, 0f, 0.10f, f.body, tint(f.body, 0xFFFFFF, 0.12f))
        }
        when (kind) {
            Kind.FOX -> for (q in intArrayOf(-1, 1)) puff(Cut.ccw(Cut.smooth(floatArrayOf(0f, 0.02f, q * 0.13f, 0.03f, q * 0.24f, 0.17f, q * 0.13f, 0.17f, 0f, 0.13f))), q * 0.11f, 0.1f, 0.068f, 0.028f, f.light)
            Kind.CAT, Kind.SQUIRREL, Kind.MARMOT, Kind.RABBIT, Kind.MOUSE -> dome(0f, 0.095f, 0.125f, 0.082f, 0.082f, 0.034f, f.light)
            Kind.BEAR -> dome(0f, 0.105f, 0.115f, 0.085f, 0.085f, 0.045f, f.light)
            Kind.MOLE -> dome(0f, 0.11f, 0.10f, 0.08f, 0.085f, 0.05f, f.light)
            else -> {}
        }
        // museau, bec
        shiny(0.8f) { when (kind) {
            Kind.PENGUIN, Kind.OWL -> cut(Cut.round(floatArrayOf(-0.045f, 0.165f, 0f, 0.075f, 0.045f, 0.165f), 0.25f), 0.09f, f.nose, tint(f.nose, 0xFFFFFF, 0.2f), 0.035f, bevel = 0.012f)
            Kind.DUCK -> dome(0f, 0.13f, 0.12f, 0.05f, 0.09f, 0.06f, f.nose, tint(f.nose, 0xFFFFFF, 0.25f))
            Kind.FROG -> {}
            Kind.MOLE -> dome(0f, 0.135f, 0.045f, 0.038f, 0.128f, 0.03f, f.nose, n = 16)
            else -> dome(0f, if (kind == Kind.HEDGEHOG) 0.13f else 0.145f, 0.036f, 0.027f, if (kind == Kind.HEDGEHOG) 0.098f else 0.112f, 0.024f, f.nose, n = 16)
        } }
        when (kind) {
            Kind.PENGUIN, Kind.OWL, Kind.DUCK -> {}
            Kind.FROG -> smile(0.13f, 0.098f, 0.12f, f.nose)
            else -> smile(0.085f, if (kind == Kind.BEAR || kind == Kind.MOLE) 0.126f else 0.112f, 0.042f)
        }
        cheeks(if (kind == Kind.FROG) 0.19f else 0.165f, 0.13f, 0.073f, 0.038f)
    }
    val e = when (kind) { Kind.OWL -> 0.115f; Kind.FROG -> 0.15f; Kind.PENGUIN -> 0.085f; Kind.SHEEP -> 0.08f; else -> 0.105f }
    eyes(e, when (kind) { Kind.FROG -> 0.32f; Kind.OWL -> 0.225f; Kind.SHEEP -> 0.19f; else -> 0.215f }, when (kind) { Kind.FROG -> 0.075f; Kind.SHEEP -> 0.1f; else -> 0.084f }, if (kind == Kind.OWL) 0.042f else 0.03f, if (kind == Kind.SHEEP) 0xFFFFFF else f.body, phase, white = kind == Kind.FROG || kind == Kind.SHEEP, asleep = asleep)
}

/** L'enfant, héros de l'histoire. */
internal fun NodeMaker.child(h: Hero, x: Float, y: Float, z: Float, s: Float, poke: Int = newPoke(), ry: Float = 0f, asleep: Boolean = false, wave: Boolean = false, pyjama: Boolean = false, delay: Float = -1f, hold: (NodeMaker.() -> Unit)? = null) {
    val skin = Hero.SKINS[h.skin]; val hair = Hero.HAIRS[h.hairColor]; val wear = Hero.WEARS[h.wear]; val phase = 2.3f + x * 5f
    val dark = tint(skin, 0x7A3418, 0.22f); val pants = if (pyjama) wear else tint(wear, 0x2E3F6E, 0.72f)
    val hopping = hop(poke, y, phase)
    part(x, y, z, ry = ry, s = s, anim = { c -> hopping(this, c); if (delay >= 0f) { val q = c.pop(delay); sy *= q; sx *= 0.6f + 0.4f * q } }) {
        touch(poke, 0f, 0.5f, 0.32f, 0.52f, 0.08f, fx = Fx.HEARTS)
        // cheveux longs derrière la tête
        if (h.hair == 1 || h.hair == 5) part(0f, 0.50f, -0.03f, anim = { c -> rz = c.wave(0.9f, phase) * 2.5f }) { art {
            if (h.hair == 1) cut(Cut.curve(-0.27f, 0.2f, -0.29f, -0.02f, -0.2f, -0.12f, 0f, -0.08f, 0.2f, -0.12f, 0.29f, -0.02f, 0.27f, 0.2f, 0.18f, 0.42f, -0.18f, 0.42f), 0f, tint(hair, 0, 0.18f), hair, 0.05f)
            else for (q in intArrayOf(-1, 1)) dome(q * 0.27f, 0.12f, 0.105f, 0.16f, 0f, 0.07f, tint(hair, 0, 0.12f), hair) } }
        art {
            for (q in intArrayOf(-1, 1)) { cut(Cut.roundRect(q * 0.075f - 0.058f, 0.03f, q * 0.075f + 0.058f, 0.2f, 0.03f), 0f, pants, th = 0.05f, bevel = 0.016f); dome(q * 0.085f, 0.032f, 0.085f, 0.045f, 0.03f, 0.05f, if (pyjama) 0xFFF1E0 else 0x6B4636, n = 18) }
            puff(Cut.curve(-0.19f, 0.15f, 0f, 0.125f, 0.19f, 0.15f, 0.165f, 0.33f, 0.11f, 0.46f, -0.11f, 0.46f, -0.165f, 0.33f), 0f, 0.29f, 0f, 0.075f, wear, tint(wear, 0xFFFFFF, 0.16f))
            if (pyjama) for (i in 0..5) dome(-0.09f + (i % 3) * 0.09f, 0.23f + (i / 3) * 0.1f, 0.014f, 0.014f, 0.062f, 0.009f, 0xFFF6E8, n = 8)
            else { cut(Cut.star(0f, 0.29f, 0.06f), 0.066f, 0xFFF6E8, th = 0.012f); cut(Cut.curve(-0.11f, 0.45f, 0f, 0.40f, 0.11f, 0.45f, 0.07f, 0.48f, -0.07f, 0.48f), 0.045f, 0xFFF6E8, th = 0.02f) }
        }
        for (q in intArrayOf(-1, 1)) part(q * 0.155f, 0.42f, 0.04f, anim = { c ->
            val up = if (wave && q > 0) 122f + c.wave(6f, phase) * 15f * (1f - c.calm) else if (hold != null) 30f else 14f + c.wave(1.5f, phase + q) * 4f
            rz = q * (up + max(0f, c[poke]) * 80f)
        }) { art { dome(0f, -0.10f, 0.055f, 0.13f, 0f, 0.05f, wear, tint(wear, 0xFFFFFF, 0.12f), n = 20); dome(0f, -0.215f, 0.043f, 0.043f, 0.005f, 0.045f, skin, n = 16) } }
        if (hold != null) part(0f, 0.24f, 0.11f) { hold() }
        part(0f, 0.49f, 0.02f, anim = { c -> rz = c.wave(0.9f, phase) * 3f - c[poke] * 7f - (if (asleep) 8f else 8f * c.calm); rx = if (asleep) 8f else 8f * c.calm }) {
            art {
                for (q in intArrayOf(-1, 1)) dome(q * 0.235f, 0.17f, 0.045f, 0.055f, 0f, 0.04f, dark, skin, n = 16)
                dome(0f, 0.20f, 0.24f, 0.225f, 0f, 0.10f, skin, tint(skin, 0xFFFFFF, 0.1f))
                dome(0f, 0.145f, 0.024f, 0.02f, 0.094f, 0.016f, dark, n = 12)
                smile(0.095f, 0.088f, 0.05f, 0x9A3B45); cheeks(0.145f, 0.125f, 0.078f, 0.04f, tint(skin, 0xF4617A, 0.45f))
                hairdo(h.hair, hair)
                if (h.glasses) for (q in intArrayOf(-1, 1)) { val rr = 0.068f; val p = FloatArray(26 * 2) { val a = (it / 2) * 2f * PIF / 25f; if (it % 2 == 0) q * 0.092f + rr * kotlin.math.cos(a) else 0.2f + rr * sin(a) }
                    shiny(0.9f) { cut(Cut.stroke(p, 0.016f), 0.108f, 0x3B4A8C, th = 0.008f, bevel = 0.003f) } }
            }
            eyes(0.092f, 0.2f, 0.088f, 0.029f, skin, phase, asleep = asleep)
        }
    }
}

private fun Art.hairdo(style: Int, c: Int) {
    val hi = tint(c, 0xFFFFFF, 0.22f)
    when (style) {
        0 -> { // mèches courtes
            cut(Cut.curve(-0.25f, 0.2f, -0.2f, 0.31f, -0.1f, 0.285f, -0.03f, 0.33f, 0.06f, 0.285f, 0.14f, 0.32f, 0.22f, 0.27f, 0.25f, 0.2f, 0.27f, 0.32f, 0.17f, 0.46f, 0.02f, 0.49f, -0.16f, 0.46f, -0.27f, 0.33f), 0.03f, c, hi, 0.065f, bevel = 0.016f)
            for (i in 0..2) cut(Cut.round(floatArrayOf(-0.1f + i * 0.09f, 0.42f, 0f + i * 0.09f, 0.42f, 0.0f + i * 0.08f, 0.55f), 0.2f), 0.03f, hi, th = 0.04f, bevel = 0.012f)
        }
        1 -> cut(Cut.curve(-0.265f, 0.1f, -0.22f, 0.24f, -0.1f, 0.33f, 0.05f, 0.3f, 0.19f, 0.25f, 0.265f, 0.1f, 0.285f, 0.3f, 0.17f, 0.46f, 0f, 0.48f, -0.17f, 0.46f, -0.285f, 0.3f), 0.03f, c, hi, 0.068f, bevel = 0.016f)
        2 -> { // boucles
            for (i in 0..8) { val a = -0.12f + (PIF + 0.24f) * i / 8f; dome(kotlin.math.cos(a) * 0.225f, 0.235f + sin(a) * 0.19f, 0.088f, 0.088f, 0.01f, 0.085f, c, hi, n = 18) }
            for (i in 0..4) { val a = 0.5f + (PIF - 1f) * i / 4f; dome(kotlin.math.cos(a) * 0.15f, 0.27f + sin(a) * 0.11f, 0.07f, 0.065f, 0.055f, 0.06f, c, hi, n = 16) }
        }
        3 -> { // rasé de près
            cut(Cut.curve(-0.235f, 0.22f, -0.17f, 0.315f, 0f, 0.335f, 0.17f, 0.315f, 0.235f, 0.22f, 0.24f, 0.32f, 0.14f, 0.425f, 0f, 0.445f, -0.14f, 0.425f, -0.24f, 0.32f), 0.03f, c, hi, 0.055f, bevel = 0.014f)
        }
        4 -> { // chignon
            cut(Cut.curve(-0.255f, 0.18f, -0.19f, 0.3f, 0f, 0.35f, 0.19f, 0.3f, 0.255f, 0.18f, 0.27f, 0.32f, 0.15f, 0.45f, 0f, 0.47f, -0.15f, 0.45f, -0.27f, 0.32f), 0.03f, c, hi, 0.062f, bevel = 0.016f)
            dome(0f, 0.53f, 0.105f, 0.095f, 0f, 0.085f, c, hi); cut(Cut.roundRect(-0.075f, 0.445f, 0.075f, 0.475f, 0.012f), 0.06f, 0xFF7A8A, th = 0.02f)
        }
        else -> { // deux couettes
            cut(Cut.curve(-0.255f, 0.2f, -0.2f, 0.31f, -0.01f, 0.375f, 0.01f, 0.375f, 0.2f, 0.31f, 0.255f, 0.2f, 0.27f, 0.32f, 0.15f, 0.455f, 0f, 0.475f, -0.15f, 0.455f, -0.27f, 0.32f), 0.03f, c, hi, 0.062f, bevel = 0.016f)
            for (q in intArrayOf(-1, 1)) dome(q * 0.265f, 0.285f, 0.036f, 0.036f, 0.02f, 0.05f, 0xFF7A8A, n = 12)
        }
    }
}
