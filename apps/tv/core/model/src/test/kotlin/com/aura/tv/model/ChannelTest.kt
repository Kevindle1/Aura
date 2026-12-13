package com.aura.tv.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChannelTest {
    private val a = Program("A", 0, 100, "", null)
    private val b = Program("B", 100, 200, "", null)
    private val ch = Channel(MediaId("c"), 1, "Chaîne", "Cat", null, listOf(b, a))

    @Test fun currentAndNext() {
        assertEquals("A", ch.currentProgram(50)?.title)
        assertEquals("B", ch.nextProgram(50)?.title)
        assertNull(ch.nextProgram(150))
    }
}
