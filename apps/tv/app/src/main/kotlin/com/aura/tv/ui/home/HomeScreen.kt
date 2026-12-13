package com.aura.tv.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraMotion
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraButton
import com.aura.tv.designsystem.components.AuraCatalogCard
import com.aura.tv.designsystem.components.PlatformCard
import com.aura.tv.designsystem.components.LandscapeCard
import com.aura.tv.designsystem.components.ChannelLogoCard
import com.aura.tv.model.HomeSectionKind
import com.aura.tv.designsystem.components.PosterCard
import com.aura.tv.designsystem.components.SectionTitle
import com.aura.tv.model.Formatting
import com.aura.tv.model.HomeContent
import com.aura.tv.model.HomeSection
import com.aura.tv.model.HomeTile
import com.aura.tv.model.MediaItem
import com.aura.tv.model.Movie
import com.aura.tv.model.Series
import com.aura.tv.model.currentProgram
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.EmptyState
import com.aura.tv.ui.common.EntryFocus
import com.aura.tv.ui.common.FocusInfo
import com.aura.tv.ui.common.ImmersiveBackdrop
import com.aura.tv.ui.common.rememberEntryFocus
import com.aura.tv.ui.common.rememberPivotSpec
import com.aura.tv.ui.common.toFocusInfo
import com.aura.tv.ui.shell.LocalAllowFocusGrab
import com.aura.tv.ui.shell.LocalNow

/** Hauteur de la zone d'information en haut d'écran ; les rangées défilent sous cette ligne. */
private val InfoAreaHeight = 320.dp

/** Distance entre le haut d'une rangée et le haut de ses cartes (titre de rangée + espacement). */
private val RowHeaderHeight = 38.dp

private val HomePosterWidth = 112.dp

@Composable
fun HomeScreen(navigator: AuraNavigator) {
    val container = LocalAppContainer.current
    val vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(container.catalog))
    val state by vm.state.collectAsStateWithLifecycle()
    when (val s = state) {
        HomeUiState.Loading -> com.aura.tv.ui.common.ImportingState()
        HomeUiState.Empty ->
            if (container.sources != null) {
                val sources by container.sources.sources.collectAsStateWithLifecycle()
                when {
                    // Accueil d'un premier lancement seulement : jamais quand une source existe.
                    sources.isEmpty() -> WelcomeScreen(onAddSource = navigator.openAddSource)
                    com.aura.tv.ui.common.ImportingState() -> Unit
                    else -> EmptyState(
                        title = "Aucun contenu à afficher",
                        message = "Votre source est enregistrée mais aucun film, série ou chaîne n'est visible. Vérifiez les catégories masquées dans Réglages › Catalogue, ou lancez « Synchroniser » dans Réglages › Sources.",
                    )
                }
            } else {
                EmptyState(
                    title = "Bienvenue dans AURA",
                    message = "Ajoutez une source (M3U, Xtream Codes, Jellyfin ou Emby) dans Réglages pour retrouver vos films, séries et chaînes ici.",
                )
            }
        is HomeUiState.Ready -> HomeContentView(s.content, navigator)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeContentView(
    content: HomeContent,
    navigator: AuraNavigator,
    screenKey: String = "home",
    featuredOverline: String = "À la une",
) {
    val now = LocalNow.current
    val featured = content.featured.firstOrNull()
    val featuredInfo = featured?.toFocusInfo(overline = featuredOverline)
    var focused by remember { mutableStateOf(featuredInfo) }
    // Sans « À la une » (ex. source avec seulement des chaînes), les rangées commencent sous la zone d'info.
    var heroHasFocus by remember { mutableStateOf(featured != null) }
    val entry = rememberEntryFocus(screenKey, LocalAllowFocusGrab.current)
    val listState = rememberLazyListState()

    // Aperçu vidéo : film ou chaîne focalisé quelques secondes (jamais la mise en avant ni une série).
    var previewTile by remember { mutableStateOf<HomeTile?>(null) }
    val previewId = when (val t = previewTile) {
        is HomeTile.Poster -> (t.item as? Movie)?.id
        is HomeTile.Live -> t.channel.id
        else -> null
    }

    val open: (HomeTile) -> Unit = { tile ->
        // Coupe l'aperçu avant la lecture : beaucoup d'abonnements n'acceptent qu'une connexion.
        previewTile = null
        when (tile) {
            is HomeTile.Poster -> openItem(tile.item, navigator)
            is HomeTile.Resume -> navigator.play(tile.episode?.id ?: tile.item.id, true)
            is HomeTile.Live -> navigator.play(tile.channel.id, false)
            is HomeTile.PlatformEntry -> navigator.openPlatform(tile.platform)
        }
    }

    Box(Modifier.fillMaxSize()) {
        ImmersiveBackdrop(image = (if (heroHasFocus) featuredInfo else focused)?.backdrop)
        com.aura.tv.ui.common.VideoPreview(if (heroHasFocus) null else previewId)
        // Halo de la plateforme focalisée : on reconnaît Netflix, Disney+… à la couleur.
        val tint = if (heroHasFocus) null else focused?.tint
        val tintAlpha by animateFloatAsState(if (tint != null) 1f else 0f, tween(AuraMotion.StandardMillis), label = "tint")
        var lastTint by remember { mutableStateOf(Color.Transparent) }
        if (tint != null) lastTint = Color(tint)
        SignatureHalo(lastTint, Modifier.alpha(tintAlpha))

        // Panneau d'information de l'élément focalisé (masqué quand le focus est dans « À la une »).
        val infoAlpha by animateFloatAsState(if (heroHasFocus) 0f else 1f, tween(AuraMotion.StandardMillis), label = "info")
        FocusedInfoPanel(
            info = focused,
            modifier = Modifier
                .padding(start = AuraTvMetrics.SafeHorizontal)
                .height(InfoAreaHeight)
                .fillMaxWidth(0.55f)
                .alpha(infoAlpha),
        )

        // Pivot vertical : la rangée focalisée s'aligne juste sous la zone d'information.
        CompositionLocalProvider(LocalBringIntoViewSpec provides rememberPivotSpec(InfoAreaHeight + RowHeaderHeight)) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .fadeAbove(InfoAreaHeight, enabled = !heroHasFocus)
                    .testTag("homeRows"),
                contentPadding = PaddingValues(top = if (featured == null) InfoAreaHeight else 0.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(AuraTvMetrics.RowGap),
            ) {
                if (featured != null && featuredInfo != null) {
                    item(key = "hero") {
                        Hero(
                            item = featured,
                            info = featuredInfo,
                            visible = heroHasFocus,
                            entry = entry,
                            navigator = navigator,
                            modifier = Modifier
                                .height(InfoAreaHeight - AuraTvMetrics.RowGap)
                                .onFocusChanged { heroHasFocus = it.hasFocus },
                        )
                    }
                }
                items(content.sections, key = { it.id }) { section ->
                    HomeRow(
                        section = section,
                        entry = entry,
                        onFocus = { focused = it.toFocusInfo(now); previewTile = it },
                        onOpen = open,
                    )
                }
            }
        }
    }
}

private fun openItem(item: MediaItem, navigator: AuraNavigator) = when (item) {
    is Movie -> navigator.openMovie(item.id)
    is Series -> navigator.openSeries(item.id)
}

@Composable
private fun Hero(
    item: MediaItem,
    info: FocusInfo,
    visible: Boolean,
    entry: EntryFocus,
    navigator: AuraNavigator,
    modifier: Modifier = Modifier,
) {
    // S'efface quand le focus descend dans les rangées : le panneau d'information prend le relais.
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(AuraMotion.StandardMillis), label = "hero")
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = AuraTvMetrics.SafeHorizontal)
            .alpha(alpha),
        verticalArrangement = Arrangement.Bottom,
    ) {
        InfoText(info, synopsisLines = 2)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.focusRestorer(entry.default).focusGroup()) {
            with(entry) {
                AuraButton(
                    text = "Lecture",
                    icon = AuraIcons.Play,
                    onClick = { navigator.play(item.id, false) },
                    modifier = Modifier.focusRequester(entry.default).remembered("hero.play").testTag("heroPlay"),
                )
                AuraButton(
                    text = "Plus d'infos",
                    onClick = { openItem(item, navigator) },
                    modifier = Modifier.remembered("hero.info"),
                )
            }
        }
    }
}

/** Surtitre, titre, ligne de métadonnées, synopsis : la hiérarchie typographique commune. */
@Composable
fun InfoText(info: FocusInfo, synopsisLines: Int, modifier: Modifier = Modifier, titleStyleLarge: Boolean = true) {
    Column(modifier) {
        if (info.overline != null) {
            Text(info.overline.uppercase(), style = AuraTheme.type.overline, color = LocalOverlineColor.current)
            Spacer(Modifier.height(4.dp))
        }
        Text(
            info.title,
            style = if (titleStyleLarge) AuraTheme.type.display else AuraTheme.type.headline,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(info.meta, style = AuraTheme.type.label, color = AuraColors.OnSurface.copy(alpha = 0.78f), maxLines = 1)
        if (info.synopsis.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                info.synopsis,
                style = AuraTheme.type.body,
                color = AuraColors.OnSurfaceMuted,
                maxLines = synopsisLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(470.dp),
            )
        }
    }
}

/** Couleur des surtitres (« À LA UNE »…) ; une page plateforme y met sa couleur signature. */
val LocalOverlineColor = androidx.compose.runtime.staticCompositionLocalOf { AuraColors.OnSurfaceMuted }

/** Halo diffus en haut à gauche, à la couleur signature d'une plateforme. */
@Composable
fun SignatureHalo(color: Color, modifier: Modifier = Modifier, strength: Float = 0.42f) {
    Box(
        modifier
            .fillMaxSize()
            .drawWithContent {
                drawRect(
                    Brush.radialGradient(
                        0f to color.copy(alpha = strength),
                        0.55f to color.copy(alpha = strength * 0.25f),
                        1f to Color.Transparent,
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.12f, size.height * 0.05f),
                        radius = size.width * 0.75f,
                    ),
                )
            },
    )
}

@Composable
private fun FocusedInfoPanel(info: FocusInfo?, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.BottomStart) {
        AnimatedContent(
            targetState = info,
            transitionSpec = { fadeIn(tween(AuraMotion.StandardMillis)) togetherWith fadeOut(tween(AuraMotion.FastMillis)) },
            contentKey = { it?.key },
            label = "focusInfo",
        ) { current ->
            if (current != null) InfoText(current, synopsisLines = 2, modifier = Modifier.padding(bottom = 20.dp), titleStyleLarge = false)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeRow(
    section: HomeSection,
    entry: EntryFocus,
    onFocus: (HomeTile) -> Unit,
    onOpen: (HomeTile) -> Unit,
) {
    val now = LocalNow.current
    Column {
        SectionTitle(section.title, Modifier.padding(start = AuraTvMetrics.SafeHorizontal, bottom = 12.dp))
        // Pivot horizontal : la carte focalisée reste alignée sur la marge de gauche.
        CompositionLocalProvider(LocalBringIntoViewSpec provides rememberPivotSpec(AuraTvMetrics.SafeHorizontal)) {
            LazyRow(
                modifier = Modifier.focusRestorer().testTag("row_${section.id}"),
                contentPadding = PaddingValues(horizontal = AuraTvMetrics.SafeHorizontal),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(section.tiles, key = { it.key }) { tile ->
                    val tileModifier = with(entry) { Modifier.remembered("${section.id}.${tile.key}") }
                    when (tile) {
                        is HomeTile.Poster -> PosterCard(
                            title = tile.item.title,
                            poster = tile.item.poster,
                            width = HomePosterWidth,
                            onClick = { onOpen(tile) },
                            onFocused = { onFocus(tile) },
                            modifier = tileModifier,
                        )
                        is HomeTile.Resume -> LandscapeCard(
                            title = tile.item.title,
                            subtitle = tile.episode?.let { "${it.code}  ·  ${it.title}" } ?: Formatting.remaining(tile.progress.remainingMillis),
                            image = tile.episode?.still ?: tile.item.backdrop,
                            progress = tile.progress.fraction,
                            onClick = { onOpen(tile) },
                            onFocused = { onFocus(tile) },
                            modifier = tileModifier,
                        )
                        is HomeTile.PlatformEntry -> {
                            val platform = tile.platform
                            if (platform == null) {
                                AuraCatalogCard(onClick = { onOpen(tile) }, onFocused = { onFocus(tile) }, modifier = tileModifier.testTag("platform_aura"))
                            } else {
                                PlatformCard(platform, onClick = { onOpen(tile) }, onFocused = { onFocus(tile) }, modifier = tileModifier.testTag("platform_${platform.id}"))
                            }
                        }
                        is HomeTile.Live -> if (section.kind == HomeSectionKind.LIVE) {
                            val program = tile.channel.currentProgram(now)
                            ChannelLogoCard(
                                number = tile.channel.number,
                                name = tile.channel.name,
                                logo = tile.channel.logo,
                                program = program?.title,
                                progress = program?.progress(now),
                                onClick = { onOpen(tile) },
                                onFocused = { onFocus(tile) },
                                modifier = tileModifier.testTag("homeChannel_${tile.channel.number}"),
                            )
                        } else {
                            val program = tile.channel.currentProgram(now)
                            LandscapeCard(
                                title = program?.title ?: tile.channel.name,
                                overline = tile.channel.name,
                                image = program?.image,
                                progress = program?.progress(now),
                                onClick = { onOpen(tile) },
                                onFocused = { onFocus(tile) },
                                modifier = tileModifier,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Masque en fondu : les rangées qui remontent au-dessus de la zone d'information disparaissent
 * au lieu de passer sous le panneau et la barre d'onglets.
 */
private fun Modifier.fadeAbove(limit: androidx.compose.ui.unit.Dp, enabled: Boolean): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (enabled) {
                val end = limit.toPx() - 6.dp.toPx()
                val start = end - 28.dp.toPx()
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        (start / size.height) to Color.Transparent,
                        (end / size.height) to Color.Black,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
