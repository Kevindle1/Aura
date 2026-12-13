package com.aura.tv.data

import android.content.Context
import com.aura.tv.AppContainer
import com.aura.tv.model.InMemoryFavoritesRepository
import com.aura.tv.model.InMemoryProgressRepository
import com.aura.tv.model.MediaId
import com.aura.tv.model.WatchProgress

/** Build « demo » : catalogue de démonstration avec quelques progressions pour illustrer la reprise. */
object CatalogFactory {
    fun create(
        @Suppress("UNUSED_PARAMETER") context: Context,
        now: Long = System.currentTimeMillis(),
        clock: () -> Long = System::currentTimeMillis,
    ): AppContainer {
        val min = 60_000L
        val progress = InMemoryProgressRepository(
            listOf(
                WatchProgress(MediaId("demo:movie:spring"), 3 * min + 20_000, 8 * min, now - 3_600_000),
                WatchProgress(MediaId("demo:series:caminandes:s1e1"), 2 * min, 2 * min, now - 7_200_000),
                WatchProgress(MediaId("demo:series:caminandes:s1e2"), 1 * min + 10_000, 3 * min, now - 1_800_000),
                WatchProgress(MediaId("demo:series:agent327:s1e1"), 2 * min + 30_000, 4 * min, now - 86_400_000),
                WatchProgress(MediaId("demo:movie:charge"), 1 * min + 40_000, 4 * min, now - 172_800_000),
            ),
        )
        val favorites = InMemoryFavoritesRepository(setOf(MediaId("demo:movie:wingit"), MediaId("demo:series:caminandes"), MediaId("demo:movie:singularity")))
        return AppContainer(DemoCatalog(progress, favorites, clock), progress, favorites)
    }
}
