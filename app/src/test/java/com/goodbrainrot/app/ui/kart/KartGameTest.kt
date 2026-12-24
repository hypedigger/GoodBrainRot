package com.goodbrainrot.app.ui.kart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt
import kotlin.random.Random

/** Des robots courent sur les vraies règles, graine par graine : la course se finit, se gagne à la portée de chacun, et se rejoue à l'identique. */
class KartGameTest {
    private val specs = listOf(intArrayOf(5, 4, 2), intArrayOf(2, 3, 5), intArrayOf(3, 3, 4), intArrayOf(4, 5, 1), intArrayOf(1, 2, 5), intArrayOf(4, 3, 3), intArrayOf(3, 4, 3), intArrayOf(3, 2, 5),
        intArrayOf(5, 5, 1), intArrayOf(1, 3, 4), intArrayOf(2, 2, 5), intArrayOf(3, 3, 3))
    private val tracks = KartTracks.ALL.map { KartTrack(it) }

    /** [skill] 0 : ne touche à rien ; 1 : un petit de 4 ans qui tape un peu au hasard ; 2 : un grand attentif. */
    private fun play(t: KartTrack, diff: Int, skill: Int, seed: Long, veh: Int = 0, watch: ((KartGame) -> Unit)? = null): KartGame {
        val g = KartGame(t, veh, diff, seed, specs); val r = Random(seed * 31 + 7); var next = 0f; var n = 0
        while (!g.finished && n++ < 60 * 400) {
            next -= 1f / 60f
            if (next <= 0f && g.started) {
                next = if (skill == 1) 0.8f + r.nextFloat() * 1.6f else 0.3f
                if (skill == 1) when (r.nextInt(5)) { 0 -> g.moveLane(-1); 1 -> g.moveLane(1); 2 -> g.tapBoost(); 3 -> g.tapJump(); 4 -> g.tapItem() }
                if (skill == 2) {
                    val k = g.me
                    fun bad(l: Int) = g.objs.any { (it.kind == KObj.GUM || it.kind == KObj.JELLY) && it.off <= 0f && abs(it.lat - g.latOf(l)) < 1.6f && ((it.s - k.s % t.n + t.n) % t.n) < 26f } ||
                        g.karts.any { it !== k && abs(it.lat - g.latOf(l)) < 1.6f && it.s - k.s in 0f..9f && it.v < k.v }
                    if (bad(k.lane)) { val o = listOf(k.lane - 1, k.lane + 1).filter { it in 0..2 && !bad(it) }; if (o.isNotEmpty()) g.moveLane(o.random(r) - k.lane) }
                    if (k.boost >= 1f) g.tapBoost(); if (k.item != KItem.NONE) g.tapItem()
                }
            }
            g.update(1f / 60f); watch?.invoke(g)
        }
        return g
    }

    @Test fun balance() {
        for (t in tracks) for (d in 0..2) {
            val line = StringBuilder("${t.layout.key} level $d:"); val win = FloatArray(3); val pod = FloatArray(3)
            for (sk in 0..2) {
                val games = (1L..20L).map { play(t, d, sk, it, (it % 12).toInt()) }
                assertTrue(games.all { it.finished })
                win[sk] = games.count { it.place == 1 } / 20f; pod[sk] = games.count { it.place <= 3 } / 20f
                line.append("  [${listOf("hands off", "small child", "careful")[sk]}] win ${(win[sk] * 100).toInt()}% podium ${(pod[sk] * 100).toInt()}% time ${games.map { it.raceT }.average().toInt()}s coins ${games.map { it.coins }.average().toInt()} hits ${"%.1f".format(games.map { it.hits }.average())}")
            }
            println(line)
            if (d == 0) { assertTrue("a small child must often win on Easy, but it stays a race", win[1] in 0.5f..0.97f); assertTrue(pod[1] >= 0.85f); assertTrue("even hands off, the podium is likely", pod[0] >= 0.5f) }
            if (d == 1) assertTrue("careful wins half on Medium", win[2] in 0.35f..0.95f)
            if (d == 2) assertTrue("Hard is winnable, not given", win[2] in 0.15f..0.8f)
        }
    }

    @Test fun same_seed_same_race() {
        val t = tracks[0]; val a = play(t, 1, 2, 42); val b = play(t, 1, 2, 42); val c = play(t, 1, 2, 43)
        assertEquals(a.raceT, b.raceT, 0f); assertEquals(a.coins, b.coins); assertEquals(a.results.map { it.veh }, b.results.map { it.veh })
        assertTrue(a.raceT != c.raceT || a.coins != c.coins)
    }

    /** Le tableau d'arrivée suit les temps, même quand un rival déjà arrivé se fait doubler après la ligne. */
    @Test fun results_follow_the_clock() {
        var overtaken = 0
        for (t in tracks) for (d in 0..2) for (seed in 1L..12L) {
            val g = play(t, d, 0, seed); val times = g.results.map { it.time }
            assertEquals(KartGame.KARTS, g.results.size); assertEquals("${t.layout.key} $d $seed: $times", times.sorted(), times)
            assertEquals(g.place, g.results.indexOfFirst { it.me } + 1); assertEquals((1..KartGame.KARTS).toList(), g.karts.map { it.place }.sorted())
            val home = g.karts.filter { !it.me && it.s >= g.goal }
            if (home.any { a -> home.any { b -> a.time < b.time && a.s < b.s } }) overtaken++
        }
        println("races with a rival overtaken after the line: $overtaken")
        assertTrue("the case must really happen in these races", overtaken > 0)
    }

    @Test fun no_ride_is_a_bad_choice() {
        for (v in 0 until 12) { val wins = (1L..16L).count { play(tracks[0], 0, 1, it, v).place <= 3 }; assertTrue("ride $v: podium $wins/16", wins >= 11) }
    }

    @Test fun the_track_is_fair() {
        for (t in tracks) for (seed in 1L..80L) for (d in 0..2) {
            val g = KartGame(t, 0, d, seed, specs)
            val gums = g.objs.filter { it.kind == KObj.GUM }
            for (o in gums) { assertTrue("candy in a loop", !t.freeAt(o.s)); assertTrue("two candies side by side", gums.none { it !== o && abs(it.s - o.s) < 12f }) }
            for (o in g.objs.filter { it.kind == KObj.RAMP }) for (m in -4..32) assertTrue("${t.layout.key}: ramp near a loop", !t.freeAt(o.s + m))
        }
    }

    @Test fun every_item_does_its_job_and_the_bubble_protects() {
        val g = KartGame(tracks[0], 0, 1, 5, specs); while (!g.started) g.update(1f / 60f)
        repeat(120) { g.update(1f / 60f) }
        g.me.item = KItem.BUBBLE; g.use(g.me); assertTrue(g.me.bubbleT > 0f)
        g.me.item = KItem.BALL; g.use(g.me); assertEquals(1, g.balls.size)
        g.me.item = KItem.STAR; g.use(g.me); assertTrue(g.me.fast)
        val n = g.objs.size; g.me.item = KItem.JELLY; g.use(g.me); assertEquals(n + 1, g.objs.size)
        g.me.item = KItem.MAGNET; g.use(g.me); assertTrue(g.me.magnetT > 0f)
    }

    @Test fun camera_never_whirls() {
        for (t in tracks) for (shape in 0..2) {   // téléphone debout, couché, petit écran court
            val wide = shape == 1; val cam = KartCam(t); if (shape == 2) cam.lowest = 0.24f; var p: FloatArray? = null; var worst = 0f; var roll = 0f; var at = 0f; var n = 0; var close = 99f
            play(t, 2, 2, 3) { g ->
                cam.update(g.me, 1f / 60f, wide, 0f, 0f); n++
                var x = cam.lx - cam.ex; var y = cam.ly - cam.ey; var z = cam.lz - cam.ez; val l = sqrt(x * x + y * y + z * z); x /= l; y /= l; z /= l
                close = minOf(close, l)
                val q = floatArrayOf(x, y, z, cam.ux, cam.uy, cam.uz); val o = p
                if (o != null && n > 30) {
                    val a = Math.toDegrees(acos((o[0] * x + o[1] * y + o[2] * z).coerceIn(-1f, 1f).toDouble())).toFloat() * 60f; if (a > worst) { worst = a; at = g.me.s }
                    val ul = sqrt(cam.ux * cam.ux + cam.uy * cam.uy + cam.uz * cam.uz) * sqrt(o[3] * o[3] + o[4] * o[4] + o[5] * o[5])
                    roll = maxOf(roll, Math.toDegrees(acos(((o[3] * cam.ux + o[4] * cam.uy + o[5] * cam.uz) / ul).coerceIn(-1f, 1f).toDouble())).toFloat() * 60f)
                }
                p = q
            }
            println("${t.layout.key} shape $shape: camera turns at most $worst deg/s (at ${at % t.length} m), up vector $roll deg/s, look distance $close")
            assertTrue("camera whirls: $worst deg/s", worst < 135f); assertTrue(roll < 150f)
        }
    }
}
