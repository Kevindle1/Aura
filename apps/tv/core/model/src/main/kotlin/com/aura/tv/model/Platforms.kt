package com.aura.tv.model

/**
 * Plateformes de streaming connues d'AURA.
 *
 * AURA n'imite pas l'interface de ces services : une page plateforme reprend la mise en page
 * AURA, teintée des couleurs de la plateforme pour qu'elle soit reconnue au premier coup d'œil.
 * Le nom est affiché en texte ; les logos officiels ne sont pas embarqués.
 *
 * Les couleurs sont en ARGB (module sans dépendance Android).
 */
enum class Platform(
    val id: String,
    val label: String,
    /** Fond de la carte et de la page. */
    val background: Long,
    /** Couleur du nom sur la carte. */
    val accent: Long,
    /** Couleur signature (pastilles, halo de la page) : toujours visible sur fond sombre. */
    val signature: Long,
    /** Style du nom sur la carte. */
    val wordmark: Wordmark,
) {
    NETFLIX("netflix", "Netflix", 0xFF0B0B0B, 0xFFE50914, 0xFFE50914, Wordmark("NETFLIX", Wordmark.Weight.Black, tracking = 0.02f)),
    PRIME_VIDEO("prime", "Prime Video", 0xFF0F171E, 0xFF1A98FF, 0xFF1A98FF, Wordmark("prime video", Wordmark.Weight.Bold, tracking = -0.01f)),
    DISNEY_PLUS("disney", "Disney+", 0xFF0A1440, 0xFFFFFFFF, 0xFF1F80E0, Wordmark("Disney+", Wordmark.Weight.Semibold, serif = true)),
    CANAL_PLUS("canal", "Canal+", 0xFF000000, 0xFFFFFFFF, 0xFFF4F3EF, Wordmark("CANAL+", Wordmark.Weight.Black, tracking = 0.04f)),
    HBO_MAX("hbomax", "HBO Max", 0xFF050A1F, 0xFF2D5BFF, 0xFF2D5BFF, Wordmark("HBO Max", Wordmark.Weight.Black, tracking = 0.01f)),
    APPLE_TV("appletv", "Apple TV", 0xFF000000, 0xFFF5F5F7, 0xFFC7C7CC, Wordmark("Apple TV", Wordmark.Weight.Semibold, tracking = -0.01f)),
    PARAMOUNT_PLUS("paramount", "Paramount+", 0xFF00184A, 0xFF2E7BFF, 0xFF2E7BFF, Wordmark("Paramount+", Wordmark.Weight.Bold)),
    ;

    data class Wordmark(
        val text: String,
        val weight: Weight,
        val tracking: Float = 0f,
        val serif: Boolean = false,
    ) {
        enum class Weight { Semibold, Bold, Black }
    }

    companion object {
        fun fromId(id: String): Platform? = entries.firstOrNull { it.id == id }
    }
}

/** Contenus disponibles sur une plateforme, dans l'ordre du catalogue. */
fun <T : MediaItem> List<T>.onPlatform(platform: Platform?): List<T> =
    if (platform == null) this else filter { platform in it.platforms }
