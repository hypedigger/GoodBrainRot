package com.goodbrainrot.app.ui.sleuth

import android.opengl.Matrix
import com.goodbrainrot.app.ui.forest.BARK
import com.goodbrainrot.app.ui.forest.CLOTH
import com.goodbrainrot.app.ui.forest.ForestLight
import com.goodbrainrot.app.ui.forest.LEAF
import com.goodbrainrot.app.ui.forest.MOSS
import com.goodbrainrot.app.ui.forest.SMOOTH
import com.goodbrainrot.app.ui.forest.STONE
import com.goodbrainrot.app.ui.forest.WOOD
import com.goodbrainrot.app.ui.forest.frond
import com.goodbrainrot.app.ui.forest.leaflet
import com.goodbrainrot.app.ui.forest.rope
import com.goodbrainrot.app.ui.forest.sheet
import com.goodbrainrot.app.ui.forest.shroom
import com.goodbrainrot.app.ui.forest.wild
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAU = 6.2831853f
private const val PIF = 3.1415927f

/**
 * La cuisine, au creux d'un grand arbre : on la voit par l'ouverture du tronc. Tout ce qui s'ouvre est un maillage à part.
 * Repère : le sol à 0, le fond vers -z, l'ouverture vers +z ; un animal mesure un peu plus de 1.
 */
internal class Kitchen(private val b: MB) {
    private fun take(block: MB.() -> Unit): SMesh { b.clear(); b.block(); return b.build() }
    private val rnd = Random(31)
    /** Maillage fabriqué [k] fois plus grand, dessiné d'autant plus petit : le grain de sa matière est plus fin. */
    private fun grown(k: Float, block: MB.() -> Unit): SMesh { b.clear(); b.block(); for (i in 0 until b.nv) for (e in 0..2) b.v[i * 12 + e] *= k; return b.build() }

    // ------------------------------------------------------------------ la forme du creux
    private fun half(y: Float) = if (y < 1.5f) 2.2f else 2.2f * sqrt(max(0f, 1f - ((y - 1.5f) / 2.05f).pow(2)))
    /** Point du mur : [a] de 0 (à droite) à PI (à gauche), le fond au milieu ; renvoie x, z et le cap (degrés) vers la pièce. */
    private fun wall(a: Float, y: Float, inset: Float = 0f): FloatArray { val w = half(y); val d = 3.05f * (w / 2.2f).pow(0.8f); val nx = -cos(a) / w.coerceAtLeast(0.1f); val nz = sin(a) / d.coerceAtLeast(0.1f); val l = sqrt(nx * nx + nz * nz); return floatArrayOf(w * cos(a) + nx / l * inset, 0.78f - d * sin(a) + nz / l * inset, Math.toDegrees(atan2(nx, nz).toDouble()).toFloat()) }
    private inline fun MB.onWall(a: Float, y: Float, inset: Float, block: MB.() -> Unit) { val p = wall(a, y, inset); push(); translate(p[0], y, p[1]); rotate(p[2], 0f, 1f, 0f); block(); pop() }
    private inline fun MB.at(x: Float, y: Float, z: Float, turn: Float = 0f, block: MB.() -> Unit) { push(); translate(x, y, z); if (turn != 0f) rotate(turn, 0f, 1f, 0f); block(); pop() }

    private fun MB.spun(ys: FloatArray, rs: FloatArray, seg: Int, disp: ((Float, Float) -> Float)? = null, color: ((Float, Float) -> Unit)? = null) = lathe(ys, rs, seg, disp, color)
    private val honey = rgb(0xB98452); private val oak = rgb(0x9A6A40); private val walnut = rgb(0x6E4A30); private val pale = rgb(0xD9B384); private val cream = rgb(0xF0E2C6); private val brass = rgb(0xC79A4A)
    private fun MB.board(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, c: FloatArray, r: Float = 0.012f, gloss: Float = 0.10f) = wild(WOOD, gloss) { paint(c, 0.90f + 0.16f * rnd.nextFloat()); brick(cx, cy, cz, hx, hy, hz, r) }

    private val shell: SMesh; private val face: SMesh; private val floor: SMesh; private val fittings: SMesh; private val shelf: SMesh; private val table: SMesh; private val outside: SMesh; private val ground: SMesh; private val greens: SMesh
    private val window: SMesh; private val pane: SMesh; private val curtain: SMesh; private val curtainR: SMesh; private val ovenDoor: SMesh; private val embers: SMesh; private val doorL: SMesh; private val drawer: SMesh; private val potLid: SMesh; private val basketLid: SMesh; private val rug: SMesh; private val skirt: SMesh; private val lamp: SMesh
    val cake: SMesh; val stand: SMesh; val candle: SMesh; val crumbs: SMesh; val note: SMesh; val noteOpen: SMesh
    private val POT: SMesh; private val BASKET: SMesh
    private val jokes: Map<Joke, SMesh>
    val all: List<SMesh>

    init {
        // ---- les murs : le bois tendre du creux, en longues veines
        shell = grown(WALL) { val rows = 34; val cols = 72; val p = FloatArray((rows + 1) * (cols + 1) * 3); val ref = FloatArray(p.size); val cl = FloatArray((rows + 1) * (cols + 1) * 4)
            for (i in 0..rows) for (j in 0..cols) { val t = i / rows.toFloat(); val y = 3.545f * (1f - (1f - t).pow(1.45f)) - 0.02f; val a = PIF * j / cols; val q = wall(a, y); val k = (i * (cols + 1) + j); val o = k * 3
                val vein = SN.fbm(a * 7f + 3f, y * 0.55f + 0.5f * SN.vn(a * 3f, y, 9), 3, 5) - 0.5f; val knot = SN.vn(a * 2.3f + 9f, y * 1.2f + 4f, 77); val calm = 1f - 0.9f * sstep(0.62f, 0.40f, abs(a - WA)) * sstep(0.85f, 0.6f, abs(y - WY)) - 0.85f * sstep(0.55f, 0.35f, abs(a - 1.02f)) * sstep(0.6f, 0.35f, abs(y - 1.65f)); val push = (0.15f * vein + 0.045f * sin(a * 31f + 5f * vein)) * calm.coerceIn(0.05f, 1f); val th = Math.toRadians(q[2].toDouble()).toFloat()
                p[o] = q[0] + sin(th) * push; p[o + 1] = y; p[o + 2] = q[1] + cos(th) * push; ref[o] = -p[o]; ref[o + 1] = 1.3f - y; ref[o + 2] = -0.6f - p[o + 2]
                val depth = sin(a); val ao = (0.42f + 0.58f * sstep(0f, 0.55f, y)) * (1f - 0.45f * sstep(1.9f, 3.5f, y)) * (0.72f + 0.28f * sstep(1f, 0.6f, depth))
                paintMix(rgb(0x664C3E), rgb(0x9E7A5C), (0.5f + 1.3f * vein).coerceIn(0f, 1f)); val dk = 1f - 0.30f * sstep(0.72f, 0.92f, knot); cl[k * 4] = cr * dk; cl[k * 4 + 1] = cg * dk; cl[k * 4 + 2] = cb * dk; cl[k * 4 + 3] = ao }
            wild(WOOD, 0.05f) { grid(rows + 1, cols + 1, p, FloatArray((rows + 1) * (cols + 1) * 2), ref, cl, false) } }
        // ---- l'écorce, autour de l'ouverture : une lèvre ronde qui s'évase en racines
        face = grown(RIND) { val cols = 150; val ds = floatArrayOf(-0.10f, 0f, 0.04f, 0.08f, 0.13f, 0.19f) + FloatArray(30) { 0.26f + 3.9f * (it / 29f).pow(1.25f) }; val rows = ds.size - 1; val p = FloatArray((rows + 1) * (cols + 1) * 3); val ref = FloatArray(p.size); val cl = FloatArray((rows + 1) * (cols + 1) * 4)
            for (j in 0..cols) { val s = j / cols.toFloat(); val up = 0.30f; val x: Float; val y: Float; val nx: Float; val ny: Float
                if (s < up) { x = -2.2f; y = 1.5f * s / up - 0.12f * (1f - s / up); nx = -1f; ny = 0f } else if (s > 1f - up) { x = 2.2f; y = 1.5f * (1f - s) / up - 0.12f * (1f - (1f - s) / up); nx = 1f; ny = 0f } else { val a = PIF * (1f - (s - up) / (1f - 2f * up)); x = 2.2f * cos(a); y = 1.5f + 2.05f * sin(a); val l = sqrt((cos(a) / 2.2f).pow(2) + (sin(a) / 2.05f).pow(2)); nx = cos(a) / 2.2f / l; ny = sin(a) / 2.05f / l }
                for (i in 0..rows) { val d = ds[i]; val k = i * (cols + 1) + j; val o = k * 3; val wx = x + nx * d; val wy = y + ny * d; val rid = SN.fbm(wx * 4.2f + 0.8f * SN.vn(wx, wy * 0.8f, 4) + 40f, wy * 0.42f + 9f, 3, 21); val bump = 1f - 2.2f * abs(rid - 0.5f) * 2f; val lip = 0.80f + 0.22f * sstep(-0.10f, 0.22f, d) - 0.115f * d * d * (if (d > 0.3f) 1f else 0f); val root = exp(-max(0f, y) * 2.6f) * sstep(0f, 0.9f, d)
                    p[o] = x + nx * d + nx * root * 0.35f; p[o + 1] = max(-0.16f, y + ny * d + 0.02f); p[o + 2] = max(-2.6f, lip) + bump * 0.15f * sstep(0.02f, 0.35f, d) + root * (0.38f + 0.5f * SN.vn(s * 40f + d * 2f, 1f, 6)); ref[o] = nx * 0.25f; ref[o + 1] = ny * 0.25f; ref[o + 2] = 1f
                    val fresh = sstep(0.16f, 0.02f, d); paintMix(rgb(0x5E463A), rgb(0xB98656), fresh); cl[k * 4] = cr; cl[k * 4 + 1] = cg; cl[k * 4 + 2] = cb; cl[k * 4 + 3] = (0.55f + 0.45f * sstep(-0.1f, 0.10f, d)) * (0.6f + 0.4f * sstep(-0.1f, 0.4f, y)) * (1f - 0.55f * sstep(0.55f, 0.15f, bump) * sstep(0.05f, 0.3f, d)) } }
            wild(BARK, 0.03f) { grid(rows + 1, cols + 1, p, FloatArray((rows + 1) * (cols + 1) * 2), ref, cl, false) } }
        // ---- le plancher : des lames, un peu inégales
        floor = grown(PLANK) { val n = 13; for (i in 0 until n) { val w = 4.5f / n; val x = -2.25f + (i + 0.5f) * w; var z = 0.92f - 0.05f * abs(x) + 0.04f * rnd.nextFloat(); while (z > -2.35f) { val l = 0.85f + 0.75f * rnd.nextFloat(); val c = floatArrayOf(0f, 0f, 0f); val t = rnd.nextFloat(); val lo = rgb(0x74533A); val hi = rgb(0xA0764E); for (q in 0..2) c[q] = lo[q] + (hi[q] - lo[q]) * t; board(x, -0.045f + 0.004f * rnd.nextFloat(), z - l / 2f, w / 2f - 0.004f, 0.045f, l / 2f - 0.004f, c, 0.010f, 0.16f)
                for (q in 0..1) for (e in intArrayOf(-1, 1)) wild(SMOOTH, 0.35f) { paint(walnut, 0.6f); pebble(x + e * w * 0.28f, 0.002f, if (q == 0) z - 0.06f else z - l + 0.06f, 0.010f, 0.004f, 0.010f, 4, 8) }; z -= l } } }

        // ---- le buffet, le four, l'armoire : ce qui ne bouge pas
        fittings = take {
            // buffet : caisse, plateau épais, pieds
            at(0.72f, 0f, -1.78f, -8f) { board(0f, 0.42f, 0f, 0.50f, 0.32f, 0.21f, honey, 0.03f); board(0f, 0.785f, 0.01f, 0.56f, 0.035f, 0.26f, pale, 0.025f, 0.22f); for (x in floatArrayOf(-0.42f, 0.42f)) for (z in floatArrayOf(-0.13f, 0.15f)) at(x, 0f, z) { wild(WOOD, 0.1f) { paint(walnut); turned(floatArrayOf(0f, 0.03f, 0.08f, 0.12f), floatArrayOf(0.030f, 0.045f, 0.035f, 0.045f), 14, 10) } }
                // le bas : un panneau sculpté
                board(0f, 0.30f, 0.205f, 0.40f, 0.13f, 0.012f, oak, 0.012f); carve(0f, 0.30f, 0.222f, 0.10f); hole(0f, 0.60f, 0.212f, 0.37f, 0.088f)
                // dessus : des cuillères de bois dans leur pot, un moulin
                at(-0.40f, 0.82f, -0.04f) { wild(SMOOTH, 0.40f) { paint(rgb(0x7E95A0)); turned(floatArrayOf(0f, 0.01f, 0.08f, 0.19f, 0.20f, 0.19f), floatArrayOf(0f, 0.075f, 0.088f, 0.078f, 0.082f, 0.070f), 26, 20) }; for (i in 0..3) { push(); rotate(i * 90f + 20f, 0f, 1f, 0f); rotate(13f + 4f * i, 0f, 0f, 1f); wild(WOOD, 0.12f) { paint(if (i % 2 == 0) pale else oak); rope(floatArrayOf(0f, 0.05f, 0f, 0f, 0.2f, 0f, 0f, 0.35f, 0f), 0.010f, 0.011f, 8, 3); pebble(0f, 0.40f, 0f, 0.030f, 0.045f, 0.014f, 8, 12) }; pop() } } }
            // four : un dôme de terre, sa bouche, son tuyau
            at(OX, 0f, OZ, OA) { val clay = rgb(0xC79270); val brickC = rgb(0xA8583C)
                for (i in 0 until 9) { val a = -1.25f + i * 0.3125f; at(0.62f * sin(a), 0.13f, 0.56f * cos(a) - 0.05f, a * 57.3f) { wild(STONE, 0.06f) { paint(rgb(0x8C857C), 0.85f + 0.25f * rnd.nextFloat()); pebble(0f, 0f, 0f, 0.105f, 0.13f, 0.09f, 8, 14, 4f) } } }
                wild(CLOTH, 0.03f) { spun(FloatArray(20) { 0.24f + 0.74f * sin(it / 19f * PIF / 2f) }, FloatArray(20) { 0.60f * cos(it / 19f * PIF / 2f).coerceAtLeast(0f).pow(0.8f) + 0.0f }, 60, { u, v -> 1f + 0.05f * (SN.fbm(u * 9f, v * 5f, 3, 8, 9, 0) - 0.5f) }, { u, v -> paint(clay, 0.88f + 0.20f * SN.vn(u * 9f, v * 7f, 3, 9), 0.6f + 0.4f * sstep(0f, 0.25f, v)) }) }
                wild(WOOD, 0.05f) { paint(rgb(0x5A4A42)); }
                // l'arche de briques
                for (i in 0..8) { val a = PIF * i / 8f; push(); translate(cos(a) * 0.285f, 0.42f + sin(a) * 0.285f, 0.555f); rotate(a * 57.3f, 0f, 0f, 1f); wild(STONE, 0.05f) { paint(brickC, 0.85f + 0.3f * rnd.nextFloat()); pebble(0f, 0f, 0f, 0.058f, 0.050f, 0.075f, 8, 12, 5f) }; pop() }
                for (e in intArrayOf(-1, 1)) wild(STONE, 0.05f) { paint(brickC, 0.95f); pebble(e * 0.285f, 0.34f, 0.555f, 0.058f, 0.052f, 0.075f, 8, 12, 5f) }
                board(0f, 0.270f, 0.60f, 0.40f, 0.028f, 0.11f, rgb(0x8C857C), 0.02f); wild(SMOOTH, 0f) { paint(rgb(0x1A0F0A)); push(); translate(0f, 0.42f, 0.606f); disc(0.232f, 0.12f, 0.002f); pop() }
                wild(SMOOTH, 0.35f) { paint(rgb(0x4C4A4E)); rope(floatArrayOf(0f, 0.90f, -0.05f, 0f, 1.25f, -0.06f, -0.02f, 1.75f, -0.14f, -0.03f, 2.3f, -0.34f, -0.02f, 2.8f, -0.75f), 0.105f, 0.095f, 20, 6); for (y in floatArrayOf(1.05f, 1.62f)) at(0f, y, if (y > 1.5f) -0.105f else -0.05f) { drum(0f, 0f, 0f, 0.120f, 0.045f, 0.012f, 26) } } }
            // armoire : caisse, corniche, la porte de droite reste fermée
            at(CX, 0f, CZ, CA) { board(0f, 0.72f, 0f, 0.46f, 0.64f, 0.20f, oak, 0.03f); board(0f, 1.385f, 0.02f, 0.53f, 0.035f, 0.26f, honey, 0.02f, 0.2f); board(0f, 0.09f, 0.015f, 0.50f, 0.05f, 0.235f, walnut, 0.02f); arc(0f, 1.42f, 0.10f)
                hole(-0.215f, 0.74f, 0.203f, 0.195f, 0.545f); for (y in floatArrayOf(0.52f, 0.90f)) board(-0.215f, y, 0.199f, 0.195f, 0.012f, 0.010f, pale, 0.005f); leafDoor(0.02f, 0.74f, 0.205f, 1f)
                // trois bocaux sur l'armoire
                for ((i, x) in floatArrayOf(-0.30f, 0.02f, 0.30f).withIndex()) jar(x, 1.42f + 0f, -0.02f, 0.075f, 0.15f, listOf(rgb(0xA8322A), rgb(0xD48A26), rgb(0x5E3560))[i], listOf(rgb(0xE8DCC2), rgb(0x9DB59A), rgb(0xD98F86))[i]) } }

        // ---- étagère du fond, bouquets secs, casseroles, cadre
        shelf = take {
            onWall(1.02f, 1.62f, 0.19f) { board(0f, 0f, 0f, 0.62f, 0.026f, 0.13f, honey, 0.018f, 0.16f); for (e in intArrayOf(-1, 1)) wild(WOOD, 0.1f) { paint(walnut); rope(floatArrayOf(e * 0.46f, -0.03f, 0.08f, e * 0.46f, -0.10f, 0.0f, e * 0.46f, -0.22f, -0.09f), 0.017f, 0.014f, 8, 4) }
                jar(-0.50f, 0.026f, 0f, 0.07f, 0.17f, rgb(0xC0392B), cream); jar(-0.32f, 0.026f, 0.01f, 0.06f, 0.13f, rgb(0xD9962E), rgb(0xB9584A)); plate(-0.06f, 0.026f, -0.03f, 0.135f, rgb(0x5E86A8)); plate(0.17f, 0.026f, -0.02f, 0.12f, rgb(0xC96A4A)); mug(0.36f, 0.026f, 0.03f, rgb(0x6F8F5E)); mug(0.51f, 0.026f, 0.00f, rgb(0xD0A24A))
                for (i in 0..3) { wild(SMOOTH, 0.45f) { paint(brass); rope(floatArrayOf(-0.42f + i * 0.26f, -0.03f, 0.05f, -0.42f + i * 0.26f, -0.065f, 0.06f, -0.42f + i * 0.26f, -0.085f, 0.075f), 0.007f, 0.006f, 6, 3) } }
                pan(-0.42f, -0.10f, 0.07f, 0.095f, rgb(0xB0643A)); pan(-0.16f, -0.10f, 0.07f, 0.075f, rgb(0xB0643A)); mug(0.10f, -0.165f, 0.07f, rgb(0xC9584A)); mug(0.36f, -0.165f, 0.07f, rgb(0x5F87A6)) }
            // bouquets pendus à une corde
            wild(CLOTH, 0f) { paint(rgb(0xB79A6A)); val p = FloatArray(7 * 3); for (i in 0..6) { val a = 2.02f + i * 0.10f; val q = wall(a, 2.35f, 0.09f); p[i * 3] = q[0]; p[i * 3 + 1] = 2.42f - 0.10f * sin(PIF * i / 6f); p[i * 3 + 2] = q[1] }; rope(p, 0.008f, 0.008f, 6, 4) }
            for (i in 0..4) onWall(2.08f + i * 0.115f, 2.32f - 0.05f * (i % 2), 0.11f) { bunch(i) }
            // un dessin d'enfant encadré : un poisson
            onWall(2.42f, 1.72f, 0.05f) { board(0f, 0f, 0f, 0.17f, 0.14f, 0.012f, walnut, 0.012f); wild(SMOOTH, 0.02f) { paint(cream); brick(0f, 0f, 0.010f, 0.14f, 0.11f, 0.008f, 0.004f) }; wild(SMOOTH, 0.02f) { paint(rgb(0x3F7FA0)); pebble(-0.01f, 0f, 0.018f, 0.070f, 0.040f, 0.004f, 8, 16); paint(rgb(0xD9793A)); pebble(0.075f, 0f, 0.018f, 0.020f, 0.036f, 0.004f, 8, 10, 1.4f); paint(rgb(0x20242A)); pebble(-0.045f, 0.010f, 0.022f, 0.007f, 0.007f, 0.003f, 6, 8) } }
            // des champignons qui poussent au mur, comme chez eux
            for ((i, q) in listOf(floatArrayOf(0.42f, 2.05f, 0.11f), floatArrayOf(0.50f, 1.90f, 0.08f), floatArrayOf(2.80f, 0.34f, 0.10f), floatArrayOf(2.86f, 0.22f, 0.07f)).withIndex()) onWall(q[0], q[1], 0.01f) { wild(SMOOTH, 0.12f) { pebble(0f, 0f, q[2] * 0.4f, q[2] * 1.15f, q[2] * 0.26f, q[2] * 0.9f, 10, 18, 2.2f) { _, y, _ -> paintMix(cream, rgb(if (i < 2) 0xC98A4E else 0xB5654A), sstep(-0.2f, 0.5f, y)) } } }
            // tabouret, à gauche ; un sac de farine contre l'armoire
            at(-1.42f, 0f, 0.36f) { stool() }; at(-0.98f, 0f, -1.62f, 20f) { wild(CLOTH, 0f) { paint(rgb(0xD8C6A2)); pebble(0f, 0.20f, 0f, 0.19f, 0.22f, 0.16f, 14, 22, 2.8f, 0.2f) { x, y, _ -> paint(rgb(0xDCCBA8), 0.86f + 0.14f * (0.5f + 0.5f * sin(x * 7f + y * 4f))) }; paint(rgb(0xB9584A)); drum(0f, 0.395f, 0f, 0.075f, 0.03f, 0.012f, 20); pebble(0f, 0.46f, 0f, 0.10f, 0.055f, 0.08f, 8, 16, 2f) { _, _, _ -> paint(rgb(0xDCCBA8)) } } }
            // des bûches près du four
            for ((i, q) in listOf(floatArrayOf(1.98f, 0.075f), floatArrayOf(1.80f, 0.075f), floatArrayOf(1.89f, 0.21f)).withIndex()) at(q[0], q[1], -0.38f + 0.02f * i, 12f + 4f * i) { push(); rotate(90f, 1f, 0f, 0f); wild(BARK, 0.02f) { paint(rgb(0x9C7050)); spun(floatArrayOf(-0.20f, 0.20f), floatArrayOf(0.078f, 0.078f), 22, null) { _, _ -> paint(rgb(0x9C7050)) } }; wild(WOOD, 0.05f) { for (e in intArrayOf(-1, 1)) { paint(pale); pebble(0f, e * 0.20f, 0f, 0.074f, 0.006f, 0.074f, 6, 20) { x, _, z -> paint(pale, 0.78f + 0.22f * (0.5f + 0.5f * cos(sqrt(x * x + z * z) * 20f))) } } }; pop() } }

        // ---- la table : une tranche d'arbre, trois pieds, et sa nappe
        table = take { at(TX, 0f, TZ) { wild(WOOD, 0.14f) { for (i in 0..2) { val a = i * TAU / 3f + 0.5f; paint(walnut); rope(floatArrayOf(sin(a) * 0.40f, 0f, cos(a) * 0.40f, sin(a) * 0.30f, 0.22f, cos(a) * 0.30f, sin(a) * 0.20f, 0.45f, cos(a) * 0.20f, sin(a) * 0.22f, 0.60f, cos(a) * 0.22f), 0.052f, 0.060f, 14, 5) } }
            wild(CLOTH, 0f) { spun(floatArrayOf(0.60f, 0.612f, 0.650f, 0.664f, 0.664f), floatArrayOf(TR - 0.02f, TR, TR, TR - 0.02f, 0f), 72, null) { _, _ -> paint(cream) } }
            // un rond brodé
            for (r in floatArrayOf(0.40f, 0.44f)) wild(CLOTH, 0f) { paint(rgb(0xB8443A)); val p = FloatArray(49 * 3); for (i in 0..48) { val a = i * TAU / 48; p[i * 3] = sin(a) * r; p[i * 3 + 1] = 0.665f; p[i * 3 + 2] = cos(a) * r }; rope(p, 0.004f, 0.004f, 5, 1) } } }
        // la jupe de la nappe, qui se relève : plis ronds, un liseré rouge
        skirt = take { val rows = 9; val cols = 120; val p = FloatArray((rows + 1) * (cols + 1) * 3); val ref = FloatArray(p.size); val cl = FloatArray((rows + 1) * (cols + 1) * 4)
            for (i in 0..rows) for (j in 0..cols) { val t = i / rows.toFloat(); val a = (j % cols) * TAU / cols; val w = sin(a * 11f) + 0.35f * sin(a * 17f + 1f); val r = TR + 0.006f + t * (0.030f + 0.035f * w); val k = i * (cols + 1) + j; val o = k * 3; p[o] = sin(a) * r; p[o + 1] = 0.018f - 0.30f * t * (1f + 0.05f * sin(a * 11f)); p[o + 2] = cos(a) * r; ref[o] = sin(a); ref[o + 1] = 0.1f; ref[o + 2] = cos(a)
                val c = if (t > 0.80f && t < 0.95f) rgb(0xB8443A) else cream; for (q in 0..2) cl[k * 4 + q] = c[q]; cl[k * 4 + 3] = 0.72f + 0.28f * (0.5f + 0.4f * w).coerceIn(0f, 1f) }
            wild(CLOTH, 0f) { grid(rows + 1, cols + 1, p, FloatArray((rows + 1) * (cols + 1) * 2), ref, cl, true) } }

        // ---- la fenêtre ronde, son jour, ses rideaux
        pane = take { onWall(WA, WY, 0.09f) { wild(SMOOTH, 0f, 0.62f) { val n = 40; val rr = floatArrayOf(0f, 0.12f, 0.24f, 0.36f, 0.43f); val p = FloatArray(rr.size * (n + 1) * 3); val ref = FloatArray(p.size) { if (it % 3 == 2) 1f else 0f }; val cl = FloatArray(rr.size * (n + 1) * 4)
                for (i in rr.indices) for (j in 0..n) { val a = (j % n) * TAU / n; val x = sin(a) * rr[i]; val y = cos(a) * rr[i]; val k = i * (n + 1) + j; p[k * 3] = x; p[k * 3 + 1] = y; p[k * 3 + 2] = 0f; val tree = SN.fbm(x * 9f + 5f, y * 7f + 5f, 3, 13); val h = sstep(-0.30f, 0.25f, y + 0.5f * (tree - 0.5f)); paintMix(rgb(0x7FA05A), rgb(0xFBE9B4), h); cl[k * 4] = cr; cl[k * 4 + 1] = cg; cl[k * 4 + 2] = cb; cl[k * 4 + 3] = 1f }
                grid(rr.size, n + 1, p, FloatArray(rr.size * (n + 1) * 2), ref, cl, true) }
            } }
        window = take { onWall(WA, WY, 0.09f) {
                fun ring(r: Float, w: Float, z: Float, c: FloatArray) { val n = 48; val p = FloatArray((n + 1) * 3); for (i in 0..n) { val a = i * TAU / n; p[i * 3] = sin(a) * r; p[i * 3 + 1] = cos(a) * r; p[i * 3 + 2] = z }; wild(WOOD, 0.14f) { paint(c); rope(p, w, w, 12, 1) } }
                ring(0.455f, 0.052f, 0.02f, walnut); ring(0.41f, 0.022f, 0.045f, honey); board(0f, 0f, 0.030f, 0.018f, 0.42f, 0.018f, walnut, 0.008f); board(0f, 0f, 0.030f, 0.42f, 0.018f, 0.018f, walnut, 0.008f)
                // l'appui, un pot de fleurs
                board(0f, -0.50f, 0.10f, 0.42f, 0.024f, 0.12f, honey, 0.014f, 0.16f); at(0.24f, -0.476f, 0.12f) { wild(CLOTH, 0f) { paint(rgb(0xC0643E)); turned(floatArrayOf(0f, 0.01f, 0.09f, 0.10f, 0.12f, 0.12f), floatArrayOf(0f, 0.045f, 0.062f, 0.072f, 0.072f, 0.055f), 22, 14) }; wild(LEAF, 0.12f) { for (i in 0 until 13) { push(); translate(0f, 0.11f, 0f); rotate(i * 137f, 0f, 1f, 0f); rotate(22f + 40f * rnd.nextFloat(), 1f, 0f, 0f); paint(rgb(if (i % 2 == 0) 0x6E9A3C else 0x4F7A34)); leaf(0.13f + 0.06f * rnd.nextFloat(), 0.022f, 0.3f, 0.4f); pop() }; for (i in 0 until 5) { val a = i * 2.4f; val x = 0.05f * sin(a); val z = 0.05f * cos(a); val y = 0.22f + 0.05f * (i % 3); for (q in 0 until 6) { push(); translate(x, y, z); rotate(q * 60f, 0f, 1f, 0f); rotate(70f, 1f, 0f, 0f); paint(rgb(0xE86E5A)); leaf(0.034f, 0.013f, 0.2f, 0.1f); pop() }; paint(rgb(0xF2C14E)); pebble(x, y + 0.004f, z, 0.010f, 0.008f, 0.010f, 6, 8) } } }
                wild(WOOD, 0.2f) { paint(walnut); rope(floatArrayOf(-0.62f, 0.58f, 0.10f, 0f, 0.585f, 0.10f, 0.62f, 0.58f, 0.10f), 0.018f, 0.018f, 10, 2) } } }
        fun drape(dir: Float) = take { val rows = 26; val cols = 34; val ref = floatArrayOf(0f, 0f, 1f); wild(CLOTH, 0f) { sheet(rows, cols, ref, { u, v, r -> val x = v * 0.17f * (1f - 0.18f * sstep(0.55f, 0.75f, u) * sstep(1f, 0.8f, u)); r[0] = x; r[1] = -1.04f * u; r[2] = 0.030f * sin(v * 13f + 1.5f * u) * (0.5f + 0.5f * u) + 0.010f * sin(v * 29f) }) { u, v -> val s = 0.76f + 0.24f * (0.5f + 0.5f * sin(v * 13f + 1.5f * u)); val dot = SN.hash(((v + 1f) * 5f).toInt(), (u * 12f).toInt(), 4); if (u > 0.90f && u < 0.95f) paint(cream, s) else paint(rgb(0x5E8C86), s * (0.97f + 0.05f * dot), 0.8f + 0.2f * s) } }
            wild(WOOD, 0.2f) { for (i in -2..2) { paint(brass); pebble(i * 0.075f * dir, 0.012f, 0f, 0.022f, 0.026f, 0.010f, 8, 12) } } }
        curtain = drape(1f); curtainR = drape(-1f)

        // ---- ce qui s'ouvre
        ovenDoor = take { wild(SMOOTH, 0.30f) { push(); translate(0.235f, 0f, 0f); paint(rgb(0x56524F)); disc(0.232f, 0.12f, 0.022f); paint(rgb(0x6E6862)); push(); translate(0f, 0f, 0.022f); disc(0.17f, 0.08f, 0.010f); pop(); paint(brass); rope(floatArrayOf(0.12f, 0.12f, 0.03f, 0.135f, 0.12f, 0.075f, 0.135f, 0.0f, 0.075f, 0.12f, 0.0f, 0.03f), 0.013f, 0.013f, 8, 4); pop(); paint(rgb(0x3E3B3A)); for (y in floatArrayOf(-0.02f, 0.14f)) brick(0.03f, y, 0.012f, 0.045f, 0.014f, 0.018f, 0.008f) } }
        embers = take { for (i in 0 until 16) { val x = (rnd.nextFloat() - 0.5f) * 0.34f; wild(SMOOTH, 0f, 0.55f + 0.4f * rnd.nextFloat()) { paint(rgb(if (i % 3 == 0) 0xFFB040 else 0xE8501C)); pebble(x, 0.012f + 0.02f * rnd.nextFloat(), (rnd.nextFloat() - 0.5f) * 0.05f, 0.032f, 0.022f, 0.02f, 6, 8, 2.8f) } } }
        doorL = take { leafDoor(0f, 0f, 0f, 1f) }
        drawer = take { board(0f, 0f, 0f, 0.355f, 0.080f, 0.016f, pale, 0.014f, 0.16f); wild(WOOD, 0.1f) { paint(oak, 0.75f); brick(0f, -0.062f, -0.17f, 0.33f, 0.008f, 0.16f, 0.004f); for (e in intArrayOf(-1, 1)) brick(e * 0.33f, -0.01f, -0.17f, 0.010f, 0.058f, 0.16f, 0.004f); brick(0f, -0.01f, -0.325f, 0.33f, 0.058f, 0.010f, 0.004f) }; wild(SMOOTH, 0.55f) { paint(brass); pebble(0f, 0f, 0.036f, 0.030f, 0.030f, 0.024f, 12, 16); drum(0f, -0.004f, 0f, 0.001f, 0.001f, 0.0002f, 6) } }
        potLid = take { wild(SMOOTH, 0.42f) { paint(rgb(0x3F6F88)); turned(floatArrayOf(0f, 0.012f, 0.035f, 0.060f, 0.068f), floatArrayOf(0.185f, 0.190f, 0.165f, 0.070f, 0f), 40, 20); paint(cream); pebble(0f, 0.088f, 0f, 0.030f, 0.028f, 0.030f, 10, 14) } }
        basketLid = take { wicker(0.30f, true) }
        rug = take { val bands = listOf(0xB8493C, 0xE3CFA6, 0x4F7F86, 0xE3CFA6, 0xC98A34, 0xB8493C).map { rgb(it.toLong()) }; val n = 13; for (i in 0 until n) { val r = 0.50f * (i + 0.5f) / n; val m = max(8, i * 6); val p = FloatArray((m + 1) * 3); for (j in 0..m) { val a = j * TAU / m; p[j * 3] = sin(a) * r; p[j * 3 + 1] = 0.014f; p[j * 3 + 2] = cos(a) * r }; wild(CLOTH, 0f) { val s = nv; paint(bands[(i * bands.size / n) % bands.size]); rope(p, 0.020f, 0.020f, 7, 2); for (k in s until nv) { val q = 0.86f + 0.14f * sin(atan2(v[k * 12], v[k * 12 + 2]) * (10f + i * 12f)); for (e in 8..10) v[k * 12 + e] *= q } } } }
        lamp = take { // un bocal à lucioles, pendu à sa ficelle
            wild(CLOTH, 0f) { paint(rgb(0xB79A6A)); rope(floatArrayOf(0f, 0.20f, 0f, 0f, 0.9f, 0f, 0f, 1.6f, 0f), 0.009f, 0.009f, 6, 2); drum(0f, 0.150f, 0f, 0.074f, 0.030f, 0.010f, 24) }
            wild(SMOOTH, 0.45f, 0.50f) { paint(rgb(0xFFD98A)); turned(floatArrayOf(-0.16f, -0.155f, -0.10f, 0.05f, 0.12f, 0.15f), floatArrayOf(0f, 0.085f, 0.118f, 0.115f, 0.075f, 0.070f), 30, 24) { _, v -> paintMix(rgb(0xD9822A), rgb(0xFFDF96), sstep(0.6f, 0.2f, abs(v - 0.45f) * 2f)) } } }

        // ---- le gâteau
        stand = take { wild(SMOOTH, 0.45f) { paint(rgb(0xF4EEE2)); turned(floatArrayOf(0f, 0.012f, 0.03f, 0.09f, 0.135f, 0.150f, 0.168f), floatArrayOf(0.125f, 0.120f, 0.045f, 0.030f, 0.060f, 0.275f, 0.290f), 48, 34); spun(floatArrayOf(0.168f, 0.158f, 0.156f), floatArrayOf(0.290f, 0.275f, 0f), 48, null) { _, _ -> paint(rgb(0xF4EEE2)) } }
            wild(SMOOTH, 0.3f) { paint(rgb(0x5E86A8)); val p = FloatArray(49 * 3); for (i in 0..48) { val a = i * TAU / 48; p[i * 3] = sin(a) * 0.288f; p[i * 3 + 1] = 0.168f; p[i * 3 + 2] = cos(a) * 0.288f }; rope(p, 0.006f, 0.006f, 6, 1) } }
        cake = take { val sponge = rgb(0xD9A25C); val icing = rgb(0xFBF1E2); val jam = rgb(0xB52F38)
            for (i in 0..1) { val y = i * 0.105f; wild(CLOTH, 0f) { drum(0f, y, 0f, 0.225f, 0.090f, 0.018f, 48) { u, _ -> paint(sponge, 0.90f + 0.16f * SN.vn(u * 40f, i.toFloat(), 3, 40)) } }; wild(SMOOTH, 0.35f) { paint(jam); drum(0f, y + 0.084f, 0f, 0.228f, 0.016f, 0.007f, 48) } }
            // le glaçage coule sur les bords
            wild(SMOOTH, 0.28f) { paint(icing); spun(floatArrayOf(0.176f, 0.186f, 0.204f, 0.222f, 0.228f, 0.228f), floatArrayOf(0.231f, 0.240f, 0.240f, 0.225f, 0.19f, 0f), 72, { u, v -> 1f + 0.012f * sin(u * TAU * 9f) * (1f - v) }) { _, _ -> paint(icing) }; for (i in 0 until 13) { val a = i * TAU / 13f + 0.1f; val l = 0.030f + 0.045f * SN.hash(i, 2, 2); pebble(sin(a) * 0.231f, 0.188f - l * 0.7f, cos(a) * 0.231f, 0.026f, l, 0.018f, 10, 10, 2.4f) } }
            wild(SMOOTH, 0.18f) { for (i in 0 until 9) { val a = i * TAU / 9f; paint(icing); for (q in 0..2) pebble(sin(a) * 0.165f, 0.236f + q * 0.016f, cos(a) * 0.165f, 0.034f - q * 0.010f, 0.013f, 0.034f - q * 0.010f, 8, 12) } }
            for (i in 0 until 9) { val a = i * TAU / 9f; berry(sin(a) * 0.165f, 0.292f, cos(a) * 0.165f, 0.030f, i) }; berry(0f, 0.262f, 0f, 0.045f, 11); for (i in 0..2) berry(sin(i * 2.1f) * 0.065f, 0.250f, cos(i * 2.1f) * 0.065f, 0.034f, 20 + i) }
        candle = take { wild(SMOOTH, 0.2f) { val p = nv; spun(floatArrayOf(0f, 0.11f, 0.115f), floatArrayOf(0.011f, 0.011f, 0f), 12, null) { u, v -> paint(if (((u + v * 3f) * 2f) % 1f < 0.5f) rgb(0xF6EFE2) else rgb(0xE07A5E)) }; if (p < 0) paint(cream); paint(rgb(0x4A3A30)); rope(floatArrayOf(0f, 0.11f, 0f, 0.002f, 0.13f, 0f), 0.002f, 0.002f, 5, 2) }; wild(SMOOTH, 0f, 1.6f) { paint(rgb(0xFFC04A)); pebble(0f, 0.156f, 0f, 0.013f, 0.026f, 0.013f, 10, 10, 2f, 0.5f) } }
        crumbs = take { wild(CLOTH, 0f) { for (i in 0 until 34) { val a = rnd.nextFloat() * TAU; val r = 0.20f * sqrt(rnd.nextFloat()); val s = 0.006f + 0.012f * rnd.nextFloat(); paint(if (i % 4 == 0) rgb(0xFBF1E2) else rgb(0xD9A25C)); pebble(sin(a) * r, s * 0.6f, cos(a) * r, s, s * 0.7f, s * 0.8f, 5, 7) } } }

        // ---- le petit mot du farceur : plié en deux, puis ouvert
        fun paper(open: Float) = take { for (side in intArrayOf(-1, 1)) for (f in intArrayOf(-1, 1)) wild(SMOOTH, 0.02f) { sheet(7, 7, floatArrayOf(0f, f.toFloat(), 0.2f), { u, v, r -> val w = (v + 1f) / 2f; val x = side * w * 0.105f; r[0] = x * open; r[1] = w * 0.105f * sqrt(max(0f, 1f - open * open)) + 0.002f * f + 0.004f * sin(u * 5f + w * 4f); r[2] = (u - 0.5f) * 0.15f }) { u, _ -> paint(rgb(0xF7EDD6), if (abs((u * 7f) % 1f - 0.5f) < 0.10f && f > 0) 0.70f else 1f, 0.9f) } }; wild(SMOOTH, 0.05f, 0.1f) { paint(rgb(0xB8443A)); pebble(0.03f, 0.055f, 0.03f, 0.016f, 0.006f, 0.016f, 6, 12) } }
        note = paper(0.55f); noteOpen = paper(0.98f)

        // ---- ce qui sort des mauvaises cachettes
        jokes = mapOf(Joke.FROG to take { frog() }, Joke.SOCK to take { sock() }, Joke.SNAIL to take { snail() }, Joke.SPOON to take { wild(SMOOTH, 0.6f) { paint(rgb(0xC9CDD2)); rope(floatArrayOf(0f, -0.20f, 0f, 0f, -0.05f, 0.01f, 0f, 0.10f, 0f), 0.013f, 0.010f, 8, 4); pebble(0f, 0.165f, 0.006f, 0.052f, 0.075f, 0.016f, 12, 18) { _, _, z -> paint(rgb(0xC9CDD2), if (z > 0.2f) 0.78f else 1f) } } })

        // ---- dehors : mousse, racines, fougères
        ground = take { val rr = floatArrayOf(0f, 1f, 2f, 2.6f, 3.2f, 4f, 5f, 6.5f, 8.5f, 11f, 24f); val n = 64; val p = FloatArray(rr.size * (n + 1) * 3); val ref = FloatArray(p.size) { if (it % 3 == 1) 1f else 0f }; val cl = FloatArray(rr.size * (n + 1) * 4); for (i in rr.indices) for (j in 0..n) { val a = (j % n) * TAU / n; val x = sin(a) * rr[i]; val z = cos(a) * rr[i]; val k = i * (n + 1) + j; p[k * 3] = x; p[k * 3 + 1] = land(x, z); p[k * 3 + 2] = z; cl[k * 4] = sstep(1.0f, 0.35f, abs(x - 0.25f * sin(z * 1.3f))) * sstep(0.4f, 1.2f, z) * 0.95f; cl[k * 4 + 3] = 0.5f + 0.5f * sstep(0.7f, 1.6f, sqrt(x * x * 0.2f + max(0f, z) * max(0f, z))) }
            grid(rr.size, n + 1, p, FloatArray(rr.size * (n + 1) * 2), ref, cl, true) }
        outside = take { for (i in 0 until 13) { val x = -2.6f + i * 0.43f + 0.1f * rnd.nextFloat(); if (abs(x) < 0.5f) continue; val z = 1.10f + 0.20f * rnd.nextFloat() + 0.05f * abs(x); val s = 0.09f + 0.12f * rnd.nextFloat(); wild(STONE, 0.08f) { paint(rgb(0x7C8078), 0.85f + 0.3f * rnd.nextFloat()); at(x, land(x, z) + s * 0.25f, z, rnd.nextInt(90).toFloat()) { pebble(0f, 0f, 0f, s * 1.3f, s * 0.75f, s, 8, 14, 3f) } } }
            for ((x, z, h) in listOf(Triple(-1.9f, 1.45f, 0.17f), Triple(-1.75f, 1.55f, 0.11f), Triple(2.05f, 1.5f, 0.15f), Triple(2.2f, 1.42f, 0.10f), Triple(-3.1f, 1.2f, 0.2f), Triple(3.2f, 1.1f, 0.2f))) at(x, land(x, z), z) { shroom(h, h * 0.62f, rgb(0xC9553A), h > 0.13f, 18) }
            // la marche du seuil
            at(0.05f, -0.07f, 1.12f) { wild(STONE, 0.10f) { pebble(0f, 0f, 0f, 0.62f, 0.075f, 0.20f, 10, 30, 3.4f) { _, y, _ -> paint(rgb(0x8A857C), 1f, 0.6f + 0.4f * sstep(-0.4f, 0.5f, y)) } } } }
        greens = take { val lf = rgb(0x7DA03E); val df = rgb(0x2F5430); for ((q, x, z) in listOf(Triple(0.85f, -2.95f, 0.95f), Triple(0.8f, 3.0f, 0.9f), Triple(1.05f, -3.9f, 0.3f), Triple(1.0f, 4.1f, 0.2f), Triple(0.55f, -2.35f, 1.35f), Triple(0.5f, 2.5f, 1.4f), Triple(1.1f, -5.2f, -0.6f), Triple(1.15f, 5.4f, -0.7f), Triple(1.2f, -6.6f, -1.8f), Triple(1.2f, 6.8f, -1.9f))) for (i in 0 until 7) { push(); translate(x, land(x, z) - 0.03f, z); rotate(i * 51f + 20f * rnd.nextFloat(), 0f, 1f, 0f); rotate(-(26f + 28f * rnd.nextFloat()), 1f, 0f, 0f); frond(q * (0.8f + 0.4f * rnd.nextFloat()), q * 0.27f, if (abs(x) > 4.5f) 9 else 13, if (abs(x) > 4.5f) 1 else 2, 0.42f, 0.05f, lf, df, 0.14f, 0.008f, i); pop() }
            // du lierre sur la lèvre d'écorce
            wild(LEAF, 0.16f) { for (i in 0 until 190) { val left = i % 3 != 0; val t = rnd.nextFloat(); val a = if (left) PIF * (0.62f + 0.38f * t) else PIF * (0.30f * t); val d = 0.10f + 0.50f * rnd.nextFloat() * rnd.nextFloat() + 0.05f; val low = if (left) t > 0.86f else t < 0.08f; val drop = if (low) 1.3f * rnd.nextFloat() else 0f; push(); translate((2.2f + d) * cos(a), 1.5f + (2.05f + d) * sin(a) - drop, 1.05f + 0.05f * rnd.nextFloat() - 0.10f * d); rotate(150f + 60f * rnd.nextFloat(), 0f, 0f, 1f); rotate(-(15f + 35f * rnd.nextFloat()), 1f, 0f, 0f); paintMix(rgb(0x2E4E2C), rgb(0x7A9E46), rnd.nextFloat()); val l = 0.10f + 0.08f * rnd.nextFloat(); leaflet(l, l * 0.46f, 0.3f, 0.35f); pop() } }
            wild(LEAF, 0.12f) { for (i in 0 until 240) { val x = (if (i % 2 == 0) -1f else 1f) * (0.75f + 3.8f * rnd.nextFloat()); val z = 1.15f + 1.5f * rnd.nextFloat() - 0.10f * abs(x); val h = 0.08f + 0.12f * rnd.nextFloat(); push(); translate(x, land(x, z) - 0.01f, z); rotate(360f * rnd.nextFloat(), 0f, 1f, 0f); rotate(12f + 26f * rnd.nextFloat(), 1f, 0f, 0f); paintMix(rgb(0x4B6A28), rgb(0x9CB648), rnd.nextFloat()); leaflet(h, 0.010f, 0.2f, 0.5f); pop() } } }
        POT = take { wild(SMOOTH, 0.42f) { turned(floatArrayOf(0f, 0.012f, 0.06f, 0.16f, 0.26f, 0.285f, 0.29f), floatArrayOf(0f, 0.125f, 0.175f, 0.205f, 0.180f, 0.185f, 0.165f), 44, 30) { _, v -> if (v in 0.42f..0.56f) paint(rgb(0xF0E2C6)) else paint(rgb(0x3F6F88), 0.92f + 0.12f * v) } }; wild(SMOOTH, 0f) { paint(rgb(0x1E1A18)); drum(0f, 0.24f, 0f, 0.160f, 0.03f, 0.005f, 30) }; wild(SMOOTH, 0.42f) { paint(rgb(0x3F6F88)); for (e in intArrayOf(-1, 1)) rope(floatArrayOf(e * 0.185f, 0.215f, 0f, e * 0.245f, 0.205f, 0f, e * 0.245f, 0.150f, 0f, e * 0.200f, 0.135f, 0f), 0.016f, 0.016f, 8, 5) } }
        BASKET = take { wicker(0.30f, false) }
        all = listOf(shell, face, floor, fittings, shelf, table, outside, ground, greens, window, pane, curtain, curtainR, ovenDoor, embers, doorL, drawer, potLid, basketLid, rug, skirt, lamp, cake, stand, candle, crumbs, note, noteOpen, POT, BASKET) + jokes.values
    }

    private fun land(x: Float, z: Float) = -0.13f + 0.10f * (SN.fbm(x * 0.7f + 30f, z * 0.7f + 30f, 3, 6) - 0.5f) * sstep(1f, 3f, sqrt(x * x + z * z))

    // ------------------------------------------------------------------ petites pièces
    /** Un disque épais et bombé, plat dans le plan xy, un peu plus haut que large vers le haut ([rise]). */
    private fun MB.disc(r: Float, rise: Float, thick: Float = 0.012f) { val n = 40; val rr = floatArrayOf(0f, 0.5f, 0.9f, 0.98f, 1f, 1f); val zz = floatArrayOf(1f, 1f, 1f, 0.8f, 0.3f, -0.5f); val p = FloatArray(rr.size * (n + 1) * 3); val ref = FloatArray(p.size); for (i in rr.indices) for (j in 0..n) { val a = (j % n) * TAU / n; val k = (i * (n + 1) + j) * 3; p[k] = sin(a) * r * rr[i]; p[k + 1] = cos(a) * r * rr[i] * (if (cos(a) < 0f) 0.55f + rise else 1f); p[k + 2] = thick * zz[i]; ref[k] = sin(a) * (if (i > 3) 1f else 0f); ref[k + 1] = cos(a) * (if (i > 3) 1f else 0f); ref[k + 2] = 1f }; grid(rr.size, n + 1, p, FloatArray(rr.size * (n + 1) * 2), ref, null, true) }
    /** Un creux sombre, dans le plan xy. */
    private fun MB.hole(x: Float, y: Float, z: Float, w: Float, h: Float) = wild(SMOOTH, 0f) { paint(rgb(0x2A1A10)); brick(x, y, z, w, h, 0.004f, 0.003f) }
    private fun MB.carve(x: Float, y: Float, z: Float, s: Float) = wild(LEAF, 0.10f) { for (i in 0 until 5) { push(); translate(x, y - s * 0.45f, z); rotate((i - 2) * 42f, 0f, 0f, 1f); paint(rgb(0x7E9150), 0.95f); leaf(s * (1.15f - 0.16f * abs(i - 2)), s * 0.24f, 0.25f, 0.05f); pop() } }
    private fun MB.arc(x: Float, y: Float, z: Float) = wild(WOOD, 0.12f) { paint(walnut); val p = FloatArray(13 * 3); for (i in 0..12) { val t = i / 6f - 1f; p[i * 3] = x + t * 0.46f; p[i * 3 + 1] = y + 0.10f * (1f - t * t); p[i * 3 + 2] = z + 0.13f }; rope(p, 0.022f, 0.022f, 10, 2) }
    /** Porte d'armoire : charnière à gauche de l'origine de x, vers +x. */
    private fun MB.leafDoor(x: Float, y: Float, z: Float, k: Float) { push(); translate(x, y, z); board(0.20f, 0f, 0.012f, 0.195f, 0.545f, 0.016f, honey, 0.012f, 0.14f); board(0.20f, 0.25f, 0.026f, 0.135f, 0.20f, 0.010f, pale, 0.012f, 0.14f); board(0.20f, -0.25f, 0.026f, 0.135f, 0.20f, 0.010f, pale, 0.012f, 0.14f); carve(0.20f, 0.25f, 0.040f, 0.085f); wild(SMOOTH, 0.55f) { paint(brass, k); pebble(0.355f, 0f, 0.046f, 0.020f, 0.020f, 0.020f, 10, 12) }; pop() }
    private fun MB.jar(x: Float, y: Float, z: Float, r: Float, h: Float, jam: FloatArray, cap: FloatArray) = at(x, y, z) { wild(SMOOTH, 0.55f, 0.02f) { turned(floatArrayOf(0f, 0.004f, h * 0.1f, h * 0.7f, h * 0.86f, h * 0.90f), floatArrayOf(0f, r * 0.88f, r, r, r * 0.80f, r * 0.76f), 26, 18) { _, v -> if (v > 0.80f) paint(rgb(0xE6E2D4)) else paint(jam, 0.85f + 0.3f * v) } }
        wild(CLOTH, 0f) { spun(floatArrayOf(h * 0.74f, h * 0.90f, h * 1.02f, h * 1.05f), floatArrayOf(r * 1.12f, r * 0.90f, r * 0.78f, 0f), 30, { u, v -> 1f + 0.10f * sin(u * TAU * 10f) * (1f - v) }) { u, _ -> paint(cap, 0.86f + 0.14f * sin(u * TAU * 10f)) } }; wild(CLOTH, 0f) { paint(rgb(0xB8443A)); drum(0f, h * 0.87f, 0f, r * 0.94f, h * 0.05f, 0.004f, 24) }
        wild(SMOOTH, 0.02f) { paint(cream); brick(0f, h * 0.42f, r * 0.985f, r * 0.42f, h * 0.15f, 0.006f, 0.004f) } }
    private fun MB.plate(x: Float, y: Float, z: Float, r: Float, c: FloatArray) = at(x, y + r, z) { push(); rotate(78f, 1f, 0f, 0f); wild(SMOOTH, 0.40f) { spun(floatArrayOf(-0.014f, 0.004f, 0.012f, 0.002f, -0.002f), floatArrayOf(r * 0.6f, r, r * 0.98f, r * 0.62f, 0f), 40, null) { _, v -> if (v in 0.2f..0.62f) paint(c) else paint(rgb(0xF2EADA)) } }; pop() }
    private fun MB.mug(x: Float, y: Float, z: Float, c: FloatArray) = at(x, y, z) { wild(SMOOTH, 0.40f) { paint(c); turned(floatArrayOf(0f, 0.004f, 0.05f, 0.10f, 0.104f, 0.098f), floatArrayOf(0f, 0.044f, 0.050f, 0.048f, 0.045f, 0.040f), 24, 16); rope(floatArrayOf(0.046f, 0.078f, 0f, 0.078f, 0.072f, 0f, 0.078f, 0.036f, 0f, 0.046f, 0.026f, 0f), 0.008f, 0.008f, 8, 5) } }
    private fun MB.pan(x: Float, y: Float, z: Float, r: Float, c: FloatArray) = at(x, y, z) { wild(SMOOTH, 0.55f) { paint(c); rope(floatArrayOf(0f, 0f, 0f, 0f, -0.09f, 0f, 0f, -0.15f, 0f), 0.010f, 0.012f, 8, 3); push(); translate(0f, -0.15f - r * 0.95f, 0f); rotate(90f, 1f, 0f, 0f); spun(floatArrayOf(-0.03f, -0.028f, 0.02f, 0.022f, -0.016f, -0.018f), floatArrayOf(0f, r * 0.9f, r, r * 0.93f, r * 0.84f, 0f), 34, null) { _, v -> paint(c, if (v > 0.7f) 0.7f else 1f) }; pop() } }
    private fun MB.stool() { wild(WOOD, 0.16f) { for (i in 0..2) { val a = i * TAU / 3f; paint(walnut); rope(floatArrayOf(sin(a) * 0.17f, 0f, cos(a) * 0.17f, sin(a) * 0.12f, 0.18f, cos(a) * 0.12f, sin(a) * 0.09f, 0.34f, cos(a) * 0.09f), 0.022f, 0.026f, 10, 3) }; paint(honey); drum(0f, 0.33f, 0f, 0.21f, 0.05f, 0.018f, 40) { _, _ -> paint(honey) } }; wild(CLOTH, 0f) { pebble(0f, 0.395f, 0f, 0.19f, 0.035f, 0.19f, 12, 26, 2.6f) { x, _, z -> paint(if (sin(atan2(x, z) * 6f) > 0f) rgb(0xB8493C) else rgb(0xE3CFA6)) } } }
    private fun MB.bunch(i: Int) { val c = listOf(rgb(0x8E7FB5), rgb(0x7E9A5A), rgb(0xC98A5A), rgb(0xB9584A), rgb(0x9AA85E))[i]; wild(LEAF, 0.05f) { for (q in 0 until 26) { val a = rnd.nextFloat() * TAU; push(); translate(0f, 0.06f, 0f); rotate(a * 57.3f, 0f, 1f, 0f); rotate(180f - 6f - 16f * rnd.nextFloat(), 1f, 0f, 0f); paint(if (q % 3 == 0) c else rgb(0x73864E), 0.75f + 0.4f * rnd.nextFloat()); leaflet(0.20f + 0.09f * rnd.nextFloat(), 0.012f, 0.3f, 0.12f); pop() }; for (q in 0 until 16) { val a = rnd.nextFloat() * TAU; val r = 0.055f * rnd.nextFloat(); paint(c, 0.85f + 0.3f * rnd.nextFloat()); pebble(sin(a) * r, -0.17f - 0.07f * rnd.nextFloat(), cos(a) * r, 0.016f, 0.020f, 0.016f, 6, 8) } }; wild(CLOTH, 0f) { paint(rgb(0xD8C6A2)); drum(0f, 0.02f, 0f, 0.026f, 0.035f, 0.008f, 14) } }
    private fun MB.berry(x: Float, y: Float, z: Float, r: Float, k: Int) { wild(SMOOTH, 0.45f) { pebble(x, y, z, r, r * 1.15f, r, 14, 18, 2f, 0f) { a, c, d -> val seed = SN.vn(atan2(a, d) * 6f + k, c * 7f, 5); paint(rgb(0xC62A2C), if (seed > 0.72f) 1.35f else 0.95f) } }; wild(LEAF, 0.1f) { for (i in 0 until 5) { push(); translate(x, y + r * 0.95f, z); rotate(i * 72f + k * 20f, 0f, 1f, 0f); rotate(68f, 1f, 0f, 0f); paint(rgb(0x6E9A3C)); leaflet(r * 0.8f, r * 0.2f, 0.3f, 0.3f); pop() } } }
    /** Vannerie : brins croisés autour d'un panier rond ; [lid] : le couvercle. */
    private fun MB.wicker(r: Float, lid: Boolean) { val straw = rgb(0xC99A58); val dark = rgb(0x9A6E3A)
        if (lid) { for (i in 0 until 9) { val q = r * 1.04f * (i + 0.6f) / 9f; val h = 0.075f * (1f - (q / r / 1.04f).pow(2)); val m = max(10, 6 * i + 8); val p = FloatArray((m + 1) * 3); for (j in 0..m) { val a = j * TAU / m; p[j * 3] = sin(a) * q; p[j * 3 + 1] = h + 0.005f * sin(a * m / 2f); p[j * 3 + 2] = cos(a) * q + r }; wild(CLOTH, 0.05f) { paint(if (i % 2 == 0) straw else dark, 0.95f); rope(p, 0.019f, 0.019f, 6, 1) } }; wild(CLOTH, 0.05f) { paint(dark); pebble(0f, 0.095f, r, 0.034f, 0.026f, 0.034f, 8, 12) } }
        else { for (i in 0 until 11) { val y = 0.015f + i * 0.029f; val q = r * (0.80f + 0.24f * sin((i / 10f) * 1.9f)); val m = 40; val p = FloatArray((m + 1) * 3); for (j in 0..m) { val a = j * TAU / m; val e = q + 0.013f * (if ((i + j) % 2 == 0) 1f else -1f) * (if (i == 10) 0f else 1f); p[j * 3] = sin(a) * e; p[j * 3 + 1] = y; p[j * 3 + 2] = cos(a) * e }; wild(CLOTH, 0.05f) { val s = nv; paint(if (i == 10) dark else straw); rope(p, if (i == 10) 0.024f else 0.0165f, if (i == 10) 0.024f else 0.0165f, 6, 1); for (k in s until nv) v[k * 12 + 11] = 0.55f + 0.45f * sstep(0f, 0.2f, v[k * 12 + 1]) } }
            wild(SMOOTH, 0f) { paint(rgb(0x3A2616)); drum(0f, 0.01f, 0f, r * 0.84f, 0.20f, 0.02f, 28) } } }
    private fun MB.frog() { val g = rgb(0x6FA03E); val l = rgb(0xDDE4A8); wild(SMOOTH, 0.40f) { pebble(0f, 0.075f, 0f, 0.105f, 0.080f, 0.110f, 16, 22) { _, y, z -> paintMix(g, l, sstep(0.1f, -0.5f, y - z * 0.4f)) }; pebble(0f, 0.135f, 0.055f, 0.085f, 0.058f, 0.075f, 14, 20) { _, y, _ -> paintMix(g, l, sstep(-0.1f, -0.6f, y)) }
            for (e in intArrayOf(-1, 1)) { paint(g); pebble(e * 0.050f, 0.185f, 0.060f, 0.031f, 0.031f, 0.030f, 10, 14); pebble(e * 0.115f, 0.045f, -0.02f, 0.045f, 0.045f, 0.075f, 10, 14); pebble(e * 0.115f, 0.010f, 0.060f, 0.045f, 0.011f, 0.040f, 6, 12); rope(floatArrayOf(e * 0.075f, 0.075f, 0.075f, e * 0.085f, 0.035f, 0.105f, e * 0.075f, 0.010f, 0.120f), 0.016f, 0.014f, 8, 3); paint(rgb(0xF6F0DC)); pebble(e * 0.052f, 0.190f, 0.078f, 0.022f, 0.022f, 0.016f, 10, 12); paint(rgb(0x1A1814)); pebble(e * 0.052f, 0.190f, 0.090f, 0.012f, 0.013f, 0.007f, 8, 10) }; paint(rgb(0x4E6E2C)); rope(floatArrayOf(-0.055f, 0.128f, 0.118f, 0f, 0.112f, 0.134f, 0.055f, 0.128f, 0.118f), 0.0035f, 0.0035f, 5, 4) } }
    private fun MB.sock() { val c = rgb(0xE0B04A); val s = rgb(0xB8493C); wild(CLOTH, 0f) { val k = nv; rope(floatArrayOf(0f, 0.20f, 0f, 0f, 0.10f, 0f, 0.004f, 0.02f, 0.006f, 0.035f, -0.045f, 0.014f, 0.12f, -0.060f, 0.02f), 0.050f, 0.046f, 18, 7); for (i in k until nv) { val y = v[i * 12 + 1]; val x = v[i * 12]; val z = v[i * 12 + 2]; val band = ((y - x * 0.4f + 1f) * 14f).toInt() % 2 == 0; val q = if (y > 0.165f || x > 0.125f) s else if (band) c else rgb(0xF0E2C6); v[i * 12 + 8] = q[0]; v[i * 12 + 9] = q[1]; v[i * 12 + 10] = q[2]; if (z > 9f) v[i * 12 + 11] = 1f } } }
    private fun MB.snail() { val body = rgb(0xD8B48C); val sh = rgb(0xB06A44); wild(SMOOTH, 0.35f) { paint(body); rope(floatArrayOf(-0.13f, 0.014f, 0f, -0.04f, 0.024f, 0f, 0.06f, 0.026f, 0f, 0.12f, 0.055f, 0f, 0.135f, 0.105f, 0f), 0.012f, 0.028f, 12, 5); for (e in intArrayOf(-1, 1)) { rope(floatArrayOf(0.14f, 0.12f, e * 0.010f, 0.155f, 0.155f, e * 0.020f, 0.165f, 0.180f, e * 0.026f), 0.005f, 0.004f, 6, 3); paint(rgb(0x2A221C)); pebble(0.166f, 0.186f, e * 0.027f, 0.009f, 0.009f, 0.009f, 6, 8); paint(body) } }
        wild(SMOOTH, 0.30f) { val n = 60; val p = FloatArray((n + 1) * 3); for (i in 0..n) { val t = i / n.toFloat(); val a = t * TAU * 2.4f; val r = 0.078f * (1f - 0.86f * t); p[i * 3] = -0.02f + cos(a) * r; p[i * 3 + 1] = 0.100f + sin(a) * r; p[i * 3 + 2] = 0.012f * t }; val k = nv; paint(sh); rope(p, 0.036f, 0.020f, 12, 1); for (i in k until nv) { val f = 0.82f + 0.3f * sstep(0f, 0.03f, abs(v[i * 12 + 2])); for (e in 8..10) v[i * 12 + e] *= f } } }

    // ------------------------------------------------------------------ une image
    private val m = FloatArray(16)
    private inline fun set(block: () -> Unit): FloatArray { Matrix.setIdentityM(m, 0); block(); return m }
    private fun mv(x: Float, y: Float, z: Float) = Matrix.translateM(m, 0, x, y, z)
    private fun turn(a: Float, x: Float, y: Float, z: Float) = Matrix.rotateM(m, 0, a, x, y, z)
    private fun scl(x: Float, y: Float = x, z: Float = x) = Matrix.scaleM(m, 0, x, y, z)

    /** Où regarder pour trouver cette cachette (x, y, z), et sa taille. */
    fun spot(s: Spot): FloatArray = when (s) { Spot.TABLE -> floatArrayOf(TX, 0.36f, TZ + 0.45f, 0.42f); Spot.RUG -> floatArrayOf(RX, 0.02f, RZ, 0.42f); Spot.BASKET -> floatArrayOf(BX, 0.24f, BZ, 0.34f); Spot.OVEN -> floatArrayOf(OX - 0.26f, 0.45f, OZ + 0.48f, 0.42f); Spot.POT -> floatArrayOf(PX, 0.98f, PZ, 0.27f); Spot.CUPBOARD -> floatArrayOf(CX + 0.06f, 0.78f, CZ + 0.28f, 0.48f); Spot.DRAWER -> floatArrayOf(0.70f, 0.58f, -1.56f, 0.30f); Spot.CURTAIN -> { val p = wall(WA, WY, 0.2f); floatArrayOf(p[0] - 0.28f, WY, p[1], 0.42f) } }
    /** D'où sort ce qui était caché là. */
    fun mouth(s: Spot): FloatArray = when (s) { Spot.TABLE -> floatArrayOf(TX + 0.05f, 0.14f, TZ + 0.62f); Spot.RUG -> floatArrayOf(RX, 0.05f, RZ + 0.10f); Spot.BASKET -> floatArrayOf(BX, 0.34f, BZ); Spot.OVEN -> floatArrayOf(OX - 0.36f, 0.42f, OZ + 0.62f); Spot.POT -> floatArrayOf(PX, 1.14f, PZ); Spot.CUPBOARD -> floatArrayOf(-1.42f, 0.72f, -0.32f); Spot.DRAWER -> floatArrayOf(0.70f, 0.66f, -1.42f); Spot.CURTAIN -> { val p = wall(WA, WY, 0.26f); floatArrayOf(p[0] - 0.22f, WY - 0.05f, p[1]) } }

    /** Le jour de la fenêtre et la lampe à lucioles ; [lit] : la lampe (0..1). */
    fun light(l: com.goodbrainrot.app.ui.toy.ToyLight, away: Float, lit: Float) {
        ForestLight.indoor(l, away, lit); l.spot(0, LX, LY + 0.75f, LZ + 0.35f, LX + 0.15f, 0.3f, LZ + 0.1f, 1.12f, 1.5f * lit, 0.92f * lit, 0.40f * lit)
        l.spot(1, OX - 0.35f, 0.9f, OZ + 1.5f, OX, 0.4f, OZ, 0.7f, 0.30f * lit, 0.12f * lit, 0.04f * lit)
    }
    /** [open] : ouverture de chaque cachette (0..1), [lit] : lumière de la lampe (0..1). */
    fun draw(g: ToyScene, t: Float, open: FloatArray, lit: Float) {
        val id = ToyScene.IDENT; fun o(s: Spot) = open[s.ordinal].coerceIn(0f, 1.15f)
        g.put(table, id, 0f, true, false); g.put(skirt, set { mv(TX, 0.62f, TZ); val k = 1f - 0.72f * o(Spot.TABLE); scl(1f + 0.05f * o(Spot.TABLE), k, 1f + 0.05f * o(Spot.TABLE)) }, 0f, true, false).twoSided = true
        g.put(BASKET, set { mv(BX, 0f, BZ) }, 0f, true, false); g.put(basketLid, set { mv(BX, 0.315f, BZ - 0.30f); turn(-78f * o(Spot.BASKET), 1f, 0f, 0f) }, 0f, true, false)
        g.put(rug, set { mv(RX, 0.002f, RZ - 0.50f); turn(-64f * o(Spot.RUG), 1f, 0f, 0f); mv(0f, 0f, 0.50f) }, 0f, true, false).twoSided = true
        g.put(fittings, id, 0f, true, false)
        g.put(ovenDoor, set { mv(OX, 0f, OZ); turn(OA, 0f, 1f, 0f); mv(-0.235f, 0.42f, 0.618f); turn(-108f * o(Spot.OVEN), 0f, 1f, 0f) }, 0f, true, false); if (o(Spot.OVEN) > 0.02f) { val e = g.put(embers, set { mv(OX, 0f, OZ); turn(OA, 0f, 1f, 0f); mv(0f, 0.315f, 0.635f) }, 0f, false, false); e.glow = (0.10f + 0.12f * sin(t * 3.1f) + 0.08f * sin(t * 7.3f)) * o(Spot.OVEN) }
        g.put(doorL, set { mv(CX, 0f, CZ); turn(CA, 0f, 1f, 0f); mv(-0.415f, 0.74f, 0.205f); turn(-104f * o(Spot.CUPBOARD), 0f, 1f, 0f) }, 0f, true, false)
        g.put(drawer, set { mv(0.72f, 0f, -1.78f); turn(-8f, 0f, 1f, 0f); mv(0f, 0.60f, 0.225f + 0.24f * o(Spot.DRAWER)) }, 0f, true, false)
        g.put(POT, set { mv(PX, 0.82f, PZ) }, 0f, true, false); g.put(potLid, set { val k = o(Spot.POT); mv(PX + 0.16f * k, 1.105f + 0.13f * k, PZ); turn(-52f * k, 0f, 0f, 1f) }, 0f, true, false)
        g.put(shelf, id, 0f, true, false).twoSided = true
        g.put(window, id, 0f, false, false); val w = g.put(pane, id, 0f, false, false); w.glow = -0.50f * (1f - lit); w.twoSided = true
        val wp = wall(WA, WY, 0.11f); for (q in 0..1) { val k = if (q == 0) o(Spot.CURTAIN) else 0f; g.put(if (q == 0) curtain else curtainR, set { mv(wp[0], WY + 0.57f, wp[1]); turn(wp[2], 0f, 1f, 0f); mv((if (q == 0) -1f else 1f) * (0.40f + 0.16f * k), 0f, 0.13f); turn(1.2f * sin(t * 0.8f + q), 0f, 0f, 1f); scl(1f - 0.45f * k, 1f, 1f + 0.8f * k) }, 0f, false, false).twoSided = true }
        val l = g.put(lamp, set { mv(LX, 3.5f, LZ); turn(2.2f * sin(t * 0.9f), 0f, 0f, 1f); mv(0f, LY - 3.5f, 0f) }, 0f, false, false); l.glow = -0.46f * (1f - lit) + 0.05f * sin(t * 5f) * lit
        g.put(floor, set { scl(1f / PLANK) }, 0f, false, false); g.put(shell, set { scl(1f / WALL) }, 0f, false, false).twoSided = true; val f = g.put(face, set { scl(1f / RIND) }, 0f, false, false); f.twoSided = true; f.kind = 5f
        g.put(outside, id, 0f, false, false); g.put(greens, id, 0f, false, false).let { it.twoSided = true; it.kind = 5f }; g.put(ground, id, 0f, false, false).kind = 6f
    }
    /** Le gâteau, son plat, les miettes : [size] du gâteau (0 : parti), [candles] allumées. */
    fun drawCake(g: ToyScene, x: Float, y: Float, z: Float, spin: Float, size: Float, candles: Int, plate: Boolean, t: Float) {
        if (plate) { g.put(stand, set { mv(x, y, z) }, 0f, true, false); if (size < 0.5f) g.put(crumbs, set { mv(x, y + 0.162f, z) }, 0f, false, false) }
        if (size > 0.02f) { val h = y + (if (plate) 0.160f else 0f); g.put(cake, set { mv(x, h, z); turn(spin, 0f, 1f, 0f); scl(size) }, 0f, true, false)
            for (i in 0 until candles) { val a = i * TAU / 6f + 0.35f; val c = g.put(candle, set { mv(x, h, z); turn(spin, 0f, 1f, 0f); scl(size); mv(sin(a) * 0.105f, 0.228f, cos(a) * 0.105f) }, 0f, false, false); c.glow = 0.12f * sin(t * 9f + i * 2f) } }
    }
    fun drawJoke(g: ToyScene, j: Joke, x: Float, y: Float, z: Float, yaw: Float, tilt: Float, size: Float) { val q = jokes[j] ?: return; g.put(q, set { mv(x, y, z); turn(yaw, 0f, 1f, 0f); turn(tilt, 0f, 0f, 1f); scl(size) }, 0f, true, false).twoSided = true }
    fun drawNote(g: ToyScene, x: Float, y: Float, z: Float, yaw: Float, tilt: Float, open: Boolean, size: Float) { g.put(if (open) noteOpen else note, set { mv(x, y, z); turn(yaw, 0f, 1f, 0f); turn(tilt, 1f, 0f, 0f); scl(size) }, 0f, true, false).twoSided = true }

    companion object {
        // table, tapis, panier, four, armoire, pot, lampe, fenêtre
        const val TX = -0.42f; const val TZ = -0.42f; const val TR = 0.58f; const val RX = 0.18f; const val RZ = 0.52f; const val BX = 1.42f; const val BZ = 0.24f
        const val OX = 1.62f; const val OZ = -1.12f; const val OA = -38f; const val CX = -1.70f; const val CZ = -0.86f; const val CA = 50f; const val PX = 0.98f; const val PZ = -1.80f
        const val LX = -0.42f; const val LY = 2.02f; const val LZ = -0.42f; const val WA = 1.98f; const val WY = 1.86f
        const val TOP = 0.664f; private const val WALL = 1.7f; private const val RIND = 2.6f; private const val PLANK = 1.6f
    }
}
