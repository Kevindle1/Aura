package com.aura.tv

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aura.tv.ui.settings.AddSourceScreen
import com.aura.tv.ui.shell.ShellScreen
import com.aura.tv.ui.shell.ShellTab
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.assertTextContains
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Ajout de vraies sources depuis l'interface, contre un serveur local de test (MockWebServer) :
 * playlist M3U + guide XMLTV, serveur Xtream Codes. Captures 19 à 24.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = TV_QUALIFIERS)
class SourcesUiTest {
    @get:Rule val compose = createComposeRule()
    private val nav = RecordingNavigator()
    private lateinit var server: MockWebServer

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).build()

    @Before fun startServer() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.url
                return when (url.encodedPath) {
                    "/get.php" -> if (url.queryParameter("password") == "s3cret") ok(playlist()) else MockResponse.Builder().code(401).build()
                    "/guide.xml" -> ok(GUIDE)
                    "/player_api.php" -> if (url.queryParameter("password") != "s3cret") ok("""{"user_info":{"auth":0}}""")
                        else xtream(url.queryParameter("action"), url.queryParameter("category_id"))
                    else -> MockResponse.Builder().code(404).build()
                }
            }
        }
        server.start()
    }

    @After fun stopServer() = server.close()

    /** Petit serveur Xtream : 3 pays de chaînes, 2 catégories de films, 1 de séries. */
    private fun xtream(action: String?, category: String?): MockResponse {
        val live = listOf("1" to "TF1", "1" to "France 2", "2" to "Rai 1", "3" to "Al Jazeera")
        val vod = listOf("10" to "Le Grand Voyage", "11" to "Nottefonda")
        fun streams(list: List<Pair<String, String>>) = list.withIndex().filter { category == null || it.value.first == category }
            .joinToString(",", "[", "]") { (i, v) -> """{"name":"${v.second}","stream_id":${i + 1},"category_id":"${v.first}"}""" }
        return when (action) {
            null -> ok("""{"user_info":{"auth":1,"status":"Active"}}""")
            "get_live_categories" -> ok("""[{"category_id":"1","category_name":"|FR| GÉNÉRALISTES"},{"category_id":"2","category_name":"|IT| RAI"},{"category_id":"3","category_name":"|AR| NEWS"}]""")
            "get_vod_categories" -> ok("""[{"category_id":"10","category_name":"FR | FILMS"},{"category_id":"11","category_name":"IT | DRAMMATICO"}]""")
            "get_series_categories" -> ok("""[{"category_id":"20","category_name":"FR | SÉRIES"}]""")
            "get_live_streams" -> ok(streams(live))
            "get_vod_streams" -> ok(streams(vod))
            "get_series" -> ok("[]")
            else -> ok("[]")
        }
    }

    private fun playlist() = """
        #EXTM3U url-tvg="${server.url("/guide.xml")}"
        #EXTINF:-1 tvg-id="TF1.fr" group-title="FR | GÉNÉRALISTES",FR | TF1 HD
        ${server.url("/live/1.ts")}
        #EXTINF:-1 tvg-id="F2" group-title="FR | GÉNÉRALISTES",France 2
        ${server.url("/live/2.m3u8")}
        #EXTINF:-1 group-title="FR | INFO",franceinfo:
        ${server.url("/live/3.ts")}
        #EXTINF:-1 group-title="Locales",Télé Quartier
        ${server.url("/live/4.ts")}
        #EXTINF:-1 group-title="FR | FILMS",Le Grand Voyage (2004)
        ${server.url("/movie/10.mkv")}
        #EXTINF:-1 group-title="FR | SÉRIES",Les Voisins S01 E01
        ${server.url("/series/100.mp4")}
    """.trimIndent()

    /** Les surfaces TV réagissent à la touche OK de la télécommande, pas au toucher. */
    private fun press(tag: String) {
        compose.onNodeWithTag(tag).requestFocus()
        compose.waitForIdle()
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
    }

    private var screen by mutableStateOf<(@Composable () -> Unit)?>(null)

    /** Une seule composition par test : on change d'écran via [screen]. */
    private fun show(container: AppContainer, content: @Composable () -> Unit) {
        if (screen == null) {
            screen = content
            compose.setContent { AuraTestHarness(container) { screen?.let { s -> androidx.compose.runtime.key(s) { s() } } } }
        } else screen = content
        compose.mainClock.advanceTimeBy(200) // focus d'entrée de l'écran
        compose.waitForIdle()
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")

    private fun addSourceThroughForm(container: AppContainer, type: String, fields: Map<String, String>) {
        var done = false
        show(container) { AddSourceScreen(onDone = { done = true }) }
        press("type_$type")
        compose.mainClock.advanceTimeBy(200) // focus initial du formulaire
        compose.waitForIdle()
        fields.forEach { (field, value) ->
            press("field_$field")
            compose.waitForIdle()
            compose.onNodeWithTag("input_$field").performTextInput(value)
            compose.waitForIdle()
        }
        press("submitSource")
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("formSuccess")).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodes(hasTestTag("formError")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun settingsWithoutSourcesAndTypePicker() {
        val container = testContainer()
        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.SETTINGS) }
        compose.onNodeWithTag("noSources").assertIsDisplayed()
        shot("19_settings_empty")
        press("addSource")
        assertEquals(listOf("addSource"), nav.events)

        show(container) { AddSourceScreen(onDone = {}) }
        listOf("M3U", "XTREAM", "JELLYFIN", "EMBY").forEach { compose.onNodeWithTag("type_$it").assertIsDisplayed() }
        shot("20_add_source_types")
    }

    @Test fun addM3uSourceReplacesDemoCatalog() {
        val container = testContainer()
        assertTrue(container.catalog.isDemo)
        addSourceThroughForm(container, "M3U", mapOf("NAME" to "Salon", "URL" to server.url("/get.php?username=bob&password=s3cret").toString()))
        compose.onNodeWithTag("formSuccess").assertIsDisplayed()
        compose.onNode(hasText("password=•••", substring = true)).assertIsDisplayed()
        shot("21_add_source_success")

        val sources = container.sources!!.sources.value
        assertEquals(1, sources.size)
        assertEquals(4, sources[0].channelCount)
        assertFalse("la démonstration cède la place aux vraies sources", container.catalog.isDemo)
        val channels = runBlocking { container.catalog.channels() }
        assertEquals(
            listOf(1 to "TF1", 2 to "France 2", 16 to "franceinfo", 1000 to "Télé Quartier"),
            channels.map { it.number to it.name },
        )
        assertEquals(server.url("/live/1.ts").toString(), runBlocking { container.catalog.playbackUri(channels[0].id) })

        // Le guide se charge en arrière-plan après l'ajout : on attend qu'il soit terminé.
        compose.waitUntil(15_000) {
            container.sources!!.sources.value.single().status == com.aura.tv.sources.SourceState.Status.READY
        }
        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.SETTINGS) }
        compose.onNode(hasText("Prête", substring = true)).assertIsDisplayed()
        compose.onNode(hasText("Salon")).assertIsDisplayed()
        shot("22_settings_with_source")

        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.LIVE) }
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("channel_1")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("channel_1").assertIsDisplayed()
        shot("23_live_from_m3u")
    }

    @Test fun xtreamWrongPasswordShowsErrorAndSavesNothing() {
        val container = testContainer()
        addSourceThroughForm(
            container, "XTREAM",
            mapOf("URL" to server.url("/").toString(), "USERNAME" to "alice", "PASSWORD" to "faux"),
        )
        compose.onNodeWithTag("formError").assertIsDisplayed()
        compose.onNode(hasText("identifiant ou mot de passe incorrect", substring = true)).assertIsDisplayed()
        assertTrue(container.sources!!.sources.value.isEmpty())
        assertTrue(container.catalog.isDemo)
        shot("24_add_source_error")
    }

    /** Façon OCTO+ : on ne garde que les chaînes et films français ; rien d'autre n'est téléchargé. */
    @Test fun xtreamCategoriesCanBeChosenBeforeImport() {
        val container = testContainer()
        addSourceThroughForm(
            container, "XTREAM",
            mapOf("URL" to server.url("/").toString(), "USERNAME" to "alice", "PASSWORD" to "s3cret"),
        )
        val manager = container.sources!!
        val id = manager.sources.value.single().config.id
        assertEquals(4, manager.sources.value.single().channelCount)

        var closed = false
        show(container) { com.aura.tv.ui.settings.ImportScreen(id, onDone = { closed = true }) }
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("importSave")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onNode(hasText("Généralistes")).assertIsDisplayed()
        press("importNone")
        press("importPrefix_FR")
        press("importKind_MOVIE")
        press("importNone")
        press("importPrefix_FR")
        compose.onNodeWithTag("importSummary").assertTextContains("3 catégories sur 6", substring = true)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionUp); pressKey(Key.DirectionUp) }
        compose.waitForIdle()
        shot("49_import_categories")

        press("importSave")
        assertTrue(closed)
        compose.waitUntil(15_000) { manager.sources.value.single().let { it.channelCount == 2 && it.status == com.aura.tv.sources.SourceState.Status.READY } }
        val snap = manager.sources.value.single()
        assertEquals(listOf("TF1", "France 2"), snap.snapshot!!.channels.map { it.name })
        assertEquals(listOf("Le Grand Voyage"), snap.snapshot!!.movies.map { it.title })
        assertEquals(setOf("1"), snap.config.selection!!.live)
        assertEquals(null, snap.config.selection!!.series) // séries : tout (une seule catégorie, cochée)
    }

    companion object {
        val GUIDE = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="TF1.fr"><display-name>TF1</display-name></channel>
              <channel id="F2"><display-name>France 2</display-name></channel>
              <programme start="20261212200000 +0100" stop="20261212210500 +0100" channel="TF1.fr"><title>Le 20 h</title><desc>Journal télévisé.</desc></programme>
              <programme start="20261212210500 +0100" stop="20261212230000 +0100" channel="TF1.fr"><title>Grand film du samedi</title></programme>
              <programme start="20261212203000 +0100" stop="20261212220000 +0100" channel="F2"><title>Magazine d'investigation</title></programme>
            </tv>
        """.trimIndent()
    }
}
