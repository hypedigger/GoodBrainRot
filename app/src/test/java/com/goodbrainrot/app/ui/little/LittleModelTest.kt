package com.goodbrainrot.app.ui.little

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.Rewards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** « Petites mains » : chaque manche a une solution et une seule, et l'âge règle la difficulté. */
class LittleModelTest {
    private fun everyRound(rounds: Int, check: (AgeBand, Int, Random) -> Unit) {
        for (band in AgeBand.entries) for (round in 0 until rounds) for (seed in 0 until 200) check(band, round, Random(seed))
    }

    @Test
    fun no_two_pairs_look_the_same() = everyRound(4) { band, round, rnd ->
        val pairs = pairsRound(band, round, rnd)
        assertEquals(pairs.size, pairs.toSet().size)
        assertTrue(pairs.size in 2..6 && pairs.all { it.color in 0 until WOOLS })
        // à 3-4 ans, la couleur suffit toujours pour trouver
        if (band == AgeBand.AGE_3_4) assertEquals(pairs.size, pairs.map { it.color }.toSet().size)
    }

    @Test
    fun every_toy_has_its_basket() = everyRound(4) { band, round, rnd ->
        val r = sortRound(band, round, rnd)
        assertEquals(r.baskets.size, r.baskets.toSet().size)
        for (b in r.baskets.indices) assertTrue(r.toys.count { it.basket == b } >= 2)
        assertTrue(r.toys.all { it.basket in r.baskets.indices })
        when (r.by) {
            SortBy.COLOR -> assertTrue("rouge et vert ensemble", !r.baskets.containsAll(listOf("red", "green")))
            SortBy.FAMILY -> for (t in r.toys) assertTrue(t.art in FAMILIES.first { it.key == r.baskets[t.basket] }.members)
            SortBy.SHAPE -> for (t in r.toys) assertEquals(r.baskets[t.basket], t.art)
        }
        // jamais deux jouets identiques
        assertEquals(r.toys.size, r.toys.map { Triple(it.basket, it.art, it.color) }.toSet().size)
    }

    @Test
    fun sizes_are_easy_to_tell_apart() = everyRound(4) { band, round, rnd ->
        val r = sizeRound(band, round, rnd)
        assertEquals(1f, r.sizes.last(), 0.001f)
        for (i in 1 until r.sizes.size) assertTrue(r.sizes[i] - r.sizes[i - 1] >= 0.11f)
        assertEquals(r.sizes.indices.toList(), r.places.sorted())
        assertEquals(r.sizes.indices.toList(), r.tray.sorted())
        // la réponse n'est jamais « tout droit »
        assertNotEquals(r.sizes.indices.toList(), r.tray)
    }

    @Test
    fun puzzle_pieces_interlock() {
        for ((n, grid) in PIECES) for (seed in 0 until 50) {
            val (cols, rows) = grid
            assertEquals(n, cols * rows)
            val j = Jigsaw(cols, rows, Random(seed))
            for (r in 0 until rows) for (c in 0 until cols) {
                if (c + 1 < cols) { assertEquals(j.right(c, r), -j.left(c + 1, r)); assertNotEquals(0, j.right(c, r)) } else assertEquals(0, j.right(c, r))
                if (r + 1 < rows) { assertEquals(j.bottom(c, r), -j.top(c, r + 1)); assertNotEquals(0, j.bottom(c, r)) } else assertEquals(0, j.bottom(c, r))
                if (c == 0) assertEquals(0, j.left(c, r))
                if (r == 0) assertEquals(0, j.top(c, r))
            }
        }
    }

    @Test
    fun older_children_get_more_to_do() {
        fun load(b: AgeBand, round: Int) = listOf(
            pairsRound(b, round, Random(1)).size, sortRound(b, round, Random(1)).toys.size, sizeRound(b, round, Random(1)).sizes.size, puzzlePieces(b, round)
        )
        for (round in 0..3) {
            val byAge = AgeBand.CHOICES.map { load(it, round) }
            for (k in 0..3) assertEquals(byAge.map { it[k] }.sorted(), byAge.map { it[k] })
            assertEquals(load(AgeBand.AGE_5_6, round), load(AgeBand.UNSET, round))
        }
        for (b in AgeBand.entries) for (round in 0..2) assertTrue(puzzlePieces(b, round) in PIECES)
        assertEquals(4, puzzlePieces(AgeBand.AGE_3_4, 0))
        assertEquals(12, puzzlePieces(AgeBand.AGE_7_PLUS, 2))
    }

    @Test
    fun missing_photos_come_first() {
        assertEquals(PUZZLE_PHOTOS.size, PUZZLE_PHOTOS.map { it.second }.toSet().size)
        val done = PUZZLE_PHOTOS.drop(2).map { it.second }.toSet()
        for (seed in 0 until 50) {
            val three = puzzlePhotos(done, 3, Random(seed))
            assertEquals(3, three.toSet().size)
            assertEquals(PUZZLE_PHOTOS.take(2).toSet(), three.take(2).toSet())
        }
    }

    @Test
    fun one_more_friend_each_time_until_all_are_there() {
        val owned = LinkedHashSet<String>()
        repeat(LITTLE_FRIENDS.size) { owned.add(nextFriend(owned)!!) }
        assertEquals(LITTLE_FRIENDS, owned.toList())
        assertNull(nextFriend(owned))
    }

    @Test
    fun a_little_game_pays_about_like_a_quiz() {
        for (b in AgeBand.entries) for (k in LittleKind.entries) {
            val all = (0 until k.rounds).sumOf { Rewards.little(b, k.rounds, last = it == k.rounds - 1) }
            assertTrue("$b $k $all", all in 120..190)
        }
    }
}
