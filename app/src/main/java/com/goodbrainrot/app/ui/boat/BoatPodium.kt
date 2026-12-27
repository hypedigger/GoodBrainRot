package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Turbo Bateau — le podium au quai. La course finie, les quatre bateaux accostent ; les trois premiers bondissent sur
 * les marches, le quatrième reste à flot devant le quai. Le bateau de l'enfant est toujours celui que la caméra suit.
 *
 * Tout se calcule dans le repère du quai : +X à droite pour qui le regarde depuis l'eau, +Z vers le chenal, 0 = le
 * niveau de l'eau. Rien ici ne touche à la course : seulement des poses, à partir de l'instant [t].
 */
internal class BoatPodium {
    /** Un agencement du quai : les marches (première, deuxième, troisième), les mâts, les places à flot. */
    class Plan(val stepX: FloatArray, val stepZ: FloatArray, val top: FloatArray, val hz: Float, val halfX: Float, val halfZ: Float, val berth: FloatArray, val poles: FloatArray, val piles: FloatArray)

    /** Couché : trois marches côte à côte. Debout : la première derrière et bien plus haute, pour remplir l'image. */
    var plan = WIDE; private set
    /** Secondes depuis le début, -1 : pas de podium. */
    @Volatile var t = -1f; private set
    val on: Boolean get() = t >= 0f
    /** Bateau (indice dans BoatRace.all, 0 = l'enfant) à chaque place, de la première à la quatrième. */
    val order = IntArray(BoatRace.BOATS)
    /** Pose du bateau de chaque place, dans le monde. */
    val x = FloatArray(BoatRace.BOATS); val y = FloatArray(BoatRace.BOATS); val z = FloatArray(BoatRace.BOATS)
    val yaw = FloatArray(BoatRace.BOATS); val pitch = FloatArray(BoatRace.BOATS); val roll = FloatArray(BoatRace.BOATS)
    /** Vrai pendant que le bateau de cette place glisse sur l'eau (sillage). */
    val gliding = BooleanArray(BoatRace.BOATS)
    /** Caméra : position, puis point visé. */
    val cam = FloatArray(6)
    /** Degrés ajoutés à l'angle de vue habituel. */
    var fov = 0f; private set
    /** Le quai : position et cap de sa façade. */
    var ox = 0f; private set
    var oz = 0f; private set
    var face = 0f; private set
    private var c = 1f; private var s = 0f
    /** Place de l'enfant, à partir de 0. */
    var child = 0; private set

    fun wx(lx: Float, lz: Float) = ox + lx * c + lz * s
    fun wz(lx: Float, lz: Float) = oz - lx * s + lz * c
    fun lx(x: Float, z: Float) = (x - ox) * c - (z - oz) * s
    fun lz(x: Float, z: Float) = (x - ox) * s + (z - oz) * c

    /** [place] : la place de l'enfant (1 à 4) ; [rivals] : les autres (indices 1 à 3), du mieux classé au dernier. */
    fun start(place: Int, rivals: IntArray) {
        child = (place - 1).coerceIn(0, 3); var k = 0
        for (p in 0 until 4) order[p] = if (p == child) 0 else rivals[k++]
        val at = BoatTrack.course.podium; val i = BoatTrack.at(at[1]); val sd = if (at[0] < 0f) 0 else 1
        val lat = at[0] * (BoatTrack.edge[sd][i] - INSET)
        ox = BoatTrack.px[i] - BoatTrack.tz[i] * lat; oz = BoatTrack.pz[i] + BoatTrack.tx[i] * lat
        face = atan2(BoatTrack.tz[i] * at[0], -BoatTrack.tx[i] * at[0]); c = cos(face); s = sin(face)
        t = 0f
    }

    fun stop() { t = -1f }

    /** Instant où le bateau de la place [k] touche sa marche (ou, pour le quatrième, où on le salue). */
    fun landing(k: Int) = if (k == 3) CHEER else LEAP[k] + AIR

    /** Avance de [dt] et recalcule les poses. [time] : l'heure de la houle ; [aspect] : largeur sur hauteur de l'image. */
    fun step(dt: Float, time: Float, aspect: Float) {
        t += dt; plan = if (aspect < 1f) TALL else WIDE
        for (k in 0 until 4) pose(k, time)
        camera(aspect)
    }

    private fun ease(u: Float): Float { val v = u.coerceIn(0f, 1f); return v * v * (3f - 2f * v) }

    private fun pose(k: Int, time: Float) {
        // la file : 1 et 2 arrivent par la gauche, 3 et 4 par la droite ; le bateau à flot reste là où on le voit bien
        val afloat = k == 3
        val g = plan; val tall = g === TALL
        // (quatrième, l'enfant laisse d'abord bondir le vainqueur, puis vient tout près du quai)
        val slotX = if (!afloat) g.stepX[k] else if (child == 3) 0f else if (tall) 4.4f - 4.1f * ease((t - 2.5f) / 1.3f) else 9.4f
        val slotZ = if (!afloat) g.berth[k] else if (child == 3) g.berth[0] + (if (tall) 2.6f else 3f) - (if (tall) 3.1f else 2.3f) * ease((t - 2.4f) / 0.9f) else if (tall) 8.2f - 3.6f * ease((t - 2.5f) / 1.3f) else 1.2f
        val from = if (k == 0 || k == 1) -1f else 1f
        val u = min(1f, t / (1.25f + 0.12f * k)); val left = (1f - u) * (1f - u) * (1f - 0.35f * u)
        var lx = slotX + from * 15f * left; var lz = slotZ + 1.6f * left
        val along = -from * 0.5f * PI.toFloat()           // le long du quai
        val rest = if (afloat) (if (child == 3) 0.62f else -1.15f) else REST[k]
        gliding[k] = u < 1f && t < 9f
        val fx = wx(lx, lz); val fz = wz(lx, lz)
        val sea = BoatWaves.height(fx, fz, time) * 0.9f + 0.05f
        val v = if (afloat) ease((t - 1.1f) / 0.9f) else ((t - LEAP[k]) / AIR).coerceIn(0f, 1f); val sv = ease(v)
        var ly = sea; var nose = 0.05f + 0.10f * left; var lean = 0.03f * sin(time * 1.3f + k)
        var turn = along + (rest - along) * sv
        if (!afloat) {
            val top = g.top[k] + KEEL
            lx += (g.stepX[k] - lx) * sv; lz += (g.stepZ[k] - lz) * sv
            ly = sea + (top - sea) * sv + 4f * v * (1f - v) * 1.5f
            nose = nose * (1f - sv) + 0.34f * sin(v * PI.toFloat() * 2f) * (1f - v * 0.4f)
            lean *= 1f - sv
            val a = t - LEAP[k] - AIR
            if (a > 0f) { ly += 0.20f * exp(-4.5f * a) * abs(sin(9f * a)); nose += 0.10f * exp(-3.5f * a) * sin(13f * a) }
        }
        // la fête : l'enfant sautille plus haut et plus souvent que les autres, puis tout se calme
        val me = k == child; val p = t - CHEER - (if (me) 0f else 0.17f * (k + 1))
        if (p > 0f && !(afloat && !me)) {
            val every = if (me) 0.92f else 1.38f; val n = (p / every).toInt(); val q = p - n * every; val h = q / 0.52f
            if (h < 1f && CHEER + n * every < DUR - 0.4f) {
                ly += 4f * h * (1f - h) * (if (me) 0.62f else 0.26f); nose += 0.16f * sin(h * 2f * PI.toFloat()); turn += (if (n % 2 == 0) 0.16f else -0.16f) * sin(h * PI.toFloat())
            }
        }
        x[k] = wx(lx, lz); z[k] = wz(lx, lz); y[k] = ly; yaw[k] = face + turn; pitch[k] = nose; roll[k] = lean
    }

    /** Un lent travelling qui part du quai entier et se rapproche du bateau de l'enfant. */
    private fun camera(aspect: Float) {
        val u = ease(t / 5f); val afloat = child == 3; fov = 0f
        if (plan === TALL) {
            // debout : la distance est celle où les trois marches remplissent la largeur ; l'œil est bas, il y a peu d'eau devant
            val k = 2f * TAN33 * max(aspect, 0.42f); val f0 = max(11.6f / k, 18.6f); val far = min(f0 + ((if (afloat) max(10.6f / k, 14f) else max(9.9f / k, 11.8f)) - f0) * ease((t - 1.6f) / 3.4f), 20f)
            val cx = if (afloat) 0f else plan.stepX[child]; val tx = cx * 0.16f * u
            // (tablette : la fiche d'arrivée vient en bas, le quai se tient au-dessus)
            val eye = far / 20f; val ty = (if (afloat) 2.7f else 3.4f) + 1.3f * eye * eye
            cam[0] = wx(tx + 0.7f * (1f - u), 1.2f + far); cam[1] = 4.6f - 0.4f * u; cam[2] = wz(tx + 0.7f * (1f - u), 1.2f + far)
            cam[3] = wx(tx, 0f); cam[4] = ty; cam[5] = wz(tx, 0f)
            return
        }
        val cx = if (afloat) 0f else plan.stepX[child]
        val a = if (afloat) 16.4f else 14.6f; val b = if (afloat) 14.6f else 11.0f; val z0 = a + (b - a) * u
        val x0 = 3.4f * (1f - u) + cx * 0.46f * u - (if (afloat) 1.6f * u else 0f)
        cam[0] = wx(x0, z0); cam[1] = if (afloat) 5.6f else 4.5f - 0.4f * u; cam[2] = wz(x0, z0)
        val tx = cx * 0.66f * u; val tz = if (afloat) 2.4f else 0f
        cam[3] = wx(tx, tz); cam[4] = if (afloat) 1.5f else 2.5f; cam[5] = wz(tx, tz)
    }

    companion object {
        /** Durée de la cérémonie (s) ; le décor continue de vivre derrière la fiche d'arrivée. */
        const val DUR = 6.2f
        /** Du milieu du quai à la ligne d'eau du rivage (m). */
        const val INSET = 4.3f
        const val DECK = 1.12f
        /** Tangente du demi-angle de vue, debout (66°). */
        private const val TAN33 = 0.6494f
        /** Instants des bonds (premier, deuxième, troisième : le vainqueur en dernier), durée d'un bond, début de la fête. */
        private val LEAP = floatArrayOf(2.30f, 1.85f, 1.40f)
        private const val AIR = 0.62f
        const val CHEER = 3.05f
        val WIDE = Plan(floatArrayOf(0f, -4.05f, 4.05f), floatArrayOf(-0.35f, -0.35f, -0.35f), floatArrayOf(DECK + 1.46f, DECK + 1.04f, DECK + 0.74f), 1.72f, 6.6f, 2.75f, floatArrayOf(5.7f, 4.7f, 4.8f),
            floatArrayOf(-6.1f, -2.35f, 6.7f, 0f, -2.75f, 7.3f, 6.1f, -2.35f, 6.7f), floatArrayOf(-6.2f, -3.7f, -1.25f, 1.25f, 3.7f, 6.2f))
        val TALL = Plan(floatArrayOf(0f, -2.15f, 2.15f), floatArrayOf(-1.55f, 1.20f, 1.20f), floatArrayOf(DECK + 3.35f, DECK + 1.40f, DECK + 0.86f), 1.36f, 4.45f, 2.95f, floatArrayOf(7.4f, 5.0f, 5.0f),
            floatArrayOf(-3.95f, -2.55f, 8.0f, 0f, -2.90f, 9.7f, 3.95f, -2.55f, 8.0f), floatArrayOf(-4.05f, -2.05f, 0f, 2.05f, 4.05f))
        private val REST = floatArrayOf(0.52f, 0.66f, -0.66f)
        /** De la quille à l'origine du bateau : posé sur son ber. */
        private const val KEEL = 0.30f

        /** Les papiers de la fête : corail, crème, or, bleu-vert, bleu nuit (mats). */
        val PAPER = floatArrayOf(0.86f, 0.36f, 0.27f, 0.97f, 0.92f, 0.80f, 0.93f, 0.70f, 0.28f, 0.22f, 0.60f, 0.58f, 0.24f, 0.36f, 0.60f)

        /** Le quai de bois sur ses pieux, les trois marches numérotées, les mâts et les guirlandes. */
        fun mesh(g: Plan): FloatArray {
            val hw = g.halfX; val hd = g.halfZ; val poles = g.poles; val ends = g.piles.last()
            val b = BoatMeshBuilder(9000); val rnd = java.util.Random(6)
            fun wood(k: Float, f: (Float, Float, Float) -> Unit) { val w = k * (0.90f + 0.14f * rnd.nextFloat()); f(0.70f * w, 0.52f * w, 0.35f * w) }
            // pieux, un peu irréguliers, pied sombre et tête claire
            for (px in g.piles) for (pz in floatArrayOf(0.45f - hd, 0.2f, hd - 0.13f)) {
                val e = 0.06f * (rnd.nextFloat() - 0.5f); val front = pz > 2f; val top = if (front) DECK + 0.20f + 0.07f * rnd.nextFloat() else DECK - 0.1f
                b.cyl(px + e, -2.2f, pz, px, 0.35f, pz, 0.20f, 0.19f, 9, 0.24f, 0.21f, 0.17f, false); b.cyl(px, 0.35f, pz, px, top, pz, 0.19f, 0.17f, 9, 0.52f, 0.38f, 0.26f)
                if (front) { b.cyl(px, top - 0.15f, pz, px, top - 0.05f, pz, 0.20f, 0.20f, 9, 0.90f, 0.84f, 0.70f, false) }
            }
            // poutres et platelage
            for (bz in floatArrayOf(0.55f - hd, 0.2f, hd - 0.25f)) b.box(0f, DECK - 0.24f, bz, hw, 0.12f, 0.12f, 0f, 0.48f, 0.35f, 0.24f)
            val n = (hw * 3.64f).toInt()
            for (i in 0 until n) wood(1f) { r, v, l -> b.box(-hw + (i + 0.5f) * 2f * hw / n, DECK - 0.06f, 0f, hw / n * 0.93f, 0.06f, hd, 0f, r, v, l) }
            // la passerelle vers la terre
            for (i in 0 until 9) wood(0.94f) { r, v, l -> b.box(0f, DECK - 0.08f, -hd - 0.28f - i * 0.56f, 1.25f, 0.05f, 0.255f, 0f, r, v, l) }
            // corde tendue d'un pieu à l'autre, en façade
            var p = -ends
            for (q in g.piles.drop(1)) { sag(b, p, DECK + 0.13f, hd + 0.05f, q, DECK + 0.13f, hd + 0.05f, 0.20f, 6, 0.032f, 0.88f, 0.79f, 0.58f); p = q }
            // les trois marches : planches debout peintes, dessus clair, tapis sombre où se pose le bateau
            val paint = floatArrayOf(0.84f, 0.60f, 0.24f, 0.30f, 0.52f, 0.56f, 0.76f, 0.38f, 0.27f)
            for (k in 0 until 3) {
                val cx = g.stepX[k]; val cz = g.stepZ[k]; val top = g.top[k]; val h = (top - DECK) / 2f; val hx = 1.92f; val hz = g.hz; val m = 8
                for (i in 0 until m) {
                    val w = 0.92f + 0.12f * rnd.nextFloat(); val px = cx - hx + (i + 0.5f) * 2f * hx / m
                    for (e in -1..1 step 2) b.box(px, DECK + h - 0.05f, cz + e * hz, hx / m * 0.955f, h - 0.05f, 0.05f, 0f, paint[k * 3] * w, paint[k * 3 + 1] * w, paint[k * 3 + 2] * w)
                }
                for (e in -1..1 step 2) b.box(cx + e * (hx - 0.03f), DECK + h - 0.05f, cz, 0.05f, h - 0.05f, hz, 0f, paint[k * 3] * 0.86f, paint[k * 3 + 1] * 0.86f, paint[k * 3 + 2] * 0.86f)
                b.box(cx, top - 0.05f, cz, hx + 0.09f, 0.055f, hz + 0.10f, 0f, 0.86f, 0.74f, 0.55f)
                disc(b, cx, top + 0.012f, cz, 1.62f, min(1.50f, hz - 0.12f), 0.36f, 0.30f, 0.25f)
                digit(b, k + 1, cx, if (h > 1.2f) top - 0.85f else DECK + h - 0.03f, cz + hz + 0.06f, min(h * 0.72f, 0.46f))
            }
            // mâts, pommes dorées
            for (i in poles.indices step 3) {
                val x = poles[i]; val z = poles[i + 1]; val h = poles[i + 2]
                b.cyl(x, DECK - 0.1f, z, x, h, z, 0.075f, 0.050f, 9, 0.94f, 0.90f, 0.82f); b.ball(x, h + 0.08f, z, 0.12f, 0.12f, 0.12f, 9, 0.88f, 0.66f, 0.30f)
            }
            // deux guirlandes de fanions au-dessus des marches
            val px = poles[6]; val pz = poles[7]; val hi = poles[8] - 0.8f; val mid = if (hi > 6.5f) hi + 0.4f else hi - 0.5f; val post = ends - 0.05f; val low = hi - 1.5f
            garland(b, -px, hi, pz, 0f, mid, poles[4], 0); garland(b, 0f, mid, poles[4], px, hi, pz, 3)
            for (e in -1..1 step 2) { b.cyl(post * e, DECK - 0.1f, hd - 0.45f, post * e, low, hd - 0.45f, 0.070f, 0.050f, 9, 0.94f, 0.90f, 0.82f); b.ball(post * e, low + 0.07f, hd - 0.45f, 0.11f, 0.11f, 0.11f, 9, 0.88f, 0.66f, 0.30f) }
            garland(b, -post, low - 0.1f, hd - 0.45f, -px, hi - 0.2f, pz, 1); garland(b, post, low - 0.1f, hd - 0.45f, px, hi - 0.2f, pz, 2)
            return b.trimmed()
        }

        /** Drapeau à damier crème et bleu nuit, accroché le long de Y, qui flotte vers +X. */
        fun flag(): FloatArray {
            val b = BoatMeshBuilder(1500); val nx = 8; val ny = 5; val w = 1.75f; val h = 1.10f
            fun wz(u: Float) = 0.13f * sin(u * 6.4f) * u
            fun wy(u: Float) = -0.10f * u * u
            for (i in 0 until nx) for (j in 0 until ny) {
                val u0 = i / nx.toFloat(); val u1 = (i + 1f) / nx; val y0 = -h + j * h / ny; val y1 = y0 + h / ny; val dark = (i / 1 + j) % 2 == 0
                val r = if (dark) 0.17f else 0.95f; val g = if (dark) 0.25f else 0.91f; val l = if (dark) 0.40f else 0.82f
                b.quad(u0 * w, y0 + wy(u0), wz(u0), u1 * w, y0 + wy(u1), wz(u1), u1 * w, y1 + wy(u1), wz(u1), u0 * w, y1 + wy(u0), wz(u0), r, g, l)
                b.quad(u0 * w, y1 + wy(u0), wz(u0) - 0.006f, u1 * w, y1 + wy(u1), wz(u1) - 0.006f, u1 * w, y0 + wy(u1), wz(u1) - 0.006f, u0 * w, y0 + wy(u0), wz(u0) - 0.006f, r, g, l)
            }
            return b.trimmed()
        }

        private fun disc(b: BoatMeshBuilder, x: Float, y: Float, z: Float, rx: Float, rz: Float, r: Float, g: Float, l: Float) {
            val n = 28
            for (i in 0 until n) {
                val a = i * 2f * PI.toFloat() / n; val e = (i + 1) * 2f * PI.toFloat() / n
                b.v(x, y, z, 0f, 1f, 0f, r, g, l); b.v(x + cos(a) * rx, y, z + sin(a) * rz, 0f, 1f, 0f, r * 1.25f, g * 1.25f, l * 1.25f); b.v(x + cos(e) * rx, y, z + sin(e) * rz, 0f, 1f, 0f, r * 1.25f, g * 1.25f, l * 1.25f)
            }
        }

        /** Chiffre en lattes crème, haut de 2 × [h], sur la façade d'une marche. */
        private fun digit(b: BoatMeshBuilder, k: Int, cx: Float, cy: Float, z: Float, h: Float) {
            val p = when (k) {
                1 -> floatArrayOf(-0.32f, 0.58f, 0.10f, 1f, 0.10f, -1f)
                2 -> floatArrayOf(-0.50f, 0.52f, -0.34f, 0.86f, 0f, 1f, 0.36f, 0.86f, 0.50f, 0.50f, 0.38f, 0.12f, -0.52f, -1f, 0.56f, -1f)
                else -> floatArrayOf(-0.48f, 0.76f, -0.18f, 1f, 0.22f, 0.98f, 0.48f, 0.72f, 0.42f, 0.30f, 0.02f, 0.08f, 0.46f, -0.14f, 0.54f, -0.58f, 0.26f, -0.94f, -0.18f, -1f, -0.52f, -0.74f)
            }
            val w = 0.20f * h
            for (i in 0 until p.size - 2 step 2) b.cyl(cx + p[i] * h, cy + p[i + 1] * h, z, cx + p[i + 2] * h, cy + p[i + 3] * h, z, w, w, 8, 0.97f, 0.93f, 0.84f, false)
            for (i in p.indices step 2) b.ball(cx + p[i] * h, cy + p[i + 1] * h, z, w, w, w, 8, 0.97f, 0.93f, 0.84f)
        }

        private fun sag(b: BoatMeshBuilder, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, drop: Float, n: Int, r: Float, cr: Float, cg: Float, cb: Float) {
            fun y(u: Float) = y0 + (y1 - y0) * u - 4f * drop * u * (1f - u)
            for (i in 0 until n) { val u = i / n.toFloat(); val v = (i + 1f) / n; b.cyl(x0 + (x1 - x0) * u, y(u), z0 + (z1 - z0) * u, x0 + (x1 - x0) * v, y(v), z0 + (z1 - z0) * v, r, r, 5, cr, cg, cb, false) }
        }

        private fun garland(b: BoatMeshBuilder, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, first: Int) {
            val drop = 0.42f; sag(b, x0, y0, z0, x1, y1, z1, drop, 12, 0.020f, 0.88f, 0.79f, 0.58f)
            val n = 9; b.flag = 2f; b.ax = x0; b.az = z0
            for (i in 0 until n) {
                val u = (i + 0.5f) / n; val e = 0.036f
                fun x(q: Float) = x0 + (x1 - x0) * q
                fun z(q: Float) = z0 + (z1 - z0) * q
                fun y(q: Float) = y0 + (y1 - y0) * q - 4f * drop * q * (1f - q)
                val k = ((i + first) % 5) * 3; val r = PAPER[k]; val g = PAPER[k + 1]; val l = PAPER[k + 2]
                b.tri(x(u - e), y(u - e), z(u - e), x(u), y(u) - 0.52f, z(u) + 0.05f, x(u + e), y(u + e), z(u + e), r, g, l); b.tri(x(u - e), y(u - e), z(u - e), x(u + e), y(u + e), z(u + e), x(u), y(u) - 0.52f, z(u) + 0.05f, r, g, l)
            }
            b.flag = 0f; b.ax = 0f; b.az = 0f
        }

        /** Du mieux classé au dernier : les adversaires (indices 1 à 3 dans BoatRace.all). */
        fun ranked(race: BoatRace): IntArray {
            val r = intArrayOf(1, 2, 3); val rank = IntArray(4) { race.rankOf(race.all[it]) }
            for (i in 1..2) { var j = i; while (j > 0 && rank[r[j]] < rank[r[j - 1]]) { val q = r[j]; r[j] = r[j - 1]; r[j - 1] = q; j-- } }
            return r
        }
    }
}
