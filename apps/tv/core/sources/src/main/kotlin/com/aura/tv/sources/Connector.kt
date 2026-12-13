package com.aura.tv.sources

/** Résultat de la connexion initiale : configuration (non secrète) + secrets à chiffrer. */
data class Connected(val config: SourceConfig, val secrets: SourceSecrets)

/**
 * Connecteur d'un type de source. Les connecteurs lisent le catalogue du serveur de l'utilisateur ;
 * ils ne transmettent rien à un tiers et ne contournent aucune protection (pas de DRM, pas d'usurpation
 * d'appareil). La lecture vidéo se fait directement entre le téléviseur et le serveur de la source.
 */
interface SourceConnector {
    val type: SourceType

    /** Valide la saisie et ouvre la session (ex. Jellyfin : échange le mot de passe contre un jeton). */
    suspend fun connect(id: String, draft: SourceDraft, nowMillis: Long): Connected

    /** Télécharge le catalogue complet. */
    suspend fun fetch(config: SourceConfig, secrets: SourceSecrets, nowMillis: Long): SourceSnapshot

    /** Épisodes d'une série chargés à la demande (sources où ils ne sont pas dans le catalogue). */
    suspend fun episodes(config: SourceConfig, secrets: SourceSecrets, series: SSeries): List<SEpisode> =
        series.episodes.orEmpty()

    /** Adresse de lecture, construite au moment de jouer. Ne jamais la journaliser. */
    fun streamUrl(config: SourceConfig, secrets: SourceSecrets, locator: String): String

    companion object {
        /** Fenêtre de guide conservée : 6 h passées, 3 jours à venir. */
        const val EPG_PAST_MS = 6 * 3_600_000L
        const val EPG_FUTURE_MS = 72 * 3_600_000L
    }
}

fun requireName(draft: SourceDraft): String =
    draft.name.trim().ifEmpty { throw SourceException(SourceException.Kind.INVALID_INPUT, "Donnez un nom à la source.") }

fun requireCredentials(draft: SourceDraft) {
    if (draft.username.isBlank()) throw SourceException(SourceException.Kind.INVALID_INPUT, "Saisissez l'identifiant.")
    if (draft.password.isEmpty()) throw SourceException(SourceException.Kind.INVALID_INPUT, "Saisissez le mot de passe.")
}
