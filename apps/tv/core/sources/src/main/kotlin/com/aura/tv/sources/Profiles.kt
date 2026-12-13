package com.aura.tv.sources

import com.aura.tv.model.FavoritesRepository
import com.aura.tv.model.MediaId
import com.aura.tv.model.ProgressRepository
import com.aura.tv.model.WatchProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Profil d'une personne du foyer : sa progression et « Ma liste » lui sont propres. */
@Serializable
data class Profile(val id: String, val name: String, val color: Int = 0) {
    val initial: String get() = name.trim().take(1).uppercase().ifEmpty { "?" }
}

/**
 * Profils du téléviseur (fichier `profiles.json` du dossier privé). Aucune donnée sensible : des
 * prénoms choisis par l'utilisateur. Le premier profil reprend les données d'avant les profils.
 */
class ProfileStore(
    private val file: File,
    private val newId: () -> String = { UUID.randomUUID().toString().replace("-", "").take(8) },
) {
    @Serializable
    data class State(val profiles: List<Profile>, val activeId: String) {
        val active: Profile get() = profiles.firstOrNull { it.id == activeId } ?: profiles.first()
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(read() ?: State(listOf(Profile(FIRST_ID, "Moi", 0)), FIRST_ID))
    val state: StateFlow<State> = _state.asStateFlow()
    val active: Profile get() = _state.value.active

    private fun read(): State? = runCatching {
        if (!file.exists()) return null
        json.decodeFromString(State.serializer(), file.readText()).takeIf { it.profiles.isNotEmpty() }
    }.getOrNull()

    private fun save(next: State) {
        _state.value = next
        runCatching { atomicWrite(file, json.encodeToString(State.serializer(), next)) }
    }

    fun select(id: String) {
        val s = _state.value
        if (s.profiles.any { it.id == id } && s.activeId != id) save(s.copy(activeId = id))
    }

    /** Ajoute un profil (nom nettoyé, couleur suivante). `null` si le nom est vide ou si la limite est atteinte. */
    fun add(name: String): Profile? {
        val clean = cleanName(name) ?: return null
        val s = _state.value
        if (s.profiles.size >= MAX) return null
        val used = s.profiles.map { it.color }.toSet()
        val color = (0 until COLORS).firstOrNull { it !in used } ?: (s.profiles.size % COLORS)
        val p = Profile(newId(), clean, color)
        save(s.copy(profiles = s.profiles + p))
        return p
    }

    fun rename(id: String, name: String): Boolean {
        val clean = cleanName(name) ?: return false
        val s = _state.value
        save(s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(name = clean) else it }))
        return true
    }

    /** Supprime un profil (jamais le dernier). [onRemoved] efface ses données. */
    fun remove(id: String, onRemoved: (String) -> Unit = {}): Boolean {
        val s = _state.value
        if (s.profiles.size <= 1 || s.profiles.none { it.id == id }) return false
        val rest = s.profiles.filterNot { it.id == id }
        save(State(rest, if (s.activeId == id) rest.first().id else s.activeId))
        onRemoved(id)
        return true
    }

    companion object {
        const val MAX = 5
        const val COLORS = 5
        const val FIRST_ID = "p1"

        fun cleanName(raw: String): String? = raw.trim().replace(Regex("\\s+"), " ").take(20).ifEmpty { null }
    }
}

/** Dossier des données d'un profil ; le premier profil garde les fichiers d'avant les profils. */
class ProfileFiles(private val root: File) {
    fun progress(id: String) = if (id == ProfileStore.FIRST_ID) File(root, "progress.json") else File(root, "profiles/$id/progress.json")
    fun favorites(id: String) = if (id == ProfileStore.FIRST_ID) File(root, "favorites.json") else File(root, "profiles/$id/favorites.json")

    fun delete(id: String) {
        if (id == ProfileStore.FIRST_ID) { progress(id).delete(); favorites(id).delete() } else File(root, "profiles/$id").deleteRecursively()
    }
}

/** Progression du profil actif : change de fichier quand on change de profil. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfiledProgressRepository(
    private val profiles: ProfileStore,
    private val files: ProfileFiles,
    private val seed: Collection<WatchProgress> = emptyList(),
) : ProgressRepository {
    private val repos = ConcurrentHashMap<String, FileProgressRepository>()
    private fun repo(id: String) = repos.getOrPut(id) {
        FileProgressRepository(files.progress(id), if (id == ProfileStore.FIRST_ID) seed else emptyList())
    }
    fun forget(id: String) { repos.remove(id) }

    override fun observeAll(): Flow<Map<MediaId, WatchProgress>> =
        profiles.state.map { it.active.id }.distinctUntilChanged().flatMapLatest { repo(it).observeAll() }

    override suspend fun get(id: MediaId): WatchProgress? = repo(profiles.active.id).get(id)
    override suspend fun save(progress: WatchProgress) = repo(profiles.active.id).save(progress)
}

/** « Ma liste » du profil actif. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfiledFavoritesRepository(
    private val profiles: ProfileStore,
    private val files: ProfileFiles,
    private val seed: Set<MediaId> = emptySet(),
) : FavoritesRepository {
    private val repos = ConcurrentHashMap<String, FileFavoritesRepository>()
    private fun repo(id: String) = repos.getOrPut(id) {
        FileFavoritesRepository(files.favorites(id), if (id == ProfileStore.FIRST_ID) seed else emptySet())
    }
    fun forget(id: String) { repos.remove(id) }

    override fun observe(): Flow<Set<MediaId>> =
        profiles.state.map { it.active.id }.distinctUntilChanged().flatMapLatest { repo(it).observe() }

    override suspend fun toggle(id: MediaId) = repo(profiles.active.id).toggle(id)
}

/** Profils du foyer et leurs données : supprimer un profil efface aussi sa progression et sa liste. */
class Household(
    val store: ProfileStore,
    private val files: ProfileFiles,
    private val progress: ProfiledProgressRepository,
    private val favorites: ProfiledFavoritesRepository,
) {
    fun remove(id: String): Boolean = store.remove(id) {
        progress.forget(it)
        favorites.forget(it)
        files.delete(it)
    }
}
