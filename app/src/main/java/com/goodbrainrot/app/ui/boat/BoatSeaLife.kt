package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// « Turbo Glisse » — la vie sous l'eau : bancs de poissons, tortues, raies, et deux baleines au large.
//
// Tout est décor (aucune collision). Poissons, tortues et raies tournent en rond sur des cercles fixes :
// leurs paramètres sont rangés DANS les sommets (centre, rayon, phase, vitesse, profondeur), le shader
// les fait nager — un seul appel de dessin pour tout le petit peuple, rien à calculer par image.
// Les baleines ont leur propre matrice (calculée ici chaque image) : elles croisent sous l'eau, remontent
// de temps en temps, soufflent, puis replongent en levant la queue.
// Style : formes rondes à facettes, couleurs vives, pas de visage (règle du projet).
//
// Sommet = 17 flottants : position (3), normale (3), couleur (3), orbite (centre x, centre z, rayon, phase),
// mouvement (vitesse angulaire rad/s, hauteur, poids d'animation, espèce 0 poisson / 1 tortue / 2 raie / 3 baleine).
// ===========================================================================
internal object BoatSeaLife {
    const val STRIDE = 17
    private const val TWO_PI = (2.0 * PI).toFloat()

    /** Petit peuple du circuit en place (un seul maillage). */
    fun small(): FloatArray = buildSmall()
    /** Baleine (une seule, dessinée deux fois avec deux matrices). */
    val whale: FloatArray by lazy { buildWhale() }

    // ------------------------------------------------------------------ baleines
    /** Deux baleines : centre du cercle (x, z), rayon, décalage du cycle (s). Au large, vues depuis le circuit. */
    val WHALES = floatArrayOf(
        -30f, 270f, 30f, 0f,
        20f, -185f, 26f, 13f
    )
    const val WHALE_PERIOD = 26f

    /**
     * Pose d'une baleine à l'instant [t] : écrit x, y, z, cap, tangage (rad, positif = nez vers le bas) dans [out].
     * Cycle : croisière sous l'eau, remontée (le dos crève la surface, souffle), plongée queue levée.
     */
    fun whalePose(k: Int, t: Float, out: FloatArray) {
        val cx = WHALES[k * 4]; val cz = WHALES[k * 4 + 1]; val r = WHALES[k * 4 + 2]; val off = WHALES[k * 4 + 3]
        val ang = (t + off) * 0.075f + k * 2.1f
        out[0] = cx + cos(ang) * r; out[2] = cz + sin(ang) * r
        // tangente (sens trigonométrique) → cap (sin c, cos c) = (-sin a, cos a)
        out[3] = kotlin.math.atan2(-sin(ang), cos(ang))
        val u = (((t + off) % WHALE_PERIOD) + WHALE_PERIOD) % WHALE_PERIOD / WHALE_PERIOD
        var y = -4.2f; var pitch = 0f
        when {
            u < 0.08f -> { val s = u / 0.08f; y = -4.2f + 3.3f * smooth(s); pitch = -0.18f * sin(PI.toFloat() * s) }      // remonte
            u < 0.30f -> { val s = (u - 0.08f) / 0.22f; y = -0.9f + 0.12f * sin(s * 9f) }                                 // en surface
            u < 0.42f -> { val s = (u - 0.30f) / 0.12f; y = -0.9f - 2.6f * smooth(s); pitch = 0.62f * sin(PI.toFloat() * min(1f, s * 1.15f)) }  // plonge, queue levée
            u < 0.50f -> { val s = (u - 0.42f) / 0.08f; y = -3.5f - 0.7f * s }
        }
        out[1] = y; out[4] = pitch
    }

    /** Vrai pendant le souffle (début du passage en surface). */
    fun whaleBlowing(k: Int, t: Float): Boolean {
        val off = WHALES[k * 4 + 3]
        val u = (((t + off) % WHALE_PERIOD) + WHALE_PERIOD) % WHALE_PERIOD / WHALE_PERIOD
        return (u > 0.09f && u < 0.135f) || (u > 0.20f && u < 0.225f)
    }

    private fun smooth(s: Float): Float { val c = s.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }

    // ------------------------------------------------------------------ placement du petit peuple
    private class Out { var d = FloatArray(60000 * STRIDE); var n = 0 }

    private fun emit(o: Out, mesh: FloatArray, cx: Float, cz: Float, rad: Float, ph: Float, spd: Float, y: Float, kind: Float, scale: Float, len: Float) {
        val nv = mesh.size / BoatMeshBuilder.STRIDE
        while ((o.n + nv) * STRIDE > o.d.size) o.d = o.d.copyOf(o.d.size * 2)
        for (v in 0 until nv) {
            val s = v * BoatMeshBuilder.STRIDE
            var p = o.n * STRIDE
            val x = mesh[s] * scale; val yy = mesh[s + 1] * scale; val z = mesh[s + 2] * scale
            o.d[p++] = x; o.d[p++] = yy; o.d[p++] = z
            o.d[p++] = mesh[s + 3]; o.d[p++] = mesh[s + 4]; o.d[p++] = mesh[s + 5]
            o.d[p++] = mesh[s + 6]; o.d[p++] = mesh[s + 7]; o.d[p++] = mesh[s + 8]
            o.d[p++] = cx; o.d[p++] = cz; o.d[p++] = rad; o.d[p++] = ph
            // poids d'animation : queue du poisson, nageoires de la tortue (drapeau du maillage), ailes de la raie
            val w = when (kind) {
                0f -> ((-mesh[s + 2] / len) + 0.25f).coerceIn(0f, 1.2f)
                1f -> mesh[s + 11]
                else -> (abs(mesh[s]) / len).coerceIn(0f, 1f)
            }
            o.d[p++] = spd; o.d[p++] = y; o.d[p++] = w; o.d[p] = kind
            o.n++
        }
    }

    /** Vrai si tout le cercle (élargi de [margin]) reste au-dessus du fond avec au moins [clear] m d'eau sous la nage. */
    private fun fits(cx: Float, cz: Float, r: Float, margin: Float, y: Float, clear: Float): Boolean {
        for (k in 0 until 24) {
            val a = k * TWO_PI / 24f
            for (rr in floatArrayOf(r - margin, r + margin)) {
                if (BoatTrack.groundAt(cx + cos(a) * rr, cz + sin(a) * rr) > y - clear) return false
            }
        }
        return true
    }

    private fun at(i: Int, lat: Float, out: FloatArray) {
        out[0] = BoatTrack.px[i] - BoatTrack.tz[i] * lat; out[1] = BoatTrack.pz[i] + BoatTrack.tx[i] * lat
    }

    private fun buildSmall(): FloatArray {
        BoatTrack.ensure()
        val rnd = java.util.Random(77)
        val o = Out()
        val n = BoatTrack.n
        val c = FloatArray(2)
        var schoolsOk = 0; var turtles = 0; var rays = 0
        // poissons : 3 livrées (poisson-clown orange à bandes blanches, chirurgien bleu à queue jaune, poisson jaune)
        val fishMeshes = arrayOf(fish(0), fish(1), fish(2))
        val schools = 14
        for (s in 0 until schools) {
            val i = ((s + 0.35f) * n / schools).toInt()
            // un banc sur deux sous le chenal (on passe au-dessus), les autres près d'une rive, là où l'eau s'éclaircit
            val inChannel = s % 2 == 0
            val side = if (s % 4 < 2) 1f else -1f
            var rad: Float; var y: Float
            if (inChannel) { at(i, side * 1.5f * rnd.nextFloat(), c); rad = 3.2f + 1.2f * rnd.nextFloat(); y = -1.1f }
            else { at(i, side * (6f + 1.5f * rnd.nextFloat()), c); rad = 2.8f + 0.8f * rnd.nextFloat(); y = -0.95f }
            if (!fits(c[0], c[1], rad, 1.9f, y, 0.35f)) { rad *= 0.7f; if (!fits(c[0], c[1], rad, 1.6f, y, 0.35f)) continue }
            schoolsOk++
            val livery = s % 3
            val dir = if (rnd.nextBoolean()) 1f else -1f
            val count = 11 + rnd.nextInt(5)
            for (f in 0 until count) {
                val r = rad + (rnd.nextFloat() - 0.5f) * 1.8f
                val spd = dir * (1.6f + 0.3f * rnd.nextFloat()) / r
                emit(o, fishMeshes[livery], c[0], c[1], r, f * 0.36f + rnd.nextFloat() * 0.25f, spd, y + (rnd.nextFloat() - 0.5f) * 0.3f, 0f, 1.35f + 0.3f * rnd.nextFloat(), 0.5f)
            }
        }
        // tortues : de lents cercles sous le chenal
        val turtle = turtle()
        for (k in 0 until 6) {
            val i = ((k + 0.7f) * n / 6f).toInt()
            at(i, (if (k % 2 == 0) 1f else -1f) * 1.5f, c)
            var r = 5.5f + 1.5f * rnd.nextFloat()
            if (!fits(c[0], c[1], r, 1.2f, -1.45f, 0.6f)) { r = 4f; if (!fits(c[0], c[1], r, 1.2f, -1.45f, 0.6f)) continue }
            turtles++
            emit(o, turtle, c[0], c[1], r, rnd.nextFloat() * TWO_PI, (if (k % 2 == 0) 1f else -1f) * 0.9f / r, -1.45f, 1f, 1.25f, 1f)
        }
        // raies : elles planent plus bas, ailes ondulantes
        val ray = ray()
        for (k in 0 until 5) {
            val i = ((k + 0.15f) * n / 5f).toInt()
            at(i, (if (k % 2 == 0) -1f else 1f) * 1.0f, c)
            var r = 5.5f + 1.5f * rnd.nextFloat()
            if (!fits(c[0], c[1], r, 1.8f, -2.1f, 0.6f)) { r = 4f; if (!fits(c[0], c[1], r, 1.8f, -2.1f, 0.6f)) continue }
            rays++
            emit(o, ray, c[0], c[1], r, rnd.nextFloat() * TWO_PI, (if (k % 2 == 0) -1f else 1f) * 1.9f / r, -2.1f, 2f, 1f, 1.6f)
        }
        android.util.Log.i("BoatGl", "sea life: $schoolsOk schools, $turtles turtles, $rays rays, ${o.n} vertices")
        return o.d.copyOf(o.n * STRIDE)
    }

    // ------------------------------------------------------------------ maillages (nez vers +Z, origine au centre)
    /** Poisson dodu : corps ovale, queue en V, nageoire dorsale. [livery] : 0 clown, 1 chirurgien bleu, 2 jaune. */
    private fun fish(livery: Int): FloatArray {
        val b = BoatMeshBuilder(400)
        val L = 0.32f
        when (livery) {
            0 -> {
                b.ball(0f, 0f, 0f, 0.11f, 0.15f, L, 7, 1f, 0.50f, 0.12f)
                // deux bandes blanches (anneaux légèrement plus gros)
                b.ball(0f, 0f, 0.08f, 0.118f, 0.158f, 0.035f, 7, 0.99f, 0.98f, 0.95f)
                b.ball(0f, 0f, -0.12f, 0.10f, 0.135f, 0.03f, 7, 0.99f, 0.98f, 0.95f)
            }
            1 -> b.ball(0f, 0f, 0f, 0.10f, 0.17f, L, 7, 0.20f, 0.42f, 0.95f, r2 = 0.42f, g2 = 0.62f, b2 = 1f, split = -0.3f)
            else -> b.ball(0f, 0f, 0f, 0.10f, 0.18f, L * 0.9f, 7, 1f, 0.86f, 0.16f)
        }
        val tr = if (livery == 1) 1f else if (livery == 0) 1f else 1f
        val tg = if (livery == 1) 0.85f else if (livery == 0) 0.55f else 0.80f
        val tb = if (livery == 1) 0.15f else if (livery == 0) 0.15f else 0.12f
        // queue en V (deux triangles) et nageoire dorsale
        b.tri(0f, 0f, -L * 0.85f, 0f, 0.17f, -L * 1.45f, 0f, 0.02f, -L * 1.2f, tr, tg, tb)
        b.tri(0f, 0f, -L * 0.85f, 0f, -0.02f, -L * 1.2f, 0f, -0.17f, -L * 1.45f, tr, tg, tb)
        b.tri(0f, 0.13f, 0.08f, 0f, 0.24f, -0.08f, 0f, 0.12f, -0.18f, tr, tg, tb)
        return b.trimmed()
    }

    /** Tortue : carapace bombée à écailles plus claires, tête ronde, quatre nageoires (drapeau 1 = elles battent). */
    private fun turtle(): FloatArray {
        val b = BoatMeshBuilder(1500)
        b.ball(0f, 0.05f, 0f, 0.55f, 0.24f, 0.68f, 10, 0.36f, 0.56f, 0.30f, r2 = 0.88f, g2 = 0.82f, b2 = 0.55f, split = -0.25f)
        // écailles : petites bosses plus claires sur le dos
        for (k in 0 until 5) {
            val a = k * TWO_PI / 5f
            b.ball(sin(a) * 0.30f, 0.20f, cos(a) * 0.36f, 0.16f, 0.06f, 0.18f, 6, 0.52f, 0.70f, 0.38f)
        }
        b.ball(0f, 0.25f, 0f, 0.18f, 0.06f, 0.20f, 6, 0.52f, 0.70f, 0.38f)
        b.ball(0f, 0.06f, 0.82f, 0.17f, 0.15f, 0.21f, 7, 0.55f, 0.74f, 0.45f)      // tête (sans visage)
        // nageoires : avant longues, arrière courtes
        for (side in -1..1 step 2) {
            val sd = side.toFloat()
            b.flag = 1f
            b.tri(sd * 0.40f, 0.02f, 0.38f, sd * 1.05f, -0.02f, 0.18f, sd * 0.45f, 0f, 0.12f, 0.50f, 0.70f, 0.42f)
            b.tri(sd * 0.40f, 0.02f, 0.38f, sd * 0.95f, 0.01f, 0.42f, sd * 1.05f, -0.02f, 0.18f, 0.50f, 0.70f, 0.42f)
            b.flag = -0.6f
            b.tri(sd * 0.38f, 0f, -0.45f, sd * 0.70f, -0.02f, -0.68f, sd * 0.30f, 0f, -0.62f, 0.50f, 0.70f, 0.42f)
            b.flag = 0f
        }
        return b.trimmed()
    }

    /** Raie : losange souple (dos bleu nuit tacheté, ventre blanc), longue queue fine. */
    private fun ray(): FloatArray {
        val b = BoatMeshBuilder(600)
        val span = 1.6f; val nose = 0.9f; val back = -0.7f
        val nx = 6; val nz = 4
        // grille du dos : la hauteur suit un léger dôme, les ailes ondulent dans le shader (poids = |x|)
        for (i in 0 until nx) for (j in 0 until nz) {
            for (side in -1..1 step 2) {
                val sd = side.toFloat()
                val x0 = sd * span * i / nx; val x1 = sd * span * (i + 1) / nx
                val v0 = j.toFloat() / nz; val v1 = (j + 1f) / nz
                fun zAt(x: Float, v: Float): Float { val w = 1f - abs(x) / span; return back * w + (nose * w - back * w) * v }
                fun yAt(x: Float, v: Float): Float { val w = 1f - abs(x) / span; return 0.18f * w * w * sin(PI.toFloat() * v) }
                val spot = (i + j) % 3 == 0
                val r = if (spot) 0.24f else 0.15f; val g = if (spot) 0.36f else 0.24f; val bl = if (spot) 0.52f else 0.38f
                b.quad(x0, yAt(x0, v0), zAt(x0, v0), x1, yAt(x1, v0), zAt(x1, v0), x1, yAt(x1, v1), zAt(x1, v1), x0, yAt(x0, v1), zAt(x0, v1), r, g, bl)
            }
        }
        b.cyl(0f, 0.02f, back, 0f, 0.02f, back - 1.6f, 0.05f, 0.01f, 4, 0.15f, 0.22f, 0.32f, false)
        return b.trimmed()
    }

    /** Baleine bleue à ventre clair, ~15 m : corps fuselé, nageoires, nageoire caudale (drapeau 1 = elle bat). */
    private fun buildWhale(): FloatArray {
        val b = BoatMeshBuilder(6000)
        val top = floatArrayOf(0.30f, 0.42f, 0.58f); val belly = floatArrayOf(0.86f, 0.90f, 0.92f)
        b.ball(0f, 0f, 0.5f, 2.1f, 1.8f, 6.8f, 16, top[0], top[1], top[2], r2 = belly[0], g2 = belly[1], b2 = belly[2], split = -0.35f)
        b.ball(0f, 0.1f, 4.6f, 1.75f, 1.45f, 2.6f, 12, top[0], top[1], top[2], r2 = belly[0], g2 = belly[1], b2 = belly[2], split = -0.30f)
        // pédoncule de la queue
        b.cyl(0f, 0.15f, -5.4f, 0f, 0.35f, -9.4f, 1.15f, 0.35f, 10, top[0], top[1], top[2], false)
        // petite bosse dorsale
        b.ball(0f, 1.55f, -3.2f, 0.25f, 0.45f, 0.8f, 6, top[0] * 0.9f, top[1] * 0.9f, top[2] * 0.9f)
        // nageoires pectorales
        for (side in -1..1 step 2) {
            val sd = side.toFloat()
            b.tri(sd * 1.7f, -0.8f, 2.8f, sd * 4.0f, -1.7f, 1.2f, sd * 1.8f, -0.9f, 1.2f, top[0], top[1], top[2])
        }
        // nageoire caudale (deux lobes) : elle bat
        b.flag = 1f
        for (side in -1..1 step 2) {
            val sd = side.toFloat()
            b.tri(0f, 0.35f, -9.0f, sd * 3.3f, 0.45f, -11.0f, sd * 0.4f, 0.35f, -10.4f, top[0] * 0.85f, top[1] * 0.85f, top[2] * 0.85f)
            b.tri(0f, 0.35f, -9.0f, sd * 3.0f, 0.45f, -10.1f, sd * 3.3f, 0.45f, -11.0f, top[0] * 0.85f, top[1] * 0.85f, top[2] * 0.85f)
        }
        b.flag = 0f
        val m = b.trimmed()
        val nv = m.size / BoatMeshBuilder.STRIDE
        val out = FloatArray(nv * STRIDE)
        for (v in 0 until nv) {
            val s = v * BoatMeshBuilder.STRIDE; var p = v * STRIDE
            for (q in 0 until 9) out[p++] = m[s + q]
            out[p++] = 0f; out[p++] = 0f; out[p++] = 0f; out[p++] = 0f
            // poids de la queue : 0 sur le corps, monte vers les lobes
            val w = if (m[s + 11] > 0.5f) 1f else ((-m[s + 2] - 6f) / 4f).coerceIn(0f, 0.6f)
            out[p++] = 0f; out[p++] = 0f; out[p++] = w; out[p] = 3f
        }
        return out
    }
}
