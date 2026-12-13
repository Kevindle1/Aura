package com.aura.tv.model

import kotlinx.coroutines.flow.Flow

/** Rubriques de l'accueil (cahier des charges §7). L'ordre et la visibilité seront personnalisables par profil. */
enum class HomeSectionKind {
    FEATURED, CONTINUE_WATCHING, SERIES_IN_PROGRESS, FAVORITES, RECENTLY_ADDED,
    MY_MOVIES, MY_SERIES, LIVE, RECENTLY_VIEWED,
}

sealed interface HomeTile {
    val key: String

    data class Poster(val item: MediaItem) : HomeTile {
        override val key: String get() = item.id.value
    }

    /** Vignette paysage de reprise : film ou épisode avec sa progression. */
    data class Resume(
        val item: MediaItem,
        val episode: Episode?,
        val progress: WatchProgress,
    ) : HomeTile {
        override val key: String get() = (episode?.id ?: item.id).value
    }

    data class Live(val channel: Channel) : HomeTile {
        override val key: String get() = channel.id.value
    }
}

data class HomeSection(val kind: HomeSectionKind, val title: String, val tiles: List<HomeTile>)

data class HomeContent(
    val featured: List<MediaItem>,
    val sections: List<HomeSection>,
    /** Vrai uniquement pour le contenu de démonstration (build « demo ») : affiché clairement à l'écran. */
    val isDemo: Boolean,
)

/**
 * Contrat du catalogue vu par l'interface TV.
 *
 * Implémentations : catalogue de démonstration (flavor demo) ; plus tard, base Room
 * alimentée par les connecteurs de sources (étape 3).
 */
interface CatalogRepository {
    val isDemo: Boolean

    fun home(): Flow<HomeContent>
    suspend fun movies(): List<Movie>
    suspend fun series(): List<Series>
    suspend fun channels(): List<Channel>
    suspend fun movie(id: MediaId): Movie?
    suspend fun seriesById(id: MediaId): Series?
    suspend fun episode(id: MediaId): Episode?
    suspend fun search(query: String): List<MediaItem>

    /** Flux de lecture résolu localement. Ne doit jamais être journalisé (il peut contenir des secrets de source). */
    suspend fun playbackUri(id: MediaId): String?
}

/** Progression de lecture locale (synchronisée avec AURA Cloud à l'étape 5). */
interface ProgressRepository {
    fun observeAll(): Flow<Map<MediaId, WatchProgress>>
    suspend fun get(id: MediaId): WatchProgress?
    suspend fun save(progress: WatchProgress)
}
