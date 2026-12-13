package com.aura.tv.sources

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Chiffrement local des données sensibles. Implémentation Android : clé AES-GCM du Keystore,
 * non exportable (voir app/…/KeystoreVault.kt).
 */
interface Vault {
    fun seal(plain: ByteArray): ByteArray
    fun open(sealed: ByteArray): ByteArray
}

/** État d'une source dans les réglages. */
data class SourceState(
    val config: SourceConfig,
    val status: Status,
    val snapshot: SourceSnapshot? = null,
    /** Message d'erreur affichable (français, sans URL ni identifiant). */
    val error: String? = null,
    /** Avancement de la synchronisation en cours (« Films : 42 000 »). */
    val progress: String? = null,
) {
    enum class Status { SYNCING, READY, ERROR }

    val channelCount get() = snapshot?.channels?.size ?: 0
    val movieCount get() = snapshot?.movies?.size ?: 0
    val seriesCount get() = snapshot?.series?.size ?: 0
    val guideCount get() = snapshot?.programs?.size ?: 0
}

/**
 * Gestion des sources : ajout (test de connexion compris), synchronisation, suppression, cache.
 *
 * Sur disque, dans [dir] :
 *  - `sources.json` : configurations, sans aucun secret ;
 *  - `secrets/<id>.bin` : secrets chiffrés par le [Vault] ;
 *  - `cache/<id>.bin` : dernier catalogue lu, chiffré (une URL de flux M3U peut contenir des identifiants).
 */
class SourceManager(
    private val dir: File,
    private val vault: Vault,
    connectors: List<SourceConnector>,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString().replace("-", "").take(10) },
) {
    private val connectors = connectors.associateBy { it.type }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val sealedFiles = SealedFiles(vault)
    private val mutex = Mutex()
    private val secrets = ConcurrentHashMap<String, SourceSecrets>()
    private val episodeCache = ConcurrentHashMap<String, List<SEpisode>>()

    private val state = MutableStateFlow<List<SourceState>>(emptyList())
    val sources: StateFlow<List<SourceState>> = state.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    /** Vrai une fois les configurations et caches relus depuis le disque. */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    val types: List<SourceType> get() = SourceType.entries.filter { it in connectors }

    private val configFile get() = File(dir, "sources.json")
    private fun secretFile(id: String) = File(dir, "secrets/$id.bin")
    private fun cacheFile(id: String) = File(dir, "cache/$id.bin")

    /** Relit les sources et leurs caches, puis resynchronise celles dont le cache est plus vieux que [maxAgeMillis]. */
    fun start(maxAgeMillis: Long = 12 * 3_600_000L) {
        // Aucune source enregistrée : rien à relire, l'interface n'attend pas.
        if (!configFile.exists()) { _loaded.value = true; return }
        scope.launch {
            load()
            state.value.filter { s -> s.snapshot == null || clock() - s.snapshot.fetchedAtMillis > maxAgeMillis }
                .forEach { sync(it.config.id) }
        }
    }

    suspend fun load() = withContext(Dispatchers.IO) {
        val configs = runCatching {
            if (configFile.exists()) json.decodeFromString(ListSerializer(SourceConfig.serializer()), configFile.readText()) else emptyList()
        }.getOrDefault(emptyList())
        val states = configs.map { config ->
            runCatching { secrets[config.id] = json.decodeFromString(SourceSecrets.serializer(), String(vault.open(secretFile(config.id).readBytes()))) }
            // Cache illisible (ancien format, clé perdue) : on l'ignore, la source sera resynchronisée.
            val snapshot = runCatching { readCache(config.id) }.getOrNull()
            when {
                secrets[config.id] == null -> SourceState(config, SourceState.Status.ERROR, snapshot,
                    "Identifiants illisibles sur cet appareil : supprimez puis ajoutez à nouveau la source.")
                else -> SourceState(config, SourceState.Status.READY, snapshot)
            }
        }
        state.value = states
        _loaded.value = true
    }

    /**
     * Teste la connexion, lit le catalogue et enregistre la source. Lève [SourceException] avec un
     * message affichable ; rien n'est enregistré en cas d'échec.
     */
    suspend fun add(draft: SourceDraft, onProgress: (String) -> Unit = {}): SourceState = withContext(SyncProgress(onProgress)) {
        val connector = connectors[draft.type]
            ?: throw SourceException(SourceException.Kind.INVALID_INPUT, "Type de source non pris en charge.")
        val id = newId()
        onProgress("Connexion au serveur…")
        val connected = connector.connect(id, draft, clock())
        // Le guide (parfois des centaines de Mo) est chargé après l'enregistrement, en arrière-plan.
        val snapshot = withContext(DeferGuide) { connector.fetch(connected.config, connected.secrets, clock()) }
        onProgress("Enregistrement…")
        val added = SourceState(connected.config, SourceState.Status.READY, snapshot)
        mutex.withLock {
            withContext(Dispatchers.IO) {
                writeSealed(secretFile(id), json.encodeToString(SourceSecrets.serializer(), connected.secrets))
                writeCache(id, snapshot)
                secrets[id] = connected.secrets
                state.update { it + added }
                saveConfigs()
            }
        }
        scope.launch { loadGuide(id) }
        added
    }

    /**
     * Charge le guide d'une source déjà enregistrée, en arrière-plan (état SYNCING, avancement en Mo).
     * Le catalogue reste utilisable pendant ce temps ; un guide indisponible n'est pas une erreur.
     */
    suspend fun loadGuide(id: String) {
        val current = state.value.firstOrNull { it.config.id == id } ?: return
        if (current.status == SourceState.Status.SYNCING) return
        val connector = connectors[current.config.type] ?: return
        val secret = secrets[id] ?: return
        val snapshot = current.snapshot ?: return
        replace(id) { it.copy(status = SourceState.Status.SYNCING, progress = "Guide des programmes…") }
        try {
            val programs = withContext(SyncProgress { text -> replace(id) { it.copy(progress = text) } }) {
                connector.guide(current.config, secret, snapshot, clock())
            }
            if (programs.isNullOrEmpty()) {
                replace(id) { it.copy(status = SourceState.Status.READY, progress = null) }
                return
            }
            val latest = state.value.firstOrNull { it.config.id == id }?.snapshot ?: return
            val updated = latest.copy(programs = programs)
            withContext(Dispatchers.IO) { writeCache(id, updated) }
            replace(id) { it.copy(status = SourceState.Status.READY, snapshot = updated, progress = null) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            replace(id) { it.copy(status = SourceState.Status.READY, progress = null) }
            throw e
        } catch (e: Exception) {
            replace(id) { it.copy(status = SourceState.Status.READY, progress = null) }
        } catch (e: OutOfMemoryError) {
            replace(id) { it.copy(status = SourceState.Status.READY, progress = null) }
        }
    }

    suspend fun sync(id: String) {
        val current = state.value.firstOrNull { it.config.id == id } ?: return
        if (current.status == SourceState.Status.SYNCING) return
        val connector = connectors[current.config.type] ?: return
        val secret = secrets[id] ?: return
        replace(id) { it.copy(status = SourceState.Status.SYNCING, error = null, progress = null) }
        try {
            val snapshot = withContext(SyncProgress { text -> replace(id) { it.copy(progress = text) } }) {
                connector.fetch(current.config, secret, clock())
            }
            withContext(Dispatchers.IO) { writeCache(id, snapshot) }
            episodeCache.keys.removeIf { it.startsWith("$id/") }
            replace(id) { it.copy(status = SourceState.Status.READY, snapshot = snapshot, error = null, progress = null) }
        } catch (e: SourceException) {
            replace(id) { it.copy(status = SourceState.Status.ERROR, error = e.message, progress = null) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            replace(id) { it.copy(status = SourceState.Status.READY, progress = null) }
            throw e
        } catch (e: Exception) {
            replace(id) { it.copy(status = SourceState.Status.ERROR, error = "Synchronisation impossible.", progress = null) }
        }
    }

    /**
     * Resynchronise en arrière-plan les sources dont le catalogue a plus de [maxAgeMillis]
     * (appelé au retour au premier plan : le guide reste à jour sans bouton « Synchroniser »).
     */
    fun refreshStale(maxAgeMillis: Long = 12 * 3_600_000L) {
        if (!_loaded.value) return
        state.value.filter { s ->
            s.status != SourceState.Status.SYNCING && (s.snapshot == null || clock() - s.snapshot.fetchedAtMillis > maxAgeMillis)
        }.forEach { syncInBackground(it.config.id) }
    }

    fun syncInBackground(id: String) {
        scope.launch { sync(id) }
    }

    /** Catégories proposées par le serveur de la source, ou `null` si elle ne permet pas de choisir. */
    suspend fun categories(id: String): List<RemoteCategory>? {
        val s = state.value.firstOrNull { it.config.id == id } ?: return null
        val connector = connectors[s.config.type] ?: return null
        val secret = secrets[id] ?: return null
        return withContext(Dispatchers.IO) { connector.categories(s.config, secret) }
    }

    /** Enregistre les catégories à importer puis resynchronise la source (seules celles-ci sont téléchargées). */
    suspend fun setSelection(id: String, selection: ImportSelection?) {
        val normalized = selection?.takeUnless { it.isEverything }
        mutex.withLock {
            withContext(Dispatchers.IO) {
                replace(id) { it.copy(config = it.config.copy(selection = normalized)) }
                saveConfigs()
            }
        }
        // Une synchronisation (ou le guide) en cours : on attend qu'elle finisse pour appliquer le choix.
        state.first { list -> list.none { it.config.id == id && it.status == SourceState.Status.SYNCING } }
        sync(id)
    }

    /** [setSelection] en arrière-plan : l'écran de choix se ferme aussitôt. */
    fun chooseInBackground(id: String, selection: ImportSelection?) {
        scope.launch { setSelection(id, selection) }
    }

    suspend fun remove(id: String) = mutex.withLock {
        withContext(Dispatchers.IO) {
            state.update { list -> list.filterNot { it.config.id == id } }
            secrets.remove(id)
            episodeCache.keys.removeIf { it.startsWith("$id/") }
            secretFile(id).delete()
            cacheFile(id).delete()
            saveConfigs()
        }
    }

    /** Épisodes d'une série (chargés une fois par synchronisation). */
    suspend fun episodes(sourceId: String, series: SSeries): List<SEpisode> {
        series.episodes?.let { return it }
        val key = "$sourceId/${series.key}"
        episodeCache[key]?.let { return it }
        val s = state.value.firstOrNull { it.config.id == sourceId } ?: return emptyList()
        val connector = connectors[s.config.type] ?: return emptyList()
        val secret = secrets[sourceId] ?: return emptyList()
        val list = connector.episodes(s.config, secret, series)
        episodeCache[key] = list
        return list
    }

    /** Adresse de lecture. Ne jamais journaliser le résultat. */
    fun streamUrl(sourceId: String, locator: String): String? {
        val s = state.value.firstOrNull { it.config.id == sourceId } ?: return null
        val secret = secrets[sourceId] ?: return null
        return connectors[s.config.type]?.streamUrl(s.config, secret, locator)
    }

    private fun replace(id: String, f: (SourceState) -> SourceState) =
        state.update { list -> list.map { if (it.config.id == id) f(it) else it } }

    private fun saveConfigs() {
        dir.mkdirs()
        val tmp = File(dir, "sources.json.tmp")
        tmp.writeText(json.encodeToString(ListSerializer(SourceConfig.serializer()), state.value.map { it.config }))
        tmp.renameTo(configFile)
    }

    /** Cache en flux (mémoire bornée même pour 100 000 titres). */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private fun writeCache(id: String, snapshot: SourceSnapshot) =
        sealedFiles.write(cacheFile(id)) { out -> json.encodeToStream(SourceSnapshot.serializer(), snapshot, out) }

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private fun readCache(id: String): SourceSnapshot? = cacheFile(id).takeIf { it.exists() }?.let { f ->
        sealedFiles.read(f) { json.decodeFromStream(SourceSnapshot.serializer(), it) }
    }

    private fun writeSealed(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(vault.seal(text.toByteArray()))
        tmp.renameTo(file)
    }
}
