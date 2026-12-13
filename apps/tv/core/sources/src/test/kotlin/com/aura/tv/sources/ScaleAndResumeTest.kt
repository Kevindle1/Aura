package com.aura.tv.sources

import com.aura.tv.model.ChannelPlan
import com.aura.tv.model.HomeTile
import com.aura.tv.model.InMemoryFavoritesRepository
import com.aura.tv.model.WatchProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.system.measureTimeMillis

class ScaleAndResumeTest {
    @get:Rule val tmp = TemporaryFolder()
    private var server: MockWebServer? = null
    @After fun tearDown() { server?.close() }

    private fun body(text: String) = MockResponse.Builder().code(200).body(Buffer().writeUtf8(text)).build()

    private fun xtream(vod: Int, live: Int, series: Int) = Fixtures.server { r ->
        val q = r.url
        if (q.queryParameter("password") != "s3cret") return@server body("""{"user_info":{"auth":0}}""")
        when (q.encodedPath) {
            "/player_api.php" -> when (q.queryParameter("action")) {
                null -> body(Fixtures.text("xtream_auth.json"))
                "get_live_categories", "get_vod_categories", "get_series_categories" ->
                    body("""[{"category_id":"1","category_name":"FR | GÉNÉRAL"},{"category_id":"2","category_name":"XXX | ADULTES"}]""")
                "get_live_streams" -> body(array(live) { i -> """{"num":$i,"name":"Chaîne $i","stream_id":$i,"stream_icon":"http://img/l$i.png","epg_channel_id":"c$i","category_id":"${if (i % 50 == 0) 2 else 1}"}""" })
                "get_vod_streams" -> body(array(vod) { i -> """{"num":$i,"name":"Film numéro $i (20${i % 25 + 10})","stream_id":$i,"stream_icon":"http://img/p$i.jpg","rating":"7","added":"${1_700_000_000 + i}","category_id":"${if (i % 100 == 0) 2 else 1}","container_extension":"mkv"}""" })
                "get_series" -> body(array(series) { i -> """{"num":$i,"name":"Série $i","series_id":$i,"cover":"http://img/s$i.jpg","plot":"Résumé de la série $i.","genre":"Drame","releaseDate":"2020-01-01","category_id":"1"}""" })
                "get_series_info" -> body(Fixtures.text("xtream_series_info.json"))
                else -> null
            }
            "/xmltv.php" -> body("<tv></tv>")
            else -> null
        }
    }.also { server = it }

    private fun array(n: Int, item: (Int) -> String) = buildString(n * 200) {
        append('[')
        for (i in 1..n) { if (i > 1) append(','); append(item(i)) }
        append(']')
    }

    /**
     * 100 000 films + 20 000 chaînes + 10 000 séries, avec 256 Mo de mémoire (build.gradle.kts) :
     * lecture, cache chiffré, relecture, catalogue, recherche.
     */
    @Test fun hundredThousandTitlesWithBoundedMemory() = runTest(timeout = kotlin.time.Duration.parse("5m")) {
        val s = xtream(vod = 100_000, live = 20_000, series = 10_000)
        val manager = SourceManager(tmp.root, TestVault(), listOf(XtreamConnector(SourceHttp())), backgroundScope, { Fixtures.NOW }, { "big" })
        manager.load()
        var added: SourceState? = null
        val tAdd = measureTimeMillis { added = manager.add(SourceDraft(SourceType.XTREAM, "Gros", s.url("/").toString(), "alice", "s3cret")) }
        assertEquals(100_000, added!!.movieCount)
        assertEquals(20_000, added!!.channelCount)
        val cacheMb = tmp.root.resolve("cache/big.bin").length() / 1_048_576.0

        val reloaded = SourceManager(tmp.root, TestVault(), listOf(XtreamConnector(SourceHttp())), backgroundScope, { Fixtures.NOW }, { "x" })
        val tLoad = measureTimeMillis { reloaded.load() }
        assertEquals(100_000, reloaded.sources.value.single().movieCount)

        val catalog = SourcesCatalog(reloaded, FileProgressRepository(tmp.root.resolve("p.json")), InMemoryFavoritesRepository(), ChannelPlan.free(),
            parental = Parental(tmp.root.resolve("parental.json")))
        val tIndex = measureTimeMillis { assertEquals(99_000, catalog.movies().size) } // 1 % adulte masqué
        val tSearch = measureTimeMillis { assertEquals("Film numéro 4242", catalog.search("numero 4242").first().title) }
        val tHome = measureTimeMillis { assertTrue(catalog.home().first().sections.isNotEmpty()) }
        assertEquals(19_600, catalog.channels().size)

        val rt = Runtime.getRuntime()
        System.gc()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / 1_048_576
        println("CHARGE 100k : ajout ${tAdd} ms · cache ${"%.1f".format(cacheMb)} Mo · relecture ${tLoad} ms · index ${tIndex} ms · recherche ${tSearch} ms · accueil ${tHome} ms · mémoire utilisée ${usedMb} Mo / ${rt.maxMemory() / 1_048_576} Mo")
        assertTrue("recherche trop lente : $tSearch ms", tSearch < 1_000)
    }

    /** Identifiant de catégorie sous toutes les formes vues sur de gros serveurs. */
    private fun messyCat(i: Int): String = when (i % 6) {
        0 -> "\"category_id\":1"            // nombre
        1 -> "\"category_id\":\"1\""      // texte
        2 -> "\"category_id\":\"\""       // vide
        3 -> "\"category_id\":null"         // nul
        4 -> "\"category_ids\":[1]"         // tableau seulement
        else -> "\"category_id\":\"999\"" // catégorie inconnue
    }

    private fun messyXtream(vod: Int, live: Int, series: Int) = Fixtures.server { r ->
        val q = r.url
        when (q.encodedPath) {
            "/player_api.php" -> when (q.queryParameter("action")) {
                null -> body(Fixtures.text("xtream_auth.json"))
                "get_live_categories" -> body("""[{"category_id":1,"category_name":"FR | GÉNÉRAL"}]""")
                "get_vod_categories" -> body("""[{"category_id":"1","category_name":"FR | FILMS"}]""")
                // Catégories des séries en erreur : l'import continue.
                "get_series_categories" -> MockResponse.Builder().code(500).build()
                "get_live_streams" -> body(array(live) { i -> """{"name":"Chaîne $i","stream_id":$i,"stream_icon":"http://img/l$i.png",${messyCat(i)}}""" })
                "get_vod_streams" -> body(array(vod) { i -> """{"name":"Film $i (20${i % 25 + 10})","stream_id":$i,"stream_icon":"http://img/p$i.jpg","added":"${1_700_000_000 + i}",${messyCat(i)},"container_extension":"mkv"}""" })
                "get_series" -> body(array(series) { i -> """{"name":"Série $i","series_id":$i,"cover":"http://img/s$i.jpg",${messyCat(i)}}""" })
                else -> null
            }
            "/xmltv.php" -> body("<tv></tv>")
            else -> null
        }
    }.also { server = it }

    /**
     * Abonnement réel signalé sur la Philips (12 064 chaînes, 106 897 films, 24 420 séries) : catégories
     * aux formats variés, une liste de catégories en erreur, et tous les écrans qui demandent le
     * catalogue en même temps. Rien ne doit rester vide.
     */
    @Test fun realSizeSubscriptionWithMessyCategoriesIsNeverEmpty() = runTest(timeout = kotlin.time.Duration.parse("5m")) {
        val s = messyXtream(vod = 106_897, live = 12_064, series = 24_420)
        val manager = SourceManager(tmp.root, TestVault(), listOf(XtreamConnector(SourceHttp())), backgroundScope, { Fixtures.NOW }, { "real" })
        manager.load()
        val added = manager.add(SourceDraft(SourceType.XTREAM, "Abonnement", s.url("/").toString(), "alice", "s3cret"))
        assertEquals(106_897, added.movieCount)
        assertTrue(added.snapshot!!.notes.single().contains("séries"))

        val catalog = SourcesCatalog(manager, FileProgressRepository(tmp.root.resolve("p.json")), InMemoryFavoritesRepository(), ChannelPlan.free(),
            parental = Parental(tmp.root.resolve("parental.json")))
        val t = measureTimeMillis {
            kotlinx.coroutines.coroutineScope {
                val movies = async(kotlinx.coroutines.Dispatchers.Default) { catalog.movies() }
                val channels = async(kotlinx.coroutines.Dispatchers.Default) { catalog.channels() }
                val groups = async(kotlinx.coroutines.Dispatchers.Default) { catalog.groups() }
                val home = async(kotlinx.coroutines.Dispatchers.Default) { catalog.home().first() }
                assertTrue(movies.await().size > 100_000)
                assertEquals(12_064, channels.await().size)
                val g = groups.await()
                assertTrue("catégories connues", g.any { it.raw == "FR | FILMS" } && g.any { it.raw == "FR | GÉNÉRAL" })
                assertTrue("titres sans catégorie rangés dans « Autres »", g.any { it.raw == OTHER && it.kind == GroupKind.SERIES })
                assertTrue(home.await().sections.isNotEmpty())
            }
        }
        assertTrue(catalog.indexState.value is SourcesCatalog.IndexState.Ready)
        val rt = Runtime.getRuntime(); System.gc()
        println("CHARGE réelle : 4 écrans en parallèle ${t} ms · mémoire ${(rt.totalMemory() - rt.freeMemory()) / 1_048_576} Mo / ${rt.maxMemory() / 1_048_576} Mo")
    }

    @Test fun episodeResumeSurvivesRestart() = runTest {
        val s = xtream(vod = 1, live = 1, series = 1)
        val progressFile = tmp.root.resolve("progress.json")
        val m1 = SourceManager(tmp.root, TestVault(), listOf(XtreamConnector(SourceHttp())), backgroundScope, { Fixtures.NOW }, { "x1" })
        m1.load()
        m1.add(SourceDraft(SourceType.XTREAM, "IPTV", s.url("/").toString(), "alice", "s3cret"))
        val c1 = SourcesCatalog(m1, FileProgressRepository(progressFile), InMemoryFavoritesRepository(), null)
        val serie = c1.seriesById(c1.series().single().id)!!
        val ep = serie.seasons[0].episodes[1]
        FileProgressRepository(progressFile).save(WatchProgress(ep.id, 5 * 60_000, 50 * 60_000, Fixtures.NOW))

        // Redémarrage : nouveaux objets, épisodes non chargés.
        val m2 = SourceManager(tmp.root, TestVault(), listOf(XtreamConnector(SourceHttp())), backgroundScope, { Fixtures.NOW }, { "x2" })
        m2.load()
        val c2 = SourcesCatalog(m2, FileProgressRepository(progressFile), InMemoryFavoritesRepository(), null, scope = backgroundScope)
        assertEquals(ep.title, c2.episode(ep.id)?.title)
        val c3 = SourcesCatalog(m2, FileProgressRepository(progressFile), InMemoryFavoritesRepository(), null, scope = backgroundScope)
        val resume = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { withTimeout(10_000) {
            c3.home().first { home -> home.sections.any { sec -> sec.tiles.any { it is HomeTile.Resume } } }
        } }.sections.flatMap { it.tiles }.filterIsInstance<HomeTile.Resume>().single()
        assertEquals(ep.id, resume.episode?.id)
        assertEquals(serie.id, resume.item.id)
    }
}
