package com.aura.tv.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import com.aura.tv.ui.shell.LocalNow
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aura.tv.AppContainer
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraMotion
import com.aura.tv.model.MediaId
import com.aura.tv.model.Platform
import com.aura.tv.ui.platform.PlatformScreen
import com.aura.tv.ui.guide.GuideScreen
import com.aura.tv.ui.detail.MovieDetailScreen
import com.aura.tv.ui.detail.SeriesDetailScreen
import com.aura.tv.ui.player.PlayerScreen
import com.aura.tv.ui.shell.ShellScreen
import com.aura.tv.ui.settings.AddSourceScreen
import com.aura.tv.ui.settings.CategoriesScreen

val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer non fourni") }

/** Routes de navigation. Les identifiants sont des [MediaId] internes, jamais des URL de source. */
object Routes {
    const val SHELL = "shell"
    const val MOVIE = "movie/{id}"
    const val SERIES = "series/{id}"
    const val PLAYER = "player/{id}?resume={resume}"
    const val PLATFORM = "platform/{id}"
    const val GUIDE = "guide?channel={channel}"
    const val ADD_SOURCE = "sources/add"
    const val CATEGORIES = "settings/categories"
    const val IMPORT = "sources/import/{id}"

    fun guide(channel: MediaId?) = "guide?channel=${channel?.value.orEmpty()}"

    /** `null` = catalogue complet AURA. */
    fun platform(platform: Platform?) = "platform/${platform?.id ?: "aura"}"

    fun movie(id: MediaId) = "movie/${id.value}"
    fun series(id: MediaId) = "series/${id.value}"
    fun player(id: MediaId, resume: Boolean) = "player/${id.value}?resume=$resume"
}

/** Actions de navigation partagées par les écrans. */
class AuraNavigator(
    val openMovie: (MediaId) -> Unit,
    val openSeries: (MediaId) -> Unit,
    val play: (MediaId, resume: Boolean) -> Unit,
    val back: () -> Unit,
    val openPlatform: (Platform?) -> Unit = {},
    /** Guide des programmes en grille, positionné sur une chaîne. */
    val openGuide: (MediaId?) -> Unit = {},
    /** Réglages : ajout d'une source (choix du type puis formulaire). */
    val openAddSource: () -> Unit = {},
    val openCategories: () -> Unit = {},
    /** Choix des catégories importées d'une source (Xtream). */
    val openImport: (String) -> Unit = {},
    /** « Qui regarde ? » (avatar de la barre du haut). */
    val switchProfile: () -> Unit = {},
)

/**
 * @param showIntro ouverture animée (lancement à froid seulement ; désactivée dans les tests).
 */
@Composable
fun AuraApp(container: AppContainer, showIntro: Boolean = false, askProfile: Boolean = showIntro) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val introPrefs = androidx.compose.runtime.remember { com.aura.tv.ui.intro.IntroPrefs(context) }
    var intro by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(showIntro && introPrefs.enabled) }
    if (intro) {
        com.aura.tv.ui.intro.IntroScreen(introPrefs.sound, onFinished = { intro = false })
        return
    }
    val household = container.household
    var picking by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(askProfile && household != null) }
    // Ouvert depuis l'avatar : Retour revient à l'app. Au lancement : on choisit d'abord un profil.
    var canGoBack by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (picking && household != null) {
        com.aura.tv.ui.profiles.ProfilePickerScreen(household, onChosen = { picking = false }, onBack = if (canGoBack) ({ picking = false }) else null)
        return
    }
    val activeProfile = household?.store?.state?.collectAsState()?.value?.activeId
    androidx.compose.runtime.key(activeProfile) { AppContent(container) { canGoBack = true; picking = true } }
}

@Composable
private fun AppContent(container: AppContainer, onSwitchProfile: () -> Unit) {
    val nav = rememberNavController()
    val navigator = AuraNavigator(
        openMovie = { nav.navigate(Routes.movie(it)) },
        openSeries = { nav.navigate(Routes.series(it)) },
        play = { id, resume -> nav.navigate(Routes.player(id, resume)) },
        back = { nav.popBackStack() },
        openPlatform = { nav.navigate(Routes.platform(it)) },
        openGuide = { nav.navigate(Routes.guide(it)) },
        openAddSource = { nav.navigate(Routes.ADD_SOURCE) },
        openCategories = { nav.navigate(Routes.CATEGORIES) },
        openImport = { nav.navigate("sources/import/$it") },
        switchProfile = onSwitchProfile,
    )
    val fade = tween<Float>(AuraMotion.StandardMillis)
    // Horloge partagée (EPG, progression du direct) rafraîchie toutes les 30 s.
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    CompositionLocalProvider(LocalAppContainer provides container, LocalNow provides now) {
        NavHost(
            navController = nav,
            startDestination = Routes.SHELL,
            modifier = Modifier.fillMaxSize().background(AuraColors.Background),
            enterTransition = { fadeIn(fade) },
            exitTransition = { fadeOut(fade) },
            popEnterTransition = { fadeIn(fade) },
            popExitTransition = { fadeOut(fade) },
        ) {
            composable(Routes.SHELL) { ShellScreen(navigator) }
            composable(Routes.MOVIE) { entry ->
                MovieDetailScreen(MediaId(entry.arguments?.getString("id").orEmpty()), navigator)
            }
            composable(Routes.SERIES) { entry ->
                SeriesDetailScreen(MediaId(entry.arguments?.getString("id").orEmpty()), navigator)
            }
            composable(
                Routes.GUIDE,
                arguments = listOf(navArgument("channel") { type = NavType.StringType; defaultValue = "" }),
            ) { entry ->
                val channel = entry.arguments?.getString("channel").orEmpty()
                GuideScreen(channel.takeIf { it.isNotEmpty() }?.let(::MediaId), navigator)
            }
            composable(Routes.ADD_SOURCE) { AddSourceScreen(onDone = { nav.popBackStack() }) }
            composable(Routes.CATEGORIES) { CategoriesScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.IMPORT) { entry ->
                com.aura.tv.ui.settings.ImportScreen(entry.arguments?.getString("id").orEmpty(), onDone = { nav.popBackStack() })
            }
            composable(Routes.PLATFORM) { entry ->
                PlatformScreen(Platform.fromId(entry.arguments?.getString("id").orEmpty()), navigator)
            }
            composable(
                Routes.PLAYER,
                arguments = listOf(navArgument("resume") { type = NavType.BoolType; defaultValue = false }),
            ) { entry ->
                PlayerScreen(
                    id = MediaId(entry.arguments?.getString("id").orEmpty()),
                    resume = entry.arguments?.getBoolean("resume") ?: false,
                    onExit = navigator.back,
                    onOpenPlatform = { platform ->
                        nav.popBackStack()
                        navigator.openPlatform(platform)
                    },
                    onOpenGuide = { channel ->
                        nav.popBackStack()
                        navigator.openGuide(channel)
                    },
                )
            }
        }
    }
}
