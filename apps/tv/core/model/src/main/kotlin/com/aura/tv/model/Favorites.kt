package com.aura.tv.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Favoris (« Ma liste ») du profil actif. Synchronisés avec AURA Cloud à l'étape 5. */
interface FavoritesRepository {
    fun observe(): Flow<Set<MediaId>>
    suspend fun toggle(id: MediaId)
}

class InMemoryFavoritesRepository(initial: Set<MediaId> = emptySet()) : FavoritesRepository {
    private val state = MutableStateFlow(initial)
    override fun observe(): Flow<Set<MediaId>> = state.asStateFlow()
    override suspend fun toggle(id: MediaId) = state.update { if (id in it) it - id else it + id }
}
