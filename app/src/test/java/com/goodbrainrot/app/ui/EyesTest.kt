package com.goodbrainrot.app.ui

import com.goodbrainrot.app.ui.Eyes.Eye
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Quelle caméra ouvrir (0 devant, 1 derrière, 2 branchée : les nombres d'Android). */
class EyesTest {
    @Test fun a_phone_opens_the_right_side() { val l = listOf(Eye("0", 1), Eye("1", 0), Eye("2", 1)); assertEquals("0", Eyes.pick(l, false)); assertEquals("1", Eyes.pick(l, true)) }
    @Test fun a_depth_camera_comes_last() { assertEquals("3", Eyes.pick(listOf(Eye("0", 1, false), Eye("3", 1)), false)); assertEquals("0", Eyes.pick(listOf(Eye("0", 1, false)), false)) }
    @Test fun a_plugged_or_silent_camera_will_do() { assertEquals("5", Eyes.pick(listOf(Eye("1", 0), Eye("5", 2)), false)); assertEquals("7", Eyes.pick(listOf(Eye("7", null)), false)); assertEquals("7", Eyes.pick(listOf(Eye("7", null)), true)) }
    @Test fun never_the_other_side() { assertNull(Eyes.pick(listOf(Eye("1", 0)), false)); assertNull(Eyes.pick(listOf(Eye("0", 1)), true)); assertNull(Eyes.pick(emptyList(), false)) }
}
