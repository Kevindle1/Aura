package com.aura.tv

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.aura.tv.data.CatalogFactory
import com.aura.tv.model.CatalogRepository
import com.aura.tv.model.ChannelPlan
import com.aura.tv.model.FavoritesRepository
import com.aura.tv.model.ProgressRepository

/**
 * Conteneur de dépendances manuel (ADR : pas de framework d'injection pour une app de cette taille).
 * Le catalogue est fourni par le flavor : démonstration ou production.
 */
class AppContainer(
    val catalog: CatalogRepository,
    val progress: ProgressRepository,
    val favorites: FavoritesRepository,
) {
    /** Numérotation des chaînes (plan Freebox officiel embarqué) : saisie d'un numéro à la télécommande. */
    val channelPlan: ChannelPlan by lazy { ChannelPlan.free() }
}

class AuraApplication : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = CatalogFactory.create(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            // Les téléviseurs ont peu de RAM : cache mémoire plafonné à 20 % de la mémoire de l'app.
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.20).build() }
            .crossfade(true)
            .build()
}
