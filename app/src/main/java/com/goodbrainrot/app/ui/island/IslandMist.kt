package com.goodbrainrot.app.ui.island

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Un nuage : centre (fractions de l'écran), largeur (fraction du petit côté), côté par lequel il s'en va, rythme. */
private class Puff(val x: Float, val y: Float, val w: Float, val side: Float, val beat: Float)

/** Du plus lointain (haut de l'écran) au plus proche. */
private val PUFFS = arrayOf(
    Puff(0.24f, 0.19f, 0.50f, -1f, 0.0f), Puff(0.80f, 0.23f, 0.56f, 1f, 1.7f), Puff(0.42f, 0.32f, 0.62f, -1f, 3.1f),
    Puff(0.95f, 0.40f, 0.62f, 1f, 0.9f), Puff(0.08f, 0.45f, 0.66f, -1f, 4.4f), Puff(0.60f, 0.49f, 0.72f, 1f, 2.3f),
    Puff(0.22f, 0.61f, 0.72f, -1f, 3.8f), Puff(0.90f, 0.64f, 0.70f, 1f, 5.2f), Puff(0.50f, 0.74f, 0.76f, -1f, 1.2f),
    Puff(0.10f, 0.83f, 0.66f, -1f, 2.9f), Puff(0.92f, 0.84f, 0.66f, 1f, 4.9f)
)

/** Boules d'un nuage : x, y, rayon (unité : demi-largeur du nuage). */
private val LOBES = floatArrayOf(-0.62f, 0.10f, 0.36f, -0.24f, -0.12f, 0.50f, 0.26f, -0.04f, 0.46f, 0.66f, 0.12f, 0.34f, 0.02f, 0.20f, 0.52f)

/**
 * Nuages posés sur l'île : ils flottent doucement tant que la scène 3D se prépare, puis s'écartent et la découvrent au
 * rythme de l'entrée de la caméra ([reveal], 0..1). [time] en secondes. Tout est lu au dessin : pas de recomposition.
 */
@Composable
internal fun IslandMist(reveal: () -> Float, time: () -> Float, tint: Color = Color.White) {
    Spacer(Modifier.fillMaxSize().drawWithCache {
        // (le soir et la nuit, les nuages prennent la couleur du ciel)
        val hue = if (tint == Color.White) null else androidx.compose.ui.graphics.ColorFilter.tint(tint, androidx.compose.ui.graphics.BlendMode.Modulate)
        val short = min(size.width, size.height); val long = max(size.width, size.height)
        // pinceaux pour une boule de rayon 1 : cœur blanc, bord qui se perd ; et son ombre bleutée, un peu plus bas
        val white = Brush.radialGradient(0f to Color.White, 0.62f to Color(0xFAFFFFFF), 0.82f to Color(0x8CF8FDFF), 1f to Color(0x00F2FCFF), center = Offset.Zero, radius = 1f)
        val shade = Brush.radialGradient(0f to Color(0xB37FC4D8), 0.6f to Color(0x8C8CCBDC), 1f to Color(0x008CCBDC), center = Offset.Zero, radius = 1f)
        val haze = Brush.verticalGradient(0f to Color(0x00E9F8FA), 0.22f to Color(0x59E9F8FA), 0.75f to Color(0x59E9F8FA), 1f to Color(0x00E9F8FA))
        onDrawBehind {
            val p = reveal().coerceIn(0f, 1f); val t = time()
            if (p >= 1f) return@onDrawBehind
            val go = p * p * (3f - 2f * p)
            drawRect(haze, alpha = 1f - go, colorFilter = hue)
            for (c in PUFFS) for (pass in 0..1) {
                val half = c.w * (short * 0.72f + long * 0.10f) * 0.5f * (1f + 0.02f * sin(t * 0.9f + c.beat * 2f) + 0.35f * go)
                val cx = c.x * size.width + sin(t * 0.42f + c.beat) * short * 0.022f + c.side * go * (size.width * 0.75f + half)
                val cy = c.y * size.height + sin(t * 0.6f + c.beat * 1.7f) * short * 0.010f
                val a = (1f - go * go) * (0.86f + 0.14f * c.y)
                for (k in 0 until LOBES.size / 3) {
                    val r = LOBES[k * 3 + 2] * half * (if (pass == 0) 1.12f else 1f)
                    withTransform({
                        translate(cx + LOBES[k * 3] * half, cy + LOBES[k * 3 + 1] * half * 0.62f + (if (pass == 0) half * 0.16f else 0f))
                        scale(r, r, Offset.Zero)
                    }) { drawCircle(if (pass == 0) shade else white, 1f, Offset.Zero, alpha = a, colorFilter = hue) }
                }
            }
        }
    })
}
