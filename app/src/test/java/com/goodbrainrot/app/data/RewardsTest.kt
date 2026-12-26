package com.goodbrainrot.app.data

import com.goodbrainrot.app.ui.PIANO_SONGS
import com.goodbrainrot.app.ui.VPAINTS
import com.goodbrainrot.app.ui.VROUM_VEHICLE_PRICE
import com.goodbrainrot.app.ui.VTRAILS
import com.goodbrainrot.app.ui.XYLOPHONE_SONGS
import com.goodbrainrot.app.ui.bubbles.BUBBLE_WORLDS
import com.goodbrainrot.app.ui.garden.TOOLS
import com.goodbrainrot.app.ui.vroumRaceCoins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Équilibre des pièces : même gain à tout âge, apprendre rapporte le plus, aucun prix hors de portée ni donné. */
class RewardsTest {
    private val bands = AgeBand.entries

    /** Une série de dix questions comme elles se passent d'habitude à cet âge : 6, 7 ou 8 du premier coup, deux mots acquis. */
    private fun usualRound(band: AgeBand): Int {
        val first = when (band) { AgeBand.AGE_3_4 -> 6; AgeBand.AGE_7_PLUS -> 8; else -> 7 }
        return (1..10).sumOf { Rewards.answer(band, firstTry = it <= first, newItem = it <= 2) } + Rewards.finish(band, 10)
    }
    private fun round(band: AgeBand, first: Int) = (1..10).sumOf { Rewards.answer(band, it <= first, false) } + Rewards.finish(band, 10)

    @Test
    fun every_age_earns_as_much() {
        for (b in bands) assertTrue("$b ${usualRound(b)}", usualRound(b) in 175..190)
        // le même morceau facile de quatre phrases
        for (b in bands) assertTrue("$b", 4 * Rewards.phrase(b) + Rewards.song(1, first = false) in 150..190)
    }

    @Test
    fun learning_is_the_best_source() {
        // une course de Vroum gagnée, avec 80 pièces ramassées (la moyenne d'un joueur moyen)
        val race = vroumRaceCoins(80, place = 1, endless = false, dist = 0)
        for (b in bands) assertTrue("$b", usualRound(b) > 1.4 * race)
    }

    /** La boule rapporte autant qu'une course de Vroum, et ne se bourre pas : ni en ramassant sans fin, ni en comptant sans fin. */
    @Test
    fun a_ball_pays_like_a_race() {
        val race = vroumRaceCoins(80, place = 1, endless = false, dist = 0)
        assertTrue("${Rewards.ball(260, 4)} $race", Rewards.ball(260, 4) in race * 3 / 4..race * 5 / 4)
        assertTrue(Rewards.ball(0, 0) > 0)
        for (b in bands) assertTrue("$b", Rewards.ball(9999, 99) < usualRound(b))
    }

    /** Turbo Bateau : gagner rapporte comme une course de Vroum, finir dernier la moitié, et ramasser sans fin ne change rien. */
    @Test
    fun a_boat_race_pays_like_a_race() {
        val race = vroumRaceCoins(80, place = 1, endless = false, dist = 0)
        assertTrue("${Rewards.boat(1, 20)} $race", Rewards.boat(1, 20) in race * 3 / 4..race * 5 / 4)
        assertTrue(Rewards.boat(4, 0) >= 40)
        for (p in 1..3) assertTrue(Rewards.boat(p, 10) > Rewards.boat(p + 1, 10))
        for (b in bands) assertTrue("$b", Rewards.boat(1, 999) < usualRound(b))
    }

    /** Un vol à dos de dragon rapporte comme une course ; refait, il paie encore, mais moins qu'une manche d'école. */
    @Test
    fun a_flight_pays_like_a_race() {
        assertEquals(159, Rewards.wings(3, 0, 2))
        assertTrue(Rewards.wings(1, 3, 0) > 0)
        for (b in bands) assertTrue("$b", Rewards.wings(3, 3, 4) < usualRound(b))
    }

    @Test
    fun a_tower_pays_its_new_stars_once() {
        // trois étoiles d'un coup, puis la même tour refaite : on gagne toujours, mais moins
        assertEquals(121, Rewards.tower(3, 0))
        assertEquals(46, Rewards.tower(3, 3))
        assertEquals(22, Rewards.tower(1, 3))
        // les étoiles gagnées en plusieurs fois rapportent autant, plus les parties jouées
        assertTrue(Rewards.tower(1, 0) + Rewards.tower(3, 1) > Rewards.tower(3, 0))
    }

    @Test
    fun arena_matches_pay_like_a_short_game() {
        assertTrue(Rewards.arena(false, 0) >= 15)                                             // perdre rapporte aussi
        for (b in 0..400 step 10) assertTrue(Rewards.arena(true, b) in 20..45 && Rewards.arena(true, b) > Rewards.arena(false, b))
        // trois matchs durent à peu près une série de quiz et rapportent nettement moins
        for (b in bands) assertTrue(usualRound(b) > 1.3 * 3 * Rewards.arena(true, 400))
    }

    @Test
    fun trying_always_pays_and_first_try_pays_more() {
        for (b in bands) {
            assertTrue(Rewards.answer(b, firstTry = false, newItem = false) > 0)
            for (n in 0 until 10) assertTrue(round(b, n + 1) > round(b, n))
            // taper au hasard parmi quatre réponses ne vaut pas la moitié d'une série où l'on réfléchit
            assertTrue("$b", round(b, 2) * 3 / 2 < usualRound(b))
        }
    }

    @Test
    fun a_song_pays_by_its_length_and_level() {
        for (s in PIANO_SONGS + XYLOPHONE_SONGS) for (b in bands) {
            val again = s.phraseEnds.size * Rewards.phrase(b) + Rewards.song(s.level, first = false)
            assertTrue("${s.id} $b $again", again in 110..330)
            assertEquals(again + 50, s.phraseEnds.size * Rewards.phrase(b) + Rewards.song(s.level, first = true))
        }
        assertTrue(Rewards.song(1, false) < Rewards.song(2, false) && Rewards.song(2, false) < Rewards.song(3, false))
    }

    /** Écrit aussi le tableau des prix dans build/rewards.txt. */
    @Test
    fun every_price_is_within_reach() {
        val round = usualRound(AgeBand.AGE_5_6)
        val prices = VROUM_VEHICLE_PRICE.map { "bolide ${it.key}" to it.value } + VPAINTS.map { "peinture ${it.key}" to it.price } +
            VTRAILS.map { "traînée ${it.key}" to it.price } + TOOLS.map { "outil ${it.id}" to it.cost } +
            BUBBLE_WORLDS.map { "bulles ${it.key}" to it.price }
        val paid = prices.filter { it.second > 0 }.sortedBy { it.second }
        java.io.File("build/rewards.txt").writeText(
            "série de dix questions : " + bands.joinToString { "$it ${usualRound(it)}" } + "\n" +
                paid.joinToString("\n") { "%-20s %5d  %5.1f séries".format(it.first, it.second, it.second / round.toFloat()) } +
                "\ntout : ${paid.sumOf { it.second }} pièces, ${paid.sumOf { it.second } / round} séries\n"
        )
        assertTrue("le plus cher", paid.last().second <= 15 * round)
        assertTrue("le premier achat", paid.first().second <= round)
        // rien d'important n'est donné : un bolide ou un gros outil demande plusieurs séries
        assertTrue(VROUM_VEHICLE_PRICE.values.count { it > 2 * round } >= 5)
        assertTrue("tout le catalogue", paid.sumOf { it.second } < 100 * round)
    }

    @Test
    fun both_old_purses_add_up() {
        assertEquals(950, Rewards.openingPurse(vroum = 640, garden = 310, vroumStars = 9))
        assertEquals(100, Rewards.openingPurse(null, null, 0))               // nouvel enfant
        assertEquals(100 + 60 + 40, Rewards.openingPurse(null, 40, 3))       // jamais ouvert le garage
        assertEquals(0, Rewards.openingPurse(0, 0, 12))                      // tout dépensé : pas de second cadeau
    }

    @Test
    fun only_what_has_just_become_possible_is_offered() {
        val shop = listOf(Rewards.Item("a", 60), Rewards.Item("b", 150), Rewards.Item("c", 250), Rewards.Item("d", 1000))
        assertEquals("c", Rewards.justWithinReach(shop, 100, 260)?.id)       // le plus beau des deux
        assertEquals("b", Rewards.justWithinReach(shop, 100, 150)?.id)       // pile le compte
        assertNull(Rewards.justWithinReach(shop, 260, 440))                  // déjà possible avant : on n'insiste pas
        assertNull(Rewards.justWithinReach(emptyList(), 0, 5000))
    }

    @Test
    fun a_jelly_level_pays_most_the_first_time() {
        assertEquals(35 + 30, Rewards.jellyLevel(first = true, newStars = 3))
        assertEquals(15 + 10, Rewards.jellyLevel(first = false, newStars = 1))
        assertEquals(15, Rewards.jellyLevel(first = false, newStars = 0))    // refait pour le plaisir
        assertEquals(50, Rewards.jellyCalm(1_000_000))                       // le mode calme ne s'exploite pas
        assertEquals(0, Rewards.jellyCalm(0))
    }

    @Test
    fun a_broom_flight_pays_like_a_race_and_cannot_be_farmed() {
        assertEquals(0, Rewards.broom(10, 9, 0))                             // un faux départ
        for (b in bands) assertTrue("$b", Rewards.broom(99_999, 999, 99) < usualRound(b))
        assertTrue(Rewards.broom(600, 40, 3) > Rewards.broom(600, 40, 0))    // savoir répondre rapporte
    }
}
