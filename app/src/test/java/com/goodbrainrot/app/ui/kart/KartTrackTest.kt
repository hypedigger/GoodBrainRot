package com.goodbrainrot.app.ui.kart

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/** Le ruban est-il roulable, fermé, sans pli, et confortable à regarder ? */
class KartTrackTest {
    private fun d(a: FloatArray, i: Int, j: Int) = sqrt((a[i * 3] - a[j * 3]).let { it * it } + (a[i * 3 + 1] - a[j * 3 + 1]).let { it * it } + (a[i * 3 + 2] - a[j * 3 + 2]).let { it * it })
    private fun ang(a: FloatArray, i: Int, j: Int) = acos((a[i * 3] * a[j * 3] + a[i * 3 + 1] * a[j * 3 + 1] + a[i * 3 + 2] * a[j * 3 + 2]).coerceIn(-1f, 1f))

    @Test fun every_track_is_a_smooth_closed_ribbon() {
        for (l in KartTracks.ALL) {
            val t = KartTrack(l); val n = t.n
            var maxT = 0f; var maxU = 0f; var where = 0; var maxS = 0f; var loops = 0
            for (i in 0 until n) {
                val j = (i + 1) % n
                assertTrue("${l.key}: gap at $i: ${d(t.pos, i, j)}", d(t.pos, i, j) in 0.85f..1.15f)
                val at = ang(t.tan, i, j); val au = ang(t.up, i, j)
                if (at > maxT) { maxT = at; where = i }; if (au > maxU) maxU = au
                if (!t.free[i]) maxS = maxOf(maxS, abs(t.tan[i * 3 + 1])) else if (t.up[i * 3 + 1] < -0.9f) loops++
                val o = i * 3
                assertTrue(abs(t.up[o] * t.tan[o] + t.up[o + 1] * t.tan[o + 1] + t.up[o + 2] * t.tan[o + 2]) < 0.01f)
            }
            println("${l.key}: $n m, tightest radius ${1f / maxT} m at $where, up turns ${Math.toDegrees(maxU.toDouble())} deg/m, steepest ${maxS}, upside down $loops m")
            if (System.getProperty("map") != null) for (i in 0 until n step 20) println("$i  x=${t.pos[i * 3].toInt()} y=${t.pos[i * 3 + 1].toInt()} z=${t.pos[i * 3 + 2].toInt()} slope=${"%.2f".format(t.tan[i * 3 + 1])} r=${(1f / t.curv[i]).toInt()} ${if (t.free[i]) "LOOP" else ""}")
            assertTrue("${l.key}: too tight (${1f / maxT} m at $where)", 1f / maxT > 13f)
            assertTrue("${l.key}: the road twists too fast", Math.toDegrees(maxU.toDouble()) < 5.0)
            assertTrue("${l.key}: too steep", maxS < 0.42f)
        }
    }

    @Test fun the_ribbon_never_cuts_through_itself() {
        for (l in KartTracks.ALL) {
            val t = KartTrack(l); val n = t.n
            for (i in 0 until n step 2) for (j in i + 40 until n step 2) {
                if (n - j + i < 40) continue
                val dx = t.pos[i * 3] - t.pos[j * 3]; val dz = t.pos[i * 3 + 2] - t.pos[j * 3 + 2]; val dy = t.pos[i * 3 + 1] - t.pos[j * 3 + 1]
                val flat = sqrt(dx * dx + dz * dz)
                // côte à côte : deux largeurs de route ; l'un sur l'autre : de quoi passer dessous avec la caméra
                assertTrue("${l.key}: $i and $j are $flat m apart, ${abs(dy)} m above", flat > 12.6f || abs(dy) > 9f)
            }
        }
    }
}
