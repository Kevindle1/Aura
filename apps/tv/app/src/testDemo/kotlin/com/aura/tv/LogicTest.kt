package com.aura.tv

import androidx.media3.common.PlaybackException
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aura.tv.data.DemoCatalog
import com.aura.tv.model.InMemoryFavoritesRepository
import com.aura.tv.model.InMemoryProgressRepository
import com.aura.tv.model.MediaId
import com.aura.tv.model.WatchProgress
import com.aura.tv.ui.detail.nextEpisodeToWatch
import com.aura.tv.ui.player.PlaybackErrorMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LogicTest {
    private val catalog = DemoCatalog(InMemoryProgressRepository(), InMemoryFavoritesRepository(), clock = { FIXED_NOW })
    private val caminandes = catalog.series.first { it.id.value == "demo:series:caminandes" }
    private fun ep(n: Int) = MediaId("demo:series:caminandes:s1e$n")
    private fun p(n: Int, pos: Long, at: Long) = ep(n) to WatchProgress(ep(n), pos, 180_000, at)

    @Test fun nextEpisode_firstWhenNothingWatched() {
        assertEquals(ep(1), nextEpisodeToWatch(caminandes, emptyMap())!!.first.id)
    }

    @Test fun nextEpisode_resumesLatestStarted() {
        val map = mapOf(p(1, 90_000, 10), p(2, 100_000, 20))
        assertEquals(ep(2), nextEpisodeToWatch(caminandes, map)!!.first.id)
    }

    @Test fun nextEpisode_followsCompletedOne() {
        val map = mapOf(p(1, 179_000, 10))
        assertEquals(ep(2), nextEpisodeToWatch(caminandes, map)!!.first.id)
    }

    @Test fun errorMessageNeverLeaksStreamUrl() {
        val secretUrl = "http://provider.example:8080/movie/USER123/PASS456/42.mkv"
        val error = PlaybackException("Response code: 403 for $secretUrl", null, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
        val message = PlaybackErrorMessage.from(error)
        assertFalse(message.contains("PASS456"))
        assertFalse(message.contains("http"))
        assertTrue(message.contains("ERROR_CODE_IO_BAD_HTTP_STATUS"))
    }

    @Test fun demoChannelsAlwaysHaveAProgramOnAir() = runTest {
        val channels = catalog.channels()
        // Vrais noms et numéros Freebox (hors applications, mosaïques et bloc adulte).
        assertTrue(channels.size > 700)
        assertEquals("TF1", channels.first { it.number == 1 }.name)
        assertEquals("France 2", channels.first { it.number == 2 }.name)
        assertTrue(channels.none { it.number == 63 || it.number in 800..899 })
        channels.forEach { ch -> assertTrue(ch.name, ch.programs.any { it.isOnAir(FIXED_NOW) }) }
    }

    @Test fun homeHidesNothingButMarksDemo() = runTest {
        val home = catalog.home().first()
        assertTrue(home.isDemo)
        assertTrue(home.featured.isNotEmpty())
    }

    @Test fun searchIgnoresAccentsAndCase() = runTest {
        assertEquals(listOf("Sprite Fright"), catalog.search("SPRITE").map { it.title })
        assertTrue(catalog.search("comedie").isNotEmpty()) // « Comédie »
    }
}
