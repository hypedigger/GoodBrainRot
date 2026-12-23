package com.goodbrainrot.app.ui.kart

import com.goodbrainrot.app.ui.garden.MB
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Vroum 3D — LE DÉCOR d'un circuit, fabriqué d'avance sur un fil de calcul : le ruban de la route et ses bordures rondes,
// les îles volantes, les arbres sucettes, les nuages, les ballons. L'ombre de la route sur elle-même et sur l'herbe est
// calculée une fois pour toutes (elle ne coûte rien pendant la course).
// ===========================================================================

/** Une île volante : centre, demi-axes, profondeur du rocher. */
internal class KIsle(val x: Float, val y: Float, val z: Float, val rx: Float, val rz: Float, val deep: Float, val seed: Int)

/** Ambiance d'un circuit : couleurs du ciel et de la lumière, îles, genre de décor (0 bonbons, 1 nuit d'étoiles, 2 couchant de corail). */
internal class KMood(val kind: Int, val zenith: Int, val horizon: Int, val sunCol: Int, val sun: FloatArray, val ambUp: Int, val ambDown: Int, val grass: Int, val rock: Int, val cloud: Int, val kerbA: Int, val kerbB: Int, val rainbow: Float, val stars: Float, val isles: List<KIsle>)

internal val KMOODS: Map<String, KMood> = mapOf(
    "rainbow" to KMood(0, 0x1C78EC, 0xA6DAFF, 0xFFEBC4, floatArrayOf(-0.52f, 0.76f, 0.39f), 0xAFD6FF, 0xE9BACF, 0x74CF45, 0xC9A0C8, 0xFFFFFF, 0xF23A4A, 0xFFFFFF, 1f, 0f,
        listOf(KIsle(-20f, 0f, 12f, 78f, 128f, 46f, 3), KIsle(100f, 6f, 118f, 26f, 24f, 24f, 5), KIsle(176f, 2f, -30f, 30f, 36f, 30f, 8), KIsle(40f, -4f, -178f, 34f, 26f, 28f, 9), KIsle(-130f, 4f, -70f, 28f, 30f, 26f, 12))),
    "night" to KMood(1, 0x1D1A6E, 0x7C5AC8, 0xC9D4FF, floatArrayOf(0.46f, 0.80f, 0.38f), 0x8E98F0, 0x8A5AB8, 0x3FA08E, 0x7460B8, 0xB4A8F0, 0xFFC93A, 0x7A4FE0, 0f, 1f,
        listOf(KIsle(18f, 0f, 28f, 84f, 134f, 46f, 4), KIsle(104f, 2f, -68f, 26f, 26f, 30f, 6), KIsle(196f, 6f, 40f, 28f, 32f, 28f, 9), KIsle(-104f, 2f, -60f, 30f, 26f, 26f, 13))),
    "sunset" to KMood(2, 0x5548D6, 0xFFAA78, 0xFFC98A, floatArrayOf(-0.62f, 0.60f, 0.50f), 0xD9BEFF, 0xF09480, 0xF2B347, 0xDA6A4E, 0xFFD2C8, 0x18B8B0, 0xFFFFFF, 0.5f, 0f,
        listOf(KIsle(-24f, 0f, 14f, 82f, 130f, 50f, 7), KIsle(150f, 2f, 40f, 30f, 34f, 34f, 10), KIsle(-168f, 4f, -50f, 30f, 28f, 30f, 14), KIsle(60f, -6f, -150f, 34f, 26f, 30f, 5))),
)

/** Le ruban roulant : position, normale, (écart, mètre), (lumière, part d'arc-en-ciel). 28 octets par sommet. */
internal class KRoadMesh(val v: ByteBuffer, val i: ShortBuffer, val count: Int) { var vbo = 0; var ibo = 0; var gen = -1; companion object { const val STRIDE = 28 } }

/** Un objet flottant qui bouge doucement : maillage, place, amplitude, vitesse, taille. */
internal class KFloat(val mesh: KMesh, val x: Float, val y: Float, val z: Float, val amp: Float, val rate: Float, val size: Float, val turn: Float, val hop: Boolean = false)

internal class KartWorld(val track: KartTrack) {
    val mood = KMOODS.getValue(track.layout.key)
    val road: KRoadMesh
    val chunks = ArrayList<KMesh>()
    val floats = ArrayList<KFloat>()
    /** bulles de savon qui flottent (x, y, z, rayon) */
    val soap = ArrayList<FloatArray>()
    private val rnd = Random(track.layout.key.hashCode() + 11)
    private val n = track.n
    private val lx = mood.sun[0]; private val ly = mood.sun[1]; private val lz = mood.sun[2]


    /** Lumière du soleil en un point (0 = à l'ombre de la route, 1 = au soleil), bord flou. [self] : mètre d'où l'on part, ou -1. */
    private fun light(x: Float, y: Float, z: Float, self: Int): Float {
        var best = 1f; val p = track.pos; val u = track.up; val r = track.right; val t = track.tan
        for (j in 0 until n) {
            if (self >= 0) { val d = abs(j - self); if (min(d, n - d) < 9) continue }
            val o = j * 3; val dx = p[o] - x; val dy = p[o + 1] - y; val dz = p[o + 2] - z
            val nl = lx * u[o] + ly * u[o + 1] + lz * u[o + 2]; if (abs(nl) < 0.05f) continue
            val k = (dx * u[o] + dy * u[o + 1] + dz * u[o + 2]) / nl; if (k < 1.2f) continue
            val qx = x + lx * k - p[o]; val qy = y + ly * k - p[o + 1]; val qz = z + lz * k - p[o + 2]
            if (abs(qx * t[o] + qy * t[o + 1] + qz * t[o + 2]) > 0.55f) continue
            val a = abs(qx * r[o] + qy * r[o + 1] + qz * r[o + 2]); val soft = 0.5f + k * 0.045f
            val s = ((a - KartTrack.HALF - 0.4f) / soft * 0.5f + 0.5f).coerceIn(0f, 1f); best = min(best, s)
        }
        return best
    }

    private fun ribbon(): KRoadMesh {
        val lats = floatArrayOf(-KartTrack.HALF - 0.1f, -3.4f, -1.2f, 1.2f, 3.4f, KartTrack.HALF + 0.1f); val c = lats.size
        val b = ByteBuffer.allocateDirect((n + 1) * c * KRoadMesh.STRIDE).order(ByteOrder.nativeOrder())
        for (k in 0..n) { val i = k % n; val o = i * 3
            for (a in lats) {
                val x = track.pos[o] + track.right[o] * a; val y = track.pos[o + 1] + track.right[o + 1] * a; val z = track.pos[o + 2] + track.right[o + 2] * a
                b.putFloat(x).putFloat(y).putFloat(z)
                for (q in 0..2) b.put((track.up[o + q] * 127f).toInt().toByte()); b.put(0)
                b.putFloat(a).putFloat(k.toFloat())
                val l = light(x, y, z, i); b.put((l * 255f).toInt().toByte()).put((track.sky[i] * 255f).toInt().toByte()).put(0).put(0)
            } }
        b.position(0)
        val ib = ByteBuffer.allocateDirect(n * (c - 1) * 12).order(ByteOrder.nativeOrder()).asShortBuffer()
        for (k in 0 until n) for (j in 0 until c - 1) { val a = k * c + j; for (e in intArrayOf(a, a + 1, a + c + 1, a, a + c + 1, a + c)) ib.put(e.toShort()) }
        ib.position(0)
        return KRoadMesh(b, ib, n * (c - 1) * 6)
    }

    /** Bordures rondes et dessous du ruban : un boudin par côté, par blocs de deux mètres, et une coque épaisse dessous. */
    private fun edges() {
        val f = KFrame(); val h = KartTrack.HALF
        val kx = floatArrayOf(-0.02f, 0.03f, 0.16f, 0.34f, 0.48f, 0.54f); val ky = floatArrayOf(-0.02f, 0.13f, 0.22f, 0.21f, 0.10f, -0.12f)
        var at = 0
        while (at < n) {
            val end = min(n, at + 90); val m = MB()
            for (s in at until end) for (side in intArrayOf(-1, 1)) {
                val sky = track.sky[s % n]; val odd = (s / 2) % 2 == 0
                val base = m.nv
                for (e in 0..1) { track.at((s + e).toFloat(), f)
                    for (j in kx.indices) {
                        // sur l'arc-en-ciel, les bordures deviennent nacrées
                        val c = if (odd) mix(mood.kerbA, 0xFFB7E3, sky) else mix(mood.kerbB, 0xFFFFFF, sky); m.rgb(c, if (j == 0) 0.6f else if (j == 5) 0.75f else 1f)
                        val a = (h + kx[j]) * side; val p = max(0, j - 1); val q = min(kx.size - 1, j + 1); val tx = kx[q] - kx[p]; val ty = ky[q] - ky[p]
                        val nx = -ty * side; val ny = tx
                        val i = m.vtx(f.px(a, ky[j]), f.py(a, ky[j]), f.pz(a, ky[j]), f.rx * nx + f.ux * ny, f.ry * nx + f.uy * ny, f.rz * nx + f.uz * ny, 0f, 0f); m.v[i * 12 + 6] = 0.85f
                    } }
                m.quads(base, 2, kx.size)
            }
            // la coque, un demi-ovale lisse sous la route
            val base = m.nv; val seg = 10
            for (s in at..end) { track.at(s.toFloat(), f); val sky = track.sky[s % n]
                for (j in 0..seg) { val t = PI.toFloat() * j / seg; val a = -cos(t) * (h + 0.52f); val d = -0.10f - sin(t) * (0.62f + 0.35f * sky)
                    val nx = -cos(t) * 0.5f; val ny = -sin(t) - 0.15f
                    m.rgb(mix(mix(mood.rock, 0xFFFFFF, 0.35f), hsv(s * 0.9f + j * 9f, 0.42f, 1f), sky), 0.55f + 0.35f * abs(cos(t)))
                    val i = m.vtx(f.px(a, d), f.py(a, d), f.pz(a, d), f.rx * nx + f.ux * ny, f.ry * nx + f.uy * ny, f.rz * nx + f.uz * ny, 0f, 0f); m.v[i * 12 + 6] = 0.7f } }
            m.quads(base, end - at + 1, seg + 1)
            // des perles lumineuses au bord du ruban
            for (s in at until end) if (s % 9 == 4 && track.sky[s] > 0.6f) for (side in intArrayOf(-1, 1)) { track.at(s.toFloat(), f); m.rgb(hsv(s * 7f, 0.45f, 1f), 1.75f); val a = side * (h + 0.26f); m.ball(f.px(a, 0.36f), f.py(a, 0.36f), f.pz(a, 0.36f), 0.17f, lat0 = 6, lon0 = 10) }
            chunks.add(m.pack()); at = end
        }
    }

    // ------------------------------------------------------------------ alentours
    /** distance (m) d'un point au ruban, la hauteur comptant moins ; [above] : seulement ce qui passe au-dessus */
    private fun away(x: Float, y: Float, z: Float): Float { var d = 1e9f; val p = track.pos
        for (j in 0 until n step 2) { val dx = p[j * 3] - x; val dy = (p[j * 3 + 1] - y) * 0.9f; val dz = p[j * 3 + 2] - z; d = min(d, dx * dx + dy * dy + dz * dz) }
        return sqrt(d) }

    private fun noise(x: Float, z: Float): Float = 0.5f + 0.25f * sin(x * 0.071f + 1.3f) * cos(z * 0.063f) + 0.15f * sin(x * 0.17f + z * 0.13f) + 0.10f * cos(x * 0.31f - z * 0.27f)

    /** Hauteur de l'herbe : plate au bord de la route, en collines plus loin, et toujours sous les passages en hauteur. */
    private fun ground(g: KIsle, x: Float, z: Float): Float {
        val hill = g.y + noise(x + g.seed * 17f, z) * 7f - 1.5f; var w = 0f; var acc = 0f; var cap = 99f; val p = track.pos
        for (j in 0 until n step 2) { val dx = p[j * 3] - x; val dz = p[j * 3 + 2] - z; val d2 = dx * dx + dz * dz; if (d2 > 900f) continue; val y = p[j * 3 + 1]; val d = sqrt(d2)
            if (y > g.y + 6.5f) { cap = min(cap, y - 5.5f + max(0f, d - 10f) * 0.6f); continue }
            val k = ((26f - d) / 17f).coerceIn(0f, 1f); val e = k * k * k * k; w = max(w, k); acc += 0f
            sumW += e; sumY += e * (y - 0.34f - track.up[j * 3 + 1].let { 0f }) ; if (d < 7f) cap = min(cap, y - 0.30f - abs(track.right[j * 3 + 1]) * min(d, 5.5f)) }
        val road = if (sumW > 0f) sumY / sumW else hill; sumW = 0f; sumY = 0f
        val k = w * w * (3f - 2f * w)
        return min(cap, hill + (road - hill) * k)
    }
    private var sumW = 0f; private var sumY = 0f

    private fun isle(g: KIsle) {
        val m = MB(); val rings = if (g.rx > 50f) 34 else 16; val seg = if (g.rx > 50f) 110 else 44; val base = m.nv
        val rows = rings + 9; val pts = FloatArray(rows * (seg + 1) * 3); val col = FloatArray(rows * (seg + 1) * 4); val ref = FloatArray(rows * (seg + 1) * 3)
        for (i in 0 until rows) for (j in 0..seg) {
            val a = (j % seg) * 2f * PI.toFloat() / seg; val wob = 1f + 0.055f * sin(a * 3f + g.seed) + 0.04f * sin(a * 7f + g.seed * 2f)
            val k = (i * (seg + 1) + j); val under = i - rings
            val r = (if (under <= 0) i / rings.toFloat() else { val t = under / 8f; 1.012f - t * t * 0.9f - 0.06f * t + (if (under in 2..6) 0.05f * sin(a * 9f + under * 2f + g.seed) else 0f) }).coerceAtLeast(0.02f) * wob
            val x = g.x + cos(a) * g.rx * r; val z = g.z + sin(a) * g.rz * r
            val top = ground(g, x, z)
            val y = if (under <= 0) top - (if (under == 0) 0.5f else 0f) else { val t = under / 8f; ground(g, g.x + cos(a) * g.rx * wob, g.z + sin(a) * g.rz * wob) - 1.6f - g.deep * t * (0.55f + 0.45f * t) + (if (under in 2..6) 2.5f * sin(a * 5f + under) else 0f) }
            pts[k * 3] = x; pts[k * 3 + 1] = y; pts[k * 3 + 2] = z
            ref[k * 3] = if (under > 0) cos(a) else 0f; ref[k * 3 + 1] = if (under <= 0) 1f else -0.35f; ref[k * 3 + 2] = if (under > 0) sin(a) else 0f
            val c: Int; val ao: Float
            if (under <= 1) { val nn = noise(x * 2.3f, z * 2.1f); c = mix(mix(mood.grass, 0xFFFFFF, 0.10f), mix(mood.grass, 0x1E9A5A, 0.55f), ((nn - 0.35f) * 1.6f).coerceIn(0f, 1f)); ao = if (under == 1) 0.8f else 0.35f + 0.65f * light(x, y + 0.2f, z, -1) }
            else { val t = under / 8f; c = mix(mood.rock, 0x7A5FA8, t * 0.6f + 0.15f * sin(a * 11f + under * 3f)); ao = 0.95f - 0.45f * t }
            col[k * 4] = ((c shr 16) and 255) / 255f; col[k * 4 + 1] = ((c shr 8) and 255) / 255f; col[k * 4 + 2] = (c and 255) / 255f; col[k * 4 + 3] = ao
        }
        m.gloss(0.05f) { grid(rows, seg + 1, pts, FloatArray(rows * (seg + 1) * 2), ref, col, true) }
        check(base == 0); chunks.add(m.pack())
    }

    /** Regroupe les petites choses par carrés de 70 m : on ne dessine que ce qui est devant la caméra. */
    private val cells = HashMap<Int, MB>()
    private fun cell(x: Float, z: Float): MB {
        var k = ((x + 1000f) / 70f).toInt() * 100 + ((z + 1000f) / 70f).toInt()
        while (true) { val m = cells.getOrPut(k) { MB() }; if (m.nv < 52000) return m; k += 1_000_000 }
    }

    private fun scenery() {
        for (g in mood.isles) isle(g)
        val main = mood.isles[0]
        // la végétation : dense près de la route, jamais dessus
        var made = 0; var tries = 0
        while (made < 190 && tries++ < 5000) {
            val g = if (made < 150) main else mood.isles[1 + rnd.nextInt(mood.isles.size - 1)]
            val a = rnd.nextFloat() * 6.283f; val r = sqrt(rnd.nextFloat()) * 0.93f; val x = g.x + cos(a) * g.rx * r; val z = g.z + sin(a) * g.rz * r; val y = ground(g, x, z)
            val d = away(x, y, z); if (d < 8.8f || (g === main && d > 55f && rnd.nextFloat() < 0.6f)) continue
            val room = d - 6.4f; val m = cell(x, z); m.push(); m.translate(x, y, z); m.rotate(rnd.nextFloat() * 360f, 0f, 1f, 0f)
            if (mood.kind == 1) when (rnd.nextInt(10)) { 0, 1, 2 -> m.lantern(min(1.2f, room * 0.5f)); 3, 4, 5 -> m.tree(min(1.3f, room * 0.4f)); 6, 7 -> m.glowShroom(0.7f + rnd.nextFloat() * 0.9f); 8 -> m.bigFlower(1f); else -> m.bush(0.8f + rnd.nextFloat() * 0.8f) }
            else if (mood.kind == 2) when (rnd.nextInt(10)) { 0, 1, 2 -> m.spire(min(1.5f, room * 0.35f)); 3, 4, 5 -> m.palm(min(1.2f, room * 0.35f)); 6, 7 -> m.cactus(0.8f + rnd.nextFloat() * 0.6f); else -> m.bush(0.7f + rnd.nextFloat() * 0.7f) }
            else when (rnd.nextInt(10)) { 0, 1, 2 -> m.lolly(min(1.25f, room * 0.45f)); 3, 4, 5 -> m.tree(min(1.3f, room * 0.4f)); 6 -> m.bigFlower(1f); 7 -> m.shroom(0.8f + rnd.nextFloat() * 0.7f); else -> m.bush(0.8f + rnd.nextFloat() * 0.8f) }
            m.pop(); made++
        }
        // fleurs des prés
        made = 0; tries = 0
        while (made < 420 && tries++ < 6000) { val a = rnd.nextFloat() * 6.283f; val r = sqrt(rnd.nextFloat()) * 0.95f; val x = main.x + cos(a) * main.rx * r; val z = main.z + sin(a) * main.rz * r; val y = ground(main, x, z); val d = away(x, y, z)
            if (d < 6.9f || d > 34f) continue; val m = cell(x, z); m.daisy(x, y, z, 0.34f + rnd.nextFloat() * 0.26f, intArrayOf(0xFFFFFF, 0xFFD84A, 0xFF8FC0, 0xB98CFF, 0xFF6F6F)[rnd.nextInt(5)]); made++ }
        if (mood.kind == 1) moonTree(mood.isles[1])
        gate(); clouds(); hoops()
        for (m in cells.values) if (m.nv > 0) chunks.add(m.pack())
        cells.clear()
        // les montgolfières
        val f = KFrame()
        for (k in 0 until 7) { val m = MB(); if (mood.kind == 1) m.skyLantern(k) else m.balloon(k); val s = n * (k + 0.35f) / 7f; track.at(s, f); val side = if (k % 2 == 0) 1f else -1f
            for (t in 0 until 12) { val o = side * (24f + t * 5f); val x = f.x + f.rx * o; val z = f.z + f.rz * o; val y = f.y + 7f + (k % 3) * 5f; if (away(x, y, z) < 17f) continue; floats.add(KFloat(m.pack(), x, y, z, 1.1f, 0.35f + k * 0.04f, 1.5f, 6f)); break } }
        // le public, qui saute de joie de part et d'autre du départ : trois groupes qui ne sautent pas ensemble
        val crowd = Array(3) { MB() }; var q = 0
        for (side in intArrayOf(-1, 1)) for (row in 0..1) for (k in 0 until 11) { track.at(-26f + k * 4.6f + row * 2.3f, f); val o = side * (8.4f + row * 2.1f); val x = f.x + f.rx * o; val z = f.z + f.rz * o; val m = crowd[q++ % 3]
            m.push(); m.translate(x, ground(main, x, z) + 0.10f, z); m.rotate((if (side < 0) -90f else 90f) + rnd.nextFloat() * 40f - 20f, 0f, 1f, 0f); m.scale(1.35f + rnd.nextFloat() * 0.35f)
            val who = rnd.nextInt(12); val scarf = intArrayOf(0xF23A4A, 0x2FA5F5, 0xFFC814, 0x56C043, 0x8A3FF0)[rnd.nextInt(5)]; fine(0.5f) { with(KartModels) { m.driver(who, false, scarf) } }; m.pop() }
        for ((k, m) in crowd.withIndex()) floats.add(KFloat(m.pack(), 0f, 0f, 0f, 0.55f, 5.2f + k * 0.7f, 1f, 0f, hop = true))
        for (k in 0 until 26) { val s = rnd.nextInt(n).toFloat(); track.at(s, f); if (track.freeAt(s)) continue; val o = (if (rnd.nextBoolean()) 1f else -1f) * (7.5f + rnd.nextFloat() * 5f); val hh = 1.5f + rnd.nextFloat() * 4f; val r = 0.35f + rnd.nextFloat() * 0.7f
            if (away(f.px(o, hh), f.py(o, hh), f.pz(o, hh)) > 6.6f + r) soap.add(floatArrayOf(f.px(o, hh), f.py(o, hh), f.pz(o, hh), r)) }
    }

    /** Portique de départ : deux cannes de sucre d'orge, une grande bannière à damier et des étoiles. */
    private fun gate() {
        val f = track.at(3f, KFrame()); val m = cell(f.x, f.z); val o = KartTrack.HALF + 1.5f
        m.push(); m.translate(f.x, f.y - 0.5f, f.z); m.rotate(Math.toDegrees(kotlin.math.atan2(-f.tx, -f.tz).toDouble()).toFloat(), 0f, 1f, 0f)
        m.gloss(0.9f) {
            for (s in listOf(-1f, 1f)) { twist(s * o, 0f, 0f, 7.2f, 0.34f, 0xF23A4A, 0xFFFFFF); rgb(0xFFC93A); ball(s * o, 7.55f, 0f, 0.52f); rgb(0xFFFFFF); spinAt(s * o, 0f, 0f, floatArrayOf(0f, 0.85f, 0.25f, 0.85f, 0.42f, 0.55f, 0.5f, 0.3f), 18) }
            rgb(0x6A3FF0); rbox(0f, 6.35f, 0f, o - 0.25f, 0.88f, 0.22f, 0.2f, 4)
            val nx = 22; for (row in 0..1) for (k in 0 until nx) { rgb(if ((k + row) % 2 == 0) 0xFFFFFF else 0x2A2440); val w = (o - 0.5f) * 2f / nx; for (zz in listOf(-1f, 1f)) rbox(-o + 0.5f + w * (k + 0.5f), 5.66f + row * 0.26f, zz * 0.215f, w * 0.48f, 0.125f, 0.02f, 0.015f, 1) }
            rgb(0xFFD23C); for (k in -2..2) for (zz in listOf(-1f, 1f)) { push(); translate(k * 1.9f, 6.62f, zz * 0.24f); star(0f, 0f, 0f, if (k == 0) 0.56f else 0.40f, 0.12f); pop() }
        }
        m.pop()
    }

    /** Un arceau d'étoiles au-dessus de chaque accélérateur et de quelques endroits du ciel. */
    private fun hoops() {
        val f = KFrame(); var s = 125
        while (s < n - 30) {
            if (track.sky[s] > 0.8f && !track.freeAt(s.toFloat()) && !track.freeAt(s + 14f) && !track.freeAt(s - 14f)) {
                track.at(s.toFloat(), f); val m = cell(f.x, f.z); val R = KartTrack.HALF + 1.15f; val pts = FloatArray(17 * 4)
                for (k in 0..16) { val a = PI.toFloat() * k / 16f; val la = -cos(a) * R; val hh = sin(a) * 5.4f - 0.1f; pts[k * 4] = f.px(la, hh); pts[k * 4 + 1] = f.py(la, hh); pts[k * 4 + 2] = f.pz(la, hh); pts[k * 4 + 3] = 0.17f }
                m.gloss(0.9f) { path(pts, 10) { t -> rgb(hsv(t * 300f, 0.55f, 1f)) } }
                m.gloss(0.9f) { for (k in 2..14 step 3) { rgb(0xFFD84A, 1.25f); push(); val yaw = Math.toDegrees(kotlin.math.atan2(-f.tx, -f.tz).toDouble()).toFloat(); translate(pts[k * 4], pts[k * 4 + 1], pts[k * 4 + 2]); rotate(yaw, 0f, 1f, 0f); star(0f, 0f, 0f, 0.46f, 0.20f); pop() } }
            }
            s += 58
        }
    }

    private fun clouds() {
        val f = KFrame(); var made = 0; var tries = 0
        // au bord du ruban, pour sentir la vitesse et la hauteur
        while (made < 44 && tries++ < 900) { val s = rnd.nextInt(n).toFloat(); track.at(s, f); if (f.sky < 0.7f && f.y < 9f) continue
            val o = (if (rnd.nextBoolean()) 1f else -1f) * (10f + rnd.nextFloat() * 20f); val y = f.y - 8f + rnd.nextFloat() * 9f; val x = f.x + f.rx * o; val z = f.z + f.rz * o; val r = 2.2f + rnd.nextFloat() * 3.2f
            if (away(x, y, z) < r * 1.9f + 6.5f) continue; cell(x, z).cloud(x, y, z, r, 7); made++ }
        // la mer de nuages, loin dessous et tout autour
        for (k in 0 until 64) { val a = k * 2.399f; val d = 70f + 34f * sqrt(k.toFloat()); val x = 30f + cos(a) * d; val z = sin(a) * d; val r = 11f + rnd.nextFloat() * 13f; val y = -44f + rnd.nextFloat() * 14f; cell(x, z).cloud(x, y, z, r, 5, false) }
        for (k in 0 until 14) { val a = k * 0.4488f + 0.2f; val d = 250f + rnd.nextFloat() * 60f; val x = 30f + cos(a) * d; val z = sin(a) * d; cell(x, z).cloud(x, 4f + rnd.nextFloat() * 46f, z, 14f + rnd.nextFloat() * 12f, 6, false) }
    }

    private fun MB.cloud(x: Float, y: Float, z: Float, r: Float, k: Int, fin: Boolean = true) {
        val yaw = rnd.nextFloat() * 6.28f; val pa = if (fin) 8 else 6; val pb = if (fin) 13 else 10
        for (i in 0 until k) { val t = if (k == 1) 0f else i / (k - 1f) * 2f - 1f; val w = r * (0.62f + 0.42f * (1f - t * t) + rnd.nextFloat() * 0.14f) * 0.72f; val off = t * r * 1.55f; val sd = (rnd.nextFloat() - 0.5f) * r * 0.9f; val up = (1f - t * t) * r * 0.42f + rnd.nextFloat() * r * 0.16f
            val cx = x + cos(yaw) * off - sin(yaw) * sd; val cz = z + sin(yaw) * off + cos(yaw) * sd; val base = nv
            for (a in 0..pa) { val ph = a / pa.toFloat() * PI.toFloat(); for (b in 0..pb) { val th = b / pb.toFloat() * 2f * PI.toFloat(); val dx = sin(ph) * cos(th); val dy = -cos(ph); val dz = sin(ph) * sin(th); val yy = if (dy < 0f) dy * 0.45f else dy
                rgb(mood.cloud, 0.62f + 0.38f * ((dy + 0.7f) / 1.4f).coerceIn(0f, 1f)); vtx(cx + dx * w, y + up + yy * w, cz + dz * w, dx, dy, dz, 0f, 0f) } }
            quads(base, pa + 1, pb + 1) }
    }

    private fun MB.spinAt(x: Float, y: Float, z: Float, prof: FloatArray, seg: Int) { push(); translate(x, y, z); spin(prof, seg); pop() }
    /** Mât en sucre d'orge : la torsade est dans les couleurs. */
    private fun MB.twist(x: Float, y: Float, z: Float, h: Float, r: Float, a: Int, b: Int) {
        val rows = (h * 16f).toInt(); val base = nv; val seg = 24
        for (i in 0..rows) for (j in 0..seg) { val t = j / seg.toFloat(); val c = cos(t * 6.2832f); val s = sin(t * 6.2832f); val v = (i / rows.toFloat() * h / 1.6f + t) % 1f; rgb(if (v < 0.5f) a else b); vtx(x + c * r, y + i * h / rows, z + s * r, c, 0f, s, 0f, 0f) }
        quads(base, rows + 1, seg + 1)
    }

    private val candy = intArrayOf(0xFF6FA8, 0x36B6F5, 0xFFC62E, 0x9A6BFF, 0xFF7F50, 0x35CFA0)
    private fun MB.lolly(k0: Float) {
        val k = max(0.45f, k0); val h = (2.6f + rnd.nextFloat() * 2.2f) * k; val R = (1.0f + rnd.nextFloat() * 0.55f) * k; val c = candy[rnd.nextInt(candy.size)]
        gloss(0.7f) { rgb(0xFFFFFF); tube(0f, -0.4f, 0f, 0f, h, 0f, 0.10f * k + 0.03f, 0.10f * k + 0.03f, 10) }
        gloss(1f) { val base = nv; val lat = 9; val lon = 30
            for (i in 0..lat) { val ph = i / lat.toFloat() * PI.toFloat(); for (j in 0..lon) { val th = j / lon.toFloat() * 6.2832f; val dx = sin(ph) * cos(th); val dy = sin(ph) * sin(th); val dz = cos(ph)
                val sw = (j / lon.toFloat() * 3f + sin(ph) * 1.15f + 9f) % 1f; if (sw < 0.5f) rgb(c) else rgb(0xFFFFFF); vtx(dx * R, h + R * 0.92f + dy * R, dz * R * 0.34f, dx, dy, dz / 0.34f, 0f, 0f) } }
            quads(base, lat + 1, lon + 1) }
    }
    private fun MB.tree(k0: Float) {
        val k = max(0.5f, k0); val h = (1.5f + rnd.nextFloat() * 1.1f) * k; val g = intArrayOf(0x4FBF5B, 0x7ED957, 0x2FB38A, 0xFF9FC4, 0xFFC04A)[rnd.nextInt(5)]
        gloss(0.1f) { rgb(0x9A6A4A); tube(0f, -0.4f, 0f, 0f, h + 0.3f, 0f, 0.24f * k, 0.15f * k, 9) }
        gloss(0.22f) { for (i in 0 until 5) { val a = i * 1.2566f + rnd.nextFloat(); val top = i == 4; val r = (if (top) 1.0f else 0.80f) * k; val x = if (top) 0f else cos(a) * 0.62f * k; val z = if (top) 0f else sin(a) * 0.62f * k; val y = h + (if (top) 1.15f else 0.45f) * k; val base = nv
            for (p in 0..6) for (q in 0..10) { val ph = p / 6f * PI.toFloat(); val th = q / 10f * 6.2832f; val dx = sin(ph) * cos(th); val dy = -cos(ph); val dz = sin(ph) * sin(th); rgb(mix(g, 0xFFFFFF, 0.14f * max(0f, dy)), 0.55f + 0.45f * (dy * 0.5f + 0.5f)); vtx(x + dx * r, y + dy * r * 0.92f, z + dz * r, dx, dy, dz, 0f, 0f) }
            quads(base, 7, 11) } }
    }
    private fun MB.bush(k: Float) = gloss(0.15f) { val g = intArrayOf(0x58C75A, 0x3DB38A, 0x86DB5E)[rnd.nextInt(3)]; for (i in 0..3) { val a = i * 1.7f; rgb(g, 0.85f); ball(cos(a) * 0.5f * k, 0.28f * k, sin(a) * 0.5f * k, (0.55f + 0.12f * (i % 2)) * k, 0.52f * k, 0.55f * k, 7, 11) }; rgb(candy[rnd.nextInt(6)]); for (i in 0..5) { val a = i * 1.05f; ball(cos(a) * 0.75f * k, 0.55f * k, sin(a) * 0.75f * k, 0.09f * k, lat0 = 5, lon0 = 7) } }
    private fun MB.shroom(k: Float) { gloss(0.3f) { rgb(0xFFF3E0); spin(floatArrayOf(-0.2f, 0.30f * k, 0.3f * k, 0.24f * k, 0.85f * k, 0.20f * k), 14) }; gloss(0.9f) { rgb(0xF2404A); spin(floatArrayOf(0.72f * k, 0.20f * k, 0.70f * k, 0.68f * k, 0.86f * k, 0.76f * k, 1.12f * k, 0.62f * k, 1.32f * k, 0.34f * k, 1.38f * k, 0f), 20); rgb(0xFFFFFF); for (i in 0..5) { val a = i * 1.05f; ball(cos(a) * 0.62f * k, 1.08f * k, sin(a) * 0.62f * k, 0.11f * k, lat0 = 5, lon0 = 8) } } }
    private fun MB.bigFlower(k: Float) { val h = (1.8f + rnd.nextFloat() * 1.4f) * k; val c = candy[rnd.nextInt(6)]; gloss(0.2f) { rgb(0x4DB85A); path(floatArrayOf(0f, -0.3f, 0f, 0.09f, 0.10f, h * 0.5f, 0f, 0.08f, 0f, h, 0.05f, 0.07f), 8); push(); translate(0.05f, h * 0.35f, 0f); rotate(-55f, 0f, 0f, 1f); ball(0f, 0.42f, 0f, 0.16f, 0.44f, 0.05f, 7, 10); pop() }
        push(); translate(0f, h, 0f); rotate(28f, 1f, 0f, 0f); gloss(0.45f) { rgb(c); for (i in 0..7) { push(); rotate(i * 45f, 0f, 0f, 1f); ball(0f, 0.50f, 0f, 0.20f, 0.36f, 0.09f, 7, 10); pop() }; rgb(0xFFD23C); ball(0f, 0f, 0.05f, 0.30f, 0.30f, 0.17f, 8, 14) }; pop() }
    private fun MB.daisy(x: Float, y: Float, z: Float, r: Float, c: Int) = gloss(0.1f) { rgb(c, 1f); val m = vtx(x, y + r * 0.55f, z, 0f, 1f, 0f, 0f, 0f); val base = nv; for (j in 0..12) { val a = j / 12f * 6.2832f; val q = if (j % 2 == 0) r else r * 0.52f; rgb(c, if (j % 2 == 0) 1f else 0.7f); vtx(x + cos(a) * q, y + r * 0.72f, z + sin(a) * q, cos(a) * 0.3f, 1f, sin(a) * 0.3f, 0f, 0f) }; for (j in 0 until 12) face(m, base + j, base + j + 1); rgb(0xFFC21E); ball(x, y + r * 0.66f, z, r * 0.30f, lat0 = 4, lon0 = 7) }

    private fun MB.lantern(k0: Float) { val k = max(0.6f, k0); val h = 3.1f * k; val c = intArrayOf(0xFFB347, 0xFF7A59, 0xFFD84A, 0xFF8FC0)[rnd.nextInt(4)]
        gloss(0.5f) { rgb(0x4A3A78); path(floatArrayOf(0f, -0.3f, 0f, 0.10f * k, 0f, h * 0.7f, 0f, 0.08f * k, 0.12f * k, h, 0f, 0.07f * k, 0.55f * k, h + 0.16f * k, 0f, 0.055f * k, 0.80f * k, h - 0.05f * k, 0f, 0.05f * k), 9) }
        push(); translate(0.80f * k, h - 0.62f * k, 0f); rgb(c, 1.55f); spin(floatArrayOf(-0.38f * k, 0.20f * k, -0.28f * k, 0.36f * k, 0f, 0.46f * k, 0.28f * k, 0.36f * k, 0.38f * k, 0.20f * k), 16); gloss(0.8f) { rgb(0xF7D26A); torus(0f, -0.38f * k, 0f, 0.20f * k, 0.05f * k, 1f, 14, 6); torus(0f, 0.38f * k, 0f, 0.20f * k, 0.05f * k, 1f, 14, 6); pill(0f, -0.42f * k, 0f, 0f, -0.72f * k, 0f, 0.035f * k, 0.05f * k, 7) }; pop() }
    private fun MB.glowShroom(k: Float) { val c = intArrayOf(0x55E0FF, 0xC58BFF, 0x7CFFB8)[rnd.nextInt(3)]; gloss(0.3f) { rgb(0xE8DEFF); spin(floatArrayOf(-0.2f, 0.24f * k, 0.3f * k, 0.18f * k, 1.1f * k, 0.15f * k), 12) }; rgb(c, 1.35f); spin(floatArrayOf(0.96f * k, 0.15f * k, 0.94f * k, 0.60f * k, 1.10f * k, 0.70f * k, 1.36f * k, 0.52f * k, 1.52f * k, 0.24f * k, 1.56f * k, 0f), 18); rgb(0xFFFFFF, 1.7f); for (i in 0..4) { val a = i * 1.2566f; ball(cos(a) * 0.52f * k, 1.30f * k, sin(a) * 0.52f * k, 0.09f * k, lat0 = 4, lon0 = 7) } }
    /** L'arbre-lune : un grand arbre au cœur de la spirale, un croissant dans ses branches et des lanternes partout. */
    private fun moonTree(g: KIsle) { val y = ground(g, g.x, g.z); val m = MB(); m.push(); m.translate(g.x, y, g.z)
        m.gloss(0.15f) { rgb(0x6A4A8A); path(floatArrayOf(0f, -1f, 0f, 3.4f, 0.4f, 4f, 0f, 2.2f, -0.3f, 14f, 0.3f, 1.6f, 0.4f, 25f, 0f, 1.2f, 0f, 33f, 0f, 0.8f), 16)
            for (i in 0 until 9) { val a = i * 2.4f; val h = 13f + i * 2.4f; val r = 11.5f - i * 0.5f; rgb(0x6A4A8A); path(floatArrayOf(0f, h - 2f, 0f, 0.7f, cos(a) * r * 0.5f, h, sin(a) * r * 0.5f, 0.45f, cos(a) * r, h + 1.6f, sin(a) * r, 0.25f), 8)
                for (q in 0..3) { val b = a + (q - 1.5f) * 0.38f; val rr = r - 1.2f + (q % 2) * 1.8f; rgb(mix(0x3FA89A, 0x7A6BE8, i / 9f), 0.78f + 0.06f * q); ball(cos(b) * rr, h + 2.3f + (q % 2) * 0.9f, sin(b) * rr, 2.5f, 1.9f, 2.5f, 8, 12) } }
            rgb(0x8478F0); ball(0f, 38f, 0f, 5.5f, 4.2f, 5.5f, 10, 16) }
        for (i in 0 until 26) { val a = i * 1.7f; val h = 9f + i * 0.98f; val r = 10.5f - i * 0.12f; m.push(); m.translate(cos(a) * r, h, sin(a) * r); m.rgb(intArrayOf(0xFFB347, 0xFFD84A, 0xFF8FC0)[i % 3], 1.6f); m.ball(0f, 0f, 0f, 0.62f, 0.78f, 0.62f, 8, 12); m.gloss(0.6f) { rgb(0xF7D26A); pill(0f, 0.7f, 0f, 0f, 2.2f, 0f, 0.05f, 0.05f, 6) }; m.pop() }
        // le croissant de lune, posé au sommet
        m.push(); m.translate(0f, 48f, 0f); m.rotate(35f, 0f, 1f, 0f); m.rotate(24f, 0f, 0f, 1f); m.rgb(0xFFEBA8, 1.55f); m.path(FloatArray(17 * 4) { i -> val t = (i / 4) / 16f; val a = -2.1f + t * 4.2f; when (i % 4) { 0 -> cos(a) * 5f - 2f; 1 -> sin(a) * 5f; 2 -> 0f; else -> 0.12f + 1.5f * sin(t * PI.toFloat()) } }, 14); m.pop()
        m.pop(); chunks.add(m.pack()) }
    private fun MB.skyLantern(k: Int) { val c = intArrayOf(0xFFB347, 0xFF8A5C, 0xFFD36A)[k % 3]; val base = nv; spin(floatArrayOf(0f, 1.05f, 0.4f, 1.25f, 1.6f, 1.55f, 2.7f, 1.45f, 3.3f, 0.9f, 3.45f, 0f), 18); for (i in base until nv) { val y = v[i * 12 + 1]; rgb(mix(0xFFF3B0, c, y / 2.6f)); v[i * 12 + 8] = cr; v[i * 12 + 9] = cg; v[i * 12 + 10] = cb; v[i * 12 + 11] = 1.62f - 0.10f * y }; gloss(0.6f) { rgb(0xB9824E); torus(0f, 0f, 0f, 1.05f, 0.07f, 1f, 22, 6) } }
    private fun MB.spire(k0: Float) { val k = max(0.55f, k0); val h = (4.5f + rnd.nextFloat() * 6f) * k; val n = 12; val prof = FloatArray((n + 1) * 2); for (i in 0..n) { val t = i / n.toFloat(); prof[i * 2] = -0.6f + (h + 0.6f) * t; prof[i * 2 + 1] = (1.7f - 1.0f * t + 0.16f * sin(i * 2.3f)) * k * (if (i == n) 0f else 1f) }
        val base = nv; gloss(0.12f) { spin(prof, 14) }; for (i in base until nv) { val y = v[i * 12 + 1]; val b = sin(y * 2.1f) * 0.5f + 0.5f; rgb(mix(mix(mood.rock, 0xFFC08A, b * 0.7f), 0xC85A5A, (sin(y * 0.8f) * 0.5f + 0.5f) * 0.4f)); v[i * 12 + 8] = cr; v[i * 12 + 9] = cg; v[i * 12 + 10] = cb } }
    private fun MB.palm(k0: Float) { val k = max(0.6f, k0); val h = (3.6f + rnd.nextFloat() * 1.8f) * k; gloss(0.2f) { rgb(0xB9825A); path(floatArrayOf(0f, -0.4f, 0f, 0.26f * k, 0.12f * k, h * 0.35f, 0f, 0.20f * k, 0.42f * k, h * 0.7f, 0f, 0.17f * k, 0.95f * k, h, 0f, 0.14f * k), 9) }
        gloss(0.35f) { for (i in 0 until 7) { val a = i * 0.8976f; rgb(if (i % 2 == 0) 0x35B98A else 0x58CF7A, 0.92f); val base = nv; for (r in 0..7) { val t = r / 7f; val w = 0.42f * k * sin(t * PI.toFloat() * 0.92f + 0.12f); val d = t * 2.1f * k; val y = h + 0.25f * k + (0.75f * t - 1.55f * t * t) * k; for (q in -1..1) vtx(0.95f * k + cos(a) * d - sin(a) * w * q, y - abs(q) * 0.10f * k, sin(a) * d + cos(a) * w * q, 0f, 1f, 0f, 0f, 0f) }; quads(base, 8, 3); val b2 = nv; for (i2 in base until b2) { val o = i2 * 12; val e = vtx(0f, 0f, 0f, 0f, -1f, 0f, 0f, 0f); for (z in 0..2) v[e * 12 + z] = v[o + z] - (if (z == 1) 0.02f else 0f) }; quads(b2, 8, 3) }; rgb(0xFF9A3D); for (i in 0..2) ball(0.95f * k + cos(i * 2.1f) * 0.2f * k, h - 0.08f * k, sin(i * 2.1f) * 0.2f * k, 0.17f * k, lat0 = 6, lon0 = 9) } }
    private fun MB.cactus(k: Float) { gloss(0.35f) { rgb(0x3FB27A); pill(0f, -0.2f, 0f, 0f, 1.7f * k, 0f, 0.34f * k, 0.30f * k, 12); path(floatArrayOf(0.2f * k, 0.8f * k, 0f, 0.17f * k, 0.62f * k, 0.85f * k, 0f, 0.17f * k, 0.72f * k, 1.35f * k, 0f, 0.15f * k), 9); path(floatArrayOf(-0.2f * k, 0.55f * k, 0f, 0.15f * k, -0.56f * k, 0.6f * k, 0f, 0.15f * k, -0.62f * k, 1.0f * k, 0f, 0.13f * k), 9); rgb(0xFF6FA8); for (i in 0..4) { val a = i * 1.2566f; ball(cos(a) * 0.14f * k, 2.02f * k, sin(a) * 0.14f * k, 0.12f * k, 0.07f * k, 0.12f * k, 5, 8) } } }

    private fun MB.balloon(k: Int) {
        val c = candy[k % 6]; val c2 = if (k % 2 == 0) 0xFFFFFF else 0xFFE27A; val ys = FloatArray(17); val rs = FloatArray(17)
        for (i in 0..16) { val t = i / 16f; ys[i] = 1.6f + t * 5.2f; rs[i] = (if (t < 0.45f) 0.42f + 2.05f * sin(t / 0.45f * 1.5708f) else 2.47f * cos((t - 0.45f) / 0.55f * 1.5708f)).coerceAtLeast(0f) }
        gloss(0.55f) { lathe(ys, rs, 40, { u, _ -> 1f + 0.025f * abs(sin(u * PI.toFloat() * 10f)) }, { u, v -> if (v in 0.44f..0.56f) rgb(0xFFC93A) else rgb(if ((u * 10f).toInt() % 2 == 0) c else c2, 0.7f + 0.3f * v) }) }
        gloss(0.3f) { rgb(0xB9824E); rbox(0f, 0.32f, 0f, 0.42f, 0.32f, 0.42f, 0.12f); rgb(0x8A5A34); push(); translate(0f, 0.64f, 0f); torus(0f, 0f, 0f, 0.40f, 0.07f, 1f, 18, 6); pop(); rgb(0xF3E6D0); for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) tube(sx * 0.32f, 0.6f, sz * 0.32f, sx * 0.30f, 1.7f, sz * 0.30f, 0.02f, 0.02f, 5) }
    }

    companion object {
        fun mix(a: Int, b: Int, k0: Float): Int { val k = k0.coerceIn(0f, 1f); fun c(s: Int) = (((a shr s) and 255) * (1f - k) + ((b shr s) and 255) * k + 0.5f).toInt() shl s
            return c(16) or c(8) or c(0) }
        fun hsv(h0: Float, s: Float, v: Float): Int { val h = ((h0 % 360f) + 360f) % 360f / 60f; fun ch(o: Float): Int { val k = (o + h) % 6f; return ((v - v * s * min(k, min(4f - k, 1f)).coerceAtLeast(0f)) * 255f + 0.5f).toInt() }; return (ch(5f) shl 16) or (ch(3f) shl 8) or ch(1f) }
    }

    // en dernier : tout ce qui précède doit déjà exister
    init { road = ribbon(); edges(); fine(0.75f) { scenery() } }
}
