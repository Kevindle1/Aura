package com.aura.tv.model

/**
 * Préfixe de pays ou de langue des listes IPTV : « FR | », « FR: », « FR - », « [FR] », « |FR| », « (FR) ».
 * Retiré des noms affichés ; gardé pour masquer un pays entier (Réglages › Catalogue).
 */
object CountryPrefix {
    private val PREFIX = Regex("""^\s*(?:[\[(|]\s*([A-Za-z]{2,3})\s*[\])|]|([A-Z]{2,3})(?=\s*[|:\-–]))\s*[|:\-–]?\s*""")

    /** Code en majuscules (« FR »), ou `null` sans préfixe. */
    fun code(raw: String): String? = PREFIX.find(raw)?.groupValues?.let { it[1].ifEmpty { it[2] } }?.uppercase()

    /** Nom sans son préfixe ; inchangé s'il n'en a pas (ou s'il ne resterait rien). */
    fun strip(raw: String): String {
        val m = PREFIX.find(raw) ?: return raw
        return raw.substring(m.range.last + 1).trim().ifEmpty { raw }
    }
}
