package com.goodbrainrot.app.ui.lab

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt
import kotlin.math.tan

/** Le cadrage (rien sous les boutons ni sous la phrase) et les modèles légers des petits appareils. */
class LabStageTest {
    private fun stage(l: Lab, aspect: Float, top: Float, bottom: Float) = LabStage(l).also { it.aspect = aspect; it.top = top; it.bottom = bottom; it.update(0.016f); it.update(0.016f) }
    /** Place à l'écran d'un point, refaite ici : les matrices d'Android sont muettes dans ces tests. */
    private fun at(s: Shot, asp: Float, x: Float, y: Float, z: Float): Pair<Float, Float> {
        val f = FloatArray(3) { s.look[it] - s.eye[it] }; val n = sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2]); for (k in 0..2) f[k] /= n; val h = sqrt(f[0] * f[0] + f[2] * f[2]); val r = floatArrayOf(-f[2] / h, 0f, f[0] / h)
        val u = floatArrayOf(r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]); val p = floatArrayOf(x - s.eye[0], y - s.eye[1], z - s.eye[2]); fun dot(a: FloatArray) = a[0] * p[0] + a[1] * p[1] + a[2] * p[2]
        val t = tan(s.fov * Math.PI.toFloat() / 360f) * dot(f); return (dot(r) / (t * asp) + 1) / 2 to (1 - dot(u) / t) / 2
    }

    /** Écran debout : l'étagère passe sous les boutons, et le premier rang au-dessus de la phrase, posée sur le tiroir. */
    @Test fun uprightTheSentenceCoversNothing() {
        for ((n, f) in mapOf("téléphone" to floatArrayOf(1080f / 2340, 0.141f, 0.188f), "petit téléphone" to floatArrayOf(0.5625f, 0.181f, 0.256f), "tablette" to floatArrayOf(0.625f, 0.099f, 0.170f))) for (l in Lab.entries) {
            val s = stage(l, f[0], f[1], f[2]); val c = s.shot; val hi = at(c, f[0], 0f, Props.SHELF_TALL + 0.55f, LabStage.SHELF_Z).second; assertTrue("$n $l étagère $hi", hi >= f[1] - 0.012f)
            val low = at(c, f[0], 0f, 0f, 3.50f).second; assertTrue("$n $l premier rang $low", low <= 1f - f[2] + 0.012f)
            for (x in floatArrayOf(-2.1f, 2.1f)) { val q = at(c, f[0], x, Props.SHELF_TALL, LabStage.SHELF_Z).first; assertTrue("$n $l étagère coupée $q", q in 0f..1f) }
        }
    }

    /** Tablette couchée : la phrase, plus grande, reste au-dessus de l'étagère, et le premier rang au-dessus de la barre. */
    @Test fun lyingTabletKeepsTheShelfFree() {
        for (l in Lab.entries) { val c = stage(l, 1.6f, 0.199f, 0.070f).shot; val hi = at(c, 1.6f, 0f, Props.SHELF_LOW + 0.55f, LabStage.SHELF_Z).second; assertTrue("$l étagère $hi", hi >= 0.199f - 0.012f)
            val low = at(c, 1.6f, 0f, 0f, 2.30f).second; assertTrue("$l premier rang $low", low <= 0.93f + 0.012f) }
    }

    /** Aux niveaux bas, chaque scène demande nettement moins de facettes ; aucun modèle léger n'est vide ni d'une autre taille. */
    @Test fun lightModelsAreAboutHalf() {
        for (l in Lab.entries) { val s = stage(l, 0.46f, 0.15f, 0.18f).shot; val m = (0 until s.n).map { s.things[it].mesh }; m.forEach { it.light() }
            val until = System.nanoTime() + 20_000_000_000L; while (m.any { it.small == null } && System.nanoTime() < until) Thread.sleep(20)
            val a = m.sumOf { it.ni }; val b = m.sumOf { it.light().ni }; assertTrue("$l $a -> $b", b < a * 0.62f)
            for (q in m) for (k in 0..2) { val g = q.light(); val e = 0.02f + 0.08f * (q.hi[k] - q.lo[k]); assertTrue("$l taille", g.ni > 0 && kotlin.math.abs(q.lo[k] - g.lo[k]) < e && kotlin.math.abs(q.hi[k] - g.hi[k]) < e) } }
    }
}
