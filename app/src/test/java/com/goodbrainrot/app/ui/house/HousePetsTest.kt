package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.party.NoSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class HousePetsTest {
    private fun full() = House.read(null).also { for (p in Piece.entries) it[p.ordinal] = p.hue }
    private fun house(hues: IntArray = full(), night: Boolean = false, seed: Int = 7): HouseScene { val m = Mascot(3); m.enter(); return HouseScene(m, hues, House.readWalls(null), night, seed).also { it.shape(1.8f, 1200) } }

    @Test fun `the cat comes with the house, old saves keep everything, the dog is won`() {
        val old = "FRIDGE:3,SOFA:1,PIANO:4,BED:0,CITY:2,RACER:4"; val h = House.read(old)
        for (w in old.split(",")) assertEquals(w.substringAfter(":").toInt(), h[Piece.valueOf(w.substringBefore(":")).ordinal])
        assertEquals(Piece.CAT.hue, h[Piece.CAT.ordinal]); assertEquals(-1, h[Piece.DOG.ordinal]); assertTrue(Piece.DOG.price in 50..260)
        assertEquals(5, HousePets.coats(Piece.CAT).size); assertEquals(5, HousePets.coats(Piece.DOG).size)
    }
    /** Une demi-heure de leur vie : ni saut d'image, ni sortie de leur chemin, ni patte qui glisse, ni animal bloqué. */
    @Test fun `they live on their own without jumping, sliding or getting stuck`() {
        val nests = HashSet<String>()       // où ils ont dormi, de jour comme de nuit : une demi-heure seule n'en montre pas toujours six
        for (night in booleanArrayOf(false, true)) {
            val s = house(night = night, seed = if (night) 5 else 7); val rnd = java.util.Random(4); val levels = mapOf(Piece.CAT to HashSet<Int>(), Piece.DOG to HashSet<Int>()); val wrong = HashMap<String, String>(); val count = java.util.TreeMap<String, Int>()
            val was = s.pets.all.map { floatArrayOf(it.wx, it.wy, it.wz) }; val still = FloatArray(2); var mixed = 0f; var worst = 0f; val feet = s.pets.all.map { p -> p.body.feet.map { floatArrayOf(it.x, it.z, if (it.down) 1f else 0f) } }
            for (k in 0 until 108000) {
                if (k % 2400 == 0) s.go(rnd.nextInt(Room.entries.size)); if (k % 700 == 0) s.touch(0.1f + 0.8f * rnd.nextFloat(), 0.3f + 0.4f * rnd.nextFloat())
                if (k % 900 == 0) s.update(0f)      // deux images à la même heure
                s.update(1f / 60); val deep = s.pets.touching(); if (deep > worst + 0.01f) { worst = deep; println("touch %.2f at $k %s".format(java.util.Locale.ROOT, deep, s.pets.all.map { "${it.piece} ${it.what} ${it.wx} ${it.wz} ${it.level}" })) }; mixed = if (deep > 0.04f) mixed + 1f / 60 else 0f
                for ((i, p) in s.pets.all.withIndex()) { val q = was[i]
                    fun check(what: String, ok: Boolean) { if (!ok) { val w = "$night ${p.piece} $what"; if (wrong[w] == null) wrong[w] = "first at $k ${p.what} ${p.wx} ${p.wy} ${p.wz} level ${p.level} nest ${p.nest?.piece} "; count[w] = (count[w] ?: 0) + 1 } }
                    val d = sqrt((p.wx - q[0]) * (p.wx - q[0]) + (p.wy - q[1]) * (p.wy - q[1]) + (p.wz - q[2]) * (p.wz - q[2])); check("jumps", d < 0.085f)
                    still[i] = if (d > 0.0005f) 0f else still[i] + 1f / 60; check("stuck", still[i] < 75f)
                    check("one inside the other", mixed < 0.35f && deep < 0.13f)
                    check("outside", p.wx in -12.6f..10.7f && p.wy in -2.7f..9f && p.wz in -1.15f..1.62f)
                    if (p.walking) { levels.getValue(p.piece) += p.level; if (p.level == HouseTrail.GROUND || p.level == HouseTrail.UP) for (g in HouseTrail.LEVELS[p.level].gates) if (abs(p.wx - g) < 0.10f) check("through the wall $g", p.wz < 1.0f) }
                    if (p.settled) p.nest?.let { nests += "${p.piece} ${it.piece}" }
                    val firm = p.walking && p.body.loose < 0.02f
                    for ((n, f) in p.body.feet.withIndex()) { val o = feet[i][n]; if (firm && f.down && o[2] == 1f) check("foot slides", abs(f.x - o[0]) + abs(f.z - o[1]) < 1e-4f); o[0] = f.x; o[1] = f.z; o[2] = if (f.down && firm) 1f else 0f }
                    q[0] = p.wx; q[1] = p.wy; q[2] = p.wz }
            }
            for ((w, n) in count) println("$w: $n times, ${wrong[w]}"); println("deepest touch $worst"); println("night $night levels $levels nests $nests"); println(s.pets.all.map { it.piece to it.seen })
            assertTrue("$wrong", wrong.isEmpty()); assertTrue("$levels", levels.getValue(Piece.DOG).all { it <= HouseTrail.GROUND } && HouseTrail.CELLAR in levels.getValue(Piece.DOG)); assertEquals(setOf(0, 1, 2, 4), levels.getValue(Piece.CAT) - HouseTrail.EAVE)
            s.draw(NoSink)
        }
        assertTrue("$nests", nests.size >= 6)
    }
    @Test fun `they greet the mascot in every room they can reach, and leave it alone on the helipad`() {
        for (r in Room.entries) { val s = house(); s.go(r.ordinal); repeat(900) { _ -> s.update(1f / 60) }; assertEquals(r, s.here); for (p in s.pets.all) p.ask("GREET")
            repeat(1800) { _ -> s.update(1f / 60); if (r == Room.PAD) for (p in s.pets.all) assertTrue("${p.piece} ${p.what}", !p.what.startsWith("GREET")) } }
    }
    @Test fun `a caress makes them happy, and only where they are`() {
        val s = house(); s.go(Room.LIVING.ordinal); repeat(200) { _ -> s.update(1f / 60) }; val cat = s.pets.of(Piece.CAT)!!; val o = FloatArray(3)
        s.g.project(cat.wx, cat.wy + 0.2f, cat.wz, o); assertTrue(s.pat(o[0], o[1])); assertEquals(Piece.CAT, s.patted()); repeat(60) { _ -> s.stroke(0.01f, 0f); s.update(1f / 60) }; assertTrue("${cat.body.squint}", cat.body.squint > 0.9f)
        assertTrue(!s.pat(0.02f, 0.05f)); assertEquals(null, s.patted())
    }
    @Test fun `a dog that was just won gets up from its basket, one that is not won stays there`() {
        val h = House.read(null); val s = house(h); val dog = s.pets.of(Piece.DOG)!!; repeat(300) { _ -> s.update(1f / 60) }; assertTrue(!dog.here); assertTrue(!s.pat(0.5f, 0.99f))
        h[Piece.DOG.ordinal] = 0; s.set(h, House.readWalls(null)); s.update(1f / 60); assertTrue(dog.here && dog.settled); var up = false; repeat(600) { _ -> s.update(1f / 60); up = up || !dog.settled }; assertTrue(up)
    }
}
