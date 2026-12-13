package com.aura.tv.ui.shell

import com.aura.tv.ui.common.tryRequestFocus
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Tab
import androidx.tv.material3.TabDefaults
import androidx.tv.material3.TabRow
import androidx.tv.material3.TabRowDefaults
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.DemoBadge
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.browse.BrowseKind
import com.aura.tv.ui.browse.BrowseScreen
import com.aura.tv.ui.home.HomeScreen
import com.aura.tv.ui.live.LiveScreen
import com.aura.tv.ui.search.SearchScreen
import com.aura.tv.ui.settings.SettingsScreen

/** Faux = l'utilisateur parcourt la barre d'onglets : l'écran affiché ne doit pas prendre le focus. */
val LocalAllowFocusGrab = staticCompositionLocalOf { true }

/** Heure courante (EPG, progression du direct). Rafraîchie toutes les 30 s ; figée dans les tests. */
val LocalNow = staticCompositionLocalOf { System.currentTimeMillis() }

enum class ShellTab(val label: String) { HOME("Accueil"), MOVIES("Films"), SERIES("Séries"), LIVE("Direct"), SEARCH("Recherche"), SETTINGS("Réglages") }

val TopBarHeight = 64.dp

/**
 * Coque principale : barre de navigation discrète au-dessus du contenu.
 * Le contenu passe sous la barre (l'arrière-plan reste plein écran).
 */
@Composable
fun ShellScreen(navigator: AuraNavigator, initialTab: ShellTab = ShellTab.HOME) {
    var selected by rememberSaveable { mutableIntStateOf(initialTab.ordinal) }
    var topBarHasFocus by remember { mutableStateOf(false) }
    val tabFocus = remember { FocusRequester() }
    val tab = ShellTab.entries[selected]

    // Retour depuis le contenu : remonte d'abord à la barre d'onglets (convention TV).
    BackHandler(enabled = !topBarHasFocus) { tabFocus.tryRequestFocus() }

    val contentFocus = remember { FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    Box(Modifier.fillMaxSize().background(AuraColors.Background)) {
        CompositionLocalProvider(LocalAllowFocusGrab provides !topBarHasFocus) {
          // Le contenu passe sous la barre : sur l'accueil, la liste commence en haut de l'écran et la
          // recherche « vers le bas » ne la trouvait pas (bloqué dans le menu). Entrée explicite.
          Box(Modifier.fillMaxSize().focusRequester(contentFocus).focusGroup()) {
            when (tab) {
                ShellTab.HOME -> HomeScreen(navigator)
                ShellTab.MOVIES -> BrowseScreen(BrowseKind.MOVIES, navigator)
                ShellTab.SERIES -> BrowseScreen(BrowseKind.SERIES, navigator)
                ShellTab.LIVE -> LiveScreen(navigator)
                ShellTab.SEARCH -> SearchScreen(navigator)
                ShellTab.SETTINGS -> SettingsScreen(navigator)
            }
          }
        }
        // Voile plus haut que la barre : les onglets restent lisibles même sur une affiche claire.
        Box(
            Modifier.fillMaxWidth().height(TopBarHeight * 2).background(
                Brush.verticalGradient(listOf(AuraColors.Scrim.copy(alpha = 0.9f), AuraColors.Scrim.copy(alpha = 0.6f), AuraColors.Scrim.copy(alpha = 0f))),
            ),
        )
        TopBar(
            onProfile = navigator.switchProfile,
            selected = tab,
            onSelect = { selected = it.ordinal },
            tabFocus = tabFocus,
            modifier = Modifier
                .onFocusChanged { topBarHasFocus = it.hasFocus }
                .onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown) {
                        if (!focusManager.moveFocus(FocusDirection.Down)) contentFocus.tryRequestFocus()
                        true
                    } else false
                },
        )
    }
}

@Composable
private fun TopBar(onProfile: () -> Unit, selected: ShellTab, onSelect: (ShellTab) -> Unit, tabFocus: FocusRequester, modifier: Modifier = Modifier) {
    val isDemo = LocalAppContainer.current.catalog.isDemo
    Row(
        modifier
            .fillMaxWidth()
            .height(TopBarHeight)
            .padding(horizontal = AuraTvMetrics.SafeHorizontal),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("AURA", style = AuraTheme.type.headline.copy(fontSize = AuraTheme.type.title.fontSize * 1.25f))
        if (isDemo) {
            Spacer(Modifier.width(10.dp))
            DemoBadge()
        }
        Spacer(Modifier.width(28.dp))
        TabRow(
            selectedTabIndex = selected.ordinal,
            modifier = Modifier.testTag("topTabs"),
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            separator = { Spacer(Modifier.width(4.dp)) },
            indicator = { tabPositions, doesTabRowHaveFocus ->
                TabRowDefaults.PillIndicator(
                    currentTabPosition = tabPositions[selected.ordinal],
                    doesTabRowHaveFocus = doesTabRowHaveFocus,
                    activeColor = AuraColors.OnSurface,
                    inactiveColor = AuraColors.OnSurface.copy(alpha = 0.12f),
                )
            },
        ) {
            ShellTab.entries.forEach { t ->
                Tab(
                    selected = t == selected,
                    onFocus = { onSelect(t) },
                    modifier = Modifier.testTag("tab_${t.name}").then(if (t == selected) Modifier.focusRequester(tabFocus) else Modifier),
                    colors = TabDefaults.pillIndicatorTabColors(
                        contentColor = AuraColors.OnSurface.copy(alpha = 0.72f),
                        selectedContentColor = AuraColors.OnSurface,
                        focusedContentColor = AuraColors.Background,
                        focusedSelectedContentColor = AuraColors.Background,
                    ),
                ) {
                    Text(
                        t.label,
                        style = AuraTheme.type.label,
                        color = androidx.tv.material3.LocalContentColor.current,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        val household = LocalAppContainer.current.household
        if (household != null) {
            val state by household.store.state.collectAsState()
            androidx.tv.material3.Surface(
                onClick = onProfile,
                modifier = Modifier.testTag("profileAvatar"),
                shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)),
                colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    contentColor = AuraColors.OnSurfaceMuted,
                    focusedContainerColor = AuraColors.OnSurface,
                    focusedContentColor = AuraColors.Background,
                ),
            ) {
                Row(Modifier.padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.aura.tv.ui.profiles.ProfileAvatar(state.active, 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(state.active.name, style = AuraTheme.type.label, color = androidx.tv.material3.LocalContentColor.current, maxLines = 1)
                }
            }
        }
    }
}
