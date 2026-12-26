package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.party.NoSink
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HouseTest {
    @Test fun `a new house already has one thing to use in every room`() {
        val h = House.read(null)
        for (r in Room.entries) assertEquals(r.name, 1, Piece.entries.count { it.room == r && h[it.ordinal] >= 0 && !HousePets.isPet(it) })
        assertTrue("the cat is already there", h[Piece.CAT.ordinal] >= 0); assertEquals(60, Piece.entries.size); assertTrue(Piece.entries.all { it.price in 0..300 })
    }
    @Test fun `what was won is read back, and a damaged save loses nothing else`() {
        val h = House.read(null); h[Piece.PIANO.ordinal] = 4; h[Piece.SOFA.ordinal] = 0
        assertArrayEquals(h, House.read(House.write(h)))
        val q = House.read("PIANO:4,NOTHING:2,LAMP:x,RUG:99"); assertEquals(4, q[Piece.PIANO.ordinal]); assertEquals(Piece.LAMP.hue, q[Piece.LAMP.ordinal]); assertEquals(HouseToys.HUES.lastIndex, q[Piece.RUG.ordinal]); assertTrue(q[Piece.BED.ordinal] >= 0)
        assertArrayEquals(intArrayOf(0, 1, 4, 3), House.readWalls("0,,9").copyOf(4))
    }
    /** Une maison enregistrée avant les ailes : tout y est encore, à la même place et de la même couleur, et rien n'est offert à tort. */
    @Test fun `a house saved before the wings loads unchanged`() {
        val old = "FRIDGE:3,STOVE:0,TABLE:4,CLOCK:2,SOFA:1,PIANO:4,TANK:2,BED:0,ROCKET:3,TUB:4,WASHER:1,MAT:0"; val h = House.read(old)
        for (w in old.split(",")) assertEquals(w, w.substringAfter(":").toInt(), h[Piece.valueOf(w.substringBefore(":")).ordinal])
        val names = listOf("FRIDGE", "STOVE", "TOASTER", "TABLE", "CLOCK", "PENDANT", "SOFA", "LAMP", "RUG", "TANK", "PIANO", "PLANT", "BED", "STAR", "CHEST", "DRUM", "ROCKET", "GLOBE", "TUB", "SINK", "WASHER", "TOILET", "BUBBLES", "MAT")
        assertEquals(names, Piece.entries.take(24).map { it.name })
        for (p in Piece.entries) if (!old.contains(p.name + ":")) assertEquals(p.name, if (p.price == 0) p.hue else -1, h[p.ordinal])
        assertTrue(House.write(h).split(",").containsAll(old.split(",")))
        // les places et les prix d'avant, au centimètre
        val at = listOf(-1.62f, -0.80f, 0f, 1.20f, 0.42f, 1.20f, -0.72f, -1.80f, -0.55f, 0.50f, 1.48f, 1.36f, -1.08f, 0.16f, 0.76f, 1.30f, 1.78f, 1.00f, -1.12f, 0.20f, 0.92f, 1.62f, 1.26f, -0.75f); val price = listOf(0, 120, 80, 100, 60, 140, 0, 90, 60, 220, 260, 70, 0, 90, 130, 80, 240, 150, 0, 100, 200, 110, 120, 50)
        for (k in 0 until 24) { assertEquals(names[k], at[k], Piece.entries[k].x, 0f); assertEquals(names[k], price[k], Piece.entries[k].price) }
        assertArrayEquals(intArrayOf(2, 4, 0, 1), House.readWalls("2,4,0,1").copyOf(4)); assertEquals(listOf("KITCHEN", "LIVING", "BEDROOM", "BATH"), Room.entries.take(4).map { it.name })
        assertArrayEquals(IntArray(Room.entries.size) { Room.entries[it].paper }, House.readWalls(null))
    }
    @Test fun `every room can be reached from its neighbour, and back`() {
        for (r in Room.entries) for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) { val n = Room.beside(r, dx, dy) ?: continue; if (n == Room.CABIN) assertEquals(1, r.row) else if (r == Room.STAND && n == Room.PAD) assertEquals(1, dy) else if (r != Room.CABIN) assertEquals(r, Room.beside(n, -dx, -dy)) }
        val seen = mutableSetOf(Room.LIVING); repeat(12) { for (r in seen.toList()) for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) Room.beside(r, dx, dy)?.let { seen += it } }
        assertEquals(Room.entries.toSet(), seen); assertEquals(null, Room.beside(Room.VERANDA, 0, 1)); assertEquals(null, Room.beside(Room.POOL, 1, 0))
        for (r in Room.entries) assertEquals(r, Room.at(r.row, r.x))
    }
    @Test fun `a car drives out of the garage, comes back to its place, and never crosses the mascot`() {
        val o = FloatArray(3); for (p in HouseScene.CARS) { val x0 = p.room.x + p.x; val far = HouseRoad.far(x0); HouseRoad.at(x0, 0f, o); assertEquals(x0, o[0], 1e-4f); assertEquals(HouseRoad.SLOT, o[1], 1e-4f); HouseRoad.at(x0, far, o); assertTrue(p.name, o[0] < HouseRooms.DOOR_X - 1f); assertEquals(HouseRoad.OUT, o[1], 1e-3f)
            var t = 0f; var last = 0f; while (true) { val q = HouseRoad.trip(t, far); if (q < 0f) break; assertTrue("$t", kotlin.math.abs(q - last) < 0.2f); last = q; t += 1f / 60 }; assertTrue(last < 0.05f && t in 4f..16f) }
        val hues = House.read(null); for (p in Piece.entries) hues[p.ordinal] = p.hue
        val m = Mascot(3); val s = HouseScene(m, hues, House.readWalls(null)); m.enter(); s.shape(1.8f, 1200); val said = mutableListOf<Int>(); s.onEvent = { w, k -> if (w == HouseScene.What.CAR) said += k }
        for (p in HouseScene.CARS) { s.go(p.room.ordinal); repeat(600) { _ -> s.update(1f / 60) }; said.clear(); val a = s.middle(p); s.touch(a[0], a[1])
            repeat(1500) { _ -> s.update(1f / 60); val t = s.things[p.ordinal]; if (t.trip >= 0f && s.here.let { it == Room.GARAGE || it == Room.STAND }) { HouseRoad.at(t.cx, t.spin, o); assertTrue("${p.name} ${o[0]} ${s.mx}", s.mx > o[0] + 0.55f) } }
            assertEquals(p.name, listOf(0, 1), said); assertEquals(-1f, s.things[p.ordinal].trip) }
    }
    @Test fun `the mascot jumps in the pool, floats on the ring and gets out`() {
        val hues = House.read(null); for (p in Piece.entries) hues[p.ordinal] = p.hue
        val m = Mascot(3); val s = HouseScene(m, hues, House.readWalls(null)); m.enter(); s.shape(1.8f, 1200); var splash = 0; s.onEvent = { w, _ -> if (w == HouseScene.What.SPLASH) splash++ }
        fun wait(t: Float) = repeat((t * 60).toInt()) { _ -> s.update(1f / 60) }
        s.go(Room.POOL.ordinal); wait(8f); assertEquals(Room.POOL.ordinal, s.position); assertTrue(s.mx < HouseRooms.BASIN_L)
        val w = s.middle(Piece.SLIDE); val r = s.middle(Piece.RING); val o = FloatArray(3); s.g.project(11.45f, -0.5f, 0.4f, o); s.touch(o[0], o[1]); wait(6f); assertTrue("in the water ${s.mx}", s.mx > HouseRooms.BASIN_L && splash >= 1)
        s.touch(r[0], r[1]); wait(5f); assertEquals(Piece.RING.room.x + Piece.RING.x, s.mx, 0.2f); splash = 0
        s.touch(w[0], w[1]); wait(9f); assertTrue("slid", splash >= 1); assertTrue(s.mx > HouseRooms.BASIN_L)
        s.go(Room.VERANDA.ordinal); wait(12f); assertEquals(Room.VERANDA.ordinal, s.position)
        s.go(Room.CABIN.ordinal); wait(6f); assertEquals(Room.CABIN.ordinal, s.position)
    }
    @Test fun `a machine flies once around the house without a jolt and lands exactly where it was`() {
        val o = FloatArray(5); for (p in listOf(Piece.HELI, Piece.SAUCER, Piece.DRAGON)) { val x = p.room.x + p.x; val y = p.room.y; var t = 0f; var px = x; var py = y; var pz = p.z; var ph = -0.35f; var left = 99f; var right = -99f; var front = -9f; var back = 9f
            assertTrue(HouseSky.at(0f, x, y, p.z, -0.35f, o)); assertEquals(x, o[0], 1e-3f); assertEquals(y, o[1], 1e-3f); assertEquals(p.z, o[2], 1e-3f)
            while (HouseSky.at(t, x, y, p.z, -0.35f, o)) { val step = kotlin.math.sqrt((o[0] - px) * (o[0] - px) + (o[1] - py) * (o[1] - py) + (o[2] - pz) * (o[2] - pz)); assertTrue("${p.name} at $t: $step", step < 0.16f); assertTrue("${p.name} turns at $t", kotlin.math.abs(o[3] - ph) < 0.09f); assertTrue(o[1] >= y - 1e-3f); px = o[0]; py = o[1]; pz = o[2]; ph = o[3]; left = minOf(left, px); right = maxOf(right, px); front = maxOf(front, pz); back = minOf(back, pz); t += 1f / 60 }
            assertEquals(x, px, 0.01f); assertEquals(y, py, 0.02f); assertEquals(p.z, pz, 0.01f); assertEquals(2f * Math.PI.toFloat() - 0.35f, ph, 0.02f); assertTrue(right > 8.5f && front > 2.5f && back < -2.5f && left > HouseRooms.LEFT + 1.5f) }
    }
    @Test fun `the mascot climbs aboard each machine, flies with it, and is back on the pad`() {
        val hues = House.read(null); for (p in Piece.entries) hues[p.ordinal] = p.hue
        val m = Mascot(3); val s = HouseScene(m, hues, House.readWalls(null)); m.enter(); s.shape(1.8f, 1200); val said = mutableListOf<Int>(); s.onEvent = { w, k -> if (w == HouseScene.What.FLY && k < HousePad.YAWN) said += k }
        fun wait(t: Float) = repeat((t * 60).toInt()) { _ -> s.update(1f / 60) }
        for (p in listOf(Piece.HELI, Piece.SAUCER, Piece.DRAGON)) { s.go(Room.PAD.ordinal); wait(6f); assertEquals(Room.PAD, s.here); said.clear(); val a = s.middle(p); s.touch(a[0], a[1]); var high = 0f; var with = 0; var off = 0f; s.draw(NoSink)
            repeat(26 * 60) { k -> s.update(1f / 60); if (s.pad.out == p) { assertEquals(p, s.seatOf()); with++; high = maxOf(high, s.my); off = maxOf(off, kotlin.math.hypot(s.mx - s.pad.fx, s.my - s.pad.fy)); if (k % 40 == 0) s.draw(NoSink) } }
            assertEquals(p.name, listOf(p.ordinal, -1), said); assertTrue("$with", with > 800); assertTrue(high > Room.PAD.y + 2f); assertTrue("${p.name} $off", off < 1.2f); assertEquals(null, s.pad.out)
            s.go(Room.BEDROOM.ordinal); wait(5f); assertEquals(Room.BEDROOM, s.here) }
        // partie ailleurs entre-temps, elle ne retient pas la machine ; et rien ne décolle deux fois
        s.go(Room.PAD.ordinal); wait(6f); said.clear(); val a = s.middle(Piece.HELI); s.touch(a[0], a[1]); wait(0.2f); s.go(Room.KITCHEN.ordinal); wait(30f); assertEquals(listOf(Piece.HELI.ordinal, -1), said); assertEquals(Room.KITCHEN, s.here)
    }
    /** Touché au milieu, chaque meuble répond, à toutes les tailles d'écran. */
    @Test fun `every piece can be reached by a finger`() {
        for (aspect in floatArrayOf(0.46f, 0.5625f, 0.625f, 1.6f, 1.78f, 2.16f)) for (r in Room.entries) for (owned in booleanArrayOf(true, false)) {
            val hues = House.read(null); if (owned) for (p in Piece.entries) hues[p.ordinal] = p.hue
            for (p in Piece.entries) if (p.room == r) {
                val s = HouseScene(Mascot(3), hues, House.readWalls(null)); s.shape(aspect, 1200); s.go(r.ordinal); s.update(0.016f); s.shape(aspect, 1200); s.update(0.016f)
                var hit = -1; s.onEvent = { w, k -> if (w == HouseScene.What.PIECE || w == HouseScene.What.GHOST) hit = k }
                val o = s.middle(p); s.touch(o[0], o[1]); assertEquals("${p.name} at $aspect", p.ordinal, hit); assertTrue(p.name, o[0] in 0f..1f && o[1] in 0f..1f)
            }
        }
    }
    @Test fun `the mascot goes where it is asked, by the arch or by a hop upstairs, and never leaves the house`() {
        val hues = House.read(null); for (p in Piece.entries) hues[p.ordinal] = p.hue
        val m = Mascot(3); val s = HouseScene(m, hues, House.readWalls(null)); m.enter(); s.shape(0.46f, 1200); s.draw(NoSink); val rnd = java.util.Random(2)
        for (k in 0 until 60) { val r = rnd.nextInt(Room.entries.size); s.go(r); repeat(1500) { _ -> s.update(1f / 60) }; assertEquals("step $k ${Room.entries[r]}", r, s.position)
            s.touch(0.1f + 0.8f * rnd.nextFloat(), 0.3f + 0.4f * rnd.nextFloat()); repeat(200) { _ -> s.update(1f / 60) }; s.draw(NoSink) }
        assertTrue(m.presence > 0.9f)
    }
}
