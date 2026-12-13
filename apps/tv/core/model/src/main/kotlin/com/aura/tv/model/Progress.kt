package com.aura.tv.model

/** Progression de lecture d'un contenu pour un profil. */
data class WatchProgress(
    val mediaId: MediaId,
    val positionMillis: Long,
    val durationMillis: Long,
    val updatedAtMillis: Long,
) {
    val fraction: Float
        get() = if (durationMillis <= 0) 0f else (positionMillis.toFloat() / durationMillis).coerceIn(0f, 1f)

    val remainingMillis: Long get() = (durationMillis - positionMillis).coerceAtLeast(0)

    /** Au-delà de 95 %, un contenu est considéré comme terminé (générique de fin). */
    val isCompleted: Boolean get() = fraction >= COMPLETION_THRESHOLD

    /** Une progression trop courte (< 1 min) n'est pas proposée en reprise. */
    val isResumable: Boolean get() = !isCompleted && positionMillis >= MIN_RESUME_MILLIS

    /**
     * Fusionne deux progressions du même contenu : la plus récente gagne,
     * une donnée ancienne n'écrase jamais une donnée récente (cahier des charges §14).
     */
    fun mergeWith(other: WatchProgress): WatchProgress {
        require(other.mediaId == mediaId) { "Contenus différents" }
        return if (other.updatedAtMillis > updatedAtMillis) other else this
    }

    companion object {
        const val COMPLETION_THRESHOLD = 0.95f
        const val MIN_RESUME_MILLIS = 60_000L
    }
}
