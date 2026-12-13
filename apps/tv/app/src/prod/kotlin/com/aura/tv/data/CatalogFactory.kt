package com.aura.tv.data

import android.content.Context
import com.aura.tv.AppContainer
import com.aura.tv.model.CatalogRepository
import com.aura.tv.model.Channel
import com.aura.tv.model.Episode
import com.aura.tv.model.HomeContent
import com.aura.tv.model.InMemoryFavoritesRepository
import com.aura.tv.model.InMemoryProgressRepository
import com.aura.tv.model.MediaId
import com.aura.tv.model.MediaItem
import com.aura.tv.model.Movie
import com.aura.tv.model.Series
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Build « prod » : AUCUN contenu fictif. Tant que les connecteurs de sources (étape 3) n'existent pas,
 * le catalogue est vide et l'interface affiche ses états vides.
 */
object CatalogFactory {
    fun create(@Suppress("UNUSED_PARAMETER") context: Context): AppContainer =
        AppContainer(EmptyCatalog, InMemoryProgressRepository(), InMemoryFavoritesRepository())
}

private object EmptyCatalog : CatalogRepository {
    override val isDemo = false
    override fun home(): Flow<HomeContent> = flowOf(HomeContent(emptyList(), emptyList(), isDemo = false))
    override suspend fun movies(): List<Movie> = emptyList()
    override suspend fun series(): List<Series> = emptyList()
    override suspend fun channels(): List<Channel> = emptyList()
    override suspend fun movie(id: MediaId): Movie? = null
    override suspend fun seriesById(id: MediaId): Series? = null
    override suspend fun episode(id: MediaId): Episode? = null
    override suspend fun search(query: String): List<MediaItem> = emptyList()
    override suspend fun playbackUri(id: MediaId): String? = null
}
