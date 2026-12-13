package com.aura.tv.model


/**
 * Plan de numérotation des chaînes (ex. numérotation Freebox).
 *
 * Il sert à deux choses :
 *  - donner à chaque chaîne d'une source son numéro « habituel », par correspondance de nom ;
 *  - interpréter un numéro tapé à la télécommande (chaîne, mosaïque d'univers ou application).
 */
class ChannelPlan(
    val name: String,
    /** Origine et date du plan, affichées dans les réglages. */
    val source: String,
    val entries: List<ChannelPlanEntry>,
) {
    private val byNumber = entries.associateBy { it.number }
    private val byKey: Map<String, ChannelPlanEntry> = buildMap {
        // En cas d'homonymes, le plus petit numéro gagne (ex. « HBO Max » chaîne 34 avant l'appli 66).
        for (e in this@ChannelPlan.entries.filter { it.kind == ChannelPlanEntry.Kind.Channel }.sortedByDescending { it.number }) {
            put(channelKey(e.name), e)
        }
    }

    fun entry(number: Int): ChannelPlanEntry? = byNumber[number]

    /** Univers dans l'ordre des numéros, avec leur premier numéro (ex. Sport → 200). */
    val universes: List<ChannelUniverse> =
        entries.sortedBy { it.number }
            .groupBy { it.universe }
            .map { (label, list) -> ChannelUniverse(label, list.minOf { it.number }) }
            .sortedBy { it.firstNumber }

    /** Retrouve l'entrée du plan correspondant à un nom de chaîne tel que fourni par une source. */
    fun match(sourceName: String): ChannelPlanEntry? {
        val key = channelKey(sourceName)
        byKey[key]?.let { return it }
        val stripped = channelKey(stripDecorations(sourceName))
        return byKey[stripped]
    }

    companion object {
        const val FREE_RESOURCE = "/aura/channelplans/free.tsv"

        /** Plan Freebox embarqué (plan officiel Free, voir scripts/channel-plans). */
        fun free(): ChannelPlan {
            val text = ChannelPlan::class.java.getResourceAsStream(FREE_RESOURCE)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Plan de numérotation Free introuvable")
            return parse("Freebox", text)
        }

        fun parse(name: String, tsv: String): ChannelPlan {
            var source = name
            val entries = tsv.lineSequence().mapNotNull { line ->
                when {
                    line.isBlank() -> null
                    line.startsWith("#") -> {
                        if (line.contains("source")) source = line.removePrefix("#").trim()
                        null
                    }
                    else -> {
                        val cols = line.split('\t')
                        ChannelPlanEntry(
                            number = cols[0].trim().toInt(),
                            name = cols[1].trim(),
                            universe = cols.getOrElse(2) { "" }.trim(),
                            kind = when (cols.getOrElse(3) { "" }.trim()) {
                                "mosaic" -> ChannelPlanEntry.Kind.Mosaic
                                "app" -> ChannelPlanEntry.Kind.App
                                "guide" -> ChannelPlanEntry.Kind.Guide
                                else -> ChannelPlanEntry.Kind.Channel
                            },
                            platform = cols.getOrElse(4) { "" }.trim().takeIf { it.isNotEmpty() }?.let(Platform::fromId),
                        )
                    }
                }
            }.toList()
            return ChannelPlan(name, source, entries)
        }

        private val NON_ALNUM = Regex("[^a-z0-9]")
        private val COUNTRY_PREFIX = Regex("^\\s*\\[?[A-Z]{2,3}\\]?\\s*[|:\\-]\\s*")
        private val QUALITY = Regex("\\b(FHD|UHD|HD|SD|4K|HEVC|H265)\\b", RegexOption.IGNORE_CASE)

        /** Clé de comparaison : sans accents, sans casse, sans ponctuation ni espaces. */
        fun channelKey(name: String): String =
            TextFold.stripAccents(name)
                .lowercase()
                .replace("+", "plus")
                .replace(NON_ALNUM, "")

        /**
         * Retire les décorations courantes des listes de chaînes : préfixe de pays (« FR | », « FR: »),
         * mentions de qualité (HD, FHD, UHD, 4K, HEVC) et de fuseau (+1 exclu, c'est une autre chaîne).
         */
        fun stripDecorations(name: String): String =
            name.replace(COUNTRY_PREFIX, "")
                .replace(QUALITY, "")
                .trim()
    }
}

data class ChannelPlanEntry(
    val number: Int,
    val name: String,
    val universe: String,
    val kind: Kind,
    /** Pour une application de plateforme (ex. 63 → Netflix). */
    val platform: Platform? = null,
) {
    enum class Kind { Channel, Mosaic, App, Guide }
}

data class ChannelUniverse(val label: String, val firstNumber: Int)

/** Saisie d'un numéro à la télécommande : accumule les chiffres, jusqu'à 4. */
@JvmInline
value class ChannelNumberInput(val digits: String = "") {
    fun push(digit: Int): ChannelNumberInput {
        require(digit in 0..9)
        val next = if (digits.length >= 4) digit.toString() else digits + digit
        return ChannelNumberInput(next.trimStart('0').ifEmpty { if (digit == 0) "0" else "" })
    }

    val number: Int? get() = digits.toIntOrNull()?.takeIf { it > 0 }
    val isEmpty: Boolean get() = digits.isEmpty()
}

/** Chaîne de numéro le plus proche (au-dessus de préférence) quand le numéro exact n'existe pas. */
fun List<Channel>.closestTo(number: Int): Channel? =
    firstOrNull { it.number == number } ?: filter { it.number > number }.minByOrNull { it.number } ?: maxByOrNull { it.number }

/** Zapping : chaîne suivante ou précédente, en boucle. La liste doit être triée par numéro. */
fun List<Channel>.zap(current: MediaId, step: Int): Channel? {
    if (isEmpty()) return null
    val index = indexOfFirst { it.id == current }.takeIf { it >= 0 } ?: return first()
    return this[(index + step).mod(size)]
}

/** Ce que déclenche un numéro tapé à la télécommande. */
sealed interface NumberTarget {
    data class Tune(val channel: Channel) : NumberTarget
    data class OpenPlatform(val platform: Platform) : NumberTarget

    /** Numéro du guide des programmes (26 sur Freebox). */
    data object OpenGuide : NumberTarget

    /** Mosaïque ou numéro de tête d'univers : on se place sur la première chaîne de l'univers. */
    data class Universe(val label: String, val firstChannel: Channel?) : NumberTarget
    data object Nothing : NumberTarget
}

/**
 * Interprète un numéro : application de plateforme (63 → Netflix), mosaïque d'univers (200 → Sport),
 * sinon la chaîne de ce numéro ou, à défaut, la plus proche. [channels] doit être trié par numéro.
 */
fun ChannelPlan.resolve(number: Int, channels: List<Channel>): NumberTarget {
    val entry = entry(number)
    when (entry?.kind) {
        ChannelPlanEntry.Kind.App -> return entry.platform?.let { NumberTarget.OpenPlatform(it) } ?: NumberTarget.Nothing
        ChannelPlanEntry.Kind.Guide -> return NumberTarget.OpenGuide
        ChannelPlanEntry.Kind.Mosaic -> {
            val first = channels.firstOrNull { it.category == entry.universe && it.number > number }
                ?: channels.firstOrNull { it.number > number }
            return NumberTarget.Universe(entry.universe, first)
        }
        else -> Unit
    }
    return channels.closestTo(number)?.let { NumberTarget.Tune(it) } ?: NumberTarget.Nothing
}

/** Aperçu affiché pendant la saisie : « 63 · Netflix », « 2 · France 2 ». */
fun ChannelPlan.preview(number: Int, channels: List<Channel>): String? =
    channels.firstOrNull { it.number == number }?.name ?: entry(number)?.name
