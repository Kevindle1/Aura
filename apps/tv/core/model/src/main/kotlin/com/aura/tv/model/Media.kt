package com.aura.tv.model

/**
 * Identifiant interne stable d'un contenu AURA.
 *
 * Il ne doit jamais être un identifiant brut du fournisseur : voir ARCHITECTURE.md §6
 * (hash de l'empreinte de source, du type et de la clé fournisseur normalisée).
 */
@JvmInline
value class MediaId(val value: String)

/** Référence d'image indépendante de la plateforme de chargement. */
sealed interface ImageRef {
    /** Image distante (TMDb, logo fournisseur…). */
    data class Url(val url: String) : ImageRef

    /** Ressource Android embarquée (utilisée uniquement par les données de démonstration). */
    data class Resource(val resId: Int) : ImageRef
}

data class AudioTrackInfo(val language: String, val label: String)

sealed interface MediaItem {
    val id: MediaId
    val title: String
    val synopsis: String
    val genres: List<String>
    val poster: ImageRef?
    val backdrop: ImageRef?

    /** Mention de source / licence à afficher (ex. CC-BY, attribution TMDb). */
    val attribution: String?

    /** Plateformes sur lesquelles le titre est disponible (source : TMDb / JustWatch à l'étape 3). */
    val platforms: List<Platform>

    /** Date d'ajout dans la source (rangée « Derniers ajouts ») ; inconnue pour certaines sources. */
    val addedAtMillis: Long?
}

data class Movie(
    override val id: MediaId,
    override val title: String,
    val year: Int,
    val durationMinutes: Int,
    override val genres: List<String>,
    override val synopsis: String,
    val directors: List<String>,
    val cast: List<String>,
    override val poster: ImageRef?,
    override val backdrop: ImageRef?,
    val audioLanguages: List<String> = emptyList(),
    val subtitleLanguages: List<String> = emptyList(),
    val quality: String? = null,
    override val attribution: String? = null,
    override val platforms: List<Platform> = emptyList(),
    override val addedAtMillis: Long? = null,
    /** Versions d'un même film (4K, VOSTFR, autre source…) regroupées sous une seule fiche ; vide = une seule. */
    val versions: List<MovieVersion> = emptyList(),
) : MediaItem

/** Une version lisible d'un film ; [label] : « 4K », « VOSTFR », « HD · MULTI »… */
data class MovieVersion(val id: MediaId, val label: String)

data class Series(
    override val id: MediaId,
    override val title: String,
    val firstYear: Int,
    val lastYear: Int?,
    override val genres: List<String>,
    override val synopsis: String,
    val creators: List<String>,
    val cast: List<String>,
    override val poster: ImageRef?,
    override val backdrop: ImageRef?,
    val seasons: List<Season>,
    override val attribution: String? = null,
    override val platforms: List<Platform> = emptyList(),
    override val addedAtMillis: Long? = null,
) : MediaItem {
    val episodeCount: Int get() = seasons.sumOf { it.episodes.size }
}

data class Season(val number: Int, val episodes: List<Episode>)

data class Episode(
    val id: MediaId,
    val seriesId: MediaId,
    val seasonNumber: Int,
    val number: Int,
    val title: String,
    val synopsis: String,
    val durationMinutes: Int,
    val still: ImageRef?,
) {
    /** « S1 · É3 » : code court affiché dans l'interface. */
    val code: String get() = "S$seasonNumber · É$number"
}

data class Channel(
    val id: MediaId,
    val number: Int,
    val name: String,
    val category: String,
    val logo: ImageRef?,
    val programs: List<Program>,
)

/** Programme EPG. Les horaires sont en millisecondes epoch (UTC). */
data class Program(
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val synopsis: String,
    val image: ImageRef?,
) {
    fun isOnAir(nowMillis: Long): Boolean = nowMillis in startMillis until endMillis

    fun progress(nowMillis: Long): Float =
        ((nowMillis - startMillis).toFloat() / (endMillis - startMillis).coerceAtLeast(1)).coerceIn(0f, 1f)
}

fun Channel.currentProgram(nowMillis: Long): Program? = programs.firstOrNull { it.isOnAir(nowMillis) }

fun Channel.nextProgram(nowMillis: Long): Program? =
    programs.filter { it.startMillis >= nowMillis }.minByOrNull { it.startMillis }
