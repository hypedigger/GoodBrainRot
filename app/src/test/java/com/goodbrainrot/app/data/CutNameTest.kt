package com.goodbrainrot.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Un prénom trop long est raccourci entre deux signes, jamais au milieu d'un emoji. */
class CutNameTest {
    @Test
    fun a_short_name_is_left_alone() {
        assertEquals("Zoé", cutName("Zoé", 16)); assertEquals("", cutName("", 16))
        assertEquals("abcdefghijklmnop", cutName("abcdefghijklmnop", 16))
    }

    @Test
    fun a_long_name_stops_at_the_limit() = assertEquals("abcdefghijklmnop", cutName("abcdefghijklmnopqrst", 16))

    @Test
    fun an_emoji_across_the_limit_is_dropped_whole() {
        assertEquals("abcdefghijklmno", cutName("abcdefghijklmno\uD83E\uDD84", 16))
        assertEquals("abcdefghijklmn\uD83E\uDD84", cutName("abcdefghijklmn\uD83E\uDD84z", 16))
        for (n in 0..20) assertFalse("$n", cutName("a".repeat(n) + "\uD83E\uDD84".repeat(10), 16).last().isHighSurrogate())
    }

    @Test
    fun an_accent_stays_with_its_letter() = assertEquals("abcdefghijklmno", cutName("abcdefghijklmnoe\u0301", 16))
}
