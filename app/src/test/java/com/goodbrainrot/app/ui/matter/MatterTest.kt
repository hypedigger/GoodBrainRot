package com.goodbrainrot.app.ui.matter

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Les règles des matières : ce qui coule, s'entasse, gèle, fond, pousse ; et l'enregistrement de la boîte. */
class MatterTest {
    private fun box(nx: Int = 72, nz: Int = 96) = MatterBox(nx, nz).also { it.plain() }
    /** Une cuvette au milieu de la boîte. */
    private fun bowl() = box().also { b ->
        val s = b.sim
        for (i in 0 until s.n) { val d = MatterBox.hyp(s.xOf(i) - 1.5f, s.zOf(i) - 2f); s.sand[i] = (0.05f + 0.35f * ((d - 0.4f) / 0.7f).coerceIn(0f, 1f)) }
        s.wake()
    }
    private fun MatterBox.run(seconds: Float) = repeat((seconds * 60).toInt()) { tick(); takeEvents { _, _, _ -> } }
    /** Un doigt immobile qui verse. */
    private fun MatterBox.pour(tool: Matter, x: Float, z: Float, seconds: Float) { toys.forEach { it.x = 0.2f; it.z = 0.2f }; press(0, tool, x, z); run(seconds); release(0) }
    private fun MatterSim.wetVolume() = total { water[it] + ice[it] + snow[it] * MatterSim.SNOW_WATER }

    @Test fun poured_sand_piles_up_and_settles_below_its_steepest_slope() {
        val b = box(); val s = b.sim
        val before = s.total { s.sand[it] }
        b.pour(Matter.SAND, 1.5f, 2f, 3f)
        b.run(4f)
        assertTrue(s.ground(s.at(1.5f, 2f)) > BED + 0.15f)
        assertEquals(before + 0.05f * (3f - MatterBox.FALL), s.total { s.sand[it] }, 0.004f)
        for (i in 0 until s.n) if (i % s.nx < s.nx - 1) assertTrue(abs(s.ground(i) - s.ground(i + 1)) <= MatterSim.DRY * MatterSim.ROUGHEST * s.dx * 1.15f)
    }

    @Test fun wet_sand_holds_steeper_than_dry_sand() {
        fun steepest(wet: Float): Float {
            val s = MatterSim(72, 96)
            for (i in 0 until s.n) { s.sand[i] = if (s.xOf(i) in 1.2f..1.8f) 0.6f else 0.1f; s.wet[i] = wet }
            s.wake(); repeat(200) { s.tick() }
            var m = 0f; for (i in 0 until s.n) if (i % s.nx < s.nx - 1) m = max(m, abs(s.ground(i) - s.ground(i + 1)) / s.dx)
            return m
        }
        assertTrue(steepest(1f) > 1.8f * steepest(0f))
    }

    @Test fun water_finds_its_level_without_losing_a_drop() {
        val s = MatterSim(72, 96)
        // un bassin de roche : rien n'est bu
        for (i in 0 until s.n) { s.rock[i] = 0.1f; if (s.xOf(i) < 1f) s.water[i] = 0.4f }
        s.wake()
        val before = s.total { s.water[it] }
        repeat(60 * 25) { s.tick() }
        assertEquals(before, s.total { s.water[it] }, before * 0.01f)
        var lo = 9f; var hi = 0f
        for (i in 0 until s.n) { assertTrue(s.water[i].isFinite()); lo = minOf(lo, s.water[i]); hi = max(hi, s.water[i]) }
        assertTrue("niveau $lo..$hi", hi - lo < 0.02f)
    }

    @Test fun water_stays_calm_in_a_still_basin_at_every_grid_size() {
        for ((nx, nz) in MATTER_GRIDS) {
            val s = MatterSim(nx, nz)
            for (i in 0 until s.n) { s.rock[i] = 0.05f; s.water[i] = 0.7f }
            s.wake(); s.ripple(1.5f, 2f, 0.4f, 0.8f)
            repeat(60 * 12) { s.tick() }
            for (i in 0 until s.n) assertEquals("$nx", 0.7f, s.water[i], 0.03f)
        }
    }

    @Test fun seeds_sleep_when_dry_and_bloom_when_watered() {
        val b = box()
        b.sow(1.5f, 2f)
        b.run(10f)
        assertEquals(0f, b.plants[0].grow, 0f)
        assertFalse(b.done(Wonder.FLOWER))
        b.pour(Matter.WATER, 1.5f, 2.1f, 0.6f)
        b.run(8f)
        assertTrue(b.done(Wonder.FLOWER))
    }

    @Test fun a_seed_in_the_pond_becomes_a_water_lily() {
        val b = bowl(); b.pour(Matter.WATER, 1.5f, 2f, 5f)
        b.sow(1.5f, 2f); b.run(8f)
        assertTrue(b.done(Wonder.LILY)); assertFalse(b.done(Wonder.FLOWER))
    }

    @Test fun cold_makes_ice_and_fire_melts_it() {
        val b = bowl(); val s = b.sim
        b.pour(Matter.WATER, 1.5f, 2f, 4f); b.run(3f)
        b.pour(Matter.FROST, 1.5f, 2f, 5f)
        assertTrue(b.done(Wonder.ICE))
        val i = s.at(1.5f, 2f)
        assertTrue(s.ice[i] > 0.02f)
        repeat(60 * 6) { s.addHeat(1.5f, 2f, 0.4f, 0.05f); b.tick() }
        assertTrue(s.ice[i] < 0.002f); assertTrue(s.water[i] > 0.02f)
    }

    @Test fun ice_and_water_weigh_the_same() {
        val s = MatterSim(72, 96)
        for (i in 0 until s.n) { s.rock[i] = 0.1f; s.water[i] = 0.2f }
        s.wake(); val before = s.wetVolume()
        repeat(300) { s.addHeat(1.5f, 2f, 0.6f, -0.05f); s.tick() }
        assertTrue(s.total { s.ice[it] } > 0.01f)
        assertEquals(before, s.wetVolume(), before * 0.01f)
    }

    @Test fun snow_stays_on_cold_sand_and_melts_in_water() {
        val b = box(); val s = b.sim
        b.pour(Matter.SNOW, 0.8f, 1f, 3f); b.run(5f)
        assertTrue(s.snow[s.at(0.8f, 1f)] > 0.05f)
        b.pour(Matter.WATER, 2.2f, 3f, 12f)
        b.pour(Matter.SNOW, 2.2f, 3f, 2f); b.run(8f)
        assertTrue(s.snow[s.at(2.2f, 3f)] < 0.01f)
    }

    @Test fun lava_in_water_turns_to_stone_and_steam_and_the_steam_falls_back_as_rain() {
        val b = bowl(); val s = b.sim
        b.pour(Matter.WATER, 1.5f, 2f, 7f)
        b.pour(Matter.LAVA, 1.5f, 2f, 3f); b.run(12f)
        assertTrue(b.done(Wonder.STONE))
        assertTrue(s.total { s.rock[it] } > 0.05f)
        assertEquals(0f, s.total { s.lava[it] }, 0.02f)
        b.run(20f)
        assertTrue(b.done(Wonder.RAIN))
    }

    @Test fun lava_left_alone_also_cools_down() {
        val b = box(); b.pour(Matter.LAVA, 1.5f, 2f, 2f)
        assertTrue(b.sim.total { b.sim.lava[it] } > 0.05f)
        b.run(40f)
        assertEquals(0f, b.sim.total { b.sim.lava[it] }, 0.001f)
    }

    @Test fun a_long_fire_turns_dry_sand_into_glass_but_not_wet_sand() {
        val dry = box(); dry.light(1.5f, 2f); dry.run(16f)
        assertTrue(dry.done(Wonder.GLASS))
        val wet = bowl(); wet.pour(Matter.WATER, 1.5f, 2f, 5f); wet.light(1.5f, 2f); wet.run(16f)
        assertFalse(wet.done(Wonder.GLASS)); assertTrue(wet.flames.isEmpty())
    }

    @Test fun a_short_tap_still_drops_a_pinch() {
        val b = box(); val before = b.sim.total { b.sim.sand[it] }
        b.press(0, Matter.SAND, 1.5f, 2f); b.release(0); b.run(2f)
        assertTrue(b.sim.total { b.sim.sand[it] } > before + 0.003f)
        assertFalse(b.pours[0].on)
        b.press(0, Matter.FIRE, 1.5f, 2f); b.release(0); b.run(1f)
        assertEquals(1, b.flames.size)
    }

    @Test fun water_puts_out_the_fire() {
        val b = box(); b.pour(Matter.FIRE, 1.5f, 2f, 1f); b.run(2f)
        assertEquals(1, b.flames.size)
        b.pour(Matter.WATER, 1.5f, 2f, 1.5f); b.run(3f)
        assertTrue(b.flames.isEmpty())
    }

    @Test fun blue_and_yellow_make_green_and_pink_spoils_it() {
        val b = bowl(); b.pour(Matter.WATER, 1.5f, 2f, 5f)
        repeat(2) { b.pour(Matter.DYE, 1.5f, 2f, 1.4f) }      // bleu, puis jaune
        b.run(2f)
        assertTrue(b.done(Wonder.GREEN))
        repeat(1) { b.pour(Matter.DYE, 1.5f, 2f, 3f) }
        b.run(3f)
        assertFalse(b.done(Wonder.GREEN))
    }

    @Test fun the_basin_can_be_filled_and_never_overflows_the_walls() {
        val b = box()
        for (i in 0..5) b.press(i, Matter.WATER, 1.5f, 0.5f + 0.6f * i)
        b.run(60f)
        assertTrue(b.done(Wonder.POOL))
        for (i in 0 until b.sim.n) assertTrue(b.sim.top(i) < BOX_H + 0.16f)
    }

    @Test fun digging_moves_the_sand_without_losing_any() {
        val b = box(); val s = b.sim; val before = s.total { s.sand[it] }
        b.pour(Matter.SPOON, 1.5f, 2f, 2f)
        assertTrue(s.ground(s.at(1.5f, 2f)) < BED * 0.5f)
        assertEquals(before, s.total { s.sand[it] }, 0.003f)
    }

    @Test fun toys_float_and_a_finger_on_a_toy_moves_it_instead_of_pouring() {
        val b = bowl(); b.pour(Matter.WATER, 1.5f, 2f, 6f)
        val t = b.toys[1]; t.x = 0.5f; t.z = 0.5f; b.run(1f)
        assertFalse(b.done(Wonder.FLOAT))
        val sand = b.sim.total { b.sim.sand[it] }
        b.press(2, Matter.SAND, 0.5f, 0.5f); assertEquals(1, b.pours[2].toy)
        b.drag(2, 1.5f, 2f); b.run(2f); b.release(2); b.run(2f)
        assertEquals(sand, b.sim.total { b.sim.sand[it] }, 0.0001f)
        assertTrue(b.done(Wonder.FLOAT))
    }

    @Test fun a_toy_hops_away_from_the_fire() {
        val b = box(); val t = b.toys[0]; t.x = 1.5f; t.z = 2f
        b.light(1.6f, 2.1f); b.run(6f)
        assertTrue(MatterBox.hyp(t.x - 1.6f, t.z - 2.1f) > 0.3f)
    }

    @Test fun emptying_leaves_clean_sand_and_undo_brings_everything_back() {
        val b = box(); val s = b.sim
        b.pour(Matter.RAINBOW, 1f, 1.4f, 3f); b.pour(Matter.WATER, 2f, 3f, 4f); b.pour(Matter.STONES, 2f, 1f, 1f); b.run(3f)
        val water = s.total { s.water[it] }; val height = s.ground(s.at(1f, 1.4f)); val stones = b.pebbles.size
        assertTrue(stones > 0)
        b.empty(); b.run(4f)
        assertEquals(0f, b.drain, 0f)
        assertEquals(0f, s.total { s.water[it] }, 0f); assertTrue(b.pebbles.isEmpty()); assertTrue(b.plants.isEmpty())
        assertEquals(BED, s.ground(s.at(1f, 1.4f)), 0.04f)
        assertTrue(b.undo()); b.run(1f)
        assertEquals(height, b.sim.ground(b.sim.at(1f, 1.4f)), 0.01f)
        assertEquals(stones, b.pebbles.size)
        assertEquals(water, b.sim.total { b.sim.water[it] }, water * 0.15f)
    }

    /** Enregistrée au milieu d'un vidage ou d'un retour en arrière, la boîte doit l'être encore une fois à la fin. */
    @Test fun what_ends_after_a_save_asks_for_another_one() {
        val b = box(); b.pour(Matter.SAND, 1.5f, 2f, 1f); b.run(1f)
        b.empty(); b.run(0.5f); assertTrue(b.drain > 0f); b.dirty = false
        b.run(4f); assertEquals(0f, b.drain, 0f); assertTrue(b.dirty)
        assertTrue(b.undo()); b.run(0.1f); b.dirty = false
        b.run(0.4f); assertTrue(b.dirty)
        b.dirty = false; val t = b.toys[0]; b.press(0, Matter.SAND, t.x, t.z); assertEquals(0, b.pours[0].toy); b.run(0.1f); b.release(0)
        assertTrue(b.dirty)
    }

    @Test fun a_box_survives_saving_and_a_change_of_grid() {
        val a = MatterBox(96, 128); a.welcome()
        a.pour(Matter.LAVA, 0.8f, 0.8f, 1f)
        val bytes = MatterCodec.squeeze(MatterCodec.pack(a))
        val same = MatterBox(96, 128); assertTrue(MatterCodec.unpack(MatterCodec.expand(bytes)!!, same))
        assertArrayEquals(a.sim.sand, same.sim.sand, 0.0001f); assertArrayEquals(a.sim.cr, same.sim.cr, 0.005f)
        assertArrayEquals(a.sim.strata, same.sim.strata)
        assertEquals(a.plants.size, same.plants.size); assertEquals(a.toys[1].x, same.toys[1].x, 0f)
        for ((nx, nz) in MATTER_GRIDS) {
            val o = MatterBox(nx, nz); assertTrue(MatterCodec.unpack(MatterCodec.pack(a), o))
            assertEquals(a.sim.total { a.sim.sand[it] }, o.sim.total { o.sim.sand[it] }, 0.03f)
            assertEquals(a.sim.total { a.sim.water[it] }, o.sim.total { o.sim.water[it] }, 0.02f)
            o.run(2f)
        }
    }

    @Test fun a_damaged_file_is_refused_and_leaves_the_box_alone() {
        val b = box(); val h = b.sim.sand.clone()
        val good = MatterCodec.pack(b)
        for (bad in listOf(ByteArray(0), ByteArray(40) { 7 }, good.copyOf(good.size / 2), good.copyOf(good.size - 3))) assertFalse(MatterCodec.unpack(bad, b))
        assertEquals(null, MatterCodec.expand(ByteArray(30) { 3 }))
        assertArrayEquals(h, b.sim.sand, 0f)
    }

    @Test fun the_welcome_box_is_calm_and_has_a_lake_flowers_and_three_colours() {
        val b = MatterBox(96, 128); b.welcome()
        assertTrue(b.sim.share { b.sim.water[it] > 0.03f } in 0.05f..0.35f)
        assertEquals(3, b.plants.size)
        assertTrue(b.sim.share { b.sim.cb[it] > 0.8f } > 0.1f)
        for (w in Wonder.entries.filter { it != Wonder.FLOWER }) assertFalse(w.name, b.done(w))
    }

    @Test fun wild_play_never_breaks_the_numbers() {
        val b = MatterBox(72, 96); b.welcome()
        val r = java.util.Random(5)
        repeat(150) {
            for (f in 0 until MatterBox.FINGERS) if (r.nextInt(3) == 0) b.press(f, Matter.entries[r.nextInt(Matter.entries.size)], r.nextFloat() * BOX_W, r.nextFloat() * BOX_D)
            repeat(20) { for (f in 0 until MatterBox.FINGERS) b.drag(f, r.nextFloat() * BOX_W, r.nextFloat() * BOX_D); b.tick() }
            for (f in 0 until MatterBox.FINGERS) if (r.nextBoolean()) b.release(f)
            if (it % 40 == 39) b.empty()
            if (it % 55 == 54) b.undo()
            b.takeEvents { _, _, _ -> }
            for (l in 0 until MatterCodec.LAYERS) { val a = MatterCodec.layer(b.sim, l); for (v in a) assertTrue("couche $l : $v", v.isFinite() && v > (if (l == MatterCodec.LAYERS - 1) -1.01f else -0.0001f) && v < 3f) }
        }
        assertTrue(b.plants.size <= MatterBox.MAX_PLANTS && b.pebbles.size <= MatterBox.MAX_PEBBLES && b.flames.size <= MatterBox.MAX_FLAMES)
    }

    @Test fun small_children_get_fewer_materials_and_every_wonder_is_reachable_with_theirs() {
        val needs = mapOf(
            Wonder.FLOWER to setOf(Matter.SEEDS, Matter.WATER), Wonder.POOL to setOf(Matter.WATER), Wonder.FLOAT to setOf(Matter.WATER), Wonder.LILY to setOf(Matter.SEEDS, Matter.WATER),
            Wonder.ICE to setOf(Matter.WATER, Matter.FROST), Wonder.GREEN to setOf(Matter.WATER, Matter.DYE), Wonder.RAIN to setOf(Matter.WATER, Matter.FIRE),
            Wonder.STONE to setOf(Matter.LAVA, Matter.WATER), Wonder.GLASS to setOf(Matter.FIRE)
        )
        assertEquals(listOf(6, 10, 11), (1..3).map { Matter.upTo(it).size })
        for (l in 1..3) for (w in Wonder.upTo(l)) assertTrue("$w", Matter.upTo(l).containsAll(needs.getValue(w)))
    }

    @Test fun a_shore_fire_ends_up_making_rain() {
        val b = bowl(); b.pour(Matter.WATER, 1.5f, 2f, 5f); b.run(2f)
        // le bord de l'eau
        var x = 1.5f; while (b.sim.water[b.sim.at(x, 2f)] > 0.001f && x < 2.8f) x += 0.02f
        b.light(x + 0.12f, 2f); b.run(25f)
        assertTrue("vapeur ${b.sim.vapor}", b.done(Wonder.RAIN))
    }

    @Test fun speed() {
        for ((nx, nz) in MATTER_GRIDS) {
            val b = MatterBox(nx, nz); b.welcome()
            b.press(0, Matter.WATER, 1.5f, 2f); b.press(1, Matter.LAVA, 0.6f, 1f); b.press(2, Matter.FROST, 2.4f, 3f)
            b.run(5f)
            val t = System.nanoTime(); b.run(5f)
            println("grille $nx x $nz : ${(System.nanoTime() - t) / 300 / 1000} us par pas")
        }
    }
}
