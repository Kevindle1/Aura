package com.aura.tv.sources

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.Headers
import okhttp3.HttpUrl
import java.time.Instant

/**
 * Connecteur Jellyfin / Emby (API REST communes). Le mot de passe sert une seule fois à obtenir
 * un jeton d'accès ; seul le jeton est conservé (chiffré). Lecture en « direct play » (fichier d'origine).
 *
 * Le direct (Live TV) de ces serveurs n'est pas encore pris en charge : il impose d'ouvrir un flux
 * côté serveur (PlaybackInfo / LiveStreams).
 */
class JellyfinConnector(private val http: SourceHttp, override val type: SourceType) : SourceConnector {

    init {
        require(type == SourceType.JELLYFIN || type == SourceType.EMBY)
    }

    private val isEmby get() = type == SourceType.EMBY

    private fun authHeaders(deviceId: String, token: String?): Headers {
        val value = buildString {
            append(if (isEmby) "Emby " else "MediaBrowser ")
            append("Client=\"AURA TV\", Device=\"Android TV\", DeviceId=\"aura-$deviceId\", Version=\"0.1.0\"")
            if (token != null) append(", Token=\"$token\"")
        }
        return if (isEmby) {
            Headers.Builder().add("X-Emby-Authorization", value).apply { if (token != null) add("X-Emby-Token", token) }.build()
        } else {
            Headers.headersOf("Authorization", value)
        }
    }

    override suspend fun connect(id: String, draft: SourceDraft, nowMillis: Long): Connected {
        val name = requireName(draft)
        // Jellyfin et Emby acceptent un mot de passe vide ; l'utilisateur est obligatoire.
        if (draft.username.isBlank()) throw SourceException(SourceException.Kind.INVALID_INPUT, "Saisissez le nom d'utilisateur.")
        var base = root(draft.url)
        val body = buildJsonObject { put("Username", draft.username.trim()); put("Pw", draft.password) }.toString()
        val response = try {
            http.postJson(base.newBuilder().addPathSegments("Users/AuthenticateByName").build(), body, authHeaders(id, null))
        } catch (e: SourceException) {
            // Emby est parfois servi sous /emby.
            if (e.kind != SourceException.Kind.NOT_FOUND || !isEmby) throw e
            base = base.newBuilder().addPathSegment("emby").build()
            http.postJson(base.newBuilder().addPathSegments("Users/AuthenticateByName").build(), body, authHeaders(id, null))
        }
        val obj = response as? JsonObject
        val token = obj?.str("AccessToken")
        val userId = (obj?.get("User") as? JsonObject)?.str("Id")
        if (token.isNullOrEmpty() || userId.isNullOrEmpty()) {
            throw SourceException(SourceException.Kind.BAD_FORMAT, "Ce serveur ne répond pas comme un serveur ${type.label}.")
        }
        return Connected(
            SourceConfig(id, type, name, serverUrl = base.toString().trimEnd('/'), username = draft.username.trim(),
                createdAtMillis = nowMillis, remoteUserId = userId),
            SourceSecrets(accessToken = token),
        )
    }

    /** Lecture par pages de [PAGE] éléments : bibliothèques volumineuses sans réponse géante. */
    private suspend fun <T> items(config: SourceConfig, secrets: SourceSecrets, build: HttpUrl.Builder.() -> Unit, map: (JsonObject) -> T?): List<T> {
        val out = ArrayList<T>()
        var start = 0
        while (true) {
            val url = root(config.serverUrl).newBuilder().addPathSegment("Users").addPathSegment(config.remoteUserId).addPathSegment("Items")
                .apply(build)
                .addQueryParameter("StartIndex", start.toString()).addQueryParameter("Limit", PAGE.toString())
                .build()
            val res = http.getJson(url, authHeaders(config.id, secrets.accessToken)) as? JsonObject
            val page = (res?.get("Items") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
            page.mapNotNullTo(out, map)
            val total = res?.str("TotalRecordCount")?.toIntOrNull()
            start += page.size
            if (page.size < PAGE || (total != null && start >= total)) break
        }
        return out
    }

    override suspend fun fetch(config: SourceConfig, secrets: SourceSecrets, nowMillis: Long): SourceSnapshot {
        val base = root(config.serverUrl)
        val fields = "Overview,Genres,People,DateCreated,ProductionYear,OfficialRating"
        val report = progressReporter()
        report("Films…")
        val movies = items(config, secrets, {
            addQueryParameter("IncludeItemTypes", "Movie"); addQueryParameter("Recursive", "true")
            addQueryParameter("Fields", fields); addQueryParameter("SortBy", "SortName")
        }) { m ->
            val id = m.str("Id") ?: return@items null
            val people = m["People"] as? JsonArray
            SMovie(
                key = id,
                title = m.str("Name").orEmpty(),
                year = m.str("ProductionYear")?.toIntOrNull(),
                durationMinutes = m.str("RunTimeTicks")?.toLongOrNull()?.let { (it / 600_000_000L).toInt() },
                genres = (m["Genres"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
                synopsis = m.str("Overview").orEmpty(),
                directors = people.names("Director"),
                cast = people.names("Actor").take(6),
                poster = image(base, id, m, "Primary"),
                backdrop = backdrop(base, id, m),
                addedAtMillis = m.str("DateCreated")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
                locator = id,
                adult = m.str("OfficialRating")?.let { it.equals("XXX", true) || it.equals("X", true) || it == "FR-18" } == true,
            )
        }
        report("Séries…")
        val series = items(config, secrets, {
            addQueryParameter("IncludeItemTypes", "Series"); addQueryParameter("Recursive", "true")
            addQueryParameter("Fields", fields); addQueryParameter("SortBy", "SortName")
        }) { s ->
            val id = s.str("Id") ?: return@items null
            val people = s["People"] as? JsonArray
            SSeries(
                key = id,
                title = s.str("Name").orEmpty(),
                year = s.str("ProductionYear")?.toIntOrNull(),
                genres = (s["Genres"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
                synopsis = s.str("Overview").orEmpty(),
                cast = people.names("Actor").take(6),
                poster = image(base, id, s, "Primary"),
                backdrop = backdrop(base, id, s),
                addedAtMillis = s.str("DateCreated")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
            )
        }
        return SourceSnapshot(config.id, nowMillis, movies = movies, series = series)
    }

    override suspend fun episodes(config: SourceConfig, secrets: SourceSecrets, series: SSeries): List<SEpisode> {
        val base = root(config.serverUrl)
        val url = base.newBuilder().addPathSegment("Shows").addPathSegment(series.key).addPathSegment("Episodes")
            .addQueryParameter("UserId", config.remoteUserId).addQueryParameter("Fields", "Overview").build()
        val res = http.getJson(url, authHeaders(config.id, secrets.accessToken)) as? JsonObject
        return (res?.get("Items") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { e ->
            val id = e.str("Id") ?: return@mapNotNull null
            SEpisode(
                key = id,
                season = e.str("ParentIndexNumber")?.toIntOrNull() ?: 1,
                number = e.str("IndexNumber")?.toIntOrNull() ?: 0,
                title = e.str("Name").orEmpty(),
                synopsis = e.str("Overview").orEmpty(),
                durationMinutes = e.str("RunTimeTicks")?.toLongOrNull()?.let { (it / 600_000_000L).toInt() },
                still = image(base, id, e, "Primary", maxWidth = 640),
                locator = id,
            )
        }.sortedWith(compareBy({ it.season }, { it.number }))
    }

    /** Lecture directe du fichier d'origine. Le jeton passe en paramètre (le lecteur ne peut pas envoyer d'en-tête). */
    override fun streamUrl(config: SourceConfig, secrets: SourceSecrets, locator: String): String =
        root(config.serverUrl).newBuilder().addPathSegment("Videos").addPathSegment(locator).addPathSegment("stream")
            .addQueryParameter("static", "true")
            .addQueryParameter(if (isEmby) "api_key" else "ApiKey", secrets.accessToken)
            .build().toString()

    private fun image(base: HttpUrl, id: String, item: JsonObject, kind: String, maxWidth: Int = 480): String? {
        val tag = (item["ImageTags"] as? JsonObject)?.str(kind) ?: return null
        return base.newBuilder().addPathSegment("Items").addPathSegment(id).addPathSegment("Images").addPathSegment(kind)
            .addQueryParameter("tag", tag).addQueryParameter("maxWidth", maxWidth.toString()).build().toString()
    }

    private fun backdrop(base: HttpUrl, id: String, item: JsonObject): String? {
        val tag = (item["BackdropImageTags"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull } ?: return null
        return base.newBuilder().addPathSegment("Items").addPathSegment(id).addPathSegments("Images/Backdrop/0")
            .addQueryParameter("tag", tag).addQueryParameter("maxWidth", "1280").build().toString()
    }

    private fun JsonArray?.names(type: String): List<String> =
        this.orEmpty().mapNotNull { it as? JsonObject }.filter { it.str("Type") == type }.mapNotNull { it.str("Name") }

    companion object {
        const val PAGE = 1000

        fun root(raw: String): HttpUrl {
            val url = SourceHttp.parseUserUrl(raw)
            val segments = url.pathSegments.filter { it.isNotEmpty() && it != "web" && !it.startsWith("index.html") }
            return url.newBuilder().query(null).fragment(null).encodedPath("/").apply { segments.forEach { addPathSegment(it) } }.build()
        }
    }
}
