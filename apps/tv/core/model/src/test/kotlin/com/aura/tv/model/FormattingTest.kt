package com.aura.tv.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingTest {
    @Test fun duration() {
        assertEquals("52 min", Formatting.duration(52))
        assertEquals("2 h", Formatting.duration(120))
        assertEquals("2 h 46", Formatting.duration(166))
        assertEquals("1 h 05", Formatting.duration(65))
        assertEquals("", Formatting.duration(0))
    }

    @Test fun remaining() {
        assertEquals("Moins d'une minute", Formatting.remaining(30_000))
        assertEquals("8 min restantes", Formatting.remaining(8 * 60_000L + 10_000))
        assertEquals("1 h 12 restantes", Formatting.remaining(72 * 60_000L))
    }

    @Test fun clock() {
        assertEquals("0:00", Formatting.clock(-5))
        assertEquals("12:34", Formatting.clock(754_000))
        assertEquals("1:12:34", Formatting.clock(4_354_000))
    }

    @Test fun years() {
        assertEquals("2013 – 2016", Formatting.years(2013, 2016))
        assertEquals("2016", Formatting.years(2016, 2016))
        assertEquals("2024 –", Formatting.years(2024, null))
    }
}
