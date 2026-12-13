package com.aura.tv.model

import java.text.Normalizer

/**
 * Suppression rapide des accents (é → e, Ç → C…). Les lettres latines courantes passent par une table ;
 * le reste par [Normalizer] (lent sur un téléviseur quand il est appelé pour 100 000 titres).
 */
object TextFold {
    private const val FROM = "àáâãäåçèéêëìíîïñòóôõöùúûüýÿÀÁÂÃÄÅÇÈÉÊËÌÍÎÏÑÒÓÔÕÖÙÚÛÜÝ"
    private const val TO = "aaaaaaceeeeiiiinooooouuuuyyAAAAAACEEEEIIIINOOOOOUUUUY"
    private val MARKS = Regex("\\p{M}+")

    fun stripAccents(s: String): String {
        var out: StringBuilder? = null
        for (i in s.indices) {
            val c = s[i]
            if (c.code < 0x80) { out?.append(c); continue }
            val k = FROM.indexOf(c)
            if (k < 0) {
                // Caractère rare (ligature, autre alphabet…) : méthode complète.
                if (c.isLetter() || Character.getType(c) == Character.NON_SPACING_MARK.toInt())
                    return Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "")
                out?.append(c)
                continue
            }
            if (out == null) out = StringBuilder(s.length).append(s, 0, i)
            out.append(TO[k])
        }
        return out?.toString() ?: s
    }
}
