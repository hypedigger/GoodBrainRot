package com.goodbrainrot.app.ui.bubbles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les mondes des Bulles : ce qui est ouvert, ce que l'album offre, et le décor de chaque niveau. */
class BubblesWorldsTest {
    private val keys = { l: List<BubbleWorldDef> -> l.map { it.key } }

    @Test
    fun the_three_first_sceneries_stay_free() {
        assertEquals(listOf("lagoon", "sunset", "polar"), keys(BUBBLE_WORLDS.filter { it.open(emptySet()) }))
        assertEquals(BUBBLE_WORLDS.size, BubblesWorld.SCENES)
        assertEquals(BUBBLE_WORLDS.indices.toList(), BUBBLE_WORLDS.map { it.scene })
    }

    @Test
    fun the_album_gives_a_world_once_it_has_enough_stickers() {
        assertTrue(worldsGivenByAlbum(emptySet(), 19).isEmpty())
        assertEquals(listOf("candy"), keys(worldsGivenByAlbum(emptySet(), 20)))
        assertEquals(listOf("candy", "space"), keys(worldsGivenByAlbum(emptySet(), 45)))
        assertEquals(listOf("space"), keys(worldsGivenByAlbum(setOf("candy"), 45)))
    }

    @Test
    fun without_a_choice_each_level_keeps_its_own_scenery() {
        assertEquals(listOf(0, 1, 2), (0..2).map { sceneFor(null, it) })
        for (w in BUBBLE_WORLDS) assertEquals(listOf(w.scene, w.scene, w.scene), (0..2).map { sceneFor(w, it) })
    }
}
