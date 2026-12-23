package com.goodbrainrot.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le relief des circuits (tunnels, ponts, bosses) doit rester lisible et ne gêner aucune règle du jeu. */
class VroumRoadTest {
    private fun game(th: VTheme, endless: Boolean = false) = VroumGame(endless, 0, 1, th, "T", "C", seed = 4L, cast = intArrayOf())

    @Test
    fun every_circuit_has_its_own_layout_with_a_tunnel_a_bridge_or_a_crest() {
        for (th in THEMES) assertNotNull("tracé de ${th.key}", VROUM_LAYOUTS[th.key])
        assertEquals("aucun tracé en double", THEMES.size, VROUM_LAYOUTS.values.toSet().size)
        for (th in THEMES) {
            val f = VRoad(th.key, false).feats
            assertTrue("${th.key} : une bosse", f.any { it.kind == VKind.CREST })
            assertTrue("${th.key} : un tunnel", f.any { it.kind == VKind.TUNNEL })
            if (th.key != "ocean") assertTrue("${th.key} : un pont", f.any { it.kind == VKind.BRIDGE })
        }
    }

    @Test
    fun features_never_overlap_and_leave_the_set_piece_and_the_finish_alone() {
        for (th in THEMES) {
            val f = VRoad(th.key, false).feats.sortedBy { it.a }
            for (i in 1 until f.size) assertTrue("${th.key} : ${f[i - 1].b} puis ${f[i].a}", f[i].a >= f[i - 1].b || (f[i].kind == VKind.CREST && f[i - 1].kind == VKind.CREST))
            for (x in f) {
                assertTrue("${th.key} : départ et arrivée dégagés", x.a > 220f && x.b < 1800f)
                val inSet = x.a < VRoad.SET_B && x.b > VRoad.SET_A
                if (inSet) assertTrue("${th.key} : le géant a la place", x.kind == VKind.BRIDGE && VROUM_SETS[th.key]?.kind != 2)
            }
            val t = f.filter { it.kind == VKind.TUNNEL }
            for (i in 1 until t.size) assertTrue("${th.key} : un seul tunnel en vue", t[i].a - t[i - 1].b > 330f)
        }
    }

    /** Plus petite distance (m devant le bolide) à laquelle un obstacle d'un mètre peut être caché par le relief. */
    private fun sight(g: VroumGame, cam: Float, from: Float, to: Float): Float {
        var best = 999f; var d = from
        while (d < to) {
            val eye = g.groundY(d) + cam + g.road.cameraLift(d)
            var z = VroumGame.PLAYER_Z; var slope = -9f
            while (z < 160f) {
                val y = g.groundY(d + z)
                if ((y + 1f - eye) / z < slope) { best = minOf(best, z - VroumGame.PLAYER_Z); break }
                slope = maxOf(slope, (y - eye) / z); z += 2f
            }
            d += 5f
        }
        return best
    }

    /** Debout ou couché, une bosse ou un pont ne cache rien de proche : trois secondes de vue debout, deux et demie couché. */
    @Test
    fun crests_and_bridges_never_hide_what_is_coming() {
        for (th in THEMES) {
            val g = game(th); val up = sight(g, 8.5f, 150f, 1850f); val flat = sight(g, 5.2f, 150f, 1850f)
            assertTrue("${th.key} : $up m debout, $flat m couché", up >= 90f && flat >= 62f)
            val a = game(th, endless = true); val up2 = sight(a, 8.5f, 150f, 7000f); val flat2 = sight(a, 5.2f, 150f, 7000f)
            assertTrue("${th.key} en Arcade : $up2 m debout, $flat2 m couché", up2 >= 70f && flat2 >= 50f)
        }
    }

    @Test
    fun the_road_height_is_continuous_even_when_the_arcade_layout_repeats() {
        for (th in THEMES) for (endless in listOf(false, true)) {
            val g = game(th, endless)
            var z = 0f; var prev = g.groundY(0f)
            while (z < 5200f) { z += 1f; val y = g.groundY(z); assertTrue("${th.key} à $z m", kotlin.math.abs(y - prev) < 0.5f); prev = y }
        }
    }

    @Test
    fun a_crest_lifts_the_car_for_a_moment_without_being_a_jump() {
        val g = game(THEMES[0])
        var top = 0f; var steps = 0
        while (g.dist < 640f && steps++ < 60 * 90) { g.update(1f / 60f); g.enemies.clear(); g.picks.clear(); g.events.clear(); top = maxOf(top, g.crestLift); assertTrue(!g.jumping) }
        assertTrue("décollage de $top m", top in 0.5f..1.6f)
        assertEquals("il est retombé", 0f, g.crestLift, 0.001f)
    }
}
