package com.aura.tv.model

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class ChannelPlanTest {
    private val plan = ChannelPlan.free()

    @Test
    fun `free plan has official TNT numbers`() {
        assertEquals("TF1", plan.entry(1)?.name)
        assertEquals("France 2", plan.entry(2)?.name)
        assertEquals("France 4", plan.entry(4)?.name)
        assertEquals("BFM TV", plan.entry(13)?.name)
        assertEquals("franceinfo", plan.entry(16)?.name)
        assertEquals("RMC Life", plan.entry(25)?.name)
        assertEquals("Paris Première", plan.entry(28)?.name)
        assertTrue(plan.source.contains("8 décembre 2026"))
    }

    @Test
    fun `apps map to platforms and adult block is excluded`() {
        assertEquals(Platform.NETFLIX, plan.entry(63)?.platform)
        assertEquals(ChannelPlanEntry.Kind.App, plan.entry(64)?.kind)
        assertEquals(Platform.PRIME_VIDEO, plan.entry(64)?.platform)
        assertEquals(ChannelPlanEntry.Kind.Mosaic, plan.entry(200)?.kind)
        assertTrue(plan.entries.none { it.number in 800..899 })
        assertTrue(plan.entries.size > 700)
    }

    @Test
    fun `universes start at round numbers`() {
        val starts = plan.universes.associate { it.label to it.firstNumber }
        assertEquals(1, starts["TNT"])
        assertEquals(100, starts["Cinéma / Séries"])
        assertEquals(200, starts["Sport"])
        assertEquals(600, starts["Informations"])
    }

    @Test
    fun `source names are matched despite decorations`() {
        assertEquals(1, plan.match("TF1")?.number)
        assertEquals(1, plan.match("FR | TF1 HD")?.number)
        assertEquals(16, plan.match("France Info")?.number)
        assertEquals(42, plan.match("FR: CANAL+ Sport 360")?.number)
        assertEquals(13, plan.match("bfm tv")?.number)
        assertEquals(34, plan.match("HBO Max")?.number)
        assertNull(plan.match("Chaîne inconnue 42"))
    }

    @Test
    fun `number input accumulates up to four digits`() {
        var input = ChannelNumberInput().push(0).push(6).push(3)
        assertEquals(63, input.number)
        input = input.push(1).push(2)
        assertEquals(6312, input.number)
        assertEquals(5, input.push(5).number)
        assertNull(ChannelNumberInput().push(0).number)
    }

    @Test
    fun `zapping wraps around and closest channel is found`() {
        fun ch(n: Int) = Channel(MediaId("c$n"), n, "C$n", "", null, emptyList())
        val channels = listOf(ch(1), ch(2), ch(5), ch(200))
        assertEquals(2, channels.zap(MediaId("c1"), 1)?.number)
        assertEquals(200, channels.zap(MediaId("c1"), -1)?.number)
        assertEquals(1, channels.zap(MediaId("c200"), 1)?.number)
        assertEquals(5, channels.closestTo(3)?.number)
        assertEquals(200, channels.closestTo(999)?.number)
    }

    @Test
    fun `typed numbers open platforms, universes or channels`() {
        val channels = plan.entries.filter { it.kind == ChannelPlanEntry.Kind.Channel }
            .map { Channel(MediaId("c${it.number}"), it.number, it.name, it.universe, null, emptyList()) }
        assertEquals(NumberTarget.OpenPlatform(Platform.NETFLIX), plan.resolve(63, channels))
        val sport = plan.resolve(200, channels) as NumberTarget.Universe
        assertEquals("Sport", sport.label)
        assertEquals(201, sport.firstChannel?.number)
        assertEquals("France 2", (plan.resolve(2, channels) as NumberTarget.Tune).channel.name)
        assertEquals("Netflix", plan.preview(63, channels))
        assertEquals(NumberTarget.OpenGuide, plan.resolve(26, channels))
    }
}
