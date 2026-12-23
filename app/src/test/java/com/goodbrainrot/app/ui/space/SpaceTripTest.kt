package com.goodbrainrot.app.ui.space

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

class SpaceTripTest {
    private val screens = listOf(0.168 to 0.364, 0.789 to 0.364, 0.205 to 0.364, 0.647 to 0.364, 0.582 to 0.364, 0.2275 to 0.364)
    /** Le collier mène de n'importe quelle étape à n'importe quelle autre ; le jardin, lui, passe toujours par la Terre (SpaceScene.go). */
    private val flights = Stop.entries.flatMap { a -> Stop.entries.filter { it != a }.map { a to it } }.filter { (a, b) -> (a != Stop.GARDEN || b == Stop.EARTH) && (b != Stop.GARDEN || a == Stop.EARTH) }
    private fun away(s: Stop, l: Look) = if (s == Stop.GARDEN) V3(0.0, 1.0, 0.0) else l.f * -1.0
    private fun gap(s: Stop, l: Look) = when (s) { Stop.GARDEN -> 3.5; Stop.FAMILY -> 6 * SpaceTrip.R; else -> (l.pos - SpaceTrip.at(s.orb!!, 0.0)).len }
    private fun path(a: Stop, b: Stop, w: Double, h: Double, n: Int = 1500): List<Look> {
        val la = SpaceTrip.look(a, w, h); val lb = SpaceTrip.look(b, w, h)
        return (0..n).map { SpaceTrip.fly(la, lb, it / n.toDouble(), away(a, la), away(b, lb), gap(a, la), gap(b, lb), a == Stop.GARDEN || b == Stop.GARDEN) }
    }

    @Test fun `sizes are the real ones`() {
        // onze Terres tiennent devant Jupiter, et le Soleil fait plus de cent Terres de large
        assertTrue(Orb.JUPITER.radius in 11.0..11.5); assertTrue(Orb.SUN.radius in 109.0..109.5)
        val planets = Orb.entries - Orb.SUN - Orb.MOON
        assertEquals(Orb.MERCURY, planets.minByOrNull { it.radius }); assertEquals(Orb.JUPITER, planets.maxByOrNull { it.radius })
        assertEquals(listOf(Orb.JUPITER, Orb.SATURN, Orb.URANUS, Orb.NEPTUNE, Orb.EARTH, Orb.VENUS, Orb.MARS, Orb.MERCURY), planets.sortedByDescending { it.radius })
        assertEquals("the bigger, the lower the note", planets.sortedBy { it.radius }, planets.sortedByDescending { it.note })
    }

    @Test fun `planets are in the right order from the Sun`() {
        val order = listOf(Orb.MERCURY, Orb.VENUS, Orb.EARTH, Orb.MARS, Orb.JUPITER, Orb.SATURN, Orb.URANUS, Orb.NEPTUNE)
        assertEquals(order, order.shuffled().sortedBy { (SpaceTrip.at(it, 0.0) - SpaceTrip.SUN_AT).len })
        for (tall in listOf(false, true)) assertEquals(order, order.shuffled().sortedBy { SpaceTrip.rowAt(it, tall) })
    }

    @Test fun `the family row never overlaps`() {
        val row = listOf(Orb.MERCURY, Orb.VENUS, Orb.EARTH, Orb.MOON, Orb.MARS, Orb.JUPITER, Orb.SATURN, Orb.URANUS, Orb.NEPTUNE)
        for (tall in listOf(false, true)) for ((a, b) in row.zipWithNext()) assertTrue("$a $b", SpaceTrip.rowAt(b, tall) - b.radius > SpaceTrip.rowAt(a, tall) + a.radius + 0.2)
        // écran couché : les anneaux de Saturne ne touchent pas ses voisines
        val rings = 2.28 * Orb.SATURN.radius; val s = SpaceTrip.rowAt(Orb.SATURN, false)
        assertTrue(s - rings > SpaceTrip.rowAt(Orb.JUPITER, false) + Orb.JUPITER.radius); assertTrue(s + rings < SpaceTrip.rowAt(Orb.URANUS, false) - Orb.URANUS.radius)
    }

    @Test fun `every stop shows its whole planet, lit by the Sun`() {
        for ((w, h) in screens) for (s in Stop.entries) { val o = s.orb ?: continue
            val l = SpaceTrip.look(s, w, h); val d = SpaceTrip.at(o, 0.0) - l.pos
            assertEquals("$s centred", 1.0, d.unit().dot(l.f), 1e-6)
            val half = Math.tan(asin(o.radius * SpaceTrip.R / d.len)); val reach = if (o == Orb.SATURN) 2.28 else 1.0
            assertTrue("$s fits", half * reach < minOf(w, h) * 1.02); assertTrue("$s is big enough", half > minOf(w, h) * 0.4)
            if (o != Orb.SUN) assertTrue("$s lit", SpaceTrip.sunFrom(SpaceTrip.at(o, 0.0)).dot(d.unit() * -1.0) > 0.25) }
    }

    @Test fun `flights are smooth and never cross a planet`() {
        for ((w, h) in listOf(screens[0], screens[1])) for ((a, b) in flights) {
            val p = path(a, b, w, h); var last = p[0]
            for ((i, l) in p.withIndex()) {
                assertEquals(1.0, l.f.len, 1e-6); assertEquals(0.0, l.f.dot(l.u), 1e-6)
                val turn = acos(l.f.dot(last.f).coerceIn(-1.0, 1.0)); assertTrue("$a -> $b turns $turn at $i", turn < 0.02)
                // jamais un grand pas quand un astre est tout près
                val near = Orb.entries.filter { it != Orb.SUN || a == Stop.SUN || b == Stop.SUN }.minOf { (l.pos - SpaceTrip.at(it, 0.0)).len - it.radius * SpaceTrip.R }
                assertTrue("$a -> $b under the ground at $i: $near", near > 1.0)
                assertTrue("$a -> $b jumps at $i", (l.pos - last.pos).len < 1.0 + near * 0.12)
                last = l
            }
        }
    }

    @Test fun `the garden is in France, on top of the toy Earth`() {
        val f = SpaceTrip.frame(Orb.EARTH); val up = V3(0.0, 1.0, 0.0)
        val lat = SpaceTrip.HOME_LAT * PI / 180; val lon = SpaceTrip.HOME_LON * PI / 180
        assertEquals(cos(lat) * sin(lon), f[0].dot(up), 1e-6); assertEquals(sin(lat), f[1].dot(up), 1e-6); assertEquals(cos(lat) * cos(lon), f[2].dot(up), 1e-6)
        for (o in Orb.entries) for (m in listOf(SpaceTrip.frame(o), SpaceTrip.rowFrame(o, true), SpaceTrip.rowFrame(o, false))) { assertTrue("$o right-handed", (m[0].cross(m[1]) - m[2]).len < 1e-6); for (k in 0..2) assertEquals(1.0, m[k].len, 1e-6) }
        assertTrue("it is day in the garden", SpaceTrip.TO_SUN.dot(up) > 0.5)
        assertTrue("Uranus lies on its side", abs(SpaceTrip.frame(Orb.URANUS)[1].dot(SpaceTrip.NORTH)) < 0.2)
    }

    @Test fun `the map has land and sea in the right places`() {
        val m = SpaceMap.land()
        for ((lon, lat) in listOf(3f to 46f, 20f to 5f, -100f to 40f, -60f to -10f, 100f to 35f, 135f to -25f, 0f to -85f, -42f to 72f, 138f to 36f, 47f to -20f, -1.5f to 52.5f)) assertTrue("land at $lon $lat", SpaceMap.isLand(m, lon, lat))
        for ((lon, lat) in listOf(-30f to 30f, -140f to 0f, 75f to -20f, 0f to -45f, 18f to 35f, 5f to 40f, -90f to 25f, 160f to 30f)) assertFalse("sea at $lon $lat", SpaceMap.isLand(m, lon, lat))
        val share = m.indices.sumOf { if (m[it]) cos((90.0 - (it / SpaceMap.W + 0.5) / SpaceMap.H * 180) * PI / 180) else 0.0 } / m.indices.sumOf { cos((90.0 - (it / SpaceMap.W + 0.5) / SpaceMap.H * 180) * PI / 180) }
        assertTrue("land covers $share", share in 0.24..0.34)
    }

    @Test fun `the reward waits for every one of them`() { assertFalse(SpaceTrip.complete(setOf("SUN", "EARTH"))); assertTrue(SpaceTrip.complete(Orb.entries.map { it.name }.toSet())) }
}
