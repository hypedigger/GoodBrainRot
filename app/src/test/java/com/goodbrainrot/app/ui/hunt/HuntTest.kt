package com.goodbrainrot.app.ui.hunt

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/** Le chasseur de couleurs : les noms sous toutes les lumières, le découpage, le rond qui se remplit, la suite des demandes. */
class HuntTest {
    private val lights = mapOf("jour" to floatArrayOf(1f, 1f, 1f), "lampe" to floatArrayOf(1.22f, 1f, 0.66f), "tiède" to floatArrayOf(1.12f, 1f, 0.8f), "ombre" to floatArrayOf(0.92f, 1f, 1.13f), "faible" to floatArrayOf(0.55f, 0.45f, 0.31f))
    private val rooms = listOf(0xEDE8E0 to 0xA9794C, 0x7FA6C9 to 0xC9B79A, 0xB98A5C to 0x8F6238)
    private val toys = mapOf(
        Hue.RED to listOf(0xD8261E, 0xB5171C), Hue.ORANGE to listOf(0xF57C14, 0xFF8B1F), Hue.YELLOW to listOf(0xFFD21F, 0xF7E03C), Hue.GREEN to listOf(0x2F9E44, 0x1F7A35, 0x6CC04A),
        Hue.BLUE to listOf(0x1F5FD0, 0x2B7DE0, 0x1C3F8F), Hue.PURPLE to listOf(0x7A32B0, 0x8E44AD), Hue.PINK to listOf(0xF58FBC, 0xF06CA8), Hue.BROWN to listOf(0x6B4023, 0x7A4A28))

    /** Une balle éclairée d'en haut à gauche, avec un reflet, devant un mur et une table, sous une lumière donnée, avec le grain d'un capteur. */
    private fun scene(rgb: Int, g: FloatArray, seed: Int, room: Pair<Int, Int> = rooms[0], w: Int = 120, h: Int = 160, square: Boolean = false): Photo {
        val p = Photo(w, h); val rnd = Random(seed); val extra = intArrayOf(0x3A5F8A, 0xF4F4F0, 0x6B6B6B, 0x7A3B2E, 0x4F7A4A); val u = w / 120f
        for (y in 0 until h) for (x in 0 until w) {
            val a = x / u; val b = y / u; var c = if (b < 95) room.first else room.second
            if (a in 8f..24f && b in 20f..60f) c = extra[seed % 5]; if (a in 96f..112f && b in 30f..80f) c = extra[(seed + 2) % 5]
            val dx = (a - 60f) / 30f; val dy = (b - 80f) / 30f; val d = if (square) maxOf(abs(dx), abs(dy)).pow(2) * 1.35f else dx * dx + dy * dy; var k = 0.85f - 0.12f * (a / 120f)
            if (d < 1f) { c = rgb; k = 0.55f + 0.45f * sqrt(1 - d) * (0.75f - 0.35f * dx - 0.35f * dy).coerceIn(0.3f, 1.1f) }
            val n = 1f + (rnd.nextFloat() - 0.5f) * 0.12f; var o = 255 shl 24
            for (q in 0..2) { var l = Lab.LINEAR[(c shr (16 - 8 * q)) and 255] * k * g[q] * n; if (d < 1f && (dx + 0.35f).pow(2) + (dy + 0.4f).pow(2) < 0.012f) l = 1f; o = o or (Lab.gamma(l + (rnd.nextFloat() - 0.5f) * 0.006f) shl (16 - 8 * q)) }
            p.px[y * w + x] = o
        }
        return p
    }
    private fun read(p: Photo): Reading { val r = 14f * p.w / 120f; return Names.read(p, p.w / 2f, p.w / 1.5f, r, Lamp.guess(p, p.w / 2f, p.w / 1.5f, r)) }

    @Test fun `aucune couleur franche ne reçoit un mauvais nom`() {
        for (room in rooms) for ((ln, g) in lights) for ((h, l) in toys) for ((i, c) in l.withIndex()) {
            val n = read(scene(c, g, i + h.ordinal, room)).name
            assertTrue("%06x sous %s, pièce %06x : %s au lieu de %s".format(c, ln, room.first, n, h), n == null || n == h)
        }
    }
    @Test fun `dans une pièce ordinaire, les couleurs franches sont reconnues`() {
        var ok = 0; var all = 0
        for ((_, g) in lights) for ((h, l) in toys) for ((i, c) in l.withIndex()) { all++; if (read(scene(c, g, i + h.ordinal)).name == h) ok++ }
        assertTrue("$ok sur $all", ok >= all * 0.92f)
    }
    @Test fun `le gris, le blanc et le noir n'ont pas de nom`() { for ((_, g) in lights) for (c in listOf(0x808080, 0xF2F0EC, 0x202022)) assertNull(read(scene(c, g, 1)).name) }
    @Test fun `entre deux couleurs, on ne tranche pas`() { for (c in listOf(0x1FA79C, 0xA8D018, 0xF2541B)) assertNull("%06x".format(c), read(scene(c, lights.getValue("jour"), 2)).name) }
    @Test fun `clair et foncé`() {
        val g = lights.getValue("jour")
        assertEquals(Tone.LIGHT, read(scene(0x9CCBF5, g, 1)).tone); assertEquals(Tone.DARK, read(scene(0x14306E, g, 1)).tone); assertEquals(Hue.BLUE, read(scene(0x9CCBF5, g, 1)).name); assertEquals(Hue.BLUE, read(scene(0x14306E, g, 1)).name)
        assertEquals(Tone.PLAIN, read(scene(0x2B7DE0, g, 1)).tone)
    }

    /** Part commune entre l'autocollant et la vraie balle. */
    @Test fun `la balle est découpée juste, et reconnue ronde`() {
        for ((ln, g) in lights) for (c in listOf(0xD8261E, 0x1F5FD0, 0xFFD21F)) {
            val o = Scissors.cut(scene(c, g, 3, w = 480, h = 640), 240f, 320f, 48f)
            assertTrue("$ln %06x".format(c), o.cut); assertTrue("ronde, $ln %06x".format(c), o.round)
            // bord blanc compris, l'autocollant est un disque centré qui tient dans l'image
            val s = o.side; var inside = 0; for (y in 0 until s) for (x in 0 until s) if ((o.px[y * s + x] ushr 24) > 200) inside++
            assertTrue("$inside", inside / (s * s).toFloat() in 0.62f..0.80f); assertEquals(0, o.px[0] ushr 24); assertEquals(0, o.px[s * s - 1] ushr 24)
        }
    }
    @Test fun `un cube n'est pas rond`() { val o = Scissors.cut(scene(0xD8261E, lights.getValue("jour"), 3, w = 480, h = 640, square = true), 240f, 320f, 48f); assertTrue(o.cut); assertFalse(o.round) }
    @Test fun `un mur uni donne une pastille, jamais un objet rond`() {
        val r = Random(4); val p = Photo(300, 400); for (i in p.px.indices) { val n = 200 + r.nextInt(6); p.px[i] = (255 shl 24) or (n shl 16) or (n shl 8) or n }
        val o = Scissors.cut(p, 150f, 200f, 30f); assertFalse(o.cut); assertFalse(o.round); assertFalse(Scissors.round(p, 150f, 200f, 30f)); assertTrue((o.px[o.side * o.side / 2 + o.side / 2] ushr 24) == 255)
    }

    // ------------------------------------------------------------------ la partie
    private fun seen(h: Hue?, t: Tone = Tone.PLAIN, maybe: Pair<Hue, Hue>? = null) = Reading(h, t, maybe, 0)
    @Test fun `le rond se remplit, une image ratée ne coûte presque rien`() {
        val g = HuntGame(AgeRules.Hunt(hold = 1f)) { 0 }; g.start(Quest(Ask.ONE, Hue.RED)); val cues = ArrayList<Cue>()
        repeat(9) { g.look(seen(Hue.RED), false, 0.05f, cues::add) }; val f = g.fill; assertEquals(0.45f, f, 0.01f)
        g.look(seen(null), false, 0.05f, cues::add); assertTrue(g.fill > f - 0.06f); g.look(seen(null, maybe = Hue.RED to Hue.ORANGE), false, 0.05f, cues::add); assertTrue(g.fill > f - 0.07f)
        repeat(20) { if (Cue.CAUGHT !in cues) g.look(seen(Hue.RED), false, 0.05f, cues::add) }
        assertEquals(1, cues.count { it == Cue.CAUGHT }); assertEquals(3, cues.count { it == Cue.QUARTER }.coerceAtMost(3)); assertFalse(g.caught())
    }
    @Test fun `une autre couleur est nommée une seule fois`() {
        val g = HuntGame(AgeRules.Hunt()) { 0 }; g.start(Quest(Ask.ONE, Hue.RED)); var n = 0; repeat(200) { g.look(seen(Hue.BLUE), false, 0.05f) { if (it == Cue.OTHER) n++ } }; assertEquals(1, n); assertEquals(0f, g.fill, 0f)
    }
    @Test fun `deux couleurs l'une après l'autre`() {
        val g = HuntGame(AgeRules.Hunt(hold = 0.1f)) { 0 }; g.start(Quest(Ask.PAIR, Hue.RED, Hue.BLUE)); var c = false; g.look(seen(Hue.RED), false, 0.2f) { if (it == Cue.CAUGHT) c = true }
        assertTrue(c); assertTrue(g.caught()); assertEquals(Hue.BLUE, g.hue); assertEquals(0f, g.fill, 0f); g.look(seen(Hue.BLUE), false, 0.2f) { }; assertFalse(g.caught())
    }
    @Test fun `clair, foncé et rond ne se confondent pas`() {
        val g = HuntGame(AgeRules.Hunt()) { 0 }; g.start(Quest(Ask.SHADE, Hue.BLUE, tone = Tone.LIGHT))
        assertTrue(g.fits(seen(Hue.BLUE, Tone.LIGHT), false)); assertFalse(g.fits(seen(Hue.BLUE), false)); assertFalse(g.fits(seen(Hue.GREEN, Tone.LIGHT), false))
        g.start(Quest(Ask.ROUND, null)); assertTrue(g.fits(seen(null), true)); assertFalse(g.fits(seen(Hue.RED), false))
    }
    @Test fun `les demandes suivent l'âge et ne se répètent pas`() {
        for (age in AgeBand.entries) {
            val r = AgeRules.of(age).hunt; val rnd = Random(age.ordinal); val g = HuntGame(r) { rnd.nextInt(it) }; val asks = HashSet<Ask>(); val hues = HashSet<Hue>(); var last: Hue? = null
            repeat(400) { val q = g.next(emptySet()); asks += q.ask; q.hue?.let { hues += it }; if (q.ask == Ask.ONE) assertNotEquals(last, q.hue); if (q.ask == Ask.PAIR) assertNotEquals(q.hue, q.then); last = g.hue }
            assertEquals(r.colours, hues.size); assertEquals(when (r.extras) { 0 -> setOf(Ask.ONE); 1 -> setOf(Ask.ONE, Ask.PAIR, Ask.SHADE); else -> Ask.entries.toSet() }, asks)
        }
        assertEquals(0, AgeRules.of(AgeBand.AGE_3_4).hunt.extras); assertEquals(2, AgeRules.of(AgeBand.AGE_7_PLUS).hunt.extras)
    }
    @Test fun `il demande d'abord les couleurs qui manquent`() {
        val rnd = Random(1); val g = HuntGame(AgeRules.Hunt(colours = 6, extras = 0)) { rnd.nextInt(it) }; val have = Hue.RAINBOW.toSet() - Hue.PURPLE - Hue.GREEN
        repeat(30) { assertTrue(g.next(have).hue in setOf(Hue.PURPLE, Hue.GREEN)) }
    }
    @Test fun `le nom du fichier garde la couleur`() { for (h in Hue.entries) assertEquals(h, HuntFinds.hueOf(HuntFinds.name(1234L, h))); assertNull(HuntFinds.hueOf(HuntFinds.name(5L, null))) }

    @Test fun `le rond reste dans la maison, et l'image le suit`() {
        val p = RoomPan(3132f, 1024f); p.size(1080f, 2400f); repeat(300) { p.drag(60f, -40f); p.step(0.016f); assertTrue(p.sx in 0f..1080f && p.sy in 0f..2400f) }; assertTrue(p.x > 3000f)
        repeat(200) { p.step(0.016f) }; assertEquals(3132f - 1080f / p.scale, p.left, 2f); p.size(2400f, 1080f); assertTrue(p.sx in 0f..2400f && p.sy in 0f..1080f)
        p.tap(200f, 300f); val gx = p.left + 200f / p.scale; repeat(200) { p.step(0.016f) }; assertEquals(gx, p.x, 4f)
    }
    @Test fun `au repos sur le mur, en route il n'attrape rien`() {
        val p = RoomPan(3132f, 1024f); p.size(1080f, 2340f, 480f, 420f); repeat(30) { p.step(0.016f) }; assertFalse(p.moving)
        p.tap(p.sx + 300f, p.sy + 200f); p.step(0.016f); assertTrue(p.moving); repeat(90) { p.step(0.016f) }; assertFalse(p.moving)
        val g = HuntGame(AgeRules.Hunt(hold = 1f)) { 0 }; g.start(Quest(Ask.ONE, Hue.RED)); g.look(seen(Hue.RED), false, 0.5f) { }; g.rest(0.1f); assertTrue(g.fill < 0.5f)
    }
    @Test fun `les étagères du haut et du bas passent entre la demande et les gouttes`() {
        for ((w, h) in listOf(1080f to 2340f, 720f to 1280f, 2340f to 1080f, 1280f to 720f)) { val head = h * 0.2f; val foot = h * 0.2f; val p = RoomPan(3132f, 1024f); p.size(w, h, head, foot)
            for (y in listOf(200f, 512f, 880f)) { p.y = y; repeat(400) { p.step(0.016f) }; assertTrue("$w x $h, $y : ${p.sy}", p.sy > head && p.sy < h - foot) } }
    }
}
