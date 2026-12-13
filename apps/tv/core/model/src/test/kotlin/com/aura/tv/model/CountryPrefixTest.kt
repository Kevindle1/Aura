package com.aura.tv.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CountryPrefixTest {
    @Test fun recognisesEveryIptvForm() {
        for (raw in listOf("FR | Drame", "FR: Drame", "FR - Drame", "[FR] Drame", "|FR| Drame", "(FR) Drame", "|fr| Drame", "FR– Drame")) {
            assertEquals(raw, "Drame", CountryPrefix.strip(raw))
            assertEquals(raw, "FR", CountryPrefix.code(raw))
        }
        assertEquals("Ao Ashi", CountryPrefix.strip("FR | Ao Ashi"))
        assertEquals("DRAMMATICO", CountryPrefix.strip("|IT| DRAMMATICO"))
    }

    @Test fun leavesOrdinaryTitlesAlone() {
        for (raw in listOf("OSS 117", "Dune (2021)", "Le Mans 66", "UP", "FR")) {
            assertEquals(raw, CountryPrefix.strip(raw))
        }
        assertNull(CountryPrefix.code("OSS 117"))
    }
}
