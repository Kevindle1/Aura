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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraButton
import com.aura.tv.designsystem.components.DemoBadge
import com.aura.tv.designsystem.components.PosterCard
import com.aura.tv.designsystem.components.SectionTitle
import com.aura.tv.model.Formatting
import com.aura.tv.model.MediaId
import com.aura.tv.model.MediaItem
import com.aura.tv.model.Movie
import com.aura.tv.model.WatchProgress
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.ImmersiveBackdrop
import com.aura.tv.ui.common.metaLine
import kotlinx.coroutines.launch

private class MovieDetailData(val movie: Movie, val related: List<Movie>)

@Composable
fun MovieDetailScreen(id: MediaId, navigator: AuraNavigator) {
    val container = LocalAppContainer.current
    val data by produceState<MovieDetailData?>(null, id) {
        val movie = container.catalog.movie(id) ?: return@produceState
        val related = container.catalog.movies()
            .filter { it.id != id }
            .sortedByDescending { other -> other.genres.count { it in movie.genres } }
            .take(8)
        value = MovieDetailData(movie, related)
    }
    val progressMap by container.progress.observeAll().collectAsState(emptyMap())
    val favorites by container.favorites.observe().collectAsState(emptySet())
    val d = data ?: return
    MovieDetailContent(
        movie = d.movie,
        related = d.related,
        // Progression de la version regardée le plus récemment (les versions sont des flux distincts).
        progress = (listOf(d.movie.id) + d.movie.versions.map { it.id }).mapNotNull { progressMap[it] }.maxByOrNull { it.updatedAtMillis },
        isFavorite = d.movie.id in favorites || id in favorites,
        isDemo = container.catalog.isDemo,
        navigator = navigator,
    )
}

@Composable
fun MovieDetailContent(
    movie: Movie,
    related: List<Movie>,
    progress: WatchProgress?,
    isFavorite: Boolean,
    isDemo: Boolean,
    navigator: AuraNavigator,
) {
    val favorites = LocalAppContainer.current.favorites
    val scope = rememberCoroutineScope()
    val primary = remember { FocusRequester() }
    LaunchedEffect(movie.id) {
        withFrameNanos { }
        primary.tryRequestFocus()
    }
    val resumable = progress?.isResumable == true
    // Version choisie : celle de la reprise, sinon la version principale.
    var version by remember(movie.id) {
        mutableStateOf(movie.versions.firstOrNull { it.id == progress?.mediaId } ?: movie.versions.firstOrNull())
    }
    val playId = version?.id ?: movie.id

    Box(Modifier.fillMaxSize()) {
        ImmersiveBackdrop(movie.backdrop, debounce = false)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                Column(
                    Modifier
                        .height(420.dp)
                        .padding(start = AuraTvMetrics.SafeHorizontal, top = 56.dp),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    DetailHeader(movie, isDemo)
                    Spacer(Modifier.height(22.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.focusRestorer(primary).focusGroup(),
                    ) {
                        if (resumable) {
                            AuraButton(
                                text = "Reprendre",
                                secondaryText = Formatting.remaining(progress.remainingMillis),
                                icon = AuraIcons.Play,
                                onClick = { navigator.play(playId, true) },
                                modifier = Modifier.focusRequester(primary).testTag("primaryAction"),
                            )
                            AuraButton(text = "Depuis le début", icon = AuraIcons.Restart, onClick = { navigator.play(playId, false) })
                        } else {
                            AuraButton(
                                text = "Lecture",
                                icon = AuraIcons.Play,
                                onClick = { navigator.play(playId, false) },
                                modifier = Modifier.focusRequester(primary).testTag("primaryAction"),
                            )
                        }
                        if (movie.versions.size > 1) {
                            // Bouton cyclique : OK passe à la version suivante (4K, VOSTFR, autre source…).
                            AuraButton(
                                text = version?.label ?: "Version",
                                secondaryText = "${movie.versions.indexOf(version) + 1}/${movie.versions.size}",
                                onClick = {
                                    val i = movie.versions.indexOf(version)
                                    version = movie.versions[(i + 1) % movie.versions.size]
                                },
                                modifier = Modifier.testTag("versionButton"),
                            )
                        }
                        AuraButton(
                            text = if (isFavorite) "Dans ma liste" else "Ma liste",
                            icon = if (isFavorite) AuraIcons.Check else AuraIcons.Plus,
                            onClick = { scope.launch { favorites.toggle(movie.id) } },
                        )
                    }
                }
            }
            if (related.isNotEmpty()) {
                item {
                    Column(Modifier.padding(top = 36.dp)) {
                        SectionTitle("Vous aimerez aussi", Modifier.padding(start = AuraTvMetrics.SafeHorizontal, bottom = 12.dp))
                        LazyRow(
                            modifier = Modifier.focusRestorer(),
                            contentPadding = PaddingValues(horizontal = AuraTvMetrics.SafeHorizontal),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(related, key = { it.id.value }) { other ->
                                PosterCard(
                                    title = other.title,
                                    subtitle = other.year.takeIf { it > 0 }?.toString().orEmpty(),
                                    poster = other.poster,
                                    width = 112.dp,
                                    onClick = { navigator.openMovie(other.id) },
                                )
                            }
                        }
                    }
                }
            }
            movie.attribution?.let { credit ->
                item { Attribution(credit) }
            }
        }
    }
}

/** En-tête commun aux fiches : surtitre, titre, métadonnées, générique, synopsis. */
@Composable
fun DetailHeader(item: MediaItem, isDemo: Boolean, overline: String? = null, synopsisLines: Int = 3) {
    Column(Modifier.width(560.dp)) {
        Row {
            if (isDemo) {
                DemoBadge()
                Spacer(Modifier.width(10.dp))
            }
            Text((overline ?: item.genres.joinToString("  ·  ")).uppercase(), style = AuraTheme.type.overline, color = AuraColors.OnSurfaceMuted)
        }
        Spacer(Modifier.height(10.dp))
        Text(item.title, style = AuraTheme.type.display, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        Text(item.metaLine(), style = AuraTheme.type.label, color = AuraColors.OnSurface.copy(alpha = 0.8f))
        val credits = when (item) {
            is Movie -> listOfNotNull(
                item.directors.takeIf { it.isNotEmpty() }?.let { "Réalisation  " + it.joinToString(", ") },
                item.cast.takeIf { it.isNotEmpty() }?.let { "Avec  " + it.take(3).joinToString(", ") },
            )
            is com.aura.tv.model.Series -> listOfNotNull(
                item.creators.takeIf { it.isNotEmpty() }?.let { "Création  " + it.joinToString(", ") },
            )
        }
        if (credits.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(credits.joinToString("     "), style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (item is Movie && (item.audioLanguages.isNotEmpty() || item.subtitleLanguages.isNotEmpty())) {
            Spacer(Modifier.height(4.dp))
            Text(
                listOfNotNull(
                    item.audioLanguages.takeIf { it.isNotEmpty() }?.let { "Audio  " + it.joinToString(", ") },
                    item.subtitleLanguages.takeIf { it.isNotEmpty() }?.let { "Sous-titres  " + it.joinToString(", ") },
                ).joinToString("     "),
                style = AuraTheme.type.label,
                color = AuraColors.OnSurfaceMuted,
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(item.synopsis, style = AuraTheme.type.body, color = AuraColors.OnSurface.copy(alpha = 0.86f), maxLines = synopsisLines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Attribution(text: String) {
    Text(
        text,
        style = AuraTheme.type.label,
        color = AuraColors.OnSurfaceMuted.copy(alpha = 0.8f),
        modifier = Modifier.padding(start = AuraTvMetrics.SafeHorizontal, top = 28.dp),
    )
}
