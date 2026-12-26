package com.goodbrainrot.app.ui.boa

import com.goodbrainrot.app.ui.broom.PIF
import com.goodbrainrot.app.ui.broom.cs
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.mascot.MascotGeo
import com.goodbrainrot.app.ui.mascot.MascotMesh
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * La tête du boa, sculptée d'un bloc avec le début du cou, puis fendue en deux mâchoires. Repère : z vers l'avant, y vers le haut,
 * l'échine à y = 0,45 ; le cou finit exactement comme commence le corps. Un sommet : place, normale, ombre des creux, mâchoire.
 */
internal object BoaHead {
    const val STRIDE = 32; const val BACK = 1.30f; const val R = 0.45f
    /** Les yeux : écart, hauteur, avancée, rayon. */
    val EYE = floatArrayOf(0.335f, 0.345f, 0.355f, 0.225f)
    @Volatile var mesh: ByteBuffer? = null; private set
    @Volatile var ix: ByteBuffer? = null; private set
    var ni = 0; private set
    var eye: ByteBuffer? = null; private set
    var eyeIx: ByteBuffer? = null; private set
    var ne = 0; private set

    private fun blend(a: Float, b: Float, k: Float): Float { val h = max(k - abs(a - b), 0f) / k; return min(a, b) - h * h * k * 0.25f }
    private fun egg(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float): Float { val a = x / rx; val b = y / ry; val c = z / rz; val k = sqrt(a * a + b * b + c * c); val g = sqrt(a * a / (rx * rx) + b * b / (ry * ry) + c * c / (rz * rz)); return if (g < 1e-5f) -min(rx, min(ry, rz)) else k * (k - 1f) / g }
    private fun whole(x: Float, y: Float, z: Float): Float {
        // le cou : la coupe du corps (1,05 de large ; 0,96 au-dessus, 0,80 dessous)
        val ly = y / (if (y < 0f) 0.80f else 0.96f); val lx = x / 1.05f; val neck = max((sqrt(lx * lx + ly * ly) - R) * 0.9f, z - 0.05f)
        val skull = egg(x, y - 0.02f, z - 0.22f, 0.600f, 0.425f, 0.74f); val snout = egg(x, y + 0.005f, z - 0.62f, 0.430f, 0.310f, 0.56f); var d = blend(neck, skull, 0.36f); d = blend(d, snout, 0.22f)
        val ax = abs(x); d = blend(d, egg(ax - 0.30f, y - 0.255f, z - 0.33f, 0.235f, 0.20f, 0.27f), 0.12f)   // l'arcade autour de l'œil
        return d
    }
    private fun jaw(up: Boolean): MascotMesh = MascotGeo.mesh(object : MascotGeo.Solid {
        // la fente de la bouche : devant z = 0,10 et sous y = -0,10, c'est la mâchoire du bas
        override fun d(x: Float, y: Float, z: Float): Float { val low = max(y + 0.10f, 0.10f - z); val room = egg(x, y + 0.10f, z - 0.62f, 0.33f, if (up) 0.13f else 0.085f, 0.46f); return max(max(max(whole(x, y, z), if (up) -low else low), -room), -z - BACK - 0.06f) }
    }, -0.75f, -0.55f, -BACK - 0.12f, 0.75f, 0.70f, 1.32f, 0.036f)

    @Synchronized fun build() {
        if (mesh != null) return; val a = jaw(true); val b = jaw(false); val s = MascotMesh.STRIDE; val na = a.v.size / s; val nb = b.v.size / s; val v = ByteBuffer.allocateDirect((na + nb) * STRIDE).order(ByteOrder.nativeOrder())
        for ((m, side) in listOf(a to 1f, b to -1f)) for (i in 0 until m.v.size / s) { val o = i * s; for (k in 0..5) v.putFloat(m.v[o + k]); val y = m.v[o + 1]; val under = ((y + 0.42f) / 0.45f).coerceIn(0f, 1f); v.putFloat((0.35f + 0.65f * m.v[o + 6]) * (0.45f + 0.55f * under)); v.putFloat(side) }
        val x = ByteBuffer.allocateDirect((a.idx.size + b.idx.size) * 4).order(ByteOrder.nativeOrder()); for (i in a.idx) x.putInt(i.toInt() and 0xFFFF); for (i in b.idx) x.putInt(na + (i.toInt() and 0xFFFF)); ni = a.idx.size + b.idx.size; v.position(0); x.position(0); ix = x
        val u = 28; val w = 18; val e = ByteBuffer.allocateDirect((u + 1) * (w + 1) * 12).order(ByteOrder.nativeOrder()); val q = ByteBuffer.allocateDirect(u * w * 24).order(ByteOrder.nativeOrder())
        for (j in 0..w) for (i in 0..u) { val p = PIF * j / w; val t = 2f * PIF * i / u; e.putFloat(sn(p) * cs(t)).putFloat(cs(p)).putFloat(sn(p) * sn(t)) }
        for (j in 0 until w) for (i in 0 until u) { val k = j * (u + 1) + i; q.putInt(k).putInt(k + 1).putInt(k + u + 1).putInt(k + 1).putInt(k + u + 2).putInt(k + u + 1) }; ne = u * w * 6; e.position(0); q.position(0); eye = e; eyeIx = q; mesh = v
    }
}
