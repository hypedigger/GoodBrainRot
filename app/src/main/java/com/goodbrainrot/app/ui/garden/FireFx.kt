package com.goodbrainrot.app.ui.garden

import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Jardinier Zen — feu de l'ÉPÉE DE FEU, commun aux trois scènes 3D.
// Tout est additif (cartes de l'atlas des particules, case T_FLAME = langue de
// flamme) : pas de fumée, pas de voile sombre, rien ne cache la plante. Le feu
// est joyeux : orange, jaune pâle, braises qui montent et s'éteignent.
// Aucune allocation : appelé à chaque image sur le thread GL.
// ===========================================================================

internal object FireFx {
    /** Case de l'atlas (SliceAssets.atlas) : langue de flamme, pointe en haut. */
    const val T_FLAME = 13
    /** Durée de vie (s) de la traînée de feu à l'écran (une lame ordinaire : 0,2 s). */
    const val TRAIL_T = 0.40f

    private fun tu0(t: Int) = (t % 4) * 0.25f + 0.002f
    private fun tv0(t: Int) = (t / 4) * 0.25f + 0.002f
    private fun tu1(t: Int) = (t % 4) * 0.25f + 0.248f
    private fun tv1(t: Int) = (t / 4) * 0.25f + 0.248f
    private fun frac(x: Float) = x - kotlin.math.floor(x)
    /** Bruit stable par point de la traînée (le point garde sa flamme d'une image à l'autre). */
    private fun hash(a: Float, b: Int) = frac(sin(a * 12.9898f + b * 78.233f) * 43758.547f)

    /**
     * Traînée de l'Épée de feu (pixels écran -> NDC) dans [sb] (programme des effets réglé, uVP = identité) :
     * un arc large rouge-orange, un ruban orange, un cœur jaune pâle, puis des langues de flamme qui montent le long de
     * l'arc pendant qu'il refroidit ; au bout du doigt, une boule de feu. [hw] = demi-largeur de la bande de coupe (px).
     * Les tableaux sont ceux de la traînée de la scène (tampon circulaire de [n] points, [tS] = numéro du geste).
     */
    fun trail(sb: FxBatch, tX: FloatArray, tY: FloatArray, tT: FloatArray, tS: IntArray, tHead: Int, tCount: Int, n: Int, clock: Float,
              viewW: Float, viewH: Float, hw: Float, fingerDown: Boolean, fingerX: Float, fingerY: Float) {
        val sx = 2f / viewW; val sy = 2f / viewH
        if (tCount >= 2) {
            // trois rubans : halo rouge-orange, flamme orange, cœur presque blanc
            for (pass in 0..2) {
                val w = when (pass) { 0 -> hw * 1.45f; 1 -> hw * 0.70f; else -> max(2.5f, hw * 0.16f) }
                val cr = 1f; val cg = when (pass) { 0 -> 0.30f; 1 -> 0.58f; else -> 0.93f }; val cb = when (pass) { 0 -> 0.05f; 1 -> 0.12f; else -> 0.62f }
                val amul = when (pass) { 0 -> 0.50f; 1 -> 0.70f; else -> 1f }
                for (k in tCount - 1 downTo 1) {
                    val i1 = (tHead - k + n) % n; val i0 = (i1 - 1 + n) % n
                    if (tS[i0] != tS[i1]) continue
                    val age0 = clock - tT[i0]; val age1 = clock - tT[i1]
                    if (age1 > TRAIL_T) continue
                    val f0 = (1f - age0 / TRAIL_T).coerceIn(0f, 1f); val f1 = (1f - age1 / TRAIL_T).coerceIn(0f, 1f)
                    var dx = tX[i1] - tX[i0]; var dy = tY[i1] - tY[i0]
                    val l = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-3f); dx /= l; dy /= l
                    // le ruban se resserre en refroidissant (le cœur plus vite que le halo)
                    val k0 = if (pass == 2) f0 * f0 else f0; val k1 = if (pass == 2) f1 * f1 else f1
                    val w0 = w * (0.35f + 0.65f * k0); val w1 = w * (0.35f + 0.65f * k1)
                    sb.quad4((tX[i0] - dy * w0) * sx - 1f, 1f - (tY[i0] + dx * w0) * sy, (tX[i0] + dy * w0) * sx - 1f, 1f - (tY[i0] - dx * w0) * sy,
                        (tX[i1] + dy * w1) * sx - 1f, 1f - (tY[i1] - dx * w1) * sy, (tX[i1] - dy * w1) * sx - 1f, 1f - (tY[i1] + dx * w1) * sy,
                        tu0(T_BEAM), tv0(T_BEAM), tu1(T_BEAM), tv1(T_BEAM), cr, cg, cb, k0 * amul, k1 * amul, 2f)
                }
            }
            // langues de flamme : elles naissent sur l'arc, grandissent, montent et s'éteignent (une sur deux points)
            for (k in tCount - 1 downTo 0) {
                val i = (tHead - 1 - k + n * 2) % n
                val age = clock - tT[i]
                if (age > TRAIL_T || age < 0f) continue
                val h0 = hash(tT[i], i)
                if (h0 < 0.35f) continue
                val f = 1f - age / TRAIL_T
                val grow = (age / 0.08f).coerceAtMost(1f)
                val flick = 0.80f + 0.20f * sin(clock * 31f + h0 * 40f) + 0.10f * sin(clock * 53f + i)
                val h = hw * (1.3f + 1.6f * h0) * grow * (0.45f + 0.55f * f) * flick
                val w = hw * (0.55f + 0.35f * h0) * (0.6f + 0.4f * f)
                val rise = age * hw * 4.5f                       // la flamme monte en se détachant de l'arc
                val sway = sin(clock * 9f + h0 * 20f) * w * 0.45f
                val bx = tX[i]; val by = tY[i] - rise
                tongue(sb, sx, sy, bx, by, bx + sway, by - h, w, 1f, 0.62f, 0.20f, f * 0.85f)
                tongue(sb, sx, sy, bx, by + h * 0.04f, bx + sway * 0.6f, by - h * 0.55f, w * 0.5f, 1f, 0.92f, 0.55f, f * 0.75f)
            }
        }
        if (fingerDown && fingerX >= 0f) {
            // boule de feu au bout du doigt : halo orange + deux flammes qui dansent
            val s = hw * 2.4f
            sb.quad4((fingerX - s) * sx - 1f, 1f - (fingerY - s) * sy, (fingerX - s) * sx - 1f, 1f - (fingerY + s) * sy,
                (fingerX + s) * sx - 1f, 1f - (fingerY + s) * sy, (fingerX + s) * sx - 1f, 1f - (fingerY - s) * sy,
                tu0(T_DISC), tv0(T_DISC), tu1(T_DISC), tv1(T_DISC), 1f, 0.45f, 0.10f, 0.65f, 0.65f, 2f)
            val fl = 0.85f + 0.15f * sin(clock * 27f)
            tongue(sb, sx, sy, fingerX, fingerY + hw * 0.5f, fingerX + sin(clock * 11f) * hw * 0.3f, fingerY - hw * 2.6f * fl, hw * 0.95f, 1f, 0.60f, 0.18f, 0.9f)
            tongue(sb, sx, sy, fingerX, fingerY + hw * 0.3f, fingerX + sin(clock * 13f) * hw * 0.2f, fingerY - hw * 1.5f * fl, hw * 0.5f, 1f, 0.95f, 0.65f, 0.9f)
        }
    }

    /** Langue de flamme d'écran : base (bx, by), pointe (tx, ty), demi-largeur [w] (pixels). */
    private fun tongue(sb: FxBatch, sx: Float, sy: Float, bx: Float, by: Float, tx: Float, ty: Float, w: Float, r: Float, g: Float, b: Float, a: Float) {
        if (a <= 0.01f) return
        var dx = tx - bx; var dy = ty - by
        val l = sqrt(dx * dx + dy * dy)
        if (l < 1f) return
        dx /= l; dy /= l
        val px = -dy * w; val py = dx * w
        // la base de la case est un peu sous le point (le bas rond de la flamme)
        val b0x = bx - dx * l * 0.08f; val b0y = by - dy * l * 0.08f
        sb.quad4((tx + px) * sx - 1f, 1f - (ty + py) * sy, (b0x + px) * sx - 1f, 1f - (b0y + py) * sy,
            (b0x - px) * sx - 1f, 1f - (b0y - py) * sy, (tx - px) * sx - 1f, 1f - (ty - py) * sy,
            tu0(T_FLAME), tv0(T_FLAME), tu1(T_FLAME), tv1(T_FLAME), r, g, b, a, a, 2f)
    }

    /**
     * Langue de flamme du monde (face caméra) : base en (x, y, z), axe [ux, uy, uz] (unitaire : vers la pointe), hauteur [h],
     * demi-largeur [w] ; [rx..rz] = droite de la caméra.
     */
    fun flame(sb: FxBatch, x: Float, y: Float, z: Float, ux: Float, uy: Float, uz: Float, h: Float, w: Float,
              rx: Float, ry: Float, rz: Float, r: Float, g: Float, b: Float, a: Float) {
        // largeur : droite de la caméra rendue perpendiculaire à l'axe de la flamme
        val d = rx * ux + ry * uy + rz * uz
        var px = rx - ux * d; var py = ry - uy * d; var pz = rz - uz * d
        val pl = sqrt(px * px + py * py + pz * pz)
        if (pl < 1e-3f) return
        px /= pl; py /= pl; pz /= pl
        val hh = h * 0.54f
        sb.quad(x + ux * h * 0.46f, y + uy * h * 0.46f, z + uz * h * 0.46f, px * w, py * w, pz * w, ux * hh, uy * hh, uz * hh,
            0f, 0f, 1f, tu0(T_FLAME), tv0(T_FLAME), tu1(T_FLAME), tv1(T_FLAME), r, g, b, a, 2f)
    }

    private const val T_DISC = 3
    private const val T_BEAM = 6
}
