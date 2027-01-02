package com.goodbrainrot.app.ui

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.ui.island.AmberWorld
import com.goodbrainrot.app.ui.island.EastWorld
import com.goodbrainrot.app.ui.island.IslandFun
import com.goodbrainrot.app.ui.island.WonderWorld
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Les quatre îles de l'onglet Jeux : chaque jeu a sa place, une seule, et le voyage va toujours d'une rive à l'autre. */
class IslandsTest {
    private val games = hubChildren(Routes.HUB_GAMES).map { it.route }

    // ---- les lieux ----

    @Test
    fun a_game_has_only_one_place() {
        val east = EastWorld.Slot.entries.map { it.route }; val wonder = WonderWorld.Slot.entries.map { it.route }; val amber = AmberWorld.Slot.entries.map { it.route }
        assertEquals(east.size + wonder.size + amber.size + HOME.size, (east + wonder + amber + HOME).toSet().size)
        assertTrue(east.all { it in games })
        // les lieux dont le jeu existe déjà
        for (r in listOf(Routes.DRAGON, Routes.BROOM, Routes.DUEL, Routes.MARBLE, Routes.HOLE, Routes.MINE)) { assertTrue(r in games); assertTrue(r in wonder) }
        for (s in WonderWorld.Slot.entries) assertEquals(s, WonderWorld.slotOf(s.route))
        for (s in AmberWorld.Slot.entries) assertEquals(s, AmberWorld.slotOf(s.route))
    }

    /** L'île aux jeux : ses lieux sont écrits à la main dans GamesIsland. */
    private val HOME = listOf(Routes.SHMUP, Routes.VROUM, Routes.STARS, Routes.GARDEN, Routes.BUBBLES, Routes.BOAT, Routes.TROPHIES, Routes.JELLY)

    /** Un jeu du menu sans emplacement serait introuvable pour l'enfant. */
    @Test
    fun every_game_of_the_menu_has_a_place() {
        val lost = games.filter { it !in HOME && EastWorld.slotOf(it) == null && WonderWorld.slotOf(it) == null && AmberWorld.slotOf(it) == null }
        assertTrue("sans emplacement sur les îles : $lost", lost.isEmpty())
        assertTrue(HOME.all { it in games }); assertTrue(AmberWorld.Slot.entries.all { it.route in games })
    }

    @Test
    fun adventure_places_leave_room_for_each_other_and_for_two_more() {
        val p = AmberWorld.Slot.entries.map { it.name to floatArrayOf(it.x, it.z, it.r) } + AmberWorld.SPARES.mapIndexed { i, s -> "libre $i" to s }
        for (i in p.indices) for (j in 0 until i) { val a = p[i].second; val b = p[j].second; assertTrue("${p[i].first} ${p[j].first}", hypot(a[0] - b[0], a[1] - b[1]) > a[2] + b[2]) }
        for ((n, a) in p) {
            assertTrue(n, hypot(a[0] - AmberWorld.OAK_X, a[1] - AmberWorld.OAK_Z) > a[2] + 0.75f)
            for (k in 0 until 8) { val t = k * 0.7853982f; assertTrue("$n $k", AmberWorld.height(a[0] + 0.8f * a[2] * kotlin.math.cos(t), a[1] + 0.8f * a[2] * kotlin.math.sin(t)) > 0.3f) }
        }
        for (q in AmberWorld.PUMPKINS + AmberWorld.SUNFLOWERS) for (a in AmberWorld.Slot.entries) assertTrue("$a ${q.toList()}", hypot(a.x - q[0], a.z - q[1]) > a.r + 0.2f)
        for (q in AmberWorld.PUMPKINS + AmberWorld.SUNFLOWERS) assertTrue("${q.toList()} ${AmberWorld.height(q[0], q[1])}", AmberWorld.height(q[0], q[1]) > 0.3f)
        assertEquals(1 + AmberWorld.PUMPKINS.size + AmberWorld.SUNFLOWERS.size + 1, AmberWorld.TAPS.size)
    }

    @Test
    fun the_ducks_swim_and_the_pier_reaches_the_water() {
        for (k in 0 until 16) {
            val a = k * 0.3926991f; val x = AmberWorld.DU_X + (AmberWorld.DU_RX + 0.25f) * kotlin.math.cos(a); val z = AmberWorld.DU_Z + (AmberWorld.DU_RZ + 0.25f) * kotlin.math.sin(a)
            assertTrue("$x $z ${AmberWorld.height(x, z)}", AmberWorld.height(x, z) < 0f)
        }
        assertTrue(AmberWorld.height(AmberWorld.pierX(-0.4f), AmberWorld.pierZ(-0.4f)) > 0.3f); assertTrue(AmberWorld.height(AmberWorld.pierX(1.6f), AmberWorld.pierZ(1.6f)) < 0f)
    }

    @Test
    fun the_rails_join_the_two_shores() {
        val x0 = AmberWorld.X + AmberWorld.LK_X0 - WonderWorld.X; val z0 = AmberWorld.Z + AmberWorld.LK_Z0 - WonderWorld.Z
        assertTrue(WonderWorld.height(x0 - 0.3f, z0) > 0.02f); assertTrue(AmberWorld.height(AmberWorld.LK_X1 + 0.3f, AmberWorld.LK_Z1) > 0.02f)
        // sur l'île, la voie reste au sec et finit dans la galerie
        for (k in 1..10) assertTrue("$k", AmberWorld.height(AmberWorld.railX(k / 10f), AmberWorld.railZ(k / 10f)) > 0.3f)
        assertEquals(AmberWorld.Slot.RUN.x, AmberWorld.railX(1f), 1e-3f)
        for (k in 0..4) { val x = AmberWorld.LK_X0 + (AmberWorld.LK_X1 - AmberWorld.LK_X0) * k / 4f; assertTrue(AmberWorld.onLink(AmberWorld.X + x, AmberWorld.Z + AmberWorld.linkZ(x))); assertFalse(AmberWorld.deepSea(AmberWorld.X + x, AmberWorld.Z + AmberWorld.linkZ(x))) }
        assertTrue(AmberWorld.deepSea(AmberWorld.X + 8f, AmberWorld.Z))
    }

    @Test
    fun every_island_exists_at_every_age() {
        for (b in AgeBand.entries) {
            assertTrue(EastWorld.Slot.entries.any { AgeRules.isShown(b, emptySet(), it.route) })
            assertTrue(WonderWorld.Slot.entries.any { it.route in games && AgeRules.isShown(b, emptySet(), it.route) })
            assertTrue(AmberWorld.Slot.entries.any { it.route in games && AgeRules.isShown(b, emptySet(), it.route) })
        }
    }

    @Test
    fun places_and_tappable_things_do_not_overlap() {
        val p = WonderWorld.Slot.entries
        for (a in p) for (b in p) if (a < b) assertTrue("$a $b", hypot(a.x - b.x, a.z - b.z) > a.r + b.r)
        for (a in p) assertTrue("$a", hypot(a.x - WonderWorld.OR_X, a.z - WonderWorld.OR_Z) > a.r + 1.0f)
        for (q in WonderWorld.SHROOMS + WonderWorld.CRYSTALS) for (a in p) assertTrue("$a ${q.toList()}", hypot(a.x - q[0], a.z - q[1]) > a.r + 0.15f)
    }

    @Test
    fun places_stand_on_the_moss_and_the_turtle_swims() {
        for (s in WonderWorld.Slot.entries) for (k in 0 until 8) {
            val a = k * 0.7853982f; assertTrue("$s", WonderWorld.height(s.x + 0.8f * s.r * kotlin.math.cos(a), s.z + 0.8f * s.r * kotlin.math.sin(a)) > 0.3f)
        }
        for (k in 0 until 16) {
            val a = k * 0.3926991f; val x = WonderWorld.TU_X + (WonderWorld.TU_RX + 0.3f) * kotlin.math.cos(a); val z = WonderWorld.TU_Z + (WonderWorld.TU_RZ + 0.3f) * kotlin.math.sin(a)
            assertTrue("$x $z ${WonderWorld.height(x, z)}", WonderWorld.height(x, z) < 0f)
        }
        assertEquals(1 + WonderWorld.SHROOMS.size + WonderWorld.CRYSTALS.size + 1, WonderWorld.TAPS.size)
        assertTrue(IslandFun.TAPS.isNotEmpty())
    }

    @Test
    fun the_stones_join_the_two_shores() {
        val x0 = WonderWorld.X + WonderWorld.LK_X0 - EastWorld.X; val z0 = WonderWorld.Z + WonderWorld.LK_Z0 - EastWorld.Z
        assertTrue(EastWorld.height(x0 - 0.3f, z0, 63) > 0.02f)
        assertTrue(WonderWorld.height(WonderWorld.LK_X1 + 0.3f, WonderWorld.LK_Z1) > 0.02f)
        assertTrue(WonderWorld.onLink(WonderWorld.X + WonderWorld.LK_X0, WonderWorld.Z + WonderWorld.LK_Z0))
        assertFalse(WonderWorld.deepSea(WonderWorld.X + WonderWorld.LK_X1 - 2f, WonderWorld.Z + WonderWorld.linkZ(WonderWorld.LK_X1 - 2f)))
    }

    // ---- le voyage ----

    private fun IslandTrip.land(from: Long): Long { var t = from; repeat(400) { t += 16; step(t) }; assertTrue(still); return t }

    @Test
    fun a_swipe_goes_to_the_next_island_and_back() {
        val t = IslandTrip(0f); var now = 1000L
        for (want in listOf(1, 2, 3)) { t.grab(); t.pull(0.4f); repeat(6) { t.step(now) }; assertTrue(t.release(now)); now = t.land(now); assertEquals(want.toFloat(), t.pos, 0f); assertEquals(want, t.isle) }
        // au bout : l'île résiste et revient
        t.grab(); t.pull(0.6f); repeat(20) { t.step(now) }; assertTrue(t.pos <= 3.031f); assertFalse(t.release(now)); now = t.land(now); assertEquals(3f, t.pos, 0f)
        for (want in listOf(2, 1, 0)) { t.grab(); t.pull(-0.4f); assertTrue(t.release(now)); now = t.land(now); assertEquals(want.toFloat(), t.pos, 0f) }
    }

    @Test
    fun a_small_move_comes_back() {
        val t = IslandTrip(1f); t.grab(); t.pull(0.06f); t.step(5L); assertFalse(t.release(10L)); t.land(10L); assertEquals(1f, t.pos, 0f)
    }

    @Test
    fun a_missing_island_is_crossed() {
        val t = IslandTrip(0f); t.east = false
        assertEquals(2, t.beside(0, 1)); assertEquals(0, t.beside(2, -1)); assertEquals(3, t.beside(2, 1)); assertEquals(-1, t.beside(3, 1))
        t.grab(); t.pull(0.3f); assertTrue(t.release(10L)); t.land(10L); assertEquals(2f, t.pos, 0f)
        t.wonder = false; assertEquals(3, t.beside(0, 1)); assertEquals(0, t.beside(3, -1)); t.amber = false; assertEquals(-1, t.beside(0, 1)); assertFalse(t.exists(3)); assertFalse(t.exists(2)); assertTrue(t.exists(0))
    }

    @Test
    fun an_island_that_is_not_ready_cannot_be_reached() {
        val t = IslandTrip(1f); t.grab { _, dir -> if (dir > 0) -1 else 0 }
        t.pull(0.5f); repeat(20) { t.step(5L) }; assertTrue(t.pos <= 1.031f); assertFalse(t.release(10L))
    }
}
