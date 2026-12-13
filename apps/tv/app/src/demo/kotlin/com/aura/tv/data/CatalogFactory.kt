package com.aura.tv.data

import android.content.Context
import com.aura.tv.AppContainer
import com.aura.tv.model.ChannelPlan
import com.aura.tv.sources.CatalogPrefs
import com.aura.tv.sources.Parental
import com.aura.tv.sources.SourcesCatalog
import com.aura.tv.sources.Vault
import java.io.File
import com.aura.tv.model.MediaId
import com.aura.tv.model.WatchProgress

/**
 * Build « demo » : catalogue de démonstration avec quelques progressions pour illustrer la reprise.
 * Dès qu'une vraie source est ajoutée dans Réglages, elle remplace la démonstration.
 * Progression et « Ma liste » sont enregistrées sur l'appareil ; les valeurs d'exemple ne servent
 * qu'au tout premier lancement (fichiers absents).
 */
object CatalogFactory {
    fun create(
        context: Context,
        now: Long = System.currentTimeMillis(),
        clock: () -> Long = System::currentTimeMillis,
        vault: Vault? = null,
    ): AppContainer {
        val min = 60_000L
        val dir = context.filesDir
        val profiles = com.aura.tv.sources.ProfileStore(File(dir, "profiles.json"))
        val files = com.aura.tv.sources.ProfileFiles(dir)
        val progress = com.aura.tv.sources.ProfiledProgressRepository(
            profiles, files,
            listOf(
                WatchProgress(MediaId("demo:movie:spring"), 3 * min + 20_000, 8 * min, now - 3_600_000),
                WatchProgress(MediaId("demo:series:caminandes:s1e1"), 2 * min, 2 * min, now - 7_200_000),
                WatchProgress(MediaId("demo:series:caminandes:s1e2"), 1 * min + 10_000, 3 * min, now - 1_800_000),
                WatchProgress(MediaId("demo:series:agent327:s1e1"), 2 * min + 30_000, 4 * min, now - 86_400_000),
                WatchProgress(MediaId("demo:movie:charge"), 1 * min + 40_000, 4 * min, now - 172_800_000),
            ),
        )
        val favorites = com.aura.tv.sources.ProfiledFavoritesRepository(profiles, files, setOf(MediaId("demo:movie:wingit"), MediaId("demo:series:caminandes"), MediaId("demo:movie:singularity")))
        val household = com.aura.tv.sources.Household(profiles, files, progress, favorites)
        val plan = ChannelPlan.free()
        val sources = if (vault != null) createSourceManager(context, vault, clock) else createSourceManager(context, clock = clock)
        val parental = Parental(File(dir, "parental.json"), clock)
        val prefs = CatalogPrefs(File(dir, "catalog_prefs.json"))
        val catalog = SourcesCatalog(sources, progress, favorites, plan, fallback = DemoCatalog(progress, favorites, clock), parental = parental, prefs = prefs)
        return AppContainer(catalog, progress, favorites, sources, plan, parental, prefs, household)
    }
}
