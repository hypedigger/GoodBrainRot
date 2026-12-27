package com.goodbrainrot.app.ui.mascot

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
import kotlin.math.sqrt

/**
 * Ce que porte la mascotte. [name] est enregistré chez l'enfant : ne jamais le changer.
 *
 * Chaque costume est un volume sculpté autour du corps au repos ; il se déforme ensuite avec lui (écrasement, rire, danse).
 */
enum class Costume {
    NONE, SUNGLASSES, NIGHTCAP, COOK, RAIN, HEADPHONES, EXPLORER, GRADUATE, DINO, ASTRONAUT, CROWN,
    /** Chapeau d'anniversaire : jamais dans la garde-robe, seulement le jour de la fête. */
    PARTY;

    internal val solid: Boolean get() = this != NONE
    internal val glass: Boolean get() = this == ASTRONAUT
    internal val look: Look by lazy { lookOf(this) }

    internal fun cloth(): MascotMesh = when (this) {
        NONE -> error("no cloth")
        SUNGLASSES -> MascotGeo.mesh(Glasses, -1.36f, -0.12f, -0.05f, 1.36f, 0.56f, 1.32f, 0.026f)
        NIGHTCAP -> MascotGeo.mesh(NightCap, -0.95f, 0.42f, -0.95f, 1.32f, 1.66f, 0.95f, 0.028f)
        COOK -> MascotGeo.mesh(CookHat, -1.00f, 0.60f, -0.90f, 1.00f, 1.76f, 0.90f, 0.030f)
        RAIN -> MascotGeo.mesh(Hood(false), -1.48f, -1.14f, -1.34f, 1.48f, 1.52f, 1.34f, 0.036f)
        HEADPHONES -> MascotGeo.mesh(Phones, -1.62f, -0.36f, -0.42f, 1.62f, 1.28f, 0.52f, 0.028f)
        EXPLORER -> MascotGeo.mesh(Safari, -1.52f, 0.40f, -1.52f, 1.52f, 1.72f, 1.52f, 0.031f)
        GRADUATE -> MascotGeo.mesh(Mortar, -1.10f, 0.44f, -1.10f, 1.18f, 1.40f, 1.10f, 0.028f)
        DINO -> MascotGeo.mesh(Hood(true), -1.48f, -1.14f, -1.52f, 1.48f, 1.60f, 1.34f, 0.036f)
        ASTRONAUT -> MascotGeo.mesh(Suit, -1.66f, -1.14f, -1.46f, 1.66f, 1.62f, 1.44f, 0.037f)
        CROWN -> MascotGeo.mesh(Crown, -0.76f, 0.56f, -0.76f, 0.76f, 1.52f, 0.76f, 0.024f)
        PARTY -> MascotGeo.mesh(PartyHat, -0.80f, 0.60f, -0.70f, 0.70f, 1.98f, 0.70f, 0.026f)
    }
    internal fun glassMesh(): MascotMesh = MascotGeo.mesh(Visor, -1.05f, -0.80f, 0.30f, 1.05f, 0.92f, 1.52f, 0.040f)

    /** Couleurs : quatre nombres par matière (rouge, vert, bleu, brillance), huit matières au plus. */
    internal class Look(
        val limbs: FloatArray, val shoes: FloatArray, val cloth: FloatArray, val glass: FloatArray,
        val sleeve: FloatArray?, val gloves: Boolean, val trousers: Boolean
    )

    private companion object {
        private fun rgb(c: Int) = floatArrayOf((c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f)
        private fun pal(vararg c: Pair<Int, Float>): FloatArray {
            val o = FloatArray(32)
            for ((i, x) in c.withIndex()) { rgb(x.first).copyInto(o, i * 4); o[i * 4 + 3] = x.second }
            return o
        }
        private val SKIN = pal(0xFFB0C6 to 1f)
        private val RED_SHOES = pal(0 to 0f, 0xD81E5B to 1.15f, 0x8E1240 to 0.8f)
        private fun shoes(top: Int, sole: Int) = pal(0 to 0f, top to 1.1f, sole to 0.6f)

        fun lookOf(c: Costume): Look = when (c) {
            NONE -> Look(SKIN, RED_SHOES, pal(), pal(), null, false, false)
            SUNGLASSES -> Look(SKIN, RED_SHOES, pal(0x17151F to 1.7f, 0x1E1838 to 2.4f, 0xF4C542 to 1.4f), pal(), null, false, false)
            NIGHTCAP -> Look(SKIN, shoes(0x5B78D8, 0xF1ECFF), pal(0x5F7FE0 to 0.45f, 0xE9EEFF to 0.45f, 0xFFFFFF to 0.25f), pal(), null, false, false)
            COOK -> Look(SKIN, shoes(0x3A3344, 0x1D1826), pal(0xFFFFFF to 0.55f, 0xF1EDF4 to 0.5f, 0xE23B4E to 0.9f), pal(), null, false, false)
            RAIN -> Look(SKIN, shoes(0x2D7FD6, 0x1B4F94), pal(0xFFC21C to 1.35f, 0xF39A08 to 1.2f, 0x2D7FD6 to 1.4f), pal(), rgb(0xFFC21C), false, false)
            HEADPHONES -> Look(SKIN, shoes(0x18A79C, 0xF4F4F4), pal(0x18A79C to 1.3f, 0x2B2838 to 0.8f, 0xFF9A3D to 1.2f), pal(), null, false, false)
            EXPLORER -> Look(SKIN, shoes(0x8A5A32, 0x523219), pal(0xDDBF87 to 0.35f, 0x7A4A28 to 0.8f, 0xC9A468 to 0.35f), pal(), null, false, false)
            GRADUATE -> Look(SKIN, shoes(0x2E2A57, 0x17142E), pal(0x322D63 to 0.7f, 0x453F85 to 0.7f, 0xFFCB3D to 1.1f), pal(), null, false, false)
            DINO -> Look(SKIN, shoes(0x3FA554, 0x24713A), pal(0x5CC46B to 0.75f, 0xF2E9B8 to 0.6f, 0xFF9A3D to 1.0f), pal(), rgb(0x5CC46B), false, false)
            ASTRONAUT -> Look(
                pal(0xE9EBF2 to 0.9f), shoes(0xE9EBF2, 0x8A90A6), pal(0xF3F5FA to 1.15f, 0x9AA1B8 to 1.3f, 0xF05A38 to 1.2f, 0x2B3354 to 1.2f, 0x47D7E8 to 1.6f),
                pal(0xBFD8FF to 0.35f), rgb(0xF3F5FA), true, true
            )
            PARTY -> Look(SKIN, shoes(0x4FA8F5, 0xFFF3D6), pal(0x5AB0FF to 0.7f, 0xFFD94D to 0.9f, 0xFFFFFF to 0.3f), pal(), null, false, false)
            CROWN -> Look(SKIN, RED_SHOES, pal(0xFFC830 to 1.9f, 0xE0264F to 2.0f, 0x2FA5E8 to 2.0f), pal(), null, false, false)
        }

        // --------------------------------------------------------------- outils
        /** Distance à la peau la plus haute (le sommet des plis). */
        private fun skin(x: Float, y: Float, z: Float) = ell(x, y, z, 1.265f, 1.008f, 1.095f)
        private fun box(x: Float, y: Float, z: Float, a: Float, b: Float, c: Float, r: Float): Float {
            val qx = abs(x) - a + r; val qy = abs(y) - b + r; val qz = abs(z) - c + r
            return len(max(qx, 0f), max(qy, 0f), max(qz, 0f)) + min(max(qx, max(qy, qz)), 0f) - r
        }
        /** Cylindre debout, arêtes rondes. */
        private fun disc(x: Float, y: Float, z: Float, radius: Float, half: Float, r: Float): Float {
            val a = len2(x, z) - radius + r; val b = abs(y) - half + r
            return min(max(a, b), 0f) + len2(max(a, 0f), max(b, 0f)) - r
        }
        /** Anneau couché. */
        private fun ring(x: Float, y: Float, z: Float, radius: Float, r: Float) = len2(len2(x, z) - radius, y) - r

        // --------------------------------------------------------------- lunettes de soleil
        private object Glasses : Solid {
            /** Verre arrondi, un peu tombant, tourné comme le visage ; [grow] l'agrandit. */
            private fun lens(x: Float, y: Float, z: Float, grow: Float = 0f): Float {
                val a = abs(x) - 0.425f; val b = z - 1.125f; val c = cos(0.36f); val s = sin(0.36f)
                val u = abs(c * a - s * b) - 0.150f - grow; val v = abs(y - 0.20f + 0.10f * a) - 0.085f - grow
                val flat = len2(max(u, 0f), max(v, 0f)) + min(max(u, v), 0f) - 0.185f
                return smax(flat, abs(s * a + c * b + 0.75f * (a * a + (y - 0.20f) * (y - 0.20f)) - 0.04f) - 0.045f, 0.035f)      // (verre bombé)
            }
            private fun frame(x: Float, y: Float, z: Float): Float {
                val ax = abs(x)
                var d = smin(lens(x, y, z), capsule(ax, y, z, 0f, 0.265f, 1.20f, 0.16f, 0.25f, 1.20f, 0.045f), 0.03f)
                d = smin(d, capsule(ax, y, z, 0.74f, 0.29f, 1.00f, 1.13f, 0.27f, 0.62f, 0.040f), 0.03f)
                return smin(d, capsule(ax, y, z, 1.13f, 0.27f, 0.62f, 1.285f, 0.24f, 0.10f, 0.038f), 0.03f)
            }
            override fun d(x: Float, y: Float, z: Float) = frame(x, y, z)
            override fun mat(x: Float, y: Float, z: Float): Int {
                val a = abs(x) - 0.425f; val b = z - 1.125f; val c = cos(0.36f); val s = sin(0.36f)
                return if (s * a + c * b + 0.75f * (a * a + (y - 0.20f) * (y - 0.20f)) > 0.055f && lens(x, y, z, -0.055f) < 0.02f) 1 else 0
            }
        }

        // --------------------------------------------------------------- bonnet de nuit
        private object NightCap : Solid {
            // la pointe retombe sur le côté : (x, y, z, rayon)
            private val P = arrayOf(floatArrayOf(-0.02f, 0.62f, -0.02f, 0.70f), floatArrayOf(0.04f, 0.92f, -0.02f, 0.53f), floatArrayOf(0.24f, 1.14f, 0f, 0.36f), floatArrayOf(0.54f, 1.22f, 0.05f, 0.235f), floatArrayOf(0.84f, 1.10f, 0.12f, 0.15f), floatArrayOf(1.03f, 0.86f, 0.20f, 0.085f))
            private var at = 0f
            private fun cone(x: Float, y: Float, z: Float): Float {
                var best = 9f
                for (i in 0 until P.size - 1) {
                    val a = P[i]; val b = P[i + 1]
                    val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
                    val t = (((x - a[0]) * ux + (y - a[1]) * uy + (z - a[2]) * uz) / (ux * ux + uy * uy + uz * uz)).coerceIn(0f, 1f)
                    val d = len(x - a[0] - ux * t, y - a[1] - uy * t, z - a[2] - uz * t) - (a[3] + (b[3] - a[3]) * t)
                    if (d < best) at = i + t
                    best = if (best > 8f) d else smin(best, d, 0.06f)
                }
                return max(best, 0.66f - y)
            }
            private fun fluff(x: Float, y: Float, z: Float): Float {
                val a = atan2(z, x)
                return ring(x + 0.02f, y - 0.72f, z + 0.02f, 0.735f, 0.125f + 0.016f * sin(a * 13f))
            }
            private fun pom(x: Float, y: Float, z: Float) = len(x - 1.06f, y - 0.74f, z - 0.22f) - 0.165f
            override fun d(x: Float, y: Float, z: Float) = min(min(cone(x, y, z), fluff(x, y, z)), pom(x, y, z))
            override fun mat(x: Float, y: Float, z: Float): Int {
                if (min(fluff(x, y, z), pom(x, y, z)) < 0.012f) return 2
                cone(x, y, z); return if ((at * 3.4f + 0.2f).toInt() % 2 == 0) 0 else 1
            }
        }

        // --------------------------------------------------------------- toque de chef
        private object CookHat : Solid {
            private fun hat(x0: Float, y0: Float, z0: Float): Float {
                // posée un peu de travers
                val c = cos(0.10f); val s = sin(0.10f); val x = c * x0 + s * y0; val y = c * y0 - s * x0; val z = z0
                var d = disc(x, y - 0.96f, z, 0.585f, 0.22f, 0.05f)
                d = smin(d, ell(x, y - 1.30f, z, 0.64f, 0.32f, 0.62f), 0.05f)
                for (k in 0 until 7) { val a = k * 2f * PI.toFloat() / 7f + 0.3f; d = smin(d, len(x - 0.48f * cos(a), y - 1.26f, z - 0.48f * sin(a)) - 0.285f, 0.025f) }
                return d
            }
            private fun fold(x: Float, y: Float, z: Float) = ring(x, y - 0.86f - 0.10f * x, z, 0.60f, 0.075f)
            override fun d(x: Float, y: Float, z: Float) = min(hat(x, y, z), fold(x, y, z))
            override fun mat(x: Float, y: Float, z: Float) = if (y - 0.10f * x < 1.10f) 1 else 0
        }

        // --------------------------------------------------------------- capuches : ciré jaune, dinosaure
        private class Hood(val dino: Boolean) : Solid {
            /** < 0 dans l'ouverture du visage. */
            private fun hole(x: Float, y: Float, z: Float): Float {
                if (z < 0f) return 0.5f
                val b = (y + 0.02f) / 0.70f; val a = x / (0.82f - 0.06f * b); val k = sqrt(a * a + b * b)
                return (k - 1f) * 0.70f
            }
            private fun shell(x: Float, y: Float, z: Float): Float {
                val flare = if (y < -0.45f) (-0.45f - y) * 0.16f else 0f
                var s = skin(x, y, z) - 0.055f - flare
                // la pointe de la capuche
                if (!dino) s = smin(s, capsule(x, y, z, 0f, 0.80f, -0.20f, 0f, 1.13f, -0.55f, 0.21f), 0.42f)
                var d = smax(s, -(s + 0.115f), 0.02f)
                d = smax(d, -hole(x, y, z), 0.03f)
                return smax(d, -(y + 0.93f), 0.03f)
            }
            private fun rim(x: Float, y: Float, z: Float): Float = if (z < 0f) 1f else len2(skin(x, y, z) - 0.045f, hole(x, y, z)) - 0.082f
            private fun hem(x: Float, y: Float, z: Float): Float = len2(skin(x, y, z) - 0.075f, y + 0.91f) - 0.055f
            private fun extra(x: Float, y: Float, z: Float): Float {
                if (!dino) return min(len(x, y + 0.80f, (z - 1.02f) * 1.2f) - 0.072f, 1f)
                // une crête de cônes dodus, du front jusqu'au dos
                var d = 9f
                for (k in 0 until 6) {
                    val a = 0.62f - k * 0.50f; val h = if (k == 0) 0.17f else if (k < 4) 0.25f else 0.19f
                    val uy = cos(a); val uz = sin(a)
                    val by = uy * 1.03f; val bz = uz * 1.11f
                    val t = (((y - by) * uy + (z - bz) * uz) / h).coerceIn(0f, 1f)
                    d = min(d, len(x, y - by - uy * h * t, z - bz - uz * h * t) - (0.18f * (1f - t) + 0.055f * t))
                }
                return d
            }
            override fun d(x: Float, y: Float, z: Float) = min(smin(smin(shell(x, y, z), rim(x, y, z), 0.02f), hem(x, y, z), 0.02f), extra(x, y, z))
            override fun mat(x: Float, y: Float, z: Float): Int {
                val s = shell(x, y, z); val r = min(rim(x, y, z), hem(x, y, z))
                return if (extra(x, y, z) < min(s, r)) 2 else if (r < s) 1 else 0
            }
        }

        // --------------------------------------------------------------- casque audio
        private object Phones : Solid {
            private fun band(x: Float, y: Float, z: Float): Float {
                val r = len2(x / 1.38f, (y - 0.05f) / 1.05f); val g = (r - 1f) * 1.22f
                return smax(len2(max(abs(z - 0.02f) - 0.055f, 0f), g) - 0.050f, -(y - 0.05f), 0.02f)
            }
            private fun cup(x: Float, y: Float, z: Float, r: Float, half: Float, off: Float): Float {
                val a = len2((y - 0.06f) / 1.12f, z - 0.02f) - r + 0.06f; val b = abs(abs(x) - 1.29f - off) - half + 0.06f
                return min(max(a, b), 0f) + len2(max(a, 0f), max(b, 0f)) - 0.06f
            }
            private fun pads(x: Float, y: Float, z: Float) = cup(x, y, z, 0.31f, 0.085f, -0.03f)
            private fun caps(x: Float, y: Float, z: Float) = cup(x, y, z, 0.275f, 0.10f, 0.10f)
            private fun dot(x: Float, y: Float, z: Float) = cup(x, y, z, 0.14f, 0.075f, 0.165f)
            override fun d(x: Float, y: Float, z: Float) = min(min(band(x, y, z), pads(x, y, z)), min(caps(x, y, z), dot(x, y, z)))
            override fun mat(x: Float, y: Float, z: Float): Int {
                val p = pads(x, y, z); val c = caps(x, y, z); val b = band(x, y, z); val o = dot(x, y, z)
                return if (o < min(p, min(c, b))) 2 else if (p < min(c, b)) 1 else 0
            }
        }

        // --------------------------------------------------------------- chapeau d'explorateur
        private object Safari : Solid {
            private inline fun tilt(y: Float, z: Float, f: (Float, Float) -> Float): Float { val c = cos(0.09f); val s = sin(0.09f); return f(c * y - s * z, s * y + c * z) }
            private fun brim(x: Float, y: Float, z: Float): Float { val r = len2(x * 1.12f, z * 0.96f); return len2(max(r - 1.08f, 0f), y - 0.90f + 0.13f * r * r) - 0.045f }
            private fun crown(x: Float, y: Float, z: Float): Float {
                var d = ell(x, y - 0.80f, z, 0.76f, 0.72f, 0.75f)
                // le creux du dessus, d'avant en arrière, puis les deux pincements de devant
                d = smax(d, -capsule(x, y, z, 0f, 1.62f, 0.62f, 0f, 1.62f, -0.40f, 0.20f), 0.16f)
                d = smax(d, -ell(abs(x) - 0.52f, y - 1.36f, z - 0.62f, 0.20f, 0.22f, 0.26f), 0.14f)
                return smax(d, 0.72f - y, 0.02f)
            }
            private fun band(x: Float, y: Float, z: Float) = len2(ell(x, y - 0.80f, z, 0.77f, 0.73f, 0.76f), max(abs(y - 0.965f) - 0.055f, 0f)) - 0.028f
            override fun d(x: Float, y: Float, z: Float) = tilt(y, z) { v, w -> min(smin(brim(x, v, w), crown(x, v, w), 0.03f), band(x, v, w)) }
            override fun mat(x: Float, y: Float, z: Float): Int { var m = 0; tilt(y, z) { v, w -> val b = brim(x, v, w); val c = crown(x, v, w); m = if (band(x, v, w) < min(b, c)) 1 else if (b < c) 2 else 0; 0f }; return m }
        }

        // --------------------------------------------------------------- chapeau de diplômé
        private object Mortar : Solid {
            private fun cap(x: Float, y: Float, z: Float) = smax(ell(x, y - 0.60f, z, 0.76f, 0.56f, 0.74f), 0.66f - y, 0.02f)
            private fun board(x: Float, y: Float, z: Float): Float { val c = 0.7071f; return box(c * (x + z), y - 1.12f + 0.03f * x, c * (z - x), 0.66f, 0.045f, 0.66f, 0.035f) }
            private fun tassel(x: Float, y: Float, z: Float): Float {
                var d = ell(x, y - 1.18f, z, 0.075f, 0.05f, 0.075f)
                d = min(d, capsule(x, y, z, 0f, 1.185f, 0f, 0.66f, 1.165f, 0.30f, 0.024f))
                d = min(d, capsule(x, y, z, 0.66f, 1.165f, 0.30f, 0.72f, 0.86f, 0.36f, 0.024f))
                d = smin(d, len(x - 0.72f, y - 0.84f, z - 0.36f) - 0.058f, 0.02f)
                val t = ((0.82f - y) / 0.24f).coerceIn(0f, 1f)
                return smin(d, max(len2(x - 0.72f, z - 0.36f) - 0.045f - 0.045f * t, abs(y - 0.70f) - 0.13f), 0.02f)
            }
            override fun d(x: Float, y: Float, z: Float) = min(min(cap(x, y, z), board(x, y, z)), tassel(x, y, z))
            override fun mat(x: Float, y: Float, z: Float): Int { val c = cap(x, y, z); val b = board(x, y, z); return if (tassel(x, y, z) < min(b, c)) 2 else if (b < c) 1 else 0 }
        }

        // --------------------------------------------------------------- scaphandre
        private object Suit : Solid {
            private fun hole(x: Float, y: Float, z: Float): Float { if (z < 0f) return 0.5f; val a = x / 0.88f; val b = (y - 0.06f) / 0.70f; return (sqrt(sqrt(a * a * a * a + b * b * b * b)) - 1f) * 0.74f }
            private fun shell(x: Float, y: Float, z: Float): Float {
                val s = skin(x, y, z) - 0.115f
                return smax(smax(smax(s, -(s + 0.16f), 0.02f), -hole(x, y, z), 0.03f), -(y + 0.97f), 0.03f)
            }
            private fun rim(x: Float, y: Float, z: Float) = if (z < 0f) 1f else len2(skin(x, y, z) - 0.115f, hole(x, y, z)) - 0.085f
            private fun ears(x: Float, y: Float, z: Float): Float {
                val a = len2(y - 0.10f, z) - 0.25f + 0.07f; val b = abs(abs(x) - 1.38f) - 0.13f + 0.07f
                return min(max(a, b), 0f) + len2(max(a, 0f), max(b, 0f)) - 0.07f
            }
            private fun aerial(x: Float, y: Float, z: Float) = min(capsule(x, y, z, 1.40f, 0.30f, 0f, 1.45f, 0.86f, -0.05f, 0.030f), len(x - 1.45f, y - 0.90f, z + 0.05f) - 0.075f)
            private fun panel(x: Float, y: Float, z: Float) = box(x, (y + 0.80f) * 0.98f + (z - 1f) * 0.45f, (z - 0.93f) - (y + 0.80f) * 0.45f, 0.30f, 0.125f, 0.10f, 0.045f)
            private fun knobs(x: Float, y: Float, z: Float): Float { var d = 9f; for (k in -1..1) d = min(d, len(x - k * 0.165f, y + 0.765f, z - 1.045f) - 0.048f); return d }
            private fun pack(x: Float, y: Float, z: Float) = box(x, y + 0.12f, z + 1.22f, 0.56f, 0.52f, 0.20f, 0.12f)
            override fun d(x: Float, y: Float, z: Float): Float = min(min(min(shell(x, y, z), rim(x, y, z)), min(ears(x, y, z), aerial(x, y, z))), min(min(panel(x, y, z), knobs(x, y, z)), pack(x, y, z)))
            override fun mat(x: Float, y: Float, z: Float): Int {
                val a = floatArrayOf(shell(x, y, z), rim(x, y, z), min(ears(x, y, z), aerial(x, y, z)), panel(x, y, z), knobs(x, y, z), pack(x, y, z))
                var m = 0; for (i in a.indices) if (a[i] < a[m]) m = i
                return when (m) { 5 -> 1; 3 -> 3; 4 -> if (x > 0.08f) 2 else 4; else -> m }
            }
        }
        /** La visière bombée du casque. */
        private object Visor : Solid {
            override fun d(x: Float, y: Float, z: Float): Float {
                val a = x / 0.90f; val b = (y - 0.06f) / 0.72f; val e = (sqrt(sqrt(a * a * a * a + b * b * b * b)) - 1f) * 0.74f
                val s = ell(x, y - 0.03f, z, 1.38f, 1.16f, 1.33f)
                return smax(smax(s, -(s + 0.085f), 0.01f), max(e, 0.2f - z), 0.03f)
            }
        }

        // --------------------------------------------------------------- chapeau de fête
        private object PartyHat : Solid {
            // un cône un peu penché, à rayures en spirale, un pompon au bout et de la fourrure au bord
            private inline fun tilt(x: Float, y: Float, f: (Float, Float) -> Float): Float { val c = cos(0.14f); val s = sin(0.14f); return f(c * x + s * y, c * y - s * x) }
            private fun cone(x: Float, y: Float, z: Float): Float { val t = ((y - 0.78f) / 0.98f).coerceIn(0f, 1f); return smax((len2(x, z) - (0.500f - 0.455f * t)) * 0.90f, max(y - 1.76f, 0.74f - y), 0.02f) }
            private fun fluff(x: Float, y: Float, z: Float): Float { val a = atan2(z, x); return ring(x, y - 0.82f - 0.008f * sin(a * 9f), z, 0.505f, 0.074f + 0.012f * sin(a * 14f)) }
            private fun pom(x: Float, y: Float, z: Float): Float { val a = atan2(z, x); return len(x, y - 1.80f, z) - 0.150f - 0.012f * sin(a * 8f) * sin(y * 40f) }
            override fun d(x: Float, y: Float, z: Float) = tilt(x, y) { u, v -> min(cone(u, v, z), min(fluff(u, v, z), pom(u, v, z))) }
            override fun mat(x: Float, y: Float, z: Float): Int { var m = 0; tilt(x, y) { u, v -> m = if (min(fluff(u, v, z), pom(u, v, z)) < cone(u, v, z)) 2 else if (sin(v * 15f + atan2(z, u) * 2f) > 0.15f) 1 else 0; 0f }; return m }
        }

        // --------------------------------------------------------------- couronne
        private object Crown : Solid {
            private fun gold(x: Float, y0: Float, z: Float): Float {
                val y = y0 - 0.05f * x
                val a = atan2(z, x); val r = len2(x, z)
                val k = 6f; val w = abs(((a / (2f * PI.toFloat()) * k + 60.25f) % 1f) - 0.5f) * 2f     // 0 au creux, 1 à la pointe
                val top = 1.02f + 0.27f * w * w
                val lean = 0.52f + 0.13f * (y - 0.8f)
                var d = smax(abs(r - lean) - 0.040f, max(y - top, 0.74f - y), 0.03f)
                d = smin(d, len2(r - lean, y - 0.78f) - 0.062f, 0.02f)
                for (i in 0 until 6) { val b = (i - 0.25f) / 6f * 2f * PI.toFloat(); d = smin(d, len(x - 0.60f * cos(b), y - 1.33f, z - 0.60f * sin(b)) - 0.072f, 0.02f) }
                return d
            }
            private var red = true
            private fun gems(x: Float, y0: Float, z: Float): Float {
                val y = y0 - 0.05f * x; var d = 9f
                for (i in 0 until 12) { val b = i / 12f * 2f * PI.toFloat() + 0.262f; val q = len((x - 0.575f * cos(b)), (y - 0.90f) * 0.85f, z - 0.575f * sin(b)) - 0.058f; if (q < d) { d = q; red = i % 2 == 0 } }
                return d
            }
            override fun d(x: Float, y: Float, z: Float) = min(gold(x, y, z), gems(x, y, z))
            override fun mat(x: Float, y: Float, z: Float) = if (gems(x, y, z) < gold(x, y, z)) (if (red) 1 else 2) else 0
        }
    }
}
