package com.goodbrainrot.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmCacheTest {
    @Test fun `random pitches never pile up`() {
        val c = PcmCache(1000)
        for (i in 0 until 500) { c.getOrPut("zen_$i") { ShortArray(90) }; assertTrue(c.samples <= 1000) }
        assertEquals(990, c.samples)
    }

    @Test fun `the same sound is built once`() {
        val c = PcmCache(1000)
        val a = c.getOrPut("do") { ShortArray(10) }
        assertSame(a, c.getOrPut("do") { error("built twice") })
        assertEquals(10, c.samples)
    }

    @Test fun `the least recently played sound leaves first`() {
        val c = PcmCache(300)
        for (k in listOf("a", "b", "c")) c.getOrPut(k) { ShortArray(100) }
        c["a"]                                      // rejoué : c'est « b » le plus ancien
        c.getOrPut("d") { ShortArray(100) }
        assertNotNull(c["a"]); assertNull(c["b"]); assertNotNull(c["c"]); assertNotNull(c["d"])
    }

    @Test fun `a sound longer than the cap is still played`() {
        val c = PcmCache(100)
        c.getOrPut("a") { ShortArray(50) }
        assertEquals(400, c.getOrPut("long") { ShortArray(400) }.size)
        assertNull(c["a"])
    }
}
