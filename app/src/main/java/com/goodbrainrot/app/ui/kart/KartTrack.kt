package com.goodbrainrot.app.ui.kart

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Vroum 3D — LE TRACÉ : un vrai ruban dans l'espace (aucune dépendance Android, testé sur JVM : KartTrackTest).
//
// Le circuit est une courbe fermée : des points de passage, et des LOOPINGS posés entre deux points. On la lisse, on la
// découpe tous les mètres, et chaque mètre porte son repère : T (devant), R (à droite), U (le dessus de la route).
// Les virages se relèvent tout seuls (dévers selon la courbure) ; dans un looping, U regarde le centre du cercle.
// Unités : mètres. Repère du monde : x à droite, y en haut, -z devant au départ.
// ===========================================================================

/** Point de passage. [loop] > 0 : un looping de ce rayon commence ici, qui se décale de [side] m sur sa droite. */
internal class KNode(val x: Float, val y: Float, val z: Float, val loop: Float = 0f, val side: Float = 0f)

/**
 * Un circuit. [feats] : ce qui est posé dessus, « lettre + mètre » : `?` rangée de boîtes, `T` accélérateur, `R` tremplin.
 * [sky] : de tel mètre à tel mètre, la route est un ruban arc-en-ciel suspendu ; ailleurs, de l'asphalte.
 */
internal class KLayout(val key: String, val laps: Int, val nodes: List<KNode>, val feats: String, val sky: List<IntRange>)

/** Point et repère de la route à un endroit donné (objet réutilisé : aucune allocation par image). */
internal class KFrame {
    var x = 0f; var y = 0f; var z = 0f
    var tx = 0f; var ty = 0f; var tz = -1f
    var ux = 0f; var uy = 1f; var uz = 0f
    var rx = 1f; var ry = 0f; var rz = 0f
    /** courbure latérale (1/m, positive = virage à droite) et part de ruban arc-en-ciel (0..1) */
    var curv = 0f; var sky = 0f
    /** se décale de [lat] m à droite et de [h] m au-dessus de la route */
    fun px(lat: Float, h: Float) = x + rx * lat + ux * h
    fun py(lat: Float, h: Float) = y + ry * lat + uy * h
    fun pz(lat: Float, h: Float) = z + rz * lat + uz * h
}

internal class KartTrack(val layout: KLayout) {
    companion object {
        const val HALF = 5.4f                // demi-largeur roulante
        const val LANE = 3.1f                // écart entre deux voies
        const val LANES = 3
        const val EDGE = 4.35f               // là où un kart touche la bordure
        const val MAX_BANK = 0.52f           // dévers maximal (30°)
        private const val STEP = 0.5f

        private fun cr(a: Float, b: Float, c: Float, d: Float, t: Float): Float =      // Catmull-Rom uniforme (les points sont lissés ensuite)
            0.5f * (2f * b + (c - a) * t + (2f * a - 5f * b + 4f * c - d) * t * t + (3f * b - a - 3f * c + d) * t * t * t)

        /** Lissage gaussien d'une suite fermée de [n] triplets, [sig] en nombre d'échantillons. */
        private fun blur(v: FloatArray, n: Int, sig: Float) {
            val r = (sig * 2.6f).toInt().coerceAtLeast(1)
            val w = FloatArray(r + 1) { exp(-0.5f * (it / sig) * (it / sig)) }
            var sum = w[0]; for (i in 1..r) sum += 2f * w[i]
            val c = v.size / n; val o = v.copyOf()
            for (i in 0 until n) for (k in 0 until c) {
                var a = o[i * c + k] * w[0]
                for (j in 1..r) a += w[j] * (o[((i + j) % n) * c + k] + o[((i - j + n) % n) * c + k])
                v[i * c + k] = a / sum
            }
        }
    }

    /** nombre de mètres (= nombre d'échantillons) d'un tour */
    val n: Int
    val length: Float get() = n.toFloat()
    val pos: FloatArray; val tan: FloatArray; val up: FloatArray; val right: FloatArray
    val curv: FloatArray; val sky: FloatArray
    /** vrai dans un looping (ni obstacle ni tremplin) */
    val free: BooleanArray

    init {
        // 1) points de passage, loopings compris, et le « haut » voulu à chacun
        val cx = ArrayList<FloatArray>()                       // x, y, z, ux, uy, uz, looping
        val nd = layout.nodes
        for ((i, p) in nd.withIndex()) {
            if (p.loop <= 0f) { cx.add(floatArrayOf(p.x, p.y, p.z, 0f, 1f, 0f, 0f)); continue }
            val q = nd[(i + 1) % nd.size]
            var hx = q.x - p.x; var hz = q.z - p.z; val sx0 = -hz; val sz0 = hx
            // le décalage latéral fait partie du trajet p -> q : on retrouve l'axe en le retirant
            val d = sqrt(hx * hx + hz * hz); val along = sqrt(max(1f, d * d - p.side * p.side))
            val ax = (hx * along + -sx0 * p.side) / (d * d); val az = (hz * along + -sz0 * p.side) / (d * d)
            hx = ax; hz = az
            val lx = -hz; val lz = hx                          // la droite de l'axe
            val m = 16
            for (k in 0..m) {
                val a = 2f * PI.toFloat() * k / m; val off = p.side * k / m; val fwd = p.loop * sin(a) + (k / m.toFloat() - 0.5f) * p.loop * 0.5f + p.loop * 0.25f
                cx.add(floatArrayOf(p.x + hx * fwd + lx * off, p.y + p.loop * (1f - cos(a)), p.z + hz * fwd + lz * off, -hx * sin(a), cos(a), -hz * sin(a), 1f))
            }
        }
        // 2) courbe fermée, parcourue finement
        val raw = ArrayList<FloatArray>(); val m = cx.size
        for (i in 0 until m) {
            val a = cx[(i + m - 1) % m]; val b = cx[i]; val c = cx[(i + 1) % m]; val e = cx[(i + 2) % m]
            val dist = sqrt((c[0] - b[0]).pow(2) + (c[1] - b[1]).pow(2) + (c[2] - b[2]).pow(2))
            // (les points d'un looping sont serrés, ceux d'autour espacés : les tangentes sont ramenées à la longueur du segment)
            val da = sqrt((b[0] - a[0]).pow(2) + (b[1] - a[1]).pow(2) + (b[2] - a[2]).pow(2)); val de = sqrt((e[0] - c[0]).pow(2) + (e[1] - c[1]).pow(2) + (e[2] - c[2]).pow(2))
            val ka = min(1f, dist / max(0.1f, da)); val ke = min(1f, dist / max(0.1f, de))
            val steps = max(4, (dist * 4f).toInt())
            for (s in 0 until steps) {
                val t = s / steps.toFloat()
                raw.add(FloatArray(7) { k -> if (k < 3) cr(b[k] + (a[k] - b[k]) * ka, b[k], c[k], c[k] + (e[k] - c[k]) * ke, t) else b[k] + (c[k] - b[k]) * t })
            }
        }
        fun resample(src: List<FloatArray>, count: Int): FloatArray {
            val k = src.size; val acc = FloatArray(k + 1)
            for (i in 0 until k) { val a = src[i]; val b = src[(i + 1) % k]; acc[i + 1] = acc[i] + sqrt((b[0] - a[0]).pow(2) + (b[1] - a[1]).pow(2) + (b[2] - a[2]).pow(2)) }
            val out = FloatArray(count * 7); var j = 0
            for (i in 0 until count) {
                val want = acc[k] * i / count
                while (acc[j + 1] < want) j++
                val f = (want - acc[j]) / max(1e-5f, acc[j + 1] - acc[j]); val a = src[j]; val b = src[(j + 1) % k]
                for (c in 0 until 7) out[i * 7 + c] = a[c] + (b[c] - a[c]) * f
            }
            return out
        }
        fun total(src: List<FloatArray>): Float { var l = 0f; for (i in src.indices) { val a = src[i]; val b = src[(i + 1) % src.size]; l += sqrt((b[0] - a[0]).pow(2) + (b[1] - a[1]).pow(2) + (b[2] - a[2]).pow(2)) }; return l }
        val fine = (total(raw) / STEP).toInt()
        val f = resample(raw, fine)
        blur(f, fine, 9f / STEP * 0.6f)
        val list = ArrayList<FloatArray>(fine); for (i in 0 until fine) list.add(f.copyOfRange(i * 7, i * 7 + 7))
        n = total(list).toInt()
        val e = resample(list, n)
        pos = FloatArray(n * 3) { e[it / 3 * 7 + it % 3] }
        free = BooleanArray(n) { e[it * 7 + 6] > 0.6f }
        // 3) tangentes, haut redressé à angle droit, dévers
        tan = FloatArray(n * 3); up = FloatArray(n * 3); right = FloatArray(n * 3); curv = FloatArray(n)
        for (i in 0 until n) {
            val a = (i + n - 1) % n * 3; val b = (i + 1) % n * 3
            var x = pos[b] - pos[a]; var y = pos[b + 1] - pos[a + 1]; var z = pos[b + 2] - pos[a + 2]
            val l = sqrt(x * x + y * y + z * z); x /= l; y /= l; z /= l
            tan[i * 3] = x; tan[i * 3 + 1] = y; tan[i * 3 + 2] = z
            for (k in 0..2) up[i * 3 + k] = e[i * 7 + 3 + k]
        }
        blur(up, n, 3f); square()
        for (i in 0 until n) { val a = (i + n - 1) % n * 3; val b = (i + 1) % n * 3
            curv[i] = ((tan[b] - tan[a]) * right[i * 3] + (tan[b + 1] - tan[a + 1]) * right[i * 3 + 1] + (tan[b + 2] - tan[a + 2]) * right[i * 3 + 2]) / 2f }
        blur(curv, n, 6f)
        val bank = FloatArray(n) { (curv[it] * 15f).coerceIn(-MAX_BANK, MAX_BANK) }
        blur(bank, n, 8f)
        for (i in 0 until n) { val c = cos(bank[i]); val s = sin(bank[i]); for (k in 0..2) up[i * 3 + k] = up[i * 3 + k] * c + right[i * 3 + k] * s }
        square()
        // 4) où la route est un ruban arc-en-ciel (fondu de 10 m à chaque bout)
        sky = FloatArray(n)
        for (r in layout.sky) for (i in r) sky[Math.floorMod(i, n)] = 1f
        blur(sky, n, 3f)
    }

    /** Redresse U à angle droit de T, et refait R = T × U. */
    private fun square() {
        for (i in 0 until n) {
            val o = i * 3; val tx = tan[o]; val ty = tan[o + 1]; val tz = tan[o + 2]
            var x = up[o]; var y = up[o + 1]; var z = up[o + 2]
            val d = x * tx + y * ty + z * tz; x -= tx * d; y -= ty * d; z -= tz * d
            val l = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-4f); x /= l; y /= l; z /= l
            up[o] = x; up[o + 1] = y; up[o + 2] = z
            right[o] = ty * z - tz * y; right[o + 1] = tz * x - tx * z; right[o + 2] = tx * y - ty * x
        }
    }

    /** Repère de la route au mètre [s] (n'importe quel tour). */
    fun at(s: Float, f: KFrame): KFrame {
        var u = s % n; if (u < 0f) u += n
        val i = u.toInt().coerceIn(0, n - 1); val j = (i + 1) % n; val k = u - i; val a = i * 3; val b = j * 3; val q = 1f - k
        f.x = pos[a] * q + pos[b] * k; f.y = pos[a + 1] * q + pos[b + 1] * k; f.z = pos[a + 2] * q + pos[b + 2] * k
        f.tx = tan[a] * q + tan[b] * k; f.ty = tan[a + 1] * q + tan[b + 1] * k; f.tz = tan[a + 2] * q + tan[b + 2] * k
        f.ux = up[a] * q + up[b] * k; f.uy = up[a + 1] * q + up[b + 1] * k; f.uz = up[a + 2] * q + up[b + 2] * k
        f.rx = right[a] * q + right[b] * k; f.ry = right[a + 1] * q + right[b + 1] * k; f.rz = right[a + 2] * q + right[b + 2] * k
        f.curv = curv[i] * q + curv[j] * k; f.sky = sky[i] * q + sky[j] * k
        return f
    }
    fun curvAt(s: Float): Float = curv[Math.floorMod(s.toInt(), n)]
    fun slopeAt(s: Float): Float = tan[Math.floorMod(s.toInt(), n) * 3 + 1]
    fun freeAt(s: Float): Boolean = free[Math.floorMod(s.toInt(), n)]
}

internal object KartTracks {
    /**
     * 1. « L'île arc-en-ciel » : départ sur la grande île, on monte dans le ciel par un grand virage, le looping, on redescend vers
     * l'intérieur, une épingle, puis on passe AU-DESSUS de la ligne de départ avant de replonger vers l'île.
     */
    val RAINBOW = KLayout("rainbow", 2, listOf(
        KNode(0f, 0f, 40f), KNode(0f, 0f, 0f), KNode(0f, 0f, -44f), KNode(9f, 2f, -90f), KNode(42f, 9f, -122f), KNode(84f, 17f, -118f), KNode(112f, 22f, -88f),
        KNode(120f, 22f, -48f, loop = 18f, side = -15f), KNode(135f, 21f, 10f), KNode(131f, 17f, 48f), KNode(104f, 24f, 74f), KNode(70f, 33f, 66f), KNode(50f, 32f, 32f),
        KNode(50f, 23f, -8f), KNode(44f, 23f, -44f), KNode(18f, 30f, -66f), KNode(-18f, 28f, -64f), KNode(-46f, 18f, -40f), KNode(-56f, 18f, -4f), KNode(-56f, 13f, 34f),
        KNode(-57f, 4f, 66f), KNode(-54f, 1f, 98f), KNode(-29f, 0f, 118f), KNode(-4f, 0f, 98f)),
        feats = "?104 T165 ?262 T455 ?545 R622 ?735 R800 T880 ?940", sky = listOf(118..900))
    /** Une spirale : [turns] tours vers la droite autour de (cx, cz), du haut du plan (cap à droite), en montant de [y0] à [y1]. */
    private fun spiral(cx: Float, cz: Float, r: Float, turns: Float, y0: Float, y1: Float): List<KNode> { val m = (turns * 8f).toInt()
        return List(m + 1) { val a = it / 8f * 2f * PI.toFloat(); KNode(cx + r * sin(a), y0 + (y1 - y0) * it / m, cz - r * cos(a)) } }

    /** 2. « La nuit des lanternes » : la grande spirale qui grimpe autour de l'arbre-lune, un looping sous les étoiles, puis la longue descente. */
    val NIGHT = KLayout("night", 2, listOf(KNode(0f, 0f, 36f), KNode(0f, 0f, 0f), KNode(0f, 0f, -44f), KNode(8f, 2f, -84f), KNode(34f, 6f, -106f), KNode(68f, 9f, -106f)) +
        spiral(104f, -68f, 35f, 1.25f, 11f, 36f) + listOf(KNode(139f, 36f, -36f, loop = 17.5f, side = -17f), KNode(153f, 33f, 14f), KNode(142f, 25f, 48f), KNode(112f, 17f, 62f), KNode(82f, 15f, 60f),
        KNode(60f, 14f, 80f), KNode(54f, 8f, 110f), KNode(30f, 3f, 132f), KNode(4f, 1f, 114f), KNode(0f, 0f, 76f)),
        feats = "?100 T165 ?232 T345 ?462 T672 ?775 R912", sky = listOf(118..870))

    /** 3. « Les pics du couchant » : les montagnes russes ; deux fois au-dessus de sa propre route, un looping et trois bosses. */
    val SUNSET = KLayout("sunset", 2, listOf(KNode(0f, 0f, 40f), KNode(0f, 0f, 0f), KNode(0f, 0f, -44f), KNode(-12f, 4f, -86f), KNode(-44f, 12f, -110f), KNode(-84f, 14f, -98f), KNode(-108f, 8f, -64f),
        KNode(-112f, 16f, -26f, loop = 17.5f, side = -17f), KNode(-97f, 14f, 24f), KNode(-80f, 22f, 60f), KNode(-42f, 27f, 74f), KNode(0f, 22f, 70f), KNode(42f, 26f, 66f), KNode(78f, 18f, 46f), KNode(92f, 8f, 8f),
        KNode(86f, 18f, -34f), KNode(58f, 27f, -64f), KNode(16f, 24f, -76f), KNode(-24f, 27f, -64f), KNode(-50f, 18f, -30f), KNode(-58f, 8f, 10f), KNode(-61f, 5f, 52f), KNode(-57f, 1f, 94f), KNode(-30f, 0f, 118f), KNode(-4f, 0f, 98f)),
        feats = "?100 T150 ?222 T428 ?505 R605 ?735 T800 R915 ?975 T1030", sky = listOf(118..960))
    val ALL = listOf(RAINBOW, NIGHT, SUNSET)
}
