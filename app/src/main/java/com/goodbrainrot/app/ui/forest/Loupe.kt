package com.goodbrainrot.app.ui.forest

import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.cos
import kotlin.math.sin

private const val TAU = 6.2831853f

/** La monture de la loupe : un anneau de laiton, une bague et un manche de bois tourné, vers le bas à droite. Le verre a pour rayon 1. */
internal fun loupe(b: MB = MB(), brass: FloatArray = rgb(0xC79A4A), wood: FloatArray = rgb(0x8A5230)): SMesh {
    b.clear(); val dark = rgb(0x8C6428)
    fun ring(r: Float, w: Float, z: Float, c: FloatArray, gloss: Float) { val n = 72; val p = FloatArray((n + 1) * 3); for (i in 0..n) { val a = i * TAU / n; p[i * 3] = cos(a) * r; p[i * 3 + 1] = sin(a) * r; p[i * 3 + 2] = z }; b.wild(SMOOTH, gloss) { b.paint(c); b.rope(p, w, w, 14, 1) } }
    ring(1.045f, 0.075f, 0f, brass, 0.55f); ring(0.985f, 0.030f, 0.055f, dark, 0.45f); ring(1.095f, 0.028f, 0.055f, rgb(0xDDB668), 0.55f)
    b.push(); b.rotate(-132f, 0f, 0f, 1f); b.translate(0f, 1.10f, 0f)
    b.wild(SMOOTH, 0.55f) { b.paint(brass); b.turned(floatArrayOf(0f, 0.05f, 0.10f, 0.20f, 0.24f, 0.30f), floatArrayOf(0.085f, 0.10f, 0.070f, 0.070f, 0.105f, 0.095f), 28, 20) }
    b.wild(WOOD, 0.30f) { b.turned(floatArrayOf(0.29f, 0.34f, 0.50f, 0.78f, 1.02f, 1.12f, 1.15f), floatArrayOf(0.085f, 0.108f, 0.095f, 0.135f, 0.115f, 0.070f, 0f), 30, 34) { _, _ -> b.paint(wood) } }
    b.pop(); return b.build()
}
