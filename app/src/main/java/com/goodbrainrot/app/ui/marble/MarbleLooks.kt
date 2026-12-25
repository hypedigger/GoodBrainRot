package com.goodbrainrot.app.ui.marble

import com.goodbrainrot.app.ui.marble.Turner.P
import kotlin.math.max
import kotlin.math.min

// ===========================================================================
// « La machine à billes » — l'atelier : à quoi ressemble chaque pièce. Hêtre clair creusé en gouttière, flancs peints mats,
// laiton brossé, verre soufflé. Ce qui bouge (plateau, moulin, vis, cloche, volet, dominos, lames) est dessiné à part.
// ===========================================================================
internal class Look(val solid: Mesh, val glass: Mesh? = null, val part: Mesh? = null)

internal object Looks {
    const val BEECH = 0xD6B081; const val LIGHT = 0xD8B688; const val DARK = 0x8E6240; const val BRASS = 0xD9BC88; const val STEEL = 0xC9CCD0; const val COPPER = 0xD9A286
    const val CORAL = 0xA04A40; const val MUSTARD = 0xDDA23C; const val TEAL = 0x2F7F84; const val BLUE = 0x3F659F; const val GREEN = 0x67934F; const val PLUM = 0x8A4F78; const val CREAM = 0xEFE4CE; const val INK = 0x2D3B4B; const val ROSE = 0xDD7A8C
    val NOTE = intArrayOf(0xCB4336, 0xE27A2F, 0xEAB935, 0x74AA44, 0x2F9C90, 0x3B78C2, 0x6E57B0, 0xB44C90)
    fun paint(p: Part) = when (p) { Part.START -> CORAL; Part.RAIL -> TEAL; Part.LONG -> BLUE; Part.RAMP -> MUSTARD; Part.TURN -> CORAL; Part.JUMP -> GREEN; Part.LOOP -> CORAL; Part.SPIRAL -> TEAL; Part.TUBE -> INK; Part.FUNNEL -> PLUM; Part.SPLIT -> MUSTARD; Part.LIFT -> INK; Part.SEESAW -> GREEN; Part.MILL -> BLUE; Part.TRAMP -> CORAL; Part.PEG -> MUSTARD; Part.DOMINO -> CREAM; Part.GATE -> PLUM; Part.BELL -> INK; Part.BAR -> INK; Part.CHIMES -> INK; Part.BUCKET -> BLUE }

    /** Le profil d'un rail : une gouttière creusée dans le hêtre, des flancs peints. */
    fun rail(rgb: Int, w: Float = 0.335f, low: Float = -0.15f): List<List<P>> {
        val groove = ArrayList<P>(); val lip = 0.12f
        groove += P(w - 0.02f, lip - 0.012f, 0.7f, 0.7f, 1f, LIGHT, Mat.BEECH); groove += P(w - 0.045f, lip, 0.1f, 1f); groove += P(0.262f, lip, 0f, 1f); groove += P(0.24f, lip - 0.008f, -0.55f, 0.83f)
        for (i in 0..8) { val a = 0.88f * (1f - i / 4f); groove += P(0.30f * sn(a), 0.30f * (1f - cs(a)), -sn(a), cs(a), 0.74f + 0.2f * kotlin.math.abs(1f - i / 4f)) }
        groove += P(-0.24f, lip - 0.008f, 0.55f, 0.83f); groove += P(-0.262f, lip, 0f, 1f); groove += P(-w + 0.045f, lip, -0.1f, 1f); groove += P(-w + 0.02f, lip - 0.012f, -0.7f, 0.7f)
        val out = listOf(P(-w + 0.02f, lip - 0.012f, -0.8f, 0.6f, 1f, rgb, Mat.PAINT), P(-w, lip - 0.035f, -1f, 0.1f), P(-w, low + 0.04f, -1f, -0.1f, 0.92f), P(-w + 0.04f, low, -0.6f, -0.8f, 0.8f), P(-w + 0.08f, low, 0f, -1f, 0.72f), P(w - 0.08f, low, 0f, -1f, 0.72f), P(w - 0.04f, low, 0.6f, -0.8f, 0.8f), P(w, low + 0.04f, 1f, -0.1f, 0.92f), P(w, lip - 0.035f, 1f, 0.1f), P(w - 0.02f, lip - 0.012f, 0.8f, 0.6f))
        return listOf(groove, out)
    }
    /** À chaque raccord, une bague de hêtre : moitié sur une pièce, moitié sur l'autre, toujours la même coupe ; le joint ne s'ouvre pas. */
    private fun Turner.collars(b: Blueprint) {
        val e = 0.014f; val shape = rail(LIGHT).mapIndexed { k, st -> st.map { P(it.s + (if (k == 1 || kotlin.math.abs(it.s) > 0.27f) (if (it.s > 0f) e else -e) else 0f), it.h + (if (k == 1) (if (it.h > 0f) e * 0.6f else -e) else 0.0025f), it.ns, it.nh, it.a, LIGHT, Mat.BEECH) } }
        for (o in b.ports) if (o.dir != 0) { val d = o.dir.toFloat(); val go = if (o.out) -d else d; val l = 0.07f; val at = { k: Float -> floatArrayOf(o.x + go * k, o.y - d * go * k * SLOPE, 0f, d * SLOPE, 1f, 0f) }; val a = at(-0.002f); val c = at(l); ink(LIGHT, Mat.BEECH); val keep = u0; u0 = 0.37f; val r = Rail3(if (o.out) listOf(c, a) else listOf(a, c)); sweep(r, shape, step = r.n - 1, caps = if (o.out) 2 else 1); u0 = keep }
    }
    /** Une cheville du rail au mur, avec sa rosace peinte et sa vis de laiton. */
    private fun Turner.peg(x: Float, y: Float, rgb: Int, z: Float = -0.22f, r: Float = 0.085f) {
        ink(BEECH, Mat.BEECH); rod(x, y, WALL_Z, 2, r, z - WALL_Z); foot(x, y, rgb)
    }
    private fun Turner.foot(x: Float, y: Float, rgb: Int, r: Float = 0.21f) { ink(rgb); lathe(x, y, WALL_Z, 2, 22, r, 0f, r, 0.05f, r - 0.006f, 0.068f, r - 0.017f, 0.080f, r - 0.034f, 0.085f, 0f, 0.087f) }
    private fun Turner.under(r: Rail3, f: Float, rgb: Int) { val i = ((r.n - 1) * f).toInt() * 3; peg(r.p[i] - r.up[i] * 0.10f, r.p[i + 1] - r.up[i + 1] * 0.10f - 0.02f, rgb) }
    private fun Turner.ring(x: Float, y: Float, z: Float, ax: Int, r: Float, w: Float = 0.10f, t: Float = 0.035f, m: Mat = Mat.BRASS, rgb: Int = BRASS) { ink(rgb, m); lathe(x, y, z - (if (ax == 2) w / 2 else 0f), ax, 26, r, 0f, r + t * 0.45f, 0f, r + t * 0.8f, w * 0.08f, r + t, w * 0.26f, r + t, w * 0.74f, r + t * 0.8f, w * 0.92f, r + t * 0.45f, w, r, w) }

    private val made = HashMap<Int, Look>()
    @Synchronized fun of(p: Part, dial: Int): Look { val b = Blueprints.of(p, dial); return made.getOrPut(p.ordinal * 400000 + b.dial) { make(p, b) } }

    private fun make(p: Part, b: Blueprint): Look {
        val t = Turner(); val g = Turner(); val m = Turner(); val c = paint(p); val line = b.line
        t.u0 = p.ordinal * 1.7f; m.u0 = p.ordinal * 2.3f + 1f
        when (p) {
            Part.RAIL, Part.GATE -> { t.sweep(line!!, rail(c), step = line.n - 1, caps = 0); t.under(line, 0.5f, c); if (p == Part.GATE) { val i = line.n / 3 * 3; val x = MarbleSim.GATE_X + 0.24f; val y = -x * SLOPE; for (s in intArrayOf(-1, 1)) { t.ink(BRASS, Mat.BRASS); t.rod(x, y + 0.06f, s * 0.27f, 1, 0.035f, 0.34f, 10); t.lathe(x, y + 0.40f, s * 0.27f, 1, 12, 0f, -0.05f, 0.05f, -0.02f, 0.06f, 0.02f, 0.04f, 0.06f, 0f, 0.075f) }; if (i < 0) t.ink(c) } }
            Part.LONG -> { t.sweep(line!!, rail(c), step = line.n - 1, caps = 0); t.under(line, 0.2f, c); t.under(line, 0.8f, c) }
            Part.RAMP -> { t.sweep(line!!, rail(c), step = 1, caps = 0); t.under(line, 0.18f, c); t.under(line, 0.80f, c) }
            Part.JUMP -> { t.sweep(line!!, rail(c), step = 1, caps = 2); t.under(line, 0.30f, c); t.under(line, 0.78f, c) }
            Part.DOMINO -> {
                t.sweep(line!!, rail(TEAL), step = line.n - 1, caps = 0); t.under(line, 0.14f, TEAL); t.under(line, 0.86f, TEAL)
                for (i in 0 until Blueprints.DOMINOS) { val x = Blueprints.DOM_X + i * Blueprints.DOM_GAP; t.ink(if (i % 2 == 0) LIGHT else BEECH, Mat.BEECH); t.block(x + 0.02f, -x * SLOPE - 0.09f, -0.68f, Blueprints.DOM_GAP / 2 - 0.004f, 0.07f, 0.33f, 0.012f) }
                m.ink(0xFFFFFF); m.block(0f, Blueprints.DOM_H / 2, 0f, Blueprints.DOM_T / 2, Blueprints.DOM_H / 2, 0.27f, 0.028f)
            }
            Part.CHIMES -> {
                val w = 0.6f; t.ink(c); for (s in intArrayOf(-1, 1)) t.block(1.5f, -0.88f, s * 0.24f, 1.62f, 0.05f, 0.035f, 0.012f, -0.4636f)
                for (i in 0 until 5) for (s in intArrayOf(-1, 1)) { val x = (i + 0.5f) * w; val y = -(i + 0.5f) * w * SLOPE - i * 0.15f; t.ink(BRASS, Mat.BRASS); t.rod(x, y - 0.17f, s * 0.24f, 1, 0.028f, 0.13f, 8) }
                t.peg(0.6f, -0.42f, c, -0.24f); t.peg(2.4f, -1.32f, c, -0.24f); m.ink(0xFFFFFF); m.plate(w * 0.485f, 0.345f)
            }
            Part.BAR -> { val hw = 0.95f - b.dial * 0.045f; val a = -0.16f; for (s in intArrayOf(-1, 1)) { val x = s * hw * 0.58f; t.peg(x * cs(a) - 0.075f * sn(-a), x * sn(a) - 0.12f, c, -0.1f, 0.06f); t.ink(INK, Mat.FELT); t.rod(x * cs(a), x * sn(a) - 0.17f, -0.05f, 1, 0.05f, 0.12f, 10) }; m.ink(0xFFFFFF); m.plate(hw, 0.36f) }
            Part.START -> {
                t.sweep(line!!, rail(c), step = line.n - 1, caps = 1); t.under(line, 0.75f, c); val x = MarbleSim.START_X; val y = -x * SLOPE; val h = 0.62f + 0.49f * Blueprints.COUNTS[b.dial]
                t.peg(x, y + 0.42f, c, -0.30f); t.ring(x, y + 0.56f, 0f, 1, 0.285f, 0.14f); t.ring(x, y + h - 0.02f, 0f, 1, 0.285f, 0.08f)
                t.ink(c); t.block(-1.72f, y + 0.12f, 0f, 0.05f, 0.24f, 0.33f, 0.03f); g.ink(0xE8F2F0); g.lathe(x, y + 0.5f, 0f, 1, 28, 0.285f, 0f, 0.285f, h - 0.48f)
                t.ink(c); t.turned(x, y + h + 0.05f, 0f, 1, 26, 0.33f, 0f, 0.34f, 0.03f, 0.30f, 0.08f, 0.12f, 0.12f, 0.05f, 0.16f); t.ink(BRASS, Mat.BRASS); t.lathe(x, y + h + 0.20f, 0f, 1, 16, 0.05f, 0f, 0.09f, 0.04f, 0.09f, 0.10f, 0.05f, 0.14f, 0f, 0.15f)
            }
            Part.TURN, Part.SPIRAL -> {
                val r = line!!; t.sweep(r, rail(c), caps = 0); val cx = if (p == Part.TURN) 1.4f else 1.5f; val low = if (p == Part.TURN) -1.95f else -3.35f
                t.ink(BEECH, Mat.BEECH); t.lathe(cx, low, 0f, 1, 22, 0f, 0f, 0.20f, 0f, 0.215f, 0.018f, 0.225f, 0.05f, 0.228f, 0.085f, 0.22f, 0.12f, 0.195f, 0.145f, 0.16f, 0.17f, 0.135f, 0.20f, 0.12f, 0.24f, 0.115f, 0.30f, 0.115f, 0.35f - low); t.ink(c); t.turned(cx, 0.30f, 0f, 1, 24, 0.115f, 0f, 0.20f, 0.03f, 0.24f, 0.09f, 0.21f, 0.16f, 0.11f, 0.20f, 0.05f, 0.21f); t.ink(BRASS, Mat.BRASS); t.turned(cx, 0.50f, 0f, 1, 16, 0.05f, 0f, 0.09f, 0.05f, 0.085f, 0.11f, 0.04f, 0.15f, 0f, 0.155f)
                // des bras tiennent le rail au poteau
                var k = r.n / 6; while (k < r.n * 5 / 6) { val i = k * 3; t.ink(BRASS, Mat.BRASS); val y = r.p[i + 1] - 0.13f; val dx = r.p[i] - cx; val dz = r.p[i + 2]; if (kotlin.math.hypot(dx, dz) > Blueprints.TWIST * 0.9f) t.wire(0.028f, 8, cx, y - 0.10f, 0f, cx + dx * 0.5f, y - 0.07f, dz * 0.5f, cx + dx * 0.92f, y, dz * 0.92f); k += (r.n / 6.5f).toInt() }
                t.ink(BEECH, Mat.BEECH); t.rod(cx, low + 0.08f, WALL_Z, 2, 0.075f, -WALL_Z); t.foot(cx, low + 0.08f, c); t.ink(BEECH, Mat.BEECH); t.rod(cx, 0.36f, WALL_Z, 2, 0.06f, -WALL_Z); t.foot(cx, 0.36f, c, 0.17f)
            }
            Part.LOOP -> {
                val r = line!!; val ring = b.ring!!; val i0 = (ring[0] / r.step).toInt(); val i1 = (ring[1] / r.step).toInt(); val slim = rail(c, 0.315f, -0.10f)
                t.sweep(r, slim, caps = 0)
                val cy = -0.5f + Blueprints.LOOP_R; val o = Blueprints.LOOP_R + 0.12f
                for (a in floatArrayOf(PIF * 0.5f, PIF, PIF * 1.5f)) { val x = 2f + o * sn(a); val y = cy - o * cs(a); val z = -0.36f + 0.72f * a / (2f * PIF); t.ink(BRASS, Mat.BRASS); t.block(x, y, z, if (a == PIF) 0.10f else 0.035f, if (a == PIF) 0.035f else 0.10f, 0.34f, 0.015f); t.peg(x + 0.03f * sn(a), y - 0.03f * cs(a), c, z - 0.2f, 0.07f) }
                t.under(r, 0.05f, c); t.under(r, 0.95f, c); t.peg(2f, -0.68f, c, -0.3f)
            }
            Part.TUBE -> {
                val r = line!!; g.ink(0xDDEDEA); val pts = FloatArray(((r.n + 1) / 2) * 3); for (k in 0 until pts.size / 3) for (q in 0..2) pts[k * 3 + q] = r.c[min(r.n - 1, k * 2) * 3 + q]; g.wire(0.31f, 26, *pts)
                for (f in floatArrayOf(0.02f, 0.30f, 0.70f, 0.98f)) { val i = ((r.n - 1) * f).toInt(); t.band(r, i, 0.31f); val x = r.c[i * 3]; val y = r.c[i * 3 + 1]; t.peg(x, y, c, -0.32f, 0.07f) }
            }
            Part.FUNNEL -> {
                val w = Blueprints.FUNNEL_R; g.ink(0xE4EFEA); val pr = ArrayList<Float>(); for (i in 0..14) { val rho = 0.27f + (w - 0.27f) * i / 14f; pr += rho; pr += bowl(rho) }; g.lathe(w, 0f, 0f, 1, 44, *pr.toFloatArray()); g.lathe(w, -2.05f, 0f, 1, 26, 0.27f, 0f, 0.27f, bowl(0.27f) + 2.05f)
                t.ring(w, -0.03f, 0f, 1, w - 0.01f, 0.07f, 0.05f, Mat.COPPER, COPPER); t.ring(w, -2.06f, 0f, 1, 0.27f, 0.10f, 0.045f, Mat.COPPER, COPPER); t.ring(w, bowl(0.33f) - 0.10f, 0f, 1, 0.30f, 0.09f, 0.05f, Mat.COPPER, COPPER)
                for (s in intArrayOf(-1, 1)) t.peg(w + s * 0.62f, -0.06f, c, -w * 0.86f, 0.07f); t.peg(w, -1.72f, c, -0.33f, 0.07f)
            }
            Part.SPLIT -> {
                // un disque de hêtre, un bol en haut, deux départs, et le volet qui choisit
                t.ink(BEECH, Mat.BEECH); t.lathe(0f, -0.72f, -0.42f, 2, 48, 0f, 0f, 0.92f, 0f, 0.95f, 0.02f, 0.95f, 0.06f, 0.92f, 0.08f, 0f, 0.08f); t.ink(c); t.lathe(0f, -0.72f, -0.425f, 2, 48, 0.95f, 0f, 0.99f, 0.015f, 0.99f, 0.09f, 0.95f, 0.105f, 0.91f, 0.105f)
                t.lathe(0f, -0.12f, 0f, 1, 36, 0.29f, 0f, 0.33f, 0f, 0.36f, 0.05f, 0.62f, 0.45f, 0.63f, 0.50f, 0.585f, 0.505f, 0.31f, 0.06f, 0.29f, 0f); t.ring(0f, 0.355f, 0f, 1, 0.60f, 0.06f, 0.03f)
                for (s in intArrayOf(-1, 1)) { val r = b.guides[if (s > 0) 0 else 1]; t.sweep(r, rail(c), (r.n * 0.46f).toInt(), r.n - 1, caps = 1) }
                t.foot(0f, -0.72f, c); t.ink(BEECH, Mat.BEECH); t.rod(0f, -0.72f, WALL_Z, 2, 0.12f, -0.40f - WALL_Z); t.ink(BRASS, Mat.BRASS); t.lathe(0f, -0.78f, 0.31f, 2, 18, 0.09f, 0f, 0.09f, 0.03f, 0.05f, 0.06f, 0f, 0.065f)
                m.ink(BRASS, Mat.BRASS); m.block(0f, 0.22f, 0f, 0.026f, 0.24f, 0.26f, 0.02f); m.rod(0f, 0f, -0.34f, 2, 0.07f, 0.64f)
            }
            Part.LIFT -> {
                val h = Blueprints.LIFTS[b.dial].toFloat(); val ax = 0.95f; val az = -0.36f; val top = h + 0.5f; val r = b.guides[0]; val c0 = (b.climb!![0] / r.step).toInt(); val c1 = (b.climb[1] / r.step).toInt()
                t.sweep(r, rail(CORAL), 0, max(4, c0 - 5), caps = 2); t.sweep(r, rail(CORAL), min(r.n - 5, c1 + 6), r.n - 1, caps = 1); t.under(r, 0.02f, CORAL)
                g.ink(0xE0EEEA); val gl = 0.76f; g.lathe(ax, 0.42f, az, 1, 34, gl, 0f, gl, h - 0.36f); t.ring(ax, 0.36f, az, 1, gl - 0.01f, 0.12f); t.ring(ax, h - 0.02f, az, 1, gl - 0.01f, 0.12f)
                t.ink(c); t.lathe(ax, -0.62f, az, 1, 34, 0f, 0f, 0.80f, 0f, 0.84f, 0.05f, 0.84f, 0.22f, 0.80f, 0.27f, 0.10f, 0.27f); t.lathe(ax, top + 0.72f, az, 1, 34, 0f, 0f, 0.80f, 0f, 0.84f, 0.05f, 0.80f, 0.14f, 0.5f, 0.24f, 0.12f, 0.28f)
                t.ink(BRASS, Mat.BRASS); for (a in floatArrayOf(0.9f, 2.4f, 3.9f, 5.4f)) t.rod(ax + 0.79f * sn(a), -0.4f, az + 0.79f * cs(a), 1, 0.032f, top + 1.14f, 8); t.lathe(ax, top + 0.98f, az, 1, 16, 0.05f, 0f, 0.10f, 0.05f, 0.09f, 0.13f, 0f, 0.17f)
                var y = 0.8f; while (y < h) { t.ink(BEECH, Mat.BEECH); t.rod(ax, y, WALL_Z, 2, 0.08f, -WALL_Z + az - 0.74f); t.foot(ax, y, c); y += 3f }
                m.ink(BRASS, Mat.BRASS); m.rod(ax * 0f, -0.36f, 0f, 1, 0.09f, top + 1.05f, 14); m.helix(MarbleSim.SCREW_Y, top + 0.45f, 0.09f, 0.62f, MarbleSim.PITCH)
            }
            Part.SEESAW -> {
                val a = Blueprints.SAW_REST; val px = Blueprints.SAW * cs(a); val py = Blueprints.SAW * sn(a)
                t.ink(CORAL); for (s in intArrayOf(-1, 1)) { t.block(px - 0.16f, py - 0.36f, s * 0.43f, 0.045f, 0.36f, 0.035f, 0.02f, -0.42f); t.block(px + 0.16f, py - 0.36f, s * 0.43f, 0.045f, 0.36f, 0.035f, 0.02f, 0.42f); t.block(px, py - 0.66f, s * 0.43f, 0.36f, 0.045f, 0.04f, 0.02f) }
                t.ink(BRASS, Mat.BRASS); t.rod(px, py - 0.07f, -0.50f, 2, 0.055f, 1.0f); t.lathe(px, py - 0.07f, 0.49f, 2, 16, 0.09f, 0f, 0.09f, 0.05f, 0.05f, 0.08f, 0f, 0.085f); t.peg(px - 0.24f, py - 0.66f, CORAL, -0.40f, 0.07f); t.peg(px + 0.24f, py - 0.66f, CORAL, -0.40f, 0.07f)
                val l = Rail3(listOf(floatArrayOf(-Blueprints.SAW, 0f, 0f, 0f, 1f, 0f), floatArrayOf(Blueprints.SAW, 0f, 0f, 0f, 1f, 0f))); m.sweep(l, rail(c), step = l.n - 1)
            }
            Part.MILL -> {
                t.ink(BEECH, Mat.BEECH); t.rod(0f, 0f, WALL_Z, 2, 0.075f, 0.33f - WALL_Z); t.foot(0f, 0f, c); val r = Blueprints.MILL_R
                for (k in 0 until 4) { val a = k * PIF / 2f; m.ink(if (k % 2 == 0) CORAL else MUSTARD); m.block(cs(a) * r * 0.60f, sn(a) * r * 0.60f, 0f, r * 0.42f, 0.030f, 0.30f, 0.02f, a) }
                m.ink(c); m.lathe(0f, 0f, -0.32f, 2, 24, 0f, 0f, 0.17f, 0f, 0.19f, 0.03f, 0.19f, 0.61f, 0.17f, 0.64f, 0f, 0.64f); m.ink(BRASS, Mat.BRASS); m.lathe(0f, 0f, 0.31f, 2, 18, 0.09f, 0f, 0.09f, 0.05f, 0.05f, 0.09f, 0f, 0.10f)
            }
            Part.TRAMP -> {
                t.peg(0f, -0.22f, c, -0.3f, 0.09f); m.ink(c); m.lathe(0f, -0.36f, 0f, 1, 40, 0f, 0f, 0.62f, 0f, 0.68f, 0.05f, 0.72f, 0.20f, 0.72f, 0.30f, 0.66f, 0.33f); m.ink(BRASS, Mat.BRASS); m.ring(0f, -0.11f, 0f, 1, 0.70f, 0.09f, 0.045f)
                for (k in 0 until 10) { val a = k * PIF / 5f; m.ink(BRASS, Mat.BRASS); m.rod(0.735f * sn(a), -0.30f, 0.735f * cs(a), 1, 0.022f, 0.24f, 8) }; m.ink(CREAM, Mat.FELT); m.lathe(0f, -0.015f, 0f, 1, 40, 0.735f, -0.05f, 0.73f, 0f, 0.68f, 0.015f, 0f, 0.015f); m.ink(CORAL, Mat.FELT); m.lathe(0f, 0.002f, 0f, 1, 40, 0.42f, 0f, 0.41f, 0.004f, 0.27f, 0.004f, 0.26f, 0f)
            }
            Part.PEG -> { t.ink(BEECH, Mat.BEECH); t.rod(0f, 0f, WALL_Z, 2, 0.10f, 0.1f - WALL_Z); t.foot(0f, 0f, c, 0.19f); t.ink(c); t.lathe(0f, 0f, -0.28f, 2, 26, 0.10f, 0f, 0.165f, 0.02f, 0.17f, 0.06f, 0.17f, 0.50f, 0.15f, 0.57f, 0.09f, 0.62f, 0f, 0.635f) }
            Part.BELL -> {
                t.ink(BRASS, Mat.BRASS); val w = ArrayList<Float>(); for (i in 0..16) { val a = PIF * 0.5f * i / 16f; w += 0f; w += 0.36f + 0.30f * sn(a) * 1f; w += WALL_Z + 0.06f + (-WALL_Z - 0.06f) * (1f - cs(a)) }; for (i in 1..3) { val a = PIF * 0.5f * i / 3f; w += 0f; w += 0.66f - 0.07f * (1f - cs(a)); w += 0.07f * sn(a) }; for (i in 1..4) { w += 0f; w += 0.59f - 0.0825f * i; w += 0.07f * (1f - i / 4f) }; t.wire(0.034f, 14, *w.toFloatArray()); t.foot(0f, 0.36f, INK)
                m.ink(0xFFFFFF, Mat.BRASS); m.turned(0f, 0f, 0f, 1, 48, 0f, -0.055f, 0.075f, -0.06f, 0.125f, -0.08f, 0.16f, -0.13f, 0.178f, -0.22f, 0.20f, -0.33f, 0.245f, -0.43f, 0.28f, -0.475f, 0.265f, -0.49f, 0.235f, -0.475f, 0.18f, -0.36f, 0.15f, -0.18f, 0f, -0.12f); m.ink(BRASS, Mat.BRASS); m.turned(0f, -0.07f, 0f, 1, 20, 0.06f, 0f, 0.055f, 0.045f, 0.03f, 0.085f, 0f, 0.095f); m.rod(0f, -0.50f, 0f, 1, 0.018f, 0.36f, 8); m.lathe(0f, -0.56f, 0f, 1, 14, 0f, 0f, 0.05f, 0.02f, 0.06f, 0.06f, 0.03f, 0.10f, 0f, 0.11f)
            }
            Part.BUCKET -> {
                val w = Blueprints.BUCKET_W; val h = Blueprints.BUCKET_H; g.ink(0xE6F0EC); g.lathe(0f, 0f, 0f, 1, 40, w - 0.13f, -h + 0.05f, w, 0f)
                t.ink(c); t.lathe(0f, -h, 0f, 1, 40, 0f, 0f, w - 0.10f, 0f, w - 0.07f, 0.03f, w - 0.06f, 0.15f, w - 0.11f, 0.17f, 0f, 0.10f); t.ring(0f, -0.04f, 0f, 1, w - 0.01f, 0.08f, 0.045f); t.ring(0f, -h * 0.5f, 0f, 1, w - 0.065f, 0.05f, 0.025f)
                val hd = ArrayList<Float>(); for (i in 0..20) { val a = PIF * i / 20f; hd += -(w + 0.03f) * cs(a); hd += -0.02f - 0.55f * sn(a); hd += 0.12f + 0.78f * sn(a) }; t.ink(BRASS, Mat.BRASS); t.wire(0.026f, 10, *hd.toFloatArray()); for (s in intArrayOf(-1, 1)) t.rod(s * (w + 0.02f) - 0.04f, -0.02f, 0.10f, 0, 0.055f, 0.08f, 12); t.peg(0f, -h + 0.08f, c, -0.6f, 0.07f)
            }
        }
        if (p.rail && p != Part.CHIMES || p == Part.TURN || p == Part.LOOP || p == Part.SPIRAL || p == Part.SPLIT || p == Part.LIFT) t.collars(b)
        return Look(t.build(), if (g.empty) null else g.build(), if (m.empty) null else m.build())
    }
    private fun bowl(rho: Float): Float { val k = ((rho - 0.27f) / 0.93f).coerceIn(0f, 1f); return -1.72f * (1f - k) * (1f - k * 0.5f) }
    /** Une lame de métal posée à plat, un peu creusée en son milieu, à la bonne hauteur pour que la bille roule dessus. */
    private fun Turner.plate(hw: Float, hz: Float) { block(0f, -0.045f, 0f, hw, 0.045f, hz, 0.02f); val keep = color; ink(INK, Mat.STEEL); for (s in intArrayOf(-1, 1)) lathe(s * hw * 0.58f, -0.002f, s * 0f, 1, 12, 0.05f, 0f, 0.045f, 0.012f, 0f, 0.018f); ink(keep) }
    /** Un anneau de laiton autour du chemin, au point [i]. */
    private fun Turner.band(r: Rail3, i: Int, rad: Float) {
        ink(BRASS, Mat.BRASS); val k = i * 3; val seg = 26; val pr = floatArrayOf(-0.06f, rad, -0.05f, rad + 0.03f, 0.05f, rad + 0.03f, 0.06f, rad); val base = IntArray(4)
        for (j in 0 until 4) for (s in 0..seg) { val a = 2f * PIF * s / seg; val tx = r.t[k]; val ty = r.t[k + 1]; val nx = -ty * cs(a); val ny = tx * cs(a); val nz = sn(a); val q = v(r.c[k] + tx * pr[j * 2] + nx * pr[j * 2 + 1], r.c[k + 1] + ty * pr[j * 2] + ny * pr[j * 2 + 1], nz * pr[j * 2 + 1], nx + tx * (if (j == 0) -0.8f else if (j == 3) 0.8f else 0f), ny + ty * (if (j == 0) -0.8f else if (j == 3) 0.8f else 0f), nz, pr[j * 2], a * rad); if (s == 0) base[j] = q }
        for (j in 0 until 3) for (s in 0 until seg) quad(base[j] + s, base[j + 1] + s, base[j + 1] + s + 1, base[j] + s + 1)
    }
    /** La pale de la vis sans fin, autour de l'axe y. */
    private fun Turner.helix(y0: Float, y1: Float, r0: Float, r1: Float, pitch: Float) {
        val n = ((y1 - y0) / pitch * 26f).toInt(); var a0 = -1; var a1 = -1
        for (side in 0..1) { a0 = -1; for (i in 0..n) { val y = y0 + (y1 - y0) * i / n; val a = (y - y0) / pitch * 2f * PIF; val s = sn(a); val c = cs(a); val up = if (side == 0) 1f else -1f; val h = if (side == 0) 0.022f else -0.022f; val tilt = pitch / (2f * PIF * 0.4f); val p = v(r0 * s, y + h, r0 * c, -c * tilt * up, up, s * tilt * up, a * 0.4f, 0f, 0.7f); val q = v(r1 * s, y + h, r1 * c, -c * tilt * up, up, s * tilt * up, a * 0.4f, r1); if (a0 >= 0) { if (side == 0) quad(a0, a1, q, p) else quad(a0, p, q, a1) }; a0 = p; a1 = q } }
        a0 = -1; for (i in 0..n) { val y = y0 + (y1 - y0) * i / n; val a = (y - y0) / pitch * 2f * PIF; val s = sn(a); val c = cs(a); val p = v(r1 * s, y - 0.022f, r1 * c, s, 0f, c, a * r1, 0f); val q = v(r1 * s, y + 0.022f, r1 * c, s, 0f, c, a * r1, 0.044f); if (a0 >= 0) quad(a0, p, q, a1); a0 = p; a1 = q }
    }

    // ------------------------------------------------------------------ la pièce autour
    /** Le panneau de planches de chêne, son cadre, le mur et l'établi. */
    fun room(w: Int, h: Int): Mesh {
        val t = Turner(); val z = WALL_Z; var y = -0.4f; var k = 0; val rows = ((h + 1.1f) / 1.5f).toInt() + 1; val ph = (h + 1.1f) / rows
        while (k < rows) { t.w0 = y + ph / 2f; t.ink(intArrayOf(0xC4A988, 0xBFA382, 0xC9AF8E, 0xBC9F7E, 0xC2A785)[k * 3 % 5], Mat.BOARD); t.block(w / 2f, y + ph / 2f, z - 0.10f, w / 2f + 0.42f, ph / 2f, 0.10f, 0f); y += ph; k++ }
        // (les planches se touchent : le trait sombre du joint est dessiné par la lumière, à sa juste épaisseur, voir MarbleShaders)
        t.w0 = 0f; t.ink(0x4A3320, Mat.BOARD); t.block(w / 2f, (h + 0.3f) / 2f, z - 0.13f, w / 2f + 0.40f, (h + 1.0f) / 2f, 0.06f, 0f)
        t.u0 = 3.3f; t.ink(0x9C6E48, Mat.BOARD); val fx = w / 2f + 0.62f; t.block(w / 2f - fx, h / 2f + 0.4f, z + 0.04f, 0.20f, h / 2f + 0.62f, 0.26f, 0.05f); t.u0 = 5.1f; t.block(w / 2f + fx, h / 2f + 0.4f, z + 0.04f, 0.20f, h / 2f + 0.62f, 0.26f, 0.05f); t.u0 = 7.7f; t.block(w / 2f, h + 0.86f, z + 0.045f, fx + 0.2f, 0.20f, 0.265f, 0.05f)
        t.u0 = 0f; t.ink(0xC9CFC3, Mat.WALL); val a = t.v(-60f, -14f, z - 0.21f, 0f, 0f, 1f, -60f, -14f); val b = t.v(w + 60f, -14f, z - 0.21f, 0f, 0f, 1f, w + 60f, -14f); val c = t.v(w + 60f, 46f, z - 0.21f, 0f, 0f, 1f, w + 60f, 46f); val d = t.v(-60f, 46f, z - 0.21f, 0f, 0f, 1f, -60f, 46f); t.quad(a, b, c, d)
        // l'établi : de longues lames de noyer
        t.ink(0x3A2415, Mat.TABLE); t.block(w / 2f, -0.29f, -0.55f + 2.5f * 1.45f, w / 2f + 15.9f, 0.23f, 3f * 1.45f - 0.03f, 0f)
        for (i in 0 until 6) { t.u0 = i * 4.7f; t.ink(intArrayOf(0x9A6A45, 0x8F613E, 0xA0714B, 0x946542, 0x9C6C47, 0x8B5E3C)[i], Mat.TABLE); t.block(w / 2f, -0.25f, -0.55f + i * 1.45f, w / 2f + 16f, 0.25f, 0.722f, 0.02f) }
        return t.build()
    }
    /** Un domino, une bille : la sphère sert aux deux passes. */
    fun ball(seg: Int, rows: Int): Mesh { val t = Turner(); t.ink(0xFFFFFF); val p = FloatArray((rows + 1) * 2); for (i in 0..rows) { val a = PIF * i / rows; p[i * 2] = max(0f, sn(a)); p[i * 2 + 1] = -cs(a) }; t.lathe(0f, 0f, 0f, 1, seg, *p); return t.build() }
}
