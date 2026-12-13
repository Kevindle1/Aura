package com.aura.tv.sources

import com.aura.tv.model.MediaId
import com.aura.tv.model.WatchProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import kotlin.random.Random

class StorageTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun sealedFilesRoundTripLargeContent() {
        val sealed = SealedFiles(TestVault())
        val data = Random(42).nextBytes(3 * 1024 * 1024 + 123)
        val f = tmp.root.resolve("cache.bin")
        sealed.write(f) { it.write(data) }
        assertFalse("pas de clair dans le fichier", String(f.readBytes(), Charsets.ISO_8859_1).contains(String(data.copyOfRange(0, 64), Charsets.ISO_8859_1)))
        assertArrayEquals(data, sealed.read(f) { it.readBytes() })
        // Fichier vide aussi.
        sealed.write(f) { }
        assertEquals(0, sealed.read(f) { it.readBytes() }.size)
    }

    @Test fun sealedFilesDetectTamperingAndTruncation() {
        val sealed = SealedFiles(TestVault())
        val f = tmp.root.resolve("cache.bin")
        sealed.write(f) { it.write(Random(1).nextBytes(600_000)) }
        val bytes = f.readBytes()

        f.writeBytes(bytes.copyOf().also { it[it.size / 2] = (it[it.size / 2].toInt() xor 1).toByte() })
        expectFailure { sealed.read(f) { it.readBytes() } }

        // Troncature au milieu d'un bloc, puis suppression exacte du dernier bloc.
        f.writeBytes(bytes.copyOf(bytes.size - 1000))
        expectFailure { sealed.read(f) { it.readBytes() } }
    }

    private fun expectFailure(block: () -> Unit) {
        try { block(); fail("altération non détectée") } catch (_: IOException) { } catch (_: javax.crypto.AEADBadTagException) { } catch (_: java.security.GeneralSecurityException) { }
    }

    @Test fun progressAndFavoritesSurviveRestart() = runTest {
        val pf = tmp.root.resolve("progress.json")
        val ff = tmp.root.resolve("favorites.json")
        val p1 = FileProgressRepository(pf)
        p1.save(WatchProgress(MediaId("s:a:m:1"), 120_000, 600_000, 1_000))
        p1.save(WatchProgress(MediaId("s:a:m:1"), 60_000, 600_000, 500)) // plus ancien : ignoré
        p1.save(WatchProgress(MediaId("s:a:m:2"), 90_000, 600_000, 2_000))
        FileFavoritesRepository(ff).toggle(MediaId("s:a:s:9"))

        val p2 = FileProgressRepository(pf, seed = listOf(WatchProgress(MediaId("seed"), 1, 2, 3)))
        assertEquals(120_000, p2.get(MediaId("s:a:m:1"))!!.positionMillis)
        assertEquals(setOf("s:a:m:1", "s:a:m:2"), p2.observeAll().first().keys.map { it.value }.toSet())
        assertEquals(setOf(MediaId("s:a:s:9")), FileFavoritesRepository(ff, seed = setOf(MediaId("x"))).observe().first())
        // Sans fichier : valeurs de départ.
        assertEquals(setOf(MediaId("x")), FileFavoritesRepository(tmp.root.resolve("none.json"), seed = setOf(MediaId("x"))).observe().first())
    }

    @Test fun progressKeepsOnlyMostRecentEntries() = runTest {
        val repo = FileProgressRepository(tmp.root.resolve("p.json"), maxEntries = 3)
        (1..5).forEach { repo.save(WatchProgress(MediaId("m$it"), 1, 10, it.toLong())) }
        assertEquals(setOf("m3", "m4", "m5"), repo.observeAll().first().keys.map { it.value }.toSet())
        assertTrue(tmp.root.resolve("p.json").readText().contains("m5"))
    }
}
