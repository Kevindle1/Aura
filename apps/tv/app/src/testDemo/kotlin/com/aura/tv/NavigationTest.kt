package com.aura.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aura.tv.model.MediaId
import com.aura.tv.ui.detail.MovieDetailScreen
import com.aura.tv.ui.shell.ShellScreen
import com.aura.tv.ui.guide.GuideScreen
import com.aura.tv.ui.shell.ShellTab
import com.aura.tv.ui.live.NUMBER_COMMIT_DELAY_MS
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Parcours à la croix directionnelle : le focus ne doit jamais se perdre. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = TV_QUALIFIERS)
class NavigationTest {
    @get:Rule val compose = createComposeRule()
    private val nav = RecordingNavigator()

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    private fun assertFocusInside(tag: String) {
        compose.onNode(isFocused() and hasAnyAncestor(hasTestTag(tag))).assertExists("Focus attendu dans « $tag »")
    }

    @Test fun homeDpadFlow() {
        val container = testContainer()
        compose.setContent { AuraTestHarness(container) { ShellScreen(nav.navigator) } }
        compose.waitForIdle()

        // Focus initial : bouton « Lecture » de la mise en avant.
        compose.onNode(hasTestTag("heroPlay")).assertIsFocused()

        // Façon box opérateur : les chaînes juste sous la mise en avant.
        press(Key.DirectionDown)
        assertFocusInside("row_LIVE")

        press(Key.DirectionDown)
        assertFocusInside("row_CONTINUE_WATCHING")

        press(Key.DirectionDown)
        assertFocusInside("row_FOR_YOU")

        press(Key.DirectionUp)
        press(Key.DirectionUp)
        press(Key.DirectionUp)
        compose.onNode(hasTestTag("heroPlay")).assertIsFocused()

        // Du haut de l'accueil vers la barre d'onglets.
        press(Key.DirectionUp)
        assertFocusInside("topTabs")
    }

    /** Philips : texte agrandi, contenu sous la barre. Du menu, « bas » entre dans l'accueil (0.2.8 : bloqué). */
    @Test fun homeTabsGoDownIntoContentWithLargeText() {
        val container = testContainer()
        compose.setContent {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, fontScale = 1.3f),
            ) { AuraTestHarness(container) { ShellScreen(nav.navigator) } }
        }
        compose.waitForIdle()
        compose.onNode(hasTestTag("heroPlay")).assertIsDisplayed()
        press(Key.DirectionUp)
        assertFocusInside("topTabs")
        press(Key.DirectionDown)
        assertFocusInside("homeRows")
        // Et toujours vers le bas dans Films (pas de régression).
        press(Key.DirectionUp)
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        compose.onNode(isFocused() and hasAnyAncestor(hasTestTag("topTabs"))).assertDoesNotExist()
    }

    @Test fun okOnResumeTileStartsPlaybackWithResume() {
        val container = testContainer()
        compose.setContent { AuraTestHarness(container) { ShellScreen(nav.navigator) } }
        // Accueil chargé (catalogue lu en tâche de fond) avant de naviguer.
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("heroPlay")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        // Tuile la plus récente : Caminandes S1É2 (mise à jour il y a 30 min).
        assertEquals("play:demo:series:caminandes:s1e2:true", nav.events.last())
    }

    @Test fun movieDetailPrimaryActionIsResume() {
        val container = testContainer()
        compose.setContent { AuraTestHarness(container) { MovieDetailScreen(MediaId("demo:movie:spring"), nav.navigator) } }
        compose.waitForIdle()
        compose.onNode(hasTestTag("primaryAction")).assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals("play:demo:movie:spring:true", nav.events.last())
    }

    @Test fun platformRowOpensAuraCatalogueThenNetflix() {
        val container = testContainer()
        compose.setContent { AuraTestHarness(container) { ShellScreen(nav.navigator) } }
        compose.waitForIdle()
        // Les cartes plateformes viennent après les rangées personnalisées.
        repeat(12) { if (compose.onAllNodes(hasTestTag("platform_aura") and isFocused()).fetchSemanticsNodes().isEmpty()) press(Key.DirectionDown) }
        compose.onNode(hasTestTag("platform_aura")).assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals("platform:aura", nav.events.last())
        press(Key.DirectionRight)
        compose.onNode(hasTestTag("platform_netflix")).assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals("platform:netflix", nav.events.last())
    }

    @Test fun liveNumbersTuneChannelsAndOpenApps() {
        val container = testContainer()
        compose.setContent { AuraTestHarness(container) { ShellScreen(nav.navigator, initialTab = ShellTab.LIVE) } }
        compose.waitForIdle()
        assertFocusInside("channelList")

        // « 2 » puis OK : France 2, sans attendre le délai de validation.
        press(Key.Two)
        press(Key.DirectionCenter)
        assertEquals("play:demo:channel:2:false", nav.events.last())

        // « 63 » puis attente : application Netflix (numérotation Freebox).
        press(Key.Six)
        press(Key.Three)
        compose.mainClock.advanceTimeBy(NUMBER_COMMIT_DELAY_MS + 100)
        compose.waitForIdle()
        assertEquals("platform:netflix", nav.events.last())

        // « 200 » : univers Sport, le focus va sur sa première chaîne.
        press(Key.Two); press(Key.Zero); press(Key.Zero)
        compose.mainClock.advanceTimeBy(NUMBER_COMMIT_DELAY_MS + 100)
        compose.waitForIdle()
        compose.onNode(hasTestTag("channel_201")).assertIsFocused()
    }

    @Test fun guideGridNavigation() {
        val container = testContainer()
        compose.setContent { AuraTestHarness(container) { GuideScreen(MediaId("demo:channel:2"), nav.navigator) } }
        compose.waitForIdle()
        assertFocusInside("guideRow_2")

        // OK sur le programme en cours : on regarde la chaîne.
        press(Key.DirectionCenter)
        assertEquals("play:demo:channel:2:false", nav.events.last())

        // ▶ reste sur la chaîne, ▼ passe à la suivante.
        press(Key.DirectionRight)
        assertFocusInside("guideRow_2")
        press(Key.DirectionDown)
        assertFocusInside("guideRow_3")

        // Numéro tapé : la grille va à la chaîne.
        press(Key.Six)
        compose.mainClock.advanceTimeBy(NUMBER_COMMIT_DELAY_MS + 100)
        compose.waitForIdle()
        assertFocusInside("guideRow_6")
    }

    @Test fun liveNumber26OpensGuide() {
        val container = testContainer()
        compose.setContent { AuraTestHarness(container) { ShellScreen(nav.navigator, initialTab = ShellTab.LIVE) } }
        compose.waitForIdle()
        press(Key.Two)
        press(Key.Six)
        press(Key.DirectionCenter)
        assertEquals("guide:demo:channel:1", nav.events.last())
    }
}
