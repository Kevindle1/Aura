package com.aura.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aura.tv.model.MediaId
import com.aura.tv.model.WatchProgress
import com.aura.tv.sources.SourceDraft
import com.aura.tv.sources.SourceType
import com.aura.tv.ui.shell.ShellScreen
import com.aura.tv.ui.shell.ShellTab
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Contrôle parental (code PIN) et persistance de la progression / « Ma liste ». Captures 25 à 27. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = TV_QUALIFIERS)
class ParentalUiTest {
    @get:Rule val compose = createComposeRule()
    private val nav = RecordingNavigator()
    private lateinit var server: MockWebServer

    @Before fun startServer() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.url.encodedPath == "/list.m3u") MockResponse.Builder().code(200).body(playlist()).build()
                else MockResponse.Builder().code(404).build()
        }
        server.start()
    }

    @After fun stopServer() = server.close()

    private fun playlist() = """
        #EXTM3U
        #EXTINF:-1 group-title="FR | GÉNÉRALISTES",TF1
        ${server.url("/live/1.ts")}
        #EXTINF:-1 group-title="XXX | ADULTES",Nuit Rouge
        ${server.url("/live/2.ts")}
        #EXTINF:-1 group-title="FR | FILMS",Le Grand Voyage (2004)
        ${server.url("/movie/10.mkv")}
    """.trimIndent()

    private var screen by mutableStateOf<(@Composable () -> Unit)?>(null)

    private fun show(container: AppContainer, content: @Composable () -> Unit) {
        if (screen == null) {
            screen = content
            compose.setContent { AuraTestHarness(container) { screen?.let { s -> androidx.compose.runtime.key(s) { s() } } } }
        } else screen = content
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
    }

    private fun press(tag: String) {
        compose.onNodeWithTag(tag).requestFocus()
        compose.waitForIdle()
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
    }

    private val digitKeys = listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)

    /** Saisie avec les touches chiffrées de la télécommande. */
    private fun typeDigits(pin: String) {
        compose.onRoot().performKeyInput { pin.forEach { pressKey(digitKeys[it - '0']) } }
        compose.waitForIdle()
    }

    private fun waitForMessage(text: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag("parentalMessage") and hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")

    private fun openParental(container: AppContainer) {
        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.SETTINGS) }
        compose.onNodeWithTag("settings").performScrollToNode(hasTestTag("parental"))
        compose.waitForIdle()
    }

    @Test fun adultChannelsHiddenUntilPinEntered() {
        val container = testContainer()
        runBlocking { container.sources!!.add(SourceDraft(SourceType.M3U, "Salon", server.url("/list.m3u").toString(), "", "")) }
        val names = { runBlocking { container.catalog.channels() }.map { it.name } }
        assertEquals("chaîne adulte masquée par défaut", listOf("TF1"), names())

        openParental(container)
        compose.onNodeWithTag("parentalStatus").assertTextContains("masqués", substring = true)
        press("pinCreate")
        compose.onNodeWithTag("pinPrompt").assertTextContains("Choisissez", substring = true)
        typeDigits("25")
        shot("25_parental_pin_pad")
        typeDigits("80")
        compose.onNodeWithTag("pinPrompt").assertTextContains("seconde fois", substring = true)
        // Confirmation avec le pavé à l'écran (flèches + OK).
        listOf("2", "5", "8", "0").forEach { press("pinKey_$it") }
        waitForMessage("Code créé")
        assertTrue(container.parental!!.hasPin.value)
        assertEquals(listOf("TF1"), names())

        press("pinUnlock")
        typeDigits("1111")
        waitForMessage("Code incorrect")
        assertFalse(container.parental!!.unlocked.value)
        typeDigits("2580")
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("pinLock")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("parentalStatus").assertTextContains("visibles", substring = true)
        assertEquals(listOf("TF1", "Nuit Rouge"), names())
        shot("26_parental_unlocked")

        press("pinLock")
        assertEquals(listOf("TF1"), names())
    }

    @Test fun progressAndMyListSurviveRestart() {
        val first = testContainer()
        val movie = MediaId("demo:movie:wingit")
        runBlocking {
            first.progress.save(WatchProgress(movie, 90_000, 600_000, FIXED_NOW))
            first.favorites.toggle(MediaId("demo:movie:spring"))
        }
        // « Redémarrage » : nouveau conteneur lu depuis les fichiers de l'appareil.
        val second = testContainer()
        assertEquals(90_000L, runBlocking { second.progress.get(movie) }?.positionMillis)
        val favs = runBlocking { second.favorites.observe().first() }
        assertTrue(MediaId("demo:movie:spring") in favs)
        assertTrue("favoris d'exemple conservés", MediaId("demo:series:caminandes") in favs)

        openParental(second)
        shot("27_settings_parental")
    }
}
