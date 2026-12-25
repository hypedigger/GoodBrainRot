package com.goodbrainrot.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePlacesTest {
    @Test
    fun everyTileHasItsPlaceAndTheScreenIsFull() {
        for (wide in listOf(false, true)) for (flat in listOf(false, true)) for (rest in 1..10) {
            val p = homePlaces(rest, wide, flat); val name = "$rest tuiles, couché=$wide, bas=$flat"
            assertEquals(name, rest + 1, p.size)
            for (a in p) assertTrue(name, a.x > -1e-4f && a.y > -1e-4f && a.x + a.w < 1.0001f && a.y + a.h < 1.0001f)
            for (i in p.indices) for (j in 0 until i) {
                val a = p[i]; val b = p[j]
                val ox = minOf(a.x + a.w, b.x + b.w) - maxOf(a.x, b.x); val oy = minOf(a.y + a.h, b.y + b.h) - maxOf(a.y, b.y)
                assertTrue("$name : $i et $j se chevauchent", ox < 1e-4f || oy < 1e-4f)
            }
            assertEquals(name, 1f, p.sumOf { (it.w * it.h).toDouble() }.toFloat(), 1e-3f)
        }
    }

    @Test
    fun theGamesTileIsTheBiggest() {
        for (wide in listOf(false, true)) for (rest in 3..8) {
            val p = homePlaces(rest, wide)
            assertTrue(p.drop(1).all { it.w * it.h < p[0].w * p[0].h })
        }
    }
}
