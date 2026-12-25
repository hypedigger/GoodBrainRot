package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.school.Glyphs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailTest {
    private fun all(seeds: Int, f: (Plan) -> Unit) { for (l in Signs.LANGS) for (c in Case.entries) for (lv in 1..4) for (s in 0L until seeds) f(TrailMaker.make(s, c, l, lv)) }
    private fun Plan.where() = "$case $lang palier $level graine $seed"

    /** Une seule personne va avec le mouchoir et le brin de laine ; la laine seule en écarte une, jamais la bonne. */
    @Test fun exactlyOneSuspectFits() = all(500) { p ->
        assertEquals(p.where(), listOf(p.culprit), p.fits()); assertEquals(p.where(), 2, p.suspects.count { it.wool == p.clue })
        assertEquals(p.where(), 3, p.suspects.map { it.letter }.toSet().size); assertEquals(p.where(), 3, p.suspects.map { it.who }.toSet().size)
    }
    /** Chaque mécanisme a une réponse, et une seule, parmi ce qu'il montre. */
    @Test fun everyMechanismOpens() = all(300) { p ->
        assertEquals(p.where(), p.case.trail.toList(), p.puzzles.map { it.kind })
        for (z in p.puzzles) when (z) {
            is Puzzle.Doors -> { assertEquals(p.where(), z.key.uppercase(), z.signs[z.at]); assertEquals(p.where(), z.signs.size, z.signs.toSet().size) }
            is Puzzle.Padlock -> { val n = z.shapes.size; assertTrue(p.where(), n == z.digits.size && n == z.spots.size && z.shapes.toSet().size == n && z.spots.toSet().size == n && z.digits.toSet().size == n); assertTrue(p.where(), z.digits.all { it in 0..z.top } && z.spots.all { it in 0 until TrailMaker.SPOTS }) }
            is Puzzle.Steps -> { val o = z.order; assertTrue(p.where(), o.zipWithNext().all { (a, b) -> b - a == o[1] - o[0] } && o.all { it in 1..20 }) }
            is Puzzle.Torn -> assertEquals(p.where(), 3, z.places.toSet().size)
            is Puzzle.Count -> assertTrue(p.where(), z.choices.size == 3 && z.choices.toSet().size == 3 && z.n in z.choices && z.n in 2..Signs.countTop(p.level))
            is Puzzle.Lift -> assertTrue(p.where(), z.to in 1..z.floors)
            is Puzzle.Map -> assertTrue(p.where(), z.col in z.cols.indices && z.row in 1..z.rows && z.cols.toSet().size == z.cols.size)
            is Puzzle.Code -> { assertEquals(p.where(), z.word.toList().sorted(), z.tiles.map { it[0] }.sorted()); assertNotEquals(p.where(), z.word, z.tiles.joinToString("")) }
            is Puzzle.Hanky -> assertEquals(p.where(), p.joker.letter, z.letter); is Puzzle.Ink -> Unit
        }
    }
    /** La clé d'une porte vient du mécanisme juste avant. */
    @Test fun theTrailHoldsTogether() = all(200) { p -> for (k in 1 until p.puzzles.size) { val s = when (val a = p.puzzles[k - 1]) { is Puzzle.Ink -> a.sign; is Puzzle.Torn -> a.sign; else -> null } ?: continue; when (val b = p.puzzles[k]) { is Puzzle.Doors -> assertEquals(p.where(), s, b.signs[b.at]); is Puzzle.Map -> assertEquals(p.where(), s, b.cols[b.col]); is Puzzle.Lift -> { assertTrue(p.where(), b.written); assertEquals(p.where(), s, "${b.to}") }; else -> throw AssertionError("${p.where()} : le signe trouvé ne sert à rien") } } }
    /** Chaque affaire donne un brin de laine, une trouvaille avec le mouchoir, jamais les deux au même endroit. */
    @Test fun everyCaseGivesItsTwoClues() { for (c in Case.entries) { val p = c.trail.indices.map { c.prize(it) }; assertEquals("$c", 1, p.count { it == Prize.WOOL }); assertEquals("$c", c.trail.size - 2, p.indexOf(Prize.FOUND)); assertTrue("$c", c.trail.size in 4..5 && c.trail.last() == Kind.HANKY) } }
    /** On suit l'ordre du passeport, puis les affaires reviennent sans jamais se suivre elles-mêmes. */
    @Test fun thePassportLeadsToTheNextCase() {
        val done = LinkedHashSet<String>(); var last: Case? = null; for (c in Case.entries) { assertEquals(c, nextCase(done, last)); done += c.name; last = c }
        val r = kotlin.random.Random(4); repeat(400) { val c = nextCase(done, last, r); assertNotEquals(last, c); last = c }
    }
    /** Avant le dernier palier, jamais deux sosies côte à côte ; et une porte n'annonce jamais la lettre d'un suspect. */
    @Test fun noLookAlikesBeforeTheLastLevel() = all(500) { p ->
        fun apart(l: List<String>) { for (i in l.indices) for (j in 0 until i) if (p.level < 4) assertFalse("${p.where()} ${l[i]} ${l[j]}", Signs.alike(l[i], l[j])) else assertNotEquals(l[i], l[j]) }
        apart(p.suspects.map { it.letter }); for (z in p.puzzles) { if (z is Puzzle.Doors) { apart(z.signs); assertTrue(p.where(), p.suspects.none { it.letter == z.signs[z.at] }) }; if (z is Puzzle.Map) apart(z.cols) }
    }
    /** Tout signe montré sait se dessiner, et chaque prénom commence par sa lettre, sans accent. */
    @Test fun everySignCanBeDrawn() {
        all(100) { p -> for (z in p.puzzles) { val s = when (z) { is Puzzle.Ink -> listOf(z.sign); is Puzzle.Doors -> z.signs + z.key; is Puzzle.Torn -> listOf(z.sign); is Puzzle.Map -> z.cols; is Puzzle.Code -> z.tiles; is Puzzle.Hanky -> listOf(z.letter); else -> emptyList() }; s.forEach { assertTrue("${p.where()} $it", Glyphs.of(it) != null) } } }
        for (l in Signs.LANGS) for (s in Signs.letters(l, 4)) { val n = Signs.name(l, s); assertTrue(n, n.startsWith(s) && n.length in 3..7 && n.none { it in "éèêëïîôùûçñáíóú" }); for (c in n) assertTrue("$n $c", Glyphs.of("$c") != null) }
    }
    @Test fun aSeedAlwaysGivesTheSameCaseAndAnotherSeedAnotherOne() {
        fun sig(p: Plan) = p.suspects.joinToString { it.name + it.who + it.wool } + p.culprit + p.puzzles.joinToString { z -> when (z) { is Puzzle.Ink -> z.sign; is Puzzle.Doors -> z.signs.joinToString(""); is Puzzle.Padlock -> "${z.shapes}${z.digits}${z.spots}"; else -> "" } }
        for (l in Signs.LANGS) { val a = (0L until 300).map { sig(TrailMaker.make(it, Case.BELL, l, 1)) }; assertEquals(a, (0L until 300).map { sig(TrailMaker.make(it, Case.BELL, l, 1)) }); assertTrue("$l ${a.toSet().size}", a.toSet().size > 285); assertEquals(3, (0L until 60).map { TrailMaker.make(it, Case.BELL, l, 1).culprit }.toSet().size) }
    }
    @Test fun theLadderFollowsTheChild() {
        var l = Ladder(); l = l.after(0); assertEquals(1, l.level); l = l.after(1); assertEquals(2, l.level); l = l.after(2); assertEquals(2, l.level); l = l.after(5); assertEquals(1, l.level); l = l.after(5); assertEquals(1, l.level); repeat(12) { l = l.after(0) }; assertEquals(4, l.level)
        assertEquals(listOf(Help.PEEP, Help.GLOW, Help.NAME, Help.NAME), (1..4).map { Help.of(it) })
    }
}
