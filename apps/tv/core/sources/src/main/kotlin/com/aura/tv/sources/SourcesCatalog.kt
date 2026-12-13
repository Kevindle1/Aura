package com.aura.tv.sources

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
import com.aura.tv.model.Program
import com.aura.tv.model.ProgressRepository
import com.aura.tv.model.Season
import com.aura.tv.model.Series
import com.aura.tv.model.platformsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.text.Normalizer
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
) {
    val moviesById = movies.associateBy { it.id }
    val seriesById = series.associateBy { it.id }

    companion object {
        /** Les chaînes absentes du plan sont numérotées à partir de 1000, dans l'ordre des sources. */
        const val FIRST_FREE_NUMBER = 1000

        fun build(snapshots: List<SourceSnapshot>, plan: ChannelPlan?): CatalogIndex {
            val streams = HashMap<MediaId, StreamRef>()
            val rawSeries = HashMap<MediaId, Pair<String, SSeries>>()
            val movies = ArrayList<Movie>()
            val series = ArrayList<Series>()
            val channels = ArrayList<Channel>()
            val taken = HashSet<Int>()
            val unmatched = ArrayList<Pair<SourceSnapshot, SChannel>>()

            fun channel(snap: SourceSnapshot, c: SChannel, number: Int, displayName: String): Channel {
                val id = mediaId(snap.sourceId, "c", c.key)
                streams[id] = StreamRef(snap.sourceId, c.locator)
                return Channel(
                    id = id, number = number, name = displayName,
                    category = M3uConnector.cleanGroup(c.group) ?: "Chaînes",
                    logo = c.logo?.let(ImageRef::Url),
                    programs = snap.programs[c.key].orEmpty().map {
                        Program(it.title, it.startMillis, it.endMillis, it.description, it.icon?.let(ImageRef::Url))
                    },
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
                    movies += Movie(
                        id = id, title = m.title, year = m.year ?: 0, durationMinutes = m.durationMinutes ?: 0,
                        genres = m.genres, synopsis = m.synopsis, directors = m.directors, cast = m.cast,
                        poster = m.poster?.let(ImageRef::Url), backdrop = (m.backdrop ?: m.poster)?.let(ImageRef::Url),
                        addedAtMillis = m.addedAtMillis,
                    )
                }
                for (s in snap.series) {
                    val id = mediaId(snap.sourceId, "s", s.key)
                    rawSeries[id] = snap.sourceId to s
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
            return CatalogIndex(movies, series, channels, streams, rawSeries)
        }

        fun toSeries(sourceId: String, id: MediaId, s: SSeries, episodes: List<SEpisode>?, streams: MutableMap<MediaId, StreamRef>): Series {
            val seasons = episodes.orEmpty().groupBy { it.season }.toSortedMap().map { (number, list) ->
                Season(number, list.map { e ->
                    val eid = mediaId(sourceId, "e", s.key + "/" + e.key)
                    streams[eid] = StreamRef(sourceId, e.locator)
                    Episode(eid, id, e.season, e.number, e.title, e.synopsis, e.durationMinutes ?: 0, e.still?.let(ImageRef::Url))
                })
            }
            return Series(
                id = id, title = s.title, firstYear = s.year ?: 0, lastYear = s.year, genres = s.genres,
                synopsis = s.synopsis, creators = s.creators, cast = s.cast,
                poster = s.poster?.let(ImageRef::Url), backdrop = (s.backdrop ?: s.poster)?.let(ImageRef::Url),
                seasons = seasons, addedAtMillis = s.addedAtMillis,
            )
        }

        /**
         * Identifiant AURA stable : jamais l'identifiant brut du fournisseur (ARCHITECTURE §6).
         * Empreinte SHA-256 de la clé fournisseur, préfixée par la source et le type.
         */
        fun mediaId(sourceId: String, kind: String, key: String): MediaId {
            val digest = MessageDigest.getInstance("SHA-256").digest("$sourceId|$kind|$key".toByteArray())
            val hex = digest.take(8).joinToString("") { "%02x".format(it) }
            return MediaId("s:$sourceId:$kind:$hex")
        }
    }
}

/**
 * Catalogue alimenté par les sources de l'utilisateur.
 *
 * Tant qu'aucune source n'est configurée, [fallback] est utilisé s'il existe (catalogue de
 * démonstration du build « demo ») ; le build « prod » n'a pas de repli : écrans vides.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SourcesCatalog(
    private val manager: SourceManager,
    private val progress: ProgressRepository,
    private val favorites: FavoritesRepository,
    private val plan: ChannelPlan?,
    private val fallback: CatalogRepository? = null,
) : CatalogRepository {

    private val useFallback: Boolean get() = fallback != null && manager.sources.value.isEmpty()

    override val isDemo: Boolean get() = useFallback && fallback!!.isDemo

    @Volatile private var cached: Pair<List<SourceSnapshot>, CatalogIndex>? = null
    private val loadedSeries = ConcurrentHashMap<MediaId, Series>()
    private val extraStreams = ConcurrentHashMap<MediaId, StreamRef>()
    private val episodes = ConcurrentHashMap<MediaId, Episode>()

    private fun snapshots(states: List<SourceState>) = states.mapNotNull { it.snapshot }

    private fun indexOf(states: List<SourceState>): CatalogIndex {
        val snaps = snapshots(states)
        cached?.let { (key, index) -> if (key.size == snaps.size && key.indices.all { key[it] === snaps[it] }) return index }
        val index = CatalogIndex.build(snaps, plan)
        loadedSeries.clear(); extraStreams.clear(); episodes.clear()
        cached = snaps to index
        return index
    }

    private suspend fun index(): CatalogIndex = withContext(Dispatchers.Default) {
        manager.loaded.first { it }
        indexOf(manager.sources.value)
    }

    override fun home(): Flow<HomeContent> =
        manager.loaded.filter { it }.flatMapLatest { manager.sources }.map { list -> list.map { it.snapshot } to list.isEmpty() }
            .distinctUntilChanged { a, b -> a.second == b.second && a.first.size == b.first.size && a.first.indices.all { a.first[it] === b.first[it] } }
            .flatMapLatest { (_, empty) ->
                if (empty && fallback != null) fallback.home()
                else combine(progress.observeAll(), favorites.observe()) { progressMap, favs ->
                    buildHome(indexOf(manager.sources.value), progressMap, favs)
                }
            }
            .flowOn(Dispatchers.Default)

    private fun buildHome(index: CatalogIndex, progressMap: Map<MediaId, com.aura.tv.model.WatchProgress>, favs: Set<MediaId>): HomeContent {
        val all: List<MediaItem> = index.movies + index.series
        val recent = all.filter { it.addedAtMillis != null }.sortedByDescending { it.addedAtMillis }.ifEmpty { all }
        val resume = progressMap.values.filter { it.isResumable }.sortedByDescending { it.updatedAtMillis }.mapNotNull { p ->
            index.moviesById[p.mediaId]?.let { HomeTile.Resume(it, null, p) }
                ?: episodes[p.mediaId]?.let { ep -> index.seriesById[ep.seriesId]?.let { HomeTile.Resume(it, ep, p) } }
        }
        val now = System.currentTimeMillis()
        val live = index.channels.sortedWith(compareBy({ ch -> if (ch.programs.any { it.isOnAir(now) }) 0 else 1 }, { it.number }))
        return HomeContent(
            featured = recent.filter { it.backdrop != null }.take(5),
            isDemo = false,
            sections = listOf(
                HomeSection(HomeSectionKind.CONTINUE_WATCHING, "Reprendre la lecture", resume),
                platformsSection(all),
                HomeSection(HomeSectionKind.LIVE, "En direct", live.take(ROW_LIMIT).map { HomeTile.Live(it) }),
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
        loadedSeries[id]?.let { return@fallbackOr it }
        val index = index()
        val base = index.seriesById[id] ?: return@fallbackOr null
        val (sourceId, raw) = index.rawSeries[id] ?: return@fallbackOr base
        val list = runCatching { manager.episodes(sourceId, raw) }.getOrNull() ?: return@fallbackOr base
        val full = CatalogIndex.toSeries(sourceId, id, raw, list, extraStreams)
        full.seasons.forEach { s -> s.episodes.forEach { episodes[it.id] = it } }
        loadedSeries[id] = full
        full
    }

    override suspend fun episode(id: MediaId): Episode? = fallbackOr({ it.episode(id) }) {
        episodes[id] ?: index().series.firstNotNullOfOrNull { s -> s.seasons.firstNotNullOfOrNull { se -> se.episodes.firstOrNull { it.id == id } } }
    }

    override suspend fun search(query: String): List<MediaItem> = fallbackOr({ it.search(query) }) {
        val q = query.normalized()
        if (q.isEmpty()) return@fallbackOr emptyList()
        val index = index()
        (index.movies + index.series).asSequence()
            .filter { item -> item.title.normalized().contains(q) || item.genres.any { it.normalized().contains(q) } }
            .take(SEARCH_LIMIT).toList()
    }

    override suspend fun playbackUri(id: MediaId): String? = fallbackOr({ it.playbackUri(id) }) {
        val ref = index().streams[id] ?: extraStreams[id] ?: return@fallbackOr null
        manager.streamUrl(ref.sourceId, ref.locator)
    }

    private suspend inline fun <T> fallbackOr(crossinline onFallback: suspend (CatalogRepository) -> T, crossinline block: suspend () -> T): T {
        manager.loaded.first { it }
        return if (useFallback) onFallback(fallback!!) else block()
    }

    private fun String.normalized() =
        Normalizer.normalize(this, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase().trim()

    companion object {
        const val ROW_LIMIT = 40
        const val SEARCH_LIMIT = 120
    }
}
