package com.aura.tv.model

import java.text.Normalizer

/**
 * Recommandations locales, calculées sur le téléviseur à partir de l'historique du profil actif :
 * rien n'est envoyé à un service tiers.
 *
 * 1. Suite d'une saga : « Film 1 » et « Film 2 » vus → « Film 3 » en premier.
 * 2. Titres qui partagent des acteurs avec ce qui a été vu ou mis dans « Ma liste ».
 * 3. Titres des genres les plus regardés.
 * Les titres déjà terminés ne sont jamais proposés.
 */
object Recommendations {

    data class Pick(val item: MediaItem, val reason: Reason)

    enum class Reason { SAGA_NEXT, SAME_CAST, SAME_GENRE }

    /**
     * @param seriesOf série d'un épisode (les progressions d'épisodes comptent pour leur série).
     */
    fun forYou(
        all: List<MediaItem>,
        progress: Map<MediaId, WatchProgress>,
        favorites: Set<MediaId>,
        seriesOf: (MediaId) -> MediaId? = { null },
        limit: Int = 20,
    ): List<Pick> {
        if (all.isEmpty()) return emptyList()
        val byId = all.associateBy { it.id }
        // Titres vus (au moins entamés) : films directement, séries via leurs épisodes.
        val watchedIds = LinkedHashSet<MediaId>()
        val completed = HashSet<MediaId>()
        progress.values.sortedByDescending { it.updatedAtMillis }.forEach { p ->
            val id = if (p.mediaId in byId) p.mediaId else seriesOf(p.mediaId)
            if (id != null && id in byId) {
                watchedIds += id
                if (p.isCompleted && byId[id] is Movie) completed += id
            }
        }
        val liked = watchedIds + favorites.filter { it in byId }
        if (liked.isEmpty()) return emptyList()

        val picks = LinkedHashMap<MediaId, Pick>()
        fun offer(item: MediaItem, reason: Reason) {
            if (item.id !in watchedIds && item.id !in picks) picks[item.id] = Pick(item, reason)
        }

        // 1. Sagas : le prochain épisode non vu de chaque saga commencée.
        val sagas = all.filterIsInstance<Movie>().mapNotNull { m -> sagaKey(m.title)?.let { it to m } }
            .groupBy({ it.first.base }, { it.first.number to it.second })
        sagas.values.forEach { entries ->
            if (entries.size < 2) return@forEach
            val ordered = entries.sortedWith(compareBy({ it.first }, { it.second.year }))
            val seen = ordered.filter { it.second.id in watchedIds }
            if (seen.isEmpty()) return@forEach
            val lastSeen = seen.maxOf { it.first }
            ordered.firstOrNull { it.first > lastSeen && it.second.id !in watchedIds }?.let { offer(it.second, Reason.SAGA_NEXT) }
        }

        // 2. et 3. Score : acteurs en commun (fort), genres en commun (faible), récence en départage.
        val castWeight = HashMap<String, Int>()
        val genreWeight = HashMap<String, Int>()
        liked.forEach { id ->
            val item = byId[id] ?: return@forEach
            castOf(item).take(CAST_CONSIDERED).forEach { castWeight.merge(norm(it), 1, Int::plus) }
            item.genres.forEach { genreWeight.merge(norm(it), 1, Int::plus) }
        }
        all.asSequence()
            .filter { it.id !in watchedIds && it.id !in picks && it.id !in completed }
            .map { item ->
                val cast = castOf(item).take(CAST_CONSIDERED).sumOf { castWeight[norm(it)] ?: 0 }
                val genre = item.genres.sumOf { genreWeight[norm(it)] ?: 0 }
                Triple(item, cast, genre)
            }
            .filter { (_, cast, genre) -> cast > 0 || genre > 0 }
            .sortedWith(
                compareByDescending<Triple<MediaItem, Int, Int>> { it.second * 4 + it.third }
                    .thenByDescending { it.first.addedAtMillis ?: 0L }
                    .thenByDescending { it.first.latestYear },
            )
            .take(limit)
            .forEach { (item, cast, _) -> offer(item, if (cast > 0) Reason.SAME_CAST else Reason.SAME_GENRE) }

        return picks.values.take(limit)
    }

    /** Acteur le plus présent dans l'historique, avec ses autres titres non vus (au moins [min]). */
    fun withActor(
        all: List<MediaItem>,
        progress: Map<MediaId, WatchProgress>,
        favorites: Set<MediaId>,
        seriesOf: (MediaId) -> MediaId? = { null },
        min: Int = 2,
    ): Pair<String, List<MediaItem>>? {
        val byId = all.associateBy { it.id }
        val seen = progress.keys.mapNotNull { if (it in byId) it else seriesOf(it) }.filter { it in byId }.toSet()
        val liked = seen + favorites.filter { it in byId }
        val counts = HashMap<String, Pair<String, Int>>()
        liked.forEach { id ->
            byId[id]?.let(::castOf)?.take(CAST_CONSIDERED)?.forEach { name ->
                val k = norm(name)
                counts[k] = name to ((counts[k]?.second ?: 0) + 1)
            }
        }
        counts.entries.sortedByDescending { it.value.second }.forEach { (key, value) ->
            val titles = all.filter { it.id !in seen && castOf(it).take(CAST_CONSIDERED).any { c -> norm(c) == key } }
            if (titles.size >= min) return value.first to titles.sortedByDescending { it.latestYear }
        }
        return null
    }

    data class SagaKey(val base: String, val number: Int)

    /**
     * Rang d'un film dans sa saga, d'après son titre : « Shrek 2 », « Toy Story 3 »,
     * « Rocky IV », « Dune : Deuxième partie », « Ocean's Eleven ». Un titre sans numéro compte
     * comme le premier (« Shrek »), à condition qu'une suite existe.
     */
    fun sagaKey(title: String): SagaKey? {
        val clean = title.replace(BRACKETED, "")
            .replace(COUNTRY, "") // préfixe de pays des listes IPTV : « FR - »
            .trim()
        // Sous-titre après « : » ou « - » : « Dune : Deuxième partie », « Mission: Impossible 2 - … ».
        val head = clean.split(SUBTITLE).first().trim()
        val subtitle = clean.removePrefix(head).trimStart(' ', ':', '-', '–')
        NUMBERED.find(head)?.let { m ->
            val n = m.groupValues[2].toIntOrNull() ?: ROMAN[m.groupValues[2].uppercase()] ?: return null
            if (m.groupValues[1].isBlank()) return null
            return SagaKey(norm(m.groupValues[1]), n)
        }
        ORDINALS.entries.firstOrNull { (word, _) -> norm(subtitle).startsWith(word) }?.let { (_, n) ->
            return SagaKey(norm(head), n)
        }
        return if (head.isNotBlank()) SagaKey(norm(head), 1) else null
    }

    private fun castOf(item: MediaItem): List<String> = when (item) {
        is Movie -> item.cast
        is Series -> item.cast
    }

    internal fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(MARKS, "")
            .replace(NON_ALNUM, " ").replace(SPACES, " ").trim()

    private const val CAST_CONSIDERED = 5
    private val ROMAN = mapOf("II" to 2, "III" to 3, "IV" to 4, "V" to 5, "VI" to 6, "VII" to 7, "VIII" to 8, "IX" to 9)
    private val BRACKETED = Regex("\\s*[\\[(].*?[\\])]")
    private val COUNTRY = Regex("^[A-Z]{2,3}\\s*[|:\\-–]\\s*")
    private val SUBTITLE = Regex("\\s[:\\-–]\\s|:\\s")
    private val NUMBERED = Regex("^(.*?)\\s+(\\d{1,2}|${ROMAN.keys.joinToString("|")})$", RegexOption.IGNORE_CASE)
    private val MARKS = Regex("\\p{M}+")
    private val NON_ALNUM = Regex("[^a-z0-9 ]")
    private val SPACES = Regex("\\s+")
    private val ORDINALS = linkedMapOf(
        "deuxieme" to 2, "seconde" to 2, "part two" to 2, "part 2" to 2, "partie 2" to 2,
        "troisieme" to 3, "part three" to 3, "part 3" to 3, "partie 3" to 3,
        "quatrieme" to 4, "part four" to 4, "part 4" to 4,
    )
}
