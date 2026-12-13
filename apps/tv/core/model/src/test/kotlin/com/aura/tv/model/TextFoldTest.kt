package com.aura.tv.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TextFoldTest {
    @Test fun stripsCommonAccentsLikeNormalizer() {
        assertEquals("Ete a Noel, ca", TextFold.stripAccents("Été à Noël, ça"))
        assertEquals("plain", TextFold.stripAccents("plain"))
        assertEquals("FR | Series", TextFold.stripAccents("FR | Séries"))
        // Lettres hors table : décomposition complète.
        assertEquals("Angstrom", TextFold.stripAccents("Ångström"))
        // Lettres hors table (ź) : décomposition complète ; Ł n'a pas de forme décomposée.
        assertEquals("Łodz", TextFold.stripAccents("Łódź"))
        assertEquals("Ca • 4K", TextFold.stripAccents("Ça • 4K"))
    }
}
