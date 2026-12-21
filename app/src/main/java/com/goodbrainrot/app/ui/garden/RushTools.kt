package com.goodbrainrot.app.ui.garden

import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Jardinier Zen — RUSH : les 12 outils de l'Atelier en volume, dans la main du jardinier.
// Repère d'un outil : la main gantée à l'origine, +x vers le bout qui coupe, +y vers
// le haut de l'écran, +z vers la caméra (l'outil est toujours présenté de face).
// Unité = la taille du jardinier. Chaque outil = quelques maillages rangés par
// matériau (acier, plastique, bois / cuir mat, caoutchouc sombre, lumineux) ; les
// ciseaux ont deux moitiés qui pivotent autour d'un axe ; chaînes de tronçonneuse
// et lames de taille-haie / tondeuse ont une rangée de dents qui défile. Mêmes
// formes et couleurs que les illustrations de l'Atelier. Aucun visage (le
// requin-cisaille n'a que des mâchoires). Tout est construit une fois, hors du
// thread GL ; le dessin (RushScene.drawTool) n'alloue rien.
// ===========================================================================

/** Un maillage d'outil : matériau [mat], moitié de ciseaux [half] (0 fixe, 1 = s'ouvre en +, 2 = en -), mouvement [move]. */
internal class ToolPart(val mesh: SMesh, val mat: Int, val half: Int, val move: Int)

/**
 * Outil prêt à dessiner. [pivotX]/[pivotY] axe des ciseaux, [openDeg] ouverture maxi (0 = outil rigide), [len] portée
 * (bout le plus loin de la main), [step] pas des dents qui défilent, [buzz] vibration du moteur, [glow] couleur du halo
 * (null = aucun) posé de [glowX0] à [glowX1] à la hauteur [glowY], taille [glowS].
 */
internal class ToolModel(val parts: Array<ToolPart>, val pivotX: Float, val pivotY: Float, val openDeg: Float, val len: Float,
                         val step: Float, val buzz: Float, val glow: FloatArray?, val glowX0: Float, val glowX1: Float, val glowY: Float, val glowS: Float)

internal object RushTools {
    const val M_STEEL = 0; const val M_PLASTIC = 1; const val M_MATTE = 2; const val M_DARK = 3; const val M_GLOW = 4
    const val H_FIX = 0; const val H_A = 1; const val H_B = 2
    const val MV_NONE = 0; const val MV_CHAIN_TOP = 1; const val MV_CHAIN_BOT = 2; const val MV_RECIP_X = 3; const val MV_RECIP_Y = 4

    /** Rang du modèle d'un outil (id 0..5 = à main, 6 = Épée de feu, 10..15 = à moteur). */
    fun index(id: Int): Int = when { id >= 10 -> (id - 4).coerceIn(6, 11); id == SWORD_ID -> 12; else -> id.coerceIn(0, 5) }

    // couleurs
    private val STEEL = floatArrayOf(0.80f, 0.84f, 0.90f)
    private val STEEL_D = floatArrayOf(0.46f, 0.50f, 0.56f)
    private val GOLD = floatArrayOf(1.10f, 0.80f, 0.26f)
    private val INK = floatArrayOf(0.13f, 0.14f, 0.16f)

    fun build(): Array<ToolModel> {
        val t = TB()
        return arrayOf(clipper(t), kitchen(t), pruner(t, false), hedgeShears(t), sharkShears(t), titanAxe(t),
            trimmer(t), pruner(t, true), hedgeTrimmer(t), saber(t), chainsaw(t, false), chainsaw(t, true), flameSword(t))
    }

    /** Constructeur : un [MB] partagé, les pièces s'empilent jusqu'à [model]. */
    private class TB {
        val b = MB()
        val parts = ArrayList<ToolPart>()
        inline fun part(mat: Int, half: Int = H_FIX, move: Int = MV_NONE, mirror: Boolean = false, body: MB.() -> Unit) {
            b.clear()
            if (mirror) Matrix.scaleM(b.m, 0, 1f, -1f, 1f)
            b.body()
            if (b.ni > 0) parts.add(ToolPart(b.build(), mat, half, move))
        }
        /** Les deux moitiés d'une paire de ciseaux : la même forme, la seconde retournée (miroir haut / bas) et un peu derrière. */
        inline fun pair(mat: Int, body: MB.(Int) -> Unit) {
            part(mat, H_A) { translate(0f, 0f, 0.0045f); body(0) }
            part(mat, H_B, mirror = true) { translate(0f, 0f, -0.0045f); body(1) }
        }
        fun model(pivotX: Float, pivotY: Float, openDeg: Float, len: Float, step: Float = 0f, buzz: Float = 0f,
                  glow: FloatArray? = null, gx0: Float = 0f, gx1: Float = 0f, gy: Float = 0f, gs: Float = 0f): ToolModel {
            val m = ToolModel(parts.toTypedArray(), pivotX, pivotY, openDeg, len, step, buzz, glow, gx0, gx1, gy, gs)
            parts.clear()
            return m
        }
    }

    // ------------------------------------------------------------------------------------------------ primitives

    private fun MB.c(rgb: FloatArray, k: Float = 1f, a: Float = 1f) = col(rgb[0] * k, rgb[1] * k, rgb[2] * k, a)

    /** Triangle orienté comme la moyenne des normales de ses sommets (le shader retourne la normale des faces vues de dos). */
    private fun MB.ftri(a: Int, b: Int, c: Int) {
        val oa = a * SV; val ob = b * SV; val oc = c * SV
        val e1x = v[ob] - v[oa]; val e1y = v[ob + 1] - v[oa + 1]; val e1z = v[ob + 2] - v[oa + 2]
        val e2x = v[oc] - v[oa]; val e2y = v[oc + 1] - v[oa + 1]; val e2z = v[oc + 2] - v[oa + 2]
        val fx = e1y * e2z - e1z * e2y; val fy = e1z * e2x - e1x * e2z; val fz = e1x * e2y - e1y * e2x
        val sx = v[oa + 3] + v[ob + 3] + v[oc + 3]; val sy = v[oa + 4] + v[ob + 4] + v[oc + 4]; val sz = v[oa + 5] + v[ob + 5] + v[oc + 5]
        if (fx * sx + fy * sy + fz * sz >= 0f) tri(a, b, c) else tri(a, c, b)
    }

    /**
     * Bande épaisse entre deux lignes brisées du plan xy ([top] et [bot] : n points x,y chacune), épaisseur 2·[hz]
     * centrée sur z = [z0]. Faces avant / arrière « bombées » ([puff] incline les normales vers les bords : reflets de
     * jouet verni), chants droits, bouts fermés. [shade](x, y, s) règle la couleur (s = 0 sur [bot], 1 sur [top]).
     */
    private fun MB.strip(top: FloatArray, bot: FloatArray, hz: Float, z0: Float = 0f, puff: Float = 0.45f, shade: ((Float, Float, Float) -> Unit)? = null) {
        val n = top.size / 2
        val tnx = FloatArray(n); val tny = FloatArray(n); val bnx = FloatArray(n); val bny = FloatArray(n)
        for (i in 0 until n) {
            for (side in 0..1) {
                val pl = if (side == 0) top else bot; val other = if (side == 0) bot else top
                val i0 = maxOf(0, i - 1); val i1 = minOf(n - 1, i + 1)
                var tx = pl[i1 * 2] - pl[i0 * 2]; var ty = pl[i1 * 2 + 1] - pl[i0 * 2 + 1]
                val tl = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-6f); tx /= tl; ty /= tl
                var nx = -ty; var ny = tx
                val ox = pl[i * 2] - other[i * 2]; val oy = pl[i * 2 + 1] - other[i * 2 + 1]
                if (nx * ox + ny * oy < 0f || (abs(ox) + abs(oy) < 1e-6f && ny * (if (side == 0) 1f else -1f) < 0f)) { nx = -nx; ny = -ny }
                if (side == 0) { tnx[i] = nx; tny[i] = ny } else { bnx[i] = nx; bny[i] = ny }
            }
        }
        // faces avant et arrière
        for (f in 0..1) {
            val zs = if (f == 0) 1f else -1f; val z = z0 + zs * hz
            val base = nv
            for (i in 0 until n) {
                for (side in 0..1) {
                    val pl = if (side == 0) top else bot
                    val x = pl[i * 2]; val y = pl[i * 2 + 1]
                    shade?.invoke(x, y, if (side == 0) 1f else 0f)
                    val nx = (if (side == 0) tnx[i] else bnx[i]) * puff; val ny = (if (side == 0) tny[i] else bny[i]) * puff
                    vtx(x, y, z, nx, ny, zs, 0.5f, 0.95f)
                }
            }
            for (i in 0 until n - 1) { val a = base + i * 2; ftri(a, a + 2, a + 3); ftri(a, a + 3, a + 1) }
        }
        // chants (dessus, dessous) et bouts
        for (side in 0..1) {
            val pl = if (side == 0) top else bot
            val base = nv
            for (i in 0 until n) {
                val x = pl[i * 2]; val y = pl[i * 2 + 1]
                shade?.invoke(x, y, if (side == 0) 1f else 0f); cr *= 0.86f; cg *= 0.86f; cb *= 0.86f
                val nx = if (side == 0) tnx[i] else bnx[i]; val ny = if (side == 0) tny[i] else bny[i]
                vtx(x, y, z0 + hz, nx, ny, 0f, 0.5f, 0.95f); vtx(x, y, z0 - hz, nx, ny, 0f, 0.5f, 0.95f)
            }
            for (i in 0 until n - 1) { val a = base + i * 2; ftri(a, a + 2, a + 3); ftri(a, a + 3, a + 1) }
        }
        for (end in 0..1) {
            val i = if (end == 0) 0 else n - 1; val j = if (end == 0) 1 else n - 2
            if (abs(top[i * 2] - bot[i * 2]) + abs(top[i * 2 + 1] - bot[i * 2 + 1]) < 1e-5f) continue
            var ex = (top[i * 2] + bot[i * 2]) - (top[j * 2] + bot[j * 2]); var ey = (top[i * 2 + 1] + bot[i * 2 + 1]) - (top[j * 2 + 1] + bot[j * 2 + 1])
            val el = sqrt(ex * ex + ey * ey).coerceAtLeast(1e-6f); ex /= el; ey /= el
            shade?.invoke(top[i * 2], top[i * 2 + 1], 0.5f); cr *= 0.8f; cg *= 0.8f; cb *= 0.8f
            val a = vtx(top[i * 2], top[i * 2 + 1], z0 + hz, ex, ey, 0f, 0.5f, 0.95f); val b2 = vtx(bot[i * 2], bot[i * 2 + 1], z0 + hz, ex, ey, 0f, 0.5f, 0.95f)
            val c2 = vtx(bot[i * 2], bot[i * 2 + 1], z0 - hz, ex, ey, 0f, 0.5f, 0.95f); val d = vtx(top[i * 2], top[i * 2 + 1], z0 - hz, ex, ey, 0f, 0.5f, 0.95f)
            ftri(a, b2, c2); ftri(a, c2, d)
        }
    }

    /** Plaque épaisse d'un polygone étoilé autour de (cx, cy) (aileron, éclair, feuille…), faces bombées. */
    private fun MB.plate(xy: FloatArray, cx: Float, cy: Float, hz: Float, z0: Float = 0f, puff: Float = 0.4f) {
        val n = xy.size / 2
        for (f in 0..1) {
            val zs = if (f == 0) 1f else -1f; val z = z0 + zs * hz
            val c0 = vtx(cx, cy, z, 0f, 0f, zs, 0.5f, 0.95f)
            val base = nv
            for (i in 0 until n) {
                var dx = xy[i * 2] - cx; var dy = xy[i * 2 + 1] - cy
                val dl = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-6f); dx /= dl; dy /= dl
                vtx(xy[i * 2], xy[i * 2 + 1], z, dx * puff, dy * puff, zs, 0.5f, 0.95f)
            }
            for (i in 0 until n) ftri(c0, base + i, base + (i + 1) % n)
        }
        val k0r = cr; val k0g = cg; val k0b = cb
        cr *= 0.86f; cg *= 0.86f; cb *= 0.86f
        for (i in 0 until n) {
            val j = (i + 1) % n
            val x0 = xy[i * 2]; val y0 = xy[i * 2 + 1]; val x1 = xy[j * 2]; val y1 = xy[j * 2 + 1]
            var nx = y1 - y0; var ny = -(x1 - x0)
            val l = sqrt(nx * nx + ny * ny).coerceAtLeast(1e-6f); nx /= l; ny /= l
            if (nx * ((x0 + x1) / 2f - cx) + ny * ((y0 + y1) / 2f - cy) < 0f) { nx = -nx; ny = -ny }
            val a = vtx(x0, y0, z0 + hz, nx, ny, 0f, 0.5f, 0.95f); val d = vtx(x0, y0, z0 - hz, nx, ny, 0f, 0.5f, 0.95f)
            val b2 = vtx(x1, y1, z0 + hz, nx, ny, 0f, 0.5f, 0.95f); val c2 = vtx(x1, y1, z0 - hz, nx, ny, 0f, 0.5f, 0.95f)
            ftri(a, b2, c2); ftri(a, c2, d)
        }
        cr = k0r; cg = k0g; cb = k0b
    }

    /** Disque plat (pastille, rivet, voyant) de rayon [r] dans le plan xy. */
    private fun MB.disc(cx: Float, cy: Float, r: Float, hz: Float, z0: Float, seg: Int = 16) {
        val xy = FloatArray(seg * 2)
        for (i in 0 until seg) { val a = i.toFloat() / seg * TAU; xy[i * 2] = cx + cos(a) * r; xy[i * 2 + 1] = cy + sin(a) * r }
        plate(xy, cx, cy, hz, z0, 0.5f)
    }

    private fun spow(x: Float, e: Float): Float = if (x >= 0f) x.pow(e) else -(-x).pow(e)

    /** Pavé aux coins arrondis (super-ellipsoïde, [e] < 1 = plus carré) ; [shade](nx, ny, nz) règle la couleur. */
    private fun MB.rbox(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, e: Float = 0.42f, lat: Int = 10, lon: Int = 20,
                        shade: ((Float, Float, Float) -> Unit)? = null) {
        val rows = lat + 1; val cols = lon + 1
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3)
        val cl = if (shade != null) FloatArray(rows * cols * 4) else null
        for (i in 0 until rows) {
            val ph = i.toFloat() / lat * PI.toFloat()
            for (j in 0 until cols) {
                val th = j.toFloat() / lon * TAU
                val sx = sin(ph) * cos(th); val sy = -cos(ph); val sz = sin(ph) * sin(th)
                val k = i * cols + j
                p[k * 3] = cx + rx * spow(sin(ph), e) * spow(cos(th), e); p[k * 3 + 1] = cy + ry * spow(-cos(ph), e); p[k * 3 + 2] = cz + rz * spow(sin(ph), e) * spow(sin(th), e)
                ref[k * 3] = sx; ref[k * 3 + 1] = sy; ref[k * 3 + 2] = sz
                uv[k * 2] = 0.5f; uv[k * 2 + 1] = 0.95f
                if (cl != null) { shade!!.invoke(sx, sy, sz); cl[k * 4] = cr; cl[k * 4 + 1] = cg; cl[k * 4 + 2] = cb; cl[k * 4 + 3] = ca }
            }
        }
        grid(rows, cols, p, uv, ref, cl, true)
    }

    /** Arc de tore dans le plan xy (poignée en boucle, anneau de ciseaux), de [a0] à [a1] degrés. */
    private fun MB.ring(cx: Float, cy: Float, bigR: Float, r: Float, a0: Float = 0f, a1: Float = 360f, segR: Int = 18, segT: Int = 8) {
        val rows = segR + 1; val cols = segT + 1
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3)
        for (i in 0 until rows) {
            val a = Math.toRadians((a0 + (a1 - a0) * i / segR).toDouble()).toFloat()
            for (j in 0 until cols) {
                val th = j.toFloat() / segT * TAU
                val q = i * cols + j
                val rad = bigR + cos(th) * r
                p[q * 3] = cx + cos(a) * rad; p[q * 3 + 1] = cy + sin(a) * rad; p[q * 3 + 2] = sin(th) * r
                ref[q * 3] = cos(a) * cos(th); ref[q * 3 + 1] = sin(a) * cos(th); ref[q * 3 + 2] = sin(th)
                uv[q * 2] = 0.5f; uv[q * 2 + 1] = 0.95f
            }
        }
        grid(rows, cols, p, uv, ref, null, true)
        if (a1 - a0 < 359f) {
            ball(cx + cos(Math.toRadians(a0.toDouble()).toFloat()) * bigR, cy + sin(Math.toRadians(a0.toDouble()).toFloat()) * bigR, 0f, r)
            ball(cx + cos(Math.toRadians(a1.toDouble()).toFloat()) * bigR, cy + sin(Math.toRadians(a1.toDouble()).toFloat()) * bigR, 0f, r)
        }
    }

    private fun MB.ball(x: Float, y: Float, z: Float, r: Float, ry: Float = r, rz: Float = r) = blob(x, y, z, r, ry, rz, 1, 0f, 7, 12, u0 = 0.5f)

    /** Manche rond de A vers B, bouts fermés par des demi-boules. */
    private fun MB.rod(ax: Float, ay: Float, bx: Float, by: Float, r0: Float, r1: Float = r0, z: Float = 0f, seg: Int = 12, caps: Boolean = true,
                       color: ((Float) -> Unit)? = null) {
        tube(ax, ay, z, bx, by, z, r0, r1, seg, rows = if (color != null) 14 else 2, color = color)
        if (caps) { color?.invoke(0f); ball(ax, ay, z, r0); color?.invoke(1f); ball(bx, by, z, r1) }
    }

    /** Rangée de dents triangulaires de [x0] à [x1] (pas [step]) posées sur y = [y], pointe vers [dir] (+1 haut, -1 bas). */
    private fun MB.teeth(x0: Float, x1: Float, y: Float, dir: Float, step: Float, h: Float, w: Float, hz: Float, z0: Float, saw: Boolean = false) {
        var x = x0
        while (x + w <= x1 + 1e-5f) {
            val tipX = if (saw) x + w * 0.85f else x + w * 0.5f
            val xy = floatArrayOf(x, y, x + w, y, tipX, y + dir * h)
            plate(xy, (x + x + w + tipX) / 3f, y + dir * h / 3f, hz, z0, 0.25f)
            x += step
        }
    }

    // ------------------------------------------------------------------------------------------------ outils à main

    /** Coupe-ongles : deux mâchoires d'acier rivetées à l'arrière, levier bombé, anneau rose. */
    private fun clipper(t: TB): ToolModel {
        t.part(M_STEEL) {
            c(STEEL, 0.92f)
            strip(floatArrayOf(-0.085f, -0.010f, 0.04f, -0.010f, 0.115f, -0.006f, 0.14f, -0.004f),
                floatArrayOf(-0.085f, -0.030f, 0.04f, -0.030f, 0.115f, -0.024f, 0.14f, -0.012f), 0.017f)
            c(STEEL, 1.05f); ball(-0.078f, 0f, 0.0f, 0.016f, 0.016f, 0.021f)
        }
        t.part(M_STEEL, H_A) {
            c(STEEL, 1.0f)
            strip(floatArrayOf(-0.085f, 0.030f, 0.04f, 0.030f, 0.115f, 0.024f, 0.14f, 0.012f),
                floatArrayOf(-0.085f, 0.010f, 0.04f, 0.010f, 0.115f, 0.006f, 0.14f, 0.004f), 0.017f)
            // levier : part de l'axe avant et remonte vers l'arrière
            c(STEEL, 1.12f)
            strip(floatArrayOf(0.118f, 0.044f, 0.06f, 0.060f, 0.0f, 0.075f, -0.06f, 0.090f, -0.10f, 0.094f),
                floatArrayOf(0.118f, 0.032f, 0.06f, 0.048f, 0.0f, 0.063f, -0.06f, 0.077f, -0.10f, 0.081f), 0.019f, puff = 0.6f)
            c(STEEL_D); rod(0.112f, 0.026f, 0.112f, 0.040f, 0.008f)
        }
        t.part(M_PLASTIC) { col(1.05f, 0.42f, 0.62f); ring(-0.118f, 0f, 0.026f, 0.0075f) }
        return t.model(-0.078f, 0f, 9f, 0.15f)
    }

    /** Ciseaux de cuisine : lames d'acier pointues, grosses poignées rouges à anneaux. */
    private fun kitchen(t: TB): ToolModel {
        val px = 0.085f
        t.pair(M_STEEL) { half ->
            c(STEEL, if (half == 0) 1.02f else 0.90f)
            strip(floatArrayOf(px - 0.025f, 0.024f, px + 0.06f, 0.026f, px + 0.15f, 0.016f, px + 0.215f, 0.002f),
                floatArrayOf(px - 0.025f, -0.002f, px + 0.06f, 0.0f, px + 0.15f, 0.0f, px + 0.215f, 0.0f), 0.0045f) { _, _, s -> c(STEEL, (if (half == 0) 0.94f else 0.84f) + 0.22f * (1f - s)) }
        }
        t.pair(M_PLASTIC) { _ ->
            col(0.92f, 0.16f, 0.13f)
            rod(px - 0.01f, -0.006f, px - 0.07f, -0.026f, 0.013f, 0.012f)
            ring(px - 0.115f, -0.036f, 0.034f, 0.012f)
        }
        t.part(M_STEEL) { c(STEEL_D, 1.1f); ball(px, 0f, 0f, 0.011f, 0.011f, 0.016f) }
        return t.model(px, 0f, 18f, px + 0.215f)
    }

    /** Sécateur (orange) ; [battery] = mini-sécateur à pile : corps vert citron, batterie, éclair jaune. */
    private fun pruner(t: TB, battery: Boolean): ToolModel {
        val px = if (battery) 0.075f else 0.045f
        // lame franche (moitié A) et contre-lame en crochet (moitié B)
        t.part(M_STEEL, H_A) {
            translate(0f, 0f, 0.0045f)
            c(STEEL)
            strip(floatArrayOf(px - 0.02f, 0.010f, px + 0.05f, 0.013f, px + 0.12f, 0.009f, px + 0.19f, 0.0f),
                floatArrayOf(px - 0.02f, -0.030f, px + 0.05f, -0.027f, px + 0.12f, -0.015f, px + 0.19f, -0.002f), 0.0045f) { _, _, s -> c(STEEL, 0.92f + 0.22f * (1f - s)) }
        }
        t.part(M_STEEL, H_B, mirror = true) {
            translate(0f, 0f, -0.0045f)
            c(STEEL_D, 1.05f)
            strip(floatArrayOf(px - 0.02f, 0.010f, px + 0.04f, 0.012f, px + 0.10f, 0.006f, px + 0.135f, -0.004f),
                floatArrayOf(px - 0.02f, -0.020f, px + 0.04f, -0.016f, px + 0.10f, -0.008f, px + 0.135f, -0.006f), 0.006f)
        }
        if (!battery) {
            t.pair(M_PLASTIC) { half ->
                col(1.0f, 0.50f, 0.10f)
                rod(px - 0.01f, -0.004f, px - 0.12f, -0.032f + (if (half == 0) 0f else 0.004f), 0.016f, 0.014f)
                col(0.86f, 0.36f, 0.06f); ball(px - 0.125f, -0.034f, 0f, 0.019f, 0.017f, 0.017f)
            }
            t.part(M_STEEL) { c(STEEL_D, 1.15f); ball(px, 0f, 0f, 0.012f, 0.012f, 0.016f) }
            return t.model(px, 0f, 19f, px + 0.19f)
        }
        val lime = floatArrayOf(0.52f, 0.86f, 0.18f)
        t.part(M_PLASTIC) {
            c(lime); rbox(px - 0.095f, -0.004f, 0f, 0.095f, 0.034f, 0.030f, 0.45f)
            c(lime, 0.85f); ball(px, 0f, 0f, 0.022f, 0.022f, 0.026f)
            // éclair jaune sur le flanc
            col(1.25f, 1.02f, 0.16f)
            plate(floatArrayOf(-0.010f, 0.022f, -0.040f, -0.002f, -0.024f, -0.002f, -0.036f, -0.026f, -0.004f, 0.004f, -0.020f, 0.004f), -0.023f, 0.0f, 0.0025f, 0.0305f, 0.2f)
        }
        t.part(M_DARK) {
            c(INK, 1.3f); rbox(px - 0.10f, -0.027f, 0f, 0.075f, 0.013f, 0.031f, 0.5f)
            c(INK, 1.15f); rbox(px - 0.225f, -0.004f, 0f, 0.036f, 0.041f, 0.034f, 0.45f)
        }
        t.part(M_PLASTIC) { c(lime, 1.05f); rbox(px - 0.225f, -0.004f, 0f, 0.037f, 0.010f, 0.035f, 0.5f) }
        t.part(M_STEEL) { c(STEEL_D, 1.15f); ball(px, 0f, 0f, 0.011f, 0.011f, 0.03f) }
        return t.model(px, 0f, 15f, px + 0.19f, buzz = 0.0022f)
    }

    /** Cisaille à haie : longues lames droites, manches de bois, poignées de caoutchouc rouge. */
    private fun hedgeShears(t: TB): ToolModel {
        val px = 0.165f
        t.pair(M_STEEL) { half ->
            strip(floatArrayOf(px - 0.03f, 0.032f, px + 0.10f, 0.032f, px + 0.25f, 0.028f, px + 0.31f, 0.014f),
                floatArrayOf(px - 0.03f, 0.0f, px + 0.10f, 0.0f, px + 0.25f, 0.0f, px + 0.315f, 0.002f), 0.0055f) { _, _, s -> c(STEEL, (if (half == 0) 0.96f else 0.86f) + 0.20f * (1f - s)) }
        }
        t.pair(M_MATTE) { _ ->
            col(0.80f, 0.55f, 0.30f); rod(px - 0.02f, 0.006f, 0.02f, 0.024f, 0.015f, 0.016f, caps = false)
            col(0.62f, 0.40f, 0.20f); ball(px - 0.006f, 0.006f, 0f, 0.019f)
        }
        t.pair(M_PLASTIC) { _ -> col(0.90f, 0.16f, 0.12f); rod(0.025f, 0.024f, -0.115f, 0.034f, 0.020f, 0.021f) }
        t.part(M_STEEL) { c(STEEL_D, 1.15f); ball(px, 0f, 0f, 0.013f, 0.013f, 0.018f) }
        return t.model(px, 0f, 12f, px + 0.315f)
    }

    /** Requin-cisaille : lames bleu requin au ventre blanc, rangées de dents, aileron dorsal, manches à queue de requin. Pas d'yeux. */
    private fun sharkShears(t: TB): ToolModel {
        val px = 0.17f
        val blue = floatArrayOf(0.26f, 0.55f, 0.92f); val belly = floatArrayOf(0.96f, 0.97f, 1.0f); val navy = floatArrayOf(0.16f, 0.24f, 0.52f)
        t.pair(M_PLASTIC) { half ->
            strip(floatArrayOf(px - 0.05f, 0.040f, px + 0.07f, 0.047f, px + 0.21f, 0.036f, px + 0.33f, 0.010f),
                floatArrayOf(px - 0.05f, 0.0f, px + 0.07f, 0.0f, px + 0.21f, 0.0f, px + 0.335f, 0.002f), 0.009f, puff = 0.6f) { _, _, s ->
                val k = sstep(0.35f, 0.62f, s)
                col(mixf(belly[0], blue[0], k), mixf(belly[1], blue[1], k), mixf(belly[2], blue[2], k))
            }
            if (half == 0) {
                // aileron dorsal
                c(blue, 0.95f)
                plate(floatArrayOf(px + 0.06f, 0.044f, px + 0.13f, 0.098f, px + 0.15f, 0.093f, px + 0.135f, 0.044f), px + 0.11f, 0.058f, 0.006f, 0f, 0.5f)
            }
            // manche bleu marine terminé par une queue de requin
            c(navy); rod(px - 0.03f, 0.004f, 0.02f, 0.026f, 0.017f, 0.018f, caps = false)
            c(navy, 0.8f); rod(0.02f, 0.026f, -0.10f, 0.034f, 0.021f)
            c(blue, 0.9f)
            plate(floatArrayOf(-0.105f, 0.036f, -0.165f, 0.082f, -0.140f, 0.034f, -0.165f, -0.006f), -0.135f, 0.035f, 0.007f, 0f, 0.5f)
        }
        // dents : sur le chant intérieur de chaque lame, pointes vers l'autre lame
        t.pair(M_PLASTIC) { _ -> col(1.05f, 1.05f, 1.02f); teeth(px - 0.005f, px + 0.31f, 0.0f, -1f, 0.034f, 0.020f, 0.024f, 0.0075f, 0f) }
        t.part(M_STEEL) { c(STEEL_D, 1.1f); ball(px, 0f, 0f, 0.014f, 0.014f, 0.024f) }
        return t.model(px, 0f, 20f, px + 0.335f)
    }

    /** Hache du titan : deux grandes lames en croissant, bloc doré, runes bleues lumineuses, manche gainé de cuir. */
    private fun titanAxe(t: TB): ToolModel {
        val hx = 0.47f
        t.part(M_MATTE) {
            col(0.64f, 0.40f, 0.20f); rod(-0.12f, 0f, hx + 0.06f, 0f, 0.019f, 0.017f)
            col(0.38f, 0.21f, 0.11f)
            rod(-0.10f, 0f, 0.08f, 0f, 0.0235f, 0.0235f, caps = false) { s -> val k = 0.80f + 0.25f * abs(sin(s * 28f)); col(0.40f * k, 0.22f * k, 0.11f * k) }
        }
        t.part(M_STEEL) {
            c(GOLD); ball(-0.135f, 0f, 0f, 0.028f)
            c(GOLD, 0.95f); rbox(hx, 0f, 0f, 0.036f, 0.050f, 0.030f, 0.5f)
            c(GOLD, 1.05f); rod(0.085f, 0f, 0.105f, 0f, 0.026f)
        }
        for (m in 0..1) t.part(M_STEEL, mirror = m == 1) {
            strip(floatArrayOf(hx - 0.155f, 0.200f, hx - 0.08f, 0.244f, hx, 0.258f, hx + 0.08f, 0.244f, hx + 0.155f, 0.200f),
                floatArrayOf(hx - 0.155f, 0.192f, hx - 0.07f, 0.110f, hx, 0.040f, hx + 0.07f, 0.110f, hx + 0.155f, 0.192f), 0.011f, puff = 0.55f) { _, y, _ ->
                c(STEEL_D, 1.0f + 0.75f * sstep(0.17f, 0.25f, y)) }   // fer gris bleuté, tranchant clair
        }
        for (m in 0..1) t.part(M_GLOW, mirror = m == 1) {
            col(0.40f, 0.82f, 1.25f)
            val zx = floatArrayOf(hx - 0.075f, 0.155f, hx - 0.04f, 0.195f, hx, 0.150f, hx + 0.04f, 0.195f, hx + 0.075f, 0.155f)
            val zb = FloatArray(zx.size) { i -> if (i % 2 == 0) zx[i] else zx[i] - 0.010f }
            strip(zx, zb, 0.0025f, 0.0115f, 0.2f)
        }
        return t.model(0f, 0f, 0f, hx + 0.06f, glow = floatArrayOf(0.35f, 0.70f, 1.0f), gx0 = hx, gx1 = hx, gy = 0f, gs = 0.13f)
    }

    /**
     * Épée de feu : large lame d'acier aux tranchants chauffés à blanc (orange lumineux), gouttière centrale, garde dorée
     * aux pointes en flammes recourbées vers la lame, poignée de cuir rouge sombre lacée, pommeau doré à gemme de braise.
     * Les flammes elles-mêmes sont des cartes additives posées à chaque image (RushScene.swordFire).
     */
    private fun flameSword(t: TB): ToolModel {
        val top = floatArrayOf(0.100f, 0.036f, 0.25f, 0.034f, 0.45f, 0.031f, 0.58f, 0.025f, 0.640f, 0.012f, 0.668f, 0.0f)
        val bot = FloatArray(top.size) { i -> if (i % 2 == 0) top[i] else -top[i] }
        // lame : acier clair au milieu, plus sombre vers les tranchants (qui sont recouverts par la bande lumineuse)
        t.part(M_STEEL) {
            // gouttière : le milieu de la lame un peu plus sombre (dans la couleur : pas de seconde surface qui scintillerait)
            strip(top, bot, 0.0075f, puff = 0.55f) { x, y, _ ->
                val fuller = (1f - sstep(0.004f, 0.008f, abs(y))) * sstep(0.11f, 0.14f, x) * (1f - sstep(0.50f, 0.56f, x))
                c(STEEL, 0.96f - 0.26f * sstep(0.006f, 0.034f, abs(y)) - 0.22f * fuller)
            }
        }
        // tranchants chauffés : bande orange lumineuse le long des deux bords, jusqu'à la pointe
        t.part(M_GLOW) {
            col(1.30f, 0.44f, 0.08f)
            for (sg in -1..1 step 2) {
                val s = sg.toFloat()
                val o = FloatArray(top.size) { i -> if (i % 2 == 0) top[i] else top[i] * s }
                val inn = FloatArray(top.size) { i -> if (i % 2 == 0) top[i] else (top[i] - 0.0055f).coerceAtLeast(0f) * s }
                strip(if (sg > 0) o else inn, if (sg > 0) inn else o, 0.0082f, puff = 0.25f)
            }
        }
        // garde dorée : barre verticale dont les bouts se recourbent vers la lame comme des flammes
        t.part(M_STEEL) {
            c(GOLD, 1.0f)
            strip(floatArrayOf(0.134f, -0.118f, 0.109f, -0.080f, 0.104f, -0.030f, 0.104f, 0.030f, 0.109f, 0.080f, 0.134f, 0.118f),
                floatArrayOf(0.122f, -0.124f, 0.089f, -0.086f, 0.078f, -0.030f, 0.078f, 0.030f, 0.089f, 0.086f, 0.122f, 0.124f), 0.016f, puff = 0.6f)
            c(GOLD, 1.08f); ball(-0.118f, 0f, 0f, 0.026f)
            c(GOLD, 0.95f); rod(-0.100f, 0f, -0.086f, 0f, 0.023f, caps = false); rod(0.060f, 0f, 0.076f, 0f, 0.023f, caps = false)
        }
        // poignée : cuir rouge sombre lacé
        t.part(M_MATTE) {
            rod(-0.088f, 0f, 0.064f, 0f, 0.0195f, 0.0195f, caps = false) { s -> val k = 0.78f + 0.28f * abs(sin(s * 30f)); col(0.52f * k, 0.13f * k, 0.09f * k) }
        }
        // gemmes de braise : au centre de la garde et au bout du pommeau
        t.part(M_GLOW) {
            col(1.45f, 0.42f, 0.10f)
            disc(0.093f, 0f, 0.012f, 0.004f, 0.0165f, 14)
            disc(0.093f, 0f, 0.012f, 0.004f, -0.0165f, 14)
            ball(-0.139f, 0f, 0f, 0.011f)
        }
        return t.model(0f, 0f, 0f, 0.668f, glow = floatArrayOf(1.0f, 0.36f, 0.06f), gx0 = 0.17f, gx1 = 0.62f, gy = 0f, gs = 0.13f)
    }

    // ------------------------------------------------------------------------------------------------ outils à moteur

    /** Tondeuse à moustache : corps gris foncé, bague chromée, peigne d'acier, voyant vert. */
    private fun trimmer(t: TB): ToolModel {
        t.part(M_PLASTIC) {
            col(0.22f, 0.24f, 0.29f); rbox(0.035f, 0f, 0f, 0.105f, 0.031f, 0.027f, 0.5f)
            col(0.34f, 0.37f, 0.43f); rbox(0.035f, 0.0f, 0.0f, 0.075f, 0.010f, 0.0285f, 0.6f)
        }
        t.part(M_DARK) { c(INK, 1.4f); disc(-0.005f, 0f, 0.010f, 0.003f, 0.028f) }
        t.part(M_STEEL) {
            c(STEEL, 1.05f); rbox(0.130f, 0f, 0f, 0.017f, 0.034f, 0.029f, 0.45f)
            c(STEEL, 1.1f); strip(floatArrayOf(0.142f, 0.034f, 0.150f, 0.034f), floatArrayOf(0.142f, -0.034f, 0.150f, -0.034f), 0.012f, 0.004f)
            push(); rotate(-90f, 0f, 0f, 1f)
            c(STEEL, 1.15f); teeth(-0.033f, 0.033f, 0.150f, 1f, 0.0085f, 0.020f, 0.0055f, 0.004f, 0.006f)
            pop()
        }
        t.part(M_STEEL, move = MV_RECIP_Y) {
            push(); rotate(-90f, 0f, 0f, 1f)
            c(STEEL_D, 1.0f); teeth(-0.033f, 0.029f, 0.150f, 1f, 0.0085f, 0.016f, 0.0055f, 0.003f, -0.004f)
            pop()
        }
        t.part(M_GLOW) { col(0.35f, 1.35f, 0.45f); disc(0.075f, 0f, 0.0065f, 0.002f, 0.0285f, 12) }
        return t.model(0f, 0f, 0f, 0.175f, step = 0.004f, buzz = 0.0035f)
    }

    /** Taille-haie : corps orange, poignée en boucle noire, guide d'acier denté des deux côtés (une rangée va-et-vient). */
    private fun hedgeTrimmer(t: TB): ToolModel {
        val by = -0.045f
        t.part(M_PLASTIC) {
            col(0.98f, 0.40f, 0.06f); rbox(0.035f, by, 0f, 0.115f, 0.048f, 0.040f, 0.42f)
            col(0.78f, 0.27f, 0.03f); rbox(0.035f, by - 0.012f, 0f, 0.10f, 0.022f, 0.0412f, 0.55f)
        }
        t.part(M_DARK) {
            c(INK, 1.3f); ring(0.04f, by, 0.080f, 0.013f, 25f, 155f)
            c(INK, 1.3f); rod(-0.085f, by - 0.005f, -0.145f, by - 0.010f, 0.017f)
            c(INK, 1.2f); rbox(0.152f, by, 0f, 0.008f, 0.040f, 0.030f, 0.5f)
        }
        t.part(M_STEEL) {
            c(STEEL, 0.95f)
            strip(floatArrayOf(0.15f, by + 0.010f, 0.40f, by + 0.010f, 0.56f, by + 0.008f, 0.585f, by),
                floatArrayOf(0.15f, by - 0.010f, 0.40f, by - 0.010f, 0.56f, by - 0.008f, 0.585f, by), 0.004f)
            c(STEEL, 1.1f)
            teeth(0.17f, 0.56f, by + 0.009f, 1f, 0.026f, 0.020f, 0.016f, 0.0035f, 0.0035f)
            teeth(0.17f, 0.56f, by - 0.009f, -1f, 0.026f, 0.020f, 0.016f, 0.0035f, 0.0035f)
        }
        t.part(M_STEEL, move = MV_RECIP_X) {
            c(STEEL_D, 1.05f)
            teeth(0.183f, 0.55f, by + 0.009f, 1f, 0.026f, 0.017f, 0.016f, 0.003f, -0.0035f)
            teeth(0.183f, 0.55f, by - 0.009f, -1f, 0.026f, 0.017f, 0.016f, 0.003f, -0.0035f)
        }
        return t.model(0f, 0f, 0f, 0.585f, step = 0.013f, buzz = 0.003f)
    }

    /** Sabre laser de jardin : poignée chromée enlacée de feuilles, garde en feuilles, lame d'énergie cyan. */
    private fun saber(t: TB): ToolModel {
        val leaf = floatArrayOf(0.36f, 0.74f, 0.26f)
        t.part(M_STEEL) {
            c(STEEL, 1.05f); rod(-0.095f, 0f, 0.10f, 0f, 0.021f)
            c(STEEL, 1.15f); rod(0.095f, 0f, 0.128f, 0f, 0.026f, 0.024f)
        }
        t.part(M_DARK) {
            c(INK, 1.3f)
            for (k in 0..2) rod(-0.085f + k * 0.016f, 0f, -0.078f + k * 0.016f, 0f, 0.0228f, caps = false)
            for (k in 0..1) rod(0.055f + k * 0.016f, 0f, 0.062f + k * 0.016f, 0f, 0.0228f, caps = false)
        }
        t.part(M_PLASTIC) {
            // garde : deux feuilles qui s'écartent ; vrille autour de la poignée
            for (sg in -1..1 step 2) {
                val s = sg.toFloat()
                c(leaf, 1.0f)
                plate(floatArrayOf(0.118f, 0.010f * s, 0.090f, 0.050f * s, 0.098f, 0.090f * s, 0.122f, 0.112f * s, 0.134f, 0.070f * s, 0.130f, 0.020f * s),
                    0.115f, 0.060f * s, 0.005f, 0f, 0.6f)
            }
            c(leaf, 0.85f)
            for (k in 0..3) {
                val x = -0.06f + k * 0.045f
                plate(floatArrayOf(x - 0.016f, 0.0f, x, 0.012f, x + 0.020f, 0.004f, x + 0.004f, -0.008f), x + 0.002f, 0.002f, 0.004f, 0.022f, 0.5f)
            }
        }
        t.part(M_GLOW) {
            col(0.80f, 1.18f, 1.25f)
            rod(0.13f, 0f, 0.66f, 0f, 0.020f, 0.018f, seg = 14)
        }
        return t.model(0f, 0f, 0f, 0.68f, glow = floatArrayOf(0.22f, 0.86f, 1.0f), gx0 = 0.16f, gx1 = 0.64f, gy = 0f, gs = 0.15f)
    }

    /** Tronçonneuse rouge ; [nuke] = NUCLÉAIRE : corps gris canon, rayures de danger, cœur radioactif et chaîne vert fluo. */
    private fun chainsaw(t: TB, nuke: Boolean): ToolModel {
        val cy = -0.05f
        val step = 0.030f
        t.part(M_PLASTIC) {
            if (nuke) col(0.27f, 0.30f, 0.33f) else col(0.94f, 0.18f, 0.13f)
            rbox(0.025f, cy, 0f, 0.115f, 0.066f, 0.050f, 0.40f)
            if (!nuke) { col(1.15f, 1.15f, 1.12f); rbox(0.025f, cy + 0.006f, 0f, 0.075f, 0.010f, 0.0505f, 0.6f) }
            else {
                // rayures jaunes et noires en bas du capot, symbole radioactif
                for (k in 0 until 7) {
                    if (k % 2 == 0) col(1.20f, 0.92f, 0.10f) else c(INK, 1.0f)
                    val x0 = -0.07f + k * 0.026f
                    plate(floatArrayOf(x0, cy - 0.050f, x0 + 0.026f, cy - 0.050f, x0 + 0.038f, cy - 0.030f, x0 + 0.012f, cy - 0.030f), x0 + 0.019f, cy - 0.040f, 0.002f, 0.0505f, 0.1f)
                }
                col(1.25f, 0.98f, 0.12f); disc(0.090f, cy + 0.020f, 0.024f, 0.002f, 0.0505f, 20)
            }
        }
        t.part(M_DARK) {
            c(INK, 1.25f); ring(0.025f, cy + 0.020f, 0.066f, 0.013f, 30f, 150f)
            c(INK, 1.25f); rod(-0.090f, cy - 0.010f, -0.150f, cy - 0.012f, 0.017f)
            c(INK, 1.1f); rbox(0.140f, cy, 0f, 0.012f, 0.040f, 0.034f, 0.5f)
            if (nuke) {
                c(INK, 1.0f)
                for (k in 0..2) {
                    val a0 = Math.toRadians((90.0 + k * 120.0 - 30.0)).toFloat(); val a1 = a0 + Math.toRadians(60.0).toFloat()
                    val ox = 0.090f; val oy = cy + 0.020f
                    plate(floatArrayOf(ox + cos(a0) * 0.007f, oy + sin(a0) * 0.007f, ox + cos(a0) * 0.020f, oy + sin(a0) * 0.020f,
                        ox + cos((a0 + a1) / 2f) * 0.021f, oy + sin((a0 + a1) / 2f) * 0.021f, ox + cos(a1) * 0.020f, oy + sin(a1) * 0.020f, ox + cos(a1) * 0.007f, oy + sin(a1) * 0.007f),
                        ox + cos((a0 + a1) / 2f) * 0.013f, oy + sin((a0 + a1) / 2f) * 0.013f, 0.0015f, 0.0530f, 0.1f)
                }
                disc(0.090f, cy + 0.020f, 0.004f, 0.0015f, 0.0530f, 10)
                c(INK, 1.3f); ball(-0.058f, cy - 0.006f, 0.050f, 0.015f); ball(0.050f, cy - 0.006f, 0.050f, 0.015f)
            }
        }
        // guide-chaîne et chaîne (bande sombre fixe + dents qui défilent : en haut vers l'avant, en bas vers l'arrière)
        val bt = floatArrayOf(0.12f, cy + 0.024f, 0.40f, cy + 0.021f, 0.55f, cy + 0.017f, 0.585f, cy + 0.004f)
        val bb = floatArrayOf(0.12f, cy - 0.024f, 0.40f, cy - 0.021f, 0.55f, cy - 0.017f, 0.585f, cy - 0.004f)
        t.part(M_STEEL) {
            if (nuke) c(STEEL_D, 1.0f) else c(STEEL, 0.95f)
            strip(bt, bb, 0.0055f)
        }
        t.part(if (nuke) M_GLOW else M_DARK) {
            if (nuke) col(0.45f, 1.45f, 0.40f) else c(INK, 1.6f)
            val ct = FloatArray(bt.size) { i -> if (i % 2 == 0) bt[i] else bt[i] + 0.006f }
            strip(ct, bt, 0.0068f, 0f, 0.2f)
            val cb2 = FloatArray(bb.size) { i -> if (i % 2 == 0) bb[i] else bb[i] - 0.006f }
            strip(bb, cb2, 0.0068f, 0f, 0.2f)
        }
        for (row in 0..1) t.part(if (nuke) M_GLOW else M_DARK, move = if (row == 0) MV_CHAIN_TOP else MV_CHAIN_BOT) {
            if (nuke) col(0.55f, 1.55f, 0.45f) else c(INK, 1.9f)
            if (row == 0) teeth(0.13f, 0.53f, cy + 0.029f, 1f, step, 0.013f, 0.018f, 0.0058f, 0f, saw = true)
            else { push(); Matrix.scaleM(m, 0, -1f, 1f, 1f); teeth(-0.53f, -0.13f, cy - 0.029f, -1f, step, 0.013f, 0.018f, 0.0058f, 0f, saw = true); pop() }
        }
        if (nuke) t.part(M_GLOW) {
            col(0.55f, 1.65f, 0.45f)
            rod(-0.050f, cy - 0.006f, 0.042f, cy - 0.006f, 0.012f, caps = false, seg = 14)
        }
        return if (nuke) t.model(0f, 0f, 0f, 0.585f, step = step, buzz = 0.0045f, glow = floatArrayOf(0.40f, 1.0f, 0.30f), gx0 = -0.02f, gx1 = 0.55f, gy = cy, gs = 0.20f)
        else t.model(0f, 0f, 0f, 0.585f, step = step, buzz = 0.004f)
    }
}
