package com.aura.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.aura.tv.ui.settings.UpdateController
import androidx.compose.ui.test.assertIsFocused
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import com.aura.tv.sources.SourcesCatalog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraImage
import com.aura.tv.model.Episode
import com.aura.tv.model.ImageRef
import com.aura.tv.model.MediaId
import com.aura.tv.sources.AppUpdater
import com.aura.tv.sources.SourceDraft
import com.aura.tv.sources.SourceType
import com.aura.tv.ui.detail.MovieDetailScreen
import com.aura.tv.ui.player.ChannelListOverlay
import com.aura.tv.ui.player.NextEpisodeCard
import com.aura.tv.ui.settings.CategoriesScreen
import com.aura.tv.ui.settings.UpdateSection
import com.aura.tv.ui.shell.ShellScreen
import com.aura.tv.ui.shell.ShellTab
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Organisation du catalogue (pays, catégories, versions, chaînes favorites), lecteur (liste des
 * chaînes, épisode suivant) et mise à jour depuis Réglages. Captures 28 à 33.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = TV_QUALIFIERS)
class FeaturesUiTest {
    private companion object {
        val FAKE_APK = "AURA test APK".toByteArray()
        val FAKE_APK_SHA: String = java.security.MessageDigest.getInstance("SHA-256").digest(FAKE_APK).joinToString("") { "%02x".format(it) }
    }

    @get:Rule val compose = createComposeRule()
    private val nav = RecordingNavigator()
    private lateinit var server: MockWebServer

    @Before fun startServer() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/list.m3u" -> MockResponse.Builder().code(200).body(playlist()).build()
                "/channels.m3u" -> MockResponse.Builder().code(200).body(
                    "#EXTM3U\n#EXTINF:-1 group-title=\"FR | GÉNÉRALISTES\",TF1 HD\n${server.url("/live/1.ts")}\n" +
                        "#EXTINF:-1 group-title=\"FR | GÉNÉRALISTES\",France 2\n${server.url("/live/2.ts")}\n",
                ).build()
                "/guide.xml" -> MockResponse.Builder().code(200).body(SourcesUiTest.GUIDE).build()
                "/aura.apk" -> MockResponse.Builder().code(200).body(okio.Buffer().write(FAKE_APK)).build()
                "/update.json" -> MockResponse.Builder().code(200).body(
                    """{"versionCode":300,"versionName":"0.3.0","apkUrl":"${server.url("/aura.apk")}","sha256":"$FAKE_APK_SHA","size":${FAKE_APK.size},
                       "notes":"Catégories et pays masquables · versions 4K / VOSTFR regroupées · épisode suivant automatique · liste des chaînes pendant le direct."}""",
                ).build()
                else -> MockResponse.Builder().code(404).build()
            }
        }
        server.start()
    }

    @After fun stopServer() = server.close()

    private fun playlist() = """
        #EXTM3U url-tvg="${server.url("/guide.xml")}"
        #EXTINF:-1 tvg-id="TF1.fr" group-title="FR | GÉNÉRALISTES",TF1 HD
        ${server.url("/live/1.ts")}
        #EXTINF:-1 tvg-id="F2" group-title="FR | GÉNÉRALISTES",France 2
        ${server.url("/live/2.ts")}
        #EXTINF:-1 group-title="FR | SPORTS",beIN Sports 1
        ${server.url("/live/3.ts")}
        #EXTINF:-1 group-title="AR | NEWS",Al Jazeera
        ${server.url("/live/4.ts")}
        #EXTINF:-1 group-title="AR | MBC",MBC 1
        ${server.url("/live/5.ts")}
        #EXTINF:-1 group-title="DE | NACHRICHTEN",Das Erste
        ${server.url("/live/6.ts")}
        #EXTINF:-1 group-title="FR | FILMS",Dune (2021)
        ${server.url("/movie/1.mkv")}
        #EXTINF:-1 group-title="FR | FILMS 4K",Dune 4K (2021)
        ${server.url("/movie/2.mkv")}
        #EXTINF:-1 group-title="FR | VOSTFR",Dune [VOSTFR] (2021)
        ${server.url("/movie/3.mkv")}
        #EXTINF:-1 group-title="AR | AFLAM",Le Caire (2019)
        ${server.url("/movie/4.mkv")}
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

    private fun shot(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")

    private fun containerWithSource(): AppContainer {
        val container = testContainer()
        runBlocking { container.sources!!.add(SourceDraft(SourceType.M3U, "Salon", server.url("/list.m3u").toString())) }
        // Guide chargé en arrière-plan après l'ajout : on attend la fin pour des captures stables.
        val deadline = System.currentTimeMillis() + 10_000
        while (container.sources!!.sources.value.any { it.status == com.aura.tv.sources.SourceState.Status.SYNCING } && System.currentTimeMillis() < deadline) Thread.sleep(20)
        return container
    }

    /** Comme la variante prod : catalogue des sources sans démonstration de repli. */
    private fun prodLikeContainer(): AppContainer {
        val base = testContainer()
        val catalog = SourcesCatalog(base.sources!!, base.progress, base.favorites, base.channelPlan, parental = base.parental, prefs = base.catalogPrefs)
        return AppContainer(catalog, base.progress, base.favorites, base.sources, base.channelPlan, base.parental, base.catalogPrefs)
    }

    /** Régression vue sur la Philips : sans source, l'accueil affichait une rangée « Plateformes » vide sous la barre. */
    @Test fun searchFiltersMoviesWhileTyping() {
        val container = testContainer()
        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.MOVIES) }
        press("browseSearch")
        compose.onNodeWithTag("browseSearchInput").performTextInput("SPRÌNG")
        compose.waitForIdle()
        compose.onNodeWithTag("browseCount").assertTextContains("1 résultat")
        compose.onNode(hasText("Spring")).assertIsDisplayed()
        shot("38_movies_search")
        compose.onNodeWithTag("browseSearchInput").performTextReplacement("zzz")
        compose.waitForIdle()
        compose.onNodeWithTag("browseNoResult").assertIsDisplayed()
    }

    @Test fun searchFindsChannelsByNameOrNumber() {
        val container = testContainer()
        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.LIVE) }
        press("liveSearch")
        compose.onNodeWithTag("liveSearchInput").performTextInput("france")
        compose.waitForIdle()
        compose.onNodeWithTag("channel_2").assertIsDisplayed()
        assertEquals(0, compose.onAllNodes(hasTestTag("channel_1")).fetchSemanticsNodes().size)
        shot("39_live_search")
        compose.onNodeWithTag("liveSearchInput").performTextReplacement("6")
        compose.waitForIdle()
        compose.onNodeWithTag("channel_6").assertIsDisplayed()
    }

    @Test fun settingsSectionsFollowTheMenu() {
        val container = containerWithSource()
        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.SETTINGS) }
        compose.onNodeWithTag("settingsTitle").assertTextContains("Sources")
        compose.onNodeWithTag("settingsNav_SOUND").requestFocus()
        compose.waitForIdle()
        compose.onNodeWithTag("settingsTitle").assertTextContains("Ouverture et son")
        compose.onNodeWithTag("introSound_ELEGANT").assertIsDisplayed()
        shot("40_settings_sound")
        compose.onNodeWithTag("settingsNav_ABOUT").requestFocus()
        compose.waitForIdle()
        compose.onNodeWithTag("settingsTitle").assertTextContains("À propos")
        shot("41_settings_about")
        compose.onNodeWithTag("settingsNav_SOURCES").requestFocus()
        compose.waitForIdle()
        shot("42_settings_sources")
    }

    @Test fun whoIsWatchingCreatesAndSwitchesProfiles() {
        val container = testContainer()
        val household = container.household!!
        var chosen = 0
        show(container) { com.aura.tv.ui.profiles.ProfilePickerScreen(household, onChosen = { chosen++ }) }
        compose.onNodeWithText("Qui regarde ?").assertIsDisplayed()
        compose.onNodeWithTag("profile_p1").assertIsFocused()
        // Le premier profil reprend « Ma liste » de démonstration.
        val demoList = runBlocking { container.favorites.observe().first() }
        assertTrue(demoList.isNotEmpty())

        compose.onNodeWithTag("profileAdd").requestFocus()
        compose.onNodeWithTag("profileAdd").performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        compose.onNodeWithTag("profileName").performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        compose.onNodeWithTag("profileNameInput").performTextInput("Léa")
        compose.onNodeWithTag("profileCreate").requestFocus()
        compose.waitForIdle()
        shot("43_profile_new")
        compose.onNodeWithTag("profileCreate").performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        assertEquals(1, chosen)
        assertEquals("Léa", household.store.active.name)
        // Nouveau profil : liste vide, celle de « Moi » est intacte.
        assertTrue(runBlocking { container.favorites.observe().first() }.isEmpty())
        household.store.add("Sam")
        household.store.select("p1")
        compose.waitForIdle()
        assertEquals(demoList, runBlocking { container.favorites.observe().first() })
        compose.onNodeWithTag("profile_p1").requestFocus()
        compose.waitForIdle()
        shot("44_who_is_watching")
    }

    @Test fun settingsManagesProfiles() {
        val container = testContainer()
        val household = container.household!!
        household.store.add("Léa")
        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.SETTINGS) }
        compose.onNodeWithTag("profileAvatar").assertIsDisplayed()
        compose.onNodeWithTag("settingsNav_PROFILES").requestFocus()
        compose.waitForIdle()
        compose.onNodeWithTag("settingsTitle").assertTextContains("Profils")
        val lea = household.store.state.value.profiles.last()
        compose.onNodeWithTag("renameProfile_${lea.id}").requestFocus()
        compose.waitForIdle()
        shot("45_settings_profiles")
        compose.onNodeWithTag("deleteProfile_${lea.id}").requestFocus()
        compose.onNodeWithTag("deleteProfile_${lea.id}").performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        // Suppression confirmée seulement au second appui.
        assertEquals(2, household.store.state.value.profiles.size)
        compose.onNodeWithTag("deleteProfileOk_${lea.id}").requestFocus()
        compose.onNodeWithTag("deleteProfileOk_${lea.id}").performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        assertEquals(1, household.store.state.value.profiles.size)
        // Le dernier profil ne se supprime pas.
        assertEquals(0, compose.onAllNodes(hasTestTag("deleteProfile_p1")).fetchSemanticsNodes().size)
    }

    @Test fun videoPreviewCanBeTurnedOff() {
        val container = containerWithSource()
        val prefs = com.aura.tv.ui.common.PreviewPrefs(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        assertTrue("activé par défaut", prefs.enabled)
        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.SETTINGS) }
        compose.onNodeWithTag("settingsNav_CATALOG").requestFocus()
        compose.waitForIdle()
        compose.onNodeWithTag("previewToggle").requestFocus()
        compose.waitForIdle()
        shot("48_settings_catalog_preview")
        compose.onNodeWithTag("previewToggle").performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        assertFalse(prefs.enabled)
        compose.onNodeWithTag("previewToggle").assertTextContains("Désactivé")
    }

    @Test fun introPlaysThenOpensTheApp() {
        val container = testContainer()
        var finished = false
        compose.mainClock.autoAdvance = false
        show(container) { com.aura.tv.ui.intro.IntroScreen(com.aura.tv.ui.intro.IntroSound.ELEGANT, onFinished = { finished = true }, playSound = false) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithTag("introWordmark").assertIsDisplayed()
        shot("37_intro")
        assertFalse(finished)
        compose.mainClock.advanceTimeBy(1_200)
        compose.waitForIdle()
        assertTrue("l'ouverture laisse place à l'application", finished)
    }

    @Test fun introCanBeSkippedWithTheRemote() {
        val container = testContainer()
        var finished = false
        show(container) { com.aura.tv.ui.intro.IntroScreen(com.aura.tv.ui.intro.IntroSound.OFF, onFinished = { finished = true }, playSound = false) }
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        assertTrue(finished)
    }

    @Test fun prodFirstLaunchShowsWelcome() {
        val container = prodLikeContainer()
        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.HOME) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("welcome")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(3_000) // fin de la mise en scène d'ouverture
        compose.onNodeWithTag("emptyAction").assertIsDisplayed().assertIsFocused()
        compose.onNodeWithTag("wordmark").assertIsDisplayed()
        assertEquals(0, compose.onAllNodes(hasText("Catalogue complet", substring = true)).fetchSemanticsNodes().size)
        shot("34_prod_first_launch")
        press("emptyAction")
        assertEquals("addSource", nav.events.last())
    }

    /** Source avec seulement des chaînes : pas de « À la une », les rangées commencent sous la barre d'onglets. */
    @Test fun channelsOnlySourceRowsStartBelowTopBar() {
        val container = prodLikeContainer()
        runBlocking { container.sources!!.add(SourceDraft(SourceType.M3U, "Chaînes", server.url("/channels.m3u").toString())) }
        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.HOME) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Chaînes")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, compose.onAllNodes(hasText("Plateformes")).fetchSemanticsNodes().size)
        val rowTop = compose.onNodeWithText("Chaînes").fetchSemanticsNode().boundsInRoot.top
        val barBottom = compose.onNodeWithTag("topTabs").fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("rangée sous la barre ($rowTop > $barBottom)", rowTop > barBottom)
        shot("35_home_channels_only")
    }

    @Test fun hideCountriesAndCategories() {
        val container = containerWithSource()
        val names = { runBlocking { container.catalog.channels() }.map { it.name } }
        assertEquals(6, names().size)
        show(container) { CategoriesScreen() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("prefix_AR")).fetchSemanticsNodes().isNotEmpty() }
        press("prefix_AR")
        press("prefix_DE")
        compose.waitForIdle()
        assertEquals(listOf("TF1", "France 2", "beIN SPORTS 1"), names().map { if (it.startsWith("beIN", true)) it.uppercase().replace("BEIN", "beIN") else it })
        compose.onNodeWithTag("group_AR | NEWS").assertTextContains("Masquée", substring = true)
        shot("28_categories")
        press("showAll")
        assertEquals(6, names().size)
    }

    @Test fun duplicateMoviesShowOneSheetWithVersions() {
        val container = containerWithSource()
        val dune = runBlocking { container.catalog.movies() }.single { it.title == "Dune" }
        assertEquals(listOf("Standard", "VOSTFR", "4K"), dune.versions.map { it.label })
        show(container) { MovieDetailScreen(dune.id, nav.navigator) }
        compose.onNodeWithTag("versionButton").assertTextContains("Standard", substring = true)
        press("versionButton")
        press("versionButton")
        compose.onNodeWithTag("versionButton").assertTextContains("4K", substring = true)
        shot("29_movie_versions")
        press("primaryAction")
        assertEquals("play:${dune.versions[2].id.value}:false", nav.events.last())
    }

    @Test fun favoriteChannelsInLive() {
        val container = containerWithSource()
        val channels = runBlocking { container.catalog.channels() }
        container.catalogPrefs!!.toggleFavoriteChannel(channels.first { it.name == "France 2" }.id.value)
        container.catalogPrefs!!.toggleFavoriteChannel(channels.first { it.number == 1 }.id.value)
        show(container) { ShellScreen(nav.navigator, initialTab = ShellTab.LIVE) }
        compose.onNodeWithTag("fav_1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("favoritesChip").assertTextContains("2", substring = true)
        press("favoritesChip")
        compose.onNodeWithTag("channel_2").assertIsDisplayed()
        shot("30_live_favorites")
    }

    @Test fun playerOverlays() {
        val container = containerWithSource()
        val channels = runBlocking { container.catalog.channels() }
        show(container) {
            Box(Modifier.fillMaxSize().background(AuraColors.Background)) {
                AuraImage(ImageRef.Resource(R.drawable.demo_backdrop_bbb), null, Modifier.fillMaxSize())
                ChannelListOverlay(channels, channels[1].id, onTune = {}, modifier = Modifier.align(Alignment.CenterStart))
            }
        }
        compose.onNodeWithTag("miniChannel_2").assertIsDisplayed()
        shot("31_player_channel_list")

        val next = Episode(MediaId("demo:series:caminandes:s1e3"), MediaId("demo:series:caminandes"), 1, 3, "Llamigos", "", 3, ImageRef.Resource(R.drawable.demo_backdrop_bbb))
        show(container) {
            Box(Modifier.fillMaxSize().background(AuraColors.Background)) {
                AuraImage(ImageRef.Resource(R.drawable.demo_backdrop_bbb), null, Modifier.fillMaxSize())
                NextEpisodeCard(next, "Caminandes", 8, onPlayNow = {}, onCancel = {},
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 120.dp))
            }
        }
        compose.onNodeWithTag("nextCountdown").assertTextContains("8 S", substring = true)
        shot("32_player_next_episode")
    }

    @Test fun updateAvailableInSettings() {
        UpdateController.reset()
        val container = testContainer()
        show(container) {
            Box(Modifier.fillMaxSize().background(AuraColors.Background).padding(horizontal = AuraTvMetrics.SafeHorizontal, vertical = 40.dp)) {
                UpdateSection(buttonModifier = { Modifier }, manifestUrl = server.url("/update.json").toString(), updater = AppUpdater(requireHttps = false))
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("disponible", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("updateInstall").assertIsDisplayed()
        shot("33_update_available")
    }

    /**
     * Régression vue sur la Philips (0.2.3) : appuyer sur « Télécharger et installer » faisait
     * disparaître le bouton focalisé → focus renvoyé aux onglets → retour à l'accueil, téléchargement annulé.
     * Le bouton doit garder le focus du clic jusqu'à la demande d'autorisation.
     */
    @Test fun updateButtonKeepsFocusDuringDownload() {
        UpdateController.reset()
        val container = testContainer()
        show(container) {
            Box(Modifier.fillMaxSize().background(AuraColors.Background).padding(horizontal = AuraTvMetrics.SafeHorizontal, vertical = 40.dp)) {
                UpdateSection(buttonModifier = { Modifier }, manifestUrl = server.url("/update.json").toString(), updater = AppUpdater(requireHttps = false))
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("updateInstall")).fetchSemanticsNodes().isNotEmpty() }
        press("updateInstall")
        // Téléchargement + empreinte vérifiée → Android demande l'autorisation (absente sous Robolectric).
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("updateAllow")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("updateAllow").assertIsFocused()
        shot("36_update_permission")
    }
}
