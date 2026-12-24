package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.MemoryStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Un achat s'écrit en UNE fois : l'appli arrêtée n'importe quand, l'enfant a ses pièces ou son objet, jamais ni l'un ni l'autre. */
class HousePurchaseTest {
    private val store = MemoryStore()
    private fun connect(s: MemoryStore?) = ChildData::class.java.getDeclaredField("store").apply { isAccessible = true }.set(ChildData, s)

    @Before fun open() { store.data["kid"] = hashMapOf("coins" to "1000"); connect(store); ChildData.open("kid") }
    @After fun close() { ChildData.forget("kid"); connect(null) }

    /** [buy] n'a droit qu'à une écriture ; après elle, la base contient le débit et l'objet. */
    private fun once(coins: Int, key: String, value: String, buy: () -> Boolean) {
        store.failAfter = 1
        assertTrue(buy())
        assertEquals("$coins", store.data["kid"]!!["coins"]); assertTrue(key, value in store.data["kid"]!![key]!!)
        store.failAfter = Int.MAX_VALUE
    }

    @Test fun `every purchase writes the price and the thing together`() {
        var left = 1000 - Piece.PIANO.price
        once(left, "house_owned", "PIANO:${Piece.PIANO.hue}") { House.buy(Piece.PIANO) }
        left -= 50; once(left, "vroum_owned", "v_trex") { Settings.buyVroum("v_trex", 50) }
        left -= 60; once(left, "bubbles_worlds", "candy") { Settings.buyBubbleWorld("candy", 60) }
        left -= 70; once(left, "garden_manual", "2") { Settings.buyGardenTool(5, electric = false, tier = 2, price = 70) }
        assertEquals(left, Settings.coins.intValue)
    }

    @Test fun `too few coins changes nothing, and a thing already there is not paid twice`() {
        Settings.spendCoins(990)
        assertFalse(House.buy(Piece.PIANO)); assertEquals(-1, House.hues()[Piece.PIANO.ordinal]); assertEquals("10", store.data["kid"]!!["coins"])
        assertTrue(House.buy(Piece.SOFA)); assertEquals(10, Settings.coins.intValue)
    }
}
