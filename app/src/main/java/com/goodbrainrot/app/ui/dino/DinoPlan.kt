package com.goodbrainrot.app.ui.dino

import com.goodbrainrot.app.ui.dino.Bones.CHEST
import com.goodbrainrot.app.ui.dino.Bones.HEAD
import com.goodbrainrot.app.ui.dino.Bones.HIPS
import com.goodbrainrot.app.ui.dino.Bones.NECK
import com.goodbrainrot.app.ui.dino.Bones.TAIL
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

// ===========================================================================
// Les deux petits : un tricératops et un diplodocus, sculptés de face vers +z, posés sur y = 0. Unités : voir UNITS (le
// tricératops mesure un mètre de long, la taille d'un vrai petit).
// ===========================================================================

internal enum class Species(val key: String) { TRI("tri"), DIP("dip"); companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } ?: TRI } }

private const val FU = Bones.LEG; private const val FL = FU + 1; private const val FF = FU + 2
private const val RU = Bones.LEG + 6; private const val RL = RU + 1; private const val RF = RU + 2

/** Tout ce qui distingue une espèce. Les couleurs sont en 0xRRGGBB. */
internal class Plan(
    val species: Species,
    val body: List<Prim>, val head: List<Prim>, val frill: List<Prim>, val horns: List<Prim>, val toes: List<Prim>, val bumps: List<FloatArray>,
    /** Sourire : hauteur, remontée vers la joue, d'où elle part, creux au milieu ; commissure, bec tombant (de, à). */
    val mouth: FloatArray, val mouth2: FloatArray,
    /** Tête : pivot et grossissement ; œil gauche (centre, rayon) ; narine. */
    val pivot: FloatArray, val headSize: Float, val eye: FloatArray, val nostril: FloatArray,
    /** Articulations : cou (1 à 3), queue (4) ; pattes : hanche, genou, cheville (gauche). */
    val neck: List<FloatArray>, val tail: List<FloatArray>, val front: Array<FloatArray>, val rear: Array<FloatArray>,
    val skin: Long, val dark: Long, val light: Long, val lip: Long, val crest: Long, val crestIn: Long, val shell: Long, val shellSpot: Long,
    val spots: FloatArray, val belly: (Float) -> Float,
    /** Un corps lourd marche plus lentement ; hauteur du regard ; hauteur du dos (caresses). */
    val pace: Float, val tall: Float
) {
    /** Hauteur de la bouche en (|x|, z), dans la pose de repos. */
    fun mouthAt(ax: Float, z: Float) = mouth[0] + mouth[1] * (mouth[2] - z).coerceIn(0f, 1f).pow(1.6f) + mouth[3] * ax * ax - mouth2[1] * smooth(mouth2[2], mouth2[3], z)

    companion object {
        fun of(s: Species) = if (s == Species.TRI) TRI else DIP

        /** Collerette : neuf pétales dodus en éventail, un peu couchés vers l'arrière. */
        private fun petals(): List<Prim> = (4..8).map { i ->
            val a = (-112f + 28f * i) * RAD; val x = sin(a); val y = cos(a); val u = 0.06f; val v = 0.415f
            roll(HEAD, 0.085f, abs(x * u), 0.93f + y * u, 0.50f - 0.10f * u, abs(x * v), 0.93f + y * v, 0.50f - 0.42f * v + 0.10f * v * v, 0.055f, 0.100f)
        }
        private fun toes(x: Float, zs: FloatArray, s: Float): List<Prim> = zs.flatMapIndexed { i, z -> val b = if (i == 0) FF else RF
            listOf(-0.068f to 0.112f, 0.020f to 0.132f, 0.098f to 0.092f).map { (dx, dz) -> ball(b, 0f, x + dx * s, 0.044f * s, z + dz * s, 0.045f * s, 0.046f * s, 0.038f * s) } }

        private val TRI by lazy { Plan(
            Species.TRI,
            body = listOf(
                ball(HIPS, 0f, 0f, .50f, -.08f, .320f, .292f, .40f), ball(CHEST, .16f, 0f, .53f, .17f, .285f, .280f, .27f), ball(HIPS, .16f, 0f, .54f, -.33f, .290f, .282f, .26f),
                roll(NECK, .18f, 0f, .60f, .28f, 0f, .73f, .50f, .215f, .205f),
                roll(TAIL, .20f, 0f, .53f, -.48f, 0f, .44f, -.76f, .215f, .142f), roll(TAIL + 1, .08f, 0f, .44f, -.76f, 0f, .375f, -.98f, .142f, .094f),
                roll(TAIL + 2, .06f, 0f, .375f, -.98f, 0f, .365f, -1.17f, .094f, .056f), roll(TAIL + 3, .05f, 0f, .365f, -1.17f, 0f, .42f, -1.33f, .056f, .026f),
                roll(FU, .11f, .190f, .42f, .22f, .212f, .24f, .245f, .140f, .122f), roll(FL, .07f, .212f, .24f, .245f, .212f, .090f, .225f, .122f, .126f), ball(FF, .05f, .214f, .058f, .240f, .136f, .064f, .148f),
                roll(RU, .12f, .185f, .45f, -.33f, .212f, .25f, -.290f, .165f, .126f), roll(RL, .07f, .212f, .25f, -.290f, .212f, .090f, -.325f, .126f, .128f), ball(RF, .05f, .214f, .058f, -.305f, .138f, .064f, .150f)),
            head = listOf(ball(HEAD, 0f, 0f, .89f, .67f, .262f, .250f, .262f), ball(HEAD, .14f, 0f, .800f, .93f, .172f, .150f, .205f), ball(HEAD, .09f, 0f, .775f, 1.075f, .112f, .108f, .098f),
                ball(HEAD, .12f, .140f, .775f, .74f, .135f, .135f, .15f), ball(HEAD, .07f, .125f, 1.045f, .76f, .085f, .075f, .085f)),
            frill = petals(),
            horns = listOf(roll(HEAD, 0f, .120f, 1.05f, .77f, .178f, 1.335f, .850f, .076f, .022f), roll(HEAD, 0f, 0f, .890f, 1.035f, 0f, 1.025f, 1.080f, .070f, .020f)),
            toes = toes(.214f, floatArrayOf(.240f, -.305f), 1f),
            bumps = listOf(floatArrayOf(.825f, -.14f, .95f), floatArrayOf(.838f, -.27f, 1.05f), floatArrayOf(.822f, -.41f, 1.08f), floatArrayOf(.755f, -.55f, 1.05f), floatArrayOf(.660f, -.69f, .95f),
                floatArrayOf(.572f, -.82f, .85f), floatArrayOf(.500f, -.94f, .74f), floatArrayOf(.448f, -1.05f, .62f), floatArrayOf(.420f, -1.15f, .5f)),
            mouth = floatArrayOf(.725f, .30f, .93f, .10f), mouth2 = floatArrayOf(.80f, .02f, 1.0f, 1.14f),
            pivot = floatArrayOf(0f, .74f, .50f), headSize = 1.17f, eye = floatArrayOf(.203f, .910f, .822f, .072f), nostril = floatArrayOf(.048f, .862f, 1.112f),
            neck = listOf(floatArrayOf(0f, .60f, .28f)), tail = listOf(floatArrayOf(0f, .53f, -.48f), floatArrayOf(0f, .44f, -.76f), floatArrayOf(0f, .375f, -.98f), floatArrayOf(0f, .365f, -1.17f)),
            front = arrayOf(floatArrayOf(.190f, .42f, .22f), floatArrayOf(.212f, .24f, .245f), floatArrayOf(.212f, .090f, .225f)),
            rear = arrayOf(floatArrayOf(.185f, .45f, -.33f), floatArrayOf(.212f, .25f, -.290f), floatArrayOf(.212f, .090f, -.325f)),
            skin = 0x4DB85C, dark = 0x2F9450, light = 0xBFE58E, lip = 0x1E4F33, crest = 0xFA7F68, crestIn = 0xE55B50, shell = 0xF3F0D8, shellSpot = 0x6CC47A,
            spots = floatArrayOf(.27f, .70f, -.05f, .075f, .30f, .58f, -.22f, -.05f, .24f, .76f, -.30f, .06f, .27f, .62f, -.48f, .055f, .29f, .66f, .14f, -.05f, .15f, .56f, -.78f, .05f, .20f, .78f, .10f, .04f,
                .30f, .48f, -.42f, -.045f, .12f, .52f, -.92f, .035f, .24f, 1.0f, .60f, .045f, .27f, .90f, .60f, -.03f, .20f, .50f, .30f, .04f),
            belly = { z -> if (z < -.45f) .37f + (z + .45f) * .32f else .44f }, pace = 1f, tall = 1.05f) }

        private val DIP by lazy { Plan(
            Species.DIP,
            body = listOf(
                ball(HIPS, 0f, 0f, .56f, -.08f, .290f, .270f, .38f), ball(CHEST, .16f, 0f, .59f, .15f, .250f, .250f, .25f), ball(HIPS, .16f, 0f, .60f, -.32f, .265f, .260f, .25f),
                roll(NECK, .22f, 0f, .66f, .26f, 0f, 1.00f, .50f, .190f, .135f), roll(NECK + 1, .08f, 0f, 1.00f, .50f, 0f, 1.30f, .64f, .135f, .112f), roll(NECK + 2, .06f, 0f, 1.30f, .64f, 0f, 1.53f, .78f, .112f, .108f),
                roll(TAIL, .22f, 0f, .60f, -.46f, 0f, .52f, -.82f, .190f, .112f), roll(TAIL + 1, .08f, 0f, .52f, -.82f, 0f, .44f, -1.14f, .112f, .070f),
                roll(TAIL + 2, .06f, 0f, .44f, -1.14f, 0f, .41f, -1.45f, .070f, .040f), roll(TAIL + 3, .05f, 0f, .41f, -1.45f, 0f, .50f, -1.75f, .040f, .018f),
                roll(FU, .11f, .165f, .48f, .20f, .185f, .27f, .215f, .125f, .108f), roll(FL, .07f, .185f, .27f, .215f, .185f, .095f, .200f, .108f, .112f), ball(FF, .05f, .187f, .055f, .212f, .122f, .060f, .132f),
                roll(RU, .12f, .165f, .51f, -.31f, .190f, .28f, -.275f, .148f, .112f), roll(RL, .07f, .190f, .28f, -.275f, .190f, .095f, -.305f, .112f, .114f), ball(RF, .05f, .190f, .055f, -.290f, .124f, .060f, .134f)),
            head = listOf(ball(HEAD, 0f, 0f, 1.665f, .89f, .178f, .172f, .190f), ball(HEAD, .10f, 0f, 1.600f, 1.075f, .138f, .108f, .150f), ball(HEAD, .08f, .085f, 1.600f, .96f, .095f, .095f, .11f)),
            frill = emptyList(), horns = emptyList(), toes = toes(.188f, floatArrayOf(.212f, -.290f), .89f),
            bumps = listOf(floatArrayOf(1.385f, .555f, .7f), floatArrayOf(1.235f, .480f, .8f), floatArrayOf(1.09f, .390f, .9f), floatArrayOf(.955f, .265f, .95f), floatArrayOf(.870f, .11f, 1f), floatArrayOf(.846f, -.05f, 1.05f),
                floatArrayOf(.850f, -.21f, 1.05f), floatArrayOf(.840f, -.37f, 1.05f), floatArrayOf(.775f, -.52f, 1f), floatArrayOf(.700f, -.67f, .9f), floatArrayOf(.640f, -.81f, .82f), floatArrayOf(.585f, -.95f, .72f),
                floatArrayOf(.532f, -1.09f, .62f), floatArrayOf(.492f, -1.22f, .52f)),
            mouth = floatArrayOf(1.555f, .42f, 1.09f, .10f), mouth2 = floatArrayOf(.985f, .012f, 1.15f, 1.24f),
            pivot = floatArrayOf(0f, 1.53f, .78f), headSize = 1.22f, eye = floatArrayOf(.138f, 1.690f, .985f, .060f), nostril = floatArrayOf(.040f, 1.665f, 1.200f),
            neck = listOf(floatArrayOf(0f, .66f, .26f), floatArrayOf(0f, 1.00f, .50f), floatArrayOf(0f, 1.30f, .64f)),
            tail = listOf(floatArrayOf(0f, .60f, -.46f), floatArrayOf(0f, .52f, -.82f), floatArrayOf(0f, .44f, -1.14f), floatArrayOf(0f, .41f, -1.45f)),
            front = arrayOf(floatArrayOf(.165f, .48f, .20f), floatArrayOf(.185f, .27f, .215f), floatArrayOf(.185f, .095f, .200f)),
            rear = arrayOf(floatArrayOf(.165f, .51f, -.31f), floatArrayOf(.190f, .28f, -.275f), floatArrayOf(.190f, .095f, -.305f)),
            skin = 0x5AA6E8, dark = 0x3B78C8, light = 0xBDE6FF, lip = 0x22406C, crest = 0xFFC24A, crestIn = 0xFFB030, shell = 0xF1F2F6, shellSpot = 0x6FB2EC,
            spots = floatArrayOf(.24f, .78f, -.05f, .065f, .28f, .64f, -.22f, -.045f, .22f, .80f, -.30f, .055f, .25f, .66f, -.46f, .05f, .25f, .70f, .14f, -.045f, .12f, .62f, -.78f, .045f, .17f, .86f, .14f, .04f,
                .28f, .55f, -.38f, -.04f, .09f, .50f, -1.02f, .032f, .13f, 1.10f, .50f, .045f, .11f, 1.35f, .62f, -.032f, .12f, 1.72f, .80f, .035f),
            belly = { z -> if (z < -.45f) .44f + (z + .45f) * .20f else .49f }, pace = 0.86f, tall = 1.75f) }
    }
}
