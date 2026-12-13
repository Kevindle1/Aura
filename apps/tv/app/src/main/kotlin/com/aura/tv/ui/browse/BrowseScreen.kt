package com.aura.tv.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraChip
import com.aura.tv.designsystem.components.PosterCard
import com.aura.tv.model.MediaItem
import com.aura.tv.model.Movie
import com.aura.tv.model.Platform
import com.aura.tv.model.onPlatform
import com.aura.tv.model.Series
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.EmptyState
import com.aura.tv.ui.common.rememberEntryFocus
import com.aura.tv.ui.shell.LocalAllowFocusGrab
import com.aura.tv.ui.shell.TopBarHeight

enum class BrowseKind(val title: String, val emptyMessage: String) {
    MOVIES("Films", "Vos films apparaîtront ici une fois une source ajoutée."),
    SERIES("Séries", "Vos séries apparaîtront ici une fois une source ajoutée."),
}

private const val ALL = "Tout"

@Composable
fun BrowseScreen(kind: BrowseKind, navigator: AuraNavigator) {
    val catalog = LocalAppContainer.current.catalog
    val version = com.aura.tv.ui.common.rememberCatalogVersion()
    val items by produceState<List<MediaItem>?>(null, kind, version) {
        value = when (kind) {
            BrowseKind.MOVIES -> catalog.movies()
            BrowseKind.SERIES -> catalog.series()
        }
    }
    val loaded = items ?: run { if (!com.aura.tv.ui.common.ImportingState()) com.aura.tv.ui.common.PosterGridSkeleton(); return }
    if (loaded.isEmpty()) {
        if (!com.aura.tv.ui.common.ImportingState()) EmptyState(kind.title, kind.emptyMessage)
        return
    }
    BrowseGrid(kind, loaded, navigator)
}

@Composable
fun BrowseGrid(kind: BrowseKind, items: List<MediaItem>, navigator: AuraNavigator) {
    var genre by rememberSaveable(kind) { mutableStateOf(ALL) }
    var platformId by rememberSaveable(kind) { mutableStateOf<String?>(null) }
    val platform = platformId?.let(Platform::fromId)
    val platforms = Platform.entries.filter { p -> items.any { p in it.platforms } }
    val byPlatform = items.onPlatform(platform)
    val genres = listOf(ALL) + byPlatform.flatMap { it.genres }.groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }
    if (genre !in genres) genre = ALL
    var query by rememberSaveable(kind) { mutableStateOf("") }
    // Titres normalisés une fois par catalogue : la frappe reste fluide même avec 100 000 titres.
    val searchable = androidx.compose.runtime.remember(items) {
        items.associate { it.id.value to com.aura.tv.ui.common.SearchText.normalize(it.title) }
    }
    val words = com.aura.tv.ui.common.SearchText.words(query)
    val shown = (if (genre == ALL) byPlatform else byPlatform.filter { genre in it.genres })
        .let { list -> if (words.isEmpty()) list else list.filter { com.aura.tv.ui.common.SearchText.matches(searchable[it.id.value].orEmpty(), words) } }
    val entry = rememberEntryFocus("browse.$kind", LocalAllowFocusGrab.current)

    Column(Modifier.fillMaxSize().padding(top = TopBarHeight + 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = AuraTvMetrics.SafeHorizontal), verticalAlignment = Alignment.CenterVertically) {
            Text(kind.title, style = AuraTheme.type.headline)
            Text(
                if (words.isEmpty()) "${shown.size} ${if (kind == BrowseKind.MOVIES) "films" else "séries"}"
                else "${shown.size} résultat${if (shown.size > 1) "s" else ""}",
                style = AuraTheme.type.label,
                color = AuraColors.OnSurfaceMuted,
                modifier = Modifier.padding(start = 14.dp, top = 10.dp).testTag("browseCount"),
            )
            Spacer(Modifier.weight(1f))
            com.aura.tv.ui.common.TvSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = if (kind == BrowseKind.MOVIES) "Rechercher un film" else "Rechercher une série",
                tag = "browseSearch",
            )
        }
        Spacer(Modifier.height(14.dp))
        if (platforms.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.focusRestorer().testTag("platformChips"),
                contentPadding = PaddingValues(horizontal = AuraTvMetrics.SafeHorizontal),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "all") {
                    AuraChip(text = "Toutes les plateformes", selected = platform == null, onClick = { platformId = null })
                }
                items(platforms, key = { it.id }) { p ->
                    AuraChip(
                        text = p.label,
                        selected = p == platform,
                        dot = androidx.compose.ui.graphics.Color(p.signature),
                        onClick = { platformId = if (p == platform) null else p.id },
                        modifier = Modifier.testTag("chip_${p.id}"),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        LazyRow(
            modifier = Modifier.focusRestorer(),
            contentPadding = PaddingValues(horizontal = AuraTvMetrics.SafeHorizontal),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(genres) { g ->
                AuraChip(text = g, selected = g == genre, onClick = { genre = g })
            }
        }
        Spacer(Modifier.height(20.dp))
        if (shown.isEmpty() && words.isNotEmpty()) {
            Text(
                "Aucun${if (kind == BrowseKind.MOVIES) " film" else "e série"} ne correspond à « ${query.trim()} ».",
                style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted,
                modifier = Modifier.padding(horizontal = AuraTvMetrics.SafeHorizontal).testTag("browseNoResult"),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            modifier = Modifier.focusRestorer().testTag("browseGrid"),
            contentPadding = PaddingValues(start = AuraTvMetrics.SafeHorizontal, end = AuraTvMetrics.SafeHorizontal, top = 8.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(shown, key = { it.id.value }) { item ->
                val first = item == shown.first()
                PosterCard(
                    title = item.title,
                    subtitle = when (item) {
                        is Movie -> item.year.takeIf { it > 0 }?.toString().orEmpty()
                        is Series -> item.firstYear.takeIf { it > 0 }?.toString().orEmpty()
                    },
                    poster = item.poster,
                    width = 124.dp,
                    onClick = {
                        when (item) {
                            is Movie -> navigator.openMovie(item.id)
                            is Series -> navigator.openSeries(item.id)
                        }
                    },
                    modifier = with(entry) {
                        (if (first) Modifier.focusRequester(entry.default) else Modifier).remembered(item.id.value)
                    },
                )
            }
        }
    }
}
