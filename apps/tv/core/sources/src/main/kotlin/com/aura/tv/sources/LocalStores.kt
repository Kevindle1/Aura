package com.aura.tv.sources

import com.aura.tv.model.FavoritesRepository
import com.aura.tv.model.MediaId
import com.aura.tv.model.ProgressRepository
import com.aura.tv.model.WatchProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Progression de lecture conservée sur le téléviseur (fichier JSON du dossier privé de l'app).
 * Aucune donnée sensible : identifiants AURA opaques et positions. Synchronisée avec AURA Cloud à l'étape 5.
 */
class FileProgressRepository(
    private val file: File,
    seed: Collection<WatchProgress> = emptyList(),
    private val maxEntries: Int = 2_000,
) : ProgressRepository {

    @Serializable
    private data class Entry(val id: String, val position: Long, val duration: Long, val updatedAt: Long)

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val state = MutableStateFlow(read() ?: seed.associateBy { it.mediaId })

    private fun read(): Map<MediaId, WatchProgress>? = runCatching {
        if (!file.exists()) return null
        json.decodeFromString(ListSerializer(Entry.serializer()), file.readText())
            .associate { MediaId(it.id) to WatchProgress(MediaId(it.id), it.position, it.duration, it.updatedAt) }
    }.getOrNull()

    override fun observeAll(): Flow<Map<MediaId, WatchProgress>> = state.asStateFlow()

    override suspend fun get(id: MediaId): WatchProgress? = state.value[id]

    override suspend fun save(progress: WatchProgress) = mutex.withLock {
        val current = state.value
        val merged = current[progress.mediaId]?.mergeWith(progress) ?: progress
        var next = current + (progress.mediaId to merged)
        if (next.size > maxEntries) {
            next = next.values.sortedByDescending { it.updatedAtMillis }.take(maxEntries).associateBy { it.mediaId }
        }
        state.value = next
        withContext(Dispatchers.IO) {
            atomicWrite(file, json.encodeToString(ListSerializer(Entry.serializer()),
                next.values.map { Entry(it.mediaId.value, it.positionMillis, it.durationMillis, it.updatedAtMillis) }))
        }
    }
}

/** « Ma liste » conservée sur le téléviseur. */
class FileFavoritesRepository(private val file: File, seed: Set<MediaId> = emptySet()) : FavoritesRepository {
    private val json = Json
    private val mutex = Mutex()
    private val state = MutableStateFlow(
        runCatching {
            if (file.exists()) json.decodeFromString(ListSerializer(String.serializer()), file.readText()).map(::MediaId).toSet() else null
        }.getOrNull() ?: seed,
    )

    override fun observe(): Flow<Set<MediaId>> = state.asStateFlow()

    override suspend fun toggle(id: MediaId) = mutex.withLock {
        val next = state.value.let { if (id in it) it - id else it + id }
        state.value = next
        withContext(Dispatchers.IO) {
            atomicWrite(file, json.encodeToString(ListSerializer(String.serializer()), next.map { it.value }))
        }
    }
}

/** Écriture atomique : fichier temporaire puis renommage (pas de fichier tronqué en cas de coupure). */
internal fun atomicWrite(file: File, text: String) {
    file.parentFile?.mkdirs()
    val tmp = File(file.parentFile, file.name + ".tmp")
    tmp.writeText(text)
    if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
}
