package com.aura.tv.sources

import kotlinx.coroutines.flow.asStateFlow

import kotlinx.coroutines.flow.StateFlow

import com.aura.tv.model.CatalogRepository
import com.aura.tv.model.Channel
import com.aura.tv.model.ChannelPlan
import com.aura.tv.model.Episode
import com.aura.tv.model.FavoritesRepository
import com.aura.tv.model.HomeContent
import com.aura.tv.model.HomeSection
import com.aura.tv.model.HomeSectionKind
import com.aura.tv.model.HomeTile
import com.aura.tv.model.ImageRef
import com.aura.tv.model.MediaId
import com.aura.tv.model.MediaItem
import com.aura.tv.model.Movie
import com.aura.tv.model.MovieVersion
import com.aura.tv.model.Program
import com.aura.tv.model.ProgressRepository
import com.aura.tv.model.Season
import com.aura.tv.model.Series
import com.aura.tv.model.WatchProgress
import com.aura.tv.model.platformsSection
import com.aura.tv.model.discoveryRows
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** Où lire un contenu : source + « locator » (l'adresse réelle n'est construite qu'au moment de jouer). */
data class StreamRef(val sourceId: String, val locator: String)

/** Catalogue AURA construit à partir des catalogues bruts des sources. */
class CatalogIndex(
    val movies: List<Movie>,
    val series: List<Series>,
    val channels: List<Channel>,
    val streams: Map<MediaId, StreamRef>,
    /** Séries dont les épisodes sont chargés à la demande. */
    val rawSeries: Map<MediaId, Pair<String, SSeries>>,
    /** Contenus adultes (masqués tant que le contrôle parental n'est pas déverrouillé). */
    val adult: Set<MediaId> = emptySet(),
    /** Catégorie fournisseur de chaque contenu (clé [groupKey]) : masquage par catégorie ou par pays. */
    val groups: Map<MediaId, String> = emptyMap(),
) {
    /** Toutes les versions d'un film mènent à sa fiche (reprise d'une version non principale). */
    val moviesById: Map<MediaId, Movie> = HashMap<MediaId, Movie>(movies.size * 2).also { map ->
        for (m in movies) { map[m.id] = m; for (v in m.versions) map[v.id] = m }
    }
    val seriesById = series.associateBy { it.id }

    /** Titres et genres normalisés, calculés une fois : la recherche reste rapide sur 100 000 titres. */
    private val searchable: List<Pair<MediaItem, String>> by lazy {
        (movies + series).map { it to normalize(it.title + "\u0000" + it.genres.joinToString("\u0000")) }
    }

    fun search(query: String, limit: Int): List<MediaItem> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<MediaItem>()
        for ((item, key) in searchable) {
            if (key.contains(q)) { out += item; if (out.size >= limit) break }
        }
        return out
    }

    /** Même index avec le guide des programmes de [snapshots] (chaînes inchangées). */
    fun withPrograms(snapshots: List<SourceSnapshot>): CatalogIndex {
        val byId = HashMap<MediaId, List<SProgram>>()
        for (snap in snapshots) for (c in snap.channels) snap.programs[c.key]?.let { byId[mediaId(snap.sourceId, "c", c.key)] = it }
        val updated = channels.map { ch -> ch.copy(programs = byId[ch.id].orEmpty().map(::toProgram)) }
        return CatalogIndex(movies, series, updated, streams, rawSeries, adult, groups)
    }

    /** Index sans les contenus adultes. */
    fun withoutAdult(): CatalogIndex =
        if (adult.isEmpty()) this
        else CatalogIndex(
            movies.mapNotNull { m -> withVersions(m) { it !in adult } }, series.filterNot { it.id in adult }, channels.filterNot { it.id in adult },
            streams.filterKeys { it !in adult }, rawSeries.filterKeys { it !in adult }, emptySet(), groups,
        )

    /** Index sans les catégories / pays masqués par l'utilisateur. */
    fun filtered(filter: CatalogFilter): CatalogIndex {
        if (filter.isEmpty) return this
        val hiddenCache = HashMap<String, Boolean>()
        fun visible(id: MediaId): Boolean {
            val key = groups[id] ?: return true
            return !hiddenCache.getOrPut(key) {
                val kind = GroupKind.valueOf(key.substringBefore('|'))
                filter.hides(kind, key.substringAfter('|'))
            }
        }
        return CatalogIndex(
            movies.mapNotNull { m -> withVersions(m, ::visible) }, series.filter { visible(it.id) }, channels.filter { visible(it.id) },
            streams, rawSeries, adult, groups,
        )
    }

    /** Catégories présentes dans le catalogue, pour Réglages › Catégories. */
    fun groupInfos(): List<GroupInfo> {
        val counts = HashMap<String, Int>()
        for (key in groups.values) counts.merge(key, 1, Int::plus)
        return counts.map { (key, count) ->
            val kind = GroupKind.valueOf(key.substringBefore('|'))
            val raw = key.substringAfter('|')
            GroupInfo(kind, raw, M3uConnector.cleanGroup(raw) ?: raw, CatalogFilter.prefixOf(raw), count)
        }.sortedWith(compareBy({ it.kind }, { normalize(it.label) }))
    }

    /** Garde les versions acceptées ; `null` si aucune ne l'est. */
    private inline fun withVersions(m: Movie, keep: (MediaId) -> Boolean): Movie? {
        if (m.versions.isEmpty()) return m.takeIf { keep(it.id) }
        val kept = m.versions.filter { keep(it.id) }
        return when {
            kept.isEmpty() -> null
            kept.size == m.versions.size -> m
            else -> m.copy(id = kept.first().id, versions = if (kept.size > 1) kept else emptyList())
        }
    }

    companion object {
        /** Les chaînes absentes du plan sont numérotées à partir de 1000, dans l'ordre des sources. */
        const val FIRST_FREE_NUMBER = 1000

        // Expressions préparées une fois : les recompiler pour chacun des 140 000 titres prenait
        // plusieurs minutes sur un téléviseur (0.2.8).

        fun normalize(s: String): String =
            com.aura.tv.model.TextFold.stripAccents(s).lowercase().trim()

        fun build(snapshots: List<SourceSnapshot>, plan: ChannelPlan?): CatalogIndex {
            val streams = HashMap<MediaId, StreamRef>()
            val rawSeries = HashMap<MediaId, Pair<String, SSeries>>()
            val movies = ArrayList<Movie>()
            val series = ArrayList<Series>()
            val channels = ArrayList<Channel>()
            val adult = HashSet<MediaId>()
            val groups = HashMap<MediaId, String>()
            val rawMovies = ArrayList<Movie>()
            val movieTags = HashMap<MediaId, List<String>>()
            val taken = HashSet<Int>()
            val unmatched = ArrayList<Pair<SourceSnapshot, SChannel>>()
            // Quelques dizaines de genres répétés sur 100 000 titres : détection « adulte » mémorisée.
            val adultLabels = HashMap<String, Boolean>()
            fun adultLabel(text: String) = adultLabels.getOrPut(text) { Parental.isAdultLabel(text) }

            fun channel(snap: SourceSnapshot, c: SChannel, number: Int, displayName: String): Channel {
                val id = mediaId(snap.sourceId, "c", c.key)
                streams[id] = StreamRef(snap.sourceId, c.locator)
                if (c.adult || adultLabel(c.group) || Parental.isAdultLabel(c.name)) adult += id
                if (c.group.isNotBlank()) groups[id] = groupKey(GroupKind.LIVE, c.group)
                return Channel(
                    id = id, number = number, name = displayName,
                    category = M3uConnector.cleanGroup(c.group) ?: "Chaînes",
                    logo = c.logo?.let(ImageRef::Url),
                    programs = snap.programs[c.key].orEmpty().map(::toProgram),
                )
            }

            for (snap in snapshots) {
                for (c in snap.channels) {
                    val entry = plan?.match(c.name)
                    // Nom affiché : celui du plan (« TF1 ») plutôt que le libellé brut de la source (« FR | TF1 HD »).
                    if (entry != null && taken.add(entry.number)) channels += channel(snap, c, entry.number, entry.name).let {
                        // Catégorie = univers du plan (Généralistes, Sport…) pour retrouver l'organisation Freebox.
                        it.copy(category = entry.universe.ifEmpty { it.category })
                    } else unmatched += snap to c
                }
                for (m in snap.movies) {
                    val id = mediaId(snap.sourceId, "m", m.key)
                    streams[id] = StreamRef(snap.sourceId, m.locator)
                    if (m.adult || m.genres.any(::adultLabel)) adult += id
                    if (m.group.isNotBlank()) groups[id] = groupKey(GroupKind.MOVIE, m.group)
                    val (cleanTitle, tags) = Versions.split(com.aura.tv.model.CountryPrefix.strip(m.title))
                    movieTags[id] = tags
                    rawMovies += Movie(
                        id = id, title = cleanTitle, year = m.year ?: 0, durationMinutes = m.durationMinutes ?: 0,
                        genres = m.genres, synopsis = m.synopsis, directors = m.directors, cast = m.cast,
                        poster = m.poster?.let(ImageRef::Url), backdrop = (m.backdrop ?: m.poster)?.let(ImageRef::Url),
                        addedAtMillis = m.addedAtMillis,
                    )
                }
                for (s in snap.series) {
                    val id = mediaId(snap.sourceId, "s", s.key)
                    rawSeries[id] = snap.sourceId to s
                    if (s.adult || s.genres.any(::adultLabel)) adult += id
                    if (s.group.isNotBlank()) groups[id] = groupKey(GroupKind.SERIES, s.group)
                    series += toSeries(snap.sourceId, id, s, s.episodes, streams)
                }
            }
            var next = FIRST_FREE_NUMBER
            for ((snap, c) in unmatched) {
                while (next in taken) next++
                taken += next
                channels += channel(snap, c, next, ChannelPlan.stripDecorations(c.name).ifEmpty { c.name })
            }
            channels.sortBy { it.number }
            movies += mergeVersions(rawMovies, movieTags, adult)
            // Les épisodes d'une série adulte héritent du masquage.
            for (s in series) if (s.id in adult) s.seasons.forEach { se -> se.episodes.forEach { adult += it.id } }
            return CatalogIndex(movies, series, channels, streams, rawSeries, adult, groups)
        }

        /**
         * Doublons (même titre normalisé et même année) regroupés en une fiche ; la version jouée par
         * défaut est la plus sûre ([Versions.rank]). Un film adulte contamine sa fiche entière.
         */
        private fun mergeVersions(raw: List<Movie>, tags: Map<MediaId, List<String>>, adult: MutableSet<MediaId>): List<Movie> {
            val byKey = LinkedHashMap<String, MutableList<Movie>>()
            for (m in raw) byKey.getOrPut(normalize(m.title) + "|" + m.year) { ArrayList(1) } += m
            val out = ArrayList<Movie>(byKey.size)
            for (list in byKey.values) {
                if (list.size == 1) { out += list[0]; continue }
                val sorted = list.sortedBy { Versions.rank(tags[it.id].orEmpty()) }
                val main = sorted.first()
                if (sorted.any { it.id in adult }) sorted.forEach { adult += it.id }
                out += main.copy(
                    synopsis = sorted.maxBy { it.synopsis.length }.synopsis,
                    poster = main.poster ?: sorted.firstNotNullOfOrNull { it.poster },
                    backdrop = main.backdrop ?: sorted.firstNotNullOfOrNull { it.backdrop },
                    durationMinutes = sorted.maxOf { it.durationMinutes },
                    addedAtMillis = sorted.mapNotNull { it.addedAtMillis }.maxOrNull(),
                    versions = sorted.mapIndexed { i, m -> MovieVersion(m.id, Versions.label(tags[m.id].orEmpty(), i)) },
                )
            }
            return out
        }

        fun toProgram(p: SProgram) = Program(p.title, p.startMillis, p.endMillis, p.description, p.icon?.let(ImageRef::Url))

        fun toSeries(sourceId: String, id: MediaId, s: SSeries, episodes: List<SEpisode>?, streams: MutableMap<MediaId, StreamRef>): Series {
            val seasons = episodes.orEmpty().groupBy { it.season }.toSortedMap().map { (number, list) ->
                Season(number, list.map { e ->
                    val eid = episodeId(id, e.key)
                    streams[eid] = StreamRef(sourceId, e.locator)
                    Episode(eid, id, e.season, e.number, e.title, e.synopsis, e.durationMinutes ?: 0, e.still?.let(ImageRef::Url))
                })
            }
            return Series(
                id = id, title = com.aura.tv.model.CountryPrefix.strip(s.title), firstYear = s.year ?: 0, lastYear = s.year, genres = s.genres,
                synopsis = s.synopsis, creators = s.creators, cast = s.cast,
                poster = s.poster?.let(ImageRef::Url), backdrop = (s.backdrop ?: s.poster)?.let(ImageRef::Url),
                seasons = seasons, addedAtMillis = s.addedAtMillis,
            )
        }

        private val sha256 = ThreadLocal.withInitial { MessageDigest.getInstance("SHA-256") }
        private val HEX = "0123456789abcdef".toCharArray()

        /** 8 premiers octets du SHA-256 en hexadécimal (sans String.format, très lent sur Android). */
        private fun hex(text: String): String {
            val d = sha256.get().digest(text.toByteArray())
            val out = CharArray(16)
            for (i in 0 until 8) { val b = d[i].toInt() and 0xff; out[2 * i] = HEX[b ushr 4]; out[2 * i + 1] = HEX[b and 0x0f] }
            return String(out)
        }

        /**
         * Identifiant AURA stable : jamais l'identifiant brut du fournisseur (ARCHITECTURE §6).
         * Empreinte SHA-256 de la clé fournisseur, préfixée par la source et le type.
         */
        fun mediaId(sourceId: String, kind: String, key: String): MediaId = MediaId("s:$sourceId:$kind:${hex("$sourceId|$kind|$key")}")

        /** Épisode : « s:<source>:e:<empreinte série>.<empreinte épisode> » — la série se retrouve sans charger les épisodes. */
        fun episodeId(seriesId: MediaId, episodeKey: String): MediaId {
            val parts = seriesId.value.split(':')
            return MediaId("s:${parts[1]}:e:${parts[3]}.${hex(seriesId.value + "|" + episodeKey)}")
        }

        /** Série d'un épisode (pour la reprise après redémarrage). */
        fun seriesIdOfEpisode(episodeId: MediaId): MediaId? {
            val parts = episodeId.value.split(':')
            if (parts.size != 4 || parts[0] != "s" || parts[2] != "e") return null
            return MediaId("s:${parts[1]}:s:${parts[3].substringBefore('.')}")
        }
    }
}

/**
 * Catalogue alimenté par les sources de l'utilisateur.
 *
 * Tant qu'aucune source n'est configurée, [fallback] est utilisé s'il existe (catalogue de
 * démonstration du build « demo ») ; le build « prod » n'a pas de repli : écrans vides.
 * Les contenus adultes sont masqués tant que [parental] n'est pas déverrouillé.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SourcesCatalog(
    private val manager: SourceManager,
    private val progress: ProgressRepository,
    private val favorites: FavoritesRepository,
    private val plan: ChannelPlan?,
    private val fallback: CatalogRepository? = null,
    private val parental: Parental? = null,
    /** Catégories / pays masqués et chaînes favorites. `null` = aucun filtre. */
    val prefs: CatalogPrefs? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : CatalogRepository {

    private val useFallback: Boolean get() = fallback != null && manager.sources.value.isEmpty()

    override val isDemo: Boolean get() = useFallback && fallback!!.isDemo

    private class Cached(val snapshots: List<SourceSnapshot>, val full: CatalogIndex) {
        val safe: CatalogIndex by lazy { full.withoutAdult() }
        /** Dernier index filtré par les préférences, recalculé seulement quand elles changent. */
        @Volatile var filteredFor: Triple<Boolean, CatalogFilter, CatalogIndex>? = null
    }

    @Volatile private var cached: Cached? = null
    private val loadedSeries = ConcurrentHashMap<MediaId, Series>()
    private val extraStreams = ConcurrentHashMap<MediaId, StreamRef>()
    private val episodes = ConcurrentHashMap<MediaId, Episode>()
    private val pendingSeries = ConcurrentHashMap.newKeySet<MediaId>()
    /** Incrémenté quand des épisodes sont chargés : l'accueil se recalcule (reprise d'épisode). */
    private val episodesVersion = MutableStateFlow(0)

    private val unlocked: Boolean get() = parental?.unlocked?.value ?: true

    /** État de la préparation du catalogue, affiché tant qu'il n'est pas prêt (gros abonnements). */
    sealed interface IndexState {
        data object Idle : IndexState
        data object Building : IndexState
        data class Ready(val millis: Long) : IndexState
        data class Failed(val message: String) : IndexState
    }

    private val _indexState = MutableStateFlow<IndexState>(IndexState.Idle)
    val indexState: StateFlow<IndexState> = _indexState.asStateFlow()

    private val buildLock = Any()

    private fun cachedFor(states: List<SourceState>): Cached {
        val snaps = states.mapNotNull { it.snapshot }
        fun reusable(c: Cached?) = c != null && c.snapshots.size == snaps.size && c.snapshots.indices.all { c.snapshots[it] === snaps[it] }
        cached?.let { if (reusable(it)) return it }
        // Un seul calcul à la fois : l'accueil, Films, Direct et Réglages demandent l'index en même
        // temps ; sans verrou, chacun le construisait (mémoire multipliée sur 100 000 titres).
        synchronized(buildLock) {
            cached?.let { if (reusable(it)) return it }
            // Seul le guide a changé (mêmes listes de chaînes, films, séries) : on garde l'index et on ne
            // remplace que les programmes des chaînes — pas de nouvelle « Préparation du catalogue ».
            cached?.let { old ->
                if (old.snapshots.size == snaps.size && old.snapshots.indices.all { i ->
                        val a = old.snapshots[i]; val b = snaps[i]
                        a.sourceId == b.sourceId && a.channels === b.channels && a.movies === b.movies && a.series === b.series
                    }) {
                    val c = Cached(snaps, old.full.withPrograms(snaps))
                    cached = c
                    return c
                }
            }
            // L'ancien index est libéré avant de construire le nouveau (pic de mémoire divisé par deux).
            cached = null
            loadedSeries.clear(); extraStreams.clear(); episodes.clear(); pendingSeries.clear()
            if (snaps.isNotEmpty()) _indexState.value = IndexState.Building
            val start = System.currentTimeMillis()
            var failed = false
            val index = try {
                CatalogIndex.build(snaps, plan)
            } catch (e: OutOfMemoryError) {
                failed = true
                _indexState.value = IndexState.Failed("Catalogue trop volumineux pour la mémoire de ce téléviseur. Masquez des pays ou des catégories dans Réglages › Catalogue, ou utilisez une liste plus réduite.")
                CatalogIndex.build(emptyList(), plan)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                failed = true
                _indexState.value = IndexState.Failed("Le catalogue n'a pas pu être préparé (${e.javaClass.simpleName}). Essayez « Synchroniser » dans Réglages › Sources.")
                CatalogIndex.build(emptyList(), plan)
            }
            if (!failed) _indexState.value = if (snaps.isEmpty()) IndexState.Idle else IndexState.Ready(System.currentTimeMillis() - start)
            val c = Cached(snaps, index)
            cached = c
            return c
        }
    }

    private fun visible(states: List<SourceState>): CatalogIndex {
        val c = cachedFor(states)
        val open = unlocked
        val base = if (open) c.full else c.safe
        val filter = prefs?.state?.value ?: return base
        c.filteredFor?.let { (o, f, index) -> if (o == open && f == filter) return index }
        return base.filtered(filter).also { c.filteredFor = Triple(open, filter, it) }
    }

    /** Catégories des sources (sans les contenus adultes masqués), pour Réglages › Catégories. */
    suspend fun groups(): List<GroupInfo> = withContext(Dispatchers.Default) {
        manager.loaded.first { it }
        cachedFor(manager.sources.value).let { if (unlocked) it.full else it.safe }.groupInfos()
    }

    private suspend fun index(): CatalogIndex = withContext(Dispatchers.Default) {
        manager.loaded.first { it }
        visible(manager.sources.value)
    }

    private fun isHidden(id: MediaId): Boolean = !unlocked && cached?.full?.adult?.let { id in it } == true

    override fun home(): Flow<HomeContent> =
        manager.loaded.filter { it }.flatMapLatest { manager.sources }.map { list -> list.map { it.snapshot } to list.isEmpty() }
            .distinctUntilChanged { a, b -> a.second == b.second && a.first.size == b.first.size && a.first.indices.all { a.first[it] === b.first[it] } }
            .flatMapLatest { (_, empty) ->
                if (empty && fallback != null) fallback.home()
                else combine(
                    progress.observeAll(), favorites.observe(), parental?.unlocked ?: flowOf(true), episodesVersion,
                    prefs?.state ?: flowOf(CatalogFilter()),
                ) { progressMap, favs, _, _, _ ->
                    buildHome(visible(manager.sources.value), progressMap, favs)
                }
            }
            .flowOn(Dispatchers.Default)

    private fun buildHome(index: CatalogIndex, progressMap: Map<MediaId, WatchProgress>, favs: Set<MediaId>): HomeContent {
        val all: List<MediaItem> = index.movies + index.series
        val recent = all.filter { it.addedAtMillis != null }.sortedByDescending { it.addedAtMillis }.ifEmpty { all }
        val resume = progressMap.values.filter { it.isResumable && !isHidden(it.mediaId) }.sortedByDescending { it.updatedAtMillis }.mapNotNull { p ->
            index.moviesById[p.mediaId]?.let { return@mapNotNull HomeTile.Resume(it, null, p) }
            val ep = episodes[p.mediaId]
            if (ep != null) return@mapNotNull index.seriesById[ep.seriesId]?.let { HomeTile.Resume(it, ep, p) }
            // Épisode d'une série pas encore chargée (après redémarrage) : chargement en arrière-plan.
            CatalogIndex.seriesIdOfEpisode(p.mediaId)?.takeIf { it in index.seriesById && pendingSeries.add(it) }?.let { sid ->
                scope.launch { runCatching { seriesById(sid) }; episodesVersion.value++ }
            }
            null
        }
        val now = System.currentTimeMillis()
        // Chaînes favorites d'abord (dans l'ordre choisi), puis celles qui ont un programme en cours.
        val favChannels = prefs?.state?.value?.favoriteChannels.orEmpty().withIndex().associate { (i, id) -> id to i }
        val live = index.channels.sortedWith(compareBy(
            { ch -> favChannels[ch.id.value] ?: Int.MAX_VALUE },
            { ch -> if (ch.programs.any { it.isOnAir(now) }) 0 else 1 },
            { it.number },
        ))
        return HomeContent(
            featured = recent.filter { it.backdrop != null }.take(5),
            isDemo = false,
            // Façon box opérateur : les chaînes d'abord, puis la reprise, les recommandations du
            // profil et les nouveautés de chaque plateforme.
            sections = listOf(
                HomeSection(HomeSectionKind.LIVE, "Chaînes", live.take(LIVE_LIMIT).map { HomeTile.Live(it) }),
                HomeSection(HomeSectionKind.CONTINUE_WATCHING, "Reprendre la lecture", resume),
            ) + discoveryRows(all, progressMap, favs, CatalogIndex::seriesIdOfEpisode, ROW_LIMIT) + listOf(
                // Sans film ni série, la carte « Catalogue complet » serait vide : pas de rangée.
                if (all.isEmpty()) HomeSection(HomeSectionKind.PLATFORMS, "Plateformes", emptyList()) else platformsSection(all),
                HomeSection(HomeSectionKind.RECENTLY_ADDED, "Derniers ajouts", recent.take(ROW_LIMIT).map { HomeTile.Poster(it) }),
                HomeSection(HomeSectionKind.FAVORITES, "Ma liste", all.filter { it.id in favs }.map { HomeTile.Poster(it) }),
                HomeSection(HomeSectionKind.MY_MOVIES, "Mes films", index.movies.take(ROW_LIMIT).map { HomeTile.Poster(it) }),
                HomeSection(HomeSectionKind.MY_SERIES, "Mes séries", index.series.take(ROW_LIMIT).map { HomeTile.Poster(it) }),
            ).filter { it.tiles.isNotEmpty() },
        )
    }

    override suspend fun movies(): List<Movie> = fallbackOr({ it.movies() }) { index().movies }
    override suspend fun series(): List<Series> = fallbackOr({ it.series() }) { index().series }
    override suspend fun channels(): List<Channel> = fallbackOr({ it.channels() }) { index().channels }
    override suspend fun movie(id: MediaId): Movie? = fallbackOr({ it.movie(id) }) { index().moviesById[id] }

    override suspend fun seriesById(id: MediaId): Series? = fallbackOr({ it.seriesById(id) }) {
        val index = index()
        val base = index.seriesById[id] ?: return@fallbackOr null
        loadedSeries[id]?.let { return@fallbackOr it }
        val (sourceId, raw) = index.rawSeries[id] ?: return@fallbackOr base
        val list = runCatching { manager.episodes(sourceId, raw) }.getOrNull() ?: return@fallbackOr base
        val full = CatalogIndex.toSeries(sourceId, id, raw, list, extraStreams)
        full.seasons.forEach { s -> s.episodes.forEach { episodes[it.id] = it } }
        loadedSeries[id] = full
        full
    }

    override suspend fun episode(id: MediaId): Episode? = fallbackOr({ it.episode(id) }) {
        val sid = CatalogIndex.seriesIdOfEpisode(id) ?: return@fallbackOr null
        if (isHidden(sid)) return@fallbackOr null
        episodes[id] ?: seriesById(sid)?.seasons?.firstNotNullOfOrNull { se -> se.episodes.firstOrNull { it.id == id } }
    }

    override suspend fun search(query: String): List<MediaItem> = fallbackOr({ it.search(query) }) {
        index().search(query, SEARCH_LIMIT)
    }

    override suspend fun playbackUri(id: MediaId): String? = fallbackOr({ it.playbackUri(id) }) {
        val index = index()
        // Épisodes chargés à la demande : refusés si leur série est masquée (contrôle parental).
        val ref = index.streams[id]
            ?: extraStreams[id]?.takeIf { CatalogIndex.seriesIdOfEpisode(id)?.let { sid -> !isHidden(sid) } ?: true }
            ?: return@fallbackOr null
        manager.streamUrl(ref.sourceId, ref.locator)
    }

    private suspend inline fun <T> fallbackOr(crossinline onFallback: suspend (CatalogRepository) -> T, crossinline block: suspend () -> T): T {
        manager.loaded.first { it }
        return if (useFallback) onFallback(fallback!!) else block()
    }

    companion object {
        const val ROW_LIMIT = 40
        /** Carrousel des chaînes de l'accueil (rangée paresseuse : seules les cartes visibles sont dessinées). */
        const val LIVE_LIMIT = 300
        const val SEARCH_LIMIT = 120
    }
}
