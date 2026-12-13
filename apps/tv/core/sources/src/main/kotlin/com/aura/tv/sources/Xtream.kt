package com.aura.tv.sources

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Connecteur API Xtream Codes (player_api.php) : direct, films, séries (épisodes à la demande) et guide xmltv.php.
 * Les identifiants ne servent qu'à parler au serveur choisi par l'utilisateur.
 */
class XtreamConnector(private val http: SourceHttp) : SourceConnector {
    override val type = SourceType.XTREAM

    override suspend fun connect(id: String, draft: SourceDraft, nowMillis: Long): Connected {
        val name = requireName(draft)
        val base = baseUrl(draft.url)
        // Adresse « get.php?username=…&password=… » collée telle quelle : on en extrait les identifiants.
        val pasted = SourceHttp.parseUserUrl(draft.url)
        val username = draft.username.trim().ifEmpty { pasted.queryParameter("username").orEmpty() }
        val password = draft.password.ifEmpty { pasted.queryParameter("password").orEmpty() }
        requireCredentials(draft.copy(username = username, password = password))

        val auth = http.getJson(api(base, username, password, null)) as? JsonObject
            ?: throw SourceException(SourceException.Kind.BAD_FORMAT, "Ce serveur ne répond pas comme un serveur Xtream.")
        val user = auth["user_info"] as? JsonObject
            ?: throw SourceException(SourceException.Kind.BAD_FORMAT, "Ce serveur ne répond pas comme un serveur Xtream.")
        if (user.str("auth") != "1") {
            throw SourceException(SourceException.Kind.UNAUTHORIZED, "Accès refusé : identifiant ou mot de passe incorrect.")
        }
        val status = user.str("status")
        if (status != null && !status.equals("Active", ignoreCase = true)) {
            throw SourceException(SourceException.Kind.UNAUTHORIZED, "Abonnement inactif sur ce serveur (statut : $status).")
        }
        return Connected(
            SourceConfig(id, type, name, serverUrl = base.toString().trimEnd('/'), username = username, createdAtMillis = nowMillis),
            SourceSecrets(password = password),
        )
    }

    override suspend fun fetch(config: SourceConfig, secrets: SourceSecrets, nowMillis: Long): SourceSnapshot {
        val base = baseUrl(config.serverUrl)
        val u = config.username
        val p = secrets.password
        val report = progressReporter()
        suspend fun <T> list(action: String, map: (JsonObject) -> T?): List<T> {
            val label = when (action) { "get_live_streams" -> "Chaînes"; "get_vod_streams" -> "Films"; "get_series" -> "Séries"; else -> null }
            if (label != null) report("$label…")
            val counter = label?.let { ProgressCounter(report, it) }
            return http.getJsonArray(api(base, u, p, action)) { o -> map(o)?.also { counter?.tick() } }.also { counter?.done() }
        }
        // Choix de catégories (Réglages › Sources › Choisir les catégories) : une requête par catégorie
        // retenue, le reste du catalogue n'est jamais téléchargé.
        suspend fun <T> selected(action: String, kind: GroupKind, map: (JsonObject) -> T?): List<T> {
            val ids = config.selection?.of(kind) ?: return list(action, map)
            if (ids.isEmpty()) return emptyList()
            val label = when (kind) { GroupKind.LIVE -> "Chaînes"; GroupKind.MOVIE -> "Films"; GroupKind.SERIES -> "Séries" }
            report("$label…")
            val counter = ProgressCounter(report, label)
            val out = ArrayList<T>()
            for (id in ids.sorted()) {
                val url = api(base, u, p, action).newBuilder().addQueryParameter("category_id", id).build()
                out += http.getJsonArray(url) { o -> map(o)?.also { counter.tick() } }
            }
            counter.done()
            return out
        }
        val notes = ArrayList<String>()
        // Catégories facultatives : un serveur qui les refuse ou les renvoie mal formées ne bloque pas
        // l'import ; les titres sont alors rangés dans « Autres ».
        suspend fun categories(action: String, label: String): Map<String, String> {
            val map = try {
                list(action) { o -> categoryId(o)?.let { it to o.str("category_name").orEmpty().trim() } }
                    .filter { it.second.isNotEmpty() }.toMap()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                emptyMap()
            }
            if (map.isEmpty()) notes += "Catégories $label non fournies par le serveur : titres rangés dans « $OTHER »."
            return map
        }
        fun group(cats: Map<String, String>, o: JsonObject): String = categoryId(o)?.let { cats[it] } ?: OTHER

        val liveCats = if (config.selection?.live?.isEmpty() == true) emptyMap() else categories("get_live_categories", "des chaînes")
        val channels = selected("get_live_streams", GroupKind.LIVE) { s ->
            val id = s.str("stream_id") ?: return@selected null
            SChannel(
                key = id,
                name = s.str("name").orEmpty().trim(),
                group = group(liveCats, s),
                logo = s.str("stream_icon")?.takeIf { it.isNotBlank() },
                epgId = s.str("epg_channel_id")?.takeIf { it.isNotBlank() },
                locator = "live:$id",
                adult = s.str("is_adult") == "1",
            )
        }

        val vodCats = if (config.selection?.movies?.isEmpty() == true) emptyMap() else categories("get_vod_categories", "des films")
        val movies = selected("get_vod_streams", GroupKind.MOVIE) { s ->
            val id = s.str("stream_id") ?: return@selected null
            val (title, year) = M3u.titleAndYear(s.str("name").orEmpty())
            SMovie(
                key = id,
                title = title,
                year = s.str("year")?.toIntOrNull() ?: year,
                genres = listOfNotNull(categoryId(s)?.let { vodCats[it] }?.let { M3uConnector.cleanGroup(it) }),
                synopsis = s.str("plot").orEmpty(),
                poster = s.str("stream_icon")?.takeIf { it.isNotBlank() },
                addedAtMillis = s.str("added")?.toLongOrNull()?.times(1000),
                locator = "movie:$id:${s.str("container_extension") ?: "mp4"}",
                adult = s.str("is_adult") == "1" || Parental.isAdultLabel(group(vodCats, s)),
                group = group(vodCats, s),
            )
        }

        val seriesCats = if (config.selection?.series?.isEmpty() == true) emptyMap() else categories("get_series_categories", "des séries")
        val series = selected("get_series", GroupKind.SERIES) { s ->
            val id = s.str("series_id") ?: return@selected null
            val (title, year) = M3u.titleAndYear(s.str("name").orEmpty())
            SSeries(
                key = id,
                title = title,
                year = s.str("releaseDate")?.take(4)?.toIntOrNull() ?: s.str("year")?.toIntOrNull() ?: year,
                genres = s.str("genre")?.split(',', '/')?.map { it.trim() }?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }
                    ?: listOfNotNull(categoryId(s)?.let { seriesCats[it] }?.let { M3uConnector.cleanGroup(it) }),
                synopsis = s.str("plot").orEmpty(),
                creators = s.str("director")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
                cast = s.str("cast")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(6).orEmpty(),
                poster = s.str("cover")?.takeIf { it.isNotBlank() },
                backdrop = (s["backdrop_path"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull }?.takeIf { it.isNotBlank() },
                addedAtMillis = s.str("last_modified")?.toLongOrNull()?.times(1000),
                adult = s.str("is_adult") == "1" || Parental.isAdultLabel(group(seriesCats, s)),
                group = group(seriesCats, s),
            )
        }

        val programs = if (guideDeferred()) emptyMap() else guideFor(config, secrets, channels, nowMillis)

        return SourceSnapshot(config.id, nowMillis, channels, movies, series, programs, notes = notes)
    }

    override suspend fun categories(config: SourceConfig, secrets: SourceSecrets): List<RemoteCategory> {
        val base = baseUrl(config.serverUrl)
        val out = ArrayList<RemoteCategory>()
        for ((kind, action) in listOf(
            GroupKind.LIVE to "get_live_categories", GroupKind.MOVIE to "get_vod_categories", GroupKind.SERIES to "get_series_categories",
        )) {
            val list = try {
                http.getJsonArray(api(base, config.username, secrets.password, action)) { o ->
                    val id = categoryId(o) ?: return@getJsonArray null
                    val name = o.str("category_name").orEmpty().trim().ifEmpty { return@getJsonArray null }
                    RemoteCategory(kind, id, name)
                }
            } catch (e: SourceException) {
                if (kind == GroupKind.LIVE) throw e // serveur injoignable ou identifiants refusés
                emptyList()
            }
            out += list
        }
        return out
    }

    /** Guide xmltv.php, limité aux chaînes de l'abonnement. Facultatif : une erreur donne un guide vide. */
    override suspend fun guide(config: SourceConfig, secrets: SourceSecrets, snapshot: SourceSnapshot, nowMillis: Long) =
        guideFor(config, secrets, snapshot.channels, nowMillis)

    private suspend fun guideFor(config: SourceConfig, secrets: SourceSecrets, channels: List<SChannel>, nowMillis: Long): Map<String, List<SProgram>> {
        if (channels.isEmpty()) return emptyMap()
        val base = baseUrl(config.serverUrl)
        val report = progressReporter()
        return guideOrEmpty {
            val epgIds = channels.mapNotNull { it.epgId?.lowercase() }.toSet()
            val limits = GuideLimits.forChannels(epgIds.size)
            report("Guide des programmes…")
            val guide = http.get(xmltv(base, config.username, secrets.password)) { stream ->
                limits.parse(GuideStream(stream, report).reader(Charsets.UTF_8), nowMillis) { id, _ -> id.lowercase() in epgIds }
            }
            M3uConnector.matchGuide(guide, channels)
        }
    }

    override suspend fun episodes(config: SourceConfig, secrets: SourceSecrets, series: SSeries): List<SEpisode> {
        val base = baseUrl(config.serverUrl)
        val url = api(base, config.username, secrets.password, "get_series_info").newBuilder()
            .addQueryParameter("series_id", series.key).build()
        val root = http.getJson(url) as? JsonObject ?: return emptyList()
        val bySeason = root["episodes"] as? JsonObject ?: return emptyList()
        return bySeason.entries.flatMap { (seasonKey, list) ->
            (list as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { e ->
                val id = e.str("id") ?: return@mapNotNull null
                val info = e["info"] as? JsonObject
                val season = e.str("season")?.toIntOrNull() ?: seasonKey.toIntOrNull() ?: 1
                val number = e.str("episode_num")?.toIntOrNull() ?: 0
                SEpisode(
                    key = id,
                    season = season,
                    number = number,
                    title = e.str("title").orEmpty().let { t -> cleanEpisodeTitle(t, series.title) }.ifEmpty { "Épisode $number" },
                    synopsis = info?.str("plot").orEmpty(),
                    durationMinutes = info?.str("duration_secs")?.toIntOrNull()?.div(60),
                    still = info?.str("movie_image")?.takeIf { it.isNotBlank() },
                    locator = "series:$id:${e.str("container_extension") ?: "mp4"}",
                )
            }
        }.sortedWith(compareBy({ it.season }, { it.number }))
    }

    override fun streamUrl(config: SourceConfig, secrets: SourceSecrets, locator: String): String {
        val parts = locator.split(':')
        val base = baseUrl(config.serverUrl)
        val (kind, id) = parts[0] to parts.getOrElse(1) { "" }
        val ext = parts.getOrElse(2) { "" }
        val file = when (kind) {
            "live" -> "$id.ts"
            else -> "$id.$ext"
        }
        return base.newBuilder()
            .addPathSegment(kind).addPathSegment(config.username).addPathSegment(secrets.password).addPathSegment(file)
            .build().toString()
    }

    companion object {
        /** Retire « player_api.php », « get.php » et la requête d'une adresse collée. */
        fun baseUrl(raw: String): HttpUrl {
            val url = SourceHttp.parseUserUrl(raw)
            val segments = url.pathSegments.filter { it.isNotEmpty() && !it.endsWith(".php") }
            return url.newBuilder().query(null).encodedPath("/").apply { segments.forEach { addPathSegment(it) } }.build()
        }

        fun api(base: HttpUrl, username: String, password: String, action: String?): HttpUrl =
            base.newBuilder().addPathSegment("player_api.php")
                .addQueryParameter("username", username).addQueryParameter("password", password)
                .apply { if (action != null) addQueryParameter("action", action) }
                .build()

        fun xmltv(base: HttpUrl, username: String, password: String): HttpUrl =
            base.newBuilder().addPathSegment("xmltv.php")
                .addQueryParameter("username", username).addQueryParameter("password", password).build()

        private val EPISODE_PREFIX = Regex("""^[\s\-|.]*[Ss]\d{1,2}\s*[Ee]\d{1,3}[\s\-|.]*""")

        /** « Série - S01E02 - Titre » → « Titre ». */
        fun cleanEpisodeTitle(raw: String, seriesTitle: String): String {
            var t = raw.trim()
            if (t.startsWith(seriesTitle, ignoreCase = true)) t = t.drop(seriesTitle.length)
            t = t.replace(EPISODE_PREFIX, "")
            return t.trim()
        }
    }
}

/** Catégorie « Autres » : titres sans catégorie lisible. */
internal const val OTHER = "Autres"

/**
 * Identifiant de catégorie, quelle que soit sa forme selon les serveurs : texte (« 12 »), nombre
 * (12 ou 12.0), vide, nul, ou seulement un tableau `category_ids`.
 */
internal fun categoryId(o: JsonObject): String? {
    fun clean(v: String?) = v?.trim()?.removeSuffix(".0")?.takeIf { it.isNotEmpty() && it != "null" }
    clean(o.str("category_id"))?.let { return it }
    return (o["category_ids"] as? JsonArray)?.firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull?.let(::clean) }
}

internal fun JsonObject.str(key: String): String? = when (val v: JsonElement? = this[key]) {
    is JsonPrimitive -> v.contentOrNull?.takeIf { it != "null" }
    else -> null
}

internal fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()
