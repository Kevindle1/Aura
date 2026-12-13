package com.aura.tv.sources

import com.aura.tv.model.ChannelPlan
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.Reader

/** Entrée d'une playlist M3U. */
data class M3uEntry(
    val name: String,
    val url: String,
    val attrs: Map<String, String>,
) {
    val group: String get() = attrs["group-title"].orEmpty()
    val logo: String? get() = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }
    val tvgId: String? get() = attrs["tvg-id"]?.takeIf { it.isNotBlank() }
}

data class M3uPlaylist(val entries: List<M3uEntry>, val epgUrls: List<String>)

object M3u {

    private val ATTR = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")

    fun parse(reader: Reader): M3uPlaylist {
        val entries = ArrayList<M3uEntry>()
        val epg = parse(reader) { entries += it }
        return M3uPlaylist(entries, epg)
    }

    /** Lecture en flux : chaque entrée est transmise dès qu'elle est lue (playlists de 100 000 lignes). */
    fun parse(reader: Reader, onEntry: (M3uEntry) -> Unit): List<String> {
        val epg = ArrayList<String>()
        var pendingName: String? = null
        var pendingAttrs: Map<String, String> = emptyMap()
        var pendingGroup: String? = null
        reader.buffered().useLines { lines ->
            for (raw in lines) {
                val line = raw.trim().removePrefix("﻿")
                when {
                    line.isEmpty() -> Unit
                    line.startsWith("#EXTM3U", ignoreCase = true) -> {
                        val attrs = ATTR.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                        listOfNotNull(attrs["url-tvg"], attrs["x-tvg-url"])
                            .flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }
                            .forEach(epg::add)
                    }
                    line.startsWith("#EXTINF", ignoreCase = true) -> {
                        val header = line.substringBefore(',', line)
                        pendingAttrs = ATTR.findAll(header).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                        // Nom : après la première virgule hors guillemets.
                        pendingName = nameAfterComma(line).ifEmpty { pendingAttrs["tvg-name"].orEmpty() }
                    }
                    line.startsWith("#EXTGRP:", ignoreCase = true) -> pendingGroup = line.substringAfter(':').trim()
                    line.startsWith("#") -> Unit
                    else -> {
                        val name = pendingName
                        if (name != null) {
                            val attrs = if (pendingGroup != null && "group-title" !in pendingAttrs)
                                pendingAttrs + ("group-title" to pendingGroup!!) else pendingAttrs
                            onEntry(M3uEntry(name.trim(), line, attrs))
                        }
                        pendingName = null; pendingAttrs = emptyMap(); pendingGroup = null
                    }
                }
            }
        }
        return epg.distinct()
    }

    private fun nameAfterComma(line: String): String {
        var inQuotes = false
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return line.substring(i + 1).trim()
            }
        }
        return ""
    }

    enum class Kind { LIVE, MOVIE, EPISODE }

    private val VIDEO_EXT = setOf("mp4", "mkv", "avi", "mov", "m4v", "wmv", "webm")
    private val EPISODE = Regex("""^(.*?)[\s._\-|]*[Ss](\d{1,2})[\s._\-]*[EeÉé](\d{1,3})\b.*$""")
    private val YEAR = Regex("""[(\[]?\b((19|20)\d{2})\b[)\]]?\s*$""")

    /** Une playlist mélange souvent direct, films et séries : on classe selon l'URL puis le nom. */
    fun classify(e: M3uEntry): Kind {
        val path = e.url.substringBefore('?').lowercase()
        val ext = path.substringAfterLast('.', "")
        return when {
            "/series/" in path -> Kind.EPISODE
            "/movie/" in path -> if (EPISODE.matches(e.name)) Kind.EPISODE else Kind.MOVIE
            ext in VIDEO_EXT -> if (EPISODE.matches(e.name)) Kind.EPISODE else Kind.MOVIE
            else -> Kind.LIVE
        }
    }

    data class EpisodeName(val series: String, val season: Int, val episode: Int)

    fun episodeName(name: String): EpisodeName? = EPISODE.matchEntire(name)?.let { m ->
        EpisodeName(m.groupValues[1].trim().trimEnd('-', '|', '.', ' ').ifEmpty { name }, m.groupValues[2].toInt(), m.groupValues[3].toInt())
    }

    /** « Titre (2019) » → (« Titre », 2019). */
    fun titleAndYear(name: String): Pair<String, Int?> {
        val m = YEAR.find(name) ?: return name.trim() to null
        val title = name.substring(0, m.range.first).trim().trimEnd('-', '|', ' ')
        return (title.ifEmpty { name.trim() }) to m.groupValues[1].toInt()
    }
}

/** Connecteur playlist M3U/M3U8 + guide XMLTV (adresse fournie ou annoncée par la playlist). */
class M3uConnector(private val http: SourceHttp) : SourceConnector {
    override val type = SourceType.M3U

    override suspend fun connect(id: String, draft: SourceDraft, nowMillis: Long): Connected {
        val name = requireName(draft)
        val url = SourceHttp.parseUserUrl(draft.url)
        val epg = draft.epgUrl.trim().takeIf { it.isNotEmpty() }?.let { SourceHttp.parseUserUrl(it).toString() }.orEmpty()
        return Connected(
            SourceConfig(id, type, name, hasCustomEpg = epg.isNotEmpty(), createdAtMillis = nowMillis),
            SourceSecrets(playlistUrl = url.toString(), epgUrl = epg),
        )
    }

    override suspend fun fetch(config: SourceConfig, secrets: SourceSecrets, nowMillis: Long): SourceSnapshot {
        val url = SourceHttp.parseUserUrl(secrets.playlistUrl)
        val channels = ArrayList<SChannel>()
        val movies = ArrayList<SMovie>()
        val episodes = LinkedHashMap<String, MutableList<Pair<M3uEntry, M3u.EpisodeName>>>()
        val seriesNames = HashMap<String, String>()
        val report = progressReporter()
        report("Lecture de la playlist…")
        val counter = ProgressCounter(report, "Playlist")
        val epgUrls = http.get(url) { stream ->
            M3u.parse(stream.reader(Charsets.UTF_8)) { e -> add(e, channels, movies, episodes, seriesNames); counter.tick() }
        }
        counter.done()
        if (channels.isEmpty() && movies.isEmpty() && episodes.isEmpty()) {
            throw SourceException(SourceException.Kind.BAD_FORMAT, "La playlist est vide ou n'est pas au format M3U.")
        }
        val playlist = M3uPlaylist(emptyList(), epgUrls)
        val series = buildSeries(episodes, seriesNames)

        val epgUrl = secrets.epgUrl.ifEmpty { playlist.epgUrls.firstOrNull().orEmpty() }
        val programs = if (guideDeferred()) emptyMap() else guideFrom(epgUrl, channels, nowMillis)

        return SourceSnapshot(config.id, nowMillis, channels, movies, series, programs, epgHint = epgUrl.takeIf { secrets.epgUrl.isEmpty() && it.isNotEmpty() })
    }

    /** Guide saisi, sinon celui annoncé par la playlist (retenu dans [SourceSnapshot.epgHint]). */
    override suspend fun guide(config: SourceConfig, secrets: SourceSecrets, snapshot: SourceSnapshot, nowMillis: Long) =
        guideFrom(secrets.epgUrl.ifEmpty { snapshot.epgHint.orEmpty() }, snapshot.channels, nowMillis)

    private suspend fun guideFrom(epgUrl: String, channels: List<SChannel>, nowMillis: Long): Map<String, List<SProgram>> {
        if (epgUrl.isEmpty() || channels.isEmpty()) return emptyMap()
        progressReporter()("Guide des programmes…")
        return guideOrEmpty { loadGuide(epgUrl, channels, nowMillis) }
    }

    private fun add(
        e: M3uEntry,
        channels: MutableList<SChannel>,
        movies: MutableList<SMovie>,
        episodes: MutableMap<String, MutableList<Pair<M3uEntry, M3u.EpisodeName>>>,
        seriesNames: MutableMap<String, String>,
    ) {
        run {
            when (M3u.classify(e)) {
                M3u.Kind.LIVE -> channels += SChannel(e.url, e.name, e.group, e.logo, e.tvgId, e.url)
                M3u.Kind.MOVIE -> {
                    val (title, year) = M3u.titleAndYear(e.name)
                    movies += SMovie(e.url, title, year, genres = listOfNotNull(cleanGroup(e.group)), poster = e.logo, locator = e.url, group = e.group)
                }
                M3u.Kind.EPISODE -> {
                    val ep = M3u.episodeName(e.name) ?: M3u.EpisodeName(e.group.ifEmpty { e.name }, 1, 0)
                    val key = ChannelPlan.channelKey(ep.series)
                    seriesNames.putIfAbsent(key, ep.series)
                    episodes.getOrPut(key) { ArrayList() } += e to ep
                }
            }
        }
    }

    private fun buildSeries(
        episodes: Map<String, List<Pair<M3uEntry, M3u.EpisodeName>>>,
        seriesNames: Map<String, String>,
    ): List<SSeries> {
        return episodes.map { (key, list) ->
            val first = list.first().first
            SSeries(
                key = key,
                title = seriesNames.getValue(key),
                genres = listOfNotNull(cleanGroup(first.group)),
                poster = list.firstNotNullOfOrNull { it.first.logo },
                group = first.group,
                episodes = list.mapIndexed { i, (entry, ep) ->
                    SEpisode(entry.url, ep.season, if (ep.episode > 0) ep.episode else i + 1, "Épisode ${if (ep.episode > 0) ep.episode else i + 1}", locator = entry.url)
                }.distinctBy { it.season to it.number }.sortedWith(compareBy({ it.season }, { it.number })),
            )
        }
    }

    /** Le guide est facultatif : une erreur de guide n'empêche pas d'utiliser la playlist. */
    private suspend fun loadGuide(epgUrl: String, channels: List<SChannel>, now: Long): Map<String, List<SProgram>> {
        val url = epgUrl.toHttpUrlOrNull() ?: return emptyMap()
        val byId = channels.filter { it.epgId != null }.groupBy { it.epgId!!.lowercase() }
        val byName = channels.groupBy { ChannelPlan.channelKey(ChannelPlan.stripDecorations(it.name)) }
        val report = progressReporter()
        val guide = http.get(url) { stream ->
            GuideLimits.forChannels(channels.size).parse(GuideStream(stream, report).reader(Charsets.UTF_8), now) { id, names ->
                id.lowercase() in byId || names.any { ChannelPlan.channelKey(ChannelPlan.stripDecorations(it)) in byName }
            }
        }
        return matchGuide(guide, channels)
    }

    override fun streamUrl(config: SourceConfig, secrets: SourceSecrets, locator: String): String = locator

    companion object {
        private val GROUP_PREFIX = Regex("^\\s*\\[?[A-Z]{2,3}\\]?\\s*[|:\\-]\\s*")

        /** « FR | FILMS ACTION » → « Films action » ; groupes vides ignorés. */
        fun cleanGroup(group: String): String? {
            val g = group.replace(GROUP_PREFIX, "").trim()
            if (g.isEmpty()) return null
            return g.lowercase().replaceFirstChar { it.titlecase() }
        }

        /** Associe les programmes XMLTV aux chaînes : par tvg-id, puis par nom normalisé. */
        fun matchGuide(guide: Xmltv.Guide, channels: List<SChannel>): Map<String, List<SProgram>> {
            val idByKey = HashMap<String, String>()
            for ((id, names) in guide.channelNames) {
                for (n in names) idByKey.putIfAbsent(ChannelPlan.channelKey(ChannelPlan.stripDecorations(n)), id)
            }
            val lowerIds = guide.programs.keys.associateBy { it.lowercase() }
            val out = HashMap<String, List<SProgram>>()
            for (c in channels) {
                val id = c.epgId?.lowercase()?.let(lowerIds::get)
                    ?: idByKey[ChannelPlan.channelKey(ChannelPlan.stripDecorations(c.name))]
                    ?: continue
                guide.programs[id]?.let { out[c.key] = it }
            }
            return out
        }
    }
}
