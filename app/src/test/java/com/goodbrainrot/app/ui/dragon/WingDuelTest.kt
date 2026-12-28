package com.goodbrainrot.app.ui.dragon

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Le tour de la grande créature, joué par un enfant plausible : il voit l'anneau là où la vraie caméra le montre, glisse le doigt vers lui
 * avec un temps de réaction, tremble, se distrait, lève le doigt.
 */
class WingDuelTest {
    /** [late] : temps de réaction ; [fast] : vitesse du doigt la plus grande (écrans par seconde) ; [shaky] : erreur de visée (largeurs d'écran) ; [away] : part du temps où il ne fait rien ;
     *  [deep] : à quel point il juge bien la hauteur (0 : il se fie à l'image à plat, où ce qui est loin paraît plus haut). */
    internal class Child(val name: String, val deep: Float, val late: Float, val gain: Float, val fast: Float, val shaky: Float, val away: Float)
    private val clumsy = Child("maladroit", 0.75f, 0.55f, 2.4f, 0.9f, 0.05f, 0.22f); private val keen = Child("attentif", 0.92f, 0.28f, 3.0f, 1.4f, 0.01f, 0f)

    /** Un pays pour chaque sorte de créature. */
    private val PLACES = intArrayOf(0, 1, 2)

    internal class Score { var got = 0; var all = 0; var seen = 0f; var side = 0f; var n = 0; var calm = 0; var runs = 0 }
    /** Place à l'écran : -1 à 1 en largeur et en hauteur ; faux derrière la caméra. */
    private fun project(st: WingStage, x: Float, y: Float, z: Float, o: FloatArray): Boolean {
        val e = st.eye; val k = st.look; var fx = k.x - e.x; var fy = k.y - e.y; var fz = k.z - e.z; val l = sqrt(fx * fx + fy * fy + fz * fz); fx /= l; fy /= l; fz /= l; val q = sqrt(fx * fx + fz * fz); val rx = -fz / q; val rz = fx / q; val ux = -rz * fy; val uy = rz * fx - rx * fz; val uz = rx * fy
        val vx = x - e.x; val vy = y - e.y; val vz = z - e.z; val d = vx * fx + vy * fy + vz * fz; if (d < 1f) return false; val h = tan(st.fov * 0.0087266f); o[0] = (vx * rx + vz * rz) / d / h / st.aspect; o[1] = (vx * ux + vy * uy + vz * uz) / d / h; return true
    }
    private fun duel(level: Int, band: Int, shape: Float, seed: Int, c: Child, beast: Beast, out: Score) {
        val l = WingSimTest.land(level); val st = WingStage(); st.aspect = shape; st.beast = beast; st.covered = true; val s = WingSim(l.plan, l, band, false, seed, seed % 2); WingStage::class.java.getDeclaredField("ready").apply { isAccessible = true }.set(st, s)
        s.r = s.stopAt - 60f; val dt = 1 / 30f; val rnd = Random(seed * 31L + level * 7 + band); val eyes = ArrayDeque<FloatArray>(); val a = FloatArray(2); val b = FloatArray(2); val flat = FloatArray(2); val w = FloatArray(3); var bx = 0f; var by = 0f; var idle = 0f; var n = 0; val rings = s.hoops.filter { it.t > s.stopAt }
        while (s.state == WingSim.State.FLY && n++ < 30 * 160) {
            st.update(dt); while (s.poll() != null) { }; val h = rings.firstOrNull { it.state == 0 && it.t > s.r + 2f && it.t - s.r < 110f }; var sees = false
            if (h != null) { s.route(h.t, h.x, h.y, w); if (project(st, w[0], w[1], -w[2], a) && project(st, s.x, s.y, -s.t, b) && project(st, w[0], s.y, -w[2], flat)) { sees = abs(a[0]) < 1f && abs(a[1]) < 1f; if (h.t - s.r < 70f) { out.n++; if (sees) out.seen++; out.side += abs(a[0] - b[0]) / 2f } } }
            eyes.addLast(if (sees) floatArrayOf((a[0] - b[0]) / 2f, (a[1] - mix(b[1], flat[1], c.deep)) / 2f) else floatArrayOf(Float.NaN, 0f)); val o = if (eyes.size > c.late / dt) eyes.removeFirst() else null
            bx += (-bx * 0.8f) * dt + c.shaky * rnd.nextGaussian().toFloat() * sqrt(dt) * 1.3f; by += (-by * 0.8f) * dt + c.shaky * rnd.nextGaussian().toFloat() * sqrt(dt) * 0.7f
            if (idle > 0f) idle -= dt else if (rnd.nextFloat() < c.away * dt) idle = 0.5f + rnd.nextFloat(); s.holding = idle <= 0f; s.fireHeld = s.aim != null
            if (idle <= 0f && o != null && !o[0].isNaN()) s.drag(((o[0] + bx) * c.gain).coerceIn(-c.fast, c.fast) * dt, ((o[1] + by) * c.gain).coerceIn(-c.fast, c.fast) * dt)
        }
        out.all += rings.size; out.got += rings.count { it.state == 1 }; out.runs++; if (s.duel!!.calm) out.calm++
    }
    @Test fun the_rings_around_the_creature_can_be_caught() {
        val home = listOf("src/main/assets/dragon", "app/src/main/assets/dragon").map { java.io.File(it) }.first { it.isDirectory }; val before = WingArt.files
        WingArt.files = object : WingFiles { override fun rgb(name: String) = raw(name); override fun raw(name: String): java.nio.ByteBuffer = java.nio.ByteBuffer.wrap(java.io.File(home, name).readBytes()) }
        try { val beast = Beast(WingArt.files!!.raw("dragon.bin"))
            for (c in listOf(clumsy, keen)) for (band in 0..2) for (shape in floatArrayOf(0.46f, 2.17f)) { val all = Score(); val say = StringBuilder(); for (i in PLACES) { val q = Score(); for (seed in intArrayOf(3, 777, 5432)) { duel(i, band, shape, seed, c, beast, q); duel(i, band, shape, seed, c, beast, all) }; say.append(" ${WingSimTest.land(i).plan.id}[${WingSimTest.land(i).plan.foe!!.kind}] ${q.got}/${q.all}") }
                println("DUEL ${c.name} âge $band ${if (shape < 1f) "debout" else "couché"} : ${all.got}/${all.all} = ${100 * all.got / all.all} %, visible ${(100 * all.seen / all.n).toInt()} %, écart à l'écran ${"%.2f".format(all.side / all.n)} largeur, apaisée ${all.calm}/${all.runs} ;$say")
                val w = "${c.name} $band $shape : ${all.got}/${all.all}"; assertTrue(w, all.got >= all.all * (if (c === keen) 0.94f else if (band == 0) 0.90f else 0.75f)); assertTrue("$w apaisée", all.calm == all.runs); assertTrue("$w visible", all.seen > all.n * 0.95f) }
        } finally { WingArt.files = before }
    }
}
