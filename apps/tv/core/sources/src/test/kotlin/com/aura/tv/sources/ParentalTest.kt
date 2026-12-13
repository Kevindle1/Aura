package com.aura.tv.sources

import com.aura.tv.model.InMemoryFavoritesRepository
import com.aura.tv.model.InMemoryProgressRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ParentalTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun detectsAdultLabels() {
        listOf("XXX", "FR | ADULTES", "Adult 24/7", "VOD +18", "18+ Films", "Films pour adultes", "Érotique", "PORNO HD")
            .forEach { assertTrue(it, Parental.isAdultLabel(it)) }
        listOf("Films action", "Sport", "TF1", "Adultère (film)", "Série 1883", "Jeunesse", "", "France 3 Régions")
            .forEach { assertFalse(it, Parental.isAdultLabel(it)) }
    }

    @Test fun pinLifecycleAndLockout() {
        var now = 0L
        val file = tmp.root.resolve("parental.json")
        val p = Parental(file) { now }
        assertFalse(p.hasPin.value)
        assertEquals(Parental.Result.WRONG, p.unlock("1234")) // pas de code : impossible de déverrouiller
        assertEquals(Parental.Result.INVALID, p.setPin("12a4"))
        assertEquals(Parental.Result.OK, p.setPin("2580"))
        assertFalse("jamais en clair", file.readText().contains("2580"))
        assertEquals(Parental.Result.WRONG, p.setPin("1111", currentPin = "0000"))

        // L'ancien code faux ci-dessus compte déjà comme 1 erreur.
        repeat(3) { assertEquals(Parental.Result.WRONG, p.unlock("0000")) }
        assertEquals(Parental.Result.WRONG, p.unlock("0000")) // 5e erreur : blocage
        assertEquals(Parental.Result.LOCKED_OUT, p.unlock("2580"))
        assertEquals(30, p.waitSeconds())
        now += 31_000
        assertEquals(Parental.Result.OK, p.unlock("2580"))
        assertTrue(p.unlocked.value)
        p.lock()
        assertFalse(p.unlocked.value)

        // Relu depuis le disque, toujours verrouillé au démarrage.
        val again = Parental(file) { now }
        assertTrue(again.hasPin.value)
        assertFalse(again.unlocked.value)
        assertEquals(Parental.Result.OK, again.setPin("1111", currentPin = "2580"))
        assertEquals(Parental.Result.OK, again.unlock("1111"))
    }

    @Test fun adultContentHiddenUntilUnlocked() = runTest {
        val snap = SourceSnapshot(
            "src", 0,
            channels = listOf(SChannel("1", "TF1", locator = "a"), SChannel("2", "Hot Night", group = "XXX | Adultes", locator = "b"), SChannel("3", "Locale", locator = "c")),
            movies = listOf(SMovie("m1", "Film", genres = listOf("Action"), locator = "m1"), SMovie("m2", "Autre", genres = listOf("Action"), locator = "m2", adult = true)),
            series = listOf(SSeries("s1", "Série X", genres = listOf("Adultes"), episodes = listOf(SEpisode("e1", 1, 1, "Ép", locator = "e1")))),
        )
        val manager = SourceManager(tmp.root, TestVault(), listOf(StaticConnector(snap)), backgroundScope, { 0 }, { "src" })
        manager.load()
        manager.add(SourceDraft(SourceType.M3U, "Test", "http://x"))
        val parental = Parental(tmp.root.resolve("parental.json"))
        val catalog = SourcesCatalog(manager, InMemoryProgressRepository(), InMemoryFavoritesRepository(), com.aura.tv.model.ChannelPlan.free(), parental = parental)

        val hiddenChannel = CatalogIndex.mediaId("src", "c", "2")
        assertEquals(listOf("TF1", "Locale"), catalog.channels().map { it.name })
        assertEquals(listOf(1, 1001), catalog.channels().map { it.number }) // numéros stables : 1000 reste réservé à la chaîne masquée
        assertEquals(listOf("Film"), catalog.movies().map { it.title })
        assertTrue(catalog.series().isEmpty())
        assertTrue(catalog.search("autre").isEmpty())
        assertNull(catalog.playbackUri(hiddenChannel))
        assertFalse(catalog.home().first().sections.flatMap { it.tiles }.any { it.key == hiddenChannel.value })

        parental.setPin("1234")
        parental.unlock("1234")
        assertEquals(listOf(1, 1000, 1001), catalog.channels().map { it.number })
        assertEquals(2, catalog.movies().size)
        assertEquals("b", catalog.playbackUri(hiddenChannel))
        val serie = catalog.series().single()
        assertEquals(1, catalog.seriesById(serie.id)!!.seasons.size)
    }
}

/** Connecteur de test qui renvoie un catalogue fixe. */
class StaticConnector(private val snapshot: SourceSnapshot, override val type: SourceType = SourceType.M3U) : SourceConnector {
    override suspend fun connect(id: String, draft: SourceDraft, nowMillis: Long) =
        Connected(SourceConfig(id, type, draft.name), SourceSecrets(playlistUrl = draft.url))
    override suspend fun fetch(config: SourceConfig, secrets: SourceSecrets, nowMillis: Long) = snapshot.copy(sourceId = config.id)
    override fun streamUrl(config: SourceConfig, secrets: SourceSecrets, locator: String) = locator
}
