package com.goodbrainrot.app.ui.alive

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le dessin qui prend vie : la découpe, les membres devinés, les yeux, la marche. Les dessins sont tracés ici, au crayon rond. */
class AliveTest {
    private class Page(val w: Int = 1080, val h: Int = 1440) {
        val px = IntArray(w * h)
        fun dot(x: Float, y: Float, r: Float, c: Int) { for (j in (y - r).toInt()..(y + r).toInt()) for (i in (x - r).toInt()..(x + r).toInt()) if (i in 0 until w && j in 0 until h && hypot(i - x, j - y) <= r) px[j * w + i] = c }
        fun line(x0: Float, y0: Float, x1: Float, y1: Float, r: Float = 9f, c: Int = BLUE) { val n = (hypot(x1 - x0, y1 - y0) / 4f).toInt() + 1; for (k in 0..n) dot(x0 + (x1 - x0) * k / n, y0 + (y1 - y0) * k / n, r, c) }
        /** Un rond, ouvert sur [gap] radians en haut à droite. */
        fun ring(x: Float, y: Float, r: Float, gap: Float = 0f, c: Int = BLUE) { val n = 400; for (k in 0..n) { val a = -PI.toFloat() / 4 + gap / 2 + (2 * PI.toFloat() - gap) * k / n; dot(x + r * cos(a), y + r * sin(a), 9f, c) } }
        fun puppet(tap: FloatArray? = null) = Puppet.of(px, w, h, tap)
    }
    private fun figure(gap: Float = 0f, eyes: Boolean = true) = Page().apply {
        ring(540f, 520f, 210f, gap); if (eyes) { dot(470f, 480f, 17f, BLUE); dot(610f, 480f, 17f, BLUE) }
        line(460f, 715f, 440f, 1150f); line(620f, 715f, 640f, 1150f); line(335f, 540f, 130f, 640f); line(745f, 540f, 950f, 400f)
    }
    private fun animal() = Page().apply {
        for (y in 560..780 step 8) line(250f, y.toFloat(), 800f, y.toFloat(), 9f, BROWN)
        for (x in listOf(290f, 400f, 660f, 770f)) line(x, 780f, x, 1060f, 16f, BROWN)
        line(250f, 590f, 120f, 380f, 14f, BROWN); for (y in 420..620 step 8) line(790f, y.toFloat(), 960f, y.toFloat(), 9f, BROWN)
        dot(900f, 490f, 26f, WHITE); dot(904f, 490f, 13f, BLACK)
    }

    @Test fun `a stick figure gets two legs, two arms and its own eyes`() {
        val p = figure().puppet()!!
        assertEquals(2, p.bones.limbs.count { it.role == Role.LEG }); assertEquals(2, p.bones.limbs.count { it.role == Role.ARM })
        val e = EyeFinder.find(p.cut, p.bones); assertEquals(2, e.size); assertTrue(e.all { it.drawn }); assertEquals(470f, e[0].x, 12f); assertEquals(610f, e[1].x, 12f)
    }

    @Test fun `an eye left blank keeps its paper, and its pupil is painted once`() {
        val d = figure(eyes = false); for (x in listOf(455f, 625f)) { d.ring(x, 480f, 56f); d.dot(x, 480f, 17f, BLUE) }
        val p = d.puppet()!!; val e = EyeFinder.find(p.cut, p.bones); assertEquals(2, e.size); assertTrue(e.all { it.drawn && it.pr > 0f && it.rx in 52f..82f })
        val a = EyeArt.of(d.px, d.w, d.h, e); val t = EyeArt.TILE
        // là où était la prunelle, rien d'opaque ni de noir ne reste sous elle
        assertTrue(a.atlas[t / 2 * EyeArt.W + t / 2] ushr 24 < 40); assertTrue(a.atlas[(t + t / 2) * EyeArt.W + t / 2] ushr 24 > 200)
        assertEquals(0, a.drawing[480 * d.w + 455] ushr 24)
    }

    @Test fun `an eye whose pupil melts into its circle is still the other eye`() {
        val d = figure(eyes = false); for (x in listOf(455f, 625f)) d.ring(x, 480f, 56f); d.dot(455f, 480f, 17f, BLUE); d.dot(610f, 505f, 20f, BLUE)
        val p = d.puppet()!!; val e = EyeFinder.find(p.cut, p.bones); assertEquals(2, e.size); assertTrue(e.all { it.drawn }); assertTrue(e[0].pr > 0f); assertEquals(0f, e[1].pr, 0f); assertEquals(625f, e[1].x, 10f); assertTrue("${e[1].rx}", e[1].rx in 56f..84f)
    }

    /** De la cire épaisse, bosselée, trouée de grains de papier : tout le rond part avec l'œil, il n'en reste pas un arc au-dessus. */
    @Test fun `nothing of a bumpy waxy circle stays on the face`() {
        var seen = 0; val left = ArrayList<String>()
        for (seed in 0 until 60) { val rnd = Random(seed); val d = figure(eyes = false)
            for ((i, x) in listOf(455f, 625f).withIndex()) { val rx = 56f * (0.92f + 0.2f * rnd.nextFloat()); val ry = 56f * (0.92f + 0.2f * rnd.nextFloat()); val f = rnd.nextFloat() * 6f; val b = 0.02f + 0.05f * rnd.nextFloat()
                for (k in 0..400) { val t = k * 0.0165f; val q = 1f + b * sin(3 * t + f); d.dot(x + rx * q * cos(t), 480f + ry * q * sin(t), 13f, BLUE) }
                if (i == 0 || seed % 2 == 0) d.dot(x, 480f, 17f, BLUE) else d.dot(x - 14f, 500f, 20f, BLUE)
                repeat(500) { val t = rnd.nextFloat() * 6.283f; val q = 0.72f + 0.6f * rnd.nextFloat(); d.dot(x + rx * q * cos(t), 480f + ry * q * sin(t), 1f + 3f * rnd.nextFloat(), 0) } }
            val p = d.puppet() ?: continue; val e = EyeFinder.find(p.cut, p.bones); if (e.size < 2) continue; seen++; val a = EyeArt.of(d.px, d.w, d.h, e).drawing
            for (x in listOf(455, 625)) { val n = (396..564).sumOf { y -> (x - 84..x + 84).count { i -> hypot(i - x.toFloat(), y - 480f) < 84f && a[y * d.w + i] ushr 24 > 60 } }; if (n > 0) left.add("$seed/$x: $n") } }
        assertTrue("yeux vus : $seen sur 60", seen >= 50); assertTrue("reste $left", left.isEmpty())
    }

    /** Un œil au crayon gras : un rond bosselé au bord flou, troué de grains, et sa prunelle. */
    private fun Page.waxEye(x: Float, y: Float, seed: Int, c: Int, r: Float = 58f, gap: Float = 0f) {
        val rnd = Random(seed); val f = rnd.nextFloat() * 6f; val soft = (c and 0xFFFFFF) or (120 shl 24)
        for (edge in listOf(true, false)) { val k0 = if (edge) soft else c; val more = if (edge) 1.5f else 0f
            for (k in 0..400) { val t = gap / 2 + (6.283f - gap) * k / 400; val q = 1f + 0.05f * sin(3 * t + f); val px0 = x + r * q * cos(t); val py0 = y + r * q * sin(t); ringed(px0, py0, 12f + more, k0, edge) }
            ringed(x, y, 18f + more, k0, edge) }
        repeat(260) { val t = rnd.nextFloat() * 6.283f; val q = 0.80f + 0.4f * rnd.nextFloat(); dot(x + r * q * cos(t), y + r * q * sin(t), 1f + 1.6f * rnd.nextFloat(), 0) }
    }
    /** (le flou ne mord pas sur ce qui est déjà peint) */
    private fun Page.ringed(x: Float, y: Float, r: Float, c: Int, under: Boolean) { if (!under) dot(x, y, r, c) else for (j in (y - r).toInt()..(y + r).toInt()) for (i in (x - r).toInt()..(x + r).toInt()) if (hypot(i - x, j - y) <= r && px[j * w + i] ushr 24 == 0) px[j * w + i] = c }

    /** Ce que l'on décolle : les yeux, et rien d'autre. [keep] : les ronds restent, seules les prunelles s'en vont. */
    private fun lifted(name: String, d: Page, before: IntArray, xs: List<Float>, y: Float, keep: List<Boolean>) {
        val p = d.puppet()!!; val e = EyeFinder.find(p.cut, p.bones, d.px, d.w); assertEquals("$name : yeux vus", xs.size, e.size); val a = EyeArt.of(d.px, d.w, d.h, e); assertEquals("$name : yeux décollés", xs.size, a.eyes.size)
        for ((k, x) in xs.withIndex()) { val r = if (keep[k]) 16f else 84f; val n = (0 until d.h).sumOf { j -> (0 until d.w).count { i -> hypot(i - x, j - y) < r && before[j * d.w + i] ushr 24 == 0 && a.drawing[j * d.w + i] ushr 24 > 0 } }; assertEquals("$name : reste de l'œil $k", 0, n)
            if (keep[k]) { val ring = (0 until 64).count { val t = it * 0.0982f; (46..70).any { q -> a.drawing[(y + q * sin(t)).toInt() * d.w + (x + q * cos(t)).toInt()] ushr 24 > 200 } }; assertTrue("$name : le rond $k reste ($ring)", ring > 58) } }
        var gone = 0; for (i in before.indices) if (before[i] ushr 24 == 255 && a.drawing[i] ushr 24 < 200) gone++; assertTrue("$name : trait du visage entamé ($gone)", gone < 30)
    }

    @Test fun `an eye leaves the face whole, whatever its crayon`() {
        for (seed in 0 until 8) for ((name, c, gap) in listOf(Triple("autre couleur", BROWN, 0f), Triple("couleur de la tête", BLUE, 0f), Triple("rond ouvert", BROWN, 0.7f))) {
            val d = figure(eyes = false); val before = d.px.clone(); d.waxEye(450f, 480f, seed, c, gap = gap); d.waxEye(630f, 480f, seed + 90, c, gap = gap); lifted("$name $seed", d, before, listOf(450f, 630f), 480f, listOf(false, false)) }
    }

    @Test fun `eyes drawn one over the other keep their circles and only roll their pupils`() {
        for (seed in 0 until 8) { val d = figure(eyes = false); val before = d.px.clone(); d.waxEye(478f, 480f, seed, BROWN); d.waxEye(602f, 480f, seed + 90, BROWN); lifted("collés $seed", d, before, listOf(478f, 602f), 480f, listOf(true, true)) }
    }

    @Test fun `when one eye cannot leave the face, neither moves`() {
        // un œil tout colorié, relié au bord du visage par un gros trait de sa couleur
        val d = figure(eyes = false); d.waxEye(450f, 480f, 1, BLUE); d.dot(630f, 480f, 70f, BLUE); d.line(630f, 480f, 900f, 480f, 12f, BLUE)
        val eyes = listOf(450f, 630f).map { Eye(it, 480f, 72f, 72f, it, 480f, 18f, true) }; val a = EyeArt.of(d.px, d.w, d.h, eyes)
        assertTrue(a.eyes.isEmpty()); assertArrayEquals(d.px, a.drawing)
    }

    @Test fun `two plain dots blink and leave nothing behind`() {
        val d = figure(eyes = false); val before = d.px.clone(); for (x in listOf(470f, 610f)) d.dot(x, 480f, 22f, BROWN); lifted("points", d, before, listOf(470f, 610f), 480f, listOf(false, false))
    }

    @Test fun `paper eyes are stuck on the empty circles the child drew`() {
        val d = figure(eyes = false); for (x in listOf(455f, 625f)) d.ring(x, 480f, 46f); val p = d.puppet()!!
        assertTrue(EyeFinder.find(p.cut, p.bones).isEmpty()); val e = EyeFinder.rings(p.cut, p.bones)
        assertEquals(2, e.size); assertEquals(455f, e[0].x, 8f); assertEquals(625f, e[1].x, 8f); assertTrue(e.all { !it.drawn && it.rx in 46f..66f })
        val none = figure(eyes = false).puppet()!!; assertTrue(EyeFinder.rings(none.cut, none.bones).isEmpty())
    }

    @Test fun `inside the outline is paper, even when the outline does not quite close`() {
        for (gap in listOf(0f, 0.12f, 0.20f)) { val c = figure(gap, false).puppet()!!.cut; assertTrue("gap $gap", c.at(540f, 520f) > 20f); assertTrue(c.at(540f, 900f) < 0f) }
    }

    @Test fun `the sun stays on the sheet, and gets up when the child points at it`() {
        val d = figure(); for (k in 0..8) d.dot(70f + k * 5, 70f + k * 4, 60f, YELLOW)
        assertTrue(d.puppet()!!.cut.at(90f, 85f) < 0f)
        val sun = d.puppet(floatArrayOf(90f, 85f))!!; assertTrue(sun.cut.at(90f, 85f) > 0f); assertTrue(sun.cut.at(540f, 520f) < 0f)
    }

    @Test fun `the ground it stands on stays on the sheet, arms wide open do not`() {
        val d = figure(); d.line(0f, 1160f, 1080f, 1150f, 10f, BROWN); val p = d.puppet()!!
        assertTrue(p.cut.at(60f, 1160f) < 0f); assertTrue(p.cut.at(540f, 1155f) < 0f); assertTrue(p.cut.at(540f, 520f) > 0f); assertEquals(2, p.legs.size)
        val wide = figure(); wide.line(130f, 640f, 0f, 700f); wide.line(950f, 400f, 1080f, 300f); assertTrue(wide.puppet()!!.cut.at(60f, 672f) > 0f)
    }

    @Test fun `nothing gets up from an empty sheet or a stray dot`() {
        assertNull(Page().puppet()); assertNull(Page().apply { dot(500f, 500f, 9f, BLUE) }.puppet())
    }

    @Test fun `any scribble becomes a sound mesh with eyes to place on it`() {
        for (seed in 1..12) {
            val r = Random(seed); val d = Page(); var x = 540f; var y = 720f
            repeat(18) { val nx = (x + r.nextFloat() * 700 - 350).coerceIn(150f, 930f); val ny = (y + r.nextFloat() * 700 - 350).coerceIn(200f, 1240f); d.line(x, y, nx, ny, 11f, RED); x = nx; y = ny }
            val p = d.puppet(); assertNotNull("seed $seed", p); val m = p!!.mesh
            assertTrue("${m.n}", m.n in 30..6000); assertTrue(m.tri.all { it in 0 until m.n })
            for (i in m.tri.indices step 3) { val a = m.tri[i]; val b = m.tri[i + 1]; val c = m.tri[i + 2]; assertTrue(abs((m.x[b] - m.x[a]) * (m.y[c] - m.y[a]) - (m.x[c] - m.x[a]) * (m.y[b] - m.y[a])) > 0f) }
            // le bord se referme : chaque point y arrive autant de fois qu'il en repart
            val turn = IntArray(m.n); for (i in m.edge.indices step 2) { turn[m.edge[i]]++; turn[m.edge[i + 1]]-- }; assertTrue(turn.all { it == 0 })
            for (e in EyeFinder.offer(p.bones)) assertTrue("seed $seed eye off the paper", p.cut.at(e.x, e.y) > 0f)
        }
    }

    @Test fun `it stands up, walks both ways, and the planted foot does not slide`() {
        for (d in listOf(figure(), animal())) {
            val p = d.puppet()!!; val l = Life(p, EyeFinder.find(p.cut, p.bones)); l.rise(); repeat(420) { l.step(DT) }; assertTrue(l.standing)
            for (way in listOf(1f, -1f)) {
                l.heading = way; repeat(60) { l.step(DT) }; val x0 = l.x; val t = FloatArray(3); var slid = 0f
                fun low(): Pair<Int, Float> { var b = 0; var y = 1e9f; var x = 0f; for ((i, g) in p.legs.withIndex()) { p.tip(g, t); if (t[1] < y) { y = t[1]; b = i; x = t[0] } }; return b to l.x + x }
                var was = low(); repeat(240) { l.step(DT); val now = low(); if (now.first == was.first) slid += abs(now.second - was.second); was = now }
                val gone = (l.x - x0) * way; assertTrue("went $gone", gone > 300f); assertTrue("slid $slid of $gone", slid < 0.22f * gone)
            }
        }
    }

    @Test fun `a creature without legs still gets about`() {
        val d = Page(); d.dot(540f, 700f, 220f, RED); val p = d.puppet()!!; assertTrue(p.legs.size < 2)
        val l = Life(p, EyeFinder.offer(p.bones)); l.settle(); l.heading = 1f; repeat(300) { l.step(DT) }; assertTrue("${l.x}", l.x > 300f)
    }

    @Test fun `sent somewhere on the table, it gets there and stops`() {
        for (d in listOf(figure(), animal())) for ((x, z) in listOf(700f to 200f, -800f to -300f, 300f to 500f, -150f to 60f)) {
            val p = d.puppet()!!; val l = Life(p, EyeFinder.find(p.cut, p.bones)); l.settle(); val e = Errand(); e.go(x, z)
            var n = 0; while (e.busy && n < 1200) { e.step(l, DT); l.step(DT); n++ }
            assertTrue("($x, $z) reached (${l.x}, ${l.z}) in $n", !e.busy && abs(l.x - x) < 260f && abs(l.z - z) < 260f); assertEquals(0f, l.heading, 0f)
        }
    }

    @Test fun `a painted sheet of any size never breaks`() {
        val d = Page(1440, 1080); d.px.fill(RED); d.puppet()?.let { Life(it, EyeFinder.offer(it.bones)).apply { rise(); repeat(200) { step(DT) } } }
        val e = Page(); e.line(2f, 3f, 1078f, 1437f); e.puppet()?.let { Life(it, EyeFinder.offer(it.bones)).apply { settle(); heading = 1f; repeat(200) { step(DT) }; assertTrue(x.isFinite() && y.isFinite()) } }
    }

    private companion object { const val DT = 1f / 60f; const val BLUE = 0xFF2F5FC4.toInt(); const val RED = 0xFFE2503C.toInt(); const val YELLOW = 0xFFF2C230.toInt(); const val BROWN = 0xFF8A5030.toInt(); const val WHITE = 0xFFFFFFFF.toInt(); const val BLACK = 0xFF201828.toInt() }
}
