package com.goodbrainrot.app.ui.island

import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.mixf
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.mascot.MascotGeo
import com.goodbrainrot.app.ui.mascot.MascotMesh
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// Les têtes du dinosaure et du boa, aux formes de leurs jeux (RunDino, BoaHead),
// modelées en gros grain : sur l'île, elles tiennent dans deux centimètres.
// ===========================================================================
internal object IslandHeads {
    private fun blend(a: Float, b: Float, k: Float): Float { val h = max(k - abs(a - b), 0f) / k; return min(a, b) - h * h * k * 0.25f }
    private fun egg(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float): Float { val a = x / rx; val b = y / ry; val c = z / rz; val k = sqrt(a * a + b * b + c * c); val g = sqrt(a * a / (rx * rx) + b * b / (ry * ry) + c * c / (rz * rz)); return if (g < 1e-5f) -min(rx, min(ry, rz)) else k * (k - 1f) / g }
    /** Un membre : de A (rayon r0) à B (rayon r1). */
    private fun limb(x: Float, y: Float, z: Float, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r0: Float, r1: Float): Float {
        val dx = bx - ax; val dy = by - ay; val dz = bz - az; val t = (((x - ax) * dx + (y - ay) * dy + (z - az) * dz) / (dx * dx + dy * dy + dz * dz)).coerceIn(0f, 1f)
        val ex = x - ax - dx * t; val ey = y - ay - dy * t; val ez = z - az - dz * t; return sqrt(ex * ex + ey * ey + ez * ez) - r0 - (r1 - r0) * t
    }
    /** Ajoute un modelage à [b] ; [color] règle la couleur d'un point : place, normale, creux. */
    private fun add(b: IB, m: MascotMesh, color: (Float, Float, Float, Float, Float) -> Unit) {
        val s = MascotMesh.STRIDE; val first = b.nv; val v = m.v
        for (i in 0 until m.vertices) { val o = i * s; color(v[o], v[o + 1], v[o + 2], v[o + 4], v[o + 6]); b.vtx(v[o], v[o + 1], v[o + 2], v[o + 3], v[o + 4], v[o + 5]) }
        for (i in m.idx.indices step 3) b.tri(first + (m.idx[i].toInt() and 0xFFFF), first + (m.idx[i + 1].toInt() and 0xFFFF), first + (m.idx[i + 2].toInt() and 0xFFFF)); b.ao = 1f
    }

    // ------------------------------------------------------------------ le dinosaure : repère du jeu, ramené à la charnière de la mâchoire
    const val DY = 4.0f; const val DZ = 2.75f
    /** L'œil : écart, hauteur, avancée (repère de la tête). */
    val EYE = floatArrayOf(0.400f, 4.47f - DY, 3.24f - DZ)
    private val skull = object : MascotGeo.Solid { override fun d(x: Float, y: Float, z: Float): Float {
        val ax = abs(x); val gy = y + DY; val gz = z + DZ
        var d = limb(ax, gy, gz, 0f, 3.55f, 1.0f, 0f, 4.14f, 2.38f, 0.52f, 0.53f); d = blend(d, egg(ax, gy - 4.30f, gz - 2.62f, 0.54f, 0.48f, 0.66f), 0.22f)
        d = blend(d, limb(ax, gy, gz, 0f, 4.50f, 2.90f, 0f, 4.32f, 4.28f, 0.24f, 0.20f), 0.16f); d = blend(d, egg(ax, gy - 4.18f, gz - 4.46f, 0.27f, 0.245f, 0.28f), 0.16f); d = blend(d, limb(ax, gy, gz, 0.27f, 4.17f, 2.95f, 0.15f, 4.12f, 4.36f, 0.25f, 0.20f), 0.12f)
        d = blend(d, egg(ax - 0.40f, gy - 4.05f, gz - 2.62f, 0.24f, 0.46f, 0.40f), 0.12f)
        // l'arcade : une poutre d'os qui descend vers le nez et jette l'œil dans l'ombre
        d = blend(d, limb(ax, gy, gz, 0.40f, 4.62f, 2.62f, 0.44f, 4.66f, 3.18f, 0.14f, 0.15f), 0.08f); d = blend(d, limb(ax, gy, gz, 0.44f, 4.66f, 3.18f, 0.22f, 4.50f, 3.66f, 0.15f, 0.10f), 0.07f)
        return max(d, -(egg(ax - 0.47f, gy - 4.45f, gz - 3.32f, 0.17f, 0.11f, 0.19f)))
    } }
    private val chin = object : MascotGeo.Solid { override fun d(x: Float, y: Float, z: Float): Float {
        val ax = abs(x); val gy = y + DY; val gz = z + DZ
        var d = limb(ax, gy, gz, 0.40f, 3.86f, 2.62f, 0.14f, 3.66f, 4.12f, 0.23f, 0.15f); d = blend(d, limb(ax, gy, gz, 0f, 3.66f, 2.80f, 0f, 3.60f, 4.05f, 0.30f, 0.18f), 0.12f); d = blend(d, egg(ax, gy - 3.66f, gz - 4.22f, 0.22f, 0.155f, 0.24f), 0.10f)
        return max(d, gy - 3.86f - 0.04f * (gz - 3f))
    } }
    /** La tête (ou la mâchoire du bas), tournée vers +z, la charnière à l'origine. Le fond reste dans le noir de la galerie. */
    fun dino(jaw: Boolean): IMesh = IB().run {
        contact = false; mat(fuzz = 0.30f); val m = if (jaw) MascotGeo.mesh(chin, -0.75f, -0.75f, -0.45f, 0.75f, 0.1f, 1.85f, 0.088f) else MascotGeo.mesh(skull, -0.80f, -1.1f, -1.6f, 0.80f, 0.95f, 2.10f, 0.088f)
        add(this, m) { x, y, z, ny, deep -> val n = SN.fbm(x * 3f + 4f, y * 3f + z * 3.4f, 3, 420); val top = sstep(-0.25f, 0.55f, ny + (n - 0.5f) * 0.9f); val flesh = if (jaw) sstep(0.75f, 0.92f, ny) else 0f; val far = mixf(0.30f, 1f, sstep(-0.35f, 0.75f, z)); val k = (0.55f + 0.45f * deep) * far * (0.82f + 0.36f * n)
            cr = mixf(mixf(0.50f, 0.300f, top), 0.46f, flesh) * k; cg = mixf(mixf(0.45f, 0.300f, top), 0.17f, flesh) * k; cb = mixf(mixf(0.29f, 0.165f, top), 0.17f, flesh) * k; ao = 1f }
        fun fang(x: Float, y: Float, z: Float, l: Float, r: Float) { hex(0xD9CBA4); tube(x, y, z, x * 1.03f, y - l * 0.6f, z + 0.03f, r, r * 0.66f, 6, false); tube(x * 1.03f, y - l * 0.6f, z + 0.03f, x * 1.02f, y - l, z, r * 0.66f, r * 0.06f, 6, false) }
        for (g in -1..1 step 2) if (jaw) for (i in 0..4) { val t = i / 4f; fang(g * mixf(0.38f, 0.17f, t), -0.20f, mixf(0.45f, 1.52f, t), -(if (i % 2 == 0) 0.21f else 0.13f), 0.050f) }
        else {
            for (i in 0..5) { val t = i / 5f; fang(g * mixf(0.43f, 0.25f, t), 0.03f, mixf(0.42f, 1.68f, t), if (i == 5 || i == 2) 0.32f else 0.18f, if (i == 5 || i == 2) 0.068f else 0.050f) }; fang(g * 0.10f, 0.03f, 1.90f, 0.24f, 0.058f)
            // l'œil : petit, enfoncé, jaune, fendu, sous une paupière qui penche vers le nez
            hex(0xF0A226); paint = IslandModel.GLASS; sphere(g * EYE[0], EYE[1], EYE[2], 0.130f, 10, 14); paint = 0f; hex(0x120C08); push(); translate(g * (EYE[0] + 0.045f), EYE[1] + 0.012f, EYE[2] + 0.105f); rotate(g * 26f, 0f, 1f, 0f); blob(0f, 0f, 0f, 0.022f, 0.075f, 0.030f, 0, 0f, 6, 7); pop()
            hex(0x15100A); blob(g * 0.13f, 0.33f, 1.88f, 0.050f, 0.032f, 0.045f, 0, 0f, 6, 8)
            // cornes de l'arcade, écailles du nez, crête
            hex(0x3E3524); tube(g * 0.45f, 0.72f, 0.24f, g * 0.55f, 0.90f, -0.04f, 0.085f, 0.008f, 6, false); tube(g * 0.44f, 0.66f, -0.04f, g * 0.55f, 0.78f, -0.28f, 0.07f, 0.008f, 6, false); for (i in 0..3) tube(g * 0.13f, 0.58f - 0.052f * i, 0.72f + 0.20f * i, g * 0.14f, 0.70f - 0.056f * i, 0.63f + 0.20f * i, 0.055f, 0.006f, 5, false)
        }
        build()
    }

    // ------------------------------------------------------------------ le boa : le crâne plat, le museau long, les yeux posés sur les côtés
    const val BK = 0.262f
    private val adder = object : MascotGeo.Solid { override fun d(x: Float, y: Float, z: Float): Float {
        val ly = y / (if (y < 0f) 0.80f else 0.96f); val lx = x / 1.05f; val neck = max((sqrt(lx * lx + ly * ly) - 0.45f) * 0.9f, max(z - 0.05f, -z - 0.75f))
        var d = blend(neck, egg(x, y - 0.02f, z - 0.22f, 0.600f, 0.425f, 0.74f), 0.36f); d = blend(d, egg(x, y + 0.005f, z - 0.62f, 0.430f, 0.310f, 0.56f), 0.22f); return blend(d, egg(abs(x) - 0.30f, y - 0.255f, z - 0.33f, 0.235f, 0.20f, 0.27f), 0.12f)
    } }
    fun boa(scale: FloatArray): IMesh = IB().run {
        contact = false; mat(fuzz = 0.10f); push(); scale(BK)
        add(this, MascotGeo.mesh(adder, -0.80f, -0.60f, -0.90f, 0.80f, 0.75f, 1.35f, 0.082f)) { x, y, z, ny, deep -> val n = SN.fbm(x * 5f, z * 5f + y, 2, 431); val lip = 1f - 0.45f * sstep(0.045f, 0.0f, abs(y + 0.10f)) * sstep(0.12f, 0.3f, z); val k = (0.62f + 0.38f * deep) * (0.88f + 0.24f * n) * lip * mixf(0.75f, 1f, sstep(-0.7f, 0.1f, ny)); cr = scale[0] * k; cg = scale[1] * k; cb = scale[2] * k; ao = 1f }
        for (g in -1..1 step 2) {
            hex(0xFFF9EC); sphere(g * 0.350f, 0.355f, 0.36f, 0.178f, 11, 16); hex(0x17110D); push(); translate(g * 0.350f, 0.355f, 0.36f); rotate(g * 30f, 0f, 1f, 0f); rotate(-42f, 1f, 0f, 0f); blob(0f, 0f, 0.128f, 0.098f, 0.098f, 0.062f, 0, 0f, 8, 12); hex(0xFFFFFF); sphere(-0.030f, 0.040f, 0.186f, 0.022f, 5, 6); pop()
            // la paupière : une calotte orange, derrière et au-dessus
            col(scale[0] * 0.92f, scale[1] * 0.92f, scale[2] * 0.92f); push(); translate(g * 0.350f, 0.355f, 0.36f); rotate(-68f, 1f, 0f, 0f); lathe(floatArrayOf(0.02f, 0.085f, 0.145f, 0.183f, 0.196f), floatArrayOf(0.196f, 0.176f, 0.132f, 0.070f, 0f), 14); pop()
            hex(0x3A160A); sphere(g * 0.13f, 0.20f, 1.03f, 0.034f, 5, 7)
        }
        pop(); build()
    }
}
