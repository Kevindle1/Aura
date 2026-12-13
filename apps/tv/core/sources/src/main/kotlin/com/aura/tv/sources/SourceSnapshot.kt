package com.aura.tv.sources

import kotlinx.serialization.Serializable

/**
 * Catalogue brut d'une source, tel que lu chez le fournisseur, avant conversion en modèle AURA.
 * Mis en cache sur disque (chiffré par le [Vault] : un « locator » M3U peut contenir des identifiants).
 *
 * `key` : clé fournisseur stable (id de flux, id d'élément…) ; `locator` : de quoi reconstruire
 * l'adresse de lecture au moment de jouer, avec les secrets.
 */
@Serializable
data class SourceSnapshot(
    val sourceId: String,
    val fetchedAtMillis: Long,
    val channels: List<SChannel> = emptyList(),
    val movies: List<SMovie> = emptyList(),
    val series: List<SSeries> = emptyList(),
    /** Programmes par clé de chaîne. */
    val programs: Map<String, List<SProgram>> = emptyMap(),
    /** Guide annoncé par une playlist M3U (url-tvg), pour le charger après coup. Cache chiffré. */
    val epgHint: String? = null,
    /** Avertissements d'import affichables (ex. catégories illisibles). Jamais de secret ni d'adresse. */
    val notes: List<String> = emptyList(),
)

@Serializable
data class SChannel(
    val key: String,
    val name: String,
    val group: String = "",
    val logo: String? = null,
    val epgId: String? = null,
    val locator: String,
    /** Contenu signalé « adulte » par le fournisseur (en plus de la détection par catégorie). */
    val adult: Boolean = false,
)

@Serializable
data class SMovie(
    val key: String,
    val title: String,
    val year: Int? = null,
    val durationMinutes: Int? = null,
    val genres: List<String> = emptyList(),
    val synopsis: String = "",
    val directors: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val poster: String? = null,
    val backdrop: String? = null,
    val addedAtMillis: Long? = null,
    val locator: String,
    val adult: Boolean = false,
    /** Catégorie brute du fournisseur (« FR | FILMS 4K ») : sert à masquer des groupes ou des pays. */
    val group: String = "",
)

@Serializable
data class SSeries(
    val key: String,
    val title: String,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val synopsis: String = "",
    val creators: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val poster: String? = null,
    val backdrop: String? = null,
    val addedAtMillis: Long? = null,
    /** `null` = épisodes chargés à la demande (Xtream, Jellyfin, Emby). */
    val episodes: List<SEpisode>? = null,
    val adult: Boolean = false,
    /** Catégorie brute du fournisseur. */
    val group: String = "",
)

@Serializable
data class SEpisode(
    val key: String,
    val season: Int,
    val number: Int,
    val title: String,
    val synopsis: String = "",
    val durationMinutes: Int? = null,
    val still: String? = null,
    val locator: String,
)

@Serializable
data class SProgram(
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val description: String = "",
    val icon: String? = null,
)
