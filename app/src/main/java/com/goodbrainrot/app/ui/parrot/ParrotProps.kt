package com.goodbrainrot.app.ui.parrot

import com.goodbrainrot.app.audio.FunVoice
import com.goodbrainrot.app.ui.mascot.Costume
import com.goodbrainrot.app.ui.mascot.Disguise
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotExtra
import com.goodbrainrot.app.ui.mascot.MascotGeo
import com.goodbrainrot.app.ui.mascot.MascotGeo.Solid
import com.goodbrainrot.app.ui.mascot.MascotGeo.capsule
import com.goodbrainrot.app.ui.mascot.MascotGeo.ell
import com.goodbrainrot.app.ui.mascot.MascotGeo.len
import com.goodbrainrot.app.ui.mascot.MascotGeo.len2
import com.goodbrainrot.app.ui.mascot.MascotGeo.smax
import com.goodbrainrot.app.ui.mascot.MascotGeo.smin
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Ce que devient la mascotte avec chaque voix : sa peau, ses accessoires, sa taille. */
internal class VoiceLook(val disguise: Disguise, val scale: Float)

/**
 * Les objets du petit studio et les déguisements des voix, sculptés par le calcul comme la mascotte elle-même.
 * Brillance d'une matière : au-delà de 2,6, du métal poli ; négative, une lampe allumée (voir MascotShaders).
 */
internal object ParrotProps {
    const val MIC = "pr_mic"; const val SPEAKER = "pr_speaker"; const val VILLAGE = "pr_village"
    private const val PHONES = "pr_phones"; private const val MOUSE = "pr_mouse"; private const val WHISKERS = "pr_whiskers"
    private const val ROBOT = "pr_robot"; private const val BEAR = "pr_bear"; private const val BALLOONS = "pr_balloons"

    init {
        MascotDraw.learn(PHONES) { Costume.HEADPHONES.cloth() }
        MascotDraw.learn(MIC) { MascotGeo.mesh(Mic, -0.66f, -0.02f, -0.50f, 0.66f, 2.16f, 0.50f, 0.021f) }
        MascotDraw.learn(SPEAKER) { MascotGeo.mesh(Speaker, -0.48f, -0.03f, -0.42f, 0.48f, 1.12f, 0.46f, 0.024f) }
        MascotDraw.learn(VILLAGE) { MascotGeo.mesh(Village, -2.05f, -0.03f, -0.10f, 2.05f, 0.64f, 1.40f, 0.024f) }
        MascotDraw.learn(MOUSE) { MascotGeo.mesh(MouseEars, -1.36f, -0.10f, -0.22f, 1.36f, 1.70f, 1.30f, 0.026f) }
        MascotDraw.learn(WHISKERS) { MascotGeo.mesh(Whiskers, -1.14f, -0.22f, 0.88f, 1.14f, 0.26f, 1.30f, 0.0135f) }
        MascotDraw.learn(ROBOT) { MascotGeo.mesh(RobotBits, -0.62f, 0.50f, -0.40f, 0.62f, 1.62f, 1.12f, 0.022f) }
        MascotDraw.learn(BEAR) { MascotGeo.mesh(BearBits, -1.16f, -0.06f, -0.24f, 1.16f, 1.38f, 1.32f, 0.026f) }
        MascotDraw.learn(BALLOONS) { MascotGeo.mesh(Balloons, -0.98f, 0.86f, -0.52f, 0.98f, 2.12f, 0.46f, 0.024f) }
    }

    /** Tous les maillages, dans l'ordre où l'on en a besoin. */
    val ALL = listOf(PHONES, MIC, MOUSE, WHISKERS, SPEAKER, ROBOT, BEAR, BALLOONS, VILLAGE)

    // ------------------------------------------------------------------ couleurs
    private fun pal(vararg c: Pair<Int, Float>): FloatArray {
        val o = FloatArray(32)
        for ((i, x) in c.withIndex()) { o[i * 4] = (x.first shr 16 and 255) / 255f; o[i * 4 + 1] = (x.first shr 8 and 255) / 255f; o[i * 4 + 2] = (x.first and 255) / 255f; o[i * 4 + 3] = x.second }
        return o
    }
    private fun rgb(c: Int) = floatArrayOf((c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f)

    /** Casque : coques d'acier sombre, coussins noirs, et une pastille qui s'allume avec la voix (matière 2). */
    fun phones() = pal(0x7C7F96 to 3f, 0x26222F to 0.7f, 0x5BE0C0 to 0.8f)
    /** Micro : acier, creux noirs, bague lumineuse (matière 2), socle. */
    fun mic() = pal(0xD9D6E4 to 3f, 0x1B1622 to 0.5f, 0x5BE0C0 to 0.8f, 0x3A3548 to 1.5f)
    val SPEAKER_COLORS = pal(0x5A3F8C to 1.2f, 0x201A2E to 0.8f, 0xB9A6E8 to 1.4f, 0xC9C4DA to 3f)
    val VILLAGE_COLORS = pal(0x57B368 to 0.7f, 0x3F8F55 to 0.7f, 0xFFF1D6 to 0.6f, 0xE8574F to 1.0f, 0x8A5A3A to 0.5f, 0x5FA8E8 to 1.4f)

    // ------------------------------------------------------------------ les déguisements
    /** [phones] : la palette vivante du casque de CETTE mascotte. */
    fun look(v: FunVoice, phones: FloatArray): VoiceLook {
        val p = MascotExtra(PHONES, phones)
        return when (v) {
            FunVoice.MOUSE -> VoiceLook(Disguise(rgb(0xB9B1C9), extras = arrayOf(p, MascotExtra(MOUSE, pal(0xB0A7C2 to 1f, 0xFF9DB8 to 0.8f, 0xFF6F93 to 1.4f)), MascotExtra(WHISKERS, pal(0x4A3E58 to 0.6f)))), 0.80f)
            FunVoice.ROBOT -> VoiceLook(Disguise(rgb(0xA9BFDC), metal = 0.85f, extras = arrayOf(p, MascotExtra(ROBOT, pal(0xD5DCEA to 3f, 0x5B6684 to 3f, 0xFF5A4A to -1f)))), 1f)
            FunVoice.BEAR -> VoiceLook(Disguise(rgb(0xB67B4C), extras = arrayOf(p, MascotExtra(BEAR, pal(0xA86C40 to 0.8f, 0xF0C99A to 0.6f, 0x33201C to 1.7f)))), 1.08f)
            FunVoice.GIANT -> VoiceLook(Disguise(extras = arrayOf(p)), 1.30f)
            FunVoice.HELIUM -> VoiceLook(Disguise(extras = arrayOf(p, MascotExtra(BALLOONS, pal(0xFF4F72 to 1.9f, 0xFFC52E to 1.9f, 0x3FB4F2 to 1.9f, 0xF4ECFA to 0.5f))), hover = 0.24f, puff = 1f), 0.94f)
            FunVoice.ECHO -> VoiceLook(Disguise(extras = arrayOf(p)), 0.94f)
        }
    }

    // ------------------------------------------------------------------ les formes
    private fun box(x: Float, y: Float, z: Float, a: Float, b: Float, c: Float, r: Float): Float {
        val qx = abs(x) - a + r; val qy = abs(y) - b + r; val qz = abs(z) - c + r
        return len(max(qx, 0f), max(qy, 0f), max(qz, 0f)) + min(max(qx, max(qy, qz)), 0f) - r
    }
    /** Cylindre debout aux arêtes rondes. */
    private fun disc(x: Float, y: Float, z: Float, radius: Float, half: Float, r: Float): Float {
        val a = len2(x, z) - radius + r; val b = abs(y) - half + r
        return min(max(a, b), 0f) + len2(max(a, 0f), max(b, 0f)) - r
    }

    /** Le micro des vieux studios : une grosse tête à fentes, un étrier, un pied rond. */
    private object Mic : Solid {
        private const val C = 1.52f                                   // centre de la tête
        private fun head(x: Float, y: Float, z: Float): Float { val v = y - C; val q = max(abs(v) - 0.22f, 0f); return len(x, q, z * 1.10f) - 0.36f }
        /** Fentes couchées, creusées dans la grille ; la bande du milieu reste pleine. */
        private fun slot(x: Float, y: Float, z: Float): Float {
            val v = y - C; val w = ((v / 0.108f + 20.5f) % 1f - 0.5f) * 0.108f
            return max(max(abs(w) - 0.026f, abs(abs(v) - 0.27f) - 0.245f), 0.075f - abs(x))
        }
        private fun grille(x: Float, y: Float, z: Float): Float { val h = head(x, y, z); return smax(h, -max(slot(x, y, z), -(h + 0.055f)), 0.012f) }
        private fun spine(x: Float, y: Float, z: Float) = max(abs(head(x, y, z) - 0.004f) - 0.022f, abs(x) - 0.055f)
        private fun ring(x: Float, y: Float, z: Float): Float { val q = max(abs(y - C) - 0.022f, 0f); return len2(len2(x, z * 1.10f) - 0.365f, q) - 0.036f }
        private fun yoke(x: Float, y: Float, z: Float): Float {
            // un U : deux branches et un arc, puis le mât
            val v = y - C; val a = if (v > 0f) len2(max(abs(abs(x) - 0.49f), 0f), max(v - 0.10f, 0f)) else abs(len2(x, v) - 0.49f)
            val u = len2(a, max(abs(z) - 0.045f, 0f)) - 0.034f
            val pin = capsule(abs(x), v, z, 0.36f, 0.04f, 0f, 0.55f, 0.04f, 0f, 0.055f)
            return min(u, pin)
        }
        private fun stand(x: Float, y: Float, z: Float) = min(capsule(x, y, z, 0f, 0.10f, 0f, 0f, 1.02f, 0f, 0.046f), disc(x, y - 0.62f, z, 0.075f, 0.055f, 0.02f))
        private fun foot(x: Float, y: Float, z: Float) = smin(disc(x, y - 0.055f, z, 0.43f, 0.055f, 0.045f), disc(x, y - 0.13f, z, 0.17f, 0.05f, 0.04f), 0.09f)
        override fun d(x: Float, y: Float, z: Float) = min(min(min(grille(x, y, z), spine(x, y, z)), min(ring(x, y, z), yoke(x, y, z))), min(stand(x, y, z), foot(x, y, z)))
        override fun mat(x: Float, y: Float, z: Float): Int {
            val g = grille(x, y, z); val o = min(min(spine(x, y, z), yoke(x, y, z)), stand(x, y, z)); val r = ring(x, y, z); val f = foot(x, y, z)
            return if (r < min(g, min(o, f))) 2 else if (f < min(g, o)) 3 else if (g < o && head(x, y, z) < -0.022f) 1 else 0
        }
    }

    /** L'enceinte : un caisson rond, deux membranes. */
    private object Speaker : Solid {
        private fun shell(x: Float, y: Float, z: Float): Float {
            val b = box(x, y - 0.54f, z, 0.42f, 0.53f, 0.32f, 0.10f)
            return smax(b, -min(len(x, y - 0.38f, z - 0.42f) - 0.29f, len(x, y - 0.84f, z - 0.38f) - 0.15f), 0.02f)
        }
        private fun rims(x: Float, y: Float, z: Float) = min(len2(len2(x, y - 0.38f) - 0.29f, z - 0.32f) - 0.030f, len2(len2(x, y - 0.84f) - 0.145f, z - 0.32f) - 0.022f)
        private fun domes(x: Float, y: Float, z: Float) = min(ell(x, y - 0.38f, z - 0.17f, 0.12f, 0.12f, 0.09f), ell(x, y - 0.84f, z - 0.25f, 0.06f, 0.06f, 0.05f))
        override fun d(x: Float, y: Float, z: Float) = min(shell(x, y, z), min(rims(x, y, z), domes(x, y, z)))
        override fun mat(x: Float, y: Float, z: Float): Int {
            val s = shell(x, y, z); val r = rims(x, y, z); val o = domes(x, y, z)
            return if (r < min(s, o)) 3 else if (o < s) 2 else if (z < 0.31f && z > 0f && (len2(x, y - 0.38f) < 0.27f || len2(x, y - 0.84f) < 0.13f)) 1 else 0
        }
    }

    /** Le pays minuscule aux pieds du géant : sapins ronds et maisons de poupée. */
    private object Village : Solid {
        private val PINES = arrayOf(floatArrayOf(-1.78f, 0.55f, 1f), floatArrayOf(-1.42f, 1.02f, 0.76f), floatArrayOf(1.30f, 1.08f, 0.80f), floatArrayOf(1.84f, 0.42f, 1.05f), floatArrayOf(-0.95f, 1.24f, 0.62f), floatArrayOf(0.62f, 1.24f, 0.58f))
        private val HOMES = arrayOf(floatArrayOf(-1.86f, 1.06f), floatArrayOf(1.72f, 0.96f), floatArrayOf(0.02f, 1.22f))
        private var kind = 0
        private fun pine(x: Float, y: Float, z: Float, p: FloatArray): Float {
            val k = p[2]; val a = (x - p[0]) / k; val b = y / k; val c = (z - p[1]) / k; val r = len2(a, c)
            var d = 9f
            for (i in 0..2) { val y0 = 0.10f + 0.135f * i; val h = 0.20f; val w = 0.165f - 0.036f * i; val t = ((b - y0) / h).coerceIn(0f, 1f); d = smin(d, max(len2(max(r - w * (1f - t), 0f), b - y0 - h * t), 0f) - 0.030f, 0.012f) }
            val trunk = capsule(a, b, c, 0f, 0f, 0f, 0f, 0.10f, 0f, 0.042f)
            kind = if (trunk < d) 4 else if (b > 0.30f) 0 else 1
            return min(d, trunk) * k
        }
        private fun home(x: Float, y: Float, z: Float, p: FloatArray): Float {
            val a = x - p[0]; val c = z - p[1]
            val wall = box(a, y - 0.11f, c, 0.125f, 0.12f, 0.10f, 0.02f)
            val roof = smax(max(abs(a) * 0.72f + (y - 0.36f) * 0.69f, 0.20f - y), abs(c) - 0.135f, 0.02f) - 0.015f
            val door = box(a, y - 0.065f, c - 0.10f, 0.036f, 0.06f, 0.018f, 0.012f); val pane = box(abs(a) - 0.080f, y - 0.135f, c - 0.10f, 0.022f, 0.024f, 0.014f, 0.006f)
            val d = min(min(wall, roof), min(door, pane))
            kind = if (d == roof) 3 else if (d == door) 4 else if (d == pane) 5 else 2
            return d
        }
        private fun all(x: Float, y: Float, z: Float): Float {
            var best = 9f; var k = 0
            for (p in PINES) { val d = pine(x, y, z, p); if (d < best) { best = d; k = kind } }
            for (p in HOMES) { val d = home(x, y, z, p); if (d < best) { best = d; k = kind } }
            kind = k; return best
        }
        override fun d(x: Float, y: Float, z: Float) = all(x, y, z)
        override fun mat(x: Float, y: Float, z: Float): Int { all(x, y, z); return kind }
    }

    /** Deux grandes oreilles rondes et un petit nez. */
    private object MouseEars : Solid {
        private fun ear(x: Float, y: Float, z: Float): Float {
            val a = abs(x) - 0.86f; val b = y - 1.17f; val c = z - 0.02f + 0.10f * a
            val hollow = ell(a, b, c - 0.17f, 0.34f, 0.35f, 0.16f)
            return smin(smax(ell(a, b, c, 0.43f, 0.45f, 0.13f), -hollow, 0.03f), capsule(abs(x), y, z, 0.66f, 0.74f, 0f, 0.76f, 0.94f, 0f, 0.13f), 0.10f)
        }
        private fun nose(x: Float, y: Float, z: Float) = ell(x, y - 0.055f, z - 1.135f, 0.082f, 0.064f, 0.075f)
        override fun d(x: Float, y: Float, z: Float) = min(ear(x, y, z), nose(x, y, z))
        override fun mat(x: Float, y: Float, z: Float): Int {
            if (nose(x, y, z) < ear(x, y, z)) return 2
            val a = abs(x) - 0.86f; val b = y - 1.17f; val c = z - 0.02f + 0.10f * a
            return if (c > 0f && len2(a / 0.31f, b / 0.32f) < 1f) 1 else 0
        }
    }
    private object Whiskers : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val a = abs(x); var d = 9f
            for (k in -1..1) d = min(d, min(capsule(a, y, z, 0.36f, 0.025f + 0.030f * k, 1.105f, 0.72f, 0.030f + 0.070f * k, 1.13f, 0.0155f), capsule(a, y, z, 0.72f, 0.030f + 0.070f * k, 1.13f, 1.04f, 0.005f + 0.115f * k, 1.08f, 0.0135f)))
            return d
        }
    }

    /** L'antenne à lampe rouge et une plaque rivée sur le front. */
    private object RobotBits : Solid {
        private fun rod(x: Float, y: Float, z: Float): Float {
            var d = smin(disc(x, y - 0.955f, z, 0.17f, 0.055f, 0.03f), capsule(x, y, z, 0f, 0.98f, 0f, 0f, 1.40f, 0f, 0.030f), 0.04f)
            for (k in 0..2) d = smin(d, len2(len2(x, z) - 0.045f, y - 1.10f - 0.075f * k) - 0.026f, 0.012f)
            return d
        }
        private fun lamp(x: Float, y: Float, z: Float) = len(x, y - 1.47f, z) - 0.095f
        /** Les rivets suivent l'arrondi du front. */
        private fun rivets(x: Float, y: Float, z: Float) = min(len(abs(x) - 0.30f, y - 0.735f, z - 0.780f) - 0.052f, len(abs(x) - 0.105f, y - 0.790f, z - 0.735f) - 0.052f)
        override fun d(x: Float, y: Float, z: Float) = min(rod(x, y, z), min(lamp(x, y, z), rivets(x, y, z)))
        override fun mat(x: Float, y: Float, z: Float): Int { val r = rod(x, y, z); val l = lamp(x, y, z); val v = rivets(x, y, z); return if (l < min(r, v)) 2 else if (v < r) 1 else 0 }
    }

    private object BearBits : Solid {
        private fun ear(x: Float, y: Float, z: Float): Float {
            val a = abs(x) - 0.76f; val b = y - 1.02f; val c = z - 0.03f
            return smax(ell(a, b, c, 0.30f, 0.29f, 0.17f), -ell(a, b - 0.01f, c - 0.19f, 0.20f, 0.19f, 0.13f), 0.04f)
        }
        private fun nose(x: Float, y: Float, z: Float) = smin(ell(x, y - 0.075f, z - 1.125f, 0.125f, 0.075f, 0.085f), ell(x, y - 0.045f, z - 1.125f, 0.07f, 0.07f, 0.075f), 0.04f)
        override fun d(x: Float, y: Float, z: Float) = min(ear(x, y, z), nose(x, y, z))
        override fun mat(x: Float, y: Float, z: Float): Int {
            if (nose(x, y, z) < ear(x, y, z)) return 2
            val a = abs(x) - 0.76f; val b = y - 1.02f
            return if (z > 0.06f && len2(a / 0.19f, (b - 0.01f) / 0.18f) < 1f) 1 else 0
        }
    }

    /** Trois ballons gonflés à l'hélium, noués au sommet du crâne. */
    private object Balloons : Solid {
        private val B = arrayOf(floatArrayOf(-0.58f, 1.58f, 0f), floatArrayOf(0.03f, 1.76f, -0.14f), floatArrayOf(0.60f, 1.56f, 0.04f))
        private fun ball(x: Float, y: Float, z: Float, b: FloatArray): Float {
            val a = x - b[0]; val v = y - b[1]; val c = z - b[2]; val k = if (v < 0f) 1f + v * 0.32f else 1f
            return smin(ell(a / k, v, c / k, 0.290f, 0.335f, 0.290f) * 0.9f, len(a, v + 0.355f, c) - 0.032f, 0.03f)
        }
        private fun strings(x: Float, y: Float, z: Float): Float { var d = 9f; for (b in B) d = min(d, capsule(x, y, z, 0f, 0.93f, 0f, b[0], b[1] - 0.36f, b[2], 0.0165f)); return min(d, len(x, y - 0.95f, z) - 0.06f) }
        override fun d(x: Float, y: Float, z: Float) = min(min(ball(x, y, z, B[0]), ball(x, y, z, B[1])), min(ball(x, y, z, B[2]), strings(x, y, z)))
        override fun mat(x: Float, y: Float, z: Float): Int { var m = 3; var d = strings(x, y, z); for (i in 0..2) { val q = ball(x, y, z, B[i]); if (q < d) { d = q; m = i } }; return m }
    }
}
