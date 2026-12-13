package com.aura.tv.sources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

/** Gros guides (abonnements à des milliers de chaînes) : mémoire bornée, durée bornée, avancement visible. */
class GuideLimitsTest {

    private fun guideXml(channels: Int, perChannel: Int, fromMillis: Long): String = buildString {
        append("<tv>")
        val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(java.time.ZoneOffset.UTC)
        for (c in 0 until channels) {
            for (p in 0 until perChannel) {
                val start = fromMillis + p * 3_600_000L
                append("<programme channel=\"c$c\" start=\"${fmt.format(java.time.Instant.ofEpochMilli(start))} +0000\" ")
                append("stop=\"${fmt.format(java.time.Instant.ofEpochMilli(start + 3_600_000L))} +0000\">")
                append("<title>Programme $p</title><desc>${"x".repeat(1000)}</desc></programme>")
            }
        }
        append("</tv>")
    }

    @Test fun limitsShrinkWithSubscriptionSize() {
        val small = GuideLimits.forChannels(100)
        val huge = GuideLimits.forChannels(20_000)
        assertEquals(72 * 3_600_000L, small.futureMs)
        assertTrue(huge.futureMs <= 12 * 3_600_000L)
        assertTrue(huge.maxDescription < small.maxDescription)
    }

    @Test fun programmeBudgetAndDescriptionCapAreApplied() {
        val now = 1_800_000_000_000L
        val xml = guideXml(channels = 50, perChannel = 10, fromMillis = now)
        val limits = GuideLimits(0, 24 * 3_600_000L, maxPrograms = 120, maxDescription = 200)
        val guide = limits.parse(xml.reader(), now) { _, _ -> true }
        assertEquals(120, guide.programs.values.sumOf { it.size })
        assertTrue(guide.programs.values.flatten().all { it.description.length <= 200 })
    }

    @Test fun guideStreamReportsMegabytesAndStopsAtDeadline() {
        val data = ByteArray(5 * 1024 * 1024)
        val reports = mutableListOf<String>()
        GuideStream(ByteArrayInputStream(data), { reports += it }).use { it.readBytes() }
        assertTrue(reports.toString(), reports.contains("Guide des programmes : 4 Mo"))

        var t = 0L
        val slow = GuideStream(ByteArrayInputStream(data), {}, maxMillis = 1_000, clock = { t })
        val buf = ByteArray(64 * 1024)
        try {
            slow.read(buf)
            t = 5_000
            slow.read(buf)
            fail("le guide aurait dû être interrompu")
        } catch (_: IOException) {
        }
    }

    @Test fun guideErrorsAndMemoryExhaustionGiveAnEmptyGuide() {
        assertTrue(guideOrEmpty<Int> { throw IOException("coupure") }.isEmpty())
        assertTrue(guideOrEmpty<Int> { throw OutOfMemoryError() }.isEmpty())
    }
}
