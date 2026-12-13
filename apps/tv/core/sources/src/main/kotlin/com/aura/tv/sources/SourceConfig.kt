package com.aura.tv.sources

import kotlinx.serialization.Serializable

/** Champs du formulaire d'ajout, selon le type de source choisi. */
enum class SourceField { NAME, URL, EPG_URL, USERNAME, PASSWORD }

/**
 * Types de sources pris en charge. L'utilisateur choisit le type à l'ajout ;
 * chaque type a son connecteur et ses champs.
 *
 * Exclus volontairement : portails « Stalker / MAG » (ils imposent d'usurper l'adresse MAC
 * d'un boîtier : voir ADR 015) et Plex (authentification plex.tv, prévue plus tard).
 */
enum class SourceType(
    val label: String,
    val description: String,
    val fields: List<SourceField>,
    /** Libellé du champ URL dans le formulaire. */
    val urlLabel: String,
    val urlHint: String,
) {
    M3U(
        "Playlist M3U",
        "Liste M3U / M3U8 : chaînes, films, séries et guide XMLTV",
        listOf(SourceField.NAME, SourceField.URL, SourceField.EPG_URL),
        "Adresse de la playlist",
        "http://exemple.fr/playlist.m3u",
    ),
    XTREAM(
        "Xtream Codes",
        "Serveur compatible API Xtream : direct, films, séries et guide",
        listOf(SourceField.NAME, SourceField.URL, SourceField.USERNAME, SourceField.PASSWORD),
        "Adresse du serveur",
        "http://exemple.fr:8080",
    ),
    JELLYFIN(
        "Jellyfin",
        "Votre serveur multimédia Jellyfin : films et séries",
        listOf(SourceField.NAME, SourceField.URL, SourceField.USERNAME, SourceField.PASSWORD),
        "Adresse du serveur",
        "http://192.168.1.10:8096",
    ),
    EMBY(
        "Emby",
        "Votre serveur multimédia Emby : films et séries",
        listOf(SourceField.NAME, SourceField.URL, SourceField.USERNAME, SourceField.PASSWORD),
        "Adresse du serveur",
        "http://192.168.1.10:8096",
    ),
}

/**
 * Configuration d'une source, persistée en clair : elle ne contient AUCUN secret.
 * Mots de passe, jetons et adresses de playlist (qui embarquent souvent des identifiants)
 * sont dans [SourceSecrets], chiffrés par le [Vault].
 */
@Serializable
data class SourceConfig(
    val id: String,
    val type: SourceType,
    val name: String,
    /** Adresse du serveur (Xtream, Jellyfin, Emby). Vide pour M3U : l'adresse de playlist est secrète. */
    val serverUrl: String = "",
    val username: String = "",
    /** Guide XMLTV choisi par l'utilisateur (M3U). Peut contenir des identifiants : stocké dans les secrets. */
    val hasCustomEpg: Boolean = false,
    val createdAtMillis: Long = 0,
    /** Identifiant utilisateur Jellyfin/Emby (non secret). */
    val remoteUserId: String = "",
    /** Catégories importées (Xtream). `null` : tout le catalogue du serveur. */
    val selection: ImportSelection? = null,
)

/**
 * Catégories du serveur à importer, par type (identifiants « category_id » du fournisseur).
 * `null` pour un type : tout ; ensemble vide : rien (aucune requête pour ce type).
 */
@Serializable
data class ImportSelection(
    val live: Set<String>? = null,
    val movies: Set<String>? = null,
    val series: Set<String>? = null,
) {
    fun of(kind: GroupKind): Set<String>? = when (kind) { GroupKind.LIVE -> live; GroupKind.MOVIE -> movies; GroupKind.SERIES -> series }
    fun with(kind: GroupKind, ids: Set<String>?): ImportSelection = when (kind) {
        GroupKind.LIVE -> copy(live = ids); GroupKind.MOVIE -> copy(movies = ids); GroupKind.SERIES -> copy(series = ids)
    }
    val isEverything: Boolean get() = live == null && movies == null && series == null
}

/** Catégorie proposée par un serveur, avant import. */
data class RemoteCategory(val kind: GroupKind, val id: String, val name: String)

/** Données sensibles d'une source : jamais journalisées, jamais envoyées ailleurs qu'au serveur de la source. */
@Serializable
data class SourceSecrets(
    val password: String = "",
    /** Jeton d'accès Jellyfin/Emby (le mot de passe n'est pas conservé). */
    val accessToken: String = "",
    val playlistUrl: String = "",
    val epgUrl: String = "",
) {
    override fun toString(): String = "SourceSecrets(***)"
}

/** Saisie du formulaire d'ajout. */
data class SourceDraft(
    val type: SourceType,
    val name: String,
    val url: String,
    val username: String = "",
    val password: String = "",
    val epgUrl: String = "",
) {
    override fun toString(): String = "SourceDraft(type=$type, name=$name)"
}

/** Erreur de source avec un message en français affichable tel quel (sans URL ni identifiant). */
class SourceException(val kind: Kind, message: String, cause: Throwable? = null) : Exception(message, cause) {
    enum class Kind { INVALID_INPUT, UNREACHABLE, UNAUTHORIZED, NOT_FOUND, BAD_FORMAT, SERVER }
}
