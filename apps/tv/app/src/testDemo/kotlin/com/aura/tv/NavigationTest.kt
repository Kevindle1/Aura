package com.aura.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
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

        press(Key.DirectionDown)
        assertFocusInside("row_CONTINUE_WATCHING")

        press(Key.DirectionDown)
        assertFocusInside("row_RECENTLY_ADDED")

        press(Key.DirectionUp)
        press(Key.DirectionUp)
        compose.onNode(hasTestTag("heroPlay")).assertIsFocused()

        // Du haut de l'accueil vers la barre d'onglets.
        press(Key.DirectionUp)
        assertFocusInside("topTabs")
    }

    @Test fun okOnResumeTileStartsPlaybackWithResume() {
        val container = testContainer()
        compose.setContent { AuraTestHarness(container) { ShellScreen(nav.navigator) } }
        compose.waitForIdle()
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
}
