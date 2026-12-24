package com.goodbrainrot.app.ui.mirror

import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotGeo
import com.goodbrainrot.app.ui.mascot.MascotGeo.Solid
import com.goodbrainrot.app.ui.mascot.MascotGeo.capsule
import com.goodbrainrot.app.ui.mascot.MascotGeo.ell
import com.goodbrainrot.app.ui.mascot.MascotGeo.len
import com.goodbrainrot.app.ui.mascot.MascotGeo.len2
import com.goodbrainrot.app.ui.mascot.MascotGeo.smax
import com.goodbrainrot.app.ui.mascot.MascotGeo.smin
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Les pièces communes aux animaux du miroir : cônes, torses, pieds, bras. */
internal object BeastForms {
    /** Un cône aux bouts ronds, de [r0] à [r1]. */
    fun horn(x: Float, y: Float, z: Float, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r0: Float, r1: Float): Float {
        val u = bx - ax; val v = by - ay; val w = bz - az
        val t = (((x - ax) * u + (y - ay) * v + (z - az) * w) / (u * u + v * v + w * w)).coerceIn(0f, 1f)
        return (len(x - ax - u * t, y - ay - v * t, z - az - w * t) - (r0 + (r1 - r0) * t)) * 0.92f
    }
    /** Un tube souple qui suit des points, chacun avec son épaisseur. */
    fun bend(c: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        // (la courbe passe par tous les points, quatre pas entre deux)
        val n = r.size; val o = FloatArray(((n - 1) * 4 + 1) * 3); val q = FloatArray((n - 1) * 4 + 1)
        for (i in q.indices) { val s = min(i / 4, n - 2); val t = i / 4f - s; for (a in 0..3) { val v = { j: Int -> if (a < 3) c[j.coerceIn(0, n - 1) * 3 + a] else r[j.coerceIn(0, n - 1)] }; val p0 = v(s - 1); val p1 = v(s); val p2 = v(s + 1); val p3 = v(s + 2)
            val e = 0.5f * (2f * p1 + (p2 - p0) * t + (2f * p0 - 5f * p1 + 4f * p2 - p3) * t * t + (3f * p1 - p0 - 3f * p2 + p3) * t * t * t); if (a < 3) o[i * 3 + a] = e else q[i] = e } }
        return o to q
    }
    fun tube(x: Float, y: Float, z: Float, cr: Pair<FloatArray, FloatArray>, k: Float): Float {
        val c = cr.first; val r = cr.second
        var d = 9f
        for (i in 0 until r.size - 1) {
            val a = i * 3; val u = c[a + 3] - c[a]; val v = c[a + 4] - c[a + 1]; val w = c[a + 5] - c[a + 2]
            val t = (((x - c[a]) * u + (y - c[a + 1]) * v + (z - c[a + 2]) * w) / (u * u + v * v + w * w)).coerceIn(0f, 1f)
            d = smin(d, len(x - c[a] - u * t, y - c[a + 1] - v * t, z - c[a + 2] - w * t) - (r[i] + (r[i + 1] - r[i]) * t), k)
        }
        return d
    }

    enum class Foot { PAW, STUMP, CLAW, WEB, TALON }

    /** Un pied, à gauche comme à droite ([ax] : la distance au milieu). Les ongles sont de la matière 2. */
    private fun foot(f: Foot, ax: Float, y: Float, z: Float, at: Float): Float = when (f) {
        Foot.PAW -> { var d = ell(ax - at, y - 0.10f, z - 0.12f, 0.205f, 0.135f, 0.265f); for (k in -1..1) d = smin(d, ell(ax - at - k * 0.118f, y - 0.085f, z - 0.335f + abs(k) * 0.035f, 0.074f, 0.085f, 0.085f), 0.018f); d }
        Foot.STUMP -> smax(len2(ax - at, z - 0.05f) - 0.225f - 0.02f * (0.3f - y), abs(y - 0.17f) - 0.17f, 0.06f)
        Foot.CLAW, Foot.TALON -> { var d = ell(ax - at, y - 0.10f, z - 0.05f, 0.175f, 0.125f, 0.215f); for (k in -1..1) d = smin(d, horn(ax, y, z, at + k * 0.06f, 0.085f, 0.12f, at + k * 0.155f, 0.065f, 0.335f - abs(k) * 0.045f, 0.082f, 0.070f), 0.035f); d }
        Foot.WEB -> { var d = ell(ax - at, y - 0.07f, z - 0.08f, 0.16f, 0.09f, 0.20f); for (k in -1..1) { val tx = at + 0.03f + k * 0.17f; d = smin(d, horn(ax, y, z, at, 0.06f, 0.10f, tx, 0.05f, 0.37f - abs(k) * 0.05f, 0.060f, 0.045f), 0.05f); d = smin(d, len(ax - tx, y - 0.062f, z - 0.385f + abs(k) * 0.05f) - 0.068f, 0.02f) }; d }
    }
    private fun nails(f: Foot, ax: Float, y: Float, z: Float, at: Float): Float {
        var d = 9f
        when (f) {
            Foot.STUMP -> for (k in -1..1) { val a = k * 0.62f; d = min(d, ell(ax - at - sin(a) * 0.222f, y - 0.075f, z - 0.05f - cos(a) * 0.222f, 0.058f, 0.060f, 0.040f)) }
            Foot.CLAW, Foot.TALON -> for (k in -1..1) d = min(d, horn(ax, y, z, at + k * 0.158f, 0.075f, 0.335f - abs(k) * 0.045f, at + k * 0.185f, 0.040f, 0.445f - abs(k) * 0.055f, 0.050f, 0.012f))
            else -> Unit
        }
        return d
    }

    /**
     * Un torse debout : le ventre ([a] : demi-axes, hauteur), la poitrine ([c]), les jambes et les pieds. [belly] : largeur, hauteur,
     * milieu de la tache claire (matière 1) ; [bands] : ventre plissé des dinosaures ; [sock] : matière des jambes ; [more] : une pièce en plus.
     */
    class Torso(
        private val a: FloatArray, private val c: FloatArray, private val foot: Foot, private val hip: Float, private val leg: Float, private val belly: FloatArray,
        private val bands: Boolean = false, private val sock: Int = 0, private val sole: Int = -1, private val yoke: Int = -1, private val more: ((Float, Float, Float) -> Float)? = null, private val moreMat: Int = 0, private val coat: (Float, Float, Float) -> Int = { _, _, _ -> 0 }
    ) : Solid {
        private fun flesh(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = smin(ell(x, y - a[3], z - 0.01f, a[0], a[1], a[2]), ell(x, y - c[3], z, c[0], c[1], c[2]), 0.24f)
            if (bands && z > 0f) d += 0.011f * MascotGeo.smooth(1.6f - 1.4f * spot(x, y)) * (0.5f + 0.5f * cos(y * 42f + x * x * 9f))
            d = smin(d, capsule(ax, y, z, hip - 0.02f, 0.46f, 0f, hip, 0.17f, 0.01f, leg), 0.10f)
            return smin(d, foot(foot, ax, y, z, hip + 0.01f), 0.05f)
        }
        private fun spot(x: Float, y: Float) = len2(x / belly[0], (y - belly[2]) / belly[1])
        override fun d(x: Float, y: Float, z: Float): Float {
            var d = min(flesh(x, y, z), nails(foot, abs(x), y, z, hip + 0.01f)); val m = more; if (m != null) d = smin(d, m(x, y, z), 0.05f)
            return smax(d, -y, 0.02f)
        }
        override fun mat(x: Float, y: Float, z: Float): Int {
            val f = flesh(x, y, z); if (nails(foot, abs(x), y, z, hip + 0.01f) < f + 0.004f) return 2
            val m = more; if (m != null && moreMat > 0 && m(x, y, z) < f - 0.004f) return moreMat
            if (sole >= 0 && y < 0.17f && foot(foot, abs(x), y, z, hip + 0.01f) < 0.012f) return sole
            if (sock > 0 && y < 0.40f + 0.02f * sin(atan2(z, abs(x) - hip) * 3f) - 0.25f * max(0f, z - 0.2f) ) return sock
            if (yoke > 0 && y > 0.98f - 0.05f * z) return yoke
            return if (z > 0f && spot(x, y) < 1f) 1 else coat(x, y, z)
        }
    }

    /** Un gros bras rond d'éléphant ou de long-cou, avec trois ongles au bout. */
    object Stump : Solid {
        private fun arm(x: Float, y: Float, z: Float) = smin(horn(x, y, z, 0f, 0f, 0f, 0f, 0.44f, 0f, 0.165f, 0.150f), smax(len2(x, z) - 0.185f, abs(y - 0.50f) - 0.125f, 0.07f), 0.06f)
        private fun nail(x: Float, y: Float, z: Float): Float { var d = 9f; for (k in -1..1) { val a = k * 0.72f; d = min(d, ell(x - sin(a) * 0.178f, y - 0.565f, z - cos(a) * 0.178f, 0.050f, 0.054f, 0.038f)) }; return d }
        override fun d(x: Float, y: Float, z: Float) = min(arm(x, y, z), nail(x, y, z))
        override fun mat(x: Float, y: Float, z: Float) = if (nail(x, y, z) < arm(x, y, z) + 0.004f) 2 else 0
    }
    /** Le bras d'un dinosaure : trois doigts griffus. */
    object Claw : Solid {
        private fun arm(x: Float, y: Float, z: Float): Float {
            var d = horn(x, y, z, 0f, 0f, 0f, 0.02f, 0.42f, 0f, 0.130f, 0.100f); d = smin(d, ell(x - 0.02f, y - 0.52f, z, 0.140f, 0.130f, 0.105f), 0.07f)
            for (k in -1..1) d = smin(d, horn(x, y, z, 0.02f + k * 0.07f, 0.56f, 0f, 0.02f + k * 0.155f, 0.69f - abs(k) * 0.03f, 0.03f, 0.068f, 0.056f), 0.030f)
            return d
        }
        private fun nail(x: Float, y: Float, z: Float): Float { var d = 9f; for (k in -1..1) d = min(d, horn(x, y, z, 0.02f + k * 0.160f, 0.700f - abs(k) * 0.03f, 0.035f, 0.02f + k * 0.195f, 0.800f - abs(k) * 0.045f, 0.085f, 0.044f, 0.010f)); return d }
        override fun d(x: Float, y: Float, z: Float) = min(arm(x, y, z), nail(x, y, z))
        override fun mat(x: Float, y: Float, z: Float) = if (nail(x, y, z) < arm(x, y, z) + 0.004f) 2 else 0
    }
}

/** L'éléphant, le panda, le singe, le hibou, le loup et la grenouille : sculptés par le calcul, comme le lion et le renard. */
internal object BeastZoo {
    const val STUMP = "mi_stump"; const val CLAW = "mi_claw"
    const val TRUNK = "mi_elephant_trunk"; const val BEAK = "mi_owl_jaw"; const val SAC = "mi_frog_sac"

    fun learn() {
        fun l(n: String, s: Solid, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, h: Float) = MascotDraw.learn(n) { MascotGeo.mesh(s, x0, y0, z0, x1, y1, z1, h) }
        l(STUMP, BeastForms.Stump, -0.27f, -0.22f, -0.27f, 0.27f, 0.70f, 0.29f, 0.0175f); l(CLAW, BeastForms.Claw, -0.27f, -0.18f, -0.18f, 0.30f, 0.86f, 0.20f, 0.0150f)

        l("mi_elephant_head", ElephantHead, -0.76f, -0.72f, -0.70f, 0.76f, 0.82f, 0.90f, 0.0205f); l("mi_elephant_ear", ElephantEar, -0.14f, -0.72f, -0.36f, 1.00f, 0.62f, 0.22f, 0.0195f)
        l(TRUNK, Trunk, -0.24f, -0.92f, -0.24f, 0.24f, 0.20f, 0.24f, 0.0150f); l("mi_elephant_body", ELEPHANT_BODY, -0.72f, -0.02f, -0.62f, 0.72f, 1.42f, 0.66f, 0.024f); l("mi_elephant_tail", ElephantTail, -0.14f, -0.40f, -0.16f, 0.62f, 0.16f, 0.16f, 0.0155f)

        l("mi_panda_head", PandaHead, -0.86f, -0.68f, -0.68f, 0.86f, 0.72f, 0.88f, 0.0205f); l("mi_panda_ear", PandaEar, -0.28f, -0.20f, -0.20f, 0.28f, 0.34f, 0.20f, 0.0165f)
        l("mi_panda_body", PANDA_BODY, -0.68f, -0.02f, -0.62f, 0.68f, 1.40f, 0.66f, 0.0235f); l("mi_panda_tail", object : Solid { override fun d(x: Float, y: Float, z: Float) = ell(x, y - 0.02f, z + 0.12f, 0.15f, 0.14f, 0.13f) }, -0.20f, -0.18f, -0.30f, 0.20f, 0.22f, 0.06f, 0.021f)

        l("mi_monkey_head", MonkeyHead, -0.72f, -0.72f, -0.68f, 0.72f, 1.00f, 0.86f, 0.0205f); l("mi_monkey_ear", MonkeyEar, -0.16f, -0.36f, -0.18f, 0.46f, 0.36f, 0.18f, 0.0165f)
        l("mi_monkey_body", MONKEY_BODY, -0.58f, -0.02f, -0.58f, 0.58f, 1.42f, 0.62f, 0.0215f); l("mi_monkey_tail", MonkeyTail, -0.14f, -0.16f, -0.14f, 1.16f, 1.30f, 0.14f, 0.0190f)

        l("mi_owl_head", OwlHead, -0.86f, -0.70f, -0.66f, 0.86f, 0.74f, 0.88f, 0.0205f); l("mi_owl_tuft", OwlTuft, -0.20f, -0.16f, -0.18f, 0.46f, 0.62f, 0.18f, 0.0160f); l(BEAK, OwlJaw, -0.13f, -0.16f, -0.12f, 0.13f, 0.08f, 0.24f, 0.0110f)
        l("mi_owl_body", OWL_BODY, -0.66f, -0.02f, -0.62f, 0.66f, 1.44f, 0.66f, 0.0230f); l("mi_owl_wing", OwlWing, -0.34f, -0.20f, -0.16f, 0.36f, 1.06f, 0.18f, 0.0170f); l("mi_owl_tail", OwlTail, -0.32f, -0.42f, -0.40f, 0.32f, 0.16f, 0.10f, 0.0190f)

        l("mi_wolf_head", WolfHead, -0.92f, -0.76f, -0.68f, 0.92f, 0.72f, 1.10f, 0.0210f); l("mi_wolf_ear", WolfEar, -0.26f, -0.16f, -0.18f, 0.26f, 0.68f, 0.18f, 0.0160f); l("mi_wolf_ruff", WolfRuff, -1.16f, -1.12f, -0.92f, 1.16f, 0.72f, 0.46f, 0.0240f)
        l("mi_wolf_body", WOLF_BODY, -0.62f, -0.02f, -0.60f, 0.62f, 1.44f, 0.66f, 0.0225f); l("mi_wolf_tail", WolfTail, -0.30f, -0.34f, -0.36f, 1.12f, 1.08f, 0.36f, 0.0235f)

        l("mi_frog_head", FrogHead, -0.96f, -0.66f, -0.68f, 0.96f, 0.72f, 0.80f, 0.0210f); l("mi_frog_body", FROG_BODY, -0.80f, -0.02f, -0.58f, 0.80f, 1.36f, 0.66f, 0.0235f); l("mi_frog_arm", FrogArm, -0.32f, -0.18f, -0.18f, 0.32f, 0.84f, 0.20f, 0.0155f)
        l(SAC, object : Solid { override fun d(x: Float, y: Float, z: Float) = ell(x, y, z, 0.40f, 0.30f, 0.30f) }, -0.46f, -0.36f, -0.36f, 0.46f, 0.36f, 0.36f, 0.0300f)
    }

    // ------------------------------------------------------------------ l'éléphant : 1 clair, 2 ivoire, 3 rose, 4 plis
    private val TUSK = BeastForms.bend(floatArrayOf(0.235f, -0.24f, 0.44f, 0.285f, -0.340f, 0.60f, 0.315f, -0.350f, 0.74f, 0.325f, -0.300f, 0.83f), floatArrayOf(0.064f, 0.056f, 0.042f, 0.018f))
    private object ElephantHead : Solid {
        private fun tusk(ax: Float, y: Float, z: Float) = min(BeastForms.tube(ax, y, z, TUSK, 0.01f), 9f)
        private fun skin(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y - 0.05f, z, 0.62f, 0.58f, 0.56f)
            d = smin(d, ell(ax - 0.20f, y - 0.40f, z - 0.08f, 0.30f, 0.27f, 0.36f), 0.14f)                    // les deux bosses du front
            d = smin(d, ell(ax - 0.34f, y + 0.24f, z - 0.24f, 0.29f, 0.25f, 0.29f), 0.14f)
            d = smin(d, ell(x, y + 0.10f, z - 0.48f, 0.22f, 0.23f, 0.17f), 0.13f)
            d = smin(d, ell(x, y + 0.44f, z - 0.30f, 0.29f, 0.17f, 0.26f), 0.11f)
            return smin(d, BeastForms.horn(ax, y, z, 0.225f, -0.21f, 0.42f, 0.25f, -0.27f, 0.50f, 0.085f, 0.075f), 0.05f)
        }
        override fun d(x: Float, y: Float, z: Float) = min(skin(x, y, z), tusk(abs(x), y, z))
        override fun mat(x: Float, y: Float, z: Float) = if (tusk(abs(x), y, z) < skin(x, y, z)) 2 else if (z > 0.12f && y < -0.36f && len2(x / 0.30f, (y + 0.50f) / 0.17f) < 1f) 1 else 0
    }
    /** Une grande oreille en éventail, creuse devant ; elle s'accroche en 0 et part vers la droite. */
    private object ElephantEar : Solid {
        private fun flat(x: Float, y: Float, g: Float) = smin(len2((x - 0.42f) / (0.47f - g), (y - 0.10f) / (0.44f - g)) - 1f, len2((x - 0.36f) / (0.36f - g), (y + 0.28f) / (0.36f - g)) - 1f, 0.25f) * 0.40f
        override fun d(x: Float, y: Float, z: Float): Float {
            val w = z + 0.34f * x * x - 0.02f * sin(y * 7f + 1f) - 0.03f * x
            var d = smax(flat(x, y, 0f), abs(w) - 0.062f, 0.075f)
            d = smax(d, -smax(flat(x, y, 0.105f), 0.028f - w, 0.03f), 0.03f)
            return smin(d, capsule(x, y, z, -0.04f, 0.10f, -0.02f, 0.12f, 0.06f, -0.02f, 0.075f), 0.09f) * 0.85f
        }
        override fun mat(x: Float, y: Float, z: Float) = if (z + 0.34f * x * x > 0f && flat(x, y, 0.085f) < 0f && x > 0.10f) 3 else 0
    }
    /** La trompe, droite vers le bas : c'est le dessin qui la courbe. */
    private object Trunk : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val s = (-y / 0.80f).coerceIn(0f, 1f); val r = 0.178f - 0.088f * s + 0.022f * MascotGeo.smooth((s - 0.86f) * 7f)
            var d = len(x, y + s * 0.80f, z) - r
            d = smax(d, -0.86f - y, 0.05f) + 0.0085f * (0.5f + 0.5f * cos(y * 58f)) * MascotGeo.smooth(s * 6f)
            return smax(d, -(len(abs(x) - 0.040f, y + 0.875f, z) - 0.030f), 0.015f) * 0.9f
        }
        override fun mat(x: Float, y: Float, z: Float) = if (y < -0.835f && len2(abs(x) - 0.040f, z) < 0.034f) 4 else 0
    }
    private val ELEPHANT_BODY = BeastForms.Torso(floatArrayOf(0.52f, 0.45f, 0.45f, 0.62f), floatArrayOf(0.41f, 0.38f, 0.35f, 0.98f), BeastForms.Foot.STUMP, 0.285f, 0.215f, floatArrayOf(0.36f, 0.40f, 0.68f))
    private object ElephantTail : Solid {
        private val C = BeastForms.bend(floatArrayOf(0f, 0f, 0f, 0.26f, 0.02f, 0f, 0.46f, -0.14f, 0f), floatArrayOf(0.060f, 0.045f, 0.032f))
        private fun tuft(x: Float, y: Float, z: Float) = ell(x - 0.50f, y + 0.25f, z, 0.062f, 0.100f, 0.062f)
        override fun d(x: Float, y: Float, z: Float) = smin(BeastForms.tube(x, y, z, C, 0.02f), tuft(x, y, z), 0.03f)
        override fun mat(x: Float, y: Float, z: Float) = if (tuft(x, y, z) < 0.008f) 4 else 0
    }

    // ------------------------------------------------------------------ le panda : 2 truffe, 3 noir, 4 coussinets
    private object PandaHead : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y - 0.03f, z, 0.71f, 0.61f, 0.57f)
            d = smin(d, ell(ax - 0.44f, y + 0.18f, z - 0.14f, 0.34f, 0.30f, 0.34f), 0.16f)
            d = smin(d, muzzle(ax, y, z), 0.08f); d = smin(d, ell(x, y + 0.40f, z - 0.34f, 0.25f, 0.17f, 0.23f), 0.13f)
            return smin(d, nose(ax, y, z), 0.030f)
        }
        private fun muzzle(ax: Float, y: Float, z: Float) = ell(ax - 0.115f, y + 0.190f, z - 0.510f, 0.205f, 0.170f, 0.190f)
        private fun nose(ax: Float, y: Float, z: Float) = smin(ell(ax - 0.050f, y + 0.050f, z - 0.690f, 0.078f, 0.054f, 0.070f), ell(ax, y + 0.085f, z - 0.700f, 0.050f, 0.045f, 0.060f), 0.05f)
        override fun mat(x: Float, y: Float, z: Float): Int {
            val ax = abs(x); if (nose(ax, y, z) < 0.005f) return 2
            // les taches des yeux : des gouttes qui tombent vers l'extérieur
            val u = ax - 0.305f; val v = y - 0.060f; val c = 0.80f; val s = 0.60f; val a = c * u - s * v; val b = s * u + c * v
            return if (z > 0f && len2(a / (0.168f - 0.10f * b), b / 0.225f) < 1f) 3 else if (muzzle(ax, y, z) < 0.012f) 1 else 0
        }
    }
    private object PandaEar : Solid {
        override fun d(x: Float, y: Float, z: Float) = smax(ell(x, y - 0.08f, z, 0.225f, 0.215f, 0.130f), -ell(x, y - 0.09f, z - 0.17f, 0.140f, 0.135f, 0.105f), 0.05f)
        override fun mat(x: Float, y: Float, z: Float) = 3
    }
    private val PANDA_BODY = BeastForms.Torso(floatArrayOf(0.49f, 0.46f, 0.43f, 0.62f), floatArrayOf(0.39f, 0.38f, 0.34f, 0.98f), BeastForms.Foot.PAW, 0.265f, 0.195f, floatArrayOf(0.30f, 0.32f, 0.68f), sock = 3, yoke = 3)

    // ------------------------------------------------------------------ le singe : 1 peau claire, 2 narines, 3 coussinets
    private object MonkeyHead : Solid {
        private fun fur(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y - 0.05f, z, 0.62f, 0.60f, 0.56f)
            // la houppe
            d = smin(d, BeastForms.horn(x, y, z, 0f, 0.56f, 0.12f, 0.10f, 0.86f, 0.16f, 0.110f, 0.024f), 0.06f)
            d = smin(d, BeastForms.horn(x, y, z, -0.09f, 0.56f, 0.10f, -0.15f, 0.79f, 0.17f, 0.090f, 0.022f), 0.04f); d = smin(d, BeastForms.horn(x, y, z, 0.12f, 0.55f, 0.08f, 0.29f, 0.74f, 0.10f, 0.085f, 0.022f), 0.04f)
            return smin(d, ell(ax - 0.44f, y + 0.24f, z - 0.08f, 0.22f, 0.24f, 0.28f), 0.12f)
        }
        private fun muzzle(x: Float, y: Float, z: Float) = ell(x, y + 0.235f, z - 0.32f, 0.435f, 0.290f, 0.335f)
        private fun mask(x: Float, y: Float): Float { val ax = abs(x); return min(len2((ax - 0.205f) / 0.265f, (y - 0.115f) / 0.265f), len2(x / 0.44f, (y + 0.20f) / 0.33f)) }
        private fun holes(ax: Float, y: Float, z: Float) = ell(ax - 0.048f, y + 0.055f, z - 0.605f, 0.024f, 0.017f, 0.05f)
        override fun d(x: Float, y: Float, z: Float): Float {
            var d = smin(fur(x, y, z), muzzle(x, y, z), 0.09f); val ax = abs(x)
            // l'arcade au-dessus des yeux, puis la peau un peu en creux dans la fourrure
            d = smin(d, ell(ax - 0.17f, y - 0.365f, z - 0.395f, 0.22f, 0.060f, 0.110f), 0.09f)
            if (z > 0f) d += 0.016f * MascotGeo.smooth((1.06f - mask(x, y)) * 6f)
            d = smin(d, ell(x, y + 0.055f, z - 0.555f, 0.105f, 0.055f, 0.070f), 0.05f)
            return smax(d, -holes(ax, y, z), 0.012f)
        }
        override fun mat(x: Float, y: Float, z: Float): Int { val ax = abs(x); return if (z > 0.5f && holes(ax, y, z) < 0.010f) 2 else if (z > 0.02f && mask(x, y) < 1f) 1 else 0 }
    }
    private object MonkeyEar : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val d = smin(ell(x - 0.16f, y, z, 0.250f, 0.270f, 0.090f), capsule(x, y, z, -0.08f, 0f, 0f, 0.06f, 0f, 0f, 0.090f), 0.06f)
            return smax(d, -ell(x - 0.175f, y, z - 0.115f, 0.175f, 0.195f, 0.105f), 0.035f)
        }
        override fun mat(x: Float, y: Float, z: Float) = if (z > 0f && len2((x - 0.175f) / 0.178f, y / 0.198f) < 1f) 1 else 0
    }
    private val MONKEY_BODY = BeastForms.Torso(floatArrayOf(0.395f, 0.42f, 0.36f, 0.62f), floatArrayOf(0.31f, 0.38f, 0.285f, 0.96f), BeastForms.Foot.PAW, 0.225f, 0.150f, floatArrayOf(0.27f, 0.38f, 0.74f), sole = 1)
    private object MonkeyTail : Solid {
        private val C = BeastForms.bend(floatArrayOf(0f, 0f, 0f, 0.34f, -0.02f, 0f, 0.66f, 0.12f, 0f, 0.82f, 0.42f, 0f, 0.78f, 0.76f, 0f, 0.86f, 1.02f, 0f, 1.02f, 1.02f, 0f, 1.03f, 0.86f, 0f), floatArrayOf(0.080f, 0.075f, 0.072f, 0.070f, 0.068f, 0.066f, 0.062f, 0.055f))
        override fun d(x: Float, y: Float, z: Float) = BeastForms.tube(x, y, z, C, 0.012f)
    }

    // ------------------------------------------------------------------ le hibou : 1 crème, 2 bec et serres, 3 brun sombre
    private object OwlHead : Solid {
        private fun disc(ax: Float, y: Float) = len2((ax - 0.265f) / 0.300f, (y - 0.035f) / 0.330f)
        private fun beak(x: Float, y: Float, z: Float) = smax(BeastForms.horn(x, y, z, 0f, 0.015f, 0.50f, 0f, -0.215f, 0.735f, 0.095f, 0.030f), abs(x) * 0.86f + (z - 0.80f) * 0.5f, 0.05f)
        override fun d(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y - 0.02f, z, 0.72f, 0.60f, 0.55f)
            d = smin(d, ell(ax - 0.34f, y + 0.14f, z - 0.14f, 0.36f, 0.36f, 0.36f), 0.18f)
            // les disques autour des yeux : un bourrelet, puis un creux
            if (z > 0f) { val k = disc(ax, y); d -= 0.030f * MascotGeo.smooth(1f - abs(k - 0.98f) * 6f); d += 0.022f * MascotGeo.smooth((0.92f - k) * 4f) }
            // les sourcils de plumes, en V
            d = smin(d, BeastForms.horn(ax, y, z, 0.05f, 0.17f, 0.54f, 0.46f, 0.48f, 0.36f, 0.050f, 0.075f), 0.06f)
            return min(d, beak(x, y, z))
        }
        override fun mat(x: Float, y: Float, z: Float): Int {
            val ax = abs(x); if (z > 0.4f && beak(x, y, z) < 0.004f) return 2
            if (z < 0.05f) return 0
            val k = disc(ax, y); val brow = BeastForms.horn(ax, y, z, 0.05f, 0.17f, 0.54f, 0.46f, 0.48f, 0.36f, 0.050f, 0.075f)
            return if (brow < 0.020f) 3 else if (k < 0.93f || (y < -0.25f && ax < 0.36f)) 1 else if (k < 1.09f) 3 else 0
        }
    }
    private object OwlTuft : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            var d = BeastForms.horn(x, y, z * 1.5f, 0f, 0f, 0f, 0.26f, 0.48f, 0f, 0.130f, 0.020f)
            d = smin(d, BeastForms.horn(x, y, z * 1.5f, 0.06f, -0.02f, 0f, 0.34f, 0.32f, 0f, 0.110f, 0.018f), 0.02f)
            return smin(d, BeastForms.horn(x, y, z * 1.5f, -0.04f, 0.02f, 0f, 0.12f, 0.40f, 0f, 0.100f, 0.018f), 0.02f) * 0.8f
        }
        override fun mat(x: Float, y: Float, z: Float) = if (z > 0.02f && abs(x - 0.52f * y) < 0.075f && y < 0.34f) 1 else 3
    }
    /** Le bas du bec, accroché en 0. */
    private object OwlJaw : Solid { override fun d(x: Float, y: Float, z: Float) = smax(ell(x, y, z - 0.03f, 0.085f, 0.075f, 0.150f), y - 0.01f, 0.03f) }
    private val OWL_BODY = BeastForms.Torso(floatArrayOf(0.49f, 0.48f, 0.42f, 0.62f), floatArrayOf(0.43f, 0.40f, 0.37f, 0.98f), BeastForms.Foot.TALON, 0.215f, 0.150f, floatArrayOf(0.35f, 0.50f, 0.72f), sole = 2)
    /** L'aile droite, debout : l'épaule en 0, trois rangs de plumes, les grandes au bout. */
    private object OwlWing : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            var d = ell(x, y - 0.22f, z, 0.235f, 0.42f, 0.080f)
            for (i in 0..4) { val a = -0.42f + i * 0.20f; d = smin(d, leaf(x, y, z + 0.020f * (i % 2), 0.02f, 0.30f, a, 0.68f - 0.075f * i), 0.012f) }
            return d * 0.85f
        }
        private fun leaf(x: Float, y: Float, z: Float, x0: Float, y0: Float, a: Float, l: Float): Float { val s = sin(a); val c = cos(a); val u = c * (x - x0) - s * (y - y0); val v = s * (x - x0) + c * (y - y0); return ell(u, v - l * 0.5f, z, 0.082f, l * 0.56f, 0.040f) }
        override fun mat(x: Float, y: Float, z: Float) = if (y > 0.66f + 0.25f * max(0f, x)) 3 else 0
    }
    private object OwlTail : Solid {
        override fun d(x: Float, y: Float, z: Float): Float { var d = 9f; for (i in -1..1) d = smin(d, BeastForms.horn(x, y, z, i * 0.05f, 0.05f, 0f, i * 0.17f, -0.30f + 0.03f * abs(i), -0.26f, 0.075f, 0.070f), 0.02f); return d }
        override fun mat(x: Float, y: Float, z: Float) = 3
    }

    // ------------------------------------------------------------------ le loup : 1 blanc, 2 truffe, 3 rose, 4 ardoise
    private object WolfHead : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y - 0.03f, z, 0.645f, 0.56f, 0.55f)
            d = smin(d, ell(ax - 0.36f, y + 0.18f, z - 0.16f, 0.32f, 0.26f, 0.30f), 0.14f)
            // les favoris : trois grosses mèches de chaque côté
            d = smin(d, BeastForms.horn(ax, y, z, 0.50f, 0.02f, 0.02f, 0.82f, -0.12f, -0.06f, 0.150f, 0.028f), 0.07f)
            d = smin(d, BeastForms.horn(ax, y, z, 0.48f, -0.16f, 0.06f, 0.78f, -0.38f, -0.02f, 0.150f, 0.028f), 0.06f)
            d = smin(d, BeastForms.horn(ax, y, z, 0.36f, -0.32f, 0.10f, 0.56f, -0.62f, 0.04f, 0.140f, 0.026f), 0.06f)
            // un long museau carré
            d = smin(d, ell(x, y + 0.150f, z - 0.52f, 0.250f, 0.175f, 0.40f), 0.13f); d = smin(d, ell(x, y + 0.36f, z - 0.42f, 0.205f, 0.135f, 0.31f), 0.10f)
            return smin(d, nose(x, y, z), 0.030f)
        }
        private fun nose(x: Float, y: Float, z: Float) = ell(x, y + 0.060f, z - 0.885f, 0.105f, 0.072f, 0.072f)
        override fun mat(x: Float, y: Float, z: Float): Int {
            val ax = abs(x); if (nose(x, y, z) < 0.005f) return 2
            if (z < -0.05f) return 0
            // le dessus sombre qui descend en pointe entre les yeux, deux taches claires au-dessus des yeux
            if (len2((ax - 0.235f) / 0.085f, (y - 0.325f) / 0.060f) < 1f) return 1
            if (y > 0.10f + 1.5f * ax * ax + 0.30f * max(0f, 0.12f - ax) * -4f && ax < 0.42f && y > 0.02f) return 4
            val line = -0.015f - 0.15f * MascotGeo.smooth((ax - 0.30f) * 4f) + 0.10f * MascotGeo.smooth((0.13f - ax) * 9f) * -1f
            return if (y < line) 1 else 0
        }
    }
    private object WolfEar : Solid {
        private fun tri(x: Float, y: Float, b: Float, h: Float): Float { val l = len2(b, h); return smax((abs(x) * h + y * b - b * h) / l, -y - 0.10f, 0.05f) }
        override fun d(x: Float, y: Float, z: Float): Float {
            val d = smax(tri(x, y, 0.175f, 0.52f) - 0.060f, abs(z + 0.10f * max(0f, y)) - 0.085f, 0.09f)
            return smax(d, -smax(tri(x, y - 0.03f, 0.120f, 0.40f) - 0.020f, 0.030f - z, 0.04f), 0.030f)
        }
        override fun mat(x: Float, y: Float, z: Float) = if (z > -0.01f && tri(x, y - 0.03f, 0.120f, 0.40f) < 0.028f) 3 else if (y > 0.36f || z < -0.02f) 4 else 0
    }
    /** La fourrure du cou : deux rangs de mèches pointues, sur les côtés et dessous. */
    private object WolfRuff : Solid {
        private val lock = List(11) { i -> val a = (155f + i * 23f) * (PI / 180).toFloat(); floatArrayOf(cos(a), sin(a), 0.92f + 0.07f * sin(i * 2.6f), -0.34f) } +
            List(9) { i -> val a = (172f + i * 24.5f) * (PI / 180).toFloat(); floatArrayOf(cos(a), sin(a), 0.80f + 0.06f * cos(i * 1.9f), -0.08f) }
        override fun d(x: Float, y: Float, z: Float): Float {
            var d = ell(x, y + 0.10f, z + 0.42f, 0.70f, 0.70f, 0.42f)
            for (l in lock) d = smin(d, BeastForms.horn(x, y, z, l[0] * 0.40f, l[1] * 0.40f, l[3], l[0] * l[2], l[1] * l[2], l[3] - 0.06f, 0.225f, 0.030f), 0.035f)
            return smax(d, -ell(x, y - 0.02f, z - 0.30f, 0.56f, 0.56f, 0.52f), 0.05f)
        }
        override fun mat(x: Float, y: Float, z: Float) = if (y < -0.25f && abs(x) < 0.55f && z > -0.32f) 1 else if (z < -0.30f) 4 else 0
    }
    private val WOLF_BODY = BeastForms.Torso(floatArrayOf(0.415f, 0.42f, 0.37f, 0.62f), floatArrayOf(0.350f, 0.39f, 0.310f, 0.97f), BeastForms.Foot.PAW, 0.225f, 0.160f, floatArrayOf(0.25f, 0.42f, 0.78f), sole = 1,
        more = { x, y, z -> var d = 9f; for (i in -1..1) d = min(d, BeastForms.horn(x, y, z, i * 0.12f, 1.12f, 0.24f, i * 0.16f, 0.86f - 0.05f * (1 - abs(i)), 0.44f, 0.13f, 0.025f)); d }, moreMat = 1)
    private object WolfTail : Solid {
        private val C = BeastForms.bend(floatArrayOf(0f, 0f, 0f, 0.26f, -0.06f, 0f, 0.54f, 0.00f, 0f, 0.76f, 0.24f, 0f, 0.86f, 0.54f, 0f, 0.96f, 0.92f, 0f), floatArrayOf(0.080f, 0.140f, 0.210f, 0.230f, 0.185f, 0.030f))
        override fun d(x: Float, y: Float, z: Float) = BeastForms.tube(x, y, z, C, 0.03f)
        override fun mat(x: Float, y: Float, z: Float) = if (y + 0.08f * abs(((atan2(z, x - 0.85f) / PI.toFloat() * 4f) % 1f + 1f) % 1f * 2f - 1f) > 0.62f) 4 else if (y < 0.02f && x > 0.3f) 1 else 0
    }

    // ------------------------------------------------------------------ la grenouille : 1 ventre, 2 narines, 3 bout des doigts, 4 taches
    private object FrogHead : Solid {
        private fun dome(ax: Float, y: Float, z: Float) = ell(ax - 0.385f, y - 0.335f, z - 0.17f, 0.255f, 0.265f, 0.260f)
        private fun hole(ax: Float, y: Float, z: Float) = ell(ax - 0.075f, y - 0.040f, z - 0.575f, 0.020f, 0.015f, 0.05f)
        override fun d(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y + 0.08f, z, 0.82f, 0.44f, 0.57f)
            d = smin(d, ell(x, y + 0.26f, z - 0.09f, 0.70f, 0.30f, 0.52f), 0.10f)
            d = smin(d, dome(ax, y, z), 0.060f)
            return smax(d, -hole(ax, y, z), 0.012f)
        }
        override fun mat(x: Float, y: Float, z: Float): Int {
            val ax = abs(x); if (z > 0.45f && hole(ax, y, z) < 0.010f) return 2
            if (y < -0.185f + 0.10f * x * x && z > -0.30f) return 1
            for (s in SPOTS) if (len(x - s[0], y - s[1], z - s[2]) < s[3]) return 4
            return 0
        }
        private val SPOTS = arrayOf(floatArrayOf(0f, 0.30f, 0.36f, 0.115f), floatArrayOf(-0.13f, 0.20f, 0.47f, 0.065f), floatArrayOf(0.70f, 0.10f, 0.10f, 0.115f), floatArrayOf(-0.68f, 0.13f, 0.14f, 0.095f), floatArrayOf(0.60f, 0.50f, 0.02f, 0.090f), floatArrayOf(-0.42f, 0.61f, 0.04f, 0.080f), floatArrayOf(-0.76f, -0.02f, 0.10f, 0.060f))
    }
    private val FROG_BODY = BeastForms.Torso(floatArrayOf(0.48f, 0.42f, 0.41f, 0.56f), floatArrayOf(0.38f, 0.38f, 0.33f, 0.92f), BeastForms.Foot.WEB, 0.330f, 0.140f, floatArrayOf(0.36f, 0.46f, 0.66f),
        more = { x, y, z -> ell(abs(x) - 0.43f, y - 0.36f, z - 0.04f, 0.235f, 0.250f, 0.27f) }, coat = { x, y, z -> if (len(x - 0.55f, y - 0.44f, z - 0.20f) < 0.10f || len(x + 0.58f, y - 0.36f, z - 0.18f) < 0.085f || len(x + 0.44f, y - 0.80f, z - 0.12f) < 0.08f || len(x - 0.40f, y - 0.92f, z - 0.10f) < 0.07f) 4 else 0 })
    private object FrogArm : Solid {
        private fun tips(x: Float, y: Float, z: Float): Float { var d = 9f; for (k in -1..1) d = min(d, len(x - k * 0.200f, y - 0.715f + abs(k) * 0.055f, z - 0.01f) - 0.078f); return d }
        override fun d(x: Float, y: Float, z: Float): Float {
            var d = BeastForms.horn(x, y, z, 0f, 0f, 0f, 0f, 0.44f, 0f, 0.115f, 0.080f); d = smin(d, ell(x, y - 0.50f, z, 0.110f, 0.095f, 0.075f), 0.06f)
            for (k in -1..1) d = smin(d, BeastForms.horn(x, y, z, k * 0.05f, 0.52f, 0f, k * 0.195f, 0.70f - abs(k) * 0.055f, 0.01f, 0.050f, 0.042f), 0.035f)
            return smin(d, tips(x, y, z), 0.025f)
        }
        override fun mat(x: Float, y: Float, z: Float) = if (tips(x, y, z) < 0.006f) 3 else 0
    }
}
