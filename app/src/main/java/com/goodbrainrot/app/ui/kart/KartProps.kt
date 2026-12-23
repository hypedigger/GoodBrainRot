package com.goodbrainrot.app.ui.kart

import com.goodbrainrot.app.ui.garden.MB
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Les petits objets de la piste, communs à tous les circuits. Construits une seule fois, hors du fil d'affichage. */
internal object KartProps {
    private fun mesh(b: MB.() -> Unit) = MB().also { it.b() }.pack()
    val coin: KMesh = mesh { push(); rotate(90f, 1f, 0f, 0f); gloss(1f) { rgb(0xFFC21E); spin(floatArrayOf(-0.075f, 0f, -0.075f, 0.36f, -0.11f, 0.40f, -0.10f, 0.47f, -0.04f, 0.50f, 0.04f, 0.50f, 0.10f, 0.47f, 0.11f, 0.40f, 0.075f, 0.36f, 0.075f, 0f), 24) }; pop(); gloss(1f) { rgb(0xFFE88A); star(0f, 0f, 0f, 0.30f, 0.13f) } }
    // le point d'interrogation en volume, au milieu de sa bulle
    val mark: KMesh = mesh { gloss(1f) { rgb(0xFFFFFF); path(floatArrayOf(-0.24f, 0.20f, 0f, 0.105f, -0.22f, 0.36f, 0f, 0.11f, -0.10f, 0.47f, 0f, 0.115f, 0.08f, 0.48f, 0f, 0.115f, 0.22f, 0.38f, 0f, 0.115f, 0.24f, 0.22f, 0f, 0.115f, 0.14f, 0.09f, 0f, 0.115f, 0.03f, -0.01f, 0f, 0.115f, 0.01f, -0.16f, 0f, 0.11f), 12); rgb(0xFF5FA8); ball(0.01f, -0.42f, 0f, 0.135f) } }
    val gum: List<KMesh> = listOf(0xFF5C8A, 0x37C871, 0xFFB02E).map { c -> mesh { gloss(0.95f) { rgb(c); spin(floatArrayOf(0f, 0.74f, 0.06f, 0.80f, 0.30f, 0.76f, 0.62f, 0.62f, 0.86f, 0.42f, 0.98f, 0.20f, 1.0f, 0f), 24) }; gloss(0.2f) { rgb(0xFFFFFF); for (i in 0 until 46) { val a = i * 2.4f; val t = i / 46f; val y = 0.08f + 0.86f * t; val r = 0.80f * sqrt(1f - t * t * 0.9f); ball(cos(a) * r, y, sin(a) * r, 0.035f, lat0 = 3, lon0 = 5) } } } }
    val ball: KMesh = mesh { gloss(1f) { val lat = 14; val lon = 24; val base = nv; for (i in 0..lat) { val ph = i / lat.toFloat() * PI.toFloat(); for (j in 0..lon) { val th = j / lon.toFloat() * 6.2832f; val dx = sin(ph) * cos(th); val dy = -cos(ph); val dz = sin(ph) * sin(th); rgb(if (abs(dy) > 0.86f) 0xFFFFFF else if ((j * 6 / lon) % 2 == 0) 0xFF3D6E else 0xFFE23C); vtx(dx * 0.62f, dy * 0.62f, dz * 0.62f, dx, dy, dz, 0f, 0f) } }; quads(base, lat + 1, lon + 1) } }
    // tremplin : un coin bombé à rayures, flèches lumineuses
    val ramp: KMesh = mesh { gloss(0.9f) { val rows = 14; val w = 1.5f; val base = nv; for (i in 0..rows) { val t = i / rows.toFloat(); val y = 1.05f * t * t * (1.6f - 0.6f * t) + 0.02f; val sl = 1.05f * (3.2f * t - 1.8f * t * t) / 3.2f; rgb(if ((i / 2) % 2 == 0) 0xFF5FA8 else 0xFFFFFF); for (x in floatArrayOf(-w, -w * 0.5f, 0f, w * 0.5f, w)) vtx(x, y, 1.6f - 3.2f * t, 0f, 1f, sl, 0f, 0f) }; quads(base, rows + 1, 5)
        for (s in listOf(-1f, 1f)) { val b2 = nv; rgb(0x8A3FF0); for (i in 0..rows) { val t = i / rows.toFloat(); val y = 1.05f * t * t * (1.6f - 0.6f * t) + 0.02f; vtx(s * w, y, 1.6f - 3.2f * t, s, 0f, 0f, 0f, 0f); vtx(s * (w + 0.05f), 0f, 1.6f - 3.2f * t, s, 0f, 0f, 0f, 0f) }; quads(b2, rows + 1, 2); rgb(0xFFD23C); path(FloatArray(8 * 4) { i -> val t = (i / 4) / 7f; when (i % 4) { 0 -> s * w; 1 -> 1.05f * t * t * (1.6f - 0.6f * t) + 0.03f; 2 -> 1.6f - 3.2f * t; else -> 0.09f } }, 8) }
        rgb(0x8A3FF0); rbox(0f, 0.52f, -1.56f, w, 0.52f, 0.05f, 0.04f) } }
    val star: KMesh = mesh { rgb(0xFFD84A, 1.35f); star(0f, 0f, 0f, 0.5f, 0.18f) }
    val sphere: KMesh = mesh { ball(0f, 0f, 0f, 1f, lat0 = 16, lon0 = 24) }
}
