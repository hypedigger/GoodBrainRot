package com.goodbrainrot.app.ui.mirror

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.mirror.BeastGeo.pal

/** Où est le visage sur la tête (repère de la tête, z vers l'enfant), de quelles couleurs, et de quel genre. */
internal class FacePlan(
    val eyeX: Float, val eyeY: Float, val eyeRX: Float, val eyeRY: Float,
    val mouthY: Float, val mouthW: Float, val mouthZ: Float, val noseY: Float,
    val browX: Float, val browY: Float, val brow: FloatArray, val whiskers: Float = 0f,
    /** L'iris (rouge, vert, bleu) et sa taille dans l'œil ; 0 : un œil tout sombre. */
    val iris: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
    /** La pupille : taille dans l'œil, étirement en largeur et en hauteur (1, 1 : ronde). */
    val pupil: FloatArray = floatArrayOf(0.5f, 1f, 1f),
    /** Les deux bosses de la lèvre du haut, comme un chat (0 : une bouche lisse) ; 1 : un trait relie le nez à la bouche. */
    val lobes: Float = 0.040f, val noseLine: Float = 1f,
    /** Dents : combien, et de quelle longueur. */
    val teeth: Float = 0f, val fang: Float = 0f,
    /** Joues : place, force. */
    val cheekX: Float = 0.475f, val cheekUp: Float = 0.135f, val blush: Float = 1f,
    /** De combien la mâchoire descend. */
    val jaw: Float = 0.21f,
    /** Les lèvres roses du bisou ; la paupière fermée claire, sur un pelage noir. */
    val lips: Float = 1f, val lash: Float = 0f
)

/** De quoi l'animal est fait : genre ([FUR]…), finesse, force du relief, force des marbrures. */
internal object Coat {
    const val FUR = 1f; const val SCALES = 2f; const val FEATHERS = 3f; const val SKIN = 4f
    val fur = floatArrayOf(FUR, 34f, 1f, 0f); val plush = floatArrayOf(FUR, 26f, 1.15f, 0f); val feathers = floatArrayOf(FEATHERS, 9f, 1f, 0f)
    val skin = floatArrayOf(SKIN, 13f, 0.55f, 0.22f); val frog = floatArrayOf(SKIN, 26f, 0.55f, 0.30f); val scales = floatArrayOf(SCALES, 14f, 0.80f, 0.35f)
}

/** Une pièce accrochée en ([x], [y], [z]) ; [k] : sa taille. */
internal class Hook(val mesh: String, val x: Float, val y: Float, val z: Float, val k: Float = 1f, val colors: FloatArray? = null)

/**
 * Comment l'animal est monté. [up], [ahead] : la tête, plus haute ou plus en avant que d'habitude ; [size] : sa taille.
 * [ears] : accrochées à la tête, la gauche en miroir ; [perk] : de combien elles se dressent, [flap] : de combien elles battent.
 * [maneFollows] : 1, la crinière tient à la tête ; 0, au corps. [shot] : le portrait, milieu et hauteur cadrée.
 */
internal class BeastPlan(
    val face: FacePlan, val colors: FloatArray, val coat: FloatArray, val body: String, val arm: Hook, val tail: Hook?,
    val ears: Hook? = null, val perk: Float = 0.30f, val flap: Float = 0f,
    val mane: Hook? = null, val maneFollows: Float = 1f, val maneOpens: Float = 0.03f,
    val up: Float = 0f, val ahead: Float = 0f, val size: Float = 1f, val shot: FloatArray = floatArrayOf(0.10f, 2.02f)
)

/** Le rugissement des grosses bêtes de l'appli (Sfx « vv_roar »). */
internal const val ROAR = "roar"

/** Les animaux du miroir, dans l'ordre des boutons. [cry] : son cri, déjà dans l'appli ; [rate] : plus grave ou plus aigu. */
internal enum class Beast(@StringRes val title: Int, @DrawableRes val icon: Int, val head: String, val cry: String?, val rate: Float = 1f) {
    LION(R.string.animal_lion, R.drawable.mirror_lion, "mi_lion_head", "lion"),
    ELEPHANT(R.string.animal_elephant, R.drawable.mirror_elephant, "mi_elephant_head", "elephant"),
    PANDA(R.string.mirror_panda, R.drawable.mirror_panda, "mi_panda_head", "bear"),
    TREX(R.string.mirror_trex, R.drawable.mirror_trex, "mi_trex_head", ROAR, 0.9f),
    MONKEY(R.string.animal_monkey, R.drawable.mirror_monkey, "mi_monkey_head", "monkey"),
    OWL(R.string.animal_owl, R.drawable.mirror_owl, "mi_owl_head", "owl"),
    TRICERATOPS(R.string.mirror_triceratops, R.drawable.mirror_triceratops, "mi_tri_head", ROAR, 1.1f),
    FOX(R.string.mirror_fox, R.drawable.mirror_fox, "mi_fox_head", null),
    WOLF(R.string.animal_wolf, R.drawable.mirror_wolf, "mi_wolf_head", "wolf"),
    STEGOSAURUS(R.string.mirror_stegosaurus, R.drawable.mirror_stegosaurus, "mi_stego_head", ROAR, 1.35f),
    FROG(R.string.animal_frog, R.drawable.mirror_frog, "mi_frog_head", "frog"),
    BRACHIOSAURUS(R.string.mirror_brachiosaurus, R.drawable.mirror_brachiosaurus, "mi_long_head", "whale");

    val plan: BeastPlan by lazy { BeastPlans.of(this) }
    val mane: String? get() = plan.mane?.mesh
    /** Tout ce qu'il faut sculpter avant de le montrer. */
    val meshes: List<String> get() = (listOfNotNull(head, plan.body, plan.arm.mesh, plan.tail?.mesh, plan.ears?.mesh, plan.mane?.mesh) + when (this) { ELEPHANT -> listOf(BeastZoo.TRUNK); OWL -> listOf(BeastZoo.BEAK); FROG -> listOf(BeastZoo.SAC); else -> emptyList() })
}

private object BeastPlans {
    private fun rgb(c: Int, k: Float) = floatArrayOf((c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f, k)
    private fun ink(c: Int) = floatArrayOf((c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f)
    private const val SX = BeastGeo.SHOULDER_X; private const val SY = BeastGeo.SHOULDER_Y

    fun of(b: Beast): BeastPlan = when (b) {
        Beast.LION -> BeastPlan(
            FacePlan(0.255f, 0.135f, 0.092f, 0.122f, -0.245f, 0.250f, 0.72f, -0.075f, 0.265f, 0.365f, ink(0x6B2B1A), 1f),
            pal(0xFFC23C to 0.9f, 0xFFE3AE to 0.7f, 0x5A2A20 to 1.5f, 0xF09A3A to 0.6f, 0x8E3A1E to 0.8f), Coat.fur, "mi_lion_body", Hook("mi_lion_arm", SX, SY, 0.08f), Hook("mi_lion_tail", 0.05f, 0.40f, -0.30f),
            mane = Hook("mi_lion_mane", 0f, 0f, 0f, colors = pal(0xE2551E to 1.0f)), shot = floatArrayOf(0.02f, 2.44f))
        Beast.FOX -> BeastPlan(
            FacePlan(0.300f, 0.085f, 0.092f, 0.120f, -0.250f, 0.235f, 0.74f, -0.120f, 0.290f, 0.320f, ink(0x4D211F)),
            pal(0xFF7426 to 0.9f, 0xFFF6EC to 0.7f, 0x3A2226 to 1.4f, 0xFFD9CC to 0.5f, 0x27B4C6 to 0.8f, 0x4A2A2C to 0.8f), Coat.fur, "mi_fox_body", Hook("mi_fox_arm", SX, SY, 0.08f), Hook("mi_fox_tail", 0.05f, 0.40f, -0.30f), shot = floatArrayOf(0.16f, 2.02f))
        Beast.ELEPHANT -> BeastPlan(
            FacePlan(0.285f, 0.120f, 0.080f, 0.106f, -0.420f, 0.205f, 0.52f, -0.300f, 0.285f, 0.330f, ink(0x5B6C96), lobes = 0f, noseLine = 0f, cheekX = 0.44f, cheekUp = 0.24f, jaw = 0.17f),
            pal(0x96ABD0 to 0.8f, 0xC3D1EA to 0.7f, 0xFFF1D8 to 1.35f, 0xF3A9B9 to 0.6f, 0x65779F to 0.8f), Coat.skin, "mi_elephant_body", Hook(BeastZoo.STUMP, 0.38f, 1.04f, 0.08f), Hook("mi_elephant_tail", 0.10f, 0.52f, -0.38f),
            ears = Hook("mi_elephant_ear", 0.50f, 0.10f, -0.08f), perk = 0.16f, flap = 0.55f, shot = floatArrayOf(0.00f, 2.66f))
        Beast.PANDA -> BeastPlan(
            FacePlan(0.280f, 0.090f, 0.088f, 0.104f, -0.250f, 0.205f, 0.67f, -0.105f, 0.270f, 0.385f, ink(0x3A3440), iris = rgb(0x7A4A2C, 0.90f), pupil = floatArrayOf(0.62f, 1f, 1f), cheekX = 0.52f, cheekUp = 0.055f, lash = 1f),
            pal(0xFFF7EA to 0.8f, 0xFFFFFF to 0.7f, 0x2B2530 to 1.6f, 0x3B3543 to 0.8f, 0xB98F9E to 0.6f), Coat.plush, "mi_panda_body",
            Hook("mi_lion_arm", 0.37f, SY, 0.08f, colors = pal(0x3B3543 to 0.8f, 0x3B3543 to 0.8f, 0x2B2530 to 1.6f, 0xB98F9E to 0.6f, 0xD9A3AE to 0.6f)), Hook("mi_panda_tail", 0f, 0.46f, -0.40f),
            ears = Hook("mi_panda_ear", 0.515f, 0.455f, -0.02f), perk = 0.22f, shot = floatArrayOf(0.02f, 1.86f))
        Beast.MONKEY -> BeastPlan(
            FacePlan(0.215f, 0.125f, 0.088f, 0.116f, -0.270f, 0.285f, 0.61f, -0.075f, 0.215f, 0.345f, ink(0x5E3018), lobes = 0f, noseLine = 0f, cheekX = 0.36f, cheekUp = 0.115f),
            pal(0xA05C32 to 0.9f, 0xFFD2A4 to 0.6f, 0x6A3620 to 0.8f, 0xF6A98A to 0.6f, 0x7A4324 to 0.8f, 0xFFD2A4 to 0.6f), Coat.fur, "mi_monkey_body", Hook("mi_fox_arm", 0.31f, SY, 0.06f), Hook("mi_monkey_tail", 0.05f, 0.40f, -0.30f),
            ears = Hook("mi_monkey_ear", 0.585f, 0.030f, -0.02f), perk = 0.18f, flap = 0.25f, shot = floatArrayOf(0.10f, 2.06f))
        Beast.OWL -> BeastPlan(
            FacePlan(0.265f, 0.035f, 0.150f, 0.158f, -0.225f, 0.085f, 0.60f, -0.200f, 0.300f, 0.360f, ink(0x5A3524), iris = rgb(0xFFA726, 0.86f), pupil = floatArrayOf(0.50f, 1f, 1f), lobes = 0f, noseLine = 0f, cheekX = 0.50f, cheekUp = -0.075f, blush = 0.6f, jaw = 0.075f, lips = 0f),
            pal(0xA87348 to 0.9f, 0xFFE9C8 to 0.7f, 0xFFB02E to 1.45f, 0x744A34 to 0.9f, 0x5A3524 to 0.8f), Coat.feathers, "mi_owl_body", Hook("mi_owl_wing", 0.40f, SY, 0.02f), Hook("mi_owl_tail", 0f, 0.42f, -0.34f),
            ears = Hook("mi_owl_tuft", 0.400f, 0.430f, 0.04f), perk = 0.42f, shot = floatArrayOf(0.13f, 1.92f))
        Beast.WOLF -> BeastPlan(
            FacePlan(0.255f, 0.115f, 0.090f, 0.106f, -0.225f, 0.225f, 0.80f, -0.105f, 0.245f, 0.315f, ink(0x343A4E), iris = rgb(0xFFC23A, 0.90f), pupil = floatArrayOf(0.60f, 1f, 1f), cheekX = 0.46f, cheekUp = 0.085f, blush = 0.7f),
            pal(0x8E9BB4 to 0.9f, 0xFBF7F2 to 0.7f, 0x2B2A36 to 1.5f, 0xF0B4B8 to 0.6f, 0x59647F to 0.9f, 0xFBF7F2 to 0.7f), Coat.fur, "mi_wolf_body", Hook("mi_fox_arm", SX, SY, 0.08f, colors = pal(0x8E9BB4 to 0.9f, 0xFBF7F2 to 0.7f, 0x2B2A36 to 1.5f, 0x4A4658 to 0.6f, 0x59647F to 0.9f, 0xFBF7F2 to 0.7f)), Hook("mi_wolf_tail", 0.05f, 0.42f, -0.30f),
            ears = Hook("mi_wolf_ear", 0.345f, 0.420f, -0.02f), perk = 0.22f, mane = Hook("mi_wolf_ruff", 0f, 0f, 0f), shot = floatArrayOf(-0.02f, 2.40f))
        Beast.FROG -> BeastPlan(
            FacePlan(0.385f, 0.345f, 0.150f, 0.158f, -0.170f, 0.475f, 0.52f, -0.120f, 0.375f, 0.590f, ink(0x2E7A34), iris = rgb(0xF4B32C, 0.88f), pupil = floatArrayOf(0.54f, 0.82f, 1.35f), lobes = 0f, noseLine = 0f, cheekX = 0.58f, cheekUp = 0.115f, blush = 0.55f, jaw = 0.19f),
            pal(0x63BE4B to 0.9f, 0xF0F4BC to 0.8f, 0x2E6B2E to 0.9f, 0xFFB45E to 0.9f, 0x3C9A44 to 0.9f), Coat.frog, "mi_frog_body", Hook("mi_frog_arm", 0.36f, 1.00f, 0.08f), null, shot = floatArrayOf(-0.02f, 1.94f))
        Beast.TREX -> BeastPlan(
            FacePlan(0.300f, 0.235f, 0.098f, 0.116f, -0.200f, 0.345f, 0.74f, -0.120f, 0.300f, 0.405f, ink(0x1B5C60), iris = rgb(0xFFB52E, 0.88f), pupil = floatArrayOf(0.56f, 1f, 1f), lobes = 0f, noseLine = 0f, teeth = 8f, fang = 0.062f, cheekX = 0.46f, cheekUp = 0.080f, blush = 0.35f),
            pal(0x35A98C to 0.9f, 0xF7E7B6 to 0.8f, 0xFFF2DA to 1.30f, 0xFF8A4C to 0.9f, 0x1F7F78 to 0.9f), Coat.scales, "mi_trex_body", Hook(BeastZoo.CLAW, 0.31f, 1.02f, 0.16f, k = 0.66f), Hook("mi_dino_tail", 0.10f, 0.46f, -0.28f), shot = floatArrayOf(0.02f, 1.74f))
        Beast.TRICERATOPS -> BeastPlan(
            FacePlan(0.270f, 0.170f, 0.088f, 0.108f, -0.320f, 0.215f, 0.60f, -0.220f, 0.255f, 0.340f, ink(0x2C5E94), iris = rgb(0x7A4A2C, 0.88f), pupil = floatArrayOf(0.58f, 1f, 1f), lobes = 0f, noseLine = 0f, cheekX = 0.42f, cheekUp = 0.165f, blush = 0.85f, jaw = 0.17f),
            pal(0x5FA8E0 to 0.9f, 0xDDEEF8 to 0.8f, 0xFFF0D2 to 1.30f, 0xFF9A54 to 0.9f, 0xE0503C to 0.9f), Coat.scales, "mi_tri_body", Hook(BeastZoo.STUMP, 0.38f, 1.04f, 0.08f), Hook("mi_dino_tail", 0.10f, 0.46f, -0.28f, colors = pal(0x5FA8E0 to 0.9f, 0xDDEEF8 to 0.8f, 0xFFF0D2 to 1.30f, 0xFF9A54 to 0.9f, 0x3C82C0 to 0.9f)),
            mane = Hook("mi_tri_frill", 0f, 0f, 0f), maneOpens = 0.10f, shot = floatArrayOf(0.18f, 2.56f))
        Beast.STEGOSAURUS -> BeastPlan(
            FacePlan(0.270f, 0.130f, 0.088f, 0.110f, -0.230f, 0.260f, 0.70f, -0.120f, 0.270f, 0.325f, ink(0x7A5A14), iris = rgb(0x4B7A2E, 0.88f), pupil = floatArrayOf(0.58f, 1f, 1f), lobes = 0f, noseLine = 0f, cheekX = 0.44f, cheekUp = 0.090f),
            pal(0xE8B948 to 0.9f, 0xFBEFC6 to 0.8f, 0xFFF2DA to 1.30f, 0x2F9FA0 to 0.9f, 0xBE8A30 to 0.9f, 0xFF9A4A to 0.9f, 0x1F7580 to 0.9f), Coat.scales, "mi_stego_body", Hook(BeastZoo.STUMP, 0.37f, 1.04f, 0.08f), Hook("mi_stego_tail", 0.10f, 0.46f, -0.28f),
            mane = Hook("mi_stego_plates", 0f, 0f, 0f), maneFollows = 0.45f, maneOpens = 0.07f, shot = floatArrayOf(0.24f, 2.50f))
        Beast.BRACHIOSAURUS -> BeastPlan(
            FacePlan(0.250f, 0.110f, 0.086f, 0.108f, -0.205f, 0.250f, 0.62f, -0.100f, 0.250f, 0.285f, ink(0x6A4A94), iris = rgb(0x3F8F8A, 0.88f), pupil = floatArrayOf(0.58f, 1f, 1f), lobes = 0f, noseLine = 0f, cheekX = 0.38f, cheekUp = 0.085f, jaw = 0.17f),
            pal(0xB58ADB to 0.9f, 0xF6E4F2 to 0.8f, 0xFFF2DA to 1.30f, 0xF59AB8 to 0.9f, 0x8F62BC to 0.9f), Coat.scales, "mi_long_body", Hook(BeastZoo.STUMP, 0.39f, 0.96f, 0.10f, k = 0.92f), Hook("mi_dino_tail", 0.10f, 0.46f, -0.28f),
            up = BeastDinos.LONG, ahead = 0.02f, size = 0.90f, shot = floatArrayOf(-0.02f, 1.46f))
    }
}
