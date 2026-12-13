package com.aura.tv.sources

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Type de contenu d'une catégorie fournisseur. */
enum class GroupKind(val label: String) { LIVE("Chaînes"), MOVIE("Films"), SERIES("Séries") }

/** Catégorie fournisseur telle que vue dans Réglages › Catégories. */
data class GroupInfo(
    val kind: GroupKind,
    /** Libellé brut (« FR | SPORTS ») : la clé de masquage. */
    val raw: String,
    /** Libellé affiché (« Sports »). */
    val label: String,
    /** Préfixe pays / langue (« FR », « AR »), s'il existe. */
    val prefix: String?,
    val count: Int,
) {
    val key: String get() = groupKey(kind, raw)
}

fun groupKey(kind: GroupKind, raw: String): String = "${kind.name}|$raw"

/**
 * Préférences de catalogue de l'utilisateur : catégories et pays masqués, chaînes favorites.
 * Fichier JSON local, sans aucune donnée sensible.
 */
@Serializable
data class CatalogFilter(
    val hiddenGroups: Set<String> = emptySet(),
    val hiddenPrefixes: Set<String> = emptySet(),
    /** Identifiants AURA des chaînes favorites, dans l'ordre d'ajout. */
    val favoriteChannels: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = hiddenGroups.isEmpty() && hiddenPrefixes.isEmpty()

    fun hides(kind: GroupKind, raw: String): Boolean =
        groupKey(kind, raw) in hiddenGroups || prefixOf(raw)?.let { it in hiddenPrefixes } == true

    companion object {
        private val PREFIX = Regex("^\\s*(?:[\\[(]([A-Z]{2,3})[\\])]|([A-Z]{2,3})\\s*[|:\\-])")

        /** « FR | SPORTS » → « FR » ; « [AR] Films » → « AR ». */
        fun prefixOf(raw: String): String? = PREFIX.find(raw)?.groupValues?.let { it[1].ifEmpty { it[2] } }
    }
}

class CatalogPrefs(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(
        runCatching { if (file.exists()) json.decodeFromString(CatalogFilter.serializer(), file.readText()) else null }.getOrNull()
            ?: CatalogFilter(),
    )
    val state: StateFlow<CatalogFilter> = _state.asStateFlow()

    fun toggleGroup(key: String) = edit { it.copy(hiddenGroups = it.hiddenGroups.toggle(key)) }
    fun togglePrefix(prefix: String) = edit { it.copy(hiddenPrefixes = it.hiddenPrefixes.toggle(prefix)) }
    fun setGroupsHidden(keys: Collection<String>, hidden: Boolean) =
        edit { it.copy(hiddenGroups = if (hidden) it.hiddenGroups + keys else it.hiddenGroups - keys.toSet()) }
    fun toggleFavoriteChannel(id: String) = edit {
        it.copy(favoriteChannels = if (id in it.favoriteChannels) it.favoriteChannels - id else it.favoriteChannels + id)
    }
    fun showEverything() = edit { it.copy(hiddenGroups = emptySet(), hiddenPrefixes = emptySet()) }

    @Synchronized
    private fun edit(change: (CatalogFilter) -> CatalogFilter) {
        _state.update(change)
        atomicWrite(file, json.encodeToString(CatalogFilter.serializer(), _state.value))
    }

    private fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v
}

/** Regroupement des doublons de films (même titre et année ; versions 4K / VOSTFR / autre source). */
object Versions {
    private val TAGS = setOf(
        "4K", "UHD", "2160P", "FHD", "1080P", "HD", "720P", "SD", "480P", "HEVC", "H265", "X265", "H264", "X264",
        "HDR", "HDR10", "DV", "3D", "MULTI", "VF", "VFF", "VFQ", "VFI", "VO", "VOST", "VOSTFR", "FRENCH", "TRUEFRENCH",
        "SUBFRENCH", "LQ", "HQ", "CAM", "TS",
    )
    private val SEPARATORS = Regex("[\\s|\\-_.]+")
    private val BRACKETS = Regex("[\\[(]([^\\])]{1,30})[\\])]")
    private val NOT_LEADING = setOf("HD", "VO")

    /** « Dune 4K [VOSTFR] » → (« Dune », [4K, VOSTFR]). */
    fun split(title: String): Pair<String, List<String>> {
        // Cas courant (aucune étiquette entre crochets, ni en début ou fin) : pas d'expression régulière.
        val bracket = title.indexOfAny(charArrayOf('[', '('))
        if (bracket < 0 || !bracketHasTag(title, bracket)) {
            val first = firstWord(title); val last = lastWord(title)
            if (first == null || first == last || (last.uppercase() !in TAGS && first.uppercase() !in TAGS)) {
                if (bracket < 0) return title.trim() to emptyList()
            }
        }
        val tags = ArrayList<String>()
        var t = title.replace(BRACKETS) { m ->
            val words = m.groupValues[1].split(SEPARATORS).filter { it.isNotBlank() }
            if (words.isNotEmpty() && words.all { it.uppercase() in TAGS }) { tags += words.map { it.uppercase() }; " " } else m.value
        }.trim()
        // Mots-étiquettes en fin (ou en début) de titre.
        while (true) {
            val words = t.split(SEPARATORS).filter { it.isNotBlank() }
            if (words.size < 2) break
            when {
                words.last().uppercase() in TAGS -> { tags += words.last().uppercase(); t = t.substring(0, t.lastIndexOf(words.last())).trimEnd(' ', '|', '-', '_', '.') }
                words.first().uppercase() in TAGS && words.first().uppercase() !in NOT_LEADING -> {
                    tags.add(0, words.first().uppercase()); t = t.substring(t.indexOf(words.first()) + words.first().length).trimStart(' ', '|', '-', '_', '.')
                }
                else -> break
            }
        }
        val upper = title.uppercase()
        return t.trim().ifEmpty { title } to tags.distinct().sortedBy { upper.indexOf(it) }
    }

    private fun isSep(c: Char) = c.isWhitespace() || c == '|' || c == '-' || c == '_' || c == '.'
    private fun firstWord(t: String): String? {
        var i = 0; while (i < t.length && isSep(t[i])) i++
        var j = i; while (j < t.length && !isSep(t[j])) j++
        return if (i < j) t.substring(i, j) else null
    }
    private fun lastWord(t: String): String {
        var j = t.length; while (j > 0 && isSep(t[j - 1])) j--
        var i = j; while (i > 0 && !isSep(t[i - 1])) i--
        return t.substring(i, j)
    }
    /** Vrai si un groupe entre crochets / parenthèses pourrait ne contenir que des étiquettes (« [VOSTFR] »). */
    private fun bracketHasTag(t: String, from: Int): Boolean {
        var i = from
        while (i in t.indices) {
            val close = t.indexOfAny(charArrayOf(']', ')'), i + 1)
            if (close < 0) return false
            val inner = t.substring(i + 1, close)
            if (inner.split(' ', '|', '-', '_', '.').any { it.isNotEmpty() && it.uppercase() in TAGS }) return true
            i = t.indexOfAny(charArrayOf('[', '('), close + 1)
        }
        return false
    }

    /** Ordre de préférence de la version jouée par défaut : HD stable avant 4K (débit) et SD. */
    fun rank(tags: List<String>): Int = when {
        tags.any { it == "FHD" || it == "1080P" } -> 0
        tags.none { it in setOf("4K", "UHD", "2160P", "HD", "720P", "SD", "480P", "CAM", "TS", "LQ") } -> 1
        tags.any { it == "HD" || it == "720P" } -> 2
        tags.any { it == "4K" || it == "UHD" || it == "2160P" } -> 3
        else -> 4
    }

    fun label(tags: List<String>, index: Int): String =
        tags.joinToString(" · ").ifEmpty { if (index == 0) "Standard" else "Version ${index + 1}" }
}
