package com.aura.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.model.MediaId
import com.aura.tv.ui.browse.BrowseKind
import com.aura.tv.ui.common.EmptyState
import com.aura.tv.ui.detail.MovieDetailScreen
import com.aura.tv.ui.detail.SeriesDetailScreen
import com.aura.tv.ui.player.PlayerControls
import com.aura.tv.ui.player.PlayerInfo
import com.aura.tv.ui.player.PlayerUiState
import com.aura.tv.ui.shell.ShellScreen
import com.aura.tv.ui.shell.ShellTab
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Captures d'écran de référence du prototype TV (rendu natif Robolectric, 1920×1080 px).
 * Enregistrer : ./gradlew :app:recordRoborazziDemoDebug — sorties dans app/screenshots/.
 * Elles servent à la revue visuelle ; la validation finale se fait sur le téléviseur réel.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = TV_QUALIFIERS)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val nav = RecordingNavigator()

    private fun shot(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")

    private fun shell(tab: ShellTab) {
        val container = testContainer()
        compose.setContent { AuraTestHarness(container) { ShellScreen(nav.navigator, initialTab = tab) } }
        compose.waitForIdle()
    }

    @Test fun home_featured() {
        shell(ShellTab.HOME)
        shot("01_home_featured")
    }

    @Test fun home_continue_watching_row() {
        shell(ShellTab.HOME)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        shot("02_home_continue_row")
    }

    @Test fun home_scrolled_to_live_row() {
        shell(ShellTab.HOME)
        repeat(4) { compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }; compose.waitForIdle() }
        compose.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        shot("03_home_live_row")
    }

    @Test fun movies_grid() {
        shell(ShellTab.MOVIES)
        shot("04_movies_grid")
    }

    @Test fun live_guide() {
        shell(ShellTab.LIVE)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        compose.waitForIdle()
        shot("05_live")
    }

    @Test fun movie_detail_resume() {
        val container = testContainer()
        compose.setContent { AuraTestHarness(container) { MovieDetailScreen(MediaId("demo:movie:spring"), nav.navigator) } }
        compose.waitForIdle()
        shot("06_movie_detail")
    }

    @Test fun series_detail() {
        val container = testContainer()
        compose.setContent { AuraTestHarness(container) { SeriesDetailScreen(MediaId("demo:series:caminandes"), nav.navigator) } }
        compose.waitForIdle()
        shot("07_series_detail")
    }

    @Test fun player_controls() {
        val container = testContainer()
        val state = PlayerUiState().apply {
            isPlaying = true; buffering = false; position = 252_000; duration = 634_000; buffered = 330_000
        }
        compose.setContent {
            AuraTestHarness(container) {
                Box(Modifier.fillMaxSize().background(AuraColors.Background)) {
                    com.aura.tv.designsystem.components.AuraImage(
                        com.aura.tv.model.ImageRef.Resource(R.drawable.demo_backdrop_bbb), null, Modifier.fillMaxSize(),
                    )
                    PlayerControls(
                        info = PlayerInfo("Big Buck Bunny", "2008", isLive = false, isDemo = true),
                        state = state,
                        seekBarFocus = FocusRequester(),
                        onTogglePlay = {}, onSeek = {}, onOpenPanel = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        shot("08_player_controls")
    }

    @Test fun prod_empty_state() {
        val container = testContainer()
        compose.setContent {
            AuraTestHarness(container) {
                Box(Modifier.fillMaxSize().background(AuraColors.Background)) {
                    EmptyState("Bienvenue dans AURA", "Ajoutez une source compatible depuis les réglages pour retrouver vos films, séries et chaînes ici.")
                }
            }
        }
        compose.waitForIdle()
        shot("09_prod_empty")
    }

    @Suppress("unused") private val unusedKinds = BrowseKind.entries
}
