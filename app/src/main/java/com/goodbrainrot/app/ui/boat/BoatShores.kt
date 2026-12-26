package com.goodbrainrot.app.ui.boat

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Turbo Glisse » — ce qui pousse et se dresse sur les rivages : c'est la nature qui montre la route.
//
// Pour chaque rive et chaque genre de rivage (table de BoatTrack.SHORES) : murets de rochers ronds, têtes de corail qui
// affleurent, palétuviers sur leurs racines, touffes de roseaux, palmiers, buissons, pontons, parasols, une arche de pierre.
// Tout est posé d'après la ligne d'eau (écart e ≥ 0,3 m côté terre) : rien ne dépasse dans l'eau navigable, et ce qui est
// haut reste assez loin du bord pour ne jamais passer devant le bateau ni devant la route.
// ===========================================================================
internal class BoatShores(private val b: BoatMeshBuilder) {
    private val rnd = java.util.Random(1207)
    private val tr = BoatTrack
    private var x = 0f; private var z = 0f; private var h = 0f

    private fun rf() = rnd.nextFloat()

    /** Point à [e] mètres de la ligne d'eau (côté terre), rive [sd] ; faux s'il tombe trop près d'un autre tronçon. */
    private fun at(i: Int, sd: Int, e: Float): Boolean {
        val s = if (sd == 0) -1f else 1f
        val lat = s * (tr.edge[sd][i] + e)
        x = tr.px[i] - tr.tz[i] * lat; z = tr.pz[i] + tr.tx[i] * lat
        h = tr.groundAt(x, z)
        return tr.edgeAt(x, z) > e - 1.2f
    }

    private fun anchor(flag: Float) { b.ax = if (flag == 0f) 0f else x; b.az = if (flag == 0f) 0f else z; b.flag = flag }

    /** Avance le long d'une rive : [f] est appelée tous les [step] mètres (un peu irrégulier) là où le rivage est de genre [kind]. */
    private inline fun along(sd: Int, kind: Int, step: Float, f: (Int) -> Unit) {
        var m = step * 0.5f
        while (m < tr.length) {
            val i = tr.at(m)
            if (tr.kind[sd][i] == kind) f(i)
            m += step * (0.75f + 0.5f * rf())
        }
    }

    fun build() {
        for (sd in 0..1) {
            rocks(sd); cliffs(sd); reef(sd); mangrove(sd); reeds(sd); beach(sd); bars(sd)
        }
        village()
        arch()
        buoys()
        b.ax = 0f; b.az = 0f; b.flag = 0f
    }

    // ------------------------------------------------------------------ roches
    private val col = FloatArray(3)

    private fun boulder(r: Float, sink: Float, squash: Float, seg: Int) {
        BoatMeshes.rockColor(x, z, col)
        val k = 0.88f + 0.20f * rf()
        anchor(0f)
        b.ball(x, h + r * squash * (1f - sink), z, r * (1f + 0.2f * rf()), r * squash, r, seg, min(1f, col[0] * k), min(1f, col[1] * k), min(1f, col[2] * k), 0.26f, rf() * 40f, cut = 0.75f)
    }

    /** Muret de gros galets ronds, au ras de l'eau ; un second rang plus haut derrière, et quelques buissons. */
    private fun rocks(sd: Int) {
        along(sd, BoatTrack.ROCK, 2.5f) { i ->
            val r = 1.15f + 0.65f * rf()
            if (at(i, sd, r * 1.12f)) boulder(r, 0.45f, 0.95f, 8)
        }
        along(sd, BoatTrack.ROCK, 6.5f) { i ->
            val r = 1.5f + 0.8f * rf()           // (pas plus haut : la caméra passe tout près, à 3,5 m de l'eau)
            if (at(i, sd, 3.9f + 1.4f * rf())) boulder(r, 0.40f, 1.05f, 9)
        }
        along(sd, BoatTrack.ROCK, 9f) { i -> if (at(i, sd, 5.5f + 2f * rf()) && h > 0.6f) bush(0.8f + 0.5f * rf()) }
    }

    // profil de la paroi : écart à la ligne d'eau, hauteur
    private val faceE = floatArrayOf(0.0f, 0.30f, 0.55f, 1.05f, 1.75f, 3.0f, 5.0f)
    private val faceY = floatArrayOf(-1.4f, 0.75f, 1.7f, 2.55f, 3.05f, 3.2f, 0f)

    /** Paroi de pierre en gradins ronds, posée sur la ligne d'eau ; l'herbe commence sur le replat du dessus. */
    private fun cliffFace(sd: Int) {
        val step = 2; val rows = faceE.size
        var i0 = 0
        while (i0 < tr.n) {
            if (tr.kind[sd][i0] != BoatTrack.CLIFF) { i0++; continue }
            var i1 = i0; while (i1 < tr.n && tr.kind[sd][i1] == BoatTrack.CLIFF) i1++
            val nc = (i1 - i0) / step
            val p = FloatArray((nc + 1) * rows * 3); val nn = FloatArray((nc + 1) * rows * 3)
            for (c in 0..nc) {
                val i = min(i0 + c * step, tr.n - 1); val m = i * BoatTrack.STEP
                val end = min(c, nc - c) * step * BoatTrack.STEP
                val grow = (end / 9f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }       // la paroi naît du rivage voisin
                val crease = (1f - abs(sin(m * 0.62f + 3.5f * BoatTrack.noise(m * 0.09f, 2f)))).pow(2)
                val tall = (1f - 0.12f * crease) * (0.86f + 0.34f * BoatTrack.noise(m * 0.10f, 5f + sd)) * (0.35f + 0.65f * grow)
                for (q in 0 until rows) {
                    // piliers ronds côte à côte (creux entre deux), un peu décalés d'une couche à l'autre
                    val bulge = if (q in 1..5) (BoatTrack.noise(m * 0.33f, q * 0.8f + sd * 9f) - 0.5f) * 0.7f else 0f
                    at(i, sd, max(0.05f, faceE[q] + bulge + (if (q in 1..4) 0.95f * crease else 0f)))
                    val o = (c * rows + q) * 3
                    p[o] = x; p[o + 2] = z
                    p[o + 1] = if (q == rows - 1) h - 0.25f else if (q == 0) faceY[0] else faceY[q] * tall
                }
            }
            // normales lissées (différences entre voisins)
            for (c in 0..nc) for (q in 0 until rows) {
                val a = (max(c - 1, 0) * rows + q) * 3; val d = (min(c + 1, nc) * rows + q) * 3
                val e = (c * rows + max(q - 1, 0)) * 3; val f = (c * rows + min(q + 1, rows - 1)) * 3
                val ux = p[d] - p[a]; val uy = p[d + 1] - p[a + 1]; val uz = p[d + 2] - p[a + 2]
                val vx = p[f] - p[e]; val vy = p[f + 1] - p[e + 1]; val vz = p[f + 2] - p[e + 2]
                var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
                val l = max(sqrt(nx * nx + ny * ny + nz * nz), 1e-6f) * (if (ny < 0f) -1f else 1f); nx /= l; ny /= l; nz /= l
                val o = (c * rows + q) * 3; nn[o] = nx; nn[o + 1] = ny; nn[o + 2] = nz
            }
            anchor(0f)
            for (c in 0 until nc) for (q in 0 until rows - 1) {
                face(p, nn, c * rows + q, q); face(p, nn, (c + 1) * rows + q, q); face(p, nn, (c + 1) * rows + q + 1, q + 1)
                face(p, nn, c * rows + q, q); face(p, nn, (c + 1) * rows + q + 1, q + 1); face(p, nn, c * rows + q + 1, q + 1)
            }
            i0 = i1
        }
    }

    private val strata = floatArrayOf(0.62f, 0.80f, 1.06f, 0.84f, 1.08f, 1f, 1f)

    private fun face(p: FloatArray, nn: FloatArray, k: Int, q: Int) {
        val o = k * 3
        BoatMeshes.rockColor(p[o], p[o + 2], col)
        val n = BoatTrack.noise(p[o] * 0.35f, p[o + 2] * 0.35f)
        // couches de pierre bien visibles, pied assombri par l'eau
        val band = strata[q] + 0.14f * (n - 0.5f)
        val g = if (q >= 5) 1f else if (q == 4) 0.55f else 0f
        b.v(p[o], p[o + 1], p[o + 2], nn[o], nn[o + 1], nn[o + 2],
            min(1f, col[0] * band * (1f - g) + (0.40f + 0.12f * n) * g), min(1f, col[1] * band * (1f - g) + (0.74f + 0.08f * n) * g), min(1f, col[2] * band * (1f - g) + (0.36f + 0.05f * n) * g))
    }

    private fun cliffs(sd: Int) {
        cliffFace(sd)
        along(sd, BoatTrack.CLIFF, 7.5f) { i ->
            val r = 0.7f + 0.9f * rf()
            if (at(i, sd, r * 1.05f)) { h = 0f; boulder(r, 0.75f, 0.95f, 8) }
        }
        along(sd, BoatTrack.CLIFF, 7f) { i -> if (at(i, sd, 5f + 3f * rf())) bush(0.9f + 0.7f * rf()) }
        along(sd, BoatTrack.CLIFF, 8f) { i ->
            if (at(i, sd, 8.5f + 5f * rf()) && h > 1.5f) { if (rnd.nextInt(3) == 0) palm() else roundTree(1.5f + 0.8f * rf()) }
        }
    }

    // ------------------------------------------------------------------ corail
    private val coralCol = floatArrayOf(1f, 0.45f, 0.52f, 1f, 0.60f, 0.32f, 0.72f, 0.48f, 0.92f, 0.98f, 0.52f, 0.72f, 0.36f, 0.78f, 0.74f)

    /** Récif : une ligne serrée de têtes de corail qui affleurent, d'autres plus loin, et de petits rochers. */
    private fun reef(sd: Int) {
        along(sd, BoatTrack.REEF, 2.2f) { i -> if (at(i, sd, 0.9f + 0.6f * rf())) coral(1f) }
        along(sd, BoatTrack.REEF, 5.5f) { i -> if (at(i, sd, 3.5f + 5f * rf())) coral(1.25f) }
        along(sd, BoatTrack.REEF, 15f) { i ->
            val r = 1.0f + 0.7f * rf()
            if (at(i, sd, 2.0f + 2.5f * rf())) boulder(r, 0.05f, 0.9f, 8)
        }
        // de loin en loin, un îlot minuscule avec un ou deux palmiers : la courbe se lit de loin
        along(sd, BoatTrack.REEF, 34f) { i -> if (at(i, sd, 7f)) { islet(3.4f); palm() } }
    }

    private fun coral(k: Float) {
        val c = rnd.nextInt(5) * 3; val r = coralCol[c]; val g = coralCol[c + 1]; val bl = coralCol[c + 2]
        anchor(0f)
        val y = h - 0.05f
        when (rnd.nextInt(3)) {
            0 -> for (q in 0 until 2) {                     // boules bosselées
                val a = q * 3.1f + rf(); val o = 0.36f * k
                val s = (0.42f + 0.25f * rf()) * k
                b.ball(x + cos(a) * o, y + s * 0.9f, z + sin(a) * o, s, s * 1.15f, s, 7, r, g, bl, 0.14f, rf() * 20f, r * 0.75f, g * 0.75f, bl * 0.8f, -0.1f, cut = 0.75f)
            }
            1 -> for (q in 0 until 6) {                     // branches, bout clair
                val a = q * 1.05f + rf() * 0.5f; val l = (0.30f + 0.25f * rf()) * k; val t = (0.95f + 0.45f * rf()) * k
                val mx = x + cos(a) * l * 0.6f; val mz = z + sin(a) * l * 0.6f; val my = y + t * 0.6f
                b.cyl(x, y - 0.1f, z, mx, my, mz, 0.15f * k, 0.12f * k, 5, r, g, bl, false)
                b.cyl(mx, my, mz, x + cos(a) * l * 1.5f, y + t, z + sin(a) * l * 1.5f, 0.12f * k, 0.07f * k, 5, min(1f, r + 0.15f), min(1f, g + 0.28f), min(1f, bl + 0.25f))
            }
            else -> {                                       // plateaux
                b.cyl(x, y - 0.1f, z, x, y + 0.72f * k, z, 0.22f * k, 0.30f * k, 6, r * 0.8f, g * 0.8f, bl * 0.8f, false)
                b.cyl(x, y + 0.70f * k, z, x, y + 0.84f * k, z, 0.75f * k, 0.95f * k, 10, r, g, bl)
            }
        }
    }

    private fun islet(r: Float) {
        anchor(0f)
        b.ball(x, h - 0.1f, z, r, 0.95f - h * 0.6f, r, 12, 0.97f, 0.89f, 0.68f, 0.05f, rf() * 9f, cut = 0.65f)
        b.ball(x, h + 0.25f, z, r * 0.62f, 1.05f - h * 0.6f, r * 0.62f, 10, 0.46f, 0.76f, 0.38f, 0.06f, rf() * 9f, cut = 0.6f)
        h = h + 1.1f - h * 0.6f
    }

    // ------------------------------------------------------------------ mangrove et roseaux
    private fun mangrove(sd: Int) {
        along(sd, BoatTrack.MANGROVE, 4.4f) { i -> if (at(i, sd, 1.9f + 0.6f * rf())) mangroveTree(0.85f + 0.2f * rf()) }
        along(sd, BoatTrack.MANGROVE, 7.5f) { i -> if (at(i, sd, 5.5f + 2.5f * rf())) mangroveTree(1.15f + 0.3f * rf()) }
        along(sd, BoatTrack.MANGROVE, 3.4f) { i -> if (at(i, sd, 0.5f + 0.5f * rf())) reedClump(0.62f, false) }
    }

    /** Palétuvier : racines en échasses qui plongent dans l'eau, tronc court, couronne ronde. */
    private fun mangroveTree(k: Float) {
        anchor(2f)
        val y0 = max(h, -0.4f); val top = y0 + 1.15f * k
        val roots = if (k > 1.1f) 3 else 5                // (second rang : on voit à peine ses racines)
        for (q in 0 until roots) {
            val a = q * 6.283f / roots + rf() * 0.5f; val o = (0.85f + 0.35f * rf()) * k
            val kx = x + cos(a) * o * 0.65f; val kz = z + sin(a) * o * 0.65f; val ky = y0 + 0.72f * k
            b.cyl(x + cos(a) * o, y0 - 0.5f, z + sin(a) * o, kx, ky, kz, 0.065f, 0.075f, 4, 0.55f, 0.38f, 0.28f, false)
            b.cyl(kx, ky, kz, x, top, z, 0.075f, 0.10f, 4, 0.55f, 0.38f, 0.28f, false)
        }
        b.cyl(x, top - 0.15f, z, x, top + 0.9f * k, z, 0.15f, 0.11f, 5, 0.58f, 0.41f, 0.30f, false)
        val s = 0.88f + 0.24f * rf()
        for (q in 0 until 3) {
            val a = q * 2.0944f + rf(); val o = 0.55f * k
            b.ball(x + cos(a) * o, top + (1.15f + 0.25f * rf()) * k, z + sin(a) * o, 0.95f * k, 0.70f * k, 0.95f * k, 7, 0.24f * s, 0.62f * s, 0.36f * s, 0.16f, rf() * 30f, 0.17f * s, 0.48f * s, 0.31f * s, -0.15f)
        }
        b.ball(x, top + 1.75f * k, z, 0.85f * k, 0.62f * k, 0.85f * k, 7, 0.32f * s, 0.72f * s, 0.38f * s, 0.16f, rf() * 30f)
    }

    private fun reeds(sd: Int) {
        along(sd, BoatTrack.REEDS, 1.5f) { i -> if (at(i, sd, 0.6f + 0.8f * rf())) reedClump(0.9f, rnd.nextInt(3) == 0) }
        along(sd, BoatTrack.REEDS, 1.9f) { i -> if (at(i, sd, 2.2f + 1.6f * rf())) reedClump(1.15f, true) }
        along(sd, BoatTrack.REEDS, 3.0f) { i -> if (at(i, sd, 4.5f + 3f * rf())) reedClump(1.3f, true) }
        along(sd, BoatTrack.REEDS, 21f) { i -> if (at(i, sd, 5.5f + 2f * rf())) roundTree(1.2f + 0.5f * rf()) }
    }

    /** Touffe de roseaux : lames effilées, et des massettes brunes ([cattail]). */
    private fun reedClump(k: Float, cattail: Boolean) {
        anchor(2f)
        val y0 = max(h, -0.5f) - 0.15f; val g0 = 0.85f + 0.25f * rf()
        for (q in 0 until 9) {
            val a = q * 0.698f + rf() * 0.5f; val o = 0.32f * rf() + 0.08f; val hh = (1.1f + 0.7f * rf()) * k; val out = o + 0.38f * k
            val bx = x + cos(a) * o; val bz = z + sin(a) * o; val wx = -sin(a) * 0.075f; val wz = cos(a) * 0.075f
            val mx = x + cos(a) * (o + 0.10f); val mz = z + sin(a) * (o + 0.10f)
            b.quad(bx - wx, y0, bz - wz, bx + wx, y0, bz + wz, mx + wx, y0 + hh * 0.6f, mz + wz, mx - wx, y0 + hh * 0.6f, mz - wz, 0.40f * g0, 0.66f * g0, 0.28f * g0)
            b.tri(mx - wx, y0 + hh * 0.6f, mz - wz, mx + wx, y0 + hh * 0.6f, mz + wz, x + cos(a) * out, y0 + hh, z + sin(a) * out, 0.58f * g0, 0.80f * g0, 0.36f * g0)
        }
        if (cattail) for (q in 0 until 2) {
            val a = rf() * 6.283f; val px = x + cos(a) * 0.22f; val pz = z + sin(a) * 0.22f; val hh = (1.7f + 0.4f * rf()) * k
            b.cyl(px, y0, pz, px, y0 + hh, pz, 0.025f, 0.02f, 4, 0.50f, 0.68f, 0.32f, false)
            b.cyl(px, y0 + hh - 0.05f, pz, px, y0 + hh + 0.38f, pz, 0.075f, 0.065f, 6, 0.50f, 0.30f, 0.18f)
        }
    }

    // ------------------------------------------------------------------ plages
    private fun beach(sd: Int) {
        // palmiers en bosquets : toujours en retrait, les palmes ne pendent pas au-dessus de l'eau navigable
        along(sd, BoatTrack.BEACH, 10.5f) { i -> if (at(i, sd, 5.5f + 4.5f * rf()) && h > 0.7f) palm() }
        along(sd, BoatTrack.BEACH, 13f) { i -> if (at(i, sd, 4.8f + 5f * rf()) && h > 0.8f) bush(0.7f + 0.6f * rf()) }
        along(sd, BoatTrack.BEACH, 19f) { i -> val r = 0.5f + 0.5f * rf(); if (at(i, sd, 1.2f + 1.4f * rf())) boulder(r, 0.4f, 0.8f, 7) }
        along(sd, BoatTrack.BEACH, 23f) { i -> if (at(i, sd, 11f + 3f * rf()) && h > 1.2f) roundTree(1.4f + 0.7f * rf()) }
    }

    /** Bancs de sable nus : une ligne claire, quelques galets et touffes d'herbe. */
    private fun bars(sd: Int) {
        along(sd, BoatTrack.SANDBAR, 11f) { i -> val r = 0.45f + 0.45f * rf(); if (at(i, sd, 1.0f + 1.6f * rf())) boulder(r, 0.4f, 0.8f, 7) }
        along(sd, BoatTrack.SANDBAR, 9f) { i -> if (at(i, sd, 2.0f + 1.8f * rf())) reedClump(0.7f, false) }
    }

    private fun palm() {
        BoatMeshes.palm(b, x, h - 0.1f, z, 4.2f + 2.4f * rf(), rf() * 6.283f, 0.6f + 1.1f * rf(), rnd)
    }

    private fun bush(s: Float) {
        anchor(2f)
        val g = 0.85f + 0.25f * rf()
        b.ball(x, h + s * 0.45f, z, s, s * 0.8f, s, 8, 0.36f * g, 0.72f * g, 0.34f * g, 0.14f, rf() * 30f, 0.27f * g, 0.57f * g, 0.29f * g, -0.1f, cut = 0.75f)
        b.ball(x + s * 0.8f, h + s * 0.25f, z + s * 0.3f, s * 0.65f, s * 0.55f, s * 0.65f, 6, 0.42f * g, 0.76f * g, 0.36f * g, 0.14f, rf() * 30f, cut = 0.65f)
    }

    /** Arbre-boule : tronc court et houppier tout rond. */
    private fun roundTree(s: Float) {
        anchor(2f)
        val g = 0.88f + 0.22f * rf()
        b.cyl(x, h - 0.2f, z, x, h + s * 1.3f, z, 0.20f, 0.14f, 6, 0.60f, 0.44f, 0.30f, false)
        b.ball(x, h + s * 1.9f, z, s, s * 0.95f, s, 11, 0.34f * g, 0.70f * g, 0.36f * g, 0.10f, rf() * 30f, 0.26f * g, 0.56f * g, 0.31f * g, -0.15f)
        b.ball(x + s * 0.35f, h + s * 2.5f, z - s * 0.2f, s * 0.6f, s * 0.55f, s * 0.6f, 8, 0.44f * g, 0.78f * g, 0.40f * g, 0.10f, rf() * 30f)
    }

    // ------------------------------------------------------------------ constructions
    /** Cabanes et parasols de la grande baie, pontons le long du chenal. */
    private fun village() {
        var k = 0
        for (m in floatArrayOf(842f, 868f, 893f, 921f, 948f)) {
            val i = tr.at(m)
            if (at(i, 1, 8.5f + 1.5f * (k % 2))) BoatMeshes.hut(b, x, z, atan2(-(x - tr.px[i]), -(z - tr.pz[i])), k % 4)
            if (at(tr.at(m + 9f), 1, 3.6f)) parasol(k)
            if (at(tr.at(m + 13f), 1, 4.4f)) parasol(k + 1)
            k++
        }
        for (m in floatArrayOf(20f, 34f, 650f, 706f)) { if (at(tr.at(m), if (m > 100f) 0 else 1, 3.8f)) parasol(k); k++ }
        dock(1, 958f, 976f); dock(1, 10f, 26f); dock(0, 664f, 684f)
    }

    private val paraCol = floatArrayOf(0.98f, 0.47f, 0.40f, 0.20f, 0.62f, 0.90f, 0.98f, 0.66f, 0.30f, 0.45f, 0.78f, 0.55f)

    private fun parasol(k: Int) {
        anchor(0f)
        val c = (k % 4) * 3
        b.cyl(x, h - 0.2f, z, x + 0.15f, h + 2.1f, z, 0.05f, 0.05f, 5, 0.97f, 0.96f, 0.92f, false)
        val n = 10
        for (q in 0 until n) {
            val a0 = q * 2f * PI.toFloat() / n; val a1 = (q + 1) * 2f * PI.toFloat() / n
            val w = q % 2 == 0
            b.tri(x + 0.15f, h + 2.35f, z, x + 0.15f + cos(a1) * 1.35f, h + 1.75f, z + sin(a1) * 1.35f, x + 0.15f + cos(a0) * 1.35f, h + 1.75f, z + sin(a0) * 1.35f,
                if (w) 0.99f else paraCol[c], if (w) 0.98f else paraCol[c + 1], if (w) 0.95f else paraCol[c + 2])
        }
        // serviette
        b.box(x + 1.3f, max(tr.groundAt(x + 1.3f, z + 0.5f), h) + 0.06f, z + 0.5f, 0.42f, 0.04f, 0.85f, 0.4f, paraCol[c], paraCol[c + 1], paraCol[c + 2])
    }

    /** Ponton de bois qui longe le chenal, juste derrière la ligne d'eau : c'est lui que la coque touche. */
    private fun dock(sd: Int, m0: Float, m1: Float) {
        var m = m0; var q = 0
        while (m <= m1) {
            val i = tr.at(m)
            at(i, sd, 0.35f + 1.0f)
            anchor(0f)
            val yaw = atan2(tr.tx[i], tr.tz[i]); val w = if (q % 2 == 0) 1f else 0.9f
            b.box(x, 0.95f, z, 1.0f, 0.07f, 0.46f, yaw, 0.78f * w, 0.58f * w, 0.39f * w)
            if (q % 4 == 0) for (e in floatArrayOf(0.35f, 2.35f)) {
                at(i, sd, e); val tall = if (q % 8 == 0) 1.75f else 1.2f
                b.cyl(x, -2.5f, z, x, tall, z, 0.13f, 0.13f, 7, 0.55f, 0.40f, 0.28f)
                if (tall > 1.5f) b.ball(x, tall + 0.1f, z, 0.17f, 0.15f, 0.17f, 6, 0.99f, 0.97f, 0.92f)
            }
            m += 1f; q++
        }
        // passerelle vers la plage
        val i = tr.at((m0 + m1) / 2f)
        val yaw = atan2(tr.tx[i], tr.tz[i])
        for (k in 0 until 5) if (at(i, sd, 2.8f + k * 0.95f)) b.box(x, 0.95f + k * 0.10f, z, 0.44f, 0.06f, 0.8f, yaw, 0.74f, 0.55f, 0.37f)
    }

    /** Arche naturelle au-dessus du chenal : deux gros piliers posés sur les berges, une voûte haute (≥ 8 m) et de l'herbe dessus. */
    private fun arch() {
        val i = tr.at(BoatCourses.LAGOON_ARCH_M)
        val rx = -tr.tz[i]; val rz = tr.tx[i]; val fx = tr.tx[i]; val fz = tr.tz[i]
        val wl = tr.edge[0][i] + 4.3f; val wr = tr.edge[1][i] + 4.3f
        val na = 30; val ns = 14
        anchor(0f)
        val p = FloatArray((na + 1) * (ns + 1) * 3)
        for (a in 0..na) {
            val t = a.toFloat() / na; val ph = t * PI.toFloat()
            val c = cos(ph); val s = max(sin(ph), 0f)
            val lat = if (c < 0f) c * wl else c * wr
            val cy = -1.5f + 13.2f * s.pow(0.72f)
            val rad = 3.1f - 1.0f * s.pow(1.5f)
            for (q in 0..ns) {
                val b0 = (q % ns) * 2f * PI.toFloat() / ns
                val u = cos(b0); val v = sin(b0)            // u : vers l'extérieur de la voûte, v : le long du chenal
                val nl = BoatTrack.noise(t * 9f + 3f, b0 * 1.3f + 11f) - 0.5f
                val r = rad * (1f + 0.42f * nl)
                val o = (a * (ns + 1) + q) * 3
                val l2 = lat + c * u * r
                p[o] = tr.px[i] + rx * l2 + fx * v * r * 1.15f; p[o + 1] = cy + s * u * r; p[o + 2] = tr.pz[i] + rz * l2 + fz * v * r * 1.15f
            }
        }
        BoatMeshes.rockColor(tr.px[i], tr.pz[i], col)
        for (a in 0 until na) for (q in 0 until ns) {
            val o0 = (a * (ns + 1) + q) * 3; val o1 = o0 + 3; val o2 = o0 + (ns + 1) * 3; val o3 = o2 + 3
            // couches de pierre : bandes claires et foncées selon la hauteur (au sommet près) ; herbe sur le dessus de la voûte
            val top = cos((q + 0.5f) * 2f * PI.toFloat() / ns) > 0.55f && (p[o0 + 1] + p[o3 + 1]) / 2f > 8.5f
            fun av(o: Int, aa: Int, qq: Int) {
                val ph = aa * PI.toFloat() / na; val b0 = qq * 2f * PI.toFloat() / ns; val ln = cos(ph) * cos(b0); val v = sin(b0)
                val k = 0.93f + 0.10f * sin(p[o + 1] * 1.5f)
                b.v(p[o], p[o + 1], p[o + 2], rx * ln + fx * v, sin(ph) * cos(b0), rz * ln + fz * v,
                    if (top) 0.46f else col[0] * k, if (top) 0.76f else col[1] * k, if (top) 0.36f else col[2] * k)
            }
            av(o0, a, q); av(o1, a, q + 1); av(o3, a + 1, q + 1)
            av(o0, a, q); av(o3, a + 1, q + 1); av(o2, a + 1, q)
        }
        // éboulis au pied des piliers
        for (sd in 0..1) for (k in -2..2) if (k != 0) {
            val r = 1.3f + 0.6f * rf()
            if (at(tr.at(BoatCourses.LAGOON_ARCH_M + k * 2.6f), sd, r * 1.15f)) boulder(r, 0.45f, 1f, 8)
        }
        for (k in -1..1) {
            x = tr.px[i] + rx * k * 3.2f; z = tr.pz[i] + rz * k * 3.2f; h = 13.0f - abs(k) * 0.5f
            bush(0.8f + 0.3f * rf())
        }
    }

    // ------------------------------------------------------------------ les quelques bouées qui restent
    /** Nombre de bouées posées (journal, tests). */
    var buoyCount = 0; private set

    /**
     * Seulement là où elles aident : porte de départ, entrée des virages serrés (côté extérieur), et les passes où le
     * rivage est bas. Corail à droite, bleu roi à gauche.
     */
    private fun buoys() {
        for (m in floatArrayOf(-7f, 7f)) for (sd in 0..1) buoy(m, sd, true)
        for (m in floatArrayOf(286f, 294f, 302f)) buoy(m, 1, m == 294f)
        for (m in floatArrayOf(488f, 496f, 504f)) buoy(m, 1, m == 496f)
        for (m in floatArrayOf(632f, 640f, 648f)) buoy(m, 0, m == 640f)
        for (m in floatArrayOf(818f, 826f, 834f)) buoy(m, 1, m == 826f)
        for (m in floatArrayOf(72f, 108f, 144f, 180f)) buoy(m, 1, false)
        for (m in floatArrayOf(604f, 618f)) for (sd in 0..1) buoy(m, sd, false)
    }

    private fun buoy(m: Float, sd: Int, tall: Boolean) {
        if (!at(tr.at(m), sd, -0.15f)) return
        buoyCount++
        anchor(1f)
        if (sd == 1) b.ball(x, 0.12f, z, 0.5f, 0.46f, 0.5f, 8, 0.99f, 0.47f, 0.40f, 0f, 0f, 0.99f, 0.98f, 0.95f, 0.1f)
        else b.ball(x, 0.12f, z, 0.5f, 0.46f, 0.5f, 8, 0.16f, 0.40f, 0.92f, 0f, 0f, 0.99f, 0.98f, 0.95f, 0.1f)
        if (tall) {
            b.cyl(x, 0.4f, z, x, 1.35f, z, 0.04f, 0.04f, 5, 0.95f, 0.95f, 0.95f)
            b.ball(x, 1.42f, z, 0.11f, 0.11f, 0.11f, 6, 0.99f, 0.98f, 0.95f)
        }
    }
}

/**
 * Découpe un maillage en carrés de [CELL] mètres rangés à la suite dans le même tampon : à chaque image, on ne dessine que les
 * carrés dans le champ de la caméra.
 */
internal class BoatChunks(mesh: BoatMeshBuilder) {
    companion object { const val CELL = 34f }
    val data: ByteBuffer
    val vertices = mesh.count
    val n: Int
    val first: IntArray; val count: IntArray
    val cx: FloatArray; val cy: FloatArray; val cz: FloatArray
    /** Demi-dimensions des boîtes. */
    val hx: FloatArray; val hy: FloatArray; val hz: FloatArray

    init {
        val src = mesh.data; val st = BoatMeshBuilder.STRIDE; val tris = mesh.count / 3
        var x0 = 1e9f; var z0 = 1e9f; var x1 = -1e9f; var z1 = -1e9f
        for (t in 0 until tris) { val o = t * st * 3; x0 = min(x0, src[o]); x1 = max(x1, src[o]); z0 = min(z0, src[o + 2]); z1 = max(z1, src[o + 2]) }
        val nx = ((x1 - x0) / CELL).toInt() + 1; val nz = ((z1 - z0) / CELL).toInt() + 1
        val cells = nx * nz
        val cellOf = IntArray(tris); val sizes = IntArray(cells)
        for (t in 0 until tris) { val o = t * st * 3; val c = ((src[o + 2] - z0) / CELL).toInt() * nx + ((src[o] - x0) / CELL).toInt(); cellOf[t] = c; sizes[c]++ }
        val pos = IntArray(cells); var acc = 0
        for (c in 0 until cells) { pos[c] = acc; acc += sizes[c] }
        val start = pos.copyOf()
        val out = IntArray(tris * 3 * BoatMeshBuilder.PACKED / 4)
        val lo = FloatArray(cells * 3) { 1e9f }; val hi = FloatArray(cells * 3) { -1e9f }
        for (t in 0 until tris) {
            val c = cellOf[t]; val to = pos[c]++ * 3
            for (v in 0 until 3) {
                val o = (t * 3 + v) * st
                BoatMeshBuilder.pack(src, o, out, (to + v) * BoatMeshBuilder.PACKED / 4)
                for (q in 0 until 3) { val f = src[o + q]; if (f < lo[c * 3 + q]) lo[c * 3 + q] = f; if (f > hi[c * 3 + q]) hi[c * 3 + q] = f }
            }
        }
        data = ByteBuffer.allocateDirect(out.size * 4).order(ByteOrder.nativeOrder())
        data.asIntBuffer().put(out)
        n = sizes.count { it > 0 }
        first = IntArray(n); count = IntArray(n); cx = FloatArray(n); cy = FloatArray(n); cz = FloatArray(n); hx = FloatArray(n); hy = FloatArray(n); hz = FloatArray(n)
        var k = 0
        for (c in 0 until cells) if (sizes[c] > 0) {
            first[k] = start[c] * 3; count[k] = sizes[c] * 3
            val o = c * 3
            cx[k] = (lo[o] + hi[o]) / 2f; cy[k] = (lo[o + 1] + hi[o + 1]) / 2f; cz[k] = (lo[o + 2] + hi[o + 2]) / 2f
            // (+0,6 m : la houle et le vent déplacent un peu les sommets)
            hx[k] = (hi[o] - lo[o]) / 2f + 0.6f; hy[k] = (hi[o + 1] - lo[o + 1]) / 2f + 0.8f; hz[k] = (hi[o + 2] - lo[o + 2]) / 2f + 0.6f
            k++
        }
    }
}
