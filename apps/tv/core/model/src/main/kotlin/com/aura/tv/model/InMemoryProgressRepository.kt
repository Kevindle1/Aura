package com.aura.tv.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Stockage en mémoire de la progression (prototype). Remplacé par Room + sync à l'étape 5. */
class InMemoryProgressRepository(initial: Collection<WatchProgress> = emptyList()) : ProgressRepository {
    private val state = MutableStateFlow(initial.associateBy { it.mediaId })

    override fun observeAll(): Flow<Map<MediaId, WatchProgress>> = state.asStateFlow()

    override suspend fun get(id: MediaId): WatchProgress? = state.value[id]

    override suspend fun save(progress: WatchProgress) {
        state.update { current ->
            val merged = current[progress.mediaId]?.mergeWith(progress) ?: progress
            current + (progress.mediaId to merged)
        }
    }
}
