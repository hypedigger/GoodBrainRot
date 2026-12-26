package com.goodbrainrot.app.ui.dino

import com.goodbrainrot.app.ui.dino.Bones.CHEST
import com.goodbrainrot.app.ui.dino.Bones.HEAD
import com.goodbrainrot.app.ui.dino.Bones.HIPS
import com.goodbrainrot.app.ui.dino.Bones.NECK
import com.goodbrainrot.app.ui.dino.Bones.TAIL
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Les deux premiers petits : un tricératops et un diplodocus (les autres : voir Companions), sculptés de face vers +z, posés sur y = 0. Unités : voir UNITS (le
// tricératops mesure un mètre de long, la taille d'un vrai petit).
// ===========================================================================

/**
 * Tous les compagnons ; [key] est enregistré, ne pas le changer. [egg] : il sort d'un œuf (sinon d'un carton) ; [dino] : les deux
 * premiers, qui ne jouent pas mais racontent leur époque ; [cry] : son cri parmi ceux de l'appli (voir data.Animals), s'il y est.
 */
internal enum class Species(val key: String, val egg: Boolean, val dino: Boolean = false, val cry: String? = null) {
    TRI("tri", true, true), DIP("dip", true, true), PUP("pup", false, cry = "dog"), CAT("cat", false, cry = "cat"), PEN("pen", true), TIG("tig", false), DRA("dra", true), BAN("ban", false);
    companion object {
        /** Ceux que l'enfant peut choisir. */
        val shown: List<Species> = entries.filter { FRIENDS_NEW || it != DRA && it != BAN }
        fun of(k: String?) = shown.firstOrNull { it.key == k } ?: TRI
    }
}

private const val FU = Bones.LEG; private const val FL = FU + 1; private const val FF = FU + 2
private const val RU = Bones.LEG + 6; private const val RL = RU + 1; private const val RF = RU + 2

/**
 * Un visage, dans la pose de repos de la tête (côté gauche ; l'autre est son reflet). [eye] : centre, redressement ; [axis] : vers où
 * il regarde ; [eyeR] : demi-largeur, demi-hauteur ; [cheek] : centre, rayon ; [nose] : narine, rayon ; [brow] : décalage x, y depuis
 * l'œil, demi-longueur, courbure, pente, épaisseur ; [mouth] : axe autour duquel le sourire s'enroule (z), hauteur, remontée aux
 * coins, demi-angle ; [open] : hauteur ouverte, degrés de la mâchoire, demi-largeur de la langue ; [lip] : de combien le sourire remonte
 * au milieu, sous la truffe (babines).
 */
internal class Face(val eye: FloatArray, val axis: FloatArray, val eyeR: FloatArray, val iris: FloatArray, val cheek: FloatArray, val nose: FloatArray, val brow: FloatArray, val mouth: FloatArray, val open: FloatArray, val lip: Float = 0f) {
    /** Part de la mâchoire dans ce point : rien au-dessus du sourire, tout au menton, et de moins en moins vers les coins. */
    fun jaw(x: Float, y: Float, z: Float): Float {
        val u = atan2(x, z - mouth[0]) / mouth[3]; val my = mouth[1] + mouth[2] * min(u * u, 1.6f) + lip * exp(-u * u * 13f)
        return smooth(0.002f, -0.075f, y - my) * smooth(1.30f, 0.55f, abs(u)) * smooth(mouth[0] - 0.02f, mouth[0] + 0.10f, z)
    }
}

/**
 * La façon de bouger d'une espèce. [reach] : du milieu du corps au bout du museau ; [mouth] : hauteur où tendre le repas ;
 * [hips], [chest], [hinge], [ear], [loose] : pivots du bassin, de la poitrine, de la mâchoire, d'une oreille, d'un bout d'écharpe
 * (null : place ordinaire, ou rien). [biped] : deux pattes et deux ailerons ; [trot] : les pattes en diagonale vont ensemble ;
 * [quick] : cadence des pas ; [bob], [sway] : le corps monte, se balance ; [wag] : vivacité de la queue ; [flop] : oreilles tombantes ;
 * [start] : taille en sortant de l'œuf ou du carton ; [low] : de combien il s'abaisse, tapi ;
 * [nap] : de combien chaque morceau de la queue descend quand il dort (null : il dort comme les dinosaures).
 */
internal class Rig(
    val reach: Float, val mouth: Float, val hips: FloatArray? = null, val chest: FloatArray? = null, val hinge: FloatArray? = null, val ear: FloatArray? = null, val loose: FloatArray? = null,
    val biped: Boolean = false, val trot: Boolean = false, val quick: Float = 1f, val bob: Float = 1f, val sway: Float = 1f, val wag: Float = 1f, val flop: Boolean = false, val start: Float = 0.52f, val low: Float = 0.12f,
    val nap: FloatArray? = null,
    /** De combien la tête tourne et se lève (un petit bonhomme tout d'une pièce se tord peu). */
    val twist: Float = 78f,
    /** Les ailes : épaule et coude ; les bras d'un petit bonhomme, à la place des ailerons ; la courbure au repos (degrés, d'un seul côté). */
    val wing: Array<FloatArray>? = null, val arms: Boolean = false, val arc: Float = 0f
)

/** Tout ce qui distingue une espèce. Les couleurs sont en 0xRRGGBB. */
internal class Plan(
    val species: Species,
    val body: List<Prim>, val head: List<Prim>, val frill: List<Prim>, val horns: List<Prim>, val toes: List<Prim>, val bumps: List<FloatArray>,
    /** Le visage, dessiné au pixel sur la tête (voir ToyShaders). */
    val face: Face,
    /** Tête : pivot et grossissement. */
    val pivot: FloatArray, val headSize: Float,
    /** Articulations : cou (1 à 3), queue (4) ; pattes : hanche, genou, cheville (gauche). */
    val neck: List<FloatArray>, val tail: List<FloatArray>, val front: Array<FloatArray>, val rear: Array<FloatArray>,
    val skin: Long, val dark: Long, val light: Long, val ink: Long, val brow: Long, val crest: Long, val crestIn: Long, val crestEdge: Long, val shell: Long, val shellSpot: Long,
    val spots: FloatArray,
    /** Ventre clair : (demi-largeur, bas, haut) du plastron ; menton clair : (haut, bas, remontée par x², d'où à où en z). */
    val bib: FloatArray, val chin: FloatArray,
    /** Un corps lourd marche plus lentement ; hauteur du regard ; hauteur du dos (caresses). */
    val pace: Float, val tall: Float,
    /** Sa façon de bouger ; son pelage ou son plumage (les dinosaures n'en ont pas). */
    val rig: Rig, val coat: Coat? = null
) {
    /** Tout ce qui, sur la tête, peut toucher le sol. */
    val skull = head + frill + horns
    companion object {
        fun of(s: Species) = when (s) { Species.TRI -> TRI; Species.DIP -> DIP; else -> Companions.of(s) }

        /** Collerette : sept pétales dodus en éventail, un peu couchés vers l'arrière. */
        private fun petals(): List<Prim> = (3..6).map { i ->
            val a = (-108f + 36f * i) * RAD; val x = sin(a); val y = cos(a); val u = 0.06f; val v = 0.40f
            roll(HEAD, 0.075f, abs(x * u), 0.93f + y * u, 0.394f, abs(x * v), 0.93f + y * v, 0.256f, 0.090f, 0.120f)
        }
        private fun toes(x: FloatArray, z: FloatArray, s: Float): List<Prim> = z.indices.flatMap { i -> val b = if (i == 0) FF else RF
            listOf(-0.070f to 0.112f, 0.020f to 0.134f, 0.100f to 0.092f).map { (dx, dz) -> ball(b, 0f, x[i] + dx * s, 0.042f * s, z[i] + dz * s, 0.048f * s, 0.046f * s, 0.036f * s) } }

        private val TRI by lazy { Plan(
            Species.TRI,
            body = listOf(
                ball(HIPS, 0f, 0f, 0.455f, -0.06f, 0.345f, 0.315f, 0.37f), ball(CHEST, 0.16f, 0f, 0.475f, 0.15f, 0.3f, 0.29f, 0.26f), ball(HIPS, 0.16f, 0f, 0.48f, -0.27f, 0.31f, 0.295f, 0.25f),
                roll(NECK, 0.18f, 0f, 0.55f, 0.24f, 0f, 0.7f, 0.42f, 0.225f, 0.215f), roll(TAIL, 0.2f, 0f, 0.47f, -0.42f, 0f, 0.385f, -0.66f, 0.22f, 0.14f),
                roll(TAIL + 1, 0.08f, 0f, 0.385f, -0.66f, 0f, 0.33f, -0.86f, 0.14f, 0.095f), roll(TAIL + 2, 0.06f, 0f, 0.33f, -0.86f, 0f, 0.325f, -1.02f, 0.095f, 0.06f),
                roll(TAIL + 3, 0.05f, 0f, 0.325f, -1.02f, 0f, 0.375f, -1.15f, 0.06f, 0.032f), roll(FU, 0.11f, 0.195f, 0.36f, 0.2f, 0.215f, 0.2f, 0.215f, 0.15f, 0.132f),
                roll(FL, 0.07f, 0.215f, 0.2f, 0.215f, 0.215f, 0.085f, 0.205f, 0.132f, 0.136f), ball(FF, 0.05f, 0.217f, 0.056f, 0.22f, 0.146f, 0.062f, 0.152f),
                roll(RU, 0.12f, 0.195f, 0.39f, -0.28f, 0.217f, 0.21f, -0.245f, 0.17f, 0.136f), roll(RL, 0.07f, 0.217f, 0.21f, -0.245f, 0.217f, 0.085f, -0.27f, 0.136f, 0.138f),
                ball(RF, 0.05f, 0.219f, 0.056f, -0.255f, 0.148f, 0.062f, 0.154f)),
            head = listOf(
                ball(HEAD, 0f, 0f, 0.93f, 0.55f, 0.345f, 0.315f, 0.305f), ball(HEAD, 0.15f, 0f, 0.8f, 0.8f, 0.205f, 0.155f, 0.165f), ball(HEAD, 0.14f, 0.175f, 0.8f, 0.66f, 0.165f, 0.15f, 0.165f),
                ball(HEAD, 0.1f, 0f, 0.835f, 0.915f, 0.105f, 0.08f, 0.07f), ball(HEAD, 0.07f, 0.165f, 0.955f, 0.755f, 0.085f, 0.1f, 0.08f)),
            frill = petals(), horns = listOf(
                roll(HEAD, 0f, 0.135f, 1.17f, 0.66f, 0.163f, 1.27f, 0.69f, 0.07f, 0.046f), roll(HEAD, 0f, 0f, 0.905f, 0.925f, 0f, 0.965f, 0.95f, 0.05f, 0.036f)),
            toes = toes(floatArrayOf(0.217f, 0.219f), floatArrayOf(0.22f, -0.255f), 1.05f),
            bumps = listOf(floatArrayOf(0.775f, -0.06f, 1f), floatArrayOf(0.783f, -0.2f, 1.08f), floatArrayOf(0.768f, -0.34f, 1.1f), floatArrayOf(0.695f, -0.48f, 1.05f), floatArrayOf(0.6f, -0.61f, 0.95f), floatArrayOf(0.512f, -0.73f, 0.84f), floatArrayOf(0.448f, -0.84f, 0.72f), floatArrayOf(0.406f, -0.94f, 0.6f)),
            face = Face(
                eye = floatArrayOf(0.16f, 0.97f, 0.835f, 0.14f), axis = floatArrayOf(0.4225f, 0.0402f, 0.9054f), eyeR = floatArrayOf(0.066f, 0.08f), iris = floatArrayOf(0.42f, 0.2f, 0.12f),
                cheek = floatArrayOf(0.248f, 0.845f, 0.848f, 0.085f), nose = floatArrayOf(0.042f, 0.868f, 0.985f, 0.0095f), brow = floatArrayOf(0.006f, 0.126f, 0.036f, 4.5f, -0.16f, 0.015f),
                mouth = floatArrayOf(0.62f, 0.748f, 0.068f, 1f), open = floatArrayOf(0.045f, 17f, 0.105f)),
            pivot = floatArrayOf(0f, 0.7f, 0.42f), headSize = 1.17f,
            neck = listOf(floatArrayOf(0f, 0.55f, 0.24f)), tail = listOf(floatArrayOf(0f, 0.47f, -0.42f), floatArrayOf(0f, 0.385f, -0.66f), floatArrayOf(0f, 0.33f, -0.86f), floatArrayOf(0f, 0.325f, -1.02f)),
            front = arrayOf(floatArrayOf(0.195f, 0.36f, 0.2f), floatArrayOf(0.215f, 0.2f, 0.215f), floatArrayOf(0.215f, 0.085f, 0.205f)),
            rear = arrayOf(floatArrayOf(0.195f, 0.39f, -0.28f), floatArrayOf(0.217f, 0.21f, -0.245f), floatArrayOf(0.217f, 0.085f, -0.27f)),
            skin = 0x5CC468, dark = 0x37A052, light = 0xE2F3B4, ink = 0x3A1C24, brow = 0x23743F, crest = 0xFF8468, crestIn = 0xF0604F, crestEdge = 0xFFE0B8,
            spots = floatArrayOf(0.3f, 0.6f, -0.1f, 0.095f, 0.26f, 0.66f, -0.34f, 0.075f, 0.31f, 0.47f, -0.27f, -0.055f, 0.29f, 0.62f, 0.12f, 0.06f, 0.17f, 0.46f, -0.62f, 0.065f, 0.25f, 1.12f, 0.52f, 0.055f),
            shell = 0xF3F0D8, shellSpot = 0x6CC47A, bib = floatArrayOf(.12f, .27f, .13f, .24f, .62f, .46f), chin = floatArrayOf(.745f, .690f, 1.25f, .40f, .62f), pace = 1f, tall = 1.02f, rig = Rig(reach = 1.10f, mouth = 0.84f)) }

        private val DIP by lazy { Plan(
            Species.DIP,
            body = listOf(
                ball(HIPS, 0f, 0f, 0.5f, -0.06f, 0.325f, 0.3f, 0.37f), ball(CHEST, 0.16f, 0f, 0.52f, 0.14f, 0.275f, 0.27f, 0.25f), ball(HIPS, 0.16f, 0f, 0.53f, -0.27f, 0.29f, 0.275f, 0.25f),
                roll(NECK, 0.22f, 0f, 0.6f, 0.22f, 0f, 0.86f, 0.4f, 0.2f, 0.145f), roll(NECK + 1, 0.08f, 0f, 0.86f, 0.4f, 0f, 1.08f, 0.5f, 0.145f, 0.125f),
                roll(NECK + 2, 0.06f, 0f, 1.08f, 0.5f, 0f, 1.25f, 0.6f, 0.125f, 0.13f), roll(TAIL, 0.22f, 0f, 0.53f, -0.42f, 0f, 0.45f, -0.74f, 0.2f, 0.12f),
                roll(TAIL + 1, 0.08f, 0f, 0.45f, -0.74f, 0f, 0.385f, -1.02f, 0.12f, 0.078f), roll(TAIL + 2, 0.06f, 0f, 0.385f, -1.02f, 0f, 0.37f, -1.28f, 0.078f, 0.048f),
                roll(TAIL + 3, 0.05f, 0f, 0.37f, -1.28f, 0f, 0.46f, -1.52f, 0.048f, 0.026f), roll(FU, 0.11f, 0.175f, 0.4f, 0.19f, 0.195f, 0.22f, 0.205f, 0.138f, 0.118f),
                roll(FL, 0.07f, 0.195f, 0.22f, 0.205f, 0.195f, 0.085f, 0.195f, 0.118f, 0.122f), ball(FF, 0.05f, 0.197f, 0.055f, 0.208f, 0.132f, 0.06f, 0.14f),
                roll(RU, 0.12f, 0.175f, 0.43f, -0.27f, 0.198f, 0.23f, -0.24f, 0.158f, 0.122f), roll(RL, 0.07f, 0.198f, 0.23f, -0.24f, 0.198f, 0.085f, -0.265f, 0.122f, 0.124f),
                ball(RF, 0.05f, 0.198f, 0.055f, -0.25f, 0.134f, 0.06f, 0.142f)),
            head = listOf(
                ball(HEAD, 0f, 0f, 1.425f, 0.69f, 0.245f, 0.225f, 0.23f), ball(HEAD, 0.12f, 0f, 1.345f, 0.86f, 0.165f, 0.12f, 0.145f), ball(HEAD, 0.1f, 0.12f, 1.345f, 0.77f, 0.125f, 0.115f, 0.13f),
                ball(HEAD, 0.06f, 0.122f, 1.445f, 0.835f, 0.064f, 0.076f, 0.06f)),
            frill = emptyList(), horns = emptyList(),
            toes = toes(floatArrayOf(0.197f, 0.198f), floatArrayOf(0.208f, -0.25f), 0.93f),
            bumps = listOf(floatArrayOf(1.115f, 0.36f, 0.75f), floatArrayOf(0.985f, 0.29f, 0.85f), floatArrayOf(0.86f, 0.19f, 0.95f), floatArrayOf(0.798f, 0.06f, 1f), floatArrayOf(0.792f, -0.08f, 1.05f), floatArrayOf(0.798f, -0.22f, 1.05f), floatArrayOf(0.782f, -0.36f, 1.05f), floatArrayOf(0.715f, -0.49f, 1f), floatArrayOf(0.645f, -0.62f, 0.92f), floatArrayOf(0.58f, -0.75f, 0.82f), floatArrayOf(0.523f, -0.88f, 0.72f), floatArrayOf(0.47f, -1f, 0.62f), floatArrayOf(0.437f, -1.12f, 0.52f)),
            face = Face(
                eye = floatArrayOf(0.116f, 1.452f, 0.89f, 0.15f), axis = floatArrayOf(0.4227f, 0.0302f, 0.9058f), eyeR = floatArrayOf(0.05f, 0.061f), iris = floatArrayOf(0.2f, 0.26f, 0.55f),
                cheek = floatArrayOf(0.199f, 1.368f, 0.904f, 0.062f), nose = floatArrayOf(0.036f, 1.385f, 1f, 0.0085f), brow = floatArrayOf(0.004f, 0.096f, 0.027f, 6f, -0.16f, 0.0115f),
                mouth = floatArrayOf(0.72f, 1.312f, 0.056f, 1.02f), open = floatArrayOf(0.036f, 17f, 0.082f)),
            pivot = floatArrayOf(0f, 1.25f, 0.6f), headSize = 1.22f,
            neck = listOf(floatArrayOf(0f, 0.6f, 0.22f), floatArrayOf(0f, 0.86f, 0.4f), floatArrayOf(0f, 1.08f, 0.5f)), tail = listOf(floatArrayOf(0f, 0.53f, -0.42f), floatArrayOf(0f, 0.45f, -0.74f), floatArrayOf(0f, 0.385f, -1.02f), floatArrayOf(0f, 0.37f, -1.28f)),
            front = arrayOf(floatArrayOf(0.175f, 0.4f, 0.19f), floatArrayOf(0.195f, 0.22f, 0.205f), floatArrayOf(0.195f, 0.085f, 0.195f)),
            rear = arrayOf(floatArrayOf(0.175f, 0.43f, -0.27f), floatArrayOf(0.198f, 0.23f, -0.24f), floatArrayOf(0.198f, 0.085f, -0.265f)),
            skin = 0x6DB8F2, dark = 0x4390DC, light = 0xE4F5FF, ink = 0x2A2140, brow = 0x2F6DB8, crest = 0xFFC85A, crestIn = 0xFFB030, crestEdge = 0xFFE3A0,
            spots = floatArrayOf(0.28f, 0.64f, -0.1f, 0.085f, 0.24f, 0.7f, -0.34f, 0.07f, 0.29f, 0.51f, -0.27f, -0.05f, 0.25f, 0.66f, 0.12f, 0.055f, 0.13f, 0.52f, -0.7f, 0.055f, 0.13f, 0.98f, 0.42f, 0.05f, 0.15f, 1.6f, 0.62f, 0.045f),
            shell = 0xF1F2F6, shellSpot = 0x6FB2EC, bib = floatArrayOf(.11f, .24f, .13f, .24f, 1.18f, .95f), chin = floatArrayOf(1.315f, 1.275f, 2.0f, .60f, .78f), pace = 0.86f, tall = 1.46f, rig = Rig(reach = 1.19f, mouth = 1.12f)) }
    }
}
