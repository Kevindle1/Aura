package com.aura.tv.data

import android.content.Context
import com.aura.tv.AppContainer
import com.aura.tv.model.ChannelPlan
import com.aura.tv.sources.CatalogPrefs
import com.aura.tv.sources.Parental
import com.aura.tv.sources.SourcesCatalog
import java.io.File

/**
 * Build « prod » : AUCUN contenu fictif. Le catalogue vient uniquement des sources ajoutées par
 * l'utilisateur dans Réglages ; sans source, l'interface affiche ses états vides.
 */
object CatalogFactory {
    fun create(context: Context): AppContainer {
        val dir = context.filesDir
        val profiles = com.aura.tv.sources.ProfileStore(File(dir, "profiles.json"))
        val files = com.aura.tv.sources.ProfileFiles(dir)
        val progress = com.aura.tv.sources.ProfiledProgressRepository(profiles, files)
        val favorites = com.aura.tv.sources.ProfiledFavoritesRepository(profiles, files)
        val household = com.aura.tv.sources.Household(profiles, files, progress, favorites)
        val parental = Parental(File(dir, "parental.json"))
        val prefs = CatalogPrefs(File(dir, "catalog_prefs.json"))
        val plan = ChannelPlan.free()
        val sources = createSourceManager(context)
        val catalog = SourcesCatalog(sources, progress, favorites, plan, parental = parental, prefs = prefs)
        return AppContainer(catalog, progress, favorites, sources, plan, parental, prefs, household)
    }
}
