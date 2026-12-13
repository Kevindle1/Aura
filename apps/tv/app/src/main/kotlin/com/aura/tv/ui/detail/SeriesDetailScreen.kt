package com.aura.tv.ui.detail

import com.aura.tv.ui.common.tryRequestFocus
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraButton
import com.aura.tv.designsystem.components.AuraChip
import com.aura.tv.designsystem.components.LandscapeCard
import com.aura.tv.model.Episode
import com.aura.tv.model.Formatting
import com.aura.tv.model.MediaId
import com.aura.tv.model.Series
import com.aura.tv.model.WatchProgress
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.ImmersiveBackdrop
import kotlinx.coroutines.launch

/** Épisode à proposer : le dernier entamé, sinon celui qui suit le dernier terminé, sinon le premier. */
fun nextEpisodeToWatch(series: Series, progress: Map<MediaId, WatchProgress>): Pair<Episode, WatchProgress?>? {
    val episodes = series.seasons.sortedBy { it.number }.flatMap { s -> s.episodes.sortedBy { it.number } }
    if (episodes.isEmpty()) return null
    val latest = episodes.mapNotNull { ep -> progress[ep.id]?.let { ep to it } }.maxByOrNull { it.second.updatedAtMillis }
        ?: return episodes.first() to null
    val (episode, p) = latest
    if (!p.isCompleted) return episode to p
    val next = episodes.getOrNull(episodes.indexOf(episode) + 1) ?: return episodes.first() to null
    return next to progress[next.id]
}

@Composable
fun SeriesDetailScreen(id: MediaId, navigator: AuraNavigator) {
    val container = LocalAppContainer.current
    val series by produceState<Series?>(null, id) { value = container.catalog.seriesById(id) }
    val progressMap by container.progress.observeAll().collectAsState(emptyMap())
    val favorites by container.favorites.observe().collectAsState(emptySet())
    val s = series ?: return
    SeriesDetailContent(s, progressMap, id in favorites, container.catalog.isDemo, navigator)
}

@Composable
fun SeriesDetailContent(
    series: Series,
    progress: Map<MediaId, WatchProgress>,
    isFavorite: Boolean,
    isDemo: Boolean,
    navigator: AuraNavigator,
) {
    val favorites = LocalAppContainer.current.favorites
    val scope = rememberCoroutineScope()
    val primary = remember { FocusRequester() }
    val target = nextEpisodeToWatch(series, progress)
    var seasonNumber by rememberSaveable(series.id.value) { mutableIntStateOf(target?.first?.seasonNumber ?: series.seasons.first().number) }
    val season = series.seasons.first { it.number == seasonNumber }

    LaunchedEffect(series.id) {
        withFrameNanos { }
        primary.tryRequestFocus()
    }

    Box(Modifier.fillMaxSize()) {
        ImmersiveBackdrop(series.backdrop, debounce = false)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                Column(
                    Modifier.height(292.dp).padding(start = AuraTvMetrics.SafeHorizontal, top = 24.dp),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    DetailHeader(series, isDemo, overline = "Série  ·  " + series.genres.joinToString("  ·  "), synopsisLines = 2)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.focusRestorer(primary).focusGroup()) {
                        if (target != null) {
                            val (episode, p) = target
                            val resuming = p?.isResumable == true
                            AuraButton(
                                text = if (resuming) "Reprendre" else "Lecture",
                                secondaryText = episode.code,
                                icon = AuraIcons.Play,
                                onClick = { navigator.play(episode.id, resuming) },
                                modifier = Modifier.focusRequester(primary).testTag("primaryAction"),
                            )
                        }
                        AuraButton(
                            text = if (isFavorite) "Dans ma liste" else "Ma liste",
                            icon = if (isFavorite) AuraIcons.Check else AuraIcons.Plus,
                            onClick = { scope.launch { favorites.toggle(series.id) } },
                        )
                    }
                }
            }
            item {
                Column(Modifier.padding(top = 22.dp)) {
                    if (series.seasons.size > 1) {
                        LazyRow(
                            modifier = Modifier.focusRestorer(),
                            contentPadding = PaddingValues(horizontal = AuraTvMetrics.SafeHorizontal),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(series.seasons, key = { it.number }) { s ->
                                AuraChip(text = "Saison ${s.number}", selected = s.number == seasonNumber, onClick = { seasonNumber = s.number })
                            }
                        }
                    } else {
                        Text(
                            "Saison ${season.number}  ·  ${season.episodes.size} épisodes",
                            style = AuraTheme.type.title,
                            modifier = Modifier.padding(start = AuraTvMetrics.SafeHorizontal),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    LazyRow(
                        modifier = Modifier.focusRestorer().testTag("episodes"),
                        contentPadding = PaddingValues(horizontal = AuraTvMetrics.SafeHorizontal),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(season.episodes, key = { it.id.value }) { ep ->
                            val p = progress[ep.id]
                            LandscapeCard(
                                title = ep.title,
                                overline = "Épisode ${ep.number}",
                                subtitle = when {
                                    p?.isCompleted == true -> "Vu"
                                    p?.isResumable == true -> Formatting.remaining(p.remainingMillis)
                                    else -> Formatting.duration(ep.durationMinutes)
                                },
                                image = ep.still,
                                progress = p?.takeIf { it.isResumable || it.isCompleted }?.fraction,
                                width = 212.dp,
                                onClick = { navigator.play(ep.id, p?.isResumable == true) },
                            )
                        }
                    }
                }
            }
            series.attribution?.let { item { Attribution(it) } }
        }
    }
}
