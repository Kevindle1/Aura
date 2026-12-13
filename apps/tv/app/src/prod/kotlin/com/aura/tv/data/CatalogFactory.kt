package com.aura.tv.data

import android.content.Context
import com.aura.tv.AppContainer
import com.aura.tv.model.ChannelPlan
import com.aura.tv.model.InMemoryFavoritesRepository
import com.aura.tv.model.InMemoryProgressRepository
import com.aura.tv.sources.SourcesCatalog

/**
 * Build « prod » : AUCUN contenu fictif. Le catalogue vient uniquement des sources ajoutées par
 * l'utilisateur dans Réglages ; sans source, l'interface affiche ses états vides.
 */
object CatalogFactory {
    fun create(context: Context): AppContainer {
        val progress = InMemoryProgressRepository()
        val favorites = InMemoryFavoritesRepository()
        val plan = ChannelPlan.free()
        val sources = createSourceManager(context)
        return AppContainer(SourcesCatalog(sources, progress, favorites, plan), progress, favorites, sources, plan)
    }
}
