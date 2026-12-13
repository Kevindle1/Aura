package com.aura.tv.model

import org.junit.Assert.assertEquals
import org.junit.Test

class GuideTest {
    private val m = GuideWindow.MINUTE
    private val base = 1_000L * GuideWindow.SLOT // aligné sur une demi-heure
    private fun p(startMin: Int, endMin: Int) = Program("P$startMin", base + startMin * m, base + endMin * m, "", null)
    private val channel = Channel(MediaId("c"), 1, "C", "", null, (-1..5).map { p(it * 30, it * 30 + 30) })

    @Test
    fun `window starts on the current half hour and is bounded`() {
        val w = GuideWindow.around(base + 20 * m, 120, listOf(channel))
        assertEquals(base, w.startMillis)
        assertEquals(base - 30 * m, w.minStart)
        assertEquals(base + 60 * m, w.maxStart) // dernier programme : fin à +180 min
    }

    @Test
    fun `window follows focus to the right and left`() {
        val w = GuideWindow.around(base, 120, listOf(channel))
        assertEquals(w, w.follow(p(60, 90)))                        // déjà visible
        assertEquals(base + 30 * m, w.follow(p(120, 150)).startMillis) // hors écran à droite
        val right = w.follow(p(150, 180))
        assertEquals(base + 60 * m, right.startMillis)               // borné par maxStart
        assertEquals(base - 30 * m, w.follow(p(-30, 0)).startMillis) // à gauche
        assertEquals(base + 30 * m, w.follow(p(100, 130)).startMillis) // coupé au bord droit
    }

    @Test
    fun `program at a given time`() {
        assertEquals("P60", channel.programAt(base + 75 * m)?.title)
    }
}
