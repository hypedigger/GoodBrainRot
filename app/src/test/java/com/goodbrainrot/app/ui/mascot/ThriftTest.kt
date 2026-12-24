package com.goodbrainrot.app.ui.mascot

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ThriftTest {
    @Before @After fun reset() { Thrift.level = 0 }

    @Test fun `a phone that keeps up is never touched, even with a hiccup now and then`() {
        val t = Thrift()
        for (k in 0 until 6000) t.tick(if (k % 200 == 0) 0.15f else 1f / 60f, false)
        for (k in 0 until 3000) t.tick(1f / 30f, true)
        assertEquals(0, Thrift.level)
    }
    @Test fun `a phone that struggles draws less, step by step, and stops as soon as it keeps up`() {
        val t = Thrift(); val at = ArrayList<Int>()
        // le temps d'une image suit le nombre de points : 40 ms à pleine finesse
        for (k in 0 until 3000) if (t.tick(maxOf(1f / 60f, 0.040f * Thrift.scale * Thrift.scale), false)) at.add(k)
        assertEquals("$at", 2, Thrift.level); assertTrue("$at", at.first() > 100)
    }
}
