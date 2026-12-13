package com.aura.tv.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import com.aura.tv.designsystem.components.AuraChip
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.type
import com.aura.tv.model.NumberTarget
import com.aura.tv.model.preview
import com.aura.tv.model.resolve
import com.aura.tv.ui.common.tryRequestFocus
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import com.aura.tv.designsystem.AuraIcons
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraImage
import com.aura.tv.designsystem.components.ProgressLine
import com.aura.tv.designsystem.components.SingleLineText
import com.aura.tv.model.Channel
import com.aura.tv.model.currentProgram
import com.aura.tv.model.nextProgram
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.EmptyState
import com.aura.tv.ui.common.localTime
import com.aura.tv.ui.common.rememberEntryFocus
import com.aura.tv.ui.shell.LocalAllowFocusGrab
import com.aura.tv.ui.shell.LocalNow
import com.aura.tv.ui.shell.TopBarHeight

@Composable
fun LiveScreen(navigator: AuraNavigator) {
    val catalog = LocalAppContainer.current.catalog
    val version = com.aura.tv.ui.common.rememberCatalogVersion()
    val channels by produceState<List<Channel>?>(null, version) { value = catalog.channels() }
    val loaded = channels ?: run { if (!com.aura.tv.ui.common.ImportingState()) com.aura.tv.ui.common.ChannelListSkeleton(); return }
    if (loaded.isEmpty()) {
        if (!com.aura.tv.ui.common.ImportingState()) EmptyState("Télévision en direct", "Vos chaînes et le guide des programmes apparaîtront ici une fois une source ajoutée dans Réglages.")
        return
    }
    LiveContent(loaded, navigator)
}

@Composable
fun LiveContent(channels: List<Channel>, navigator: AuraNavigator) {
    val plan = LocalAppContainer.current.channelPlan
    val prefs = LocalAppContainer.current.catalogPrefs
    val favoriteIds = (prefs?.state?.collectAsState()?.value?.favoriteChannels).orEmpty()
    var favoritesOnly by remember { mutableStateOf(false) }
    val all = remember(channels) { channels.sortedBy { it.number } }
    // Mode « Favoris » : uniquement les chaînes favorites, dans l'ordre où elles ont été ajoutées.
    var query by remember { mutableStateOf("") }
    val searchable = remember(all) { all.associate { it.id.value to com.aura.tv.ui.common.SearchText.normalize("${it.number} ${it.name}") } }
    val words = com.aura.tv.ui.common.SearchText.words(query)
    val sorted = remember(all, favoritesOnly, favoriteIds, query) {
        val base = if (!favoritesOnly) all
        else favoriteIds.mapNotNull { id -> all.firstOrNull { it.id.value == id } }.ifEmpty { all }
        if (words.isEmpty()) base else base.filter { com.aura.tv.ui.common.SearchText.matches(searchable[it.id.value].orEmpty(), words) }
    }
    var selected by remember { mutableStateOf(all.first()) }
    // Recherche : le panneau de droite montre la première chaîne trouvée.
    LaunchedEffect(sorted) { if (sorted.isNotEmpty() && selected !in sorted) selected = sorted.first() }
    val entry = rememberEntryFocus("live", LocalAllowFocusGrab.current)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var focusKey by remember { mutableStateOf<String?>(null) }
    // Univers dans l'ordre des numéros (TNT 1, Cinéma / Séries 100, Sport 200…).
    val universeStarts = remember(plan) { plan.universes.associate { it.label to it.firstNumber } }
    val universes = remember(sorted) { sorted.distinctBy { it.category }.map { it.category to it } }

    fun jumpTo(channel: Channel) {
        val index = sorted.indexOf(channel).coerceAtLeast(0)
        scope.launch {
            listState.scrollToItem(index)
            focusKey = channel.id.value
        }
    }

    val numbers = rememberNumberEntry { number ->
        when (val target = plan.resolve(number, sorted)) {
            is NumberTarget.Tune -> navigator.play(target.channel.id, false)
            is NumberTarget.OpenPlatform -> navigator.openPlatform(target.platform)
            is NumberTarget.Universe -> target.firstChannel?.let(::jumpTo)
            NumberTarget.OpenGuide -> navigator.openGuide(selected.id)
            NumberTarget.Nothing -> Unit
        }
    }

    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.key.nativeKeyCode == android.view.KeyEvent.KEYCODE_GUIDE) {
                navigator.openGuide(selected.id)
                true
            } else {
                numbers.onKey(event)
            }
        },
    ) {
        Column(Modifier.fillMaxSize().padding(top = TopBarHeight + 8.dp)) {
            LazyRow(
                modifier = Modifier.focusRestorer().testTag("universes"),
                contentPadding = PaddingValues(horizontal = AuraTvMetrics.SafeHorizontal),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "guide") {
                    AuraChip(
                        text = "Guide des programmes",
                        selected = false,
                        dot = AuraColors.AccentBright,
                        onClick = { navigator.openGuide(selected.id) },
                        modifier = Modifier.testTag("openGuide"),
                    )
                }
                if (prefs != null) {
                    item(key = "favorites") {
                        AuraChip(
                            text = if (favoriteIds.isEmpty()) "Favoris" else "Favoris  ${favoriteIds.size}",
                            selected = favoritesOnly,
                            dot = AuraColors.AccentBright,
                            onClick = { if (favoriteIds.isNotEmpty() || favoritesOnly) favoritesOnly = !favoritesOnly },
                            modifier = Modifier.testTag("favoritesChip"),
                        )
                    }
                }
                if (!favoritesOnly) {
                    items(universes, key = { it.first }) { (label, first) ->
                        AuraChip(
                            text = "${universeStarts[label] ?: first.number}  $label",
                            selected = selected.category == label,
                            onClick = { jumpTo(first) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxSize()) {
              Column(Modifier.width(420.dp).fillMaxHeight()) {
                com.aura.tv.ui.common.TvSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "Chaîne ou numéro",
                    tag = "liveSearch",
                    width = 420.dp - AuraTvMetrics.SafeHorizontal - 12.dp,
                    modifier = Modifier.padding(start = AuraTvMetrics.SafeHorizontal, top = 4.dp, bottom = 10.dp),
                )
                if (sorted.isEmpty()) {
                    Text(
                        "Aucune chaîne ne correspond à « ${query.trim()} ».",
                        style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted,
                        modifier = Modifier.padding(start = AuraTvMetrics.SafeHorizontal, end = 12.dp, top = 8.dp).testTag("liveNoResult"),
                    )
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f).focusRestorer().testTag("channelList"),
                    contentPadding = PaddingValues(start = AuraTvMetrics.SafeHorizontal, end = 12.dp, top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(sorted, key = { it.id.value }) { channel ->
                        val requester = remember { FocusRequester() }
                        LaunchedEffect(focusKey) {
                            if (focusKey == channel.id.value) {
                                withFrameNanos { }
                                requester.tryRequestFocus()
                                focusKey = null
                            }
                        }
                        ChannelRow(
                            channel = channel,
                            favorite = channel.id.value in favoriteIds,
                            onClick = { navigator.play(channel.id, false) },
                            onLongClick = prefs?.let { p -> { p.toggleFavoriteChannel(channel.id.value) } },
                            modifier = with(entry) {
                                (if (channel == sorted.first()) Modifier.focusRequester(entry.default) else Modifier)
                                    .focusRequester(requester)
                                    .remembered(channel.id.value)
                                    .onFocusChanged { if (it.hasFocus) selected = channel }
                                    .testTag("channel_${channel.number}")
                            },
                        )
                    }
                }
              }
                ProgramPanel(selected, favorite = selected.id.value in favoriteIds, canFavorite = prefs != null, modifier = Modifier.weight(1f).padding(start = 24.dp, end = AuraTvMetrics.SafeHorizontal, top = 4.dp))
            }
        }
        NumberEntryOverlay(
            state = numbers,
            preview = { plan.preview(it, sorted) },
            modifier = Modifier.align(Alignment.TopEnd).padding(top = TopBarHeight + 72.dp, end = AuraTvMetrics.SafeHorizontal + 12.dp),
        )
    }
}

@Composable
private fun ChannelLogo(channel: Channel, size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(6.dp)).background(AuraColors.SurfaceRaised),
        contentAlignment = Alignment.Center,
    ) {
        if (channel.logo != null) {
            AuraImage(channel.logo, channel.name, Modifier.fillMaxSize())
        } else {
            // Monogramme quand le fournisseur ne donne pas de logo.
            Text(
                channel.name.split(' ').take(2).joinToString("") { it.take(1) }.uppercase(),
                style = AuraTheme.type.label,
                color = AuraColors.OnSurface,
            )
        }
    }
}

@Composable
private fun ChannelRow(
    channel: Channel,
    favorite: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val now = LocalNow.current
    val program = channel.currentProgram(now)
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().height(64.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AuraColors.Surface.copy(alpha = 0f),
            contentColor = AuraColors.OnSurface,
            focusedContainerColor = AuraColors.OnSurface,
            focusedContentColor = AuraColors.Background,
        ),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                channel.number.toString(),
                style = AuraTheme.type.label.copy(fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                color = LocalContentColor.current.copy(alpha = 0.85f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.width(48.dp),
            )
            Spacer(Modifier.width(12.dp))
            ChannelLogo(channel, 40.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SingleLineText(
                        channel.name, AuraTheme.type.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                        color = LocalContentColor.current, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (favorite) {
                        Spacer(Modifier.width(8.dp))
                        Icon(AuraIcons.Star, contentDescription = "Favorite", tint = LocalContentColor.current, modifier = Modifier.size(16.dp).testTag("fav_${channel.number}"))
                    }
                }
                SingleLineText(program?.title ?: "Programme indisponible", AuraTheme.type.label, color = LocalContentColor.current.copy(alpha = 0.7f))
                if (program != null) {
                    Spacer(Modifier.height(5.dp))
                    ProgressLine(program.progress(now), Modifier.fillMaxWidth(), height = 2.dp, track = LocalContentColor.current.copy(alpha = 0.18f))
                }
            }
        }
    }
}

@Composable
private fun ProgramPanel(channel: Channel, favorite: Boolean, canFavorite: Boolean, modifier: Modifier = Modifier) {
    val now = LocalNow.current
    val current = channel.currentProgram(now)
    val next = channel.nextProgram(now)
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(AuraTvMetrics.CornerRadius))) {
            AuraImage(current?.image, current?.title, Modifier.fillMaxSize())
            Box(
                Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(4.dp))
                    .background(AuraColors.Scrim.copy(alpha = 0.7f)).padding(horizontal = 8.dp, vertical = 3.dp),
            ) { Text("EN DIRECT", style = AuraTheme.type.overline, color = AuraColors.OnSurface) }
            if (canFavorite) {
                Box(
                    Modifier.align(Alignment.BottomStart).padding(12.dp).clip(RoundedCornerShape(4.dp))
                        .background(AuraColors.Scrim.copy(alpha = 0.7f)).padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        if (favorite) "Appui long sur OK : retirer des favoris" else "Appui long sur OK : ajouter aux favoris",
                        style = AuraTheme.type.label, color = AuraColors.OnSurface.copy(alpha = 0.9f),
                        modifier = Modifier.testTag("favoriteHint"),
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        if (current != null) {
            Text("${channel.number}  ·  ${channel.name.uppercase()}  ·  ${localTime(current.startMillis)} – ${localTime(current.endMillis)}", style = AuraTheme.type.overline, color = AuraColors.OnSurfaceMuted)
            Spacer(Modifier.height(6.dp))
            Text(current.title, style = AuraTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Text(current.synopsis, style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (next != null) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("À SUIVRE", style = AuraTheme.type.overline, color = AuraColors.AccentBright)
                Spacer(Modifier.width(12.dp))
                Text("${localTime(next.startMillis)}  ${next.title}", style = AuraTheme.type.label, color = AuraColors.OnSurface.copy(alpha = 0.85f), maxLines = 1)
            }
        }

    }
}
