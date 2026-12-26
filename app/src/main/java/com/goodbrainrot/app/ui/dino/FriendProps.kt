package com.goodbrainrot.app.ui.dino

import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.mat
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Les objets des tours : tas de feuilles, feuille, baquet, eau, mousse, nuage, point rouge ; et la main qui caresse. */
internal class FriendProps {
    val heap: SMesh; val leaf: List<SMesh>; val tub: SMesh; val water: SMesh; val suds: SMesh; val foam: SMesh; val cloud: SMesh; val drop: SMesh; val hand: SMesh

    init {
        val b = MB(); val r = java.util.Random(9)
        val autumn = listOf(rgb(0xE8873F), rgb(0xF4BE4C), rgb(0xCC5A34), rgb(0xE2AC48), rgb(0xB98544), rgb(0xF09C5E))
        fun blade(c: FloatArray, len: Float) { val d = autumn[2]; b.paintMix(c, d, 0.18f * r.nextFloat(), 0.86f + 0.14f * r.nextFloat()); b.leaf(len, len * 0.40f, 0.22f, 0.30f) }
        // ---- le tas : un dôme de feuilles couchées, les unes sur les autres
        b.mat(0.05f) {
            b.paint(rgb(0x8A5A2E), 0.8f); b.pebble(0f, 0.02f, 0f, 0.42f, 0.30f, 0.38f, 12, 24, 2f)
            for (i in 0 until 230) { val u = (i + 0.5f) / 230f; val a = i * 2.39996f; val h = 1f - u; val q = sqrt(1f - h * h) * (1f + 0.10f * (r.nextFloat() - 0.5f)); val x = cos(a) * q * 0.47f; val z = sin(a) * q * 0.42f; val y = 0.030f + 0.315f * h
                b.push(); b.translate(x, y, z); b.rotate(-a * 180f / PI.toFloat() + 90f + (r.nextFloat() - 0.5f) * 220f, 0f, 1f, 0f); b.rotate(86f - 34f * u * u + (r.nextFloat() - 0.5f) * 40f, 1f, 0f, 0f); b.rotate((r.nextFloat() - 0.5f) * 50f, 0f, 1f, 0f); b.translate(0f, -0.09f, 0f); blade(autumn[r.nextInt(autumn.size)], 0.17f + 0.06f * r.nextFloat()); b.pop() }
        }
        heap = b.build(); b.clear()
        leaf = autumn.take(4).map { c -> b.mat(0.05f) { b.translate(0f, -0.085f, 0f); b.paint(c); b.leaf(0.17f, 0.068f, 0.30f, 0.30f) }; b.build().also { b.clear() } }

        // ---- le baquet : des douves de bois clair, deux cercles de laiton mat, et l'intérieur
        val oak = rgb(0xD9A468); val dark = rgb(0xB57F46); val brass = rgb(0xC79A4A); val inside = rgb(0xA8743F); val n = 26
        b.mat(0.05f) {
            for (i in 0 until n) { val a = i * 360f / n; b.push(); b.rotate(a, 0f, 1f, 0f); b.translate(0f, TUB_H / 2f, TUB_R); b.rotate(5f, 1f, 0f, 0f); b.paintMix(oak, dark, 0.15f + 0.55f * r.nextFloat()); b.brick(0f, 0f, 0f, TUB_R * PI.toFloat() / n * 1.02f, TUB_H / 2f, 0.026f, 0.012f); b.pop() }
            b.paint(inside); b.drum(0f, 0f, 0f, TUB_R * 0.98f, 0.03f, 0.008f, 48)
        }
        b.mat(0.22f) { b.paint(brass); for (h in floatArrayOf(0.075f, 0.270f)) { val q = TUB_R + 0.028f + (h - TUB_H / 2f) * 0.087f; b.lathe(floatArrayOf(h - 0.019f, h - 0.017f, h + 0.017f, h + 0.019f), floatArrayOf(q, q + 0.007f, q + 0.010f, q), 64) } }
        tub = b.build(); b.clear()
        val blue = rgb(0x8CCBE2); val pale = rgb(0xC9ECF4)
        b.mat(0.75f) { val rows = 14; val cols = 49; val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(p.size); val cl = FloatArray(rows * cols * 4)
            for (i in 0 until rows) for (j in 0 until cols) { val q = i / (rows - 1f) * (TUB_R - 0.012f); val a = j * 2f * PI.toFloat() / (cols - 1); val o = i * cols + j; p[o * 3] = cos(a) * q; p[o * 3 + 1] = 0.010f * sin(q * 26f) * (1f - q); p[o * 3 + 2] = sin(a) * q; ref[o * 3 + 1] = 1f; val k = 0.5f + 0.5f * sin(q * 26f + 1f); for (c in 0..2) cl[o * 4 + c] = blue[c] + (pale[c] - blue[c]) * k * 0.6f; cl[o * 4 + 3] = 1f }
            b.grid(rows, cols, p, uv, ref, cl, false) }
        water = b.build(); b.clear()
        // ---- la mousse : flottante, le long du bord ; et le petit chapeau de mousse
        val white = rgb(0xFBFDFF); val shade = rgb(0xD5E6F0)
        fun blob(x: Float, y: Float, z: Float, q: Float) = b.pebble(x, y, z, q, q * 0.86f, q, 10, 14, 2f) { _, y1, _ -> b.paintMix(shade, white, smooth(-0.7f, 0.3f, y1)) }
        b.mat(0.10f) { for (i in 0 until 46) { val a = i * 2.39996f; val q = TUB_R * (0.66f + 0.27f * r.nextFloat()); blob(cos(a) * q, 0.012f, sin(a) * q, 0.045f + 0.055f * r.nextFloat()) } }
        suds = b.build(); b.clear()
        b.mat(0.10f) { blob(0f, 0.045f, 0f, 0.100f); for (i in 0..6) { val a = i * 0.9f; blob(cos(a) * 0.098f, 0.012f, sin(a) * 0.092f, 0.058f + 0.014f * (i % 3)) }; blob(0.018f, 0.125f, 0.006f, 0.062f); blob(-0.012f, 0.180f, 0f, 0.034f) }
        foam = b.build(); b.clear()
        val puff = rgb(0xFFF7F0); val dusk = rgb(0xD9C6D2)
        b.mat(0f, 0.10f) {
            fun lump(x: Float, y: Float, z: Float, q: Float) = b.pebble(x, y, z, q, q * 0.9f, q, 12, 18, 2f) { _, y1, _ -> b.paintMix(dusk, puff, smooth(-0.9f, 0.2f, y1)) }
            lump(0f, 0.01f, 0f, 0.62f); lump(0.52f, -0.10f, 0.05f, 0.42f); lump(-0.50f, -0.08f, -0.04f, 0.46f); lump(0.20f, 0.36f, 0.08f, 0.42f); lump(-0.26f, 0.30f, 0f, 0.38f); lump(0.05f, -0.05f, 0.46f, 0.40f); lump(0f, -0.06f, -0.44f, 0.40f) }
        cloud = b.build(); b.clear()
        b.mat(0.8f) { b.pebble(0f, 0f, 0f, 1f, 1f, 1f, 8, 12, 2f) { _, y1, _ -> b.paintMix(blue, pale, smooth(-0.6f, 0.8f, y1)) } }
        drop = b.build(); b.clear()
        hand = glove(b)
    }

    /** La main : un gant de feutre crème à cinq doigts, au poignet tricoté. À plat, la paume vers -y, les doigts vers +z ; environ une unité de long. */
    private fun glove(b: MB): SMesh {
        val bone = 0; val palm = listOf(egg(bone, 0f, 0.000f, 0.030f, 0.000f, 0.205f, 0.100f, 0.215f), ball(bone, 0.08f, 0.02f, 0.030f, -0.200f, 0.150f, 0.098f, 0.150f))
        val fingers = ArrayList<List<Prim>>(); val at = floatArrayOf(-0.150f, -0.052f, 0.050f, 0.148f); val len = floatArrayOf(0.235f, 0.300f, 0.290f, 0.215f)
        // chaque doigt : deux phalanges, un peu courbées vers la peau
        for (i in 0..3) { val x = at[i]; val s = x * 0.55f; val l = len[i]; fingers += listOf(roll(bone, 0f, x, 0.034f, 0.130f, x + s * 0.30f, 0.036f, 0.150f + l * 0.55f, 0.062f, 0.055f), roll(bone, 0.02f, x + s * 0.30f, 0.036f, 0.150f + l * 0.55f, x + s * 0.50f, -0.002f, 0.150f + l, 0.055f, 0.047f)) }
        val thumb = listOf(roll(bone, 0f, -0.130f, 0.020f, -0.070f, -0.262f, 0.010f, 0.060f, 0.068f, 0.058f), roll(bone, 0.02f, -0.262f, 0.010f, 0.060f, -0.300f, -0.006f, 0.165f, 0.058f, 0.048f))
        val glove = Field { x, y, z -> var d = blend(palm, x, y, z); var f = 9f; for (q in fingers) f = min(f, blend(q, x, y, z)); d = smin(d, f, 0.045f); smin(d, blend(thumb, x, y, z), 0.050f) }
        val cream = floatArrayOf(0.985f, 0.930f, 0.835f); val warm = floatArrayOf(0.900f, 0.775f, 0.640f); val coral = rgb(0xEE6B55); val teal = rgb(0x2F8F94)
        fun lay(f: Field, box: FloatArray, h: Float, tone: (Float, Float, Float, Float) -> Unit) { val s = Sculpt.skin(f, box, h); val first = b.nv; for (i in 0 until s.n) { val o = i * 6; tone(s.p[o], s.p[o + 1], s.p[o + 2], s.p[o + 4]); b.vtx(s.p[o], s.p[o + 1], s.p[o + 2], s.p[o + 3], s.p[o + 4], s.p[o + 5], 0f, 0f) }; for (i in 0 until s.ix.size / 3) b.tri(first + s.ix[i * 3], first + s.ix[i * 3 + 1], first + s.ix[i * 3 + 2]) }
        b.mat(0.03f) {
            lay(glove, floatArrayOf(-0.42f, -0.12f, -0.38f, 0.32f, 0.20f, 0.56f), 0.0150f) { x, _, z, ny -> // les plis entre les doigts, plus chauds ; trois coutures sur le dos
                var f = 9f; var g = 9f; for (q in fingers) { val d = blend(q, x, 0.034f, z); if (d < f) { g = f; f = d } else g = min(g, d) }; val fold = smooth(0.030f, 0.0f, g - f) * smooth(0.10f, 0.20f, z)
                val seam = (0..2).maxOf { val c = (it - 1) * 0.072f; smooth(0.012f, 0.004f, abs(x - c * (1f + z))) } * smooth(-0.10f, -0.07f, z) * smooth(0.09f, 0.06f, z) * smooth(0.6f, 0.9f, ny); b.paintMix(cream, warm, max(0.75f * fold, 0.9f * seam)) }
            // le poignet : des côtes tricotées, un liseré, et l'intérieur refermé
            val cuff = Field { x, y, z -> val a = kotlin.math.atan2(y - 0.03f, x - 0.02f); val q = sqrt((x - 0.02f) * (x - 0.02f) / 1.32f + (y - 0.03f) * (y - 0.03f) * 1.15f); max(abs(q - 0.128f) - 0.030f - 0.007f * cos(a * 22f), abs(z + 0.350f) - 0.085f) * 0.8f }
            lay(cuff, floatArrayOf(-0.22f, -0.16f, -0.46f, 0.26f, 0.22f, -0.24f), 0.0125f) { _, _, z, _ -> b.paint(if (z < -0.385f) teal else coral, 0.98f) }
            b.paint(rgb(0x7A3A3A), 0.8f); b.pebble(0.02f, 0.03f, -0.385f, 0.135f, 0.115f, 0.02f, 8, 20, 2f)
        }
        return b.build().also { b.clear() }
    }

    companion object { const val TUB_R = 0.74f; const val TUB_H = 0.36f; /** Hauteur de l'eau. */ const val LEVEL = 0.25f }
}

/** Met en place les objets du tour en cours : [put] (maillage, repère, translucidité). Les sprites (point rouge, étincelles) sont à la scène. */
internal class FriendStage(private val props: FriendProps, private val crate: Crate?) {
    private val m = FloatArray(16); private val q = FloatArray(16); private val e = FloatArray(16)
    fun set(a: FriendActs, b: DinoBody, clock: Float, put: (SMesh, FloatArray, Float) -> Unit) {
        val k = a.show; val drop = 0.9f * (1f - k * k); val w = a.stir; M4.id(m); M4.move(m, a.thingX, 0f, a.thingZ); M4.ry(m, a.thingYaw)
        if (k > 0.01f) when (a.thing) {
            Thing.LEAVES -> { val g = k * (0.62f + 0.38f * a.left); M4.rz(m, 3f * w * sin(clock * 31f)); M4.size(m, g * (1f + 0.35f * (1f - a.left)), k * a.left * (1f + 0.06f * w * sin(clock * 27f)), g * (1f + 0.35f * (1f - a.left))); put(props.heap, m, 0.5f) }
            Thing.TUB -> { M4.move(m, 0f, drop, 0f); M4.size(m, min(1f, k * 1.4f)); put(props.tub, m, 0.2f); M4.move(m, 0f, FriendProps.LEVEL + 0.012f * w * sin(clock * 9f), 0f); M4.rx(m, 2.2f * w * sin(clock * 8f)); M4.rz(m, 2.2f * w * cos(clock * 7f)); put(props.water, m, 0.6f)
                if (a.foam > 0.02f) { M4.copy(m, q); M4.ry(q, clock * 6f); M4.move(q, 0f, 0.05f * (a.foam - 1f), 0f); M4.size(q, 1f, 0.5f + a.foam, 1f); put(props.suds, q, 0.8f) } }
            Thing.BOX -> crate?.let { c -> M4.move(m, 0f, drop, 0f); M4.rz(m, 3f * w * sin(clock * 23f)); M4.size(m, 1.22f * k, 0.78f * k, 1.36f * k); put(c.base, m, 0.2f)
                // les rabats pendent dehors
                for (i in 0..3) { c.place(m, i, 0f, q); put(if (i < 2) c.long else c.short, q, 0.2f); c.lid(q, i, 236f + 5f * w * sin(clock * 19f + i), e); put(if (i < 2) c.lidLong else c.lidShort, e, 0.2f) } }
            else -> {}
        }
        if (a.leafy) { val p = b.snout; M4.id(m); M4.move(m, p[0], p[1] + 0.035f, p[2]); M4.ry(m, b.yaw + 60f); M4.rx(m, 78f); M4.size(m, 1.15f); put(props.leaf[0], m, 0.6f) }
        if (a.foam > 0.02f) { M4.copy(b.head, m); val v = b.plan.pivot; val f = b.plan.face; M4.move(m, 0f, f.eye[1] + 0.150f - v[1], f.eye[2] - 0.17f - v[2]); M4.size(m, b.plan.headSize * 1.15f * smooth(0f, 0.6f, a.foam)); put(props.foam, m, 0.8f) }
    }
}
