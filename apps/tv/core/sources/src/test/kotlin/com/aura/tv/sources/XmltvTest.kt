package com.aura.tv.sources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class XmltvTest {
    private val from = Fixtures.NOW - SourceConnector.EPG_PAST_MS
    private val to = Fixtures.NOW + SourceConnector.EPG_FUTURE_MS

    @Test fun parsesProgrammesEntitiesCdataAndWindow() {
        val guide = Xmltv.parse(Fixtures.text("guide.xml").reader(), from, to)
        assertEquals(listOf("TF1"), guide.channelNames["TF1.fr"])
        assertEquals(listOf("France 2"), guide.channelNames["F2"])
        val tf1 = guide.programs.getValue("TF1.fr")
        assertEquals(2, tf1.size)
        assertEquals("Journal & météo", tf1[0].title)
        assertEquals("Les <infos> du soir", tf1[0].description)
        assertEquals("http://img/jt.jpg", tf1[0].icon)
        assertEquals("Épisode étonnant", tf1[1].description)
        // 20:00 +01:00 = 19:00 UTC
        assertEquals(Xmltv.parseTime("20261212190000 +0000"), tf1[0].startMillis)
        // Programme du 1er décembre : hors fenêtre.
        assertEquals(listOf("Magazine"), guide.programs.getValue("F2").map { it.title })
    }

    @Test fun keepsOnlyWantedChannels() {
        val guide = Xmltv.parse(Fixtures.text("guide.xml").reader(), from, to) { id, names -> id == "F2" || "TF1" in names }
        assertEquals(setOf("TF1.fr", "F2"), guide.programs.keys)
    }

    @Test fun parsesTimes() {
        assertEquals(Xmltv.parseTime("20261212190000 +0000"), Xmltv.parseTime("20261212200000 +0100"))
        assertEquals(Xmltv.parseTime("20261212190000 +0000"), Xmltv.parseTime("20261212190000"))
        assertEquals(Xmltv.parseTime("20261212190000 +0000"), Xmltv.parseTime("20261212140000 -0500"))
        assertNull(Xmltv.parseTime("n/a"))
    }

    @Test fun gunzipsByMagicBytes() {
        val bytes = ByteArrayOutputStream().also { GZIPOutputStream(it).use { gz -> gz.write(Fixtures.text("guide.xml").toByteArray()) } }.toByteArray()
        val text = SourceHttp.maybeGunzip(bytes.inputStream()).bufferedReader().readText()
        assertTrue(text.contains("<tv"))
        assertEquals("plain", SourceHttp.maybeGunzip("plain".byteInputStream()).bufferedReader().readText())
    }
}
