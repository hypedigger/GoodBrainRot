package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.LabRoom
import com.goodbrainrot.app.ui.lab.Mat
import com.goodbrainrot.app.ui.lab.Mesh
import com.goodbrainrot.app.ui.lab.Shaper
import com.goodbrainrot.app.ui.lab.blend
import com.goodbrainrot.app.ui.lab.cs
import com.goodbrainrot.app.ui.lab.fbm
import com.goodbrainrot.app.ui.lab.noise
import com.goodbrainrot.app.ui.lab.rnd
import com.goodbrainrot.app.ui.lab.shape
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.reflect.KProperty

/** Un maillage façonné à la première demande, et rendu quand on quitte l'affaire ([Shelf.clear]) : dix affaires ne tiennent pas toutes en mémoire. */
internal class Piece<T : Any>(private val make: () -> T) {
    @Volatile private var it: T? = null
    operator fun getValue(o: Any?, p: KProperty<*>): T = it ?: synchronized(this) { it ?: make().also { v -> it = v; Shelf.keep(this) } }
    fun drop() { it = null }
}
internal object Shelf {
    private val on = ArrayList<Piece<*>>()
    fun keep(p: Piece<*>) { synchronized(on) { on += p } }
    fun clear() { synchronized(on) { for (p in on) p.drop(); on.clear() }; Relief.clear() }
    fun mesh(f: Shaper.() -> Unit) = Piece { shape(f) }
}

/** Où se passe une affaire : le lointain, le sol, la lumière. */
internal enum class Decor { GARDEN, SNOW, WELL, STREET, POND, OAK, HALL, LIBRARY;
    /** Au grand air, une paroi de maison a sa place ; dedans, c'est une boiserie. */
    val inside get() = this == HALL || this == LIBRARY
    fun room(): LabRoom = when (this) { LIBRARY -> LabRoom(); HALL -> HallRoom(); else -> GardenRoom(this) }
    /** La couleur du soleil, ou de la grande lampe. */
    val key: Int get() = when (this) { SNOW -> 0xFFE9D2; WELL -> 0xD9C4C0; STREET -> 0xFFE2BC; HALL -> 0xFFE6C6; LIBRARY -> 0xFFCF94; else -> 0xFFD9A6 }
    val sun: Float get() = when (this) { SNOW -> 1.90f; HALL -> 1.55f; WELL -> 1.75f; STREET -> 2.5f; LIBRARY -> 2.0f; else -> 2.35f }
}

/** Un grand jardin d'hiver : colonnes claires, hautes fenêtres, plantes. */
internal class HallRoom : LabRoom(false) {
    override val blur = 0.024f; override val lift = 1.30f; override val cool = floatArrayOf(0.84f, 1.0f, 1.30f)
    init {
        lamp(-4.5f, 7f, -5.0f, 0.020f, 1.0f, 0.78f, 0.52f); lamp(5.0f, 7f, -4.5f, 0.022f, 0.8f, 0.64f, 0.46f); lamp(0f, 9f, 5f, 0.012f, 0.7f, 0.58f, 0.46f); lamp(9f, 6f, 6f, 0.014f, 0.5f, 0.7f, 1.0f); lamp(-10f, 5f, 3f, 0.014f, 1.1f, 0.8f, 0.55f)
        add(shape { look(0xC8B391, Mat.CLAY, 0.9f, tile = 0.25f); keep { move(0f, 5f, -9f); box(26f, 14f, 0.2f, 0.02f, 1) }; for (s in intArrayOf(-1, 1)) keep { move(s * 11.5f, 5f, 1f); box(0.2f, 14f, 22f, 0.02f, 1) }; keep { move(0f, 5f, 12f); box(26f, 14f, 0.2f, 0.02f, 1) }; look(0xB09A80, Mat.ROCK, 0.7f, tile = 0.2f); keep { move(0f, -1.6f, 0f); box(26f, 0.2f, 26f, 0.02f, 1) }; look(0xE6DAC4, Mat.CLAY, 0.9f, tile = 0.2f); keep { move(0f, 11.5f, 0f); box(26f, 0.2f, 26f, 0.02f, 1) } })
        add(shape { look(0xE4D8C2, Mat.ROCK, 0.7f, tile = 0.4f); for (k in 0..5) keep { move(-9f + k * 3.6f, -1.5f, -7.6f); lathe(0.62f, 0f, 0.62f, 0.25f, 0.42f, 0.45f, 0.36f, 5.4f, 0.55f, 5.8f, 0.66f, 6.1f, 0.66f, 6.4f, seg = 24) { a, y -> if (y in 0.5f..5.6f) 0.96f + 0.05f * sn(a * 12f) else 1f } } ; keep { move(0f, 5.2f, -7.6f); box(22f, 0.5f, 1.2f, 0.05f, 1) } })
        // les hautes fenêtres, claires
        add(shape { look(0xFFFFFF, Mat.DUST, 0.6f); for (k in 0..4) keep { move(-7.2f + k * 3.6f, 1.5f, -8.8f); box(1.9f, 4.6f, 0.05f, 0.02f, 1) } }, 0xFFE3B4, 1.05f)
        add(shape { look(0xFFFFFF, Mat.DUST, 0.6f); keep { move(-5f, 7f, 11.8f); box(7f, 4f, 0.05f, 0.01f, 1) }; keep { move(11.3f, 3f, 0f); box(0.05f, 4f, 6f, 0.01f, 1) } }, 0xDDE8F5, 0.9f)
        add(shape { look(0x7A6248, Mat.WOOD, 0.7f, tile = 0.3f); for (k in 0..4) for (q in 0..3) keep { move(-7.2f + k * 3.6f, -0.2f + q * 1.15f, -8.7f); box(1.95f, 0.09f, 0.08f, 0.02f, 1) }; for (k in 0..4) keep { move(-7.2f + k * 3.6f, 1.5f, -8.7f); box(0.09f, 4.6f, 0.08f, 0.02f, 1) } })
        add(shape { for (i in 0 until 26) { val x = -8.6f + 17f * rnd(i, 1); look(blend(0x3F6A34, 0x8FA048, rnd(i, 2)), Mat.MOSS, 0.9f, tile = 0.4f); keep { move(x, -0.9f + 1.5f * rnd(i, 3), -6.5f + rnd(i, 4)); val q = 0.45f + 0.55f * rnd(i, 5); ball(q, q * 1.1f, q, 12) { a, b, c -> 0.85f + 0.3f * noise(a * 3f + c * 2f, b * 3f, i) } } } })
    }
}

/** Ce qui se pose au sol selon le décor : la terre du jardin, la neige, le marbre, le parquet, les planches de la cabane. */
internal object Land {
    private fun Shaper.ice(c: Int = 0xEDF1F6) = look(c, Mat.DUST, 0.92f, bump = 0.8f, tile = 0.7f)
    fun drift(x: Float, z: Float): Float { val r = sqrt(x * x + z * z); return 0.09f * (fbm(x * 0.55f, z * 0.55f, 3, 11) - 0.45f) + 0.006f * max(0f, r - 4f) * max(0f, r - 4f) }
    val snow by Shelf.mesh { ice(); paint = { x, _, z -> blend(0xF3F2F0, 0xBCCBE2, 0.55f * noise(x * 0.9f, z * 0.9f, 2) + 0.25f * noise(x * 4f, z * 4f, 5)) }; sheet(110, 76) { u, v, o -> val x = (u - 0.5f) * 30f; val z = 11f - v * 17.5f; o[0] = x; o[2] = z; o[1] = drift(x, z); o[3] = x; o[4] = z } }
    /** Un petit sapin chargé de neige. */
    val fir by Shelf.mesh { look(0x5A4030, Mat.WOOD, 0.85f, bump = 0.8f, tile = 0.7f); lathe(0.10f, -0.05f, 0.075f, 0.5f, 0f, 0.6f, seg = 12); for (k in 0..4) { val r = 0.62f - k * 0.115f; val y = 0.24f + k * 0.30f; look(0x47683E, Mat.MOSS, 0.95f, bump = 0.8f, tile = 1.2f); paint = { x, h, z -> val a = kotlin.math.atan2(x, z); blend(blend(0x355532, 0x6A8A5A, rnd(k, 3)), 0xF3F5F8, ss(0.035f, 0.075f, h - 0.045f * sn(a * 7f + k * 2f) - 0.03f * sn(a * 3f + k))) }; keep { move(0f, y, 0f); lathe(0f, 0.02f, r * 0.80f, -0.06f, r, -0.10f, r * 0.97f, -0.04f, r * 0.88f, 0.01f, r * 0.78f, 0.06f, r * 0.68f, 0.11f, r * 0.45f, 0.24f, r * 0.2f, 0.37f, 0f, 0.46f, seg = 60) { a, h -> 1f + (if (h < 0.1f) 0.09f else 0.03f) * sn(a * 9f + k) + 0.05f * sn(a * 4f + k * 2f) } } } }
    val mound by Shelf.mesh { ice(); ball(0.42f, 0.16f, 0.34f, 22) { x, y, z -> 0.90f + 0.2f * noise(x * 2f + 3f, z * 2f + y, 4) } }
    /** Un carrelage de marbre à deux tons, joints fins. */
    val marble by Shelf.mesh { for (i in -8..8) for (j in -8..5) { val k = i * 31 + j; look(if ((i + j) and 1 == 0) blend(0xE9E0D0, 0xDCCFBA, rnd(k, 1)) else blend(0xA79A86, 0x94866F, rnd(k, 1)), Mat.ROCK, 0.34f, bump = 0.12f, tile = 0.5f); keep { move(i * 1.1f, -0.05f, 0.4f + j * 1.1f); box(1.09f, 0.10f, 1.09f, 0.012f, 1) } } }
    /** Une plante verte dans son pot. */
    val plant by Shelf.mesh { look(0xB0683F, Mat.CLAY, 0.85f, bump = 0.5f, tile = 0.8f); lathe(0f, 0f, 0.24f, 0f, 0.33f, 0.42f, 0.37f, 0.44f, 0.37f, 0.54f, 0.32f, 0.54f, 0.31f, 0.46f, 0f, 0.44f, seg = 36); for (k in 0 until 17) { val a = k * 2.4f; val h = 0.75f + 0.65f * rnd(k, 2); val l = 0.35f + 0.45f * rnd(k, 3); val w = 0.075f + 0.04f * rnd(k, 4); val c = blend(0x3E6B34, 0x8FA64C, rnd(k, 5)); for (side in intArrayOf(1, -1)) { look(c, Mat.FIBRE, 0.7f, bump = 0.5f, tile = 1f)
        sheet(4, 12) { u, v, o -> val b = (u - 0.5f) * 2f * side; val ww = w * sn(PIF * (0.06f + 0.94f * v)).coerceAtLeast(0f); val out = l * v * v; val y = 0.45f + h * (v - 0.42f * v * v * v); o[0] = sn(a) * out + cs(a) * ww * b; o[1] = y + 0.05f * abs(b) + side * 0.002f; o[2] = cs(a) * out - sn(a) * ww * b; o[3] = u * 0.3f; o[4] = v } } } }
    val parquet by Shelf.mesh { for (j in 0..22) for (i in -5..4) { val k = j * 17 + i; look(blend(0x8A5A36, 0xAA7647, rnd(k, 1)), Mat.WOOD, 0.46f, bump = 0.5f, tile = 0.5f); keep { move(i * 2.0f + (j % 2) * 1.0f + 0.5f, -0.05f, 6.2f - j * 0.46f); box(1.985f, 0.10f, 0.45f, 0.010f, 1) } } }
    val rug by Shelf.mesh { look(0x8E3B34, Mat.FIBRE, 0.96f, bump = 1f, tile = 1.2f); paint = { x, _, z -> val r = sqrt(x * x + z * z); if (r > 2.36f) 0xD8B46A else if (r > 2.10f) 0x7A2F30 else if (r > 1.98f) 0xD8B46A else if (r in 1.05f..1.12f) 0xC99B55 else blend(0x9A4239, 0x7E3532, 0.5f + 0.5f * sn(kotlin.math.atan2(x, z) * 12f) * ss(0.3f, 1f, r)) }; sheet(120, 40) { u, v, o -> val a = -u * 2 * PIF; val r = 2.5f * v; o[0] = sn(a) * r; o[1] = 0.012f + 0.014f * ss(1f, 0.97f, v); o[2] = cs(a) * r; o[3] = o[0]; o[4] = o[2] } }
    /** Une pile de livres. */
    val pile by Shelf.mesh { val c = intArrayOf(0x7C2F2A, 0x2F5264, 0xB98A3C, 0x47633E, 0x6B4560); var y = 0f; for (k in 0..4) { val h = 0.10f + 0.07f * rnd(k, 1); val w = 0.62f - 0.05f * k + 0.05f * rnd(k, 2); keep { move(0.03f * (rnd(k, 3) - 0.5f), y + h / 2, 0f); rotY(0.7f * (rnd(k, 4) - 0.5f)); book(w, h, w * 0.72f, c[k]) }; y += h } }
    /** Un livre fermé, à plat, le dos vers +z. */
    fun Shaper.book(w: Float, h: Float, d: Float, c: Int) { look(0xEFE3C6, Mat.FIBRE, 0.9f, bump = 0.6f, tile = 1.5f); box(w * 0.94f, h * 0.76f, d * 0.92f, 0.01f, 1); look(c, Mat.FIBRE, 0.72f, bump = 0.6f, tile = 1.1f); for (s in intArrayOf(-1, 1)) keep { move(0f, s * h * 0.43f, 0f); box(w, h * 0.13f, d, 0.008f, 1) }; keep { move(0f, 0f, d / 2); box(w, h * 0.98f, h * 0.18f, 0.02f, 2) }; look(0xC9A052, Mat.STEEL, 0.4f, 1f, 0.2f, 1f); for (s in intArrayOf(-1, 1)) keep { move(s * w * 0.32f, 0f, d / 2 + h * 0.06f); box(0.022f, h * 0.99f, h * 0.10f, 0.006f, 1) } }
    /** Le plancher de la cabane, dans les branches. */
    val deck by Shelf.mesh { for (j in 0..18) { look(blend(0x86613F, 0xA98055, rnd(j, 1)), Mat.WOOD, 0.8f, bump = 0.9f, tile = 0.5f); keep { move(0.12f * (rnd(j, 2) - 0.5f), -0.07f + 0.012f * rnd(j, 3), 6.0f - j * 0.62f); box(15f, 0.13f, 0.60f, 0.03f, 2) } } }
    val leaves by Shelf.mesh { for (k in 0 until 7) { val a = rnd(k, 1) * 6.28f; val r = 0.30f * rnd(k, 2); look(blend(0xC98A38, 0x7D8B3A, rnd(k, 3)), Mat.FIBRE, 0.85f, bump = 0.4f, tile = 1f); keep { move(sn(a) * r, 0.012f + 0.004f * k, cs(a) * r); rotY(a * 2f); rotX(0.1f); ball(0.055f, 0.006f, 0.105f, 14) { x, _, z -> 1f + 0.22f * cs(kotlin.math.atan2(x, z) * 7f) } } } }
    /** Le gros feuillage derrière la cabane. */
    val bough by Shelf.mesh { for (k in 0 until 24) { val x = -5.2f + 10.4f * (k / 23f); val h = 1.2f + 3.4f * rnd(k, 41); val r = 0.75f + 0.4f * rnd(k, 42); look(0x4E6E30, Mat.MOSS, 0.97f, bump = 1.2f, tile = 0.9f); paint = { px, py, pz -> blend(blend(0x3B5A22, 0x7C9440, noise(px * 5f + k, py * 5f, 3)), 0xC9B45C, ss(0.1f, 0.9f, py) * 0.5f + 0f * pz) }; keep { move(x, h, -5.6f - 1.0f * rnd(k, 43)); ball(r, r * 0.9f, r * 0.8f, 26) { u, v, w -> 0.90f + 0.18f * noise(u * 4f + k, v * 4f + w * 2f, 5) } } } }
    /** Le pavé arrondi de la rue. */
    val cobble by Shelf.mesh { for (j in 0 until 6) for (i in 0 until 20) { val k = j * 23 + i; look(blend(0xA89A84, 0x7E7364, rnd(k, 5)), Mat.ROCK, 0.85f, bump = 0.9f, tile = 0.9f); val q = 0.95f + 0.15f * rnd(k, 3); keep { move(-4.4f + i * 0.45f + (j % 2) * 0.22f + 0.05f * rnd(k, 1), 0f, 1.0f - j * 0.40f + 0.05f * rnd(k, 2)); rotY(rnd(k, 4) * 0.5f); ball(0.21f * q, 0.085f * q, 0.18f * q, 11) { x, y, z -> 0.92f + 0.14f * noise(x * 2f + 2f + k, z * 2f + y, 7) } } } }
    val earth by Shelf.mesh { look(0x8A7657, Mat.ROCK, 0.95f, bump = 0.8f, tile = 0.7f); paint = { x, _, z -> blend(0x7A6A50, 0xA08D6C, noise(x * 1.5f, z * 1.5f, 3)) }; sheet(30, 20) { u, v, o -> val x = (u - 0.5f) * 30f; val z = 11f - v * 17.5f; o[0] = x; o[2] = z; o[1] = 0f; o[3] = x; o[4] = z } }
    val reed by Shelf.mesh { for (k in 0 until 9) { val a = rnd(k, 1) * 6.28f; val r = 0.16f * rnd(k, 2); val h = 0.8f + 0.6f * rnd(k, 3); val l = 0.12f * (rnd(k, 4) - 0.3f); look(blend(0x5E7A34, 0x9AA452, rnd(k, 5)), Mat.FIBRE, 0.85f, bump = 0.3f, tile = 1f); tube(floatArrayOf(sn(a) * r, 0f, cs(a) * r, sn(a) * (r + l * 0.3f), h * 0.5f, cs(a) * (r + l * 0.3f), sn(a) * (r + l), h, cs(a) * (r + l)), 6, 10) { 0.014f * (1.15f - it) }; if (k % 3 == 0) { look(0x6E4628, Mat.FIBRE, 0.95f, bump = 1f, tile = 2f); keep { move(sn(a) * (r + l * 0.8f), h * 0.90f, cs(a) * (r + l * 0.8f)); ball(0.036f, 0.14f, 0.036f, 14) } } } }
    /** La nappe d'eau, à plat ; [pad] : un nénuphar. */
    val water by Shelf.mesh { look(0x4E8288, Mat.DUST, 0.14f, bump = 0.45f, tile = 0.35f); paint = { x, _, z -> blend(0x1D4650, 0x628A7C, ss(0.4f, 1.0f, sqrt(x * x + z * z) + 0.16f * noise(x * 6f, z * 6f, 3))) }; sheet(72, 20) { u, v, o -> val a = -u * 2 * PIF; val r = v * (0.94f + 0.08f * noise(sn(a) * 2f + 3f, cs(a) * 2f, 5)); o[0] = sn(a) * r; o[1] = 0f; o[2] = cs(a) * r; o[3] = o[0] * 4f; o[4] = o[2] * 4f } }
    val pad by Shelf.mesh { look(0x6E9440, Mat.FIBRE, 0.62f, bump = 0.4f, tile = 0.8f); paint = { x, _, z -> val a = kotlin.math.atan2(x, z); val r = sqrt(x * x + z * z); blend(blend(0x587F38, 0x90AC50, r / 0.5f), 0xB9C46E, 0.45f * ss(0.86f, 1f, abs(cs(a * 6f))) * ss(0.02f, 0.2f, r)) }
        sheet(64, 8) { u, v, o -> val a = 0.16f + u * (2 * PIF - 0.32f); val r = v * 0.5f * (1f + 0.02f * sn(a * 9f)); o[0] = sn(-a) * r; o[1] = 0.022f + 0.035f * ss(0.75f, 1f, v); o[2] = -cs(a) * r; o[3] = o[0]; o[4] = o[2] } }

    fun draw(st: TrailStage, d: Decor, free: (Float, Float) -> Boolean) {
        fun spots(n: Int, k: Int, put: (Int, Float, Float) -> Unit) { for (i in 0 until n) { val x = -5.6f + 11.2f * rnd(i, 21 + k); val z = -5.2f + 9.4f * rnd(i, 22 + k); if (!free(x, z)) put(i, x, z) } }
        when (d) {
            Decor.GARDEN, Decor.WELL, Decor.POND -> { if (st.steep) st.put(Garden.hedge, 0f, 0f, 0f, tint = if (d == Decor.WELL) 0xC9D2DC else 0xFFFFFF, cast = 0f); st.grass(if (d == Decor.WELL) 0xC9D2DC else 0xFFFFFF, free); if (d == Decor.POND) for (i in 0 until 12) { val x = (if (i % 2 == 0) -1 else 1) * (2.9f + 2.2f * rnd(i, 61)); val z = -4.4f + 5.5f * rnd(i, 62); if (!free(x, z)) st.put(reed, x, 0f, z, 0.9f + 0.5f * rnd(i, 63), rnd(i, 64) * 6f, 0.04f * sn(st.time + i)) } }
            Decor.SNOW -> { st.put(snow, 0f, 0f, 0f, cast = 0f); spots(60, 0) { i, x, z -> val y = drift(x, z); if (i % 4 == 0) st.put(Garden.tuft, x, y - 0.06f, z, 0.6f + 0.4f * rnd(i, 23), rnd(i, 24) * 6f, tint = 0xE0C79C, cast = 0.5f) else if (i % 4 == 1) st.put(mound, x, y - 0.02f, z, 0.5f + 0.9f * rnd(i, 23), rnd(i, 24) * 6f, cast = 0.6f) }
                for (i in 0 until 9) { val x = -5.2f + 1.3f * i + 0.5f * rnd(i, 71); val z = -4.6f - 0.9f * rnd(i, 72); st.put(fir, x, drift(x, z) - 0.05f, z, 1.1f + 0.8f * rnd(i, 73), rnd(i, 74) * 6f, cast = 0.6f) } }
            Decor.STREET -> { st.put(earth, 0f, 0.01f, 0f, cast = 0f); for (j in 0 until 5) st.put(cobble, 0f, 0.005f, 6.6f - j * 2.40f, yaw = if (j % 2 == 0) 0f else PIF, cast = 0f) }
            Decor.OAK -> { st.put(deck, 0f, 0f, 0f, cast = 0f); st.put(bough, 0f, 0f, 0f, cast = 0f); if (st.steep || st.tall) st.put(bough, 0f, -2.2f, 1.6f, tint = 0xD8DCC8, cast = 0f); spots(26, 0) { i, x, z -> st.put(leaves, x, 0f, z, 0.9f + 0.6f * rnd(i, 23), rnd(i, 24) * 6f, cast = 0.5f) } }
            Decor.HALL -> { st.put(marble, 0f, 0f, 0f, cast = 0f); for (i in 0..5) { val x = (if (i % 2 == 0) -1 else 1) * (2.9f + 1.1f * (i / 2)); val z = -3.0f + 0.9f * (i / 2); if (!free(x, z)) st.put(plant, x, 0f, z, 1.25f + 0.2f * rnd(i, 1), i * 2f, cast = 0.7f) } }
            Decor.LIBRARY -> { st.put(parquet, 0f, 0f, 0f, cast = 0f); st.put(rug, 0f, 0f, 0.4f, 1.1f, cast = 0f); for (i in 0..7) { val x = (if (i % 2 == 0) -1 else 1) * (2.7f + 0.9f * (i / 2) + 0.4f * rnd(i, 1)); val z = -2.7f + 0.8f * (i / 2) * rnd(i, 2); if (!free(x, z)) st.put(pile, x, 0f, z, 1.0f + 0.4f * rnd(i, 3), rnd(i, 4) * 6f, cast = 0.7f) } }
        }
    }
}
