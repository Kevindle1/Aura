package com.aura.tv.sources

import com.aura.tv.model.MediaId
import com.aura.tv.model.WatchProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProfilesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun firstProfileKeepsExistingDataAndEachProfileHasItsOwn() = runTest {
        // Données d'avant les profils : elles deviennent celles du premier profil.
        val legacy = FileProgressRepository(tmp.root.resolve("progress.json"))
        legacy.save(WatchProgress(MediaId("m:1"), 60_000, 600_000, 1))

        val store = ProfileStore(tmp.root.resolve("profiles.json"), newId = { "kid" })
        val files = ProfileFiles(tmp.root)
        val progress = ProfiledProgressRepository(store, files)
        val favorites = ProfiledFavoritesRepository(store, files)
        assertEquals("Moi", store.active.name)
        assertEquals(60_000L, progress.get(MediaId("m:1"))?.positionMillis)

        val kid = store.add("  Léa   ")!!
        assertEquals("Léa", kid.name)
        assertEquals("L", kid.initial)
        store.select(kid.id)
        assertNull("Léa ne voit pas la progression de Moi", progress.get(MediaId("m:1")))
        favorites.toggle(MediaId("s:2"))
        assertEquals(setOf(MediaId("s:2")), favorites.observe().first())

        store.select(ProfileStore.FIRST_ID)
        assertTrue(favorites.observe().first().isEmpty())
        assertEquals(60_000L, progress.observeAll().first()[MediaId("m:1")]?.positionMillis)

        // Relecture après redémarrage : profil actif et listes conservés.
        store.select(kid.id)
        val again = ProfileStore(tmp.root.resolve("profiles.json"))
        assertEquals("kid", again.active.id)
        assertEquals(setOf(MediaId("s:2")), ProfiledFavoritesRepository(again, files).observe().first())
    }

    @Test fun limitsAndDeletion() {
        var n = 0
        val store = ProfileStore(tmp.root.resolve("profiles.json"), newId = { "p${++n + 1}" })
        val files = ProfileFiles(tmp.root)
        assertNull("nom vide refusé", store.add("   "))
        repeat(4) { assertTrue(store.add("Profil $it") != null) }
        assertNull("5 profils au plus", store.add("Un de trop"))
        assertEquals(5, store.state.value.profiles.map { it.color }.toSet().size)

        val victim = store.state.value.profiles.last()
        files.favorites(victim.id).apply { parentFile.mkdirs(); writeText("[]") }
        store.select(victim.id)
        assertTrue(store.remove(victim.id) { files.delete(it) })
        assertFalse(files.favorites(victim.id).exists())
        assertEquals("le profil actif supprimé laisse place au premier", ProfileStore.FIRST_ID, store.active.id)

        store.state.value.profiles.drop(1).forEach { store.remove(it.id) }
        assertFalse("le dernier profil ne se supprime pas", store.remove(ProfileStore.FIRST_ID))
        assertTrue(store.rename(ProfileStore.FIRST_ID, "Kevin"))
        assertEquals("Kevin", store.active.name)
    }
}
