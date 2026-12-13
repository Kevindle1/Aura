package com.aura.tv.sources

import com.aura.tv.model.ChannelPlan
import com.aura.tv.model.InMemoryFavoritesRepository
import com.aura.tv.model.InMemoryProgressRepository
import com.aura.tv.model.MediaId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagerAndCatalogTest {
    @get:Rule val tmp = TemporaryFolder()
    private var server: MockWebServer? = null
    @After fun tearDown() { server?.close() }

    private fun playlistServer() = Fixtures.server { r ->
        when (r.url.encodedPath) {
            "/get.php" -> if (r.url.queryParameter("password") == "topsecret")
                Fixtures.ok(Fixtures.text("playlist.m3u").replace("EPG_URL", server!!.url("/guide.xml").toString())) else Fixtures.status(401)
            "/guide.xml" -> Fixtures.ok(Fixtures.text("guide.xml"))
            else -> null
        }
    }.also { server = it }

    private fun kotlinx.coroutines.test.TestScope.manager(ids: Iterator<String> = listOf("aaa", "bbb").iterator()) =
        SourceManager(tmp.root, TestVault(), listOf(M3uConnector(SourceHttp())), backgroundScope, { Fixtures.NOW }, { ids.next() })

    @Test fun addPersistsWithoutPlaintextSecretsAndReloads() = runTest {
        val s = playlistServer()
        val url = s.url("/get.php?username=bob&password=topsecret").toString()
        val m = manager()
        m.load()
        val added = m.add(SourceDraft(SourceType.M3U, "Salon", url))
        assertEquals(3, added.channelCount)
        assertEquals(1, added.movieCount)
        assertEquals(1, added.seriesCount)

        // Aucun fichier ne contient le mot de passe en clair.
        tmp.root.walk().filter { it.isFile }.forEach { f ->
            assertFalse("secret en clair dans ${f.name}", String(f.readBytes()).contains("topsecret"))
        }
        assertTrue(String(tmp.root.resolve("sources.json").readBytes()).contains("Salon"))

        // Relecture depuis le disque (redémarrage de l'app).
        val again = manager()
        again.load()
        val state = again.sources.value.single()
        assertEquals("Salon", state.config.name)
        assertEquals(3, state.channelCount)
        assertEquals(url, again.streamUrl("aaa", url))

        again.remove("aaa")
        assertTrue(again.sources.value.isEmpty())
        assertFalse(tmp.root.resolve("secrets/aaa.bin").exists())
        assertFalse(tmp.root.resolve("cache/aaa.bin").exists())
    }

    @Test fun failedAddSavesNothingAndSyncReportsErrors() = runTest {
        val s = playlistServer()
        val m = manager()
        m.load()
        try {
            m.add(SourceDraft(SourceType.M3U, "Salon", s.url("/get.php?password=faux").toString()))
        } catch (e: SourceException) {
            assertEquals(SourceException.Kind.UNAUTHORIZED, e.kind)
        }
        assertTrue(m.sources.value.isEmpty())
        assertFalse(tmp.root.resolve("sources.json").exists())

        m.add(SourceDraft(SourceType.M3U, "Salon", s.url("/get.php?password=topsecret").toString()))
        s.close()
        m.sync("bbb")
        val st = m.sources.value.single()
        assertEquals(SourceState.Status.ERROR, st.status)
        assertNotNull("le dernier catalogue reste disponible", st.snapshot)
    }

    @Test fun catalogNumbersChannelsWithFreePlanAndPlaysThroughSource() = runTest {
        val s = playlistServer()
        val m = manager()
        m.load()
        val added = m.add(SourceDraft(SourceType.M3U, "Salon", s.url("/get.php?password=topsecret").toString()))
        assertEquals("le guide n'est pas attendu pour enregistrer la source", 0, added.guideCount)
        assertEquals(3, added.channelCount)
        // Le guide arrive ensuite, en arrière-plan.
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            kotlinx.coroutines.withTimeout(10_000) {
                m.sources.first { l -> l.singleOrNull()?.let { it.guideCount > 0 && it.status == SourceState.Status.READY } == true }
            }
        }
        val catalog = SourcesCatalog(m, InMemoryProgressRepository(), InMemoryFavoritesRepository(), ChannelPlan.free())

        val channels = catalog.channels()
        assertEquals(listOf(1 to "TF1", 2 to "France 2", 1000 to "Ma Chaîne Locale"), channels.map { it.number to it.name })
        assertEquals(2, channels[0].programs.size)
        assertTrue(channels.all { it.id.value.startsWith("s:aaa:c:") })
        assertFalse("identifiant opaque", channels[0].id.value.contains("stream.example"))

        val movie = catalog.movies().single()
        assertEquals("http://stream.example/movie/u/p/10.mkv", catalog.playbackUri(movie.id))
        val series = catalog.seriesById(catalog.series().single().id)!!
        assertEquals(listOf(1, 2), series.seasons.map { it.number })
        val ep = series.seasons[0].episodes[1]
        assertEquals(ep, catalog.episode(ep.id))
        assertEquals("http://stream.example/series/u/p/101.mp4", catalog.playbackUri(ep.id))
        assertEquals(listOf("Dune"), catalog.search("dune").map { it.title })

        val home = catalog.home().first()
        assertFalse(home.isDemo)
        assertTrue(home.sections.any { it.title == "En direct" })
        // Identifiants stables d'une lecture à l'autre.
        assertEquals(CatalogIndex.mediaId("aaa", "m", "k"), CatalogIndex.mediaId("aaa", "m", "k"))
        assertFalse(CatalogIndex.mediaId("aaa", "m", "k") == MediaId("x"))
    }

    @Test fun duplicateChannelGetsNextFreeNumber() {
        val snap = SourceSnapshot("src", 0, channels = listOf(
            SChannel("1", "FR | TF1 FHD", locator = "a"), SChannel("2", "TF1 HD", locator = "b"), SChannel("3", "Inconnue", locator = "c"),
        ))
        val index = CatalogIndex.build(listOf(snap), ChannelPlan.free())
        assertEquals(listOf(1, 1000, 1001), index.channels.map { it.number })
        assertEquals(ChannelPlan.free().entry(1)!!.universe, index.channels[0].category)
    }
}
