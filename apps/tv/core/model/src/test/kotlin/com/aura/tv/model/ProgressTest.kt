package com.aura.tv.model

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {
    private val id = MediaId("m1")

    @Test fun completionAndResume() {
        assertFalse(WatchProgress(id, 30_000, 600_000, 0).isResumable)
        assertTrue(WatchProgress(id, 120_000, 600_000, 0).isResumable)
        assertTrue(WatchProgress(id, 580_000, 600_000, 0).isCompleted)
        assertFalse(WatchProgress(id, 580_000, 600_000, 0).isResumable)
        assertEquals(0f, WatchProgress(id, 10, 0, 0).fraction)
    }

    @Test fun olderProgressNeverOverwritesNewer() = runTest {
        val repo = InMemoryProgressRepository()
        repo.save(WatchProgress(id, positionMillis = 500_000, durationMillis = 600_000, updatedAtMillis = 2_000))
        repo.save(WatchProgress(id, positionMillis = 100_000, durationMillis = 600_000, updatedAtMillis = 1_000))
        assertEquals(500_000L, repo.get(id)!!.positionMillis)

        repo.save(WatchProgress(id, positionMillis = 50_000, durationMillis = 600_000, updatedAtMillis = 3_000))
        assertEquals(50_000L, repo.observeAll().first()[id]!!.positionMillis)
    }

    @Test fun programProgress() {
        val p = Program("x", startMillis = 1_000, endMillis = 3_000, synopsis = "", image = null)
        assertTrue(p.isOnAir(1_000))
        assertFalse(p.isOnAir(3_000))
        assertEquals(0.5f, p.progress(2_000))
    }
}
