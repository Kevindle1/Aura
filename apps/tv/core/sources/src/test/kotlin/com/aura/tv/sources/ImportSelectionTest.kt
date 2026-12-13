package com.aura.tv.sources

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CopyOnWriteArrayList

/** Façon OCTO+ : seules les catégories choisies sont téléchargées. */
class ImportSelectionTest {
    @get:Rule val tmp = TemporaryFolder()
    private var server: MockWebServer? = null
    @After fun tearDown() { server?.close() }

    private val asked = CopyOnWriteArrayList<String>()
    private fun body(text: String) = MockResponse.Builder().code(200).body(Buffer().writeUtf8(text)).build()

    private fun start() = Fixtures.server { r ->
        val q = r.url
        if (q.encodedPath != "/player_api.php") return@server null
        val action = q.queryParameter("action")
        asked += listOfNotNull(action, q.queryParameter("category_id")).joinToString(":")
        val cat = q.queryParameter("category_id")
        when (action) {
            null -> body(Fixtures.text("xtream_auth.json"))
            "get_live_categories" -> body("""[{"category_id":"1","category_name":"|FR| GÉNÉRAL"},{"category_id":"2","category_name":"|AR| NEWS"}]""")
            "get_vod_categories" -> body("""[{"category_id":10,"category_name":"FR | ACTION"},{"category_id":"11","category_name":"IT | DRAMMATICO"}]""")
            "get_series_categories" -> body("""[{"category_id":"20","category_name":"FR | SÉRIES"}]""")
            "get_live_streams" -> body(
                listOf("1" to "TF1", "1" to "France 2", "2" to "Al Jazeera").withIndex()
                    .filter { cat == null || it.value.first == cat }
                    .joinToString(",", "[", "]") { (i, v) -> """{"name":"${v.second}","stream_id":${i + 1},"category_id":"${v.first}"}""" },
            )
            "get_vod_streams" -> body(
                listOf("10" to "Dune", "11" to "Nottefonda").withIndex()
                    .filter { cat == null || it.value.first == cat }
                    .joinToString(",", "[", "]") { (i, v) -> """{"name":"${v.second}","stream_id":${i + 1},"category_id":"${v.first}"}""" },
            )
            "get_series" -> body("""[{"name":"Lupin","series_id":1,"category_id":"20"}]""")
            else -> null
        }
    }.also { server = it }

    @Test fun onlySelectedCategoriesAreDownloaded() = runTest {
        val s = start()
        val manager = SourceManager(tmp.root, TestVault(), listOf(XtreamConnector(SourceHttp())), backgroundScope, { Fixtures.NOW }, { "x" })
        manager.load()
        manager.add(SourceDraft(SourceType.XTREAM, "Serveur", s.url("/").toString(), "alice", "s3cret"))
        assertEquals(3, manager.sources.value.single().channelCount)

        val cats = manager.categories("x")!!
        assertEquals(5, cats.size)
        assertEquals(setOf("1", "2"), cats.filter { it.kind == GroupKind.LIVE }.map { it.id }.toSet())

        asked.clear()
        // Chaînes françaises seulement, films d'action, aucune série.
        manager.setSelection("x", ImportSelection(live = setOf("1"), movies = setOf("10"), series = emptySet()))
        val state = manager.sources.value.single()
        assertEquals(listOf("TF1", "France 2"), state.snapshot!!.channels.map { it.name })
        assertEquals(listOf("Dune"), state.snapshot!!.movies.map { it.title })
        assertEquals(0, state.seriesCount)
        assertTrue(asked.toString(), "get_live_streams:1" in asked && "get_vod_streams:10" in asked)
        assertFalse("rien d'autre n'est téléchargé : $asked", asked.any { it == "get_live_streams" || it == "get_vod_streams" || it.startsWith("get_series") })

        // Le choix est conservé au redémarrage.
        val reloaded = SourceManager(tmp.root, TestVault(), listOf(XtreamConnector(SourceHttp())), backgroundScope, { Fixtures.NOW }, { "y" })
        reloaded.load()
        assertEquals(setOf("1"), reloaded.sources.value.single().config.selection!!.live)

        // « Tout » : retour au catalogue complet.
        manager.setSelection("x", ImportSelection())
        assertEquals(null, manager.sources.value.single().config.selection)
        assertEquals(3, manager.sources.value.single().channelCount)
    }
}
